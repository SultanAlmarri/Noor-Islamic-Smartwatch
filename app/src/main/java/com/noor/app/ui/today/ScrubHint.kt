package com.noor.app.ui.today

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * (0.15) The sky's gesture said once, in a capsule low on the sky (TodayScreen). (22 December 2026, the lead, of the
 * release screenshot: with the horizon lowered, the capsule cut across the Sun's line and touched the Shuruq and
 * Maghrib marks.) Where it may stand: in a band [BAND_DP] high, its bottom the hint's own margin over the sky's foot or
 * a little lower ([DROPS_DP]: lower down, under the horizon, the line's ends stand further apart), and across that band
 * between where the line and the marks come through it on either side, kept [LINE_GAP_DP] off the line (its glow and
 * some sky) and [MARK_GAP_DP] off a mark's centre (its glow, 8.5 dp, and some sky). So under the horizon between
 * Shuruq and Maghrib, Fajr and Isha; never across them. The highest band with room ([MIN_ROOM_DP]) is taken; with none,
 * it is not shown (it is a hint; the sky is there to be dragged).
 */
internal object ScrubHint {
    /** The capsule's band (dp): two lines of 16 sp, grown by at most 15 %, and 5 dp over and under them (47 dp). */
    const val BAND_DP = 48f
    const val LINE_GAP_DP = 7f
    const val MARK_GAP_DP = 14f
    const val EDGE_DP = 20f
    const val MIN_ROOM_DP = 120f
    /** How much lower than its own margin it may go, in turn (never nearer the sky's foot than [FOOT_DP]). */
    val DROPS_DP = floatArrayOf(0f, 7f, 14f)
    const val FOOT_DP = 4f

    /** Where it stands: left and right of its room and the band's bottom (px of the sky header). */
    data class Place(val left: Float, val right: Float, val bottom: Float) {
        fun width() = right - left
    }

    /** Its words' style from the theme's [label] (labelLarge), [grow] the text size's growth (limitedGrowth, at most 1.15). */
    fun style(label: TextStyle, grow: Float) = label.copy(fontSize = 13.sp * grow, letterSpacing = 0.sp, lineHeight = 16.sp * grow,
        lineBreak = LineBreak.Heading, textAlign = TextAlign.Center)

    /** The capsule's sides (14 dp each, its rim 0.75 dp each) and the hand with its gap. */
    const val SIDES_DP = 29.5f
    const val HAND_DP = 24f
    /** The hand is shown only in a room at least this wide. */
    const val HAND_ROOM_DP = 150f

    /** Whether [text] at its smallest (75 %, as the capsule's autosize) fits on two lines [textDp] wide. */
    fun fits(measurer: TextMeasurer, text: String, style: TextStyle, textDp: Float, density: Density): Boolean = textDp > 0f &&
        !measurer.measure(text, style.copy(fontSize = style.fontSize * 0.75f, lineHeight = style.lineHeight * 0.75f), maxLines = 2,
            constraints = Constraints(maxWidth = with(density) { textDp.dp.roundToPx() }), density = density).hasVisualOverflow

    /** In a room [roomDp] wide: true with the hand, false the words alone, null not at all (they would be cut). */
    fun withHand(measurer: TextMeasurer, text: String, style: TextStyle, roomDp: Float, density: Density): Boolean? = when {
        roomDp >= HAND_ROOM_DP && fits(measurer, text, style, roomDp - SIDES_DP - HAND_DP, density) -> true
        fits(measurer, text, style, roomDp - SIDES_DP, density) -> false
        else -> null
    }

    /** The band's top for a bottom [bottomPx]. */
    fun top(bottomPx: Float, density: Float) = bottomPx - BAND_DP * density

    /**
     * Where it stands, or null where no band has the room. [layout] and [headerPx] as the sky is drawn (SkyGeometry of
     * the same scene), [hintBottomPx] its own margin over the sky's foot.
     */
    fun place(scene: SkyScene, layout: SceneLayout, headerPx: Float, w: Float, density: Float, hintBottomPx: Float): Place? {
        val g = SkyGeometry(scene, w, headerPx * layout.horizon, headerPx * layout.arcTop, headerPx * layout.ground)
        // The line as drawn (its points every minute, and the day's ends), and every mark on it.
        val line = ArrayList<FloatArray>()
        var f = g.edgeStart
        while (f <= g.edgeEnd) { line += floatArrayOf(g.x(f), g.y(scene.elevationAt(f), f)); f += 1.0 / 1440 }
        for (p in g.pathFractions) line += floatArrayOf(g.x(p), g.y(scene.elevationAt(p), p))
        val marks = scene.events.map { scene.path.fraction(it.second) }.filter { it in g.edgeStart..g.edgeEnd }.map { floatArrayOf(g.x(it), g.y(scene.elevationAt(it), it)) }
        for (drop in DROPS_DP) {
            val bottom = headerPx - maxOf(hintBottomPx - drop * density, FOOT_DP * density)
            val top = top(bottom, density)
            var l = EDGE_DP * density; var r = w - l
            fun keep(x: Float, y: Float, gap: Float) {
                if (y + gap < top || y - gap > bottom) return
                if (x < w / 2f) l = maxOf(l, x + gap) else r = minOf(r, x - gap)
            }
            for (p in line) keep(p[0], p[1], LINE_GAP_DP * density)
            for (m in marks) keep(m[0], m[1], MARK_GAP_DP * density)
            val at = Place(l, r, bottom)
            if (at.width() >= MIN_ROOM_DP * density) return at
        }
        return null
    }
}
