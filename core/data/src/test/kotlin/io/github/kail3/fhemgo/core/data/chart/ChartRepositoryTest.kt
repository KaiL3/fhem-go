package io.github.kail3.fhemgo.core.data.chart

import io.github.kail3.fhemgo.core.data.FakeActiveInstanceStore
import io.github.kail3.fhemgo.core.data.FakeAppSettings
import io.github.kail3.fhemgo.core.data.FakeCredentialStore
import io.github.kail3.fhemgo.core.data.FakeDeviceCache
import io.github.kail3.fhemgo.core.data.FakeInstanceRepository
import io.github.kail3.fhemgo.core.data.FakeLocalNetworkAccess
import io.github.kail3.fhemgo.core.data.FakeNetworkMonitor
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.data.testInstance
import io.github.kail3.fhemgo.core.fhem.session.SessionTimings
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.model.PlotZoom
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ChartRepositoryTest {

    private val server = FakeFhemServer()
    private val okHttp = OkHttpClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val manager = SessionManager(
        repository = FakeInstanceRepository(testInstance("home", server.baseUrl.toString())),
        activeInstanceStore = FakeActiveInstanceStore(),
        credentials = FakeCredentialStore(),
        httpClient = okHttp,
        networkMonitor = FakeNetworkMonitor(),
        deviceCache = FakeDeviceCache(),
        settings = FakeAppSettings(),
        localNetwork = FakeLocalNetworkAccess(),
        scope = scope,
        pauseGrace = 300.milliseconds,
        timings = SessionTimings(probeTimeout = 2.seconds, staggerDelay = 100.milliseconds, initialBackoff = 50.milliseconds, maxBackoff = 200.milliseconds, jitter = 0.0),
    )
    private val charts = SessionChartRepository(manager)

    @Before
    fun setUp() {
        server.jsonList2 = JSONLIST
        server.files = mapOf("gplot/climate.gplot" to GPLOT)
        server.commandHandler = { command ->
            when {
                command.startsWith("get FileLog_Climate CURRENT - ") ->
                    "2026-12-14_08:00:00 20.5\n2026-12-14_09:00:00 21\n#4:Outdoor.temperature\\x3a::\n" +
                        "2026-12-14_08:00:00 60\n#4:Outdoor.humidity\\x3a::\n"
                command.startsWith("get Window ") -> "Unknown argument CURRENT, choose one of status"
                else -> ""
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private suspend fun goLive() {
        manager.switchTo(InstanceId("home"))
        manager.resume()
        withTimeout(5.seconds) { manager.connectionState.first { it == ConnectionState.Live } }
    }

    @Test
    fun `loads a plot with its data`() = runBlocking<Unit> {
        goLive()
        val result = charts.load("SVG_Climate", PlotZoom(PlotZoom.Unit.Week), -1)

        val data = (result as ChartResult.Success).data
        assertEquals("Outside: 21 °C", data.title)
        assertEquals(listOf("y1", "y2"), data.definition.axes.map { it.id })
        assertEquals(listOf("Temperature", "Humidity"), data.definition.lines.map { it.title })
        assertArrayEquals(doubleArrayOf(20.5, 21.0), data.series[0].values, 0.0)
        assertArrayEquals(doubleArrayOf(60.0), data.series[1].values, 0.0)
        assertEquals(PlotZoom(PlotZoom.Unit.Week), data.zoom)
        assertTrue(data.from.toLocalDate() < LocalDate.now().minusDays(6))

        val command = server.commands.single { it.startsWith("get FileLog_Climate") }
        val from = data.from.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm:ss"))
        assertTrue(command, command.startsWith("get FileLog_Climate CURRENT - $from "))
        assertTrue(command, command.endsWith(" 4:Outdoor.temperature\\x3a:: 4:Outdoor.humidity\\x3a::"))
    }

    @Test
    fun `uses fixedrange when no zoom is chosen`() = runBlocking<Unit> {
        goLive()
        val data = (charts.load("SVG_Climate", null, 0) as ChartResult.Success).data
        assertEquals(PlotZoom(PlotZoom.Unit.Day, 2), data.zoom)
        assertEquals(LocalDate.now().minusDays(2), data.from.toLocalDate())
        assertEquals(LocalDate.now().minusDays(1), data.to.toLocalDate())
    }

    @Test
    fun `reports what it cannot draw`() = runBlocking<Unit> {
        goLive()
        assertEquals(ChartResult.NotFound, charts.load("FileLog_Climate", null, 0))
        server.files = emptyMap()
        val missing = charts.load("SVG_Other", null, 0)
        assertTrue(missing.toString(), missing is ChartResult.Unsupported)
    }

    private companion object {
        val GPLOT = """
            set terminal png transparent size <SIZE> crop
            set title '<TL>'
            set ylabel "Temperature °C"
            set y2label "Humidity %"
            #FileLog 4:Outdoor.temperature\x3a::
            #FileLog 4:Outdoor.humidity\x3a::
            plot "<IN>" using 1:2 axes x1y1 title 'Temperature' ls l0 lw 1 with lines,\
                 "<IN>" using 1:2 axes x1y2 title 'Humidity' ls l1fill lw 1 with lines
        """.trimIndent()

        fun device(name: String, type: String, internals: String = "", attributes: String = "") = """
            {
              "Name": "$name",
              "PossibleSets": "",
              "PossibleAttrs": "",
              "Internals": { "NAME": "$name", "TYPE": "$type", "STATE": "active"$internals },
              "Readings": {},
              "Attributes": { $attributes }
            }
        """.trimIndent()

        val JSONLIST = """
            {
              "Arg": "",
              "Results": [
                ${device("FileLog_Climate", "FileLog")},
                ${device("SVG_Climate", "SVG", ", \"LOGDEVICE\": \"FileLog_Climate\", \"GPLOTFILE\": \"climate\", \"LOGFILE\": \"CURRENT\"",
                    "\"room\": \"Living\", \"fixedrange\": \"2day -1\", \"title\": \"\\\"Outside: \$data{currval1} °C\\\"\"")},
                ${device("SVG_Other", "SVG", ", \"LOGDEVICE\": \"FileLog_Climate\", \"GPLOTFILE\": \"missing\", \"LOGFILE\": \"CURRENT\"")}
              ],
              "totalResultsReturned": 3
            }
        """.trimIndent()
    }
}
