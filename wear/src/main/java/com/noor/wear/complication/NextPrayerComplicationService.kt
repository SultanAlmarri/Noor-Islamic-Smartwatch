package com.noor.wear.complication

import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.wear.Interval
import com.noor.wear.Intervals
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import com.noor.wear.localizedFor
import com.noor.wear.ui.MainActivity
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * "Next prayer" for any watch face: name, icon and a countdown that the watch face itself keeps current.
 * One request returns two days of entries, so the switch at each prayer happens on time with the app asleep.
 */
class NextPrayerComplicationService : SuspendingTimelineComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        val repo = (application as NoorWearApp).config
        // (0.22: the watch's own settings take up newer official times here too, every few hours, app opened or not.)
        runCatching { repo.refreshLocal() }
        repo.alarmsRight()
        val config = repo.currentOrPull()
            ?: return ComplicationDataTimeline(NoDataComplicationData(), emptyList())
        val now = Instant.now()
        val intervals = Intervals.upcoming(config, now)
        if (intervals.isEmpty()) return ComplicationDataTimeline(NoDataComplicationData(), emptyList())
        val build = ComplicationBuilder(this, config)
        val current = intervals.first()
        val default = build.data(request.complicationType, current, now) ?: return null
        val entries = intervals.drop(1).mapNotNull { iv ->
            build.data(request.complicationType, iv, iv.start)?.let { TimelineEntry(TimeInterval(iv.start, iv.end), it) }
        }
        return ComplicationDataTimeline(default, entries)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val sample = WatchConfig(
            GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "دبي", false, Profiles.DUBAI_IACAD.id, null,
            HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "", false, false, 0,
        )
        val now = Instant.now()
        val iv = Intervals.upcoming(sample, now).firstOrNull() ?: return null
        return ComplicationBuilder(this, sample).data(type, iv, now)
    }
}

/** Builds the data for one interval in the shape the watch face asked for. */
internal class ComplicationBuilder(private val context: Context, private val config: WatchConfig) {
    private val text = WearText(config)

    // (Bug hunt, 11 December 2026) The home screen, where the next prayer is (it opened the page the app was left on).
    private val tap: PendingIntent = PendingIntent.getActivity(
        context, 0, MainActivity.intent(context, com.noor.wear.ui.Dest.HOME),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun icon(p: Prayer) = MonochromaticImage.Builder(Icon.createWithResource(context, iconRes(p))).build()

    /**
     * The live countdown, "^1" in [template] standing for it. (Polish hunt, 16 December 2026) From Wear OS 4 (API 33),
     * where faces evaluate dynamic values, Minhad writes it itself in its own language and digits ([LiveCountdown]):
     * Android's TimeDifference text wrote the watch's system language ("2h 16m" on the Noor face in Arabic or Urdu).
     * Older watches keep Android's.
     */
    private fun countdown(iv: Interval, at: Instant, template: String? = null): ComplicationText {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val now = context.localizedFor(config).getString(R.string.now)
            val (before, after) = template?.split("^1", limit = 2)?.let { it[0] to it.getOrElse(1) { "" } } ?: ("" to "")
            val left = Duration.between(at, iv.end)
            val fallback = before + LiveCountdown.at(left, text, now) + after
            return androidx.wear.watchface.complications.data.DynamicComplicationText(LiveCountdown.until(iv.end, text, now, before, after), fallback)
        }
        return TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_DUAL_UNIT, CountDownTimeReference(iv.end))
            .setMinimumTimeUnit(TimeUnit.MINUTES)
            .apply { if (template != null) setText(template) }
            .build()
    }

    private fun description(iv: Interval) =
        PlainComplicationText.Builder(text.name(iv.next) + " " + text.time(iv.end, config.zone)).build()

    fun data(type: ComplicationType, iv: Interval, at: Instant): ComplicationData? {
        val name = text.name(iv.next)
        // (0.34) The titles of the short and ranged complications take the short name (the same in English and Arabic).
        val short = text.shortName(iv.next)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(countdown(iv, at), description(iv))
                .setTitle(PlainComplicationText.Builder(short).build())
                .setMonochromaticImage(icon(iv.next.prayer))
                .setTapAction(tap)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                // "^1" is replaced by the live countdown, drawn by the watch face.
                countdown(iv, at, "$name ${text.time(iv.end, config.zone)} · ^1"), description(iv),
            )
                .setTitle(PlainComplicationText.Builder(text.place(config)).build())
                .setMonochromaticImage(icon(iv.next.prayer))
                .setTapAction(tap)
                .build()

            ComplicationType.RANGED_VALUE -> {
                // Fills as the interval passes; the watch evaluates the value itself, every second if it wants.
                val total = iv.length.seconds.toFloat().coerceAtLeast(1f)
                val elapsedNow = Duration.between(iv.start, at).seconds.toFloat().coerceIn(0f, total)
                val elapsed = DynamicInstant.withSecondsPrecision(iv.start)
                    .durationUntil(DynamicInstant.platformTimeWithSecondsPrecision())
                    .toIntSeconds().asFloat()
                // (0.35 bug hunt) Held within the range, as the static value is: past the interval's end (before the next
                // entry takes over) a face drawing the value as it comes would have drawn more than full.
                val dynamic = DynamicFloat.onCondition(elapsed.gt(total)).use(total)
                    .elseUse(DynamicFloat.onCondition(elapsed.lt(0f)).use(0f).elseUse(elapsed))
                RangedValueComplicationData.Builder(dynamic, elapsedNow, 0f, total, description(iv))
                    .setText(countdown(iv, at))
                    .setTitle(PlainComplicationText.Builder(short).build())
                    .setMonochromaticImage(icon(iv.next.prayer))
                    .setTapAction(tap)
                    .build()
            }

            else -> null
        }
    }

    companion object {
        fun iconRes(p: Prayer): Int = when (p) {
            Prayer.FAJR -> R.drawable.ic_prayer_fajr
            Prayer.SHURUQ -> R.drawable.ic_prayer_sunrise
            Prayer.DHUHR -> R.drawable.ic_prayer_dhuhr
            Prayer.ASR -> R.drawable.ic_prayer_asr
            Prayer.MAGHRIB -> R.drawable.ic_prayer_maghrib
            Prayer.ISHA -> R.drawable.ic_prayer_isha
        }
    }
}
