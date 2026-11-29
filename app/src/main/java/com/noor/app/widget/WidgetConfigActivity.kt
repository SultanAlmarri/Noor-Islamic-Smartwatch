package com.noor.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.rememberSun
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.settings.SectionFooter
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsSwitch
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A widget's settings (0.23; 0.24 every part of it can be chosen): opened by the home screen when the widget is
 * placed (before Android 12) or from its menu (long press, Settings; Android 12 and later), and from Minhad's
 * Settings → Widgets. At the top, the widget itself, redrawn as each option changes, at its own size or the kind's
 * small, wide and large ones; under it, Look, Content and Tap. Each change is kept at once for this widget and the
 * home screen updated. With no widget id the page edits the defaults for new widgets of the kind.
 */
class WidgetConfigActivity : AppCompatActivity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // The widget is placed whatever the page's end (its defaults are good): leaving it never takes the widget away.
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val manager = AppWidgetManager.getInstance(this)
        val provider = runCatching { manager.getAppWidgetInfo(id)?.provider?.className }.getOrNull()
        val defaultsFor = intent?.getStringExtra(EXTRA_DEFAULTS_KIND)?.let { n -> WidgetKind.entries.firstOrNull { it.name == n } }
        val kind = WidgetKind.ofClassName(provider) ?: defaultsFor ?: run { finish(); return }
        val editingDefaults = provider == null
        val container = (application as NoorApplication).container
        val size = if (editingDefaults) kind.previewDp else Widgets.sizeDp(manager, id, kind)
        // (0.27) A placed widget shows the layout it has (one not yet settled: the one for its size).
        val start = if (editingDefaults) WidgetOptionsStore.defaults(this, kind)
            else WidgetOptionsStore.load(this, id, kind).let { o -> if (o.layout in kind.layouts) o else o.copy(layout = WidgetRender.autoLayout(kind, size.first, size.second)) }
        setContent {
            val settings by container.settings.settings.collectAsState(initial = null)
            val s = settings ?: AppSettings()
            NoorTheme(s.theme, rememberSun(s)) {
                NoorBackground {
                    if (settings != null) WidgetSettings(kind, start, size,
                        onChange = { o ->
                            if (editingDefaults) WidgetOptionsStore.saveDefaults(this@WidgetConfigActivity, kind, o)
                            else WidgetOptionsStore.save(this@WidgetConfigActivity, id, o)
                            Widgets.refreshAsync(this@WidgetConfigActivity)
                        },
                        onDone = { finish() },
                        onApplyAll = if (editingDefaults) null else { o -> applyToAll(this@WidgetConfigActivity, o) },
                        own = !editingDefaults,
                        onAdd = if (editingDefaults) pinner(this@WidgetConfigActivity, kind) else null,
                    )
                }
            }
        }
    }

    companion object {
        /** Opens the page for the defaults of new widgets of a kind (its name), with no widget id. */
        const val EXTRA_DEFAULTS_KIND = "com.noor.app.widget.DEFAULTS_KIND"

        /**
         * These options for every Minhad widget on the home screen, and as the defaults for new ones; (0.27) each keeps
         * its own layout (an arrangement belongs to its kind and its place on the screen, not to a look).
         */
        fun applyToAll(context: Context, o: WidgetOptions) {
            val manager = AppWidgetManager.getInstance(context)
            for (k in WidgetKind.entries) {
                val ids = runCatching { manager.getAppWidgetIds(android.content.ComponentName(context, k.provider)) }.getOrNull() ?: IntArray(0)
                for (i in ids) WidgetOptionsStore.save(context, i, o.copy(layout = WidgetOptionsStore.load(context, i, k).layout))
                WidgetOptionsStore.saveDefaults(context, k, o.copy(layout = WidgetOptionsStore.defaults(context, k).layout))
            }
            Widgets.refreshAsync(context)
        }

        /** (0.27) Asks the home screen to place a widget of [kind] (with the defaults just chosen), where it can; else null. */
        fun pinner(context: Context, kind: WidgetKind): (() -> Unit)? {
            if (android.os.Build.VERSION.SDK_INT < 26) return null
            val manager = AppWidgetManager.getInstance(context)
            if (!runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) return null
            return { runCatching { manager.requestPinAppWidget(android.content.ComponentName(context, kind.provider), null, null) } }
        }
    }
}

