package com.noor.app

import android.app.Application
import android.content.Context
import android.content.Intent
import com.noor.alerts.AlertHost
import com.noor.alerts.AlertNotifications
import com.noor.alerts.AlertScheduler
import com.noor.alerts.CustomSounds
import com.noor.shared.geo.GazetteerStore
import com.noor.app.data.LocationRepository
import com.noor.app.data.LocationWorker
import com.noor.shared.geo.OfficialTimetables
import com.noor.app.data.SettingsRepository
import com.noor.app.data.TimetableUpdater
import com.noor.app.data.WatchSetup
import com.noor.app.data.WatchSoundSender
import com.noor.app.data.WearSync
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Simple manual dependency container; the app is small enough not to need a DI framework. */
class AppContainer(private val app: Application) {
    val settings = SettingsRepository(app)
    val gazetteer = GazetteerStore(app)
    /** 0.9.7: the offline world places and time-zone map, and online place search, for choosing a location by hand. */
    val world = com.noor.app.data.WorldStore(app, gazetteer)
    val location = LocationRepository(app, settings, gazetteer, world)
    val timetables = OfficialTimetables(app)
    /** (0.36) Real weather (Open-Meteo), when its switch is on. */
    val weather = com.noor.app.weather.WeatherRepository(app) { settings.current().realWeather }
    // (0.35 bug hunt) With no handler, an error in any of the app's own jobs (a locate search, a refresh, a settings write
    // that failed) closed the whole app. Each job's own code handles what it expects; what slips through is logged.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.e("NoorApp", "Background job failed", e)
    })
    /** (0.34) The home screen's locate button: a fresh position, now ([com.noor.app.data.Relocator]). */
    val relocator = com.noor.app.data.Relocator(location, object : com.noor.app.data.Relocator.Settings {
        override suspend fun current() = settings.current()
        override suspend fun saveAutomatic(l: com.noor.app.data.KnownLocation) { settings.saveLocation(l, automatic = true) }
    }, scope, firstUse = {
        val prefs = app.getSharedPreferences("minhad_relocate", android.content.Context.MODE_PRIVATE)
        !prefs.getBoolean("explained", false).also { if (!it) prefs.edit().putBoolean("explained", true).apply() }
    })
    val wear = WearSync(app, settings, timetables)
    // (0.32 bug hunt: a new official timetable changes the times without changing a setting, so the notification and the
    // widgets, which follow the settings, are rebuilt here too; they kept the calculated times until their next rebuild.)
    val timetableUpdater = TimetableUpdater(app, timetables, onUpdated = {
        wear.syncNow(); AlertScheduler.reschedule(app)
        runCatching { com.noor.app.notify.StatusNotification.refresh(app) }
        com.noor.app.widget.Widgets.refreshAsync(app)
    })
    val watchSetup = WatchSetup(app)
    val customSounds = CustomSounds(app)
    val watchSounds = WatchSoundSender(app, customSounds)
    /**
     * (0.33) The small preference files the first screen reads, being loaded off the main thread (started by
     * [NoorApplication]); the first screen waits for it behind the launch screen (MainActivity), so that its first
     * frame never asks the disk for them.
     */
    @Volatile var firstScreenFiles: kotlinx.coroutines.Job = kotlinx.coroutines.Job().apply { complete() }
    /** (0.33) The app's own type, being read off the main thread (started by [NoorApplication]). */
    @Volatile var ownType: kotlinx.coroutines.Job = kotlinx.coroutines.Job().apply { complete() }

    /** Times and alert choices exactly as the screens show them (and as the watch receives them). */
    // (0.33: the result the pages and the followers share, [com.noor.app.data.DailyConfig], stamped with the moment;
    // configFor(s, now) is configFor(s, 0L) with only its updatedAtEpochMs set to now.)
    suspend fun alertConfig(): WatchConfig? = com.noor.app.data.DailyConfig.get(settings.current(), timetables)?.copy(updatedAtEpochMs = System.currentTimeMillis())
}

class NoorApplication : Application(), AlertHost, androidx.work.Configuration.Provider {
    @Volatile private var started: AppContainer? = null

    /**
     * (0.33) WorkManager (the six-hourly location refresh) is made ready when it is first asked for, which is a moment
     * after the start, off the main thread ([LocationWorker.sync] below), or when Android starts one of its jobs. Until
     * 0.32 its own start-up provider made it ready on the main thread before [onCreate], with its database and
     * schedulers, at every start of the process: also for an alarm, a widget's update or the boot. The same default
     * configuration either way (AndroidManifest.xml takes its start-up entry out).
     */
    override val workManagerConfiguration: androidx.work.Configuration get() = androidx.work.Configuration.Builder().build()

