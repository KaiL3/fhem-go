package io.github.kail3.fhemgo.core.model

/** Connection state of the active session (see docs/03-architecture.md, section 3.5). */
enum class ConnectionState {
    SelectingEndpoint,
    Authenticating,
    ConnectingStream,
    Syncing,
    Live,

    /**
     * Loaded on request (manual mode, docs/03-architecture.md, 3.6): no event
     * stream, the devices are as of the last load; commands can be sent.
     */
    Manual,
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

/** Connected, with the devices loaded: live, or loaded on request. Commands can be sent. */
val ConnectionState.isConnected: Boolean
    get() = this == ConnectionState.Live || this == ConnectionState.Manual
