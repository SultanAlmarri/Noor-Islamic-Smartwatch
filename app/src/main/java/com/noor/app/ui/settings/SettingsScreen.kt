package com.noor.app.ui.settings

import android.Manifest
import com.noor.app.ui.components.uiWords
import android.os.Build
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.BuildConfigInfo
import com.noor.app.R
import com.noor.app.Routes
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.NoorSearchField
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.feel
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.AsrSchool
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import kotlinx.coroutines.launch

private enum class Dialog { NONE, ASR, HIGH_LAT, OFFSETS, BACKGROUND, LANGUAGE }

/**
 * One row of Settings: a link (a chevron), a choice (its value at the end of the row), a switch (the whole row
 * toggles), a row that holds a control ([trailing]), or a row of few choices all in sight ([choices]). [keywords] are the
 * words it can be found by, in the language of the screen.
 */
private data class SettingRow(
    val group: Int, val icon: ImageVector, val title: String, val value: String?, val keywords: String, val onClick: (() -> Unit)?,
    val detail: String? = null, val toggle: Pair<Boolean, (Boolean) -> Unit>? = null,
    val listed: Boolean = true, val page: SettingsPage = SettingsPage.ROOT, val trailing: (@Composable () -> Unit)? = null,
    val choices: (@Composable () -> Unit)? = null,
    /** (0.27) Shown under the row, inside its card (the status-bar countdown's picture). */
    val below: (@Composable () -> Unit)? = null,
    /** The name of the page it stands on, where that is not one of Settings' own (Home screen, Watch, Adhan): said in a search's answer. */
    val where: String? = null,
)

/** Groups with no title (a row whose name says it all), by number. */
private const val UNTITLED_2 = -2
private const val UNTITLED_3 = -3
/** (0.35) Not a group: Support Minhad's own card ([com.noor.app.ui.support.SupportBanner]), last on the first page. */
private const val SUPPORT_BANNER = -4
private const val UNTITLED_6 = -6

/**
 * The pages of Settings: the first, and those it opens (0.15: prayer times, language; 0.25: the countdown
 * notification, About). 0.27: the calculation methods' list, with its search, opens from Prayer times; the status-bar
 * countdown's set-up steps from the notification's page; the acknowledgements only from the foot of About, never from search (the owner: "keep it hidden in the About Minhad
 * section"). ([depth]: for the direction pages slide in.)
 */
private enum class SettingsPage(val depth: Int) { ROOT(0), TIMES(1), LANGUAGE(1), STATUS(1), ABOUT(1), METHOD(2), CREDITS(2), LIVE(2) }
private val SettingsPage.parent: SettingsPage get() = when (this) {
    SettingsPage.METHOD -> SettingsPage.TIMES
    SettingsPage.CREDITS -> SettingsPage.ABOUT
    SettingsPage.LIVE -> SettingsPage.STATUS
    else -> SettingsPage.ROOT
}

/**
 * Settings (0.15; 0.27 cleaned of every sentence a person does not need in order to act, the owner's word). The first
 * page holds what people come for, in the order they need it: the place (a hero card that opens the location page),
 * then Prayer (how the times are worked out, the countdown notification), Appearance (the theme, chosen on its row; the
 * home screen; widgets; language), the watch, about. What most people set once and never again (the calculation method,
 * Asr, adjustments, the Hijri date, the high-latitude rule; language, numerals, time format) is one level down, on a page
 * named for what it holds. Search finds every setting on every page, by its name, its value or the words people use for
 * it, says which page it is on, and works it from the results.
 */
