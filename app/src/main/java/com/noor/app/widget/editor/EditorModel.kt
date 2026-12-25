package com.noor.app.widget.editor

import android.graphics.RectF
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.noor.app.R
import com.noor.app.widget.Design
import com.noor.app.widget.HighlightStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.LayoutBy
import com.noor.app.widget.Offer
import com.noor.app.widget.PlaceMode
import com.noor.app.widget.ShuruqChoice
import com.noor.app.widget.SkyLight
import com.noor.app.widget.TextColor
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetFacts
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetLooks
import com.noor.app.widget.WidgetOffers
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.previewSize
import com.noor.app.widget.provisionalFacts

/**
 * (0.33) The widget editor, redesigned. The owner (30 November 2026): "the widget editor and the watch editor ... not
 * really intuitive. I want you to see what's easy for humans to use. Make it very intuitive and easy to use."
 *
 * Until 0.32 the editor was one page about three screens long: fifteen groups of chips and switches under a preview
 * that scrolled away. Now the widget itself stays at the top, and is the editor: a touch on a part of it (the name,
 * the time, the countdown, the icon, the dates, the bar) chooses that part and shows its few choices. Under it, four
 * tabs: [EditorTab.STYLE] (ready-made looks and the shapes, as small pictures of the widget itself),
 * [EditorTab.COLOURS], [EditorTab.SHOW] (the parts this layout has, each with a switch) and [EditorTab.MORE] (the rare
 * ones). Nothing a widget draws changed, nor how its options are kept ([WidgetOptions.encode]); which choices a layout
 * is offered is still [WidgetOffers.offer], and every choice of 0.32 is still here ([EditorMap], `WidgetEditorTest`).
 */
internal enum class EditorTab(val title: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    STYLE(R.string.w033_tab_style, Icons.Rounded.AutoAwesome), COLOURS(R.string.w033_tab_colours, Icons.Rounded.Palette),
    SHOW(R.string.w033_tab_show, Icons.Rounded.Visibility), MORE(R.string.w033_tab_more, Icons.Rounded.Tune),
}

/**
 * A part of a widget that can be pointed at. [master] is the switch that shows or hides it (none: it is always there,
 * or it is several things, as the dates).
 */
internal enum class EditorPart(val title: Int, val master: WidgetControl?) {
    ICON(R.string.w_show_icon, WidgetControl.SHOW_ICON),
    NAME(R.string.w_show_name, WidgetControl.SHOW_NAME),
    TIME(R.string.w_show_time, WidgetControl.SHOW_TIME),
    COUNT(R.string.widget_opt_countdown, WidgetControl.COUNTDOWN),
    BAR(R.string.w_show_bar, WidgetControl.BAR),
    PLACE(R.string.widget_opt_place, WidgetControl.PLACE),
    DATES(R.string.w033_part_dates, null),
    LATER(R.string.w_show_later, WidgetControl.LATER),
    LIST(R.string.w033_part_list, null),
    RING(R.string.w033_part_ring, null),
    ARC(R.string.w033_part_arc, null),
}

/**
 * Where every choice of the editor lives: in a tab, in a part's own panel (reached by touching the part on the widget,
 * or from its row in the Show tab), or both. `WidgetEditorTest` fails if a [WidgetControl] has no home here, or if a
 * choice a layout is offered cannot be reached in that layout.
 */
internal object EditorMap {
    val tabs: Map<EditorTab, List<WidgetControl>> = mapOf(
        EditorTab.STYLE to listOf(WidgetControl.TEXT_SIZE, WidgetControl.ALIGN),
        EditorTab.COLOURS to listOf(WidgetControl.BACKGROUND, WidgetControl.SKY_LIGHT, WidgetControl.COLOR1, WidgetControl.COLOR2, WidgetControl.OPACITY,
            WidgetControl.TEXT_COLOR, WidgetControl.ACCENT),
        // The Show tab: one row for each of these that the layout is offered (a switch each), in the order a widget reads.
        EditorTab.SHOW to listOf(WidgetControl.SHOW_ICON, WidgetControl.SHOW_NAME, WidgetControl.SHOW_TIME, WidgetControl.COUNTDOWN, WidgetControl.BAR,
            WidgetControl.PLACE, WidgetControl.HIJRI, WidgetControl.GREGORIAN, WidgetControl.LATER, WidgetControl.PRAYERS),
        EditorTab.MORE to listOf(WidgetControl.LANGUAGE, WidgetControl.DIGITS, WidgetControl.TIME_FORMAT, WidgetControl.AMPM, WidgetControl.AFTER, WidgetControl.TAP),
    )

