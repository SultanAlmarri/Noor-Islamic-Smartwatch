package com.noor.app.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.SunPath
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * (Round 10) What a card opens: a page of its own, as Apple's and Samsung's details open (the owner, 9 December: "making
 * every tab clickable … and showing a lot more info"). Each is the day as a chart (the night shaded, the prayers as gold
 * lines, now as a white line, a finger read anywhere along it), the day's highest, lowest and average, the coming days,
 * and what the measure means.
 */
internal enum class Detail(val glyph: Glyph, val title: Int, val about: Int) {
    TEMP(Glyph.THERMO, R.string.wx_layer_temp, R.string.wx_about_temp),
    UV(Glyph.SUN, R.string.wx_uv, R.string.wx_about_uv),
    WIND(Glyph.WIND, R.string.wx_wind, R.string.wx_about_wind),
    FEELS(Glyph.THERMO, R.string.wx_feels_title, R.string.wx_about_feels),
    HUMIDITY(Glyph.DROP, R.string.wx_humidity, R.string.wx_about_humidity),
    RAIN(Glyph.RAIN, R.string.wx_layer_rain, R.string.wx_about_rain),
    SUNSHINE(Glyph.SUNSHINE, R.string.wx_sunshine, R.string.wx_about_sunshine),
    VISIBILITY(Glyph.EYE, R.string.wx_visibility, R.string.wx_about_visibility),
    PRESSURE(Glyph.GAUGE, R.string.wx_pressure, R.string.wx_about_pressure),
    AIR(Glyph.AIR, R.string.wx_air, R.string.wx_about_air),
    SUN(Glyph.SUN, R.string.wx_sun_title, R.string.wx_about_sun),
}

/** A page open on [detail], at [day]. */
internal data class Opened(val detail: Detail, val day: LocalDate)

private enum class Look { HEAT, UV, WHITE, CYAN, SOFT, GOLD, RAIN_BARS, AQI_BARS }

private class Ser(val v: (Long) -> Float, val look: Look, val dashed: Boolean = false, val name: String? = null)

/** How a measure is drawn and written: its series (the first is the measure), its scale and its words. */
private class Spec(
    val series: List<Ser>, val fmt: (Float) -> String, val covered: (Long) -> Boolean,
    val lo: Float? = null, val hi: ((Float) -> Float)? = null, val minSpan: Float = 1f,
)

private fun covers(h: com.noor.app.weather.Forecast.Hourly, t: Long) = h.size > 0 && t >= h.time[0] && t <= h.time[h.size - 1]

@Composable
private fun specOf(d: Detail, r: WeatherReading, units: WxUnits, point: GeoPoint): Spec {
    val h = r.fc.hourly; val f = units.f; val air = r.fc.air
    val hourly: (Long) -> Boolean = { covers(h, it) }
    fun tU(c: Float) = if (units.fahrenheit) c * 9f / 5f + 32f else c
    fun sU(k: Float) = if (units.fahrenheit) k * 0.621371f else k
    fun deg(v: Float) = if (v.isNaN()) "–" else f.number(v.roundToInt()) + "°"
    val kmh = stringResource(speedUnit(units))
    val before = stringResource(R.string.wx_d_before)
    val gusts = stringResource(R.string.wx_gusts)
    val distUnit = stringResource(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km)
    val hpa = stringResource(R.string.wx_hpa_short)
    return when (d) {
        Detail.TEMP -> Spec(listOf(Ser({ tU(h.at(h.temperature, it)) }, Look.HEAT),
            Ser({ if (covers(h, it - 86400)) tU(h.at(h.temperature, it - 86400)) else Float.NaN }, Look.SOFT, dashed = true, name = before)), ::deg, hourly, minSpan = 4f)
        Detail.FEELS -> Spec(listOf(Ser({ tU(h.at(h.feelsLike, it)) }, Look.HEAT), Ser({ tU(h.at(h.temperature, it)) }, Look.SOFT, dashed = true)), ::deg, hourly, minSpan = 4f)
        Detail.UV -> Spec(listOf(Ser({ h.at(h.uv, it) }, Look.UV)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) }, hourly, lo = 0f, hi = { maxOf(8f, it + 1f) })
        Detail.WIND -> Spec(listOf(Ser({ sU(h.at(h.wind, it)) }, Look.WHITE), Ser({ sU(h.at(h.gusts, it)) }, Look.SOFT, dashed = true, name = gusts)),
            { if (it.isNaN()) "–" else f.number(it.roundToInt()) + " " + kmh }, hourly, lo = 0f, minSpan = 10f)
        Detail.HUMIDITY -> Spec(listOf(Ser({ h.at(h.humidity, it) }, Look.CYAN)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) + "%" }, hourly, lo = 0f, hi = { 100f })
        Detail.RAIN -> Spec(listOf(Ser({ h.rainChance.getOrElse(h.hourOf(it)) { Float.NaN } }, Look.RAIN_BARS)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) + "%" }, hourly, lo = 0f, hi = { 100f })
        Detail.SUNSHINE -> Spec(listOf(Ser({ h.at(h.cloud, it) }, Look.SOFT)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) + "%" }, hourly, lo = 0f, hi = { 100f })
        Detail.VISIBILITY -> Spec(listOf(Ser({ h.at(h.visibility, it) / 1000f * (if (units.fahrenheit) 0.621371f else 1f) }, Look.WHITE)),
            { if (it.isNaN()) "–" else f.digits(String.format(java.util.Locale.ROOT, if (it < 10) "%.1f" else "%.0f", it)) + " " + distUnit }, hourly, lo = 0f, hi = { maxOf(it, 20f) })
        Detail.PRESSURE -> Spec(listOf(Ser({ h.at(h.pressure, it) }, Look.WHITE)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) + " " + hpa }, hourly, minSpan = 6f)
        Detail.AIR -> Spec(listOf(Ser({ air?.at(air.usAqi, it) ?: Float.NaN }, Look.AQI_BARS)), { if (it.isNaN()) "–" else f.number(it.roundToInt()) },
            { air != null && air.time.isNotEmpty() && it >= air.time[0] && it <= air.time[air.time.size - 1] }, lo = 0f, hi = { maxOf(150f, it * 1.1f) })
        Detail.SUN -> Spec(listOf(Ser({ SunPath.elevation(Instant.ofEpochSecond(it), point).toFloat() }, Look.GOLD)), ::deg, { true }, minSpan = 20f)
    }
}

