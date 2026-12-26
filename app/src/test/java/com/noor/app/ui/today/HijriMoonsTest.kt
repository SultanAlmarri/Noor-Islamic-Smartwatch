package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.weather.MoonMonth
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * (26 December 2026) By Hijri month every day stands on the Moon of its evening: the app's own Moon, its lit side as seen
 * from the place and never mirrored by the language; the chosen day a gold ring, every number readable on both parts of the
 * Moon. Without a place, and by Gregorian month, a day has no Moon and the chosen one its gold disc. Today is a gold number
 * by either.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class HijriMoonsTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private val dubai = GeoPoint(25.2048, 55.2708) to ZoneId.of("Asia/Dubai")
    private val sydney = GeoPoint(-33.8688, 151.2093) to ZoneId.of("Australia/Sydney")

    private class Case(val name: String, val theme: ThemeMode, val arabic: Boolean, val at: Pair<GeoPoint, ZoneId>?, val hijri: Boolean = true)

    @Test fun theNumbersAreReadOnBothParts() {
        fun ratio(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        for (i in MoonInk.entries) {
            for ((what, ink) in listOf("number" to i.number, "small" to i.small, "accent" to i.accent)) for ((part, ground) in listOf("lit" to i.lit, "dark" to i.dark))
                assertTrue("$i: the $what on the $part part ${ratio(ink, ground)}", ratio(ink, ground) >= 4.5f)
            assertTrue("$i: the lit part is told from the dark one", ratio(i.lit, i.dark) >= 1.3f && i.lit.luminance() > i.dark.luminance())
        }
    }

    @Test fun itIsTheMoonPagesMoon() {
        val dates = (1..31).map { LocalDate.of(2026, 12, it) }
        for ((point, zone) in listOf(dubai, sydney)) {
            val page = MoonMonth.of(YearMonth.of(2026, 12), zone, point)
            EveningMoon.of(dates, zone, point).forEachIndexed { i, m ->
                assertEquals("${dates[i]}", page.lit[i], m.lit, 0f); assertEquals("${dates[i]}", page.waxing[i] != (point.latitude < 0), m.litRight)
            }
        }
    }

    /** The month beside is ready before it is asked for: it slides in with its Moons, also while the phone is busy. */
    @Test fun aMonthBringsItsMoons() {
        SkyCompute.synchronous = false
        val today = LocalDate.of(2026, 12, 25); var adjust by androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            NoorTheme(ThemeMode.LIGHT) {
                Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) {
                    CalendarPicker(today, today, adjust, Formatter(false, Numerals.WESTERN, TimeFormat.H12), {}, Modifier.padding(12.dp), startHijri = true, moonAt = dubai)
                }
            }
        }
        val px = rule.density.density
        fun lit(d: LocalDate): Boolean {
            val root = rule.activity.window.decorView
            val shot = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            val o = rule.onAllNodes(hasContentDescription(Formatter(false, Numerals.WESTERN, TimeFormat.H12).gregorianDate(d), substring = true)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.center ?: return false
            val q = MoonInk.Day.lit.toArgb()
            return shot.getPixel((o.x - 15 * px).toInt(), o.y.toInt()).let { p -> listOf(0, 8, 16).all { abs((p shr it and 255) - (q shr it and 255)) <= 6 } }
        }
        val full = LocalDate.of(2026, 12, 24); val next = LocalDate.of(2027, 1, 22)
        var tries = 0
        while (!lit(full) && tries++ < 100) { Thread.sleep(50); rule.waitForIdle(); rule.mainClock.advanceTimeBy(300) }
        assertTrue("this month has its Moons", lit(full))
        repeat(20) { Thread.sleep(20); rule.waitForIdle() }
        // Every worker of the background is kept from here on.
        val workers = maxOf(2, Runtime.getRuntime().availableProcessors()); val busy = java.util.concurrent.CountDownLatch(workers); val go = java.util.concurrent.CountDownLatch(1)
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        repeat(workers) { scope.launch { busy.countDown(); go.await() } }
        try {
            assertTrue("the background is busy", busy.await(10, java.util.concurrent.TimeUnit.SECONDS))
            rule.onNode(hasContentDescription(rule.activity.getString(com.noor.app.R.string.next_page))).performClick()
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            assertTrue("the next month came with its Moons", lit(next))
            // The Hijri date a day on, by the calendar's own + : the days keep their Moons while the new ones are worked out.
            adjust = 1
            rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            assertTrue("a day's correction took the Moons away", lit(next))
        } finally { go.countDown() }
    }

    @Test fun eachDayStandsOnItsMoon() {
        SkyCompute.synchronous = true
        val today = LocalDate.of(2026, 12, 25); val chosen = LocalDate.of(2026, 12, 22)
        var case by mutableStateOf(Case("", ThemeMode.DARK, false, dubai))
        fun f(arabic: Boolean) = Formatter(arabic, Numerals.WESTERN, TimeFormat.H12)
        rule.setContent {
            key(case) {
                NoorTheme(case.theme) {
                    CompositionLocalProvider(LocalLayoutDirection provides if (case.arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) {
                            CalendarPicker(chosen, today, 0, f(case.arabic), {}, Modifier.padding(12.dp), startHijri = case.hijri, moonAt = case.at)
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>(); val px = rule.density.density
        for (c in listOf(
            Case("night_en", ThemeMode.DARK, false, dubai), Case("day_en", ThemeMode.LIGHT, false, dubai), Case("night_ar", ThemeMode.DARK, true, dubai), Case("day_ar", ThemeMode.LIGHT, true, dubai),
            Case("south_day_en", ThemeMode.LIGHT, false, sydney), Case("no_place", ThemeMode.LIGHT, false, null), Case("gregorian", ThemeMode.LIGHT, false, dubai, hijri = false),
        )) {
            case = c
            rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val shot = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            java.io.File("build/design").apply { mkdirs() }.resolve("hijri_moons_${c.name}.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            fun cell(d: LocalDate) = rule.onAllNodes(hasContentDescription(f(c.arabic).gregorianDate(d), substring = true)).fetchSemanticsNodes().first().also { n ->
                if ("oon" in n.config[SemanticsProperties.ContentDescription].joinToString()) wrong += "${c.name}: $d says something of the Moon"
            }.boundsInRoot.center
            fun near(p: Int, k: Color) = k.toArgb().let { q -> listOf(0, 8, 16).all { abs((p shr it and 255) - (q shr it and 255)) <= 6 } }
            fun at(d: LocalDate, dx: Float, dy: Float = 0f) = cell(d).let { shot.getPixel((it.x + dx * px).toInt(), (it.y + dy * px).toInt()) }
            val gold = if (c.theme == ThemeMode.DARK) com.noor.app.ui.theme.NightColors.gold else com.noor.app.ui.theme.DayColors.gold
            val ink = if (c.theme == ThemeMode.DARK) MoonInk.Night else MoonInk.Day
            val moons = c.at != null && c.hijri
            val today1 = if (moons) ink.accent else if (c.theme == ThemeMode.DARK) com.noor.app.ui.theme.NightColors.goldText else com.noor.app.ui.theme.DayColors.goldText
            fun accents(d: LocalDate) = cell(d).let { o -> (-9..9).sumOf { x -> (-12..0).count { y -> near(shot.getPixel((o.x + x * px).toInt(), (o.y + y * px).toInt()), today1) } } }
            // Today by either calendar: a gold number, and no ring.
            // (Without Moons the chosen day's number stands on its gold disc, so gold there says nothing.)
            if (accents(today) < 5 || moons && accents(chosen) > 0) wrong += "${c.name}: today's number is not told apart (${accents(today)}, the chosen one ${accents(chosen)})"
            for (r in listOf(20.75f, 21.4f)) if (near(at(today, -r), gold)) wrong += "${c.name}: today has a ring"
            if (!moons) {
                if (!near(at(chosen, -15f), gold)) wrong += "${c.name}: the chosen day's disc is not as it was"
                if (near(at(LocalDate.of(2026, 12, 13), 15f), ink.lit) || near(at(LocalDate.of(2026, 12, 13), 15f), ink.dark)) wrong += "${c.name}: a Moon where there is none"
                continue
            }
            // The 4th: a waxing crescent; the 15th: full; the 25th: a waning one. South of the equator the other way round.
            val s = if (c.at == sydney) -1 else 1
            for ((d, left, right) in listOf(Triple(LocalDate.of(2026, 12, 13), false, true), Triple(LocalDate.of(2026, 12, 24), true, true), Triple(LocalDate.of(2027, 1, 3), true, false))) {
                if (!near(at(d, -15f * s), if (left) ink.lit else ink.dark)) wrong += "${c.name} $d: ${Integer.toHexString(at(d, -15f * s))} on the ${if (s > 0) "left" else "right"}"
                if (!near(at(d, 15f * s), if (right) ink.lit else ink.dark)) wrong += "${c.name} $d: ${Integer.toHexString(at(d, 15f * s))} on the ${if (s > 0) "right" else "left"}"
            }
            // The new Moon (the 29th): dark to its edge, without a rim.
            for (r in listOf(15f, 17.9f, 18.3f)) for (q in listOf(-r, r)) if (!near(at(LocalDate.of(2027, 1, 7), q), ink.dark)) wrong += "${c.name}: the new Moon has a rim at $q (${Integer.toHexString(at(LocalDate.of(2027, 1, 7), q))})"
            if (!near(at(chosen, -20.75f), gold) || !near(at(chosen, 0f, -20.75f), gold)) wrong += "${c.name}: the chosen day has no ring"
            if (near(at(chosen, -15f), gold)) wrong += "${c.name}: the chosen day's Moon is hidden"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
