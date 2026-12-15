package com.noor.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.os.UserManager
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.SoundIds
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.33) A phone, simulated, for the alarms' tests: Robolectric's AlarmManager holds what the real scheduler arms, the
 * clock is this object's ([AlertClock]), and each alarm whose time has come is taken out of the AlarmManager and
 * delivered to the real receiver as Android delivers it (every alarm due at one moment sent before any is handled; an
 * alarm's extras as they were when it was sent). What the receiver then does is collected: what it sent to the player
 * ([rang]: an Adhan or one of the user's alarms), the notifications it posted ([notes]) and the alert history.
 *
 * It can be restarted (its alarms gone, as after a reboot or an app update), its clock set, its alarms delivered late,
 * twice or not at all. Not simulated: the player itself (AdhanService is driven by its own tests), Android's batching
 * of inexact alarms, Doze. Simulated time is always in the future of the real clock, so Robolectric's AlarmManager
 * never fires an alarm of its own accord. [exact] false: Android does not let the app set exact alarms ("Alarms &
 * reminders" off): it arms inexact ones, which the test then delivers as late as it says.
 */
internal class SimPhone(startMs: Long, exact: Boolean = true) {
    val app: TestHostApp get() = RuntimeEnvironment.getApplication() as TestHostApp
    @Volatile var nowMs: Long = startMs
    val now: Instant get() = Instant.ofEpochMilli(nowMs)

    /** Something sent to the player at [nowMs] (the simulated clock): the Adhan of a prayer, or one of the user's alarms. */
    class Rang(val nowMs: Long, val request: PlayRequest) {
        val alarmId: Int get() = request.alarmId
        val prayer: Prayer? get() = if (request.alarmId != 0) null else Prayer.entries.firstOrNull { AlertNotifications.idFor(it) == request.notificationId }
        override fun toString() = "${prayer ?: "alarm $alarmId"} due ${Instant.ofEpochMilli(request.atMs)} sent ${Instant.ofEpochMilli(nowMs)}"
    }

    /** A notification posted at [nowMs]. */
    class Note(val nowMs: Long, val id: Int, val channel: String, val title: String, val text: String) {
        override fun toString() = "$channel #$id \"$title\" at ${Instant.ofEpochMilli(nowMs)}"
    }

    val rang = ArrayList<Rang>()
    val notes = ArrayList<Note>()
    /** How many alarms were delivered. */
    var delivered = 0
    /** (0.37) How many of them were an alarm's notice before it rings ([UpcomingAlarms]: it posts a notice, it rings nothing). */
    val noticesDelivered: Int get() = noticeCount
    private var noticeCount = 0
    /**
     * (0.37) True: the notifications stay in the shade between steps (as on a phone), so a test can see one taken away
     * or replaced; [notes] then lists each one again at every step it is still there. False (as until 0.36): each step's
     * notifications are listed once and cleared.
     */
    var keepNotifications = false

    private val am: AlarmManager get() = app.getSystemService(AlarmManager::class.java)
    private val nm: NotificationManager get() = app.getSystemService(NotificationManager::class.java)

    init {
        // (Robolectric's AlarmManager only holds the alarms: this phone delivers them.)
        org.robolectric.shadows.ShadowAlarmManager.setAutoSchedule(false)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(exact)
        AlertClock.nowMs = { nowMs }
        AlertStore.clearForTests(app)
        AlertLog.clear(app)
        // The default Adhan, whole and short: every prayer has a sound to play.
        // (And the default alert sound, for a prayer or sunrise set to a sound.)
        SoundLibrary.replaceForTests(SoundLibrary(listOf(SoundEntry(SoundIds.DEFAULT_ADHAN, SoundKind.ADHAN, "Makkah", "مكة", null, null, emptySet(), false,
            "sounds/full.ogg", 176.0, "sounds/short.ogg", 32.0, null),
            SoundEntry(SoundIds.DEFAULT_SOUND, SoundKind.ALT, "Chime", "رنين", null, null, emptySet(), false, "sounds/chime.ogg", 4.0, null, null, null)), { true }, null))
        app.alarmClock = true
        app.rings = true
    }

    /** As the app does at each change and each start: every alarm armed afresh. */
    fun arm(): ScheduleStatus = runBlocking { AlertScheduler.reschedule(app) }.also { settle() }

    /** What is armed, soonest first. */
    val armed: List<org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm> get() = shadowOf(am).scheduledAlarms.sortedBy { it.triggerAtTime }

    fun intentOf(a: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm): Intent = shadowOf(a.operation).savedIntent

    /** The time the prayer alarm of [p] is armed for, or null. */
    fun armedFor(p: Prayer): Long? = armed.firstOrNull { intentOf(it).let { i -> i.action == AlertScheduler.ACTION_FIRE && i.getStringExtra(AlertScheduler.EXTRA_PRAYER) == p.name } }?.triggerAtTime

    /** The time the user's alarm [id] is armed for (not its snooze), or null. */
    fun armedForAlarm(id: Int): Long? = armed.firstOrNull { intentOf(it).let { i -> i.action == AlertScheduler.ACTION_ALARM && i.getIntExtra(AlertScheduler.EXTRA_ALARM, 0) == id && !i.getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) } }?.triggerAtTime

    /**
     * The clock runs to [untilMs]: every alarm whose time comes on the way is delivered, [lateMs] after its time (0: on
     * its time, as an alarm-clock alarm is).
     */
    fun run(untilMs: Long, lateMs: Long = 0L) {
        var guard = 0
        while (true) {
            val next = armed.firstOrNull() ?: break
            val at = maxOf(nowMs, next.triggerAtTime + lateMs)
            if (at > untilMs) break
            nowMs = at
            deliverDue(lateMs)
            check(++guard < 200_000) { "the alarms never stop coming (at ${Instant.ofEpochMilli(nowMs)}: ${armed.take(3).map { intentOf(it).extras }})" }
        }
        nowMs = maxOf(nowMs, untilMs)
    }

    /** Every alarm due now (each [lateMs] late) leaves the AlarmManager and is delivered: all sent, then all handled. */
    fun deliverDue(lateMs: Long = 0L) {
        val due = armed.filter { it.triggerAtTime + lateMs <= nowMs }
        val intents = due.map { Intent(intentOf(it)) }
        for (a in due) a.operation?.let { am.cancel(it) }
        for (i in intents) { app.sendBroadcast(i); delivered++; if (i.action == UpcomingAlarms.ACTION_UPCOMING) noticeCount++ }
        settle()
    }

    /** One alarm's intent delivered now, whether or not it is armed (a second delivery, a stale one). */
    fun deliver(intent: Intent) { app.sendBroadcast(Intent(intent)); delivered++; settle() }

    /** The same intents all sent before any is handled. */
    fun deliverTogether(intents: List<Intent>) { for (i in intents) { app.sendBroadcast(Intent(i)); delivered++ }; settle() }

    /** Everything the receivers started runs to its end, and what they did is collected. */
    fun settle() {
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            runBlocking { alertScope.coroutineContext[Job]!!.children.toList().forEach { it.join() } }
        }
        shadowOf(Looper.getMainLooper()).idle()
        while (true) {
            val s = shadowOf(app).nextStartedService ?: break
            if (s.action == AdhanService.ACTION_PLAY) PlayRequest.from(s)?.let { rang += Rang(nowMs, it) }
        }
        for (n in nm.activeNotifications) notes += Note(nowMs, n.id, n.notification.channelId, n.notification.extras.getCharSequence("android.title")?.toString() ?: "",
            (n.notification.extras.getCharSequence("android.bigText") ?: n.notification.extras.getCharSequence("android.text"))?.toString() ?: "")
        if (!keepNotifications) nm.cancelAll()
    }

    /**
     * The phone restarts (or the app is updated): the alarms Android held are gone, and so is everything the process
     * remembered. [unlocked] false: before its first unlock (Direct Boot). Then the system's broadcast re-arms.
     */
    fun restart(action: String = Intent.ACTION_BOOT_COMPLETED, unlocked: Boolean = true) {
        for (a in armed) a.operation?.let { am.cancel(it) }
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(unlocked)
        system(action)
    }

    /** A system broadcast the alarms listen to (restart, app update, clock or time-zone change, exact alarms allowed). */
    fun system(action: String) { app.sendBroadcast(Intent(app, SystemEventsReceiver::class.java).setAction(action)); settle() }

    /** The prayers' Adhans sent to the player (not the user's alarms), in order. */
    val adhans: List<Rang> get() = rang.filter { it.alarmId == 0 }

    companion object {
        /** After each test: the phone's own clock again, and nothing left of the simulated one. */
        fun reset() {
            AlertClock.nowMs = System::currentTimeMillis
            SoundLibrary.replaceForTests(null)
            org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        }

        fun config(lat: Double, lon: Double, zone: String, profile: String, name: String, rule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED) = WatchConfig(
            point = GeoPoint(lat, lon, 5.0), zoneId = zone, placeEn = name, placeAr = null, fromGps = false, profileId = profile, asrSchool = null,
            highLatitudeRule = rule, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

        val DUBAI = config(25.2048, 55.2708, "Asia/Dubai", Profiles.DUBAI_IACAD.id, "Dubai")
        val LONDON = config(51.5074, -0.1278, "Europe/London", Profiles.MWL.id, "London")

        fun at(date: LocalDate, h: Int, m: Int, zone: String): Long = date.atTime(h, m).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()

        /** A day's times as a table (minutes after midnight: Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha), for [dates]. */
        fun table(dates: Iterable<LocalDate>, minutes: (LocalDate) -> IntArray) = com.noor.prayer.authority.Timetable("test", dates.associateWith(minutes))
    }
}
