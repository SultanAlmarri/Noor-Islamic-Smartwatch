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
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.noor.app.ui.theme.tight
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
    // (0.37, the approved preview: one gold at every hour.)
    val GoldTop = Color(0xFFF1D08E)
    val GoldFoot = Color(0xFFD9A95C)
    val OnGold = Color(0xFF2A1D0C)
    /** (0.35) The light Stop gives off. */
    val Halo = Color(0xFFFFC862)
    /** (0.35) Stop's gold under a bright day sky: deeper and quieter than the lamp's gold of the night. */
    val GoldDayTop = Color(0xFFF1D08E)
    val GoldDayFoot = Color(0xFFD9A95C)
    /** (0.37) "Hide and keep playing": a capsule of glass on the sky, and its edge. */
    val HideGlass = Color(0x24FFFFFF)
    val HideEdge = Color(0x47FFFFFF)
    /** (0.37) Done, the sound's capsule and its rule, the prayer's sign. */
    val DoneGlass = Color(0x29FFFFFF)
    val DoneEdge = Color(0x4DFFFFFF)
    val Pill = Color(0x6B120C1E)
    val PillEdge = Color(0x38FFFFFF)
    val PillRule = Color(0x4DFFFFFF)
    val Sign = Color(0xFFF6C97A)
    /** (0.37) The du'a's card: the night's own glass, dark enough for its words over the brightest light of any hour. */
    val Card = Color(0xF2070D18)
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

/** (0.38) Between the facts under a name (its time, the place): " · ", and in Arabic script the Arabic comma ("١٢:١٧ م، دبي"). */
internal fun factsSeparator(arabic: Boolean): String = if (arabic) "، " else " · "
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
    /** (0.37, debug builds' RING_SKY --ez bare true) Only the scene: no words, no buttons, no shade, for pictures of it. */
    @Volatile var bare = false
    /** (0.37, debug builds' RING_SKY --ei seed N) Added to the scene's seed: another day's weather over the same place. */
    @Volatile var seedOffset = 0L
    /** (16 December 2026, debug builds' RING_SKY --ei late N) The scene is whole N ms later than it is, as on a slow phone. */
    @Volatile var lateSkyMs = 0L
}

