package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.data.chart.ChartRepository
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.isConnected
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

/**
 * Loads the plots of the chart tiles in their own time range. A plot loads
 * while its tile is on screen: at once and then every five minutes, in manual
 * mode only with each new load of the devices. The last data stays, so that
 * a tile scrolled out of view or an interrupted connection does not blank it.
 *
 * Not thread-safe: collect the flows on one thread, as the screen does.
 *
 * @param now a clock in milliseconds that never goes back.
 */
internal class ChartTileLoader(
    private val charts: ChartRepository,
    private val connection: Flow<ConnectionState>,
    private val now: () -> Long,
) {
    private class Loaded(val plot: String, val result: ChartResult, val time: Long)

    /** By tile and not by plot: two instances can have plots of the same name. */
    private val loaded = HashMap<DashboardTileId, Loaded>()

    /** The newest result for [plot] on the tile [id]; null until there is one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(id: DashboardTileId, plot: String): Flow<ChartResult?> =
        connection.map { state -> state.takeIf { it.isConnected } }.distinctUntilChanged().transformLatest { state ->
            val last = loaded[id]?.takeIf { it.plot == plot }
            emit(last?.result)
            if (state == null) return@transformLatest
            val isFresh = last?.result is ChartResult.Success && now() - last.time < FRESH_MS
            if (isFresh) {
                if (state == ConnectionState.Manual) return@transformLatest
                delay(RELOAD_MS)
            }
            while (true) {
                val result = charts.load(plot, zoom = null, offset = 0)
                val shown = loaded[id]?.takeIf { it.plot == plot }?.result
                // Data that is a little old says more than an error message.
                if (result is ChartResult.Success || shown !is ChartResult.Success) {
                    loaded[id] = Loaded(plot, result, now())
                    emit(result)
                }
                if (state == ConnectionState.Manual) return@transformLatest
                delay(if (result is ChartResult.Success) RELOAD_MS else RETRY_MS)
            }
        }

    internal companion object {
        const val RELOAD_MS = 5 * 60_000L
        const val RETRY_MS = 60_000L

        /** Data younger than this is not loaded again when its tile comes back on screen. */
        const val FRESH_MS = 30_000L
    }
}
