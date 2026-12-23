package io.github.kail3.fhemgo.core.data.cache

import io.github.kail3.fhemgo.core.data.database.CacheStateEntity
import io.github.kail3.fhemgo.core.data.database.DeviceCacheDao
import io.github.kail3.fhemgo.core.data.database.DeviceCacheEntity
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject

/** Devices of an instance as they were last known, and since when. */
data class CachedDevices(val devices: List<Device>, val confirmedAt: Instant?)

/**
 * The last known devices per instance (INS-05), so that the app shows them
 * right away after a start or a switch, marked as stale until the session is
 * live (docs/03-architecture.md, 3.5 and 3.6).
 */
interface DeviceCache {

    /** @return null if nothing is cached for [id]. */
    suspend fun load(id: InstanceId): CachedDevices?

    /**
     * Stores [changed] devices and forgets [removed] ones; [confirmedAt]
     * records when they were known to match FHEM, null keeps the previous time.
     */
    suspend fun write(id: InstanceId, changed: Collection<Device>, removed: Collection<String>, confirmedAt: Instant?)

    suspend fun clear(id: InstanceId)
}

class RoomDeviceCache @Inject constructor(private val dao: DeviceCacheDao) : DeviceCache {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(id: InstanceId): CachedDevices? {
        val rows = dao.devices(id.value)
        if (rows.isEmpty()) return null
        // A row written by an older app version that cannot be read any more is skipped;
        // the next snapshot replaces it.
        val devices = rows.mapNotNull { row ->
            try {
                json.decodeFromString(Device.serializer(), row.json)
            } catch (e: SerializationException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        return CachedDevices(devices, dao.state(id.value)?.confirmedAt?.let(Instant::ofEpochMilli))
    }

    override suspend fun write(id: InstanceId, changed: Collection<Device>, removed: Collection<String>, confirmedAt: Instant?) {
        val now = System.currentTimeMillis()
        val rows = changed.map { DeviceCacheEntity(id.value, it.name, json.encodeToString(Device.serializer(), it), now) }
        dao.write(id.value, rows, removed, confirmedAt?.let { CacheStateEntity(id.value, it.toEpochMilli()) })
    }

    override suspend fun clear(id: InstanceId) = dao.clear(id.value)
}
