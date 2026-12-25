package com.noor.wear

import android.content.Context
import com.noor.prayer.WatchWeather
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceTemplates
import com.noor.wear.data.PhoneItems
import com.noor.wear.studio.StudioStore
import com.noor.wear.weather.WatchWeatherStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (25 December 2026) "Sync with phone" takes the Studio design and the weather too, as they lie in the Data Layer: what the
 * phone sent while the watch app was not there to receive it. Until 0.37 it took the settings alone, and such a design or
 * weather came only when the phone sent another. Only what is newer than the watch's own is taken, by the time the phone
 * put on it: nothing the phone or the watch has moved on from comes back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncFetchesMoreTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val first = FaceTemplates.DEFAULT
    private val second: FaceDesign get() = FaceTemplates.all.first { it.encode() != first.encode() }

    private fun weather(at: Long, on: Boolean = true, place: String = "Dubai") = WatchWeather(on, fetchedAt = at / 1000, sentAt = at, placeEn = if (on) place else "").encode()

    @Before @After fun clear() {
        app.getSharedPreferences("minhad_studio", Context.MODE_PRIVATE).edit().clear().commit()
        WatchWeatherStore.reset(app)
    }

    @Test fun whatTheWatchMissedIsTaken() {
        assertTrue(PhoneItems.keepNewer(app, listOf(second.encode() to 2_000L), listOf(weather(2_000L))))
        assertEquals(second.encode(), StudioStore.design(app).encode())
        assertEquals("the phone hears which one is here", 2_000L, StudioStore.stamp(app))
        assertEquals("Dubai", WatchWeatherStore.current(app)?.placeEn)
        // The same once more: nothing to do.
        assertFalse(PhoneItems.keepNewer(app, listOf(second.encode() to 2_000L), listOf(weather(2_000L))))
    }

    /** Real weather turned off on the phone: "off" is what it sent last, and no weather from before comes back. */
    @Test fun weatherTurnedOffStaysOff() {
        WatchWeatherStore.save(app, weather(3_000L, on = false))
        PhoneItems.keepNewer(app, emptyList(), listOf(weather(2_000L)))
        assertEquals(false, WatchWeatherStore.current(app)?.on)
        // The watch still has the weather, the word "off" passed it by: it is taken, though an older phone's lies beside it.
        WatchWeatherStore.save(app, weather(1_000L))
        assertTrue(PhoneItems.keepNewer(app, emptyList(), listOf(weather(2_000L, place = "London"), weather(3_000L, on = false))))
        assertEquals(false, WatchWeatherStore.current(app)?.on)
        assertEquals("", WatchWeatherStore.current(app)?.placeEn)
    }

    /** A design replaced since, or one of a phone used before, does not come back. */
    @Test fun aDesignReplacedStaysReplaced() {
        assertTrue(StudioStore.save(app, second.encode(), 3_000L))
        assertFalse(PhoneItems.keepNewer(app, listOf(first.encode() to 2_000L), emptyList()))
        assertEquals(second.encode(), StudioStore.design(app).encode())
        // Two phones' items: the later one.
        clear()
        assertTrue(PhoneItems.keepNewer(app, listOf(second.encode() to 3_000L, first.encode() to 2_000L), emptyList()))
        assertEquals(second.encode(), StudioStore.design(app).encode())
        assertEquals(3_000L, StudioStore.stamp(app))
    }

    @Test fun nothingThereNothingChanged() {
        assertFalse(PhoneItems.keepNewer(app, emptyList(), emptyList()))
        assertFalse("not one that cannot be read", PhoneItems.keepNewer(app, listOf("?" to 9_000L), listOf("?")))
        assertNull(StudioStore.stamp(app))
        assertNull(WatchWeatherStore.current(app))
    }
}
