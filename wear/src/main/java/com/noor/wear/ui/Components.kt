package com.noor.wear.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LocalContentColor
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeSource
import androidx.wear.compose.material3.TimeText
import com.noor.wear.R
import com.noor.wear.WearText
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** 0.25: the corner of every platter: a rounded rectangle, not a pill. */
internal val PlatterShape = RoundedCornerShape(18.dp)

/**
 * 0.25: something that can be pressed: it gives a little under the finger and springs back (no motion when the
 * watch's "Remove animations" is on: Compose follows the system's animation scale).
 */
internal fun Modifier.pressable(
    shape: Shape, color: Color, enabled: Boolean = true, role: Role = Role.Button, dimDisabled: Boolean = true, onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled || !dimDisabled) 1f else 0.5f }
        .clip(shape).background(color)
        .clickable(source, LocalIndication.current, enabled = enabled, role = role, onClick = onClick)
}

/**
 * The time, written by the app itself straight on the page (no capsule behind it), in the digits and the 12/24-hour
 * clock chosen for Minhad. The system's own time text is never used (`NoorScaffold`), so a page shows the time only
 * where it asks for it: lists show it until they leave their top; the compass never does.
 */
@Composable
internal fun WatchClock(visible: Boolean = true, modifier: Modifier = Modifier) {
    val t = LocalWearText.current
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(160), label = "clock")
    if (alpha > 0.01f) {
        TimeText(modifier.graphicsLayer { this.alpha = alpha }, backgroundColor = Color.Transparent, timeSource = remember(t) { ClockSource(t) })
    }
}

private class ClockSource(private val t: WearText) : TimeSource {
    @Composable
    override fun currentTime(): String {
        val now by ticking(60_000L) { System.currentTimeMillis() }
        return t.timeShort(Instant.ofEpochMilli(now), ZoneId.systemDefault())
    }
}

/**
 * 0.33: a value read from the clock at every [periodMs] boundary of the clock (a second, a minute), while the screen is
 * shown, and read again at once each time it is shown again. Until 0.32 each screen's clock ran its own loop on the
 * system's uptime, which stops while the watch sleeps: after the screen had been off, the watch app came back with the
 * time it went to sleep at, and the clock at its top kept it for up to a minute; and the loops went on waking the app
 * every second while it was not shown.
 */
@Composable
internal fun <T> ticking(periodMs: Long, key: Any? = null, read: () -> T): State<T> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(read(), lifecycle, key) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { value = read(); delay(periodMs - System.currentTimeMillis() % periodMs) }
        }
    }
}

/**
 * Whether a list is where it starts: nothing above to scroll back to, or (a list whose first item starts in the middle
 * of the screen and may fill it) that item still in the middle.
 */
@Composable
internal fun ScalingLazyListState.atTop(): Boolean {
    val slack = with(LocalDensity.current) { 8.dp.toPx() }
    val top by remember(this) { derivedStateOf { !canScrollBackward || (centerItemIndex == 0 && kotlin.math.abs(centerItemScrollOffset) < slack) } }
    return top
}

/** A page with a list: the list, and the time over it until the list leaves its top. */
@Composable
internal fun PageScaffold(list: ScalingLazyListState, content: @Composable BoxScope.() -> Unit) {
    ScreenScaffold(scrollState = list) { _ ->
        Box(Modifier.fillMaxSize()) {
            content()
            WatchClock(visible = list.atTop())
        }
    }
}

/**
 * The list every page is made of. It starts with its title a fifth of the way down the screen, has room below its
 * last item for that item to rise to the middle of the round screen (so a closing line can always be read), and
 * does not shrink or dim rows near the edges. With [centerFirst] the first item starts in the middle (a first
 * screenful composed as one piece).
 */
