package com.noor.app.ui.components.alive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.Prayer
import kotlin.math.PI
import kotlin.math.sin

/**
 * (A2, living prayer signs) As a list of the six prayers is opened, the day's light goes through their signs once, from Fajr to
 * Isha: each small sky lights up where its own Sun or Moon stands, and is as it was. Read while drawing: nothing is composed
 * again. At rest, and with Android's "Remove animations", there is nothing of it.
 */
@Stable
internal class DayLight(gone: Boolean) {
    private val at = Animatable(if (gone) 1f else 0f)
    suspend fun pass() { at.animateTo(1f, tween(MS, easing = LinearEasing)) }

    /** How bright the light stands in [p]'s sign now, 0 to 1. */
    fun on(p: Prayer): Float = of(p.ordinal, at.value)

    companion object {
        /** The whole day (a touch's answer ends within 500 ms: Samsung's ceiling, reports/alive-1225/best-apps.md). */
        const val MS = 480
        /** One sign's share of it; the next one begins while it still shines. */
        private const val SHARE = 0.4f

        fun of(sign: Int, t: Float): Float {
            val u = (t - sign * (1f - SHARE) / (Prayer.entries.size - 1)) / SHARE
            if (u <= 0f || u >= 0.999f) return 0f   // (0.999: the last sign ends at 0.9999999, and must be dark at rest)
            val s = sin(PI * u).toFloat()
            return s * s
        }

        /** Where a sign's light stands, from its middle, in halves of its width: on the Sun or the Moon its glyph draws. */
        fun place(p: Prayer): Offset = when (p) {
            Prayer.FAJR -> Offset(0f, 0.25f); Prayer.SHURUQ -> Offset(0f, 0.17f); Prayer.DHUHR -> Offset.Zero
            Prayer.ASR -> Offset(-0.19f, -0.21f); Prayer.MAGHRIB -> Offset(0f, 0.12f); Prayer.ISHA -> Offset.Zero
        }

        /** The light's own colour at that hour. */
        fun colour(p: Prayer): Color = when (p) {
            Prayer.FAJR -> Color(0xFFBFD8FF); Prayer.SHURUQ -> Color(0xFFFFE0B0); Prayer.DHUHR -> Color(0xFFFFF6D8)
            Prayer.ASR -> Color(0xFFFFE9B8); Prayer.MAGHRIB -> Color(0xFFFFC79A); Prayer.ISHA -> Color(0xFFD5E0FF)
        }
    }
}

/** The day's light for a list that is being opened: it sets out at once, and once only for as long as the list stands. */
@Composable
internal fun rememberDayLight(): DayLight {
    val moves = LocalAmbientMotion.current
    val light = remember { DayLight(gone = !moves) }
    LaunchedEffect(light) { light.pass() }
    return light
}