    /** A part's panel: its switch first, then its own choices. */
    val parts: Map<EditorPart, List<WidgetControl>> = mapOf(
        EditorPart.ICON to listOf(WidgetControl.SHOW_ICON, WidgetControl.ICON_STYLE, WidgetControl.ACCENT),
        EditorPart.NAME to listOf(WidgetControl.SHOW_NAME),
        EditorPart.TIME to listOf(WidgetControl.SHOW_TIME, WidgetControl.AMPM),
        EditorPart.COUNT to listOf(WidgetControl.COUNTDOWN, WidgetControl.MAIN, WidgetControl.COUNT_STYLE, WidgetControl.SECONDS),
        EditorPart.BAR to listOf(WidgetControl.BAR, WidgetControl.ACCENT),
        // (The place's line carries the dates too where they fit beside it: a touch on it shows all three.)
        EditorPart.PLACE to listOf(WidgetControl.PLACE, WidgetControl.HIJRI, WidgetControl.GREGORIAN),
        EditorPart.DATES to listOf(WidgetControl.HIJRI, WidgetControl.GREGORIAN),
        EditorPart.LATER to listOf(WidgetControl.LATER, WidgetControl.PRAYERS),
        // (Its signs are its own: how they are coloured is chosen here too, and the highlight colour that waits for it.)
        EditorPart.LIST to listOf(WidgetControl.PRAYERS, WidgetControl.PAST, WidgetControl.HIGHLIGHT, WidgetControl.ICON_STYLE, WidgetControl.ACCENT),
        EditorPart.RING to listOf(WidgetControl.ACCENT),
        EditorPart.ARC to listOf(WidgetControl.ACCENT),
    )

    /** The part whose row in the Show tab opens a panel holding [c] (a row's own switch is its part's master). */
    fun partOfRow(c: WidgetControl): EditorPart? = EditorPart.entries.firstOrNull { it.master == c }

    /**
     * The rows of the Show tab that lead on to a part's panel though the part has no switch of its own: the list of
     * prayers (how the past ones and the next one look).
     */
    val plainRows: List<EditorPart> = listOf(EditorPart.LIST)

    /** Every place [c] can be changed in: its tabs and its parts. */
    fun homes(c: WidgetControl): Pair<List<EditorTab>, List<EditorPart>> =
        tabs.filterValues { c in it }.keys.toList() to parts.filterValues { c in it }.keys.toList()
}

/**
 * A ready-made look: a whole, tasteful set of the choices of the Colours tab, applied in one touch. It sets every one
 * of them, so a widget wearing it looks the same whatever it wore before; what the widget shows, its shape and its
 * text size stay the person's own.
 */
internal class WidgetStyle(val id: String, val name: Int, private val look: StyleLook) {
    fun applyTo(o: WidgetOptions): WidgetOptions = o.copy(
        background = look.background, skyLight = look.sky, opacity = 100, textColor = TextColor.AUTO, accent = look.accent,
        // (A widget of 0.24 with "Icons: Off" keeps its signs hidden: the look says how signs are coloured, not whether.)
        showIcon = WidgetOffers.iconsShown(o), icons = look.icons, highlight = HighlightStyle.FILLED,
    )

    /** [o] wears this look: applying it would change nothing that is seen. */
    fun matches(o: WidgetOptions): Boolean = key(applyTo(o)) == key(o)

    private fun key(o: WidgetOptions): List<Any?> = listOf(o.background, if (o.background == WidgetBackground.SKY) o.skyLight else null, o.opacity, o.textColor, o.accent,
        o.icons == IconStyle.MONO, o.highlight)
}

/** What a ready-made look sets. */
internal class StyleLook(val background: WidgetBackground, val sky: SkyLight = SkyLight.LIVE, val accent: WidgetAccent = WidgetAccent.GOLD,
                         val icons: IconStyle = IconStyle.COLOR)

