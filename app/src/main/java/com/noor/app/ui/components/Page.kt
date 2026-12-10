package com.noor.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.NoorTheme

/**
 * The measures every page shares (0.14): an 8-point grid, one margin, one width for reading. Lists and cards never
 * grow wider than [MaxWidth], so a foldable's inner screen or a tablet shows a calm column, not stretched rows.
 */
object Page {
    val Margin = 16.dp
    val MaxWidth = 640.dp
    /** The slim bar at the top of a page: the back chevron and the page's name. */
    val BarHeight = 48.dp
    /** Between the groups of a page. */
    val GroupGap = 24.dp
    /** (10 December 2026) The sky at the head of a tab's page (TabSky), under the status bar; the large title stands
     *  [SkyTitleTop] lower than without it, on the sky over the land. */
    val SkyHeight = 236.dp
    val SkyTitleTop = 92.dp
}

/**
 * A page (0.14), as on iOS. A tab's page opens on a large title that scrolls away with the content; once it has gone
 * under the top of the screen, a slim bar carries the title so the page always says where one is. A page pushed from
 * a tab ([onBack] given) has the slim bar from the start, with a back chevron in Noor's accent and the title centred;
 * the bar turns solid, with a hairline, only once something has scrolled under it. (0.25, second review: solid means
 * solid. At 94% a segmented control that had scrolled under the bar still showed through the title, and the bar came
 * in over 12 dp of scrolling, half there with the page under it. It is now the sky's own colour at the top of the
 * page, opaque, and there within the first 2 dp; on a tab, within the 8 dp in which the large title goes under.)
 *
 * [floating] is drawn over the page (a snackbar, a button held at the bottom).
 *
 * (0.25) [barStart] and [barEnd]: a page that edits something (an alarm) has Cancel and Save in its bar, as on iOS,
 * in place of the back chevron: exactly two ways out, each saying what it does.
 */
@Composable
fun NoorPage(
    title: String,
    contentPadding: PaddingValues,
    onBack: (() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    spacing: Dp = Page.GroupGap,
    floating: (@Composable BoxScope.() -> Unit)? = null,
    barStart: (@Composable () -> Unit)? = null,
    barEnd: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NoorTheme.colors
    val top = contentPadding.calculateTopPadding()
    val large = onBack == null && barStart == null && barEnd == null
    val density = LocalDensity.current
    // How far the bar has come in: with the large title's leaving on a tab, with the first scrolled pixels otherwise.
    val from = with(density) { (if (large) 28.dp else 0.dp).toPx() }
    val over = with(density) { (if (large) 8.dp else 2.dp).toPx() }
    val bar: () -> Float = { ((scroll.value - from) / over).coerceIn(0f, 1f) }
    // (10 December 2026) A tab's page stands under a window onto the sky of the moment (TabSky), as Today does: the large
    // title on it, the page's first cards on its land, the whole scrolling with the page (the sky a little slower).
    val tabSky = if (large) com.noor.app.ui.today.LocalTabSky.current else null
    val skyFoot = com.noor.app.ui.theme.LocalBackdrop.current.at(0.3f)
    val underBar = com.noor.app.ui.today.LocalSkyUnderBar.current
    if (tabSky != null && underBar != null) {
        val key = remember { Any() }
        val covered = remember { androidx.compose.runtime.derivedStateOf { bar() < 0.5f } }.value
        androidx.compose.runtime.LaunchedEffect(covered) { underBar[key] = covered }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { underBar.remove(key) } }
    }
    Box(Modifier.fillMaxSize()) {
        if (tabSky != null) tabSky(skyFoot, { scroll.value.toFloat() }, Modifier.fillMaxWidth().height(top + Page.SkyHeight)
            .graphicsLayer { translationY = -scroll.value.toFloat(); alpha = 1f - (scroll.value / (density.density * 260f)).coerceIn(0f, 1f) })
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth()
                    .padding(top = top + if (large) 0.dp else Page.BarHeight, bottom = contentPadding.calculateBottomPadding())
                    .padding(horizontal = Page.Margin),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                if (large) LargeTitle(title, Modifier.padding(top = if (tabSky != null) Page.SkyTitleTop else 0.dp), onSky = tabSky != null) else Spacer(Modifier.height(0.dp))
                content()
                Spacer(Modifier.height(8.dp))
            }
        }
        // The bar: the sky at the top of the page, opaque (nothing that scrolls under it is seen), and a hairline.
        val sky = com.noor.app.ui.theme.LocalBackdrop.current.top
        Box(Modifier.fillMaxWidth().height(top + Page.BarHeight).graphicsLayer { alpha = bar() }.background(sky)) {
            Hairline(Modifier.align(Alignment.BottomCenter))
        }
        Box(Modifier.fillMaxWidth().padding(top = top).height(Page.BarHeight), contentAlignment = Alignment.Center) {
            Text(
                title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = if (barStart != null || barEnd != null) 92.dp else 60.dp)
                    .then(if (large) Modifier.graphicsLayer { alpha = bar() }.clearAndSetSemantics { } else Modifier.semantics { heading() }),
            )
            if (barStart != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) { barStart() }
            else if (onBack != null) BackButton(onBack, Modifier.align(Alignment.CenterStart).padding(start = 4.dp))
            if (barEnd != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) { barEnd() }
        }
        floating?.invoke(this)
    }
}

