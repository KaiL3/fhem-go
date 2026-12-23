package io.github.kail3.fhemgo.core.data.transfer

import kotlinx.serialization.Serializable

/**
 * The plaintext of an export file (docs/04-security.md, 4.5): a format of its
 * own, so that the database schema can change without breaking older files.
 * Every field has a default, and unknown fields are ignored when reading.
 */
@Serializable
internal data class TransferContent(
    /** Raised when the meaning of a field changes; a newer format is refused. */
    val format: Int = FORMAT,
    /** Version of the app that wrote the file, for support only. */
    val app: String? = null,
    /** ISO-8601 time of the export, for support only. */
    val created: String? = null,
    val settings: TransferSettings? = null,
    val instances: List<TransferInstance> = emptyList(),
) {
    companion object {
        const val FORMAT = 1
    }
}

@Serializable
internal data class TransferSettings(
    val showHiddenDevices: Boolean? = null,
    val appStyleControls: Boolean? = null,
    val dynamicColor: Boolean? = null,
    val chartAxisPanels: Boolean? = null,
    /** `live`, `live_unmetered` or `manual`; an unknown word leaves the setting as it is. */
    val connectionMode: String? = null,
)

@Serializable
internal data class TransferInstance(
    val name: String,
    /** ARGB. */
    val color: Long,
    val icon: String,
    val endpoints: List<TransferEndpoint> = emptyList(),
    val username: String? = null,
    val fhemWebName: String? = null,
    /** Missing when the user left the passwords out, or none was stored. */
    val password: String? = null,
    /** ARGB colour by FHEM room name (DEV-14). */
    val roomColors: Map<String, Long> = emptyMap(),
    /** In their order; at most one is the start page. */
    val dashboards: List<TransferDashboard> = emptyList(),
)

@Serializable
internal data class TransferEndpoint(
    val url: String,
    val priority: Int = 0,
    val certificatePins: List<String> = emptyList(),
    val trustUserAuthorities: Boolean = false,
)

@Serializable
internal data class TransferDashboard(
    val name: String,
    val isStart: Boolean = false,
    /** In their order. */
    val tiles: List<TransferTile> = emptyList(),
)

/** A tile as stored in `dashboard_tile`; a kind this version does not know is kept and skipped when shown. */
@Serializable
internal data class TransferTile(
    val kind: String,
    val reference: String,
    val options: String? = null,
    val width: Int = 1,
    val height: Int = 1,
)
