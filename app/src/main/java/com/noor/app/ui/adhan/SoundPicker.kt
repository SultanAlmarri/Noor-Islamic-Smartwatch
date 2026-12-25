package com.noor.app.ui.adhan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import com.noor.app.ui.components.launchSafely
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.alerts.CustomSound
import com.noor.alerts.CustomSounds
import com.noor.app.R
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.SoundIds
import java.time.Duration
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.alive.glideStop
import com.noor.app.ui.components.alive.glidingPane
import com.noor.app.ui.components.alive.rememberGlidingChoice
import com.noor.app.ui.components.feel
import com.noor.app.ui.components.withFeel

/**
 * Which parts a sound picker shows (0.27: one picker for a prayer, every prayer, and an alarm). [phone]: the phone's
 * alarm sound, its ringtone and a notification only (alarms). [adhan]: the voices (not for sunrise). [fajrChoice]: a
 * voice that has a Fajr recording shows "Adhan | Fajr Adhan" on its row (every prayer, Fajr, an alarm: where the choice
 * means something; at Dhuhr only the usual Adhan can play). [fajrHeard]: the row itself plays the version its control
 * shows (Fajr, an alarm); for every prayer the row plays the usual Adhan, which four of the five prayers play, and the
 * control's own touch plays its version. [notification]: a notification, with the phone's sound or silent (prayers).
 */
internal class PickerParts(val phone: Boolean, val adhan: Boolean, val fajrChoice: Boolean, val fajrHeard: Boolean, val notification: Boolean)

/**
 * The sound picker (0.27; the owner, 28 November 2026: "It should be for like adhan, full, opening only. And then for
 * the sounds, full, short, like that. Like each individual one, you can select like a switch"). One list, the same for
 * a prayer and an alarm, in parts, each with what it needs and nothing more:
 * - **Adhan**: Whole Adhan | Opening only, then the voices, each with how long it is, and Random. A voice with a Fajr
 *   recording has "Adhan | Fajr Adhan" on its row ([PickerParts.fajrChoice]).
 * - **Alert sounds**: Full | Short (when any has a short version), the sounds read from the library, and Random.
 * - **Notification only** (prayers) or **Phone** (alarms).
 * - **My sounds**: the user's recordings, a voice to add, Import; Edit deletes, after saying what that changes.
 * A part's switch applies to the row chosen in it, and to the next row chosen there. A touch on a row chooses it and
 * plays it as it will sound; the playing row opens a progress bar that can be dragged, with the time gone and the
 * length; its round button holds and plays on (the owner: "I can move, and I can pause it, and continue playing it").
 * One sound at a time; leaving the page stops it ([StopPreviewOnLeave] in the page).
 */
