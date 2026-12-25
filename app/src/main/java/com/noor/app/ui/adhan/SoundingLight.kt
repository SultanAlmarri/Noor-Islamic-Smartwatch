package com.noor.app.ui.adhan

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.noor.alerts.AdhanService
import com.noor.app.adhan.VoiceEnvelope
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * (25 December 2026) The light round the Adhan page's bell while a prayer's Adhan truly sounds on this phone, and only then:
 * three rings, still in their places, as bright as the muezzin's voice is loud, the outer ones a moment later, as a sound
 * goes out from where it is made. In his pauses they are dark. The loudness is the one the ringing screen's light follows
 * ([VoiceEnvelope]); a sound without one (the user's own) has them in a steady light, and so has everything with "Remove
 * animations" or in Battery Saver. [prayer]: whose Adhan it is, null while none sounds.
 */
@Stable
internal class SoundingLight {
    var prayer: Prayer? by mutableStateOf(null)
        internal set
    /** How bright the rings are, from the inner one: 0 to 1 each. Read in the drawing. */
    private val rings = List(RINGS) { mutableFloatStateOf(0f) }
    fun bright(ring: Int): Float = rings[ring].floatValue

    /** The rings at [ms] into a sound whose loudness is [voice]; steady without one. */
    internal fun at(ms: Long, voice: VoiceEnvelope?) { for (k in 0 until RINGS) rings[k].floatValue = if (voice == null) STEADY else voice.at(ms - k * LATER_MS) }
    internal fun dark() { rings.forEach { it.floatValue = 0f } }

    companion object {
        const val RINGS = 3
        /** How much later the light reaches each next ring. */
        const val LATER_MS = 220L
        const val STEADY = 0.6f
    }
}

/** Whose Adhan (or alert with a sound) this is; null for none, and for an alarm of the user's, which is no Adhan. */
internal fun soundingPrayer(playing: AdhanService.Playing?): Prayer? = playing?.takeIf { it.alarmId == 0 }?.prayer

/** [SoundingLight] of what sounds now; [position]: where in its sound the service is (ms), null while it is not known. */
@Composable
internal fun rememberSoundingLight(position: () -> Int? = { AdhanService.progress?.positionMs }): SoundingLight {
    val light = remember { SoundingLight() }
    val context = LocalContext.current
    val moves = LocalAmbientMotion.current
    val owner = LocalLifecycleOwner.current
    val playing by AdhanService.nowPlaying.collectAsStateWithLifecycle()
    LaunchedEffect(playing, moves) {
        val p = playing?.takeIf { soundingPrayer(it) != null }
        light.prayer = p?.prayer
        if (p == null) { light.dark(); return@LaunchedEffect }
        val voice = withContext(Dispatchers.IO) { if (p.loop) null else VoiceEnvelope.load(context, p.asset) }
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        light.at(0, null)
        if (voice == null || !moves) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Where the sound is, asked twice a second and counted on between; its light 20 times a second, as the voice
            // was measured (between them nothing wakes: an Adhan lasts minutes).
            var at = -1L; var asked = -500L
            while (true) {
                withFrameNanos {
                    val now = SystemClock.elapsedRealtime()
                    if (now - asked >= 500) { asked = now; at = if (power?.isPowerSaveMode == true) -1 else position()?.toLong() ?: -1 }
                    light.at(at + (now - asked), voice.takeIf { at >= 0 })
                }
                delay(40)
            }
        }
    }
    return light
}

/** On a prayer's sign while its Adhan sounds: one ring, still (what moves is round the bell alone). */
internal fun Modifier.soundingRing(sounds: Boolean, color: Color): Modifier = if (!sounds) this else drawBehind {
    drawCircle(color, radius = size.minDimension / 2 + 3.dp.toPx(), style = Stroke(1.75.dp.toPx()))
}

/** On the round seal: [light]'s rings about it, in the space the card leaves round it. */
internal fun Modifier.soundingRings(light: SoundingLight, color: Color): Modifier = drawBehind {
    if (light.prayer == null) return@drawBehind
    for (k in 0 until SoundingLight.RINGS) {
        val b = light.bright(k) * (0.8f - 0.22f * k)
        if (b > 0.01f) drawCircle(color.copy(alpha = b), radius = size.minDimension / 2 + (5 + 5 * k).dp.toPx(), style = Stroke(1.75.dp.toPx()))
    }
}
