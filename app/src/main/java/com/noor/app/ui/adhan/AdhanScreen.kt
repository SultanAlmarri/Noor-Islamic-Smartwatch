package com.noor.app.ui.adhan

import android.content.Context
import com.noor.app.ui.components.uiWords
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.HeroCard
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.PrayerIcon
import com.noor.app.ui.components.WholeWords
import com.noor.app.ui.components.breakable
import com.noor.app.ui.components.scaleForWords
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.ChoiceDialog
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTile
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.settings.SectionFooter
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.tight
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlert
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/**
 * Something that stands between the user's choices and an alert that sounds, and the one action that fixes it.
 * [blocking]: it stops the alert altogether (not just makes it late): said on the hero card too, in the danger colour.
 */
internal class Issue(val text: String, val action: String?, val onAction: (() -> Unit)?, val icon: ImageVector = Icons.Rounded.WarningAmber, val blocking: Boolean = false)

/**
 * The Adhan tab (0.25), organised round the person, not round the app's problems and options. Two pages under one
 * switch, Prayers and Alarms. Prayers, top to bottom: the one switch for all prayer alerts, always under the same name,
 * with what happens next under it (or Off, or that it will not sound); one line with one button for whatever needs
 * fixing, and only then; the six prayers, each with the home screen's sky for it, what it plays, today's time and its
 * switch (0.26); what every prayer plays and how, set at once (0.26: the sound, the volume, Start softly, Vibrate);
 * then the test, the record of what happened, and what is set once (which device, silent mode, the library).
 */
