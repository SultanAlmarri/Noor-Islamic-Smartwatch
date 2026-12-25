package com.noor.app.data

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (25 December 2026) Settings written by an earlier version. A place saved by 0.34 or before has twelve fields, one saved
 * since has thirteen: naming it again in a newly chosen language ([SettingsRepository.renameManualPlace]) compared the two
 * as they are written, found them different and dropped the name, every time: after an update the place chosen by hand
 * stayed in English. One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsOldRecordTest {
    private val german = mapOf("de" to PlaceName("Mekka", "Saudi-Arabien"))

    @Test fun aPlaceSavedByAnEarlierVersionTakesANewName() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        // As 0.34 wrote them: a place chosen by hand and the last position, twelve fields each.
        val makkah = "21.4225\t39.8262\t277.0\tAsia/Riyadh\tMakkah\tSA\t\t0\tمكة المكرمة\tMakkah Province, Saudi Arabia\t\ttrue"
        val dubai = "25.2048\t55.2708\t0.0\tAsia/Dubai\tDubai\tAE\tAE-DU\t1000\tدبي\t\t\tfalse"
        val job = Job()
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { context.preferencesDataStoreFile("noor_settings") }.edit {
            it[stringPreferencesKey("manual_place")] = makkah
            it[stringPreferencesKey("last_location_v2")] = dubai
            it[stringPreferencesKey("location_mode")] = "MANUAL"
        }
        job.cancelAndJoin()

        val settings = SettingsRepository(context)
        val s = settings.current()
        assertNotNull(s.manualPlace)
        val m = s.manualPlace!!
        assertEquals(GeoPoint(21.4225, 39.8262, 277.0), m.point)
        settings.renameManualPlace(m, m.copy(names = german))
        assertEquals("Mekka", settings.current().manualPlace!!.names["de"]?.name)
        assertEquals(LocationMode.MANUAL, settings.current().locationMode)
        val l = s.lastLocation!!
        settings.renameLocation(l, l.copy(names = mapOf("ru" to PlaceName("Дубай"))))
        assertEquals("Дубай", settings.current().lastLocation!!.names["ru"]?.name)
        // Written only if it is still the place chosen: another chosen meanwhile stays as it is.
        settings.setManualPlace(m.copy(point = GeoPoint(24.7136, 46.6753), placeName = "Riyadh"))
        settings.renameManualPlace(m, m.copy(names = german))
        assertEquals("Riyadh", settings.current().manualPlace!!.placeName)
        assertNull(settings.current().manualPlace!!.names["de"])
    }
}
