package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** Pictures only (scratch): the Moon's way on the worst nights of 2027, low graphics. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MoonWayStripJ {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun strips() {
        fun scene(p: GeoPoint, zone: ZoneId, date: LocalDate): SkyScene {
            val config = WatchConfig(point = p, zoneId = zone.id, placeEn = "x", placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
                highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
            val events = config.day(date).let { day -> Prayer.entries.mapNotNull { q -> day.instant(q)?.let { q to it } } }
            return SkyScene(SunPath.of(date, p, zone), events, ZonedDateTime.of(date.atTime(12, 0), zone).toInstant(), Prayer.FAJR, 16, false, Terrain.DUNES, 5L, 77L, latitude = p.latitude, longitude = p.longitude)
        }
        val london = scene(GeoPoint(51.5074, -0.1278), ZoneId.of("Europe/London"), LocalDate.of(2027, 12, 13))
        val dubai = scene(GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai"), LocalDate.of(2027, 1, 19))
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        var sc by mutableStateOf(dubai); var shown by mutableStateOf(0.5)
        SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.625f), LocalAmbientMotion provides false) {
                Box(Modifier.requiredSize(412.dp, 400.dp).testTag("sky")) {
                    LivingSky(sc, layout, shown, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(), stillTime = 0.1f, simple = true, pathShown = true)
                }
            }
        }
        rule.mainClock.autoAdvance = false
        val out = java.io.File("build/design").apply { mkdirs() }
        for ((name, s, times) in listOf(Triple("dubai", dubai, listOf(20.0, 20.5, 21.0, 21.25, 21.5, 21.75, 22.0, 22.25, 22.5, 23.0)), Triple("london", london, listOf(3.5, 4.0, 4.5, 5.0, 5.5, 6.0, 6.5, 6.75, 7.0, 7.25)))) {
            sc = s
            for ((k, h) in times.withIndex()) {
                shown = h / 24
                repeat(if (k == 0) 12 else 6) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(200); rule.mainClock.advanceTimeByFrame() }
                val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
                val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
                val cut = Bitmap.createBitmap(b, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt())
                java.io.FileOutputStream(java.io.File(out, "moonway_%s_%02d.png".format(name, k))).use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val g = SkyGeometry(s, r.width, r.height * layout.horizon, r.height * layout.arcTop, r.height * layout.ground)
                val m = MoonLook.at(s, g, shown, 1f)
                println("STRIP $name %.2f h: x %.0f dp y %.0f dp, %.1f deg up, seen %.2f".format(h, m.x / 2.625f, m.y / 2.625f, m.state.apparentAltitude, m.visibility))
            }
        }
    }
}