/**
 * (0.27) The size the page shows the widget at: a placed widget's own ([own]), or (the defaults for new widgets) the
 * base size of the layout chosen, as a new widget of it is placed.
 */
internal fun previewSize(kind: WidgetKind, o: WidgetOptions, own: Pair<Int, Int>?): Pair<Int, Int> {
    if (own != null) return own
    val l = o.layout.takeIf { it in kind.layouts } ?: kind.layouts.first()
    return l.baseW to l.baseH
}

/** The settings page: the live preview and the options. Also drawn by the tests. */
@Composable
internal fun WidgetSettings(kind: WidgetKind, initial: WidgetOptions, sizeDp: Pair<Int, Int>, onChange: (WidgetOptions) -> Unit, onDone: () -> Unit,
                            preview: (suspend (Context, WidgetOptions, Pair<Int, Int>) -> RemoteViews?)? = null,
                            onApplyAll: ((WidgetOptions) -> Unit)? = null, own: Boolean = true, onAdd: (() -> Unit)? = null) {
    var o by remember { mutableStateOf(initial) }
    fun set(n: WidgetOptions) { o = n; onChange(n) }
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val prayers = kind.prayers
    var applied by remember { mutableStateOf(false) }
    var looks by remember { mutableStateOf<WidgetLooks?>(null) }
    val size = previewSize(kind, o, if (own) sizeDp else null)
    // (0.32) What the widget as just drawn says of itself (its layout, language, clock...): which choices change it.
    var drawn by remember { mutableStateOf<WidgetFacts?>(null) }
    val rtlPage = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val facts = drawn?.takeIf { d -> o.layout !in kind.layouts || d.layout == o.layout } ?: provisionalFacts(kind, o, size, rtlPage)
    // The defaults for new widgets with no layout chosen: what any of the kind's layouts would show.
    fun offer(c: WidgetControl): Offer =
        if (!own && o.layout !in kind.layouts) kind.layouts.map { WidgetOffers.offer(kind, c, o, facts.copy(layout = it)) }.let { all -> all.firstOrNull { it.works } ?: all.firstOrNull { it.shown } ?: Offer.No }
        else WidgetOffers.offer(kind, c, o, facts)
    fun on(c: WidgetControl) = offer(c).shown
    NoorPage(stringResource(kind.nameRes), PaddingValues(top = bars.calculateTopPadding(), bottom = bars.calculateBottomPadding() + 16.dp), onBack = onDone) {
        WidgetPreview(kind, o, size, preview) { l, f -> looks = l; drawn = f }
        // (0.27) The arrangement: kept at every size the widget is made (the defaults: or as the size it is placed at).
        if (kind.layouts.size > 1) {
            val layouts = (if (own) emptyList() else listOf(WidgetLayout.AUTO)) + kind.layouts
            Chips(layouts.map { it to stringResource(it.nameRes) }, o.layout.takeIf { it in layouts } ?: layouts.first()) { set(o.copy(layout = it)) }
        }

        // ---- Look ----
        SettingsSection(stringResource(R.string.widget_section_look)) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(stringResource(R.string.widget_opt_background))
                val bgs = listOf(WidgetBackground.SKY to R.string.widget_bg_sky, WidgetBackground.SOLID to R.string.w_bg_solid, WidgetBackground.GRADIENT to R.string.w_bg_gradient,
                    WidgetBackground.DARK to R.string.widget_bg_dark, WidgetBackground.LIGHT to R.string.widget_bg_light, WidgetBackground.AUTO to R.string.w_bg_auto,
                    WidgetBackground.GLASS to R.string.widget_bg_glass, WidgetBackground.YOU to R.string.widget_bg_you, WidgetBackground.CLEAR to R.string.w_bg_clear)
                    .filter { it.first != WidgetBackground.YOU || android.os.Build.VERSION.SDK_INT >= 31 }
                Chips(bgs.map { it.first to stringResource(it.second) }, o.background) { set(o.copy(background = it)) }
                if (on(WidgetControl.SKY_LIGHT)) Chips(listOf(SkyLight.LIVE to R.string.w_sky_live, SkyLight.DAWN to R.string.w_sky_dawn, SkyLight.DAY to R.string.w_sky_day,
                    SkyLight.GOLDEN to R.string.w_sky_golden, SkyLight.NIGHT to R.string.w_sky_night).map { it.first to stringResource(it.second) }, o.skyLight) { set(o.copy(skyLight = it)) }
                if (on(WidgetControl.COLOR2)) {
                    Label(stringResource(R.string.w_gradient_top)); ColorChoice(o.color1) { set(o.copy(color1 = it)) }
                    Label(stringResource(R.string.w_gradient_bottom)); ColorChoice(o.color2) { set(o.copy(color2 = it)) }
                } else if (on(WidgetControl.COLOR1)) ColorChoice(o.color1) { set(o.copy(color1 = it)) }
                if (on(WidgetControl.OPACITY)) {
                    // (0.32) From the least the widget honours: under it the text would not read, and it is made more solid.
                    val least = facts.minOpacity.coerceIn(20, 100) / 100f
                    Label(stringResource(R.string.widget_opt_opacity))
                    GoldSlider(maxOf(o.opacity / 100f, least), least..1f) { set(o.copy(opacity = (it * 100).toInt().coerceIn(facts.minOpacity, 100))) }
                }
                Label(stringResource(R.string.w_text_color))
                Chips(listOf(TextColor.AUTO to R.string.w_auto, TextColor.WHITE to R.string.w_white, TextColor.BLACK to R.string.w_black, TextColor.CUSTOM to R.string.w_custom)
                    .map { it.first to stringResource(it.second) }, o.textColor) { set(o.copy(textColor = it)) }
                if (o.textColor == TextColor.CUSTOM) Hsv(o.textCustom) { set(o.copy(textCustom = it)) }
                // Beside the colour: it would not read here, and what the widget shows instead.
                looks?.takeIf { it.textFallback }?.let { l ->
                    val shown = when (l.ink) { 0xFFFFFFFF.toInt() -> R.string.w_shown_white; 0xFF1C1C1E.toInt() -> R.string.w_shown_black; else -> R.string.w_shown_readable }
                    Warning(stringResource(R.string.w_warn_text_shown, stringResource(shown)))
                }
                val accent = offer(WidgetControl.ACCENT)
                if (accent.shown) {
                    Label(stringResource(R.string.widget_opt_accent))
                    if (accent is Offer.Needs) Reason(stringResource(accent.why))
                    val accents = WidgetAccent.entries.filter { it != WidgetAccent.YOU || android.os.Build.VERSION.SDK_INT >= 31 }
                    Swatches(accents, o.accent, enabled = accent.works) { set(o.copy(accent = it)) }
                    if (accent.works && o.accent == WidgetAccent.CUSTOM) Hsv(o.accentCustom) { set(o.copy(accentCustom = it)) }
                    if (accent.works && (looks?.accentFallback == true || drawn?.accentShown == false)) Warning(stringResource(R.string.w_warn_accent))
                }
                if (offer(WidgetControl.ICON_STYLE).works) {
                    // (0.32) Colourful or in one colour; whether there are signs at all is the Show section's "Icon".
                    Label(stringResource(R.string.w_icons))
                    Chips(listOf(IconStyle.COLOR to R.string.w_icons_color, IconStyle.MONO to R.string.w_icons_mono)
                        .map { it.first to stringResource(it.second) }, if (o.icons == IconStyle.MONO) IconStyle.MONO else IconStyle.COLOR) { set(o.copy(icons = it)) }
                }
                if (on(WidgetControl.TEXT_SIZE)) {
                    // (0.32) Only the sizes this widget can show: under facts.textMin its text would go under 11 dp, over
                    // facts.textMax it has no room to grow.
                    val lo = facts.textMin / 100f; val hi = facts.textMax / 100f
                    val shownScale = o.textScaleFactor.coerceIn(lo, hi)
                    Label(stringResource(R.string.widget_opt_text) + "  " + "${(shownScale * 100 + 0.5f).toInt()} %")
                    GoldSlider(shownScale, lo..hi, steps = ((facts.textMax - facts.textMin) / 5 - 1).coerceAtLeast(0)) {
                        set(o.copy(textScale = ((it * 100 / 5 + 0.5f).toInt() * 5).coerceIn(facts.textMin, facts.textMax)))
                    }
                }
                if (on(WidgetControl.ALIGN)) {
                    Label(stringResource(R.string.w_align))
                    Chips(listOf(WidgetAlign.START to R.string.w_align_start, WidgetAlign.CENTER to R.string.w_align_center).map { it.first to stringResource(it.second) }, o.align) { set(o.copy(align = it)) }
                }
            }
        }

        // ---- Content ----
        val content = listOf(WidgetControl.MAIN, WidgetControl.COUNT_STYLE, WidgetControl.PLACE, WidgetControl.PRAYERS, WidgetControl.ORDER,
            WidgetControl.PAST, WidgetControl.HIGHLIGHT, WidgetControl.AFTER)
        if (prayers && content.any { on(it) }) SettingsSection(stringResource(R.string.w_section_content)) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice(offer(WidgetControl.MAIN), R.string.w_main, listOf(MainNumber.COUNTDOWN to R.string.w_main_count, MainNumber.ADHAN to R.string.w_main_adhan), o.main) { set(o.copy(main = it)) }
                Choice(offer(WidgetControl.COUNT_STYLE), R.string.w_count_style, listOf(CountStyle.TIMER to R.string.w_count_timer, CountStyle.WORDS to R.string.w_count_words), o.countStyle) { set(o.copy(countStyle = it)) }
                Choice(offer(WidgetControl.PLACE), R.string.widget_opt_place, listOf(PlaceMode.FULL to R.string.w_place_full, PlaceMode.AREA to R.string.w_place_area, PlaceMode.OFF to R.string.w_off),
                    o.placeShown) { set(o.copy(place = it != PlaceMode.OFF, placeMode = it)) }
                // (0.32) "Shuruq where there is room" drew the same as "With Shuruq" in every layout since 0.27 (each is
                // composed at its own size, where there is room): two choices.
                Choice(offer(WidgetControl.PRAYERS), R.string.w_prayers, listOf(ShuruqChoice.SHOW to R.string.w_prayers_all, ShuruqChoice.HIDE to R.string.w_prayers_five),
                    if (o.shuruqShown == ShuruqChoice.HIDE) ShuruqChoice.HIDE else ShuruqChoice.SHOW) { set(o.copy(shuruq = it != ShuruqChoice.HIDE, shuruqChoice = it)) }
                Choice(offer(WidgetControl.ORDER), R.string.w_order, listOf(RowOrder.LANGUAGE to R.string.w_order_lang, RowOrder.FAJR_LEFT to R.string.w_order_ltr), o.rowOrder) { set(o.copy(rowOrder = it)) }
                Choice(offer(WidgetControl.PAST), R.string.w_past, listOf(PastStyle.DIM to R.string.w_past_dim, PastStyle.NORMAL to R.string.w_past_normal, PastStyle.HIDE to R.string.w_past_hide), o.past) { set(o.copy(past = it)) }
                Choice(offer(WidgetControl.HIGHLIGHT), R.string.w_highlight, listOf(HighlightStyle.FILLED to R.string.w_hl_filled, HighlightStyle.OUTLINE to R.string.w_hl_outline, HighlightStyle.COLOR to R.string.w_hl_color), o.highlight) { set(o.copy(highlight = it)) }
                Choice(offer(WidgetControl.AFTER), R.string.w_after, listOf(AfterAdhan.SINCE to R.string.w_after_since, AfterAdhan.NEXT to R.string.w_after_next), o.after, note = R.string.w032_after_note) { set(o.copy(after = it)) }
            }
        }
        // ---- Show: (0.32) only the switches that change this widget; one waiting for another says which ----
        val rows = listOf(
            Sw(WidgetControl.SHOW_ICON, Icons.Rounded.Image, R.string.w_show_icon, WidgetOffers.iconsShown(o)) { o.copy(showIcon = it, icons = if (it && o.icons == IconStyle.OFF) IconStyle.COLOR else o.icons) },
            Sw(WidgetControl.SHOW_NAME, Icons.Rounded.TextFields, R.string.w_show_name, o.showName) { o.copy(showName = it) },
            Sw(WidgetControl.SHOW_TIME, Icons.Rounded.Schedule, R.string.w_show_time, o.showTime) { o.copy(showTime = it) },
            Sw(WidgetControl.COUNTDOWN, Icons.Rounded.Timer, R.string.widget_opt_countdown, o.countdown) { o.copy(countdown = it) },
            Sw(WidgetControl.SECONDS, Icons.Rounded.AccessTime, R.string.widget_opt_seconds, o.seconds) { o.copy(seconds = it) },
            Sw(WidgetControl.BAR, Icons.Rounded.LinearScale, R.string.w_show_bar, o.showBar) { o.copy(showBar = it) },
            Sw(WidgetControl.HIJRI, Icons.Rounded.CalendarMonth, R.string.widget_opt_hijri, o.hijri) { o.copy(hijri = it) },
            Sw(WidgetControl.GREGORIAN, Icons.Rounded.Event, R.string.w_show_greg, o.gregorian) { o.copy(gregorian = it) },
            Sw(WidgetControl.LATER, Icons.Rounded.FormatListBulleted, R.string.w_show_later, o.showLater) { o.copy(showLater = it) },
            Sw(WidgetControl.JUMUAH, Icons.Rounded.LightMode, R.string.widget_opt_jumuah, o.jumuah, note = R.string.w032_jumuah_note) { o.copy(jumuah = it) },
            Sw(WidgetControl.AMPM, Icons.Rounded.Schedule, R.string.w_ampm, o.ampm) { o.copy(ampm = it) },
        ).filter { on(it.c) }
        if (prayers && rows.isNotEmpty()) SettingsSection(stringResource(R.string.widget_section_show)) {
            Column {
                rows.forEachIndexed { i, r ->
                    if (i > 0) SettingsDivider()
                    val f = offer(r.c)
                    val why = (f as? Offer.Needs)?.let { stringResource(it.why) } ?: r.note?.let { stringResource(it) }
                    OptionSwitch(r.icon, stringResource(r.title), why, r.on, enabled = f.works) { v -> set(r.apply(v)) }
                }
                // The dates asked for, where the widget is made too small for both.
                if (drawn?.datesCut == true && (o.hijri || o.gregorian)) Warning(stringResource(R.string.w032_dates_cut))
            }
        }
        if (prayers && own) SectionFooter(stringResource(R.string.w032_hidden_note))
        // ---- As in the app, or this widget's own ----
        SettingsSection(stringResource(R.string.w_language)) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Chips(listOf(LanguageChoice.APP to R.string.w_as_app, LanguageChoice.ENGLISH to R.string.w_lang_en, LanguageChoice.ARABIC to R.string.w_lang_ar).map { it.first to stringResource(it.second) }, o.language) { set(o.copy(language = it)) }
                Label(stringResource(R.string.w_digits))
                Chips(listOf(DigitChoice.APP to R.string.w_as_app, DigitChoice.WESTERN to R.string.w_digits_western, DigitChoice.ARABIC_INDIC to R.string.w_digits_indic).map { it.first to stringResource(it.second) }, o.digits) { set(o.copy(digits = it)) }
                if (prayers) {
                    Label(stringResource(R.string.w_time_format))
                    val nf = com.noor.app.ui.components.rememberAppFormatter()
                    Chips(listOf(TimeChoice.APP to stringResource(R.string.w_as_app), TimeChoice.H12 to stringResource(R.string.w_12h, nf.number(12)), TimeChoice.H24 to stringResource(R.string.w_24h, nf.number(24))), o.timeFormat) { set(o.copy(timeFormat = it)) }
                }
            }
        }
        SettingsSection(stringResource(R.string.widget_opt_tap)) {
            Box(Modifier.padding(vertical = 10.dp)) {
                Chips(listOf(WidgetTap.HOME to stringResource(R.string.widget_tap_home), WidgetTap.QIBLA to stringResource(R.string.widget_tap_qibla),
                    WidgetTap.ADHAN to stringResource(R.string.widget_tap_adhan)), o.tap) { set(o.copy(tap = it)) }
            }
        }
        // (A placed widget keeps a layout: back to the one for its size.)
        NoorButton(stringResource(R.string.w_reset), { set(kind.defaults.let { d -> if (own) d.copy(layout = WidgetRender.autoLayout(kind, sizeDp.first, sizeDp.second)) else d }) },
            Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
        if (onAdd != null) NoorButton(stringResource(R.string.w_widgets_add), onAdd, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
        if (onApplyAll != null) {
            NoorButton(stringResource(R.string.w_apply_all), { onApplyAll(o); applied = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal)
            if (applied) SectionFooter(stringResource(R.string.w_applied))
        }
        NoorButton(stringResource(R.string.widget_done), onDone, Modifier.fillMaxWidth(), kind = ButtonKind.Filled)
    }
}

@Composable
private fun Warning(text: String) {
    val c = NoorTheme.colors
    Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x33FFB14A)).padding(12.dp))
}

