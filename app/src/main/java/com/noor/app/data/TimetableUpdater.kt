package com.noor.app.data

import com.noor.shared.geo.OfficialTimetables
import android.content.Context
import android.util.Log
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerEngine
import com.noor.prayer.Profiles
import com.noor.prayer.authority.Authority
import com.noor.prayer.authority.Timetable
import com.noor.prayer.geo.dayIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Refreshes official timetables that authorities publish as open data. Currently: MUIS (Singapore) on data.gov.sg
 * (Singapore Open Data Licence), which adds each new year when MUIS releases it. Runs only when the user's authority
 * is MUIS, once a week, or once a day while the table is about to end or has ended (25 December 2026), and sends nothing
 * about the user (a plain request for the public dataset).
 */
class TimetableUpdater(
    private val context: Context,
    private val tables: OfficialTimetables,
    /** Called after a newer table was stored, so alerts and the watch pick it up. */
    private val onUpdated: suspend () -> Unit = {},
) {
    // (0.33) Opened when first needed (MUIS only), not as the app starts: opening it there asked the disk about the
    // preferences' folder on the main thread, at every start, for a file all but Singapore's users never read.
    private val prefs by lazy { context.getSharedPreferences("noor_timetables", Context.MODE_PRIVATE) }

    /** For tests (25 December 2026): the feed's answer and the clock (null: the feed itself, the phone's clock). */
    internal var bodyForTest: (() -> String)? = null
    internal var nowForTest: (() -> Long)? = null
    private fun now() = nowForTest?.invoke() ?: System.currentTimeMillis()

    suspend fun refreshIfDue(authority: Authority?) {
        val id = authority?.timetableId ?: return
        if (id != MUIS) return
        // (0.33) The check itself reads the preference file and the table (an asset and a file): off the main thread,
        // which the home screen calls this from.
        withContext(Dispatchers.Default) { refreshMuisIfDue(id) }
    }

    private suspend fun refreshMuisIfDue(id: String) {
        val now = now()
        fun since(what: String) = now - prefs.getLong("${what}_$id", 0L)
        val current = tables.get(id)
        val today = Instant.ofEpochMilli(now).dayIn(ZoneId.systemDefault())
        val left = current?.last?.let { ChronoUnit.DAYS.between(today, it) } ?: -1L
        // Nothing to do while the table already reaches well into the future and was checked this week. (25 December 2026:
        // this day, while it has less than two weeks left or is over. It was once a week then too, and a look without a
        // connection counted as one: a new year's times could stay away for a week with the table already published.
        // A look that failed is made again at the next opening, not within a quarter of an hour. Below 0: a clock set back.)
        if (since("checked") in 0 until (if (left < ENDING_DAYS) DAY_MS else WEEK_MS) || since("tried") in 0 until RETRY_MS) return
        if (left > 330) { mark("checked", id); return }
        mark("tried", id)
        val fresh = withContext(Dispatchers.IO) { runCatching { fetchMuis() }.onFailure { Log.i(TAG, "MUIS refresh failed: ${it.message}") }.getOrNull() } ?: return
        // (To the end, once it is begun: Minhad closed in between left the new times stored and the alarms at the old ones.)
        joined(current, fresh, today)?.let { withContext(NonCancellable) { tables.store(id, it); onUpdated() } }
        mark("checked", id)
    }

    /**
     * (25 December 2026) [current] with [fresh]'s days, or null when [fresh] has none to come that [current] lacks. (Until
     * then it had to have more days than [current]: a feed that dropped its oldest year for the new one had one fewer, and
     * would have been refused all year.) A day of the feed further from Minhad's own calculation than [FAR_MINUTES] is a
     * mistake and is left out, as one that cannot be read is: it is calculated. A new year with more than [BAD_DAYS] days
     * missing or left out is not taken at all: another place's table, or MUIS has changed its rule, and a person must look.
     */
    private fun joined(current: Timetable?, fresh: Timetable, today: LocalDate): Timetable? {
        fun news(t: Timetable) = t.dates.any { it >= today && (current == null || it !in current) }
        if (!news(fresh)) return null
        val zone = ZoneId.of("Asia/Singapore") // (Here, not beside [SINGAPORE]: it reads the disk, and that is made as the app starts.)
        val good = fresh.only { date ->
            val own = PrayerEngine.compute(date, SINGAPORE, zone, Profiles.SINGAPORE).minutes
            val published = fresh.minutes(date)!!
            ORDER.withIndex().all { (i, p) -> own[p]?.let { abs(it - published[i]) <= FAR_MINUTES } == true }
        }
        val refused = good.dates.groupBy { it.year }.filter { (year, days) -> year > (current?.last?.year ?: 0) && days.size < Year.of(year).length() - BAD_DAYS }.keys
        val taken = good.only { it.year !in refused }
        if (taken.size < fresh.size) Log.w(TAG, "MUIS: ${fresh.size - taken.size} days not taken, years refused: $refused")
        return if (!news(taken)) null else if (current == null) taken else current + taken
    }

    private fun mark(what: String, id: String) = prefs.edit().putLong("${what}_$id", now()).apply()

    private fun download(): String {
        val url = URL("https://data.gov.sg/api/action/datastore_search?resource_id=$MUIS_DATASET&limit=5000")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        return body
    }

    private fun fetchMuis(): Timetable {
        val body = bodyForTest?.invoke() ?: download()
        val records = JSONObject(body).getJSONObject("result").getJSONArray("records")
        val lines = (0 until records.length()).mapNotNull { i -> runCatching {
            val r = records.getJSONObject(i)
            listOf(r.getString("Date"), am(r.getString("Subuh")), am(r.getString("Syuruk")), noon(r.getString("Zohor")),
                pm(r.getString("Asar")), pm(r.getString("Maghrib")), pm(r.getString("Isyak"))).joinToString(",")
        }.getOrNull() }
        return Timetable.parse(MUIS, lines.joinToString("\n"))
    }

    companion object {
        const val MUIS = "muis_singapore"
        const val MUIS_DATASET = "d_a6a206cba471fe04b62dd886ef5eaf22"
        private const val TAG = "NoorTimetables"
        private const val WEEK_MS = 7 * 86_400_000L
        /** "Once a day": a little less, so that someone who opens Minhad a few minutes earlier than yesterday is not a day late. */
        private const val DAY_MS = 20 * 3_600_000L
        private const val RETRY_MS = 15 * 60_000L
        /** With fewer days than this left in the table, the next one is looked for every day. */
        private const val ENDING_DAYS = 14L
        /** From 2024 to 2026 no published time is more than 2 minutes from the calculation: 10 lets MUIS change a margin, and catches a wrong hour, day or place. */
        private const val FAR_MINUTES = 10
        private const val BAD_DAYS = 5
        private val SINGAPORE = GeoPoint(1.3521, 103.8198)
        /** The order of a table's times. */
        private val ORDER = listOf(Prayer.FAJR, Prayer.SHURUQ, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)

        // MUIS writes afternoon times both as 12-hour ("04:34") and 24-hour ("16:34"); normalise to 24 h.
        fun am(t: String) = norm(t, false)
        fun pm(t: String) = norm(t, true)
        fun noon(t: String) = norm(t, t.substringBefore(':').trim().toInt() < 11)
        private fun norm(t: String, afternoon: Boolean): String {
            val (h, m) = t.trim().split(':').map { it.toInt() }
            return "%02d:%02d".format(java.util.Locale.ROOT, if (afternoon && h < 12) h + 12 else h, m)
        }
    }
}
