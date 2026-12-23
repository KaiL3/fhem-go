package io.github.kail3.fhemgo.core.data.session

import io.github.kail3.fhemgo.core.fhem.FhemCredentials
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemEventStream
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.fhem.StreamUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** Result of [ConnectionTester.test]. */
sealed interface ConnectionTestResult {

    /**
     * @property csrfToken whether FHEMWEB uses a CSRF token.
     * @property longPoll whether live events need long polling, e.g. behind a proxy without WebSocket.
     */
    data class Success(val deviceCount: Int, val csrfToken: Boolean, val longPoll: Boolean) : ConnectionTestResult

    data class Failure(val step: Step, val problem: ConnectionProblem) : ConnectionTestResult

    data object InvalidUrl : ConnectionTestResult

    /** The steps in the order they run; a failure names the step that failed. */
    enum class Step {
        /** Reachability, HTTPS, login and CSRF token. */
        Connect,

        /** Reading the devices with `jsonlist2`. */
        Devices,

        /** Opening the live event stream. */
        Events,
    }
}

/** Checks an instance's settings before they are saved (INS-02). */
class ConnectionTester @Inject constructor(
    private val httpClient: OkHttpClient,
    private val localNetwork: LocalNetworkAccess,
) {

    /**
     * @param certificatePins public keys trusted for a self-signed certificate (SEC-03).
     * @param trustUserAuthorities whether authorities the user installed on the device are trusted.
     */
    suspend fun test(
        url: String,
        username: String?,
        password: CharArray?,
        certificatePins: Collection<String> = emptyList(),
        trustUserAuthorities: Boolean = false,
    ): ConnectionTestResult {
        val login = username?.takeIf { it.isNotBlank() }?.let { FhemCredentials(it, password?.let(::String).orEmpty()) }
        val endpoint = try {
            FhemEndpoint.parse(url, login, certificatePins.toSet(), trustUserAuthorities)
        } catch (e: IllegalArgumentException) {
            return ConnectionTestResult.InvalidUrl
        }
        val client = FhemHttpClient(endpoint, httpClient)
        val stream = FhemEventStream(endpoint, httpClient)
        // The user may have answered the request, or changed it in the settings, just before.
        localNetwork.refresh()
        val hosts = listOf(endpoint.baseUrl.host)

        var step = ConnectionTestResult.Step.Connect
        return try {
            withTimeout(STEP_TIMEOUT) { client.connect() }.let { token ->
                step = ConnectionTestResult.Step.Devices
                val devices = withTimeout(STEP_TIMEOUT) { client.jsonList2() }
                step = ConnectionTestResult.Step.Events
                // Opening is enough: FHEMWEB registers the stream before it answers.
                withTimeout(STEP_TIMEOUT) { stream.events().first { it == StreamUpdate.Opened } }
                ConnectionTestResult.Success(
                    deviceCount = devices.size,
                    csrfToken = token != null,
                    longPoll = stream.usesLongPoll,
                )
            }
        } catch (e: TimeoutCancellationException) {
            val problem = ConnectionProblem(ConnectionProblem.Kind.Timeout)
            ConnectionTestResult.Failure(step, problem.explainedBy(localNetwork, hosts))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectionTestResult.Failure(step, ConnectionProblem.of(e).explainedBy(localNetwork, hosts))
        }
    }

    private companion object {
        val STEP_TIMEOUT = 10.seconds
    }
}
