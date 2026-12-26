package com.noor.app.ui.components.alive

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.noor.app.TabBarSpace
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (26 December 2026, seen in the drawn film of the living tiles) A gauge waited for its middle to come out from behind the tab bar. Whoever stopped the
 * page before that looked at half a gauge at its beginning: the wind's arrow at the north beside "W 263°". At rest what is in sight shows its true figure.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class HalfInSightTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun aGaugeHalfInSightSetsItselfOnceThePageRests() {
        val scroll = ScrollState(0); lateinit var s: FirstSight
        rule.setContent { CompositionLocalProvider(LocalAmbientMotion provides true) { Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(Modifier.height(900.dp)); s = rememberFirstSight(); Box(Modifier.fillMaxWidth().height(100.dp).firstSight(s)); Spacer(Modifier.height(900.dp))
        } } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertEquals("far below", 0f, s.now, 0f)
        val density = rule.activity.resources.displayMetrics.density
        fun by(dp: Float) { rule.runOnUiThread { scroll.dispatchRawDelta(dp * density) }; rule.waitForIdle() }
        // Its first 10 dp over the tab bar, then a little more at each frame: the page moves, and it waits for its middle.
        rule.mainClock.autoAdvance = false   // (Frame by frame from here: left to itself the test would wait until the page has rested.)
        by(900f - (740f - TabBarSpace.value) + 10f)
        repeat(20) { by(1f); rule.mainClock.advanceTimeByFrame(); assertEquals("the page still moves, picture $it", 0f, s.now, 0f) }
        // Stopped there, 30 of its 100 dp in sight.
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertTrue("half a second after the page came to rest it stands at ${s.now}", s.now == 1f)
    }
}
