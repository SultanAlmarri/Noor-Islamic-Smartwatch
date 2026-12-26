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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Places
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.text.Langs
import com.noor.testing.steadyComposeRule
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchState
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Progress
import com.noor.wear.ui.SettingsActions
import com.noor.wear.ui.SettingsScreen
import com.noor.wear.ui.SettingsUi
import com.noor.wear.ui.TimesSettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/** To look at only: every authority's name in the closing line of the watch's Settings and Prayer times, on 192 dp. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class AuthorityNameShotsTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private data class Case(val config: WatchConfig, val text: Float, val times: Boolean)
    private val place = SetupPlace(GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    @Test fun names() {
        fun config(lang: String, profile: String) = TestConfigs.dubai(lang).copy(profileId = profile)
        var case by mutableStateOf(Case(config("en", "dubai_iacad"), 1f, false))
        var shown: Case? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val now = case
            SideEffect { shown = now }
            key(now) {
                CompositionLocalProvider(LocalDensity provides Density(2f, now.text)) {
                    NoorWearTheme(now.config) { t -> NoorScaffold {
                        val ui = SettingsUi(WatchState(now.config, ConfigSource.PHONE, LocalSetup(place, hijriAdjust = -1, alertsOn = true, alertPrayers = Prayer.entries.toSet()), true, System.currentTimeMillis() - 60_000L), PhoneLink.Phone.CONNECTED, Progress.IDLE, "0.38.0")
                        if (now.times) TimesSettingsScreen(ui, t, SettingsActions()) else SettingsScreen(ui, t, SettingsActions(faceSummary = "Minhad"))
                    } }
                }
            }
        }
        val told = mutableListOf<String>()
        for (lang in listOf("en", "ar", "ur")) for (text in listOf(1f, 1.24f)) for (times in listOf(false, true)) for (p in Profiles.ALL) {
            val next = Case(config(lang, p.id), text, times)
            case = next
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(800)
            check(shown == next)
            val list = rule.onNode(hasScrollToIndexAction())
            var i = 0
            while (runCatching { list.performScrollToIndex(i + 1) }.isSuccess) { i++; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(60) }
            // (To the very end, as a finger leaves it.)
            repeat(3) { list.performTouchInput { swipeUp() }; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1500) }
            val name = Places.authorityName(p.nameEn, p.nameAr, Langs.byTag(lang)!!)
            val where = "$lang, text $text, ${if (times) "Prayer times" else "Settings"}, ${p.id}"
            val node = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                .firstOrNull { n -> n.config[SemanticsProperties.Text].any { it.text.startsWith(name) } }
            val r = node?.let { n -> mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull() }
            if (node == null || r == null) { told += "NOT FOUND: $where: $name"; continue }
            val s = r.layoutInput.text.text
            val lines = (0 until r.lineCount).map { s.substring(r.getLineStart(it), r.getLineEnd(it)) }
            val px = with(r.layoutInput) { with(density) { style.fontSize.toPx() } }
            val b = node.boundsInRoot
            val edge = (0 until r.lineCount).minOf { l ->
                val base = b.top + r.getLineBaseline(l); val half = (r.getLineRight(l) - r.getLineLeft(l)) / 2
                listOf(b.center.x - half, b.center.x + half).minOf { x -> listOf(base, base - px * 0.72f).minOf { y -> 192f - hypot(x - 192f, y - 192f) } }
            }
            val broken = lines.dropLast(1).filter { it.isNotEmpty() && !it.last().isWhitespace() && it.last() !in "-\u200B\u2010\u00AD/–" }
            val cut = r.getLineEnd(r.lineCount - 1) < s.length || r.hasVisualOverflow || (0 until r.lineCount).any { r.isLineEllipsized(it) }
            told += listOfNotNull(if (cut) "CUT" else null, if (broken.isNotEmpty()) "WORD BROKEN" else null, if (edge < 0) "OVER THE EDGE" else null).joinToString(" ").ifEmpty { "ok" } +
                ": $where: ${r.lineCount} lines, ${"%.1f".format(edge / 2)} dp from the edge: ${lines.joinToString(" | ") { it.trimEnd('\n') }}"
            if (p.id in setOf("dubai_iacad", "jor", "iz_bih") && (lang != "ur" || p.id == "dubai_iacad"))
                Shots.save(Shots.drawView(rule.activity.window.decorView), "authority_${p.id}_${lang}_${if (times) "times" else "settings"}_$text")
        }
        File("build/screenshots").apply { mkdirs() }.resolve("authority_names.txt").writeText(told.joinToString("\n"))
    }
}