@Composable
fun AdhanScreen(
    contentPadding: PaddingValues,
    onOpenPrayer: (Prayer) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenMySounds: () -> Unit,
    onOpenHistory: () -> Unit = {},
    vm: AdhanViewModel = viewModel(),
    onOpenLocation: () -> Unit = {},
    /** The sound picker for every prayer at once (0.16: the voices; 0.26: everything a prayer can play). */
    onOpenVoice: () -> Unit = {},
    /** 0.17: an alarm (0: a new one). */
    onOpenAlarm: (Int) -> Unit = {},
    /**
     * 0.32: opened on its "Devices and silent mode" page from another page (Settings → Galaxy Watch, "Alerts ring on"):
     * [onLeave] is that page's way back, so Back returns there and not to the Adhan tab's first page.
     */
    onLeave: (() -> Unit)? = null,
    /** (10 December 2026) Only the prayers' Adhan (0) or only the alarms (1), each its own tab; null: both, under the switch. */
    only: Int? = null,
) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val a = s.alerts
    val ready by vm.readiness.collectAsStateWithLifecycle()
    val next = vm.nextNow(s)
    val hasLocation by vm.hasLocation.collectAsStateWithLifecycle()
    val watches by vm.watches.collectAsStateWithLifecycle()
    val watchGap by vm.watchGap.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    val rings = vm.ringsNow(s)
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = Formatter(ar, s.numerals, s.timeFormat, uiw)
    val context = LocalContext.current


    // (The living app, A2) The day's light, once through the six signs as the tab is opened.
    val dayLight = com.noor.app.ui.components.alive.rememberDayLight(contentPadding.calculateBottomPadding() - com.noor.app.TabBarClear)

    // (Not twice on entry: the view model has just done it; once each time the page comes back.)
    LifecycleResumeEffect(Unit) { vm.onShown(); onPauseOrDispose { } }
    // (Messages from the page's actions, such as the test's "in 10 seconds", or that it could not be set.)
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) { message?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show(); vm.consumeMessage() } }
    val notifPermission = com.noor.app.ui.components.rememberNotificationRequest { vm.refresh() }
    val phone = a.enabled && a.device.includes(AlertDevice.PHONE)
    val watch = a.enabled && a.device.includes(AlertDevice.WATCH)
    // What keeps the prayers' alerts from sounding on the watch: said on the tab, and where the device is chosen.
    val onWatch = if (watch) watchIssues(watches, watchGap, alone = !phone, onOpen = { vm.openNoorOnWatch(it) }, onUsePhone = {
        vm.setDevice(AlertDevice.PHONE)
        if (ready.canRequestNotifications) notifPermission()
    }) else emptyList()

    // 0.15.2: what is used often on the first page (the switch and what comes next, what needs fixing, the voice and
    // the prayers, the test and the history); what is set once and left (phone or watch, how the sound behaves, the
    // library) one level down (the owner: "the more used features should get the priority"). 0.25: that page is named
    // for what it holds, "Sound and devices" ("More settings" was the name of a drawer).
    var page by rememberSaveable { mutableStateOf(if (onLeave != null) 1 else 0) }
    /** 0.17.1: 0 the prayers' Adhan, 1 the alarms. */
    var section by rememberSaveable { mutableStateOf(only ?: 0) }
    // (0.26 review) The alarms being chosen to delete, held here so that Delete stands in a bar at the page's foot.
    val alarmChoice = remember { AlarmChoice() }
    LaunchedEffect(section) { if (section != 1) alarmChoice.stop() }
    val choosing = section == 1 && alarmChoice.selecting && a.alarms.isNotEmpty()
    // (0.26 review) "Set for every prayer · Undo", when a change for every prayer overwrote prayers that differed.
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    EveryPrayerUndo(vm, snackbar)
    androidx.activity.compose.BackHandler(enabled = page != 0 && onLeave == null) { page = 0 }
    val reselect = com.noor.app.LocalTabReselect.current
    var seenReselect by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(reselect) { if (reselect != 0 && reselect != seenReselect) page = 0; seenReselect = reselect }
    // (Journeys J14, 25 December 2026) The tab keeps its place while a page it opened is on show: scrolled to "Devices and
    // silent mode" it came back at its top. A page left for good starts at its top again. (As Settings does, b29ebd1a.)
    val places = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    LaunchedEffect(page) { for (p in 1..2) if (p != page) places.removeState(p) }
    androidx.compose.animation.AnimatedContent(
        targetState = page, label = "adhanPage",
        transitionSpec = {
            val dir = if (targetState > initialState) androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.Start else androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection.End
            (slideIntoContainer(dir, androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Standard, easing = com.noor.app.ui.components.NoorMotion.Ease)) { it / 5 } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Standard))) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Quick))
        },
    ) { shown -> places.SaveableStateProvider(shown) {
    // (0.25: the page has the tab's name. It was "Adhan & alerts" under a tab "Adhan" with a first segment "Adhan".)
    val footBottom = (contentPadding.calculateBottomPadding() - com.noor.app.TabBarClear).coerceAtLeast(0.dp)
    // (While choosing, the list's end is lifted clear of the bar with Delete.)
    val tabPadding = if (choosing) PaddingValues(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + FootBarHeight + 12.dp) else contentPadding
    if (shown == 0) NoorPage(stringResource(if (only == 1) R.string.alarms_title else R.string.tab_adhan), tabPadding, floating = {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            NoorSnackbarHost(snackbar, Modifier.align(Alignment.CenterHorizontally).padding(bottom = if (choosing) 0.dp else contentPadding.calculateBottomPadding()))
            if (choosing) AlarmsDeleteBar(alarmChoice, a, vm, footBottom)
        }
    }) {
        // What needs fixing, for each of the two pages its own: what would stop or delay the prayers' alerts, and what
        // would stop or delay an alarm (0.25: until 0.24 one list of everything stood, in full, on both).
        // (Without a place there are no times to alert at: that comes first, with the way to set one.)
        val noPlace = if (!hasLocation) listOf(Issue(stringResource(R.string.adhan_no_location), stringResource(R.string.set_location), onOpenLocation, blocking = true)) else emptyList()
        // (0.15: what stops an alert altogether comes first, before what only makes it late.)
        val adhanIssues = (noPlace + (if (phone) phoneIssues(ready, a, context, forAlarms = false) { notifPermission() } else emptyList()) +
            onWatch).sortedByDescending { it.blocking }
        val alarmIssues = (noPlace + (if (a.alarms.any { it.enabled }) phoneIssues(ready, a, context, forAlarms = true) { notifPermission() } else emptyList()))
            .sortedByDescending { it.blocking }
        // 0.17.1: the Adhan and the alarms, each a page of its own under one switch (the owner: "like the clock app,
        // but specialised for prayer times").
        if (only == null) Segmented(listOf(0 to stringResource(R.string.adhan_prayers), 1 to stringResource(R.string.alarms_title)), section, { section = it })
        if (section == 1) {
            Column(Modifier.fillMaxWidth()) {
                FixSlot(alarmIssues, if (alarmIssues.any { it.blocking }) stringResource(R.string.alarms_fix_blocked) else null, f, PaddingValues(bottom = com.noor.app.ui.components.Page.GroupGap))
                Column(Modifier.fillMaxWidth(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.noor.app.ui.components.Page.GroupGap)) {
                    AlarmsList(a, rings, f, onOpen = onOpenAlarm, onToggle = { id, on -> vm.setAlarmOn(id, on) }, vm = vm, choice = alarmChoice,
                        onSettings = { page = 2 })
                }
            }
        } else {
        // (26 December 2026) While an Adhan sounds on this phone: light round the bell, and a ring round its prayer's sign.
        val light = rememberSoundingLight()
        // The one switch, always under the same name (0.25: switched on, the card read "NEXT ADHAN / Fajr 5:20 AM"
        // beside a switch with no name). Under it what happens next; or Off; or, in the danger colour, that it will not
        // sound (what to do about it is the line under the card).
        run {
            val sounding = next?.alertFor(s)?.takeIf { hasLocation && a.enabled && a.device != AlertDevice.WATCH }
            // (25 December 2026) Not worked out yet, with prayers that alert: not "No prayer is on.". Nothing is said, and the
            // line's place is held by the one that is likely ([likelyNext]), neither seen nor read out, so that nothing moves.
            val held = sounding == null && next?.of != s && hasLocation && Prayer.entries.any { a.alert(it).enabled }
            val n = sounding?.planned?.let { Coming(it.prayer, it.date, it.at, sounding.zone) } ?: if (held) likelyNext(rings, a) else null
            // (0.27 review: "Next: Fajr 5:24 AM" over a list whose Fajr reads 5:23, today's: when the next alert is on
            // another day the line names the day, "Next: Fajr tomorrow 5:24 AM". The times are the planner's, untouched.)
            val nextDay = n?.let { heroDay(it.date, java.time.LocalDate.now(it.zone), f) }
            val blocked = a.enabled && adhanIssues.any { it.blocking }
            val status = when {
                !a.enabled -> stringResource(R.string.adhan_master_off)
                blocked -> stringResource(R.string.adhan_hero_blocked)
                a.device == AlertDevice.WATCH -> stringResource(R.string.adhan_on_watch_only)
                // (0.21: the time and its AM or PM kept together: on a 360 dp phone "PM" went down a line by itself.)
                // (Second review: the prayer and its time in one piece too, "Fajr 5:20 AM"; the string joins them with a
                // no-break space.)
                n != null && nextDay != null -> stringResource(R.string.r027_hero_next_day, f.prayerName(n.prayer, n.date).together(), nextDay, f.timeAt(n.at, n.zone).together())
                n != null -> stringResource(R.string.adhan_hero_next_at, f.prayerName(n.prayer, n.date).together(), f.timeAt(n.at, n.zone).together())
                else -> stringResource(R.string.adhan_next_none)
            }
            // (0.26 review: with large text "Next:" stood alone on a line over "Fajr 5:23 AM". It is now one piece;
            // where that piece does not fit beside the switch, the line is the prayer and its time alone, which under
            // "Prayer alerts" says the same.)
            // (With the day, "Fajr tomorrow 5:24 AM" may break at its spaces, between whole words: as one unbreakable piece
            // it broke inside "AM" at large text.)
            val shortNext = n?.let { f.prayerName(it.prayer, it.date).together() + (nextDay?.let { d -> " $d " } ?: NBSP) + f.timeAt(it.at, it.zone).together() }
            val toggle: (Boolean) -> Unit = { on ->
                vm.setEnabled(on)
                // The phone needs the permission only when it alerts itself (the watch asks on the watch).
                if (on && ready.canRequestNotifications && a.device.includes(AlertDevice.PHONE)) notifPermission()
            }
            // (Journeys, 25 December 2026) Where even that is too wide, on a 320 dp screen at text 1.3, the time goes
            // under the prayer's name, whole: as one piece it broke into "6:59 P" and "M".
            val apart = n?.takeIf { nextDay == null }?.let { f.prayerName(it.prayer, it.date).together() + " " + f.timeAt(it.at, it.zone).together() }
            val plain = !a.enabled || blocked || a.device == AlertDevice.WATCH
            Column(Modifier.fillMaxWidth()) {
            HeroCard(
                // (25 December 2026: the bell says what the line says, struck through while nothing will sound.)
                icon = rememberLivingBell(headBell(a, blocked, n?.prayer)),
                title = stringResource(R.string.adhan_master), titleSize = 20.sp,
                seal = Modifier.soundingRings(light, NoorTheme.colors.gold),
                subtitle = status, subtitleShorter = if (plain) emptyList() else listOfNotNull(shortNext, apart), subtitleColor = if (blocked) NoorTheme.colors.danger else null,
                subtitleHeld = held && a.enabled && !blocked && a.device != AlertDevice.WATCH,
                modifier = Modifier.clip(RoundedCornerShape(30.dp)).toggleable(a.enabled, role = Role.Switch, onValueChange = withTick(toggle)),
                // (0.18: the switch alone; the button under it that did the same was one thing too many.)
                trailing = { NoorSwitch(a.enabled, null) },
            )
            FixSlot(adhanIssues, null, f, PaddingValues(top = com.noor.app.ui.components.Page.GroupGap))
            }
        }

        // 0.26: the six prayers first, each as the home screen draws it (the owner: "use the icons you used on the home
        // screen ... it looks nice"): a small window onto its own sky, its name, today's time, what it will do in a word
        // or two, and its switch. The row opens the prayer. (0.15: listed also while the alerts are off, quiet and
        // switched off; a prayer's switch turned on then turns the alerts on for that prayer alone.)
        SettingsSection("") {
            val (nameStyle, timeStyle, markStyle) = rowStyles()
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // (Journeys, 25 December 2026) Where one prayer's name and time have no room beside each other (a 320 dp screen,
            // Android's largest display size, or large text), the time stands under the name in all six rows.
            val names = Prayer.entries.map { f.prayerName(it) }
            // (25 December 2026: until the times are worked out as the alerts use them, the rows keep their room, with nothing in it.)
            val known = rings.of != null
            val times = Prayer.entries.map { p -> rings.today[p]?.let { f.clockAt(it, rings.zone) } }
            val under = remember(names, times, nameStyle, timeStyle, markStyle, constraints.maxWidth, density) {
                fun wide(s: String, style: androidx.compose.ui.text.TextStyle) = measurer.measure(s, style, softWrap = false, maxLines = 1).size.width
                // (What a row holds besides them: the disc and its gaps, the arrow, the switch and its gaps.)
                val room = constraints.maxWidth - with(density) { (14 + 38 + 12 + 24 + 4 + 6 + 52 + 14).dp.roundToPx() }
                names.indices.any { i -> times[i]?.let { t -> wide(names[i], nameStyle) + with(density) { 8.dp.roundToPx() } + wide(t.first, timeStyle.tight(t.first, RowTight)) + (t.second?.let { wide(" $it", markStyle) } ?: 0) > room } ?: false }
            }
            LaunchedEffect(dayLight) { dayLight?.pass() }
            Column {
            Prayer.entries.forEachIndexed { i, p ->
                if (i > 0) RowDivider(66.dp)
                val x = a.alert(p)
                val on = a.enabled && x.enabled
                // (0.26 review: with every alert off, each prayer still says what it would do, dimmed, so its own setting
                // does not vanish behind six "Off"s; a prayer switched off says Off.)
                val facts = if (!x.enabled) listOf(stringResource(R.string.adhan_off))
                    else prayerFacts(p, x, vm.library, custom, ar) + listOfNotNull(daysLabel(x.days, f).takeIf { x.days != PrayerAlert.ALL_DAYS })
                PrayerRow(p, names[i], times[i], known, under, facts, on = on, live = a.enabled, dayLight = dayLight, sounding = light,
                    onOpen = { onOpenPrayer(p) }, onToggle = { v ->
                        if (v && !a.enabled) {
                            vm.enableOnly(p)
                            if (ready.canRequestNotifications && a.device.includes(AlertDevice.PHONE)) notifPermission()
                        } else vm.setPrayer(p) { it.copy(enabled = v) }
                    })
            }
            }
            }
        }

        // 0.26: what every prayer plays and how, set at once (the owner: "control the audio of all the Adhans at the same
        // time, or if you want, individual audio levels for each Adhan"); each prayer's page can then make it its own.
        // Where the prayers differ the row says so ("Mixed", "On for some prayers"), and a change here sets them all.
        // With the alerts off it looks off.
        OffWhen(!a.enabled) {
            // (0.27: without its footnote; the master volume says itself that every prayer follows it.)
            SettingsSection(stringResource(R.string.a026_every_prayer)) {
                SoundSettings(null, a, vm, custom, f, ar, onOpenSound = onOpenVoice)
            }
        }
        StopPreviewOnLeave(vm)

        SettingsSection("") {
            // What really happened at each alert.
            SettingsItem(Icons.Rounded.History, stringResource(R.string.history_title), null, onClick = onOpenHistory)
            SettingsDivider()
            // 0.26: named for what it holds now that the rise is each prayer's: which device, and silent mode.
            // (Which device, as a line under the name: beside it the name broke over two lines.)
            SettingsItem(Icons.Rounded.Tune, stringResource(R.string.a026_devices),
                stringResource(when (a.device) { AlertDevice.PHONE -> R.string.adhan_device_phone; AlertDevice.WATCH -> R.string.adhan_device_watch; AlertDevice.BOTH -> R.string.adhan_device_both }),
                onClick = { page = 1 })
        }
        // 0.15: "will it really sound tonight?" answered where the question arises: a real alert in a few seconds,
        // through the whole path, with the next prayer's own sound; what came of it is in the alert history.
        // (Not while the alerts are on the watch alone: the test would sound on the phone.) (0.27 review: the quiet
        // text button in the accent that a prayer's page and the alarm editor have, one style for every test.)
        if (a.enabled && a.device != AlertDevice.WATCH) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            com.noor.app.ui.components.NoorButton(stringResource(R.string.r026_test_in, f.number(AdhanViewModel.TEST_SECONDS)), { vm.testNext() },
                kind = com.noor.app.ui.components.ButtonKind.Plain, compact = true)
        }
    }
    } else if (shown == 2) {
        // (15 December 2026) The alarms' own settings (⋮ > Settings on the alarms' list).
        AlarmSettingsPage(contentPadding, a.alarmNoticeMinutes, f, onBack = { page = 0 }) { vm.setAlarmNotice(it) }
    } else NoorPage(stringResource(R.string.a026_devices), contentPadding, onBack = onLeave ?: { page = 0 }) {
        // (0.32) Reached from the Galaxy Watch page, the alerts may be off altogether: their one switch is here too, so
        // the page is never a choice of devices for alerts that will not sound. (On the Adhan tab it is the page before.)
        if (onLeave != null) SettingsSection("") {
            SettingsSwitch(Icons.Rounded.NotificationsActive, stringResource(R.string.adhan_master), null, a.enabled) { on ->
                vm.setEnabled(on)
                if (on && ready.canRequestNotifications && a.device.includes(AlertDevice.PHONE)) notifPermission()
            }
        }
        Column {
            SectionHeader(stringResource(R.string.adhan_device_title))
            // (0.35, the owner: icons where they say it plainly) A phone, a watch, and the two side by side; each named by
            // its word for TalkBack and in a tooltip as it is chosen.
            Segmented(
                listOf(AlertDevice.PHONE to stringResource(R.string.adhan_device_phone), AlertDevice.WATCH to stringResource(R.string.adhan_device_watch),
                    AlertDevice.BOTH to stringResource(R.string.adhan_device_both)),
                a.device, vm::setDevice,
                signs = listOf(com.noor.app.ui.components.Sign.Symbols(Icons.Rounded.Smartphone), com.noor.app.ui.components.Sign.Symbols(Icons.Rounded.Watch),
                    com.noor.app.ui.components.Sign.Symbols(Icons.Rounded.Smartphone, Icons.Rounded.Watch)),
            )
            // (0.30 text pass: "Phone" and "Both" say what they do; only the watch's independence needs a line.)
            if (a.device == AlertDevice.WATCH) SectionFooter(stringResource(R.string.adhan_device_watch_desc))
            // Each watch that will alert, and how many alerts it has set (or that it has not said yet).
            if (watch) watches.filter { watchIssue(it, false) {} == null }.forEach { w ->
                val r = w.report
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Rounded.Watch, null, tint = NoorTheme.colors.textMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (r?.notificationsAllowed == null) stringResource(R.string.adhan_watch_unknown, w.node.name)
                        else stringResource(R.string.adhan_watch_ready, w.node.name, f.number(r.alertsArmed ?: 0)),
                        style = FootnoteStyle, color = NoorTheme.colors.textSecondary)
                }
            }
        }

        // (25 December 2026) A choice that leaves both devices silent is said here, as it is made.
        if (onWatch.isNotEmpty()) FixCard(onWatch, null, f)

        // (0.26: the gradual rise left this page: it is each prayer's "Start softly", on the Adhan tab.)
        // (0.26 review: on, the footnote says what it does; "Plays like an alarm clock" under the switch said it again.
        // Off, the line said what happens instead; 0.30 text pass: the switch alone, the owner's "unnecessary text".)
        SettingsSection("") {
            SettingsSwitch(Icons.Rounded.DoNotDisturbOn, stringResource(R.string.adhan_dnd),
                null, !a.quietWhenSilent, onChange = vm::setPlayInSilentMode)
        }

        // (0.26 review: the Adhan library left this page: it is in Settings, under About, with the recordings' credits,
        // and every voice and sound of it is chosen in the sound picker. My sounds stays: its page, where a recording
        // is renamed, replaced or deleted, has no other way in; the picker lists and adds them.)
        SettingsSection("") {
            SettingsItem(Icons.Rounded.AudioFile, stringResource(R.string.adhan_my_sounds),
                null, onClick = onOpenMySounds, detail = if (custom.isEmpty()) null else f.number(custom.size))
        }
    }
    } }
}

