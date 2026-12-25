package com.noor.app

import androidx.compose.ui.draw.drawBehind
import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.noor.app.ui.components.glassEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.platform.LocalDensity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.adhan.AdhanScreen
import com.noor.app.ui.adhan.MySoundsScreen
import com.noor.app.ui.adhan.PrayerAlertScreen
import com.noor.app.ui.adhan.SoundLibraryScreen
import com.noor.app.ui.components.Hairline
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.components.NoorMotion
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.animationsOn
import com.noor.app.ui.components.systemAllowsAmbientMotion
import com.noor.app.ui.onboarding.OnboardingScreen
import com.noor.app.ui.opening.LaunchScreenStays
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.opening.Opening
import com.noor.app.ui.opening.OpeningMode
import com.noor.app.ui.opening.OpeningState
import com.noor.app.ui.opening.OpeningVeil
import com.noor.app.ui.qibla.QiblaScreen
import com.noor.app.ui.settings.SettingsScreen
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.TodayScreen
import com.noor.app.ui.watch.WatchScreen
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant

class MainActivity : AppCompatActivity() {
    /** The opening (0.14): one for the activity, so the launch screen, the veil and the home screen share its clock. */
    private val opening = OpeningState()
    /** The settings as first read: with them the first real frame can be drawn, and the launch screen let go. */
    private var first by mutableStateOf<AppSettings?>(null)
    private var stoppedAt = 0L
    /** (0.23) The page a home-screen widget's tap asks for (a [com.noor.app.widget.WidgetTap]'s name), until it is opened. */
    private var widgetOpen by mutableStateOf<String?>(null)
    /**
     * (Journeys, 25 December 2026) The launch screen has gone. Its library then sets the theme's own bar icons, white, over
     * those of the page: where no opening follows (Android had taken the screen away while the app went on running) they
     * stayed white on a light page until another page was opened. So the page sets its own once more.
     */
    private var launchGone by mutableStateOf(false)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(com.noor.app.widget.Widgets.EXTRA_OPEN)?.let { widgetOpen = it }
    }

    /**
     * (Polish hunt, 16 December 2026) Upright on a phone; free to turn on a tablet or an opened foldable. On its side a
     * phone left the home screen too little height: the countdown stood on the Sun's path, the tab bar covered Dhuhr's
     * time and Isha's row, and the sky stopped short of both edges. Apple Weather and Muslim Pro stand upright on a phone
     * too. From [PHONE_BELOW] dp (the smallest side) nothing is asked, as before: Android 16 ignores such a request
     * on large screens anyway. Asked again at every change of size (this activity handles those itself, so a foldable
     * opened or closed does not rebuild it).
     */
    private fun followScreen(smallestWidthDp: Int) {
        val want = orientationFor(smallestWidthDp)
        if (requestedOrientation != want) requestedOrientation = want
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        followScreen(newConfig.smallestScreenWidthDp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThrowStart.begin(this)
        val splash = installSplashScreen()
        // The bars start as over the dusk of the launch screen (light icons); the app's frame sets them per page after.
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        super.onCreate(savedInstanceState)
        followScreen(resources.configuration.smallestScreenWidthDp)
        val container = (application as NoorApplication).container
        val settingsFlow = container.settings.settings
        // (0.35 bug hunt C8) Only a fresh start follows a widget's tap: the launch intent is kept when Android restores the
        // app or rebuilds it for a change of language, and until 0.34 the app jumped back to the page the tap had asked for.
        // (Journeys, 25 December 2026) Nor is it followed again from Android's recent apps: Back ends a screen a widget
        // opened, and hours later the list started it with the old tap's intent, on the old tap's page.
        val again = savedInstanceState != null || (intent?.flags ?: 0) and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        widgetOpen = if (again) null else intent?.getStringExtra(com.noor.app.widget.Widgets.EXTRA_OPEN)
        val restored = savedInstanceState != null

        // The launch screen stays until the first real frame is there (no blank page in between), and then hands over
        // to the opening's veil, which draws the same dusk and the same mark where the launch screen had it.
        // (25 December 2026) A real frame of the home screen, too: it was let go for one with only the waiting circle under
        // the veil, and the home screen was made after it, inside the 2 seconds Android gives (see [LaunchScreenStays]).
        opening.cover()
        splash.setKeepOnScreenCondition { (first == null || (!ThrowStart.old && opening.pending > 0)).also { stays -> if (!stays) opening.uncover() } }
        splash.setOnExitAnimationListener { provider -> launchScreenGone(provider) }
        lifecycleScope.launch {
            val s = settingsFlow.first()
            val home = s.onboardingDone && startRoute() == null
            // (0.33) What the first frame would otherwise ask the disk and Android for on the main thread, asked here
            // behind the launch screen, off the main thread: the first screen's preference files (loaded since the
            // app's start), and what the home sky keeps for good once it knows it (the graphics level for this phone,
            // whether the real sky can run, the drawn sky's quality, the scenery's skyline). The same answers, kept
            // by the same code; the first frame finds them already there.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                container.firstScreenFiles.join()
                // (The place: its first working out loads the list of cities; the first frame asks for it again.)
                runCatching { PrayerProvider.place(s) }
                if (home) runCatching {
                    val app = applicationContext
                    com.noor.app.ui.today.SkyQuality.load(app)
                    val level = com.noor.app.sky.SkyLevels.resolve(app, s.skyGraphics)
                    if (level == com.noor.app.sky.SkyLevel.HIGH && com.noor.app.sky.RealSky.usable(app, s.skyGraphics) && PrayerProvider.place(s) != null) {
                        com.noor.app.sky.RealSky.skyline(app, com.noor.app.sky.Biome.of(s.scenery))
                    }
                    // (0.18) The home screen's sky gets ready behind the launch screen.
                    com.noor.app.sky.RealSky.prewarm(app, s)
                }
            }
            // (0.27) A start while Minhad was running gets the brief opening; a rebuild (language, theme) none.
            opening.begin(Opening.modeAtStart(animationsOn(this@MainActivity), home = home, restored = restored))
            first = s; ThrowStart.say("settings ready")
        }

        setContent {
            val live by settingsFlow.collectAsState(initial = null)
            val settings = live ?: first
            val s = settings ?: AppSettings()
            NoorTheme(s.theme, rememberSun(s)) {
                CompositionLocalProvider(LocalAmbientMotion provides systemAllowsAmbientMotion(), LocalOpening provides opening) {
                    NoorBackground {
                        if (settings != null) NoorRoot(s, opening, startRoute(), widgetOpen, launchGone) { widgetOpen = null } else LaunchScreenStays()
                        OpeningVeil(opening)
                    }
                }
            }
        }
        ThrowStart.watch(this) { !opening.held }
        ThrowHold.begin(this)
    }

    /** Android hands the launch screen over: its mark's place to the opening, whose clock starts; then it is taken away. */
    internal fun launchScreenGone(provider: androidx.core.splashscreen.SplashScreenViewProvider) {
        ThrowStart.say("handover")
        if (ThrowHold.after > 0) ThrowHold.stop(ThrowHold.after)
        opening.mark = runCatching {
            val v = provider.iconView
            val at = IntArray(2).also(v::getLocationInWindow)
            if (v.width > 0 && v.height > 0) Rect(at[0].toFloat(), at[1].toFloat(), (at[0] + v.width).toFloat(), (at[1] + v.height).toFloat()) else null
        }.getOrNull()
        opening.start()
        if (ThrowHold.remove > 0) android.os.Handler(mainLooper).postDelayed({ provider.remove(); launchGone = true }, ThrowHold.remove.toLong()) else { provider.remove(); launchGone = true }
    }

    /**
     * Debug builds only (0.33: and the bench build, which measures; never the release build): a page to open directly
     * (`adb shell am start ... --es noor.route cities`), for the device tests.
     */
    private fun startRoute(): String? = if (BuildConfig.TEST_ROUTES) intent?.getStringExtra("noor.route") else null

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Back after a long while: the home screen comes in again (its sky runs to now, its times settle); no veil.
        val away = if (stoppedAt > 0L) SystemClock.elapsedRealtime() - stoppedAt else 0L
        stoppedAt = 0L
        // (0.22.4) Minhad on screen is a moment Android lets the countdown's service start: if Android ended it while
        // the app was closed, the notification is rebuilt and held again (the countdown with its seconds).
        if (!com.noor.app.notify.StatusCountdownService.running) com.noor.app.notify.StatusNotification.refreshAsync(this)
        // (0.34) Counts the day for the one card about support, and finishes a payment only if one is known to be waiting.
        com.noor.app.support.Support.appOpened(this)
        if (Opening.replaysOnReturn(away, animationsOn(this), opening.onHome)) opening.begin(OpeningMode.FULL, veil = false, now = true)
    }

    /**
     * 0.18: the app's language can also be changed in Android's own settings ("App languages", Android 13+); the stored
     * choice follows it, so notifications, the notification bar, widgets and the watch speak the same language.
     */
    override fun onResume() {
        super.onResume()
        val tag = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]?.language ?: ""
        // (0.34: by the language a tag names, so Indonesian's "in" and "id" are one.)
        val named = com.noor.prayer.text.Langs.byTag(tag)
        val lang = com.noor.app.data.Language.entries.firstOrNull { named != null && it.lang == named } ?: com.noor.app.data.Language.SYSTEM
        val repo = (application as NoorApplication).container.settings
        lifecycleScope.launch {
            if (repo.current().language != lang) {
                repo.setLanguage(lang); com.noor.alerts.AlertNotifications.ensureChannels(this@MainActivity)
                // (Bug hunt, 10 December 2026) Changed from Android's own "App languages" page: the saved places named in
                // the new language too, as a change in Minhad's settings does (they stayed in the old one).
                val container = (application as NoorApplication).container
                val l = com.noor.prayer.text.Langs.of(lang.tag, android.content.res.Resources.getSystem().configuration.locales[0])
                container.scope.launch { runCatching { container.location.nameIn(l) } }
            }
        }
    }
}

