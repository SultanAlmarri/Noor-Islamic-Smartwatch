package com.noor.prayer.face

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.qibla.Qibla
import com.noor.prayer.astro.Moon
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn
import com.noor.prayer.geo.startIn
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import com.noor.prayer.text.ArabicWords
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Everything a Minhad Studio face shows, already written in the design's language and digits. Built from the same
 * [WatchConfig] and engine as the rest of the app (so the face agrees with it to the minute), once a minute and when
 * something changes; the renderer only reads it, so drawing a frame allocates nothing.
 */
data class FaceData(
    val text: FaceText,
    /** "10:09" (12- or 24-hour as chosen) and, for each minute of the hour, nothing else: hours and minutes come from the frame. */
    val time: String,
    /** "ص"/"م" or "AM"/"PM" with a 12-hour clock, else null. */
    val ampm: String?,
    val date: String,
    val weekday: String,
    val hijri: String,
    val next: Next?,
    val prayers: List<Line>,
    val sun: Sun?,
    val qibla: String?,
    val qiblaDeg: Float?,
    val battery: String?,
    val batteryLevel: Float?,
    val appName: String,
    /** Shown where prayer information would be when the watch has no place yet. */
    val setupHint: String,
    /** When the snapshot must be rebuilt at the latest (the next minute, or the next prayer if sooner). */
    val validUntil: Instant,
    /** 0.32: the heart rate ("72", or "--" while it is not known) and its unit ("bpm", "ن/د"). */
    val heartRate: String = "--",
    val heartUnit: String = "bpm",
    /** 0.32: today's steps ("6,480", or "--") and their unit. */
    val steps: String = "--",
    val stepsUnit: String = "steps",
    /** 0.32: the heart rate and steps are the phone preview's sample numbers, not the wearer's. */
    val healthSample: Boolean = false,
    /** 0.35: the Moon, when the design shows it (worked out only then). */
    val moon: Lunar? = null,
    /**
     * 0.37: the next three times from now on, over midnight ([prayers] is today's day alone): tomorrow's own times after
     * the day's last, and Dhuhr named for the day it is on. Empty when the design shows no times.
     */
    val coming: List<Line> = emptyList(),
    /**
     * 0.38: from the day's last time on ([prayers] are all past then) the next day's times, until midnight, and the word that
     * says so ([tomorrowWord]); else empty and null. The day's whole list on a face shows these instead of [prayers].
     */
    val tomorrow: List<Line> = emptyList(),
    val tomorrowWord: String? = null,
) {
    /**
     * 0.35: the Moon as it is seen from the place now: [lit] the lit fraction of its disc (0 new .. 1 full), [limbDeg] the
     * direction of its bright side from straight up, counter-clockwise as one looks at it (as [com.noor.prayer.astro.MoonState.brightLimb]),
     * and [day] the day of the Hijri month in the face's digits.
     */
    data class Lunar(val lit: Float, val limbDeg: Float, val waxing: Boolean, val day: String)

    data class Next(
        val prayer: Prayer, val name: String, val time: String,
        /** "in 1 h 23 min", "بعد ١ س ٢٣ د". */
        val countdown: String,
        /** "1:23" (hours:minutes) or "23 min"/"٢٣ د" under an hour. */
        val countdownShort: String,
        /** 0..1 through the interval from the last time to the next. */
        val progress: Float,
        /** The time that started the interval ("Dhuhr"), or null before the first of the day. */
        val currentName: String?,
    ) {
        /** "3:14 PM  ·  in 1 h 23 min" (made once, not on every frame). */
        val detail: String = "$time  ·  $countdown"
        /** "Asr  1:23". */
        val nameAndShort: String = "$name  $countdownShort"
    }

    data class Line(val prayer: Prayer, val name: String, val time: String, val isNext: Boolean, val isCurrent: Boolean) {
        /** 0.38: the language's short name ("Shuruq" for "Sonnenaufgang"), where the name has no room. */
        var short: String = name
            private set

        internal fun orShort(s: String): Line = also { short = s }
    }

    /**
     * The Sun's day: [dayFraction] 0 at sunrise to 1 at sunset (null at night, with [nightFraction] from sunset to the
     * next sunrise instead); [marks] each time of the day as a fraction of the 24 hours from midnight; [now] likewise.
     */
    data class Sun(
        val dayFraction: Float?, val nightFraction: Float?, val marks: List<Pair<Prayer, Float>>, val now: Float, val nextPrayer: Prayer?,
        val sunriseTime: String? = null, val sunsetTime: String? = null,
    ) {
        val sunrise: Float? = marks.firstOrNull { it.first == Prayer.SHURUQ }?.second
        val sunset: Float? = marks.firstOrNull { it.first == Prayer.MAGHRIB }?.second
    }

    companion object {
        /**
         * The snapshot at [now]. [config] null: the watch is not set up yet (time, date, battery still show).
         * [deviceArabic] and [device24h] answer "follow the watch" when neither the design nor the app chose.
         */
        fun build(
            design: FaceDesign, config: WatchConfig?, now: Instant, zone: ZoneId = config?.zone ?: ZoneId.systemDefault(),
            battery: Float? = null, deviceArabic: Boolean = false, device24h: Boolean = false,
            /** 0.32: the wearer's heart rate and steps as the watch read them; null: none known. */
            health: FaceHealth? = null,
            /** 0.34: the watch's own language when it is one of the shipped ones (wins over [deviceArabic]); null: as [deviceArabic] says. */
            deviceLang: Lang? = null,
        ): FaceData {
            // 0.34: the language and digits as [Lang] and [Digits]; "follow" follows the app, else the watch.
            val lang = design.language.lang ?: Langs.of(config?.language, deviceLang ?: if (deviceArabic) Langs.AR else Langs.EN)
            val digits = design.digits.set
                ?: config?.let { if (it.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN }
                // Not set up yet: the language's digits, as 0.33 did (Arabic-Indic for Arabic, Western for English and,
                // 0.34, for every other language: the Numerals choice offers only Western and Arabic-Indic in 0.34).
                ?: if (lang == Langs.AR) Digits.ARABIC_INDIC else if (lang == Langs.EN) lang.defaultDigits else Digits.WESTERN
            val h24 = when (design.clock) { FaceClock.H24 -> true; FaceClock.H12 -> false; FaceClock.FOLLOW -> config?.use24h ?: device24h }
            val t = FaceText(TextFormat(lang, digits, h24, FaceText.wordsFor(lang)))
            val w = t.words
            val local = now.clockIn(zone)
            val today = local.toLocalDate()
            // Prayer times are written in the place's zone, as everywhere in the app (a city chosen elsewhere keeps its own).
            val pz = config?.zone ?: zone
            val placeToday = now.dayIn(pz)
            val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plusSeconds(60)

            val st = config?.let { c -> runCatching { c.state(now) }.getOrNull() }
            val next = st?.let {
                val left = Duration.between(now, it.next.at)
                Next(it.next.prayer, t.name(it.next.prayer, it.next.date), t.clock(it.next.at.clockIn(pz)), t.countdown(left), t.countdownShort(left),
                    it.progress.coerceIn(0f, 1f), it.current?.let { e -> t.name(e.prayer, e.date) })
            }
            val prayers = st?.let { s ->
                Prayer.entries.mapNotNull { p ->
                    s.today.instant(p)?.let { at ->
                        Line(p, t.name(p, s.today.date), t.clock(at.clockIn(pz)), isNext = s.next.prayer == p && s.next.date == placeToday,
                            isCurrent = s.current?.prayer == p && s.current.date == placeToday).orShort(t.shortName(p, s.today.date))
                    }
                }
            }.orEmpty()
            // (Worked out only for a design that shows the times, as the Moon below.)
            val coming = if (config == null || st == null || design.slots.values.none { it.element == Element.PRAYER_TIMES }) emptyList()
            else config.events(st.next.at, 1).filter { !it.at.isBefore(st.next.at) }.take(COMING)
                .map { e -> Line(e.prayer, t.name(e.prayer, e.date), t.clock(e.at.clockIn(pz)), isNext = e == st.next, isCurrent = false).orShort(t.shortName(e.prayer, e.date)) }
            // (The place's own next day, when the next time is on it.)
            val nextDay = placeToday.plusDays(1)
            val tomorrow = if (config == null || st == null || st.next.date != nextDay || design.slots.values.none { it.element == Element.PRAYER_TIMES }) emptyList()
            else config.day(nextDay).let { d -> Prayer.entries.mapNotNull { p -> d.instant(p)?.let { at ->
                Line(p, t.name(p, nextDay), t.clock(at.clockIn(pz)), isNext = p == st.next.prayer, isCurrent = false).orShort(t.shortName(p, nextDay)) } } }
            val sun = st?.let { s ->
                val dayStart = placeToday.startIn(pz)
                fun frac(i: Instant) = (Duration.between(dayStart, i).seconds / 86_400f).coerceIn(0f, 1f)
                val rise = s.today.instant(Prayer.SHURUQ); val set = s.today.instant(Prayer.MAGHRIB)
                val isDay = rise != null && set != null && !now.isBefore(rise) && now.isBefore(set)
                val dayF = if (isDay) Duration.between(rise, now).seconds.toFloat() / Duration.between(rise, set).seconds.coerceAtLeast(1) else null
                val nightF = if (!isDay && rise != null && set != null) {
                    // From last sunset to the next sunrise (yesterday's and tomorrow's are about a minute off: close enough for a picture).
                    val (from, to) = if (now.isBefore(rise)) set.minus(Duration.ofDays(1)) to rise else set to rise.plus(Duration.ofDays(1))
                    (Duration.between(from, now).seconds.toFloat() / Duration.between(from, to).seconds.coerceAtLeast(1)).coerceIn(0f, 1f)
                } else null
                Sun(dayF?.coerceIn(0f, 1f), nightF, Prayer.entries.mapNotNull { p -> s.today.instant(p)?.let { p to frac(it) } }, frac(now), s.next.prayer,
                    rise?.let { t.clock(it.clockIn(pz)) }, set?.let { t.clock(it.clockIn(pz)) })
            }
            val qibla = config?.let { Qibla.from(it.point) }?.takeIf { !it.veryClose }
            val validUntil = st?.next?.at?.takeIf { it.isBefore(nextMinute) } ?: nextMinute
            // (0.35 bug hunt) The Hijri date of the place, as on the watch's home screen, its tile and its Hijri
            // complication (0.25): until 0.34 the watch's own date, a day ahead or behind for some hours when the
            // place chosen is in another time zone (the watch in Dubai, London chosen: the next day from 20:00).
            val hijriToday = config?.let { HijriDate.of(placeToday, it.hijriAdjust) } ?: HijriDate.of(today)
            // (0.35) Only for a design that shows it: the Moon's place is a few hundred terms of a series, once a minute.
            val moon = if (design.slots.values.none { it.element == Element.MOON }) null else runCatching {
                val m = Moon.at(now, config?.point ?: MAKKAH)
                Lunar(m.illuminated.toFloat(), m.brightLimb.toFloat(), m.waxing, t.digits(hijriToday.day.toString()))
            }.getOrNull()
            return FaceData(
                text = t,
                time = t.hhmm(local.hour, local.minute),
                ampm = if (h24) null else t.ampm(local.hour),
                date = t.date(today),
                weekday = t.weekday(today),
                hijri = t.hijri(hijriToday),
                next = next, prayers = prayers, sun = sun,
                qibla = qibla?.let { t.qibla(it.bearingDeg) }, qiblaDeg = qibla?.bearingDeg?.toFloat(),
                battery = battery?.let { t.percent(it) }, batteryLevel = battery,
                appName = w.appName,
                setupHint = w.openApp,
                validUntil = validUntil,
                heartRate = health?.heartRate?.takeIf { it in 25..250 }?.let { t.digits(it.toString()) } ?: FaceHealth.UNKNOWN,
                heartUnit = w.heartUnit,
                steps = health?.steps?.takeIf { it >= 0 }?.let(t::grouped) ?: FaceHealth.UNKNOWN,
                stepsUnit = health?.steps?.takeIf { it >= 0 }?.let { w.stepsUnit(it) } ?: w.stepsUnit,
                healthSample = health?.sample == true,
                moon = moon,
                coming = coming,
                tomorrow = tomorrow, tomorrowWord = if (tomorrow.isEmpty()) null else w.tomorrow,
            )
        }

        /** The most times the strip shows (two at the face's top and bottom edges, one in a small round place). */
        private const val COMING = 3

        /** Where the Moon is seen from before the watch has a place (its phase is the same everywhere to within a few hours). */
        private val MAKKAH = com.noor.prayer.GeoPoint(21.4225, 39.8262, 277.0)
    }
}

/**
 * 0.32: the wearer's heart rate (beats a minute) and today's steps, as the face's complications hold them (Samsung
 * Health's by default; null: not known: no data yet, not allowed, or not a number). [sample]: the phone's preview.
 */
data class FaceHealth(val heartRate: Int? = null, val steps: Int? = null, val sample: Boolean = false) {
    companion object {
        /** What the face shows while a value is not known. */
        const val UNKNOWN = "--"
        /** The phone editor's preview numbers, said to be samples there. */
        val SAMPLE = FaceHealth(heartRate = 72, steps = 6480, sample = true)
    }
}

/**
 * The face's words and numbers, in the design's language and digits. Its own words (not the platform's locale data),
 * so the phone's preview, the watch and the JVM tests write exactly the same text. 0.34 (step B of
 * docs/LANGUAGES_PLAN.md): a thin face of [TextFormat], with the face's [Words] ([wordsFor]); it writes exactly what
 * 0.33's FaceText wrote (`TextFormatTest`, `FaceGoldenTest`).
 */
class FaceText(val format: TextFormat) {
    /** 0.33's constructor: English or Arabic, Western or Arabic-Indic digits, 12 or 24 h. */
    constructor(arabic: Boolean, arabicDigits: Boolean, h24: Boolean) :
        this(TextFormat.of(arabic, arabicDigits, h24, wordsFor(if (arabic) Langs.AR else Langs.EN)))

    val lang: Lang get() = format.lang
    val words: Words get() = format.words

    /** 0.33's question, for code not yet asking [lang]: the face is in Arabic. */
    val arabic: Boolean get() = format.lang == Langs.AR
    val arabicDigits: Boolean get() = format.digits == Digits.ARABIC_INDIC
    val h24: Boolean get() = format.h24

    fun digits(s: String): String = format.digits(s)

    /** "05"/"٠٥", without allocating (for seconds on every frame). */
    fun twoDigits(n: Int): String = format.twoDigits(n)

    fun hour(h: Int): Int = format.hour(h)

    fun hhmm(h: Int, m: Int): String = format.hhmm(h, m)

    fun ampm(h: Int): String = format.ampm(h)

    /** A prayer's time: "3:14 PM", "15:14", "٣:١٤ م". */
    fun clock(t: LocalDateTime): String = format.clock(t)

    fun clock(t: ZonedDateTime): String = format.clock(t)

    fun name(p: Prayer): String = format.prayer(p)

    /** 0.22: Dhuhr on a Friday is Jumu'ah, as in the rest of the app on the phone and the watch (the face said Dhuhr). */
    fun name(p: Prayer, date: LocalDate): String = format.prayer(p, date)

    /** 0.37: the same in the language's short form, as the watch app writes it where room is tightest. */
    fun shortName(p: Prayer, date: LocalDate): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) words.jumuah(short = true) else words.prayer(p, short = true)

    fun weekday(d: LocalDate): String = format.weekday(d)

    /** "Mon 16 Nov", "الإثنين ١٦ نوفمبر". (0.32: the day in the chosen digits in English too.) */
    fun date(d: LocalDate): String = format.date(d, weekday = true, short = true, year = false)

    /** "25 Jumada al-Ula", "٢٥ جمادى الأولى" (without the year: it fits a watch). */
    fun hijri(h: HijriDate): String = format.hijri(h, year = false)

    /** Rounded up to the minute, like the app: "in 1 h 23 min", "بعد ١ س ٢٣ د". */
    fun countdown(d: Duration): String = format.remaining(d)

    /** "1:23", or "23 min"/"٢٣ د" under an hour. */
    fun countdownShort(d: Duration): String = format.spanShort(d)

    /** "Qibla 258°" kept as one left-to-right run for the number. */
    fun qibla(deg: Double): String = format.qibla(deg)

    fun qiblaShort(deg: Float): String = format.bearingRounded(deg)

    /** "6,480", "٦٬٤٨٠" (the Arabic thousands sign with Arabic-Indic digits). */
    fun grouped(n: Int): String = format.grouped(n.toLong())

    fun percent(level: Float): String = format.percent(level)

    /** The twelve numerals of a dial. */
    val numerals: List<String> get() = format.numerals

    companion object {
        /** The face's words in [lang]: its Arabic writes Monday with a hamza (الإثنين), as its own table always has. */
        fun wordsFor(lang: Lang): Words = if (lang == Langs.AR) ArabicWords.FACE else Words.of(lang)
    }
}