/** (Round 11) What a page's large number is. */
private fun measureOf(d: Detail): Int = when (d) {
    Detail.TEMP -> R.string.wx_m_temp; Detail.FEELS -> R.string.wx_m_feels; Detail.UV -> R.string.wx_m_uv; Detail.WIND -> R.string.wx_m_wind
    Detail.HUMIDITY -> R.string.wx_m_humidity; Detail.RAIN -> R.string.wx_m_rain; Detail.SUNSHINE -> R.string.wx_m_cloud
    Detail.VISIBILITY -> R.string.wx_m_visibility; Detail.PRESSURE -> R.string.wx_m_pressure; Detail.AIR -> R.string.wx_m_air; Detail.SUN -> R.string.wx_m_sun
}

/** (Round 11) What a page's chart shows (and its dashed line). */
private fun chartOf(d: Detail): Int = when (d) {
    Detail.TEMP -> R.string.wx_c_temp; Detail.FEELS -> R.string.wx_c_feels; Detail.UV -> R.string.wx_c_uv; Detail.WIND -> R.string.wx_c_wind
    Detail.HUMIDITY -> R.string.wx_c_humidity; Detail.RAIN -> R.string.wx_c_rain; Detail.SUNSHINE -> R.string.wx_c_cloud
    Detail.VISIBILITY -> R.string.wx_c_visibility; Detail.PRESSURE -> R.string.wx_c_pressure; Detail.AIR -> R.string.wx_c_air; Detail.SUN -> R.string.wx_c_sun
}