/** The large title of a tab's page. Arabic is joined writing, so only Latin titles have their letters tightened. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, onSky: Boolean = false) {
    val arabic = title.any { it in '؀'..'ۿ' || it in '\u0980'..'\u09FF' } // (0.34: Bengali's stacked letters too)
    Text(
        title, color = if (onSky) androidx.compose.ui.graphics.Color.White else NoorTheme.colors.textPrimary,
        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = if (arabic) 0.sp else (-0.8).sp,
            shadow = if (onSky) androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color(0x73000000), blurRadius = 14f) else null),
        modifier = modifier.padding(start = 4.dp, top = 16.dp).semantics { heading() },
    )
}

/** Back, as a chevron in the accent colour; mirrored in Arabic; named for TalkBack; a full 48 dp to touch. */
@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier, tint: androidx.compose.ui.graphics.Color = NoorTheme.colors.goldText) {
    val label = stringResource(R.string.back)
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onBack).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // (The glyph's own box is off-centre: it leaves room for the stem of an arrow it does not have.)
        Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, null, tint = tint, modifier = Modifier.padding(start = 6.dp).size(20.dp))
    }
}

/** The slim bar as a row of its own, for pages that lay themselves out (the location screens). */
@Composable
fun NavBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(Page.BarHeight), contentAlignment = Alignment.Center) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = NoorTheme.colors.textPrimary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 56.dp).semantics { heading() })
        BackButton(onBack, Modifier.align(Alignment.CenterStart).layout { m, cs ->
            // Pages keep their own margin (16 dp); the chevron hangs into it and stands 4 dp from the screen's edge,
            // exactly where [NoorPage] puts it (0.25: it stood 4 dp further in, so going from page to page it shifted).
            val p = m.measure(cs); layout(p.width, p.height) { p.placeRelative(-12.dp.roundToPx(), 0) }
        })
    }
}

/** Lets a row of chips or pictures run to the edges of the screen, past the page's margin. */
fun Modifier.bleed(margin: Dp = Page.Margin): Modifier = layout { measurable, constraints ->
    val m = margin.roundToPx()
    val p = measurable.measure(constraints.copy(minWidth = (constraints.minWidth + 2 * m).coerceAtMost(constraints.maxWidth + 2 * m), maxWidth = constraints.maxWidth + 2 * m))
    layout((p.width - 2 * m).coerceAtLeast(0), p.height) { p.place(-m, 0) }
}

/**
 * A row of capsules to choose one of a few (0.14): always one line, scrolling sideways past the page's edges when
 * there are many, instead of wrapping into a ragged block.
 */
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    Row(
        modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Page.Margin),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.heightIn(min = 48.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = withFeel(Feel.TICK) { onSelect(value) })
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp), maxLines = 1,
                    color = if (on) c.onGold else c.textSecondary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.goldFill else c.glassRaised)
                        .heightIn(min = 36.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** A search field as on iOS: a quiet filled capsule, a magnifier, and a round button that clears it. */
@Composable
fun NoorSearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val style = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary)
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.gold),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(c.glass).glassEdge(RoundedCornerShape(50), c.glassEdge, c.glassEdgeLow).padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.textMuted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    if (value.isEmpty()) Text(hint, style = style, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                if (value.isNotEmpty()) {
                    val clear = stringResource(R.string.settings_search_clear)
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = clear) { onChange("") }.semantics { contentDescription = clear },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Cancel, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
                    }
                } else Spacer(Modifier.width(10.dp))
            }
        },
    )
}

