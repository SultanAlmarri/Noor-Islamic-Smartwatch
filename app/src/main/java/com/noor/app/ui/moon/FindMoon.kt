package com.noor.app.ui.moon

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.noor.app.R
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.qibla.CalibrationGuide
import com.noor.app.ui.qibla.wholeDegrees
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.MoonState
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassIssue
import com.noor.prayer.qibla.CompassQuality
import com.noor.shared.compass.CompassAvailability
import com.noor.shared.compass.CompassReading
import com.noor.shared.compass.CompassSensor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** (0.29) A compass for the design tests: a heading held steady, or a phone without a compass ([noSensor]). */
class TestCompass(val heading: Double?, val noSensor: Boolean = false)

/**
 * (0.29) "Find the Moon": the real Moon from where the phone points, with the app's own compass (the Qibla's:
 * [CompassSensor], corrected to true north by the place's magnetic declination, with the same "hold flat" and
 * calibration). A dial that turns with the phone, the phone's direction at its top and the Moon itself (as it looks now)
 * on its rim at its true bearing, a line to it, and how far to turn; beside it, how high it stands (a quarter circle from
 * the horizon to the zenith). Below the horizon it says so, and when and where it rises next (its place on the rim, faint).
 * A phone without a compass reads the direction in words and degrees.
 *
 * The sensors run only while the card is on the screen (and the app in front): they stop when it scrolls away or the
 * page closes. No permission is asked (the compass needs none; the place is the app's own).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FindMoonSection(
    moon: MoonState, events: MoonSkyEvents?, point: GeoPoint, zone: ZoneId, now: Instant, f: Formatter, test: TestCompass?,
    offNow: Boolean = false, onBackToNow: () -> Unit = {}, travelling: () -> Boolean = { false },
) {
    val c = NoorTheme.colors
    val context = LocalContext.current
    val sensor = remember { if (test == null) CompassSensor(context.applicationContext, steady = true) else null }
    val noSensor = test?.noSensor ?: (sensor?.availability == CompassAvailability.NoSensor)
    var onScreen by remember { mutableStateOf(false) }
    // (0.33) Read where it is shown: the card is composed again only when a word or a figure on it changes (see
    // [MoonShown]); the dial redraws with each reading (up to 50 a second) without composing anything.
    val liveState = remember { mutableStateOf<CompassReading?>(null) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = sensor != null && !noSensor && onScreen && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    // (Review) A compass that says nothing within three seconds is treated as none: the direction in words and degrees.
    var silent by remember { mutableStateOf(false) }
    LaunchedEffect(active, point) {
        // (0.35 bug hunt) Stopped (scrolled away, the app left): the last reading is let go, so that coming back never
        // shows where the phone pointed then (it may have been moved since) until the first new reading comes.
        if (active) sensor!!.readings(point).collect { liveState.value = it; if (silent) silent = false }
        else liveState.value = null
    }
    val none by remember { androidx.compose.runtime.derivedStateOf { liveState.value == null } }
    LaunchedEffect(active, none) { if (active && none) { kotlinx.coroutines.delay(3000); if (liveState.value == null) silent = true } }
    val testReading = test?.heading?.let { fakeReading(it) }
    val fine: () -> CompassReading? = if (test != null) ({ testReading }) else ({ liveState.value })
    var calibrate by remember { mutableStateOf(false) }

    val up = moon.up
    // (Polish hunt, 16 December 2026) Each compass point kept on one line, except with very large text, where it cannot
    // be: at 2.0 Arabic's "جهة الجنوب الغربي" broke inside a word; between its words is better.
    val oneLine = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f
    val words = DIRECTIONS.map { stringResource(it).let { w -> if (oneLine) w.replace(' ', '\u00A0') else w } }
    val dir = { az: Double -> words[MoonPointing.compassPoint(az)] }
    val target = if (up) moon.azimuth else events?.riseAzimuth
    val shown = remember(target, up, testReading) { androidx.compose.runtime.derivedStateOf { fine()?.let { MoonShown.of(it, target, up) } } }.value
    val reading = shown
    val notFlat = reading != null && CompassIssue.NOT_FLAT in reading.assessment.issues
    val poor = reading != null && reading.assessment.quality == CompassQuality.POOR && !notFlat
    val rel = shown?.relWhole
    val ahead = shown?.ahead == true
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(ahead) { if (ahead) haptics.performHapticFeedback(HapticFeedbackType.Confirm) }

    val altText = wholeDegreesSigned(f, moon.apparentAltitude)
    val whereUp = stringResource(R.string.moon_find_up_detail, altText, dir(moon.azimuth), f.wholeDegrees(moon.azimuth))
    // (Nothing said about the rise and set until they are computed: never "it does not rise" for want of an answer.)
    val riseLine = if (events == null) "" else events.nextRise?.let { r ->
        val az = events.riseAzimuth ?: 0.0
        // (0.33 bug hunt: "tomorrow" was said of any later day; a rise two days away, a few minutes a month just before
        // midnight, read "Rises tomorrow". Now its weekday from the second day on.)
        when (val d = daysAhead(r, now, zone)) {
            0L -> stringResource(R.string.moon_find_rises, f.timeAt(r, zone), dir(az), f.wholeDegrees(az))
            1L -> stringResource(R.string.moon_find_rises_tomorrow, f.timeAt(r, zone), dir(az), f.wholeDegrees(az))
            else -> stringResource(R.string.moon_find_rises_on, f.weekday(now.atZone(zone).toLocalDate().plusDays(d)), f.timeAt(r, zone), dir(az), f.wholeDegrees(az))
        }
    } ?: stringResource(R.string.moon_find_no_rise)
    val setLine = events?.nextSet?.let { s ->
        when (val d = daysAhead(s, now, zone)) {
            0L -> stringResource(R.string.moon_find_sets, f.timeAt(s, zone))
            1L -> stringResource(R.string.moon_find_sets_tomorrow, f.timeAt(s, zone))
            else -> stringResource(R.string.moon_find_sets_on, f.weekday(now.atZone(zone).toLocalDate().plusDays(d)), f.timeAt(s, zone))
        }
    }

    // (Review) The direction is the headline; what the compass is doing is a small line under it.
    val ok = reading != null && !notFlat && !poor
    val headline = when {
        !up -> stringResource(R.string.moon_find_down)
        noSensor || silent || !ok -> stringResource(R.string.moon_find_towards, dir(moon.azimuth))
        ahead -> stringResource(R.string.moon_find_ahead)
        shown!!.relRight -> stringResource(R.string.qibla_turn_right, f.wholeDegrees(rel!!.toDouble()))
        else -> stringResource(R.string.qibla_turn_left, f.wholeDegrees(rel!!.toDouble()))
    }
    val status = when {
        noSensor || silent -> null
        reading == null -> stringResource(R.string.qibla_starting)
        notFlat -> stringResource(R.string.qibla_hold_flat)
        poor -> stringResource(R.string.cal_title)
        else -> null
    }
    val upShort = stringResource(R.string.moon_find_up_short, altText, f.wholeDegrees(moon.azimuth))
    val detail = if (!up) riseLine else if (ok) whereUp else upShort
    val headColor by animateColorAsState(if (ahead) c.success else c.textPrimary, tween(300), label = "findHead")
    // (Review) Off now the card stays about now (it finds the real Moon): said in its title, its contents dimmed, and a
    // way back in it.
    val dim by androidx.compose.animation.core.animateFloatAsState(if (offNow) 0.6f else 1f, tween(200), label = "findDim")

    Column(Modifier.onGloballyPositioned { onScreen = it.boundsInWindow().let { b -> b.width > 0f && b.height > 0f } }) {
        SettingsSection(stringResource(if (offNow) R.string.moon_find_title_now else R.string.moon_find_title)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp, bottom = if (offNow) 6.dp else 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
              Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (noSensor || silent) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        AltitudeGauge(moon.apparentAltitude, up, f, Modifier.width(108.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(headline, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(if (up) stringResource(R.string.moon_find_bearing, f.wholeDegrees(moon.azimuth)) else riseLine,
                                style = MaterialTheme.typography.bodyLarge.merge(Tabular), color = c.textSecondary)
                            Spacer(Modifier.height(6.dp))
                            if (up && setLine != null) Text(setLine, style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = c.textSecondary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(if (silent) R.string.moon_find_silent else R.string.moon_find_no_compass), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f).widthIn(max = 220.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            // (December 2026) While a finger travels through the month the dial holds still (the card is
                            // dimmed then, about now): it is not drawn again for each of the compass's readings (up to 50
                            // a second) while the Moon above follows the finger, and takes up the compass again once the
                            // month comes to rest.
                            val held = remember { doubleArrayOf(Double.NaN) }
                            MoonDial({
                                if (travelling()) held[0].takeIf { !it.isNaN() }
                                else fine()?.trueHeadingDeg.also { held[0] = it ?: Double.NaN }
                            }, target, up, ahead, moon, f, Modifier.fillMaxWidth().aspectRatio(1f).clearAndSetSemantics { })
                        }
                        Spacer(Modifier.width(12.dp))
                        AltitudeGauge(moon.apparentAltitude, up, f, Modifier.width(100.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(headline, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = headColor, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (up && setLine != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(setLine, style = MaterialTheme.typography.bodySmall.merge(Tabular), color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    if (status != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(status, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = if (poor) c.warning else c.textMuted, textAlign = TextAlign.Center,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                .then(if (poor) Modifier.clickable(role = Role.Button) { calibrate = true } else Modifier).padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
              }
                if (offNow) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.moon_back_now), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = c.goldText,
                        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = com.noor.app.ui.components.withTick(onBackToNow))
                            .padding(horizontal = 16.dp, vertical = 14.dp))
                }
            }
        }
    }

    if (calibrate) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        NoorSheet(onDismiss = { calibrate = false }, state = sheet) {
            CalibrationGuide(reading?.assessment, onDone = { scope.launch { sheet.hide() }.invokeOnCompletion { calibrate = false } }, f = f)
        }
    }
}

/** How many days after [now]'s date (at the place) [t] falls: 0 today, 1 tomorrow, 2 the day after. */
internal fun daysAhead(t: Instant, now: Instant, zone: ZoneId): Long =
    java.time.temporal.ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), t.atZone(zone).toLocalDate())

