package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.EventStreamClosedException
import io.github.kail3.fhemgo.core.fhem.FhemEvent
import io.github.kail3.fhemgo.core.fhem.FhemTime
import io.github.kail3.fhemgo.core.fhem.StreamUpdate
import io.github.kail3.fhemgo.core.model.Device
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Progress of one synchronised connection. */
internal enum class SyncPhase {
    /** Waiting until FHEMWEB has registered the event stream. */
    ConnectingStream,

    /** The stream runs; the snapshot is being fetched and buffered events replayed. */
    Syncing,

    /** Events go straight into the store. */
    Live,
}

/**
 * Keeps a [DeviceStore] in step with FHEM (docs/03-architecture.md, 3.6):
 * open the stream first, fetch the snapshot, replay what arrived meanwhile,
 * then apply events as they come. Structural changes reload single devices;
 * new or renamed devices also need a new stream, because FHEMWEB fixes the
 * watched devices when the stream opens.
 *
 * @param snapshot `jsonlist2` for all devices (null) or one device.
 * @param events opens a new event stream on every call.
 */
internal class SyncEngine(
    private val snapshot: suspend (device: String?) -> List<Device>,
    private val events: () -> Flow<StreamUpdate>,
    private val store: DeviceStore,
    private val onPhase: (SyncPhase) -> Unit,
) {

    /** Runs until the connection fails, and then throws; never returns. */
    suspend fun run(): Nothing {
        while (true) synchroniseOnce()
    }

    /** One full synchronisation; returns when FHEM requires a new one (`REREADCFG`). */
    private suspend fun synchroniseOnce() = coroutineScope {
        onPhase(SyncPhase.ConnectingStream)
        val batches = Channel<List<FhemEvent>>(Channel.UNLIMITED)
        var stream = openStream(batches)
        stream.opened.await()

        onPhase(SyncPhase.Syncing)
        store.replaceAll(snapshot(null))
        // Events received while the snapshot was on its way: the snapshot may
        // already contain newer values for them.
        var resync = false
        while (!resync) {
            val batch = batches.tryReceive().getOrNull() ?: break
            val next = followUp(apply(batch, replay = true), stream, batches)
            if (next == null) resync = true else stream = next
        }

        if (!resync) {
            onPhase(SyncPhase.Live)
            // Ends only with an exception from the stream, or for a resynchronisation.
            for (batch in batches) {
                stream = followUp(apply(batch, replay = false), stream, batches) ?: break
            }
        }
        coroutineContext.cancelChildren()
    }

    private class OpenStream(val job: Job, val opened: CompletableDeferred<Unit>)

    private fun CoroutineScope.openStream(batches: SendChannel<List<FhemEvent>>): OpenStream {
        val opened = CompletableDeferred<Unit>()
        val job = launch {
            events().collect { update ->
                when (update) {
                    StreamUpdate.Opened -> opened.complete(Unit)
                    is StreamUpdate.Events -> batches.send(update.events)
                }
            }
            throw EventStreamClosedException("The event stream ended")
        }
        return OpenStream(job, opened)
    }

    /** What a batch requires beyond updating values. */
    private class FollowUp {
        val reload = LinkedHashSet<String>()
        var newStream = false
        var resync = false
    }

    /**
     * Carries out [followUp]; returns the stream to continue with, or null if a
     * full resynchronisation is needed.
     */
    private suspend fun CoroutineScope.followUp(
        followUp: FollowUp,
        stream: OpenStream,
        batches: SendChannel<List<FhemEvent>>,
    ): OpenStream? {
        if (followUp.resync) return null
        var current = stream
        if (followUp.newStream) {
            // Overlap: the new stream must run before the old one stops, and
            // before new devices are loaded, so that none of their events is lost.
            val next = openStream(batches)
            next.opened.await()
            current.job.cancel()
            current = next
        }
        for (name in followUp.reload) {
            val device = snapshot(name).firstOrNull { it.name == name }
            if (device != null) store.put(device) else store.remove(name)
        }
        return current
    }

    private fun apply(batch: List<FhemEvent>, replay: Boolean): FollowUp {
        val followUp = FollowUp()
        val timestamps = batch.filterIsInstance<FhemEvent.ReadingTimestamp>()
            .associate { (it.device to it.reading) to it.timestamp }
        // In the message of an attribute change or MODIFIED, FW_Notify sends the
        // STATE of `global` for the device; the reload brings the right one.
        val restructured = batch.mapNotNullTo(HashSet()) { event ->
            when {
                event is FhemEvent.AttributeChanged -> event.device
                event is FhemEvent.GlobalEvent && event.type == MODIFIED -> event.argument
                else -> null
            }
        }

        for (event in batch) {
            when (event) {
                is FhemEvent.StateChanged ->
                    if (event.device !in restructured) store.updateState(event.device, event.state)

                is FhemEvent.ReadingChanged -> applyReading(event, timestamps, replay)

                is FhemEvent.AttributeChanged -> followUp.reload += event.device

                is FhemEvent.GlobalEvent -> applyGlobal(event, followUp)

                // Timestamps are applied with their reading; the rest is for the browser.
                is FhemEvent.ReadingTimestamp, is FhemEvent.BrowserScript, is FhemEvent.AsyncOutput -> Unit
            }
        }
        return followUp
    }

    private fun applyReading(
        event: FhemEvent.ReadingChanged,
        timestamps: Map<Pair<String, String>, String>,
        replay: Boolean,
    ) {
        val time = FhemTime.parse(timestamps[event.device to event.reading])
        if (replay && time != null) {
            // Only while replaying: later, FHEM's local timestamps can go backwards (end of DST).
            val known = store.readingTime(event.device, event.reading)
            if (known != null && known.isAfter(time)) return
        }
        store.updateReading(event.device, event.reading, event.value, time)
    }

    private fun applyGlobal(event: FhemEvent.GlobalEvent, followUp: FollowUp) {
        val arguments = event.argument.trim().split(' ').filter { it.isNotEmpty() }
        val device = arguments.firstOrNull()
        when (event.type) {
            "DEFINED" -> if (device != null) {
                followUp.reload += device
                followUp.newStream = true
            }

            "DELETED" -> if (device != null) {
                followUp.reload -= device
                store.remove(device)
            }

            "RENAMED" -> if (arguments.size == 2) {
                followUp.reload -= arguments[0]
                store.remove(arguments[0])
                followUp.reload += arguments[1]
                followUp.newStream = true
            }

            MODIFIED, "DELETEATTR" -> if (device != null) followUp.reload += device

            "REREADCFG", "INITIALIZED" -> followUp.resync = true
        }
    }

    private companion object {
        const val MODIFIED = "MODIFIED"
    }
}
