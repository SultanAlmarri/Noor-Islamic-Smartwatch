package com.noor.prayer.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * What an alarm rings with (0.17; 0.18 adds the phone's ringtone and Noor's own sounds: the Adhan voices and the sound
 * effects, each full or short, as the owner asked).
 */
enum class AlarmSound {
    /** The phone's own alarm sound, as the Clock app's alarms ring with (chosen in the phone's sound settings). */
    PHONE_ALARM,
    /** A notification with the phone's notification sound, and nothing to stop: a reminder. */
    NOTIFICATION,
    /** A recording the user added ([PrayerAlarm.customId]). */
    CUSTOM,
    /** 0.18: the phone's ringtone. */
    RINGTONE,
    /** 0.18: one of Noor's sounds ([PrayerAlarm.customId] "adhan.…" or "fx.…"), in full or short ([PrayerAlarm.short]). */
    LIBRARY,
}

/**
 * An alarm set a number of minutes before or after a prayer (0.17), like an alarm in the Clock app, but tied to the
 * prayer's time each day: "25 minutes before Fajr", "10 minutes after Dhuhr". It rings on the phone like an alarm,
 * with Stop and Snooze, on the days chosen, and has its own switch: it does not depend on the Adhan being on.
 */
data class PrayerAlarm(
    /** 1..[MAX], unique among the alarms; the alarm's own slot with Android's alarm service. */
    val id: Int,
    val prayer: Prayer,
    /** 1..[MAX_MINUTES] (0.27: up to 24 hours). */
    val minutes: Int,
    /** False: before the prayer begins; true: after. */
    val after: Boolean,
    val enabled: Boolean = true,
    /** The days it rings on (the prayer's day), one bit a day, Monday the lowest. */
    val days: Int = PrayerAlert.ALL_DAYS,
    /** The user's name for it ("Wake up"), or blank. */
    val label: String = "",
    val sound: AlarmSound = AlarmSound.PHONE_ALARM,
    /**
     * With [AlarmSound.CUSTOM]: the user's recording ("custom.…"); with [AlarmSound.LIBRARY], Noor's sound ("fx.sparrow"),
     * or (0.27) one of them at random: [SoundIds.RANDOM] a voice, [SoundIds.RANDOM_SOUND] an alert sound.
     */
    val customId: String? = null,
    val vibrate: Boolean = true,
    /**
     * Minutes Snooze puts it off by; 0 = no Snooze. (15 December 2026, as Samsung's Clock: one of [SNOOZE_CHOICES], 5, 10,
     * 15 or 30, or Custom, any of 1 to [MAX_SNOOZE]; 5 for a new alarm. Until then 5, 10 or 15, and 10 for a new one.)
     */
    val snoozeMinutes: Int = DEFAULT_SNOOZE,
    /** 0.18: with [AlarmSound.LIBRARY], the sound's short version (the Adhan's opening, a bird's chirp or two). */
    val short: Boolean = false,
    /**
     * 0.27: the alarm's own volume, percent of the phone's alarm volume (the owner, 28 November 2026: "when I'm setting a
     * new alarm, why can't I control the volume of it?"). 100, the default, is how every alarm rang until 0.26.
     */
    val volumePercent: Int = 100,
    /**
     * 0.35: "Off for today" (the owner: "turn off an alarm just for today, and I want it to automatically turn on for
     * tomorrow, just like in the Samsung Alarms app"): the one ring of the prayer date [skipDate] does not ring; every
     * other ring does. Named by the ring's PRAYER date ([PlannedAlarm.date]), never by its time or the phone's calendar
     * date: "30 min after Isha" rings after midnight, "24 h before Fajr" the day before, and the time moves with the
     * place and the settings; the prayer date of one ring does not. Null: nothing skipped. A date gone by means nothing
     * (prayer dates never come back) and is cleared ([withoutStaleSkip]); turning the alarm off or on, or editing it,
     * clears it, as Samsung's and Pixel's clocks do.
     */
    val skipDate: LocalDate? = null,
    /**
     * (15 December 2026, Samsung's "Repeat") How many times the alarm may be snoozed, one ring to the next: 3 or 5, or
     * [SNOOZE_FOREVER] (no limit). See [canSnooze]. Samsung's default, 3, is what every alarm made before it has.
     */
    val snoozeRepeat: Int = DEFAULT_REPEAT,
) {
    /** From the prayer's time to the alarm's: negative before it. */
    val offset: Duration get() = Duration.ofMinutes(if (after) minutes.toLong() else -minutes.toLong())

    fun on(day: DayOfWeek): Boolean = days and (1 shl (day.value - 1)) != 0

    /**
     * (15 December 2026) Whether a ring that comes after [snoozed] snoozes (0: the alarm's own ring) has Snooze. The one
     * place that decides it: the alarm, its ringing screen and its notification all ask here. Snooze is on, and the
     * repeats are not used up: with 3, the alarm rings and may be snoozed, then rings up to three times more, and the
     * last of those has no Snooze. Samsung's pages say only that the alarm stops snoozing at its count; that its last
     * ring shows no Snooze is Minhad's reading, and [LAST_RING_HAS_NO_SNOOZE] turns it off (then Snooze is always there
     * while it is on, and the count limits only the snoozes an alarm left ringing makes by itself, [snoozesByItself]).
     */
    fun canSnooze(snoozed: Int): Boolean = if (LAST_RING_HAS_NO_SNOOZE) snoozesByItself(snoozed) else snoozeMinutes > 0

    /**
     * (15 December 2026, Samsung: "if you miss the alarm while snooze is on, it keeps sounding up to the set count")
     * Whether a ring after [snoozed] snoozes that nobody stops snoozes by itself when its time is up.
     */
    fun snoozesByItself(snoozed: Int): Boolean = snoozeMinutes > 0 && (snoozeRepeat == SNOOZE_FOREVER || snoozed < snoozeRepeat)

    /** 0.35: whether the ring of the prayer date [date] is the one skipped ([skipDate]). */
    fun skips(date: LocalDate): Boolean = skipDate == date

    /**
     * 0.35: without a skip that can no longer matter: one more than two days before [today] (the place's date). A ring
     * is at most a day from its prayer date (24 hours before or after the prayer), so two days leaves a margin.
     */
    fun withoutStaleSkip(today: LocalDate): PrayerAlarm =
        if (skipDate != null && skipDate.isBefore(today.minusDays(2))) copy(skipDate = null) else this

    fun normalized(): PrayerAlarm = copy(
        minutes = minutes.coerceIn(1, MAX_MINUTES), days = days.coerceIn(0, PrayerAlert.ALL_DAYS),
        // (Not trimmed here: the editor keeps its draft in this form, and a space typed at the end must stay.)
        label = label.replace(Regex("[\\r\\n\\t]"), " ").take(MAX_LABEL),
        customId = customId?.takeIf { SoundIds.isValid(it) && SoundIds.isCustom(it) == (sound == AlarmSound.CUSTOM) && sound.hasId },
        sound = if (sound.hasId && customId?.let { SoundIds.isValid(it) && SoundIds.isCustom(it) == (sound == AlarmSound.CUSTOM) } != true) AlarmSound.PHONE_ALARM else sound,
        short = short && sound == AlarmSound.LIBRARY,
        snoozeMinutes = if (snoozeMinutes <= 0) 0 else snoozeMinutes.coerceAtMost(MAX_SNOOZE),
        snoozeRepeat = snoozeRepeat.takeIf { it in REPEAT_CHOICES } ?: DEFAULT_REPEAT,
        volumePercent = volumePercent.coerceIn(MIN_VOLUME, 100),
    )

    /**
     * One entry of the "alarms" field: commas between fields; the label percent-encoded (no , ; | = left in it). (New
     * fields go at the end: 0.18 the length, 0.27 the volume, 0.35 the date skipped; a reader that stops before them reads
     * the rest as before. The date is written only when there is one, so an alarm with none encodes exactly as in 0.34.
     * 15 December 2026: the snooze's repeats, written only when not Samsung's default, 3, after the date or an empty
     * field for none: an alarm with 3 encodes as before, and one saved before it reads as 3.)
     */
    fun encode(): String = (listOf(
        id, if (enabled) 1 else 0, prayer.name, if (after) "A" else "B", minutes, days, sound.name, customId ?: "",
        if (vibrate) 1 else 0, snoozeMinutes, URLEncoder.encode(label, "UTF-8"), if (short) 1 else 0, volumePercent,
    ) + (if (snoozeRepeat != DEFAULT_REPEAT) listOf(skipDate?.toString() ?: "", snoozeRepeat) else listOfNotNull(skipDate?.toString()))).joinToString(",")

    companion object {
        /** At most this many alarms (each holds one of Android's alarms, and another while snoozed). */
        const val MAX = 20
        /**
         * 0.27: at most 24 hours before or after a prayer (the owner, 28 November 2026: "I don't know why you put a limit
         * for the hours, like 3 hours ... it should be able to go to like up to 24 hours"); until 0.26, 3 h 59 min.
         */
        const val MAX_MINUTES = 24 * 60
        /** 0.27: the quietest an alarm may be set to (as a prayer's alert). */
        const val MIN_VOLUME = 5
        const val MAX_LABEL = 40
        /** Snooze's intervals as Samsung lists them, 5, 10, 15 and 30 minutes (0: off); any other is its Custom. */
        val SNOOZE_CHOICES = listOf(0, 5, 10, 15, 30)
        /** (15 December 2026) Samsung's Custom interval: 1 to 60 minutes. */
        const val MAX_SNOOZE = 60
        /** (15 December 2026) Samsung's default snooze: 5 minutes, 3 times. */
        const val DEFAULT_SNOOZE = 5
        const val DEFAULT_REPEAT = 3
        /** Samsung's "Forever": snoozed as often as asked. */
        const val SNOOZE_FOREVER = 0
        /** Samsung's repeats: 3 times, 5 times, Forever. */
        val REPEAT_CHOICES = listOf(3, 5, SNOOZE_FOREVER)
        /**
         * (15 December 2026) The ring after the last snooze allowed shows no Snooze ([canSnooze]). Not confirmed from
         * Samsung's own pages: one switch, in case the owner's Galaxy does otherwise.
         */
        const val LAST_RING_HAS_NO_SNOOZE = true

        /** Null for an entry that cannot be read (it is dropped, not guessed at). */
        fun decode(text: String): PrayerAlarm? = runCatching {
            val f = text.split(',')
            PrayerAlarm(
                id = f[0].toInt().takeIf { it in 1..MAX } ?: return null,
                enabled = f[1] == "1",
                prayer = Prayer.entries.firstOrNull { it.name == f[2] } ?: return null,
                after = f[3] == "A",
                minutes = f[4].toInt(),
                days = f[5].toInt(),
                sound = AlarmSound.entries.firstOrNull { it.name == f[6] } ?: AlarmSound.PHONE_ALARM,
                customId = SoundIds.current(f[7].ifEmpty { null }),
                vibrate = f[8] == "1",
                snoozeMinutes = f[9].toInt(),
                label = f.getOrNull(10)?.let { URLDecoder.decode(it, "UTF-8") } ?: "",
                short = f.getOrNull(11) == "1",
                volumePercent = f.getOrNull(12)?.toIntOrNull() ?: 100,
                // (0.35; a date that cannot be read is no skip: the alarm rings.)
                skipDate = f.getOrNull(13)?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                // (15 December 2026; an alarm saved before it has Samsung's default, 3.)
                snoozeRepeat = f.getOrNull(14)?.toIntOrNull() ?: DEFAULT_REPEAT,
            ).normalized()
        }.getOrNull()
    }
}

