package com.noor.app.ui.adhan

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.noor.app.ui.components.uiWords
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.alerts.CustomSound
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.Wheel
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.NoorSwitch
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PrayerAlert
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/**
 * One alarm, new ([id] 0) or as set, laid out as Samsung's Clock sets an alarm (0.26; the owner, who uses a Galaxy
 * phone every day: "it should look very similar to the Samsung clock app ... Even when you set an alarm, it should look
 * like it"). Top to bottom: a large card with when it rings next, very large, and under it the wheels that read as the
 * sentence it makes, "0 h  25 min  before  Fajr" (where Samsung's card holds the hour and the minute); the days as seven
 * round letters under a line that says them; the alarm's name; Sound, Vibration and Snooze as Samsung's rows, each
 * switch at its end; then, quietly, Try it in 5 seconds and Delete. Cancel and Save are the two words at the foot of the
 * page, as in Samsung's editor (0.25 had put them in the bar at the top, as on an iPhone). Nothing is kept until Save;
 * Android's Back is Cancel.
 */
@Composable
fun AlarmScreen(contentPadding: PaddingValues, id: Int, onBack: () -> Unit, vm: AdhanViewModel = viewModel()) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val custom by vm.custom.collectAsStateWithLifecycle()
    val rings = vm.ringsNow(s)
    val message by vm.message.collectAsStateWithLifecycle()
    val ready by vm.readiness.collectAsStateWithLifecycle()
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = Formatter(ar, s.numerals, s.timeFormat, uiw)
    val c = NoorTheme.colors
    val saved = s.alerts.alarms.firstOrNull { it.id == id }
    val isNew = saved == null
    // (The draft as text, so it survives the screen being recreated; a new one carries the last id until it is saved.)
    // (10 December 2026) A suggestion from the empty Alarms tab opens the editor filled in (a negative [id], AlarmPresets).
    var draftText by rememberSaveable { mutableStateOf((saved ?: AlarmPresets.of(id) ?: PrayerAlarm(PrayerAlarm.MAX, Prayer.FAJR, 15, after = false)).encode()) }
    /** (26 December 2026) As it was when the page was opened (held here: its Sound and Snooze pages stand in the place of the rest). */
    val opened = rememberSaveable { draftText }
    val draft = PrayerAlarm.decode(draftText) ?: return
    fun set(change: (PrayerAlarm) -> PrayerAlarm) { draftText = change(draft).normalized().encode() }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    var soundDialog by rememberSaveable { mutableStateOf(false) }
    var snoozeDialog by rememberSaveable { mutableStateOf(false) }
    // (Snooze's switch turned off and on again gives back the interval it had; 15 December 2026: Samsung's 5 minutes
    // when it had none.)
    var lastSnooze by rememberSaveable { mutableStateOf(draft.snoozeMinutes.takeIf { it > 0 } ?: PrayerAlarm.DEFAULT_SNOOZE) }
    val leave = rememberUpdatedState(onBack)
    // (0.35 bug hunt) An alarm that rings (not a notification only) needs "Alarms & reminders" on Android 12 and later:
    // without it Android does not let Minhad start the alarm's sound, and the alarm did not ring. Asked for on Save, as
    // the notifications are: a word on why, then Android's own page for it (never a way around it).
    val needsExact = rememberUpdatedState(android.os.Build.VERSION.SDK_INT >= 31 && !ready.exactAlarms && draft.sound != AlarmSound.NOTIFICATION)
    var askExact by rememberSaveable { mutableStateOf(false) }
    val exactPage = com.noor.app.ui.components.rememberSingleLauncher(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { vm.refresh(); leave.value() }
    val notifPermission = com.noor.app.ui.components.rememberNotificationRequest { vm.refresh(); if (needsExact.value) askExact = true else leave.value() }
    // (Hours and minutes as the wheels show them: 0 h 0 min is allowed on the wheels, not saved.)
    var hours by rememberSaveable { mutableStateOf(draft.minutes / 60) }
    var mins by rememberSaveable { mutableStateOf(draft.minutes % 60) }
    // (0.27: up to 24 hours; at 24 the minutes are 0.)
    val total = if (hours >= 24) PrayerAlarm.MAX_MINUTES else hours * 60 + mins
    fun minutesOf(h: Int, m: Int) { val t = if (h >= 24) PrayerAlarm.MAX_MINUTES else h * 60 + m; if (t > 0) set { it.copy(minutes = t) } }
    // (0.33 bug hunt) Once: a new alarm has no number until it is saved, so a second tap before the page had gone saved
    // the draft as a second alarm, and both rang.
    val saved1 = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val save = {
        if (saved1.compareAndSet(false, true)) {
            vm.saveAlarm(draft.copy(id = if (isNew) 0 else id, enabled = true))
            // (An alarm can only ring with notifications allowed: asked here, where it is wanted; 0.35, and on time, with
            // exact alarms allowed.)
            if (ready.canRequestNotifications) notifPermission() else if (needsExact.value) askExact = true else onBack()
        }
    }

    // (Polish hunt, 16 December 2026) The page's place, held here above its Sound and Snooze pages: it was the page's
    // own, so it went with the page while one of them was open, and Back came to the top of the page, not to the row
    // the user had opened.
    val pageScroll = androidx.compose.foundation.rememberScrollState()

    // 0.18: the sound is a page of its own (the phone's sounds, Noor's sounds full or short, the Adhan, the user's own).
    androidx.activity.compose.BackHandler(enabled = soundDialog) { vm.stopPreview(); soundDialog = false }
    if (soundDialog) { AlarmSoundPage(contentPadding, draft, custom, vm, ar, f, onBack = { vm.stopPreview(); soundDialog = false },
        onPick = { x -> set { x } },
        // (Applied to the draft as it is when the file has been added, not as it was when the picker opened.)
        onAdded = { cid -> PrayerAlarm.decode(draftText)?.let { draftText = it.copy(sound = AlarmSound.CUSTOM, customId = cid, short = false).encode() } }); return }

    // (15 December 2026) Snooze is a page of its own, as Samsung's: its switch, the Interval and the Repeat.
    androidx.activity.compose.BackHandler(enabled = snoozeDialog) { snoozeDialog = false }
    if (snoozeDialog) { AlarmSnoozePage(contentPadding, draft, lastSnooze, f, onBack = { snoozeDialog = false },
        onChange = { x -> if (x.snoozeMinutes > 0) lastSnooze = x.snoozeMinutes; set { x } }); return }

    // (26 December 2026) Back with something changed asks, once: until then it dropped the changes without a word. (Nothing changed: it goes
    // back at once. Cancel says itself what it does.)
    var askLeave by rememberSaveable { mutableStateOf(false) }
    val changed = draftText != opened && draft.normalized() != PrayerAlarm.decode(opened)?.normalized() || total != draft.minutes
    androidx.activity.compose.BackHandler(enabled = changed) { askLeave = true }

    // The foot of the page holds Cancel and Save (over the navigation bar, or over the tab bar where the page has one):
    // the page's own end is lifted clear of them, so its last row can always be scrolled out from under them.
    val footBottom = (contentPadding.calculateBottomPadding() - com.noor.app.TabBarClear).coerceAtLeast(0.dp)
    val page = PaddingValues(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + FootBarHeight + 12.dp)
    // (The slim bar with the page's name and nothing to touch in it: the ways out are at the foot.)
    NoorPage(stringResource(if (isNew) R.string.alarm_new else R.string.alarm_edit), page, spacing = 14.dp, barStart = { }, scroll = pageScroll,
        floating = {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                NoorSnackbarHost(snackbar, Modifier.align(Alignment.CenterHorizontally))
                FootBar(footBottom) {
                    FootAction(stringResource(R.string.alarm_cancel), onBack, Modifier.weight(1f))
                    FootAction(stringResource(R.string.alarm_save), com.noor.app.ui.components.withFeel(Feel.CONFIRM, save), Modifier.weight(1f), strong = true, enabled = total > 0)
                }
            }
        }) {
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 30.dp, highlighted = true) {
            // When it rings, very large, where Samsung's card shows the time being set: the answer to every turn
            // of the wheels below, at once. (Worked out off the main thread, so the wheels turn smoothly; the
            // answer before stays until the new one, the time and its line together: the line is that ring's own, never
            // the wheels' ahead of it.)
            // (25 December 2026: until the first answer nothing is said, "Does not ring" least of all.)
            val answer by androidx.compose.runtime.produceState(remember { vm.nextRingIfReady(draft)?.let { listOf(it) } }, draftText, rings) { value = listOfNotNull(vm.nextRing(draft)) }
            val next = answer?.firstOrNull()
            val said = next ?: if (answer == null) likelyRing(draft, rings) else null
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 22.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val big = MaterialTheme.typography.displayLarge.merge(com.noor.app.ui.theme.Tabular)
                    .copy(fontSize = 58.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light)
                next?.let { ClockText(f.clockAt(it.at, rings.zone), big, c.textPrimary, Modifier.testTag("alarm_time"), tight = (-1).sp) } ?: Text(if (answer == null) NBSP.toString() else "–", style = big, color = c.textPrimary)
                FactsLine(if (total == 0) listOf(stringResource(R.string.alarm_at_least)) else said?.let { listOf(ringDay(it, rings.zone, f), alarmRelation(it.alarm, f)) } ?: listOf(stringResource(R.string.alarm_none_week)),
                    MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp), if (total == 0) c.danger else c.textSecondary,
                    Modifier.fillMaxWidth().padding(top = 2.dp, start = 8.dp, end = 8.dp).testTag("alarm_line").then(if (answer == null && total != 0) Unsaid else Modifier), center = true)
                Spacer(Modifier.height(12.dp))
                AlarmWheels(draft, hours, mins, f,
                    onHours = { h -> hours = h; minutesOf(h, mins) }, onMinutes = { m -> mins = m; minutesOf(hours, m) },
                    onAfter = { after -> set { it.copy(after = after) } }, onPrayer = { p -> set { it.copy(prayer = p) } })
            }
        }

        // The days, as Samsung's: a line that says them, and the week's seven letters, each a round toggle.
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 26.dp) {
            WeekDays(draft.days, f) { d -> if (d != 0) set { it.copy(days = d) } }
        }

        // Its name ("Wake up for Fajr"), shown over its time in the list.
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 26.dp) {
            NameField(draft.label) { t -> draftText = draft.copy(label = t.take(PrayerAlarm.MAX_LABEL)).encode() }
        }

        // How it rings, as Samsung's rows: what is chosen in the accent under each name; a switch at the end.
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 26.dp) {
            OptionRow(stringResource(R.string.alarm_sound), soundLabel(draft, custom, vm, ar), gold = true, onOpen = { soundDialog = true })
            if (draft.sound != AlarmSound.NOTIFICATION) {
                // 0.27: its own volume (the owner: "why can't I control the volume of it?"), heard as it is set.
                OptionDivider()
                AlarmVolume(draft.volumePercent, f) { v -> set { it.copy(volumePercent = v) }; vm.sampleAlarm(draft.copy(volumePercent = v), v) }
                OptionDivider()
                OptionRow(stringResource(R.string.alarm_vibration), null, checked = draft.vibrate, onCheck = { on -> set { it.copy(vibrate = on) } })
                OptionDivider()
                val snooze = draft.snoozeMinutes
                OptionRow(stringResource(R.string.alarm_snooze),
                    if (snooze > 0) snoozeSummary(draft, f) else stringResource(R.string.adhan_off), gold = snooze > 0,
                    onOpen = { snoozeDialog = true }, checked = snooze > 0, onCheck = { on -> set { it.copy(snoozeMinutes = if (on) lastSnooze else 0) } })
            }
        }

        // What is used now and then, quietly, under the rest.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            NoorButton(stringResource(R.string.r026_test_in, f.number(AdhanViewModel.TEST_SECONDS)), { vm.tryAlarm(draft.copy(id = if (isNew) PrayerAlarm.MAX else id)) },
                kind = ButtonKind.Plain, compact = true, enabled = total > 0)
            if (!isNew) NoorButton(stringResource(R.string.alarm_delete), { vm.deleteAlarm(id); onBack() }, kind = ButtonKind.Plain, compact = true, danger = true)
        }
    }

    if (askLeave) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askLeave = false },
        containerColor = c.surface, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
        title = { Text(stringResource(R.string.alarm_leave_title)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = com.noor.app.ui.components.withFeel(Feel.CONFIRM) { askLeave = false; save() }, enabled = total > 0) {
                Text(stringResource(R.string.alarm_save), color = c.goldText.copy(alpha = if (total > 0) 1f else 0.38f)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { askLeave = false; onBack() }) { Text(stringResource(R.string.alarm_leave_drop), color = c.textSecondary) }
        },
    )

    if (askExact) {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askExact = false; onBack() },
            containerColor = c.surface, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
            title = { Text(stringResource(R.string.alarm_exact_title)) },
            text = { Text(stringResource(R.string.alarm_exact_body)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    askExact = false
                    val page = android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + context.packageName))
                    if (!exactPage.launchSafely(page)) onBack()
                }) { Text(stringResource(R.string.adhan_action_allow), color = c.goldText) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { askExact = false; onBack() }) { Text(stringResource(R.string.bg_perm_not_now), color = c.textSecondary) }
            },
        )
    }
}

