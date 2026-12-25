package com.noor.app.ui.weather

import kotlinx.coroutines.flow.first
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.alive.FirstSight
import com.noor.app.ui.components.alive.firstSight
import com.noor.app.ui.components.alive.rememberFirstSight
import com.noor.app.ui.components.alive.turnOf
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.app.util.hourString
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
    fun temp(c: Float): String = if (c.isNaN()) "–" else t(c).let { v -> if (v < 0) com.noor.app.util.ltrFigure(f.number(v) + "°") else f.withDegree(f.number(v)) }  // (Bug hunt, 10 December 2026: bidiJoin, or Arabic-Indic digits read "°٢٤")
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
/**
 * (10 December 2026, measured against the owner's Samsung recording) Cards are dark glass that takes the page's colour:
 * Samsung's are a deeper blue on its blue (#052848 on #072565), where Minhad's white glass on its near-black night page
 * came out slate grey (#262E39 on #08101D). Deep navy at 40 to 50% over the page: on the night blue about #05204E, on the
 * day blue about #2B5279, as Apple's darker cards on its bright sky. A faint hairline above, fading below.
 */
// (10 December 2026, measured on the owner's Samsung recording, 1080 x 2520 at 3.0 px a dp, pixel by pixel) Samsung's
// cards are the scene itself a little darkened: beside a card the sand reads (166, 137, 85), on it (145, 122, 73), about
// an eighth of black, the same at its top and foot. Until then a navy glass (40% to 50%) that read as a dark band
// wherever the cards went, under the place's name above all ("I can still see the dark band").
internal val GlassTop = Color(0x21000000)
internal val GlassFoot = Color(0x21000000)
internal val Label = Color(0xB8FFFFFF)

/** (10 December 2026, measured on the owner's Samsung recording at 3.0 px a dp) Its cards: 30 px from the screen's
 *  sides and 30 px apart (10 dp), their corners a circle of 65 px (22 dp), their words 69 px inside them (23 dp). */
internal val CardMargin = 10.dp
internal val CardGap = 10.dp
internal val CardCorner = 22.dp
internal val CardInset = 22.dp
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
 * temperature, the sky in words, then the day's high and low and the feel. [at] is the moment shown (now, or where the sky
 * was dragged to); away from now a pill says so and brings the sky back.
 */
/** (10 December 2026) A line trimmed to its glyphs: no font padding, the line's height shared above and below. */
private val Tight = TextStyle(
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
)

/** (10 December 2026) The hero's spaces, set so that the gaps seen between the glyphs are Samsung's (measured on the emulator). */
internal object HeroGap {
    /** (25 December 2026, approved by the owner) Arabic and Urdu: the hamza, the tanwin and the dots over the letters all but
     *  touched the digits (4 to 7 px between them, English 46). The 6 dp come off [wordsToRange] (20 until then): nothing else moves. */
    val digitsToWords = 6.dp
    /** The room under the digits given back, in ems. */
    const val underDigits = 0.453f
    val wordsToRange = 14.dp
    /** (10 December 2026, measured on the owner's own Samsung recording against this app on the same screen, 1080 x 2520 at
     *  3.0 px a dp: the density is Minhad's own 16 dp card margin, 48 px in their first recording.) Samsung's digits are
     *  152 px tall (82 sp here made 177 px), its sky's words, high and low and feel bold, the last two narrower than
     *  these were by a fifth ("feels like" 328 px wide to 417). */
    val digits = 70.sp
    val words = 25.sp
    val small = 15.sp
    /** (10 December 2026, the English recording; see WeatherHero) Latin: 50 px more under the digits, words a fifth
     *  smaller, 55 px more over the high and low. */
    val digitsToWordsLatin = 17.dp
    val wordsLatin = 20.sp
    val wordsToRangeLatin = 38.dp
}

/**
 * (Night hunt, 25 December 2026) The Sun and the Moon keep the light the sky gives them. The hero's soft shade and its words' wide
 * shadows lay over them: the rising Sun was a grey disc in English, the setting one in Arabic and Urdu. What is soft opens
 * round a disc now, by one curve ([discFall]), and by the same curve the letters near it get a close shadow of their own.
 * (For the Moon behind a word: narrow and strong, so that the letters read, over 3 to 1, and more of the disc stays bright.)
 *
 * [onLand]: the two small lines stand on the scenery's land, white on white over the arctic's lit snow (2 to 1 beside the letters).
 * They have a close shadow everywhere; over dark land it is not seen.
 */
@Composable
private fun SkyLine(text: String, style: TextStyle, modifier: Modifier = Modifier, onLand: Boolean = false, dims: Boolean = false) {
    val discs = com.noor.app.ui.today.LocalSkyDiscs.current
    val mine = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val laid = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
    Text(text, style = style, color = Sky.OnSky, maxLines = 1, onTextLayout = { laid[0] = it },
        modifier = if (discs == null && !onLand) modifier else modifier.onPlaced { mine[0] = it }.drawWithContent {
            val line = androidx.compose.ui.geometry.Rect(Offset.Zero, size); val words = laid[0]
            val near = discs.near(mine[0], line)
            // (Letters all but clear: only their shadow is seen, which has its own strength.)
            val ghost = Sky.OnSky.copy(alpha = 1f / 255f)
            val land = androidx.compose.ui.graphics.Shadow(Color(0xCC050A18), Offset.Zero, 3.dp.toPx())
            if (words == null || near.isEmpty()) {
                if (onLand && words != null) drawText(words, color = ghost, shadow = land)
                drawContent(); return@drawWithContent
            }
            openAtDiscs(near, line.inflate(64.dp.toPx())) {
                drawText(words, color = ghost)
                if (onLand) drawText(words, color = ghost, shadow = land)
            }
            // (Warm at the Sun: a blue one turned the piece of the disc beside a letter grey.)
            val sun = mine[0]?.let { discs?.sunIn(it) }
            // (25 December 2026) The Moon still behind the sky's word, where that has no room to give way, stands back a little: half as
            // bright once its middle is behind the letters. One that only touches a letter keeps its light, as behind the large digits.
            if (dims) mine[0]?.let { discs?.moonIn(it) }?.let { m ->
                val over = 1f - (2f * kotlin.math.hypot(m.x - m.x.coerceIn(0f, size.width), m.y - m.y.coerceIn(size.height * 0.2f, size.height * 0.8f)) / m.radius).coerceIn(0f, 1f)
                if (over > 0f) drawCircle(Color(0xFF0A1226).copy(alpha = 0.5f * over * m.visibility.coerceIn(0f, 1f)), m.radius * 1.04f, Offset(m.x, m.y))
            }
            for (d in near) {
                val close = androidx.compose.ui.graphics.Shadow(if (d == sun) Color(0xBF462A08) else Color(0xBF050A18), Offset.Zero, 2.dp.toPx())
                keptAtDisc(d, line.inflate(12.dp.toPx())) { repeat(3) { drawText(words, color = ghost, shadow = close) } }
            }
            drawText(words, color = Sky.OnSky, shadow = androidx.compose.ui.graphics.Shadow.None)
        })
}

/**
 * (25 December 2026) The sky's word gives way to the Moon: at 11 PM its disc stood right behind the last letter of "Clear". The Moon keeps
 * its place; the word goes down as far as it must to stand under it, within the [free] px over the high and low, and comes back
 * once the Moon is lower than that. It moves as slowly as the Moon does, and stays while the sky is dragged to another hour ([still]).
 */
private fun Modifier.underTheMoon(discs: com.noor.app.ui.today.SkyDiscs?, letters: androidx.compose.ui.unit.TextUnit, free: () -> Float, still: () -> Float): Modifier = if (discs == null) this else composed {
    val rest = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    onPlaced { rest[0] = it }.graphicsLayer { translationY = rest[0]?.let { discs.moonIn(it) }?.let { wordDown(it, size.width, size.height, letters.toPx(), free(), density) * (1f - still()) } ?: 0f }
}

/** How far down a word [wide] and [high] px, its letters [em] px, stands to be clear of [moon] (in the word's own px), at most [free]. */
internal fun wordDown(moon: com.noor.app.ui.today.SkyDiscs.Disc, wide: Float, high: Float, em: Float, free: Float, density: Float): Float {
    fun ease(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val r = moon.radius + 4f * density
    // (The letters stand in the middle of their line: from the tall ones' head.)
    val want = moon.y + r - (high - em) / 2f
    if (want <= 0f || free <= 0f) return 0f
    val beside = maxOf(-moon.x, moon.x - wide, 0f)
    return minOf(want, free) * ease(1f - (beside - r) / (18f * density)) * ease(1f - (want - free) / (6f * density)) * moon.visibility.coerceIn(0f, 1f)
}

/** The Sun's and the Moon's discs that come near [box], in the pixels of [mine]. */
private fun com.noor.app.ui.today.SkyDiscs?.near(mine: androidx.compose.ui.layout.LayoutCoordinates?, box: androidx.compose.ui.geometry.Rect): List<com.noor.app.ui.today.SkyDiscs.Disc> =
    if (this == null || mine == null) emptyList() else listOfNotNull(sunIn(mine), moonIn(mine)).filter { d ->
        d.visibility > 0f && kotlin.math.hypot(d.x - d.x.coerceIn(box.left, box.right), d.y - d.y.coerceIn(box.top, box.bottom)) < discEnd(d)
    }

private fun discWhole(d: com.noor.app.ui.today.SkyDiscs.Disc) = maxOf(d.glow, d.radius * 1.2f)
/** (So far out that no edge of the opening is seen: at 2.4 it was a round patch in the sky.) */
private fun discEnd(d: com.noor.app.ui.today.SkyDiscs.Disc) = discWhole(d) * 5f
/** 1 where a disc and its near glow are, easing to nothing at [discEnd]. */
private fun discFall(far: Float, d: com.noor.app.ui.today.SkyDiscs.Disc): Float {
    val t = ((discEnd(d) - far) / (discEnd(d) - discWhole(d)).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return t * t * t * (t * (6f * t - 15f) + 10f)
}
/** [discFall] as a brush, times how much of the disc is to be seen. */
private fun discMask(d: com.noor.app.ui.today.SkyDiscs.Disc): Brush {
    val end = discEnd(d); val seen = d.visibility.coerceIn(0f, 1f)
    return Brush.radialGradient(*Array(25) { i -> i / 24f to Color.Black.copy(alpha = discFall(i / 24f * end, d) * seen) }, center = Offset(d.x, d.y), radius = end)
}

/** What [draw] draws within [bounds], opened softly round each of the [near] discs. */
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.openAtDiscs(
    near: List<com.noor.app.ui.today.SkyDiscs.Disc>, bounds: androidx.compose.ui.geometry.Rect, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    if (near.isEmpty()) { draw(); return }
    val canvas = drawContext.canvas
    canvas.saveLayer(bounds, androidx.compose.ui.graphics.Paint())
    draw()
    for (d in near) drawRect(discMask(d), bounds.topLeft, bounds.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
    canvas.restore()
}

/** What [draw] draws within [bounds], only near [d]. */
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.keptAtDisc(
    d: com.noor.app.ui.today.SkyDiscs.Disc, bounds: androidx.compose.ui.geometry.Rect, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    val canvas = drawContext.canvas
    canvas.saveLayer(bounds, androidx.compose.ui.graphics.Paint())
    draw()
    drawRect(discMask(d), bounds.topLeft, bounds.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    canvas.restore()
}

@Composable
fun WeatherHero(r: WeatherReading, units: WxUnits, at: Instant, away: Boolean, onNow: () -> Unit, modifier: Modifier = Modifier, room: Dp? = null) {
    val zone = r.zone
    val day = at.atZone(zone).toLocalDate()
    val i = r.fc.daily.indexOf(day)
    val hi = r.fc.daily.high.getOrElse(i) { Float.NaN }; val lo = r.fc.daily.low.getOrElse(i) { Float.NaN }
    val night = r.isNight(at)
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0x8C050A18), Offset(0f, 2f), 22f)
    // (Round 8) A soft shade behind the words, so they read over bright cloud (the 9 December screens: the condition
    // and the high and low were lost on white cloud).
    // (10 December 2026, the owner's recording: "there's a dark square in the weather section ... in the scenery") It was
    // this shade: its gradient was drawn into a rectangle 1.4 times the words' width, and had not faded out by the
    // rectangle's end, so it stopped there along a straight upright line (575 px across on a 1080 px screen, from the sky
    // down to the cards). Now a circle whose gradient is clear at its rim: nothing ends anywhere.
    // (10 December 2026, the owner's English Samsung recording: "the spacing in English is a bit weird. It's not like the
    // Samsung app exactly ... Arabic is good".) Measured glyph to glyph on the same 1080 px screen: Samsung's English has
    // 57 px from the digits' foot to the words' capitals (this had 7), its words 57 px from cap to descender (this 72),
    // and 134 px from the words to the high and low (this 79). Arabic letters hang from the top of their line and Latin
    // capitals stand at it, so the measures that are right in Arabic left the English crowded: Latin (and the scripts
    // set like it) get their own.
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val arabicScript = lang == "ar" || lang == "ur" || lang == "fa"
    val wordsSize = if (arabicScript) HeroGap.words else HeroGap.wordsLatin
    val digitsToWords = if (arabicScript) HeroGap.digitsToWords else HeroGap.digitsToWordsLatin
    val wordsToRange = if (arabicScript) HeroGap.wordsToRange else HeroGap.wordsToRangeLatin
    // (Night hunt, 25 December 2026) At the largest text the header is shorter, and the land's melt into the cards lay over the two
    // small lines: "Feels like 13°" was half gone. The space over them ([wordsToRange]) gives way by what is missing of the [room].
    val discs = com.noor.app.ui.today.LocalSkyDiscs.current
    val mine = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val shownAway by androidx.compose.animation.core.animateFloatAsState(if (away) 1f else 0f, androidx.compose.animation.core.tween(220), label = "away")
    val over = remember { mutableStateOf(0f) }; val apart = with(LocalDensity.current) { (if (arabicScript) 8.dp else 4.dp).toPx() }
    androidx.compose.ui.layout.Layout(modifier = modifier.onPlaced { mine[0] = it }.drawBehind {
        val c = Offset(size.width * 0.32f, size.height * 0.55f); val r = size.maxDimension * 0.85f
        openAtDiscs(discs.near(mine[0], androidx.compose.ui.geometry.Rect(c, r)), androidx.compose.ui.geometry.Rect(c, r)) {
            drawCircle(Brush.radialGradient(0f to Color(0x47081530), 0.55f to Color(0x24081530), 1f to Color(0x00081530), center = c, radius = r), radius = r, center = c)
        }
    }, content = {
        // (10 December 2026, the owner: "take heavier inspiration from the Samsung app ... where the temperature is, what's
        // written and where") Samsung's hero, start-aligned: the temperature huge and light, the sky in words under it, and
        // lower down, towards the scene's foot, the day's high and low on one line and the feel on the next, small. No
        // drawn sign: the real sky behind is the picture.
        // (10 December 2026, measured on the owner's Samsung recording, 1080 px wide as this phone, glyph to glyph: the
        // place's name to the digits 53 dp; the digits 58 dp tall (82 sp, light); the digits to the sky's words 11 dp;
        // those words to the high and low 40 dp; the high and low and the feel 17 sp, 27 dp apart. Until then the digits
        // were 100 sp and the words some 40 dp under them: "why is partly cloudy having such a big gap".) The lines
        // are trimmed to their glyphs ([Tight]) so that the spaces here are the spaces seen.
        SkyLine(units.temp(r.temperatureAt(at)), style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Light, fontSize = HeroGap.digits, lineHeight = HeroGap.digits, letterSpacing = (-1.5).sp, shadow = shadow).merge(Tabular).merge(Tight),
            // (Measured on the emulator: Plex's line keeps a third of an em of room under the digits even trimmed; it is
            // given back, so the words stand 11 dp under the digits, as Samsung's.)
            modifier = Modifier.layout { m, c -> val p = m.measure(c); layout(p.width, (p.height - (HeroGap.digits * HeroGap.underDigits).roundToPx()).coerceAtLeast(0)) { p.place(0, 0) } })
        SkyLine(kindWord(r.kindAt(at), night), style = TextStyle(fontSize = wordsSize, lineHeight = 30.sp, fontWeight = FontWeight.Bold, shadow = shadow).merge(Tight),
            modifier = Modifier.padding(top = digitsToWords).underTheMoon(discs, wordsSize, { over.value - apart }) { shownAway }, dims = true)
        // (10 December 2026, the owner: "when I scroll through the scenery to look at the weather throughout the day, the
        // return to now button is partially hidden behind some data".) The way back to now takes the place of the high
        // and low and the feel while the sky is away from now, in their own room, so nothing under the hero is ever
        // reached: it stood under them, over the first card's top.
        Box {
            Column(Modifier.graphicsLayer { alpha = 1f - shownAway }) {
                // (Polish hunt, 15 December 2026) Each figure whole in the page's direction: with Arabic-Indic digits held left to
                // right (Formatter.withDegree), the slash between them joined the two, and the arrows swapped figures.
                SkyLine(com.noor.app.util.bidiJoined(listOf("↑" + units.temp(hi), "↓" + units.temp(lo)), " / ",
                    androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl), style = TextStyle(fontSize = HeroGap.small, lineHeight = 21.sp, fontWeight = FontWeight.Bold, shadow = shadow).merge(Tabular).merge(Tight), onLand = true)
                SkyLine(stringResource(R.string.wx_hero_feels, units.temp(r.fc.hourly.at(r.fc.hourly.feelsLike, at.epochSecond))),
                    style = TextStyle(fontSize = HeroGap.small, lineHeight = 21.sp, fontWeight = FontWeight.Bold, shadow = shadow).merge(Tabular).merge(Tight), onLand = true)
            }
            if (shownAway > 0f) {
                // (The owner, 10 Dec 2026: "the button to go back now is like slightly covered and blurred") Solid, not
                // faint glass. (10 December 2026, the owner: "I look at time which has already passed ... it still says
                // forecast. But that already happened.") An hour gone by is said to be earlier, not a forecast.
                val past = at.isBefore(Instant.now().minusSeconds(60))
                Row(Modifier.graphicsLayer { alpha = shownAway }.clip(CircleShape).background(Color(0xE60B1527)).border(0.75.dp, Color(0x33FFFFFF), CircleShape)
                    .then(if (away) Modifier.clickable(role = Role.Button, onClick = onNow) else Modifier)
                    .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (past) R.string.wx_scrub_past else R.string.wx_scrub_pill, units.time(at, zone)), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Sky.OnSky, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.wx_now) + " ›", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFF0B1527), maxLines = 1,
                        modifier = Modifier.clip(CircleShape).background(Color(0xFFF1E1B8)).padding(horizontal = 12.dp, vertical = 3.dp))
                }
            }
        }
    }) { parts, c ->
        // (The degrees, the sky's word, and the two small lines in one box.)
        val p = parts.map { it.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
        val tall = p.sumOf { it.height }; val whole = wordsToRange.roundToPx()
        val gap = if (room == null) whole else (room.roundToPx() - tall).coerceIn(0, whole)
        over.value = gap.toFloat()
        layout(p.maxOf { it.width }, tall + gap) { var y = 0; p.forEachIndexed { i, b -> if (i == 2) y += gap; b.placeRelative(0, y); y += b.height } }
    }
}

