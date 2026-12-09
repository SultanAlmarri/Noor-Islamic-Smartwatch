package com.noor.app.ui.weather

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Round 13 critique) The detail charts' scale. A line that crosses zero has a value written on each side of it where
 * the side is a quarter of the chart or more: the Moon's height read only 0° and −50° for a Moon up to 45°.
 */
class ChartScaleTest {
    private fun ticks(values: List<Float>, minSpan: Float = 20f): List<Float> {
        val sp = Spec(listOf(Ser({ t -> values[(t / 900L).toInt()] }, Look.SILVER)), { it.toString() }, "°", { true }, minSpan = minSpan, step = 900L)
        return chartData(sp, 0L, (values.size - 1) * 900L).ticks
    }

    @Test fun aMoonUpTo45DegreesHasALabelAboveTheHorizon() {
        // Down to −70° in the day, up to 45° at night.
        val v = (0..96).map { i -> (-12.5f + 57.5f * kotlin.math.cos((i - 80) / 96.0 * 2 * Math.PI).toFloat()) }
        val t = ticks(v)
        assertTrue("$t", t.any { it > 0f } && t.any { it < 0f } && 0f in t)
        assertTrue("Not crowded: $t", t.size <= 7)
    }

    @Test fun aLineWhollyOnOneSideIsUnchanged() {
        val v = (0..96).map { i -> 20f + 10f * kotlin.math.sin(i / 96.0 * 2 * Math.PI).toFloat() }
        val t = ticks(v, minSpan = 1f)
        assertTrue("$t", t.all { it > 0f } && t.size in 2..5)
    }
}