/** Whether the sound names a file ([PrayerAlarm.customId]). */
val AlarmSound.hasId: Boolean get() = this == AlarmSound.CUSTOM || this == AlarmSound.LIBRARY

/** The next time [alarm] rings: [minutes][PrayerAlarm.minutes] from [prayer][PrayerAlarm.prayer] at [prayerAt] on [date]. */
data class PlannedAlarm(val alarm: PrayerAlarm, val date: LocalDate, val prayerAt: Instant, val at: Instant)

/**
 * When the alarms ring (0.17). Times come from [WatchConfig], as the Adhan's do, so an alarm always keeps its distance
 * from the prayer as the prayer moves through the year.
 */
object AlarmPlanner {
    /** An alarm more than this late (phone off, deep sleep) does not ring: it would wake someone for nothing. */
    val MAX_LATENESS: Duration = Duration.ofMinutes(10)

    /** The next ring of [alarm] strictly after [now] (whether or not it is on), or null when it has none in a week. */
    fun next(config: WatchConfig, alarm: PrayerAlarm, now: Instant): PlannedAlarm? {
        if (alarm.days == 0) return null
        // (From a day back: "30 minutes after Isha" can ring after midnight, on the day after Isha's. 0.27: an alarm up
        // to 24 hours away from its prayer: "24 h after Isha" rings on the day after, "24 h before Fajr" the day before,
        // so the prayers are looked for from two days back to two days past the week.)
        return nextIn(events(config, now), alarm, now)
    }

