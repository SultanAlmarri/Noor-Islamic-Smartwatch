package com.noor.app.widget

import com.noor.app.R

/**
 * (0.32) Every choice in a widget's editor ([WidgetSettings]). The owner (29 November 2026, on 0.31): "some of the
 * options don't even work. Like when I turn on Hijri date or Gregorian date, it doesn't show up ... In the Show section,
 * everything should work." Until 0.31 the editor offered every choice to every widget, though each layout draws only
 * some of them (the Hijri and Gregorian dates only in Next prayer's Wide and Tall layouts, and there only when the place
 * left room; the progress bar in three layouts; the place in two). Now each layout draws the dates, and the editor offers
 * a choice only where it changes what the widget draws ([offer]); `WidgetEveryOptionTest` renders every kind, layout and
 * choice with it changed and fails where an offered choice changes nothing, or a choice not offered changes something.
 */
enum class WidgetControl {
    // Look
    BACKGROUND, SKY_LIGHT, COLOR1, COLOR2, OPACITY, TEXT_COLOR, ACCENT, ICON_STYLE, TEXT_SIZE, ALIGN,
    // Content
    MAIN, COUNT_STYLE, PLACE, PRAYERS, PAST, HIGHLIGHT, AFTER,
    // Show
    SHOW_ICON, SHOW_NAME, SHOW_TIME, COUNTDOWN, SECONDS, BAR, HIJRI, GREGORIAN, LATER, AMPM,
    // Language, tap
    LANGUAGE, DIGITS, TIME_FORMAT, TAP,
}

/** Whether a choice is offered (0.32): it works as the widget is; it waits for another choice ([why] says which); or not at all. */
internal sealed class Offer {
    /** Offered, and it changes what the widget draws. */
    object Yes : Offer()
    /** Shown, but not until another choice is made: [why] says which (a short line under it). */
    class Needs(val why: Int) : Offer()
    /** Not offered: the widget has nothing it would change (its layout has no such part). */
    object No : Offer()

    val shown: Boolean get() = this !is No
    val works: Boolean get() = this is Yes
}

/**
 * (0.32) What the editor needs to know of a widget as it was just drawn, beyond its options: its clock, the app's "time since the Adhan", whether the seconds wheel exists here, the lowest opacity and the text
 * sizes it honours, whether its dates all found room, and where its accent can show.
 */
internal data class WidgetFacts(
    val layout: WidgetLayout,
    /** Its times in 12 hours (AM/PM to show or not). */
    val h12: Boolean,
    /** The app shows the time since the Adhan for a while after it (Settings): "Just after the Adhan" has a choice. */
    val appElapsed: Boolean,
    /** The seconds wheel (Android 12 and later). */
    val wheel: Boolean,
    /** The background's opacity is never drawn under this (its text must read): the slider starts here. */
    val minOpacity: Int,
    /** The text's size in percent it honours at this size: under [textMin] it would go under 11 dp, over [textMax] it has no room to grow. */
    val textMin: Int,
    val textMax: Int,
    /** Some date asked for found no room (a widget made much smaller than its layout). */
    val datesCut: Boolean,
    /** Some accent reads on the marked prayer's capsule here, and some straight on the background (else the text's colour is used there). */
    val markAccent: Boolean,
    val backAccent: Boolean,
    /** The accent chosen shows somewhere on this widget. */
    val accentShown: Boolean,
    /** (0.36 glance) The Weather widget writes numbers (temperatures, times): the digits and the clock change it. */
    val weatherNumbers: Boolean = false,
    /** (0.36 glance) The Weather widget writes the next prayer's name (in the accent where it reads). */
    val weatherAccent: Boolean = false,
)

internal object WidgetOffers {
    /** The parts a layout draws. */
    enum class Part { NAME, TIME, BIG, ICON, SUN_SIGNS, BAR, RING, ARC, PLACE, DATES, LATER, LIST, ROWS_WITH_AMPM, COLUMNS, ALIGN, DATE_ACCENT,
        /** (0.35) The day's prayers written small under the sky's arc: which are shown and how the past look, no highlight style. */
        DAY_TIMES }

