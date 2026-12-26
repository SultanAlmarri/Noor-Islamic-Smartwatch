package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassIssue
import com.noor.prayer.qibla.CompassQuality
import com.noor.prayer.qibla.Qibla
import com.noor.shared.compass.CompassReading
import com.noor.testing.steadyComposeRule
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchState
import com.noor.wear.ui.AlertPrayersScreen
import com.noor.wear.ui.AlertSettingsScreen
import com.noor.wear.ui.CalendarScreen
import com.noor.wear.ui.DisplaySettingsScreen
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.LocationScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Progress
import com.noor.wear.ui.QiblaContent
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsScreen
import com.noor.wear.ui.SettingsUi
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihOptionsScreen
import com.noor.wear.ui.TasbihScreen
import com.noor.wear.ui.TimesSettingsScreen
import com.noor.wear.ui.WelcomeActions
import com.noor.wear.ui.WelcomeScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlin.math.hypot

/**
 * 0.37 (night of 25 December 2026): the words of the watch app's other pages stand whole in every language, on round
 * watches of 192, 208, 225 and 240 dp, at the watch's normal and largest text (1.24): the Qibla in each of its states,
 * the tasbih's counter and its options, the first start, the place, the settings and the calendar. No text is cut, ends
 * in dots, breaks inside a word, runs over the round edge or into another text (the last two on the pages that do not
 * scroll). The findings: `build/screenshots/words_<page>_<dp>.txt`.
 */
