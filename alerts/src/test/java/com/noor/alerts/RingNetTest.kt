package com.noor.alerts

import android.app.AlarmManager
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026) The net under a ring ([RingNet]): the spare alarm never comes due while Minhad lives, every way a
 * ring ends takes it away, and one that Android cut short goes on from where it would be, softly, once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class RingNetTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val adhan = File("/data/ok/adhan.ogg")
    private val chime = File("/data/ok/chime.ogg")
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
        alerts = AlertSettings(enabled = true),
    )
    private val req = PlayRequest(
        notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "3:24 PM · Dubai", atMs = 0L,
        detail = null, stopLabel = "Stop", source = SoundSource.LocalFile(adhan), volumePercent = 80, gradualSeconds = 0,
        maxSeconds = 0, vibrate = true, keepNotification = true, logId = 7L,
    )
    private val alarm = req.copy(notificationId = AlertNotifications.alarmId(3), alarmId = 3, alarmDate = "2026-12-25", snoozeMinutes = 10,
        snoozeLabel = "Snooze 10 min", loop = true, maxSeconds = 600, keepNotification = false, logId = 0L)
    private var service: ServiceController<AdhanService>? = null

    @Before fun phone() {
        ShadowAlarmManager.setAutoSchedule(false)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        for (f in listOf(adhan, chime)) ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        AlertStore.clearForTests(app); AlertLog.clear(app); RingNet.forgetProcess()
        app.config = dubai
        AlertStore.saveSnapshot(app, dubai)
    }

    @After fun away() { runCatching { service?.destroy() }; service = null; audio.mode = AudioManager.MODE_NORMAL; RingNet.forgetProcess() }

    private fun spares() = shadowOf(am).scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == RingNet.ACTION }
    /** (The earliest alarm clock standing. Robolectric's own nextAlarmClock gives the first of an unsorted heap.) */
    private fun nextClock() = shadowOf(am).scheduledAlarms.mapNotNull { it.alarmClockInfo?.triggerTime }.min()
    private fun spareIntent() = Intent(shadowOf(spares().single().operation).savedIntent)
    private fun pass(seconds: Long) = ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS)
    private fun send(i: Intent) { service!!.get().onStartCommand(i, 0, 1) }
    private fun act(action: String) = send(Intent(app, AdhanService::class.java).setAction(action))
    private fun ring(r: PlayRequest, forSeconds: Long) {
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(r.toIntent(app)); pass(forSeconds)
        assertEquals("the spare stands while it sounds", 1, spares().size)
    }

    @Test fun itNeverComesDueWhileMinhadLivesAndIsNoAlarmClock() = runBlocking {
        app.alarmClock = true
        AlertScheduler.reschedule(app)
        val armed = shadowOf(am).scheduledAlarms.size
        val clock = nextClock()
        val next = HeldBroadcast.nextRingMs(app, AlertClock.nowMs())
        ring(req, 1)
        repeat(170) { s ->
            pass(1)
            val a = spares().single()
            assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, a.type)
            assertNull("no alarm clock", a.alarmClockInfo)
            val ahead = a.triggerAtTime - SystemClock.elapsedRealtime()
            assertTrue("$s s in, the spare is due in $ahead ms", ahead >= RingNet.AHEAD_MS - RingNet.STEP_MS - 1_000)
        }
        assertEquals("one more than what is armed for the day", armed + 1, shadowOf(am).scheduledAlarms.size)
        assertEquals("the next alarm clock is still the next prayer", clock, nextClock())
        assertEquals("the next ring too", next, HeldBroadcast.nextRingMs(app, AlertClock.nowMs()))
        pass(20)
        assertEquals("its own end", 0, spares().size)
    }

    /** Every way a ring ends: no spare is left, and one that was on its way already brings nothing back. */
    @Test fun everyEndTakesItAway() {
        val late = LinkedHashMap<String, () -> Unit>()
        late["Stop on the screen"] = { AdhanService.stop(app) }
        late["Stop in the notification"] = { act(AdhanService.ACTION_STOP) }
        late["a call"] = { audio.mode = AudioManager.MODE_IN_CALL; pass(3) }
        late["the prayer turned off"] = {
            val off = dubai.copy(alerts = dubai.alerts!!.with(Prayer.ASR, dubai.alerts!!.alert(Prayer.ASR).copy(enabled = false)))
            app.config = off; runBlocking { AlertScheduler.reschedule(app) }
        }
        late["the service ended"] = { service!!.destroy() }
        val wrong = ArrayList<String>()
        fun check(name: String, r: PlayRequest, end: () -> Unit) {
            phone(); ring(r, 10)
            val onItsWay = spareIntent()
            end()
            if (spares().isNotEmpty()) wrong += "$name: the spare is still there"
            pass(30)
            if (spares().isNotEmpty()) wrong += "$name: the spare came back"
            val then = RingNet.decide(onItsWay, SystemClock.elapsedRealtime(), null, false, dubai)
            if (then != RingNet.Then.Nothing) wrong += "$name: one on its way brings back $then"
            // (And in a new process, begun for the Stop itself.)
            away()
        }
        for ((name, end) in late) check(name, req, end)
        check("Snooze on the screen", alarm) { AdhanService.snooze(app) }
        check("Snooze in the notification", alarm) { act(AdhanService.ACTION_SNOOZE) }
        check("Stop after", req.copy(maxSeconds = 30)) { pass(25) }
        check("its own end", req) { pass(175) }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun theNextAlertHasItsOwnAndAClockSetForwardOrBackChangesNothing() {
        ring(alarm, 10)
        send(req.toIntent(app)); pass(3)
        assertEquals("Time for Asr", spareIntent().getStringExtra("title"))
        assertEquals(0, spareIntent().getIntExtra("alarm", -1))
        // The clock an hour on, then a day back: the spare counts from the phone's start.
        val was = AlertClock.nowMs
        try {
            for (d in listOf(3_600_000L, -86_400_000L)) {
                val now = System.currentTimeMillis() + d; AlertClock.nowMs = { now }
                runBlocking { AlertScheduler.reschedule(app) }; pass(9)
                val ahead = spares().single().triggerAtTime - SystemClock.elapsedRealtime()
                assertTrue("due in $ahead ms", ahead in 10_000..RingNet.AHEAD_MS)
            }
        } finally { AlertClock.nowMs = was }
        AdhanService.stop(app)
        assertEquals(0, spares().size)
    }

    /** Minhad ended after [after] s of [r]; the spare comes [late] ms after its time: what then. */
    private fun ended(r: PlayRequest, after: Long, late: Long = 0L, inCall: Boolean = false, config: WatchConfig = dubai): RingNet.Then {
        phone(); ring(r, after)
        val a = spares().single(); val i = spareIntent(); val now = a.triggerAtTime + late
        val gone = SystemClock.elapsedRealtime()
        RingNet.forgetProcess()
        return RingNet.decide(i, now, gone, inCall, config).also { away() }
    }

    @Test fun cutShortItGoesOnFromWhereItWouldBeSoftlyAndOnce() {
        val three = ended(req, 3) as RingNet.Then.GoOn
        assertTrue("from ${three.req.fromMs}", three.req.fromMs in 20_000..23_500)
        assertTrue("closed after ${three.req.closedMs}", three.req.closedMs in 2_000..3_500)
        assertEquals("softly", RingNet.SOFT_SECONDS, three.req.gradualSeconds)
        assertTrue("a prayer's one shake has been", !three.req.vibrate)
        val more = ended(req, 24) as RingNet.Then.GoOn
        assertTrue("from ${more.req.fromMs}", more.req.fromMs in 36_000..44_500)
        assertTrue("closed after ${more.req.closedMs}", more.req.closedMs in 23_000..24_500)
        // 10 s of it left when Minhad was ended; and 30 s left, but the spare 20 s late: nothing sounds again.
        assertTrue(ended(req, 170) is RingNet.Then.Close)
        assertTrue(ended(req, 140, late = 20_000) is RingNet.Then.Close)
        // "Stop after" counts from the ring's own beginning.
        assertTrue(ended(req.copy(maxSeconds = 45), 24) is RingNet.Then.Close)
        val limited = ended(req.copy(maxSeconds = 90), 24) as RingNet.Then.GoOn
        assertTrue("left ${limited.req.maxSeconds}", limited.req.maxSeconds in 45..55)
        // A call meanwhile, or the prayer turned off meanwhile.
        assertTrue(ended(req, 24, inCall = true) is RingNet.Then.Close)
        val off = dubai.copy(alerts = dubai.alerts!!.with(Prayer.ASR, dubai.alerts!!.alert(Prayer.ASR).copy(enabled = false)))
        assertTrue(ended(req, 24, config = off) is RingNet.Then.Close)
        // The ring that went on has no net of its own: once.
        phone()
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(more.req.toIntent(app)); pass(12)
        assertNotNull("it sounds", AdhanService.nowPlaying.value)
        assertEquals("once only", 0, spares().size)
    }

    /**
     * One of the user's alarms plays a short sound over and over: brought back, it goes on in that sound until it is stopped,
     * wherever in it the spare comes. (Seen on Android 14 with its own alarm sound, 2,070 ms long: opened at 2.0 s, the sound was
     * taken as silent and stopped after 8 s, and the fallback began.)
     */
    @Test fun anAlarmsShortSoundGoesOnOverAndOver() {
        val short = File("/data/ok/short.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(short.absolutePath), ShadowMediaPlayer.MediaInfo(2_070, 0))
        val r = alarm.copy(source = SoundSource.LocalFile(short), fallback = SoundSource.LocalFile(chime))
        val wrong = ArrayList<String>()
        for (late in 0L until 2_070L step 90L) {
            val back = (ended(r, 24, late) as RingNet.Then.GoOn).req
            phone()
            val opened = ArrayList<ShadowMediaPlayer>()
            ShadowMediaPlayer.setCreateListener { _, shadow -> opened += shadow }
            service = Robolectric.buildService(AdhanService::class.java).create()
            send(back.toIntent(app)); pass(20)
            val files = opened.map { File(it.dataSource.toString()).name }
            if (AdhanService.nowPlaying.value == null || files.size != 1) wrong += "from ${back.fromMs} ms: sounding ${AdhanService.nowPlaying.value != null}, opened $files"
            ShadowMediaPlayer.setCreateListener(null)
            away()
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun theHistorySaysIt() {
        AlertLog.add(app, AlertRecord(7L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val more = ended(req, 24) as RingNet.Then.GoOn
        AlertLog.add(app, AlertRecord(7L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x", closedMs = more.req.closedMs))
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(more.req.toIntent(app)); pass(10)
        act(AdhanService.ACTION_STOP)
        val r = AlertLog.all(app).single { it.id == 7L }
        assertEquals(AlertOutcome.PLAYED, r.outcome)
        assertEquals(more.req.closedMs, r.closedMs)
        assertTrue("both parts: ${r.playedMs}", r.playedMs in more.req.closedMs + 8_000..more.req.closedMs + 11_000)
    }

    /** An entry of an earlier version reads as before and is written back word for word: "closed" stands only on a ring cut short. */
    @Test fun olderHistoryEntriesReadAsBefore() {
        val old = """{"id":7,"prayer":"ASR","test":false,"due":1000,"fired":2000,"outcome":"PLAYED","sound":"adhan.x","played":181000,"stopped":true,"exact":true,"vol":71,"ringer":2,"detail":"d"}"""
        val r = AlertRecord.fromJson(org.json.JSONObject(old))!!
        assertEquals(AlertRecord(7L, Prayer.ASR, false, 1000L, 2000L, AlertOutcome.PLAYED, "adhan.x", 181_000L, true, true, 71, 2, "d"), r)
        assertEquals(old, r.toJson().toString())
        assertEquals(3_000L, AlertRecord.fromJson(r.copy(closedMs = 3_000L).toJson())!!.closedMs)
    }

    /** Android lists the ended processes by the phone's clock: after a clock that ran ahead, its newest is one of another "day". */
    @Test fun theHistoryTakesNoEndingOfAnotherDay() {
        val now = SystemClock.elapsedRealtime(); val wall = System.currentTimeMillis()
        val exits = shadowOf(app.getSystemService(android.app.ActivityManager::class.java))
        fun ended(agoMs: Long) = exits.addApplicationExitInfo(org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
            .setProcessName(app.packageName).setReason(android.app.ApplicationExitInfo.REASON_SIGNALED).setTimestamp(wall - agoMs).build())
        ended(-7 * 86_400_000L)
        assertNull("only next week's", RingNet.goneAt(app, now, now - 25_000))
        ended(17_000)
        val gone = RingNet.goneAt(app, now, now - 25_000)
        assertTrue("$gone at $now", gone != null && now - gone in 16_000..18_000)
        assertNull("before the last step it still played", RingNet.goneAt(app, now, now - 10_000))
    }

    @Test fun noNetWithoutExactAlarms() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        service = Robolectric.buildService(AdhanService::class.java).create()
        send(req.toIntent(app)); pass(10)
        assertEquals(0, spares().size)
    }
}
