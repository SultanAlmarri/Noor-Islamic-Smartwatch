package com.noor.wear.studio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.wear.watchface.CanvasComplication
import androidx.wear.watchface.CanvasComplicationFactory
import androidx.wear.watchface.ComplicationSlot
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.ComplicationTapFilter
import androidx.wear.watchface.RenderParameters
import androidx.wear.watchface.complications.ComplicationSlotBounds
import androidx.wear.watchface.complications.DefaultComplicationDataSourcePolicy
import androidx.wear.watchface.complications.SystemDataSources
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.GoalProgressComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.NoPermissionComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.style.CurrentUserStyleRepository
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.face.Slot
import java.time.Instant

/**
 * 0.32 (the owner: "for the footsteps and heart rate, I wanted to use the Samsung Health app. So it would register
 * everything on Samsung Health"): the Studio face measures nothing. Its heart rate and steps are two complication slots
 * whose data comes from Samsung Health's own complications on the Galaxy Watch, so Samsung Health keeps recording
 * everything as it does, and a touch on either opens Samsung Health (the complication's own tap action). Minhad asks for
 * no body-sensor or activity permission; it needs only the standard permission a watch face has to receive
 * complication data from another app (RECEIVE_COMPLICATION_DATA), asked on the watch's face page.
 *
 * Default sources ([policies]): Samsung Health's complication for steps, or for heart rate, first; then the system's
 * own step count / heart rate. Samsung does not publish its components' names, so they are not written in here: the
 * face asks Android which complication sources the Samsung Health app (`com.samsung.android.wear.shealth`) offers and
 * takes the one whose class name speaks of steps, or of heart rate ([samsungSources]; what it found goes to the log,
 * tag MinhadStudio). That is unverified until it runs on the owner's Galaxy Watch 5 Pro: no emulator has Samsung Health.
 * The wearer can change either slot's source in the watch's own face editor (touch and hold the face → Customise).
 *
 * The two slots are drawn by Minhad's renderer, where the design puts heart rate and steps ([tapFilter] follows the
 * design, so a touch reaches Samsung Health only where its number is drawn); their bounds are the places the Sport
 * preset gives them (over and under the time), for the watch's face editor.
 */
object HealthSlots {
    private const val TAG = "MinhadStudio"
    const val HEART = 101
    const val STEPS = 102
    const val SAMSUNG_HEALTH = "com.samsung.android.wear.shealth"
    /** The intent a complication data source answers (androidx `ComplicationDataSourceService.ACTION_COMPLICATION_UPDATE_REQUEST`). */
    const val ACTION_COMPLICATION = "android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST"
    const val PERMISSION = "com.google.android.wearable.permission.RECEIVE_COMPLICATION_DATA"

    /** The kinds of data the slots take: a number as text, a range or a goal; an icon or picture (shown as "--"). */
    val TYPES = listOf(ComplicationType.SHORT_TEXT, ComplicationType.RANGED_VALUE, ComplicationType.GOAL_PROGRESS,
        ComplicationType.MONOCHROMATIC_IMAGE, ComplicationType.SMALL_IMAGE)

    fun allowed(context: Context) = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Samsung Health's complication sources for steps and for heart rate, if the watch has them (steps to heart). */
    fun samsungSources(pm: PackageManager): Pair<ComponentName?, ComponentName?> {
        val found = runCatching {
            pm.queryIntentServices(Intent(ACTION_COMPLICATION).setPackage(SAMSUNG_HEALTH), 0).mapNotNull { it.serviceInfo }
                .map { ComponentName(it.packageName, it.name) }
        }.getOrDefault(emptyList())
        Log.i(TAG, "Samsung Health complication sources on this watch: ${found.joinToString { it.flattenToShortString() }.ifEmpty { "none" }}")
        return pick(found)
    }