@Composable
internal fun NoorList(list: ScalingLazyListState, centerFirst: Boolean = false, content: ScalingLazyListScope.() -> Unit) {
    val h = Screen.height()
    ScalingLazyColumn(
        state = list, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = if (centerFirst) 0.dp else (h * 0.20f - 18.dp).coerceAtLeast(24.dp), bottom = if (centerFirst) 0.dp else h * 0.30f),
        autoCentering = if (centerFirst) AutoCenteringParams(itemIndex = 0) else null,
        scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = 1f, edgeAlpha = 1f),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Top),
        content = content,
    )
}

/** A round sign: the icon on a disc of its colour, as beside every settings row and on the home screen's tools. */
@Composable
internal fun RoundSign(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Box(modifier.size(size).background(tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(size * 0.58f), tint = if (tint.luminance() > 0.42f) OnGold else Color.White)
    }
}

/**
 * A row on a platter: a round sign (or [leading]), the label, and a line that says its state. 0.25 replaced the stock
 * navy pill with this (the name is kept: every list in the app is made of it).
 */
@Composable
internal fun NoorChip(
    label: String,
    @DrawableRes icon: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    enabled: Boolean = true,
    iconTint: Color = Tint.Gold,
    labelLines: Int = 3,
    secondaryLines: Int = 3,
    secondaryColor: Color = Quiet,
    container: Color = Platter,
    /** The page's main action: the row in gold. */
    prominent: Boolean = false,
    /** Not pressable now, but not greyed either (a main action that is busy). */
    busy: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val signed = icon != null || leading != null
    Row(
        modifier.fillMaxWidth().pressable(PlatterShape, if (prominent) Gold else container, enabled && !busy, dimDisabled = !busy, onClick = onClick)
            .defaultMinSize(minHeight = 52.dp).padding(start = if (signed) 10.dp else 16.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leading != null) leading() else if (icon != null) RoundSign(icon, if (prominent) OnGold else iconTint)
        Column(Modifier.weight(1f)) {
            RowText(label, Type.label, if (prominent) OnGold else Ink, labelLines)
            if (secondary != null) RowText(secondary, Type.detail, if (prominent) OnGold.copy(alpha = 0.82f) else secondaryColor, secondaryLines)
        }
        trailing?.invoke()
    }
}

/**
 * Large figures (a countdown, a count, a bearing, a date), always left to right, in a box as tall as the figures
 * themselves: Plex Arabic's own line is 1.6 times its size (room for Arabic's marks), which would push everything
 * around a large number far from it. With [softColons] the colons are quieter: in Arabic-Indic digits a
 * zero is a dot, and "٢٣:٠٠" otherwise reads as two figures and a row of points.
 */
@Composable
internal fun Numeral(
    text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = Ink, weight: FontWeight = FontWeight.SemiBold, softColons: Boolean = false,
    onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {},
) {
    val box = with(LocalDensity.current) { (size * 0.94f).toDp() }
    val shown = numeralText(text, color, softColons)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // (With soft colons, laid out across the whole width and centred: the line is then given all the room there is,
        // never just the width it was measured at, so no figure can fall to a second line that one line does not show.)
        Text(shown, modifier.height(box).wrapContentHeight(Alignment.CenterVertically, unbounded = true).let { if (softColons) it.fillMaxWidth() else it },
            style = Type.numeral(text, size, weight), color = color, maxLines = 1, softWrap = false, onTextLayout = onTextLayout,
            textAlign = if (softColons) TextAlign.Center else null)
    }
}

/**
 * A [Numeral]'s text: with [softColons], each colon fainter. (0.32: by its colour alone. The colons were also drawn
 * lighter and closer, in a weight and a letter spacing of their own; on the watch Android then measured the line
 * narrower than it draws it, and with one line the last figure went to a second line that is not shown: in
 * Arabic-Indic digits the home screen's countdown read "١٠:٣١:٥" for "١٠:٣١:٥١", seen on a Wear OS 6 emulator.)
 */
