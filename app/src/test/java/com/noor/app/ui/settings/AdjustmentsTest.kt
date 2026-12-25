package com.noor.app.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) Prayer times, "Personal adjustments", in Arabic: "-2" stood as "2-", the sign after the figure
 * (as "-3°" once did in the weather), and all twelve buttons of the sheet were called just "Increase" or "Decrease", so a
 * screen reader did not say which prayer they change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-ldrtl-w412dp-h915dp-xhdpi")
class AdjustmentsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle() {
        for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }
    private fun bare(s: String) = s.filter { it != '\u200E' && it != '\u200F' }
    private val wrong = mutableListOf<String>()

    /** Every text on show with a sign and a figure: the sign (a true minus) stands left of its figure. Returns how many there are. */
    private fun signs(where: String): Int {
        var n = 0
        for (node in rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a text") { it.config.contains(SemanticsActions.GetTextLayoutResult) }, useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val l = out.firstOrNull() ?: continue; val t = l.layoutInput.text.text
            for (i in t.indices) if (t[i] in "-−+") {
                val digit = (i + 1 until t.length).firstOrNull { t[it] != '\u200E' }?.takeIf { t[it].isDigit() } ?: continue
                n++
                if (t[i] == '-') wrong += "$where: a hyphen for a minus in \"${bare(t)}\""
                if (l.getBoundingBox(i).left > l.getBoundingBox(digit).left) wrong += "$where: the sign stands after the figure in \"${bare(t)}\""
            }
        }
        return n
    }

    @Test fun eachAdjustmentIsReadAndSaidAsWhatItIs() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone(); repo.setOffset(Prayer.FAJR, -2); repo.setOffset(Prayer.ASR, 3); repo.setHijriAdjust(-1) }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.LIGHT) { SettingsScreen(PaddingValues(top = 28.dp, bottom = 112.dp), {}) }
            }
        }
        fun word(id: Int) = rule.activity.getString(id)
        fun row(id: Int) = rule.onAllNodes(hasText(word(id)) and hasClickAction())
        for (i in 0 until 200) { if (row(R.string.settings_calculation).fetchSemanticsNodes().isNotEmpty()) break; settle() }
        row(R.string.settings_calculation).onFirst().performClick(); settle()
        for (digits in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
            runBlocking { repo.setNumerals(digits) }; settle()
            assertEquals("signs on the page, $digits (the row's two and the Hijri date's)", 3, signs("the page, $digits"))
        }
        row(R.string.adjustments).onFirst().performClick(); settle()
        for (digits in listOf(Numerals.ARABIC_INDIC, Numerals.WESTERN)) {
            runBlocking { repo.setNumerals(digits) }; settle()
            assertEquals("signs with the sheet open, $digits (and its own two)", 5, signs("the sheet, $digits"))
        }

        // What a screen reader says for each button: which prayer, and more or less.
        val names = listOf(R.string.decrease, R.string.increase).flatMap { rule.onAllNodes(hasContentDescription(word(it), substring = true) and hasClickAction()).fetchSemanticsNodes() }
            .map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() }
        println("the buttons: " + names.joinToString(" | "))
        for (p in Prayer.entries) for (id in listOf(R.string.decrease, R.string.increase))
            if (names.count { it.contains(p.ar) && it.contains(word(id)) } != 1) wrong += "no button is called \"${p.ar}\" and \"${word(id)}\""
        assertEquals("the sheet:\n" + wrong.joinToString("\n"), 0, wrong.size)

        // And each still does it.
        rule.onNode(hasContentDescription(Prayer.FAJR.ar, substring = true) and hasContentDescription(word(R.string.increase), substring = true) and hasClickAction()).performClick(); settle()
        assertEquals("one minute more for Fajr", -1, runBlocking { repo.settings.first() }.offsets[Prayer.FAJR])
    }
}