/** (0.32) Why a choice waits for another, under its label. */
@Composable
private fun Reason(text: String) {
    Text(text, style = com.noor.app.ui.settings.FootnoteStyle, color = NoorTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
}

/** (0.32) One row of the Show section. */
private class Sw(val c: WidgetControl, val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: Int, val on: Boolean, val note: Int? = null, val apply: (Boolean) -> WidgetOptions)

/** (0.32) A choice of the Content section, as [offer] says: shown, shown waiting for another (and why), or not at all. */
@Composable
private fun <T> Choice(offer: Offer, label: Int, options: List<Pair<T, Int>>, selected: T, note: Int? = null, onSelect: (T) -> Unit) {
    if (!offer.shown) return
    Label(stringResource(label))
    if (offer is Offer.Needs) Reason(stringResource(offer.why)) else if (note != null) Reason(stringResource(note))
    Chips(options.map { it.first to stringResource(it.second) }, selected, enabled = offer.works, onSelect = onSelect)
}

/**
 * (0.32) A switch of the Show section: as the settings' own ([com.noor.app.ui.settings.SettingsSwitch]), and, while it
 * waits for another choice ([enabled] false), faint and still, with [why] under its title.
 */
@Composable
private fun OptionSwitch(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, why: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    if (enabled) { com.noor.app.ui.settings.SettingsSwitch(icon, title, why, checked, onChange = onChange); return }
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).alpha(0.45f).semantics { disabled() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        com.noor.app.ui.settings.IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
            if (why != null) Text(why, style = com.noor.app.ui.settings.FootnoteStyle, color = c.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        com.noor.app.ui.settings.NoorSwitch(checked, null)
    }
}

/**
 * (0.32) The facts of a widget before it is first drawn (a moment after the page opens): its layout as it will be, its
 * language's direction as the page's, 12 hours, every text size; corrected as soon as the widget is drawn.
 */
internal fun provisionalFacts(kind: WidgetKind, o: WidgetOptions, size: Pair<Int, Int>, rtlPage: Boolean) = WidgetFacts(
    layout = o.layout.takeIf { it in kind.layouts } ?: WidgetRender.autoLayout(kind, size.first, size.second),
    rtl = when (o.language) { LanguageChoice.ARABIC -> true; LanguageChoice.ENGLISH -> false; LanguageChoice.APP -> rtlPage },
    h12 = o.timeFormat != TimeChoice.H24, appElapsed = true, wheel = android.os.Build.VERSION.SDK_INT >= 31, minOpacity = 20,
    textMin = 80, textMax = 130, datesCut = false, markAccent = true, backAccent = true, accentShown = true)

@Composable
private fun GoldSlider(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, steps = steps,
        colors = SliderDefaults.colors(thumbColor = NoorTheme.colors.gold, activeTrackColor = NoorTheme.colors.gold),
        modifier = Modifier.padding(horizontal = 16.dp))
}

