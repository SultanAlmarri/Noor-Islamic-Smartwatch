package com.noor.prayer.alerts

import com.noor.prayer.Prayer
import java.time.LocalDate

/** What happens at a prayer time. */
enum class AlertMode {
    /** The whole Adhan recording. */
    ADHAN,
    /** The opening of the Adhan (the first takbir phrases), about 15–30 seconds. */
    ADHAN_SHORT,
    /** One of Noor's own alert sounds (ticks, chime, bell, birds…). */
    SOUND,
    /** A sound file the user imported. */
    CUSTOM,
    /** A standard notification with the system's notification sound; follows Do Not Disturb like any notification. */
    NOTIFICATION,
    /** A notification on the lock screen and in the shade, with no sound and no vibration. */
    SILENT;

    val playsAudio: Boolean get() = this == ADHAN || this == ADHAN_SHORT || this == SOUND || this == CUSTOM
}

/** Which device alerts. The other device stays quiet, so the user never gets the same alert twice. */
enum class AlertDevice {
    PHONE, WATCH, BOTH;

    fun includes(d: AlertDevice): Boolean = this == BOTH || this == d
}

data class PrayerAlert(
    val enabled: Boolean,
    val mode: AlertMode,
    /** Library id ("adhan.makkah_2013", "alt.soft_chime") or custom id ("custom.<uuid>"); null = the default for [mode]. */
    val soundId: String? = null,
    /** Percent of the device's alarm volume. */
    val volumePercent: Int = 80,
    val vibrate: Boolean = true,
    /** Stop after this many seconds (with a short fade). 0 = play to the end. */
    val maxSeconds: Int = 0,
    /**
     * 0.16: the days of the week it alerts on, one bit a day, Monday the lowest ([ALL_DAYS] = every day). Off on a day
     * means no alert and no reminders for that prayer that day.
     */
    val days: Int = ALL_DAYS,
    /** 0.16: minutes before the prayer for a reminder notification ("Asr in 15 minutes"), 0 = none. One of [BEFORE_CHOICES]. */
    val beforeMinutes: Int = 0,
    /** 0.16: minutes after the prayer for a reminder ("Asr began 20 minutes ago": the iqamah), 0 = none. One of [AFTER_CHOICES]. */
    val afterMinutes: Int = 0,
    /**
     * 0.26: seconds over which the sound rises from quiet to [volumePercent] ("Start softly"), 0 = at full volume from
     * the first second, the default (the owner, 27 November 2026: "by default it should be at the normal volume from
     * the beginning ... make it an option"). Each prayer its own; until 0.25 one setting served every prayer
     * ([AlertSettings.gradualSeconds]).
     */
    val gradualSeconds: Int = 0,
    /**
     * 0.27: with [AlertMode.SOUND], the alert sound's short version (the owner, 28 November 2026: "like for the adhan,
     * it has whole adhan and opening only ... you could have the entire alert or you could have like a short alert").
     * A sound without a short version plays whole. (The Adhan's opening is its own mode, [AlertMode.ADHAN_SHORT].)
     */
    val shortSound: Boolean = false,
    /**
     * 0.27: while the prayer is set to a notification or a silent notice, the sound it played before ([AlertMode.ADHAN],
     * [AlertMode.ADHAN_SHORT], [AlertMode.SOUND] or [AlertMode.CUSTOM]), so that the home screen's bell, going round
     * Sound, Notification and Silent, brings back the very sound that was chosen ([AlertSettings.bellNext]). Null: none.
     */
    val soundMode: AlertMode? = null,
) {
    /** Whether it alerts on [day]. */
    fun on(day: java.time.DayOfWeek): Boolean = days and (1 shl (day.value - 1)) != 0
    fun normalized(p: Prayer): PrayerAlert {
        // Sunrise is not a prayer: the Adhan is never called for it.
        fun sunrise(m: AlertMode) = if (p == Prayer.SHURUQ && (m == AlertMode.ADHAN || m == AlertMode.ADHAN_SHORT)) AlertMode.SOUND else m
        val m = sunrise(mode)
        val back = soundMode?.takeIf { it.playsAudio && !m.playsAudio }?.let(::sunrise)
        return copy(mode = m, volumePercent = volumePercent.coerceIn(5, 100), maxSeconds = maxSeconds.coerceIn(0, MAX_STOP_SECONDS),
            soundId = soundId?.takeIf { SoundIds.isValid(it) }, days = days.coerceIn(0, ALL_DAYS),
            beforeMinutes = beforeMinutes.takeIf { it in BEFORE_CHOICES } ?: 0, afterMinutes = afterMinutes.takeIf { it in AFTER_CHOICES } ?: 0,
            gradualSeconds = gradualSeconds.coerceIn(0, MAX_GRADUAL),
            // (Kept while the bell has it on a notification, for the sound it brings back.)
            shortSound = shortSound && (m == AlertMode.SOUND || back == AlertMode.SOUND),
            soundMode = back)
    }

    companion object {
        /** Every day of the week. */
        const val ALL_DAYS = 0b1111111
        /** The lead times offered before a prayer, in minutes (0 = off). */
        val BEFORE_CHOICES = listOf(0, 5, 10, 15, 20, 30)
        /** The times offered after a prayer (the iqamah), in minutes (0 = off). */
        val AFTER_CHOICES = listOf(0, 5, 10, 15, 20, 25, 30)
        /** 0.26: the rise "Start softly" turns on ("Rises to full volume over 10 seconds"). */
        const val SOFT_START_SECONDS = 10
        /** The longest rise a stored setting may ask for. */
        const val MAX_GRADUAL = 60
        /** 0.27: the longest "Stop after" (a preset, or minutes and seconds set by hand): ten minutes. */
        const val MAX_STOP_SECONDS = 600
    }
}

