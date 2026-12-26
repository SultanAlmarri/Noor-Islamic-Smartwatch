package com.noor.wear

import android.text.StaticLayout
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphIntrinsics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.ResourceBuilders
import com.noor.alerts.AdhanService
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchWeather
import com.noor.prayer.text.Joined
import com.noor.prayer.text.Langs
import com.noor.testing.steadyComposeRule
import com.noor.wear.alert.WatchAdhanScreen
import com.noor.wear.alert.watchRing
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.WatchState
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.tile.ToolsTileService
import com.noor.wear.tile.WeatherTileService
import com.noor.wear.ui.AlertSettingsScreen
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.math.hypot

/**
 * 0.37 (night of 25 December 2026): a prayer's name is never cut on the watch: not in the app (the first screen, the
 * day's list, the alerts page, the Adhan's screen) and not on the three tiles, in every language, on round watches of
 * 192, 208, 225 and 240 dp, at the watch's normal and largest text (1.24), with 12-hour times, before each of the six
 * times of a Friday. Until 0.36 the list cut "Jumu'ah" and "Maghrib" beside "Now", in English at normal text.
 * Software renders, not a watch. The findings: `build/screenshots/names_<screens|tiles>_<dp>.txt`; pictures: `names_*.png` beside them.
 */
internal object Names {
    /** Dubai's 12:05 PM is the widest of its times; London's summer has two-digit hours late in the evening. */
    val friday: LocalDate = LocalDate.of(2026, 11, 6)
    val texts = listOf(1f, 1.24f)

    /** How many pixels of the letters' ink, below, are outside the text's own box or outside a part of the tile that holds it. */
    fun feetCut(v: TextView): Float {
        val l = v.layout ?: return 0f
        if (v.text.isEmpty()) return 0f
        val i = l.lineCount - 1
        val ink = android.graphics.Rect().also { v.paint.getTextBounds(v.text.toString(), l.getLineStart(i), l.getLineEnd(i), it) }
        var foot = v.totalPaddingTop + l.getLineBaseline(i) + ink.bottom.toFloat()
        var cut = 0f
        var at: View? = v
        while (at != null) {
            cut = maxOf(cut, foot - at.height)
            foot += at.top
            at = at.parent as? View
        }
        return cut
    }
    /**
     * (26 December 2026) The lines of a text, where they are not what they are with [Joined]'s marks in it: Android 15's line
     * breaker takes a word for wider than it is drawn where a number stands against letters that read the other way, and a
     * text is broken or cut that has its room. Null: nothing of the kind.
     */
    fun numberBreaks(n: SemanticsNode, r: TextLayoutResult): String? {
        val i = r.layoutInput; val t = i.text.text; val marked = Joined.of(t)
        if (marked == t) return null
        fun lines(s: String): List<String> {
            val l = TextMeasurer(i.fontFamilyResolver, i.density, n.layoutInfo.layoutDirection, 0)
                .measure(AnnotatedString(s), i.style, overflow = i.overflow, softWrap = i.softWrap, maxLines = i.maxLines, constraints = Constraints.fixedWidth(n.size.width))
            return (0 until l.lineCount).map { s.substring(l.getLineStart(it), l.getLineEnd(it, visibleEnd = true)).filter { ch -> ch != '\u200E' && ch != '\u200F' } + if (l.isLineEllipsized(it)) "…" else "" }
        }
        val now = lines(t); val could = lines(marked)
        return if (now == could) null else now.joinToString(" | ") + ", not " + could.joinToString(" | ")
    }
    fun numberBreaks(v: TextView): String? {
        val t = v.text.toString(); val marked = Joined.of(t)
        if (marked == t || v.width == 0) return null
        fun lines(s: String): List<String> {
            val b = StaticLayout.Builder.obtain(s, 0, s.length, v.paint, v.width - v.totalPaddingLeft - v.totalPaddingRight).setTextDirection(v.textDirectionHeuristic).setIncludePad(v.includeFontPadding)
                .setBreakStrategy(v.breakStrategy).setHyphenationFrequency(v.hyphenationFrequency)
            if (v.maxLines > 0) b.setMaxLines(v.maxLines).setEllipsize(v.ellipsize)
            val l = b.build()
            return (0 until l.lineCount).map { s.substring(l.getLineStart(it), l.getLineEnd(it)).trim().filter { ch -> ch != '\u200E' && ch != '\u200F' } + if (l.getEllipsisCount(it) > 0) "…" else "" }
        }
        val now = lines(t); val could = lines(marked)
        return if (now == could) null else now.joinToString(" | ") + ", not " + could.joinToString(" | ")
    }
    val configs: List<WatchConfig> = Langs.shipped.flatMap { l ->
        (if (l == Langs.AR || l == Langs.UR || l == Langs.BN) listOf(false, true) else listOf(false)).map { TestConfigs.dubai(l.tag, it) }
    }
    val pictured = setOf("en", "ar", "es", "de", "bn")
    fun WatchConfig.tag() = language + if (arabicDigits) "-digits" else ""

