package com.noor.alerts

import android.content.res.Configuration
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlert
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.util.Locale

/**
 * (Polish hunt, 16 December 2026) The alert's notification names the sound it plays in the user's language, on the
 * phone and on the watch (both run this module). The library names its sounds in English and Arabic only, so in the
 * nine other languages the note said "Dubai (مختصر)" in Urdu, "Dubai (court)" in French. For every sound of the real
 * library (the phone's and the watch's library.json), whole and short, as an Adhan or a sound, through
 * AlertDispatcher as an alert plays it, in each of the eleven languages:
 * - the sound's line is its name in that language ([SoundNames], noor_sound_*), "(short)" in that language after it;
 * - in English and Arabic exactly the library's name; in Arabic and Urdu no Latin letter;
 * - in the nine others never the library's English unless the language writes it so (Dubai in German...).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlertSoundNamesTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val latin = Regex("[A-Za-z]")
    private val langs = listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")

    @After fun reset() { SimPhone.reset(); SoundLibrary.replaceForTests(null) }

    @Test fun theAlertNamesItsSoundInTheUsersLanguage() {
        val json = listOf("../app/src/main/assets/sounds/library.json", "../wear/src/main/assets/sounds/library.json").map { File(it).readText() }
        assertEquals("the phone and the watch have one library", json[0], json[1])
        val entries = SoundLibrary.parse(json[0])
        assertTrue("the library has its sounds", entries.size >= 10)
        SoundLibrary.replaceForTests(SoundLibrary(entries, { true }, null))
        val date = LocalDate.of(2027, 3, 1)
        val seen = HashMap<String, String>()
        for (tag in langs) {
            val config = SimPhone.DUBAI.copy(language = tag)
            val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
            for (e in entries) {
                val res = SoundNames.resOf(e.id)
                assertNotNull("${e.id} has a name in the eleven languages", res)
                val prayer = if (e.fajr) Prayer.FAJR else Prayer.ASR
                val at = SimPhone.DUBAI.day(date).instant(prayer)!!
                val modes = if (e.kind == SoundKind.ADHAN) listOfNotNull(AlertMode.ADHAN.takeIf { e.file != null }, AlertMode.ADHAN_SHORT.takeIf { e.shortFile != null })
                    else listOf(AlertMode.SOUND)
                assertTrue("${e.id} can be played", modes.isNotEmpty())
                for (mode in modes) {
                    AlertLog.clear(app)
                    while (shadowOf(app).nextStartedService != null) { /* drained */ }
                    val s = AlertSettings(enabled = true).with(prayer, PrayerAlert(true, mode, e.id))
                    AlertDispatcher.dispatch(app, config, s, prayer, date, at, s.alert(prayer), test = false, firedAtMs = at.toEpochMilli())
                    val req = PlayRequest.from(shadowOf(app).nextStartedService)
                    val what = "$tag: ${e.id} $mode"
                    assertNotNull("$what plays", req)
                    val line = req!!.detail!!.lines().first()
                    val short = mode == AlertMode.ADHAN_SHORT
                    val name = when (tag) { "en" -> e.titleEn; "ar" -> e.titleAr; else -> ctx.getString(res!!) }
                    assertEquals(what, if (short) ctx.getString(R.string.noor_alert_short_of, name) else name, line)
                    if (tag == "ar" || tag == "ur") assertFalse("$what: Latin letters in \"$line\"", latin.containsMatchIn(line))
                    seen["$tag ${e.id} $short"] = line
                }
            }
            // The library's English stays only where the language writes a place so (Dubai, Makkah in Indonesian...):
            // no sound effect keeps it.
            if (tag != "en") for (e in entries.filter { it.kind == SoundKind.ALT }) {
                assertFalse("$tag: ${e.id} left in the library's English", seen["$tag ${e.id} false"] == e.titleEn)
            }
        }
        // The lines the owner would have seen, now.
        assertEquals("دبئی (مختصر)", seen["ur adhan.dubai true"])
        assertEquals("Dubaï (court)", seen["fr adhan.dubai true"])
        assertEquals("Мекка", seen["ru adhan.makkah false"])
        assertEquals("ডিজিটাল অ্যালার্ম", seen["bn fx.digital_alarm false"])
        assertEquals("Dubai (short)", seen["en adhan.dubai true"])
        assertEquals("دبي (مختصر)", seen["ar adhan.dubai true"])
    }
}