    /** The prayers an alarm may belong to, seen from [now]. */
    private fun events(config: WatchConfig, now: Instant) = config.events(now.minus(Duration.ofDays(1)), AlertPlanner.DAYS_AHEAD + 2)

    private fun nextIn(events: List<com.noor.prayer.TimedEvent>, alarm: PrayerAlarm, now: Instant): PlannedAlarm? {
        if (alarm.days == 0) return null
        // (0.35: the ring of the prayer date skipped is passed over, and with it the plan, the list, the header and
        // Android's next alarm all name the ring after it.)
        return events.asSequence()
            .filter { it.prayer == alarm.prayer && alarm.on(it.date.dayOfWeek) && !alarm.skips(it.date) }
            .map { PlannedAlarm(alarm, it.date, it.at, it.at.plus(alarm.offset)) }
            .firstOrNull { it.at.isAfter(now) }
    }

    /**
     * 0.35: the ring "Skip" would skip: the next one strictly after [now], as if nothing were skipped (so a second Skip
     * names the same ring, never the one after it). Skipping while an alarm rings, or in the minutes it may still ring
     * late, skips the next ring, not the one sounding.
     */
    fun skipTarget(config: WatchConfig, alarm: PrayerAlarm, now: Instant): PlannedAlarm? = next(config, alarm.copy(skipDate = null), now)

