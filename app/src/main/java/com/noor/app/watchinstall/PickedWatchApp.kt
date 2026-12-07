package com.noor.app.watchinstall

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * (0.35) The watch app taken from a file the user chose (Noor-watch.apk downloaded to the phone), for a phone app that
 * does not carry one (`-Pminhad.carryWatchApp`, off by default: the phone app's size). Chosen with Android's own file
 * picker (no storage permission), copied into Minhad's private storage, and kept only if it is Minhad's watch app:
 * Minhad's package, made for watches, signed with the same key as this phone app (phone and watch share one key).
 */
object PickedWatchApp {
    private const val TAG = "NoorPickedWatchApp"
    private const val WATCH = "android.hardware.type.watch"
    /** The watch app is about 12 MB; a file far larger is not it. */
    private const val MAX_BYTES = 96L * 1024 * 1024

    private fun file(context: Context) = File(context.noBackupFilesDir, "watch/picked.apk")

    /** The watch app chosen before, checked again (null: none, or no longer valid). Slow: call off the main thread. */
    fun load(context: Context): CarriedWatchApp? = file(context).takeIf { it.isFile }?.let { describe(context, it) }

    /** Takes the file at [uri]: the watch app, or null if it is not Minhad's watch app (nothing kept then). */
    fun take(context: Context, uri: Uri): CarriedWatchApp? {
        val dest = file(context)
        val tmp = File(dest.parentFile, "incoming.part").apply { parentFile?.mkdirs() }
        return try {
            var total = 0L
            context.contentResolver.openInputStream(uri)?.use { inp ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
            } ?: return null
            val app = describe(context, tmp) ?: return null
            dest.delete()
            if (!tmp.renameTo(dest)) return null
            app.copy(file = dest)
        } catch (e: Exception) {
            Log.w(TAG, "The chosen file could not be read", e); null
        } finally { tmp.delete() }
    }

    /** What [apk] is, if it is Minhad's watch app signed like this phone app. */
    private fun describe(context: Context, apk: File): CarriedWatchApp? = runCatching {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val sig = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(apk.path, sig or PackageManager.GET_CONFIGURATIONS) ?: return null
        val own = pm.getPackageInfo(context.packageName, sig)
        val ok = accept(
            filePackage = info.packageName, ownPackage = context.packageName,
            features = info.reqFeatures.orEmpty().mapNotNull { it.name }.toSet(),
            fileSigners = signers(info), ownSigners = signers(own),
        )
        if (!ok) { Log.w(TAG, "Not Minhad's watch app: ${info.packageName}"); return null }
        CarriedWatchApp(
            packageName = info.packageName,
            versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong(),
            versionName = info.versionName.orEmpty(),
            size = apk.length(),
            sha256 = sha256(apk),
            file = apk,
        )
    }.onFailure { Log.w(TAG, "The chosen file could not be checked", it) }.getOrNull()

    /** Minhad's package, an app for watches (not the phone app, which has the same package), signed with Minhad's key. */
    internal fun accept(filePackage: String?, ownPackage: String, features: Set<String>, fileSigners: Set<String>, ownSigners: Set<String>): Boolean =
        filePackage == ownPackage && WATCH in features && fileSigners.isNotEmpty() && fileSigners == ownSigners

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val certs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return certs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
