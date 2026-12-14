package de.kail3.fhem.app.core.fhem

/** One line of the FHEMWEB event stream (`inform=type=status;fmt=JSON`). */
sealed interface FhemEvent {

    /** New `STATE`; [html] is the status markup FHEMWEB rendered for its room view. */
    data class StateChanged(val device: String, val state: String, val html: String) : FhemEvent

    data class ReadingChanged(val device: String, val reading: String, val value: String) : FhemEvent

    /** Timestamp belonging to the preceding [ReadingChanged] of the same reading. */
    data class ReadingTimestamp(val device: String, val reading: String, val timestamp: String) : FhemEvent

    data class AttributeChanged(val device: String, val attribute: String, val value: String) : FhemEvent

    /** Events of the `global` device such as `DEFINED`, `DELETED`, `RENAMED`, `REREADCFG`. */
    data class GlobalEvent(val type: String, val argument: String) : FhemEvent

    /** JavaScript meant for the browser; only useful because it reveals the FHEMWEB name. */
    data class BrowserScript(val fhemWebName: String) : FhemEvent

    /** Single-element line: output of an asynchronous command. */
    data class AsyncOutput(val text: String) : FhemEvent
}
