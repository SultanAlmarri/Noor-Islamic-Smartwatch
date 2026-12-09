package com.noor.app.ui.weather

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.SunPath
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as DayStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** (0.36) How the weather page writes numbers: °C or °F, km/h or mph, in the app's digits. */
class WxUnits(val f: Formatter, val fahrenheit: Boolean) {
    fun t(c: Float): Int = if (c.isNaN()) 0 else (if (fahrenheit) c * 9f / 5f + 32f else c).roundToInt()   // (NaN: callers show "–"; never throws)
    // (0.36 emulator check) Below zero, held left to right (ltrFigure): in Arabic "-3°" read "3°-".
    fun temp(c: Float): String = if (c.isNaN()) "–" else t(c).let { v -> if (v < 0) com.noor.app.util.ltrFigure(f.number(v) + "°") else f.number(v) + "°" }
    fun speed(kmh: Float): String = if (kmh.isNaN()) "–" else f.number((if (fahrenheit) kmh * 0.621371f else kmh).roundToInt())
    fun dist(km: Float): String = if (km.isNaN()) "–" else f.decimal(String.format(java.util.Locale.ROOT, if (km < 10) "%.1f" else "%.0f", if (fahrenheit) km * 0.621371f else km))
    fun time(t: Instant, zone: ZoneId): String = f.timeAt(t, zone)
}

/** The same temperature is the same colour everywhere on the page: blue when cold, a pale neutral at 22.5 °C, red when very hot. */
fun heat(c: Float): Color {
    val stops = listOf(0f to Color(0xFF6FA8FF), 12f to Color(0xFF7FD3E8), 22.5f to Color(0xFFE9E4CC), 30f to Color(0xFFF7BE5C), 38f to Color(0xFFF2804F), 48f to Color(0xFFC9373F))
    if (c.isNaN()) return stops[2].second
    if (c <= stops.first().first) return stops.first().second
    for (i in 1 until stops.size) if (c <= stops[i].first) {
        val (a, ca) = stops[i - 1]; val (b, cb) = stops[i]
        return lerp(ca, cb, (c - a) / (b - a))
    }
    return stops.last().second
}

@Composable
fun kindWord(k: SkyKind, night: Boolean): String = stringResource(when (k) {
    SkyKind.CLEAR -> if (night) R.string.wx_k_clear_night else R.string.wx_k_clear_day
    SkyKind.PARTLY -> R.string.wx_k_partly; SkyKind.MOSTLY -> R.string.wx_k_mostly; SkyKind.CLOUDY -> R.string.wx_k_cloudy
    SkyKind.FOG -> R.string.wx_k_fog; SkyKind.HAZE -> R.string.wx_k_haze; SkyKind.DRIZZLE -> R.string.wx_k_drizzle
    SkyKind.RAIN -> R.string.wx_k_rain; SkyKind.SHOWERS -> R.string.wx_k_showers; SkyKind.SNOW -> R.string.wx_k_snow
    SkyKind.THUNDER -> R.string.wx_k_thunder; SkyKind.SUNRISE -> R.string.wx_sunrise; SkyKind.SUNSET -> R.string.wx_sunset
})

private val Glass = Color(0x24FFFFFF)
private val GlassEdge = Color(0x2EFFFFFF)
/** (Round 8) Cards are lit glass: brighter at the top, a hairline that catches the light above and fades below. */
internal val GlassTop = Color(0x30FFFFFF)
internal val GlassFoot = Color(0x14FFFFFF)
internal val Label = Color(0xB8FFFFFF)
internal val Value = Color.White

/** The home screen's degrees (top start, mirroring the du'a sign): the sign and the temperature now. */
@Composable
fun WeatherDegrees(r: WeatherReading, units: WxUnits, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val desc = stringResource(R.string.wx_degrees_desc, units.temp(r.temperature))
    Row(
        modifier.clip(CircleShape).background(Color(0x33081530)).border(0.75.dp, GlassEdge, CircleShape)
            .clickable(role = Role.Button, onClickLabel = desc, onClick = com.noor.app.ui.components.withTick(onClick))
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WeatherSign(r.kindNow, r.isNight(r.now), 22.dp)
        Spacer(Modifier.width(6.dp))
        Text(units.temp(r.temperature), style = TextStyle(fontFamily = Plex, fontSize = 17.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Sky.OnSky)
    }
}

/**
 * (Round 11) The way back to the prayer times from the weather, in the degrees' place and capsule (the owner: "Exactly
 * where you put the temperature on the home screen ... put a button in the same place"): the Today tab's sign and the
 * next prayer with its time.
 */
@Composable
fun PrayersChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val desc = stringResource(R.string.wx_back_prayers)
    Row(
        modifier.clip(CircleShape).background(Color(0x33081530)).border(0.75.dp, GlassEdge, CircleShape)
            .clickable(role = Role.Button, onClickLabel = desc, onClick = com.noor.app.ui.components.withTick(onClick))
            .semantics { contentDescription = "$desc, $text" }
            // (Compact: the sign alone, as tall as the degrees' capsule, so it never reaches the locate button beside it.)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_tab_today), null, tint = Sky.OnSky, modifier = Modifier.size(22.dp))
    }
}

/**
 * The weather's words over the sky, start-aligned (Samsung's hero; the place stays where the home screen has it): the
 * temperature, the sky in words, the day's high and low and the feel. [at] is the moment shown (now, or where the sky
 * was dragged to); away from now a pill says so and brings the sky back.
 */
@Composable
fun WeatherHero(r: WeatherReading, units: WxUnits, at: Instant, away: Boolean, onNow: () -> Unit, modifier: Modifier = Modifier) {
    val zone = r.zone
    val day = at.atZone(zone).toLocalDate()
    val i = r.fc.daily.indexOf(day)
    val hi = r.fc.daily.high.getOrElse(i) { Float.NaN }; val lo = r.fc.daily.low.getOrElse(i) { Float.NaN }
    val night = r.isNight(at)
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0x8C050A18), Offset(0f, 2f), 22f)
    // (Round 8) A soft shade behind the words, so they read over bright cloud (the 9 December screens: the condition
    // and the high and low were lost on white cloud).
    Column(modifier.drawBehind {
        drawRect(Brush.radialGradient(listOf(Color(0x47081530), Color(0x00081530)), center = Offset(size.width * 0.32f, size.height * 0.55f), radius = size.maxDimension * 0.85f),
            topLeft = Offset(-size.width * 0.4f, -size.height * 0.3f), size = androidx.compose.ui.geometry.Size(size.width * 1.8f, size.height * 1.6f))
    }) {
        // (The real sky behind is the picture, as in Apple's, Google's and Samsung's: no large drawn sign over it, only a
        // small one beside the words, as Google has it.)
        Text(units.temp(r.temperatureAt(at)), style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Light, fontSize = 76.sp, lineHeight = 80.sp, shadow = shadow).merge(Tabular), color = Sky.OnSky)
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherSign(r.kindAt(at), night, 26.dp)
            Spacer(Modifier.width(8.dp))
            Text(kindWord(r.kindAt(at), night), style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium, shadow = shadow), color = Sky.OnSky)
        }
        Spacer(Modifier.height(2.dp))
        Text("↑" + units.temp(hi) + "  ↓" + units.temp(lo) + "   " + stringResource(R.string.wx_feels, units.temp(r.fc.hourly.at(r.fc.hourly.feelsLike, at.epochSecond))),
            style = TextStyle(fontSize = 16.sp, shadow = shadow).merge(Tabular), color = Sky.OnSkySecondary)
        AnimatedVisibility(away) {
            Row(Modifier.padding(top = 10.dp).clip(CircleShape).background(Color(0x40081530)).border(0.75.dp, GlassEdge, CircleShape)
                .clickable(role = Role.Button, onClick = onNow).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.wx_scrub_pill, units.time(at, zone)), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Sky.OnSky)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.wx_now) + " ›", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFF1E1B8))
            }
        }
    }
}

@Composable
internal fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(GlassTop, GlassFoot)))
        .border(0.75.dp, Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x0FFFFFFF))), shape)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(padding), content = content)
}

@Composable
internal fun CardLabel(text: String, glyph: Glyph? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (glyph != null) { GlyphIcon(glyph); Spacer(Modifier.width(6.dp)) }
        Text(text, style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Label, maxLines = 1)
    }
}

/** (Round 8) The small line drawings beside each card's name (Apple's), in the label's colour. */
internal enum class Glyph { SUN, WIND, DROP, THERMO, EYE, GAUGE, WAVES, RAIN, SUNSHINE, AIR, CALENDAR, MOON, MAP, CLOCK, CLOUD }

