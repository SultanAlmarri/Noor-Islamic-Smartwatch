package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.alerts.AdhanService
import com.noor.app.adhan.VoiceEnvelope
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * (26 December 2026) The light round the Adhan page's bell: there only while a prayer's Adhan sounds on this phone (not for an
 * alarm of the user's), as bright as the voice is loud at that moment, the outer rings later, dark in its pauses; steady
 * where nothing may move; gone with the sound.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-hdpi")
class SoundingLightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Suppress("UNCHECKED_CAST")
    private val playing = AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<AdhanService.Playing?>
    private var motion by mutableStateOf(true)
    private var at: Int? = null
    private lateinit var light: SoundingLight
    private val makkah = AdhanService.Playing("Dhuhr", "", 0L, prayer = Prayer.DHUHR, asset = "sounds/adhan_makkah.ogg")

    @After fun silent() { playing.value = null }

    private fun settle(ms: Long = 800) { repeat(20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); Thread.sleep(5) }; rule.mainClock.advanceTimeBy(ms) }
    private fun rings() = List(SoundingLight.RINGS) { light.bright(it) }

    @Test fun lightOnlyWhileAnAdhanSounds() {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalAmbientMotion provides motion) { light = rememberSoundingLight { at } } }
        val dark = List(SoundingLight.RINGS) { 0f }; val steady = List(SoundingLight.RINGS) { SoundingLight.STEADY }
        settle(); assertEquals("nothing sounds", null to dark, light.prayer to rings())
        playing.value = makkah.copy(alarmId = 3, prayer = Prayer.FAJR); settle()
        assertEquals("an alarm of the user's", null to dark, light.prayer to rings())
        playing.value = makkah.copy(asset = null, file = "mine.mp3"); settle()
        assertEquals("a sound whose loudness is not known", Prayer.DHUHR to steady, light.prayer to rings())
        motion = false; playing.value = makkah; at = 20_000; settle()
        assertEquals("nothing may move", Prayer.DHUHR to steady, light.prayer to rings())
        motion = true; at = null; playing.value = makkah.copy(atMs = 1L); settle()
        assertEquals("nothing is heard yet", Prayer.DHUHR to dark, light.prayer to rings())
        at = 20_000; playing.value = makkah.copy(atMs = 2L); settle()
        assertTrue("the light does not follow the voice: ${rings()}", light.prayer == Prayer.DHUHR && rings() != steady)
        assertEquals("not all there", Prayer.DHUHR to 1f, light.lit to light.here.value)
        // It goes out softly, and so does the sign in the list: in steps, and within a quarter of a second.
        playing.value = null; val out = mutableListOf(light.here.value)
        repeat(4) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        repeat(16) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); out += light.here.value }
        assertTrue("at a stroke: $out", out.zipWithNext { a, b -> a - b }.max() < 0.5f && out.any { it in 0.1f..0.9f })
        assertEquals("not out", Triple(null, 0f, dark), Triple(light.lit, light.here.value, rings()))
        settle(); assertEquals("over", null to dark, light.prayer to rings())
    }

    @Test fun asBrightAsTheVoiceIsLoudAndTheOuterRingsLater() {
        val voice = VoiceEnvelope.load(RuntimeEnvironment.getApplication(), makkah.asset)!!
        val l = SoundingLight()
        for (ms in 0L..voice.lengthMs step 370) {
            l.at(ms, voice)
            for (k in 0 until SoundingLight.RINGS) assertEquals("ring $k at $ms ms", voice.at(ms - k * SoundingLight.LATER_MS), l.bright(k), 0f)
        }
        val quiet = (0L..voice.lengthMs step 50).filter { voice.at(it) < 0.02f }
        assertTrue("this Adhan has pauses", quiet.isNotEmpty())
    }
}