/**
 * (26 December 2026) The [words] that stand while there are no degrees ("Fetching the weather…") where the degrees will come: from the same
 * edge, their middle on the digits'. They stuck right under the way back to the prayers.
 */
@Composable
internal fun HeroWait(words: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = {
        Text("0", style = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Light, fontSize = HeroGap.digits, lineHeight = HeroGap.digits).merge(Tabular).merge(Tight))
        words()
    }) { parts, c ->
        // (The digit is only measured: Plex's stand 0.698 em over their line.)
        val line = parts[0].measure(androidx.compose.ui.unit.Constraints())[androidx.compose.ui.layout.FirstBaseline]
        val w = parts[1].measure(c.copy(minWidth = 0, minHeight = 0))
        val top = (line - HeroGap.digits.toPx() * 0.349f - w.height / 2f).roundToInt().coerceAtLeast(0)
        layout(w.width, top + w.height) { w.place(0, top) }
    }
}

@Composable
internal fun Card(modifier: Modifier = Modifier, padding: Dp = CardInset, onClick: (() -> Unit)? = null,
                  /** (10 December 2026) Drawn over the card's glass, under its content: a tile's colour and picture. */
                  glow: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(CardCorner)
    Column(modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(GlassTop, GlassFoot))).then(if (glow != null) Modifier.drawBehind(glow) else Modifier)
        .border(0.75.dp, Brush.verticalGradient(listOf(Color(0x29FFFFFF), Color(0x05FFFFFF))), shape)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(padding), content = content)
}

@Composable
internal fun CardLabel(text: String, glyph: Glyph? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (glyph != null) { GlyphIcon(glyph); Spacer(Modifier.width(6.dp)) }
        // (Polish hunt, 16 December 2026) Two lines where one is not enough: with large text "Compared with the day before"
        // lost "before" without a sign.
        Text(text, style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Label, maxLines = 2)
    }
}

/** (Round 8) The small line drawings beside each card's name (Apple's), in the label's colour. */
internal enum class Glyph { SUN, WIND, DROP, THERMO, EYE, GAUGE, WAVES, RAIN, SUNSHINE, AIR, CALENDAR, MOON, MAP, CLOCK, CLOUD, UMBRELLA, RISE, SET }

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
            // (10 December 2026) Samsung's small umbrella beside a chance of rain: a filled canopy, its shaft and hook.
            Glyph.UMBRELLA -> {
                drawPath(Path().apply { moveTo(s * 0.04f, s * 0.5f); cubicTo(s * 0.08f, s * 0.04f, s * 0.92f, s * 0.04f, s * 0.96f, s * 0.5f); close() }, color)
                drawPath(Path().apply { moveTo(s * 0.5f, s * 0.48f); lineTo(s * 0.5f, s * 0.82f); quadraticTo(s * 0.5f, s * 0.96f, s * 0.36f, s * 0.9f) }, color, style = st)
            }
            // Sunrise and sunset (also moonrise and moonset): half a disc on the horizon, an arrow up or down over it.
            Glyph.RISE, Glyph.SET -> {
                drawLine(color, o(0.04f, 0.8f), o(0.96f, 0.8f), w, StrokeCap.Round)
                drawArc(color, 180f, 180f, false, o(0.26f, 0.56f), androidx.compose.ui.geometry.Size(s * 0.48f, s * 0.48f), style = st)
                drawLine(color, o(0.5f, 0.04f), o(0.5f, 0.4f), w, StrokeCap.Round)
                if (g == Glyph.RISE) { drawLine(color, o(0.36f, 0.18f), o(0.5f, 0.04f), w, StrokeCap.Round); drawLine(color, o(0.64f, 0.18f), o(0.5f, 0.04f), w, StrokeCap.Round) }
                else { drawLine(color, o(0.36f, 0.26f), o(0.5f, 0.4f), w, StrokeCap.Round); drawLine(color, o(0.64f, 0.26f), o(0.5f, 0.4f), w, StrokeCap.Round) }
            }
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
        // (10 December 2026) The night is Samsung's deep blue (#1D3D91 at the land, #072565 under the cards, measured on the
        // owner's recording), not near-black: the page reads as the sky going on, and the cards as glass on it.
        night -> listOf(0xFF17357F, 0xFF0A2766, 0xFF07215A)
        dust -> listOf(0xFF9C7B52, 0xFF6E5638, 0xFF3F3122)
        grey -> listOf(0xFF5D6E82, 0xFF425264, 0xFF2A3644)
        else -> listOf(0xFF4E7FB2, 0xFF34618F, 0xFF223F63)
    }.map { Color(it) }
    return listOf(tones[0].copy(alpha = 0f)) + tones
}

/**
 * (11 December 2026) Whether the weather's page has come to rest after opening (read when asked): its cards below the
 * screen's foot are built only then ([WeatherCards]). At rest unless the home screen says otherwise.
 */
val LocalWxSettled = androidx.compose.runtime.staticCompositionLocalOf<() -> Boolean> { { true } }

/**
 * The weather page under the sky, in Samsung Weather's order (the owner, 10 December 2026: "the order of things, the
 * order of data, how it's presented"): the official warnings first (life safety); the day in a sentence over its hours
 * (the prayers among them); what is coming that matters (rain, dust, the alerts, fog), as Samsung's highlight; the days;
 * the map; the air; the detail tiles; the Sun; the Moon; the official forecast; when it was updated and where it comes from.
 */
@Composable
fun WeatherCards(
    r: WeatherReading, units: WxUnits, at: Instant, point: GeoPoint, qibla: Double, hijri: String,
    onOpenMoon: (() -> Unit)?, modifier: Modifier = Modifier, onOpenMap: (() -> Unit)? = null, hijriAdjust: Int = 0,
) {
    // (Round 10) Every card opens a page of its own.
    var opened by remember(r.today) { mutableStateOf<Opened?>(null) }
    val open: (Detail, LocalDate) -> Unit = { d, day -> opened = Opened(d, day) }
    val moonAsked by WeatherNav.openMoon
    androidx.compose.runtime.LaunchedEffect(moonAsked) { if (moonAsked) { opened = Opened(Detail.MOON, r.today); WeatherNav.openMoon.value = false } }
    opened?.let { o -> DetailSheet(o, r, units, point, qibla, hijriAdjust, onDay = { day -> opened = o.copy(day = day) }, onClose = { opened = null }, onFindMoon = null) }
    // (11 December 2026, measured on the emulator: opening the weather took one 136 ms frame on the main thread, every
    // other under 25 ms; the owner: "still some choppiness".) The whole page was built in the frame of the touch. The
    // cards first seen (the hours, what is urgent, the days) are built then; the rest, which stand below the screen's
    // foot while the cards rise, two frames later.
    // (11 December 2026, the owner: the change to the weather "is very choppy") Those two later frames fell in the middle
    // of the cards' rise, each a long one, and were seen as hitches. The rest are built once the page has come to rest
    // ([LocalWxSettled]), where a long frame moves nothing.
    var stage by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val settled = LocalWxSettled.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { settled() }.first { it }
        repeat(2) { androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }; stage++ }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CardGap)) {
        OfficialWarningsCard(units, r.zone)   // (0.36 official warnings: OfficialCards.kt) Life safety: always first.
        // Samsung's highlight slot, right after the hours: rain or dust coming; the alerts (thunder, fog, heat and wind, as
        // the notifications say them; a notification's tap opens its detail); fog.
        // (One piece with the hours, the gap in it: a part of its own on the page would leave a second gap with nothing to say.)
        Column {
            HoursCard(r, units, at) { open(it, r.today) }
            androidx.compose.runtime.key(point) { UrgentSlot(r, units) { open(it, r.today) } }
        }
        WeatherAlertNotes(r, units) { open(it, r.today) }
        FogAlert(r, units, point) { open(Detail.VISIBILITY, r.today) }   // (0.36 fog: FogViews.kt)
        DaysCard(r, units) { open(Detail.TEMP, it) }
        if (stage < 1) return@Column
        // (In Samsung's activities' place.)
        if (onOpenMap != null) com.noor.app.ui.weather.map.WeatherMapCard(point, units, onOpenMap)
        AirCard(r, units) { open(Detail.AIR, r.today) }
        Details(r, units) { open(it, r.today) }
        if (stage < 2) return@Column
        SunCard(r, units, point) { open(Detail.SUN, r.today) }
        // (Round 13) The Moon card opens the weather's own Moon page (its "Find the Moon" leads on to the Moon page's compass).
        MoonCard(r, units, point, hijri) { open(Detail.MOON, r.today) }
        OfficialForecastCard(units, r.zone)   // (0.36 official forecast, WMO WWIS: OfficialCards.kt)
        // Samsung's foot: when it was updated, then where it comes from.
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(updatedLine(r, units), style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color(0xB3FFFFFF), textAlign = TextAlign.Center)
            Text(stringResource(R.string.wx_sources), style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp), color = Color(0x99FFFFFF), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
internal fun prayerName(f: Formatter, p: Prayer, t: Instant, zone: ZoneId) = f.prayerNameShort(p, t.atZone(zone).toLocalDate())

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
                    // (Polish hunt, 16 December 2026) More lines where one is not enough ("Strongest gust, 3:00 PM" lost its
                    // time at 1.3, "Strongest wind" its "wind" and "Fine particles (PM2.5)" its "(PM2.5)" at 2.0), and room
                    // between the two columns.
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(k, style = TextStyle(fontSize = 12.sp), color = Label, maxLines = 3)
                        Text(v, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 3)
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
        add(stringResource(R.string.wx_rain_chance) to share(f, r.rainChanceAt(t)))
        add(stringResource(R.string.wx_wind) to units.speed(h.at(h.wind, s)) + " " + stringResource(speedUnit(units)) + " " + compassWord(h.windFrom.getOrElse(idx) { 0f }))
        add(stringResource(R.string.wx_gusts) to units.speed(h.during(h.gusts, s)) + " " + stringResource(speedUnit(units)))
        add(stringResource(R.string.wx_humidity) to share(f, h.at(h.humidity, s)))
        // (Night hunt, 25 December 2026) As the tiles give them: the UV between the hours, the cloud as it is seen (it was the
        // model's bare total: "Clouds 100%" for thin cirrus, under a clear sky's sign and over a tile saying 40%).
        add(stringResource(R.string.wx_uv) to pct(f, h.at(h.uv, s)))
        add(stringResource(R.string.wx_clouds) to share(f, r.coverAt(s)))
        if (air != null) add(stringResource(R.string.wx_air) to air.at(air.usAqi, s).let { if (it.isNaN()) "–" else f.number(it.roundToInt()) })
    }
}

