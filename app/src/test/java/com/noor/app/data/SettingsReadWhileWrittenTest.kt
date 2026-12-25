package com.noor.app.data

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

/**
 * (25 December 2026) The phone's settings are there at every moment, also in that of a write. Until 0.37 who read just while
 * the new file was put in the old one's place found none and got the defaults: no place, no alerts, never welcomed
 * ([com.noor.shared.settingsStore] says how).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsReadWhileWrittenTest {
    @Before fun start() {
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val delegate = Class.forName("com.noor.app.data.SettingsRepositoryKt").getDeclaredField("dataStore${'$'}delegate").apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
    }

    @Test fun theSettingsAreThereWhileSomethingIsWritten() = runBlocking {
        val settings = SettingsRepository(RuntimeEnvironment.getApplication())
        settings.setOnboardingDone()
        assertTrue("welcomed", settings.current().onboardingDone)
        val done = AtomicBoolean(false)
        val readers = List(3) {
            async(Dispatchers.Default) {
                var reads = 0; var missing = 0
                while (!done.get()) { reads++; if (!settings.current().onboardingDone) missing++ }
                reads to missing
            }
        }
        launch(Dispatchers.Default) {
            val until = System.nanoTime() + 20_000_000_000L; var n = 0
            while (n < 6_000 && System.nanoTime() < until) settings.setNewsSeen(++n)
            println("SettingsReadWhileWritten: $n writes")
            done.set(true)
        }
        val seen = readers.awaitAll()
        println("SettingsReadWhileWritten: $seen")
        assertEquals("the defaults instead of the settings, seen in ${seen.sumOf { it.first }} looks", 0, seen.sumOf { it.second })
    }
}
