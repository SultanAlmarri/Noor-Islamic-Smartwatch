package com.noor.app.data

import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Night hunt, 25 December 2026) The last word is the person's. A search for the phone's position can take fifteen
 * seconds and more (indoors); someone who gave up on it and chose a city by hand meanwhile had that choice thrown away
 * when the position came after all: the location went back to automatic, the times and the alarms with it.
 */
class RelocatorChoiceTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun end() = scope.cancel()

    private val barsha = KnownLocation(GeoPoint(25.11, 55.20), "Asia/Dubai", "Al Barsha", "AE", null, 1_000L, precise = true)
    private val makkah = KnownLocation(GeoPoint(21.4225, 39.8262), "Asia/Riyadh", "Makkah", "SA", null, 1_000L, precise = true)
    private val riyadh = KnownLocation(GeoPoint(24.7136, 46.6753), "Asia/Riyadh", "Riyadh", "SA", null, 1_000L, precise = true)

    private inner class SlowSource : Relocator.Source {
        val asked = CompletableDeferred<Unit>(); val answer = CompletableDeferred<Unit>()
        override fun permitted() = true
        override fun servicesOn() = true
        override suspend fun freshFix(timeoutMs: Long): Relocator.Fix { asked.complete(Unit); answer.await(); return Relocator.Fix(barsha.point, true, 2_000L) }
        override suspend fun describe(fix: Relocator.Fix, previous: KnownLocation?) = barsha.copy(fixedAtEpochMs = fix.atEpochMs)
    }

    private class Store(@Volatile var s: AppSettings) : Relocator.Settings {
        override suspend fun current() = s
        override suspend fun saveAutomatic(l: KnownLocation) { s = s.copy(locationMode = LocationMode.AUTO, lastLocation = l) }
    }

    /** The settings after a search that began with [before] and during which the person did [meanwhile]. */
    private fun searched(before: AppSettings, meanwhile: (AppSettings) -> AppSettings): Triple<AppSettings, Relocator.Outcome?, Relocator> = runBlocking {
        withTimeout(10_000) {
            val src = SlowSource(); val store = Store(before); val r = Relocator(src, store, scope)
            val run = async(Dispatchers.Default) { r.run() }
            src.asked.await()
            store.s = meanwhile(store.s)
            src.answer.complete(Unit)
            Triple(run.await().let { store.s }, run.await(), r)
        }
    }

    @Test fun aCityChosenDuringTheSearchStays() {
        for (before in listOf(AppSettings(lastLocation = riyadh), AppSettings(), AppSettings(locationMode = LocationMode.MANUAL, manualPlace = riyadh))) {
            val (after, outcome, r) = searched(before) { it.copy(locationMode = LocationMode.MANUAL, manualPlace = makkah) }
            assertEquals("the place chosen by hand stays", LocationMode.MANUAL, after.locationMode)
            assertEquals("Makkah", PrayerProvider.place(after)!!.nameEn)
            assertNull("nothing is said of a search nobody waits for any more", outcome)
            assertNull(r.last.value)
            // (The home button and Settings both turn while [Relocator.running] is true, and the next touch searches again.)
            assertFalse("still searching", r.running.value)
            assertTrue(runBlocking { withTimeout(10_000) { r.run(Relocator.Asker.SETTINGS) } } is Relocator.Outcome.Found)
        }
    }

    @Test fun nothingChosenMeanwhileIsFoundAsBefore() {
        // The city that was already chosen when the button was touched does give way: that is what the button is for.
        val (after, outcome, _) = searched(AppSettings(locationMode = LocationMode.MANUAL, manualPlace = riyadh)) {
            // (Its names are completed in the background, which is no choice of the person's.)
            it.copy(hijriAdjust = 1, manualPlace = riyadh.copy(placeNameAr = "الرياض"))
        }
        assertTrue(outcome is Relocator.Outcome.Found)
        assertEquals(LocationMode.AUTO, after.locationMode)
        assertEquals("Al Barsha", PrayerProvider.place(after)!!.nameEn)
    }
}