/** (15 December 2026) A snooze as Samsung's row says it: "5 minutes, 3 times", "10 minutes, Forever". */
@Composable
internal fun snoozeSummary(a: PrayerAlarm, f: Formatter): String = stringResource(R.string.alarm_snooze_summary,
    pluralStringResource(R.plurals.alarm_minutes_long, a.snoozeMinutes, f.number(a.snoozeMinutes)), repeatLabel(a.snoozeRepeat, f))

/** "3 times", "5 times", "Forever". */
@Composable
private fun repeatLabel(repeat: Int, f: Formatter): String =
    if (repeat == PrayerAlarm.SNOOZE_FOREVER) stringResource(R.string.alarm_snooze_forever) else pluralStringResource(R.plurals.alarm_snooze_times, repeat, f.number(repeat))

/**
 * (15 December 2026) An alarm's Snooze, as Samsung's Clock sets it on a page of its own: the switch at the top; the
 * Interval, 5, 10, 15 or 30 minutes, or Custom (1 to 60, on a wheel); the Repeat, 3 times, 5 times or Forever. A
 * choice made while it is off turns it on. [last]: the interval the switch gives back when turned on.
 */
@Composable
private fun AlarmSnoozePage(contentPadding: PaddingValues, a: PrayerAlarm, last: Int, f: Formatter, onBack: () -> Unit, onChange: (PrayerAlarm) -> Unit) {
    val c = NoorTheme.colors
    val on = a.snoozeMinutes > 0
    val interval = if (on) a.snoozeMinutes else last
    var custom by rememberSaveable { mutableStateOf(false) }
    NoorPage(stringResource(R.string.alarm_snooze), contentPadding, onBack = onBack, spacing = 14.dp) {
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 26.dp) {
            OptionRow(stringResource(if (on) R.string.settings_on else R.string.settings_off), null, checked = on,
                onCheck = { v -> onChange(a.copy(snoozeMinutes = if (v) interval else 0)) })
        }
        Column(Modifier.fillMaxWidth().alpha(if (on) 1f else 0.55f).testTag("snooze_choices"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            com.noor.app.ui.settings.SettingsSection(stringResource(R.string.alarm_snooze_interval)) {
                val presets = PrayerAlarm.SNOOZE_CHOICES.filter { it > 0 }
                presets.forEachIndexed { i, m ->
                    if (i > 0) OptionDivider()
                    SnoozeChoice(pluralStringResource(R.plurals.alarm_minutes_long, m, f.number(m)), null, on && interval == m) { onChange(a.copy(snoozeMinutes = m)) }
                }
                OptionDivider()
                val isCustom = interval !in presets
                SnoozeChoice(stringResource(R.string.alarm_snooze_custom),
                    if (isCustom) pluralStringResource(R.plurals.alarm_minutes_long, interval, f.number(interval)) else null, on && isCustom) { custom = true }
            }
            com.noor.app.ui.settings.SettingsSection(stringResource(R.string.alarm_snooze_repeat)) {
                PrayerAlarm.REPEAT_CHOICES.forEachIndexed { i, r ->
                    if (i > 0) OptionDivider()
                    SnoozeChoice(repeatLabel(r, f), null, on && a.snoozeRepeat == r) { onChange(a.copy(snoozeMinutes = interval, snoozeRepeat = r)) }
                }
            }
        }
    }
    if (custom) {
        // Samsung's Custom: a wheel of minutes, 1 to 60.
        var pick by rememberSaveable { mutableStateOf(interval.coerceIn(1, PrayerAlarm.MAX_SNOOZE)) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { custom = false },
            containerColor = c.surface, titleContentColor = c.textPrimary,
            // (Polish hunt, 15 December 2026) Says what is chosen: the dialog was titled just "Custom".
            title = { Text(stringResource(R.string.alarm_snooze_custom_title)) },
            text = {
                Wheel((1..PrayerAlarm.MAX_SNOOZE).map { f.number(it) }, pick - 1, { i -> pick = i + 1 }, stringResource(R.string.alarm_snooze_interval),
                    Modifier.fillMaxWidth().testTag("snooze_custom_wheel"), size = 30f, unit = stringResource(R.string.alarm_unit_minutes), visible = 3, rowHeight = 52.dp)
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { custom = false; onChange(a.copy(snoozeMinutes = pick)) }) { Text(stringResource(R.string.done), color = c.goldText) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { custom = false }) { Text(stringResource(R.string.alarm_cancel), color = c.textSecondary) }
            },
        )
    }
}

