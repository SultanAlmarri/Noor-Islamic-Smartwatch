package com.noor.app.widget

import com.noor.app.R

/** An option a widget's settings page can show (0.23). */
enum class WidgetOption { BACKGROUND, ACCENT, TEXT_SIZE, COUNTDOWN, SECONDS, SHURUQ, PLACE, HIJRI, TAP }

/**
 * The kinds of Minhad widget (0.23). Each has its receiver ([provider], whose class name a placed widget is bound to:
 * never rename one), its name, its defaults (for a widget placed before 0.23, its 0.22 look), the options its settings
 * page shows, the size its preview is drawn at, and its builder in [WidgetRender].
 *
 * Adding a kind: a receiver class (below, `: WidgetProvider()`), an entry here with its [layouts], their compositions in
 * [WidgetRender.design], its `res/xml/widget_*_info.xml` (minimum sizes: `WidgetScaleTest`) and its `<receiver>` in
 * the manifest.
 */
enum class WidgetKind(
    val provider: Class<out WidgetProvider>,
    val nameRes: Int,
    val defaults: WidgetOptions,
    val options: List<WidgetOption>,
    /** (0.27) Its usual layout's base size in dp (that of [layouts]' first): the size of a widget not yet sized. */
    val previewDp: Pair<Int, Int>,
    /** Whether it shows the prayers; the Date and (0.35) Qibla widgets do not (the Qibla needs a place all the same). */
    val prayers: Boolean = true,
) {
    NEXT(NextPrayerWidget::class.java, R.string.widget_next_name, WidgetOptions(background = WidgetBackground.SKY),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.COUNTDOWN, WidgetOption.SECONDS,
            WidgetOption.PLACE, WidgetOption.TAP), 176 to 84),
    TODAY(TodayWidget::class.java, R.string.widget_today_name, WidgetOptions(background = WidgetBackground.SKY),
        WidgetOption.entries.toList(), 360 to 176),
    SKY(SkyWidget::class.java, R.string.widget_sky_name, WidgetOptions(background = WidgetBackground.SKY),
        listOf(WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.COUNTDOWN, WidgetOption.SECONDS, WidgetOption.PLACE,
            WidgetOption.HIJRI, WidgetOption.TAP), 360 to 176),
    RING(RingWidget::class.java, R.string.widget_ring_name, WidgetOptions(background = WidgetBackground.SKY),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.COUNTDOWN, WidgetOption.SECONDS,
            WidgetOption.TAP), 176 to 176),
    STRIP(StripWidget::class.java, R.string.widget_strip_name, WidgetOptions(background = WidgetBackground.DARK, opacity = 100, shuruq = false),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.COUNTDOWN, WidgetOption.SECONDS,
            WidgetOption.SHURUQ, WidgetOption.TAP), 360 to 84),
    DATE(DateWidget::class.java, R.string.widget_date_name, WidgetOptions(background = WidgetBackground.SKY),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.TAP), 176 to 84, prayers = false),
    /** (0.35) The Qibla: a dial with its bearing from true North and the distance to the Kaaba; a tap opens the compass. */
    QIBLA(QiblaWidget::class.java, R.string.widget_qibla_name, WidgetOptions(background = WidgetBackground.SKY, tap = WidgetTap.QIBLA),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE, WidgetOption.TAP), 176 to 176, prayers = false),
    /** (0.36 glance) The weather at the prayer place: now, high and low, the next prayer's forecast ([WeatherWidgets]). Offered once Real weather is on. */
    WEATHER(WeatherWidget::class.java, R.string.widget_weather_name, WidgetOptions(background = WidgetBackground.SKY),
        listOf(WidgetOption.BACKGROUND, WidgetOption.ACCENT, WidgetOption.TEXT_SIZE), 176 to 176, prayers = false);

    /**
     * (0.27) The arrangements this kind can take ([WidgetLayout]), the first its usual one. Whichever a widget has, it
     * keeps at every size: made larger or smaller, wider or taller, it is the same widget scaled.
     */
    val layouts: List<WidgetLayout> get() = when (this) {
        NEXT -> listOf(WidgetLayout.COMPACT, WidgetLayout.SQUARE, WidgetLayout.BANNER, WidgetLayout.WIDE, WidgetLayout.TALL)
        TODAY -> listOf(WidgetLayout.COLUMNS, WidgetLayout.COMPACT, WidgetLayout.LIST, WidgetLayout.ROW, WidgetLayout.FULL)
        SKY -> listOf(WidgetLayout.ARC, WidgetLayout.COMPACT, WidgetLayout.SQUARE, WidgetLayout.BANNER)
        RING -> listOf(WidgetLayout.RING)
        STRIP -> listOf(WidgetLayout.ROW, WidgetLayout.LIST)
        DATE -> listOf(WidgetLayout.COMPACT, WidgetLayout.SQUARE, WidgetLayout.BANNER)
        QIBLA -> listOf(WidgetLayout.DIAL, WidgetLayout.BANNER)
        WEATHER -> listOf(WidgetLayout.SQUARE, WidgetLayout.WIDE, WidgetLayout.BANNER, WidgetLayout.COMPACT) // (0.36 glance)
    }

    companion object {
        fun of(provider: Class<*>): WidgetKind? = entries.firstOrNull { it.provider == provider }
        fun ofClassName(name: String?): WidgetKind? = entries.firstOrNull { it.provider.name == name }
    }
}

