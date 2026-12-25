package com.noor.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * (0.33) Opens another app's screen for a result (Android's file picker), and says whether it could be opened. A few
 * phones have no such screen (the maker removed Android's "Files"): the plain call throws there, and Minhad closed.
 */
fun <I> androidx.activity.result.ActivityResultLauncher<I>.launchSafely(input: I): Boolean = runCatching { launch(input) }.isSuccess

/** The activity behind a Compose context, if any. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Asks for a permission, and once Android no longer shows its dialog (the user said no twice, or "Don't ask again"),
 * opens the page in Android's settings where it can be allowed instead (0.18: the request used to do nothing then).
 * [settings] is that page; [onResult] gets whether it was granted.
 */
@Composable
fun rememberPermissionRequest(permission: String, settings: (Context) -> Intent, onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    val refusal = rememberRefusal(permission)
    val launcher = rememberSingleLauncher(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && refusal.forGood()) runCatching { context.startActivity(settings(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        result(granted)
    }
    return { refusal.asking(); launcher.launch(permission) }
}

/**
 * Whether a permission just refused was refused for good, that is by Android itself, with no dialog: the tap did
 * nothing the user could see, so the app must show the way itself. (Journeys, 25 December 2026) The second "Don't
 * allow", said in Android's dialog a moment before, counted as that too, and opened Android's settings over the answer.
 * While Android gives a "rationale" it still shows its dialog, so what it gave before asking tells the two apart.
 *
 * Call [asking] just before the request, and [forGood] once, when the answer is no.
 */
class Refusal internal constructor(private val context: Context, private val permission: String, private val dialogDue: MutableState<Boolean>) {
    fun asking() { dialogDue.value = rationale() }

    fun forGood(): Boolean {
        // (0.18 review: Android also gives "no rationale" when the dialog was only closed the first time: for good only
        // once the user has said no before.)
        val forGood = !dialogDue.value && context.findActivity() != null && !rationale() && refusedBefore(context, permission)
        markRefused(context, permission)
        return forGood
    }

    private fun rationale() = context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } == true
}

/** The [Refusal] of [permission] (for several asked together, the one that decides), kept while the activity is made again under Android's dialog. */
@Composable
fun rememberRefusal(permission: String): Refusal {
    val context = LocalContext.current
    val dialogDue = rememberSaveable(permission) { mutableStateOf(false) }
    return remember(context, permission, dialogDue) { Refusal(context, permission, dialogDue) }
}

/** The notification permission (Android 13+); below 13 there is nothing to ask, and [onResult] gets true. */
@Composable
fun rememberNotificationRequest(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val result by rememberUpdatedState(onResult)
    val context = LocalContext.current
    // (0.32 bug hunt) Allowed: the countdown notification is shown now. It is on by default, so granting the permission
    // changes no setting, and nothing rebuilt it: it first appeared when Minhad was next opened.
    val ask = rememberPermissionRequest(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else "", ::notificationSettings) { granted ->
        if (granted) com.noor.app.notify.StatusNotification.refreshAsync(context)
        result(granted)
    }
    return { if (Build.VERSION.SDK_INT >= 33) ask() else result(true) }
}

/** Whether Android lets this app show notifications now: with them off no alert can sound. */
fun notificationsOn(context: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()

/** Android's notification settings page for this app. */
fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** Android's page for this app (permissions, battery…). */
fun appDetailsSettings(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

private fun prefs(context: Context) = context.getSharedPreferences("minhad_permissions", Context.MODE_PRIVATE)

/** Whether [permission] was refused (or its dialog closed) before. */
fun refusedBefore(context: Context, permission: String): Boolean = prefs(context).getBoolean(permission, false)

fun markRefused(context: Context, permission: String) { prefs(context).edit().putBoolean(permission, true).apply() }

/**
 * (0.33 bug hunt) Starts one request at a time: a second tap while Android's picker or permission dialog is on its way
 * does nothing (a quick double tap on "Import" opened the file picker twice, one over the other). Free again once the
 * answer comes (or the activity is made again).
 */
class SingleLauncher<I> internal constructor(private val launcher: androidx.activity.result.ActivityResultLauncher<I>, private val busy: java.util.concurrent.atomic.AtomicBoolean) {
    fun launch(input: I) {
        if (!busy.compareAndSet(false, true)) return
        try { launcher.launch(input) } catch (e: RuntimeException) { busy.set(false); throw e }
    }

    /** As [launchSafely] for a plain launcher: false where no app answers the request (a phone with no file picker). */
    fun launchSafely(input: I): Boolean = runCatching { launch(input) }.isSuccess
}

@Composable
fun <I, O> rememberSingleLauncher(contract: androidx.activity.result.contract.ActivityResultContract<I, O>, onResult: (O) -> Unit): SingleLauncher<I> {
    val busy = androidx.compose.runtime.remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val result by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(contract) { busy.set(false); result(it) }
    return androidx.compose.runtime.remember(launcher) { SingleLauncher(launcher, busy) }
}
