package com.noor.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.noor.alerts.AlertScheduler
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.geo.dayIn
import com.noor.prayer.geo.startIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** Every Minhad widget is kept up to date by [Widgets]; a widget's own update or resize just asks for a refresh. */
open class WidgetProvider : AppWidgetProvider() {
    // (0.33) What the system asks for it is always handed, even a picture it was handed before ([Widgets.again]).
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { Widgets.again(ids); Widgets.refreshFrom(this, context, systemUpdate = true) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) { Widgets.again(intArrayOf(id)); Widgets.refreshFrom(this, context) }
    override fun onDisabled(context: Context) = Widgets.refreshFrom(this, context)
    /** (0.23) A widget removed: its options go with it. */
    override fun onDeleted(context: Context, ids: IntArray) { WidgetOptionsStore.delete(context, ids); Widgets.forget(ids) }
    /**
     * (0.23) Restored from a backup with new ids: the options follow. (25 December 2026) And the home screen is told that
     * they are ready, as Android asks of an app (Android 11 and later): until then it may show a widget that has a settings
     * page as unfinished, to be tapped and set up again.
     */
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetOptionsStore.move(context, oldIds, newIds); Widgets.again(oldIds + newIds)
        val manager = AppWidgetManager.getInstance(context)
        for (id in newIds) runCatching { manager.updateAppWidgetOptions(id, Bundle().apply { putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true) }) }
    }
}

/**
 * The home-screen widgets (0.9.10; 0.23 six kinds with options): see [WidgetKind].
 *
 * - They say what the home screen and the notification say ([StatusNotification.content]): before a prayer, the time
 *   left (−); for 30 minutes after it, the time since it (+); then the next prayer. The countdown's seconds turn by
 *   themselves, in Minhad's digits (Android 12 and later; [WidgetRender.countdown]); its hours and minutes, the ring
 *   and the bar are redrawn as each minute turns, a partial update that leaves the rest (the sky picture) alone.
 * - They are rebuilt when what they show changes: at each prayer, at the end of a "+" period, at midnight, every 15
 *   minutes for the sky picture (the Sun moves, the weather changes), and when the place, the times, the settings or
 *   a widget's own options or size change. Those updates use non-waking alarms: a sleeping phone is never woken for
 *   them; they run as soon as it wakes, the only time a widget can be seen.
 * - Each widget has its own options ([WidgetOptionsStore], chosen in [WidgetConfigActivity]) and chooses its layout for
 *   its size on the screen. (0.24) On Android 12 and later the home screen gets a layout for each size it may give
 *   ([viewsFor]) and shows the one made for the size it really gives; every update is a full one, the minute's included
 *   (a partial update would not reach into such a map), built ahead and handed over on the change ([armNext]).
 */
object Widgets {
    private const val ACTION_REFRESH = "com.noor.app.WIDGET_REFRESH"
    private const val REQUEST = 7310
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()

    /** The time, for updates that do not say when they are for (a test sets its own). */
    internal var clock: () -> Instant = Instant::now

    /** [said]: the message that asks for the update, where it may say that Minhad's language was changed in Android. */
    internal fun refreshFrom(receiver: BroadcastReceiver, context: Context, aheadOf: Long = 0L, systemUpdate: Boolean = false, said: Intent? = null) {
        // (24 December 2026) Let go before the next ring, the update going on: the minute's update comes 0.9 s before the
        // minute and is held until just before it turns (ahead), the very moment an Adhan is due (HeldBroadcast).
        val done = com.noor.alerts.HeldBroadcast.hold(context, receiver.goAsync())
        val app = context.applicationContext
        scope.launch {
            try {
                com.noor.app.util.SlowForTest.widgetMs.takeIf { it > 0L }?.let { android.util.Log.i("NoorWidgets", "Update made $it ms slower (debug)"); kotlinx.coroutines.delay(it) }
                if (said != null && com.noor.app.util.saysMinhadsLanguage(said, app.packageName)) runCatching { com.noor.app.util.followAndroidsLanguage(app as NoorApplication) }
                if (aheadOf > 0L) ahead(app, aheadOf) else if (systemUpdate && restingOff(app)) Unit else refresh(app) }
            catch (e: Exception) { failed(app, e) }
            finally { done() }
        }
    }

    /**
     * (0.35 bug hunt C9) An update that failed (building a widget or the frame threw): the alarm it would have armed for
     * the next change is armed a minute on, so one failure is tried again then instead of leaving the widgets as they
     * were until Android's own half-hourly update.
     */
    private fun failed(app: Context, e: Exception) {
        timerError = e.toString()
        android.util.Log.w("NoorWidgets", "update failed", e)
        val next = (clock().toEpochMilli() / 60_000L + 1) * 60_000L
        runCatching { armRefresh(app, Instant.ofEpochMilli(next - ALARM_AHEAD_MS), next) }
    }

    /**
     * (0.33) Android's own half-hourly update of the widgets (their `updatePeriodMillis`, which wakes a sleeping phone)
     * with the screen off, in a process that has already handed the widgets their pictures: nothing is built (nobody
     * can see a widget), the update is left for the screen coming on ([screenOn]; or the update alarm, armed here in
     * case it was not). Until 0.32 every widget at every size was built and handed over each half hour all night. A
     * process just started (after a restart of the phone, or by this very update) builds as before: the home screen may
     * hold nothing of the widgets yet.
     */
    private suspend fun restingOff(app: Context): Boolean = lock.withLock {
        if (pushed == null || interactive(app)) return@withLock false
        skipped = true
        armRefresh(app, Instant.ofEpochMilli(clock().toEpochMilli() + 60_000L - ALARM_AHEAD_MS), clock().toEpochMilli() + 60_000L)
        true
    }

