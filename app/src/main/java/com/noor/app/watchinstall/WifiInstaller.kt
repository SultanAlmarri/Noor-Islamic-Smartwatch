package com.noor.app.watchinstall

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.noor.app.watchinstall.adb.AdbConnection
import com.noor.app.watchinstall.adb.AdbPairing
import com.noor.app.watchinstall.adb.KeyingMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket

/**
 * (0.35) Puts the watch app this phone carries on the watch over Wi-Fi, through the watch's own Wireless debugging
 * (the user turns it on and reads out the pairing code: Android lets nothing else in): pair ([AdbPairing]) once, then
 * connect ([AdbConnection]) and give the APK to the watch's package manager, as `adb install` does. Public APIs only:
 * sockets, TLS, and android.net.ssl.SSLSockets for the TLS keying material (Android 12 and later).
 *
 * Builds from GitHub only: Google Play forbids an app that installs others, and installs Minhad on the watch itself.
 */
class WifiInstaller(private val context: Context) {
    sealed interface Step {
        data object Pairing : Step
        data object Connecting : Step
        data class Sending(val progress: Float) : Step
        /** Everything sent; the watch's package manager is installing. */
        data object Installing : Step
    }

    enum class Failure {
        /** The phone runs Android 11 or earlier (no public way to the TLS keying material the pairing needs). */
        OLD_PHONE,
        /** The code did not match (or the watch closed "Pair new device" meanwhile). */
        WRONG_CODE,
        /** No address to connect to: Wireless debugging's own address and port were not found nor typed. */
        NO_ADDRESS,
        /** The watch would not let the phone in: not paired (any more), or Wireless debugging was turned off. */
        NOT_PAIRED,
        /** Nothing answered at the address: another Wi-Fi, the watch asleep, or Wi-Fi off on the watch. */
        UNREACHABLE,
        /** The watch's package manager refused the app ([Failed.detail] says why, in its words). */
        REFUSED,
    }

    class Failed(val why: Failure, val detail: String = "") : Exception("$why $detail")

    /**
     * [pairAt] and [code]: pair first (null: use a pairing made before). [connectAt]: where Wireless debugging listens,
     * asked only once paired (the watch announces it then; null: not found). [step] says how far it has got.
     */
    suspend fun install(app: CarriedWatchApp, pairAt: HostPort?, code: String?, connectAt: suspend () -> HostPort?, step: (Step) -> Unit) =
        install({ app.open(context) }, app.size, pairAt, code, connectAt, step, launch = WATCH_MAIN)

    /**
     * The same with any APK ([open], [size] bytes; for the device test's hook, tools/devicetest/watch_wifi_install.sh).
     * [launch]: the activity to open once installed (package/class), or null.
     */
    internal suspend fun install(
        open: () -> InputStream, size: Long, pairAt: HostPort?, code: String?, connectAt: suspend () -> HostPort?, step: (Step) -> Unit,
        launch: String? = null,
    ) {
        val keying: KeyingMaterial = if (Build.VERSION.SDK_INT >= 31) AndroidKeying else throw Failed(Failure.OLD_PHONE)
        withContext(Dispatchers.IO) {
            val key = AdbKeyStore(context).key()
            if (pairAt != null && !code.isNullOrBlank()) {
                step(Step.Pairing)
                try {
                    runInterruptible { AdbPairing(key, keying).pair(pairAt.host, pairAt.port, code) }
                    WifiPairing(context).remember(pairAt)
                } catch (e: AdbPairing.WrongCode) {
                    throw Failed(Failure.WRONG_CODE, e.message.orEmpty())
                } catch (e: IOException) {
                    Log.w(TAG, "Pairing with $pairAt failed", e)
                    throw Failed(if (e is SSLException) Failure.WRONG_CODE else Failure.UNREACHABLE, e.message.orEmpty())
                }
            }
            step(Step.Connecting)
            val at = connectAt() ?: throw Failed(Failure.NO_ADDRESS)
            val conn = try {
                runInterruptible { AdbConnection.connect(at.host, at.port, key) }
            } catch (e: SSLException) {
                Log.w(TAG, "The watch at $at did not let the phone in", e)
                WifiPairing(context).forget()
                throw Failed(Failure.NOT_PAIRED, e.message.orEmpty())
            } catch (e: IOException) {
                Log.w(TAG, "No connection to $at", e)
                throw Failed(if (e is java.net.ConnectException || e is java.net.SocketTimeoutException || e is java.net.NoRouteToHostException) Failure.UNREACHABLE else Failure.NOT_PAIRED, e.message.orEmpty())
            }
            val answer = conn.use { c ->
                step(Step.Sending(0f))
                runInterruptible {
                    val said = open().use { apk ->
                        c.install(apk, size) { sent -> step(if (sent >= size) Step.Installing else Step.Sending(sent.toFloat() / size)) }
                    }
                    // Installed: Minhad opens on the watch, as if the user had tapped it there.
                    if (launch != null && AdbConnection.succeeded(said)) runCatching { c.exec("am start -n $launch") }
                        .onFailure { Log.w(TAG, "Minhad did not open on the watch", it) }
                    said
                }
            }
            Log.i(TAG, "The watch's package manager: $answer")
            if (!AdbConnection.succeeded(answer)) throw Failed(Failure.REFUSED, answer)
            WifiPairing(context).remember(at)
        }
    }

    @RequiresApi(31)
    private object AndroidKeying : KeyingMaterial {
        override fun export(socket: SSLSocket, label: String, length: Int): ByteArray =
            android.net.ssl.SSLSockets.exportKeyingMaterial(socket, label, null, length) ?: throw SSLException("no TLS keying material")
    }

    private companion object {
        const val TAG = "NoorWifiInstall"
        /** Minhad's first screen on the watch. */
        const val WATCH_MAIN = "com.noor.smartwatch/com.noor.wear.ui.MainActivity"
    }
}