/** The page itself: a sheet over the weather, the sky still showing above it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailSheet(open: Opened, r: WeatherReading, units: WxUnits, point: GeoPoint, qibla: Double, onDay: (LocalDate) -> Unit, onClose: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mood = weatherMood(r, r.now)
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = state, containerColor = mood[2], contentColor = Value, scrimColor = Color(0x4D000000),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null, tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).background(Brush.verticalGradient(listOf(mood[1], mood[2], mood[3])))) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(open.detail.glyph, 20.dp, Value)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(open.detail.title), style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold), color = Value, modifier = Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x26FFFFFF)).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(14.dp)) {
                        drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DetailBody(open, r, units, point, qibla, onDay)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DetailBody(open: Opened, r: WeatherReading, units: WxUnits, point: GeoPoint, qibla: Double, onDay: (LocalDate) -> Unit) {
    val d = open.detail; val day = open.day; val f = units.f; val zone = r.zone; val dl = r.fc.daily
    val sp = specOf(d, r, units, point)
    val start = day.atStartOfDay(zone).toEpochSecond(); val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val hours = (0 until ((end - start) / 3600).toInt()).map { start + it * 3600L }
    val covered = hours.count { sp.covered(it) } >= 20
    val j0 = maxOf(0, r.todayIndex)
    val days = (j0 until minOf(dl.size, j0 + 10)).map { dl.date[it] }
    val chipDays = days.filter { dd -> d == Detail.SUN || hasDaily(d) || (0..23).count { sp.covered(dd.atStartOfDay(zone).toEpochSecond() + it * 3600L) } >= 20 }

    // The days to choose from.
    if (chipDays.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chipDays.forEach { dd -> Chip(dayLabel(dd, r, units), dd == day) { onDay(dd) } }
    }

    // Now (or the day's summary for another day).
    val isToday = day == r.today
    Column(Modifier.padding(top = 4.dp, start = 4.dp)) {
        val v0 = if (isToday && sp.covered(r.now.epochSecond)) sp.series[0].v(r.now.epochSecond) else Float.NaN
        // (Round 11) Sunshine's page opens on the hours of sunshine, as its tile does (79 % "cloud cover" under the name
        // "Sunshine" read as a contradiction of the tile's "10 h"); the cloud is its chart, named as such.
        val js = dl.indexOf(day)
        val sun = if (d == Detail.SUNSHINE && js >= 0) dl.sunshine.getOrElse(js) { Float.NaN } else Float.NaN
        if (!sun.isNaN()) {
            val light = dl.daylight.getOrElse(js) { Float.NaN }
            Text(stringResource(R.string.wx_hm, f.number((sun / 3600).toInt()), f.number(((sun % 3600) / 60).toInt())),
                style = TextStyle(fontFamily = Plex, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
            Text(stringResource(R.string.wx_m_sunshine) + (if (light.isNaN()) "" else " · " + stringResource(R.string.wx_m_sun_of,
                stringResource(R.string.wx_hm, f.number((light / 3600).toInt()), f.number(((light % 3600) / 60).toInt())))),
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Label)
        } else if (!v0.isNaN()) {
            Text(sp.fmt(v0), style = TextStyle(fontFamily = Plex, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
            // (Round 11, the owner: "it's not clear that I'm looking at the number for clouds") What the number is, first.
            Text(stringResource(measureOf(d)) + " · " + nowWord(d, r, units) + " · " + stringResource(R.string.wx_now), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Label)
        } else {
            val j = dl.indexOf(day)
            if (j >= 0) Text(kindWord(WeatherReading.codeKind(dl.code[j]), false) + " · " + units.temp(dl.high[j]) + " / " + units.temp(dl.low[j]),
                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
        }
    }

    // (A dry day draws no chart of empty bars, which read as a barcode: the next chance of rain, or how long it stays dry.)
    val dry = d == Detail.RAIN && hours.filter { sp.covered(it) }.all { sp.series[0].v(it).let { v -> v.isNaN() || v < 10f } }
    if (dry) Card(padding = 16.dp) {
        val j1 = dl.indexOf(day)
        val next = if (j1 < 0) -1 else ((j1 + 1) until dl.size).firstOrNull { dl.rainChance[it] >= 20f } ?: -1
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.DROP, 20.dp, RainBlue)
            Spacer(Modifier.width(12.dp))
            Text(if (next >= 0) stringResource(R.string.wx_rain_next_day, dl.date[next].dayOfWeek.getDisplayName(DayStyle.FULL, f.locale), f.number(dl.rainChance[next].roundToInt()) + "%")
                else stringResource(R.string.wx_rain_dry_days, f.number(maxOf(0, dl.size - 1 - maxOf(j1, 0)))),
                style = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
        }
    }
    if (covered && !dry) {
        var sel by remember(open) { mutableStateOf<Float?>(null) }
        Card(padding = 14.dp) {
            // (Round 11) What the chart shows, and what its dashed line is.
            Text(stringResource(chartOf(d)), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Value)
            Spacer(Modifier.height(2.dp))
            val readout = sel?.let { fr ->
                val t = start + (fr * (end - start)).toLong()
                units.time(Instant.ofEpochSecond(t), zone) + " · " + sp.series.mapNotNull { s ->
                    val v = s.v(t); if (v.isNaN() || !sp.covered(t)) null else (s.name?.let { "$it " } ?: "") + sp.fmt(v)
                }.joinToString(" · ")
            }
            Text(readout ?: stringResource(R.string.wx_d_slide), style = TextStyle(fontSize = 14.sp, fontWeight = if (readout != null) FontWeight.SemiBold else FontWeight.Normal).merge(Tabular),
                color = if (readout != null) Value else Label, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            DayChart(sp, day, r, units, sel) { sel = it }
        }
        Stats(d, sp, day, r, units, hours)
    }
    Extra(d, day, r, units, qibla)
    if (d == Detail.VISIBILITY) FogDetail(r, units, point, day)   // (0.36 fog: FogViews.kt)
    if (d == Detail.TEMP || d == Detail.RAIN) ConfidenceCard(d == Detail.RAIN, day, r, units)   // (Plan 036 places) ConfidenceUi.kt
    Week(d, sp, day, days, r, units, point, onDay)
    Card(padding = 16.dp) {
        CardLabel(stringResource(R.string.wx_d_about))
        Text(stringResource(d.about), style = TextStyle(fontSize = 14.5.sp, lineHeight = 21.sp), color = Value, modifier = Modifier.padding(top = 6.dp))
    }
}

private fun hasDaily(d: Detail) = d == Detail.TEMP || d == Detail.UV || d == Detail.WIND || d == Detail.RAIN || d == Detail.SUNSHINE

@Composable
private fun dayLabel(dd: LocalDate, r: WeatherReading, units: WxUnits): String = when (dd) {
    r.today -> stringResource(R.string.wx_today)
    r.today.plusDays(1) -> stringResource(R.string.wx_ins_tomorrow)
    else -> dd.dayOfWeek.getDisplayName(DayStyle.SHORT, units.f.locale)
}

/** The measure now, in a word. */
@Composable
private fun nowWord(d: Detail, r: WeatherReading, units: WxUnits): String = when (d) {
    Detail.TEMP -> kindWord(r.kindNow, r.isNight(r.now))
    Detail.FEELS -> stringResource(R.string.wx_feels_actual, units.temp(r.temperature))
    Detail.UV -> stringResource(UV_WORDS[uvBand(r.uv)])
    Detail.WIND -> stringResource(BFT[beaufort(r.wind)]) + " · " + stringResource(R.string.wx_wind_from, compassWord(r.windFrom))
    Detail.HUMIDITY -> stringResource(R.string.wx_dew, units.temp(r.dewPoint))
    Detail.RAIN -> r.nextRain?.let { stringResource(R.string.wx_rain_from, units.time(it, r.zone)) } ?: stringResource(R.string.wx_rain_none)
    Detail.SUNSHINE -> stringResource(R.string.wx_clouds)
    Detail.VISIBILITY -> if (r.dustNow >= WeatherReading.DUSTY) stringResource(R.string.wx_vis_dust) else stringResource(listOf(R.string.wx_vis_0, R.string.wx_vis_1, R.string.wx_vis_2, R.string.wx_vis_3)[
        r.visibilityKm.let { v -> if (v.isNaN() || v >= 10f) 0 else if (v >= 4f) 2 else 3 }])
    Detail.PRESSURE -> stringResource(r.pressureTrend.let { t -> if (t.isNaN() || abs(t) < 0.6f) R.string.wx_steady else if (t > 0) R.string.wx_rising else R.string.wx_falling })
    Detail.AIR -> aqiBand(r.aqi).let { if (it < 0) "–" else stringResource(AQI_WORDS[it]) }
    Detail.SUN -> stringResource(R.string.wx_d_sun_height)
}

