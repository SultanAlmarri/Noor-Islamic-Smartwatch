package com.noor.app.ui.adhan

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
 * it, for each kind of sound: a voice's usual Adhan or its Fajr Adhan (Dubai has both), an alert sound whole or short,
 * Random among the alert sounds, the phone's own sounds (alarms). A made-up catalogue: the alert sounds' short versions
 * are not in the library yet (another helper adds them).
 */
class SoundPickerModelTest {
    private fun e(id: String, kind: SoundKind, fajr: Boolean = false, short: Boolean = true) = SoundEntry(
        id, kind, id, id, null, null, emptySet(), fajr, "sounds/$id.ogg", 100.0,
        if (short) "sounds/${id}_short.ogg" else null, if (short) 10.0 else null, null)
    private val lib = SoundLibrary(listOf(
        e("adhan.makkah", SoundKind.ADHAN), e("adhan.dubai", SoundKind.ADHAN), e("adhan.dubai_fajr", SoundKind.ADHAN, fajr = true),
        e("fx.beeps", SoundKind.ALT), e("fx.chickadee", SoundKind.ALT, short = false),
    ), { true }, null)
    private val on = AlertSettings(enabled = true)

    @Test fun aVoiceWithAFajrRecordingPlaysEitherAtFajr() {
        val fajr = on.alert(Prayer.FAJR)
        // By default Fajr plays Dubai's Fajr Adhan: Dubai, its Fajr version.
        assertEquals(Plays.Adhan("adhan.dubai", false, fajr = true), playsOf(Prayer.FAJR, fajr, lib, emptyList()))
        // Its usual Adhan, chosen from the row's control.
        val usual = fajr.playing(Prayer.FAJR, Plays.Adhan("adhan.dubai", false, fajr = false), lib, emptyList(), forAll = false)
        assertEquals("adhan.dubai", usual.soundId); assertEquals(AlertMode.ADHAN, usual.mode)
        assertEquals(Plays.Adhan("adhan.dubai", false, fajr = false), playsOf(Prayer.FAJR, usual, lib, emptyList()))
        // At the other prayers the Fajr version never applies.
        val dhuhr = on.alert(Prayer.DHUHR).playing(Prayer.DHUHR, Plays.Adhan("adhan.dubai", true, fajr = true), lib, emptyList(), forAll = false)
        assertEquals("adhan.dubai", dhuhr.soundId); assertEquals(AlertMode.ADHAN_SHORT, dhuhr.mode)
        assertEquals(Plays.Adhan("adhan.dubai", true), playsOf(Prayer.DHUHR, dhuhr, lib, emptyList()))
    }

    @Test fun forEveryPrayerTheFajrControlSetsWhatFajrPlays() {
        fun all(choice: Plays) = on.withEach(FIVE_PRAYERS) { p, a -> a.playing(p, choice, lib, emptyList(), forAll = true) }
        val fajrVersion = all(Plays.Adhan("adhan.dubai", false, fajr = true))
        assertEquals("adhan.dubai_fajr", fajrVersion.alert(Prayer.FAJR).soundId)
        assertEquals("adhan.dubai", fajrVersion.alert(Prayer.ISHA).soundId)
        assertEquals(Plays.Adhan("adhan.dubai", false, true), sharedPlays(fajrVersion, lib, emptyList()))
        val usual = all(Plays.Adhan("adhan.dubai", false, fajr = false))
        assertEquals("adhan.dubai", usual.alert(Prayer.FAJR).soundId)
        assertEquals("all five alike, Fajr on the usual Adhan", Plays.Adhan("adhan.dubai", false, false), sharedPlays(usual, lib, emptyList()))
        // A voice without a Fajr recording, for every prayer: Fajr keeps the Fajr Adhan it has (0.18's rule, kept).
        val makkah = all(Plays.Adhan("adhan.makkah", false))
        assertEquals("adhan.dubai_fajr", makkah.alert(Prayer.FAJR).soundId)
        assertEquals(Plays.Adhan("adhan.makkah", false), sharedPlays(makkah, lib, emptyList()))
    }

    @Test fun anAlertSoundWholeOrShortAndAtRandom() {
        val asr = on.alert(Prayer.ASR)
        for (choice in listOf(Plays.Effect("fx.beeps", true), Plays.Effect("fx.beeps", false), Plays.Effect(SoundIds.RANDOM_SOUND, true))) {
            val a = asr.playing(Prayer.ASR, choice, lib, emptyList(), forAll = false)
            assertEquals(AlertMode.SOUND, a.mode)
            assertEquals(choice, playsOf(Prayer.ASR, a.normalized(Prayer.ASR), lib, emptyList()))
            // And through the stored text.
            assertEquals(choice, playsOf(Prayer.ASR, AlertSettings.decode(on.with(Prayer.ASR, a).encode()).alert(Prayer.ASR), lib, emptyList()))
        }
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
            Plays.Effect("fx.beeps", true), Plays.Effect("fx.beeps", false), Plays.Effect(SoundIds.RANDOM_SOUND, true),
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
        assertEquals(40, base.copy(volumePercent = 40).playing(Plays.Effect("fx.beeps", true), lib, emptyList()).volumePercent)
    }
}
