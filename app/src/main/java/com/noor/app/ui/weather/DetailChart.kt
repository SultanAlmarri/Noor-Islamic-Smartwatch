package com.noor.app.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.Tabular
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How a series is drawn. */
internal enum class Look { HEAT, UV, WHITE, CYAN, SOFT, GOLD, SILVER, CLOUD, RAIN_BARS, AQI_BARS }

internal class Ser(val v: (Long) -> Float, val look: Look, val dashed: Boolean = false, val name: String? = null)

/**
 * How a measure is drawn and written: its series (the first is the measure), the number ([num], without its unit) and
 * its [unit], which hours it covers, its scale, and the time between two points of the chart ([step]).
 */
internal class Spec(
    val series: List<Ser>, val num: (Float) -> String, val unit: String?, val covered: (Long) -> Boolean,
    val lo: Float? = null, val hi: ((Float) -> Float)? = null, val minSpan: Float = 1f, val step: Long = 3600L,
    /** The sign written for a [unit] of "%" (a share): Arabic's "٪" ([com.noor.app.util.Formatter.percentSign]). */
    val pctSign: String = "%",
) {
    fun fmt(v: Float): String = if (v.isNaN()) "–" else com.noor.app.util.ltrFigure(num(v)) + (unit?.let { if (it == "%") pctSign else " $it" } ?: "")
    /** The unit as written beside a figure: the share's sign in the language's own form. */
    val shownUnit: String? get() = if (unit == "%") pctSign else unit
    val bars: Boolean get() = series[0].look == Look.RAIN_BARS || series[0].look == Look.AQI_BARS
}

