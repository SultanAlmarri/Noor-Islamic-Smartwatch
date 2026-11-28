package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.Bell
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.alerts.RandomAdhan
import com.noor.prayer.alerts.SoundIds
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.27 (the owner, 28 November 2026): alarms up to 24 hours from their prayer, each with its own volume; the alert
 * sounds whole or short, and at random; the home screen's bell going round Sound, Notification and Silent. Every new
 * field stands at the end of its line, where older readers (the watch on 0.26) stop.
 */
class Alerts027Test {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
    private val on = AlertSettings(enabled = true)

    // ---- Alarms up to 24 hours ----

    @Test fun anAlarmMayBeUpTo24HoursFromItsPrayer() {
        assertEquals(24 * 60, PrayerAlarm.MAX_MINUTES)
        assertEquals(1440, PrayerAlarm(1, Prayer.FAJR, 1440, after = false).normalized().minutes)
        assertEquals(1440, PrayerAlarm(1, Prayer.FAJR, 5000, after = false).normalized().minutes)
        // 23 h 59 min and 24 h survive the round trip.
        for (m in listOf(239, 240, 600, 1439, 1440)) {
            val a = PrayerAlarm(3, Prayer.ISHA, m, after = true)
            assertEquals(m, PrayerAlarm.decode(a.encode())!!.minutes)
        }
    }

    @Test fun twentyFourHoursBeforeFajrRingsTheDayBefore() {
        val alarm = AlertSettings().withAlarm(PrayerAlarm(0, Prayer.FAJR, 1440, after = false)).alarms[0]
        val now = at(2026, 11, 16, 12, 0)
        val p = AlarmPlanner.next(dubai, alarm, now)!!
        // Tomorrow's Fajr less 24 hours is this morning's dawn, gone at noon: the next is the 18th's, rung on the 17th.
        assertEquals(LocalDate.of(2026, 11, 18), p.date)
        assertEquals(dubai.day(p.date).instant(Prayer.FAJR)!!.minus(Duration.ofHours(24)), p.at)
        assertTrue(p.at.isAfter(now))
        assertEquals(LocalDate.of(2026, 11, 17), p.at.atZone(dubai.zone).toLocalDate())
        // Re-checked as it fires, it is due.
        assertNotNull(AlarmPlanner.onFire(dubai, AlertSettings().withAlarm(alarm), alarm.id, p.date, p.at))
        // On one day of the week only (the prayer's day: Monday's Fajr), it rings on the Sunday before, and from a
        // Sunday after that dawn the next is a week later.
        val mondays = alarm.copy(days = 1 shl (DayOfWeek.MONDAY.value - 1))
        val sundayNoon = at(2026, 11, 22, 12, 0)
        assertEquals(DayOfWeek.SUNDAY, sundayNoon.atZone(dubai.zone).dayOfWeek)
        val m = AlarmPlanner.next(dubai, mondays, sundayNoon)!!
        assertEquals(DayOfWeek.MONDAY, m.date.dayOfWeek)
        assertEquals(LocalDate.of(2026, 11, 30), m.date)
        assertEquals(DayOfWeek.SUNDAY, m.at.atZone(dubai.zone).dayOfWeek)
    }

    @Test fun twentyFourHoursAfterIshaRingsTheDayAfter() {
        val alarm = AlertSettings().withAlarm(PrayerAlarm(0, Prayer.ISHA, 1440, after = true)).alarms[0]
        // Ten minutes after today's Isha: the ring of yesterday's Isha has just gone by; today's is tomorrow evening.
        val isha = dubai.day(LocalDate.of(2026, 11, 16)).instant(Prayer.ISHA)!!
        val p = AlarmPlanner.next(dubai, alarm, isha.plus(Duration.ofMinutes(10)))!!
        assertEquals(LocalDate.of(2026, 11, 16), p.date)
        assertEquals(isha.plus(Duration.ofHours(24)), p.at)
        // Seen from just before that ring (late the next evening), the prayer of the day before still counts.
        val q = AlarmPlanner.next(dubai, alarm, p.at.minus(Duration.ofMinutes(1)))!!
        assertEquals(p, q)
        assertNotNull(AlarmPlanner.onFire(dubai, AlertSettings().withAlarm(alarm), alarm.id, p.date, p.at))
        // 23 hours 59 minutes after Asr on Fridays only: rings on the Saturday.
        val fri = AlertSettings().withAlarm(PrayerAlarm(0, Prayer.ASR, 1439, after = true, days = 1 shl (DayOfWeek.FRIDAY.value - 1))).alarms[0]
        val r = AlarmPlanner.next(dubai, fri, at(2026, 11, 16, 9, 0))!!
        assertEquals(DayOfWeek.FRIDAY, r.date.dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, r.at.atZone(dubai.zone).dayOfWeek)
        // The plan of all alarms agrees with each alarm's own next ring.
        val s = AlertSettings().withAlarm(alarm).withAlarm(fri).withAlarm(PrayerAlarm(0, Prayer.FAJR, 1440, after = false))
        val now = at(2026, 11, 16, 9, 0)
        val plan = AlarmPlanner.plan(dubai, s, now)
        assertEquals(s.alarms.mapNotNull { AlarmPlanner.next(dubai, it, now) }.sortedBy { it.at }, plan)
        assertEquals(s.alarms.mapNotNull { AlarmPlanner.next(dubai, it, now) }.associateBy { it.alarm.id }, AlarmPlanner.nextOfEach(dubai, s.alarms, now))
    }

