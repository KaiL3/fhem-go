package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.FhemAuthException
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemEventStream
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.fhem.FhemHttpException
import io.github.kail3.fhemgo.core.fhem.FhemProtocolException
import io.github.kail3.fhemgo.core.fhem.FhemRedirectException
import io.github.kail3.fhemgo.core.fhem.tls.untrustedCertificate
import io.github.kail3.fhemgo.core.model.ConnectionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow
import kotlin.random.Random
import kotlin.time.Duration

/**
 * Runtime object of one connected FHEM instance (docs/03-architecture.md, 3.4
 * to 3.6): picks an endpoint, keeps the devices in sync and reconnects with
 * exponential backoff after failures. In [SyncMode.Manual] it loads the
 * devices once per [reconnectNow] instead and does not retry by itself.
 *
 * The session is idle until [run] is called and stops when that call is
 * cancelled; [devices] keeps its content in between, so the UI can show the
 * last known state.
 *
 * @param endpoints the instance's addresses in order of priority, each with the login.
 * @param httpClient app-wide client carrying the TLS configuration.
 */
class FhemSession(
    private val endpoints: List<FhemEndpoint>,
    private val httpClient: OkHttpClient,
    private val timings: SessionTimings = SessionTimings(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val random: Random = Random.Default,
) {
    init {
        require(endpoints.isNotEmpty()) { "An instance needs at least one endpoint" }
    }

    val devices = DeviceStore()

    /** The hosts of the instance's addresses, in order of priority. */
    val hosts: List<String> = endpoints.map { it.baseUrl.host }

    private val connectionState = MutableStateFlow(ConnectionState.Paused)
    val state: StateFlow<ConnectionState> = connectionState.asStateFlow()

    private val confirmed = MutableStateFlow<Instant?>(null)

    /**
     * When [devices] were last known to match FHEM: the moment the session
     * stopped being live, or the last load in [SyncMode.Manual]; null before.
     * While [state] is Live, they match now. It is set before [state]
     * changes, so whoever sees the new state also sees the time.
     */
    val confirmedAt: StateFlow<Instant?> = confirmed.asStateFlow()

    private val failure = MutableStateFlow<Exception?>(null)

    /** The failure behind the current state; cleared before [state] turns Live or Manual again. */
    val lastError: StateFlow<Exception?> = failure.asStateFlow()

    private val currentEndpoint = MutableStateFlow<FhemEndpoint?>(null)

    /** The endpoint in use while connected. */
    val endpoint: StateFlow<FhemEndpoint?> = currentEndpoint.asStateFlow()

    private val selector = EndpointSelector(httpClient, timings, ioDispatcher)
    private val reconnectRequests = Channel<Unit>(Channel.CONFLATED)
    private val running = AtomicBoolean(false)

    @Volatile
    private var client: FhemHttpClient? = null

    /** CSRF token of the current connection; identifies the FHEMWEB device the app talks to. */
    val csrfToken: String?
        get() = client?.csrfToken

    /** Index of the endpoint that worked last; it is tried first next time. */
    @Volatile
    private var preferred = 0

    /**
     * Connects and stays connected until the calling coroutine is cancelled.
     * Failures do not end the call: they are shown in [state] and [lastError].
     * Only one call may run at a time.
     *
     * In [SyncMode.Manual], the devices are loaded at the start and on every
     * [reconnectNow]; the connection stays for commands, without an event
     * stream. After a failure the session waits for the next request.
     */
    suspend fun run(mode: SyncMode = SyncMode.Live): Nothing {
        check(running.compareAndSet(false, true)) { "The session is already running" }
        try {
            var failures = 0
            while (true) {
                reconnectRequests.tryReceive()
                val error = connectUntilFailure(mode, onLive = { failures = 0 }) ?: continue
                failure.value = (error as? EndpointUnreachable)?.cause as? Exception ?: error
                when {
                    error is FhemAuthException -> waitForRequest(ConnectionState.AuthFailed)
                    // Only the user can decide to trust the certificate; retrying would not help.
                    error.untrustedCertificate() != null -> waitForRequest(ConnectionState.CertificateUntrusted)
                    error.isConfigurationError() -> waitForRequest(ConnectionState.ConfigurationError)
                    // Loading again is up to the user (or a network change).
                    mode == SyncMode.Manual -> waitForRequest(ConnectionState.Offline)
                    else -> {
                        moveTo(if (error is EndpointUnreachable) ConnectionState.Offline else ConnectionState.Reconnecting)
                        withTimeoutOrNull(backoff(failures++)) { reconnectRequests.receive() }
                    }
                }
            }
        } finally {
            client = null
            currentEndpoint.value = null
            moveTo(ConnectionState.Paused)
            running.set(false)
        }
    }

    /**
     * Connects again right away: skips a running backoff, retries after a
     * rejected login, or replaces a working connection, e.g. after the network
     * changed and another endpoint may be the better one. In
     * [SyncMode.Manual] this loads the devices again.
     */
    fun reconnectNow() {
        reconnectRequests.trySend(Unit)
    }

    /**
     * Runs [block] with the client of the current connection.
     *
     * @throws NotConnectedException if there is no connection at the moment.
     */
    suspend fun <T> withConnection(block: suspend (FhemHttpClient) -> T): T {
        val current = client ?: throw NotConnectedException()
        return block(current)
    }

    /**
     * Reads [device] again and updates it in [devices], or removes it if FHEM
     * no longer knows it. Without an event stream (manual mode), this is how a
     * command's effect becomes visible.
     *
     * @throws NotConnectedException if there is no connection at the moment.
     */
    suspend fun reload(device: String) {
        val current = client ?: throw NotConnectedException()
        val loaded = current.jsonList2(device).firstOrNull { it.name == device }
        if (loaded != null) devices.put(loaded) else devices.remove(device)
    }

    /** Returns the failure, or null if [reconnectNow] interrupted the connection. */
    private suspend fun connectUntilFailure(mode: SyncMode, onLive: () -> Unit): Exception? = supervisorScope {
        val connection = async { connectAndSync(mode, onLive) }
        try {
            select {
                connection.onAwait { it }
                reconnectRequests.onReceive {
                    connection.cancel()
                    null
                }
            }
        } catch (e: CancellationException) {
            connection.cancel()
            throw e
        } catch (e: Exception) {
            e
        }
    }

    private suspend fun connectAndSync(mode: SyncMode, onLive: () -> Unit): Nothing {
        moveTo(ConnectionState.SelectingEndpoint)
        val candidates = endpoints.indices.sortedBy { if (it == preferred) -1 else it }
        val selected = try {
            selector.select(candidates.map { endpoints[it] })
        } catch (e: IOException) {
            throw EndpointUnreachable(e)
        }
        val index = candidates[selected.index]
        preferred = index
        val endpoint = endpoints[index]
        client = selected.client
        currentEndpoint.value = endpoint
        try {
            if (mode == SyncMode.Manual) loadOnce(selected.client, onLive)
            val stream = FhemEventStream(endpoint, httpClient, ioDispatcher)
            SyncEngine(
                snapshot = { device -> selected.client.jsonList2(device) },
                events = { stream.events() },
                store = devices,
                onPhase = { phase ->
                    // Clear the failure first: whoever sees Live must not see it any more.
                    if (phase == SyncPhase.Live) {
                        failure.value = null
                        onLive()
                    }
                    moveTo(
                        when (phase) {
                            SyncPhase.ConnectingStream -> ConnectionState.ConnectingStream
                            SyncPhase.Syncing -> ConnectionState.Syncing
                            SyncPhase.Live -> ConnectionState.Live
                        },
                    )
                },
            ).run()
        } finally {
            client = null
            currentEndpoint.value = null
        }
    }

    /** Manual mode: one snapshot, then the connection only serves commands until cancelled. */
    private suspend fun loadOnce(client: FhemHttpClient, onLive: () -> Unit): Nothing {
        moveTo(ConnectionState.Syncing)
        devices.replaceAll(client.jsonList2())
        // Cleared first, as for Live: whoever sees Manual must not see the old failure.
        failure.value = null
        onLive()
        confirmed.value = Instant.now()
        moveTo(ConnectionState.Manual)
        awaitCancellation()
    }

    private suspend fun waitForRequest(state: ConnectionState) {
        moveTo(state)
        reconnectRequests.receive()
    }

    /** Changes [state]; leaving Live first records until when the devices were confirmed. */
    private fun moveTo(next: ConnectionState) {
        if (connectionState.value == ConnectionState.Live && next != ConnectionState.Live) confirmed.value = Instant.now()
        connectionState.value = next
    }

    private fun backoff(failures: Int): Duration {
        val exponential = timings.initialBackoff * 2.0.pow(failures.coerceAtMost(MAX_DOUBLINGS))
        val base = minOf(exponential, timings.maxBackoff)
        return base * (1 + timings.jitter * (random.nextDouble() * 2 - 1))
    }

    /** Errors only a changed configuration can fix; retrying would not help. */
    private fun Exception.isConfigurationError(): Boolean = when (this) {
        is FhemRedirectException, is FhemProtocolException -> true
        is FhemHttpException -> code in CLIENT_ERRORS && code !in TRANSIENT_CLIENT_ERRORS
        else -> false
    }

    /** No endpoint answered at all, as opposed to a connection that broke. */
    private class EndpointUnreachable(cause: IOException) : IOException(cause.message, cause)

    private companion object {
        const val MAX_DOUBLINGS = 16
        val CLIENT_ERRORS = 400..499

        /** Request timeout and rate limiting, e.g. from a reverse proxy. */
        val TRANSIENT_CLIENT_ERRORS = setOf(408, 429)
    }
}

/** A command needs a connection, but the session is not connected right now. */
class NotConnectedException : IOException("Not connected to FHEM")
