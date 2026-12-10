package com.noor.app.ui.weather.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.weather.WxUnits
import com.noor.app.weather.Radar
import com.noor.app.weather.WeatherGrid
import kotlin.math.roundToInt

/*
 * (Map round 14, the owner, 10 December 2026: "the map is very finicky ... I have to click sometimes multiple times just for
 * it to register my click ... Even the UI for the map is not good. It's not how the top apps do it.") The weather map's
 * controls, apart from the map itself so that they can be tested without it. Laid out as the top apps lay theirs:
 *
 * - One button for the layers, opening a sheet of them (Apple's Weather: "To switch between a precipitation, temperature,
 *   air quality, or wind map, tap" the overlay button; RainViewer: "Tap the switcher ... to explore the layers").
 * - At the bottom one floating card: the moment and what the picture is, the value at the user's place, then play and a
 *   slim time bar (Google's weather map: "scroll the timeline at the bottom to see changes over time") with Now marked on
 *   it (Windy: the vertical line "which indicates 'now'"), a thin key, and the credits.
 * - A touch on the map reads the weather there (RainViewer: "Tap anywhere on the map to get instant access to
 *   layer-specific data for the selected location"); another touch moves the reading; a touch on it hides it.
 *
 * Every touch target is at least 48 dp, and nothing here takes a touch from another control: before, the bottom panel took
 * every touch event for itself (to keep them from the map under it), and a finger that moved by a pixel between down and
 * up (as a real finger nearly always does) had its tap cancelled on the layer buttons, play, Now and the time bar.
 */

internal val Panel = Color(0xF20E1728)
internal val Edge = Color(0x26FFFFFF)
internal val Soft = Color(0xB3FFFFFF)
internal val Gold = Color(0xFFF1C878)
private val Cream = Color(0xFFF1E1B8)
private val Ink = Color(0xFF1B2B44)
private val SeenBlue = Color(0xFF6FB7FF)

/** Test tags of the map's controls. */
internal object MapTags {
    const val CLOSE = "map-close"
    const val HERE = "map-here"
    const val LAYERS = "map-layers"
    const val SHEET = "map-layer-sheet"
    const val PLAY = "map-play"
    const val NOW = "map-now"
    const val BAR = "map-bar"
    const val CARD = "map-card"
    const val READOUT = "map-readout"
    fun layer(l: MapLayer) = "map-layer-" + l.name
}

/**
 * The panel takes the touches that land on it (so that they do not reach the map under it) without taking them from its
 * own controls: being hit is enough for Compose to keep a touch from the siblings below; nothing is consumed.
 */
internal fun Modifier.keepsTouches(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/** Close, the layer button, back to the place. */
@Composable
internal fun MapTopBar(layer: MapLayer, onClose: () -> Unit, onLayers: () -> Unit, onHere: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(stringResource(R.string.wx_map_close), onClose, Modifier.testTag(MapTags.CLOSE)) { drawClose(it) }
        Spacer(Modifier.weight(1f))
        // (One button for the layers, named for the one shown: the six tabs under the map are gone.)
        val desc = stringResource(R.string.wx_map_layers)
        Row(Modifier.testTag(MapTags.LAYERS).heightIn(min = 48.dp).clip(CircleShape).background(Panel).border(0.75.dp, Edge, CircleShape)
            .clickable(role = Role.Button, onClickLabel = desc, onClick = onLayers).semantics { contentDescription = desc }
            .padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(18.dp)) { drawLayers(Color.White) }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(layer.label), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Canvas(Modifier.size(10.dp)) {
                val s = size.minDimension
                drawLine(Soft, Offset(s * 0.1f, s * 0.3f), Offset(s * 0.5f, s * 0.7f), 1.8.dp.toPx(), StrokeCap.Round)
                drawLine(Soft, Offset(s * 0.5f, s * 0.7f), Offset(s * 0.9f, s * 0.3f), 1.8.dp.toPx(), StrokeCap.Round)
            }
        }
        Spacer(Modifier.weight(1f))
        RoundButton(stringResource(R.string.wx_map_here), onHere, Modifier.testTag(MapTags.HERE)) { drawTarget(it) }
    }
}

