package com.noor.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.noor.alerts.AlertScheduler
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.Language
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WearSync
import com.noor.app.util.Formatter
import com.noor.app.widget.SpareMinute
import com.noor.prayer.Countdowns
import com.noor.prayer.HijriDate
import com.noor.prayer.WatchConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * The persistent prayer notification (0.9.3): the next prayer and its time, a live countdown with seconds, the Hijri
 * date and the place, always in the notification shade while the user wants it.
 *
 * 0.9.7: the same countdown as the home screen ([Countdowns]): − time left before a prayer; once it has come, + time
 * since it began for a while, then the next prayer's countdown. Collapsed, the place and the Hijri date share a line
 * that shrinks to fit; expanded, each has its own lines and is never cut.
 *
 * - The seconds are ticked by Android itself (a Chronometer counting down inside the notification), so Noor never wakes
 *   up to update them: the notification costs nothing between updates.
 * - It is rebuilt only when what it says changes: at each prayer time, at midnight, and when the place, the times or
 *   the settings change. Those updates use non-waking alarms: they never wake a sleeping phone, and run as soon as the
 *   phone wakes, which is the only time the notification can be seen. At a prayer time the Adhan's own alarm (which
 *   does wake the phone) also refreshes it, so it is right the moment the screen lights up for the Adhan.
 * - Where Android's Chronometer can tick it (the phone's digits are the app's, no Live Update), it is an ordinary
 *   ongoing notification: nothing keeps running. On Android 14 and later the user can swipe it away; it then returns at
 *   the next update (the next prayer), and can be turned off in Settings.
 * - (0.22.4) Where Minhad writes the countdown itself (the phone's digits differ from the app's, or a Live Update), a
 *   foreground service holds it ([StatusCountdownService]), so the countdown keeps ticking when Minhad is closed; where
 *   Android does not let it start, the countdown is written to the minute ([Ticking.seconds]), never frozen seconds.
 * - It is separate from the prayer alerts: silent, low importance, its own notification category.
 */
object StatusNotification {
    const val CHANNEL = "noor_status"
    // (0.18: 4300 was Fajr's reminder's id too: the Fajr Adhan took the bar's notification away for a moment.)
    const val ID = 4600
    private const val ACTION_REFRESH = "com.noor.app.STATUS_REFRESH"
    private const val REQUEST = 7300
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * What the notification says at [now]. Pure, so it is tested without a device.
     * [prayer] and [time] are the prayer counted to (before it) or from (after it, while [elapsed]); [countAt] is its
     * time; [nextAt] is the next prayer's time; [refreshAt] is when the notification must be rebuilt.
     */
    data class Content(
        val prayer: String, val time: String, val line: String, val nextAt: Instant, val refreshAt: Instant,
        val place: String?, val hijri: String, val elapsed: Boolean, val countAt: Instant, val sunrise: Boolean = false,
        /** (0.23) The prayer counted to or from, and its day (the widgets name it with or without Jumu'ah). */
        val event: com.noor.prayer.Prayer? = null, val eventDate: java.time.LocalDate? = null,
        /**
         * (0.33) When this countdown began (before a prayer: the end of the last one's "since" period, or the last prayer)
         * and when it ends (the prayer's time, or the end of its "since" period): what the countdown reads at its longest
         * in between is what the notification is laid out for ([longestText]), so its layout stays the same all through.
         */
        val periodFrom: Instant? = null, val periodTo: Instant? = null,
        /**
         * (Round 11) Every prayer line the notification can show today and tomorrow (with Friday's name for Dhuhr's
         * times): its layout is chosen for the longest of them, so it is the same for every prayer, not one for "Fajr"
         * and another for "Maghrib" (the owner, 9 December 2026: "when the countdown timer is a bit bigger ... or the
         * prayer time is a longer name, it changes the layout").
         */
        val week: List<Titled> = emptyList(),
    ) {
        /** The countdown as the home screen writes it at [now] ("−1:10:34", "+04:12"). */
        fun countdown(now: Instant, f: Formatter): String =
            (if (elapsed) "+" else MINUS) + f.timer(if (elapsed) Duration.between(countAt, now) else com.noor.prayer.Countdowns.timeLeft(now, countAt))
    }

    /** (Round 11) A prayer line the notification can show: the prayer's name and its time, as written. */
    data class Titled(val name: String, val time: String, val prayer: com.noor.prayer.Prayer?)

    /** A true minus sign, as on the home screen. */
    const val MINUS = "\u2212"

    /** (0.33) [text] with its typewriter apostrophes (') written as the typographic one (\u2019). */
    internal fun curly(text: String): String = text.replace('\'', '\u2019')

    /**
     * (0.33 design review: "1448 AH" wrapped alone onto a line of its own.) The Hijri date as one unbreakable whole where it
     * [fits] on one line; else without its era ("AH", \u00ab\u0647\u0640\u00bb: the month names a Hijri date), so that a narrow card does not
     * give the era a line of its own. Its year and era never broken apart where they are shown.
     */
    internal fun hijriFor(hijri: String, fits: (String) -> Boolean): String {
        val whole = com.noor.shared.CoreWords.eraKept(hijri)
        return if (fits(whole)) whole else com.noor.shared.CoreWords.withoutEra(hijri)
    }

    fun content(config: WatchConfig, s: AppSettings, now: Instant, arabic: Boolean, words: com.noor.prayer.text.Words? = null): Content {
        val f = Formatter(arabic, s.numerals, s.timeFormat, words)
        val st = config.state(now)
        val cd = Countdowns.of(st, now, s.elapsedAfterPrayer)
        val today = now.atZone(config.zone).toLocalDate()
        // (0.33 design review) A typewriter apostrophe in a place's name written as the typographic one at display
        // ("Zaa’beel", as "Jumu’ah" is written).
        // (0.35) In the app's language, the nine included.
        val place = config.place(words?.lang ?: if (arabic) com.noor.prayer.text.Langs.AR else com.noor.prayer.text.Langs.EN).ifBlank { null }?.let(::curly)
        val hijri = f.hijri(HijriDate.of(today, config.hijriAdjust))
        val midnight = today.plusDays(1).atStartOfDay(config.zone).toInstant()
        // Half a second after the change (the prayer's time, or the end of its "since" period), so the new display is
        // the one built; Android's countdown still reads 0:00 then, never a wrong sign. And just after midnight, for the
        // date.
        val refresh = minOf(cd.changesAt.plusMillis(REFRESH_AFTER_MS), midnight.plusSeconds(1))
        return Content(f.prayerName(cd.event.prayer, cd.event.date), f.timeAt(cd.event.at, config.zone), CountdownFit.joined(listOfNotNull(place, hijri), "  ·  ", CountdownFit.rightToLeft(hijri)),
            st.next.at, refresh, place, hijri, cd.elapsed, cd.event.at, cd.event.prayer == com.noor.prayer.Prayer.SHURUQ,
            cd.event.prayer, cd.event.date, periodFrom = periodStart(st, cd, s.elapsedAfterPrayer), periodTo = cd.changesAt,
            week = titles(config, f, today))
    }

