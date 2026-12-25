package com.noor.app.ui.weather

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.noor.app.ui.components.alive.firstSight
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * (The owner, 25 December 2026: "go through the whole app and make it more alive") The weather's instruments set themselves when they
 * first come into sight: the dial sweeps to its reading, the rain's bars grow from now on, the water rises. Held here:
 * - each moves when it first comes into sight, and not before anyone sees it;
 * - every word and figure of the tile stands in the first frame, as in the last;
 * - all of it is over within 500 ms, and then the picture is the still one, to the pixel;
 * - once a visit: scrolled away and back, it stands;
 * - with "Remove animations" nothing moves at all.
 * The forecast is Open-Meteo's real answer for Dubai of 9 December 2026. Robolectric; one test (DataStore). Pictures: build/living.
 */
private var PROBE: @androidx.compose.runtime.Composable () -> Unit = {}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h400dp-xhdpi")
class LivingTilesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var lang by mutableStateOf("en"); private var alive by mutableStateOf(false); private var visit by mutableIntStateOf(0)
    private var scroll = ScrollState(0)
    private lateinit var res: android.content.res.Resources

    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val zone = ZoneId.of("Asia/Dubai"); private val day = LocalDate.of(2026, 12, 9)
    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
    private fun prayers(d: LocalDate) = listOf(Prayer.FAJR to at(d, 5, 31), Prayer.SHURUQ to at(d, 6, 51), Prayer.DHUHR to at(d, 12, 19), Prayer.ASR to at(d, 15, 18), Prayer.MAGHRIB to at(d, 17, 38), Prayer.ISHA to at(d, 18, 56))
    // (No rain fell in Dubai's real answer: an evening's rain is written into it, or the bars would not be there to grow.)
    private val reading by lazy {
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L); val now = Instant.ofEpochSecond(1796785632L + 8 * 3600L)
        for (i in 0 until fc.hourly.size) if (fc.hourly.time[i] in now.epochSecond + 7200..now.epochSecond + 40_000) fc.hourly.rainChance[i] = 30f + 5f * (i % 9)
        WeatherReading(fc, now, zone, prayers(day) + prayers(day.plusDays(1)))
    }

    private fun window(): Bitmap { val v = rule.activity.window.decorView; return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
    private fun node(label: Int) = rule.onAllNodes(hasText(res.getString(label)) and hasClickAction()).fetchSemanticsNodes().firstOrNull() ?: error("$lang: no tile \"${res.getString(label)}\"")
    /** The tile's own part of the window. */
    private fun shot(label: Int, name: String? = null): IntArray {
        val n = node(label); val w = window(); val b = androidx.compose.ui.geometry.Rect(n.positionInWindow, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
        val x = b.left.toInt(); val y = b.top.toInt().coerceAtLeast(0); val cw = b.width.toInt(); val ch = (b.bottom.toInt().coerceAtMost(w.height)) - y
        val c = Bitmap.createBitmap(w, x, y, cw, ch)
        if (name != null) File("build/living").apply { mkdirs() }.resolve("${lang}_${res.getResourceEntryName(label)}_$name.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return IntArray(cw * ch).also { c.getPixels(it, 0, cw, 0, 0, cw, ch) }
    }
    private fun words(label: Int) = node(label).config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
    private fun changed(a: IntArray, b: IntArray) = if (a.size != b.size) 1f else a.indices.count { a[it] != b[it] } / a.size.toFloat()
    /** Every tile with its middle a little under the window's: its row wholly on the screen, and (the window is low) the next row's middle still under it. */
    private fun bring(label: Int, frames: Int) {
        val n = node(label); val middle = n.positionInWindow.y + n.size.height / 2f
        rule.runOnUiThread { scroll.dispatchRawDelta(middle - rule.activity.window.decorView.height * 0.55f) }
        repeat(frames) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    }
    /** [ms] go by frame by frame, as on a phone (where a thing stands is told after each frame's layout). */
    private fun pass(ms: Int) = repeat(ms / 16) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    private fun open(alive: Boolean, l: String) { rule.mainClock.autoAdvance = true; lang = l; this.alive = alive; scroll = ScrollState(0); visit++; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); rule.mainClock.autoAdvance = false }

    /** (A probe, not to be committed) Which of the two callbacks is called, and when the movement runs. */
    @Test fun probe() {
        var v by mutableIntStateOf(0); rule.setContent { key(v) { PROBE() } }
        for (idle in listOf(false, true)) {
            val sc = ScrollState(0); var rect = 0; var pos = 0; var sight: com.noor.app.ui.components.alive.FirstSight? = null
            val log = StringBuilder()
            PROBE = {
                Column(Modifier.verticalScroll(sc)) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(1200.dp))
                    val s = com.noor.app.ui.components.alive.rememberFirstSight(); sight = s
                    androidx.compose.foundation.layout.Box(Modifier.size(100.dp).onLayoutRectChanged(0, 0) { rect++; log.append("    rect in window ${it.boundsInWindow} root ${it.boundsInRoot} screen ${it.boundsInScreen}\n") }.onGloballyPositioned { pos++; log.append("    pos in window ${it.positionInWindow()} ${it.size}\n") }.then(Modifier.firstSight(s)))
                    androidx.compose.foundation.layout.Spacer(Modifier.height(1200.dp))
                }
            }
            rule.mainClock.autoAdvance = true; rule.runOnUiThread { v++ }; rule.waitForIdle(); rule.mainClock.autoAdvance = false
            log.append("idle=$idle start rect=$rect pos=$pos begun=${sight!!.begun} now=${sight!!.now}\n")
            rule.runOnUiThread { sc.dispatchRawDelta(1600f) }
            for (i in 0 until 40) { rule.mainClock.advanceTimeByFrame(); if (idle) rule.waitForIdle(); if (i < 6 || i % 8 == 0) log.append("  frame $i rect=$rect pos=$pos begun=${sight!!.begun} now=${sight!!.now}\n") }
            println("PROBE $log")
        }
    }
    @Test fun theInstrumentsSetThemselvesWhenFirstSeen() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val own = base.createConfigurationContext(config).also { res = it.resources }
            CompositionLocalProvider(LocalContext provides own, LocalConfiguration provides config, LocalAmbientMotion provides alive,
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(visit) {
                    Column(Modifier.background(Color(0xFF2A4C7A)).verticalScroll(scroll)) {
                        WeatherCards(reading, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), reading.now, GeoPoint(25.2048, 55.2708), 255.0, "", null)
                    }
                }
            }
        }
        val rows = listOf(listOf(R.string.wx_uv, R.string.wx_humidity), listOf(R.string.wx_wind, R.string.wx_obs_dew), listOf(R.string.wx_pressure, R.string.wx_visibility),
            listOf(R.string.wx_feels_title, R.string.wx_layer_rain), listOf(R.string.wx_sunshine, R.string.wx_clouds_title))
        val wrong = mutableListOf<String>()
        for (l in listOf("en", "ar")) {
            open(alive = false, l)
            val still = HashMap<Int, IntArray>(); val said = HashMap<Int, List<String>>()
            for (row in rows) { bring(row[0], 2); for (t in row) { still[t] = shot(t, "still"); said[t] = words(t) }
                pass(200); for (t in row) if (changed(still.getValue(t), shot(t)) > 0f) wrong += "$l ${res.getResourceEntryName(t)}: moves with \"Remove animations\" (${changed(still.getValue(t), shot(t)) * 100} %)" }
            open(alive = true, l)
            for (row in rows) {
                bring(row[0], 2)
                val first = row.associateWith { shot(it, "0") }
                for (t in row) if (words(t) != said[t]) wrong += "$l ${res.getResourceEntryName(t)}: in the first frame ${words(t)}, not ${said[t]}"
                pass(120); val mid = row.associateWith { shot(it, "120") }
                pass(360)
                for (t in row) {
                    val n = res.getResourceEntryName(t); val end = shot(t, "480"); val off = changed(still.getValue(t), end)
                    println("$l $n: first against still %.2f%%, at 120 ms %.2f%%, at 480 ms %.3f%%".format(Locale.ROOT, changed(first.getValue(t), still.getValue(t)) * 100, changed(mid.getValue(t), still.getValue(t)) * 100, off * 100))
                    if (changed(first.getValue(t), still.getValue(t)) < 0.002f) wrong += "$l $n: stands already when it first comes into sight"
                    if (changed(first.getValue(t), mid.getValue(t)) < 0.002f) wrong += "$l $n: does not move"
                    // (The wind's arrow goes on living: a hair's breadth from its bearing, no more.)
                    if (off > (if (t == R.string.wx_wind) 0.03f else 0f)) wrong += "$l $n: not the still picture after half a second (${off * 100} % of it)"
                }
            }
            for (row in rows.reversed()) { bring(row[0], 2); for (t in row) if (t != R.string.wx_wind && changed(still.getValue(t), shot(t)) > 0f) wrong += "$l ${res.getResourceEntryName(t)}: moves again when seen again (${changed(still.getValue(t), shot(t, "again")) * 100} %)" }
        }
        assertEquals("the tiles", emptyList<String>(), wrong)
    }
}