@Composable
internal fun GlyphIcon(g: Glyph, size: Dp = 15.dp, color: Color = Label) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension; val w = s * 0.11f; val st = Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * s, y * s)
        when (g) {
            Glyph.SUN, Glyph.SUNSHINE -> {
                drawCircle(color, s * 0.19f, center, style = st)
                for (k in 0 until 8) {
                    val a = k * PI / 4; val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                    drawLine(color, center + Offset(dx * s * 0.33f, dy * s * 0.33f), center + Offset(dx * s * 0.46f, dy * s * 0.46f), w, StrokeCap.Round)
                }
                if (g == Glyph.SUNSHINE) drawCircle(color, s * 0.09f, center)
            }
            Glyph.WIND, Glyph.AIR -> {
                drawPath(Path().apply { moveTo(s * 0.06f, s * 0.36f); lineTo(s * 0.66f, s * 0.36f); cubicTo(s * 0.92f, s * 0.36f, s * 0.92f, s * 0.08f, s * 0.7f, s * 0.12f) }, color, style = st)
                drawPath(Path().apply { moveTo(s * 0.06f, s * 0.62f); lineTo(s * 0.78f, s * 0.62f); cubicTo(s * 1.0f, s * 0.62f, s * 0.98f, s * 0.92f, s * 0.76f, s * 0.88f) }, color, style = st)
                if (g == Glyph.AIR) drawCircle(color, w, o(0.3f, 0.86f))
            }
            Glyph.DROP -> drawPath(Path().apply { moveTo(s * 0.5f, s * 0.08f); cubicTo(s * 0.5f, s * 0.08f, s * 0.84f, s * 0.48f, s * 0.84f, s * 0.64f); cubicTo(s * 0.84f, s * 0.84f, s * 0.68f, s * 0.94f, s * 0.5f, s * 0.94f); cubicTo(s * 0.32f, s * 0.94f, s * 0.16f, s * 0.84f, s * 0.16f, s * 0.64f); cubicTo(s * 0.16f, s * 0.48f, s * 0.5f, s * 0.08f, s * 0.5f, s * 0.08f); close() }, color, style = st)
            Glyph.THERMO -> {
                drawRoundRect(color, o(0.4f, 0.06f), androidx.compose.ui.geometry.Size(s * 0.2f, s * 0.6f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = st)
                drawCircle(color, s * 0.17f, o(0.5f, 0.78f))
            }
            Glyph.EYE -> {
                drawPath(Path().apply { moveTo(s * 0.04f, s * 0.5f); quadraticTo(s * 0.5f, s * 0.04f, s * 0.96f, s * 0.5f); quadraticTo(s * 0.5f, s * 0.96f, s * 0.04f, s * 0.5f); close() }, color, style = st)
                drawCircle(color, s * 0.13f, center)
            }
            Glyph.GAUGE -> {
                drawArc(color, 150f, 240f, false, o(0.08f, 0.12f), androidx.compose.ui.geometry.Size(s * 0.84f, s * 0.84f), style = st)
                drawLine(color, o(0.5f, 0.54f), o(0.7f, 0.3f), w, StrokeCap.Round)
            }
            Glyph.WAVES -> for (k in 0..1) {
                val y = s * (0.38f + 0.3f * k)
                drawPath(Path().apply { moveTo(s * 0.04f, y); cubicTo(s * 0.2f, y - s * 0.16f, s * 0.32f, y - s * 0.16f, s * 0.5f, y); cubicTo(s * 0.68f, y + s * 0.16f, s * 0.8f, y + s * 0.16f, s * 0.96f, y) }, color, style = st)
            }
            Glyph.CALENDAR -> {
                drawRoundRect(color, o(0.1f, 0.18f), androidx.compose.ui.geometry.Size(s * 0.8f, s * 0.72f), androidx.compose.ui.geometry.CornerRadius(s * 0.12f), style = st)
                drawLine(color, o(0.1f, 0.4f), o(0.9f, 0.4f), w); drawLine(color, o(0.32f, 0.06f), o(0.32f, 0.26f), w, StrokeCap.Round); drawLine(color, o(0.68f, 0.06f), o(0.68f, 0.26f), w, StrokeCap.Round)
            }
            Glyph.MOON -> drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference,
                Path().apply { addOval(androidx.compose.ui.geometry.Rect(s * 0.08f, s * 0.08f, s * 0.92f, s * 0.92f)) },
                Path().apply { addOval(androidx.compose.ui.geometry.Rect(s * 0.34f, s * -0.04f, s * 1.1f, s * 0.72f)) }), color)
            Glyph.MAP -> drawPath(Path().apply {
                moveTo(s * 0.06f, s * 0.22f); lineTo(s * 0.36f, s * 0.1f); lineTo(s * 0.64f, s * 0.22f); lineTo(s * 0.94f, s * 0.1f)
                lineTo(s * 0.94f, s * 0.78f); lineTo(s * 0.64f, s * 0.9f); lineTo(s * 0.36f, s * 0.78f); lineTo(s * 0.06f, s * 0.9f); close()
                moveTo(s * 0.36f, s * 0.1f); lineTo(s * 0.36f, s * 0.78f); moveTo(s * 0.64f, s * 0.22f); lineTo(s * 0.64f, s * 0.9f)
            }, color, style = st)
            Glyph.CLOUD -> drawPath(Path().apply {
                moveTo(s * 0.24f, s * 0.78f); lineTo(s * 0.76f, s * 0.78f)
                cubicTo(s * 0.98f, s * 0.78f, s * 0.98f, s * 0.46f, s * 0.76f, s * 0.46f)
                cubicTo(s * 0.72f, s * 0.2f, s * 0.36f, s * 0.18f, s * 0.32f, s * 0.44f)
                cubicTo(s * 0.06f, s * 0.42f, s * 0.04f, s * 0.78f, s * 0.24f, s * 0.78f); close()
            }, color, style = st)
            Glyph.CLOCK -> { drawCircle(color, s * 0.42f, center, style = st); drawLine(color, center, o(0.5f, 0.24f), w, StrokeCap.Round); drawLine(color, center, o(0.7f, 0.6f), w, StrokeCap.Round) }
            Glyph.RAIN -> for (k in 0..2) drawLine(color, o(0.28f + 0.24f * k, 0.12f + 0.08f * (k % 2)), o(0.16f + 0.24f * k, 0.76f + 0.08f * (k % 2)), w, StrokeCap.Round)
        }
    }
}

/**
 * (Round 8) The page's colours under the cards: the sky's mood at [at] carried down the page, as Apple's backgrounds
 * follow the weather: blue by day, slate under cloud and rain, ochre in dust, mauve at dawn and dusk, the night's blue.
 * Four stops: clear where the land meets the cards, then three tones deepening downwards.
 */
fun weatherMood(r: WeatherReading, at: Instant): List<Color> {
    val t = at.epochSecond
    val twilight = r.fc.daily.sunrise.any { abs(t - it) < 50 * 60 } || r.fc.daily.sunset.any { abs(t - it) < 50 * 60 }
    val night = r.isNight(at)
    val k = r.kindAt(at)
    val grey = k == SkyKind.CLOUDY || k == SkyKind.FOG || k == SkyKind.DRIZZLE || k == SkyKind.RAIN || k == SkyKind.SHOWERS || k == SkyKind.THUNDER || k == SkyKind.SNOW
    val dust = k == SkyKind.HAZE
    val tones = when {
        twilight -> listOf(0xFF6E5A86, 0xFF473F6B, 0xFF262848)
        night && (grey || dust) -> listOf(0xFF2A2C38, 0xFF1A1C26, 0xFF101219)
        night -> listOf(0xFF142340, 0xFF0C1528, 0xFF080F1E)
        dust -> listOf(0xFF9C7B52, 0xFF6E5638, 0xFF3F3122)
        grey -> listOf(0xFF5D6E82, 0xFF425264, 0xFF2A3644)
        else -> listOf(0xFF4E7FB2, 0xFF34618F, 0xFF223F63)
    }.map { Color(it) }
    return listOf(tones[0].copy(alpha = 0f)) + tones
}

/**
 * The weather page under the sky, in the order the best apps use (docs/briefs/036_WEATHER_DESIGN.md, rounds 4 and 5):
 * the day in a line over the hours (the prayers among them), insights, yesterday and the days, the Sun, the Moon, the
 * details, and where it comes from.
 */
@Composable
fun WeatherCards(
    r: WeatherReading, units: WxUnits, at: Instant, point: GeoPoint, qibla: Double, hijri: String,
    onOpenMoon: (() -> Unit)?, modifier: Modifier = Modifier, onOpenMap: (() -> Unit)? = null, hijriAdjust: Int = 0,
) {
    // (Round 10) Every card opens a page of its own.
    var opened by remember(r.today) { mutableStateOf<Opened?>(null) }
    val open: (Detail, LocalDate) -> Unit = { d, day -> opened = Opened(d, day) }
    opened?.let { o -> DetailSheet(o, r, units, point, qibla, hijriAdjust, onDay = { day -> opened = o.copy(day = day) }, onClose = { opened = null }, onFindMoon = onOpenMoon) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The order the best apps agree on (their real screens, round 6 of the brief): what is coming that matters
        // first, and only when it does (Google's "Rain starting soon", CARROT's and Mercury's next rain, the warnings);
        // the day in a line over its hours; Samsung's small swiped notes; the days; the details, most useful first;
        // then the Sun and the Moon (after the details, as Samsung and Apple have them); where it comes from.
        OfficialWarningsCard(units, r.zone)   // (0.36 official warnings: OfficialCards.kt)
        Urgent(r, units) { open(it, r.today) }
        // (0.36, weather alerts) Thunder, fog, heat and wind, as the notifications say them; a notification's tap opens its detail.
        WeatherAlertNotes(r, units) { open(it, r.today) }
        FogAlert(r, units, point) { open(Detail.VISIBILITY, r.today) }   // (0.36 fog: FogViews.kt)
        HoursCard(r, units, at) { open(it, r.today) }
        if (onOpenMap != null) com.noor.app.ui.weather.map.WeatherMapCard(point, units, onOpenMap)
        DaysCard(r, units) { open(Detail.TEMP, it) }
        OfficialForecastCard(units, r.zone)   // (0.36 official forecast, WMO WWIS: OfficialCards.kt)
        Details(r, units, qibla) { open(it, r.today) }
        SunCard(r, units, point) { open(Detail.SUN, r.today) }
        // (Round 13) The Moon card opens the weather's own Moon page (its "Find the Moon" leads on to the Moon page's compass).
        MoonCard(r, units, point, hijri) { open(Detail.MOON, r.today) }
        Text(stringResource(R.string.wx_sources) + "\n" + updatedLine(r, units),
            style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp), color = Color(0x99FFFFFF), modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
    }
}

@Composable
internal fun prayerName(f: Formatter, p: Prayer, t: Instant, zone: ZoneId) = f.prayerNameShort(p, t.atZone(zone).toLocalDate())

/** What the hours show (Apple's, The Weather Channel's, CARROT's and AccuWeather's switch over their hours). */
private enum class Layer { TEMP, RAIN, WIND, AIR }

internal val RainBlue = Color(0xFF8CC8FF)

/** The air's colour for a US AQI: the scale every app uses, green to maroon. */
internal fun aqiColor(a: Float): Color = when {
    a.isNaN() -> Color(0x33FFFFFF); a <= 50 -> Color(0xFF5BD06A); a <= 100 -> Color(0xFFF2D64B); a <= 150 -> Color(0xFFF29A3C)
    a <= 200 -> Color(0xFFE5484D); a <= 300 -> Color(0xFF9B59D0); else -> Color(0xFF8E2346)
}
internal fun aqiBand(a: Float): Int = when { a.isNaN() -> -1; a <= 50 -> 0; a <= 100 -> 1; a <= 150 -> 2; a <= 200 -> 3; a <= 300 -> 4; else -> 5 }
internal val AQI_WORDS = listOf(R.string.wx_aqi_0, R.string.wx_aqi_1, R.string.wx_aqi_2, R.string.wx_aqi_3, R.string.wx_aqi_4, R.string.wx_aqi_5)
internal val AQI_ADVICE = listOf(R.string.wx_aqi_adv_0, R.string.wx_aqi_adv_1, R.string.wx_aqi_adv_2, R.string.wx_aqi_adv_3, R.string.wx_aqi_adv_4, R.string.wx_aqi_adv_5)

@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(text, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = if (selected) Color(0xFF1B2B44) else Value, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(if (selected) Color(0xFFF1E1B8) else Color(0x22FFFFFF))
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp))
}

