package com.noor.app.adhan

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Check
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import com.noor.app.data.Numerals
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
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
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
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.unit.LayoutDirection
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
     * Snooze was pressed: the time it rings again is the large time, under "Snoozed until", for a moment, and the screen
     * goes (0.35 review: no button stays where Stop was, for a second sleepy tap to find; the notification keeps
     * "Stop alarm"). The screen no longer holds the phone awake.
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
    /** (0.37) A prayer's Adhan: the du'a after the Adhan unfolds as it ends ([RingDuaCard]). */
    val dua: Boolean = false,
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
 * `RingControls035DesignTest`, docs/ALERTS.md). Each has one large gold button at the foot, one tap (Stop; on an alarm
 * that has Snooze, Snooze), and the second choice apart from it. GOLD: the gold button the foot's width, the second
 * choice (an alarm's Stop) a narrower pane of glass above it. GLOW (chosen): the same, and the gold button is the light
 * over the Earth's edge gathered into a bar of gold, its halo breathing with the sound. ORB: the gold button the light
 * of the moment as a round sun on the edge. PAIR: the two side by side, of one size.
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
    /** (0.37) "Hide and keep playing": a capsule of glass on the sky, and its edge. */
    val HideGlass = Color(0x2BFFFFFF)
    val HideEdge = Color(0x4DFFFFFF)
    /** (0.37) The du'a's card: the night's own glass, dark enough for its words over the brightest light of any hour. */
    val Card = Color(0xDB070D18)
    val CardEdge = Color(0x29FFFFFF)
    /** (0.37) A section within the card (each hadith), and the transliteration's capsule. */
    val Section = Color(0x12FFFFFF)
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
    /** (0.37) Where the entrance stood when the screen was first composed: 0 (it plays), or 1 (still: "Remove animations"). */
    var enterAtStart = -1f
    /**
     * (0.37) For pictures of each prayer's scene at any hour (the debug build's RING_SKY hook): the moment whose sky the
     * screen shows, in place of now; 0: now, as always. Never set by the app itself.
     */
    @Volatile var skyAtMs = 0L
    /** (0.37) The concept prototypes for the owner ([RingBackdrop], the debug build's RING_LOOK hook); null: none. */
    @Volatile var look: RingBackdrop? = null
}

