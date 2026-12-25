package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * (25 December 2026) The nearest land over the light theme's page. It took the page's colour from its crest down, while
 * the land behind it lay dark: from dusk to dawn a pale strip like snow stood before the dunes (medium and low graphics).
 * Now it is as dark as that land until the last few dp (LandFoot), where all of it melts into the page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LandKeepsItsColourTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Shot(val terrain: Terrain, val simple: Boolean, val hour: Double)

    @Test fun theNearestLandIsNoPaleStripAtNight() {
        val zone = ZoneId.of("Asia/Dubai"); val point = GeoPoint(25.2048, 55.2708)
        val path = SunPath.of(LocalDate.of(2026, 12, 25), point, zone)
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        var shot by mutableStateOf(Shot(Terrain.DUNES, true, 18.5))
        SkyCompute.synchronous = true
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                val at = shot
                key(at) {
                    val s = SkyScene(path, emptyList(), path.start.plusSeconds((at.hour * 3600).toLong()), Prayer.ISHA, 16, false, at.terrain, 5L, 77L, latitude = point.latitude, longitude = point.longitude)
                    Box(Modifier.requiredSize(412.dp, 400.dp)) {
                        LivingSky(s, layout, s.nowFraction, scrubbing = false, page = PAGE, description = "", modifier = Modifier.fillMaxSize(), simple = at.simple, pathShown = false)
                    }
                }
            }
        }
        val wrong = ArrayList<String>()
        for (simple in listOf(true, false)) for (terrain in listOf(Terrain.DUNES, Terrain.CANYON, Terrain.HILLS)) for (hour in listOf(18.5, 21.0, 5.0)) {
            shot = Shot(terrain, simple, hour)
            repeat(12) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
            rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(bmp))
            val name = "${if (simple) "low" else "medium"} ${terrain.name.lowercase()} at $hour"
            File("build/design").apply { mkdirs() }.let { d -> File(d, "land_foot_${name.replace(' ', '_')}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            val dp = root.resources.displayMetrics.density
            fun luma(xDp: Float, yDp: Float): Double {
                var sum = 0.0; var n = 0
                for (dx in -4..4) for (dy in -4..4) { val c = bmp.getPixel((xDp * dp).toInt() + dx, (yDp * dp).toInt() + dy); sum += 0.2126 * (c shr 16 and 255) + 0.7152 * (c shr 8 and 255) + 0.0722 * (c and 255); n++ }
                return sum / n
            }
            // Just above the last 28 dp, across the width: still the land of that hour.
            for (x in listOf(20f, 90f, 160f, 230f, 300f, 390f)) {
                val l = luma(x, 400f - 28f - 4f)
                if (l > 95) wrong += "$name, x $x: ${l.toInt()} of 255"
            }
            // And at its very foot it is the page.
            val foot = luma(206f, 400f - 2f)
            if (foot < 170) wrong += "$name: its foot is ${foot.toInt()} of 255, the page is ${(255 * 0.82).toInt()}"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private companion object { val PAGE = Color(0xFFD0D1D6) }
}
