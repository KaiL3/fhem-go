package de.kail3.fhem.app.core.model

/** Connection state of the active session (see docs/03-architecture.md, section 3.5). */
enum class ConnectionState {
    SelectingEndpoint,
    Authenticating,
    ConnectingStream,
    Syncing,
    Live,
    Reconnecting,
    Offline,
    AuthFailed,
    CertificateUntrusted,

    /**
     * The server answers, but not as the configured FHEMWEB instance (e.g. a
     * wrong webname). Only a changed configuration helps; no automatic retry.
     */
    ConfigurationError,
    Paused,
}
