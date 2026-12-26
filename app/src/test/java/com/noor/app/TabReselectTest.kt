package com.noor.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.27, the owner: "I want to be able to press the settings icon in the bottom right and it should just take me to the
 * settings like home place. Sometimes it works, sometimes it doesn't. I need consistency.") The app itself, started as
 * a phone starts it, driven through its real tab bar and navigation: the tab one is in, tapped, always goes back to its
 * first page, from a page of Settings' own (Prayer times, About), from two levels down (Prayer times → Calculation
 * method), from a page pushed over Settings (Galaxy Watch; About → Privacy policy: until 0.27 Settings stayed on About
 * under it), and on the Adhan tab; and a tab opened from another tab stands at its first page too (26 December
 * 2026; until then it kept the page last used there), but for a page with something half written. Robolectric, no phone.
 * One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TabReselectTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theTabOneIsInAlwaysGoesBackToItsFirstPage() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        ActivityScenario.launch(MainActivity::class.java).use {
            fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            fun tap(text: String) { rule.onAllNodes(hasText(text)).onFirst().scrollClearOfTabBar(rule).performClick(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle() }
            fun tab(name: String) {
                rule.onAllNodes(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst().performClick()
                rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            }
            // Settings' first page: its search field and its first rows.
            val root = "Search settings"
            fun texts() = rule.onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty() }
            fun waitFor(text: String) {
                runCatching { rule.waitUntil(30_000) { seen(text) } }.onFailure { throw AssertionError("\"$text\" never shown; on screen: " + texts().filter { it.isNotBlank() }.joinToString(" | "), it) }
                rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            }
            fun waitGone(text: String) {
                runCatching { rule.waitUntil(30_000) { !seen(text) } }.onFailure { throw AssertionError("\"$text\" still shown; on screen: " + texts().filter { it.isNotBlank() }.joinToString(" | "), it) }
                rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            }
            fun atRoot(where: String) {
                waitFor(root)
                assertTrue("$where: not back on Settings' first page", seen("Countdown notification") && seen("About Minhad"))
            }

            rule.waitUntil(30_000) { rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
            tab("Settings"); atRoot("the first visit")

            // A page of Settings' own.
            tap("Prayer times"); waitFor("Hijri date")
            tab("Settings"); atRoot("from Prayer times"); assertTrue(!seen("Hijri date"))

            // Two levels down: Prayer times → Calculation method.
            tap("Prayer times"); waitFor("Hijri date")
            tap("Calculation method"); waitFor("Search by name or country")
            tab("Settings"); atRoot("from the calculation methods"); assertTrue(!seen("Search by name or country"))

            // A page pushed over Settings from one of its own pages: About → Privacy policy.
            tap("About Minhad"); waitFor("Privacy policy")
            tap("Privacy policy"); waitFor("The short version")
            tab("Settings"); waitGone("The short version"); atRoot("from the privacy policy, pushed from About")

            // A page pushed over Settings' first page.
            // (0.31: the page's last row reads "Prayer alerts   Off" while the alerts are off, as here, and "Prayer
            // alerts" is also a row of Settings' first page; the Studio card's line is the Galaxy Watch page's own.)
            // (0.32: the card's own line went, its button "Design your watch face" says it.)
            tap("Watch"); waitFor("Design your watch face")
            tab("Settings"); waitGone("Design your watch face"); atRoot("from the Watch page")

            // (0.32, the owner: "it should take me to the page that says Devices and silent mode ... immediately") The
            // Galaxy Watch page's alerts row ("Prayer alerts   Off" here) opens the Adhan tab's "Devices and silent mode"
            // page itself, not the tab's first page; there Phone | Watch | Both and the alerts' switch; Back returns to
            // the Galaxy Watch page, and Settings' tab still takes it home.
            tap("Watch"); waitFor("Design your watch face")
            tap("Prayer alerts"); waitFor("Play in silent mode")
            assertTrue("the Adhan tab's first page opened, not Devices and silent mode", !seen("Alert history") && seen("Devices and silent mode"))
            // (0.35: the three are signs now, a phone, a watch and both, each named by its word.)
            fun said(word: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(word)).fetchSemanticsNodes().isNotEmpty()
            assertTrue("no Phone | Watch | Both on the page", said("Phone") && said("Watch") && said("Both"))
            assertTrue("the alerts' own switch is not there", seen("Prayer alerts"))
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            waitFor("Design your watch face"); waitGone("Play in silent mode")
            tab("Settings"); waitGone("Design your watch face"); atRoot("from the Watch page, after its alerts page")

            // Another tab, and Settings again: its first page. (Until 26 December 2026 it stood on the page last used, and a
            // first-time user took its rows for the wrong ones; the owner's sentence above: "press the settings icon ... and
            // it should just take me to the settings like home place".)
            tap("About Minhad"); waitFor("Privacy policy")
            tab("Today"); tab("Today")
            tab("Settings"); atRoot("from About, after visiting Today"); assertTrue(!seen("Privacy policy"))

            // (The new user's Settings with an old word in its search: "the list seems gone".) The tab empties the search.
            rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("Theme"); waitGone("About Minhad")
            tab("Settings"); waitFor("About Minhad"); atRoot("from its search")
            rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("Theme"); waitGone("About Minhad")
            tab("Qibla"); tab("Settings"); waitFor("About Minhad"); atRoot("from its search, after Qibla")

            // Something half written is not lost by a look at another tab.
            rule.onAllNodes(hasText("Send feedback")).onFirst().scrollClearOfTabBar(rule).performClick(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            rule.waitUntil(30_000) { rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() && !seen("About Minhad") }
            rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("half written")
            tab("Today"); waitGone("half written"); tab("Settings"); waitFor("half written")
            tab("Settings"); waitGone("half written"); atRoot("from the feedback page")

            // Today, left on a prayer's page: the home screen itself.
            tab("Today"); waitFor("Shuruq")
            rule.onAllNodes(hasText("Asr", substring = true) and androidx.compose.ui.test.hasClickAction()).onFirst().performScrollTo().performClick(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            waitGone("Shuruq")
            tab("Qibla"); tab("Today"); waitFor("Shuruq")

            // The Adhan tab: a page of its own, then its tab; and left on it for another tab.
            tab("Adhan"); waitFor("Devices and silent mode")
            tap("Devices and silent mode"); waitFor("Play in silent mode")
            tab("Adhan"); waitGone("Play in silent mode")
            assertTrue("not back on the Adhan tab's first page", seen("Alert history"))
            tap("Devices and silent mode"); waitFor("Play in silent mode")
            tab("Qibla"); tab("Adhan"); waitGone("Play in silent mode"); assertTrue(seen("Alert history"))
        }
    }
}
