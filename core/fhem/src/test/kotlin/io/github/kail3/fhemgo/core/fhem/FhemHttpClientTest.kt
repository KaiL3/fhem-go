package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FhemHttpClientTest {

    private val server = FakeFhemServer()
    private val okHttp = OkHttpClient()

    @AfterEach
    fun tearDown() {
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private fun client(credentials: FhemCredentials? = null) =
        FhemHttpClient(FhemEndpoint(server.baseUrl, credentials), okHttp)

    @Test
    fun `connect returns the token from the response header`() = runTest {
        assertEquals(server.csrfToken, client().connect())

        val probe = server.requests.single()
        assertEquals("GET", probe.method)
        assertEquals(mapOf("XHR" to "1"), probe.parameters)
    }

    @Test
    fun `reads the token from the page when the header is switched off`() = runTest {
        server.sendCsrfHeader = false

        assertEquals(server.csrfToken, client().connect())
        assertEquals(2, server.requests.size)
    }

    @Test
    fun `works with csrfToken none`() = runTest {
        server.csrfToken = null
        val client = client()

        assertNull(client.connect())
        assertNull(client.set("Light", "on"))

        assertEquals(listOf("set Light on"), server.commands)
        assertFalse("fwcsrf" in server.requests.last().parameters)
    }

    @Test
    fun `sends commands as form post with the token`() = runTest {
        assertNull(client().set("Thermo_LR", "desired-temp", "21.5"))

        val post = server.requests.last()
        assertEquals("POST", post.method)
        assertEquals("1", post.parameters["XHR"])
        assertEquals("set Thermo_LR desired-temp 21.5", post.parameters["cmd"])
        assertEquals(server.csrfToken, post.parameters["fwcsrf"])
    }

    @Test
    fun `transfers plus signs, equals signs and non-ASCII text unchanged`() = runTest {
        client().set("Display", "text", "1+1=2; café 21 °C €")

        assertEquals(listOf("set Display text 1+1=2;; café 21 °C €"), server.commands)
    }

    @Test
    fun `sends a nameless set command`() = runTest {
        assertNull(client().setValue("Radio_Volume", "42"))

        assertEquals(listOf("set Radio_Volume 42"), server.commands)
    }

    @Test
    fun `returns module messages of set and results of get`() = runTest {
        server.commandHandler = { command ->
            when {
                command.startsWith("set") -> "Unknown argument dim, choose one of on off\n"
                else -> "21.5"
            }
        }
        val client = client()

        assertEquals("Unknown argument dim, choose one of on off", client.set("Light", "dim", "5"))
        assertEquals("21.5", client.get("Thermo_LR", "temperature"))
    }

    @Test
    fun `renews the token once after a FHEM restart`() = runTest {
        val client = client()
        client.connect()
        server.restart()

        assertNull(client.set("Light", "on"))

        assertEquals(listOf("set Light on"), server.commands)
        assertEquals(listOf("GET", "POST", "GET", "POST"), server.requests.map { it.method })
    }

    @Test
    fun `gives up when the renewed token is rejected as well`() = runTest {
        MockWebServer().use { raw ->
            raw.enqueue(MockResponse.Builder().setHeader(CSRF_HEADER, "csrf_1").build())
            raw.enqueue(MockResponse.Builder().code(400).body("CSRF error").build())
            raw.enqueue(MockResponse.Builder().setHeader(CSRF_HEADER, "csrf_2").build())
            raw.enqueue(MockResponse.Builder().code(400).body("CSRF error").build())
            raw.start()
            val client = FhemHttpClient(FhemEndpoint(raw.url("/fhem")), okHttp)

            val error = failure<FhemHttpException> { client.set("Light", "on") }

            assertEquals(400, error.code)
            assertEquals(4, raw.requestCount)
        }
    }

    @Test
    fun `fetches the token only once for concurrent commands`() = runTest {
        val client = client()

        (1..5).map { async { client.set("Light", "pct", "$it") } }.awaitAll()

        assertEquals(1, server.requests.count { it.method == "GET" })
        assertEquals(5, server.commands.size)
    }

    @Test
    fun `sends the login with every request`() = runTest {
        server.login = FakeFhemServer.Login("app", "s3cret:with colon")
        val client = client(FhemCredentials("app", "s3cret:with colon"))

        client.connect()
        client.set("Light", "on")

        assertTrue(server.requests.all { it.headers["Authorization"] != null })
        assertEquals(listOf("set Light on"), server.commands)
    }

    @Test
    fun `reports a rejected login with the realm`() = runTest {
        server.login = FakeFhemServer.Login("app", "secret")

        val error = failure<FhemAuthException> { client(FhemCredentials("app", "wrong")).connect() }

        assertEquals("FHEM: login required", error.realm)
        assertTrue(server.commands.isEmpty())
    }

    @Test
    fun `reports a wrong webname as redirect`() = runTest {
        val endpoint = FhemEndpoint(server.baseUrl.resolve("/fhemweb")!!)

        val error = failure<FhemRedirectException> { FhemHttpClient(endpoint, okHttp).connect() }

        assertEquals("/fhem", error.location)
    }

    @Test
    fun `reads all devices`() = runTest {
        val devices = client().jsonList2()

        assertEquals(18, devices.size)
        assertEquals(listOf("jsonlist2"), server.commands)
    }

    @Test
    fun `reads a single device`() = runTest {
        val devices = client().jsonList2("Radio_Volume")

        assertEquals(listOf("Radio_Volume"), devices.map { it.name })
        assertEquals(listOf("jsonlist2 Radio_Volume"), server.commands)
    }

    @Test
    fun `reports an answer that is not jsonlist2 output`() = runTest {
        server.jsonList2 = "Unknown command jsonlist2, try help."

        val error = failure<FhemProtocolException> { client().jsonList2() }

        assertTrue("Unknown command" in error.message.orEmpty())
    }

    @Test
    fun `rejects unsafe names before sending anything`() = runTest {
        failure<IllegalArgumentException> { client().set("Light;shutdown", "on") }

        assertTrue(server.requests.isEmpty())
    }

    private suspend inline fun <reified T : Throwable> failure(crossinline block: suspend () -> Unit): T {
        val error = try {
            block()
            null
        } catch (e: Throwable) {
            e
        }
        return assertInstanceOf(T::class.java, error)
    }
}