    /** (Round 11) [Content.week]: today's and tomorrow's prayers as the notification writes them, and Jumu'ah's name. */
    private fun titles(config: WatchConfig, f: Formatter, today: java.time.LocalDate): List<Titled> {
        val friday = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.FRIDAY))
        return buildList {
            for (d in listOf(today, today.plusDays(1))) {
                val day = runCatching { config.day(d) }.getOrNull() ?: continue
                for (p in com.noor.prayer.Prayer.entries) {
                    val at = day.instant(p) ?: continue
                    val time = f.timeAt(at, config.zone)
                    add(Titled(f.prayerName(p, d), time, p))
                    if (p == com.noor.prayer.Prayer.DHUHR) add(Titled(f.prayerName(p, friday), time, p))
                }
            }
        }.distinct()
    }

    /** (0.33) When the countdown [cd] began counting (see [Content.periodFrom]); null where nothing is known before it. */
    private fun periodStart(st: com.noor.prayer.ScheduleState, cd: com.noor.prayer.Countdown, showElapsed: Boolean): Instant? {
        if (cd.elapsed) return cd.event.at
        val cur = st.current ?: return null
        return if (showElapsed) minOf(cur.at.plus(Countdowns.sinceWindow(cur.prayer)), st.next.at) else cur.at
    }

    /**
     * (0.33) The countdown as it reads at its longest in its period ([Content.periodFrom] .. [Content.periodTo]): before a
     * prayer, as it began (the time left only gets shorter); after it, at the end of its "since" period (the time since only
     * gets longer); at least as long as now. The notification is laid out for this text, so that it stays the same when the
     * countdown loses a character (−1:00:00 to −59:59): the owner, 30 November 2026, "the notification layout is still
     * changing".
     *
     * Before a prayer, not longer than 9:59:59 once the countdown is under ten hours: a night that begins with ten hours or
     * more to Fajr (Dubai's winter nights begin at about 10:00:00, after Isha's half hour) would otherwise be laid out all
     * night for a tenth character it showed for its first minutes, its countdown a step smaller until Fajr. So where a
     * period begins over ten hours, the layout changes once, at −10:00:00 to −9:59:59, the countdown a step larger.
     */
    internal fun longestText(c: Content, now: Instant, f: Formatter, seconds: Boolean): String {
        val at = if (c.elapsed) c.periodTo?.minusMillis(1)?.takeIf { it.isAfter(now) }
            else c.periodFrom?.let { maxOf(it, c.countAt.minusSeconds(UNDER_TEN_HOURS)) }?.takeIf { it.isBefore(now) }
        val a = countText(c, now, f, seconds)
        val b = at?.let { countText(c, it, f, seconds) }
        // (Round 11, the owner, 9 December 2026: "when the countdown timer is a bit bigger ... it changes the layout") Never
        // shorter than a countdown of ten hours or more with its seconds ("−10:00:00"), the longest any period reads: the
        // notification is laid out for it in every period, before a prayer and after it, with seconds or to the minute,
        // so its layout is the same all day. (Until now each period was laid out for its own longest, and the night's
        // turn at −10:00:00 changed it once.)
        val ten = countText(c.copy(elapsed = false, countAt = now.plusSeconds(TEN_HOURS)), now, f, true)
        return listOfNotNull(ten, b, a).maxBy { it.length }
    }

    /** 9:59:59, in seconds: the longest a countdown under ten hours reads ([longestText]). */
    private const val UNDER_TEN_HOURS = 10 * 3600L - 1
    /** Ten hours, in seconds: a countdown with two digits of hours ([longestText]). */
    private const val TEN_HOURS = 10 * 3600L

    private const val REFRESH_AFTER_MS = 500L
    /** (Round 11) How much narrower than estimated a shade may be and still draw the padded prayer line whole ([build]). */
    private const val NARROWER = 0.78f
    /** (0.32) How late the next rebuild may come when exact alarms are not allowed ([armRefresh]). */
    internal const val REFRESH_WINDOW_MS = 60_000L

    /**
     * (0.33 bug hunt) One rebuild at a time. They come from the settings, the minute alarm, the screen coming on, the
     * prayer alarms and the ticker, each on its own thread; two at once could finish in the wrong order: one that had read
     * the settings before the notification was turned off, finishing last, posted it again (and held the service and
     * armed the next update), so it stayed until its next rebuild, up to the next prayer.
     */
    private val rebuilding = kotlinx.coroutines.sync.Mutex()

    /** The time a rebuild is for (a test sets its own, as the widgets': [com.noor.app.widget.Widgets.clock]). */
    internal var clock: () -> Instant = Instant::now

    /** (Tests) Runs between reading the settings and showing what they say (to stand for a slow rebuild). */
    @Volatile internal var afterRead: (suspend () -> Unit)? = null

    /** Shows, updates or removes the notification to match the settings now, and arms the next update. */
    suspend fun refresh(context: Context) = rebuilding.withLock { refreshNow(context) }

    private suspend fun refreshNow(context: Context) {
        val app = context.applicationContext as? NoorApplication ?: return
        // (Testing only) The tester's notification test, through the same builders, in place of the real one.
        test?.let { t -> val now = Instant.now(); show(app, t.context(app), t.content(now), t.formatter(), t.live(app), t.numerals, now, t.onShown); return }
        val s = app.container.settings.current()
        // (25 December 2026) The alarm that brought this rebuild is spent, and the next is armed only at its end ([show]):
        // until then one stands a minute on. A rebuild that failed, or whose process Android ended, left none, and nothing
        // else rebuilds the notification before the next Adhan.
        if (s.statusNotification) clock().toEpochMilli().let { if (armedFor <= it) armRefresh(app, Instant.ofEpochMilli(it + 60_000L)) }
        afterRead?.invoke()
        val nm = NotificationManagerCompat.from(app)
        val config = if (s.statusNotification) WearSync.configFor(s, clock().toEpochMilli(), app.container.timetables) else null
        if (config == null) {
            StatusCountdownService.release(app, remove = true)
            StatusTicker.stop()
            // (Bug hunt, 10 December 2026) Under the same lock as [post]: a tick already under way when the switch went off
            // posted after this cancel, and the frozen countdown stayed in the shade.
            synchronized(postLock) { switchedOff = true; nm.cancel(ID); latest = null }
            cancelRefresh(app)
            return
        }
        switchedOff = false
        val ctx = localized(app, s)
        val arabic = ctx.resources.configuration.locales[0].language == "ar"
        // (0.34) The words of the notification's language when it is neither English nor Arabic.
        val words = com.noor.shared.CoreWords.forLocale(app, ctx.resources.configuration.locales[0])
        val now = clock()
        val c = content(config, s, now, arabic, words).let { k -> k.copy(place = withCity(k.place, PrayerProvider.place(s), arabic, words?.lang)) }
        // (0.22) As a chip in the status bar (Android 16's Live Updates), Android's own chronometer counts, in the phone's
        // digits, as the chip and the Now Bar show them: Minhad does not draw it then.
        // (0.22) Only while the phone really shows it there ([LivePromotion]): where it does not, Minhad's own notification,
        // its large countdown in the app's digits.
        val live = liveWanted(app, s) && !LivePromotion.refused(app)
        show(app, ctx, c, Formatter(arabic, s.numerals, s.timeFormat, words), live, s.numerals, now)
    }

    /**
     * Posts the notification for [c] ([live]: as a Live Update), keeps it ticking (the service, the ticker, the minute
     * alarm) and arms its next rebuild. [shown] (the tester's page) hears what was posted.
     */
    private fun show(app: Context, ctx: Context, c: Content, f: Formatter, live: Boolean, numerals: com.noor.app.data.Numerals, now: Instant,
                     shown: ((Shown) -> Unit)? = null) {
        val nm = NotificationManagerCompat.from(app)
        ensureChannel(ctx)
        // (A Live Update's countdown is always Minhad's: 0.27 took out the timer counted by Android, at the owner's word.)
        // (0.33) Also where the phone's font draws its digits at different widths: Android's Chronometer, autosized in its
        // share of the row, would then be drawn at another size as its digits change; Minhad's countdown keeps one width.
        val drawn = live || !systemDigitsMatch(app, numerals) || !CountdownFit.tabular(ctx, systemZeroDigit(app))
        android.util.Log.d("NoorStatus", "countdown digits: phone ${systemLocale(app).toLanguageTag()}, Noor $numerals: ${if (drawn) "drawn by Noor" else "Android's Chronometer"}; live $live")
        val make = { seconds: Boolean -> if (live) buildLive(ctx, app, c, now, f, seconds) else build(ctx, app, c, now, if (drawn) f else null, seconds) }
        var n = make(true)
        latest = n
        // (0.22.4) Minhad writes the countdown: a foreground service keeps it ticking when the app is closed (the owner:
        // it froze once Minhad was swiped away). Android lets it start only at certain moments ([StatusCountdownService]);
        // where it does not, the countdown is written to the minute, so it is never seen frozen on a second.
        // (0.32 bug hunt) Nothing is ticked or held for a notification Android will not show (notifications refused, or
        // this category turned off in Android's settings): until then, the service held the process, and the ticker and
        // the minute alarm ran, for nothing. Allowed again, Android tells the app ([StatusRefreshReceiver]).
        val visible = canShow(app)
        val kept = when {
            drawn && visible -> StatusCountdownService.keep(app)
            else -> { StatusCountdownService.release(app, remove = false); true }
        }
        val seconds = kept || !drawn
        if (!seconds) { n = make(false); latest = n }
        runCatching { nm.notify(ID, n) }
        if (live) LivePromotion.check(app)
        if (drawn && visible) {
            // Noor draws the countdown itself: every second while the screen is on (every minute without the service),
            // and at least at each change of its minute otherwise (non-waking: an asleep phone is not woken; the update
            // runs when it wakes). This alarm is also the safety net if Android ends the service.
            armRefresh(app, minOf(c.refreshAt, com.noor.app.widget.Widgets.nextMinute(c, now)))
            StatusTicker.start(app, Ticking(ctx, app, c, f, live, seconds))
        } else {
            armRefresh(app, c.refreshAt)
            StatusTicker.stop()
        }
        shown?.invoke(Shown(n, live, drawn, kept && drawn, seconds, liveTitle(ctx, c).second))
    }

    /** What [show] posted, for the tester's page. [form]: the Live Update's first line's form ([fitTitle]); [held]: by the service. */
    internal class Shown(val notification: android.app.Notification, val live: Boolean, val drawn: Boolean, val held: Boolean, val seconds: Boolean, val form: Int)

    /** (Testing only) What the tester's notification test shows in place of the real notification. */
    internal interface TestSource {
        val numerals: com.noor.app.data.Numerals
        val onShown: ((Shown) -> Unit)?
        fun context(app: Context): Context
        fun content(now: Instant): Content
        fun formatter(): Formatter
        fun live(app: Context): Boolean
    }

    /** (Testing only) The tester's notification test (testing/NotificationTests); null: the real notification. */
    @Volatile internal var test: TestSource? = null

    /**
     * (0.27) 0.24 to 0.26 could leave Minhad's icon out of the status-bar timer (a transparent icon, and 0.23.2's ways of
     * filling the slot Android keeps for it, tried in Testing), and 0.23.2 to 0.26 could let Android count the timer
     * itself, in the phone's digits and small in the card. The owner, 28 November 2026: the icon "should be on ... don't
     * put a feature to remove the icon", and the phone's own timer "is a bit broken ... just remove it". Both are gone:
     * the timer always carries Minhad's icon and Minhad's countdown.
     */

    /** The notification last built for the bar (what the service shows as it starts). */
    @Volatile internal var latest: android.app.Notification? = null

    /** What the ticker needs to redraw the notification each second without recomputing the day. */
    internal class Ticking(val ctx: Context, val app: Context, val content: Content, val f: Formatter, val live: Boolean = false,
        /** With its seconds (ticked each second); false: to the minute (ticked as its minute changes). */
        val seconds: Boolean = true)

    /** Redraws the notification with Noor's own digits; false once its content is due for a full rebuild. */
    internal fun tick(t: Ticking, now: Instant): Boolean {
        val n = prepare(t, now) ?: return false
        post(t, n)
        return true
    }

    /** The notification as it is at [now]; null where its content is out of date (rebuild it). */
    internal fun prepare(t: Ticking, now: Instant): android.app.Notification? {
        if (!now.isBefore(t.content.refreshAt)) return null
        return if (t.live) buildLive(t.ctx, t.app, t.content, now, t.f, t.seconds) else build(t.ctx, t.app, t.content, now, t.f, t.seconds)
    }

    /** Shows [n] (built by [prepare]). */
    internal fun post(t: Ticking, n: android.app.Notification) {
        synchronized(postLock) {
            if (switchedOff) return
            latest = n
            runCatching { NotificationManagerCompat.from(t.app).notify(ID, n) }
        }
    }
    private val postLock = Any()
    /** The person turned the notification off: a tick still on its way posts nothing ([post]). */
    @Volatile private var switchedOff = false

    /**
     * The digits Android writes in its own countdown are those of the phone's language (Arabic-Indic for Arabic),
     * whatever Noor's own setting. When they differ from the digits chosen in Noor, Noor draws the countdown itself.
     */
    fun systemDigitsMatch(context: Context, numerals: com.noor.app.data.Numerals): Boolean {
        val want = if (numerals == com.noor.app.data.Numerals.ARABIC_INDIC) '\u0660' else '0'
        return systemZeroDigit(context) == want
    }

    /** The zero Android's Chronometer would write (in the phone's own language); replaceable in tests. */
    internal var systemZeroDigit: (Context) -> Char = { context -> String.format(systemLocale(context), "%d", 0).firstOrNull() ?: '0' }

    /**
     * The phone's own language, which the notification shade (SystemUI) writes in. Not this process's configuration:
     * on Android 13 and later the language chosen in Noor (a per-app language) is applied to this whole process,
     * Resources.getSystem() included, so Noor in Arabic on an English phone would look like an Arabic phone (an
     * Android 15 emulator showed the countdown in the phone's Western digits that way). Android is asked instead.
     */
    fun systemLocale(context: Context): java.util.Locale {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            runCatching { context.getSystemService(android.app.LocaleManager::class.java)?.systemLocales }.getOrNull()
                ?.takeIf { !it.isEmpty }?.let { return it[0] }
        }
        return android.content.res.Resources.getSystem().configuration.locales[0]
    }

    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { refresh(app) } }
    }

    /**
     * A touch on it: the home screen that is there, and what stands on it closed (until 26 December 2026 a second one came
     * on top of a page left open there, and Back then showed that old page). Its flags and its number are those of
     * [com.noor.alerts.AlertNotifications.contentIntent]: Android keeps an old one's flags through an update.
     */
    private fun openIntent(app: Context): PendingIntent = PendingIntent.getActivity(app, 300,
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * The notification. [drawn]: Noor writes the countdown itself with these digits (see [systemDigitsMatch]);
     * null: Android's Chronometer ticks it.
     */
    internal fun build(ctx: Context, app: Context, c: Content, now: Instant, drawn: Formatter? = null, seconds: Boolean = true,
                       room: CountdownFit.Room = CountdownFit.room(ctx)): android.app.Notification {
        // (0.33) The prayer and its time as the owner's screenshot writes them, «العصر 3:09 م» (until 0.32 "Asr  ·  3:09 PM").
        val title = "${c.prayer} ${c.time}"
        // (0.28) Each row shared out between the prayer and the countdown in proportions planned here (CountdownFit, on the
        // widest text the countdown shows until it is next rebuilt: Android's Chronometer counts on by itself, and after a
        // prayer it grows); in its share each text sizes itself to the width the shade really gives it. Nothing is left
        // out or cut: the prayer always with its time.
        val count = sizingText(app, c, now, drawn, seconds)
        // (Round 11) Planned for the longest prayer line of today and tomorrow, and the line shown padded to its width
        // (transparent, on the countdown's side): the same sizes for every prayer.
        val lines = c.week.map { "${it.name} ${it.time}" } + title
        val padEnd = rightToLeft(title) == shadeRtl(app)
        val longSmall = CountdownFit.widestTitle(ctx, lines, expanded = false)
        val longBig = CountdownFit.widestTitle(ctx, lines, expanded = true)
        val planSmall = CountdownFit.collapsed(ctx, count, longSmall, room.collapsedPx)
        val planBig = CountdownFit.expanded(ctx, count, longBig, room.expandedPx)
        // (0.22: no "Next prayer" in the header any more, the owner's word: the countdown's sign says it.)
        val small = RemoteViews(app.packageName, R.layout.notification_status)
        // (Never at the cost of a cut: where the shade could be so much narrower than estimated that the longest line would
        // reach the views' least size, 7 sp, and Android end it with dots, the line is shown as it is, unpadded.)
        val least = 7f * ctx.resources.displayMetrics.scaledDensity
        fun padTo(plan: CountdownFit.Plan, longest: String) = if (plan.prayerPx * NARROWER >= least) longest else title
        CountdownFit.titleSteady(ctx, title, padTo(planSmall, longSmall), expanded = false, padEnd = padEnd).let {
            small.setTextViewText(R.id.status_prayer, it.text); it.paintFlags?.let { f -> small.setInt(R.id.status_prayer, "setPaintFlags", f) }
        }
        small.setContentDescription(R.id.status_prayer, title)
        share(small, planSmall)
        small.setViewPadding(R.id.status_prayer, 0, 0, 0, CountdownFit.baselineLift(ctx, planSmall, expanded = false))
        // The place and the date (0.33 review: in that order, the owner's): the place whole where it fits the room, else by
        // its own name, the part before its first comma ("Al Barsha South" of "Al Barsha South, Dubai"; 0.22: the whole did
        // not fit beside the date on a Galaxy's narrow row); the expanded view always shows it whole.
        // (Collapsed, the year without "AH": the month names a Hijri date, and the place keeps its room; expanded, whole.)
        val line = CountdownFit.line(ctx, com.noor.shared.CoreWords.withoutEra(c.hijri), c.place, c.place?.let(::shortPlace), room.collapsedPx, planSmall.prayerPx)
        small.setTextViewText(R.id.status_line, line.text)
        weigh(small, R.id.status_line_box, 1f / line.share)
        countdown(ctx, app, small, c, now, drawn, seconds, planSmall, expanded = false)
        val big = RemoteViews(app.packageName, R.layout.notification_status_big)
        // Expanded, beside the large countdown: the prayer and its time on one line, as collapsed. (0.33, the owner: "The
        // prayer name should be beside the prayer time ... both for arabic and english"; until 0.32 the name stood over
        // its time here.) Then the place, then the date, as his Live Update shows them.
        CountdownFit.titleSteady(ctx, title, padTo(planBig, longBig), expanded = true, padEnd = padEnd).let {
            big.setTextViewText(R.id.status_prayer, it.text); it.paintFlags?.let { f -> big.setInt(R.id.status_prayer, "setPaintFlags", f) }
        }
        big.setContentDescription(R.id.status_prayer, title)
        share(big, planBig)
        big.setViewPadding(R.id.status_prayer, 0, 0, 0, CountdownFit.baselineLift(ctx, planBig, expanded = true))
        big.setTextViewText(R.id.status_place, c.place ?: "")
        big.setViewVisibility(R.id.status_place, if (c.place == null) android.view.View.GONE else android.view.View.VISIBLE)
        // (0.33 design review) The place and the date a step under the prayer (about 85 % of its planned size, in Android's
        // secondary text colour, their style's), so the first row reads first; and "1448 AH" never on a line of its own:
        // whole where the date fits one line, else without its "AH" (0.28 review: the year and its era never broken apart).
        val detail = CountdownFit.detailPx(ctx, planBig.prayerPx)
        big.setTextViewTextSize(R.id.status_place, android.util.TypedValue.COMPLEX_UNIT_PX, detail)
        big.setTextViewTextSize(R.id.status_hijri, android.util.TypedValue.COMPLEX_UNIT_PX, detail)
        big.setTextViewText(R.id.status_hijri, hijriFor(c.hijri) { CountdownFit.fitsDetail(ctx, it, detail, room.expandedPx) })
        countdown(ctx, app, big, c, now, drawn, seconds, planBig, expanded = true)
        val open = openIntent(app)
        return NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFB4883A.toInt())
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            // Also as plain text, for screen readers, the lock screen and watches that ignore custom views.
            .setContentTitle(title)
            .setContentText(c.line)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            // The watch has its own tiles and complications; never mirror this to it.
            .setLocalOnly(true)
            // (0.22.4) Shown at once when the service holds it (Android may otherwise wait up to 10 s).
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /**
     * (0.27) The text the countdown is sized for: as Minhad writes it now ([drawn]); or, ticked by Android's Chronometer
     * (in the phone's digits, the same as the app's then), the longest it reads before the next rebuild: now before a
     * prayer (the time left only gets shorter), just before the rebuild after it (the time since only gets longer).
     */
    internal fun sizingText(app: Context, c: Content, now: Instant, drawn: Formatter?, seconds: Boolean): String {
        // (0.33) The longest of the whole period ([longestText]), so the plan does not change when the countdown loses a
        // character.
        if (drawn != null) return longestText(c, now, drawn, seconds)
        val f = Formatter(false, if (systemZeroDigit(app) == '\u0660') com.noor.app.data.Numerals.ARABIC_INDIC else com.noor.app.data.Numerals.WESTERN,
            com.noor.app.data.TimeFormat.H12)
        val last = c.refreshAt.minusSeconds(1).takeIf { it.isAfter(now) } ?: now
        val a = longestText(c, now, f, true); val b = c.countdown(last, f)
        return if (b.length > a.length) b else a
    }

    /** The countdown as written by Minhad: with its seconds ("−1:10:34"), or to the minute ("−1:10", h:mm). */
    internal fun countText(c: Content, now: Instant, f: Formatter, seconds: Boolean): String =
        if (seconds) c.countdown(now, f) else com.noor.app.widget.Widgets.minuteCountdown(c, now, f)

    /**
     * (0.22) The countdown as a chip in the status bar, as Samsung's Clock shows its timer: wanted in Settings, and
     * Android 16 or later (its Live Updates). Whether Android shows it is Android's (and the user's) decision: it can be
     * turned off for Minhad in Android's settings ([promotedAllowed]).
     */
    fun liveWanted(context: Context, s: AppSettings): Boolean = s.statusBarChip && android.os.Build.VERSION.SDK_INT >= 36

    /** Whether Android lets Minhad's notifications be promoted to the status bar (always false before Android 16). */
    fun promotedAllowed(context: Context): Boolean = android.os.Build.VERSION.SDK_INT >= 36 &&
        runCatching { context.getSystemService(NotificationManager::class.java)?.canPostPromotedNotifications() == true }.getOrDefault(false)

    /** The key Android 16 reads for a notification that asks to be promoted (Notification.EXTRA_REQUEST_PROMOTED_ONGOING). */
    internal const val EXTRA_REQUEST_PROMOTED = "android.requestPromotedOngoing"

    /**
     * (0.22) The notification as a Live Update: Android's own template (Android promotes no custom view). Its title is
     * the countdown, written by Minhad in the app's own digits (Android's chronometer writes the phone's: Arabic-Indic
     * on the owner's Arabic Galaxy with Western digits chosen in Minhad, and small, in the card's header); the prayer
     * and its time below, then the place and the Hijri date. The chip in the status bar shows the same countdown
     * ([Notification.Builder.setShortCriticalText]); the ticker writes it again every second while the screen is on.
     *
     * (0.35, the owner's photo of his Now Bar, 7 December 2026: his Galaxy's lock screen, One UI 8, Android 16, the phone
     * in Arabic, Minhad in Arabic with Western digits: "this is the little thing, the timer I see on my lock screen. Is
     * there any way to optimize this lock screen timer thing so it looks right?") Samsung's Now Bar, the narrow pill at the
     * foot of the lock screen (about 120 dp for its text beside Minhad's icon), shows a Live Update's TITLE on its first
     * line and the chip's text ([Notification.Builder.setShortCriticalText]) on its second, smaller. With the countdown in
     * the title it read «الفجر...  −6:45:33» over «−6:45:33»: the countdown twice, and the prayer cut with dots (its time
     * did not fit beside the countdown). Now the title is the prayer and its time only, «الفجر 5:24 ص», fitted to the Now
     * Bar's line where Samsung's is the phone ([titleFits]; the AM/PM its prayer implies left out first, then the time,
     * never the name: [fitTitle]); the countdown is the chip's text (the status bar's chip and the Now Bar's second line,
     * as before) and, in the shade's card, opens the second line ("−6:45:33  ·  the place", [secondLine]) and the expanded
     * text (the countdown, then the place, then the date), first in the text, so Android's dots at a line's end never fall
     * in it. On every Android 16 phone, not only Samsung's: Android's own shade shows the title and the second line both
     * (its card has the room the countdown needs, collapsed and expanded), its status-bar chip the chip's text.
     */
    internal fun buildLive(ctx: Context, app: Context, c: Content, now: Instant, f: Formatter, seconds: Boolean = true,
                           nowBar: Boolean = CountdownFit.samsung() && locked(app)): android.app.Notification {
        val count = countText(c, now, f, seconds)
        val lineFits = lineFits(ctx)
        val first: CharSequence; val form: Int; val second: String; val big: List<String>
        if (nowBar) {
            // (0.35, the owner's Now Bar) On a locked Galaxy the title is also the Now Bar's first line: the prayer and its
            // time only, the countdown the chip's text (its second line) and, in the shade, the second line's start.
            // (0.27 review) What the first line leaves out whole (never cut) opens the second.
            val t = liveTitle(ctx, c); first = t.first; form = t.second
            val moved = if (form >= TITLE_NAME_ONLY) c.time else null
            // (0.28) The second line too is one line that Android ends with dots: it says as much as fits, never cut;
            // expanded, everything, each on its own line. The form chosen for the countdown at its longest in its period,
            // its digits the widest, so that it does not change from one second to the next.
            second = secondLine(count, moved, c.place, c.place?.let(::shortPlace), c.hijri, lineFits,
                sizing = CountdownFit.widest(longestText(c, now, f, seconds), linePaint(ctx)))
            big = listOfNotNull(countLine(count, ""), moved, c.place, hijriFor(c.hijri) { lineFits(it) })
        } else {
            // (The owner, 10 December 2026, his photo labelled "THIS IS WHAT I WANT" beside two of 0.36's: "the notification
            // layout is still wrong ... Fix it, totally fix it.") In the shade, his layout of 29 November: the countdown and
            // the prayer with its time on the first line, «−1:39:09  العصر 3:09 م», then the place, then the date. 0.35 had
            // moved the countdown to a line of its own for the Now Bar, and the shade lost his layout: now the Now Bar's
            // form is used only while the phone is locked (Samsung's Now Bar is on the lock screen), and the shade's
            // whenever it is not; the ticker writes the notification again within a second of the phone being unlocked
            // (StatusCountdownService: USER_PRESENT).
            val t = shadeTitle(ctx, app, c, now, f, seconds); first = t.first; form = t.second
            val moved = when { form == SHADE_COUNT_ONLY -> "${c.prayer} ${c.time}"; form >= SHADE_NAME_ONLY -> c.time; else -> null }
            second = shadeLine(moved, c.place, c.place?.let(::shortPlace), c.hijri, lineFits)
            big = listOfNotNull(moved, c.place, hijriFor(c.hijri) { lineFits(it) })
        }
        val open = openIntent(app)
        val n = NotificationCompat.Builder(app, CHANNEL)
            // (0.27, the owner: "Minhad's icon beside the timer ... should be on ... don't put a feature to remove the icon".)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFB4883A.toInt())
            // (0.22.2, the owner: more compact) The prayer, its time and the countdown on one line, each kept whole
            // and in its own direction: in a right-to-left shade the prayer stands on the right, the countdown on the
            // left; in a left-to-right one the other way round. Then the place and the Hijri date.
            // (0.35, the owner's Now Bar) The prayer and its time; the countdown opens the second line.
            .setContentTitle(first)
            .setContentText(second)
            // (0.31: "1448 AH" never broken over two lines here either, as in Minhad's own notification; 0.33 review: and
            // where the date does not fit one line whole, without its "AH", rather than the era on a line of its own.)
            // (0.35) The countdown first, on a line of its own, then what moved, the place and the date.
            .setStyle(NotificationCompat.BigTextStyle().bigText(big.joinToString("\n")))
            .setShowWhen(false)
            // (0.31) Where the line shows the time without its AM/PM (TITLE_BARE), the time is spoken whole from the line
            // itself (a TtsSpan, fitTitle) and the notification's ticker text, which accessibility services read, says it
            // whole too. (0.35) And where the time left the line for the second.
            .apply { if (if (nowBar) form >= TITLE_BARE else form >= SHADE_BARE) setTicker("${c.prayer} ${c.time}") }
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setLocalOnly(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        // Asks Android to promote it, both ways Android 16 reads: the request in the extras (EXTRA_REQUEST_PROMOTED_ONGOING,
        // public since Android 16's 36.1), and the promoted flag (which Android clears again if it does not promote the
        // notification: the user's switch for Minhad in Android's settings, a phone maker's own rules). The chip's text:
        // the countdown with its sign (chipText; 0.35: also the Now Bar's second line on a Galaxy).
        n.extras.putBoolean(EXTRA_REQUEST_PROMOTED, true)
        if (android.os.Build.VERSION.SDK_INT >= 36) {
            n.flags = n.flags or android.app.Notification.FLAG_PROMOTED_ONGOING
            val b = android.app.Notification.Builder.recoverBuilder(app, n)
            b.setShortCriticalText(chipText(count))
            return b.build()
                .also { it.flags = it.flags or android.app.Notification.FLAG_PROMOTED_ONGOING; it.extras.putBoolean(EXTRA_REQUEST_PROMOTED, true) }
        }
        return n
    }

    /**
     * (0.33) The Live Update's first line and its form ([fitTitle]), the form chosen for the countdown as it reads at its
     * longest in its period with every digit the widest of its set in the line's font, so it is the same
     * every second whatever the phone's digits measure. Until 0.32 it was chosen for the countdown of that second: with a
     * font whose digits differ in width (the owner's screenshot draws "1" narrower than "4"), a line at the edge of its
     * room fitted with some digits and not with others, and the prayer's time moved between the first line and the second
     * from one second to the next (the owner, 30 November 2026: "the notification layout is still changing").
     *
     * (0.35, the owner's Now Bar: [buildLive]) The first line no longer holds the countdown: the prayer and its time only,
     * so it is the same all through the countdown's period by itself. (The second line, which now opens with the
     * countdown, is chosen as 0.33 chose this one: [secondLine].)
     */
    internal fun liveTitle(ctx: Context, c: Content, fits: (CharSequence) -> Boolean = titleFits(ctx)): Pair<CharSequence, Int> {
        // (Round 11, the owner, 9 December 2026: "the prayer time is a longer name, it changes the layout") One form for
        // every prayer line of today and tomorrow ([Content.week]), the one the longest needs, each measured with its
        // digits the widest of their set: "Fajr 5:30 AM" no longer keeps its AM where "Maghrib 5:33" has lost its PM, and
        // the time is beside the name for every prayer or for none.
        val paint = titlePaint(ctx)
        val wide: (CharSequence) -> Boolean = { fits(CountdownFit.widest(it.toString(), paint)) }
        val from = (c.week + Titled(c.prayer, c.time, c.event)).maxOf { fitTitle(it.name, it.time, wide, it.prayer).second }
        return fitTitle(c.prayer, c.time, wide, c.event, from)
    }

    /** Whether the phone is locked (its lock screen, where Samsung's Now Bar is, is showing). */
    internal var locked: (Context) -> Boolean = { context ->
        runCatching { context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)
    }

    /**
     * (The owner, 10 December 2026: [buildLive]) The shade's first line, as the owner wants it always: the countdown and
     * the prayer with its time, «−1:39:09  العصر 3:09 م» / "−1:39:09  Asr 3:09 PM" (0.33's forms, [shadeForms]), the first
     * form that fits the shade's card ([shadeFits]: the card, not the Now Bar), chosen as 0.33 chose it with the countdown
     * at its longest and its digits the widest, and (round 11) one form for every prayer line of today and tomorrow, so the
     * layout is the same every second and for every prayer.
     */
    internal fun shadeTitle(ctx: Context, app: Context, c: Content, now: Instant, f: Formatter, seconds: Boolean,
                            fits: (CharSequence) -> Boolean = shadeFits(ctx), rtl: Boolean = shadeRtl(app)): Pair<CharSequence, Int> {
        val longest = CountdownFit.widest(longestText(c, now, f, seconds), titlePaint(ctx))
        val fitsAt = { name: String, time: String, prayer: com.noor.prayer.Prayer? ->
            val forms = shadeForms(name, time, longest, rtl, prayer)
            (0 until SHADE_COUNT_ONLY).firstOrNull { forms[it]?.let(fits) == true } ?: SHADE_COUNT_ONLY
        }
        val from = (c.week + Titled(c.prayer, c.time, c.event)).maxOf { fitsAt(it.name, it.time, it.prayer) }
        val shown = shadeForms(c.prayer, c.time, countText(c, now, f, seconds), rtl, c.event)
        val measured = shadeForms(c.prayer, c.time, longest, rtl, c.event)
        // From the form every line can take; where none from there applies to this line (a time whose AM/PM its prayer does
        // not imply), the nearest before it that fits, rather than its name alone.
        val i = (from until SHADE_COUNT_ONLY).firstOrNull { measured[it]?.let(fits) == true }
            ?: (minOf(from, SHADE_COUNT_ONLY) - 1 downTo 0).firstOrNull { measured[it]?.let(fits) == true } ?: SHADE_COUNT_ONLY
        return shown[i]!! to i
    }

    /** The shade's first-line forms, by number (null: a form that does not apply); the last, [SHADE_COUNT_ONLY], the countdown alone. */
    internal fun shadeForms(name: String, time: String, countdown: String, rtl: Boolean, prayer: com.noor.prayer.Prayer?): List<CharSequence?> {
        val nb = time.replace(' ', '\u202F')
        // A prayer in Latin letters: the countdown, first in the text, drawn at the line's far end in a right-to-left shade
        // (LRM), the prayer embedded left to right. A prayer in Arabic: a right-to-left line (RLM), the countdown on the
        // right, read first, the prayer on its left (0.33's forms, drawn right on the owner's Galaxy).
        val arabic = rightToLeft(name)
        val mark = if (rtl && !arabic) "\u200E" else "\u200F"
        val line = { cd: String, gap: String, p: String ->
            if (arabic) "$mark${ltr(cd)}$mark$gap$p" else "$mark${ltr(cd)}$mark$gap\u202A$p\u202C"
        }
        val bare = impliedMarkerDropped(time, prayer, arabic)
        return listOf(
            null, null,
            line(countdown, "\u2002", "$name $time"),
            line(countdown, "\u2009\u2009", "$name\u2009$nb"),
            line(countdown, "\u2009", "$name\u2009$nb"),
            null,
            bare?.let { spoken(line(countdown, "\u2002", "$name\u2009$it"), it, time) },
            bare?.takeIf { arabic || rtl }?.let { spoken(line(countdown, "\u2009\u2009", "$name\u2009$it"), it, time) },
            line(countdown, "\u2003", name),
            line(countdown, "\u2009\u2009", name),
            "$mark${ltr(countdown)}",
        )
    }
    /** The shade's form without the AM/PM its prayer implies. */
    internal const val SHADE_BARE = 6
    /** The shade's form with the name alone (its time on the second line). */
    internal const val SHADE_NAME_ONLY = 8
    /** The countdown alone (the prayer and its time on the second line). */
    internal const val SHADE_COUNT_ONLY = 10

    /** Whether a first line fits the shade's card (as [titleFits], without the Now Bar's narrower line). */
    internal fun shadeFits(ctx: Context, screenWidthPx: Int = ctx.resources.displayMetrics.widthPixels,
                           samsung: Boolean = CountdownFit.samsung()): (CharSequence) -> Boolean {
        val dm = ctx.resources.displayMetrics
        val paint = titlePaint(ctx)
        val avail = (screenWidthPx - (if (samsung) ONE_UI_LIVE_DP else 140f) * dm.density) * LIVE_MARGIN
        return { text -> android.text.Layout.getDesiredWidth(text.toString(), paint) <= avail }
    }

    /** The shade's second line: what moved from the first, then the place, then the date, as much as fits whole (0.33's). */
    internal fun shadeLine(moved: String?, place: String?, short: String?, hijri: String, fits: (CharSequence) -> Boolean): String {
        val sep = "  ·  "
        val day = CountdownFit.withoutYear(com.noor.shared.CoreWords.withoutEra(hijri))
        val forms = listOfNotNull(
            listOfNotNull(moved, place, hijri), short?.let { listOfNotNull(moved, it, hijri) }, short?.let { listOfNotNull(moved, it, day) },
            short?.let { listOfNotNull(moved, it) }, listOfNotNull(moved, hijri), listOfNotNull(moved ?: hijri),
        ).map { CountdownFit.joined(it, sep, CountdownFit.rightToLeft(hijri)) }.distinct()
        return forms.firstOrNull(fits) ?: forms.last()
    }

    /**
     * The chip's text: the countdown with its sign, "−1:03:32" before a prayer and "+15:21" after it (0.22.2, the owner:
     * 0.22.1 left the minus out), in the app's own digits whatever the phone's language, kept left to right ([ltr]).
     * (0.35) Samsung's Now Bar shows it as its second line, under the title.
     */
    internal fun chipText(countdown: String): String = ltr(countdown)

    /**
     * (0.22.2) A countdown kept left to right inside right-to-left text: the owner's Galaxy, its system in Arabic, wrote
     * "2:08:17−" (the shade lays a notification out right to left, and the sign went to the far end). Isolated (LRI ..
     * PDI, with a left-to-right mark inside for text engines that skip isolates), the sign stays before the digits and
     * the line keeps the shade's own direction and alignment.
     */
    internal fun ltr(text: String): String = "\u2066\u200E$text\u2069"

    /**
     * The Live Update's first line and its form, made to fit.
     *
     * History (0.22.3 to 0.34: the first line held the countdown too). (0.22.3) The Live Update's first line, made to fit
     * (the owner's Galaxy cut "Maghrib · 5:34 PM  −1:46:17" to "−1:…": a notification's title is one line and Android ends
     * it with dots). Nothing is taken out and the order on screen stays (the prayer, its time, the countdown): only the
     * spacing tightens, step by step, until [fits] says the line fits: the roomy form; one gap; no dot between the name
     * and the time; narrow spaces. (Until 0.26, where none fit, the seconds went.)
     *
     * (0.27, the owner, 28 November: the seconds shown as dots again, "−1:41:…".) Two causes, both fixed. 0.22.3 measured
     * the line with its AM/PM and seconds made smaller, but Android removes every size span from a notification's texts
     * (Notification.safeCharSequence, removeTextSizeSpans, Android 12 and later): the shade drew them full size, wider
     * than measured. And Android shortens a title at its end, which was the countdown. Now the line is measured as it is
     * drawn, and the countdown comes first in the text, with a direction mark that keeps it at the line's far end (on
     * the right in a left-to-right shade; on the left in a right-to-left one, as before; an Arabic prayer's line is right
     * to left in either shade, its countdown on the right, read first): where the line is still too long for the shade (a
     * maker's wider font, a narrower card than measured), the prayer's time is shortened ("Maghrib · 5:3…"), never the
     * countdown. So the seconds are never taken out any more.
     *
     * (0.27 review: "Maghrib · 5:…" was still a cut time.) Where no spacing of the whole line fits, the time is left out
     * whole, "−1:41:23  Maghrib", and where the name does not fit beside the countdown either, the countdown stands alone:
     * nothing on the line is ever cut, and what it leaves out opens the second line ([buildLive]). The shade can still
     * shorten a line where it has less room than [fits] measures.
     *
     * (0.31, the owner, 29 November 2026, two photos of his Galaxy, its system in Arabic: Minhad in Arabic read
     * "−1:39:09  العصر 3:09 م" on one line, then the place and the date; in English "−1:39:35  Asr", then "3:09 PM" on a
     * line of its own: "Why do you have to put 3:09 PM under Asr? It should be beside it, just like the Arabic one".) The
     * English line is a few dp wider than the Arabic one ("PM", two capitals, about 24 dp at 16 sp, where Arabic writes one
     * letter, "م", 8 dp; "Asr" is only 10 dp narrower than "العصر"), and the room he has is about where the two meet.
     * Android draws this line at its own fixed size (it cannot be made smaller: Android removes size spans), so what Minhad
     * can do is close it up further before the time leaves the line.
     *
     * (0.31) Last, before the time leaves the line ([TITLE_BARE]): the time without its AM/PM ("Maghrib 5:32"), where the
     * [prayer] says which half of the day it is in, as it always does for the 12-hour time of an English prayer: Fajr and
     * Shuruq in the morning (AM), Dhuhr, Asr, Maghrib and Isha after noon (PM). Only where the marker is the one the prayer
     * implies, and never in the hour after midnight ("12:30 AM"): an Isha after midnight (high latitudes, "12:30 AM"), a
     * Maghrib after midnight in a polar summer, or a Dhuhr before noon ("11:58 AM"; 0.35: no longer) keep their marker, and there the time
     * leaves the line whole as before. A 24-hour time never takes this form. The time is still spoken whole: the shortened
     * time carries a TtsSpan with the full time (screen readers read it), and [buildLive] sets the full time as the
     * notification's ticker text.
     *
     * (0.33, the owner, 30 November 2026, two screenshots of his Galaxy: "The prayer name should be beside the prayer time.
     * This screenshot has the layout i want always (both for arabic and english)": «العصر 3:09 م» beside the countdown, then
     * the place, then the date; not «الفجر» with «5:25 ص» on a line of its own.) The room is now estimated from his
     * screenshots ([ONE_UI_LIVE_DP]), and before the time leaves the line an Arabic 12-hour time also loses the marker its
     * prayer implies («العصر 3:09»), then the gaps narrow ([TITLE_BARE_TIGHT]). (0.33 design review: no "5:25AM", the AM/PM
     * never joined to the time.)
     *
     * (0.35, the owner's photo of his Now Bar, [buildLive].) The countdown has left this line: it is the prayer and its
     * time, «الفجر 5:24 ص» / "Fajr 5:24 AM", the first of these forms that [fits] (on a Galaxy, the Now Bar's line:
     * [titleFits]): the name and its time ([TITLE_FIRST]); a thin space after the name and a narrow no-break space in the
     * time ([TITLE_TIGHT]); the time without the AM/PM its prayer implies, as 0.31 and 0.33 left it out, the full time
     * spoken ([TITLE_BARE], then [TITLE_BARE_TIGHT]); the name alone ([TITLE_NAME_ONLY]), its time then on the second line
     * after the countdown. The name is never cut by Minhad, and never left out. Each form begins with a mark of its own
     * language's direction (RLM for an Arabic name, LRM for a Latin one), so it is laid out in its own order in either
     * shade. (The forms are numbered afresh, 0 to 4; until 0.34 they were 2 to 10, the countdown alone the last.)
     */
    internal fun fitTitle(name: String, time: String, fits: (CharSequence) -> Boolean, prayer: com.noor.prayer.Prayer? = null, from: Int = TITLE_FIRST): Pair<CharSequence, Int> {
        val forms = titleForms(name, time, prayer)
        // (Round 11) From the form [from] on (the one every prayer line can take); where none from there applies to this
        // line (a time whose AM/PM its prayer does not imply), the nearest before it that fits, rather than its name alone.
        val i = (from until TITLE_NAME_ONLY).firstOrNull { forms[it]?.let(fits) == true }
            ?: (minOf(from, TITLE_NAME_ONLY) - 1 downTo 0).firstOrNull { forms[it]?.let(fits) == true } ?: TITLE_NAME_ONLY
        return forms[i]!! to i
    }

    /** [fitTitle]'s forms, by number (null: a form that does not apply); the last, [TITLE_NAME_ONLY], the name alone. */
    private fun titleForms(name: String, time: String, prayer: com.noor.prayer.Prayer?): List<CharSequence?> {
        val arabic = rightToLeft(name)
        val mark = if (arabic) "\u200F" else "\u200E"
        val nb = time.replace(' ', '\u202F')
        val bare = impliedMarkerDropped(time, prayer, arabic)
        return listOf(
            "$mark$name $time",
            "$mark$name\u2009$nb",
            bare?.let { spoken("$mark$name $it", it, time) },
            bare?.let { spoken("$mark$name\u2009$it", it, time) },
            "$mark$name",
        )
    }

    /** [text] with a TtsSpan over [bare] (the time shortened on the line) that speaks the full [time]. */
    private fun spoken(text: String, bare: String, time: String): CharSequence {
        val at = text.lastIndexOf(bare)
        return android.text.SpannableString(text).apply {
            setSpan(android.text.style.TtsSpan.TextBuilder(time).build(), at, at + bare.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * (0.31) [time] without its AM/PM where [prayer] implies it (an English 12-hour time: "5:32 PM" of Maghrib is "5:32");
     * null where the marker is not the one the prayer implies, in the hour after midnight, for a 24-hour time or no prayer
     * known. (0.33) An Arabic 12-hour time too ([arabic]: its markers ص and م, "3:09 م" of Asr is "3:09"), the last step
     * before the time would leave the line (the owner: the name beside the time, always).
     *
     * (0.35, the owner's Now Bar) Dhuhr's marker either way: Dhuhr is at midday, so its 12-hour time cannot be read as the
     * night's whichever its marker ("Dhuhr 11:58" is before noon, "Dhuhr 12:05" after it). Until 0.35 a Dhuhr before noon
     * kept its AM ("11:58 AM": the prayer implied PM), and in the Now Bar's narrow line London's winter Dhuhr, "Dhuhr 11:58
     * AM", would have lost its time.
     */
    internal fun impliedMarkerDropped(time: String, prayer: com.noor.prayer.Prayer?, arabic: Boolean): String? {
        if (prayer == null) return null
        if (prayer == com.noor.prayer.Prayer.DHUHR) {
            val clock = time.substringBefore(' ')
            val markers = if (arabic) listOf("\u0635", "\u0645") else listOf("AM", "PM")
            if (clock.isNotEmpty() && markers.any { time == "$clock $it" }) return clock
        }
        val morning = prayer == com.noor.prayer.Prayer.FAJR || prayer == com.noor.prayer.Prayer.SHURUQ
        val implied = if (arabic) (if (morning) "\u0635" else "\u0645") else (if (morning) "AM" else "PM")
        val clock = time.substringBefore(' ')
        if (!time.endsWith(" $implied") || clock.isEmpty() || clock.length + 1 + implied.length != time.length) return null
        if (morning && (clock.startsWith("12:") || clock.startsWith("\u0661\u0662:"))) return null
        return clock
    }

    /** (0.35) [fitTitle]'s forms: the prayer and its time. */
    internal const val TITLE_FIRST = 0
    /** A thin space after the name, a narrow no-break space in the time. */
    internal const val TITLE_TIGHT = 1
    /** The time without the AM/PM its prayer implies (spoken whole). */
    internal const val TITLE_BARE = 2
    /** The same, a thin space after the name. */
    internal const val TITLE_BARE_TIGHT = 3
    /** The name alone (its time on the second line, after the countdown). */
    internal const val TITLE_NAME_ONLY = 4

    /** Whether [text]'s first letter with a direction is right to left (Arabic). */
    private fun rightToLeft(text: String): Boolean = text.firstNotNullOfOrNull { ch ->
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> false
            else -> null
        }
    } ?: false

    /**
     * (0.27) Whether the shade lays notifications out right to left: the phone's own language's direction (SystemUI's,
     * not the app's); replaceable in tests.
     */
    internal var shadeRtl: (Context) -> Boolean = { context ->
        android.text.TextUtils.getLayoutDirectionFromLocale(systemLocale(context)) == android.view.View.LAYOUT_DIRECTION_RTL
    }

    /**
     * Whether a title line fits on one line of the shade, measured as the shade draws a notification's title: its own
     * text appearance (at least 16 sp, with the phone's font scale), in bold to be safe, across the width the card leaves
     * it (the screen less the shade's margins, the card's padding and the icons), with a margin for the maker's own
     * font ([LIVE_MARGIN]). On Android's own shade 140 dp, from its dimensions (16 dp each side, 52 dp before the content, 56 dp for the
     * expand button). On One UI: 0.22.3 measured 133 dp on the owner's Galaxy, but on 28 November his Galaxy cut a line
     * 215 dp long (as drawn, in Roboto bold at 16 sp) on its 411 dp screen, so a Live Update's title has less than about
     * 222 dp there now (his screenshot shows Minhad's icon at the card's end as well): 189 dp. (0.27) Measured on the plain
     * text, as Android draws it (no size spans: Android removes them).
     *
     * (0.33) Recalibrated from the owner's two screenshots of 29 and 30 November 2026 ([ONE_UI_LIVE_DP]): 189 dp was far too
     * much, and with 0.33's choice for the longest countdown with the widest digits it would have sent the prayer's time to
     * a line of its own on his phone nearly always, the form he does not want.
     *
     * (0.35, the owner's photo of his Now Bar, [buildLive]) On a Galaxy the title is also the first line of the Now Bar, the
     * pill at the foot of the lock screen, which is narrower than the shade's card: the room is the smaller of the two
     * ([NOW_BAR_DP]), so that the prayer and its time are not cut there either where they can be made to fit.
     */
    internal fun titleFits(ctx: Context, screenWidthPx: Int = ctx.resources.displayMetrics.widthPixels,
                           samsung: Boolean = CountdownFit.samsung()): (CharSequence) -> Boolean {
        val dm = ctx.resources.displayMetrics
        val paint = titlePaint(ctx)
        val shade = screenWidthPx - (if (samsung) ONE_UI_LIVE_DP else 140f) * dm.density
        val avail = (if (samsung) minOf(shade, NOW_BAR_DP * dm.density) else shade) * LIVE_MARGIN
        return { text -> android.text.Layout.getDesiredWidth(text.toString(), paint) <= avail }
    }

    /**
     * (0.35) The width One UI's Now Bar gives a Live Update's first line, in dp as Minhad measures it ([titlePaint], before
     * [LIVE_MARGIN]): about 120 dp beside Minhad's icon, from the owner's photo of his lock screen (7 December 2026, One UI
     * 8): «الفجر...  −6:45:33» filled it, the prayer cut after its name. Not measured on the phone itself: an estimate
     * from one photo; the forms of the first line ([fitTitle]) fall back step by step where it is narrower.
     */
    internal const val NOW_BAR_DP = 120f

    /**
     * (0.33) What One UI's Live Update card leaves out of the screen's width for its lines, in dp as Minhad measures them
     * (its paint: 16 sp bold with the phone's font scale). Measured on the owner's two screenshots (1080 px wide; One UI 8,
     * Arabic): the card from 37 to 1042 px, Minhad's icon and its gap at its right end, the title's text from 824 px
     * leftwards, room to about 77 px (the card's padding, as on its right; 0.22.3 measured a title cut by One UI's dots at
     * 278 dp of a 411 dp screen: 731 px). Of that room, 731 px, his wanted line "−1:39:09  العصر 3:09 م" used 536 px.
     * Minhad's own measure of a line, compared with One UI's drawing of it, is known from what 0.31 and 0.32 chose on his
     * phone (Asr's line of 536 px drawn fitted the old estimate, Fajr's of about 560 px did not): 0.88 to 1.0 of the drawn
     * width, depending on whether his screen is 360 dp at the usual text size or 411 dp at a larger one. So the room, in
     * Minhad's measure, is the screen less 130 to 150 dp; 145 dp is used, and then [LIVE_MARGIN]: 4 to 12 % under the
     * room measured. (0.27 to 0.32 used 189 dp: One UI cut a line of 215 dp, as Minhad measures it at the usual text size,
     * and his screen was taken for 411 dp wide at that size. On a 360 dp screen that line gives 145 dp, as here; on a
     * 411 dp one his text is larger than usual, and the line was wider than measured.)
     */
    internal const val ONE_UI_LIVE_DP = 145f

    /** The paint a Live Update's title is measured with ([titleFits]): the template's size (16 sp at least), bold. */
    internal fun titlePaint(ctx: Context): android.text.TextPaint {
        val dm = ctx.resources.displayMetrics
        val a = ctx.obtainStyledAttributes(android.R.style.TextAppearance_Material_Notification_Title, intArrayOf(android.R.attr.textSize))
        val size = a.getDimension(0, 16f * dm.scaledDensity).let { maxOf(it, 16f * dm.scaledDensity) }
        a.recycle()
        return android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; typeface = CountdownFit.font ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
    }

    /**
     * (0.28) The Live Update's second line: the first of these that fits whole ([fits]): what moved from the first line
     * ([moved]: the prayer's time, or the prayer and its time), the place and the Hijri date; the place by its own name
     * ([short]); (0.33 review, as Minhad's own collapsed line, CountdownFit.line: the place before the date, in the owner's
     * order) the place's own name with the date without its year; the place's own name alone; without the place; what moved
     * alone. (Until 0.33 the date alone came before the place alone.) The expanded notification gives everything, each on
     * its own line. Where even the shortest does not fit (a very large font on a small phone), the shortest is shown.
     *
     * (0.35, the owner's Now Bar, [buildLive]) Each form opens with the countdown [count] ([countLine]: "−6:45:33  ·  Dubai"),
     * first in the text, so where the shade has less room than measured its dots fall at the line's end, never in the
     * countdown. The form is chosen with [sizing] in the countdown's place (the countdown at its longest in its period, its
     * digits the widest: [longestText], CountdownFit.widest), so it is the same every second; the line shown holds [count].
     * With the countdown taking its share of the line, two shorter forms come last: the date without its year, then what
     * moved alone (the countdown alone where nothing moved), rather than a date cut by Android's dots.
     */
    internal fun secondLine(count: String, moved: String?, place: String?, short: String?, hijri: String, fits: (CharSequence) -> Boolean,
                            sizing: String = count): String {
        val sep = "  ·  "
        val day = CountdownFit.withoutYear(com.noor.shared.CoreWords.withoutEra(hijri))
        val forms = listOfNotNull(
            listOfNotNull(moved, place, hijri), short?.let { listOfNotNull(moved, it, hijri) }, short?.let { listOfNotNull(moved, it, day) },
            short?.let { listOfNotNull(moved, it) }, listOfNotNull(moved, hijri), listOfNotNull(moved, day), listOfNotNull(moved),
        ).map { CountdownFit.joined(it, sep, CountdownFit.rightToLeft(hijri)) }.distinct()
        return countLine(count, forms.firstOrNull { fits(countLine(sizing, it)) } ?: forms.last())
    }

    /**
     * (0.35) [count] kept left to right ([ltr]) at the start of a line, then [rest] after a dot: "−6:45:33  ·  Dubai". A mark
     * of [rest]'s own direction before the countdown sets the line's: an Arabic line is right to left, its countdown on the
     * right, read first; a Latin one left to right, its countdown on the left; in either direction of the shade.
     */
    internal fun countLine(count: String, rest: String): String {
        if (rest.isEmpty()) return ltr(count)
        val mark = if (rightToLeft(rest)) "\u200F" else "\u200E"
        return "$mark${ltr(count)}  ·  $rest"
    }

    /**
     * (0.28) Whether a second line fits on one line of the shade: as [titleFits], at the template's text size (14 sp at
     * least, regular). (0.35: the shade's card only; the Now Bar's second line is the chip's text.)
     */
    internal fun lineFits(ctx: Context, screenWidthPx: Int = ctx.resources.displayMetrics.widthPixels,
                          samsung: Boolean = CountdownFit.samsung()): (CharSequence) -> Boolean {
        val dm = ctx.resources.displayMetrics
        val paint = linePaint(ctx)
        val avail = (screenWidthPx - (if (samsung) ONE_UI_LIVE_DP else 140f) * dm.density) * LIVE_MARGIN
        return { text -> android.text.Layout.getDesiredWidth(text.toString(), paint) <= avail }
    }

    /** The paint a Live Update's second line is measured with ([lineFits]): the template's size (14 sp at least), regular. */
    internal fun linePaint(ctx: Context): android.text.TextPaint {
        val dm = ctx.resources.displayMetrics
        val a = ctx.obtainStyledAttributes(android.R.style.TextAppearance_Material_Notification, intArrayOf(android.R.attr.textSize))
        val size = a.getDimension(0, 14f * dm.scaledDensity).let { maxOf(it, 14f * dm.scaledDensity) }
        a.recycle()
        return android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = size; CountdownFit.font?.let { typeface = it } }
    }

    /**
     * (0.28) The share of the estimated width a Live Update's line may take: a maker's font a little wider than measured,
     * or a card a little narrower, must not cut it (0.27 kept 3 %; the owner's line of 215 dp was cut where the room was
     * estimated at about 215 dp).
     */
    internal const val LIVE_MARGIN = 0.94f

    /**
     * (0.22.3) The place with its city, as the widgets write it: "Umm Suqeim Second, Dubai" (the owner). The city is the
     * first part of the place's context that is not the area itself, in the app's language; nothing is added where the
     * name already holds a comma or there is no context.
     */
    internal fun withCity(area: String?, place: com.noor.app.data.ResolvedPlace?, arabic: Boolean, lang: com.noor.prayer.text.Lang? = null): String? {
        if (area == null || area.contains(',') || area.contains('\u060C')) return area
        // (0.35) In the nine: the context in that language (none rather than an English one beside a name in it).
        val other = lang?.takeIf { it != com.noor.prayer.text.Langs.EN && it != com.noor.prayer.text.Langs.AR }
        // (0.35) The context as the screens show it (ResolvedPlace.context: in the name's script only, the owner's rule).
        val context = place?.context(other ?: if (arabic) com.noor.prayer.text.Langs.AR else com.noor.prayer.text.Langs.EN) ?: return area
        val city = context.split(',', '\u060C').map { it.trim() }.firstOrNull { it.isNotEmpty() && it != area } ?: return area
        // Never two scripts in one line ("Al Barsha First، دبي").
        if (!com.noor.prayer.geo.PlaceNaming.sameScript(area, city)) return area
        // (22 December 2026) The Arabic comma in every Arabic-script language (Urdu wrote "البرشاء, دبئی").
        return area + (if (arabic || lang?.script == com.noor.prayer.text.Script.ARABIC) "\u060C " else ", ") + city
    }

    /** A place's own name: the part before its first comma (Latin or Arabic), or the whole when it has none. */
    internal fun shortPlace(place: String): String = place.split(',', '\u060C').first().trim().ifEmpty { place }

    /**
     * The live countdown, ticked by Android itself on its own clock (elapsed time, which survives clock changes). It
     * always counts from the prayer's time: before it, Android writes the time left with its own minus sign ("−00:17");
     * after it, with our plus sign ("+04:12"). So if the rebuild at the prayer's time comes a moment late, the
     * countdown passes through "00:00" — never a wrong or doubled sign (a count-down with our own "−" would read
     * "−−00:01").
     */
    /**
     * (0.28) Gives the prayer's box and the countdown's box their shares of the row: a box's one weighted view is the share
     * 1/weightSum of it (LinearLayout.setWeightSum may be called through RemoteViews), its leftover towards the other box.
     */
    private fun share(v: RemoteViews, plan: CountdownFit.Plan) {
        weigh(v, R.id.status_prayer_box, 1f / plan.prayerShare)
        weigh(v, R.id.status_count_box, 1f / plan.countShare)
    }

    /**
     * Sets a box's weight sum, and has it laid out again. (0.33) LinearLayout.setWeightSum does not ask for a new layout,
     * and where the shade updates the notification by applying the new views onto those it shows (each second), a text
     * view of fixed size whose text changes does not either: the box kept the share it was first laid out with (at
     * midnight the date line kept yesterday's share until the shade inflated the notification again, and was drawn
     * smaller meanwhile). Its minimum height set to its default, 0, asks for one (View.setMinimumHeight always does).
     *
     * (0.33 code review: a crash fixed before release.) This first called View.setMinimumWidth, which Android lets a
     * RemoteViews call only from Android 12 (it is marked @RemotableViewMethod from API 31; checked with javap on Android's
     * own classes of 8.0 to 15). On Android 8 to 11 the shade would have refused the notification ("Bad notification
     * posted ... can't use method with RemoteViews"), and Android removes such a notification and stops the app: Minhad
     * would have been stopped at every rebuild. View.setMinimumHeight is remotable on every Android Minhad installs on
     * (API 26 and later) and asks for a layout the same way; the boxes' minimum height is 0 (their layouts set none), so
     * nothing else changes. RemoteViewsOldAndroidTest applies the notification and the widgets on Android 8.0 to 12.
     */
    private fun weigh(v: RemoteViews, box: Int, sum: Float) {
        v.setFloat(box, "setWeightSum", sum)
        v.setInt(box, "setMinimumHeight", 0)
    }

    private fun countdown(ctx: Context, app: Context, v: RemoteViews, c: Content, now: Instant, drawn: Formatter?, seconds: Boolean,
                          plan: CountdownFit.Plan, expanded: Boolean) {
        if (drawn != null) {
            v.setViewVisibility(R.id.status_countdown, android.view.View.GONE)
            v.setViewVisibility(R.id.status_countdown_text, android.view.View.VISIBLE)
            // (0.33) Written so that it is as wide every second, whatever the font's digits (CountdownFit.steady): its
            // autosized size, and so the whole row, stays as it is. Spoken as the plain countdown.
            val text = countText(c, now, drawn, seconds)
            val steady = CountdownFit.steady(ctx, text, longestText(c, now, drawn, seconds), expanded, shadeRtl(app))
            v.setTextViewText(R.id.status_countdown_text, steady.text)
            steady.paintFlags?.let { v.setInt(R.id.status_countdown_text, "setPaintFlags", it) }
            if (steady.uneven) {
                // With a font whose digits differ in width, the countdown's width matches its longest form to within a few 64ths of a pixel (glyph
                // advances are laid out in such steps); where its share of the row is within that of a size step, the
                // shade's autosizing could still take one size and then the next. Its height is held to its planned size
                // (a padding above it, its text at the row's foot), a little under it, so the row's width is never what
                // decides its size where the shade is as wide as estimated or wider.
                v.setViewPadding(R.id.status_countdown_text, 0, CountdownFit.heightCap(ctx, plan, expanded), 0, 0)
            }
            v.setContentDescription(R.id.status_countdown_text, text)
            return
        }
        v.setViewVisibility(R.id.status_countdown_text, android.view.View.GONE)
        v.setViewVisibility(R.id.status_countdown, android.view.View.VISIBLE)
        // (0.24) Before the prayer, Android's Chronometer drops the fraction of a second left (8:50:07.4 reads 8:50:07); a
        // base 999 ms later rounds it up, as Minhad counts (Countdowns.timeLeft), so it is the prayer's time less the clock's.
        val base = SystemClock.elapsedRealtime() + Duration.between(now, c.countAt).toMillis() + (if (c.elapsed) 0L else 999L)
        v.setChronometer(R.id.status_countdown, base, if (c.elapsed) "+%s" else null, true)
        v.setChronometerCountDown(R.id.status_countdown, false)
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.status_channel), NotificationManager.IMPORTANCE_LOW).apply {
            description = ctx.getString(R.string.status_channel_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        })
    }

    /** A context in the language [tag] ("ar", "en"), for the tester's page. */
    internal fun inLanguage(app: Context, tag: String): Context =
        app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(Locale(tag)) })

    /** The language chosen in Noor (or the device's), as AlertNotifications does for the alert categories. */
    private fun localized(app: Context, s: AppSettings): Context {
        val tag = s.language.tag.ifEmpty { null } ?: return app
        return app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(Locale(tag)) })
    }

    private fun pending(app: Context, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(app, REQUEST, Intent(app, StatusRefreshReceiver::class.java).setAction(ACTION_REFRESH), flag or PendingIntent.FLAG_IMMUTABLE)

    /** (25 December 2026) When the rebuild's alarm last armed is due (wall clock, ms); 0: this process has armed none, or took it back (a test: spent). */
    @Volatile internal var armedFor = 0L

    private fun armRefresh(app: Context, at: Instant) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(app, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        armedFor = at.toEpochMilli()
        // Non-waking (RTC): delivered at the time if the phone is awake, otherwise as soon as it wakes.
        // (0.32 bug hunt) Without "Alarms & reminders" (off for a new install since Android 14, and Minhad asks for it
        // only with the Adhan), a plain set() may come up to three quarters of the wait late: the notification counted
        // by Android's own timer, rebuilt only at the next prayer, ran on past Maghrib for an hour, never moving to
        // Isha. A window needs no permission: a minute asked, at most 10 minutes given (Android 12 and later).
        // (25 December 2026) Exact, and through the battery saver, which holds an idle app's ordinary alarms back: "+30:00"
        // ran on ([SpareMinute]).
        val exact = AlertScheduler.canScheduleExact(app) &&
            runCatching { SpareMinute.setExact(app, am, SpareMinute.Of.STATUS, at.toEpochMilli(), clock().toEpochMilli(), pi) }.isSuccess
        if (!exact) {
            runCatching { am.setWindow(AlarmManager.RTC, at.toEpochMilli(), REFRESH_WINDOW_MS, pi) }.onFailure { am.set(AlarmManager.RTC, at.toEpochMilli(), pi) }
            SpareMinute.none(app, am, SpareMinute.Of.STATUS)
        }
    }

    private fun cancelRefresh(app: Context) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        pending(app, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
        armedFor = 0L
        SpareMinute.none(app, am, SpareMinute.Of.STATUS)
    }

    /** Whether Android shows Minhad's notifications, this category included. */
    internal fun canShow(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val channel = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Is the notification showing right now? (For tests and the settings screen.) */
    fun isShowing(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.activeNotifications?.any { it.id == ID } == true
}

/** Its own update time, a restart, an app update, a clock, time-zone or language change: rebuild the notification. */
class StatusRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // (24 December 2026) Let go before the next ring, the rebuild going on (HeldBroadcast).
        val done = com.noor.alerts.HeldBroadcast.hold(app, goAsync())
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (com.noor.app.util.saysMinhadsLanguage(intent, app.packageName)) runCatching { com.noor.app.util.followAndroidsLanguage(app as NoorApplication) }
                StatusNotification.refresh(app)
            } catch (_: Exception) { } finally { done() }
        }
    }
}

