package com.noor.app.adhan

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.R
import com.noor.app.ui.adhan.ClockText
import com.noor.app.ui.adhan.FactsLine
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.prayerIcon
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.withTick
import com.noor.app.ui.theme.Kufi
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.prayer.Prayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/** Where the ringing screen is in its life. */
internal enum class RingPhase {
    /** The sound is playing. */
    RINGING,
    /** The sound played to its end: what it was stays, with one way out (Done). */
    ENDED,
    /**
     * Snooze was pressed: the time it rings again is the large time, under "Snoozed until"; Stop stays where it was, in
     * glass now, as "Stop alarm", and stops the alarm altogether (the snooze is cancelled). The screen no longer holds
     * the phone awake.
     */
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
    /** What sounds is known to be an Adhan (one of the library's voices): "Makkah Adhan", "Adhan finished". */
    val adhan: Boolean = false,
)

/**
 * The sizes of the words over the sky (sp at the phone's usual text size). The prayer's name, or an alarm's, leads;
 * the time follows it. Kept in one place so the concepts' renders can set other sizes beside the chosen ones.
 */
@Immutable
internal data class RingType(
    /** A prayer's name (English, Arabic in Kufi), and the time under it. */
    val name: Float, val nameAr: Float, val clock: Float,
    /** An alarm's name (a sentence), and the time under it. */
    val label: Float, val alarmClock: Float,
) {
    companion object {
        val Chosen = RingType(name = 60f, nameAr = 56f, clock = 44f, label = 32f, alarmClock = 64f)
    }
}

/**
 * (0.35) How the ringing controls are drawn: the chosen way and the concepts it was chosen from (their renders:
 * `RingControls035DesignTest`, docs/ALERTS.md). Each has Stop at the foot, large, one tap, and Snooze apart from it.
 * GOLD: Stop a full-width gold button, Snooze a narrower pane of glass above it. GLOW (chosen): the same, and Stop is
 * the light over the Earth's edge gathered into a bar of gold, its halo breathing with the sound. ORB: Stop the light
 * of the moment as a round sun on the edge. PAIR: Snooze and Stop side by side, of one size.
 */
internal enum class RingControls { GOLD, GLOW, ORB, PAIR;
    companion object { val Chosen = GLOW }
}

/** What the controls stand on and are drawn in. */
internal object RingInk {
    val Night = Color(0xFF070D18)
    /** Glass (Snooze, Done, a snoozed alarm's Stop) and its edge. */
    val Track = Color(0x1FFFFFFF)
    val TrackEdge = Color(0x38FFFFFF)
    val Label = Color(0xD9FFFFFF)
    val Quiet = Color(0xC7FFFFFF)
    val GoldTop = Color(0xFFF8DCA2)
    val GoldFoot = Color(0xFFE3C27E)
    val OnGold = Color(0xFF1C1407)
    /** (0.35) The light Stop gives off. */
    val Halo = Color(0xFFFFC862)
    /** (0.35) Stop's gold under a bright day sky: deeper and quieter than the lamp's gold of the night. */
    val GoldDayTop = Color(0xFFE9C47E)
    val GoldDayFoot = Color(0xFFCFA45C)
}

/**
 * A text size: [base] sp at the phone's usual text size, growing with the user's own text size up to [max] times and no
 * further (the screen must hold on a small phone at 200%). Worked out in dp: since Android 14 large type grows by a
 * curve of its own, under which "a size divided by the scale" comes out smaller at 200% than at 100%.
 */
@Composable
private fun grown(base: Float, max: Float = 1.3f): TextUnit = with(LocalDensity.current) { (base * fontScale.coerceAtMost(max)).dp.toSp() }

/**
 * Figures that stand alone (the clock, the time left). IBM Plex Sans Arabic has forms of 4 and 7 with small serifs for
 * Arabic text (its `locl` feature), and a run of nothing but digits is not Latin text to the shaper, so it gets them:
 * "4:47" alone was set with those, beside a Latin "Fajr 5:12 AM" with the plain ones. In English the plain forms are
 * asked for; in Arabic the font's own choice for Arabic stands.
 */
private val LatinFigures = TextStyle(fontFeatureSettings = "tnum, locl=0")
private fun figures(arabic: Boolean): TextStyle = if (arabic) Tabular else LatinFigures

/** For tests: how many times the page's own body has been composed (it must not be once a frame, nor once a second). */
internal object RingDebug {
    var pageCompositions = 0
    /** How many times the picture's clock has moved on (it must stand still while the screen is out of sight). */
    var ticks = 0
}

