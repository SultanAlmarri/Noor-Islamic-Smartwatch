package com.noor.app.ui.watch.studio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.BackButton
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.TonalColors
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.limitedGrowth
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.theme.LocalBackdrop
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.WatchCase
import com.noor.app.ui.watch.WatchScreenInset
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceTemplates
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.abs

/** A page of the gallery: one of the five, one of the user's own, or a design that is neither (an earlier preset). */
internal enum class GalleryKind { PRESET, MINE, OTHER }

/** [design] as the page shows it: with the user's changes when it has any ([edited]). */
internal data class GalleryItem(val design: FaceDesign, val kind: GalleryKind, val edited: Boolean)

/**
 * The gallery's pages: the five presets, then the user's own designs, each as the user last left it: the design being
 * worked on stands on its own page as it is, and one left for another keeps its changes ([StudioState.kept]) until it
 * is reset. A design that is neither a preset of the gallery nor saved (one of 0.31's presets, a saved design since
 * deleted) has a page of its own after the five, so what the watch shows is never missing from the gallery.
 */
internal fun galleryItems(s: StudioState): List<GalleryItem> {
    fun shown(origin: FaceDesign) = if (s.design.id == origin.id) s.design else s.kept[origin.id] ?: origin
    val presets = FaceTemplates.all.map { t -> shown(t).let { GalleryItem(it, GalleryKind.PRESET, it != t) } }
    val mine = s.saved.map { m -> shown(m).let { GalleryItem(it, GalleryKind.MINE, it != m) } }
    val known = presets.any { it.design.id == s.design.id } || mine.any { it.design.id == s.design.id }
    val other = if (known) emptyList() else listOf(GalleryItem(s.design, GalleryKind.OTHER, FaceTemplates.byId(s.design.id)?.let { it != s.design } ?: false))
    return presets + other + mine
}

/**
 * How often the page and the watch were composed: for the test that holds the page still while it moves
 * (`StudioMotionTest`: a change of mode and a drag are drawn frame after frame without composing the page again).
 */
internal object StudioPerf { var home = 0; var stage = 0 }

/**
 * The tab's screen fades out over its last 20 dp and its first 8 (round 1 of the critique: the list was cut hard by the
 * bar at the foot, a row's words halved). A mask on one layer: no blur, nothing drawn twice.
 */
private fun Modifier.fadedEdges(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val h = size.height
    if (h <= 0f) return@drawWithContent
    val top = (8.dp.toPx() / h).coerceAtMost(0.2f); val foot = (20.dp.toPx() / h).coerceAtMost(0.3f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, top to Color.Black, 1f - foot to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Words that scroll ([scroll]) fade over their last 20 dp while more of them is below, and only then. */
private fun Modifier.fadedFoot(scroll: androidx.compose.foundation.ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    if (scroll.value >= scroll.maxValue) return@drawWithContent
    val f = 20.dp.toPx().coerceAtMost(size.height / 3f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = size.height - f, endY = size.height),
        topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - f), size = androidx.compose.ui.geometry.Size(size.width, f), blendMode = BlendMode.DstOut)
}

/** A short word above the bar at the foot: something done, and for a deletion the way to take it back. */
private class Notice(val text: String, val undo: (() -> Unit)? = null)

/**
 * Minhad Studio (0.18), the watch-face editor, made again in 0.33. The owner, of 0.32's (one long page under a small
 * preview): "not really intuitive. I want you to see what's easy for humans to use. Make it very intuitive."
 *
 * **Two modes, one watch.**
 * - **Choose**: the faces themselves, one to a page, to swipe through: the five presets, then one's own. Under the face
 *   its name and one line. Two buttons: "Customise", and "Set on my watch", which is all someone who only wants a good
 *   face needs.
 * - **Customise**: the same watch moves up and stays there, and it is the editor ([StudioStage]): what can be changed on
 *   it shows itself, a tap opens a place, a drag moves what it holds. Beside it Undo, Redo, how it looks asleep, and
 *   Reset; under it four tabs, each one screen ([StudioTab]); a place opened rises from the foot as a sheet that never
 *   covers the watch ([PlaceSheet]).
 * The watch is the same picture in both (the pager's page), moved and scaled by a layer between them with a spring; the
 * rest cross-fades. With the phone's animations off the change is immediate.
 *
 * **The watch's answer** is one thing in one place, at the button ([StudioSendBar]).
 *
 * **Nothing is lost.** Every change is kept as it is made (the view model's draft), so Back, a rotation or the app
 * being closed lose nothing; a design left for another keeps its changes on its own page; a deleted design can be taken
 * back; Reset asks first and Undo takes it back. The mode, the tab and a name being typed survive a rebuild.
 *
 * Why places rather than free dragging: on a 1.2-inch round screen free positions make crowded, clipped faces; seven
 * places tuned to the round screen keep every design legible and touchable on the wrist, and anything can go anywhere.
 */