/**
 * Ticks the notification each second while the screen is on, when Noor draws the countdown itself (0.9.8). Stops when
 * the screen goes off, when the notification is turned off, or when Android's own digits match Noor's again. At each
 * prayer, midnight or the end of a "+" period it asks for a full rebuild. It runs on a thread of its own (up to 0.18.1
 * it ran on the main thread, where building and posting the notification each second competed with the screen).
 */
/**
 * (0.22) Whether the phone really shows the countdown in the status bar. Android decides (the user can turn it off for
 * Minhad; a phone maker may add rules of its own: on the owner's Galaxy the first 0.22 showed no chip at all), and says
 * so in the notification it keeps: [android.app.Notification.FLAG_PROMOTED_ONGOING] stays only on a promoted one. A
 * moment after each Live Update is posted, Minhad looks; where it was not promoted, Minhad's own notification comes
 * back (its large countdown) and Live Updates are not tried again for a day, or until the user's switch, Android's
 * permission for Minhad or the app's version changes. [state] tells Settings what happened.
 */
internal object LivePromotion {
    enum class State { PROMOTED, NOT_ALLOWED, REFUSED }

    /** What the last look found (null: not looked yet in this run of the app). */
    val state = androidx.compose.runtime.mutableStateOf<State?>(null)
    private const val PREFS = "noor_status_live"
    private const val K_AT = "refused_at"
    private const val K_KEY = "refused_key"
    private const val RETRY_MS = 24 * 3600_000L
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** What a refusal is remembered against: a change of any of these tries again. */
    private fun key(app: Context): String = "${StatusNotification.promotedAllowed(app)}|" + runCatching {
        @Suppress("DEPRECATION") app.packageManager.getPackageInfo(app.packageName, 0).let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
    }.getOrDefault(0L)