    /** A minute before each of Friday's six times: that one is the next, the one before it the one we are in. */
    fun moments(c: WatchConfig): List<Pair<Prayer, Instant>> = Prayer.entries.mapNotNull { p -> c.day(friday).instant(p)?.let { p to it.minusSeconds(60) } }
    fun names(t: WearText): Set<String> = Prayer.entries.flatMap { listOf(t.name(it, friday), t.name(it, friday.plusDays(1))) }.toSet()
    /** One of [names] stands in [s] as a word of its own (the Hijri month "Джумада" is not "Джума"). */
    fun holds(s: String, names: Set<String>): Boolean = names.any { Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(it) + "(?![\\p{L}\\p{M}])").containsMatchIn(s) }
    fun report(name: String, seen: Int, wrong: List<String>, smallest: String): String =
        ("$seen names looked at, ${wrong.size} wrong, the smallest $smallest\n" + wrong.joinToString("\n")).also { File("build/screenshots").mkdirs(); File("build/screenshots/names_$name.txt").writeText(it) }
}

abstract class PrayerNamesOnScreens(private val dp: Int) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private enum class Page { HOME, ALERTS, ADHAN }
    private data class Case(val config: WatchConfig, val text: Float, val prayer: Prayer, val at: Instant, val page: Page)

    fun everyNameIsWhole() = with(Names) {
        var case by mutableStateOf(Case(configs[0], 1f, Prayer.ASR, TestConfigs.afternoon, Page.HOME))
        rule.setContent {
            val now = case
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                    NoorWearTheme(now.config) { t ->
                        NoorScaffold {
                            when (now.page) {
                                Page.HOME -> HomeScreen(now.config, t, { now.at }, HomeExtras())
                                Page.ALERTS -> AlertSettingsScreen(SettingsUi(WatchState(now.config, ConfigSource.WATCH,
                                    LocalSetup(alertsOn = true, alertPrayers = Prayer.entries.toSet()), false, null)), t, SettingsActions())
                                Page.ADHAN -> WatchAdhanScreen(watchRing(AdhanService.Playing(title = "", body = "", atMs = now.at.toEpochMilli() + 60_000L, prayer = now.prayer), now.config, t), {}, {})
                            }
                        }
                    }
                }
            }
        }
        val wrong = linkedSetOf<String>()
        var seen = 0
        var least = 99f; var leastAt = ""
        fun look(c: Case, where: String, circle: Boolean) {
            rule.waitForIdle()
            val names = names(WearText(c.config))
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val r = laidOut(n) ?: continue
                val s = r.layoutInput.text.text
                numberBreaks(n, r)?.let { wrong += "broken for a number: $dp dp, ${c.config.tag()}, text ${c.text}, $where: $it" }
                if (!holds(s, names)) continue
                seen++
                val size = drawnPx(r) / 2f
                val what = "$dp dp, ${c.config.tag()}, text ${c.text}, $where: \"$s\" (${"%.1f".format(size)} dp)"
                if (size < least) { least = size; leastAt = what }
                if (r.didOverflowHeight || (0 until r.lineCount).any { r.isLineEllipsized(it) || r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1f }) wrong += "cut: $what"
                else if (circle && !inside(n, r)) wrong += "over the round edge: $what"
            }
        }
        for (c in configs) for (text in texts) for ((p, at) in moments(c)) {
            val home = Case(c, text, p, at, Page.HOME)
            case = home
            rule.mainClock.advanceTimeBy(600)
            look(home, "first screen", circle = true)
            val list = rule.onNode(hasScrollToIndexAction())
            for (row in listOf(3, 6)) { list.performScrollToIndex(row); look(home, "the day's list", circle = false) }
            if (c.language in pictured && (c.language != "ar" || c.arabicDigits) && !(c.language == "bn" && c.arabicDigits) && p == Prayer.ASR) {
                list.performScrollToIndex(4); rule.mainClock.advanceTimeBy(3500); rule.waitForIdle()
                Shots.save(Shots.drawView(rule.activity.window.decorView), "names_list_${c.language}_${dp}_$text")
            }
            val adhan = Case(c, text, p, at, Page.ADHAN)
            case = adhan
            look(adhan, "the Adhan's screen", circle = true)
            val place = rule.onNodeWithTag("ring_place").fetchSemanticsNode().boundsInRoot
            val hide = rule.onNodeWithTag("ring_hide").fetchSemanticsNode().boundsInRoot
            if (hide.top - place.bottom < 2f) wrong += "the place and Hide meet: $dp dp, ${c.tag()}, text $text, ${p.name}"
            if (c.language in pictured && (c.language != "ar" || c.arabicDigits) && !(c.language == "bn" && c.arabicDigits) && p == Prayer.SHURUQ)
                Shots.save(Shots.drawView(rule.activity.window.decorView), "names_adhan_${c.language}_${dp}_$text")
            if (p == Prayer.FAJR) {
                val alerts = Case(c, text, p, at, Page.ALERTS)
                case = alerts
                rule.waitForIdle()
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(WearText(c).name(Prayer.FAJR), substring = true))
                look(alerts, "the alerts page", circle = false)
            }
        }
        val told = report("screens_$dp", seen, wrong.toList(), leastAt)
        assertEquals(told.lines().take(60).joinToString("\n") + "\n", 0, wrong.size)
        assertEquals("a name smaller than 12 dp: $leastAt\n", true, least >= 11.95f)
    }

    private fun laidOut(n: SemanticsNode): TextLayoutResult? =
        mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull()

    /** The size the letters are drawn at, px. (A text that sizes itself still tells the size it was first given: the lines say.) */
    private fun drawnPx(r: TextLayoutResult): Float = with(r.layoutInput) {
        val given = with(density) { style.fontSize.toPx() }
        if (r.lineCount != 1 || r.isLineEllipsized(0)) return given
        val whole = ParagraphIntrinsics(text.text, style, emptyList(), density, fontFamilyResolver).maxIntrinsicWidth
        return given * ((r.getLineRight(0) - r.getLineLeft(0)) / whole).coerceAtMost(1f)
    }

    /** The letters' own box (from the baseline up by the size) within the round screen. */
    private fun inside(n: SemanticsNode, r: TextLayoutResult): Boolean {
        val c = dp.toFloat()   // (2 px a dp: the radius in px)
        val b = n.boundsInRoot
        val size = drawnPx(r)
        return (0 until r.lineCount).all { i ->
            val base = b.top + r.getLineBaseline(i)
            // (From the middle of its place: a centred or right-to-left text is told as laid out across all the room it was offered.)
            val half = (r.getLineRight(i) - r.getLineLeft(i)) / 2
            listOf(b.center.x - half, b.center.x + half).all { x -> listOf(base, base - size * 0.72f).all { y -> hypot(x - c, y - c) <= c } }
        }
    }
}