    /** From a package's complication sources: the steps one and the heart-rate one, by their class names. */
    fun pick(found: List<ComponentName>): Pair<ComponentName?, ComponentName?> {
        fun name(c: ComponentName) = c.className.substringAfterLast('.').lowercase()
        val steps = found.firstOrNull { "step" in name(it) }
        val heart = found.firstOrNull { "heart" in name(it) } ?: found.firstOrNull { Regex("(^|[^a-z])hr|hr(complication|provider|service)").containsMatchIn(name(it)) }
        return steps to heart
    }

    /** Samsung Health first, the system's own source after it (heart rate from the system on Wear OS 4 and later only). */
    fun policies(steps: ComponentName?, heart: ComponentName?, sdk: Int = Build.VERSION.SDK_INT): Pair<DefaultComplicationDataSourcePolicy, DefaultComplicationDataSourcePolicy> {
        val sysHeart = if (sdk >= 34) SystemDataSources.DATA_SOURCE_HEART_RATE else SystemDataSources.NO_DATA_SOURCE
        val s = if (steps != null) DefaultComplicationDataSourcePolicy(steps, ComplicationType.SHORT_TEXT, SystemDataSources.DATA_SOURCE_STEP_COUNT, ComplicationType.SHORT_TEXT)
            else DefaultComplicationDataSourcePolicy(SystemDataSources.DATA_SOURCE_STEP_COUNT, ComplicationType.SHORT_TEXT)
        val h = if (heart != null) DefaultComplicationDataSourcePolicy(heart, ComplicationType.SHORT_TEXT, sysHeart, ComplicationType.SHORT_TEXT)
            else DefaultComplicationDataSourcePolicy(sysHeart, ComplicationType.SHORT_TEXT)
        return s to h
    }

    /** The slot's box for the watch's face editor, in the unit square: where the Sport preset draws it. */
    private fun bounds(slot: Slot): ComplicationSlotBounds {
        val b = FaceGeometry.box(slot)
        return ComplicationSlotBounds(RectF(0.5f + b.left * 0.5f, 0.5f + b.top * 0.5f, 0.5f + b.right * 0.5f, 0.5f + b.bottom * 0.5f))
    }

    /** A touch reaches a slot only where the design draws its number, and not at all when the design has none. */
    fun tapFilter(element: Element, design: () -> FaceDesign) = object : ComplicationTapFilter {
        override fun hitTest(complicationSlot: ComplicationSlot, screenBounds: Rect, x: Int, y: Int, includeMargins: Boolean): Boolean =
            hits(design(), element, screenBounds, x, y)
    }

    fun hits(d: FaceDesign, element: Element, screen: Rect, x: Int, y: Int): Boolean {
        val r = screen.width() / 2f
        if (r <= 0f) return false
        val fx = (x - screen.exactCenterX()) / r; val fy = (y - screen.exactCenterY()) / r
        return Slot.entries.any { s -> d.at(s)?.element == element && FaceGeometry.box(s, d).contains(fx, fy, 0.02f) }
    }

    /** The two slots, with their default sources, for the face service's [ComplicationSlotsManager]. */
    fun manager(context: Context, styles: CurrentUserStyleRepository, design: () -> FaceDesign): ComplicationSlotsManager {
        val (steps, heart) = samsungSources(context.packageManager)
        val (stepsPolicy, heartPolicy) = policies(steps, heart)
        val factory = CanvasComplicationFactory { _, _ -> Silent() }
        // (The edge builder is the public one that takes a tap filter; the slots draw nothing themselves, so their kind of
        // bounds only tells the watch's face editor where to outline them.)
        fun slot(id: Int, element: Element, place: Slot, policy: DefaultComplicationDataSourcePolicy) =
            ComplicationSlot.createEdgeComplicationSlotBuilder(id, factory, TYPES, policy, bounds(place), tapFilter(element, design))
                .setNameResourceId(if (id == HEART) com.noor.wear.R.string.health_slot_heart else com.noor.wear.R.string.health_slot_steps)
                .setScreenReaderNameResourceId(if (id == HEART) com.noor.wear.R.string.health_slot_heart else com.noor.wear.R.string.health_slot_steps)
                .build()
        return ComplicationSlotsManager(listOf(slot(HEART, Element.HEART_RATE, Slot.TOP, heartPolicy), slot(STEPS, Element.STEPS, Slot.BOTTOM, stepsPolicy)), styles)
    }