/** Label and value pairs, two to a row (Mercury's hour and day details). */
@Composable
internal fun DetailGrid(pairs: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pairs.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (k, v) ->
                    Column(Modifier.weight(1f)) {
                        Text(k, style = TextStyle(fontSize = 12.sp), color = Label, maxLines = 1)
                        Text(v, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 1)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun speedUnit(units: WxUnits) = if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh

/** One hour's details, as Mercury opens them on a touch. */
@Composable
private fun hourPairs(r: WeatherReading, units: WxUnits, t: Instant): List<Pair<String, String>> {
    val f = units.f; val h = r.fc.hourly; val s = t.epochSecond; val idx = h.hourOf(s)
    val air = r.fc.air
    return buildList {
        add(stringResource(R.string.wx_feels_title) to units.temp(h.at(h.feelsLike, s)))
        add(stringResource(R.string.wx_rain_chance) to pct(f, h.rainChance.getOrElse(idx) { 0f }, "%"))
        add(stringResource(R.string.wx_wind) to units.speed(h.at(h.wind, s)) + " " + stringResource(speedUnit(units)) + " " + compassWord(h.windFrom.getOrElse(idx) { 0f }))
        add(stringResource(R.string.wx_gusts) to units.speed(h.at(h.gusts, s)) + " " + stringResource(speedUnit(units)))
        add(stringResource(R.string.wx_humidity) to pct(f, h.at(h.humidity, s), "%"))
        add(stringResource(R.string.wx_uv) to pct(f, h.uv.getOrElse(idx) { 0f }))
        add(stringResource(R.string.wx_clouds) to pct(f, h.cloud.getOrElse(idx) { 0f }, "%"))
        if (air != null) add(stringResource(R.string.wx_air) to air.at(air.usAqi, s).let { if (it.isNaN()) "–" else f.number(it.roundToInt()) })
    }
}

/**
 * The day's line, then the hours: an hour, now, or a prayer (its own column, at its minute, as the best apps put
 * sunset). A switch over them shows the temperature, the rain, the wind or the air; a touch on a column opens its details.
 */
@Composable
private fun HoursCard(r: WeatherReading, units: WxUnits, at: Instant, onOpen: (Detail) -> Unit) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly; val air = r.fc.air
    val cols = remember(r) { r.columns(30) }
    val temps = cols.map { r.temperatureAt(it.at) }
    val wet = cols.any { r.rainChanceAt(it.at) >= 20f }
    var layer by rememberSaveable { mutableStateOf(Layer.TEMP) }
    val layers = listOfNotNull(Layer.TEMP, Layer.RAIN, Layer.WIND, if (air != null) Layer.AIR else null)
    val colW = 58.dp
    var picked by remember(r) { mutableStateOf<Int?>(null) }
    val shownIdx = cols.indexOfLast { it.at <= at }.coerceAtLeast(0)
    val band = hoursBand(r, cols)   // (Plan 036 places) the forecast's confidence, ConfidenceUi.kt
    Card(Modifier.animateContentSize(), padding = 0.dp) {
        // (Round 13) The day's line opens the page of what the hours show (the conditions, the rain, the wind, the air).
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_d_open)) {
            onOpen(when (layer) { Layer.TEMP -> Detail.TEMP; Layer.RAIN -> Detail.RAIN; Layer.WIND -> Detail.WIND; Layer.AIR -> Detail.AIR })
        }.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lineText(r, units), style = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp), color = Value, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            layers.forEach { l ->
                Chip(stringResource(when (l) { Layer.TEMP -> R.string.wx_layer_temp; Layer.RAIN -> R.string.wx_layer_rain; Layer.WIND -> R.string.wx_layer_wind; Layer.AIR -> R.string.wx_layer_air }), l == layer) { layer = l }
            }
        }
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            val lo = temps.filterNot { it.isNaN() }.minOrNull() ?: 0f; val hi = temps.filterNot { it.isNaN() }.maxOrNull() ?: 1f
            val lineTop = 74.dp; val lineH = 26.dp
            if (layer == Layer.TEMP) Canvas(Modifier.width(colW * cols.size).height(lineTop + lineH + 8.dp).mirrorRtl()) {
                val w = colW.toPx(); val y0 = lineTop.toPx(); val hh = lineH.toPx()
                fun pt(i: Int) = Offset(w * i + w / 2, y0 + hh * (1f - if (hi - lo < 0.5f) 0.5f else (temps[i] - lo) / (hi - lo)))
                confidenceBand(band, temps, w, y0, hh, lo, hi)
                // (Round 8) The line stands on a soft fill of its own colours, fading down to the numbers.
                val fill = Path(); var started = false
                for (i in cols.indices) { if (temps[i].isNaN()) continue; val q = pt(i); if (!started) { fill.moveTo(q.x, y0 + hh + 10.dp.toPx()); fill.lineTo(q.x, q.y); started = true } else fill.lineTo(q.x, q.y) }
                if (started) {
                    val lastI = cols.indices.last { !temps[it].isNaN() }
                    fill.lineTo(pt(lastI).x, y0 + hh + 10.dp.toPx()); fill.close()
                    drawPath(fill, Brush.verticalGradient(listOf(heat((lo + hi) / 2).copy(alpha = 0.32f), Color.Transparent), y0 - 4.dp.toPx(), y0 + hh + 10.dp.toPx()))
                }
                for (i in 0 until cols.size - 1) {
                    if (temps[i].isNaN() || temps[i + 1].isNaN()) continue
                    drawLine(Brush.linearGradient(listOf(heat(temps[i]), heat(temps[i + 1])), pt(i), pt(i + 1)), pt(i), pt(i + 1), 3.5.dp.toPx(), StrokeCap.Round)
                }
                for (i in cols.indices) if (!temps[i].isNaN()) drawCircle(if (i == shownIdx) Color(0xFFF1E1B8) else heat(temps[i]), if (i == shownIdx) 4.5.dp.toPx() else 2.5.dp.toPx(), pt(i))
            }
            Row(Modifier.padding(top = 4.dp)) {
                cols.forEachIndexed { i, c ->
                    val isPrayer = c.kind == WeatherReading.Column.Kind.PRAYER || c.kind == WeatherReading.Column.Kind.SUNRISE
                    val label = when (c.kind) {
                        WeatherReading.Column.Kind.NOW -> stringResource(R.string.wx_now)
                        WeatherReading.Column.Kind.HOUR -> units.time(c.at, zone).let { t -> if (' ' in t) t.substringBefore(':') + " " + t.substringAfterLast(' ') else t.substringBefore(':') }
                        else -> prayerName(f, c.prayer!!, c.at, zone)
                    }
                    val s = c.at.epochSecond; val idx = h.hourOf(s)
                    Column(
                        Modifier.width(colW).padding(vertical = 6.dp)
                            .then(if (isPrayer || picked == i) Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (picked == i) Color(0x38FFFFFF) else Color(0x1FFFFFFF)) else Modifier)
                            .clickable { picked = if (picked == i) null else i }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = if (isPrayer) FontWeight.SemiBold else FontWeight.Normal), color = if (isPrayer) Value else Label, maxLines = 1)
                        if (isPrayer) Text(units.time(c.at, zone).substringBefore(' '), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label, maxLines = 1)
                        else Spacer(Modifier.height(14.dp))
                        Spacer(Modifier.height(4.dp))
                        WeatherSign(r.kindAt(c.at), r.isNight(c.at), 28.dp)
                        when (layer) {
                            Layer.TEMP -> {
                                Spacer(Modifier.height(lineH + 10.dp))
                                Text(units.temp(temps[i]), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
                                if (wet) {
                                    val rc = r.rainChanceAt(c.at)
                                    Text(if (rc >= 20f) f.number((rc / 10f).roundToInt() * 10) + "%" else " ", style = TextStyle(fontSize = 11.sp).merge(Tabular), color = RainBlue)
                                }
                            }
                            Layer.RAIN -> {
                                // The chance as a bar (CARROT's and Google's), the chance under it, and the amount when any falls.
                                val rc = h.rainChance.getOrElse(idx) { 0f }.let { if (it.isNaN()) 0f else it }
                                val mm = h.rain.getOrElse(idx) { 0f }.let { if (it.isNaN()) 0f else it }
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.height(lineH + 18.dp).width(12.dp), contentAlignment = Alignment.BottomCenter) {
                                    Box(Modifier.fillMaxWidth().fillMaxHeight((rc / 100f).coerceIn(0.04f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(RainBlue.copy(alpha = if (rc < 20f) 0.35f else 1f)))
                                }
                                Text(f.number((rc / 10f).roundToInt() * 10) + "%", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = if (rc >= 20f) RainBlue else Label)
                                Text(if (mm >= 0.1f) stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, f.decimal(String.format(java.util.Locale.ROOT, if (units.fahrenheit) "%.2f" else "%.1f", if (units.fahrenheit) mm / 25.4f else mm))) else " ",
                                    style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label)
                            }
                            Layer.WIND -> {
                                // The way it blows, its speed, and the gusts (Today Weather's and Windy's hours).
                                val from = h.windFrom.getOrElse(idx) { 0f }
                                Spacer(Modifier.height(10.dp))
                                Canvas(Modifier.size(26.dp)) {
                                    rotate(from + 180f) {
                                        val c0 = center; val rr = size.minDimension / 2
                                        drawPath(Path().apply { moveTo(c0.x, c0.y - rr); lineTo(c0.x + rr * 0.55f, c0.y + rr * 0.75f); lineTo(c0.x, c0.y + rr * 0.35f); lineTo(c0.x - rr * 0.55f, c0.y + rr * 0.75f); close() }, Color.White)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(units.speed(h.at(h.wind, s)), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
                                Text(units.speed(h.at(h.gusts, s)), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label)
                            }
                            Layer.AIR -> {
                                val a = air?.at(air.usAqi, s) ?: Float.NaN
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.height(lineH + 18.dp).width(12.dp), contentAlignment = Alignment.BottomCenter) {
                                    Box(Modifier.fillMaxWidth().fillMaxHeight(if (a.isNaN()) 0.04f else (a / 300f).coerceIn(0.06f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(aqiColor(a)))
                                }
                                Text(if (a.isNaN()) "–" else f.number(a.roundToInt()), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
                                Text(" ", style = TextStyle(fontSize = 11.sp))
                            }
                        }
                    }
                }
            }
        }
        // (Mercury: a touch on an hour opens all of it, in a small grid.)
        AnimatedVisibility(picked != null) {
            val c = cols.getOrNull(picked ?: 0) ?: return@AnimatedVisibility
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)) {
                Text(units.time(c.at, zone) + " · " + kindWord(r.kindAt(c.at), r.isNight(c.at)), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value)
                Spacer(Modifier.height(10.dp))
                DetailGrid(hourPairs(r, units, c.at))
            }
        }
        if (picked == null) Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun lineText(r: WeatherReading, units: WxUnits): String {
    val f = units.f
    val line = remember(r) { r.line() }
    val main = when (line) {
        is WeatherReading.Line.Day -> stringResource(R.string.wx_line_day, kindWord(line.kind, false), units.temp(line.peak), f.prayerName(line.near))
        is WeatherReading.Line.Night -> stringResource(R.string.wx_line_night, kindWord(line.kind, true), units.temp(line.byFajr))
    }
    val spell = when (line) { is WeatherReading.Line.Day -> line.spell; is WeatherReading.Line.Night -> line.spell }
    val said = remember(r) { r.insights().any { it.urgent() } }
    val more = spell?.takeIf { !said }?.let { s ->
        val whenText = s.after?.let { stringResource(R.string.wx_after, f.prayerName(it)) } ?: stringResource(R.string.wx_before_fajr)
        stringResource(if (s.kind == SkyKind.RAIN) R.string.wx_line_rain else R.string.wx_line_dust, whenText)
    }
    return if (more == null) main else "$main $more"
}

