package com.noor.app.adhan

import com.noor.alerts.AdhanService.Playing
import com.noor.alerts.AdhanService.Progress
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) What the ringing screen decides from what the service tells it: how far the sound has come and how long it has
 * left, whether a sound that is over played to its end (it stays, with Done) or was stopped (the screen goes), an
 * alarm's Snooze, the rise of "Start softly"; and what words it shows for each kind of alert.
 */
class RingStateTest {
    private val dubai = ZoneId.of("Asia/Dubai")
    private val fajr = Playing("Time for Fajr", "5:12 AM · Dubai", at(2026, 11, 4, 5, 12), prayer = Prayer.FAJR, asset = "sounds/makkah.ogg")
    private val alarm = Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", at(2026, 11, 4, 4, 47), 2, "Snooze 10 min", loop = true, maxSeconds = 600, snoozeMinutes = 10)
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = ZonedDateTime.of(y, m, d, h, min, 0, 0, dubai).toInstant().toEpochMilli()

    /**
     * (0.35) A volume key while it rings does what the large gold button does: the Adhan stops, an alarm with Snooze
     * snoozes (its gold button is Snooze, the lead's decision), one without stops, and the key is the screen's (its repeats and its release too), so the volume does not change. Snoozed, ended or leaving, and with
     * nothing sounding, the keys set the volume.
     */
    @Test fun aVolumeKeyStopsTheAdhanAndSnoozesAnAlarm() {
        var r = RingState()
        assertEquals("nothing sounds: the volume's", VolumeKey.PASS, r.onVolumeKey(true, 0))
        assertEquals(VolumeKey.PASS, r.onVolumeKey(false, 0))
        r.onNow(fajr, 0L, 222_000L)
        assertEquals("the Adhan stops", VolumeKey.STOP, r.onVolumeKey(true, 0))
        assertEquals("held, it does nothing more and the volume stays", VolumeKey.TAKEN, r.onVolumeKey(true, 1))
        assertEquals("its release is taken too", VolumeKey.TAKEN, r.onVolumeKey(false, 0))
        r.leave()
        assertEquals("leaving, the keys are the volume's again", VolumeKey.PASS, r.onVolumeKey(true, 0))
        assertEquals(VolumeKey.PASS, r.onVolumeKey(false, 0))

        r = RingState(); r.onNow(alarm, 0L, 0L)
        assertEquals("an alarm with Snooze snoozes", VolumeKey.SNOOZE, r.onVolumeKey(true, 0))
        assertEquals(VolumeKey.TAKEN, r.onVolumeKey(false, 0))
        r.snoozed(10_000L); r.onNow(null, 10_400L, 0L)
        assertEquals(RingPhase.SNOOZED, r.phase)
        assertEquals("snoozed, the keys are the volume's", VolumeKey.PASS, r.onVolumeKey(true, 0))
        assertEquals(VolumeKey.PASS, r.onVolumeKey(false, 0))

        r = RingState(); r.onNow(alarm.copy(snoozeLabel = null, snoozeMinutes = 0), 0L, 0L)
        assertEquals("an alarm without Snooze stops", VolumeKey.STOP, r.onVolumeKey(true, 0))

        r = RingState(); r.onNow(fajr, 0L, 222_000L); r.sample(Progress(220_400, 222_000), 221_000L); r.onNow(null, 222_500L, 222_000L)
        assertEquals(RingPhase.ENDED, r.phase)
        assertEquals("ended, the keys are the volume's", VolumeKey.PASS, r.onVolumeKey(true, 0))
        // (A key already held as it began to ring is not a press.)
        r = RingState(); r.onNow(fajr, 0L, 222_000L)
        assertEquals(VolumeKey.PASS, r.onVolumeKey(true, 3))
    }

    @Test fun nothingSoundingMeansNothingToShow() {
        assertFalse(RingState().onNow(null, 0L, 0L))
    }