/**
 * (26 December 2026) Where [FixCard] stands, in one piece with what is over or under it ([gap] is between them: a part of its
 * own on the page would leave a gap with nothing to fix too). What Android allows is read as the page opens, so the first time
 * after a start the card may come a moment after the page: it opens there and the page gives way, where it pushed everything
 * down at one stroke; and it closes so once the last thing is fixed. Known already, it stands there from the first frame.
 */
@Composable
private fun FixSlot(issues: List<Issue>, headline: String?, f: Formatter, gap: PaddingValues) {
    // (What it said, for as long as it is closing.)
    val last = remember { arrayOf(issues to headline) }
    if (issues.isNotEmpty()) last[0] = issues to headline
    val (said, head) = last[0]
    val moves = com.noor.app.ui.components.LocalAmbientMotion.current
    fun <T> calm() = androidx.compose.animation.core.tween<T>(com.noor.app.ui.components.NoorMotion.Standard, easing = com.noor.app.ui.components.NoorMotion.Ease)
    androidx.compose.animation.AnimatedVisibility(issues.isNotEmpty(),
        enter = if (moves) androidx.compose.animation.expandVertically(calm(), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(calm()) else androidx.compose.animation.EnterTransition.None,
        exit = if (moves) androidx.compose.animation.shrinkVertically(calm(), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(calm()) else androidx.compose.animation.ExitTransition.None) {
        Box(Modifier.padding(gap)) { if (said.isNotEmpty()) FixCard(said, head, f) }
    }
}

/**
 * What needs fixing, in one line with one button (0.25; until 0.24 a list of up to four paragraphs, each with its own
 * button, stood between the switch and everything else, on both pages). One thing: it is said, and Fix does it. Several:
 * how many ([headline] over it where the page has not said what is wrong), and Fix opens them in a sheet, the most
 * serious first, each with its own way out; a thing fixed leaves the list, and the line leaves with the last.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FixCard(issues: List<Issue>, headline: String?, f: Formatter) {
    val c = NoorTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    val one = issues.singleOrNull()
    val count = pluralStringResource(R.plurals.adhan_fix_count, issues.size, f.number(issues.size))
    val fix = stringResource(R.string.adhan_fix)
    val act: () -> Unit = { if (one != null) one.onAction?.invoke() else open = true }
    val said = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp)
    val fixStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
    @Composable fun Fix(m: Modifier) = Text(fix, style = fixStyle, color = c.onGold, maxLines = 1,
        modifier = m.clip(RoundedCornerShape(50)).background(c.goldFill).padding(horizontal = 18.dp, vertical = 8.dp))
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // (Journeys, 25 December 2026) Where the sentence's longest word has no room beside the button ("Sperrbildschir / m",
        // German, a 320 dp screen), the button stands under the sentence.
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val under = one != null && remember(one.text, fix, said, fixStyle, constraints.maxWidth, density) {
            val room = constraints.maxWidth - with(density) { (16 + 32 + 14 + 12 + 36 + 12).dp.roundToPx() } - measurer.measure(fix, fixStyle, softWrap = false, maxLines = 1).size.width
            room <= 0 || measurer.scaleForWords(one.text.breakable(), said, room) < 0.95f
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClickLabel = fix, onClick = withTick(act))
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(one?.icon ?: Icons.Rounded.WarningAmber, if (issues.any { it.blocking }) Tints.Red else Tints.Orange)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (one != null) WholeWords(one.text, said, c.textPrimary)
                else {
                    Text(headline ?: count, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.textPrimary)
                    if (headline != null) Text(count, style = FootnoteStyle, color = c.textSecondary)
                }
                if (under) Fix(Modifier.padding(top = 8.dp))
            }
            if (!under) { Spacer(Modifier.width(12.dp)); Fix(Modifier) }
        }
        }
    }
    // (The sheet, once open, stays until it is closed or nothing is left: also with one thing left of several.)
    if (open) NoorSheet({ open = false }, rememberModalBottomSheetState(skipPartiallyExpanded = true)) { Column(Modifier.verticalScroll(rememberScrollState())) { FixList(issues, count) } }
}

/** The things to fix, as the sheet lists them: each what is wrong in a sentence, and the one action that fixes it. */
@Composable
internal fun FixList(issues: List<Issue>, title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = NoorTheme.colors.textPrimary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 6.dp).semantics { heading() })
    Column(Modifier.padding(horizontal = 8.dp)) {
        issues.forEachIndexed { i, issue ->
            if (i > 0) SettingsDivider()
            WarningRow(issue.text, issue.action, issue.onAction, issue.icon, danger = issue.blocking)
        }
    }
    Spacer(Modifier.height(20.dp))
}

