package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (Polish hunt, 16 December 2026) The home screen (Today, with its tab bar) with the phone's text at 1.3 and 2.0, in
 * English, Arabic and Urdu, on the commonest phone (360 x 780 dp) ([TextFindings]); and whether the day's six times
 * stay above the tab bar. Renders to build/design/largetext_home and the findings to findings.txt there. Software
 * renders, not a device test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class LargeTextHomeDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = "build/design/largetext_home"

    @Test fun largeText() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.realFontScaling = true
        h.start()
        val findings = mutableListOf<String>()
        val names = mapOf("en" to RenderHarness.PRAYERS_EN, "ar" to RenderHarness.PRAYERS_AR, "ur" to listOf("فجر", "ظہر", "عصر", "مغرب", "عشاء"))  // (Shuruq has a long and a short name in Urdu: left out.)
        for (l in listOf("en", "ar", "ur")) for (scale in listOf(1.3f, 2f)) {
            h.language = l; h.arabic = l == "ar"; h.fontScale = scale
            // (As the app: Arabic-Indic digits in Arabic.)
            // (Alerts on, so each row has its bell, as most people's.)
            h.settings = RenderHarness.DUBAI.copy(numerals = if (l == "ar") Numerals.ARABIC_INDIC else Numerals.WESTERN,
                alerts = RenderHarness.DUBAI.alerts.copy(enabled = true))
            val tag = "${l}_${(scale * 100).toInt()}"
            rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
            val root = rule.activity.window.decorView
            TextFindings.save(root, dir, "home_$tag")
            findings += TextFindings.of(rule, "home_$tag", root.width.toFloat())
            runCatching { h.assertPrayersFit(names.getValue(l)) }.exceptionOrNull()?.let { findings += "home_$tag: ${it.message}" }
        }
        File(File(dir).apply { mkdirs() }, "findings.txt").writeText(findings.joinToString("\n"))
        println("Large text on the home screen (${findings.size}):\n" + findings.joinToString("\n"))
        // (Polish hunt, 16 December 2026) At 1.3, a common setting, nothing on the home screen is cut and the day's times
        // stay above the tab bar, in all three languages; at 2.0 no prayer's name or time is cut (the page scrolls).
        val bad = findings.filter { f -> val tag = f.substringBefore(':')
            (tag.endsWith("_130") && ("cut short" in f || "cut off" in f)) || (tag.endsWith("_200") && "cut short" in f) }
        org.junit.Assert.assertTrue("Cut on the home screen:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
