package io.github.kail3.fhemgo.core.data.session

import io.github.kail3.fhemgo.core.data.FakeLocalNetworkAccess
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ConnectionTesterTest {

    private val server = FakeFhemServer()
    private val okHttp = OkHttpClient()
    private val localNetwork = FakeLocalNetworkAccess(localHosts = setOf("127.0.0.1", server.baseUrl.host))
    private val tester = ConnectionTester(okHttp, localNetwork)

    @After
    fun tearDown() {
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    @Test
    fun `reports devices, CSRF token and WebSocket`() = runBlocking<Unit> {
        val result = tester.test(server.baseUrl.toString(), username = null, password = null)

        assertEquals(ConnectionTestResult.Success(deviceCount = 18, csrfToken = true, longPoll = false), result)
    }

    @Test
    fun `notices when live events need long polling`() = runBlocking<Unit> {
        server.webSocketSupported = false
        server.csrfToken = null

        val result = tester.test(server.baseUrl.toString(), username = null, password = null)

        assertEquals(ConnectionTestResult.Success(deviceCount = 18, csrfToken = false, longPoll = true), result)
    }

    @Test
    fun `names a rejected login`() = runBlocking<Unit> {
        server.login = FakeFhemServer.Login("app", "secret")

        val result = tester.test(server.baseUrl.toString(), "app", "wrong".toCharArray())

        assertEquals(ConnectionTestResult.Step.Connect, (result as ConnectionTestResult.Failure).step)
        assertEquals(ConnectionProblem.Kind.LoginRejected, result.problem.kind)
    }

    @Test
    fun `accepts the right login`() = runBlocking<Unit> {
        server.login = FakeFhemServer.Login("app", "secret")

        val result = tester.test(server.baseUrl.toString(), "app", "secret".toCharArray())

        assertEquals(18, (result as ConnectionTestResult.Success).deviceCount)
    }

    @Test
    fun `names a wrong webname`() = runBlocking<Unit> {
        val wrongPath = server.baseUrl.resolve("/fhemweb").toString()

        val result = tester.test(wrongPath, username = null, password = null)

        assertEquals(ConnectionProblem.Kind.WrongPath, (result as ConnectionTestResult.Failure).problem.kind)
    }

    @Test
    fun `names a missing webname and where the server points to`() = runBlocking<Unit> {
        val withoutPath = server.baseUrl.resolve("/").toString()

        val result = tester.test(withoutPath, username = null, password = null)

        val problem = (result as ConnectionTestResult.Failure).problem
        assertEquals(ConnectionProblem.Kind.WrongPath, problem.kind)
        assertEquals("/fhem", problem.detail)
    }

    @Test
    fun `connects to FHEMWEB without a path, as behind a reverse proxy`() = runBlocking<Unit> {
        FakeFhemServer(webName = "").use { proxy ->
            val result = tester.test(proxy.baseUrl.toString().trimEnd('/'), username = null, password = null)

            assertEquals(ConnectionTestResult.Success(deviceCount = 18, csrfToken = true, longPoll = false), result)
        }
    }

    @Test
    fun `rejects what is not an http URL`() = runBlocking<Unit> {
        assertEquals(ConnectionTestResult.InvalidUrl, tester.test("ftp://example.org", null, null))
        assertEquals(ConnectionTestResult.InvalidUrl, tester.test("not a url", null, null))
    }

    @Test
    fun `names an unreachable server`() = runBlocking<Unit> {
        val port = java.net.ServerSocket(0).use { it.localPort }

        val result = tester.test("http://127.0.0.1:$port/fhem", username = null, password = null)

        assertEquals(ConnectionProblem.Kind.Unreachable, (result as ConnectionTestResult.Failure).problem.kind)
    }

    @Test
    fun `names the blocked local network instead of an unreachable server`() = runBlocking<Unit> {
        val port = java.net.ServerSocket(0).use { it.localPort }
        localNetwork.blocked.value = true

        val result = tester.test("http://127.0.0.1:$port/fhem", username = null, password = null)

        assertEquals(ConnectionProblem.Kind.LocalNetworkBlocked, (result as ConnectionTestResult.Failure).problem.kind)
        // The user may have answered the request just before the test.
        assertEquals(1, localNetwork.refreshes)
    }

    @Test
    fun `blames the local network only for a server that does not answer`() = runBlocking<Unit> {
        server.login = FakeFhemServer.Login("app", "secret")
        localNetwork.blocked.value = true

        val result = tester.test(server.baseUrl.toString(), "app", "wrong".toCharArray())

        assertEquals(ConnectionProblem.Kind.LoginRejected, (result as ConnectionTestResult.Failure).problem.kind)
    }

    @Test
    fun `offers a self-signed certificate and connects once it is pinned`() = runBlocking<Unit> {
        FakeFhemServer().apply { useHttps() }.use { secure ->
            val url = secure.baseUrl.toString()

            val failure = tester.test(url, username = null, password = null) as ConnectionTestResult.Failure
            assertEquals(ConnectionProblem.Kind.Certificate, failure.problem.kind)
            val certificate = failure.problem.certificate
            assertNotNull(certificate)

            val result = tester.test(url, username = null, password = null, certificatePins = listOf(certificate!!.pin))
            assertEquals(18, (result as ConnectionTestResult.Success).deviceCount)

            val changed = tester.test(url, null, null, listOf("sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))
            assertEquals(ConnectionProblem.Kind.CertificateChanged, (changed as ConnectionTestResult.Failure).problem.kind)
        }
    }
}
