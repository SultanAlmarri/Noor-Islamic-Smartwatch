package com.noor.app.ui.adhan

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.design.RenderHarness
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.uiWords
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PrayerAlarm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import kotlin.math.abs

/**
 * (Journeys, 25 December 2026) The alarm editor and the Adhan tab on screens 320, 360 and 411 dp wide (a phone at Android's
 * largest display size is 320), with text at 1.0 and 1.3, in all 11 languages. Seen on the emulator at 320 dp: "min" and
 * "before" cut on the editor's wheels, Saturday squeezed to half its circle, "PM" broken into "P" and "M" on the Adhan
 * tab's card, and "Shuruq6:58 A" in its rows. Nothing is cut, no word is broken, a name and its time stand apart, and
 * the seven days are alike, 48 dp high to touch. One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1500dp-xhdpi")
class NarrowScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private enum class Page { EDITOR, WHEELS, ADHAN }
    private val wrong = mutableListOf<String>()

    @Test fun nothingIsCutOnANarrowScreen() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.updateAlerts { it.copy(enabled = true) } }
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        var width = 411; var page = Page.EDITOR
        val turn = androidx.compose.runtime.mutableIntStateOf(0)
        h.screen = { pad ->
            key(turn.intValue) {
                Box(Modifier.width(width.dp).testTag("phone")) {
                    when (page) {
                        Page.EDITOR -> AlarmScreen(pad, 0, {})
                        // Every prayer's name chosen in its turn, before and after, with two digits on both number wheels.
                        Page.WHEELS -> {
                            val f = Formatter(isArabicUi(), Numerals.WESTERN, TimeFormat.H12, uiWords())
                            Column(Modifier.padding(horizontal = 28.dp)) {
                                for (p in Prayer.entries) AlarmWheels(PrayerAlarm(1, p, 60, after = p.ordinal % 2 == 0), 23, 48, f, {}, {}, {}, {})
                            }
                        }
                        Page.ADHAN -> AdhanScreen(pad, {}, {}, {}, only = 0)
                    }
                }
            }
        }
        h.start()
        var cards = 0
        for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f)) for (w in listOf(320, 360, 411)) for (p in Page.entries) {
            width = w; page = p; h.language = l; h.fontScale = scale; turn.intValue++
            repeat(4) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
            rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            val name = "$l ${(scale * 100).toInt()} $w ${p.name.lowercase()}"
            if (w == 320) h.shot("narrow_${p.name.lowercase()}_${l}_${(scale * 100).toInt()}")
            look(name)
            if (p == Page.EDITOR) days(name)
            if (p == Page.ADHAN) cards += rows(name)
        }
        assertTrue("the prayers' times were never on the Adhan tab: nothing was checked", cards > 0)
        assertEquals("cut, broken or touching on a narrow screen (${wrong.size}):\n" + wrong.take(60).joinToString("\n"), 0, wrong.size)
    }

    private fun texts() = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().filter { !it.boundsInRoot.isEmpty }

    private fun look(name: String) {
        val density = rule.density.density
        val phone = rule.onNodeWithTag("phone").fetchSemanticsNode().boundsInRoot
        for (n in texts()) {
            val t = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
            val laid = mutableListOf<TextLayoutResult>()
            rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
            val r = laid.firstOrNull() ?: continue
            val s = r.layoutInput.text.text
            if ((0 until r.lineCount).any { r.isLineEllipsized(it) } || r.multiParagraph.didExceedMaxLines) wrong += "$name: cut: \"$t\""
            // (One line wider than its place: its end is not drawn. Told in dp, rounding aside.)
            else if (r.lineCount == 1 && r.multiParagraph.intrinsics.maxIntrinsicWidth > r.size.width + 0.6f * density)
                wrong += "$name: cut at its end: \"$t\" (${(r.multiParagraph.intrinsics.maxIntrinsicWidth / density).toInt()} dp in ${(r.size.width / density).toInt()})"
            if ((0 until r.lineCount - 1).any { i -> r.getLineEnd(i).let { e -> e in 1 until s.length && !s[e - 1].isWhitespace() && s[e - 1] != '\u200B' && s[e - 1] != '–' && s[e - 1] != '/' || e in 1 until s.length && s[e - 1] == NBSP } })
                wrong += "$name: broken inside a word: \"$t\""
            val x = n.positionInRoot.x
            if (x < phone.left - 1f && x + n.size.width > phone.left + 1f || x + n.size.width > phone.right + 1f && x < phone.right - 1f) wrong += "$name: past the screen's edge: \"$t\""
        }
    }

    /** The seven days: as wide as each other, 48 dp high, their letters inside them. */
    private fun days(name: String) {
        val seven = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).fetchSemanticsNodes()
        if (seven.size != 7) { wrong += "$name: ${seven.size} days"; return }
        val wide = seven.map { it.size.width }
        if (wide.max() - wide.min() > 1) wrong += "$name: the days are not alike: $wide px wide"
        if (seven.any { it.size.height < 48 * rule.density.density - 1 }) wrong += "$name: a day ${(seven.minOf { it.size.height } / rule.density.density).toInt()} dp high to touch"
    }

    /** Each prayer's row: its name and its time apart by 6 dp, or one under the other. How many rows were seen. */
    private fun rows(name: String): Int {
        val all = texts().map { n -> n.config[SemanticsProperties.Text].joinToString(" ") { it.text } to n.boundsInRoot }
        val times = all.filter { (t, _) -> Regex("""\d{1,2}:\d\d""").matches(t) }
        for ((t, b) in times) for ((o, c) in all) {
            if (o == t || o.isBlank() || Regex("""\W*(AM|PM|ص|م)?""").matches(o) || abs(b.center.y - c.center.y) > 8 * rule.density.density) continue
            val apart = maxOf(b.left - c.right, c.left - b.right)
            // (The mark of the half of the day belongs to its time; it is the one text that follows it at once.)
            if (o.first().isWhitespace()) continue
            if (apart < 6 * rule.density.density) wrong += "$name: \"$o\" and \"$t\" touch"
        }
        return times.size
    }
}
