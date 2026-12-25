package com.noor.app.ui.today

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import kotlin.math.roundToInt

/**
 * (The owner, 10 December 2026: "why are the icons like for the prayer and weather section switch, and the refresh
 * location and the location and the times of dua icon, nothing is consistent. Like, take actual measurements.")
 *
 * One measure for everything on the sky's top line, in both the prayers and the weather: until then the degrees and the
 * way back were 34 dp capsules of dark glass, 7 dp higher than the rest; the place's capsule 44 dp of white glass; the
 * locate button and the du'a sign 36 dp discs, edged 0.5 and 0.8 dp. Now each control is seen [FACE] tall (the discs'
 * size, which the design tests hold), stands in a [TOUCH] box, centred on the one line, in the same glass and edge, its
 * sign [ICON] and its words [TEXT].
 */
internal object SkyBar {
    /** Every control's touch box (Android's least). */
    val TOUCH = 48.dp
    /** What is seen of every control: the discs' width and the capsules' height. */
    val FACE = 36.dp
    /** Every sign inside one. */
    val ICON = 20.dp
    /** Every word inside one. */
    val TEXT = 15.sp
    /** The space between a capsule's edge and what it holds. */
    val INSET = 12.dp
    /** Between a capsule's sign and its words. */
    val GAP = 6.dp
    /** The edge round every one. */
    val EDGE = 0.75.dp
    /** The glass: a shade under it so it reads on a pale sky, white at 14% over that, its edge white at 22%. */
    val Shade = Color.Black.copy(alpha = 0.10f)
    val Glass = Color.White.copy(alpha = 0.14f)
    val Edge = Color.White.copy(alpha = 0.22f)
    val Words = TextStyle(fontSize = TEXT, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, lineHeight = 18.sp)
}

/** The sky line's glass, on a capsule or a disc. */
internal fun Modifier.skyGlass(): Modifier = this.clip(CircleShape).background(SkyBar.Shade).background(SkyBar.Glass).border(SkyBar.EDGE, SkyBar.Edge, CircleShape)

/** (10 December 2026) The same glass, turning dark as [dark] goes from 0 to 1 (read when drawn): a capsule over the
 *  weather's cards once the page is scrolled, as Samsung's name turns into a dark capsule where it stands. */
internal fun Modifier.skyGlassOf(dark: () -> Float): Modifier = this.skyGlass().drawBehind {
    // (Measured on the owner's Samsung recording: its dark capsule reads (63, 61, 59) over sand, a warm dark grey.)
    val a = dark().coerceIn(0f, 1f); if (a > 0f) drawRect(Color(0xFF3F3D3B).copy(alpha = 0.95f * a))
}

/**
 * The switch between the prayers and the weather: one capsule in one place, at the top start, in both (the owner, Round
 * 11: "Exactly where you put the temperature on the home screen ... put a button in the same place"; 10 December 2026:
 * "why does the switching button ... it's not in the consistent spot?").
 *
 * [open] is the weather's opening, 0 to 1, read at drawing: the degrees (the sky's sign and the temperature) give way to
 * the Today sign and the next prayer within the same capsule, which changes width with them, so that the one control is
 * seen to turn from one into the other, on the same spring as the rest of the change.
 */
@Composable
internal fun WeatherSwitch(
    degrees: String, sign: @Composable (Dp) -> Unit, prayer: String, opened: Boolean, open: () -> Float,
    onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
    /** The way back's own width, in px, once measured: what stands after the switch on the weather is placed by it,
     *  where it will end, rather than following the capsule's width as it changes. */
    onPrayerWidth: (Int) -> Unit = {},
    /** (11 December 2026) The degrees' own width, in px: with [onPrayerWidth], the two ends of the capsule's change, from
     *  which what stands beside it works out where to stand in the same frame (it followed the laid-out width a frame late). */
    onDegreesWidth: (Int) -> Unit = {},
    /** (10 December 2026) 0..1: dark, as the weather's place beside it, once the weather's page is scrolled. */
    dark: () -> Float = { 0f },
    /** (25 December 2026) What a screen reader hears while [degrees] is empty (no forecast on hand): the sign stands alone then. */
    waiting: String = "",
) {
    val known = degrees.isNotEmpty()
    val toWeather = if (known) stringResource(R.string.wx_degrees_desc, degrees) else waiting
    // The degrees come: they stand at once where they will stay, and the capsule opens over them from the sign's width.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val wide by androidx.compose.animation.core.animateFloatAsState(if (known) 1f else 0f,
        if (known && com.noor.app.ui.components.animationsOn(ctx)) tween(240) else snap(), label = "degrees")
    val toPrayers = stringResource(R.string.wx_back_prayers)
    Box(
        modifier.height(SkyBar.TOUCH).testTag("wx_switch")
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                onClickLabel = if (opened) toPrayers else toWeather,
                onClick = com.noor.app.ui.components.withTick(if (opened) onClose else onOpen))
            .semantics { contentDescription = if (opened) "$toPrayers, $prayer" else toWeather },
        contentAlignment = Alignment.CenterStart,
    ) {
        Layout(content = {
            // The degrees.
            Row(Modifier.graphicsLayer { val o = open(); alpha = (1f - o * 1.6f).coerceIn(0f, 1f); translationY = -8.dp.toPx() * o }
                .padding(horizontal = SkyBar.INSET), verticalAlignment = Alignment.CenterVertically) {
                sign(SkyBar.ICON)
                if (known) Spacer(Modifier.width(SkyBar.GAP))
                if (known) Text(degrees, style = SkyBar.Words.copy(fontFamily = Plex).merge(Tabular), color = Sky.OnSky, maxLines = 1)
            }
            // The way back: the Today tab's sign and the next prayer.
            Row(Modifier.graphicsLayer { val o = open(); alpha = ((o - 0.35f) / 0.65f).coerceIn(0f, 1f); translationY = 8.dp.toPx() * (1f - o) }
                .padding(horizontal = SkyBar.INSET), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_tab_today), null, tint = Sky.OnSky, modifier = Modifier.size(SkyBar.ICON))
                Spacer(Modifier.width(SkyBar.GAP))
                Text(prayer, style = SkyBar.Words.merge(Tabular), color = Sky.OnSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }, modifier = Modifier.height(SkyBar.FACE).skyGlassOf(dark)) { items, c ->
            val loose = c.copy(minWidth = 0, minHeight = 0)
            val a = items[0].measure(loose); val b = items[1].measure(loose)
            onPrayerWidth(b.width); onDegreesWidth(a.width)
            // The capsule's width goes from the one's to the other's with the opening (read at layout, not composition).
            val o = open().coerceIn(0f, 1f)
            val alone = minOf(a.width, (SkyBar.INSET * 2 + SkyBar.ICON).roundToPx())
            val first = alone + (a.width - alone) * wide
            val w = (first + (b.width - first) * o).roundToInt().coerceIn(c.minWidth, c.maxWidth)
            val h = maxOf(a.height, b.height, c.minHeight)
            layout(w, h) {
                a.place(0, (h - a.height) / 2)
                b.place(0, (h - b.height) / 2)
            }
        }
    }
}
