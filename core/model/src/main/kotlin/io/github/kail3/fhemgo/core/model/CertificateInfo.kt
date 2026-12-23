package io.github.kail3.fhemgo.core.model

import java.time.Instant

/**
 * A server certificate as shown to the user before it is trusted
 * (docs/04-security.md, 4.3).
 */
data class CertificateInfo(
    /** Host the app connected to, as in the endpoint URL. */
    val host: String,
    val port: Int,
    /** `sha256/<base64>` of the public key (SubjectPublicKeyInfo): what is pinned. */
    val pin: String,
    /** SHA-256 of the whole certificate, hex pairs separated by colons, as browsers show it. */
    val fingerprint: String,
    /** Distinguished name, RFC 2253, e.g. `CN=FHEM`. */
    val subject: String,
    val issuer: String,
    val notBefore: Instant,
    val notAfter: Instant,
    /**
     * Distinguished name of a certificate authority the user installed on the
     * device that vouches for this certificate and its host name; null if there
     * is none. Trusting it is the alternative to pinning the certificate.
     */
    val userAuthority: String? = null,
) {
    /** The common name of [subject], or the whole name if it has none. */
    val subjectName: String get() = commonName(subject)

    /** The common name of [issuer], or the whole name if it has none. */
    val issuerName: String get() = commonName(issuer)

    /** The common name of [userAuthority], or the whole name if it has none. */
    val userAuthorityName: String? get() = userAuthority?.let(::commonName)

    /** Whether the certificate vouches for itself, as the one FHEM creates does. */
    val isSelfSigned: Boolean get() = subject == issuer

    private companion object {
        val commonNamePattern = Regex("""(?:^|,)CN=((?:\\.|[^,\\])*)""")

        fun commonName(name: String): String =
            commonNamePattern.find(name)?.groupValues?.get(1)?.replace(Regex("""\\(.)"""), "$1") ?: name
    }
}
