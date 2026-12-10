package com.noor.app.ui.dua

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.Tints
import com.noor.app.util.Formatter
import com.noor.prayer.PrayerDay
import com.noor.prayer.dua.DuaTimes
import com.noor.prayer.dua.DuaWindow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.27) The sign of du'a: two hands raised, palms open, fingers together, as in du'a (drawn here, in a 24-unit box,
 * so the fingers can be parted by cutting the shape: a vector drawable cannot subtract). White, for a disc of sky.
 */
object DuaHands {
    // The right hand, palm towards us: fingers up and together, the thumb out to the side. The left is its mirror.
    private const val HAND = "M13.4 21 L13.0 8.0 C13.0 5.6 14.6 4.0 16.6 4.0 C18.6 4.0 20.2 5.6 20.2 8.0 L20.2 12.2 L21.6 10.4 " +
        "C22.2 9.6 23.3 9.6 23.8 10.4 C24.1 10.9 24.0 11.5 23.7 12.0 L20.6 17.4 C20.0 18.6 19.4 19.8 19.2 21 Z"

    /** The two hands in a 24 × 24 box. */
    val path: Path by lazy {
        val hand = PathParser().parsePathString(HAND).toPath()
        val fingers = Path().apply {
            for (x in floatArrayOf(14.75f, 16.35f, 17.95f)) addRoundRect(RoundRect(x, 3f, x + 0.55f, if (x == 16.35f) 8.6f else 8.2f, 0.27f, 0.27f))
        }
        val one = Path().apply { op(hand, fingers, PathOperation.Difference) }
        // Each hand leans out a little (about its wrist), the two a little apart.
        val right = Path().apply { addPath(one); transform(Matrix().apply { translate(16f, 21f); rotateZ(8f); translate(-16f, -21f) }); translate(Offset(-1.2f, 0f)) }
        val left = Path().apply { addPath(right); transform(Matrix().apply { translate(24f, 0f); scale(-1f, 1f) }) }
        Path().apply { op(right, left, PathOperation.Union) }
    }

    /** As an icon, for [androidx.compose.material3.Icon] (tinted by it). */
    val painter: Painter = object : Painter() {
        override val intrinsicSize: Size = Size.Unspecified
        override fun DrawScope.onDraw() {
            val k = size.minDimension / 24f
            translate((size.width - 24f * k) / 2f, (size.height - 24f * k) / 2f) {
                scale(k, k, pivot = Offset.Zero) { drawPath(path, Color.White) }
            }
        }
    }

    fun DrawScope.drawHands(center: Offset, box: Float, color: Color) {
        val k = box / 24f
        translate(center.x - box / 2f, center.y - box / 2f) { scale(k, k, pivot = Offset.Zero) { drawPath(path, color) } }
    }
}

/** The sign's colour: Minhad's gold, the colour of what stands out (Tints: a sky of that colour, IconTileLook). */
internal val DuaLook: IconTileLook = IconTileLook.of(Tints.Gold)

/** The time of du'a under way at [now], the one ending soonest; null when none is (or a day's times are missing). */
fun duaWindowNow(now: Instant, zone: ZoneId, hijriAdjust: Int, dayFor: (LocalDate) -> PrayerDay?): DuaWindow? = runCatching {
    DuaTimes.active(now, zone, hijriAdjust) { d -> dayFor(d) ?: error("no day $d") }.firstOrNull()
}.getOrNull()

/** (0.30) The next time of du'a to begin after [now] (for the quiet sign's TalkBack); null when none is known. */
fun duaWindowNext(now: Instant, zone: ZoneId, hijriAdjust: Int, dayFor: (LocalDate) -> PrayerDay?): DuaWindow? = runCatching {
    DuaTimes.windows(now, zone, hijriAdjust) { d -> dayFor(d) ?: error("no day $d") }.filter { it.start.isAfter(now) }.minByOrNull { it.start }
}.getOrNull()

/**
 * (0.27; 0.30 always there) The home screen's sign of the times of du'a, in the sky's upper corner. While a time is
 * under way it is lit: a small disc of gold sky with the raised hands in it, a soft glow, and a thin ring round it
 * running down with the time left (read at drawing, from [clock], so the clock never recomposes it). Otherwise it is the
 * same sign unlit, the hands on a disc of glass like the place's capsule beside it, with no ring (the owner, 29 November
 * 2026: "I want that icon to always remain there"). It says nothing; touched, it opens the page. TalkBack reads what is
 * under way and how long is left, or, unlit, the page's name and what comes next ([next]) and how soon.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeDuaSign(window: DuaWindow?, now: Instant, clock: () -> Instant, f: Formatter, onClick: () -> Unit, modifier: Modifier = Modifier, disc: Dp = 36.dp, next: DuaWindow? = null) {
    val lit by animateFloatAsState(if (window != null) 1f else 0f, tween(600), label = "dua_lit")
    val w = remember { arrayOfNulls<DuaWindow>(1) }
    if (window != null) w[0] = window
    val shown = w[0]
    val desc = if (window != null) stringResource(R.string.dua_sign_desc, stringResource(DuaNames.of(window.kind)), duaDuration(window.left(now), f))
        else if (next != null) stringResource(R.string.day030_dua_quiet_desc, stringResource(DuaNames.of(next.kind)), duaDuration(Duration.between(now, next.start), f))
        else stringResource(R.string.dua_title)
    // (0.35) What it says to TalkBack also in a tooltip, on a long press; a tap opens the times of du'a.
    com.noor.app.ui.components.NameTip(desc, modifier) {
    Box(
        Modifier.size(48.dp).testTag(if (window != null) "dua_sign" else "dua_sign_quiet")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = withTick(onClick))
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(disc + 10.dp)) {
            val r = (disc / 2).toPx()
            val k = lit
            if (k > 0f) {
                // A soft glow of gold round the disc, as of light behind it.
                drawCircle(Brush.radialGradient(listOf(DuaLook.bottom.copy(alpha = 0.55f * k), Color.Transparent), center, r * 1.45f), r * 1.45f, center)
                drawCircle(Brush.verticalGradient(0f to DuaLook.top.copy(alpha = k), 0.62f to DuaLook.middle.copy(alpha = k), 1f to DuaLook.bottom.copy(alpha = k), startY = center.y - r, endY = center.y + r), r, center)
            }
            if (k < 1f) {
                // Unlit: glass, as the place's capsule (white at 14%, its edge at 22%), a shade under it so it reads on a pale sky.
                drawCircle(Color.Black.copy(alpha = 0.10f * (1f - k)), r, center)
                drawCircle(Color.White.copy(alpha = 0.14f * (1f - k)), r, center)
            }
            drawCircle(Color.White.copy(alpha = 0.22f), r - 0.375.dp.toPx(), center, style = Stroke(0.75.dp.toPx()))  // (the sky line's edge: com.noor.app.ui.today.SkyBar)
            with(DuaHands) { drawHands(center, r * 1.12f, Color.White.copy(alpha = 0.92f + 0.08f * k)) }
            // The time left: a ring that empties clockwise towards the window's end.
            if (shown != null && k > 0f) {
                val total = Duration.between(shown.start, shown.end).seconds.coerceAtLeast(1)
                val left = (shown.left(clock()).seconds.toFloat() / total).coerceIn(0f, 1f)
                val ring = r + 3.5.dp.toPx(); val sw = 1.6.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.22f * k), ring, center, style = Stroke(sw))
                drawArc(Color.White.copy(alpha = 0.92f * k), -90f, 360f * left, false, Offset(center.x - ring, center.y - ring), Size(ring * 2, ring * 2), style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
    }
    }
}
