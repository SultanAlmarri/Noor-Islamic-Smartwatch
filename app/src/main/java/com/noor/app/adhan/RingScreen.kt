package com.noor.app.adhan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.R
import com.noor.app.ui.adhan.ClockText
import com.noor.app.ui.adhan.FactsLine
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.prayerIcon
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.withTick
import com.noor.app.ui.theme.Kufi
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.prayer.Prayer
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the ringing screen is in its life. */
internal enum class RingPhase {
    /** The sound is playing. */
    RINGING,
    /** The sound played to its end: what it was stays, with one way out (Done). */
    ENDED,
    /** Snooze was pressed: until when is said for a moment, then the screen leaves. */
    SNOOZED,
    /** The screen is leaving (Stop, Hide, Done, or what sounded was stopped elsewhere): everything dissolves. */
    LEAVING,
}

/** Everything the ringing screen says that does not change by the second. */
@Immutable
internal data class RingUi(
    /** One of the user's alarms (an alarm clock stands over it), not a prayer's alert. */
    val alarm: Boolean,
    /** The prayer whose alert it is: its sign stands over its name. */
    val prayer: Prayer?,
    /** The largest words: the prayer's name ("Fajr"), or the alarm's ("25 minutes before Fajr"). */
    val title: String,
    /** What a screen reader says for [title]: the alert's own sentence ("Time for Fajr"). */
    val spoken: String,
    /** The quiet line under the clock: the place; an alarm's prayer and its time. */
    val facts: List<String>,
    /** The recording's name ("Makkah"), when it has one. */
    val sound: String?,
    /** An alarm's Snooze as the alert wrote it ("Snooze 10 min"); null for none. */
    val snoozeLabel: String?,
    val sky: RingSky,
)

/** What the controls stand on and are drawn in. */
internal object RingInk {
    val Night = Color(0xFF070D18)
    val Knob = Color(0xFFFFFFFF)
    val KnobSign = Color(0xFF141824)
    val Track = Color(0x1FFFFFFF)
    val TrackEdge = Color(0x38FFFFFF)
    val Label = Color(0xD9FFFFFF)
    val Quiet = Color(0xC7FFFFFF)
    val GoldTop = Color(0xFFF8DCA2)
    val GoldFoot = Color(0xFFE3C27E)
    val OnGold = Color(0xFF1C1407)
}

/** For tests: how many times the page's own body has been composed (it must not be once a frame, nor once a second). */
internal object RingDebug {
    var pageCompositions = 0
    /** How many times the picture's clock has moved on (it must stand still while the screen is out of sight). */
    var ticks = 0
}

/**
 * The ringing screen (0.33; docs/RING_033_NOTES.md): the Earth's edge under the sky of the moment ([RingSky]); what
 * sounds and the time over it; and on the Earth, in the thumb's reach, what the hand can do. One of the user's alarms:
 * Snooze is the large, forgiving target (touched by mistake it rings again), Stop is slid, so that a pocket or a hand
 * half asleep cannot silence a wake-up for Fajr. The Adhan: left alone it plays to its end; Stop is slid; "Hide and
 * keep playing" puts the screen away. A screen reader gets plain buttons for all of them.
 *
 * Nothing here is composed again as time passes but the few words that change ([clock], [remaining]); what moves
 * ([progress], [level], the breathing) is read while drawing only.
 *
 * @param clock the time now and its AM or PM (null: left out).
 * @param progress how far the sound has come, 0..1; below 0 when that cannot be said (an alarm rings over and over).
 * @param remaining the time the sound has left ("2:41"), or null.
 * @param level the sound's loudness against what it rises to, 0..1 ("Start softly"): the light rises with it.
 */
