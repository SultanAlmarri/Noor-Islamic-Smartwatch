package com.noor.app.watchinstall

import android.content.Context

/**
 * (0.35) Whether this phone has paired with a watch's Wireless debugging (the key itself is [AdbKeyStore]'s), so that
 * later installs and updates over Wi-Fi need no code. Android on the watch forgets the pairing after 7 days without a
 * connection (unless its Developer options say "Disable adb authorization timeout"); a refusal then [forget]s it here.
 */
class WifiPairing(context: Context) {
    private val prefs = context.getSharedPreferences("noor_wifi_pairing", Context.MODE_PRIVATE)

    /** Paired before, and not refused since. */
    val paired: Boolean get() = prefs.getLong("at", 0L) > 0L

    /** The watch's address on the Wi-Fi when it last answered (its Wireless debugging port changes; its address rarely). */
    val host: String? get() = prefs.getString("host", null)

    fun remember(at: HostPort) { prefs.edit().putLong("at", System.currentTimeMillis()).putString("host", at.host).apply() }

    fun forget() { prefs.edit().clear().apply() }
}
