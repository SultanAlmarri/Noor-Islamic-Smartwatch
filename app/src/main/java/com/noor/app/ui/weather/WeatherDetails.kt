package com.noor.app.ui.weather

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.hourString
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.SunPath
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * (Round 10, redrawn in round 13) What a card opens: a page of its own, laid out the same on every page, as Apple's
 * details are (the owner, 9 December: "every tab, when it's open ... looks absolutely world-class"): the days to choose
 * from across the top (a weekday over its date), the measure large (it follows a finger along the chart), the day as a
 * chart (its scale, the hours, night shaded, the prayers in gold, the hours gone dimmed, now marked), the day in plain
 * words, the day against the day before, its highest, lowest and average, what else the measure has, the coming days,
 * and what it means. The Moon's page and the sea's are their own (MoonDetail.kt, SeaBody); the clouds' adds the sky's
 * layers (CloudsDetail.kt). docs/DETAILS_036_NOTES.md says where each idea comes from.
 */
internal enum class Detail(val glyph: Glyph, val title: Int, val about: Int) {
    TEMP(Glyph.THERMO, R.string.wx_d_conditions, R.string.wx_about_temp),
    UV(Glyph.SUN, R.string.wx_uv, R.string.wx_about_uv),
    WIND(Glyph.WIND, R.string.wx_wind, R.string.wx_about_wind),
    FEELS(Glyph.THERMO, R.string.wx_feels_title, R.string.wx_about_feels),
    HUMIDITY(Glyph.DROP, R.string.wx_humidity, R.string.wx_about_humidity),
    RAIN(Glyph.RAIN, R.string.wx_layer_rain, R.string.wx_about_rain),
    SUNSHINE(Glyph.SUNSHINE, R.string.wx_sunshine, R.string.wx_about_sunshine),
    CLOUDS(Glyph.CLOUD, R.string.wx_clouds_title, R.string.wx_about_clouds),
    VISIBILITY(Glyph.EYE, R.string.wx_visibility, R.string.wx_about_visibility),
    PRESSURE(Glyph.GAUGE, R.string.wx_pressure, R.string.wx_about_pressure),
    AIR(Glyph.AIR, R.string.wx_air, R.string.wx_about_air),
    SUN(Glyph.SUN, R.string.wx_sun_title, R.string.wx_about_sun),
    MOON(Glyph.MOON, R.string.wx_moon, R.string.wx_about_moon),
    SEA(Glyph.WAVES, R.string.wx_sea, R.string.wx_about_sea),
}

/** A page open on [detail], at [day]. */
internal data class Opened(val detail: Detail, val day: LocalDate)

internal fun covers(h: com.noor.app.weather.Forecast.Hourly, t: Long) = h.size > 0 && t >= h.time[0] && t <= h.time[h.size - 1]

internal val Cream = Color(0xFFF1E1B8)
internal val Gold = Color(0xFFF1C878)

@Composable
internal fun specOf(d: Detail, r: WeatherReading, units: WxUnits, point: GeoPoint): Spec {
    val kmh = stringResource(speedUnit(units))
    val before = stringResource(R.string.wx_d_before)
    val gusts = stringResource(R.string.wx_gusts)
    val actual = stringResource(R.string.wx_m_temp)
    val distUnit = stringResource(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km)
    val hpa = stringResource(R.string.wx_hpa_short)
    return remember(d, r, units.f, units.fahrenheit, point, kmh, before, gusts, distUnit, hpa) {
        val h = r.fc.hourly; val f = units.f; val air = r.fc.air
        val hourly: (Long) -> Boolean = { covers(h, it) }
        fun tU(c: Float) = if (units.fahrenheit) c * 9f / 5f + 32f else c
        fun sU(k: Float) = if (units.fahrenheit) k * 0.621371f else k
        val deg: (Float) -> String = { f.withDegree(f.number(it.roundToInt())) }
        val whole: (Float) -> String = { f.number(it.roundToInt()) }
        when (d) {
            Detail.TEMP -> Spec(listOf(Ser({ tU(h.at(h.temperature, it)) }, Look.HEAT),
                Ser({ if (covers(h, it - 86400)) tU(h.at(h.temperature, it - 86400)) else Float.NaN }, Look.SOFT, dashed = true, name = before)), deg, null, hourly, minSpan = 4f)
            Detail.FEELS -> Spec(listOf(Ser({ tU(h.at(h.feelsLike, it)) }, Look.HEAT), Ser({ tU(h.at(h.temperature, it)) }, Look.SOFT, dashed = true, name = actual)), deg, null, hourly, minSpan = 4f)
            Detail.UV -> Spec(listOf(Ser({ h.uvAt(it) }, Look.UV)), whole, null, hourly, lo = 0f, hi = { maxOf(8f, it + 1f) })
            Detail.WIND -> Spec(listOf(Ser({ sU(h.at(h.wind, it)) }, Look.WHITE), Ser({ sU(h.during(h.gusts, it)) }, Look.SOFT, dashed = true, name = gusts)),
                whole, kmh, hourly, lo = 0f, minSpan = 10f)
            Detail.HUMIDITY -> Spec(listOf(Ser({ h.at(h.humidity, it) }, Look.CYAN)), whole, "%", hourly, lo = 0f, hi = { 100f }, pctSign = f.percentSign)
            Detail.RAIN -> Spec(listOf(Ser({ h.during(h.rainChance, it) }, Look.RAIN_BARS)), whole, "%", hourly, lo = 0f, hi = { 100f }, pctSign = f.percentSign)
            Detail.SUNSHINE, Detail.CLOUDS -> Spec(listOf(Ser({ r.coverAt(it) }, Look.CLOUD)), whole, "%", hourly, lo = 0f, hi = { 100f }, pctSign = f.percentSign)
            Detail.VISIBILITY -> Spec(listOf(Ser({ h.at(h.visibility, it) / 1000f * (if (units.fahrenheit) 0.621371f else 1f) }, Look.WHITE)),
                { f.decimal(String.format(java.util.Locale.ROOT, if (it < 10) "%.1f" else "%.0f", it)) }, distUnit, hourly, lo = 0f, hi = { maxOf(it, 20f) })
            Detail.PRESSURE -> Spec(listOf(Ser({ h.at(h.pressure, it) }, Look.WHITE)), whole, hpa, hourly, minSpan = 6f)
            Detail.AIR -> Spec(listOf(Ser({ air?.at(air.usAqi, it) ?: Float.NaN }, Look.AQI_BARS)), whole, null,
                { air != null && air.time.isNotEmpty() && it >= air.time[0] && it <= air.time[air.time.size - 1] }, lo = 0f, hi = { maxOf(150f, it * 1.1f) })
            Detail.SUN -> Spec(listOf(Ser({ SunPath.elevation(Instant.ofEpochSecond(it), point).toFloat() }, Look.GOLD)), deg, null, { true }, minSpan = 20f, step = 900L)
            Detail.MOON -> Spec(listOf(Ser({ Moon.at(it.toDouble(), point.latitude, point.longitude, point.elevationM).altitude.toFloat() }, Look.SILVER)), deg, null, { true }, minSpan = 20f, step = 900L)
            Detail.SEA -> Spec(listOf(Ser({ Float.NaN }, Look.CYAN)), deg, null, { false })
        }
    }
}

/** (Round 11) What a page's large number is. */
private fun measureOf(d: Detail): Int = when (d) {
    Detail.TEMP -> R.string.wx_m_temp; Detail.FEELS -> R.string.wx_m_feels; Detail.UV -> R.string.wx_m_uv; Detail.WIND -> R.string.wx_m_wind
    Detail.HUMIDITY -> R.string.wx_m_humidity; Detail.RAIN -> R.string.wx_m_rain; Detail.SUNSHINE, Detail.CLOUDS -> R.string.wx_m_cloud
    Detail.VISIBILITY -> R.string.wx_m_visibility; Detail.PRESSURE -> R.string.wx_m_pressure; Detail.AIR -> R.string.wx_m_air; Detail.SUN -> R.string.wx_m_sun
    Detail.MOON -> R.string.wx_m_moon; Detail.SEA -> R.string.wx_sea_temp
}

/** (Round 11) What a page's chart shows (and its dashed line). */
private fun chartOf(d: Detail): Int = when (d) {
    Detail.TEMP -> R.string.wx_c_temp; Detail.FEELS -> R.string.wx_c_feels; Detail.UV -> R.string.wx_c_uv; Detail.WIND -> R.string.wx_c_wind
    Detail.HUMIDITY -> R.string.wx_c_humidity; Detail.RAIN -> R.string.wx_c_rain; Detail.SUNSHINE -> R.string.wx_c_cloud; Detail.CLOUDS -> R.string.wx_c_clouds
    Detail.VISIBILITY -> R.string.wx_c_visibility; Detail.PRESSURE -> R.string.wx_c_pressure; Detail.AIR -> R.string.wx_c_air; Detail.SUN -> R.string.wx_c_sun
    Detail.MOON -> R.string.wx_c_moon; Detail.SEA -> R.string.wx_sea_temp
}

