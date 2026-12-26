package com.noor.wear

import android.content.Intent
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.data.TimeChangeReceiver
import com.noor.wear.data.namesOfToday
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) The place chosen on the watch before the offline list's names were mended keeps working and takes the
 * list's name of today by where it is ([namesOfToday]), when the new version arrives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class NamesTodayWearTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val prefs get() = app.getSharedPreferences("noor_migrations", 0)

    @Before fun start() {
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
    }

    private fun place() = runBlocking { app.config.state.first().setup!!.place!! }
    private fun point(name: String, cc: String): GeoPoint = runBlocking { app.gazetteer.get() }.places.single { it.name == name && it.countryCode == cc }.point

    @Test fun aPlaceChosenFromTheList() {
        val old = SetupPlace(point("Marl", "DE"), "Europe/Berlin", "Marl", "مارل، آلمان", "DE", null, fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(old, hijriAdjust = 1, alertsOn = true)) }
        // The new version arrives, the app not opened.
        TimeChangeReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        val until = System.currentTimeMillis() + 40_000
        while (!prefs.getBoolean("place_names_1226", false) && System.currentTimeMillis() < until) Thread.sleep(50)
        assertTrue("the watch looked", prefs.getBoolean("place_names_1226", false))
        assertEquals(old.copy(nameAr = null), place())
        val s = runBlocking { app.config.state.first() }
        assertEquals("what it calculates with", "Marl" to null, s.config!!.run { placeEn to placeAr })
        assertEquals("the other choices stay", LocalSetup(old.copy(nameAr = null), hijriAdjust = 1, alertsOn = true), s.setup)
        // Once.
        runBlocking { app.config.saveSetup(LocalSetup(old)); namesOfToday(app, app.config) { error("not again") } }
        assertEquals("مارل، آلمان", place().nameAr)
    }

    /** (The region stood behind a comma in the name, and under it.) */
    @Test fun aPlaceWithItsRegionInTheName() {
        val old = SetupPlace(point("San Francisco", "AR"), "America/Argentina/Cordoba", "San Francisco", "سان فرانسيسكو، قرطبة", "AR", null, fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(old)); namesOfToday(app, app.config) { app.gazetteer.get() } }
        assertEquals(old.copy(nameAr = "سان فرانسيسكو"), place())
    }

    @Test fun aPlaceTheWatchFoundItself() {
        val at = point("Abū ‘Arīsh", "SA").let { GeoPoint(it.latitude + 0.03, it.longitude, 70.0) }
        val old = SetupPlace(at, java.time.ZoneId.systemDefault().id, "Abū ‘Arīsh", "ٲبو عريش", "SA", null, fromGps = true, fixedAtEpochMs = 1_000L)
        runBlocking { app.config.saveSetup(LocalSetup(old)); namesOfToday(app, app.config) { app.gazetteer.get() } }
        assertEquals(old.copy(nameAr = "أبو عريش"), place())
        // Far from there the same words are another place's.
        prefs.edit().clear().commit()
        val far = old.copy(point = GeoPoint(25.2, 55.27))
        runBlocking { app.config.saveSetup(LocalSetup(far)); namesOfToday(app, app.config) { app.gazetteer.get() } }
        assertEquals(far, place())
    }
}
