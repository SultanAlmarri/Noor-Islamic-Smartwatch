package com.noor.app.widget.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptions
import java.time.Instant

/** The editor's state, kept across a turn of the phone and the end of its process: the tab, the part, what can be undone. */
@Composable
internal fun rememberEditorModel(kind: WidgetKind, own: Boolean, sizeDp: Pair<Int, Int>, initial: WidgetOptions): EditorModel {
    fun lines(s: String) = s.split('\n').filter { it.isNotBlank() }
    return rememberSaveable(kind, own, saver = Saver<EditorModel, ArrayList<String>>(
        save = { arrayListOf(it.tab.name, it.part?.name ?: "", it.past.joinToString("\n"), it.ahead.joinToString("\n")) },
        restore = { s -> EditorModel(kind, own, sizeDp, initial, lines(s[2]), lines(s[3]), EditorTab.entries.firstOrNull { it.name == s[0] } ?: EditorTab.STYLE, EditorPart.entries.firstOrNull { it.name == s[1] }) },
    )) { EditorModel(kind, own, sizeDp, initial) }
}

/** The tabs a kind has: the Hijri date widget has no parts to show or hide. */
internal fun tabsOf(kind: WidgetKind): List<EditorTab> = if (kind.prayers) EditorTab.entries else EditorTab.entries - EditorTab.SHOW

/**
 * The widget editor (0.33): the widget itself at the top, always in view and touchable ([EditorStage]); under it the
 * four tabs, or the panel of the part touched. Each change is kept and shown at once; Undo and Redo step through the
 * visit's changes; Done (or the phone's Back) leaves: there is nothing to save and nothing to lose. On a screen wider
 * than tall and short (a phone on its side) the widget stands beside the choices.
 *
 * [at], [onBuilt], [wall], [model] and [glow] are the tests': a fixed moment, a count of previews built, a wallpaper, the
 * state, the first moment's glow held at one point.
 */
@Composable
internal fun WidgetEditor(kind: WidgetKind, initial: WidgetOptions, sizeDp: Pair<Int, Int>, onChange: (WidgetOptions) -> Unit, onDone: () -> Unit,
                          onApplyAll: ((WidgetOptions) -> Unit)? = null, own: Boolean = true, onAdd: (() -> Unit)? = null,
                          at: Instant? = null, onBuilt: (() -> Unit)? = null, wall: List<Color>? = null, model: ((EditorModel) -> Unit)? = null, glow: Float? = null) {
    val m = rememberEditorModel(kind, own, sizeDp, initial)
    m.onChange = onChange
    m.rtlPage = LocalLayoutDirection.current == LayoutDirection.Rtl
    model?.invoke(m)
    val tabs = tabsOf(kind)
    // Back closes the innermost thing: first the part's panel, then the page.
    BackHandler(enabled = m.part != null) { m.choose(null) }
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    BoxWithConstraints(Modifier.fillMaxSize().padding(bars), contentAlignment = Alignment.TopCenter) {
        val side = maxWidth > maxHeight && maxHeight < 520.dp
        val tall = maxHeight
        if (!side) Column(Modifier.widthIn(max = Page.MaxWidth).fillMaxSize()) {
            EditorBar(m, stringResource(kind.nameRes), onDone)
            EditorStage(m, (tall * 0.30f).coerceIn(84.dp, 260.dp), Modifier.padding(horizontal = Page.Margin), at, onBuilt, wall, glow)
            EditorHint(m)
            EditorTabs(tabs, m.tab, { m.part = null; m.tab = it }, Modifier.padding(horizontal = Page.Margin))
            EditorBody(m, at, onApplyAll, onAdd)
        } else Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                EditorBar(m, stringResource(kind.nameRes), onDone)
                EditorStage(m, (tall - 48.dp - 40.dp - 36.dp).coerceAtLeast(84.dp), Modifier.padding(horizontal = Page.Margin), at, onBuilt, wall, glow)
                EditorHint(m)
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp)) {
                EditorTabs(tabs, m.tab, { m.part = null; m.tab = it }, Modifier.padding(horizontal = Page.Margin))
                EditorBody(m, at, onApplyAll, onAdd)
            }
        }
    }
}