/** The page itself: a sheet over the weather, the sky still showing above it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailSheet(open: Opened, r: WeatherReading, units: WxUnits, point: GeoPoint, qibla: Double, hijriAdjust: Int,
                         onDay: (LocalDate) -> Unit, onClose: () -> Unit, onFindMoon: (() -> Unit)?) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mood = weatherMood(r, r.now)
    val under = com.noor.app.ui.components.darkIconsUnderSheet()
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = state, containerColor = mood[2], contentColor = Value, scrimColor = Color(0x4D000000),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null, tonalElevation = 0.dp,
    ) {
        com.noor.app.ui.components.SheetBars(under, darkSheet = true)
        // (10 December 2026, the owner: "so much empty space") As tall as the page, at most 92% of the screen: a short page
        // (the sea, a day with little to show) was a sheet 92% tall with its foot empty.
        // (A cap, not a size: 92% of the window, as fillMaxHeight(0.92f) gave before. The sheet's own constraints leave out
        // the navigation bar, so a cap taken from them set a long page's top 48 dp lower than before; seen on the emulator.)
        val cap = with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height * 0.92f).toDp() }
        DetailPage(open, r, units, point, qibla, hijriAdjust, onDay, onClose, onFindMoon,
            if (cap > 0.dp) Modifier.heightIn(max = cap) else Modifier.fillMaxHeight(0.92f))
    }
}

/**
 * The page's content: its head (sign, name, close), the days, and the body, which fades from one day to the next.
 * [scroll] false lays the whole page out at its full height (the design renders); [previewSel] starts a finger on the
 * chart (renders).
 */
@Composable
internal fun DetailPage(
    open: Opened, r: WeatherReading, units: WxUnits, point: GeoPoint, qibla: Double, hijriAdjust: Int,
    onDay: (LocalDate) -> Unit, onClose: () -> Unit, onFindMoon: (() -> Unit)?, modifier: Modifier = Modifier,
    scroll: Boolean = true, previewSel: Float? = null,
) {
    val mood = weatherMood(r, r.now)
    val d = open.detail
    Column(modifier.fillMaxWidth().background(Brush.verticalGradient(if (d == Detail.MOON) listOf(Color(0xFF16203A), Color(0xFF0C1427), Color(0xFF070C1A)) else listOf(mood[1], mood[2], mood[3])))) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { GlyphIcon(d.glyph, 18.dp, Value) }
            Spacer(Modifier.width(12.dp))
            // (Polish hunt, 16 December 2026) A second line where one is not enough: "الأشعة فوق البنفسجية" was cut at 2.0.
            Text(stringResource(d.title), style = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold), color = Value, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x26FFFFFF)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_d_close), onClick = onClose), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(12.dp)) {
                    drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        // (10 December 2026) Spaced as the weather page's cards are (WeatherPage.kt: CardMargin at the sides, CardGap between).
        val body = Modifier.fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = CardMargin).navigationBarsPadding()
        Column(body, verticalArrangement = Arrangement.spacedBy(CardGap)) {
            val days = stripDays(d, r)
            if (days.size > 1) DayStrip(days, open.day, r, units, onDay)
            AnimatedContent(open.day, transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(140)) using SizeTransform(clip = false) }, label = "detailDay") { day ->
                Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
                    when (d) {
                        Detail.MOON -> MoonBody(day, r, units, point, hijriAdjust, onDay, onFindMoon, previewSel)
                        Detail.SEA -> SeaBody(r, units)
                        else -> GenericBody(d, day, r, units, point, qibla, onDay, previewSel)
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

/** The days a page lets you choose: those its hours (or its days) cover, ten at most; the Moon's two weeks. */
@Composable
private fun stripDays(d: Detail, r: WeatherReading): List<LocalDate> {
    val zone = r.zone; val dl = r.fc.daily; val h = r.fc.hourly
    return remember(d, r) {
        when (d) {
            Detail.SEA -> emptyList()
            Detail.MOON -> (0L until 14L).map { r.today.plusDays(it) }
            else -> {
                val j0 = maxOf(0, r.todayIndex)
                val days = (j0 until minOf(dl.size, j0 + 10)).map { dl.date[it] }
                days.filter { dd -> d == Detail.SUN || hasDaily(d) || (0..23).count { covers(h, dd.atStartOfDay(zone).toEpochSecond() + it * 3600L) } >= 20 }
            }
        }
    }
}

/** Apple's day picker: a weekday over its date, the day shown filled, today in gold. */
@Composable
private fun DayStrip(days: List<LocalDate>, sel: LocalDate, r: WeatherReading, units: WxUnits, onDay: (LocalDate) -> Unit) {
    val f = units.f
    // (The chosen day kept in sight: a day opened from the Moon's calendar may lie past the strip's first week.)
    val scroll = rememberScrollState()
    // (Polish hunt, 16 December 2026) Every day as wide as the widest day's name, 46 dp at least: with large text the
    // names were cut at 46 dp (Urdu's Thursday read "جمعر") and ran into each other. At the usual size, 46 dp as before.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val nameStyle = TextStyle(fontSize = if (f.arabic) 10.sp else 11.5.sp, fontWeight = FontWeight.Medium)
    val cellW = remember(f, density, days) {
        with(density) { maxOf(46.dp, days.maxOfOrNull { measurer.measure(f.weekdayShort(it.dayOfWeek), nameStyle, maxLines = 1).size.width.toDp() + 8.dp } ?: 46.dp) }
    }
    val cell = with(density) { (cellW + 2.dp).roundToPx() }
    androidx.compose.runtime.LaunchedEffect(sel, days) {
        val i = days.indexOf(sel); if (i >= 0) scroll.scrollTo(((i - 2) * cell).coerceAtLeast(0))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        days.forEach { dd ->
            val on = dd == sel; val today = dd == r.today
            Column(Modifier.width(cellW).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Tab, onClick = { onDay(dd) }).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(f.weekdayShort(dd.dayOfWeek), style = nameStyle, color = if (on || today) Value else Label, maxLines = 1)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) Cream else Color.Transparent)
                    .then(if (today && !on) Modifier.border(1.dp, Gold, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                    Text(f.number(dd.dayOfMonth), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).merge(Tabular),
                        color = if (on) Ink else if (today) Gold else Value)
                }
            }
        }
    }
}

internal val Ink = Color(0xFF1B2B44)

/** (10 December 2026) A detail page's card: the weather page's card, its words CardInset from its sides, a little less above and below. */
internal val DetailInsetV = 16.dp

@Composable
internal fun DetailCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(padding = 0.dp) { Column(Modifier.fillMaxWidth().padding(horizontal = CardInset, vertical = DetailInsetV), content = content) }
}

/**
 * A line of figures cut to its figures: from the top of a digit (0.74 of the font's size over the baseline, Plex's
 * figures standing 0.70 high) to the baseline, so the space around it is only the space set by the page.
 */
private fun Modifier.digitsOnly(size: androidx.compose.ui.unit.TextUnit): Modifier = this.layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0))
    val base = p[androidx.compose.ui.layout.FirstBaseline]
    if (base == androidx.compose.ui.layout.AlignmentLine.Unspecified) return@layout layout(p.width, p.height) { p.place(0, 0) }
    val top = (base - (size.toPx() * 0.74f)).toInt().coerceAtLeast(0)
    val bottom = (base + size.toPx() * 0.02f).toInt().coerceAtMost(p.height)
    layout(p.width, bottom - top) { p.place(0, -top) }
}

/** The large number's lines trimmed to their glyphs, so the spaces between them are the spaces seen. */
private val HeroTight = TextStyle(
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
)

