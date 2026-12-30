package io.github.kail3.fhemgo.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.dashboard.DashboardRepository
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Puts a device on dashboards of the active instance or takes it off them (DSH-04). */
@HiltViewModel
class AddToDashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val devices: DeviceRepository,
) : ViewModel() {

    /** Null until the dashboards of the active instance are read. */
    val dashboards: StateFlow<List<Dashboard>?> = repository.observeDashboards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The devices by name, for the display name of the device. */
    val outlines: StateFlow<Map<String, DeviceOutline>> = devices.observeStructure()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    /** One change after the other, so that a quick second tap sees the outcome of the first. */
    private val changes = Mutex()

    /** Adds [device] to [dashboard] at the end, or removes it if it is there already. */
    fun toggle(dashboard: DashboardId, device: String) {
        viewModelScope.launch {
            changes.withLock {
                val current = repository.observeDashboards().first().firstOrNull { it.id == dashboard }
                    ?: return@withLock
                val tiles = current.tilesOf(device)
                if (tiles.isEmpty()) {
                    repository.addTile(dashboard, TileContent.Device(device), devices.tileSizeFor(device))
                } else {
                    tiles.forEach { repository.removeTile(it.id) }
                }
            }
        }
    }

    /** Creates a dashboard called [name] with [device] on it. */
    fun createWith(name: String, device: String) {
        viewModelScope.launch {
            changes.withLock {
                val id = repository.create(name) ?: return@withLock
                repository.addTile(id, TileContent.Device(device), devices.tileSizeFor(device))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** [defaultTileSize] for [device] as FHEM describes it now. */
internal suspend fun DeviceRepository.tileSizeFor(device: String): TileSize = defaultTileSize(
    withTimeoutOrNull(PRESENTATION_TIMEOUT_MS) { observePresentation(device, room = null).first() },
)

private const val PRESENTATION_TIMEOUT_MS = 1_000L

/** The tiles of [device] on this dashboard; usually one. */
internal fun Dashboard.tilesOf(device: String): List<DashboardTile> =
    tiles.filter { (it.content as? TileContent.Device)?.name == device }

/**
 * The size of a new device tile (docs/05-ui-ux.md, 5.3.3). A 1×1 tile has no
 * controls: a tap runs FHEMWEB's icon command. It is enough for a device
 * without controls, or with just an on/off switch whose job that tap does.
 * Every other device gets 2×1, the row of the room view with its sliders,
 * shutter keys and buttons. Unknown devices get 1×1.
 */
internal fun defaultTileSize(presentation: DevicePresentation?): TileSize {
    if (presentation == null) return TileSize.Small
    val switchOnly = presentation.titleControls.all { it is Control.Toggle } &&
        (presentation.titleControls.isEmpty() || presentation.iconAction is IconAction.Send)
    return if (presentation.controlRows.isEmpty() && switchOnly) TileSize.Small else TileSize.Wide
}
