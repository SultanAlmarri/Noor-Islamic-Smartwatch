package com.noor.app.ui.opening

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.sky.RealSky
import com.noor.app.ui.theme.Sky
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * How Minhad comes in (0.14; the star's birth since 0.27).
 *
 * - [FULL]: the evening star. The launch screen is the dusk with Minhad's crescent and, where its star belongs, only a
 *   spark of light (`ic_splash_launch`). The app takes it over without a cut and the star is born out of the spark: it
 *   brightens, opens as one small square that parts into the khatam's two squares as it grows, its points sharpen to
 *   the mark's, and a glint runs out along them ([MarkStar.at]); the mark is whole. Then, as in 0.14 and 0.25, the
 *   Earth's edge has risen with the dawn under it, the star's light leaves for the place of the Sun in the sky behind,
 *   the mark dissolves, and the dusk opens from there like an iris onto the home screen, where meanwhile the sky runs
 *   from the start of the current prayer's time to this moment (the sweep of 0.9.6), the place, the prayer and the
 *   countdown settle into the sky, the day's times come up one after another and the tab bar rises. Two seconds; the
 *   veil is gone at 1.44 s; a touch anywhere finishes it at once.
 * - [BRIEF]: the star is born in a third of a second and the launch screen dissolves (a start while Minhad was
 *   already running, and the first run, where the welcome page has its own sunrise).
 * - [FADE]: "Remove animations": the launch screen only fades out; nothing moves.
 * - [NONE]: nothing at all: the activity was only rebuilt (language, theme, rotation) and there was no launch screen.
 */
enum class OpeningMode { NONE, FADE, BRIEF, FULL }

/** The opening's timetable, in milliseconds from the moment the launch screen hands over. */
object Opening {
    /** (0.27) The star is born out of the launch screen's spark ([MarkStar.at]): the mark is whole from here. */
    const val STAR_MS = MarkStar.BIRTH_MS.toInt()
    /** The star's light gathers round it, then leaves it for the Sun. */
    const val GLOW_AT = 480
    const val GLOW_MS = 880
    /** (0.25) The Earth's edge rises into the foot of the screen with the dawn behind it (on the star's clock). */
    const val DAWN_AT = 240
    const val DAWN_MS = 560
    /** The mark dissolves into the light. */
    const val MARK_FADE_AT = 660
    const val MARK_FADE_MS = 340
    /** The light leaves the star for the place of the Sun in the sky behind. */
    const val TRAVEL_AT = 600
    const val TRAVEL_MS = 600
    /** The dusk opens. */
    const val IRIS_AT = 720
    const val IRIS_MS = 720
    /**
     * Where the clock may wait for the real sky's first picture, before the star's light gathers and leaves. The
     * star's birth and the dawn run on their own clock meanwhile ([OpeningState.starMs]), so a wait shows the mark
     * whole and at rest over the risen dawn, never a frozen glint; nothing on the opening's own clock moves before it.
     */
    const val HOLD_AT = GLOW_AT
    /** From here the veil is gone and touches reach the home screen. */
    const val VEIL_END = IRIS_AT + IRIS_MS
    /**
     * The sky's own sweep starts as the star's light gathers (after any wait for the sky's first picture), so that the
     * scene is already coming up behind the veil where the dusk opens; it takes this long (by how far the Sun has to run).
     */
    const val SKY_AT = HOLD_AT + 20
    const val SKY_MIN_MS = 1150
    const val SKY_MAX_MS = 1300
    /** The place, the prayer and the countdown settle into the sky, one after another. */
    const val HEADER_AT = 760
    /** The date and the day's times come up, one after another. */
    const val PANEL_AT = 960
    /** One step of a cascade, and how long each piece takes to settle. */
    const val STEP_MS = 55
    const val RISE_MS = 520
    /** The tab bar rises. */
    const val TAB_AT = 880
    const val FULL_MS = SKY_AT + SKY_MAX_MS + 60
    /** [OpeningMode.BRIEF]: the star is born in this long, and the launch screen dissolves from [BRIEF_OUT_AT]. */
    const val BRIEF_STAR_MS = 300
    const val BRIEF_OUT_AT = 240
    const val BRIEF_MS = 560
    /** [OpeningMode.FADE]: the launch screen fades out, and nothing moves. */
    const val FADE_MS = 360

    /** When Noor comes back after this long in the background, the home screen comes in again (without the veil). */
    const val RETURN_AFTER_MS = 15 * 60_000L
    /** How long the dusk may wait, closed, for the real sky's first picture (ms). */
    const val HOLD_MAX_MS = 700f
    /** Without the veil there is nothing to wait for: the home screen's parts come in this much earlier. */
    const val NO_VEIL_LEAD_MS = 700

    /** Quick off the mark, a long soft landing: things arrive, they do not bounce. */
    val Settle: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** Once per process: a cold start opens in full; a later start of the activity gets the brief one. */
    @Volatile var playedInThisProcess = false

    /**
     * What a start of the activity gets. [home]: it starts on the home screen (not on the welcome page). [restored]:
     * the activity is being rebuilt from its saved state (language, theme, rotation), when Android shows no launch
     * screen unless the process itself is new.
     */
    fun modeAtStart(animations: Boolean, home: Boolean, restored: Boolean = false): OpeningMode {
        val first = !playedInThisProcess
        playedInThisProcess = true
        return when {
            !first && restored -> OpeningMode.NONE
            !animations -> OpeningMode.FADE
            first && home -> OpeningMode.FULL
            else -> OpeningMode.BRIEF
        }
    }

    /** Whether the home screen comes in again when Noor returns from the background. */
    fun replaysOnReturn(awayMs: Long, animations: Boolean, onHome: Boolean): Boolean = animations && onHome && awayMs >= RETURN_AFTER_MS

    /** The sweep's length: longer for a longer run of the sky ([start] and [now] are fractions of the day). */
    fun skyMs(start: Float, now: Float): Int = (SKY_MIN_MS + (SKY_MAX_MS - SKY_MIN_MS) * ((now - start) / 0.2f).coerceIn(0f, 1f)).toInt()
}

/**
 * The opening as the screens see it: one clock, started when the launch screen hands over, from which every part
 * takes its own share with [part]. Read [part] in a draw or layer block, so the opening redraws and never recomposes.
 */
@Stable
class OpeningState(mode: OpeningMode = OpeningMode.NONE, veil: Boolean = true) {
    var mode by mutableStateOf(mode)
        private set
    /** The dusk veil over the screen (a cold start); without it only the home screen's own parts come in (a return). */
    var veil by mutableStateOf(veil)
        private set
    /** The home screen is the page on show (told by the app's frame; a return replays the opening only there). */
    @Volatile var onHome = false
    /** Counts the openings, so each part can start again with each. */
    var run by mutableIntStateOf(0)
        private set
    private val elapsed = mutableFloatStateOf(0f)
    /** The star's own clock: it runs on while the opening's waits for the sky's first picture ([Opening.HOLD_AT]). */
    private val starClock = mutableFloatStateOf(0f)
    private var started by mutableStateOf(false)
    /** A touch asked for the end: the rest runs at eight times the speed, so nothing cuts. */
    var skipped by mutableStateOf(false)
        private set
    /** Where the launch screen drew Noor's mark, in the window's pixels (null: the middle of the screen). */
    var mark: Rect? by mutableStateOf(null)
    /** Where the light goes and the dusk opens from: the Sun of the home screen's sky, told by the home screen (px). */
    var focus: Offset? by mutableStateOf(null)
    private var skyRun = -1
    /**
     * (25 December 2026) The launch screen still covers the app: from the activity's start ([cover]) until its first real
     * frame is let onto the screen ([uncover]). Without an activity's launch screen (tests, previews): never.
     */
    private var covered by mutableStateOf(false)
    private var launched = false
    /** That frame is on the screen. */
    private var shown by mutableStateOf(true)
    fun cover() { launched = true; covered = true }
    /** [shown]: false where Android will say when the frame is on the screen ([firstFrameShown]). */
    fun uncover(shown: Boolean = true) { this.shown = shown; covered = false }
    fun firstFrameShown() { shown = true }
    /**
     * (25 December 2026) After a start, what stands behind the closed veil is made with the first frame but drawn only once
     * the launch screen has been handed over ([afterHandOver]): nobody sees it before, and drawing it for the first time (the
     * land's shapes, their shaders) kept the main thread waiting for most of the 2 seconds Android gives ([LaunchScreenStays]).
     */
    var drawsBehind by mutableStateOf(true)
        private set
    /** (25 December 2026) How many pages on show have nothing real to show yet ([LaunchScreenStays]); read as each frame is about to be drawn. */
    internal var pending = 0
    private var waitsSince = 0L
    /** Whether the launch screen stays for such a page at [now]: for [STAYS_AT_MOST_MS] at most, so that one that cannot come does not keep the whole app behind it. */
    fun waitsForPage(now: Long): Boolean {
        if (pending == 0) return false
        if (waitsSince == 0L) waitsSince = now
        return now - waitsSince < STAYS_AT_MOST_MS
    }

    val totalMs: Int get() = when (mode) {
        OpeningMode.FULL -> Opening.FULL_MS; OpeningMode.BRIEF -> Opening.BRIEF_MS; OpeningMode.FADE -> Opening.FADE_MS; OpeningMode.NONE -> 0
    }
    val elapsedMs: Float get() = elapsed.floatValue

    /** Where the star's birth is ([MarkStar.at]'s clock); read it in a draw block. Past the birth: the mark's star. */
    val starMs: Float get() = when (mode) {
        OpeningMode.FULL -> starClock.floatValue
        OpeningMode.BRIEF -> elapsed.floatValue * (MarkStar.BIRTH_MS / Opening.BRIEF_STAR_MS)
        else -> MarkStar.SETTLED_MS
    }
    // (Derived: who reads these is told when they turn, not at every frame of the clock they are worked out from.)
    /** Something is still moving. */
    val active: Boolean by derivedStateOf { this.mode != OpeningMode.NONE && elapsed.floatValue < totalMs }
    /** The home screen's parts are coming in (place, countdown, times, sky). */
    val arriving: Boolean by derivedStateOf { this.mode == OpeningMode.FULL && elapsed.floatValue < totalMs }
    /** The veil is on the screen (and takes the touches). */
    val veiled: Boolean by derivedStateOf {
        this.veil && this.mode != OpeningMode.NONE && elapsed.floatValue < (if (this.mode == OpeningMode.FULL) Opening.VEIL_END else totalMs)
    }

    /** 0 → 1 over [durationMs] from [startMs] of a full opening, eased; 1 when there is none. */
    fun part(startMs: Int, durationMs: Int, easing: Easing = Opening.Settle): Float {
        if (mode != OpeningMode.FULL) return 1f
        return easing.transform(((elapsed.floatValue - startMs) / durationMs).coerceIn(0f, 1f))
    }

    /** As [part], on the star's clock (which does not wait for the sky's first picture). */
    fun starPart(startMs: Int, durationMs: Int, easing: Easing = Opening.Settle): Float {
        if (mode != OpeningMode.FULL) return 1f
        return easing.transform(((starClock.floatValue - startMs) / durationMs).coerceIn(0f, 1f))
    }

    /** The launch screen has gone (or there was none): the clock may run. */
    fun start() { started = true; drawsBehind = true }

    /** A touch: finish now. */
    fun skip() { if (active) skipped = true }

    /**
     * Sets an opening up from its beginning. After a cold start its clock waits for [start] (the launch screen's
     * hand-over); with [now] it runs at once (Noor returns after a long while: the home screen comes in again).
     */
    fun begin(mode: OpeningMode, veil: Boolean = true, now: Boolean = false) {
        this.mode = mode; this.veil = veil
        elapsed.floatValue = 0f; starClock.floatValue = 0f; skipped = false; started = now
        drawsBehind = com.noor.app.ThrowStart.draw || now || !covered || !veil || mode == OpeningMode.NONE
        run++
    }

    /** The sky's sweep belongs to an opening once (the home screen may be left and come back while it runs). */
    fun claimSky(): Boolean { if (mode != OpeningMode.FULL || skyRun == run) return false; skyRun = run; return true }

    private suspend fun handedOver() {
        snapshotFlow { covered }.first { !it }
        withTimeoutOrNull(FIRST_FRAME_AT_MOST_MS) { snapshotFlow { shown || started }.first { it } }
        withTimeoutOrNull(450) { snapshotFlow { started }.first { it } }
    }

    /**
     * (25 December 2026) Returns when what is out of sight may be made: after the launch screen's hand-over, which nothing
     * may hold up ([LaunchScreenStays]), and after the opening. At once where there is neither.
     */
    suspend fun atRest() {
        if (launched && !started) handedOver()
        snapshotFlow { active }.first { !it }
    }

    /** Runs the clock to the end of this opening. */
    suspend fun drive() {
        if (mode == OpeningMode.NONE) return
        // The system hands the launch screen over a moment after the first frame; if it never says so, go anyway.
        // (25 December 2026) The first frame on the screen, that is: the wait began with the first composition, and where the
        // home screen took longer than this to be made, the star was born under the launch screen.
        if (!started) { if (com.noor.app.ThrowStart.old) withTimeoutOrNull(450) { snapshotFlow { started }.first { it } } else handedOver() }
        start()
        var last = withFrameNanos { it }
        var held = 0f
        while (elapsed.floatValue < totalMs) {
            val now = withFrameNanos { it }
            // (A frame that took long, the first ones of a cold start, does not eat the animation: at most 34 ms a frame.)
            val dt = ((now - last) / 1e6f).coerceIn(0f, 34f)
            last = now
            val step = dt * if (skipped) 8f else 1f
            var next = (elapsed.floatValue + step).coerceAtMost(totalMs.toFloat())
            if (starClock.floatValue < MarkStar.SETTLED_MS) starClock.floatValue = (starClock.floatValue + step).coerceAtMost(MarkStar.SETTLED_MS)
            // The dusk does not open before there is a scene behind it: while the real sky is still reading its first
            // picture the clock waits before the star's light gathers (HOLD_AT; the star goes on being born), for at most HOLD_MAX_MS
            // (then it opens anyway, onto the waiting sky, as before 0.14). A touch ends the wait.
            if (veil && mode == OpeningMode.FULL && !skipped && elapsed.floatValue <= Opening.HOLD_AT && next > Opening.HOLD_AT &&
                com.noor.app.sky.RealSky.waitingForPicture.value && held < Opening.HOLD_MAX_MS) { held += dt; next = Opening.HOLD_AT.toFloat() }
            elapsed.floatValue = next
        }
    }

    /** For tests and previews: the clock put at [ms]. */
    internal fun seek(ms: Float) { start(); elapsed.floatValue = ms; starClock.floatValue = ms.coerceAtMost(MarkStar.SETTLED_MS) }

    companion object {
        /** No opening: everything in its place. */
        val None = OpeningState(OpeningMode.NONE)
    }
}

val LocalOpening = staticCompositionLocalOf { OpeningState.None }

/** Counted from the settings' being read: the slowest of a hundred starts under full load needed 3.3 seconds. After it, the waiting circle, as until 0.37. */
internal const val STAYS_AT_MOST_MS = 5_000L
/** How long the opening waits to be told that the first frame is on the screen (Android always says so, but nothing may hang on it). */
private const val FIRST_FRAME_AT_MOST_MS = 1_000L

/**
 * (25 December 2026) Composed by a page that has nothing real to show yet: until it has, the launch screen stays.
 * Android gives the app 2 seconds from its first frame to take the launch screen over; after that it plays its own launch
 * animation, which moves the app's window down by 20 dp and back up step by step and leaves it at the last step it managed
 * (Android 12 to 16): on a busy phone as much as 20 dp too low, a black band over it, until the app is closed. It is Android's
 * own doing (a bare app, asleep all the while, stands too low as well), and nothing was found with which the app could put
 * it right afterwards. So nothing that takes long may come between the first frame and the hand-over: not making the home screen, and not drawing it ([OpeningState.drawsBehind]).
 */
@Composable
fun LaunchScreenStays() {
    val opening = LocalOpening.current
    DisposableEffect(opening) { opening.pending++; onDispose { opening.pending--; com.noor.app.ThrowStart.say("home made") } }
}

/** (25 December 2026) Behind the veil of a start: made and laid out, but drawn only once the launch screen is handed over ([OpeningState.drawsBehind]). */
@Composable
fun Modifier.afterHandOver(): Modifier {
    val opening = LocalOpening.current
    return drawWithContent { if (opening.drawsBehind) drawContent() }
}

/** The colour of the launch screen and of the veil: the sky that holds the scene's place until its first picture. */
val Dusk: Color get() = RealSky.WAITING_SKY
private val GlowCore = Color(0xFFFFF6E0)
// (0.25) The dawn behind the Earth's edge, in the launcher icon's colours (tools/brand/logo.py).
private val DawnCore = Color(0xFFFFE6B8)
private val DawnEdge = Color(0xFFFAAA6C)
private val DawnRim = Color(0xFFFFF6DC)
private val EarthTop = Color(0xFF1B1838)
private val EarthLow = Color(0xFF07081A)
private val GlowEdge = Color(0xFFF2A65A)
/** (0.30) The rim of light on the star's window as it opens. */
private val StarRim = Color(0xFFFFE2A8)

/**
 * A part of the home screen that settles into place during the opening: it fades in and rises [lift], the [order]-th
 * of its cascade starting at [startMs]. Outside an opening it is nothing at all (no layer).
 */
@Composable
fun Modifier.arrives(order: Int, startMs: Int, lift: Dp = 18.dp): Modifier {
    val o = LocalOpening.current
    if (!o.arriving) return this
    return graphicsLayer {
        val lead = if (o.veil) 0 else Opening.NO_VEIL_LEAD_MS
        val p = o.part((startMs - lead).coerceAtLeast(0) + order * Opening.STEP_MS, Opening.RISE_MS)
        alpha = p
        translationY = (1f - p) * lift.toPx()
    }
}

/**
 * The veil of the opening, over everything: see [OpeningMode.FULL]. It runs the opening's clock, takes the touches
 * while it is there (a touch finishes the opening), and leaves the composition as soon as the dusk has opened.
 */
@Composable
fun OpeningVeil(state: OpeningState, modifier: Modifier = Modifier) {
    LaunchedEffect(state, state.run) { state.drive() }
    if (!state.veiled) return
    val crescent = painterResource(R.drawable.ic_mark_crescent)
    val skip = stringResource(R.string.opening_skip)
    val ink = remember { MarkStar.Ink() }
    val moment = remember { MarkStar.Moment() }
    // (0.30) The star's window: the finished star's corners (unit radius), and paths kept from frame to frame.
    val shape = remember { MarkStar.corners(1f, 1f) }
    val cutPath = remember { androidx.compose.ui.graphics.Path() }
    val outerPath = remember { androidx.compose.ui.graphics.Path() }
    val rimPath = remember { androidx.compose.ui.graphics.Path() }
    Canvas(
        modifier.fillMaxSize()
            // (Its own layer: the opening is cut out of the dusk, not painted over what is behind.)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(state) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume(); state.skip() } }
            .semantics { onClick(label = skip) { state.skip(); true } },
    ) {
        // The launch screen's icon: its whole field (108 units) in this box, and the star's place in it.
        val box = state.mark ?: (288.dp.toPx()).let { s -> Rect(Offset((size.width - s) / 2f, (size.height - s) / 2f), Size(s, s)) }
        val unit = box.width / MarkStar.FIELD
        val star = Offset(box.left + MarkStar.X * unit, box.top + MarkStar.Y * unit)
        // (The crescent's own centre: the mark grows about it as it dissolves.)
        val c = Offset(box.left + MarkStar.CRESCENT_X * unit, box.top + MarkStar.CRESCENT_Y * unit)
        when (state.mode) {
            OpeningMode.FADE -> {
                // "Remove animations": the launch screen, as it was, fades out.
                val out = FastOutSlowInEasing.transform((state.elapsedMs / Opening.FADE_MS).coerceIn(0f, 1f))
                drawRect(Dusk, alpha = 1f - out)
                translate(box.left, box.top) { with(crescent) { draw(box.size, alpha = 1f - out) } }
                with(MarkStar) { drawStar(MarkStar.Spark, star, unit, 1f - out, ink) }
                return@Canvas
            }
            OpeningMode.BRIEF -> {
                // The star is born in a third of a second, and the launch screen dissolves (the mark a little faster
                // than the dusk, so that on the welcome page, where the same mark is carried up from here, one shows).
                val out = FastOutSlowInEasing.transform(((state.elapsedMs - Opening.BRIEF_OUT_AT) / (Opening.BRIEF_MS - Opening.BRIEF_OUT_AT)).coerceIn(0f, 1f))
                val a = (1f - out * 1.6f).coerceIn(0f, 1f)
                drawRect(Dusk, alpha = 1f - out)
                translate(box.left, box.top) { with(crescent) { draw(box.size, alpha = a) } }
                with(MarkStar) { drawStar(at(state.starMs, moment), star, unit, a, ink) }
                return@Canvas
            }
            else -> {}
        }
        drawRect(Dusk)
        // (0.30, the owner: "the star, the logo ... it should expand from there and make the whole screen appear, expanding
        // from the star. Make it look very cool.") The dusk opens through the star itself: a window in the shape of the
        // logo's star, at the star's own place and size, grows (slowly at first, then faster and faster, as if passing
        // through it) and turns an eighth of a turn as it goes (the star is the same again after an eighth), with a
        // rim of gold light on its edge, until its inner corners are past every corner of the screen.
        val at = star
        val o = state.part(Opening.IRIS_AT, Opening.IRIS_MS, androidx.compose.animation.core.LinearEasing)
        val reach = max(max(hypot(at.x, at.y), hypot(size.width - at.x, at.y)), max(hypot(at.x, size.height - at.y), hypot(size.width - at.x, size.height - at.y)))
        val sharp = MarkStar.RI / MarkStar.RO
        val r0 = MarkStar.RO * unit
        val rEnd = reach / sharp * 1.15f
        val ro = r0 * (rEnd / r0).pow(o.pow(1.7f))
        val turn = 45f * FastOutSlowInEasing.transform(o)
        val irisIn = (o / 0.05f).coerceAtMost(1f)
        /** How much of the veil the star's window has cut away at distance [d] from the star. */
        fun cut(d: Float): Float = if (o <= 0f) 0f else irisIn * ((ro * sharp * 1.1f - d) / (ro * sharp * 0.5f)).coerceIn(0f, 1f)
        fun window(p: androidx.compose.ui.graphics.Path, r: Float): androidx.compose.ui.graphics.Path {
            p.rewind()
            val a = Math.toRadians(turn.toDouble()); val ca = kotlin.math.cos(a).toFloat(); val sa = kotlin.math.sin(a).toFloat()
            for (i in 0 until 16) {
                val x = shape[2 * i] * r; val y = shape[2 * i + 1] * r
                val px = at.x + x * ca - y * sa; val py = at.y + x * sa + y * ca
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close(); return p
        }
        // (0.25) Minhad's mark is the crescent over the Earth's edge at first light: as the star is born, the Earth's
        // edge rises into the foot of the screen with the dawn behind it, so the launch is the icon come to life; the
        // dusk then opens over it all.
        // (0.27 review) The dawn and the Earth's edge go as the dusk begins to open, so what is left of the veil over
        // the foot of the screen while it opens is the plain dusk: at 880 ms the scene's land stood over the opening's
        // planet curve and its glow, a seam of two pictures.
        val dawn = state.starPart(Opening.DAWN_AT, Opening.DAWN_MS, FastOutSlowInEasing) * (1f - FastOutSlowInEasing.transform((o / 0.3f).coerceIn(0f, 1f)))
        if (dawn > 0f) {
            val w = size.width; val h = size.height
            val limb = h * 0.84f + (1f - dawn) * 28.dp.toPx()
            val glowAt = Offset(w / 2f, limb + 0.04f * h)
            val glowR = max(w * 0.95f, h * 0.42f)
            drawCircle(Brush.radialGradient(0f to DawnCore.copy(alpha = 0.80f * dawn), 0.42f to DawnEdge.copy(alpha = 0.30f * dawn), 1f to Color.Transparent, center = glowAt, radius = glowR), glowR, glowAt)
            // The Earth: a shallow dome across the foot of the screen (a small filled shape of one curve: nothing
            // stroked with a gradient, no great circle; see CLAUDE.md on what the emulators' graphics do not survive).
            // Its lit edge is the same shape a hair higher, in the dawn's light, with the dark Earth over it.
            val sag = 0.035f * h
            fun dome(top: Float) = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, top + sag); quadraticTo(w / 2f, top - sag, w, top + sag); lineTo(w, h); lineTo(0f, h); close()
            }
            drawPath(dome(limb), Brush.horizontalGradient(0f to Color.Transparent, 0.3f to DawnRim.copy(alpha = 0.7f * dawn), 0.5f to DawnRim.copy(alpha = dawn),
                0.7f to DawnRim.copy(alpha = 0.7f * dawn), 1f to Color.Transparent, startX = 0f, endX = w))
            drawPath(dome(limb + 1.5.dp.toPx()), Brush.verticalGradient(0f to EarthTop, 1f to EarthLow, startY = limb, endY = h), alpha = dawn)
        }
        // The star's light gathers round it, and the dusk opens from it (0.30: until then the light left the star for the
        // Sun's place and the dusk opened there, a circle).
        // The mark: the crescent as the launch screen had it, and its star being born; once whole, it dissolves into
        // the light, growing a touch as it goes.
        // (0.27 review) And it is gone before the opening's soft edge has passed over it: what was left of it where the
        // dusk was half cut away showed at 880 ms as a dark ghost of the crescent.
        val m = state.part(Opening.MARK_FADE_AT, Opening.MARK_FADE_MS, FastOutSlowInEasing)
        val markCut = cut(hypot(c.x - at.x, c.y - at.y) - 22f * unit)
        val markAlpha = (1f - m) * (1f - markCut) * (1f - markCut)
        if (markAlpha > 0.002f) scale(1f + 0.14f * m, c) {
            translate(box.left, box.top) { with(crescent) { draw(box.size, alpha = markAlpha) } }
            with(MarkStar) { drawStar(at(state.starMs, moment), star, unit, markAlpha, ink) }
        }
        // The dusk opens through the star: its window cut out with a soft edge (two larger copies cut less), then its rim
        // of light, gold, fading as it grows. (Filled shapes in plain colours only: see CLAUDE.md on what the emulators'
        // graphics do not survive.)
        if (o > 0f) {
            drawPath(window(cutPath, ro), Color.Black, alpha = irisIn, blendMode = BlendMode.DstOut)
            // Its edge is light, not shadow: a bright gold rim where the window's soft edge is, and a wider warm glow
            // outside it, both fading as the star fills the screen.
            val rimA = irisIn * (1f - o).pow(0.8f)
            if (rimA > 0.01f) {
                // (0.30 review: one crisp gold stroke with a soft warm glow, not a wide hazy band.) A thin filled band on the
                // window's edge, and a fainter one just outside it.
                val line = (1.6f * density).coerceAtLeast(1f)
                rimPath.rewind()
                rimPath.op(window(outerPath, ro + line * 1.4f), window(cutPath, ro - line * 0.4f), androidx.compose.ui.graphics.PathOperation.Difference)
                drawPath(rimPath, StarRim, alpha = rimA)
                rimPath.rewind()
                rimPath.op(window(outerPath, ro * 1.06f + line * 3f), window(cutPath, ro + line * 1.4f), androidx.compose.ui.graphics.PathOperation.Difference)
                drawPath(rimPath, GlowEdge, alpha = 0.22f * rimA)
            }
        }
        // The light, over it all: drawn after the dusk has been cut open, so where the day shows through it is lit,
        // never a dark hole in a bright veil.
        val g = state.part(Opening.GLOW_AT, Opening.GLOW_MS, FastOutSlowInEasing)
        val glow = sin(g * Math.PI).toFloat()
        if (glow > 0f) {
            val r = box.width * (0.1f + 1.1f * g)
            drawCircle(
                Brush.radialGradient(0f to GlowCore.copy(alpha = 0.7f * glow), 0.1f to Sky.SunGlow.copy(alpha = 0.4f * glow), 0.42f to GlowEdge.copy(alpha = 0.12f * glow),
                    1f to Color.Transparent, center = at, radius = r),
                r, at, blendMode = BlendMode.Plus,
            )
        }
    }
}

internal suspend fun sayOver(o: OpeningState) { snapshotFlow { o.active }.first { it }; snapshotFlow { o.active }.first { !it }; com.noor.app.ThrowStart.say("opening over") }
