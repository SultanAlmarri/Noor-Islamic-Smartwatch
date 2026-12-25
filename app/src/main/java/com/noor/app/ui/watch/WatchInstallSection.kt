package com.noor.app.ui.watch

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.data.WatchSetupState
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTile
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.watchinstall.CarriedWatchApp
import com.noor.app.watchinstall.HostPort
import com.noor.app.watchinstall.WifiInstaller
import com.noor.prayer.WatchReport
import com.noor.prayer.WatchUpdate
import kotlinx.coroutines.delay

/*
 * (0.35) "Install on watch" and "Update watch" on the Watch page (builds from GitHub only): the owner's "one button and
 * it's done", as close as Android allows without Google Play. Kept in this file, apart from the page (WatchScreen.kt),
 * which calls it in one line.
 */

/** A watch whose Minhad is older and takes its updates from the phone over Bluetooth. [alone]: the only watch there is. */
internal data class BluetoothOffer(val nodeId: String, val watchName: String, val report: WatchReport, val alone: Boolean = true)

/** The install over Wi-Fi: [update] when the watch has a Minhad too old to take updates over Bluetooth ([watchVersion]). */
internal data class WifiOffer(val update: Boolean, val watchVersion: String?)

internal data class InstallOffers(val bluetooth: List<BluetoothOffer>, val wifi: WifiOffer?) {
    companion object {
        val NONE = InstallOffers(emptyList(), null)

        /** What the page offers for [state], the phone carrying [carried] ([WatchUpdate.offer] for each watch). */
        fun of(state: WatchSetupState?, carried: CarriedWatchApp?): InstallOffers {
            if (state == null || carried == null) return NONE
            val known = (state.connected.map { it.id to it.name } + state.withNoor.filter { id -> state.connected.none { it.id == id } }.map { it to "" }).distinctBy { it.first }
            if (state.wearUnavailable || known.isEmpty()) return InstallOffers(emptyList(), WifiOffer(update = false, watchVersion = null))
            val bt = mutableListOf<BluetoothOffer>()
            var wifi: WifiOffer? = null
            for ((id, name) in known) {
                val has = id in state.withNoor
                val r = state.reports[id]
                when (WatchUpdate.offer(has, r?.appVersionCode, r?.updateLevel, carried.versionCode)) {
                    WatchUpdate.Offer.BLUETOOTH -> bt += BluetoothOffer(id, name, r!!, alone = known.size == 1)
                    // (A watch out of reach without Minhad is not listed; one in reach without it is installed over Wi-Fi.)
                    WatchUpdate.Offer.WIFI -> if (has || state.connected.any { it.id == id }) wifi = wifi ?: WifiOffer(has, r?.appVersionName)
                    WatchUpdate.Offer.NONE -> {}
                }
            }
            return InstallOffers(bt, wifi)
        }
    }
}

/** The section of the Watch page: nothing at all when there is nothing to install or update. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchInstallSection(state: WatchSetupState?, f: Formatter, openGuide: () -> Unit) {
    val vm: WatchInstallViewModel = viewModel()
    val carried by vm.carried.collectAsStateWithLifecycle()
    val fromFile by vm.fromFile.collectAsStateWithLifecycle()
    val wrongFile by vm.wrongFile.collectAsStateWithLifecycle()
    val paired by vm.paired.collectAsStateWithLifecycle()
    if (vm.fromPlay) return
    // (A phone app that carries no watch app: the user downloads Noor-watch.apk and chooses it, with Android's own file
    // picker: no storage permission.)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pick) }
    val choose = { runCatching { pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }; Unit }
    val app = carried
    if (app == null) {
        if (fromFile && state != null) WatchFileCard(null, wrongFile, f, choose)
        return
    }
    val offers = InstallOffers.of(state, app)
    if (fromFile && offers.bluetooth.isEmpty() && offers.wifi == null && state != null) WatchFileCard(app, wrongFile, f, choose)
    val sends by vm.sends.collectAsStateWithLifecycle()
    val wifi by vm.wifi.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(false) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }

    // Paired over Wi-Fi before: look for the watch there while an update is offered, so the tap can take the quiet way.
    if (paired && offers.bluetooth.any { it.alone }) DisposableEffect(Unit) { vm.startFinding(); onDispose { vm.stopFinding() } }
    for (o in offers.bluetooth) WatchUpdateCard(o, app, sends[o.nodeId], f, now, onUpdate = { vm.update(o.nodeId, quietly = o.alone) }, onShow = { vm.showOnWatch(o.nodeId) })
    offers.wifi?.let { w -> WifiInstallCard(w, app, f, oldPhone = Build.VERSION.SDK_INT < 31, onOpen = { sheet = true }, onGuide = openGuide) }

    if (sheet) {
        DisposableEffect(Unit) { vm.startFinding(); onDispose { vm.stopFinding() } }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NoorSheet({ sheet = false; vm.resetWifi() }, sheetState) {
            WifiInstallContent(wifi, f, paired, onInstall = vm::installOverWifi, onRetry = vm::resetWifi, onGuide = { sheet = false; openGuide() },
                onClose = { sheet = false; vm.resetWifi() })
        }
    }
}

/**
 * The watch app from a file: what to download and a button to choose it ([chosen] null), or, once the watch has the
 * version chosen, that it is up to date and a way to choose a newer file. [wrong]: the last file was not Minhad's watch app.
 */