@Composable
fun SettingsScreen(contentPadding: PaddingValues, onOpenCities: () -> Unit, vm: SettingsViewModel = viewModel(),
                   onOpenRoute: (String) -> Unit = {}) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val ar = isArabicUi()
    val authorityName = com.noor.app.ui.components.authorityNames()
    val uiw = uiWords()
    val f = Formatter(ar, s.numerals, s.timeFormat, uiw)
    val c = NoorTheme.colors
    // (Saved: a sheet that was open is open again after the system recreates the screen, e.g. on a theme change.)
    var dialog by rememberSaveable { mutableStateOf(Dialog.NONE) }
    var page by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    // The Settings tab tapped while one is anywhere in it: back to the first page, as on iOS (0.27: also when a page
    // pushed over Settings was showing; the count is this tab's own). Read before anything else of the page is drawn,
    // so the first frame is already the first page.
    val reselect = com.noor.app.LocalTabReselect.current
    var seenReselect by rememberSaveable { mutableIntStateOf(0) }
    if (reselect != seenReselect) {
        if (reselect != 0) { page = SettingsPage.ROOT; dialog = Dialog.NONE }
        seenReselect = reselect
    }

    // (0.33) The Home scenery page's six pictures, decoded in the background while Settings is open, so that page does
    // not decode them on the main thread as it opens ([SceneryPictures]).
    val warmContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(s.skyGraphics) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { SceneryPictures.warm(warmContext.resources, listOf(sceneryLevel(warmContext, s))) }
        }
    }
    val background = com.noor.app.ui.components.rememberPermissionRequest(Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        { com.noor.app.ui.components.appDetailsSettings(it) }) { granted -> vm.setBackgroundUpdates(granted) }
    // (0.35 bug hunt) "Allow all the time" can only be asked for once the location is allowed at all: Android ignores
    // the request otherwise, and nothing happened. Without it, the location is asked for first, then the background.
    val foregroundFirst = com.noor.app.ui.components.rememberSingleLauncher(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r: Map<String, Boolean> ->
        if (r.values.any { it }) background()
    }
    // The persistent notification needs the notification permission (Android 13+); it turns on only once granted.
    val statusPermission = com.noor.app.ui.components.rememberNotificationRequest { granted -> if (granted) vm.setStatusNotification(true) }
    // (0.35) "Refresh location now" (the locate button's search): its state, and the permission asked for in context.
    val locating by vm.locating.collectAsStateWithLifecycle()
    val located by vm.located.collectAsStateWithLifecycle()
    // (Precise and approximate together, as every other place asks: Android ignores a request for precise alone.)
    // (0.35 bug hunt) Refused: the row says the times stay for the place on show. Refused for good (Android no longer
    // shows its dialog): the row says where it can be allowed, and its next touch opens Android's page for the app.
    // Until then the first "Don't allow" sent the person straight to Android's App info.
    val refusal = com.noor.app.ui.components.rememberRefusal(Manifest.permission.ACCESS_COARSE_LOCATION)
    val locationAsk = com.noor.app.ui.components.rememberSingleLauncher(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r: Map<String, Boolean> ->
        if (r.values.any { it }) vm.refreshLocation()
        // (Journeys, 25 December 2026) By the rule every place that asks shares ([Refusal]): the second "Don't allow" counted as for good.
        else vm.locateAnswer(if (refusal.forGood()) com.noor.app.data.Relocator.Outcome.Blocked else com.noor.app.data.Relocator.Outcome.Refused(vm.currentPlace()))
    }
    val askLocation = { refusal.asking(); locationAsk.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }

    val currentPlace = remember(s) { PrayerProvider.place(s.copy(profileId = null)) }
    val autoAuthority = currentPlace?.let { PrayerProvider.authority(s.copy(profileId = null), it) }
    val autoName = stringResource(R.string.authority_auto) + (autoAuthority?.let { ": " + authorityName(it.nameEn, it.nameAr) } ?: "")
    val context = androidx.compose.ui.platform.LocalContext.current
    val profileName = s.profileId?.let { Profiles.byId(it) }?.let { authorityName(it.nameEn, it.nameAr) } ?: autoName
    // The name of what the times follow, short: the chosen method, or the authority chosen for the place.
    // (0.25: without what stands in brackets after it: "IACAD — Dubai (Dulook DXB)" broke over two lines on the page's
    // card and left "DXB)" alone on the second; the full name is in the method's own row and in its list.)
    val timesName = (s.profileId?.let { Profiles.byId(it) }?.let { authorityName(it.nameEn, it.nameAr) }
        ?: autoAuthority?.let { authorityName(it.nameEn, it.nameAr) } ?: stringResource(R.string.authority_auto)).substringBefore(" (").trim()

    // On what grounds today's times stand, for the Prayer times page's card (its title already names the authority).
    val app = context.applicationContext as com.noor.app.NoorApplication
    val view = androidx.compose.ui.platform.LocalView.current
    // Permissions can change while Noor is in the background (the user comes back from Android's settings): read again.
    var resumed by remember { mutableIntStateOf(0) }
    // (0.33) Not for the page's own arrival: a page is "resumed" when it has finished sliding or fading in, a third of a
    // second after it was composed, and counting that composed the whole of Settings a second time at every opening,
    // just as the page came to rest, to read again what had been read a moment before. A resume more than a second
    // after the page was composed is a return (from Android's settings, from the background) and is read again.
    val composedAt = remember { System.nanoTime() }
    LifecycleResumeEffect(Unit) { if (System.nanoTime() - composedAt > 1_000_000_000L) resumed++; onPauseOrDispose { } }
    // (0.36) The place's date, for the card below: moved on at the place's midnight while the page is open, and read again
    // on each return (a phone asleep holds a timer back). Until 0.35 the card was worked out for the settings only, and
    // past midnight could describe yesterday (an official day followed by a calculated one, or the other way round).
    val basisPlace = remember(s) { PrayerProvider.place(s) }
    var basisDay by remember(basisPlace?.zone) { mutableStateOf(basisPlace?.let { java.time.LocalDate.now(it.zone) }) }
    androidx.compose.runtime.LaunchedEffect(basisPlace?.zone, resumed) {
        val zone = basisPlace?.zone ?: return@LaunchedEffect
        while (true) {
            val day = java.time.LocalDate.now(zone)
            basisDay = day
            val untilMidnight = java.time.Duration.between(java.time.Instant.now(), day.plusDays(1).atStartOfDay(zone).toInstant()).toMillis()
            kotlinx.coroutines.delay(maxOf(1_000L, untilMidnight + 1_000L))
        }
    }
    val basis = remember(s, basisPlace, basisDay) {
        val place = basisPlace ?: return@remember null
        val profile = PrayerProvider.profile(s, place)
        val auth = PrayerProvider.authority(s, place)
        val today = runCatching { PrayerProvider.resolve(basisDay ?: java.time.LocalDate.now(place.zone), place, profile, s, app.container.timetables) }.getOrNull()
        Triple(auth, profile, today)
    }
    // (0.37) What the times follow, on Settings' first page, in words a person knows: "IACAD — Dubai" said nothing to most
    // people there. On a day the authority has published itself: "Official times" (never of a day Minhad works out).
    val timesSource = if (basis?.third?.official == true) stringResource(R.string.times_official) else sourceInWords(timesName)
    val basisShort = basis?.let { (auth, _, today) ->
        val official = today?.official == true
        // (0.35) Published times, with Asr calculated for the school the user chose: said, so Asr is not called published.
        val asrNote = if (official && today?.asrCalculated == true) " " + stringResource(R.string.basis_asr_calculated) else ""
        stringResource(when {
            official -> R.string.basis_official
            auth == null -> R.string.basis_manual
            auth.kind == com.noor.prayer.authority.SourceKind.VALIDATED_CALCULATION -> R.string.basis_validated
            auth.kind == com.noor.prayer.authority.SourceKind.AUTHORITY_PARAMETERS -> R.string.basis_parameters
            else -> R.string.basis_recognised
        }) + asrNote
    }

    val bgOn = remember(s, resumed) { s.backgroundUpdates && vm.hasBackgroundPermission() }
    val precise = remember(s, resumed) { vm.hasPrecise() }
    // (0.35 bug hunt) Without any location permission the precision row said "Approximate".
    val locationAllowed = remember(s, resumed) { vm.hasForegroundPermission() }

    // (0.35) In the app's language, and an English name in plain letters (PlaceText.en), as on the location page.
    val placeLang = com.noor.app.ui.components.uiLang()
    val placeTitle = currentPlace?.let { p -> p.name(placeLang).let { n -> if (n == p.nameEn) com.noor.app.ui.location.PlaceText.latin(n, p.countryCode, placeLang) else n } } ?: stringResource(R.string.location_unknown)
    // 0.15: the school in use, named, also when it is the method's own. (0.27 review: on the row only the choice in a
    // word, "Standard" or "Hanafi", at the row's end; who follows it and "Method default" are in its sheet.)
    val methodAsr = basis?.second?.asrSchool ?: AsrSchool.STANDARD
    val asrName: @Composable (AsrSchool) -> String = { a -> stringResource(if (a == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard) }
    val asrShort = stringResource(if ((s.asrSchool ?: methodAsr) == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.r027_asr_standard_short)
    val adj = s.offsets.entries.joinToString("  ") { (p, m) -> "${f.prayerName(p)} ${f.signed(m)}" }
    // (0.25: "+1 day", "0 days": a bare "0" beside the stepper said nothing.)
    @Composable fun hijriText(d: Int) = androidx.compose.ui.res.pluralStringResource(R.plurals.days_signed, kotlin.math.abs(d), f.signed(d))
    val hijriValue = hijriText(s.hijriAdjust)
    // (Every value the stepper can show, so that it keeps the room of the widest and its buttons stay put.)
    val hijriAll = (-2..2).map { hijriText(it) }
    val kwLocation = stringResource(R.string.kw_location)

    val statusOn = s.statusNotification && (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(context,
        Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)

    // (0.27) The choices that are all in sight on their row, as the segmented control shows them.
    val themes = ThemeMode.entries.map { it to themeLabel(it) }
    val languages = Language.entries.map { it to languageLabel(it) }
    // (Each set of digits written in itself: "0123" and "٠١٢٣".)
    val numerals = listOf(Numerals.WESTERN to Formatter(ar, Numerals.WESTERN, s.timeFormat).digits("0123"),
        Numerals.ARABIC_INDIC to Formatter(ar, Numerals.ARABIC_INDIC, s.timeFormat).digits("0123"))
    val clocks = listOf(TimeFormat.H12 to stringResource(R.string.time_12, f.number(12)), TimeFormat.H24 to stringResource(R.string.time_24, f.number(24)))
    fun words(options: List<Pair<*, String>>) = options.joinToString(" ") { it.second }

    // Every row once, with the page it lives on and its group there (0.9.4: groups and search; 0.15: pages).
    // [listed] = false: found by search only (it has a home elsewhere: the hero card, the Adhan tab).
    val rows = buildList {
        // ---- The first page: what most people come here for, in the order they need it.
        // 0.9.7: one screen for every way of choosing the location; 0.15: the hero card is its entry, this row its
        // name for search.
        add(SettingRow(R.string.settings_location, Icons.Rounded.LocationOn, placeTitle,
            stringResource(if (s.locationMode == LocationMode.AUTO) R.string.loc_label_auto else R.string.loc_label_manual),
            kwLocation + " " + stringResource(R.string.change_location), onOpenCities, listed = false))
        if (s.locationMode == LocationMode.AUTO) {
            add(SettingRow(R.string.settings_location, Icons.Rounded.Update, stringResource(R.string.background_updates), null, kwLocation, null,
                toggle = bgOn to { on -> if (on) dialog = Dialog.BACKGROUND else vm.setBackgroundUpdates(false) }))
            add(SettingRow(R.string.settings_location, Icons.Rounded.GpsFixed, stringResource(R.string.location_precision), null, kwLocation, {
                    runCatching {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, detail = stringResource(when { !locationAllowed -> R.string.location_not_allowed_short; precise -> R.string.location_precise_short; else -> R.string.location_approximate_short })))
            // (0.35) While it looks the row says so and turns; its answer stays under it for a while ("Updated · Al Barsha,
            // Dubai", "You're still in Dubai", "Location is off on this phone" with Turn on).
            val words = located?.let { com.noor.app.ui.today.locateWords(it, ar) }
            val off = located?.outcome == com.noor.app.data.Relocator.Outcome.ServicesOff
            val blocked = located?.outcome == com.noor.app.data.Relocator.Outcome.Blocked
            add(SettingRow(R.string.settings_location, Icons.Rounded.MyLocation, stringResource(R.string.refresh_location),
                if (locating) stringResource(R.string.locate_busy) else words?.line, kwLocation, {
                    when {
                        locating -> Unit
                        // (Said first in the row's line; this touch, asked for, opens Android's page for the app.)
                        !vm.hasForegroundPermission() && blocked -> runCatching {
                            context.startActivity(com.noor.app.ui.components.appDetailsSettings(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        !vm.hasForegroundPermission() -> askLocation()
                        !vm.locationServicesOn() -> runCatching {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        else -> vm.refreshLocation()
                    }
                }, trailing = { RefreshMark(locating, located, when { off -> stringResource(R.string.locate_turn_on); blocked -> stringResource(R.string.locate_allow); else -> null }) }))
        }
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.Schedule, stringResource(R.string.settings_calculation), null,
            stringResource(R.string.kw_authority) + " " + stringResource(R.string.kw_adjust) + " " + stringResource(R.string.kw_hijri), { page = SettingsPage.TIMES }, detail = timesSource))
        // (0.15.2: the Adhan has its own tab; here only for search.)
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.NotificationsActive, stringResource(R.string.adhan_title), null, stringResource(R.string.kw_alerts), { onOpenRoute(Routes.ADHAN) },
            detail = stringResource(if (s.alerts.enabled) R.string.settings_on else R.string.settings_off), listed = false))
        // (0.37) A person who wants to be reminded before a prayer looked for "reminder" here and found nothing: the Alarms tab.
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.Alarm, stringResource(R.string.alarms_title), null, stringResource(R.string.kw_alarms), { onOpenRoute(Routes.ALARMS) }, listed = false))
        // 0.25: the notification bar has a page of its own (on a phone with Android 16 its switch and the status-bar
        // timer's options were four rows of the first page); the row says whether it is on.
        val statusPage = SettingsPage.STATUS
        val statusShown = statusOn
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.Notifications, stringResource(R.string.status_setting), null, stringResource(R.string.kw_status), { page = statusPage },
            detail = stringResource(if (statusShown) R.string.settings_on else R.string.settings_off)))
        add(SettingRow(0, Icons.Rounded.Notifications, stringResource(R.string.status_show), null, stringResource(R.string.kw_status) + " " + stringResource(R.string.status_setting), null, page = statusPage,
            // (0.22: on by default, but Android shows it only with the notification permission: the switch says what is
            // really there, and turning it on asks for the permission.)
            toggle = (s.statusNotification && (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)) to { on ->
                val needs = on && Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                if (needs) statusPermission() else vm.setStatusNotification(on)
            }))
        // (0.22) The countdown also as a chip in the status bar, as Samsung's Clock shows its timer (Android 16 and later).
        if (s.statusNotification) {
            val newEnough = Build.VERSION.SDK_INT >= 36
            val allowed = newEnough && com.noor.app.notify.StatusNotification.promotedAllowed(context)
            // (What the phone did with it: Minhad looks after posting, LivePromotion.)
            val seen = com.noor.app.notify.LivePromotion.state.value
            // (0.27, the owner: "include a small image showing them what you're talking about") A drawing of the top of a
            // phone's screen with the countdown beside the clock, under the switch.
            // (0.30 text pass: the picture under the switch shows what it does; a line only when it cannot work.)
            add(SettingRow(R.string.status_chip_group, Icons.Rounded.Timer, stringResource(R.string.status_chip_setting),
                when {
                    !newEnough -> stringResource(R.string.status_chip_needs_16, f.number(16))
                    s.statusBarChip && seen == com.noor.app.notify.LivePromotion.State.REFUSED -> stringResource(R.string.status_chip_refused)
                    else -> null
                }, stringResource(R.string.kw_status), null,
                toggle = if (newEnough) s.statusBarChip to { on -> if (on) com.noor.app.notify.LivePromotion.retry(context); vm.setStatusBarChip(on) } else null, page = statusPage,
                // (0.25: on a phone before Android 16 the row could do nothing and looked as if it could: search still finds it.)
                listed = newEnough,
                below = { StatusBarPicture(s, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) }))
            // (0.27, the owner: "tap for the steps ... doesn't work ... show the user how ... detect it") The steps have a page
            // of their own, which says what is done; until 0.26 they were behind a tap on the switch's row, which a switch
            // row never answers. (0.24's "Minhad's icon beside the timer" and 0.23.2's "Timer counted by the phone itself"
            // were taken out at the owner's word.)
            if (newEnough && s.statusBarChip) {
                val setup = LiveSetup.read(context)
                add(SettingRow(R.string.status_chip_group, Icons.Rounded.Checklist, stringResource(R.string.status027_setup_row), null, stringResource(R.string.kw_status),
                    { page = SettingsPage.LIVE }, page = statusPage,
                    detail = if (setup.todo == 0) stringResource(R.string.status027_setup_ready) else stringResource(R.string.status027_setup_todo, f.number(setup.todo))))
            }
        }
        add(SettingRow(R.string.settings_alerts, Icons.Rounded.History, stringResource(R.string.history_title), null, stringResource(R.string.kw_alerts), { onOpenRoute(Routes.ADHAN_HISTORY) }, listed = false))
        // (0.27, the owner) The theme is chosen on its row: System, Day, Night. Nothing opens.
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Brightness6, stringResource(R.string.theme), null, stringResource(R.string.kw_theme) + " " + words(themes), null,
            // (0.35, the owner: icons where they say it plainly) A sun, a moon, and both together for the phone's own; each
            // named by its word for TalkBack and in a tooltip as it is chosen.
            choices = { SettingsSegmented(Icons.Rounded.Brightness6, stringResource(R.string.theme), themes, s.theme, themes.map { (m, _) -> themeSign(m) }) { vm.setTheme(it) } }))
        // 0.9.8: the landscape under the home screen's sky; 0.15: the home screen's page (scenery, sky, countdown).
        run {
            val name = stringResource(sceneryName(com.noor.app.sky.Biome.of(s.scenery)))
            add(SettingRow(R.string.settings_appearance, Icons.Rounded.Landscape, stringResource(R.string.scenery_title), null,
                stringResource(R.string.kw_scenery) + " " + name, { onOpenRoute(Routes.SCENERY) }, detail = name))
        }
        // 0.24: the home screen's widgets, each customised from here too.
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Widgets, stringResource(R.string.w_widgets_title), null,
            stringResource(R.string.w_kw_widgets) + " " + stringResource(R.string.w_widgets_row_note), { onOpenRoute(Routes.WIDGETS) }))
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Language, stringResource(R.string.settings_language), null,
            stringResource(R.string.kw_language) + " " + stringResource(R.string.kw_numerals) + " " + stringResource(R.string.kw_time) + " " + words(clocks),
            { page = SettingsPage.LANGUAGE }, detail = languageLabel(s.language)))
        // (0.35, the owner: "vibrations ... but don't make it so much that it becomes really annoying") Minhad's felt
        // touches (docs/HAPTICS.md), on by default; turned on, it is felt at once (the switch's own click comes before).
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Vibration, stringResource(R.string.vibration_setting), null, stringResource(R.string.kw_vibration), null,
            toggle = s.vibration to { on -> com.noor.app.ui.components.Haptics.inApp = on; vm.setVibration(on); if (on) com.noor.app.ui.components.Haptics.play(view, com.noor.app.ui.components.Feel.CLICK) }))
        // 0.15.2: the watch's page lives here (set up once), no longer a tab.
        add(SettingRow(R.string.settings_group_minhad, Icons.Rounded.Watch, stringResource(R.string.watch_title), null, stringResource(R.string.kw_watch), { onOpenRoute(Routes.WATCH) }))
        // 0.25: About is a page (Minhad's mark and name, its version; 0.27: and the privacy policy, in the app itself).
        // (0.27: in one group with the watch: two cards of one row each looked like leftovers.)
        add(SettingRow(R.string.settings_group_minhad, Icons.Rounded.Info, stringResource(R.string.about_title), null, stringResource(R.string.about_version_row) + " " + stringResource(R.string.kw_privacy),
            { page = SettingsPage.ABOUT }, detail = f.digits(BuildConfigInfo.versionName)))
        // (0.35, the owner: "a way for the user to give me feedback easily") Send feedback: an e-mail written for the user.
        add(SettingRow(R.string.settings_group_minhad, Icons.Rounded.Email, stringResource(R.string.feedback_title), null, stringResource(R.string.feedback_kw),
            { onOpenRoute(Routes.FEEDBACK) }))
        // (0.34) Support Minhad: always there, last of all (ui/support). Not on a phone that has no store to pay through
        // (com.noor.app.support.Support.storeOnPhone). (0.35: not a row: its own small evening sky, SupportBanner.)
        if (com.noor.app.support.Support.storeOnPhone(context)) add(SettingRow(SUPPORT_BANNER, Icons.Rounded.Favorite, stringResource(R.string.support_title), null,
            stringResource(R.string.support_kw), { onOpenRoute(Routes.SUPPORT) }))
        add(SettingRow(UNTITLED_3, Icons.Rounded.Lock, stringResource(R.string.privacy_title), null, stringResource(R.string.kw_privacy), { onOpenRoute(Routes.PRIVACY) }, page = SettingsPage.ABOUT))

        // ---- (Journeys, 25 December 2026) For search alone: what stands on the pages opened from here, by the words those
        // pages show; a touch opens the page. ("weather" said "No setting matches": its switch is on the scenery's page, which then opens at it.)
        run {
            val scenery = stringResource(R.string.scenery_title)
            val on = stringResource(R.string.settings_on); val off = stringResource(R.string.settings_off)
            @Composable fun there(icon: ImageVector, title: Int, detail: String?, keywords: String = "", route: String = Routes.SCENERY) =
                add(SettingRow(R.string.settings_appearance, icon, stringResource(title), null, keywords, { onOpenRoute(route) }, detail = detail, listed = false, where = scenery))
            @Composable fun inWeather(icon: ImageVector, title: Int, detail: String?, keywords: String) = there(icon, title, detail, keywords, Routes.SCENERY_WEATHER)
            there(Icons.Rounded.Landscape, R.string.sky_graphics_title, stringResource(graphicsName(s.skyGraphics)),
                com.noor.app.data.SkyGraphics.entries.map { stringResource(graphicsName(it)) }.joinToString(" "))
            there(Icons.Rounded.LightMode, R.string.sun_path_switch, if (s.sunPathShown) on else off)
            there(Icons.Rounded.Park, R.string.scenery_seasons_title, if (s.seasons) on else off)
            there(Icons.Rounded.AutoAwesome, R.string.scenery_stars_title, if (s.trueStars) on else off)
            // The degrees and the weather alerts stand on their page while the weather is on: until then its switch answers for them.
            val degrees = stringResource(R.string.wx_celsius) + " " + stringResource(R.string.wx_fahrenheit)
            val alerts = com.noor.app.weather.AlertKind.entries.joinToString(" ") { com.noor.app.weather.WeatherAlertWords.kindName(context, it) }
            inWeather(Icons.Rounded.Cloud, R.string.wx_switch, if (s.realWeather) on else off, stringResource(R.string.kw_weather) + " " + stringResource(R.string.wx_switch_desc) + " " + stringResource(R.string.wx_open) +
                if (s.realWeather) "" else " " + stringResource(R.string.wx_units) + " " + degrees + " " + stringResource(R.string.wxa_switch) + " " + alerts)
            if (s.realWeather) {
                inWeather(Icons.Rounded.Thermostat, R.string.wx_units, stringResource(if (s.fahrenheit) R.string.wx_fahrenheit else R.string.wx_celsius), degrees)
                inWeather(Icons.Rounded.NotificationsActive, R.string.wxa_switch, null, alerts)
            }
            val adhan = stringResource(R.string.adhan_title)
            add(SettingRow(R.string.settings_alerts, Icons.Rounded.NotificationsActive, stringResource(R.string.a026_devices), null, stringResource(R.string.adhan_dnd),
                { onOpenRoute(Routes.ADHAN_DEVICES) }, listed = false, where = adhan))
            add(SettingRow(R.string.settings_alerts, Icons.Rounded.NotificationsActive, stringResource(R.string.adhan_my_sounds), null, "", { onOpenRoute(Routes.ADHAN_SOUNDS) }, listed = false, where = adhan))
            add(SettingRow(R.string.settings_group_minhad, Icons.Rounded.Watch, stringResource(R.string.studio_title), null, stringResource(R.string.kw_watch), { onOpenRoute(Routes.WATCH) },
                listed = false, where = stringResource(R.string.watch_title)))
        }

        // ---- Prayer times: how they are worked out, and the Hijri date (0.27: it was under Language and region).
        // Set once by most people, so a page of its own (progressive disclosure), opened from the first page.
        val times = SettingsPage.TIMES
        // (0.27: "Automatic for my location" alone when it is: the card above names the authority.)
        add(SettingRow(0, Icons.Rounded.Public, stringResource(R.string.authority), if (s.profileId == null) stringResource(R.string.authority_auto) else profileName,
            stringResource(R.string.kw_authority), { page = SettingsPage.METHOD }, page = times))
        add(SettingRow(0, Icons.Rounded.Schedule, stringResource(R.string.asr_method), null, stringResource(R.string.kw_asr) + " " + asrName(s.asrSchool ?: methodAsr),
            { dialog = Dialog.ASR }, page = times, detail = asrShort))
        // (0.37: "Personal adjustments" did not say of what, and with none it showed no state.)
        add(SettingRow(0, Icons.Rounded.Tune, stringResource(R.string.adjustments), adj.ifEmpty { null }, stringResource(R.string.kw_adjust), { dialog = Dialog.OFFSETS }, page = times,
            detail = if (adj.isEmpty()) stringResource(R.string.minutes_short, f.number(0)) else null))
        // (0.25: beside the stepper the date it gives today broke over three lines; 0.37: it stands under the row's name,
        // where it changes with the buttons, no more in small print outside the card.)
        // (0.27 review: "Adjus / t Hijri / date" at large text, squeezed beside the stepper: the row is named "Hijri date"
        // and the stepper has a line of its own under the name, at any text size.)
        add(SettingRow(UNTITLED_6, Icons.Rounded.CalendarMonth, stringResource(R.string.hijri_adjust),
            stringResource(R.string.hijri_today_is, f.hijri(com.noor.prayer.HijriDate.of(java.time.LocalDate.now(currentPlace?.zone ?: java.time.ZoneId.systemDefault()), s.hijriAdjust))),
            stringResource(R.string.kw_hijri) + " " + stringResource(R.string.kw_adjust), null, page = times,
            below = {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(start = 60.dp, end = 16.dp, bottom = 12.dp)) {
                    Stepper(stringResource(R.string.hijri_adjust), hijriValue, { vm.stepHijriAdjust(-1) }, { vm.stepHijriAdjust(+1) }, widest = hijriAll)
                }
            }))
        // (Only where it can matter, 45° and beyond, or once it has been changed; search finds it anywhere.)
        val farFromEquator = (currentPlace?.point?.latitude?.let { kotlin.math.abs(it) } ?: 0.0) >= 45.0
        add(SettingRow(UNTITLED_2, Icons.Rounded.Explore, stringResource(R.string.high_latitude), highLatLabel(s.highLatitudeRule), stringResource(R.string.kw_high_latitude), { dialog = Dialog.HIGH_LAT }, page = times,
            listed = farFromEquator || s.highLatitudeRule != HighLatitudeRule.ANGLE_BASED))

        // ---- Language & numerals (0.27: "Language and region" until then; the owner: "it should be like language &
        // numerals"): the app's language and how numbers and times are written, each chosen on its row.
        val lang = SettingsPage.LANGUAGE
        // (0.34: eleven languages and the phone's own: a list, each language in its own name, not a segmented control.)
        add(SettingRow(0, Icons.Rounded.Language, stringResource(R.string.language), null, stringResource(R.string.kw_language) + " " + words(languages),
            { dialog = Dialog.LANGUAGE }, page = lang, detail = languageLabel(s.language)))
        add(SettingRow(0, Icons.Rounded.Numbers, stringResource(R.string.numerals), null, stringResource(R.string.kw_numerals), null, page = lang,
            choices = { SettingsSegmented(Icons.Rounded.Numbers, stringResource(R.string.numerals), numerals, s.numerals) { vm.setNumerals(it) } }))
        add(SettingRow(0, Icons.Rounded.AccessTime, stringResource(R.string.time_format), null, stringResource(R.string.kw_time) + " " + words(clocks), null, page = lang,
            choices = { SettingsSegmented(Icons.Rounded.AccessTime, stringResource(R.string.time_format), clocks, s.timeFormat) { vm.setTimeFormat(it) } }))
        // (0.35; docs/LANGUAGES_PLAN.md 5.4) A word that reads wrong: the feedback page, on Translation.
        add(SettingRow(UNTITLED_3, Icons.Rounded.Edit, stringResource(R.string.language_suggest), null, stringResource(R.string.feedback_kw),
            { onOpenRoute(Routes.FEEDBACK_TRANSLATION) }, page = lang))
    }
    // (0.37: empty again when the Settings tab takes one home: with an old word in it the page looked as if all the other settings were gone.)
    var query by rememberSaveable(reselect) { mutableStateOf("") }

    @Composable
    fun item(r: SettingRow) {
        val t = r.toggle
        when {
            r.choices != null -> r.choices.invoke()
            t != null -> SettingsSwitch(r.icon, r.title, r.value, t.first, onChange = t.second)
            else -> SettingsItem(r.icon, r.title, r.value, r.onClick, detail = r.detail, trailing = r.trailing)
        }
        r.below?.invoke()
    }
    @Composable
    fun groups(of: SettingsPage) {
        rows.filter { it.page == of && it.listed }.groupBy { it.group }.forEach { (group, list) ->
            if (group == SUPPORT_BANNER) {
                for (r in list) com.noor.app.ui.support.SupportBanner(onOpen = { r.onClick?.invoke() }, modifier = Modifier.padding(top = 6.dp))
                return@forEach
            }
            SettingsSection(if (group <= 0) "" else stringResource(group)) {
                list.forEachIndexed { i, r -> if (i > 0) SettingsDivider(); item(r) }
            }
        }
    }

    // A page of Settings opens on top of the one it is opened from, as on iOS; Back (the chevron, the system's back) returns.
    androidx.activity.compose.BackHandler(enabled = page != SettingsPage.ROOT) { page = page.parent }
    // (Journeys, 25 December 2026) A page keeps its place while one it opened is on show: Settings scrolled down to
    // "Language & numerals" came back at its top, as every page that opens another here did (its scroll went with it).
    // Only the pages on the way back keep theirs: a page opened again starts at its top.
    val places = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    androidx.compose.runtime.LaunchedEffect(page) {
        val open = generateSequence(page) { p -> p.parent.takeIf { p != SettingsPage.ROOT } }.toSet()
        for (p in SettingsPage.entries) if (p !in open) places.removeState(p)
    }
    androidx.compose.animation.AnimatedContent(
        targetState = page, label = "settingsPage",
        transitionSpec = {
            val forward = targetState.depth > initialState.depth
            val dir = if (forward) androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Start else androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.End
            (slideIntoContainer(dir, androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Standard, easing = com.noor.app.ui.components.NoorMotion.Ease)) { it / 5 } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Standard))) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Quick))
        },
    ) { shown ->
        places.SaveableStateProvider(shown) { when (shown) {
            SettingsPage.ROOT -> NoorPage(stringResource(R.string.tab_settings), contentPadding) {
                NoorSearchField(query, { query = it }, stringResource(R.string.settings_search))
                val q = query.trim()
                if (q.isNotEmpty()) {
                    // Every word typed must appear in the row's title, value, group, page or keywords (in the current
                    // language). A row from another page says which page it is on (a breadcrumb), and works from here.
                    // (0.35 bug hunt) Folded as the place and method searches are ([MethodSearch.fold]): case, accents, the
                    // forms of alef, ta marbuta and alef maqsura, Turkish dotless i, Arabic-Indic digits.
                    val words = MethodSearch.fold(q).split(Regex("\\s+")).filter { it.isNotEmpty() }
                    val pageName = mapOf(SettingsPage.TIMES to stringResource(R.string.settings_calculation), SettingsPage.LANGUAGE to stringResource(R.string.settings_language),
                        SettingsPage.STATUS to stringResource(R.string.status_setting), SettingsPage.ABOUT to stringResource(R.string.about_title))
                    val found = rows.filter { r ->
                        val hay = listOf(r.title, r.value.orEmpty(), r.detail.orEmpty(), if (r.group <= 0) "" else stringResource(r.group), pageName[r.page].orEmpty(), r.where.orEmpty(), r.keywords).joinToString(" ").let(MethodSearch::fold)
                        words.all { it in hay }
                    }
                    if (found.isEmpty()) Text(stringResource(R.string.settings_no_results, q), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp))
                    else SettingsSection(stringResource(R.string.settings_results)) {
                        found.forEachIndexed { i, r ->
                            if (i > 0) SettingsDivider()
                            val where = r.where ?: pageName[r.page]
                            // (A row of choices in sight is the control itself: where it lives is said by the page's
                            // name in its keywords; the others carry the breadcrumb under their title.)
                            item(if (where == null || r.choices != null) r else r.copy(value = listOfNotNull(stringResource(R.string.settings_found_in, where), r.value).joinToString(" · ")))
                        }
                    }
                } else {
                    // 0.15: the page opens on the place the times are for, in big type, with the authority they
                    // follow; the card opens the location page.
                    // (0.34: in one column with the one card that mentions support, which stands under it, once, and
                    // takes no room when it is not there: ui/support/SupportCard.kt.)
                    Column {
                    com.noor.app.ui.components.HeroCard(
                        icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.LocationOn),
                        overline = stringResource(R.string.loc_now_for), title = placeTitle,
                        subtitle = stringResource(if (s.locationMode == LocationMode.AUTO) R.string.loc_label_auto else R.string.loc_label_manual),
                        onClick = onOpenCities, onClickLabel = stringResource(R.string.change_location),
                        trailing = { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(24.dp)) },
                    )
                    com.noor.app.ui.support.SupportCardSlot(s) { onOpenRoute(Routes.SUPPORT) }
                    }
                    groups(SettingsPage.ROOT)
                }
            }
            SettingsPage.TIMES -> NoorPage(stringResource(R.string.settings_calculation), contentPadding, onBack = { page = SettingsPage.ROOT }) {
                // What the times follow now, and on what grounds (official timetable, checked calculation...).
                com.noor.app.ui.components.HeroCard(
                    icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Verified),
                    overline = stringResource(R.string.times_follow), title = timesName, subtitle = basisShort,
                )
                // (0.37) Today's times themselves: a method, a school or a minute chosen below is seen at once in what it does
                // to them (one had to go to Today and back to compare with one's mosque).
                basis?.third?.day?.let { day -> TodaysTimes(day, f) }
                groups(SettingsPage.TIMES)
            }
            SettingsPage.METHOD -> MethodPage(contentPadding, autoName, s.profileId, ar, onBack = { page = SettingsPage.TIMES }) { id ->
                vm.setProfile(id); page = SettingsPage.TIMES
            }
            SettingsPage.LANGUAGE -> NoorPage(stringResource(R.string.settings_language), contentPadding, onBack = { page = SettingsPage.ROOT }) {
                groups(SettingsPage.LANGUAGE)
            }
            SettingsPage.STATUS -> NoorPage(stringResource(R.string.status_setting), contentPadding, onBack = { page = SettingsPage.ROOT }) {
                // (0.25, second review) The notification itself, counting, over its switch.
                StatusPreview(s, statusOn)
                groups(SettingsPage.STATUS)
            }
            SettingsPage.LIVE -> StatusBarSetupPage(s, contentPadding, onBack = { page = SettingsPage.STATUS })
            SettingsPage.ABOUT -> NoorPage(stringResource(R.string.about_title), contentPadding, onBack = { page = SettingsPage.ROOT }) {
                AboutHeader(stringResource(R.string.about_version, f.digits(BuildConfigInfo.versionName)))
                groups(SettingsPage.ABOUT)
                // (0.27, the owner: "keep the acknowledgement section and just keep it hidden in the About Minhad
                // section") A quiet line at the page's foot, not a row of the list, and not found by search.
                QuietLink(stringResource(R.string.credits_title)) { page = SettingsPage.CREDITS }
            }
            // (0.25) Whose work Minhad stands on, with the notices their licences ask to have shown.
            SettingsPage.CREDITS -> NoorPage(stringResource(R.string.credits_title), contentPadding, onBack = { page = SettingsPage.ABOUT }) {
                Credit(R.string.credits_type, stringResource(R.string.credits_type_body))
                Credit(R.string.credits_places, stringResource(R.string.geonames_credit) + "\n" + stringResource(R.string.loc_tz_credit) + "\n" + stringResource(R.string.credits_maps_body))
                Credit(R.string.credits_times, stringResource(R.string.credits_times_body))
                Credit(R.string.credits_sky, stringResource(R.string.credits_sky_body))
                // (25 December 2026) HadeethEnc's terms ask for a clear credit of HadeethEnc.com as the source; the translators' names
                // also stand under each hadith, but not on the ringing screen. (No link: the owner's rule, no outside links.)
                Credit(R.string.credits_hadith, stringResource(R.string.credits_hadith_body))
                Credit(R.string.credits_sounds, stringResource(R.string.credits_sounds_body))
                Credit(R.string.credits_software, stringResource(R.string.credits_software_body) + "\n" + stringResource(R.string.credits_adb_body))
            }
        } }
    }

    when (dialog) {
        Dialog.NONE -> Unit
        Dialog.ASR -> ChoiceDialog(
            stringResource(R.string.asr_method),
            listOf<Pair<AsrSchool?, String>>(null to stringResource(R.string.asr_profile_default) + "\n" + asrName(methodAsr),
                AsrSchool.STANDARD to stringResource(R.string.asr_standard), AsrSchool.HANAFI to stringResource(R.string.asr_hanafi)),
            s.asrSchool, onSelect = { vm.setAsr(it) }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.HIGH_LAT -> ChoiceDialog(
            stringResource(R.string.high_latitude),
            HighLatitudeRule.entries.map { it to highLatLabelStatic(it) }.map { (r, id) -> r to stringResource(id) },
            s.highLatitudeRule, onSelect = { vm.setHighLatitude(it) }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.LANGUAGE -> {
            val beta = stringResource(R.string.lang_beta)
            // (0.35 bug hunt) Closed before the language changes: the change remakes the screen, and a sheet still marked open
            // in the saved state came back open over the new language.
            ChoiceDialog(stringResource(R.string.language), languages, s.language, onSelect = { if (it != s.language) dialog = Dialog.NONE; vm.setLanguage(it) }, onDismiss = { dialog = Dialog.NONE },
                tag = { l -> if (l.lang in com.noor.prayer.text.Langs.beta) beta else null })
        }
        Dialog.OFFSETS -> OffsetsSheet(s.offsets, f, basis?.third?.day, onStep = { p, d -> vm.stepOffset(p, d) }, onReset = { vm.resetOffsets() }, onDismiss = { dialog = Dialog.NONE })
        Dialog.BACKGROUND -> AlertDialog(
            onDismissRequest = { dialog = Dialog.NONE },
            containerColor = c.surface, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
            title = { Text(stringResource(R.string.bg_perm_title)) },
            text = { Text(stringResource(R.string.bg_perm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = Dialog.NONE
                    // (Before Android 10 the location permission already covers the background: there is nothing to ask.)
                    if (vm.hasBackgroundPermission() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) vm.setBackgroundUpdates(true)
                    else if (!vm.hasForegroundPermission()) foregroundFirst.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    else background()
                }) { Text(stringResource(R.string.bg_perm_continue), color = c.goldText) }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.NONE }) { Text(stringResource(R.string.bg_perm_not_now), color = c.textSecondary) } },
        )
    }
}

