package com.noor.alerts

import android.content.Context
import com.noor.prayer.WatchConfig

/**
 * (Polish hunt, 16 December 2026) A library sound's name in the user's language, the one place the phone and the watch
 * take it from. The library (assets/sounds/library.json) names its sounds in English and Arabic only, so in the nine
 * other languages the name was English: the Urdu ringing screen said "Dubai کی اذان", and the alert's notification
 * on the phone and on the watch "Dubai (مختصر)". The Adhans are named by their place, the sound effects by their
 * own names (noor_sound_*, in all eleven languages); a sound without one keeps the library's name.
 */
object SoundNames {
    private val byName = mapOf(
        "makkah" to R.string.noor_sound_makkah, "madinah" to R.string.noor_sound_madinah, "alquds" to R.string.noor_sound_alquds,
        "egypt" to R.string.noor_sound_egypt, "dubai" to R.string.noor_sound_dubai,
        "sparrow" to R.string.noor_sound_sparrow, "wren" to R.string.noor_sound_wren, "handbell" to R.string.noor_sound_handbell,
        "chime" to R.string.noor_sound_chime, "digital_alarm" to R.string.noor_sound_digital_alarm,
    )

    /** The string for a library id ("adhan.dubai", "adhan.dubai_fajr", "fx.wren"), or null. */
    fun resOf(id: String): Int? = byName[id.substringAfter('.').removeSuffix("_fajr")]

    /** [e]'s name in [context]'s language; [arabic]: the library's Arabic name where there is none. */
    fun of(context: Context, e: SoundEntry, arabic: Boolean): String = resOf(e.id)?.let { context.getString(it) } ?: e.title(arabic)

    /** What an alert's notification says of the sound it plays: its name, "(short)" after it for the short recording. */
    internal fun label(text: AlertText, e: SoundEntry, short: Boolean): String =
        of(text.ctx, e, text.arabic).let { if (short) text.string(R.string.noor_alert_short_of, it) else it }

    /** [label] in the language [config] chooses, as the phone's or the watch's alert writes it. */
    fun label(context: Context, config: WatchConfig, e: SoundEntry, short: Boolean): String = label(AlertText(context, config), e, short)
}
