package com.noor.app

import android.app.AlarmManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusRefreshReceiver
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (Night hunt, 25 December 2026) A rebuild of the countdown notification that does not finish: it fails, or Android ends
 * the process in the middle of it. The alarm that brought it is spent and the next was armed only at its end, so the
 * notification stayed as it was ("+30:00" running on) until the next Adhan or the app was opened; nothing else rebuilds
 * it. An alarm stands from the rebuild's start, and none is left once the notification is off.
 *
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatusCutShortTest {
    @After fun restore() { StatusNotification.afterRead = null }

    @Test fun aRebuildThatFailsIsTriedAgainAMinuteLater() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        val am = app.getSystemService(AlarmManager::class.java)
        fun alarm() = shadowOf(am).scheduledAlarms.singleOrNull { a -> a.operation?.let { shadowOf(it).savedIntent.component?.className } == StatusRefreshReceiver::class.java.name }
        // From here on only this test rebuilds it: the app's own followers of the settings end, and what they had begun is done.
        // (Until 26 December 2026 a wait of 1.5 s. On a busy machine their rebuild came later, after the alarm below was spent,
        // and armed the next Adhan's.)
        withTimeout(20_000) { app.container.scope.coroutineContext.job.children.forEach { it.cancelAndJoin() } }
        StatusNotification.refresh(app)
        // Its alarm is delivered at its time, and so spent; the rebuild it brings fails.
        am.cancel(alarm()!!.operation!!); StatusNotification.armedFor = System.currentTimeMillis()
        StatusNotification.afterRead = { error("the rebuild fails") }
        val began = System.currentTimeMillis()
        assertTrue(runCatching { StatusNotification.refresh(app) }.isFailure)
        StatusNotification.afterRead = null
        val next = alarm()
        assertNotNull("the rebuild failed and no alarm is left: the notification stands still", next)
        assertTrue("tried again within two minutes: ${next!!.triggerAtTime - began} ms", next.triggerAtTime - began in 1L..120_000L)
        // Turned off: nothing is left armed.
        repo.setStatusNotification(false)
        StatusNotification.refresh(app)
        assertNull(alarm())
    }
}
