package com.noor.app.ui.weather.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.stateDescription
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
internal val Cream = Color(0xFFF1E1B8)
internal val Ink = Color(0xFF1B2B44)
private val SeenBlue = Color(0xFF6FB7FF)

/** Test tags of the map's controls. */
internal object MapTags {
    const val CLOSE = "map-close"
    const val HERE = "map-here"
    const val LAYERS = "map-layers"
    const val SWEEP = "map-loading-sweep"
    const val LOADING = "map-loading"
    const val STATUS = "map-status"
    const val SOURCES = "map-sources"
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

/**
 * (Map round 15, the owner, 11 December 2026: "the fact that I have to click twice to change the weather displayed setting
 * on the map ... make it look cleaner".) The top of the map: close, and every layer at once in one segmented control of
 * glass, each its sign and its short name; one touch shows a layer. The white pill behind the layer shown slides to the
 * one touched (a spring). While that layer's weather is on its way ([loading]) the pill alone says so, calmly
 * ([LoadingLine]): map round 17, the owner: "the loading animation, it's way too fast and bright and way too annoying ...
 * don't have the loading animation be on the map itself. Just keep it on that indicator."
 */
@Composable
internal fun MapTopBar(layer: MapLayer, loading: Boolean, motion: Boolean, onClose: () -> Unit, onPick: (MapLayer) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 14.dp, end = 14.dp, top = TOP_GAP, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(stringResource(R.string.wx_map_close), onClose, Modifier.testTag(MapTags.CLOSE)) { drawClose(it) }
        Spacer(Modifier.width(10.dp))
        MapLayerPicker(layer, loading, motion, onPick, Modifier.weight(1f))
    }
}

/** The layers side by side ([MapTopBar]); in Arabic from the right, as the row. */
@Composable
internal fun MapLayerPicker(current: MapLayer, loading: Boolean, motion: Boolean, onPick: (MapLayer) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val layers = MapLayer.entries
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(modifier.height(PICKER_H).testTag(MapTags.LAYERS).mapGlass(shape).keepsTouches().padding(3.dp)) {
        val seg = maxWidth / layers.size
        val target = seg * layers.indexOf(current)
        val x by androidx.compose.animation.core.animateDpAsState(target,
            if (motion) androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 520f) else androidx.compose.animation.core.snap(), label = "pill")
        val loadingWord = stringResource(R.string.wx_map_loading)
        // The pill: white glass behind the layer shown; a slow, faint line along its foot while its weather comes.
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(seg).fillMaxHeight().clip(RoundedCornerShape(15.dp)).background(Color.White)) {
            LoadingLine(loading, motion, Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 4.dp)
                .fillMaxWidth().height(3.dp))
        }
        Row(Modifier.fillMaxSize()) {
            layers.forEach { l ->
                val on = l == current
                val fg by androidx.compose.animation.animateColorAsState(if (on) Ink else Color.White.copy(alpha = 0.86f),
                    if (motion) tween(220) else snap(), label = "fg")
                val label = stringResource(l.short)
                Column(Modifier.weight(1f).fillMaxHeight().testTag(MapTags.layer(l))
                    .semantics { selected = on; contentDescription = label; if (on && loading) stateDescription = loadingWord }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        if (!on) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(l) }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Canvas(Modifier.size(18.dp)) { drawLayerSign(l, fg) }
                    Spacer(Modifier.height(3.dp))
                    androidx.compose.foundation.text.BasicText(label, Modifier.padding(horizontal = 2.dp),
                        style = TextStyle(fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        color = { fg }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.5.sp, maxFontSize = 11.5.sp, stepSize = 0.5.sp))
                }
            }
        }
    }
}

/** The picker's height: a sign and a short name, 48 dp and more to the touch. */
internal val PICKER_H = 54.dp
/** The room between the status bar and the controls. */
internal val TOP_GAP = 12.dp

/** The map's glass: a deep blue, lit a little from above, its edge brighter at the top. */
// (Map round 15, the panning measured slower: each glass surface, with all it holds, is kept as one picture, drawn again only
// when something in it changes; while the map moves under it, it is laid over the map as it is, not drawn anew each frame.)
internal fun Modifier.mapGlass(shape: androidx.compose.ui.graphics.Shape): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color(0xEB1A2740), Color(0xEB0E1728))))
    .border(0.75.dp, Brush.verticalGradient(listOf(Color(0x47FFFFFF), Color(0x12FFFFFF))), shape)

