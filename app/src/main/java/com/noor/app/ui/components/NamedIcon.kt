package com.noor.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * (0.35, the owner, 7 December 2026: "when you can use an icon instead of using words, do that. Don't overdo it ... the
 * user can click the icons and it would tell them what it means ... but should be pretty obvious") Signs in place of
 * words, and how a sign still says its word: in a small tooltip, on a tap (where a tap does nothing else) or a long
 * press, and always to TalkBack. The prayer of Dawud's card did it first (ui/dua/DawudCard.kt); docs/DESIGN.md,
 * "Signs in place of words", says where Minhad uses them and where it keeps the word.
 */

/** What stands for a choice in place of its word. */
sealed interface Sign {
    /** One Material symbol, or a few side by side (a phone and a watch: "both"). AutoMirrored symbols turn in Arabic by themselves. */
    class Symbols(vararg val icons: ImageVector) : Sign
    /** One of Minhad's own drawings (the tab bar's sun over the horizon, the Kaaba). */
    class Drawing(@DrawableRes val id: Int) : Sign
    /** A sample of what the choice gives, written as it will be: "0123", "٠١٢٣", "1:05". */
    class Sample(val text: String) : Sign
    /** A small picture of what the choice gives, drawn in the ink it is given (a filled capsule, an outlined one). */
    class Drawn(val draw: @Composable (ink: Color) -> Unit) : Sign
}

/** A [Sign] in [ink]: symbols at [size], a sample in [style]. */
@Composable
fun SignView(sign: Sign, ink: Color, size: Dp = 22.dp, style: TextStyle = LocalTextStyle.current) {
    when (sign) {
        is Sign.Symbols -> if (sign.icons.size == 1) Icon(sign.icons[0], null, tint = ink, modifier = Modifier.size(size))
            else Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
                sign.icons.forEach { Icon(it, null, tint = ink, modifier = Modifier.size(size)) }
            }
        is Sign.Drawing -> Icon(painterResource(sign.id), null, tint = ink, modifier = Modifier.size(size))
        is Sign.Sample -> Text(sign.text, style = style, color = ink, maxLines = 1, softWrap = false)
        is Sign.Drawn -> sign.draw(ink)
    }
}

/**
 * [name] in a small tooltip over [content]: shown on a long press (Material's own), or by [state]`.show()` (a tap that
 * does nothing else). TalkBack offers it as the long-press action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NameTip(name: String, modifier: Modifier = Modifier, state: TooltipState = rememberTooltipState(), content: @Composable () -> Unit) {
    // (In a Box of its own that takes [modifier]: Material's TooltipBox puts its anchor in a Box of its own, where a
    // parent's align or weight would be lost.)
    Box(modifier, propagateMinConstraints = true) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(name) } },
            state = state,
            // (The owner, 9 December: with a word showing, the next tap on another sign only closed it, and the sign had
            // to be tapped again. Material's tooltip takes the focus, so the next tap anywhere goes to closing it; not
            // focusable, the tap reaches what it was meant for, and the word goes by itself, or gives way to the next.)
            focusable = false,
            content = content,
        )
    }
}

/**
 * A sign that says its word (the Dawud card's pattern, 0.35): [icon] in [tint], in a box of [boxSize] (by [boxHeight]); TalkBack reads
 * [name]. Without [onClick] a tap shows the word (a sign that only tells something: asleep, standing in prayer); with
 * it, a tap does it and a long press shows the word (Undo, Share).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NamedIcon(
    icon: ImageVector, name: String, tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 22.dp, boxSize: Dp = 40.dp, boxHeight: Dp = boxSize,
    shape: Shape = RoundedCornerShape(10.dp), contentAlignment: Alignment = Alignment.Center, enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val tip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    NameTip(name, modifier, tip) {
        Box(
            Modifier.size(boxSize, boxHeight).clip(shape)
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = withTick(onClick))
                      else Modifier.clickable(role = Role.Button, onClickLabel = name) { scope.launch { tip.show() } })
                .semantics { contentDescription = name; if (!enabled) disabled() },
            contentAlignment = contentAlignment,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize).then(if (enabled) Modifier else Modifier.alpha(0.34f)))
        }
    }
}

/** The two sets of digits as samples of themselves (Settings, Minhad Studio and the widget editor show the same). */
object DigitSamples {
    const val WESTERN = "0123"
    const val ARABIC_INDIC = "٠١٢٣"
}
