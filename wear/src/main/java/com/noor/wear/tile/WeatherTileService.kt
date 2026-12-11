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
import androidx.wear.protolayout.layout.row
import androidx.wear.protolayout.layout.spacer
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.argb
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchWeather
import com.noor.wear.Intervals
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.localizedFor
import com.noor.wear.ui.MainActivity
import com.noor.wear.weather.WatchWeatherStore
import com.noor.wear.weather.WeatherWords
import java.time.Instant

/**
 * (0.36 glance) "Weather" tile: the weather now at the prayer place (its sign, the temperature large, the sky's word and
 * the day's high and low), the next hours, and the next prayer's forecast ("Asr 3:21 PM · 33°"), from the snapshot the
 * phone sent: the watch fetches nothing. An entry for each hour and each prayer ahead while the snapshot is fresh;
 * from when it is older than three hours the tile says it is not up to date, and since when, instead of the weather.
 */
class WeatherTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val config = (application as NoorWearApp).config.current()
            val w = WatchWeatherStore.current(this@WeatherTileService)
            val device = requestParams.deviceConfiguration
            val nowMs = System.currentTimeMillis()
            val timeline = TimelineBuilders.Timeline.Builder().apply {
                for ((start, end) in stretches(config, w, nowMs)) addTimelineEntry(entry(layout(this@WeatherTileService, device, config, w, start), start, end))
            }.build()
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(timeline)
                .setFreshnessIntervalMillis(60 * 60 * 1000L)
                .build()
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture { resources() }

    private fun entry(root: LayoutElement, start: Long, end: Long?): TimelineBuilders.TimelineEntry =
        TimelineBuilders.TimelineEntry.Builder()
            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(root).build())
            .setValidity(TimelineBuilders.TimeInterval.Builder().setStartMillis(start).apply { if (end != null) setEndMillis(end) }.build())
            .build()

    companion object {
        private const val RESOURCES_VERSION = "1"

        fun resources(): ResourceBuilders.Resources = ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).apply {
            for ((i, res) in WeatherWords.ICONS.withIndex()) addIdToImageMapping("wx$i", ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build()).build())
        }.build()

        /**
         * The tile's entries, [start, end) in epoch ms (the last open-ended): from [nowMs], a new one at each whole hour and
         * each prayer while the snapshot is fresh, then from when it turns stale.
         */
        fun stretches(config: WatchConfig?, w: WatchWeather?, nowMs: Long): List<Pair<Long, Long?>> {
            if (w == null || w.state(nowMs) != WatchWeather.State.FRESH) return listOf(nowMs to null)
            val stale = w.staleAtMs
            val prayers = config?.let { c -> Intervals.upcoming(c, Instant.ofEpochMilli(nowMs)).map { it.end.toEpochMilli() } }.orEmpty()
            val cuts = (w.hours.map { it.at * 1000L } + prayers).filter { it in (nowMs + 1) until stale }.distinct().sorted()
            val starts = listOf(nowMs) + cuts
            return starts.mapIndexed { i, s -> s to (starts.getOrNull(i + 1) ?: stale) } + listOf(stale to null)
        }

        private fun open(context: Context) = clickable(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder().setPackageName(context.packageName).setClassName(MainActivity::class.java.name)
                    .addKeyToExtraMapping(MainActivity.EXTRA_DEST, ActionBuilders.AndroidStringExtra.Builder().setValue(com.noor.wear.ui.Dest.HOME).build()).build()
            ).build(),
            id = "weather",
        )

        /** The next prayer after [atMs] and its forecast ("Asr 3:21 PM · 33°"), when the snapshot reaches it. */
        fun prayerLine(words: WeatherWords, config: WatchConfig?, w: WatchWeather?, atMs: Long): String? {
            if (config == null || w == null || w.hours.isEmpty()) return null
            val next = Intervals.upcoming(config, Instant.ofEpochMilli(atMs)).firstOrNull() ?: return null
            val at = next.end.epochSecond
            if (at > w.hours.last().at + 3600L) return null
            return words.t.name(next.next) + " " + words.t.time(next.end, config.zone) + " · " + words.deg(w.temperatureAt(at))
        }

        /** The hours shown under the weather now: every [step] hours from the next whole hour, [count] of them. */
        fun hoursAhead(w: WatchWeather, atMs: Long, count: Int, step: Int = 2): List<WatchWeather.Hour> {
            val from = w.hours.indexOfFirst { it.at * 1000L > atMs }
            if (from < 0) return emptyList()
            return (0 until count).mapNotNull { w.hours.getOrNull(from + it * step) }
        }

        fun layout(base: Context, device: DeviceParameters, config: WatchConfig?, w: WatchWeather?, atMs: Long): LayoutElement {
            val context = base.localizedFor(config)
            val words = WeatherWords(context, config, w)
            val m = words.at(atMs)
            val small = device.screenWidthDp < 210
            val fresh = m.state == WatchWeather.State.FRESH
            val title = words.place.ifEmpty { context.getString(R.string.wxg_name) }
            return materialScope(context, device, allowDynamicTheme = false, defaultColorScheme = PrayerTileService.Scheme) {
                fun sign(id: String, size: Float, color: Int) = icon(id, width = dp(size), height = dp(size), tintColor = color.argb)
                if (!fresh) return@materialScope primaryLayout(
                    titleSlot = { PrayerTileService.label(title, 14f, PrayerTileService.GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD) },
                    mainSlot = {
                        column(
                            row(sign(WeatherWords.iconId(null, false), if (small) 26f else 30f, PrayerTileService.QUIET), spacer(width = dp(6f)),
                                PrayerTileService.label(WeatherWords.NONE, if (small) 28f else 32f, PrayerTileService.QUIET, LayoutElementBuilders.FONT_WEIGHT_BOLD),
                                verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER),
                            spacer(height = dp(6f)),
                            PrayerTileService.label(words.why(atMs).orEmpty(), if (small) 12f else 13f, PrayerTileService.INK, maxLines = 2),
                            spacer(height = dp(3f)),
                            PrayerTileService.label(if (m.state == WatchWeather.State.STALE) context.getString(R.string.wxg_stale_hint) else "",
                                if (small) 11f else 12f, PrayerTileService.QUIET, maxLines = 2),
                        )
                    },
                    onClick = open(context),
                )
                val ahead = if (w == null) emptyList() else hoursAhead(w, atMs, if (small) 3 else 4)
                val prayer = prayerLine(words, config, w, atMs)
                primaryLayout(
                    titleSlot = { PrayerTileService.label(title, 14f, PrayerTileService.GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD) },
                    mainSlot = {
                        column(
                            // Now: the sign, the temperature large and the day's high over its low; the sky's word under them
                            // (whole: beside them "Partly cloudy" was cut on a 450 px watch).
                            row(*listOfNotNull(
                                sign(WeatherWords.iconId(m.sky, m.night), if (small) 26f else 32f, PrayerTileService.INK),
                                spacer(width = dp(5f)),
                                PrayerTileService.label(m.temp, if (small) 28f else 34f, PrayerTileService.INK, LayoutElementBuilders.FONT_WEIGHT_BOLD),
                                m.highLow?.let { spacer(width = dp(8f)) },
                                m.highLow?.let { (hi, lo) ->
                                    column(
                                        PrayerTileService.label(context.getString(R.string.wxg_high, words.deg(hi)), if (small) 11f else 12f, PrayerTileService.QUIET),
                                        PrayerTileService.label(context.getString(R.string.wxg_low, words.deg(lo)), if (small) 11f else 12f, PrayerTileService.QUIET),
                                        horizontalAlignment = if (words.t.lang.rtl) LayoutElementBuilders.HORIZONTAL_ALIGN_END else LayoutElementBuilders.HORIZONTAL_ALIGN_START,
                                    )
                                },
                            ).let { if (words.t.lang.rtl) it.reversed() else it }.toTypedArray(), verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER),
                            PrayerTileService.label(m.condition, if (small) 12f else 14f, PrayerTileService.INK),
                            spacer(height = dp(if (small) 4f else 6f)),
                            // The next hours, each with its time, its sign and its temperature (read in the language's direction).
                            row(*(if (words.t.lang.rtl) ahead.reversed() else ahead).flatMapIndexed { i, h ->
                                listOfNotNull(if (i > 0) spacer(width = dp(if (small) 10f else 12f)) else null,
                                    column(
                                        PrayerTileService.label(words.hour(Instant.ofEpochSecond(h.at)), if (small) 10f else 11f, PrayerTileService.QUIET),
                                        spacer(height = dp(2f)),
                                        sign(WeatherWords.iconId(h.kind, h.night), if (small) 16f else 18f, PrayerTileService.INK),
                                        spacer(height = dp(2f)),
                                        PrayerTileService.label(words.deg(h.temperature), if (small) 12f else 13f, PrayerTileService.INK),
                                    ))
                            }.toTypedArray()),
                            spacer(height = dp(if (small) 4f else 6f)),
                            PrayerTileService.label(prayer.orEmpty(), if (small) 12f else 13f, PrayerTileService.GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD),
                        )
                    },
                    bottomSlot = { PrayerTileService.label(words.updated(atMs), if (small) 10f else 11f, PrayerTileService.QUIET) },
                    onClick = open(context),
                )
            }
        }
    }
}
