package com.noor.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.NoorTheme
import kotlin.math.max

/**
 * The first thing on a tab's page (0.15): a large pane of glass lit from one corner by Noor's gold, a medallion with
 * the page's sign in it, and in big type what the page is about now (the next Adhan, the place the times are for).
 * [overline] is a quiet line over the [title]; [trailing] holds a control (a switch); [below] runs under it all,
 * the width of the card. The whole card is [onClick] when given. (0.25) [titleSize]: smaller where the title names
 * a control beside a switch ("Prayer alerts") and must keep to one line on a 360 dp phone.
 */
@Composable
fun HeroCard(
    icon: Painter,
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    titleSize: androidx.compose.ui.unit.TextUnit = 24.sp,
    /** (25 December 2026) What the [subtitle] will say is not known yet: it holds the line's place, neither seen nor read out. */
    subtitleHeld: Boolean = false,
    /** (25 December 2026) What the [subtitle] says in fewer words, for where it does not fit on one line ([OneOf]). */
    subtitleShorter: List<String> = emptyList(),
    /** (26 December 2026) What is drawn about the round seal, in the space the card leaves round it. */
    seal: Modifier = Modifier,
) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(30.dp)
    val glow = c.gold.copy(alpha = if (c.isDark) 0.26f else 0.20f)
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier.then(if (onClick != null) Modifier.pressScale(source, 0.98f) else Modifier).fillMaxWidth().clip(shape).background(c.glassRaised)
            .drawBehind {
                // (0.21) Lit from the medallion's corner: the right one in Arabic (it was the left in both languages).
                val corner = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) 0.88f else 0.12f
                drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), center = Offset(size.width * corner, 0f), radius = max(size.width, size.height) * 0.85f))
            }
            .glassEdge(shape, c.glassEdge, c.glassEdgeLow)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClickLabel = onClickLabel, onClick = withTick(onClick)) else Modifier)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints {
        // (Journeys, 25 December 2026) No word of the title breaks: on a narrow screen it is written smaller, and where that
        // would make it too small the seal gives it its place (German's "Gebetserinnerungen", 320 dp or large text).
        // (26 December: then as small as it takes. Held at 0.6 of its size it broke with the phone's text at 1.7 and more,
        // where half of it is still as large as the title is on other phones. And each distance rounded by itself, as it is laid out.)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val head = MaterialTheme.typography.headlineSmall.copy(fontSize = titleSize, lineHeight = titleSize * 1.25f, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
        val whole = constraints.maxWidth - if (trailing == null) 0 else with(density) { 12.dp.roundToPx() + 52.dp.roundToPx() }
        val beside = whole - with(density) { 56.dp.roundToPx() + 16.dp.roundToPx() }
        val (sealed, titleScale) = androidx.compose.runtime.remember(title, head, whole, beside, density) {
            val k = measurer.scaleForWords(title.breakable(), head, beside)
            if (k >= 0.78f) true to k else false to measurer.scaleForWords(title.breakable(), head, whole)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (sealed) { Box(seal) { Medallion(icon) }; Spacer(Modifier.width(16.dp)) }
            Column(Modifier.weight(1f)) {
                // (0.21: two lines at most; on one, large text cut "PRAYER TIMES ARE FOR" to "PRAYER TIMES".)
                // (Polish hunt, 16 December 2026: three; with the phone's text at 2.0 two lines cut it to "PRAYER TIMES ARE …".)
                if (overline != null) Text(overline.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), color = c.goldText, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 1.0.sp, fontWeight = FontWeight.SemiBold))
                Text(title.breakable(), Modifier.saying(title), color = c.textPrimary, style = head.scaled(titleScale))
                if (subtitle != null) OneOf(listOf(subtitle) + subtitleShorter, MaterialTheme.typography.bodyMedium, subtitleColor ?: c.textSecondary,
                    Modifier.padding(top = 2.dp).then(if (subtitleHeld) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier))
            }
            if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
        }
        }
        below?.invoke(this)
    }
}

/**
 * (25 December 2026) The first of [says] that fits on one line of the room there truly is (worked out beside it from the sizes
 * of the things around, it was two pixels too much); else the first of the shorter ones whose letters need be only a little
 * smaller for that; else the last, over as many lines as it takes. No word is broken in any case ([WholeWords]).
 */
@Composable
internal fun OneOf(says: List<String>, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier = Modifier) {
    if (says.size == 1) return WholeWords(says[0], style, color, modifier)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val fits = androidx.compose.runtime.remember(says, style, constraints.maxWidth, androidx.compose.ui.platform.LocalDensity.current) {
            val k = says.map { measurer.scaleForWords(it, style, constraints.maxWidth, asOneLine = true) }
            k.indexOfFirst { it == 1f }.takeIf { it >= 0 } ?: (1 until says.size).firstOrNull { k[it] >= 0.9f }
        }
        WholeWords(says[fits ?: says.lastIndex], style, color, asOneLine = fits != null)
    }
}

/** A round seal of gold with a sign in it, for hero cards. */
@Composable
fun Medallion(icon: Painter, size: androidx.compose.ui.unit.Dp = 56.dp) {
    val c = NoorTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFF6E7C4), Color(0xFFE3C27E), Color(0xFFB98F45)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color(0xFF1C1407), modifier = Modifier.size(size * 0.5f))
    }
}