/**
 * What on this phone would stop or delay the prayers' alerts, or ([forAlarms]) the alarms. (The battery advice is not
 * here: it is not a fault.)
 */
@Composable
internal fun phoneIssues(ready: Readiness, a: AlertSettings, context: Context, forAlarms: Boolean, onRequestNotifications: () -> Unit): List<Issue> = buildList {
    // (What makes a sound: an alarm that rings, not one that only posts a notification; a prayer that plays one.)
    val audible = if (forAlarms) a.alarms.any { it.enabled && it.sound != AlarmSound.NOTIFICATION }
        else a.enabled && Prayer.entries.any { a.alert(it).enabled && a.alert(it).mode.playsAudio }
    if (!ready.notificationsAllowed) {
        add(Issue(stringResource(R.string.adhan_warn_notifications), stringResource(R.string.adhan_action_notifications), {
            if (ready.canRequestNotifications) onRequestNotifications() else context.open(appNotificationSettings(context))
        }, blocking = true))
    } else if (ready.adhanChannelBlocked && audible) {
        add(Issue(stringResource(R.string.adhan_warn_channel), stringResource(R.string.adhan_action_channel), {
            context.open(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, com.noor.alerts.AlertNotifications.CHANNEL_ADHAN))
        }, blocking = true))
    }
    if (!ready.fullScreenAllowed && Build.VERSION.SDK_INT >= 34 && audible) {
        add(Issue(stringResource(if (forAlarms) R.string.alarm_warn_fullscreen else R.string.adhan_warn_fullscreen), stringResource(R.string.adhan_action_allow), {
            context.open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName)))
        }))
    }
    if (!ready.exactAlarms && Build.VERSION.SDK_INT >= 31) {
        // (0.35 bug hunt) For an alarm that rings this stops it altogether, not only makes it late: Android does not let
        // Minhad start an alarm's sound from an alarm that is not exact. (The prayers have the backup Adhan.)
        val stops = forAlarms && audible
        add(Issue(stringResource(if (stops) R.string.alarm_warn_exact else R.string.adhan_warn_exact), stringResource(R.string.adhan_action_exact), {
            context.open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
        }, blocking = stops))
    }
    // (0.35) Only where Minhad cannot set the alarm volume itself (a phone whose volume is fixed) does zero silence it.
    if (audible && ready.alarmVolume <= 0f && !ready.ownVolume) {
        add(Issue(stringResource(if (forAlarms) R.string.alarm_warn_volume else R.string.adhan_warn_volume), stringResource(R.string.adhan_action_volume),
            { context.open(Intent(Settings.ACTION_SOUND_SETTINGS)) }, icon = Icons.AutoMirrored.Rounded.VolumeUp, blocking = true))
    }
}

