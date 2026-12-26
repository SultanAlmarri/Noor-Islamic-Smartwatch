package com.noor.app.ui.adhan

import androidx.compose.foundation.background
import com.noor.app.ui.components.uiWords
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import com.noor.prayer.alerts.PrayerAlert
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.alerts.CustomSound
import com.noor.alerts.SoundEntry
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.settings.ChoiceDialog
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTile
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertSettings
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/** A preview never plays on after its page is left or the app goes to the background. */
@Composable
internal fun StopPreviewOnLeave(vm: AdhanViewModel) {
    LifecycleStartEffect(vm) { onStopOrDispose { vm.stopPreview() } }
}

/**
 * (0.26 review) When a change for every prayer has overwritten prayers that differed, one calm line says so, "Set for
 * every prayer", with Undo, which gives each prayer back what it had. Shown once for each such change, for ten seconds.
 * (26 December 2026) A sound leaves the prayers that are silent as they are: then the line names those that have it ("Dhuhr ·
 * Asr · Maghrib · Isha"). It said "Set for every prayer" with Fajr silent.
 */
@Composable
internal fun EveryPrayerUndo(vm: AdhanViewModel, host: SnackbarHostState, name: (Prayer) -> String) {
    val offer by vm.undo.collectAsStateWithLifecycle()
    val text = stringResource(R.string.r026_set_for_all)
    val action = stringResource(R.string.r026_undo)
    LaunchedEffect(offer) {
        val u = offer ?: return@LaunchedEffect
        when (host.showSnackbar(u.some?.joinToString(" · ") { name(it) } ?: text, action, duration = androidx.compose.material3.SnackbarDuration.Long)) {
            androidx.compose.material3.SnackbarResult.ActionPerformed -> vm.undoEveryPrayer(u)
            androidx.compose.material3.SnackbarResult.Dismissed -> vm.consumeUndo(u)
        }
    }
}

/**
 * Everything about one prayer's alert, on one calm page (0.26; the owner, 27 November 2026: "I should be able to
 * control well, if I want it to vibrate, if I want it to start gradually ... the specific volume for each prayer time
 * Adhan, what days it works, what days it doesn't"). Top to bottom: the prayer as the home screen draws it, with its
 * switch and today's time; what it plays (one row, opening the sound picker), its volume (heard as it is set), Start
 * softly, Vibrate and Stop after; its days; and a real test. Until 0.25 the page opened on a list of six "types".
 */
@Composable
fun PrayerAlertScreen(
    contentPadding: PaddingValues, prayer: Prayer, onBack: () -> Unit, onOpenMySounds: () -> Unit, vm: AdhanViewModel = viewModel(),
    onOpenLibrary: () -> Unit = {},
    /** The sound picker for this prayer (the route of the voices page, which 0.26 made the picker of everything it can play). */
    onOpenVoice: () -> Unit = {},
) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val alerts = s.alerts
    val a = alerts.alert(prayer)
    val custom by vm.custom.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val rings = vm.ringsNow(s)
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = Formatter(ar, s.numerals, s.timeFormat, uiw)
    val snackbar = remember { SnackbarHostState() }
    var stopDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    StopPreviewOnLeave(vm)
    val ready by vm.readiness.collectAsStateWithLifecycle()
    val notifPermission = com.noor.app.ui.components.rememberNotificationRequest { vm.refresh() }

    NoorPage(f.prayerName(prayer), contentPadding, onBack = onBack,
        floating = { NoorSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(contentPadding)) }) {
        // All alerts are off: said here, with the switch for it here (0.14: the page sent one to the Adhan tab to find
        // it, which from the home screen's rows is a long way round).
        if (!alerts.enabled) SettingsSection("") {
            WarningRow(stringResource(R.string.adhan_master_off_here), stringResource(R.string.adhan_turn_on), {
                vm.setEnabled(true)
                if (ready.canRequestNotifications && alerts.device.includes(AlertDevice.PHONE)) notifPermission()
            })
        }
        // (0.15: the switch says what will happen: off while all alerts are off. Turned on then, it turns the alerts on
        // for this prayer alone, as on the Adhan tab.)
        val on = alerts.enabled && a.enabled
        PrayerHead(prayer, stringResource(R.string.adhan_alert_for, f.prayerName(prayer)),
            // (Polish hunt, 15 Dec 2026) The prayer's next time: "Tomorrow at" once today's has passed (it said "Today at
            // 5:34 AM" in the evening, when the next Fajr was tomorrow's, as the Adhan tab's own line said).
            // (25 December 2026: until it is worked out the line is empty, its place held.)
            if (rings.of == null) NBSP.toString() else (rings.upcoming[prayer] ?: rings.today[prayer])?.let { at ->
                val tomorrow = at.atZone(rings.zone).toLocalDate() != java.time.LocalDate.now(rings.zone)
                stringResource(if (tomorrow) R.string.alarm_rings_tomorrow else R.string.a026_today_at, f.timeAt(at, rings.zone).together())
            }, on) { v ->
            if (v && !alerts.enabled) {
                vm.enableOnly(prayer)
                if (ready.canRequestNotifications && alerts.device.includes(AlertDevice.PHONE)) notifPermission()
            } else vm.setPrayer(prayer) { it.copy(enabled = v) }
        }

        // 0.25: everything under the switch is there whether it is on or off, so the page keeps its shape; while it is
        // off (this prayer's alert, or all alerts) it is shown at 38% and takes no touch.
        OffWhen(!on) { Column(verticalArrangement = Arrangement.spacedBy(com.noor.app.ui.components.Page.GroupGap)) {
            SettingsSection("") {
                SoundSettings(prayer, alerts, vm, custom, f, ar, onOpenSound = onOpenVoice, stopAfter = stopLabel(a.maxSeconds, f) to { stopDialog = true })
            }
            // (0.17: alarms before and after a prayer are on the Adhan tab, under Alarms.) (0.26 review: the days as the
            // alarm editor chooses them, one selector in the whole app.)
            SettingsSection("") {
                WeekDays(a.days, f) { d -> if (d != 0) vm.setDays(prayer, d) }
            }
            // (0.26 review: a page's own test is a quiet text button in the accent, worded as everywhere else.)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                NoorButton(stringResource(R.string.r026_test_in, f.number(AdhanViewModel.TEST_SECONDS)), { vm.test(prayer) }, kind = ButtonKind.Plain, compact = true)
            }
        } }
    }

    if (stopDialog) StopAfterSheet(a.maxSeconds, f, onSet = { sec -> vm.setPrayer(prayer) { it.copy(maxSeconds = sec) } }, onDismiss = { stopDialog = false })
}

