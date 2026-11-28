package com.noor.app.ui.opening

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/**
 * The opening's star (0.27) is the mark's star: at the end of its birth its sixteen corners are those tools/brand/logo.py
 * wrote into `ic_splash_mark`, and at its start it is the spark the launch screen shows (`ic_splash_launch`), so the
 * hand-over from the launch screen and the mark the opening ends on are both exact.
 */
class MarkStarTest {
    private val drawable = listOf(File("src/main/res/drawable"), File("app/src/main/res/drawable")).first { it.isDirectory }
    private fun xml(name: String) = File(drawable, "$name.xml").readText()
    private fun paths(text: String) = Regex("""android:pathData="([^"]+)"""").findAll(text).map { it.groupValues[1] }.toList()
    private fun numbers(path: String) = Regex("""-?\d+(\.\d+)?""").findAll(path).map { it.value.toFloat() }.toList()

    @Test fun theStarEndsOnTheMarksStarPointForPoint() {
        // ic_splash_mark: the crescent, then the star ("M x y L x y ... Z", sixteen corners, two decimals).
        val written = numbers(paths(xml("ic_splash_mark"))[1])
        assertEquals(32, written.size)
        val drawn = MarkStar.fieldCorners()
        for (i in 0 until 16) {
            val d = hypot(drawn[2 * i] - written[2 * i], drawn[2 * i + 1] - written[2 * i + 1])
            assertTrue("corner $i: drawn (${drawn[2 * i]}, ${drawn[2 * i + 1]}), the mark (${written[2 * i]}, ${written[2 * i + 1]})", d < 0.008f)
        }
        // The birth ends on exactly that star: full size, its squares in place, its points as sharp as the mark's,
        // and nothing else left round it once it has settled.
        val end = MarkStar.at(MarkStar.BIRTH_MS)
        assertEquals(1f, end.scale, 0f); assertEquals(1f, end.unfold, 0f); assertEquals(1f, end.sharpen, 0f); assertEquals(0f, end.sparkAlpha, 0f)
        val c = MarkStar.corners(end.unfold, end.sharpen)
        for (i in 0 until 16) {
            val x = MarkStar.X + MarkStar.RO * end.scale * c[2 * i]; val y = MarkStar.Y + MarkStar.RO * end.scale * c[2 * i + 1]
            assertEquals(drawn[2 * i], x, 1e-5f); assertEquals(drawn[2 * i + 1], y, 1e-5f)
        }
        val settled = MarkStar.at(MarkStar.SETTLED_MS)
        assertEquals(0f, settled.glint, 0f); assertEquals(0f, settled.halo, 0f); assertEquals(0f, settled.sparkAlpha, 0f); assertEquals(1f, settled.scale, 0f)
        // (0.27 review) The newborn star's own light (its soft edges and rays) has gone by the end of the birth.
        assertEquals(0f, end.soft, 0f); assertEquals(0f, end.rays, 0f); assertEquals(0f, settled.soft, 0f); assertEquals(0f, settled.rays, 0f)
    }

    @Test fun itStartsAsTheLaunchScreensSpark() {
        // ic_splash_launch: the crescent of ic_splash_mark, and a circle of light on the star's centre.
        val launch = xml("ic_splash_launch")
        val (crescent, spark) = paths(launch)
        assertEquals(paths(xml("ic_splash_mark"))[0], crescent)
        assertEquals(listOf(crescent), paths(xml("ic_mark_crescent")))
        val g = Regex("""android:centerX="([\d.]+)" android:centerY="([\d.]+)" android:gradientRadius="([\d.]+)"""").find(launch)!!.groupValues
        assertEquals(MarkStar.X, g[1].toFloat(), 0.006f); assertEquals(MarkStar.Y, g[2].toFloat(), 0.006f)
        assertEquals(MarkStar.SPARK_R, g[3].toFloat(), 0f)
        val r = numbers(spark)
        assertEquals(MarkStar.X - MarkStar.SPARK_R, r[0], 0.006f); assertEquals(MarkStar.Y, r[1], 0.006f)
        val stops = Regex("""android:offset="([\d.]+)" android:color="#([0-9A-F]{8})"""").findAll(launch.substring(launch.indexOf("type=\"radial\""))).toList()
        assertEquals(MarkStar.SPARK_STOPS.size, stops.size)
        stops.forEachIndexed { i, m ->
            assertEquals(MarkStar.SPARK_STOPS[i], m.groupValues[1].toFloat(), 0f)
            assertEquals("stop $i", m.groupValues[2].toLong(16).toInt(), MarkStar.SPARK_COLORS[i].value.shr(32).toInt())
        }
        // At the hand-over the opening draws only that spark, as it is on the launch screen.
        val start = MarkStar.at(0f)
        assertEquals(0f, start.scale, 0f); assertEquals(1f, start.spark, 0f); assertEquals(1f, start.sparkAlpha, 0f)
        assertEquals(0f, start.glint, 0f); assertEquals(0f, start.halo, 0f); assertEquals(0f, start.rays, 0f)
        // (0.27 review: at 240 ms it was a plain white square.) Newborn, it is still light: soft-edged, with rays.
        val newborn = MarkStar.at(240f)
        assertTrue(newborn.scale > 0.3f && newborn.soft > 0.5f && newborn.rays > 0.3f)
    }

