package com.noor.app.ui.adhan

import androidx.activity.compose.rememberLauncherForActivityResult
import com.noor.app.ui.components.uiWords
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.alerts.CustomSound
import com.noor.alerts.CustomSounds
import com.noor.alerts.SoundLibrary
import com.noor.app.R
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsItem
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.SoundIds

/**
 * The Adhan's voices (0.16; 0.18 the owner's final five): Makkah, Madinah, Al-Quds, Egypt and Dubai, and Random.
 * [libraryId]: Noor's licensed recording of that voice, when the library has one; otherwise the user adds one (a
 * recording they have the right to use), kept on their phone only, under the voice's name.
 */
internal enum class ClockVoice(val label: Int, val libraryId: String, val names: List<String>) {
    MAKKAH(R.string.voice_makkah, VOICE_LIBRARY_IDS[0], listOf("Makkah", "مكة")),
    MADINAH(R.string.voice_madinah, VOICE_LIBRARY_IDS[1], listOf("Madinah", "المدينة")),
    ALQUDS(R.string.voice_alquds, VOICE_LIBRARY_IDS[2], listOf("Al-Quds", "القدس")),
    EGYPT(R.string.voice_egypt, VOICE_LIBRARY_IDS[3], listOf("Egypt", "مصر")),
    DUBAI(R.string.voice_dubai, VOICE_LIBRARY_IDS[4], listOf("Dubai", "دبي")),
}

/**
 * The user's sound that stands for [this] voice (one they added under its name), if any, while [lib] has no recording
 * of the voice. (0.27: Al-Quds, which waited for the user's own until then, has Minhad's recording now: a recording the
 * user added under its name is then one of their sounds like any other, listed under My sounds and played as chosen.)
 */
internal fun ClockVoice.ownSound(lib: SoundLibrary, custom: List<CustomSound>) =
    if (lib.byId(libraryId) != null) null else custom.firstOrNull { it.name.trim() in names }

/**
 * 0.18: the user's Fajr recording of this voice ("Dubai Fajr", "دبي الفجر"), played at Fajr instead of [ownSound];
 * likewise only while [lib] has no recording of the voice (whose own Fajr Adhan then plays).
 */
internal fun ClockVoice.ownFajr(lib: SoundLibrary, custom: List<CustomSound>) = if (lib.byId(libraryId) != null) null else custom.firstOrNull { c ->
    val n = c.name.trim().lowercase()
    names.any { v -> v.lowercase().let { b -> n == "$b fajr" || n == "$b (fajr)" || n == "$b الفجر" || n == "$b (الفجر)" } }
}

/** The recording a voice plays at Fajr: its own Fajr recording (Noor's or the user's) when there is one. */
internal fun fajrOf(id: String, vm: AdhanViewModel, custom: List<CustomSound>): String = fajrSound(id, vm.library, custom)

/** The sound that plays for this voice: Noor's recording, or the user's own; null when there is neither yet. */
internal fun ClockVoice.soundId(vm: AdhanViewModel, custom: List<CustomSound>): String? =
    libraryId.takeIf { vm.library.byId(it) != null } ?: ownSound(vm.library, custom)?.id

/** Which voice [id] is (a voice's Fajr recording counts as the voice). */
internal fun voiceOf(id: String?, vm: AdhanViewModel, custom: List<CustomSound>): ClockVoice? =
    ClockVoice.entries.firstOrNull { v -> v.soundId(vm, custom).let { it != null && (it == id || it + "_fajr" == id) } || (id != null && v.ownFajr(vm.library, custom)?.id == id) }

/** A voice's name for a sound id: a voice's, a sound effect's, or one of the user's sounds'. */
@Composable
internal fun voiceName(id: String?, vm: AdhanViewModel, custom: List<CustomSound>, ar: Boolean): String? = when {
    id == null -> null
    id == SoundIds.RANDOM -> stringResource(R.string.voice_random)
    else -> voiceOf(id, vm, custom)?.let { stringResource(it.label) } ?: vm.library.byId(id)?.let { soundTitle(it, ar) } ?: custom.firstOrNull { it.id == id }?.name
}

/** The voice every prayer that calls the Adhan shares (Fajr's own recording counted as its voice), or null if they differ. */
internal fun sharedVoice(a: AlertSettings, vm: AdhanViewModel, custom: List<CustomSound>): String? {
    // (Fajr on a Fajr Adhan of another voice, kept because the shared voice has none, does not make the voices "mixed".)
    val ids = Prayer.entries.filter { it != Prayer.SHURUQ && a.alert(it).mode in VOICE_MODES }
        .filterNot { p -> p == Prayer.FAJR && vm.library.byId(a.alert(p).soundId)?.fajr == true }.map { p ->
        val id = a.alert(p).soundId
        voiceOf(id, vm, custom)?.soundId(vm, custom) ?: id
    }.distinct()
    return ids.singleOrNull()
}

/**
 * What a prayer plays, chosen in one place (0.26; 0.27 the picker shared with the alarms, [SoundPicker]). [target]:
 * that prayer; null: every prayer at once (sunrise keeps its own). A touch on a row chooses it and plays it as it will
 * sound; the playing row opens to its player. Sunrise, which has no Adhan, has no Adhan part.
 */
@Composable
fun VoiceScreen(contentPadding: PaddingValues, target: Prayer?, onBack: () -> Unit, vm: AdhanViewModel = viewModel()) {
    val s = vm.settings.collectAsStateWithLifecycle().value ?: return
    val alerts = s.alerts
    val custom by vm.custom.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = Formatter(ar, s.numerals, s.timeFormat, uiw)
    val lib = vm.library
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    // (0.26 review: a voice chosen for every prayer over prayers that differed says so, with Undo.)
    if (target == null) EveryPrayerUndo(vm, snackbar) { f.prayerName(it) }
    StopPreviewOnLeave(vm)

    val current: Plays? = if (target != null) playsOf(target, alerts.alert(target), lib, custom) else heardPlays(alerts, lib, custom)
    val title = if (target == null) stringResource(R.string.a026_sound_for_all) else stringResource(R.string.a026_sound_for, f.prayerName(target))
    // (Heard at the prayer's own volume; for every prayer, Dhuhr's.)
    val volume = alerts.alert(target ?: Prayer.DHUHR).volumePercent
    val parts = PickerParts(phone = false, adhan = target != Prayer.SHURUQ, fajrChoice = target == null || target == Prayer.FAJR,
        fajrHeard = target == Prayer.FAJR, notification = true)

    NoorPage(title, contentPadding, onBack = onBack,
        floating = { NoorSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(contentPadding)) }) {
        SoundPicker(vm, current, parts, volume, custom, f, ar, fajrDefault = true,
            onChoose = { vm.choose(target, it) },
            onImport = { uris, voice -> if (voice == null) uris.forEach { vm.importSound(it, forPrayer = target) } else vm.importVoice(uris, voice, target) })
    }
}