/**
 * (15 December 2026) The alarms' own settings, reached from ⋮ on the Alarms tab, as Samsung's Clock has them: "Upcoming
 * alarm notification", how many minutes before each alarm rings its notice comes (5, 10, 15 or 30; Samsung's Galaxy S22
 * User Guide, Clock, p. 76), and the way to Android's switch for those notices (their channel), which turns them off, as on
 * a Galaxy.
 */
@Composable
internal fun AlarmSettingsPage(contentPadding: PaddingValues, minutes: Int, f: Formatter, onBack: () -> Unit, onMinutes: (Int) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    NoorPage(stringResource(R.string.alarm_notice_title), contentPadding, onBack = onBack, spacing = 14.dp) {
        com.noor.app.ui.settings.SettingsSection("") {
            com.noor.prayer.alerts.AlertSettings.ALARM_NOTICE_CHOICES.forEachIndexed { i, m ->
                if (i > 0) OptionDivider()
                SnoozeChoice(pluralStringResource(R.plurals.alarm_minutes_long, m, f.number(m)), null, minutes == m) { onMinutes(m) }
            }
        }
        Text(stringResource(R.string.alarm_notice_footer), style = FootnoteStyle, color = NoorTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 8.dp))
        GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 26.dp) {
            OptionRow(stringResource(R.string.alarm_notice_channel), null, onOpen = {
                com.noor.alerts.AlertNotifications.ensureChannels(context)
                context.open(android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, com.noor.alerts.AlertNotifications.CHANNEL_UPCOMING))
            })
        }
    }
}

/** One of the Snooze page's choices: its words (and what Custom is set to under them), and the gold check when chosen. */
@Composable
private fun SnoozeChoice(name: String, detail: String?, on: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(role = Role.RadioButton, onClick = withTick(onClick)).semantics { selected = on }
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp), color = if (on) c.goldText else c.textPrimary)
            if (detail != null) Text(detail, style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 19.sp), color = c.textSecondary)
        }
        Box(Modifier.padding(start = 8.dp).size(24.dp), contentAlignment = Alignment.Center) {
            if (on) Icon(Icons.Rounded.Check, null, tint = c.gold, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Cancel and Save at the foot of the editor, as Samsung's Clock ends its editor: each half the width, in the accent, Save
 * the heavier. (0.26 review: on an opaque bar in the page's own sky, [FootBar]; it was a 94% wash with a fade above, and
 * the rows under it showed through.)
 */
@Composable
private fun FootAction(text: String, onClick: () -> Unit, modifier: Modifier, strong: Boolean = false, enabled: Boolean = true) {
    val c = NoorTheme.colors
    Box(
        modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = withTick(onClick)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp * limitedGrowth(1.2f), fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Medium),
            color = c.goldText.copy(alpha = if (enabled) 1f else 0.38f), maxLines = 1, softWrap = false)
    }
}

/**
 * The four wheels that read as the alarm's sentence, [0 h] [25 min] [before] [Fajr], three rows in sight as Samsung's
 * Clock turns its hour and minute: the chosen row large and bright, its neighbours small and faint, no band behind
 * them. The units stay beside the chosen number while the numbers turn. Mirrored in Arabic, where the sentence reads
 * from the right ("٢٥ د قبل الفجر"); the digits keep their own order.
 */
@Composable
internal fun AlarmWheels(
    a: PrayerAlarm, hours: Int, mins: Int, f: Formatter,
    onHours: (Int) -> Unit, onMinutes: (Int) -> Unit, onAfter: (Boolean) -> Unit, onPrayer: (Prayer) -> Unit,
) {
    // (Each as wide as what it holds on a 360 dp phone with text at 1.3: two digits and "h" (0.27: up to 24 hours;
    // until 0.26 one digit); two digits and "min"; "before"; the longest prayer's name, "Maghrib". Where a word needs
    // more, on a narrower screen, the wheels are as wide as their words: wheelsThatFit.)
    val w = listOf(0.82f, 1.04f, 1.0f, 1.3f)
    val row = 52.dp
    val numbers = 30f
    val words = 21f
    val hourUnit = stringResource(R.string.alarm_unit_hours)
    val minuteUnit = stringResource(R.string.alarm_unit_minutes)
    val sides = listOf(stringResource(R.string.alarm_before_word), stringResource(R.string.alarm_after_word))
    val names = Prayer.entries.map { f.prayerNameShort(it) } // (0.34 review: the short name, "Sonnenaufgang" was cut)
    val figures = (1..9).map { f.number(it * 11) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val fit = com.noor.app.ui.components.wheelsThatFit(maxWidth - 6.dp * 3, listOf(
        com.noor.app.ui.components.WheelWords(figures, numbers, FontWeight.Normal, w[0], hourUnit, 14f, 0.66f),
        com.noor.app.ui.components.WheelWords(figures, numbers, FontWeight.Normal, w[1], minuteUnit, 14f, 0.6f),
        com.noor.app.ui.components.WheelWords(sides, words, FontWeight.Medium, w[2]),
        com.noor.app.ui.components.WheelWords(names, words, FontWeight.Medium, w[3]),
    ))
    val k = fit.scale
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        // (0.27: 0 to 24 hours, as the owner asked; 0.26 stopped at 3 h 59 min.)
        Wheel((0..PrayerAlarm.MAX_MINUTES / 60).map { f.number(it) }, hours, onHours, stringResource(R.string.alarm_hours),
            Modifier.weight(fit.shares[0]), band = false, size = numbers * k, awaySize = 21f * k, weight = FontWeight.Normal, unit = hourUnit,
            visible = 3, rowHeight = row, unitSize = 14f * k, numberShare = fit.numberShares[0])
        // (At 24 hours the minutes are 0 alone; back under 24, the wheel is as it was, at the minutes it had.)
        androidx.compose.runtime.key(hours >= 24) {
            Wheel(if (hours >= 24) listOf(f.number(0)) else (0..59).map { f.number(it) }, if (hours >= 24) 0 else mins, { m -> if (hours < 24) onMinutes(m) },
                stringResource(R.string.alarm_minutes_head),
                Modifier.weight(fit.shares[1]), loop = hours < 24, band = false, size = numbers * k, awaySize = 21f * k, weight = FontWeight.Normal, unit = minuteUnit,
                visible = 3, rowHeight = row, unitSize = 14f * k, numberShare = fit.numberShares[1])
        }
        Wheel(sides, if (a.after) 1 else 0, { i -> onAfter(i == 1) }, sides.joinToString(" / "),
            Modifier.weight(fit.shares[2]), band = false, size = words * k, awaySize = 16f * k, weight = FontWeight.Medium, visible = 3, rowHeight = row)
        Wheel(names, a.prayer.ordinal, { i -> onPrayer(Prayer.entries[i]) },
            stringResource(R.string.alarm_prayer), Modifier.weight(fit.shares[3]), band = false, size = words * k, awaySize = 16f * k, weight = FontWeight.Medium, visible = 3, rowHeight = row)
    }
    }
}

/** The alarm's name, typed in its card (optional), as Samsung's "Alarm name". */
@Composable
private fun NameField(label: String, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    val hint = stringResource(R.string.alarm_label_hint)
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
    // (0.26 review: with large text a long name ran into the card's edge, cut in a letter. It now wraps onto a second
    // line inside the card's margins, as long names do in Samsung's editor; on the list's cards it ends in "…".)
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp), contentAlignment = Alignment.CenterStart) {
        // (Up to 40 letters, wrapped over two lines at most rather than cut at the edge; a line break typed or pasted
        // is a space, so the name stays one line of words.)
        BasicTextField(label, { t -> onChange(t.replace('\n', ' ')) }, singleLine = false, maxLines = 2, textStyle = style.copy(color = c.textPrimary),
            cursorBrush = SolidColor(c.gold),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            decorationBox = { inner -> Box { if (label.isEmpty()) Text(hint, style = style, color = c.textMuted); inner() } })
    }
}

/**
 * One of Samsung's rows of an alarm (Sound, Vibration, Snooze): its name, what is chosen under it, and at its end a
 * switch. With [onOpen] and a switch the row is in two parts, as Samsung's: the words open the choice, a thin upright
 * line, the switch turns it on or off. With a switch alone the whole row is the switch; with [onOpen] alone, a chevron.
 */
@Composable
private fun OptionRow(
    title: String, detail: String?, gold: Boolean = false, onOpen: (() -> Unit)? = null,
    checked: Boolean? = null, onCheck: ((Boolean) -> Unit)? = null,
    /** (26 December 2026) At the row's end, before the chevron. */
    end: (@Composable () -> Unit)? = null,
) {
    val c = NoorTheme.colors
    val whole = onOpen == null && checked != null && onCheck != null
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 64.dp)
            .then(if (whole) Modifier.toggleable(checked!!, role = Role.Switch, onValueChange = withTick(onCheck!!)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight()
                .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = withTick(onOpen)) else Modifier)
                .padding(start = 20.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp), color = c.textPrimary)
                if (detail != null) Text(detail, style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 19.sp), color = if (gold) c.goldText else c.textSecondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (end != null) { Spacer(Modifier.width(12.dp)); end() }
        }
        when {
            checked != null -> {
                if (onOpen != null) Box(Modifier.width(1.dp).height(30.dp).background(c.separator))
                Box(Modifier.padding(start = 16.dp, end = 16.dp)) {
                    if (whole || onCheck == null) NoorSwitch(checked, null) else NamedSwitch(title, checked, onCheck)
                }
            }
            onOpen != null -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted.copy(alpha = 0.7f),
                modifier = Modifier.padding(end = 14.dp).size(22.dp))
        }
    }
}

