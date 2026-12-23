package io.github.kail3.fhemgo.core.data.session

import io.github.kail3.fhemgo.core.data.cache.DeviceCache
import io.github.kail3.fhemgo.core.data.credential.CredentialStore
import io.github.kail3.fhemgo.core.data.di.ApplicationScope
import io.github.kail3.fhemgo.core.data.instance.ActiveInstanceStore
import io.github.kail3.fhemgo.core.data.instance.InstanceRepository
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.fhem.FhemCredentials
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.session.FhemSession
import io.github.kail3.fhemgo.core.fhem.session.SessionTimings
import io.github.kail3.fhemgo.core.fhem.session.SyncMode
import io.github.kail3.fhemgo.core.model.CertificateInfo
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.Endpoint
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.security.GeneralSecurityException
import java.time.Instant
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
 * - The connection mode of the settings decides between the event stream
 *   and loading on request; with [ConnectionMode.LiveOnUnmetered] it follows
 *   the network (docs/03-architecture.md, 3.6).
 * - The devices are cached per instance and shown right away after a start
 *   or a switch, until the session is live (INS-05).
 * - Once Android lets the app into the local network again, the session
 *   connects right away (docs/04-security.md, 4.3).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionManager internal constructor(
    private val repository: InstanceRepository,
    private val activeInstanceStore: ActiveInstanceStore,
    private val credentials: CredentialStore,
    private val httpClient: OkHttpClient,
    private val networkMonitor: NetworkMonitor,
    private val deviceCache: DeviceCache,
    private val settings: AppSettings,
    private val localNetwork: LocalNetworkAccess,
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
        deviceCache: DeviceCache,
        settings: AppSettings,
        localNetwork: LocalNetworkAccess,
        @ApplicationScope scope: CoroutineScope,
    ) : this(
        repository, activeInstanceStore, credentials, httpClient, networkMonitor, deviceCache, settings, localNetwork,
        scope,
        pauseGrace = PAUSE_GRACE,
        timings = SessionTimings(),
    )

    private val foreground = MutableStateFlow(false)
    private val activeSession = MutableStateFlow<FhemSession?>(null)

    /** State shown while there is no session, e.g. for an instance without a usable endpoint. */
    private val idleState = MutableStateFlow(ConnectionState.Paused)

    /** When the devices of the active session were last known to match FHEM. */
    private val lastConfirmed = MutableStateFlow<Instant?>(null)

    /** Loaded on request and not given up since: a new load keeps the devices current. */
    private val loadedOnRequest = MutableStateFlow(false)

    private val manual = MutableStateFlow(false)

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

    /**
     * Why the last attempt failed; null while connected or before the first
     * failure. Follows whether Android lets the app into the local network.
     */
    val problem: StateFlow<ConnectionProblem?> = activeSession
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(null)
            } else {
                combine(session.lastError, localNetwork.blocked) { error, _ -> error }.mapLatest { error ->
                    error?.let { ConnectionProblem.of(it).explainedBy(localNetwork, session.hosts) }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * While the session is not live: since when the devices shown are not
     * confirmed (INS-05), e.g. those from the cache after a start. Null while
     * live or if the time is unknown.
     */
    val dataAsOf: StateFlow<Instant?> = combine(connectionState, lastConfirmed) { state, confirmed ->
        if (state == ConnectionState.Live) null else confirmed
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Whether the devices shown may no longer match FHEM, e.g. from the cache
     * or after the connection was lost. Loaded on request, they are as current
     * as the mode promises, also while the next load is on its way.
     */
    val dataStale: StateFlow<Boolean> = combine(dataAsOf, loadedOnRequest) { asOf, loaded -> asOf != null && !loaded }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** True while the session loads on request instead of following the event stream. */
    val manualMode: StateFlow<Boolean> = manual.asStateFlow()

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
     * address (SEC-03): with [viaAuthority] the authority the user installed
     * that issued it (see [CertificateInfo.userAuthority]), otherwise its pin.
     * The pin replaces earlier ones: a changed certificate the user accepted
     * means the old key is no longer used. Saving changes the connection
     * settings, so a new session starts with the new trust.
     */
    suspend fun trustCertificate(certificate: CertificateInfo, viaAuthority: Boolean = false) {
        val instance = activeInstance.value ?: return
        val endpoints = instance.endpoints.map { endpoint ->
            val url = endpoint.url.toHttpUrlOrNull()
            when {
                url == null || !url.isHttps || url.host != certificate.host || url.port != certificate.port -> endpoint
                viaAuthority -> endpoint.copy(trustUserAuthorities = true)
                else -> endpoint.copy(certificatePins = listOf(certificate.pin))
            }
        }
        if (endpoints == instance.endpoints) return
        val order = instances.value?.indexOfFirst { it.id == instance.id }?.takeIf { it >= 0 } ?: 0
        repository.save(instance.copy(endpoints = endpoints), order)
    }

    /** Connects again right away, e.g. after the user tapped "retry"; in manual mode, loads again. */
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
            lastConfirmed.value = null
            foreground.first { it }
            val session = createSession(config)
            if (session == null) {
                idleState.value = ConnectionState.ConfigurationError
                awaitCancellation()
            }
            restoreCache(config.id, session)
            activeSession.value = session
            val cacheWriter = CacheWriter(config.id, session)
            coroutineScope {
                launch { trackConfirmation(session) }
                // The network is only watched while the connection is wanted.
                keepAlive()
                    .flatMapLatest { active -> if (active) syncMode() else flowOf(null) }
                    .distinctUntilChanged()
                    .collectLatest { mode -> if (mode != null) runSession(session, cacheWriter, mode) }
            }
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

    /** The connection mode of the settings, with [ConnectionMode.LiveOnUnmetered] resolved by the network. */
    private fun syncMode(): Flow<SyncMode> = settings.connectionMode
        .flatMapLatest { mode ->
            when (mode) {
                ConnectionMode.Live -> flowOf(SyncMode.Live)
                ConnectionMode.Manual -> flowOf(SyncMode.Manual)
                ConnectionMode.LiveOnUnmetered -> networkMonitor.unmetered.map { if (it) SyncMode.Live else SyncMode.Manual }
            }
        }
        .distinctUntilChanged()

    private suspend fun runSession(session: FhemSession, cacheWriter: CacheWriter, mode: SyncMode): Unit = coroutineScope {
        manual.value = mode == SyncMode.Manual
        launch { cacheWriter.run() }
        launch { networkMonitor.defaultNetworkChanges.collect { session.reconnectNow() } }
        // Allowed just now: do not wait for the backoff.
        launch { localNetwork.blocked.drop(1).filter { !it }.collect { session.reconnectNow() } }
        launch {
            // Back in the foreground within the grace period: do not wait for the backoff.
            foreground.drop(1).filter { it }.collect {
                if (session.state.value in WAITING_STATES) session.reconnectNow()
            }
        }
        session.run(mode)
    }

    /** Shows the cached devices until the first snapshot arrives; the cache is a convenience only. */
    private suspend fun restoreCache(id: InstanceId, session: FhemSession) {
        val cached = try {
            deviceCache.load(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return
        session.devices.restore(cached.devices)
        lastConfirmed.value = cached.confirmedAt
    }

    /**
     * Follows the session's confirmation time (the cache's time until then)
     * and whether the devices were loaded on request.
     */
    private suspend fun trackConfirmation(session: FhemSession) {
        session.state.collect { state ->
            // Before the new time: otherwise freshly loaded devices would look stale for a moment.
            when (state) {
                ConnectionState.Manual -> loadedOnRequest.value = true
                // A new load on its way: the devices loaded before stay as current as before.
                in LOADING_STATES -> Unit
                else -> loadedOnRequest.value = false
            }
            // The session sets its time before its state, so it is current here.
            session.confirmedAt.value?.let { lastConfirmed.value = it }
        }
    }

    /**
     * Writes the devices of a session to the cache: what changed every few
     * seconds, and the rest when the session stops (docs/03-architecture.md, 3.6).
     */
    private inner class CacheWriter(private val id: InstanceId, private val session: FhemSession) {
        private var written: Map<String, Device> = session.devices.snapshot()

        suspend fun run(): Nothing {
            try {
                while (true) {
                    delay(CACHE_INTERVAL)
                    flush(final = false)
                }
            } finally {
                withContext(NonCancellable) { flush(final = true) }
            }
        }

        private suspend fun flush(final: Boolean) {
            val current = session.devices.snapshot()
            // Devices are immutable: an unchanged one is usually the same object.
            val changed = current.values.filter { device -> written[device.name].let { it !== device && it != device } }
            val removed = written.keys - current.keys
            if (changed.isEmpty() && removed.isEmpty() && !final) return
            // Read from the session: right after it stopped, the time above may not have followed yet.
            val confirmedAt = if (session.state.value == ConnectionState.Live) {
                Instant.now()
            } else {
                session.confirmedAt.value ?: lastConfirmed.value
            }
            try {
                deviceCache.write(id, changed, removed, confirmedAt)
                written = current
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Best effort: the next flush tries again with everything not written yet.
            }
        }
    }

    /** @return null if the instance has no endpoint the session could use. */
    private suspend fun createSession(config: ConnectionConfig): FhemSession? {
        val login = config.username?.let { user -> FhemCredentials(user, loadPassword(config.id)) }
        val endpoints = config.endpoints
            .sortedBy { it.priority }
            .mapNotNull { endpoint ->
                runCatching {
                    FhemEndpoint.parse(endpoint.url, login, endpoint.certificatePins.toSet(), endpoint.trustUserAuthorities)
                }.getOrNull()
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
        val CACHE_INTERVAL = 2.seconds
        val WAITING_STATES = setOf(ConnectionState.Reconnecting, ConnectionState.Offline)
        val LOADING_STATES = setOf(
            ConnectionState.SelectingEndpoint,
            ConnectionState.Authenticating,
            ConnectionState.ConnectingStream,
            ConnectionState.Syncing,
        )
    }
}