/** The page's large number: what it is above it, the number with its unit, a second number beside it, and a line under it. */
@Composable
internal fun Hero(top: String, value: String, unit: String?, second: String?, caption: String) {
    // (10 December 2026, the owner: "so much empty space") Measured on the emulator, the number's line held some 20 dp of
    // nothing above and under its digits (60 sp in a 65 sp line, the font's own room besides): the three lines took 115 dp.
    // Now the number's lines are cut to its digits (from their tops to the baseline: [digitsOnly]) and the gaps are set
    // here: the words above 8 dp over the digits, the line under them 10 dp below (Samsung's hero, measured on the owner's
    // recording: 11 dp from digits to words).
    Column(Modifier.fillMaxWidth().padding(horizontal = CardInset - CardMargin, vertical = 2.dp)) {
        Text(top, style = TextStyle(fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold).merge(Tabular).merge(HeroTight), color = Cream, maxLines = 1)
        Row(Modifier.padding(top = 8.dp)) {
            val big = if (value.length > 6) 44.sp else 58.sp
            Text(value, style = TextStyle(fontFamily = Plex, fontSize = big, fontWeight = FontWeight.Light).merge(Tabular), color = Value, maxLines = 1, modifier = Modifier.digitsOnly(big).alignByBaseline())
            if (unit != null) Text(if (unit == "%" || unit == "٪") unit else " $unit", style = TextStyle(fontFamily = Plex, fontSize = 22.sp, fontWeight = FontWeight.Normal), color = Value.copy(alpha = 0.85f), maxLines = 1, modifier = Modifier.digitsOnly(22.sp).alignByBaseline())
            if (second != null) Text("  $second", style = TextStyle(fontFamily = Plex, fontSize = 30.sp, fontWeight = FontWeight.Light).merge(Tabular), color = Label, maxLines = 1, modifier = Modifier.digitsOnly(30.sp).alignByBaseline())
        }
        Text(caption, style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Label, maxLines = 2, modifier = Modifier.padding(top = 10.dp))
    }
}

/** "Today · 9 Dec", "Tomorrow · 10 Dec", "Friday · 11 Dec". */
@Composable
internal fun dayTitle(dd: LocalDate, r: WeatherReading, units: WxUnits): String {
    val f = units.f
    val name = when (dd) { r.today -> stringResource(R.string.wx_today); r.today.plusDays(1) -> stringResource(R.string.wx_ins_tomorrow); else -> f.weekday(dd) }
    return name + " · " + f.shortDate(dd)
}

@Composable
private fun GenericBody(d: Detail, day: LocalDate, r: WeatherReading, units: WxUnits, point: GeoPoint, qibla: Double, onDay: (LocalDate) -> Unit, previewSel: Float?) {
    val zone = r.zone; val dl = r.fc.daily
    val sp = specOf(d, r, units, point)
    val start = day.atStartOfDay(zone).toEpochSecond(); val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val data = remember(sp, start) { chartData(sp, start, end) }
    val hours = remember(start, end) { (0 until ((end - start) / 3600).toInt()).map { start + it * 3600L } }
    val covered = hours.count { sp.covered(it) } >= 20
    var sel by remember(d, day) { mutableStateOf(previewSel) }

    HeroFor(d, sp, day, r, units, if (covered) sel else null, start, end)

    // (A dry day draws no chart of empty bars, which read as a barcode: the next chance of rain, or how long it stays dry.)
    val dry = d == Detail.RAIN && hours.filter { sp.covered(it) }.all { sp.series[0].v(it).let { v -> v.isNaN() || v < 10f } }
    if (covered && !dry) DetailCard {
        Text(stringResource(chartOf(d)), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Value)
        Spacer(Modifier.height(6.dp))
        DayChart(sp, data, day, r, units, sel, { sel = it }, signs = d == Detail.TEMP, height = if (d == Detail.TEMP) 236.dp else 214.dp)
        Text(stringResource(R.string.wx_d_slide), style = TextStyle(fontSize = 12.sp), color = Label.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp))
    }
    if (d == Detail.CLOUDS && covered) CloudLayersCard(day, r, units)
    Summary(d, sp, day, r, units, hours)
    if (d == Detail.CLOUDS) CloudsAtPrayers(day, r, units)
    Compare(d, sp, day, r, units)
    if (covered || d == Detail.SUN || d == Detail.SUNSHINE) Stats(d, sp, day, r, units, hours)
    Extra(d, day, r, units, qibla, if (covered) sel?.let { start + (it * (end - start)).toLong() } else null)
    if (d == Detail.VISIBILITY) FogDetail(r, units, point, day)   // (0.36 fog: FogViews.kt)
    if (d == Detail.TEMP || d == Detail.RAIN) ConfidenceCard(d == Detail.RAIN, day, r, units)   // (Plan 036 places) ConfidenceUi.kt
    Week(d, sp, day, stripDays(d, r), r, units, onDay)
    About(d)
}

@Composable
internal fun About(d: Detail) {
    DetailCard {
        CardLabel(stringResource(R.string.wx_d_about))
        Text(stringResource(d.about), style = TextStyle(fontSize = 14.5.sp, lineHeight = 21.sp), color = Value.copy(alpha = 0.92f), modifier = Modifier.padding(top = 6.dp))
    }
}

/** The large number: at the finger's moment, else now (today), else the day's own figure. */
@Composable
private fun HeroFor(d: Detail, sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits, sel: Float?, start: Long, end: Long) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily; val j = dl.indexOf(day); val h = r.fc.hourly
    val measure = stringResource(measureOf(d))
    fun hm(sec: Float) = Pair(f.number((sec / 3600).toInt()), f.number(((sec % 3600) / 60).toInt()))
    if (sel != null) {
        val t = start + (sel * (end - start)).toLong()
        val v = sp.series[0].v(t)
        val extra = sp.series.drop(1).mapNotNull { s -> s.name?.let { n -> s.v(t).takeIf { x -> !x.isNaN() }?.let { "$n ${sp.fmt(it)}" } } }
        // (10 December 2026, the owner: "I look at time which has already passed ... it still says forecast. But that already
        // happened.") A moment gone says so ("Earlier · 9:00 AM": its figures are the model's for that hour, not a
        // measurement), now says "Now", a moment to come "Forecast · 9:00 PM". The Sun's and the Moon's heights are worked
        // out, not forecast: their time alone.
        val time = units.time(Instant.ofEpochSecond(t), zone)
        val top = if (d == Detail.SUN || d == Detail.MOON) time else when (momentOf(t, r.now.epochSecond)) {
            Moment.PAST -> stringResource(R.string.wx_at_earlier, time)
            Moment.NOW -> stringResource(R.string.wx_now)
            Moment.FUTURE -> stringResource(R.string.wx_at_forecast, time)
        }
        Hero(top, if (v.isNaN()) "–" else sp.num(v), if (v.isNaN()) null else sp.shownUnit, null, (listOf(measure) + extra).joinToString(" · "))
        return
    }
    val nowT = r.now.epochSecond
    val isToday = day == r.today
    if (d == Detail.SUNSHINE && j >= 0 && !dl.sunshine[j].isNaN()) {
        val sun = dl.sunshine[j]; val light = dl.daylight.getOrElse(j) { Float.NaN }
        val (a, b) = hm(sun)
        Hero(dayTitle(day, r, units), stringResource(R.string.wx_hm, a, b), null, null,
            stringResource(R.string.wx_m_sunshine) + (if (light.isNaN()) "" else " · " + stringResource(R.string.wx_m_sun_of, hm(light).let { stringResource(R.string.wx_hm, it.first, it.second) })))
        return
    }
    if (d == Detail.SUN && !isToday) {
        val sd = r.sunDay(day); val rise = sd.rise; val set = sd.set
        if (rise != null && set != null) {
            val (a, b) = hm((set - rise).toFloat())
            Hero(dayTitle(day, r, units), stringResource(R.string.wx_hm, a, b), null, null,
                stringResource(R.string.wx_sunrise) + " " + units.time(Instant.ofEpochSecond(rise), zone) + " · " + stringResource(R.string.wx_sunset) + " " + units.time(Instant.ofEpochSecond(set), zone))
            return
        }
    }
    val v0 = if (isToday && sp.covered(nowT)) sp.series[0].v(nowT) else Float.NaN
    if (!v0.isNaN()) {
        Hero(stringResource(R.string.wx_now), sp.num(v0), sp.shownUnit, null, measure + " · " + nowWord(d, r, units))
        return
    }
    // Another day: its own figure.
    val pts = (0 until 24).map { start + it * 3600L }.filter { sp.covered(it) }.map { sp.series[0].v(it) }.filter { !it.isNaN() }
    val top = dayTitle(day, r, units)
    when {
        d == Detail.TEMP && j >= 0 -> Hero(top, units.temp(dl.high[j]), null, units.temp(dl.low[j]), kindWord(r.daySign(j), false))
        d == Detail.FEELS && pts.size >= 20 -> Hero(top, sp.num(pts.max()), null, sp.num(pts.min()), measure)
        d == Detail.UV && j >= 0 && !dl.uvMax[j].isNaN() -> Hero(top, f.number(dl.uvMax[j].roundToInt()), null, null, stringResource(R.string.wx_d_high) + " · " + stringResource(UV_WORDS[uvBand(dl.uvMax[j])]))
        d == Detail.WIND && j >= 0 -> Hero(top, units.speed(dl.windMax[j]), stringResource(speedUnit(units)), null, stringResource(R.string.wx_d_high) + " · " + stringResource(BFT[beaufort(dl.windMax[j])]))
        d == Detail.RAIN && j >= 0 -> Hero(top, f.number(dl.rainChance[j].let { if (it.isNaN()) 0 else it.roundToInt() }), f.percentSign,
            stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, dl.rain[j])), measure)
        d == Detail.AIR && pts.size >= 20 -> Hero(top, sp.num(pts.max()), null, null, stringResource(R.string.wx_d_high) + " · " + stringResource(AQI_WORDS[aqiBand(pts.max())]))
        pts.size >= 20 -> Hero(top, sp.num(pts.average().toFloat()), sp.shownUnit, null, stringResource(R.string.wx_d_avg_day) + (if (d == Detail.CLOUDS) " · " + stringResource(cloudWord(pts.average().toFloat())) else ""))
        j >= 0 -> Hero(top, units.temp(dl.high[j]), null, units.temp(dl.low[j]), kindWord(r.daySign(j), false))
        else -> Hero(top, "–", null, null, measure)
    }
}

