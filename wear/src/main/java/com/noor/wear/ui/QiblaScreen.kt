package com.noor.wear.ui

import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.noor.prayer.WatchConfig
import com.noor.prayer.qibla.CompassIssue
import com.noor.prayer.qibla.CompassQuality
import com.noor.prayer.qibla.Qibla
import com.noor.prayer.qibla.QiblaResult
import com.noor.shared.compass.CompassAvailability
import com.noor.shared.compass.CompassReading
import com.noor.shared.compass.CompassSensor
import com.noor.wear.R
import com.noor.wear.WearText
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Within this many degrees the watch counts as facing the Qibla (the phone uses the same). */
private const val ALIGN_IN = 3.0
/** ...and stops counting only beyond this, so the confirmation does not flicker at the edge. */
private const val ALIGN_OUT = 6.0

/** The field the screen turns to on arrival: Ink reads on it at 7:1 and more. */
private val ArrivalCentre = Color(0xFF0E5E3B)
private val ArrivalEdge = Color(0xFF042417)

/** The Qibla compass on the wrist: hold the watch level, turn until the Kaaba reaches the mark at 12 o'clock. */
@Composable
fun QiblaScreen(c: WatchConfig, t: WearText) {
    val ctx = LocalContext.current
    val sensor = remember { CompassSensor(ctx.applicationContext, SensorManager.SENSOR_DELAY_UI) }
    val flow = remember(c.point) { sensor.readings(c.point) }
    val reading by flow.collectAsStateWithLifecycle(initialValue = null)
    // Kept awake while the user holds the watch still and looks at it, but not forever.
    var keepOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(3 * 60_000L); keepOn = false }
    if (keepOn) KeepScreenOn()
    QiblaContent(c, t, reading, sensor.availability == CompassAvailability.Available)
}

@Composable
fun QiblaContent(c: WatchConfig, t: WearText, reading: CompassReading?, hasCompass: Boolean) {
    val q = remember(c.point) { Qibla.from(c.point) }
    val ctx = LocalContext.current
    val haptics = remember(ctx) { Haptics(ctx) }
    val heading = reading?.trueHeadingDeg
    val turn = heading?.let { Qibla.turn(it, q.bearingDeg) }
    val usable = reading != null && reading.assessment.quality != CompassQuality.POOR && CompassIssue.NOT_FLAT !in reading.assessment.issues
    val wasAligned = remember { mutableStateOf(false) }
    val aligned = usable && turn != null && abs(turn) <= (if (wasAligned.value) ALIGN_OUT else ALIGN_IN)
    SideEffect { wasAligned.value = aligned }
    LaunchedEffect(aligned) { if (aligned) haptics.success() }

    // No clock on this screen: 12 o'clock is the pointer.
    ScreenScaffold { _ ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!hasCompass || q.veryClose) {
                StaticQibla(q, t, if (q.veryClose) stringResource(R.string.qibla_in_makkah) else stringResource(R.string.qibla_no_compass))
                return@Box
            }
            Dial(heading, q.bearingDeg, turn, aligned, usable, reading?.headingAccuracyDeg, t)
            Centre(q, t, turn, aligned, reading)
        }
    }
}