/** A single choice as chips that wrap onto a second line inside their card (never cut at its edge). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, onSelect: (T) -> Unit) {
    val c = NoorTheme.colors
    // (0.32) Waiting for another choice: faint, and nothing to tap.
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (enabled) Modifier else Modifier.alpha(0.45f)),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), maxLines = 1,
                color = if (on) c.onGold else c.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) c.gold else c.glassRaised)
                    .selectable(on, enabled = enabled, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = com.noor.app.ui.components.withTick { onSelect(value) })
                    .heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}

/** Twelve colours to choose from, and one's own (hue, saturation, brightness). */
internal val SWATCHES = listOf(0xFF2F7FD8, 0xFF1C4E8C, 0xFF0B1430, 0xFF3A4F9A, 0xFF6A4C9C, 0xFF8A6AA0, 0xFFE0896A, 0xFFB5523B,
    0xFF2E7D5B, 0xFF14524A, 0xFF1C1C1E, 0xFFF2F2F7).map { it.toInt() }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ColorChoice(value: Int, onChange: (Int) -> Unit) {
    val c = NoorTheme.colors
    var custom by remember { mutableStateOf(value !in SWATCHES) }
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SWATCHES.forEach { sw ->
            val on = sw == value && !custom
            Box(Modifier.size(40.dp).clip(CircleShape).then(if (on) Modifier.border(2.dp, c.textPrimary, CircleShape) else Modifier)
                .selectable(on, onClick = com.noor.app.ui.components.withTick { custom = false; onChange(sw) })
                .semantics { contentDescription = "#%06X".format(sw and 0xFFFFFF) }
                .padding(if (on) 5.dp else 2.dp).clip(CircleShape).background(Color(sw)))
        }
        Text(stringResource(R.string.w_custom), style = MaterialTheme.typography.labelLarge, color = if (custom) c.onGold else c.textSecondary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (custom) c.gold else c.glassRaised)
                .selectable(custom, onClick = com.noor.app.ui.components.withTick { custom = true }).heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 10.dp))
    }
    if (custom) Hsv(value, onChange)
}