/** The day as a chart: night shaded, prayers as gold lines named above, now as a white line; a finger reads any moment. */
@Composable
private fun DayChart(sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits, sel: Float?, onSel: (Float?) -> Unit) {
    val zone = r.zone; val f = units.f
    val start = day.atStartOfDay(zone).toEpochSecond(); val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val n = ((end - start) / 3600).toInt()
    // (The Sun's height is smooth: drawn every quarter hour, not from the hours, which bent it into steps.)
    val step = if (sp.series[0].look == Look.GOLD) 900L else 3600L
    val ts = (0..((end - start) / step).toInt()).map { start + it * step }
    val vals = remember(sp, day, r) { sp.series.map { s -> ts.map { t -> if (sp.covered(t)) s.v(t) else Float.NaN } } }
    val all = vals.flatten().filter { !it.isNaN() }
    var lo = sp.lo ?: (all.minOrNull() ?: 0f)
    var hi = sp.hi?.invoke(all.maxOrNull() ?: 0f) ?: (all.maxOrNull() ?: 1f)
    if (hi - lo < sp.minSpan) { if (sp.lo == null) { val m = (hi + lo) / 2; lo = m - sp.minSpan / 2 }; hi = lo + sp.minSpan }
    if (sp.lo == null) lo -= (hi - lo) * 0.1f
    if (sp.hi == null) hi += (hi - lo) * 0.1f
    val sd = r.sunDay(day)
    val rise = sd.rise; val set = sd.set
    val prayers = sd.prayers
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val nowT = r.now.epochSecond
    fun fx(t: Long) = ((t - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    val heatLo = heat(if (units.fahrenheit) (lo - 32f) * 5f / 9f else lo); val heatHi = heat(if (units.fahrenheit) (hi - 32f) * 5f / 9f else hi)
    BoxWithConstraints(Modifier.fillMaxWidth().height(216.dp)) {
        val wDp = maxWidth; val topPad = 30.dp; val botPad = 20.dp
        fun xDp(fr: Float) = wDp * (if (rtl) 1f - fr else fr)
        Canvas(Modifier.fillMaxSize().pointerInput(start, rtl) {
            fun frac(x: Float) = (x / size.width).let { if (rtl) 1f - it else it }.coerceIn(0f, 1f)
            awaitEachGesture {
                val down = awaitFirstDown(); onSel(frac(down.position.x)); down.consume()
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    onSel(frac(c.position.x)); c.consume()
                }
            }
        }) {
            val w = size.width; val y0 = topPad.toPx(); val y1 = size.height - botPad.toPx(); val hh = y1 - y0
            fun X(fr: Float) = w * (if (rtl) 1f - fr else fr)
            fun Y(v: Float) = y1 - hh * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
            // The night, shaded.
            if (rise != null && set != null) {
                listOf(0f to fx(rise), fx(set) to 1f).forEach { (a, b) ->
                    if (b > a) { val xa = minOf(X(a), X(b)); drawRect(Color(0x33000A1E), Offset(xa, y0), Size(abs(X(b) - X(a)), hh)) }
                }
            }
            for (k in 0..3) { val y = y0 + hh * k / 3f; drawLine(Color(0x17FFFFFF), Offset(0f, y), Offset(w, y), 1f) }
            for (k in 1..3) { val x = X(k / 4f); drawLine(Color(0x12FFFFFF), Offset(x, y0), Offset(x, y1), 1f) }
            // The prayers.
            prayers.forEach { (_, t) ->
                val x = X(fx(t.epochSecond))
                drawLine(Color(0x99F1C878), Offset(x, y0 - 4.dp.toPx()), Offset(x, y1), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
            }
            // The series.
            vals.forEachIndexed { k, v ->
                val s = sp.series[k]
                if (s.look == Look.RAIN_BARS || s.look == Look.AQI_BARS) {
                    val bw = w / n * 0.62f
                    for (j in 0 until n) {
                        val x = v[j]; if (x.isNaN()) continue
                        val cx = X(fx(ts[j] + 1800)); val top = Y(x)
                        drawRect(Color(0x14FFFFFF), Offset(cx - bw / 2, y0), Size(bw, hh))
                        val col = if (s.look == Look.AQI_BARS) aqiColor(x) else if (x >= 40f) RainBlue else RainBlue.copy(alpha = 0.5f)
                        if (y1 - top >= 1f) drawRect(col, Offset(cx - bw / 2, top), Size(bw, y1 - top))
                    }
                    return@forEachIndexed
                }
                val pts = ts.indices.filter { !v[it].isNaN() }.map { Offset(X(fx(ts[it])), Y(v[it])) }
                if (pts.size < 2) return@forEachIndexed
                val p = Path().apply { moveTo(pts[0].x, pts[0].y); for (q in 1 until pts.size) { val a = pts[q - 1]; val b = pts[q]; val mx = (a.x + b.x) / 2; cubicTo(mx, a.y, mx, b.y, b.x, b.y) } }
                val brush: Brush = when (s.look) {
                    Look.HEAT -> Brush.verticalGradient(listOf(heatHi, heatLo), y0, y1)
                    Look.UV -> Brush.verticalGradient(UV_COLORS.reversed(), Y(11f), Y(0f))
                    Look.CYAN -> Brush.linearGradient(listOf(Color(0xFF7FD3E8), Color(0xFF7FD3E8)))
                    Look.GOLD -> Brush.verticalGradient(listOf(Color(0xFFFFD36A), Color(0xFFFFB23F), Color(0x66FFFFFF)), y0, y1)
                    Look.SOFT -> Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x99FFFFFF)))
                    else -> Brush.linearGradient(listOf(Color.White, Color.White))
                }
                if (k == 0) {
                    val fill = Path().apply { addPath(p); lineTo(pts.last().x, y1); lineTo(pts.first().x, y1); close() }
                    val tint = when (s.look) { Look.HEAT -> heatHi; Look.UV -> Color(0xFFF2D64B); Look.CYAN -> Color(0xFF7FD3E8); Look.GOLD -> Color(0xFFFFCC57); else -> Color.White }
                    drawPath(fill, Brush.verticalGradient(listOf(tint.copy(alpha = 0.34f), tint.copy(alpha = 0f)), y0, y1))
                }
                drawPath(p, brush, style = Stroke(if (s.dashed) 1.5.dp.toPx() else 2.75.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null))
            }
            if (sp.series[0].look == Look.GOLD) drawLine(Color(0x66FFFFFF), Offset(0f, Y(0f)), Offset(w, Y(0f)), 1.dp.toPx())
            // Now.
            if (nowT in start..end) {
                val x = X(fx(nowT)); drawLine(Color(0xCCFFFFFF), Offset(x, y0), Offset(x, y1), 1.dp.toPx())
                val v = sp.series[0].v(nowT); if (!v.isNaN() && sp.covered(nowT) && sp.series[0].look != Look.RAIN_BARS && sp.series[0].look != Look.AQI_BARS) {
                    drawCircle(Color(0xFF1B2B44), 6.dp.toPx(), Offset(x, Y(v))); drawCircle(Color.White, 4.dp.toPx(), Offset(x, Y(v)))
                }
            }
            // The moment read.
            if (sel != null) {
                val x = X(sel); val t = start + (sel * (end - start)).toLong()
                drawLine(Color(0xFFF1E1B8), Offset(x, y0 - 2.dp.toPx()), Offset(x, y1), 1.5.dp.toPx())
                val v = sp.series[0].v(t); if (!v.isNaN() && sp.covered(t)) { drawCircle(Color(0xFFF1E1B8), 6.dp.toPx(), Offset(x, Y(v))); drawCircle(Color(0xFF1B2B44), 2.5.dp.toPx(), Offset(x, Y(v))) }
            }
        }
        // The prayers' names over their lines, in two rows so near ones never overlap.
        prayers.filter { it.first.isPrayer }.forEachIndexed { k, (p, t) ->
            Text(f.prayerNameShort(p, day), style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFF1C878), maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = (xDp(fx(t.epochSecond)) - 28.dp).coerceIn(0.dp, wDp - 56.dp), y = if (k % 2 == 0) 0.dp else 13.dp).width(56.dp))
        }
        // The hours under the chart.
        listOf(6, 12, 18).forEach { hr ->
            val t = Instant.ofEpochSecond(start + hr * 3600L)
            Text(units.time(t, zone), style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp).merge(Tabular), color = Label, maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.align(AbsoluteAlignment.BottomLeft).absoluteOffset(x = xDp(hr / 24f) - 32.dp).width(64.dp))
        }
    }
}

