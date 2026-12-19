package de.kail3.fhem.go.feature.instances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.go.core.data.credential.CredentialStore
import de.kail3.fhem.go.core.data.dashboard.DashboardRepository
import de.kail3.fhem.go.core.data.dashboard.TileDraft
import de.kail3.fhem.go.core.data.instance.InstanceRepository
import de.kail3.fhem.go.core.data.session.ConnectionTestResult
import de.kail3.fhem.go.core.data.session.ConnectionTester
import de.kail3.fhem.go.core.data.session.LocalNetworkAccess
import de.kail3.fhem.go.core.data.session.SessionManager
import de.kail3.fhem.go.core.demo.DemoFhem
import de.kail3.fhem.go.core.model.ConnectionState
import de.kail3.fhem.go.core.model.Endpoint
import de.kail3.fhem.go.core.model.Instance
import de.kail3.fhem.go.core.model.InstanceId
import de.kail3.fhem.go.core.model.TileContent
import de.kail3.fhem.go.core.model.TileSize
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** The fields of the instance editor. The password stays out of it: it is handed over once on save. */
data class InstanceDraft(
    val id: String?,
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val color: Long = INSTANCE_COLORS.first(),
    val icon: String = INSTANCE_ICONS.first(),
    val hasStoredPassword: Boolean = false,
    /** Public keys the user trusted for a self-signed certificate (SEC-03). */
    val certificatePins: List<String> = emptyList(),
    /** Whether certificate authorities the user installed on the device vouch for the server (SEC-03). */
    val trustUserAuthorities: Boolean = false,
)

/** Colours offered for an instance; the instance colour marks which house the app shows. */
val INSTANCE_COLORS = listOf(0xFF00897B, 0xFF1E88E5, 0xFF8E24AA, 0xFFE53935, 0xFFFB8C00, 0xFF43A047, 0xFF6D4C41, 0xFF546E7A)

/**
 * Symbols offered for an instance; [Instance.icon] holds the key. `letter`
 * shows the first letter of the name.
 */
val INSTANCE_ICONS = listOf("letter", "home", "office", "holiday", "garden")

/** Instance list, switcher and editor (INS-01 … INS-04). */
@HiltViewModel
class InstancesViewModel @Inject constructor(
    private val repository: InstanceRepository,
    private val dashboards: DashboardRepository,
    private val credentials: CredentialStore,
    private val sessions: SessionManager,
    private val tester: ConnectionTester,
    private val localNetwork: LocalNetworkAccess,
) : ViewModel() {

    val instances: StateFlow<List<Instance>?> = sessions.instances
    val activeInstance: StateFlow<Instance?> = sessions.activeInstance
    val connectionState: StateFlow<ConnectionState> = sessions.connectionState

    /** True while Android keeps the app out of the local network (docs/04-security.md, 4.3). */
    val localNetworkBlocked: StateFlow<Boolean> = localNetwork.blocked

    /** Reads the local network permission again, after the user answered the request. */
    fun refreshLocalNetwork() = localNetwork.refresh()

    fun switchTo(id: InstanceId) = sessions.switchTo(id)

    fun delete(id: InstanceId) {
        viewModelScope.launch { repository.delete(id) }
    }

    /** Moves an instance one place up (-1) or down (+1) in the list. */
    fun move(id: InstanceId, offset: Int) {
        val list = instances.value ?: return
        val from = list.indexOfFirst { it.id == id }
        val to = from + offset
        if (from < 0 || to !in list.indices) return
        val reordered = list.toMutableList().apply { add(to, removeAt(from)) }
        viewModelScope.launch { reordered.forEachIndexed { index, instance -> repository.save(instance, index) } }
    }

    /**
     * Opens the demo house (INS-09): the first time it creates the demo
     * instance with a dashboard of favourites as its start page (DSH-01,
     * DSH-03), then it switches to it like to any other instance.
     */
    fun openDemo(name: String, dashboardName: String) {
        viewModelScope.launch {
            val list = instances.value.orEmpty()
            val id = list.firstOrNull { it.isDemo }?.id ?: InstanceId(UUID.randomUUID().toString()).also { id ->
                val demo = Instance(
                    id = id,
                    name = name,
                    color = INSTANCE_COLORS[list.size % INSTANCE_COLORS.size],
                    icon = "home",
                    endpoints = listOf(Endpoint(url = DemoFhem.URL, priority = 0)),
                    username = null,
                    fhemWebName = null,
                )
                repository.save(demo, list.size)
                val tiles = DemoFhem.FAVOURITES.map {
                    TileDraft(TileContent.Device(it.device), if (it.wide) TileSize.Wide else TileSize.Small)
                }
                dashboards.create(id, dashboardName, tiles)
            }
            sessions.switchTo(id)
        }
    }

    suspend fun draft(id: String?): InstanceDraft {
        val instance = id?.let { wanted -> instances.value?.firstOrNull { it.id.value == wanted } }
            ?: return InstanceDraft(id = null, color = INSTANCE_COLORS[(instances.value?.size ?: 0) % INSTANCE_COLORS.size])
        val password = credentials.loadPassword(instance.id)
        val hasPassword = password != null
        password?.fill('\u0000')
        val endpoint = instance.endpoints.minByOrNull { it.priority }
        return InstanceDraft(
            id = instance.id.value,
            name = instance.name,
            url = endpoint?.url.orEmpty(),
            username = instance.username.orEmpty(),
            color = instance.color,
            icon = instance.icon,
            hasStoredPassword = hasPassword,
            certificatePins = endpoint?.certificatePins.orEmpty(),
            trustUserAuthorities = endpoint?.trustUserAuthorities ?: false,
        )
    }

    /**
     * @param password null keeps the stored password; empty with a user name
     *   is a valid (if unusual) password.
     */
    suspend fun test(draft: InstanceDraft, password: CharArray?): ConnectionTestResult {
        val effective = password ?: draft.id?.let { credentials.loadPassword(InstanceId(it)) }
        return try {
            tester.test(
                normalizeUrl(draft.url),
                draft.username.ifBlank { null },
                effective,
                draft.certificatePins,
                draft.trustUserAuthorities,
            )
        } finally {
            if (password == null) effective?.fill('\u0000')
        }
    }

    /** Saves the instance and makes it the active one. [password] null keeps the stored one. */
    suspend fun save(draft: InstanceDraft, password: CharArray?) {
        val existing = draft.id?.let { wanted -> instances.value?.firstOrNull { it.id.value == wanted } }
        val id = existing?.id ?: InstanceId(UUID.randomUUID().toString())
        val username = draft.username.trim().ifEmpty { null }
        val instance = Instance(
            id = id,
            name = draft.name.trim().ifEmpty { hostOf(draft.url) },
            color = draft.color,
            icon = draft.icon,
            endpoints = listOf(
                Endpoint(
                    url = normalizeUrl(draft.url),
                    priority = 0,
                    certificatePins = draft.certificatePins,
                    trustUserAuthorities = draft.trustUserAuthorities,
                ),
            ),
            username = username,
            fhemWebName = existing?.fhemWebName,
        )
        val order = instances.value?.indexOfFirst { it.id == id }?.takeIf { it >= 0 } ?: (instances.value?.size ?: 0)
        when {
            username == null -> credentials.deletePassword(id)
            password != null -> credentials.savePassword(id, password)
        }
        repository.save(instance, order)
        sessions.switchTo(id)
    }
}