@Composable
private fun Dial(heading: Double?, qibla: Double, turn: Double?, aligned: Boolean, usable: Boolean, accuracyDeg: Double?, t: WearText) {
    // On arrival the whole screen turns to a green field and the marks to white.
    val accent by animateColorAsState(if (aligned) Ink else Gold, tween(350), label = "qiblaAccent")
    val arrival by animateFloatAsState(if (aligned) 1f else 0f, tween(450), label = "qiblaArrival")
    val measurer = rememberTextMeasurer()
    val kaaba = painterResource(R.drawable.ic_qibla)
    val cardinals = DialLetters.of(t)
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2f
        val centre = Offset(size.width / 2f, size.height / 2f)
        if (arrival > 0f) drawCircle(Brush.radialGradient(listOf(ArrivalCentre, ArrivalEdge), centre, r), r, centre, alpha = arrival)
        val h = (heading ?: 0.0).toFloat()
        val dim = if (usable && heading != null) 1f else 0.4f

        // The bezel turns with the world: a tick every 5°, longer and brighter every 30°, letters at the cardinal points.
        rotate(-h, centre) {
            for (i in 0 until 72) {
                val major = i % 6 == 0
                val len = if (major) 10.dp.toPx() else 5.dp.toPx()
                val a = Math.toRadians(i * 5.0 - 90.0)
                val outer = r - 5.dp.toPx()
                drawLine(
                    Color.White.copy(alpha = (if (major) 0.9f else 0.32f) * dim),
                    Offset(centre.x + (outer * cos(a)).toFloat(), centre.y + (outer * sin(a)).toFloat()),
                    Offset(centre.x + ((outer - len) * cos(a)).toFloat(), centre.y + ((outer - len) * sin(a)).toFloat()),
                    strokeWidth = if (major) 2.2.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round,
                )
            }
            cardinals.forEachIndexed { i, s ->
                val a = Math.toRadians(i * 90.0 - 90.0)
                val rr = r - DialLetters.inset.toPx()
                val layout = measurer.measure(s, DialLetters.style.copy(color = (if (i == 0) Tint.Red else Ink).copy(alpha = dim)))
                val p = Offset(centre.x + (rr * cos(a)).toFloat(), centre.y + (rr * sin(a)).toFloat())
                // Letters stay upright for the reader.
                rotate(h, p) { drawText(layout, topLeft = p - Offset(layout.size.width / 2f, layout.size.height / 2f)) }
            }
        }

        val inset = 3.dp.toPx()
        val arcTopLeft = Offset(inset, inset) + Offset((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
        val arcSize = Size(size.minDimension - inset * 2, size.minDimension - inset * 2)
        if (heading != null) {
            // The way to turn: a faint arc along the rim from the mark at 12 o'clock to the Kaaba.
            if (turn != null && usable && !aligned) {
                drawArc(Gold.copy(alpha = 0.30f), -90f, turn.toFloat(), useCenter = false, topLeft = arcTopLeft, size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            // The Kaaba on the rim, with a beam as wide as the sensor's own uncertainty.
            val rel = (qibla - heading).toFloat()
            val spread = (accuracyDeg ?: 8.0).coerceIn(3.0, 30.0).toFloat()
            rotate(rel, centre) {
                drawArc(accent.copy(alpha = 0.9f * dim), -90f - spread, spread * 2, useCenter = false, topLeft = arcTopLeft, size = arcSize,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
                val k = 22.dp.toPx()
                val kc = Offset(centre.x, centre.y - r + 14.dp.toPx())
                drawCircle(accent.copy(alpha = dim), k / 2f, kc)
                val icon = 14.dp.toPx()
                translate(kc.x - icon / 2f, kc.y - icon / 2f) {
                    with(kaaba) { draw(Size(icon, icon), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(if (aligned) ArrivalEdge else OnGold)) }
                }
            }
        }

        // The fixed mark at 12 o'clock: where the arm points.
        val markTop = Offset(centre.x, 2.dp.toPx())
        drawLine(Ink, markTop, markTop + Offset(0f, 8.dp.toPx()), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun Centre(q: QiblaResult, t: WearText, turn: Double?, aligned: Boolean, reading: CompassReading?) {
    val issues = reading?.assessment?.issues.orEmpty()
    // 0.25: one order at a time. While the compass is starting, the wrist is tilted or the calibration is poor there
    // is no figure to trust, so none is shown: only what to do, with its sign.
    val notLevel = CompassIssue.NOT_FLAT in issues
    val poor = reading != null && reading.assessment.quality == CompassQuality.POOR
    val hint = when {
        reading == null -> stringResource(R.string.qibla_starting)
        notLevel -> stringResource(R.string.qibla_hold_level)
        poor -> stringResource(R.string.qibla_calibrate)
        else -> null
    }
    val main = when {
        turn == null || hint != null -> null
        aligned -> stringResource(R.string.qibla_facing)
        else -> t.degrees(abs(turn))
    }
    val sub = when {
        turn == null || aligned || hint != null -> null
        turn > 0 -> stringResource(R.string.qibla_turn_right)
        else -> stringResource(R.string.qibla_turn_left)
    }
    // Under the figure, two short lines that say what they are: "Qibla 258°" (the bearing, not the turn) and the
    // distance. Short, so they stay clear of the turning letters; a screen reader hears the full sentence.
    val bearing = stringResource(R.string.qibla_bearing_label, t.degrees(q.bearingDeg))
    val distance = stringResource(R.string.qibla_distance, t.count(q.distanceKm.toLong()))
    val spokenSummary = stringResource(R.string.qibla_summary, t.degrees(q.bearingDeg), t.count(q.distanceKm.toLong()))
    // The arrival: the check lands with a spring.
    val land by animateFloatAsState(if (aligned) 1f else 0.6f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "qiblaLand")
    // 0.37: the words whole ("Nach rechts drehen", "Gira a la izquierda": until 0.36 "Nach", "Gira a la", the same for right and
    // left, and turning right without the arrow), and all of it clear of the dial's turning letters (QiblaMiddle.kt).
    Box(
        Modifier.fillMaxSize().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = listOfNotNull(main, sub, hint ?: spokenSummary).joinToString(". ")
        },
    ) {
        val ink = if (aligned) Ink else Quiet
        // The room the letters leave in the middle, and beside the arrow at the words' height.
        val clear = Screen.width() / 2 - 42.dp
        val wide = clear * 1.86f - 20.dp
        val small = with(LocalDensity.current) { 11.dp.toSp() }
        if (hint != null) {
            val sign = if (reading != null) Head(emptyList(), 40.dp, 26.dp, box = 40.dp, below = 6.dp) else null
            val style = rememberWhole(hint, Type.body, clear * 1.7f, 62.dp, 4) ?: Type.body.copy(fontSize = small)
            val m = rememberMiddle(t, sign, hint, style, clear * 1.7f, lines = 4, least = 11.dp, arrow = false, notes = emptyList(), notesStyle = Type.note)
            if (sign != null) PutSign(m.headAt) {
                Icon(painterResource(if (notLevel) R.drawable.ic_level else R.drawable.ic_figure8), null, Modifier.testTag("qibla_sign").size(with(LocalDensity.current) { m.head.toDp() }), tint = Gold)
            }
            Put(m.words, style, m.wordsPx, Ink, m.wordsAt, line = m.wordsLine)
        } else if (aligned && main != null) {
            val style = rememberWhole(main, Type.title, clear * 1.7f, 48.dp, 2) ?: Type.title.copy(fontSize = small)
            val m = rememberMiddle(t, Head(emptyList(), 38.dp, 28.dp, box = 38.dp, below = 4.dp), main, style, clear * 1.7f, lines = 2, least = 12.5.dp, arrow = false, notes = listOf(bearing, distance), notesStyle = Type.note)
            val disc = with(LocalDensity.current) { m.head.toDp() }
            PutSign(m.headAt) {
                Box(Modifier.testTag("qibla_sign").size(disc).scale(land).background(Ink, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(disc * 0.68f), tint = ArrivalCentre)
                }
            }
            Put(m.words, style, m.wordsPx, Ink, m.wordsAt, line = m.wordsLine)
            m.notesAt.forEachIndexed { i, y -> Put(if (i == 0) bearing else distance, Type.note, m.notesPx, ink, y) }
        } else if (main != null && sub != null && turn != null) {
            // One line, a little smaller where it must be, and where that would be too small to read at a glance, two.
            val oneLine = rememberWhole(sub, Type.row, wide, 40.dp, 1, least = 12.5.dp)
            val twoLines = rememberWhole(sub, Type.row, wide, 34.dp, 2) ?: Type.row.copy(fontSize = small)
            // Three figures ("120°") a size down, and so where the way to turn takes two lines below it.
            // (Fitted for every figure of as many digits, so that nothing moves as the degrees count down.)
            val three = abs(turn) >= 99.5
            val figures = remember(t, three) { (if (three) 100..180 else 0..99).map { t.degrees(it.toDouble()) } }
            val own = with(LocalDensity.current) { (if (three || oneLine == null) Screen.sp(38f, 50f) else Screen.sp(46f, 56f)).toDp() }
            val m = rememberMiddle(t, Head(figures, own, 28.dp, box = own * 0.94f, below = 2.dp), sub, oneLine ?: twoLines, wide,
                lines = if (oneLine != null) 1 else 2, least = 12.5.dp, arrow = true, notes = listOf(bearing, distance), notesStyle = Type.note)
            Put(main, Type.numeral(main, 1.sp).copy(textDirection = TextDirection.Ltr), m.head, Ink, m.headAt, line = 1.12f)
            // The arrow is on the side it points to, whatever the language: right is right.
            val beside = with(LocalDensity.current) { (TurnArrow + TurnArrowGap).toPx() } / 2
            val away = with(LocalDensity.current) { TurnArrowGap.toPx() } / 2 + m.wordsHalf
            Put(m.words, oneLine ?: twoLines, m.wordsPx, Gold, m.wordsAt, x = if (turn > 0) -beside else beside, line = m.wordsLine)
            PutSign(m.wordsMiddle, x = if (turn > 0) away else -away) {
                Icon(painterResource(R.drawable.ic_arrow), null, Modifier.testTag("qibla_arrow").size(TurnArrow).graphicsLayer { scaleX = if (turn > 0) 1f else -1f }, tint = Gold)
            }
            m.notesAt.forEachIndexed { i, y -> Put(if (i == 0) bearing else distance, Type.note, m.notesPx, ink, y) }
        }
    }
}

/** Without a compass (or inside Makkah): the bearing in words and numbers, nothing pretending to point. */
@Composable
private fun StaticQibla(q: QiblaResult, t: WearText, note: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
        RoundSign(R.drawable.ic_qibla, Tint.Gold, size = 34.dp)
        Numeral(t.degrees(q.bearingDeg), Screen.sp(44f, 52f), Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.qibla_true_north), style = Type.row, color = Gold, textAlign = TextAlign.Center)
        // (0.37: at the largest text the note stands lower, where the round screen is narrower: whole there too, a little smaller.)
        val large = LocalDensity.current.fontScale > 1.1f
        WholeText(note, Type.detail, Quiet, width = if (large) Screen.width() * 0.6f else Screen.width() - 56.dp, height = if (large) 44.dp else 54.dp, lines = 3,
            modifier = Modifier.padding(top = 6.dp), least = 10.dp)
    }
}

/** Keeps the display on while this is on screen (the user is holding the watch still, not touching it). */
@Composable
private fun KeepScreenOn() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