/** The lengths "Stop after" offers at a touch (0: to the end). */
internal val STOP_PRESETS = listOf(0, 30, 60, 120, 180)

/** What is left of a drag when a wheel is at its end goes no further: the sheet under the wheel stays where it is. */
private val WheelsKeepTheirDrag = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/**
 * "Stop after" (0.27; the owner: "there should be a way to control it ... manually putting how long you want it. But
 * of course presets should be there as well"): the presets, each a touch, and Custom, which opens two wheels, minutes
 * and seconds (up to ten minutes), set with Done. A length set by hand shows as Custom's value, and in the row.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun StopAfterSheet(seconds: Int, f: Formatter, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = NoorTheme.colors
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val own = seconds !in STOP_PRESETS
    var custom by rememberSaveable { mutableStateOf(own) }
    var mins by rememberSaveable { mutableStateOf(if (own) seconds / 60 else 1) }
    var secs by rememberSaveable { mutableStateOf(if (own) seconds % 60 else 30) }
    fun close() { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    // (Every word read here, in the page's language, before the sheet's own window is made.)
    val title = stringResource(R.string.adhan_stop_after)
    val presets = STOP_PRESETS.map { it to stopLabel(it, f) }
    val customWord = stringResource(R.string.a027_custom)
    val ownLabel = stopLabel(seconds, f)
    val minHead = stringResource(R.string.alarm_minutes_head)
    val minUnit = stringResource(R.string.alarm_unit_minutes)
    val secHead = stringResource(R.string.a027_seconds_head)
    val secUnit = stringResource(R.string.a027_unit_seconds)
    val done = stringResource(R.string.a027_done)
    com.noor.app.ui.components.NoorSheet(onDismiss, sheet) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 10.dp).semantics { heading() })
        // (25 December 2026) The lengths scroll where the screen is too low for them and the wheels (at 320 × 568 dp Done was
        // squeezed to 35 dp); the wheels, opened under the last of them, come into sight with Done.
        val scroll = rememberScrollState()
        LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collect { if (custom && it != Int.MAX_VALUE) scroll.scrollTo(it) } }
        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 12.dp)) {
            @Composable
            fun option(label: String, value: String?, on: Boolean, onClick: () -> Unit) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
                        .then(if (on) Modifier.background(c.gold.copy(alpha = if (c.isDark) 0.12f else 0.10f)) else Modifier)
                        .clickable(role = Role.RadioButton) { haptics.feel(Feel.TICK); onClick() }
                        .semantics { selected = on }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = if (on) c.goldText else c.textPrimary, modifier = Modifier.weight(1f))
                    if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, maxLines = 1)
                    Box(Modifier.padding(start = 8.dp).size(24.dp), contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Rounded.Check, null, tint = c.gold, modifier = Modifier.size(20.dp))
                    }
                }
            }
            presets.forEach { (p, label) -> option(label, null, !custom && seconds == p) { custom = false; onSet(p); close() } }
            option(customWord, if (own && !custom) ownLabel else null, custom) { custom = true }
            AnimatedVisibility(custom) {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp).nestedScroll(WheelsKeepTheirDrag), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.noor.app.ui.components.Wheel((0..PrayerAlert.MAX_STOP_SECONDS / 60).map { f.number(it) }, mins, { mins = it }, minHead,
                            Modifier.weight(1f), size = 26f, unit = minUnit, visible = 3, rowHeight = 46.dp, numberShare = 0.55f)
                        com.noor.app.ui.components.Wheel((0..59).map { f.number(it) }, secs, { secs = it }, secHead,
                            Modifier.weight(1f), loop = true, size = 26f, unit = secUnit, visible = 3, rowHeight = 46.dp, numberShare = 0.55f)
                    }
                    val total = (mins * 60 + secs).coerceAtMost(PrayerAlert.MAX_STOP_SECONDS)
                    NoorButton(done, { onSet(total); close() }, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), enabled = total > 0)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The prayer at the head of its page (0.26): its sky as on the home screen, "Alert at Fajr" and today's time, and the
 * switch; the whole card is the switch.
 */
