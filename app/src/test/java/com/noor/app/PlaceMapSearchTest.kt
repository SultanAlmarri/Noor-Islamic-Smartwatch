package com.noor.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowGeocoder

/**
 * (Journeys, 25 December 2026) The place map's search. The round buttons lay over the list of results: a tap at a row's end
 * went to a button (the map zoomed, the list stayed). A result is chosen at both its ends, in English and in Arabic; with the
 * list closed the buttons do what they say; and a screen reader meets the search and its results before the buttons.
 * One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class PlaceMapSearchTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun aResultIsChosenWhereverItIsTapped() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        ShadowGeocoder.setIsPresent(true) // (it finds nothing: only the app's own list answers)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val am = app.getSystemService(AccessibilityManager::class.java)
        shadowOf(am).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo())); shadowOf(am).setEnabled(true)
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val wrong = mutableListOf<String>()
        for (l in listOf("en-ldltr", "ar-ldrtl")) {
            RuntimeEnvironment.setQualifiers("$l-w412dp-h915dp-xhdpi")
            ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "cities")).use { s ->
                fun word(id: Int): String { var t = ""; s.onActivity { t = it.getString(id) }; return t }
                fun there(m: androidx.compose.ui.test.SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
                val open = hasText(word(R.string.loc_map)) and hasClickAction()
                rule.waitUntil(60_000) { there(open) }
                rule.onAllNodes(open).onFirst().performClick()
                val layers = hasContentDescription(word(R.string.loc_map_streets)) and hasClickAction()
                val zoomIn = hasContentDescription(word(R.string.loc_zoom_in)) and hasClickAction()
                rule.waitUntil(60_000) { there(layers) }
                val rows = hasClickAction() and hasAnyAncestor(hasScrollToIndexAction())
                fun find() {
                    rule.onNode(hasSetTextAction()).performTextReplacement(""); rule.onNode(hasSetTextAction()).performTextReplacement("marina")
                    rule.waitUntil(60_000) { rule.onAllNodes(rows).fetchSemanticsNodes().size >= 4 }; rule.waitForIdle()
                }
                val button = rule.onNode(layers).fetchSemanticsNode().boundsInRoot
                fun tap(x: Float, y: Float) { rule.onRoot().performTouchInput { click(Offset(x, y)) }; rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle() }

                // 1. At both ends of the row that lies where the first button is.
                for (atButton in listOf(true, false)) {
                    find()
                    val row = rule.onAllNodes(rows).fetchSemanticsNodes().map { it.boundsInRoot }.maxBy { both(it, button) }
                    assertTrue("$l: a result lies beside the button", both(row, button) > 20f)
                    val y = (maxOf(row.top, button.top) + minOf(row.bottom, button.bottom)) / 2
                    val atLeft = (button.center.x < row.center.x) == atButton
                    tap(if (atButton) button.center.x else if (atLeft) row.left + 24f else row.right - 24f, y)
                    val at = "$l, a tap at the row's ${if (atButton) "end" else "start"}"
                    if (!there(layers)) { wrong += "$at changed the map's pictures"; rule.onNode(hasContentDescription(word(R.string.loc_map_satellite)) and hasClickAction()).performClick() }
                    if (there(rows)) wrong += "$at chose nothing: the list is still open"
                }

                // 2. The list open: what a screen reader meets, one after the other.
                find()
                val order = readingOrder()
                val first = order.indexOfFirst { it.second.contains(word(R.string.loc_zoom_in)) }; val lastRow = rule.onAllNodes(rows).fetchSemanticsNodes().maxOf { r -> order.indexOfFirst { it.first == r.id } }
                val field = order.indexOfFirst { it.first == rule.onNode(hasSetTextAction()).fetchSemanticsNode().id }
                println("$l: " + order.joinToString(" | ") { it.second.take(24) })
                if (!(field in 0 until lastRow && lastRow < first)) wrong += "$l, a screen reader: the search is $field, the last result $lastRow, \"zoom in\" $first"

                // 3. The list closed: "zoom in" zooms (the same drag then moves the map half as far).
                val row = rule.onAllNodes(rows).fetchSemanticsNodes().first().boundsInRoot
                tap(row.center.x, row.center.y)
                val before = dragged()
                rule.onNode(zoomIn).performClick(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
                val ratio = before / dragged()
                if (ratio !in 1.8..2.2) wrong += "$l, zoom in with the list closed: the map is %.2f times as large".format(java.util.Locale.ENGLISH, ratio)
            }
        }
        assertEquals("the place map's search:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }

    /** How much of their height [a] and [b] share. */
    private fun both(a: Rect, b: Rect) = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)

    /** How many degrees of longitude a drag of 160 px moves the map, by the coordinates at its foot. */
    private fun dragged(): Double {
        fun east(): Double = rule.onAllNodes(hasText("°", substring = true)).fetchSemanticsNodes()
            .firstNotNullOf { n -> Regex("""\d+\.\d+""").findAll(n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }).map { it.value.toDouble() }.toList().takeIf { it.size == 2 } }[1]
        val from = east()
        rule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.64f)); repeat(20) { moveBy(Offset(-8f, 0f)) }
            repeat(5) { advanceEventTime(100); move() }; up() // (it rests before the finger is lifted: the map does not glide on)
        }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        return kotlin.math.abs(east() - from)
    }

    /** The nodes in the order Android's screen readers are told to read them, from the back button on. */
    private fun readingOrder(): List<Pair<Int, String>> {
        val nodes: Map<Int, SemanticsNode> = rule.onAllNodes(androidx.compose.ui.test.isRoot().not()).fetchSemanticsNodes().associateBy { it.id }
        val view = (nodes.values.first().root as RootForTest as ViewRootForTest).view
        val key = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        val next = HashMap<Int, Int>()
        rule.runOnUiThread {
            val p = view.accessibilityNodeProvider
            for (id in nodes.keys) p.createAccessibilityNodeInfo(id)?.extras?.let { if (it.containsKey(key)) next[id] = it.getInt(key) }
        }
        val start = (next.keys - next.values.toSet()).firstOrNull() ?: return emptyList()
        return generateSequence(start) { next[it] }.take(200).map { id ->
            val c = nodes[id]?.config
            id to (c?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c?.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: "?")
        }.toList()
    }
}
