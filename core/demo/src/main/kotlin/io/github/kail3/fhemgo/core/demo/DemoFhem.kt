package io.github.kail3.fhemgo.core.demo

import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import java.io.IOException
import java.time.Clock
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * The built-in demo FHEM (INS-09, docs/03-architecture.md, 3.12): an OkHttp
 * interceptor that answers every request to [HOST] like FHEMWEB, from a
 * simulated house instead of the network. Requests to any other host pass
 * through unchanged.
 *
 * The demo answers at the root of its host and ignores a webname, so an
 * address with `/fhem` reaches it as well.
 *
 * The app adds it to its OkHttp client, so the demo instance runs through
 * the same code as a real installation: connection test, CSRF token,
 * `jsonlist2`, commands, the event stream and the charts. Like a FHEMWEB
 * without `Digest::SHA`, the demo has no WebSocket; the app then uses long
 * polling, as it does for such an installation.
 *
 * @param language the language of room names and aliases, read for every `jsonlist2`.
 */
class DemoFhem(
    private val clock: Clock = Clock.systemDefaultZone(),
    private val language: () -> String = { Locale.getDefault().language },
    private val random: Random = Random.Default,
) : Interceptor {

    private val csrfToken = "csrf_" + (1..TOKEN_DIGITS).joinToString("") { random.nextInt(DECIMAL_DIGITS).toString() }

    // Read on the first request, on an OkHttp thread.
    private val house by lazy { DemoHouse(DemoDefinition.load(), clock, random, csrfToken) }

    /** Number of open event streams, for tests. */
    internal val openStreams: Int get() = house.openStreams

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.host.equals(HOST, ignoreCase = true)) return chain.proceed(request)
        return answer(request, chain.call())
    }

    private fun answer(request: Request, call: Call): Response {
        val parameters = parameters(request)
        // No WebSocket in the demo: the app falls back to long polling.
        if (request.header("Upgrade").equals("websocket", ignoreCase = true)) return response(request, HTTP_OK)

        val segments = request.url.pathSegments.filter { it.isNotEmpty() }
        val folder = segments.indexOfFirst { it == "gplot" || it == "icons" }
        if (folder >= 0) return file(request, segments.drop(folder))

        parameters["inform"]?.let { return eventStream(request, call, it) }
        val command = parameters["cmd"]
        if (command == null) {
            val page = if (parameters["XHR"] == "1") "" else "<html><body fwcsrf='$csrfToken' longpoll='1'></body></html>"
            return response(request, HTTP_OK, page.toResponseBody(HTML))
        }
        if (parameters["fwcsrf"] != csrfToken) {
            val message = "FHEMWEB WEB CSRF error: ${parameters["fwcsrf"]} ne $csrfToken for command $command"
            return response(request, HTTP_BAD_REQUEST, message.toResponseBody(TEXT))
        }
        return response(request, HTTP_OK, house.execute(command, language()).toResponseBody(TEXT))
    }

    /** `.gplot` files of the demo; there are no FHEM icons, so the app shows its own symbols. */
    private fun file(request: Request, segments: List<String>): Response {
        val name = segments.getOrNull(1)?.takeIf { segments.size == 2 && segments[0] == "gplot" && GPLOT_NAME.matches(it) }
        val content = name?.let { DemoDefinition.file("gplot/$it") }
            ?: return response(request, HTTP_NOT_FOUND, "File not found".toResponseBody(TEXT))
        return response(request, HTTP_OK, content.toResponseBody(TEXT))
    }

    /** `inform=type=status;filter=<devspec>;since=<seconds>;fmt=JSON`: a response that ends only when the app closes it. */
    private fun eventStream(request: Request, call: Call, inform: String): Response {
        val options = inform.split(';').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val stream = house.openStream(options["filter"] ?: ".*", options["since"]?.toLongOrNull())
        val body = EventSource(stream, call).buffer().asResponseBody(STREAM, contentLength = -1)
        return response(request, HTTP_OK, body)
    }

    /**
     * Hands out the lines of the stream. While it waits it drives the
     * simulation; closing the response, or cancelling the call, ends it.
     */
    private inner class EventSource(private val stream: DemoHouse.EventStream, private val call: Call) : Source {
        private val pending = Buffer()

        override fun read(sink: Buffer, byteCount: Long): Long {
            while (pending.size == 0L) {
                if (stream.isClosed || call.isCanceled()) throw IOException("Event stream closed")
                val lines = stream.queue.poll(POLL_MILLIS, TimeUnit.MILLISECONDS)
                house.tick()
                lines?.forEach { pending.writeUtf8(it).writeUtf8("\n") }
            }
            return pending.read(sink, byteCount)
        }

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() = stream.close()
    }

    /** Query and form parameters; the form wins, as in FHEMWEB. */
    private fun parameters(request: Request): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val url = request.url
        for (index in 0 until url.querySize) result[url.queryParameterName(index)] = url.queryParameterValue(index).orEmpty()
        (request.body as? FormBody)?.let { form -> for (index in 0 until form.size) result[form.name(index)] = form.value(index) }
        return result
    }

    /** Every FHEMWEB response carries the CSRF token in a header. */
    private fun response(request: Request, code: Int, body: ResponseBody = "".toResponseBody(TEXT)): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(MESSAGES[code].orEmpty())
            .header(CSRF_HEADER, csrfToken)
            .body(body)
            .build()

    companion object {
        /** Host of the demo instance; the top-level domain `.invalid` never resolves (RFC 2606). */
        const val HOST = "demo.invalid"

        /** Address of the demo instance. */
        const val URL = "http://$HOST"

        /** True if [url] points to the demo. */
        fun isDemoUrl(url: String): Boolean = url.toHttpUrlOrNull()?.host.equals(HOST, ignoreCase = true)

        /**
         * The dashboard the app fills in when it creates the demo instance
         * (DSH-01), in its order, so that the demo starts on a dashboard.
         */
        val FAVOURITES: List<DemoFavourite> = listOf(
            DemoFavourite("LivingRoom_Light", wide = true),
            DemoFavourite("LivingRoom_Heating"),
            DemoFavourite("Kitchen_Window"),
            DemoFavourite("LivingRoom_Shutter", wide = true),
            DemoFavourite("LivingRoom_TV"),
            DemoFavourite("Kitchen_CoffeeMaker"),
            DemoFavourite("Garden_Weather"),
            DemoFavourite("Residents"),
        )

        private const val CSRF_HEADER = "X-FHEM-csrfToken"
        private const val TOKEN_DIGITS = 15
        private const val DECIMAL_DIGITS = 10
        private const val POLL_MILLIS = 250L
        private const val HTTP_OK = 200
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_NOT_FOUND = 404
        private val MESSAGES = mapOf(HTTP_OK to "OK", HTTP_BAD_REQUEST to "Bad Request", HTTP_NOT_FOUND to "Not Found")
        private val GPLOT_NAME = Regex("^[A-Za-z0-9_-][A-Za-z0-9._-]*\\.gplot$")
        private val TEXT = "text/plain; charset=UTF-8".toMediaType()
        private val HTML = "text/html; charset=UTF-8".toMediaType()
        private val STREAM = "application/octet-stream; charset=UTF-8".toMediaType()
    }
}