internal object WidgetStyles {
    /** In the order they are wanted: the sky (every kind's own but the strip's), the two plain ones, glass, then the sky held at an hour, and the words alone. */
    val all: List<WidgetStyle> = listOf(
        WidgetStyle("sky", R.string.w033_style_sky, StyleLook(WidgetBackground.SKY)),
        WidgetStyle("dark", R.string.w033_style_dark, StyleLook(WidgetBackground.DARK)),
        WidgetStyle("light", R.string.w033_style_light, StyleLook(WidgetBackground.LIGHT)),
        WidgetStyle("glass", R.string.w033_style_glass, StyleLook(WidgetBackground.GLASS, accent = WidgetAccent.WHITE, icons = IconStyle.MONO)),
        WidgetStyle("sunset", R.string.w033_style_sunset, StyleLook(WidgetBackground.SKY, SkyLight.GOLDEN)),
        WidgetStyle("night", R.string.w033_style_night, StyleLook(WidgetBackground.SKY, SkyLight.NIGHT)),
        WidgetStyle("text", R.string.w033_style_text, StyleLook(WidgetBackground.CLEAR, accent = WidgetAccent.WHITE, icons = IconStyle.MONO)),
    )
}

/** Where a part stands on the widget as drawn, in the widget's own dp. */
internal class PartSpot(val part: EditorPart, val box: RectF)

/**
 * Where the parts of a widget are, from what it drew ([Design.drawn]: every text with its role; [Design.spots]: the
 * signs, the bar, the ring, the arc): a touch on the widget's picture chooses the part under the finger.
 */
internal object PartSpots {
    private fun partOf(role: String): EditorPart? = when {
        role == "name" -> EditorPart.NAME
        role == "time" -> EditorPart.TIME
        role == "countdown" -> EditorPart.COUNT
        role == "place" -> EditorPart.PLACE
        role == "date" -> EditorPart.DATES
        role.startsWith("later_") -> EditorPart.LATER
        role.startsWith("row_") || role.startsWith("col_") -> EditorPart.LIST
        role == "rise" || role == "set" || role == "arc" -> EditorPart.ARC
        role == "bar" -> EditorPart.BAR
        role == "ring" -> EditorPart.RING
        else -> null
    }

    fun of(kind: WidgetKind, d: Design): List<PartSpot> {
        // The Hijri date widget has no parts to choose (its words are one thing): nothing to point at.
        if (!kind.prayers) return emptyList()
        val out = ArrayList<PartSpot>()
        for (t in d.drawn) partOf(t.role)?.let { p -> if (!t.ink.isEmpty) out += PartSpot(p, RectF(t.ink)) }
        val list = union(out.filter { it.part == EditorPart.LIST }.map { it.box })
        val later = union(out.filter { it.part == EditorPart.LATER }.map { it.box })
        for (s in d.spots) {
            val p = if (s.role == "icon") when {
                // A sign inside the list of prayers, or beside the prayers after the next one, belongs to it.
                list != null && RectF.intersects(inflate(list, 12f), s.box) -> EditorPart.LIST
                later != null && RectF.intersects(inflate(later, 12f), s.box) -> EditorPart.LATER
                else -> EditorPart.ICON
            } else partOf(s.role)
            if (p != null) out += PartSpot(p, RectF(s.box))
        }
        return out
    }

    private fun inflate(r: RectF, by: Float) = RectF(r.left - by, r.top - by, r.right + by, r.bottom + by)
    private fun union(rs: List<RectF>): RectF? = if (rs.isEmpty()) null else RectF(rs[0]).also { u -> rs.forEach { u.union(it) } }

    /**
     * The part at ([x], [y]) (the widget's dp): the smallest thing under a fingertip (a touch is taken [reach] dp wide
     * all round), so the name inside the ring is the name, and the ring round it the ring. The ring and the arc count
     * only near their line. Null: nothing there (the background).
     */
    fun hit(spots: List<PartSpot>, x: Float, y: Float, reach: Float = 8f): EditorPart? =
        spots.filter { inflate(it.box, reach).contains(x, y) }.minByOrNull { it.box.width() * it.box.height() }?.part

    /**
     * The outline that marks [part] as chosen: one box round all its pieces (a list's columns, the Sun's path and its two
     * times, a name and its line), 4 dp of air around it, inside the widget. (Until the first critique of 0.33 each
     * piece had its own: a list of six prayers wore eighteen little boxes.)
     */
    fun outlines(spots: List<PartSpot>, part: EditorPart, w: Float, h: Float): List<RectF> {
        val all = union(spots.filter { it.part == part }.map { it.box }) ?: return emptyList()
        return listOf(inflate(all, 4f).apply { left = maxOf(1f, left); top = maxOf(1f, top); right = minOf(w - 1f, right); bottom = minOf(h - 1f, bottom) })
    }