    /** What the two slots hold now, as the face shows it. */
    fun read(manager: ComplicationSlotsManager, resources: Resources, now: Instant): FaceHealth = FaceHealth(
        heartRate = number(manager[HEART]?.complicationData?.value, resources, now)?.takeIf { it in 25..250 },
        steps = number(manager[STEPS]?.complicationData?.value, resources, now)?.takeIf { it >= 0 },
    )

    /** The slot's data has been refused for want of the permission. */
    fun refused(manager: ComplicationSlotsManager) = listOf(HEART, STEPS).any { manager[it]?.complicationData?.value is NoPermissionComplicationData }

    /**
     * The number in a complication's data: a range's or goal's value, or the whole number a short text holds ("72",
     * "6,480", "٦٬٤٨٠"). Anything else (an icon, no data, refused, "6.4K") is not a number the face can stand behind.
     */
    fun number(data: ComplicationData?, resources: Resources, now: Instant): Int? = when (data) {
        is RangedValueComplicationData -> data.value.takeIf { !it.isNaN() }?.toInt()
        is GoalProgressComplicationData -> data.value.takeIf { !it.isNaN() }?.toInt()
        is ShortTextComplicationData -> parse(data.text.getTextAt(resources, now).toString())
        else -> null
    }

    /** "72", "6,480", "٦٬٤٨٠", "72 bpm" → the number; "6.4K", "--", "" → null. */
    fun parse(text: String): Int? {
        // (0.33: read on every frame the face draws: the pattern is compiled once, and the digits turned in one pass.)
        val western = StringBuilder(text.length).apply {
            for (ch in text) append(if (ch in '٠'..'٩') '0' + (ch - '٠') else if (ch in '۰'..'۹') '0' + (ch - '۰') else ch)
        }.toString()
        val m = NUMBER.find(western) ?: return null
        val after = western.substring(m.range.last + 1).trimStart()
        if (after.startsWith(".") || after.firstOrNull()?.let { it == 'k' || it == 'K' } == true) return null
        return m.value.filter { it.isDigit() }.toIntOrNull()
    }

    /** A whole number, with or without thousands signs ([parse]). */
    private val NUMBER = Regex("""\d{1,3}(?:[,٬ ]\d{3})+|\d+""")

    /** Minhad draws the numbers itself; the slots' own drawing is nothing. */
    private class Silent : CanvasComplication {
        private var data: ComplicationData = NoDataComplicationData()
        override fun render(canvas: Canvas, bounds: Rect, zonedDateTime: java.time.ZonedDateTime, renderParameters: RenderParameters, slotId: Int) {}
        override fun drawHighlight(canvas: Canvas, bounds: Rect, boundsType: Int, zonedDateTime: java.time.ZonedDateTime, color: Int) {}
        override fun getData(): ComplicationData = data
        override fun loadData(complicationData: ComplicationData, loadDrawablesAsynchronous: Boolean) { data = complicationData }
    }

    // ---- the last numbers, for the watch's face page (which cannot read the face's slots) ----

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("minhad_studio_health", Context.MODE_PRIVATE)

    fun keep(context: Context, h: FaceHealth) {
        prefs(context).edit().putInt("hr", h.heartRate ?: -1).putInt("steps", h.steps ?: -1).putLong("at", System.currentTimeMillis()).apply()
    }

    /** What the face last showed, if within the last half hour. */
    fun kept(context: Context, now: Long = System.currentTimeMillis()): FaceHealth? {
        val p = prefs(context)
        if (now - p.getLong("at", 0L) > 30 * 60_000L) return null
        return FaceHealth(p.getInt("hr", -1).takeIf { it > 0 }, p.getInt("steps", -1).takeIf { it >= 0 })
    }
}
