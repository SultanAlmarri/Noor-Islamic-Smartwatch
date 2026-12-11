package com.noor.app.ui.weather.map

import android.os.SystemClock
import android.util.Log

/**
 * (Map round 17, measuring) How long the weather map takes to show each layer, in the log (tag `NoorMapT`), so that the
 * same numbers can be read before and after a change on a device: `adb logcat -s NoorMapT`. One line per event:
 *
 * - `open <layer>`: the map was opened, on that layer;
 * - `pick <layer>`: another layer was chosen (a touch, or the test hook);
 * - `shown <layer> dt=<ms>`: its picture was put on the map (the cross-fade begins), counted from the open or the pick;
 * - `full <layer> dt=<ms>`: after it was shown, MapLibre drew a frame with every tile of the view in (nothing still loading);
 * - `list`, `grid`, `tile`: how long each list, grid and tile took (network, redrawing), for the profile.
 *
 * Costs a few log lines; nothing else.
 */
internal object MapTrace {
    private const val TAG = "NoorMapT"
    @Volatile private var openAt = 0L
    @Volatile private var pickAt = 0L
    @Volatile private var layer = ""
    @Volatile private var shownDone = true
    @Volatile private var fullDone = true

    private fun now() = SystemClock.elapsedRealtime()

    fun open(l: MapLayer) { openAt = now(); pickAt = openAt; layer = l.name; shownDone = false; fullDone = false; Log.i(TAG, "open ${l.name}") }

    fun pick(l: MapLayer) { pickAt = now(); layer = l.name; shownDone = false; fullDone = false; Log.i(TAG, "pick ${l.name} t=${pickAt - openAt}") }

    /** The chosen layer's picture is on the map (logged once per open or pick). */
    fun shown(what: String) {
        if (shownDone) return
        shownDone = true
        Log.i(TAG, "shown $layer dt=${now() - pickAt} $what")
    }

    /** MapLibre finished a frame ([fully]: nothing of the view still loading). */
    fun rendered(fully: Boolean) {
        if (!fully || !shownDone || fullDone) return
        fullDone = true
        Log.i(TAG, "full $layer dt=${now() - pickAt}")
    }

    fun note(msg: String) = Log.i(TAG, "$msg t=${now() - openAt}")

    inline fun <T> timed(what: String, block: () -> T): T {
        val t0 = SystemClock.elapsedRealtime()
        try { return block() } finally { note("$what ms=${SystemClock.elapsedRealtime() - t0}") }
    }
}