@Composable
internal fun RingScreen(
    ui: RingUi, phase: RingPhase, clock: () -> Pair<String, String?>?,
    onStop: () -> Unit, onSnooze: () -> Unit, onHide: () -> Unit, onDone: () -> Unit,
    modifier: Modifier = Modifier,
    progress: () -> Float = { -1f }, remaining: () -> String? = { null }, level: () -> Float = { 1f },
    snoozedUntil: String? = null,
) {
    SideEffect { RingDebug.pageCompositions++ }
    val motion = LocalAmbientMotion.current
    // The seconds the picture has been alive (below 0: still). At most thirty times a second, and only while the
    // screen is in sight: with the screen off nothing here runs.
    val time = remember { mutableFloatStateOf(-1f) }
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    val leave by animateFloatAsState(if (phase == RingPhase.LEAVING) 1f else 0f, tween(if (motion) 240 else 0), label = "leave")
    val ringing by animateFloatAsState(if (phase == RingPhase.RINGING) 1f else 0f, tween(if (motion) 420 else 0), label = "ringing")
    if (motion) {
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 1f, stiffness = 26f)) }
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var first = -1L; var last = 0L
                while (true) withFrameNanos { t ->
                    if (first < 0) first = t
                    if (t - last >= 32_000_000L) { last = t; time.floatValue = (t - first) / 1e9f; RingDebug.ticks++ }
                }
            }
        }
    }
    val limb = remember { mutableFloatStateOf(0f) }
    val sky = ui.sky
    val alarm = ui.alarm
    // (Each part comes in after the one before it, a twelfth of the way apart: the sky, the words, the controls.)
    fun entered(i: Int): Float = ((enter.value - i * 0.085f) / (1f - 6 * 0.085f)).coerceIn(0f, 1f)

    BoxWithConstraints(modifier.fillMaxSize().background(RingInk.Night).semantics { paneTitle = ui.spoken }) {
        val wide = maxWidth > maxHeight && maxHeight < 520.dp
        val short = maxHeight < 620.dp
        val rise = with(LocalDensity.current) { 14.dp.toPx() }
        fun Modifier.arrives(i: Int) = graphicsLayer { val e = entered(i); alpha = e * (1f - leave); translationY = (1f - e) * rise }

        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = entered(0) }) { drawRingSky(sky, limb.floatValue) }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            val t = time.floatValue
            // The light breathes with the sound: slowly for the Adhan, in an alarm's own beat for an alarm; still once it has ended.
            val breath = when {
                t < 0f -> 1f
                alarm -> 0.70f + 0.30f * sin(PI.toFloat() * t / 1.3f).let { it * it }
                else -> 0.86f + 0.14f * sin(2f * PI.toFloat() * t / 4.8f)
            }
            val alive = 0.80f + (breath - 0.80f) * ringing
            alpha = entered(0) * (0.40f + 0.60f * level().coerceIn(0f, 1f)) * alive * (1f - 0.45f * leave)
            transformOrigin = TransformOrigin(0.5f, if (size.height > 0f) limb.floatValue / size.height else 1f)
            val k = 0.90f + 0.10f * alive
            scaleX = k; scaleY = k
        }) { drawRingGlow(sky, limb.floatValue) }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = entered(0) }) { drawRingEarth(sky, limb.floatValue) }
        if (!alarm) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = entered(3) * (1f - leave) }) { drawRingArc(progress(), limb.floatValue) }

        Layout(
            content = {
                Words(ui, clock, wide, short, Modifier.testTag("ring_words").windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) { arrives(it) }
                Box(Modifier.testTag("ring_foot").windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (short) 14.dp else 22.dp).widthIn(max = if (wide) 640.dp else 440.dp).arrives(4)) {
                    Controls(ui, phase, wide, time, remaining, onStop, onSnooze, onHide, onDone, snoozedUntil)
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val foot = measurables[1].measure(loose)
            val limbY = constraints.maxHeight - foot.height
            val words = measurables[0].measure(loose.copy(maxHeight = limbY.coerceAtLeast(0)))
            // The words stand a little above the middle of the sky (0.38 of the room), and never so low that they
            // reach the light over the edge ([RingSky.TEXT_FLOOR], where their contrast is measured to).
            val y = ((limbY - words.height) * 0.38f).coerceAtMost(limbY * RingSky.TEXT_FLOOR - words.height).coerceAtLeast(0f).roundToInt()
            limb.floatValue = limbY.toFloat()
            layout(constraints.maxWidth, constraints.maxHeight) {
                words.place((constraints.maxWidth - words.width) / 2, y)
                foot.place((constraints.maxWidth - foot.width) / 2, limbY)
            }
        }
    }
}