@Composable
private fun OptionDivider() = HorizontalDivider(Modifier.padding(start = 20.dp), thickness = 0.5.dp, color = NoorTheme.colors.separator)

/**
 * "25 min before Fajr", "1 h 30 min after Isha" (as the wheels set it; Jumu'ah's name is not used: the alarm is every
 * week's).
 */
@Composable
internal fun alarmRelation(a: PrayerAlarm, f: Formatter): String {
    val h = a.minutes / 60
    val m = a.minutes % 60
    val amount = when {
        h == 0 -> pluralStringResource(R.plurals.alarm_minutes, a.minutes, f.number(a.minutes))
        m == 0 -> stringResource(R.string.alarm_amount_h, f.number(h))
        else -> stringResource(R.string.alarm_amount_hm, f.number(h), f.number(m))
    }
    return stringResource(if (a.after) R.string.alarm_after else R.string.alarm_before, amount, f.prayerName(a.prayer))
}

/** "Today at 4:27 AM", "Tomorrow at 4:27 AM", "Friday at 4:27 AM". */
@Composable
internal fun ringWhen(p: PlannedAlarm, zone: ZoneId, f: Formatter): String {
    val day = p.at.atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val t = f.timeAt(p.at, zone).together()
    return when (day) {
        today -> stringResource(R.string.alarm_rings_today, t)
        today.plusDays(1) -> stringResource(R.string.alarm_rings_tomorrow, t)
        else -> stringResource(R.string.alarm_rings_on, f.weekday(day), t)
    }
}

/**
 * (15 December 2026) The ring the user hears next, for the top of the alarms' list: the soonest of the enabled alarms'
 * next rings ([next], by id) and of the snoozes to come ([snoozed]: alarm id to when it rings again, epoch ms). Until
 * then a snoozed alarm was left out, and the list said "Alarm in 12 h 48 min · Tomorrow" a minute before the snooze
 * rang. A snooze is given as its alarm's ring at the snooze's time (its alarm may be off: the snooze rings all the same).
 */
internal fun nextHeard(alarms: List<PrayerAlarm>, next: Map<Int, PlannedAlarm>, snoozed: Map<Int, Long>, now: java.time.Instant,
                        zone: ZoneId): PlannedAlarm? {
    val planned = next.values.filter { p -> alarms.any { it.id == p.alarm.id && it.enabled } }
    val snoozes = snoozed.mapNotNull { (id, ms) ->
        val alarm = alarms.firstOrNull { it.id == id } ?: return@mapNotNull null
        val at = java.time.Instant.ofEpochMilli(ms).takeIf { it.isAfter(now) } ?: return@mapNotNull null
        val p = next[id]
        PlannedAlarm(alarm, p?.date ?: at.atZone(zone).toLocalDate(), p?.prayerAt ?: at, at)
    }
    return (planned + snoozes).minByOrNull { it.at }
}

/** (25 December 2026) On a line whose words are not known yet: it takes its room, neither seen nor read out. */
private val Unsaid = Modifier.alpha(0f).clearAndSetSemantics { }

/**
 * (25 December 2026) When [alarm] will probably ring next, by its prayer's next time alone, while the planner has not said:
 * only for the room of the words ([Unsaid]).
 */
private fun likelyRing(alarm: PrayerAlarm, rings: Rings): PlannedAlarm? = rings.upcoming[alarm.prayer]?.let { at ->
    PlannedAlarm(alarm, at.atZone(rings.zone).toLocalDate(), at, at.plusSeconds((if (alarm.after) 60L else -60L) * alarm.minutes))
}

/** "Today", "Tomorrow", or the day's name, for when an alarm rings next. */
@Composable
internal fun ringDay(p: PlannedAlarm, zone: ZoneId, f: Formatter): String {
    val day = p.at.atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> stringResource(R.string.alarm_day_today)
        today.plusDays(1) -> stringResource(R.string.alarm_day_tomorrow)
        else -> f.weekday(day)
    }
}

/** "Every day", or the days in the week's order, three or more in a row as a span ("Mon–Fri", "Sat, Sun"). */
@Composable
internal fun daysLabel(days: Int, f: Formatter): String {
    if (days == PrayerAlert.ALL_DAYS) return stringResource(R.string.days_every)
    val first = java.time.temporal.WeekFields.of(f.locale).firstDayOfWeek
    val week = (0 until 7).map { first.plus(it.toLong()) }
    val runs = mutableListOf<MutableList<java.time.DayOfWeek>>()
    week.forEachIndexed { i, d ->
        if (days and (1 shl (d.value - 1)) == 0) return@forEachIndexed
        if (runs.isNotEmpty() && i > 0 && runs.last().last() == week[i - 1]) runs.last().add(d) else runs.add(mutableListOf(d))
    }
    return runs.flatMap { r -> if (r.size >= 3) listOf(f.weekdayShort(r.first()) + "–" + f.weekdayShort(r.last())) else r.map { f.weekdayShort(it) } }
        .joinToString(if (f.arabic) "، " else ", ")
}

/** What an alarm rings with, in a few words ("Phone’s alarm sound", "Adhan · Dubai", "Fajr Adhan · Dubai", "Birds · Short"). */
@Composable
private fun soundLabel(a: PrayerAlarm, custom: List<CustomSound>, vm: AdhanViewModel, ar: Boolean): String {
    if (a.sound == AlarmSound.NOTIFICATION) return stringResource(R.string.alarm_sound_notification)
    if (a.sound == AlarmSound.CUSTOM && custom.none { it.id == a.customId }) return stringResource(R.string.alarm_sound_phone)
    val plays = a.plays(vm.library, custom)
    val facts = playsFacts(plays, vm.library, custom, ar)
    return (if (plays is Plays.Adhan && !plays.opening && isFajrRecording(a.customId, vm.library, custom)) listOf(stringResource(R.string.a026_fajr_adhan)) + facts.drop(1) else facts)
        .joinToString(" · ")
}

/**
 * 0.27: an alarm's volume, in its card under Sound: the name and the figure, the slider under them as wide as the row
 * (as a prayer's); letting go plays a few seconds of its sound at that volume.
 */
@Composable
private fun AlarmVolume(percent: Int, f: Formatter, onSet: (Int) -> Unit) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    var vol by remember(percent) { androidx.compose.runtime.mutableFloatStateOf(percent.toFloat()) }
    val label = stringResource(R.string.adhan_volume)
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp), color = c.textPrimary, modifier = Modifier.weight(1f))
            Text(f.number(vol.toInt()) + if (f.arabic) "٪" else "%", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, maxLines = 1, softWrap = false)
        }
        NoorSlider(vol, { v ->
            if ((v / 10).toInt() != (vol / 10).toInt()) haptics.feel(Feel.TICK)
            vol = v
        }, PrayerAlarm.MIN_VOLUME.toFloat()..100f, label, Modifier.fillMaxWidth(), onValueChangeFinished = { onSet(vol.toInt()) })
    }
}

/**
 * An alarm's sound (0.18; 0.27 the one picker of the prayers, [SoundPicker]): the phone's own (its alarm sound, its
 * ringtone, a notification only), the Adhan (Whole | Opening only, each voice, its Fajr Adhan where it has one), the
 * alert sounds (Full | Short), and the user's recordings. A touch chooses and plays it, at the alarm's volume; Back
 * returns to the alarm.
 */
@Composable
private fun AlarmSoundPage(contentPadding: PaddingValues, a: PrayerAlarm, custom: List<CustomSound>, vm: AdhanViewModel, ar: Boolean, f: Formatter,
                           onBack: () -> Unit, onPick: (PrayerAlarm) -> Unit, onAdded: (String) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    StopPreviewOnLeave(vm)
    NoorPage(stringResource(R.string.alarm_sound), contentPadding, onBack = onBack,
        floating = { NoorSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(contentPadding)) }) {
        SoundPicker(vm, a.plays(vm.library, custom), PickerParts(phone = true, adhan = true, fajrChoice = true, fajrHeard = true, notification = false),
            a.volumePercent, custom, f, ar, fajrDefault = a.prayer == Prayer.FAJR,
            onChoose = { p -> onPick(a.playing(p, vm.library, custom)) },
            onImport = { uris, _ -> uris.firstOrNull()?.let { vm.importForAlarm(it, onAdded) } })
    }
}

