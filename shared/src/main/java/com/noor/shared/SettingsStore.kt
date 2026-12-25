package com.noor.shared

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * (25 December 2026) A settings file that is there at every moment: in the place of androidx's `preferencesDataStore`, with
 * the same file, the same bytes and one instance for each file.
 *
 * androidx's own (DataStore 1.1.7, FileStorage) puts each new version in place with `Files.move(REPLACE_EXISTING)`, which
 * Java and Android carry out as "take the old file away, then rename the new one". Who began to read in between (a reader
 * during a write does not wait for it) found no file and got the empty default, without an error: Minhad seemed never set
 * up, to a widget, a tile, or the re-arming of the Adhan's alarms, which then took them all away; and a process that ended
 * in between had lost the settings. DataStore's other storage, Okio's, renames the new file over the old one in one step.
 *
 * Counted side by side (three readers, 6,000 writes, 1.2 million reads each): androidx's gave 25 empty answers and one
 * exception, this one none. On Android 14, ten changes of a setting: ten deletions of the file, and none.
 *
 * A file that cannot be read (damaged on the disk) is replaced by what [whenDamaged] says, else by an empty one. Always:
 * without it DataStore's CorruptionException escapes, and the app closes at every start until its data is cleared (the phone
 * until 0.32, the watch until 0.37).
 */
fun settingsStore(name: String, whenDamaged: (Context) -> Preferences = { emptyPreferences() }): ReadOnlyProperty<Context, DataStore<Preferences>> =
    SettingsStore(name, whenDamaged)

/** The same for a [file] of the caller's own; one at a time for each file. */
fun settingsStoreIn(corruptionHandler: ReplaceFileCorruptionHandler<Preferences>? = null, scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()), file: () -> File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { file().absoluteFile.toOkioPath() }, corruptionHandler = corruptionHandler, scope = scope)

private class SettingsStore(private val name: String, private val whenDamaged: (Context) -> Preferences) : ReadOnlyProperty<Context, DataStore<Preferences>> {
    // (Named as androidx's is: tests forget it between two Applications.)
    @Volatile private var INSTANCE: DataStore<Preferences>? = null

    override fun getValue(thisRef: Context, property: KProperty<*>): DataStore<Preferences> = INSTANCE ?: synchronized(this) {
        INSTANCE ?: run {
            val app = thisRef.applicationContext
            settingsStoreIn(ReplaceFileCorruptionHandler { whenDamaged(app) }) { app.preferencesDataStoreFile(name) }.also { INSTANCE = it }
        }
    }
}