    fun parts(kind: WidgetKind, layout: WidgetLayout): Set<Part> {
        if (kind == WidgetKind.DATE) return when (layout) {
            WidgetLayout.SQUARE -> setOf(Part.ALIGN, Part.DATE_ACCENT)
            WidgetLayout.BANNER -> setOf(Part.DATE_ACCENT)
            else -> emptySet()
        }
        if (kind == WidgetKind.WEATHER) return emptySet() // (0.36 glance: WeatherWidgets.offer)
        // (0.35) The Qibla's dial draws North and the Kaaba's arc in the accent.
        if (kind == WidgetKind.QIBLA) return setOf(Part.DATE_ACCENT)
        val head = setOf(Part.NAME, Part.TIME, Part.BIG, Part.DATES)
        return when (layout) {
            // (0.35) The bar (until 0.34 on the 2×2, the 4×4 and Full only: the owner, 7 December 2026, "I really like the
            // progress bar ... but I don't really see it anywhere else").
            WidgetLayout.COMPACT, WidgetLayout.AUTO -> head + setOf(Part.BAR, Part.ALIGN)
            WidgetLayout.SQUARE -> head + setOf(Part.ICON, Part.BAR, Part.ALIGN)
            WidgetLayout.BANNER -> head + setOf(Part.ICON, Part.BAR)
            WidgetLayout.WIDE -> head + setOf(Part.ICON, Part.BAR, Part.PLACE, Part.LATER)
            WidgetLayout.TALL -> head + setOf(Part.ICON, Part.BAR, Part.PLACE, Part.LATER, Part.ALIGN)
            WidgetLayout.LIST -> setOf(Part.LIST, Part.ROWS_WITH_AMPM, Part.DATES)
            WidgetLayout.ROW -> setOf(Part.LIST, Part.COLUMNS, Part.DATES, Part.BAR)
            WidgetLayout.COLUMNS -> head + setOf(Part.ICON, Part.BAR, Part.LIST, Part.COLUMNS)
            WidgetLayout.FULL -> head + setOf(Part.ICON, Part.BAR, Part.LIST, Part.ROWS_WITH_AMPM)
            WidgetLayout.RING -> head + Part.RING
            // (0.35) The sky's place line and its row of the day's prayers.
            WidgetLayout.ARC -> head + setOf(Part.SUN_SIGNS, Part.ARC, Part.PLACE, Part.DAY_TIMES)
            WidgetLayout.DIAL -> emptySet()
        }
    }

    /** The signs shown (the Show section's "Icon", and a 0.24 "Icons: Off"). */
    fun iconsShown(o: WidgetOptions) = o.showIcon && o.icons != IconStyle.OFF

