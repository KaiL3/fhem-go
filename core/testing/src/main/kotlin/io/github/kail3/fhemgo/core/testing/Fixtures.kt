package io.github.kail3.fhemgo.core.testing

import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Recorded FHEM responses, anonymised; see `src/main/resources/fixtures/README.md`
 * for their origin and the cases they cover.
 */
object Fixtures {

    /** `jsonlist2` response with 18 devices of a real installation. */
    const val JSONLIST2_SAMPLE = "fixtures/jsonlist2-sample.json"

    /** Two minutes of the event stream (`inform=type=status;fmt=JSON`), one JSON array per line. */
    const val EVENTS_SAMPLE = "fixtures/events-sample.txt"

    /** State lines FHEMWEB sends right after a stream is opened with `since=1`. */
    const val EVENTS_INITIAL_STATES = "fixtures/events-initial-states.txt"

    /**
     * PKCS#12 key store with a self-signed EC certificate for `CN=fhem.example`,
     * valid for 100 years, like the one FHEM creates for `attr <web> HTTPS 1`.
     * Test material only; the password is [SELF_SIGNED_PASSWORD].
     */
    const val SELF_SIGNED_KEYSTORE = "fixtures/self-signed.p12"

    const val SELF_SIGNED_PASSWORD = "fhem-test"

    /**
     * Certificate of a certificate authority as a user installs it in Android's
     * settings for an own home PKI (`CN=FHEM Go Test CA`). Its key is not kept.
     */
    const val USER_CA_CERTIFICATE = "fixtures/user-ca.pem"

    /**
     * PKCS#12 key stores with a server certificate issued by [USER_CA_CERTIFICATE]
     * and the chain up to it: one for `localhost` and `127.0.0.1`, one for
     * `fhem.example` only. The password is [SELF_SIGNED_PASSWORD].
     */
    const val USER_CA_LOCALHOST_KEYSTORE = "fixtures/user-ca-localhost.p12"
    const val USER_CA_OTHER_HOST_KEYSTORE = "fixtures/user-ca-other-host.p12"

    /** The key store of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedKeyStore(): KeyStore = keyStore(SELF_SIGNED_KEYSTORE)

    /** The certificate of [USER_CA_CERTIFICATE]. */
    fun userCaCertificate(): X509Certificate =
        resource(USER_CA_CERTIFICATE).use { CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate }

    /** A server-side TLS context that presents the key and chain of the PKCS#12 key store at [path]. */
    fun serverContext(path: String): SSLContext {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(keyStore(path), SELF_SIGNED_PASSWORD.toCharArray())
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
    }

    private fun keyStore(path: String): KeyStore =
        KeyStore.getInstance("PKCS12").apply { resource(path).use { load(it, SELF_SIGNED_PASSWORD.toCharArray()) } }

    private fun resource(path: String) = requireNotNull(Fixtures::class.java.classLoader.getResourceAsStream(path)) {
        "Fixture not found on the classpath: $path"
    }

    /** The certificate of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedCertificate(): X509Certificate {
        val store = selfSignedKeyStore()
        return store.getCertificate(store.aliases().nextElement()) as X509Certificate
    }

    /** A server-side TLS context that presents the certificate of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedServerContext(): SSLContext = serverContext(SELF_SIGNED_KEYSTORE)

    /** Reads a fixture from the classpath as UTF-8 text. */
    fun read(path: String): String = resource(path).use { it.readBytes().toString(Charsets.UTF_8) }
}
