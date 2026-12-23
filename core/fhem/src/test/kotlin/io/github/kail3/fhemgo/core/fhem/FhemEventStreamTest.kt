package io.github.kail3.fhemgo.core.fhem

import app.cash.turbine.test
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class FhemEventStreamTest {

    private val server = FakeFhemServer()
    private val okHttp = OkHttpClient()

    @AfterEach
    fun tearDown() {
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private fun stream(
        credentials: FhemCredentials? = null,
        rolloverBytes: Long = FhemEventStream.ROLLOVER_BYTES,
        idleTimeout: Duration = FhemEventStream.LONG_POLL_IDLE_TIMEOUT,
    ) = FhemEventStream(
        endpoint = FhemEndpoint(server.baseUrl, credentials),
        httpClient = okHttp,
        ioDispatcher = Dispatchers.IO,
        clock = { NOW_MILLIS },
        rolloverBytes = rolloverBytes,
        longPollIdleTimeout = idleTimeout,
    )

    @Test
    fun `opens a WebSocket with FHEMWEB's inform parameters`() = runTest {
        server.initialEventLines = listOf(LIGHT_ON)

        stream().events(filter = "room=LivingRoom", since = 1_797_285_000).test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val request = server.requests.single()
        assertTrue(request.isWebSocket)
        assertEquals("/fhem", request.path)
        assertEquals("1", request.parameters["XHR"])
        assertEquals("$NOW_MILLIS", request.parameters["timestamp"])
        assertEquals(
            mapOf("type" to "status", "filter" to "room=LivingRoom", "since" to "1797285000", "fmt" to "JSON"),
            request.inform,
        )
    }

    @Test
    fun `reports the opened stream even without initial lines`() = runTest {
        stream().events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(mapOf("type" to "status", "filter" to ".*", "fmt" to "JSON"), server.requests.single().inform)
    }

    @Test
    fun `delivers the initial block and every notification as one batch`() = runTest {
        server.initialEventLines = listOf(LIGHT_ON, LIGHT_STATE, LIGHT_STATE_TS)

        stream().events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(
                batch(
                    lightOn,
                    FhemEvent.ReadingChanged("Light_LR", "state", "on"),
                    FhemEvent.ReadingTimestamp("Light_LR", "state", "2026-12-14 15:30:12"),
                ),
                awaitItem(),
            )

            server.pushEvents(TEMPERATURE)
            assertEquals(batch(temperature), awaitItem())

            server.pushEvents(*ATTRIBUTE_NOTIFICATION)
            assertEquals(batch(*attributeNotification), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `fails with EventStreamClosedException when FHEMWEB closes the WebSocket`() = runTest {
        stream().events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertTrue(eventually { server.openEventStreams == 1 })
            server.restart()
            assertInstanceOf(EventStreamClosedException::class.java, awaitError())
        }
    }

    @Test
    fun `closes the WebSocket when the collector stops`() = runTest {
        stream().events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertTrue(eventually { server.openEventStreams == 1 })
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(eventually { server.openEventStreams == 0 })
    }

    @Test
    fun `falls back to long polling and stays with it`() = runTest {
        server.webSocketSupported = false
        server.initialEventLines = listOf(LIGHT_ON)
        val stream = stream()

        stream.events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            server.pushEvents(*ATTRIBUTE_NOTIFICATION)
            assertEquals(batch(*attributeNotification), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        stream.events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(listOf(true, false, false), server.requests.map { it.isWebSocket })
        assertEquals("status", server.requests.last().inform["type"])
    }

    @Test
    fun `fails with EventStreamClosedException when FHEMWEB ends the long poll`() = runTest {
        server.webSocketSupported = false

        stream().events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertTrue(eventually { server.openEventStreams == 1 })
            server.closeEventStreams()
            assertInstanceOf(EventStreamClosedException::class.java, awaitError())
        }
    }

    @Test
    fun `replaces the long poll after the byte limit without a gap`() = runTest {
        server.webSocketSupported = false
        server.initialEventLines = listOf(LIGHT_ON)

        stream(rolloverBytes = 200).events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            server.pushEvents(LONG_EVENT)
            assertEquals(batch(FhemEvent.ReadingChanged("Display", "text", "x".repeat(200))), awaitItem())
            // The successor opened before the old request was closed; its initial state arrives again.
            assertEquals(batch(lightOn), awaitItem())
            server.pushEvents(TEMPERATURE)
            assertEquals(batch(temperature), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val longPolls = server.requests.filterNot { it.isWebSocket }
        assertEquals(2, longPolls.size)
        assertFalse("since" in longPolls[0].inform)
        assertEquals("${NOW_MILLIS / 1000 - FhemEventStream.SINCE_MARGIN_SECONDS}", longPolls[1].inform["since"])
    }

    @Test
    fun `replaces a silent long poll`() = runTest {
        server.webSocketSupported = false
        server.initialEventLines = listOf(LIGHT_ON)

        stream(idleTimeout = 300.milliseconds).events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            assertEquals(batch(lightOn), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(server.requests.count { !it.isWebSocket } >= 2)
    }

    @Test
    fun `reports a rejected login`() = runTest {
        server.login = FakeFhemServer.Login("app", "secret")

        stream(FhemCredentials("app", "wrong")).events().test {
            val error = assertInstanceOf(FhemAuthException::class.java, awaitError())
            assertEquals("FHEM: login required", error.realm)
        }
    }

    @Test
    fun `authenticates the WebSocket handshake`() = runTest {
        server.login = FakeFhemServer.Login("app", "secret")

        stream(FhemCredentials("app", "secret")).events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(server.requests.single().isWebSocket)
    }

    @Test
    fun `rejects filters that would break the inform parameter`() {
        assertThrows<IllegalArgumentException> { stream().events(filter = "a;since=1") }
        assertThrows<IllegalArgumentException> { stream().events(filter = " ") }
    }

    /** Waits in real time, because the server works on its own threads. */
    private fun eventually(condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (System.nanoTime() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    private fun batch(vararg events: FhemEvent) = StreamUpdate.Events(events.toList())

    private companion object {
        const val NOW_MILLIS = 1_797_285_720_000L

        const val LIGHT_ON = """["Light_LR","on","<div>on</div>"]"""
        const val LIGHT_STATE = """["Light_LR-state","on","on"]"""
        const val LIGHT_STATE_TS = """["Light_LR-state-ts","2026-12-14 15:30:12","2026-12-14 15:30:12"]"""
        const val TEMPERATURE = """["Thermo_LR-measured-temp","21.4","21.4"]"""
        val LONG_EVENT = """["Display-text","${"x".repeat(200)}",""]"""

        /** What FW_Notify writes for `attr Light_LR room Garden`: note the `STATE` of global. */
        val ATTRIBUTE_NOTIFICATION = arrayOf(
            """["#FHEMWEB:WEB","$('#saveCheck').css('visibility','visible')",""]""",
            """["Light_LR","no definition","<div>on</div>"]""",
            """["Light_LR-a-room","Garden","Garden"]""",
            """["Light_LR-a-room-ts","2026-12-14 15:31:00","2026-12-14 15:31:00"]""",
        )

        val lightOn = FhemEvent.StateChanged("Light_LR", "on", "<div>on</div>")
        val temperature = FhemEvent.ReadingChanged("Thermo_LR", "measured-temp", "21.4")
        val attributeNotification = arrayOf(
            FhemEvent.BrowserScript("WEB"),
            FhemEvent.StateChanged("Light_LR", "no definition", "<div>on</div>"),
            FhemEvent.AttributeChanged("Light_LR", "room", "Garden"),
        )
    }
}
