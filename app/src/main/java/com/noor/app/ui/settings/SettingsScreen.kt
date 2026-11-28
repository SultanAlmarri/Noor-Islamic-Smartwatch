package com.noor.app.ui.settings

import android.Manifest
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
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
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
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.AsrSchool
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import kotlinx.coroutines.launch

private enum class Dialog { NONE, ASR, HIGH_LAT, OFFSETS, BACKGROUND, SAMSUNG_LIVE }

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
)

/** Groups with no title (a row whose name says it all), by number. */
private const val UNTITLED_2 = -2
private const val UNTITLED_3 = -3
private const val UNTITLED_4 = -4
private const val UNTITLED_6 = -6

/**
 * The pages of Settings: the first, and those it opens (0.15: prayer times, language; 0.25: the countdown
 * notification, About). 0.27: the calculation methods' list, with its search, opens from Prayer times; the
 * acknowledgements only from the foot of About, never from search (the owner: "keep it hidden in the About Minhad
 * section"). ([depth]: for the direction pages slide in.)
 */
private enum class SettingsPage(val depth: Int) { ROOT(0), TIMES(1), LANGUAGE(1), STATUS(1), ABOUT(1), METHOD(2), CREDITS(2) }
private val SettingsPage.parent: SettingsPage get() = when (this) {
    SettingsPage.METHOD -> SettingsPage.TIMES
    SettingsPage.CREDITS -> SettingsPage.ABOUT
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
    val f = Formatter(ar, s.numerals, s.timeFormat)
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

    val background = com.noor.app.ui.components.rememberPermissionRequest(Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        { com.noor.app.ui.components.appDetailsSettings(it) }) { granted -> vm.setBackgroundUpdates(granted) }
    // The persistent notification needs the notification permission (Android 13+); it turns on only once granted.
    val statusPermission = com.noor.app.ui.components.rememberNotificationRequest { granted -> if (granted) vm.setStatusNotification(true) }

    val currentPlace = remember(s) { PrayerProvider.place(s.copy(profileId = null)) }
    val autoAuthority = currentPlace?.let { PrayerProvider.authority(s.copy(profileId = null), it) }
    val autoName = stringResource(R.string.authority_auto) + (autoAuthority?.let { ": " + if (ar) it.nameAr else it.nameEn } ?: "")
    val context = androidx.compose.ui.platform.LocalContext.current
    val profileName = s.profileId?.let { Profiles.byId(it) }?.let { if (ar) it.nameAr else it.nameEn } ?: autoName
    // The name of what the times follow, short: the chosen method, or the authority chosen for the place.
    // (0.25: without what stands in brackets after it: "IACAD — Dubai (Dulook DXB)" broke over two lines on the page's
    // card and left "DXB)" alone on the second; the full name is in the method's own row and in its list.)
    val timesName = (s.profileId?.let { Profiles.byId(it) }?.let { if (ar) it.nameAr else it.nameEn }
        ?: autoAuthority?.let { if (ar) it.nameAr else it.nameEn } ?: stringResource(R.string.authority_auto)).substringBefore(" (").trim()

    // On what grounds today's times stand, for the Prayer times page's card (its title already names the authority).
    val app = context.applicationContext as com.noor.app.NoorApplication
    val basis = remember(s) {
        val place = PrayerProvider.place(s) ?: return@remember null
        val profile = PrayerProvider.profile(s, place)
        val auth = PrayerProvider.authority(s, place)
        val official = runCatching { PrayerProvider.resolve(java.time.LocalDate.now(place.zone), place, profile, s, app.container.timetables).official }.getOrDefault(false)
        Triple(auth, profile, official)
    }
    val basisShort = basis?.let { (auth, _, official) ->
        stringResource(when {
            official -> R.string.basis_official
            auth == null -> R.string.basis_manual
            auth.kind == com.noor.prayer.authority.SourceKind.VALIDATED_CALCULATION -> R.string.basis_validated
            auth.kind == com.noor.prayer.authority.SourceKind.AUTHORITY_PARAMETERS -> R.string.basis_parameters
            else -> R.string.basis_recognised
        })
    }

    // Permissions can change while Noor is in the background (the user comes back from Android's settings): read again.
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val bgOn = remember(s, resumed) { s.backgroundUpdates && vm.hasBackgroundPermission() }
    val precise = remember(s, resumed) { vm.hasPrecise() }

    val placeTitle = currentPlace?.let { if (ar) it.nameAr ?: it.nameEn else it.nameEn } ?: stringResource(R.string.location_unknown)
    // 0.15: the school in use, named, also when it is the method's own ("Standard · the method's default"): "Method
    // default" alone said nothing about which.
    val methodAsr = basis?.second?.asrSchool ?: AsrSchool.STANDARD
    val asrName: @Composable (AsrSchool) -> String = { a -> stringResource(if (a == AsrSchool.HANAFI) R.string.asr_hanafi else R.string.asr_standard) }
    val asrLabel = when (s.asrSchool) {
        null -> asrName(methodAsr) + " · " + stringResource(R.string.asr_profile_default)
        else -> asrName(s.asrSchool!!)
    }
    val adj = s.offsets.entries.joinToString("  ") { (p, m) -> "${f.prayerName(p)} ${f.digits(if (m > 0) "+$m" else "$m")}" }
    // (0.25: "+1 day", "0 days": a bare "0" beside the stepper said nothing.)
    val hijriValue = androidx.compose.ui.res.pluralStringResource(R.plurals.days_signed, kotlin.math.abs(s.hijriAdjust),
        f.digits(when { s.hijriAdjust > 0 -> "+${s.hijriAdjust}"; s.hijriAdjust < 0 -> "−${-s.hijriAdjust}"; else -> "0" }))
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
                }, detail = stringResource(if (precise) R.string.location_precise_short else R.string.location_approximate_short)))
            add(SettingRow(R.string.settings_location, Icons.Rounded.MyLocation, stringResource(R.string.refresh_location), null, kwLocation, { vm.refreshLocation() }))
        }
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.Schedule, stringResource(R.string.settings_calculation), null,
            stringResource(R.string.kw_authority) + " " + stringResource(R.string.kw_adjust) + " " + stringResource(R.string.kw_hijri), { page = SettingsPage.TIMES }, detail = timesName))
        // (0.15.2: the Adhan has its own tab; here only for search.)
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.NotificationsActive, stringResource(R.string.adhan_title), null, stringResource(R.string.kw_alerts), { onOpenRoute(Routes.ADHAN) },
            detail = stringResource(if (s.alerts.enabled) R.string.settings_on else R.string.settings_off), listed = false))
        // 0.25: the notification bar has a page of its own (on a phone with Android 16 its switch and the status-bar
        // timer's options were four rows of the first page); the row says whether it is on.
        val statusPage = SettingsPage.STATUS
        val statusShown = statusOn
        add(SettingRow(R.string.settings_group_prayer, Icons.Rounded.Notifications, stringResource(R.string.status_setting), null, stringResource(R.string.kw_status), { page = statusPage },
            detail = stringResource(if (statusShown) R.string.settings_on else R.string.settings_off)))
        add(SettingRow(0, Icons.Rounded.Notifications, stringResource(R.string.status_show), stringResource(R.string.status_setting_desc), stringResource(R.string.kw_status) + " " + stringResource(R.string.status_setting), null, page = statusPage,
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
            val samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true) && seen != com.noor.app.notify.LivePromotion.State.REFUSED
            val openSettings = {
                runCatching {
                    context.startActivity(android.content.Intent(if (Build.VERSION.SDK_INT >= 36) android.provider.Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS
                        else android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }.recoverCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Unit
            }
            add(SettingRow(R.string.status_chip_group, Icons.Rounded.Timer, stringResource(R.string.status_chip_setting),
                if (!newEnough) stringResource(R.string.status_chip_needs_16, f.number(16)) else stringResource(when {
                    s.statusBarChip && !allowed -> R.string.status_chip_blocked
                    s.statusBarChip && seen == com.noor.app.notify.LivePromotion.State.REFUSED -> R.string.status_chip_refused
                    // (0.22.2) Android accepts it, but a Samsung phone shows other apps' countdowns in the status bar
                    // only with Developer options → "Live notifications for all apps" on (the owner found it so):
                    // say so, and the steps are one tap away.
                    s.statusBarChip && samsung -> R.string.status_chip_samsung
                    s.statusBarChip && seen == com.noor.app.notify.LivePromotion.State.PROMOTED -> R.string.status_chip_promoted
                    else -> R.string.status_chip_desc
                }), stringResource(R.string.kw_status),
                when { newEnough && s.statusBarChip && !allowed -> openSettings; newEnough && s.statusBarChip && samsung -> { { dialog = Dialog.SAMSUNG_LIVE } }; else -> null },
                toggle = if (newEnough) s.statusBarChip to { on -> if (on) com.noor.app.notify.LivePromotion.retry(context); vm.setStatusBarChip(on) } else null, page = statusPage,
                // (0.25: on a phone before Android 16 the row could do nothing and looked as if it could: search still finds it.)
                listed = newEnough))
            // (0.24, the owner) The timer in the status bar without Minhad's icon beside it (off by default).
            if (newEnough && s.statusBarChip) add(SettingRow(R.string.status_chip_group, Icons.AutoMirrored.Rounded.Label, stringResource(R.string.status_chip_icon_setting),
                stringResource(R.string.status_chip_icon_desc), stringResource(R.string.kw_status), null,
                toggle = s.statusChipIcon to { on -> vm.setStatusChipIcon(on) }, page = statusPage))
            // (0.23.2) The timer counted by Android itself, on the phone's clock: exact, in the phone's digits, no sign.
            if (newEnough && s.statusBarChip) add(SettingRow(R.string.status_chip_group, Icons.Rounded.AccessTime, stringResource(R.string.status_chip_system_setting),
                stringResource(if (s.statusChipSystemTimer) R.string.status_chip_system_on else R.string.status_chip_system_off), stringResource(R.string.kw_status), null,
                toggle = s.statusChipSystemTimer to { on -> vm.setStatusChipSystemTimer(on) }, page = statusPage))
        }
        add(SettingRow(R.string.settings_alerts, Icons.Rounded.History, stringResource(R.string.history_title), null, stringResource(R.string.kw_alerts), { onOpenRoute(Routes.ADHAN_HISTORY) }, listed = false))
        // (0.27, the owner) The theme is chosen on its row: System, Day, Night. Nothing opens.
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Brightness6, stringResource(R.string.theme), null, stringResource(R.string.kw_theme) + " " + words(themes), null,
            choices = { SettingsSegmented(Icons.Rounded.Brightness6, stringResource(R.string.theme), themes, s.theme) { vm.setTheme(it) } }))
        // 0.9.8: the landscape under the home screen's sky; 0.15: the home screen's page (scenery, sky, countdown).
        run {
            val place = PrayerProvider.place(s)
            val t = com.noor.app.sky.Biome.of(s.scenery, place?.countryCode, place?.point?.elevationM, place?.point?.latitude)
            val name = stringResource(sceneryName(t))
            add(SettingRow(R.string.settings_appearance, Icons.Rounded.Landscape, stringResource(R.string.scenery_title), null,
                stringResource(R.string.kw_scenery) + " " + stringResource(R.string.scenery_auto_short, name), { onOpenRoute(Routes.SCENERY) }, detail = name))
            // (It lives on the home screen's page, where the countdown is seen; search finds it from here.)
            add(SettingRow(R.string.countdown_group, Icons.Rounded.Timer, stringResource(R.string.elapsed_setting), stringResource(R.string.elapsed_setting_desc, f.number(30)),
                stringResource(R.string.kw_status), null, toggle = s.elapsedAfterPrayer to { on -> vm.setElapsedAfterPrayer(on) }, listed = false))
        }
        // 0.24: the home screen's widgets, each customised from here too.
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Widgets, stringResource(R.string.w_widgets_title), null,
            stringResource(R.string.w_kw_widgets) + " " + stringResource(R.string.w_widgets_row_note), { onOpenRoute(Routes.WIDGETS) }))
        add(SettingRow(R.string.settings_appearance, Icons.Rounded.Language, stringResource(R.string.settings_language), null,
            stringResource(R.string.kw_language) + " " + stringResource(R.string.kw_numerals) + " " + stringResource(R.string.kw_time) + " " + words(clocks),
            { page = SettingsPage.LANGUAGE }, detail = languageLabel(s.language)))
        // 0.15.2: the watch's page lives here (set up once), no longer a tab.
        add(SettingRow(UNTITLED_4, Icons.Rounded.Watch, stringResource(R.string.watch_title), null, stringResource(R.string.kw_watch), { onOpenRoute(Routes.WATCH) }))
        // 0.25: About is a page (Minhad's mark and name, its version; 0.27: and the privacy policy, in the app itself).
        // (0.27: in one group with the watch: two cards of one row each looked like leftovers.)
        add(SettingRow(UNTITLED_4, Icons.Rounded.Info, stringResource(R.string.about_title), null, stringResource(R.string.about_version_row) + " " + stringResource(R.string.kw_privacy),
            { page = SettingsPage.ABOUT }, detail = f.digits(BuildConfigInfo.versionName)))
        add(SettingRow(UNTITLED_3, Icons.Rounded.Lock, stringResource(R.string.privacy_title), null, stringResource(R.string.kw_privacy), { onOpenRoute(Routes.PRIVACY) }, page = SettingsPage.ABOUT))

        // ---- Prayer times: how they are worked out, and the Hijri date (0.27: it was under Language and region).
        // Set once by most people, so a page of its own (progressive disclosure), opened from the first page.
        val times = SettingsPage.TIMES
        // (0.27: "Automatic for my location" alone when it is: the card above names the authority.)
        add(SettingRow(0, Icons.Rounded.Public, stringResource(R.string.authority), if (s.profileId == null) stringResource(R.string.authority_auto) else profileName,
            stringResource(R.string.kw_authority), { page = SettingsPage.METHOD }, page = times))
        add(SettingRow(0, Icons.Rounded.Schedule, stringResource(R.string.asr_method), asrLabel, stringResource(R.string.kw_asr), { dialog = Dialog.ASR }, page = times))
        add(SettingRow(0, Icons.Rounded.Tune, stringResource(R.string.adjustments), adj.ifEmpty { null }, stringResource(R.string.kw_adjust), { dialog = Dialog.OFFSETS }, page = times))
        // (0.25: the date it gives today stands under the group: beside the stepper it broke over three lines.)
        add(SettingRow(UNTITLED_6, Icons.Rounded.CalendarMonth, stringResource(R.string.hijri_adjust), null,
            stringResource(R.string.kw_hijri), null, page = times,
            trailing = { Stepper(hijriValue, { vm.setHijriAdjust(s.hijriAdjust - 1) }, { vm.setHijriAdjust(s.hijriAdjust + 1) }) }))
        // (Only where it can matter, 45° and beyond, or once it has been changed; search finds it anywhere.)
        val farFromEquator = (currentPlace?.point?.latitude?.let { kotlin.math.abs(it) } ?: 0.0) >= 45.0
        add(SettingRow(UNTITLED_2, Icons.Rounded.Explore, stringResource(R.string.high_latitude), highLatLabel(s.highLatitudeRule), stringResource(R.string.kw_high_latitude), { dialog = Dialog.HIGH_LAT }, page = times,
            listed = farFromEquator || s.highLatitudeRule != HighLatitudeRule.ANGLE_BASED))

        // ---- Language & numerals (0.27: "Language and region" until then; the owner: "it should be like language &
        // numerals"): the app's language and how numbers and times are written, each chosen on its row.
        val lang = SettingsPage.LANGUAGE
        add(SettingRow(0, Icons.Rounded.Language, stringResource(R.string.language), null, stringResource(R.string.kw_language) + " " + words(languages), null, page = lang,
            choices = { SettingsSegmented(Icons.Rounded.Language, stringResource(R.string.language), languages, s.language) { vm.setLanguage(it) } }))
        add(SettingRow(0, Icons.Rounded.Numbers, stringResource(R.string.numerals), null, stringResource(R.string.kw_numerals), null, page = lang,
            choices = { SettingsSegmented(Icons.Rounded.Numbers, stringResource(R.string.numerals), numerals, s.numerals) { vm.setNumerals(it) } }))
        add(SettingRow(0, Icons.Rounded.AccessTime, stringResource(R.string.time_format), null, stringResource(R.string.kw_time) + " " + words(clocks), null, page = lang,
            choices = { SettingsSegmented(Icons.Rounded.AccessTime, stringResource(R.string.time_format), clocks, s.timeFormat) { vm.setTimeFormat(it) } }))
    }
    val footers = mapOf(
        UNTITLED_6 to stringResource(R.string.hijri_today_is, f.hijri(com.noor.prayer.HijriDate.of(java.time.LocalDate.now(currentPlace?.zone ?: java.time.ZoneId.systemDefault()), s.hijriAdjust))),
    )
    var query by rememberSaveable { mutableStateOf("") }

    @Composable
    fun item(r: SettingRow) {
        val t = r.toggle
        when {
            r.choices != null -> r.choices.invoke()
            t != null -> SettingsSwitch(r.icon, r.title, r.value, t.first, onChange = t.second)
            else -> SettingsItem(r.icon, r.title, r.value, r.onClick, detail = r.detail, trailing = r.trailing)
        }
    }
    @Composable
    fun groups(of: SettingsPage) {
        rows.filter { it.page == of && it.listed }.groupBy { it.group }.forEach { (group, list) ->
            SettingsSection(if (group <= 0) "" else stringResource(group), footer = footers[group]) {
                list.forEachIndexed { i, r -> if (i > 0) SettingsDivider(); item(r) }
            }
        }
    }

    // A page of Settings opens on top of the one it is opened from, as on iOS; Back (the chevron, the system's back) returns.
    androidx.activity.compose.BackHandler(enabled = page != SettingsPage.ROOT) { page = page.parent }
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
        when (shown) {
            SettingsPage.ROOT -> NoorPage(stringResource(R.string.tab_settings), contentPadding) {
                NoorSearchField(query, { query = it }, stringResource(R.string.settings_search))
                val q = query.trim()
                if (q.isNotEmpty()) {
                    // Every word typed must appear in the row's title, value, group, page or keywords (in the current
                    // language). A row from another page says which page it is on (a breadcrumb), and works from here.
                    val words = q.lowercase().split(Regex("\\s+"))
                    val pageName = mapOf(SettingsPage.TIMES to stringResource(R.string.settings_calculation), SettingsPage.LANGUAGE to stringResource(R.string.settings_language),
                        SettingsPage.STATUS to stringResource(R.string.status_setting), SettingsPage.ABOUT to stringResource(R.string.about_title))
                    val home = stringResource(R.string.scenery_title)
                    val found = rows.filter { r ->
                        val hay = listOf(r.title, r.value.orEmpty(), r.detail.orEmpty(), if (r.group <= 0) "" else stringResource(r.group), pageName[r.page].orEmpty(), r.keywords).joinToString(" ").lowercase()
                        words.all { it in hay }
                    }
                    if (found.isEmpty()) Text(stringResource(R.string.settings_no_results, q), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp))
                    else SettingsSection(stringResource(R.string.settings_results)) {
                        found.forEachIndexed { i, r ->
                            if (i > 0) SettingsDivider()
                            val where = pageName[r.page] ?: if (r.group == R.string.countdown_group) home else null
                            // (A row of choices in sight is the control itself: where it lives is said by the page's
                            // name in its keywords; the others carry the breadcrumb under their title.)
                            item(if (where == null || r.choices != null) r else r.copy(value = listOfNotNull(stringResource(R.string.settings_found_in, where), r.value).joinToString(" · ")))
                        }
                    }
                } else {
                    // 0.15: the page opens on the place the times are for, in big type, with the authority they
                    // follow; the card opens the location page.
                    com.noor.app.ui.components.HeroCard(
                        icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.LocationOn),
                        overline = stringResource(R.string.loc_now_for), title = placeTitle,
                        subtitle = stringResource(if (s.locationMode == LocationMode.AUTO) R.string.loc_label_auto else R.string.loc_label_manual),
                        onClick = onOpenCities, onClickLabel = stringResource(R.string.change_location),
                        trailing = { androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(24.dp)) },
                    )
                    groups(SettingsPage.ROOT)
                }
            }
            SettingsPage.TIMES -> NoorPage(stringResource(R.string.settings_calculation), contentPadding, onBack = { page = SettingsPage.ROOT }) {
                // What the times follow now, and on what grounds (official timetable, checked calculation...).
                com.noor.app.ui.components.HeroCard(
                    icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Verified),
                    overline = stringResource(R.string.times_follow), title = timesName, subtitle = basisShort,
                )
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
                Credit(R.string.credits_sounds, stringResource(R.string.credits_sounds_body))
                Credit(R.string.credits_software, stringResource(R.string.credits_software_body))
            }
        }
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
        Dialog.OFFSETS -> OffsetsSheet(s.offsets, f, onSet = { p, m -> vm.setOffset(p, m) }, onReset = { vm.resetOffsets() }, onDismiss = { dialog = Dialog.NONE })
        Dialog.SAMSUNG_LIVE -> AlertDialog(
            onDismissRequest = { dialog = Dialog.NONE },
            containerColor = c.surface, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
            title = { Text(stringResource(R.string.samsung_live_title)) },
            text = { Text(stringResource(R.string.samsung_live_steps)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = Dialog.NONE
                    // Developer options if they are on; otherwise "About phone", where they are turned on (step 1).
                    val dev = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
                    val action = if (dev) android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS else android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS
                    runCatching { context.startActivity(android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .recoverCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text(stringResource(R.string.samsung_live_open), color = c.goldText) }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.NONE }) { Text(stringResource(R.string.samsung_live_done), color = c.textSecondary) } },
        )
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
    val c = NoorTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val hay = remember { Profiles.ALL.associate { p -> p.id to MethodSearch.haystack(p) { cc, inArabic -> com.noor.app.data.WorldStore.countryName(cc, inArabic) } } }
    val autoHay = remember(autoName) { MethodSearch.fold(autoName) }
    val q = query.trim()
    val shown = buildList<Pair<String?, String>> {
        if (MethodSearch.matches(autoHay, q)) add(null to autoName)
        for (p in Profiles.ALL) if (MethodSearch.matches(hay.getValue(p.id), q)) add(p.id to if (ar) p.nameAr else p.nameEn)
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
            .clickable(role = Role.RadioButton, onClick = com.noor.app.ui.components.withTick(onClick)).semantics { selected = on }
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

/** Personal adjustments (0.14: a sheet): minutes added to or taken from each time, and Reset. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OffsetsSheet(offsets: Map<Prayer, Int>, f: Formatter, onSet: (Prayer, Int) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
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
                    Text(f.prayerName(p), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Stepper(f.digits(if (m > 0) "+$m" else "$m"), { onSet(p, m - 1) }, { onSet(p, m + 1) })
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

@Composable private fun languageLabel(l: Language) = stringResource(
    when (l) { Language.SYSTEM -> R.string.lang_system; Language.ENGLISH -> R.string.lang_en; Language.ARABIC -> R.string.lang_ar },
)

@Composable private fun themeLabel(t: ThemeMode) = stringResource(
    when (t) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.DARK -> R.string.theme_dark; ThemeMode.LIGHT -> R.string.theme_light },
)
