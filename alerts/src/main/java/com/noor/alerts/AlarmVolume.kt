package com.noor.alerts

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlin.math.log10
import kotlin.math.pow

/**
 * (0.35) Minhad's volume is Minhad's own. The owner (8 December 2026): "if I ... reduce the alarm sound volume, no
 * matter what volume I set in Minhad app, it will always be limited by the settings one ... I want Minhad to be
 * independent." Until 0.35 a sound played at its volume times the phone's alarm volume.
 *
 * Now, while a sound of Minhad's plays, the phone's alarm volume ([AudioManager.STREAM_ALARM], and that alone) is set
 * to the step that holds Minhad's level, and the player makes up the rest within that step, so that what is heard is
 * Minhad's level of the alarm stream's full loudness whatever the phone's alarm volume was. When the sound ends (Stop,
 * Snooze, its end, an error, the service going) the alarm volume is put back. What it was is written down first
 * ([PREFS]), so that if the process dies while a sound plays, it is put back at the process's next start ([recover]).
 * A change somebody else made to the alarm volume while it sounded is left alone, not undone.
 *
 * Within Android's rules: the public API only; on a phone whose volume is fixed ([AudioManager.isVolumeFixed]), or if
 * Android refuses the change (a [SecurityException], or Do Not Disturb keeping the stream where it is), it plays as
 * before, at its volume times the phone's alarm volume, and says so in the log. The ringer mode, Do Not Disturb and
 * the other streams are never touched.
 *
 * Several players of one process may hold it at once (a preview in the app as an Adhan begins): the last to start sets
 * the level, and the volume is put back when the last of them lets go. Main thread only.
 */