/** Back to the place: a disc above the card's end (where the thumb is). */
@Composable
internal fun HereButton(onHere: () -> Unit, modifier: Modifier = Modifier) =
    RoundButton(stringResource(R.string.wx_map_here), onHere, modifier.testTag(MapTags.HERE)) { drawTarget(it) }

/** What the map says about its weather: on its way, or why it cannot come. */
enum class MapStatus { LOADING, OFFLINE, BUSY, GROUND }

/**
 * (Map round 17, the owner, 11 December 2026: "the loading animation, it's way too fast and bright and way too annoying. I
 * like the idea, but it's implemented in a wrong way ... don't have the loading animation be on the map itself. Just keep
 * it on that indicator.") Round 15's band of light swept over the whole map and a capsule said "Loading"; now nothing of
 * the loading is drawn over the map, which stays as it is and answers every touch: the layer's own pill says it
 * ([MapLayerPicker], [LoadingLine]), and the play button while Play gathers its pictures. Over the map, only when the
 * weather cannot come: a still capsule under the layers, "No connection" or "The weather service is busy".
 */
@Composable
internal fun BoxScope.MapLoading(status: MapStatus?, motion: Boolean, topPad: androidx.compose.ui.unit.Dp) {
    val problem = status?.takeIf { it != MapStatus.LOADING }
    // (26 December 2026) The words stay as they are while they fade: "The weather service is busy" went out as "No connection".
    val said = remember { arrayOf(MapStatus.OFFLINE) }
    if (problem != null) said[0] = problem
    AnimatedVisibility(problem != null, Modifier.align(Alignment.TopCenter).padding(top = topPad),
        enter = fadeIn(tween(300)) + slideInVertically(if (motion) spring(dampingRatio = 0.9f, stiffness = 300f) else snap()) { -it / 3 },
        exit = fadeOut(tween(300))) {
        val s = said[0]
        val text = stringResource(when (s) { MapStatus.BUSY -> R.string.wx_busy; MapStatus.GROUND -> R.string.wx_map_no_ground; else -> R.string.wx_map_offline })
        MapWord(text, CircleShape, Modifier.testTag(MapTags.STATUS).padding(horizontal = 24.dp).semantics { contentDescription = text })
    }
}

/** What the map has to say, in its dark glass; [k]: its size against the big map's (the weather page's card says it smaller, in as many [lines] as it takes). */
@Composable
internal fun MapWord(text: String, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier = Modifier, k: Float = 1f, lines: Int = 2) {
    Row(modifier.mapGlass(shape).padding(start = 14.dp * k, end = 16.dp * k, top = 9.dp * k, bottom = 9.dp * k), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(14.dp * k)) { drawCloudOff(Color.White) }
        Spacer(Modifier.width(8.dp * k))
        Text(text, style = TextStyle(fontSize = 14.sp * k, fontWeight = FontWeight.Medium), color = Color.White, maxLines = lines)
    }
}

/**
 * (Map round 17) The loading cue: a short line gliding slowly along a thin track, eased at both ends, in the ink of the
 * pill it sits in (soft, but plain to see: the first, fainter, was "almost invisible" in the owner's review); it fades in and out (never flashes) and stands still, at half its track, when the phone's
 * animations are off ([motion]). Tagged [MapTags.LOADING] while shown.
 */
