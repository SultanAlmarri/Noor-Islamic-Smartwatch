package com.noor.app.ui.weather

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.hourString
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * (Round 13) The clouds (the owner, 9 December: "clouds don't get enough credit"). The forecast gives the sky's cover at
 * three heights (low, below about 2 km; middle; high, thin ice cloud above about 6 km) and the cover as seen
 * ([WeatherReading.coverOfHour]); the layers are never added up (two half-covered layers do not cover the whole sky:
 * meteoblue's note). The page draws the day as a cross-section of the sky, the three layers one above the other through
 * the hours (meteoblue's meteogram, drawn in Minhad's glass), says the day in words, and shows the sky at each prayer.
 */

/** The day's cloud in a sentence or two: "Clear skies until 3 PM, then mostly cloudy." and, when it is so, that it is thin high cloud. */
internal fun cloudStory(day: LocalDate, r: WeatherReading, units: WxUnits, res: Resources): List<String> {
    val zone = r.zone; val h = r.fc.hourly
    val dayStart = day.atStartOfDay(zone).toEpochSecond()
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    // (Round 13 critique) Today is told from this hour on: in the evening the page said "Clear skies until 3 AM, then
    // some cloud", a morning already gone. With under three hours of the day left there is nothing worth a sentence.
    val today = r.now.epochSecond in dayStart until dayEnd
    val start = if (today) r.hourStart else dayStart
    val span = ((dayEnd - start) / 3600L).toInt()
    if (span < 3) return emptyList()
    val hours = (0 until span).map { start + it * 3600L }.filter { covers(h, it) }
    if (hours.size < span * 5 / 6) return emptyList()
    fun band(t: Long) = r.coverAt(t).let { c -> when { c.isNaN() || c < 20f -> 0; c < 55f -> 1; c < 85f -> 2; else -> 3 } }
    // Runs of one kind of sky; a run under three hours is taken into the one before it.
    val runs = mutableListOf<Triple<Int, Long, Long>>()
    for (t in hours) {
        val b = band(t)
        if (runs.isNotEmpty() && runs.last().first == b) runs[runs.size - 1] = runs.last().copy(third = t) else runs += Triple(b, t, t)
    }
    var merged = true
    while (merged && runs.size > 1) {
        merged = false
        val k = runs.indexOfFirst { it.third - it.second < 2 * 3600L }
        if (k >= 0) {
            if (k == 0) runs[1] = runs[1].copy(second = runs[0].second) else runs[k - 1] = runs[k - 1].copy(third = runs[k].third)
            runs.removeAt(k); merged = true
            // Neighbours of one kind become one.
            var i = 1; while (i < runs.size) { if (runs[i].first == runs[i - 1].first) { runs[i - 1] = runs[i - 1].copy(third = runs[i].third); runs.removeAt(i) } else i++ }
        }
    }
    val words = listOf(R.string.wx_cl_0, R.string.wx_cl_1, R.string.wx_cl_2, R.string.wx_cl_3).map { res.getString(it) }
    val lower: (String) -> String = { if (units.f.arabic) it else it.lowercase(units.f.locale) }
    val out = mutableListOf<String>()
    out += if (runs.size == 1) res.getString(if (today && start > dayStart) R.string.wx_cl_sum_rest else R.string.wx_cl_sum_one, words[runs[0].first])
        else res.hourString(R.string.wx_cl_sum_two, words[runs[0].first], units.time(Instant.ofEpochSecond(runs[1].second), zone), lower(words[runs[1].first]))
    fun avg(v: FloatArray) = hours.map { r.layerAt(v, it) }.filter { !it.isNaN() }.let { if (it.isEmpty()) Float.NaN else it.average().toFloat() }
    val lo = avg(h.cloudLow); val mi = avg(h.cloudMid); val hi = avg(h.cloudHigh)
    if (!hi.isNaN() && hi >= 30f && (lo.isNaN() || lo < 20f) && (mi.isNaN() || mi < 20f)) out += res.getString(R.string.wx_cl_high_thin)
    else if (!lo.isNaN() && lo >= 50f) out += res.getString(R.string.wx_cl_low_grey)
    return out
}

/** The layers' colours: high cloud the palest and thinnest, low cloud the greyest. */
private val LayerColours = listOf(Color(0xFFF2F6FD), Color(0xFFDCE3EE), Color(0xFFBCC6D4))

/**
 * The sky's cross-section from [start] to [end]: high, middle and low cloud one above the other, each a soft band as
 * thick and as white as the layer is full, night shaded behind, the prayers as gold ticks, now as a white line. Built
 * once for a size. [labels] writes the layers' names at the start.
 */
@Composable
internal fun CloudCrossSection(start: Long, end: Long, r: WeatherReading, units: WxUnits, height: Dp, labels: Boolean, prayers: Boolean, modifier: Modifier = Modifier) {
    val h = r.fc.hourly
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val step = 1800L
    val n = ((end - start) / step).toInt()
    val layers = remember(r, start, end) {
        // (Softened over about two hours: an hour's swing from clear to full is the model's noise, not a shape to draw.)
        val kernel = floatArrayOf(1f, 2f, 3f, 2f, 1f)
        listOf(h.cloudHigh, h.cloudMid, h.cloudLow).map { v ->
            val raw = FloatArray(n + 1) { r.layerAt(v, start + it * step) }
            FloatArray(n + 1) { i ->
                if (raw[i].isNaN()) Float.NaN else {
                    var s = 0f; var w = 0f
                    for (k in -2..2) { val x = raw.getOrNull(i + k) ?: continue; if (!x.isNaN()) { s += x * kernel[k + 2]; w += kernel[k + 2] } }
                    s / w
                }
            }
        }
    }
    val nights = remember(r, start, end) {
        // The nights in the span, from the forecast's sunrises and sunsets.
        val out = mutableListOf<Pair<Float, Float>>()
        var t = start; var nightFrom: Long? = if (r.isNight(Instant.ofEpochSecond(start))) start else null
        while (t <= end) {
            val night = r.isNight(Instant.ofEpochSecond(t))
            if (night && nightFrom == null) nightFrom = t
            if (!night && nightFrom != null) { out += ((nightFrom - start).toFloat() / (end - start)) to ((t - start).toFloat() / (end - start)); nightFrom = null }
            t += 600L
        }
        if (nightFrom != null) out += ((nightFrom - start).toFloat() / (end - start)) to 1f
        out
    }
    // (10 December 2026) The five prayers in gold and Shuruq, faint: all six, at the app's own times.
    val marks = remember(r, start, end) { r.prayers.filter { it.second.epochSecond in start..end }.map { ((it.second.epochSecond - start).toFloat() / (end - start)) to it.first.isPrayer } }
    val nowFr = ((r.now.epochSecond - start).toFloat() / (end - start)).takeIf { it in 0f..1f }
    val names = listOf(stringResource(R.string.wx_cl_high), stringResource(R.string.wx_cl_mid), stringResource(R.string.wx_cl_low))
    Box(modifier.fillMaxWidth().height(height)) {
        Box(Modifier.fillMaxSize().mirrorRtl().drawWithCache {
            val w = size.width; val laneH = size.height / 3f
            val bands = layers.mapIndexed { k, v ->
                val cy = laneH * k + laneH / 2
                fun th(c: Float) = if (c.isNaN()) 0f else laneH * (0.06f + 0.84f * (c / 100f).coerceIn(0f, 1f)) / 2f
                val path = Path().apply {
                    moveTo(0f, cy - th(v[0]))
                    for (i in 1..n) { val x0 = w * (i - 1) / n; val x1 = w * i / n; val mx = (x0 + x1) / 2; cubicTo(mx, cy - th(v[i - 1]), mx, cy - th(v[i]), x1, cy - th(v[i])) }
                    lineTo(w, cy + th(v[n]))
                    for (i in n - 1 downTo 0) { val x0 = w * (i + 1) / n; val x1 = w * i / n; val mx = (x0 + x1) / 2; cubicTo(mx, cy + th(v[i + 1]), mx, cy + th(v[i]), x1, cy + th(v[i])) }
                    close()
                }
                val base = LayerColours[k]; val thin = if (k == 0) 0.75f else 1f
                val stops = Array(n + 1) { i -> (i.toFloat() / n) to base.copy(alpha = (if (v[i].isNaN()) 0f else (0.18f + 0.72f * v[i] / 100f)) * thin) }
                path to Brush.horizontalGradient(colorStops = stops, startX = 0f, endX = w)
            }
            onDrawBehind {
                nights.forEach { (a, b) -> drawRect(Color(0x30000A1E), Offset(w * a, 0f), Size(w * (b - a), size.height)) }
                for (k in 1..2) drawLine(Color(0x14FFFFFF), Offset(0f, laneH * k), Offset(w, laneH * k), 1f)
                bands.forEach { (p, b) -> drawPath(p, b) }
                if (prayers) marks.forEach { (fr, prayer) -> drawLine(if (prayer) Color(0x8CF1C878) else Color(0x4DFFFFFF), Offset(w * fr, 0f), Offset(w * fr, size.height), 1.dp.toPx()) }
                nowFr?.let { fr -> drawLine(Color(0xD9FFFFFF), Offset(w * fr, 0f), Offset(w * fr, size.height), 1.25.dp.toPx()) }
            }
        })
        if (labels) names.forEachIndexed { k, s ->
            Text(s, style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold), color = Value.copy(alpha = 0.85f), maxLines = 1,
                modifier = Modifier.align(if (rtl) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft).absoluteOffset(x = if (rtl) (-4).dp else 4.dp, y = height / 3 * k + 2.dp))
        }
    }
}