/** A colour by hue, saturation and brightness, with its swatch. */
@Composable
private fun Hsv(value: Int, onChange: (Int) -> Unit) {
    val hsv = remember(value) { FloatArray(3).also { android.graphics.Color.colorToHSV(value, it) } }
    fun emit(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) = onChange(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(value)))
            Spacer(Modifier.width(10.dp))
            Text("#%06X".format(value and 0xFFFFFF), style = MaterialTheme.typography.bodyMedium, color = NoorTheme.colors.textSecondary)
        }
        Label(stringResource(R.string.w_hue)); GoldSlider(hsv[0], 0f..360f) { emit(h = it) }
        Label(stringResource(R.string.w_saturation)); GoldSlider(hsv[1], 0f..1f) { emit(s = it) }
        Label(stringResource(R.string.w_brightness)); GoldSlider(hsv[2], 0f..1f) { emit(v = it) }
    }
}

/** The accent colours as round swatches, the chosen one ringed; each is named for TalkBack. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Swatches(accents: List<WidgetAccent>, selected: WidgetAccent, enabled: Boolean = true, onSelect: (WidgetAccent) -> Unit) {
    val c = NoorTheme.colors
    val context = LocalContext.current
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (enabled) Modifier else Modifier.alpha(0.45f)),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        accents.forEach { a ->
            val on = a == selected
            val name = stringResource(accentName(a))
            val fill = when (a) {
                WidgetAccent.YOU -> Brush.sweepGradient(listOf(Color(WidgetPalette.accentOn(a, false, context)), Color(0xFF7FA7E0), Color(0xFFE0A0B8), Color(WidgetPalette.accentOn(a, false, context))))
                WidgetAccent.CUSTOM -> Brush.sweepGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFFD36B), Color(0xFF6BFFB0), Color(0xFF6BB0FF), Color(0xFFD06BFF), Color(0xFFFF6B6B)))
                WidgetAccent.GOLD -> androidx.compose.ui.graphics.SolidColor(Color(0xFFFFD36B))
                else -> androidx.compose.ui.graphics.SolidColor(Color(WidgetPalette.accentOn(a, false, null)))
            }
            Box(Modifier.size(44.dp).clip(CircleShape)
                .then(if (on) Modifier.border(2.dp, c.textPrimary, CircleShape) else Modifier)
                .selectable(on, enabled = enabled, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = com.noor.app.ui.components.withTick { onSelect(a) })
                .semantics { contentDescription = name }
                .padding(if (on) 6.dp else 3.dp).clip(CircleShape).background(fill))
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = NoorTheme.colors.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
}

/**
 * The widget itself, as the home screen shows it (0.27: live, its seconds turning), at [sizeDp] made smaller to fit
 * the page, on a home screen's backdrop so glass and no background can be judged. Its views are the home screen's own
 * ([Widgets.preview]), rebuilt off the main thread a moment after each change and at each new minute, and applied here
 * as a home screen applies them. [onLooks] hears whether a colour of one's own gave way to a legible one.
 */
