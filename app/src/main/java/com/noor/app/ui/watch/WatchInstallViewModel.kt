package com.noor.app.ui.watch

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.concurrent.futures.await
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.noor.app.data.PlayServices
import com.noor.app.watchinstall.CarriedWatchApp
import com.noor.app.watchinstall.HostPort
import com.noor.app.watchinstall.PickedWatchApp
import com.noor.app.watchinstall.WatchApkSender
import com.noor.app.watchinstall.WatchFinder
import com.noor.app.watchinstall.WifiInstaller
import com.noor.app.watchinstall.WifiPairing
import com.noor.prayer.WatchUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** (0.35) A send of the watch app over Bluetooth, as the phone sees it. */
sealed interface BluetoothSend {
    data class Sending(val progress: Float) : BluetoothSend
    /** The whole file went at [atMs]; the watch says the rest ([com.noor.prayer.WatchReport.updateState]). */
    data class Sent(val atMs: Long) : BluetoothSend
    data object Failed : BluetoothSend
}

/** (0.35) The install over Wi-Fi, as the page shows it. */
data class WifiState(
    /** What Wireless debugging the phone sees on the Wi-Fi: where to pair, where to connect. */
    val pairAt: HostPort? = null,
    val connectAt: HostPort? = null,
    val step: WifiStep = WifiStep.Ready,
)

sealed interface WifiStep {
    data object Ready : WifiStep
    data class Working(val step: WifiInstaller.Step) : WifiStep
    data object Done : WifiStep
    /** [wasPaired]: tried without a code, on a pairing made before (a refusal then means the watch forgot it). */
    data class Failed(val why: WifiInstaller.Failure, val detail: String, val wasPaired: Boolean = false) : WifiStep
}

/**
 * (0.35) Installing and updating Minhad on the watch from the phone (builds from GitHub: the phone carries the watch app,
 * [CarriedWatchApp]). Over Bluetooth for a watch whose Minhad takes its updates from the phone ([WatchApkSender]); over
 * Wi-Fi otherwise ([WifiInstaller]). Nothing of it in a build from Google Play, which installs Minhad on the watch itself.
 */
class WatchInstallViewModel(app: Application) : AndroidViewModel(app) {
    private val context = app

    /** The watch app this phone carries (null: none, as in a debug build), read once. */
    private val _carried = MutableStateFlow<CarriedWatchApp?>(null)
    val carried: StateFlow<CarriedWatchApp?> = _carried.asStateFlow()

    /** From Google Play: Play installs Minhad on the watch; none of this is offered. */
    val fromPlay: Boolean by lazy {
        runCatching {
            val pm = context.packageManager
            val installer = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
            else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
            installer == "com.android.vending"
        }.getOrDefault(false)
    }

    /** Whether the watch app comes from a file the user chose (the phone app carries none). */
    private val _fromFile = MutableStateFlow(false)
    val fromFile: StateFlow<Boolean> = _fromFile.asStateFlow()

    /** The last file chosen was not Minhad's watch app. */
    private val _wrongFile = MutableStateFlow(false)
    val wrongFile: StateFlow<Boolean> = _wrongFile.asStateFlow()

    /** This phone is paired with a watch's Wireless debugging (later installs need no code). */
    private val _paired = MutableStateFlow(false)
    val paired: StateFlow<Boolean> = _paired.asStateFlow()

    init {
        viewModelScope.launch { _paired.value = withContext(Dispatchers.IO) { WifiPairing(context).paired } }
        viewModelScope.launch {
            val carried = withContext(Dispatchers.IO) { CarriedWatchApp.read(context) }
            _carried.value = carried ?: withContext(Dispatchers.IO) { PickedWatchApp.load(context) }?.also { _fromFile.value = true }
            if (carried == null) _fromFile.value = true
        }
    }

    /** The file the user chose with Android's file picker ([uri]): kept if it is Minhad's watch app. */
    fun pick(uri: android.net.Uri) {
        viewModelScope.launch {
            val app = withContext(Dispatchers.IO) { PickedWatchApp.take(context, uri) }
            _wrongFile.value = app == null
            if (app != null) { _carried.value = app; _sends.value = emptyMap() }
        }
    }

    // ---- Over Bluetooth ----

    private val _sends = MutableStateFlow<Map<String, BluetoothSend>>(emptyMap())
    val sends: StateFlow<Map<String, BluetoothSend>> = _sends.asStateFlow()

