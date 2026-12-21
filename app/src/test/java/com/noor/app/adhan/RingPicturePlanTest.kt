package com.noor.app.adhan

import android.app.AlarmManager
import com.noor.alerts.RingAhead
import com.noor.prayer.Prayer
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (21 December 2026) A ring told on its own (a test of the Adhan, as the release videos are made; a snooze) keeps its
 * picture's alarm when the whole plan is told again after a change of the settings: a language changed a minute before a
 * test ring left it out, and its picture was never drawn again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingPicturePlanTest {

    @Test fun aRingToldOnItsOwnKeepsItsPictureWhenThePlanIsToldAgain() {
        val app = RuntimeEnvironment.getApplication()
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        val now = System.currentTimeMillis()
        val test = now + 4 * 60_000L
        RingPicture.planAhead(app, listOf(RingAhead(test, Prayer.FAJR, false)), more = true)
        // The plan told again (the settings changed): the prayers only, the next of them hours away.
        RingPicture.planAhead(app, listOf(RingAhead(now + 3 * 3_600_000L, Prayer.DHUHR, false)), more = false)
        val next = am.scheduledAlarms.filter { a -> a.operation?.let { shadowOf(it).savedIntent.component?.className } == RingPictureReceiver::class.java.name }
            .minByOrNull { it.triggerAtTime }
        assertNotNull("the picture's alarm", next)
        // Asked for before the test ring (its lead, or at once), not before the prayer hours away.
        assertTrue("for the test ring (${next!!.triggerAtTime - now} ms from now)", next.triggerAtTime in now..test)
    }
}
