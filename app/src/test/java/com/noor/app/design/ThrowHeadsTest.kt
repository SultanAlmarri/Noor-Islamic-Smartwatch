package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.data.*
import com.noor.app.ui.timetable.*
import com.noor.app.ui.today.DayCache
import com.noor.app.util.Formatter
import com.noor.prayer.*
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.*

/** Throwaway (never committed). */
private fun heads(rule: AndroidComposeTestRule<*, ComponentActivity>, width: String) {
    val out = StringBuilder()
    val app = RuntimeEnvironment.getApplication() as NoorApplication
    val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
    val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val tables = app.container.timetables
    @Suppress("UNCHECKED_CAST")
    val h = RenderHarness(rule as AndroidComposeTestRule<androidx.test.ext.junit.rules.ActivityScenarioRule<ComponentActivity>, ComponentActivity>)
    h.clock = ZonedDateTime.of(2027, 2, 11, 14, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
    val table: @Composable (PaddingValues) -> Unit = { pad ->
        val state = Schedule.state(h.clock, place.zone) { d -> DayCache(tables).get(s, place, profile, d) }
        val source = object : TableSource {
            override val basis: Any = 1
            override fun cached(month: TableMonth) = Timetables.build(month, place, profile, s.copy(theme = h.theme), tables)
            override suspend fun load(month: TableMonth) = cached(month)
        }
        key(h.language, h.fontScale) { TimetableContent(pad, h.settings, place, profile, PrayerProvider.authority(s, place), h.clock.atZone(place.zone).toLocalDate(), state.next.date to state.next.prayer, source, null, {}, { _, _ -> }) }
    }
    h.screen = table
    h.start()
    for (scale in listOf(1f, 1.3f)) for (lang in Langs.all.filter { it.offered }) {
        h.fontScale = scale; h.language = lang.tag
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        val f = Formatter(lang == Langs.AR, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, lang))
        val names = (Prayer.entries.map { f.prayerName(it) } + Prayer.entries.map { f.prayerNameShort(it) }).distinct()
        out.append("$width x$scale ${lang.tag}:")
        for (n in names) for (node in rule.onAllNodes(hasText(n), useUnmergedTree = true).fetchSemanticsNodes()) {
            val r = ArrayList<TextLayoutResult>(); node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
            r.firstOrNull()?.let { out.append(" $n ${"%.1f".format(java.util.Locale.ROOT, it.layoutInput.style.fontSize.value)}sp") }
        }
        out.appendLine()
        if (scale == 1f) h.shot("throw_heads_${width}_${lang.tag}")
    }
    File("build/screenshots").mkdirs()
    File("build/screenshots/throw_heads_$width.txt.png").writeText(out.toString())
    File("build/design").listFiles()!!.filter { it.name.startsWith("throw_heads_$width") }.forEach { it.copyTo(File("build/screenshots", it.name), overwrite = true) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class ThrowHeads412Test { @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(); @Test fun all() = heads(rule, "412") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class ThrowHeads360Test { @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(); @Test fun all() = heads(rule, "360") }
