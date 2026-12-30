package io.github.kail3.fhemgo.core.testing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketHandler
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Buffer
import okio.BufferedSink
import okio.Socket
import okio.buffer
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/**
 * An HTTP server that answers like FHEMWEB (`FHEM/01_FHEMWEB.pm`), for tests
 * that must not touch a real FHEM installation.
 *
 * It covers what the app relies on: Basic Auth via `allowed`, the redirect for
 * a wrong webname, the CSRF token in header or page, `400` for a wrong token,
 * `jsonlist2` from the recorded fixture, and the event stream as WebSocket or
 * long poll. Any other command is recorded and answered by [commandHandler],
 * so modifying commands are only ever "executed" here.
 *
 * All settings may be changed while the server runs.
 */
class FakeFhemServer(
    /**
     * FHEMWEB attribute `webname`: the first path segment. Empty for a
     * reverse proxy that serves FHEMWEB without a path.
     */
    val webName: String = "fhem",
) : AutoCloseable {

    /** Login required by an `allowed` device, or null for none. */
    data class Login(val user: String, val password: String)

    /** A request as FHEMWEB sees it after `FW_digestCgi`. */
    data class FakeRequest(
        val method: String,
        val path: String,
        val parameters: Map<String, String>,
        val headers: Headers,
    ) {
        val isWebSocket: Boolean get() = headers["Upgrade"].equals("websocket", ignoreCase = true)

        /** The `;`-separated `inform` parameter as key/value pairs; empty for other requests. */
        val inform: Map<String, String>
            get() = parameters["inform"]?.split(';')?.associate { it.substringBefore('=') to it.substringAfter('=', "") }
                .orEmpty()
    }

    private val server = MockWebServer()
    private val tokens = AtomicInteger()
    private val recordedRequests = CopyOnWriteArrayList<FakeRequest>()
    private val recordedCommands = CopyOnWriteArrayList<String>()
    private val streams = CopyOnWriteArrayList<EventStream>()

    @Volatile
    private var closed = false

    /** `csrfToken` of the FHEMWEB device; null means `csrfToken none`. Changes with [restart]. */
    @Volatile
    var csrfToken: String? = nextToken()

    /** Attribute `csrfTokenHTTPHeader`: if false, the token is only in the HTML page. */
    @Volatile
    var sendCsrfHeader: Boolean = true

    @Volatile
    var login: Login? = null

    /** `basicAuthMsg` of the `allowed` device, sent as realm. */
    @Volatile
    var realm: String = "FHEM: login required"

    /** False mimics a FHEM without `Digest::SHA`: an upgrade request gets a long-poll answer. */
    @Volatile
    var webSocketSupported: Boolean = true

    /** Static files below the web name, e.g. `gplot/climate.gplot`; other files answer 404. */
    @Volatile
    var files: Map<String, String> = emptyMap()

    /** Answer to `jsonlist2`; `jsonlist2 <name>` returns the matching entry of it. */
    @Volatile
    var jsonList2: String = Fixtures.read(Fixtures.JSONLIST2_SAMPLE)

    /** Lines sent as soon as an event stream opens, like the `since` states of FHEMWEB. */
    @Volatile
    var initialEventLines: List<String> = emptyList()

    /** Answers every command other than `jsonlist2`; the default is an empty answer (success). */
    @Volatile
    var commandHandler: (String) -> String = { "" }

    /**
     * Called with every accepted command, `jsonlist2` included, before it is
     * answered; lets a test change state while FHEM "executes" a command.
     */
    @Volatile
    var onCommand: (String) -> Unit = {}

    /** Every command received with a valid token, in order. */
    val commands: List<String> get() = recordedCommands.toList()

    /** Every request received, in order, including rejected ones. */
    val requests: List<FakeRequest> get() = recordedRequests.toList()

    /** Event streams currently open, WebSocket and long poll. */
    val openEventStreams: Int get() = streams.count { it.isOpen }

    /**
     * Serves HTTPS, by default with the self-signed certificate of
     * [Fixtures.SELF_SIGNED_KEYSTORE] like FHEMWEB with `attr <web> HTTPS 1`.
     * Call before the server starts.
     */
    fun useHttps(context: SSLContext = Fixtures.selfSignedServerContext()) {
        check(!server.started) { "useHttps must be called before the server starts" }
        server.useHttps(context.socketFactory)
    }

    /** `http(s)://<host>:<port>/<webname>`; starts the server if needed. */
    val baseUrl: HttpUrl
        get() {
            start()
            return server.url("/$webName")
        }

    @Synchronized
    fun start() {
        if (server.started) return
        server.dispatcher = FhemDispatcher()
        server.start()
    }

    /** Like a FHEM restart: a new CSRF token, and all event streams end. */
    fun restart() {
        if (csrfToken != null) csrfToken = nextToken()
        closeEventStreams()
    }

    /**
     * Sends the event lines (`["key","value","html"]`) of one FHEM notification
     * to every open stream, in one WebSocket message or one write, as FW_Notify does.
     */
    fun pushEvents(vararg lines: String) {
        streams.forEach { it.send(lines.toList()) }
    }

    /** Ends every stream from the server side, also one whose response is still on its way. */
    fun closeEventStreams() {
        streams.forEach { it.close() }
    }

    override fun close() {
        closed = true
        closeEventStreams()
        server.close()
    }

    private fun nextToken(): String = "csrf_%015d".format(tokens.incrementAndGet())

    private inner class FhemDispatcher : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val fake = FakeRequest(
                method = request.method,
                path = request.url.encodedPath,
                parameters = digestCgi(request),
                headers = request.headers,
            )
            recordedRequests += fake

            val required = login
            if (required != null &&
                request.headers["Authorization"] != Credentials.basic(required.user, required.password, Charsets.UTF_8)
            ) {
                return response(401).setHeader("WWW-Authenticate", "Basic realm=\"$realm\"").build()
            }
            // FHEMWEB upgrades before it looks at the path (FW_Read).
            if (fake.isWebSocket && webSocketSupported && fake.parameters.containsKey("inform")) {
                return webSocketResponse()
            }
            val filePrefix = if (webName.isEmpty()) "/" else "/$webName/"
            if (fake.path.startsWith(filePrefix) && fake.path.length > filePrefix.length) {
                val file = files[fake.path.removePrefix(filePrefix)] ?: return response(404).body("File not found").build()
                return response(200).setHeader("Content-Type", "text/plain; charset=UTF-8").body(file).build()
            }
            if (fake.path != "/$webName" && fake.path != "/$webName/") {
                return response(302).setHeader("Location", "/$webName").build()
            }
            if (fake.parameters.containsKey("inform")) return longPollResponse()

            val command = fake.parameters["cmd"] ?: return pageResponse(xhr = fake.parameters["XHR"] == "1")
            val token = csrfToken
            if (token != null && fake.parameters["fwcsrf"] != token && !csrfExempt.containsMatchIn(command)) {
                return response(400)
                    .body("FHEMWEB WEB CSRF error: ${fake.parameters["fwcsrf"]} ne $token for command $command")
                    .build()
            }
            recordedCommands += command
            onCommand(command)
            return response(200)
                .setHeader("Content-Type", "text/plain; charset=UTF-8")
                .body(answer(command))
                .build()
        }

        private fun answer(command: String): String {
            val parts = command.trim().split(Regex("\\s+"))
            return when {
                parts[0] == "jsonlist2" && parts.size == 1 -> jsonList2
                parts[0] == "jsonlist2" -> jsonList2For(parts[1])
                else -> commandHandler(command)
            }
        }

        private fun pageResponse(xhr: Boolean): MockResponse {
            val token = csrfToken
            val body = if (xhr) {
                ""
            } else {
                val attribute = if (token != null) " fwcsrf='$token'" else ""
                "<html><body name='$webName'$attribute longpoll='1'></body></html>"
            }
            return response(200).setHeader("Content-Type", "text/html; charset=UTF-8").body(body).build()
        }

        private fun webSocketResponse(): MockResponse {
            val stream = WebSocketEventStream()
            streams += stream
            return response(101).webSocketUpgrade(stream).build()
        }

        private fun longPollResponse(): MockResponse {
            val stream = LongPollEventStream()
            streams += stream
            return response(200)
                .removeHeader("Content-Length")
                .setHeader("Content-Type", "application/octet-stream; charset=UTF-8")
                .socketHandler(
                    object : SocketHandler {
                        // No Content-Length: the body ends when the connection closes, as in FW_initInform.
                        override fun handle(socket: Socket) {
                            stream.started = true
                            // The client sends nothing after its request: end of input means it left.
                            thread(isDaemon = true, name = "FakeFhemServer long-poll watcher") {
                                try {
                                    socket.source.buffer().exhausted()
                                } catch (e: IOException) {
                                    // Closed from this side.
                                }
                                stream.close()
                            }
                            try {
                                socket.sink.buffer().use { sink -> stream.pump(sink) }
                            } catch (e: IOException) {
                                // The client went away.
                            } finally {
                                streams -= stream
                                socket.cancel()
                            }
                        }
                    },
                )
                .build()
        }

        /** Every response carries the token header, as FHEMWEB's `$FW_headerlines` do. */
        private fun response(code: Int): MockResponse.Builder {
            val builder = MockResponse.Builder().code(code)
            val token = csrfToken
            if (sendCsrfHeader && token != null) builder.setHeader(CSRF_HEADER, token)
            return builder
        }
    }

    private fun jsonList2For(device: String): String {
        val root = Json.parseToJsonElement(jsonList2).jsonObject
        val matches = root.getValue("Results").jsonArray.filter {
            it.jsonObject["Name"]?.jsonPrimitive?.content == device
        }
        return JsonObject(
            root + mapOf(
                "Arg" to JsonPrimitive(device),
                "Results" to JsonArray(matches),
                "totalResultsReturned" to JsonPrimitive(matches.size),
            ),
        ).toString()
    }

    /**
     * A stream is registered when the request is dispatched, before its
     * response goes out, as FHEMWEB registers the client in the same call
     * that answers it: whatever a test pushes or closes once the client saw
     * the response reaches the client. MockWebServer only starts the server
     * side after it has sent the response, so a stream keeps what comes
     * earlier until then.
     */
    private interface EventStream {
        /** True while the server side runs, until either side ends the stream. */
        val isOpen: Boolean
        fun send(lines: List<String>)
        fun close()
    }

    /** FHEMWEB sends the initial block as one frame and every later notification as its own frame. */
    private inner class WebSocketEventStream : WebSocketListener(), EventStream {
        private val lock = Any()
        private var socket: WebSocket? = null
        private val pending = mutableListOf<String>()
        private var closeRequested = false

        override val isOpen: Boolean get() = synchronized(lock) { socket != null && !closeRequested }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            synchronized(lock) {
                socket = webSocket
                val initial = initialEventLines
                if (initial.isNotEmpty()) webSocket.send(initial.joinToString("") { "$it\n" })
                pending.forEach { webSocket.send(it) }
                pending.clear()
                if (closeRequested) webSocket.close(NORMAL_CLOSURE, CLOSE_REASON)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            streams -= this
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            streams -= this
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            streams -= this
        }

        override fun send(lines: List<String>) {
            if (lines.isEmpty()) return
            val frame = lines.joinToString("") { "$it\n" }
            synchronized(lock) {
                val open = socket
                if (open != null) {
                    open.send(frame)
                } else if (!closeRequested) {
                    pending.add(frame)
                }
            }
        }

        override fun close() {
            streams -= this
            synchronized(lock) {
                closeRequested = true
                socket?.close(NORMAL_CLOSURE, CLOSE_REASON)
            }
        }
    }

    private inner class LongPollEventStream : EventStream {
        private val queue = LinkedBlockingQueue<List<String>>()

        @Volatile
        var started = false

        @Volatile
        private var ended = false

        override val isOpen: Boolean get() = started && !ended

        /** Writes the initial block, then every notification pushed until the stream ends, also before [started]. */
        fun pump(sink: BufferedSink) {
            sink.writeLines(initialEventLines)
            while (true) {
                val lines = queue.poll(POLL_MILLIS, TimeUnit.MILLISECONDS)
                if (lines != null) sink.writeLines(lines) else if (ended || closed) break
            }
        }

        private fun BufferedSink.writeLines(lines: List<String>) {
            lines.forEach { writeUtf8(it).writeUtf8("\n") }
            flush()
        }

        override fun send(lines: List<String>) {
            queue.put(lines)
        }

        override fun close() {
            streams -= this
            ended = true
        }
    }

    private companion object {
        const val CSRF_HEADER = "X-FHEM-csrfToken"
        const val NORMAL_CLOSURE = 1000
        const val CLOSE_REASON = "FHEM restart"
        const val POLL_MILLIS = 20L
        const val HEX_RADIX = 16

        /** Commands FHEMWEB accepts without a token (FW_answerCall). */
        val csrfExempt = Regex("style (list|select|eventMonitor)")

        /**
         * Parameters as `FW_digestCgi` reads them: query and form body joined by
         * `&`, `+` becomes a space, then `%XX` is decoded, then the pair is split
         * at the first `=`. The last value of a key wins.
         */
        fun digestCgi(request: RecordedRequest): Map<String, String> {
            val query = request.url.encodedQuery.orEmpty()
            val form = request.body?.utf8().orEmpty()
            return listOf(query, form)
                .filter { it.isNotEmpty() }
                .joinToString("&")
                .split('&')
                .filter { it.isNotEmpty() }
                .associate { pair ->
                    val decoded = percentDecode(pair.replace('+', ' '))
                    decoded.substringBefore('=') to decoded.substringAfter('=', "")
                }
        }

        private fun percentDecode(text: String): String {
            val bytes = Buffer()
            var i = 0
            while (i < text.length) {
                val percent = text.indexOf('%', i)
                if (percent < 0) {
                    bytes.writeUtf8(text, i, text.length)
                    break
                }
                bytes.writeUtf8(text, i, percent)
                if (percent + 2 < text.length && text[percent + 1].isHexDigit() && text[percent + 2].isHexDigit()) {
                    bytes.writeByte(text.substring(percent + 1, percent + 3).toInt(HEX_RADIX))
                    i = percent + 3
                } else {
                    bytes.writeUtf8("%")
                    i = percent + 1
                }
            }
            return bytes.readUtf8()
        }

        private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
    }
}
