package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Map round 14, the owner, 10 December 2026: "I have to click sometimes multiple times just for it to register my
 * click") Every control of the weather map answers the first touch, as a finger gives it: down, a pixel or two of
 * movement, up. The cause of the missed touches: the bottom panel took every touch event for itself (to keep them from the
 * map under it), and a tap whose finger moved at all between down and up was cancelled by the controls inside it, as
 * Compose cancels a tap whose movement another took; the time bar's drag the same. A clean tap (no movement, as adb's
 * `input tap` sends) still worked, which is why the emulator never showed it. The controls here are the map's own
 * (MapControls), over a stand-in for the map that counts the touches that reach it; then, in Arabic, the time bar runs from
 * the right. One method: one activity.
 *
 * (Map round 15, the owner, 11 December 2026: "the fact that I have to click twice to change the weather displayed setting
 * on the map".) The layers are all at the top, side by side: one touch on any shows it, in English and in Arabic (where
 * they run from the right); the map's loading shows itself and goes when the weather is in; the sources open and close
 * on a touch.
 *
 * (Map round 17, the owner, 11 December 2026: "don't have the loading animation be on the map itself. Just keep it on
 * that indicator".) The loading is on the layer's pill alone (a slow line, and said to a screen reader): nothing over
 * the map; the capsule over the map only when the weather cannot come. The time bar is a scrubber: a drag reports a
 * position between steps as the finger moves, and lets go when it lifts; Play's gathering is said on its button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h850dp-xxhdpi")
class MapControlsTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_796_885_400L
    private val end = (now / 3600) * 3600 + 48 * 3600
    private val timeline = MapTimeline((0 until 13).map { now - 20 * 60 - (12 - it) * 15 * 60L }, now, end)

    private var dir by mutableStateOf(LayoutDirection.Ltr)
    private var oldPanel by mutableStateOf(false)
    private var index by mutableIntStateOf(timeline.nowIndex)
    private var layer by mutableStateOf(MapLayer.RAIN)
    private var status by mutableStateOf<MapStatus?>(null)
    private var playing by mutableStateOf(false)
    private var buffering by mutableStateOf<Float?>(null)
    private val scrubs = ArrayList<Float?>()
    private var closes = 0; private var heres = 0; private var plays = 0; private var nows = 0; private var underMap = 0; private var oldTaps = 0

    /** A finger's tap: down, a little movement (well under the touch slop), up. */
    private fun TouchInjectionScope.fingerTap(at: Offset = center) { down(at); moveBy(Offset(2f, 1f)); moveBy(Offset(-1f, 1f)); up() }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performTouchInput { fingerTap() }; rule.waitForIdle() }

    @Test fun everyControlAnswersTheFirstTouch() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                Box(Modifier.fillMaxSize()) {
                    // The map, under everything.
                    Box(Modifier.fillMaxSize().clickable { underMap++ })
                    MapTopBar(layer, loading = status == MapStatus.LOADING, motion = true, onClose = { closes++ }, onPick = { layer = it })
                    MapLoading(status, motion = true, topPad = 80.dp)
                    HereButton({ heres++ }, Modifier.align(Alignment.CenterEnd))
                    val m = MapMoment(if (index == timeline.nowIndex) "Now" else "Thu 14:00", "Rain seen by satellite", false, null, "Satellite")
                    MapBottomCard(m, timeline, index, playing, "Satellite", emptyList(), legend = {}, credits = "Credits",
                        onPlay = { plays++; playing = !playing }, onNow = { nows++; index = timeline.nowIndex }, onPick = { index = it },
                        modifier = Modifier.align(Alignment.BottomCenter), buffering = buffering, labelOf = { "step $it" }, onScrub = { scrubs += it })
                    // The old panel's way, for comparison: every event taken by the panel, a button inside it.
                    if (oldPanel) Box(Modifier.align(Alignment.Center).fillMaxWidth().height(120.dp).testTag("old")
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
                        Box(Modifier.size(80.dp).align(Alignment.Center).testTag("old-button").clickable { oldTaps++ })
                    }
                }
            }
        }
        rule.waitForIdle()

        // Close and back to the place: one touch each.
        tap(MapTags.CLOSE); assertEquals(1, closes)
        tap(MapTags.HERE); assertEquals(1, heres)
        // Play, and again to pause.
        tap(MapTags.PLAY); assertEquals(1, plays); assertTrue(playing)
        tap(MapTags.PLAY); assertEquals(2, plays); assertTrue(!playing)

        // The time bar: a touch lands at once where it touched; a drag follows the finger.
        rule.onNodeWithTag(MapTags.BAR).performTouchInput { fingerTap(Offset(width * 0.85f, centerY)) }; rule.waitForIdle()
        assertTrue("the touch on the forecast's end did not move the moment: $index", index > timeline.nowIndex + 20)
        rule.onNodeWithTag(MapTags.BAR).performTouchInput { fingerTap(Offset(width * 0.03f, centerY)) }; rule.waitForIdle()
        assertTrue("the touch on the first pictures did not move the moment: $index", index < 3)
        rule.onNodeWithTag(MapTags.BAR).performTouchInput { down(Offset(width * 0.1f, centerY)); moveTo(Offset(width * 0.5f, centerY)); moveTo(Offset(width * 0.95f, centerY)); up() }
        rule.waitForIdle()
        assertTrue("the drag did not follow the finger: $index", index > timeline.last - 4)
        // The scrubber: positions between steps while the finger moves, rising with it; let go when it lifts.
        val moved = scrubs.filterNotNull()
        assertTrue("no positions while dragging: $scrubs", moved.size >= 3)
        assertTrue("positions between steps: $moved", moved.any { it != Math.round(it).toFloat() })
        assertEquals(null, scrubs.last())

        // Now, shown while away from it: one touch.
        tap(MapTags.NOW); assertEquals(1, nows); assertEquals(timeline.nowIndex, index)

        // Every layer is at the top, and one touch shows it (no sheet, no second touch); the one shown is marked selected.
        for (l in listOf(MapLayer.TEMP, MapLayer.WIND, MapLayer.CLOUDS, MapLayer.DUST, MapLayer.AIR, MapLayer.RAIN)) {
            tap(MapTags.layer(l)); assertEquals("one touch on $l", l, layer)
            rule.onNodeWithTag(MapTags.layer(l)).assertIsSelected()
        }
        // A touch that misses the layers (on the picker's edge, between two) still lands on one, never on the map.
        rule.onNodeWithTag(MapTags.LAYERS).performTouchInput { fingerTap(Offset(width * 0.5f, centerY)) }; rule.waitForIdle()
        assertEquals(0, underMap)

        // The loading: nothing while the weather is in; while it comes, on the layer's pill alone (shown, and said), nothing
        // over the map and the map still answering; gone after. Over the map only when the weather cannot come.
        val loadingWord = rule.activity.getString(com.noor.app.R.string.wx_map_loading)
        rule.onNodeWithTag(MapTags.STATUS).assertDoesNotExist(); rule.onNodeWithTag(MapTags.SWEEP).assertDoesNotExist()
        rule.onNodeWithTag(MapTags.LOADING).assertDoesNotExist()
        status = MapStatus.LOADING; rule.waitForIdle()
        rule.onNodeWithTag(MapTags.STATUS).assertDoesNotExist(); rule.onNodeWithTag(MapTags.SWEEP).assertDoesNotExist()
        rule.onNodeWithTag(MapTags.LOADING, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag(MapTags.layer(layer)).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, loadingWord))
        rule.onRoot().performTouchInput { fingerTap(Offset(width * 0.5f, height * 0.45f)) }; rule.waitForIdle()
        assertEquals("the map under the loading did not answer", 1, underMap)
        status = MapStatus.OFFLINE; rule.waitForIdle()
        rule.onNodeWithTag(MapTags.STATUS).assertIsDisplayed(); rule.onNodeWithTag(MapTags.SWEEP).assertDoesNotExist()
        rule.onNodeWithTag(MapTags.LOADING, useUnmergedTree = true).assertDoesNotExist()
        status = null; rule.waitForIdle()
        rule.onNodeWithTag(MapTags.STATUS).assertDoesNotExist(); rule.onNodeWithTag(MapTags.LOADING, useUnmergedTree = true).assertDoesNotExist()
        underMap = 0
        // Play gathering its pictures: said on its button.
        buffering = 0.4f; rule.waitForIdle()
        rule.onNodeWithTag(MapTags.PLAY).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, loadingWord))
        buffering = null; rule.waitForIdle()

        // The sources: one line; a touch opens them all in the card, another closes them.
        rule.onNodeWithText("Credits").assertDoesNotExist()
        tap(MapTags.SOURCES); rule.onNodeWithText("Credits").assertIsDisplayed()
        tap(MapTags.SOURCES); rule.onNodeWithText("Credits").assertDoesNotExist()

        // A touch on the card where it has no control stays on the card: it does not reach the map under it.
        rule.onNodeWithTag(MapTags.CARD).performTouchInput { fingerTap(Offset(width * 0.3f, 30f)) }; rule.waitForIdle()
        assertEquals(0, underMap)

        // Arabic: the time bar runs from the right, so a touch at its left edge is the forecast's end.
        dir = LayoutDirection.Rtl; rule.waitForIdle()
        rule.onNodeWithTag(MapTags.BAR).performTouchInput { fingerTap(Offset(3f, centerY)) }; rule.waitForIdle()
        assertEquals(timeline.last, index)
        tap(MapTags.CLOSE); assertEquals(2, closes)
        // The layers run from the right: rain, the first, at the right end; and one touch still shows any.
        val rain = rule.onNodeWithTag(MapTags.layer(MapLayer.RAIN)).fetchSemanticsNode().boundsInRoot
        val air = rule.onNodeWithTag(MapTags.layer(MapLayer.AIR)).fetchSemanticsNode().boundsInRoot
        assertTrue("in Arabic rain is right of air: $rain $air", rain.left > air.right - 1f)
        tap(MapTags.layer(MapLayer.WIND)); assertEquals(MapLayer.WIND, layer)
        dir = LayoutDirection.Ltr; rule.waitForIdle()

        // The cause, shown: inside a panel that takes every event, the same finger's tap is lost, a clean tap is not.
        oldPanel = true; rule.waitForIdle()
        rule.onNodeWithTag("old-button").performTouchInput { fingerTap() }; rule.waitForIdle()
        assertEquals("a finger's tap inside the old panel", 0, oldTaps)
        rule.onNodeWithTag("old-button").performTouchInput { down(center); up() }; rule.waitForIdle()
        assertEquals("a clean tap inside the old panel", 1, oldTaps)
    }
}