/**
 * The alarms, as Samsung's Clock lists its own (0.26): at the top, large and centred, when the next one rings ("Alarm in
 * 9 hours 12 minutes", and under it the day, the time and its name), or that they are all off; a "+" at the end of the
 * row under it, where Samsung has it; then each alarm as a card of its own, the time it rings next in large type, its
 * name over it and "25 min before Fajr" under it, the week's letters with its days lit, and its switch. An alarm that is
 * off is dimmed. A long press selects (as in Samsung's): every card shows a round check, the top says how many are
 * chosen, "All" chooses them all, and Delete at the foot deletes them. With none yet, what an alarm is for, and the
 * button. (The signature is the one [AdhanScreen] calls; [vm] is the same view model as the page's.)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlarmsList(
    a: com.noor.prayer.alerts.AlertSettings, rings: Rings, f: Formatter, onOpen: (Int) -> Unit, onToggle: (Int, Boolean) -> Unit,
    vm: AdhanViewModel = viewModel(),
    /** (0.26 review) What is being chosen, held by the page, whose foot shows Delete ([AlarmsDeleteBar]). */
    choice: AlarmChoice = remember { AlarmChoice() },
    /** (15 December 2026) ⋮ > Settings, as Samsung's Clock has it (the alarms' own settings); null: no ⋮. */
    onSettings: (() -> Unit)? = null,
) {
    val c = NoorTheme.colors
    val haptics = LocalHapticFeedback.current
    val full = a.nextAlarmId() == null
    val selecting = choice.selecting
    val picked = choice.picked(a)
    // (15 December 2026) The alarms snoozed now, and when each rings again.
    val snoozed by vm.snoozed.collectAsStateWithLifecycle()
    // (26 December 2026) The place whose sky stands on each card at the time it rings, and its Shuruq and Maghrib ([AlarmSkyStrip]).
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ringPlace = remember(settings) { settings?.let { com.noor.app.adhan.RingPrefs.of(it).scene } }
    val sun by androidx.compose.runtime.produceState(remember { vm.sunTimesIfReady() }, settings) { value = vm.sunTimes() }
    fun stop() = choice.stop()
    androidx.activity.compose.BackHandler(enabled = selecting) { stop() }
    if (a.alarms.isEmpty()) {
        EmptyCard(Icons.Rounded.Alarm, stringResource(R.string.alarms_none), stringResource(R.string.alarms_empty_footer, f.number(25)),
            stringResource(R.string.alarm_add), { onOpen(0) })
        // (10 December 2026: the new Alarms tab was one card and an empty page) The usual ones, a touch away: each opens
        // the editor filled in, to be saved there (nothing is set by the touch alone).
        Spacer(Modifier.height(8.dp))
        AlarmSuggestions(a, rings, f, vm, onOpen)
        return
    }
    // (0.21) In the order of the day: by prayer, then before it, then after it.
    val sorted = a.alarms.sortedWith(compareBy({ it.prayer.ordinal }, { if (it.after) it.minutes else -it.minutes }, { it.id }))

    Column(Modifier.fillMaxWidth()) {
        // When the next alarm rings, as Samsung says it at the top of its alarms ("Alarm in 9 hours 12 minutes").
        // (15 December 2026) A snooze to come counts: it is the ring heard next when it is sooner.
        val now = minuteNow()
        val next = nextHeard(a.alarms, rings.next, snoozed, now, rings.zone)
        val known = rings.knowsAlarmsOf(a)
        val title: String
        var under: List<String> = emptyList()
        var held = false
        when {
            selecting -> title = if (picked.isEmpty()) stringResource(R.string.alarms_select) else stringResource(R.string.alarms_selected, f.number(picked.size))
            next != null -> {
                // (0.35 bug hunt: from a clock that ticks each minute; worked out from the moment the list was last
                // worked out, it stood still for up to an hour while the page was open.)
                title = alarmIn(now, next.at, f)
                under = listOf(ringWhen(next, rings.zone, f), next.alarm.label.ifBlank { alarmRelation(next.alarm, f) })
            }
            a.alarms.none { it.enabled } -> title = stringResource(R.string.alarms_all_off)
            known -> title = stringResource(R.string.alarm_none_week)
            // (25 December 2026) Not worked out yet: nothing is said, and the place of the heading and its line is held.
            // (26 December: by the heading it is likely to be, which takes two lines on a narrow phone with large text.)
            else -> {
                held = true
                val likely = a.alarms.filter { it.enabled }.mapNotNull { likelyRing(it, rings) }.minByOrNull { it.at }
                title = likely?.let { alarmIn(now, it.at, f) } ?: NBSP.toString()
                likely?.let { under = listOf(ringWhen(it, rings.zone, f), it.alarm.label.ifBlank { alarmRelation(it.alarm, f) }) }
            }
        }
        // (0.27 review) The heading on one line, and "+" beside it at its end (it floated alone on a row of its own):
        // the heading and what is under it at the start, as the app's other pages head their lists.
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(start = 4.dp, top = 4.dp)) {
                OneLineHeading(title, MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 33.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp),
                    c.textPrimary, if (held) Unsaid else Modifier)
                if (under.isNotEmpty()) FactsLine(under, FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textSecondary,
                    Modifier.fillMaxWidth().padding(top = 4.dp).then(if (held) Unsaid else Modifier))
            }
            if (!selecting) {
                val add = stringResource(if (full) R.string.alarm_full else R.string.alarm_add, f.number(PrayerAlarm.MAX))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !full, role = Role.Button, onClick = withTick { onOpen(0) })
                        .semantics { contentDescription = add },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, null, tint = c.goldText.copy(alpha = if (full) 0.38f else 1f), modifier = Modifier.size(30.dp)) }
                // (15 December 2026) ⋮ beside "+", as Samsung's Clock: Settings, the alarms' own.
                if (onSettings != null) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = withTick { menu = true })
                                .testTag("alarms_more"),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.alarms_more), tint = c.goldText, modifier = Modifier.size(26.dp)) }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surfaceRaised) {
                            // (26 December 2026) Choosing several was behind a long press alone; and "Settings" was the name of one thing.
                            androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.alarms_select), color = c.textPrimary) },
                                onClick = withTick { menu = false; choice.chosen = emptySet(); choice.selecting = true })
                            androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.alarm_notice_title), color = c.textPrimary) },
                                onClick = { menu = false; onSettings() })
                        }
                    }
                }
            }
        }

        // While choosing, a row under it: "All" at its start and Cancel at its end.
        if (selecting) Row(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            run {
                val all = picked.size == a.alarms.size
                Row(Modifier.clip(RoundedCornerShape(50)).toggleable(all, role = Role.Checkbox, onValueChange = withTick<Boolean> { on -> choice.chosen = if (on) a.alarms.map { it.id }.toSet() else emptySet() })
                    .padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PickMark(all)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.alarms_select_all), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                }
                Spacer(Modifier.weight(1f))
                BarAction(stringResource(R.string.alarm_cancel), { stop() })
            }
        }
        Spacer(Modifier.height(if (selecting) 0.dp else 12.dp))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // (Each card is its alarm's: what the finger just chose on one never passes to the card that takes its place.)
        sorted.forEach { al -> androidx.compose.runtime.key(al.id) {
            val mine = al.id in picked
            AlarmCard(al, rings.next[al.id], rings.knowsAlarmsOf(a), rings.zone, f, selecting, mine,
                onOpen = { if (selecting) choice.chosen = if (mine) picked - al.id else picked + al.id else onOpen(al.id) },
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!selecting) { choice.selecting = true; choice.chosen = setOf(al.id) } else choice.chosen = if (mine) picked - al.id else picked + al.id
                },
                onToggle = { on -> onToggle(al.id, on) },
                skipped = rings.skipped[al.id],
                onSkip = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.skipNext(al.id) },
                onUndo = { vm.unskip(al.id) },
                snoozedAt = snoozed[al.id]?.takeIf { al.enabled }, onDismissSnooze = { vm.dismissSnooze(al.id) }, place = ringPlace, sun = sun,
                likely = if (rings.knowsAlarmsOf(a)) null else likelyRing(al, rings))
        } }
        if (full && !selecting) com.noor.app.ui.settings.SectionFooter(stringResource(R.string.alarm_full, f.number(PrayerAlarm.MAX)))
    }
    // (26 December 2026) The suggestions not taken yet stay under a short list: they were gone with the first alarm.
    if (!selecting && a.alarms.size <= 2 && AlarmPresets.left(a.alarms).isNotEmpty()) { Spacer(Modifier.height(12.dp)); AlarmSuggestions(a, rings, f, vm, onOpen) }
}

