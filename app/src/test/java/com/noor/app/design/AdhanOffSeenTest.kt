package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) With every prayer's alert off the first page showed no bell and no word: the Adhan was missed, and the page had
 * never said why. The next prayer's row says it now, "in 2 h 11 min · (struck-through bell) Adhan off"; where that does not fit, the bell alone, whole, read out
 * by its word and saying it on a touch. After Isha it stands in Isha's row. Pictures in build/design, off_seen_*.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AdhanOffSeenTest(private val size: String, private val large: Float) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private val words = mapOf("en" to "Adhan off", "ar" to "الأذان متوقف", "bn" to "আজান বন্ধ", "de" to "Adhan aus", "es" to "Adhan desactivado", "fr" to "Adhan désactivé",
        "in" to "Azan nonaktif", "ms" to "Azan dimatikan", "ru" to "Азан выключен", "tr" to "Ezan kapalı", "ur" to "اذان بند")

    @Test fun theNextPrayersRowSaysThatTheAdhanIsOff() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val tables = app.container.timetables
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule); h.fontScale = large; val base = h.settings; var opened: Prayer? = null
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            TodayContent(TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null),
                pad, { cache.resolved(s, place, profile, it) }, {}, {}, {}, onOpenPrayer = { opened = it }, onToggleAlert = { _, _ -> })
        }
        h.settings = base.copy(alerts = base.alerts.copy(enabled = false)); h.start()
        fun settle() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        fun said(w: String) = rule.onAllNodes(hasText(w), useUnmergedTree = true).fetchSemanticsNodes()
        fun signs(w: String) = rule.onAllNodes(hasContentDescription(w), useUnmergedTree = true).fetchSemanticsNodes()
        for ((lang, w) in words) {
            h.language = lang; settle(); h.shot("off_seen_${size}_$lang")
            assertEquals("$lang: once, as a word or as the bell alone", 1, said(w).size + signs(w).size)
            for (n in said(w)) {
                val l = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l)
                // (The line's own width: the paragraph is as wide as its room, wider than the word.)
                assertTrue("$lang: the word is whole", l.isNotEmpty() && !l[0].isLineEllipsized(0) && l[0].lineCount == 1 && l[0].getLineRight(0) - l[0].getLineLeft(0) <= l[0].size.width + 1f && l[0].multiParagraph.height <= l[0].size.height + 1f)
            }
        }
        // In the row of the next prayer, beside its "in 2 h 11 min".
        h.language = "en"; settle()
        fun mid(n: androidx.compose.ui.semantics.SemanticsNode) = n.boundsInRoot.center.y
        fun row(name: String) = rule.onAllNodes(hasText(name), useUnmergedTree = true).fetchSemanticsNodes().maxOf { mid(it) }
        fun where() = mid((said("Adhan off") + signs("Adhan off")).single())
        fun nearest() = RenderHarness.PRAYERS_EN.minBy { kotlin.math.abs(row(it) - where()) }
        assertEquals("Maghrib", nearest())
        // The bell alone says its word on a touch, in the row, and opens nothing.
        if (signs("Adhan off").isNotEmpty()) {
            rule.onNode(hasTestTag("adhan_off_sign"), useUnmergedTree = true).performTouchInput { click() }
            rule.mainClock.advanceTimeBy(600); rule.waitForIdle(); h.frame("off_seen_${size}_touched")
            assertEquals(1, said("Adhan off").size); assertEquals(null, opened)
            rule.mainClock.advanceTimeBy(4000); rule.waitForIdle(); assertEquals("gone again", 0, said("Adhan off").size)
        }
        // After Isha, whose next prayer is tomorrow's: Isha's row says it.
        h.clock = RenderHarness.at(21, 0); settle(); h.shot("off_seen_${size}_night"); assertEquals("Isha", nearest())
        h.clock = RenderHarness.DEFAULT_NOW; h.theme = ThemeMode.LIGHT; settle(); h.shot("off_seen_${size}_light")
        // With the alerts on nothing says so.
        h.settings = base.copy(alerts = base.alerts.copy(enabled = true)); settle(); assertEquals(0, said("Adhan off").size + signs("Adhan off").size)
    }
}

@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi") class AdhanOffSeen360Test : AdhanOffSeenTest("360", 1f)
@Config(sdk = [34], qualifiers = "w320dp-h693dp-xhdpi") class AdhanOffSeen320Test : AdhanOffSeenTest("320", 1.3f)