internal fun numeralText(text: String, color: Color, softColons: Boolean): AnnotatedString =
    if (softColons && ':' in text) buildAnnotatedString {
        for (ch in text) {
            if (ch == ':') withStyle(SpanStyle(color = color.copy(alpha = 0.55f))) { append(ch) } else append(ch)
        }
    } else AnnotatedString(text)

/** The one action a page is for: gold, full width. */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().pressable(RoundedCornerShape(50), Gold, enabled, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.padding(end = 8.dp).size(18.dp), tint = OnGold)
        Text(text, style = Type.label, color = OnGold, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** A switch on a platter; green when on. */
@Composable
internal fun NoorSwitch(
    checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null, iconTint: Color = Tint.Gold, secondary: String? = null,
) {
    SwitchButton(
        checked = checked, onCheckedChange = onCheckedChange, modifier = modifier.fillMaxWidth(), shape = PlatterShape,
        colors = SwitchButtonDefaults.switchButtonColors(
            checkedContainerColor = Platter, uncheckedContainerColor = Platter,
            checkedContentColor = Ink, uncheckedContentColor = Ink,
            checkedSecondaryContentColor = Quiet, uncheckedSecondaryContentColor = Quiet,
            checkedThumbColor = Color.White, uncheckedThumbColor = Color(0xFFD0D0D6),
            checkedTrackColor = Success, uncheckedTrackColor = Color(0xFF3A3A40),
            checkedTrackBorderColor = Success, uncheckedTrackBorderColor = Color(0xFF3A3A40),
            checkedThumbIconColor = Success,
        ),
        icon = icon?.let { res -> { RoundSign(res, iconTint, size = 28.dp) } },
        secondaryLabel = secondary?.let { s -> { RowText(s, Type.detail, LocalContentColor.current, 3) } },
        label = { RowText(label, Type.label, LocalContentColor.current, 3) },
    )
}

/**
 * 0.37: the largest style, [style] or as much smaller as it takes, in which [text] stands whole in [width] by [height] on
 * at most [lines] lines: no word cut, no dots, no break inside a word. Not under [least]; null when even that is too large.
 */
@Composable
internal fun rememberWhole(text: String, style: TextStyle, width: Dp, height: Dp, lines: Int, least: Dp = 11.dp): TextStyle? {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, style, width, height, lines, density) {
        with(density) {
            val own = style.fontSize.toPx(); val step = 0.25f.dp.toPx()
            generateSequence(own) { it - step }.takeWhile { it == own || it >= least.toPx() }.map { px ->
                style.copy(fontSize = px.toSp(), lineHeight = (style.lineHeight.toPx() * px / own).toSp())
            }.firstOrNull { s ->
                val r = measurer.measure(text, s, softWrap = lines > 1, constraints = Constraints(maxWidth = if (lines > 1) width.roundToPx() else Constraints.Infinity))
                r.lineCount <= lines && r.size.width <= width.roundToPx() && r.size.height <= height.roundToPx() &&
                    (0 until r.lineCount - 1).all { i -> text[r.getLineEnd(i) - 1].let { it.isWhitespace() || it == '-' } }
            }
        }
    }
}

