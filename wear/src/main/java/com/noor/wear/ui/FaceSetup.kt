package com.noor.wear.ui

import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.noor.prayer.WatchFaces
import com.noor.wear.R
import com.noor.wear.data.StatusPublisher
import com.noor.wear.facepush.FacePush
import com.noor.wear.facepush.FaceState
import kotlinx.coroutines.launch

/**
 * The Noor watch face on the watch (0.9.8): add it, keep it up to date, make it the active face (once, as Wear OS
 * allows), and choose its design and colour here as well as from the phone.
 */
private class FaceFlow(val push: FacePush) {
    var state by mutableStateOf<FaceState?>(null)
    var busy by mutableStateOf(false)
    var permissionBlocked by mutableStateOf(false)
}

@Composable
private fun rememberFaceFlow(autoStart: Boolean): Triple<FaceFlow, () -> Unit, (String) -> Unit> {
    val context = LocalContext.current
    val activity = currentActivity()
    val flow = remember { FaceFlow(FacePush(context)) }
    val scope = rememberCoroutineScope()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            if (granted) { flow.busy = true; flow.state = flow.push.activate(); flow.busy = false }
            else flow.permissionBlocked = activity?.let {
                !ActivityCompat.shouldShowRequestPermissionRationale(it, FacePush.PERMISSION_ACTIVATE)
            } ?: true
            StatusPublisher.publish(context)
        }
    }
    // Brings the chosen face onto the watch, then (if this app still may) asks to make it the active one.
    suspend fun settle(start: FaceState) {
        var st = start
        if (st is FaceState.Ready && (!st.installed || st.updateAvailable)) st = flow.push.installOrUpdate()
        if (st is FaceState.Ready && st.installed && !st.active && !st.activationUsed) {
            if (context.checkSelfPermission(FacePush.PERMISSION_ACTIVATE) == PackageManager.PERMISSION_GRANTED) st = flow.push.activate()
            else permission.launch(FacePush.PERMISSION_ACTIVATE)
        }
        flow.state = st
    }
    val run: () -> Unit = {
        scope.launch {
            flow.busy = true
            settle(flow.push.state())
            flow.busy = false
            StatusPublisher.publish(context)
        }
    }
    val choose: (String) -> Unit = { id ->
        scope.launch {
            flow.busy = true
            settle(flow.push.choose(id))
            flow.busy = false
            StatusPublisher.publish(context)
        }
    }
    LaunchedEffect(Unit) {
        flow.state = flow.push.state()
        if (autoStart) run()
    }
    return Triple(flow, run, choose)
}

/** The face entry at the end of Settings: what is on the watch, and the designs. */
@Composable
fun FaceSection(autoStart: Boolean) {
    val (flow, run, choose) = rememberFaceFlow(autoStart)
    val s = flow.state ?: return
    if (s is FaceState.Unsupported || s is FaceState.NotBundled) return // Nothing the user can act on here.
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.watch_face), style = Type.row, color = Ink)
        Spacer(Modifier.height(5.dp))
        FaceStatus(flow, run)
        if (s is FaceState.Ready && !flow.busy) FacePicker(s.chosen, choose)
    }
}

/** Full-screen version, opened from the phone or from a link. */
@Composable
fun FaceSetupScreen() {
    val (flow, run, choose) = rememberFaceFlow(autoStart = true)
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    PageScaffold(listState) {
        NoorList(listState) {
            item { Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(56.dp), tint = Color.Unspecified) }
            item { Text(stringResource(R.string.watch_face), style = Type.title, color = Ink, textAlign = TextAlign.Center) }
            item {
                when (val s = flow.state) {
                    null -> CircularProgressIndicator(Modifier.size(28.dp))
                    is FaceState.Unsupported -> Info(stringResource(R.string.face_needs_wear6))
                    is FaceState.NotBundled -> Info(stringResource(R.string.face_unavailable))
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) { FaceStatus(flow, run) }
                }
            }
            (flow.state as? FaceState.Ready)?.let { s -> if (!flow.busy) item { FacePicker(s.chosen, choose) } }
        }
    }
}

@Composable
private fun Info(text: String) = Text(text, style = Type.detail, color = Quiet, textAlign = TextAlign.Center)

/** "Horizon · Gold" (the original face has its own colours). */
@Composable
internal fun faceName(id: String?): String {
    val c = WatchFaces.parse(id) ?: return ""
    val design = stringResource(designName(c.design))
    return if (c.design == WatchFaces.Design.ORIGINAL) design else design + " · " + stringResource(colourName(c.colour))
}

internal fun designName(d: WatchFaces.Design) = when (d) {
    WatchFaces.Design.HORIZON -> R.string.face_design_horizon
    WatchFaces.Design.DIAL -> R.string.face_design_dial
    WatchFaces.Design.MINIMAL -> R.string.face_design_minimal
    WatchFaces.Design.ORIGINAL -> R.string.face_design_original
}

internal fun colourName(c: WatchFaces.Colour) = when (c) {
    WatchFaces.Colour.GOLD -> R.string.face_colour_gold
    WatchFaces.Colour.EMERALD -> R.string.face_colour_emerald
    WatchFaces.Colour.TURQUOISE -> R.string.face_colour_turquoise
    WatchFaces.Colour.ROSE -> R.string.face_colour_rose
    WatchFaces.Colour.SILVER -> R.string.face_colour_silver
}