@Composable
internal fun WidgetPreview(kind: WidgetKind, o: WidgetOptions, sizeDp: Pair<Int, Int>, preview: (suspend (Context, WidgetOptions, Pair<Int, Int>) -> RemoteViews?)?,
                           onLooks: (WidgetLooks?, WidgetFacts?) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    var views by remember { mutableStateOf<RemoteViews?>(null) }
    // Each new minute the widget is built again (its countdown's minutes, the bar and the sky follow the clock).
    var minute by remember { mutableIntStateOf(0) }
    if (com.noor.app.ui.components.LocalAmbientMotion.current) LaunchedEffect(Unit) {
        while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L + 40L); minute++ }
    }
    LaunchedEffect(o, sizeDp, minute) {
        delay(60)
        var looks: WidgetLooks? = null
        var facts: WidgetFacts? = null
        val built = withContext(Dispatchers.Default) {
            try {
                // (Built by the page's own route whatever the preview, to know what it is drawn in.)
                val own = Widgets.previewBuilt(context, kind, o, sizeDp.first, sizeDp.second) { looks = it.design.looks; facts = it.design.facts }
                preview?.invoke(context, o, sizeDp) ?: own
            }
            catch (e: Exception) { android.util.Log.w("MinhadWidget", "preview", e); null }
        }
        onLooks(looks, facts)
        if (built != null) views = built
    }
    val wall = Brush.linearGradient(listOf(Color(0xFF2B3550), Color(0xFF6B5A6E), Color(0xFFB08670)))
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(wall).padding(vertical = 26.dp), contentAlignment = Alignment.Center) {
        val room = maxWidth - 32.dp
        val scale = minOf(1.2f, room.value / sizeDp.first, 420f / sizeDp.second)
        Box(Modifier.width(room).height((sizeDp.second * scale).dp), contentAlignment = Alignment.Center) {
            // In the launcher's corner (the widget draws none of its own: it is clipped to the system's).
            views?.let { v -> LiveWidget(v, sizeDp, scale, Modifier.size((sizeDp.first * scale).dp, (sizeDp.second * scale).dp).clip(RoundedCornerShape((24 * scale).dp))) }
        }
    }
}

