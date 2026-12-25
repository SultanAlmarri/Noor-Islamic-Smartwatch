package com.noor.app.ui.location

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ScratchLoopPhoneTest {
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    @Volatile private var stop = false

    @Test fun loop() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.world.places() }
        var key by mutableIntStateOf(0)
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides androidx.compose.runtime.remember(key) {
                object : androidx.lifecycle.ViewModelStoreOwner, androidx.lifecycle.HasDefaultViewModelProviderFactory {
                    override val viewModelStore = androidx.lifecycle.ViewModelStore()
                    override val defaultViewModelProviderFactory get() = rule.activity.defaultViewModelProviderFactory
                    override val defaultViewModelCreationExtras get() = rule.activity.defaultViewModelCreationExtras
                } }) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { androidx.compose.runtime.key(key) { com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}) } } }
            }
        }
        fun seen(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
        fun waitText(t: String, ms: Long = 30_000) = rule.waitUntil(ms) { seen(t) }
        fun click(t: String) { waitText(t); rule.onAllNodesWithText(t, substring = true).onFirst().performClick(); rule.waitForIdle() }
        fun texts() = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { it.text } }
        val out = StringBuilder(); val began = System.currentTimeMillis(); var bad = 0; var i = 0
        fun note(s: String) { out.append(s).append('\n'); File("build/openloopPhone.txt").writeText(out.toString()) }
        while (System.currentTimeMillis() - began < 300_000) {
            i++
            // (Every third round with the background threads kept busy, as on a full machine.)
            if (i % 3 != 0) repeat(12 * (i % 3)) { CoroutineScope(Dispatchers.Default).launch { val e = System.nanoTime() + 60_000_000L; while (System.nanoTime() < e && !stop) { } } }
            val r = runCatching {
                key++
                click("Browse by country"); waitText("United Arab Emirates"); click("United Arab Emirates")
                waitText("EMIRATES"); waitText(" places")
                rule.onAllNodesWithText("Ajman", substring = true).let { n -> n[n.fetchSemanticsNodes().size - 1].performClick() }; rule.waitForIdle()
                waitText("Find a place in"); rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
                rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
                waitText("EMIRATES")
                click("Dubai")
                waitText("Areas of Dubai", 9_000)
            }
            if (r.isFailure) { bad++; note("$i FAILED ${r.exceptionOrNull()?.message?.lines()?.first()?.take(120)}: ${texts().take(24)}")
                note("   all: ${texts()}")
                note("   turning: ${rule.onAllNodes(androidx.compose.ui.test.hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)).fetchSemanticsNodes().size}")
                // Does the page still answer?
                runCatching { click("Dubai"); waitText("Areas of Dubai", 5_000) }.let { note("   again: ${it.isSuccess} ${texts().take(6)}") }
                // One step back: the countries, or this same page (then the districts had been opened and were not drawn)?
                runCatching { rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.mainClock.advanceTimeBy(900); rule.waitForIdle() }
                note("   back: ${texts().take(4)}")
                runCatching { click("Dubai"); waitText("Areas of Dubai", 5_000) }.let { note("   after back: ${it.isSuccess} ${texts().take(4)}") }
            }
        }
        stop = true
        note("rounds $i, failed $bad"); println(out)
    }
}