/** The Sun's height where the user is (degrees) and whether it is after noon, re-evaluated every minute: the pages' sky. */
@Composable
fun rememberSun(s: AppSettings): Pair<Double, Boolean>? {
    val place = remember(s) { PrayerProvider.place(s) } ?: return null
    val minute = com.noor.app.ui.components.momentNow(60_000).epochSecond / 60
    return remember(place, minute) {
        runCatching {
            val now = Instant.now()
            val e = SunPath.elevation(now, place.point)
            e to (SunPath.elevation(now.plusSeconds(600), place.point) < e)
        }.getOrNull()
    }
}

internal object Routes {
    const val ONBOARDING = "onboarding"
    const val PRAYERS = "prayers"
    const val WATCH = "watch"
    /** 0.18: Minhad Studio, the watch-face editor (from the Watch page). */
    const val WATCH_STUDIO = "watch/studio"
    /** 0.35: the Studio opened straight into editing the face in use (the Watch page's watch and its "Edit face"). */
    const val WATCH_STUDIO_EDIT = "watch/studio/edit"
    /** 0.32: how to put Minhad on the watch, in the app itself (until 0.31 a page on GitHub, which is private). */
    const val WATCH_GUIDE = "watch/guide"
    const val QIBLA = "qibla"
    const val SETTINGS = "settings"
    const val CITIES = "cities"
    const val SCENERY = "scenery"
    /** 0.24: Settings → Widgets. */
    const val WIDGETS = "widgets"
    /** 0.27: Settings → About Minhad → Privacy policy, shown in the app itself (docs/PRIVACY.md). */
    const val PRIVACY = "settings/privacy"
    /** 0.35: Settings → Send feedback (ui/feedback); the Language page's "Suggest a correction" opens it on Translation. */
    const val FEEDBACK = "settings/feedback"
    const val FEEDBACK_TRANSLATION = "settings/feedback/translation"
    /** 0.34: Settings → Support Minhad (ui/support). */
    const val SUPPORT = "settings/support"
    /** 0.27: the times of du'a (ui/dua), from the home screen's sign and the date sheet. */
    const val DUA = "dua"
    /** 0.27: the Moon page (ui/moon), opened by a tap on the Moon in the home sky. */
    const val MOON = "moon"
    /** The month's timetable (ui/timetable): "timetable/now", or a month, "timetable/2026-11", "timetable/h1448-9". */
    const val TIMETABLE = "timetable/{month}"
    fun timetable(month: com.noor.app.ui.timetable.TableMonth? = null) = "timetable/${month?.arg ?: "now"}"
    const val ADHAN = "adhan"
    const val ADHAN_PRAYER = "adhan/prayer/{p}"
    const val ADHAN_LIBRARY = "adhan/library"
    const val ADHAN_SOUNDS = "adhan/sounds"
    const val ADHAN_HISTORY = "adhan/history"
    /** 0.32: the Adhan tab's "Devices and silent mode" page by itself, from the Galaxy Watch page's "Alerts ring on". */
    const val ADHAN_DEVICES = "adhan/devices"
    /** 0.16: the voices, for one prayer ("adhan/voice/FAJR") or every prayer ("adhan/voice/ALL"). */
    const val ADHAN_VOICE = "adhan/voice/{p}"
    fun adhanVoice(p: Prayer?) = "adhan/voice/${p?.name ?: "ALL"}"
    fun adhanPrayer(p: Prayer) = "adhan/prayer/${p.name}"
    /** 0.17: one alarm before or after a prayer ("adhan/alarm/3"); 0 = a new one. */
    const val ADHAN_ALARM = "adhan/alarm/{id}"
    fun adhanAlarm(id: Int) = "adhan/alarm/$id"
    // 0.15.2: four, in the order of use (the owner: the watch "should just be put in the settings"): the watch's page
    // opens from Settings, set up once and left.
    val tabs = listOf(PRAYERS, QIBLA, ADHAN, ALARMS, SETTINGS)
    /** (The owner, 10 December 2026) The alarms have a tab of their own: the Adhan page's "Alarms" section, on its own. */
    const val ALARMS = "alarms"
    /**
     * (0.36) The tab bar's five: the weather has a tab of its own (the owner, 9 December 2026: "put the weather app at the
     * bottom ... with them"). It is not a page of its own: it opens the weather on the home screen ([WEATHER] is only the
     * tab bar's name for that).
     */
    const val WEATHER = "weather"
    // (The owner, 10 December 2026: "I don't want the weather to be in the navigation bar. Instead, you should put the
    // alarms in the navigation bar ... today, qibla, adhan, alarms, settings, and the weather would be accessible just by
    // clicking the temperature in the corner.")
    val bar = listOf(PRAYERS, QIBLA, ADHAN, ALARMS, SETTINGS)
    /**
     * Pages that are a task of their own, shown without the tab bar (0.15: every other page keeps it). 0.26: the alarm
     * editor too, as Samsung's Clock has it: its Cancel and Save are at its foot, where the tab bar would be.
     */
    val withoutTabBar = setOf(ONBOARDING, CITIES, WATCH_STUDIO, WATCH_STUDIO_EDIT, ADHAN_ALARM)
}