/** A day of a measure, worked out once: the moments, the values of each series, the scale and its ticks. */
internal class ChartData(val start: Long, val end: Long, val ts: LongArray, val vals: List<FloatArray>, val lo: Float, val hi: Float, val ticks: List<Float>) {
    fun fx(t: Long) = ((t - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

internal fun chartData(sp: Spec, start: Long, end: Long): ChartData {
    val n = ((end - start) / sp.step).toInt()
    val ts = LongArray(n + 1) { start + it * sp.step }
    val vals = sp.series.map { s -> FloatArray(ts.size) { i -> if (sp.covered(ts[i])) s.v(ts[i]) else Float.NaN } }
    val all = vals.flatMap { a -> a.filter { !it.isNaN() } }
    var lo = sp.lo ?: (all.minOrNull() ?: 0f)
    var hi = sp.hi?.invoke(all.maxOrNull() ?: 0f) ?: (all.maxOrNull() ?: 1f)
    if (hi - lo < sp.minSpan) { if (sp.lo == null) { val m = (hi + lo) / 2; lo = m - sp.minSpan / 2 }; hi = lo + sp.minSpan }
    if (sp.lo == null) lo -= (hi - lo) * 0.08f
    if (sp.hi == null) hi += (hi - lo) * 0.08f
    return ChartData(start, end, ts, vals, lo, hi, niceTicks(lo, hi).let { t ->
        // (Round 13 critique) A line that crosses zero (the Moon's or the Sun's height, a winter's temperature) has a value
        // on each side of it: the Moon's chart read only 0° and −50° for a Moon up to 45°. With a quarter of the chart or
        // more on a side that has none, the scale takes the next finer step.
        val bare = (hi > 0f && hi / (hi - lo) >= 0.25f && t.none { it > 0f }) || (lo < 0f && -lo / (hi - lo) >= 0.25f && t.none { it < 0f })
        if (lo < 0f && hi > 0f && bare) niceTicks(lo, hi, finer = true) else t
    })
}

/** Three or four round values between [lo] and [hi] for the scale's lines. */
internal fun niceTicks(lo: Float, hi: Float, finer: Boolean = false): List<Float> {
    val range = hi - lo; if (range <= 0f || range.isNaN()) return emptyList()
    val rough = range / (if (finer) 7f else 4.2f)
    val mag = 10f.pow(floor(log10(rough)))
    // (2.5 only as 25, 250...: a scale never reads 22.5°.)
    val step = (if (mag >= 10f) listOf(1f, 2f, 2.5f, 5f, 10f) else listOf(1f, 2f, 5f, 10f)).map { it * mag }.first { it >= rough * 0.999f }
    val out = mutableListOf<Float>()
    var v = ceil(lo / step) * step
    while (v <= hi + 1e-3f) { if (v >= lo + range * 0.04f && v <= hi - range * 0.04f) out += v; v += step }
    return out
}

internal val MoonSilver = Color(0xFFE4EAF8)

/**
 * (0.36 emulator check) How much of the Moon is lit: whole percents, and one decimal under 10 % (a day after the new
 * Moon, a crescent 0.9 % lit was "0 %" beside the word "crescent"; timeanddate.com writes 0.9 % too).
 */
internal fun litPercent(f: com.noor.app.util.Formatter, lit: Double): String {
    val p = lit * 100
    return f.percentText(if (p < 9.95) f.decimal(String.format(java.util.Locale.ROOT, "%.1f", p).removeSuffix(".0")) else f.number(kotlin.math.round(p).toInt()))
}

internal fun uvColor(v: Float): Color {
    val x = (v / 11f).coerceIn(0f, 1f) * (UV_COLORS.size - 1); val i = x.toInt().coerceAtMost(UV_COLORS.size - 2)
    return lerp(UV_COLORS[i], UV_COLORS[i + 1], x - i)
}

/** The colour of a point of a series drawn with [look] (one colour along the line where the look has one). */
private fun colourOf(look: Look, v: Float, fahrenheit: Boolean): Color = when (look) {
    Look.HEAT -> heat(if (fahrenheit) (v - 32f) * 5f / 9f else v)
    Look.UV -> uvColor(v)
    Look.GOLD -> if (v >= 0f) lerp(Color(0xFFFFB23F), Color(0xFFFFE08A), (v / 60f).coerceIn(0f, 1f)) else Color(0x66FFCC57)
    Look.SILVER -> if (v >= 0f) MoonSilver else Color(0x59E4EAF8)
    Look.CYAN -> Color(0xFF7FD3E8)
    Look.CLOUD -> Color(0xFFDDE6F2)
    Look.SOFT -> Color(0x99FFFFFF)
    else -> Color.White
}
private fun tintOf(look: Look, hiColour: Color): Color = when (look) {
    Look.HEAT -> hiColour; Look.UV -> Color(0xFFF2D64B); Look.CYAN -> Color(0xFF7FD3E8); Look.GOLD -> Color(0xFFFFCC57)
    Look.SILVER -> MoonSilver; Look.CLOUD -> Color(0xFFDDE6F2); else -> Color.White
}
private fun varies(look: Look) = look == Look.HEAT || look == Look.UV || look == Look.GOLD || look == Look.SILVER

/**
 * Runs of valid points made smooth between the hours (monotone cubic, Fritsch–Carlson: no overshoot past the hours'
 * own values), [sub] points to an interval. Worked out once per size, never per frame.
 */
private fun smoothRuns(xs: FloatArray, ys: FloatArray, sub: Int): List<Pair<FloatArray, FloatArray>> {
    val runs = mutableListOf<Pair<FloatArray, FloatArray>>()
    var i = 0
    while (i < ys.size) {
        if (ys[i].isNaN()) { i++; continue }
        var j = i; while (j + 1 < ys.size && !ys[j + 1].isNaN()) j++
        val n = j - i + 1
        if (n >= 2) {
            val x = FloatArray(n) { xs[i + it] }; val y = FloatArray(n) { ys[i + it] }
            val d = FloatArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
            val m = FloatArray(n) { k -> when (k) { 0 -> d[0]; n - 1 -> d[n - 2]; else -> if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2f } }
            for (k in 0 until n - 1) {
                if (d[k] == 0f) { m[k] = 0f; m[k + 1] = 0f; continue }
                val a = m[k] / d[k]; val b = m[k + 1] / d[k]; val s = a * a + b * b
                if (s > 9f) { val tau = 3f / kotlin.math.sqrt(s); m[k] = tau * a * d[k]; m[k + 1] = tau * b * d[k] }
            }
            val ox = FloatArray((n - 1) * sub + 1); val oy = FloatArray(ox.size)
            for (k in 0 until n - 1) {
                val hk = x[k + 1] - x[k]
                for (q in 0 until sub) {
                    val t = q.toFloat() / sub; val t2 = t * t; val t3 = t2 * t
                    ox[k * sub + q] = x[k] + hk * t
                    oy[k * sub + q] = (2 * t3 - 3 * t2 + 1) * y[k] + (t3 - 2 * t2 + t) * hk * m[k] + (-2 * t3 + 3 * t2) * y[k + 1] + (t3 - t2) * hk * m[k + 1]
                }
            }
            ox[ox.size - 1] = x[n - 1]; oy[oy.size - 1] = y[n - 1]
            runs += ox to oy
        } else runs += floatArrayOf(xs[i]) to floatArrayOf(ys[i])
        i = j + 1
    }
    return runs
}

/** A moment of a day marked on the chart's horizon (the Moon's rise and set). */
internal class ChartEvent(val t: Long, val up: Boolean)

/**
 * (10 December 2026, the owner: "shuruq is not there") Names placed over a chart in rows, so that near ones never
 * overlap: each goes in the first row where it keeps [gap] from every name already there, else in the row where it
 * overlaps least. [centres] and [widths] in px across a width of [total]; returns each name's row and start, in the
 * order given (the day's order).
 */
internal fun staggerNames(centres: FloatArray, widths: FloatArray, total: Float, gap: Float, maxRows: Int = 3): List<Pair<Int, Float>> {
    val rows = List(maxRows) { mutableListOf<Pair<Float, Float>>() }
    return centres.indices.map { i ->
        val w = widths[i]; val l = (centres[i] - w / 2f).coerceIn(0f, maxOf(0f, total - w)); val r = l + w
        fun overlap(k: Int) = rows[k].sumOf { (a, b) -> maxOf(0f, minOf(r + gap, b) - maxOf(l - gap, a)).toDouble() }
        val k = (0 until maxRows).firstOrNull { overlap(it) == 0.0 } ?: (0 until maxRows).minBy { overlap(it) }
        rows[k] += l to r
        k to l
    }
}

/** A prayer's name over a chart: its place in the day (0..1), its row, its start and width on the screen. */
private class NameMark(val prayer: com.noor.prayer.Prayer, val fr: Float, val row: Int, val left: Dp, val width: Dp, val text: String)

/** (10 December 2026) Where a moment stands against now: gone, now, or to come. */
internal enum class Moment { PAST, NOW, FUTURE }

/** Within [near] seconds of now a moment is now; before, it is gone (its figures are what the model gave for it). */
internal fun momentOf(t: Long, now: Long, near: Long = 10 * 60L): Moment = when {
    kotlin.math.abs(t - now) <= near -> Moment.NOW
    t < now -> Moment.PAST
    else -> Moment.FUTURE
}

/** The names' rows: one line of the small names. */
private val NameRow = 13.dp

/**
 * (Polish hunt, 16 December 2026) A row of names as tall as the names: with the phone's text at 1.3 and more the rows
 * stayed 13 dp while the names grew, and Asr ran over Maghrib, Dhuhr over Isha. At the usual size, 13 dp as before.
 */
private fun nameRowFor(d: androidx.compose.ui.unit.Density): Dp = maxOf(NameRow, with(d) { NameStyle.lineHeight.toDp() } + 1.dp)
private val NameStyle = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold,
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
/** Shuruq is not a prayer: named in the sunrise's pale cream, its line faint, the five prayers in gold. */
private val ShuruqName = Color(0xD9F1E1B8)

/**
 * The day as a chart, the same on every page: the scale's round values on the end side, the hours under it, night
 * shaded, the prayers as gold lines named above (Fajr, Shuruq, Dhuhr, Asr, Maghrib and Isha, at the app's own times,
 * in up to three rows so near ones never overlap), the hours already gone dimmed, now as a white line with a dot, and a
 * finger reads any moment ([sel], 0..1 of the day; the page's large number follows it, and the moment's time stands
 * under its line). The lines, fills and bars are built once for a size (drawWithCache); only the marks for now and the
 * finger are drawn again as it moves.
 *
 * (10 December 2026, the owner: "when I scroll through the day ... the names just disappear") The names were drawn only
 * while no finger was on the chart (`if (sel == null)`: the moment's time took their place at the top). They now stay
 * whatever the finger does; the moment's time takes the place of the hours under the chart instead.
 */
@Composable
internal fun DayChart(
    sp: Spec, data: ChartData, day: LocalDate, r: WeatherReading, units: WxUnits, sel: Float?, onSel: (Float?) -> Unit,
    signs: Boolean = false, events: List<ChartEvent> = emptyList(), height: Dp = 214.dp,
) {
    val zone = r.zone; val f = units.f
    val start = data.start; val end = data.end
    val sd = remember(r, day) { r.sunDay(day) }
    // (All six, as the app works them out: never moved by the weather.)
    val prayers = remember(sd, start, end) { sd.prayers.filter { it.second.epochSecond in start..end } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val nowT = r.now.epochSecond
    val gutter = 36.dp
    // (Polish hunt, 16 December 2026) The hours under the chart and the scale beside it stand in boxes of the chart's own
    // size: their figures grow with the phone's text up to 1.3 (where they still fit), no further ("1010", "25%" and
    // "12 دوپہر" were clipped at 2.0). Charts in other apps do the same.
    val axis = com.noor.app.ui.components.limitedGrowth(1.3f)
    val lo = data.lo; val hi = data.hi
    val fahrenheit = units.fahrenheit
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = prayers.map { (p, _) -> f.prayerNameShort(p, day) }
    val nameRow = nameRowFor(density)
    // (With large text the names' rows are taller: the chart grows by as much, its plot keeps its height.)
    BoxWithConstraints(Modifier.fillMaxWidth().height(height + (nameRow - NameRow) * 3)) {
        val plotW = maxWidth - gutter
        val marks = remember(labels, prayers, plotW, rtl, start, end, density) {
            with(density) {
                val wPx = plotW.toPx()
                val widths = FloatArray(labels.size) { measurer.measure(labels[it], NameStyle, maxLines = 1).size.width.toFloat() }
                val centres = FloatArray(prayers.size) { k -> data.fx(prayers[k].second.epochSecond).let { fr -> wPx * (if (rtl) 1f - fr else fr) } }
                val placed = staggerNames(centres, widths, wPx, 5.dp.toPx())
                prayers.indices.map { k -> NameMark(prayers[k].first, data.fx(prayers[k].second.epochSecond), placed[k].first, placed[k].second.toDp(), widths[k].toDp() + 1.dp, labels[k]) }
            }
        }
        val rows = maxOf(1, (marks.maxOfOrNull { it.row } ?: 0) + 1)
        val namesH = nameRow * rows + 3.dp; val signsH = if (signs) 28.dp else 0.dp; val topPad = namesH + signsH + 6.dp; val botPad = 22.dp
    Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().pointerInput(start, rtl) {
            fun frac(x: Float) = (x / size.width).let { if (rtl) 1f - it else it }.coerceIn(0f, 1f)
            awaitEachGesture {
                val down = awaitFirstDown(); onSel(frac(down.position.x)); down.consume()
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    onSel(frac(c.position.x)); c.consume()
                }
                // (The owner, 10 Dec 2026: "when I let go of the screen, they don't go back to the current position") Let go,
                // the chart reads now again.
                onSel(null)
            }
        }) {
            val wDp = maxWidth
            fun xDp(fr: Float) = wDp * (if (rtl) 1f - fr else fr)
            // The chart itself, built once for its size.
            Spacer(Modifier.fillMaxSize().mirrorRtl().drawWithCache {
                val w = size.width; val y0 = topPad.toPx(); val y1 = size.height - botPad.toPx(); val hh = y1 - y0
                fun X(fr: Float) = w * fr
                fun Y(v: Float) = y1 - hh * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
                val nowX = when { nowT < start -> 0f; nowT > end -> w; else -> X(data.fx(nowT)) }
                val xs = FloatArray(data.ts.size) { X(data.fx(data.ts[it])) }
                val sub = if (sp.step >= 3600L) 6 else 1
                val lines = data.vals.mapIndexed { k, v ->
                    if (sp.series[k].look == Look.RAIN_BARS || sp.series[k].look == Look.AQI_BARS) null
                    else smoothRuns(xs, FloatArray(v.size) { if (v[it].isNaN()) Float.NaN else v[it] }, sub)
                }
                val paths = lines.mapIndexed { k, runs ->
                    runs?.map { (px, py) -> Path().apply { moveTo(px[0], Y(py[0])); for (q in 1 until px.size) lineTo(px[q], Y(py[q])) } }
                }
                val fill = lines.getOrNull(0)?.map { (px, py) ->
                    Path().apply { moveTo(px[0], y1); for (q in px.indices) lineTo(px[q], Y(py[q])); lineTo(px.last(), y1); close() }
                }
                val hiColour = heat(if (fahrenheit) (hi - 32f) * 5f / 9f else hi)
                val tint = tintOf(sp.series[0].look, hiColour)
                val fillBrush = Brush.verticalGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.02f)), y0, y1)
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                val prayerDash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
                val rise = sd.rise; val set = sd.set
                val stroke = 2.75.dp.toPx(); val thin = 1.5.dp.toPx()
                fun DrawScope.series(alpha: Float) {
                    data.vals.forEachIndexed { k, v ->
                        val s = sp.series[k]
                        if (s.look == Look.RAIN_BARS || s.look == Look.AQI_BARS) {
                            val n = data.ts.size - 1; val bw = w / n * 0.58f
                            for (j in 0 until n) {
                                val x = v[j]; if (x.isNaN()) continue
                                val cx = X(data.fx(data.ts[j] + sp.step / 2)); val top = Y(x)
                                drawRoundRect(Color(0x12FFFFFF), Offset(cx - bw / 2, y0), Size(bw, hh), CornerRadius(bw / 2), alpha = alpha)
                                val col = if (s.look == Look.AQI_BARS) aqiColor(x) else if (x >= 40f) RainBlue else RainBlue.copy(alpha = 0.55f)
                                if (y1 - top >= 1f) drawRoundRect(col, Offset(cx - bw / 2, top), Size(bw, y1 - top), CornerRadius(minOf(bw / 2, (y1 - top) / 2)), alpha = alpha)
                            }
                            return@forEachIndexed
                        }
                        if (k == 0) fill?.forEach { drawPath(it, fillBrush, alpha = alpha) }
                        val ps = paths[k] ?: return@forEachIndexed
                        if (s.dashed) { ps.forEach { drawPath(it, Color(0x8CFFFFFF), alpha = alpha, style = Stroke(thin, cap = StrokeCap.Round, pathEffect = dash)) }; return@forEachIndexed }
                        if (!varies(s.look)) { ps.forEach { drawPath(it, colourOf(s.look, 0f, fahrenheit), alpha = alpha, style = Stroke(stroke, cap = StrokeCap.Round)) }; return@forEachIndexed }
                        // (A colour that follows the value: short plain-coloured pieces, never a gradient brush on a
                        // stroke, which an Android emulator's graphics did not survive: CLAUDE.md.)
                        lines[k]?.forEach { (px, py) ->
                            for (q in 1 until px.size) {
                                val c = colourOf(s.look, (py[q - 1] + py[q]) / 2f, fahrenheit)
                                drawLine(c, Offset(px[q - 1], Y(py[q - 1])), Offset(px[q], Y(py[q])), stroke, StrokeCap.Round, alpha = alpha)
                            }
                        }
                    }
                }
                onDrawBehind {
                    // Night, shaded.
                    if (rise != null && set != null) listOf(0f to data.fx(rise), data.fx(set) to 1f).forEach { (a, b) ->
                        if (b > a) drawRect(Color(0x2E000A1E), Offset(X(a), y0), Size(X(b) - X(a), hh))
                    }
                    // The scale's lines and the hours.
                    data.ticks.forEach { v -> drawLine(Color(0x1CFFFFFF), Offset(0f, Y(v)), Offset(w, Y(v)), 1f) }
                    drawLine(Color(0x33FFFFFF), Offset(0f, y1), Offset(w, y1), 1f)
                    for (k in 1..3) { val x = X(k / 4f); drawLine(Color(0x14FFFFFF), Offset(x, y0), Offset(x, y1), 1f) }
                    // The prayers, and Shuruq.
                    marks.forEach { m ->
                        val x = X(m.fr)
                        drawLine(if (m.prayer.isPrayer) Color(0x8CF1C878) else Color(0x4DFFFFFF), Offset(x, y0 - 6.dp.toPx()), Offset(x, y1), 1.dp.toPx(), pathEffect = prayerDash)
                    }
                    if (sp.series[0].look == Look.GOLD || sp.series[0].look == Look.SILVER) drawLine(Color(0x73FFFFFF), Offset(0f, Y(0f)), Offset(w, Y(0f)), 1.dp.toPx())
                    // The series: the hours gone dimmed, the rest full.
                    clipRect(right = nowX) { series(0.42f) }
                    clipRect(left = nowX) { series(1f) }
                    events.forEach { e ->
                        if (e.t !in start..end) return@forEach
                        val o = Offset(X(data.fx(e.t)), Y(0f))
                        drawCircle(Ink, 5.dp.toPx(), o); drawCircle(MoonSilver, 3.5.dp.toPx(), o)
                    }
                }
            })
            // Now and the moment read: drawn again as the finger moves (two lines and a few dots).
            Canvas(Modifier.fillMaxSize().mirrorRtl()) {
                val w = size.width; val y0 = topPad.toPx(); val y1 = size.height - botPad.toPx(); val hh = y1 - y0
                fun Y(v: Float) = y1 - hh * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
                if (nowT in start..end) {
                    val x = w * data.fx(nowT)
                    drawLine(Color(0xD9FFFFFF), Offset(x, y0 - 2.dp.toPx()), Offset(x, y1), 1.25.dp.toPx())
                    val v = sp.series[0].v(nowT)
                    if (!sp.bars && !v.isNaN() && sp.covered(nowT)) {
                        drawCircle(Color.White.copy(alpha = 0.22f), 10.dp.toPx(), Offset(x, Y(v)))
                        drawCircle(Ink, 6.dp.toPx(), Offset(x, Y(v))); drawCircle(Color.White, 4.5.dp.toPx(), Offset(x, Y(v)))
                    }
                }
                if (sel != null) {
                    val x = w * sel; val t = start + (sel * (end - start)).toLong()
                    drawLine(Cream, Offset(x, y0 - 2.dp.toPx()), Offset(x, y1 + 2.dp.toPx()), 1.5.dp.toPx())
                    sp.series.forEachIndexed { k, s ->
                        val v = s.v(t); if (v.isNaN() || !sp.covered(t)) return@forEachIndexed
                        if (sp.bars) { if (k == 0) drawCircle(Cream, 4.dp.toPx(), Offset(x, Y(v))); return@forEachIndexed }
                        if (k == 0) { drawCircle(Cream, 7.dp.toPx(), Offset(x, Y(v))); drawCircle(Ink, 3.dp.toPx(), Offset(x, Y(v))) }
                        else { drawCircle(Ink, 4.dp.toPx(), Offset(x, Y(v))); drawCircle(Color(0xCCFFFFFF), 2.5.dp.toPx(), Offset(x, Y(v))) }
                    }
                }
            }
            // The weather each three hours, over the chart (Apple's conditions chart).
            if (signs) for (k in 0 until 8) {
                val t = start + 5400L + k * 10800L
                if (t > end) break
                Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = xDp(data.fx(t)) - 12.dp, y = namesH + 2.dp)) {
                    WeatherSign(r.kindAt(Instant.ofEpochSecond(t)), r.isNight(Instant.ofEpochSecond(t)), 24.dp)
                }
            }
            // The prayers' names (and Shuruq's) over their lines, always: a finger on the chart no longer hides them.
            marks.forEach { m ->
                Text(m.text, style = NameStyle, color = if (m.prayer.isPrayer) Gold else ShuruqName, maxLines = 1, softWrap = false,
                    modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = m.left, y = nameRow * m.row).width(m.width))
            }
            // The hours under the chart; while a finger reads it, the moment's time in their place, under its line.
            if (sel == null) listOf(6, 12, 18).forEach { hr ->
                val t = start + hr * 3600L
                Text(hourLabel(units, Instant.ofEpochSecond(t), r), style = TextStyle(fontSize = 11.sp * axis, lineHeight = 13.sp * axis).merge(Tabular), color = Label, maxLines = 1, textAlign = TextAlign.Center,
                    modifier = Modifier.align(AbsoluteAlignment.BottomLeft).absoluteOffset(x = xDp(data.fx(t)) - 32.dp).width(64.dp))
            } else {
                val t = start + (sel * (end - start)).toLong()
                Text(units.time(Instant.ofEpochSecond(t), zone), style = TextStyle(fontSize = 11.5.sp * axis, lineHeight = 13.sp * axis, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Ink, maxLines = 1, textAlign = TextAlign.Center,
                    modifier = Modifier.align(AbsoluteAlignment.BottomLeft).absoluteOffset(x = (xDp(sel) - 36.dp).coerceIn(0.dp, wDp - 72.dp), y = 1.dp).width(72.dp)
                        .clip(CircleShape).background(Cream).padding(vertical = 3.dp))
            }
        }
        // The scale, on the end side (Apple's).
        Box(Modifier.width(gutter).fillMaxHeight()) {
            val plotDp = height - topPad - botPad
            data.ticks.forEach { v ->
                val y = topPad + plotDp * (1f - ((v - lo) / (hi - lo)).coerceIn(0f, 1f)) - 7.dp
                // (0.36 emulator check) Held left to right (ltrFigure): in Arabic "-25°" read "25°-".
                // (A share, as the cloud's or the air's, reads "75%": a bare 75 was read as degrees.)
                Text(com.noor.app.util.ltrFigure(sp.num(v)) + (if (sp.unit == "%") sp.pctSign else ""), style = TextStyle(fontSize = 10.5.sp * axis, lineHeight = 13.sp * axis).merge(Tabular), color = Label.copy(alpha = 0.75f), maxLines = 1, textAlign = TextAlign.Center,
                    modifier = Modifier.absoluteOffset(y = y).fillMaxWidth())
            }
        }
    }
    }
}