/** What the bottom card says about the moment shown. */
internal class MapMoment(
    /** "Now", a day and an hour, or the time a picture was taken. */
    val title: String,
    /** What the picture is (seen by satellite, forecast), or the prayer near the moment ([prayer]). */
    val subtitle: String,
    val prayer: Boolean,
    /** The layer's value at the user's place, or null on a picture seen ([seenTag] stands there). */
    val value: String?,
    val seenTag: String?,
)

/**
 * The floating card at the bottom: the moment, the value at the place, play and the time bar, the key, the credits.
 * [index]: the step shown on [timeline].
 */
@Composable
internal fun MapBottomCard(
    moment: MapMoment, timeline: MapTimeline, index: Int, playing: Boolean, seenWord: String?, prayerTimes: List<Long>,
    dayMarks: List<Pair<Long, String>>, legend: @Composable () -> Unit, credits: String,
    onPlay: () -> Unit, onNow: () -> Unit, onPick: (Int) -> Unit, modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 10.dp).padding(bottom = 8.dp)
        .testTag(MapTags.CARD).clip(shape).background(Panel).border(0.75.dp, Edge, shape).keepsTouches()
        .padding(top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(moment.title, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Color.White, maxLines = 1)
                Text(moment.subtitle, style = TextStyle(fontSize = 13.sp).merge(Tabular), color = if (moment.prayer) Gold else Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (index != timeline.nowIndex) {
                NowChip(onNow)
                Spacer(Modifier.width(10.dp))
            }
            if (moment.value != null) Column(horizontalAlignment = Alignment.End) {
                Text(moment.value, style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White, maxLines = 1)
                Text(stringResource(R.string.wx_map_your_place), style = TextStyle(fontSize = 11.sp), color = Soft, maxLines = 1)
            } else if (moment.seenTag != null) SeenTag(moment.seenTag)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val seen = timeline.steps[index].seen
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            RoundButton(stringResource(if (playing) R.string.wx_map_pause else if (seen) R.string.wx_map_play_seen else R.string.wx_map_play), onPlay,
                Modifier.testTag(MapTags.PLAY), light = true) { if (playing) drawPause(it) else drawPlay(it, rtl) }
            Spacer(Modifier.width(6.dp))
            MapTimeBar(timeline, index, seenWord, prayerTimes, dayMarks, onPick, Modifier.weight(1f).padding(end = 8.dp))
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { legend() }
        Text(credits, style = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp), color = Color(0x80FFFFFF), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
    }
}

/**
 * The time bar: the steps of [timeline] along a slim track, the pictures seen tinted and named ([seenWord]), the forecast
 * named, Now marked by a line and named, the day names at midnight, the prayers as gold dots, and the moment shown as a
 * knob. A touch lands at once on the nearest step (within 14 dp of Now, on Now), and a drag follows the finger: one
 * gesture detector, so that a tap and a drag never cancel each other.
 */
