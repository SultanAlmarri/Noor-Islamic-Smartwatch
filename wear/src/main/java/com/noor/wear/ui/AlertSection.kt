package com.noor.wear.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.wear.compose.material3.Text
import com.noor.alerts.AlertScheduler
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.WearText
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Whether the prayer alerts are for this watch at all (set up from the phone they are for the phone only, until it is told otherwise there). */
internal fun AlertSettings.onThisWatch(): Boolean = enabled && device.includes(AlertDevice.WATCH)

/**
 * Shown when the user chose to get prayer alerts on the watch. Asks for what the watch needs (notifications,
 * exact alarms) in plain words, and otherwise shows the next alert.
 */
@Composable
fun AlertSection(c: WatchConfig, t: WearText, clock: () -> Instant = Instant::now) {
    val alerts = c.alerts?.takeIf { it.onThisWatch() } ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val refreshAll: () -> Unit = {
        tick++
        // (Begun at once, and seen through though this page is gone.)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { (ctx.applicationContext as NoorWearApp).config.followAgain() }
    }
    val notifGranted = remember(tick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val exact = remember(tick) { AlertScheduler.canScheduleExact(ctx) }
    val launcher = rememberNotificationRequest { refreshAll() }

    Column(Modifier.fillMaxWidth().padding(top = 6.dp).background(Platter, PlatterShape).padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundSign(R.drawable.ic_bell, Tint.Red, size = 24.dp)
            Text(stringResource(R.string.alerts_title), style = Type.label, color = Ink, maxLines = 2)
        }
        when {
            !notifGranted -> {
                Text(stringResource(R.string.alerts_need_notifications), style = Type.note, color = Quiet,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp, bottom = 7.dp))
                PrimaryButton(stringResource(R.string.alerts_allow), { launcher() })
            }
            !exact && Build.VERSION.SDK_INT >= 31 -> {
                Text(stringResource(R.string.alerts_need_exact), style = Type.note, color = Quiet,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp, bottom = 7.dp))
                PrimaryButton(stringResource(R.string.alerts_allow), {
                    val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(i) }.onFailure {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                })
            }
            else -> {
                val next = remember(c, tick) { AlertPlanner.plan(c, alerts, AlertDevice.WATCH, clock()).firstOrNull() }
                // (0.32: once that alert's time has come, the next one. Until then the line kept saying "Next: Isha 6:50 PM"
                // after Isha had been called, for as long as the app stayed open: seen on a Wear OS 6 emulator.)
                LaunchedEffect(next?.at) {
                    val at = next?.at ?: return@LaunchedEffect
                    // (Looked at again at least every half minute, so a clock set forward or back is followed too.)
                    while (!clock().isAfter(at)) delay((Duration.between(clock(), at).toMillis() + 1_000L).coerceIn(1_000L, 30_000L))
                    tick++
                }
                Text(
                    if (next != null) stringResource(R.string.alerts_next, t.name(next.prayer), t.time(next.at, c.zone)) else stringResource(R.string.alerts_none),
                    style = Type.detail, color = if (next != null) Gold else Quiet, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