/**
 * 0.27: what the home screen's bell says a prayer will do, and what one touch turns it to (the owner, 28 November 2026:
 * "this should be like a 3-way cycle ... turn on the sound or press it again for the notification and press it again
 * for silent"): [SOUND] (the Adhan, or the sound chosen for it), [NOTIFICATION] (a notification with the phone's sound),
 * [SILENT] (a notice without a sound), and round again. [OFF]: the prayer's alert is switched off (on its page); one
 * touch turns it on as it was set.
 */
enum class Bell { SOUND, NOTIFICATION, SILENT, OFF }

/**
 * The user's Adhan and notification choices. Shared by phone and watch (the phone sends them inside the watch config),
 * so both devices plan exactly the same alerts.
 */
data class AlertSettings(
    /** Master switch. Off until the user turns alerts on (and grants the notification permission). */
    val enabled: Boolean = false,
    val device: AlertDevice = AlertDevice.PHONE,
    val perPrayer: Map<Prayer, PrayerAlert> = DEFAULTS,
    /**
     * Seconds to rise from quiet to the chosen volume. 0 = start at full volume: the default since 0.24.1 (the owner:
     * "I don't want the Adhan sound to get progressively louder, I want it at its normal volume from the beginning").
     * 0.26: the prayers' alerts follow each prayer's own [PrayerAlert.gradualSeconds]; this one setting is kept for the
     * alarms, and for watches up to 0.25, which read only it. Settings written before 0.26 (without "pgrad") give it to
     * every prayer when read ([decode]).
     */
    val gradualSeconds: Int = 0,
    /**
     * False (the default): the Adhan plays like an alarm clock. The phone being on vibrate or silent does not stop it;
     * under Do Not Disturb the system's own rule for alarms decides. True: while the device is on vibrate, silent or in
     * Do Not Disturb, the alert becomes a silent notification instead.
     */
    val quietWhenSilent: Boolean = false,
    /** Favourite Adhan recordings (library ids), in the order chosen. "Random from favourites" rotates through them. */
    val favourites: List<String> = emptyList(),
    /**
     * 0.9.9: minutes before each prayer for a reminder notification ("Asr in 15 minutes"), 0 = none. One of
     * [REMINDER_CHOICES]. A reminder comes for every prayer that alerts on the device, on that device only.
     */
    val reminderMinutes: Int = 0,
    /**
     * 0.17: alarms a number of minutes before or after a prayer ("25 minutes before Fajr"), each with its own switch.
     * They ring on the phone, whether or not the Adhan is on. Ordered as the user added them.
     */
    val alarms: List<PrayerAlarm> = emptyList(),
    /**
     * (15 December 2026) How many minutes before each alarm rings its "Upcoming alarm" notice comes, for every alarm: one
     * of [ALARM_NOTICE_CHOICES], 30 by default (Samsung's Clock has it in its settings, "Upcoming alarm notification";
     * Galaxy owners report 30 minutes, which the owner's own phone shows). Settings written before have 30.
     */
    val alarmNoticeMinutes: Int = DEFAULT_ALARM_NOTICE,
    /**
     * (26 December 2026) The prayers that were on while every alert was off, kept since one prayer alone was turned on from there
     * ([onlyOne]): that prayer switched off again, everything is off as it was, and the master switch brings all of them
     * back ([changed]). It says nothing about what sounds: the prayers' own switches do, here, in every older version and on
     * the watch.
     */
    val kept: Set<Prayer> = emptySet(),
) {
    /** [a] added (with the first free id when its id is 0) or put in place of the alarm with its id. */
    fun withAlarm(a: PrayerAlarm): AlertSettings {
        val id = if (a.id in 1..PrayerAlarm.MAX) a.id else nextAlarmId() ?: return this
        val x = a.copy(id = id, label = a.label.trim()).normalized()
        return copy(alarms = if (alarms.any { it.id == id }) alarms.map { if (it.id == id) x else it } else alarms + x)
    }

    fun withoutAlarm(id: Int): AlertSettings = copy(alarms = alarms.filterNot { it.id == id })

    /** (26 December 2026) The alarms with these numbers deleted, all of them at once. */
    fun withoutAlarms(ids: Set<Int>): AlertSettings = copy(alarms = alarms.filterNot { it.id in ids })

    /**
     * (26 December 2026) Undo of a deletion: of [before], the alarms as they stood then, those that are gone come back exactly
     * as they were and where they stood. What was changed or added since stays as it is; an alarm whose number a new one has
     * taken meanwhile gets another, or, with [PrayerAlarm.MAX] alarms there, does not come back.
     */
    fun withAlarmsBack(gone: List<PrayerAlarm>, before: List<Int>): AlertSettings {
        val back = gone.filter { g -> alarms.none { it.id == g.id } }
        val old = (alarms.filter { it.id in before } + back).sortedBy { before.indexOf(it.id) }
        var s = copy(alarms = (old + alarms.filterNot { it.id in before }).take(PrayerAlarm.MAX))
        for (g in gone) if (g !in s.alarms && g !in back) s.nextAlarmId()?.let { id -> s = s.copy(alarms = s.alarms + g.copy(id = id)) }
        return s
    }

    /**
     * 0.35: the alarm [id]'s ring of the prayer date [date] skipped ("Off for today"), or ([date] null) nothing skipped
     * any more (Undo). Skips gone by ([today], the place's date) are cleared from every alarm at the same time.
     */
    fun withSkip(id: Int, date: LocalDate?, today: LocalDate): AlertSettings =
        copy(alarms = alarms.map { a -> if (a.id == id) a.copy(skipDate = date) else a.withoutStaleSkip(today) })

    /** The id a new alarm gets, or null when there are [PrayerAlarm.MAX] already. */
    fun nextAlarmId(): Int? = (1..PrayerAlarm.MAX).firstOrNull { id -> alarms.none { it.id == id } }

    /**
     * 0.17: the reminders before and after each prayer (0.9.9 and 0.16) become alarms that post a notification, as
     * they did, so nothing the user set is lost and everything of the kind is in one place: the alarms. Their
     * fields are cleared. Settings without any reminder come back unchanged.
     */
    fun remindersAsAlarms(): AlertSettings {
        // (Alarms ring on the phone only: while the alerts are on the watch alone, its reminders stay as they are, for
        // the watch; they become alarms once the phone alerts.)
        if (device == AlertDevice.WATCH) return this
        if (reminderMinutes <= 0 && Prayer.entries.none { alert(it).beforeMinutes > 0 || alert(it).afterMinutes > 0 }) return this
        var s = this
        for (after in listOf(false, true)) for (p in Prayer.entries) {
            val a = alert(p)
            val m = if (after) a.afterMinutes else beforeOf(p)
            // (A prayer whose alert is off never reminded: it gets no alarm.)
            if (m <= 0 || !a.enabled) continue
            s = s.withAlarm(PrayerAlarm(0, p, m, after, enabled = enabled, days = a.days, sound = AlarmSound.NOTIFICATION,
                vibrate = false, snoozeMinutes = 0))
        }
        return Prayer.entries.fold(s.copy(reminderMinutes = 0)) { x, p -> x.with(p, x.alert(p).copy(beforeMinutes = 0, afterMinutes = 0)) }
    }

    fun alert(p: Prayer): PrayerAlert = (perPrayer[p] ?: DEFAULTS.getValue(p)).normalized(p)

    /** True when [p] should produce any alert on [onDevice]. */
    fun alertsOn(p: Prayer, onDevice: AlertDevice): Boolean = enabled && device.includes(onDevice) && alert(p).enabled

    /**
     * The minutes before [p] for its reminder (0.16): its own, or else the one lead set for every prayer before 0.16.
     */
    fun beforeOf(p: Prayer): Int = alert(p).beforeMinutes.takeIf { it > 0 } ?: reminderMinutes

    /** [p]'s reminder lead set to [minutes] (0 = none); the old single lead, if any, becomes each prayer's own first. */
    fun withBefore(p: Prayer, minutes: Int): AlertSettings = materialized().let { s -> s.with(p, s.alert(p).copy(beforeMinutes = minutes)) }

    /** The same reminder lead for every prayer at once (0.16: "for all prayers"). */
    fun withBeforeForAll(minutes: Int): AlertSettings = Prayer.entries.fold(copy(reminderMinutes = 0)) { s, p -> s.with(p, s.alert(p).copy(beforeMinutes = minutes)) }

    private fun materialized(): AlertSettings = if (reminderMinutes <= 0) this
        else Prayer.entries.fold(copy(reminderMinutes = 0)) { s, p -> s.with(p, s.alert(p).copy(beforeMinutes = beforeOf(p))) }

    /** True when [p] should alert on [onDevice] on [date] (its days of the week, 0.16). */
    fun alertsOn(p: Prayer, onDevice: AlertDevice, date: java.time.LocalDate): Boolean = alertsOn(p, onDevice) && alert(p).on(date.dayOfWeek)

    fun with(p: Prayer, a: PrayerAlert) = copy(perPrayer = perPrayer + (p to a.normalized(p)))

    /** [change] made to every prayer's alert ([only]: to those prayers alone). */
    fun withEach(only: Collection<Prayer> = Prayer.entries, change: (Prayer, PrayerAlert) -> PrayerAlert): AlertSettings =
        only.fold(this) { s, p -> s.with(p, change(p, s.alert(p))) }

    /**
     * 0.26: every alert at its full volume from the first second, the prayers' and the alarms' (the owner, 27 November
     * 2026: "why is it that the Adhan is still starting up gradually? I want it to be on its normal volume from the
     * beginning"). Run once on each phone when 0.26 first starts; afterwards "Start softly" is each prayer's choice.
     */
    fun fullVolumeFromStart(): AlertSettings = copy(gradualSeconds = 0).withEach { _, a -> a.copy(gradualSeconds = 0) }

    /**
     * The alerts, all of them off, turned on from [p]'s own switch or bell (0.15): that prayer alone alerts, as it was set.
     * (26 December 2026) Which of the prayers were on is [kept].
     */
    fun onlyOne(p: Prayer): AlertSettings =
        withEach { q, a -> a.copy(enabled = q == p) }.copy(enabled = true, kept = if (enabled) kept else Prayer.entries.filter { alert(it).enabled }.toSet())

    /**
     * (26 December 2026) [p]'s alert as the user set it to [a]. The one prayer turned on while all were off ([onlyOne]), switched off
     * again: all are off, and each has its own switch back as it was, so nothing was lost by that touch. Another prayer
     * turned on as well: the user is choosing prayer by prayer, and nothing is [kept] any more.
     */
    fun changed(p: Prayer, a: PrayerAlert): AlertSettings {
        val s = with(p, a)
        return when {
            !enabled || kept.isEmpty() -> s
            Prayer.entries.none { s.alert(it).enabled } -> s.withEach { q, x -> x.copy(enabled = q in kept) }.copy(enabled = false, kept = emptySet())
            s.alert(p).enabled && !alert(p).enabled -> s.copy(kept = emptySet())
            else -> s
        }
    }

    /** 0.27: what [p]'s bell on the home screen shows ([Bell]). */
    fun bell(p: Prayer): Bell {
        val a = alert(p)
        return when {
            !a.enabled -> Bell.OFF
            a.mode.playsAudio -> Bell.SOUND
            a.mode == AlertMode.NOTIFICATION -> Bell.NOTIFICATION
            else -> Bell.SILENT
        }
    }

    /**
     * 0.27: [p] after one touch of its bell: Sound → Notification → Silent → Sound. Its sound is remembered while it is a
     * notification ([PrayerAlert.soundMode]) and comes back as it was (the whole Adhan or its opening, an alert sound
     * full or short, the user's recording); a prayer that never had one gets the Adhan of the prayer (sunrise: the alert
     * sound). A prayer switched off is switched on, as it was set; with every alert off, the alerts are turned on for
     * this prayer alone (as its switch does). Nothing else changes: volume, days, the other prayers.
     */
    fun bellNext(p: Prayer): AlertSettings {
        if (!enabled) return onlyOne(p)
        val a = alert(p)
        return when (bell(p)) {
            Bell.OFF -> changed(p, a.copy(enabled = true))
            Bell.SOUND -> with(p, a.copy(mode = AlertMode.NOTIFICATION, soundMode = a.mode))
            Bell.NOTIFICATION -> with(p, a.copy(mode = AlertMode.SILENT))
            Bell.SILENT -> with(p, a.soundBack(p))
        }
    }

    /** [this] playing again the sound it remembers (or, never having had one, the prayer's Adhan; sunrise's alert sound). */
    private fun PrayerAlert.soundBack(p: Prayer): PrayerAlert {
        val id = soundId
        val adhan = if (p == Prayer.FAJR) SoundIds.DEFAULT_FAJR_ADHAN else SoundIds.DEFAULT_ADHAN
        val effect = id != null && (id.startsWith("fx.") || id == SoundIds.RANDOM_SOUND)
        val back = soundMode ?: when {
            SoundIds.isCustom(id) -> AlertMode.CUSTOM
            effect || p == Prayer.SHURUQ -> AlertMode.SOUND
            else -> AlertMode.ADHAN
        }
        // (A sound that is not of the kind that comes back gives way to the default of that kind.)
        return when (back) {
            AlertMode.SOUND -> copy(mode = back, soundId = if (effect) id else SoundIds.DEFAULT_SOUND, soundMode = null)
            AlertMode.CUSTOM -> if (SoundIds.isCustom(id)) copy(mode = back, soundMode = null) else copy(mode = AlertMode.ADHAN, soundId = adhan, soundMode = null)
            else -> copy(mode = back, soundId = id?.takeIf { it.startsWith("adhan.") || it == SoundIds.RANDOM } ?: adhan, soundMode = null)
        }
    }

    /** Compact single-line form, used in DataStore and inside the watch config. */
    fun encode(): String = buildList {
        add("v=$VERSION"); add("on=${if (enabled) 1 else 0}"); add("dev=${device.name}")
        // "dnd" is the 0.5–0.8 field ("play in Do Not Disturb"), still written so watches on those versions behave the same.
        // (0.26: "pgrad=1" says that each prayer's rise is in its own line, none written meaning none; without it, as
        // written before 0.26, "grad" is every prayer's.)
        add("grad=$gradualSeconds"); add("pgrad=1"); add("dnd=${if (quietWhenSilent) 0 else 1}"); add("quiet=${if (quietWhenSilent) 1 else 0}")
        if (favourites.isNotEmpty()) add("fav=" + favourites.joinToString(","))
        // Written only when set, so settings without a reminder encode exactly as before (watches up to 0.9.8 ignore it).
        // 0.16: reminders are per prayer; when only those are set, "pre" carries the lead they share, for watches up to
        // 0.9.12 (none if they differ).
        val shared = if (reminderMinutes > 0) reminderMinutes
            else Prayer.entries.filter { alert(it).enabled }.map { alert(it).beforeMinutes }.distinct().singleOrNull() ?: 0
        if (shared > 0) add("pre=$shared")
        Prayer.entries.forEach { p ->
            val a = alert(p)
            // (Days and the reminders before and after are new fields at the end: older readers stop before them. 0.26:
            // then the prayer's own rise; 0.27: an alert sound's short version, and the sound the bell brings back. Each
            // is written only when it, or one after it, is set: a prayer with none of them keeps its six-field line.)
            val tail = listOf(a.days.toString(), a.beforeMinutes.toString(), a.afterMinutes.toString(), a.gradualSeconds.toString(),
                if (a.shortSound) "1" else "0", a.soundMode?.name ?: "")
            val unset = listOf(PrayerAlert.ALL_DAYS.toString(), "0", "0", "0", "0", "")
            val last = tail.indices.lastOrNull { tail[it] != unset[it] }
            // (Days, before and after go together, as 0.16 wrote them.)
            val extra = if (last == null) "" else tail.take(maxOf(last + 1, 3)).joinToString("") { ",$it" }
            add("${p.name}=${if (a.enabled) 1 else 0},${a.mode.name},${a.soundId ?: ""},${a.volumePercent},${if (a.vibrate) 1 else 0},${a.maxSeconds}$extra")
        }
        // 0.17: a new field, written only when there are alarms (older readers ignore it).
        if (alarms.isNotEmpty()) add("alarms=" + alarms.joinToString("|") { it.encode() })
        // (15 December 2026) Written only when not the default, so settings that keep it encode exactly as before.
        if (alarmNoticeMinutes != DEFAULT_ALARM_NOTICE) add("anotice=$alarmNoticeMinutes")
        // (26 December 2026) A new field, written only when set. (Older readers ignore it: they read the prayers' own switches, off.)
        if (kept.isNotEmpty()) add("kept=" + kept.sorted().joinToString(",") { it.name })
    }.joinToString(";")

    companion object {
        const val VERSION = 1

        /** The reminder lead times offered, in minutes (0 = off). Short enough to end before the next prayer anywhere. */
        val REMINDER_CHOICES = listOf(0, 5, 10, 15, 20, 30)

        /** (15 December 2026) The choices of [alarmNoticeMinutes], in minutes, and the default. */
        val ALARM_NOTICE_CHOICES = listOf(5, 10, 15, 30)
        const val DEFAULT_ALARM_NOTICE = 30

        val DEFAULTS: Map<Prayer, PrayerAlert> = Prayer.entries.associateWith { p ->
            when (p) {
                Prayer.FAJR -> PrayerAlert(true, AlertMode.ADHAN, SoundIds.DEFAULT_FAJR_ADHAN)
                Prayer.SHURUQ -> PrayerAlert(false, AlertMode.NOTIFICATION, null, vibrate = false)
                else -> PrayerAlert(true, AlertMode.ADHAN, SoundIds.DEFAULT_ADHAN)
            }
        }

        /** Unknown or damaged fields fall back to defaults field by field; never throws. */
        fun decode(text: String?): AlertSettings {
            if (text.isNullOrBlank()) return AlertSettings()
            val m = text.split(';').mapNotNull { f -> f.indexOf('=').takeIf { it > 0 }?.let { f.substring(0, it) to f.substring(it + 1) } }.toMap()
            // (Before 0.16 one reminder lead served every prayer: it becomes each prayer's own.)
            val pre = m["pre"]?.toIntOrNull()?.takeIf { it in REMINDER_CHOICES } ?: 0
            val grad = (m["grad"]?.toIntOrNull() ?: 0).coerceIn(0, 60)
            // (Before 0.26 one rise served every prayer: it becomes each prayer's own.)
            val perPrayerGrad = m["pgrad"] == "1"
            val per = Prayer.entries.associateWith { p ->
                val d = DEFAULTS.getValue(p)
                val f = m[p.name]?.split(',') ?: return@associateWith (if (perPrayerGrad) d else d.copy(gradualSeconds = grad)).normalized(p)
                PrayerAlert(
                    enabled = f.getOrNull(0)?.let { it == "1" } ?: d.enabled,
                    mode = f.getOrNull(1)?.let { n -> AlertMode.entries.firstOrNull { it.name == n } } ?: d.mode,
                    soundId = SoundIds.current(f.getOrNull(2)?.takeIf { it.isNotEmpty() }),
                    volumePercent = f.getOrNull(3)?.toIntOrNull() ?: d.volumePercent,
                    vibrate = f.getOrNull(4)?.let { it == "1" } ?: d.vibrate,
                    maxSeconds = f.getOrNull(5)?.toIntOrNull() ?: d.maxSeconds,
                    days = f.getOrNull(6)?.toIntOrNull() ?: PrayerAlert.ALL_DAYS,
                    beforeMinutes = f.getOrNull(7)?.toIntOrNull() ?: 0,
                    afterMinutes = f.getOrNull(8)?.toIntOrNull() ?: 0,
                    gradualSeconds = if (perPrayerGrad) f.getOrNull(9)?.toIntOrNull() ?: 0 else grad,
                    shortSound = f.getOrNull(10) == "1",
                    soundMode = f.getOrNull(11)?.let { n -> AlertMode.entries.firstOrNull { it.name == n } },
                ).normalized(p)
            }
            return AlertSettings(
                enabled = m["on"] == "1",
                device = m["dev"]?.let { n -> AlertDevice.entries.firstOrNull { it.name == n } } ?: AlertDevice.PHONE,
                perPrayer = per,
                gradualSeconds = grad,
                // Versions before 0.9 had only "dnd", off by default, which silenced the Adhan on vibrate: that default was
                // the main reason Adhans did not sound, so it is not carried over. Only an explicit "quiet" choice is kept.
                quietWhenSilent = m["quiet"] == "1",
                favourites = m["fav"]?.split(',')?.filter { SoundIds.isValid(it) && !SoundIds.isCustom(it) }?.map { SoundIds.current(it)!! }?.distinct().orEmpty(),
                // ("pre" alone, as before 0.16: the lead for every prayer. Written beside per-prayer leads only for old
                // watches: then the prayers' own leads are what counts.)
                reminderMinutes = if (Prayer.entries.any { (m[it.name]?.split(',')?.size ?: 0) > 6 }) 0 else pre,
                alarms = m["alarms"]?.split('|')?.mapNotNull { PrayerAlarm.decode(it) }?.distinctBy { it.id }?.take(PrayerAlarm.MAX).orEmpty(),
                alarmNoticeMinutes = m["anotice"]?.toIntOrNull()?.takeIf { it in ALARM_NOTICE_CHOICES } ?: DEFAULT_ALARM_NOTICE,
                kept = m["kept"]?.split(',')?.mapNotNull { n -> Prayer.entries.firstOrNull { it.name == n } }?.toSet().orEmpty(),
            )
        }
    }
}