/**
 * [views] applied as a home screen applies them, laid out at the widget's own size ([sizeDp]) and shown at [scale]: the
 * real views, so the seconds wheel turns as it does on the home screen.
 */
@Composable
private fun LiveWidget(views: RemoteViews, sizeDp: Pair<Int, Int>, scale: Float, modifier: Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        // Left to right whatever the page's direction: the widget (at its full size, scaled about its top left) must start
        // at the host's left edge, as on a home screen (an Arabic widget mirrors its own content).
        factory = { ctx -> FrameLayout(ctx).apply { clipChildren = true; layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR } },
        modifier = modifier,
        update = { host ->
            val d = host.resources.displayMetrics.density
            val w = (sizeDp.first * d).toInt(); val h = (sizeDp.second * d).toInt()
            val v = runCatching { views.apply(plain(host.context), host) }.onFailure { android.util.Log.w("MinhadWidget", "preview apply", it) }.getOrNull()
            host.removeAllViews()
            if (v != null) {
                host.addView(v, FrameLayout.LayoutParams(w, h))
                v.pivotX = 0f; v.pivotY = 0f; v.scaleX = scale; v.scaleY = scale
            }
        },
    )
}

/**
 * The context to apply a widget's views in, here in the app (0.27): the application's, whose inflater makes the
 * platform's own views. A page's own context would not do: an AppCompatActivity's inflater makes AppCompat's
 * ImageView, whose setImageBitmap RemoteViews refuses ("can't use method with RemoteViews"), so 0.24 to 0.26 showed no
 * preview on the phone and Settings → Widgets a generic sign for each widget (WidgetPreviewDrawTest).
 */
internal fun plain(context: Context): Context = context.applicationContext

/** [views] applied (as a home screen would: [plain]), laid out at [sizeDp] and drawn into a picture. */
internal fun draw(context: Context, views: RemoteViews, sizeDp: Pair<Int, Int>): android.graphics.Bitmap {
    val app = plain(context)
    val d = app.resources.displayMetrics.density
    val w = (sizeDp.first * d).toInt(); val h = (sizeDp.second * d).toInt()
    val frame = FrameLayout(app)
    frame.addView(views.apply(app, frame), FrameLayout.LayoutParams(w, h))
    frame.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
    frame.layout(0, 0, w, h)
    return android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { frame.draw(android.graphics.Canvas(it)) }
}

private fun accentName(a: WidgetAccent) = when (a) {
    WidgetAccent.GOLD -> R.string.widget_ac_gold; WidgetAccent.TEAL -> R.string.widget_ac_teal; WidgetAccent.ROSE -> R.string.widget_ac_rose
    WidgetAccent.BLUE -> R.string.widget_ac_blue; WidgetAccent.WHITE -> R.string.widget_ac_white; WidgetAccent.YOU -> R.string.widget_ac_you
    WidgetAccent.CUSTOM -> R.string.w_custom
}
