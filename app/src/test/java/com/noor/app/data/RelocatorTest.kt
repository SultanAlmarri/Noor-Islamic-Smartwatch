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
 * (0.34) The home screen's locate button, its flow with a stand-in for the phone's location ([Relocator.Source]) and
 * for the settings: a new place, the same place, no permission, location off, no fix in time, a city chosen by hand
 * turned into the automatic location, one search at a time, the first time explained once, nothing saved on failure.
 * No phone: a real GPS fix, Android's permission dialog and its location settings are not here.
 */
class RelocatorTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun end() = scope.cancel()

    private fun known(name: String, nameAr: String, lat: Double, lon: Double, context: String? = null, contextAr: String? = null, cc: String = "AE") =
        KnownLocation(GeoPoint(lat, lon), "Asia/Dubai", name, cc, null, 1_000L, nameAr, context, contextAr, precise = true)

    private class FakeSource(
        var permitted: Boolean = true, var on: Boolean = true,
        var fix: Relocator.Fix? = Relocator.Fix(GeoPoint(25.11, 55.20), true, 2_000L),
        var named: KnownLocation? = null,
    ) : Relocator.Source {
        var asked = 0
        var gate: CompletableDeferred<Unit>? = null
        var timeoutAsked = 0L
        override fun permitted() = permitted
        override fun servicesOn() = on
        override suspend fun freshFix(timeoutMs: Long): Relocator.Fix? { asked++; timeoutAsked = timeoutMs; gate?.await(); return fix }
        override suspend fun describe(fix: Relocator.Fix, previous: KnownLocation?): KnownLocation = named!!.copy(point = fix.point, fixedAtEpochMs = fix.atEpochMs)
    }

    private class FakeSettings(var s: AppSettings) : Relocator.Settings {
        var saves = 0
        override suspend fun current() = s
        override suspend fun saveAutomatic(l: KnownLocation) { saves++; s = s.copy(locationMode = LocationMode.AUTO, lastLocation = l) }
    }

    private val dubai = known("Dubai", "دبي", 25.2048, 55.2708)
    private val barsha = known("Al Barsha", "البرشاء", 25.11, 55.20, "Dubai", "دبي")

    @Test fun aNewPlaceIsSavedAndNamed() = runBlocking {
        val src = FakeSource(named = barsha)
        val st = FakeSettings(AppSettings(locationMode = LocationMode.AUTO, lastLocation = dubai))
        var first = true
        val r = Relocator(src, st, scope, firstUse = { first.also { first = false } })
        val o = r.run() as Relocator.Outcome.Found
        assertTrue(o.moved); assertFalse(o.switched)
        assertEquals("Al Barsha", o.place.nameEn); assertEquals("Dubai", o.place.contextEn)
        assertEquals(1, st.saves); assertEquals(25.11, st.s.lastLocation!!.point.latitude, 1e-9)
        assertEquals("a fresh fix was asked for, with the button's timeout", Relocator.TIMEOUT_MS, src.timeoutAsked)
        val e = r.last.value!!
        assertTrue("the first answer explains", e.firstTime)
        r.run()
        assertFalse("only the first", r.last.value!!.firstTime)
        assertTrue("a new answer has a new id", r.last.value!!.id > e.id)
    }

    @Test fun theSamePlaceSaysSo() = runBlocking {
        val st = FakeSettings(AppSettings(locationMode = LocationMode.AUTO, lastLocation = dubai))
        val o = Relocator(FakeSource(named = dubai), st, scope).run() as Relocator.Outcome.Found
        assertFalse(o.moved); assertFalse(o.switched)
        assertEquals("the fresh fix is still saved (its time)", 1, st.saves)
    }

    @Test fun aCityChosenByHandBecomesTheAutomaticLocation() = runBlocking {
        val st = FakeSettings(AppSettings(locationMode = LocationMode.MANUAL, manualCityId = "dxb", lastLocation = null))
        val o = Relocator(FakeSource(named = barsha), st, scope).run() as Relocator.Outcome.Found
        assertTrue(o.switched)
        assertEquals(LocationMode.AUTO, st.s.locationMode)
        assertEquals("Al Barsha", PrayerProvider.place(st.s)!!.nameEn)
        // In the same place as the city chosen by hand: still "Now using your location".
        val st2 = FakeSettings(AppSettings(locationMode = LocationMode.MANUAL, manualCityId = "dxb"))
        val o2 = Relocator(FakeSource(named = dubai), st2, scope).run() as Relocator.Outcome.Found
        assertTrue(o2.switched); assertFalse(o2.moved)
    }

    @Test fun failuresKeepThePlaceOnShow() = runBlocking {
        for ((src, want) in listOf(
            FakeSource(permitted = false, named = barsha) to Relocator.Outcome.NoPermission,
            FakeSource(on = false, named = barsha) to Relocator.Outcome.ServicesOff,
            FakeSource(fix = null, named = barsha) to Relocator.Outcome.NoFix,
        )) {
            val manual = AppSettings(locationMode = LocationMode.MANUAL, manualCityId = "dxb", lastLocation = dubai)
            val st = FakeSettings(manual)
            val r = Relocator(src, st, scope, firstUse = { true })
            assertEquals(want, r.run())
            assertEquals("$want: nothing saved", 0, st.saves)
            assertEquals("$want: the city chosen by hand stays", manual, st.s)
            if (want == Relocator.Outcome.NoPermission) assertNull("no words: the screen asks instead (once)", r.last.value)
            else {
                assertEquals(want, r.last.value!!.outcome)
                assertFalse("$want: the first-time words are kept for a place found", r.last.value!!.firstTime)
            }
            if (want != Relocator.Outcome.NoFix) assertEquals("$want: no position asked for", 0, src.asked)
        }
    }

    @Test fun aSecondTouchWhileSearchingDoesNothing() = runBlocking {
        val src = FakeSource(named = barsha).apply { gate = CompletableDeferred() }
        val st = FakeSettings(AppSettings(locationMode = LocationMode.AUTO, lastLocation = dubai))
        val r = Relocator(src, st, scope)
        val first = async(Dispatchers.Default) { r.run() }
        withTimeout(5_000) { while (!r.running.value) kotlinx.coroutines.delay(5) }
        assertNull("ignored while one runs", r.run())
        assertNull(r.run())
        src.gate!!.complete(Unit)
        assertTrue(first.await() is Relocator.Outcome.Found)
        assertFalse(r.running.value)
        assertEquals("one search, one save", 1, src.asked); assertEquals(1, st.saves)
        // Free again afterwards.
        assertTrue(r.run() is Relocator.Outcome.Found)
    }

    @Test fun anAnswerIsNotShownAgainLongAfter() = runBlocking {
        val r = Relocator(FakeSource(named = barsha), FakeSettings(AppSettings(lastLocation = dubai)), scope)
        r.run()
        assertTrue(r.last.value != null)
        // (Its expiry: [Relocator.EXPIRES_MS]; posting another replaces it at once.)
        r.post(Relocator.Outcome.Refused(null))
        assertEquals(Relocator.Outcome.Refused(null), r.last.value!!.outcome)
        assertEquals(20_000L, Relocator.EXPIRES_MS)
    }

    @Test fun samePlaceIsTheNameInTheCountry() {
        fun p(name: String, cc: String?) = ResolvedPlace(GeoPoint(0.0, 0.0), java.time.ZoneId.of("UTC"), name, null, true, cc, null, null)
        assertTrue(Relocator.samePlace(p("Dubai", "AE"), p("dubai", "AE")))
        assertFalse(Relocator.samePlace(p("Dubai", "AE"), p("Al Barsha", "AE")))
        assertFalse(Relocator.samePlace(p("Hamilton", "CA"), p("Hamilton", "NZ")))
    }

    @Test fun aNewerFixIsNeverReplacedByAnOlderOne() {
        val now = 10_000_000L
        assertTrue(keepsNewer(saved = now - 1_000, incoming = now - 60_000, now = now))
        assertFalse("an older saved fix gives way", keepsNewer(saved = now - 60_000, incoming = now - 1_000, now = now))
        assertFalse("a saved fix more than ten minutes old gives way", keepsNewer(saved = now - 11 * 60_000L, incoming = now - 12 * 60_000L, now = now))
        assertFalse("a saved fix 'in the future' (a clock set back) never blocks", keepsNewer(saved = now + 60_000, incoming = now - 1_000, now = now))
        assertTrue(isFresh(fixNanos = 5_000_000_000L, nowNanos = 30_000_000_000L))
        assertFalse("a position two minutes old is not 'now'", isFresh(fixNanos = 5_000_000_000L, nowNanos = 125_000_000_000L))
    }

    // ---- (0.35 bug hunt, finding 2) Settings' "Refresh location" and the home screen's button share the Relocator.

    @Test fun anAnswerSaysWhichScreenAsked() = runBlocking {
        var first = true
        var asked = 0
        val r = Relocator(FakeSource(named = barsha), FakeSettings(AppSettings(locationMode = LocationMode.AUTO, lastLocation = dubai)), scope,
            firstUse = { asked++; first.also { first = false } })
        // From Settings: answered there (marked so), and the home screen's first-time words are not used up by it.
        r.run(Relocator.Asker.SETTINGS)
        assertEquals(Relocator.Asker.SETTINGS, r.last.value!!.asker)
        assertFalse(r.last.value!!.firstTime)
        assertEquals("the first time is the home screen's to explain", 0, asked)
        // From the home screen: its first answer still explains.
        r.run()
        assertEquals(Relocator.Asker.HOME, r.last.value!!.asker)
        assertTrue(r.last.value!!.firstTime)
        // An answer Settings posts itself (a refusal of its own permission dialog) is Settings' too.
        r.post(Relocator.Outcome.Blocked, asker = Relocator.Asker.SETTINGS)
        assertEquals(Relocator.Asker.SETTINGS, r.last.value!!.asker)
        assertEquals(Relocator.Outcome.Blocked, r.last.value!!.outcome)
    }

    @Test fun settingsConfirmsEachAnswerOnce() {
        val r = Relocator(FakeSource(named = barsha), FakeSettings(AppSettings(lastLocation = dubai)), scope)
        r.post(Relocator.Outcome.Refused(null), asker = Relocator.Asker.SETTINGS)
        val id = r.last.value!!.id
        // (The row's confirmation, felt once for an answer however often the row is composed again: leaving Settings
        // and coming back within the answer's 20 seconds no longer repeats it.)
        assertTrue(com.noor.app.ui.settings.RefreshConfirmed.take(id))
        assertFalse(com.noor.app.ui.settings.RefreshConfirmed.take(id))
        r.post(Relocator.Outcome.Refused(null), asker = Relocator.Asker.SETTINGS)
        assertTrue("a new answer is felt", com.noor.app.ui.settings.RefreshConfirmed.take(r.last.value!!.id))
    }
}