/** [text] whole in its place ([rememberWhole]). */
@Composable
internal fun WholeText(text: String, style: TextStyle, color: Color, width: Dp, height: Dp, lines: Int, modifier: Modifier = Modifier, least: Dp = 11.dp) {
    val whole = rememberWhole(text, style, width, height, lines, least)
    // (Wider than the column it stands in, where the round screen has the room at its height.)
    Text(text, modifier.wrapContentWidth(unbounded = true).widthIn(max = width), style = whole ?: style.copy(fontSize = with(LocalDensity.current) { least.toSp() }), color = color,
        textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/**
 * 0.37: words in a row or a title, whole: where one word is longer than the line, or the lines are not enough, the type steps
 * down (not under 11 dp) until none is broken in its middle or cut. What fits keeps its size. (German "Fest des Fastenbrechens"
 * broke before its last letter, Russian's "Синхронизировать" and "местоположение" likewise.)
 */
@Composable
internal fun RowText(text: String, style: TextStyle, color: Color, maxLines: Int, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    val least = with(LocalDensity.current) { 11.dp.toPx() / style.fontSize.toPx() }
    Text(text, modifier.drawWithContent { if (ready) drawContent() }, color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
        onTextLayout = { r ->
            val broken = (0 until r.lineCount - 1).any { i -> r.getLineEnd(i).let { it > 0 && !text[it - 1].isWhitespace() && text[it - 1] !in "-\u00AD\u200B\u2010/–" } }
            if ((broken || r.hasVisualOverflow) && scale - 0.05f >= least) scale -= 0.05f else ready = true
        })
}

/** The page's title: white and confident, a fifth of the way down the screen, 8 dp over the first row. */
@Composable
internal fun Header(text: String, modifier: Modifier = Modifier) {
    RowText(text, Type.title.copy(hyphens = androidx.compose.ui.text.style.Hyphens.Auto), Ink, 3, modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 4.dp), TextAlign.Center)
}

/** A quiet label over a group of rows. */
@Composable
internal fun Caption(text: String, t: WearText, modifier: Modifier = Modifier, color: Color = Quiet) {
    Text(t.caps(text), modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        style = t.captionStyle(), color = color, textAlign = TextAlign.Center, maxLines = 2)
}

/**
 * A closing line of a page. Never wider than three fifths of the screen: at the end of a list it stands where the
 * round screen narrows.
 */
@Composable
internal fun Footnote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, Modifier.widthIn(max = Screen.width() * 0.6f), style = Type.note.copy(hyphens = androidx.compose.ui.text.style.Hyphens.Auto), color = Quiet, textAlign = TextAlign.Center)
    }
}

/**
 * The ring round the edge of the screen: how far through something we are (the interval to the next prayer, a
 * phrase of the tasbih), with a gap at the top for the clock and a bright head where it has got to.
 * Plain colours only (a gradient brush on a stroke has killed an emulator's graphics before).
 */
@Composable
internal fun Ring(
    progress: Float, modifier: Modifier = Modifier, color: Color = Gold, track: Color = Color.White.copy(alpha = 0.14f),
    stroke: Dp = 5.dp, gapDeg: Float = 60f, animate: Boolean = true,
) {
    val target = progress.coerceIn(0f, 1f)
    val shown by animateFloatAsState(target, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "ring")
    val p = if (animate) shown else target
    Canvas(modifier) { ring(p, 0f, color, track, stroke.toPx(), gapDeg) }
}

/** The ring's track, its gold from [from] to [to] (parts of the way round), and the white point at its head. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.ring(to: Float, from: Float, color: Color, track: Color, w: Float, gapDeg: Float) {
    val d = size.minDimension - w
    val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
    val start = -90f + gapDeg / 2f
    val sweep = 360f - gapDeg
    drawArc(track, start, sweep, false, topLeft, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
    if (to - from > 0.001f) {
        drawArc(color, start + sweep * from, sweep * (to - from), false, topLeft, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        val a = Math.toRadians((start + sweep * to).toDouble())
        val head = Offset(size.width / 2f + (d / 2f * cos(a)).toFloat(), size.height / 2f + (d / 2f * sin(a)).toFloat())
        drawCircle(Color.White, w * 0.27f, head)
    }
}

/** "Today", "Tomorrow", "in 12 days" (with Arabic's plural forms). */
@Composable
internal fun daysUntilText(days: Long, t: WearText): String = when {
    days <= 0L -> stringResource(R.string.today)
    days == 1L -> stringResource(R.string.tomorrow)
    else -> pluralStringResource(R.plurals.in_days, days.coerceAtMost(9999).toInt(), t.digits(days.toString()))
}