private fun hasDaily(d: Detail) = d == Detail.TEMP || d == Detail.UV || d == Detail.WIND || d == Detail.RAIN || d == Detail.SUNSHINE

@Composable
private fun dayLabel(dd: LocalDate, r: WeatherReading, units: WxUnits): String = when (dd) {
    r.today -> stringResource(R.string.wx_today)
    r.today.plusDays(1) -> stringResource(R.string.wx_ins_tomorrow)
    r.today.minusDays(1) -> stringResource(R.string.wx_yesterday)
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
    Detail.RAIN -> rainAhead(r, units)
    Detail.SUNSHINE, Detail.CLOUDS -> stringResource(cloudWord(r.coverAt(r.now.epochSecond)))
    Detail.VISIBILITY -> if (r.dustNow >= WeatherReading.DUSTY) stringResource(R.string.wx_vis_dust) else stringResource(listOf(R.string.wx_vis_0, R.string.wx_vis_1, R.string.wx_vis_2, R.string.wx_vis_3)[
        r.visibilityKm.let { v -> if (v.isNaN() || v >= 10f) 0 else if (v >= 4f) 2 else 3 }])
    Detail.PRESSURE -> stringResource(r.pressureTrend.let { t -> if (t.isNaN() || abs(t) < 0.6f) R.string.wx_steady else if (t > 0) R.string.wx_rising else R.string.wx_falling })
    Detail.AIR -> aqiBand(r.aqi).let { if (it < 0) "–" else stringResource(AQI_WORDS[it]) }
    Detail.SUN -> r.sun.set?.let { stringResource(R.string.wx_sunset) + " " + units.time(Instant.ofEpochSecond(it), r.zone) } ?: ""
    Detail.MOON, Detail.SEA -> ""
}

/** The prayer nearest the moment [t] (epoch seconds), only where it is within [within] seconds of it: a summary says
 *  "Warmest around Dhuhr" only when Dhuhr is near the warmest hour (not of a midnight high, five hours before Fajr). */
internal fun <P> prayerNear(prayers: List<Pair<P, Instant>>, t: Long, within: Long = 75 * 60L): Pair<P, Instant>? =
    prayers.minByOrNull { abs(it.second.epochSecond - t) }?.takeIf { abs(it.second.epochSecond - t) <= within }

/** The cloud in a word: clear, some cloud, mostly cloudy, overcast. */
internal fun cloudWord(cover: Float): Int = when {
    cover.isNaN() || cover < 20f -> R.string.wx_cl_0; cover < 55f -> R.string.wx_cl_1; cover < 85f -> R.string.wx_cl_2; else -> R.string.wx_cl_3
}

/**
 * Apple's "Daily summary": the day in a few plain sentences, worked out from the numbers on the page (each sentence's
 * words in the string resources).
 */