    fun refused(app: Context): Boolean {
        val p = app.getSharedPreferences(PREFS, 0)
        val at = p.getLong(K_AT, 0L)
        val r = at > 0 && System.currentTimeMillis() - at < RETRY_MS && p.getString(K_KEY, null) == key(app)
        if (r && state.value == null) state.value = if (StatusNotification.promotedAllowed(app)) State.REFUSED else State.NOT_ALLOWED
        return r
    }

    /** Forgets a refusal (the user turned the switch on again): the next update tries a Live Update again. */
    fun retry(app: Context) { forget(app); state.value = null }

    /**
     * (0.33 bug hunt) Forgets a refusal only: the file also keeps the ticker's timing ([StatusTicker.loadTiming],
     * "early_ms", fine-tuned on the phone), which clear() wiped each time a Live Update was promoted or the switch turned
     * on again.
     */
    private fun forget(app: Context) {
        val p = app.getSharedPreferences(PREFS, 0)
        if (p.contains(K_AT) || p.contains(K_KEY)) p.edit().remove(K_AT).remove(K_KEY).apply()
    }

    /** A moment after a Live Update was posted: was it promoted? If not, Minhad's own notification comes back. */
    fun check(app: Context) {
        if (android.os.Build.VERSION.SDK_INT < 36) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            val nm = app.getSystemService(android.app.NotificationManager::class.java) ?: return@postDelayed
            val n = runCatching { nm.activeNotifications.firstOrNull { it.id == StatusNotification.ID } }.getOrNull()?.notification ?: return@postDelayed
            val promoted = n.flags and android.app.Notification.FLAG_PROMOTED_ONGOING != 0
            android.util.Log.i("NoorStatus", "Live Update promoted: $promoted (allowed for Minhad: ${StatusNotification.promotedAllowed(app)}, " +
                "promotable: ${runCatching { n.hasPromotableCharacteristics() }.getOrNull()})")
            if (promoted) { state.value = State.PROMOTED; forget(app); return@postDelayed }
            state.value = if (StatusNotification.promotedAllowed(app)) State.REFUSED else State.NOT_ALLOWED
            app.getSharedPreferences(PREFS, 0).edit().putLong(K_AT, System.currentTimeMillis()).putString(K_KEY, key(app)).apply()
            StatusNotification.refreshAsync(app)
        }, 1500L)
    }
}

