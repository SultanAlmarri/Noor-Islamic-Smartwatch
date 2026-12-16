package com.noor.app.ui.adhan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.noor.alerts.SoundEntry
import com.noor.app.R

/**
 * (Polish hunt, 16 December 2026) A library sound's name in the app's language. The library (assets/sounds/library.json)
 * names its sounds in English and Arabic only, so in the nine other languages the name was English: the Urdu ringing
 * screen said "Dubai کی اذان", Latin letters on an Urdu screen. The Adhans take the voices' names (voice_makkah...,
 * already in all eleven languages), the sound effects their own (sound_t_*); a sound without one keeps the library's.
 */
internal object SoundTitles {
    private val byName = mapOf(
        "makkah" to R.string.voice_makkah, "madinah" to R.string.voice_madinah, "alquds" to R.string.voice_alquds,
        "egypt" to R.string.voice_egypt, "dubai" to R.string.voice_dubai,
        "sparrow" to R.string.sound_t_sparrow, "wren" to R.string.sound_t_wren, "handbell" to R.string.sound_t_handbell,
        "chime" to R.string.sound_t_chime, "digital_alarm" to R.string.sound_t_digital_alarm,
    )

    /** The string for a library id ("adhan.dubai", "adhan.dubai_fajr", "fx.wren"), or null. */
    fun resOf(id: String): Int? = byName[id.substringAfter('.').removeSuffix("_fajr")]

    /** [e]'s name in [context]'s language; [arabic]: the library's Arabic name where the app has none. */
    fun of(context: Context, e: SoundEntry, arabic: Boolean): String = resOf(e.id)?.let { context.getString(it) } ?: e.title(arabic)
}

/** [e]'s name in the screen's language. */
@Composable
internal fun soundTitle(e: SoundEntry, arabic: Boolean): String = SoundTitles.of(LocalContext.current, e, arabic)
