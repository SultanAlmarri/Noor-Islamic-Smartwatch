package com.noor.app.ui.support

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.support.Support
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.withTick
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * (0.35) "Support Minhad" at the foot of Settings' first page (the owner, 7 December 2026: "I like that it's at the very
 * bottom ... but that button is not looking visually special in any way ... make that button look special and beautiful
 * and top-notch to differentiate it from other buttons").
 *
 * Not a row among rows: a small evening sky of its own, the hour the app is most about. Deep night at its top, the
 * rose of the afterglow under it and the gold of the horizon at its foot, with the glow of the set Sun in the far
 * corner; a young crescent; Minhad's eight-pointed stars, twinkling each in its own time; now and then a soft light
 * passing over it like the light on glass. On it, the Support page's own sign (the heart in its disc of dusk,
 * [SupportHeart]) beating gently, the name, one line, and a gold way in. Once support has been given the line says
 * thank you and the heart is gold.
 *
 * Everything that moves is read while drawing only (nothing is composed again for it), and nothing moves at all when
 * the phone asks for no animations ([LocalAmbientMotion]). The words stand on the dark middle of the sky (white on
 * at worst #3A2152: over 12:1).
 *
 * (0.35 bug hunt) What it costs: its sky moves only while the banner is on the screen (Settings is a long page and the
 * banner is at its foot; until then it was redrawn some 60 to 120 times a second for as long as Settings was open,
 * wherever the page was scrolled), and at most [FPS] times a second (a twinkle and a slow light need no more). Every
 * motion of it comes round whole at the end of its period ([BannerSky]): the stars turned back by 30° at each restart.
 * Whether support has been given is followed as it changes ([Support.record]): read once, in the first seconds after
 * a start, it stayed "not yet" until Settings was opened again.
 */
@Composable
fun SupportBanner(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val record by Support.record.collectAsState()
    val supported = record?.let { it.tips > 0 || it.thankedAhead } ?: false
    val context = androidx.compose.ui.platform.LocalContext.current
    // (Not read yet, the first seconds after a start: read now, off the main thread.)
    LaunchedEffect(Unit) {
        if (Support.record.value == null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { Support.book(context).read() }.getOrNull()?.let { r -> if (Support.record.value == null) Support.recordNow = r }
        }
    }
    val motion = LocalAmbientMotion.current
    var onScreen by remember { mutableStateOf(false) }
    val clock = remember { mutableFloatStateOf(BannerSky.STILL) }
    LaunchedEffect(motion, onScreen) {
        if (!motion) { clock.floatValue = BannerSky.STILL; return@LaunchedEffect }
        if (!onScreen) return@LaunchedEffect
        // The sky's own time runs on from where it stopped (no jump when the banner comes back into sight).
        var phase = clock.floatValue
        var last = -1L
        var shown = 0L
        // (An infinite animation's frames, as Compose's own infinite transitions take them: a test, which waits for the
        // screen to be still, stops them rather than waiting for ever.)
        while (true) {
            androidx.compose.animation.core.withInfiniteAnimationFrameNanos { now ->
                if (last >= 0) phase = BannerSky.advance(phase, (now - last) / 1_000_000L)
                last = now
                if (now - shown >= 1_000_000_000L / BannerSky.FPS) { shown = now; clock.floatValue = phase }
            }
        }
    }
    val shape = RoundedCornerShape(28.dp)
    val source = remember { MutableInteractionSource() }
    val title = stringResource(R.string.support_title)
    Box(
        modifier
            .fillMaxWidth()
            // (On the screen at all: its bounds within the scrolling page's, which clips it.)
            .onGloballyPositioned { c -> onScreen = c.boundsInWindow().let { it.width > 0f && it.height > 0f } }
            .pressScale(source, 0.98f)
            .shadow(14.dp, shape, ambientColor = Glow.copy(alpha = 0.55f), spotColor = Glow.copy(alpha = 0.55f))
            .clip(shape)
            .drawBehind { dusk(clock.floatValue, motion) }
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.06f), Gold.copy(alpha = 0.30f))), shape)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClickLabel = title, onClick = withTick(onOpen))
            .heightIn(min = 112.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.padding(start = 18.dp, end = 16.dp, top = 18.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            // The heart beats twice, then rests (a heartbeat, not a pulse), as long as the page is open.
            SupportHeart(lit = supported, moment = { 0f }, pulse = { if (motion) beat(clock.floatValue) else 1f }, side = 60.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
                Text(stringResource(if (supported) R.string.support_thanks_title else R.string.support_card_title), color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp), modifier = Modifier.padding(top = 3.dp))
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(36.dp).clip(CircleShape).drawBehind {
                drawCircle(Brush.verticalGradient(listOf(Pale, Gold, GoldDeep)))
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Ink, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/**
 * (0.35) The banner's sky's time: a phase 0..1 over [PERIOD_MS]. Every motion drawn from it comes round whole at the
 * end of the period, so its restart cannot be seen: the twinkles and the beat repeat a whole number of times in it,
 * and the stars, eight-pointed (alike every 45°), turn a whole number of eighths of a turn.
 */
internal object BannerSky {
    /** The phase when nothing moves (animations off). */
    const val STILL = 0.18f
    /** At most this many new pictures a second. */
    const val FPS = 30
    fun advance(phase: Float, ms: Long): Float = ((phase + ms.toFloat() / PERIOD_MS) % 1f).let { if (it < 0f) it + 1f else it }
    /** A star's turn at [t] (degrees), for a star that twinkles [speed] times a period (a whole number). */
    fun starTurn(t: Float, speed: Float): Float = 22.5f + STAR_TURN * t * speed
    /** How far a star turns in a period, per twinkle: one eighth of a turn, the star's own symmetry. */
    const val STAR_TURN = 45f
}

internal const val PERIOD_MS = 9_000

private val Night = Color(0xFF16184A)
private val Plum = Color(0xFF3A2152)
private val Rose = Color(0xFF8E3F6E)
private val Ember = Color(0xFFE08A5A)
private val Gold = Color(0xFFE9C27A)
private val GoldDeep = Color(0xFFC99A4E)
private val Pale = Color(0xFFFBEBC6)
private val Glow = Color(0xFF8E3F6E)
private val Ink = Color(0xFF2A1A3A)

/** The heart's size at [t] of the sky's period: two beats close together, then a long rest (every 3 s: three to a period). */
internal fun beat(t: Float): Float {
    fun one(at: Float, depth: Float): Float {
        val x = ((t * PERIOD_MS / 1000f) % 3f - at) / 0.16f
        return if (x < 0f || x > 1f) 0f else depth * sin(PI * x).toFloat()
    }
    return 1f + one(0.0f, 0.075f) + one(0.24f, 0.05f)
}

/** The card's sky at [t] of its period. */
private fun DrawScope.dusk(t: Float, motion: Boolean) {
    val w = size.width; val h = size.height
    val rtl = layoutDirection == LayoutDirection.Rtl
    fun x(f: Float) = if (rtl) w * (1f - f) else w * f
    // The sky, top to foot: night, plum, the afterglow's rose, the horizon's ember.
    drawRect(Brush.verticalGradient(0f to Night, 0.46f to Plum, 0.80f to Rose, 1f to Ember))
    // The glow of the Sun just set, low in the far corner, breathing very slowly.
    val breathe = if (motion) 0.5f + 0.5f * sin(2 * PI * t).toFloat() else 0.6f
    val sun = Offset(x(0.86f), h * 1.08f)
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.55f + 0.12f * breathe), Ember.copy(alpha = 0.18f), Color.Transparent), sun, w * 0.55f), w * 0.55f, sun)
    // A young crescent, high on the far side, its lit edge towards the set Sun.
    val m = Offset(x(0.72f), h * 0.26f)
    val r = h * 0.105f
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(m, r)) }
    val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(m.x + (if (rtl) 0.42f else -0.42f) * r, m.y - 0.20f * r), r * 0.96f)) }
    val crescent = Path.combine(PathOperation.Difference, disc, bite)
    drawCircle(Brush.radialGradient(listOf(Pale.copy(alpha = 0.22f), Color.Transparent), m, r * 3.2f), r * 3.2f, m)
    drawPath(crescent, Pale)
    // Minhad's stars, each twinkling at its own pace (still when animations are off).
    for (s in STARS) {
        val a = if (motion) 0.35f + 0.65f * (0.5f + 0.5f * sin(2 * PI * (t * s.speed + s.phase)).toFloat()) else 0.8f
        star(Offset(x(s.x), h * s.y), s.size.dp.toPx(), Pale.copy(alpha = a * s.bright), if (motion) BannerSky.starTurn(t, s.speed) else 22.5f)
    }
    // Now and then a soft light passes over the glass, from the near side to the far, once a period.
    if (motion) {
        val k = ((t - 0.10f) / 0.16f)
        if (k in 0f..1f) {
            val cx = -0.3f * w + k * 1.6f * w
            val band = w * 0.22f
            val from = Offset(x((cx - band) / w), 0f); val to = Offset(x((cx + band) / w), h)
            drawRect(Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.13f * sin(PI * k).toFloat()), 1f to Color.Transparent, start = from, end = to))
        }
    }
}