// How pages come and go (0.25), as on an iPhone. Tabs are siblings: they cross-fade, the new one settling from a touch
// smaller. A page pushed from another slides in from the side one reads towards (the right in English, the left in
// Arabic) while the page under it draws back a little way and dims; going back is the same film run backwards, so the
// system's back gesture (Android 14 and later, predictive back) can pull the page off by hand and show the one under it.
private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>
private fun Scope.betweenTabs() = targetState.destination.route in Routes.tabs && initialState.destination.route in Routes.tabs
private val push = tween<androidx.compose.ui.unit.IntOffset>(NoorMotion.Page, easing = NoorMotion.Glide)
// (0.33) The welcome hands its sky over to the home screen's: the one dissolves into the other, nothing slides.
private fun Scope.fromWelcomeToHome() = initialState.destination.route == Routes.ONBOARDING && targetState.destination.route == Routes.PRAYERS
private const val HandOver = 460
private val tabEnter: Scope.() -> EnterTransition = {
    if (fromWelcomeToHome()) fadeIn(tween(HandOver, easing = NoorMotion.Ease))
    else if (betweenTabs()) fadeIn(tween(NoorMotion.Standard, easing = NoorMotion.Ease)) + scaleIn(tween(NoorMotion.Standard, easing = NoorMotion.Ease), initialScale = 0.985f)
    else slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, push) { (it * 0.42f).toInt() } + fadeIn(tween(NoorMotion.Quick + 60))
}
private val tabExit: Scope.() -> ExitTransition = {
    if (fromWelcomeToHome()) fadeOut(tween(HandOver, easing = NoorMotion.Ease))
    else if (betweenTabs()) fadeOut(tween(NoorMotion.Quick))
    else slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, push) { (it * 0.14f).toInt() } + fadeOut(tween(NoorMotion.Quick))
}
private val popEnter: Scope.() -> EnterTransition = {
    if (betweenTabs()) fadeIn(tween(NoorMotion.Standard, easing = NoorMotion.Ease))
    else slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, push) { (it * 0.14f).toInt() } + fadeIn(tween(NoorMotion.Standard, easing = NoorMotion.Ease))
}
private val popExit: Scope.() -> ExitTransition = {
    if (initialState.destination.route in Routes.tabs) fadeOut(tween(NoorMotion.Quick))
    else slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, push) { (it * 0.42f).toInt() } + fadeOut(tween(NoorMotion.Quick + 60))
}