/**
 * (0.27, the owner: "for the calculation method, you should add a search bar") The calculation methods, a page of their
 * own opened from Prayer times (it was a sheet: a list of 28 with a keyboard over it is a page's work), with a search
 * field at its top: by name, authority or country, in English or Arabic, in either digits ([MethodSearch]). Automatic
 * for the place first; the one in use carries the gold check; a touch chooses it and goes back.
 */
@Composable
private fun MethodPage(contentPadding: PaddingValues, autoName: String, selected: String?, ar: Boolean, onBack: () -> Unit, onSelect: (String?) -> Unit) {
    val authorityName = com.noor.app.ui.components.authorityNames()
    val c = NoorTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val hay = remember { Profiles.ALL.associate { p -> p.id to MethodSearch.haystack(p) { cc, inArabic -> com.noor.app.data.WorldStore.countryName(cc, inArabic) } } }
    val autoHay = remember(autoName) { MethodSearch.fold(autoName) }
    val q = query.trim()
    val shown = buildList<Pair<String?, String>> {
        if (MethodSearch.matches(autoHay, q)) add(null to autoName)
        for (p in Profiles.ALL) if (MethodSearch.matches(hay.getValue(p.id), q)) add(p.id to authorityName(p.nameEn, p.nameAr))
    }
    NoorPage(stringResource(R.string.authority), contentPadding, onBack = onBack) {
        NoorSearchField(query, { query = it }, stringResource(R.string.method_search))
        if (shown.isEmpty()) Text(stringResource(R.string.method_no_results, q), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp))
        else SettingsSection("") {
            shown.forEachIndexed { i, (id, name) ->
                if (i > 0) SettingsDivider()
                ChoiceRow(name, id == selected) { onSelect(id) }
            }
        }
    }
}