internal object StatusTicker {
    internal val looper: android.os.Looper = android.os.HandlerThread("NoorStatusTicker").apply { start() }.looper
    private val handler = android.os.Handler(looper)
    @Volatile private var current: StatusNotification.Ticking? = null
    /** How many times it has redrawn the notification (for tests). */
    @Volatile internal var ticks = 0L
    /** Whether a redraw is waiting (never while the screen is off). */
    @Volatile internal var scheduled = false
    /** The moment the next notification is to be shown (wall clock, ms): the countdown's next change. */
    @Volatile private var boundary = 0L
    /** Built ahead of [boundary], waiting to be shown at it. */
    @Volatile private var ready: android.app.Notification? = null

    /**
     * (0.24) Built ahead, shown on the instant: until 0.23 the next second's notification was built only once that second
     * had begun, so building it and handing it to the shade put the chip a little behind the true countdown (the owner:
     * "off by a few milliseconds", one second behind the widget in a screenshot). Now it is built [LEAD_MS] before the
     * countdown changes, for the instant just after the change, and handed to Android [EARLY_MS] before it, the time the
     * shade takes to draw it.
     */
    private val tick = object : Runnable {
        override fun run() {
            scheduled = false
            val t = current ?: return
            val pm = t.app.getSystemService(android.os.PowerManager::class.java)
            if (pm?.isInteractive == false) { stop(); return }
            val at = Instant.ofEpochMilli(boundary + 1)
            val n = StatusNotification.prepare(t, at)
            if (n == null) { current = null; StatusNotification.refreshAsync(t.app); return }
            ready = n
            scheduled = true
            handler.postDelayed(show, maxOf(0L, boundary - EARLY_MS - System.currentTimeMillis()))
        }
    }