/**
 * What the card's words take from a compass reading (0.33): how far and which way to turn, in whole degrees, whether
 * the phone points at the Moon, and how sure the compass is. Equal for readings that would show the same.
 */
internal data class MoonShown(val relWhole: Long?, val relRight: Boolean, val ahead: Boolean, val assessment: com.noor.prayer.qibla.CompassAssessment) {
    companion object {
        fun of(r: CompassReading, target: Double?, up: Boolean): MoonShown {
            val notFlat = CompassIssue.NOT_FLAT in r.assessment.issues
            val poor = r.assessment.quality == CompassQuality.POOR && !notFlat
            val rel = if (target != null) MoonPointing.relative(target, r.trueHeadingDeg) else null
            val ahead = up && rel != null && MoonPointing.ahead(rel) && !poor && !notFlat
            return MoonShown(rel?.let { Math.round(abs(it)) }, rel != null && rel > 0, ahead, r.assessment)
        }
    }
}

private fun fakeReading(heading: Double) = CompassReading(heading, 0.0, 4.0, 3, 45.0, 45.0, 2.0,
    CompassAssessment(CompassQuality.GOOD, emptySet()), CompassReading.Source.ROTATION_VECTOR, 4)

private const val LRM = "‎"
private fun wholeDegreesSigned(f: Formatter, d: Double): String {
    val n = d.roundToInt()
    return LRM + (if (n < 0) "−" + f.bidiJoin else "") + f.number(abs(n)) + f.bidiJoin + "°" + LRM
}

