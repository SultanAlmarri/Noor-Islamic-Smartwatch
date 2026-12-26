package com.noor.wear.ui

import android.view.ViewConfiguration
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.noor.prayer.dhikr.DhikrStep
import com.noor.prayer.dhikr.TasbihEvent
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.geo.todayIn
import com.noor.wear.R
import com.noor.wear.WearText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Settings the counter needs from outside; replaceable in tests. */
data class TasbihControls(
    val vibrate: Boolean = true,
    val today: () -> LocalDate = { todayIn(java.time.ZoneId.systemDefault()) },
    val onChange: (TasbihState) -> Unit = {},
    val onOpenPresets: () -> Unit = {},
    /** The count shown could not be saved yet ([WearViewModel.tasbihUnsaved]). */
    val unsaved: Boolean = false,
)

/**
 * The dhikr counter. The whole screen is the button: tap anywhere (or turn the bezel/crown clockwise) to count,
 * counter-clockwise to take one back. A light tick for every count, a firmer pulse when a phrase is done.
 */
@Composable
fun TasbihScreen(initial: TasbihState, t: WearText, controls: TasbihControls) {
    // (0.35 bug hunt) Taken up again whenever the state given changes (a preset chosen, a reset, on the options page);
    // until 0.34 the first one was kept for as long as the screen stayed composed (WearViewModel.tasbih).
    var s by remember(initial) { mutableStateOf(initial) }
    var celebrate by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    val haptics = remember(ctx) { Haptics(ctx) }
    val bump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    fun apply(result: Pair<TasbihState, TasbihEvent>, forward: Boolean) {
        val (next, e) = result
        if (e == TasbihEvent.NOTHING) { if (controls.vibrate) haptics.click(); return }
        s = next
        controls.onChange(next)
        if (controls.vibrate) when (e) {
            TasbihEvent.COUNT -> haptics.tick()
            TasbihEvent.MILESTONE -> haptics.heavy()
            TasbihEvent.STEP_DONE -> haptics.double()
            TasbihEvent.ROUND_DONE -> haptics.success()
            TasbihEvent.NOTHING -> Unit
        }
        if (e == TasbihEvent.ROUND_DONE) celebrate++
        if (forward) scope.launch { bump.snapTo(1.08f); bump.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) }
    }
    val count: () -> Unit = { apply(s.increment(controls.today()), true) }
    val undo: () -> Unit = { apply(s.undo(controls.today()), false) }

    // One bezel click (or the same turn of a crown) is one count.
    val threshold = remember(ctx) { ViewConfiguration.get(ctx).scaledVerticalScrollFactor.coerceAtLeast(1f) * 0.9f }
    var rotary by remember { mutableFloatStateOf(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val countLabel = stringResource(R.string.tasbih_count_action)
    val spoken = phraseLabel(s.step, t) + ". " + (if (s.target > 0) stringResource(R.string.tasbih_of, t.digits(s.count.toString()), t.digits(s.target.toString())) else t.digits(s.count.toString())) +
        if (controls.unsaved) ". " + stringResource(R.string.not_saved) else ""

    ScreenScaffold { _ ->
        Box(
            Modifier.fillMaxSize()
                .onRotaryScrollEvent { e ->
                    rotary += e.verticalScrollPixels
                    while (rotary >= threshold) { rotary -= threshold; count() }
                    while (rotary <= -threshold) { rotary += threshold; undo() }
                    true
                }
                .focusRequester(focus).focusable()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = countLabel, onClick = count)
                .semantics { contentDescription = spoken },
            contentAlignment = Alignment.Center,
        ) {
            // The phrase's progress round the edge: (0.38) a string of beads, one goes over the free thread at each count, and
            // with the crown as far as it is turned. A phrase said more than a hundred times keeps the ring that glides.
            if (s.target <= 100) Beads(s, { rotary / threshold }) else Ring(s.stepProgress, Modifier.fillMaxSize().padding(4.dp), stroke = 6.dp)
            // A phrase that needs more than its line stands by itself, clear of the clock, the ring and the two buttons; the rest under it.
            val usual = rememberAbove(s.step, t)
            // The count as large as its digits allow between the two buttons.
            val digits = s.count.toString().length
            val own = when {
                digits <= 2 -> Screen.sp(62f, 76f)
                digits == 3 -> Screen.sp(46f, 58f)
                digits == 4 -> Screen.sp(35f, 45f)
                else -> Screen.sp(27f, 36f)
            }
            // (0.37) And no larger than leaves the words above and below it inside the ring: at the largest text on a small watch
            // the "h" of "Alhamdulillah" and the last figure of "Today 1,254" lay under it. Where the meaning would then come
            // down onto the buttons, the words are laid out as a long phrase's are.
            val hint = stringResource(R.string.tasbih_start)
            // (25 December 2026: while the count could not be saved, that; it stands until a count is.)
            val total = if (controls.unsaved) stringResource(R.string.not_saved) else stringResource(R.string.tasbih_today, t.count(s.todayOn(controls.today()).toLong()))
            val room = if (usual == null) roomForCount(s.step, t, listOf(hint, total), own) else null
            val above = usual ?: if (room == null) rememberAbove(s.step, t, always = true) else null
            above?.lines?.forEach { Put(it.text, it.style, it.px, if (it.quiet) Quiet else Ink, it.baseline, line = it.line) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp)
                .then(if (above == null) Modifier.offset(y = 5.dp) else Modifier.align(Alignment.TopCenter).padding(top = above.bottom))) {
                if (above == null) Phrase(s.step, t)
                // (0.37: smaller beside a phrase that needs the room: the last one after the prayer is said once.)
                val size = (above?.count ?: room)?.let { with(LocalDensity.current) { it.toSp() } }?.takeIf { it.value < own.value } ?: own
                Numeral(t.digits(s.count.toString()), size, Modifier.padding(vertical = if (above == null) 3.dp else 0.dp).scale(bump.value))
                // The target, and which phrase of the set this is: a dot for each, gold up to this one.
                val steps = s.preset.steps.size
                val stepWords = stringResource(R.string.tasbih_target_step, t.digits(s.target.toString()), t.digits((s.stepIndex + 1).toString()), t.digits(steps.toString()))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.heightIn(min = 18.dp).semantics(mergeDescendants = true) { if (s.target > 0 && steps > 1) contentDescription = stepWords }) {
                    // (0.37: a long "of" gives way, not the rounds beside it: Malay's "daripada 33" left "×" without its number.)
                    if (s.target > 0) BasicText(stringResource(R.string.tasbih_target, t.digits(s.target.toString())), Modifier.weight(1f, fill = false), style = Type.detail.copy(color = Quiet),
                        maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = Type.detail.fontSize, stepSize = 0.25.sp))
                    if (s.target > 0 && steps > 1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(steps) { i -> Box(Modifier.size(5.dp).background(if (i <= s.stepIndex) Gold else PlatterHigh, CircleShape)) }
                    }
                    if (s.rounds > 0) Text("×" + t.digits(s.rounds.toString()), style = Type.detail, color = Quiet, maxLines = 1)
                }
                // At nought (in Arabic-Indic digits a lone dot) the line says what to do; after that, today's total.
                if (s.count == 0 && !controls.unsaved) {
                    WholeText(hint, Type.note, Quiet, width = Screen.width() * 0.54f, height = 20.dp, lines = 1, least = 9.dp)
                } else {
                    // (0.37: whole, and inside the ring: French "Aujourd’hui 1 254" ran into it at the largest text.)
                    WholeText(total, TodayLine, Gold, width = Screen.width() * 0.54f, height = 24.dp, lines = 1, least = 9.dp)
                }
            }
            // Undo and options flank the number at 9 and 3 o'clock, where a round screen is widest: 44 dp discs
            // (40 on the smallest watches) inside 48 dp of touch.
            val side = Screen.width() / 2 - Screen.dp(31f, 33f)
            SideButton(R.drawable.ic_undo, stringResource(R.string.tasbih_undo), Screen.dp(40f, 44f), Modifier.offset(x = -side), undo)
            SideButton(R.drawable.ic_more, stringResource(R.string.tasbih_options), Screen.dp(40f, 44f), Modifier.offset(x = side), controls.onOpenPresets)
            WatchClock()
            RoundDone(celebrate, t)
        }
    }
}

