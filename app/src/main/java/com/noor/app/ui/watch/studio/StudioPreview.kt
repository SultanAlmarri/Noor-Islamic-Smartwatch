package com.noor.app.ui.watch.studio

import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** The watch's battery is not known on the phone: the preview shows a typical level. */
internal const val PREVIEW_BATTERY = 0.76f

/**
 * The face exactly as the watch draws it: the same [FaceRenderer] with the same [FaceData], built from the very
 * configuration the phone sends the watch. [clock] fixes the moment (tests, template cards); otherwise it runs live,
 * redrawing each second without recomposing.
 */
@Composable
fun FaceCanvas(
    design: FaceDesign, config: WatchConfig?, ambient: Boolean, modifier: Modifier = Modifier,
    clock: ZonedDateTime? = null, deviceLang: com.noor.prayer.text.Lang = com.noor.prayer.text.Langs.EN, description: String? = null,
) {
    val context = LocalContext.current
    val renderer = remember { FaceRenderer(context, StudioRepository.fonts(context)) }
    val frame = remember { FaceFrame() }
    val bounds = remember { Rect() }
    // (The clock is the device's, as on the watch; the place's zone is for the prayer times only.)
    val zone = ZoneId.systemDefault()
    val live = produceState(clock ?: ZonedDateTime.now(zone), clock, zone) {
        if (clock != null) { value = clock; return@produceState }
        while (true) { value = ZonedDateTime.now(zone); delay(1000 - System.currentTimeMillis() % 1000) }
    }
    // The second is read only where the face is drawn, so a new second redraws it without composing it again; the
    // composition follows the minute alone (the face's data are built once a minute).
    val minute by remember(live) { derivedStateOf { live.value.toEpochSecond() / 60 } }
    val data = remember(design, config, minute, deviceLang) {
        // (The moment the minute changed: the same value, read without making this composition follow every second.)
        val at = Snapshot.withoutReadObservation { live.value }
        // (0.32: heart rate and steps are the phone's sample numbers, said to be so beside the preview.)
        FaceData.build(design, config, at.toInstant(), zone, PREVIEW_BATTERY, deviceLang = deviceLang, health = com.noor.prayer.face.FaceHealth.SAMPLE)
    }
    Canvas(modifier.aspectRatio(1f).clip(CircleShape).semantics { if (description != null) contentDescription = description }) {
        val t = live.value
        bounds.set(0, 0, size.width.toInt(), size.height.toInt())
        frame.set(t.hour, t.minute, t.second, ambient)
        if (ambient && design.pixelShift) {
            val (x, y) = FaceFrame.shiftFor(t.minute, size.width * 0.012f); frame.shiftX = x; frame.shiftY = y
        } else { frame.shiftX = 0f; frame.shiftY = 0f }
        drawIntoCanvas { renderer.draw(it.nativeCanvas, bounds, design, data, frame) }
    }
}

/** The ARGB int of a Compose colour (for the design's colours). */
internal fun Color.argb(): Int = toArgb()

/** A fixed moment for pictures that must not move (template cards in tests). */
internal fun fixedMoment(zone: ZoneId): ZonedDateTime = Instant.parse("2026-11-16T10:09:30Z").atZone(zone)