@Composable
internal fun MapTimeBar(timeline: MapTimeline, index: Int, seenWord: String?, prayerTimes: List<Long>, dayMarks: List<Pair<Long, String>>,
                        onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tl by rememberUpdatedState(timeline)
    val pick by rememberUpdatedState(onPick)
    val current by rememberUpdatedState(index)
    val haptics = LocalHapticFeedback.current
    val forecastWord = stringResource(R.string.wx_map_forecast)
    val nowWord = stringResource(R.string.wx_now)
    val label = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val measurer = rememberTextMeasurer()
    val desc = stringResource(R.string.wx_map_title)
    Canvas(modifier.height(52.dp).testTag(MapTags.BAR)
        // (A drag along the bar near the screen's edge is the bar's, not Android's back gesture.)
        .systemGestureExclusion()
        .semantics {
            contentDescription = desc
            progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..timeline.last.toFloat().coerceAtLeast(1f), timeline.last.coerceAtLeast(1) - 1)
            setProgress { v -> pick(v.roundToInt().coerceIn(0, tl.last)); true }
        }
        .pointerInput(rtl) {
            val snap = 14.dp.toPx()
            fun at(x: Float) {
                val w = size.width.toFloat().coerceAtLeast(1f)
                val fr = ((if (rtl) w - x else x) / w).coerceIn(0f, 1f)
                val i = tl.nearest(fr, snap / w)
                if (i != current) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick(i) }
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume(); at(down.position.x)
                drag(down.id) { c -> c.consume(); at(c.position.x) }
            }
        }) {
        val w = size.width; val mid = size.height * 0.56f
        fun x(fr: Float) = (if (rtl) 1f - fr else fr) * w
        val track = 4.dp.toPx()
        drawLine(Color(0x33FFFFFF), Offset(0f, mid), Offset(w, mid), track, StrokeCap.Round)
        val nowX = x(timeline.fraction(timeline.nowIndex))
        if (timeline.hasSeen) {
            drawLine(Color(0x806FB7FF), Offset(x(0f), mid), Offset(nowX, mid), track, StrokeCap.Round)
            if (seenWord != null) {
                val t = measurer.measure(seenWord, label)
                val cx = (x(0f) + nowX) / 2f
                drawText(t, Color(0xCC9CCBFF), Offset((cx - t.size.width / 2f).coerceIn(0f, (w - t.size.width).coerceAtLeast(0f)), 0f))
            }
        }
        // (The forecast's word just after Now, unless a day's name stands there.)
        val fl = measurer.measure(forecastWord, label)
        val fx = if (rtl) nowX - 8.dp.toPx() - fl.size.width else nowX + 8.dp.toPx()
        if (dayMarks.none { kotlin.math.abs(x(timeline.fractionOf(it.first)) - (fx + fl.size.width / 2f)) < fl.size.width }) drawText(fl, Color(0xB3FFFFFF), Offset(fx.coerceIn(0f, (w - fl.size.width).coerceAtLeast(0f)), 0f))
        // The part played so far from Now.
        if (index > timeline.nowIndex) drawLine(Color(0xCCF1E1B8), Offset(nowX, mid), Offset(x(timeline.fraction(index)), mid), track, StrokeCap.Round)
        dayMarks.forEach { (t, name) ->
            val dx = x(timeline.fractionOf(t))
            drawLine(Color(0x66FFFFFF), Offset(dx, mid - 9.dp.toPx()), Offset(dx, mid + 6.dp.toPx()), 1.dp.toPx())
            val tl2 = measurer.measure(name, label)
            drawText(tl2, Color(0xB3FFFFFF), Offset((dx - tl2.size.width / 2f).coerceIn(0f, (w - tl2.size.width).coerceAtLeast(0f)), 0f))
        }
        prayerTimes.forEach { t -> if (t >= timeline.steps.first().time && t <= timeline.steps.last().time) drawCircle(Gold, 2.6.dp.toPx(), Offset(x(timeline.fractionOf(t)), mid)) }
        // Now: a line across the track, named under it.
        drawLine(Color.White, Offset(nowX, mid - 8.dp.toPx()), Offset(nowX, mid + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        val nl = measurer.measure(nowWord, label)
        drawText(nl, if (index == timeline.nowIndex) Color(0x99FFFFFF) else Color.White, Offset((nowX - nl.size.width / 2f).coerceIn(0f, (w - nl.size.width).coerceAtLeast(0f)), mid + 10.dp.toPx()))
        val kx = x(timeline.fraction(index))
        drawCircle(Color(0x55000000), 11.dp.toPx(), Offset(kx, mid + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(kx, mid))
        drawCircle(if (timeline.steps[index].seen) Color(0xFF2F7BEA) else Ink, 4.dp.toPx(), Offset(kx, mid))
    }
}

/**
 * The layers, as a sheet over the map (the button at the top opens it): each its colours, its name, and what it shows,
 * seen and forecast or forecast only. A touch picks one and closes the sheet; a touch beside it, or Back, closes it.
 */
@Composable
internal fun BoxScope.MapLayerSheet(open: Boolean, current: MapLayer, seen: Set<MapLayer>, onPick: (MapLayer) -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(open, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0x73000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.wx_map_close), onClick = onDismiss))
    }
    AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        // (Each tile's colours run as its key's do: from the right in Arabic.)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Column(Modifier.fillMaxWidth().testTag(MapTags.SHEET).clip(shape).background(Color(0xFA0E1728)).border(0.75.dp, Edge, shape).keepsTouches()
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(Color(0x40FFFFFF)))
            Text(stringResource(R.string.wx_map_layers), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = Color.White,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 12.dp))
            MapLayer.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { l ->
                        val on = l == current
                        val tileShape = RoundedCornerShape(16.dp)
                        Column(Modifier.weight(1f).heightIn(min = 76.dp).testTag(MapTags.layer(l)).clip(tileShape)
                            .background(if (on) Color(0x26F1E1B8) else Color(0x12FFFFFF)).border(if (on) 1.5.dp else 0.75.dp, if (on) Cream else Edge, tileShape)
                            .semantics { selected = on }
                            .clickable(role = Role.RadioButton) { onPick(l) }.padding(horizontal = 10.dp, vertical = 10.dp)) {
                            Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Brush.horizontalGradient(keyTicks(l).map { Color(l.color(it) or (0xFF shl 24)) }.let { if (rtl) it.reversed() else it })))
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(l.label), style = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), color = if (on) Cream else Color.White, maxLines = 2)
                            Text(stringResource(if (l in seen) R.string.wx_map_seen_and_forecast else R.string.wx_map_forecast), style = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp), color = Soft, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