/** The sign, what sounds, the time and the quiet line: in a column on an upright phone, side by side on one lying down. */
@Composable
private fun Words(ui: RingUi, clock: () -> Pair<String, String?>?, wide: Boolean, short: Boolean, modifier: Modifier, arrives: Modifier.(Int) -> Modifier) {
    val arabic = isArabicUi()
    val hero = !ui.alarm
    val sign: @Composable (Dp) -> Unit = { side ->
        if (ui.alarm) Icon(Icons.Rounded.Alarm, null, tint = Sky.GoldOnSky, modifier = Modifier.size(side))
        else Icon(painterResource(ui.prayer?.let { prayerIcon(it) } ?: R.drawable.ic_notification), null, tint = Sky.GoldOnSky, modifier = Modifier.size(side))
    }
    val title: @Composable (TextAlign) -> Unit = { align ->
        // The prayer's name is the page's largest word (Kufi in Arabic, as on the home screen); an alarm's name is a sentence.
        val g = limitedGrowth(1.3f)
        val style = when {
            hero && arabic -> MaterialTheme.typography.headlineLarge.copy(fontFamily = Kufi, fontWeight = FontWeight.Normal, fontSize = (if (wide || short) 36 else 44).sp * g, lineHeight = (if (wide || short) 50 else 60).sp * g)
            hero -> MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = (if (wide || short) 32 else 40).sp * g, lineHeight = (if (wide || short) 38 else 46).sp * g, letterSpacing = (-0.4).sp)
            else -> MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp * g, lineHeight = (if (arabic) 32 else 28).sp * g)
        }
        Text(ui.title, style = style, color = Sky.OnSky, textAlign = align, maxLines = if (hero) 1 else 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading(); contentDescription = ui.spoken })
    }
    val time: @Composable () -> Unit = {
        val size = if (wide) 60 else if (short) 64 else 80
        clock()?.let {
            ClockText(it, MaterialTheme.typography.displayLarge.merge(Tabular).copy(fontSize = size.sp * limitedGrowth(1f), lineHeight = (size * 1.08f).sp * limitedGrowth(1f), fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
                Sky.OnSky, markerStyle = MaterialTheme.typography.titleLarge.copy(fontSize = (size * 0.3f).sp * limitedGrowth(1f), fontWeight = FontWeight.Medium), markerColor = Sky.OnSkySecondary)
        }
    }
    val facts: @Composable (Boolean) -> Unit = { center ->
        val g = limitedGrowth(1.4f)
        if (ui.facts.isNotEmpty()) FactsLine(ui.facts, MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp * g, lineHeight = (if (arabic) 28 else 24).sp * g), Sky.OnSkySecondary, center = center)
    }
    if (wide) Row(modifier.padding(horizontal = 32.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.arrives(2)) { time() }
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Row(Modifier.arrives(1), verticalAlignment = Alignment.CenterVertically) { sign(24.dp); Spacer(Modifier.width(10.dp)); title(TextAlign.Start) }
            Box(Modifier.arrives(3)) { facts(false) }
        }
    } else Column(modifier.padding(horizontal = 28.dp).padding(top = if (short) 4.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!short) { Box(Modifier.arrives(1)) { sign(30.dp) }; Spacer(Modifier.height(10.dp)) }
        Box(Modifier.arrives(1)) { title(TextAlign.Center) }
        Box(Modifier.arrives(2)) { time() }
        Box(Modifier.arrives(3).padding(top = 2.dp)) { facts(true) }
    }
}

/**
 * What stands on the Earth: the sound's own line, then what the hand can do. The ringing controls always take their
 * room, so the Earth's edge keeps its place when they give way to Done or to "Snoozed until".
 */
