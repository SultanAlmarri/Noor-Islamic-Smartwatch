package com.noor.app.data

import android.content.Context
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (0.37) One sound that cannot be sent to the watch (a long recording past the 120 s limit, a file that cannot be read)
 * does not keep the others from it. Until 0.36 the first failure ended the whole round, and since the sounds go in the
 * same order each time, those after it never reached the watch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchSoundsEachTest {
    @Test fun oneSoundThatFailsDoesNotStopTheRest() = runBlocking {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("noor_watch_sounds_each", Context.MODE_PRIVATE)
        val pending = WatchSoundSender.Pending(prefs)
        val sent = ArrayList<String>()
        runCatching {
            WatchSoundSender.sendEach("watch", linkedSetOf("adhan.a", "custom.long", "custom.unreadable", "adhan.b"), pending) { id ->
                when (id) {
                    "custom.long" -> withTimeout(20) { kotlinx.coroutines.delay(5_000) }
                    "custom.unreadable" -> throw java.io.IOException("gone")
                    else -> sent += id
                }
            }
        }
        assertEquals(listOf("adhan.a", "adhan.b"), sent)
        // The two that failed are sent again next time.
        assertEquals(setOf("custom.long", "custom.unreadable"), pending.of("watch"))

        // The round itself called off (Minhad closing): it ends there.
        val job = kotlinx.coroutines.Job()
        val after = ArrayList<String>()
        val r = runCatching {
            kotlinx.coroutines.withContext(job) {
                WatchSoundSender.sendEach("other", linkedSetOf("x", "y"), pending) { id -> after += id; job.cancel(); kotlinx.coroutines.yield() }
            }
        }
        assertTrue(r.isFailure); assertEquals(listOf("x"), after)
    }
}