/** (Round 12) Back to Now: shown whenever the map is away from it. 48 dp tall to the touch. */
@Composable
internal fun NowChip(onClick: () -> Unit) {
    Box(Modifier.testTag(MapTags.NOW).heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_now), onClick = onClick), contentAlignment = Alignment.Center) {
        Row(Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(12.dp)) {
                val r = size.minDimension / 2
                drawArc(Ink, -60f, 300f, false, Offset.Zero, size, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(Ink, 1.6.dp.toPx(), Offset(r, r))
            }
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.wx_now), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Ink)
        }
    }
}

/** What took the picture shown (Radar, Satellite), where the forecast's value stands: a picture seen is not a figure. */
@Composable
internal fun SeenTag(word: String) {
    Row(Modifier.clip(CircleShape).background(Color(0x332F7BEA)).border(0.75.dp, Color(0x662F7BEA), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(SeenBlue))
        Spacer(Modifier.width(7.dp))
        Text(word, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color.White)
    }
}

/**
 * (Round 11) The key of a radar or satellite picture drawn in the source's own colours, with its values (mm/h); where the
 * source's scale is not known, a line saying the colours are its own.
 */
@Composable
internal fun RadarLegend(r: Radar, units: WxUnits) {
    val scale = r.scale
    if (scale == null) {
        Text(stringResource(R.string.wx_map_radar_colours, r.credit), style = TextStyle(fontSize = 11.sp), color = Soft, modifier = Modifier.height(22.dp))
        return
    }
    val shown = listOf(0f, 2f, 5f, 10f, 20f, 50f)
    val rtlScale = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(6.dp).graphicsLayer { scaleX = rtlScale }) {
            val n = scale.size
            scale.forEachIndexed { i, (_, c) -> drawRect(Color(c), Offset(size.width * i / n, 0f), Size(size.width / n + 1f, size.height)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            shown.forEachIndexed { k, v ->
                val label = (if (units.fahrenheit) units.f.decimal(String.format(java.util.Locale.ROOT, "%.1f", v / 25.4f)) else units.f.number(v.roundToInt())) + if (k == shown.size - 1) "+" else ""
                Text(label, style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp).merge(Tabular), color = Soft, maxLines = 1,
                    textAlign = if (k == 0) TextAlign.Start else if (k == shown.size - 1) TextAlign.End else TextAlign.Center,
                    modifier = Modifier.weight(if (k == 0 || k == shown.size - 1) 0.75f else 1f))
            }
            Text(" " + stringResource(if (units.fahrenheit) R.string.wx_map_unit_inh else R.string.wx_map_unit_mmh), style = TextStyle(fontSize = 10.5.sp), color = Soft)
        }
    }
}

