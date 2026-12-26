package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * (22 December 2026) Where the Sun rises and sets, no sky lies between the disc's cut edge and the land. The medium
 * graphics cut the disc at the true horizon (sky_layer.agsl), so that it is gone at the true sunset; the far dunes'
 * humps (16 and 22 December) lay a few dp under that horizon, and a strip of yellow sky showed between the cut edge and
 * the dunes, some 6 px at sunset and 11 px at sunrise on a common phone: the disc's last sliver floated in the air (the
 * lead, of the medium stills, 22 December). Since then the farthest land meets the true horizon where the disc meets it,
 * across the disc and its bloom ([SunMeet]).
 *
 * Checked on every scenery, for Dubai (through the year), London, Singapore, Sydney (the Sun right to left) and Oslo, on
 * the home screen's header (a common phone's low arch and a tall one) and the ringing screen's taller sky, at every
 * moment from the disc's bloom first reaching the horizon to the true sunset (and the same at sunrise):
 * - medium (the land shader itself, compiled and run by Android's SkSL in Robolectric's native graphics, with the shape
 *   the app gives it, [landShapeUniforms], written into it as constants): under every column the disc or its bloom
 *   stands over, every pixel a pixel under the true horizon is the land's;
 * - the Canvas land (below Android 13: its Sun is drawn 2 dp past the horizon and the land covers it) and the low land
 *   (its Sun drawn whole behind the land): the skyline at the horizon there, half a pixel at most under it.
 * The real sky's land is a picture the disc goes behind, with no cut at the horizon (scene.frag): nothing to check there.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SunMeetsTheLandTest {
    private val d = 2.625f
    private class Place(val name: String, val point: GeoPoint, val zone: String, val profile: String, val dates: List<LocalDate>)

    private val places = listOf(
        Place("dxb", GeoPoint(25.2116, 55.2797), "Asia/Dubai", Profiles.DUBAI_IACAD.id,
            listOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 22), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 3, 20))),
        Place("lon", GeoPoint(51.5072, -0.1276), "Europe/London", Profiles.MWL.id, listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 12, 16))),
        Place("sin", GeoPoint(1.3521, 103.8198), "Asia/Singapore", Profiles.MWL.id, listOf(LocalDate.of(2026, 9, 23))),
        Place("syd", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", Profiles.MWL.id, listOf(LocalDate.of(2026, 12, 16))),
        Place("osl", GeoPoint(59.9139, 10.7522), "Europe/Oslo", Profiles.MWL.id, listOf(LocalDate.of(2026, 12, 16))),
    )

    /** A screen: width and height of the sky (px) and its layout. */
    private class Screen(val name: String, val w: Float, val h: Float, val layout: SceneLayout)
    private val screens = listOf(
        // The home header of a 411 dp phone (its 28 dp arch, SunRiseSetSmoothTest's first), a tall arch, the ringing screen.
        Screen("home", 1080f, 1055f, SceneLayout(cloudTop = 746f / 1055f, arcTop = 766.5f / 1055f, horizon = 840f / 1055f, ground = 1039f / 1055f)),
        Screen("tall", 1080f, 1160f, SceneLayout(cloudTop = 500f / 1160f, arcTop = 528f / 1160f, horizon = 888f / 1160f, ground = 1128f / 1160f)),
        Screen("ring", 1080f, 2400f, SceneLayout(cloudTop = 0.10f, arcTop = 0.36f, horizon = 0.62f, ground = 0.84f)),
    )

    private fun scene(p: Place, date: LocalDate, terrain: Terrain, landSeed: Long): SkyScene {
        val cfg = WatchConfig(point = p.point, zoneId = p.zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = p.profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val events = Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }
        val path = SunPath.of(date, p.point, ZoneId.of(p.zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, p.point.latitude < 0, terrain, 1L, landSeed,
            latitude = p.point.latitude, longitude = p.point.longitude)
    }

    /** The true crossing of the upper edge (−0.8333°) on [evening]'s half of the day, by bisection on the drawn samples. */
    private fun truth(sc: SkyScene, evening: Boolean): Double {
        var lo = if (evening) sc.noonFraction else 0.0; var hi = if (evening) 1.0 else sc.noonFraction
        repeat(60) { val mid = (lo + hi) / 2; if ((sc.elevationAt(mid) < -0.8333) == evening) hi = mid else lo = mid }
        return (lo + hi) / 2
    }

    /**
     * The columns (px, whole) the disc of radius [r] or its glow of radius [glow] stands over under the horizon at [hy],
     * from the moment the glow first reaches the horizon to the true sunset (or from the true sunrise until it leaves it).
     */
    private fun columns(sc: SkyScene, g: SkyGeometry, r: Float, glow: Float, hy: Float, evening: Boolean): IntRange? {
        val t = truth(sc, evening)
        val sec = 1.0 / 86400
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (k in 0..2400) {   // 40 minutes, every second
            val f = if (evening) t - k * sec else t + k * sec
            val x = g.discX(f, r); val y = g.discY(f, r)
            val reach = max(r, glow)
            if (y + reach < hy) break   // the glow clear of the horizon: before this (at sunset) or after (at sunrise), nothing
            val dy = hy - y
            val half = if (dy <= -reach) 0f else sqrt(max(reach * reach - dy * dy, 0f))
            lo = min(lo, x - half); hi = max(hi, x + half)
        }
        if (lo > hi) return null
        return kotlin.math.floor(lo).toInt()..ceil(hi).toInt()
    }

    @Test fun noSkyBetweenTheSunsCutEdgeAndTheLand() {
        val res = RuntimeEnvironment.getApplication().resources
        val failures = ArrayList<String>()
        fun fail(what: String) { if (failures.size < 120) failures += what }
        val report = StringBuilder("level terrain: cases; the deepest sky under the horizon over the disc's columns (px)\n")
        val ridge = RidgeShaderCache()
        val lut = BitmapShader(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF8090A0.toInt()) }, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val bitmaps = HashMap<String, Bitmap>()
        // The land program without the meeting (sunMeet 0: the land as it was until 22 December), to show the lock bites.
        val meetLine = "    return 1.0 - smoothstep(30.0, 56.0, d);"
        val dunesSource = SkyShaders.landSource(res, Terrain.DUNES)
        assertTrue("land_layer.agsl: sunMeet's line is missing", dunesSource.contains(meetLine))
        var beforeGpu = 0f; var beforeCanvas = 0f

        /** The medium land's deepest sky under the horizon over the disc's columns, rise and set (px), drawn by [source]. */
        fun gpuGap(source: String, sc: SkyScene, s: Screen, terrain: Terrain, seed: Long, where: String, report: Boolean): Int {
            val hy = s.h * s.layout.horizon
            val rGpu = SunDisc.radius(false, false, true, s.w, d)
            val view = SkyView(sc, s.w, s.h, d, s.layout, false, rGpu)
            val land = LandProfile.of(seed, terrain)
            val values = HashMap<String, FloatArray>()
            landShapeUniforms(s.w, s.h, view, land, seed, 1f) { name, v -> values[name] = v }
            for (name in values.keys) assertTrue("the land program has $name", Regex("uniform float\\d? $name;").containsMatchIn(source))
            val src = Regex("uniform (float\\d?) (\\w+);").replace(source) { m ->
                val type = m.groupValues[1]; val name = m.groupValues[2]
                val n = type.removePrefix("float").toIntOrNull() ?: 1
                val v = values[name] ?: FloatArray(n) { 1f }   // (the colour's inputs: any value but 0, which the compiler divides by)
                "const $type $name = " + (if (n == 1) "${v[0]}" else "$type(" + v.take(n).joinToString(", ") + ")") + ";"
            }
            val rs = RuntimeShader(dialect(src)).apply { setInputShader("skyLut", lut); setInputShader("ridges", ridge.shaderFor(land)) }
            val bmp = bitmaps.getOrPut(s.name) { Bitmap.createBitmap(s.w.toInt(), s.h.toInt(), Bitmap.Config.ARGB_8888) }
            bmp.eraseColor(0)
            val canvas = object : Canvas(bmp) { override fun isHardwareAccelerated() = true }
            val paint = Paint().apply { shader = rs }
            // The disc's bloom reaches some 3 radii (sky_layer.agsl: its outer part a tenth of its strength there).
            val gpuCols = listOf(false, true).mapNotNull { e -> columns(sc, view.geometry, rGpu, 3f * 5.25f * d, hy, e)?.let { e to it } }
            val top = ceil(hy + 1f).toInt(); val bottom = (hy + 8f * d).toInt()
            for ((_, cols) in gpuCols) canvas.drawRect(max(cols.first, 0).toFloat(), top.toFloat(), min(cols.last + 1, s.w.toInt()).toFloat(), bottom + 1f, paint)
            var worst = 0
            for ((e, cols) in gpuCols) {
                var deepest = 0
                for (x in max(cols.first, 0) until min(cols.last + 1, s.w.toInt())) {
                    var y = top
                    while (y <= bottom && (bmp.getPixel(x, y) ushr 24) < 250) y++
                    deepest = max(deepest, y - top)
                }
                worst = max(worst, deepest)
                if (report && deepest > 0) fail("medium $where ${if (e) "set" else "rise"}: sky $deepest px deep under the horizon, over the disc's columns $cols")
            }
            return worst
        }

        for (terrain in Terrain.entries) {
            val seeds = if (terrain == Terrain.DUNES) listOf(7L, 1234L, 99_991L) else listOf(7L, 4242L)
            val shown = if (terrain == Terrain.DUNES) screens else screens.filter { it.name != "tall" }
            val source = SkyShaders.landSource(res, terrain)
            var worstGpu = 0f; var worstCanvas = 0f; var worstLow = 0f; var cases = 0; var gpuCases = 0
            for (s in shown) for (p in places) for (date in p.dates) for (seed in seeds) {
                val sc = scene(p, date, terrain, seed)
                val hy = s.h * s.layout.horizon
                val where = "${terrain.name.lowercase()} ${p.name} $date ${s.name} seed $seed"
                cases++

                // Medium: the land shader, at full size (s = 1). (Each case compiles the program anew, some seconds in
                // Robolectric: every dunes case of two seeds, and for the other sceneries one seed's Decembers.)
                val gpuCase = if (terrain == Terrain.DUNES) seed != 99_991L else seed == 7L && date.monthValue == 12
                if (gpuCase) {
                    gpuCases++
                    worstGpu = max(worstGpu, gpuGap(source, sc, s, terrain, seed, where, report = true).toFloat())
                    if (terrain == Terrain.DUNES && seed == 7L && s.name == "home" && p.name == "dxb")
                        beforeGpu = max(beforeGpu, gpuGap(source.replace(meetLine, "    return 0.0;"), sc, s, terrain, seed, where, report = false).toFloat())
                }

                // The Canvas land (its disc the white core that sinks, its pale disc and bloom 3.2 pale radii round it).
                val rCore = SunDisc.radius(false, false, false, s.w, d)
                val gc = SkyGeometry(sc, s.w, hy, s.h * s.layout.arcTop, s.h * s.layout.ground, rCore)
                val meet = SunMeet.x(sc, gc, d)
                val shapes = landField(seed, terrain).paths(s.w, hy, s.h, d, meet.first, meet.second)
                val natural = landField(seed, terrain).paths(s.w, hy, s.h, d)
                val pale = (7f + 1.5f) * SunDisc.SCALE * d
                for (e in listOf(false, true)) {
                    val cols = columns(sc, gc, rCore, pale * SunDisc.BLOOM_REACH, hy, e) ?: continue
                    var deepest = 0f
                    for (x in max(cols.first, 0) until min(cols.last + 1, s.w.toInt())) {
                        deepest = max(deepest, shapes.skylineAt(x + 0.5f) - hy)
                        if (terrain == Terrain.DUNES) beforeCanvas = max(beforeCanvas, natural.skylineAt(x + 0.5f) - hy)
                    }
                    worstCanvas = max(worstCanvas, deepest)
                    if (deepest > 0.5f) fail("canvas $where ${if (e) "set" else "rise"}: the skyline ${"%.1f".format(deepest)} px under the horizon over $cols")
                }

                // The low land (water from the horizon down where there is water: nothing to check there).
                if (terrain != Terrain.SEA && terrain != Terrain.ARCTIC) {
                    val rLow = SunDisc.radius(false, true, false, s.w, d)
                    val gl = SkyGeometry(sc, s.w, hy, s.h * s.layout.arcTop, s.h * s.layout.ground, rLow)
                    val low = SimpleLand.build(terrain, seed, sc, gl, s.w, hy, s.h, d, rtl = false)
                    for (e in listOf(false, true)) {
                        val cols = columns(sc, gl, rLow * 1.12f, pale * SunDisc.BLOOM_REACH, hy, e) ?: continue
                        var deepest = 0f
                        for (x in max(cols.first, 0) until min(cols.last + 1, s.w.toInt())) deepest = max(deepest, low.skylineAt(x + 0.5f) - hy)
                        worstLow = max(worstLow, deepest)
                        if (deepest > 0.5f) fail("low $where ${if (e) "set" else "rise"}: the skyline ${"%.1f".format(deepest)} px under the horizon over $cols")
                    }
                }
            }
            report.append(String.format("%-9s: %3d cases (medium %2d); medium %.0f px, canvas %.1f px, low %.1f px\n", terrain.name.lowercase(), cases, gpuCases, worstGpu, worstCanvas, worstLow))
        }
        report.append(String.format("before (the far land not lifted), dunes: medium %.0f px (Dubai, home), canvas %.1f px\n", beforeGpu, beforeCanvas))
        println(report)
        // The lock bites: without the meeting the medium dunes leave sky under the horizon there, as on the stills.
        assertTrue("the land without the meeting shows no gap: the check sees nothing\n$report", beforeGpu >= 3f && beforeCanvas > 0.5f)
        assertTrue("${failures.size} failures:\n" + failures.joinToString("\n") + "\n\n$report", failures.isEmpty())
    }

    /** Robolectric's SkSL predates AGSL's `child.eval(p)`; its spelling is `sample(child, p)` (SkyShaderCompileTest). */
    private fun dialect(src: String) = Regex("(\\w+)\\.eval\\(").replace(src) { "sample(${it.groupValues[1]}, " }
}