@Composable
internal fun WatchFileCard(chosen: CarriedWatchApp?, wrong: Boolean, f: Formatter, onChoose: () -> Unit) {
    val body = when {
        wrong -> stringResource(R.string.wi_file_wrong)
        chosen == null -> stringResource(R.string.wi_file_body)
        else -> stringResource(R.string.wi_file_current, f.digits(chosen.versionName))
    }
    InstallCard(Icons.Rounded.SystemUpdate, stringResource(R.string.wi_file_title), body) {
        Spacer(Modifier.height(14.dp))
        NoorButton(stringResource(if (chosen == null) R.string.wi_file_button else R.string.wi_file_again), onChoose, Modifier.fillMaxWidth(),
            kind = if (chosen == null) ButtonKind.Filled else ButtonKind.Tonal)
    }
}

/** A card of the section: the sign, the title, a line, and what can be done. */
@Composable
private fun InstallCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, content: @Composable () -> Unit) {
    val c = NoorTheme.colors
    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
        }
        if (body.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        content()
    }
}

@Composable
private fun percent(f: Formatter, p: Float): String = stringResource(R.string.wi_percent, f.number((p * 100).toInt().coerceIn(0, 100)))

/** The update over Bluetooth, for one watch: what the phone is doing, then what the watch says. */
@Composable
internal fun WatchUpdateCard(o: BluetoothOffer, app: CarriedWatchApp, send: BluetoothSend?, f: Formatter, now: Long, onUpdate: () -> Unit, onShow: () -> Unit) {
    val c = NoorTheme.colors
    // What the watch says of this very update (an older one's state is not this one's).
    // Once sent again, a failure the watch reported before the file arrived is an earlier attempt's (the clocks of a
    // phone and its watch agree to the second).
    val stale = send is BluetoothSend.Sent && o.report.updatedAtMs < send.atMs - 5_000
    val watchSays = o.report.updateState?.takeIf { o.report.updateVersion == app.versionCode }
        ?.takeUnless { stale && (it == WatchUpdate.FAILED || it == WatchUpdate.REFUSED) }
    val sentLongAgo = send is BluetoothSend.Sent && now - send.atMs > WatchViewModel.PENDING_TIMEOUT_MS
    val body: String
    var working = false
    var action: Pair<String, () -> Unit>? = null
    when {
        send is BluetoothSend.Sending -> { body = stringResource(R.string.wi_bt_sending, percent(f, send.progress)); working = true }
        send is BluetoothSend.Failed -> { body = stringResource(R.string.wi_bt_unsent); action = stringResource(R.string.wi_try_again) to onUpdate }
        watchSays == WatchUpdate.CONSENT -> { body = stringResource(R.string.wi_bt_consent); action = stringResource(R.string.wi_bt_show) to onShow }
        watchSays == WatchUpdate.CONFIRM -> { body = stringResource(R.string.wi_bt_confirm); action = stringResource(R.string.wi_bt_show) to onShow }
        watchSays == WatchUpdate.REFUSED -> { body = stringResource(R.string.wi_bt_refused); action = stringResource(R.string.wi_try_again) to onUpdate }
        watchSays == WatchUpdate.FAILED -> { body = stringResource(R.string.wi_bt_failed); action = stringResource(R.string.wi_try_again) to onUpdate }
        sentLongAgo -> { body = stringResource(R.string.wi_bt_failed); action = stringResource(R.string.wi_try_again) to onUpdate }
        watchSays == WatchUpdate.RECEIVING -> { body = stringResource(R.string.wi_bt_receiving); working = true }
        watchSays == WatchUpdate.INSTALLING || send is BluetoothSend.Sent -> { body = stringResource(R.string.wi_bt_installing); working = true }
        else -> { body = stringResource(R.string.wi_bt_ready, f.digits(app.versionName), f.digits(o.report.appVersionName)); action = stringResource(R.string.wi_bt_button) to onUpdate }
    }
    InstallCard(Icons.Rounded.SystemUpdate, stringResource(R.string.wi_title_update), body) {
        if (send is BluetoothSend.Sending) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator({ send.progress }, Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)), color = c.gold, trackColor = c.surfaceRaised)
        } else if (working) {
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator(Modifier.size(18.dp), color = c.gold, strokeWidth = 2.dp)
        }
        action?.let { (label, go) ->
            Spacer(Modifier.height(14.dp))
            NoorButton(label, go, Modifier.fillMaxWidth(), kind = if (label == stringResource(R.string.wi_bt_show)) ButtonKind.Tonal else ButtonKind.Filled)
        }
    }
}