/** The values a layer's key is marked at (and the colours its tile in the sheet shows: the same as the key's, not the
 *  scale's far end, which for rain was yellow to purple while the key ran blue to red). */
internal fun keyTicks(layer: MapLayer): List<Float> = when (layer) {
    MapLayer.RAIN -> listOf(0.2f, 1f, 5f, 10f, 25f)
    MapLayer.TEMP -> listOf(-10f, 0f, 10f, 20f, 30f, 40f)
    MapLayer.WIND -> listOf(0f, 20f, 40f, 60f, 80f)
    MapLayer.CLOUDS -> listOf(0f, 25f, 50f, 75f, 100f)
    MapLayer.DUST -> listOf(50f, 150f, 400f, 1000f)
    MapLayer.AIR -> listOf(0f, 50f, 100f, 150f, 200f, 300f)
}

/** The layer's key: its colours along a thin bar, a few values under it, its unit after them. */
@Composable
internal fun Legend(layer: MapLayer, units: WxUnits) {
    val ticks = keyTicks(layer)
    val unit = when (layer) {
        MapLayer.RAIN -> stringResource(if (units.fahrenheit) R.string.wx_map_unit_inh else R.string.wx_map_unit_mmh)
        MapLayer.TEMP -> leftToRight(if (units.fahrenheit) "°F" else "°C")
        MapLayer.WIND -> stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
        MapLayer.CLOUDS -> "%"
        MapLayer.DUST -> stringResource(R.string.wx_map_unit_ug)
        MapLayer.AIR -> stringResource(R.string.wx_map_unit_aqi)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            // (Evenly spaced in the ticks' order, as the national services' scales; in Arabic the colours run from the right.)
            val rtlScale = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
            Canvas(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).graphicsLayer { scaleX = rtlScale }) {
                val n = 64
                for (k in 0 until n) {
                    val pos = k / (n - 1f) * (ticks.size - 1); val i = pos.toInt().coerceAtMost(ticks.size - 2); val t = pos - i
                    val v = ticks[i] + (ticks[i + 1] - ticks[i]) * t
                    drawRect(Color(layer.color(v) or (0xFF shl 24)), Offset(size.width * k / n, 0f), Size(size.width / n + 1f, size.height))
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp).height(13.dp)) {
                val w = maxWidth
                ticks.forEachIndexed { i, t ->
                    val label = when (layer) {
                        MapLayer.TEMP -> units.f.number(units.t(t))
                        MapLayer.WIND -> units.speed(t)
                        MapLayer.RAIN -> if (units.fahrenheit) units.f.decimal(String.format(java.util.Locale.ROOT, "%.2f", t / 25.4f)) else units.f.digits(if (t < 1f) t.toString() else t.roundToInt().toString())
                        else -> units.f.number(t.roundToInt())
                    }
                    val frac = i / (ticks.size - 1f)
                    val align = when (i) { 0 -> Alignment.CenterStart; ticks.size - 1 -> Alignment.CenterEnd; else -> Alignment.Center }
                    Box(Modifier.fillMaxSize(), contentAlignment = align) {
                        Text(leftToRight(label), style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp).merge(Tabular), color = Soft, maxLines = 1,
                            modifier = if (i == 0 || i == ticks.size - 1) Modifier else Modifier.offset(x = w * (frac - 0.5f)))
                    }
                }
            }
        }
        Text(unit, style = TextStyle(fontSize = 10.5.sp, lineHeight = 12.sp), color = Soft, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** [s] kept left to right inside Arabic: in the key, "-10" read "10-" and "°C" read "C°" (seen on the emulator, 10 December). */
internal fun leftToRight(s: String) = "\u2066$s\u2069"

/** A layer's value as words: its unit, the user's units and digits; a dash where there is none. */
@Composable
internal fun formatValue(layer: MapLayer, v: Float, units: WxUnits): String {
    val f = units.f
    if (v.isNaN()) return "–"
    return when (layer) {
        MapLayer.TEMP -> units.temp(v)
        MapLayer.WIND -> units.speed(v) + " " + stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
        MapLayer.RAIN -> stringResource(if (units.fahrenheit) R.string.wx_in else R.string.wx_mm,
            f.decimal(String.format(java.util.Locale.ROOT, if (units.fahrenheit) "%.2f" else "%.1f", if (units.fahrenheit) v / 25.4f else v)))
        MapLayer.CLOUDS -> f.percent(v.roundToInt())
        MapLayer.DUST -> f.number(v.roundToInt()) + " " + stringResource(R.string.wx_map_unit_ug)
        MapLayer.AIR -> f.number(v.roundToInt()) + " " + stringResource(R.string.wx_map_unit_aqi)
    }
}

/**
 * The weather at a touched place, at the moment shown ([caption]: "Forecast for ..."): temperature and wind, rain and
 * cloud, and the dust and air when the grid has them. A touch on it hides it.
 */
@Composable
internal fun MapReadout(g: WeatherGrid, lat: Double, lon: Double, hour: Float, caption: String, units: WxUnits, onHide: () -> Unit, modifier: Modifier) {
    val f = units.f
    val t = g.sample(WeatherGrid.Field.TEMP, lat, lon, hour)
    if (t.isNaN()) return
    val ws = g.windSpeed(lat, lon, hour); val wf = g.windFrom(lat, lon, hour)
    val rain = g.sample(WeatherGrid.Field.RAIN, lat, lon, hour); val cloud = g.sample(WeatherGrid.Field.CLOUD, lat, lon, hour)
    val dust = g.sample(WeatherGrid.Field.DUST, lat, lon, hour); val aqi = g.sample(WeatherGrid.Field.AQI, lat, lon, hour)
    val hide = stringResource(R.string.wx_map_hide_reading)
    Column(modifier.width(220.dp).testTag(MapTags.READOUT).clip(RoundedCornerShape(18.dp)).background(Panel).border(0.75.dp, Edge, RoundedCornerShape(18.dp))
        .clickable(onClickLabel = hide, onClick = onHide).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(caption, style = TextStyle(fontSize = 11.5.sp).merge(Tabular), color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(units.temp(t), style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White)
            Spacer(Modifier.width(12.dp))
            Canvas(Modifier.size(18.dp)) {
                rotate(wf + 180f) {
                    val c = center; val r = size.minDimension / 2
                    drawPath(Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.55f, c.y + r * 0.75f); lineTo(c.x, c.y + r * 0.35f); lineTo(c.x - r * 0.55f, c.y + r * 0.75f); close() }, Color.White)
                }
            }
            Spacer(Modifier.width(5.dp))
            Text(units.speed(ws) + " " + stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh), style = TextStyle(fontSize = 14.sp).merge(Tabular), color = Color.White)
        }
        val rows = buildList {
            add(stringResource(R.string.wx_layer_rain) to formatValue(MapLayer.RAIN, if (rain.isNaN()) 0f else rain, units))
            add(stringResource(R.string.wx_clouds) to (if (cloud.isNaN()) "–" else f.percent(cloud.roundToInt())))
            if (!dust.isNaN()) add(stringResource(R.string.wx_ins_dust) to f.number(dust.roundToInt()) + " " + stringResource(R.string.wx_map_unit_ug))
            if (!aqi.isNaN()) add(stringResource(R.string.wx_layer_air) to f.number(aqi.roundToInt()))
        }
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                Text(k, style = TextStyle(fontSize = 13.sp), color = Soft, modifier = Modifier.weight(1f))
                Text(v, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Color.White)
            }
        }
    }
}