@Composable
private fun Summary(d: Detail, sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits, hours: List<Long>) {
    val res = LocalContext.current.resources
    val f = units.f; val zone = r.zone; val dl = r.fc.daily; val j = dl.indexOf(day); val h = r.fc.hourly
    fun at(t: Long) = units.time(Instant.ofEpochSecond(t), zone)
    val pts = hours.filter { sp.covered(it) }.map { it to sp.series[0].v(it) }.filter { !it.second.isNaN() }
    val full = pts.size >= 20
    val mn = pts.minByOrNull { it.second }; val mx = pts.maxByOrNull { it.second }
    val measure = res.getString(measureOf(d))
    fun degDiff(c: Float) = f.withDegree(f.number(abs(units.t(c) - units.t(0f))))
    val out = mutableListOf<String>()
    fun range(lo: String? = null, hi: String? = null) { if (full && mn != null && mx != null) out += res.hourString(R.string.wx_sum_range, measure, lo ?: sp.fmt(mn.second), at(mn.first), hi ?: sp.fmt(mx.second), at(mx.first)) }
    val prayers = r.sunDay(day).prayers.filter { it.first.isPrayer }
    when (d) {
        Detail.TEMP -> {
            // (25 December 2026) The hours are named only where they read as the day's own figures: "a high of 24° at 2:00 PM" stood over a
            // 2 PM of 23° (the day's high falls between two hours, or is another model's).
            val lo = dayTemp(dl.low, j, units); val hi = dayTemp(dl.high, j, units)
            if (full && mn != null && mx != null && !(readsAs(dl.low, j, mn.second, units) && readsAs(dl.high, j, mx.second, units)))
                out += res.getString(R.string.wx_sum_hilo, hi ?: sp.fmt(mx.second), lo ?: sp.fmt(mn.second))
            else if (full) range(lo, hi) else if (j >= 0) out += res.getString(R.string.wx_sum_hilo, units.temp(dl.high[j]), units.temp(dl.low[j]))
            // (10 December 2026, seen on the emulator: "a high of 24° at 12:00 AM. Warmest around Fajr", 5 h 31 min
            // later) Only where a prayer is near the warmest hour: within 75 minutes of it.
            val near = if (mx == null) null else prayerNear(prayers, mx.first)
            if (full && near != null) out += res.getString(R.string.wx_sum_warmest, f.prayerName(near.first))
        }
        Detail.FEELS -> if (full) {
            val diffs = hours.filter { covers(h, it) }.map { it to (h.at(h.feelsLike, it) - h.at(h.temperature, it)) }.filter { !it.second.isNaN() }
            val big = diffs.maxByOrNull { abs(it.second) }
            range()
            out += when {
                big == null || abs(big.second) < 1.5f -> res.getString(R.string.wx_sum_feels_same)
                big.second > 0 -> res.hourString(R.string.wx_sum_feels_warmer, degDiff(big.second), at(big.first))
                else -> res.hourString(R.string.wx_sum_feels_cooler, degDiff(big.second), at(big.first))
            }
        }
        Detail.UV -> if (full) {
            out += r.skinHours(hours.first(), hours.last() + 3600)?.let { (from, until) -> res.hourString(R.string.wx_sum_uv_strong, at(from), at(until)) }
                ?: res.getString(R.string.wx_sum_uv_low)
        }
        Detail.WIND -> if (full) {
            range()
            hours.filter { covers(h, it) }.maxByOrNull { h.during(h.gusts, it).let { v -> if (v.isNaN()) -1f else v } }?.let { g ->
                out += res.hourString(R.string.wx_sum_gusts, units.speed(h.during(h.gusts, g)) + " " + res.getString(speedUnit(units)), at(g))
            }
        }
        Detail.HUMIDITY -> if (full) {
            range()
            val dew = hours.filter { covers(h, it) }.map { h.at(h.dewPoint, it) }.filter { !it.isNaN() }
            if (dew.isNotEmpty()) out += res.getString(R.string.wx_sum_dew, units.temp(dew.average().toFloat()))
        }
        Detail.RAIN -> {
            val mm = if (full) dayRain(r, day, hours) else 0f
            val peak = mx?.takeIf { it.second >= 10f }
            if (full && peak != null) out += res.hourString(R.string.wx_sum_rain, res.getString(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, mm)), at(peak.first))
            else {
                val next = if (j < 0) -1 else ((j + 1) until dl.size).firstOrNull { dl.rainChance[it] >= 20f } ?: -1
                out += if (next >= 0) res.getString(R.string.wx_rain_next_day, dl.date[next].dayOfWeek.getDisplayName(DayStyle.FULL, f.locale), f.percent(dl.rainChance[next].roundToInt()))
                    else res.getString(R.string.wx_rain_dry_days, f.number(maxOf(0, dl.size - 1 - maxOf(j, 0))))
            }
        }
        Detail.SUNSHINE -> {
            val sun = dl.sunshine.getOrElse(j) { Float.NaN }; val light = dl.daylight.getOrElse(j) { Float.NaN }
            fun hm(s: Float) = res.getString(R.string.wx_hm, f.number((s / 3600).toInt()), f.number(((s % 3600) / 60).toInt()))
            if (!sun.isNaN() && !light.isNaN()) out += res.getString(R.string.wx_sum_sunshine, hm(sun), hm(light))
            if (full) out += cloudStory(day, r, units, res)
        }
        Detail.CLOUDS -> if (full) out += cloudStory(day, r, units, res)
        Detail.VISIBILITY -> range()
        Detail.PRESSURE -> if (full) {
            range()
            val ch = pts.last().second - pts.first().second
            out += res.getString(R.string.wx_sum_change, (if (ch >= 0) "+" else "−") + f.number(abs(ch).roundToInt()) + " " + res.getString(R.string.wx_hpa_short))
        }
        Detail.AIR -> if (full && mx != null) { range(); aqiBand(mx.second).takeIf { it >= 0 }?.let { out += res.getString(AQI_ADVICE[it]) } }
        Detail.SUN -> {
            val sd = r.sunDay(day); val prev = r.sunDay(day.minusDays(1))
            if (sd.rise != null && sd.set != null) {
                val len = sd.set - sd.rise
                out += res.hourString(R.string.wx_sum_sun, at(sd.rise), at(sd.set), res.getString(R.string.wx_hm, f.number((len / 3600).toInt()), f.number(((len % 3600) / 60).toInt())))
                if (prev.rise != null && prev.set != null) {
                    val ch = len - (prev.set - prev.rise)
                    val txt = if (abs(ch) >= 60) res.getString(R.string.wx_d_min_sec, f.number((abs(ch) / 60).toInt()), f.number((abs(ch) % 60).toInt())) else res.getString(R.string.wx_d_sec, f.number(abs(ch).toInt()))
                    out += res.getString(if (ch >= 0) R.string.wx_sum_day_longer else R.string.wx_sum_day_shorter, txt)
                }
            }
        }
        Detail.MOON, Detail.SEA -> {}
    }
    if (out.isEmpty()) return
    DetailCard {
        CardLabel(stringResource(R.string.wx_d_summary))
        Text(out.joinToString(" "), style = TextStyle(fontSize = 16.sp, lineHeight = 23.sp).merge(Tabular), color = Value, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Apple's "Daily comparison": the day against the day before, in a line ("Warmer than the day before") and as two bars
 * on one scale.
 */
@Composable
private fun Compare(d: Detail, sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily
    val prev = day.minusDays(1)
    val j = dl.indexOf(day); val jp = dl.indexOf(prev)
    class Bar(val lo: Float, val hi: Float, val text: String)
    fun hourly(dd: LocalDate): Bar? {
        val s = dd.atStartOfDay(zone).toEpochSecond()
        val v = (0..23).map { s + it * 3600L }.filter { sp.covered(it) }.map { sp.series[0].v(it) }.filter { !it.isNaN() }
        if (v.size < 20) return null
        return Bar(v.min(), v.max(), sp.num(v.min()) + " – " + sp.fmt(v.max()))
    }
    val hm = stringResource(R.string.wx_hm, "%1\$s", "%2\$s")
    fun hmText(sec: Float) = hm.replace("%1\$s", f.number((sec / 3600).toInt())).replace("%2\$s", f.number(((sec % 3600) / 60).toInt()))
    val kmh = stringResource(speedUnit(units))
    // (Bug hunt, 10 December 2026) A day the forecast left without a value: a dash, not NaN.roundToInt() (which throws).
    fun rnd(v: Float) = if (v.isNaN()) "–" else f.number(v.roundToInt())
    fun pc(v: Float) = if (v.isNaN()) "–" else f.percent(v.roundToInt())
    val (a, b) = when (d) {
        Detail.TEMP -> if (j >= 0 && jp >= 0) Bar(dl.low[jp], dl.high[jp], units.temp(dl.low[jp]) + " – " + units.temp(dl.high[jp])) to
            Bar(dl.low[j], dl.high[j], units.temp(dl.low[j]) + " – " + units.temp(dl.high[j])) else null to null
        Detail.UV -> if (j >= 0 && jp >= 0) Bar(0f, dl.uvMax[jp], rnd(dl.uvMax[jp])) to Bar(0f, dl.uvMax[j], rnd(dl.uvMax[j])) else null to null
        Detail.WIND -> if (j >= 0 && jp >= 0) Bar(0f, dl.windMax[jp], units.speed(dl.windMax[jp]) + " " + kmh) to Bar(0f, dl.windMax[j], units.speed(dl.windMax[j]) + " " + kmh) else null to null
        Detail.RAIN -> if (j >= 0 && jp >= 0) Bar(0f, dl.rainChance[jp], pc(dl.rainChance[jp])) to Bar(0f, dl.rainChance[j], pc(dl.rainChance[j])) else null to null
        Detail.SUNSHINE -> if (j >= 0 && jp >= 0 && !dl.sunshine[j].isNaN() && !dl.sunshine[jp].isNaN()) Bar(0f, dl.sunshine[jp], hmText(dl.sunshine[jp])) to Bar(0f, dl.sunshine[j], hmText(dl.sunshine[j])) else null to null
        Detail.SUN -> {
            val p = r.sunDay(prev); val c = r.sunDay(day)
            if (p.rise != null && p.set != null && c.rise != null && c.set != null) Bar(0f, (p.set - p.rise).toFloat(), hmText((p.set - p.rise).toFloat())) to Bar(0f, (c.set - c.rise).toFloat(), hmText((c.set - c.rise).toFloat())) else null to null
        }
        Detail.MOON, Detail.SEA -> null to null
        else -> hourly(prev) to hourly(day)
    }
    if (a == null || b == null || a.hi.isNaN() || b.hi.isNaN()) return
    val span = maxOf(abs(b.hi), abs(a.hi), 1e-3f)
    val diff = b.hi - a.hi
    val same = when (d) { Detail.TEMP, Detail.FEELS -> abs(diff) < 1f; Detail.SUN -> abs(diff) < 1f; else -> abs(diff) < span * 0.05f }
    val headline = stringResource(when {
        same -> R.string.wx_cmp_same
        d == Detail.TEMP || d == Detail.FEELS -> if (diff > 0) R.string.wx_cmp_warmer else R.string.wx_cmp_cooler
        d == Detail.SUN || d == Detail.SUNSHINE -> if (diff > 0) R.string.wx_cmp_longer else R.string.wx_cmp_shorter
        else -> if (diff > 0) R.string.wx_cmp_higher else R.string.wx_cmp_lower
    })
    val gLo = minOf(a.lo, b.lo); val gHi = maxOf(a.hi, b.hi)
    val col = when (d) { Detail.UV -> Color(0xFFF2D64B); Detail.RAIN -> RainBlue; Detail.SUN, Detail.SUNSHINE -> Color(0xFFFFCC57); Detail.HUMIDITY -> Color(0xFF7FD3E8); else -> Color.White }
    val rows = listOf(prev to a, day to b)
    val names = rows.map { dayLabel(it.first, r, units) }
    val nameStyle = TextStyle(fontSize = 14.sp); val figStyle = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium).merge(Tabular)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    // (Polish hunt, 16 December 2026) The day's name and its figures as wide as they need, 76 and 92 dp at least: with
    // large text "Yesterday" was cut to "Yesterda" and "23° – 29°" lost its 29°. Where they leave the bar too little
    // room, each day's bar goes under its name and figures. At the usual size, as before.
    val nameW = with(density) { maxOf(76.dp, names.maxOf { measurer.measure(it, nameStyle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width.toDp() + 10.dp }) }
    val figW = with(density) { maxOf(92.dp, rows.maxOf { measurer.measure(it.second.text, figStyle, maxLines = 1).size.width.toDp() + 2.dp }) }
    DetailCard {
        CardLabel(stringResource(R.string.wx_d_compare))
        Text(headline, style = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), color = Value, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = nameW + figW + 10.dp + 64.dp > maxWidth
        Column {
        rows.forEachIndexed { k, (dd, bar) ->
            val current = dd == day
            val name: @Composable (Modifier) -> Unit = { m ->
                Text(names[k], style = nameStyle.copy(fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal), color = if (current) Value else Label, maxLines = 1, modifier = m)
            }
            val figures: @Composable (Modifier) -> Unit = { m ->
                Text(bar.text, style = figStyle, color = if (current) Value else Label, maxLines = 1, textAlign = TextAlign.End, modifier = m)
            }
            val drawn: @Composable (Modifier) -> Unit = { m -> Canvas(m.height(8.dp).mirrorRtl()) {
                    val w = size.width; val y = size.height / 2; val sp0 = (gHi - gLo).coerceAtLeast(1e-3f)
                    drawLine(Color(0x1FFFFFFF), Offset(0f, y), Offset(w, y), size.height, StrokeCap.Round)
                    val x0 = if (d == Detail.TEMP) w * ((bar.lo - gLo) / sp0) else 0f
                    val x1 = maxOf(x0 + 1f, w * ((bar.hi - (if (d == Detail.TEMP) gLo else 0f)) / (if (d == Detail.TEMP) sp0 else gHi.coerceAtLeast(1e-3f))).coerceIn(0f, 1f))
                    val c = if (d == Detail.TEMP) heat(if (units.fahrenheit) bar.hi else bar.hi) else col
                    drawLine(if (current) c else c.copy(alpha = 0.45f), Offset(x0, y), Offset(x1, y), size.height, StrokeCap.Round)
                } }
            if (stacked) Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    name(Modifier); Spacer(Modifier.weight(1f)); figures(Modifier.padding(start = 10.dp))
                }
                drawn(Modifier.fillMaxWidth().padding(top = 6.dp))
            } else Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                name(Modifier.width(nameW))
                drawn(Modifier.weight(1f))
                figures(Modifier.padding(start = 10.dp).width(figW))
            }
        }
        }
        }
    }
}

