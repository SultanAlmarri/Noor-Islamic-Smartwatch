package com.noor.alerts

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.ApplicationExitInfo
import android.app.NotificationManager
import android.content.Intent
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026) When the net under a ring ([RingNet]) must not bring it back, and what is then left of it: the user
 * ended Minhad themselves, another alert came in the silence, a Stop came before the sound, Android refuses the foreground.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34], shadows = [RefusingService::class])
class RingNetLeavesItTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
        alerts = AlertSettings(enabled = true),
    )
    private val asr = PlayRequest(
        notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "3:24 PM · Dubai", atMs = 0L,
        detail = null, stopLabel = "Stop", source = SoundSource.LocalFile(File("/data/ok/adhan.ogg")), volumePercent = 80, gradualSeconds = 0,
        maxSeconds = 0, vibrate = true, keepNotification = true, logId = 7L,
    )
    private val alarm = asr.copy(title = "Bus", notificationId = AlertNotifications.alarmId(3), alarmId = 3, alarmDate = "2026-12-25", snoozeMinutes = 10,
        snoozeLabel = "Snooze 10 min", loop = true, maxSeconds = 600, keepNotification = false, logId = 0L)
    private var service: ServiceController<AdhanService>? = null

    @Before fun phone() {
        ShadowAlarmManager.setAutoSchedule(false)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(File("/data/ok/adhan.ogg").absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        AlertStore.clearForTests(app); AlertLog.clear(app); RingNet.forgetProcess(); nm.cancelAll()
        AlertNotifications.ensureChannels(app)
        app.config = dubai
        AlertStore.saveSnapshot(app, dubai)
        AlertLog.add(app, AlertRecord(7L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
    }

    @After fun away() { RefusingService.refuse = false; runCatching { service?.destroy() }; service = null; RingNet.forgetProcess() }

    private fun spares() = shadowOf(am).scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == RingNet.ACTION }
    private fun pass(seconds: Long) = ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS)
    private fun send(i: Intent) { service!!.get().onStartCommand(i, 0, 1) }
    private fun started(): List<String?> = generateSequence { shadowOf(app).nextStartedService }.map { it.action }.toList()
    private fun note(id: Int) = shadowOf(nm).getNotification(id)?.extras?.getCharSequence("android.title")?.toString()
    private fun entry() = AlertLog.all(app).single { it.id == 7L }

    /** [r] sounds for [seconds], then its process ends, for [reason] as Android notes it: its spare, as it would be delivered. */
    private fun cutShort(r: PlayRequest, seconds: Long, reason: Int = ApplicationExitInfo.REASON_SIGNALED, silence: Long = 18): Intent {
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(r.toIntent(app)); pass(seconds)
        val spare = Intent(shadowOf(spares().single().operation).savedIntent)
        // (Android notes the end by the phone's clock, which stands still here while [pass] moves only the time since the start:
        // the end is noted as far back as the [silence] until the spare is delivered will have been.)
        val ended = System.currentTimeMillis() - silence * 1_000
        // (A process that is gone cancels nothing: the spare it had set is put back as Android still holds it.)
        val at = spares().single()
        service!!.destroy(); service = null; RingNet.forgetProcess(); nm.cancelAll()
        am.setExactAndAllowWhileIdle(at.type, at.triggerAtTime, android.app.PendingIntent.getBroadcast(app, 7_900, spare, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE))
        shadowOf(app.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
            .setProcessName(app.packageName).setPid(android.os.Process.myPid()).setReason(reason).setTimestamp(ended).build())
        started()
        return spare
    }

    /**
     * "Stop" in Android's own list of active apps (Android 13 and later) ends Minhad and leaves its alarms standing
     * (developer.android.com/develop/background-work/services/fgs/handle-user-stopping): the spare came due and brought back
     * the Adhan the user had just stopped.
     */
    @Test fun theUsersOwnStopIsNeverUndone() {
        val wrong = ArrayList<String>()
        for ((reason, back) in linkedMapOf(ApplicationExitInfo.REASON_SIGNALED to true, ApplicationExitInfo.REASON_LOW_MEMORY to true, ApplicationExitInfo.REASON_OTHER to true,
            ApplicationExitInfo.REASON_ANR to true, ApplicationExitInfo.REASON_USER_REQUESTED to false, ApplicationExitInfo.REASON_USER_STOPPED to false)) {
            phone()
            val spare = cutShort(asr, 10, reason); pass(18)
            RingNet.fired(app, spare); pass(1)
            val asked = started()
            if (asked != (if (back) listOf<String?>(AdhanService.ACTION_PLAY) else emptyList())) wrong += "reason $reason: asked of the service: $asked"
            if (!back && note(asr.notificationId) != asr.title) wrong += "reason $reason: the prayer's note is not left: ${note(asr.notificationId)}"
            if (!back && (entry().closedMs !in 9_000..11_500 || entry().playedMs != entry().closedMs)) wrong += "reason $reason: the history: ${entry()}"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    /**
     * One of the user's alarms (or the next prayer) comes in the silence before the spare: it sounds, alone, with a net of its
     * own; the Adhan that was cut short is not forgotten: its note is in the shade and the history says what happened.
     */
    @Test fun anotherAlertInTheSilenceSoundsAloneAndTheAdhanIsNotForgotten() {
        cutShort(asr, 10); pass(5)
        shadowOf(app).clearBroadcastIntents()
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(alarm.toIntent(app)); pass(3)
        for (b in shadowOf(app).broadcastIntents.filter { it.action == RingNet.ACTION }) RingNet.fired(app, Intent(b))
        pass(1)
        assertEquals("the alarm sounds", "Bus", AdhanService.nowPlaying.value?.title)
        assertEquals("nothing else is asked to", emptyList<String?>(), started().filter { it == AdhanService.ACTION_PLAY })
        assertEquals("the net is the alarm's", "Bus", shadowOf(spares().single().operation).savedIntent.getStringExtra("title"))
        assertEquals("the prayer's note", "Time for Asr", note(asr.notificationId))
        assertTrue("the history: ${entry()}", entry().closedMs > 0 && entry().playedMs == entry().closedMs)
    }

    /** The same, the spare coming due just as the other alert has begun: it never takes that one's place. */
    @Test fun aSpareThatComesWhileAnotherAlertSoundsIsClosed() {
        val spare = cutShort(asr, 10); pass(5)
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(alarm.toIntent(app))
        RingNet.fired(app, spare); pass(3)
        assertEquals("Bus", AdhanService.nowPlaying.value?.title)
        assertEquals(emptyList<String?>(), started().filter { it == AdhanService.ACTION_PLAY })
        assertEquals("Time for Asr", note(asr.notificationId))
    }

    /**
     * The spare comes due between another alert's start and the service hearing of it: nothing sounds yet, so the ring is sent on
     * its way, and reaches the service second. What has just begun stays, one of the user's alarms or the next prayer.
     */
    @Test fun aRingThatGoesOnNeverTakesThePlaceOfOneBegunSince() {
        for (begun in listOf(alarm, asr.copy(notificationId = AlertNotifications.idFor(Prayer.MAGHRIB), title = "Time for Maghrib", logId = 0L))) {
            phone()
            service = Robolectric.buildService(AdhanService::class.java).create()
            send(begun.toIntent(app))
            send(asr.copy(fromMs = 28_000L, closedMs = 10_000L).toIntent(app)); pass(3)
            assertEquals(begun.title, AdhanService.nowPlaying.value?.title)
            assertEquals("the net is still the one's that sounds", begun.title, shadowOf(spares().single().operation).savedIntent.getStringExtra("title"))
            assertEquals("the prayer's note", "Time for Asr", note(asr.notificationId))
            assertEquals("the history: ${entry()}", 10_000L to 10_000L, entry().closedMs to entry().playedMs)
            service!!.destroy()
        }
    }

    /** Stop (a key, the screen, the notification) before the sound has begun: the service hears of it a moment later, and until then no spare may be set. */
    @Test fun aStopBeforeTheSoundLeavesNoSpare() {
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(asr.toIntent(app))
        AdhanService.stop(app)
        pass(1)
        assertEquals("before the service has heard of the Stop", 0, spares().size)
        send(Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)); pass(10)
        assertNull(AdhanService.nowPlaying.value)
        assertEquals(0, spares().size)
        // The next ring has its net again.
        send(asr.copy(title = "Next").toIntent(app)); pass(3)
        assertEquals("Next", shadowOf(spares().single().operation).savedIntent.getStringExtra("title"))
    }

    /** A ring that goes on was heard already: where Android refuses it the foreground, its backup Adhan would begin it anew. */
    @Test fun refusedTheForegroundItIsNotBegunAnew() {
        service = Robolectric.buildService(AdhanService::class.java).create()
        RefusingService.refuse = true
        send(asr.copy(fromMs = 40_000L, closedMs = 24_000L).toIntent(app)); pass(3)
        assertEquals("no backup Adhan", 0, shadowOf(nm).allNotifications.count { it.channelId == AlertNotifications.CHANNEL_BACKUP })
        assertEquals("the prayer's note", "Time for Asr", note(asr.notificationId))
        assertEquals(AlertOutcome.STARTING, entry().outcome)
        assertEquals(24_000L, entry().closedMs)
        assertEquals(24_000L, entry().playedMs)
        assertNull(AdhanService.nowPlaying.value)
    }

    /** Ended a second time: the ring that went on has no net, so nothing is left that could bring it back. */
    @Test fun endedTwiceItStaysSilent() {
        val spare = cutShort(asr, 10); pass(18)
        RingNet.fired(app, spare)
        val on = shadowOf(app).nextStartedService
        assertNotNull("it goes on", on)
        // (Android takes an alarm that has come off its list, and keeps its intent.)
        for (a in spares()) am.cancel(a.operation!!)
        shadowOf(app).clearBroadcastIntents()
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(on); pass(12)
        assertNotNull(AdhanService.nowPlaying.value)
        assertEquals("nothing stands that could bring it back again", 0, spares().size)
        assertEquals("nor is its own used spare sent again", 0, shadowOf(app).broadcastIntents.count { it.action == RingNet.ACTION })
        assertNull("no note while it sounds", note(asr.notificationId))
    }
}