/**
 * The dial: it turns with the phone, so its letters stay on the real north, east, south and west; the phone's own
 * direction is the mark at the top; the Moon is on the rim at its true bearing, drawn as it looks now (its phase and the
 * tilt of its lit side), and a line runs to it from the middle, gold, green when the phone points at it. Below the
 * horizon the Moon is drawn faint on the rim where it will rise. Before the compass's first reading the dial stands
 * north up, without the phone's mark.
 */
@Composable
private fun MoonDial(headingNow: () -> Double?, target: Double?, up: Boolean, ahead: Boolean, moon: MoonState, f: Formatter, modifier: Modifier) {
    val c = NoorTheme.colors
    val density = LocalDensity.current
    val context = LocalContext.current
    val accent by animateColorAsState(if (ahead) c.success else c.gold, tween(300), label = "moonDialAccent")
    val labels = f.other?.compass ?: if (f.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")
    val paint = remember(density, context) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER; textSize = with(density) { 14.sp.toPx() }
            val plex = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.plex_arabic_semibold) }.getOrNull()
            if (plex != null) typeface = plex else isFakeBoldText = true
        }
    }
    val glyphR = with(density) { 14.dp.toPx() }
    val lit = moon.illuminated.toFloat()
    val limb = moon.brightLimb
    // (December 2026) Two paths kept and drawn again in place: nothing made for each of the compass's readings.
    val notch = remember { Path() }
    val litPath = remember { Path() }
    Canvas(modifier) {
        val heading = headingNow()
        val h = heading ?: 0.0
        val cx = size.width / 2; val cy = size.height / 2
        val r = size.minDimension / 2 - glyphR - 4.dp.toPx()
        val centre = Offset(cx, cy)
        fun pos(bearing: Double, radius: Float): Offset {
            val a = Math.toRadians(bearing - h)
            return Offset(cx + (radius * sin(a)).toFloat(), cy - (radius * cos(a)).toFloat())
        }
        // (Review: on the light page a white dial vanished into its white card.)
        drawCircle(if (c.isDark) c.surface else Color(0xFFF7F7F9), r + 6.dp.toPx(), centre)
        drawCircle(if (c.isDark) c.separator else Color.Black.copy(alpha = 0.08f), r + 6.dp.toPx(), centre, style = Stroke(1.dp.toPx()))
        for (deg in 0 until 360 step 10) {
            val cardinal = deg % 90 == 0; val thirty = deg % 30 == 0
            val len = when { cardinal -> 10.dp.toPx(); thirty -> 7.dp.toPx(); else -> 4.dp.toPx() }
            drawLine(when { deg == 0 -> c.danger; cardinal -> c.textPrimary; thirty -> c.textSecondary; else -> c.textMuted.copy(alpha = 0.45f) },
                pos(deg.toDouble(), r - len), pos(deg.toDouble(), r), strokeWidth = if (cardinal) 1.6.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round)
        }
        labels.forEachIndexed { i, l ->
            val pt = pos(i * 90.0, r - 22.dp.toPx())
            paint.color = (if (i == 0) c.danger else c.textSecondary).toArgb()
            drawContext.canvas.nativeCanvas.drawText(l, pt.x, pt.y + paint.textSize / 3, paint)
        }
        // (Under the Moon: when the phone points at it, the Moon itself is the mark.)
        if (heading != null) {
            // Where the phone points: the fixed mark at the top.
            val top = cy - r - 6.dp.toPx()
            notch.rewind()
            notch.apply {
                moveTo(cx, top + 9.dp.toPx()); lineTo(cx - 7.dp.toPx(), top - 5.dp.toPx()); lineTo(cx + 7.dp.toPx(), top - 5.dp.toPx()); close()
            }
            drawPath(notch, if (ahead) c.success else c.textPrimary)
        }
        if (target != null) {
            val at = pos(target, r)
            if (up) drawLine(accent, centre, pos(target, r - glyphR - 3.dp.toPx()), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            // The Moon as a sign of its phase (review: the picture of a thin crescent read as a dark hole): moonlight
            // where it is lit, grey where it is not, its lit side turned as it is seen, a thin ring.
            val a = if (up) 1f else 0.6f
            drawCircle(MARK_DARK, glyphR, at, alpha = a)
            rotate(litTurn(limb), pivot = at) { drawPath(litShape(at, glyphR, lit, litPath), MARK_LIT, alpha = a) }
            drawCircle(if (up) accent else c.textSecondary, glyphR + 0.75.dp.toPx(), at, style = Stroke(if (up) 1.5.dp.toPx() else 1.dp.toPx()), alpha = if (up) 1f else 0.8f)
        }
        drawCircle(c.background, 6.dp.toPx(), centre)
        drawCircle(accent, 4.dp.toPx(), centre)
    }
}

