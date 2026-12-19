package de.kail3.fhem.go.feature.dashboard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.go.core.data.dashboard.DashboardRepository
import de.kail3.fhem.go.core.data.device.CommandResult
import de.kail3.fhem.go.core.data.device.DeviceRepository
import de.kail3.fhem.go.core.designsystem.component.CommandFeedback
import de.kail3.fhem.go.core.model.ConnectionState
import de.kail3.fhem.go.core.model.Dashboard
import de.kail3.fhem.go.core.model.DashboardId
import de.kail3.fhem.go.core.model.DashboardTileId
import de.kail3.fhem.go.core.model.DeviceCommand
import de.kail3.fhem.go.core.model.DeviceOutline
import de.kail3.fhem.go.core.model.DevicePresentation
import de.kail3.fhem.go.core.model.RoomOutline
import de.kail3.fhem.go.core.model.TileSize
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The favourite dashboards of the active instance with their device tiles; managing them (DSH-01…03). */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val devices: DeviceRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    /** Null until the dashboards of the active instance are read. */
    val dashboards: StateFlow<List<Dashboard>?> = repository.observeDashboards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The dashboard the user picked with a chip; kept across configuration changes. */
    private val selected = savedState.getStateFlow<String?>(KEY_SELECTED, null)

    /** The dashboard on screen; null without dashboards. */
    val shown: StateFlow<Dashboard?> = combine(dashboards, selected) { list, id ->
        list?.let { shownDashboard(it, id?.let(::DashboardId)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The devices of the instance by name: tells a device that is gone from one that is still loading. */
    val outlines: StateFlow<Map<String, DeviceOutline>> = devices.observeStructure()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val connectionState: StateFlow<ConnectionState> = devices.connectionState

    val pendingCommands: StateFlow<Map<String, DeviceCommand>> = devices.pendingCommands

    private val feedbackChannel = Channel<CommandFeedback>(Channel.BUFFERED)
    val feedback: Flow<CommandFeedback> = feedbackChannel.receiveAsFlow()

    /** A dashboard is not a room: tiles show the device's plain display name. */
    fun presentation(name: String): Flow<DevicePresentation?> = devices.observePresentation(name, room = null)

    fun select(id: DashboardId) {
        savedState[KEY_SELECTED] = id.value
    }

    fun send(command: DeviceCommand) {
        viewModelScope.launch { devices.send(command).toFeedback()?.let { feedbackChannel.send(it) } }
    }

    /** Removes the tile of a device that no longer exists in FHEM. */
    fun removeTile(id: DashboardTileId) {
        viewModelScope.launch { repository.removeTile(id) }
    }

    /** Creates a dashboard at the end and shows it. */
    fun create(name: String) {
        viewModelScope.launch { repository.create(name)?.let(::select) }
    }

    fun rename(id: DashboardId, name: String) {
        viewModelScope.launch { repository.rename(id, name) }
    }

    /** Deletes the dashboard with its tiles; the start page, or the first one, takes its place. */
    fun delete(id: DashboardId) {
        viewModelScope.launch { repository.delete(id) }
    }

    /** Makes [dashboard] the start page of the instance, or, if it is already, the room overview again (DSH-03). */
    fun toggleStart(dashboard: Dashboard) {
        viewModelScope.launch { repository.setStart(if (dashboard.isStart) null else dashboard.id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_SELECTED = "selectedDashboard"
    }
}

/**
 * The dashboard to show: the one the user picked, otherwise the start page
 * (DSH-03), otherwise the first one. A pick from another instance no longer
 * matches, so an instance switch shows the start page of the new one.
 */
internal fun shownDashboard(dashboards: List<Dashboard>, selected: DashboardId?): Dashboard? =
    dashboards.firstOrNull { it.id == selected } ?: dashboards.firstOrNull { it.isStart } ?: dashboards.firstOrNull()

/** Grid columns a tile spans: as many as its size, at most a whole line (docs/05-ui-ux.md, 5.9). */
internal fun TileSize.span(maxColumns: Int): Int = columns.coerceIn(1, maxOf(1, maxColumns))

/** What the tile of a device shows. */
internal sealed interface DeviceTileState {
    data object Loading : DeviceTileState

    /** FHEM sent its devices and this one is not among them: renamed or deleted. */
    data object Missing : DeviceTileState

    data class Shown(val presentation: DevicePresentation) : DeviceTileState
}

internal fun deviceTileState(
    name: String,
    outlines: Map<String, DeviceOutline>,
    presentation: DevicePresentation?,
): DeviceTileState = when {
    presentation != null -> DeviceTileState.Shown(presentation)
    outlines.isNotEmpty() && name !in outlines -> DeviceTileState.Missing
    else -> DeviceTileState.Loading
}

/** The room shown on a 1×1 tile: the device's first room that FHEMWEB shows. */
internal fun DeviceOutline.tileRoom(): String? = rooms.firstOrNull { it != RoomOutline.HIDDEN }

internal fun CommandResult.toFeedback(): CommandFeedback? = when (this) {
    CommandResult.Done -> null
    is CommandResult.Message -> CommandFeedback.Message(text)
    CommandResult.NotConnected -> CommandFeedback.NotConnected
    is CommandResult.Failed -> CommandFeedback.Failed
}
