package de.kail3.fhem.app.core.fhem.tls

import de.kail3.fhem.app.core.model.CertificateInfo
import okhttp3.internal.tls.OkHostnameVerifier
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * The server presented a certificate that neither the system nor a pin of
 * the endpoint trusts. [pinMismatch] means pins exist and none matches: the
 * certificate changed, which can also be an attack.
 */
class UntrustedCertificateException(
    val certificate: CertificateInfo,
    val pinMismatch: Boolean,
    cause: Throwable? = null,
) : CertificateException("Untrusted certificate for ${certificate.host}", cause)

/**
 * The [UntrustedCertificateException] behind this failure, if there is one.
 * Suppressed exceptions are searched as well: when a host has several
 * addresses, OkHttp reports the first failed route and attaches the others.
 */
fun Throwable.untrustedCertificate(): UntrustedCertificateException? {
    val seen = mutableSetOf<Throwable>()
    val pending = ArrayDeque(listOf(this))
    while (pending.isNotEmpty()) {
        val error = pending.removeFirst()
        if (!seen.add(error)) continue
        if (error is UntrustedCertificateException) return error
        error.cause?.let(pending::addLast)
        pending.addAll(error.suppressed)
    }
    return null
}

/**
 * TLS settings for one endpoint: a certificate is trusted if the system
 * trusts its chain and it matches the host name, or if its public key is one
 * of [pins]. A pinned certificate needs no matching host name, because the
 * certificates FHEM creates (`attr <web> HTTPS 1`) rarely match the address.
 */
class EndpointTrust(private val host: String, private val port: Int, private val pins: Set<String>) {

    val trustManager: X509TrustManager = PinningTrustManager()

    val socketFactory: SSLSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }.socketFactory
    }

    /** The trust manager has already checked the host name, or the certificate is pinned. */
    val hostnameVerifier: HostnameVerifier = HostnameVerifier { hostname, _ -> hostname.equals(host, ignoreCase = true) }

    private inner class PinningTrustManager : X509TrustManager {
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            val leaf = chain.firstOrNull() ?: throw CertificateException("No server certificate")
            val failure = try {
                systemTrustManager.checkServerTrusted(chain, authType)
                if (OkHostnameVerifier.verify(host, leaf)) return
                CertificateException("Certificate does not match $host")
            } catch (e: CertificateException) {
                e
            }
            if (pinOf(leaf) in pins) return
            throw UntrustedCertificateException(infoOf(leaf), pinMismatch = pins.isNotEmpty(), failure)
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
            systemTrustManager.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = systemTrustManager.acceptedIssuers
    }

    private fun infoOf(certificate: X509Certificate) = CertificateInfo(
        host = host,
        port = port,
        pin = pinOf(certificate),
        fingerprint = sha256(certificate.encoded).joinToString(":") { "%02X".format(it) },
        subject = certificate.subjectX500Principal.name,
        issuer = certificate.issuerX500Principal.name,
        notBefore = certificate.notBefore.toInstant(),
        notAfter = certificate.notAfter.toInstant(),
    )

    companion object {
        /** `sha256/<base64>` over the SubjectPublicKeyInfo, the format OkHttp's CertificatePinner uses. */
        fun pinOf(certificate: X509Certificate): String =
            "sha256/" + Base64.getEncoder().encodeToString(sha256(certificate.publicKey.encoded))

        private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

        /** The platform's trust store: on Android it follows the network security config. */
        private val systemTrustManager: X509TrustManager by lazy {
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(null as KeyStore?)
            factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        }
    }
}