/** The string of beads for [s]: of the phrase's own number, or of 33 where one counts freely. [crown]: the part of a count the crown is turned, -1..1. */
@Composable
private fun Beads(s: TasbihState, crown: () -> Float) {
    val alive = LocalAlive.current
    val n = if (s.target > 0) s.target else 33
    val here = if (s.target > 0) s.count else s.count % 33
    val lap = Triple(s.stepIndex, s.rounds, if (s.target > 0) 0 else s.count / 33)
    val said = remember { Animatable(here.toFloat()) }
    val turned = remember { Animatable(0f) }
    val kept = remember { arrayOf(lap) }
    val at by androidx.compose.runtime.rememberUpdatedState(here)
    val part by androidx.compose.runtime.rememberUpdatedState(crown)
    LaunchedEffect(lap) {
        val another = kept[0] != lap; kept[0] = lap
        // (A phrase done: the beads stand all said, and the string goes back for the next.)
        if (another) { said.snapTo(at.toFloat()); if (alive.on && at == 0) { turned.snapTo(1f); launch { turned.animateTo(0f, tween(420, easing = Settle)) } } else turned.snapTo(0f) }
        androidx.compose.runtime.snapshotFlow { (at + part()).coerceIn(0f, n.toFloat()) }
            .collectLatest {
                if (!alive.on) { said.snapTo(at.toFloat()); return@collectLatest }
                val over = spring(dampingRatio = 1f, stiffness = 900f, visibilityThreshold = 0.03f)
                said.animateTo(it, over)
                // (The crown let go part of the way to a count: nothing more is said, so the bead goes back to its place.)
                if (it != at.toFloat()) { kotlinx.coroutines.delay(500); said.animateTo(at.toFloat(), over) }
            }
    }
    Canvas(Modifier.fillMaxSize().padding(4.dp).graphicsLayer()) { beads(n, said.value, turned.value, 6.dp.toPx(), 60f) }
}