/** The usual alarms, those not set yet, each with the time it would ring next; a touch opens the editor filled in. */
@Composable
private fun AlarmSuggestions(a: com.noor.prayer.alerts.AlertSettings, rings: Rings, f: Formatter, vm: AdhanViewModel, onOpen: (Int) -> Unit) {
    val c = NoorTheme.colors
    SettingsSection(stringResource(R.string.alarms_suggest)) {
        AlarmPresets.left(a.alarms).forEachIndexed { at, i ->
            val p = AlarmPresets.ALL[i]
            if (at > 0) OptionDivider()
            // (The planner's own answer; until it is there the room of a likely one, neither seen nor heard.)
            val ring by androidx.compose.runtime.produceState(remember(i) { vm.nextRingIfReady(p) }, i, rings) { value = vm.nextRing(p) }
            val said = ring?.takeIf { rings.of != null }
            OptionRow(alarmRelation(p, f), null, onOpen = { onOpen(AlarmPresets.idOf(i)) }, end = (said ?: likelyRing(p, rings))?.let { r -> {
                Text(f.timeAt(r.at, rings.zone), style = MaterialTheme.typography.bodyLarge.merge(com.noor.app.ui.theme.Tabular), color = c.textSecondary, maxLines = 1, softWrap = false,
                    modifier = if (said == null) Unsaid else Modifier)
            } })
        }
    }
}

/**
 * (26 December 2026) What has just been done, said once at the foot of the alarms' list: when a saved alarm rings, "Alarm in 8 h
 * 42 min" (not while something keeps the alarms from ringing: [blocked]), or that alarms were deleted, with Undo.
 */
@Composable
internal fun AlarmWordAtFoot(vm: AdhanViewModel, host: SnackbarHostState, f: Formatter, blocked: Boolean) {
    val word by vm.alarmWord.collectAsStateWithLifecycle()
    val text = when (val w = word) {
        null -> null
        is AlarmWord.Saved -> if (blocked) null else java.time.Instant.now().let { now -> if (w.at > now) alarmIn(now, w.at, f) else null }
        is AlarmWord.Deleted -> if (w.gone.size == 1) stringResource(R.string.alarm_deleted) else pluralStringResource(R.plurals.alarms_deleted, w.gone.size, f.number(w.gone.size))
    }
    val undo = stringResource(R.string.r026_undo)
    LaunchedEffect(word, blocked) {
        when (val w = word) {
            null -> Unit
            is AlarmWord.Saved -> if (text != null) { host.showSnackbar(text); vm.endWord(w) }
            is AlarmWord.Deleted -> if (host.showSnackbar(text!!, undo, duration = androidx.compose.material3.SnackbarDuration.Long) == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoDelete(w) else vm.endWord(w)
        }
    }
}

/** "Alarm in 8 h 42 min", from [now] to the ring [at]. */
@Composable
private fun alarmIn(now: java.time.Instant, at: java.time.Instant, f: Formatter): String {
    val (h, m) = f.hoursMinutes(untilRing(now, at))
    // (0.27 review: "Alarm in 8 hours / 42 minutes" broke over two lines: "Alarm in 8 h 42 min", as the
    // alarms themselves write an amount, "1 h 30 min after Asr".)
    return stringResource(R.string.alarm_header_in, when {
        // (0.35 bug hunt: minutes alone in full, "Alarm in 42 minutes": the form that follows "in" in every
        // language; in Arabic after بعد, "دقيقتين", where the short form's "دقيقتان" was wrong.)
        h == 0L -> pluralStringResource(R.plurals.alarm_minutes_long, m.toInt(), f.number(m.toInt()))
        m == 0L -> stringResource(R.string.alarm_amount_h, f.number(h.toInt()))
        else -> stringResource(R.string.alarm_amount_hm, f.number(h.toInt()), f.number(m.toInt()))
    })
}

/** (0.26 review) The alarms being chosen to delete: held by the Adhan tab, whose foot shows Delete while choosing. */
@androidx.compose.runtime.Stable
internal class AlarmChoice {
    var selecting by mutableStateOf(false)
    var chosen by mutableStateOf(emptySet<Int>())
    /** What is chosen of the alarms there are. */
    fun picked(a: com.noor.prayer.alerts.AlertSettings): Set<Int> = chosen.filter { id -> a.alarms.any { it.id == id } }.toSet()
    fun stop() { selecting = false; chosen = emptySet() }
}

/**
 * Delete, while alarms are being chosen (0.26 review: it stood under the last card, off the screen with five alarms):
 * pinned at the page's foot, as Samsung's Clock does, on the same opaque bar as the editor's Cancel and Save.
 */
@Composable
internal fun AlarmsDeleteBar(choice: AlarmChoice, a: com.noor.prayer.alerts.AlertSettings, vm: AdhanViewModel, bottom: Dp) {
    val c = NoorTheme.colors
    val picked = choice.picked(a)
    val enabled = picked.isNotEmpty()
    FootBar(bottom) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).padding(vertical = 4.dp).clip(RoundedCornerShape(50))
                .clickable(enabled = enabled, role = Role.Button, onClick = withTick { vm.deleteAlarms(picked); choice.stop() }),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = c.danger.copy(alpha = if (enabled) 1f else 0.38f)
            Icon(Icons.Rounded.DeleteOutline, null, tint = ink, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.alarms_delete_selected), style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp * limitedGrowth(1.2f), fontWeight = FontWeight.SemiBold),
                color = ink, maxLines = 1, softWrap = false)
        }
    }
}

/** A round check: filled in the accent when chosen, an empty ring otherwise (Samsung's selection). */
@Composable
private fun PickMark(on: Boolean) {
    val c = NoorTheme.colors
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .then(if (on) Modifier.background(c.goldFill) else Modifier.border(1.5.dp, c.textMuted, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Rounded.Check, null, tint = c.onGold, modifier = Modifier.size(17.dp)) }
}