/** A choice in a list of many: its name, and the gold check when it is the one in use. */
@Composable
private fun ChoiceRow(name: String, on: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clickable(role = Role.RadioButton, onClick = com.noor.app.ui.components.withFeel(com.noor.app.ui.components.Feel.TICK, onClick)).semantics { selected = on }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = if (on) c.goldText else c.textPrimary, modifier = Modifier.weight(1f))
        androidx.compose.foundation.layout.Box(Modifier.padding(start = 8.dp).size(24.dp), contentAlignment = Alignment.Center) {
            if (on) androidx.compose.material3.Icon(Icons.Rounded.Check, null, tint = c.gold, modifier = Modifier.size(20.dp))
        }
    }
}

/** One group of the acknowledgements: whose work it is and on what terms, as its licence asks to have it said. */
@Composable
private fun Credit(title: Int, body: String) {
    SettingsSection(stringResource(title)) {
        Text(body, style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 21.sp), color = NoorTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
    }
}

/** A link that keeps out of the way: a line of quiet text in the middle of the page, a full touch target. */
@Composable
private fun QuietLink(text: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = NoorTheme.colors.textSecondary,
            modifier = Modifier.heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = com.noor.app.ui.components.withTick(onClick)).padding(horizontal = 16.dp, vertical = 14.dp))
    }
}

