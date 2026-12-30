package io.github.kail3.fhemgo.core.data.dashboard

import io.github.kail3.fhemgo.core.data.database.DashboardDao
import io.github.kail3.fhemgo.core.data.database.DashboardEntity
import io.github.kail3.fhemgo.core.data.database.DashboardTileEntity
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The favourite dashboards of the active instance (DSH-01…04). They are
 * stored only in the app, in `app.db`, which is part of the backup.
 */
interface DashboardRepository {

    /** The dashboards of the active instance in the user's order, with their tiles; empty without an instance. */
    fun observeDashboards(): Flow<List<Dashboard>>

    /**
     * Adds a dashboard to the active instance, at the end. The first one of
     * an instance becomes its start page (DSH-03). Null without an instance.
     */
    suspend fun create(name: String): DashboardId?

    /**
     * Adds a dashboard with [tiles] to [instance], which need not be the
     * active one: the demo instance gets its dashboard before the app
     * switches to it. The first one of an instance becomes its start page.
     */
    suspend fun create(instance: InstanceId, name: String, tiles: List<TileDraft>): DashboardId

    suspend fun rename(id: DashboardId, name: String)

    /** Deletes the dashboard with its tiles. */
    suspend fun delete(id: DashboardId)

    /** Makes [id] the start page of the active instance; null leaves the room overview as the start page. */
    suspend fun setStart(id: DashboardId?)

    /** Moves the dashboard to [toIndex] in the order of its instance. */
    suspend fun move(id: DashboardId, toIndex: Int)

    /** Adds a tile at [index] of the dashboard, by default at the end (DSH-04). */
    suspend fun addTile(
        dashboard: DashboardId,
        content: TileContent,
        size: TileSize,
        index: Int? = null,
    ): DashboardTileId

    suspend fun removeTile(id: DashboardTileId)

    /** Moves the tile to [toIndex] on its dashboard (DSH-02). */
    suspend fun moveTile(dashboard: DashboardId, id: DashboardTileId, toIndex: Int)

    suspend fun resizeTile(id: DashboardTileId, size: TileSize)

    /** Changes what the tile shows, e.g. the command of a command tile; place and size stay. */
    suspend fun changeTile(id: DashboardTileId, content: TileContent)
}

/** A tile that is yet to be added: what it shows and how large it is. */
data class TileDraft(val content: TileContent, val size: TileSize)

@Singleton
class DatabaseDashboardRepository internal constructor(
    private val dao: DashboardDao,
    private val activeInstance: StateFlow<Instance?>,
    private val newId: () -> String,
) : DashboardRepository {

    @Inject
    constructor(dao: DashboardDao, sessions: SessionManager) :
        this(dao, sessions.activeInstance, { UUID.randomUUID().toString() })

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeDashboards(): Flow<List<Dashboard>> =
        activeInstance.map { it?.id?.value }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) {
                flowOf(emptyList())
            } else {
                combine(dao.observeDashboards(id), dao.observeTiles(id)) { dashboards, tiles ->
                    val tilesByDashboard = tiles.groupBy { it.dashboardId }
                    dashboards.map { it.toModel(tilesByDashboard[it.id].orEmpty()) }
                }
            }
        }

    override suspend fun create(name: String): DashboardId? {
        val instance = activeInstance.value?.id?.value ?: return null
        val id = newId()
        dao.create(id, instance, name)
        return DashboardId(id)
    }

    override suspend fun create(instance: InstanceId, name: String, tiles: List<TileDraft>): DashboardId {
        val id = newId()
        dao.createWithTiles(id, instance.value, name, tiles.map { it.content.toEntity(newId(), id, it.size) })
        return DashboardId(id)
    }

    override suspend fun rename(id: DashboardId, name: String) = dao.rename(id.value, name)

    override suspend fun delete(id: DashboardId) = dao.delete(id.value)

    override suspend fun setStart(id: DashboardId?) {
        val instance = activeInstance.value?.id?.value ?: return
        dao.setStart(instance, id?.value)
    }

    override suspend fun move(id: DashboardId, toIndex: Int) = dao.move(id.value, toIndex)

    override suspend fun addTile(
        dashboard: DashboardId,
        content: TileContent,
        size: TileSize,
        index: Int?,
    ): DashboardTileId {
        val id = newId()
        val tile = content.toEntity(id, dashboard.value, size)
        if (index == null) dao.addTile(tile) else dao.addTileAt(tile, index)
        return DashboardTileId(id)
    }

    override suspend fun removeTile(id: DashboardTileId) = dao.removeTile(id.value)

    override suspend fun moveTile(dashboard: DashboardId, id: DashboardTileId, toIndex: Int) =
        dao.moveTile(dashboard.value, id.value, toIndex)

    override suspend fun resizeTile(id: DashboardTileId, size: TileSize) =
        dao.resizeTile(id.value, size.columns, size.rows)

    override suspend fun changeTile(id: DashboardTileId, content: TileContent) {
        val stored = content.toStored()
        dao.changeTile(id.value, stored.kind, stored.reference, stored.options)
    }

    private fun DashboardEntity.toModel(tiles: List<DashboardTileEntity>) = Dashboard(
        id = DashboardId(id),
        name = name,
        isStart = isStart,
        tiles = tiles.sortedBy { it.position }.mapNotNull { it.toModel() },
    )

    private fun DashboardTileEntity.toModel(): DashboardTile? {
        val content = when (kind) {
            KIND_DEVICE -> TileContent.Device(reference)
            KIND_READING -> options()?.reading?.let { TileContent.Reading(reference, it) }
            KIND_CHART -> TileContent.Chart(reference)
            KIND_COMMAND -> options().let {
                TileContent.Command(label = it?.label ?: reference, command = reference, confirm = it?.confirm ?: false)
            }
            else -> null
        } ?: return null
        return DashboardTile(DashboardTileId(id), content, TileSize.of(width, height))
    }

    private fun DashboardTileEntity.options(): TileOptions? =
        options?.let { runCatching { json.decodeFromString(TileOptions.serializer(), it) }.getOrNull() }

    private fun TileContent.toEntity(id: String, dashboardId: String, size: TileSize): DashboardTileEntity {
        val stored = toStored()
        return DashboardTileEntity(
            id = id,
            dashboardId = dashboardId,
            kind = stored.kind,
            reference = stored.reference,
            options = stored.options,
            // The DAO puts the tile at the end.
            position = 0,
            width = size.columns,
            height = size.rows,
        )
    }

    private fun TileContent.toStored(): StoredContent = when (this) {
        is TileContent.Device -> StoredContent(KIND_DEVICE, name)
        is TileContent.Reading -> StoredContent(KIND_READING, device, TileOptions(reading = reading).toJson())
        is TileContent.Chart -> StoredContent(KIND_CHART, plot)
        is TileContent.Command ->
            StoredContent(KIND_COMMAND, command, TileOptions(label = label, confirm = confirm).toJson())
    }

    private fun TileOptions.toJson(): String = json.encodeToString(TileOptions.serializer(), this)

    /** The columns of a tile that say what it shows. */
    private class StoredContent(val kind: String, val reference: String, val options: String? = null)

    /** Settings of a tile beyond its reference; unknown keys from newer versions are ignored. */
    @Serializable
    private data class TileOptions(val reading: String? = null, val label: String? = null, val confirm: Boolean = false)

    private companion object {
        const val KIND_DEVICE = "device"
        const val KIND_READING = "reading"
        const val KIND_CHART = "chart"
        const val KIND_COMMAND = "command"

        val json = Json { ignoreUnknownKeys = true }
    }
}
