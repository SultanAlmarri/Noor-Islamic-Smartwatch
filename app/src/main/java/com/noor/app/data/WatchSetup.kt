package com.noor.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.concurrent.futures.await
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchFaces
import com.noor.prayer.WatchReport
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * (0.35, bug hunt C11) What the Watch page is shown of a series of looks at Wear OS: a failure that follows a good look
 * is passed on only when it is the [tolerated]+1-th in a row (about half a minute at one look each 15 s); a first look
 * that fails, and a run of failures, are passed on as they are.
 */
class Steady(private val tolerated: Int = 2) {
    private var last: WatchSetupState? = null
    private var failures = 0

    /** The state to show after the look [s], or null to keep showing the last one. */
    fun next(s: WatchSetupState): WatchSetupState? {
        if (!s.wearUnavailable) { failures = 0; last = s; return s }
        val good = last?.takeIf { !it.wearUnavailable }
        if (good != null && ++failures <= tolerated) return null
        last = s
        return s
    }
}

/** A watch paired with this phone. */
data class WatchNode(val id: String, val name: String)

/** Everything the phone knows about the watch side, refreshed live while the Watch tab is open. */
data class WatchSetupState(
    /** Wear OS services (Galaxy Wearable / Wear OS app) are missing on this phone. */
    val wearUnavailable: Boolean,
    val connected: List<WatchNode>,
    /** Node ids of watches with the Noor watch app installed (connected or not). */
    val withNoor: Set<String>,
    /** The latest report each watch published (node id → report). */
    val reports: Map<String, WatchReport>,
)

/**
 * Installation and setup of the watch side, within what Android allows: a phone app cannot install apps on a watch.
 * It can (1) see which watches have Noor, (2) open Noor's Play Store page on a watch so the user taps Install there,
 * and (3) open a screen of the Noor watch app (to make the Noor face active), all through Google's Wear OS APIs.
 */
class WatchSetup(private val context: Context) {
    private val remote by lazy { RemoteActivityHelper(context) }

    /** True when this phone app was installed by Google Play; false for development builds installed by hand. */
    val installedFromPlay: Boolean by lazy {
        runCatching {
            val installer = if (Build.VERSION.SDK_INT >= 30) context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
            installer == "com.android.vending"
        }.getOrDefault(false)
    }

    /** Live state: re-read on capability or report changes, and every 15 s for connection changes. */
    fun states(): Flow<WatchSetupState> = channelFlow {
        // (0.33) A phone without Google Play services: the calm "set up your watch first" state at once, and nothing of
        // Google's is touched (no listeners, no failing call every 15 seconds).
        if (!PlayServices.available(context)) { send(UNAVAILABLE); awaitClose { }; return@channelFlow }
        val trigger = Channel<Unit>(Channel.CONFLATED)
        val capability = Wearable.getCapabilityClient(context)
        val data = Wearable.getDataClient(context)
        val capListener = CapabilityClient.OnCapabilityChangedListener { trigger.trySend(Unit) }
        val dataListener = DataClient.OnDataChangedListener { events ->
            if (events.any { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchReport.PATH }) trigger.trySend(Unit)
        }
        runCatching { capability.addListener(capListener, WatchConfig.CAPABILITY_WATCH); data.addListener(dataListener) }
        launch { while (true) { trigger.send(Unit); delay(15_000) } }
        // (0.33) The failure said once a time the page is open, not every 15 s (a phone without Google Play services
        // logged the same warning and its stack for as long as the page stayed open).
        var warned = false
        // (0.35 bug hunt C11) One failed look no longer reads as "no Wear OS": the page flickered to that card and back
        // between the 15-second looks whenever one call to Google's services failed once. [Steady] keeps the last good
        // state through a couple of failures in a row.
        val steady = Steady()
        launch { for (t in trigger) steady.next(snapshot(quiet = warned).also { warned = it.wearUnavailable })?.let { send(it) } }
        awaitClose {
            runCatching { capability.removeListener(capListener); data.removeListener(dataListener) }
        }
    }