/** A round button, 48 dp: the size Android asks of a touch target. */
@Composable
internal fun RoundButton(desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, light: Boolean = false, draw: DrawScope.(Color) -> Unit) {
    val fg = if (light) Ink else Color.White
    Box(modifier.size(48.dp).clip(CircleShape).background(if (light) Cream else Panel).border(0.75.dp, if (light) Color.Transparent else Edge, CircleShape)
        .clickable(role = Role.Button, onClickLabel = desc, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) { draw(fg) }
    }
}

internal fun DrawScope.drawClose(c: Color) {
    val s = size.minDimension; val w = 2.2.dp.toPx()
    drawLine(c, Offset(s * 0.15f, s * 0.15f), Offset(s * 0.85f, s * 0.85f), w, StrokeCap.Round)
    drawLine(c, Offset(s * 0.85f, s * 0.15f), Offset(s * 0.15f, s * 0.85f), w, StrokeCap.Round)
}

internal fun DrawScope.drawTarget(c: Color) {
    val s = size.minDimension; val w = 2.dp.toPx()
    drawCircle(c, s * 0.32f, center, style = Stroke(w))
    drawCircle(c, s * 0.12f, center)
    for (k in 0 until 4) {
        val a = Math.toRadians(90.0 * k); val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
        drawLine(c, center + Offset(dx * s * 0.34f, dy * s * 0.34f), center + Offset(dx * s * 0.5f, dy * s * 0.5f), w, StrokeCap.Round)
    }
}