    /** The next ring of every alarm that is on, soonest first. */
    fun plan(config: WatchConfig, alerts: AlertSettings, now: Instant): List<PlannedAlarm> {
        val on = alerts.alarms.filter { it.enabled }
        if (on.isEmpty()) return emptyList()
        val events = events(config, now)
        return on.mapNotNull { nextIn(events, it, now) }.sortedBy { it.at }
    }

    /** The next ring of each of [alarms] (on or off), by id: the alarms' list, worked out over one set of prayer times. */
    fun nextOfEach(config: WatchConfig, alarms: List<PrayerAlarm>, now: Instant): Map<Int, PlannedAlarm> {
        if (alarms.isEmpty()) return emptyMap()
        val events = events(config, now)
        return alarms.mapNotNull { nextIn(events, it, now) }.associateBy { it.alarm.id }
    }

    /**
     * Re-checks an alarm as it fires: null when it was turned off, deleted or skipped for that day (0.35), its prayer moved (it is armed again at
     * the new time), or it is too late to be of use; otherwise when it is due.
     */
    fun onFire(config: WatchConfig, alerts: AlertSettings, id: Int, date: LocalDate, now: Instant): PlannedAlarm? {
        val alarm = alerts.alarms.firstOrNull { it.id == id && it.enabled } ?: return null
        if (!alarm.on(date.dayOfWeek) || alarm.skips(date)) return null
        val prayerAt = config.day(date).instant(alarm.prayer) ?: return null
        val at = prayerAt.plus(alarm.offset)
        val late = Duration.between(at, now)
        if (late < AlertPlanner.TOLERANCE.negated() || late > MAX_LATENESS) return null
        return PlannedAlarm(alarm, date, prayerAt, at)
    }