/** The bar: Undo and Redo at the start, the widget's name, Done at the end. */
@Composable
internal fun EditorBar(m: EditorModel, title: String, onDone: () -> Unit) {
    val c = NoorTheme.colors
    Box(Modifier.fillMaxWidth().height(Page.BarHeight), contentAlignment = Alignment.Center) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp * limitedGrowth(1.3f)), color = c.textPrimary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 104.dp).semantics { heading() })
        Row(Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) {
            BarIcon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.r026_undo), m.canUndo) { m.undo() }
            BarIcon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.w033_redo), m.canRedo) { m.redo() }
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = withTick(onDone)).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.widget_done), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp * limitedGrowth(1.3f)), color = pageInk(c.goldText), maxLines = 1)
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = withTick(onClick)).semantics { contentDescription = label; if (!enabled) disabled() },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(24.dp).alpha(if (enabled) 1f else 0.32f))
    }
}

/**
 * The one instruction of the page, under the widget: that it can be touched. It stays while a part is chosen (it is as
 * true then, and a line that came and went would leave a hole and move the tabs). The Hijri date widget has no parts:
 * a little air instead. Its words grow with the phone's text to 130 % at most: at 200 % they took two large lines
 * from the choices under them.
 */
@Composable
internal fun EditorHint(m: EditorModel) {
    val c = NoorTheme.colors
    val ink = pageInk(c.textSecondary)
    if (!m.kind.prayers) { Spacer(Modifier.height(12.dp)); return }
    val grow = limitedGrowth(1.3f)
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = Page.Margin + 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.TouchApp, null, tint = ink, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.w033_hint), style = FootnoteStyle.let { it.copy(fontSize = it.fontSize * grow, lineHeight = it.lineHeight * grow) }, color = ink,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * An ink for words that stand on the page's sky itself (not on glass): [preferred] where it reads at 4.5:1 on the whole
 * page, else the primary ink a little softened, which always does. The light theme's sky at night is a mid grey blue on
 * which the secondary and gold inks fall to about 3.7:1 (on glass they read; ThemeContrastTest checks only glass), so
 * there, and only there, the editor's quiet words are darker. `WidgetEditorModelTest` holds it at every hour.
 */
internal fun inkOn(c: com.noor.app.ui.theme.NoorColors, b: com.noor.app.ui.theme.Backdrop, preferred: Color): Color {
    if (c.isDark) return preferred
    val reads = (0..10).all { k -> val bg = b.at(k / 10f); com.noor.app.ui.theme.Sky.contrast(preferred.compositeOver(bg), bg) >= 4.5 }
    return if (reads) preferred else c.textPrimary.copy(alpha = 0.82f)
}

@Composable
internal fun pageInk(preferred: Color): Color {
    val b = com.noor.app.ui.theme.LocalBackdrop.current
    val c = NoorTheme.colors
    return androidx.compose.runtime.remember(c, b, preferred) { inkOn(c, b, preferred) }
}

/** Under the tabs: the tab chosen, or the panel of the part chosen; it alone scrolls (where it must), the widget stays. */
@Composable
internal fun ColumnScope.EditorBody(m: EditorModel, at: Instant?, onApplyAll: ((WidgetOptions) -> Unit)?, onAdd: (() -> Unit)?) {
    val motion = LocalAmbientMotion.current
    AnimatedContent(m.part to m.tab, Modifier.weight(1f).fillMaxWidth(), label = "body", transitionSpec = {
        if (!motion) EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(200, delayMillis = 50)) + slideInVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it / 28 }) togetherWith fadeOut(tween(90))
    }) { (part, tab) ->
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Page.Margin).padding(top = 14.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(BodyGap)) {
            if (part != null) PartPanel(m, part) else when (tab) {
                EditorTab.STYLE -> StyleTab(m, at)
                EditorTab.COLOURS -> ColoursTab(m)
                EditorTab.SHOW -> ShowTab(m)
                EditorTab.MORE -> MoreTab(m, onApplyAll, onAdd)
            }
        }
    }
}

internal val BodyGap: Dp = 16.dp