@Composable
private fun NoorRoot(s: AppSettings, opening: OpeningState, debugRoute: String?, widgetOpen: String? = null, launchGone: Boolean = false, onWidgetOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    // Where the app starts is decided once. (Were it read from the settings each time, finishing the welcome page
    // would rebuild the whole navigation on the home screen, and "Choose a city instead" would never reach the list.)
    val start = remember { if (s.onboardingDone) Routes.PRAYERS else Routes.ONBOARDING }
    val route = entry?.destination?.route ?: start
    // 0.15: the tab bar stays on every page of a tab, as on iOS (a page opened from a tab is still in that tab: the
    // way back to the others is always in view), except the welcome page and the location chooser, which are tasks of
    // their own (a keyboard, a map). The tab lit is the tab the page was opened from: the nearest in the back stack.
    val stack by nav.currentBackStack.collectAsState()
    val inTab = remember(stack, route) { stack.lastOrNull { it.destination.route in Routes.tabs }?.destination?.route ?: Routes.PRAYERS }
    val topLevel = route !in Routes.withoutTabBar
    // (0.27) How many times each tab was tapped while one was in it: each tab's first page reads its own count
    // ([LocalTabReselect]), so a tap on another tab never sends this one back to its first page.
    val taps = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    val dark = NoorTheme.colors.isDark
    SideEffect { opening.onHome = route == Routes.PRAYERS }

    // Status bar icons: white over the Today sky, over the opening's dusk and in the dark theme, dark on light pages.
    val view = LocalView.current
    val veiled = opening.veiled
    val picture = com.noor.app.ui.components.PageBars.darkGround.takeIf { !veiled }
    val lightPage = if (picture != null) !picture else !dark && !veiled && route != Routes.PRAYERS && route != Routes.ONBOARDING
    val weather = route == Routes.PRAYERS && com.noor.app.ui.weather.WeatherNav.open.value
    // (And once more when the launch screen has gone: MainActivity.launchGone.)
    androidx.compose.runtime.key(launchGone) {
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = lightPage
                    // (0.33: the welcome's foot is the page's own colour, as the home screen's.)
                    // (25 December 2026: the weather, opened over it, is dark down to the foot.)
                    isAppearanceLightNavigationBars = if (picture != null) !picture else !dark && !veiled && !weather
                }
            }
        }
    }

    LaunchedEffect(Unit) { debugRoute?.let { r -> runCatching { nav.navigate(r) } } }

    fun openTab(r: String) {
        // The tab one is in, tapped again: back to its first page (as on iOS), not a new copy of it, from any depth.
        // (0.27, the owner: "sometimes it works, sometimes it doesn't". Three causes until 0.26. (1) The page on show
        // and the tab were the values captured when this function was last made, and the tab bar is handed it as a
        // reference to a local function: Kotlin's function references are equal whatever they captured, so Compose
        // skipped the tab bar and kept the old one whenever the tab and the fade were unchanged, e.g. from Settings to
        // Galaxy Watch: the tap then took the watch page for Settings itself and popped nothing. Now they are read from
        // the back stack at the moment of the tap. (2) A page pushed from one of Settings' own pages (About → the sound
        // library) was popped, but Settings stayed on the page it had pushed from: the count that sends Settings to its
        // first page was raised only when Settings itself was on show; now it is raised always. (3) The count was one
        // for all the tabs, so a tap on the lit Today tab sent Settings back to its first page the next time it was
        // shown; now each tab has its own.)
        val now = nav.currentBackStackEntry?.destination?.route
        val tabNow = nav.currentBackStack.value.lastOrNull { it.destination.route in Routes.tabs }?.destination?.route ?: Routes.PRAYERS
        if (r == tabNow) {
            if (now != r) nav.popBackStack(r, inclusive = false)
            taps[r] = (taps[r] ?: 0) + 1
            return
        }
        nav.navigate(r) {
            popUpTo(Routes.PRAYERS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // (0.23) A widget's tap: its page, as a tab (not before the welcome page is done).
    LaunchedEffect(widgetOpen) {
        val open = widgetOpen ?: return@LaunchedEffect
        if (s.onboardingDone) {
            // (0.37: "ALARMS", an alarm's notice before it rings: the Alarms tab.)
            val r = when (open) { "QIBLA" -> Routes.QIBLA; "ADHAN" -> Routes.ADHAN; "WATCH" -> Routes.SETTINGS; "ALARMS" -> Routes.ALARMS; else -> Routes.PRAYERS }
            runCatching { openTab(r) }
            // (0.35) "Update Minhad on your watch" (watchinstall/WatchUpdateNotifier.kt): the Watch page.
            if (open == "WATCH") runCatching { nav.navigate(Routes.WATCH) }
            // (0.36, weather alerts) A weather alert's tap ("WEATHER:RAIN"): the weather page, at its detail. (0.36 glance)
            // The Weather widget: the weather page on the home tab ("WEATHER"), or (Real weather off) its switch.
            if (open == "WEATHER_SETTINGS") runCatching { openTab(Routes.SETTINGS); nav.navigate(Routes.SCENERY) }
            else if (open.startsWith("WEATHER")) com.noor.app.ui.weather.WeatherAlertsNav.open(open)
        }
        onWidgetOpened()
    }

    // 0.25: what is new, once, to someone who had Minhad before this edition: over the home screen, when the opening
    // has finished (never in the debug hooks' direct routes, and never after the welcome page: see setOnboardingDone).
    if (com.noor.app.ui.components.WhatsNew.due(s.onboardingDone, s.newsSeen) && route == Routes.PRAYERS && !opening.active && debugRoute == null && widgetOpen == null) {
        val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as NoorApplication
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        com.noor.app.ui.components.WhatsNewSheet { scope.launch { app.container.settings.setNewsSeen(com.noor.app.ui.components.WhatsNew.EDITION) } }
    }

    // 0.15: the tab bar floats over the page (a capsule of glass, as on iOS 26), and the pages run on under it: their
    // last line can still be scrolled clear of it.
    AppFrame(topLevel, tabBar = {
        // (0.36) The weather page is its own app: the tab bar slides away while it is open on the home screen.
        // (0.36, the Weather tab) The bar stays while the weather is open, with Weather lit; it steps aside only for the
        // weather map, which takes the whole screen.
        val wx = com.noor.app.ui.weather.WeatherNav
        androidx.compose.animation.AnimatedVisibility(!(wx.mapOpen.value && route == Routes.PRAYERS),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it }) {
            NoorTabBar(inTab, { r ->
                when {
                    // (Bug hunt, 9 Dec 2026) To the home screen itself whenever it is not the page on show: from a page
                    // opened over Today (the Moon's), the tap did nothing (the tab was already Today), and the weather
                    // opened later by surprise.
                    r == Routes.WEATHER -> { wx.requestOpen(); if (nav.currentBackStackEntry?.destination?.route != Routes.PRAYERS) openTab(Routes.PRAYERS) }
                    r == Routes.PRAYERS && wx.open.value -> wx.requestClose()
                    // (Bug hunt) Today, tapped from elsewhere, is the prayers: the home screen kept the weather open with
                    // its own state, so Weather, then Qibla, then Today showed the weather.
                    r == Routes.PRAYERS -> { wx.requestClose(); openTab(r) }
                    else -> openTab(r)
                }
            }, fade = route != Routes.PRAYERS)
        }
    }) { content ->
        // (Second review) A page that scrolls keeps 24 dp free over the tab bar; the home screen and the pages without
        // the bar take the frame's padding as it is.
        val page = remember(content) { PaddingValues(top = content.calculateTopPadding(), bottom = content.calculateBottomPadding() + TabBarClear) }
        // (0.33 bug hunt) A page acts on the navigation only while it is the page on top. A second tap that lands before
        // the page has gone (two quick taps on Back, on a row, on Save) found the page still on screen, sliding out, and
        // acted again: Back twice from a page opened from Today popped Today too and left an empty screen; a row tapped
        // twice opened its page twice, so Back seemed to do nothing. A tap on the page that is coming in is unaffected.
        fun NavBackStackEntry.ifTop(action: () -> Unit) { if (nav.currentBackStackEntry === this) action() }
        NavHost(
            navController = nav, startDestination = start,
            enterTransition = tabEnter, exitTransition = tabExit, popEnterTransition = popEnter, popExitTransition = popExit,
        ) {
            composable(Routes.ONBOARDING) { e ->
                OnboardingScreen(content,
                    // (0.33) The location page opens over the welcome and closes back onto it: the welcome goes on from there.
                    onChooseCity = { e.ifTop { nav.navigate(Routes.CITIES) { launchSingleTop = true } } },
                    onFinished = { e.ifTop { nav.navigate(Routes.PRAYERS) { popUpTo(Routes.ONBOARDING) { inclusive = true } } } })
            }
            composable(Routes.PRAYERS) { e ->
                // 0.14: the place on the home screen opens the location page itself (it opened Settings before), and
                // a prayer's row opens that prayer's alert.
                CompositionLocalProvider(com.noor.app.ui.moon.LocalOpenMoon provides { e.ifTop { nav.navigate(Routes.MOON) { launchSingleTop = true } } }) {
                TodayScreen(content, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } }, onOpenSource = {},
                    onOpenPrayer = { e.ifTop { nav.navigate(Routes.adhanPrayer(it)) } }, onOpenTimetable = { e.ifTop { nav.navigate(Routes.timetable(it)) } },
                    onOpenDua = { e.ifTop { nav.navigate(Routes.DUA) } })
                }
            }
            composable(Routes.DUA) { e -> com.noor.app.ui.dua.DuaScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.MOON) { e -> com.noor.app.ui.moon.MoonScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.TIMETABLE) { e ->
                com.noor.app.ui.timetable.TimetableScreen(page, com.noor.app.ui.timetable.TableMonth.parse(e.arguments?.getString("month")),
                    onBack = { e.ifTop { nav.popBackStack() } }, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } })
            }
            composable(Routes.QIBLA) { e -> QiblaScreen(page, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } }) }
            composable(Routes.ADHAN) { e ->
                CompositionLocalProvider(LocalTabReselect provides (taps[Routes.ADHAN] ?: 0)) {
                AdhanScreen(page, onOpenPrayer = { e.ifTop { nav.navigate(Routes.adhanPrayer(it)) } },
                    onOpenLibrary = { e.ifTop { nav.navigate(Routes.ADHAN_LIBRARY) } }, onOpenMySounds = { e.ifTop { nav.navigate(Routes.ADHAN_SOUNDS) } },
                    onOpenHistory = { e.ifTop { nav.navigate(Routes.ADHAN_HISTORY) } }, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } },
                    onOpenVoice = { e.ifTop { nav.navigate(Routes.adhanVoice(null)) } }, onOpenAlarm = { e.ifTop { nav.navigate(Routes.adhanAlarm(it)) } },
                    only = 0)
                }
            }
            // (10 December 2026) The alarms' own tab: the same page's alarms, without the switch between the two.
            composable(Routes.ALARMS) { e ->
                CompositionLocalProvider(LocalTabReselect provides (taps[Routes.ALARMS] ?: 0)) {
                AdhanScreen(page, onOpenPrayer = { e.ifTop { nav.navigate(Routes.adhanPrayer(it)) } },
                    onOpenLibrary = { e.ifTop { nav.navigate(Routes.ADHAN_LIBRARY) } }, onOpenMySounds = { e.ifTop { nav.navigate(Routes.ADHAN_SOUNDS) } },
                    onOpenHistory = { e.ifTop { nav.navigate(Routes.ADHAN_HISTORY) } }, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } },
                    onOpenVoice = { e.ifTop { nav.navigate(Routes.adhanVoice(null)) } }, onOpenAlarm = { e.ifTop { nav.navigate(Routes.adhanAlarm(it)) } },
                    only = 1)
                }
            }
            composable(Routes.ADHAN_PRAYER) { e ->
                val p = e.arguments?.getString("p")?.let { n -> Prayer.entries.firstOrNull { it.name == n } } ?: Prayer.FAJR
                PrayerAlertScreen(page, p, onBack = { e.ifTop { nav.popBackStack() } }, onOpenMySounds = { e.ifTop { nav.navigate(Routes.ADHAN_SOUNDS) } },
                    onOpenLibrary = { e.ifTop { nav.navigate(Routes.ADHAN_LIBRARY) } }, onOpenVoice = { e.ifTop { nav.navigate(Routes.adhanVoice(p)) } })
            }
            composable(Routes.ADHAN_VOICE) { e ->
                val p = e.arguments?.getString("p")?.let { n -> Prayer.entries.firstOrNull { it.name == n } }
                com.noor.app.ui.adhan.VoiceScreen(page, p, onBack = { e.ifTop { nav.popBackStack() } })
            }
            composable(Routes.ADHAN_ALARM) { e ->
                com.noor.app.ui.adhan.AlarmScreen(page, e.arguments?.getString("id")?.toIntOrNull() ?: 0, onBack = { e.ifTop { nav.popBackStack() } })
            }
            composable(Routes.ADHAN_LIBRARY) { e -> SoundLibraryScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.ADHAN_SOUNDS) { e -> MySoundsScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.ADHAN_HISTORY) { e -> com.noor.app.ui.adhan.AlertHistoryScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.WATCH) { e ->
                WatchScreen(page, onOpenAdhan = { e.ifTop { nav.navigate(Routes.ADHAN_DEVICES) { launchSingleTop = true } } }, onBack = { e.ifTop { nav.popBackStack() } },
                    onOpenStudio = { e.ifTop { nav.navigate(Routes.WATCH_STUDIO) } }, onEditStudio = { e.ifTop { nav.navigate(Routes.WATCH_STUDIO_EDIT) } }, onOpenGuide = { e.ifTop { nav.navigate(Routes.WATCH_GUIDE) { launchSingleTop = true } } })
            }
            composable(Routes.WATCH_GUIDE) { e -> com.noor.app.ui.watch.WatchGuideScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.ADHAN_DEVICES) { e ->
                AdhanScreen(page, onOpenPrayer = { e.ifTop { nav.navigate(Routes.adhanPrayer(it)) } },
                    onOpenLibrary = { e.ifTop { nav.navigate(Routes.ADHAN_LIBRARY) } }, onOpenMySounds = { e.ifTop { nav.navigate(Routes.ADHAN_SOUNDS) } },
                    onOpenHistory = { e.ifTop { nav.navigate(Routes.ADHAN_HISTORY) } }, onOpenLocation = { e.ifTop { nav.navigate(Routes.CITIES) } },
                    onOpenVoice = { e.ifTop { nav.navigate(Routes.adhanVoice(null)) } }, onOpenAlarm = { e.ifTop { nav.navigate(Routes.adhanAlarm(it)) } },
                    onLeave = { e.ifTop { nav.popBackStack() } })
            }
            composable(Routes.WATCH_STUDIO) { e -> com.noor.app.ui.watch.studio.StudioScreen(content, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.WATCH_STUDIO_EDIT) { e -> com.noor.app.ui.watch.studio.StudioScreen(content, onBack = { e.ifTop { nav.popBackStack() } }, startCustomising = true) }
            composable(Routes.SETTINGS) { e ->
                CompositionLocalProvider(LocalTabReselect provides (taps[Routes.SETTINGS] ?: 0)) {
                    SettingsScreen(page, onOpenCities = { e.ifTop { nav.navigate(Routes.CITIES) } },
                        onOpenRoute = { r ->
                            // Another tab opens as a tab (keeping each tab's place); other pages open on top of Settings.
                            e.ifTop { if (r in Routes.tabs) openTab(r) else nav.navigate(r) }
                        })
                }
            }
            composable(Routes.PRIVACY) { e -> com.noor.app.ui.settings.PrivacyScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.FEEDBACK) { e -> com.noor.app.ui.feedback.FeedbackScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.FEEDBACK_TRANSLATION) { e ->
                com.noor.app.ui.feedback.FeedbackScreen(page, onBack = { e.ifTop { nav.popBackStack() } }, initial = com.noor.app.ui.feedback.FeedbackTopic.TRANSLATION)
            }
            composable(Routes.SUPPORT) { e -> com.noor.app.ui.support.SupportScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
            composable(Routes.CITIES) { e ->
                com.noor.app.ui.location.LocationScreen(content, onDone = {
                    // (From the welcome page there is nothing behind the location page: go on to the home screen.)
                    e.ifTop { if (nav.previousBackStackEntry != null) nav.popBackStack() else nav.navigate(Routes.PRAYERS) { popUpTo(Routes.CITIES) { inclusive = true } } }
                })
            }
            composable(Routes.SCENERY) { e -> com.noor.app.ui.settings.SceneryScreen(page, onBack = { e.ifTop { nav.popBackStack() } },
                // (0.36) "Open the weather": the home screen, with its weather open.
                onOpenWeather = { e.ifTop { com.noor.app.ui.weather.WeatherNav.requestOpen(); openTab(Routes.PRAYERS) } }) }
            composable(Routes.WIDGETS) { e -> com.noor.app.ui.settings.WidgetsScreen(page, onBack = { e.ifTop { nav.popBackStack() } }) }
        }
    }
}