class AlarmVolume(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val prefs get() = store(app)

    /**
     * A sound is about to play at [gain] (0..1 of the alarm stream's full loudness) for [holder]. Sets the alarm volume
     * and returns the gain the player must use: [gain] itself where the volume cannot be set (as before 0.35).
     */
    fun take(holder: Any, gain: Float): Float {
        val am = audio ?: return gain
        if (gain <= 0f) return 0f
        if (fixed(am)) { log("the volume is fixed on this device: played at Minhad's volume times the alarm volume"); return gain }
        // (Left by a process that died while it sounded: put back first, so its first level is the one kept.)
        if (holders.isEmpty()) recover(app)
        val max = runCatching { am.getStreamMaxVolume(STREAM) }.getOrDefault(0)
        if (max <= 0) return gain
        val min = (if (Build.VERSION.SDK_INT >= 28) runCatching { am.getStreamMinVolume(STREAM) }.getOrDefault(1) else 1).coerceIn(1, max)
        val (step, rest) = plan(gain, min, max) { i -> if (Build.VERSION.SDK_INT >= 28) runCatching { am.getStreamVolumeDb(STREAM, i, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) }.getOrNull() else null }
        val p = prefs
        val before = am.getStreamVolume(STREAM)
        val fresh = !p.contains(KEY_ORIGINAL)
        if (fresh) p.edit().putInt(KEY_ORIGINAL, before).putInt(KEY_SET, before).commit()
        try {
            am.setStreamVolume(STREAM, step, 0)
        } catch (e: SecurityException) {
            log("the alarm volume could not be set (${e.message}): played at Minhad's volume times the alarm volume")
            if (fresh && holders.isEmpty()) p.edit().clear().commit()
            return gain
        }
        val now = am.getStreamVolume(STREAM)
        if (now != step) {
            // (Android kept it where it was: Do Not Disturb, or a phone maker's rule. Nothing to put back if nothing moved.)
            log("the alarm volume stayed at $now (asked $step of $max): played at Minhad's volume times the alarm volume")
            if (now == before && fresh && holders.isEmpty()) p.edit().clear().commit() else { p.edit().putInt(KEY_SET, now).commit(); holders += holder }
            return gain
        }
        p.edit().putInt(KEY_SET, step).commit()
        holders += holder
        log("alarm volume $before -> $step of $max for Minhad's ${"%.3f".format(gain)} (the player ${"%.3f".format(rest)})")
        return rest
    }

    /** [holder]'s sound has ended: the alarm volume is put back once nothing of Minhad's sounds. */
    fun giveBack(holder: Any) {
        if (!holders.remove(holder) || holders.isNotEmpty()) return
        putBack(app, "the sound ended")
    }

    companion object {
        const val PREFS = "noor_alarm_volume"
        private const val KEY_ORIGINAL = "original"
        private const val KEY_SET = "set"
        private const val STREAM = AudioManager.STREAM_ALARM
        private const val TAG = "NoorAlarmVolume"

        /** The players of this process that hold the alarm volume now. */
        private val holders = HashSet<Any>()

        /**
         * At the process's start (the app, the watch app, the alerts' receiver): an alarm volume that a process which
         * died while it sounded left changed is put back (unless somebody has changed it since). Nothing while a sound
         * of this process holds it.
         */
        fun recover(context: Context) {
            if (holders.isNotEmpty()) return
            if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return
            putBack(context.applicationContext, "left by a process that ended while it sounded")
        }

        /**
         * [recover] for the app's start, without touching the disk on the main thread (ColdStartMainThreadTest): the
         * file is opened and read on a thread of its own, and only when it holds a volume to put back (rarely: a process
         * ended while it sounded) is the rest done on the main thread, where [holders] are kept.
         */
        fun recoverSoon(context: Context) {
            val app = context.applicationContext
            runCatching {
                Thread({
                    val p = runCatching { store(app) }.getOrNull() ?: return@Thread
                    if (!p.contains(KEY_ORIGINAL)) return@Thread
                    android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { recover(app) } }
                }, "minhad-alarm-volume").start()
            }
        }

        private fun putBack(app: Context, why: String) {
            val p = runCatching { store(app) }.getOrNull() ?: return
            if (!p.contains(KEY_ORIGINAL)) return
            val original = p.getInt(KEY_ORIGINAL, -1); val set = p.getInt(KEY_SET, -1)
            p.edit().clear().commit()
            val am = app.getSystemService(AudioManager::class.java) ?: return
            val now = runCatching { am.getStreamVolume(STREAM) }.getOrNull() ?: return
            if (now != set) { log("the alarm volume was changed to $now while it sounded: left there ($why)"); return }
            if (original < 0 || original == now) return
            runCatching { am.setStreamVolume(STREAM, original, 0) }
                .onSuccess { log("alarm volume put back $now -> $original ($why)") }
                .onFailure { log("the alarm volume could not be put back to $original: ${it.message}") }
        }

        /**
         * The step of the alarm stream (from [min] to [max]) at which to play [gain] (0..1 of the stream's full loudness),
         * and the player's gain within it: the quietest step at least as loud, its loudness in dB from [db] (Android's
         * own volume curve; null where it cannot say). Where the curve cannot be read, the stream at its full loudness
         * and the player at [gain]: the same level, by the player alone.
         */
        internal fun plan(gain: Float, min: Int, max: Int, db: (Int) -> Float?): Pair<Int, Float> {
            val g = gain.coerceIn(0f, 1f)
            if (g <= 0f) return min to 0f
            val top = db(max)?.takeIf { it.isFinite() } ?: return max to g
            // (A curve that does not fall below its top is not one to trust.)
            if (db(min)?.let { it < top - 1f } != true) return max to g
            val want = top + 20f * log10(g)
            for (i in min..max) {
                val d = db(i) ?: return max to g
                if (d.isFinite() && d >= want - 0.01f) return i to 10f.pow((want - d) / 20f).coerceIn(0f, 1f)
            }
            return max to g
        }

        /** Where what the alarm volume was is written down: the device's own storage, readable before the first unlock (an Adhan may sound then). */
        private fun store(app: Context) = app.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** For tests: a phone whose volume is fixed (true), or one whose is not (false); null: as the phone says. */
        @JvmStatic var fixedForTests: Boolean? = null

        /** Whether the phone's volume is fixed (Android's [AudioManager.isVolumeFixed]; unknown is taken as fixed). */
        fun fixed(am: AudioManager): Boolean = fixedForTests ?: runCatching { am.isVolumeFixed }.getOrDefault(true)

        /** For tests: what a process that dies leaves (its players forgotten, the written-down volume kept). */
        internal fun forgetProcess() = holders.clear()

        private fun log(s: String) { runCatching { Log.i(TAG, s) } }
    }
}