@Composable
internal fun SoundPicker(
    vm: AdhanViewModel, current: Plays?, parts: PickerParts, volume: Int, custom: List<CustomSound>, f: Formatter, ar: Boolean,
    /** The voice of a Fajr control not yet touched: its Fajr Adhan (Fajr, every prayer) or its usual one. */
    fajrDefault: Boolean,
    onChoose: (Plays) -> Unit,
    /** Files picked to add: [voice] the voice they are a recording of ("Al-Quds"), or null for any sound of the user's. */
    onImport: (uris: List<Uri>, voice: String?) -> Unit,
) {
    val lib = vm.library
    val player by vm.playerState.collectAsStateWithLifecycle()
    var opening by rememberSaveable(current) { mutableStateOf((current as? Plays.Adhan)?.opening ?: false) }
    var short by rememberSaveable(current) { mutableStateOf((current as? Plays.Effect)?.short ?: false) }
    // (A voice's Fajr control as last touched, for the rows not chosen; the chosen row shows what is chosen.)
    val fajrPicks = remember { mutableStateMapOf<String, Boolean>() }
    fun fajrOf(voice: String): Boolean = (current as? Plays.Adhan)?.takeIf { it.voice == voice }?.fajr ?: fajrPicks[voice] ?: fajrDefault
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = com.noor.app.ui.components.rememberSingleLauncher(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val name = adding
        if (uris.isNotEmpty() && name != null) onImport(uris, name.ifEmpty { null })
        adding = null
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CustomSound?>(null) }

    /** Whether [p] is the sound loaded in the player, and the player's state then. */
    fun loaded(p: Plays, fajrApplies: Boolean): PlayerState? = player?.takeIf { it.key == vm.keyOf(p, fajrApplies) }
    /** A row touched: chosen, and played from its start (if it was playing already, it plays on; chosen and loaded, held or played on). */
    fun tap(p: Plays, chosen: Boolean, fajrApplies: Boolean) {
        if (!chosen) onChoose(p)
        val l = loaded(p, fajrApplies)
        if (!chosen && l != null && l.playing) return
        vm.listen(p, fajrApplies, volume)
    }

    // ---- The phone's own (alarms) ----
    if (parts.phone) PickerSection(stringResource(R.string.alarm_sounds_phone)) {
        listOf(Plays.PhoneAlarm to R.string.alarm_sound_phone, Plays.Ringtone to R.string.alarm_sound_ringtone).forEach { (p, name) ->
            PickRow(stringResource(name), null, current == p, loaded(p, false), f, onTap = { tap(p, current == p, false) },
                onButton = { vm.listen(p, false, volume) }, onSeek = vm::seekPreview)
            SettingsDivider()
        }
        PickRow(stringResource(R.string.alarm_sound_notification), null, current == Plays.Notification, null, f,
            onTap = { vm.stopPreview(); if (current != Plays.Notification) onChoose(Plays.Notification) })
    }

    // ---- The Adhan ----
    if (parts.adhan) PickerSection(stringResource(R.string.adhan_mode_adhan)) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
            Segmented(listOf(false to stringResource(R.string.a026_whole), true to stringResource(R.string.a026_opening)), opening, { o ->
                opening = o
                vm.stopPreview()
                // (The user's own recording of a voice has no opening of its own: it plays whole.)
                (current as? Plays.Adhan)?.let { if (!SoundIds.isCustom(it.voice)) onChoose(it.copy(opening = o)) }
            })
        }
        ClockVoice.entries.mapNotNull { v -> v.soundId(vm, custom)?.let { v to it } }.forEach { (v, id) ->
            SettingsDivider()
            val chosen = (current as? Plays.Adhan)?.voice == id
            val hasFajr = parts.fajrChoice && hasFajrVersion(id, lib, custom)
            val fajr = if (hasFajr) fajrOf(id) else true
            val choice = Plays.Adhan(id, opening && !SoundIds.isCustom(id), fajr)
            // (What the row plays: its Fajr version only where the row is for Fajr.)
            val heardFajr = parts.fajrHeard
            val len = soundSeconds(vm, custom, if (heardFajr) choice.recording(true, lib, custom) else id, choice.opening)
            val here = loaded(choice, heardFajr) ?: if (hasFajr) loaded(choice.copy(fajr = !fajr), heardFajr) else null
            // (0.27 review: "At Fajr  Adhan | Fajr Adhan" under all five voices made a dense block: it is shown under the
            // voice chosen, and under the one being heard, so a voice can be tried in both versions before it is chosen.)
            val showFajr = hasFajr && (chosen || here != null)
            PickRow(stringResource(v.label), len?.let { f.duration(it.coerceAtLeast(1.0)) }, chosen, loaded(choice, heardFajr), f,
                onTap = { tap(choice, chosen, heardFajr) }, onButton = { vm.listen(choice, heardFajr, volume) }, onSeek = vm::seekPreview,
                under = if (!showFajr) null else { {
                    // (0.27, the owner: "put a switch to switch between Fajr and the normal one. But do it in a good way":
                    // named for what each plays, the usual Adhan or the Fajr Adhan; a touch chooses it and plays it.)
                    // (For every prayer, "At Fajr" before it: there it chooses what Fajr alone plays.)
                    // (With large text the control goes under the words when the two do not fit side by side.)
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically) {
                        if (!parts.fajrHeard) Text(stringResource(R.string.a027_at_fajr), style = FootnoteStyle, color = NoorTheme.colors.textSecondary,
                            maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 8.dp))
                        SmallSegmented(listOf(false to stringResource(R.string.adhan_mode_adhan), true to stringResource(R.string.a026_fajr_adhan)), fajr, { v2 ->
                            fajrPicks[id] = v2
                            val c2 = choice.copy(fajr = v2)
                            if (c2 != current) onChoose(c2)
                            vm.listen(c2, true, volume)
                        })
                    }
                } })
        }
        SettingsDivider()
        val random = Plays.Adhan(SoundIds.RANDOM, opening)
        PickRow(stringResource(R.string.voice_random), null, (current as? Plays.Adhan)?.voice == SoundIds.RANDOM, null, f,
            onTap = { vm.stopPreview(); if ((current as? Plays.Adhan)?.voice != SoundIds.RANDOM) onChoose(random) }, sign = Icons.Rounded.Shuffle)
    }

    // ---- Alert sounds ----
    val sounds = lib.sounds
    if (sounds.isNotEmpty()) PickerSection(stringResource(R.string.adhan_cat_sounds)) {
        // (Full | Short only when there is a short version to choose.)
        val anyShort = sounds.any { it.shortFile != null }
        if (anyShort) Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
            Segmented(listOf(false to stringResource(R.string.alarm_length_full), true to stringResource(R.string.alarm_length_short)), short, { s ->
                short = s
                vm.stopPreview()
                (current as? Plays.Effect)?.let { onChoose(it.copy(short = s)) }
            })
        }
        sounds.forEachIndexed { i, e ->
            if (i > 0 || anyShort) SettingsDivider()
            val choice = Plays.Effect(e.id, short && e.shortFile != null)
            val chosen = (current as? Plays.Effect)?.id == e.id
            val len = if (choice.short) e.shortSeconds ?: e.seconds else e.seconds
            PickRow(soundTitle(e, ar), len.takeIf { it > 0 }?.let { f.duration(it.coerceAtLeast(1.0)) }, chosen, loaded(choice, false), f,
                onTap = { tap(choice, chosen, false) }, onButton = { vm.listen(choice, false, volume) }, onSeek = vm::seekPreview)
        }
        SettingsDivider()
        val random = Plays.Effect(SoundIds.RANDOM_SOUND, short)
        PickRow(stringResource(R.string.voice_random), null, (current as? Plays.Effect)?.id == SoundIds.RANDOM_SOUND, null, f,
            onTap = { vm.stopPreview(); if ((current as? Plays.Effect)?.id != SoundIds.RANDOM_SOUND) onChoose(random) }, sign = Icons.Rounded.Shuffle)
    }

    // ---- A notification only (prayers) ----
    if (parts.notification) PickerSection(stringResource(R.string.a026_notification_only)) {
        PickRow(stringResource(R.string.a026_notification_sound), null, current == Plays.Notification, loaded(Plays.Notification, false), f,
            onTap = { tap(Plays.Notification, current == Plays.Notification, false) }, onButton = { vm.listen(Plays.Notification, false, volume) }, onSeek = vm::seekPreview)
        SettingsDivider()
        PickRow(stringResource(R.string.a026_silent), null, current == Plays.Silent, null, f,
            onTap = { vm.stopPreview(); if (current != Plays.Silent) onChoose(Plays.Silent) })
    }

    // ---- My sounds ----
    val voiceOwn = ClockVoice.entries.flatMap { listOfNotNull(it.ownSound(lib, custom)?.id, it.ownFajr(lib, custom)?.id) }.toSet()
    // (Editing, every recording the user added is listed, a voice's too, so that any of them can be deleted.)
    val mine = if (editing) custom else custom.filter { it.id !in voiceOwn }
    // (A voice of the owner's to add a recording of: for the prayers, where it becomes that voice for them.)
    val missing = if (!parts.adhan || parts.phone || editing) emptyList() else ClockVoice.entries.filter { it.soundId(vm, custom) == null }
    if (custom.isEmpty() && editing) editing = false
    PickerSection(stringResource(R.string.adhan_my_sounds), action = if (custom.isEmpty()) null else
        (stringResource(if (editing) R.string.a027_done else R.string.a027_edit) to { vm.stopPreview(); editing = !editing })) {
        var first = true
        fun gap() { first = false }
        missing.forEach { v ->
            if (!first) SettingsDivider()
            SettingsItem(Icons.Rounded.Add, stringResource(R.string.voice_add_named, stringResource(v.label)), null,
                onClick = { adding = v.names[0]; picker.launchSafely(CustomSounds.PICKER_TYPES) })
            gap()
        }
        mine.forEach { cs ->
            if (!first) SettingsDivider()
            val choice = Plays.Own(cs.id)
            val chosen = current == choice
            if (editing) DeleteRow(cs.name, cs.seconds.takeIf { it > 0 }?.let { f.duration(it.coerceAtLeast(1.0)) }) { deleting = cs }
            else PickRow(cs.name, cs.seconds.takeIf { it > 0 }?.let { f.duration(it.coerceAtLeast(1.0)) }, chosen, loaded(choice, false), f,
                onTap = { tap(choice, chosen, false) }, onButton = { vm.listen(choice, false, volume) }, onSeek = vm::seekPreview)
            gap()
        }
        if (!editing) {
            if (!first) SettingsDivider()
            SettingsItem(Icons.Rounded.Add, stringResource(R.string.adhan_import), null, onClick = { adding = ""; picker.launchSafely(CustomSounds.PICKER_TYPES) })
        }
    }

    deleting?.let { cs -> DeleteSoundDialog(cs, vm, f, ar, onDone = { deleting = null }) }
}