/**
 * The ringing screen (0.33; docs/RING_033_NOTES.md): the Earth's edge under the sky of the moment ([RingSky]); what
 * sounds and the time over it; and on the Earth, in the thumb's reach, what the hand can do. (0.35, the owner: "I couldn't
 * swipe to turn it off ... easy to use even for sleeping people") Stop is one large gold button, tapped, at the foot;
 * an alarm's Snooze is a pane of glass above it, smaller and apart, so that a hand half asleep cannot take one for the
 * other; the Adhan's "Hide and keep playing" is a quiet line under Stop. A touch in the first half second the screen is
 * up does nothing ([TAP_GUARD_MS]: the hand that was already on the glass, a pocket), and a button acts when the finger
 * lifts, not when it lands. A volume key does the same as the largest button (the activity: Stop, or an alarm's Snooze).
 *
 * Nothing here is composed again as time passes but the few words that change ([clock], [remaining]); what moves
 * ([progress], [level], the breathing) is read while drawing only.
 *
 * @param clock the time now and its AM or PM (null: left out).
 * @param snoozedAt a snoozed alarm's time to ring again, and its AM or PM: the large time while [phase] is SNOOZED.
 * @param onStopSnoozed Stop ("Stop alarm") while snoozed: the alarm will not ring again.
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
    snoozedAt: Pair<String, String?>? = null, onStopSnoozed: () -> Unit = {},
    /** What the system's bars and the display's cutouts take (the renders give a phone's, which Robolectric has not). */
    insets: WindowInsets = WindowInsets.safeDrawing,
    type: RingType = RingType.Chosen,
    controls: RingControls = RingControls.Chosen,
) {
    SideEffect { RingDebug.pageCompositions++ }
    val motion = LocalAmbientMotion.current
    // The seconds the picture has been alive (below 0: still). At most thirty times a second, and only while the
    // screen is in sight: with the screen off nothing here runs.
    val time = remember { mutableFloatStateOf(-1f) }
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    val leave by animateFloatAsState(if (phase == RingPhase.LEAVING) 1f else 0f, tween(if (motion) 240 else 0), label = "leave")
    val ringing by animateFloatAsState(if (phase == RingPhase.RINGING) 1f else 0f, tween(if (motion) 420 else 0), label = "ringing")

    // (0.33 review) How far "Snoozed until" has opened over an alarm's time, 0..1: the words make room for it as it comes
    // in, and their top keeps its place (see the layout below).
    val snoozeOpen = animateFloatAsState(if (phase == RingPhase.SNOOZED && snoozedAt != null) 1f else 0f, tween(if (motion) 360 else 0), label = "snoozed")
    if (motion) {
        // (0.35, the owner: "make sure nothing is annoying") Quick: the sky, then the words, in about half a second; the
        // buttons are there from the first frame.
        LaunchedEffect(Unit) { enter.animateTo(1f, tween(ENTER_MS, easing = LinearOutSlowInEasing)) }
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
    // (0.35) The buttons take no touch for the first half second the screen is up: a hand that was on the glass as it
    // lit, or a pocket. Read only when a button is touched, so it composes nothing again.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(TAP_GUARD_MS); armed = true }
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
                alarm -> 0.70f + 0.30f * sin(PI.toFloat() * t / ALARM_BEAT).let { it * it }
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
        // An alarm rings: two rings of light leave the Earth's edge in its beat, one half a beat after the other, and
        // fade as they rise. Each is one line drawn once; only its layer's size and strength change.
        else if (motion) for (k in 0..1) Canvas(Modifier.fillMaxSize().graphicsLayer {
            val t = time.floatValue
            if (t < 0f || size.height <= 0f) { alpha = 0f; return@graphicsLayer }
            val p = (t / ALARM_BEAT + k * 0.5f) % 1f
            transformOrigin = TransformOrigin(0.5f, (limb.floatValue + size.width * RingSky.EARTH_R) / size.height)
            val s = 1f + 0.09f * p
            scaleX = s; scaleY = s
            alpha = entered(2) * ringing * (1f - leave) * (1f - p) * 0.75f
        }) { drawRingRipple(limb.floatValue) }

        Layout(
            content = {
                Words(ui, clock, snoozedAt.takeIf { phase == RingPhase.SNOOZED }, { snoozeOpen.value }, wide, short, type, Modifier.testTag("ring_words").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))) { arrives(it) }
                // (Measured, never placed: how much "Snoozed until" adds to an alarm's words when it has opened.)
                if (ui.alarm) Box(Modifier.clearAndSetSemantics { }) { SnoozedCaption(wide) }
                Box(Modifier.testTag("ring_foot").windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 24.dp, end = 24.dp, top = if (short) 20.dp else 28.dp, bottom = if (short) 14.dp else 28.dp).widthIn(max = if (wide) 640.dp else 440.dp)
                    .graphicsLayer { alpha = 1f - leave }) {
                    Controls(ui, phase, wide, short, controls, time, remaining, { armed }, onStop, onSnooze, onHide, onDone, onStopSnoozed)
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val foot = measurables.last().measure(loose)
            val limbY = constraints.maxHeight - foot.height
            // (0.33 review) The words never touch the status bar: a clear gap under it, and under 24 dp where a window
            // reports no bar at all.
            val top = (insets.getTop(this).coerceAtLeast(MIN_BAR.roundToPx()) + (if (short) BAR_GAP_SHORT else BAR_GAP).roundToPx()).toFloat()
            val words = measurables[0].measure(loose.copy(maxHeight = Constraints.Infinity))
            // The words' top stands at one height on every screen of a size, whatever rings and in whatever state ([ANCHOR]
            // of the way down under the bar: an alarm with or without Snooze or a name of its own, the Adhan, the ended
            // and the snoozed screens), so nothing moves when one becomes another; and never so low that they reach the
            // light over the edge ([RingSky.TEXT_FLOOR], where their contrast is measured to). Where they would (a small
            // phone at the largest text, a small phone lying down) they stand higher, then are drawn smaller as a whole,
            // as a label that must fit is on iOS, down to two thirds; nothing is cut.
            val floor = limbY * RingSky.TEXT_FLOOR
            val room = (floor - top).coerceAtLeast(1f)
            val fit = if (words.height > room) (room / words.height).coerceAtLeast(0.66f) else 1f
            val tall = words.height * fit
            // (0.33 review) Every alarm of a size puts its words' top in one place: ringing, snoozed, with or without
            // Snooze, by night or by day. So an alarm is placed as if "Snoozed until" were already open over its time (the
            // part of it not yet open is kept free under the words), and as if its controls held Snooze (an alarm without
            // it has a lower Earth, not lower words). Higher, never lower, than the light over the edge allows.
            val caption = if (ui.alarm) measurables[1].measure(loose).height else 0
            val unopened = caption - (caption * snoozeOpen.value).roundToInt()
            val snoozeRoom = if (ui.alarm && ui.snoozeLabel == null && !wide) (SNOOZE_HEIGHT + SNOOZE_GAP).toPx() else 0f
            val floorAsAlarm = (limbY - snoozeRoom) * RingSky.TEXT_FLOOR
            val y = (top + (constraints.maxHeight - top) * ANCHOR).coerceAtMost(floorAsAlarm - tall - unopened * fit).coerceAtMost(floor - tall).coerceAtLeast(top).roundToInt()
            limb.floatValue = limbY.toFloat()
            layout(constraints.maxWidth, constraints.maxHeight) {
                if (fit < 1f) words.placeWithLayer((constraints.maxWidth - words.width) / 2, y) { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0.5f, 0f) }
                else words.place((constraints.maxWidth - words.width) / 2, y)
                foot.place((constraints.maxWidth - foot.width) / 2, limbY)
            }
        }
    }
}