/** The install over Wi-Fi: a card that opens the steps. */
@Composable
internal fun WifiInstallCard(o: WifiOffer, app: CarriedWatchApp, f: Formatter, oldPhone: Boolean, onOpen: () -> Unit, onGuide: () -> Unit) {
    val title = stringResource(if (o.update) R.string.wi_title_update else R.string.wi_title_install)
    val body = when {
        oldPhone -> stringResource(R.string.wi_wifi_old_phone)
        o.update -> stringResource(R.string.wi_wifi_update_body, f.digits(o.watchVersion.orEmpty()), f.digits(app.versionName))
        else -> stringResource(R.string.wi_wifi_install_body)
    }
    InstallCard(Icons.Rounded.Wifi, title, body) {
        Spacer(Modifier.height(14.dp))
        if (oldPhone) NoorButton(stringResource(R.string.step_app_guide), onGuide, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
        else NoorButton(stringResource(if (o.update) R.string.wi_wifi_update_button else R.string.wi_wifi_button), onOpen, Modifier.fillMaxWidth())
    }
}

/**
 * The steps of the install over Wi-Fi (the sheet's content, apart so that a test can draw it: a sheet opens in a window
 * of its own). [onInstall]: the code, and the addresses typed (null: those found on the Wi-Fi).
 */
@Composable
fun WifiInstallContent(
    state: WifiState, f: Formatter, paired: Boolean,
    onInstall: (code: String, pair: HostPort?, connect: HostPort?) -> Unit, onRetry: () -> Unit, onGuide: () -> Unit, onClose: () -> Unit,
) {
    val c = NoorTheme.colors
    var code by rememberSaveable { mutableStateOf("") }
    var typing by rememberSaveable { mutableStateOf(false) }
    var pairText by rememberSaveable { mutableStateOf("") }
    var connectText by rememberSaveable { mutableStateOf("") }
    var pairAgain by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.wi_sheet_title), color = c.textPrimary, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp).semantics { heading() })
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
            when (val step = state.step) {
                is WifiStep.Working -> Working(step.step, f)
                WifiStep.Done -> Finished(onClose)
                is WifiStep.Failed -> {
                    Failure(step, f, onRetry, onGuide)
                }
                // Paired before, and the watch's Wireless debugging is in sight: no code, one tap.
                WifiStep.Ready -> if (paired && !pairAgain && state.connectAt != null) {
                    Text(stringResource(R.string.wi_paired_lead), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp))
                    NoorButton(stringResource(R.string.wi_install), { onInstall("", null, null) }, Modifier.fillMaxWidth())
                    NoorButton(stringResource(R.string.wi_pair_again), { pairAgain = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
                    Text(stringResource(R.string.wi_privacy), style = FootnoteStyle, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                } else {
                    Text(stringResource(R.string.wi_sheet_lead), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp))
                    Steps(f)
                    Spacer(Modifier.height(16.dp))
                    CodeField(code) { code = it.filter(Char::isDigit).take(6) }
                    Spacer(Modifier.height(10.dp))
                    // Where the watch is: found on the Wi-Fi, or typed.
                    val found = state.pairAt != null || (code.isEmpty() && state.connectAt != null)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        if (found) Icon(Icons.Rounded.Check, null, tint = c.success, modifier = Modifier.size(16.dp))
                        else CircularProgressIndicator(Modifier.size(14.dp), color = c.textMuted, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (found) R.string.wi_found else R.string.wi_searching), style = FootnoteStyle, color = c.textSecondary)
                    }
                    if (typing) {
                        Spacer(Modifier.height(12.dp))
                        AddressField(pairText, stringResource(R.string.wi_pair_address)) { pairText = it }
                        Spacer(Modifier.height(8.dp))
                        AddressField(connectText, stringResource(R.string.wi_connect_address)) { connectText = it }
                    }
                    val typedPair = HostPort.parse(pairText).takeIf { typing }
                    val typedConnect = HostPort.parse(connectText).takeIf { typing }
                    // A code and somewhere to pair; or no code, with a pairing made before, and somewhere to connect.
                    val ready = (code.length == 6 && (typedPair ?: state.pairAt) != null) || (code.isEmpty() && (typedConnect ?: state.connectAt) != null)
                    Spacer(Modifier.height(16.dp))
                    NoorButton(stringResource(R.string.wi_install), { onInstall(code, typedPair, typedConnect) }, Modifier.fillMaxWidth(), enabled = ready)
                    if (!typing) NoorButton(stringResource(R.string.wi_type_address), { typing = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
                    Text(stringResource(R.string.wi_privacy), style = FootnoteStyle, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun Steps(f: Formatter) {
    val c = NoorTheme.colors
    val steps = listOf(
        R.string.wi_step1_title to R.string.wi_step1_body,
        R.string.wi_step2_title to R.string.wi_step2_body,
        R.string.wi_step3_title to R.string.wi_step3_body,
    )
    GlassCard(Modifier.fillMaxWidth(), corner = 20.dp, padding = 16.dp) {
        steps.forEachIndexed { i, (t, b) ->
            if (i > 0) Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.surfaceRaised), contentAlignment = Alignment.Center) {
                    Text(f.number(i + 1), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(t), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(b), style = FootnoteStyle, color = c.textSecondary)
                }
            }
        }
    }
}

/** The six digits, large and spaced, as the watch shows them (always left to right). */
@Composable
private fun CodeField(value: String, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(16.dp)
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value, onChange, singleLine = true, cursorBrush = SolidColor(c.gold),
            textStyle = TextStyle(color = c.textPrimary, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 8.sp, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(c.glass).glassEdge(shape, c.glassEdge, c.glassEdgeLow).padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center) {
                    if (value.isEmpty()) Text(stringResource(R.string.wi_code_hint), style = MaterialTheme.typography.bodyLarge, color = c.textMuted, textAlign = TextAlign.Center)
                    inner()
                }
            },
        )
    }
}

