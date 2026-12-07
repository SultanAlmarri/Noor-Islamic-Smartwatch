package com.noor.app.watchinstall

import android.content.Context
import java.io.File
import java.io.InputStream

/**
 * (0.35) The watch app the phone installs or updates the watch with: carried in assets/watch (put there by the build
 * with -Pminhad.carryWatchApp: app/build.gradle.kts, WatchApkAsset), or a file the user chose ([file]: PickedWatchApp).
 * What is known of it without opening it: its package, version, size and SHA-256.
 */
data class CarriedWatchApp(
    val packageName: String, val versionCode: Long, val versionName: String, val size: Long, val sha256: String,
    /** The chosen file it is in (null: carried in the phone app's assets). */
    val file: File? = null,
) {
    fun open(context: Context): InputStream = file?.inputStream() ?: context.assets.open(APK)

    companion object {
        const val APK = "watch/minhad-watch.apk"
        const val INFO = "watch/minhad-watch.properties"

        /** The watch app carried, or null (a debug build, or a build that carries none). */
        fun read(context: Context): CarriedWatchApp? = runCatching { context.assets.open(INFO).use { parse(it.reader().readText()) } }.getOrNull()

        internal fun parse(text: String): CarriedWatchApp? {
            val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it).trim() to l.substring(it + 1).trim() } }.toMap()
            return CarriedWatchApp(
                packageName = m["package"]?.takeIf { it.isNotEmpty() } ?: return null,
                versionCode = m["versionCode"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null,
                versionName = m["versionName"].orEmpty(),
                size = m["size"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null,
                sha256 = m["sha256"]?.takeIf { it.length == 64 } ?: return null,
            )
        }
    }
}