/** How long [id] plays (seconds): a library recording whole or [opening]; one of the user's; null when not known. */
internal fun soundSeconds(vm: AdhanViewModel, custom: List<CustomSound>, id: String, opening: Boolean): Double? =
    if (SoundIds.isCustom(id)) custom.firstOrNull { it.id == id }?.seconds?.takeIf { it > 0 }
    else vm.library.byId(id)?.let { e -> if (opening && e.shortSeconds != null || !e.hasFullRecording) e.shortSeconds else e.seconds }?.takeIf { it > 0 }

/**
 * A part of the picker: its name over its card, and (My sounds) one quiet word at the end of the name's line that acts
 * (Edit, Done), as a list on an iPhone has.
 */
@Composable
private fun PickerSection(title: String, action: Pair<String, () -> Unit>? = null, content: @Composable () -> Unit) {
    if (action == null) { SettingsSection(title) { content() }; return }
    val c = NoorTheme.colors
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            SectionHeader(title, Modifier.weight(1f))
            Box(
                Modifier.padding(end = 4.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = withTick(action.second))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(action.first, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp * limitedGrowth(1.2f), fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
                    color = c.goldText, maxLines = 1)
            }
        }
        SettingsSection("") { content() }
    }
}

/**
 * One sound of the picker: a gold check when chosen, its name, how long it is ("3:12", "12 s"), what [under] adds (a
 * voice's Fajr control), and its round button: ▶, or ❚❚ while it plays. While it is the sound loaded ([state]) the row
 * opens downwards to the player: the time gone, a progress bar to drag, the length. [sign]: in place of the button, a
 * sign (Random's shuffle: nothing to hear until it has chosen).
 */
