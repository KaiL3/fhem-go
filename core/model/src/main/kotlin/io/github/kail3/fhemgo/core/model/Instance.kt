package io.github.kail3.fhemgo.core.model

/** Stable identifier of a configured FHEM instance (UUID string). */
@JvmInline
value class InstanceId(val value: String)

/**
 * A FHEM installation the app can connect to.
 *
 * Secrets (password, header values) are never part of this model; they live
 * encrypted in core:security.
 */
data class Instance(
    val id: InstanceId,
    val name: String,
    val color: Long,
    val icon: String,
    val endpoints: List<Endpoint>,
    val username: String?,
    /** Name of the FHEMWEB device the app talks to, once detected. */
    val fhemWebName: String?,
)

/** One way to reach an instance, e.g. the LAN address or an external reverse proxy. */
data class Endpoint(
    /** Full base URL including the web name, e.g. `https://fhem.local:8084/fhem`. */
    val url: String,
    val priority: Int,
    /** SHA-256 hashes of trusted SubjectPublicKeyInfo values (certificate pinning). */
    val certificatePins: List<String> = emptyList(),
    /**
     * Whether certificate authorities the user installed on the device are
     * trusted for this address, e.g. an own home PKI (docs/04-security.md, 4.3).
     */
    val trustUserAuthorities: Boolean = false,
)