    fun offer(kind: WidgetKind, c: WidgetControl, o: WidgetOptions, f: WidgetFacts): Offer {
        // (0.36 glance) The Weather widget's own choices; its look's as every widget's (the Date's, which has no prayers).
        if (kind == WidgetKind.WEATHER) return WeatherWidgets.offer(c, o, f) { offer(WidgetKind.DATE, c, o, f) }
        val p = parts(kind, f.layout)
        fun yes(b: Boolean) = if (b) Offer.Yes else Offer.No
        val prayers = kind.prayers
        return when (c) {
            WidgetControl.BACKGROUND, WidgetControl.TEXT_COLOR, WidgetControl.LANGUAGE, WidgetControl.DIGITS, WidgetControl.TAP -> Offer.Yes
            WidgetControl.SKY_LIGHT -> yes(o.background == WidgetBackground.SKY)
            WidgetControl.COLOR1 -> yes(o.background == WidgetBackground.SOLID || o.background == WidgetBackground.GRADIENT)
            WidgetControl.COLOR2 -> yes(o.background == WidgetBackground.GRADIENT)
            // (0.33: nor for the wallpaper's colours, which are always drawn solid: the slider changed nothing of them.)
            WidgetControl.OPACITY -> yes(o.background != WidgetBackground.CLEAR && o.background != WidgetBackground.YOU && f.minOpacity < 100)
            WidgetControl.TEXT_SIZE -> yes(f.textMin < f.textMax)
            WidgetControl.ALIGN -> yes(Part.ALIGN in p)
            WidgetControl.ACCENT -> {
                val always = (Part.BAR in p && o.showBar) || Part.RING in p || Part.ARC in p
                val signs = Part.ICON in p && iconsShown(o) && o.icons == IconStyle.MONO
                val marks = Part.LIST in p && ((o.highlight == HighlightStyle.FILLED && f.markAccent) || (o.highlight == HighlightStyle.COLOR && f.backAccent))
                val date = Part.DATE_ACCENT in p && f.backAccent
                when {
                    always || signs || marks || date -> Offer.Yes
                    // Signs in one colour would carry it.
                    Part.ICON in p && iconsShown(o) -> Offer.Needs(R.string.w032_needs_mono)
                    else -> Offer.No
                }
            }
            WidgetControl.ICON_STYLE -> when {
                Part.ICON !in p -> Offer.No
                !iconsShown(o) -> Offer.Needs(R.string.w032_needs_icon)
                else -> Offer.Yes
            }
            WidgetControl.MAIN -> yes(prayers && Part.BIG in p)
            WidgetControl.COUNT_STYLE -> when {
                !prayers || Part.BIG !in p -> Offer.No
                !o.countdown -> Offer.Needs(R.string.w032_needs_countdown)
                else -> Offer.Yes
            }
            WidgetControl.PLACE -> yes(prayers && Part.PLACE in p)
            WidgetControl.PRAYERS -> when {
                !prayers -> Offer.No
                Part.LIST in p || Part.DAY_TIMES in p -> Offer.Yes
                Part.LATER in p -> if (o.showLater) Offer.Yes else Offer.Needs(R.string.w032_needs_later)
                else -> Offer.No
            }
            WidgetControl.PAST -> yes(prayers && (Part.LIST in p || Part.DAY_TIMES in p))
            WidgetControl.HIGHLIGHT -> yes(prayers && Part.LIST in p)
            WidgetControl.AFTER -> if (!prayers) Offer.No else if (f.appElapsed) Offer.Yes else Offer.Needs(R.string.w032_needs_elapsed)
            WidgetControl.SHOW_ICON -> yes(prayers && (Part.ICON in p || Part.SUN_SIGNS in p))
            WidgetControl.SHOW_NAME -> yes(prayers && Part.NAME in p)
            WidgetControl.SHOW_TIME -> when {
                !prayers || Part.TIME !in p -> Offer.No
                o.main == MainNumber.ADHAN -> Offer.Needs(R.string.w032_needs_count_main)
                else -> Offer.Yes
            }
            WidgetControl.COUNTDOWN -> yes(prayers && Part.BIG in p)
            WidgetControl.SECONDS -> when {
                !prayers || Part.BIG !in p || !f.wheel -> Offer.No
                !o.countdown -> Offer.Needs(R.string.w032_needs_countdown)
                o.main == MainNumber.ADHAN -> Offer.Needs(R.string.w032_needs_count_main)
                o.countStyle == CountStyle.WORDS -> Offer.Needs(R.string.w032_needs_timer)
                else -> Offer.Yes
            }
            WidgetControl.BAR -> yes(prayers && Part.BAR in p)
            WidgetControl.HIJRI, WidgetControl.GREGORIAN -> yes(prayers && Part.DATES in p)
            WidgetControl.LATER -> yes(prayers && Part.LATER in p)
            WidgetControl.AMPM -> {
                // Where a time is written with its AM/PM: the Adhan's time beside the name or as the large number, the
                // rows of a list, the prayers after it in the tall layout.
                val withTimes = (Part.TIME in p && o.showTime && o.main == MainNumber.COUNTDOWN) || (Part.BIG in p && o.main == MainNumber.ADHAN) ||
                    Part.ROWS_WITH_AMPM in p || (f.layout == WidgetLayout.TALL && o.showLater)
                when {
                    !prayers || !f.h12 -> Offer.No
                    withTimes -> Offer.Yes
                    Part.TIME in p && o.main == MainNumber.COUNTDOWN -> Offer.Needs(R.string.w032_needs_time)
                    else -> Offer.No
                }
            }
            WidgetControl.TIME_FORMAT -> yes(prayers)
        }
    }
}