/**
 * (Laid out as Samsung's on 10 December 2026) The day in a sentence over a hairline, then the hours: an hour, now, or a
 * prayer (its own column, at its minute, as Samsung puts sunrise), each with its time, its sky, the chance of rain under
 * a small umbrella, and the temperature as a line with the value written over each point. A touch on a column opens
 * its details; the sentence and the footer open the hours' own page.
 */
@Composable
private fun HoursCard(r: WeatherReading, units: WxUnits, at: Instant, onOpen: (Detail) -> Unit) {
    val f = units.f; val zone = r.zone
    val cols = remember(r) { r.columns(30) }
    val temps = cols.map { r.temperatureAt(it.at) }
    // (Polish hunt, 16 December 2026) Every column as wide as the widest prayer's name, 58 dp at least: with the phone's
    // text at 1.3 "Maghrib" did not fit 58 dp and was lost. The hours scroll sideways, so wider columns only scroll further.
    val nameMeasurer = androidx.compose.ui.text.rememberTextMeasurer(); val nameDensity = LocalDensity.current
    // (Polish hunt, 16 December 2026) And as wide as the widest hour: Urdu's "4 سہ پہر" kept only its "4" at 2.0.
    fun hourLabel(t: Instant) = units.time(t, zone).let { s -> if (' ' in s) s.substringBefore(':') + " " + s.substringAfterLast(' ') else s.substringBefore(':') }
    val colW = remember(cols, f, nameDensity) {
        with(nameDensity) {
            maxOf(58.dp, cols.filter { it.prayer != null }.maxOfOrNull {
                nameMeasurer.measure(f.prayerNameShort(it.prayer!!, it.at.atZone(zone).toLocalDate()), TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 1).size.width.toDp() + 12.dp
            } ?: 58.dp, cols.filter { it.kind == WeatherReading.Column.Kind.HOUR }.maxOfOrNull {
                nameMeasurer.measure(hourLabel(it.at), TextStyle(fontSize = 13.sp), maxLines = 1).size.width.toDp() + 8.dp
            } ?: 58.dp)
        }
    }
    // (Night hunt, 25 December 2026) The hour opened is kept as itself (its kind and its time), not as a place in the row
    // of one reading: the page makes a new reading every minute, and an hour touched closed by itself as it turned. "Now"
    // stays "Now" as it moves; an hour stays that hour as the row moves on, until it has gone.
    fun ofColumn(c: WeatherReading.Column) = c.kind to (if (c.kind == WeatherReading.Column.Kind.NOW) null else c.at)
    var opened by remember(r.fc.latitude to r.fc.longitude) { mutableStateOf<Pair<WeatherReading.Column.Kind, Instant?>?>(null) }
    val picked = opened?.let { o -> cols.indexOfFirst { ofColumn(it) == o } }?.takeIf { it >= 0 }
    val shownIdx = cols.indexOfLast { it.at <= at }.coerceAtLeast(0)
    val band = hoursBand(r, cols)   // (Plan 036 places) the forecast's confidence, ConfidenceUi.kt
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val tempStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Value).merge(Tabular)
    val tempTexts = temps.map { units.temp(it) }
    // (The values stand over the line: room for one line of them, the line's rise and the foot.)
    val tempArea = 40.dp + with(LocalDensity.current) { 18.sp.toDp() }
    val openHours = stringResource(R.string.wx_hourly_more)
    Card(Modifier.animateContentSize(), padding = 0.dp) {
        val told = blendWaitedFor(r)
        Text(if (r.stale) oldLine(r, units) else lineText(r, units), style = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium), color = if (told) Value else Color.Transparent,
            modifier = (if (told) Modifier else Modifier.clearAndSetSemantics { }).fillMaxWidth().clickable(role = Role.Button, onClickLabel = openHours) { onOpen(Detail.TEMP) }
                .padding(start = CardInset, end = CardInset, top = 16.dp, bottom = 12.dp))
        Box(Modifier.padding(horizontal = CardInset).fillMaxWidth().height(0.75.dp).background(Color(0x29FFFFFF)))
        Box(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
            Row {
                cols.forEachIndexed { i, c ->
                    val isPrayer = c.kind == WeatherReading.Column.Kind.PRAYER || c.kind == WeatherReading.Column.Kind.SUNRISE
                    val label = when (c.kind) {
                        WeatherReading.Column.Kind.NOW -> stringResource(R.string.wx_now)
                        WeatherReading.Column.Kind.HOUR -> hourLabel(c.at)
                        else -> prayerName(f, c.prayer!!, c.at, zone)
                    }
                    val rc = r.rainChanceAt(c.at)
                    val wet = !rc.isNaN() && rc >= 20f
                    // (Night hunt, 25 December 2026) TalkBack said "8 PM, 0%": the sky and the temperature are drawn, and nothing said what
                    // the 0% was. An hour is one sentence: "8:00 PM, Clear, 20°, Rain chance 0%"; a prayer its name before its time.
                    val said = listOfNotNull(label.takeIf { c.kind != WeatherReading.Column.Kind.HOUR }, units.time(c.at, zone).takeIf { c.kind != WeatherReading.Column.Kind.NOW },
                        kindWord(r.kindAt(c.at), r.isNight(c.at)), tempTexts[i].takeUnless { temps[i].isNaN() }, rainSaid(f, rc)).joinToString(f.listComma)
                    Column(
                        Modifier.width(colW).semantics { contentDescription = said }
                            .then(if (isPrayer || picked == i) Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (picked == i) Color(0x38FFFFFF) else Color(0x1FFFFFFF)) else Modifier)
                            .clickable(role = Role.Button) { opened = if (picked == i) null else ofColumn(c) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = if (isPrayer) FontWeight.SemiBold else FontWeight.Normal), color = if (isPrayer) Value else Label, maxLines = 1)
                        if (isPrayer) Text(units.time(c.at, zone).substringBefore(' '), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label, maxLines = 1)
                        else Spacer(Modifier.height(14.dp))
                        Spacer(Modifier.height(6.dp))
                        WeatherSign(r.kindAt(c.at), r.isNight(c.at), 28.dp)
                        Spacer(Modifier.height(6.dp))
                        // The chance of rain under a small umbrella (Samsung's), every hour.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(Glyph.UMBRELLA, 10.dp, if (wet) RainBlue else Label)
                            Spacer(Modifier.width(2.dp))
                            Text(share(f, rc), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = if (wet) RainBlue else Label, maxLines = 1)
                        }
                        Spacer(Modifier.height(tempArea))
                    }
                }
            }
            // The temperature as a line under its values (drawn over the columns; touches pass through to them).
            Canvas(Modifier.matchParentSize()) {
                val w = colW.toPx(); val total = w * cols.size
                val lo = temps.filterNot { it.isNaN() }.minOrNull() ?: 0f; val hi = temps.filterNot { it.isNaN() }.maxOrNull() ?: 1f
                val hh = 18.dp.toPx(); val y0 = size.height - 16.dp.toPx() - hh
                fun pt(i: Int) = Offset(w * i + w / 2, y0 + hh * (1f - if (hi - lo < 0.5f) 0.5f else (temps[i] - lo) / (hi - lo)))
                // (Drawn left to right, mirrored in Arabic so the hours run from the right; the values are not mirrored.)
                scale(if (rtl) -1f else 1f, 1f) {
                    confidenceBand(band, temps, w, y0, hh, lo, hi)
                    for (i in 0 until cols.size - 1) {
                        if (temps[i].isNaN() || temps[i + 1].isNaN()) continue
                        drawLine(Brush.linearGradient(listOf(heat(temps[i]), heat(temps[i + 1])), pt(i), pt(i + 1)), pt(i), pt(i + 1), 2.5.dp.toPx(), StrokeCap.Round)
                    }
                    for (i in cols.indices) if (!temps[i].isNaN()) drawCircle(if (i == shownIdx) Color(0xFFF1E1B8) else Color.White, if (i == shownIdx) 4.5.dp.toPx() else 3.dp.toPx(), pt(i))
                }
                for (i in cols.indices) {
                    if (temps[i].isNaN()) continue
                    val p = pt(i); val x = if (rtl) total - p.x else p.x
                    val lay = measurer.measure(tempTexts[i], tempStyle)
                    drawText(lay, topLeft = Offset(x - lay.size.width / 2f, p.y - 5.dp.toPx() - lay.size.height))
                }
            }
        }
        // (Mercury: a touch on an hour opens all of it, in a small grid.)
        AnimatedVisibility(picked != null) {
            val c = cols.getOrNull(picked ?: 0) ?: return@AnimatedVisibility
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)) {
                Text(units.time(c.at, zone) + " · " + kindWord(r.kindAt(c.at), r.isNight(c.at)), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value)
                Spacer(Modifier.height(10.dp))
                DetailGrid(hourPairs(r, units, c.at))
            }
        }
        FooterLink(openHours) { onOpen(Detail.TEMP) }
    }
}

/** "Rain chance 20%", as TalkBack says it where the page has an umbrella; null where the forecast does not say. */
@Composable
private fun rainSaid(f: Formatter, v: Float): String? = if (v.isNaN()) null else stringResource(R.string.wx_rain_chance) + " " + share(f, v)

/** (Samsung's "48-hour forecast ›", "15-day forecast ›") A card's way on, small at its foot, at the end side. */
@Composable
private fun FooterLink(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = CardInset),
        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Text("$text ›", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Label, maxLines = 1)
    }
}

/**
 * (25 December 2026) Whether the day's sentence may be said: not while the models' blend is on its way ([Forecast.blendComing], a first
 * forecast on a slow line), or it would say 24° and a moment later 25°. Its line is kept free meanwhile, [SENTENCE_WAIT_MS] at most.
 */
@Composable
private fun blendWaitedFor(r: WeatherReading): Boolean {
    val coming = r.fc.blendComing
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(coming) { waited = false; if (coming) { kotlinx.coroutines.delay(SENTENCE_WAIT_MS); waited = true } }
    return !coming || waited
}
private const val SENTENCE_WAIT_MS = 5_000L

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
    // (Night hunt, 25 December 2026) The note under it says the rain; but a sentence that says "clear" or "sunny" may not leave it at that:
    // "Clear tonight, 13° by Fajr." stood over 70% of rain at 9 PM.
    val promises = when (line) { is WeatherReading.Line.Day -> line.kind; is WeatherReading.Line.Night -> line.kind } == SkyKind.CLEAR
    val more = spell?.takeIf { !said || promises }?.let { s ->
        val whenText = s.from?.let { hourString(R.string.wx_from_hour, units.time(it, r.zone)) }
            ?: s.after?.let { stringResource(R.string.wx_after, f.prayerName(it)) } ?: stringResource(R.string.wx_before_fajr)
        // (Spanish: "12:00 p. m." ends with the sentence's own full stop.)
        stringResource(if (s.kind == SkyKind.RAIN) R.string.wx_line_rain else R.string.wx_line_dust, whenText).replace("..", ".")
    }
    return if (more == null) main else "$main $more"
}

/**
 * (26 December 2026) Where [Urgent] stands. The air's answer comes last, on a slow line seconds after the page: the dust's card pushed
 * all under it down at one stroke. It opens there now and the page gives way, as the Adhan page's does for what is to be fixed; and it
 * closes so. Known already, or in another place (the caller's key), it stands from the first frame.
 */