@Composable
private fun SideButton(@DrawableRes icon: Int, label: String, size: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).pressable(CircleShape, Color.Transparent, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).background(Platter, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), label, Modifier.size(20.dp), tint = Mist)
        }
    }
}

/** A moment of acknowledgement when a round is complete; it fades by itself and never blocks counting. */
@Composable
private fun RoundDone(key: Int, t: WearText) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(key) { if (key > 0) { visible = true; delay(1600); visible = false } }
    // The whole screen goes black (nothing of the counter shows through), then three things only: the green check,
    // "Done", and the prayer for it, each at its own height.
    AnimatedVisibility(visible, enter = fadeIn(tween(120)), exit = fadeOut(tween(350))) {
        val h = Screen.height()
        val disc = Screen.dp(62f, 72f)
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.align(Alignment.TopCenter).offset(y = h * 0.38f - disc / 2).size(disc).background(Success, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(disc * 0.58f), tint = Color.Black)
            }
            Text(stringResource(R.string.tasbih_round_done), style = if (t.arabic) Type.kufi(24.sp) else Type.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold), color = Ink, maxLines = 1,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = h * 0.62f - 15.dp).height(30.dp).wrapContentHeight(Alignment.CenterVertically, unbounded = true))
            Text(stringResource(R.string.tasbih_round_done_body), style = Type.body.copy(fontWeight = FontWeight.Normal), color = Quiet, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = h * 0.74f - 11.dp).height(22.dp).wrapContentHeight(Alignment.CenterVertically, unbounded = true))
        }
    }
}

/** The words over the count where they need more than a line: where each stands (px below the screen's middle), and what is left under them. */
private class Above(val lines: List<Placed>, val bottom: Dp, val count: Dp)
private class Placed(val text: String, val style: TextStyle, val px: Float, val line: Float, val baseline: Float, val quiet: Boolean)

private val LongPhrase = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp)

/**
 * 0.37: a long phrase whole. Until 0.36 the last phrase after the prayer ("La ilaha illallahu wahdahu la sharika lah,
 * lahul-mulku...") ended in dots after its third line in every language but Arabic and Urdu, on every watch, and the
 * English meaning of "La ilaha illallah" after its first words. Their lines are parted so that each is clear of the ring,
 * the clock and the two round buttons at its own height; the count (up to 1 there) takes what is left. Null: one line holds
 * the phrase, one its meaning (then with [always] all the same).
 */