/**
 * The head of the About page (0.25): Minhad's mark as the launcher shows it (the crescent and its star over the
 * Earth's edge at first light), the name, and (0.27) its version under it.
 */
@Composable
private fun AboutHeader(version: String) {
    val c = NoorTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(104.dp).androidx_shadow().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
        ) {
            // (The launcher shows the middle two thirds of an adaptive icon's layers: so here.)
            val layer = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_background), null, layer)
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null, layer)
        }
        Text(stringResource(R.string.app_name), color = c.textPrimary, modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 28.sp))
        Text(version, color = c.textSecondary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun Modifier.androidx_shadow(): Modifier = this.then(Modifier.shadow(16.dp, androidx.compose.foundation.shape.RoundedCornerShape(24.dp), ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)))

/** (0.37) The six times of [day], each under its name: three beside three where the page is narrow or the text large. */
@Composable
internal fun TodaysTimes(day: com.noor.prayer.PrayerDay, f: Formatter) {
    val c = NoorTheme.colors
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    com.noor.app.ui.components.GlassCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp)) {
            val rows = Prayer.entries.chunked(if (maxWidth / scale < 480.dp) 3 else 6)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in rows) Row(Modifier.fillMaxWidth()) {
                    for (p in row) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        com.noor.app.ui.components.WholeWords(f.prayerNameShort(p, day.date), MaterialTheme.typography.labelMedium, c.textSecondary, asOneLine = true)
                        com.noor.app.ui.components.WholeWords(day.clock[p]?.let { f.timeText(it) } ?: "—", MaterialTheme.typography.bodyMedium.merge(com.noor.app.ui.theme.Tabular).copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), c.textPrimary, asOneLine = true)
                    }
                }
            }
        }
    }
}