    // ---- An alarm's volume ----

    @Test fun anAlarmHasItsOwnVolumeAtTheEndOfItsEntry() {
        val a = PrayerAlarm(2, Prayer.FAJR, 25, after = false, label = "Wake up", volumePercent = 40)
        val f = a.encode().split(',')
        assertEquals(13, f.size)
        assertEquals("40", f[12])
        assertEquals(a, PrayerAlarm.decode(a.encode()))
        // Entries written before 0.27 ring at full volume, as they did.
        assertEquals(100, PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,,0")!!.volumePercent)
        assertEquals(100, PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,")!!.volumePercent)
        assertEquals(100, PrayerAlarm(1, Prayer.FAJR, 25, false).volumePercent)
        // Held to 5..100; a damaged value is the default.
        assertEquals(PrayerAlarm.MIN_VOLUME, PrayerAlarm(1, Prayer.FAJR, 25, false, volumePercent = 0).normalized().volumePercent)
        assertEquals(100, PrayerAlarm(1, Prayer.FAJR, 25, false, volumePercent = 400).normalized().volumePercent)
        assertEquals(100, PrayerAlarm.decode("1,1,FAJR,B,25,127,PHONE_ALARM,,1,10,,0,x")!!.volumePercent)
        // A reader that stops at the twelve fields of 0.18 reads the same alarm, at its old full volume.
        assertEquals(a.copy(volumePercent = 100), PrayerAlarm.decode(f.take(12).joinToString(",")))
        // Inside the settings, beside the prayers.
        val s = on.withAlarm(a)
        assertEquals(s, AlertSettings.decode(s.encode()))
    }

    @Test fun anAlarmMayRingWithASoundAtRandom() {
        for (id in listOf(SoundIds.RANDOM, SoundIds.RANDOM_SOUND)) {
            val a = PrayerAlarm(1, Prayer.ASR, 10, true, sound = AlarmSound.LIBRARY, customId = id, short = true).normalized()
            assertEquals(AlarmSound.LIBRARY, a.sound)
            assertEquals(id, a.customId)
            assertEquals(a, PrayerAlarm.decode(a.encode()))
        }
    }

    // ---- Alert sounds, whole or short, and at random ----

    @Test fun anAlertSoundIsWholeOrShortAndTheFieldStandsAtTheEnd() {
        val s = on.with(Prayer.ASR, on.alert(Prayer.ASR).copy(mode = AlertMode.SOUND, soundId = "fx.sparrow", shortSound = true))
        val back = AlertSettings.decode(s.encode())
        assertEquals(s, back)
        assertTrue(back.alert(Prayer.ASR).shortSound)
        val asr = s.encode().split(';').first { it.startsWith("ASR=") }.substringAfter('=').split(',')
        // The six fields every version reads, days, before, after (0.16), the rise (0.26, none: 0), then short.
        assertEquals(11, asr.size)
        assertEquals("SOUND", asr[1]); assertEquals("127", asr[6]); assertEquals("0", asr[9]); assertEquals("1", asr[10])
        // A prayer with none of the new choices keeps its six-field line; one with a rise only, its ten fields (0.26).
        assertEquals(6, s.encode().split(';').first { it.startsWith("DHUHR=") }.substringAfter('=').split(',').size)
        val soft = on.with(Prayer.ISHA, on.alert(Prayer.ISHA).copy(gradualSeconds = 10))
        assertEquals(10, soft.encode().split(';').first { it.startsWith("ISHA=") }.substringAfter('=').split(',').size)
        // A reader that knows ten fields (the watch on 0.26) reads the same alert, playing the sound whole.
        val old = AlertSettings.decode(s.encode().split(';').joinToString(";") { f ->
            if (Prayer.entries.any { f.startsWith(it.name + "=") }) f.split(',').take(10).joinToString(",") else f })
        assertEquals(s.alert(Prayer.ASR).copy(shortSound = false), old.alert(Prayer.ASR))
        // Short means something only for an alert sound: not for the Adhan (its opening is a mode of its own).
        assertFalse(on.alert(Prayer.FAJR).copy(shortSound = true).normalized(Prayer.FAJR).shortSound)
    }

    @Test fun randomAlertSoundsTakeTurnsFairly() {
        assertTrue(SoundIds.isValid(SoundIds.RANDOM_SOUND))
        assertTrue(SoundIds.isRandom(SoundIds.RANDOM_SOUND) && SoundIds.isRandom(SoundIds.RANDOM) && !SoundIds.isRandom("fx.handbell"))
        val pool = listOf("fx.a", "fx.b", "fx.c", "fx.d")
        val start = LocalDate.of(2026, 11, 28)
        // The prayers one after another (the day's six, then the next day's): every sound once before any plays again,
        // and never the same twice running, also where one round ends and the next begins.
        fun fair(picks: List<String>) {
            assertTrue(picks.zipWithNext().none { (x, y) -> x == y }, "never twice running")
            // (Rounds are counted from the rotation's own start: find it by trying each offset.)
            assertTrue((0 until pool.size).any { off -> picks.drop(off).chunked(pool.size).filter { it.size == pool.size }.all { it.toSet() == pool.toSet() } }, "fair rounds")
        }
        fair((0 until 20L).flatMap { d -> Prayer.entries.map { p -> RandomAdhan.pickSound(pool, p, start.plusDays(d))!! } })
        // An alarm's days one after another, likewise.
        fair((0 until 40L).map { d -> RandomAdhan.pickSound(pool, null, start.plusDays(d), slot = 3)!! })
        // The same answer each time it is asked (the phone and the watch agree without talking).
        assertEquals(RandomAdhan.pickSound(pool, Prayer.ASR, start), RandomAdhan.pickSound(pool.reversed(), Prayer.ASR, start))
        assertNull(RandomAdhan.pickSound(emptyList(), Prayer.ASR, start))
        // A prayer set to it keeps it through a round trip.
        val s = on.with(Prayer.MAGHRIB, on.alert(Prayer.MAGHRIB).copy(mode = AlertMode.SOUND, soundId = SoundIds.RANDOM_SOUND))
        assertEquals(SoundIds.RANDOM_SOUND, AlertSettings.decode(s.encode()).alert(Prayer.MAGHRIB).soundId)
    }

    // ---- The bell ----

    @Test fun theBellGoesRoundSoundNotificationSilent() {
        var s = on
        assertEquals(Bell.SOUND, s.bell(Prayer.DHUHR))
        val chosen = s.alert(Prayer.DHUHR)
        s = s.bellNext(Prayer.DHUHR); assertEquals(Bell.NOTIFICATION, s.bell(Prayer.DHUHR)); assertEquals(AlertMode.NOTIFICATION, s.alert(Prayer.DHUHR).mode)
        // (What it remembers survives being stored, mid-way round.)
        s = AlertSettings.decode(s.encode())
        s = s.bellNext(Prayer.DHUHR); assertEquals(Bell.SILENT, s.bell(Prayer.DHUHR)); assertEquals(AlertMode.SILENT, s.alert(Prayer.DHUHR).mode)
        s = AlertSettings.decode(s.encode())
        s = s.bellNext(Prayer.DHUHR); assertEquals(Bell.SOUND, s.bell(Prayer.DHUHR))
        assertEquals(chosen, s.alert(Prayer.DHUHR), "the very sound that was chosen comes back")
        // Nothing else changed.
        Prayer.entries.filter { it != Prayer.DHUHR }.forEach { assertEquals(on.alert(it), s.alert(it)) }
    }

    @Test fun theBellBringsBackEachKindOfSound() {
        val kinds = listOf(
            on.alert(Prayer.ASR).copy(mode = AlertMode.ADHAN_SHORT, soundId = "adhan.madinah", volumePercent = 40),
            on.alert(Prayer.ASR).copy(mode = AlertMode.SOUND, soundId = "fx.wren", shortSound = true),
            on.alert(Prayer.ASR).copy(mode = AlertMode.SOUND, soundId = SoundIds.RANDOM_SOUND),
            on.alert(Prayer.ASR).copy(mode = AlertMode.CUSTOM, soundId = "custom.abc123"),
            on.alert(Prayer.ASR).copy(mode = AlertMode.ADHAN, soundId = SoundIds.RANDOM, days = 0b0011111),
        )
        for (k in kinds) {
            var s = on.with(Prayer.ASR, k)
            repeat(3) { s = AlertSettings.decode(s.bellNext(Prayer.ASR).encode()) }
            assertEquals(k.normalized(Prayer.ASR), s.alert(Prayer.ASR), "after a full round: $k")
        }
        // Fajr on its default, Makkah's Fajr Adhan (0.27; Dubai's until 0.26), comes back to it.
        var f = on
        repeat(3) { f = f.bellNext(Prayer.FAJR) }
        assertEquals(on.alert(Prayer.FAJR), f.alert(Prayer.FAJR))
        // A prayer that was set to a notification in its own page: Silent, then the prayer's Adhan, then Notification.
        val isha = on.with(Prayer.ISHA, on.alert(Prayer.ISHA).copy(mode = AlertMode.NOTIFICATION, soundId = null))
        val i1 = isha.bellNext(Prayer.ISHA); assertEquals(Bell.SILENT, i1.bell(Prayer.ISHA))
        val i2 = i1.bellNext(Prayer.ISHA); assertEquals(AlertMode.ADHAN, i2.alert(Prayer.ISHA).mode); assertEquals(SoundIds.DEFAULT_ADHAN, i2.alert(Prayer.ISHA).soundId)
        // Sunrise never gets the Adhan: its sound is an alert sound.
        val sun = on.with(Prayer.SHURUQ, on.alert(Prayer.SHURUQ).copy(enabled = true, mode = AlertMode.SILENT))
        val s1 = sun.bellNext(Prayer.SHURUQ)
        assertEquals(AlertMode.SOUND, s1.alert(Prayer.SHURUQ).mode)
        assertEquals(SoundIds.DEFAULT_SOUND, s1.alert(Prayer.SHURUQ).soundId)
    }

    @Test fun theBellTurnsOnAPrayerThatIsOff() {
        // Sunrise is off by default, on a notification: one touch turns it on as it was set.
        val s = on.bellNext(Prayer.SHURUQ)
        assertTrue(s.alert(Prayer.SHURUQ).enabled)
        assertEquals(Bell.NOTIFICATION, s.bell(Prayer.SHURUQ))
        assertEquals(Bell.OFF, on.bell(Prayer.SHURUQ))
        // With every alert off: the alerts go on, for that prayer alone (as its switch does).
        val off = AlertSettings(enabled = false)
        val one = off.bellNext(Prayer.ASR)
        assertTrue(one.enabled)
        assertEquals(listOf(Prayer.ASR), Prayer.entries.filter { one.alert(it).enabled })
        assertEquals(off.alert(Prayer.ASR).mode, one.alert(Prayer.ASR).mode)
    }

    @Test fun whatTheBellRemembersIsWrittenOnlyWhileItIsNeeded() {
        val n = on.bellNext(Prayer.MAGHRIB)
        val line = n.encode().split(';').first { it.startsWith("MAGHRIB=") }.substringAfter('=').split(',')
        assertEquals(12, line.size)
        assertEquals("NOTIFICATION", line[1]); assertEquals("ADHAN", line[11])
        // A reader of ten fields: a notification, as it is.
        val old = AlertSettings.decode(n.encode().split(';').joinToString(";") { f ->
            if (Prayer.entries.any { f.startsWith(it.name + "=") }) f.split(',').take(10).joinToString(",") else f })
        assertEquals(AlertMode.NOTIFICATION, old.alert(Prayer.MAGHRIB).mode)
        // Back on its sound, the line is six fields again.
        val back = n.bellNext(Prayer.MAGHRIB).bellNext(Prayer.MAGHRIB)
        assertEquals(6, back.encode().split(';').first { it.startsWith("MAGHRIB=") }.substringAfter('=').split(',').size)
        // A remembered sound is dropped when the prayer plays a sound again by any other way.
        assertNull(n.alert(Prayer.MAGHRIB).copy(mode = AlertMode.ADHAN).normalized(Prayer.MAGHRIB).soundMode)
    }

    // ---- Stop after ----

    @Test fun stopAfterTakesAnyValueUpToTenMinutes() {
        for (sec in listOf(0, 5, 45, 75, 150, 599, 600)) {
            val s = on.with(Prayer.ASR, on.alert(Prayer.ASR).copy(maxSeconds = sec))
            assertEquals(sec, AlertSettings.decode(s.encode()).alert(Prayer.ASR).maxSeconds)
        }
        assertEquals(PrayerAlert.MAX_STOP_SECONDS, on.alert(Prayer.ASR).copy(maxSeconds = 9999).normalized(Prayer.ASR).maxSeconds)
    }
}