/**
 * (26 December 2026) What the system's bars and the display's cutouts take from the ringing window, a bar's own room also
 * while Android hides it: over the lock screen the navigation bar is hidden until the lock screen has gone, a moment after
 * the window's first frame, and Stop jumped up by its 48 dp when it came.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
internal val ringBars: WindowInsets @Composable get() = WindowInsets.safeDrawing.union(WindowInsets.systemBarsIgnoringVisibility)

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
 * @param remaining the time the sound has left ("2:41"), or null: (0.38) said to a screen reader, not written.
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
    insets: WindowInsets = ringBars,
    type: RingType = RingType.Chosen,
    controls: RingControls = RingControls.Chosen,
    /** (0.37) The digits the du'a's references are written in. */
    numerals: Numerals = Numerals.WESTERN,
    /**
     * (16 December 2026) The Adhan has ended, but the reply to its last words is still being read ([AdhanSay]): its words
     * stay, and the du'a waits for it.
     */
    wordsHold: Boolean = false,
    /**
     * (0.37) The user's own scene behind everything (RingScenery), given where the land's edge stands (a part of the
     * screen's height) and what to call when it is on the screen. Null (no place known): the screen's own drawn sky.
     */
    scenery: (@Composable (horizon: Float, wordsFoot: Float, onShown: () -> Unit) -> Unit)? = null,
    /** (0.37) The Adhan's words as the muezzin says them (LiveAdhanWords), over the sky; null: none (scenery only). */
    live: (@Composable () -> Unit)? = null,
    /**
     * (25 December 2026) The window's first Stop ([EarlyStop]) stands over this one: the buttons come in under it without
     * moving, and [onStopIn] says when they are whole and take touches.
     */
    stopThere: Boolean = false, onStopIn: () -> Unit = {},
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
    // the time, the place, the sound's line. The buttons come in with the scene (25 December 2026; they were last).
    // Still with "Remove animations": everything in place.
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
    // (0.37) The middle of the words.
    val wordsMid = remember { mutableFloatStateOf(0f) }
    // (0.37) With the user's scene: where its land's edge stands (a part of the screen's height), and the middle of the
    // Adhan's words over it (px; 0: none).
    val horizon = remember { mutableFloatStateOf(RING_HORIZON) }
    // (0.38) Where the words over the scene end (a part of the screen's height; 0 until measured): the Sun's highest
    // point stands under it ([RingSkyPlan.arcTop]).
    val wordsFoot = remember { mutableFloatStateOf(0f) }
    // (26 December 2026) And the whole of them, for the Moon to stand clear of ([RingSkyPlan.clearOfName]).
    val wordsBox = remember { mutableStateOf<RingWordsBox?>(null) }
    val liveMid = remember { mutableFloatStateOf(0f) }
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
    val sky = ui.sky
    val alarm = ui.alarm
    // How strongly the light is lit now, 0..1: its own breath, or the voice's ([voice]); read while drawing only.
    val light = remember(alarm) { { lightOf(time.floatValue, alarm, voiceLight.floatValue, voiceMix.floatValue) } }
    // (0.37) How loud the voice is now, as far as it is known, 0..1 (its own steady middle when it is not).
    val energy = remember { { val m = voiceMix.floatValue; (1f - m) * 0.55f + m * (0.20f + 0.80f * voiceLight.floatValue.coerceAtLeast(0f)) } }
    /** (0.37) How far through its own span of the entrance ([ENTRANCE]) part [i] is, 0..1. */
    fun span(i: Int): Float = ENTRANCE[i].let { (a, b) -> ((enter.value - a) / (b - a)).coerceIn(0f, 1f) }
    val stopIn by rememberUpdatedState(onStopIn)
    LaunchedEffect(Unit) {
        snapshotFlow { armed && span(E_CONTROLS) >= 1f }.first { it }
        // (Two frames on, so that it has been drawn whole.)
        withFrameNanos { }; withFrameNanos { }
        stopIn()
    }
    fun entered(i: Int): Float = easeOut(span(i))

    // (0.37) The du'a after the Adhan: it unfolds once the Adhan has ended, and then stays. (16 December 2026, the owner:
    // "When the adhan is finished is when you show this dua.") Never while it sounds: only once it has stopped by itself
    // or at its "Stop after" (RingPhase.ENDED), and the reply to its last words has had its time ([wordsHold]).
    // (A new sound that rings afresh closes it; so does one that is not a prayer's Adhan.)
    var duaOn by remember(ui.dua) { mutableStateOf(false) }
    LaunchedEffect(ui.dua, phase, wordsHold) {
        if (ui.dua && phase == RingPhase.ENDED && !wordsHold) { if (!duaOn) android.util.Log.i("NoorSay", "dua"); duaOn = true }
        else if (phase == RingPhase.RINGING) duaOn = false
    }
    val duaIn = remember { Animatable(0f) }
    LaunchedEffect(duaOn) { if (duaOn) duaIn.animateTo(1f, if (motion) spring(dampingRatio = 0.78f, stiffness = 55f) else snap()) else duaIn.snapTo(0f) }
    // (Where the card has no room under the words, a small phone, it takes their place: the words give way to it.)
    val duaCovers = remember { mutableFloatStateOf(0f) }
    // (0.37) The Adhan's words show while it rings, until the du'a comes; the shade round them comes and goes with them.
    // (16 December 2026) Ended, they stay while the reply to its last words is read ([wordsHold]), and then fade.
    val liveOn = live != null && !duaOn && (phase == RingPhase.RINGING || (phase == RingPhase.ENDED && wordsHold))
    val liveShade = animateFloatAsState(if (liveOn) 1f else 0f, tween(if (motion) 600 else 0), label = "liveShade")
    val liveAlpha = animateFloatAsState(if (liveOn) 1f else 0f, tween(if (motion) AdhanSay.FADE_MS.toInt() else 0), label = "liveAlpha")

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

        val scene = scenery != null
        if (scenery != null) {
            // (0.37, the owner approved the preview) The user's own scene of the moment, the whole screen (RingScenery).
            // Under it, on the very first frame, the screen's own sky of the moment, so it opens at once onto the hour's
            // colours, never onto the dark: the scene comes in over it as soon as it is on the screen, and if it never
            // is, this stays. (16 December 2026) The scene's own sky of the moment ([RingBase]: Asr opened on the
            // palette's deep dusk blue, which read as night), so the scene coming in is a sharpening, not another hour.
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val base = sky.base
                val lit = if (base == null) sky.moon?.let { moonLitPath(it, RingMoon.RADIUS.toPx()) } else null
                val l = size.height * horizon.floatValue
                onDrawBehind { if (base != null) drawRingBase(base, l) else drawRingSky(sky, l, lit, stars = true) }
            })
            SceneryHost(scenery, horizon, wordsFoot, liveMid, wordsBox)
            // (T.html, the approved preview) A soft shade where the words and the buttons are, so they read over the brightest
            // sky and the busiest land: at the top, round the Adhan's words while they show, and over the foot.
            if (!RingDebug.bare) Spacer(Modifier.fillMaxSize().drawWithCache {
                val h = size.height; val w = size.width
                val top = Brush.verticalGradient(0f to SCRIM.copy(alpha = 0.55f), 1f to Color.Transparent, startY = 0f, endY = h * 0.233f)
                val foot = Brush.verticalGradient(0f to SCRIM_FOOT.copy(alpha = 0f), 0.4f to SCRIM_FOOT.copy(alpha = 0.55f), 1f to SCRIM_FOOT.copy(alpha = 0.82f),
                    startY = h * 0.708f, endY = h)
                // (15 December 2026, the owner: a dark blotch in the middle of the sky) Lighter, and falling away so slowly it
                // has no edge to see: the words keep their own shadow. (16 December 2026: on a white veil it still showed as a
                // grey oval; lighter again, the words' own two-layer shade doing most of it, RingAdhanWords.)
                val rx = w * 0.72f; val ry = h * 0.24f
                val words = Brush.radialGradient(0f to SCRIM_WORDS.copy(alpha = 0.18f), 0.35f to SCRIM_WORDS.copy(alpha = 0.144f), 0.7f to SCRIM_WORDS.copy(alpha = 0.048f), 1f to SCRIM_WORDS.copy(alpha = 0f),
                    center = Offset(w / 2f, 0f), radius = rx)
                onDrawBehind {
                    drawRect(top, size = Size(w, h * 0.233f))
                    val k = liveShade.value
                    if (k > 0f && liveMid.floatValue > 0f) withTransform({ translate(0f, liveMid.floatValue); scale(1f, ry / rx, Offset(w / 2f, 0f)) }) {
                        drawRect(words, topLeft = Offset(0f, -rx), size = Size(w, 2f * rx), alpha = k)
                    }
                    drawRect(foot, topLeft = Offset(0f, h * 0.708f), size = Size(w, h * 0.292f))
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
            Canvas(Modifier.fillMaxSize().graphicsLayer {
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
                alpha = (settled + (1f - settled) * bloom) * (1f - 0.45f * leave)
                transformOrigin = TransformOrigin(0.5f, if (size.height > 0f) limb.floatValue / size.height else 1f)
                val k = 0.84f + 0.18f * alive
                scaleX = k * (1f + 0.30f * bloom); scaleY = k * (1f + 0.65f * bloom)
                translationY = earthShift()
            }) { drawRingGlow(sky, limb.floatValue) }
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = earthShift() }) { drawRingEarth(sky, limb.floatValue) }
            if (!alarm) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = entered(E_LINE) * (1f - leave); translationY = earthShift() }) { drawRingArc(progress(), limb.floatValue, rim = sky.rim, sun = sky.sunAlpha) }
            // An alarm rings: two rings of light leave the Earth's edge in its beat, one half a beat after the other, and
            // fade as they rise. (0.37) The Adhan: three, slower, in the light of the hour, as strong as the voice is loud,
            // so that the call is seen going out over the Earth. Each is one line drawn once; only its layer's size and
            // strength change.
            if (motion) {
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
            if (sky.sunAlpha > 0f) Spacer(Modifier.fillMaxSize().graphicsLayer {
                alpha = entered(E_SUN)
                translationY = (1f - easeOut(span(E_SUN))) * sunRise * (if (sky.rising) 1f else -1f) + earthShift()
            }.drawWithCache {
                val l = limb.floatValue
                val earth = earthPath(size.width, l)
                onDrawBehind { drawRingSun(sky, l, earth) }
            })

        }
        Layout(
            content = {
                val wordsMod = Modifier.layoutId("words").testTag("ring_words").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
                    .graphicsLayer { alpha = 1f - duaCovers.floatValue * duaIn.value.coerceIn(0f, 1f) }
                if (scene && !ui.alarm) SceneWords(ui, clock, wordsMod) { arrives(it) }
                else Words(ui, clock, snoozedAt.takeIf { phase == RingPhase.SNOOZED }, { snoozeOpen.value }, wide, short, type, wordsMod,
                    light, { if (motion) time.floatValue else -1f }) { arrives(it) }
                // (0.37) The Adhan's words as the muezzin says them, in the sky between the prayer's name and the buttons.
                if (live != null && (liveOn || liveAlpha.value > 0f)) Box(Modifier.layoutId("live").windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
                    .graphicsLayer { alpha = (1f - leave) * entered(E_LINE) * liveAlpha.value }) { live() }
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
                Box(Modifier.layoutId("foot").testTag("ring_foot").windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 24.dp, end = 24.dp, top = if (short) FOOT_TOP_SHORT else FOOT_TOP, bottom = if (short) 14.dp else 28.dp).widthIn(max = if (wide) 640.dp else 440.dp)
                    .graphicsLayer {
                        // (0.37) The buttons settle in on the Earth that has come up under them. (25 December 2026: first of
                        // all, no longer last: a hand reaches for Stop before the eye reads.)
                        // (16 December 2026: their strength is set on each drawing, not on a picture of the group. A
                        // layer drawn whole is cut to its own bounds, and while it came in the Stop's light, which
                        // reaches past them, stood in a hard-edged box.)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val x = span(E_CONTROLS)
                        alpha = (1f - leave) * easeOut(x)
                        translationY = if (stopThere) 0f else (1f - springOut(x)) * rise * 1.2f
                    }) {
                    Controls(ui, phase, wide, short, controls, time, remaining, { armed }, light, onStop, onSnooze, onHide, onDone)
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (RingDebug.bare) 0f else 1f },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val foot = measurables.first { it.layoutId == "foot" }.measure(loose)
            val limbY = constraints.maxHeight - foot.height
            // (0.33 review) The words never touch the status bar: a clear gap under it, and under 24 dp where a window
            // reports no bar at all. (0.35 review: at the largest text on a small phone the words stood a few pixels under
            // the clock in the bar: a little air under it, [BAR_AIR], before anything.) (0.37) Nothing else stands at the
            // top: "Hide and keep playing" is in the group of buttons at the foot.
            val bar = insets.getTop(this).coerceAtLeast(MIN_BAR.roundToPx()) + BAR_AIR.roundToPx()
            val wordsM = measurables.first { it.layoutId == "words" }
            val words = wordsM.measure(loose.copy(maxHeight = Constraints.Infinity))
            val top = (bar + (if (short) BAR_GAP_SHORT else BAR_GAP).roundToPx()).toFloat()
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
            val anchored = if (scene && !ui.alarm) top + SCENE_WORDS_TOP.toPx() else top + (constraints.maxHeight - top) * ANCHOR
            val y = anchored.coerceAtMost(floorAsAlarm - tall - unopened * fit).coerceAtMost(floor - tall).coerceAtLeast(top).roundToInt()
            limb.floatValue = limbY.toFloat()
            // (0.37) The scene's land stands where the approved preview has it, and always over the buttons.
            horizon.floatValue = minOf(RING_HORIZON, (limbY - HORIZON_OVER_FOOT.toPx()) / constraints.maxHeight).coerceAtLeast(0.45f)
            // (0.37) The Adhan's words: their top where the preview has it ([LIVE_TOP] of the screen), under the prayer's
            // name; on a short screen, up to the name, and never down onto the buttons.
            val liveP = measurables.firstOrNull { it.layoutId == "live" }?.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth))
            var liveY = 0
            if (liveP != null) {
                val under = (y + tall + LIVE_GAP.toPx()).roundToInt()
                liveY = maxOf(under, (constraints.maxHeight * LIVE_TOP).roundToInt())
                val most = (limbY - LIVE_GAP.toPx() - liveP.height).roundToInt()
                if (liveY > most) liveY = maxOf(under - LIVE_GAP.roundToPx(), most)
                liveMid.floatValue = liveY + liveP.height * 0.42f
            }
            wordsMid.floatValue = y + tall / 2f
            if (scene) wordsFoot.floatValue = (y + tall) / constraints.maxHeight
            // (An alarm's with "Snoozed until" open, as they are placed: the sky stands still when it is snoozed.)
            if (scene) wordsBox.value = RingWordsBox(y.toFloat() / constraints.maxHeight, (y + tall + unopened * fit) / constraints.maxHeight,
                words.width * fit / 2f / constraints.maxWidth)
            // (0.37) The du'a's card: in the sky between the words and the Earth's edge; where that leaves it too little room
            // (a small phone, a phone lying down), from under the status bar to the edge, the words giving way to it.
            val duaM = measurables.firstOrNull { it.layoutId == "dua" }
            var dua: androidx.compose.ui.layout.Placeable? = null
            var duaY = 0
            // (0.37 review, the owner's mock) With the du'a: the words stay in sight, drawn smaller ([DUA_WORDS_LEAST] at
            // least) and moved up under the bar, and the card stands on the group of buttons, under half the screen
            // ([DUA_MOST_PART]), every word of it in sight at the usual text size. Its words scroll inside it when they need
            // more (the largest text); it does not grow. Where even the smallest words leave it too little room (a phone
            // lying down), it rises over them and they give way.
            var wordsK = 1f
            var wordsY = y
            if (duaM != null) {
                val gap = DUA_GAP.roundToPx()
                // (Like the owner's mock: over the land, down to just above the line under the edge.)
                val bottom = limbY + ((if (short) FOOT_TOP_SHORT else FOOT_TOP) - DUA_ABOVE_FOOT).roundToPx()
                val most = (constraints.maxHeight * DUA_MOST_PART).roundToInt()
                val least = (words.height * fit * DUA_WORDS_LEAST).roundToInt()
                val room = bottom - top.roundToInt() - gap - least
                val cap = if (room >= DUA_LEAST.roundToPx()) minOf(room, most) else minOf(bottom - top.roundToInt(), maxOf(most, DUA_LEAST.roundToPx()))
                val w = minOf(constraints.maxWidth - 2 * DUA_SIDE.roundToPx(), DUA_MOST_WIDE.roundToPx()).coerceAtLeast(0)
                dua = duaM.measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = cap.coerceAtLeast(0)))
                duaY = bottom - dua.height
                val covers = room < DUA_LEAST.roundToPx()
                duaCovers.floatValue = if (covers) 1f else 0f
                if (!covers) {
                    // (As the card comes, the words go up and become smaller with it: one movement.)
                    val k = ((duaY - gap - top) / (words.height * fit)).coerceIn(DUA_WORDS_LEAST, 1f)
                    val d = duaIn.value.coerceIn(0f, 1f)
                    val toY = if (y + words.height * fit * k <= duaY - gap) y.toFloat() else top
                    wordsK = 1f + (k - 1f) * d
                    wordsY = (y + (toY - y) * d).roundToInt()
                }
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                liveP?.place(0, liveY)
                val wk = fit * wordsK
                if (wk < 1f) words.placeWithLayer((constraints.maxWidth - words.width) / 2, wordsY) { scaleX = wk; scaleY = wk; transformOrigin = TransformOrigin(0.5f, 0f) }
                else words.place((constraints.maxWidth - words.width) / 2, wordsY)
                foot.place((constraints.maxWidth - foot.width) / 2, limbY)
                dua?.place((constraints.maxWidth - dua.width) / 2, duaY)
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
            hero -> MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium, fontSize = grown(type.name * k, 1.15f), lineHeight = grown(type.name * k * 1.14f, 1.15f)).tight(ui.title, (-0.02).em)
            // (Lying down, an alarm's name stands beside its time: a little larger than the rest is drawn there, so it still leads.)
            else -> MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = grown(type.label * (if (wide) 0.75f else k)), lineHeight = grown(type.label * (if (wide) 0.75f else k) * (if (arabic) 1.5f else 1.18f)),
                lineBreak = LineBreak.Heading).tight(ui.title, (-0.01).em)
        }
        Text(ui.title, style = style, color = Sky.OnSky, textAlign = if (wide) TextAlign.Start else TextAlign.Center, maxLines = if (hero) 1 else if (wide) 2 else 3, overflow = TextOverflow.Ellipsis,
            modifier = m.arrives(E_NAME).semantics { heading(); contentDescription = ui.spoken })
    }
    val size = (if (hero) type.clock * (if (wide) 0.8f else k) else type.alarmClock * k)
    // (A prayer's time is a line under its name and grows a little with the text size; an alarm's is already as large as
    // the screen allows. Set in dp, so that no curve of Android's for large text makes them smaller instead.)
    val most = if (hero) 1.2f else 1f
    val clockStyle = MaterialTheme.typography.displayLarge.merge(figures(arabic)).copy(fontSize = grown(size, most), lineHeight = grown(size * 1.12f, most), fontWeight = FontWeight.Light)
    val markerStyle = MaterialTheme.typography.titleLarge.copy(fontSize = grown(size * (if (hero) 0.4f else 0.3f), most), fontWeight = FontWeight.Normal)
    val time: @Composable (Modifier) -> Unit = { m ->
        // (Snoozed, the time it rings again takes the time now's place: the one dissolves into the other.)
        Crossfade(snoozedAt, m.arrives(E_TIME), tween(if (motion) 360 else 0), label = "clock") { until ->
            (until ?: clock())?.let { ClockText(it, clockStyle, Sky.OnSky, markerStyle = markerStyle, markerColor = Sky.OnSkySecondary, tight = (if (hero) -0.01 else -0.025).em) }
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
            FactsLine(ui.facts.take(1), style, Sky.OnSkySecondary, center = true, separator = factsSeparator(arabic))
            FactsLine(ui.facts.drop(1), style, Sky.OnSkySecondary, center = true, separator = factsSeparator(arabic))
        } else if (ui.facts.isNotEmpty()) FactsLine(ui.facts, style, Sky.OnSkySecondary, m.arrives(E_FACTS), center = true, separator = factsSeparator(arabic))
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
                Spacer(Modifier.matchParentSize().graphicsLayer {
                    val t = spin()
                    rotationZ = if (t < 0f) 0f else t * 1.5f
                    alpha = 0.22f + 0.38f * light()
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
    light: () -> Float, onStop: () -> Unit, onSnooze: () -> Unit, onHide: () -> Unit, onDone: () -> Unit,
) {
    val motion = LocalAmbientMotion.current
    val ringing = phase == RingPhase.RINGING || phase == RingPhase.LEAVING
    // (0.35 review) Snoozed, nothing stays: "Snoozed until" is said over the time, and the screen goes in a moment.
    val shown by animateFloatAsState(if (ringing) 1f else 0f, tween(if (motion) 260 else 0), label = "controls")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // (An alarm has no line of its own: it has no end to count to. The room is the Earth's edge's, which falls away to the sides.)
        SoundLine(ui, phase, time, remaining)
        Spacer(Modifier.height(if (ui.alarm && wide) 30.dp else if (ui.alarm) 18.dp else 17.dp))
        Box(contentAlignment = Alignment.Center) {
            // (Out of sight they are out of reach too: not touched, not read out.)
            val live = phase == RingPhase.RINGING
            // (One after the other, never both half there: what goes is gone by the half-way point, what comes begins there,
            // rising the last few dp into its place.)
            fun Modifier.goes(f: () -> Float, live: Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = ((f() - 0.5f) * 2f).coerceIn(0f, 1f) }.then(if (live) Modifier else Modifier.clearAndSetSemantics { })
            val stopHeight = if (wide) STOP_HEIGHT_WIDE else if (short) STOP_HEIGHT_SHORT else STOP_HEIGHT
            val pair = style == RingControls.PAIR
            // (0.37, the owner's coordinator: "Stop primary and Snooze secondary"; and "why is one button on the top of the
            // screen and the other is on the bottom?") The buttons are one group at the foot, under the thumb. Stop is
            // always the large gold button, the one the thumb finds. Above it, apart, a pane of glass with its own sign,
            // a little narrower and lower, to be chosen rather than hit: an alarm's Snooze, or the Adhan's "Hide and keep
            // playing" (at the top in 0.35 and 0.36). Lying down, the two side by side. (0.35 had an alarm's the other way
            // round: the gold one snoozed.) The volume keys still snooze an alarm that has Snooze.
            val stopWord = stringResource(R.string.adhan_screen_stop)
            val second: (@Composable (Modifier) -> Unit)? = when {
                !ui.alarm -> { m ->
                    // (0.37, the approved preview: glass, no arrow.)
                    GlassChoice(stringResource(R.string.adhan_screen_close), onHide, armed, live, if (wide || pair) stopHeight else HIDE_HEIGHT, stopHeight, m.goes({ shown }, live),
                        sign = null, tag = "ring_hide", textSize = 14.5f)
                }
                ui.snoozeLabel != null -> { m ->
                    GlassChoice(ui.snoozeLabel, onSnooze, armed, live, if (wide || pair) stopHeight else SNOOZE_HEIGHT, stopHeight, m.goes({ shown }, live), sign = Icons.Rounded.Snooze, tag = "ring_snooze")
                }
                else -> null
            }
            val orb = style == RingControls.ORB && !wide
            val halo = style == RingControls.GLOW || style == RingControls.ORB
            val first: @Composable (Modifier) -> Unit = { m ->
                GoldButton(stopWord, onStop, armed, if (orb) ORB_SIZE else stopHeight, m.goes({ shown }, live),
                    enabled = live, sky = ui.sky, halo = if (halo) ({ light() * ((shown - 0.5f) * 2f).coerceIn(0f, 1f) }) else null, round = orb,
                    tag = "ring_stop", sign = Icons.Rounded.Stop)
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
                snooze?.let { it(Modifier.fillMaxWidth(if (ui.alarm) SNOOZE_WIDTH else HIDE_WIDTH)); Spacer(Modifier.height(if (orb) SNOOZE_GAP + 8.dp else if (ui.alarm) SNOOZE_GAP else HIDE_GAP)) }
                stop(if (orb) Modifier.size(ORB_SIZE) else Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
            }
            // (0.37) Done stands where Stop stood, at the foot of the group.
            if (phase == RingPhase.ENDED) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (pair || wide) 0.dp else 6.dp).height(if (orb) ORB_SIZE else stopHeight).fillMaxWidth(),
                contentAlignment = Alignment.Center) {
                GlassButton(stringResource(R.string.done), onDone, armed, Modifier.widthIn(max = 440.dp).fillMaxWidth().graphicsLayer { comes(shown) })
            }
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
 * "Makkah Adhan" on a capsule of glass, with small bars of gold that move while it sounds: that something plays,
 * which voice (0.38: and, to a screen reader, for how much longer) (0.33 review: the voice is named as a voice, so that "Makkah" is not read as a
 * place under "Dubai"). (0.37, the approved preview) Once it has played to its end it is gone: the du'a and Done are all
 * there is then (the owner: no "Adhan finished"); its room stays, so nothing under it moves.
 */
@Composable
private fun SoundLine(ui: RingUi, phase: RingPhase, time: androidx.compose.runtime.FloatState, remaining: () -> String?) {
    val style = MaterialTheme.typography.titleSmall.copy(fontSize = grown(13f), lineHeight = grown(18f), fontWeight = FontWeight.Medium).merge(figures(isArabicUi()))
    val playing = phase == RingPhase.RINGING || phase == RingPhase.LEAVING
    Box(Modifier.heightIn(min = if (ui.alarm) 0.dp else PILL_HEIGHT), contentAlignment = Alignment.Center) {
        if (ui.alarm || !playing) return@Box
        // (0.38) A sound without a name: nothing to write, so no capsule; the time left is still said.
        if (ui.sound == null) { SpokenLeft(remaining); return@Box }
        Row(Modifier.heightIn(min = PILL_HEIGHT).widthIn(min = PILL_WIDTH).clip(CircleShape).background(RingInk.Pill).border(0.6.dp, RingInk.PillEdge, CircleShape)
            .padding(start = 15.dp, end = 18.dp).semantics(mergeDescendants = true) { }.testTag("ring_pill"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(width = 13.dp, height = 12.dp).clearAndSetSemantics { }) {
                val t = time.floatValue
                val w = 1.9.dp.toPx(); val gap = (size.width - 4 * w) / 3f
                for (i in 0 until 4) {
                    // (Still, the bars stand at four heights; alive, each rises and falls in its own time.)
                    val h = if (t < 0f) BARS[i] else 0.3f + 0.7f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (t / (0.62f + 0.13f * i) + i * 0.3f)))
                    drawRoundRect(RingInk.Sign, Offset(i * (w + gap), (size.height - size.height * h) / 2f), Size(w, size.height * h), CornerRadius(w / 2f))
                }
            }
            Spacer(Modifier.width(7.dp))
            ui.sound.let { Text(if (ui.adhan) stringResource(R.string.ring_voice_adhan, it) else it, style = style, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
            SpokenLeft(remaining)
        }
    }
}

/**
 * The time left, the one thing that changes by the second: composed again alone. (0.38) Said to a screen reader ("2:41
 * left"), no longer written: the capsule says only what sounds, "Makkah Adhan" (as Samsung's Clock and Apple's alarm
 * screens show no countdown). Until 0.37 "−2:41" stood after the name.
 */
@Composable
private fun SpokenLeft(remaining: () -> String?) {
    val left = remaining() ?: return
    val spoken = stringResource(R.string.ring_left, left)
    Box(Modifier.size(1.dp).semantics { contentDescription = spoken })
}

/**
 * (0.35) The second choice: a pane of glass above the gold button and apart from it, a little narrower and lower, so that
 * a thumb feeling for the gold one does not land on it (0.37: an alarm's Snooze, the gold button being Stop). Its words keep
 * to one line: without the [sign] when they need its room, then a little smaller; only past that on two (0.35 review:
 * in the largest text on a small phone it grew taller than the gold one). Never taller than the gold button ([most]).
 */
@Composable
private fun GlassChoice(label: String, onClick: () -> Unit, armed: () -> Boolean, enabled: Boolean, height: Dp, most: Dp, modifier: Modifier = Modifier,
                        sign: androidx.compose.ui.graphics.vector.ImageVector? = null, tag: String, textSize: Float = 17f) {
    val icon = sign != null
    val source = remember { MutableInteractionSource() }
    val early = remember { EarlyPress() }
    val tap = withTick(onClick)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = MaterialTheme.typography.titleLarge.copy(fontSize = grown(textSize), lineHeight = grown(textSize * 1.3f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    BoxWithConstraints(modifier.heightIn(min = minOf(height, most), max = most).pressScale(source).clip(CircleShape).background(RingInk.HideGlass).border(0.76.dp, RingInk.HideEdge, CircleShape)
        .earlyPress(early, armed).clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = enabled && armed() && !early.on, role = Role.Button) { tap() }
        .padding(horizontal = 18.dp, vertical = 6.dp).testTag(tag),
        contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val fit = remember(label, room, base, density, icon) {
            fun wide(size: Float) = measurer.measure(label, base.copy(fontSize = size.sp, lineHeight = (size * 1.26f).sp), maxLines = 1, softWrap = false).size.width
            val full = base.fontSize.value
            val sign = with(density) { (SNOOZE_SIGN + SNOOZE_SIGN_GAP).roundToPx() }
            // (26 December 2026: the least size is measured as [grown] measures, in dp. It was 14 sp: at a text size of 1.4 and more
            // larger than the words' own, so words too long for one line were set larger, and cut: "Hide and kee…".)
            val least = minOf(full, with(density) { SNOOZE_LEAST.toSp() }.value)
            when {
                icon && wide(full) + sign <= room -> SnoozeFit(true, full, 1)
                wide(full) <= room -> SnoozeFit(false, full, 1)
                else -> {
                    var v = full
                    while (v > least && wide(v) > room) v = (v - 0.5f).coerceAtLeast(least)
                    if (wide(v) <= room) SnoozeFit(false, v, 1) else SnoozeFit(false, least, 2)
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
private val SNOOZE_LEAST = 14.dp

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
            val most = grown(19f)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (sign != null && !round) { Icon(sign, null, tint = RingInk.OnGold, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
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
    Box(modifier.heightIn(min = STOP_HEIGHT).pressScale(source).clip(CircleShape).background(RingInk.DoneGlass).border(0.76.dp, RingInk.DoneEdge, CircleShape)
        .earlyPress(early, armed).clickable(source, androidx.compose.material3.ripple(color = Color.White), enabled = armed() && !early.on, role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Check, null, tint = Sky.OnSky, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleLarge.copy(fontSize = grown(18f), fontWeight = FontWeight.SemiBold), color = Sky.OnSky, maxLines = 1, softWrap = false)
        }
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

/** (0.37) The user's scene, composed again only when where its land's edge stands moves. */
@Composable
private fun SceneryHost(scenery: @Composable (Float, Float, () -> Unit) -> Unit, horizon: androidx.compose.runtime.MutableFloatState,
                        wordsFoot: androidx.compose.runtime.MutableFloatState, words: androidx.compose.runtime.MutableFloatState,
                        box: androidx.compose.runtime.State<RingWordsBox?>) {
    // (16 December 2026) Where the Adhan's words stand, so the sky eases its light behind them (RingScenery, LocalRingWords).
    androidx.compose.runtime.CompositionLocalProvider(LocalRingWords provides words, LocalRingWordsBox provides box) { scenery(horizon.floatValue, wordsFoot.floatValue) { } }
}

/**
 * (0.37, the approved preview) A prayer's words over its scene: its sign in gold, its name, and on one line under it the
 * time and the place; all of it small and high under the status bar, so the sky is the screen, and each with a soft shadow
 * of the night so it reads over any sky.
 */
@Composable
private fun SceneWords(ui: RingUi, clock: () -> Pair<String, String?>?, modifier: Modifier, arrives: Modifier.(Int) -> Modifier) {
    val arabic = isArabicUi()
    val d = LocalDensity.current.density
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC14081E), Offset(0f, 0.76f * d), 8.4f * d)
    Column(modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // (0.38, the owner's review of 15 Dec: "two suns", the sign of the Sun over "Dhuhr" and the scene's own Sun behind
        // the name.) Over the scene the sky itself shows the hour: no sign. The Sun's highest point stands under the words
        // ([RingSkyPlan.arcTop]), so no name is ever written over its disc.
        val style = if (arabic) MaterialTheme.typography.headlineLarge.copy(fontFamily = Kufi, lineBreak = com.noor.app.ui.theme.KufiBreak, fontWeight = FontWeight.Normal,
            fontSize = grown(30f, 1.15f), lineHeight = grown(42f, 1.15f), shadow = shadow)
        else MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = grown(32f, 1.15f), lineHeight = grown(38f, 1.15f), shadow = shadow)
        Text(ui.title, style = style, color = Sky.OnSky, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.arrives(E_NAME).semantics { heading(); contentDescription = ui.spoken })
        val time = clock()?.let { (t, m) -> if (m == null) t else "$t $m" }
        FactsLine(listOfNotNull(time) + ui.facts, MaterialTheme.typography.bodyLarge.merge(figures(arabic)).copy(fontSize = grown(15.2f), lineHeight = grown(if (arabic) 26f else 21f), shadow = shadow),
            Color.White.copy(alpha = 0.92f), Modifier.arrives(E_TIME).padding(top = 2.dp), center = true, separator = factsSeparator(arabic))
    }
}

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
/** (0.37) The entrance's parts, and the span of it ([ENTER_MS], 0..1) each takes: the scene and the buttons first (25 December 2026), then the words. */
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
    0.00f to 0.30f, // the buttons, together
)
/** (0.37) Out quickly, settling slowly. */
internal fun easeOut(x: Float): Float { val y = 1f - x.coerceIn(0f, 1f); return 1f - y * y * y }
/** (0.37) A soft spring (closed form, so that every part can read it while drawing): it overshoots by about 5% and settles. */
internal fun springOut(x: Float): Float { val t = x.coerceIn(0f, 1f); return if (t >= 1f) 1f else 1f - kotlin.math.exp(-5.2f * t) * kotlin.math.cos(6.4f * t) * (1f - t) }
/** (0.37) The Adhan's breath when its voice is not known, and the time its rings of light take to rise, in seconds. */
private const val BREATH = 5.2f
private const val VOICE_WAVE = 5.6f
/** (0.37) The du'a's card: its least height under the words before it takes their place, its gaps, its widest. */
private val DUA_LEAST = 150.dp
/** (0.37 review) The most of the screen's height the du'a's card takes: half. */
private const val DUA_MOST_PART = 0.5f
/** (0.37 review) The least the words are drawn while the du'a's card is there, of their size (they stay in sight). */
private const val DUA_WORDS_LEAST = 0.45f
private val DUA_GAP = 8.dp
/** (0.37 review) The air over the foot's first line (its top padding), and how much of it the du'a's card leaves free. */
private val FOOT_TOP = 28.dp
private val FOOT_TOP_SHORT = 20.dp
private val DUA_ABOVE_FOOT = 8.dp
private val DUA_SIDE = 10.dp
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
/**
 * (0.37, the approved preview) "Hide and keep playing": its height (the preview's 44 dp made the 48 dp a touch needs),
 * its width against Stop's, and the gap under it. (Stop keeps 0.35's size, 72 dp at the least, `RingScreenTest`.)
 */
internal val HIDE_HEIGHT = 48.dp
private const val HIDE_WIDTH = 0.70f
private val HIDE_GAP = 17.dp
/** (0.37) The sound's capsule over the buttons. */
private val PILL_HEIGHT = 35.dp
private val PILL_WIDTH = 198.dp
private val BARS = floatArrayOf(0.27f, 0.67f, 1f, 0.47f)
/** (0.37, the approved preview) The user's scene's land edge, a part of the screen's height, and the least it stands over the buttons. */
internal const val RING_HORIZON = 0.675f
private val HORIZON_OVER_FOOT = 16.dp
/** (0.37) The prayer's name under the status bar, over the scene, and the Adhan's words: their top (of the screen's height) and gap. */
private val SCENE_WORDS_TOP = 22.dp
internal const val LIVE_TOP = 0.292f
private val LIVE_GAP = 12.dp
/** (0.37, the approved preview) The shades over the scene: at the top, round the Adhan's words, over the foot. */
private val SCRIM = Color(0xFF0E0A22)
private val SCRIM_WORDS = Color(0xFF100820)
private val SCRIM_FOOT = Color(0xFF0A0610)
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
