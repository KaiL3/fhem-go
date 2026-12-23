package io.github.kail3.fhemgo.core.fhem

/** One line of the FHEMWEB event stream (`inform=type=status;fmt=JSON`). */
sealed interface FhemEvent {

    /**
     * New `STATE`; [html] is the status markup FHEMWEB rendered for its room view.
     *
     * Caution: in the message of an attribute change or `MODIFIED`, FHEMWEB
     * sends this line with the `STATE` of `global` ("no definition") instead of
     * the device's; only [html] is right there (`FW_Notify`).
     */
    data class StateChanged(val device: String, val state: String, val html: String) : FhemEvent

    data class ReadingChanged(val device: String, val reading: String, val value: String) : FhemEvent

    /** Timestamp belonging to the preceding [ReadingChanged] of the same reading. */
    data class ReadingTimestamp(val device: String, val reading: String, val timestamp: String) : FhemEvent

    data class AttributeChanged(val device: String, val attribute: String, val value: String) : FhemEvent

    /**
     * Events of the `global` device such as `DEFINED`, `DELETED`, `RENAMED`,
     * `DELETEATTR`, `REREADCFG`. `MODIFIED` arrives as `<dev>-MODIFIED` and is
     * mapped here as well, with the device as [argument].
     */
    data class GlobalEvent(val type: String, val argument: String) : FhemEvent

    /** JavaScript meant for the browser; only useful because it reveals the FHEMWEB name. */
    data class BrowserScript(val fhemWebName: String) : FhemEvent

    /** Single-element line: output of an asynchronous command. */
    data class AsyncOutput(val text: String) : FhemEvent
}

/** What [FhemEventStream] delivers. */
sealed interface StreamUpdate {

    /**
     * The connection is established and FHEMWEB has registered it: every later
     * change reaches this stream. A snapshot requested from now on misses
     * nothing. Sent once per [FhemEventStream.events] call.
     */
    data object Opened : StreamUpdate

    /**
     * The lines FHEMWEB wrote together: one WebSocket message, or the lines of
     * a long poll that arrived together. One FHEM notification always ends up
     * in a single batch over WebSocket.
     */
    data class Events(val events: List<FhemEvent>) : StreamUpdate
}
