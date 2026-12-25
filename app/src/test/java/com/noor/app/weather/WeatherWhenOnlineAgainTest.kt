package com.noor.app.weather

import com.noor.app.R
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.time.ZoneId
import java.util.Collections

/**
 * (Seen on the emulator, 26 December 2026, 01:36 and 01:41) The app opened without a connection and with no weather kept, the connection back a
 * moment later: the page said "Fetching the weather…" for a minute and a half and longer, while nothing was fetched. The next try was due
 * five minutes after the first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WeatherWhenOnlineAgainTest {
    private val zone = ZoneId.of("Asia/Dubai"); private val dubai = GeoPoint(25.22, 55.26); private val min = 60_000L
    @Volatile private var t = 1796785632L * 1000
    private class Line : Online {
        @Volatile override var now = false
        var back = CompletableDeferred<Unit>()
        @Volatile var waiting = 0
        override suspend fun again() { waiting++; try { back.await() } finally { waiting-- } }
        fun comesBack() { now = true; back.complete(Unit) }
        fun goes() { now = false; back = CompletableDeferred() }
    }
    private val line = Line(); private val asked: MutableList<String> = Collections.synchronizedList(ArrayList())
    @Volatile private var reached = false
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private fun repo(name: String) = WeatherRepository(RuntimeEnvironment.getApplication(), "online-$name", RateGate(RateGate.MemoryStore(), { t }, { 0.0 }), { t }, { url ->
        asked += url; if (!reached) throw UnknownHostException("api.open-meteo.com")
        when { "air-quality" in url -> text("air.json"); "marine" in url -> text("sea.json"); "models=" in url -> throw UnknownHostException("not in this test"); else -> text("forecast.json") }
    }, online = line)
    private fun words(r: WeatherRepository) = ForecastWaitWords.of(r.forecast.value != null, r.busy(), r.unreached.value)

    @Test fun itIsAskedForAsSoonAsThePhoneIsOnlineAgain() = runBlocking {
        val r = repo("back"); assertNull(r.refresh(dubai, zone)); assertEquals(1, asked.size)
        assertEquals("the words without a connection", R.string.wx_offline, words(r))
        val waiting = async { r.nextAsk(10 * min) }
        delay(300); assertFalse("asked again without a connection", waiting.isCompleted)
        reached = true; line.comesBack()
        t += 10_000L
        assertNotNull("still waiting, the phone online for two seconds", withTimeoutOrNull(2_000) { waiting.await() })
        assertNotNull("not asked for, the phone online", r.refresh(dubai, zone)); assertFalse(r.unreached.value)
    }

    @Test fun leftAndOpenedAgainItIsAskedForToo() = runBlocking {
        // (To switch Wi-Fi on one leaves the app: its loop ends, and begins anew with a try that is still too early.)
        val r = repo("left"); assertNull(r.refresh(dubai, zone)); reached = true; line.comesBack(); t += 10_000L
        assertNull(r.refresh(dubai, zone)); assertEquals("a try before its time", 1, asked.size)
        assertNotNull(withTimeoutOrNull(2_000) { r.nextAsk(10 * min) }); assertNotNull(r.refresh(dubai, zone))
    }

    @Test fun withAConnectionAFailedTryWaitsItsTime() = runBlocking {
        line.comesBack(); val r = repo("down"); assertNull(r.refresh(dubai, zone))
        assertEquals("the words", R.string.wx_offline, words(r))
        assertNull("asked over and over", withTimeoutOrNull(600) { r.nextAsk(10 * min) })
        assertNull(r.refresh(dubai, zone)); assertEquals(1, asked.size); assertEquals(5 * min + 2_000L, r.nextAskInMs(10 * min))
    }

    @Test fun aForecastKeptAndOldIsBroughtUpToDateToo() = runBlocking {
        reached = true; line.now = true; val r = repo("old"); val first = r.refresh(dubai, zone)!!; val before = asked.size
        reached = false; line.goes(); t += 9 * 60 * min
        assertEquals("the kept one stays", first.fetchedAt, r.refresh(dubai, zone)!!.fetchedAt); assertEquals(R.string.wx_offline, words(r))
        val waiting = async { r.nextAsk(10 * min) }; delay(200); assertFalse(waiting.isCompleted)
        t += 10_000L; reached = true; line.comesBack(); assertNotNull(withTimeoutOrNull(2_000) { waiting.await() })
        assertEquals("the new one", t / 1000, r.refresh(dubai, zone)!!.fetchedAt); assertEquals(before + 1 + 5, asked.size)
    }

    @Test fun aConnectionThatComesAndGoesIsOneTryEachTime() = runBlocking {
        val r = repo("flaps"); assertNull(r.refresh(dubai, zone))
        for (k in 1..4) {
            t += 10_000L; line.comesBack(); assertNotNull(withTimeoutOrNull(2_000) { r.nextAsk(10 * min) })
            line.goes(); assertNull(r.refresh(dubai, zone)); assertNull(r.refresh(dubai, zone)); assertEquals("tries", 1 + k, asked.size)
        }
        // Back a second after a try: the next one five seconds after it, not at once.
        t += 1_000L; line.comesBack(); assertNull("two tries within a second", withTimeoutOrNull(1_000) { r.nextAsk(10 * min) })
    }

    @Test fun aNetworkWithoutInternetIsWaitedForLikeNone() = runBlocking {
        // (A hotel's sign-in: the phone is on a network and has not found the internet through it. After five minutes one try, as before.)
        val r = repo("hotel"); assertNull(r.refresh(dubai, zone)); val waiting = async { r.nextAsk(10 * min) }
        delay(400); assertEquals(1, line.waiting); assertFalse(waiting.isCompleted); assertNull(r.refresh(dubai, zone)); assertEquals(1, asked.size)
        // The page left, the app in the background: nobody waits, nobody listens to the network.
        waiting.cancel(); delay(100); assertEquals("still listening", 0, line.waiting)
    }

    @Test fun anErrorIsNotOnItsWay() = runBlocking {
        line.now = true; val r = WeatherRepository(RuntimeEnvironment.getApplication(), "online-error", RateGate(RateGate.MemoryStore(), { t }, { 0.0 }), { t }, { asked += it; throw WeatherRepository.HttpError(500) }, online = line)
        assertNull(r.refresh(dubai, zone)); assertEquals("nothing is fetched for a quarter of an hour", R.string.wx_offline, words(r))
        assertNull(withTimeoutOrNull(400) { r.nextAsk(10 * min) }); assertEquals(1, asked.size)
    }

    @Test fun thePhonesOwnWord() = runBlocking {
        val app = RuntimeEnvironment.getApplication(); val manager = app.getSystemService(android.net.ConnectivityManager::class.java); val shadow = org.robolectric.Shadows.shadowOf(manager)
        val network = manager.activeNetwork!!; val phone = Online.Phone(app)
        fun has(vararg c: Int) = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { n -> c.forEach { org.robolectric.Shadows.shadowOf(n).addCapability(it) }; shadow.setNetworkCapabilities(network, n) }
        has(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET); assertFalse("a network without internet counts as one", phone.now)
        val waiting = async { phone.again() }; delay(200); assertFalse(waiting.isCompleted); assertEquals(1, shadow.networkCallbacks.size)
        val good = has(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET, android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED); assertTrue(phone.now)
        shadow.networkCallbacks.toList().forEach { it.onCapabilitiesChanged(network, good) }
        assertNotNull(withTimeoutOrNull(2_000) { waiting.await() }); delay(50); assertEquals("still listening", 0, shadow.networkCallbacks.size)
        val left = async { phone.again() }; delay(200); left.cancel(); delay(100); assertEquals("still listening after it was left", 0, shadow.networkCallbacks.size)
    }

    @Test fun onItsWayItSaysSo() = runBlocking {
        val r = repo("way"); assertEquals(R.string.wx_waiting, words(r)); r.refresh(dubai, zone); assertEquals(R.string.wx_offline, words(r))
        assertTrue(r.unreached.value)
    }
}