/**
 * (Polish hunt, 16 December 2026, seen on the emulator) The temperature page said "Highest 26°" and "a high of 26°"
 * right under the day bar's "19° – 27°", and the 15-day list and the home screen said 27° too: the warmest hour
 * rounded to 26°, the day's own high (each model's warmest moment, blended) to 27°. The day's high and low are
 * now the same figure everywhere; the hourly series' warmest and coolest hour stands beside them where it [readsAs] they do.
 */
private fun dayTemp(v: FloatArray, j: Int, units: WxUnits): String? = v.getOrNull(j)?.takeIf { !it.isNaN() }?.let { units.temp(it) }

/** Whether the day's own high or low ([v], °C) is written with the same number as [hour]'s, which is in the user's unit already; so it is where the day has none. */
private fun readsAs(v: FloatArray, j: Int, hour: Float, units: WxUnits): Boolean = v.getOrNull(j)?.takeIf { !it.isNaN() }?.let { units.t(it) == hour.roundToInt() } ?: true

/**
 * The rain (mm) of [day], whose hours start at [hours]: the day's own total, the figure in the list of days. (Night hunt,
 * 25 December 2026: this page added up its hours without the one that ends at midnight, and said less than the list
 * under it; Bergen, 29 December, 21.1 against 22.6 mm.) What the hours add up to where the day has no total.
 */
internal fun dayRain(r: WeatherReading, day: LocalDate, hours: List<Long>): Float {
    val h = r.fc.hourly; val dl = r.fc.daily
    dl.rain.getOrNull(dl.indexOf(day))?.let { if (!it.isNaN()) return it }
    val i0 = h.hourOf(hours.first()); val i1 = h.hourOf(hours.last())
    var mm = 0f; for (i in (i0 + 1)..i1) h.rain.getOrNull(i)?.let { if (!it.isNaN()) mm += it }
    return mm
}

/** The day's highest, lowest and average, or what adds up (the rain, the sunshine, the Sun's day), side by side in one card. */
@Composable
private fun Stats(d: Detail, sp: Spec, day: LocalDate, r: WeatherReading, units: WxUnits, hours: List<Long>) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly; val dl = r.fc.daily; val j = dl.indexOf(day)
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    fun at(t: Long) = res.hourString(R.string.wx_d_at, units.time(Instant.ofEpochSecond(t), zone))
    val pairs: List<Triple<String, String, String>> = when (d) {
        Detail.RAIN -> {
            val mm = dayRain(r, day, hours)
            val peak = hours.filter { sp.covered(it) }.maxByOrNull { sp.series[0].v(it).let { v -> if (v.isNaN()) -1f else v } }?.takeIf { sp.series[0].v(it) >= 10f }
            listOf(Triple(stringResource(R.string.wx_d_total), stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, mm)), ""),
                Triple(stringResource(R.string.wx_d_peak), peak?.let { sp.fmt(sp.series[0].v(it)) } ?: stringResource(R.string.wx_d_none), peak?.let { at(it) } ?: ""))
        }
        Detail.UV -> {
            // (26 December 2026) The highest of the day's hours, as the list of days gives it, at that hour's middle; and the hours of the sentence above.
            val end = hours.last() + 3600
            val mx = (0 until h.size).filter { h.time[it] > hours.first() && h.time[it] <= end && !h.uv[it].isNaN() }.maxByOrNull { h.uv[it] }
            val skin = r.skinHours(hours.first(), end)
            listOf(Triple(stringResource(R.string.wx_d_high), mx?.let { sp.fmt(h.uv[it]) } ?: "–", mx?.takeIf { h.uv[it] >= 0.5f }?.let { at(h.time[it] - 1800) } ?: ""),
                Triple(stringResource(R.string.wx_d_strong), skin?.let { (a, b) -> units.time(Instant.ofEpochSecond(a), zone) + " – " + units.time(Instant.ofEpochSecond(b), zone) }
                    ?: stringResource(R.string.wx_d_none), ""))
        }
        Detail.SUNSHINE -> {
            val sun = dl.sunshine.getOrElse(j) { Float.NaN }; val light = dl.daylight.getOrElse(j) { Float.NaN }
            val hmSun = if (sun.isNaN()) "–" else stringResource(R.string.wx_hm, f.number((sun / 3600).toInt()), f.number(((sun % 3600) / 60).toInt()))
            val hmLight = if (light.isNaN()) "–" else stringResource(R.string.wx_hm, f.number((light / 3600).toInt()), f.number(((light % 3600) / 60).toInt()))
            listOf(Triple(stringResource(R.string.wx_sunshine), hmSun, ""), Triple(stringResource(R.string.wx_daylight, "").trim(), hmLight, ""))
        }
        Detail.CLOUDS -> {
            val pts = hours.filter { sp.covered(it) }.map { it to sp.series[0].v(it) }.filter { !it.second.isNaN() }
            val sun = dl.sunshine.getOrElse(j) { Float.NaN }
            val clearest = r.sunDay(day).let { sd -> pts.filter { p -> sd.rise == null || sd.set == null || p.first in sd.rise..sd.set } }.minByOrNull { it.second }
            listOfNotNull(
                if (pts.isEmpty()) null else Triple(stringResource(R.string.wx_d_avg), sp.fmt(pts.map { it.second }.average().toFloat()), ""),
                clearest?.let { Triple(stringResource(R.string.wx_cl_clearest), sp.fmt(it.second), at(it.first)) },
                if (sun.isNaN()) null else Triple(stringResource(R.string.wx_sunshine), stringResource(R.string.wx_hm, f.number((sun / 3600).toInt()), f.number(((sun % 3600) / 60).toInt())), ""),
            )
        }
        Detail.SUN -> {
            val sd = r.sunDay(day); val rise0 = sd.rise; val set0 = sd.set
            if (rise0 == null || set0 == null) emptyList() else {
                val rise = rise0; val set = set0
                val noonT = (rise + set) / 2; val el = SunPath.elevation(Instant.ofEpochSecond(noonT), GeoPoint(r.fc.latitude, r.fc.longitude))
                listOf(Triple(stringResource(R.string.wx_sunrise), units.time(Instant.ofEpochSecond(rise), zone), ""),
                    Triple(stringResource(R.string.wx_sunset), units.time(Instant.ofEpochSecond(set), zone), ""),
                    Triple(stringResource(R.string.wx_d_noon_short), units.time(Instant.ofEpochSecond(noonT), zone), f.withDegree(f.number(el.roundToInt()))))
            }
        }
        else -> {
            val pts = hours.filter { sp.covered(it) }.map { it to sp.series[0].v(it) }.filter { !it.second.isNaN() }
            if (pts.isEmpty()) emptyList() else {
                val mx = pts.maxBy { it.second }; val mn = pts.minBy { it.second }
                val hi = if (d == Detail.TEMP) dayTemp(dl.high, j, units) else null; val lo = if (d == Detail.TEMP) dayTemp(dl.low, j, units) else null
                listOf(Triple(stringResource(R.string.wx_d_high), hi ?: sp.fmt(mx.second), if (hi == null || readsAs(dl.high, j, mx.second, units)) at(mx.first) else ""),
                    Triple(stringResource(R.string.wx_d_low), lo ?: sp.fmt(mn.second), if (lo == null || readsAs(dl.low, j, mn.second, units)) at(mn.first) else ""),
                    Triple(stringResource(R.string.wx_d_avg), sp.fmt(pts.map { it.second }.average().toFloat()), ""))
            }
        }
    }
    if (pairs.isEmpty()) return
    // (Polish hunt, 16 December 2026) Where a name or a figure does not fit its column on one line (large text: "Avera…",
    // Urdu's "زیادہ س…" already at 1.3), the figures stand one under another, each name beside its figure.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    fun valueSize(v: String) = if (v.length > 10) 15.sp else if (pairs.size > 2 && v.length >= 8) 17.sp else 20.sp
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val pad = if (pairs.size > 2) 14.dp else CardInset
    // (Less 4 dp: a word that only just fits is not left at the column's very edge.)
    val colW = (maxWidth - 1.dp * (pairs.size - 1)) / pairs.size - pad * 2 - 4.dp
    val listed = with(density) {
        pairs.any { (k, v, _) ->
            measurer.measure(k, TextStyle(fontSize = 12.5.sp), maxLines = 1).size.width.toDp() > colW ||
                measurer.measure(v, TextStyle(fontFamily = Plex, fontSize = valueSize(v), fontWeight = FontWeight.Medium).merge(Tabular), maxLines = 1).size.width.toDp() > colW
        }
    }
    val listW = maxWidth - CardInset * 2
    if (listed) Card(padding = 0.dp) {
        Column(Modifier.fillMaxWidth()) {
            pairs.forEachIndexed { i, (k, v, s) ->
                if (i > 0) Box(Modifier.padding(horizontal = CardInset).fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                val vStyle = TextStyle(fontFamily = Plex, fontSize = valueSize(v), lineHeight = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular)
                // (Polish hunt, 16 December 2026) A figure as wide as the row ("10:30 AM – 3:30 PM" at 2.0) left its name a
                // letter or two a line ("Str/on/g/su/n"): where the two do not fit side by side, the figure goes under its name.
                val side = with(density) {
                    val nameW = maxOf(measurer.measure(k, TextStyle(fontSize = 12.5.sp), maxLines = 1).size.width,
                        if (s.isEmpty()) 0 else measurer.measure(s, TextStyle(fontSize = 12.sp).merge(Tabular), maxLines = 1).size.width).toDp()
                    nameW + 12.dp + measurer.measure(v, vStyle, maxLines = 1).size.width.toDp() <= listW
                }
                if (side) Row(Modifier.fillMaxWidth().padding(horizontal = CardInset, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(k, style = TextStyle(fontSize = 12.5.sp), color = Label)
                        if (s.isNotEmpty()) Text(s, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp).merge(Tabular), color = Label)
                    }
                    Text(v, style = vStyle, color = Value, textAlign = TextAlign.End, modifier = Modifier.padding(start = 12.dp))
                } else Column(Modifier.fillMaxWidth().padding(horizontal = CardInset, vertical = 12.dp)) {
                    Text(k, style = TextStyle(fontSize = 12.5.sp), color = Label)
                    if (s.isNotEmpty()) Text(s, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp).merge(Tabular), color = Label)
                    Text(v, style = vStyle, color = Value, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    } else Card(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            pairs.forEachIndexed { i, (k, v, s) ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Color(0x1FFFFFFF)))
                Column(Modifier.weight(1f).padding(horizontal = if (pairs.size > 2) 14.dp else CardInset, vertical = 14.dp)) {
                    Text(k, style = TextStyle(fontSize = 12.5.sp), color = Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(v, style = TextStyle(fontFamily = Plex, fontSize = if (v.length > 10) 15.sp else if (pairs.size > 2 && v.length >= 8) 17.sp else 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
                    if (s.isNotEmpty()) Text(s, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp).merge(Tabular), color = Label, maxLines = 2)
                }
            }
        }
    }
    }
}

