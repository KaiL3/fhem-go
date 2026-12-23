package io.github.kail3.fhemgo.core.data.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

/**
 * Tells the session when another endpoint may have become the better one,
 * and whether the network has a data limit.
 */
interface NetworkMonitor {

    /**
     * Emits when the default network changes, e.g. from Wi-Fi to mobile data
     * or back after the connection was lost; not for the network that is
     * already there when collecting starts.
     */
    val defaultNetworkChanges: Flow<Unit>

    /**
     * Whether the default network is free of a data limit, like Wi-Fi
     * usually is, as opposed to mobile data or a phone's hotspot. Starts with
     * the current network; false while there is none.
     */
    val unmetered: Flow<Boolean>
}

class ConnectivityNetworkMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NetworkMonitor {

    override val defaultNetworkChanges: Flow<Unit> = callbackFlow {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            // Callbacks arrive one after another on the same thread.
            private var current: Network? = connectivity.activeNetwork

            override fun onAvailable(network: Network) {
                // Registering reports the current default network once; that is no change.
                if (network != current) {
                    current = network
                    trySend(Unit)
                }
            }

            override fun onLost(network: Network) {
                // The connection fails on its own; reconnect once a network is back.
                if (network == current) current = null
            }
        }
        connectivity.registerDefaultNetworkCallback(callback)
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }.buffer(Channel.CONFLATED)

    override val unmetered: Flow<Boolean> = callbackFlow {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.isUnmetered())
            }
        }
        // Registering reports the current default network; without one, nothing comes.
        send(connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.isUnmetered() ?: false)
        connectivity.registerDefaultNetworkCallback(callback)
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }.buffer(Channel.CONFLATED).distinctUntilChanged()

    private fun NetworkCapabilities.isUnmetered(): Boolean =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
}
