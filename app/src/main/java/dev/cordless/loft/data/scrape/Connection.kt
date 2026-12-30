package dev.cordless.loft.data.scrape

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

enum class Connection { None, Metered, Free }

private fun NetworkCapabilities?.connection(): Connection = when {
    this == null || !hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> Connection.None
    hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> Connection.Free
    else -> Connection.Metered
}

/** Read the current default network afresh, even after a short retry delay. */
internal fun activeConnection(context: Context): Connection = try {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    manager.getNetworkCapabilities(manager.activeNetwork).connection()
} catch (_: SecurityException) {
    Connection.None
}

/** Follows the device's own connection. It asks Android and contacts nothing. */
fun connectionOf(context: Context): Flow<Connection> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val listener = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.connection())
        }

        override fun onLost(network: Network) {
            trySend(Connection.None)
        }
    }
    if (manager.activeNetwork == null) trySend(Connection.None)
    manager.registerDefaultNetworkCallback(listener)
    awaitClose { manager.unregisterNetworkCallback(listener) }
}.conflate().distinctUntilChanged()