@Composable
private fun rememberAbove(step: DhikrStep, t: WearText, always: Boolean = false): Above? {
    val d = step.dhikr ?: return null
    val main = if (arabicWords(t)) d.ar else d.translit
    val long = main.length > 24
    if (!long && !always && (t.lang != com.noor.prayer.text.Langs.EN || rememberWhole(d.en, Type.note, Screen.width() - 60.dp, 20.dp, 1, least = 9.dp) != null)) return null
    val fonts = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val width = Screen.width(); val side = width / 2 - Screen.dp(31f, 33f); val disc = Screen.dp(40f, 44f) / 2
    val small = Screen.dp(28f, 40f); val large = Screen.dp(62f, 76f); val title = Screen.sp(16f, 19f)
    return remember(main, density, width, fonts) {
        with(density) {
            val inks = Inks(fonts)
            val screen = CounterRoom(width.toPx() / 2 - 12.5.dp.toPx(), side.toPx(), disc.toPx() + 2.5.dp.toPx())
            val top = -width.toPx() / 2 + 26.dp.toPx()
            // What stands under the words: the count, the target's line, and the hint's, down to where the ring lets it be 0.54 wide.
            val under = maxOf(Type.note.lineHeight.toPx(), Type.detail.lineHeight.toPx()) + maxOf(18.dp.toPx(), Type.detail.lineHeight.toPx()) + 2.dp.toPx()
            val room = screen.down(width.toPx() * 0.27f) - under
            val style = if (long) LongPhrase else Type.note
            // The phrase over its meaning is a line of its own.
            val head = if (long) null else TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold)
            val headInk = head?.let { inks.of(main, it) }
            val seen = HashMap<String, Extent>()
            // The creed ("La ilaha illallah") is never parted.
            val whole = if (!long) 1 else if (arabicWords(t)) 4 else 3
            val ways = part(if (long) main else d.en, if (long) 5 else 3).filter { it.size == 1 || it.first().count { c -> c == ' ' } >= whole - 1 }
                .map { ls -> Way(ls.joinToString("\n"), ls.map { l -> seen.getOrPut(l) { inks.of(l, style) } }, ls.dropLast(1).count { it.last() == ',' || it.last() == '،' }) }
            var best: Above? = null; var bestScore = Float.NEGATIVE_INFINITY
            fun attempt(px: Float, headPx: Float, anyway: Boolean) {
                for (down in 0..5) for (w in ways) {
                    var y = top + down * 3.dp.toPx(); var air = Float.POSITIVE_INFINITY
                    var headAt = 0f
                    if (headInk != null) {
                        headAt = y + headInk.up * headPx
                        air = screen.half(y, headAt + headInk.down * headPx) - headInk.half * headPx
                        y = headAt + headInk.down * headPx + 4.dp.toPx()
                    }
                    val first = y + w.lines.first().up * px
                    w.lines.forEachIndexed { i, l -> val b = first + i * w.line * px; y = b + l.down * px; air = minOf(air, screen.half(b - l.up * px, y) - l.half * px) }
                    val left = (room - y - 3.dp.toPx()) / 1.12f
                    if (!anyway && (air < 0f || left < small.toPx())) continue
                    // Large type, few and even lines, parted after a comma, a large count; and what is free is free above as below.
                    val spare = (left - large.toPx()) / 1.dp.toPx()
                    val score = 2f * px / 1.dp.toPx() - 2f * w.lines.size + 1.5f * w.commas - 6f * maxOf(0f, 0.55f - w.even) +
                        0.5f * minOf(air / 1.dp.toPx(), 4f) + 0.1f * minOf(spare, 0f) - 0.15f * abs(maxOf(spare, 0f) * 1.12f - down * 3f)
                    if (score > bestScore) {
                        bestScore = score
                        best = Above(listOfNotNull(head?.let { Placed(main, it, headPx, 1.22f, headAt, false) }, Placed(w.text, style, px, w.line, first, !long)),
                            (y + width.toPx() / 2 + 3.dp.toPx()).toDp(), max(left, small.toPx()).toDp())
                    }
                }
            }
            val own = style.fontSize.toPx(); val least = minOf(own, 10.dp.toPx())
            for (i in 0..8) attempt(own + (least - own) * i / 8f, title.toPx() * (1f - 0.2f * i / 8f), anyway = false)
            // (No room at all: as small as it goes, rather than nothing.)
            if (best == null) attempt(least, title.toPx() * 0.8f, anyway = true)
            best
        }
    }
}