    private val show = object : Runnable {
        override fun run() {
            scheduled = false
            val t = current ?: return
            val n = ready ?: return
            ready = null
            StatusNotification.post(t, n)
            ticks++
            schedule(t)
        }
    }

    /** When the countdown next changes, after [now]: as its seconds (or, to the minute, its minutes) turn. */
    internal fun nextChange(c: StatusNotification.Content, now: Long, seconds: Boolean): Long {
        val unit = if (seconds) 1000L else 60_000L
        val ms = now - c.countAt.toEpochMilli()   // negative before the prayer
        // The seconds change where (now − countAt) is a whole second, before and after the prayer. The minutes, before
        // it, one second after the time left is a whole minute (it is rounded up: −8:50:00 holds through that second, then
        // −8:49:59); after it, where the time since reaches a whole minute.
        val at = if (!seconds && !c.elapsed) 1_000L else 0L
        val wait = unit - Math.floorMod(ms - at, unit)
        return now + wait
    }

    private fun schedule(t: StatusNotification.Ticking) {
        val now = System.currentTimeMillis()
        var b = nextChange(t.content, now, t.seconds)
        // Too close to build in time: the change after it (the one now is shown as it stands).
        if (b - LEAD_MS / 4 < now) b = nextChange(t.content, b + 1, t.seconds)
        boundary = b
        scheduled = true
        handler.postDelayed(tick, maxOf(0L, b - LEAD_MS - now))
    }

