package de.lunara.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** Whether this device has a network. One without internet counts too, the server may stand right in it. */
@Singleton
class NetworkMonitor @Inject constructor(@ApplicationContext private val context: Context) {
    val online: Flow<Boolean> = callbackFlow {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        val watching = try {
            trySend(connectivity.activeNetwork != null)
            connectivity.registerDefaultNetworkCallback(callback)
            true
        } catch (_: RuntimeException) {
            // Some phones with Android 11 refuse this by mistake, and any phone does after too many of them.
            trySend(true)
            false
        }
        awaitClose { if (watching) connectivity.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged().conflate()
}
