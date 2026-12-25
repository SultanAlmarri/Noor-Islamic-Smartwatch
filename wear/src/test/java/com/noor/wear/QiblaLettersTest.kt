package com.noor.wear

import android.graphics.Paint
import android.graphics.Rect as InkBox
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.wear.compose.material3.Text
import com.noor.prayer.WatchConfig
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassIssue
import com.noor.prayer.qibla.CompassQuality
import com.noor.prayer.qibla.Qibla
import com.noor.shared.compass.CompassReading
import com.noor.wear.ui.Gold
import com.noor.wear.ui.Ink
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Numeral
import com.noor.wear.ui.QiblaContent
import com.noor.wear.ui.Screen
import com.noor.wear.ui.Type
import com.noor.wear.ui.WholeText
import com.noor.wear.ui.rememberWhole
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

    private data class Case(val config: WatchConfig, val text: Float, val name: String, val heading: Double?, val quality: CompassQuality, val issue: CompassIssue?, val old: Boolean = false)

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
    /** Every line of text on the screen, by its own ink; [lines]: the texts. */
    private fun look(lines: MutableList<String>, cut: (String) -> Unit): MutableList<Pair<String, Rect>> {
        val middle = mutableListOf<Pair<String, Rect>>()
        for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
            val r = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull() ?: continue
            val s = r.layoutInput.text.text; val st = r.layoutInput.style
            val px = with(r.layoutInput.density) { st.fontSize.toPx() }
            lines += s.replace('\n', ' ')
            for (i in 0 until r.lineCount) {
                val part = s.substring(r.getLineStart(i), r.getLineEnd(i, visibleEnd = true)).trim()
                if (r.isLineEllipsized(i)) cut(s)
                val x = n.boundsInRoot.left + (r.getLineLeft(i) + r.getLineRight(i)) / 2; val y = n.boundsInRoot.top + r.getLineBaseline(i)
                middle += part to ink(part, px, (st.fontWeight ?: FontWeight.Normal).weight, tight = '°' in s && px > 40f).translate(x, y)
            }
        }
        return middle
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
                        val reading = now.heading?.let { CompassReading(it, 1.6, 6.0, 3, 45.0, 45.0, 4.0, CompassAssessment(now.quality, setOfNotNull(now.issue)), CompassReading.Source.ROTATION_VECTOR) }
                        if (now.old) OldMiddle(now.config, t, reading) else QiblaContent(now.config, t, reading, true)
                    }
                }
            }
        }
        val wrong = linkedSetOf<String>(); val told = linkedSetOf<String>()
        val groups = LinkedHashMap<String, MutableList<Triple<Float, Float, String>>>()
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
                val lines = mutableListOf<String>()
                val middle = look(lines) { wrong += "cut: $where: $it" }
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
                // The owner's watch and the larger one: as it always was, wherever that is clear of the letters.
                if (dp >= 225 && text == 1f && lang in listOf("en", "ar")) {
                    case = next.copy(old = true)
                    Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(600)
                    check(shown == case) { "the old layout is not shown" }
                    val old = look(mutableListOf()) { }
                    rule.onAllNodesWithTag("qibla_arrow", useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot?.let { old += "the arrow" to Rect(it.left + 3f, it.top + 5f, it.right - 3f, it.bottom - 5f) }
                    val clear = old.minOf { (_, b) -> letters.minOf { l ->
                        val laid = measurer.measure(l, letterStyle, density = Density(2f, text)); val own = ink(l, size, 600).translate(0f, laid.firstBaseline - laid.size.height / 2f)
                        (0 until 360 step 2).minOf { a -> apart(own.translate(dp + ring * sin(Math.toRadians(a.toDouble())).toFloat(), dp - ring * cos(Math.toRadians(a.toDouble())).toFloat()), b) } } } / 2
                    val now = middle.map { it.first }; val then = old.map { it.first }
                    val moved = if (now == then) middle.zip(old).maxOf { (n, o) -> maxOf(kotlin.math.abs(n.second.left - o.second.left), kotlin.math.abs(n.second.right - o.second.right), kotlin.math.abs(n.second.top - o.second.top), kotlin.math.abs(n.second.bottom - o.second.bottom)) } / 2 else 99f
                    fun gaps(m: List<Pair<String, Rect>>) = m.filter { it.first != "the arrow" }.map { it.second }.sortedBy { it.top }.zipWithNext { x, y -> (y.top - x.bottom) / 2 }
                    val said = "$where: the old one ${"%.1f".format(Locale.ROOT, clear)} dp from the letters, moved by ${"%.1f".format(Locale.ROOT, moved)}; gaps then ${gaps(old).joinToString { "%.1f".format(Locale.ROOT, it) }}, now ${gaps(middle).joinToString { "%.1f".format(Locale.ROOT, it) }}"
                    told += said
                    if (now != then) wrong += "other lines than before: $said: $then, $now"
                    // (One place for all turns of as many figures, so that nothing moves as the degrees count down.)
                    groups.getOrPut("$lang ${if (next.name.startsWith("heading")) "${turn!! > 0} ${kotlin.math.abs(turn) >= 99.5}" else next.name}") { mutableListOf() } += Triple(clear, moved, said)
                    if (now == then && next.name.startsWith("heading")) gaps(middle).zip(gaps(old)).take(2).forEach { (n, o) -> if (n < minOf(10f, o) - 0.6f) wrong += "too close together: $said" }
                }
            }
        }
        for ((_, all) in groups) if (all.minOf { it.first } >= 3.3f) all.filter { it.second > 1f }.forEach { wrong += "moved without need: ${it.third}" }
        val report = "$seen distances, ${wrong.size} wrong, the least ${"%.1f".format(Locale.ROOT, least)} dp at $leastAt\n" + wrong.joinToString("\n") + "\n\n" + told.joinToString("\n")
        File("build/screenshots").apply { mkdirs() }.resolve("qibla_letters_$dp.txt").writeText(report)
        assertEquals(report.lines().take(60).joinToString("\n") + "\n", 0, wrong.size)
    }
}

