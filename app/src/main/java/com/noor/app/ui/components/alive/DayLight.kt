package com.noor.app.ui.components.alive

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.Prayer
import java.lang.ref.WeakReference
import kotlin.math.PI
import kotlin.math.sin

/**
 * The day's light (the living app, A2). As the list of the six prayers is opened, light goes through their signs once, from the
 * first one in view to the last: in each it leaves the Sun or the Moon the sign draws, goes out to the rim and is gone, and the
 * sign is as it was. The signs behind the tab bar are left out, so that it always ends on one that is seen.
 *
 * It begins when the page has come up ([BEGIN_MS]) and is over 550 ms after the touch. Once for each time the page is opened: not
 * on scrolling back, nor on coming back from a prayer's own page; never with "Remove animations" or Battery Saver. It is read
 * while drawing only: nothing is composed again for it, nothing waits for it, and at rest there is nothing of it.
 */
@Stable
internal class DayLight(private val footPx: Float) {
    private val at = Animatable(0f)
    private var goes by mutableStateOf(false)
    private var begun = false
    private val inView = BooleanArray(Prayer.entries.size)
    private var signs = emptyList<Prayer>()

    /** Where [p]'s sign lies on the screen, told until the light sets out. */
    fun lies(p: Prayer, c: LayoutCoordinates) {
        if (begun || !c.isAttached) return
        val root = c.findRootCoordinates()
        val top = root.localPositionOf(c, Offset.Zero).y
        inView[p.ordinal] = top >= 0f && top + 0.75f * c.size.height <= root.size.height - footPx
    }

    suspend fun pass() {
        println("LIGHT pass, begun=$begun")
        if (begun) return
        // (Counted in frames, as the page's own coming up is, so a slow first frame puts both off alike.)
        Animatable(0f).animateTo(1f, tween(BEGIN_MS, easing = LinearEasing))
        signs = Prayer.entries.filter { inView[it.ordinal] }
        println("LIGHT sets out: $signs")
        begun = true
        goes = true
        try { at.animateTo(1f, tween(PASS_MS, easing = LinearEasing)) } catch (e: Throwable) { println("LIGHT cut off: $e"); throw e } finally { goes = false; println("LIGHT over at ${at.value}") }
    }

    /** How far the light has come in [p]'s sign, from its Sun (0) to its rim (1); null where there is none now. */
    fun on(p: Prayer): Float? = if (!goes) null else of(signs.indexOf(p), signs.size, at.value)

    companion object {
        /** The page stands at 80 % of its fade between two tabs (NoorMotion.Standard on NoorMotion.Ease). */
        const val BEGIN_MS = 125
        const val PASS_MS = 410
        /** One sign's share of it; the next one begins while it still shines. */
        private const val SHARE = 0.4f

        fun of(sign: Int, signs: Int, t: Float): Float? {
            if (sign < 0) return null
            val share = if (signs == 1) 1f else SHARE
            val u = (t - sign * (1f - share) / (signs - 1).coerceAtLeast(1)) / share
            return u.takeIf { it > 0f && it < 1f }
        }

        /** The page that has had its light: coming back to it from a page it opened is no new opening. */
        internal var had = WeakReference<LifecycleOwner>(null)
    }
}

/** The day's light for a list that is being opened, [foot] of the screen being covered (the tab bar); null when there is none. */
@Composable
internal fun rememberDayLight(foot: Dp): DayLight? {
    val moves = LocalAmbientMotion.current
    val context = LocalContext.current
    val page = LocalLifecycleOwner.current
    val footPx = with(LocalDensity.current) { foot.toPx() }
    androidx.compose.runtime.DisposableEffect(Unit) { println("LIGHT page there"); onDispose { println("LIGHT page gone") } }
    return remember {
        val saver = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
        println("LIGHT asked: moves=$moves saver=$saver had=${DayLight.had.get() === page}")
        if (!moves || saver || DayLight.had.get() === page) null else DayLight(footPx).also { DayLight.had = WeakReference(page) }
    }
}

/**
 * The light in [p]'s small sky (of radius [r]), [u] of its way from the Sun to the rim: a soft ring, added to the sky as light is.
 * The sky round the white sign keeps its depth, so the sign stays plain to see. [strength]: less in a sky that is dim.
 */
internal fun DrawScope.dayLight(p: Prayer, u: Float, r: Float, strength: Float) {
    val ring = 0.16f + 0.95f * u
    val wide = 0.42f
    val s = sin(PI * u).toFloat()
    val lum = s * s * strength * if (p.isNight) 0.42f else 0.34f
    val c = p.light
    // (The ring's two slopes; before it has left the Sun, only the part outside its middle is drawn.)
    val reach = ring + wide
    val from = ring - wide
    val stops = buildList {
        if (from >= 0f) { add(0f to c.copy(alpha = 0f)); add(from / reach to c.copy(alpha = 0f)) } else add(0f to c.copy(alpha = lum * (1f - ring / wide).coerceIn(0f, 1f)))
        add(ring / reach to c.copy(alpha = lum))
        add(1f to c.copy(alpha = 0f))
    }.toTypedArray()
    drawCircle(Brush.radialGradient(*stops, center = center + p.sun * r, radius = reach * r), r, center, blendMode = BlendMode.Plus)
}

private val Prayer.isNight get() = this == Prayer.FAJR || this == Prayer.ISHA

/** Where the sign's Sun or Moon stands, from the sign's middle, in its radius (Fajr's: the glow under the horizon). */
private val Prayer.sun: Offset get() = when (this) {
    Prayer.FAJR -> Offset(0f, 0.25f)
    Prayer.SHURUQ -> Offset(0f, 0.17f)
    Prayer.DHUHR -> Offset.Zero
    Prayer.ASR -> Offset(-0.19f, -0.21f)
    Prayer.MAGHRIB -> Offset(0f, 0.12f)
    Prayer.ISHA -> Offset.Zero
}

/** The light's own colour at that hour. */
private val Prayer.light: Color get() = when (this) {
    Prayer.FAJR -> Color(0xFF9DBEFF)
    Prayer.SHURUQ -> Color(0xFFFFD39A)
    Prayer.DHUHR -> Color(0xFFFFF4D6)
    Prayer.ASR -> Color(0xFFFFDFA6)
    Prayer.MAGHRIB -> Color(0xFFFFB27E)
    Prayer.ISHA -> Color(0xFFB4C6FF)
}
