package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.outline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime

/**
 * In-memory state of all devices of one instance (docs/03-architecture.md,
 * 3.4 and 3.11).
 *
 * Every device has its own [StateFlow], so an event redraws only the tile of
 * its device; [structure] changes only when devices are added, removed or
 * reloaded. The flow of a device stays the same across reconnects as long as
 * the device exists, so collectors do not have to resubscribe.
 *
 * Only the [SyncEngine] writes, apart from [restore] before the session
 * starts; reading is safe from any thread.
 */
class DeviceStore {

    private val lock = Any()
    private val devices = HashMap<String, MutableStateFlow<Device>>()
    private val outlines = MutableStateFlow<Map<String, DeviceOutline>>(emptyMap())

    /** Outline of every device by name. */
    val structure: StateFlow<Map<String, DeviceOutline>> = outlines.asStateFlow()

    /** Live state of [name], or null if no such device is known. */
    fun device(name: String): StateFlow<Device>? = synchronized(lock) { devices[name]?.asStateFlow() }

    /** Current values of all devices. */
    fun snapshot(): Map<String, Device> = synchronized(lock) { devices.mapValues { it.value.value } }

    /**
     * Shows the devices of the cache until the first snapshot replaces them
     * (INS-05). Does nothing once the store holds devices.
     */
    fun restore(cached: Collection<Device>) {
        synchronized(lock) {
            if (devices.isNotEmpty() || cached.isEmpty()) return
            cached.forEach { putLocked(it) }
            publishStructure()
        }
    }

    /** Replaces everything with a fresh `jsonlist2` result; devices that are gone are dropped. */
    internal fun replaceAll(snapshot: Collection<Device>) {
        synchronized(lock) {
            val names = snapshot.mapTo(HashSet()) { it.name }
            devices.keys.retainAll(names)
            snapshot.forEach { putLocked(it) }
            publishStructure()
        }
    }

    /** Adds a device or replaces it after a reload. */
    internal fun put(device: Device) {
        synchronized(lock) {
            putLocked(device)
            publishStructure()
        }
    }

    internal fun remove(name: String) {
        synchronized(lock) {
            if (devices.remove(name) != null) publishStructure()
        }
    }

    internal fun contains(name: String): Boolean = synchronized(lock) { name in devices }

    internal fun updateState(name: String, state: String) {
        flowOf(name)?.update { it.copy(state = state) }
    }

    /** Sets a reading; without [time], the previous timestamp is kept. */
    internal fun updateReading(name: String, reading: String, value: String, time: LocalDateTime?) {
        flowOf(name)?.update { device ->
            val previous = device.readings[reading]
            val updated = Reading(reading, value, time ?: previous?.time)
            if (updated == previous) device else device.copy(readings = device.readings + (reading to updated))
        }
    }

    internal fun readingTime(name: String, reading: String): LocalDateTime? =
        flowOf(name)?.value?.readings?.get(reading)?.time

    private fun flowOf(name: String): MutableStateFlow<Device>? = synchronized(lock) { devices[name] }

    private fun putLocked(device: Device) {
        val existing = devices[device.name]
        if (existing == null) devices[device.name] = MutableStateFlow(device) else existing.value = device
    }

    private fun publishStructure() {
        outlines.value = devices.mapValues { it.value.value.outline() }
    }
}