/** The day's highest, lowest and average, or what adds up (the rain, the sunshine, the Sun's day). */
@Composable
private fun Stats(d: Detail, sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits, hours: List<Long>) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly; val dl = r.fc.daily; val j = dl.indexOf(day)
    val atFmt = stringResource(R.string.wx_d_at, "%s")
    fun at(t: Long) = atFmt.replace("%s", units.time(Instant.ofEpochSecond(t), zone))
    val pairs: List<Triple<String, String, String>> = when (d) {
        Detail.RAIN -> {
            val i0 = h.hourOf(hours.first()); val i1 = h.hourOf(hours.last())
            var mm = 0f; for (i in (i0 + 1)..i1) h.rain.getOrNull(i)?.let { if (!it.isNaN()) mm += it }
            val peak = hours.filter { sp.covered(it) }.maxByOrNull { sp.series[0].v(it).let { v -> if (v.isNaN()) -1f else v } }?.takeIf { sp.series[0].v(it) >= 10f }
            listOf(Triple(stringResource(R.string.wx_d_total), stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, mm)), ""),
                Triple(stringResource(R.string.wx_d_peak), peak?.let { sp.fmt(sp.series[0].v(it)) } ?: stringResource(R.string.wx_d_none), peak?.let { at(it) } ?: ""))
        }
        Detail.UV -> {
            val pts = hours.filter { sp.covered(it) }.map { it to sp.series[0].v(it) }.filter { !it.second.isNaN() }
            val mx = pts.maxByOrNull { it.second }
            val strong = pts.filter { it.second >= 3f }
            listOf(Triple(stringResource(R.string.wx_d_high), mx?.let { sp.fmt(it.second) } ?: "–", mx?.let { at(it.first) } ?: ""),
                Triple(stringResource(R.string.wx_d_strong), if (strong.isEmpty()) stringResource(R.string.wx_d_none)
                    else units.time(Instant.ofEpochSecond(strong.first().first - 1800), zone) + " – " + units.time(Instant.ofEpochSecond(strong.last().first + 1800), zone), ""))
        }
        Detail.SUNSHINE -> {
            val sun = dl.sunshine.getOrElse(j) { Float.NaN }; val light = dl.daylight.getOrElse(j) { Float.NaN }
            val hmSun = if (sun.isNaN()) "–" else stringResource(R.string.wx_hm, f.number((sun / 3600).toInt()), f.number(((sun % 3600) / 60).toInt()))
            val hmLight = if (light.isNaN()) "–" else stringResource(R.string.wx_hm, f.number((light / 3600).toInt()), f.number(((light % 3600) / 60).toInt()))
            listOf(Triple(stringResource(R.string.wx_sunshine), hmSun, ""), Triple(stringResource(R.string.wx_daylight, "").trim(), hmLight, ""))
        }
        Detail.SUN -> {
            val sd = r.sunDay(day); val rise0 = sd.rise; val set0 = sd.set
            if (j < 0 || rise0 == null || set0 == null) emptyList() else {
                val rise = rise0; val set = set0
                val noonT = (rise + set) / 2; val el = SunPath.elevation(Instant.ofEpochSecond(noonT), com.noor.prayer.GeoPoint(r.fc.latitude, r.fc.longitude))
                listOf(Triple(stringResource(R.string.wx_sunrise), units.time(Instant.ofEpochSecond(rise), zone), ""),
                    Triple(stringResource(R.string.wx_sunset), units.time(Instant.ofEpochSecond(set), zone), ""),
                    Triple(stringResource(R.string.wx_d_daylen), stringResource(R.string.wx_hm, f.number(((set - rise) / 3600).toInt()), f.number((((set - rise) % 3600) / 60).toInt())),
                        stringResource(R.string.wx_d_noon, units.time(Instant.ofEpochSecond(noonT), zone), f.number(el.roundToInt()))))
            }
        }
        else -> {
            val pts = hours.filter { sp.covered(it) }.map { it to sp.series[0].v(it) }.filter { !it.second.isNaN() }
            if (pts.isEmpty()) emptyList() else {
                val mx = pts.maxBy { it.second }; val mn = pts.minBy { it.second }
                listOf(Triple(stringResource(R.string.wx_d_high), sp.fmt(mx.second), at(mx.first)), Triple(stringResource(R.string.wx_d_low), sp.fmt(mn.second), at(mn.first)),
                    Triple(stringResource(R.string.wx_d_avg), sp.fmt(pts.map { it.second }.average().toFloat()), ""))
            }
        }
    }
    if (pairs.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pairs.forEach { (k, v, s) ->
            Card(Modifier.weight(1f), padding = 12.dp) {
                Text(k, style = TextStyle(fontSize = 12.sp), color = Label, maxLines = 1)
                Text(v, style = TextStyle(fontSize = if (v.length > 10) 15.sp else 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
                if (s.isNotEmpty()) Text(s, style = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp).merge(Tabular), color = Label, maxLines = 2)
            }
        }
    }
}