/** Ids of the bundled sounds the defaults refer to, and the id format shared with custom sounds. */
object SoundIds {
    // 0.18: the library is the owner's voices (Makkah, Madinah, Egypt, Dubai; Al-Quds is the user's own until a licensed
    // recording exists) and five sound effects; 0.26: short alert sounds replaced them; 0.27: five alert sounds with a
    // full and a short version each (two birds, two bells, a digital alarm) replaced those.
    const val DEFAULT_ADHAN = "adhan.makkah"
    /**
     * The default for Fajr: a Fajr Adhan, with "As-salatu khayrun min an-nawm": since 0.27 the default voice's own
     * (Makkah's, one of the owner's purchased recordings; until 0.26 Makkah had none and Dubai's was the default).
     */
    const val DEFAULT_FAJR_ADHAN = "adhan.makkah_fajr"
    /** 0.27: the house sparrow, the owner's "chirp chirp" bird. */
    const val DEFAULT_SOUND = "fx.sparrow"
    const val CUSTOM_PREFIX = "custom."
    /** Not a recording: "a different favourite each time" (see [RandomAdhan]). */
    const val RANDOM = "random.favourites"
    /**
     * 0.27: not a recording: a different one of the library's alert sounds each time (the owner, 28 November 2026: "why
     * don't I have a random feature for the alert sounds as well?"). [RandomAdhan.pickSound] chooses.
     */
    const val RANDOM_SOUND = "random.sounds"

