package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.FhemAuthException
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemRedirectException
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

@Timeout(30)
class EndpointSelectorTest {

    private val first = FakeFhemServer()
    private val second = FakeFhemServer()
    private val silent = MockWebServer()
    private val okHttp = OkHttpClient()

    @AfterEach
    fun tearDown() {
        first.close()
        second.close()
        silent.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private fun selector(timings: SessionTimings = SessionTimings(probeTimeout = 2.seconds)) =
        EndpointSelector(okHttp, timings, Dispatchers.IO)

    /** An address where nobody listens: connecting fails at once. */
    private fun unreachable(): HttpUrl {
        val server = FakeFhemServer()
        val url = server.baseUrl
        server.close()
        return url
    }

    /** An address that accepts the connection but never answers. */
    private fun silent(): HttpUrl {
        silent.enqueue(MockResponse.Builder().headersDelay(1, TimeUnit.MINUTES).build())
        silent.start()
        return silent.url("/fhem")
    }

    @Test
    fun `takes the first endpoint when it answers`() = runBlocking<Unit> {
        val selected = selector().select(listOf(FhemEndpoint(first.baseUrl), FhemEndpoint(second.baseUrl)))

        assertEquals(0, selected.index)
        assertTrue(second.requests.isEmpty())
    }

    @Test
    fun `moves on at once when an endpoint fails`() = runBlocking<Unit> {
        val timings = SessionTimings(probeTimeout = 2.seconds, staggerDelay = 10.seconds)

        val (selected, elapsed) = measureTimedValue {
            selector(timings).select(listOf(FhemEndpoint(unreachable()), FhemEndpoint(first.baseUrl)))
        }

        assertEquals(1, selected.index)
        assertTrue(elapsed < 5.seconds, "took $elapsed")
    }

    @Test
    fun `starts the next endpoint while the first stays silent`() = runBlocking<Unit> {
        val timings = SessionTimings(probeTimeout = 10.seconds, staggerDelay = 100.milliseconds)

        val (selected, elapsed) = measureTimedValue {
            selector(timings).select(listOf(FhemEndpoint(silent()), FhemEndpoint(first.baseUrl)))
        }

        assertEquals(1, selected.index)
        assertTrue(elapsed < 5.seconds, "took $elapsed")
    }

    @Test
    fun `gives up on a silent endpoint after the probe timeout`() = runBlocking<Unit> {
        val timings = SessionTimings(probeTimeout = 300.milliseconds)

        val error = runCatching { selector(timings).select(listOf(FhemEndpoint(silent()))) }.exceptionOrNull()

        assertInstanceOf(SocketTimeoutException::class.java, error)
    }

    @Test
    fun `reports a rejected login rather than a network error`() = runBlocking<Unit> {
        first.login = FakeFhemServer.Login("app", "secret")

        val error = runCatching {
            selector().select(listOf(FhemEndpoint(unreachable()), FhemEndpoint(first.baseUrl)))
        }.exceptionOrNull()

        assertInstanceOf(FhemAuthException::class.java, error)
    }

    @Test
    fun `reports a wrong webname rather than a network error`() = runBlocking<Unit> {
        val wrongWebName = FhemEndpoint(first.baseUrl.resolve("/fhemweb")!!)

        val error = runCatching {
            selector().select(listOf(FhemEndpoint(unreachable()), wrongWebName))
        }.exceptionOrNull()

        assertInstanceOf(FhemRedirectException::class.java, error)
    }
}
