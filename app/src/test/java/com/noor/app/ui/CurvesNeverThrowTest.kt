package com.noor.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (26 December 2026, seen on an emulator: the wheel of an alarm turned, and the app was gone.) For some curves Compose's
 * CubicBezierEasing throws just before the end, "has no solution at 0.9999999", where it should answer 1. A frame lands
 * there on any phone: 350 ms are 21 frames of 60 Hz to within a few nanoseconds, and Compose's own tween divides
 * nanoseconds too. So every curve in the sources of both apps is tried here, at every number just below 1.
 */
class CurvesNeverThrowTest {
    private fun wrong(e: Easing, from: Float, to: Float, step: Int): String? {
        var b = from.toRawBits()
        while (b <= to.toRawBits()) {
            val f = Float.fromBits(b)
            val v = try { e.transform(f) } catch (x: IllegalArgumentException) { return "throws at $f" }
            if (v.isNaN()) return "answers nothing at $f"
            b += step
        }
        return null
    }

    /** Every number from 0.999 to 1, and a fine row of them near 0 and between. */
    private fun wrong(e: Easing): String? = wrong(e, 0.999f, 1f, 1) ?: wrong(e, 0f, 0f, 1) ?: wrong(e, 1e-12f, 0.001f, 997) ?: wrong(e, 0.001f, 0.999f, 997)

    @Test fun everyCurveInTheSourcesAnswersToItsEnd() {
        val roots = listOf("app", "wear", "shared", "alerts").map { File("../$it/src/main") }
        for (r in roots) assertTrue("no sources at $r", r.isDirectory)
        val curve = Regex("CubicBezierEasing\\(([^)]*)\\)"); val bad = ArrayList<String>(); val seen = HashMap<String, Int>()
        for (r in roots) for (f in r.walkTopDown().filter { it.extension == "kt" }) for (m in curve.findAll(f.readText())) {
            val n = m.groupValues[1].split(',').map { it.trim().removeSuffix("f").toFloatOrNull() }
            seen.merge(r.invariantSeparatorsPath, 1, Int::plus)
            if (n.size != 4 || n.any { it == null }) { bad += "${f.name}: ${m.value}: its numbers cannot be read here, write them out"; continue }
            wrong(CubicBezierEasing(n[0]!!, n[1]!!, n[2]!!, n[3]!!))?.let { bad += "${f.name}: ${m.value} $it" }
        }
        for ((name, e) in listOf("FastOutSlowIn" to FastOutSlowInEasing, "LinearOutSlowIn" to LinearOutSlowInEasing, "FastOutLinearIn" to FastOutLinearInEasing)) wrong(e)?.let { bad += "$name $it" }
        assertTrue("(the reader finds the curves of both apps: $seen)", (seen["../app/src/main"] ?: 0) > 0 && (seen["../wear/src/main"] ?: 0) > 0)
        assertEquals("", bad.joinToString("\n"))
    }
}