/**
 * The frame of every page: the page and, on a tab's pages, the floating tab bar over its foot. The page's bottom
 * padding holds the bar, so its last line can always be scrolled clear of it, and the home screen fits its day above it.
 * (0.27: the tester's banner, which also stood here, went with the tester's options.)
 */
@Composable
internal fun AppFrame(topLevel: Boolean, tabBar: @Composable () -> Unit, page: @Composable (PaddingValues) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        val bars = WindowInsets.systemBars.asPaddingValues()
        // (0.33) Held sideways, a phone has its camera cut-out, and with three-button navigation its navigation bar, at
        // a side of the screen: the page stays clear of both (it ran under them: only the top and the foot were kept
        // clear). Upright there is nothing at the sides, and nothing changes. The sky behind the page still fills
        // the screen.
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))) {
            page(PaddingValues(top = bars.calculateTopPadding(), bottom = bars.calculateBottomPadding() + (if (topLevel) TabBarSpace else 0.dp)))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (topLevel) tabBar() else Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }
    }
}

/**
 * Counts the taps on the tab one is already in (0.15): a page that keeps pages of its own (Settings, the Adhan tab)
 * goes back to its first on a new count, as a tab does on iOS. 0 until the first such tap. (0.27) One count per tab,
 * provided to that tab's first page only, and raised by every such tap, from any depth.
 */