@Composable
private fun UrgentSlot(r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val any = remember(r) { r.insights().any { it.urgent() } }
    // (What it said, for as long as it is closing.)
    val last = remember { arrayOf(r) }
    if (any) last[0] = r
    val moves = com.noor.app.ui.components.LocalAmbientMotion.current
    fun <T> calm() = androidx.compose.animation.core.tween<T>(com.noor.app.ui.components.NoorMotion.Standard, easing = com.noor.app.ui.components.NoorMotion.Ease)
    AnimatedVisibility(any,
        enter = if (moves) androidx.compose.animation.expandVertically(calm(), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(calm()) else androidx.compose.animation.EnterTransition.None,
        exit = if (moves) androidx.compose.animation.shrinkVertically(calm(), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(calm()) else androidx.compose.animation.ExitTransition.None) {
        Box(Modifier.padding(top = CardGap)) { Urgent(last[0], units, onOpen) }
    }
}

private fun WeatherReading.Insight.urgent() = this is WeatherReading.Insight.Rain || this is WeatherReading.Insight.Dust

/**
 * (Laid out as Samsung's "Windy today" on 10 December 2026) Rain or dust on its way (or here), right under the hours, and
 * only when there is some: a small headline with its sign, then one sentence and the figure, large, at the end. More
 * than one, swiped, with page dots. Each opens its page: rain's, or the air's for dust.
 */
@Composable
private fun Urgent(r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val items = remember(r) { r.insights().filter { it.urgent() } }
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    Card(padding = 0.dp) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { i -> Highlight(items[i], r, units, onOpen) }
        if (items.size > 1) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(items.size) { i -> Box(Modifier.padding(horizontal = 3.dp).size(6.dp).clip(CircleShape).background(if (i == pager.currentPage) Value else Color(0x55FFFFFF))) }
        }
    }
}

/**
 * (Polish hunt, 15 December 2026) [time] (the clock time of [t]) with "tomorrow" ([tomorrow]) when [t] falls on the day
 * after [after]'s, in [zone]. (Night hunt, 25 December 2026) And with its weekday ([later]) when it is later than the day
 * after [now]'s: dust is followed for up to two and a half days, and its end on Friday was "tomorrow" on Wednesday.
 */
internal fun dayTime(time: String, t: Instant, after: Instant, zone: java.time.ZoneId, tomorrow: (String) -> String, now: Instant = after,
    later: (java.time.DayOfWeek, String) -> String = { d, s -> "$d $s" }): String =
    t.atZone(zone).toLocalDate().let { d ->
        if (!d.isAfter(after.atZone(zone).toLocalDate())) time
        else if (d.isAfter(now.atZone(zone).toLocalDate().plusDays(1))) later(d.dayOfWeek, time) else tomorrow(time)
    }

/** [t]'s clock time, with its day where that is not [after]'s ([dayTime]): "3:00 PM tomorrow", "Fri 3:00 PM". */
@Composable
internal fun timeWithDay(t: Instant, after: Instant, r: WeatherReading, units: WxUnits): String {
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    return dayTime(units.time(t, r.zone), t, after, r.zone, { res.getString(R.string.wxa_tomorrow, it) }, r.now) { d, s -> units.f.weekdayShort(d) + " " + s }
}

/**
 * (Night hunt, 25 December 2026) When rain is likely, in the note, the Rain tile and the Rain page alike: "Likely 3:00 PM –
 * 5:00 PM"; "Likely until 5:00 PM" when its hour is the present one; "Likely from 3:00 PM" where no end can be said
 * ([WeatherReading.rainUntil]).
 */
@Composable
internal fun rainWhen(from: Instant, r: WeatherReading, units: WxUnits): String {
    @Composable fun time(t: Instant, after: Instant) = rainTime(t, after, r, units)
    val until = r.rainUntil(from) ?: return hourString(R.string.wx_rain_from, time(from, r.now))
    return if (from <= r.now) hourString(R.string.wx_rain_until, time(until, r.now))
        else stringResource(R.string.wx_rain_between, time(from, r.now), time(until, from))
}

/** (A clock time stays on one line: the tile said "Likely 7:00 PM – 9:00", and "PM" under it.) */
@Composable
private fun rainTime(t: Instant, after: Instant, r: WeatherReading, units: WxUnits): String =
    units.time(t, r.zone).let { timeWithDay(t, after, r, units).replace(it, it.replace(' ', '\u00A0')) }

/**
 * (26 December 2026) The day ahead's rain on its tile and at the head of its page: when it is likely ([rainWhen]); where it is not, but some
 * millimetres are forecast, their hour with its chance, "Next chance: 1:00 PM, 20%"; else none expected.
 */
@Composable
internal fun rainAhead(r: WeatherReading, units: WxUnits): String = r.nextRain?.let { rainWhen(it, r, units) }
    ?: r.slightRain?.let { (at, chance) ->
        stringResource(R.string.wx_rain_next_day, if (at <= r.now) stringResource(R.string.wx_now) else rainTime(at, r.now, r, units), units.f.percent(chance)) }
    ?: stringResource(R.string.wx_rain_none)

/** How many hours, rounded up and at least one, the dust of [item] lasts from now (or from when it starts). */
internal fun dustHours(now: Instant, item: WeatherReading.Insight.Dust): Int =
    Math.ceil(java.time.Duration.between(if (item.now) now else item.from, item.until).toMinutes() / 60.0).toInt().coerceAtLeast(1)

private val Amber = Color(0xFFF1C878)
/** [said]: the line as TalkBack reads it, where a dash in it stands for a word. */
private class HL(val glyph: Glyph, val head: String, val line: String, val figure: String, val said: String? = null)

@Composable
private fun Highlight(item: WeatherReading.Insight, r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val f = units.f; val zone = r.zone
    // (Polish hunt, 15 December 2026) A time on another day than the one before it says so ("12:00 PM tomorrow"): at
    // 10:39 PM the card said "In the air 12:00 PM – 1:00 PM", as if at noon today, long past.
    @Composable fun at(t: Instant, after: Instant) = timeWithDay(t, after, r, units)
    val hl = when (item) {
        is WeatherReading.Insight.Rain -> HL(Glyph.UMBRELLA, stringResource(R.string.wx_hl_rain), rainWhen(item.from, r, units), f.percent(item.chance),
            r.rainUntil(item.from)?.takeIf { item.from > r.now }?.let { stringResource(R.string.wx_fog_between, at(item.from, r.now), at(it, item.from)) })
        is WeatherReading.Insight.Dust -> HL(Glyph.AIR, stringResource(if (item.now) R.string.wx_hl_dust_now else R.string.wx_hl_dust),
            if (item.now) hourString(R.string.wx_ins_dust_now, at(item.until, r.now)) else stringResource(R.string.wx_ins_dust_v, at(item.from, r.now), at(item.until, item.from)),
            // (Self-review, 10 December 2026: the big figure repeated the time already in the line.) How long the dust
            // lasts, as the line says from when to when. (Polish hunt, 15 December 2026) In the language's own words for
            // hours, as the Moon's age: "ساعتان", "٣ ساعات" in Arabic (it was "١ س"), "2 h" in English.
            dustHours(r.now, item).let { n -> androidx.compose.ui.res.pluralStringResource(R.plurals.moon_age_hours, n, f.number(n)) })
        else -> return
    }
    Column(Modifier.fillMaxWidth().then(if (hl.said == null) Modifier else Modifier.semantics { contentDescription = "${hl.head}, ${hl.said}, ${hl.figure}" })
        .clickable(role = Role.Button) { onOpen(if (item is WeatherReading.Insight.Rain) Detail.RAIN else Detail.AIR) }
        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(hl.glyph, 15.dp, Amber)
            Spacer(Modifier.width(6.dp))
            Text(hl.head, style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Amber, maxLines = 1)
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(hl.line, style = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(hl.figure, style = TextStyle(fontFamily = Plex, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold).merge(Tabular), color = Value, maxLines = 1)
        }
    }
}

/**
 * (Laid out as Samsung's on 10 December 2026) Yesterday, today and six more, each on a line: the day, the chance of rain
 * under a small umbrella, the day's sky and the night's, the high and the low. No range bars. The rest of the fifteen
 * behind the footer. A touch on a day opens its details (Mercury's, Apple's).
 */
@Composable
private fun DaysCard(r: WeatherReading, units: WxUnits, onDay: (LocalDate) -> Unit) {
    val f = units.f
    val days = remember(r) { r.days() }
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) days else days.take(8)
    // (Polish hunt, 16 December 2026) With large text the figures kept their 46 and 38 dp: "10%" lost its "%", "29°" its
    // degree sign, and the days' names were cut ("Satur…"). The columns are now as wide as their widest figure (as
    // before at the usual size), and where a name does not fit beside them it stands on a line of its own above them.
    val yesterday = stringResource(R.string.wx_yesterday); val todayWord = stringResource(R.string.wx_today)
    val names = days.map { d -> when { d.yesterday -> yesterday; d.today -> todayWord; else -> d.date.dayOfWeek.getDisplayName(DayStyle.FULL, f.locale) } }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    val shareStyle = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium).merge(Tabular)
    val tempStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold).merge(Tabular)
    val nameStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    fun widest(texts: List<String>, style: TextStyle) = with(density) { texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width.toDp() } ?: 0.dp }
    val rainW = maxOf(46.dp, 14.dp + widest(days.map { share(f, it.rainChance) }, shareStyle) + 2.dp)
    val tempW = maxOf(38.dp, widest(days.flatMap { listOf(units.temp(it.high), units.temp(it.low)) }, tempStyle) + 2.dp)
    Card(Modifier.animateContentSize(), padding = 0.dp) {
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val nameRoom = maxWidth - CardInset * 2 - rainW - 26.dp - 8.dp - 26.dp - 10.dp - tempW * 2
        val ownLine = widest(names, nameStyle) > nameRoom
        Column {
        shown.forEachIndexed { k, d ->
            val name = names[k]
            val dim = if (d.yesterday) 0.55f else 1f
            val wet = !d.rainChance.isNaN() && d.rainChance >= 20f
            val nameText: @Composable (Modifier) -> Unit = { m ->
                Text(name, style = TextStyle(fontSize = 16.sp, fontWeight = if (d.today) FontWeight.SemiBold else FontWeight.Medium), color = Value.copy(alpha = dim), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = m)
            }
            // (Night hunt, 25 December 2026) As one sentence for TalkBack, which said "Today, 0%, 24°, 14°": "Today, Sunny, High 24°,
            // low 14°, Rain chance 0%, Night: Clear". Yesterday opens nothing: no button.
            val said = listOfNotNull(name, kindWord(d.dayKind, false), if (d.high.isNaN() || d.low.isNaN()) null else stringResource(R.string.wg_cd_hl, units.temp(d.high), units.temp(d.low)),
                rainSaid(f, d.rainChance), stringResource(R.string.w_sky_night) + ": " + kindWord(d.nightKind, true)).joinToString(f.listComma)
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = said }
                .then(if (d.yesterday) Modifier else Modifier.clickable(role = Role.Button) { onDay(d.date) }).padding(horizontal = CardInset).then(if (ownLine) Modifier.padding(top = 8.dp) else Modifier)) {
            if (ownLine) nameText(Modifier)
            Row(Modifier.fillMaxWidth().heightIn(min = if (ownLine) 40.dp else 52.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ownLine) Spacer(Modifier.weight(1f)) else nameText(Modifier.weight(1f))
                Row(Modifier.width(rainW).graphicsLayer { alpha = dim }, verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.UMBRELLA, 11.dp, if (wet) RainBlue else Label)
                    Spacer(Modifier.width(3.dp))
                    Text(share(f, d.rainChance), style = shareStyle, color = if (wet) RainBlue else Label, maxLines = 1)
                }
                Box(Modifier.graphicsLayer { alpha = dim }) { WeatherSign(d.dayKind, false, 26.dp) }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.graphicsLayer { alpha = dim }) { WeatherSign(d.nightKind, true, 26.dp) }
                Spacer(Modifier.width(10.dp))
                Text(units.temp(d.high), style = tempStyle, color = Value.copy(alpha = dim), modifier = Modifier.width(tempW), textAlign = TextAlign.End, maxLines = 1)
                Text(units.temp(d.low), style = tempStyle.copy(fontWeight = FontWeight.Medium), color = Label.copy(alpha = Label.alpha * dim), modifier = Modifier.width(tempW), textAlign = TextAlign.End, maxLines = 1)
            }
            }
            ConfidenceLine(r, units, d.date, Modifier.padding(horizontal = CardInset))
        }
        }
        }
        if (days.size > 8) FooterLink(if (all) stringResource(R.string.wx_fewer) else stringResource(R.string.wx_15d, f.number(days.count { !it.yesterday }))) { all = !all }
        else Spacer(Modifier.height(6.dp))
    }
}

/**
 * (Round 10, laid out as Samsung's on 10 December 2026) The Sun's real height through the day where the prayers are for
 * (Minhad's own Sun, the one the prayer times come from), from an hour before Fajr to an hour after Isha: the horizon
 * across, the day's arc in gold, the night below it dim, each prayer a small mark where the Sun is at its time. Under
 * the arc only the sunrise and the sunset, each under the place it crosses the horizon. Tapping it opens the Sun's page.
 */
