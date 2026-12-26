package com.noor.app.ui.adhan

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.noor.alerts.CustomSound
import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.app.R
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.alerts.SoundIds

/**
 * 0.26: what a prayer plays, as a person thinks of it (the owner, 27 November 2026: "I don't like the way you
 * organized it, like Adhan and then short Adhan and then sound, notification, silent"). Four kinds: the Adhan in one of
 * the voices, whole or only its opening; a short alert sound; one of the user's own recordings; a notification only,
 * with the phone's sound or none. Underneath, the stored [AlertMode]s are unchanged (ADHAN, ADHAN_SHORT, SOUND,
 * CUSTOM, NOTIFICATION, SILENT): [playsOf] reads them, [PrayerAlert.playing] writes them, so settings saved by any
 * earlier version keep working and show as one of these.
 *
 * 0.27: one picker for the prayers and the alarms (the owner, 28 November 2026: "It should be for like adhan, full,
 * opening only. And then for the sounds, full, short"), so an alarm's sound reads as one of these too
 * ([PrayerAlarm.plays], [PrayerAlarm.playing]), with the phone's own two sounds that only an alarm rings with.
 */
internal sealed interface Plays {
    /**
     * The Adhan. [voice]: the voice's own sound (a library recording, the user's recording standing for a voice, or
     * [SoundIds.RANDOM]). [opening]: only its opening, "Allahu Akbar, Allahu Akbar". [fajr] (0.27): at Fajr (and for an
     * alarm) the voice's Fajr recording, when it has one ("As-salatu khayrun min an-nawm"); false: its usual Adhan
     * there too. Always true where it does not apply (a voice without one, the other prayers), so that alike compares
     * alike.
     */
    data class Adhan(val voice: String, val opening: Boolean, val fajr: Boolean = true) : Plays
    /** One of Minhad's short alert sounds (beeps, birds…), or [SoundIds.RANDOM_SOUND]; [short] (0.27): its short version. */
    data class Effect(val id: String, val short: Boolean = false) : Plays
    /** One of the user's own recordings that does not stand for a voice. */
    data class Own(val id: String) : Plays
    /** A notification with the phone's notification sound (for an alarm: a notification only, nothing to stop). */
    data object Notification : Plays
    /** A notification with no sound. */
    data object Silent : Plays
    /** 0.27, alarms only: the phone's own alarm sound. */
    data object PhoneAlarm : Plays
    /** 0.27, alarms only: the phone's ringtone. */
    data object Ringtone : Plays
}

/** The voice a recording belongs to: a voice's Fajr recording ("adhan.dubai_fajr") counts as the voice ("adhan.dubai"). */
internal fun voiceSound(id: String?, lib: SoundLibrary, custom: List<CustomSound>): String? {
    if (id == null) return null
    if (id == SoundIds.RANDOM) return id
    ClockVoice.entries.firstOrNull { v -> v.ownFajr(lib, custom)?.id == id }?.let { v -> return v.ownSound(lib, custom)?.id ?: id }
    if (lib.byId(id)?.fajr == true) id.removeSuffix("_fajr").takeIf { it != id && lib.byId(it) != null }?.let { return it }
    return id
}

/** Whether [id] is a Fajr recording (Minhad's, or the user's own named for a voice's Fajr). */
internal fun isFajrRecording(id: String?, lib: SoundLibrary, custom: List<CustomSound>): Boolean =
    lib.byId(id)?.fajr == true || ClockVoice.entries.any { it.ownFajr(lib, custom)?.id == id }

/** What [a] plays at [p]. */
internal fun playsOf(p: Prayer, a: PrayerAlert, lib: SoundLibrary, custom: List<CustomSound>): Plays = when (a.mode) {
    AlertMode.ADHAN, AlertMode.ADHAN_SHORT ->
        if (p == Prayer.SHURUQ) Plays.Effect(a.soundId ?: SoundIds.DEFAULT_SOUND)
        else adhanOf(p, a.soundId ?: if (p == Prayer.FAJR) SoundIds.DEFAULT_FAJR_ADHAN else SoundIds.DEFAULT_ADHAN, a.mode == AlertMode.ADHAN_SHORT, lib, custom)
    AlertMode.CUSTOM -> {
        val id = a.soundId
        // (The user's recording that stands for a voice is that voice's Adhan; any other is a recording of theirs.)
        if (p != Prayer.SHURUQ && id != null && ClockVoice.entries.any { v -> v.ownSound(lib, custom)?.id == id || v.ownFajr(lib, custom)?.id == id })
            adhanOf(p, id, false, lib, custom)
        else Plays.Own(id ?: "")
    }
    AlertMode.SOUND -> Plays.Effect(a.soundId ?: SoundIds.DEFAULT_SOUND, a.shortSound)
    AlertMode.NOTIFICATION -> Plays.Notification
    AlertMode.SILENT -> Plays.Silent
}

