package com.noor.app.ui.components.alive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * (25 December 2026) The pane behind the chosen one of several (a segment, a day, a tab) glides from the old place to the
 * new, instead of vanishing here and appearing there: one sees what was left and what was chosen.
 *
 *     val glide = rememberGlidingChoice(chosen)
 *     Row(Modifier.glidingPane(glide) { place -> drawRoundRect(gold, place.topLeft, place.size, corner) }) {
 *         options.forEach { o -> Option(o, Modifier.glideStop(glide, o, ink, chosenInk)) }
 *     }
 *
 * It is there [GLIDE_MS] later and stops without swinging; a new touch on the way turns it from where it is. It glides only
 * for a new choice: as the page opens, when the page is laid out anew (turned, unfolded, larger text) and with Android's
 * "Remove animations" it simply is in its place. Right to left needs nothing: the places are the real ones. The options are
 * whole and can be touched at every moment: only the pane moves, and only its drawing.
 */
@Composable
fun rememberGlidingChoice(chosen: Any?): GlidingChoice {
    val scope = rememberCoroutineScope()
    val moves = LocalAmbientMotion.current
    val g = remember { GlidingChoice(scope, chosen) }
    SideEffect { g.choose(chosen, moves) }
    return g
}

/** How long the pane is on its way: with the two frames until it moves, done within 300 ms of the touch. */
const val GLIDE_MS = 260

@Stable
class GlidingChoice internal constructor(private val scope: CoroutineScope, private var chosen: Any?) {
    private var moves = true
    private var around: LayoutCoordinates? = null
    private val stops = mutableMapOf<Any?, LayoutCoordinates>()
    private val at = Animatable(Rect.Zero, Rect.VectorConverter)
    /** The choice the pane stands at or is on its way to, and its place; null before it was first placed. */
    private var goal: Pair<Any?, Rect>? = null

    /** Where the pane is now, on what [glidingPane] is on; null while the chosen one is not on the page. Read in the drawing. */
    val place: Rect? get() = at.value.takeIf { !it.isEmpty }
    /** Whether it is on its way. */
    val moving: Boolean get() = at.isRunning

    internal fun choose(new: Any?, moves: Boolean) { this.moves = moves; if (new != chosen) { chosen = new; settle() } }
    internal fun around(c: LayoutCoordinates) { around = c; settle() }
    internal fun stop(key: Any?, c: LayoutCoordinates) { stops[key] = c; if (key == chosen) settle() }
    /** The pane's place as [key]'s option has it. */
    internal fun placeOn(key: Any?): Rect? {
        val home = around?.takeIf { it.isAttached } ?: return null
        val stop = stops[key]?.takeIf { it.isAttached } ?: return null
        return place?.translate(-home.localBoundingBoxOf(stop, clipBounds = false).topLeft)
    }

    private fun settle() {
        val home = around?.takeIf { it.isAttached } ?: return
        val to = stops[chosen]?.takeIf { it.isAttached }?.let { home.localBoundingBoxOf(it, clipBounds = false) }
        val had = goal
        when {
            to == null || to.isEmpty -> { goal = null; if (had != null) go { at.snapTo(Rect.Zero) } }
            had != null && had.first == chosen && had.second == to -> Unit
            else -> {
                goal = chosen to to
                // (The same choice in another place: the page was laid out anew. Still on its way, it goes on to the new place.)
                if (moves && had != null && (had.first != chosen || at.isRunning)) go { at.animateTo(to, tween(GLIDE_MS, easing = NoorMotion.Ease)) }
                else go { at.snapTo(to) }
            }
        }
    }
    private fun go(move: suspend () -> Unit) { scope.launch(start = CoroutineStart.UNDISPATCHED) { move() } }
}

/** On what holds the options: draws the [pane] behind them, at the place it has now. */
fun Modifier.glidingPane(glide: GlidingChoice, pane: DrawScope.(place: Rect) -> Unit): Modifier =
    onPlaced { glide.around(it) }.drawBehind { glide.place?.let { pane(it) } }

/**
 * On each option: a place the pane can stand at, by the option's [key] (the same that is given as chosen). With both inks,
 * the option's words are in [chosenInk] as far as the pane is under them while it passes, and in [ink] beside it, so that
 * they can be read at every moment. At rest the option draws itself.
 */
fun Modifier.glideStop(glide: GlidingChoice, key: Any?, ink: Color = Color.Unspecified, chosenInk: Color = Color.Unspecified): Modifier =
    onPlaced { glide.stop(key, it) }.then(if (!ink.isSpecified || !chosenInk.isSpecified) Modifier else Modifier.drawWithContent {
        val pane = if (glide.moving) glide.placeOn(key) else null
        if (pane == null) drawContent()
        else drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            drawContent()
            clipRect(pane.left, pane.top, pane.right, pane.bottom, ClipOp.Difference) { drawRect(ink, blendMode = BlendMode.SrcIn) }
            clipRect(pane.left, pane.top, pane.right, pane.bottom) { drawRect(chosenInk, blendMode = BlendMode.SrcIn) }
            canvas.restore()
        }
    })
