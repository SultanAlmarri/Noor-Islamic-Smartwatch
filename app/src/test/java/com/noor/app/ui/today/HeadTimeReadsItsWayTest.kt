package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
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

/**
 * (26 December 2026) The next prayer's time at the top of Today is read the way its language is, as the day's rows under it: in Arabic and
 * Urdu its figures stand at the right and the م after them, at their left; in English the PM at their right. It was set in a frame
 * of its own from the left, and in Arabic the م stood before the figures. On a usual screen, and on a very short one, where the time has a
 * line of its own.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeadTimeReadsItsWayTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi") fun besideTheName() = readsItsWay()
    @Test @Config(sdk = [34], qualifiers = "w360dp-h560dp-xxhdpi") fun underTheName() = readsItsWay()

    private fun readsItsWay() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.settings = RenderHarness.DUBAI; h.clock = ZonedDateTime.of(2026, 12, 25, 16, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            TodayContent(TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null),
                pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.start()
        val wrong = ArrayList<String>()
        for (lang in listOf("en", "ar", "ur")) {
            h.language = lang; h.arabic = lang == "ar"
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
            // (The one text that is the figures and their word, or two in Urdu: the topmost. The rows write figures and word apart.)
            val head = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
                .filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.let { Regex("[0-9\u0660-\u0669]{1,2}:[0-9\u0660-\u0669]{2}[ \u00A0\u202F]?\\p{L}[\\p{L}\\p{M} \u00A0]*").matches(it.trim()) } == true }
                .minByOrNull { it.boundsInRoot.top }
            if (head == null) { wrong += "$lang: no time at the top"; continue }
            val laid = ArrayList<TextLayoutResult>().also { head.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()
            val text = laid.layoutInput.text.text
            val figure = laid.getBoundingBox(text.indexOfFirst(Char::isDigit)).center.x
            val word = laid.getBoundingBox(text.indexOfFirst(Char::isLetter)).center.x
            println("$lang: \"$text\", figures at $figure, word at $word, top ${head.boundsInRoot.top}")
            if ((word > figure) != (lang == "en")) wrong += "$lang: \"$text\" has its word on the wrong side (figures at $figure, word at $word)"
        }
        assertEquals(emptyList<String>(), wrong)
    }
}
