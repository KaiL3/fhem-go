package de.kail3.fhem.app.core.fhem

import de.kail3.fhem.app.core.model.Device
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import kotlin.time.Duration.Companion.seconds

/**
 * HTTP access to one FHEMWEB instance: connection check, CSRF token and
 * commands (docs/02-fhem-interface.md, 2.3, 2.4 and 2.7).
 *
 * Commands are sent as `POST <base>?XHR=1` with the form fields `cmd` and
 * `fwcsrf`, never over the WebSocket. If FHEMWEB rejects the token with `400`
 * (it changes with every FHEM restart), the token is fetched again and the
 * command is repeated exactly once.
 *
 * @param httpClient app-wide client carrying the TLS configuration; it is not modified.
 */
class FhemHttpClient(
    private val endpoint: FhemEndpoint,
    httpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    // FHEM executes commands one at a time; a busy installation can take a while to answer.
    private val client = httpClient.forEndpoint(endpoint) { readTimeout(COMMAND_READ_TIMEOUT) }
    private val tokenLock = Mutex()

    /** The CSRF token once fetched; [CsrfToken.value] is null if the instance uses none. */
    @Volatile
    private var token: CsrfToken? = null

    /**
     * Checks the connection and fetches the CSRF token.
     *
     * @return the token, or null if the FHEMWEB instance runs without one (`csrfToken none`).
     * @throws FhemAuthException if the login is rejected.
     * @throws FhemRedirectException if the URL does not point to the FHEMWEB instance.
     */
    suspend fun connect(): String? = renewToken(stale = token).value

    /** Reads all devices, or a single one after a structural change. */
    suspend fun jsonList2(device: String? = null): List<Device> {
        val response = execute(CommandBuilder.jsonList2(device))
        return try {
            JsonList2Parser.parse(response)
        } catch (e: IllegalArgumentException) {
            throw FhemProtocolException("Unexpected jsonlist2 response: ${response.take(MAX_ERROR_TEXT)}", e)
        }
    }

    /**
     * Sends `set <device> <command> <arguments>`.
     *
     * @return null on success; FHEM's text otherwise (for `set`, any text is an error or notice).
     */
    suspend fun set(device: String, command: String, vararg arguments: String): String? =
        execute(CommandBuilder.set(device, command, *arguments)).trim().ifEmpty { null }

    /** Sends `set <device> <value>` for a command without a name (`setList :slider,…`). */
    suspend fun setValue(device: String, value: String): String? =
        execute(CommandBuilder.setValue(device, value)).trim().ifEmpty { null }

    /** Sends `get <device> <command> <arguments>` and returns the result text. */
    suspend fun get(device: String, command: String, vararg arguments: String): String =
        execute(CommandBuilder.get(device, command, *arguments))

    /**
     * Executes a command that has already been built safely (see [CommandBuilder])
     * and returns FHEM's answer as text.
     */
    suspend fun execute(command: String): String = withContext(ioDispatcher) {
        val current = token ?: renewToken(stale = null)
        post(command, current).use { first ->
            if (first.code != HTTP_BAD_REQUEST) return@withContext readResult(first)
        }
        val renewed = renewToken(stale = current)
        post(command, renewed).use { readResult(it) }
    }

    private suspend fun post(command: String, csrf: CsrfToken): Response {
        val form = FormBody.Builder(Charsets.UTF_8).add("cmd", command)
        csrf.value?.let { form.add("fwcsrf", it) }
        val request = Request.Builder().url(endpoint.commandUrl).post(form.build()).build()
        return client.newCall(request).await()
    }

    private fun readResult(response: Response): String {
        response.requireAccess()
        val text = response.body.string()
        if (!response.isSuccessful) {
            throw FhemHttpException(response.code, text.ifBlank { response.message }.take(MAX_ERROR_TEXT))
        }
        return text
    }

    /**
     * Fetches the token unless another caller has already replaced [stale]
     * meanwhile, so that callers rejected with the same token fetch it only once.
     */
    private suspend fun renewToken(stale: CsrfToken?): CsrfToken = tokenLock.withLock {
        token?.takeIf { it !== stale }?.let { return it }
        withContext(ioDispatcher) { fetchToken() }.also { token = it }
    }

    private suspend fun fetchToken(): CsrfToken {
        val probe = Request.Builder().url(endpoint.commandUrl).get().build()
        client.newCall(probe).await().use { response ->
            response.requireAccess()
            if (!response.isSuccessful) throw FhemHttpException(response.code, response.message)
            response.header(CSRF_HEADER)?.let { return CsrfToken(it) }
        }
        // The header can be switched off (csrfTokenHTTPHeader 0): read the token from the page.
        val page = Request.Builder().url(endpoint.baseUrl).get().build()
        client.newCall(page).await().use { response ->
            response.requireAccess()
            if (!response.isSuccessful) throw FhemHttpException(response.code, response.message)
            return CsrfToken(csrfInPage.find(response.body.string())?.groupValues?.get(1))
        }
    }

    /** Wrapper, so that "no token" (value null) differs from "not fetched yet" (no instance). */
    private class CsrfToken(val value: String?)

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val MAX_ERROR_TEXT = 200
        val COMMAND_READ_TIMEOUT = 30.seconds

        /** FHEMWEB writes `<body … fwcsrf='<token>'>` (FW_answerCall). */
        val csrfInPage = Regex("""fwcsrf='([^']*)'""")
    }
}