/**
 * What would keep the alerts from sounding on the watch: each watch's own reason, or, where the phone stays quiet
 * ([alone]), that no watch will ring at all ([gap]); then the way out is this phone.
 */
@Composable
private fun watchIssues(watches: List<WatchAlertState>, gap: WatchGap?, alone: Boolean, onOpen: (String) -> Unit, onUsePhone: () -> Unit): List<Issue> {
    if (alone && watches.isEmpty() && gap != null) return listOf(watchGapIssue(gap, onUsePhone))
    val noneRings = alone && watches.all { it.report?.notificationsAllowed == false || it.report?.silentByItsOwnSettings() == true }
    return watches.mapNotNull { w -> watchIssue(w, noneRings) { onOpen(w.node.id) } }
}

/** What on a watch would stop its alerts; null when it is ready, or has not said yet. [noneRings]: no other device does. */
@Composable
private fun watchIssue(w: WatchAlertState, noneRings: Boolean, onOpen: () -> Unit): Issue? {
    val r = w.report
    return when {
        r?.notificationsAllowed == false -> Issue(stringResource(R.string.adhan_warn_watch_notifications, w.node.name), stringResource(R.string.adhan_action_open_watch), onOpen, blocking = true)
        r?.silentByItsOwnSettings() == true -> Issue(stringResource(R.string.adhan_warn_watch_own, w.node.name), stringResource(R.string.adhan_action_open_watch), onOpen, blocking = noneRings)
        r?.notificationsAllowed != null && r.exactAlarms == false -> Issue(stringResource(R.string.adhan_warn_watch_exact, w.node.name), stringResource(R.string.adhan_action_open_watch), onOpen)
        else -> null
    }
}

