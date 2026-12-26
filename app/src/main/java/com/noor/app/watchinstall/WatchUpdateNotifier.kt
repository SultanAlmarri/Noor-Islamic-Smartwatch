package com.noor.app.watchinstall

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.noor.app.MainActivity
import com.noor.app.R
import com.noor.app.widget.Widgets
import com.noor.prayer.WatchReport
import com.noor.prayer.WatchUpdate

/**
 * (0.35) The phone offers the update by itself: when a watch reports a Minhad older than the one this phone carries, a
 * notification "Update Minhad on your watch" opens the Watch page, where one tap updates it. Once per watch and version
 * (not again for the same one); builds from GitHub only, and never when Google Play installed this app.
 */
class WatchUpdateNotifier : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val reports = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchReport.PATH }
            .mapNotNull { e -> DataMapItem.fromDataItem(e.dataItem).dataMap.getString(WatchReport.KEY)?.let(WatchReport::decode)?.let { e.dataItem.uri.host to it } }
        if (reports.isEmpty()) return
        runCatching { check(this, reports) }.onFailure { Log.w(TAG, "Could not check the watch's version", it) }
    }

    companion object {
        private const val TAG = "NoorWatchUpdateNote"
        private const val CHANNEL = "noor_watch_update"
        private const val ID = 3502

        internal fun check(context: Context, reports: List<Pair<String?, WatchReport>>) {
            if (fromPlay(context)) return
            val carried = CarriedWatchApp.read(context) ?: PickedWatchApp.load(context) ?: return
            val prefs = context.getSharedPreferences("noor_watch_update_note", Context.MODE_PRIVATE)
            for ((node, r) in reports) {
                if (node == null) continue
                if (WatchUpdate.offer(hasMinhad = true, watchCode = r.appVersionCode, watchLevel = r.updateLevel, carriedCode = carried.versionCode) == WatchUpdate.Offer.NONE) continue
                val key = "$node:${carried.versionCode}"
                if (prefs.getBoolean(key, false)) continue
                if (notify(context, r.appVersionName, carried.versionName)) prefs.edit().putBoolean(key, true).apply()
            }
        }

        private fun fromPlay(context: Context): Boolean = runCatching {
            val pm = context.packageManager
            val installer = if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
            else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
            installer == "com.android.vending"
        }.getOrDefault(false)

        internal fun notify(context: Context, watchVersion: String, newVersion: String): Boolean {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            if (android.os.Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.wi_note_channel), NotificationManager.IMPORTANCE_DEFAULT))
            // (The flags and the number: see AlertNotifications.contentIntent.)
            val open = PendingIntent.getActivity(context, ID + 1000,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(Widgets.EXTRA_OPEN, "WATCH"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(ID, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.wi_title_update))
                .setContentText(context.getString(R.string.wi_note_text, newVersion, watchVersion))
                .setContentIntent(open).setAutoCancel(true)
                .build())
            return true
        }
    }
}
