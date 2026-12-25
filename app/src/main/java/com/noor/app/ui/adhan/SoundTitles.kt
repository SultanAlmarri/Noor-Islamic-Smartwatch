package com.noor.app.ui.adhan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.noor.alerts.SoundEntry
import com.noor.alerts.SoundNames
import com.noor.app.R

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

    /** By a library id's name ("wren"): the line under the sound's name, and its description. */
    private val words: Map<String, Pair<Int, Int?>> =
        listOf("makkah", "madinah", "alquds", "egypt").associateWith { R.string.library_licensed to null } + mapOf(
            "dubai" to (R.string.library_reciter_dubai to null),
            "sparrow" to (R.string.library_place_sparrow to R.string.library_note_sparrow),
            "wren" to (R.string.library_place_wren to R.string.library_note_wren),
            "handbell" to (R.string.library_place_handbell to R.string.library_note_handbell),
            "chime" to (R.string.library_place_chime to R.string.library_note_chime),
            "digital_alarm" to (R.string.library_place_digital_alarm to R.string.library_note_digital_alarm),
        )
    private fun wordsOf(e: SoundEntry) = words[e.id.substringAfter('.').removeSuffix("_fajr")]

    /**
     * (Night hunt, 25 December 2026) What stands under [e]'s name (where it was recorded, by whom, or that it is licensed), and
     * its description, in [context]'s language as its name is: they were English in the nine languages the library does not
     * have ("Licensed recording · Fajr" on an Urdu screen). A sound without them keeps the library's.
     */
    fun place(context: Context, e: SoundEntry, arabic: Boolean): String? = when {
        e.placeEn == null -> null
        else -> wordsOf(e)?.let { context.getString(it.first) + if (e.fajr) " · " + context.getString(R.string.adhan_badge_fajr) else "" } ?: e.place(arabic)
    }
    fun note(context: Context, e: SoundEntry, arabic: Boolean): String? =
        if (e.noteEn == null) null else wordsOf(e)?.second?.let(context::getString) ?: e.note(arabic)
}

/** [e]'s name in the screen's language. */
@Composable
internal fun soundTitle(e: SoundEntry, arabic: Boolean): String = SoundTitles.of(LocalContext.current, e, arabic)

/** The line under [e]'s name, and its description, in the screen's language. */
@Composable
internal fun soundPlace(e: SoundEntry, arabic: Boolean): String? = SoundTitles.place(LocalContext.current, e, arabic)
@Composable
internal fun soundNote(e: SoundEntry, arabic: Boolean): String? = SoundTitles.note(LocalContext.current, e, arabic)