/**
 * The ringing screen (0.33; docs/RING_033_NOTES.md): the Earth's edge under the sky of the moment ([RingSky]); what
 * sounds and the time over it; and on the Earth, in the thumb's reach, what the hand can do. (0.35, the owner: "I couldn't
 * swipe to turn it off ... easy to use even for sleeping people") The Adhan's Stop is one large gold button, tapped, at
 * the foot, and so is an alarm's that has no Snooze; an alarm that has Snooze has Snooze there (as an iPhone does, and
 * as its volume keys do), and Stop a pane of glass above it, smaller and apart, so that a hand half asleep cannot take
 * one for the other; the Adhan's "Hide and keep playing" is a quiet line at the top, under the status bar, far from Stop (0.35
 * review: under Stop it was the sleepy thumb's likeliest miss, and the worst one). A touch that begins in the first
 * moments the controls are in sight does nothing, nor one that begins in the first moments after the screen changes
 * ([TAP_GUARD_MS], [PHASE_GUARD_MS]: the hand that was already on the glass, a pocket, a second tap), and a button acts
 * when the finger lifts, not when it lands. A volume key does the same as the largest button (the activity: Stop, or an
 * alarm's Snooze).
 *
 * Nothing here is composed again as time passes but the few words that change ([clock], [remaining]); what moves
 * ([progress], [level], the breathing) is read while drawing only.
 *
 * @param clock the time now and its AM or PM (null: left out).
 * @param snoozedAt a snoozed alarm's time to ring again, and its AM or PM: the large time while [phase] is SNOOZED.
 * @param voice (0.35) the Adhan's loudness where it is now, 0..1, from its envelope ([VoiceEnvelope]); below 0 when it
 *   is not known (an alarm, a sound of the user's, before the player is heard): the light then breathes on its own.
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
    snoozedAt: Pair<String, String?>? = null, voice: () -> Float = { -1f },
    /** What the system's bars and the display's cutouts take (the renders give a phone's, which Robolectric has not). */
    insets: WindowInsets = WindowInsets.safeDrawing,
    type: RingType = RingType.Chosen,
    controls: RingControls = RingControls.Chosen,
    /** (0.37) The digits the du'a's references are written in. */
    numerals: Numerals = Numerals.WESTERN,
    /** (0.37) The Adhan is ending (its last seconds): the du'a unfolds now rather than when it has ended. */
    duaNow: Boolean = false,
    /**
     * (0.37) The home screen's own sky and scenery at the prayer's moment ([RingScenery]), behind everything: given where
     * the land's edge stands (a part of the height) and how far the screen has opened (0..1). Null: the 0.33 picture of
     * the Earth's edge under a sky of the moment ([RingSky]), as the tests and the renders draw it.
     */
    scenery: (@Composable (horizon: Float, opening: () -> Float) -> Unit)? = null,
) {
    SideEffect { RingDebug.pageCompositions++ }
    val motion = LocalAmbientMotion.current
    // The seconds the picture has been alive (below 0: still). At most thirty times a second, and only while the
    // screen is in sight: with the screen off nothing here runs.
    val time = remember { mutableFloatStateOf(-1f) }
    // (0.35) The voice's light: the envelope eased a little more each frame ([voiceLight]), and how far the light has
    // passed from its own breathing to the voice ([voiceMix], over a second, either way: never at a stroke).
    val voiceLight = remember { mutableFloatStateOf(-1f) }
    val voiceMix = remember { mutableFloatStateOf(0f) }
    val currentVoice by rememberUpdatedState(voice)
    // (0.37, the owner: "breathtaking animations") The entrance, one timeline of [ENTER_MS] that every part reads its own
    // span of ([span]): the scene comes alive (the sky out of the dark, the light rising over the Earth's edge, the
    // stars coming out one by one, the low Sun settling into its place), then the prayer's sign and name on a soft spring,
    // the time, the place, the sound's line, and the buttons last. Still with "Remove animations": everything in place.
    val enter = remember { Animatable(if (motion) 0f else 1f).also { RingDebug.enterAtStart = it.value } }
    val leave by animateFloatAsState(if (phase == RingPhase.LEAVING) 1f else 0f, tween(if (motion) 240 else 0), label = "leave")
    val ringing by animateFloatAsState(if (phase == RingPhase.RINGING) 1f else 0f, tween(if (motion) 420 else 0), label = "ringing")

    // (0.33 review) How far "Snoozed until" has opened over an alarm's time, 0..1: the words make room for it as it comes
    // in, and their top keeps its place (see the layout below).
    val snoozeOpen = animateFloatAsState(if (phase == RingPhase.SNOOZED && snoozedAt != null) 1f else 0f, tween(if (motion) 360 else 0), label = "snoozed")
    if (motion) {
        // (0.35, the owner: "make sure nothing is annoying") Quick: the sky, then the words, in about half a second; the
        // buttons are there from the first frame.
        // (0.37) From when the window is in sight (the screen lights for it a moment after it is made): not played unseen.
        val window = androidx.compose.ui.platform.LocalWindowInfo.current
        LaunchedEffect(Unit) {
            kotlinx.coroutines.withTimeoutOrNull(1500) { snapshotFlow { window.isWindowFocused }.first { it } }
            withFrameNanos { }
            enter.animateTo(1f, tween(ENTER_MS, easing = LinearEasing))
        }
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var first = -1L; var last = 0L
                while (true) withFrameNanos { t ->
                    if (first < 0) first = t
                    if (t - last >= 32_000_000L) {
                        last = t; time.floatValue = (t - first) / 1e9f; RingDebug.ticks++
                        val v = currentVoice()
                        if (v >= 0f) {
                            val was = voiceLight.floatValue
                            voiceLight.floatValue = if (was < 0f) v else was + (v - was) * 0.5f
                            voiceMix.floatValue = (voiceMix.floatValue + 0.032f).coerceAtMost(1f)
                        } else voiceMix.floatValue = (voiceMix.floatValue - 0.032f).coerceAtLeast(0f)
                    }
                }
            }
        }
    }
    val limb = remember { mutableFloatStateOf(0f) }
    // (0.37) The middle of the words, for the shade under them over the scenery.
    val wordsMid = remember { mutableFloatStateOf(0f) }
    // (0.35) The buttons take no touch that begins in the first moments they are in sight ([TAP_GUARD_MS], counted from
    // the first frame), nor in the first moments after the screen changes ([PHASE_GUARD_MS]: Done coming in where Stop
    // was): a hand that was on the glass as it lit, a pocket, a second tap. A touch that began before then does nothing
    // when it lifts, and shows no press. Only the buttons are composed again when it changes.
    var armed by remember { mutableStateOf(false) }
    val firstGuard = remember { booleanArrayOf(true) }
    LaunchedEffect(phase) {
        armed = false
        if (firstGuard[0]) { firstGuard[0] = false; withFrameNanos { }; delay(TAP_GUARD_MS) } else delay(PHASE_GUARD_MS)
        armed = true
    }
    val hideShown by animateFloatAsState(if (phase == RingPhase.RINGING) 1f else 0f, tween(if (motion) 260 else 0), label = "hide")
    val sky = ui.sky
    val alarm = ui.alarm
    // How strongly the light is lit now, 0..1: its own breath, or the voice's ([voice]); read while drawing only.
    val light = remember(alarm) { { lightOf(time.floatValue, alarm, voiceLight.floatValue, voiceMix.floatValue) } }
    // (0.37) How loud the voice is now, as far as it is known, 0..1 (its own steady middle when it is not).
    val energy = remember { { val m = voiceMix.floatValue; (1f - m) * 0.55f + m * (0.20f + 0.80f * voiceLight.floatValue.coerceAtLeast(0f)) } }
    /** (0.37) How far through its own span of the entrance ([ENTRANCE]) part [i] is, 0..1. */
    fun span(i: Int): Float = ENTRANCE[i].let { (a, b) -> ((enter.value - a) / (b - a)).coerceIn(0f, 1f) }
    fun entered(i: Int): Float = easeOut(span(i))

    // (0.37) The du'a after the Adhan: it unfolds as the Adhan ends ([duaNow]) or has ended, and then stays.
    // (A new sound that rings afresh closes it; so does one that is not a prayer's Adhan.)
    var duaOn by remember(ui.dua) { mutableStateOf(false) }
    LaunchedEffect(ui.dua, phase, duaNow) {
        if (ui.dua && (phase == RingPhase.ENDED || (phase == RingPhase.RINGING && duaNow))) duaOn = true
        else if (phase == RingPhase.RINGING && !duaNow) duaOn = false
    }
    val duaIn = remember { Animatable(0f) }
    LaunchedEffect(duaOn) { if (duaOn) duaIn.animateTo(1f, if (motion) spring(dampingRatio = 0.78f, stiffness = 55f) else snap()) else duaIn.snapTo(0f) }
    // (Where the card has no room under the words, a small phone, it takes their place: the words give way to it.)
    val duaCovers = remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier.fillMaxSize().background(RingInk.Night).semantics { paneTitle = ui.spoken }) {
        val wide = maxWidth > maxHeight && maxHeight < 520.dp
        val short = maxHeight < 620.dp
        val density = LocalDensity.current
        val rise = with(density) { 30.dp.toPx() }
        val earthRise = with(density) { 72.dp.toPx() }
        val sunRise = with(density) { 26.dp.toPx() }
        // (0.37) A part arrives on a soft spring: up from a little below, a little smaller, and out of nothing.
        fun Modifier.arrives(i: Int) = graphicsLayer {
            val x = span(i); val k = springOut(x)
            alpha = easeOut(x) * (1f - leave)
            translationY = (1f - k) * rise
            val sc = 0.94f + 0.06f * k
            scaleX = sc; scaleY = sc
        }
        // (0.37) The Earth comes up into its place under the sky as the screen opens, and everything on its edge with it.
        val earthShift = { (1f - easeOut(span(E_EARTH))) * earthRise }

        val look = RingDebug.look
        val scene = scenery != null && look == null
        if (look != null) {
            RingBackdropLayer(look, ui.prayer, remember(look) { RingStage(
                mid = { wordsMid.floatValue.let { if (it > 0f) it / constraints.maxHeight else 0.36f } },
                horizon = { if (limb.floatValue > 0f) limb.floatValue / constraints.maxHeight else 0.75f },
                enter = { enter.value }, time = { time.floatValue }, voice = { energy() * ringing }) }, null)
            // (Under the buttons, a soft shade.)
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val l = limb.floatValue
                val foot = Brush.verticalGradient(0f to Color.Transparent, 1f to RingInk.Night.copy(alpha = 0.55f), startY = l - 48.dp.toPx(), endY = size.height)
                onDrawBehind { if (l > 0f) drawRect(foot, topLeft = Offset(0f, l - 48.dp.toPx())) }
            })
        } else if (scenery != null) {
            // (0.37) The living scene, once the screen knows where its land's edge stands; and over it a soft shade where
            // the words and the buttons are, so that they read over the brightest sky and the busiest land.
            // (Under it, drawn at once, the sky of the moment as the screen has always drawn it: what shows until the
            // live scene has its first picture, a moment in a process just started.)
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val l = limb.floatValue.takeIf { it > 0f } ?: size.height * 0.75f
                val lit = sky.moon?.let { moonLitPath(it, RingMoon.RADIUS.toPx()) }
                onDrawBehind { drawRingSky(sky, l, lit) }
            })
            SceneryHost(scenery, limb, constraints.maxHeight.toFloat()) { 0.40f + 0.60f * enter.value }
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val l = limb.floatValue; val mid = wordsMid.floatValue
                val top = Brush.verticalGradient(0f to RingInk.Night.copy(alpha = 0.50f), 1f to Color.Transparent, startY = 0f, endY = size.height * 0.20f)
                val words = Brush.radialGradient(0f to RingInk.Night.copy(alpha = 0.42f), 0.55f to RingInk.Night.copy(alpha = 0.22f), 1f to Color.Transparent,
                    center = Offset(size.width / 2f, mid), radius = size.width * 0.85f)
                val foot = Brush.verticalGradient(0f to Color.Transparent, 0.35f to RingInk.Night.copy(alpha = 0.55f), 1f to RingInk.Night.copy(alpha = 0.88f),
                    startY = l - 72.dp.toPx(), endY = size.height)
                onDrawBehind {
                    drawRect(top)
                    if (mid > 0f) drawRect(words)
                    if (l > 0f) drawRect(foot, topLeft = Offset(0f, l - 72.dp.toPx()))
                }
            })
        } else {
        // (The sky is there from the first frame, half lit, and comes into its full light: never an empty dark screen.)
        Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f + 0.45f * entered(E_SKY) }.drawWithCache {
            val l = limb.floatValue
            // (The Moon's lit part, made once for its phase.)
            val lit = sky.moon?.let { moonLitPath(it, RingMoon.RADIUS.toPx()) }
            onDrawBehind { drawRingSky(sky, l, lit, stars = !motion) }
        })
        // (0.37) The stars, come out one by one as the screen opens, then each twinkling in its own time.
        if (motion && sky.night > 0.05f) Canvas(Modifier.fillMaxSize().testTag("ring_stars")) {
            drawRingStars(sky, limb.floatValue, time.floatValue, span(E_STARS))
        }
        }
        if (look == null) Canvas(Modifier.fillMaxSize().graphicsLayer {
            val t = time.floatValue
            // The light breathes with the sound: slowly for the Adhan, in an alarm's own beat for an alarm; still once it
            // has ended. (0.35) With the Adhan's envelope it swells with each phrase of the call and settles between them.
            // (0.37: a deeper breath than 0.35's, which could hardly be seen on a phone: the light swells and settles.)
            val own = when {
                t < 0f -> 1f
                alarm -> 0.62f + 0.38f * sin(PI.toFloat() * t / ALARM_BEAT).let { it * it }
                else -> 0.70f + 0.30f * (0.5f + 0.5f * sin(2f * PI.toFloat() * t / BREATH))
            }
            val m = if (alarm || t < 0f) 0f else voiceMix.floatValue
            val breath = own * (1f - m) + (0.50f + 0.50f * voiceLight.floatValue.coerceAtLeast(0f)) * m
            val alive = 0.85f + (breath - 0.85f) * ringing
            // (0.37) The screen opens on the light in bloom: high and full over the Earth's edge, it settles into its breath.
            val bloom = 1f - easeOut(span(E_GLOW))
            val settled = (0.40f + 0.60f * level().coerceIn(0f, 1f)) * alive
            alpha = (settled + (1f - settled) * bloom) * (1f - 0.45f * leave) * (if (scene) 0.60f else 1f)
            transformOrigin = TransformOrigin(0.5f, if (size.height > 0f) limb.floatValue / size.height else 1f)
            val k = 0.84f + 0.18f * alive
            scaleX = k * (1f + 0.30f * bloom); scaleY = k * (1f + 0.65f * bloom)
            translationY = earthShift()
        }) { drawRingGlow(sky, limb.floatValue) }
        if (!scene && look == null) Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = earthShift() }) { drawRingEarth(sky, limb.floatValue) }
        if (!alarm && !scene && look == null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = entered(E_LINE) * (1f - leave); translationY = earthShift() }) { drawRingArc(progress(), limb.floatValue, rim = sky.rim, sun = sky.sunAlpha) }
        // An alarm rings: two rings of light leave the Earth's edge in its beat, one half a beat after the other, and
        // fade as they rise. (0.37) The Adhan: three, slower, in the light of the hour, as strong as the voice is loud,
        // so that the call is seen going out over the Earth. Each is one line drawn once; only its layer's size and
        // strength change.
        if (motion && !scene && look == null) {
            val rings = if (alarm) 2 else 3
            val ink = if (alarm) Sky.GoldOnSky else lerp(sky.rim, Sky.GoldOnSky, 0.35f)
            for (k in 0 until rings) Canvas(Modifier.fillMaxSize().testTag("ring_ripples").graphicsLayer {
                val t = time.floatValue
                if (t < 0f || size.height <= 0f) { alpha = 0f; return@graphicsLayer }
                val p = if (alarm) (t / ALARM_BEAT + k * 0.5f) % 1f else (t / VOICE_WAVE + k / 3f) % 1f
                transformOrigin = TransformOrigin(0.5f, (limb.floatValue + size.width * RingSky.EARTH_R) / size.height)
                val s = 1f + (if (alarm) 0.09f else 0.13f) * p
                scaleX = s; scaleY = s
                translationY = earthShift()
                // (0.35 review: gone by six tenths of its rise, so that in a still it is never a second horizon.)
                alpha = entered(E_LINE) * ringing * (1f - leave) * (if (alarm) (1f - p / 0.6f).coerceAtLeast(0f) * 0.75f
                    else (1f - p / 0.7f).coerceAtLeast(0f).let { it * it } * (0.10f + 0.55f * energy()))
            }) { drawRingRipple(limb.floatValue, ink, if (alarm) 1.75f else 1.25f) }
        }
        // The low Sun, over the Adhan's line on the edge and behind the Earth. (0.37) It comes up into its place in the
        // morning and down into it in the evening, as the screen opens.
        if (sky.sunAlpha > 0f && !scene && look == null) Spacer(Modifier.fillMaxSize().graphicsLayer {
            alpha = entered(E_SUN)
            translationY = (1f - easeOut(span(E_SUN))) * sunRise * (if (sky.rising) 1f else -1f) + earthShift()
        }.drawWithCache {
            val l = limb.floatValue
            val earth = earthPath(size.width, l)
            onDrawBehind { drawRingSun(sky, l, earth) }
        })

        Layout(
            content = {
                Words(ui, clock, snoozedAt.takeIf { phase == RingPhase.SNOOZED }, { snoozeOpen.value }, wide, short, type,
                    Modifier.layoutId("words").testTag("ring_words").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
                        .graphicsLayer { alpha = 1f - duaCovers.floatValue * duaIn.value.coerceIn(0f, 1f) }, light, { if (motion) time.floatValue else -1f }) { arrives(it) }
                // (0.37) The du'a after the Adhan, unfolding over the sky.
                if (duaOn) Box(Modifier.layoutId("dua").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)).graphicsLayer {
                    val v = duaIn.value
                    alpha = v.coerceIn(0f, 1f) * (1f - leave)
                    translationY = (1f - v) * 56.dp.toPx()
                    val sc = 0.94f + 0.06f * v
                    scaleX = sc; scaleY = sc
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }) { RingDuaCard(numerals, unfold = { duaIn.value }) }
                // (Measured, never placed: how much "Snoozed until" adds to an alarm's words when it has opened.)
                if (ui.alarm) Box(Modifier.layoutId("caption").clearAndSetSemantics { }) { SnoozedCaption(wide) }
                // (0.35 review) The Adhan's "Hide and keep playing": at the top, far from Stop.
                if (!ui.alarm) Box(Modifier.layoutId("hide").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)).graphicsLayer {
                    val x = span(E_HIDE)
                    alpha = hideShown * (1f - leave) * easeOut(x)
                    translationY = (1f - springOut(x)) * -rise * 0.5f
                }) {
                    TopHide(onHide, { armed }, phase == RingPhase.RINGING, lines = if (wide) 3 else 1)
                }
                Box(Modifier.layoutId("foot").testTag("ring_foot").windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 24.dp, end = 24.dp, top = if (short) 20.dp else 28.dp, bottom = if (short) 14.dp else 28.dp).widthIn(max = if (wide) 640.dp else 440.dp)
                    .graphicsLayer {
                        // (0.37) The buttons settle in last, on the Earth that has come up under them.
                        val x = span(E_CONTROLS)
                        alpha = (1f - leave) * easeOut(x)
                        translationY = (1f - springOut(x)) * rise * 1.2f
                    }) {
                    Controls(ui, phase, wide, short, controls, time, remaining, { armed }, light, onStop, onSnooze, onDone)
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val foot = measurables.first { it.layoutId == "foot" }.measure(loose)
            val hideM = measurables.firstOrNull { it.layoutId == "hide" }
            val limbY = constraints.maxHeight - foot.height
            // (0.33 review) The words never touch the status bar: a clear gap under it, and under 24 dp where a window
            // reports no bar at all. (0.35) "Hide and keep playing" stands just under the bar, the words under it.
            // (0.35 review: at the largest text on a small phone the words and Hide stood a few pixels under the clock in the
            // bar: a little air under it, [BAR_AIR], before anything.)
            val bar = insets.getTop(this).coerceAtLeast(MIN_BAR.roundToPx()) + BAR_AIR.roundToPx()
            // (A phone lying down has little height and room at the sides: there it stands in the top corner at the end
            // of a line (the right in English, the left in Arabic), beside the words, where it is clear of them (they are
            // centred): on one line, or narrower on two or three (a small phone); where even that is not, over them.)
            val margin = HIDE_MARGIN.roundToPx()
            val wordsM = measurables.first { it.layoutId == "words" }
            val wordsWide = if (hideM != null && wide) wordsM.maxIntrinsicWidth(Constraints.Infinity) - 2 * WORDS_SIDE_WIDE.roundToPx() else 0
            val side = (constraints.maxWidth - wordsWide) / 2 - margin - HIDE_GAP.roundToPx()
            val hideMost = if (hideM == null || !wide) loose.maxWidth else hideM.maxIntrinsicWidth(Constraints.Infinity).let { natural ->
                if (natural <= side) natural else if (side >= HIDE_LEAST.roundToPx()) side else loose.maxWidth
            }
            val hide = hideM?.measure(loose.copy(maxWidth = hideMost))
            val hideBeside = hide != null && wide && hide.width <= side
            val words = wordsM.measure(loose.copy(maxHeight = Constraints.Infinity))
            val top = (bar + (if (hideBeside) 0 else hide?.height ?: 0) + (if (short) BAR_GAP_SHORT else BAR_GAP).roundToPx()).toFloat()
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
            val caption = measurables.firstOrNull { it.layoutId == "caption" }?.measure(loose)?.height ?: 0
            val unopened = caption - (caption * snoozeOpen.value).roundToInt()
            val snoozeRoom = if (ui.alarm && ui.snoozeLabel == null && !wide) (SNOOZE_HEIGHT + SNOOZE_GAP).toPx() else 0f
            val floorAsAlarm = (limbY - snoozeRoom) * RingSky.TEXT_FLOOR
            val y = (top + (constraints.maxHeight - top) * ANCHOR).coerceAtMost(floorAsAlarm - tall - unopened * fit).coerceAtMost(floor - tall).coerceAtLeast(top).roundToInt()
            limb.floatValue = limbY.toFloat()
            wordsMid.floatValue = y + tall / 2f
            // (0.37) The du'a's card: in the sky between the words and the Earth's edge; where that leaves it too little room
            // (a small phone, a phone lying down), from under the status bar to the edge, the words giving way to it.
            val duaM = measurables.firstOrNull { it.layoutId == "dua" }
            var dua: androidx.compose.ui.layout.Placeable? = null
            var duaY = 0
            if (duaM != null) {
                val gap = DUA_GAP.roundToPx()
                val below = (y + tall + gap).roundToInt()
                val bottom = limbY - DUA_ABOVE_EDGE.roundToPx()
                val covers = bottom - below < DUA_LEAST.roundToPx()
                // (While the Adhan plays, under "Hide and keep playing", which stays; once it has ended, from the top.)
                val from = if (!covers) below else if (phase == RingPhase.RINGING) top.roundToInt() else bar + (if (short) BAR_GAP_SHORT else BAR_GAP).roundToPx()
                val w = minOf(constraints.maxWidth - 2 * DUA_SIDE.roundToPx(), DUA_MOST_WIDE.roundToPx()).coerceAtLeast(0)
                dua = duaM.measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = (bottom - from).coerceAtLeast(0)))
                duaY = if (covers) from else from
                duaCovers.floatValue = if (covers) 1f else 0f
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                if (fit < 1f) words.placeWithLayer((constraints.maxWidth - words.width) / 2, y) { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0.5f, 0f) }
                else words.place((constraints.maxWidth - words.width) / 2, y)
                foot.place((constraints.maxWidth - foot.width) / 2, limbY)
                dua?.place((constraints.maxWidth - dua.width) / 2, duaY)
                if (hide != null) {
                    val endX = if (layoutDirection == LayoutDirection.Rtl) margin else constraints.maxWidth - hide.width - margin
                    // (place, not placeRelative: the corner is chosen above, by the language.)
                    hide.place(if (hideBeside) endX else (constraints.maxWidth - hide.width) / 2, bar)
                }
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
private fun Words(ui: RingUi, clock: () -> Pair<String, String?>?, snoozedAt: Pair<String, String?>?, snoozeOpen: () -> Float, wide: Boolean, short: Boolean, type: RingType, modifier: Modifier,
                  light: () -> Float, spin: () -> Float, arrives: Modifier.(Int) -> Modifier) {
    val arabic = isArabicUi()
    val motion = LocalAmbientMotion.current
    val hero = !ui.alarm
    val k = if (wide) 0.62f else if (short) 0.8f else 1f
    val title: @Composable (Modifier) -> Unit = { m ->
        val style = when {
            hero && arabic -> MaterialTheme.typography.headlineLarge.copy(fontFamily = Kufi, lineBreak = com.noor.app.ui.theme.KufiBreak, fontWeight = FontWeight.Normal, fontSize = grown(type.nameAr * k, 1.15f), lineHeight = grown(type.nameAr * k * 1.36f, 1.15f))
            hero -> MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium, fontSize = grown(type.name * k, 1.15f), lineHeight = grown(type.name * k * 1.14f, 1.15f), letterSpacing = (-0.02).em)
            // (Lying down, an alarm's name stands beside its time: a little larger than the rest is drawn there, so it still leads.)
            else -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = grown(type.label * (if (wide) 0.75f else k)), lineHeight = grown(type.label * (if (wide) 0.75f else k) * (if (arabic) 1.5f else 1.18f)),
                letterSpacing = (-0.01).em, lineBreak = LineBreak.Heading)
        }
        Text(ui.title, style = style, color = Sky.OnSky, textAlign = if (wide) TextAlign.Start else TextAlign.Center, maxLines = if (hero) 1 else if (wide) 2 else 3, overflow = TextOverflow.Ellipsis,
            modifier = m.arrives(E_NAME).semantics { heading(); contentDescription = ui.spoken })
    }
    val size = (if (hero) type.clock * (if (wide) 0.8f else k) else type.alarmClock * k)
    // (A prayer's time is a line under its name and grows a little with the text size; an alarm's is already as large as
    // the screen allows. Set in dp, so that no curve of Android's for large text makes them smaller instead.)
    val most = if (hero) 1.2f else 1f
    val clockStyle = MaterialTheme.typography.displayLarge.merge(figures(arabic)).copy(fontSize = grown(size, most), lineHeight = grown(size * 1.12f, most), fontWeight = FontWeight.Light, letterSpacing = (if (hero) -0.01 else -0.025).em)
    val markerStyle = MaterialTheme.typography.titleLarge.copy(fontSize = grown(size * (if (hero) 0.4f else 0.3f), most), fontWeight = FontWeight.Normal)
    val time: @Composable (Modifier) -> Unit = { m ->
        // (Snoozed, the time it rings again takes the time now's place: the one dissolves into the other.)
        Crossfade(snoozedAt, m.arrives(E_TIME), tween(if (motion) 360 else 0), label = "clock") { until ->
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
        if (ui.alarm && ui.facts.size >= 3) Column(m.arrives(E_FACTS).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
            FactsLine(ui.facts.take(1), style, Sky.OnSkySecondary, center = true)
            FactsLine(ui.facts.drop(1), style, Sky.OnSkySecondary, center = true)
        } else if (ui.facts.isNotEmpty()) FactsLine(ui.facts, style, Sky.OnSkySecondary, m.arrives(E_FACTS), center = true)
    }
    if (wide) Column(modifier.padding(horizontal = WORDS_SIDE_WIDE), horizontalAlignment = Alignment.CenterHorizontally) {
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
            // (0.37) The sign stands in a soft light of gold that breathes with the sound (the Adhan's voice), and soft
            // rays of it turn slowly round it, as light through a high window.
            Box(Modifier.arrives(E_SIGN).drawBehind { drawHalo(light()) }, contentAlignment = Alignment.Center) {
                // (Drawn once; only its turn and its strength change, frame by frame.)
                if (RingDebug.look == null) Spacer(Modifier.matchParentSize().graphicsLayer {
                    val t = spin()
                    rotationZ = if (t < 0f) 0f else t * 1.5f
                    alpha = 0.35f + 0.65f * light()
                }.drawWithCache {
                    val rays = haloRays(this.size)
                    onDrawBehind { rays() }
                })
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

/** (0.37) The light round the prayer's sign: a soft disc of gold, as bright as the sound is loud ([lit], 0..1). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHalo(lit: Float) {
    val r = minOf(size.width, size.height) * 1.6f
    drawCircle(Brush.radialGradient(0f to RingInk.Halo.copy(alpha = 0.34f * lit), 0.45f to RingInk.Halo.copy(alpha = 0.12f * lit), 1f to Color.Transparent, center = center, radius = r), r, center)
}

/**
 * (0.37) Soft rays of that light round the sign, as light through a high window: ten, faint and fading outward; their
 * layer turns once in four minutes and brightens with the sound.
 */
private fun androidx.compose.ui.draw.CacheDrawScope.haloRays(size: androidx.compose.ui.geometry.Size): androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit {
    val c = Offset(size.width / 2f, size.height / 2f)
    val s = minOf(size.width, size.height)
    val far = s * 6f
    val ray = Brush.radialGradient(0f to RingInk.Halo.copy(alpha = 0.10f), 0.30f to RingInk.Halo.copy(alpha = 0.035f), 1f to Color.Transparent, center = c, radius = far)
    val path = androidx.compose.ui.graphics.Path().apply {
        for (i in 0 until 10) {
            val a = Math.toRadians(i * 36.0 + 9.0); val w = Math.toRadians(if (i % 2 == 0) 4.0 else 2.4)
            moveTo(c.x, c.y)
            lineTo(c.x + far * kotlin.math.cos(a - w).toFloat(), c.y + far * kotlin.math.sin(a - w).toFloat())
            lineTo(c.x + far * kotlin.math.cos(a + w).toFloat(), c.y + far * kotlin.math.sin(a + w).toFloat())
            close()
        }
    }
    return { drawPath(path, ray) }
}

/** (0.37) The scenery, once the land's edge is known ([limb] in pixels of [height]): composed again only if that moves. */
@Composable
private fun SceneryHost(scenery: @Composable (Float, () -> Float) -> Unit, limb: androidx.compose.runtime.MutableFloatState, height: Float, opening: () -> Float) {
    val l = limb.floatValue
    if (l > 0f && height > 0f) scenery(l / height, opening)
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
    light: () -> Float, onStop: () -> Unit, onSnooze: () -> Unit, onDone: () -> Unit,
) {
    val motion = LocalAmbientMotion.current
    val ringing = phase == RingPhase.RINGING || phase == RingPhase.LEAVING
    // (0.35 review) Snoozed, nothing stays: "Snoozed until" is said over the time, and the screen goes in a moment.
    val shown by animateFloatAsState(if (ringing) 1f else 0f, tween(if (motion) 260 else 0), label = "controls")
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
            val stopHeight = if (wide) STOP_HEIGHT_WIDE else if (short) STOP_HEIGHT_SHORT else STOP_HEIGHT
            val pair = style == RingControls.PAIR
            // (0.35, the lead's decision for the owner) An alarm that has Snooze: the large gold button at the foot snoozes,
            // as an iPhone's does, so that the screen and the volume keys agree; Stop is the pane of glass above it, still
            // large and plainly "Stop", to be chosen rather than hit. An alarm without Snooze, and every Adhan: the large
            // gold button stops.
            val snoozeFirst = ui.alarm && ui.snoozeLabel != null
            val stopWord = stringResource(R.string.adhan_screen_stop)
            val second: (@Composable (Modifier) -> Unit)? = if (!snoozeFirst) null else { m ->
                GlassChoice(stopWord, onStop, armed, live, if (wide || pair) stopHeight else SNOOZE_HEIGHT, stopHeight, m.goes({ shown }, live), sign = Icons.Rounded.Stop, tag = "ring_stop")
            }
            val orb = style == RingControls.ORB && !wide
            val halo = style == RingControls.GLOW || style == RingControls.ORB
            val first: @Composable (Modifier) -> Unit = { m ->
                GoldButton(if (snoozeFirst) ui.snoozeLabel!! else stopWord, if (snoozeFirst) onSnooze else onStop, armed, if (orb) ORB_SIZE else stopHeight, m.goes({ shown }, live),
                    enabled = live, sky = ui.sky, halo = if (halo) ({ light() * ((shown - 0.5f) * 2f).coerceIn(0f, 1f) }) else null, round = orb,
                    tag = if (snoozeFirst) "ring_snooze" else "ring_stop", sign = if (snoozeFirst) Icons.Rounded.Snooze else Icons.Rounded.Stop)
            }
            val snooze = second
            val stop = first
            if (pair && !wide) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    snooze?.let { it(Modifier.weight(1f)); Spacer(Modifier.width(14.dp)) }
                    stop(Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
            } else if (wide) Row(verticalAlignment = Alignment.CenterVertically) {
                // (Lying down, side by side and well apart; Stop on the side the hand reads towards.)
                snooze?.let { it(Modifier.weight(1f)); Spacer(Modifier.width(24.dp)) }
                stop(if (snooze != null) Modifier.weight(1f) else Modifier.width(360.dp))
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                snooze?.let { it(Modifier.fillMaxWidth(SNOOZE_WIDTH)); Spacer(Modifier.height(if (orb) SNOOZE_GAP + 8.dp else SNOOZE_GAP)) }
                stop(if (orb) Modifier.size(ORB_SIZE) else Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
            }
            if (phase == RingPhase.ENDED) GlassButton(stringResource(R.string.done), onDone, armed, Modifier.widthIn(max = 360.dp).fillMaxWidth().graphicsLayer { comes(shown) })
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
    // (0.37) Right to left (Arabic, Urdu), a minus before the figures stood at the line's far end, after them as the
    // eye reads ("٠:١٩-"): there the words say it ("بقي ٠:١٩"), the figures kept whole in their own run.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    Text(if (rtl) stringResource(R.string.ring_left, "\u2066$left\u2069") else "⁦−$left⁩", style = style, color = RingInk.Quiet, maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = spoken })
}

/**
 * (0.35) The second choice: a pane of glass above the gold button and apart from it, a little narrower and lower, so that
 * a thumb feeling for the gold one does not land on it (an alarm's Stop, when the gold button snoozes it). Its words keep
 * to one line: without the [sign] when they need its room, then a little smaller; only past that on two (0.35 review:
 * in the largest text on a small phone it grew taller than the gold one). Never taller than the gold button ([most]).
 */
@Composable
private fun GlassChoice(label: String, onClick: () -> Unit, armed: () -> Boolean, enabled: Boolean, height: Dp, most: Dp, modifier: Modifier = Modifier,
                        sign: androidx.compose.ui.graphics.vector.ImageVector? = null, tag: String) {
    val icon = sign != null
    val source = remember { MutableInteractionSource() }
    val early = remember { EarlyPress() }
    val tap = withTick(onClick)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = MaterialTheme.typography.titleLarge.copy(fontSize = grown(19f), lineHeight = grown(24f), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    BoxWithConstraints(modifier.heightIn(min = minOf(height, most), max = most).pressScale(source).clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
        .earlyPress(early, armed).clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = enabled && armed() && !early.on, role = Role.Button) { tap() }
        .padding(horizontal = 18.dp, vertical = 6.dp).testTag(tag),
        contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val fit = remember(label, room, base, density, icon) {
            fun wide(size: Float) = measurer.measure(label, base.copy(fontSize = size.sp, lineHeight = (size * 1.26f).sp), maxLines = 1, softWrap = false).size.width
            val full = base.fontSize.value
            val sign = with(density) { (SNOOZE_SIGN + SNOOZE_SIGN_GAP).roundToPx() }
            when {
                icon && wide(full) + sign <= room -> SnoozeFit(true, full, 1)
                wide(full) <= room -> SnoozeFit(false, full, 1)
                else -> {
                    var v = full
                    while (v > SNOOZE_LEAST_SP && wide(v) > room) v -= 1f
                    if (wide(v) <= room) SnoozeFit(false, v, 1) else SnoozeFit(false, SNOOZE_LEAST_SP, 2)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (fit.sign && sign != null) { Icon(sign, null, tint = Sky.GoldOnSky, modifier = Modifier.size(SNOOZE_SIGN)); Spacer(Modifier.width(SNOOZE_SIGN_GAP)) }
            Text(label, style = base.copy(fontSize = fit.size.sp, lineHeight = (fit.size * 1.26f).sp), color = Sky.OnSky, maxLines = fit.lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How Snooze's words are set: with the sign or not, their size (sp), on how many lines. */
private data class SnoozeFit(val sign: Boolean, val size: Float, val lines: Int)
private val SNOOZE_SIGN = 22.dp
private val SNOOZE_SIGN_GAP = 10.dp
private const val SNOOZE_LEAST_SP = 14f

/**
 * (0.35) The large gold button: Stop (an alarm that has Snooze: Snooze), the whole width of the foot ([round]: a round
 * sun of gold), tapped.
 * It acts when the finger lifts, once, with the phone's firm buzz; not for a touch that began while it was not yet to be
 * touched ([armed]), which shows no press either. Pressed, it gives a little and brightens. With [halo] (its strength,
 * 0..1, read while drawing) it gives off light, as the Earth's edge does over it: breathing, or with the Adhan's voice.
 * A screen reader, a switch or a keyboard (Enter) get the same button.
 */
@Composable
private fun GoldButton(label: String, onStop: () -> Unit, armed: () -> Boolean, height: Dp, modifier: Modifier = Modifier, enabled: Boolean = true,
                       sky: RingSky? = null, halo: (() -> Float)? = null, round: Boolean = false, tag: String = "ring_stop",
                       sign: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val haptics = LocalHapticFeedback.current
    val stop by rememberUpdatedState(onStop)
    // (Once: a second tap as the screen dissolves does nothing more.)
    var done by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val early = remember { EarlyPress() }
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
            .graphicsLayer { alpha = haloMost * halo() * (0.85f + 0.15f * lit.value) }) {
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
                        drawRect(fill)
                        // Pressed, it brightens: a light from inside rather than a ripple across it.
                        val l = lit.value
                        if (l > 0f) drawRect(Color.White, alpha = 0.22f * l)
                    }
                }
                .border(if (focused) 2.dp else 1.dp, if (focused) Sky.OnSky else RingInk.TrackEdge, CircleShape)
                .earlyPress(early, armed).clickable(source, null, enabled = enabled && armed() && !early.on, role = Role.Button) {
                    if (!done) { done = true; haptics.feel(Feel.CONFIRM); stop() }
                }
                .padding(horizontal = if (round) 8.dp else 24.dp, vertical = 12.dp)
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) {
            // (A longer word, "Snooze 10 min" in the largest text, is drawn a little smaller rather than cut.)
            // (0.37) Its sign before its word (a square for Stop, Snooze's own): a button that reads as one at a glance.
            val most = grown(23f)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (sign != null && !round) { Icon(sign, null, tint = RingInk.OnGold, modifier = Modifier.size(26.dp)); Spacer(Modifier.width(10.dp)) }
                BasicText(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = most, lineHeight = grown(28f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    color = { RingInk.OnGold }, maxLines = if (round) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = most, stepSize = 1.sp))
            }
        }
    }
}

/** A pane of glass with a word on it (Done). */
@Composable
private fun GlassButton(label: String, onClick: () -> Unit, armed: () -> Boolean, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val early = remember { EarlyPress() }
    Box(modifier.heightIn(min = 60.dp).pressScale(source).clip(CircleShape).background(RingInk.Track).border(1.dp, RingInk.TrackEdge, CircleShape)
        .earlyPress(early, armed).clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = armed() && !early.on, role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Check, null, tint = Sky.GoldOnSky, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = grown(19f)), color = Sky.OnSky, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * (0.35 review) "Hide and keep playing": the Adhan's way out that leaves it playing, at the top under the status bar, far
 * from Stop: the screen goes and the Adhan plays on. (0.37, the owner: "doesn't even look like a button") A real button:
 * a capsule of glass with its sign (a sheet let down) and its word in white, 48 dp high at the least, that gives under the
 * finger as every button of the screen does; quieter than Stop, which stays the one gold thing.
 */
@Composable
private fun TopHide(onClick: () -> Unit, armed: () -> Boolean, live: Boolean, lines: Int = 1) {
    val tap = withTick(onClick)
    val early = remember { EarlyPress() }
    val source = remember { MutableInteractionSource() }
    Row(Modifier.heightIn(min = 48.dp).pressScale(source).clip(CircleShape).background(RingInk.HideGlass).border(1.dp, RingInk.HideEdge, CircleShape)
        .then(if (live) Modifier else Modifier.clearAndSetSemantics { })
        .earlyPress(early, armed).clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = live && armed() && !early.on, role = Role.Button) { tap() }
        .padding(start = if (lines > 1) 12.dp else 16.dp, end = if (lines > 1) 14.dp else 20.dp, top = 6.dp, bottom = 6.dp).testTag("ring_hide"),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Sky.OnSky, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.adhan_screen_close), style = MaterialTheme.typography.titleSmall.copy(fontSize = grown(15f, 1.2f), lineHeight = grown(19f, 1.2f), fontWeight = FontWeight.Medium), color = Sky.OnSky,
            maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * (0.35 review) A press that began while the screen was not yet to be touched ([armed] false: its first moments, or
 * just after it changed) is not a tap, even if it lifts after them: the button stays as it was, with no press shown,
 * until that finger has lifted. ([on] is read by the button's `enabled`; a screen reader or a keyboard are not touches
 * and never set it.)
 */
@androidx.compose.runtime.Stable
private class EarlyPress { var on by mutableStateOf(false) }

private fun Modifier.earlyPress(e: EarlyPress, armed: () -> Boolean): Modifier = pointerInput(e) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (armed()) return@awaitEachGesture
        try {
            e.on = true
            do { val ev = awaitPointerEvent(PointerEventPass.Final) } while (ev.changes.any { it.pressed })
        } finally { e.on = false }
    }
}

/** (0.35) "Hide and keep playing" from the side of a phone lying down. */
private val HIDE_MARGIN = 12.dp
/** (0.35) The least width it is given beside the words (on up to three lines) before it goes over them instead. */
private val HIDE_LEAST = 120.dp
/** (0.35) The least room between it and the words beside it. */
private val HIDE_GAP = 8.dp
/** The words' own margin at each side on a phone lying down. */
private val WORDS_SIDE_WIDE = 32.dp

/** An alarm's beat in seconds: the service's vibration is 0.7 s on and 0.6 s off (`AdhanService.ALARM_PATTERN`). */
private const val ALARM_BEAT = 1.3f

/**
 * Stop's light now, 0..1: its own breath at [t] seconds, or (0.35, the Adhan) the voice's loudness [voice] as far as the
 * light has passed to it ([mix]): from half to full with each phrase, never out.
 */
internal fun lightOf(t: Float, alarm: Boolean, voice: Float, mix: Float): Float {
    val own = breath(t, alarm)
    if (alarm || t < 0f || mix <= 0f) return own
    return own * (1f - mix) + (0.50f + 0.50f * voice.coerceIn(0f, 1f)) * mix
}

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
/** (0.37) The entrance's whole length (0.35's was 520 ms, too quick to be seen as more than a fade). */
internal const val ENTER_MS = 1800
/** (0.37) The entrance's parts, and the span of it ([ENTER_MS], 0..1) each takes: the scene first, the buttons last. */
private const val E_SKY = 0
private const val E_GLOW = 1
private const val E_EARTH = 2
private const val E_STARS = 3
private const val E_SUN = 4
private const val E_SIGN = 5
private const val E_NAME = 6
private const val E_TIME = 7
private const val E_FACTS = 8
private const val E_LINE = 9
private const val E_CONTROLS = 10
private const val E_HIDE = 11
private val ENTRANCE: Array<Pair<Float, Float>> = arrayOf(
    0.00f to 0.30f, // the sky, half lit at once, into its full light
    0.00f to 0.85f, // the light, in bloom at once, settling into its breath
    0.00f to 0.50f, // the Earth coming up into its place
    0.00f to 0.90f, // the stars, each at its own moment
    0.04f to 0.60f, // the low Sun settling into its place
    0.06f to 0.46f, // the prayer's sign
    0.10f to 0.52f, // the prayer's name
    0.18f to 0.62f, // the time
    0.26f to 0.70f, // the place
    0.30f to 0.76f, // the sound's line on the edge
    0.40f to 0.90f, // the buttons
    0.48f to 1.00f, // Hide
)
/** (0.37) Out quickly, settling slowly. */
internal fun easeOut(x: Float): Float { val y = 1f - x.coerceIn(0f, 1f); return 1f - y * y * y }
/** (0.37) A soft spring (closed form, so that every part can read it while drawing): it overshoots by about 5% and settles. */
internal fun springOut(x: Float): Float { val t = x.coerceIn(0f, 1f); return if (t >= 1f) 1f else 1f - kotlin.math.exp(-5.2f * t) * kotlin.math.cos(6.4f * t) * (1f - t) }
/** (0.37) The Adhan's breath when its voice is not known, and the time its rings of light take to rise, in seconds. */
private const val BREATH = 5.2f
private const val VOICE_WAVE = 5.6f
/** (0.37) The du'a's card: its least height under the words before it takes their place, its gaps, its widest. */
private val DUA_LEAST = 220.dp
private val DUA_GAP = 18.dp
private val DUA_ABOVE_EDGE = 14.dp
private val DUA_SIDE = 18.dp
private val DUA_MOST_WIDE = 560.dp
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
/** (0.35) How long after the controls are first in sight, and after each change of the screen, before a touch that begins on them counts. */
internal const val TAP_GUARD_MS = 350L
internal const val PHASE_GUARD_MS = 600L

/** (0.33 review) Where the words' top stands: this far down the screen under the status bar. */
internal const val ANCHOR = 0.17f
/** The least the status bar is taken to be (a window that reports none), and the words' gap under it. */
internal val MIN_BAR = 24.dp
internal val BAR_GAP = 20.dp
internal val BAR_GAP_SHORT = 14.dp
/** Air under the status bar before Hide or the words (0.35). */
internal val BAR_AIR = 6.dp
