package com.noor.wear.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.noor.wear.R
import com.noor.wear.studio.HealthSlots
import kotlinx.coroutines.launch

/**
 * 0.32: on the watch's face page, when the face shows heart rate or steps (Samsung Health's, through complications):
 * whether the face may receive them and, if not, one button that asks (RECEIVE_COMPLICATION_DATA, the standard permission
 * a watch face needs for another app's complication data; Minhad reads no sensor). Once Android no longer shows its
 * dialog (refused for good), the button opens Minhad's page in the watch's settings, so it never does nothing. Refused,
 * the face shows "--". Where the numbers come from, and how to change it, is said under it.
 */
@Composable
internal fun HealthAccess() {
    val context = LocalContext.current
    // 0.37 (bug hunt): the view's activity, as for the other permissions since 0.32 (Permissions.kt). Until 0.36 it was
    // looked for in LocalContext, which is the chosen language's and no activity: refused for good, the button did nothing.
    val activity = currentActivity()
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(HealthSlots.allowed(context)) }
    LifecycleResumeEffect(Unit) { allowed = HealthSlots.allowed(context); onPauseOrDispose { } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        // (Not when the dialog was only closed the first time: Android gives "no rationale" then as well.)
        val prefs = context.getSharedPreferences("minhad_permissions", android.content.Context.MODE_PRIVATE)
        val before = prefs.getBoolean(HealthSlots.PERMISSION, false)
        if (!ok) prefs.edit().putBoolean(HealthSlots.PERMISSION, true).apply()
        if (!ok && before && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, HealthSlots.PERMISSION)) runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        // (The phone's editor hears of it: its line stops asking.)
        scope.launch { com.noor.wear.data.StatusPublisher.publish(context) }
    }
    if (!allowed) PrimaryButton(stringResource(R.string.health_allow), { ask.launch(HealthSlots.PERMISSION) })
    Footnote(stringResource(if (allowed) R.string.health_from_samsung else R.string.health_why))
}
