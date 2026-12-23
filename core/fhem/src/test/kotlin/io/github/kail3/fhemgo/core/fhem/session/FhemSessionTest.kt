package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.FhemAuthException
import io.github.kail3.fhemgo.core.fhem.FhemCredentials
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemRedirectException
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.net.ServerSocket
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Timeout(30)
class FhemSessionTest {

    private val server = FakeFhemServer()
    private val okHttp = OkHttpClient()

    private val timings = SessionTimings(
        probeTimeout = 2.seconds,
        staggerDelay = 100.milliseconds,
        initialBackoff = 50.milliseconds,
        maxBackoff = 200.milliseconds,
        jitter = 0.0,
    )

    @AfterEach
    fun tearDown() {
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private fun session(vararg endpoints: FhemEndpoint = arrayOf(FhemEndpoint(server.baseUrl))) =
        FhemSession(endpoints.toList(), okHttp, timings)

    /** Runs the session in the background of [block] and stops it, and any helper [block] launched, afterwards. */
    private fun withRunning(
        session: FhemSession,
        mode: SyncMode = SyncMode.Live,
        block: suspend CoroutineScope.() -> Unit,
    ) = runBlocking<Unit> {
        val job = launch(Dispatchers.Default) { session.run(mode) }
        try {
            block()
        } finally {
            job.cancelAndJoin()
            coroutineContext.cancelChildren()
        }
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T = withTimeout(5.seconds) { first(predicate) }

    /** Records every state, including short-lived ones a later `first` would miss. */
    private fun CoroutineScope.recordStates(session: FhemSession): List<ConnectionState> {
        val states = CopyOnWriteArrayList<ConnectionState>()
        launch(Dispatchers.Unconfined) { session.state.collect { states += it } }
        return states
    }

    /**
     * Records [FhemSession.lastError] each time the state turns Live, in the very
     * moment it does, as a collector on another thread may see it.
     */
    private fun CoroutineScope.recordErrorsWhenLive(session: FhemSession): List<Exception?> {
        val errors = CopyOnWriteArrayList<Exception?>()
        launch(Dispatchers.Unconfined) {
            session.state.collect { if (it == ConnectionState.Live) errors += session.lastError.value }
        }
        return errors
    }

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(5.seconds) {
        while (!condition()) delay(20.milliseconds)
    }

    @Test
    fun `connects, loads all devices and goes live`() {
        val session = session()
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }

            assertEquals(18, session.devices.structure.value.size)
            assertEquals(server.baseUrl, session.endpoint.value?.baseUrl)
            assertNull(session.lastError.value)
            val kinds = server.requests.map {
                when {
                    it.isWebSocket -> "stream"
                    it.method == "POST" -> it.parameters["cmd"]
                    else -> it.method
                }
            }
            assertEquals(listOf("GET", "stream", "jsonlist2"), kinds)
        }
    }

    @Test
    fun `applies events and sends commands while live`() {
        val session = session()
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }

            server.pushEvents("""["Radio_Volume","42","<div>42</div>"]""")
            session.devices.device("Radio_Volume")!!.await { it.state == "42" }

