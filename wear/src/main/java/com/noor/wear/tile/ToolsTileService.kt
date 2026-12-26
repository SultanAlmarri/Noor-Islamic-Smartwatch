package com.noor.wear.tile

import android.content.Context
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.layout.column
import androidx.wear.protolayout.layout.spacer
import androidx.wear.protolayout.material3.ButtonColors
import androidx.wear.protolayout.material3.buttonGroup
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.iconButton
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.types.argb
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.noor.prayer.HijriDate
import com.noor.prayer.WatchConfig
import com.noor.wear.Interval
import com.noor.wear.Intervals
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import com.noor.wear.localizedFor
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Noor" tile: today's Hijri date and one tap to the Qibla, the tasbih and the calendar, with today's dhikr count.
 * Changes only with the date, so one entry per day is enough.
 */
class ToolsTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val app = application as NoorWearApp
            val config = app.config.current()
            val zone = config?.zone ?: ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            // (0.35 bug hunt: the place's date, the date of the entry it is shown in, as the counter counts it; until 0.34
            // the watch's date: between the two midnights the tile showed 0, or the day before's total.)
            val count = app.tasbih.current().todayOn(today)
            val device = requestParams.deviceConfiguration
            // 0.25: one entry for each stretch between prayers and midnights (the top line names the next prayer).
            val now = Instant.now()
            val intervals = config?.let { Intervals.upcoming(it, now) }.orEmpty()
            val timeline = TimelineBuilders.Timeline.Builder().apply {
                for (s in ToolsTimeline.stretches(intervals, now, zone)) {
                    addTimelineEntry(entry(layout(this@ToolsTileService, device, config, s.date, if (s.date == today) count else 0, s.next), s.startMillis, s.endMillis))
                }
            }.build()
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(timeline)
                .setFreshnessIntervalMillis(12 * 60 * 60 * 1000L)
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { resources() }

    private fun entry(root: LayoutElement, start: Long?, end: Long): TimelineBuilders.TimelineEntry =
        TimelineBuilders.TimelineEntry.Builder()
            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(root).build())
            .setValidity(TimelineBuilders.TimeInterval.Builder().apply { if (start != null) setStartMillis(start) }.setEndMillis(end).build())
            .build()

    private class Tool(val icon: String, val dest: String, val name: String, val tint: Int, val onTint: Int)

    companion object {
        private const val RESOURCES_VERSION = "2"
        private const val IC_QIBLA = "qibla"
        private const val IC_TASBIH = "tasbih"
        private const val IC_CALENDAR = "calendar"

        fun resources(): ResourceBuilders.Resources = ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION)
            .apply {
                for ((id, res) in listOf(IC_QIBLA to R.drawable.ic_qibla, IC_TASBIH to R.drawable.ic_tasbih, IC_CALENDAR to R.drawable.ic_calendar)) {
                    addIdToImageMapping(id, ResourceBuilders.ImageResource.Builder()
                        .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build()).build())
                }
            }.build()

        private fun open(context: Context, dest: String) = clickable(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(context.packageName)
                    .setClassName(MainActivity::class.java.name)
                    .addKeyToExtraMapping(MainActivity.EXTRA_DEST, ActionBuilders.AndroidStringExtra.Builder().setValue(dest).build())
                    .build()
            ).build(),
            id = dest,
        )

        /**
         * The Hijri date's size: 20 sp (17 on the smallest watches), smaller for the long month names so the date is
         * whole. (0.32: "19 Jumada al-Akhirah" was cut to "19 Jumada al-Akh…" on a 450 px round screen, the Galaxy
         * Watch 5 Pro's: seen on a Wear OS 6 emulator.) The tile renderer cannot fit text by itself.
         */
        internal fun hijriSize(text: String, small: Boolean): Float {
            val full = if (small) 17f else 20f
            return if (text.length <= 15) full else full * (15.5f / text.length).coerceAtLeast(0.72f)
        }

        /** A tool's round button's height: 50 dp, 40 on the smallest watches, less in Arabic script (see [layout]). */
        internal fun toolHeight(small: Boolean, tallScript: Boolean): Float = (if (small) 40f else 50f) - (if (tallScript) 6f else 0f)

        fun layout(base: Context, device: DeviceParameters, config: WatchConfig?, date: LocalDate, tasbihToday: Int, next: Interval? = null): LayoutElement {
            val context = base.localizedFor(config)
            val t = WearText(config)
            val h = HijriDate.of(date, config?.hijriAdjust ?: 0)
            val small = device.screenWidthDp < 210
            // (Polish hunt, 16 December 2026) Arabic and Urdu letters reach further below the line than Latin ones, and the
            // tools' names under the buttons lost their dots and tails at the foot of the tile's middle (seen on a 450 px
            // round Wear OS emulator in both languages): in those scripts the buttons and the gaps give up the room.
            val tall = t.lang.script == com.noor.prayer.text.Script.ARABIC
            return materialScope(context, device, allowDynamicTheme = false, defaultColorScheme = PrayerTileService.Scheme) {
                // 0.25: each tool on a round button of its own colour (the colours of the app's home screen); their three
                // names in one line under them in both languages, the Tasbih's with today's count.
                fun tool(x: Tool): LayoutElement = iconButton(
                    onClick = open(context, x.dest),
                    iconContent = { icon(x.icon) },
                    width = expand(), height = dp(toolHeight(small, tall)),
                    shape = shapes.full,
                    colors = ButtonColors(containerColor = x.tint.argb, iconColor = x.onTint.argb),
                    modifier = LayoutModifier.contentDescription(x.name),
                )
                val tasbih = when {
                    tasbihToday <= 0 -> context.getString(R.string.tasbih)
                    // (From a thousand on the figure alone, so the line still fits the smallest watch.)
                    tasbihToday >= 1000 -> t.count(tasbihToday.toLong())
                    else -> context.getString(R.string.tile_tasbih_count, t.digits(tasbihToday.toString()))
                }
                val tools = listOf(
                    Tool(IC_QIBLA, Dest.QIBLA, context.getString(R.string.qibla), PrayerTileService.GOLD, PrayerTileService.ON_GOLD),
                    Tool(IC_TASBIH, Dest.TASBIH, tasbih, 0xFF34C96B.toInt(), 0xFF05230F.toInt()),
                    Tool(IC_CALENDAR, Dest.CALENDAR, context.getString(R.string.calendar_short), 0xFF6E6BF2.toInt(), 0xFFFFFFFF.toInt()),
                )
                // 0.37: every text whole ([TileFit]). The next prayer's name and time: smaller where they do not fit, and
                // without AM or PM where that would make them small and the prayer says it anyway, as on the prayer tile.
                val fit = TileFit(context, device)
                val bold = LayoutElementBuilders.FONT_WEIGHT_BOLD
                fun nextLine(time: String) = context.getString(R.string.tile_next, t.name(next!!.next), time)
                val title = if (config == null || next == null) context.getString(R.string.app_name) else nextLine(t.time(next.end, config.zone)).let { whole ->
                    if (fit.line(whole, 14f, fit.title, 0f, bold) >= 12.5f || !PrayerTileService.impliedBy(next.next.prayer, next.end.atZone(config.zone).hour)) whole
                    else nextLine(t.timeShort(next.end, config.zone))
                }
                val titleDp = fit.line(title, 14f, fit.title, 11f, bold)
                val hijri = t.digits(h.day.toString()) + " " + t.hijriMonth(h.month)
                val names = tools.joinToString("  ·  ") { it.name }
                val hijriSp = hijriSize(hijri, small); val namesSp = if (small) 11f else 12f
                val above = if (small) 5f else if (tall) 4f else 8f; val below = if (tall) 2f else 4f
                fun hijriDp(q: Float) = fit.line(hijri, hijriSp, fit.middle, 13f, bold, q)
                fun namesDp(q: Float) = fit.line(names, namesSp, fit.middle, 10f, q = q)
                val q = fit.share(fit.room(title, titleDp, bold)) { q -> fit.height(hijri, hijriDp(q), bold) + above + toolHeight(small, tall) + below + fit.height(names, namesDp(q)) }
                primaryLayout(
                    // The top line is the next prayer and its time (the app's name before anything is set up).
                    titleSlot = { PrayerTileService.label(title, fit.size(14f, titleDp), PrayerTileService.GOLD, bold) },
                    mainSlot = {
                        column(
                            PrayerTileService.label(hijri, fit.size(hijriSp, hijriDp(q)), PrayerTileService.INK, bold),
                            spacer(height = dp(above)),
                            buttonGroup {
                                // Read in the language's direction: Qibla first, on the right in Arabic.
                                for (x in if (t.lang.rtl) tools.reversed() else tools) buttonGroupItem { tool(x) }
                            },
                            spacer(height = dp(below)),
                            // (Written in reading order: in Arabic the line itself runs from the right, like the buttons.)
                            PrayerTileService.label(names, fit.size(namesSp, namesDp(q)), PrayerTileService.QUIET),
                        )
                    },
                    bottomSlot = {
                        textEdgeButton(onClick = open(context, Dest.HOME)) {
                            val all = context.getString(R.string.tile_all_times)
                            fit.button(all, 15f).let { (sp, lines) -> PrayerTileService.label(all, sp, PrayerTileService.ON_GOLD, bold, lines) }
                        }
                    },
                    // (26 December 2026) A touch beside the three tools does what the button does. It did nothing.
                    onClick = open(context, Dest.HOME),
                )
            }
        }
    }
}
