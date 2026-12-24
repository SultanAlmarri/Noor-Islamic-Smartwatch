package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * (25 December 2026) The medium graphics' sky rests while something opaque covers the whole screen (the weather map), as
 * the real sky does since 10 December: until then its clouds, its stars and the Ocean's waves went on being drawn unseen
 * under the map, 16 to 36 times a second. Uncovered, they go on.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class CoveredSkyRestsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun nothingMovesUnderTheMap() {
        val zone = ZoneId.of("Asia/Dubai"); val point = GeoPoint(25.2048, 55.2708)
        val path = SunPath.of(LocalDate.of(2026, 11, 18), point, zone)
        val s = SkyScene(path, emptyList(), path.start.plusSeconds(15 * 3600), Prayer.ASR, 8, false, Terrain.SEA, 5L, 77L, latitude = point.latitude, longitude = point.longitude)
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        val covered = mutableStateOf(false)
        SkyCompute.synchronous = true
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides true) {
                Box(Modifier.requiredSize(412.dp, 400.dp)) {
                    LivingSky(s, layout, s.nowFraction, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(), covered = { covered.value })
                }
            }
        }
        // The painted land's meta is read on a thread of its own: let the sky come whole first.
        repeat(20) { rule.mainClock.advanceTimeBy(100); Thread.sleep(20); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        // Every clock of the sky is a float state written as it ticks: count the ticks in two seconds.
        var ticks = 0
        val watch = Snapshot.registerApplyObserver { changed, _ -> ticks += changed.count { it is FloatState } }
        fun inTwoSeconds(): Int {
            Snapshot.sendApplyNotifications(); ticks = 0
            repeat(125) { rule.mainClock.advanceTimeByFrame(); Snapshot.sendApplyNotifications() }
            return ticks
        }
        try {
            val open = inTwoSeconds()
            assertTrue("in sight the sky moves ($open ticks)", open > 20)
            covered.value = true; inTwoSeconds()
            assertEquals("covered, nothing ticks", 0, inTwoSeconds())
            covered.value = false; inTwoSeconds()
            val again = inTwoSeconds()
            assertTrue("in sight again it goes on ($again ticks)", again > 20)
        } finally { watch.dispose() }
    }
}