    @Test fun theSoundsPlaceAndWhatIsLeft() {
        val r = RingState()
        assertTrue(r.onNow(fajr, 1_000L, 222_000L))
        assertEquals(RingPhase.RINGING, r.phase)
        assertEquals(-1f, r.progress.floatValue, 0f)
        r.sample(null, 1_200L)
        assertEquals(-1, r.remainingSeconds)
        r.sample(Progress(55_500, 222_000), 57_000L)
        assertEquals(0.25f, r.progress.floatValue, 1e-4f)
        assertEquals(167, r.remainingSeconds)       // 166.5 s left: the whole seconds still to come
        assertEquals(1f, r.level.floatValue, 0f)
        assertTrue(r.soundIsTheChosen)
    }

    @Test fun playedToItsEndItStaysAndStoppedItGoes() {
        // To its end (the last place seen within three seconds of it).
        var r = RingState()
        r.onNow(fajr, 0L, 222_000L); r.sample(Progress(220_400, 222_000), 221_000L)
        assertTrue(r.onNow(null, 222_500L, 222_000L))
        assertEquals(RingPhase.ENDED, r.phase)
        assertEquals(1f, r.progress.floatValue, 0f)
        assertEquals(-1, r.remainingSeconds)
        assertEquals(fajr, r.playing)
        // Stopped half-way (from the notification, or by a call).
        r = RingState()
        r.onNow(fajr, 0L, 222_000L); r.sample(Progress(90_000, 222_000), 91_000L)
        r.onNow(null, 91_300L, 222_000L)
        assertEquals(RingPhase.LEAVING, r.phase)
        // A second "nothing" changes nothing.
        r.onNow(null, 95_000L, 222_000L)
        assertEquals(RingPhase.LEAVING, r.phase)
    }

    @Test fun stopAfterIsItsEnd() {
        val limited = fajr.copy(maxSeconds = 30)
        val r = RingState()
        r.onNow(limited, 0L, 222_000L)
        r.sample(Progress(15_000, 222_000), 15_500L)
        assertEquals(0.5f, r.progress.floatValue, 1e-4f)
        assertEquals(15, r.remainingSeconds)
        r.sample(Progress(30_900, 222_000), 31_400L)
        assertEquals(1f, r.progress.floatValue, 0f)
        r.onNow(null, 32_000L, 222_000L)
        assertEquals(RingPhase.ENDED, r.phase)
    }

    @Test fun aSoundTooShortToCatch() {
        val birds = Playing("Shuruq · Fajr time has ended", "6:25 AM · Dubai", 0L, prayer = Prayer.SHURUQ, asset = "sounds/birds.ogg")
        var r = RingState()
        r.onNow(birds, 0L, 2_400L)
        r.onNow(null, 2_600L, 2_400L)
        assertEquals(RingPhase.ENDED, r.phase)
        r = RingState()
        r.onNow(birds, 0L, 2_400L)
        r.onNow(null, 400L, 2_400L)
        assertEquals(RingPhase.LEAVING, r.phase)
    }

    @Test fun anAlarmHasNoEndOfItsOwn() {
        val r = RingState()
        r.onNow(alarm, 0L, 0L)
        r.sample(Progress(4_000, 9_000), 4_100L)
        assertEquals("an alarm rings over and over: how far it has come cannot be said", -1f, r.progress.floatValue, 0f)
        assertEquals(-1, r.remainingSeconds)
        r.sample(Progress(8_900, 9_000), 599_900L)
        r.onNow(null, 600_500L, 0L)
        assertEquals("nobody stopped it in its ten minutes: it was missed, and the screen goes", RingPhase.LEAVING, r.phase)
    }

