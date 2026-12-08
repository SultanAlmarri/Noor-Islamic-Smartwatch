package com.noor.alerts

import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.pow

/**
 * (0.35) Minhad's volume is its own (the owner: "The volume I set in Minhad app will always be that volume used"): while
 * a sound plays, the phone's alarm volume is set to the step that holds Minhad's level and the player makes up the rest,
 * so what is heard is Minhad's level whatever the phone's alarm volume was; and it is put back however the sound ends
 * (Stop, Snooze, its end, the service ended), and after the process died while it sounded; never over a change the user
 * made while it sounded; not at all on a phone whose volume is fixed. The real service and player, with Robolectric's
 * audio manager (its volume curve: -100 dB at nothing to 0 dB at the top, evenly) and media player.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlarmVolumeTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val max get() = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
    private val stream get() = audio.getStreamVolume(AudioManager.STREAM_ALARM)
    private val started = ArrayList<ServiceController<AdhanService>>()

    @Before fun nothingPlaying() {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
        AlarmVolume.fixedForTests = null
    }

    @After fun reset() {
        started.asReversed().forEach { runCatching { it.destroy() } }
        AlarmVolume.fixedForTests = null
        AlarmVolume.forgetProcess()
        SimPhone.reset()
    }

    private fun sound(name: String, seconds: Int = 180): SoundSource.LocalFile {
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(seconds * 1000, 0))
        return SoundSource.LocalFile(f)
    }

    private fun adhan(source: SoundSource, volume: Int) = PlayRequest(
        notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = source,
        volumePercent = volume, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true, fallback = null, fallbackNote = "fallback", failedNote = "failed")

    private fun alarm(source: SoundSource, volume: Int) = PlayRequest(
        notificationId = AlertNotifications.alarmId(3), title = "20 minutes after Maghrib", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = source,
        volumePercent = volume, gradualSeconds = 0, maxSeconds = 600, vibrate = false, keepNotification = false, alarmId = 3, snoozeMinutes = 10, loop = true,
        snoozeLabel = "Snooze 10 min", alarmDate = "2027-03-01")

    private fun start(req: PlayRequest): AdhanService {
        val c = Robolectric.buildService(AdhanService::class.java, req.toIntent(app)).create().startCommand(0, 1).also { started += it }
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        return c.get()
    }

    private fun command(s: AdhanService, action: String) { s.onStartCommand(Intent(app, AdhanService::class.java).setAction(action), 0, 2); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS) }

    private fun mediaPlayer(s: AdhanService): MediaPlayer? {
        val player = AdhanService::class.java.getDeclaredField("player").apply { isAccessible = true }.get(s)
        return AlertPlayer::class.java.getDeclaredField("player").apply { isAccessible = true }.get(player) as MediaPlayer?
    }

    /** Robolectric's alarm stream at [step], in dB (as the phone's own curve is read: [AudioManager.getStreamVolumeDb]). */
    private fun db(step: Int) = audio.getStreamVolumeDb(AudioManager.STREAM_ALARM, step, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)

    /** What is heard, as a share of the alarm stream's full loudness: the stream's step and the player's gain together. */
    private fun heard(s: AdhanService) = 10f.pow((db(stream) - db(max)) / 20f) * shadowOf(mediaPlayer(s)!!).leftVolume

    @Test fun theStepThatHoldsMinhadsLevelAndThePlayerWithinIt() {
        // A phone's curve: -45 dB at the first step to 0 at the 15th, 3.2 dB a step.
        val curve = { i: Int -> if (i == 0) Float.NEGATIVE_INFINITY else -45f + (i - 1) * 45f / 14f }
        for (percent in listOf(10, 30, 50, 70, 80, 100)) {
            val gain = AlertPlayer.gain(percent)
            val (step, rest) = AlarmVolume.plan(gain, 1, 15, curve)
            assertEquals("$percent %: the step and the player make Minhad's level", 20f * log10(gain), curve(step) + 20f * log10(rest), 0.01f)
            assertTrue("$percent %: the quietest step that holds it", rest <= 1f && (step == 1 || curve(step - 1) < 20f * log10(gain)))
        }
        assertEquals(15 to 1f, AlarmVolume.plan(1f, 1, 15, curve))
        // Where the curve cannot be read (or is flat), the stream at its top and the player alone.
        assertEquals(15 to 0.25f, AlarmVolume.plan(0.25f, 1, 15) { null })
        assertEquals(15 to 0.25f, AlarmVolume.plan(0.25f, 1, 15) { 0f })
    }

    @Test fun minhadsLevelWhateverThePhonesAlarmVolumeAndPutBackOnStop() {
        // (The owner: "even if I have ... alarms volume to 0 ... Minhad does not care.") From nothing too.
        for (phone in listOf(0, 1, max / 2, max)) {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, phone, 0)
            val s = start(adhan(sound("asr$phone"), 30))
            assertEquals("the phone's alarm volume at $phone: Minhad's 30 % is heard", AlertPlayer.gain(30), heard(s), 0.005f)
            command(s, AdhanService.ACTION_STOP)
            assertNull(mediaPlayer(s))
            assertEquals("Stop puts the alarm volume back", phone, stream)
        }
    }

    @Test fun putBackOnSnoozeAndAtTheSoundsEnd() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
        val s = start(alarm(sound("ring", 20), 100))
        assertEquals("an alarm at 100 %: the top step", max, stream)
        command(s, AdhanService.ACTION_SNOOZE)
        assertNull(AdhanService.nowPlaying.value)
        assertEquals("Snooze puts it back", 2, stream)

        val e = start(adhan(sound("short", 3), 80))
        assertTrue(stream != 2)
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS)
        assertNull("it played to its end", AdhanService.nowPlaying.value)
        assertNull(mediaPlayer(e))
        assertEquals("its end puts it back", 2, stream)
    }

    @Test fun putBackAfterTheProcessDiedWhileItSounded() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        start(adhan(sound("isha"), 90))
        val during = stream
        assertTrue(during > 1)
        // Not while a sound of this process holds it.
        AlarmVolume.recover(app)
        assertEquals(during, stream)
        // The process dies as it sounds (nothing is let go; what the volume was is written down), and starts again.
        AlarmVolume.forgetProcess()
        AlarmVolume.recover(app)
        assertEquals("put back at the next start", 1, stream)
        AlarmVolume.recover(app)
        assertEquals("once", 1, stream)
    }

    /** (0.35) At the app's start the file is read off the main thread ([AlarmVolume.recoverSoon]); the volume is still put back. */
    @Test fun putBackSoonAtTheAppsStart() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        start(adhan(sound("asr"), 90))
        assertTrue(stream > 1)
        AlarmVolume.forgetProcess()
        AlarmVolume.recoverSoon(app)
        // The reading thread posts to the main thread; wait for it, then run what it posted.
        val until = System.currentTimeMillis() + 5_000
        while (stream != 1 && System.currentTimeMillis() < until) { Thread.sleep(20); ShadowLooper.idleMainLooper() }
        assertEquals("put back, from the thread that read the file", 1, stream)
    }

    @Test fun notPutBackOverTheUsersOwnChange() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val s = start(adhan(sound("dhuhr"), 70))
        // The user (or another app) sets the alarm volume while it sounds: theirs stands.
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 4, 0)
        command(s, AdhanService.ACTION_STOP)
        assertEquals(4, stream)
        // And after a process that died: the same.
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        start(adhan(sound("fajr"), 70))
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 5, 0)
        AlarmVolume.forgetProcess()
        AlarmVolume.recover(app)
        assertEquals(5, stream)
    }

    @Test fun aPhoneWhoseVolumeIsFixedPlaysAsBefore() {
        AlarmVolume.fixedForTests = true
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 3, 0)
        val s = start(adhan(sound("maghrib"), 60))
        assertEquals("the alarm volume is not touched", 3, stream)
        assertEquals("the player at Minhad's volume, as before 0.35", AlertPlayer.gain(60), shadowOf(mediaPlayer(s)!!).leftVolume, 0.001f)
        assertTrue(!AlertPlayer.ownVolume(app))
        command(s, AdhanService.ACTION_STOP)
        assertEquals(3, stream)
    }

    @Test fun aPreviewAndAnAdhanAtOnceLetGoTogether() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val preview = AlertPlayer(app, yields = true)
        preview.play(sound("preview", 30), 40, 0, 0) {}
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        val s = start(adhan(sound("asr2"), 90))
        // (The preview yields to the Adhan, as it does on a phone; and if it ended on its own meanwhile.)
        preview.stop()
        assertTrue("the Adhan keeps its level while it sounds", stream > 1)
        assertEquals(AlertPlayer.gain(90), heard(s), 0.005f)
        command(s, AdhanService.ACTION_STOP)
        assertEquals(1, stream)
    }
}