@Composable
private fun PrayerHead(p: Prayer, title: String, sub: String?, on: Boolean, onToggle: (Boolean) -> Unit) {
    val c = NoorTheme.colors
    val choice = com.noor.app.ui.components.rememberChoice(on, p, onToggle)
    GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).toggleable(choice.shown, role = Role.Switch, onValueChange = com.noor.app.ui.components.withTick(choice::take))
                .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.noor.app.ui.today.SkyDisc(p, 46.dp, passed = !on)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), color = c.textPrimary)
                if (sub != null) Text(com.noor.prayer.text.Joined.of(sub), style = FootnoteStyle, color = c.textSecondary)
            }
            Spacer(Modifier.width(12.dp))
            NoorSwitch(choice.shown, null)
        }
    }
}

/**
 * What plays and how (0.26), for one prayer ([target]) or for every prayer at once (null), the same rows in both places
 * so that one is learnt from the other: the sound (opening the picker), the volume, Start softly, Vibrate, and for a
 * prayer Stop after ([stopAfter]: its label and what opens its choice). For every prayer, where they differ the row
 * says so ("Mixed", "On for some prayers"), and a change sets them all. A prayer that plays nothing (a notification)
 * has no volume, rise or vibration of its own (its notification follows the phone's), so those rows are not shown.
 */
@Composable
internal fun SoundSettings(
    target: Prayer?, a: AlertSettings, vm: AdhanViewModel, custom: List<CustomSound>, f: Formatter, ar: Boolean,
    onOpenSound: () -> Unit, stopAfter: Pair<String, () -> Unit>? = null,
) {
    val lib = vm.library
    val plays = if (target != null) playsOf(target, a.alert(target), lib, custom) else heardPlays(a, lib, custom)
    val (icon, tint) = playsSign(plays)
    SettingsItem(icon, stringResource(R.string.adhan_sound_section), null, onClick = onOpenSound, tint = tint,
        detail = (if (target != null) prayerFacts(target, a.alert(target), lib, custom, ar) else plays?.let { playsFacts(it, lib, custom, ar) })?.joinToString(" · ") ?: stringResource(R.string.voice_mixed))
    // (For every prayer: the prayers that will sound; when none is on, those that would. 0.26 review: where they differ
    // each control shows it as its own third state, a slider without a thumb, a switch with its thumb in the middle;
    // what was shown "Mixed" and is then set for all can be undone, from the line that says so.)
    val counted = a.shown(target)
    if (counted.isEmpty()) return
    val some = stringResource(R.string.a026_some_prayers)

    SettingsDivider()
    val volumes = counted.map { a.alert(it).volumePercent }
    // (0.27, the owner: "it should say that. Like say master volume, like every Salat will follow this.")
    VolumeLine(volumes.average().toFloat(), a.sharedVolume(target) == null, volumes,
        stringResource(if (target == null) R.string.a027_master_volume else R.string.adhan_volume), f,
        note = null) { vm.setVolume(target, it) }

    SettingsDivider()
    val soft = a.sharedSoftStart(target)
    TriSwitchRow(Icons.AutoMirrored.Rounded.TrendingUp, stringResource(R.string.a026_start_softly),
        when (soft) {
            Shared.MIXED -> some
            // (0.27 review: nothing under it when it is off: "Full volume from the start" said what the switch says.
            // 0.30 text pass: nor when it is on: "Rises to full volume over 30 seconds" said it again.)
            Shared.ON, Shared.OFF -> null
        }, soft, tint = Tints.Purple) { vm.setSoftStart(target, it) }

    SettingsDivider()
    val vibrate = a.sharedVibrate(target)
    TriSwitchRow(Icons.Rounded.Vibration, stringResource(R.string.adhan_vibrate), if (vibrate == Shared.MIXED) some else null, vibrate,
        tint = Tints.Indigo) { vm.setVibrate(target, it) }

    if (stopAfter != null) {
        SettingsDivider()
        SettingsItem(Icons.Rounded.Timer, stringResource(R.string.adhan_stop_after), null, onClick = stopAfter.second, detail = stopAfter.first)
    }
}

