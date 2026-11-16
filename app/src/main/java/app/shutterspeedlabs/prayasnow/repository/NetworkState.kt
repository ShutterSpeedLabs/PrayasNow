package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the device currently has a network that could reach the backend.
 *
 * Firestore's own offline behaviour is to park a pending read until a connection
 * appears, and [remote]'s deadline is the only thing that stops that from freezing a
 * screen. Checking connectivity first turns "wait ten seconds, then serve the mirror"
 * into "serve the mirror immediately", which is what a user on a dead network should
 * see. A network with internet capability but no real reachability still falls back to
 * the deadline.
 */
@Singleton
class NetworkState @Inject constructor(@ApplicationContext context: Context) {
    private val manager: ConnectivityManager =
        context.getSystemService(ConnectivityManager::class.java)

    val isOnline: Boolean
        get() = manager.activeNetwork
            ?.let { manager.getNetworkCapabilities(it) }
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

/** [remote] short-circuited when there is no point in asking. */
suspend fun <T> NetworkState.remoteIfOnline(call: suspend () -> T): T? =
    if (isOnline) remote(call) else null
