package com.noor.alerts

import android.content.Context
import android.content.pm.PackageManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState

/**
 * (TRIAL, 25 December 2026, not released: the owner decides) The volume keys while a sound of Minhad's rings, wherever the
 * phone is. The ringing window takes them itself ([com.noor.alerts.AdhanService], its screen), but only once Android's lock
 * screen has handed it the input, 1.6 to 5.4 s after the first sound on a busy emulator; until then the key turned the MEDIA
 * volume and the Adhan went on.
 *
 * Android gives a volume key no window takes to the media session that is playing, if it says its volume is its own. This is
 * such a session, there from just before the sound to its end and no longer: it plays nothing, shows nothing (no notification
 * is tied to it), and takes no headphone button. Phones only: a watch has no lock screen in the way.
 */
internal class VolumeKeys private constructor(context: Context, private val onKey: () -> Unit) {
    /** Up and down alike; the key's release comes as 0. */
    internal val provider = object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 1, 0) {
        override fun onAdjustVolume(direction: Int) { if (direction != 0) onKey() }
    }
    private val session = MediaSession(context, "MinhadRing").apply {
        // (An empty one: without a callback Android gives the session the key, and the session tells nobody.)
        setCallback(object : MediaSession.Callback() {}, android.os.Handler(android.os.Looper.getMainLooper()))
        setPlaybackToRemote(provider)
        setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        isActive = true
    }

    fun release() { runCatching { session.release() } }

    companion object {
        /** Null on a watch, or where Android refuses: the sound rings all the same. */
        fun listen(context: Context, onKey: () -> Unit): VolumeKeys? =
            if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) null
            else runCatching { VolumeKeys(context, onKey) }.onFailure { android.util.Log.w("NoorAlert", "No volume keys for this ring", it) }.getOrNull()
    }
}
