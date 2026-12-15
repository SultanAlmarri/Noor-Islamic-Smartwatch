package com.noor.app.ui.weather

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
import com.noor.app.weather.Confidence
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * (0.36, plan 036 places) How sure the forecast is, from ECMWF's 51-run ensemble (com.noor.app.weather.Confidence), for
 * the place whose weather is on show: provided around that place's cards (PlacesPager), read by the hours' line (a
 * faint band), the days (a faint halo round each day's range and, where it matters, a short line) and the temperature
 * and rain pages (one card saying it plainly). Null: nothing is shown, exactly as before.
 */
val LocalWxConfidence = compositionLocalOf<Confidence?> { null }

/** The confidence for [r]'s place, if it is there and not too old. */
@Composable
internal fun confidenceFor(r: WeatherReading): Confidence? = LocalWxConfidence.current?.takeIf { !it.stale(r.now) && it.zone == r.zone }

/**
 * The hours' band: for each column, how far below and above the forecast most runs put the temperature (°C), or null
 * where the ensemble does not reach; null when there is no ensemble.
 */
@Composable
internal fun hoursBand(r: WeatherReading, cols: List<WeatherReading.Column>): List<Pair<Float, Float>?>? {
    val c = confidenceFor(r) ?: return null
    return remember(c, cols) { cols.map { c.spreadAt(it.at.epochSecond) } }.takeIf { b -> b.any { it != null } }
}

/**
 * Draws the hours' band behind the temperature line, centred on the line's own points (the hours' Canvas: columns [colW]
 * apart, the line between [y0] and [y0] + [hh] for [lo] to [hi]). Its height uses the line's scale, but at least 3 °C
 * to the line's height, so a nearly flat day does not blow a half-degree into a wall.
 */
internal fun DrawScope.confidenceBand(band: List<Pair<Float, Float>?>?, temps: List<Float>, colW: Float, y0: Float, hh: Float, lo: Float, hi: Float) {
    if (band == null) return
    val span = maxOf(hi - lo, 3f)
    fun y(i: Int) = y0 + hh * (1f - if (hi - lo < 0.5f) 0.5f else (temps[i] - lo) / (hi - lo))
    val top = y0 - 14.dp.toPx(); val bottom = y0 + hh + 14.dp.toPx()
    // Each unbroken run of columns with a band is one soft shape.
    var i = 0
    while (i < temps.size) {
        if (band.getOrNull(i) == null || temps[i].isNaN()) { i++; continue }
        var j = i
        while (j + 1 < temps.size && band.getOrNull(j + 1) != null && !temps[j + 1].isNaN()) j++
        if (j > i) {
            val p = Path()
            for (k in i..j) {
                val x = colW * k + colW / 2; val yy = (y(k) - hh * band[k]!!.second / span).coerceIn(top, bottom)
                if (k == i) p.moveTo(x, yy) else p.lineTo(x, yy)
            }
            for (k in j downTo i) {
                val x = colW * k + colW / 2; val yy = (y(k) - hh * band[k]!!.first / span).coerceIn(top, bottom)
                p.lineTo(x, yy)
            }
            p.close()
            drawPath(p, Color.White.copy(alpha = 0.11f))
        }
        i = j + 1
    }
}

/** The day [date]'s confidence for [r]'s place, or null. */
@Composable
internal fun confidenceDay(r: WeatherReading, date: LocalDate): Confidence.Day? = confidenceFor(r)?.day(date)

/**
 * The days' halo: a faint widening of the day's range bar to where most runs put the low and the high (drawn under the
 * bar, on the days card's shared scale: [lo] at 0, [span] degrees across).
 */
internal fun DrawScope.confidenceHalo(d: Confidence.Day?, low: Float, high: Float, lo: Float, span: Float) {
    if (d == null || low.isNaN() || high.isNaN()) return
    val w = size.width
    val a = (w * ((low + d.lowBelow) - lo) / span).coerceIn(0f, w); val b = (w * ((high + d.highAbove) - lo) / span).coerceIn(0f, w)
    if (a.isNaN() || b.isNaN() || b - a < 1f) return
    drawLine(Color.White.copy(alpha = 0.16f), Offset(a, size.height / 2), Offset(b, size.height / 2), size.height, StrokeCap.Round)
}

/**
 * Under a day of the days card, only where it matters: "Uncertain: 40% of forecasts bring rain", "Models agree: rain",
 * "Models agree: dry", or "Uncertain: high between 22° and 28°". Nothing otherwise.
 */
@Composable
internal fun ConfidenceLine(r: WeatherReading, units: WxUnits, date: LocalDate, modifier: Modifier = Modifier) {
    val d = confidenceDay(r, date) ?: return
    val j = r.fc.daily.indexOf(date)
    if (j < 0 || date < r.today) return
    val text = sayText(d.say(r.fc.daily.rainChance[j]), r.fc.daily.high[j], units) ?: return
    Text(text, style = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp).merge(Tabular), color = Label, maxLines = 2,
        modifier = modifier.offset(y = (-7).dp).padding(bottom = 4.dp))
}

