package com.noor.app.widget.editor

import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetFacts
import com.noor.app.widget.WidgetLooks
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.Widgets
import com.noor.app.widget.plain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import com.noor.app.ui.components.Feel
import com.noor.app.ui.components.feel

/** A home screen's wallpaper where the phone's own is not known: dusk over warm land, neither light nor dark. */
internal val NeutralWall = listOf(Color(0xFF2B3550), Color(0xFF6B5A6E), Color(0xFFB08670))

/**
 * The colours of the phone's own wallpaper (Android 8.1 and later tells an app its main colours, never the picture:
 * no permission is asked), so that the widget is judged on what it will stand on; else [NeutralWall].
 */
@Composable
internal fun rememberWall(given: List<Color>? = null): List<Color> {
    if (given != null) return given
    val context = LocalContext.current
    var wall by remember { mutableStateOf(NeutralWall) }
    LaunchedEffect(Unit) {
        val found = offMain {
            runCatching {
                if (android.os.Build.VERSION.SDK_INT < 27) null
                else android.app.WallpaperManager.getInstance(context.applicationContext).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.let { w ->
                    val first = Color(w.primaryColor.toArgb())
                    listOf(first, w.secondaryColor?.let { Color(it.toArgb()) } ?: first, w.tertiaryColor?.let { Color(it.toArgb()) } ?: w.secondaryColor?.let { Color(it.toArgb()) } ?: first)
                }
            }.getOrNull()
        }
        if (found != null) wall = found
    }
    return wall
}

/**
 * The widget itself, always in view: as the home screen shows it (its real views, the seconds turning), on a home
 * screen's backdrop, as large as the room allows ([maxWidget] high at most). It is the editor: a touch on a part of it
 * chooses the part ([EditorModel.choose]) and an outline marks it; a touch on its background leads to Colours.
 *
 * Its views are the home screen's own ([Widgets.previewBuilt]), rebuilt off the main thread a moment after each change
 * and at each new minute, and applied here as a home screen applies them; a new picture comes in softly over the old
 * (not while a slider is dragged, and not with the phone's animations off).
 */
@Composable
internal fun EditorStage(m: EditorModel, maxWidget: Dp, modifier: Modifier = Modifier, at: Instant? = null, onBuilt: (() -> Unit)? = null, wall: List<Color>? = null, glow: Float? = null) {
    val context = LocalContext.current
    val motion = LocalAmbientMotion.current
    var views by remember { mutableStateOf<RemoteViews?>(null) }
    var shownSize by remember { mutableStateOf(m.size) }
    var minute by remember { mutableIntStateOf(0) }
    val o = m.o; val size = m.size
    // (0.35 bug hunt C5) Rebuilt when this widget's countdown turns its minute (one second after the whole minute before a
    // prayer, Widgets.nextMinute), not at the clock's whole minute: until 0.34 the preview showed a minute too many beside
    // the turning seconds for 59 seconds of every minute.
    if (motion && at == null) LaunchedEffect(o.after, o.language, o.digits) {
        while (true) {
            val next = runCatching { offMain { Widgets.nextMinuteFor(context, m.kind, o) } }.getOrNull()
                ?: (System.currentTimeMillis() / 60_000L + 1) * 60_000L + 40L
            delay(maxOf(200L, next - System.currentTimeMillis()))
            minute++
        }
    }
    LaunchedEffect(o, size, minute) { EditorWork.doing {
        delay(60)
        var looks: WidgetLooks? = null; var facts: WidgetFacts? = null; var spots: List<PartSpot> = emptyList()
        val built = offMain {
            try {
                Widgets.previewBuilt(context, m.kind, o, size.first, size.second, at) { b ->
                    looks = b.design.looks; facts = b.design.facts; spots = PartSpots.of(m.kind, b.design)
                }
            } catch (e: Exception) { android.util.Log.w("MinhadWidget", "preview", e); null }
        }
        m.looks = looks; m.drawn = facts
        if (built != null) { m.spots = spots; views = built; shownSize = size }
        onBuilt?.invoke()
    } }
    // The page's first moment: every part that can be touched glows once, softly, and fades, so the hand learns that the
    // widget is the editor (as a first-run hint, never again on this visit; not with animations off; gone at a touch).
    val teach = remember { Animatable(0f) }
    var taught by rememberSaveable { mutableStateOf(false) }
    val ready = m.spots.isNotEmpty()
    LaunchedEffect(ready) {
        if (!ready || taught || !motion || !m.kind.prayers) return@LaunchedEffect
        delay(350)
        teach.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        delay(520)
        teach.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        taught = true
    }
    val colors = rememberWall(wall)
    val haptics = LocalHapticFeedback.current
    val spots by rememberUpdatedState(m.spots)
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
        val room = maxWidth - 32.dp
        val scale = minOf(1.15f, room.value / shownSize.first, maxWidget.value / shownSize.second)
        val w = (shownSize.first * scale).dp; val h = (shownSize.second * scale).dp
        // The stage's height follows the widget's (another shape is taller or flatter), on a spring.
        val stageH by animateDpAsState(h + 40.dp, if (motion) spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow) else snap(), label = "stage")
        val described = m.spoken?.let { stringResource(R.string.w033_preview, it) } ?: stringResource(R.string.w033_preview_plain)
        Box(Modifier.fillMaxWidth().height(stageH), contentAlignment = Alignment.Center) {
            Box(Modifier.size(w, h)) {
                // In the launcher's corner (the widget draws none of its own: it is clipped to the system's).
                views?.let { v ->
                    StageWidget(v, shownSize, scale, motion, Modifier.matchParentSize().clip(RoundedCornerShape((24 * scale).dp))) { m.spoken = it }
                }
                // Over the widget: the outline of the part chosen, and the touch that chooses (the widget's own touch,
                // which opens Minhad, never reaches it here).
                val density = androidx.compose.ui.platform.LocalDensity.current.density
                TeachGlow(if (glow != null || (!taught && motion)) PartSpots.everyOutline(m.spots, shownSize.first.toFloat(), shownSize.second.toFloat()) else emptyList(),
                    { if (m.part != null) 0f else glow ?: teach.value }, scale, Modifier.matchParentSize())
                PartOutline(m.part?.let { PartSpots.outlines(m.spots, it, shownSize.first.toFloat(), shownSize.second.toFloat()) } ?: emptyList(), m.part, scale, motion, Modifier.matchParentSize())
                val scaleNow = androidx.compose.runtime.rememberUpdatedState(scale)
                Box(Modifier.matchParentSize().semantics { contentDescription = described }.pointerInput(m.kind) {
                    // (Bug hunt, 10 December 2026) The scale read as it is at the tap: as a key, a new preview's size
                    // restarted the detector and a tap in progress was lost.
                    detectTapGestures { p ->
                        val scale = scaleNow.value
                        val hit = PartSpots.hit(spots, p.x / (density * scale), p.y / (density * scale))
                        haptics.feel(Feel.TICK)
                        when {
                            hit != null -> m.choose(if (hit == m.part) null else hit)
                            // The background: its choices are the Colours tab.
                            else -> { m.part = null; m.tab = EditorTab.COLOURS }
                        }
                    }
                })
            }
        }
    }
}

