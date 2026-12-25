package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TableSource
import com.noor.app.ui.timetable.TimetableContent
import com.noor.app.ui.timetable.Timetables
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) The six names over the timetable's columns, on a small phone (360 dp) in every language: one long
 * name made all six tiny (German "Sonnenaufgang" 5.7 sp, Spanish "Salida del sol" 6.7 sp, English's are 10.9). They are at
 * least 9 sp now, whole in their columns, and a screen reader still says the full name.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class TimetableNamesSizeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theNamesCanBeRead() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val tables = app.container.timetables
        val h = RenderHarness(rule)
        h.clock = ZonedDateTime.of(2027, 2, 11, 14, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.screen = { pad ->
            val source = object : TableSource {
                override val basis: Any = 1
                override fun cached(month: TableMonth) = Timetables.build(month, place, profile, s, tables)
                override suspend fun load(month: TableMonth) = cached(month)
            }
            key(h.language) { TimetableContent(pad, h.settings, place, profile, PrayerProvider.authority(s, place), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 11) to Prayer.ASR, source, null, {}, { _, _ -> }) }
        }
        h.start()
        for (lang in Langs.all.filter { it.offered }) {
            h.language = lang.tag
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            val f = Formatter(lang == Langs.AR, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, lang))
            for (p in Prayer.entries) {
                val nodes = listOf(f.prayerName(p), f.prayerNameShort(p)).distinct().flatMap { rule.onAllNodes(hasText(it), useUnmergedTree = true).fetchSemanticsNodes() }
                assertEquals("${lang.tag} $p over its column once", 1, nodes.size)
                val config = nodes.single().config
                val laid = ArrayList<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(it) }.single()
                val size = laid.layoutInput.style.fontSize.value
                assertTrue("${lang.tag} ${laid.layoutInput.text}: $size sp", size >= 9f)
                assertTrue("${lang.tag} ${laid.layoutInput.text} is whole", !laid.hasVisualOverflow)
                val said = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: laid.layoutInput.text.text
                assertEquals("${lang.tag}, said in full", f.prayerName(p), said)
            }
        }
    }
}