private val MARK_LIT = Color(0xFFF3EBD8)
private val MARK_DARK = Color(0xFF595959)

/**
 * The lit part of a Moon of radius [r] at [c] with lit share [k], its Sun towards +x (turned into place by [litTurn]):
 * the half disc towards the Sun, bounded on the other side by the terminator, a half ellipse whose half-width is
 * r·(1 − 2k) (towards the Sun for a crescent, away from it for a gibbous Moon).
 */
internal fun litShape(c: Offset, r: Float, k: Float, into: Path = Path()): Path {
    val e = r * (1f - 2f * k.coerceIn(0f, 1f))
    into.rewind()
    return into.apply {
        moveTo(c.x, c.y - r)
        arcTo(Rect(c, r), -90f, 180f, false)
        val aw = abs(e).coerceAtLeast(0.01f)
        arcTo(Rect(c.x - aw, c.y - r, c.x + aw, c.y + r), 90f, if (e >= 0f) -180f else 180f, false)
        close()
    }
}

/**
 * The turn (degrees, clockwise on the screen) taking +x to the bright limb's direction: [brightLimb] is from the zenith
 * (up), counter-clockwise as seen (MoonState), so its direction on the screen (y down) is (−sin θ, −cos θ).
 */
internal fun litTurn(brightLimb: Double): Float {
    val t = Math.toRadians(brightLimb)
    return Math.toDegrees(kotlin.math.atan2(-cos(t), -sin(t))).toFloat()
}