/**
 * A volume as one line (0.25): the sign, the slider, the figure. [value] is where it stands; [key] what, when it
 * changes, sets the slider back to [value]. [onSet] gets the percent when the finger lets go.
 */
@Composable
internal fun VolumeRow(value: Float, key: Any?, label: String, f: Formatter, onSet: (Int) -> Unit) {
    val c = NoorTheme.colors
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var vol by remember(key) { mutableFloatStateOf(value) }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Icons.AutoMirrored.Rounded.VolumeUp)
        Spacer(Modifier.width(12.dp))
        NoorSlider(vol, { v -> if ((v / 10).toInt() != (vol / 10).toInt()) haptics.feel(Feel.TICK); vol = v },
            5f..100f, label, Modifier.weight(1f), onValueChangeFinished = { onSet(vol.toInt()) })
        Spacer(Modifier.width(10.dp))
        // (0.21: on one line; with large text "80%" broke into "80" over "%".)
        Text(f.number(vol.toInt()) + if (f.arabic) "٪" else "%", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary,
            modifier = Modifier.widthIn(min = 46.dp), textAlign = TextAlign.End, maxLines = 1, softWrap = false)
    }
}

/** A hairline between rows, from [start] (where the rows' words begin) to the end. */
@Composable
internal fun RowDivider(start: androidx.compose.ui.unit.Dp) =
    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = start), thickness = 0.5.dp, color = NoorTheme.colors.separator)