/** The page's layers: the cross-section of the day with the hours under it. */
@Composable
internal fun CloudLayersCard(day: LocalDate, r: WeatherReading, units: WxUnits) {
    val zone = r.zone
    val start = day.atStartOfDay(zone).toEpochSecond(); val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    DetailCard {
        Text(stringResource(R.string.wx_cl_layers), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Value)
        Spacer(Modifier.height(6.dp))
        // (10 December 2026) The prayers named over their lines, as on the day's chart above.
        PrayerNames(r.sunDay(day).prayers, day, start, end, units.f)
        Spacer(Modifier.height(4.dp))
        CloudCrossSection(start, end, r, units, 132.dp, labels = true, prayers = true)
        // (Polish hunt, 16 December 2026) As the day chart's hours: they grow with the phone's text up to 1.3, no further
        // (their row is 18 dp; "12 دوپہر" was clipped at 2.0).
        val axis = com.noor.app.ui.components.limitedGrowth(1.3f)
        BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
            val w = maxWidth
            listOf(6, 12, 18).forEach { hr ->
                val fr = hr / 24f
                Text(hourLabel(units, Instant.ofEpochSecond(start + hr * 3600L), r), style = TextStyle(fontSize = 11.sp * axis, lineHeight = 13.sp * axis).merge(Tabular), color = Label, maxLines = 1, textAlign = TextAlign.Center,
                    modifier = Modifier.align(AbsoluteAlignment.BottomLeft).absoluteOffset(x = w * (if (rtl) 1f - fr else fr) - 32.dp).width(64.dp))
            }
        }
        Text(stringResource(R.string.wx_cl_layers_note), style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp), color = Label, modifier = Modifier.padding(top = 6.dp))
    }
}