@Composable
private fun SunCard(r: WeatherReading, units: WxUnits, point: GeoPoint, onClick: () -> Unit) {
    val zone = r.zone
    // (Round 12) The Sun's own day, not the clock's: see WeatherReading.sunDay.
    val sd = r.sun
    val rise = sd.rise; val set = sd.set
    val today = sd.prayers
    val a = (today.firstOrNull { it.first == Prayer.FAJR }?.second?.epochSecond ?: (sd.noon - 8 * 3600)) - 80 * 60
    val b = (today.firstOrNull { it.first == Prayer.ISHA }?.second?.epochSecond ?: (sd.noon + 8 * 3600)) + 80 * 60
    val track = remember(a, b, point) { (0..96).map { k -> val t = a + (b - a) * k / 96; t to SunPath.elevation(Instant.ofEpochSecond(t), point).toFloat() } }
    val top = maxOf(30f, track.maxOf { it.second }); val bottom = minOf(-12f, track.minOf { it.second })
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    fun fx(t: Long) = ((t - a).toFloat() / (b - a)).coerceIn(0f, 1f)
    Card(padding = 0.dp, onClick = onClick) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp)) {
            val wDp = maxWidth; val chartH = 92.dp
            Column {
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
                    // The prayers on the Sun's path (Minhad's own marks; their names and times are on the Sun's page).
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
                Box(Modifier.fillMaxWidth().height(52.dp))
            }
            // Sunrise and sunset, each under where the Sun crosses the horizon (Samsung's two times, nothing more).
            listOf(Triple(rise, Glyph.RISE, R.string.wx_sunrise), Triple(set, Glyph.SET, R.string.wx_sunset)).forEach { (t, g, name) ->
                if (t == null) return@forEach
                val x = wDp * (if (rtl) 1f - fx(t) else fx(t))
                val desc = stringResource(name)
                Column(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset(x = (x - 48.dp).coerceIn(4.dp, wDp - 100.dp), y = chartH + 4.dp).width(96.dp)
                    .semantics(mergeDescendants = true) { contentDescription = desc },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(g, 16.dp)
                    // (Polish hunt, 16 December 2026) Set a little smaller where it does not fit its 96 dp: Urdu's "5:29 سہ پہر"
                    // at 1.3 broke in two and lost "سہ پہر". Where it fits, as before. (Emulator, 21 December 2026: at 2.0 the
                    // smallest size still grew with the font and "5:34 سہ پہ" lost its last letter: above 1.3 it grows no further.)
                    androidx.compose.foundation.text.BasicText(units.time(Instant.ofEpochSecond(t), zone).replace(' ', '\u00A0'),
                        style = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Value).merge(Tabular), maxLines = 1,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = (11 * com.noor.app.ui.components.limitedGrowth(1.3f)).sp, maxFontSize = 17.sp, stepSize = 0.5.sp))
                }
            }
        }
    }
}

/**
 * (Laid out as Samsung's on 10 December 2026) The Moon: its phase, moonrise and moonset, and Minhad's own picture of it as
 * it is tonight at the end. Tapping it opens the Moon page (its age, its path, the coming phases and the Hijri date).
 */
@Composable
private fun MoonCard(r: WeatherReading, units: WxUnits, point: GeoPoint, hijri: String, onOpenMoon: (() -> Unit)?) {
    val zone = r.zone
    val state = remember(r.now.epochSecond / 600, point) { Moon.at(r.now, point) }
    val (rise, set) = remember(r.today, point, zone) { Moon.riseSet(r.today, zone, point) }
    val sizePx = with(LocalDensity.current) { 64.dp.roundToPx() }
    val assets = LocalContext.current.assets
    val pictures = remember(sizePx) { com.noor.app.ui.moon.MoonPictures(assets, sizePx) }
    val phase = stringResource(com.noor.app.ui.moon.PHASES[Moon.phaseIndex(state.elongation)])
    Card(onClick = onOpenMoon, modifier = Modifier.semantics { if (hijri.isNotEmpty()) contentDescription = "$phase, $hijri" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(phase, style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), color = Value, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // (Polish hunt, 16 December 2026) Moonrise and moonset side by side where they fit, the moonset under the
                // moonrise where they do not: in Urdu at 1.3 the moonset lost its "سہ پہر". Each time is kept whole.
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Triple(rise, Glyph.RISE, R.string.wx_moonrise), Triple(set, Glyph.SET, R.string.wx_moonset)).forEachIndexed { k, (t, g, name) ->
                        val desc = stringResource(name)
                        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(g, 15.dp)
                            Spacer(Modifier.width(5.dp))
                            Text(t?.let { units.time(it, zone).replace(' ', '\u00A0') } ?: "–", style = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                com.noor.app.ui.moon.MoonPicture(state, pictures, false, Modifier.size(64.dp))
            }
        }
    }
}

@Composable
internal fun compassWord(deg: Float): String {
    if (deg.isNaN()) return "–"
    val i = (((deg % 360f) + 360f) % 360f / 45f).roundToInt() % 8
    return stringResource(listOf(R.string.wx_dir_n, R.string.wx_dir_ne, R.string.wx_dir_e, R.string.wx_dir_se, R.string.wx_dir_s, R.string.wx_dir_sw, R.string.wx_dir_w, R.string.wx_dir_nw)[i])
}

/**
 * (10 December 2026) A detail tile as Samsung's: its sign and name small at the top, a short verdict under them, the
 * [visual] in the middle, then the [value] large at the foot (its [unit] small on its baseline) and an optional bar
 * [under] it. The two tiles of a row are as tall as each other; the middle takes what is left.
 */
@Composable
private fun Tile(label: String, glyph: Glyph, verdict: String, value: String?, unit: String?, modifier: Modifier, onClick: (() -> Unit)? = null,
                 under: (@Composable () -> Unit)? = null,
                 /** (10 December 2026, the owner: "they could be more informative") One line of what is coming, under the
                  *  value (Apple's tile footers): when the UV is strong, the gusts, the day's range, when the clouds clear. */
                 note: String? = null,
                 /** (10 December 2026, the owner: the squares looked "empty and lifeless") The tile's own colour, by what it
                  *  shows and how much: a soft light from its top corner, and its little drawing in it. */
                 accent: Color? = null,
                 /** Drawn across the whole tile, behind its words (the humidity's water). */
                 fill: (androidx.compose.ui.graphics.drawscope.DrawScope.(Float) -> Unit)? = null,
                 /** How many lines the [verdict] may take at the usual text size. */
                 verdictLines: Int = 2,
                 /** (Its drawing sets itself when it first comes into sight: [FirstSight].) */
                 visual: (@Composable BoxScope.(FirstSight) -> Unit)? = null) {
    val sight = rememberFirstSight()
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val glow: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = if (accent == null && fill == null) null else ({
        fill?.invoke(this, sight.now)
        if (accent != null) drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.09f), Color.Transparent),
            center = Offset(if (rtl) 0f else size.width, 0f), radius = size.maxDimension * 0.9f))
    })
    Card(modifier.fillMaxHeight(), padding = 16.dp, onClick = onClick, glow = glow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(glyph, 14.dp, color = accent?.let { androidx.compose.ui.graphics.lerp(Label, it, 0.75f) } ?: Label)
            Spacer(Modifier.width(6.dp))
            // (Polish hunt, 16 December 2026) Two lines where one is not enough: "الأشعة فوق البنفسجية" was cut already at 1.3.
            Text(label, style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium), color = Label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // (0.36, the nine languages) A verdict longer than the tile takes a second line; longer still, it is set smaller (to 13 sp) before it is cut.
        // (Polish hunt, 16 December 2026) With large text a third line before it is cut ("About the same as the day b…" at 1.3).
        val density = androidx.compose.ui.platform.LocalDensity.current
        val large = density.fontScale > 1.15f
        // (Polish hunt, 16 December 2026) Above 1.3 the smallest size the words may take grows no further, so at 2.0 a
        // long verdict or note is set smaller instead of cut ("About the same as the day b…", "Some clo…" at 2.0).
        val g = com.noor.app.ui.components.limitedGrowth(1.3f)
        androidx.compose.foundation.text.BasicText(verdict, style = TextStyle(fontSize = 16.5.sp, lineHeight = (22f / 16.5f).em, fontWeight = FontWeight.Medium, color = Value),
            maxLines = if (large) 3 else verdictLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = (13 * g).sp, maxFontSize = 16.5.sp, stepSize = 0.5.sp))
        // (Polish hunt, 16 December 2026) The little drawing (the UV's curve, the compass, the pressure dial, the felt
        // temperature's scale...) is a picture: its words grow with the font size up to 1.3 and no further, or at 2.0
        // they ran into each other and out of it ("6:00 AM7:00", "W 2…", "Actual temperatur").
        val drawing = if (density.fontScale > 1.3f) androidx.compose.ui.unit.Density(density.density, 1.3f) else density
        Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = if (visual != null) 56.dp else 36.dp).padding(vertical = 10.dp).firstSight(sight), contentAlignment = Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides drawing) { visual?.invoke(this, sight) }
        }
        if (value != null) Row {
            androidx.compose.foundation.text.BasicText(value, style = TextStyle(fontFamily = Plex, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Value).merge(Tabular),
                maxLines = 1, modifier = Modifier.alignByBaseline(),
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 30.sp, stepSize = 1.sp))
            if (unit != null) Text(if (unit == "%" || unit == "٪") unit else " $unit", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value.copy(alpha = 0.85f), maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        // (Polish hunt, 16 December 2026) A note that does not fit its two lines is set a little smaller before it is cut
        // ("Little change for 24 ho…" with large text). Where it fits, as before.
        if (!note.isNullOrEmpty()) androidx.compose.foundation.text.BasicText(note, style = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Label).merge(Tabular),
            maxLines = if (large) 3 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = (10.5f * g).sp, maxFontSize = 12.5.sp, stepSize = 0.5.sp))
        if (under != null) { Spacer(Modifier.height(10.dp)); under() }
    }
}

/** An instrument that stands as it is. */
private val STILL = FirstSight(still = true)

/** A grey track filled from the start to [fraction] (Samsung's humidity bar). */
@Composable
private fun FillBar(fraction: Float, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(8.dp).mirrorRtl()) {
        val y = size.height / 2; val w = size.width
        drawLine(Color(0x33FFFFFF), Offset(size.height / 2, y), Offset(w - size.height / 2, y), size.height, StrokeCap.Round)
        val x = (w * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
        drawLine(color, Offset(size.height / 2, y), Offset(x - size.height / 2, y), size.height, StrokeCap.Round)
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
/** The band of the UV index, a whole number as the WHO gives it and as it is shown (0–2, 3–5, 6–7, 8–10, 11 and up):
 *  5.6 is shown as 6, and was called "Moderate" beside it. */
internal fun uvBand(uv: Float) = when (if (uv.isNaN()) 0 else uv.roundToInt()) { in Int.MIN_VALUE..2 -> 0; in 3..5 -> 1; 6, 7 -> 2; in 8..10 -> 3; else -> 4 }
internal val UV_WORDS = listOf(R.string.wx_uv_0, R.string.wx_uv_1, R.string.wx_uv_2, R.string.wx_uv_3, R.string.wx_uv_4)

/**
 * (10 December 2026) The air, as Samsung's card: its name, then the verdict with the index, large ("Moderate (81)"), and
 * one bar, its band lit in the band's colour. What to do about it is on the page it opens. In the Gulf the dust makes
 * this the detail that matters most.
 */
@Composable
private fun AirCard(r: WeatherReading, units: WxUnits, onClick: () -> Unit) {
    if (r.fc.air == null) return
    val f = units.f
    val aqi = r.aqi; val band = aqiBand(aqi)
    Card(onClick = onClick) {
        Text(stringResource(R.string.wx_m_air), style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium), color = Label, maxLines = 1)
        Text(if (band < 0) "–" else stringResource(AQI_WORDS[band]) + " (" + f.number(aqi.roundToInt()) + ")",
            style = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold).merge(Tabular), color = Value, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(8.dp).mirrorRtl()) {
            val y = size.height / 2; val w = size.width; val cap = size.height / 2
            drawLine(Color(0x33FFFFFF), Offset(cap, y), Offset(w - cap, y), size.height, StrokeCap.Round)
            if (band >= 0) {
                // (The six bands of the US index, equal steps along the bar.)
                val a = w * band / 6f; val b = w * (band + 1) / 6f
                drawLine(aqiColor(aqi), Offset(a + cap, y), Offset(b - cap, y), size.height, StrokeCap.Round)
            }
        }
    }
}

/** The Beaufort scale's words for a wind of [kmh] (Samsung's "There is a light breeze"). */
internal fun beaufort(kmh: Float): Int = when { kmh.isNaN() || kmh < 2 -> 0; kmh < 6 -> 1; kmh < 12 -> 2; kmh < 20 -> 3; kmh < 29 -> 4; kmh < 39 -> 5; kmh < 62 -> 6; else -> 7 }
internal val BFT = listOf(R.string.wx_bft_0, R.string.wx_bft_1, R.string.wx_bft_2, R.string.wx_bft_3, R.string.wx_bft_4, R.string.wx_bft_5, R.string.wx_bft_6, R.string.wx_bft_7)

/** A change with its sign, to a tenth ("+1.2", "-0.8"); one that rounds to nothing has none (it was "-0.0"). */
internal fun signedTenth(v: Float): String = String.format(java.util.Locale.ROOT, "%+.1f", v).let { if (it == "-0.0" || it == "+0.0") "0.0" else it }

internal fun mmText(units: WxUnits, mm: Float): String = if (mm.isNaN() || mm < 0.05f) units.f.number(0) else units.f.decimal(String.format(java.util.Locale.ROOT, if (units.fahrenheit) "%.2f" else "%.1f", (if (mm.isNaN()) 0f else mm) / (if (units.fahrenheit) 25.4f else 1f)))

/**
 * (10 December 2026) The detail tiles, two to a row, in Samsung's order (UV and humidity, wind and dew point, pressure
 * and visibility), then Minhad's own (feels like and rain, sunshine and clouds, the sea). Each tile as Samsung's: its
 * name, a short verdict, a picture, and the value large at its foot; the rest is on the page it opens.
 */