/** Personal adjustments (0.14: a sheet): minutes added to or taken from each time, and Reset. (0.37) Beside each the time that comes of it, [today]'s. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OffsetsSheet(offsets: Map<Prayer, Int>, f: Formatter, today: com.noor.prayer.PrayerDay?, onStep: (Prayer, Int) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    val c = NoorTheme.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    NoorSheet(onDismiss, sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
            Text(stringResource(R.string.adjustments), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.padding(top = 6.dp))
            Text(stringResource(R.string.adjustments_body), style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            for (p in Prayer.entries) {
                val m = offsets[p] ?: 0
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    // (0.37: the time under the name where the text is large: beside it, neither had room.)
                    val time = today?.clock?.get(p)?.let { f.timeText(it).replace(' ', '\u00A0') }
                    val timeStyle = MaterialTheme.typography.bodyMedium.merge(com.noor.app.ui.theme.Tabular)
                    val timeInk = if (m != 0) c.goldText else c.textSecondary
                    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
                    Column(Modifier.weight(1f)) {
                        Text(f.prayerName(p), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                        if (large && time != null) Text(time, style = timeStyle, color = timeInk)
                    }
                    if (!large && time != null) Text(time, style = timeStyle, color = timeInk, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
                    Stepper(f.prayerName(p), f.signed(m), { onStep(p, -1) }, { onStep(p, +1) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NoorButton(stringResource(R.string.reset), onReset, Modifier.weight(1f), kind = ButtonKind.Tonal)
                NoorButton(stringResource(R.string.done), { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }, Modifier.weight(1f))
            }
        }
    }
}

private fun highLatLabelStatic(r: HighLatitudeRule): Int = when (r) {
    HighLatitudeRule.ANGLE_BASED -> R.string.hl_angle
    HighLatitudeRule.MIDDLE_OF_NIGHT -> R.string.hl_middle
    HighLatitudeRule.ONE_SEVENTH -> R.string.hl_seventh
    HighLatitudeRule.NONE -> R.string.hl_none
}

@Composable private fun highLatLabel(r: HighLatitudeRule) = stringResource(highLatLabelStatic(r))

/** A language in its own name ("Türkçe", "اردو"); the phone's own in the screen's language. */
@Composable private fun languageLabel(l: Language) = when (l) {
    Language.SYSTEM -> stringResource(R.string.lang_system)
    Language.ENGLISH -> stringResource(R.string.lang_en)
    Language.ARABIC -> stringResource(R.string.lang_ar)
    else -> l.lang?.autonym ?: l.tag
}