/** Two stacked sheets: the layers. */
internal fun DrawScope.drawLayers(c: Color) {
    val s = size.minDimension; val w = 1.8.dp.toPx()
    fun sheet(y: Float, filled: Boolean) {
        val p = Path().apply { moveTo(s * 0.5f, y); lineTo(s * 0.95f, y + s * 0.22f); lineTo(s * 0.5f, y + s * 0.44f); lineTo(s * 0.05f, y + s * 0.22f); close() }
        if (filled) drawPath(p, c) else drawPath(p, c, style = Stroke(w, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
    sheet(s * 0.42f, false)
    sheet(s * 0.12f, true)
}

internal fun DrawScope.drawPlay(c: Color, rtl: Boolean) {
    val s = size.minDimension
    val p = if (!rtl) Path().apply { moveTo(s * 0.25f, s * 0.12f); lineTo(s * 0.9f, s * 0.5f); lineTo(s * 0.25f, s * 0.88f); close() }
        else Path().apply { moveTo(s * 0.75f, s * 0.12f); lineTo(s * 0.1f, s * 0.5f); lineTo(s * 0.75f, s * 0.88f); close() }
    drawPath(p, c)
}

internal fun DrawScope.drawPause(c: Color) {
    val s = size.minDimension; val w = s * 0.2f
    drawRoundRect(c, Offset(s * 0.22f, s * 0.14f), Size(w, s * 0.72f), CornerRadius(2f))
    drawRoundRect(c, Offset(s * 0.58f, s * 0.14f), Size(w, s * 0.72f), CornerRadius(2f))
}

/** The readout's place on the screen, above the touched point, kept on the screen. */
internal fun readoutOffset(px: Float, py: Float, wPx: Float, cardW: Float, lift: Float, top: Float): IntOffset =
    IntOffset((px - cardW / 2).roundToInt().coerceIn(8, (wPx - cardW - 8).roundToInt().coerceAtLeast(8)), (py - lift).roundToInt().coerceAtLeast(top.roundToInt()))

