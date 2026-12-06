package com.noor.app.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.app.R

/**
 * Minhad's mark as the welcome draws it, and the sign tile of "What's new". (0.25 to 0.32 also drew a symbol here for
 * each thing the welcome asked for; since 0.33 the welcome's pictures are the sky's own, [WelcomeSky].)
 */

/**
 * Where the crescent and its star sit in the mark's drawing (`ic_splash_mark`, written by tools/brand/logo.py: the
 * crescent's circle is centred on 54.21, 54 with radius 19 in a field of 108: since 0.26 the crescent is in the
 * middle of the icon and the star inside its curve). The welcome shows the mark without the
 * launcher's margins, so it needs to know.
 */
internal object Mark {
    const val FIELD = 108f
    const val CX = 54.21f
    const val CY = 54f
    const val R = 19f
    /** The side of the square that holds the crescent and its star with a little air, as a part of the field. */
    const val BOX = 2f * (R + 3f) / FIELD
}

/** The mark alone, its crescent [crescent] across, in a box that just holds it. */
@Composable
internal fun MinhadMark(crescent: Dp, modifier: Modifier = Modifier) {
    val mark = painterResource(R.drawable.ic_splash_mark)
    val field = crescent * (Mark.FIELD / (2f * Mark.R))
    Canvas(modifier.size(field * Mark.BOX).clearAndSetSemantics { }) { drawMark(mark, field.toPx(), center) }
}

/** Draws the mark's whole field, [field] px across, with the crescent's centre at [at]. */
internal fun DrawScope.drawMark(mark: Painter, field: Float, at: Offset, alpha: Float = 1f) {
    translate(at.x - field * Mark.CX / Mark.FIELD, at.y - field * Mark.CY / Mark.FIELD) { with(mark) { draw(Size(field, field), alpha = alpha) } }
}

/**
 * A sign on a small sky of its colour (0.26): the same disc as every sign of the app
 * ([com.noor.app.ui.settings.IconTile]) and the home screen's prayers, larger. "What's new" has its rows on these
 * (until 0.32 the welcome's cover had four of them too).
 */
@Composable
internal fun SignTile(sign: Painter, tint: Color, side: Dp = 46.dp, modifier: Modifier = Modifier) {
    val look = androidx.compose.runtime.remember(tint) { com.noor.app.ui.settings.IconTileLook.of(tint) }
    Box(modifier.size(side).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side)) {
            val r = size.minDimension / 2f
            drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
            drawCircle(Color.White.copy(alpha = 0.18f), r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        Icon(sign, null, tint = look.glyph, modifier = Modifier.size(side * 0.52f))
    }
}