    @Test fun itOpensFromOneSquareIntoTheKhatam() {
        // Folded: the two squares lie on each other (their corners pairwise in one place), the inner corners on their edges.
        val folded = MarkStar.corners(0f, 0f)
        for (j in 0 until 4) {
            val a = 4 * j; val b = 4 * j + 2
            assertEquals(folded[2 * a], folded[2 * b], 1e-5f); assertEquals(folded[2 * a + 1], folded[2 * b + 1], 1e-5f)
        }
        // Unfolded, not yet sharpened: two squares crossing, every inner corner where their edges cross (0.765).
        val khatam = MarkStar.corners(1f, 0f)
        for (i in 1 until 16 step 2) assertEquals(0.7654f, hypot(khatam[2 * i], khatam[2 * i + 1]), 1e-3f)
        // Every step of the birth is a star round its centre, its size and its unfolding never going back.
        var last = MarkStar.at(0f)
        var t = 0f
        while (t <= MarkStar.SETTLED_MS) {
            val m = MarkStar.at(t)
            assertTrue(m.scale >= last.scale - 1e-6f && m.unfold >= last.unfold - 1e-6f && m.sharpen >= last.sharpen - 1e-6f)
            assertTrue(m.glint in 0f..1f && m.halo in 0f..1f && m.sparkAlpha in 0f..1f)
            last = m
            t += 10f
        }
    }

    @Test fun everyKindOfOpeningEndsOnTheMarksStar() {
        val o = OpeningState().apply { begin(OpeningMode.FULL, now = true) }
        o.seek(0f); assertEquals(0f, o.starMs, 0f)
        o.seek(Opening.STAR_MS.toFloat()); assertTrue(o.starMs >= MarkStar.BIRTH_MS)
        // The mark is whole before its light leaves, and before the dusk begins to open.
        assertTrue(Opening.STAR_MS <= Opening.TRAVEL_AT + 40 && Opening.STAR_MS <= Opening.MARK_FADE_AT && Opening.STAR_MS <= Opening.IRIS_AT)
        // Nothing on the opening's own clock shows before the point where it may wait for the sky (so a wait never freezes a movement).
        assertTrue(Opening.HOLD_AT <= minOf(Opening.GLOW_AT, Opening.TRAVEL_AT, Opening.MARK_FADE_AT, Opening.IRIS_AT) && Opening.SKY_AT > Opening.HOLD_AT)
        o.begin(OpeningMode.BRIEF, now = true)
        o.seek(0f); assertEquals(0f, o.starMs, 0f)
        o.seek(Opening.BRIEF_STAR_MS.toFloat()); assertEquals(MarkStar.BIRTH_MS, o.starMs, 1e-3f)
        assertTrue("the star is born before the launch screen has gone", Opening.BRIEF_STAR_MS < Opening.BRIEF_MS)
        o.begin(OpeningMode.FADE, now = true)
        assertEquals(MarkStar.SETTLED_MS, o.starMs, 0f)
        assertEquals(MarkStar.SETTLED_MS, OpeningState.None.starMs, 0f)
    }
}
