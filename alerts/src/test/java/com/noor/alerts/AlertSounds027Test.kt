package com.noor.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.alerts.SoundIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * 0.27: what plays for an alert sound chosen short, for Random among the alert sounds, and for an alarm (its sound
 * short, at random). A made-up catalogue in the library's shape: the alert sounds' short versions are being made by
 * another helper; one sound here has a short version, one has none (it plays whole).
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class AlertSounds027Test {
    private val json = """
        {"sounds":[
          {"id":"adhan.makkah","kind":"adhan","title_en":"Makkah","title_ar":"مكة","file":"sounds/adhan_makkah.ogg","seconds":180,
           "short":{"file":"sounds/adhan_makkah_short.ogg","seconds":20}},
          {"id":"adhan.dubai_fajr","kind":"adhan","title_en":"Dubai (Fajr)","title_ar":"دبي (الفجر)","fajr":true,"file":"sounds/adhan_dubai_fajr.ogg","seconds":200},
          {"id":"fx.chickadee","kind":"alt","title_en":"Chickadee","title_ar":"القرقف","file":"sounds/fx_chickadee.ogg","seconds":4.0,
           "short":{"file":"sounds/fx_chickadee_short.ogg","seconds":1.2}},
          {"id":"fx.beeps","kind":"alt","title_en":"Three beeps","title_ar":"ثلاث صفّارات","file":"sounds/fx_beeps.ogg","seconds":3.0}
        ]}
    """.trimIndent()
    private val lib = SoundLibrary(SoundLibrary.parse(json), { true }, null)
    private val sound = PrayerAlert(true, AlertMode.SOUND, "fx.chickadee")

    @Test fun anAlertSoundPlaysShortWhenChosenSoAndWholeOtherwise() {
        val short = lib.resolve(Prayer.ASR, sound.copy(shortSound = true), null)!!
        assertEquals(SoundSource.Asset("sounds/fx_chickadee_short.ogg"), short.source)
        assertTrue(short.short)
        assertEquals(SoundSource.Asset("sounds/fx_chickadee.ogg"), lib.resolve(Prayer.ASR, sound, null)!!.source)
        // A sound without a short version plays whole, and says nothing is missing.
        val beeps = lib.resolve(Prayer.ASR, sound.copy(soundId = "fx.beeps", shortSound = true), null)!!
        assertEquals(SoundSource.Asset("sounds/fx_beeps.ogg"), beeps.source)
        assertFalse(beeps.short)
        assertEquals(null, beeps.substitution)
        // On a device that has only the short file, the short one plays even when the whole was chosen.
        val onlyShort = SoundLibrary(SoundLibrary.parse(json), { it.endsWith("_short.ogg") }, null)
        assertEquals(SoundSource.Asset("sounds/fx_chickadee_short.ogg"), onlyShort.resolve(Prayer.ASR, sound, null)!!.source)
    }

    @Test fun randomPlaysOneOfTheAlertSoundsTheSameEachTimeItIsAsked() {
        val date = LocalDate.of(2026, 11, 28)
        // (The prayers one after another take turns.)
        val picked = (0 until 3L).flatMap { d -> Prayer.entries.map { lib.randomSound(it, date.plusDays(d)) } }
        assertTrue(picked.all { it in setOf("fx.chickadee", "fx.beeps") })
        assertEquals(setOf("fx.chickadee", "fx.beeps"), picked.toSet())
        val r = lib.resolve(Prayer.ASR, sound.copy(soundId = SoundIds.RANDOM_SOUND, shortSound = true), null, date = date)!!
        assertEquals(lib.randomSound(Prayer.ASR, date), r.entry!!.id)
        // Never an Adhan.
        assertTrue(r.entry!!.kind == SoundKind.ALT)
    }

    @Test fun anAlarmRingsWithTheVersionChosen() {
        val date = LocalDate.of(2026, 11, 28)
        val a = PrayerAlarm(3, Prayer.FAJR, 30, after = false, sound = AlarmSound.LIBRARY, customId = "fx.chickadee", short = true)
        assertEquals("sounds/fx_chickadee_short.ogg", AlarmDispatcher.libraryFile(lib, a, date))
        assertEquals("sounds/fx_chickadee.ogg", AlarmDispatcher.libraryFile(lib, a.copy(short = false), date))
        assertEquals("sounds/fx_beeps.ogg", AlarmDispatcher.libraryFile(lib, a.copy(customId = "fx.beeps"), date))
        assertEquals("sounds/adhan_makkah_short.ogg", AlarmDispatcher.libraryFile(lib, a.copy(customId = "adhan.makkah"), date))
        // Random: an alert sound, or a voice that is not a Fajr recording.
        assertTrue(AlarmDispatcher.libraryFile(lib, a.copy(customId = SoundIds.RANDOM_SOUND), date)!!.startsWith("sounds/fx_"))
        assertEquals("sounds/adhan_makkah_short.ogg", AlarmDispatcher.libraryFile(lib, a.copy(customId = SoundIds.RANDOM), date))
    }
}