/**
 * (0.37) An authority known to few by its letters, in words: IACAD is Dubai's Islamic Affairs and Charitable Activities
 * Department, ISNA the Islamic Society of North America. Those known at home by the name they carry (JAKIM, MUIS, Diyanet,
 * Kemenag) keep it. The letters stand on the page behind the row and in the list of methods.
 */
internal fun sourceInWords(name: String): String = when {
    "IACAD" in name -> "Islamic Affairs, Dubai"
    "ISNA" in name -> "Islamic Society of North America"
    else -> name
}

@Composable private fun themeLabel(t: ThemeMode) = stringResource(
    when (t) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.DARK -> R.string.theme_dark; ThemeMode.LIGHT -> R.string.theme_light },
)

/** (0.35 bug hunt) The last answer of "Refresh location now" confirmed under the finger (for the whole app's life). */
internal object RefreshConfirmed {
    @Volatile private var id = 0L
    /** True the first time [eventId] is offered (and for no answer older than one already confirmed). */
    @Synchronized fun take(eventId: Long): Boolean = if (eventId > id) { id = eventId; true } else false
}

/**
 * (0.35) The end of "Refresh location now": a small ring turning while the search runs; when a place came, a tick that
 * grows in (and the phone's confirm tick under the finger); when the phone's location is off, "Turn on". Nothing else.
 */