/**
 * The Adhan of recording [id] as played at [p]: its voice, and at Fajr (or for an alarm, [p] null) whether it is the
 * voice's Fajr recording or, for a voice that has one, its usual Adhan.
 */
private fun adhanOf(p: Prayer?, id: String, opening: Boolean, lib: SoundLibrary, custom: List<CustomSound>): Plays.Adhan {
    val voice = voiceSound(id, lib, custom)!!
    val fajr = p != null && p != Prayer.FAJR || isFajrRecording(id, lib, custom) || !hasFajrVersion(voice, lib, custom)
    return Plays.Adhan(voice, opening, fajr)
}

/** The recording a voice plays at Fajr (its Fajr recording, or itself when it has none). */
internal fun fajrSound(voice: String, lib: SoundLibrary, custom: List<CustomSound>): String =
    if (SoundIds.isCustom(voice)) ClockVoice.entries.firstOrNull { it.ownSound(lib, custom)?.id == voice }?.ownFajr(lib, custom)?.id ?: voice
    else lib.byId(voice + "_fajr")?.id ?: voice

/** Whether [voice] has a Fajr recording of its own (with "As-salatu khayrun min an-nawm"). */
internal fun hasFajrVersion(voice: String, lib: SoundLibrary, custom: List<CustomSound>): Boolean =
    voice != SoundIds.RANDOM && fajrSound(voice, lib, custom) != voice

/** The recording [plays] sounds with where its Fajr version applies ([fajrApplies]: at Fajr, or for an alarm). */
internal fun Plays.Adhan.recording(fajrApplies: Boolean, lib: SoundLibrary, custom: List<CustomSound>): String =
    if (fajrApplies && fajr) fajrSound(voice, lib, custom) else voice

/**
 * [this] alert set to play [choice] at [p], keeping everything else (its switch, volume, days…). [forAll]: chosen for
 * every prayer at once, where a voice without a Fajr recording leaves Fajr on the Fajr Adhan it has (never a plain Adhan
 * at Fajr by a choice made for all, unless asked for: [Plays.Adhan.fajr] false).
 */
internal fun PrayerAlert.playing(p: Prayer, choice: Plays, lib: SoundLibrary, custom: List<CustomSound>, forAll: Boolean): PrayerAlert = when (choice) {
    is Plays.Adhan -> {
        val own = choice.recording(p == Prayer.FAJR, lib, custom)
        val keepFajr = p == Prayer.FAJR && forAll && choice.fajr && !hasFajrVersion(choice.voice, lib, custom) && choice.voice != SoundIds.RANDOM &&
            isFajrRecording(soundId, lib, custom)
        val id = if (keepFajr) soundId!! else own
        val entry = lib.byId(id)
        val mode = when {
            SoundIds.isCustom(id) -> AlertMode.CUSTOM
            choice.opening -> AlertMode.ADHAN_SHORT
            entry != null && !entry.hasFullRecording -> AlertMode.ADHAN_SHORT
            else -> AlertMode.ADHAN
        }
        copy(mode = mode, soundId = id, shortSound = false)
    }
    is Plays.Effect -> copy(mode = AlertMode.SOUND, soundId = choice.id, shortSound = choice.short)
    is Plays.Own -> copy(mode = AlertMode.CUSTOM, soundId = choice.id, shortSound = false)
    // (0.27: what played until now is what the home screen's bell brings back.)
    Plays.Notification -> copy(mode = AlertMode.NOTIFICATION, soundMode = if (mode.playsAudio) mode else soundMode)
    Plays.Silent -> copy(mode = AlertMode.SILENT, soundMode = if (mode.playsAudio) mode else soundMode)
    // (Not offered for a prayer.)
    Plays.PhoneAlarm, Plays.Ringtone -> this
}