/** The sky at each prayer of the day: its sign and how much of the sky is covered then. */
@Composable
internal fun CloudsAtPrayers(day: LocalDate, r: WeatherReading, units: WxUnits) {
    val f = units.f; val zone = r.zone; val h = r.fc.hourly
    val ps = r.sunDay(day).prayers.filter { it.first.isPrayer && covers(h, it.second.epochSecond) }
    if (ps.size < 2) return
    DetailCard {
        CardLabel(stringResource(R.string.wx_cl_prayers))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            ps.forEach { (p, t) ->
                val c = r.coverAt(t.epochSecond)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    // (Polish hunt, 16 December 2026) Shrunk a little before it is cut: "Maghrib" did not fit a fifth of the
                    // row at 1.3 and was lost; above 1.3 its smallest size grows no further (it was cut again at 2.0).
                    androidx.compose.foundation.text.BasicText(f.prayerNameShort(p, day), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Gold), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = (9 * com.noor.app.ui.components.limitedGrowth(1.3f)).sp, maxFontSize = 13.sp, stepSize = 0.5.sp))
                    Text(units.time(t, zone).substringBefore(' '), style = TextStyle(fontSize = 11.5.sp).merge(Tabular), color = Label, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    WeatherSign(r.kindAt(t), r.isNight(t), 30.dp)
                    Spacer(Modifier.height(4.dp))
                    Text(if (c.isNaN()) "–" else f.percent(c.roundToInt()), style = TextStyle(fontFamily = Plex, fontSize = 16.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value)
                }
            }
        }
    }
}

/** The weather page's Clouds card: the cover as seen now, in a word, and the next day's sky in its three layers. Opens the page. */
@Composable
internal fun CloudsCard(r: WeatherReading, units: WxUnits, onClick: () -> Unit) {
    val f = units.f; val zone = r.zone
    val c = r.coverAt(r.now.epochSecond)
    val start = r.hourStart; val end = start + 24 * 3600L
    Card(padding = 14.dp, onClick = onClick) {
        CardLabel(stringResource(R.string.wx_clouds_title), Glyph.CLOUD)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(if (c.isNaN()) "–" else f.number(c.roundToInt()), style = TextStyle(fontFamily = Plex, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.alignByBaseline())
            Text(f.percentSign, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value.copy(alpha = 0.8f), modifier = Modifier.alignByBaseline())
            Spacer(Modifier.width(12.dp))
            Text(stringResource(cloudWord(c)), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Spacer(Modifier.height(10.dp))
        CloudCrossSection(start, end, r, units, 84.dp, labels = true, prayers = true)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(stringResource(R.string.wx_now), style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp), color = Label.copy(alpha = 0.6f))
            Spacer(Modifier.weight(1f))
            Text(units.time(Instant.ofEpochSecond(end), zone), style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp).merge(Tabular), color = Label.copy(alpha = 0.6f))
        }
    }
}
