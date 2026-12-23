package io.github.kail3.fhemgo.core.fhem.tls

import io.github.kail3.fhemgo.core.model.CertificateInfo
import okhttp3.internal.tls.OkHostnameVerifier
import java.io.IOException
import java.security.GeneralSecurityException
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
 * The server presented a certificate that the endpoint does not trust.
 * [pinMismatch] means pins exist and none matches: the certificate changed,
 * which can also be an attack.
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
 * TLS settings for one endpoint (docs/04-security.md, 4.3): a certificate is
 * trusted if the system trusts its chain and it matches the host name, if its
 * public key is one of [pins], or, with [trustUserAuthorities], if a
 * certificate authority the user installed on the device vouches for it and
 * it matches the host name. A pinned certificate needs no matching host name,
 * because the certificates FHEM creates (`attr <web> HTTPS 1`) rarely match
 * the address.
 *
 * @param loadUserAuthorities the certificates of the authorities the user
 *   installed; read once, on the first certificate the system does not trust.
 */
class EndpointTrust(
    private val host: String,
    private val port: Int,
    private val pins: Set<String>,
    private val trustUserAuthorities: Boolean = false,
    loadUserAuthorities: () -> List<X509Certificate> = ::installedUserAuthorities,
) {

    val trustManager: X509TrustManager = PinningTrustManager()

    private val userAuthorities: List<X509Certificate> by lazy(loadUserAuthorities)

    private val userTrustManager: X509TrustManager? by lazy {
        userAuthorities.takeIf { it.isNotEmpty() }?.let { trustManagerOf(it) }
    }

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
            // Also asked when not trusted: the dialog offers the authority instead of the pin.
            val authority = userAuthorityOf(chain, authType)
            if (authority != null && trustUserAuthorities) return
            throw UntrustedCertificateException(infoOf(leaf, authority), pinMismatch = pins.isNotEmpty(), failure)
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
            systemTrustManager.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = systemTrustManager.acceptedIssuers
    }

    /**
     * The distinguished name of the installed user authority that vouches for
     * [chain], if the certificate also matches the host name; null otherwise.
     */
    private fun userAuthorityOf(chain: Array<out X509Certificate>, authType: String): String? {
        val manager = userTrustManager ?: return null
        try {
            manager.checkServerTrusted(chain, authType)
        } catch (e: CertificateException) {
            return null
        }
        if (!OkHostnameVerifier.verify(host, chain.first())) return null
        val anchor = userAuthorities.firstOrNull { authority -> chain.any { it == authority || it.isIssuedBy(authority) } }
        return anchor?.subjectX500Principal?.name ?: chain.last().issuerX500Principal.name
    }

    private fun infoOf(certificate: X509Certificate, userAuthority: String?) = CertificateInfo(
        host = host,
        port = port,
        pin = pinOf(certificate),
        fingerprint = sha256(certificate.encoded).joinToString(":") { "%02X".format(it) },
        subject = certificate.subjectX500Principal.name,
        issuer = certificate.issuerX500Principal.name,
        notBefore = certificate.notBefore.toInstant(),
        notAfter = certificate.notAfter.toInstant(),
        userAuthority = userAuthority,
    )

    companion object {
        /** `sha256/<base64>` over the SubjectPublicKeyInfo, the format OkHttp's CertificatePinner uses. */
        fun pinOf(certificate: X509Certificate): String =
            "sha256/" + Base64.getEncoder().encodeToString(sha256(certificate.publicKey.encoded))

        private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

        /** The platform's trust store: on Android it follows the network security config, system CAs only. */
        private val systemTrustManager: X509TrustManager by lazy { trustManagerOf(null) }

        /** A trust manager for [authorities]; null means the platform's trust store. */
        private fun trustManagerOf(authorities: List<X509Certificate>?): X509TrustManager {
            val store = authorities?.let {
                KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                    load(null, null)
                    it.forEachIndexed { index, certificate -> setCertificateEntry("authority-$index", certificate) }
                }
            }
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(store)
            return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
        }

        private fun X509Certificate.isIssuedBy(authority: X509Certificate): Boolean =
            issuerX500Principal == authority.subjectX500Principal && runCatching { verify(authority.publicKey) }.isSuccess
    }
}

/**
 * The certificates of the authorities the user installed in Android's
 * settings: the `user:` entries of the `AndroidCAStore` key store. Empty where
 * there is no such store, as on the JVM of the unit tests.
 */
fun installedUserAuthorities(): List<X509Certificate> = try {
    val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
    store.aliases().toList().filter { it.startsWith("user:") }.mapNotNull { store.getCertificate(it) as? X509Certificate }
} catch (e: GeneralSecurityException) {
    emptyList()
} catch (e: IOException) {
    emptyList()
}