    /** Whether [id] stands for a choice made at random ([RANDOM], [RANDOM_SOUND]), not for a recording. */
    fun isRandom(id: String?): Boolean = id == RANDOM || id == RANDOM_SOUND

    private val pattern = Regex("^[a-z0-9_]+\\.[a-z0-9_-]{1,64}$")
    fun isValid(id: String): Boolean = pattern.matches(id)
    fun isCustom(id: String?): Boolean = id != null && id.startsWith(CUSTOM_PREFIX)

    /**
     * Alert sounds replaced at the owner's word: 0.26 replaced the five sound effects of 0.18 (recordings of nature),
     * and 0.27 replaced 0.26's five short sounds with five that each have a full and a short version. A choice stored
     * with an old id (a prayer's alert, an alarm, a favourite; on the phone or the watch) plays the sound that took its
     * place, in one step: every old id maps straight to a sound of today's library, never to another old id.
     * `tools/sounds/build_library.py` names the same pairs ("replaces").
     */
    val RENAMED: Map<String, String> = mapOf(
        // 0.26's sounds
        "fx.chickadee" to "fx.sparrow",
        "fx.pip_pip" to "fx.wren",
        "fx.solitaire" to "fx.chime",
        "fx.beeps" to "fx.handbell",
        "fx.alarm_clock" to "fx.digital_alarm",
        // 0.18's sounds (0.26 mapped them to the sounds above; they now go straight to those sounds' replacements)
        "fx.birds" to "fx.sparrow",
        "fx.rooster" to "fx.wren",
        "fx.waves" to "fx.chime",
        "fx.rain" to "fx.handbell",
        "fx.stream" to "fx.digital_alarm",
    )