@Composable
internal fun StudioHome(
    contentPadding: PaddingValues, s: StudioState, config: WatchConfig?, status: StudioStatus, link: WatchLink, a: StudioActions, onBack: () -> Unit,
    /** For pictures that must not move (tests): the moment the faces show. */
    clock: ZonedDateTime? = null, startCustomising: Boolean = false, startTab: StudioTab = StudioTab.LAYOUT,
    /**
     * 0.35: the page was opened to edit the face in use (the Watch page's watch, or its "Edit face"): Done and Back leave
     * the page, back to where one came from, instead of going on to the gallery (reached there by "All faces").
     */
    doneLeaves: Boolean = false,
) {
    val c = NoorTheme.colors
    val arabic = isArabicUi()
    val motion = LocalAmbientMotion.current
    val f = rememberAppFormatter()
    val scope = rememberCoroutineScope()
    var customising by rememberSaveable { mutableStateOf(startCustomising) }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    val items = remember(s.design, s.saved, s.kept) { galleryItems(s) }
    val mine = items.indexOfFirst { it.design.id == s.design.id }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = mine) { items.size }
    // The gallery follows the design in use (chosen, undone, saved under a new name): its page comes to the middle.
    LaunchedEffect(s.design.id, items.size) {
        if (mine != pager.currentPage) { if (customising || !motion) pager.scrollToPage(mine) else pager.animateScrollToPage(mine) }
    }
    // 0 choosing .. 1 customising. Read only where things are drawn, so the page is not composed again as it moves.
    val t = remember { Animatable(if (customising) 1f else 0f) }
    LaunchedEffect(customising, motion) {
        val to = if (customising) 1f else 0f
        if (motion) t.animateTo(to, spring(dampingRatio = 0.86f, stiffness = 260f)) else t.snapTo(to)
    }
    val covered = androidx.compose.animation.core.animateFloatAsState(if (customising && s.selected != null) 1f else 0f, if (motion) tween(180) else snap(), label = "covered")
    val choosing by remember { derivedStateOf { t.value < 0.995f } }
    val editing by remember { derivedStateOf { t.value > 0.005f } }
    // Always-on: the watch sleeps while its tab is open (and whenever its tool is on).
    LaunchedEffect(tab, customising) { a.ambient(customising && tab == StudioTab.AOD) }
    BackHandler(customising) { if (s.selected != null) a.select(null) else if (doneLeaves) onBack() else customising = false }
    var grid by rememberSaveable { mutableStateOf(false) }

    var picking by remember { mutableStateOf<ColourTarget?>(null) }
    var ownColours by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(if (notice?.undo != null) 6000 else 2600); notice = null } }
    val still = clock ?: remember { ZonedDateTime.now() }
    val savedWord = stringResource(R.string.studio_saved_toast)

    val origin = FaceTemplates.byId(s.design.id) ?: s.saved.firstOrNull { it.id == s.design.id }
    val canReset = origin != null && origin != s.design

    /** Deletes one's own design; the word that says so takes it back as it was saved (not with changes it was left with). */
    fun remove(item: GalleryItem, said: String) {
        val asSaved = s.saved.firstOrNull { it.id == item.design.id } ?: item.design
        a.delete(item.design.id); notice = Notice(said) { a.restore(asSaved) }
    }

    /**
     * "Save as my design" (a changed preset, or a design that is neither a preset nor saved): asks its name. "Save
     * changes" (one's own, changed since it was saved): saved under its name at once.
     */
    fun save(item: GalleryItem) {
        if (item.design.id != s.design.id) a.use(item.design)
        if (item.kind == GalleryKind.MINE) { a.save(item.design.name); notice = Notice(savedWord) } else naming = true
    }

    fun customise(item: GalleryItem) {
        if (item.design.id != s.design.id) a.use(item.design)
        customising = true
    }

    // (A question over the page, as an alert: the page under it is hidden from TalkBack while it is asked.)
    val modal = (confirmReset && origin != null) || naming || renaming != null
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().then(if (modal) Modifier.clearAndSetSemantics { } else Modifier)) {
            androidx.compose.runtime.SideEffect { StudioPerf.home++ }
            val density = LocalDensity.current
            val top = contentPadding.calculateTopPadding()
            val head = top + Page.BarHeight
            // A phone on its side: the watch on one side, everything else beside it.
            val wide = maxWidth > maxHeight && maxHeight < 560.dp
            val pane = if (wide) maxWidth * 0.42f else maxWidth
            val column = minOf(maxWidth, Page.MaxWidth)
            // The height of the bar at the foot, which changes as its line and its second button come and go: read where
            // things are laid out, not where they are composed, so the page is not composed again as the bar grows.
            val barPx = remember { mutableIntStateOf(0) }
            val aboveBar = Modifier.layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight - barPx.intValue).coerceAtLeast(0)))
                layout(p.width, c.maxHeight) { p.place(0, 0) }
            }
            val type = density.fontScale.coerceIn(1f, 1.6f)
            // Large text on a short phone: the watch gives up a little of its size so that the words and the tabs keep
            // theirs (0.33's review: at 200 % on a 320 by 568 phone the words ran into the buttons).
            val tight = density.fontScale > 1.3f && maxHeight < 720.dp

            // The watch, choosing: as large as the page allows beside its name, its line and the two buttons.
            // Customising: about a quarter of the height, the room each side for two tools.
            val caseC: Dp; val caseE: Dp; val yC: Dp; val yE: Dp
            if (wide) {
                caseC = minOf(pane - 48.dp, maxHeight - head - 16.dp).coerceIn(120.dp, 320.dp)
                caseE = caseC; yC = head + (maxHeight - head - caseC) / 2; yE = yC
            } else {
                val text = 132.dp * type; val foot = 176.dp * type
                caseC = minOf(column * 0.82f, maxHeight - head - text - foot).coerceIn(if (tight) 120.dp else 150.dp, 360.dp)
                // (Never so small that the face inside the case is under 100 dp: the watch is what is edited.)
                val least = 102.dp * (caseC / (caseC - WatchScreenInset * 2))
                caseE = minOf(column - 124.dp, (maxHeight - top) * (if (tight) 0.22f else 0.285f)).coerceIn(maxOf(least, if (tight) 112.dp else 132.dp), 300.dp)
                // (0.6 of the room above: round 2, the watch and its words sat high, an empty band under them.)
                yC = head + ((maxHeight - head - text - foot - caseC) * 0.6f).coerceAtLeast(0.dp)
                yE = head
            }
            val k = caseE / caseC
            val rise = with(density) { (yE - yC).toPx() }
            val drift = with(density) { 28.dp.toPx() }

            // ---- the watch: the gallery's pager; customising, its middle page is the editor ----
            HorizontalPager(
                pager,
                Modifier.width(pane).height(caseC).offset(y = yC).graphicsLayer {
                    val v = t.value; transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = rise * v; scaleX = 1f + (k - 1f) * v; scaleY = scaleX
                },
                contentPadding = PaddingValues(horizontal = ((pane - caseC - 20.dp) / 2).coerceAtLeast(0.dp)), userScrollEnabled = !customising,
                key = { items.getOrNull(it)?.design?.id ?: it },
            ) { i ->
                val item = items[i]
                val here = item.design.id == s.design.id
                val name = designName(item.design)
                val source = remember { MutableInteractionSource() }
                Box(Modifier.fillMaxWidth().height(caseC), contentAlignment = Alignment.Center) {
                    WatchCase(
                        Modifier.graphicsLayer {
                            val off = abs(pager.getOffsetDistanceInPages(i)).coerceIn(0f, 1f)
                            alpha = 1f - off * (0.55f + 0.45f * t.value)
                            val z = 1f - 0.1f * off; scaleX = z; scaleY = z
                        }.then(
                            // Choosing: the watch in the middle opens the editor, a neighbour comes to the middle.
                            if (customising) Modifier else Modifier.pressScale(source, 0.985f).clickable(
                                interactionSource = source, indication = null, role = Role.Button,
                                onClickLabel = if (i == pager.currentPage) stringResource(R.string.studio_customise) else name,
                            ) { if (i == pager.currentPage) customise(item) else scope.launch { pager.animateScrollToPage(i) } },
                        ),
                        diameter = caseC - 28.dp,
                    ) {
                        StudioStage(
                            item.design, config, ambient = here && customising && s.ambient, selected = if (here && customising) s.selected else null,
                            editing = here && customising && !s.ambient,
                            onTap = { slot -> a.select(slot) }, onMove = { from, to -> a.edit { it.move(from, to) } },
                            modifier = Modifier.fillMaxSize(), deviceArabic = arabic, clock = clock,
                            description = if (customising && here) stringResource(R.string.studio_stage_desc) else name,
                        )
                    }
                }
            }

            // ---- choosing: the face's name, its line, where one is ----
            if (choosing) {
                val item = items[pager.currentPage.coerceIn(0, items.lastIndex)]
                val words = Modifier.graphicsLayer {
                    // (The words go with the page: out as it leaves the middle, in as the next arrives.)
                    alpha = ((1f - 2.4f * t.value) * (1f - 2.2f * abs(pager.currentPageOffsetFraction))).coerceIn(0f, 1f)
                    translationY = -drift * t.value
                }.then(if (customising) Modifier.clearAndSetSemantics { } else Modifier)
                if (wide) Box(Modifier.padding(start = pane, top = head).fillMaxSize().then(aboveBar).then(words), contentAlignment = Alignment.Center) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        GalleryWords(item, pager.currentPage, items.size, s, status, f.number(pager.currentPage + 1), f.number(items.size), { renaming = item.design.id }, { save(item) }) {
                            remove(item, it)
                        }
                    }
                } else Box(Modifier.padding(top = yC + caseC + 4.dp).fillMaxWidth().then(aboveBar).then(words), contentAlignment = Alignment.TopCenter) {
                    // (The words end above the bar at the foot and scroll there, never under its buttons: 0.33's review,
                    // at 200 % the description ran over "Galaxy Watch5 Pro is connected" and "Customise".)
                    val scroll = rememberScrollState()
                    Column(Modifier.fillMaxWidth().fadedFoot(scroll).verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                        GalleryWords(item, pager.currentPage, items.size, s, status, f.number(pager.currentPage + 1), f.number(items.size), { renaming = item.design.id }, { save(item) }) {
                            remove(item, it)
                        }
                    }
                }
            }

            // ---- customising: the tools beside the watch, the tabs and their screens under it ----
            if (editing) {
                val quiet = if (s.selected != null || !customising) Modifier.clearAndSetSemantics { } else Modifier
                val show = Modifier.graphicsLayer { val v = ((t.value - 0.35f) / 0.65f).coerceIn(0f, 1f); alpha = v; translationY = drift * (1f - v) }
                // (Under a place's sheet the words and tabs step back, so no part of a line shows in the gap between the
                // watch and the sheet. Read in the layer only: the page is not composed again as it fades.)
                val under = Modifier.graphicsLayer { alpha = 1f - covered.value }
                // (0.33's review round: Undo and Redo moved to the bar, where the widget editor has them: one place in both
                // editors. Beside the watch stay the two tools that are about the watch: how it looks asleep, and Reset.)
                val tools: @Composable (Int) -> Unit = { group ->
                    if (group == 0) StageTool(Icons.Rounded.Bedtime, stringResource(R.string.studio_asleep), true, on = s.ambient, description = stringResource(R.string.studio_asleep_desc)) { a.ambient(!s.ambient) }
                    else StageTool(Icons.Rounded.SettingsBackupRestore, stringResource(R.string.studio_reset), canReset, description = stringResource(R.string.studio_reset_desc)) { confirmReset = true }
                }
                if (!wide) Box(Modifier.padding(top = yE).height(caseE).fillMaxWidth().then(show).then(quiet), contentAlignment = Alignment.Center) {
                    Row(Modifier.width(column), verticalAlignment = Alignment.CenterVertically) {
                        val side = (column - caseE) / 2
                        Column(Modifier.width(side), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { tools(0) }
                        Spacer(Modifier.width(caseE))
                        Column(Modifier.width(side), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { tools(1) }
                    }
                }
                Column(
                    Modifier.padding(start = if (wide) pane else 0.dp, top = if (wide) head else yE + caseE).fillMaxSize().then(aboveBar).then(show).then(under).then(quiet),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (wide) Row(Modifier.fillMaxWidth().padding(horizontal = Page.Margin), horizontalArrangement = Arrangement.SpaceEvenly) { tools(0); tools(1) }
                    // One line under the watch: what a touch on it does, or what this picture cannot show.
                    val caption = when {
                        s.ambient -> stringResource(R.string.studio_aod_showing)
                        s.design.usesHealth -> stringResource(R.string.studio_health_sample)
                        tab == StudioTab.LAYOUT -> stringResource(R.string.studio_hint2)
                        else -> ""
                    }
                    if (!wide || caption.isNotEmpty()) Box(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                        val g = limitedGrowth(1.3f)
                        Text(caption, style = FootnoteStyle.let { it.copy(fontSize = it.fontSize * g, lineHeight = it.lineHeight * g) }, color = onSky(c.textSecondary), textAlign = TextAlign.Center)
                    }
                    StudioTabs(tab, { tab = it }, Modifier.widthIn(max = Page.MaxWidth).padding(horizontal = Page.Margin))
                    Crossfade(tab, Modifier.weight(1f).fillMaxWidth().fadedEdges(), animationSpec = if (motion) tween(160) else snap(), label = "tab") { shown ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                            Column(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(horizontal = Page.Margin).padding(top = 14.dp, bottom = 16.dp)) {
                                when (shown) {
                                    StudioTab.LAYOUT -> LayoutPanel(s.design, s.selected, { a.select(it) }) { from, to -> a.edit { it.move(from, to) } }
                                    StudioTab.COLOURS -> ColoursPanel(s.design, config, still, arabic, a, { ownColours = true }, { language = true })
                                    StudioTab.DIAL -> DialPanel(s.design, config, still, arabic, a)
                                    StudioTab.AOD -> AodPanel(s.design, config, still, arabic, a)
                                }
                            }
                        }
                    }
                }
            }

            // ---- the bar at the top: back, where one is, and saving ----
            // Choosing: Back and the Studio's name. Customising: the editors' one bar (the widget editor's too): Undo and
            // Redo, the design's name, and Done, which goes back to the gallery. Every change is kept as it is made, so
            // there is nothing to save to keep it: saving a copy among one's own designs is the gallery's ("Save as my
            // design", under a changed face's name), where one's designs are named, renamed and deleted.
            Box(Modifier.fillMaxWidth().padding(top = top).heightIn(min = Page.BarHeight), contentAlignment = Alignment.Center) {
                if (customising) com.noor.app.ui.components.EditorBar(designName(s.design),
                    start = { com.noor.app.ui.components.EditorUndoRedo(s.undo.isNotEmpty(), s.redo.isNotEmpty(), a.undo, a.redo) },
                    // (One "Done" at a time: while a place's sheet, or a sheet over the page, is open, its own Done
                    // closes it; the bar's comes back after. Two words "Done" on one screen doing two things would ask
                    // the hand to guess.)
                    end = {
                        val over = s.selected != null || picking != null || ownColours || language
                        if (!over) com.noor.app.ui.components.EditorDone({ a.select(null); if (doneLeaves) onBack() else customising = false })
                        else Spacer(Modifier.size(48.dp))
                    })
                else com.noor.app.ui.components.EditorBar(stringResource(R.string.studio_title),
                    start = { BackButton(onBack, Modifier.padding(start = 4.dp)) },
                    // (0.35) Every face at once, as Apple's face gallery shows them: nine presets and one's own are many
                    // to swipe through.
                    end = { GridButton { grid = true } })
            }

            // ---- the bar at the foot: the watch's answer and the button, in the same place in both modes ----
            val shown = if (customising) s.design else items[pager.currentPage.coerceIn(0, items.lastIndex)].design
            val state = sendState(s, shown, status, link)
            Column(
                Modifier.align(Alignment.BottomEnd).width(if (wide) maxWidth - pane else maxWidth).onSizeChanged { barPx.intValue = it.height }
                    .then(if (customising && s.selected != null) Modifier.clearAndSetSemantics { } else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val said = notice
                AnimatedVisibility(said != null, enter = if (motion) fadeIn() + expandVertically() else EnterTransition.None, exit = if (motion) fadeOut() + shrinkVertically() else ExitTransition.None) {
                    if (said != null) NoticeBar(said)
                }
                Column(Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().navigationBarsPadding().padding(horizontal = Page.Margin).padding(top = 8.dp, bottom = 12.dp)) {
                    StudioSendBar(state, link, quiet = customising, onSend = {
                        if (shown != s.design) a.use(shown)
                        a.send()
                    }) {
                        AnimatedVisibility(!customising, enter = if (motion) fadeIn() + expandVertically() else EnterTransition.None, exit = if (motion) fadeOut() + shrinkVertically() else ExitTransition.None) {
                            // (When this face is already on the watch, customising it is what is left to do: the main button.)
                            NoorButton(stringResource(R.string.studio_customise), { customise(items[pager.currentPage.coerceIn(0, items.lastIndex)]) }, Modifier.fillMaxWidth(),
                                kind = if (state == SendState.SHOWING || state == SendState.LIVE || state == SendState.LIVE_SYNCING) ButtonKind.Filled else ButtonKind.Tonal)
                        }
                    }
                }
            }

            // ---- a place, opened: a sheet from the foot to just under the watch ----
            AnimatedContent(
                if (customising) s.selected else null,
                Modifier.align(Alignment.BottomEnd).width(if (wide) maxWidth - pane else maxWidth).padding(top = if (wide) head else yE + caseE + 6.dp),
                transitionSpec = {
                    // (No size animation: the sheet comes whole from the foot, the page under it does not move.)
                    (if (!motion) EnterTransition.None togetherWith ExitTransition.None
                    else if (initialState == null || targetState == null)
                        (slideInVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) { it } + fadeIn(tween(120))) togetherWith (slideOutVertically(tween(220)) { it } + fadeOut(tween(200)))
                    else fadeIn(tween(140)) togetherWith fadeOut(tween(140))).using(null)
                },
                contentAlignment = Alignment.BottomCenter, label = "place",
            ) { slot ->
                if (slot != null) PlaceSheet(slot, s.design, config, still, arabic, a, { picking = it }, Modifier.fillMaxHeight())
                else Spacer(Modifier.fillMaxWidth())
            }
        }

        // ---- sheets and questions over the whole page ----
        if (grid && !customising) FaceGrid(items, pager.currentPage, config, still, arabic, { grid = false }) { i ->
            grid = false
            scope.launch { if (motion) pager.animateScrollToPage(i) else pager.scrollToPage(i) }
        }
        picking?.let { target -> ColourSheet(target.current, { picking = null }) { argb -> a.edit { target.apply(it, argb) }; picking = null } }
        if (ownColours) OwnColoursSheet(s.design, { ownColours = false }) { picking = it }
        if (language) LanguageSheet(s.design, a) { language = false }
        if (confirmReset && origin != null) StudioAlert(stringResource(R.string.studio_reset_title), { confirmReset = false }, {
            NoorButton(stringResource(R.string.studio_cancel), { confirmReset = false }, kind = ButtonKind.Plain, compact = true)
            // (In the gold of an answer, not the red of a loss: Undo brings the changes back. Red read at 3.7:1 on the pane.)
            NoorButton(stringResource(R.string.studio_reset_confirm), { a.use(origin); confirmReset = false }, kind = ButtonKind.Plain, compact = true)
        }) {
            Text(stringResource(R.string.studio_reset_body), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
        if (naming) {
            // A name is suggested: the design's own if it has one, or "My face 3".
            val suggested = stringResource(R.string.studio_saved_default, s.saved.size + 1)
            val saved = stringResource(R.string.studio_saved_toast)
            NameDialog(stringResource(R.string.studio_save_title), s.design.name.ifBlank { suggested }, stringResource(R.string.studio_save_short), { naming = false }) { name ->
                a.save(name.ifBlank { suggested }); naming = false; notice = Notice(saved)
            }
        }
        renaming?.let { id ->
            val d = s.saved.firstOrNull { it.id == id }
            if (d == null) renaming = null
            else NameDialog(stringResource(R.string.studio_rename_title), d.name, stringResource(R.string.studio_rename), { renaming = null }) { name ->
                if (name.isNotBlank()) a.rename(id, name); renaming = null
            }
        }
    }
}