    /**
     * (0.36) An alarm said to be missed, not rung: one that is still on, not skipped and at the same time, but came more
     * than [MAX_LATENESS] after its time (the phone off or asleep, an inexact alarm, a restart), up to [MISSED_LIMIT].
     * Until 0.35 such an alarm vanished without a word: no ring, no note, nothing in the history, so its owner could not
     * tell it had been set at all. The prayers' late alarms have always said so ([FireDecision.Late]). Null when it rings
     * ([onFire]), when it is not this alarm's business any more (off, deleted, skipped, moved later), or when it is
     * older than [MISSED_LIMIT] (as the prayers': nothing at all).
     */
    fun missed(config: WatchConfig, alerts: AlertSettings, id: Int, date: LocalDate, now: Instant): PlannedAlarm? {
        val alarm = alerts.alarms.firstOrNull { it.id == id && it.enabled } ?: return null
        if (!alarm.on(date.dayOfWeek) || alarm.skips(date)) return null
        val prayerAt = config.day(date).instant(alarm.prayer) ?: return null
        val at = prayerAt.plus(alarm.offset)
        val late = Duration.between(at, now)
        if (late <= MAX_LATENESS || late > MISSED_LIMIT) return null
        return PlannedAlarm(alarm, date, prayerAt, at)
    }

    /** (0.36) An alarm later than this is not even said to be missed, as a prayer's ([AlertPlanner.LATE_LIMIT]). */
    val MISSED_LIMIT: Duration get() = AlertPlanner.LATE_LIMIT

    /**
     * (0.37) How long before each ring of an alarm that is on its notice comes by default ("Alarm at 5:30 AM", with Skip
     * today and Keep; the owner, 11 December 2026: "exactly 30 minutes before the alarm is scheduled to ring"). Since 15
     * December 2026 the user's choice, [AlertSettings.alarmNoticeMinutes] ([leadOf]), as Samsung's Clock has it.
     */
    val HEADS_UP: Duration = Duration.ofMinutes(AlertSettings.DEFAULT_ALARM_NOTICE.toLong())

    /** (15 December 2026) The notice's lead time set in [alerts] (none: the default, [HEADS_UP]). */
    fun leadOf(alerts: AlertSettings?): Duration =
        alerts?.alarmNoticeMinutes?.takeIf { it in AlertSettings.ALARM_NOTICE_CHOICES }?.let { Duration.ofMinutes(it.toLong()) } ?: HEADS_UP

    /**
     * (0.37) Closer than this to its ring, an alarm's notice is not posted at all: the alarm itself is about to sound,
     * and a "Skip today" that came a few seconds before it could not be read and acted on in time.
     */
    val HEADS_UP_LAST: Duration = Duration.ofMinutes(1)

    /** (0.37) What to do about the notice of the ring [ring], seen at [now]. */
    sealed interface HeadsUp {
        /** Arm it for [at] (the lead time before the ring). */
        data class At(val at: Instant) : HeadsUp
        /** Post it now: the alarm was made, turned on or moved with less than the lead time to go (or the clock moved on). */
        data object Now : HeadsUp
        /** None: the ring is [HEADS_UP_LAST] away or less, or already due. */
        data object None : HeadsUp
    }

    fun headsUp(ring: PlannedAlarm, now: Instant, lead: Duration = HEADS_UP): HeadsUp {
        val left = Duration.between(now, ring.at)
        return when {
            left <= HEADS_UP_LAST -> HeadsUp.None
            left <= lead -> HeadsUp.Now
            else -> HeadsUp.At(ring.at.minus(lead))
        }
    }

    /**
     * (0.37) The ring of the alarm [id] of the prayer date [date] as it is now, skipped or not ([PrayerAlarm.skips] is the
     * caller's to ask): null when the alarm is off or deleted, or does not ring on that day. What a notice's Skip today
     * and Undo check before they act: the ring they name must still be the alarm's ring at the time they say.
     */
    fun ringOf(config: WatchConfig, alerts: AlertSettings, id: Int, date: LocalDate): PlannedAlarm? {
        val alarm = alerts.alarms.firstOrNull { it.id == id && it.enabled } ?: return null
        if (!alarm.on(date.dayOfWeek)) return null
        val prayerAt = config.day(date).instant(alarm.prayer) ?: return null
        return PlannedAlarm(alarm, date, prayerAt, prayerAt.plus(alarm.offset))
    }
}