/**
 * One prayer on the Adhan tab (0.26): the home screen's sign for it, a small window onto its own sky (the owner: "use
 * the icons you used on the home screen"; 0.25 had drawn coloured tiles); its name, and under it what it will do in a word or two ("Adhan · Makkah", "Birds", "Notification", "Off"), and its days when not every
 * day; today's time, as the home screen writes it; and its switch. Touching the row (all but the switch) opens the prayer; a chevron says so. Off, the sky is dim and
 * the words grey, so the prayers that will sound stand out.
 */
@Composable
private fun PrayerRow(p: Prayer, name: String, time: Pair<String, String?>?, timeKnown: Boolean, timeUnder: Boolean, facts: List<String>, on: Boolean, live: Boolean, dayLight: com.noor.app.ui.components.alive.DayLight?, sounding: SoundingLight, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    val c = NoorTheme.colors
    val ink = if (on) c.textPrimary else c.textSecondary
    val (nameStyle, timeStyle, markStyle) = rowStyles()
    val roomy = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 64.dp).clickable(role = Role.Button, onClick = withTick(onOpen)).padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.noor.app.ui.today.SkyDisc(p, 38.dp, Modifier.soundingRing(sounding, p, c.gold), passed = !on, light = dayLight, soft = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // (The name and the time on one line, the time at its end; what it will do under them, with the whole
                // width: with the time beside it, "Adhan · Makkah" broke over two lines on some rows and not others.)
                NameAndTime(timeUnder) {
                    WholeWords(name, nameStyle, ink, asOneLine = true)
                    // (The time as the home screen writes it: light figures, the AM or PM small beside them.)
                    if (time != null) Box(if (timeKnown) Modifier else Modifier.alpha(0f).clearAndSetSemantics { }) { ClockText(time, timeStyle, ink, tight = RowTight, markerStyle = markStyle) }
                }
                FactsLine(facts, FootnoteStyle, if (on) c.textSecondary else c.textMuted)
            }
            // (Second review of 0.25: something must say that the row opens a page. With large text the name needs its room.)
            // (0.26 review: kept with large text too, a little narrower, so every row says it opens.)
            androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = if (roomy) 4.dp else 2.dp).size(if (roomy) 20.dp else 18.dp))
        }
        Box(Modifier.padding(start = 6.dp, end = 14.dp)) { NamedSwitch(name, on, onToggle) }
    }
}

