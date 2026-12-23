package io.github.kail3.fhemgo.core.fhem.tls

import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import io.github.kail3.fhemgo.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EndpointTrustTest {

    private val server = FakeFhemServer().apply { useHttps() }
    private val okHttp = OkHttpClient()
    private val pin = EndpointTrust.pinOf(Fixtures.selfSignedCertificate())

    @AfterEach
    fun tearDown() {
        server.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private fun client(pins: Set<String>) = FhemHttpClient(FhemEndpoint(server.baseUrl, certificatePins = pins), okHttp)

    private suspend fun failureOf(pins: Set<String>): UntrustedCertificateException {
        val error = runCatching { client(pins).connect() }.exceptionOrNull()
        val untrusted = error?.untrustedCertificate()
        assertNotNull(untrusted, "Expected an untrusted certificate, got $error")
        return untrusted!!
    }

    @Test
    fun `rejects a self-signed certificate without pin and describes it`() = runTest {
        val failure = failureOf(emptySet())

        assertFalse(failure.pinMismatch)
        val info = failure.certificate
        assertEquals(server.baseUrl.host, info.host)
        assertEquals(server.baseUrl.port, info.port)
        assertEquals("fhem.example", info.subjectName)
        assertEquals(pin, info.pin)
        assertEquals("CN=fhem.example", info.subject)
        assertEquals(info.subject, info.issuer)
        assertTrue(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}").matches(info.fingerprint), info.fingerprint)
        assertTrue(info.notBefore < info.notAfter)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `connects when the public key is pinned, whatever the host name`() = runTest {
        assertEquals(server.csrfToken, client(setOf(pin)).connect())
        assertEquals(1, server.requests.size)
    }

    @Test
    fun `reports a changed certificate as pin mismatch`() = runTest {
        val failure = failureOf(setOf("sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))

        assertTrue(failure.pinMismatch)
        assertEquals(pin, failure.certificate.pin)
    }

    /**
     * Connects to a server whose certificate the test authority issued, with
     * that authority installed as the user's; the URL uses `localhost`, the
     * name the certificate of [Fixtures.USER_CA_LOCALHOST_KEYSTORE] is for.
     */
    private fun connectToUserAuthorityServer(keyStore: String, trustUserAuthorities: Boolean): Throwable? =
        FakeFhemServer().apply { useHttps(Fixtures.serverContext(keyStore)) }.use { caServer ->
            val url = caServer.baseUrl.newBuilder().host("localhost").build()
            val trust = EndpointTrust(url.host, url.port, emptySet(), trustUserAuthorities) { listOf(Fixtures.userCaCertificate()) }
            val client = okHttp.newBuilder().sslSocketFactory(trust.socketFactory, trust.trustManager).hostnameVerifier(trust.hostnameVerifier).build()
            runCatching { client.newCall(Request.Builder().url(url).build()).execute().close() }.exceptionOrNull()
        }

    @Test
    fun `connects via an authority the user installed when the endpoint allows it`() {
        assertNull(connectToUserAuthorityServer(Fixtures.USER_CA_LOCALHOST_KEYSTORE, trustUserAuthorities = true))
    }

    @Test
    fun `offers the user's authority instead of trusting it unasked`() {
        val error = connectToUserAuthorityServer(Fixtures.USER_CA_LOCALHOST_KEYSTORE, trustUserAuthorities = false)

        val failure = error?.untrustedCertificate()
        assertNotNull(failure, "Expected an untrusted certificate, got $error")
        assertFalse(failure!!.pinMismatch)
        assertEquals("CN=FHEM Go Test CA", failure.certificate.userAuthority)
        assertEquals("FHEM Go Test CA", failure.certificate.userAuthorityName)
        assertEquals("FHEM Go Test CA", failure.certificate.issuerName)
    }

    @Test
    fun `the user's authority does not vouch for a certificate of another host`() {
        val error = connectToUserAuthorityServer(Fixtures.USER_CA_OTHER_HOST_KEYSTORE, trustUserAuthorities = true)

        val failure = error?.untrustedCertificate()
        assertNotNull(failure, "Expected an untrusted certificate, got $error")
        assertEquals("fhem.example", failure!!.certificate.subjectName)
        assertNull(failure.certificate.userAuthority)
    }

    @Test
    fun `pins are in the format of OkHttp's CertificatePinner`() {
        assertEquals(okhttp3.CertificatePinner.pin(Fixtures.selfSignedCertificate()), pin)
    }
}