@Composable
private fun PickRow(
    title: String, detail: String?, chosen: Boolean, state: PlayerState?, f: Formatter,
    onTap: () -> Unit, onButton: (() -> Unit)? = null, onSeek: (Int) -> Unit = {},
    sign: ImageVector? = null, under: (@Composable () -> Unit)? = null,
) {
    val c = NoorTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.RadioButton, onClick = withFeel(Feel.TICK, onTap)).semantics { selected = chosen }
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (chosen) Icon(Icons.Rounded.Check, null, tint = c.gold, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = if (chosen) c.goldText else c.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
                if (detail != null) Text(detail, style = FootnoteStyle.merge(com.noor.app.ui.theme.Tabular), color = c.textSecondary, maxLines = 1)
                under?.invoke()
            }
            when {
                onButton != null -> { Spacer(Modifier.width(8.dp)); PlayButton(state?.playing == true, onButton) }
                sign != null -> { Spacer(Modifier.width(8.dp)); Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(sign, null, tint = c.textSecondary, modifier = Modifier.size(22.dp)) } }
            }
        }
        AnimatedVisibility(state != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            val s = state ?: return@AnimatedVisibility
            Scrubber(s, f, onSeek)
        }
    }
}

/** ▶ to play, ❚❚ while it plays (0.27: a press holds it; ▶ again plays on from there). */
@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val label = stringResource(if (playing) R.string.a027_pause else R.string.adhan_preview)
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = withTick(onClick)).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (playing) c.goldFill else c.gold.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = if (playing) c.onGold else c.gold, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * The player under the playing row (0.27): the time gone at its start, the progress bar (drag it to move through the
 * sound), the length at its end, in the user's digits ("0:12", "3:05"). Calm: no other control; the row's own button
 * holds and plays on. Mirrored in Arabic, as the slider is.
 *
 * (25 December 2026) The bar is the sound itself: its own loudness from start to end ([SoundShape]), gold as far as it has
 * been heard. Until that has been read from the file it is the plain line, which then grows into it, once.
 */
