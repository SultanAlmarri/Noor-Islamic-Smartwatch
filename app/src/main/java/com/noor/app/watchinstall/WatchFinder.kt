package com.noor.app.watchinstall

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlin.coroutines.resume

/** An address and port on the Wi-Fi, typed or found. */
data class HostPort(val host: String, val port: Int) {
    override fun toString() = "$host:$port"

    companion object {
        /** "192.168.1.23:37159" as the watch shows it (an IPv6 address in brackets), or null if it is not one. */
        fun parse(text: String): HostPort? {
            val t = text.trim().replace(" ", "").replace('٫', '.').replace('،', ':').replace('：', ':')
                .map { ch -> if (Character.isDigit(ch)) '0' + Character.digit(ch, 10) else ch }.joinToString("")
            val host: String; val port: String
            if (t.startsWith("[")) { host = t.substringAfter('[').substringBefore(']'); port = t.substringAfter("]:", "") }
            else { host = t.substringBeforeLast(':', ""); port = t.substringAfterLast(':', "") }
            val p = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val ipv4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
            if (!(ipv4.matches(host) && host.split('.').all { it.toInt() <= 255 }) && !(host.contains(':') && host.all { it.isLetterOrDigit() || it == ':' || it == '%' || it == '.' })) return null
            return HostPort(host, p)
        }
    }
}

/**
 * (0.35) Finds the watch's Wireless debugging on the Wi-Fi with Android's own service discovery (mDNS), as Android
 * Studio does: `_adb-tls-pairing._tcp` while the watch shows "Pair new device", `_adb-tls-connect._tcp` while Wireless
 * debugging is on. This phone's own services (its own Wireless debugging, if on) are left out.
 */
class WatchFinder(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)

    enum class Kind(val type: String) { PAIRING("_adb-tls-pairing._tcp"), CONNECT("_adb-tls-connect._tcp") }
    data class Found(val kind: Kind, val name: String, val at: HostPort)

    /** What is found, as it changes, until the flow is cancelled. */
    fun watch(): Flow<List<Found>> = callbackFlow {
        val found = linkedMapOf<Pair<Kind, String>, Found>()
        val events = Channel<Triple<Kind, NsdServiceInfo, Boolean>>(Channel.UNLIMITED)
        val own = ownAddresses()
        val listeners = Kind.entries.map { kind ->
            kind to object : NsdManager.DiscoveryListener {
                override fun onServiceFound(info: NsdServiceInfo) { events.trySend(Triple(kind, info, true)) }
                override fun onServiceLost(info: NsdServiceInfo) { events.trySend(Triple(kind, info, false)) }
                override fun onDiscoveryStarted(type: String) {}
                override fun onDiscoveryStopped(type: String) {}
                override fun onStartDiscoveryFailed(type: String, code: Int) { Log.w(TAG, "discovery of $type failed: $code") }
                override fun onStopDiscoveryFailed(type: String, code: Int) {}
            }
        }
        // One coroutine for every change, and one resolution at a time (Android before 14 refuses a second while one is
        // under way).
        launch {
            for ((kind, info, there) in events) {
                if (!there) { if (found.remove(kind to info.serviceName) != null) send(found.values.toList()); continue }
                val at = withTimeoutOrNull(8_000) { resolve(info) } ?: continue
                if (at.host in own) continue
                found[kind to info.serviceName] = Found(kind, info.serviceName, at)
                send(found.values.toList())
            }
        }
        send(emptyList())
        for ((kind, l) in listeners) runCatching { nsd.discoverServices(kind.type, NsdManager.PROTOCOL_DNS_SD, l) }
            .onFailure { Log.w(TAG, "discovery of ${kind.type} not started", it) }
        awaitClose { for ((_, l) in listeners) runCatching { nsd.stopServiceDiscovery(l) }; events.close() }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): HostPort? = suspendCancellableCoroutine { cont ->
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, code: Int) { if (cont.isActive) cont.resume(null) }
                override fun onServiceResolved(i: NsdServiceInfo) {
                    val addr: InetAddress? = if (Build.VERSION.SDK_INT >= 34) i.hostAddresses.let { a -> a.firstOrNull { it is Inet4Address } ?: a.firstOrNull() } else i.host
                    if (cont.isActive) cont.resume(addr?.hostAddress?.substringBefore('%')?.let { HostPort(it, i.port) })
                }
            })
        }.onFailure { if (cont.isActive) cont.resume(null) }
    }

    private fun ownAddresses(): Set<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.mapNotNull { it.hostAddress?.substringBefore('%') }.toSet()
    }.getOrDefault(emptySet())

    companion object {
        private const val TAG = "NoorWatchFinder"

        /**
         * Where to pair and where to connect, from what was found: the pairing service (the watch showing "Pair new
         * device"; the first, if there are several), and the connect service on the same address (or, with no pairing
         * service in sight, the only connect service there is).
         */
        fun choose(found: List<Found>): Pair<HostPort?, HostPort?> {
            val pair = found.firstOrNull { it.kind == Kind.PAIRING }?.at
            val connects = found.filter { it.kind == Kind.CONNECT }.map { it.at }
            val connect = if (pair != null) connects.firstOrNull { it.host == pair.host } else connects.singleOrNull()
            return pair to connect
        }
    }
}
