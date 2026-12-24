package com.noor.alerts

import android.app.NotificationManager
import android.media.AudioManager
import android.media.MediaPlayer
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.alerts.SoundIds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * (0.33 bug hunt, a second pass) The Adhan as it sounds, tried against what happens around it: the next alert arriving
 * while it plays (another prayer's, one of the user's alarms), the service ended in the middle, another app taking the
 * sound, a call ringing, the phone on silent or vibrate or in Do Not Disturb with each of the app's choices, the rise in
 * volume and the phone's own alarm volume, the chosen recording missing or deleted. The real service, player and
 * dispatcher with Robolectric's MediaPlayer (which plays nothing: what is checked is what is asked of Android).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AdhanAdversityTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val audio get() = app.getSystemService(AudioManager::class.java)

    @After fun reset() { SimPhone.reset(); audio.mode = AudioManager.MODE_NORMAL; nothingPlaying() }

    /** No sound left "playing" by an earlier test of this run (the service's own note of it is the process's). */
    @org.junit.Before fun nothingPlaying() {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
    }

    private fun sound(name: String, seconds: Int = 180): SoundSource.LocalFile {
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(seconds * 1000, 0))
        return SoundSource.LocalFile(f)
    }

    private fun adhan(p: Prayer, logId: Long, source: SoundSource, gradual: Int = 0, volume: Int = 80, vibrate: Boolean = false) = PlayRequest(
        notificationId = AlertNotifications.idFor(p), title = "Time for ${p.en}", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = source,
        volumePercent = volume, gradualSeconds = gradual, maxSeconds = 0, vibrate = vibrate, keepNotification = true, logId = logId, fallback = null,
        fallbackNote = "fallback", failedNote = "failed")

    private fun alarm(id: Int, source: SoundSource) = PlayRequest(
        notificationId = AlertNotifications.alarmId(id), title = "20 minutes after Maghrib", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = source,
        volumePercent = 100, gradualSeconds = 0, maxSeconds = 600, vibrate = true, keepNotification = false, alarmId = id, snoozeMinutes = 10, loop = true,
        snoozeLabel = "Snooze 10 min", alarmDate = "2027-03-01")

    private fun starting(id: Long, p: Prayer) = AlertRecord(id, p, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x")
    private fun play(c: ServiceController<AdhanService>, req: PlayRequest, startId: Int) { c.get().onStartCommand(req.toIntent(app), 0, startId); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS) }
    private fun record(id: Long) = AlertLog.all(app).single { it.id == id }
    /** The MediaPlayer the service's player holds now, or null. */
    private fun mediaPlayer(s: AdhanService): MediaPlayer? {
        val player = AdhanService::class.java.getDeclaredField("player").apply { isAccessible = true }.get(s)
        return AlertPlayer::class.java.getDeclaredField("player").apply { isAccessible = true }.get(player) as MediaPlayer?
    }

    /**
     * (0.33, two defects found here) An alarm of the user's due in the same minute as a prayer reached the service just
     * after the Adhan and took its place (the dispatcher's own guard looks before the Adhan has begun); and an Adhan
     * that the next prayer's replaced stayed in the history as "started; Android closed Minhad before the end".
     */
    @Test fun theNextAlertWhileAnAdhanPlays() {
        AlertLog.clear(app)
        AlertLog.add(app, starting(1, Prayer.MAGHRIB)); AlertLog.add(app, starting(2, Prayer.ISHA))
        val c = Robolectric.buildService(AdhanService::class.java).create()
        play(c, adhan(Prayer.MAGHRIB, 1, sound("maghrib")), 1)
        ShadowLooper.idleMainLooper(4, TimeUnit.SECONDS)
        assertEquals("Time for Maghrib", AdhanService.nowPlaying.value?.title)
        val playing = mediaPlayer(c.get())
        assertNotNull(playing)

        // One of the user's alarms arrives: the Adhan goes on, the very same player; the alarm is a notification.
        nm.cancelAll()
        play(c, alarm(3, sound("ring", 20)), 2)
        assertEquals("Time for Maghrib", AdhanService.nowPlaying.value?.title)
        assertTrue("the Adhan's player is still the one playing", mediaPlayer(c.get()) === playing)
        val note = shadowOf(nm).allNotifications.single { it.channelId == AlertNotifications.CHANNEL_NOTIFY }
        assertEquals("20 minutes after Maghrib", note.extras.getCharSequence("android.title").toString())
        assertEquals(AlertOutcome.STARTING, record(1).outcome)

        // The next prayer's Adhan arrives (far north in summer the prayers are minutes apart): it plays, the first is
        // left in the shade, and the history says what was heard of the first.
        nm.cancelAll()
        play(c, adhan(Prayer.ISHA, 2, sound("isha")), 3)
        assertEquals("Time for Isha", AdhanService.nowPlaying.value?.title)
        val first = record(1)
        assertEquals(AlertOutcome.PLAYED, first.outcome)
        assertTrue("heard for ${first.playedMs} ms", first.playedMs >= 6_000)
        assertFalse(first.stoppedByUser)
        assertTrue(first.detail, first.detail!!.contains("ended by the next alert"))
        assertTrue(shadowOf(nm).allNotifications.any { it.channelId == AlertNotifications.CHANNEL_SILENT && it.extras.getCharSequence("android.title").toString() == "Time for Maghrib" })

        // An alarm that is ringing gives way to an Adhan, and stays in the shade (as designed since 0.17).
        c.get().onStartCommand(android.content.Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_STOP), 0, 4)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals(AlertOutcome.PLAYED, record(2).outcome)
        assertTrue(record(2).stoppedByUser)
        val c2 = Robolectric.buildService(AdhanService::class.java).create()
        play(c2, alarm(4, sound("ring2", 20)), 1)
        assertEquals(4, AdhanService.nowPlaying.value?.alarmId)
        nm.cancelAll()
        AlertLog.add(app, starting(5, Prayer.FAJR))
        play(c2, adhan(Prayer.FAJR, 5, sound("fajr")), 2)
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)
        assertTrue(shadowOf(nm).allNotifications.any { it.extras.getCharSequence("android.title").toString() == "20 minutes after Maghrib" })
        // (0.33, a defect found here) Snooze pressed just as the Adhan took the alarm's place does not end the Adhan.
        c2.get().onStartCommand(android.content.Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_SNOOZE), 0, 3)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)
        assertNotNull(mediaPlayer(c2.get()))
        assertEquals(AlertOutcome.STARTING, record(5).outcome)
        c2.destroy()
    }

    @Test fun theServiceEndedInTheMiddleLeavesNothingBehind() {
        AlertLog.clear(app)
        AlertLog.add(app, starting(1, Prayer.ASR))
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, max / 2, 0)
        val c = Robolectric.buildService(AdhanService::class.java).create()
        // The Adhan rising over 30 seconds to 60 %, vibrating.
        play(c, adhan(Prayer.ASR, 1, sound("asr"), gradual = 30, volume = 60, vibrate = true), 1)
        ShadowLooper.idleMainLooper(8, TimeUnit.SECONDS)
        val mp = mediaPlayer(c.get())!!
        val target = AlertPlayer.gain(60)
        val rising = shadowOf(mp).leftVolume
        assertTrue("rising: $rising of $target", rising > 0.04f * target && rising < target)
        // The rise is the player's own. (0.35, the owner: Minhad's volume is its own) While it sounds the phone's alarm
        // volume is set to the step that holds 60 % (the top one, on Robolectric's curve: 60 % is 8.9 dB down, and its
        // steps are 14 dB apart), and the service ended in the middle of it puts it back: nothing is left changed.
        assertEquals(max, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        c.destroy()
        assertEquals(max / 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertNull(AdhanService.nowPlaying.value)
        assertNull("the player is released", mediaPlayer(c.get()))
        // (Android ending the whole process cannot be simulated: the history then keeps "started", as it says.)
        assertEquals(AlertOutcome.STARTING, record(1).outcome)

        // Left to rise: the chosen volume (the top step's, the player's own share of it), and the phone's own put back after.
        val c2 = Robolectric.buildService(AdhanService::class.java).create()
        play(c2, adhan(Prayer.ASR, 0, sound("asr2"), gradual = 10, volume = 60), 1)
        ShadowLooper.idleMainLooper(12, TimeUnit.SECONDS)
        assertEquals(target, shadowOf(mediaPlayer(c2.get())!!).leftVolume, 0.01f)
        assertEquals(max, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        c2.destroy()
        assertEquals(max / 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun anotherAppsSoundDoesNotEndItACallRingingDoes() {
        AlertLog.clear(app)
        AlertLog.add(app, starting(1, Prayer.ASR))
        val c = Robolectric.buildService(AdhanService::class.java).create()
        play(c, adhan(Prayer.ASR, 1, sound("asr3")), 1)
        // Another app starts its music, or takes the sound for a moment: the Adhan goes on, as an alarm does.
        val listener = shadowOf(audio).lastAudioFocusRequest.listener
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        assertEquals("Time for Asr", AdhanService.nowPlaying.value?.title)
        assertNotNull(mediaPlayer(c.get()))
        // The phone rings (a call coming in): the Adhan ends within a second; its notification stays, and the history
        // says how long it sounded and why it ended.
        nm.cancelAll()
        audio.mode = AudioManager.MODE_RINGTONE
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull(AdhanService.nowPlaying.value)
        val r = record(1)
        assertEquals(AlertOutcome.PLAYED, r.outcome)
        assertFalse(r.stoppedByUser)
        assertTrue(r.detail, r.detail!!.contains("a call started") && r.detail!!.contains("focus lost"))
        assertTrue(r.playedMs >= 5_000)
        assertTrue(shadowOf(nm).allNotifications.any { it.channelId == AlertNotifications.CHANNEL_SILENT && it.extras.getCharSequence("android.title").toString() == "Time for Asr" })
    }

    @Test fun silentVibrateAndDoNotDisturbWithEachOfTheAppsChoices() {
        SoundLibrary.replaceForTests(SoundLibrary(listOf(SoundEntry(SoundIds.DEFAULT_ADHAN, SoundKind.ADHAN, "Makkah", "مكة", null, null, emptySet(), false,
            "sounds/full.ogg", 176.0, "sounds/short.ogg", 32.0, null)), { true }, null))
        AlertNotifications.ensureChannels(app)
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        val date = LocalDate.of(2027, 3, 1)
        val at = SimPhone.DUBAI.day(date).instant(Prayer.ASR)!!
        val ringers = listOf(AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT)
        // Do Not Disturb: off; priority only with alarms let through (Android's default); priority only with alarms
        // blocked; alarms only; total silence.
        class Dnd(val name: String, val filter: Int, val alarmsThrough: Boolean, val blocksAlarms: Boolean)
        val dnds = listOf(Dnd("off", NotificationManager.INTERRUPTION_FILTER_ALL, true, false), Dnd("priority, alarms through", NotificationManager.INTERRUPTION_FILTER_PRIORITY, true, false),
            Dnd("priority, alarms blocked", NotificationManager.INTERRUPTION_FILTER_PRIORITY, false, true), Dnd("alarms only", NotificationManager.INTERRUPTION_FILTER_ALARMS, true, false),
            Dnd("total silence", NotificationManager.INTERRUPTION_FILTER_NONE, false, true))
        val vibrator = shadowOf(app.getSystemService(android.os.VibratorManager::class.java).defaultVibrator)
        val table = StringBuilder()
        for (quietWhenSilent in listOf(false, true)) for (ringer in ringers) for (dnd in dnds) {
            audio.ringerMode = ringer
            nm.notificationPolicy = NotificationManager.Policy(if (dnd.alarmsThrough) NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS else 0, 0, 0)
            nm.setInterruptionFilter(dnd.filter)
            AlertLog.clear(app); nm.cancelAll(); app.getSystemService(android.os.VibratorManager::class.java).defaultVibrator.cancel()
            while (shadowOf(app).nextStartedService != null) { /* drained */ }
            val settings = AlertSettings(enabled = true, quietWhenSilent = quietWhenSilent)
            AlertDispatcher.dispatch(app, SimPhone.DUBAI, settings, Prayer.ASR, date, at, settings.alert(Prayer.ASR), test = false, firedAtMs = at.toEpochMilli())
            val outcome = AlertLog.all(app).single().outcome
            val started = shadowOf(app).nextStartedService
            val want = when {
                // "Stay quiet when my phone is silent": Do Not Disturb in any form, or the ringer off, and it is silent.
                quietWhenSilent && (dnd.filter != NotificationManager.INTERRUPTION_FILTER_ALL || ringer != AudioManager.RINGER_MODE_NORMAL) -> AlertOutcome.QUIET_BY_CHOICE
                // The default, as an alarm clock: only a Do Not Disturb that blocks alarms silences it (and says so).
                !quietWhenSilent && dnd.blocksAlarms -> AlertOutcome.DND_BLOCKS_ALARMS
                else -> AlertOutcome.STARTING
            }
            val what = "quiet when silent $quietWhenSilent, ringer $ringer, Do Not Disturb ${dnd.name}"
            table.append("$what: $outcome\n")
            assertEquals(what, want, outcome)
            // Sound is asked for exactly when it is to play; otherwise a silent notification says why.
            assertEquals(what, want == AlertOutcome.STARTING, started?.action == AdhanService.ACTION_PLAY)
            if (want != AlertOutcome.STARTING) assertEquals(what, AlertNotifications.CHANNEL_SILENT, shadowOf(nm).allNotifications.single().channelId)
            // Quiet by choice with the phone on vibrate (and no Do Not Disturb): it vibrates once; on silent, nothing.
            val vibrates = quietWhenSilent && dnd.filter == NotificationManager.INTERRUPTION_FILTER_ALL && ringer == AudioManager.RINGER_MODE_VIBRATE
            assertEquals(what, vibrates, vibrator.isVibrating)

            // One of the user's alarms, as an alarm clock's: the ringer never silences it, whatever the Adhan's choice;
            // only a Do Not Disturb that blocks alarms does.
            nm.cancelAll()
            val a = PrayerAlarm(1, Prayer.ASR, 15, after = true, sound = AlarmSound.PHONE_ALARM)
            AlarmDispatcher.ring(app, SimPhone.DUBAI, settings, PlannedAlarm(a, date, at, at.plusSeconds(900)))
            val rings = shadowOf(app).nextStartedService?.action == AdhanService.ACTION_PLAY
            assertEquals("the user's alarm, $what", !dnd.blocksAlarms, rings)
            if (!rings) assertEquals(AlertNotifications.CHANNEL_SILENT, shadowOf(nm).allNotifications.single().channelId)
        }
        java.io.File("build").mkdirs(); java.io.File("build/silent_modes.txt").writeText(table.toString())
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
    }

    /**
     * (25 December 2026, a defect found here) Do Not Disturb turned on by a schedule or a mode (Bedtime, Sleeping) has rules
     * of its own: whether alarms are let through is what is in force now, not the phone's default choice. Until then the
     * default was read: an Adhan was left silent though the mode lets alarms through, or "played" on a stream Android
     * had muted, with nothing heard and "played" in the history.
     */
    @Test fun doNotDisturbByAModeIsReadAsItIsInForce() {
        SoundLibrary.replaceForTests(SoundLibrary(listOf(SoundEntry(SoundIds.DEFAULT_ADHAN, SoundKind.ADHAN, "Makkah", "مكة", null, null, emptySet(), false,
            "sounds/full.ogg", 176.0, "sounds/short.ogg", 32.0, null)), { true }, null))
        AlertNotifications.ensureChannels(app)
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        fun policy(alarms: Boolean) = NotificationManager.Policy(if (alarms) NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS else 0, 0, 0)
        val date = LocalDate.of(2027, 3, 1)
        val at = SimPhone.DUBAI.day(date).instant(Prayer.ASR)!!
        val settings = AlertSettings(enabled = true)
        for ((default, inForce) in listOf(false to true, true to false)) {
            nm.notificationPolicy = policy(default)
            shadowOf(nm).setConsolidatedNotificationPolicy(policy(inForce))
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            AlertLog.clear(app); nm.cancelAll()
            while (shadowOf(app).nextStartedService != null) { /* drained */ }
            AlertDispatcher.dispatch(app, SimPhone.DUBAI, settings, Prayer.ASR, date, at, settings.alert(Prayer.ASR), test = false, firedAtMs = at.toEpochMilli())
            val what = "alarms let through by default $default, by the mode now on $inForce"
            assertEquals(what, if (inForce) AlertOutcome.STARTING else AlertOutcome.DND_BLOCKS_ALARMS, AlertLog.all(app).single().outcome)
            assertEquals(what, inForce, shadowOf(app).nextStartedService?.action == AdhanService.ACTION_PLAY)
        }
        shadowOf(nm).setConsolidatedNotificationPolicy(null)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    /**
     * (25 December 2026, a defect found here) A prayer set to a notification only, or to a silent one, whose notification
     * Android does not show (Minhad's notifications refused, or that category turned off) was in the history as shown.
     */
    @Test fun aNotificationAndroidDoesNotShowIsNotInTheHistoryAsShown() {
        AlertNotifications.ensureChannels(app)
        val date = LocalDate.of(2027, 3, 1)
        val at = SimPhone.DUBAI.day(date).instant(Prayer.ASR)!!
        fun outcome(mode: AlertMode): AlertOutcome {
            AlertLog.clear(app); nm.cancelAll()
            val s = AlertSettings(enabled = true).with(Prayer.ASR, PrayerAlert(true, mode))
            AlertDispatcher.dispatch(app, SimPhone.DUBAI, s, Prayer.ASR, date, at, s.alert(Prayer.ASR), test = false, firedAtMs = at.toEpochMilli())
            return AlertLog.all(app).single().outcome
        }
        assertEquals(AlertOutcome.NOTIFICATION, outcome(AlertMode.NOTIFICATION))
        assertEquals(AlertOutcome.SILENT, outcome(AlertMode.SILENT))
        shadowOf(nm).setNotificationsEnabled(false)
        assertEquals(AlertOutcome.NO_NOTIFICATIONS, outcome(AlertMode.NOTIFICATION))
        assertEquals(AlertOutcome.NO_NOTIFICATIONS, outcome(AlertMode.SILENT))
        shadowOf(nm).setNotificationsEnabled(true)
        assertEquals(AlertOutcome.NOTIFICATION, outcome(AlertMode.NOTIFICATION))
    }

    @Test fun aMissingOrDeletedRecordingFallsBackToSomethingHeard() {
        // The library as on the phone: the default Adhan whole and short, and one more recording whose whole file is
        // not on this device.
        val files = HashSet(listOf("sounds/full.ogg", "sounds/short.ogg", "sounds/other_short.ogg"))
        val library = SoundLibrary(listOf(
            SoundEntry(SoundIds.DEFAULT_ADHAN, SoundKind.ADHAN, "Makkah", "مكة", null, null, emptySet(), false, "sounds/full.ogg", 176.0, "sounds/short.ogg", 32.0, null),
            SoundEntry("adhan.other", SoundKind.ADHAN, "Other", "آخر", null, null, emptySet(), false, "sounds/other.ogg", 200.0, "sounds/other_short.ogg", 30.0, null),
        ), { it in files }, null)
        SoundLibrary.replaceForTests(library)
        val date = LocalDate.of(2027, 3, 1)
        val at = SimPhone.DUBAI.day(date).instant(Prayer.ASR)!!
        fun dispatch(alert: PrayerAlert): PlayRequest {
            AlertLog.clear(app)
            while (shadowOf(app).nextStartedService != null) { /* drained */ }
            val s = AlertSettings(enabled = true).with(Prayer.ASR, alert)
            AlertDispatcher.dispatch(app, SimPhone.DUBAI, s, Prayer.ASR, date, at, s.alert(Prayer.ASR), test = false, firedAtMs = at.toEpochMilli())
            return PlayRequest.from(shadowOf(app).nextStartedService)!!
        }
        // One's own recording that is no longer listed (deleted in the app, or never arrived): the default, and a note.
        val gone = dispatch(PrayerAlert(true, AlertMode.CUSTOM, "custom.gone"))
        assertEquals(SoundSource.Asset("sounds/short.ogg"), gone.source)
        assertTrue(gone.detail, gone.detail!!.contains("imported sound is missing"))
        // Listed, but its file deleted from the phone's storage: the same.
        val dir = File(app.filesDir, "sounds/custom").apply { mkdirs() }
        File(dir, "index.json").writeText("""[{"id":"custom.mine","name":"Mine","seconds":60.0,"ext":"mp3","bytes":10,"added":1}]""")
        val deleted = dispatch(PrayerAlert(true, AlertMode.CUSTOM, "custom.mine"))
        assertEquals(SoundSource.Asset("sounds/short.ogg"), deleted.source)
        assertTrue(deleted.detail!!.contains("imported sound is missing"))
        // There: it is the one played, with the default Adhan behind it in case it cannot be played after all.
        File(dir, "mine.mp3").writeBytes(ByteArray(64) { 1 })
        val mine = dispatch(PrayerAlert(true, AlertMode.CUSTOM, "custom.mine"))
        assertEquals(File(dir, "mine.mp3").absolutePath, (mine.source as SoundSource.LocalFile).file.absolutePath)
        assertEquals(SoundSource.Asset("sounds/short.ogg"), mine.fallback)
        // (A file that is there but cannot be played, cut short or damaged: the service then plays what stands behind it,
        // and the history says so: AlertReliabilityTest.)
        // A recording of the library whose whole file is not on the phone: its short one, and a note; and one the
        // library does not know at all: the default.
        val other = dispatch(PrayerAlert(true, AlertMode.ADHAN, "adhan.other"))
        assertEquals(SoundSource.Asset("sounds/other_short.ogg"), other.source)
        val unknown = dispatch(PrayerAlert(true, AlertMode.ADHAN, "adhan.nowhere"))
        assertEquals(SoundSource.Asset("sounds/full.ogg"), unknown.source)
        // Nothing of the library on the phone at all: Android itself plays the backup Adhan with the notification.
        files.clear()
        AlertLog.clear(app); nm.cancelAll()
        val s = AlertSettings(enabled = true)
        AlertDispatcher.dispatch(app, SimPhone.DUBAI, s, Prayer.ASR, date, at, s.alert(Prayer.ASR), test = false, firedAtMs = at.toEpochMilli())
        assertNull(shadowOf(app).nextStartedService)
        assertEquals(AlertOutcome.BACKUP_SOUND, AlertLog.all(app).single().outcome)
        assertEquals(AlertNotifications.CHANNEL_BACKUP, shadowOf(nm).allNotifications.single().channelId)
    }
}
