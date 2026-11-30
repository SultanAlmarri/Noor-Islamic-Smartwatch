package com.noor.alerts

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.os.UserManagerCompat
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.Armed
import com.noor.prayer.alerts.PlannedAlert
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * 0.22: what the prayer alarms remember between firings, in device-protected storage (readable before the phone is
 * first unlocked after a restart: Direct Boot):
 *
 * - the prayers of each day already dealt with (alerted, or reported late), so the same Adhan is never called twice;
 * - the alarm armed for each prayer, so one whose time has come but which Android has not delivered yet is never
 *   silently replaced by the next day's;
 * - a copy of the times and choices the alarms were planned from, so the alarms can be armed and fired before unlock,
 *   when the app's own settings (in credential storage) cannot be read.
 */
internal object AlertStore {
    private const val FILE = "noor_alert_state"
    private const val SNAPSHOT = "config"
    /** Days of handled prayers kept per prayer (today, and a little before it for a clock put back). */
    private const val KEEP = 4

    fun deviceContext(context: Context): Context =
        if (Build.VERSION.SDK_INT >= 24) context.applicationContext.createDeviceProtectedStorageContext() else context.applicationContext

    private fun prefs(context: Context): SharedPreferences = deviceContext(context).getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** False before the phone's first unlock after a restart (Direct Boot): the app's own files cannot be read then. */
    fun unlocked(context: Context): Boolean = runCatching { UserManagerCompat.isUserUnlocked(context) }.getOrDefault(true)

    // ---- handled prayers ----

    /**
     * (0.33) A prayer of a day counts as dealt with while its time is the one it was dealt with at, or within this of it
     * (an alarm a little early, the clock put back, the user's minutes nudged). A time more than this later is another
     * prayer time: the same prayer of the same date at a place further west (a traveller landing in London on the day
     * Dubai's Dhuhr was called is called for London's, four hours later). Until 0.32 the date alone counted, and
     * every prayer already called that day at the place left was silent at the place arrived at.
     */
    internal const val SAME_PRAYER_MS = 30 * 60_000L