private fun WeatherReading.Insight.urgent() = this is WeatherReading.Insight.Rain || this is WeatherReading.Insight.Dust

/**
 * Rain or dust on its way (or here), above the hours, and only when there is some: what it is and when, then the
 * coming twelve hours as bars (Google's "Rain starting soon", CARROT's and Mercury's rain bars, AccuWeather's air bars).
 */
@Composable
private fun Urgent(r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val items = remember(r) { r.insights().filter { it.urgent() } }
    if (items.isEmpty()) return
    val zone = r.zone; val h = r.fc.hourly; val air = r.fc.air
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0x33F1B860)).border(1.dp, Color(0x80F1C878), shape).padding(bottom = 12.dp)) {
        items.forEach { item ->
          // (Round 11) Each alert opens its own page: rain's, or the air's for dust.
          Column(Modifier.fillMaxWidth().clickable { onOpen(if (item is WeatherReading.Insight.Rain) Detail.RAIN else Detail.AIR) }) {
            InsightRow(item, r, units)
            val start = r.now.epochSecond / 3600 * 3600
            // (From now to the end of the spell, at least twelve hours and at most a day, so all of it shows.)
            val end = when (item) { is WeatherReading.Insight.Dust -> item.until.epochSecond; is WeatherReading.Insight.Rain -> item.from.epochSecond + 3 * 3600L; else -> start }
            val n = (((end - start) / 3600L).toInt() + 2).coerceIn(12, 24)
            val dusts = (0 until n).map { k -> (air?.at(air.dust, start + k * 3600L) ?: 0f).let { if (it.isNaN()) 0f else it } }
            val top = maxOf(150f, (dusts.maxOrNull() ?: 0f) * 1.1f)
            val bars = (0 until n).map { k ->
                val t = start + k * 3600L
                when (item) {
                    is WeatherReading.Insight.Rain -> h.rainChance.getOrElse(h.hourOf(t)) { 0f }.let { if (it.isNaN()) 0f else it }.let { (it / 100f) to (if (it >= 40f) RainBlue else RainBlue.copy(alpha = 0.4f)) }
                    else -> dusts[k].let { d -> (d / top).coerceIn(0f, 1f) to when { d >= 200f -> Color(0xFFE5804D); d >= WeatherReading.DUSTY -> Color(0xFFF1B860); else -> Color(0x40F1C878) } }
                }
            }
            Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                // (Each hour in a faint track of its own, so a calm hour reads as calm, not as a gap: round 9.)
                bars.forEach { (v, col) ->
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(0x1AFFFFFF)), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(v.coerceIn(0.08f, 1f)).background(col))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, n / 2, n - 1).forEach { k ->
                    Text(if (k == 0) stringResource(R.string.wx_now) else units.time(Instant.ofEpochSecond(start + k * 3600L), zone),
                        style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label)
                }
            }
          }
        }
    }
}

/** The gentler notes (the sunset beside Maghrib, tomorrow against today), swiped, as Samsung's small card with page dots. */
@Composable
private fun Notes(r: WeatherReading, units: WxUnits) {
    val items = remember(r) { r.insights().filter { it is WeatherReading.Insight.Sunset || it is WeatherReading.Insight.Tomorrow } }
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    Card(padding = 0.dp) {
        HorizontalPager(pager, Modifier.fillMaxWidth()) { i -> InsightRow(items[i], r, units) }
        if (items.size > 1) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(items.size) { i -> Box(Modifier.padding(horizontal = 3.dp).size(6.dp).clip(CircleShape).background(if (i == pager.currentPage) Value else Color(0x55FFFFFF))) }
        }
    }
}

@Composable
private fun InsightRow(item: WeatherReading.Insight, r: WeatherReading, units: WxUnits) {
    val f = units.f; val zone = r.zone
            val (kind, title, value) = when (val it = item) {
                is WeatherReading.Insight.Rain -> Triple(SkyKind.RAIN, stringResource(R.string.wx_ins_rain), stringResource(R.string.wx_ins_rain_v, f.number(it.chance) + "%", units.time(it.from, zone)))
                is WeatherReading.Insight.Dust -> Triple(SkyKind.HAZE, stringResource(R.string.wx_ins_dust),
                    if (it.now) stringResource(R.string.wx_ins_dust_now, units.time(it.until, zone)) else stringResource(R.string.wx_ins_dust_v, units.time(it.from, zone), units.time(it.until, zone)))
                is WeatherReading.Insight.Uv -> Triple(SkyKind.CLEAR, stringResource(R.string.wx_ins_uv), stringResource(R.string.wx_ins_uv_v, units.time(it.from, zone), units.time(it.until, zone)))
                is WeatherReading.Insight.Sunset -> Triple(SkyKind.SUNSET, stringResource(R.string.wx_sunset),
                    stringResource(R.string.wx_ins_sunset_v, units.time(it.at, zone), f.number(((it.maghrib.epochSecond - it.at.epochSecond) / 60).toInt().coerceAtLeast(0))))
                is WeatherReading.Insight.Tomorrow -> {
                    val base = when {
                        it.warmer == 0 -> stringResource(R.string.wx_ins_same)
                        it.warmer < 0 -> stringResource(R.string.wx_ins_cooler, f.number(abs(units.t(it.warmer.toFloat()) - units.t(0f))) + "°")
                        else -> stringResource(R.string.wx_ins_warmer, f.number(abs(units.t(it.warmer.toFloat()) - units.t(0f))) + "°")
                    }
                    Triple(SkyKind.PARTLY, stringResource(R.string.wx_ins_tomorrow), if (it.windy) stringResource(R.string.wx_ins_windy, base) else base)
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                WeatherSign(kind, false, 28.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Label)
                    Text(value, style = TextStyle(fontSize = 15.5.sp).merge(Tabular), color = Value)
                }
            }
}

/**
 * Yesterday, today and six more; the rest of the fifteen behind a button. One shared scale for the range bars, now's
 * dot on today's (Apple's). A touch on a day opens its details (Mercury's, Apple's).
 */
@Composable
private fun DaysCard(r: WeatherReading, units: WxUnits, onDay: (LocalDate) -> Unit) {
    val f = units.f; val zone = r.zone; val dl = r.fc.daily
    val days = remember(r) { r.days() }
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) days else days.take(8)
    val lo = days.minOf { if (it.low.isNaN()) 99f else it.low }; val hi = days.maxOf { if (it.high.isNaN()) -99f else it.high }
    val nowT = r.temperature
    // (Round 9) Tomorrow against today heads the days, in place of a thin card of its own.
    val tomorrow = remember(r) { r.insights().filterIsInstance<WeatherReading.Insight.Tomorrow>().firstOrNull() }
    Card(Modifier.animateContentSize(), padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CardLabel(stringResource(R.string.wx_days_title), Glyph.CALENDAR)
            if (tomorrow != null) {
                val base = when {
                    tomorrow.warmer == 0 -> stringResource(R.string.wx_ins_same)
                    tomorrow.warmer < 0 -> stringResource(R.string.wx_ins_cooler, f.number(abs(units.t(tomorrow.warmer.toFloat()) - units.t(0f))) + "°")
                    else -> stringResource(R.string.wx_ins_warmer, f.number(abs(units.t(tomorrow.warmer.toFloat()) - units.t(0f))) + "°")
                }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.wx_ins_tomorrow) + ": " + (if (tomorrow.windy) stringResource(R.string.wx_ins_windy, base) else base),
                    style = TextStyle(fontSize = 13.5.sp).merge(Tabular), color = Value, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
            }
        }
        shown.forEach { d ->
            val name = when {
                d.yesterday -> stringResource(R.string.wx_yesterday)
                d.today -> stringResource(R.string.wx_today)
                else -> d.date.dayOfWeek.getDisplayName(DayStyle.SHORT, f.locale)
            }
            val dim = if (d.yesterday) 0.55f else 1f
            val conf = confidenceDay(r, d.date)   // (Plan 036 places) ConfidenceUi.kt
            Row(Modifier.fillMaxWidth().height(50.dp).clickable(enabled = !d.yesterday) { onDay(d.date) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = TextStyle(fontSize = 15.sp, fontWeight = if (d.today) FontWeight.SemiBold else FontWeight.Normal), color = Value.copy(alpha = dim), modifier = Modifier.width(84.dp), maxLines = 1)
                Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    WeatherSign(d.dayKind, false, 26.dp)
                    if (d.rainChance >= 10f) Text(f.number((d.rainChance / 10f).roundToInt() * 10) + "%", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = RainBlue)
                }
                Spacer(Modifier.width(10.dp))
                Text(units.temp(d.low), style = TextStyle(fontSize = 15.sp).merge(Tabular), color = Label.copy(alpha = Label.alpha * dim), modifier = Modifier.width(38.dp), textAlign = TextAlign.End)
                Canvas(Modifier.weight(1f).height(6.dp).padding(horizontal = 8.dp).mirrorRtl()) {
                    val w = size.width; val span = (hi - lo).coerceAtLeast(1f)
                    drawLine(Color(0x22FFFFFF), Offset(0f, size.height / 2), Offset(w, size.height / 2), size.height, StrokeCap.Round)
                    if (!d.yesterday) confidenceHalo(conf, d.low, d.high, lo, span)
                    if (!d.low.isNaN() && !d.high.isNaN()) {
                        val a = w * (d.low - lo) / span; val b = w * (d.high - lo) / span
                        drawLine(Brush.horizontalGradient(listOf(heat(d.low), heat(d.high)), a, b.coerceAtLeast(a + 1f)), Offset(a, size.height / 2), Offset(b.coerceAtLeast(a + 1f), size.height / 2), size.height, StrokeCap.Round, alpha = dim)
                        if (d.today && !nowT.isNaN()) drawCircle(Color.White, size.height * 0.85f, Offset(w * ((nowT - lo) / span).coerceIn(0f, 1f), size.height / 2))
                    }
                }
                Text(units.temp(d.high), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value.copy(alpha = dim), modifier = Modifier.width(38.dp))
            }
            ConfidenceLine(r, units, d.date, Modifier.padding(start = 16.dp + 84.dp, end = 16.dp))
        }
        if (days.size > 8) Text(if (all) stringResource(R.string.wx_fewer) else stringResource(R.string.wx_15d, f.number(days.size - 1)), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Color(0xFFF1E1B8),
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { all = !all }.padding(16.dp), textAlign = TextAlign.Center)
    }
}