@Composable
private fun Controls(
    ui: RingUi, phase: RingPhase, wide: Boolean, time: androidx.compose.runtime.FloatState, remaining: () -> String?,
    onStop: () -> Unit, onSnooze: () -> Unit, onHide: () -> Unit, onDone: () -> Unit, snoozedUntil: String?,
) {
    val motion = LocalAmbientMotion.current
    val ringing = phase == RingPhase.RINGING || phase == RingPhase.LEAVING
    val shown by animateFloatAsState(if (ringing) 1f else 0f, tween(if (motion) 260 else 0), label = "controls")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SoundLine(ui, phase, time, remaining)
        Spacer(Modifier.height(10.dp))
        Box(contentAlignment = Alignment.Center) {
            // (Out of sight they are out of reach too: not touched, not read out.)
            val live = phase == RingPhase.RINGING
            val ringers = Modifier.graphicsLayer { alpha = shown }.then(if (live) Modifier else Modifier.clearAndSetSemantics { })
            val snooze: (@Composable (Modifier) -> Unit)? = ui.snoozeLabel?.let { label -> { m -> SnoozeButton(label, onSnooze, live, m) } }
            val stop: @Composable (Modifier) -> Unit = { m ->
                SlideToStop(stringResource(R.string.ring_slide_stop), stringResource(R.string.adhan_screen_stop), onStop, m, enabled = live, time = { time.floatValue })
            }
            if (wide) Column(ringers, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    snooze?.let { it(Modifier.weight(1f)); Spacer(Modifier.width(16.dp)) }
                    stop(if (snooze != null) Modifier.weight(1f) else Modifier.widthIn(max = 420.dp))
                }
                if (!ui.alarm) HideButton(onHide, live)
            } else Column(ringers, horizontalAlignment = Alignment.CenterHorizontally) {
                snooze?.let { it(Modifier.fillMaxWidth()); Spacer(Modifier.height(16.dp)) }
                stop(Modifier.fillMaxWidth())
                if (!ui.alarm) { Spacer(Modifier.height(4.dp)); HideButton(onHide, live) } else Spacer(Modifier.height(10.dp))
            }
            if (phase == RingPhase.ENDED) GlassButton(stringResource(R.string.done), onDone, Modifier.fillMaxWidth().widthIn(max = 420.dp).graphicsLayer { alpha = 1f - shown })
            if (phase == RingPhase.SNOOZED && snoozedUntil != null) Text(snoozedUntil,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp * limitedGrowth(1.3f)), color = Sky.OnSky, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = 1f - shown })
        }
    }
}

/** "Makkah · −2:41" with three small bars that move while it sounds: that something plays, what, and for how much longer. */
@Composable
private fun SoundLine(ui: RingUi, phase: RingPhase, time: androidx.compose.runtime.FloatState, remaining: () -> String?) {
    val g = limitedGrowth(1.3f)
    val style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp * g, lineHeight = 22.sp * g).merge(Tabular)
    val playing = phase == RingPhase.RINGING
    Row(Modifier.heightIn(min = 30.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (ui.alarm || (ui.sound == null && !playing)) return@Row
        if (playing) {
            Canvas(Modifier.size(width = 14.dp, height = 14.dp).clearAndSetSemantics { }) {
                val t = time.floatValue
                val w = 2.5.dp.toPx(); val gap = (size.width - 3 * w) / 2f
                for (i in 0 until 3) {
                    // (Still, the bars stand at three heights; alive, each rises and falls in its own time.)
                    val h = if (t < 0f) (if (i == 0) 0.55f else if (i == 1) 1f else 0.7f)
                        else 0.35f + 0.65f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (t / (if (i == 0) 0.9f else if (i == 1) 0.62f else 0.78f) + i * 0.3f)))
                    drawRoundRect(Sky.GoldOnSky, Offset(i * (w + gap), size.height * (1f - h)), Size(w, size.height * h), CornerRadius(w / 2f))
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        ui.sound?.let { Text(it, style = style, color = RingInk.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
        if (playing) Remaining(remaining, style, ui.sound != null)
    }
}

/** The time left, the one thing that changes by the second: composed again alone. */
@Composable
private fun Remaining(remaining: () -> String?, style: TextStyle, afterName: Boolean) {
    val left = remaining() ?: return
    val spoken = stringResource(R.string.ring_left, left)
    if (afterName) Text(" · ", style = style, color = RingInk.Quiet, modifier = Modifier.clearAndSetSemantics { })
    // (A true minus sign, as the app's countdowns have, and left to right whatever the language.)
    Text("⁦−$left⁩", style = style, color = RingInk.Quiet, maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = spoken })
}

/** An alarm's Snooze: the large target, in the app's gold. */
@Composable
private fun SnoozeButton(label: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(modifier.heightIn(min = 64.dp).pressScale(source).clip(CircleShape)
        .background(Brush.verticalGradient(listOf(RingInk.GoldTop, RingInk.GoldFoot)))
        .clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = enabled, role = Role.Button, onClick = withTick(onClick))
        .padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp * limitedGrowth(1.3f)), color = RingInk.OnGold, maxLines = 1, softWrap = false)
    }
}

/** A pane of glass with a word on it (Done). */
@Composable
private fun GlassButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(modifier.heightIn(min = 60.dp).pressScale(source).clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
        .clickable(source, androidx.compose.material3.ripple(color = Color.White), role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp * limitedGrowth(1.3f)), color = Sky.OnSky, maxLines = 1, softWrap = false)
    }
}