    /** [id] as the library knows it today: an id of a replaced sound becomes its replacement's; any other is kept. */
    fun current(id: String?): String? = id?.let { RENAMED[it] ?: it }
}

/**
 * "Random from favourites" (0.9.5): which favourite Adhan plays for a prayer on a date. Deterministic, so the phone and
 * the watch (and the alarm and the notification) always agree without talking to each other, and fair: every eligible
 * favourite plays once before any plays again, and a round never starts with the one that ended the previous round.
 *
 * Fajr has its own rotation over the favourites recorded for Fajr (with "As-salatu khayrun min an-nawm"), or over the
 * others when none of the favourites is a Fajr recording; the other four prayers rotate through the favourites that are
 * not Fajr recordings (a Fajr Adhan is never played at another prayer).
 */
object RandomAdhan {
    fun pick(favourites: List<String>, prayer: com.noor.prayer.Prayer, date: java.time.LocalDate, isFajrRecording: (String) -> Boolean): String? {
        val fajr = favourites.filter(isFajrRecording)
        val general = favourites.filterNot(isFajrRecording)
        val (pool, n) = when (prayer) {
            com.noor.prayer.Prayer.FAJR -> (fajr.ifEmpty { general }) to date.toEpochDay()
            com.noor.prayer.Prayer.SHURUQ -> return null
            else -> general to date.toEpochDay() * 4 + listOf(com.noor.prayer.Prayer.DHUHR, com.noor.prayer.Prayer.ASR,
                com.noor.prayer.Prayer.MAGHRIB, com.noor.prayer.Prayer.ISHA).indexOf(prayer)
        }
        return rotation(pool, n)
    }

