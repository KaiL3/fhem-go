package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.FhemAuthException
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemException
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.fhem.FhemRedirectException
import io.github.kail3.fhemgo.core.fhem.tls.untrustedCertificate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Picks the endpoint of an instance that answers first ("Happy Eyeballs",
 * docs/03-architecture.md, 3.5): the first candidate is probed with
 * `GET <base>?XHR=1`; if it has not answered after the stagger delay, or as
 * soon as it fails, the next one starts in parallel.
 */
internal class EndpointSelector(
    private val httpClient: OkHttpClient,
    private val timings: SessionTimings,
    private val ioDispatcher: CoroutineDispatcher,
) {

    /** The winning endpoint's position in the candidate list and its client, token already fetched. */
    class Selected(val index: Int, val client: FhemHttpClient)

    private sealed interface Signal {
        class Answer(val index: Int, val client: FhemHttpClient) : Signal
        class Failure(val error: Exception) : Signal
        data object StaggerElapsed : Signal
    }

    /**
     * @throws Exception the most telling failure if no candidate answers: a
     *   rejected login before an untrusted certificate before a wrong address
     *   before other FHEM errors before network errors.
     */
    suspend fun select(candidates: List<FhemEndpoint>): Selected = coroutineScope {
        require(candidates.isNotEmpty()) { "No endpoint to connect to" }
        val signals = Channel<Signal>(Channel.UNLIMITED)
        var started = 0
        val failures = mutableListOf<Exception>()

        fun startNext() {
            val index = started++
            launch { signals.send(probe(index, candidates[index])) }
            if (started < candidates.size) {
                launch {
                    delay(timings.staggerDelay)
                    signals.send(Signal.StaggerElapsed)
                }
            }
        }

        startNext()
        var winner: Selected? = null
        while (winner == null) {
            when (val signal = signals.receive()) {
                is Signal.Answer -> winner = Selected(signal.index, signal.client)

                is Signal.Failure -> {
                    failures += signal.error
                    if (failures.size == candidates.size) throw mostTelling(failures)
                    // Nothing left running: no need to wait for the stagger delay.
                    if (started == failures.size) startNext()
                }

                Signal.StaggerElapsed -> if (started < candidates.size && started > failures.size) startNext()
            }
        }
        // Stops the slower probes and pending stagger timers.
        coroutineContext.cancelChildren()
        checkNotNull(winner)
    }

    private suspend fun probe(index: Int, endpoint: FhemEndpoint): Signal {
        val client = FhemHttpClient(endpoint, httpClient, ioDispatcher)
        return try {
            val connected = withTimeoutOrNull(timings.probeTimeout) {
                client.connect()
                true
            }
            if (connected == true) {
                Signal.Answer(index, client)
            } else {
                Signal.Failure(SocketTimeoutException("No answer from ${endpoint.baseUrl} within ${timings.probeTimeout}"))
            }
        } catch (e: IOException) {
            Signal.Failure(e)
        } catch (e: FhemException) {
            Signal.Failure(e)
        }
    }

    private fun mostTelling(failures: List<Exception>): Exception =
        failures.firstOrNull { it is FhemAuthException }
            ?: failures.firstOrNull { it.untrustedCertificate() != null }
            ?: failures.firstOrNull { it is FhemRedirectException }
            ?: failures.firstOrNull { it is FhemException }
            ?: failures.first()
}