@Composable
private fun sayText(s: Confidence.Say?, high: Float, units: WxUnits): String? = when (s) {
    null -> null
    Confidence.Say.AgreeRain -> stringResource(R.string.wx_cf_agree_rain)
    Confidence.Say.AgreeDry -> stringResource(R.string.wx_cf_agree_dry)
    is Confidence.Say.UnsureRain -> stringResource(R.string.wx_cf_unsure_rain, units.f.percent(s.percent))
    is Confidence.Say.UnsureHigh -> if (high.isNaN()) null else stringResource(R.string.wx_cf_unsure_high, units.temp(high + s.below), units.temp(high + s.above))
}

/**
 * On the temperature and rain pages, for the day shown: how many of the runs bring rain, where most of them put the
 * high, and one plain sentence on what this is.
 */
@Composable
internal fun ConfidenceCard(rain: Boolean, day: LocalDate, r: WeatherReading, units: WxUnits) {
    val d = confidenceDay(r, day) ?: return
    val f = units.f; val j = r.fc.daily.indexOf(day)
    val high = r.fc.daily.high.getOrElse(j) { Float.NaN }
    DetailCard {
        CardLabel(stringResource(R.string.wx_cf_title), Glyph.GAUGE)
        Spacer(Modifier.height(8.dp))
        Column {
            val lines = buildList {
                // (Polish hunt, 16 December 2026, seen on the emulator) "0 of 51 forecasts bring at least a millimetre of
                // rain", in Arabic "٠ من ٥١ توقعًا…", whose Arabic zero read as a bullet: none and all are said in words.
                if (!d.rainShare.isNaN()) { val wet = (d.rainShare * d.members).roundToInt(); val n = f.number(d.members)
                    add(when (wet) { 0 -> stringResource(R.string.wx_cf_rain_none, n); d.members -> stringResource(R.string.wx_cf_rain_all, n)
                        else -> stringResource(R.string.wx_cf_rain_of, f.number(wet), n) }) }
                // (10 December 2026, found on the emulator: "between 24° and 24°" when the runs agree to the degree.)
                if (!high.isNaN() && !d.highBelow.isNaN()) { val lo = units.temp(high + d.highBelow); val hi = units.temp(high + d.highAbove)
                    add(if (lo == hi) stringResource(R.string.wx_cf_high_same, lo) else stringResource(R.string.wx_cf_high_between, lo, hi)) }
            }.let { if (rain) it else it.reversed() }
            lines.forEachIndexed { k, s ->
                Text(s, style = TextStyle(fontSize = if (k == 0) 17.sp else 15.sp, lineHeight = 22.sp, fontWeight = if (k == 0) FontWeight.Medium else FontWeight.Normal).merge(Tabular), color = Value)
            }
            sayText(d.say(r.fc.daily.rainChance.getOrElse(j) { Float.NaN }), high, units)?.let {
                Text(it, style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Color(0xFFF1E1B8), modifier = Modifier.padding(top = 4.dp))
            }
            Text(stringResource(R.string.wx_cf_about, f.number(d.members)), style = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp), color = Label, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
