package com.noor.wear.studio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Rect
import android.os.BatteryManager
import android.text.format.DateFormat
import android.view.SurfaceHolder
import androidx.wear.watchface.ComplicationSlot
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.DrawMode
import androidx.wear.watchface.Renderer
import androidx.wear.watchface.TapEvent
import androidx.wear.watchface.TapType
import androidx.wear.watchface.WatchFace
import androidx.wear.watchface.WatchFaceService
import androidx.wear.watchface.WatchFaceType
import androidx.wear.watchface.WatchState
import androidx.wear.watchface.CanvasType
import androidx.wear.watchface.style.CurrentUserStyleRepository
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.Hands
import com.noor.prayer.face.TapAction
import com.noor.wear.NoorWearApp
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Minhad Studio (0.18): the watch face the user designs on the phone, drawn by this app with the same renderer as the
 * phone's editor ([FaceRenderer]). It reads the design the phone sent ([StudioStore]) and the same settings the rest
 * of the app uses, redraws at once when either changes, and works on its own with the default design.
 *
 * Frames: once a second when it shows seconds, every 15 s otherwise (the minute and the countdown stay current to the
 * second they change, since frames line up with the clock); once a minute always-on, which the system decides.
 */
class StudioFaceService : WatchFaceService() {
    /** The design now, for the heart rate and steps slots' touch areas (which follow where the design draws them). */
    @Volatile private var current: FaceDesign = FaceDesign()

    /**
     * 0.32: two complication slots, heart rate and steps, fed by Samsung Health's own complications (the system's step
     * count and heart rate after them): the face measures nothing itself ([HealthSlots]).
     */
    override fun createComplicationSlotsManager(currentUserStyleRepository: CurrentUserStyleRepository): ComplicationSlotsManager {
        current = StudioStore.design(this)
        return HealthSlots.manager(this, currentUserStyleRepository) { current }
    }

    override suspend fun createWatchFace(
        surfaceHolder: SurfaceHolder,
        watchState: WatchState,
        complicationSlotsManager: ComplicationSlotsManager,
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): WatchFace {
        val renderer = StudioRenderer(this, surfaceHolder, watchState, currentUserStyleRepository, complicationSlotsManager) { current = it }
        return WatchFace(WatchFaceType.DIGITAL, renderer).setTapListener(renderer)
    }

    /**
     * 0.37 (bug hunt): another face was chosen (or the watch is letting this one go): the phone is told how it stands.
     * Until 0.36 it was told only when this face began, and its Watch page and editor went on saying "Showing on your
     * watch". (After a moment, so that the watch already names its new face; not on the face's own scope, which has ended.)
     */
    override fun onDestroy() {
        super.onDestroy()
        val app = applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { kotlinx.coroutines.delay(3_000); com.noor.wear.data.StatusPublisher.publish(app) }
    }
}