@Composable
private fun Details(r: WeatherReading, units: WxUnits, onOpen: (Detail) -> Unit) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly
    val now = r.now.epochSecond; val hour0 = r.hourStart
    fun t(at: Long) = units.time(Instant.ofEpochSecond(at), zone)
    val today = r.now.atZone(zone).toLocalDate()
    val dayStart = today.atStartOfDay(zone).toEpochSecond(); val dayEnd = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
    // Today's lowest and highest of an hourly value (the humidity's and dew point's notes).
    fun dayRange(v: FloatArray): Pair<Float, Float>? {
        var lo = Float.POSITIVE_INFINITY; var hi = Float.NEGATIVE_INFINITY
        for (i in 0 until h.size) if (h.time[i] in dayStart until dayEnd && !v[i].isNaN()) { lo = minOf(lo, v[i]); hi = maxOf(hi, v[i]) }
        return if (lo <= hi) lo to hi else null
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TileRow { m ->
            // UV: how strong now, in words; the number; Samsung's rainbow bar with a knob at it.
            val uv = r.uv
            Tile(stringResource(R.string.wx_uv), Glyph.SUN, stringResource(R.string.wx_word_now, stringResource(UV_WORDS[uvBand(uv)])),
                if (uv.isNaN()) "–" else f.number(uv.roundToInt()), null, m, { onOpen(Detail.UV) },
                accent = UV_COLORS[uvBand(uv)], note = uvNote(r, dayEnd, ::t), visual = { sight ->
                    // (10 December 2026, the owner: "more informative, not only more text") Today's UV through the day, where it is now.
                    val from = today.atTime(6, 0).atZone(zone).toEpochSecond(); val to = today.atTime(19, 0).atZone(zone).toEpochSecond()
                    val day = (0..13).map { h.at(h.uv, from + it * 3600L) }
                    if (day.all { it.isNaN() }) UvArc(if (uv.isNaN()) 0f else uv / 11f, sight)
                    else Column(Modifier.fillMaxHeight().heightIn(max = 150.dp)) { UvDay(day.map { if (it.isNaN()) 0f else it }, ((now - from) / (to - from).toFloat()), Modifier.weight(1f).heightIn(min = 58.dp), sight); AxisLabels(t(from), t(to)) }
                })
            // Humidity: against the same hour yesterday (Samsung's "Similar to yesterday"); a bar filled to it.
            val hum = r.humidity; val before = h.at(h.humidity, now - 86_400L)
            val cmp = if (hum.isNaN() || before.isNaN()) null else (hum - before).let { d -> when { abs(d) < 5f -> R.string.wx_cmp_same; d > 0 -> R.string.wx_cmp_higher; else -> R.string.wx_cmp_lower } }
            Tile(stringResource(R.string.wx_humidity), Glyph.DROP, if (cmp != null) stringResource(cmp) else stringResource(listOf(R.string.wx_hum_0, R.string.wx_hum_1, R.string.wx_hum_2, R.string.wx_hum_3)[humBand(r.dewPoint)]),
                pct(f, hum), f.percentSign, m, { onOpen(Detail.HUMIDITY) },
                accent = Color(0xFF5FD4F5), note = dayRange(h.humidity)?.let { (lo, hi) -> stringResource(R.string.wx_note_range, f.percent(lo.roundToInt()), f.percent(hi.roundToInt())) },
                fill = if (hum.isNaN()) null else {
                    // The water's surface is the next day's humidity, hour by hour, from now at the start.
                    val next = (0..24).map { h.at(h.humidity, now + it * 3600L).let { v -> if (v.isNaN()) hum else v } / 100f };
                    { p -> waterCurve(if (p >= 1f) next else next.map { it * p }, rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) } })
        }
        TileRow { m ->
            // Wind: in words; the compass with the way it comes from and its speed in the middle (no number under it).
            Tile(stringResource(R.string.wx_wind), Glyph.WIND, stringResource(BFT[beaufort(r.wind)]), null, null, m, { onOpen(Detail.WIND) }, accent = Color(0xFF5CE0C6),
                note = if (r.gusts.isNaN()) null else stringResource(R.string.wx_gusts) + " " + units.speed(r.gusts) + " " + stringResource(speedUnit(units))) {
                // (11 December 2026) The compass with its degrees: the arrow points to where the wind comes from (WindCompass);
                // in the middle the point and bearing, then the speed in the units chosen.
                val pt = windPointShort(r.windFrom); val deg = windDegrees(units.f, r.windFrom)
                WindCompass(r.windFrom, 120.dp, units.f, centre = listOf(if (pt.length <= 3) "$pt $deg" else deg, units.speed(r.wind), stringResource(speedUnit(units))),
                    sway = swayDeg(r.wind, r.gusts), sight = it, description = stringResource(R.string.wx_wind_from, compassWord(r.windFrom)) + listComma(units.f) + deg)
            }
            // Dew point: how the air feels by it (Samsung's "Noticeably humid"); the value.
            val dp = r.dewPoint
            // (10 December 2026: the tile stood beside the wind's compass with nothing in its middle) Where the dew point
            // stands from dry to muggy, the four bands of its word.
            Tile(stringResource(R.string.wx_obs_dew), Glyph.DROP, stringResource(listOf(R.string.wx_hum_0, R.string.wx_hum_1, R.string.wx_hum_2, R.string.wx_hum_3)[humBand(dp)]),
                units.temp(dp), null, m, { onOpen(Detail.HUMIDITY) }, accent = COMFORT[humBand(dp)],
                note = dayRange(h.dewPoint)?.let { (lo, hi) -> stringResource(R.string.wx_note_range, units.temp(lo), units.temp(hi)) }, visual = if (dp.isNaN()) null else ({
                    // (A day's dew point line was tried and read as a flat stripe: the drop and where it stands among the bands say more.)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        DewDrop(dp, Modifier.height(62.dp), it); Spacer(Modifier.height(10.dp)); ComfortScale(dp, it) } }))
        }
        TileRow { m ->
            // Pressure: the trend in words; the ring gauge with the value and unit inside.
            val tr = r.pressureTrend
            Tile(stringResource(R.string.wx_pressure), Glyph.GAUGE, stringResource(when { tr.isNaN() || abs(tr) < 0.6f -> R.string.wx_steady; tr > 0 -> R.string.wx_rising; else -> R.string.wx_falling }),
                null, null, m, { onOpen(Detail.PRESSURE) }, accent = Color(0xFFB59CFF),
                note = if (tr.isNaN()) null else stringResource(R.string.wx_note_hours,
                    com.noor.app.util.ltrFigure(f.decimal(signedTenth(tr))) + " " + stringResource(R.string.wx_hpa_short), f.number(3))) {
                PressureDial(r.pressure, tr, if (r.pressure.isNaN()) "–" else f.number(r.pressure.roundToInt()), stringResource(R.string.wx_hpa_short), it)
            }
            // Visibility: how far, in words; the distance.
            val vis = r.visibilityKm
            val vb = when { vis.isNaN() -> 0; vis >= 10f -> 0; vis >= 4f -> 2; else -> 3 }
            Tile(stringResource(R.string.wx_visibility), Glyph.EYE,
                if (r.dustNow >= WeatherReading.DUSTY) stringResource(R.string.wx_vis_dust) else stringResource(listOf(R.string.wx_vis_0, R.string.wx_vis_1, R.string.wx_vis_2, R.string.wx_vis_3)[vb]),
                units.dist(vis), stringResource(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km), m, { onOpen(Detail.VISIBILITY) },
                accent = if (r.dustNow >= WeatherReading.DUSTY) Color(0xFFD9B98A) else Color(0xFF8EC5F0),
                note = visLow(r, vis)?.let { (km, at) -> hourString(R.string.wx_note_vis_low, units.dist(km) + " " + stringResource(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km), timeWithDay(Instant.ofEpochSecond(at), r.now, r, units)) }
                    ?: if (vis.isNaN()) null else stringResource(R.string.wx_note_steady, f.number(24)), visual = { HazeHills(vis, r.dustNow >= WeatherReading.DUSTY, Modifier.heightIn(min = 52.dp, max = 120.dp).fillMaxHeight(), it) })
        }
        TileRow { m ->
            // Feels like: warmer, cooler or close to the actual; the value.
            val d = r.feelsLike - r.temperature
            val same = d.isNaN() || abs(d) < 1.5f
            // (10 December 2026: the tile's middle was empty) The felt temperature beside the actual one on a cool-to-warm
            // scale, the actual one's number under it.
            Tile(stringResource(R.string.wx_feels_title), Glyph.THERMO, stringResource(if (same) R.string.wx_feels_same else if (d < 0) R.string.wx_feels_cooler else R.string.wx_feels_warmer),
                units.temp(r.feelsLike), null, m, { onOpen(Detail.FEELS) },
                accent = if (same) Color(0xFFB8C6D9) else if (d < 0) Color(0xFF6FB7FF) else Color(0xFFFFB35C),
                visual = if (d.isNaN()) null else ({ FeelsScale(d, units.temp(r.feelsLike), units.temp(r.temperature), stringResource(when {
                    // Why it feels so (Apple's "Wind is making it feel cooler"), the actual temperature with it.
                    d <= -1.5f && r.wind >= 10f -> R.string.wx_feels_why_wind
                    d >= 1.5f && r.humidity >= 50f -> R.string.wx_feels_why_humid
                    else -> R.string.wx_feels_actual }, units.temp(r.temperature)), it) }))
            // Rain: when it is likely; the next day's chance hour by hour; how much the next day brings.
            val next = r.nextRain
            // (Where both times have their day, "Likely 9:00 PM tomorrow – Fri 3:00 AM", a third line: Spanish was cut in two.)
            fun day(t: Instant) = t.atZone(r.zone).toLocalDate()
            val days = next != null && day(next) != r.today && r.rainUntil(next).let { it != null && day(it) != day(next) } || r.slightRain?.let { day(it.first) != r.today } == true
            Tile(stringResource(R.string.wx_layer_rain), Glyph.RAIN, rainAhead(r, units),
                mmText(units, r.rainNext24), stringResource(if (units.fahrenheit) R.string.wx_in_unit else R.string.wx_mm_unit), m, { onOpen(Detail.RAIN) }, accent = Color(0xFF4C9BFF),
                verdictLines = if (days) 3 else 2) { sight ->
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp, max = 110.dp).fillMaxHeight()) { RainBars(r, units, stringResource(R.string.wx_now), t(hour0 + 24 * 3600L), sight) }
            }
        }
        TileRow { m ->
            // Sunshine: today's hours of bright sun, in words and as a ring of the daylight.
            val sun = r.sunshineToday; val light = r.daylightToday
            val frac = if (sun.isNaN() || light.isNaN() || light <= 0f) Float.NaN else (sun / light).coerceIn(0f, 1f)
            // (10 December 2026) A day the forecast gives no sunshine for: not "Some sunshine" over a bare dash and an empty
            // ring (which would say "none"), but what is known, the day's daylight, and no ring.
            val hUnit = stringResource(R.string.wx_h_unit)
            val hours = { s: Float -> f.decimal(String.format(java.util.Locale.ROOT, "%.1f", s / 3600f).removeSuffix(".0")) + " " + hUnit }
            Tile(stringResource(R.string.wx_sunshine), Glyph.SUNSHINE,
                if (sun.isNaN()) (if (light.isNaN()) "" else stringResource(R.string.wx_daylight, hours(light)))
                else stringResource(when { frac.isNaN() -> R.string.wx_sun_some; frac >= 0.75f -> R.string.wx_sun_lots; frac >= 0.35f -> R.string.wx_sun_some; else -> R.string.wx_sun_little }),
                if (sun.isNaN()) "–" else f.decimal(String.format(java.util.Locale.ROOT, "%.1f", sun / 3600f).removeSuffix(".0")), if (sun.isNaN()) null else stringResource(R.string.wx_h_unit), m, { onOpen(Detail.SUNSHINE) },
                accent = Color(0xFFFFC94A),
                note = if (!sun.isNaN() && !light.isNaN()) stringResource(R.string.wx_daylight, hours(light))
                    else r.fc.daily.sunset.getOrNull(r.todayIndex)?.takeIf { it > 0 }?.let { stringResource(R.string.wx_sunset) + " " + t(it) },
                visual = if (frac.isNaN()) null else ({ SunRing(frac, Modifier.size(84.dp), it) }))
            // (Round 13) Clouds: the sky covered as it is seen, in a word and a bar (the owner: "clouds don't get enough credit").
            val c = r.coverAt(now)
            Tile(stringResource(R.string.wx_clouds_title), Glyph.CLOUD, stringResource(cloudWord(c)), pct(f, c), f.percentSign, m, { onOpen(Detail.CLOUDS) },
                accent = Color(0xFFDCE4F0),
                note = cloudTurn(r, c)?.let { (clearer, at) -> hourString(if (clearer) R.string.wx_note_clearer else R.string.wx_note_cloudier, t(at)) }
                    ?: if (c.isNaN()) null else stringResource(R.string.wx_note_steady, f.number(12)),
                visual = if (c.isNaN()) null else ({
                    // The next twelve hours of sky, two hours a step, from now at the start.
                    Column(Modifier.fillMaxHeight().heightIn(max = 140.dp)) { CloudStrip((0..6).map { r.coverAt(hour0 + it * 7200L).let { v -> if (v.isNaN()) c else v } }, Modifier.weight(1f).heightIn(min = 52.dp), it); AxisLabels(stringResource(R.string.wx_now), t(hour0 + 12 * 3600L)) } }))
        }
        // (Round 8) The sea across the page, not a lone tile beside a gap.
        r.fc.sea?.let { sea -> SeaCard(sea, units) { onOpen(Detail.SEA) } }
    }
}

/**
 * (10 December 2026) The UV tile's note: strong (3 and up, when sun protection is advised) until when, or from when to
 * when later today, or low for the rest of the day.
 */
@Composable
private fun uvNote(r: WeatherReading, dayEnd: Long, t: (Long) -> String): String? {
    val h = r.fc.hourly; if (h.size == 0) return null
    val i0 = h.hourOf(r.now.epochSecond)
    var first = -1; var last = -1
    for (i in i0 until h.size) { if (h.time[i] >= dayEnd) break; if (uvBand(h.uv[i]) >= 1) { if (first < 0) first = i; last = i } }
    return when {
        first < 0 -> stringResource(R.string.wx_uv_rest)
        first == i0 -> hourString(R.string.wx_uv_until, t(h.time[last] + 3600))
        else -> stringResource(R.string.wx_uv_from_to, t(h.time[first]), t(h.time[last] + 3600))
    }
}