    @Test fun snooze() {
        var r = RingState()
        r.onNow(alarm, 0L, 0L)
        r.snoozed(60_000L)
        // (0.33 review) Not "Snoozed until" before the service has done it.
        assertEquals(RingPhase.RINGING, r.phase)
        assertEquals(0L, r.snoozedUntilMs)
        // The effect that tells the screen what sounds runs again (the sound's name read): nothing changes.
        r.onNow(alarm, 60_100L, 0L)
        assertEquals(RingPhase.RINGING, r.phase)
        // The service has snoozed it (nothing sounds): the screen says until when, and keeps saying it.
        r.onNow(null, 60_200L, 0L)
        assertEquals(RingPhase.SNOOZED, r.phase)
        assertEquals(60_000L + 10 * 60_000L, r.snoozedUntilMs)
        r.onNow(null, 61_000L, 0L)
        assertEquals(RingPhase.SNOOZED, r.phase)
        r.leave()
        assertEquals(RingPhase.LEAVING, r.phase)
        // (0.33 review) A Snooze the service ignores (the Adhan took the alarm's place in that moment): the screen turns
        // to the Adhan, ringing; when the Adhan is stopped later, that is not taken for the snooze.
        r = RingState()
        r.onNow(alarm, 0L, 0L)
        r.snoozed(60_000L)
        r.onNow(fajr, 60_100L, 222_000L)
        assertEquals(RingPhase.RINGING, r.phase)
        assertEquals(fajr, r.playing)
        r.sample(Progress(30_000, 222_000), 90_000L)
        r.onNow(null, 90_300L, 222_000L)
        assertEquals(RingPhase.LEAVING, r.phase)
        assertEquals(0L, r.snoozedUntilMs)
        // A Snooze long unanswered is not taken for the answer when the alarm ends at last (missed after its ten minutes).
        r = RingState()
        r.onNow(alarm, 0L, 0L)
        r.snoozed(1_000L)
        r.onNow(null, 600_500L, 0L)
        assertEquals(RingPhase.LEAVING, r.phase)
        r = RingState()
        r.onNow(alarm.copy(snoozeMinutes = 0), 0L, 0L)
        r.snoozed(1L)
        assertEquals(RingPhase.LEAVING, r.phase)
    }

    @Test fun startSoftlyRisesAsThePlayerDoes() {
        val soft = fajr.copy(gradualSeconds = 10)
        val r = RingState()
        r.onNow(soft, 0L, 222_000L)
        assertEquals(RingState.RISE_FROM, r.level.floatValue, 0f)
        r.sample(Progress(100, 222_000), 1_100L)       // heard from 1 000
        assertEquals(RingState.RISE_FROM + 0.95f * 0.01f * 0.01f, r.level.floatValue, 1e-3f)
        r.sample(Progress(5_100, 222_000), 6_000L)
        assertEquals(RingState.RISE_FROM + 0.95f * 0.25f, r.level.floatValue, 1e-3f)
        r.sample(Progress(12_000, 222_000), 13_000L)
        assertEquals(1f, r.level.floatValue, 0f)
    }

    /**
     * (0.33 review) Stop or Hide, then the effect that tells the screen what sounds runs again before the screen has
     * closed (the sound's name and length have just been read): the screen keeps leaving. It used to be told "ringing"
     * again, and the close was called off.
     */
    @Test fun leavingIsNotCalledOffByTheSameSoundToldAgain() {
        val r = RingState()
        r.onNow(fajr, 0L, 0L)
        r.leave()
        assertTrue(r.onNow(fajr, 50L, 222_000L))
        assertEquals(RingPhase.LEAVING, r.phase)
        // A new sound does ring afresh.
        r.onNow(alarm, 100L, 0L)
        assertEquals(RingPhase.RINGING, r.phase)
    }

    @Test fun anotherAlertAfterTheEndRingsAfresh() {
        val r = RingState()
        r.onNow(fajr, 0L, 222_000L); r.sample(Progress(221_000, 222_000), 221_500L); r.onNow(null, 222_100L, 222_000L)
        assertEquals(RingPhase.ENDED, r.phase)
        r.onNow(alarm, 300_000L, 0L)
        assertEquals(RingPhase.RINGING, r.phase)
        assertEquals(alarm, r.playing)
        assertEquals(-1f, r.progress.floatValue, 0f)
    }

    @Test fun theDefaultSoundPlayedInsteadIsNotGivenTheChosenName() {
        val r = RingState()
        r.onNow(fajr, 0L, 222_000L)
        r.sample(Progress(2_000, 32_000), 2_100L)     // the default short Adhan, 32 s, not the 3:42 chosen
        assertFalse(r.soundIsTheChosen)
        assertEquals(2_000f / 32_000f, r.progress.floatValue, 1e-4f)
    }

