package com.noor.wear

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.noor.prayer.WatchWeather
import com.noor.wear.weather.WatchWeatherStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) The phone's weather arrives while the watch's storage is full. It is shown, and written as soon as
 * there is room, when it is next read; until then nobody looked whether it had been written, and once the app's process
 * had ended the weather from before was back, until the phone sent another.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherOnAFullDiskTest {
    private var full = false

    /** The watch, with a disk that takes nothing while [full]. */
    private inner class Watch(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            val real = super.getSharedPreferences(name, mode)
            return object : SharedPreferences by real {
                override fun edit(): SharedPreferences.Editor = real.edit().let { e ->
                    object : SharedPreferences.Editor by e {
                        override fun putString(key: String?, value: String?): SharedPreferences.Editor { e.putString(key, value); return this }
                        override fun commit(): Boolean = !full && e.commit()
                    }
                }
            }
        }
    }

    private val watch by lazy { Watch(RuntimeEnvironment.getApplication()) }
    private fun weather(at: Long, place: String) = WatchWeather(true, fetchedAt = at / 1000, sentAt = at, placeEn = place).encode()

    /** The app's process ends, and another begins. */
    private fun processEnds() {
        for ((name, value) in listOf("cached" to null, "read" to false)) WatchWeatherStore::class.java.getDeclaredField(name).apply { isAccessible = true }.set(null, value)
    }

    @Before @After fun clear() { full = false; WatchWeatherStore.reset(watch) }

    @Test fun whatCouldNotBeWrittenIsWrittenOnceThereIsRoom() {
        assertTrue(WatchWeatherStore.save(watch, weather(1_000L, "Dubai")))
        full = true
        assertTrue("shown all the same", WatchWeatherStore.save(watch, weather(2_000L, "London")))
        assertEquals("London", WatchWeatherStore.current(watch)?.placeEn)
        full = false
        // (A tile or a complication reads it.)
        assertEquals("London", WatchWeatherStore.current(watch)?.placeEn)
        processEnds()
        assertEquals("the newest weather, not the one before", "London", WatchWeatherStore.current(watch)?.placeEn)
    }
}