/**
 * (Round 10) The Sun's real height through the day where the prayers are for (Minhad's own Sun, the one the prayer times
 * come from), from an hour before Fajr to an hour after Isha: the horizon across, the day's arc in gold, the night
 * below it dim, and each prayer a mark where the Sun is at its time, named underneath in two rows (Fajr and Shuruq are
 * close). Sunrise, the day's length and sunset (with Maghrib) under it. Tapping it opens the Sun's page.
 */
@Composable
private fun SunCard(r: WeatherReading, units: WxUnits, point: GeoPoint, onClick: () -> Unit) {
    val f = units.f; val zone = r.zone
    // (Round 12) The Sun's own day, not the clock's: see WeatherReading.sunDay.
    val sd = r.sun
    val rise = sd.rise; val set = sd.set
    val today = sd.prayers
    val a = (today.firstOrNull { it.first == Prayer.FAJR }?.second?.epochSecond ?: (sd.noon - 8 * 3600)) - 80 * 60
    val b = (today.firstOrNull { it.first == Prayer.ISHA }?.second?.epochSecond ?: (sd.noon + 8 * 3600)) + 80 * 60
    val track = remember(a, b, point) { (0..96).map { k -> val t = a + (b - a) * k / 96; t to SunPath.elevation(Instant.ofEpochSecond(t), point).toFloat() } }
    val top = maxOf(30f, track.maxOf { it.second }); val bottom = minOf(-12f, track.minOf { it.second })
    val maghrib = today.firstOrNull { it.first == Prayer.MAGHRIB }?.second
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    fun fx(t: Long) = ((t - a).toFloat() / (b - a)).coerceIn(0f, 1f)
    Card(onClick = onClick) {
        CardLabel(stringResource(R.string.wx_sun_title), Glyph.SUN)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp).height(150.dp)) {
            val wDp = maxWidth; val chartH = 104.dp; val horizonFrac = top / (top - bottom)
            Canvas(Modifier.fillMaxWidth().height(chartH)) {
                val w = size.width; val h = size.height
                fun X(fr: Float) = w * (if (rtl) 1f - fr else fr)
                fun Y(e: Float) = h * (top - e) / (top - bottom)
                val y0 = Y(0f)
                // The sky above the horizon, faintly lit; the horizon.
                drawRect(Brush.verticalGradient(listOf(Color(0x00FFCC57), Color(0x14FFCC57)), 0f, y0), Offset.Zero, androidx.compose.ui.geometry.Size(w, y0))
                drawLine(Color(0x59FFFFFF), Offset(0f, y0), Offset(w, y0), 1.dp.toPx())
                val pts = track.map { (t, e) -> Offset(X(fx(t)), Y(e)) }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                // Below the horizon dim and dashed, above it gold (clipped at the horizon).
                clipRect(top = y0) { drawPath(path, Color(0x40FFFFFF), style = Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))) }
                clipRect(bottom = y0) {
                    val fill = Path().apply { addPath(path); lineTo(pts.last().x, y0); lineTo(pts.first().x, y0); close() }
                    drawPath(fill, Brush.verticalGradient(listOf(Color(0x47FFCC57), Color(0x0AFFCC57)), 0f, y0))
                    drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB23F)), 0f, y0), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
                // The prayers on the Sun's path.
                today.forEach { (_, t) ->
                    val e = SunPath.elevation(t, point).toFloat(); val o = Offset(X(fx(t.epochSecond)), Y(e))
                    drawCircle(Color(0xFF1B2B44), 4.5.dp.toPx(), o); drawCircle(Color(0xFFF1C878), 3.dp.toPx(), o)
                }
                // The Sun now.
                val now = r.now.epochSecond
                if (now in a..b) {
                    val e = SunPath.elevation(r.now, point).toFloat(); val o = Offset(X(fx(now)), Y(e))
                    if (e > -1f) { drawCircle(Color(0x40FFCC57), 13.dp.toPx(), o); drawCircle(Color(0x66FFCC57), 9.dp.toPx(), o); drawCircle(Color(0xFFFFE08A), 6.dp.toPx(), o) }
                    else { drawCircle(Color(0x33FFFFFF), 7.dp.toPx(), o); drawCircle(Color(0xCCFFFFFF), 4.dp.toPx(), o) }
                }
            }
            today.forEachIndexed { k, (p, t) ->
                val x = wDp * (if (rtl) 1f - fx(t.epochSecond) else fx(t.epochSecond))
                Column(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset(x = (x - 36.dp).coerceIn(0.dp, wDp - 72.dp), y = chartH + 2.dp + (if (k % 2 == 0) 0.dp else 22.dp)).width(72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(prayerName(f, p, t, zone) + " " + units.time(t, zone).substringBefore(' '), style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium).merge(Tabular),
                        color = if (p.isPrayer) Color(0xFFF1C878) else Label, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) { CardLabel(stringResource(R.string.wx_sunrise)); Text(rise?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
            val len = if (rise != null && set != null) ((set - rise) / 60).toInt() else -1
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                CardLabel(stringResource(R.string.wx_daylight, "").trim())
                Text(if (len < 0) "–" else stringResource(R.string.wx_hm, f.number(len / 60), f.number(len % 60)), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.padding(top = 4.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                CardLabel(stringResource(R.string.wx_sunset)); Text(set?.let { units.time(Instant.ofEpochSecond(it), zone) } ?: "–", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
                if (maghrib != null) Text(stringResource(R.string.wx_maghrib_at, units.time(maghrib, zone)), style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color(0xFFF1C878))
            }
        }
    }
}

/**
 * The Moon: Minhad's own picture of it as it is tonight, its phase, how much is lit and the Hijri date, moonrise and
 * moonset, where it is now, and the next four phases. Tapping it opens the Moon page.
 */
@Composable
private fun MoonCard(r: WeatherReading, units: WxUnits, point: GeoPoint, hijri: String, onOpenMoon: (() -> Unit)?) {
    val f = units.f; val zone = r.zone
    val state = remember(r.now.epochSecond / 600, point) { Moon.at(r.now, point) }
    val (rise, set) = remember(r.today, point, zone) { Moon.riseSet(r.today, zone, point) }
    val next = remember(r.now.epochSecond / 3600) {
        (0..3).map { k -> k to Moon.nextPhase(r.now.epochSecond.toDouble(), k) }.sortedBy { it.second }
    }
    val sizePx = with(LocalDensity.current) { 96.dp.roundToPx() }
    val assets = LocalContext.current.assets
    val pictures = remember(sizePx) { com.noor.app.ui.moon.MoonPictures(assets, sizePx) }
    val smallPx = with(LocalDensity.current) { 34.dp.roundToPx() }
    val small = remember(smallPx) { com.noor.app.ui.moon.MoonPictures(assets, smallPx) }
    // (Round 10) Its age since the new Moon, and its path across today's sky (altitude every quarter hour).
    val age = remember(r.now.epochSecond / 3600) { (r.now.epochSecond - Moon.previousPhase(r.now.epochSecond.toDouble(), 0)) / 86400.0 }
    val dayStart = r.today.atStartOfDay(zone).toEpochSecond()
    val path = remember(r.today, point) { (0..96).map { k -> val t = dayStart + k * 900L; t to Moon.at(Instant.ofEpochSecond(t), point).altitude.toFloat() } }
    // (Each as it looks when it stands highest that day, not at the phase's instant, when it may be below the horizon
    // and drawn lit from underneath.)
    val phaseStates = remember(r.now.epochSecond / 3600, point) { next.map { (_, t) -> (-12..12).map { Moon.at(Instant.ofEpochSecond(t.toLong() + it * 3600L), point) }.maxBy { it.altitude } } }
    Card(onClick = onOpenMoon) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                com.noor.app.ui.moon.MoonPicture(state, pictures, false, Modifier.size(96.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                CardLabel(stringResource(R.string.wx_moon), Glyph.MOON)
                Text(stringResource(com.noor.app.ui.moon.PHASES[Moon.phaseIndex(state.elongation)]), style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Medium), color = Value)
                Text(stringResource(R.string.wx_moon_lit, litPercent(f, state.illuminated)) + " · " + hijri, style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label)
                Text(stringResource(R.string.wx_moon_age) + " " + age.roundToInt().let { n -> androidx.compose.ui.res.pluralStringResource(R.plurals.wx_moon_age_days, n, f.number(n)) } + " · " +
                    stringResource(R.string.wx_moon_km, f.digits(String.format(java.util.Locale.ROOT, "%,d", (com.noor.prayer.astro.MoonOrbit.distanceKm(state.unixSeconds) / 100).roundToInt() * 100))),
                    style = TextStyle(fontSize = 13.sp).merge(Tabular), color = Label, modifier = Modifier.padding(top = 2.dp))
            }
        }
        // (Round 10) Its path across today: the horizon across, the Moon's height through the day in silver above it, dim below, now marked.
        Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(64.dp).mirrorRtl()) {
            val w = size.width; val h = size.height
            val top = maxOf(30f, path.maxOf { it.second }); val bot = minOf(-30f, path.minOf { it.second })
            fun X(t: Long) = w * ((t - dayStart).toFloat() / 86400f).coerceIn(0f, 1f)
            fun Y(e: Float) = h * (top - e) / (top - bot)
            val y0 = Y(0f)
            drawLine(Color(0x4DFFFFFF), Offset(0f, y0), Offset(w, y0), 1.dp.toPx())
            for (k in 1..3) drawLine(Color(0x1AFFFFFF), Offset(w * k / 4f, y0 - 3.dp.toPx()), Offset(w * k / 4f, y0 + 3.dp.toPx()), 1.dp.toPx())
            val pp = Path().apply { path.forEachIndexed { k, (t, e) -> if (k == 0) moveTo(X(t), Y(e)) else lineTo(X(t), Y(e)) } }
            clipRect(top = y0) { drawPath(pp, Color(0x33FFFFFF), style = Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))) }
            clipRect(bottom = y0) {
                val fill = Path().apply { addPath(pp); lineTo(w, y0); lineTo(0f, y0); close() }
                drawPath(fill, Brush.verticalGradient(listOf(Color(0x33DCE6FF), Color(0x05DCE6FF)), 0f, y0))
                drawPath(pp, Color(0xFFE4EAF8), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            val o = Offset(X(r.now.epochSecond), Y(state.altitude.toFloat()))
            drawCircle(Color(0x40DCE6FF), 9.dp.toPx(), o); drawCircle(if (state.altitude > 0) Color(0xFFF3F6FF) else Color(0x99F3F6FF), 5.dp.toPx(), o)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { CardLabel(stringResource(R.string.wx_moonrise)); Text(rise?.let { units.time(it, zone) } ?: "–", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
            Column(Modifier.weight(1f)) { CardLabel(stringResource(R.string.wx_moonset)); Text(set?.let { units.time(it, zone) } ?: "–", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
            Column(Modifier.weight(1.2f)) {
                CardLabel(stringResource(R.string.wx_moon_now))
                val dir = compassWord(state.azimuth.toFloat())
                Text(if (state.altitude > 0) stringResource(R.string.wx_moon_up, dir, f.number(state.altitude.roundToInt())) else stringResource(R.string.wx_moon_below),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 2)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            next.forEach { (k, t) ->
                val at = Instant.ofEpochMilli((t * 1000).toLong())
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    // (Round 10) Each coming phase as the Moon will look then: Minhad's own picture, small.
                    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                        com.noor.app.ui.moon.MoonPicture(phaseStates[next.indexOfFirst { it.first == k }], small, false, Modifier.size(34.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(com.noor.app.ui.moon.PHASES[2 * k]), style = TextStyle(fontSize = 11.sp), color = Label, maxLines = 1, textAlign = TextAlign.Center)
                    Text(f.digits(at.atZone(zone).dayOfMonth.toString()) + " " + at.atZone(zone).month.getDisplayName(DayStyle.SHORT, f.locale), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Value)
                }
            }
        }
        if (onOpenMoon != null) Text(stringResource(R.string.wx_moon_more) + " ›", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Color(0xFFF1E1B8), modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun compassWord(deg: Float): String {
    if (deg.isNaN()) return "–"
    val i = (((deg % 360f) + 360f) % 360f / 45f).roundToInt() % 8
    return stringResource(listOf(R.string.wx_dir_n, R.string.wx_dir_ne, R.string.wx_dir_e, R.string.wx_dir_se, R.string.wx_dir_s, R.string.wx_dir_sw, R.string.wx_dir_w, R.string.wx_dir_nw)[i])
}

/**
 * (Round 9) A detail tile, one fixed structure for every one, so a row's two tiles line up line for line and nothing
 * stretches into empty space (the owner, 9 December: "fix all the spacing and weird gaps"): its name and sign, the
 * number large with its unit small, one word, a 56 dp picture of the coming hours, two lines more.
 */
@Composable
private fun Tile(label: String, glyph: Glyph, value: String, unit: String?, verdict: String, sub: String, modifier: Modifier, onClick: (() -> Unit)? = null, visual: @Composable BoxScope.() -> Unit) {
    Card(modifier, padding = 14.dp, onClick = onClick) {
        CardLabel(label, glyph)
        Row(Modifier.padding(top = 6.dp)) {
            // (Round 9) The unit on the number's own baseline.
            Text(value, style = TextStyle(fontFamily = Plex, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 1, modifier = Modifier.alignByBaseline())
            if (unit != null) Text(" $unit", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value.copy(alpha = 0.8f), maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        // (0.36, the nine languages) A verdict longer than the tile ("Etwa wie die tatsächliche" was cut) is set a little
        // smaller to be whole, as the tab names are; only past 11 sp is it cut.
        androidx.compose.foundation.text.BasicText(verdict, style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = Value),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp, stepSize = 0.5.sp))
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(56.dp), content = visual)
        Text(sub, style = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp).merge(Tabular), color = Label, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp))
    }
}

/**
 * The coming hours as a smooth line on a soft fill, the time running from the right in Arabic, with its first and last
 * times under it and an optional mark for now. [second] is drawn as a thin dashed line on the same scale.
 */
@Composable
private fun Spark(values: List<Float>, lo: Float, hi: Float, line: Brush, fill: Color, startLabel: String, endLabel: String, nowAt: Float? = null, second: List<Float>? = null) {
    Column(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxWidth().weight(1f).mirrorRtl()) {
            val n = values.size; if (n < 2) return@Canvas
            val pad = 3.dp.toPx(); val w = size.width; val hgt = size.height - pad
            fun clean(v: List<Float>) = v.mapIndexed { k, x -> if (!x.isNaN()) x else v.firstOrNull { !it.isNaN() } ?: lo }
            fun y(v: Float) = pad + hgt * (1f - ((v - lo) / (hi - lo).coerceAtLeast(1e-3f)).coerceIn(0f, 1f))
            fun path(v: List<Float>, close: Boolean): Path {
                val c = clean(v); val pth = Path()
                val pts = c.mapIndexed { k, x -> Offset(w * k / (n - 1), y(x)) }
                pth.moveTo(pts[0].x, pts[0].y)
                for (k in 1 until n) { val a = pts[k - 1]; val b = pts[k]; val mx = (a.x + b.x) / 2; pth.cubicTo(mx, a.y, mx, b.y, b.x, b.y) }
                if (close) { pth.lineTo(w, size.height); pth.lineTo(0f, size.height); pth.close() }
                return pth
            }
            drawLine(Color(0x1FFFFFFF), Offset(0f, size.height - 0.5f), Offset(w, size.height - 0.5f), 1f)
            drawPath(path(values, true), Brush.verticalGradient(listOf(fill, fill.copy(alpha = 0f))))
            if (second != null) drawPath(path(second, false), Color(0x99FFFFFF), style = Stroke(1.2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
            drawPath(path(values, false), line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            if (nowAt != null) {
                val k = (nowAt * (n - 1)); val i0 = k.toInt().coerceIn(0, n - 2); val c = clean(values)
                val v = c[i0] + (c[i0 + 1] - c[i0]) * (k - i0)
                val o = Offset(w * nowAt, y(v))
                drawCircle(Color(0xFF1B2B44), 5.dp.toPx(), o); drawCircle(Color.White, 3.5.dp.toPx(), o)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(startLabel, style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp).merge(Tabular), color = Label.copy(alpha = 0.6f), maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(endLabel, style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp).merge(Tabular), color = Label.copy(alpha = 0.6f), maxLines = 1)
        }
    }
}

@Composable
private fun Bar(fraction: Float, colors: List<Color>) {
    Canvas(Modifier.fillMaxWidth().height(6.dp).mirrorRtl()) {
        drawLine(Brush.horizontalGradient(colors), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, StrokeCap.Round)
        drawCircle(Color.White, size.height * 1.1f, Offset(size.width * fraction.coerceIn(0f, 1f), size.height / 2))
        drawCircle(Color(0xFF1B2B44), size.height * 0.5f, Offset(size.width * fraction.coerceIn(0f, 1f), size.height / 2))
    }
}

@Composable
private fun TileRow(content: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) { content(Modifier.weight(1f)) }
}

internal val UV_COLORS = listOf(Color(0xFF5BD06A), Color(0xFFF2D64B), Color(0xFFF29A3C), Color(0xFFE5484D), Color(0xFF9B59D0))
internal fun uvBand(uv: Float) = when { uv.isNaN() || uv < 3 -> 0; uv < 6 -> 1; uv < 8 -> 2; uv < 11 -> 3; else -> 4 }
internal val UV_WORDS = listOf(R.string.wx_uv_0, R.string.wx_uv_1, R.string.wx_uv_2, R.string.wx_uv_3, R.string.wx_uv_4)

/**
 * The air, across the page (AccuWeather's air card): the index now and what it means, what to do about it, and the
 * next 24 hours as coloured bars. In the Gulf the dust makes this the detail that matters most.
 */
@Composable
private fun AirCard(r: WeatherReading, units: WxUnits, onClick: () -> Unit) {
    val air = r.fc.air ?: return
    val f = units.f; val zone = r.zone
    val aqi = r.aqi; val band = aqiBand(aqi)
    val start = r.now.epochSecond / 3600 * 3600
    val next = (0 until 24).map { air.at(air.usAqi, start + it * 3600L) }
    Card(onClick = onClick) {
        CardLabel(stringResource(R.string.wx_air), Glyph.AIR)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(if (aqi.isNaN()) "–" else f.number(aqi.roundToInt()), style = TextStyle(fontFamily = Plex, fontSize = 34.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(aqiColor(aqi)))
            Spacer(Modifier.width(8.dp))
            Text(if (band < 0) "–" else stringResource(AQI_WORDS[band]), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Value)
        }
        if (band >= 0) Text(stringResource(AQI_ADVICE[band]), style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp), color = Label, modifier = Modifier.padding(top = 2.dp))
        r.dustRises?.let { Text(stringResource(R.string.wx_dust_rises, units.time(it, zone)), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color(0xFFF1C878), modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            val top = maxOf(150f, (next.filter { !it.isNaN() }.maxOrNull() ?: 0f) * 1.1f)
            next.forEach { a ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0x14FFFFFF)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(if (a.isNaN()) 0.05f else (a / top).coerceIn(0.08f, 1f)).background(aqiColor(a)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, 12, 23).forEach { k ->
                Text(if (k == 0) stringResource(R.string.wx_now) else units.time(Instant.ofEpochSecond(start + k * 3600L), zone), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label)
            }
        }
    }
}

/** The Beaufort scale's words for a wind of [kmh] (Samsung's "There is a light breeze"). */
internal fun beaufort(kmh: Float): Int = when { kmh.isNaN() || kmh < 2 -> 0; kmh < 6 -> 1; kmh < 12 -> 2; kmh < 20 -> 3; kmh < 29 -> 4; kmh < 39 -> 5; kmh < 62 -> 6; else -> 7 }
internal val BFT = listOf(R.string.wx_bft_0, R.string.wx_bft_1, R.string.wx_bft_2, R.string.wx_bft_3, R.string.wx_bft_4, R.string.wx_bft_5, R.string.wx_bft_6, R.string.wx_bft_7)

internal fun mmText(units: WxUnits, mm: Float): String = if (mm.isNaN() || mm < 0.05f) units.f.number(0) else units.f.decimal(String.format(java.util.Locale.ROOT, if (units.fahrenheit) "%.2f" else "%.1f", (if (mm.isNaN()) 0f else mm) / (if (units.fahrenheit) 25.4f else 1f)))

@Composable
private fun Details(r: WeatherReading, units: WxUnits, qibla: Double, onOpen: (Detail) -> Unit) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly
    val now = r.now.epochSecond; val hour0 = now / 3600 * 3600
    val nowWord = stringResource(R.string.wx_now)
    fun series(v: FloatArray, from: Long, hours: Int) = (0..hours).map { h.at(v, from + it * 3600L) }
    fun t(at: Long) = units.time(Instant.ofEpochSecond(at), zone)
    val in24 = t(hour0 + 24 * 3600L); val in12 = t(hour0 + 12 * 3600L)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AirCard(r, units) { onOpen(Detail.AIR) }
        TileRow { m ->
            // UV: how strong now, in words; the day's curve from an hour before sunrise to an hour after sunset, coloured
            // by its strength; when the strong sun is (Samsung's "Low rest of day").
            val uv = r.uv
            val sr = r.sun.rise; val ss = r.sun.set
            val a = if (sr != null && ss != null) sr / 3600 * 3600 - 3600 else hour0
            val b = if (sr != null && ss != null) ss / 3600 * 3600 + 7200 else hour0 + 12 * 3600
            val uvDay = series(h.uv, a, ((b - a) / 3600).toInt())
            val span = remember(r) {
                val endOfDay = r.today.plusDays(1).atStartOfDay(zone).toEpochSecond()
                val idx = (h.hourOf(now)..minOf(h.hourOf(endOfDay), h.size - 1)).map { it to h.uv.getOrElse(it) { 0f }.let { v -> if (v.isNaN()) 0f else v } }
                val peak = idx.maxOfOrNull { it.second } ?: 0f
                val bar = if (peak >= 6f) 6f else 3f
                val hot = idx.filter { it.second >= bar }
                if (peak < 3f || hot.isEmpty()) null else Pair(maxOf(h.time[hot.first().first], now), h.time[hot.last().first] + 3600)
            }
            Tile(stringResource(R.string.wx_uv), Glyph.SUN, if (uv.isNaN()) "–" else f.number(uv.roundToInt()), null, stringResource(UV_WORDS[uvBand(uv)]),
                if (span == null) stringResource(R.string.wx_uv_rest) else if (span.first <= now) stringResource(R.string.wx_uv_until, t(span.second).replace(' ', ' ')) else stringResource(R.string.wx_uv_from_to, t(span.first).replace(' ', ' '), t(span.second).replace(' ', ' ')), m, { onOpen(Detail.UV) }) {
                val top = maxOf(8f, (uvDay.filter { !it.isNaN() }.maxOrNull() ?: 0f) + 1f)
                Spark(uvDay, 0f, top, Brush.verticalGradient(UV_COLORS.reversed()), Color(0x40F2D64B), t(a), t(b),
                    nowAt = ((now - a).toFloat() / (b - a)).takeIf { it in 0f..1f })
            }
            // Wind: its speed large and in words; a small compass (the Kaaba on the rim) beside the gusts.
            Tile(stringResource(R.string.wx_wind), Glyph.WIND, units.speed(r.wind), stringResource(speedUnit(units)), stringResource(BFT[beaufort(r.wind)]),
                stringResource(R.string.wx_wind_from, compassWord(r.windFrom)), m, { onOpen(Detail.WIND) }) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Compass(r.windFrom, qibla, 56.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.wx_gusts), style = TextStyle(fontSize = 12.sp), color = Label)
                        Row {
                            Text(units.speed(r.gusts), style = TextStyle(fontFamily = Plex, fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.alignByBaseline())
                            Text(" " + stringResource(speedUnit(units)), style = TextStyle(fontSize = 12.sp), color = Label, modifier = Modifier.alignByBaseline())
                        }
                    }
                }
            }
        }
        TileRow { m ->
            // Feels like, and why (Apple's "Wind is making it feel cooler"); the next twelve hours felt (the line) and real (dashed).
            val d = r.feelsLike - r.temperature
            val felt = series(h.feelsLike, hour0, 12); val real = series(h.temperature, hour0, 12)
            val all = (felt + real).filter { !it.isNaN() }
            // (Round 11) A short verdict that fits the tile's one line; why, under the picture, with the actual temperature.
            val same = d.isNaN() || abs(d) < 1.5f
            val actual = units.temp(r.temperature)
            Tile(stringResource(R.string.wx_feels_title), Glyph.THERMO, units.temp(r.feelsLike), null,
                stringResource(if (same) R.string.wx_feels_same else if (d < 0) R.string.wx_feels_cooler else R.string.wx_feels_warmer),
                when {
                    !same && d < 0 && r.wind >= 15f -> stringResource(R.string.wx_feels_why_wind, actual)
                    !same && d > 0 && r.humidity >= 45f -> stringResource(R.string.wx_feels_why_humid, actual)
                    else -> stringResource(R.string.wx_feels_actual, actual)
                }, m, { onOpen(Detail.FEELS) }) {
                val lo = (all.minOrNull() ?: 0f) - 1f; val hi = (all.maxOrNull() ?: 1f) + 1f
                Spark(felt, lo, hi, Brush.horizontalGradient(listOf(heat(felt.first()), heat(felt.last()))), heat((lo + hi) / 2).copy(alpha = 0.3f), nowWord, in12, nowAt = 0f, second = real)
            }
            // Humidity: how the air feels by its dew point (the measure of mugginess); the next day's humidity.
            val dp = r.dewPoint
            val hb = when { dp.isNaN() -> 1; dp < 10f -> 0; dp < 16f -> 1; dp < 21f -> 2; else -> 3 }
            Tile(stringResource(R.string.wx_humidity), Glyph.DROP, pct(f, r.humidity), "%",
                stringResource(listOf(R.string.wx_hum_0, R.string.wx_hum_1, R.string.wx_hum_2, R.string.wx_hum_3)[hb]), stringResource(R.string.wx_dew, units.temp(dp)), m, { onOpen(Detail.HUMIDITY) }) {
                Spark(series(h.humidity, hour0, 24), 0f, 100f, SolidColor(Color(0xFF7FD3E8)), Color(0x557FD3E8), nowWord, in24, nowAt = 0f)
            }
        }
        TileRow { m ->
            // (Round 8) Rain: how much the next day brings and when it starts, the day just gone at the foot (Apple's);
            // the next day's chance hour by hour.
            val next = r.nextRain
            Tile(stringResource(R.string.wx_layer_rain), Glyph.RAIN, mmText(units, r.rainNext24), stringResource(if (units.fahrenheit) R.string.wx_in_unit else R.string.wx_mm_unit),
                if (next != null) stringResource(R.string.wx_rain_from, t(next.epochSecond)) else stringResource(R.string.wx_rain_none),
                stringResource(R.string.wx_rain_sub, stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm, mmText(units, r.rainLast24)), f.number(24)), m, { onOpen(Detail.RAIN) }) {
                RainBars(r, units, nowWord, in24)
            }
            // (Round 8) Sunshine: today's hours of bright sun out of the daylight, as a ring; tomorrow's beside it.
            val sun = r.sunshineToday; val light = r.daylightToday
            val frac = if (sun.isNaN() || light.isNaN() || light <= 0f) Float.NaN else (sun / light).coerceIn(0f, 1f)
            val tomorrow = r.fc.daily.sunshine.getOrElse(r.todayIndex + 1) { Float.NaN }
            fun hrs(sec: Float) = f.decimal(String.format(java.util.Locale.ROOT, "%.1f", sec / 3600f).removeSuffix(".0"))
            Tile(stringResource(R.string.wx_sunshine), Glyph.SUNSHINE, if (sun.isNaN()) "–" else hrs(sun), stringResource(R.string.wx_h_unit),
                stringResource(when { frac.isNaN() -> R.string.wx_sun_some; frac >= 0.75f -> R.string.wx_sun_lots; frac >= 0.35f -> R.string.wx_sun_some; else -> R.string.wx_sun_little }),
                if (light.isNaN()) "" else stringResource(R.string.wx_sun_of, stringResource(R.string.wx_hm, f.number((light / 3600).toInt()), f.number(((light % 3600) / 60).toInt()))), m, { onOpen(Detail.SUNSHINE) }) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    SunRing(if (frac.isNaN()) 0f else frac)
                    Spacer(Modifier.width(12.dp))
                    if (!tomorrow.isNaN()) Column {
                        Text(stringResource(R.string.wx_ins_tomorrow), style = TextStyle(fontSize = 12.sp), color = Label)
                        Row {
                            Text(hrs(tomorrow), style = TextStyle(fontFamily = Plex, fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.alignByBaseline())
                            Text(" " + stringResource(R.string.wx_h_unit), style = TextStyle(fontSize = 12.sp), color = Label, modifier = Modifier.alignByBaseline())
                        }
                    }
                }
            }
        }
        TileRow { m ->
            // Visibility: how far now, in words; the next day's (dust brings it down); the lowest and when.
            val vis = r.visibilityKm; val dust = r.dustNow
            val vb = when { vis.isNaN() -> 0; vis >= 10f -> 0; vis >= 4f -> 2; else -> 3 }
            val km = series(h.visibility, hour0, 24).map { it / 1000f }
            val lowK = km.indices.filter { !km[it].isNaN() }.minByOrNull { km[it] }
            val kmUnit = stringResource(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km)
            Tile(stringResource(R.string.wx_visibility), Glyph.EYE, units.dist(vis), kmUnit,
                if (dust >= WeatherReading.DUSTY) stringResource(R.string.wx_vis_dust) else stringResource(listOf(R.string.wx_vis_0, R.string.wx_vis_1, R.string.wx_vis_2, R.string.wx_vis_3)[vb]),
                if (lowK == null) "" else stringResource(R.string.wx_vis_low, units.dist(km[lowK]) + " " + kmUnit, t(hour0 + lowK * 3600L)), m, { onOpen(Detail.VISIBILITY) }) {
                Spark(km, 0f, maxOf(30f, km.filter { !it.isNaN() }.maxOrNull() ?: 30f), SolidColor(Color(0xE6FFFFFF)), Color(0x40FFFFFF), nowWord, in24, nowAt = 0f)
            }
            // Pressure: the trend in words; the half day before and after, now in the middle.
            val tr = r.pressureTrend
            val pr = series(h.pressure, hour0, 24)
            val prOk = pr.filter { !it.isNaN() }
            Tile(stringResource(R.string.wx_pressure), Glyph.GAUGE, if (r.pressure.isNaN()) "–" else f.number(r.pressure.roundToInt()), stringResource(R.string.wx_hpa_short),
                stringResource(when { tr.isNaN() || abs(tr) < 0.6f -> R.string.wx_steady; tr > 0 -> R.string.wx_rising; else -> R.string.wx_falling }),
                if (tr.isNaN()) "" else stringResource(R.string.wx_pres_change, (if (tr >= 0) "+" else "−") + f.decimal(String.format(java.util.Locale.ROOT, "%.1f", abs(tr))), f.number(3)), m, { onOpen(Detail.PRESSURE) }) {
                Spark(pr, (prOk.minOrNull() ?: 1000f) - 1.5f, (prOk.maxOrNull() ?: 1020f) + 1.5f, SolidColor(Color(0xFFC9D6EA)), Color(0x33C9D6EA),
                    nowWord, in24, nowAt = 0f)
            }
        }
        // (Round 13) The clouds, their layers through the coming day (the owner: "clouds don't get enough credit").
        if (r.fc.hourly.size > 0) CloudsCard(r, units) { onOpen(Detail.CLOUDS) }
        // (Round 8) The sea across the page, not a lone tile beside a gap.
        r.fc.sea?.let { sea -> SeaCard(sea, units) { onOpen(Detail.SEA) } }
    }
}