    /**
     * The app's parts, made on first use once the phone is unlocked (0.22: before the first unlock after a restart only
     * the prayer alarms run, from their own copy of the times: the app's settings cannot be read then, and reading them
     * would give the defaults, which must never be armed or sent to the watch).
     */
    val container: AppContainer get() = started ?: start()

    override val alertDevice = AlertDevice.PHONE
    override val notificationIcon = R.drawable.ic_notification
    override suspend fun alertConfig(): WatchConfig? = container.alertConfig()
    override fun launchIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
    override fun adhanScreen(context: Context): Intent = Intent(context, com.noor.app.adhan.AdhanAlertActivity::class.java)
    override val alarmClockAlarms: Boolean get() = true
    override val ringsAlarms: Boolean get() = true
    // (16 December 2026) The ringing screen's scene is drawn a few minutes before each ring (adhan.RingPicture).
    override fun onRingsArmed(context: Context, rings: List<com.noor.alerts.RingAhead>, more: Boolean) {
        runCatching { com.noor.app.adhan.RingPicture.planAhead(context.applicationContext, rings, more) }
    }
    override val alertLanguage: String? get() = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]?.language
        ?: if (android.os.Build.VERSION.SDK_INT < 33) chosenLanguage else null
    /**
     * (Journeys, 25 December 2026) The language chosen in Minhad (null: the phone's), from the settings: on Android 12
     * and older AppCompat knows it only once a screen has been made, and a start without one (an alarm, the restart)
     * named the notification categories in the phone's language. (From Android 13 the app's own words are already in the
     * language Android keeps for it, which its settings page may have changed since.)
     */
    @Volatile private var chosenLanguage: String? = null

    /**
     * (0.37) An alarm's notice's Skip today and Undo: written as the alarms' list writes its own Skip and Undo
     * ([com.noor.app.ui.adhan.AdhanViewModel.skipNext], `unskip`), in one transaction with the check.
     */
    override suspend fun setAlarmSkip(id: Int, date: java.time.LocalDate?, undoing: java.time.LocalDate?, today: java.time.LocalDate): Boolean {
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(this)) return false
        var done = false
        // (Not saved: the notice says so itself.)
        container.settings.updateAlerts(tell = false) { a ->
            val alarm = a.alarms.firstOrNull { it.id == id && it.enabled }
            if (alarm == null || (date == null && alarm.skipDate != undoing)) { done = false; a }
            else { done = true; a.withSkip(id, date, today) }
        }
        return done
    }

    /** (0.37) The Alarms tab, as a widget's tap opens a tab (MainActivity, `widgetOpen`). */
    override fun alarmsIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).putExtra(com.noor.app.widget.Widgets.EXTRA_OPEN, "ALARMS")
    /** (26 December 2026) The home screen itself, as a widget's touch opens it. */
    override fun todayIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).putExtra(com.noor.app.widget.Widgets.EXTRA_OPEN, com.noor.app.widget.WidgetTap.HOME.name)
    override fun onPrayerAlarm(context: Context) {
        // (Before the first unlock nothing but the alarm itself may run: the bar, the widgets and the watch wait.)
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(this)) return
        com.noor.app.notify.StatusNotification.refreshAsync(context)
        com.noor.app.widget.Widgets.refreshAsync(context)
        // 0.18: once a day, the watch gets the settings again, so the weeks of official times it carries never run out
        // while nothing changes on the phone.
        val today = java.time.LocalDate.now().toEpochDay()
        val prefs = getSharedPreferences("noor_watch_push", MODE_PRIVATE)
        if (prefs.getLong("day", 0L) != today) {
            prefs.edit().putLong("day", today).apply()
            container.scope.launch { runCatching { container.wear.syncNow() } }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // (0.35 bug hunt) The phone's language changed: the default clock follows it now (only once Minhad has started).
        started?.settings?.deviceLocaleChanged()
        // (21 December 2026) A ring's picture drawn ahead in the language before: drawn again (RingPicture.watch).
        if (started != null && newConfig.locales != lastLocales) com.noor.app.adhan.RingPicture.languageChanged()
        lastLocales = newConfig.locales
    }
    private var lastLocales: android.os.LocaleList? = null

    override fun onTrimMemory(level: Int) {
        // (0.33) Android is running short of memory while Minhad is in the background: the map's tiles held in memory
        // (up to a sixth of the app's memory, 24 to 96 MB once the map has been used) are let go. They are on the
        // disk: a map still open reads them again when Minhad comes back.
        if (level >= TRIM_MEMORY_BACKGROUND) com.noor.app.ui.location.TileCache.trimMemory()
        super.onTrimMemory(level)
        // (0.18: the sky's pooled picture buffers; the pictures on the GPU stay.)
        if (level >= TRIM_MEMORY_UI_HIDDEN) { com.noor.app.sky.RealSky.trimMemory(); com.noor.app.ui.settings.SceneryPictures.trim() }
    }

    /**
     * Never called on a phone; Robolectric ends each test with it, and then clears its list of fonts. A short test was over
     * while the app's own type was still being read, and the list changed under the clean-up (26 December 2026).
     */
    override fun onTerminate() {
        started?.ownType?.let { kotlinx.coroutines.runBlocking { it.join() } }
        super.onTerminate()
    }

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // (Before any window: AppCompat's own first step would write over the language Android holds for Minhad.)
        com.noor.app.util.keepLanguageAtFirstStart(this)
        // 0.34: the words of the languages other than English and Arabic (resources; works before the first unlock too).
        com.noor.shared.CoreWords.install(this)
        // (0.35) An alarm volume left changed by a process that ended while an Adhan sounded is put back.
        // (Read off the main thread: the first frame never waits for this file.)
        runCatching { com.noor.alerts.AlarmVolume.recoverSoon(this) }
        if (androidx.core.os.UserManagerCompat.isUserUnlocked(this)) { start(); return }
        // 0.22, Direct Boot: started by a prayer alarm (or the boot) before the first unlock. Everything else waits for it.
        val unlocked = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { runCatching { unregisterReceiver(this) }; start() }
        }
        // (If this cannot be registered, the first use after the unlock starts it: BOOT_COMPLETED re-arms the alarms.)
        runCatching { registerReceiver(unlocked, android.content.IntentFilter(Intent.ACTION_USER_UNLOCKED)) }
    }

    /** Makes the app's parts and starts what follows the settings (once, after unlock). */
    @OptIn(FlowPreview::class)
    private fun start(): AppContainer = synchronized(this) {
        started?.let { return it }
        check(androidx.core.os.UserManagerCompat.isUserUnlocked(this)) { "Minhad's settings cannot be read before the first unlock" }
        val container = AppContainer(this)
        started = container
        container.wear.start(container.scope)
        // (0.18.2) Off the main thread: every alert makes sure of its channels itself before it posts.
        // (Named in the language chosen in Minhad, and again when it changes.)
        container.scope.launch {
            container.settings.settings.map { it.language }.distinctUntilChanged().collect {
                chosenLanguage = it.lang?.tag
                AlertNotifications.ensureChannels(this@NoorApplication)
            }
        }
        // (0.18.2) The small preference files the first screen reads, loaded in the background now, so that the first
        // frame does not wait for the disk (StrictMode found the home sky's quality read there).
        container.firstScreenFiles = container.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (n in arrayOf("noor_ui", "minhad_permissions")) runCatching { getSharedPreferences(n, MODE_PRIVATE).all }
        }
        // (0.33) What the first screen waits for, begun at once and side by side, instead of one after the other when
        // each is first asked for: the sound library's list (the settings cannot be read without it: sounds no longer
        // in it are replaced), and, once the settings are read, the home screen's own day: the place, its authority's
        // official timetable (a file read and parsed), yesterday's, today's and tomorrow's times and today's Sun path.
        // All of these are kept by the code that works them out (SoundLibrary, OfficialTimetables, the engine's days,
        // the Sun paths), so the home screen finds them already there: the same values, sooner.
        container.scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.noor.alerts.SoundLibrary.get(this@NoorApplication) } }
        container.scope.launch { runCatching { warmFirstDay(container) } }
        // (0.33) The app's own type (IBM Plex Sans Arabic's five weights, Reem Kufi), read and made ready here, off the
        // main thread. Until 0.32 each was made the first time a text in it was measured, on the main thread, most of
        // them while the first frame was laid out. Android keeps a typeface once made (androidx's TypefaceCompat, by
        // the font's resource): the pages, the widgets and the notification are handed these same ones.
        container.ownType = container.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (id in intArrayOf(R.font.plex_arabic_medium, R.font.plex_arabic_regular, R.font.plex_arabic_semibold, R.font.plex_arabic_light, R.font.reem_kufi, R.font.plex_arabic_bold)) {
                runCatching { androidx.core.content.res.ResourcesCompat.getFont(this@NoorApplication, id) }
            }
        }
        // The home sky's tables (a fraction of a second), built in the background before the first screen needs them.
        // (0.33) Begun when a screen is about to be made, a few milliseconds after the app's start, not at every start
        // of the process: started for an alarm, a widget's update, the boot or the watch, the app has no screen, and
        // built them (a fraction of a second of the processor each time) for nothing; a widget that draws the sky
        // builds what it needs itself, as it always did when it came first. And without the 0.9.9 cloud pictures,
        // which were decoded here too (a picture of 2048 x 832, 7 MB of memory kept for as long as the app ran): since
        // 0.22 the home sky draws the clouds of the real sceneries (SetClouds) and no longer draws those (nor
        // do the widgets).
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private val warmed = java.util.concurrent.atomic.AtomicBoolean(false)
            private fun warm() {
                if (warmed.compareAndSet(false, true)) container.scope.launch(kotlinx.coroutines.Dispatchers.Default) { com.noor.app.ui.today.Atmosphere.warmUp() }
            }
            override fun onActivityPreCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = warm()
            // (Android 8 and 9 do not say "about to be made": there, as its making begins.)
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = warm()
            override fun onActivityStarted(activity: android.app.Activity) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivityStopped(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        // (Testing only) A tester's demo the app was closed during gives the user's own scenery back.
        container.scope.launch { runCatching { com.noor.app.testing.Tester.restoreAfterDemo(this@NoorApplication) { container.settings.setScenery(it) } } }
        container.scope.launch { runCatching { adhanMigrations(this@NoorApplication, container.settings) } }
        // (21 December 2026) The next ring's picture drawn again when its language, scene or weather changes in its last minutes.
        runCatching { com.noor.app.adhan.RingPicture.watch(this, container.scope) }
        lastLocales = resources.configuration.locales
        container.scope.launch {
            val s = container.settings.current()
            LocationWorker.sync(this@NoorApplication, s.backgroundUpdates && container.location.hasBackgroundPermission())
            // (0.35 bug hunt) The alarms armed again twice a day, should Android have removed them (exact alarms revoked).
            runCatching { com.noor.app.data.AlertsSafetyWorker.ensure(this@NoorApplication) }
        }
        // (0.36, weather alerts) The weather's background refresh follows the Real weather switch; each new forecast is
        // handed on (alerts; the widgets and the watch hook in there): com.noor.app.weather.WeatherUpdates.
        runCatching { com.noor.app.weather.WeatherUpdates.start(this) }
        // (25 December 2026) The settings' exact copy, for the day their file is damaged on the disk ([SettingsCopy]).
        container.scope.launch { runCatching { container.settings.keepCopy() } }
        // Re-arm alerts whenever anything that changes the times or the choices changes (place, authority, offsets,
        // alert settings). Debounced so dragging a slider does not re-arm on every step.
        container.scope.launch {
            container.settings.settings
                // (0.33) The eight weeks of times worked out once for the three followers here and the pages
                // ([com.noor.app.data.DailyConfig]: exactly configFor(s, 0L, tables)); each worked them out itself,
                // three times at every start and at every change of a setting.
                .map { com.noor.app.data.DailyConfig.get(it, container.timetables) }
                .distinctUntilChanged()
                .debounce(400)
                .collect {
                    AlertScheduler.reschedule(this@NoorApplication)
                    container.watchSounds.syncIfNeeded(it?.alerts)
                }
        }
        // When Noor draws the notification's countdown itself (its digits differ from Android's), it ticks only while the
        // screen is on: rebuilt when the screen comes on, stopped when it goes off.
        runCatching {
            val screen = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    // (0.33) The widgets' update left out while the screen was off.
                    if (i.action == Intent.ACTION_SCREEN_ON) com.noor.app.widget.Widgets.screenOn(c)
                    // (0.22.4) While the countdown's service runs, it answers the screen itself.
                    if (com.noor.app.notify.StatusCountdownService.running) return
                    if (i.action == Intent.ACTION_SCREEN_OFF) com.noor.app.notify.StatusTicker.stop()
                    else com.noor.app.notify.StatusNotification.refreshAsync(c)
                }
            }
            registerReceiver(screen, android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        }
        // (0.35 bug hunt C10) A widget dark or light as the phone is, or in the wallpaper's colours, follows a change of
        // either at once while Minhad's process lives (until 0.34 a Date widget waited for the next quarter hour).
        runCatching {
            var night = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            registerComponentCallbacks(object : android.content.ComponentCallbacks {
                override fun onConfigurationChanged(c: android.content.res.Configuration) {
                    val now = c.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    if (now != night) { night = now; com.noor.app.widget.Widgets.refreshAsync(this@NoorApplication) }
                }
                @Deprecated("Deprecated in Java") override fun onLowMemory() = Unit
            })
            if (android.os.Build.VERSION.SDK_INT >= 27) android.app.WallpaperManager.getInstance(this).addOnColorsChangedListener(
                { _, _ -> com.noor.app.widget.Widgets.refreshAsync(this@NoorApplication) }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
        // The persistent notification follows the same things, plus its own switch and the display choices.
        container.scope.launch {
            container.settings.settings
                .map { s -> Triple(Triple(s.statusNotification, s.elapsedAfterPrayer, s.statusBarChip), com.noor.app.data.DailyConfig.get(s, container.timetables), Triple(s.language, s.numerals, s.timeFormat)) }
                .distinctUntilChanged()
                .debounce(300)
                .collect { com.noor.app.notify.StatusNotification.refresh(this@NoorApplication) }
        }
        // (0.35) The in-app Vibration switch, kept where a touch reads it without waiting (ui/components/Haptics.kt).
        container.scope.launch {
            container.settings.settings.map { it.vibration }.distinctUntilChanged().collect { com.noor.app.ui.components.Haptics.inApp = it }
        }
        // The home-screen widgets follow the place, the times and the display choices, and the scenery.
        container.scope.launch {
            container.settings.settings
                .map { s -> Triple(s.elapsedAfterPrayer to s.scenery, com.noor.app.data.DailyConfig.get(s, container.timetables), Triple(s.language, s.numerals, s.timeFormat)) }
                .distinctUntilChanged()
                .debounce(500)
                .collect { com.noor.app.widget.Widgets.refresh(this@NoorApplication) }
        }
        container
    }
}