/**
 * (26 December 2026) [choice] for the five prayers at once. A sound changes what they sound with, never whether one is heard:
 * a prayer on a notification, or silent, stays so, and its bell brings back the new sound. (It was heard again, unasked: Fajr
 * silenced on Today, then another voice for every prayer.) With none of the five heard, it is the sound they are to have.
 */
internal fun AlertSettings.playingForAll(choice: Plays, lib: SoundLibrary, custom: List<CustomSound>): AlertSettings {
    val someHeard = FIVE_PRAYERS.any { alert(it).mode.playsAudio }
    return withEach(FIVE_PRAYERS) { p, a ->
        val b = a.playing(p, choice, lib, custom, forAll = true)
        if (someHeard && !a.mode.playsAudio && b.mode.playsAudio) b.copy(mode = a.mode, soundMode = b.mode) else b
    }
}

/** 0.27: what an alarm rings with, as the picker shows it. */
internal fun PrayerAlarm.plays(lib: SoundLibrary, custom: List<CustomSound>): Plays = when (sound) {
    AlarmSound.PHONE_ALARM -> Plays.PhoneAlarm
    AlarmSound.RINGTONE -> Plays.Ringtone
    AlarmSound.NOTIFICATION -> Plays.Notification
    AlarmSound.CUSTOM -> customId?.takeIf { id -> ClockVoice.entries.any { v -> v.ownSound(lib, custom)?.id == id || v.ownFajr(lib, custom)?.id == id } }
        ?.let { adhanOf(null, it, false, lib, custom) } ?: Plays.Own(customId ?: "")
    AlarmSound.LIBRARY -> when {
        customId == SoundIds.RANDOM -> Plays.Adhan(SoundIds.RANDOM, short)
        customId == SoundIds.RANDOM_SOUND -> Plays.Effect(SoundIds.RANDOM_SOUND, short)
        lib.byId(customId)?.kind == SoundKind.ADHAN -> adhanOf(null, customId!!, short, lib, custom)
        else -> Plays.Effect(customId ?: SoundIds.DEFAULT_SOUND, short)
    }
}

/** 0.27: [this] alarm set to ring with [choice] (the Adhan at its Fajr recording when [Plays.Adhan.fajr] asks for it). */
internal fun PrayerAlarm.playing(choice: Plays, lib: SoundLibrary, custom: List<CustomSound>): PrayerAlarm = when (choice) {
    Plays.PhoneAlarm -> copy(sound = AlarmSound.PHONE_ALARM, customId = null, short = false)
    Plays.Ringtone -> copy(sound = AlarmSound.RINGTONE, customId = null, short = false)
    Plays.Notification, Plays.Silent -> copy(sound = AlarmSound.NOTIFICATION, customId = null, short = false)
    is Plays.Own -> copy(sound = AlarmSound.CUSTOM, customId = choice.id, short = false)
    is Plays.Effect -> copy(sound = AlarmSound.LIBRARY, customId = choice.id, short = choice.short)
    is Plays.Adhan -> {
        val id = if (choice.voice == SoundIds.RANDOM) SoundIds.RANDOM else choice.recording(true, lib, custom)
        if (SoundIds.isCustom(id)) copy(sound = AlarmSound.CUSTOM, customId = id, short = false)
        else copy(sound = AlarmSound.LIBRARY, customId = id, short = choice.opening && (id == SoundIds.RANDOM || lib.byId(id)?.shortFile != null))
    }
}

/** The prayers a choice "for every prayer" sets: the five prayers (sunrise has no Adhan, and keeps its own). */
internal val FIVE_PRAYERS = Prayer.entries.filter { it != Prayer.SHURUQ }

/**
 * What the five prayers share, or null when they differ. Fajr counts as sharing a voice when it plays that voice's Fajr
 * recording, or, for a voice without one, when it is on a Fajr Adhan (which a choice for all leaves it on).
 */
