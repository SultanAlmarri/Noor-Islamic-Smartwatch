package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.hypot

/**
 * (0.27 review) At the medium graphics the Moon is seen whenever it is above the horizon that is seen and not behind the
 * land: the design review found the full Moon rising 12° over London (23 December 2026, 16:40) not drawn at Medium at
 * all, where the Low graphics drew it, because it was drawn under a thin twilight veil of cloud as a picture under a
 * picture. It is now drawn over the clouds as it is seen through them ([drawMoonOverClouds]).
 *
 * Each moment is drawn twice (the medium graphics' Canvas form: no GPU in a test), with the Moon and without it
 * ([MoonLook.hiddenForTests]); over the part of its disc that the painted land does not cover (read from the painting's
 * own opacity, placed as [PaintedLandPainter] places it), the Moon must change the picture plainly: at least as many
 * clearly brighter pixels as its lit share of that part. Moments: twilight and night, where a Moon above the horizon is
 * always to be seen (by day a sunlit cloud may outshine it, as it does in the sky). Software renders
 * (build/design/moon_seen_*.png), not device photos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MoonSeenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Moment(val name: String, val point: GeoPoint, val zone: ZoneId, val at: ZonedDateTime, val terrain: Terrain)

    @Test fun theMoonIsSeenWhereverItIsUpAndNotBehindTheLand() {
        val dubai = ZoneId.of("Asia/Dubai"); val london = ZoneId.of("Europe/London")
        val dxb = GeoPoint(25.2048, 55.2708); val lon = GeoPoint(51.5074, -0.1278)
        val moments = listOf(
            Moment("london_fullrise_forest", lon, london, ZonedDateTime.of(2026, 12, 23, 16, 40, 0, 0, london), Terrain.FOREST),
            Moment("london_fullrise_sea", lon, london, ZonedDateTime.of(2026, 12, 23, 16, 40, 0, 0, london), Terrain.SEA),
            Moment("london_full_night_forest", lon, london, ZonedDateTime.of(2026, 12, 23, 21, 30, 0, 0, london), Terrain.FOREST),
            Moment("dubai_fullrise_sea", dxb, dubai, ZonedDateTime.of(2026, 12, 23, 18, 25, 0, 0, dubai), Terrain.SEA),
            Moment("dubai_crescent_sea", dxb, dubai, ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, dubai), Terrain.SEA),
            Moment("dubai_full_night_canyon", dxb, dubai, ZonedDateTime.of(2026, 12, 23, 22, 0, 0, 0, dubai), Terrain.CANYON),
        )
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        val scene = mutableStateOf<SkyScene?>(null)
        SkyCompute.synchronous = true
        MoonFace.load(RuntimeEnvironment.getApplication().assets)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.625f), LocalAmbientMotion provides false) {
                Box(Modifier.requiredSize(412.dp, 400.dp).testTag("sky")) {
                    scene.value?.let { s ->
                        LivingSky(s, layout, s.nowFraction, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(),
                            stillTime = 0.1f, simple = false, pathShown = false)
                    }
                }
            }
        }
        rule.mainClock.autoAdvance = false
        fun shot(): Bitmap {
            repeat(6) {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(400)
                rule.mainClock.advanceTimeByFrame()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
            }
            val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
            val root = rule.activity.window.decorView
            val all = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(all))
            return Bitmap.createBitmap(all, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt())
        }
        val out = File("build/design").apply { mkdirs() }
        val assets = RuntimeEnvironment.getApplication().assets
        var checked = 0
        val report = StringBuilder()
        try {
            for (m in moments) {
                val config = WatchConfig(point = m.point, zoneId = m.zone.id, placeEn = m.name, placeAr = null, fromGps = false,
                    profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
                    hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
                val date = m.at.toLocalDate()
                val day = config.day(date)
                val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
                scene.value = SkyScene(SunPath.of(date, m.point, m.zone), events, m.at.toInstant(), Prayer.ISHA, 14, false, m.terrain, 5L, 77L,
                    latitude = m.point.latitude, longitude = m.point.longitude)
                MoonLook.hiddenForTests = false
                val with = shot()
                val look = MoonLook.drawnForTests!!
                val view = MoonLook.viewForTests
                MoonLook.hiddenForTests = true
                val without = shot()
                MoonLook.hiddenForTests = false
                with.compress(Bitmap.CompressFormat.PNG, 100, File(out, "moon_seen_${m.name}.png").outputStream())
                if (look.visibility <= 0f) { report.append("${m.name}: under the horizon\n"); continue }
                // The painting's opacity where the disc is (PaintedLandPainter.drawOne: the picture across the width, its
                // horizon on the view's; the sky is never mirrored here).
                val id = PaintedLand.idOf(m.terrain)!!
                val paint = assets.open("medium/$id/night.webp").use { BitmapFactory.decodeStream(it) }
                val w = with.width.toFloat()
                val k = w / PaintedLand.WIDTH
                val top = view[2] - PaintedLand.HORIZON * k + PaintedLand.dropOf(id) * w
                fun land(x: Float, y: Float): Float {
                    val px = (x / k * paint.width / PaintedLand.WIDTH).toInt(); val py = ((y - top) / k * paint.height / PaintedLand.HEIGHT).toInt()
                    if (px !in 0 until paint.width || py < 0) return 0f
                    if (py >= paint.height) return 1f
                    return (paint.getPixel(px, py) ushr 24) / 255f
                }
                val cover = MoonLook.coverForTests
                fun lum(c: Int) = 0.2126f * ((c shr 16) and 255) + 0.7152f * ((c shr 8) and 255) + 0.0722f * (c and 255)
                // Over the disc (a crescent is lit at its very edge), and round it (out to three radii: its light on a cloud).
                // (0.29: the disc at its drawn size, High's: MoonLook.radius.)
                val r = look.radius + 1f
                var clear = 0; var brighter = 0; var around = 0; var lit = 0
                val far = 3.75f * r
                for (y in (look.y - far).toInt()..(look.y + far).toInt()) for (x in (look.x - far).toInt()..(look.x + far).toInt()) {
                    val d = hypot(x - look.x, y - look.y)
                    if (d > far || x !in 0 until with.width || y !in 0 until with.height) continue
                    if (land(x.toFloat(), y.toFloat()) > 0.05f) continue
                    val gain = lum(with.getPixel(x, y)) - lum(without.getPixel(x, y))
                    if (d <= r) { clear++; if (gain > 20f) brighter++ } else if (d > 1.6f * r) { around++; if (gain > 6f) lit++ }
                }
                val area = (Math.PI * r * r).toFloat()
                report.append("${m.name}: up ${"%.1f".format(look.state.apparentAltitude)}°, lit ${"%.0f".format(look.illumination * 100)}%, cloud in front ${"%.2f".format(cover)}, " +
                    "clear of the land ${clear * 100 / area.toInt()}%, disc brighter $brighter px, round it lit $lit of $around px\n")
                if (clear < 0.25f * area) continue
                checked++
                // Through a cloud that lets some of it by, the disc itself; behind one that nothing shows through (a
                // storm cloud), its light on the cloud round it.
                if (cover < 0.9f) assertTrue("${m.name}: the Moon is up (${look.state.apparentAltitude}°) and in front of the land, and must be seen: $brighter of $clear px brighter",
                    brighter >= maxOf(12f, 0.4f * look.illumination * clear))
                else assertTrue("${m.name}: the Moon is up behind a thick cloud, and must light it: $lit of $around px brighter",
                    lit >= 0.3f * look.illumination * around)
            }
        } finally {
            MoonLook.hiddenForTests = false
            File(out, "moon_seen.txt").writeText(report.toString())
        }
        assertTrue("at least four moments checked (the rest behind the land):\n$report", checked >= 4)
    }
}