@Composable
private fun AddressField(value: String, label: String, onChange: (String) -> Unit) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BasicTextField(
                value, onChange, singleLine = true, cursorBrush = SolidColor(c.gold),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(c.glass).glassEdge(shape, c.glassEdge, c.glassEdgeLow).padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(stringResource(R.string.wi_address_hint), style = MaterialTheme.typography.bodyLarge, color = c.textMuted)
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun Working(step: WifiInstaller.Step, f: Formatter) {
    val c = NoorTheme.colors
    val text = when (step) {
        WifiInstaller.Step.Pairing -> stringResource(R.string.wi_pairing)
        WifiInstaller.Step.Connecting -> stringResource(R.string.wi_connecting)
        is WifiInstaller.Step.Sending -> stringResource(R.string.wi_sending, percent(f, step.progress))
        WifiInstaller.Step.Installing -> stringResource(R.string.wi_installing)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (step is WifiInstaller.Step.Sending) LinearProgressIndicator({ step.progress }, Modifier.fillMaxWidth(0.8f).height(4.dp).clip(RoundedCornerShape(50)), color = c.gold, trackColor = c.surfaceRaised)
        else CircularProgressIndicator(Modifier.size(28.dp), color = c.gold, strokeWidth = 3.dp)
        Spacer(Modifier.height(18.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.wi_keep_open), style = FootnoteStyle, color = c.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Finished(onClose: () -> Unit) {
    val c = NoorTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.success.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = c.success, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.wi_done_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.wi_done_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        NoorButton(stringResource(R.string.wi_done), onClose, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Failure(failed: WifiStep.Failed, f: Formatter, onRetry: () -> Unit, onGuide: () -> Unit) {
    val c = NoorTheme.colors
    val text = when (failed.why) {
        WifiInstaller.Failure.OLD_PHONE -> stringResource(R.string.wi_wifi_old_phone)
        WifiInstaller.Failure.WRONG_CODE -> stringResource(R.string.wi_err_code)
        WifiInstaller.Failure.NO_ADDRESS -> stringResource(R.string.wi_err_address)
        WifiInstaller.Failure.NOT_PAIRED -> stringResource(R.string.wi_err_not_paired)
        WifiInstaller.Failure.UNREACHABLE -> stringResource(R.string.wi_err_unreachable)
        WifiInstaller.Failure.REFUSED -> stringResource(R.string.wi_err_refused, failed.detail.take(160))
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, textAlign = TextAlign.Center)
        // Refused on a pairing made before: the watch forgot it (Android's 7 days), and how to keep the next one.
        if (failed.why == WifiInstaller.Failure.NOT_PAIRED && failed.wasPaired) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.wi_err_forgot, f.number(7)), style = FootnoteStyle, color = c.textSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        // (No computer: the owner's word. Only a phone older than Android 12 has no other way.)
        if (failed.why == WifiInstaller.Failure.OLD_PHONE) NoorButton(stringResource(R.string.wi_guide), onGuide, Modifier.fillMaxWidth())
        else NoorButton(stringResource(R.string.wi_try_again), onRetry, Modifier.fillMaxWidth())
    }
}