@Composable
private fun Scrubber(s: PlayerState, f: Formatter, onSeek: (Int) -> Unit) {
    val c = NoorTheme.colors
    var dragging by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(0f) }
    val total = s.durationMs.coerceAtLeast(0)
    val pos = if (dragging) at else s.positionMs.toFloat().coerceIn(0f, total.toFloat())
    val style = MaterialTheme.typography.labelMedium.merge(com.noor.app.ui.theme.Tabular).copy(fontSize = 12.sp, letterSpacing = 0.sp)
    fun clock(ms: Float) = f.countdown(Duration.ofMillis(ms.toLong()))
    val grown = androidx.compose.animation.core.animateFloatAsState(if (s.shape != null) 1f else 0f,
        if (com.noor.app.ui.components.LocalAmbientMotion.current) androidx.compose.animation.core.tween(com.noor.app.ui.components.NoorMotion.Standard, easing = com.noor.app.ui.components.NoorMotion.Ease)
        else androidx.compose.animation.core.snap(), label = "wave")
    Row(Modifier.fillMaxWidth().padding(start = 50.dp, end = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(clock(pos), style = style, color = c.textSecondary, maxLines = 1, modifier = Modifier.widthIn(min = 34.dp))
        Spacer(Modifier.width(8.dp))
        NoorSlider(pos, { v -> dragging = true; at = v }, 0f..total.coerceAtLeast(1).toFloat(), stringResource(R.string.a027_position),
            Modifier.weight(1f), onValueChangeFinished = { onSeek(at.toInt()); dragging = false }, small = true, wave = s.shape, grown = { grown.value })
        Spacer(Modifier.width(8.dp))
        Text(if (total > 0) clock(total.toFloat()) else "", style = style, color = c.textSecondary, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 34.dp))
    }
}

/** One of the user's recordings while My sounds is being edited: the red sign to delete it, its name and length. */
@Composable
private fun DeleteRow(title: String, detail: String?, onDelete: () -> Unit) {
    val c = NoorTheme.colors
    val label = stringResource(R.string.adhan_delete)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClickLabel = label, onClick = withTick(onDelete))
            .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.RemoveCircle, label, tint = c.danger, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = FootnoteStyle.merge(com.noor.app.ui.theme.Tabular), color = c.textSecondary, maxLines = 1)
        }
    }
}

/**
 * Deleting one of the user's recordings (0.27; the owner: "I want a way to remove some of my imported sounds"): asked
 * first, with what it changes: the prayers that play it go back to the Adhan (sunrise to an alert sound), the alarms
 * that ring with it to the phone's alarm sound. Once deleted, a line says so.
 */
@Composable
internal fun DeleteSoundDialog(cs: CustomSound, vm: AdhanViewModel, f: Formatter, ar: Boolean, onDone: () -> Unit) {
    val c = NoorTheme.colors
    val users = vm.usersOf(cs.id)
    val alarms = vm.alarmsUsing(cs.id)
    val prayers = users.filter { it != Prayer.SHURUQ }
    val lines = listOfNotNull(
        if (prayers.isNotEmpty()) stringResource(R.string.a027_delete_prayers, prayers.joinToString(if (ar) "، " else ", ") { f.prayerName(it) }) else null,
        if (Prayer.SHURUQ in users) stringResource(R.string.a027_delete_sunrise) else null,
        if (alarms > 0) pluralStringResource(R.plurals.a027_delete_alarms, alarms, f.number(alarms)) else null,
    )
    // (Every word read here, in the page's language, before the dialog's own window is made.)
    val title = stringResource(R.string.adhan_delete_confirm, cs.name)
    val delete = stringResource(R.string.adhan_delete)
    val cancel = stringResource(R.string.cancel)
    AlertDialog(
        onDismissRequest = onDone, containerColor = c.surface, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = if (lines.isEmpty()) null else { { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { lines.forEach { Text(it) } } } },
        confirmButton = { TextButton(onClick = { vm.deleteSound(cs.id); onDone() }) { Text(delete, color = c.danger) } },
        dismissButton = { TextButton(onClick = onDone) { Text(cancel, color = c.textSecondary) } },
    )
}

/**
 * A small two-way control on a row (0.27: a voice's "Adhan | Fajr Adhan"), drawn as the app's segmented control
 * ([SegmentedColors]) at a row's scale: 32 dp high, its words at 13 sp.
 */
@Composable
internal fun <T> SmallSegmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val grow = limitedGrowth(1.15f)
    val glide = rememberGlidingChoice(selected)
    val r = 8.dp
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(SegmentedColors.track(c)).padding(2.dp)
        .glidingPane(glide) { drawRoundRect(SegmentedColors.thumb(c), it.topLeft, it.size, CornerRadius(r.toPx())) }) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.glideStop(glide, value, SegmentedColors.label(c), SegmentedColors.selectedLabel(c)).heightIn(min = 32.dp).clip(RoundedCornerShape(r))
                    .clickable(role = Role.RadioButton) {
                        if (!on) haptics.feel(Feel.TICK)
                        onSelect(value)
                    }
                    .semantics { this.selected = on }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp * grow, letterSpacing = 0.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (on) SegmentedColors.selectedLabel(c) else SegmentedColors.label(c), maxLines = 1, softWrap = false)
            }
        }
    }
}