    /** How the countdown is shown (see [WidgetRender.countdown]). */
    internal enum class CountMode { WHEEL, MINUTES }

    /** Android 12 and later: the seconds wheel, in Minhad's digits whatever the phone's. Earlier: Android's or Minhad's. */
    internal var wheelSupported: () -> Boolean = { android.os.Build.VERSION.SDK_INT >= 31 }

    /** What each widget was last built with (its design and the countdown's scale, for the tests). */
    private val built = java.util.concurrent.ConcurrentHashMap<Int, Built>()

    /** The countdown's picture last drawn (for the tests). */
    @Volatile internal var lastCount: CountPicture.Spec? = null
    @Volatile internal var lastCountPicture: android.graphics.Bitmap? = null


    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        // (0.32) One update waiting at most: the editor asks for one at each change (a slider asks dozens of times a
        // second), and each rebuilds every widget; the one waiting reads the options as they are when it starts.
        if (!refreshQueued.compareAndSet(false, true)) return
        scope.launch { refreshGate.withLock { refreshQueued.set(false); try { refresh(app) } catch (e: Exception) { failed(app, e) } } }
    }

    private val refreshQueued = java.util.concurrent.atomic.AtomicBoolean(false)
    private val refreshGate = Mutex()

    /**
     * (For the tests, 10 December 2026) Returns once no update is waiting or running, and none has started for 300 ms
     * (at most [maxMs]). A test that counts what one update hands over waited a fixed 0.6 s for the app's own update
     * after a settings change; on a loaded PC that one came later, took the hand-over first, and the test saw none.
     */
    internal suspend fun quiet(maxMs: Long = 15_000) {
        val end = System.currentTimeMillis() + maxMs; var calm = 0
        while (System.currentTimeMillis() < end) {
            if (!refreshQueued.get() && !refreshGate.isLocked && !lock.isLocked) { if (++calm >= 6) return } else calm = 0
            kotlinx.coroutines.delay(50)
        }
    }

    internal fun forget(ids: IntArray) { for (id in ids) { built.remove(id); handed.remove(id); rooms.remove(id) } }

    /**
     * (25 December 2026) The part of the room for a widget's pictures ([viewsFor]) that Android really gives it here, where
     * it is less than all. Android works its limit out once, from the screen as the phone starts; Minhad from the screen as
     * it is now. On a foldable started folded, or a phone whose screen resolution was raised since (Samsung's setting), the
     * limit is the smaller screen's, and a large widget was refused at every update and stood still. A refusal makes the
     * widget again with less ([push]), for as long as the process lives.
     */
    private val rooms = java.util.concurrent.ConcurrentHashMap<Int, Double>()
    /** Under this part of the room only a widget's first size is left (it always is): no use in trying with less. */
    private const val LEAST_ROOM = 0.1

    /**
     * (0.33) What each widget was last handed to the home screen with ([Fingerprint]: every picture's pixels, their
     * places, the countdown, the tap, what a screen reader says). An update whose views would be the very same is not
     * handed over again ([push]): the Date widget beside a countdown each minute, every other widget when one widget's
     * options change, an update asked for twice. Nothing that is shown differs: the home screen keeps the same views.
     */
    private val handed = java.util.concurrent.ConcurrentHashMap<Int, Long>()
    /** How many widgets the last update handed over, and how many it left as they were (for the tests and the log). */
    @Volatile internal var lastHanded = 0
    @Volatile internal var lastKept = 0
    /** A test may hand every update over, as until 0.32. */
    internal var keepSame = true

    /** These widgets are handed their views at the next update whatever they hold (the system asked for them). */
    internal fun again(ids: IntArray) { for (id in ids) handed.remove(id) }

    /** What the widget [id] was last built with (for the tests). */
    internal fun builtFor(id: Int): Built? = built[id]

    private fun ids(app: Context, cls: Class<*>): IntArray =
        runCatching { AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, cls)) }.getOrNull() ?: IntArray(0)

    /** What every widget is built from at [now]: the settings, language, digits, the times and what the home screen says. */
    internal class Frame(val app: Context, val ctx: Context, val s: AppSettings, val f: Formatter, val rtl: Boolean, val now: Instant,
                         val c: StatusNotification.Content?, val ws: WidgetScene?, val mode: CountMode,
                         val config: com.noor.prayer.WatchConfig? = null) {
        val zone: java.time.ZoneId get() = ws?.zone ?: java.time.ZoneId.systemDefault()
    }

    internal suspend fun frame(app: NoorApplication, now: Instant): Frame {
        val s = app.container.settings.current()
        val ctx = localized(app, s)
        val arabic = ctx.resources.configuration.locales[0].language == "ar"
        val rtl = ctx.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        // (0.34) The words of the widgets' language when it is neither English nor Arabic.
        val words = com.noor.shared.CoreWords.forLocale(app, ctx.resources.configuration.locales[0])
        val f = Formatter(arabic, s.numerals, s.timeFormat, words)
        val config = WearSync.configFor(s, now.toEpochMilli(), app.container.timetables)
        val place = PrayerProvider.place(s)
        // (0.24) Before Android 12, Minhad's countdown to the minute (Android's own ticking one is in the phone's font).
        val mode = if (wheelSupported()) CountMode.WHEEL else CountMode.MINUTES
        if (config == null || place == null) return Frame(app, ctx, s, f, rtl, now, null, null, mode)
        return Frame(app, ctx, s, f, rtl, now, StatusNotification.content(config, s, now, arabic, words), WidgetScene(s, place, config, now), mode, config)
    }

    internal fun ctxFor(fr: Frame, kind: WidgetKind, o: WidgetOptions, wDp: Int, hDp: Int): WidgetCtx {
        // (0.27) The same at every size: the seconds as chosen, whatever the widget's size (0.24 dropped them on the
        // smallest; the layout is now scaled whole, and the launcher keeps it to sizes where it reads: res/xml).
        val opts = o
        // (0.24) The widget's own language, digits, time format, and what follows the Adhan, where it has chosen them.
        if (o.language == LanguageChoice.APP && o.digits == DigitChoice.APP && o.timeFormat == TimeChoice.APP && (o.after == AfterAdhan.SINCE || !fr.s.elapsedAfterPrayer))
            return WidgetCtx(kind, fr.ctx, fr.app, fr.s, fr.f, fr.rtl, fr.c, fr.now, fr.mode, fr.ws, fr.zone, wDp, hDp, opts, WidgetPalette.of(fr.ctx, opts), fr.s.elapsedAfterPrayer)
        val s = fr.s.copy(
            language = o.language.language ?: fr.s.language,
            numerals = when (o.digits) { DigitChoice.WESTERN -> com.noor.app.data.Numerals.WESTERN; DigitChoice.ARABIC_INDIC -> com.noor.app.data.Numerals.ARABIC_INDIC; DigitChoice.APP -> fr.s.numerals },
            timeFormat = when (o.timeFormat) { TimeChoice.H12 -> com.noor.app.data.TimeFormat.H12; TimeChoice.H24 -> com.noor.app.data.TimeFormat.H24; TimeChoice.APP -> fr.s.timeFormat },
            elapsedAfterPrayer = fr.s.elapsedAfterPrayer && o.after == AfterAdhan.SINCE,
        )
        val ctx = if (o.language == LanguageChoice.APP) fr.ctx else localized(fr.app, s)
        val arabic = ctx.resources.configuration.locales[0].language == "ar"
        val rtl = ctx.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val words = com.noor.shared.CoreWords.forLocale(fr.app, ctx.resources.configuration.locales[0])
        val f = Formatter(arabic, s.numerals, s.timeFormat, words)
        val c = fr.config?.let { cfg -> runCatching { StatusNotification.content(cfg, s, fr.now, arabic, words) }.getOrNull() } ?: fr.c
        return WidgetCtx(kind, ctx, fr.app, s, f, rtl, c, fr.now, fr.mode, fr.ws, fr.zone, wDp, hDp, opts, WidgetPalette.of(ctx, opts), fr.s.elapsedAfterPrayer)
    }

    /** One widget, built (for a placed widget, its settings page's preview and the tests). */
    internal fun build(fr: Frame, kind: WidgetKind, o: WidgetOptions, wDp: Int, hDp: Int, built: (Built) -> Unit = {}, print: Fingerprint? = null,
                       composed: WidgetRender.Composed? = null): RemoteViews {
        val r = ctxFor(fr, kind, o, wDp, hDp)
        // (0.35) The Qibla needs the place as the prayers do.
        val placeless = if (kind == WidgetKind.QIBLA) fr.ws == null else kind.prayers && fr.c == null
        return if (placeless) WidgetRender.message(r, print, built) else WidgetRender.build(r, built, print, composed)
    }

    /** A widget of [kind] with options [o] at [wDp]×[hDp], as it is at [at] (the settings page's preview, the tests). */
    suspend fun preview(context: Context, kind: WidgetKind, o: WidgetOptions, wDp: Int, hDp: Int, at: Instant? = null): RemoteViews? =
        previewBuilt(context, kind, o, wDp, hDp, at)

    /**
     * (0.35) When a widget of [kind] with options [o] next turns its countdown's minute (wall clock, ms): its own
     * countdown's ([nextMinute]; a widget's own language, digits or "after the Adhan" may count to another prayer than
     * the app's), or the next whole minute where it has none. For the editor's live preview.
     */
    internal suspend fun nextMinuteFor(context: Context, kind: WidgetKind, o: WidgetOptions): Long? {
        val app = context.applicationContext as? NoorApplication ?: return null
        val now = clock()
        val c = ctxFor(frame(app, now), kind, o, kind.previewDp.first, kind.previewDp.second).c ?: return null
        return nextMinute(c, now).toEpochMilli()
    }

    /** As [preview], and what was drawn (the tests). */
    internal suspend fun previewBuilt(context: Context, kind: WidgetKind, o: WidgetOptions, wDp: Int, hDp: Int, at: Instant? = null, built: (Built) -> Unit = {}): RemoteViews? {
        val app = context.applicationContext as? NoorApplication ?: return null
        return build(frame(app, at ?: clock()), kind, o, wDp, hDp, built)
    }

    /** The views a home screen gets for a widget reported at [sizes] (the tests: a map of layouts by size). */
    internal suspend fun previewSized(context: Context, kind: WidgetKind, o: WidgetOptions, sizes: List<Pair<Int, Int>>, at: Instant? = null): RemoteViews? {
        val app = context.applicationContext as? NoorApplication ?: return null
        return viewsFor(frame(app, at ?: clock()), kind, o, sizes)
    }

    /** As [previewSized], and the fingerprint of what the home screen would be handed (the tests). */
    internal suspend fun printSized(context: Context, kind: WidgetKind, o: WidgetOptions, sizes: List<Pair<Int, Int>>, at: Instant? = null): Pair<RemoteViews, Long>? {
        val app = context.applicationContext as? NoorApplication ?: return null
        val print = Fingerprint()
        return viewsFor(frame(app, at ?: clock()), kind, o, sizes, print) to print.value
    }

    /**
     * Rebuilds every Minhad widget on the home screen now and arms the next update (or nothing, if there is none).
     * (0.24) Every update is a full one: each widget's layouts for every size its home screen may give it.
     */
    suspend fun refresh(context: Context, at: Instant? = null) = lock.withLock {
        val app = context.applicationContext as? NoorApplication ?: return@withLock
        val now = at ?: clock()
        val prepared = prepare(app, now) ?: return@withLock
        push(app, prepared)
        armNext(app, prepared)
    }

    /** What an update will hand the home screen: each widget's views, built for [now]. */
    internal class Prepared(val now: Instant, val content: StatusNotification.Content?, val views: Map<Int, RemoteViews>,
                            val built: Map<Int, Built>, val prayers: Boolean, val dates: Boolean, val zone: java.time.ZoneId,
                            /** (0.32) A widget's background follows the time or the phone (the live sky, dark or light as the phone is, the wallpaper's colours). */
                            val follows: Boolean = false,
                            /** (0.33) Each widget's fingerprint ([Fingerprint]). */
                            val prints: Map<Int, Long> = emptyMap(),
                            /**
                             * (0.35 bug hunt C1) What each widget counts to or from: a widget's own options (its language,
                             * digits, "after the Adhan") may make it count to another prayer than the app's [content].
                             */
                            val contents: List<StatusNotification.Content> = emptyList(),
                            /**
                             * (Bug hunt, 11 December 2026) A Weather widget is placed: it names the next prayer and its
                             * forecast, so it changes at each prayer too, not only each quarter hour ([nextChange]).
                             */
                            val nextPrayer: Boolean = false,
                            /** (25 December 2026) A widget's views made again, for a part of the room ([rooms]). */
                            val remake: Map<Int, (Double) -> RemoteViews> = emptyMap())

    private suspend fun prepare(app: NoorApplication, now: Instant): Prepared? {
        val all = WidgetKind.entries.associateWith { ids(app, it.provider) }
        if (all.values.all { it.isEmpty() }) { cancelRefresh(app); return null }
        // (25 December 2026) The alarm that brought this update is spent, and the next change's is armed only once the views
        // are handed over ([armNext]): until then one stands a minute on. A process that Android ended in between (near a
        // ring nothing holds it any more, HeldBroadcast) left none, and the widgets stood still until Android's own
        // half-hourly update.
        if (armedFor <= now.toEpochMilli()) (now.toEpochMilli() + 60_000L).let { armRefresh(app, Instant.ofEpochMilli(it - ALARM_AHEAD_MS), it) }
        val t0 = System.nanoTime()
        val fr = frame(app, now)
        val t1 = System.nanoTime()
        val manager = AppWidgetManager.getInstance(app)
        val views = HashMap<Int, RemoteViews>(); val builtNow = HashMap<Int, Built>(); val prints = HashMap<Int, Long>()
        val remake = HashMap<Int, (Double) -> RemoteViews>()
        var follows = false
        for ((kind, ids) in all) for (id in ids) runCatching {
            val o = withLayout(app, manager, id, kind, WidgetOptionsStore.load(app, id, kind))
            if ((o.background == WidgetBackground.SKY && o.skyLight == SkyLight.LIVE) || o.background == WidgetBackground.AUTO || o.background == WidgetBackground.YOU) follows = true
            // (0.36 glance) The weather now and the next prayer's forecast move on through the hour: redrawn each quarter.
            if (kind == WidgetKind.WEATHER) follows = true
            val print = Fingerprint()
            val sizes = sizesDp(manager, id, kind)
            views[id] = viewsFor(fr, kind, o, sizes, print, rooms[id] ?: 1.0) { builtNow[id] = it }
            remake[id] = { room -> viewsFor(fr, kind, o, sizes, room = room) }
            prints[id] = print.value
        }
        lastTimings = "frame ${(t1 - t0) / 1_000_000} ms, views ${(System.nanoTime() - t1) / 1_000_000} ms"
        android.util.Log.i("NoorWidgets", "built: $lastTimings")
        val prayers = all.any { (k, ids) -> k.prayers && ids.isNotEmpty() }
        val contents = builtNow.values.mapNotNull { it.content }.distinctBy { listOf(it.event, it.countAt, it.elapsed, it.refreshAt) }
        return Prepared(now, fr.c, views, builtNow, prayers, all.any { (k, ids) -> !k.prayers && ids.isNotEmpty() }, fr.zone, follows, prints, contents,
            nextPrayer = all[WidgetKind.WEATHER]?.isNotEmpty() == true, remake = remake)
    }

    private fun push(app: Context, p: Prepared) {
        pushedAtMs = System.currentTimeMillis()
        val manager = AppWidgetManager.getInstance(app)
        var given = 0; var kept = 0
        for ((id, v) in p.views) {
            // (0.33) The very same views as it was last handed: the home screen keeps them ([handed]).
            val print = p.prints[id]
            if (keepSame && print != null && handed[id] == print) { kept++; continue }
            // (One that could not be handed over is tried again at the next update.)
            var handing = runCatching { manager.updateAppWidget(id, v) }
            // (25 December 2026) Refused as too large: made again with fewer sizes until Android takes it ([rooms]).
            while (handing.exceptionOrNull() is IllegalArgumentException && (rooms[id] ?: 1.0) > LEAST_ROOM) {
                val room = (rooms[id] ?: 1.0) * 0.6
                rooms[id] = room
                android.util.Log.w("NoorWidgets", "widget $id refused, made again with ${(room * 100).toInt()} % of the room: ${handing.exceptionOrNull()?.message}")
                handing = runCatching { manager.updateAppWidget(id, p.remake.getValue(id)(room)) }
            }
            if (handing.isSuccess && print != null) handed[id] = print else handed.remove(id)
            given++
        }
        lastHanded = given; lastKept = kept
        built.clear(); built.putAll(p.built)
        pushed = p.now
    }

    /**
     * A widget's views for each of its [sizes] (Android 12 and later: the home screen shows the one made for the size it
     * really gives the widget, and each is also made a little shorter, for home screens that give less than they say:
     * Samsung's 4×1 cut its bottom row), or for the first size alone before Android 12. [built] gets the first's design.
     */
    internal fun viewsFor(fr: Frame, kind: WidgetKind, o: WidgetOptions, sizes: List<Pair<Int, Int>>, print: Fingerprint? = null, room: Double = 1.0, built: (Built) -> Unit = {}): RemoteViews {
        val first = sizes.first()
        val composed = WidgetRender.Composed()
        // (0.35 bug hunt C4) Before Android 12 a widget is handed one layout for portrait and one for landscape (until 0.34
        // only the portrait one, which a landscape home screen squeezed: its pictures shrank by different amounts).
        if (android.os.Build.VERSION.SDK_INT < 31 || !sizeMaps()) {
            val portrait = build(fr, kind, o, first.first, first.second, built, print?.add(first.first)?.add(first.second), composed)
            val land = sizes.getOrNull(1)?.takeIf { android.os.Build.VERSION.SDK_INT < 31 && sizeMaps() && it != first } ?: return portrait
            print?.add(land.first)?.add(land.second)
            return runCatching { RemoteViews(build(fr, kind, o, land.first, land.second, {}, print, composed), portrait) }.getOrElse { portrait }
        }
        // Android 12 and later show the layout of the largest size that the widget's real size holds, else the smallest.
        // (0.35 bug hunt C2, suspicion a) A home screen may draw a widget a dp or two smaller than it reports (Samsung's
        // height): each size is also offered a few dp smaller, with the same pictures (its content keeps its size and is
        // centred: [WidgetRender.views]), then composed at 84 % of its height (and that a few dp smaller), as since 0.27.
        class Entry(val key: Pair<Int, Int>, val build: Pair<Int, Int>)
        val entries = LinkedHashMap<Pair<Int, Int>, Entry>()
        fun add(key: Pair<Int, Int>, at: Pair<Int, Int>) { if (key.first > 0 && key.second > 0 && key !in entries) entries[key] = Entry(key, at) }
        for (s in sizes) { add(s, s); add(s.first - 3 to s.second - 3, s) }
        for (s in sizes) { val h = (s.second * 0.84f).toInt(); add(s.first to h, s.first to h); add(s.first - 3 to h - 3, s.first to h) }
        val map = LinkedHashMap<android.util.SizeF, RemoteViews>()
        // (0.33 bug hunt) Android refuses a widget's update whose pictures together take more than a screen and a half of
        // pixels (6 bytes for each pixel of the screen: AppWidgetService), and says so only in its log: the widget then
        // stops changing. A large widget on a home screen that asks for many sizes could come near it. The sizes are
        // added in the home screen's order while they fit in three quarters of that; the first always is. (25 December
        // 2026: or in the [room] Android left this widget, [rooms].)
        val allowed = (fr.app.resources.displayMetrics.let { 6L * it.widthPixels * it.heightPixels } * 3 / 4 * room).toLong()
        val pictures = java.util.IdentityHashMap<android.graphics.Bitmap, Boolean>()
        var bytes = 0L
        lastLeftOut = 0
        for ((i, e) in entries.values.take(16).withIndex()) {
            var mine = 0L
            val fresh = ArrayList<android.graphics.Bitmap>()
            val s = e.build
            val p = if (i == 0) print?.add(s.first)?.add(s.second) else null
            val one = Fingerprint().takeIf { print != null && i > 0 }
            val v = build(fr, kind, o, s.first, s.second, { b ->
                if (i == 0) built(b)
                for (bm in listOfNotNull(b.design.back, b.countPicture) + b.design.blocks.map { it.bitmap }) if (bm !in pictures) { fresh += bm; mine += bm.allocationByteCount }
            }, p ?: one?.add(e.key.first)?.add(e.key.second)?.add(s.first)?.add(s.second), composed)
            if (i > 0 && bytes + mine > allowed) { lastLeftOut = entries.size - map.size; break }
            for (bm in fresh) pictures[bm] = true
            bytes += mine
            if (one != null) print?.add(one.value.toInt())?.add((one.value ushr 32).toInt())
            map[android.util.SizeF(e.key.first.toFloat(), e.key.second.toFloat())] = v
        }
        lastBytes = bytes
        return if (map.size == 1) map.values.first() else RemoteViews(map)
    }

    /** (0.33) The bytes of pictures in the views last built, and how many sizes were left out to stay within what Android allows (for the tests and the log). */
    @Volatile internal var lastBytes = 0L
    @Volatile internal var lastLeftOut = 0

    /** Whether to hand home screens a map of layouts by size (a test may apply one size's layout itself). */
    internal var sizeMaps: () -> Boolean = { true }

    /** When the widgets were last handed to the home screen, built for that moment. */
    @Volatile private var pushed: Instant? = null

    /**
     * (0.24) The next change, made on its instant: the widgets' minute (the countdown's hours and minutes, the bar, the
     * ring) changes where the countdown does ([StatusTicker.nextChange]), the prayer marked at the change of display
     * ([StatusNotification.Content.refreshAt]), the date at midnight. The views for the instant just after it are built
     * [AHEAD_MS] before, and handed to the home screen [EARLY_MS] before it (the time a home screen takes to draw them),
     * so the minute shown turns with the seconds wheel, which Android turns on the clock's own second. While Minhad's
     * process lives this is timed in it; an alarm (exact where the app may set one, never waking the phone) is the
     * backstop that brings the process back for it.
     */
    private fun armNext(app: Context, p: Prepared) {
        val change = nextChange(p) ?: run { cancelRefresh(app); return }
        val at = change.toEpochMilli()
        armRefresh(app, Instant.ofEpochMilli(at - ALARM_AHEAD_MS), at)
        timer?.cancel()
        if (!inProcess) return
        val waitMs = maxOf(0L, at - AHEAD_MS - clock().toEpochMilli())
        timer = scope.launch {
            kotlinx.coroutines.delay(waitMs)
            // (0.36) A timer replaced by a newer one (armNext cancels it) is not a failure: until 0.35 its cancellation
            // was caught here, logged as one, and re-armed the alarm for the next minute over the newer timer's.
            try { ahead(app, at) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { failed(app, e) }
        }
    }

    private var timer: kotlinx.coroutines.Job? = null

    /** Whether the screen is on (replaceable in tests). */
    internal var interactive: (Context) -> Boolean = { c -> c.getSystemService(android.os.PowerManager::class.java)?.isInteractive != false }
    /** (0.33) An update was left out while the screen was off: the next screen-on brings it. */
    @Volatile internal var skipped = false

    /** (0.33) The screen came on: the update left out while it was off, now (the app's screen receiver). */
    fun screenOn(context: Context) { if (skipped) { skipped = false; refreshAsync(context) } }
    /** Whether the process times the next change itself (a test may leave it to the alarm, to step through changes). */
    internal var inProcess = true
    /** The in-process timer's last failure (for the tests and the log). */
    @Volatile internal var timerError: String? = null
    /** How long the last update took to build (for the tests and the log). */
    @Volatile internal var lastTimings = ""
    /** When the last update began to be handed to the home screen (the real clock, ms; for the tests). */
    @Volatile internal var pushedAtMs = 0L

    /** The next moment a widget's look changes after [p] was built, or null. */
    internal fun nextChange(p: Prepared): Instant? {
        val c = p.content
        val nowMs = p.now.toEpochMilli()
        val midnight = p.now.dayIn(p.zone).plusDays(1).startIn(p.zone)
        val candidates = ArrayList<Instant>()
        if (p.dates || p.prayers) candidates += midnight
        // (0.32) A background that follows the time or the phone is redrawn every quarter of an hour. The prayers' widgets
        // are redrawn each minute anyway; until 0.31 a Hijri date widget over the live sky kept the sky of its last update
        // (midnight's night sky) all day, and one dark or light as the phone is changed only at midnight.
        if (p.follows) candidates += Instant.ofEpochMilli((nowMs / QUARTER + 1) * QUARTER)
        // (Bug hunt, 11 December 2026) The Weather widget's next prayer: until then a Weather widget alone (no prayer widget
        // beside it, whose minute updates carried it) named a prayer already past as the next for up to a quarter hour.
        if (p.nextPrayer) c?.nextAt?.takeIf { it.isAfter(p.now) }?.let { candidates += it }
        // (0.35 bug hunt C1) Every widget's own countdown, not only the app's: a widget counting straight to the next
        // prayer while the app shows the time since the Adhan turns its minute a second later than the app's "+mm", and
        // until 0.34 it was redrawn on the app's second and showed a minute too many for the rest of that minute.
        if (p.prayers) for (one in (listOfNotNull(c) + p.contents).distinct()) {
            candidates += Instant.ofEpochMilli(com.noor.app.notify.StatusTicker.nextChange(one, nowMs, false))
            if (one.refreshAt.isAfter(p.now)) candidates += one.refreshAt
        }
        return candidates.minOrNull()
    }

    /**
     * The update for the change at [at] (wall clock, ms): built now for the instant just after it, handed over just
     * before it. Done once per change (the process's timer and the alarm may both bring it).
     */
    internal suspend fun ahead(context: Context, at: Long) {
        val app = context.applicationContext as? NoorApplication ?: return
        lock.withLock {
            if ((pushed?.toEpochMilli() ?: 0L) >= at) return@withLock
            val nowMs = clock().toEpochMilli()
            // (0.33) The screen is off: nothing can see a widget. Nothing is built; the update comes when the screen comes
            // on (the app's screen receiver, [screenOn]; or this alarm, kept armed: Android holds a non-waking alarm while
            // the screen is off and delivers it as the screen comes on). Until 0.32 every widget was rebuilt each minute
            // whenever the phone happened to be awake with its screen off (music playing, a download, navigation).
            // (0.33 review) The mark is set before the screen is asked, so a screen coming on between the two still finds
            // it ([screenOn]); at worst both build, never neither.
            skipped = true
            if (!interactive(app)) { armRefresh(app, Instant.ofEpochMilli(maxOf(at, nowMs) + 60_000L - ALARM_AHEAD_MS), at); return@withLock }
            skipped = false
            // (0.33 bug hunt) A change already past (the phone slept through it: its alarm, which does not wake the phone,
            // and the process's timer, which stops in deep sleep, both came when it woke): built for now. Until 0.32 it
            // was built for the change itself, and the next from that one: after a night asleep the widgets showed the
            // countdown of hours before, and then caught up one minute at a time, every widget rebuilt for each minute
            // slept (480 rebuilds after eight hours).
            val p = prepare(app, Instant.ofEpochMilli(maxOf(at + JUST_AFTER_MS, nowMs))) ?: return@withLock
            val wait = at - EARLY_MS - clock().toEpochMilli()
            if (wait > 0) kotlinx.coroutines.delay(wait)
            push(app, p)
            armNext(app, p)
        }
    }

    /** (0.32) A quarter of an hour (ms): a background that follows the time is redrawn on each. */
    private const val QUARTER = 15 * 60_000L

    /** How long before a change its views are built (every widget at every size: a few hundred ms on a slow phone). */
    private const val AHEAD_MS = 800L
    /** The alarm's lead: a little more, as an alarm is delivered late by some milliseconds. */
    internal const val ALARM_AHEAD_MS = 900L
    /** How long before a change its views are handed over: about the time a home screen takes to draw them. */
    private const val EARLY_MS = 50L
    /** The views of a change are for this long after it (the countdown's new minute, well clear of the old). */
    private const val JUST_AFTER_MS = 20L

    /** The sizes the widget may be shown at (dp), the launcher's own list on Android 12 and later, portrait first. */
    internal fun sizesDp(manager: AppWidgetManager, id: Int, kind: WidgetKind): List<Pair<Int, Int>> {
        val o = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
        if (o != null && android.os.Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            val list = runCatching { o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) }.getOrNull()
            // (0.33 bug hunt: a list with no size of use, all noughts, fell through to nothing at all, and a widget with
            // no size was never built again; now it goes on to the sizes below, as with no list.)
            list?.map { it.width.toInt() to it.height.toInt() }?.filter { it.first > 0 && it.second > 0 }?.distinct()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val minW = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0; val maxH = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        val maxW = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) ?: 0; val minH = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
        val out = ArrayList<Pair<Int, Int>>()
        if (minW > 0 && maxH > 0) out += minW to maxH
        if (maxW > 0 && minH > 0) out += maxW to minH
        if (out.isEmpty()) out += kind.previewDp
        return out.distinct()
    }

    /**
     * (0.27) [o] with its layout settled: a widget with none chosen ([WidgetLayout.AUTO]) takes the one for the size the
     * home screen reports for it ([WidgetRender.autoLayout]: what 0.24 showed at that size, so a widget placed before
     * looks as it did) and keeps it, saved with its options: resized later, it stays the same. Until a size is reported
     * it is left to choose at each update.
     *
     * (25 December 2026) A Today's prayers widget from before [LayoutBy] is looked at once: Compact where the rule of then gives
     * Compact for its size and today's an arrangement that shows the day, it takes that one; else it is left as it is. (Compact
     * by the rule and by hand were saved alike.) Not where Compact is the shape chosen for new widgets, nor one that only
     * reads those choices.
     */
    internal fun withLayout(app: Context, manager: AppWidgetManager, id: Int, kind: WidgetKind, o: WidgetOptions): WidgetOptions {
        val has = o.layout != WidgetLayout.AUTO && o.layout in kind.layouts
        if (has && (kind != WidgetKind.TODAY || o.layoutBy != LayoutBy.UNSAID || !WidgetOptionsStore.has(app, id))) return o
        val size = reportedSize(manager, id) ?: return o
        val byRule = WidgetRender.autoLayout(kind, size.first, size.second)
        val settled = when {
            !has -> o.copy(layout = byRule, layoutBy = LayoutBy.RULE)
            o.layout == WidgetLayout.COMPACT && byRule != WidgetLayout.COMPACT && WidgetOptionsStore.defaults(app, kind).layout != WidgetLayout.COMPACT &&
                WidgetRender.largestLayout(kind, size.first, size.second) == WidgetLayout.COMPACT -> o.copy(layout = byRule, layoutBy = LayoutBy.RULE)
            else -> o.copy(layoutBy = LayoutBy.KEPT)
        }
        WidgetOptionsStore.save(app, id, settled)
        return settled
    }

    /** The size the home screen reports for the widget (portrait width and height, dp), or null if it has said none. */
    internal fun reportedSize(manager: AppWidgetManager, id: Int): Pair<Int, Int>? {
        val o = runCatching { manager.getAppWidgetOptions(id) }.getOrNull() ?: return null
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return if (w > 0 && h > 0) w to h else null
    }

    /** The widget's size on the screen, in dp (portrait width and height), or its kind's usual size. */
    internal fun sizeDp(manager: AppWidgetManager, id: Int, kind: WidgetKind): Pair<Int, Int> {
        val o = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
        val w = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: kind.previewDp.first
        val h = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: kind.previewDp.second
        return w to h
    }

    /** The route a widget's tap opens in the app (MainActivity reads it): a [WidgetTap]'s name. */
    const val EXTRA_OPEN = "com.noor.app.widget.OPEN"

    /**
     * (26 December 2026) The home screen that is there, with nothing left on it: until then a widget's own page left open stayed
     * under a second home screen, and Back showed it. (From 200: Android keeps a tap made before, and its flags, at an update.)
     */
    internal fun open(app: Context, tap: WidgetTap): PendingIntent = PendingIntent.getActivity(app, 200 + tap.ordinal,
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_OPEN, tap.name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Whole seconds of the countdown (or of the time since), as the home screen counts them: the time left rounded up, so
     * it is the prayer's time less the clock's (0.24, Countdowns.timeLeft), the time since rounded down.
     */
    private fun elapsedSeconds(c: StatusNotification.Content, now: Instant): Long =
        maxOf(0L, if (c.elapsed) Duration.between(c.countAt, now).seconds else com.noor.prayer.Countdowns.timeLeft(now, c.countAt).seconds)

    /** "−1:23" / "+13", the part before the seconds, as the home screen writes it (hours only when there are any). */
    internal fun leading(c: StatusNotification.Content, now: Instant, f: Formatter): String {
        val total = elapsedSeconds(c, now)
        val h = total / 3600; val m = (total % 3600) / 60
        return (if (c.elapsed) "+" else StatusNotification.MINUS) + f.digits(if (h > 0) "%d:%02d".format(h, m) else "%02d".format(m))
    }

    /** "−1:23" / "+0:13": hours and whole minutes (before Android 12, where the phone's digits are not Noor's). */
    internal fun minuteCountdown(c: StatusNotification.Content, now: Instant, f: Formatter): String {
        val minutes = elapsedSeconds(c, now) / 60
        return (if (c.elapsed) "+" else StatusNotification.MINUS) + f.digits("%d:%02d".format(minutes / 60, minutes % 60))
    }

    /** The seconds wheel to show and the AnalogClock's time zone, an offset of whole seconds that sets it on the prayer's second. */
    internal class Wheel(val drawable: Int, val zone: String)

    /**
     * The clock turns the wheel to its own second s (it rounds to whole seconds, ticking just after each one). A "down"
     * wheel shows (60 − s) mod 60 and an "up" wheel shows s (tools/widget/SecondsWheel.java). The clock is shifted by
     * whole seconds so that this is the countdown's own seconds, as the home screen counts them: before a prayer at second
     * p of its minute, at real second t + ε the countdown has p − t seconds (mod 60; the time left is rounded up, 0.24):
     * shift −p; after it, t − p: shift −p.
     */
    internal fun wheelFor(c: StatusNotification.Content, arabicDigits: Boolean): Wheel {
        val p = Math.floorMod(c.countAt.epochSecond, 60L).toInt()
        val shift = -p
        val drawable = when {
            arabicDigits && c.elapsed -> R.drawable.noor_wheel_arabic_up
            arabicDigits -> R.drawable.noor_wheel_arabic_down
            c.elapsed -> R.drawable.noor_wheel_latin_up
            else -> R.drawable.noor_wheel_latin_down
        }
        return Wheel(drawable, java.time.ZoneOffset.ofTotalSeconds(shift).id)
    }

    /**
     * When the hours and minutes next change: as the countdown passes a whole minute (a few hundredths of a second after,
     * so the minute built is the new one, while the wheel shows its first second of it).
     */
    internal fun nextMinute(c: StatusNotification.Content, now: Instant): Instant {
        val ms = Duration.between(c.countAt, now).toMillis()   // negative before the prayer
        // Before a prayer the minutes drop one second after the time left is a whole minute (the time left is rounded up,
        // 0.24: −1:27:00 holds through that second, then −1:26:59); after it they rise when the time since reaches one.
        val wait = if (c.elapsed) 60_000L - Math.floorMod(ms, 60_000L) else Math.floorMod(1_000L - ms, 60_000L)
        return now.plusMillis(wait + 30)
    }

    /** The language chosen in Noor (or the phone's). */
    private fun localized(app: Context, s: AppSettings): Context {
        val tag = s.language.tag.ifEmpty { null } ?: return app
        return app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(Locale(tag)) })
    }

    /** On the update alarm: the change (wall clock, ms) whose views it brings, built ahead and handed over on time. */
    internal const val EXTRA_AT = "at"

    private fun pending(app: Context, flag: Int, change: Long = 0L): PendingIntent? =
        PendingIntent.getBroadcast(app, REQUEST, Intent(app, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH).putExtra(EXTRA_AT, change),
            flag or PendingIntent.FLAG_IMMUTABLE)

    /** (25 December 2026) When the update alarm last armed is due (wall clock, ms); 0: this process has armed none, or took it back. */
    @Volatile private var armedFor = 0L

    private fun armRefresh(app: Context, at: Instant, change: Long = 0L) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(app, PendingIntent.FLAG_UPDATE_CURRENT, change) ?: return
        armedFor = at.toEpochMilli()
        // Non-waking (RTC): delivered at the time if the phone is awake, otherwise as soon as it wakes.
        // (25 December 2026) Exact, and through the battery saver, which holds an idle app's ordinary alarms back ([SpareMinute]).
        val exact = AlertScheduler.canScheduleExact(app) &&
            runCatching { SpareMinute.setExact(app, am, SpareMinute.Of.WIDGETS, at.toEpochMilli(), clock().toEpochMilli(), pi) }.isSuccess
        if (!exact) { am.set(AlarmManager.RTC, at.toEpochMilli(), pi); SpareMinute.none(app, am, SpareMinute.Of.WIDGETS) }
    }

    private fun cancelRefresh(app: Context) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        pending(app, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
        armedFor = 0L
        SpareMinute.none(app, am, SpareMinute.Of.WIDGETS)
    }
}

/** The widgets' own update time, a restart, an app update, a clock, time-zone or language change. */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        Widgets.refreshFrom(this, context, aheadOf = intent.getLongExtra(Widgets.EXTRA_AT, 0L), said = intent)
}