/**
 * (10 December 2026) The prayers' names (and Shuruq's) in a band of their own over a chart that is not a [DayChart] (the
 * clouds' layers), placed as the day chart's are. [from]..[to]: the chart's span, epoch seconds.
 */
@Composable
internal fun PrayerNames(prayers: List<Pair<com.noor.prayer.Prayer, Instant>>, day: LocalDate, from: Long, to: Long, f: com.noor.app.util.Formatter) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shown = prayers.filter { it.second.epochSecond in from..to }
    if (shown.isEmpty()) return
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    val nameRow = nameRowFor(density)
    val labels = shown.map { (p, _) -> f.prayerNameShort(p, day) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth
        val marks = remember(labels, shown, w, rtl, density) {
            with(density) {
                val wPx = w.toPx(); fun fr(t: Instant) = ((t.epochSecond - from).toFloat() / (to - from)).coerceIn(0f, 1f)
                val widths = FloatArray(labels.size) { measurer.measure(labels[it], NameStyle, maxLines = 1).size.width.toFloat() }
                val centres = FloatArray(shown.size) { k -> fr(shown[k].second).let { x -> wPx * (if (rtl) 1f - x else x) } }
                val placed = staggerNames(centres, widths, wPx, 5.dp.toPx())
                shown.indices.map { k -> NameMark(shown[k].first, fr(shown[k].second), placed[k].first, placed[k].second.toDp(), widths[k].toDp() + 1.dp, labels[k]) }
            }
        }
        val rows = maxOf(1, (marks.maxOfOrNull { it.row } ?: 0) + 1)
        Box(Modifier.fillMaxWidth().height(nameRow * rows + 2.dp)) {
            marks.forEach { m ->
                Text(m.text, style = NameStyle, color = if (m.prayer.isPrayer) Gold else ShuruqName, maxLines = 1, softWrap = false,
                    modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = m.left, y = nameRow * m.row).width(m.width))
            }
        }
    }
}

/** "6 AM" (12-hour clock) or "06:00" (24-hour): an hour under a chart. */
internal fun hourLabel(units: WxUnits, t: Instant, r: WeatherReading): String =
    units.time(t, r.zone).let { s -> if (' ' in s) s.substringBefore(':') + " " + s.substringAfterLast(' ') else s }
