package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.WatchConfig
import com.noor.shared.geo.GazetteerStore
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/**
 * 0.38 (25 December 2026, seen on a Wear OS emulator: "Dubai Internati…"): the place's name on the first screen stands whole,
 * inside the ring and clear of the date above it, with the longest names the app's own list of places has in English, Arabic
 * and Urdu, on the smallest round watch and a large one.
 */
abstract class PlaceNameWhole(private val dp: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePlaceIsWhole() {
        val places = runBlocking { GazetteerStore(ApplicationProvider.getApplicationContext()).get() }.places
        fun longest(names: Sequence<String>, most: Int) = names.distinct().filter { it.length <= most && "http" !in it }.sortedByDescending { it.length }.take(40).toList()
        val latin = longest(places.asSequence().map { it.name }, 34) + longest(places.asSequence().map { it.name }, 30) + longest(places.asSequence().map { it.name }, 26) + listOf("Dubai International Financial Centre", "Dubai", "Umm Al Quwain", "Diamond Head / Kapahulu / Saint Louis Heights")
        val arabic = longest(places.asSequence().mapNotNull { it.nameAr }, 34) + longest(places.asSequence().mapNotNull { it.nameAr }, 26) + listOf("مركز دبي المالي العالمي", "دبي")
        val cases = latin.map { TestConfigs.dubai("en").copy(placeEn = it, placeNames = emptyMap()) } +
            arabic.flatMap { n -> listOf("ar", "ur").map { TestConfigs.dubai(it, arabicDigits = true).copy(placeAr = n, placeNames = emptyMap()) } }
        var case by mutableStateOf(cases[0]); var shown: WatchConfig? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val now = case; SideEffect { shown = now }
            key(now) { NoorWearTheme(now) { t -> NoorScaffold { HomeScreen(now, t, { TestConfigs.afternoon }, HomeExtras()) } } }
        }
        val ring = dp - 2 * (4 + 5 + 2); val wrong = linkedSetOf<String>(); val sizes = mutableListOf<String>(); var missing = 0; var respelt = 0
        for (c in cases) {
            case = c; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(300); check(shown == c)
            // (As the watch spells it: its letters plain, [PlaceNaming.plain].)
            val listed = if (c.language == "en") c.placeEn else c.placeAr!!
            val name = if (c.language == "en") com.noor.prayer.geo.PlaceNaming.plain(listed, c.countryCode, com.noor.prayer.text.Langs.EN) else listed
            val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
                mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.singleOrNull()?.let { n to it }
            }
            val flat = { s: String -> s.replace(Regex("(?<=[^ ][-–])\n"), "").replace('\n', ' ') }
            // No word of the list's own spelling that the watch writes otherwise ("Zubaydīyah") is anywhere on the screen.
            val raw = listed.split(' ', '-', '–').filter { it.isNotEmpty() && it !in name }
            if (raw.isNotEmpty()) {
                respelt++
                for ((_, q) in texts) raw.filter { it in flat(q.layoutInput.text.text) }.forEach { wrong += "in the list's spelling: $it of $listed" }
            }
            val part = name.split('،', ',', '/', '(').first().trim()
            val found = texts.singleOrNull { flat(it.second.layoutInput.text.text).let { s -> part in s || s.endsWith("…") } }
            if (found == null) { wrong += "not shown: ${c.language}: $name"; continue }
            val (n, r) = found
            val s = r.layoutInput.text.text; val px = with(r.layoutInput) { with(density) { style.fontSize.toPx() } }
            val what = "$dp dp, ${c.language}, %.1f dp: ${s.replace("\n", " | ")}".format(java.util.Locale.ROOT, px / 2)
            sizes += what
            if (r.hasVisualOverflow || (0 until r.lineCount).any { r.isLineEllipsized(it) } || r.lineCount != s.count { it == '\n' } + 1) wrong += "cut: $what"
            // Whole: every name up to 26 letters on the smallest watch and up to 30 on a large one, and the one it was seen with.
            // A longer one: whole, or as many of its words as there is room for, never a part of one.
            val put = flat(s)
            if (part !in put) {
                missing++
                if (part.length <= (if (dp < 200) 26 else 30) || "Financial" in part || "المالي" in part) wrong += "not whole: $what"
                val said = put.substringAfter(c.countryCode?.let { com.noor.prayer.geo.Flags.emoji(it) } ?: "").trim().removeSuffix("…")
                if (!put.endsWith("…") || !part.startsWith(said) || part[said.length] !in " -–") wrong += "cut within a word: $what"
                if (Regex("[ –-]\\p{Ll}{1,3}$|[ ,،–-]$").containsMatchIn(said)) wrong += "ends at a small word: $what"
            }
            if (px / 2 < 8.99f) wrong += "under 9 dp: $what"
            for (i in 0 until r.lineCount) {
                val base = n.boundsInRoot.top + r.getLineBaseline(i); val half = (r.getLineRight(i) - r.getLineLeft(i)) / 2
                if (listOf(-half, half).any { x -> listOf(base, base - px * 0.72f).any { y -> hypot(x, y - dp) > ring + 1f } }) wrong += "into the ring: $what"
            }
            val top = n.boundsInRoot.top + r.getLineBaseline(0) - px * 0.72f
            for ((m, q) in texts) if (m.id != n.id && q.layoutInput.text.text.isNotBlank() && m.boundsInRoot.top < n.boundsInRoot.top) {
                val foot = m.boundsInRoot.top + q.getLineBaseline(q.lineCount - 1)
                if (top < foot + 4f) wrong += "nearer than 2 dp to ${q.layoutInput.text.text}: $what"
                // (Two lines push the date up: it too stays clear of what is above it.)
                val high = m.boundsInRoot.top + q.getLineBaseline(0) - with(q.layoutInput) { with(density) { style.fontSize.toPx() } } * 0.72f
                for ((o, w) in texts) if (o.id != m.id && w.layoutInput.text.text.isNotBlank() && o.boundsInRoot.top < m.boundsInRoot.top && kotlin.math.abs(m.boundsInRoot.center.x - dp) < 6 && kotlin.math.abs(o.boundsInRoot.center.x - dp) < 6 &&
                    high < o.boundsInRoot.top + w.getLineBaseline(w.lineCount - 1) + 4f) wrong += "the date nearer than 2 dp to ${w.layoutInput.text.text}: $what"
            }
            if (listed in listOf("Dubai International Financial Centre", "مركز دبي المالي العالمي", "Dubai", latin[0], arabic[0])) Shots.save(Shots.drawView(rule.activity.window.decorView), "placename_${dp}_${c.language}_${sizes.size}")
        }
        File("build/screenshots").apply { mkdirs() }.resolve("place_name_$dp.txt").writeText("${wrong.size} wrong, $missing of ${cases.size} not whole\n" + wrong.joinToString("\n") + "\n\n" + sizes.joinToString("\n"))
        assertTrue(sizes.size > 100)
        assertTrue("only $respelt names the watch spells otherwise than the list", respelt >= 40)
        assertEquals(wrong.take(40).joinToString("\n") + "\n", 0, wrong.size)
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class PlaceNameWhole192Test : PlaceNameWhole(192)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class PlaceNameWhole227Test : PlaceNameWhole(227)
