package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * (25 December 2026) On a very short screen the next prayer's name, with its time under it, stands beside the countdown,
 * at the line's start. When the head goes on to a prayer with a longer or a shorter name, neither name moves sideways:
 * the one that goes stays where it stood, the one that comes is where it stays. English and Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h560dp-xxhdpi")
class NextPrayerBesideTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theNamesStayAtTheLinesStart() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        fun at(hour: Int, minute: Int, second: Int = 0) = ZonedDateTime.of(2026, 12, 25, hour, minute, second, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.settings = RenderHarness.DUBAI; h.clock = at(15, 47, 59)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.ambient = true
        rule.mainClock.autoAdvance = false
        h.start()
        fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }

        val wrong = ArrayList<String>()
        for (arabic in listOf(false, true)) {
            val names = if (arabic) listOf("\u0627\u0644\u0639\u0635\u0631", "\u0627\u0644\u0645\u063A\u0631\u0628", "\u0627\u0644\u0641\u062C\u0631") else listOf("Asr", "Maghrib", "Fajr")
            /** Where each prayer's name starts (px): its left edge, in Arabic its right one. */
            fun starts() = rule.onAllNodes(isHeading(), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
                val said = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: return@mapNotNull null
                names.firstOrNull { said.endsWith(it) }?.let { it to n.boundsInRoot.run { if (arabic) right else left } }
            }.toMap()
            h.arabic = arabic
            // From a short name to a long one (the end of Asr's half hour), and from a long one to a short (of Isha's).
            for ((from, to) in listOf(at(15, 47, 59) to at(15, 48), at(19, 28, 59) to at(19, 29))) {
                h.clock = from; settle()
                val a = starts()
                h.clock = to
                val seen = (1..30).map { rule.mainClock.advanceTimeByFrame(); starts() }
                settle()
                val b = starts()
                println("arabic=$arabic $a -> $b")
                if (from == at(15, 47, 59)) assertEquals("the names", listOf(names[0], names[1]), (a.keys + b.keys).toList())
                val rest = a + b
                seen.forEachIndexed { i, s -> s.forEach { (n, x) -> if (abs(x - rest.getValue(n)) > 1f) wrong += "arabic=$arabic, picture ${i + 1}: $n at ${x.toInt()}, stands at ${rest.getValue(n).toInt()}" } }
            }
        }
        assertEquals(wrong.take(8).joinToString("\n"), 0, wrong.size)
    }
}
