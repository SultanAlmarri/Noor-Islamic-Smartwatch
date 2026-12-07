package com.noor.prayer

/**
 * 0.35: the watch app put on the watch, and kept up to date, from the phone (builds from GitHub only: Google Play does
 * this itself, and forbids an app that installs others). The phone carries the watch app; it is sent to a watch whose
 * Minhad is older over the Wear OS Data Layer (a channel, as the sounds are), and the watch app installs it with
 * Android's own installer. A watch without Minhad, or with one of 0.34 or earlier (which cannot take an update this
 * way), is given it over Wi-Fi, through Android's Wireless debugging (docs/WATCH.md, "Installed from the phone").
 */
object WatchUpdate {
    /** The level of this exchange a watch app reports ([WatchReport.updateLevel]). */
    const val LEVEL = 1

    /** The channel a watch app is sent on: /noor/apk/<its version code>/<the SHA-256 of the file, in hex>. */
    const val PATH_PREFIX = "/noor/apk/"

    /** The watch app's update screen, opened from the phone when the watch needs the user. */
    const val LINK = "noor://update"

    // Where an update stands on the watch ([WatchReport.updateState]).
    /** Being received from the phone. */
    const val RECEIVING = "receiving"
    /** Received and checked; Android needs the user's "Install unknown apps" consent for Minhad on the watch first. */
    const val CONSENT = "consent"
    /** Android asks the user to confirm the update on the watch. */
    const val CONFIRM = "confirm"
    /** Handed to Android's installer; the app restarts as the new version. */
    const val INSTALLING = "installing"
    /** The file did not pass the watch's checks (another app, another signature, not newer, or not whole). */
    const val REFUSED = "refused"
    /** Android's installer failed, or the user declined. */
    const val FAILED = "failed"

    private val states = setOf(RECEIVING, CONSENT, CONFIRM, INSTALLING, REFUSED, FAILED)
    fun isState(s: String): Boolean = s in states

    /** The path [sha256] (the file's SHA-256, 64 hex digits) is sent on: the watch keeps the file only if it is that file. */
    fun channelPath(versionCode: Long, sha256: String): String = "$PATH_PREFIX$versionCode/${sha256.lowercase()}"

    /** The version code a channel path announces, or null if it is not an update's path. */
    fun versionOf(path: String): Long? = parts(path)?.first

    /** The SHA-256 a channel path announces (lower-case hex), or null if it is not an update's path. */
    fun sha256Of(path: String): String? = parts(path)?.second

    private val hex64 = Regex("[0-9a-f]{64}")

    private fun parts(path: String): Pair<Long, String>? {
        if (!path.startsWith(PATH_PREFIX)) return null
        val rest = path.removePrefix(PATH_PREFIX).split('/')
        if (rest.size != 2) return null
        val code = rest[0].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val sha = rest[1].takeIf { hex64.matches(it) } ?: return null
        return code to sha
    }

    /** What the phone offers for one watch. */
    enum class Offer {
        /** Nothing: the watch is up to date, the phone carries no watch app, or the watch has not reported yet. */
        NONE,
        /** An update over Bluetooth, which the watch app installs itself. */
        BLUETOOTH,
        /** An install over Wi-Fi: Minhad is not on the watch, or its Minhad is too old to take an update over Bluetooth. */
        WIFI,
    }

    /**
     * [hasMinhad]: the watch has Minhad (the Data Layer says so); [watchCode] and [watchLevel]: its report (null: none
     * seen yet); [carriedCode]: the version code of the watch app this phone carries (null: it carries none).
     */
    fun offer(hasMinhad: Boolean, watchCode: Long?, watchLevel: Int?, carriedCode: Long?): Offer = when {
        carriedCode == null -> Offer.NONE
        !hasMinhad -> Offer.WIFI
        watchCode == null -> Offer.NONE
        watchCode >= carriedCode -> Offer.NONE
        (watchLevel ?: 0) >= LEVEL -> Offer.BLUETOOTH
        else -> Offer.WIFI
    }
}
