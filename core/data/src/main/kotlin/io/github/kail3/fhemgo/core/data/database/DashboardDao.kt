package io.github.kail3.fhemgo.core.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A favourite dashboard of an instance (DSH-01). */
@Entity(tableName = "dashboard", indices = [Index("instanceId")])
data class DashboardEntity(
    @PrimaryKey val id: String,
    /** Removed with the instance by the instance repository, like the room colours (INS-03). */
    val instanceId: String,
    val name: String,
    /** Order of the dashboards of an instance, from 0. */
    val position: Int,
    /** The start page of the instance (DSH-03). */
    val isStart: Boolean,
)

/** A tile on a dashboard; it goes with its dashboard. */
@Entity(
    tableName = "dashboard_tile",
    foreignKeys = [
        ForeignKey(
            entity = DashboardEntity::class,
            parentColumns = ["id"],
            childColumns = ["dashboardId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("dashboardId")],
)
data class DashboardTileEntity(
    @PrimaryKey val id: String,
    val dashboardId: String,
    /** `device`, `reading`, `chart` or `command`; an unknown kind (from a newer version, via the backup) is skipped. */
    val kind: String,
    /** The device, the plot or the command. */
    val reference: String,
    /** Further settings of the kind as JSON, e.g. the reading or the label of a command. */
    val options: String?,
    /** Order on the dashboard, from 0. */
    val position: Int,
    /** Size in grid units. */
    val width: Int,
    val height: Int,
)

@Dao
abstract class DashboardDao {

    @Query("SELECT * FROM dashboard WHERE instanceId = :instanceId ORDER BY position")
    abstract fun observeDashboards(instanceId: String): Flow<List<DashboardEntity>>

    @Query(
        "SELECT dashboard_tile.* FROM dashboard_tile JOIN dashboard ON dashboard.id = dashboard_tile.dashboardId " +
            "WHERE dashboard.instanceId = :instanceId ORDER BY dashboard_tile.position",
    )
    abstract fun observeTiles(instanceId: String): Flow<List<DashboardTileEntity>>

    @Query("SELECT * FROM dashboard WHERE id = :id")
    abstract suspend fun dashboard(id: String): DashboardEntity?

    @Query("SELECT * FROM dashboard WHERE instanceId = :instanceId ORDER BY position")
    abstract suspend fun dashboards(instanceId: String): List<DashboardEntity>

    @Query("SELECT * FROM dashboard_tile WHERE dashboardId = :dashboardId ORDER BY position")
    abstract suspend fun tiles(dashboardId: String): List<DashboardTileEntity>

    @Query("SELECT * FROM dashboard_tile WHERE id = :id")
    abstract suspend fun tile(id: String): DashboardTileEntity?

    @Insert
    abstract suspend fun insert(dashboard: DashboardEntity)

    @Insert
    abstract suspend fun insert(tile: DashboardTileEntity)

    @Update
    abstract suspend fun updateDashboards(dashboards: List<DashboardEntity>)

    @Update
    abstract suspend fun updateTiles(tiles: List<DashboardTileEntity>)

    @Query("UPDATE dashboard SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: String, name: String)

    /** Makes [id] the only start page of the instance; null leaves the instance without one. */
    @Query("UPDATE dashboard SET isStart = CASE WHEN id = :id THEN 1 ELSE 0 END WHERE instanceId = :instanceId")
    abstract suspend fun setStart(instanceId: String, id: String?)

    @Query("UPDATE dashboard_tile SET width = :width, height = :height WHERE id = :id")
    abstract suspend fun resizeTile(id: String, width: Int, height: Int)

    @Query("UPDATE dashboard_tile SET kind = :kind, reference = :reference, options = :options WHERE id = :id")
    abstract suspend fun changeTile(id: String, kind: String, reference: String, options: String?)

    @Query("DELETE FROM dashboard_tile WHERE id = :id")
    abstract suspend fun deleteTile(id: String)

    /** Removes the dashboards of a deleted instance with their tiles (INS-03). */
    @Query("DELETE FROM dashboard WHERE instanceId = :instanceId")
    abstract suspend fun deleteAll(instanceId: String)

    @Query("DELETE FROM dashboard WHERE id = :id")
    abstract suspend fun deleteDashboard(id: String)

    /**
     * Adds a dashboard at the end; the first one of an instance becomes its
     * start page (DSH-03). A later one does not, so that a room overview the
     * user chose as the start page stays it.
     */
    @Transaction
    open suspend fun create(id: String, instanceId: String, name: String) {
        val existing = dashboards(instanceId)
        insert(DashboardEntity(id, instanceId, name, position = existing.size, isStart = existing.isEmpty()))
    }

    /** Adds a dashboard with its tiles in one step, in the order of [tiles]. */
    @Transaction
    open suspend fun createWithTiles(id: String, instanceId: String, name: String, tiles: List<DashboardTileEntity>) {
        create(id, instanceId, name)
        tiles.forEach { addTile(it) }
    }

    /** Deletes a dashboard with its tiles and closes the gap in the order. */
    @Transaction
    open suspend fun delete(id: String) {
        val dashboard = dashboard(id) ?: return
        deleteDashboard(id)
        renumberDashboards(dashboards(dashboard.instanceId))
    }

    @Transaction
    open suspend fun move(id: String, toIndex: Int) {
        val dashboard = dashboard(id) ?: return
        renumberDashboards(dashboards(dashboard.instanceId).moved(id, toIndex) { it.id })
    }

    /** Adds a tile at the end of the dashboard. */
    @Transaction
    open suspend fun addTile(tile: DashboardTileEntity) {
        insert(tile.copy(position = tiles(tile.dashboardId).size))
    }

    /** Adds a tile at [index] of its dashboard, e.g. to undo its removal. */
    @Transaction
    open suspend fun addTileAt(tile: DashboardTileEntity, index: Int) {
        addTile(tile)
        moveTile(tile.dashboardId, tile.id, index)
    }

    /** Removes a tile and closes the gap in the order. */
    @Transaction
    open suspend fun removeTile(id: String) {
        val tile = tile(id) ?: return
        deleteTile(id)
        renumberTiles(tiles(tile.dashboardId))
    }

    @Transaction
    open suspend fun moveTile(dashboardId: String, id: String, toIndex: Int) {
        renumberTiles(tiles(dashboardId).moved(id, toIndex) { it.id })
    }

    private suspend fun renumberDashboards(dashboards: List<DashboardEntity>) =
        updateDashboards(dashboards.mapIndexed { index, dashboard -> dashboard.copy(position = index) })

    private suspend fun renumberTiles(tiles: List<DashboardTileEntity>) =
        updateTiles(tiles.mapIndexed { index, tile -> tile.copy(position = index) })

    private fun <T> List<T>.moved(id: String, toIndex: Int, idOf: (T) -> String): List<T> {
        val from = indexOfFirst { idOf(it) == id }
        if (from < 0) return this
        return toMutableList().apply { add(toIndex.coerceIn(0, lastIndex), removeAt(from)) }
    }
}
