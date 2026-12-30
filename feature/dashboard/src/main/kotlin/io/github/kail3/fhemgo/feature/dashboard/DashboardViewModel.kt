package io.github.kail3.fhemgo.feature.dashboard

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.chart.ChartRepository
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.data.dashboard.DashboardRepository
import io.github.kail3.fhemgo.core.data.device.CommandResult
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedback
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import io.github.kail3.fhemgo.core.model.displayName
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The favourite dashboards of the active instance with their tiles;
 * managing and arranging them (DSH-01…03).
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val devices: DeviceRepository,
    charts: ChartRepository,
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

    private val chartTiles = ChartTileLoader(charts, devices.connectionState, SystemClock::elapsedRealtime)

    private val progress = MutableStateFlow<Map<DashboardTileId, CommandProgress>>(emptyMap())

    /** The command tiles that are sending their command or have just sent it. */
    internal val commandProgress: StateFlow<Map<DashboardTileId, CommandProgress>> = progress.asStateFlow()

    private val feedbackChannel = Channel<CommandFeedback>(Channel.BUFFERED)
    val feedback: Flow<CommandFeedback> = feedbackChannel.receiveAsFlow()

    private val removedChannel = Channel<RemovedTile>(Channel.BUFFERED)

    /** Each removed tile, for *Undo*. */
    val removed: Flow<RemovedTile> = removedChannel.receiveAsFlow()

    /** A dashboard is not a room: tiles show the device's plain display name. */
    fun presentation(name: String): Flow<DevicePresentation?> = devices.observePresentation(name, room = null)

    /** [reading] of [device] with the name to show for the device; null while the device is unknown. */
    internal fun reading(device: String, reading: String): Flow<ReadingValue?> = devices.observeDevice(device)
        .map { it?.let { known -> ReadingValue(known.displayName(null), known.readings[reading]) } }
        .distinctUntilChanged()

    /** The data for a chart tile, loaded while the flow is collected; null until there is any. */
    fun chart(tile: DashboardTileId, plot: String): Flow<ChartResult?> = chartTiles.observe(tile, plot)

    fun select(id: DashboardId) {
        savedState[KEY_SELECTED] = id.value
    }

    fun send(command: DeviceCommand) {
        viewModelScope.launch { devices.send(command).toFeedback()?.let { feedbackChannel.send(it) } }
    }

    /** Sends the command of a command tile, unless the last tap on it is still on its way. */
    fun sendTileCommand(tile: DashboardTileId, content: TileContent.Command) {
        if (progress.value[tile] == CommandProgress.Sending) return
        progress.update { it + (tile to CommandProgress.Sending) }
        viewModelScope.launch {
            val feedback = devices.sendLine(content.command).toFeedback()
            if (feedback == null) {
                progress.update { it + (tile to CommandProgress.Sent) }
                delay(SENT_MS)
                // A second tap meanwhile has a progress of its own.
                progress.update { if (it[tile] == CommandProgress.Sent) it - tile else it }
            } else {
                progress.update { it - tile }
                feedbackChannel.send(feedback)
            }
        }
    }

    /** Adds a command tile at the end of [dashboard]. */
    fun addCommand(dashboard: DashboardId, content: TileContent.Command) {
        viewModelScope.launch { repository.addTile(dashboard, content, content.sizes.first()) }
    }

    fun changeCommand(tile: DashboardTileId, content: TileContent.Command) {
        viewModelScope.launch { repository.changeTile(tile, content) }
    }

    /** Removes [tile] from [dashboard]; [undo] puts it back. */
    fun removeTile(dashboard: Dashboard, tile: DashboardTile) {
        val index = dashboard.tiles.indexOfFirst { it.id == tile.id }
        if (index < 0) return
        viewModelScope.launch {
            repository.removeTile(tile.id)
            removedChannel.send(RemovedTile(dashboard.id, tile, index))
        }
    }

    /** Puts a removed tile back where it was. */
    fun undo(removed: RemovedTile) {
        viewModelScope.launch {
            repository.addTile(removed.dashboard, removed.tile.content, removed.tile.size, removed.index)
        }
    }

    /** Moves [tile] to [toIndex] among all tiles of [dashboard] (DSH-02). */
    fun moveTile(dashboard: DashboardId, tile: DashboardTileId, toIndex: Int) {
        viewModelScope.launch { repository.moveTile(dashboard, tile, toIndex) }
    }

    /** Switches a tile to the other one of its two sizes (DSH-02). */
    fun resizeTile(tile: DashboardTile) {
        viewModelScope.launch { repository.resizeTile(tile.id, tile.otherSize) }
    }

    /** Moves the dashboard [by] places along the chips: -1 to the left, 1 to the right. */
    fun moveDashboard(id: DashboardId, by: Int) {
        val list = dashboards.value ?: return
        val index = list.indexOfFirst { it.id == id }
        if (index < 0 || index + by !in list.indices) return
        viewModelScope.launch { repository.move(id, index + by) }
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

        /** How long a command tile shows that its command was sent. */
        const val SENT_MS = 2_000L
        const val KEY_SELECTED = "selectedDashboard"
    }
}

/** A tile removed from [dashboard] at [index], kept for *Undo*. */
class RemovedTile internal constructor(
    internal val dashboard: DashboardId,
    internal val tile: DashboardTile,
    internal val index: Int,
)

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

/** A reading as its tile shows it; [reading] is null if the device does not have it. */
internal data class ReadingValue(val deviceName: String, val reading: Reading?)

/** What to call a tile: for TalkBack in the edit mode and when FHEM no longer has what it shows. */
internal fun TileContent.label(outlines: Map<String, DeviceOutline>): String {
    fun displayName(name: String) = outlines[name]?.displayName(null) ?: name
    return when (this) {
        is TileContent.Device -> displayName(name)
        is TileContent.Reading -> "${displayName(device)}: $reading"
        is TileContent.Chart -> displayName(plot)
        is TileContent.Command -> label
    }
}

/** The room shown on a 1×1 tile: the device's first room that FHEMWEB shows. */
internal fun DeviceOutline.tileRoom(): String? = rooms.firstOrNull { it != RoomOutline.HIDDEN }

internal fun CommandResult.toFeedback(): CommandFeedback? = when (this) {
    CommandResult.Done -> null
    is CommandResult.Message -> CommandFeedback.Message(text)
    CommandResult.NotConnected -> CommandFeedback.NotConnected
    is CommandResult.Failed -> CommandFeedback.Failed
}
