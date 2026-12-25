package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.noor.prayer.WatchConfig
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/**
 * (25 December 2026) What the first screen says above a place the watch has left ("Finding your location…", "Location is
 * off", "No location yet", "Could not be saved.") stands whole and inside the round edge in every language, at the watch's normal and largest text.
 */
abstract class WatchPlaceNote(private val dp: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Case(val config: WatchConfig, val text: Float, val left: LocateStatus?)

    @Test fun theNoteIsWhole() {
        var case by mutableStateOf(Case(Names.configs[0], 1f, null))
        var shown: Case? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val now = case
            SideEffect { shown = now }
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                    NoorWearTheme(now.config) { t -> NoorScaffold { HomeScreen(now.config, t, { TestConfigs.afternoon }, HomeExtras(placeLeft = now.left)) } }
                }
            }
        }
        // (The clock stands still between two looks, so the change is handed on by hand: without it each look saw the page before.)
        fun show(next: Case) {
            case = next
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(800)
            check(shown == next) { "$next is not the page shown" }
        }
        fun texts() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
            mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull()?.let { n to it }
        }
        // (The ring's inner edge: 4 dp from the screen's edge and 5 dp thick; 2 dp clear of it. In pixels, two to a dp.)
        val ring = dp - 2 * (4 + 5 + 2)
        val wrong = linkedSetOf<String>(); val sizes = linkedSetOf<String>()
        for (c in Names.configs) for (text in Names.texts) {
            val tag = with(Names) { c.tag() }
            show(Case(c, text, null))
            val usual = texts().map { it.second.layoutInput.text.text }.toSet()
            for (left in listOf(LocateStatus.Working, LocateStatus.NoPermission, LocateStatus.Unavailable, LocateStatus.NotSaved)) {
                show(Case(c, text, left))
                val where = "$dp dp, $tag, text $text, $left"
                val note = texts().filter { it.second.layoutInput.text.text !in usual }.singleOrNull()
                if (note == null) { wrong += "not said: $where"; continue }
                val (n, r) = note
                val s = r.layoutInput.text.text
                // (The size drawn: on two lines told by their distance, 1.15 of it; on one, the most it can be.)
                val size = if (r.lineCount > 1) (r.getLineBaseline(1) - r.getLineBaseline(0)) / 1.15f else with(r.layoutInput) { with(density) { style.fontSize.toPx() } }
                sizes += "%.1f dp: %s: %s".format(java.util.Locale.ROOT, size / 2, where, s)
                val last = r.lineCount - 1
                if (last > 1 || r.isLineEllipsized(last) || r.getLineEnd(last) < s.length || (last == 1 && !s[r.getLineEnd(0) - 1].isWhitespace()) ||
                    r.getLineBaseline(last) + size * 0.25f > r.size.height + 0.5f) wrong += "cut: $where: $s"
                for (i in 0..last) {
                    val base = n.boundsInRoot.top + r.getLineBaseline(i)
                    val half = (r.getLineRight(i) - r.getLineLeft(i)) / 2
                    if (listOf(-half, half).any { x -> listOf(base, base - size * 0.72f).any { y -> hypot(n.boundsInRoot.center.x + x - dp, y - dp) > ring } }) wrong += "nearer than 2 dp to the ring: $where: $s"
                }
                // Clear of the prayer's time above it and of the place below it.
                fun letters(n: SemanticsNode, r: TextLayoutResult, px: Float) = (n.boundsInRoot.top + r.getLineBaseline(0) - px * 0.72f)..(n.boundsInRoot.top + r.getLineBaseline(r.lineCount - 1))
                val mine = letters(n, r, size)
                for ((m, q) in texts()) if (m.id != n.id && q.layoutInput.text.text.isNotBlank()) {
                    val other = letters(m, q, with(q.layoutInput) { with(density) { style.fontSize.toPx() } })
                    if (mine.start < other.endInclusive + 4f && other.start < mine.endInclusive + 4f) wrong += "nearer than 2 dp to another text: $where: $s and ${q.layoutInput.text.text}"
                }
                if (tag in listOf("en", "ar", "de", "ru")) Shots.save(Shots.drawView(rule.activity.window.decorView), "place_${tag}_${dp}_${text}_" + left.toString().lowercase())
            }
        }
        File("build/screenshots").apply { mkdirs() }.resolve("place_note_$dp.txt").writeText("${wrong.size} wrong\n" + wrong.joinToString("\n") + "\n" + sizes.sorted().joinToString("\n"))
        assertEquals(wrong.take(60).joinToString("\n") + "\n", 0, wrong.size)
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class WatchPlaceNote192Test : WatchPlaceNote(192)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class WatchPlaceNote208Test : WatchPlaceNote(208)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class WatchPlaceNote240Test : WatchPlaceNote(240)