/** The sign of what plays: the mosque for the Adhan (and for prayers that differ), a bell for a sound or a notice. */
internal fun playsSign(p: Plays?): Pair<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color> = when (p) {
    null, is Plays.Adhan -> Icons.Rounded.Mosque to Tints.Gold
    is Plays.Effect -> Icons.Rounded.NotificationsActive to Tints.Orange
    is Plays.Own -> Icons.Rounded.AudioFile to Tints.Purple
    Plays.Notification -> Icons.Rounded.NotificationsNone to Tints.Red
    Plays.Silent -> Icons.Rounded.NotificationsOff to Tints.Gray
    Plays.PhoneAlarm, Plays.Ringtone -> Icons.Rounded.NotificationsActive to Tints.Orange
}

/**
 * A volume as one line (0.26): the sign, the slider, the figure, or "Mixed" while the prayers it sets differ (moving
 * it sets them all). When the finger lets go, [onSet] gets the percent (and the view model plays a few seconds of the
 * sound at it, so the level is heard as it is chosen).
 */
@Composable
internal fun VolumeLine(value: Float, mixed: Boolean, key: Any?, label: String, f: Formatter, note: String? = null, onSet: (Int) -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    // (25 December 2026) A volume that could not be saved does not stay on the slider: it goes back to the one that stands.
    val refused by com.noor.app.data.NotSaved.times.collectAsStateWithLifecycle()
    var vol by remember(key, refused) { mutableFloatStateOf(value) }
    var moved by remember(key, refused) { mutableStateOf(false) }
    // (0.26: named, with its figure, over a slider as wide as the row; 0.25's slider stood alone between a sign and a
    // figure, and the owner did not see what it set: "the master volume doesn't really make sense".)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp)) { IconTile(Icons.AutoMirrored.Rounded.VolumeUp, Tints.Pink) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    if (note != null) Text(note, style = FootnoteStyle, color = c.textSecondary)
                }
                Text(if (mixed && !moved) stringResource(R.string.voice_mixed) else f.number(vol.toInt()) + if (f.arabic) "٪" else "%",
                    style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
            }
            NoorSlider(vol, { v ->
                if ((v / 10).toInt() != (vol / 10).toInt()) haptics.feel(Feel.TICK)
                vol = v; moved = true
            }, 5f..100f, label, Modifier.fillMaxWidth(), onValueChangeFinished = { onSet(vol.toInt()) }, mixed = mixed && !moved)
        }
    }
}

/** "Play to the end", "30 seconds", "2 min", "1 min 30 s" (0.27: any length set by hand). */
@Composable
internal fun stopLabel(seconds: Int, f: Formatter): String = when {
    seconds == 0 -> stringResource(R.string.adhan_stop_full)
    seconds < 60 -> stringResource(R.string.adhan_stop_seconds, f.number(seconds))
    seconds % 60 == 0 -> stringResource(R.string.adhan_stop_minutes, f.number(seconds / 60))
    else -> stringResource(R.string.a027_stop_min_sec, f.number(seconds / 60), f.number(seconds % 60))
}

@Composable
internal fun adhanDetail(e: SoundEntry, short: Boolean, f: Formatter, ar: Boolean): String {
    val len = if (short) e.shortSeconds ?: 0.0 else e.seconds
    val parts = listOfNotNull(soundPlace(e, ar)?.let(f::digits), f.duration(len), if (!e.hasFullRecording) stringResource(R.string.adhan_opening_only) else null)
    return parts.joinToString(" · ")
}

/** "15 min", or "Off". */
@Composable
internal fun minutesLabel(m: Int, f: Formatter): String = if (m <= 0) stringResource(R.string.adhan_off) else stringResource(R.string.minutes_short, f.number(m))
