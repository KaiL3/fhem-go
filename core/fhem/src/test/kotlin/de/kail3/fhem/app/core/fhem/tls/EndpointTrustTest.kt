package de.kail3.fhem.app.core.fhem.tls

import de.kail3.fhem.app.core.fhem.FhemEndpoint
import de.kail3.fhem.app.core.fhem.FhemHttpClient
import de.kail3.fhem.app.core.testing.FakeFhemServer
import de.kail3.fhem.app.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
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

    @Test
    fun `pins are in the format of OkHttp's CertificatePinner`() {
        assertEquals(okhttp3.CertificatePinner.pin(Fixtures.selfSignedCertificate()), pin)
    }
}
