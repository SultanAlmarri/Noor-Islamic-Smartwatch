package com.noor.app.adhan

import android.content.res.Configuration
import com.noor.alerts.SoundLibrary
import com.noor.app.R
import com.noor.app.ui.adhan.SoundTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * (Polish hunt, 16 December 2026) The ringing screen's sound line ("Dubai Adhan") is in the screen's language: in Urdu it
 * read "Dubai کی اذان", Latin letters on an Urdu screen. The library names its sounds in English and Arabic only; the app
 * names them in all eleven languages ([SoundTitles]). For every sound of the library, as the ringing screen finds it
 * (ringSound, by its full or its short recording), and the line the screen writes with it (ring_voice_adhan):
 * - in Arabic and Urdu, no Latin letter;
 * - in every one of the eleven languages, the app's own name (never the library's English in another language), and
 *   in English and Arabic exactly the library's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingSoundNamesTest {
    private val latin = Regex("[A-Za-z]")
    private val langs = listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")

    @Test fun theSoundIsNamedInTheScreensLanguage() {
        val app = RuntimeEnvironment.getApplication()
        val lib = SoundLibrary.get(app)
        assertTrue("the library has its sounds", lib.entries.size >= 10)
        for (tag in langs) {
            val locale = Locale.forLanguageTag(tag)
            val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(locale) })
            val arabic = tag == "ar"
            for (e in lib.entries) {
                assertNotNull("${e.id} has a name in the app's languages", SoundTitles.resOf(e.id))
                for (asset in listOfNotNull(e.file, e.shortFile)) {
                    val s = ringSound(ctx, asset, null, arabic)
                    assertNotNull("$tag: the ringing screen knows $asset", s)
                    val name = s!!.name!!
                    val line = if (s.adhan) ctx.getString(R.string.ring_voice_adhan, name) else name
                    if (tag == "ar" || tag == "ur") assertFalse("$tag: Latin letters in \"$line\" ($asset)", latin.containsMatchIn(line))
                    when (tag) {
                        "en" -> assertEquals("en: ${e.id}", e.titleEn, name)
                        "ar" -> assertEquals("ar: ${e.id}", e.titleAr, name)
                        else -> assertEquals("$tag: ${e.id}", ctx.getString(SoundTitles.resOf(e.id)!!), name)
                    }
                }
            }
        }
        // The Urdu line the owner saw, now: "دبئی کی اذان".
        val ur = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag("ur")) })
        val dubai = ringSound(ur, lib.byId("adhan.dubai")!!.file, null, false)!!
        assertEquals("دبئی کی اذان", ur.getString(R.string.ring_voice_adhan, dubai.name))
    }
}
