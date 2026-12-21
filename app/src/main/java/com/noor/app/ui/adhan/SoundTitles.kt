package com.noor.app.ui.adhan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.noor.alerts.SoundEntry
import com.noor.alerts.SoundNames

/**
 * (Polish hunt, 16 December 2026) A library sound's name in the app's language. The library (assets/sounds/library.json)
 * names its sounds in English and Arabic only, so in the nine other languages the name was English: the Urdu ringing
 * screen said "Dubai کی اذان", Latin letters on an Urdu screen. The names come from the alerts module
 * ([SoundNames], noor_sound_* in all eleven languages), the one place the phone's screens, its alerts and the watch
 * take them from; a sound without one keeps the library's name.
 */
internal object SoundTitles {
    /** The string for a library id ("adhan.dubai", "adhan.dubai_fajr", "fx.wren"), or null. */
    fun resOf(id: String): Int? = SoundNames.resOf(id)

    /** [e]'s name in [context]'s language; [arabic]: the library's Arabic name where there is none. */
    fun of(context: Context, e: SoundEntry, arabic: Boolean): String = SoundNames.of(context, e, arabic)
}

/** [e]'s name in the screen's language. */
@Composable
internal fun soundTitle(e: SoundEntry, arabic: Boolean): String = SoundTitles.of(LocalContext.current, e, arabic)