/** The coming day's chance of rain, hour by hour, as bars standing in faint tracks (the Rain tile's picture). */
@Composable
private fun RainBars(r: WeatherReading, units: WxUnits, startLabel: String, endLabel: String) {
    val h = r.fc.hourly; val i0 = h.hourOf(r.now.epochSecond)
    val v = (0 until 24).map { h.rainChance.getOrElse(i0 + it) { 0f }.let { c -> if (c.isNaN()) 0f else c } }
    Column(Modifier.fillMaxSize()) {
        // (Round 9) A dry day (every hour under 10%): not 24 empty tracks (they read as a barcode) but the next chance of rain in the days
        // ahead, or how long it stays dry (Apple's "None expected in next 10 days").
        if (v.all { it < 10f }) {
            val dl = r.fc.daily
            val j0 = r.todayIndex
            val next = if (j0 < 0) -1 else ((j0 + 1) until dl.size).firstOrNull { dl.rainChance[it] >= 20f } ?: -1
            Row(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.DROP, 16.dp, RainBlue)
                Spacer(Modifier.width(8.dp))
                Text(if (next >= 0) stringResource(R.string.wx_rain_next_day, dl.date[next].dayOfWeek.getDisplayName(DayStyle.SHORT, units.f.locale), units.f.number(dl.rainChance[next].roundToInt()) + "%")
                    else stringResource(R.string.wx_rain_dry_days, units.f.number(maxOf(0, dl.size - 1 - maxOf(j0, 0)))),
                    style = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 2)
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().weight(1f).mirrorRtl(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            v.forEach { c ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0x14FFFFFF)), contentAlignment = Alignment.BottomCenter) {
                    if (c >= 1f) Box(Modifier.fillMaxWidth().fillMaxHeight((c / 100f).coerceIn(0.06f, 1f)).background(if (c >= 40f) RainBlue else RainBlue.copy(alpha = 0.45f)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(startLabel, style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp).merge(Tabular), color = Label.copy(alpha = 0.6f))
            Spacer(Modifier.weight(1f))
            Text(endLabel, style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp).merge(Tabular), color = Label.copy(alpha = 0.6f))
        }
    }
}

