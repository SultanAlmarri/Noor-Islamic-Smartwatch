package com.noor.app.ui.adhan

import com.noor.alerts.CustomSound
import com.noor.alerts.SoundEntry
import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.SoundIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.27) The one picker's model, shared by the prayers and the alarms: what a choice stores and what is read back from
 * it, for each kind of sound: a voice's usual Adhan or its Fajr Adhan (every voice of the library has both since 0.27),
 * an alert sound whole or short, Random among the alert sounds, the phone's own sounds (alarms). A small catalogue with
 * the library's own ids (0.27: Makkah, its Fajr Adhan the default for Fajr; Dubai; two alert sounds, each with a short
 * version). A voice without a Fajr recording is one the user recorded under a voice's name ("Al-Quds", which this
 * catalogue does not hold).
 */
class SoundPickerModelTest {
    private fun e(id: String, kind: SoundKind, fajr: Boolean = false, short: Boolean = true) = SoundEntry(
        id, kind, id, id, null, null, emptySet(), fajr, "sounds/$id.ogg", 100.0,
        if (short) "sounds/${id}_short.ogg" else null, if (short) 10.0 else null, null)
    private val lib = SoundLibrary(listOf(
        e("adhan.makkah", SoundKind.ADHAN), e("adhan.makkah_fajr", SoundKind.ADHAN, fajr = true),
        e("adhan.dubai", SoundKind.ADHAN), e("adhan.dubai_fajr", SoundKind.ADHAN, fajr = true),
        e("fx.handbell", SoundKind.ALT), e("fx.sparrow", SoundKind.ALT),
    ), { true }, null)
    /** The user's own Adhan recorded under a voice's name, with no Fajr recording of its own. */
    private val quds = CustomSound("custom.q1", "Al-Quds", 150.0, "mp3", 1000, 0)
    private val on = AlertSettings(enabled = true)

    @Test fun aVoiceWithAFajrRecordingPlaysEitherAtFajr() {
        val fajr = on.alert(Prayer.FAJR)
        // By default Fajr plays Makkah's Fajr Adhan: Makkah, its Fajr version.
        assertEquals(SoundIds.DEFAULT_FAJR_ADHAN, fajr.soundId)
        assertEquals(Plays.Adhan("adhan.makkah", false, fajr = true), playsOf(Prayer.FAJR, fajr, lib, emptyList()))
        // Its usual Adhan, chosen from the row's control.
        val usual = fajr.playing(Prayer.FAJR, Plays.Adhan("adhan.makkah", false, fajr = false), lib, emptyList(), forAll = false)
        assertEquals("adhan.makkah", usual.soundId); assertEquals(AlertMode.ADHAN, usual.mode)
        assertEquals(Plays.Adhan("adhan.makkah", false, fajr = false), playsOf(Prayer.FAJR, usual, lib, emptyList()))
        // Another voice's Fajr version (Dubai's), and its usual Adhan.
        val dubai = fajr.playing(Prayer.FAJR, Plays.Adhan("adhan.dubai", false, fajr = true), lib, emptyList(), forAll = false)
        assertEquals("adhan.dubai_fajr", dubai.soundId)
        assertEquals(Plays.Adhan("adhan.dubai", false, fajr = true), playsOf(Prayer.FAJR, dubai, lib, emptyList()))
        val dubaiUsual = fajr.playing(Prayer.FAJR, Plays.Adhan("adhan.dubai", false, fajr = false), lib, emptyList(), forAll = false)
        assertEquals("adhan.dubai", dubaiUsual.soundId)
        assertEquals(Plays.Adhan("adhan.dubai", false, fajr = false), playsOf(Prayer.FAJR, dubaiUsual, lib, emptyList()))
        // At the other prayers the Fajr version never applies.
        val dhuhr = on.alert(Prayer.DHUHR).playing(Prayer.DHUHR, Plays.Adhan("adhan.dubai", true, fajr = true), lib, emptyList(), forAll = false)
        assertEquals("adhan.dubai", dhuhr.soundId); assertEquals(AlertMode.ADHAN_SHORT, dhuhr.mode)
        assertEquals(Plays.Adhan("adhan.dubai", true), playsOf(Prayer.DHUHR, dhuhr, lib, emptyList()))
    }