val LocalTabReselect = androidx.compose.runtime.compositionLocalOf { 0 }

/** How much of the foot of a tab's page the floating tab bar takes (over the navigation bar). */
internal val TabBarSpace = 64.dp + 10.dp + 8.dp

/**
 * (0.25, second review) What a page that scrolls keeps free over the bar besides: with [TabBarSpace]'s 8 dp, 24 dp, so
 * that its last row can be scrolled clear of the bar and of the fade over the page's foot ([TabBarFade]). The home
 * screen does not scroll and keeps its day right over the bar, so it is not given this.
 */
internal val TabBarClear = 16.dp

/**
 * (0.25, second review) The foot of a scrolling page fades into the page's own colour before it reaches the floating
 * tab bar, as what scrolls under an iPhone's bar loses itself in it: at 78% of glass the rows of a table were read
 * through the bar and ran into the tabs' names. No blur: it cannot be checked without a phone. The fade begins
 * [ABOVE] over the bar, is half there at the bar's upper edge and all but whole from its middle down.
 */
internal object TabBarFade {
    val ABOVE = 32.dp
    /** How much of the page's colour lies over the page [f] of the way from the fade's top (0) to the bar's middle (1). */
    fun alpha(f: Float): Float { val x = f.coerceIn(0f, 1f); return 0.94f * x * x * (3f - 2f * x) }
}

