package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.timetable.Table
import com.noor.app.ui.timetable.TableDay
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TableSource
import com.noor.app.ui.timetable.TimetableContent
import com.noor.app.ui.timetable.dayStands
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/**
 * (25 December 2026) Today's row in the timetable shows where the day stands: its lower edge is lit from Fajr to now, with
 * a soft light at now; after Isha all of it, before Fajr none. Read from the pixels, against the same page without it: in
 * English, Arabic and Urdu (from the right), by day and by night. Never behind a letter, and nothing more is said of it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class TimetableDayLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val times = mapOf(Prayer.FAJR to 339, Prayer.SHURUQ to 419, Prayer.DHUHR to 743, Prayer.ASR to 919, Prayer.MAGHRIB to 1061, Prayer.ISHA to 1140)
    private var minute by mutableStateOf<Int?>(null)

    @Test fun whereTheDayStands() {
        assertNull(dayStands(times, 338)); assertEquals(0f, dayStands(times, 339)!!, 0f); assertEquals(1.5f, dayStands(times, 581)!!, 0f)
        assertEquals(4f, dayStands(times, 1061)!!, 0f); assertEquals(5f, dayStands(times, 1140)!!, 0f); assertEquals(5f, dayStands(times, 1439)!!, 0f)
        assertNull("a time that does not occur", dayStands(times + (Prayer.ISHA to null), 900))
        // The far north: Isha after midnight, or Fajr before it.
        assertEquals(4.5f, dayStands(times + (Prayer.MAGHRIB to 1300) + (Prayer.ISHA to 40), 1390)!!, 0f)
        assertEquals(0.5f, dayStands(times + (Prayer.FAJR to 1430) + (Prayer.SHURUQ to 180), 85)!!, 0f)
    }

    @Test fun itIsDrawnThere() {
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        val today = LocalDate.of(2026, 12, 25) // a Friday: its noon has a word under it
        val h = RenderHarness(rule)
        val source = object : TableSource {
            override val basis: Any = 1
            override fun cached(month: TableMonth) = Table(month, month.dates(0).map { TableDay(it, HijriDate.of(it, 0), times, false) })
            override suspend fun load(month: TableMonth) = cached(month)
        }
        h.screen = { pad -> TimetableContent(pad, h.settings, place, profile, null, today, today to Prayer.ASR, source, null, {}, { _, _ -> }, minute = minute) }
        h.start()
        val app = RuntimeEnvironment.getApplication()
        val wrong = mutableListOf<String>()
        fun settle() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        fun picture(): Bitmap {
            settle()
            val root = rule.activity.window.decorView
            return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        fun far(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) for (lang in listOf(Langs.EN, Langs.AR, Langs.UR)) {
            h.theme = theme; h.language = lang.tag; minute = null
            settle()
            val f = Formatter(lang == Langs.AR, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, lang))
            val heads = Prayer.entries.map { p ->
                listOf(f.prayerName(p), f.prayerNameShort(p)).distinct().flatMap { rule.onAllNodes(hasText(it), useUnmergedTree = true).fetchSemanticsNodes() }.first().boundsInRoot.center.x
            }
            fun row() = rule.onAllNodes(hasContentDescription(f.gregorian(today), substring = true)).fetchSemanticsNodes().single()
            val box = row().boundsInRoot
            val said = row().config.getOrNull(SemanticsProperties.ContentDescription)
            val plain = picture()
            val px = rule.density.density
            val edge = (box.bottom - px).toInt() // a dp above the row's lower edge
            for ((now, stands) in listOf(200 to null, 339 to 0f, 581 to 1.5f, 743 to 2f, 990 to 3.5f, 1100 to 4.5f, 1200 to 5f)) {
                minute = now
                val at = "${theme.name.lowercase()} ${lang.tag} $now"
                val lit = picture()
                if (lang != Langs.UR) java.io.File("build/design").apply { mkdirs() }.resolve("day_line_${theme.name.lowercase()}_${lang.tag}_$now.png").outputStream().use { out ->
                    Bitmap.createBitmap(lit, 0, (box.top - 60 * px).toInt(), lit.width, (box.height + 120 * px).toInt()).compress(Bitmap.CompressFormat.PNG, 100, out) }
                /** How much the pixel at [x], [up] dp above the row's edge, differs from the page without the light. */
                fun change(x: Float, up: Float = 0f) = (edge - (up * px).toInt()).let { y -> far(plain.getPixel(x.toInt(), y), lit.getPixel(x.toInt(), y)) }
                fun x(s: Float) = s.toInt().coerceAtMost(4).let { i -> heads[i] + (heads[i + 1] - heads[i]) * (s - i) }
                if (row().config.getOrNull(SemanticsProperties.ContentDescription) != said) wrong += "$at: the row says something else"
                for (i in 0 until 5) for (part in listOf(0.2f, 0.8f)) {
                    val s = i + part; val c = change(x(s))
                    // (Beside the light itself the edge is in its glow: neither lit nor unlit.)
                    if (stands != null && abs(x(s) - x(stands)) < 44 * px && stands < 5f) continue
                    if (stands != null && s < stands) { if (c < 40) wrong += "$at: the edge at $s is not lit ($c)" }
                    else if (c > 0) wrong += "$at: the edge at $s is lit ($c)"
                }
                if (stands != null && change(x(stands) + (if (stands == 5f) (if (lang.rtl) 3 else -3) * px else 0f)) < 40) wrong += "$at: no light where the day stands"
                // Never behind a letter: nothing changes from the row's top to the foot of the word under Friday's noon.
                var y = box.top.toInt() + 1; val foot = (box.bottom - 7.5f * px).toInt()
                var worst = 0
                while (y < foot) { var k = box.left.toInt() + 1; while (k < box.right) { worst = maxOf(worst, far(plain.getPixel(k, y), lit.getPixel(k, y))); k += 2 }; y++ }
                if (worst > 0) wrong += "$at: the light reaches the figures ($worst)"
                val word = heads[2]; var w = 0
                for (dy in 0..6) for (dx in -30..30) { val c = plain.getPixel((word + dx).toInt(), edge - (2.5f * px).toInt() - dy); val d = lit.getPixel((word + dx).toInt(), edge - (2.5f * px).toInt() - dy); w = maxOf(w, far(c, d)) }
                if (w > 0) wrong += "$at: the light lies behind the word under noon ($w)"
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