    /**
     * (0.35) Where the player is now, for the light that follows the Adhan's voice: its last reading moved on by the time
     * since (a second at most, for a player that has stalled); nothing known before it is heard, or once it is not ringing;
     * a new sound starts afresh.
     */
    @Test fun wherePlayingIsNow() {
        val r = RingState()
        r.onNow(fajr, 0L, 222_000L)
        assertEquals("not heard yet", -1L, r.positionAt(100L))
        r.sample(Progress(2_000, 222_000), 10_000L)
        assertEquals(2_000L, r.positionAt(10_000L))
        assertEquals("moves on between readings", 2_250L, r.positionAt(10_250L))
        assertEquals("a second at most", 3_000L, r.positionAt(15_000L))
        r.sample(Progress(2_500, 222_000), 10_500L)
        assertEquals(2_600L, r.positionAt(10_600L))
        r.onNow(fajr.copy(atMs = fajr.atMs + 60_000), 20_000L, 222_000L)
        assertEquals("a new sound starts afresh", -1L, r.positionAt(20_100L))
        r.sample(Progress(1_000, 222_000), 21_000L)
        r.leave()
        assertEquals("not ringing: nothing to follow", -1L, r.positionAt(21_100L))
    }

    @Test fun theWords() {
        val sky = RingSky.Unknown
        var ui = ringUi(fajr, false, dubai, sky, "Makkah")
        assertFalse(ui.alarm)
        assertEquals("Fajr", ui.title)
        assertEquals("Time for Fajr", ui.spoken)
        assertEquals(listOf("Dubai"), ui.facts)
        assertEquals("Makkah", ui.sound)
        assertNull(ui.snoozeLabel)
        // (0.38, the owner) The line under the name is the prayer's own time and the place: the screen's time is the
        // prayer's (ringTimeMs), never the phone's clock, however long after the prayer it rings; nothing else says a time.
        assertEquals(listOf("دبي"), ringUi(fajr.copy(title = "حان وقت صلاة الفجر", body = "5:12 ص · دبي"), true, dubai, sky).facts)
        val later = fajr.atMs + 7 * 60_000L
        assertEquals("a prayer's screen gives the prayer's time", fajr.atMs, ringTimeMs(fajr, later))
        assertEquals("an alarm's gives the time now", later, ringTimeMs(fajr.copy(alarmId = 3), later))
        // Arabic, and Friday's Dhuhr.
        assertEquals("الفجر", ringUi(fajr.copy(title = "حان وقت صلاة الفجر", body = "5:12 ص · دبي"), true, dubai, sky).title)
        val friday = Playing("Time for Jumu’ah", "12:05 PM · Dubai", at(2026, 11, 6, 12, 5), prayer = Prayer.DHUHR)
        assertEquals("Jumu’ah", ringUi(friday, false, dubai, sky).title)
        assertEquals("الجمعة", ringUi(friday, true, dubai, sky).title)
        assertEquals("Dhuhr", ringUi(friday.copy(atMs = at(2026, 11, 4, 12, 5)), false, dubai, sky).title)
        // Shuruq keeps the alert's own words (0.33 review: the app's one name for it, "Shuruq", as on the home screen).
        ui = ringUi(Playing("Shuruq · Fajr time has ended", "6:25 AM · Dubai", 0L, prayer = Prayer.SHURUQ), false, dubai, sky, adhan = true)
        assertEquals("Shuruq", ui.title)
        assertEquals(listOf("Fajr time has ended", "Dubai"), ui.facts)
        assertFalse("Shuruq has no Adhan", ui.adhan)
        // A voice of the library is known as an Adhan; nothing else is.
        assertTrue(ringUi(fajr, false, dubai, sky, "Makkah", adhan = true).adhan)
        assertFalse(ringUi(fajr, false, dubai, sky, "My recording").adhan)
        // An alarm: its name, and the alert's whole line.
        ui = ringUi(alarm, false, dubai, sky, "Makkah")
        assertTrue(ui.alarm)
        assertEquals("25 minutes before Fajr", ui.title)
        assertEquals(listOf("Fajr 5:12 AM", "Dubai"), ui.facts)
        assertEquals("Snooze 10 min", ui.snoozeLabel)
        assertNull("an alarm's sound is not named: it has no end to count to", ui.sound)
        // No place known: nothing under the clock.
        assertEquals(emptyList<String>(), ringUi(fajr.copy(body = "5:12 AM"), false, dubai, sky).facts)
    }
}
