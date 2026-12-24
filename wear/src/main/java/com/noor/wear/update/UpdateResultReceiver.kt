package com.noor.wear.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat
import com.noor.prayer.WatchUpdate
import com.noor.wear.data.StatusPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * (0.35) What Android's installer says of an update [ApkUpdate] gave it. Success is not heard here: the app is replaced
 * and starts again as the new version (FaceUpdateReceiver then tells the phone). Android may want the user to confirm:
 * its own screen is shown at once if Minhad's update screen is open, else a notification leads to it.
 */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val version = intent.getLongExtra(EXTRA_VERSION, 0L).takeIf { it > 0 } ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ApkUpdate.setState(context, WatchUpdate.CONFIRM, version)
                ApkUpdate.confirm = confirm
                if (confirm != null && UpdateActivity.shown) {
                    // The update screen is in front: Android allows its confirmation to open now.
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { Log.w(TAG, "Could not show Android's confirmation", it); ApkUpdate.notifyUser(context, consent = false) }
                } else ApkUpdate.notifyUser(context, consent = false)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                Log.w(TAG, "The update to $version did not install: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                ApkUpdate.setState(context, WatchUpdate.FAILED, version)
            }
        }
        // (24 December 2026) Let go before the next ring, the work going on (HeldBroadcast).
        val done = com.noor.alerts.HeldBroadcast.hold(context, goAsync())
        CoroutineScope(Dispatchers.Default).launch {
            try { StatusPublisher.publish(context) } finally { done() }
        }
    }

    companion object {
        private const val TAG = "NoorApkUpdate"
        const val ACTION = "com.noor.wear.update.RESULT"
        const val EXTRA_VERSION = "com.noor.wear.update.VERSION"
    }
}