/**
 * Five destinations (0.15: a capsule of glass floating over the page, as the tab bar of iOS 26). The icon and its name;
 * the one on show sits in a lens of light that slides to the tab chosen, the others are quiet. A light tick confirms
 * the change. On a wide screen the capsule keeps to the middle. During the opening it rises into place.
 *
 * [fade]: the page under the bar scrolls, so its foot fades out behind the bar ([TabBarFade]); not on the home
 * screen, which fits its day above the bar and whose times stand right over it.
 */
@Composable
internal fun NoorTabBar(route: String?, onSelect: (String) -> Unit, fade: Boolean = true) {
    val c = NoorTheme.colors
    val foot = com.noor.app.ui.theme.LocalBackdrop.current.at(1f)
    val fading by animateFloatAsState(if (fade) 1f else 0f, tween(NoorMotion.Quick), label = "tabFade")
    val view = LocalView.current
    val opening = LocalOpening.current
    // (0.33) One action for good, which reads the tab on show when it is tapped: until 0.32 each tab's action was made
    // again with the route at every change of tab, so all four tabs looked changed and were composed again.
    val routeNow = rememberUpdatedState(route)
    val selectNow = rememberUpdatedState(onSelect)
    val go: (String) -> Unit = remember(view) { { r ->
        if (r != routeNow.value) com.noor.app.ui.components.Haptics.systemTap(view, HapticFeedbackConstants.CLOCK_TICK)
        selectNow.value(r)
    } }
    val index = Routes.bar.indexOf(route).coerceAtLeast(0)
    val lens by animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.72f, stiffness = 380f), label = "tabLens")
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth()
            .then(if (opening.arriving && opening.veil) Modifier.graphicsLayer {
                val p = opening.part(Opening.TAB_AT, Opening.RISE_MS)
                translationY = (1f - p) * size.height; alpha = p
            } else Modifier)
            .drawBehind {
                if (fading <= 0f) return@drawBehind
                // From ABOVE over the bar's upper edge to the bar's middle, then the same to the foot of the screen.
                val barTop = 8.dp.toPx(); val mid = barTop + 32.dp.toPx(); val top = barTop - TabBarFade.ABOVE.toPx()
                val steps = 8
                val stops = Array(steps + 1) { i -> (i / steps.toFloat()) to foot.copy(alpha = TabBarFade.alpha(i / steps.toFloat()) * fading) }
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*stops, startY = top, endY = mid),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(size.width, mid - top))
                drawRect(foot.copy(alpha = TabBarFade.alpha(1f) * fading), topLeft = androidx.compose.ui.geometry.Offset(0f, mid),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height - mid))
            }
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().height(64.dp)
                .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(shape).background(c.chrome).glassEdge(shape, c.glassEdge, c.glassEdgeLow).padding(5.dp),
        ) {
            val w = maxWidth / Routes.bar.size
            // The lens: a softer pane of light behind the tab on show.
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((w * lens).roundToPx(), 0) }.width(w).fillMaxHeight()
                .clip(shape).background(c.gold.copy(alpha = if (c.isDark) 0.16f else 0.15f)))
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                // (0.35) Minhad's own two signs held as the other two are (built once and remembered): painterResource
                // keeps a vector only weakly, and when the garbage collector had cleared it the next change of tab got
                // a new painter for each, so the Today and Qibla tabs were composed again though nothing of theirs had
                // changed (RecompositionLocksTest, now and then).
                Tab(route == Routes.PRAYERS, rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_tab_today)), stringResource(R.string.tab_today), w) { go(Routes.PRAYERS) }
                Tab(route == Routes.QIBLA, rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_kaaba)), stringResource(R.string.tab_qibla), w) { go(Routes.QIBLA) }
                Tab(route == Routes.ADHAN, rememberVectorPainter(Icons.Rounded.Mosque), stringResource(R.string.tab_adhan), w) { go(Routes.ADHAN) }
                Tab(route == Routes.ALARMS, rememberVectorPainter(Icons.Rounded.Alarm), stringResource(R.string.alarms_title), w) { go(Routes.ALARMS) }
                Tab(route == Routes.SETTINGS, rememberVectorPainter(Icons.Rounded.Settings), stringResource(R.string.tab_settings), w) { go(Routes.SETTINGS) }
            }
        }
    }
}

/** (0.35) The tab names' sizes: at most this much larger with Android's text size; never smaller than this (dp). */
internal object TabLabel {
    const val MOST_GROWTH = 1.5f
    const val MIN_DP = 7.5f
    /** The room kept free beside a name, and the least that is left of it beside one that does not fit otherwise. */
    val SIDE = 6.dp
    val LEAST_SIDE = 2.dp
    /** The line's height for the name's size (16 sp for 10.5 sp, as before), so a smaller name takes a shorter line. */
    val LINE = (16f / 10.5f).em
}

