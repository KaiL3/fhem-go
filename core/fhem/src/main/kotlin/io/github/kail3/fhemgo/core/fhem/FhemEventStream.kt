package io.github.kail3.fhemgo.core.fhem

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.BufferedSource
import okio.utf8Size
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Live events of one FHEMWEB instance (docs/02-fhem-interface.md, 2.6).
 *
 * The stream is opened as a WebSocket. If the server answers the upgrade with
 * plain HTTP, the same attempt continues as HTTP long poll. If that answer was
 * FHEMWEB's long poll itself (missing `Digest::SHA`, or a proxy that drops the
 * upgrade headers), long polling is used for the lifetime of this object.
 *
 * @param httpClient app-wide client carrying the TLS configuration; it is not modified.
 * @param clock milliseconds since the epoch, used for `since` and the `timestamp` parameter.
 */
class FhemEventStream internal constructor(
    private val endpoint: FhemEndpoint,
    httpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
    private val rolloverBytes: Long,
    longPollIdleTimeout: Duration,
) {
    constructor(
        endpoint: FhemEndpoint,
        httpClient: OkHttpClient,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(endpoint, httpClient, ioDispatcher, System::currentTimeMillis, ROLLOVER_BYTES, LONG_POLL_IDLE_TIMEOUT)

    private val webSocketClient = httpClient.forEndpoint(endpoint) { pingInterval(PING_INTERVAL) }

    private val longPollClient = httpClient.forEndpoint(endpoint) { readTimeout(longPollIdleTimeout) }

    private val idleSinceSeconds = longPollIdleTimeout.inWholeSeconds + SINCE_MARGIN_SECONDS

    @Volatile
    private var webSocketRefused = false

    /** True once FHEMWEB refused the WebSocket and the stream uses long polling instead. */
    val usesLongPoll: Boolean
        get() = webSocketRefused

    /**
     * Opens the stream: emits [StreamUpdate.Opened] once FHEMWEB has registered
     * it, then one [StreamUpdate.Events] per message, until the collector cancels.
     *
     * The flow does not reconnect after an error: it fails with an
     * [IOException] (including [EventStreamClosedException] when FHEMWEB ends
     * the stream) or a [FhemException], and the caller decides when to open it
     * again and whether to resynchronise (docs/03-architecture.md, 3.6). Only
     * the long-poll rollovers that `fhemweb.js` also performs happen inside the
     * flow, and they lose no events.
     *
     * The collector should not stall: while it does, the WebSocket stops
     * reading, and a missing pong after 30 s ends the connection.
     *
     * @param filter devspec of the watched devices; FHEMWEB evaluates it once when the stream opens.
     * @param since Unix time in seconds; FHEMWEB first sends the `STATE` of every device changed since then.
     */
    fun events(filter: String = ".*", since: Long? = null): Flow<StreamUpdate> {
        require(filter.isNotBlank() && ';' !in filter) { "Invalid inform filter: '$filter'" }
        return flow {
            if (!webSocketRefused) {
                try {
                    emitAll(webSocketEvents(informUrl(filter, since)))
                } catch (e: WebSocketRefusedException) {
                    // A 2xx answer to the upgrade is FHEMWEB's long poll: WebSocket is not
                    // available at all. Other codes (proxy hiccup, 401) only affect this attempt.
                    if (e.code in HTTP_SUCCESS) webSocketRefused = true
                }
            }
            emitAll(longPollEvents(filter, since))
        }
    }

    private fun informUrl(filter: String, since: Long?): HttpUrl {
        val inform = buildString {
            append("type=status;filter=").append(filter)
            if (since != null) append(";since=").append(since)
            append(";fmt=JSON")
        }
        return endpoint.commandUrl.newBuilder()
            .addQueryParameter("inform", inform)
            // fhemweb.js adds it to keep caches out of the way.
            .addQueryParameter("timestamp", clock().toString())
            .build()
    }

    private fun nowSeconds(): Long = clock() / MILLIS_PER_SECOND

    // ---------------------------------------------------------------- WebSocket

    private fun webSocketEvents(url: HttpUrl): Flow<StreamUpdate> = callbackFlow {
        val listener = object : WebSocketListener() {
            @Volatile
            private var opened = false

            override fun onOpen(webSocket: WebSocket, response: Response) {
                // FW_Read registers the stream right after writing the 101 answer.
                opened = true
                trySendBlocking(StreamUpdate.Opened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                // Blocking here pauses reading, which is the back pressure we want.
                val events = EventLineParser.parseMessage(text)
                if (events.isNotEmpty()) trySendBlocking(StreamUpdate.Events(events))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                // Not the server's code: 1005 ("no status") may not be sent back.
                webSocket.close(NORMAL_CLOSURE, null)
                close(EventStreamClosedException("FHEMWEB closed the event stream ($code $reason)".trimEnd()))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                close(EventStreamClosedException("FHEMWEB closed the event stream ($code $reason)".trimEnd()))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // An HTTP answer instead of the upgrade: let long polling try, it
                // also reports a 401 or a wrong webname precisely.
                close(if (!opened && response != null) WebSocketRefusedException(response.code) else t)
            }
        }
        val socket = webSocketClient.newWebSocket(Request.Builder().url(url).build(), listener)
        awaitClose { socket.cancel() }
    }

    /** Internal signal to switch to long polling; never leaves this class. */
    private class WebSocketRefusedException(val code: Int) : IOException("WebSocket upgrade refused (HTTP $code)")

    // ---------------------------------------------------------------- Long polling

    /**
     * Long polling like `fhemweb.js`: after [rolloverBytes] the request is
     * replaced, because the response never ends. The new request is opened
     * before the old one is closed, so no event falls into the gap; events
     * from the overlap arrive twice, which is harmless as they carry absolute
     * values. Without data for the idle timeout the connection counts as dead
     * and is replaced.
     */
    private fun longPollEvents(filter: String, since: Long?): Flow<StreamUpdate> = channelFlow {
        var connection = openLongPoll(filter, since)
        try {
            // FW_initInform registers the stream before it writes the response header.
            send(StreamUpdate.Opened)
            while (true) {
                val current = connection
                connection = coroutineScope {
                    val limitReached = CompletableDeferred<Unit>()
                    val reader = async { pump(current, this@channelFlow, limitReached) }
                    select {
                        limitReached.onAwait {
                            val next = openLongPoll(filter, nowSeconds() - SINCE_MARGIN_SECONDS)
                            connection = next
                            reader.cancel()
                            next
                        }
                        reader.onAwait { end ->
                            if (end == LongPollEnd.SERVER_CLOSED) {
                                throw EventStreamClosedException("FHEMWEB closed the long-poll stream")
                            }
                            current.close()
                            openLongPoll(filter, nowSeconds() - idleSinceSeconds)
                        }
                    }
                }
            }
        } finally {
            connection.close()
        }
    }

    private suspend fun openLongPoll(filter: String, since: Long?): LongPollConnection {
        val call = longPollClient.newCall(Request.Builder().url(informUrl(filter, since)).build())
        val response = call.await()
        try {
            response.requireAccess()
            if (!response.isSuccessful) throw FhemHttpException(response.code, response.message)
        } catch (e: FhemException) {
            response.close()
            throw e
        }
        return LongPollConnection(call, response)
    }

    /**
     * Reads lines until the server ends the response or stays silent for the
     * idle timeout. Cancelling the coroutine cancels the call, which unblocks
     * the read.
     */
    private suspend fun pump(
        connection: LongPollConnection,
        updates: SendChannel<StreamUpdate>,
        limitReached: CompletableDeferred<Unit>,
    ): LongPollEnd = coroutineScope {
        val watchdog = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.close()
            }
        }
        try {
            withContext(ioDispatcher) {
                try {
                    readLines(connection.response.body.source(), updates, limitReached)
                } catch (e: IOException) {
                    // A read aborted by cancelling the call is a cancellation, not a failure.
                    ensureActive()
                    throw e
                }
            }
        } finally {
            watchdog.cancel()
        }
    }

    /**
     * Reads line by line; lines that are already buffered together with the
     * first one form a batch, which approximates FHEMWEB's single write per
     * notification (a TCP segment boundary can still split one).
     */
    private suspend fun readLines(
        source: BufferedSource,
        updates: SendChannel<StreamUpdate>,
        limitReached: CompletableDeferred<Unit>,
    ): LongPollEnd {
        var received = 0L
        while (true) {
            val first = try {
                source.readUtf8Line()
            } catch (e: SocketTimeoutException) {
                return LongPollEnd.IDLE
            } ?: return LongPollEnd.SERVER_CLOSED
            val lines = mutableListOf(first)
            while (source.buffer.indexOf(NEWLINE) >= 0) {
                lines += source.readUtf8LineStrict()
            }
            received += lines.sumOf { it.utf8Size() + 1 }
            val events = lines.flatMap { EventLineParser.parseMessage(it) }
            if (events.isNotEmpty()) updates.send(StreamUpdate.Events(events))
            if (received >= rolloverBytes) limitReached.complete(Unit)
        }
    }

    private enum class LongPollEnd { SERVER_CLOSED, IDLE }

    private class LongPollConnection(private val call: Call, val response: Response) {
        fun close() {
            call.cancel()
            response.close()
        }
    }

    internal companion object {
        /** `fhemweb.js` replaces the long-poll request after 1 MB as well. */
        const val ROLLOVER_BYTES = 1L shl 20

        /** Without ping frames, this is how long a silent long-poll connection may last. */
        val LONG_POLL_IDLE_TIMEOUT = 10.minutes

        /** Keeps NAT routers and mobile networks from dropping a silent WebSocket. */
        val PING_INTERVAL = 30.seconds

        /** Clock differences between phone and FHEM server, plus request time. */
        const val SINCE_MARGIN_SECONDS = 5L

        private const val MILLIS_PER_SECOND = 1000L
        private const val NORMAL_CLOSURE = 1000
        private const val NEWLINE: Byte = 0x0A
        private val HTTP_SUCCESS = 200..299
    }
}
