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

    /**
     * The app's device-protected storage (readable before the first unlock), made once per process. (Alerts audit,
     * 16 December 2026: made afresh at every call, as until then, each preference file opened through it looked for its
     * folder on the disk again, a `File.exists` on the main thread at every claim in AlertReceiver.onReceive, at the
     * player's start and at its end: StrictMode counted some twenty in each Adhan on the bench build, 1 to 80 ms each on
     * a busy emulator. Made once, the folder is looked for once.)
     */
    fun deviceContext(context: Context): Context {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT < 24) return app
        deviceProtected?.let { (a, d) -> if (a === app) return d }
        return app.createDeviceProtectedStorageContext().also { deviceProtected = app to it }
    }
    @Volatile private var deviceProtected: Pair<Context, Context>? = null

    private fun prefs(context: Context): SharedPreferences = deviceContext(context).getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** False before the phone's first unlock after a restart (Direct Boot): the app's own files cannot be read then. */
    fun unlocked(context: Context): Boolean = runCatching { UserManagerCompat.isUserUnlocked(context) }.getOrDefault(true)

    // ---- handled prayers ----

    /**
     * (0.33) A prayer of a day counts as dealt with while its time is the one it was dealt with at, or within this of it
     * (an alarm a little early, the clock put back, the user's minutes nudged). A time more than this later, at another
     * place, is another prayer time: the same prayer of the same date at a place further west (a traveller landing in
     * London on the day Dubai's Dhuhr was called is called for London's, four hours later). Until 0.32 the date alone
     * counted, and every prayer already called that day at the place left was silent at the place arrived at.
     * (0.33 review) At the same place a later time is the same prayer, whatever moved it (Asr called at 15:30 by the
     * standard school, the user choosing Hanafi at 15:45, which puts Asr at 16:30; Isha's minutes; another method, a
     * new official table): it is not called twice.
     */
    internal const val SAME_PRAYER_MS = 30 * 60_000L

    /** Where a prayer was dealt with, as it is kept: the place's point to about a kilometre. */
    fun placeKey(config: WatchConfig?): String? = config?.point?.let { String.format(java.util.Locale.ROOT, "%.2f/%.2f", it.latitude, it.longitude) }

    /** When and where [p] was dealt with on a day: the prayer's time then and (0.33 review) the place; null where an older version wrote none. */
    private data class Dealt(val atMs: Long?, val place: String?)

    /** The days [p] was dealt with on ("date", "date@time" before the review, "date@time@place" since). */
    private fun handledDays(context: Context, p: Prayer): Map<String, Dealt> =
        prefs(context).getString("h." + p.name, null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            .associate { e -> e.split('@').let { f -> f[0] to Dealt(f.getOrNull(1)?.toLongOrNull(), f.getOrNull(2)?.ifEmpty { null }) } }

    /** Whether a prayer dealt with as [dealt] is the same prayer now at [at] at [place]: only a much later time at another place is not. */
    private fun same(dealt: Dealt?, at: Instant?, place: String?): Boolean {
        val dealtAt = dealt?.atMs ?: return true
        if (at == null || at.toEpochMilli() <= dealtAt + SAME_PRAYER_MS) return true
        return dealt.place == null || place == null || samePlace(dealt.place, place)
    }

    /**
     * Whether two [placeKey]s are one place: within [SAME_PLACE_KM] of each other, so a location that wanders a little
     * (a GPS fix, a key's last figure turning over) is still the place the prayer was called at. Moving that far cannot
     * move a prayer by more than a minute or two; a journey that moves one by half an hour is hundreds of kilometres.
     */
    internal fun samePlace(a: String, b: String): Boolean {
        if (a == b) return true
        val p = a.split('/').mapNotNull { it.toDoubleOrNull() }; val q = b.split('/').mapNotNull { it.toDoubleOrNull() }
        if (p.size != 2 || q.size != 2) return false
        val r = Math.PI / 180.0
        val h = Math.sin((q[0] - p[0]) * r / 2).let { it * it } + Math.cos(p[0] * r) * Math.cos(q[0] * r) * Math.sin((q[1] - p[1]) * r / 2).let { it * it }
        return 2 * 6371.0 * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0))) <= SAME_PLACE_KM
    }

    /** How near two places must be to be one place for [same]. */
    internal const val SAME_PLACE_KM = 25.0

    /** Whether [p] of [date], now at [at] (null: whenever) at [place] ([placeKey]; null: unknown), has been dealt with. */
    fun isHandled(context: Context, p: Prayer, date: LocalDate, at: Instant? = null, place: String? = null): Boolean =
        handledDays(context, p).let { h -> date.toString() in h && same(h[date.toString()], at, place) }

    /**
     * [p] of [date] (at [at], at [place]) has been dealt with: it is never planned or called again, unless it comes again
     * much later at another place ([SAME_PRAYER_MS]). Only the latest few days are kept.
     */
    fun markHandled(context: Context, p: Prayer, date: LocalDate, at: Instant? = null, place: String? = null) = synchronized(this) {
        val days = handledDays(context, p) + (date.toString() to Dealt(at?.toEpochMilli(), place))
        val kept = days.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sortedDescending().take(KEEP)
        prefs(context).edit().putString("h." + p.name, kept.joinToString(",") { d ->
            val x = days[d.toString()]
            d.toString() + (x?.atMs?.let { "@$it" + (x.place?.let { pl -> "@$pl" } ?: "") } ?: "")
        }).apply()
    }

    /**
     * (Alerts audit, 16 December 2026) Forgets the marks that cannot be real: a prayer dealt with at a time more than
     * [SAME_PRAYER_MS] after [nowMs] (its time as it was dealt with; for an older mark, the time [config] gives it) was
     * dealt with by a clock that ran ahead, a wrong date or a bad network time since put right. Kept, such a mark
     * silenced that prayer when its real time came, and the marks of days ahead filled the few days kept, so the prayer
     * dealt with now was dropped as soon as it was marked: it was armed again at its own, past, time, Android delivered
     * it five seconds later, and its Adhan began again every five seconds, without end. A clock put back by less than
     * [SAME_PRAYER_MS] leaves the prayer dealt with, as before (it is not called twice). Run at every re-arming
     * (a change of the clock or the time zone re-arms) and before a prayer alarm is looked at.
     */
    fun forgetImpossible(context: Context, config: WatchConfig?, nowMs: Long) = synchronized(this) {
        val edit = prefs(context).edit()
        var forgot = 0
        for (p in Prayer.entries) {
            val days = handledDays(context, p)
            val kept = days.filter { (d, x) ->
                val at = x.atMs ?: runCatching { config?.day(LocalDate.parse(d))?.instant(p)?.toEpochMilli() }.getOrNull()
                at == null || at <= nowMs + SAME_PRAYER_MS
            }
            if (kept.size == days.size) continue
            forgot += days.size - kept.size
            edit.putString("h." + p.name, kept.entries.joinToString(",") { (d, x) ->
                d + (x.atMs?.let { "@$it" + (x.place?.let { pl -> "@$pl" } ?: "") } ?: "")
            })
        }
        // (25 December 2026) The user's alarms too: a ring delivered by the clock that ran ahead ([claimAlarm]) made the real
        // ring, the same day and time, look like a second delivery of it, and it never rang.
        // (And the reminders shown, the same way.)
        for ((k, v) in prefs(context).all) if (k.startsWith("ar.") || k.startsWith("rr.")) {
            val at = (v as? String)?.split('|')?.getOrNull(1)?.toLongOrNull() ?: continue
            if (at > nowMs + SAME_PRAYER_MS) { edit.remove(k); forgot++ }
        }
        if (forgot > 0) { edit.apply(); android.util.Log.i("NoorAlert", "forgot $forgot prayer(s) or alarm(s) dealt with ahead of the clock") }
    }

    /** As [isHandled], for planning: each prayer at the time and the place [config] gives it now. */
    fun handled(context: Context, config: WatchConfig? = null): (Prayer, LocalDate) -> Boolean {
        val all = Prayer.entries.associateWith { handledDays(context, it) }
        val place = placeKey(config)
        return { p, d ->
            val h = all[p].orEmpty()
            d.toString() in h && same(h[d.toString()], h[d.toString()]?.atMs?.let { config?.day(d)?.instant(p) }, place)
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

    // ---- (24 December 2026) a test ring armed ([AlertScheduler.scheduleTest]), for [HeldBroadcast] ----

    fun testAt(context: Context): Long? = prefs(context).getLong("t.at", -1L).takeIf { it > 0L }
    fun setTestAt(context: Context, atMs: Long) { prefs(context).edit().putLong("t.at", atMs).apply() }

    // ---- (0.33) the user's alarms as armed ----

    /** Each of the user's alarms armed now, by its id: its prayer's date and the time it rings. */
    fun armedAlarms(context: Context): Map<Int, Armed> = prefs(context).all.mapNotNull { (k, v) ->
        if (!k.startsWith("am.")) return@mapNotNull null
        val f = (v as? String)?.split('|') ?: return@mapNotNull null
        runCatching { k.removePrefix("am.").toInt() to Armed(LocalDate.parse(f[0]), Instant.ofEpochMilli(f[1].toLong())) }.getOrNull()
    }.toMap()

    /** [on]: the user's alarms that are on (null: not known): what is kept of one turned off is forgotten, so that turned on again it rings. */
    fun setArmedAlarms(context: Context, alarms: List<com.noor.prayer.alerts.PlannedAlarm>, on: Set<Int>? = null) = synchronized(this) {
        val p = prefs(context)
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("am.") || on != null && k.startsWith("ar.") && k.removePrefix("ar.").toIntOrNull() !in on) e.remove(k)
        for (a in alarms) e.putString("am." + a.alarm.id, a.date.toString() + "|" + a.at.toEpochMilli() + "|" + ruleOf(a.alarm))
        e.apply()
    }

    /** What the person set of an alarm's time ("FAJR-10"): another of these is another alarm; its prayer's own time moving is not. */
    fun ruleOf(a: com.noor.prayer.alerts.PrayerAlarm): String = a.prayer.name + (if (a.after) "+" else "-") + a.minutes

    /** The [ruleOf] each alarm was armed with, by its id (none for one armed by an earlier version). */
    fun armedRules(context: Context): Map<Int, String> = prefs(context).all.mapNotNull { (k, v) ->
        if (!k.startsWith("am.")) return@mapNotNull null
        (k.removePrefix("am.").toIntOrNull() ?: return@mapNotNull null) to ((v as? String)?.split('|')?.getOrNull(2) ?: return@mapNotNull null)
    }.toMap()

    /**
     * The alarm [id] of [date] at [atMs] is being delivered: it is no longer waiting to be (a re-arming plans its next
     * ring). False when this very ring was delivered before (armed twice in the moment it was due): it rings once.
     * [rule], [place]: as it was armed ([ruleOf], [placeKey]), kept with it for [hasRung].
     */
    fun claimAlarm(context: Context, id: Int, date: String?, atMs: Long, rule: String? = null, place: String? = null): Boolean = synchronized(this) {
        val p = prefs(context)
        val ring = "$date|$atMs"
        val again = p.getString("ar.$id", null)?.split('|')?.take(2)?.joinToString("|") == ring
        p.edit().remove("am.$id").putString("ar.$id", ring + "|" + (rule ?: "") + "|" + (place ?: "")).apply()
        !again
    }

    /** The alarm [id] was delivered but did not ring (its prayer had moved later meanwhile): its ring of that day is still to come. */
    fun unclaimAlarm(context: Context, id: Int) = synchronized(this) { prefs(context).edit().remove("ar.$id").apply() }

    /**
     * (25 December 2026) Whether [ring] has rung already, its prayer's time having moved since: the same alarm, set the same
     * way, for the same prayer date, by the prayers' own rule ([same]: only a much later time at another place is another
     * ring). Until then only the very same moment counted: "10 minutes before Fajr" rang at 5:20, Fajr moved a minute
     * later (Minhad opened, a new position), and it rang again at 5:21.
     */
    fun hasRung(context: Context, ring: com.noor.prayer.alerts.PlannedAlarm, place: String?): Boolean =
        done(prefs(context).getString("ar." + ring.alarm.id, null), ring.date, ruleOf(ring.alarm), ring.at, place)

    /** [kept] ("date|at|rule|place", the last two empty where not known) is this [date]'s, by the same [rule]. */
    private fun done(kept: String?, date: LocalDate, rule: String, at: Instant, place: String?): Boolean {
        val f = kept?.split('|') ?: return false
        if (f[0] != date.toString()) return false
        // (Kept by a version that wrote no rule: the person may have set the alarm anew since, so only that very ring, as
        // that version had it. On the day of the update an alarm set to a later time was silent.)
        if (f.getOrNull(2).isNullOrEmpty()) return f.getOrNull(1)?.toLongOrNull() == at.toEpochMilli()
        if (f[2] != rule) return false
        return same(Dealt(f.getOrNull(1)?.toLongOrNull(), f.getOrNull(3)?.ifEmpty { null }), at, place)
    }

    /** As [hasRung], for a reminder before or after a prayer ([reminded]). */
    fun hasReminded(context: Context, r: com.noor.prayer.alerts.PlannedReminder, place: String?): Boolean =
        done(prefs(context).getString(shownKey(r.prayer, r.after), null), r.date, leadOf(r).toString(), r.remindAt, place)

    /** The reminder of [p] ([after]) of [date], [lead] minutes from the prayer, is shown now for [remindAt]. */
    fun reminded(context: Context, p: Prayer, after: Boolean, date: LocalDate, remindAt: Instant, lead: Long, place: String?) = synchronized(this) {
        prefs(context).edit().putString(shownKey(p, after), listOf(date, remindAt.toEpochMilli(), lead, place ?: "").joinToString("|")).apply()
    }

    private fun shownKey(p: Prayer, after: Boolean) = "rr." + p.name + if (after) ".A" else ".B"

    /** How many minutes from its prayer [r] shows. */
    fun leadOf(r: com.noor.prayer.alerts.PlannedReminder): Long = java.time.Duration.between(r.at, r.remindAt).abs().toMinutes()

    // ---- (0.36) the reminders before and after the prayers, as armed ----

    private fun reminderKey(p: Prayer, after: Boolean) = "ra." + p.name + if (after) ".A" else ".B"

    /** The reminders armed now: each with its prayer's date and time and when it shows. */
    fun armedReminders(context: Context): List<com.noor.prayer.alerts.PlannedReminder> = Prayer.entries.flatMap { p ->
        listOf(false, true).mapNotNull { after ->
            prefs(context).getString(reminderKey(p, after), null)?.split('|')?.let { f ->
                runCatching {
                    com.noor.prayer.alerts.PlannedReminder(p, LocalDate.parse(f[0]), Instant.ofEpochMilli(f[1].toLong()), Instant.ofEpochMilli(f[2].toLong()), after)
                }.getOrNull()
            }
        }
    }

    fun setArmedReminders(context: Context, reminders: List<com.noor.prayer.alerts.PlannedReminder>) = synchronized(this) {
        val e = prefs(context).edit()
        for (p in Prayer.entries) for (after in listOf(false, true)) {
            val r = reminders.firstOrNull { it.prayer == p && it.after == after }
            if (r == null) e.remove(reminderKey(p, after))
            else e.putString(reminderKey(p, after), r.date.toString() + "|" + r.at.toEpochMilli() + "|" + r.remindAt.toEpochMilli())
        }
        e.apply()
    }

    /**
     * The reminder of [p] ([after]) of [date] is being delivered: it is no longer waiting to be, so the re-arming that
     * follows plans the next one instead of keeping this one ([com.noor.prayer.alerts.AlertPlanner.keepDueReminders]).
     */
    fun claimReminder(context: Context, p: Prayer, after: Boolean, date: LocalDate) = synchronized(this) {
        val k = reminderKey(p, after)
        if (prefs(context).getString(k, null)?.substringBefore('|') == date.toString()) prefs(context).edit().remove(k).apply()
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
    fun clearForTests(context: Context) { prefs(context).edit().clear().commit(); inFlight.clear(); UpcomingAlarms.clearForTests(context) }
}
