package com.noor.app.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.data.Relocator
import com.noor.app.data.ResolvedPlace
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel
import com.noor.app.ui.theme.Sky
import kotlin.math.cos
import kotlin.math.sin

/**
 * (0.34) The home screen's locate button and its answer (the owner, 6 December 2026: "a little small refresh location
 * button on the home screen near the location. Make it very small, just an icon. But should be clear that it will
 * refresh the location"). The work itself is [Relocator]'s; the button only asks and shows.
 */
internal object Locate {
    /** The glass disc (as the du'a sign's, the round glass signs of the sky), in its 48 dp box. */
    val DISC = 36.dp
    /** The touch box: Android's least, whatever is drawn. */
    val BOX = 48.dp
    /** The sign itself. */
    val GLYPH = 18.dp
    /** Between the disc and the capsule: the box's own margin, so the box ends where the capsule begins. */
    val GAP = (BOX - DISC) / 2

    /** The sign's look (the concept sheet compares them; [REFRESH] is the one used). */
    enum class Glyph { REFRESH, CROSSHAIR, ARROW }
}

/**
 * The button: a glass disc beside the place's capsule, on its leading side, with a sign of a position (a dot) inside a
 * turning arrow: "where am I now, again". While the search runs the arrow turns (with animations off: it dims and
 * stays). A long press shows what it does in words; TalkBack reads the same.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocateButton(running: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: Locate.Glyph = Locate.Glyph.REFRESH) {
    val label = stringResource(R.string.locate_desc)
    val busy = stringResource(R.string.locate_busy)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        modifier = modifier,
        focusable = false,
    ) {
        Box(
            Modifier.size(Locate.BOX).testTag("locate")
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                    onClick = com.noor.app.ui.components.withTick(onClick))
                .semantics { contentDescription = label; if (running) stateDescription = busy },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(Locate.DISC).testTag("locate_disc"), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(Locate.DISC)) {
                    val r = size.minDimension / 2
                    // Glass, as the place's capsule and the du'a sign: a shade under it so it reads on a pale sky.
                    drawCircle(Color.Black.copy(alpha = 0.10f), r, center)
                    drawCircle(Color.White.copy(alpha = 0.14f), r, center)
                    drawCircle(Color.White.copy(alpha = 0.22f), r - 0.25.dp.toPx(), center, style = Stroke(0.5.dp.toPx()))
                }
                LocateGlyph(running, glyph, Modifier.size(Locate.GLYPH))
            }
        }
    }
}

@Composable
private fun LocateGlyph(running: Boolean, glyph: Locate.Glyph, modifier: Modifier) {
    val ambient = LocalAmbientMotion.current
    when (glyph) {
        Locate.Glyph.CROSSHAIR -> Icon(if (running) Icons.Rounded.LocationSearching else Icons.Rounded.MyLocation, null, tint = Sky.OnSky, modifier = modifier)
        Locate.Glyph.ARROW -> Icon(Icons.Rounded.NearMe, null, tint = Sky.OnSky, modifier = modifier.graphicsLayer { alpha = if (running) 0.5f else 1f })
        Locate.Glyph.REFRESH -> {
            // The arrow turns once a second while the search runs (a constant turn: its speed says "working", not a
            // position); the dot, the place, stays still in the middle.
            // When it ends, the arrow finishes its turn and settles (it never jumps back).
            val turn = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(running, ambient) {
                if (running && ambient) {
                    while (true) turn.animateTo(turn.value + 360f, tween(1000, easing = LinearEasing))
                } else if (turn.value % 360f != 0f) {
                    val rest = (kotlin.math.ceil(turn.value / 360f) * 360f)
                    if (ambient) turn.animateTo(rest, tween(((rest - turn.value) / 360f * 1400f).toInt().coerceAtLeast(120), easing = NoorMotionEase)) else turn.snapTo(rest)
                    turn.snapTo(0f)
                }
            }
            Canvas(modifier) {
                val w = size.minDimension
                val c = center
                val r = w * 0.40f
                val sw = w * 0.095f
                val ink = Sky.OnSky.copy(alpha = if (running && !ambient) 0.55f else 1f)
                rotate(turn.value, c) {
                    // A circle open at the top right, the arrow's head at its end, going round clockwise.
                    val start = -40f; val sweep = 285f
                    drawArc(ink, start, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
                    val end = Math.toRadians((start + sweep).toDouble())
                    val p = Offset(c.x + r * cos(end).toFloat(), c.y + r * sin(end).toFloat())
                    // Along the turn (clockwise on the screen) and outwards from the middle.
                    val along = Offset(-sin(end).toFloat(), cos(end).toFloat())
                    val out = Offset(cos(end).toFloat(), sin(end).toFloat())
                    val head = w * 0.20f
                    val tip = p + along * (head * 0.95f)
                    val path = Path().apply {
                        moveTo(tip.x, tip.y)
                        val a = p + out * (head * 0.62f); val b = p - out * (head * 0.62f)
                        lineTo(a.x, a.y); lineTo(b.x, b.y); close()
                    }
                    drawPath(path, ink)
                }
                // The position: a dot in the middle.
                drawCircle(ink, w * 0.13f, c)
            }
        }
    }
}

/** (0.35) The last answer shown under the place (an answer is shown once, wherever the screen is drawn again). */
internal object LocateShown { @Volatile var id = 0L }