/** The bar's button that shows every face at once ([FaceGrid]). */
@Composable
private fun GridButton(onClick: () -> Unit) {
    val label = stringResource(R.string.watch_all_faces)
    Box(
        Modifier.padding(end = 4.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = com.noor.app.ui.components.withTick(onClick))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.GridView, null, tint = com.noor.app.ui.components.editorSkyInk(NoorTheme.colors.textPrimary), modifier = Modifier.size(24.dp))
    }
}

/**
 * (0.35) Every face of the gallery at once, as small live pictures with their names, three to a row: the one in view
 * ringed in gold. A touch brings that face to the middle of the gallery. Over the page, as the questions are: Back or a
 * touch beside it closes it.
 */
@Composable
private fun FaceGrid(items: List<GalleryItem>, current: Int, config: WatchConfig?, clock: ZonedDateTime, arabic: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val c = NoorTheme.colors
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(interactionSource = null, indication = null, onClick = onDismiss).clearAndSetSemantics { })
    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 40.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(28.dp)
        val title = stringResource(R.string.watch_all_faces)
        Column(
            Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().clip(shape)
                .background(c.glassRaised.compositeOver(LocalBackdrop.current.at(0.4f))).glassEdge(shape, c.glassEdge, Color.Transparent)
                .clickable(interactionSource = null, indication = null) {}
                .semantics { paneTitle = title }.padding(top = 8.dp, bottom = 12.dp),
        ) {
            com.noor.app.ui.components.EditorBar(title, end = { com.noor.app.ui.components.EditorDone(onDismiss) })
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                for (row in items.indices.chunked(3)) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in row) {
                        val item = items[i]
                        val name = designName(item.design)
                        val here = i == current
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = name) { onPick(i) }.padding(vertical = 6.dp)
                                .semantics(mergeDescendants = true) { contentDescription = name; selected = here },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth(0.9f).widthIn(max = 120.dp).aspectRatio(1f)
                                .border(if (here) 2.5.dp else 1.dp, if (here) c.goldFill else c.glassEdge, CircleShape).padding(if (here) 4.dp else 2.dp)) {
                                FaceCanvas(item.design, config, false, Modifier.fillMaxSize().clip(CircleShape), clock = clock, deviceArabic = arabic)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(name, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp * limitedGrowth(1.2f)), color = if (here) c.textPrimary else c.textSecondary,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Under the gallery's face: what it is (a tag when it is the user's own, or changed, or on the watch), its name, one line, and where one is. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GalleryWords(
    item: GalleryItem, page: Int, count: Int, s: StudioState, status: StudioStatus, pageNumber: String, countNumber: String,
    onRename: () -> Unit, onSave: () -> Unit, onDelete: (String) -> Unit,
) {
    val c = NoorTheme.colors
    val d = item.design
    val name = designName(d)
    val onWatch = d == s.design && status == StudioStatus.SHOWING && (s.sentDesign == null || s.sentDesign == s.design) && !s.sending
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // (A name one gave a design may be long: two lines, centred, before it ends in "…".)
            Text(name, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp * limitedGrowth(1.3f), fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false).semantics { heading() })
            if (onWatch) Icon(Icons.Rounded.CheckCircle, stringResource(R.string.studio_on_watch), tint = c.success, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(4.dp))
        val line = templateDescriptionRes(d.id)?.takeIf { item.kind == GalleryKind.PRESET }?.let { stringResource(it) }
        val tag = when {
            item.kind == GalleryKind.MINE && item.edited -> stringResource(R.string.studio_tag_mine) + " · " + stringResource(R.string.studio_tag_edited)
            item.kind == GalleryKind.MINE -> stringResource(R.string.studio_tag_mine)
            item.edited -> stringResource(R.string.studio_tag_edited)
            else -> null
        }
        if (tag != null) Text(tag, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, letterSpacing = 0.4.sp), color = onSky(c.goldText), modifier = Modifier.padding(bottom = 2.dp))
        if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp), color = onSky(c.textSecondary), textAlign = TextAlign.Center,
            minLines = if (tag == null) 2 else 1)
        if (d.usesHealth) Text(stringResource(R.string.studio_health_sample), style = FootnoteStyle, color = onSky(c.textMuted), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
        // What can be done with this design, under its name: saving a changed one (a copy among one's own designs, or
        // one's own design's changes), and one's own designs' Rename and Delete. On as many lines as the text needs.
        val saveLabel = when {
            item.kind == GalleryKind.MINE && item.edited -> stringResource(R.string.studio_save_changes)
            item.kind != GalleryKind.MINE && (item.edited || item.kind == GalleryKind.OTHER) -> stringResource(R.string.studio_save_desc)
            else -> null
        }
        if (saveLabel != null || item.kind == GalleryKind.MINE) androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.padding(top = 4.dp),
        ) {
            if (saveLabel != null) NoorButton(saveLabel, onSave, kind = ButtonKind.Plain, icon = Icons.Rounded.BookmarkAdd, compact = true)
            if (item.kind == GalleryKind.MINE) {
                val deleted = stringResource(R.string.studio_deleted, name)
                NoorButton(stringResource(R.string.studio_rename), onRename, kind = ButtonKind.Plain, icon = Icons.Rounded.Edit, compact = true)
                NoorButton(stringResource(R.string.studio_delete), { onDelete(deleted) }, kind = ButtonKind.Plain, icon = Icons.Rounded.DeleteOutline, compact = true, danger = true)
            }
        }
        Spacer(Modifier.height(10.dp))
        val where = stringResource(R.string.studio_page_of, pageNumber, countNumber)
        if (count <= 12) Row(Modifier.semantics { contentDescription = where }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until count) {
                // (A wider gap where the user's own designs begin.)
                if (i == FaceTemplates.all.size) Spacer(Modifier.width(4.dp))
                Box(Modifier.size(if (i == page) 7.dp else 6.dp).clip(CircleShape).background(if (i == page) c.textPrimary else c.textMuted.copy(alpha = 0.4f)))
            }
        } else Text(stringResource(R.string.studio_count, pageNumber, countNumber), style = FootnoteStyle, color = onSky(c.textMuted), modifier = Modifier.semantics { contentDescription = where })
    }
}

