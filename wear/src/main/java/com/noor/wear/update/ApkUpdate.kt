package com.noor.wear.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.noor.prayer.WatchUpdate
import com.noor.wear.NoorWearApp
import com.noor.wear.R
import com.noor.wear.localizedFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * (0.35) The watch app updated from the phone (builds from GitHub; docs/WATCH.md, "Installed from the phone"). The phone
 * sends the watch app it carries on a channel, /noor/apk/<version code>/<SHA-256>; the watch keeps it only if it is that
 * file, whole, and a newer Minhad signed with this one's key ([ApkCheck]), then gives it to Android's installer as an
 * update of itself. Android installs it without asking when it allows that (Android 12 and later let an app update
 * itself once the user has allowed it to install apps); otherwise Android shows its own confirmation. Nothing here
 * goes round Android: the "Install unknown apps" permission is asked on Android's own screen ([UpdateActivity]).
 *
 * Where it stands is kept ([status]) and told to the phone ([com.noor.prayer.WatchReport.updateState]).
 */
object ApkUpdate {
    private const val TAG = "NoorApkUpdate"
    /** The watch app is about 12 MB; anything far larger is not it. */
    private const val MAX_BYTES = 96L * 1024 * 1024
    private const val PREFS = "noor_update"
    private const val CHANNEL = "noor_update"
    private const val NOTIFICATION = 3501
    /** Receiving 12 MB over Bluetooth takes minutes; an install, seconds. */
    private const val STALE_MS = 30 * 60_000L

    /** The confirmation Android asked for last (shown at once if the update screen is open, else from a notification). */
    @Volatile internal var confirm: Intent? = null

    data class Status(val state: String?, val version: Long?)

    private fun dir(context: Context) = File(context.noBackupFilesDir, "update")
    internal fun file(context: Context) = File(dir(context), "minhad.apk")
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Where an update stands; first forgets one that is done (this version or a later one is installed). */
    fun status(context: Context): Status {
        val p = prefs(context)
        val version = p.getLong("version", 0L).takeIf { it > 0 }
        if (version != null && installedCode(context) >= version) { clear(context); return Status(null, null) }
        val state = p.getString("state", null)?.takeIf(WatchUpdate::isState)
        // Receiving or installing for this long means the process was stopped part way (or Android's installer never
        // answered): say so, so it can be tried again.
        if ((state == WatchUpdate.RECEIVING || state == WatchUpdate.INSTALLING) && version != null &&
            System.currentTimeMillis() - p.getLong("at", 0L) > STALE_MS) {
            setState(context, WatchUpdate.FAILED, version); return Status(WatchUpdate.FAILED, version)
        }
        return Status(state, version)
    }

    /** Whether a checked update is waiting on the watch, ready to give to Android's installer. */
    fun waiting(context: Context): Boolean = file(context).isFile && status(context).version != null

    internal fun setState(context: Context, state: String, version: Long) {
        prefs(context).edit().putString("state", state).putLong("version", version).putLong("at", System.currentTimeMillis()).commit()
    }

