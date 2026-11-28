package com.noor.prayer

import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.SoundIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.26 replaced the five sound effects of 0.18 with short alert sounds; 0.27 replaced those with five alert sounds that
 * each have a full and a short version. Settings stored with any old id (on the phone, or sent to the watch) keep
 * working: each old id reads, in one step, as the 0.27 sound that took its place.
 */
class SoundIdsTest {
    private val of018 = listOf("fx.birds", "fx.rooster", "fx.waves", "fx.rain", "fx.stream")
    private val of026 = listOf("fx.chickadee", "fx.pip_pip", "fx.solitaire", "fx.beeps", "fx.alarm_clock")
    private val of027 = setOf("fx.sparrow", "fx.wren", "fx.chime", "fx.handbell", "fx.digital_alarm")

    @Test fun everyOldSoundHasAReplacementInOneStep() {
        assertEquals((of018 + of026).toSet(), SoundIds.RENAMED.keys)
        // Ten old sounds onto the five of 0.27: each 0.27 sound takes one of 0.26's and one of 0.18's.
        assertEquals(of027, SoundIds.RENAMED.values.toSet())
        assertEquals(of027, of026.map { SoundIds.RENAMED.getValue(it) }.toSet())
        assertEquals(of027, of018.map { SoundIds.RENAMED.getValue(it) }.toSet())
        for ((from, to) in SoundIds.RENAMED) {
            assertTrue(SoundIds.isValid(to) && to.startsWith("fx."), to)
            assertFalse(to in SoundIds.RENAMED.keys, "$from → $to is itself renamed")
            assertEquals(to, SoundIds.current(from))
        }
        // 0.26 mapped each 0.18 sound to a 0.26 sound; that sound's 0.27 replacement is the 0.18 sound's now.
        val in026 = mapOf("fx.birds" to "fx.chickadee", "fx.rooster" to "fx.pip_pip", "fx.stream" to "fx.alarm_clock",
            "fx.waves" to "fx.solitaire", "fx.rain" to "fx.beeps")
        for ((old, mid) in in026) assertEquals(SoundIds.current(mid), SoundIds.current(old), old)
        // The default sound is the owner's "chirp chirp" bird; other ids pass through unchanged.
        assertEquals("fx.sparrow", SoundIds.DEFAULT_SOUND)
        assertTrue(SoundIds.DEFAULT_SOUND in of027)
        assertEquals("fx.sparrow", SoundIds.current("fx.chickadee"))
        assertEquals("fx.sparrow", SoundIds.current("fx.birds"))
        for (id in listOf("adhan.makkah", "custom.a1", SoundIds.RANDOM) + of027) assertEquals(id, SoundIds.current(id))
        assertNull(SoundIds.current(null))
    }

    @Test fun storedSettingsWithOldIdsReadAsTheNewSounds() {
        // As 0.25 wrote them: Shuruq with the rooster, a favourite list holding the birds, an alarm with the rain.
        val s = AlertSettings.decode("v=1;on=1;SHURUQ=1,SOUND,fx.rooster,80,1,60;fav=adhan.makkah,fx.birds;" +
            "alarms=1,1,ASR,A,5,127,LIBRARY,fx.rain,1,10,,1")
        assertEquals("fx.wren", s.alert(Prayer.SHURUQ).soundId)
        assertEquals(AlertMode.SOUND, s.alert(Prayer.SHURUQ).mode)
        assertEquals(listOf("adhan.makkah", "fx.sparrow"), s.favourites)
        assertEquals(AlarmSound.LIBRARY, s.alarms.single().sound)
        assertEquals("fx.handbell", s.alarms.single().customId)
        // As 0.26 wrote them: Maghrib with the whistle, favourites with the chickadee, an alarm with the alarm clock.
        val t = AlertSettings.decode("v=1;on=1;MAGHRIB=1,SOUND,fx.solitaire,80,1,60;fav=fx.chickadee,fx.wren;" +
            "alarms=1,1,ASR,A,5,127,LIBRARY,fx.alarm_clock,1,10,,1")
        assertEquals("fx.chime", t.alert(Prayer.MAGHRIB).soundId)
        assertEquals(listOf("fx.sparrow", "fx.wren"), t.favourites)
        assertEquals("fx.digital_alarm", t.alarms.single().customId)
        // Written again, only the new ids are stored.
        for (x in listOf(s, t)) {
            assertTrue((of018 + of026).none { it in x.encode() }, x.encode())
            assertEquals(x, AlertSettings.decode(x.encode()))
        }
    }
}
