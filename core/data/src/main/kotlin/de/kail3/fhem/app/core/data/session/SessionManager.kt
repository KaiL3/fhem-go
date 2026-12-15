package de.kail3.fhem.app.core.data.session

import de.kail3.fhem.app.core.data.credential.CredentialStore
import de.kail3.fhem.app.core.data.di.ApplicationScope
import de.kail3.fhem.app.core.data.instance.ActiveInstanceStore
import de.kail3.fhem.app.core.data.instance.InstanceRepository
import de.kail3.fhem.app.core.fhem.FhemCredentials
import de.kail3.fhem.app.core.fhem.FhemEndpoint
import de.kail3.fhem.app.core.fhem.session.FhemSession
import de.kail3.fhem.app.core.fhem.session.SessionTimings
import de.kail3.fhem.app.core.model.CertificateInfo
import de.kail3.fhem.app.core.model.ConnectionState
import de.kail3.fhem.app.core.model.Endpoint
import de.kail3.fhem.app.core.model.Instance
import de.kail3.fhem.app.core.model.InstanceId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Holds the [FhemSession] of the active instance and runs it while the app is
 * in the foreground (docs/03-architecture.md, 3.5 and 3.6).
 *
 * - A new session is created when the active instance, its endpoints, its
 *   user name or its password change.
 * - [pause] stops the connection after a grace period, so short trips to
 *   another app do not cause a reconnect; [resume] starts it again. The
 *   devices stay in the session in between, so the UI keeps the last state.
 * - A change of the default network makes the session pick an endpoint again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionManager internal constructor(
    private val repository: InstanceRepository,
    private val activeInstanceStore: ActiveInstanceStore,
    private val credentials: CredentialStore,
    private val httpClient: OkHttpClient,
    private val networkMonitor: NetworkMonitor,
    scope: CoroutineScope,
    private val pauseGrace: Duration,
    private val timings: SessionTimings,
) {
    @Inject
    constructor(
        repository: InstanceRepository,
        activeInstanceStore: ActiveInstanceStore,
        credentials: CredentialStore,
        httpClient: OkHttpClient,
        networkMonitor: NetworkMonitor,
        @ApplicationScope scope: CoroutineScope,
    ) : this(
        repository, activeInstanceStore, credentials, httpClient, networkMonitor, scope,
        pauseGrace = PAUSE_GRACE,
        timings = SessionTimings(),
    )

    private val foreground = MutableStateFlow(false)
    private val activeSession = MutableStateFlow<FhemSession?>(null)

    /** State shown while there is no session, e.g. for an instance without a usable endpoint. */
    private val idleState = MutableStateFlow(ConnectionState.Paused)

    /** All configured instances, in the user's order. */
    val instances: StateFlow<List<Instance>?> = repository.observeInstances()
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** The instance the app shows: the one picked last, otherwise the first one. */
    val activeInstance: StateFlow<Instance?> = combine(this.instances, activeInstanceStore.activeId) { list, id ->
        list?.let { all -> all.firstOrNull { it.id == id } ?: all.firstOrNull() }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** The running session of [activeInstance], or null before the first start. */
    internal val session: StateFlow<FhemSession?> = activeSession.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = activeSession
        .flatMapLatest { it?.state ?: idleState }
        .stateIn(scope, SharingStarted.Eagerly, ConnectionState.Paused)

    /** Why the last attempt failed; null while connected or before the first failure. */
    val problem: StateFlow<ConnectionProblem?> = activeSession
        .flatMapLatest { session -> session?.lastError?.map { error -> error?.let(ConnectionProblem::of) } ?: flowOf(null) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            connectionConfig().collectLatest { config -> config?.let { runInstance(it) } }
        }
    }

    fun switchTo(id: InstanceId) {
        activeInstanceStore.setActive(id)
    }

    /** The app came to the foreground. */
    fun resume() {
        foreground.value = true
    }

    /** The app went to the background; the connection ends after a grace period. */
    fun pause() {
        foreground.value = false
    }

    /**
     * Trusts [certificate] for the endpoints of the active instance at its
     * address (SEC-03). The pin replaces earlier ones: a changed certificate
     * the user accepted means the old key is no longer used. Saving changes
     * the connection settings, so a new session starts with the pin.
     */
    suspend fun trustCertificate(certificate: CertificateInfo) {
        val instance = activeInstance.value ?: return
        val endpoints = instance.endpoints.map { endpoint ->
            val url = endpoint.url.toHttpUrlOrNull()
            if (url != null && url.isHttps && url.host == certificate.host && url.port == certificate.port) {
                endpoint.copy(certificatePins = listOf(certificate.pin))
            } else {
                endpoint
            }
        }
        if (endpoints == instance.endpoints) return
        val order = instances.value?.indexOfFirst { it.id == instance.id }?.takeIf { it >= 0 } ?: 0
        repository.save(instance.copy(endpoints = endpoints), order)
    }

    /** Connects again right away, e.g. after the user tapped "retry". */
    fun reconnectNow() {
        activeSession.value?.reconnectNow()
    }

    /** Everything a session is built from; a change of any of it means a new session. */
    private data class ConnectionConfig(
        val id: InstanceId,
        val endpoints: List<Endpoint>,
        val username: String?,
        val credentialRevision: Int,
    )

    private fun connectionConfig(): Flow<ConnectionConfig?> = activeInstance
        .flatMapLatest { instance ->
            if (instance == null) {
                flowOf(null)
            } else {
                credentials.revision(instance.id).map { revision ->
                    ConnectionConfig(instance.id, instance.endpoints, instance.username, revision)
                }
            }
        }
        .distinctUntilChanged()

    private suspend fun runInstance(config: ConnectionConfig) {
        try {
            // The password is decrypted only in the foreground, i.e. while the device is unlocked.
            foreground.first { it }
            val session = createSession(config)
            if (session == null) {
                idleState.value = ConnectionState.ConfigurationError
                awaitCancellation()
            }
            activeSession.value = session
            keepAlive().collectLatest { active -> if (active) runSession(session) }
        } finally {
            activeSession.value = null
            idleState.value = ConnectionState.Paused
        }
    }

    /** True while the app is in the foreground or the grace period after it is not over yet. */
    private fun keepAlive(): Flow<Boolean> = foreground
        .transformLatest { inForeground ->
            if (!inForeground) delay(pauseGrace)
            emit(inForeground)
        }
        .distinctUntilChanged()

    private suspend fun runSession(session: FhemSession): Unit = coroutineScope {
        launch { networkMonitor.defaultNetworkChanges.collect { session.reconnectNow() } }
        launch {
            // Back in the foreground within the grace period: do not wait for the backoff.
            foreground.drop(1).filter { it }.collect {
                if (session.state.value in WAITING_STATES) session.reconnectNow()
            }
        }
        session.run()
    }

    /** @return null if the instance has no endpoint the session could use. */
    private suspend fun createSession(config: ConnectionConfig): FhemSession? {
        val login = config.username?.let { user -> FhemCredentials(user, loadPassword(config.id)) }
        val endpoints = config.endpoints
            .sortedBy { it.priority }
            .mapNotNull { endpoint ->
                runCatching { FhemEndpoint.parse(endpoint.url, login, endpoint.certificatePins.toSet()) }.getOrNull()
            }
        if (endpoints.isEmpty()) return null
        return FhemSession(endpoints, httpClient, timings)
    }

    /**
     * The password as the String OkHttp needs for the header; the decrypted
     * array is wiped. A password that cannot be read leads to a rejected login,
     * which asks the user for it.
     */
    private suspend fun loadPassword(id: InstanceId): String {
        val password = try {
            credentials.loadPassword(id)
        } catch (e: GeneralSecurityException) {
            null
        } ?: return ""
        return try {
            String(password)
        } finally {
            password.fill('\u0000')
        }
    }

    private companion object {
        val PAUSE_GRACE = 30.seconds
        val WAITING_STATES = setOf(ConnectionState.Reconnecting, ConnectionState.Offline)
    }
}