/** What else the measure has: the wind's compass and gusts, the air's particles, the day's forecast. [at]: the moment a finger holds on the chart. */
@Composable
private fun Extra(d: Detail, day: LocalDate, r: WeatherReading, units: WxUnits, qibla: Double, at: Long? = null) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily; val j = dl.indexOf(day); val h = r.fc.hourly
    when (d) {
        Detail.TEMP -> if (j >= 0) DetailCard {
            val mm = dl.rain[j]
            DetailGrid(listOf(
                stringResource(R.string.wx_sunrise) to (r.sunDay(day).rise?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                stringResource(R.string.wx_sunset) to (r.sunDay(day).set?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                stringResource(R.string.wx_uv_max) to (if (dl.uvMax[j].isNaN()) "–" else f.number(dl.uvMax[j].roundToInt())),
                stringResource(R.string.wx_wind_max) to units.speed(dl.windMax[j]) + " " + stringResource(speedUnit(units)),
                stringResource(R.string.wx_rain_chance) to f.percent(dl.rainChance[j].let { if (it.isNaN()) 0 else it.roundToInt() }),
                stringResource(R.string.wx_rain_amount) to stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, mm)),
            ))
        }
        Detail.WIND -> WindCard(day, r, units, at)
        Detail.AIR -> r.fc.air?.let { air ->
            if (day == r.today) DetailCard {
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

/** The coming days, each a row: its name, its sign, and the measure as a bar across the days' range. Tapping one opens it. */
@Composable
private fun Week(d: Detail, sp: Spec, day: LocalDate, days: List<LocalDate>, r: WeatherReading, units: WxUnits, onDay: (LocalDate) -> Unit) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily
    class Row_(val date: LocalDate, val lo: Float, val hi: Float, val a: String, val b: String, val c: String = "")
    val rows = days.mapNotNull { dd ->
        val j = dl.indexOf(dd); if (j < 0) return@mapNotNull null
        fun fromHours(share: Boolean = false): Row_? {
            val s = dd.atStartOfDay(zone).toEpochSecond()
            val v = (0..23).map { s + it * 3600L }.filter { sp.covered(it) }.map { sp.series[0].v(it) }.filter { !it.isNaN() }
            if (v.size < 20) return null
            fun w(x: Float) = if (share) f.percentText(sp.num(x)) else sp.num(x)
            return Row_(dd, v.min(), v.max(), w(v.min()), w(v.max()))
        }
        when (d) {
            Detail.TEMP -> Row_(dd, if (dl.low[j].isNaN() || dl.high[j].isNaN()) Float.NaN else units.t(dl.low[j]).toFloat(), units.t(dl.high[j]).toFloat(), units.temp(dl.low[j]), units.temp(dl.high[j]))
            Detail.UV -> Row_(dd, 0f, dl.uvMax[j], "", if (dl.uvMax[j].isNaN()) "–" else f.number(dl.uvMax[j].roundToInt()) + " · " + stringResource(UV_WORDS[uvBand(dl.uvMax[j])]))
            Detail.WIND -> Row_(dd, 0f, dl.windMax[j], "", units.speed(dl.windMax[j]) + " " + stringResource(speedUnit(units)))
            Detail.RAIN -> Row_(dd, 0f, dl.rainChance[j], f.percent(dl.rainChance[j].let { if (it.isNaN()) 0 else it.roundToInt() }),
                stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, dl.rain[j])))
            Detail.SUNSHINE -> Row_(dd, 0f, dl.sunshine[j] / 3600f, "", if (dl.sunshine[j].isNaN()) "–" else stringResource(R.string.wx_sun_hours, f.decimal(String.format(java.util.Locale.ROOT, "%.1f", dl.sunshine[j] / 3600f).removeSuffix(".0"))))
            Detail.SUN -> {
                // (Round 12) The Sun's own days (WeatherReading.sunDay), not the clock's.
                val sd = r.sunDay(dd); val sdPrev = r.sunDay(dd.minusDays(1))
                val len = if (sd.rise != null && sd.set != null) sd.set - sd.rise else 0L
                val prev = if (j > 0 && sdPrev.rise != null && sdPrev.set != null) sdPrev.set - sdPrev.rise else null
                val ch = prev?.let { len - it }
                Row_(dd, Float.NaN, Float.NaN, (sd.rise?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–") + "\n" + (sd.set?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–"),
                    stringResource(R.string.wx_hm, f.number((len / 3600).toInt()), f.number(((len % 3600) / 60).toInt())),
                    ch?.let { (if (it >= 0) "+" else "−") + stringResource(R.string.wx_d_sec, f.number(abs(it).toInt())) } ?: "")
            }
            // (A share of the sky or of the air: the % beside each figure, so a row is not read as degrees.)
            Detail.CLOUDS, Detail.HUMIDITY -> fromHours(share = true)
            else -> fromHours()
        }
    }
    if (rows.isEmpty()) return
    // (A fixed scale where the measure has one, so a moderate day is not drawn as full as an extreme one.)
    val gLo = when (d) { Detail.UV, Detail.RAIN, Detail.SUNSHINE, Detail.HUMIDITY, Detail.AIR, Detail.WIND, Detail.CLOUDS -> 0f; else -> rows.mapNotNull { it.lo.takeIf { v -> !v.isNaN() } }.minOrNull() ?: 0f }
    val top = rows.mapNotNull { it.hi.takeIf { v -> !v.isNaN() } }.maxOrNull() ?: 1f
    val gHi = when (d) { Detail.UV -> maxOf(11f, top); Detail.RAIN, Detail.HUMIDITY, Detail.CLOUDS -> 100f; Detail.SUNSHINE -> maxOf(13f, top); Detail.AIR -> maxOf(150f, top); else -> top }
    // (Polish hunt, 16 December 2026) The day's name and the figures as wide as they need, at least their widths of before
    // (78, 44, 48 dp): with large text "Tomorrow" was cut to "Tomorro" already at 1.3, and the figures lost digits.
    val labels = rows.map { dayLabel(it.date, r, units) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    fun widest(texts: List<String>, style: TextStyle) = with(density) { texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width.toDp() } ?: 0.dp }
    val labelW = maxOf(78.dp, widest(labels, TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)) + 6.dp)
    val aW = maxOf(44.dp, widest(rows.map { it.a }.filter { '\n' !in it }, TextStyle(fontSize = 14.sp).merge(Tabular)) + 2.dp)
    val bW = maxOf(48.dp, widest(rows.map { it.b }, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular)) + 2.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    // (Polish hunt, 16 December 2026) Where the day's name, its sign, the figures and a bar of some length do not fit one
    // line (2.0: the UV's "5 · Moderate" lost its word), the name and the sign go on a line of their own.
    val stacked = labelW + 36.dp + (if (rows.any { it.a.isNotEmpty() }) aW else 0.dp) + 56.dp + bW > maxWidth - CardInset * 2
    Card(padding = 0.dp) {
        Box(Modifier.padding(start = CardInset, end = CardInset, top = DetailInsetV, bottom = 4.dp)) { CardLabel(stringResource(if (d == Detail.SUN) R.string.wx_d_sun_days else R.string.wx_d_next), Glyph.CALENDAR) }
        // (Polish hunt, 16 December 2026) The Sun's rows with large text (1.6 and more): the day and its sky on one line,
        // sunrise over sunset and the day's length on the next; beside one another they were cut ("6:52 AM…", "10 h").
        val sunStacked = d == Detail.SUN && density.fontScale >= 1.6f
        rows.forEachIndexed { k, row ->
            val j = dl.indexOf(row.date)
            val on = row.date == day
            val sunA: @Composable (Modifier) -> Unit = { m ->
                // (The Sun's rows: sunrise over sunset, two short lines rather than one cut short.)
                // (Polish hunt, 16 December 2026) Each time kept whole ("5:29 سہ پہر" broke in two in Urdu at 1.3 and the
                // sunset was lost), set a little smaller where the two do not fit their two lines.
                androidx.compose.foundation.text.BasicText(row.a.replace(' ', '\u00A0'), style = TextStyle(fontSize = 13.5.sp, lineHeight = 17.sp, color = Label).merge(Tabular),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = m,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.5.sp, stepSize = 0.5.sp))
            }
            val sunB: @Composable (Modifier) -> Unit = { m ->
                // (Polish hunt) The day's length takes at most about half the room and wraps there ("10 گھنٹے / 36 منٹ"),
                // so the sunrise and sunset beside it are never squeezed to "ح…" (Urdu at 1.3). Its end stays at the row's end.
                Box(m, contentAlignment = Alignment.CenterEnd) { Column(horizontalAlignment = Alignment.End) {
                    Text(row.b, style = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 2, textAlign = TextAlign.End)
                    if (row.c.isNotEmpty()) Text(row.c, style = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp).merge(Tabular), color = Label, maxLines = 2, textAlign = TextAlign.End)
                } }
            }
            // The measure's figures and its bar across the days' range.
            val figures: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                if (row.a.isNotEmpty()) Text(row.a, style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(aW))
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
                    modifier = if (row.a.isNotEmpty() && d != Detail.RAIN) Modifier.width(bW) else Modifier)
            }
            if (sunStacked) Column(Modifier.fillMaxWidth().clickable { onDay(row.date) }.background(if (on) Color(0x1AFFFFFF) else Color.Transparent)
                .padding(horizontal = CardInset, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(labels[k], style = TextStyle(fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color = Value, maxLines = 1, modifier = Modifier.weight(1f))
                    WeatherSign(r.daySign(j), false, 26.dp)
                }
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    sunA(Modifier.weight(1f)); Spacer(Modifier.width(10.dp)); sunB(Modifier.weight(1f))
                }
            } else if (stacked && !row.lo.isNaN()) Column(Modifier.fillMaxWidth().clickable { onDay(row.date) }.background(if (on) Color(0x1AFFFFFF) else Color.Transparent)
                .padding(horizontal = CardInset, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(labels[k], style = TextStyle(fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color = Value, maxLines = 1, modifier = Modifier.weight(1f))
                    WeatherSign(r.daySign(j), false, 26.dp)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { figures() }
            } else Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { onDay(row.date) }.background(if (on) Color(0x1AFFFFFF) else Color.Transparent).padding(horizontal = CardInset),
                verticalAlignment = Alignment.CenterVertically) {
                Text(labels[k], style = TextStyle(fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color = Value, maxLines = 1, modifier = Modifier.width(labelW))
                WeatherSign(r.daySign(j), false, 26.dp)
                Spacer(Modifier.width(10.dp))
                if (row.lo.isNaN()) {
                    sunA(Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    sunB(Modifier.weight(0.9f))
                } else figures()
            }
        }
        Spacer(Modifier.height(6.dp))
    }
    }
}