private class Spark(val x: Float, val y: Float, val size: Float, val bright: Float, val speed: Float, val phase: Float)

/** Where the stars stand (fractions of the card, near side first), their size (dp), brightness and twinkle. */
private val STARS = listOf(
    Spark(0.30f, 0.16f, 3.0f, 0.95f, 1f, 0.00f),
    Spark(0.44f, 0.34f, 2.0f, 0.70f, 2f, 0.31f),
    Spark(0.55f, 0.12f, 2.4f, 0.85f, 1f, 0.62f),
    Spark(0.62f, 0.44f, 1.7f, 0.60f, 3f, 0.17f),
    Spark(0.83f, 0.14f, 2.2f, 0.80f, 2f, 0.84f),
    Spark(0.91f, 0.36f, 3.2f, 1.00f, 1f, 0.45f),
    Spark(0.20f, 0.40f, 1.6f, 0.55f, 3f, 0.70f),
)

/** The eight-pointed star (as [SupportHeart]'s). */
private fun DrawScope.star(at: Offset, outer: Float, color: Color, degrees: Float) {
    val inner = outer * 0.52f
    val path = Path()
    for (i in 0 until 16) {
        val a = Math.toRadians(degrees + i * 22.5)
        val rr = if (i % 2 == 0) outer else inner
        val px = at.x + rr * cos(a).toFloat(); val py = at.y + rr * sin(a).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color)
}