/** (10 December 2026) The next day's lowest visibility (km) and its hour, when it falls well below today's clear view. */
internal fun visLow(r: WeatherReading, nowKm: Float): Pair<Float, Long>? {
    val h = r.fc.hourly; if (h.size == 0 || nowKm.isNaN()) return null
    val i0 = h.hourOf(r.now.epochSecond); var best = -1
    for (i in i0 + 1 until minOf(h.size, i0 + 25)) if (!h.visibility[i].isNaN() && (best < 0 || h.visibility[i] < h.visibility[best])) best = i
    if (best < 0) return null
    val km = h.visibility[best] / 1000f
    return if (km < 10f && km < nowKm - 2f) km to h.time[best] else null
}

/** (10 December 2026) The first hour in the next twelve when the sky's cover is 30 points away from [now] (clearer or cloudier). */
internal fun cloudTurn(r: WeatherReading, now: Float): Pair<Boolean, Long>? {
    if (now.isNaN()) return null
    val hour0 = r.hourStart
    for (k in 1..12) {
        val at = hour0 + k * 3600L; val c = r.coverAt(at)
        if (!c.isNaN() && abs(c - now) >= 30f) return (c < now) to at
    }
    return null
}

/** How muggy the air feels by its dew point (°C): dry, comfortable, humid, muggy. */
private fun humBand(dp: Float) = when { dp.isNaN() -> 1; dp < 10f -> 0; dp < 16f -> 1; dp < 21f -> 2; else -> 3 }

/** The coming day's chance of rain, hour by hour, as bars standing in faint tracks (the Rain tile's picture). */
@Composable
private fun RainBars(r: WeatherReading, units: WxUnits, startLabel: String, endLabel: String, sight: FirstSight = STILL) {
    val v = (0 until 24).map { r.rainChanceAt(Instant.ofEpochSecond(r.hourStart + it * 3600L)).let { c -> if (c.isNaN()) 0f else c } }
    Column(Modifier.fillMaxSize()) {
        // (Round 9) A dry day (every hour under 10%): not 24 empty tracks (they read as a barcode) but the next chance of rain in the days
        // ahead, or how long it stays dry (Apple's "None expected in next 10 days").
        if (v.all { it < 10f }) {
            val dl = r.fc.daily
            val j0 = r.todayIndex
            val next = if (j0 < 0) -1 else ((j0 + 1) until dl.size).firstOrNull { dl.rainChance[it] >= 20f } ?: -1
            Row(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                // (25 December 2026) With large text the words have the drop's room and a third line, and are set smaller
                // before they are cut: "Dry for the next 15 days" lost its "days" at 1.3 and at 2.0.
                val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                if (!large) { GlyphIcon(Glyph.DROP, 16.dp, RainBlue); Spacer(Modifier.width(8.dp)) }
                androidx.compose.foundation.text.BasicText(
                    if (next >= 0) stringResource(R.string.wx_rain_next_day, dl.date[next].dayOfWeek.getDisplayName(DayStyle.SHORT, units.f.locale), units.f.percent(dl.rainChance[next].roundToInt()))
                    else stringResource(R.string.wx_rain_dry_days, units.f.number(maxOf(0, dl.size - 1 - maxOf(j0, 0)))),
                    style = TextStyle(fontSize = 12.5.sp, lineHeight = (16f / 12.5f).em, fontWeight = FontWeight.Medium, color = Value).merge(Tabular),
                    maxLines = if (large) 3 else 2, overflow = TextOverflow.Ellipsis,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.5.sp, maxFontSize = 12.5.sp, stepSize = 0.5.sp))
            }
            return@Column
        }
        // (Bug hunt, 10 December 2026) Not mirrored: a Row already runs from the right in Arabic, and mirroring it too put
        // "now" on the left under the far end's label.
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            v.forEachIndexed { i, c ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0x14FFFFFF)), contentAlignment = Alignment.BottomCenter) {
                    if (c >= 1f) Box(Modifier.fillMaxWidth().fillMaxHeight((c / 100f).coerceIn(0.06f, 1f)).drawBehind {
                        // (They grow from now on, one hour after the other.)
                        val up = size.height * turnOf(sight.now, i, v.size)
                        if (up > 0f) drawRect(if (c >= 40f) RainBlue else RainBlue.copy(alpha = 0.45f), Offset(0f, size.height - up), androidx.compose.ui.geometry.Size(size.width, up))
                    })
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

/** The felt temperature against the actual one: a track from cool to warm, 8° either side of the actual (a ring in its
 *  middle; 5° either side since 10 December 2026, so the two marks and their numbers stand apart), the felt one a white dot; [caption] (the actual temperature) under it. */
@Composable
private fun FeelsScale(diff: Float, feels: String, actual: String, caption: String, sight: FirstSight = STILL) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // (10 December 2026, the owner: "I don't like empty space") Each temperature over its mark: the felt one bold over
        // the dot, the actual one over the ring (alone when they are too close to tell apart).
        val fx = 0.5f + (diff / 5f).coerceIn(-1f, 1f) * 0.44f
        Box(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            if (abs(diff) >= 2f) AtFraction(0.5f) { Text(actual, style = TextStyle(fontSize = 12.sp, lineHeight = 18.sp).merge(Tabular), color = Label, maxLines = 1) }
            AtFraction(fx) { Text(feels, style = TextStyle(fontFamily = Plex, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 1) }
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp).mirrorRtl()) {
            val y = size.height / 2; val h = 10.dp.toPx(); val w = size.width
            drawLine(Brush.horizontalGradient(listOf(Color(0xFF6FB7FF), Color(0x55FFFFFF), Color(0xFFFFB35C))), Offset(h / 2, y), Offset(w - h / 2, y), h, StrokeCap.Round)
            val mid = w / 2
            drawCircle(Color(0xFF1B2B44), 7.5.dp.toPx(), Offset(mid, y)); drawCircle(Color.White.copy(alpha = 0.85f), 7.5.dp.toPx(), Offset(mid, y), style = Stroke(2.5.dp.toPx()))
            val x = (mid + (diff / 5f).coerceIn(-1f, 1f) * (w / 2 - 9.dp.toPx()) * sight.now)   // (From the actual to the felt.)
            drawCircle(Color.White, 8.dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1B2B44), 3.dp.toPx(), Offset(x, y))
        }
        Text(caption, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp), color = Label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2, modifier = Modifier.padding(top = 6.dp))
    }
}

/** [content] centred over [fraction] of the width (from the start: mirrored in Arabic), kept inside it. */
@Composable
private fun AtFraction(fraction: Float, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth()) { ms, c ->
        val p = ms.first().measure(c.copy(minWidth = 0))
        val x = (fraction * c.maxWidth - p.width / 2f).toInt().coerceIn(0, maxOf(0, c.maxWidth - p.width))
        layout(c.maxWidth, p.height) { p.placeRelative(x, 0) }
    }
}

/** The dew point from dry to muggy (0 to 26 °C): four segments, the bands of [humBand], and a dot where it stands. */
@Composable
private fun ComfortScale(dewC: Float, sight: FirstSight = STILL) {
    val bands = COMFORT
    Canvas(Modifier.fillMaxWidth().height(20.dp).mirrorRtl()) {
        val y = size.height / 2; val h = 10.dp.toPx(); val gap = 3.dp.toPx()
        val edges = listOf(0f, 10f, 16f, 21f, 26f).map { it / 26f * size.width }
        for (k in 0..3) drawLine(bands[k].copy(alpha = if (humBand(dewC) == k) 1f else 0.35f),
            Offset(edges[k] + (if (k == 0) h / 2 else gap / 2), y), Offset(edges[k + 1] - (if (k == 3) h / 2 else gap / 2), y), h, StrokeCap.Round)
        val x = (dewC.coerceIn(0f, 26f) / 26f * size.width * sight.now).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx())
        drawCircle(Color.White, 8.dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1B2B44), 3.dp.toPx(), Offset(x, y))
    }
}

/** (10 December 2026) A drop, filled as far as the dew point stands from dry to muggy (0 to 26 °C), in its band's colour. */
@Composable
private fun DewDrop(dewC: Float, modifier: Modifier = Modifier.height(52.dp), sight: FirstSight = STILL) {
    val col = COMFORT[humBand(dewC)]
    Canvas(modifier.aspectRatio(40f / 52f)) {
        val w = size.width; val h = size.height
        val drop = Path().apply {
            moveTo(w / 2, 0f)
            cubicTo(w * 0.62f, h * 0.22f, w, h * 0.45f, w, h * 0.66f)
            cubicTo(w, h * 0.86f, w * 0.78f, h, w / 2, h)
            cubicTo(w * 0.22f, h, 0f, h * 0.86f, 0f, h * 0.66f)
            cubicTo(0f, h * 0.45f, w * 0.38f, h * 0.22f, w / 2, 0f); close()
        }
        drawPath(drop, Color(0x1FFFFFFF))
        val level = h * (1f - (dewC / 26f).coerceIn(0.12f, 0.95f) * sight.now)
        clipPath(drop) { drawRect(Brush.verticalGradient(listOf(col.copy(alpha = 0.95f), col.copy(alpha = 0.55f)), startY = level, endY = h), Offset(0f, level)) }
        drawPath(drop, Color.White.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx()))
        drawOval(Color.White.copy(alpha = 0.55f), Offset(w * 0.26f, h * 0.52f), androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.2f))
    }
}

/** (10 December 2026) The sky's cover as a little sky: more clouds, and greyer, as it is covered (1 to 6 clouds). */
@Composable
private fun CloudSky(cover: Float) {
    val f = (cover / 100f).coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).mirrorRtl()) {
        val w = size.width; val h = size.height
        val sky = androidx.compose.ui.graphics.lerp(Color(0xFF4F95DA), Color(0xFF7D8DA3), f * f)
        drawRect(Brush.verticalGradient(listOf(sky, androidx.compose.ui.graphics.lerp(Color(0xFFA9D2F5), Color(0xFFB4BFCD), f))))
        // Where the clouds stand (fractions of the box) and their size: the first few for a little cover, all for a lot.
        val spots = listOf(Triple(0.24f, 0.42f, 1f), Triple(0.70f, 0.30f, 0.85f), Triple(0.50f, 0.78f, 1.1f), Triple(0.88f, 0.74f, 0.9f), Triple(0.08f, 0.82f, 0.8f), Triple(0.42f, 0.20f, 0.75f))
        val n = (1 + (f * 5.4f).toInt()).coerceAtMost(spots.size)
        val tone = androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFD5DCE6), f)
        for (i in 0 until n) {
            val (x, y, k) = spots[i]
            val r = h * 0.2f * k; val c = Offset(x * w, y * h)
            drawCircle(tone, r, c); drawCircle(tone, r * 0.75f, c + Offset(-r * 0.9f, r * 0.25f)); drawCircle(tone, r * 0.8f, c + Offset(r * 0.95f, r * 0.2f))
            drawRoundRect(tone, Offset(c.x - r * 1.6f, c.y), androidx.compose.ui.geometry.Size(r * 3.3f, r * 0.95f), androidx.compose.ui.geometry.CornerRadius(r * 0.5f))
        }
    }
}

/** Small time labels at the two ends of a tile's little chart. */
@Composable
private fun AxisLabels(start: String, end: String) {
    Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val st = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium).merge(Tabular)
        Text(start, style = st, color = Label, maxLines = 1); Text(end, style = st, color = Label, maxLines = 1)
    }
}

/** A smooth line through [ys] spread evenly across [w] (quadratic through the midpoints). */
private fun smoothPath(ys: List<Float>, w: Float, p: Path = Path(), start: Boolean = true): Path {
    val n = ys.size; val dx = w / (n - 1)
    if (start) p.moveTo(0f, ys[0]) else p.lineTo(0f, ys[0])
    for (i in 1 until n) { val mx = (i - 0.5f) * dx; p.quadraticTo((i - 1) * dx, ys[i - 1], mx, (ys[i - 1] + ys[i]) / 2) }
    p.lineTo(w, ys[n - 1]); return p
}

/** (10 December 2026) Today's UV from 6 to 19 hours as a hill coloured green to violet by its height; a dot where it is now. */
@Composable
private fun UvDay(uv: List<Float>, nowFrac: Float, modifier: Modifier = Modifier.height(58.dp), sight: FirstSight = STILL) {
    Canvas(modifier.fillMaxWidth().mirrorRtl()) {
        // Scaled to the day's peak (at least 8), so a winter's low day still reads as a hill.
        val w = size.width; val hgt = size.height; val top = 4.dp.toPx(); val maxU = maxOf(8f, (uv.maxOrNull() ?: 0f) * 1.3f)
        fun y(u: Float) = hgt - (u.coerceIn(0f, maxU) / maxU) * (hgt - top)
        val ys = uv.map { y(it) }
        val area = smoothPath(ys, w, Path().apply { moveTo(0f, hgt) }, start = false).apply { lineTo(w, hgt); close() }
        val stops = listOf(11f to 4, 8f to 3, 6f to 2, 3f to 1, 0f to 0).map { (u, k) -> (1f - u / maxU).coerceIn(0f, 1f) to UV_COLORS[k] }.toTypedArray()
        // (The day is drawn from the morning on; the dot goes with it as far as now.)
        val p = sight.now
        val hill = { drawPath(area, Brush.verticalGradient(*stops, startY = top, endY = hgt), alpha = 0.85f)
            drawPath(smoothPath(ys, w), Color.White.copy(alpha = 0.9f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)) }
        if (p >= 1f) hill() else clipRect(right = w * p) { hill() }
        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, hgt - 0.5f), Offset(w, hgt - 0.5f), 1.dp.toPx())
        if (nowFrac in 0f..1f) {
            val at = minOf(nowFrac, p); val x = at * w; val k = at * (uv.size - 1); val i = k.toInt().coerceAtMost(uv.size - 2)
            val yy = y(uv[i] + (uv[i + 1] - uv[i]) * (k - i))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(x, yy), Offset(x, hgt), 1.2.dp.toPx())
            drawCircle(Color.White, 6.dp.toPx(), Offset(x, yy)); drawCircle(Color(0xFF1B2B44), 2.5.dp.toPx(), Offset(x, yy))
        }
    }
}

