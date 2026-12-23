package io.github.kail3.fhemgo.feature.charts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.chart.ChartRepository
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.model.ChartEntry
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.PlotZoom
import io.github.kail3.fhemgo.core.model.displayName
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Charts of a room in the overview. */
data class ChartGroup(val room: String, val charts: List<ChartEntry>)

/** What a chart screen shows; [zoom] null means the plot's own `fixedrange`. */
data class ChartUiState(
    val zoom: PlotZoom? = null,
    val offset: Int = 0,
    val loading: Boolean = true,
    val result: ChartResult? = null,
    val hidden: Set<Int> = emptySet(),
)

/** Chart overview and plots (CHT-01…04); one instance serves all chart screens. */
@HiltViewModel
class ChartsViewModel @Inject constructor(
    devices: DeviceRepository,
    private val charts: ChartRepository,
    settings: AppSettings,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionState> = devices.connectionState

    /** Each y axis in a panel of its own instead of the second axis on the right. */
    val axisPanels: StateFlow<Boolean> = settings.chartAxisPanels

    /** SVG plots grouped by room in FHEMWEB's order; null until the structure is known. */
    val overview: StateFlow<List<ChartGroup>?> = combine(devices.observeHome(), devices.observeStructure()) { home, structure ->
        home.rooms.filter { it.charts.isNotEmpty() }.map { room ->
            ChartGroup(
                room = room.name,
                charts = room.charts.map { name ->
                    val outline = structure[name]
                    ChartEntry(name, outline?.displayName(room.name) ?: name, outline?.rooms.orEmpty())
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val states = HashMap<String, MutableStateFlow<ChartUiState>>()
    private val jobs = HashMap<String, Job>()

    fun state(name: String): StateFlow<ChartUiState> = flow(name).asStateFlow()

    /** A chart screen opens: fresh state with the plot's own time range. */
    fun open(name: String) {
        flow(name).value = ChartUiState()
        load(name, force = true)
    }

    /** Loads the plot unless it is loaded or loading; [force] reloads it. */
    fun load(name: String, force: Boolean = false) {
        val flow = flow(name)
        if (!force && (flow.value.result is ChartResult.Success || jobs[name]?.isActive == true)) return
        jobs[name]?.cancel()
        flow.update { it.copy(loading = true) }
        val request = flow.value
        jobs[name] = viewModelScope.launch {
            val result = charts.load(name, request.zoom, request.offset)
            flow.update { current ->
                // A newer request may have changed zoom or offset meanwhile.
                if (current.zoom != request.zoom || current.offset != request.offset) current else current.copy(loading = false, result = result)
            }
        }
    }

    fun setZoom(name: String, zoom: PlotZoom) {
        flow(name).update { it.copy(zoom = zoom, offset = 0) }
        load(name, force = true)
    }

    fun page(name: String, delta: Int) {
        flow(name).update { current ->
            val zoom = current.zoom ?: (current.result as? ChartResult.Success)?.data?.zoom
            current.copy(zoom = zoom, offset = current.offset + delta)
        }
        load(name, force = true)
    }

    fun toggleLine(name: String, line: Int) {
        flow(name).update { it.copy(hidden = if (line in it.hidden) it.hidden - line else it.hidden + line) }
    }

    fun soloLine(name: String, line: Int) {
        val count = (flow(name).value.result as? ChartResult.Success)?.data?.definition?.lines?.size ?: return
        flow(name).update { current ->
            val solo = (0 until count).toSet() - line
            current.copy(hidden = if (current.hidden == solo) emptySet() else solo)
        }
    }

    private fun flow(name: String): MutableStateFlow<ChartUiState> = states.getOrPut(name) { MutableStateFlow(ChartUiState()) }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