/** A small compass: the arrow the way the wind blows, the Kaaba on the rim at the Qibla's bearing. Never mirrored. */
@Composable
internal fun Compass(from: Float, qibla: Double, side: Dp) {
    val kaaba = painterResource(R.drawable.ic_kaaba)
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center; val rad = size.minDimension / 2 - 5.dp.toPx()
            drawCircle(Color(0x14FFFFFF), rad, c)
            drawCircle(Color(0x40FFFFFF), rad, c, style = Stroke(1.dp.toPx()))
            for (k in 0 until 4) { val a = k * PI / 2; drawLine(Color(0x80FFFFFF), Offset(c.x + (rad - 4.dp.toPx()) * sin(a).toFloat(), c.y - (rad - 4.dp.toPx()) * cos(a).toFloat()), Offset(c.x + rad * sin(a).toFloat(), c.y - rad * cos(a).toFloat()), 1.dp.toPx()) }
            rotate(from + 180f, c) {
                val tip = c.y - rad + 5.dp.toPx(); val tail = c.y + rad - 6.dp.toPx()
                drawLine(Color.White, Offset(c.x, tail), Offset(c.x, tip + 6.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                drawPath(Path().apply { moveTo(c.x, tip); lineTo(c.x - 5.dp.toPx(), tip + 9.dp.toPx()); lineTo(c.x + 5.dp.toPx(), tip + 9.dp.toPx()); close() }, Color.White)
            }
        }
        val a = qibla * PI / 180; val rr = side.value / 2 - 5f
        Icon(kaaba, stringResource(R.string.wx_qibla), tint = Color(0xFFF1E1B8),
            modifier = Modifier.absoluteOffset((rr * sin(a)).toFloat().dp, (-rr * cos(a)).toFloat().dp).size(14.dp).clip(CircleShape).background(Color(0xFF2A4A72)).padding(1.5.dp))
    }
}