            assertNull(session.withConnection { it.setValue("Radio_Volume", "40") })
            assertEquals("set Radio_Volume 40", server.commands.last())
        }
    }

    @Test
    fun `refuses commands without a connection`() = runBlocking<Unit> {
        assertThrows<NotConnectedException> { session().withConnection { it.set("Lamp", "on") } }
    }

    @Test
    fun `reconnects after the stream drops and keeps the devices`() {
        val session = session()
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }
            val volume = session.devices.device("Radio_Volume")!!
            val states = recordStates(session)

            server.restart()
            eventually { server.commands.count { it == "jsonlist2" } == 2 }
            session.state.await { it == ConnectionState.Live }

            assertEquals(ConnectionState.Reconnecting, states.first { it != ConnectionState.Live })
            assertEquals(volume.value, session.devices.device("Radio_Volume")!!.value)
        }
    }

    @Test
    fun `waits after a rejected login until asked to retry`() {
        server.login = FakeFhemServer.Login("app", "secret")
        val session = session(FhemEndpoint(server.baseUrl, FhemCredentials("app", "wrong")))
        withRunning(session) {
            val errorsWhenLive = recordErrorsWhenLive(session)
            session.state.await { it == ConnectionState.AuthFailed }
            assertInstanceOf(FhemAuthException::class.java, session.lastError.value)
            val attempts = server.requests.size
            delay(500.milliseconds)
            assertEquals(attempts, server.requests.size)

            // The administrator removes the login requirement.
            server.login = null
            session.reconnectNow()
            session.state.await { it == ConnectionState.Live }
            assertNull(session.lastError.value)
            // Whoever reacts to Live at once must not see the old error either.
            eventually { errorsWhenLive.isNotEmpty() }
            assertEquals(listOf(null), errorsWhenLive)
        }
    }

    @Test
    fun `is offline and keeps trying while no endpoint answers`() {
        // Accepts connections and closes them at once, counting the attempts.
        val attempts = AtomicInteger()
        ServerSocket(0).use { socket ->
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    runCatching { socket.accept().close() }.onSuccess { attempts.incrementAndGet() }
                }
            }
            val session = session(FhemEndpoint.parse("http://127.0.0.1:${socket.localPort}/fhem"))
            withRunning(session) {
                session.state.await { it == ConnectionState.Offline }
                assertInstanceOf(IOException::class.java, session.lastError.value)
                eventually { attempts.get() >= 3 }
            }
        }
    }

    @Test
    fun `records until when the devices were confirmed before it leaves Live`() {
        val session = session()
        withRunning(session) {
            // Read in the very moment the state changes, as another thread may read it.
            val confirmedWhenLeaving = CopyOnWriteArrayList<Instant?>()
            launch(Dispatchers.Unconfined) {
                var wasLive = false
                session.state.collect { state ->
                    if (wasLive && state != ConnectionState.Live) confirmedWhenLeaving += session.confirmedAt.value
                    wasLive = state == ConnectionState.Live
                }
            }
            session.state.await { it == ConnectionState.Live }
            assertNull(session.confirmedAt.value)
            val before = Instant.now()

            server.closeEventStreams()

            eventually { confirmedWhenLeaving.isNotEmpty() }
            val confirmed = confirmedWhenLeaving.first()
            assertNotNull(confirmed)
            assertFalse(confirmed!!.isBefore(before))
        }
    }

    @Test
    fun `loads the devices once without an event stream in manual mode`() {
        val session = session()
        withRunning(session, SyncMode.Manual) {
            session.state.await { it == ConnectionState.Manual }

            assertEquals(18, session.devices.structure.value.size)
            assertEquals(server.baseUrl, session.endpoint.value?.baseUrl)
            assertNotNull(session.confirmedAt.value)
            assertEquals(listOf("GET", "jsonlist2"), server.requests.map { it.parameters["cmd"] ?: it.method })
            // The connection stays for commands.
            assertNull(session.withConnection { it.setValue("Radio_Volume", "40") })
            assertEquals("set Radio_Volume 40", server.commands.last())
        }
    }

    @Test
    fun `loads again on request in manual mode`() {
        val session = session()
        withRunning(session, SyncMode.Manual) {
            session.state.await { it == ConnectionState.Manual }
            server.jsonList2 = server.jsonList2.replace("\"STATE\": \"93\"", "\"STATE\": \"40\"")

            session.reconnectNow()

            session.devices.device("Radio_Volume")!!.await { it.state == "40" }
            session.state.await { it == ConnectionState.Manual }
            assertEquals(2, server.requests.count { it.parameters["cmd"] == "jsonlist2" })
            assertEquals(0, server.requests.count { it.isWebSocket })
        }
    }

    @Test
    fun `reads a single device again`() {
        val session = session()
        withRunning(session, SyncMode.Manual) {
            session.state.await { it == ConnectionState.Manual }
            server.jsonList2 = server.jsonList2.replace("\"STATE\": \"93\"", "\"STATE\": \"40\"")

            session.reload("Radio_Volume")

            assertEquals("40", session.devices.device("Radio_Volume")?.value?.state)
            assertEquals("jsonlist2 Radio_Volume", server.requests.last().parameters["cmd"])
        }
    }

    @Test
    fun `waits for a request after a failed load in manual mode`() {
        val attempts = AtomicInteger()
        ServerSocket(0).use { socket ->
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    runCatching { socket.accept().close() }.onSuccess { attempts.incrementAndGet() }
                }
            }
            val session = session(FhemEndpoint.parse("http://127.0.0.1:${socket.localPort}/fhem"))
            withRunning(session, SyncMode.Manual) {
                session.state.await { it == ConnectionState.Offline }
                val tried = attempts.get()
                // Live mode would have retried several times by now (backoff at most 200 ms).
                delay(600.milliseconds)
                assertEquals(tried, attempts.get())

                session.reconnectNow()
                eventually { attempts.get() > tried }
            }
        }
    }

    @Test
    fun `reports a wrong webname as configuration error`() {
        val session = session(FhemEndpoint(server.baseUrl.resolve("/fhemweb")!!))
        withRunning(session) {
            session.state.await { it == ConnectionState.ConfigurationError }
            assertInstanceOf(FhemRedirectException::class.java, session.lastError.value)
        }
    }

    @Test
    fun `falls back to the next endpoint`() {
        val session = session(FhemEndpoint(unreachable()), FhemEndpoint(server.baseUrl))
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }
            assertEquals(server.baseUrl, session.endpoint.value?.baseUrl)
        }
    }

    @Test
    fun `replaces a live connection on request`() {
        val session = session()
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }

            session.reconnectNow()
            eventually { server.requests.count { it.isWebSocket } == 2 }
            session.state.await { it == ConnectionState.Live }

            assertEquals(2, server.requests.count { it.method == "GET" && !it.isWebSocket })
        }
    }

    @Test
    fun `pauses when stopped`() {
        val session = session()
        withRunning(session) {
            session.state.await { it == ConnectionState.Live }
        }

        assertEquals(ConnectionState.Paused, session.state.value)
        assertNull(session.endpoint.value)
        assertEquals(18, session.devices.structure.value.size)
    }

    /** An address where nobody listens: connecting fails at once. */
    private fun unreachable(): HttpUrl {
        val closed = FakeFhemServer()
        val url = closed.baseUrl
        closed.close()
        return url
    }
}