abstract class OtherScreensWhole(private val dp: Int) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private class Page(val name: String, val scrolls: Boolean, val screen: @Composable (WatchConfig, WearText) -> Unit)
    private data class Case(val config: WatchConfig, val text: Float, val page: Page)

    private val day: LocalDate = LocalDate.of(2026, 11, 6)
    private val place = SetupPlace(GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    private fun reading(heading: Double, quality: CompassQuality = CompassQuality.GOOD, issues: Set<CompassIssue> = emptySet()) =
        CompassReading(heading, 1.6, 6.0, 3, 45.0, 45.0, 4.0, CompassAssessment(quality, issues), CompassReading.Source.ROTATION_VECTOR)

    private fun qibla(name: String, reading: (Double) -> CompassReading?, compass: Boolean = true, at: GeoPoint? = null) = Page("Qibla, $name", false) { c, t ->
        val here = if (at == null) c else c.copy(point = at)
        QiblaContent(here, t, reading(Qibla.from(here.point).bearingDeg), compass)
    }
    private fun counter(name: String, s: TasbihState) = Page("tasbih, $name", false) { _, t -> TasbihScreen(s, t, TasbihControls(today = { day })) }
    private fun unsaved(name: String, s: TasbihState) = Page("tasbih, not saved, $name", false) { _, t -> TasbihScreen(s, t, TasbihControls(today = { day }, unsaved = true)) }
    private fun ui(c: WatchConfig, own: Boolean, phone: PhoneLink.Phone = PhoneLink.Phone.CONNECTED, sync: Progress = Progress.IDLE) = SettingsUi(
        WatchState(c, if (own) ConfigSource.WATCH else ConfigSource.PHONE, LocalSetup(place, hijriAdjust = -1, alertsOn = true, alertPrayers = Prayer.entries.toSet()), !own, null), phone, sync, "0.37.0")

    fun qiblaWhole() = whole("qibla", listOf(
        qibla("starting", { null }), qibla("wrist not level", { reading(it, issues = setOf(CompassIssue.NOT_FLAT)) }),
        qibla("figure of eight", { reading(it, CompassQuality.POOR) }), qibla("turn right 40", { reading(it - 40) }), qibla("turn left 40", { reading(it + 40) }),
        qibla("turn left 170", { reading(it + 170) }), qibla("arrived", { reading(it) }), qibla("no compass", { null }, compass = false),
        qibla("in Makkah", { null }, at = GeoPoint(21.4227, 39.8262)),
    ))
    fun tasbihWhole() = whole("tasbih", TasbihPreset.entries.flatMap { p ->
        p.steps.indices.map { i -> counter("${p.name} ${i + 1} at 0", TasbihState(p, stepIndex = i, day = day, today = 254, lifetime = 5000)) }
    } + listOf(counter("after 17, second round", TasbihState(TasbihPreset.AFTER_PRAYER, 1, 17, 2, day, 1254, 5000)), counter("99 of 100, fourth round", TasbihState(TasbihPreset.SALAWAT, 0, 99, 3, day, 1254, 5000)),
        counter("free 1254", TasbihState(TasbihPreset.FREE, 0, 1254, 0, day, 1254, 5000)),
        unsaved("17", TasbihState(TasbihPreset.AFTER_PRAYER, 1, 17, 2, day, 1254, 5000)), unsaved("a long phrase", TasbihState(TasbihPreset.AFTER_PRAYER, 3, 0, 0, day, 1254, 5000)),
        unsaved("free 1254", TasbihState(TasbihPreset.FREE, 0, 1254, 0, day, 1254, 5000)),
        Page("tasbih options", true) { _, t -> TasbihOptionsScreen(TasbihState(day = day, today = 1254, lifetime = 125_400), t, true, day, {}, {}, {}) }))
    fun startWhole() = whole("start", listOf(LocateStatus.Idle, LocateStatus.Working, LocateStatus.NoPermission, LocateStatus.Unavailable).flatMap { l ->
        listOf(Page("first start, $l", true) { _, _ -> WelcomeScreen(WelcomeActions(locate = l, phoneConnected = l == LocateStatus.Working)) },
            Page("place, $l", true) { _, t -> LocationScreen(t, l, if (l == LocateStatus.Idle) emptyList() else null, false, {}, {}, {}) })
    })
    fun settingsWhole() = whole("settings", listOf(
        Page("settings, own", true) { c, t -> SettingsScreen(ui(c, true, PhoneLink.Phone.NOT_REACHABLE), t, SettingsActions(faceSummary = "")) },
        Page("settings, the phone's, not synced", true) { c, t -> SettingsScreen(ui(c, false, sync = Progress.FAILED), t, SettingsActions()) },
        Page("times, own", true) { c, t -> TimesSettingsScreen(ui(c, true), t, SettingsActions()) }, Page("times, the phone's", true) { c, t -> TimesSettingsScreen(ui(c, false), t, SettingsActions()) },
        Page("display", true) { c, t -> DisplaySettingsScreen(ui(c, true), t, SettingsActions()) }, Page("alerts, own", true) { c, t -> AlertSettingsScreen(ui(c, true), t, SettingsActions()) },
        Page("alerts, the phone's", true) { c, t -> AlertSettingsScreen(ui(c, false), t, SettingsActions()) }, Page("prayers that alert", true) { _, t -> AlertPrayersScreen(LocalSetup(place), t) { _, _ -> } },
        Page("calendar", true) { c, t -> CalendarScreen(c, t, day) },
    ))

    private val shots = setOf("Qibla, turn right 40", "Qibla, turn left 170", "Qibla, figure of eight", "Qibla, arrived", "tasbih, HAWQALA 1 at 0", "tasbih, AFTER_PRAYER 4 at 0", "tasbih, TAHLIL 1 at 0", "Qibla, in Makkah", "tasbih, after 17, second round",
        "first start, Unavailable", "settings, the phone's, not synced")

    private fun whole(what: String, pages: List<Page>) {
        var case by mutableStateOf(Case(Names.configs[0], 1f, pages[0]))
        var shown: Case? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val now = case
            SideEffect { shown = now }
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) { NoorWearTheme(now.config) { t -> NoorScaffold { now.page.screen(now.config, t) } } }
            }
        }
        // (The clock stands still between two looks, so the change is handed on by hand: without it each look saw the page before.)
        fun show(next: Case) {
            case = next
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(800)
            check(shown == next) { "$next is not the page shown" }
        }
        val wrong = linkedSetOf<String>()
        var seen = 0
        for (c in Names.configs) for (text in Names.texts) for (page in pages) {
            show(Case(c, text, page))
            val where = "$dp dp, ${with(Names) { c.tag() }}, text $text, ${page.name}"
            fun look() {
                val boxes = mutableListOf<Pair<String, Rect>>()
                for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                    val r = laidOut(n) ?: continue
                    val s = r.layoutInput.text.text
                    if (s.isBlank()) continue
                    seen++
                    Names.numberBreaks(n, r)?.let { wrong += "broken for a number: $where: $it" }
                    val lines = (0 until r.lineCount).map { s.substring(r.getLineStart(it), r.getLineEnd(it)) }
                    val shown = lines.joinToString(" | ") + if (r.getLineEnd(r.lineCount - 1) < s.length) " (of \"$s\")" else ""
                    when {
                        r.getLineEnd(r.lineCount - 1) < s.trimEnd().length || lettersCut(r) || (0 until r.lineCount).any { r.isLineEllipsized(it) } -> wrong += "cut: $where: $shown"
                        (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1f } -> wrong += "wider than its room: $where: $shown"
                        lines.dropLast(1).any { it.isNotEmpty() && !it.last().isWhitespace() && it.last() !in "-\u200B\u2010\u00AD/–" } -> wrong += "breaks inside a word: $where: $shown"
                        !page.scrolls && !inside(n, r) -> wrong += "over the round edge: $where: $shown"
                    }
                    if (!page.scrolls) boxes += letters(n, r).map { s to it }
                    // (The counter's words are inside its progress ring, whose inner edge is 10 dp from the screen's.)
                    if (!page.scrolls && page.name.startsWith("tasbih") && !inside(n, r, 20f)) wrong += "into the ring: $where: $shown"
                }
                // The counter's two round buttons are clear of the words too (their signs' own places, and the disc of 40 to 44 dp round each).
                for (id in listOf(R.string.tasbih_undo, R.string.tasbih_options)) for (n in rule.onAllNodes(hasContentDescription(RuntimeEnvironment.getApplication().localizedFor(c).getString(id)), useUnmergedTree = true).fetchSemanticsNodes()) {
                    val disc = n.boundsInRoot.center; val r = if (dp < 210) 40f else 44f
                    for ((s, b) in boxes) if (!page.scrolls && hypot(disc.x - disc.x.coerceIn(b.left, b.right), disc.y - disc.y.coerceIn(b.top, b.bottom)) < r) wrong += "over a button: $where: $s"
                }
                for (i in boxes.indices) for (j in 0 until i) if (boxes[i].first != boxes[j].first && boxes[i].second.overlaps(boxes[j].second)) wrong += "one over the other: $where: \"${boxes[j].first}\" and \"${boxes[i].first}\""
            }
            look()
            // (To look at: a few pages in a few languages.)
            val lang = with(Names) { c.tag() }
            if (lang in listOf("en", "de", "es", "fr", "ms", "ar") && page.name in shots)
                Shots.save(Shots.drawView(rule.activity.window.decorView), "page_${page.name.replace(Regex("[^A-Za-z0-9]+"), "_")}_${lang}_${dp}_$text")
            if (page.scrolls) {
                val list = rule.onNode(hasScrollToIndexAction())
                var i = 2
                while (i < 14 && runCatching { list.performScrollToIndex(i) }.isSuccess) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); look(); i += 2 }
            }
        }
        val told = "$seen texts looked at, ${wrong.size} wrong\n" + wrong.joinToString("\n")
        File("build/screenshots").apply { mkdirs() }.resolve("words_${what}_$dp.txt").writeText(told)
        assertEquals(told.lines().take(80).joinToString("\n") + "\n", 0, wrong.size)
    }

    private fun laidOut(n: SemanticsNode): TextLayoutResult? =
        mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull()

    /** Whether the letters themselves reach out of the box the text is clipped to (a line's empty space above and below may). */
    private fun lettersCut(r: TextLayoutResult): Boolean = r.didOverflowHeight &&
        (r.getLineBaseline(r.lineCount - 1) + px(r) * 0.25f > r.size.height + 0.5f || r.getLineBaseline(0) - px(r) * 0.75f < -0.5f)

    private fun px(r: TextLayoutResult) = with(r.layoutInput) { with(density) { style.fontSize.toPx() } }

    /** The letters' own box in each line: from the baseline up by the size, about the middle of their place. */
    private fun letters(n: SemanticsNode, r: TextLayoutResult): List<Rect> = (0 until r.lineCount).map { i ->
        val b = n.boundsInRoot
        val half = (r.getLineRight(i) - r.getLineLeft(i)) / 2
        val base = b.top + r.getLineBaseline(i)
        Rect(b.center.x - half, base - px(r) * 0.72f, b.center.x + half, base)
    }

    private fun inside(n: SemanticsNode, r: TextLayoutResult, edge: Float = 0f): Boolean {
        val c = dp.toFloat()   // (2 px a dp: the radius in px)
        val b = n.boundsInRoot
        return (0 until r.lineCount).all { i ->
            val base = b.top + r.getLineBaseline(i)
            val half = (r.getLineRight(i) - r.getLineLeft(i)) / 2
            listOf(b.center.x - half, b.center.x + half).all { x -> listOf(base, base - px(r) * 0.72f).all { y -> hypot(x - c, y - c) <= c - edge } }
        }
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class OtherScreens192Test : OtherScreensWhole(192) {
    @Test fun qibla() = qiblaWhole()
    @Test fun tasbih() = tasbihWhole()
    @Test fun start() = startWhole()
    @Test fun settings() = settingsWhole()
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w208dp-h208dp-round-watch-xhdpi")
class OtherScreens208Test : OtherScreensWhole(208) {
    @Test fun qibla() = qiblaWhole()
    @Test fun tasbih() = tasbihWhole()
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class OtherScreens225Test : OtherScreensWhole(225) {
    @Test fun qibla() = qiblaWhole()
    @Test fun tasbih() = tasbihWhole()
    @Test fun start() = startWhole()
    @Test fun settings() = settingsWhole()
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class OtherScreens240Test : OtherScreensWhole(240) {
    @Test fun qibla() = qiblaWhole()
    @Test fun tasbih() = tasbihWhole()
}