    @Test fun forEveryPrayerTheFajrControlSetsWhatFajrPlays() {
        fun all(choice: Plays, custom: List<CustomSound> = emptyList()) = on.withEach(FIVE_PRAYERS) { p, a -> a.playing(p, choice, lib, custom, forAll = true) }
        val fajrVersion = all(Plays.Adhan("adhan.dubai", false, fajr = true))
        assertEquals("adhan.dubai_fajr", fajrVersion.alert(Prayer.FAJR).soundId)
        assertEquals("adhan.dubai", fajrVersion.alert(Prayer.ISHA).soundId)
        assertEquals(Plays.Adhan("adhan.dubai", false, true), sharedPlays(fajrVersion, lib, emptyList()))
        val usual = all(Plays.Adhan("adhan.dubai", false, fajr = false))
        assertEquals("adhan.dubai", usual.alert(Prayer.FAJR).soundId)
        assertEquals("all five alike, Fajr on the usual Adhan", Plays.Adhan("adhan.dubai", false, false), sharedPlays(usual, lib, emptyList()))
        // Makkah for every prayer: Fajr on Makkah's own Fajr Adhan.
        val makkah = all(Plays.Adhan("adhan.makkah", false))
        assertEquals("adhan.makkah_fajr", makkah.alert(Prayer.FAJR).soundId)
        assertEquals("adhan.makkah", makkah.alert(Prayer.ASR).soundId)
        assertEquals(Plays.Adhan("adhan.makkah", false), sharedPlays(makkah, lib, emptyList()))
        // A voice without a Fajr recording, for every prayer: Fajr keeps the Fajr Adhan it has (0.18's rule, kept).
        val own = listOf(quds)
        val alquds = all(Plays.Adhan(quds.id, false), own)
        assertEquals(SoundIds.DEFAULT_FAJR_ADHAN, alquds.alert(Prayer.FAJR).soundId)
        assertEquals(quds.id, alquds.alert(Prayer.ISHA).soundId)
        assertEquals(Plays.Adhan(quds.id, false), sharedPlays(alquds, lib, own))
    }

    @Test fun aRecordingNamedForAVoiceMinhadHasIsTheUsersOwn() {
        // (0.27) Al-Quds has Minhad's recording now: the user's "Al-Quds" from 0.26 is one of their sounds, shown as chosen
        // where it is chosen; while the library has no Al-Quds, it stands for the voice (above).
        val withQuds = SoundLibrary(listOf(e("adhan.alquds", SoundKind.ADHAN), e("adhan.alquds_fajr", SoundKind.ADHAN, fajr = true)), { true }, null)
        val own = listOf(quds, CustomSound("custom.q2", "Al-Quds Fajr", 180.0, "mp3", 1000, 1))
        val asr = on.alert(Prayer.ASR).copy(mode = AlertMode.CUSTOM, soundId = quds.id)
        assertEquals(Plays.Own(quds.id), playsOf(Prayer.ASR, asr, withQuds, own))
        assertEquals(Plays.Adhan(quds.id, false), playsOf(Prayer.ASR, asr, lib, own))
        assertFalse(isFajrRecording("custom.q2", withQuds, own))
        assertEquals("adhan.alquds_fajr", fajrSound("adhan.alquds", withQuds, own))
        val alarm = PrayerAlarm(1, Prayer.FAJR, 30, after = false, sound = AlarmSound.CUSTOM, customId = quds.id)
        assertEquals(Plays.Own(quds.id), alarm.plays(withQuds, own))
    }

