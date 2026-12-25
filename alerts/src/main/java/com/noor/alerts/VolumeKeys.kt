package com.noor.alerts

import android.content.Context
import android.content.pm.PackageManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * (25 December 2026) The volume keys while a sound of Minhad's rings, wherever the phone is, on Android 17 and later. The ringing
 * window takes them itself ([com.noor.alerts.AdhanService], its screen), but only once Android's lock screen has handed it the
 * input, 1.6 to 5.4 s after the first sound on a busy emulator, and not at all while another app is in front; the key then turned
 * the MEDIA volume and the Adhan went on. Before Android 17 it is still so: see [FROM].
 *
 * Android gives a volume key no window takes to the media session that is playing, if it says its volume is its own. This is
 * such a session, there from just before the sound to its end and no longer (but for a key still held): it plays nothing, shows
 * nothing (no notification is tied to it). Phones only: a watch has no lock screen in the way.
 */
internal class VolumeKeys private constructor(context: Context, private val onKey: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var held = false
    private var over = false

    /** Up and down alike, again and again while it is held; the key's release comes as 0. */
    internal val provider = object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 1, 0) {
        override fun onAdjustVolume(direction: Int) {
            held = direction != 0
            if (over) { if (!held) close() } else if (held) onKey()
        }
    }
    private val session = MediaSession(context, "MinhadRing").apply {
        // (An empty one: without a callback Android gives the session the key, and the session tells nobody.)
        setCallback(object : MediaSession.Callback() {}, main)
        setPlaybackToRemote(provider)
        setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        isActive = true
    }
    internal val listening get() = session.isActive

    /** The sound is over. A key still held goes on coming, and would turn the media volume now: the session waits for its release. */
    fun release() {
        if (over) return
        over = true
        if (held) { last = this; main.postDelayed(::close, HELD_MS) } else close()
    }

    private fun close() { if (last === this) last = null; runCatching { session.isActive = false; session.release() } }

    companion object {
        /**
         * The first Android on which such a session costs nobody anything. The play button of headphones or a car goes to the app
         * that last played a sound and has a session. Up to Android 16 any sound counts, an alarm's too: with this session Minhad
         * took the button, and when the session went nobody had it, so that music PAUSED before the Adhan did not answer the
         * button until it was started by hand. Google left alarm sounds out of the count in Android 17 (in the second update of 16
         * behind a switch an app cannot read: MediaSessionService, IGNORED_AUDIO_USAGE_TYPES_FOR_PLAYBACK_TRACKING). Measured on
         * emulators, 25 December 2026 (docs/ALERTS.md, "The volume keys outside the ringing screen").
         */
        const val FROM = 37
        private const val HELD_MS = 3_000L
        /** This phone's Android; tests put another. */
        internal var sdk = Build.VERSION.SDK_INT
        private var last: VolumeKeys? = null

        /** Null before [FROM], on a watch, or where Android refuses: the sound rings all the same. */
        fun listen(context: Context, onKey: () -> Unit): VolumeKeys? {
            last?.close()
            return if (sdk < FROM || context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) null
                else runCatching { VolumeKeys(context, onKey) }.onFailure { android.util.Log.w("NoorAlert", "No volume keys for this ring", it) }.getOrNull()
        }
    }
}
