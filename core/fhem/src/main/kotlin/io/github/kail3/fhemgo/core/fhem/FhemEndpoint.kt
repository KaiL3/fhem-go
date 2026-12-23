package io.github.kail3.fhemgo.core.fhem

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Address and login of one FHEMWEB instance (docs/02-fhem-interface.md, 2.2 and 2.3).
 *
 * [baseUrl] is the full base URL including the webname, e.g.
 * `https://fhem.local:8084/fhem` or `https://example.org/home/fhem` behind a
 * reverse proxy. It has no query, no fragment and no trailing slash.
 */
data class FhemEndpoint(
    val baseUrl: HttpUrl,
    val credentials: FhemCredentials? = null,
    /** Trusted public keys (`sha256/<base64>`) for self-signed certificates (docs/04-security.md, 4.3). */
    val certificatePins: Set<String> = emptySet(),
    /** Whether certificate authorities the user installed on the device are trusted (docs/04-security.md, 4.3). */
    val trustUserAuthorities: Boolean = false,
) {
    init {
        require(baseUrl.query == null && baseUrl.fragment == null) {
            "The base URL must not contain a query or fragment: $baseUrl"
        }
    }

    /** `<base>?XHR=1`: the URL for commands and the connection check. */
    internal val commandUrl: HttpUrl
        get() = baseUrl.newBuilder().addQueryParameter("XHR", "1").build()

    companion object {
        /**
         * Parses a user-entered URL; only `http` and `https` are accepted.
         *
         * @throws IllegalArgumentException if [url] is not a valid HTTP(S) URL.
         */
        fun parse(
            url: String,
            credentials: FhemCredentials? = null,
            certificatePins: Set<String> = emptySet(),
            trustUserAuthorities: Boolean = false,
        ): FhemEndpoint {
            val parsed = requireNotNull(url.trim().toHttpUrlOrNull()) { "Not an http(s) URL: $url" }
            val builder = parsed.newBuilder().query(null).fragment(null)
            if (parsed.pathSegments.size > 1 && parsed.pathSegments.last().isEmpty()) {
                builder.removePathSegment(parsed.pathSegments.lastIndex)
            }
            return FhemEndpoint(builder.build(), credentials, certificatePins, trustUserAuthorities)
        }
    }
}

/** Login for FHEM's `allowed` device; [toString] never reveals the password. */
data class FhemCredentials(
    val user: String,
    val password: String,
) {
    override fun toString(): String = "FhemCredentials(user=$user, password=***)"
}