    suspend fun snapshot(quiet: Boolean = false): WatchSetupState = runCatching {
        if (!PlayServices.available(context)) return UNAVAILABLE
        val nodes = Wearable.getNodeClient(context).connectedNodes.await().map { WatchNode(it.id, it.displayName) }
        val noor = Wearable.getCapabilityClient(context)
            .getCapability(WatchConfig.CAPABILITY_WATCH, CapabilityClient.FILTER_ALL).await().nodes.map { it.id }.toSet()
        val items = Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WatchReport.PATH)).await()
        val reports = try {
            items.mapNotNull { item ->
                val host = item.uri.host ?: return@mapNotNull null
                DataMapItem.fromDataItem(item).dataMap.getString(WatchReport.KEY)?.let(WatchReport::decode)?.let { host to it }
            }.toMap()
        } finally { items.release() }
        WatchSetupState(false, nodes, noor, reports)
    }.getOrElse {
        if (!quiet) Log.w(TAG, "Wear OS services unavailable", it)
        UNAVAILABLE
    }

    /** Opens Noor's Play Store page on the watch; the user confirms the install there. */
    suspend fun openPlayStoreOnWatch(nodeId: String): Boolean = startOnWatch("market://details?id=${context.packageName}", nodeId)

    /** Opens the Noor watch app on its watch-face setup screen. */
    suspend fun openFaceSetupOnWatch(nodeId: String): Boolean = startOnWatch(WatchReport.LINK_ACTIVATE_FACE, nodeId)

    suspend fun openNoorOnWatch(nodeId: String): Boolean = startOnWatch(WatchReport.LINK_OPEN, nodeId)

    /** 0.18: opens the watch app's face page, where the user can show Minhad Studio with one tap. */
    suspend fun openStudioOnWatch(nodeId: String): Boolean = startOnWatch(WatchReport.LINK_STUDIO, nodeId)

    /** The face chosen in the editor (0.9.8), remembered on the phone. */
    var faceChoice: WatchFaces.Choice
        get() = WatchFaces.parse(prefs.getString(KEY_FACE, null)) ?: WatchFaces.DEFAULT
        set(v) { prefs.edit().putString(KEY_FACE, v.id).apply() }

    private val prefs by lazy { context.getSharedPreferences("noor_watch", Context.MODE_PRIVATE) }

    /**
     * Publishes the chosen face to the watches (Data Layer, delivered when a watch is next in reach); the watch app
     * replaces Noor's face with it in place. The time is included so that asking again re-applies it.
     */
    suspend fun sendFace(choice: WatchFaces.Choice): Boolean = runCatching {
        faceChoice = choice
        if (!PlayServices.available(context)) return false
        val req = PutDataMapRequest.create(WatchFaces.PATH).apply {
            dataMap.putString(WatchFaces.KEY, choice.id); dataMap.putLong(WatchFaces.KEY_AT, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()
        withTimeoutOrNull(10_000) { Wearable.getDataClient(context).putDataItem(req).await(); true } ?: false
    }.onFailure { Log.w(TAG, "Could not send the face", it) }.getOrDefault(false)

    private suspend fun startOnWatch(uri: String, nodeId: String): Boolean = runCatching {
        if (!PlayServices.available(context)) return false
        val intent = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE).setData(Uri.parse(uri))
        // Completes once the watch has received the request; a watch out of reach never answers.
        withTimeoutOrNull(20_000) { remote.startRemoteActivity(intent, nodeId).await(); true } ?: false
    }.onFailure { Log.w(TAG, "Could not open $uri on $nodeId", it) }.getOrDefault(false)

    companion object {
        /** Wear OS services cannot be reached on this phone: no watches, nothing known about any. */
        internal val UNAVAILABLE = WatchSetupState(true, emptyList(), emptySet(), emptyMap())
        private const val TAG = "NoorWatchSetup"
        private const val KEY_FACE = "face"
    }
}
