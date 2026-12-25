package com.noor.app.weather

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) Some millimetres in an hour the forecast itself gives a small chance are not "Likely from 1:00 PM": the Rain tile and the Rain page say that
 * hour with its chance, "Next chance: 1:00 PM, 20%"; under 10% a dry day stays dry, unless a millimetre or more is forecast. In every language,
 * whole, the hour not over two lines. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SlightRainTest : RainOnThePage() {
    @Test fun anUnlikelyRainIsNotCalledLikely() {
        show(); val wrong = mutableListOf<String>()
        fun rain(tomorrow: Boolean, chance: Float, mm: Float) = WxFixture().apply {
            // (From 1 to 2 PM: an hour's figures are written at its end.)
            val end = if (tomorrow) tomorrow(14) else today(14); set(rainChance, end, 1, chance); set(rain, end, 1, mm) }
        for ((l, words) in listOf("en" to listOf("Next chance: 1:00 PM, 20%", "Next chance: Now, 20%", "None expected today", "Next chance: 1:00 PM, 5%", "Likely 1:00 PM – 2:00 PM"),
            "ar" to listOf("أقرب فرصة: 1:00 م، 20٪", "أقرب فرصة: الآن، 20٪", "لا يُتوقع مطر اليوم", "أقرب فرصة: 1:00 م، 5٪", null))) {
            fun case(name: String, x: WxFixture, h: Int, m: Int, want: String?) {
                if (want == null) return
                lang = l; reading = x.reading(x.today(h, m))
                val said = texts { want in it }.map { it.first }
                println("$l, $name: $said"); if (said.size < 2) wrong += "$l, $name: \"$want\" stands ${said.size} times, not on the tile and the page"
            }
            case("20%, half a millimetre, from 1 PM", rain(false, 20f, 0.5f), 9, 10, words[0])
            case("the same while its hour runs", rain(false, 20f, 0.5f), 13, 20, words[1])
            case("5%, 0.3 mm", rain(false, 5f, 0.3f), 9, 10, words[2])
            case("5%, 2 mm", rain(false, 5f, 2f), 9, 10, words[3])
            case("40%", rain(false, 40f, 0.5f), 9, 10, words[4])
        }
        // Tomorrow's hour has its day with it: the longest these words get.
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val x = rain(true, 20f, 0.5f); lang = l; reading = x.reading(x.today(16, 10)); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            val hour = shown.time(x.tomorrow(13), x.zone).replace('\u00A0', ' '); val chance = shown.f.percent(20).replace('\u00A0', ' ')
            val said = texts(hour) { hour in it && chance in it }; println("$l, tomorrow: $said")
            if (said.size != 2) wrong += "$l: $said, not on the tile and the page"
            if (said.any { !it.second }) wrong += "$l: cut off, or the hour over two lines: ${said.first().first}"
            if ((l == "ar" || l == "ur") && said.any { s -> s.first.any { it in 'a'..'z' || it in 'A'..'Z' } }) wrong += "$l: Latin letters: ${said.first().first}"
        }
        assertEquals("rain that is not likely", emptyList<String>(), wrong)
    }
}