    /** Every part's outline, for the page's first moment: what can be touched, shown once. */
    fun everyOutline(spots: List<PartSpot>, w: Float, h: Float): List<RectF> = spots.map { it.part }.distinct().flatMap { outlines(spots, it, w, h) }
}

/**
 * The editor's state: the options as they are, what the widget just drawn says of itself, the tab and the part
 * chosen, and what can be undone. Every change is kept at once ([onChange]: saved for this widget and the home screen
 * updated), as before; Undo steps back through the changes made on this visit.
 */
@Stable
internal class EditorModel(
    val kind: WidgetKind,
    /** A placed widget (its own size and layout), or (false) the defaults for new widgets of the kind. */
    val own: Boolean,
    private val sizeDp: Pair<Int, Int>,
    initial: WidgetOptions,
    past: List<String> = emptyList(),
    ahead: List<String> = emptyList(),
    tab: EditorTab = EditorTab.STYLE,
    part: EditorPart? = null,
) {
    var onChange: (WidgetOptions) -> Unit = {}

    var o by mutableStateOf(initial)
        private set
    var tab by mutableStateOf(tab)
    var part by mutableStateOf(part)

    /** What the widget as last drawn says of itself: its colours, its facts, where its parts are. */
    var looks by mutableStateOf<WidgetLooks?>(null)
    var drawn by mutableStateOf<WidgetFacts?>(null)
    var spots by mutableStateOf<List<PartSpot>>(emptyList())
    /** What a screen reader says of the widget as drawn. */
    var spoken by mutableStateOf<String?>(null)

    /** The options before each change of this visit (the last one last), and those undone, to be done again. */
    val past = mutableStateListOf<String>().apply { addAll(past) }
    val ahead = mutableStateListOf<String>().apply { addAll(ahead) }
    private var lastKey: String? = null
    private var lastAt = 0L

    /** The size the widget is shown at: a placed widget's own, or its layout's base size. */
    val size: Pair<Int, Int> get() = previewSize(kind, o, if (own) sizeDp else null)

    val facts: WidgetFacts get() = drawn?.takeIf { d -> o.layout !in kind.layouts || d.layout == o.layout } ?: provisionalFacts(kind, o, size)

    /** The layout the widget is drawn in. */
    val layout: WidgetLayout get() = o.layout.takeIf { it in kind.layouts } ?: WidgetRender.autoLayout(kind, size.first, size.second)

    /**
     * Whether a choice is offered ([WidgetOffers.offer]). The defaults for new widgets with no shape chosen: what any
     * of the kind's layouts would show.
     */
    fun offer(c: WidgetControl): Offer = offerFor(kind, own, o, facts, c)

    /** Whether this widget has the part [p] (its switch, or one of its own choices, is offered; the ring and the arc where they are drawn). */
    fun partShown(p: EditorPart): Boolean = when (p) {
        EditorPart.RING -> WidgetOffers.Part.RING in partsNow()
        EditorPart.ARC -> WidgetOffers.Part.ARC in partsNow()
        EditorPart.LIST -> offer(WidgetControl.PAST).shown || offer(WidgetControl.HIGHLIGHT).shown
        EditorPart.DATES -> offer(WidgetControl.HIJRI).shown || offer(WidgetControl.GREGORIAN).shown
        else -> offer(p.master!!).shown
    }

    private fun partsNow() = WidgetOffers.parts(kind, layout)

    /**
     * A change. [key] names a choice that changes many times in one gesture (a slider): its steps within a moment of
     * each other are one step to undo.
     */
    fun set(n: WidgetOptions, key: String? = null, now: Long = System.currentTimeMillis()) {
        if (n == o) return
        // The shape it has already, now chosen by the user: kept, and nothing to undo.
        if (n.copy(layoutBy = o.layoutBy) == o) { o = n; onChange(n); return }
        val same = key != null && key == lastKey && now - lastAt < 900
        if (!same) { past += o.encode(); while (past.size > 40) past.removeAt(0) }
        ahead.clear()
        lastKey = key; lastAt = now
        o = n; onChange(n)
    }

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = ahead.isNotEmpty()

    fun undo() {
        if (past.isEmpty()) return
        val last = past.removeAt(past.size - 1)
        ahead += o.encode(); lastKey = null
        o = WidgetOptions.decode(last, kind.defaults); onChange(o)
    }

    fun redo() {
        if (ahead.isEmpty()) return
        val next = ahead.removeAt(ahead.size - 1)
        past += o.encode(); lastKey = null
        o = WidgetOptions.decode(next, kind.defaults); onChange(o)
    }

    /** Back to the kind's own look (a placed widget keeps a layout: the one for its size). It can be undone. */
    fun reset() = set(kind.defaults.let { d ->
        if (!own) return@let d
        val byRule = WidgetRender.autoLayout(kind, sizeDp.first, sizeDp.second)
        // (One from before [LayoutBy] that has the rule's layout already: nothing changes, and nothing is said.)
        d.copy(layout = byRule, layoutBy = if (o.layoutBy == LayoutBy.UNSAID && o.layout == byRule) LayoutBy.UNSAID else LayoutBy.RULE)
    })

    /** A part chosen (by a touch on the widget, or from its row): its panel, under the Show tab. */
    fun choose(p: EditorPart?) { part = p; if (p != null) tab = EditorTab.SHOW }

    companion object {
        fun offerFor(kind: WidgetKind, own: Boolean, o: WidgetOptions, facts: WidgetFacts, c: WidgetControl): Offer =
            if (!own && o.layout !in kind.layouts) kind.layouts.map { WidgetOffers.offer(kind, c, o, facts.copy(layout = it)) }.let { all -> all.firstOrNull { it.works } ?: all.firstOrNull { it.shown } ?: Offer.No }
            else WidgetOffers.offer(kind, c, o, facts)
    }
}

