package com.noor.prayer.face

/**
 * The designs the studio starts from, and the theme presets. Three follow the pushed faces (Horizon, Dial, Minimal);
 * the others show what the studio adds: the day as a dial, the whole timetable, Kufi lettering, the Sun's arc.
 *
 * 0.32 (the owner: "only 5 presets ... One will have a sports watch, with the heart rate and the footsteps"): the gallery
 * holds five ([all]); the presets it no longer offers stay here ([retired]) so that a design made from one keeps its
 * name and its Reset. Sport uses heart rate and steps, format level 2 ([FaceDesign.level]): a watch app of 0.31 or
 * earlier drops those two places and draws the rest (`FaceDesignTest`); the phone says that watch needs updating.
 */
object FaceTemplates {
    enum class Palette(val id: String, val accent: Int, val text: Int, val soft: Int, val bg1: Int, val bg2: Int) {
        GOLD("gold", 0xFFE3C27E.toInt(), 0xFFF7F2E7.toInt(), 0xFFB7C0D2.toInt(), 0xFF0D1626.toInt(), 0xFF000000.toInt()),
        EMERALD("emerald", 0xFF5FCB9C.toInt(), 0xFFF1F7F3.toInt(), 0xFFA9C7B9.toInt(), 0xFF0B2219.toInt(), 0xFF000000.toInt()),
        TURQUOISE("turquoise", 0xFF58C6D2.toInt(), 0xFFEFF8FA.toInt(), 0xFFA7C3CB.toInt(), 0xFF09212A.toInt(), 0xFF000000.toInt()),
        ROSE("rose", 0xFFE99CAB.toInt(), 0xFFFBF1F3.toInt(), 0xFFCBB0B8.toInt(), 0xFF2A1219.toInt(), 0xFF000000.toInt()),
        SILVER("silver", 0xFFC9D1DB.toInt(), 0xFFFFFFFF.toInt(), 0xFF9AA4B2.toInt(), 0xFF1A1E25.toInt(), 0xFF000000.toInt()),
        SAND("sand", 0xFFF0B46A.toInt(), 0xFFFFF4E4.toInt(), 0xFFD1B796.toInt(), 0xFF3A2410.toInt(), 0xFF0E0904.toInt()),
        DUSK("dusk", 0xFFB9A3F0.toInt(), 0xFFF4F0FF.toInt(), 0xFFAFA8C9.toInt(), 0xFF1D1638.toInt(), 0xFF05030C.toInt()),
        // 0.32: a sports watch's high-contrast lime, an ember orange, the open sea's blue, and plain white on black.
        VOLT("volt", 0xFFD4FF3A.toInt(), 0xFFFFFFFF.toInt(), 0xFFAEB6C2.toInt(), 0xFF141A08.toInt(), 0xFF000000.toInt()),
        EMBER("ember", 0xFFFF8A3D.toInt(), 0xFFFFF6EE.toInt(), 0xFFCDB5A4.toInt(), 0xFF2B1409.toInt(), 0xFF070302.toInt()),
        OCEAN("ocean", 0xFF7FB4FF.toInt(), 0xFFF1F6FF.toInt(), 0xFFA9B9D2.toInt(), 0xFF0B1B36.toInt(), 0xFF02050D.toInt()),
        MONO("mono", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF8F97A4.toInt(), 0xFF17191D.toInt(), 0xFF000000.toInt()),
        // 0.35 (the owner: "adding more options"): a deep red, a quiet green-grey, polished copper and warm ivory. Colours
        // travel as numbers, so any watch app draws them.
        RUBY("ruby", 0xFFFF5C72.toInt(), 0xFFFFF1F3.toInt(), 0xFFD4AFB6.toInt(), 0xFF2E0A13.toInt(), 0xFF070203.toInt()),
        SAGE("sage", 0xFFA9C79B.toInt(), 0xFFF2F6EE.toInt(), 0xFFAEB9A6.toInt(), 0xFF16231A.toInt(), 0xFF030604.toInt()),
        COPPER("copper", 0xFFE39461.toInt(), 0xFFFFF3EA.toInt(), 0xFFCBAF9D.toInt(), 0xFF2D170C.toInt(), 0xFF060302.toInt()),
        IVORY("ivory", 0xFFF2E4C2.toInt(), 0xFFFFFDF7.toInt(), 0xFFBDB4A3.toInt(), 0xFF201D18.toInt(), 0xFF000000.toInt()),
        ;

        fun apply(t: FaceTheme): FaceTheme = t.copy(accent = accent, text = text, soft = soft, bg1 = bg1, bg2 = bg2)

        companion object {
            fun of(t: FaceTheme): Palette? = entries.firstOrNull { it.accent == t.accent && it.text == t.text && it.soft == t.soft }
        }
    }

    /** Colours offered for one element, besides the theme's three (ARGB). */
    val swatches: List<Int> = listOf(
        0xFFFFFFFF, 0xFFE3C27E, 0xFFF0B46A, 0xFFFF8A65, 0xFFE99CAB, 0xFFB9A3F0, 0xFF7FA7FF, 0xFF58C6D2, 0xFF5FCB9C, 0xFFB5D96B,
    ).map { it.toInt() }