/**
 * One alarm as a card of Samsung's list: its name (when it has one) small over its time; the time it rings next, large
 * and light, its AM or PM at half the size, with its switch at the card's end; under them what it is, "25 min before
 * Fajr", and at the end of that line the week's letters with its days lit ("Every day" when it rings on all seven).
 * Off, it is dimmed. While choosing, a round check stands at its start and the switch goes. When the letters do not
 * fit on the line (large text) they go on a line of their own under it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlarmCard(
    a: PrayerAlarm, next: PlannedAlarm?,
    /** (25 December 2026) Whether no [next] means that it does not ring; else its next ring is still being worked out. */
    known: Boolean,
    zone: ZoneId, f: Formatter, selecting: Boolean, picked: Boolean,
    onOpen: () -> Unit, onLongPress: () -> Unit, onToggle: (Boolean) -> Unit,
    /** 0.35: the ring skipped ("Off for today"), while it is still to come; null when none is. */
    skipped: PlannedAlarm? = null, onSkip: () -> Unit = {}, onUndo: () -> Unit = {},
    /** (15 December 2026) When a snoozed alarm rings again (ms); null when it is not snoozed. */
    snoozedAt: Long? = null, onDismissSnooze: () -> Unit = {},
    /** (26 December 2026) The place whose sky stands over the card's head at the time it rings; null: the glass alone. */
    place: com.noor.app.adhan.RingPlace? = null, sun: SunTimes? = null,
    /** (26 December 2026) While [next] is still being worked out: the ring it is likely to be, only for the room of its time ([Unsaid]). */
    likely: PlannedAlarm? = null,
) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(26.dp)
    // (0.35: skipped, a little dimmed, less than off: it is on, and rings again by itself.)
    val skipping = skipped != null && a.enabled && !selecting
    // (Its sky is of the ring that is known, never of a guess; until then the card has the plain night.)
    val sky = place != null && (next != null || !known)
    // (26 December 2026: 0.45 left the words of an alarm that is off under 3:1, AlarmCardContrast.) Its night, and its words with
    // it, fall and lift together, once the switch is where it goes; under a ring that is skipped half a night.
    val motion = com.noor.app.ui.components.LocalAmbientMotion.current
    fun <T> fall(): androidx.compose.animation.core.FiniteAnimationSpec<T> = if (motion) androidx.compose.animation.core.tween(AlarmSky.CHANGE_MS, delayMillis = AlarmCardDim.AFTER_SWITCH_MS) else androidx.compose.animation.core.snap()
    val dim = androidx.compose.animation.core.animateFloatAsState(AlarmCardDim.onGlass(a.enabled, skipping), fall(), label = "words")
    val dimAbove = if (sky) androidx.compose.animation.core.animateFloatAsState(AlarmCardDim.onSky(a.enabled, skipping), fall(), label = "words on the sky") else dim
    val night = androidx.compose.animation.core.animateFloatAsState(AlarmCardDim.night(a.enabled, skipping), fall(), label = "night")
    // 0.35: "Skip", one touch, on every alarm that is on (the owner: "turn off an alarm just for today ... just like in
    // the Samsung Alarms app"): its next ring does not ring; the card then says so, with Undo.
    val canSkip = a.enabled && !selecting && skipped == null && next != null
    val skipSaid = if (canSkip && next != null) stringResource(R.string.alarm_skip_desc, ringWhen(next, zone, f)) else ""
    val skippedSaid = skipped?.let { skippedLine(it, next, zone, f) }
    val selectLabel = stringResource(R.string.alarms_select)
    // What the card shows, for the switch's name: its name, when it rings, what it is.
    val switchName = listOfNotNull(a.label.ifBlank { null }, next?.let { f.timeAt(it.at, zone) }, alarmRelation(a, f))
        .joinToString(com.noor.app.ui.weather.listComma(f))
    GlassCard(
        Modifier.fillMaxWidth().clip(shape).combinedClickable(role = Role.Button, onLongClickLabel = selectLabel, onLongClick = onLongPress, onClick = withTick(onOpen)),
        padding = 0.dp, corner = 26.dp, highlighted = picked, edge = if (sky) SkyEdge else c.glassEdge,
    ) {
        val big = MaterialTheme.typography.displaySmall.merge(com.noor.app.ui.theme.Tabular).copy(fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Light)
        val small = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 19.sp)
        Layout(
            content = {
                Box { if (selecting) OnSky(sky) { PickMark(picked) } }
                Box(Modifier.graphicsLayer { alpha = dimAbove.value }) {
                    if (a.label.isNotBlank()) Text(a.label, style = small.copy(fontWeight = FontWeight.Medium, shadow = if (sky) AlarmSky.WordShade else null), color = if (sky) Color.White else c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.graphicsLayer { alpha = dimAbove.value }) {
                    next?.let { if (sky) ClockText(f.clockAt(it.at, zone), big.copy(shadow = AlarmSky.WordShade), Color.White, markerColor = Color.White, tight = (-0.5).sp) else ClockText(f.clockAt(it.at, zone), big, c.textPrimary, tight = (-0.5).sp) }
                        // (As wide as the time will be: by an empty one "Skip" stood beside it, and with the time it went under it, on a narrow phone.)
                        ?: likely?.takeIf { !known }?.let { Box(Unsaid) { ClockText(f.clockAt(it.at, zone), big, c.textPrimary, tight = (-0.5).sp) } }
                        ?: Text(if (known) "–" else NBSP.toString(), style = big, color = c.textPrimary, maxLines = 1)
                }
                Box(Modifier.graphicsLayer { alpha = dim.value }) {
                    // (26 December 2026) One that does not ring says so here: until then only its editor did.
                    val silent = if (a.sound == AlarmSound.NOTIFICATION) stringResource(R.string.alarm_sound_notification) else ""
                    FactsLine(listOf(alarmRelation(a, f), silent), small, c.textSecondary)
                }
                Box(Modifier.graphicsLayer { alpha = dim.value }) { DayLetters(a.days, f) }
                Box { if (!selecting) OnSky(sky) { NamedSwitch(switchName, a.enabled, onToggle) } }
                Box {
                    if (canSkip) CardPill(stringResource(R.string.alarm_skip), skipSaid, onSkip, sky)
                    // (Its place, while the ring it would skip is worked out.)
                    else if (!known && next == null && a.enabled && !selecting && skipped == null)
                        Box(Unsaid) { CardPill(stringResource(R.string.alarm_skip), "", {}, sky) }
                }
                Box { if (skipping && skippedSaid != null) SkippedStrip(skippedSaid, onUndo) }
                Box { if (snoozedAt != null && !selecting) SnoozedStrip(snoozedLine(snoozedAt, zone, f), onDismissSnooze) }
                Box { if (place != null && sky) AlarmSkyStrip(place, next?.at, sun, { night.value }, Modifier.fillMaxSize()) }
            },
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 15.dp),
        ) { m, cs ->
            val width = cs.maxWidth
            val gap = 12.dp.roundToPx()
            val loose = Constraints(maxWidth = width)
            val check = m[0].measure(loose)
            val lead = if (check.width > 0) check.width + 14.dp.roundToPx() else 0
            val toggle = m[5].measure(loose)
            val tail = if (toggle.width > 0) toggle.width + gap else 0
            val room = (width - lead).coerceAtLeast(0)
            // (0.35) Skip, between the time and the switch where both fit beside it, else at the end of a line of its
            // own under the rest; while a ring is skipped, the line that says so, with Undo, under the rest.
            val pill = m[6].measure(loose)
            val strip = m[7].measure(Constraints(maxWidth = room))
            val snoozeStrip = m[8].measure(Constraints(maxWidth = room))
            val snoozeGap = if (snoozeStrip.height > 0) 8.dp.roundToPx() else 0
            // The name over the time and the time beside the switch keep clear of it; the line under the time runs the
            // card's width, what it is at its start and the days at its end (under the switch), as long as both fit;
            // otherwise the days go on a line of their own under it. Every card is built the same way.
            val label = m[1].measure(Constraints(maxWidth = (room - tail).coerceAtLeast(0)))
            val timeWants = m[2].maxIntrinsicWidth(Constraints.Infinity)
            val pillBeside = pill.width > 0 && timeWants + gap + pill.width + tail <= room
            val time = m[2].measure(Constraints(maxWidth = (room - tail - if (pillBeside) pill.width + gap else 0).coerceAtLeast(0)))
            val lineWants = m[3].maxIntrinsicWidth(Constraints.Infinity)
            val daysWants = m[4].maxIntrinsicWidth(Constraints.Infinity)
            val beside = lineWants + gap + daysWants <= room
            val line = m[3].measure(Constraints(maxWidth = if (beside) lineWants else room))
            val days = m[4].measure(Constraints(maxWidth = room))
            val labelGap = if (label.height > 0) 1.dp.roundToPx() else 0
            val rowH = maxOf(time.height, toggle.height, if (pillBeside) pill.height else 0)
            val upper = label.height + labelGap + rowH
            val lower = if (beside) maxOf(line.height, days.height) else line.height + 4.dp.roundToPx() + days.height
            val pillBelow = if (pill.width > 0 && !pillBeside) pill.height else 0
            val stripGap = if (strip.height > 0) 8.dp.roundToPx() else 0
            val height = upper + lower + pillBelow + stripGap + strip.height + snoozeGap + snoozeStrip.height
            // (26 December 2026) The sky from the card's top to a little under its words, over the card's whole width; "Skip", where
            // it has a line of its own, stands over it too, and what the alarm is under both, on the card's glass.
            val under = upper + if (sky) pillBelow else 0
            val skyPart = if (sky) m[9].measure(Constraints.fixed(width + 34.dp.roundToPx(), 14.dp.roundToPx() + under + AlarmSky.STRIP_FOOT.dp.roundToPx())) else null
            layout(width, height) {
                skyPart?.place(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -14.dp.roundToPx() else -20.dp.roundToPx(), -14.dp.roundToPx(), zIndex = -1f)
                // (Beside the time, whole on the sky: at the card's middle it stood half on the sky and half on the glass.)
                check.placeRelative(0, ((if (sky) under else height) - check.height) / 2)
                label.placeRelative(lead, 0)
                val row = label.height + labelGap
                time.placeRelative(lead, row + (rowH - time.height) / 2)
                toggle.placeRelative(width - toggle.width, row + (rowH - toggle.height) / 2)
                if (pillBeside) pill.placeRelative(width - tail - pill.width, row + (rowH - pill.height) / 2)
                else if (pillBelow > 0) pill.placeRelative(width - pill.width, if (sky) upper else upper + lower)
                // (26 December 2026: under "Skip" where it has a line of its own; "Snoozed" was written over it.)
                val below = upper + lower + pillBelow + stripGap
                if (strip.height > 0) strip.placeRelative(lead, below)
                if (snoozeStrip.height > 0) snoozeStrip.placeRelative(lead, below + strip.height + snoozeGap)
                if (beside) {
                    line.placeRelative(lead, under + (lower - line.height) / 2)
                    days.placeRelative(width - days.width, under + (lower - days.height) / 2)
                } else {
                    line.placeRelative(lead, under)
                    days.placeRelative(lead, under + line.height + 4.dp.roundToPx())
                }
            }
        }
    }
}

/**
 * (26 December 2026) How strong the words of an alarm's card are, on its glass and on its sky, and how much of its night has
 * fallen: on, skipped (it is on, and rings again by itself), and off. Off, the words were at 0.45, under 3:1 on both.
 */
internal object AlarmCardDim {
    /** The switch's own way (Material's: 100 ms): the finger's answer first, then the night (SwitchFirstThenNightTest). */
    const val AFTER_SWITCH_MS = 100
    fun onGlass(on: Boolean, skipping: Boolean) = if (!on) 0.72f else if (skipping) 0.84f else 1f
    fun onSky(on: Boolean, skipping: Boolean) = if (!on) 0.62f else if (skipping) 0.84f else 1f
    fun night(on: Boolean, skipping: Boolean) = if (!on) 1f else if (skipping) 0.5f else 0f
}

/** The edge of a card whose head is a sky: the dark glass's in both themes (the light one's is white, a hard line round a night). */
private val SkyEdge = com.noor.app.ui.theme.NightColors.glassEdge

/** What stands over a card's sky, in its dark dress whatever the page's theme (as on the Moon's page). */
@Composable
private fun OnSky(sky: Boolean, content: @Composable () -> Unit) { if (sky) NoorTheme(com.noor.app.data.ThemeMode.DARK) { content() } else content() }

/**
 * (0.35) A small capsule on an alarm's card ("Skip", "Undo"): the accent's words on a faint wash of it, as quiet as a
 * chip in Samsung's and Apple's clocks; a touch target of the usual size around it. [said]: what TalkBack reads, when
 * the words alone do not say it ("Skip the ring of tomorrow at 4:27 AM").
 */
