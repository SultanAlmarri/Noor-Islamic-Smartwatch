package com.noor.app.weather

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first

/** (26 December 2026) The phone's connection to the internet: whether there is one now, and a wait until there is. */
interface Online {
    val now: Boolean
    /** Returns as soon as there is one (at once, if there is). */
    suspend fun again()

    /** The phone's own word on it: a network it has found the internet through. If it cannot say, it counts as there. */
    class Phone(context: Context) : Online {
        private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        private fun NetworkCapabilities.reaches() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        override val now: Boolean get() = runCatching { manager.getNetworkCapabilities(manager.activeNetwork)?.reaches() ?: false }.getOrDefault(true)
        override suspend fun again() {
            callbackFlow {
                val told = object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { if (capabilities.reaches()) trySend(Unit) }
                }
                manager.registerDefaultNetworkCallback(told)
                awaitClose { runCatching { manager.unregisterNetworkCallback(told) } }
            }.first()
        }
    }
}
