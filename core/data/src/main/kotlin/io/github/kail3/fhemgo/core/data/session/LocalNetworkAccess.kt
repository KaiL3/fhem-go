package io.github.kail3.fhemgo.core.data.session

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether Android lets the app into the local network (docs/04-security.md,
 * 4.3). From Android 17 on, an app that targets it needs the runtime
 * permission [PERMISSION] for addresses in the local network. Without it,
 * Android drops the connection, which looks like a server that does not answer.
 */
interface LocalNetworkAccess {

    /** True while Android keeps the app out of the local network. */
    val blocked: StateFlow<Boolean>

    /** Reads the permission again: after the user answered the request, or came back from the settings. */
    fun refresh()

    /** Whether [host] is out of reach because of [blocked]: it is in the local network by its address or name. */
    suspend fun blocks(host: String): Boolean

    companion object {
        /** `Manifest.permission.ACCESS_LOCAL_NETWORK`, which exists from Android 17 on. */
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}

@Singleton
class PermissionLocalNetworkAccess @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocalNetworkAccess {

    private val state = MutableStateFlow(read())
    override val blocked: StateFlow<Boolean> = state.asStateFlow()

    override fun refresh() {
        state.value = read()
    }

    override suspend fun blocks(host: String): Boolean =
        state.value && withContext(Dispatchers.IO) { isLocalNetworkHost(host) }

    private fun read(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
        context.checkSelfPermission(LocalNetworkAccess.PERMISSION) != PackageManager.PERMISSION_GRANTED
}

/**
 * True if [host] is in the local network: a private, link-local or unique
 * local address (RFC 1918, RFC 3927, RFC 4193), a `.local` name (multicast
 * DNS needs the permission itself), or a name that resolves to such an
 * address. Loopback is not part of it, nor is a name that does not resolve.
 */
internal fun isLocalNetworkHost(
    host: String,
    resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
): Boolean {
    if (host.lowercase().trimEnd('.').endsWith(".local")) return true
    val addresses = try {
        resolve(host)
    } catch (e: UnknownHostException) {
        return false
    } catch (e: SecurityException) {
        return false
    }
    return addresses.any { it.isLocalNetwork() }
}

private fun InetAddress.isLocalNetwork(): Boolean = when {
    isLoopbackAddress -> false
    isSiteLocalAddress || isLinkLocalAddress -> true
    // Unique local IPv6 addresses, fc00::/7.
    this is Inet6Address -> (address[0].toInt() and 0xFE) == 0xFC
    else -> false
}