    /**
     * 0.27: the alert sound "Random" plays: one of [sounds] (the library's alert sounds) for [prayer] on [date], the
     * same answer on the phone and the watch. The prayers of the days, one after another, go through every sound once
     * before any plays again. With no prayer, for an alarm ([slot]: its id): its days, one after another, do so.
     */
    fun pickSound(sounds: List<String>, prayer: com.noor.prayer.Prayer?, date: java.time.LocalDate, slot: Int = 0): String? =
        rotation(sounds, if (prayer != null) date.toEpochDay() * 6 + prayer.ordinal else date.toEpochDay() + 1000L * slot)

    /** The [n]th pick of a fair rotation through [pool] (every one once a round, never the same twice in a row). */
    fun rotation(pool: List<String>, n: Long): String? {
        if (pool.isEmpty()) return null
        val k = pool.distinct().size.toLong()
        val round = Math.floorDiv(n, k)
        val pos = Math.floorMod(n, k).toInt()
        return order(pool, round)[pos]
    }

    /** The shuffled order of one round; it never begins with the previous round's last pick. */
    private fun order(pool: List<String>, round: Long): List<String> {
        val sorted = pool.distinct().sorted()
        fun shuffled(r: Long) = sorted.shuffled(java.util.Random(r * 0x9E3779B97F4A7C15uL.toLong() + 17))
        val cur = shuffled(round).toMutableList()
        if (cur.size > 1 && cur.first() == shuffled(round - 1).last()) { val t = cur[0]; cur[0] = cur[1]; cur[1] = t }
        return cur
    }
}