/** The answer's words: its line and, the first time, a second line saying what it means. */
internal data class LocateWords(val line: String, val more: String?, val action: Boolean)

/** How a place is named in the answer: "Al Barsha, Dubai" (the capsule's name, then where it is, when that says more). */
internal fun answerName(place: ResolvedPlace?, arabic: Boolean): String? =
    answerName(place, if (arabic) com.noor.prayer.text.Langs.AR else com.noor.prayer.text.Langs.EN)

/** (0.35) As above, in any of the app's languages (until 0.34 the nine had the English name). */
internal fun answerName(place: ResolvedPlace?, lang: com.noor.prayer.text.Lang): String? {
    place ?: return null
    val name = place.name(lang)
    val context = place.context(lang)?.takeIf { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
    return if (context == null) name else name + (if (lang.script == com.noor.prayer.text.Script.ARABIC) "، " else ", ") + context
}

@Composable
internal fun locateWords(e: Relocator.Event, arabic: Boolean): LocateWords? = locateWords(e, com.noor.app.ui.components.uiLang())

@Composable
private fun locateWords(e: Relocator.Event, lang: com.noor.prayer.text.Lang): LocateWords? = when (val o = e.outcome) {
    is Relocator.Outcome.Found -> {
        val name = answerName(o.place, lang) ?: ""
        when {
            o.switched -> LocateWords(stringResource(R.string.locate_switched, name), if (e.firstTime) stringResource(R.string.locate_first_switched) else null, false)
            o.moved -> LocateWords(stringResource(R.string.locate_updated, name), if (e.firstTime) stringResource(R.string.locate_first_updated) else null, false)
            else -> LocateWords(stringResource(R.string.locate_same, o.place.name(lang)),
                if (e.firstTime) stringResource(R.string.locate_first_same) else null, false)
        }
    }
    Relocator.Outcome.NoFix -> LocateWords(stringResource(R.string.locate_no_fix), null, false)
    Relocator.Outcome.ServicesOff -> LocateWords(stringResource(R.string.locate_off), null, true)
    is Relocator.Outcome.Refused -> LocateWords(answerName(o.place, lang)?.let { stringResource(R.string.locate_refused, it) } ?: stringResource(R.string.locate_refused_plain), null, false)
    // (Settings' row only: its own action, "Allow", opens Android's page for the app.)
    Relocator.Outcome.Blocked -> LocateWords(stringResource(R.string.locate_blocked), null, true)
    // (No words: the screen asks for the permission instead.)
    Relocator.Outcome.NoPermission -> null
}

/**
 * The answer, under the place's capsule for a few seconds: a dark glass bubble that comes down out of it (with
 * animations off it just appears), over the sky's words beneath while it is there. A touch puts it away. TalkBack reads
 * it as it comes, and it stays as long as Android asks for people who need longer.
 */
@Composable
internal fun LocateAnswer(e: Relocator.Event?, arabic: Boolean, onTurnOn: () -> Unit, modifier: Modifier = Modifier, hold: Boolean = false) {
    val words = e?.let { locateWords(it, arabic) }
    var shown by remember { mutableStateOf<Pair<Long, LocateWords>?>(null) }
    var visible by remember { mutableStateOf(false) }
    val a11y = LocalAccessibilityManager.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(e?.id) {
        if (e == null || words == null) { visible = false; return@LaunchedEffect }
        // (0.35 bug hunt) Each answer once: the screen left and come back to within the answer's 20 s showed it again.
        if (!hold && e.id <= LocateShown.id) { visible = false; return@LaunchedEffect }
        if (!hold) LocateShown.id = e.id
        shown = e.id to words
        visible = true
        // (0.35) Felt as it comes: done (a place, or still here), or not.
        if (!hold) haptics.feel(if (e.outcome is Relocator.Outcome.Found) Feel.CONFIRM else Feel.REJECT)
        if (hold) return@LaunchedEffect
        val base = when { words.action -> 7_000L; words.more != null -> 5_500L; else -> 3_500L }
        val ms = a11y?.calculateRecommendedTimeoutMillis(base, containsIcons = true, containsText = true, containsControls = words.action) ?: base
        kotlinx.coroutines.delay(ms)
        visible = false
    }
    val ambient = LocalAmbientMotion.current
    AnimatedVisibility(
        visible, modifier,
        enter = if (ambient) fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = 520f), initialScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)) +
            slideInVertically(spring(dampingRatio = 0.8f, stiffness = 520f)) { -it / 3 } else EnterTransition.None,
        exit = if (ambient) fadeOut(tween(220)) else ExitTransition.None,
        label = "locate_answer",
    ) {
        val w = shown?.second ?: return@AnimatedVisibility
        val o = e?.outcome
        // (One line: a capsule, as the place's; two: a rounded card, the same corners.)
        val shape = RoundedCornerShape(22.dp)
        Row(
            Modifier.widthIn(max = 340.dp).testTag("locate_answer")
                // Opaque: the sky's words under it must not show through (a first render let "Dhuhr" ghost behind
                // the answer). A soft shadow lifts it off the countdown beneath.
                .shadow(10.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .background(Color(0xFF141C2B), shape).border(0.5.dp, Color.White.copy(alpha = 0.22f), shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { visible = false }
                .heightIn(min = 40.dp)
                .padding(start = 12.dp, end = if (w.action) 6.dp else 16.dp, top = 8.dp, bottom = 8.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = when (o) {
                Relocator.Outcome.ServicesOff, Relocator.Outcome.Blocked, is Relocator.Outcome.Refused -> Icons.Rounded.LocationOff
                Relocator.Outcome.NoFix -> Icons.Rounded.LocationSearching
                else -> null
            }
            if (icon != null) Icon(icon, null, tint = Sky.OnSkySecondary, modifier = Modifier.size(16.dp))
            else Canvas(Modifier.size(16.dp)) {
                // Found: the position's dot, gold, with a ring of light round it.
                drawCircle(GOLD.copy(alpha = 0.28f), size.minDimension * 0.5f, center)
                drawCircle(GOLD, size.minDimension * 0.25f, center)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(w.line, color = Sky.OnSky, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp, letterSpacing = 0.sp))
                if (w.more != null) Text(w.more, color = Sky.OnSkySecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.sp))
            }
            if (w.action) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button) { visible = false; onTurnOn() }.testTag("locate_turn_on")
                        .padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.locate_turn_on), color = GOLD, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp))
                }
            }
        }
    }
}

private val NoorMotionEase = com.noor.app.ui.components.NoorMotion.Ease

/** The app's gold of the dark theme: the answer is always on dark glass. */
private val GOLD = Color(0xFFE3C27E)

/** Where the answer stands: under the capsule, its top this far below the sky's top padding. */
internal fun locateAnswerTop(slim: Boolean): Dp = 6.dp + (if (slim) 40.dp else 48.dp) + 4.dp