    private fun p(e: Element, size: ElementSize = ElementSize.M, color: ColorRole = e.defaultColor) = Placement(e, size, color)

    val HORIZON = FaceDesign(
        id = "tpl_horizon",
        slots = mapOf(
            Slot.UPPER to p(Element.DATE, ElementSize.S), Slot.TOP to p(Element.HIJRI),
            Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.NEXT_PRAYER), Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S),
        ),
        edge = Edge.PRAYER_RING, theme = FaceTheme(background = Background.DUNES),
    )

    val DIAL = FaceDesign(
        id = "tpl_dial",
        slots = mapOf(
            Slot.TOP to p(Element.HIJRI, ElementSize.S), Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S),
            Slot.LEFT to p(Element.QIBLA), Slot.RIGHT to p(Element.BATTERY),
        ),
        hands = Hands.CLASSIC, marks = Marks.MINUTES, edge = Edge.PRAYER_RING, seconds = true,
        theme = FaceTheme(background = Background.GRADIENT), ambient = Ambient.MINIMAL,
    )

    /**
     * (0.32: the clean modern digital face of the five, with a voice of its own: the hours over the minutes, very large
     * and light, the minutes in gold; the date above and the next prayer below, small; no ring.)
     */
    val MINIMAL = FaceDesign(
        id = "tpl_minimal",
        slots = mapOf(
            Slot.UPPER to p(Element.DATE, ElementSize.S, ColorRole.SOFT), Slot.CENTER to p(Element.TIME, ElementSize.XL),
            Slot.LOWER to p(Element.NEXT_PRAYER, ElementSize.S),
        ),
        theme = FaceTheme(font = FaceFont.LIGHT), ambient = Ambient.TIME_ONLY,
    )

    val DAY = FaceDesign(
        id = "tpl_day",
        slots = mapOf(
            Slot.TOP to p(Element.NEXT_PRAYER), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.COUNTDOWN, ElementSize.S, ColorRole.ACCENT), Slot.LOWER to p(Element.HIJRI, ElementSize.S, ColorRole.SOFT),
        ),
        edge = Edge.DAY_DIAL, theme = FaceTemplates.Palette.TURQUOISE.apply(FaceTheme(background = Background.GRADIENT)),
    )

    /** (0.32: without the Hijri date at the foot, so the six rows are larger: read at arm's length.) */
    val TIMETABLE = FaceDesign(
        id = "tpl_timetable",
        slots = mapOf(Slot.UPPER to p(Element.TIME), Slot.CENTER to p(Element.PRAYER_TIMES, ElementSize.L)),
        edge = Edge.PRAYER_RING, theme = FaceTemplates.Palette.EMERALD.apply(FaceTheme(font = FaceFont.REGULAR)), ambient = Ambient.CUSTOM,
        ambientSlots = setOf(Slot.UPPER, Slot.CENTER),
    )

    val KUFI = FaceDesign(
        id = "tpl_kufi",
        slots = mapOf(
            Slot.TOP to p(Element.WEEKDAY, ElementSize.S), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.HIJRI), Slot.LOWER to p(Element.LABEL, ElementSize.S),
        ),
        marks = Marks.DOTS, theme = FaceTemplates.Palette.SAND.apply(FaceTheme(font = FaceFont.KUFI, background = Background.GRADIENT)),
        language = FaceLanguage.AR, digits = FaceDigits.ARABIC,
    )

    val SUN = FaceDesign(
        id = "tpl_sun",
        slots = mapOf(
            Slot.UPPER to p(Element.SUN_ARC), Slot.CENTER to p(Element.TIME), Slot.LEFT to p(Element.PRAYER_GAUGE), Slot.RIGHT to p(Element.BATTERY),
            Slot.BOTTOM to p(Element.DATE, ElementSize.S), Slot.LOWER to p(Element.QIBLA, ElementSize.S),
        ),
        theme = FaceTemplates.Palette.DUSK.apply(FaceTheme(font = FaceFont.MEDIUM, background = Background.GRADIENT)), seconds = true,
    )

    // ---- 0.32: the five ----

    /**
     * Sport: read at a glance while moving. The wearer's heart rate at the top and today's steps at the foot (Samsung
     * Health's, through the face's complications; "--" until there is a number), the next prayer, the time large and heavy with
     * seconds, the countdown large in a high-contrast lime, the prayer ring; on black.
     */
    val SPORT = FaceDesign(
        id = "tpl_sport",
        slots = mapOf(
            // (0.32 review: a sports watch's order: heart rate and steps large, just over and under the time; the heart in
            // a sports watch's red, the steps' sign in the face's lime; the next prayer and its countdown at the edges.)
            Slot.UPPER to p(Element.NEXT_PRAYER, ElementSize.S),
            Slot.TOP to Placement(Element.HEART_RATE, ElementSize.L, ColorRole.CUSTOM, custom = 0xFFFF5A6A.toInt()),
            Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.STEPS, ElementSize.L, ColorRole.ACCENT),
            Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S, ColorRole.ACCENT),
        ),
        edge = Edge.PRAYER_RING, seconds = true,
        theme = Palette.VOLT.apply(FaceTheme(font = FaceFont.MEDIUM)), ambient = Ambient.MINIMAL,
    )

    /** Classic: a dress watch: numerals and classic hands in gold on deep night blue, the Hijri date and the next prayer. */
    val CLASSIC = FaceDesign(
        id = "tpl_classic",
        slots = mapOf(Slot.TOP to p(Element.HIJRI, ElementSize.S), Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S)),
        hands = Hands.CLASSIC, marks = Marks.NUMERALS,
        theme = Palette.GOLD.apply(FaceTheme(font = FaceFont.REGULAR, background = Background.GRADIENT)), ambient = Ambient.MINIMAL,
    )

    // ---- 0.35: four more ----

    /**
     * Night: the Moon tonight as it is seen from the place, with the Hijri day, over a starry sky; the time light and
     * large, the next prayer and its countdown under it.
     */
    val NIGHT = FaceDesign(
        id = "tpl_night",
        slots = mapOf(
            Slot.TOP to p(Element.MOON), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.NEXT_PRAYER), Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S, ColorRole.SOFT),
        ),
        theme = Palette.OCEAN.apply(FaceTheme(background = Background.STARS, font = FaceFont.LIGHT)), ambient = Ambient.MINIMAL,
    )

    /**
     * Mosaic: an analogue face over a faint lattice of eight-pointed stars, 12, 3, 6 and 9 as numerals, the Moon at the
     * left with the Hijri day, the Hijri date above and the next prayer below; emerald.
     */
    val MOSAIC = FaceDesign(
        id = "tpl_mosaic",
        slots = mapOf(Slot.TOP to p(Element.HIJRI, ElementSize.S), Slot.LEFT to p(Element.MOON), Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S)),
        hands = Hands.CLASSIC, marks = Marks.QUARTERS,
        theme = Palette.EMERALD.apply(FaceTheme(background = Background.PATTERN, font = FaceFont.REGULAR)), ambient = Ambient.MINIMAL,
    )

    /** Daylight: the Sun's path over the time, the whole day's prayers round the edge with the Sun's place now; copper. */
    val DAYLIGHT = FaceDesign(
        id = "tpl_daylight",
        slots = mapOf(
            Slot.UPPER to p(Element.SUN_ARC), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.NEXT_PRAYER), Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S, ColorRole.ACCENT),
        ),
        edge = Edge.DAY_DIAL,
        theme = Palette.COPPER.apply(FaceTheme(background = Background.GRADIENT, font = FaceFont.REGULAR)), ambient = Ambient.MINIMAL,
    )

    /**
     * Pilot: bold hands and bars, readable at a glance; the prayer gauge and the battery as two small dials, the Hijri
     * date above and the next prayer below; ember on black, seconds.
     */
    val PILOT = FaceDesign(
        id = "tpl_pilot",
        slots = mapOf(
            Slot.TOP to p(Element.HIJRI, ElementSize.S, ColorRole.SOFT), Slot.LEFT to p(Element.PRAYER_GAUGE), Slot.RIGHT to p(Element.BATTERY),
            Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S),
        ),
        hands = Hands.BOLD, marks = Marks.BARS, seconds = true,
        theme = Palette.EMBER.apply(FaceTheme(font = FaceFont.MEDIUM)), ambient = Ambient.MINIMAL,
    )

    /**
     * The presets of the gallery, in its order. 0.32 (the owner: "only 5 presets ... each one will be very good"): one of
     * each kind: Minhad's signature (Horizon, over the night dunes), a clean modern digital face (Minimal), an elegant
     * analogue (Classic), Sport (heart rate and steps), and the prayer face with the whole day's times (Timetable).
     * 0.35 (the owner: "the presets. A lot of things can be improved"): four more after them, each showing what the
     * Studio added: Night (the Moon, the stars), Mosaic (the geometric pattern, quarter numerals), Daylight (the Sun's
     * path and the whole day round the edge) and Pilot (bars, bold hands, two small dials). Each is a start: every
     * place, colour, font, the dial and always-on can be changed in the editor.
     */
    val all: List<FaceDesign> = listOf(HORIZON, MINIMAL, CLASSIC, SPORT, TIMETABLE, NIGHT, MOSAIC, DAYLIGHT, PILOT)

    /** 0.32's five, which 0.34's exported faces and their golden test are made from. */
    val FIVE: List<FaceDesign> = listOf(HORIZON, MINIMAL, CLASSIC, SPORT, TIMETABLE)

    /**
     * Presets of 0.18 to 0.31 that the gallery no longer offers (Dial, Day dial, Kufi, Sun). A design started from one
     * of them, saved, or on a watch is a whole design in itself and draws exactly as before; it keeps its name, and
     * Reset still finds where it started. Nothing is changed for the user.
     */
    val retired: List<FaceDesign> = listOf(DIAL, DAY, KUFI, SUN)

    /** The design a watch shows before the phone has sent one. */
    val DEFAULT: FaceDesign = HORIZON

    fun byId(id: String): FaceDesign? = all.firstOrNull { it.id == id } ?: retired.firstOrNull { it.id == id }
}