private class StudioRenderer(
    private val context: Context,
    surfaceHolder: SurfaceHolder,
    watchState: WatchState,
    styles: CurrentUserStyleRepository,
    private val slots: ComplicationSlotsManager,
    private val onDesign: (FaceDesign) -> Unit,
) : Renderer.CanvasRenderer2<StudioRenderer.Assets>(surfaceHolder, styles, watchState, CanvasType.HARDWARE, 15_000L, false),
    WatchFace.TapListener {

    class Assets : Renderer.SharedAssets { override fun onDestroy() {} }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val face = FaceRenderer(context, StudioStore.fonts(context))
    private val frame = FaceFrame()
    private val lastBounds = Rect()

    @Volatile private var design: FaceDesign = StudioStore.design(context)
    @Volatile private var config: WatchConfig? = null
    private var battery: Float? = null
    private var data: FaceData? = null
    /** The moment and the zone [data] was built for ([StudioSnapshot.stale]). */
    private var builtAt: Instant? = null
    private var builtZone: java.time.ZoneId? = null
    private var dirty = true
    private var health: com.noor.prayer.face.FaceHealth? = null
    /** (0.36) When the numbers were last kept for the watch's face page (the real clock, ms). */
    private var healthKeptAt = 0L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val b = if (level >= 0 && scale > 0) level / scale.toFloat() else null
            if (b != battery) { battery = b; dirty = true; invalidate() }
        }
    }

    /**
     * 0.33: the battery is listened to only while the design shows it. Until 0.32 every face listened, and each percent
     * the battery lost rebuilt the face's snapshot and drew an extra frame, always-on included, for a figure it did not show.
     */
    private var batteryListened = false

    private fun listenToBattery(on: Boolean) {
        if (on == batteryListened) return
        batteryListened = on
        if (on) context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        else { runCatching { context.unregisterReceiver(batteryReceiver) }; battery = null }
    }

    init {
        scope.launch {
            StudioStore.designs(context).collectLatest { d ->
                design = d; dirty = true; onDesign(d)
                listenToBattery(StudioSnapshot.showsBattery(d))
                interactiveDrawModeUpdateDelayMillis = if (d.seconds) 1_000L else 15_000L
                invalidate()
            }
        }
        scope.launch {
            (context.applicationContext as NoorWearApp).config.config.collectLatest { c -> config = c; dirty = true; invalidate() }
        }
        // The face has just been chosen (or the watch restarted with it): tell the phone, whose editor says so.
        // (Off the face's drawing thread: the report plans the alerts and reads files.)
        scope.launch(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(3_000); com.noor.wear.data.StatusPublisher.publish(context) }
    }

    override suspend fun createSharedAssets() = Assets()

    override fun render(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: Assets) {
        val ambient = renderParameters.drawMode == DrawMode.AMBIENT
        val now = zonedDateTime.toInstant()
        val d = data
        // 0.32: Samsung Health's numbers, as its complications hold them now ("--" on the face while there are none).
        if (design.usesHealth) {
            val h = HealthSlots.read(slots, context.resources, now)
            val changed = h != health
            if (changed) { health = h; dirty = true }
            // (0.36) Kept again at most once a minute while they stay the same, so the face page's preview, which shows
            // them for half an hour after they were kept, does not fall to "--" after half an hour of the same numbers.
            val nowMs = System.currentTimeMillis()
            if (HealthSlots.keepDue(changed, healthKeptAt, nowMs)) { HealthSlots.keep(context, h, nowMs); healthKeptAt = nowMs }
        } else health = null
        if (dirty || d == null || StudioSnapshot.stale(d.validUntil, builtAt, builtZone, now, zonedDateTime.zone)) {
            data = FaceData.build(design, config, now, zonedDateTime.zone, battery,
                deviceArabic = Locale.getDefault().language == "ar", deviceLang = com.noor.prayer.text.Langs.byTag(Locale.getDefault().language)?.takeIf { it in com.noor.prayer.text.Langs.shipped }, device24h = DateFormat.is24HourFormat(context), health = health)
            builtAt = now; builtZone = zonedDateTime.zone
            dirty = false
        }
        frame.set(zonedDateTime.hour, zonedDateTime.minute, zonedDateTime.second, ambient)
        if (ambient) {
            val (x, y) = FaceFrame.shiftFor(zonedDateTime.minute, bounds.width() * 0.012f)
            frame.shiftX = x; frame.shiftY = y
        } else { frame.shiftX = 0f; frame.shiftY = 0f }
        lastBounds.set(bounds)
        face.draw(canvas, bounds, design, data!!, frame)
    }

    override fun renderHighlightLayer(canvas: Canvas, bounds: Rect, zonedDateTime: ZonedDateTime, sharedAssets: Assets) {
        canvas.drawColor(renderParameters.highlightLayer?.backgroundTint ?: 0)
    }

    /** A touch on an element does what the design says (open Minhad, the Qibla, the tasbih, the calendar). */
    override fun onTapEvent(tapType: Int, tapEvent: TapEvent, complicationSlot: ComplicationSlot?) {
        // (A touch on heart rate or steps is the complication's own: Samsung Health opens.)
        if (tapType != TapType.UP || lastBounds.isEmpty || complicationSlot != null) return
        val r = lastBounds.width() / 2f
        val slot = FaceGeometry.slotAt((tapEvent.xPos - lastBounds.exactCenterX()) / r, (tapEvent.yPos - lastBounds.exactCenterY()) / r, design) ?: return
        val action = design.at(slot)?.tapAction ?: (if (design.hands != Hands.NONE) TapAction.NONE else return)
        val intent = when (action) {
            TapAction.NONE -> return
            TapAction.APP -> Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            TapAction.QIBLA -> MainActivity.intent(context, Dest.QIBLA)
            TapAction.TASBIH -> MainActivity.intent(context, Dest.TASBIH)
            TapAction.CALENDAR -> MainActivity.intent(context, Dest.CALENDAR)
        }
        runCatching { context.startActivity(intent) }
    }

    override fun onDestroy() {
        listenToBattery(false)
        scope.cancel()
        super.onDestroy()
    }
}

/**
 * When the face's snapshot ([FaceData]: the time in figures, the date, the next prayer) must be built again: at its
 * [validUntil] (the next minute, or the next prayer if sooner), and (0.33) whenever the clock went back or the time zone
 * changed. Until 0.32 only [validUntil] counted: with the clock set back (by hand, or corrected by the network) the
 * face went on showing the time it was built at, frozen, until the clock reached that minute again (an hour set back:
 * an hour of a wrong, still time, while the hands moved); after a change of time zone the figures kept the old zone's
 * hour for up to a minute.
 */
internal object StudioSnapshot {
    /** The design draws the battery somewhere (the face listens to it only then). */
    fun showsBattery(d: FaceDesign): Boolean = d.slots.values.any { it.element == com.noor.prayer.face.Element.BATTERY }

    fun stale(validUntil: Instant, builtAt: Instant?, builtZone: java.time.ZoneId?, now: Instant, zone: java.time.ZoneId): Boolean =
        !now.isBefore(validUntil) || builtAt == null || now.isBefore(builtAt) || zone != builtZone
}
