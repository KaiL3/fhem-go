package de.kail3.fhem.app.core.testing

import java.security.KeyStore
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

    /** The key store of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedKeyStore(): KeyStore {
        val stream = requireNotNull(Fixtures::class.java.classLoader.getResourceAsStream(SELF_SIGNED_KEYSTORE)) {
            "Fixture not found on the classpath: $SELF_SIGNED_KEYSTORE"
        }
        return KeyStore.getInstance("PKCS12").apply { stream.use { load(it, SELF_SIGNED_PASSWORD.toCharArray()) } }
    }

    /** The certificate of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedCertificate(): X509Certificate {
        val store = selfSignedKeyStore()
        return store.getCertificate(store.aliases().nextElement()) as X509Certificate
    }

    /** A server-side TLS context that presents the certificate of [SELF_SIGNED_KEYSTORE]. */
    fun selfSignedServerContext(): SSLContext {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(selfSignedKeyStore(), SELF_SIGNED_PASSWORD.toCharArray())
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
    }

    /** Reads a fixture from the classpath as UTF-8 text. */
    fun read(path: String): String {
        val stream = requireNotNull(Fixtures::class.java.classLoader.getResourceAsStream(path)) {
            "Fixture not found on the classpath: $path"
        }
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
