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
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.contentDescription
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
        private const val RESOURCES_VERSION = "2"

        /** The sign of "Updated". */
        private const val UPDATED = "updated"

        fun resources(): ResourceBuilders.Resources = ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).apply {
            for ((i, res) in WeatherWords.ICONS.withIndex()) addIdToImageMapping("wx$i", ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build()).build())
            addIdToImageMapping(UPDATED, ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(R.drawable.ic_sync).build()).build())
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

        /** The next prayer after [atMs] and its forecast ("Asr 3:21 PM · 33°"), when the snapshot reaches it. [short]: without AM/PM where the prayer says it ([PrayerTileService.impliedBy]). */
        fun prayerLine(words: WeatherWords, config: WatchConfig?, w: WatchWeather?, atMs: Long, short: Boolean = false): String? {
            if (config == null || w == null || w.hours.isEmpty()) return null
            val next = Intervals.upcoming(config, Instant.ofEpochMilli(atMs)).firstOrNull() ?: return null
            val at = next.end.epochSecond
            if (at > w.hours.last().at + 3600L) return null
            val time = if (short && PrayerTileService.impliedBy(next.next.prayer, next.end.atZone(config.zone).hour)) words.t.timeShort(next.end, config.zone)
                else words.t.time(next.end, config.zone)
            return words.t.name(next.next) + " " + time + " · " + words.deg(w.temperatureAt(at))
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
                val fit = TileFit(context, device)
                val bold = LayoutElementBuilders.FONT_WEIGHT_BOLD
                /** The middle's width as the tile's renderer gives it (measured: 0.754 of the screen and a little more). */
                val within = device.screenWidthDp * 0.75f
                if (!fresh) {
                    // (0.37: why there is no weather, and what to do, in whole sentences: up to three lines each, stepping down
                    // together to 11 dp, the empty temperature first. Until 0.36 two lines ended in dots in half the languages,
                    // French and Russian at normal text already, and at the largest text the second sentence was cut through.)
                    val why = words.why(atMs).orEmpty()
                    val hint = if (m.state == WatchWeather.State.STALE) context.getString(R.string.wxg_stale_hint) else ""
                    val noneSp = if (small) 28f else 32f; val cloud = if (small) 26f else 30f
                    val whySp = if (small) 12f else 13f; val hintSp = if (small) 11f else 12f
                    fun drawn(sp: Float, q: Float) = (fit.dp(sp) * q).coerceAtLeast(minOf(11f, fit.dp(sp)))
                    fun tall(q: Float): Float {
                        val (a, whyTall) = fit.block(why, drawn(whySp, q), within - 4f)
                        val (b, hintTall) = if (hint.isEmpty()) 0 to 0f else fit.block(hint, drawn(hintSp, q), within - 4f)
                        return if (a > 3 || b > 3) Float.MAX_VALUE else maxOf(cloud * q * q, fit.height(WeatherWords.NONE, fit.dp(noneSp) * q * q, bold)) + 9f + whyTall + hintTall
                    }
                    val q = fit.share(fit.roomAlone(title, fit.dp(14f), bold)) { tall(it) }
                    return@materialScope primaryLayout(
                        titleSlot = { PrayerTileService.label(title, 14f, PrayerTileService.GOLD, bold) },
                        mainSlot = {
                            column(
                                row(sign(WeatherWords.iconId(null, false), cloud * q * q, PrayerTileService.QUIET), spacer(width = dp(6f)),
                                    PrayerTileService.label(WeatherWords.NONE, fit.size(noneSp, fit.dp(noneSp) * q * q), PrayerTileService.QUIET, bold),
                                    verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER),
                                spacer(height = dp(6f)),
                                PrayerTileService.label(why, fit.size(whySp, drawn(whySp, q)), PrayerTileService.INK, maxLines = 3),
                                spacer(height = dp(3f)),
                                PrayerTileService.label(hint, fit.size(hintSp, drawn(hintSp, q)), PrayerTileService.QUIET, maxLines = 3),
                            )
                        },
                        onClick = open(context),
                    )
                }
                val ahead = if (w == null) emptyList() else hoursAhead(w, atMs, if (small) 3 else 4)
                // 0.37: the next prayer's line is last, and was the one to go when the rest took its room (Arabic, Urdu and
                // Bengali's taller letters; the largest text). Now the rest steps down, the temperature first and furthest
                // ([TileFit]), and the sky's word gives way if that is not enough: its sign says it already.
                val updated = words.updated(atMs)
                val updatedSp = if (small) 10f else 11f
                // (0.37: "Updated 11:54 AM" has less than half the screen at the tile's foot, and was cut in half the languages.
                // Where its words do not fit at nearly their own size: the time alone, behind the sign of an update.)
                val footRoom = device.screenWidthDp * 0.48f - 3f
                val updatedDp = fit.line(updated, updatedSp, footRoom, 0f)
                val inWords = updatedDp >= maxOf(9.5f, fit.dp(updatedSp) * 0.9f)
                val updatedTime = words.updatedTime()
                val foot = if (inWords) updated to updatedDp else updatedTime to fit.line(updatedTime, updatedSp, footRoom - 15f, 9.5f)
                val tempSp = if (small) 28f else 34f; val sideSp = if (small) 11f else 12f; val skySp = if (small) 12f else 14f
                val hourSp = if (small) 10f else 11f; val degSp = if (small) 12f else 13f; val prayerSp = if (small) 12f else 13f
                val gap = if (small) 4f else 6f
                val side = m.highLow?.let { (hi, lo) -> listOf(context.getString(R.string.wxg_high, words.deg(hi)), context.getString(R.string.wxg_low, words.deg(lo))) }.orEmpty()
                val hours = ahead.map { words.hour(Instant.ofEpochSecond(it.at)) to words.deg(it.temperature) }
                fun own(text: String, sp: Float, least: Float, q: Float, weight: Int = TileFit.MEDIUM) = fit.line(text, sp, fit.middle, least, weight, q)
                fun skyDp(q: Float) = fit.line(m.condition, skySp, within - 1f, 11f, q = q)
                // (The prayer's line has less than the middle's width: it stands lower, where the round tile is narrower. A long
                // name, "Sonnenaufgang", goes without its AM/PM rather than under 12 dp.)
                val low = device.screenWidthDp * 0.735f
                val prayer = prayerLine(words, config, w, atMs).let { s ->
                    if (s != null && fit.line(s, prayerSp, low, 0f, bold) < minOf(12f, fit.dp(prayerSp)) - 0.05f) prayerLine(words, config, w, atMs, short = true) else s
                }
                fun prayerDp(q: Float) = fit.line(prayer.orEmpty(), prayerSp, low, 10.5f, bold, q)
                fun gapDp(q: Float) = if (q == 1f) gap else 2f
                fun tall(q: Float, sky: Boolean): Float =
                    maxOf(if (small) 26f else 32f, fit.height(m.temp, own(m.temp, tempSp, 18f, q, bold), bold), side.sumOf { fit.height(it, own(it, sideSp, 10f, q)).toDouble() }.toFloat()) +
                        (if (sky) fit.height(m.condition, skyDp(q)) else 0f) + 2 * gapDp(q) + 4f + (if (small) 16f else 18f) +
                        (hours.maxOfOrNull { (a, b) -> fit.height(a, own(a, hourSp, 10f, q)) + fit.height(b, own(b, degSp, 11f, q)) } ?: 0f) +
                        fit.height(prayer.orEmpty(), prayerDp(q), bold)
                // (Less a dp and a half: the renderer rounds each line of the column up, and what is over is cut off its last.)
                val room = fit.room(title, fit.dp(14f), bold, foot = foot, footLeast = if (inWords) 0f else 13f) - 1.5f
                val sky = fit.share(room) { tall(it, true) }.let { tall(it, true) <= room }
                val q = fit.share(room) { tall(it, sky) }
                // (As many of the hours as stand whole beside each other: a fourth was cut at the largest text, "7 p...".)
                val hourGap = if (small) 10f else 12f; val hourSign = if (small) 16f else 18f
                fun hourDp(i: Int) = own(hours[i].first, hourSp, 10f, q)
                fun degDp(i: Int) = own(hours[i].second, degSp, 11f, q)
                fun wide(n: Int) = (0 until n).sumOf { maxOf(hourSign, fit.width(hours[it].first, hourDp(it)), fit.width(hours[it].second, degDp(it))).toDouble() } + hourGap * (n - 1)
                val shown = ahead.take((hours.size downTo 1).firstOrNull { wide(it) <= within } ?: 0)
                primaryLayout(
                    titleSlot = { PrayerTileService.label(title, 14f, PrayerTileService.GOLD, LayoutElementBuilders.FONT_WEIGHT_BOLD) },
                    mainSlot = {
                        column(*listOfNotNull(
                            // Now: the sign, the temperature large and the day's high over its low; the sky's word under them
                            // (whole: beside them "Partly cloudy" was cut on a 450 px watch).
                            row(*listOfNotNull(
                                sign(WeatherWords.iconId(m.sky, m.night), if (small) 26f else 32f, PrayerTileService.INK),
                                spacer(width = dp(5f)),
                                PrayerTileService.label(m.temp, fit.size(tempSp, own(m.temp, tempSp, 18f, q, bold)), PrayerTileService.INK, bold),
                                if (side.isEmpty()) null else spacer(width = dp(8f)),
                                if (side.isEmpty()) null else {
                                    column(
                                        *side.map { PrayerTileService.label(it, fit.size(sideSp, own(it, sideSp, 10f, q)), PrayerTileService.QUIET) }.toTypedArray(),
                                        horizontalAlignment = if (words.t.lang.rtl) LayoutElementBuilders.HORIZONTAL_ALIGN_END else LayoutElementBuilders.HORIZONTAL_ALIGN_START,
                                    )
                                },
                            ).let { if (words.t.lang.rtl) it.reversed() else it }.toTypedArray(), verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER),
                            if (sky) PrayerTileService.label(m.condition, fit.size(skySp, skyDp(q)), PrayerTileService.INK) else null,
                            spacer(height = dp(gapDp(q))),
                            // The next hours, each with its time, its sign and its temperature (read in the language's direction).
                            row(*(if (words.t.lang.rtl) shown.withIndex().reversed() else shown.withIndex()).flatMapIndexed { place, (i, h) ->
                                listOfNotNull(if (place > 0) spacer(width = dp(hourGap)) else null,
                                    column(
                                        PrayerTileService.label(hours[i].first, fit.size(hourSp, hourDp(i)), PrayerTileService.QUIET),
                                        spacer(height = dp(2f)),
                                        sign(WeatherWords.iconId(h.kind, h.night), hourSign, PrayerTileService.INK),
                                        spacer(height = dp(2f)),
                                        PrayerTileService.label(hours[i].second, fit.size(degSp, degDp(i)), PrayerTileService.INK),
                                    ))
                            }.toTypedArray()),
                            spacer(height = dp(gapDp(q))),
                            PrayerTileService.label(prayer.orEmpty(), fit.size(prayerSp, prayerDp(q)), PrayerTileService.GOLD, bold),
                        ).toTypedArray())
                    },
                    bottomSlot = {
                        val since = PrayerTileService.label(foot.first, fit.size(updatedSp, foot.second), PrayerTileService.QUIET)
                        if (inWords) since else row(*listOf(sign(UPDATED, 12f, PrayerTileService.QUIET), spacer(width = dp(3f)), since)
                            .let { if (words.t.lang.rtl) it.reversed() else it }.toTypedArray(),
                            verticalAlignment = LayoutElementBuilders.VERTICAL_ALIGN_CENTER, modifier = LayoutModifier.contentDescription(updated))
                    },
                    onClick = open(context),
                )
            }
        }
    }
}