/** What else the measure has: the wind's compass and gusts, the dew point, the air's particles, the day's forecast. */
@Composable
private fun Extra(d: Detail, day: LocalDate, r: WeatherReading, units: WxUnits, qibla: Double) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily; val j = dl.indexOf(day); val h = r.fc.hourly
    when (d) {
        Detail.TEMP -> if (j >= 0) Card(padding = 14.dp) {
            val mm = dl.rain[j]
            DetailGrid(listOf(
                stringResource(R.string.wx_sunrise) to (r.sunDay(day).rise?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                stringResource(R.string.wx_sunset) to (r.sunDay(day).set?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                stringResource(R.string.wx_uv_max) to (if (dl.uvMax[j].isNaN()) "–" else f.number(dl.uvMax[j].roundToInt())),
                stringResource(R.string.wx_wind_max) to units.speed(dl.windMax[j]) + " " + stringResource(speedUnit(units)),
                stringResource(R.string.wx_rain_chance) to f.number(dl.rainChance[j].let { if (it.isNaN()) 0 else it.roundToInt() }) + "%",
                stringResource(R.string.wx_rain_amount) to stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, mm)),
            ))
        }
        Detail.WIND -> if (day == r.today) Card(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Compass(r.windFrom, qibla, 92.dp)
                Spacer(Modifier.width(16.dp))
                val s = day.atStartOfDay(zone).toEpochSecond()
                val g = (0..23).map { s + it * 3600L }.maxByOrNull { h.at(h.gusts, it).let { v -> if (v.isNaN()) -1f else v } }
                DetailGrid(listOfNotNull(
                    stringResource(R.string.wx_gusts) to units.speed(r.gusts) + " " + stringResource(speedUnit(units)),
                    g?.let { stringResource(R.string.wx_d_gusts_max) + ", " + units.time(Instant.ofEpochSecond(it), zone) to units.speed(h.at(h.gusts, it)) + " " + stringResource(speedUnit(units)) },
                ), Modifier.weight(1f))
            }
        }
        Detail.AIR -> r.fc.air?.let { air ->
            if (day == r.today) Card(padding = 14.dp) {
                val t = r.now.epochSecond
                val ugU = stringResource(R.string.wx_map_unit_ug)
                fun ug(v: Float) = if (v.isNaN()) "–" else f.number(v.roundToInt()) + " " + ugU
                aqiBand(r.aqi).takeIf { it >= 0 }?.let { Text(stringResource(AQI_ADVICE[it]), style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp), color = Value, modifier = Modifier.padding(bottom = 10.dp)) }
                DetailGrid(listOf(stringResource(R.string.wx_d_pm25) to ug(air.at(air.pm25, t)), stringResource(R.string.wx_d_pm10) to ug(air.at(air.pm10, t)),
                    stringResource(R.string.wx_d_dust) to ug(air.at(air.dust, t))))
            }
        }
        else -> {}
    }
}