/** The alert the head card's line names: whose, on which day, and when. */
private class Coming(val prayer: Prayer, val date: java.time.LocalDate, val at: java.time.Instant, val zone: java.time.ZoneId)

/**
 * (25 December 2026) The alert that will probably be next, while the planner has not said: the first of the prayers that alert
 * by the times alone. Only for the room of the line, which is not shown until the planner has said it.
 */
private fun likelyNext(rings: Rings, a: AlertSettings): Coming? =
    rings.upcoming.filterKeys { a.alert(it).enabled }.minByOrNull { it.value }?.let { (p, at) -> Coming(p, at.atZone(rings.zone).toLocalDate(), at, rings.zone) }

/** How much closer together the digits of a row's time stand. */
private val RowTight = (-0.2).sp

/** How a prayer's row writes its name, its time, and the time's AM or PM. */
@Composable
private fun rowStyles(): Triple<androidx.compose.ui.text.TextStyle, androidx.compose.ui.text.TextStyle, androidx.compose.ui.text.TextStyle> {
    // (With large text the time grows by a tenth at most, and the chevron gives its place to the name: "Maghrib 5:32 PM"
    // still on one line on a 360 dp phone at 1.3.)
    val grow = com.noor.app.ui.components.limitedGrowth(1.1f)
    return Triple(
        MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
        MaterialTheme.typography.titleLarge.merge(com.noor.app.ui.theme.Tabular).copy(fontSize = 19.sp * grow, fontWeight = FontWeight.Light),
        MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp * grow, letterSpacing = 0.sp),
    )
}

/**
 * (Journeys, 25 December 2026) A prayer's name and its time on one line, the time at its end; or, where there is no room
 * for both, the time [under] the name. In a row the name took what it needed first, and the time lost its "M".
 */
@Composable
private fun NameAndTime(under: Boolean, content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth()) { parts, cs ->
    val both = parts.map { it.measure(cs.copy(minWidth = 0, minHeight = 0)) }
    val name = both.first(); val time = both.getOrNull(1); val w = cs.maxWidth
    if (time == null || !under && name.width + 8.dp.roundToPx() + time.width <= w) {
        val h = both.maxOf { it.height }
        layout(w, h) { name.placeRelative(0, (h - name.height) / 2); time?.placeRelative(w - time.width, (h - time.height) / 2) }
    } else layout(w, name.height + time.height) { name.placeRelative(0, 0); time.placeRelative(0, name.height) }
}

internal fun modeLabel(m: AlertMode) = when (m) {
    AlertMode.ADHAN -> R.string.adhan_mode_adhan
    AlertMode.ADHAN_SHORT -> R.string.adhan_mode_short
    AlertMode.SOUND -> R.string.adhan_mode_sound
    AlertMode.CUSTOM -> R.string.adhan_mode_custom
    AlertMode.NOTIFICATION -> R.string.adhan_mode_notification
    AlertMode.SILENT -> R.string.adhan_mode_silent
}

internal fun appNotificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

internal fun Context.open(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        // Some devices lack a specific settings page; fall back to the app's own settings page.
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/**
 * (0.27 review) The day of the next alert when it is not today, as the Adhan tab's card says it: "tomorrow", or the
 * weekday further on (a prayer on chosen days only); null for today.
 */
@Composable
internal fun heroDay(date: java.time.LocalDate, today: java.time.LocalDate, f: Formatter): String? = when {
    !date.isAfter(today) -> null
    date == today.plusDays(1) -> stringResource(R.string.r027_tomorrow_word)
    else -> f.weekday(date)
}