    /**
     * Updates the watch [nodeId] with one tap, the quietest way there is: over Wi-Fi when this phone is paired with the
     * watch's Wireless debugging and finds it on the Wi-Fi (Android installs it at once, nothing to do on the watch);
     * otherwise, or if that fails, over Bluetooth (the watch app installs it itself; Android asks on the watch once).
     * [quietly]: only where there is one watch. Which watch the paired one is, nothing says: with two, "Update" on the
     * second installed Minhad on the first again (25 December 2026).
     */
    fun update(nodeId: String, quietly: Boolean) {
        val app = _carried.value ?: return
        if (_sends.value[nodeId] is BluetoothSend.Sending) return
        _sends.update { it + (nodeId to BluetoothSend.Sending(0f)) }
        val progress: (Float) -> Unit = { p -> _sends.update { it + (nodeId to BluetoothSend.Sending(p)) } }
        viewModelScope.launch {
            val wifiAt = if (quietly) quietRoute() else null
            if (wifiAt != null) {
                val ok = try {
                    WifiInstaller(context).install(app, null, null, connectAt = { wifiAt }, step = { s -> if (s is WifiInstaller.Step.Sending) progress(s.progress) })
                    true
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    Log.w(TAG, "Update over Wi-Fi failed; over Bluetooth instead", e); false
                }
                _paired.value = WifiPairing(context).paired
                if (ok) { _sends.update { it + (nodeId to BluetoothSend.Sent(System.currentTimeMillis())) }; return@launch }
                progress(0f)
            }
            val ok = WatchApkSender(context).send(nodeId, app, progress)
            _sends.update { it + (nodeId to if (ok) BluetoothSend.Sent(System.currentTimeMillis()) else BluetoothSend.Failed) }
        }
    }

    /** Where the paired watch's Wireless debugging listens, if this phone is paired and finds it now (else null). */
    private suspend fun quietRoute(): HostPort? {
        if (!_paired.value || Build.VERSION.SDK_INT < 31) return null
        val host = WifiPairing(context).host
        _wifi.value.connectAt?.takeIf { host == null || it.host == host }?.let { return it }
        // Not found yet: a few seconds' look.
        startFinding()
        try {
            return withTimeoutOrNull(4_000) { _wifi.first { w -> w.connectAt != null && (host == null || w.connectAt.host == host) }.connectAt }
        } finally { stopFinding() }
    }


    /** Opens Minhad's update screen on the watch (to allow the install there, or to confirm it). */
    fun showOnWatch(nodeId: String) {
        viewModelScope.launch {
            if (!PlayServices.available(context)) return@launch
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE).setData(Uri.parse(WatchUpdate.LINK))
                withTimeoutOrNull(20_000) { RemoteActivityHelper(context).startRemoteActivity(intent, nodeId).await() }
            }.onFailure { Log.w(TAG, "Could not open the update screen on $nodeId", it) }
        }
    }

    // ---- Over Wi-Fi ----

    private val _wifi = MutableStateFlow(WifiState())
    val wifi: StateFlow<WifiState> = _wifi.asStateFlow()
    private var finding: Job? = null
    private var installing: Job? = null

    private var finders = 0

    /** Looks for the watch's Wireless debugging on the Wi-Fi (while the install sheet is open, or an update offered). */
    fun startFinding() {
        finders++
        if (finding?.isActive == true) return
        finding = viewModelScope.launch {
            runCatching {
                WatchFinder(context).watch().collect { found ->
                    val (pair, connect) = WatchFinder.choose(found)
                    _wifi.update { it.copy(pairAt = pair, connectAt = connect ?: it.connectAt?.takeIf { c -> pair == null || c.host == pair.host }) }
                }
            }.onFailure { Log.w(TAG, "Wi-Fi discovery failed", it) }
        }
    }

    /** One less looking; the looking stops when none is left. */
    fun stopFinding() { finders = (finders - 1).coerceAtLeast(0); if (finders == 0) { finding?.cancel(); finding = null } }

    /**
     * Pairs (when a [code] is given) and installs. [typedPair] and [typedConnect]: addresses the user typed, when the
     * phone did not find the watch by itself.
     */
    fun installOverWifi(code: String, typedPair: HostPort? = null, typedConnect: HostPort? = null) {
        val app = _carried.value ?: return
        if (installing?.isActive == true) return
        installing = viewModelScope.launch {
            val pairAt = typedPair ?: _wifi.value.pairAt
            val step: (WifiInstaller.Step) -> Unit = { s -> _wifi.update { it.copy(step = WifiStep.Working(s)) } }
            try {
                WifiInstaller(context).install(app, pairAt, code.filter(Char::isDigit).takeIf { it.isNotEmpty() }, connectAt = {
                    typedConnect ?: _wifi.value.connectAt?.takeIf { pairAt == null || it.host == pairAt.host }
                    // Once paired, the watch announces where it listens: give it a few seconds to be found.
                    ?: withTimeoutOrNull(12_000) { _wifi.first { w -> w.connectAt != null && (pairAt == null || w.connectAt.host == pairAt.host) }.connectAt }
                }, step = step)
                _wifi.update { it.copy(step = WifiStep.Done) }
                _paired.value = true
            } catch (e: WifiInstaller.Failed) {
                _paired.value = WifiPairing(context).paired
                _wifi.update { it.copy(step = WifiStep.Failed(e.why, e.detail, wasPaired = code.isBlank())) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Install over Wi-Fi failed", e)
                _wifi.update { it.copy(step = WifiStep.Failed(WifiInstaller.Failure.UNREACHABLE, e.message.orEmpty())) }
            }
        }
    }

    /** Back to the start (after a failure, or when the sheet closes). An install under way is left to finish. */
    fun resetWifi() { if (installing?.isActive != true) _wifi.update { it.copy(step = WifiStep.Ready) } }

    private companion object { const val TAG = "NoorWatchInstall" }
}
