package com.noor.app.ui.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.R
import com.noor.app.ui.components.NoorMotion
import com.noor.app.ui.components.alive.FIRST_SIGHT_MS
import com.noor.app.ui.components.alive.FirstSight
import com.noor.app.ui.components.alive.sweep
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.app.weather.Forecast
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * (11 December 2026, the owner: "I don't like the wind compass. It's not even showing the degrees. ... The wind compass
 * doesn't even move at all. Doesn't look nice.") The wind's compass, drawn again:
 *
 * - North is up and it is never mirrored, in Arabic too: it is a map of the directions, not a line of text. Only its
 *   words are the language's (the four points' letters, the numbers in the digits chosen, the point's short name).
 * - A tick every 5° (every 10° on the small tile), longer every 30°, the 30° marks numbered (30, 60, 120 ...) and the
 *   four points lettered, north's in red.
 * - THE ARROW SHOWS THE WAY THE WIND BLOWS: IT COMES FROM THE FEATHERED END. An arrow in flight downwind: its feathered
 *   tail at the bearing the wind comes from (the meteorological direction every forecast gives: "a west wind", "270°" =
 *   from the west), its head at the side the wind blows to. (Coordinator's review, 11 December 2026: an arrow is read as
 *   moving head first, so a head at the west read as a wind going west, against "From the west"; Apple Weather reads the
 *   same way.) One needle, continuous behind the hub; both ends just inside the letters, which are drawn over it with a
 *   dark halo, so none is ever hidden. The bearing in degrees and its point ("270°", "W") are in the middle, and the
 *   degrees are a left-to-right isolate, so Arabic text never moves the degree sign to the number's other side.
 * - It turns to the direction when it is shown, and whenever the moment shown changes (the hour, or a finger along the
 *   day's chart), always the shorter way round ([turnTowards]) and on a soft spring, as a vane settles. With gusts well
 *   above the mean wind it sways a little round that direction ([swayDeg]); never in tests, or with Android's
 *   animations off.
 */

/** The eight points (0 north .. 7 northwest) for a direction in degrees from north; -1 for none (NaN). */
internal fun windPoint(deg: Float): Int {
    if (deg.isNaN() || deg.isInfinite()) return -1
    val d = ((deg % 360f) + 360f) % 360f
    return ((d + 22.5f) / 45f).toInt() % 8
}

/** A direction as whole degrees from north, 0..359, in the digits chosen ("270°", "٢٧٠°"); "–" for none. */
internal fun windDegrees(f: Formatter, deg: Float): String {
    if (deg.isNaN() || deg.isInfinite()) return "–"
    val d = ((deg.roundToInt() % 360) + 360) % 360
    // (A left-to-right isolate: in an Arabic line "282°" otherwise showed as "°282".)
    return "\u2066" + f.number(d) + "°\u2069"
}

/**
 * The comma between two parts of one line: the Arabic comma "، " in a language written in Arabic script (Arabic, Urdu),
 * ", " otherwise. (Coordinator's review, 12 December 2026: "أقوى هبّة, 2:00 م" had a Latin comma.)
 */
internal fun listComma(f: Formatter): String = if (f.lang.script == com.noor.prayer.text.Script.ARABIC) "، " else ", "

/**
 * The angle to turn to for [target] (deg) from [current] (deg, unwrapped: it may be any number of turns round): the
 * same direction as [target], at most half a turn from [current]. So the arrow goes from 350° to 10° through north
 * (20°), never back round through south (340°).
 */
internal fun turnTowards(current: Float, target: Float): Float {
    if (target.isNaN()) return current
    val d = (((target - current) % 360f) + 540f) % 360f - 180f
    return current + d
}

/**
 * The direction the wind comes from at [t] (unix seconds), between the hours around it the shorter way round (the
 * hours' straight average of 350° and 10° is 180°: the opposite wind). NaN outside the forecast's hours or where one is
 * missing.
 */
internal fun windFromAt(h: Forecast.Hourly, t: Long): Float {
    if (h.size == 0 || t < h.time[0] || t > h.time[h.size - 1]) return Float.NaN
    val x = h.index(t); val i = x.toInt(); val j = minOf(i + 1, h.size - 1); val fr = x - i
    val a = h.windFrom.getOrElse(i) { Float.NaN }; val b = h.windFrom.getOrElse(j) { Float.NaN }
    if (a.isNaN() || b.isNaN()) return if (fr < 0.5f) a else b
    val v = turnTowards(a, b)
    val d = a + (v - a) * fr
    return ((d % 360f) + 360f) % 360f
}

/**
 * How far (deg, either way) the arrow sways with gusts: none for a steady wind (gusts less than a quarter above it) or a
 * calm, up to 5° for a gusty one. A small, slow movement: the gustier, the wider.
 */
internal fun swayDeg(windKmh: Float, gustKmh: Float): Float {
    if (windKmh.isNaN() || gustKmh.isNaN() || windKmh < 3f) return 0f
    val spread = (gustKmh - windKmh) / maxOf(windKmh, 8f)
    return ((spread - 0.25f) * 8f).coerceIn(0f, 5f)
}

/** The short names of the eight points in the language (N, NE ... ; شمال، شمال شرق ...). */
@Composable
internal fun windPointShort(deg: Float): String {
    val i = windPoint(deg)
    if (i < 0) return "–"
    return stringResource(POINTS[i])
}

private val POINTS = intArrayOf(R.string.wx_pt_n, R.string.wx_pt_ne, R.string.wx_pt_e, R.string.wx_pt_se, R.string.wx_pt_s, R.string.wx_pt_sw, R.string.wx_pt_w, R.string.wx_pt_nw)

/**
 * The wind's compass, [side] across: see the notes above. [from] the direction the wind comes from (deg; NaN: no arrow).
 * [centre] the lines in its middle (the first two larger); by default the bearing in degrees over its point.
 * [sway] how far it sways with gusts ([swayDeg]). [numbers]: the 30° marks numbered (on a compass large enough).
 */
@Composable
internal fun WindCompass(
    from: Float, side: Dp, f: Formatter, modifier: Modifier = Modifier, centre: List<String>? = null, sway: Float = 0f,
    numbers: Boolean = side >= 150.dp, description: String? = null,
    /** The arrow turns to its bearing when this is first seen, and lives only while it is (null: at once, always). */
    sight: FirstSight? = null,
) {
    val letters = f.other?.compass ?: if (f.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")
    val inTests = com.noor.app.ui.today.SkyCompute.synchronous
    val ctx = LocalContext.current
    val motion = remember(ctx) { com.noor.app.ui.components.animationsOn(ctx) } && !inTests
    // The arrow's angle, unwrapped. Shown: from north to the direction; then to each new direction the shorter way.
    // (25 December 2026) On a tile it waits until it is seen: it turned while the page was built, where nobody saw it. It
    // comes from a third of the dial away at most, and lands without swinging past.
    val angle = remember { Animatable(if (from.isNaN()) 0f else if (!motion) from else if (sight == null) 0f else from - turnTowards(0f, from).coerceIn(-FAR_TURN, FAR_TURN)) }
    LaunchedEffect(from, motion) {
        if (from.isNaN()) return@LaunchedEffect
        if (sight != null && !sight.begun) snapshotFlow { sight.begun }.first { it }
        val to = turnTowards(angle.value, from)
        if (!motion) angle.snapTo(to) else if (sight != null && sight.now < 1f) { val a = angle.value; sweep(FIRST_SIGHT_MS, NoorMotion.Ease) { angle.snapTo(a + (to - a) * it) } }
        else angle.animateTo(to, spring(dampingRatio = 1f, stiffness = 70f))
    }
    val swing = remember { mutableFloatStateOf(0f) }
    if (motion && sway > 0f && sight?.inSight != false) GustWander(swing, sight)

    val measurer = rememberTextMeasurer()
    val letterSp = (side.value * 0.075f).coerceIn(10f, 15f)
    val numberSp = (side.value * 0.05f).coerceIn(8.5f, 10.5f)
    val centreLines = centre ?: listOf(windDegrees(f, from), windPointShort(from))
    // (Coordinator's review, 11 December 2026: the four points must always read clearly.) Each letter with a soft dark
    // halo, drawn after the needle; the needle itself stays inside the ring of letters and numbers, never across them.
    val halo = androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset.Zero, 6f)
    // Laid out once for each set of words, not in every frame the arrow moves.
    val styledLetters = remember(letters, letterSp) {
        letters.mapIndexed { k, l -> measurer.measure(l, TextStyle(fontSize = letterSp.sp, fontWeight = FontWeight.Bold, color = if (k == 0) NORTH_LETTER else Color.White, shadow = halo)) }
    }
    val styledNumbers = remember(f, numbers, numberSp) {
        if (!numbers) emptyList() else (1 until 12).filter { it % 3 != 0 }.map { k ->
            k * 30 to measurer.measure(f.number(k * 30), TextStyle(fontSize = numberSp.sp, fontWeight = FontWeight.Medium, color = Color(0xA6FFFFFF)).merge(Tabular))
        }
    }
    val hubFrac = 0.42f
    val big = (side.value * if (centre == null) 0.11f else 0.135f).coerceIn(15f, 24f)
    val styledCentre = remember(centreLines, side, big) {
        val maxW = (side.value * hubFrac * 0.92f)
        val sizes = if (centre == null) listOf(big, 11.5f) else listOf(9f, big, 8.5f)
        val weights = if (centre == null) listOf(FontWeight.SemiBold, FontWeight.Medium) else listOf(FontWeight.SemiBold, FontWeight.SemiBold, FontWeight.Normal)
        centreLines.take(3).mapIndexed { k, s -> Triple(s, sizes.getOrElse(k) { 10f }, weights.getOrElse(k) { FontWeight.Normal }) } to maxW
    }
    // (Its own layer: the arrow moves, the page around it is not drawn again.)
    Canvas(modifier.size(side).graphicsLayer().semantics { if (description != null) contentDescription = description }) {
        val c = center
        val rad = size.minDimension / 2 - 1.dp.toPx()
        // The dial: a soft glass disc and its rim.
        drawCircle(Brush.radialGradient(listOf(Color(0x24FFFFFF), Color(0x0DFFFFFF)), c, rad), rad, c)
        drawCircle(Color(0x3DFFFFFF), rad, c, style = Stroke(1.dp.toPx()))
        // Ticks: every 5° (10° when small), longer at 10° and 30°, north's red.
        val step = if (numbers) 5 else 10
        val majorLen = (rad * 0.068f).coerceIn(5.dp.toPx(), 7.dp.toPx())
        for (deg in 0 until 360 step step) {
            val major = deg % 30 == 0; val mid = deg % 10 == 0
            val len = when { major -> majorLen; mid -> majorLen * 0.64f; else -> majorLen * 0.36f }
            val a = deg * PI / 180
            val r0 = rad - 1.5.dp.toPx() - len; val r1 = rad - 1.5.dp.toPx()
            val col = when { deg == 0 -> NORTH_TICK; major -> Color(0xC7FFFFFF); mid -> Color(0x66FFFFFF); else -> Color(0x38FFFFFF) }
            drawLine(col, Offset(c.x + r0 * sin(a).toFloat(), c.y - r0 * cos(a).toFloat()), Offset(c.x + r1 * sin(a).toFloat(), c.y - r1 * cos(a).toFloat()),
                if (major) 1.6.dp.toPx() else 1.dp.toPx(), StrokeCap.Round)
        }
        val lr = rad - 1.5.dp.toPx() - majorLen - letterSp.sp.toPx() * 0.72f
        val hub = rad * hubFrac
        // The needle: an arrow in flight downwind, its feathered tail towards where the wind comes from ("up" once turned to
        // [arrowAt]), its head across the dial where the wind blows to; both ends inside the ring of letters (so it never
        // hides one); one line, faint behind the hub (its words stay clear) and bright either side of it.
        val arrowAt = if (from.isNaN()) Float.NaN else angle.value + swing.floatValue * sway
        if (!arrowAt.isNaN()) {
            val tipR = maxOf(lr - letterSp.sp.toPx() * 0.55f - 1.5.dp.toPx(), hub + 10.dp.toPx())
            val headLen = ((tipR - hub) * 0.6f).coerceIn(7.dp.toPx(), 14.dp.toPx())
            val headHalf = headLen * 0.48f
            val notch = tipR - headLen * 0.74f
            val wide = 1.7.dp.toPx(); val thin = 0.8.dp.toPx()
            rotate(arrowAt, c) {
                val x = c.x; val y = c.y
                // Head half (towards where the wind blows, "down" here): a shaft widening from the hub to the head, and the
                // head with its notch.
                val shaft = Path().apply { moveTo(x - thin, y + hub); lineTo(x - wide, y + notch); lineTo(x + wide, y + notch); lineTo(x + thin, y + hub); close() }
                val head = Path().apply { moveTo(x, y + tipR); lineTo(x - headHalf, y + tipR - headLen); lineTo(x, y + notch); lineTo(x + headHalf, y + tipR - headLen); close() }
                // Tail half (towards where it comes from, "up"): the same slender shaft, ending in two pairs of feathers
                // swept back from the shaft, as on an arrow.
                val tailR = tipR - 1.dp.toPx()
                val tail = Path().apply { moveTo(x - thin, y - hub); lineTo(x - thin, y - tailR); lineTo(x + thin, y - tailR); lineTo(x + thin, y - hub); close() }
                val fl = (headLen * 0.62f).coerceAtLeast(4.dp.toPx())
                val shade = Color(0x59000000); val off = Offset(0f, 1.dp.toPx())
                // A soft shade under it, so it stands off the dial.
                translate(off.x, off.y) {
                    drawPath(shaft, shade); drawPath(head, shade); drawPath(tail, shade)
                }
                // The line through the hub, faint, so the needle reads as one.
                drawLine(Color(0x66FFFFFF), Offset(x, y - hub), Offset(x, y + hub), thin * 1.6f, StrokeCap.Butt)
                drawPath(shaft, Color.White); drawPath(head, Color.White)
                drawPath(tail, Color(0xE6FFFFFF))
                for (k in 0..1) {
                    val fy = y - tailR + k * fl * 0.55f
                    drawLine(Color(0xE6FFFFFF), Offset(x, fy + fl * 0.5f), Offset(x - fl * 0.42f, fy), 1.3.dp.toPx(), StrokeCap.Round)
                    drawLine(Color(0xE6FFFFFF), Offset(x, fy + fl * 0.5f), Offset(x + fl * 0.42f, fy), 1.3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        // The four points' letters and the 30° numbers, inside the ticks, over everything.
        styledLetters.forEachIndexed { k, t ->
            drawText(t, topLeft = Offset(c.x + lr * sin(k * PI / 2).toFloat() - t.size.width / 2f, c.y - lr * cos(k * PI / 2).toFloat() - t.size.height / 2f))
        }
        val nr = rad - 1.5.dp.toPx() - majorLen - numberSp.sp.toPx() * 0.95f
        styledNumbers.forEach { (deg, t) ->
            val a = deg * PI / 180
            drawText(t, topLeft = Offset(c.x + nr * sin(a).toFloat() - t.size.width / 2f, c.y - nr * cos(a).toFloat() - t.size.height / 2f))
        }
        // The hub, where the bearing is written.
        drawCircle(Color(0x2E0B1020), hub, c)
        drawCircle(Color(0x29FFFFFF), hub, c, style = Stroke(1.dp.toPx()))
        // The words in the middle (TextMeasurer keeps their layouts between frames).
        val (lines, maxWdp) = styledCentre
        val maxW = (maxWdp * density).toInt().coerceAtLeast(1)
        val laid: List<TextLayoutResult> = lines.map { (s, sp, w) ->
            measurer.measure(s, TextStyle(fontSize = sp.sp, fontWeight = w, color = Color.White).merge(Tabular), maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxW))
        }
        var y = c.y - laid.sumOf { it.size.height } / 2f
        laid.forEach { t -> drawText(t, topLeft = Offset(c.x - t.size.width / 2f, y)); y += t.size.height }
    }
}

private const val FAR_TURN = 120f

/**
 * Where the arrow stands in the gusts at [s] seconds (-1 .. 1), 0 at the start: two slow waves that never fall together, so it wanders and
 * never swings to a beat. (It swung to and fro every 4.6 s: close to the one swing in five seconds that Apple warns of, and it asked for every
 * frame of the screen for as long as the weather was open, wherever the page stood.)
 */
internal fun gustWander(s: Float): Float = 0.6f * sin(s * 2f * PI.toFloat() / 17f) + 0.4f * sin(s * 2f * PI.toFloat() / 29f)

/** Moves [swing] with the gusts, some ten times a second (a quarter of a pixel each time): only while the app is in front, not under a scrolling finger, never in Battery Saver. */
@Composable
private fun GustWander(swing: MutableFloatState, sight: FirstSight?) {
    val ctx = LocalContext.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val clock = remember { floatArrayOf(0f) }
    LaunchedEffect(owner) {
        val power = ctx.getSystemService(android.os.PowerManager::class.java)
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                if (power?.isPowerSaveMode == true) { last = 0L; delay(1000); continue }
                if (sight != null && System.nanoTime() - sight.movedAt < 150_000_000L) { last = 0L; delay(150); continue }
                withFrameNanos { now -> if (last != 0L) clock[0] += ((now - last) / 1e9f).coerceAtMost(0.2f); last = now; swing.floatValue = gustWander(clock[0]) }
                delay(85)
            }
        }
    }
}

private val NORTH_TICK = Color(0xFFFF6E62)
private val NORTH_LETTER = Color(0xFFFF8A80)
