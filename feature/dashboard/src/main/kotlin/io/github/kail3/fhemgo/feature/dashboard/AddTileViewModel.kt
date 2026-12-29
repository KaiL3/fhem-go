package io.github.kail3.fhemgo.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.dashboard.DashboardRepository
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.displayName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the picker *Add tile* offers, and adding the choice to a dashboard (DSH-01). */
@HiltViewModel
class AddTileViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val devices: DeviceRepository,
) : ViewModel() {

    /** The devices of the instance by name. */
    val outlines: StateFlow<Map<String, DeviceOutline>> = devices.observeStructure()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    /** The readings of [device] by name. */
    fun readings(device: String): Flow<List<Reading>> = devices.observeDevice(device).map { known ->
        known?.readings?.values.orEmpty().sortedBy { it.name.lowercase() }
    }

    /** Adds a tile with [content] at the end of [dashboard]. */
    fun add(dashboard: DashboardId, content: TileContent) {
        viewModelScope.launch {
            val size = if (content is TileContent.Device) devices.tileSizeFor(content.name) else content.sizes.first()
            repository.addTile(dashboard, content, size)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** A device or plot in the picker. */
internal data class PickerEntry(val name: String, val displayName: String, val room: String?)

/**
 * The devices to pick from, or with [plots] the SVG plots, by display name.
 * [query] finds them by display name, name or room. Devices in the room
 * `hidden` appear only in a search, as they are usually helpers.
 */
internal fun pickerEntries(outlines: Collection<DeviceOutline>, plots: Boolean, query: String): List<PickerEntry> {
    val text = query.trim()
    return outlines.asSequence()
        .filter { (it.type == PLOT_TYPE) == plots }
        .filter { text.isNotEmpty() || RoomOutline.HIDDEN !in it.rooms }
        .map { PickerEntry(it.name, it.displayName(null), it.tileRoom()) }
        .filter { entry ->
            listOfNotNull(entry.displayName, entry.name, entry.room).any { it.contains(text, ignoreCase = true) }
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
        .toList()
}

private const val PLOT_TYPE = "SVG"
