package com.noor.wear.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat

private tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/**
 * The activity a screen is in. 0.32: not from LocalContext, which [NoorWearTheme] replaces with a context in the chosen
 * language whenever English or Arabic is chosen for Minhad (not an activity, nor wrapping one): then a permission
 * refused for good never led to the watch's page for the app, and the button did nothing. The view's is the activity's.
 */
@Composable
internal fun currentActivity(): Activity? = androidx.compose.ui.platform.LocalView.current.context.activity() ?: LocalContext.current.activity()

/**
 * 0.37 (bug hunt): asks for the watch's location; once Android no longer shows its dialog (refused for good), opens the
 * watch's page for the app instead. Until 0.36 the first start's gold button, "Location is off / Allow it, or choose a
 * city", did nothing then, though it is where one allows it.
 */
@Composable
internal fun rememberLocationRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = currentActivity()
    val result by rememberUpdatedState(onResult)
    val permission = Manifest.permission.ACCESS_COARSE_LOCATION
    fun asksAgain() = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    // (True: Android shows its dialog this time, so a refusal is the user's own answer to it.)
    val asking = remember { booleanArrayOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val ok = granted.values.any { it }
        if (!ok) {
            val prefs = context.getSharedPreferences("minhad_permissions", Context.MODE_PRIVATE)
            val before = prefs.getBoolean(permission, false)
            prefs.edit().putBoolean(permission, true).apply()
            // (Not when the dialog was only closed the first time: Android gives "no rationale" then as well.)
            if (activity != null && before && !asking[0] && !asksAgain()) runCatching {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        result(ok)
    }
    return { asking[0] = asksAgain(); launcher.launch(arrayOf(permission, Manifest.permission.ACCESS_FINE_LOCATION)) }
}

/**
 * 0.18: asks for the notification permission; once Android no longer shows its dialog (refused for good), opens the
 * watch's page for the app instead, so the button never does nothing.
 */
@Composable
internal fun rememberNotificationRequest(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val activity = currentActivity()
    val result by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && Build.VERSION.SDK_INT >= 33) {
            val a = activity
            val prefs = context.getSharedPreferences("minhad_permissions", android.content.Context.MODE_PRIVATE)
            val before = prefs.getBoolean(Manifest.permission.POST_NOTIFICATIONS, false)
            prefs.edit().putBoolean(Manifest.permission.POST_NOTIFICATIONS, true).apply()
            // (Not when the dialog was only closed the first time: Android gives "no rationale" then as well.)
            if (a != null && before && !ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.POST_NOTIFICATIONS)) runCatching {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        result(granted)
    }
    return { if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else result(true) }
}
