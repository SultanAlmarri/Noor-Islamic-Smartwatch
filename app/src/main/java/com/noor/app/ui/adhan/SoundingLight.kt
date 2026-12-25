package com.noor.app.ui.adhan

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import com.noor.app.ui.components.NoorMotion
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * (25 December 2026) The light round the Adhan page's bell while a prayer's Adhan truly sounds on this phone, and only then:
 * three rings, still in their places, as bright as the muezzin's voice is loud, the outer ones a moment later, as a sound
 * goes out from where it is made. In his pauses they are dark. The loudness is the one the ringing screen's light follows
 * ([VoiceEnvelope]); a sound without one (the user's own) has them in a steady light, and so has everything with "Remove
 * animations" or in Battery Saver. It comes up and goes out softly. [prayer]: whose Adhan it is, null while none sounds.
 */
@Stable
internal class SoundingLight {
    var prayer: Prayer? by mutableStateOf(null)
        internal set
    /** Whose sign in the list is lit: [prayer]'s, and still while the light goes out after the sound. */
    var lit: Prayer? by mutableStateOf(null)
        internal set
    /** How much of the light is there, 0 to 1. Read in the drawing. */
    internal val here = Animatable(0f)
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
        if (p == null) {
            if (moves) light.here.animateTo(0f, tween(220, easing = NoorMotion.Ease)) else light.here.snapTo(0f)
            light.lit = null; light.dark(); return@LaunchedEffect
        }
        light.lit = p.prayer
        launch { if (moves) light.here.animateTo(1f, tween(300, easing = NoorMotion.Ease)) else light.here.snapTo(1f) }
        val voice = withContext(Dispatchers.IO) { if (p.loop) null else VoiceEnvelope.load(context, p.asset) }
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (voice == null || !moves) { light.at(0, null); return@LaunchedEffect }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Where the sound is, asked twice a second and counted on between; its light 20 times a second, as the voice
            // was measured (between them nothing wakes: an Adhan lasts minutes).
            // (No place in the sound: nothing is heard yet, or for the moment. Then they are dark.)
            var at = -1L; var asked = -500L; var saves = false
            while (true) {
                withFrameNanos {
                    val now = SystemClock.elapsedRealtime()
                    if (now - asked >= 500) { asked = now; saves = power?.isPowerSaveMode == true; at = position()?.toLong() ?: -1 }
                    if (saves) light.at(0, null) else if (at < 0) light.dark() else light.at(at + (now - asked), voice)
                }
                delay(40)
            }
        }
    }
    return light
}

/** On a prayer's sign while its Adhan sounds: one ring, still (what moves is round the bell alone). */
internal fun Modifier.soundingRing(light: SoundingLight, prayer: Prayer, color: Color): Modifier = drawBehind {
    if (light.lit == prayer) drawCircle(color.copy(alpha = light.here.value), radius = size.minDimension / 2 + 3.dp.toPx(), style = Stroke(1.75.dp.toPx()))
}

/** One ring's strokes, one over the other: how wide (dp), how much of its light. */
private val SOFT = listOf(4f to 0.2f, 2.5f to 0.3f, 1f to 0.5f)

/** On the round seal: [light]'s rings about it, in the space the card leaves round it. */
internal fun Modifier.soundingRings(light: SoundingLight, color: Color): Modifier = drawBehind {
    if (light.lit == null) return@drawBehind
    // (Light, not lines: each is bright in its middle and soft to both sides, and they end 2 dp before the words beside the seal.)
    for (k in 0 until SoundingLight.RINGS) {
        val b = light.bright(k) * light.here.value * (0.72f - 0.2f * k); val r = size.minDimension / 2 + (4f + 4f * k).dp.toPx()
        if (b > 0.01f) for ((wide, share) in SOFT) drawCircle(color.copy(alpha = b * share), radius = r, style = Stroke(wide.dp.toPx()))
    }
}