/** The Qibla's middle as it was until 25 December 2026 (ae630957), to compare with: only the places count, not the colours. */
@Composable
private fun OldMiddle(c: WatchConfig, t: WearText, reading: CompassReading?) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val q = Qibla.from(c.point)
    val turn = reading?.let { Qibla.turn(it.trueHeadingDeg, q.bearingDeg) }
    val hint = when {
        reading == null -> stringResource(R.string.qibla_starting)
        CompassIssue.NOT_FLAT in reading.assessment.issues -> stringResource(R.string.qibla_hold_level)
        reading.assessment.quality == CompassQuality.POOR -> stringResource(R.string.qibla_calibrate)
        else -> null
    }
    val aligned = hint == null && turn != null && kotlin.math.abs(turn) <= 3
    val clear = Screen.width() / 2 - 42.dp
    val beside = clear * 1.86f - 20.dp
    val sub = if (turn == null || aligned || hint != null) "" else stringResource(if (turn > 0) R.string.qibla_turn_right else R.string.qibla_turn_left)
    val oneLine = rememberWhole(sub, Type.row, beside, 40.dp, 1, least = 12.5.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 52.dp)) {
        if (hint != null) {
            if (reading != null) Box(Modifier.padding(bottom = 6.dp).size(40.dp))
            WholeText(hint, Type.body, Ink, width = clear * 1.7f, height = 62.dp, lines = 4)
            return@Column
        }
        if (aligned) {
            Box(Modifier.padding(bottom = 4.dp).size(38.dp))
            WholeText(stringResource(R.string.qibla_facing), Type.title, Ink, width = clear * 1.7f, height = 48.dp, lines = 2)
        } else {
            Numeral(t.degrees(kotlin.math.abs(turn!!)), if (kotlin.math.abs(turn) >= 99.5 || oneLine == null) Screen.sp(38f, 50f) else Screen.sp(46f, 56f), Modifier.padding(bottom = 2.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.wrapContentWidth(unbounded = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (turn < 0) Box(Modifier.testTag("qibla_arrow").size(16.dp))
                    if (oneLine != null) Text(sub, style = oneLine, color = Gold, maxLines = 1, softWrap = false)
                    else WholeText(sub, Type.row, Gold, width = beside, height = 34.dp, lines = 2)
                    if (turn > 0) Box(Modifier.testTag("qibla_arrow").size(16.dp))
                }
            }
        }
        Text(stringResource(R.string.qibla_bearing_label, t.degrees(q.bearingDeg)), style = Type.note, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
        Text(stringResource(R.string.qibla_distance, t.count(q.distanceKm.toLong())), style = Type.note, textAlign = TextAlign.Center, maxLines = 1)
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
