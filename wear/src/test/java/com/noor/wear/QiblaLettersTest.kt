package com.noor.wear

import android.graphics.Paint
import android.graphics.Rect as InkBox
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.noor.prayer.WatchConfig
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassIssue
import com.noor.prayer.qibla.CompassQuality
import com.noor.prayer.qibla.Qibla
import com.noor.shared.compass.CompassReading
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.QiblaContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * 0.37 (25 December 2026): the Qibla's turning letters (N E S W) never come nearer than 3 dp to the figure, the words, the
 * arrow or the lines under them. The watch is turned all the way round, 10 degrees at a time, in every language, on round
 * watches of 192, 208, 225 and 240 dp, at normal and largest text; and at each step the letters are looked at in all 36
 * places (elsewhere in the world another letter stands where Dubai has this one). The way to turn is there in full, with its
 * arrow on its side. What was found: `build/screenshots/qibla_letters_<dp>.txt`.
 */
abstract class QiblaLetters(private val dp: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** The dial's letters as they are drawn: 15 sp, their middle 33 dp from the edge ([thePictureHasThemThere] looks). */
    private val letterStyle = TextStyle(fontFamily = FontFamily(Font(R.font.plex_arabic_semibold, FontWeight.SemiBold)), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    private val ring = (dp / 2f - 33f) * 2

    private data class Case(val config: WatchConfig, val text: Float, val name: String, val heading: Double?, val quality: CompassQuality, val issue: CompassIssue?)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = InkBox()
    /** The ink of [s], px: left, top, right, bottom from the middle of the text on its baseline. */
    private fun ink(s: String, px: Float, weight: Int, tight: Boolean = false): Rect {
        paint.typeface = ResourcesCompat.getFont(rule.activity, when { weight >= 600 -> R.font.plex_arabic_semibold; weight >= 500 -> R.font.plex_arabic_medium; else -> R.font.plex_arabic_regular })
        paint.textSize = px; paint.letterSpacing = if (tight) -0.02f else 0f; paint.fontFeatureSettings = if (tight) "tnum" else null
        paint.getTextBounds(s, 0, s.length, box)
        val half = paint.measureText(s) / 2
        return Rect(box.left - half, box.top.toFloat(), box.right - half, box.bottom.toFloat())
    }
    private fun apart(a: Rect, b: Rect) = hypot(max(0f, max(a.left - b.right, b.left - a.right)), max(0f, max(a.top - b.bottom, b.top - a.bottom)))

    fun lettersKeepTheirDistance() {
        var case by mutableStateOf(Case(Names.configs[0], 1f, "", null, CompassQuality.GOOD, null))
        var shown: Case? = null
        lateinit var measurer: TextMeasurer
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val now = case
            SideEffect { shown = now }
            CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                measurer = rememberTextMeasurer()
                NoorWearTheme(now.config) { t ->
                    NoorScaffold {
                        QiblaContent(now.config, t, now.heading?.let { CompassReading(it, 1.6, 6.0, 3, 45.0, 45.0, 4.0, CompassAssessment(now.quality, setOfNotNull(now.issue)), CompassReading.Source.ROTATION_VECTOR) }, true)
                    }
                }
            }
        }
        val wrong = linkedSetOf<String>(); val told = linkedSetOf<String>()
        var least = 99f; var leastAt = ""; var seen = 0
        for (c in Names.configs) for (text in Names.texts) {
            val lang = with(Names) { c.tag() }
            val words = rule.activity.localizedFor(c)
            val bearing = Qibla.from(c.point).bearingDeg
            val cases = (0 until 360 step 10).map { Case(c, text, "heading $it", it.toDouble(), CompassQuality.GOOD, null) } + listOf(
                Case(c, text, "arrived", bearing, CompassQuality.GOOD, null), Case(c, text, "not level", 20.0, CompassQuality.GOOD, CompassIssue.NOT_FLAT),
                Case(c, text, "figure of eight", 20.0, CompassQuality.POOR, null), Case(c, text, "starting", null, CompassQuality.GOOD, null))
            for (next in cases) {
                case = next
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(600)
                check(shown == next) { "$next is not shown" }
                val where = "$dp dp, $lang, text $text, ${next.name}"
                // What stands in the middle: each line's own ink, and the arrow.
                val middle = mutableListOf<Pair<String, Rect>>()
                val lines = mutableListOf<String>()
                for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                    val r = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull() ?: continue
                    val s = r.layoutInput.text.text; val st = r.layoutInput.style
                    val px = with(r.layoutInput.density) { st.fontSize.toPx() }
                    lines += s.replace('\n', ' ')
                    for (i in 0 until r.lineCount) {
                        val part = s.substring(r.getLineStart(i), r.getLineEnd(i, visibleEnd = true)).trim()
                        if (r.isLineEllipsized(i)) wrong += "cut: $where: $s"
                        val x = n.boundsInRoot.left + (r.getLineLeft(i) + r.getLineRight(i)) / 2; val y = n.boundsInRoot.top + r.getLineBaseline(i)
                        middle += part to ink(part, px, (st.fontWeight ?: FontWeight.Normal).weight, tight = '°' in s && px > 40f).translate(x, y)
                    }
                }
                val arrow = rule.onAllNodesWithTag("qibla_arrow", useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
                arrow?.let { middle += "the arrow" to Rect(it.left + 3f, it.top + 5f, it.right - 3f, it.bottom - 5f) }
                val turn = next.heading?.let { Qibla.turn(it, bearing) }
                if (next.name.startsWith("heading") && kotlin.math.abs(turn!!) > 6) {
                    val way = words.getString(if (turn > 0) R.string.qibla_turn_right else R.string.qibla_turn_left)
                    if (way !in lines) wrong += "the way to turn is not whole: $where: $lines"
                    else if (arrow == null) wrong += "no arrow: $where"
                    else middle.filter { it.first in way && it.first.isNotEmpty() }.forEach { (s, b) -> if ((arrow.center.x > b.center.x) != (turn > 0)) wrong += "the arrow on the wrong side: $where: $s" }
                    val km = lines.count { words.getString(R.string.qibla_distance, WearText(c).count(Qibla.from(c.point).distanceKm.toLong())) == it }
                    if (next.name == "heading 60" || next.name == "heading 130") told += "$where: ${if (km == 1) "with" else "without"} the kilometres; " + middle.joinToString { "${it.first} ${"%.0f".format(Locale.ROOT, it.second.height / 2)}" }
                }
                // As calm as it always was on the larger watches (the owner's): air between the figure, the words and the line under them.
                if (dp >= 225 && text == 1f && lang in listOf("en", "ar") && next.name.startsWith("heading") && kotlin.math.abs(turn!!) > 6 && middle.size >= 4) {
                    val figure = middle.first { '°' in it.first && it.second.height > 40f }.second
                    val rest = middle.filter { it.first != "the arrow" && it.second.top > figure.bottom - 1f }.map { it.second }.sortedBy { it.top }
                    val gaps = listOf(rest[0].top - figure.bottom, rest[1].top - rest[0].bottom).map { it / 2 }
                    if (next.name == "heading 60") told += "$where: the gaps ${gaps.joinToString { "%.1f".format(Locale.ROOT, it) }} dp"
                    if (gaps[0] < 9f || gaps[1] < 6.5f) wrong += "too close together: $where: ${gaps.joinToString { "%.1f".format(Locale.ROOT, it) }} dp"
                }
                // The letters in all 36 places.
                val letters = WearText(c).let { t -> t.other?.compass ?: if (t.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W") }
                val nearest = HashMap<String, Pair<Float, String>>()
                val size = 15f * text * 2
                for (l in letters) {
                    val laid = measurer.measure(l, letterStyle, density = Density(2f, text))
                    val own = ink(l, size, 600).translate(0f, laid.firstBaseline - laid.size.height / 2f)
                    for (a in 0 until 360 step 10) {
                        val at = own.translate(dp + ring * sin(Math.toRadians(a.toDouble())).toFloat(), dp - ring * cos(Math.toRadians(a.toDouble())).toFloat())
                        for ((s, b) in middle) {
                            seen++
                            val d = apart(at, b) / 2
                            if (d < (nearest[s]?.first ?: 99f)) nearest[s] = d to "$l at $a"
                        }
                    }
                }
                for ((s, near) in nearest) {
                    if (near.first < least) { least = near.first; leastAt = "$where: \"$s\", ${near.second}" }
                    if (near.first < 3f) wrong += "${"%.1f".format(Locale.ROOT, near.first)} dp: $where: \"$s\", ${near.second}"
                }
                for (i in middle.indices) for (j in 0 until i) if (apart(middle[i].second, middle[j].second) < 1.5f) wrong += "one on the other: $where: ${middle[j].first} and ${middle[i].first}"
                if (lang in listOf("en", "de", "es", "fr", "ru", "ar") && next.name in listOf("heading 60", "heading 90", "heading 220", "arrived", "figure of eight")) {
                    val picture = Shots.drawView(rule.activity.window.decorView)
                    Shots.save(picture, "qibla_air_${lang}_${dp}_${text}_${next.name.replace(' ', '_')}")
                    // The letters are where this test looks for them: the red one, North, at this heading.
                    if (next.name == "heading 60") {
                        val a = Math.toRadians(-60.0); val x = (dp + ring * sin(a)).toInt(); val y = (dp - ring * cos(a)).toInt()
                        val red = (-12..12).sumOf { i -> (-12..12).count { j -> picture.getPixel(x + i, y + j).let { p -> android.graphics.Color.red(p) > 170 && android.graphics.Color.green(p) < 120 } } }
                        if (red < 40) wrong += "North is not drawn where this test looks for it: $where ($red px)"
                    }
                }
            }
        }
        val report = "$seen distances, ${wrong.size} wrong, the least ${"%.1f".format(Locale.ROOT, least)} dp at $leastAt\n" + wrong.joinToString("\n") + "\n\n" + told.joinToString("\n")
        File("build/screenshots").apply { mkdirs() }.resolve("qibla_letters_$dp.txt").writeText(report)
        assertEquals(report.lines().take(60).joinToString("\n") + "\n", 0, wrong.size)
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class QiblaLetters192Test : QiblaLetters(192) { @Test fun distance() = lettersKeepTheirDistance() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class QiblaLetters208Test : QiblaLetters(208) { @Test fun distance() = lettersKeepTheirDistance() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class QiblaLetters225Test : QiblaLetters(225) { @Test fun distance() = lettersKeepTheirDistance() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class QiblaLetters240Test : QiblaLetters(240) { @Test fun distance() = lettersKeepTheirDistance() }
