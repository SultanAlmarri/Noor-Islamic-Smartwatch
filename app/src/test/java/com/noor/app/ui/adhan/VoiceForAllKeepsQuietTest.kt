package com.noor.app.ui.adhan

import com.noor.app.NoorApplication
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.Bell
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * (26 December 2026, found by someone who used Minhad for the first time) Fajr was silenced by its bell on Today; then another
 * voice was chosen for every prayer, and Fajr called the Adhan again, unasked. A voice for every prayer changes the voice,
 * never whether a prayer is heard. One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceForAllKeepsQuietTest {
    @Test fun aVoiceForEveryPrayerWakesNobodyWhoSilencedOne() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        val vm = AdhanViewModel(app)
        fun now(): AlertSettings = runBlocking { repo.current() }.alerts
        fun save(a: AlertSettings) = runBlocking { repo.updateAlerts { a } }
        fun choose(c: Plays): AlertSettings {
            val before = now(); vm.choose(null, c)
            for (i in 0 until 200) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (now() != before) break; Thread.sleep(10) }
            return now()
        }
        val dubai = Plays.Adhan("adhan.dubai", opening = false)
        val five = FIVE_PRAYERS.fold(now().copy(enabled = true)) { x, p -> x.with(p, x.alert(p).copy(enabled = true)) }
        assertEquals("all five are heard", List(5) { Bell.SOUND }, FIVE_PRAYERS.map { five.bell(it) })

        // Fajr's bell touched twice: silent. Isha's once: a notification. Then the voice for every prayer.
        save(five.bellNext(Prayer.FAJR).bellNext(Prayer.FAJR).bellNext(Prayer.ISHA))
        val after = choose(dubai)
        assertEquals("Dhuhr has the new voice", dubai, playsOf(Prayer.DHUHR, after.alert(Prayer.DHUHR), vm.library, emptyList()))
        assertEquals("what each prayer does", listOf(Bell.SILENT, Bell.SOUND, Bell.SOUND, Bell.SOUND, Bell.NOTIFICATION), FIVE_PRAYERS.map { after.bell(it) })
        // Asked for by its bell, Fajr's sound comes back with the new voice (its Fajr Adhan), and so does Isha's.
        assertEquals("Fajr's voice", AlertMode.ADHAN to "adhan.dubai_fajr", after.bellNext(Prayer.FAJR).alert(Prayer.FAJR).let { it.mode to it.soundId })
        assertEquals("Isha's voice", AlertMode.ADHAN to "adhan.dubai", after.bellNext(Prayer.ISHA).bellNext(Prayer.ISHA).alert(Prayer.ISHA).let { it.mode to it.soundId })
        // The page says the voice that was chosen, not "Mixed".
        assertEquals("what the page shows for every prayer", dubai, heardPlays(after, vm.library, emptyList()))

        // With none of the five heard, the sound chosen for them is the sound they are to have.
        save(five.withEach(FIVE_PRAYERS) { _, a -> a.copy(mode = AlertMode.NOTIFICATION) })
        assertEquals("chosen for prayers on a notification", List(5) { Bell.SOUND }, choose(dubai).let { a -> FIVE_PRAYERS.map { a.bell(it) } })
        // And a notification for every prayer is one for every prayer.
        assertEquals("a notification for all", List(5) { Bell.NOTIFICATION }, choose(Plays.Notification).let { a -> FIVE_PRAYERS.map { a.bell(it) } })
    }
}
