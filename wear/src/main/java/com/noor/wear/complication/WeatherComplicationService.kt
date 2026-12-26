package com.noor.wear.complication

import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchWeather
import com.noor.prayer.geo.dayIn
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.localizedFor
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import com.noor.wear.weather.WatchWeatherStore
import com.noor.wear.weather.WeatherWords
import java.time.Instant

/**
 * (0.36 glance) The weather now at the prayer place, from the snapshot the phone sent ([WatchWeatherStore]; the watch
 * fetches nothing): "31°" with the sky's sign (short text), "31° · Sunny" under the day's high and low (long text), or
 * the temperature between the day's low and high (ranged value). An entry for each hour the snapshot holds, so the
 * temperature moves on without the phone; when the snapshot is older than three hours, or the phone has none, or Real
 * weather is off there, it shows "--°" and says why, never an old temperature as if it were now's.
 */
class WeatherComplicationService : SuspendingTimelineComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        val config = (application as NoorWearApp).config.current()
        val w = WatchWeatherStore.current(this)
        val nowMs = System.currentTimeMillis()
        return WeatherComplications.timeline(this, config, w, request.complicationType, nowMs)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        WeatherComplications.data(this, null, WeatherComplications.sample(PREVIEW_AT), type, PREVIEW_AT)

    private companion object {
        /** 9 December 2026, 2 PM in Dubai. */
        const val PREVIEW_AT = 1_796_810_400_000L
    }
}

internal object WeatherComplications {
    private fun text(s: String) = PlainComplicationText.Builder(s).build()
    private fun icon(context: Context, res: Int) = MonochromaticImage.Builder(Icon.createWithResource(context, res)).build()
    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 24, MainActivity.intent(context, Dest.HOME), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The default entry for now, one for each following hour while fresh, and from when it turns stale, the stale one. */
    fun timeline(context: Context, config: WatchConfig?, w: WatchWeather?, type: ComplicationType, nowMs: Long): ComplicationDataTimeline? {
        val first = data(context, config, w, type, nowMs) ?: return null
        val entries = ArrayList<TimelineEntry>()
        if (w != null && w.state(nowMs) == WatchWeather.State.FRESH) {
            val stale = w.staleAtMs
            for (b in boundaries(w, nowMs)) {
                val end = minOf(b + 3_600_000L, stale)
                if (end <= b) continue
                data(context, config, w, type, b)?.let { entries += TimelineEntry(TimeInterval(Instant.ofEpochMilli(b), Instant.ofEpochMilli(end)), it) }
            }
            data(context, config, w, type, stale)?.let { entries += TimelineEntry(TimeInterval(Instant.ofEpochMilli(stale), Instant.ofEpochMilli(stale).plusSeconds(30L * 86_400L)), it) }
        }
        // (Bug hunt, 10 December 2026) Every later entry must be of the first one's type or NoData, or the library throws on
        // the main thread and the watch app's process dies: the first can be NoData (the day's high and low not known in the
        // watch's date yet) while a later one is a range.
        entries.removeAll { it.complicationData.type != first.type && it.complicationData.type != ComplicationType.NO_DATA }
        return ComplicationDataTimeline(first, entries)
    }

    /** The whole hours after [nowMs] the snapshot holds, before it turns stale (epoch ms). */
    fun boundaries(w: WatchWeather, nowMs: Long): List<Long> =
        w.hours.map { it.at * 1000L }.filter { it > nowMs && it < w.staleAtMs }

    /** What the complication shows at [atMs]. */
    fun data(context: Context, config: WatchConfig?, w: WatchWeather?, type: ComplicationType, atMs: Long): ComplicationData? {
        val ctx = context.localizedFor(config)
        val words = WeatherWords(ctx, config, w)
        val m = words.at(atMs)
        val said = text(words.said(atMs))
        val fresh = m.state == WatchWeather.State.FRESH
        val image = icon(context, if (fresh) WeatherWords.icon(m.sky, m.night) else R.drawable.ic_wx_unknown)
        val tap = open(context)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(m.temp), said)
                .setMonochromaticImage(image).setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> {
                val line = if (fresh) m.temp + " · " + m.condition else words.why(atMs) ?: m.temp
                LongTextComplicationData.Builder(text(line), said)
                    .apply { (if (fresh) m.hl ?: words.place.ifEmpty { null } else ctx.getString(R.string.wxg_name))?.let { setTitle(text(it)) } }
                    .setMonochromaticImage(image).setTapAction(tap).build()
            }
            ComplicationType.RANGED_VALUE -> {
                val hl = m.highLow
                if (!fresh || hl == null || w == null) return NoDataComplicationData()
                val (min, max, value) = ranged(m.celsius, hl.second, hl.first, w.fahrenheit)
                RangedValueComplicationData.Builder(value, min, max, said)
                    .setText(text(m.temp)).setMonochromaticImage(image).setTapAction(tap).build()
            }
            else -> null
        }
    }

    /** The day's low and high and the temperature now between them, in the units shown (the range never empty). */
    fun ranged(now: Float, low: Float, high: Float, fahrenheit: Boolean): Triple<Float, Float, Float> {
        fun u(c: Float) = if (fahrenheit) c * 9f / 5f + 32f else c
        val lo = minOf(u(low), u(now)); val hi = maxOf(u(high), u(now), lo + 1f)
        return Triple(lo, hi, u(now).coerceIn(lo, hi))
    }

    /** A snapshot for the pickers' previews: Dubai, sunny, 31°, 34° and 24°. */
    fun sample(atMs: Long): WatchWeather {
        val t0 = atMs / 3_600_000L * 3600L
        return WatchWeather(true, fetchedAt = atMs / 1000L - 600L, sentAt = atMs, placeEn = "Dubai", placeAr = "دبي",
            now = WatchWeather.Hour(atMs / 1000L, 31f, 0, 0, WatchWeather.Sky.CLEAR), feelsLike = 33f,
            day = Instant.ofEpochMilli(atMs).dayIn(java.time.ZoneId.of("Asia/Dubai")), high = 34f, low = 24f,
            hours = (0 until WatchWeather.HOURS).map { k -> WatchWeather.Hour(t0 + k * 3600L, 31f - k * 0.8f, 0, 0, WatchWeather.Sky.CLEAR, k >= 4) })
    }
}