@Composable
private fun CardPill(text: String, said: String?, onClick: () -> Unit, /** Over the card's sky: white as the time, on a shade of the night with a fine rim (gold on the dusk had 2:1). */ sky: Boolean = false) {
    val c = NoorTheme.colors
    Box(
        Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(50)).background(if (sky) Color(0x4D0B1226) else c.goldText.copy(alpha = 0.14f))
            .then(if (sky) Modifier.border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50)) else Modifier)
            .clickable(role = Role.Button, onClick = withTick(onClick))
            .then(if (said != null && said.isNotEmpty()) Modifier.semantics { contentDescription = said } else Modifier)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold),
            color = if (sky) Color.White else c.goldText, maxLines = 1, softWrap = false)
    }
}

/** (0.35) "Skipped today · Rings again Wed 4:27 AM", under a skipped alarm's card, and Undo at its end. */
@Composable
private fun SkippedStrip(said: List<String>, onUndo: () -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.AlarmOff, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        FactsLine(said, FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium), c.textPrimary, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        CardPill(stringResource(R.string.r026_undo), null, onUndo)
    }
}

/**
 * (15 December 2026) "Snoozed · Rings again today 6:05 AM", under a snoozed alarm's card, and Dismiss at its end: what
 * the snoozed notification says and does, in the list too (Samsung's notification can be swiped away; the snooze then
 * still rings, and here it can still be stopped).
 */
@Composable
private fun SnoozedStrip(said: List<String>, onDismiss: () -> Unit) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().testTag("alarm_snoozed"), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Snooze, null, tint = c.goldText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        FactsLine(said, FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium), c.textPrimary, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        CardPill(stringResource(R.string.alarm_snooze_dismiss), null, onDismiss)
    }
}

/** (15 December 2026) What a snoozed alarm's card says: "Snoozed", and when it rings again ([ringsAgain]). */
@Composable
private fun snoozedLine(at: Long, zone: ZoneId, f: Formatter): List<String> {
    val now = minuteNow()
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    return listOf(stringResource(R.string.alarm_snoozed), ringsAgain(java.time.Instant.ofEpochMilli(at), now, zone, f) { id, arg -> res.getString(id, arg) })
}

/**
 * (0.35) What a skipped alarm's card says: which ring is skipped, by the day it rings ("Skipped today", "Skipped
 * tomorrow", "Skipped Wednesday"), and when it rings again ([next]: [ringsAgain]).
 */
@Composable
private fun skippedLine(skipped: PlannedAlarm, next: PlannedAlarm?, zone: ZoneId, f: Formatter): List<String> {
    val now = minuteNow()
    val day = skipped.at.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    val first = when (day) {
        today -> stringResource(R.string.alarm_skipped_today)
        today.plusDays(1) -> stringResource(R.string.alarm_skipped_tomorrow)
        else -> stringResource(R.string.alarm_skipped_on, f.weekday(day))
    }
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val again = next?.let { n -> ringsAgain(n.at, now, zone, f) { id, arg -> res.getString(id, arg) } }
    return listOfNotNull(first, again)
}

/**
 * (0.37) When a skipped alarm rings again, named as an alarm clock names it: "Rings again today 4:27 AM", "Rings again
 * tomorrow 4:27 AM", and by its weekday only two days or more ahead ("Rings again Thu 4:27 AM"). (Until 0.37 always
 * the weekday: a daily alarm skipped today said "Tuesday" on a Monday.) [string] gives a string resource with one
 * argument (the app's resources, in the app's language).
 */
internal fun ringsAgain(next: java.time.Instant, now: java.time.Instant, zone: ZoneId, f: Formatter, string: (Int, String) -> String): String {
    val day = next.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    val time = f.timeAt(next, zone).together()
    return when (day) {
        today -> string(R.string.alarm_rings_again_today, time)
        today.plusDays(1) -> string(R.string.alarm_rings_again_tomorrow, time)
        else -> string(R.string.alarm_rings_again, f.weekdayShort(day.dayOfWeek) + NBSP + time)
    }
}

/** (Journeys, 25 December 2026) By the countdown's own rule: in the last second before an alarm its page said "Alarm in 0 minutes". */
internal fun untilRing(now: java.time.Instant, at: java.time.Instant): java.time.Duration = com.noor.prayer.Countdowns.timeLeft(now, at)

/**
 * (0.35 bug hunt) The time now, again at the start of each minute while it is shown: what counts down to an alarm
 * ("Alarm in 8 h 42 min") follows the clock instead of the last time the list was worked out.
 */
@Composable
private fun minuteNow(): java.time.Instant {
    val now by androidx.compose.runtime.produceState(java.time.Instant.now()) {
        while (true) {
            val ms = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000L - ms % 60_000L + 50L)
            value = java.time.Instant.now()
        }
    }
    return now
}

/**
 * An alarm's days on its card, as Samsung writes them: "Every day", or the week's seven letters with the days it rings
 * on lit in the accent and the others faint. Read out as the days' names ("Mon–Fri").
 */
@Composable
private fun DayLetters(days: Int, f: Formatter) {
    val c = NoorTheme.colors
    val grow = limitedGrowth(1.15f)
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp * grow, letterSpacing = 0.sp)
    if (days == PrayerAlert.ALL_DAYS) { Text(stringResource(R.string.days_every), style = style.copy(fontWeight = FontWeight.Medium), color = c.goldText, maxLines = 1); return }
    val said = daysLabel(days, f)
    // (0.34 review) A language without one-letter days says them in words ("پیر–جمعہ").
    if (!hasLetters(f)) { Text(said, style = style.copy(fontWeight = FontWeight.Medium), color = c.goldText, maxLines = 1, overflow = TextOverflow.Ellipsis); return }
    // (Each letter's place grows with the letters, to the same limit.)
    val slot = minOf(androidx.compose.ui.platform.LocalDensity.current.fontScale, 1.15f).coerceAtLeast(1f)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = said }) {
        for (d in week(f)) {
            val on = days and (1 shl (d.value - 1)) != 0
            Box(Modifier.width(15.dp * slot), contentAlignment = Alignment.Center) {
                Text(letter(d, f), style = style.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) c.goldText else c.textMuted.copy(alpha = 0.75f), maxLines = 1)
            }
        }
    }
}

/**
 * (0.27 review) A heading kept on one line: from its size down to three quarters of it, the largest at which it fits
 * the width (at 1.3x text "Alarm in 8 h 42 min" would otherwise wrap); below that it wraps rather than being cut.
 * (26 December 2026) On one line it is as tall at every size, so nothing under it moves as its words come.
 */
@Composable
internal fun OneLineHeading(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = constraints.maxWidth
        val (size, whole, tall) = remember(text, style, room) {
            fun line(k: Float) = measurer.measure(text, style.copy(fontSize = style.fontSize * k), softWrap = false, maxLines = 1).size
            var k = 1f
            while (k > 0.76f && line(k).width > room) k -= 0.04f
            Triple(k, line(k).width <= room, line(1f).height)
        }
        Text(text, style = style.copy(fontSize = style.fontSize * size, lineHeight = if (whole) style.lineHeight else style.lineHeight * size), color = color,
            modifier = Modifier.heightIn(min = with(androidx.compose.ui.platform.LocalDensity.current) { tall.toDp() }).semantics { heading() })
    }
}

/**
 * (10 December 2026) The suggestions of the empty Alarms tab. A suggestion opens the editor through the alarm route's
 * id: -1 is the first, -2 the second, and so on (saved alarms are 1..[PrayerAlarm.MAX], 0 a new one).
 */
internal object AlarmPresets {
    val ALL = listOf(
        PrayerAlarm(PrayerAlarm.MAX, Prayer.FAJR, 30, after = false),
        PrayerAlarm(PrayerAlarm.MAX, Prayer.FAJR, 15, after = false),
        PrayerAlarm(PrayerAlarm.MAX, Prayer.DHUHR, 15, after = false),
    )
    /** (26 December 2026) Those not among [alarms], by their place in [ALL]. */
    fun left(alarms: List<PrayerAlarm>): List<Int> = ALL.indices.filter { i -> alarms.none { it.prayer == ALL[i].prayer && it.minutes == ALL[i].minutes && it.after == ALL[i].after } }
    fun idOf(index: Int) = -(index + 1)
    fun of(id: Int): PrayerAlarm? = if (id <= REMINDER) Prayer.entries.getOrNull(REMINDER - id)?.let { PrayerAlarm(PrayerAlarm.MAX, it, 15, after = false, sound = AlarmSound.NOTIFICATION) }
        else if (id < 0) ALL.getOrNull(-id - 1) else null
    /** (26 December 2026) "Reminder before", from [prayer]'s own page: the number that opens the editor with a new alarm 15 minutes before it, as a notification only. */
    fun reminder(prayer: Prayer): Int = REMINDER - prayer.ordinal
    private const val REMINDER = -100
}