    /** How long before the change the notification is built (it takes a few hundredths of a second). */
    private val LEAD_MS get() = maxOf(300L, earlyMs + 250L)
    /**
     * How long before the change it is handed to Android, so that the shade, which takes a moment to draw it, shows it on
     * the second (0.23.2: 80 ms by default; 0.23.1's 12 ms still showed it a little late on the owner's Galaxy). Fine-tuned
     * on the phone in Testing → Notification tests (kept in the "noor_status_live" preferences).
     */
    @Volatile internal var earlyMs = 80L
    @Volatile private var timingLoaded = false
    private val EARLY_MS get() = earlyMs
    internal const val EARLY_DEFAULT = 80L

    fun loadTiming(app: Context) { earlyMs = app.getSharedPreferences("noor_status_live", 0).getLong("early_ms", EARLY_DEFAULT) }
    fun saveTiming(app: Context, ms: Long) { earlyMs = ms.coerceIn(-200L, 400L); app.getSharedPreferences("noor_status_live", 0).edit().putLong("early_ms", earlyMs).apply() }

    fun start(app: Context, t: StatusNotification.Ticking) {
        if (!timingLoaded) { timingLoaded = true; loadTiming(app) }
        handler.post {
            current = t
            handler.removeCallbacks(tick); handler.removeCallbacks(show); ready = null; scheduled = false
            val pm = app.getSystemService(android.os.PowerManager::class.java)
            if (pm?.isInteractive != false) schedule(t)
        }
    }

    fun stop() { handler.post { current = null; handler.removeCallbacks(tick); handler.removeCallbacks(show); ready = null; scheduled = false } }

    val running: Boolean get() = current != null
    /** What it is ticking (for tests and the tester's page). */
    internal val ticking: StatusNotification.Ticking? get() = current
}
