package io.github.kail3.fhemgo.core.data.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/**
 * `cache.db`: the last known devices of every instance (INS-05). It can be
 * rebuilt from FHEM at any time and is therefore not part of the backup
 * (docs/04-security.md, section 4.5).
 */
@Database(
    entities = [DeviceCacheEntity::class, CacheStateEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CacheDatabase : RoomDatabase() {

    abstract fun deviceCacheDao(): DeviceCacheDao

    companion object {
        /** Deliberately missing from the backup rules in the app module. */
        const val FILE_NAME = "cache.db"
    }
}

/** One device of an instance, serialised as JSON. */
@Entity(tableName = "device_cache", primaryKeys = ["instanceId", "name"])
data class DeviceCacheEntity(
    val instanceId: String,
    val name: String,
    val json: String,
    /** Epoch milliseconds of the write. */
    val updatedAt: Long,
)

/** When the cached devices of an instance were last known to match FHEM. */
@Entity(tableName = "cache_state")
data class CacheStateEntity(
    @PrimaryKey val instanceId: String,
    /** Epoch milliseconds. */
    val confirmedAt: Long,
)

@Dao
abstract class DeviceCacheDao {

    @Query("SELECT * FROM device_cache WHERE instanceId = :instanceId")
    abstract suspend fun devices(instanceId: String): List<DeviceCacheEntity>

    @Query("SELECT * FROM cache_state WHERE instanceId = :instanceId")
    abstract suspend fun state(instanceId: String): CacheStateEntity?

    /** Stores changed devices and drops removed ones in one transaction. */
    @Transaction
    open suspend fun write(instanceId: String, changed: List<DeviceCacheEntity>, removed: Collection<String>, state: CacheStateEntity?) {
        if (changed.isNotEmpty()) upsert(changed)
        removed.chunked(MAX_VARIABLES).forEach { delete(instanceId, it) }
        state?.let { upsertState(it) }
    }

    /** Removes everything of an instance, e.g. when it is deleted (INS-03). */
    @Transaction
    open suspend fun clear(instanceId: String) {
        deleteDevices(instanceId)
        deleteState(instanceId)
    }

    @Upsert
    protected abstract suspend fun upsert(devices: List<DeviceCacheEntity>)

    @Upsert
    protected abstract suspend fun upsertState(state: CacheStateEntity)

    @Query("DELETE FROM device_cache WHERE instanceId = :instanceId AND name IN (:names)")
    protected abstract suspend fun delete(instanceId: String, names: List<String>)

    @Query("DELETE FROM device_cache WHERE instanceId = :instanceId")
    protected abstract suspend fun deleteDevices(instanceId: String)

    @Query("DELETE FROM cache_state WHERE instanceId = :instanceId")
    protected abstract suspend fun deleteState(instanceId: String)

    private companion object {
        /** Stays well below SQLite's limit of bound variables per statement. */
        const val MAX_VARIABLES = 500
    }
}
