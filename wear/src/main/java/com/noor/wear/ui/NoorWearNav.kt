package com.noor.wear.ui

import android.app.RemoteInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.input.RemoteInputIntentHelper
import com.noor.wear.R
import java.time.Instant
import java.time.LocalDate

/** Screens of the watch app. Tiles and complications open some of them directly (see [MainActivity.EXTRA_DEST]). */
object Dest {
    const val HOME = "home"
    const val QIBLA = "qibla"
    const val TASBIH = "tasbih"
    const val TASBIH_OPTIONS = "tasbih/options"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val ALERT_PRAYERS = "settings/prayers"
    const val LOCATION = "location"
    const val FACE = "face"
    /** 0.18: the watch face page (Minhad Studio and the Minhad faces) and the settings pages. */
    const val FACES = "faces"
    const val SETTINGS_TIMES = "settings/times"
    const val SETTINGS_ALERTS = "settings/alerts"
    const val SETTINGS_DISPLAY = "settings/display"

    /** Destinations that may be opened from outside the app. */
    val external = setOf(QIBLA, TASBIH, CALENDAR, SETTINGS, FACE, FACES)
}

private const val SEARCH_KEY = "noor_city_query"

@Composable
fun NoorWearNav(vm: WearViewModel, pending: String?, onPendingHandled: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tasbih by vm.tasbih.collectAsStateWithLifecycle()
    val unsaved by vm.tasbihUnsaved.collectAsStateWithLifecycle()
    val vibrate by vm.tasbihVibrate.collectAsStateWithLifecycle()
    val phone by vm.phone.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val locate by vm.locate.collectAsStateWithLifecycle()
    val follow by vm.follow.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val config = state?.config
    val nav = rememberSwipeDismissableNavController()

    // A minute clock for things that only change by the day (calendar, totals). 0.35 (bug hunt): the place's own date, as
    // on the home screen, the tiles and the complications (0.25); the tasbih's day total too, so the counter, the home
    // screen, the tile and the complication count the same day (until 0.34 the tile read the watch's date's total into the
    // place's day: between the two midnights it showed 0, or the day before's).
    val placeZone = config?.zone ?: java.time.ZoneId.systemDefault()
    val today by ticking(60_000L, placeZone) { LocalDate.now(placeZone) }

    LaunchedEffect(pending, state != null) {
        val dest = pending ?: return@LaunchedEffect
        if (state == null) return@LaunchedEffect
        if (dest == Dest.HOME) nav.popBackStack(Dest.HOME, inclusive = false)
        else if (dest in Dest.external && (config != null || dest == Dest.FACE || dest == Dest.FACES)) nav.navigate(dest) { launchSingleTop = true }
        onPendingHandled()
    }
    // (25 December 2026: and the watch's own place, at each opening and when the clock moves to another zone meanwhile.)
    val placeLeft = state?.placeLeft == true
    LifecycleResumeEffect(placeLeft) { vm.refreshPhone(); vm.followPlace(); onPauseOrDispose { } }

    val askForLocation = rememberLocationRequest { granted ->
        if (granted) vm.locate { nav.popBackStack(Dest.HOME, inclusive = false) } else vm.locationDenied()
    }
    val locateNow: () -> Unit = {
        if (vm.hasLocationPermission()) vm.locate { nav.popBackStack(Dest.HOME, inclusive = false) }
        else askForLocation()
    }
    val searchLabel = stringResource(R.string.search_city)
    val searchLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(SEARCH_KEY)?.toString() }?.let(vm::search)
    }
    val startSearch: () -> Unit = {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(RemoteInput.Builder(SEARCH_KEY).setLabel(searchLabel).build()))
        runCatching { searchLauncher.launch(intent) }
    }

    val alive = aliveApp()
    NoorWearTheme(config) { t ->
        androidx.compose.runtime.CompositionLocalProvider(LocalAlive provides alive) { NoorScaffold {
            SwipeDismissableNavHost(navController = nav, startDestination = Dest.HOME) {
                composable(Dest.HOME) {
                    val s = state
                    when {
                        s == null -> Unit // reading storage: a few milliseconds
                        s.config == null -> WelcomeScreen(WelcomeActions(locateNow, { nav.navigate(Dest.LOCATION) }, locate, phone == com.noor.wear.data.PhoneLink.Phone.CONNECTED))
                        else -> HomeScreen(s.config, t, Instant::now, HomeExtras(tasbih?.todayOn(today) ?: 0, follow.takeIf { s.placeLeft || it == LocateStatus.NotSaved }) { nav.navigate(it) { launchSingleTop = true } })
                    }
                }
                composable(Dest.QIBLA) { config?.let { QiblaScreen(it, t) } }
                composable(Dest.TASBIH) {
                    // 0.37 (bug hunt): whenever the counter is no longer shown: swiped away, or the Home button or the
                    // screen going off with the counter still the app's page (until 0.36 only the first: the watch face
                    // and the tile kept the count from before).
                    LifecycleStartEffect(Unit) { onStopOrDispose { vm.tasbihLeft() } }
                    tasbih?.let { initial ->
                        TasbihScreen(initial, t, TasbihControls(vibrate = vibrate, unsaved = unsaved, today = { LocalDate.now(placeZone) }, onChange = vm::saveTasbih,
                            onOpenPresets = { nav.navigate(Dest.TASBIH_OPTIONS) }))
                    }
                }
                composable(Dest.TASBIH_OPTIONS) {
                    // (25 December 2026) Not before the count is read, as the counter: opened again on this page after Android
                    // had ended the app, a phrase chosen at once was written over the day's count, from an empty counter.
                    tasbih?.let { s ->
                        TasbihOptionsScreen(s, t, vibrate, today,
                            onChoose = { p -> vm.chooseTasbih(s.choose(p)); nav.popBackStack() },
                            onReset = { vm.chooseTasbih(s.reset()); nav.popBackStack() },
                            onVibrate = vm::setTasbihVibrate)
                    }
                }
                composable(Dest.CALENDAR) {
                    config?.let { c ->
                        // 0.25: the place's own date, as on the home screen and the tile (the watch's date can be another
                        // day for some hours when the place chosen is in another time zone).
                        val placeToday by ticking(60_000L, c.zone) { LocalDate.now(c.zone) }
                        CalendarScreen(c, t, placeToday)
                    }
                }
                val settingsActions = SettingsActions(
                    onSync = vm::requestSync,
                    onUseWatch = vm::useWatchSettings,
                    onLocation = { nav.navigate(Dest.LOCATION) },
                    onSetup = vm::updateSetup,
                    onPrayers = { nav.navigate(Dest.ALERT_PRAYERS) },
                    onGetPhoneApp = vm::openPhoneDownload,
                    onOpen = { nav.navigate(it) { launchSingleTop = true } },
                )
                composable(Dest.SETTINGS) {
                    val studio = rememberStudio()
                    val faceSummary = if (studio.active) stringResource(R.string.studio_face_name) + " · " + stringResource(R.string.studio_in_use) else ""
                    state?.let { s -> SettingsScreen(SettingsUi(s, phone, sync, vm.versionName), t, settingsActions.copy(faceSummary = faceSummary)) }
                }
                composable(Dest.SETTINGS_TIMES) { state?.let { s -> TimesSettingsScreen(SettingsUi(s, phone, sync, vm.versionName), t, settingsActions) } }
                composable(Dest.SETTINGS_ALERTS) { state?.let { s -> AlertSettingsScreen(SettingsUi(s, phone, sync, vm.versionName), t, settingsActions) } }
                composable(Dest.SETTINGS_DISPLAY) { state?.let { s -> DisplaySettingsScreen(SettingsUi(s, phone, sync, vm.versionName), t, settingsActions) } }
                composable(Dest.FACES) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    FacesScreen(config, rememberStudio(), rememberStudioDesign(), onShowStudio = { com.noor.wear.studio.StudioStore.requestActive(context) })
                }
                composable(Dest.ALERT_PRAYERS) {
                    state?.setup?.let { setup ->
                        AlertPrayersScreen(setup, t) { p, on -> vm.updateSetup { it.copy(alertPrayers = if (on) it.alertPrayers + p else it.alertPrayers - p) } }
                    }
                }
                composable(Dest.LOCATION) {
                    LocationScreen(t, locate, results, searching, locateNow, startSearch) { place ->
                        vm.pick(place); nav.popBackStack(Dest.HOME, inclusive = false)
                    }
                }
                composable(Dest.FACE) { FaceSetupScreen() }
            }
        } }
    }
}