/** A switch of the editor: what it shows or hides, and how it is kept. */
internal class EditorToggle(val c: WidgetControl, val title: Int, val get: (WidgetOptions) -> Boolean, val put: (WidgetOptions, Boolean) -> WidgetOptions)

internal object EditorToggles {
    val all: List<EditorToggle> = listOf(
        EditorToggle(WidgetControl.SHOW_ICON, R.string.w_show_icon, { WidgetOffers.iconsShown(it) }) { o, v -> o.copy(showIcon = v, icons = if (v && o.icons == IconStyle.OFF) IconStyle.COLOR else o.icons) },
        EditorToggle(WidgetControl.SHOW_NAME, R.string.w_show_name, { it.showName }) { o, v -> o.copy(showName = v) },
        EditorToggle(WidgetControl.SHOW_TIME, R.string.w_show_time, { it.showTime }) { o, v -> o.copy(showTime = v) },
        EditorToggle(WidgetControl.COUNTDOWN, R.string.widget_opt_countdown, { it.countdown }) { o, v -> o.copy(countdown = v) },
        EditorToggle(WidgetControl.SECONDS, R.string.w033_seconds, { it.seconds }) { o, v -> o.copy(seconds = v) },
        EditorToggle(WidgetControl.BAR, R.string.w_show_bar, { it.showBar }) { o, v -> o.copy(showBar = v) },
        // The place: on (the area and its city, or as last chosen) or off.
        EditorToggle(WidgetControl.PLACE, R.string.widget_opt_place, { it.placeShown != PlaceMode.OFF }) { o, v -> o.copy(place = v, placeMode = if (v && o.placeMode == PlaceMode.OFF) PlaceMode.FULL else o.placeMode) },
        EditorToggle(WidgetControl.HIJRI, R.string.widget_opt_hijri, { it.hijri }) { o, v -> o.copy(hijri = v) },
        EditorToggle(WidgetControl.GREGORIAN, R.string.w_show_greg, { it.gregorian }) { o, v -> o.copy(gregorian = v) },
        EditorToggle(WidgetControl.LATER, R.string.w_show_later, { it.showLater }) { o, v -> o.copy(showLater = v) },
        // Shuruq among the prayers (0.32: "where there is room" draws as "with"): shown or not.
        EditorToggle(WidgetControl.PRAYERS, R.string.w033_shuruq, { it.shuruqShown != ShuruqChoice.HIDE }) { o, v -> o.copy(shuruq = v, shuruqChoice = if (v) ShuruqChoice.SHOW else ShuruqChoice.HIDE) },
        EditorToggle(WidgetControl.AMPM, R.string.w_ampm, { it.ampm }) { o, v -> o.copy(ampm = v) },
    )
    fun of(c: WidgetControl): EditorToggle? = all.firstOrNull { it.c == c }
}
