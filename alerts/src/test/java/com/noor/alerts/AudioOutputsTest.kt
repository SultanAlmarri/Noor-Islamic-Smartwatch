package com.noor.alerts

import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Vibrator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import java.time.Duration

/**
 * (0.33) A watch with no speaker. The Adhan cannot be heard there: it vibrates as well, whatever the vibration setting
 * (until 0.32, with vibration off, the prayer passed with a notification saying a sound was playing). A phone, or a
 * watch with a speaker or headphones, is as before. Robolectric, no watch. One test method (see AlertReliabilityTest).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AudioOutputsTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    private fun out(type: Int): AudioDeviceInfo = AudioDeviceInfoBuilder.newBuilder().setType(type).build()

    @Test fun aDeviceThatCannotBeHeardVibrates() {
        val speaker = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val earpiece = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        // A phone: a speaker and an earpiece. A watch with a speaker. Bluetooth headphones on a watch without one.
        assertFalse(AudioOutputs.silent(listOf(earpiece, speaker, AudioDeviceInfo.TYPE_TELEPHONY), audioOutputFeature = true, watch = false))
        assertFalse(AudioOutputs.silent(listOf(speaker), audioOutputFeature = true, watch = true))
        assertFalse(AudioOutputs.silent(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), audioOutputFeature = false, watch = true))
        // An output this version does not know (a new kind of headphones) counts as heard.
        assertFalse(AudioOutputs.silent(listOf(9_999), audioOutputFeature = true, watch = true))
        // Nothing listed, on a phone, or on a watch that declares audio output: not known to be silent; as before.
        assertFalse(AudioOutputs.silent(emptyList(), audioOutputFeature = false, watch = false))
        assertFalse(AudioOutputs.silent(emptyList(), audioOutputFeature = true, watch = true))
        // A watch that declares no audio output and lists none; a device whose only outputs nobody hears.
        assertTrue(AudioOutputs.silent(emptyList(), audioOutputFeature = false, watch = true))
        assertTrue(AudioOutputs.silent(listOf(earpiece, AudioDeviceInfo.TYPE_TELEPHONY), audioOutputFeature = true, watch = false))

        // Through Android's audio service, and the Adhan's service itself.
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        val real = app.getSystemService(Vibrator::class.java)
        val vibrator = shadowOf(real)
        fun play(vibrate: Boolean): Boolean {
            real.cancel()
            // (Robolectric keeps the last vibration's parts: a new list means the vibrator was asked again.)
            val before = runCatching { vibrator.vibrationEffectSegments }.getOrNull()
            val req = PlayRequest(notificationId = 31, title = "Asr", body = "3:24 PM", atMs = System.currentTimeMillis(), detail = null, stopLabel = "Stop",
                source = SoundSource.LocalFile(java.io.File("/data/ok/adhan.ogg")), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = vibrate, keepNotification = true, logId = 0L, fallback = null)
            val service = org.robolectric.Robolectric.buildService(AdhanService::class.java, req.toIntent(app)).create().startCommand(0, 1)
            val buzzing = vibrator.isVibrating || runCatching { vibrator.vibrationEffectSegments }.getOrNull().let { it != null && it !== before }
            service.destroy()
            return buzzing
        }
        audio.setOutputDevices(listOf(out(earpiece), out(speaker)))
        assertFalse(AudioOutputs.silentDevice(app))
        assertFalse("a device with a speaker, vibration off: no vibration, as before", play(vibrate = false))
        assertTrue(play(vibrate = true))

        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)
        audio.setOutputDevices(emptyList())
        assertTrue("a watch that lists no output and declares none", AudioOutputs.silentDevice(app))
        assertTrue("a watch with no speaker vibrates for the Adhan, vibration off or not", play(vibrate = false))
        // Bluetooth headphones connected: heard again.
        audio.setOutputDevices(listOf(out(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
        assertFalse(AudioOutputs.silentDevice(app))
        assertFalse(play(vibrate = false))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }
}
