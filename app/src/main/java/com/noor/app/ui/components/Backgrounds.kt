package com.noor.app.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.noor.app.ui.theme.NoorTheme
import kotlin.math.cos
import kotlin.math.sin

/** Design tokens shared by every screen: one corner radius family, one spacing scale. */
object Noor {
    val CardRadius = 26.dp
    val RowRadius = 14.dp
    val ScreenPadding = 20.dp
    val Gap = 14.dp
}

/** The app's background (0.15): the sky of the moment at the user's place ([com.noor.app.ui.theme.SkyBackdrop]). */
@Composable
fun NoorBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // (25 December 2026) The page's sky lives (ui/components/alive/LivingBackdrop.kt); while the place is not known yet it is
    // the still sky, as until then. What stands on it keeps its place either way.
    val light = com.noor.app.ui.components.alive.LocalPageLight.current
    val life = androidx.compose.runtime.remember { com.noor.app.ui.components.alive.BackdropLife() }
    Box(modifier.fillMaxSize().nestedScroll(life.scrolls)) {
        if (light != null) com.noor.app.ui.components.alive.LivingBackdrop(light, life)
        else com.noor.app.ui.theme.SkyBackdrop()
        androidx.compose.runtime.CompositionLocalProvider(com.noor.app.ui.components.alive.LocalBackdropLife provides life) { content() }
    }
}

/** The lit edge of a pane of glass: bright along its top, fading towards its foot. */
fun Modifier.glassEdge(shape: androidx.compose.ui.graphics.Shape, top: Color, low: Color, width: Dp = 0.75.dp): Modifier =
    border(width, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, low)), shape)

/**
 * A card (0.15): a pane of glass over the page's sky, with a lit upper edge. [highlighted] is a lighter glass, for
 * what is chosen or comes first.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = Noor.CardRadius,
    padding: Dp = 20.dp,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .clip(shape)
            .background(if (highlighted) c.glassRaised else c.glass)
            .glassEdge(shape, c.glassEdge, c.glassEdgeLow)
            .padding(padding),
        content = content,
    )
}

/** The large title at the top of each tab, with an optional quiet line under it. */
@Composable
fun ScreenTitle(title: String, subtitle: String? = null, leading: (@Composable () -> Unit)? = null) {
    val c = NoorTheme.colors
    // Tightened letters suit Latin titles only: Arabic is joined writing, and Android measures spaced Arabic shorter
    // than it draws it, so "الإعدادات" broke its last letter onto a second line (0.9.8).
    val arabic = title.any { it in '\u0600'..'\u06FF' || it in '\u0980'..'\u09FF' } // (0.34: Bengali's stacked letters too)
    Column(Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp)) {
        androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineLarge.copy(
            fontSize = androidx.compose.ui.unit.TextUnit(32f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            letterSpacing = androidx.compose.ui.unit.TextUnit(if (arabic) 0f else -0.4f, androidx.compose.ui.unit.TextUnitType.Sp)),
            color = c.textPrimary, modifier = Modifier.semantics { heading() })
        if (subtitle != null || leading != null) androidx.compose.foundation.layout.Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp),
        ) {
            leading?.invoke()
            if (subtitle != null) androidx.compose.material3.Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
    }
}

/**
 * Noor's small action: a pill 36 dp high with a full 48 dp touch target around it. (0.25, second review: the second
 * kind of button, [TonalColors]: the text's ink on a neutral fill. It was gold on a wash of gold.)
 */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Box(
        modifier.minimumInteractiveComponentSize().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
            indication = null, interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Box(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50)).background(TonalColors.fill(c)).padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Text(text, style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = TonalColors.label(c), maxLines = 1)
        }
    }
}

/** Thin separator between rows of a grouped list. */
@Composable
fun Hairline(modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    Box(modifier.fillMaxWidth().padding(start = inset).height(0.5.dp).background(NoorTheme.colors.separator))
}

/** The eight-pointed star (khatam): two squares rotated 45 degrees. Used sparingly as Noor's mark. */
fun DrawScope.khatam(center: Offset, outer: Float, color: Color, strokeWidth: Float) {
    val inner = outer * 0.72f
    val path = Path().apply {
        for (i in 0 until 16) {
            val ang = Math.toRadians(-90.0 + i * 22.5)
            val rr = if (i % 2 == 0) outer else inner
            val px = center.x + (rr * cos(ang)).toFloat(); val py = center.y + (rr * sin(ang)).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    drawPath(path, color, style = Stroke(strokeWidth))
}

/** A faint khatam watermark for hero cards. */
@Composable
fun KhatamWatermark(modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    Canvas(modifier) {
        val r = size.minDimension / 2f
        khatam(center, r, c.gold.copy(alpha = if (c.isDark) 0.07f else 0.09f), 1.2.dp.toPx())
        khatam(center, r * 0.62f, c.gold.copy(alpha = if (c.isDark) 0.05f else 0.07f), 1.dp.toPx())
    }
}