    @Test fun anAlertSoundWholeOrShortAndAtRandom() {
        val asr = on.alert(Prayer.ASR)
        for (choice in listOf(Plays.Effect("fx.handbell", true), Plays.Effect("fx.handbell", false), Plays.Effect(SoundIds.RANDOM_SOUND, true))) {
            val a = asr.playing(Prayer.ASR, choice, lib, emptyList(), forAll = false)
            assertEquals(AlertMode.SOUND, a.mode)
            assertEquals(choice, playsOf(Prayer.ASR, a.normalized(Prayer.ASR), lib, emptyList()))
            // And through the stored text.
            assertEquals(choice, playsOf(Prayer.ASR, AlertSettings.decode(on.with(Prayer.ASR, a).encode()).alert(Prayer.ASR), lib, emptyList()))
        }
        // A choice stored with 0.26's id reads as the sound that replaced it (SoundIds.RENAMED), its short kept.
        val stored = on.with(Prayer.ASR, asr.copy(mode = AlertMode.SOUND, soundId = "fx.beeps", shortSound = true)).encode()
        assertEquals(Plays.Effect("fx.handbell", true), playsOf(Prayer.ASR, AlertSettings.decode(stored).alert(Prayer.ASR), lib, emptyList()))
        // The Adhan never carries an alert sound's "short".
        val back = asr.copy(mode = AlertMode.SOUND, shortSound = true).playing(Prayer.ASR, Plays.Adhan("adhan.makkah", false), lib, emptyList(), forAll = false)
        assertFalse(back.shortSound)
    }

    @Test fun aNotificationRemembersTheSoundForTheBell() {
        val a = on.alert(Prayer.MAGHRIB).copy(mode = AlertMode.ADHAN_SHORT)
        val n = a.playing(Prayer.MAGHRIB, Plays.Notification, lib, emptyList(), forAll = false).normalized(Prayer.MAGHRIB)
        assertEquals(AlertMode.NOTIFICATION, n.mode)
        assertEquals(AlertMode.ADHAN_SHORT, n.soundMode)
        val s = on.with(Prayer.MAGHRIB, n)
        // The bell: Silent, then the Adhan's opening as it was.
        assertEquals(AlertMode.ADHAN_SHORT, s.bellNext(Prayer.MAGHRIB).bellNext(Prayer.MAGHRIB).alert(Prayer.MAGHRIB).mode)
    }

    @Test fun anAlarmReadsAndWritesEveryKindOfSound() {
        val base = PrayerAlarm(1, Prayer.FAJR, 30, after = false)
        val kinds = listOf(
            Plays.PhoneAlarm, Plays.Ringtone, Plays.Notification,
            Plays.Effect("fx.handbell", true), Plays.Effect("fx.handbell", false), Plays.Effect(SoundIds.RANDOM_SOUND, true),
            Plays.Adhan("adhan.dubai", true, fajr = true), Plays.Adhan("adhan.dubai", false, fajr = false), Plays.Adhan("adhan.makkah", true),
            Plays.Adhan(SoundIds.RANDOM, true), Plays.Own("custom.abc"),
        )
        for (k in kinds) {
            val a = base.playing(k, lib, emptyList())
            val back = PrayerAlarm.decode(a.normalized().encode())!!
            assertEquals("$k", k, back.plays(lib, emptyList()))
        }
        // What the dispatcher is given: Dubai's Fajr opening, a sound's short version, Random as its id.
        assertEquals("adhan.dubai_fajr", base.playing(Plays.Adhan("adhan.dubai", true, true), lib, emptyList()).customId)
        assertTrue(base.playing(Plays.Adhan("adhan.dubai", true, true), lib, emptyList()).short)
        assertEquals(AlarmSound.LIBRARY, base.playing(Plays.Effect(SoundIds.RANDOM_SOUND, false), lib, emptyList()).sound)
        assertNull(base.playing(Plays.Ringtone, lib, emptyList()).customId)
        // The volume is kept whatever the sound.
        assertEquals(40, base.copy(volumePercent = 40).playing(Plays.Effect("fx.handbell", true), lib, emptyList()).volumePercent)
    }
}