/**
 * (0.27) A widget's arrangement, drawn at its base size ([baseW]×[baseH] dp, the design's) and scaled to the widget's:
 * as large as fits, centred, the background filling the whole widget. Chosen once and kept (the owner, 28 November
 * 2026: "No matter how I resize it ... it should remain the same"): [AUTO] is resolved from the size the widget was first
 * placed at ([WidgetRender.autoLayout]) and saved with its options, so resizing it never changes what it shows.
 */
enum class WidgetLayout(val baseW: Int, val baseH: Int, val nameRes: Int) {
    AUTO(0, 0, R.string.w027_layout_auto),
    /** Next 2×1: the name and its time on one line, the countdown under it. */
    COMPACT(176, 84, R.string.w027_layout_compact),
    /** Next 2×2: the sign and the name, the Adhan time, the bar, the countdown (the Date: the day large). */
    SQUARE(176, 176, R.string.w027_layout_square),
    /** 4×1: the sign, the name over its time, the countdown at the end (the Date: the day, month and occasion). */
    BANNER(360, 84, R.string.w027_layout_banner),
    /** Next 4×2: the name and time large, the place, the countdown; "Later today". */
    WIDE(360, 176, R.string.w027_layout_wide),
    /** Next 4×4: the name, time, place, countdown, bar and the prayers after it. */
    TALL(360, 372, R.string.w027_layout_tall),
    /** Today 2×2: six rows. */
    LIST(176, 176, R.string.w027_layout_list),
    /** The day's prayers in one row (the strip). */
    ROW(360, 84, R.string.w027_layout_row),
    /** Today 4×2: a header and six columns. */
    COLUMNS(360, 176, R.string.w027_layout_columns),
    /** Today 4×4: the header, the countdown, the bar and six rows with signs. */
    FULL(360, 372, R.string.w027_layout_full),
    /** The countdown ring. */
    RING(176, 176, R.string.w027_layout_ring),
    /** The sky's arc. */
    ARC(360, 176, R.string.w027_layout_arc),
    /** (0.35) The Qibla's dial, its bearing in the middle and the distance under it. */
    DIAL(176, 176, R.string.w035_layout_dial),
}

/** The next prayer: its name and time, and a live countdown (0.9.10). */
class NextPrayerWidget : WidgetProvider()

/** Today's prayers: all six times, the next one marked, the place, the Hijri date and the countdown (0.9.10). */
class TodayWidget : WidgetProvider()

/** The home sky in small: the sky, weather and scenery of the moment, the Sun's path and the next prayer (0.9.10). */
class SkyWidget : WidgetProvider()

/** (0.23) A ring from the last prayer to the next, with the countdown and the next prayer inside it. */
class RingWidget : WidgetProvider()

/** (0.23) The day's prayers in one slim row, the next one marked, with its countdown. */
class StripWidget : WidgetProvider()

/** (0.23) The Hijri date large, the Gregorian date and weekday, and the next Islamic occasion. */
class DateWidget : WidgetProvider()

/** (0.35) The Qibla's direction from true North on a small dial, and the distance to the Kaaba. */
class QiblaWidget : WidgetProvider()