/**
 * Completes what users usually type (docs/05-ui-ux.md, 5.3.1): the scheme
 * defaults to `http://` on private addresses and `https://` otherwise, the
 * webname to `/fhem`, the port to FHEMWEB's 8083 for plain hosts. Any address
 * of the demo becomes [DemoFhem.URL], which needs neither.
 */
fun normalizeUrl(input: String): String {
    var url = input.trim()
    if (url.isEmpty()) return url
    if (!url.contains("://")) {
        val host = url.substringBefore('/').substringBefore(':')
        url = (if (isPrivateHost(host)) "http://" else "https://") + url
    }
    if (DemoFhem.isDemoUrl(url)) return DemoFhem.URL
    val scheme = url.substringBefore("://")
    val rest = url.substringAfter("://")
    val authority = rest.substringBefore('/')
    var path = rest.substring(authority.length)
    val withPort = if (':' !in authority.substringAfterLast(']') && scheme == "http" && isPrivateHost(authority)) "$authority:8083" else authority
    if (path.isEmpty() || path == "/") path = "/fhem"
    return "$scheme://$withPort$path".trimEnd('/')
}

/** True for the demo instance: its address is answered inside the app. */
val Instance.isDemo: Boolean
    get() = endpoints.any { DemoFhem.isDemoUrl(it.url) }

fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore(':').ifEmpty { url }

/**
 * Private networks where plain HTTP is acceptable (SEC-04): RFC 1918,
 * loopback, link-local, unique local IPv6, `.local`/`.lan`/`.home.arpa` names
 * and single-label host names.
 */
fun isPrivateHost(hostWithPort: String): Boolean {
    val host = hostWithPort.removePrefix("[").substringBefore(']').let { if (it.count { c -> c == ':' } == 1) it.substringBefore(':') else it }
        .lowercase()
    if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa") || host.endsWith(".fritz.box")) {
        return true
    }
    val octets = host.split('.').mapNotNull { it.toIntOrNull() }
    if (octets.size == 4 && host.split('.').size == 4) {
        val (a, b) = octets
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
    }
    if (':' in host) return host == "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80")
    return '.' !in host
}