/**
 * How high the Moon stands: a quarter circle seen from the side, the horizon at its foot and the zenith at its top, the
 * Moon on it at its apparent altitude, its figure under it ("32°", "Above the horizon"). Below the horizon, under the line, faint.
 * Mirrored in Arabic (the horizon runs from the right).
 */
@Composable
private fun AltitudeGauge(altitude: Double, up: Boolean, f: Formatter, modifier: Modifier) {
    val c = NoorTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // (Below the horizon: how far below, so named; never "−23° above the horizon".)
    val label = stringResource(if (up) R.string.moon_find_altitude else R.string.moon_find_down)
    val value = wholeDegreesSigned(f, abs(altitude))
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1.05f)) {
            val pad = 8.dp.toPx()
            // (Room under the horizon for a Moon below it.)
            val r = minOf(size.width - 2 * pad, size.height - pad - 17.dp.toPx())
            val ox = if (rtl) size.width - pad else pad
            val oy = pad + r
            val sx = if (rtl) -1f else 1f
            fun pt(alt: Double, rr: Float) = Offset(ox + sx * rr * cos(Math.toRadians(alt)).toFloat(), oy - rr * sin(Math.toRadians(alt)).toFloat())
            // The sky's quarter, the horizon, ticks every 30°.
            val arc = Path().apply {
                moveTo(ox, oy); lineTo(pt(0.0, r).x, oy)
                arcTo(Rect(Offset(ox, oy), r), if (rtl) 180f else 0f, if (rtl) 90f else -90f, false)
                close()
            }
            drawPath(arc, c.textPrimary.copy(alpha = if (c.isDark) 0.06f else 0.05f))
            drawArc(c.separator, if (rtl) 180f else -90f, 90f, false, Offset(ox - r, oy - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(1.dp.toPx()))
            drawLine(c.textMuted, Offset(ox, oy), pt(0.0, r + 2.dp.toPx()), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            val alt = altitude.coerceIn(-8.0, 90.0)
            val m = pt(alt, r)
            drawLine(if (up) c.gold else c.textMuted.copy(alpha = 0.5f), Offset(ox, oy), m, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(c.background, 7.dp.toPx(), m, alpha = if (up) 1f else 0.6f)
            drawCircle(if (up) c.gold else c.textMuted, 5.5.dp.toPx(), m, alpha = if (up) 1f else 0.6f)
            drawCircle(c.textPrimary, 2.5.dp.toPx(), Offset(ox, oy))
        }
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Tabular).copy(fontSize = 22.sp, fontWeight = FontWeight.Medium),
            color = if (up) c.textPrimary else c.textMuted, maxLines = 1)
        // (Polish hunt, 16 December 2026) As many lines as it needs with large text: at 2.0 "Above the horizon" lost "horizon".
        // (25 December 2026) And no word broken inside, as "horizonte" was there.
        com.noor.app.ui.components.WholeWords(label, MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.Center), c.textMuted)
    }
}

/** (0.29) The eight compass points' words (shared with the page's rows). */
internal val DIRECTIONS = intArrayOf(
    R.string.moon_dir_n, R.string.moon_dir_ne, R.string.moon_dir_e, R.string.moon_dir_se,
    R.string.moon_dir_s, R.string.moon_dir_sw, R.string.moon_dir_w, R.string.moon_dir_nw,
)