/** The day's sunshine as part of its daylight: a ring filled in the Sun's gold. */
@Composable
private fun SunRing(frac: Float) {
    Canvas(Modifier.size(52.dp)) {
        val st = 5.dp.toPx(); val tl = Offset(st / 2, st / 2); val sz = androidx.compose.ui.geometry.Size(size.width - st, size.height - st)
        drawArc(Color(0x26FFFFFF), 0f, 360f, false, tl, sz, style = Stroke(st))
        drawArc(Brush.sweepGradient(listOf(Color(0xFFFFB23F), Color(0xFFFFE28A), Color(0xFFFFB23F))), -90f, 360f * frac, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
    }
}

/** (Round 8) The sea: the water's temperature, the waves in words and metres, a drawn swell across the card. */
@Composable
private fun SeaCard(sea: com.noor.app.weather.Forecast.Sea, units: WxUnits, onClick: () -> Unit) {
    val f = units.f; val wh = sea.waveHeight
    val word = when { wh.isNaN() -> null; wh < 0.5f -> R.string.wx_sea_0; wh < 1.25f -> R.string.wx_sea_1; wh < 2.5f -> R.string.wx_sea_2; else -> R.string.wx_sea_3 }
    Card(padding = 0.dp, onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardLabel(stringResource(R.string.wx_sea), Glyph.WAVES)
                Text(units.temp(sea.temperature), style = TextStyle(fontFamily = Plex, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(R.string.wx_sea_temp), style = TextStyle(fontSize = 13.sp), color = Label)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (word != null) Text(stringResource(word), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Value)
                if (!wh.isNaN()) Text(stringResource(R.string.wx_waves, f.decimal(String.format(java.util.Locale.ROOT, "%.1f", wh))), style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label)
            }
        }
        // The swell, its height following the waves (calm: a long low swell; rough: short and high).
        val amp = if (wh.isNaN()) 0.3f else (wh / 2.5f).coerceIn(0.15f, 1f)
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            for (k in 0..2) {
                val y0 = size.height * (0.35f + 0.25f * k); val a = 6.dp.toPx() * amp * (1f - 0.25f * k); val len = size.width / (2.2f + 1.5f * amp)
                val p = Path(); var x = -len * 0.3f * k; p.moveTo(x, y0)
                while (x < size.width) { p.cubicTo(x + len * 0.25f, y0 - a, x + len * 0.25f, y0 - a, x + len * 0.5f, y0); p.cubicTo(x + len * 0.75f, y0 + a, x + len * 0.75f, y0 + a, x + len, y0); x += len }
                drawPath(p, Color(0xFF7FD3E8).copy(alpha = 0.55f - 0.15f * k), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

/** The wind's compass: the arrow the way the wind blows, its speed in the middle, the Kaaba on the rim at the Qibla's bearing. */
@Composable
private fun WindDial(from: Float, qibla: Double, speed: String, unit: String) {
    val kaaba = painterResource(R.drawable.ic_kaaba)
    val side = 104.dp
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val c = center; val rad = size.minDimension / 2 - 10.dp.toPx()
            drawCircle(Color(0x33FFFFFF), rad, c, style = Stroke(1.5.dp.toPx()))
            for (k in 0 until 36) {
                val a = (k * 10.0) * PI / 180
                val r0 = rad - if (k % 9 == 0) 7.dp.toPx() else 3.dp.toPx()
                drawLine(Color(if (k % 9 == 0) 0x99FFFFFF else 0x55FFFFFF), Offset(c.x + r0 * sin(a).toFloat(), c.y - r0 * cos(a).toFloat()), Offset(c.x + rad * sin(a).toFloat(), c.y - rad * cos(a).toFloat()), 1.dp.toPx())
            }
            // (The wind blows from [from]: the arrow crosses the dial the way it goes, round the speed in the middle.)
            rotate(from + 180f, c) {
                val tip = c.y - rad + 4.dp.toPx(); val tail = c.y + rad - 4.dp.toPx(); val gap = 24.dp.toPx()
                drawLine(Color.White, Offset(c.x, tail), Offset(c.x, c.y + gap), 2.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White, Offset(c.x, c.y - gap), Offset(c.x, tip + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                drawPath(Path().apply { moveTo(c.x, tip); lineTo(c.x - 6.dp.toPx(), tip + 12.dp.toPx()); lineTo(c.x + 6.dp.toPx(), tip + 12.dp.toPx()); close() }, Color.White)
                drawCircle(Color.White, 3.dp.toPx(), Offset(c.x, tail))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(speed, style = TextStyle(fontFamily = Plex, fontSize = 22.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp).merge(Tabular), color = Value)
            Text(unit, style = TextStyle(fontSize = 11.sp, lineHeight = 12.sp), color = Label)
        }
        val a = qibla * PI / 180
        val rr = side.value / 2 - 10f
        Icon(kaaba, stringResource(R.string.wx_qibla), tint = Color(0xFFF1E1B8),
            // (absoluteOffset: a compass is never mirrored in Arabic; the Qibla is where it is.)
            modifier = Modifier.absoluteOffset((rr * sin(a)).toFloat().dp, (-rr * cos(a)).toFloat().dp).size(18.dp).clip(CircleShape).background(Color(0xFF2A4A72)).padding(2.dp))
    }
}

/** The pressure's dial (Samsung's, Google's): 960 to 1060 hPa round three quarters of a circle, the value in the middle, an arrow for the trend. */
@Composable
private fun PressureDial(hpa: Float, trend: Float, value: String, unit: String) {
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val c = center; val rad = size.minDimension / 2 - 10.dp.toPx()
            val tl = Offset(c.x - rad, c.y - rad); val sz = androidx.compose.ui.geometry.Size(rad * 2, rad * 2)
            drawArc(Color(0x33FFFFFF), 135f, 270f, false, tl, sz, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            if (!hpa.isNaN()) {
                val frac = ((hpa - 960f) / 100f).coerceIn(0f, 1f)
                val ang = (135f + 270f * frac) * PI.toFloat() / 180f
                drawCircle(Color.White, 6.dp.toPx(), Offset(c.x + rad * cos(ang), c.y + rad * sin(ang)))
                drawCircle(Color(0xFF1B2B44), 3.dp.toPx(), Offset(c.x + rad * cos(ang), c.y + rad * sin(ang)))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = TextStyle(fontFamily = Plex, fontSize = 22.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp).merge(Tabular), color = Value)
            Text(unit + (when { trend.isNaN() || abs(trend) < 0.6f -> ""; trend > 0 -> " ↑"; else -> " ↓" }), style = TextStyle(fontSize = 11.sp, lineHeight = 12.sp), color = Label)
        }
    }
}


/** In Arabic, what runs with time or with a scale (the hours' line, the range bars, the Sun's day, gauges) runs from the right. Never the wind's compass. */
internal fun Modifier.mirrorRtl(): Modifier = composed {
    if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) graphicsLayer(scaleX = -1f) else this
}

/** Today's date in the Hijri calendar, for the Moon card. */
fun hijriText(f: Formatter, date: LocalDate, adjust: Int): String = f.hijri(com.noor.prayer.HijriDate.of(date, adjust))
