package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.fhem.tls.EndpointTrust
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Header in which FHEMWEB announces its CSRF token (attribute `csrfTokenHTTPHeader`). */
internal const val CSRF_HEADER = "X-FHEM-csrfToken"

/**
 * Derives a client for [endpoint] from the app-wide client. HTTPS endpoints
 * get their own trust: system CAs with host name check, a pinned public key,
 * or authorities the user installed if the endpoint allows them (see
 * [EndpointTrust]). Redirects are not followed: FHEMWEB only
 * redirects when the webname is wrong, and that must be reported.
 * [configure] adds settings such as timeouts.
 */
internal fun OkHttpClient.forEndpoint(
    endpoint: FhemEndpoint,
    configure: OkHttpClient.Builder.() -> Unit = {},
): OkHttpClient {
    val builder = newBuilder().followRedirects(false).followSslRedirects(false)
    if (endpoint.baseUrl.isHttps) {
        val trust = EndpointTrust(endpoint.baseUrl.host, endpoint.baseUrl.port, endpoint.certificatePins, endpoint.trustUserAuthorities)
        builder.sslSocketFactory(trust.socketFactory, trust.trustManager).hostnameVerifier(trust.hostnameVerifier)
    }
    endpoint.credentials?.let { builder.addInterceptor(PreemptiveBasicAuth(it)) }
    builder.configure()
    return builder.build()
}

/**
 * Sends the login with every request from the start (docs/02-fhem-interface.md,
 * 2.3): saves the 401 round trip and is required for the WebSocket handshake.
 */
private class PreemptiveBasicAuth(credentials: FhemCredentials) : Interceptor {
    private val header = Credentials.basic(credentials.user, credentials.password, Charsets.UTF_8)

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("Authorization", header).build())
}

/** Executes the call asynchronously; cancelling the coroutine cancels the call. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }

            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }
        },
    )
}

/** Turns the status codes FHEMWEB uses for "you cannot get in" into exceptions. */
internal fun Response.requireAccess() {
    when {
        code == 401 -> throw FhemAuthException(realmOf(header("WWW-Authenticate")))
        code in 300..399 -> throw FhemRedirectException(header("Location"))
    }
}

private val realmPattern = Regex("""realm="([^"]*)"""")

private fun realmOf(challenge: String?): String? = challenge?.let { realmPattern.find(it)?.groupValues?.get(1) }