/**
 * The sign, what sounds, the time and the quiet line. What sounds leads: a prayer's name is the page's largest word (Kufi
 * in Arabic, as on the home screen), the time under it in the home screen's light figures; an alarm's name is set as a
 * heading in balanced lines, its time (which is what an alarm is for) larger under it. On a short screen everything is
 * a little smaller; on a phone lying down the name and the time stand on one line, the quiet line under them.
 * Snoozed ([snoozedAt]), the large time is the one it rings again at, under "Snoozed until", and the sign is Snooze's.
 */
@Composable
private fun Words(ui: RingUi, clock: () -> Pair<String, String?>?, snoozedAt: Pair<String, String?>?, snoozeOpen: () -> Float, wide: Boolean, short: Boolean, type: RingType, modifier: Modifier, arrives: Modifier.(Int) -> Modifier) {
    val arabic = isArabicUi()
    val motion = LocalAmbientMotion.current
    val hero = !ui.alarm
    val k = if (wide) 0.62f else if (short) 0.8f else 1f
    val title: @Composable (Modifier) -> Unit = { m ->
        val style = when {
            hero && arabic -> MaterialTheme.typography.headlineLarge.copy(fontFamily = Kufi, fontWeight = FontWeight.Normal, fontSize = grown(type.nameAr * k, 1.15f), lineHeight = grown(type.nameAr * k * 1.36f, 1.15f))
            hero -> MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium, fontSize = grown(type.name * k, 1.15f), lineHeight = grown(type.name * k * 1.14f, 1.15f), letterSpacing = (-0.02).em)
            // (Lying down, an alarm's name stands beside its time: a little larger than the rest is drawn there, so it still leads.)
            else -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = grown(type.label * (if (wide) 0.75f else k)), lineHeight = grown(type.label * (if (wide) 0.75f else k) * (if (arabic) 1.5f else 1.18f)),
                letterSpacing = (-0.01).em, lineBreak = LineBreak.Heading)
        }
        Text(ui.title, style = style, color = Sky.OnSky, textAlign = if (wide) TextAlign.Start else TextAlign.Center, maxLines = if (hero) 1 else if (wide) 2 else 3, overflow = TextOverflow.Ellipsis,
            modifier = m.arrives(1).semantics { heading(); contentDescription = ui.spoken })
    }
    val size = (if (hero) type.clock * (if (wide) 0.8f else k) else type.alarmClock * k)
    // (A prayer's time is a line under its name and grows a little with the text size; an alarm's is already as large as
    // the screen allows. Set in dp, so that no curve of Android's for large text makes them smaller instead.)
    val most = if (hero) 1.2f else 1f
    val clockStyle = MaterialTheme.typography.displayLarge.merge(figures(arabic)).copy(fontSize = grown(size, most), lineHeight = grown(size * 1.12f, most), fontWeight = FontWeight.Light, letterSpacing = (if (hero) -0.01 else -0.025).em)
    val markerStyle = MaterialTheme.typography.titleLarge.copy(fontSize = grown(size * (if (hero) 0.4f else 0.3f), most), fontWeight = FontWeight.Normal)
    val time: @Composable (Modifier) -> Unit = { m ->
        // (Snoozed, the time it rings again takes the time now's place: the one dissolves into the other.)
        Crossfade(snoozedAt, m.arrives(2), tween(if (motion) 360 else 0), label = "clock") { until ->
            (until ?: clock())?.let { ClockText(it, clockStyle, Sky.OnSky, markerStyle = markerStyle, markerColor = Sky.OnSkySecondary) }
        }
    }
    // "Snoozed until", in gold over the time it names; read out with it as one sentence. It opens as it fades in
    // ([snoozeOpen]), and only an alarm has it; while it is shut it takes no room and is not read.
    val snoozed: @Composable (Modifier) -> Unit = { m ->
        if (ui.alarm) Box(m.clipToBounds().clearAndSetSemantics { }
            .layout { measurable, constraints ->
                val c = measurable.measure(constraints)
                layout(c.width, (c.height * snoozeOpen()).roundToInt()) { c.placeWithLayer(0, 0) { alpha = snoozeOpen() } }
            }) { SnoozedCaption(wide) }
    }
    val spokenUntil = snoozedAt?.let { (t, s) -> stringResource(R.string.ring_snoozed_until, if (s == null) t else "$t $s") }
    val whenGroup: Modifier = if (spokenUntil != null) Modifier.clearAndSetSemantics { contentDescription = spokenUntil } else Modifier
    val facts: @Composable (Modifier) -> Unit = { m ->
        val style = MaterialTheme.typography.bodyLarge.copy(fontSize = grown(17f), lineHeight = grown(if (arabic) 28f else 24f))
        // (An alarm with a name of its own also says what it is to the prayer: that on a line of its own, the prayer's time
        // and the place under it, rather than the line breaking wherever it fills.)
        if (ui.alarm && ui.facts.size >= 3) Column(m.arrives(3).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
            FactsLine(ui.facts.take(1), style, Sky.OnSkySecondary, center = true)
            FactsLine(ui.facts.drop(1), style, Sky.OnSkySecondary, center = true)
        } else if (ui.facts.isNotEmpty()) FactsLine(ui.facts, style, Sky.OnSkySecondary, m.arrives(3), center = true)
    }
    if (wide) Column(modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row {
            // (Snoozed, "Snoozed until" stands over the time, both beside the name, whose last line keeps the time's baseline.)
            if (snoozedAt != null) {
                title(Modifier.alignBy(LastBaseline).weight(1f, fill = false))
                Spacer(Modifier.width(20.dp))
                Column(whenGroup.alignBy(LastBaseline), horizontalAlignment = Alignment.CenterHorizontally) { snoozed(Modifier); time(Modifier) }
            } else {
                title(Modifier.alignByBaseline().weight(1f, fill = false))
                Spacer(Modifier.width(20.dp))
                time(Modifier.alignByBaseline())
            }
        }
        facts(Modifier.padding(top = 2.dp))
    } else Column(modifier.padding(horizontal = if (short) 20.dp else 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!short) {
            Box(Modifier.arrives(1)) {
                when {
                    snoozedAt != null -> Icon(Icons.Rounded.Snooze, null, tint = Sky.GoldOnSky, modifier = Modifier.size(28.dp))
                    ui.alarm -> Icon(Icons.Rounded.Alarm, null, tint = Sky.GoldOnSky, modifier = Modifier.size(28.dp))
                    else -> Icon(painterResource(ui.prayer?.let { prayerIcon(it) } ?: R.drawable.ic_notification), null, tint = Sky.GoldOnSky, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(if (hero) 6.dp else 12.dp))
        }
        title(Modifier)
        Column(whenGroup, horizontalAlignment = Alignment.CenterHorizontally) {
            snoozed(Modifier)
            time(Modifier.padding(top = if (hero) 0.dp else 2.dp))
        }
        facts(Modifier.padding(top = if (hero) 2.dp else 8.dp))
    }
}

/** "Snoozed until", in gold, over the time a snoozed alarm rings again. */
@Composable
private fun SnoozedCaption(wide: Boolean) {
    Text(stringResource(R.string.ring_snoozed_caption), style = MaterialTheme.typography.titleMedium.copy(fontSize = grown(17f), lineHeight = grown(if (isArabicUi()) 26f else 22f), fontWeight = FontWeight.Medium),
        color = Sky.GoldOnSky, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = if (wide) 0.dp else 6.dp))
}

