package com.noor.wear

import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.alerts.SoundNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (Polish hunt, 16 December 2026) The watch's alert names the sound it plays in the language chosen on the phone (the
 * watch's own library, the watch's own resources: the line its alert notification writes, [SoundNames.label]). The
 * library names its sounds in English and Arabic only; until now an Urdu watch said "Dubai (مختصر)". In each of the
 * eleven languages, for every sound of the watch's library, whole and short:
 * - the names the owner would read, written out here (Dubai, Makkah and the digital alarm in all eleven);
 * - in Arabic and Urdu no Latin letter; in English and Arabic exactly the library's name;
 * - no sound effect left in the library's English in the nine other languages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WatchSoundNamesTest {
    private val latin = Regex("[A-Za-z]")

    /** Dubai, Makkah, the digital alarm. */
    private val expected = mapOf(
        "en" to listOf("Dubai", "Makkah", "Digital alarm"),
        "ar" to listOf("دبي", "مكة", "منبّه رقمي"),
        "bn" to listOf("দুবাই", "মক্কা", "ডিজিটাল অ্যালার্ম"),
        "de" to listOf("Dubai", "Mekka", "Digitaler Wecker"),
        "es" to listOf("Dubái", "La Meca", "Alarma digital"),
        "fr" to listOf("Dubaï", "La Mecque", "Alarme numérique"),
        "in" to listOf("Dubai", "Makkah", "Alarm digital"),
        "ms" to listOf("Dubai", "Makkah", "Penggera digital"),
        "ru" to listOf("Дубай", "Мекка", "Цифровой будильник"),
        "tr" to listOf("Dubai", "Mekke", "Dijital alarm"),
        "ur" to listOf("دبئی", "مکہ", "ڈیجیٹل الارم"),
    )

    @Test fun theWatchNamesTheSoundInTheChosenLanguage() {
        val app = RuntimeEnvironment.getApplication()
        val lib = SoundLibrary.get(app)
        assertTrue("the watch has its library", lib.entries.size >= 10)
        assertEquals("all eleven languages", 11, expected.size)
        for ((tag, want) in expected) {
            val config = TestConfigs.dubai(language = tag)
            fun name(id: String) = SoundNames.label(app, config, lib.byId(id)!!, short = false)
            assertEquals("$tag: Dubai", want[0], name("adhan.dubai"))
            assertEquals("$tag: Dubai (Fajr)", want[0], name("adhan.dubai_fajr"))
            assertEquals("$tag: Makkah", want[1], name("adhan.makkah"))
            assertEquals("$tag: the digital alarm", want[2], name("fx.digital_alarm"))
            for (e in lib.entries) {
                assertNotNull("${e.id} has a name in the eleven languages", SoundNames.resOf(e.id))
                for (short in listOf(false, true)) {
                    val line = SoundNames.label(app, config, e, short)
                    val what = "$tag: ${e.id}${if (short) " short" else ""}: \"$line\""
                    if (tag == "ar" || tag == "ur") assertFalse("$what: Latin letters", latin.containsMatchIn(line))
                    val plain = SoundNames.label(app, config, e, false)
                    if (tag == "en") assertEquals(what, e.titleEn, plain)
                    if (tag == "ar") assertEquals(what, e.titleAr, plain)
                    if (tag != "en" && e.kind == SoundKind.ALT) assertFalse("$what: the library's English", plain == e.titleEn)
                    if (short) assertTrue("$what: the name, then \"short\"", line.startsWith(plain) && line.length > plain.length)
                }
            }
        }
        assertEquals("دبئی (مختصر)", SoundNames.label(app, TestConfigs.dubai(language = "ur"), lib.byId("adhan.dubai")!!, short = true))
    }
}