/**
 * A tool beside the watch: its sign in a small round of glass and its name under it (0.32's review: bare signs were not
 * understood, and Reset's read as "refresh"). [on]: a tool that is a switch (how the face looks asleep), gold when on.
 */
@Composable
private fun StageTool(icon: ImageVector, label: String, enabled: Boolean, on: Boolean? = null, description: String? = null, onClick: () -> Unit) {
    val c = NoorTheme.colors
    val act = com.noor.app.ui.components.withTick(onClick)
    Column(
        Modifier.widthIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .then(
                if (on != null) Modifier.toggleable(on, enabled = enabled, role = Role.Switch) { act() }
                else Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = description ?: label, onClick = act),
            )
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else TonalColors.DISABLED }.padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (on == true) c.goldFill else TonalColors.fill(c)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on == true) c.onGold else c.textPrimary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp * limitedGrowth(1.2f)), color = onSky(c.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NoticeBar(n: Notice) {
    val c = NoorTheme.colors
    Row(
        Modifier.widthIn(max = Page.MaxWidth).fillMaxWidth().padding(horizontal = Page.Margin, vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(c.glassRaised.compositeOver(LocalBackdrop.current.at(0.9f))).heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(n.text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f).padding(vertical = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (n.undo != null) NoorButton(stringResource(R.string.studio_undo), n.undo, kind = ButtonKind.Plain, compact = true)
        else Spacer(Modifier.width(12.dp))
    }
}

/** Naming a design (saving it, renaming it): one field with the name already in it, kept while Android rebuilds the screen. */
@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    StudioAlert(title, onDismiss, {
        NoorButton(stringResource(R.string.studio_cancel), onDismiss, kind = ButtonKind.Plain, compact = true)
        NoorButton(confirm, { onDone(name.trim()) }, kind = ButtonKind.Plain, compact = true)
    }) {
        LabelField(name, Modifier.focusRequester(focus)) { name = it.take(40) }
    }
    // (The field takes the focus as the question opens, and the keyboard comes with it, as on iOS.)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/**
 * A question over the page (0.33): the page dimmed, a pane of the page's glass in the middle (raised over the keyboard
 * when there is one), its title, what is asked, and its answers at its foot. Back, or a touch beside it, is "Cancel".
 *
 * Drawn in the page rather than in a window of its own (0.32 used Material's dialog): so it is the page's own glass and
 * type, it shows in the design renders that are judged, and the tests reach it (a text field in a dialog window never
 * lets Robolectric's test clock come to rest: `docs/STUDIO_033_NOTES.md`, section 8).
 */
@Composable
internal fun StudioAlert(title: String, onDismiss: () -> Unit, answers: @Composable RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = NoorTheme.colors
    val motion = LocalAmbientMotion.current
    BackHandler(onBack = onDismiss)
    val shown = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) shown.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 600f)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss).clearAndSetSemantics { },
    )
    Box(Modifier.fillMaxSize().imePadding().padding(24.dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth()
                .graphicsLayer { alpha = shown.value; val k = 0.94f + 0.06f * shown.value; scaleX = k; scaleY = k }
                .clip(shape)
                // (A shade lighter than the page's cards, with their lit edge: round 3, the pane hardly stood out from the
                // dimmed page behind it.)
                .background(Color.White.copy(alpha = if (c.isDark) 0.07f else 0f).compositeOver(c.glassRaised.compositeOver(LocalBackdrop.current.at(0.4f))))
                .glassEdge(shape, c.glassEdge, Color.Transparent)
                // (A touch on the pane is the pane's, not the dimmed page's.)
                .clickable(interactionSource = null, indication = null) {}
                .semantics { paneTitle = title }.padding(start = 24.dp, end = 12.dp, top = 22.dp, bottom = 8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                modifier = Modifier.padding(end = 12.dp, bottom = 12.dp).semantics { heading() })
            Column(Modifier.padding(end = 12.dp)) { content() }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = answers)
        }
    }
}