@Composable
private fun RowScope.Tab(selected: Boolean, icon: Painter, label: String, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = NoorTheme.colors
    // (Journeys, 25 December 2026) A name too long for its tab even at the smallest size goes as much closer to the tab's
    // edges as it needs ("Einstellungen" read "Einstellun…" at 320 dp, an ordinary phone at Android's largest display size);
    // such a tab is not clipped round, which would shave the name's ends. Measured as it is widest, chosen, so that nothing
    // moves with a tap.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val smallest = MaterialTheme.typography.labelSmall.copy(fontSize = (TabLabel.MIN_DP / density.fontScale).sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
    val side = remember(label, width, density, smallest) {
        val needs = with(density) { (measurer.measure(label, smallest, softWrap = false, maxLines = 1).size.width + 2).toDp() }
        ((width - needs) / 2).coerceIn(TabLabel.LEAST_SIDE, TabLabel.SIDE)
    }
    // (0.33) The two colours' glide is read where it is drawn, not here. Read here, every frame of it composed the tab
    // again (the tab left and the tab chosen, some twenty times in all at each change of tab, in the very frames in which
    // the new page is being made). The icon is drawn as Material's Icon draws it, with the tint of the moment, and the
    // name is the text Material's Text is made of, its colour given when it draws: the same drawing as before.
    val tint = animateColorAsState(if (selected) c.gold else c.textSecondary, tween(NoorMotion.Quick), label = "tabTint")
    val text = animateColorAsState(if (selected) c.goldText else c.textSecondary, tween(NoorMotion.Quick), label = "tabText")
    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "tabLift")
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).fillMaxHeight().then(if (side < TabLabel.SIDE) Modifier else Modifier.clip(RoundedCornerShape(50))).pressScale(source, 0.92f)
            .clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = com.noor.app.ui.components.withTick(onClick))
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        // (As Material's Icon draws its painter, in a box of the icon's own 24 dp: the painter over the whole box, tinted.)
        Box(Modifier.size(24.dp).graphicsLayer { val k = 1f + 0.08f * lift; scaleX = k; scaleY = k }
            .drawBehind { with(icon) { draw(size, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint.value)) } })
        Spacer(Modifier.height(2.dp))
        // (0.35 bug hunt) Whole in every language: "Einstellungen" was cut to "Einstellun…" on a 360 dp phone at 130 %
        // text, "Aujourd'hui" and "Настройки" at 200 %. The name grows with Android's text size up to half as large
        // again (beyond that it no longer fitted the bar's height either), and where it would not fit its tab it is set
        // a little smaller, never below [TabLabel.MIN_DP], rather than cut (as an iPhone's tab bar does).
        val fs = LocalDensity.current.fontScale
        // (Made again when the text size changes: Compose 1.8 keeps a text's first sizing rule when only the rule changes.)
        key(fs) {
            // (Kept off the tab's rounded ends, which would shave the first and last letters of a name that fills it.)
            androidx.compose.foundation.text.BasicText(label, Modifier.padding(horizontal = side),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = TabLabel.LINE, letterSpacing = 0.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = { text.value }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                    minFontSize = (TabLabel.MIN_DP / fs).sp, maxFontSize = (10.5f * minOf(fs, TabLabel.MOST_GROWTH) / fs).sp, stepSize = (0.25f / fs).sp))
        }
    }
}

/** Below this smallest width (dp) the screen is a phone's, and the app stands upright ([orientationFor]). */
internal const val PHONE_BELOW = 600

/** The orientation the app asks for on a screen whose smaller side is [smallestWidthDp]: upright on a phone, free above. */
internal fun orientationFor(smallestWidthDp: Int): Int =
    if (smallestWidthDp in 1 until PHONE_BELOW) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

/** THROWAWAY: the start's steps and the main thread's long pieces of work, to the log (tag NOORL). */
internal object ThrowStart {
    @Volatile var old = false
    private var from = 0L
    private var gone = 0L
    fun say(what: String) { android.util.Log.i("NOORL", "+${SystemClock.uptimeMillis() - from} $what"); if (what.startsWith("handover")) gone = SystemClock.uptimeMillis() }
    fun begin(a: android.app.Activity) {
        from = android.os.Process.getStartUptimeMillis()
        if (SystemClock.uptimeMillis() - from > 20_000) from = SystemClock.uptimeMillis()
        say("onCreate")
        gone = 0L
        old = a.intent?.getIntExtra("noor.old", 0) == 1
        val list = a.intent?.getIntExtra("noor.list", 40) ?: 40
        var began = 0L; var what = ""
        android.os.Looper.getMainLooper().setMessageLogging { l ->
            val now = SystemClock.uptimeMillis()
            if (l.startsWith(">")) { began = now; what = l }
            else if (began > 0 && now - began >= list) android.util.Log.i("NOORL", "    main busy ${now - began} ms from +${began - from}: ${what.substringAfter("to ").take(150)}")
            if (gone > 0 && now - gone > 4000) android.os.Looper.getMainLooper().setMessageLogging(null)
        }
    }
    fun watch(a: android.app.Activity, ready: () -> Boolean) {
        val block = a.intent?.getIntExtra("noor.block", 0) ?: 0
        val at = a.intent?.getIntExtra("noor.at", 0) ?: 0
        val v = a.window.decorView
        var drawn = false
        v.viewTreeObserver.addOnDrawListener {
            if (!drawn && ready()) { drawn = true; say("first frame drawn")
                v.viewTreeObserver.registerFrameCommitCallback { say("first frame committed") }
                if (block > 0) android.os.Handler(a.mainLooper).postDelayed({ say("block $block"); SystemClock.sleep(block.toLong()); say("block over") }, at.toLong()) }
        }
    }
}

/** THROWAWAY: holds the window's drawing, from the launch screen's copy being added (noor.hold ms) or from the hand-over on (noor.holdafter ms). */
internal object ThrowHold {
    private var until = 0L
    var after = 0; var remove = 0
    fun begin(a: android.app.Activity) {
        until = 0L
        val hold = a.intent?.getIntExtra("noor.hold", 0) ?: 0
        after = a.intent?.getIntExtra("noor.holdafter", 0) ?: 0
        remove = a.intent?.getIntExtra("noor.remove", 0) ?: 0
        val d = a.window.decorView as android.view.ViewGroup
        d.setOnHierarchyChangeListener(object : android.view.ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(p: android.view.View?, c: android.view.View?) {
                if (c != null && c.javaClass.name.contains("SplashScreenView")) { ThrowStart.say("copy added"); if (hold > 0) stop(hold) }
            }
            override fun onChildViewRemoved(p: android.view.View?, c: android.view.View?) { if (c != null && c.javaClass.name.contains("SplashScreenView")) ThrowStart.say("copy removed") }
        })
        d.viewTreeObserver.addOnPreDrawListener { if (SystemClock.uptimeMillis() < until) { d.postInvalidateOnAnimation(); false } else true }
        d.viewTreeObserver.addOnDrawListener { if (SystemClock.uptimeMillis() - drawn > 200) ThrowStart.say("draws"); drawn = SystemClock.uptimeMillis() }
    }
    private var drawn = 0L
    fun stop(ms: Int) { until = SystemClock.uptimeMillis() + ms; ThrowStart.say("holds $ms") }
}