/** "Hide and keep playing": the Adhan's quiet way out. */
@Composable
private fun HideButton(onClick: () -> Unit, enabled: Boolean) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.adhan_screen_close), style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp * limitedGrowth(1.3f)), color = RingInk.Quiet, textAlign = TextAlign.Center)
    }
}

/**
 * Stop, slid: a white knob drawn along a track of glass to its far end, as an iPhone that is locked is answered or
 * switched off. A touch that is not meant (a pocket, a hand feeling for the phone in the dark) cannot do it; a touch on
 * the track makes the knob start and come back, which shows what to do. Let go before [COMMIT] of the way and it
 * springs back. The knob starts at the side the language reads from. A screen reader, a switch or a keyboard get a
 * plain button named [action] ("Stop").
 *
 * @param time the seconds the page has been alive, for the light that runs through [label] (below 0: none).
 */
@Composable
internal fun SlideToStop(label: String, action: String, onStop: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, time: () -> Float = { -1f }) {
    val motion = LocalAmbientMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val knob = 56.dp; val pad = 4.dp
    var width by remember { mutableIntStateOf(0) }
    val offset = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val stop by rememberUpdatedState(onStop)
    // (Read where it is used, so a touch handler set up once always has the track's present length.)
    val reach = with(density) { (knob + pad * 2).toPx() }
    fun travel(): Float = (width - reach).coerceAtLeast(1f)
    fun commit() { if (!done && enabled) { done = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress); stop() } }
    fun nudge() {
        if (done || !enabled) return
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        if (motion) scope.launch { offset.animateTo(travel() * 0.16f, spring(dampingRatio = 0.9f, stiffness = 900f)); offset.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 320f)) }
    }
    val drag = rememberDraggableState { d -> if (!done) scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, travel())) } }
    Box(
        modifier.height(knob + pad * 2).onSizeChanged { width = it.width }
            .clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
            .drawBehind {
                // What the knob has passed over fills with light.
                val x = offset.value + reach
                val a = (offset.value / travel()).coerceIn(0f, 1f)
                if (a > 0f) drawRoundRect(Color.White.copy(alpha = 0.10f + 0.16f * a), if (rtl) Offset(size.width - x, 0f) else Offset.Zero, Size(x, size.height), CornerRadius(size.height / 2f))
            }
            // (A touch, not a click: the click a screen reader makes is the one below, and stops.)
            .pointerInput(enabled) { if (enabled) detectTapGestures { nudge() } }
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = action; onClick(action) { commit(); true } }
            .testTag("slide_to_stop"),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp * limitedGrowth(1.3f)), color = RingInk.Label, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.Center).padding(start = knob + pad + 8.dp, end = 20.dp).clearAndSetSemantics { }
                .graphicsLayer { alpha = (1f - 2.6f * offset.value / travel()).coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // A light runs through the words, towards where the knob is to go, once every few seconds.
                    val t = time()
                    if (t >= 0f) {
                        val f = (t % 3.4f) / 1.5f
                        if (f <= 1f) {
                            val band = size.width * 0.5f
                            val along = -band + (size.width + 2f * band) * f
                            val x = if (rtl) size.width - along else along
                            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent, startX = x - band, endX = x + band), blendMode = BlendMode.SrcAtop)
                        }
                    }
                })
        Box(
            Modifier.align(Alignment.CenterStart).padding(pad).offset { IntOffset(offset.value.roundToInt(), 0) }.size(knob)
                .draggable(drag, Orientation.Horizontal, enabled = enabled && !done, reverseDirection = rtl,
                    onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick) },
                    onDragStopped = { v ->
                        // (The speed comes turned as the drag is: along the knob's way in either language.)
                        if (offset.value >= travel() * COMMIT || (v > with(density) { 1400.dp.toPx() } && offset.value > travel() * 0.3f)) {
                            if (motion) offset.animateTo(travel(), spring(dampingRatio = 1f, stiffness = 700f)) else offset.snapTo(travel())
                            commit()
                        } else if (motion) offset.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 360f)) else offset.snapTo(0f)
                    })
                .clip(CircleShape).background(RingInk.Knob).clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            // The sign for stopping a sound: a square with soft corners.
            Canvas(Modifier.size(18.dp)) { drawRoundRect(RingInk.KnobSign, cornerRadius = CornerRadius(4.5.dp.toPx())) }
        }
    }
}

/** How far along its track the knob must be let go for Stop to be meant. */
internal const val COMMIT = 0.68f