internal fun sharedPlays(a: AlertSettings, lib: SoundLibrary, custom: List<CustomSound>, among: List<Prayer> = FIVE_PRAYERS): Plays? {
    val fajr = playsOf(Prayer.FAJR, a.alert(Prayer.FAJR), lib, custom)
    if (among == listOf(Prayer.FAJR)) return fajr
    val others = among.filter { it != Prayer.FAJR }.map { playsOf(it, a.alert(it), lib, custom) }.distinct().singleOrNull() ?: return null
    if (Prayer.FAJR !in among) return others
    if (fajr == others) return others
    // (0.27: Fajr on the usual Adhan of a voice that has a Fajr recording, the others on it too: alike, said so.)
    if (others is Plays.Adhan && fajr is Plays.Adhan && fajr.voice == others.voice && fajr.opening == others.opening && !fajr.fajr) return fajr
    if (others is Plays.Adhan && fajr is Plays.Adhan && fajr.opening == others.opening && !hasFajrVersion(others.voice, lib, custom) &&
        isFajrRecording(a.alert(Prayer.FAJR).soundId, lib, custom)) return others
    return null
}

/**
 * (26 December 2026) What the row and the picker for every prayer show: what those of the five that are heard share (one on a
 * notification does not make it "Mixed", as with the volume); with none heard, what all five share.
 */
internal fun heardPlays(a: AlertSettings, lib: SoundLibrary, custom: List<CustomSound>): Plays? =
    sharedPlays(a, lib, custom, FIVE_PRAYERS.filter { a.alert(it).mode.playsAudio }.ifEmpty { FIVE_PRAYERS })

/** The name of a voice's sound ("Makkah", "Random", the user's recording's name). */
@Composable
internal fun voiceLabel(voice: String, lib: SoundLibrary, custom: List<CustomSound>, ar: Boolean): String = when {
    voice == SoundIds.RANDOM -> stringResource(R.string.voice_random)
    else -> ClockVoice.entries.firstOrNull { v -> v.libraryId == voice && lib.byId(voice) != null || v.ownSound(lib, custom)?.id == voice }?.let { stringResource(it.label) }
        ?: lib.byId(voice)?.let { soundTitle(it, ar) } ?: custom.firstOrNull { it.id == voice }?.name ?: voice
}

/**
 * [plays] in a few words, as facts for a line ("Adhan", "Makkah"; "Adhan opening", "Dubai"; "Birds", "Short";
 * "Notification"; "Silent notice").
 */
@Composable
internal fun playsFacts(plays: Plays, lib: SoundLibrary, custom: List<CustomSound>, ar: Boolean): List<String> = when (plays) {
    is Plays.Adhan -> listOf(stringResource(if (plays.opening) R.string.adhan_mode_short else R.string.adhan_mode_adhan), voiceLabel(plays.voice, lib, custom, ar))
    is Plays.Effect -> listOfNotNull(
        if (plays.id == SoundIds.RANDOM_SOUND) stringResource(R.string.a027_random_sound) else lib.byId(plays.id)?.let { soundTitle(it, ar) } ?: stringResource(R.string.adhan_cat_sounds),
        stringResource(R.string.alarm_length_short).takeIf { plays.short })
    is Plays.Own -> listOf(custom.firstOrNull { it.id == plays.id }?.name ?: stringResource(R.string.adhan_mode_custom))
    Plays.Notification -> listOf(stringResource(R.string.adhan_mode_notification))
    Plays.Silent -> listOf(stringResource(R.string.a026_silent))
    Plays.PhoneAlarm -> listOf(stringResource(R.string.alarm_sound_phone))
    Plays.Ringtone -> listOf(stringResource(R.string.alarm_sound_ringtone))
}

/**
 * What [a] plays at [p], as facts for a line. At Fajr a Fajr recording is named so ("Fajr Adhan · Dubai"): beside the
 * other prayers' "Adhan · Makkah" it says why Fajr's voice differs (Makkah has no Fajr recording).
 */
@Composable
internal fun prayerFacts(p: Prayer, a: PrayerAlert, lib: SoundLibrary, custom: List<CustomSound>, ar: Boolean): List<String> {
    val plays = playsOf(p, a, lib, custom)
    val facts = playsFacts(plays, lib, custom, ar)
    return if (p == Prayer.FAJR && plays is Plays.Adhan && !plays.opening && isFajrRecording(a.soundId, lib, custom)) listOf(stringResource(R.string.a026_fajr_adhan)) + facts.drop(1) else facts
}