/** (0.33) Works out ahead what the home screen's first state is made of ([com.noor.app.ui.today.TodayViewModel]'s own calls). */
internal suspend fun warmFirstDay(container: AppContainer) {
    val s = container.settings.settings.first()
    val place = com.noor.app.data.PrayerProvider.place(s) ?: return
    val profile = com.noor.app.data.PrayerProvider.profile(s, place)
    val today = java.time.Instant.now().atZone(place.zone).toLocalDate()
    for (d in longArrayOf(0, -1, 1)) com.noor.app.data.PrayerProvider.resolve(today.plusDays(d), place, profile, s, container.timetables)
    com.noor.app.ui.today.SunPaths.of(today, place.point, place.zone)
}

/**
 * The one-time changes to the alert settings, each run once on a phone (remembered in "noor_migrations"):
 * - (0.24.1) The Adhan at its full volume from the start became the default (the owner); the old default, a 10-second
 *   rise, was changed on phones that still had it (any other value was taken as chosen, and kept).
 * - (0.26) Every rise is turned off, whatever its length, the prayers' and the alarms' (the owner, 27 November 2026: "why
 *   is it that the Adhan is still starting up gradually? I want it to be on its normal volume from the beginning"; a
 *   phone left at 5, 20 or 30 seconds by an earlier version still rose). From 0.26 "Start softly" is each prayer's own
 *   switch, off unless the user turns it on.
 */
internal suspend fun adhanMigrations(context: Context, settings: SettingsRepository) {
    val prefs = context.getSharedPreferences("noor_migrations", 0)
    if (!prefs.getBoolean("adhan_full_from_start", false)) {
        settings.updateAlerts(tell = false) { a -> if (a.gradualSeconds == 10) a.copy(gradualSeconds = 0) else a }
        prefs.edit().putBoolean("adhan_full_from_start", true).apply()
    }
    if (!prefs.getBoolean("adhan_full_from_start_026", false)) {
        settings.updateAlerts(tell = false) { it.fullVolumeFromStart() }
        prefs.edit().putBoolean("adhan_full_from_start_026", true).apply()
    }
}