/** How a button weighs: the one main action of a page, a second action beside it, or a quiet one. */
enum class ButtonKind { Filled, Tonal, Plain }

/**
 * The second kind of button (0.25, second review), in one place so that a test can measure it (`ButtonContrastTest`):
 * a neutral fill (white at 12% by night, black at 6% by day) and the label in the ink of the text. Until then it was
 * gold text on a wash of gold (a dark khaki at night), which read as a button that was switched off, and a disabled one
 * hardly differed from it. Gold is the one main action of a page ([ButtonKind.Filled]); a button that cannot be used is
 * the whole button at [DISABLED].
 */
object TonalColors {
    fun fill(c: com.noor.app.ui.theme.NoorColors): androidx.compose.ui.graphics.Color =
        if (c.isDark) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.06f)
    fun label(c: com.noor.app.ui.theme.NoorColors): androidx.compose.ui.graphics.Color = c.textPrimary
    const val DISABLED = 0.38f
}

/**
 * Noor's button (0.14): 50 dp tall, softly rounded, a single line that shrinks before it wraps. [compact]: the same
 * button as a pill inside a row or a card, 36 dp high (with the full 48 dp to touch around it).
 */
@Composable
fun NoorButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.Filled,
    icon: ImageVector? = null, enabled: Boolean = true, danger: Boolean = false, compact: Boolean = false,
) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(50)
    val bg = when (kind) {
        ButtonKind.Filled -> c.goldFill
        ButtonKind.Tonal -> TonalColors.fill(c)
        ButtonKind.Plain -> androidx.compose.ui.graphics.Color.Transparent
    }
    val fg = when { danger -> c.danger; kind == ButtonKind.Filled -> c.onGold; kind == ButtonKind.Tonal -> TonalColors.label(c); else -> c.goldText }
    val source = remember { MutableInteractionSource() }
    val face: @Composable (Modifier) -> Unit = { m ->
        Row(
            // (The whole button dims when it cannot be used, its fill too: with only the label dimmed, the fill of a
            // button that was off looked like the fill of one that was on.)
            m.graphicsLayer { alpha = if (enabled) 1f else TonalColors.DISABLED }.heightIn(min = if (compact) 36.dp else 50.dp).clip(shape).background(bg)
                .then(if (compact) Modifier else Modifier.clickable(interactionSource = source, indication = ripple(color = fg), enabled = enabled, role = Role.Button, onClick = withTick(onClick)))
                .padding(horizontal = if (compact) 16.dp else 20.dp, vertical = if (compact) 6.dp else 10.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(if (compact) 18.dp else 20.dp)); Spacer(Modifier.width(if (compact) 6.dp else 8.dp)) }
            Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = if (compact) 15.sp else 16.sp), color = fg, textAlign = TextAlign.Center,
                maxLines = if (compact) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        }
    }
    if (!compact) face(modifier.pressScale(source))
    // A pill: 36 dp to see, 48 dp to touch.
    else Box(
        modifier.pressScale(source).heightIn(min = 48.dp).clip(shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = withTick(onClick)),
        contentAlignment = Alignment.Center,
    ) { face(Modifier) }
}

/** A sheet that rises from the bottom, with Noor's surface, corners and grabber. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoorSheet(onDismiss: () -> Unit, state: SheetState, content: @Composable ColumnScope.() -> Unit) {
    val c = NoorTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state, contentColor = c.textPrimary,
        // (Solid: a sheet rises over everything. Its colour is the glass over the page's sky, so it belongs to it.)
        containerColor = c.glassRaised.compositeOver(com.noor.app.ui.theme.LocalBackdrop.current.at(0.3f)),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 36.dp, height = 5.dp).clip(CircleShape).background(c.textMuted.copy(alpha = 0.35f))) },
        content = content,
    )
}

/**
 * (0.21) For a label that must keep to one line in a narrow place of fixed width (a segment, a tile, a wheel's name):
 * the factor that lets it grow with the phone's text size up to [max] times its size, no further. Beyond it, at the
 * larger font sizes Samsung offers, such labels were cut ("Mediu") or broke inside a word ("Minut-es").
 */
@Composable
fun limitedGrowth(max: Float = 1.15f): Float = LocalDensity.current.fontScale.let { if (it > max) max / it else 1f }