/** One way to part the words into lines; [line]: how far apart they are for a size of 1; [even]: the shortest line against the longest. */
private class Way(val text: String, val lines: List<Extent>, val commas: Int) {
    val line = max(1.22f, lines.maxOf { it.up } + lines.maxOf { it.down } + 0.15f)
    val even = lines.minOf { it.half } / lines.maxOf { it.half }
}

/** What is free on the counter's screen, px from its middle: inside the ring ([inner]) and beside the two discs ([side] out, [disc] with their air). */
private class CounterRoom(private val inner: Float, private val side: Float, private val disc: Float) {
    /** How far to each side a line from [top] to [bottom] may reach. */
    fun half(top: Float, bottom: Float): Float {
        val far = maxOf(-top, bottom)
        if (far >= inner) return -inner
        val near = if (top <= 0f && bottom >= 0f) 0f else minOf(abs(top), abs(bottom))
        val ring = sqrt(inner * inner - far * far)
        return if (near >= disc) ring else minOf(ring, side - sqrt(disc * disc - near * near))
    }
    /** How far down something may stand that reaches [half] to each side. */
    fun down(half: Float): Float = sqrt(inner * inner - half * half)
}

/**
 * The phrase being said: in Arabic script when the watch is in Arabic; in English, its transliteration with the meaning
 * beneath, so an English screen carries no Arabic text.
 */
@Composable
private fun Phrase(step: DhikrStep, t: WearText) {
    val d = step.dhikr
    if (d == null) {
        WholeText(stringResource(R.string.tasbih_free_title), Type.title, Ink, width = Screen.width() - 60.dp, height = 40.dp, lines = 1)
        return
    }
    // (Bug hunt, 22 December 2026) Arabic-script languages (Urdu) read the Arabic words: an Urdu watch wrote "SubhanAllah".
    // 0.37: whole on one line, a little smaller where it must be ("لا حول ولا قوة إلا بالله" ended in dots on a small watch); a longer one: [rememberAbove].
    WholeText(if (arabicWords(t)) d.ar else d.translit, phraseLine(), Ink,
        width = Screen.width() - 60.dp, height = 40.dp, lines = 1, least = 9.dp)
    // The meaning is in English only: shown in English only (German, Russian... watches showed "Glory be to Allah").
    if (t.lang == com.noor.prayer.text.Langs.EN) WholeText(d.en, Type.note, Quiet, width = Screen.width() - 60.dp, height = 20.dp, lines = 1, least = 9.dp)
}

/** The phrase on its one line. */
@Composable
private fun phraseLine() = TextStyle(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = Screen.sp(16f, 19f), lineHeight = 23.sp)

private val TodayLine = Type.detail.copy(fontWeight = FontWeight.SemiBold)

/**
 * The most the count ([own] at the most) may take between [Phrase] and the lines under it ([under]: either one) for all of
 * them to be inside the ring. Null: the phrase's meaning would then lie on the two buttons.
 */