    /** The days [p] was dealt with on: each its date and (since 0.33) the prayer's time then, or null where an older version wrote it. */
    private fun handledDays(context: Context, p: Prayer): Map<String, Long?> =
        prefs(context).getString("h." + p.name, null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            .associate { e -> e.substringBefore('@') to e.substringAfter('@', "").toLongOrNull() }

    private fun same(dealtAtMs: Long?, at: Instant?): Boolean = dealtAtMs == null || at == null || at.toEpochMilli() <= dealtAtMs + SAME_PRAYER_MS

    /** Whether [p] of [date], now at [at] (null: whenever), has been dealt with. */
    fun isHandled(context: Context, p: Prayer, date: LocalDate, at: Instant? = null): Boolean =
        handledDays(context, p).let { h -> date.toString() in h && same(h[date.toString()], at) }

    /**
     * [p] of [date] (at [at]) has been dealt with: it is never planned or called again, unless its time becomes a much
     * later one ([SAME_PRAYER_MS]). Only the latest few days are kept.
     */
    fun markHandled(context: Context, p: Prayer, date: LocalDate, at: Instant? = null) = synchronized(this) {
        val days = handledDays(context, p) + (date.toString() to at?.toEpochMilli())
        val kept = days.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sortedDescending().take(KEEP)
        prefs(context).edit().putString("h." + p.name, kept.joinToString(",") { d -> d.toString() + (days[d.toString()]?.let { "@$it" } ?: "") }).apply()
    }

    /** As [isHandled], for planning: each prayer at the time [config] gives it now. */
    fun handled(context: Context, config: WatchConfig? = null): (Prayer, LocalDate) -> Boolean {
        val all = Prayer.entries.associateWith { handledDays(context, it) }
        return { p, d ->
            val h = all[p].orEmpty()
            d.toString() in h && same(h[d.toString()], h[d.toString()]?.let { config?.day(d)?.instant(p) })
        }
    }

    // ---- what is armed ----

    fun armed(context: Context): Map<Prayer, Armed> = Prayer.entries.mapNotNull { p ->
        prefs(context).getString("a." + p.name, null)?.split('|')?.let { f ->
            runCatching { p to Armed(LocalDate.parse(f[0]), Instant.ofEpochMilli(f[1].toLong())) }.getOrNull()
        }
    }.toMap()

    /** The prayer alarms armed now (one per prayer at most); every other prayer has none. */
    fun setArmed(context: Context, plan: List<PlannedAlert>) = synchronized(this) {
        val byPrayer = plan.associateBy { it.prayer }
        val e = prefs(context).edit()
        for (p in Prayer.entries) {
            val x = byPrayer[p]
            if (x == null) e.remove("a." + p.name) else e.putString("a." + p.name, x.date.toString() + "|" + x.at.toEpochMilli())
        }
        e.apply()
    }

    /** [p]'s alarm of [date] has been delivered and needs nothing more (nothing was due). */
    fun clearArmed(context: Context, p: Prayer, date: LocalDate) = synchronized(this) {
        if (armed(context)[p]?.date == date) prefs(context).edit().remove("a." + p.name).apply()
    }

    // ---- (0.33) the user's alarms as armed ----

    /** Each of the user's alarms armed now, by its id: its prayer's date and the time it rings. */
    fun armedAlarms(context: Context): Map<Int, Armed> = prefs(context).all.mapNotNull { (k, v) ->
        if (!k.startsWith("am.")) return@mapNotNull null
        val f = (v as? String)?.split('|') ?: return@mapNotNull null
        runCatching { k.removePrefix("am.").toInt() to Armed(LocalDate.parse(f[0]), Instant.ofEpochMilli(f[1].toLong())) }.getOrNull()
    }.toMap()

    fun setArmedAlarms(context: Context, alarms: List<com.noor.prayer.alerts.PlannedAlarm>) = synchronized(this) {
        val p = prefs(context)
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("am.")) e.remove(k)
        for (a in alarms) e.putString("am." + a.alarm.id, a.date.toString() + "|" + a.at.toEpochMilli())
        e.apply()
    }

    /**
     * The alarm [id] of [date] at [atMs] is being delivered: it is no longer waiting to be (a re-arming plans its next
     * ring). False when this very ring was delivered before (armed twice in the moment it was due): it rings once.
     */
    fun claimAlarm(context: Context, id: Int, date: String?, atMs: Long): Boolean = synchronized(this) {
        val p = prefs(context)
        val ring = "$date|$atMs"
        val again = p.getString("ar.$id", null) == ring
        p.edit().remove("am.$id").putString("ar.$id", ring).apply()
        !again
    }

    // ---- alarms being delivered now (this process) ----

    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private fun key(p: Prayer, date: LocalDate) = p.name + "|" + date
    fun begin(p: Prayer, date: LocalDate) { inFlight += key(p, date) }
    fun end(p: Prayer, date: LocalDate) { inFlight -= key(p, date) }
    fun inFlight(p: Prayer, date: LocalDate): Boolean = key(p, date) in inFlight

    /** What is armed and not being delivered right now: what a reschedule must not lose. */
    fun pending(context: Context): Map<Prayer, Armed> = armed(context).filterNot { (p, a) -> inFlight(p, a.date) }

    // ---- the copy for Direct Boot ----

    fun saveSnapshot(context: Context, config: WatchConfig?) {
        val e = prefs(context).edit()
        if (config == null) e.remove(SNAPSHOT) else e.putString(SNAPSHOT, config.encode())
        e.apply()
    }

    fun snapshot(context: Context): WatchConfig? = prefs(context).getString(SNAPSHOT, null)?.let { runCatching { WatchConfig.decode(it) }.getOrNull() }

    @androidx.annotation.VisibleForTesting
    fun clearForTests(context: Context) { prefs(context).edit().clear().commit(); inFlight.clear() }
}