abstract class PrayerNamesOnTiles(private val dp: Int) {
    fun everyNameIsWhole() = with(Names) {
        val wrong = linkedSetOf<String>()
        var seen = 0
        var least = 99f; var leastAt = ""
        for (text in texts) {
            RuntimeEnvironment.setFontScale(text)
            val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            val device = DeviceParametersBuilders.DeviceParameters.Builder().setScreenWidthDp(dp).setScreenHeightDp(dp).setScreenDensity(2f).setFontScale(text)
                .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND).build()
            for (c in configs) for ((p, at) in moments(c)) {
                val t = WearText(c)
                val iv = Intervals.upcoming(c, at)
                val names = names(t) + iv.take(3).map { t.shortName(it.next) }
                val tiles = listOf(
                    Triple("prayer tile", PrayerTileService.prayerLayout(activity, device, c, iv[0], iv.drop(1).take(2)), ResourceBuilders.Resources.Builder().setVersion("1").build()),
                    Triple("Minhad tile", ToolsTileService.layout(activity, device, c, friday, 254, iv[0]), ToolsTileService.resources()),
                    Triple("weather tile", WeatherTileService.layout(activity, device, c, weather(at), at.toEpochMilli()), WeatherTileService.resources()),
                )
                for ((where, root, resources) in tiles) {
                    val picture = Shots.tile(activity, root, resources, dp * 2)
                    if (c.language in pictured && (c.language != "ar" || c.arabicDigits) && !(c.language == "bn" && c.arabicDigits) && p == Prayer.DHUHR)
                        Shots.save(picture, "names_${where.substringBefore(' ').lowercase()}_${c.language}_${dp}_$text")
                    // (What fitted until 0.36 is still there: the sky's word gives way only where there is no room for it.)
                    if (where == "weather tile" && c.language == "en" && text == 1f && views(activity.window.decorView).none { it.text.toString() == "Partly cloudy" })
                        wrong += "no room for the sky's word: $dp dp, ${c.tag()}, text $text"
                    for (v in views(activity.window.decorView)) {
                        val s = v.text.toString()
                        numberBreaks(v)?.let { wrong += "broken for a number: $dp dp, ${c.tag()}, text $text, $where: $it" }
                        if (!holds(s, names)) continue
                        seen++
                        val l = v.layout
                        val what = "$dp dp, ${c.tag()}, text $text, $where: \"$s\" (${"%.1f".format(v.textSize / 2f)} dp)"
                        if (v.textSize / 2f < least) { least = v.textSize / 2f; leastAt = what }
                        if (l == null || v.height == 0) { wrong += "not shown: $what"; continue }
                        if ((0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.lineCount > v.maxLines || l.getLineEnd(l.lineCount - 1) < v.text.length || (0 until l.lineCount).any { l.getLineWidth(it) > v.width + 1f })
                            wrong += "cut: $what"
                        else if (!inside(v)) wrong += "over the round edge or under the tile's next part: $what"
                        // (Bengali's vowel signs hang below the line: a column a dp too tall cut them off.)
                        else if (feetCut(v) > 0.5f) wrong += "feet cut by ${"%.1f".format(feetCut(v))} px: $what"
                    }
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        val told = report("tiles_$dp", seen, wrong.toList(), leastAt)
        assertEquals(told.lines().take(60).joinToString("\n") + "\n", 0, wrong.size)
    }

    /** An hour each side of the moment and a day on, so that the weather tile has its line of the next prayer. */
    private fun weather(at: Instant): WatchWeather {
        val t0 = at.epochSecond / 3600 * 3600
        return WatchWeather(true, fetchedAt = at.epochSecond - 600, sentAt = at.toEpochMilli() - 600_000L, placeEn = "Dubai", placeAr = "دبي", lat = 25.2, lon = 55.3,
            now = WatchWeather.Hour(at.epochSecond, 31.2f, 10, 2, WatchWeather.Sky.PARTLY), feelsLike = 33f, day = Names.friday, high = 33.6f, low = 24.4f,
            hours = (0 until WatchWeather.HOURS).map { k -> WatchWeather.Hour(t0 + k * 3600L, 31f, 0, 1, WatchWeather.Sky.PARTLY, false) })
    }

    private fun views(v: View): List<TextView> = when (v) {
        is TextView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { views(v.getChildAt(it)) }
        else -> emptyList()
    }

    /** The letters' own box within the round tile, and within every part of the layout that holds the text. */
    private fun inside(v: TextView): Boolean {
        val l = v.layout
        val c = dp.toFloat()
        var x0 = v.totalPaddingLeft.toFloat(); var y0 = v.totalPaddingTop.toFloat()
        val boxes = (0 until l.lineCount).map { i -> floatArrayOf(l.getLineLeft(i), l.getLineBaseline(i) - v.textSize * 0.72f, l.getLineRight(i), l.getLineBaseline(i).toFloat()) }
        var view: View = v
        while (true) {
            if (boxes.any { y0 + it[1] < -1f || y0 + it[3] > view.height + 1f }) return false
            val parent = view.parent as? ViewGroup ?: break
            x0 += view.left; y0 += view.top
            if (parent.id == android.R.id.content) break
            view = parent
        }
        return boxes.all { b -> listOf(x0 + b[0], x0 + b[2]).all { x -> listOf(y0 + b[1], y0 + b[3]).all { y -> hypot(x - c, y - c) <= c } } }
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class PrayerNamesOnScreens192Test : PrayerNamesOnScreens(192) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class PrayerNamesOnScreens208Test : PrayerNamesOnScreens(208) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class PrayerNamesOnScreens225Test : PrayerNamesOnScreens(225) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class PrayerNamesOnScreens240Test : PrayerNamesOnScreens(240) { @Test fun whole() = everyNameIsWhole() }

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class PrayerNamesOnTiles192Test : PrayerNamesOnTiles(192) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class PrayerNamesOnTiles208Test : PrayerNamesOnTiles(208) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class PrayerNamesOnTiles225Test : PrayerNamesOnTiles(225) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class PrayerNamesOnTiles240Test : PrayerNamesOnTiles(240) { @Test fun whole() = everyNameIsWhole() }