private fun heatOf(v: Float, units: WxUnits) = heat(if (units.fahrenheit) (v - 32f) * 5f / 9f else v)

/**
 * (11 December 2026, the owner: "I don't like the wind compass. It's not even showing the degrees ... doesn't even move at
 * all") The wind's card: the compass large ([WindCompass]: the arrow points to where the wind comes from, its bearing
 * and point in the middle), the way it comes from in words and degrees, then its speed, gusts and the day's strongest gust
 * in the units chosen. It follows the moment shown: the finger on the day's chart ([at]), else now (today) or midday (another
 * day), and the arrow turns to each new direction. Shown on every day the forecast covers (until then, today only).
 */
@Composable
private fun WindCard(day: LocalDate, r: WeatherReading, units: WxUnits, at: Long?) {
    val zone = r.zone; val h = r.fc.hourly
    val start = day.atStartOfDay(zone).toEpochSecond()
    val nowT = r.now.epochSecond
    val t = at ?: if (day == r.today) nowT else start + 12 * 3600L
    // Now is the reading's own hour (as the page's words say it); another moment between its hours, the shorter way round.
    val from = if (at == null && day == r.today) r.windFrom else windFromAt(h, t)
    val wind = if (at == null && day == r.today) r.wind else h.at(h.wind, t)
    val gust = if (at == null && day == r.today) r.gusts else h.during(h.gusts, t)
    if (from.isNaN() && wind.isNaN()) return
    val unit = stringResource(speedUnit(units))
    val time = units.time(Instant.ofEpochSecond(t), zone)
    val top = when {
        at == null && day == r.today -> stringResource(R.string.wx_now)
        else -> when (momentOf(t, nowT)) {
            Moment.PAST -> stringResource(R.string.wx_at_earlier, time)
            Moment.NOW -> stringResource(R.string.wx_now)
            Moment.FUTURE -> stringResource(R.string.wx_at_forecast, time)
        }
    }
    val fromWords = if (from.isNaN()) "–" else stringResource(R.string.wx_wind_from, compassWord(from))
    DetailCard {
        CardLabel(top)
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            WindCompass(from, 208.dp, units.f, sway = swayDeg(wind, gust), description = fromWords + listComma(units.f) + windDegrees(units.f, from))
        }
        Text(fromWords + "  ·  " + windDegrees(units.f, from), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 2)
        Spacer(Modifier.height(14.dp))
        val g = (0..23).map { start + it * 3600L }.maxByOrNull { h.during(h.gusts, it).let { v -> if (v.isNaN()) -1f else v } }
            ?.takeIf { !h.during(h.gusts, it).isNaN() }
        DetailGrid(listOfNotNull(
            stringResource(R.string.wx_m_wind) to units.speed(wind) + " " + unit,
            stringResource(R.string.wx_gusts) to units.speed(gust) + " " + unit,
            g?.let { stringResource(R.string.wx_d_gusts_max) + listComma(units.f) + units.time(Instant.ofEpochSecond(it), zone) to units.speed(h.during(h.gusts, it)) + " " + unit },
        ))
    }
}