/**
 * What stands on the Earth: the sound's own line, then what the hand can do. The ringing controls always take their
 * room, so the Earth's edge keeps its place when they give way to Done or to "Snoozed until".
 */
@Composable
private fun Controls(
    ui: RingUi, phase: RingPhase, wide: Boolean, short: Boolean, style: RingControls, time: androidx.compose.runtime.FloatState, remaining: () -> String?, armed: () -> Boolean,
    onStop: () -> Unit, onSnooze: () -> Unit, onHide: () -> Unit, onDone: () -> Unit, onStopSnoozed: () -> Unit,
) {
    val motion = LocalAmbientMotion.current
    val ringing = phase == RingPhase.RINGING || phase == RingPhase.LEAVING
    val shown by animateFloatAsState(if (ringing) 1f else 0f, tween(if (motion) 260 else 0), label = "controls")
    // (0.33 review) Snoozed, Stop stays where it was, and stops the alarm altogether: the snooze is cancelled. (0.35) Its
    // gold goes out of it: nothing rings now, and the screen should not call out.
    val snoozed = phase == RingPhase.SNOOZED
    val stopShown by animateFloatAsState(if (ringing || snoozed) 1f else 0f, tween(if (motion) 260 else 0), label = "stop")
    val gold = animateFloatAsState(if (snoozed) 0f else 1f, tween(if (motion) 360 else 0), label = "gold")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // (An alarm has no line of its own: it has no end to count to. The room is the Earth's edge's, which falls away to the sides.)
        SoundLine(ui, phase, time, remaining)
        Spacer(Modifier.height(if (ui.alarm && wide) 30.dp else if (ui.alarm) 18.dp else 16.dp))
        Box(contentAlignment = Alignment.Center) {
            // (Out of sight they are out of reach too: not touched, not read out.)
            val live = phase == RingPhase.RINGING
            // (One after the other, never both half there: what goes is gone by the half-way point, what comes begins there,
            // rising the last few dp into its place.)
            fun Modifier.goes(f: () -> Float, live: Boolean) = graphicsLayer { alpha = ((f() - 0.5f) * 2f).coerceIn(0f, 1f) }.then(if (live) Modifier else Modifier.clearAndSetSemantics { })
            val ringers = Modifier.goes({ shown }, live)
            val stopLive = live || snoozed
            val stopHeight = if (wide) STOP_HEIGHT_WIDE else if (short) STOP_HEIGHT_SHORT else STOP_HEIGHT
            val pair = style == RingControls.PAIR
            val snooze: (@Composable (Modifier) -> Unit)? = ui.snoozeLabel?.let { label -> { m -> SnoozeButton(label, onSnooze, armed, live, if (wide || pair) stopHeight else SNOOZE_HEIGHT, m.goes({ shown }, live), icon = !pair) } }
            val orb = style == RingControls.ORB && !wide
            val halo = style == RingControls.GLOW || style == RingControls.ORB
            val stop: @Composable (Modifier) -> Unit = { m ->
                StopButton(stringResource(if (snoozed) R.string.ring_stop_alarm else R.string.adhan_screen_stop), if (snoozed) onStopSnoozed else onStop, armed, { gold.value },
                    if (orb) ORB_SIZE else stopHeight, m.goes({ stopShown }, stopLive), enabled = stopLive, sky = ui.sky,
                    halo = if (halo) ({ breath(time.floatValue, ui.alarm) * ((shown - 0.5f) * 2f).coerceIn(0f, 1f) }) else null, round = orb)
            }
            if (pair && !wide) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    snooze?.let { it(Modifier.weight(1f)); Spacer(Modifier.width(14.dp)) }
                    stop(Modifier.weight(1f))
                }
                if (!ui.alarm) { Spacer(Modifier.height(6.dp)); Box(ringers) { HideButton(onHide, armed, live) } } else Spacer(Modifier.height(6.dp))
            } else if (wide) Row(verticalAlignment = Alignment.CenterVertically) {
                // (Lying down, side by side and well apart; Stop on the side the hand reads towards.)
                snooze?.let { it(Modifier.weight(1f)); Spacer(Modifier.width(24.dp)) }
                stop(if (snooze != null || !ui.alarm) Modifier.weight(1f) else Modifier.width(360.dp))
                if (!ui.alarm) { Spacer(Modifier.width(8.dp)); Box(ringers) { HideButton(onHide, armed, live, oneLine = true) } }
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                snooze?.let { it(Modifier.fillMaxWidth(SNOOZE_WIDTH)); Spacer(Modifier.height(if (orb) SNOOZE_GAP + 8.dp else SNOOZE_GAP)) }
                stop(if (orb) Modifier.size(ORB_SIZE) else Modifier.fillMaxWidth())
                if (!ui.alarm) { Spacer(Modifier.height(6.dp)); Box(ringers) { HideButton(onHide, armed, live) } } else Spacer(Modifier.height(6.dp))
            }
            if (phase == RingPhase.ENDED) GlassButton(stringResource(R.string.done), onDone, Modifier.widthIn(max = 360.dp).fillMaxWidth().graphicsLayer { comes(shown) })
        }
    }
}