    private fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        dir(context).deleteRecursively()
        confirm = null
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION)
    }

    fun installedCode(context: Context): Long = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /**
     * Called on the listener's background thread when the phone opens an update's channel. Blocks until the file is
     * kept (or refused) and given to the installer. True if where the update stands has changed (tell the phone).
     */
    fun receive(context: Context, channel: ChannelClient.Channel): Boolean {
        val client = Wearable.getChannelClient(context)
        val version = WatchUpdate.versionOf(channel.path)
        val sha = WatchUpdate.sha256Of(channel.path)
        if (version == null || sha == null || version <= installedCode(context)) { runCatching { client.close(channel) }; return false }
        val d = dir(context).apply { mkdirs() }
        val part = File(d, "incoming.part")
        // How the phone ended the file (as ReceivedSounds): closed its stream (whole), or closed the channel with its
        // error code (cut short). The digest decides in the end.
        val ended = CountDownLatch(1)
        val endReason = AtomicInteger(NOT_SAID)
        val callback = object : ChannelClient.ChannelCallback() {
            override fun onInputClosed(c: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
                endReason.compareAndSet(NOT_SAID, if (appSpecificErrorCode != 0) CUT_SHORT else closeReason); ended.countDown()
            }
            override fun onChannelClosed(c: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
                endReason.compareAndSet(NOT_SAID, if (appSpecificErrorCode != 0) CUT_SHORT else closeReason); ended.countDown()
            }
        }
        runCatching { Tasks.await(client.registerChannelCallback(channel, callback), 10, TimeUnit.SECONDS) }
        synchronized(this) {
            try {
                setState(context, WatchUpdate.RECEIVING, version)
                // (The phone then stops showing what an earlier attempt came to.)
                runBlocking { com.noor.wear.data.StatusPublisher.publish(context) }
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                Tasks.await(client.getInputStream(channel), 30, TimeUnit.SECONDS).use { inp ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(buf); if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) throw IOException("too large")
                            digest.update(buf, 0, n); out.write(buf, 0, n)
                        }
                    }
                }
                ended.await(3, TimeUnit.SECONDS)
                val got = digest.digest().joinToString("") { "%02x".format(it) }
                if (endReason.get() == CUT_SHORT || got != sha) throw IOException("not whole: $total bytes, end ${endReason.get()}")
                val verdict = check(context, part, version)
                if (verdict != ApkCheck.Verdict.OK) {
                    Log.w(TAG, "Refused the watch app $version from the phone: $verdict")
                    part.delete(); file(context).delete()
                    setState(context, WatchUpdate.REFUSED, version)
                    return true
                }
                val kept = file(context)
                kept.delete()
                if (!part.renameTo(kept)) throw IOException("could not keep the file")
                Log.i(TAG, "Received the watch app $version from the phone ($total bytes)")
            } catch (e: Exception) {
                Log.w(TAG, "Receiving the watch app $version failed", e)
                part.delete()
                setState(context, WatchUpdate.FAILED, version)
                return true
            } finally {
                runCatching { client.unregisterChannelCallback(channel, callback) }
                runCatching { client.close(channel) }
            }
        }
        install(context)
        return true
    }

    /** Checks [apk] against this app (the same name and key, newer, the version announced). */
    internal fun check(context: Context, apk: File, announced: Long): ApkCheck.Verdict {
        val pm = context.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val running = pm.getPackageInfo(context.packageName, flags).described()
        val file = runCatching { pm.getPackageArchiveInfo(apk.path, flags) }.getOrNull()?.described()
        return ApkCheck.verdict(running ?: return ApkCheck.Verdict.UNREADABLE, file, announced)
    }

    private fun PackageInfo.described(): ApkCheck.App? {
        val signers = signingInfo?.apkContentsSigners?.map { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        }?.toSet() ?: return null
        return ApkCheck.App(packageName, longVersionCode, signers)
    }

    /**
     * Gives the waiting update to Android's installer (or, without the user's leave to install apps, asks for it). The
     * result comes back to [UpdateResultReceiver]. Safe to call again (from the update screen, after a refusal).
     */
    fun install(context: Context) {
        val st = status(context)
        val version = st.version ?: return
        val apk = file(context)
        if (!apk.isFile) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            setState(context, WatchUpdate.CONSENT, version)
            notifyUser(context, consent = true)
            return
        }
        synchronized(this) {
            try {
                // Checked again: the file waited in this app's storage since.
                if (check(context, apk, version) != ApkCheck.Verdict.OK) {
                    apk.delete(); setState(context, WatchUpdate.REFUSED, version); return
                }
                val installer = context.packageManager.packageInstaller
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(apk.length())
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
                    // Without asking when Android allows it (an app updating itself, Android 12 and later).
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("minhad.apk", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out, 64 * 1024) }
                        session.fsync(out)
                    }
                    val result = Intent(context, UpdateResultReceiver::class.java).setAction(UpdateResultReceiver.ACTION).putExtra(UpdateResultReceiver.EXTRA_VERSION, version)
                    // Mutable: the installer adds the result to it. Explicit, to this app's own receiver only.
                    val pi = PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                    setState(context, WatchUpdate.INSTALLING, version)
                    session.commit(pi.intentSender)
                }
                Log.i(TAG, "Gave the watch app $version to Android's installer")
            } catch (e: Exception) {
                Log.w(TAG, "Could not give the watch app $version to the installer", e)
                setState(context, WatchUpdate.FAILED, version)
            }
        }
    }

    /** A notification that opens the update screen: to allow the install, or to confirm it. */
    internal fun notifyUser(context: Context, consent: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val words = context.localizedFor(currentConfig(context))
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, words.getString(R.string.upd_channel), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 0, Intent(context, UpdateActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(NOTIFICATION, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(words.getString(if (consent) R.string.upd_notify_consent else R.string.upd_notify_confirm))
                .setContentText(words.getString(R.string.upd_notify_text))
                .setContentIntent(open).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_STATUS)
                .build())
        }.onFailure { Log.w(TAG, "Could not post the update's notification", it) }
    }

    private fun currentConfig(context: Context) = runCatching {
        runBlocking { withTimeoutOrNull(2_000) { (context.applicationContext as NoorWearApp).config.config.first() } }
    }.getOrNull()

    private const val NOT_SAID = -1
    private const val CUT_SHORT = -2
}