@Composable
private fun FaceStatus(flow: FaceFlow, run: () -> Unit) {
    val s = flow.state
    when {
        flow.busy -> Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(Modifier.size(20.dp)); Info(stringResource(R.string.face_working)) }
        s is FaceState.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Info(stringResource(R.string.face_error, s.message))
            PrimaryButton(stringResource(R.string.try_again), run, Modifier.padding(top = 6.dp))
        }
        s is FaceState.Ready && s.active && !s.updateAvailable -> Info(stringResource(R.string.face_in_use, faceName(s.installedVariant)))
        // Wear OS lets an app make its face active only once: from here the user chooses it, and that is no error.
        s is FaceState.Ready && !s.updateAvailable && (s.needsPick || (flow.permissionBlocked && s.installed && !s.active)) ->
            Info(stringResource(R.string.face_pick_hint))
        s is FaceState.Ready -> {
            val label = when {
                !s.installed -> R.string.face_install
                s.updateAvailable -> R.string.face_update
                else -> R.string.face_activate
            }
            PrimaryButton(stringResource(label), run)
        }
    }
}

/** Design and colour, chosen on the watch (the phone's editor offers the same, with large previews). */
@Composable
internal fun FacePicker(chosen: String, choose: (String) -> Unit) {
    val c = WatchFaces.parse(chosen) ?: WatchFaces.DEFAULT
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.face_design), style = Type.detail, color = Quiet)
        for (d in WatchFaces.Design.entries) {
            val selected = d == c.design
            NoorChip(stringResource(designName(d)), null, { choose(WatchFaces.Choice(d, c.colour).id) },
                modifier = Modifier.padding(top = 4.dp).semantics { this.selected = selected },
                leading = { FaceThumb(d, Color(c.colour.argb)) },
                trailing = if (selected) ({ Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = Gold) }) else null)
        }
        if (c.design != WatchFaces.Design.ORIGINAL) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.face_colour), style = Type.detail, color = Quiet)
            // Five 40 dp swatches in two rows, all in view (a row that scrolls sideways would fight the swipe that
            // closes the page). The chosen one has a ring round it.
            for (rowOf in WatchFaces.Colour.entries.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    for (col in rowOf) {
                        val selected = col == c.colour
                        val name = stringResource(colourName(col))
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .clickable { choose(WatchFaces.Choice(c.design, col).id) }
                                .then(if (selected) Modifier.border(2.dp, Ink, CircleShape).padding(5.dp) else Modifier)
                                .background(Color(col.argb), CircleShape)
                                .semantics { contentDescription = name; this.selected = selected },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A small picture of a design in the chosen colour, at the start of its row: a sketch of the face's main lines
 * (Horizon: the time over dunes; Dial: hands; Minimal: the time alone; Original: the 1.3.2 face's ring), not the face
 * itself.
 */
@Composable
private fun FaceThumb(design: WatchFaces.Design, colour: Color) {
    Canvas(Modifier.size(36.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(r, r)
        drawCircle(Color.Black, r, c)
        drawCircle(PlatterHigh, r - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        val bar = 3.2.dp.toPx()
        when (design) {
            WatchFaces.Design.HORIZON -> {
                drawArc(colour, 150f, 240f, false, Offset(3.dp.toPx(), 3.dp.toPx()), Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                drawLine(Ink, Offset(r - 8.dp.toPx(), r - 1.dp.toPx()), Offset(r + 8.dp.toPx(), r - 1.dp.toPx()), bar, StrokeCap.Round)
                drawArc(colour.copy(alpha = 0.55f), 0f, 180f, true, Offset(r - 13.dp.toPx(), r + 3.dp.toPx()), Size(26.dp.toPx(), 20.dp.toPx()))
            }
            WatchFaces.Design.DIAL -> {
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    drawCircle(if (i % 3 == 0) colour else Quiet, 0.9.dp.toPx(), Offset(r + ((r - 5.dp.toPx()) * kotlin.math.cos(a)).toFloat(), r + ((r - 5.dp.toPx()) * kotlin.math.sin(a)).toFloat()))
                }
                drawLine(Ink, c, Offset(r, r - 9.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                drawLine(Ink, c, Offset(r + 6.dp.toPx(), r + 3.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                drawCircle(colour, 1.8.dp.toPx(), c)
            }
            WatchFaces.Design.MINIMAL -> {
                drawLine(Ink, Offset(r - 10.dp.toPx(), r - 1.dp.toPx()), Offset(r + 10.dp.toPx(), r - 1.dp.toPx()), 4.4.dp.toPx(), StrokeCap.Round)
                drawLine(colour, Offset(r - 6.dp.toPx(), r + 7.dp.toPx()), Offset(r + 6.dp.toPx(), r + 7.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
            }
            WatchFaces.Design.ORIGINAL -> {
                // (0.32 review: one bar in a ring read as a "remove" sign) The ring, the time and a quieter line under it.
                drawCircle(Gold, r - 4.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                drawLine(Ink, Offset(r - 7.dp.toPx(), r - 2.5.dp.toPx()), Offset(r + 7.dp.toPx(), r - 2.5.dp.toPx()), bar, StrokeCap.Round)
                drawLine(Quiet, Offset(r - 4.dp.toPx(), r + 4.dp.toPx()), Offset(r + 4.dp.toPx(), r + 4.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
                drawCircle(Gold, 1.4.dp.toPx(), Offset(r, 6.dp.toPx()))
            }
        }
    }
}