@Composable
private fun RefreshMark(running: Boolean, event: com.noor.app.data.Relocator.Event?, turnOn: String?) {
    val c = NoorTheme.colors
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val found = event?.outcome is com.noor.app.data.Relocator.Outcome.Found
    // (0.35 bug hunt) Once for each answer, by its id: keyed to the state, it confirmed again each time Settings was
    // opened while the answer was still on show. (0.35 haptics: confirm when a place came, reject when none could.)
    androidx.compose.runtime.LaunchedEffect(event?.id) {
        if (event != null && RefreshConfirmed.take(event.id)) haptic.feel(if (found) com.noor.app.ui.components.Feel.CONFIRM else com.noor.app.ui.components.Feel.REJECT)
    }
    androidx.compose.animation.AnimatedContent(
        targetState = when { running -> 1; found -> 2; turnOn != null -> 3; else -> 0 },
        transitionSpec = { (androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f)) togetherWith androidx.compose.animation.fadeOut() },
        label = "refreshMark",
    ) { state ->
        when (state) {
            1 -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = c.goldText, strokeWidth = 2.dp)
            2 -> androidx.compose.material3.Icon(Icons.Rounded.Check, null, tint = c.goldText, modifier = Modifier.size(22.dp))
            3 -> Text(turnOn ?: "", style = MaterialTheme.typography.labelLarge, color = c.goldText)
            else -> androidx.compose.foundation.layout.Spacer(Modifier.size(0.dp))
        }
    }
}

/** (0.35) The theme's sign: the sun for Day, the moon for Night, and (0.37) both together for the phone's own choice:
 *  until 0.36 an A in a flower, which had to be touched to be understood. */
private fun themeSign(m: ThemeMode): com.noor.app.ui.components.Sign = when (m) {
    ThemeMode.SYSTEM -> com.noor.app.ui.components.Sign.Drawing(R.drawable.ic_theme_auto)
    ThemeMode.LIGHT -> com.noor.app.ui.components.Sign.Symbols(Icons.Rounded.LightMode)
    ThemeMode.DARK -> com.noor.app.ui.components.Sign.Symbols(Icons.Rounded.DarkMode)
}