/** What takes the controls' place (Done), as the controls go ([shown] 1 to 0): it begins once they are gone. */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.comes(shown: Float) {
    val f = ((0.5f - shown) * 2f).coerceIn(0f, 1f)
    alpha = f
    translationY = (1f - f) * 6.dp.toPx()
}

/**
 * "Makkah Adhan · −2:41" with three small bars that move while it sounds: that something plays, which voice, and for
 * how much longer (0.33 review: the voice is named as a voice, so that "Makkah" is not read as a place under "Dubai").
 * Once it has played to its end: "Adhan finished · Makkah".
 */
@Composable
private fun SoundLine(ui: RingUi, phase: RingPhase, time: androidx.compose.runtime.FloatState, remaining: () -> String?) {
    val style = MaterialTheme.typography.titleSmall.copy(fontSize = grown(15f), lineHeight = grown(22f)).merge(figures(isArabicUi()))
    val playing = phase == RingPhase.RINGING
    // (Whether there is a time left to write changes once or twice in a sound's life; the time itself is read further in.)
    val left by rememberUpdatedState(remaining)
    val counting by remember { derivedStateOf { left() != null } }
    Row(Modifier.heightIn(min = if (ui.alarm) 0.dp else 30.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (ui.alarm) return@Row
        if (phase == RingPhase.ENDED) {
            // (What is known of it, and no more: an Adhan of the library is an Adhan; anything else is a sound.)
            val ended = stringResource(if (ui.adhan) R.string.ring_finished_adhan else R.string.ring_finished_sound)
            Text(listOfNotNull(ended, ui.sound).joinToString(" · "), style = style, color = RingInk.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            return@Row
        }
        // (Until the player says where it is, and for a sound without a name, there is nothing to write: then no bars either.)
        if (ui.sound == null && !(playing && counting)) return@Row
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
        ui.sound?.let { Text(if (ui.adhan) stringResource(R.string.ring_voice_adhan, it) else it, style = style, color = RingInk.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
        if (playing) Remaining(remaining, style, ui.sound != null)
    }
}

/** The time left, the one thing that changes by the second: composed again alone. */
@Composable
private fun Remaining(remaining: () -> String?, style: TextStyle, afterName: Boolean) {
    val left = remaining() ?: return
    val spoken = stringResource(R.string.ring_left, left)
    if (afterName) Text(" · ", style = style, color = RingInk.Quiet, modifier = Modifier.clearAndSetSemantics { })
    // (A true minus sign, as the app's countdowns have, and left to right whatever the language. The design review asked
    // for "2:41 left"; the lead kept the minus, the app's established form for a countdown, and the voice now reads as a
    // voice, "Makkah Adhan", so the line no longer reads as a place and a time past. A screen reader says "2:41 left".)
    Text("⁦−$left⁩", style = style, color = RingInk.Quiet, maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = spoken })
}

/**
 * (0.35) An alarm's Snooze: a pane of glass with the snooze sign, above Stop and apart from it, a little narrower and
 * lower, so that it reads as the second choice and a thumb feeling for Stop does not land on it.
 */
@Composable
private fun SnoozeButton(label: String, onClick: () -> Unit, armed: () -> Boolean, enabled: Boolean, height: Dp, modifier: Modifier = Modifier, icon: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val tap = withTick(onClick)
    Row(modifier.heightIn(min = height).pressScale(source).clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
        .clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = enabled, role = Role.Button) { if (armed()) tap() }
        .padding(horizontal = 20.dp, vertical = 10.dp).testTag("ring_snooze"),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon) { Icon(Icons.Rounded.Snooze, null, tint = Sky.GoldOnSky, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        // (In the largest type on a small phone the words take two lines rather than lose their end: "Snooze 10 …".)
        Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = grown(19f), lineHeight = grown(24f), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            color = Sky.OnSky, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * (0.35) Stop: one large button in the app's gold, the whole width of the foot ([round]: a round sun of gold), tapped.
 * It acts when the finger lifts, once, with the phone's firm buzz; not in the first half second the screen is up
 * ([armed]). Pressed, it gives a little and brightens. With [halo] (its strength, 0..1, read while drawing) it gives off
 * light, as the Earth's edge does over it, breathing with the sound. Snoozed, the gold goes out of it ([gold] 1 to 0)
 * and it is glass, "Stop alarm". A screen reader, a switch or a keyboard (Enter) get the same button.
 */
@Composable
private fun StopButton(label: String, onStop: () -> Unit, armed: () -> Boolean, gold: () -> Float, height: Dp, modifier: Modifier = Modifier, enabled: Boolean = true,
                       sky: RingSky? = null, halo: (() -> Float)? = null, round: Boolean = false) {
    val haptics = LocalHapticFeedback.current
    val stop by rememberUpdatedState(onStop)
    // (Once: a second tap as the screen dissolves does nothing more. A new task, "Stop alarm" after a snooze, is a new button.)
    var done by remember(label) { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val lit = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 260), label = "lit")
    // (0.35) The light of the moment: by night the gold of a lamp, full; by day, over a bright sky, deeper and quieter, as a
    // light is beside the Sun. Its halo takes the colour of the light over the Earth's edge.
    val night = sky?.night ?: 1f
    val ownGold = remember(sky) { goldFor(night) }
    val haloInk = remember(sky) { lerp(RingInk.Halo, sky?.rim ?: RingInk.Halo, 0.12f) }
    val haloMost = 0.55f + 0.45f * night
    Box(modifier, contentAlignment = Alignment.Center) {
        // The light it gives off: drawn once, past its edges; only its strength changes.
        // (Drawn in a space larger than the button by [HALO_REACH] each way, placed so that the button is its middle: a
        // layer is cut to its own bounds. Drawn once; only the layer's strength changes as it breathes.)
        if (halo != null) Canvas(Modifier.matchParentSize()
            .layout { m, c ->
                val ex = HALO_REACH.roundToPx()
                val p = m.measure(Constraints.fixed(c.maxWidth + 2 * ex, c.maxHeight + 2 * ex))
                layout(c.maxWidth, c.maxHeight) { p.place(-ex, -ex) }
            }
            .graphicsLayer { alpha = haloMost * halo() * gold().coerceIn(0f, 1f) * (0.85f + 0.15f * lit.value) }) {
            // The light follows the button's own shape and falls away from its edge, softly to nothing: thin shells of
            // it, one inside the other, each as strong as makes the sum fall as [HALO_FALL] does (no steps to be seen).
            val ex = HALO_REACH.toPx()
            val w = size.width - 2 * ex; val h = size.height - 2 * ex
            for (i in HALO_SHELLS - 1 downTo 0) {
                val d = ex * (i + 1) / HALO_SHELLS
                drawRoundRect(haloInk, Offset(ex - d, ex - d), Size(w + 2 * d, h + 2 * d), CornerRadius(h / 2f + d), alpha = HALO_FALL[i])
            }
        }
        Box(
            Modifier.then(if (round) Modifier.size(height) else Modifier.fillMaxWidth().heightIn(min = height)).pressScale(source, 0.96f).clip(CircleShape)
                .drawWithCache {
                    // (The round sun is lit from above, as the Sun low over the edge is.)
                    val fill = if (round) Brush.radialGradient(0f to lerp(ownGold.first, Color.White, 0.55f), 0.55f to ownGold.first, 1f to ownGold.second,
                        center = Offset(size.width * 0.5f, size.height * 0.32f), radius = size.width * 0.75f) else Brush.verticalGradient(listOf(ownGold.first, ownGold.second))
                    onDrawBehind {
                        val g = gold().coerceIn(0f, 1f)
                        if (g < 1f) drawRect(RingInk.Track)
                        if (g > 0f) drawRect(fill, alpha = g)
                        // Pressed, it brightens: a light from inside rather than a ripple across it.
                        val l = lit.value
                        if (l > 0f) drawRect(Color.White, alpha = 0.22f * l)
                    }
                }
                .border(if (focused) 2.dp else 1.dp, if (focused) Sky.OnSky else RingInk.TrackEdge, CircleShape)
                .clickable(source, null, enabled = enabled, role = Role.Button) {
                    if (armed() && !done) { done = true; haptics.feel(Feel.CONFIRM); stop() }
                }
                .padding(horizontal = if (round) 8.dp else 24.dp, vertical = 12.dp)
                .testTag("ring_stop"),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = grown(23f), lineHeight = grown(28f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                color = { lerp(Sky.OnSky, RingInk.OnGold, gold().coerceIn(0f, 1f)) }, maxLines = if (round) 2 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A pane of glass with a word on it (Done). */
@Composable
private fun GlassButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(modifier.heightIn(min = 60.dp).pressScale(source).clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
        .clickable(source, androidx.compose.material3.ripple(color = Color.White), role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = grown(19f)), color = Sky.OnSky, maxLines = 1, softWrap = false)
    }
}

/** "Hide and keep playing": the Adhan's quiet way out. */
@Composable
private fun HideButton(onClick: () -> Unit, armed: () -> Boolean, enabled: Boolean, oneLine: Boolean = false) {
    val tap = withTick(onClick)
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { if (armed()) tap() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.adhan_screen_close), style = MaterialTheme.typography.titleSmall.copy(fontSize = grown(16f)), color = RingInk.Quiet, textAlign = TextAlign.Center,
            maxLines = if (oneLine) 1 else Int.MAX_VALUE, softWrap = !oneLine)
    }
}

/** An alarm's beat in seconds: the service's vibration is 0.7 s on and 0.6 s off (`AdhanService.ALARM_PATTERN`). */
private const val ALARM_BEAT = 1.3f

/** The light's breath, 0..1, at [t] seconds (below 0: still, at its fullest): slow for the Adhan, an alarm's own beat for an alarm. */
private fun breath(t: Float, alarm: Boolean): Float = when {
    t < 0f -> 1f
    // (Gentle: a light that swells, never one that flashes.)
    alarm -> 0.72f + 0.28f * sin(PI.toFloat() * t / ALARM_BEAT).let { it * it }
    else -> 0.78f + 0.22f * sin(2f * PI.toFloat() * t / 4.8f)
}

/** Stop's gold, its top and its foot, for a sky [night] of the way to full night (1) from full day (0). */
internal fun goldFor(night: Float): Pair<Color, Color> =
    lerp(RingInk.GoldDayTop, RingInk.GoldTop, night.coerceIn(0f, 1f)) to lerp(RingInk.GoldDayFoot, RingInk.GoldFoot, night.coerceIn(0f, 1f))

/** (0.35) Stop's height: a phone upright, a short one (under 620 dp), a phone lying down. */
internal val STOP_HEIGHT = 76.dp
internal val STOP_HEIGHT_SHORT = 68.dp
internal val STOP_HEIGHT_WIDE = 64.dp
/** (0.35) The entrance: the sky and the words, a little after one another, in this long. */
private const val ENTER_MS = 520
/** (0.35) How far Stop's light reaches past its edge. */
private val HALO_REACH = 32.dp
private const val HALO_SHELLS = 32
/**
 * Each shell's strength, from the innermost: chosen so that, laid one over another from the outside in, the light at a
 * distance x (0 at the edge, 1 at [HALO_REACH]) is 0.6 (1 - x)²: strong against the button, nothing at its reach.
 */
private val HALO_FALL: FloatArray = FloatArray(HALO_SHELLS).also { a ->
    fun f(i: Int): Float = if (i >= HALO_SHELLS) 0f else 0.6f * (1f - i.toFloat() / HALO_SHELLS).let { it * it }
    for (i in 0 until HALO_SHELLS) a[i] = ((f(i) - f(i + 1)) / (1f - f(i + 1))).coerceIn(0f, 1f)
}
/** (0.35, the ORB concept) The round Stop's size. */
private val ORB_SIZE = 132.dp

/** An alarm's Snooze: its height (at the least), its width against Stop's, and the gap under it, over Stop. */
internal val SNOOZE_HEIGHT = 58.dp
private const val SNOOZE_WIDTH = 0.86f
private val SNOOZE_GAP = 20.dp
/** (0.35) How long after the screen comes up before a touch on its buttons counts. */
internal const val TAP_GUARD_MS = 500L

/** (0.33 review) Where the words' top stands: this far down the screen under the status bar. */
internal const val ANCHOR = 0.17f
/** The least the status bar is taken to be (a window that reports none), and the words' gap under it. */
internal val MIN_BAR = 24.dp
internal val BAR_GAP = 20.dp
internal val BAR_GAP_SHORT = 12.dp