/** Every part's outline at once, faint, at [level] (0 to 1, read as it is drawn: the page is not composed again for it). */
@Composable
private fun TeachGlow(rects: List<android.graphics.RectF>, level: () -> Float, scale: Float, modifier: Modifier) {
    if (rects.isEmpty()) return
    val gold = NoorTheme.colors.gold
    Canvas(modifier) {
        val t = level()
        if (t <= 0f) return@Canvas
        val f = density * scale
        for (r in rects) {
            val tl = Offset(r.left * f, r.top * f); val sz = Size(r.width() * f, r.height() * f); val cr = CornerRadius(8.dp.toPx())
            drawRoundRect(gold.copy(alpha = 0.12f * t), tl, sz, cr)
            drawRoundRect(Color.Black.copy(alpha = 0.30f * t), tl, sz, cr, style = Stroke(3.dp.toPx()))
            drawRoundRect(Color(0xFFFFE9B8).copy(alpha = 0.75f * t), tl, sz, cr, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/**
 * The outline of the part chosen: a light line with a dark one under it (it must show on a sky, on white and on a
 * wallpaper alike) and a faint wash inside. It comes in on a spring from a little larger, as a thing picked up.
 */
@Composable
private fun PartOutline(rects: List<android.graphics.RectF>, part: EditorPart?, scale: Float, motion: Boolean, modifier: Modifier) {
    val gold = NoorTheme.colors.gold
    val k = remember { Animatable(1f) }
    LaunchedEffect(part) {
        if (part == null) return@LaunchedEffect
        if (!motion) { k.snapTo(1f); return@LaunchedEffect }
        k.snapTo(0f); k.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
    }
    Canvas(modifier) {
        val t = k.value
        val grow = (1f - t) * 5.dp.toPx()
        for (r in rects) {
            val f = density * scale
            val tl = Offset(r.left * f - grow, r.top * f - grow)
            val sz = Size(r.width() * f + 2 * grow, r.height() * f + 2 * grow)
            val cr = CornerRadius(8.dp.toPx() + grow)
            drawRoundRect(gold.copy(alpha = 0.16f * t), tl, sz, cr)
            drawRoundRect(Color.Black.copy(alpha = 0.45f * t), tl, sz, cr, style = Stroke(3.5.dp.toPx()))
            drawRoundRect(Color(0xFFFFE9B8).copy(alpha = t), tl, sz, cr, style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * [views] applied as a home screen applies them ([plain]), laid out at the widget's own size and shown at [scale]: the
 * real views, so the seconds wheel turns as it does on the home screen. A new picture fades in over the last one.
 * [spoken] hears what the widget tells a screen reader.
 */
@Composable
private fun StageWidget(views: RemoteViews, sizeDp: Pair<Int, Int>, scale: Float, motion: Boolean, modifier: Modifier, spoken: (String?) -> Unit) {
    AndroidView(
        // Left to right whatever the page's direction: the widget (at its full size, scaled about its top left) must start
        // at the host's left edge, as on a home screen (an Arabic widget mirrors its own content). The page speaks for
        // it (one sentence), so a screen reader does not walk through its pictures.
        factory = { ctx -> FrameLayout(ctx).apply {
            clipChildren = true; layoutDirection = View.LAYOUT_DIRECTION_LTR
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } },
        modifier = modifier,
        update = { host ->
            val d = host.resources.displayMetrics.density
            val w = (sizeDp.first * d).toInt(); val h = (sizeDp.second * d).toInt()
            val last = host.tag as? StageShown
            if (last == null || last.views !== views) {
                val v = runCatching { views.apply(plain(host.context), host) }.onFailure { android.util.Log.w("MinhadWidget", "preview apply", it) }.getOrNull()
                if (v != null) {
                    val now = android.os.SystemClock.uptimeMillis()
                    // Softly over the old picture; a change hard on the heels of the last (a slider) simply replaces it.
                    val soft = motion && host.childCount > 0 && last != null && now - last.at > 260 && last.size == sizeDp
                    if (!soft) host.removeAllViews()
                    host.addView(v, FrameLayout.LayoutParams(w, h))
                    if (soft) {
                        val old = (0 until host.childCount - 1).map { host.getChildAt(it) }
                        v.alpha = 0f
                        v.animate().alpha(1f).setDuration(180).withEndAction { old.forEach { host.removeView(it) } }.start()
                    }
                    host.tag = StageShown(views, now, sizeDp)
                    spoken(v.findViewById<View>(android.R.id.background)?.contentDescription?.toString())
                }
            }
            for (i in 0 until host.childCount) host.getChildAt(i).apply { pivotX = 0f; pivotY = 0f; scaleX = scale; scaleY = scale }
        },
    )
}

private class StageShown(val views: RemoteViews, val at: Long, val size: Pair<Int, Int>)

/**
 * Small pictures of the widget as it would be with other options (a ready-made look, another shape): each the real
 * widget, built as the home screen's and drawn once, [boxW]×[boxH] dp at most. Built one after another off the main
 * thread, a moment after [key] last changed.
 */
@Composable
internal fun rememberMinis(m: EditorModel, key: Any, variants: List<Pair<String, WidgetOptions>>, boxW: Float, boxH: Float, at: Instant? = null): Map<String, Bitmap> {
    val context = LocalContext.current
    var minis by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(key, boxW, boxH) { EditorWork.doing {
        delay(140)
        val density = context.resources.displayMetrics.density
        for ((id, o) in variants) {
            val size = com.noor.app.widget.previewSize(m.kind, o, null)
            val views = offMain { runCatching { Widgets.previewBuilt(context, m.kind, o, size.first, size.second, at) }.getOrNull() } ?: continue
            // (Applied on the main thread, as a home screen applies them; then made small off it.)
            val full = runCatching { com.noor.app.widget.draw(context, views, size) }.onFailure { android.util.Log.w("MinhadWidget", "mini", it) }.getOrNull() ?: continue
            val k = minOf(boxW / size.first, boxH / size.second)
            val small = offMain {
                Bitmap.createScaledBitmap(full, maxOf(1, (size.first * k * density).toInt()), maxOf(1, (size.second * k * density).toInt()), true)
            }
            minis = minis + (id to small)
            kotlinx.coroutines.yield()
        }
    } }
    return minis
}

/**
 * [work] done off the main thread, and its answer handed back ON the main thread, whatever dispatcher the caller runs on.
 * The editor's effects write Compose state (the preview, its parts, the small pictures) after their work, and that state
 * must be written on the main thread. In the app a composition's effects come back to the main thread by themselves;
 * in Compose's tests they run on an unconfined dispatcher, so a plain `withContext(Dispatchers.Default)` came back on the
 * worker that did the work: the state was written there, and the change it announced woke the composition there while
 * the main thread was measuring ("performMeasureAndLayout called during measure layout", WidgetEditorTest2 on GitHub,
 * 10 December 2026). The extra `Main.immediate` costs nothing when the caller is already on the main thread.
 */
internal suspend fun <T> offMain(work: suspend CoroutineScope.() -> T): T =
    withContext(Dispatchers.Main.immediate) { withContext(Dispatchers.Default, work) }

/** How many of the editor's pictures are being made (the tests wait for none before they look). */
internal object EditorWork {
    val pending = java.util.concurrent.atomic.AtomicInteger(0)
    suspend fun doing(work: suspend () -> Unit) { pending.incrementAndGet(); try { work() } finally { pending.decrementAndGet() } }
}