@Composable
internal fun LoadingLine(loading: Boolean, motion: Boolean, modifier: Modifier = Modifier, ink: Color = Ink) {
    val shown by androidx.compose.animation.core.animateFloatAsState(if (loading) 1f else 0f,
        if (motion) tween(if (loading) 500 else 350) else snap(), label = "loading-alpha")
    if (shown <= 0f && !loading) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val glide = if (motion) rememberInfiniteTransition(label = "loading").animateFloat(0f, 1f,
        infiniteRepeatable(tween(LOADING_GLIDE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "glide") else null
    Canvas(modifier.then(if (loading) Modifier.testTag(MapTags.LOADING) else Modifier)) {
        val w = size.width; val h = size.height; val y = h / 2f
        drawLine(ink.copy(alpha = 0.14f * shown), Offset(0f, y), Offset(w, y), h, StrokeCap.Round)
        val seg = w * 0.42f
        val p = glide?.value ?: 0.5f
        val x0 = (if (rtl) 1f - p else p) * (w - seg)
        drawLine(ink.copy(alpha = 0.62f * shown), Offset(x0, y), Offset(x0 + seg, y), h, StrokeCap.Round)
    }
}

/**
 * [loading] without its flicker: shown once it has lasted [LOADING_SHOWN_MS] (stepping through hours already loaded shows nothing), and
 * (26 December 2026) gone once nothing has been on its way for [LOADING_GONE_MS]: tiles come in handfuls, with a moment between them.
 */
@Composable
internal fun steadyLoading(loading: Boolean): Boolean {
    var shown by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(loading) { kotlinx.coroutines.delay(if (loading) LOADING_SHOWN_MS else LOADING_GONE_MS); shown = loading }
    return shown
}
internal const val LOADING_SHOWN_MS = 250L
internal const val LOADING_GONE_MS = 400L

/** One glide of the loading line, from one end to the other: slow, so that it reads as waiting, not as alarm. */
internal const val LOADING_GLIDE_MS = 1600

/** The sign of a layer, drawn in [c] (the same weight as the map's other signs). */
internal fun DrawScope.drawLayerSign(l: MapLayer, c: Color) {
    val s = size.minDimension; val w = 1.7.dp.toPx()
    val st = Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    when (l) {
        MapLayer.RAIN -> drawPath(Path().apply {
            moveTo(s * 0.5f, s * 0.08f); cubicTo(s * 0.62f, s * 0.3f, s * 0.84f, s * 0.48f, s * 0.84f, s * 0.64f)
            cubicTo(s * 0.84f, s * 0.84f, s * 0.68f, s * 0.95f, s * 0.5f, s * 0.95f); cubicTo(s * 0.32f, s * 0.95f, s * 0.16f, s * 0.84f, s * 0.16f, s * 0.64f)
            cubicTo(s * 0.16f, s * 0.48f, s * 0.38f, s * 0.3f, s * 0.5f, s * 0.08f); close() }, c, style = st)
        MapLayer.TEMP -> {
            drawRoundRect(c, Offset(s * 0.38f, s * 0.05f), Size(s * 0.24f, s * 0.6f), CornerRadius(s * 0.12f), style = st)
            drawCircle(c, s * 0.2f, Offset(s * 0.5f, s * 0.76f))
            drawLine(c, Offset(s * 0.5f, s * 0.35f), Offset(s * 0.5f, s * 0.7f), w * 1.3f, StrokeCap.Round)
        }
        MapLayer.WIND -> {
            drawPath(Path().apply { moveTo(s * 0.06f, s * 0.36f); lineTo(s * 0.66f, s * 0.36f); cubicTo(s * 0.92f, s * 0.36f, s * 0.92f, s * 0.06f, s * 0.68f, s * 0.08f) }, c, style = st)
            drawPath(Path().apply { moveTo(s * 0.06f, s * 0.58f); lineTo(s * 0.8f, s * 0.58f); cubicTo(s * 1.0f, s * 0.58f, s * 1.0f, s * 0.9f, s * 0.76f, s * 0.88f) }, c, style = st)
            drawLine(c, Offset(s * 0.06f, s * 0.8f), Offset(s * 0.46f, s * 0.8f), w, StrokeCap.Round)
        }
        MapLayer.CLOUDS -> drawPath(Path().apply {
            moveTo(s * 0.26f, s * 0.8f); cubicTo(s * 0.04f, s * 0.8f, s * 0.04f, s * 0.5f, s * 0.26f, s * 0.5f)
            cubicTo(s * 0.28f, s * 0.24f, s * 0.62f, s * 0.18f, s * 0.7f, s * 0.42f); cubicTo(s * 0.96f, s * 0.4f, s * 1.0f, s * 0.8f, s * 0.74f, s * 0.8f); close() }, c, style = st)
        MapLayer.DUST -> {
            for ((k, y) in listOf(0.28f, 0.52f, 0.76f).withIndex()) drawLine(c, Offset(s * (0.08f + k * 0.1f), s * y), Offset(s * (0.62f + k * 0.08f), s * y), w, StrokeCap.Round)
            drawCircle(c, w * 0.8f, Offset(s * 0.86f, s * 0.28f)); drawCircle(c, w * 0.8f, Offset(s * 0.9f, s * 0.6f)); drawCircle(c, w * 0.8f, Offset(s * 0.2f, s * 0.92f))
        }
        MapLayer.AIR -> {
            drawArc(c, 150f, 240f, false, Offset(s * 0.08f, s * 0.12f), Size(s * 0.84f, s * 0.84f), style = st)
            drawLine(c, Offset(s * 0.5f, s * 0.54f), Offset(s * 0.7f, s * 0.32f), w * 1.2f, StrokeCap.Round)
            drawCircle(c, w * 1.1f, Offset(s * 0.5f, s * 0.54f))
        }
    }
}

/** A cloud crossed out: no connection, or the service refused. */
internal fun DrawScope.drawCloudOff(c: Color) {
    drawLayerSign(MapLayer.CLOUDS, c)
    val s = size.minDimension
    drawLine(c, Offset(s * 0.1f, s * 0.08f), Offset(s * 0.9f, s * 0.92f), 1.7.dp.toPx(), StrokeCap.Round)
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
 * [index]: the step shown on [timeline]; [buffering]: while Play gathers its pictures, how many are in (0 to 1), shown
 * round the play button; [position], [moving], [labelOf], [onScrub]: the time bar's moving thumb ([MapTimeBar]).
 */
@Composable
internal fun MapBottomCard(
    moment: MapMoment, timeline: MapTimeline, index: Int, playing: Boolean, seenWord: String?,
    dayMarks: List<Pair<Long, String>>, legend: @Composable () -> Unit, credits: String,
    onPlay: () -> Unit, onNow: () -> Unit, onPick: (Int) -> Unit, modifier: Modifier = Modifier,
    buffering: Float? = null, position: () -> Float = { index.toFloat() }, moving: () -> Float = { 0f },
    labelOf: (Int) -> String = { "" }, onScrub: (Float?) -> Unit = {},
) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 8.dp)
        .testTag(MapTags.CARD).mapGlass(shape).keepsTouches()
        .padding(top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(moment.title, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Color.White, maxLines = 1)
                Text(moment.subtitle, style = TextStyle(fontSize = 13.sp).merge(Tabular), color = if (moment.prayer) Gold else Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            PlayButton(stringResource(if (playing) R.string.wx_map_pause else if (seen) R.string.wx_map_play_seen else R.string.wx_map_play),
                playing, buffering, onPlay, rtl)
            Spacer(Modifier.width(6.dp))
            MapTimeBar(timeline, index, seenWord, dayMarks, position, moving, labelOf, onScrub, onPick, Modifier.weight(1f).padding(end = 8.dp))
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { legend() }
        MapSources(credits)
    }
}

/**
 * (Map round 15: the card's credits, a long grey paragraph, made one line.) "Sources" and the map's own notice, which its
 * licence asks to be shown; a touch opens every source in the card (no link leaves the app), another closes them.
 */
@Composable
internal fun MapSources(credits: String) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val label = stringResource(R.string.wx_map_sources)
    Column(Modifier.fillMaxWidth().testTag(MapTags.SOURCES)
        .clickable(onClickLabel = label, role = Role.Button) { open = !open }
        .semantics { stateDescription = if (open) credits else label }
        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp).heightIn(min = 32.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold), color = Color(0xB3FFFFFF), maxLines = 1)
            val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, label = "chev")
            Canvas(Modifier.padding(start = 3.dp).size(10.dp).graphicsLayer { rotationZ = turn }) {
                val w = size.width; val st = 1.3.dp.toPx()
                drawLine(Color(0xB3FFFFFF), Offset(w * 0.15f, w * 0.35f), Offset(w * 0.5f, w * 0.7f), st, StrokeCap.Round)
                drawLine(Color(0xB3FFFFFF), Offset(w * 0.5f, w * 0.7f), Offset(w * 0.85f, w * 0.35f), st, StrokeCap.Round)
            }
            Spacer(Modifier.width(10.dp))
            if (!open) Text(stringResource(R.string.wx_map_base_short), style = TextStyle(fontSize = 10.5.sp), color = Color(0x80FFFFFF),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        androidx.compose.animation.AnimatedVisibility(open, enter = androidx.compose.animation.expandVertically() + fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + fadeOut()) {
            Text(credits, style = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp), color = Color(0x99FFFFFF), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * (Map round 17, the owner: "the player ... It's horrible ... so choppy ... It doesn't even make much sense ... There's
 * some weird golden dots on the line.") The time bar, made as the best weather maps make theirs (Apple Weather's map,
 * Windy, Zoom Earth, RainViewer): one clean track, the past (the pictures seen, tinted blue and named) apart from the
 * forecast by a gap at **Now**, which is marked across the track and named under it; the day names at their midnights;
 * nothing else on the line. The thumb is where the map is: it glides with Play and follows the finger continuously (the
 * map cross-fades between the two pictures either side of it, [Crossfade]), and while it moves a label rides above it
 * with the moment it shows. Drawn in one Canvas that reads the moving position only as it draws, so a drag or Play
 * redraws the bar alone, sixty times a second, and composes nothing.
 *
 * [position]: where the thumb is, in steps (between two while it moves); [moving]: how much the moment's label shows (0
 * to 1); [labelOf]: a step's moment in words. A touch lands at once and a drag follows the finger ([onScrub] with the
 * position, null when the finger lifts); [onPick] whenever the nearest step changes; within 14 dp of Now, Now.
 */
