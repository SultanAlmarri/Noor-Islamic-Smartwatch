package com.noor.wear

import android.view.View
import com.noor.prayer.LocalSetup
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.wear.ui.languageChoices
import com.noor.wear.ui.nextOf
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * 0.34 step D (docs/LANGUAGES_PLAN.md 2.13): what the watch asks of its language, other than text (which
 * `WearTextTextFormatTest` compares), is answered as 0.33 answered it: the resources' language ([localizedFor] against
 * 0.33's, frozen in [localizedFor033]), the watch's own settings (the language choice now a list driven by [Langs],
 * the digits choice by the language's digits), and their names. One method: Robolectric starts a process per class.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class Lang034WearTest {
    @Test fun theWatchAsksItsLanguageAs033Did() {
        val app = RuntimeEnvironment.getApplication()
        var compared = 0
        // The resources' language and direction, for every tag a configuration can now hold, with the watch in several
        // languages. 0.33 read a tag it did not know as "" (its decoder), so a later tag is compared with "".
        for (device in listOf("en", "ar", "fr", "fa")) {
            val ctx = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).also { it.setLocale(Locale.forLanguageTag(device)) })
            for (tag in listOf("", "en", "ar", "tr", "in", "ur", "bn", "fa", "de")) for (digits in listOf(false, true)) {
                val config = TestConfigs.dubai(tag, digits)
                val as033 = if (tag in setOf("", "en", "ar")) tag else ""
                val old = ctx.localizedFor033(TestConfigs.dubai(as033, digits))
                val new = ctx.localizedFor(config)
                assertEquals("$device $tag", old.resources.configuration.locales[0], new.resources.configuration.locales[0])
                assertEquals("$device $tag", old.resources.configuration.layoutDirection, new.resources.configuration.layoutDirection)
                assertEquals("$device $tag", old.getString(R.string.next), new.getString(R.string.next))
                assertEquals("$device $tag", old.getString(R.string.tile_all_times), new.getString(R.string.tile_all_times))
                // And the text's own language agrees with the resources' direction.
                val t = WearText(config, Locale.forLanguageTag(device))
                assertEquals("$device $tag", new.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL, t.lang.rtl)
                compared += 5
            }
        }
        // The language chip: "" -> "en" -> "ar" -> "", anything else -> "" (0.33's), now from the list of languages.
        assertEquals(listOf("", "en", "ar"), languageChoices)
        for (l in listOf("", "en", "ar", "tr", "xx", "AR", "en-US")) { assertEquals(l, Settings033.nextLanguage(l), nextOf(languageChoices, l)); compared++ }
        // Its names: each language by its own name, as the resources wrote them ("English", "العربية", in both languages).
        for (ui in listOf("en", "ar")) {
            val r = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).also { it.setLocale(Locale.forLanguageTag(ui)) })
            assertEquals(r.getString(R.string.display_en), Langs.EN.autonym)
            assertEquals(r.getString(R.string.display_ar), Langs.AR.autonym)
            assertEquals(r.getString(R.string.display_digits_western), Digits.WESTERN.write("123"))
            assertEquals(r.getString(R.string.display_digits_arabic), Digits.ARABIC_INDIC.write("123"))
            compared += 4
        }
        // The digits chip: Western <-> Arabic-Indic (0.33's `arabicDigits = !arabicDigits`), in English and Arabic alike.
        for (language in listOf("", "en", "ar")) for (device in listOf("en", "ar")) for (arabicDigits in listOf(false, true)) {
            val setup = LocalSetup(language = language, arabicDigits = arabicDigits)
            val t = WearText(TestConfigs.dubai(language, arabicDigits), Locale.forLanguageTag(device))
            val next = setup.withDigits(nextOf(t.lang.digitChoices, setup.digits))
            assertEquals(setup.copy(arabicDigits = !arabicDigits), next)
            compared++
        }
        println("Lang034WearTest: $compared cases compared with 0.33")
    }
}