@Composable
private fun roomForCount(step: DhikrStep, t: WearText, under: List<String>, own: TextUnit): Dp? {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val d = step.dhikr
    val wide = Screen.width()
    @Composable fun line(text: String, style: TextStyle, width: Dp, height: Dp, least: Dp) =
        measurer.measure(text, rememberWhole(text, style, width, height, 1, least) ?: style.copy(fontSize = with(density) { least.toSp() }), softWrap = false)
    val top = if (d == null) line(stringResource(R.string.tasbih_free_title), Type.title, wide - 60.dp, 40.dp, 11.dp)
        else line(if (arabicWords(t)) d.ar else d.translit, phraseLine(), wide - 60.dp, 40.dp, 9.dp)
    val meaning = if (d != null && t.lang == com.noor.prayer.text.Langs.EN) line(d.en, Type.note, wide - 60.dp, 20.dp, 9.dp) else null
    val feet = listOf(line(under[0], Type.note, wide * 0.54f, 20.dp, 9.dp), line(under[1], TodayLine, wide * 0.54f, 24.dp, 9.dp))
    val least = Screen.dp(28f, 40f); val side = wide / 2 - Screen.dp(31f, 33f); val disc = Screen.dp(40f, 44f) / 2 + 0.5.dp
    return with(density) {
        val inner = wide.toPx() / 2 - 12.dp.toPx()
        fun reach(half: Float) = if (half >= inner) 0f else sqrt(inner * inner - half * half)
        val type = top.layoutInput.style.fontSize.toPx()
        // (The column stands 5 dp under the middle; what counts is where the letters begin and end, not their lines.)
        val above = reach(top.size.width / 2f) + 5.dp.toPx() + top.firstBaseline - type * 0.76f
        val below = feet.minOf { f -> reach(f.size.width / 2f) - 5.dp.toPx() + f.size.height - f.firstBaseline }
        val row = max(18.dp.toPx(), Type.detail.lineHeight.toPx())
        val rest = top.size.height + (meaning?.size?.height ?: 0) + 6.dp.toPx() + row + feet.maxOf { it.size.height } + 2f
        val count = max((2 * minOf(above, below) - rest) / 1.12f, least.toPx())
        if (meaning != null) {
            val px = meaning.layoutInput.style.fontSize.toPx()
            val line = 5.dp.toPx() - (rest + 1.12f * minOf(count, own.toPx())) / 2 + top.size.height + meaning.firstBaseline
            if (CounterRoom(inner, side.toPx(), disc.toPx()).half(line - px * 0.76f, line + px * 0.24f) < meaning.size.width / 2f) return null
        }
        count.toDp()
    }
}

private fun phraseLabel(step: DhikrStep, t: WearText): String = step.dhikr?.let { if (arabicWords(t)) it.ar else it.translit } ?: ""

/** The words in Arabic: in Arabic and in the other Arabic-script languages (Urdu). */
private fun arabicWords(t: WearText): Boolean = t.arabic || com.noor.prayer.geo.PlaceNaming.arabicStandsIn(t.lang)

/** Choose what to count, start again, and see the totals. */
@Composable
fun TasbihOptionsScreen(s: TasbihState, t: WearText, vibrate: Boolean, today: LocalDate, onChoose: (TasbihPreset) -> Unit, onReset: () -> Unit, onVibrate: (Boolean) -> Unit) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    PageScaffold(list) {
        NoorList(list) {
            item { Header(stringResource(R.string.tasbih)) }
            TasbihPreset.entries.forEach { p ->
                item {
                    val first = p.steps.first().dhikr
                    val chosen = p == s.preset
                    NoorChip(
                        label = when {
                            p == TasbihPreset.AFTER_PRAYER -> stringResource(R.string.tasbih_after_prayer)
                            first == null -> stringResource(R.string.tasbih_free_title)
                            // (0.37: the page follows the counter ([Phrase]): on an Urdu watch it wrote "SubhanAllah", and under
                            // the phrases the English meaning in every language but Arabic.)
                            arabicWords(t) -> first.ar
                            else -> first.translit
                        },
                        icon = null,
                        onClick = { onChoose(p) },
                        secondary = when {
                            p == TasbihPreset.AFTER_PRAYER -> t.digits("33 + 33 + 33 + 1")
                            p.roundTotal == 0 -> stringResource(R.string.tasbih_no_target)
                            t.lang == com.noor.prayer.text.Langs.EN -> first?.en + " · ×" + p.roundTotal
                            else -> stringResource(R.string.tasbih_times, t.digits(p.roundTotal.toString()))
                        },
                        labelLines = 2,
                        container = if (chosen) PlatterHigh else Platter,
                        modifier = Modifier.semantics { selected = chosen },
                        trailing = if (chosen) ({ Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = Success) }) else null,
                    )
                }
            }
            item { NoorChip(stringResource(R.string.tasbih_reset), R.drawable.ic_reset, onReset, iconTint = Tint.Gray) }
            item { NoorSwitch(vibrate, onVibrate, stringResource(R.string.tasbih_vibrate), icon = R.drawable.ic_vibrate, iconTint = Tint.Orange) }
            item {
                Footnote(stringResource(R.string.tasbih_totals, t.count(s.todayOn(today).toLong()), t.count(s.lifetime)) + "\n" + stringResource(R.string.tasbih_private))
            }
        }
    }
}