@Composable
internal fun MapTimeBar(timeline: MapTimeline, index: Int, seenWord: String?, dayMarks: List<Pair<Long, String>>,
                        position: () -> Float, moving: () -> Float, labelOf: (Int) -> String,
                        onScrub: (Float?) -> Unit, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tl by rememberUpdatedState(timeline)
    val pick by rememberUpdatedState(onPick)
    val scrub by rememberUpdatedState(onScrub)
    val current by rememberUpdatedState(index)
    val haptics = LocalHapticFeedback.current
    val forecastWord = stringResource(R.string.wx_map_forecast)
    val nowWord = stringResource(R.string.wx_now)
    val small = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val bubbleStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).merge(Tabular)
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val desc = stringResource(R.string.wx_map_title)
    Canvas(modifier.height(60.dp).testTag(MapTags.BAR)
        .systemGestureExclusion()
        .semantics {
            contentDescription = desc
            progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..timeline.last.toFloat().coerceAtLeast(1f), timeline.last.coerceAtLeast(1) - 1)
            setProgress { v -> pick(v.roundToInt().coerceIn(0, tl.last)); true }
        }
        .pointerInput(rtl) {
            val snap = 14.dp.toPx()
            var last = -1
            fun at(x: Float) {
                val w = size.width.toFloat().coerceAtLeast(1f)
                val fr = ((if (rtl) w - x else x) / w).coerceIn(0f, 1f)
                val p = tl.positionAt(fr, snap / w)
                scrub(p)
                val i = tl.between(p).nearest
                if (i != last) { last = i; if (i != current) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); pick(i) } }
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                last = current
                down.consume(); at(down.position.x)
                drag(down.id) { c -> c.consume(); at(c.position.x) }
                scrub(null)
            }
        }) {
        val w = size.width; val mid = 35.dp.toPx()
        fun x(fr: Float) = (if (rtl) 1f - fr else fr) * w
        val track = 4.dp.toPx(); val gap = 3.dp.toPx()
        val nowX = x(timeline.fraction(timeline.nowIndex))
        val p = position().coerceIn(0f, timeline.last.toFloat())
        val kx = x(timeline.fractionAt(p))
        val toward = if (rtl) -1f else 1f
        // The past and the forecast, apart at Now.
        if (timeline.hasSeen) {
            drawLine(Color(0x666FB7FF), Offset(x(0f), mid), Offset(nowX - toward * gap, mid), track, StrokeCap.Round)
            drawLine(Color(0x33FFFFFF), Offset(nowX + toward * gap, mid), Offset(x(1f), mid), track, StrokeCap.Round)
        } else drawLine(Color(0x33FFFFFF), Offset(x(0f), mid), Offset(x(1f), mid), track, StrokeCap.Round)
        // From Now to the thumb: how far into the forecast (cream) or back into the past (blue).
        val nowP = timeline.nowIndex.toFloat()
        if (p > nowP + 0.01f) drawLine(Color(0xD9F1E1B8), Offset(nowX + toward * gap, mid), Offset(kx, mid), track, StrokeCap.Round)
        else if (p < nowP - 0.01f) drawLine(Color(0xFF6FB7FF), Offset(kx, mid), Offset(nowX - toward * gap, mid), track, StrokeCap.Round)
        // The day names at their midnights, under the track.
        val nl = measurer.measure(nowWord, small)
        val nowLabelX = (nowX - nl.size.width / 2f).coerceIn(0f, (w - nl.size.width).coerceAtLeast(0f))
        val under = mid + 10.dp.toPx()
        dayMarks.forEach { (t, name) ->
            val dx = x(timeline.fractionOf(t))
            drawLine(Color(0x59FFFFFF), Offset(dx, mid - 5.dp.toPx()), Offset(dx, mid + 5.dp.toPx()), 1.dp.toPx())
            val dl = measurer.measure(name, small)
            val lx = (dx - dl.size.width / 2f).coerceIn(0f, (w - dl.size.width).coerceAtLeast(0f))
            if (lx + dl.size.width < nowLabelX - 6.dp.toPx() || lx > nowLabelX + nl.size.width + 6.dp.toPx()) drawText(dl, Color(0x8CFFFFFF), Offset(lx, under))
        }
        // Now: a line across the track, named under it.
        drawLine(Color.White, Offset(nowX, mid - 8.dp.toPx()), Offset(nowX, mid + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        drawText(nl, Color.White, Offset(nowLabelX, under))
        // What each part is, above the track (hidden under the moment's label while it shows).
        val bubble = moving().coerceIn(0f, 1f)
        val partAlpha = 1f - bubble
        if (partAlpha > 0.01f) {
            if (timeline.hasSeen && seenWord != null) {
                val t = measurer.measure(seenWord, small)
                val cx = (x(0f) + nowX) / 2f
                drawText(t, Color(0xCC9CCBFF).copy(alpha = 0.8f * partAlpha), Offset((cx - t.size.width / 2f).coerceIn(0f, (w - t.size.width).coerceAtLeast(0f)), 0f))
            }
            // (Polish hunt, 16 December 2026, seen on the emulator) Only where there are two parts to tell apart: on a
            // bar that is all forecast (temperature, wind, dust, air) the card's line above already says "Forecast",
            // and the word said it a second time over the track.
            if (timeline.hasSeen && seenWord != null) {
                val fl = measurer.measure(forecastWord, small)
                val fx = if (rtl) nowX - 8.dp.toPx() - fl.size.width else nowX + 8.dp.toPx()
                drawText(fl, Color(0xB3FFFFFF).copy(alpha = 0.7f * partAlpha), Offset(fx.coerceIn(0f, (w - fl.size.width).coerceAtLeast(0f)), 0f))
            }
        }
        // The thumb.
        val r = (9f + 2f * bubble).dp.toPx()
        drawCircle(Color(0x59000000), r + 1.dp.toPx(), Offset(kx, mid + 1.dp.toPx()))
        drawCircle(Color.White, r, Offset(kx, mid))
        drawCircle(if (p < nowP + 0.5f && timeline.hasSeen && timeline.steps[timeline.between(p).nearest].seen) Color(0xFF2F7BEA) else Ink, 3.5.dp.toPx(), Offset(kx, mid))
        // The moment's label, riding above the thumb while it moves.
        if (bubble > 0.01f) {
            val text = measurer.measure(labelOf(timeline.between(p).nearest), bubbleStyle)
            val pw = text.size.width + 16.dp.toPx(); val ph = text.size.height + 6.dp.toPx()
            val left = (kx - pw / 2f).coerceIn(0f, (w - pw).coerceAtLeast(0f))
            val top = (mid - r - 6.dp.toPx() - ph).coerceAtLeast(0f)
            drawRoundRect(Color.White.copy(alpha = bubble), Offset(left, top), Size(pw, ph), CornerRadius(ph / 2f))
            drawText(text, Ink.copy(alpha = bubble), Offset(left + 8.dp.toPx(), top + 3.dp.toPx()))
        }
    }
}

/**
 * (Map round 17) Play, and pause. While Play gathers the pictures it will loop through (they are all on the phone before
 * it starts, so that it never waits for one), a thin ring fills slowly round the button, as many as are in.
 */
@Composable
internal fun PlayButton(desc: String, playing: Boolean, buffering: Float?, onClick: () -> Unit, rtl: Boolean) {
    val loadingWord = stringResource(R.string.wx_map_loading)
    val ring by androidx.compose.animation.core.animateFloatAsState(buffering ?: 0f, tween(400), label = "ring")
    Box(Modifier.size(48.dp).testTag(MapTags.PLAY).clip(CircleShape).background(Cream)
        .clickable(role = Role.Button, onClickLabel = desc, onClick = onClick)
        .semantics { contentDescription = desc; if (buffering != null) stateDescription = loadingWord }
        .drawWithContent {
            drawContent()
            if (buffering == null) return@drawWithContent
            val st = 2.5.dp.toPx(); val inset = 3.dp.toPx() + st / 2
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            drawArc(Ink.copy(alpha = 0.12f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(st))
            drawArc(Ink.copy(alpha = 0.45f), -90f, 360f * ring.coerceIn(0f, 1f), false, Offset(inset, inset), box, style = Stroke(st, cap = StrokeCap.Round))
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) { if (playing) drawPause(Ink) else drawPlay(Ink, rtl) }
    }
}

/** A layer's short name, for the picker. */
internal val MapLayer.short: Int get() = when (this) {
    MapLayer.RAIN -> R.string.wx_map_l_rain; MapLayer.TEMP -> R.string.wx_map_l_temp; MapLayer.WIND -> R.string.wx_map_l_wind
    MapLayer.CLOUDS -> R.string.wx_map_l_clouds; MapLayer.DUST -> R.string.wx_map_l_dust; MapLayer.AIR -> R.string.wx_map_l_air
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

/** What the clouds' key shows under each amount: the dark of a clear sky over the map. */
internal const val KEY_CLEAR = 0xFF1E2636.toInt()

/**
 * The key's colour at [v], opaque. Every layer's own colour at full strength, except the clouds': they are one white
 * whose amount is only its opacity, so at full strength their key was one flat white bar from 0 to 100 % (the owner's
 * previews, 15 December 2026). Theirs is laid over [KEY_CLEAR] as the map lays them over the land: clear dark, full white.
 */
internal fun keyColor(layer: MapLayer, v: Float): Int {
    val c = layer.color(v)
    if (layer != MapLayer.CLOUDS) return c or (0xFF shl 24)
    // (Cloud cover is drawn from 10 % up: below that the key shows the clear sky.)
    val a = (c ushr 24) / 255f
    return MapLayer.mix(KEY_CLEAR, c or (0xFF shl 24), a)
}

/** The layer's key: its colours along a thin bar, a few values under it, its unit after them. */
@Composable
internal fun Legend(layer: MapLayer, units: WxUnits) {
    val ticks = keyTicks(layer)
    val unit = when (layer) {
        MapLayer.RAIN -> stringResource(if (units.fahrenheit) R.string.wx_map_unit_inh else R.string.wx_map_unit_mmh)
        MapLayer.TEMP -> leftToRight(if (units.fahrenheit) "°F" else "°C")
        MapLayer.WIND -> stringResource(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
        MapLayer.CLOUDS -> units.f.percentSign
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
                    drawRect(Color(keyColor(layer, v)), Offset(size.width * k / n, 0f), Size(size.width / n + 1f, size.height))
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

/**
 * What the card says of the user's own place on [layer] at [t]; null while there is nothing to say. (Night hunt, 25 December
 * 2026) The place's own forecast ([own]), as the weather page gives it: the map's coarser [grid] said 24° at 2 PM where the page
 * says 23°. The grid where the forecast has nothing, and for the clouds: the map draws their whole cover, the page what is seen.
 */
internal fun valueAtHome(layer: MapLayer, own: com.noor.app.ui.weather.WeatherReading?, grid: WeatherGrid?, point: com.noor.prayer.GeoPoint, t: Long): Float? {
    val h = own?.fc?.hourly; val air = own?.fc?.air?.takeIf { a -> a.time.isNotEmpty() && t >= a.time[0] && t < a.time[a.time.size - 1] + 3600 }
    val said = if (h == null) Float.NaN else when (layer) {
        MapLayer.TEMP -> h.at(h.temperature, t)
        MapLayer.WIND -> h.at(h.wind, t)
        MapLayer.RAIN -> h.during(h.rain, t)
        MapLayer.DUST -> air?.let { it.at(it.dust, t) } ?: Float.NaN
        MapLayer.AIR -> air?.let { it.at(it.usAqi, t) } ?: Float.NaN
        MapLayer.CLOUDS -> Float.NaN
    }
    return if (!said.isNaN()) said else grid?.let { layer.value(it, point.latitude, point.longitude, it.hourIndex(t)) }
}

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
    Box(modifier.size(48.dp).then(if (light) Modifier.clip(CircleShape).background(Cream) else Modifier.mapGlass(CircleShape))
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