/** (10 December 2026) The humidity as water whose surface is the next day's humidity, hour by hour (now at the start). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.waterCurve(levels: List<Float>, rtl: Boolean) {
    val ys = levels.map { size.height * (1f - it.coerceIn(0.03f, 1f)) }
    val p = smoothPath(ys, size.width, Path().apply { moveTo(0f, size.height) }, start = false).apply { lineTo(size.width, size.height); close() }
    val top = ys.minOrNull() ?: 0f
    if (rtl) scale(-1f, 1f, pivot = center) { drawWater(p, top) } else drawWater(p, top)
}

/** (10 December 2026) The next twelve hours of sky in steps: bluer and clearer, or greyer with more clouds, as forecast. */
@Composable
private fun CloudStrip(covers: List<Float>, modifier: Modifier = Modifier.height(52.dp), sight: FirstSight = STILL) {
    Canvas(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).mirrorRtl()) {
        val w = size.width; val hgt = size.height; val n = covers.size
        val fr = covers.map { (it / 100f).coerceIn(0f, 1f) }
        drawRect(Brush.horizontalGradient(fr.map { androidx.compose.ui.graphics.lerp(Color(0xFF4F95DA), Color(0xFF7D8DA3), it * it) }))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f))))
        // Where a step's clouds stand, varied from step to step so a steady sky does not read as a pattern.
        val spots = listOf(listOf(0.5f to 0.40f, 0.2f to 0.74f, 0.8f to 0.70f), listOf(0.35f to 0.68f, 0.75f to 0.34f, 0.1f to 0.30f), listOf(0.6f to 0.62f, 0.25f to 0.32f, 0.9f to 0.40f))
        val sw = w / n
        for (i in 0 until n) {
            val f = fr[i]; val count = (f * 3.4f).toInt().coerceAtMost(3); if (count == 0) continue
            // (They come into the strip from its near side, those of now first.)
            val q = turnOf(sight.now, i, n); if (q <= 0f) continue
            val tone = androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFD5DCE6), f).copy(alpha = q)
            for (j in 0 until count) {
                val (sx, sy) = spots[i % 3][j]; val r = hgt * (0.10f + 0.05f * f) * (if ((i + j) % 2 == 0) 1f else 0.82f); val c = Offset((i + sx) * sw - (1f - q) * 12.dp.toPx(), sy * hgt)
                drawCircle(tone, r, c); drawCircle(tone, r * 0.72f, c + Offset(-r * 0.85f, r * 0.3f)); drawCircle(tone, r * 0.78f, c + Offset(r * 0.9f, r * 0.25f))
            }
        }
        // Now: a thin line at the start.
        drawLine(Color.White.copy(alpha = 0.8f), Offset(1.5.dp.toPx(), 0f), Offset(1.5.dp.toPx(), hgt), 3.dp.toPx())
    }
}

/** The dew point's four bands, dry to muggy ([humBand]). */
internal val COMFORT = listOf(Color(0xFFBFE3FF), Color(0xFF8FD9B6), Color(0xFFF3D27A), Color(0xFFF59A6B))

/** (10 December 2026) The UV index on a half ring, green to violet (0 to 11+), a knob at the value. */
@Composable
private fun UvArc(fraction: Float, sight: FirstSight = STILL) {
    Canvas(Modifier.size(width = 118.dp, height = 64.dp).mirrorRtl()) {
        val st = 10.dp.toPx(); val r = minOf(size.width / 2, size.height) - st / 2 - 2.dp.toPx()
        val c = Offset(size.width / 2, size.height - 2.dp.toPx())
        val tl = Offset(c.x - r, c.y - r); val sz = androidx.compose.ui.geometry.Size(r * 2, r * 2)
        val stops = arrayOf(0f to UV_COLORS.last(), 0.5f to UV_COLORS[0], 0.625f to UV_COLORS[1], 0.75f to UV_COLORS[2], 0.875f to UV_COLORS[3], 1f to UV_COLORS[4])
        drawArc(Brush.sweepGradient(*stops, center = c), 180f, 180f, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
        val a = Math.toRadians(180.0 + 180.0 * (fraction.coerceIn(0f, 1f) * sight.now))
        val k = Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
        drawCircle(Color.White, st * 0.75f, k); drawCircle(Color(0xFF1B2B44), st * 0.3f, k)
    }
}

/** (10 December 2026) The humidity as water standing in the tile to its level, its surface a gentle swell. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.waterTo(level: Float, rtl: Boolean) {
    val top = size.height * (1f - level.coerceIn(0.03f, 1f))
    val a = 5.dp.toPx(); val len = size.width / 1.6f
    val p = Path(); p.moveTo(0f, size.height); p.lineTo(0f, top)
    var x = 0f
    while (x < size.width) {
        p.cubicTo(x + len * 0.25f, top - a, x + len * 0.25f, top - a, x + len * 0.5f, top)
        p.cubicTo(x + len * 0.75f, top + a, x + len * 0.75f, top + a, x + len, top); x += len
    }
    p.lineTo(size.width, size.height); p.close()
    if (rtl) scale(-1f, 1f, pivot = center) { drawWater(p, top) } else drawWater(p, top)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWater(p: Path, top: Float) {
    drawPath(p, Brush.verticalGradient(listOf(Color(0x405FD4F5), Color(0x1F3F9FD8)), startY = top, endY = size.height))
    drawPath(p, Color(0x809EE6FA), style = Stroke(1.5.dp.toPx()))
}

/** How far one sees: three ridges, near to far; the far ones fade into the haze as the visibility falls (all clear from
 *  20 km, the nearest alone under 2 km), sand-coloured in dust. */
@Composable
private fun HazeHills(km: Float, dusty: Boolean, modifier: Modifier = Modifier.height(52.dp), sight: FirstSight = STILL) {
    val v = if (km.isNaN()) 20f else km
    val haze = if (dusty) Color(0xFFD9B98A) else Color(0xFFC9D6E8)
    Canvas(modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).mirrorRtl()) {
        val w = size.width; val hgt = size.height
        // Each ridge: its height, its waviness and the distance (km) by which it is seen clearly.
        val ridges = listOf(Triple(0.34f, 1.6f, 20f), Triple(0.56f, 2.4f, 8f), Triple(0.80f, 3.4f, 2f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF5E9BD6).copy(alpha = 0.55f), androidx.compose.ui.graphics.lerp(Color(0xFFBFDDF5), haze, if (v < 4f) 0.8f else 0.2f).copy(alpha = 0.75f)), endY = hgt * 0.75f))
        val pi = Math.PI.toFloat()
        ridges.forEachIndexed { k, (top, waves, clearAt) ->
            val seen = (v / clearAt).coerceIn(0.08f, 1f)
            // (The view opens from the nearest ridge to the farthest.)
            val q = turnOf(sight.now, ridges.size - 1 - k, ridges.size); if (q <= 0f) return@forEachIndexed
            val p = Path(); p.moveTo(0f, hgt)
            var x = 0f
            while (x <= w + 4f) {
                val u = x / w
                val yy = hgt * top - (kotlin.math.sin(u * waves * pi + k * 1.7f) * 0.13f + kotlin.math.sin(u * waves * 2.3f * pi + k) * 0.05f) * hgt
                p.lineTo(x, yy); x += 3f
            }
            p.lineTo(w, hgt); p.close()
            val base = listOf(Color(0xFF7FA3C9), Color(0xFF4F7AA6), Color(0xFF2B5079))[k]
            drawPath(p, androidx.compose.ui.graphics.lerp(haze.copy(alpha = 0.5f), base, seen).copy(alpha = (0.35f + 0.65f * seen) * q))
        }
    }
}

/** The day's sunshine as part of its daylight: a ring filled in the Sun's gold. */
@Composable
private fun SunRing(frac: Float, modifier: Modifier = Modifier.size(68.dp), sight: FirstSight = STILL) {
    Canvas(modifier) {
        val st = 9.dp.toPx(); val tl = Offset(st / 2, st / 2); val sz = androidx.compose.ui.geometry.Size(size.width - st, size.height - st)
        // (10 December 2026) The Sun in the ring's middle, its glow as strong as the day is sunny.
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE28A).copy(alpha = 0.25f + 0.5f * frac), Color.Transparent), center = center, radius = size.width * 0.32f), size.width * 0.32f)
        drawCircle(Color(0xFFFFD45E), size.width * 0.11f, center)
        drawArc(Color(0x26FFFFFF), 0f, 360f, false, tl, sz, style = Stroke(st))
        drawArc(Brush.sweepGradient(listOf(Color(0xFFFFB23F), Color(0xFFFFE28A), Color(0xFFFFB23F))), -90f, 360f * frac * sight.now, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
    }
}

/** (Round 8) The sea: the water's temperature, the waves in words and metres, a drawn swell across the card. */
@Composable
private fun SeaCard(sea: com.noor.app.weather.Forecast.Sea, units: WxUnits, onClick: () -> Unit) {
    val f = units.f; val wh = sea.waveHeight
    val word = when { wh.isNaN() -> null; wh < 0.5f -> R.string.wx_sea_0; wh < 1.25f -> R.string.wx_sea_1; wh < 2.5f -> R.string.wx_sea_2; else -> R.string.wx_sea_3 }
    val amp = if (wh.isNaN()) 0.3f else (wh / 2.5f).coerceIn(0.15f, 1f)
    // (10 December 2026, the owner: "I don't like empty space") The sea standing in the card's lower half, its swell as
    // high as the waves, and a teal light from the top corner like the tiles'.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Card(padding = 0.dp, onClick = onClick, glow = {
        drawRect(Brush.radialGradient(listOf(Color(0xFF4FD1E0).copy(alpha = 0.26f), Color.Transparent), center = Offset(if (rtl) 0f else size.width, 0f), radius = size.width * 0.7f))
        val top = size.height * 0.52f; val a = 7.dp.toPx() * amp; val len = size.width / (1.6f + 1.2f * amp)
        val p = Path(); var x = 0f; p.moveTo(0f, size.height); p.lineTo(0f, top)
        while (x < size.width) { p.cubicTo(x + len * 0.25f, top - a, x + len * 0.25f, top - a, x + len * 0.5f, top); p.cubicTo(x + len * 0.75f, top + a, x + len * 0.75f, top + a, x + len, top); x += len }
        p.lineTo(size.width, size.height); p.close()
        drawPath(p, Brush.verticalGradient(listOf(Color(0x3D4FB8D8), Color(0x142B6E99)), startY = top, endY = size.height))
    }) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardLabel(stringResource(R.string.wx_sea), Glyph.WAVES)
                Text(units.temp(sea.temperature), style = TextStyle(fontFamily = Plex, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(R.string.wx_sea_temp), style = TextStyle(fontSize = 13.sp), color = Label)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (word != null) Text(stringResource(word), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Value)
                if (!wh.isNaN()) Text(stringResource(if (units.fahrenheit) R.string.wx_waves_ft else R.string.wx_waves,
                    f.decimal(String.format(java.util.Locale.ROOT, "%.1f", if (units.fahrenheit) wh * 3.28084f else wh))), style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Label)
            }
        }
        // The swell, its height following the waves (calm: a long low swell; rough: short and high).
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


/** The pressure's dial (Samsung's, Google's): 960 to 1060 hPa round three quarters of a circle, the value in the middle, an arrow for the trend. */
@Composable
private fun PressureDial(hpa: Float, trend: Float, value: String, unit: String, sight: FirstSight = STILL) {
    // (10 December 2026, with the other squares' new pictures) A barometer's face: fine ticks round the outside, the
    // track filled in lavender from the low end to the reading, a bolder knob.
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val c = center; val st = 9.dp.toPx(); val rad = size.minDimension / 2 - 14.dp.toPx()
            val tl = Offset(c.x - rad, c.y - rad); val sz = androidx.compose.ui.geometry.Size(rad * 2, rad * 2)
            for (k in 0..40) {
                val a = (135f + 270f * k / 40f) * PI.toFloat() / 180f
                val r0 = rad + st / 2 + 3.dp.toPx(); val r1 = r0 + (if (k % 10 == 0) 6.dp.toPx() else 3.dp.toPx())
                drawLine(Color.White.copy(alpha = if (k % 10 == 0) 0.55f else 0.25f), Offset(c.x + r0 * cos(a), c.y + r0 * sin(a)), Offset(c.x + r1 * cos(a), c.y + r1 * sin(a)), 1.2.dp.toPx(), StrokeCap.Round)
            }
            drawArc(Color(0x2EFFFFFF), 135f, 270f, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
            if (!hpa.isNaN()) {
                val frac = ((hpa - 960f) / 100f).coerceIn(0f, 1f) * sight.now
                drawArc(Brush.sweepGradient(0f to Color(0xFF7A5CFF), 0.375f to Color(0xFF7A5CFF), 1f to Color(0xFFD9CCFF), center = c), 135f, 270f * frac, false, tl, sz, style = Stroke(st, cap = StrokeCap.Round))
                val ang = (135f + 270f * frac) * PI.toFloat() / 180f
                drawCircle(Color.White, st * 0.78f, Offset(c.x + rad * cos(ang), c.y + rad * sin(ang)))
                drawCircle(Color(0xFF1B2B44), st * 0.32f, Offset(c.x + rad * cos(ang), c.y + rad * sin(ang)))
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