/** The coming days, each a row: its name, its sign, and the measure as a bar across the week's range. Tapping one opens it. */
@Composable
private fun Week(d: Detail, sp: Spec, day: LocalDate, days: List<LocalDate>, r: WeatherReading, units: WxUnits, point: GeoPoint, onDay: (LocalDate) -> Unit) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily
    class Row_(val date: LocalDate, val lo: Float, val hi: Float, val a: String, val b: String, val c: String = "")
    val rows = days.mapNotNull { dd ->
        val j = dl.indexOf(dd); if (j < 0) return@mapNotNull null
        fun fromHours(): Row_? {
            val s = dd.atStartOfDay(zone).toEpochSecond()
            val v = (0..23).map { s + it * 3600L }.filter { sp.covered(it) }.map { sp.series[0].v(it) }.filter { !it.isNaN() }
            if (v.size < 20) return null
            return Row_(dd, v.min(), v.max(), sp.fmt(v.min()), sp.fmt(v.max()))
        }
        when (d) {
            Detail.TEMP -> Row_(dd, if (dl.low[j].isNaN() || dl.high[j].isNaN()) Float.NaN else units.t(dl.low[j]).toFloat(), units.t(dl.high[j]).toFloat(), units.temp(dl.low[j]), units.temp(dl.high[j]))
            Detail.UV -> Row_(dd, 0f, dl.uvMax[j], "", if (dl.uvMax[j].isNaN()) "–" else f.number(dl.uvMax[j].roundToInt()) + " · " + stringResource(UV_WORDS[uvBand(dl.uvMax[j])]))
            Detail.WIND -> Row_(dd, 0f, dl.windMax[j], "", units.speed(dl.windMax[j]) + " " + stringResource(speedUnit(units)))
            Detail.RAIN -> Row_(dd, 0f, dl.rainChance[j], f.number(dl.rainChance[j].let { if (it.isNaN()) 0 else it.roundToInt() }) + "%",
                stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, dl.rain[j])))
            Detail.SUNSHINE -> Row_(dd, 0f, dl.sunshine[j] / 3600f, "", if (dl.sunshine[j].isNaN()) "–" else stringResource(R.string.wx_sun_hours, f.digits(String.format(java.util.Locale.ROOT, "%.1f", dl.sunshine[j] / 3600f).removeSuffix(".0"))))
            Detail.SUN -> {
                // (Round 12) The Sun's own days (WeatherReading.sunDay), not the clock's.
                val sd = r.sunDay(dd); val sdPrev = r.sunDay(dd.minusDays(1))
                val len = if (sd.rise != null && sd.set != null) sd.set - sd.rise else 0L
                val prev = if (j > 0 && sdPrev.rise != null && sdPrev.set != null) sdPrev.set - sdPrev.rise else null
                val ch = prev?.let { len - it }
                Row_(dd, Float.NaN, Float.NaN, (sd.rise?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–") + "  –  " + (sd.set?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                    stringResource(R.string.wx_hm, f.number((len / 3600).toInt()), f.number(((len % 3600) / 60).toInt())),
                    ch?.let { (if (it >= 0) "+" else "−") + stringResource(R.string.wx_d_sec, f.number(abs(it).toInt())) } ?: "")
            }
            else -> fromHours()
        }
    }
    if (rows.isEmpty()) return
    // (A fixed scale where the measure has one, so a moderate day is not drawn as full as an extreme one.)
    val gLo = when (d) { Detail.UV, Detail.RAIN, Detail.SUNSHINE, Detail.HUMIDITY, Detail.AIR, Detail.WIND -> 0f; else -> rows.mapNotNull { it.lo.takeIf { v -> !v.isNaN() } }.minOrNull() ?: 0f }
    val top = rows.mapNotNull { it.hi.takeIf { v -> !v.isNaN() } }.maxOrNull() ?: 1f
    val gHi = when (d) { Detail.UV -> maxOf(11f, top); Detail.RAIN, Detail.HUMIDITY -> 100f; Detail.SUNSHINE -> maxOf(13f, top); Detail.AIR -> maxOf(150f, top); else -> top }
    Card(padding = 0.dp) {
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) { CardLabel(stringResource(if (d == Detail.SUN) R.string.wx_d_sun_days else R.string.wx_d_next), Glyph.CALENDAR) }
        rows.forEach { row ->
            val j = dl.indexOf(row.date)
            Row(Modifier.fillMaxWidth().height(48.dp).clickable { onDay(row.date) }.background(if (row.date == day) Color(0x1AFFFFFF) else Color.Transparent).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(dayLabel(row.date, r, units), style = TextStyle(fontSize = 15.sp, fontWeight = if (row.date == day) FontWeight.SemiBold else FontWeight.Normal), color = Value, maxLines = 1, modifier = Modifier.width(78.dp))
                WeatherSign(WeatherReading.codeKind(dl.code[j]), false, 26.dp)
                Spacer(Modifier.width(10.dp))
                if (row.lo.isNaN()) {
                    Text(row.a, style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(row.b, style = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 1)
                        if (row.c.isNotEmpty()) Text(row.c, style = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp).merge(Tabular), color = Label, maxLines = 1)
                    }
                } else {
                    if (row.a.isNotEmpty()) Text(row.a, style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
                    Canvas(Modifier.weight(1f).height(6.dp).padding(horizontal = 8.dp).mirrorRtl()) {
                        val w = size.width; val span = (gHi - gLo).coerceAtLeast(1e-3f); val y = size.height / 2
                        drawLine(Color(0x22FFFFFF), Offset(0f, y), Offset(w, y), size.height, StrokeCap.Round)
                        if (!row.hi.isNaN() && !(d == Detail.RAIN && row.hi < 1f)) {
                            val a = w * ((row.lo - gLo) / span).coerceIn(0f, 1f); val b = maxOf(a + 1f, w * ((row.hi - gLo) / span).coerceIn(0f, 1f))
                            val brush = when (d) {
                                Detail.TEMP -> Brush.horizontalGradient(listOf(heatOf(row.lo, units), heatOf(row.hi, units)), a, b)
                                Detail.UV -> Brush.horizontalGradient(UV_COLORS, 0f, w * 11f / gHi)
                                Detail.RAIN -> Brush.horizontalGradient(listOf(RainBlue.copy(alpha = 0.6f), RainBlue))
                                Detail.AIR -> Brush.horizontalGradient(listOf(aqiColor(row.lo), aqiColor(row.hi)), a, b)
                                Detail.SUNSHINE -> Brush.horizontalGradient(listOf(Color(0xFFFFB23F), Color(0xFFFFE28A)))
                                Detail.HUMIDITY -> Brush.horizontalGradient(listOf(Color(0x997FD3E8), Color(0xFF7FD3E8)))
                                else -> Brush.horizontalGradient(listOf(Color(0x99FFFFFF), Color.White))
                            }
                            drawLine(brush, Offset(a, y), Offset(b, y), size.height, StrokeCap.Round)
                        }
                    }
                    Text(row.b, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 1,
                        modifier = if (row.a.isNotEmpty() && d != Detail.RAIN) Modifier.width(44.dp) else Modifier)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

private fun heatOf(v: Float, units: WxUnits) = heat(if (units.fahrenheit) (v - 32f) * 5f / 9f else v)
