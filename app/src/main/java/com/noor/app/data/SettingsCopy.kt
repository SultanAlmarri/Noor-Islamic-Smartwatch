package com.noor.app.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.runBlocking
import okio.Buffer
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.CRC32

/**
 * (25 December 2026) The phone's settings once more, exactly as they are, for the day their own file is damaged on the disk.
 * Until 0.37 an empty file took its place: no place, every alarm taken away, and no Adhan until the person noticed.
 *
 * Not made from the copy of the times kept with the alarms: that one has every automatic choice already worked out, so it
 * cannot say whether the method was chosen or automatic, nor the region of the country, and both decide the times to come.
 *
 * - Written by [SettingsRepository.keepCopy] a moment after a change has settled, only what was read whole from the
 *   settings' own file, only once Minhad is set up, and only when it differs: an empty or first-day state never takes a good
 *   copy's place. What the user deletes is gone from it with the same change.
 * - Written while the settings' store holds its own lock for writing: the two files are never written in the same moment.
 * - In the folder Android leaves out of every backup (the settings themselves are in it), readable, like them, only after
 *   the first unlock; "Clear storage" takes both.
 * - It says how long it is and what its bytes add up to: a copy that is cut or changed anywhere is no copy.
 */
internal object SettingsCopy {
    /** How long the settings rest before they are copied: a slider drawn along is one copy, not twenty. */
    const val SETTLE_MS = 2_000L
    private const val MARK = 0x4D534331
    private const val HEAD = 16
    private val setUp = booleanPreferencesKey("onboarding_done")

    /** For tests: told while a copy is being written, before it takes the place of the one before, which file it is. */
    @Volatile internal var whileWriting: (File) -> Unit = {}

    fun file(context: Context) = File(context.noBackupFilesDir, "noor_settings.copy")

    /** The copy, if it is there, whole, and of a Minhad that was set up; else null. */
    suspend fun read(context: Context): Preferences? = runCatching {
        val all = file(context).readBytes()
        val head = ByteBuffer.wrap(all)
        if (all.size <= HEAD || head.int != MARK || head.int != all.size - HEAD || head.long != sum(all, HEAD)) null
        else PreferencesSerializer.readFrom(Buffer().write(all, HEAD, all.size - HEAD)).takeIf { it[setUp] == true }
    }.getOrNull()

    /** [now] was read from the settings' own file: kept, where it is worth keeping and not kept already. */
    suspend fun keep(context: Context, now: Preferences) {
        if (now[setUp] != true || now == read(context)) return
        val bytes = Buffer().also { PreferencesSerializer.writeTo(now, it) }.readByteArray()
        val head = ByteBuffer.allocate(HEAD).putInt(MARK).putInt(bytes.size).putLong(sum(bytes, 0)).array()
        val to = file(context)
        val fresh = File(to.path + ".new")
        try {
            FileOutputStream(fresh).use { it.write(head); it.write(bytes); it.fd.sync() }
            whileWriting(to)
            Files.move(fresh.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally { fresh.delete() }
    }

    /** What takes a damaged settings file's place. */
    fun orEmpty(context: Context): Preferences {
        val copy = runBlocking { read(context) }
        Log.w("NoorSettings", "the settings' file was damaged: " + if (copy != null) "taken from its copy" else "no copy, they begin anew")
        return copy ?: emptyPreferences()
    }

    private fun sum(bytes: ByteArray, from: Int): Long = CRC32().apply { update(bytes, from, bytes.size - from) }.value
}
