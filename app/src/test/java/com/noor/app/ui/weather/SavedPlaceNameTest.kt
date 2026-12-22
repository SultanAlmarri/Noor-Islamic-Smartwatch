package com.noor.app.ui.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.app.weather.SavedPlace
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (Bug hunt, 22 December 2026) A place added on the weather page was named in English on every page but Arabic: on an
 * Urdu page "Dubai" in Latin letters (the title over the forecast, the list of places), on a German one "Dubai" where
 * its German name is the same, on a Russian one "Dubai" for «Дубай». Now as the other screens name places: the
 * bundled city's own name in the language, in Urdu else the Arabic name (PlaceNaming.arabicStandsIn), else English.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SavedPlaceNameTest {
    @Test fun anAddedPlaceIsNamedInThePagesLanguage() {
        val app = RuntimeEnvironment.getApplication()
        fun f(lang: com.noor.prayer.text.Lang) = Formatter(lang == Langs.AR, Numerals.WESTERN, TimeFormat.H24, CoreWords.of(app, lang))
        fun name(p: SavedPlace, lang: com.noor.prayer.text.Lang) = p.shownName(f(lang))
        val dubai = SavedPlace("w1", 25.2048, 55.2708, "Asia/Dubai", "Dubai", "دبي", "AE")
        assertEquals("دبئی", name(dubai, Langs.UR))
        assertEquals("Дубай", name(dubai, Langs.RU))
        assertEquals("دبي", name(dubai, Langs.AR))
        assertEquals("Dubai", name(dubai, Langs.EN))
        // A place not bundled: Arabic in Urdu where it has an Arabic name, else its English name.
        val other = SavedPlace("w2", 24.7, 46.6, "Asia/Riyadh", "Diriyah", "الدرعية", "SA")
        assertEquals("الدرعية", name(other, Langs.UR))
        assertEquals("Diriyah", name(other, Langs.DE))
    }
}
