package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.data.chart.ChartRepository
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.model.ChartData
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.PlotDefinition
import io.github.kail3.fhemgo.core.model.PlotZoom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ChartTileLoaderTest {

    private val tile = DashboardTileId("tile")
    private val connection = MutableStateFlow(ConnectionState.Live)
    private var next: ChartResult = success("first")
    private var loads = 0
    private val charts = object : ChartRepository {
        override suspend fun load(name: String, zoom: PlotZoom?, offset: Int): ChartResult {
            loads++
            return next
        }
    }

    private fun TestScope.loader() = ChartTileLoader(charts, connection, now = { currentTime })

    private fun CoroutineScope.collect(
        loader: ChartTileLoader,
        into: MutableList<ChartResult?>,
        plot: String = "SVG_Climate",
        id: DashboardTileId = tile,
    ): Job = launch { loader.observe(id, plot).collect { into += it } }

    @Test
    fun `loads at once and then every five minutes`() = runTest {
        val shown = mutableListOf<ChartResult?>()
        val first = next
        backgroundScope.collect(loader(), shown)
        runCurrent()
        assertEquals(listOf(null, first), shown)

        next = success("second")
        advanceTimeBy(ChartTileLoader.RELOAD_MS + 1)

        assertEquals(listOf(null, first, next), shown)
    }

    @Test
    fun `waits for the connection and keeps the data without it`() = runTest {
        connection.value = ConnectionState.Syncing
        val shown = mutableListOf<ChartResult?>()
        backgroundScope.collect(loader(), shown)
        advanceTimeBy(ChartTileLoader.RELOAD_MS)
        assertEquals(0, loads)

        connection.value = ConnectionState.Live
        runCurrent()
        assertEquals(next, shown.last())

        connection.value = ConnectionState.Offline
        advanceTimeBy(2 * ChartTileLoader.RELOAD_MS)
        assertEquals(next, shown.last())
        assertEquals(1, loads)
    }

    @Test
    fun `keeps the data when a reload fails and tries again soon`() = runTest {
        val shown = mutableListOf<ChartResult?>()
        val first = next
        backgroundScope.collect(loader(), shown)
        runCurrent()

        next = ChartResult.NotConnected
        advanceTimeBy(ChartTileLoader.RELOAD_MS + 1)
        assertEquals(2, loads)
        assertEquals(first, shown.last())

        next = success("second")
        advanceTimeBy(ChartTileLoader.RETRY_MS)
        assertEquals(next, shown.last())
    }

    @Test
    fun `loads in manual mode only with each new load of the devices`() = runTest {
        connection.value = ConnectionState.Manual
        backgroundScope.collect(loader(), mutableListOf())
        advanceTimeBy(3 * ChartTileLoader.RELOAD_MS)
        assertEquals(1, loads)

        connection.value = ConnectionState.Syncing
        runCurrent()
        connection.value = ConnectionState.Manual
        runCurrent()
        assertEquals(2, loads)
    }

    @Test
    fun `does not load again when the tile comes back on screen soon`() = runTest {
        val loader = loader()
        val job = backgroundScope.collect(loader, mutableListOf())
        runCurrent()
        job.cancel()

        val shown = mutableListOf<ChartResult?>()
        advanceTimeBy(ChartTileLoader.FRESH_MS - 1)
        val again = backgroundScope.collect(loader, shown)
        runCurrent()
        assertEquals(listOf<ChartResult?>(next), shown)
        assertEquals(1, loads)
        again.cancel()

        // Later it shows the old data at once and loads again.
        advanceTimeBy(ChartTileLoader.FRESH_MS)
        backgroundScope.collect(loader, shown)
        runCurrent()
        assertEquals(2, loads)
    }

    @Test
    fun `does not mix up plots of the same name on different tiles`() = runTest {
        val loader = loader()
        backgroundScope.collect(loader, mutableListOf())
        runCurrent()

        val other = mutableListOf<ChartResult?>()
        backgroundScope.collect(loader, other, id = DashboardTileId("other"))
        runCurrent()

        assertEquals(null, other.first())
        assertEquals(2, loads)
    }

    private fun success(title: String): ChartResult = ChartResult.Success(
        ChartData(
            name = "SVG_Climate",
            title = title,
            definition = PlotDefinition(title = title, axes = emptyList(), lines = emptyList(), sources = emptyList()),
            zoom = PlotZoom.DAY,
            offset = 0,
            isFixed = false,
            from = LocalDateTime.of(2026, 12, 29, 0, 0),
            to = LocalDateTime.of(2026, 12, 30, 0, 0),
            series = emptyList(),
        ),
    )
}
