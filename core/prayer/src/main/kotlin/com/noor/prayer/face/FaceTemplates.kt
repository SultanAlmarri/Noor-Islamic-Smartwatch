package com.noor.prayer.face

/**
 * The designs the studio starts from, and the theme presets. Three follow the pushed faces (Horizon, Dial, Minimal);
 * the others show what the studio adds: the day as a dial, the whole timetable, Kufi lettering, the Sun's arc.
 *
 * 0.32 (the owner: "Add a sport watch preset as well, and many more designs"): eleven more, Sport first. Every preset
 * is made only of what the format of 0.18 (version 1) already has (elements, hands, marks, edges, backgrounds, fonts
 * and always-on looks) with its own colours (any colour travels): so a watch with an older Minhad draws each of them
 * exactly as this one does, and nothing about the format changed. `FaceDesignTest.presetsSpeakTheFirstFormat` holds
 * that; a later preset that needs something new must be gated on the watch's version (`WatchReport`), not sent blind.
 * No heart rate or steps: the renderer has no such data (the watch app reads no body sensors and holds no permission
 * for them), so the Sport face is sporty in its layout and contrast, with the prayer data.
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

    val MINIMAL = FaceDesign(
        id = "tpl_minimal",
        slots = mapOf(Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S)),
        edge = Edge.PRAYER_RING, theme = FaceTheme(font = FaceFont.LIGHT), ambient = Ambient.TIME_ONLY,
    )

    val DAY = FaceDesign(
        id = "tpl_day",
        slots = mapOf(
            Slot.TOP to p(Element.NEXT_PRAYER), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.COUNTDOWN, ElementSize.S, ColorRole.ACCENT), Slot.LOWER to p(Element.HIJRI, ElementSize.S, ColorRole.SOFT),
        ),
        edge = Edge.DAY_DIAL, theme = FaceTemplates.Palette.TURQUOISE.apply(FaceTheme(background = Background.GRADIENT)),
    )

    val TIMETABLE = FaceDesign(
        id = "tpl_timetable",
        slots = mapOf(Slot.UPPER to p(Element.TIME), Slot.CENTER to p(Element.PRAYER_TIMES, ElementSize.L), Slot.LOWER to p(Element.HIJRI, ElementSize.S)),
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

    // ---- 0.32 ----

    /**
     * Sport: as a sports watch is read at a glance while moving: the time large and heavy, the countdown to the next
     * prayer large in a high-contrast lime, the next prayer and its time above, the ring filling towards it, seconds,
     * on black. (Heart rate and steps: not shown; see the object's note.)
     */
    val SPORT = FaceDesign(
        id = "tpl_sport",
        slots = mapOf(
            Slot.UPPER to p(Element.DATE, ElementSize.S, ColorRole.SOFT), Slot.TOP to p(Element.NEXT_PRAYER),
            Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.COUNTDOWN, ElementSize.L, ColorRole.ACCENT),
            Slot.LOWER to p(Element.BATTERY, ElementSize.S),
        ),
        edge = Edge.PRAYER_RING, seconds = true,
        theme = Palette.VOLT.apply(FaceTheme(font = FaceFont.MEDIUM)), ambient = Ambient.MINIMAL,
    )

    /** Chrono: a sports dial, bold hands over minute marks, the prayer gauge and the battery as two sub-dials. */
    val CHRONO = FaceDesign(
        id = "tpl_chrono",
        slots = mapOf(
            Slot.TOP to p(Element.DATE, ElementSize.S), Slot.LEFT to p(Element.PRAYER_GAUGE), Slot.RIGHT to p(Element.BATTERY),
            Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S),
        ),
        hands = Hands.BOLD, marks = Marks.MINUTES, edge = Edge.PRAYER_RING, seconds = true,
        theme = Palette.EMBER.apply(FaceTheme(font = FaceFont.MEDIUM)), ambient = Ambient.MINIMAL,
    )

    /** Countdown: the time to the next prayer is the face; the clock small above it. */
    val COUNTDOWN = FaceDesign(
        id = "tpl_countdown",
        slots = mapOf(
            Slot.UPPER to p(Element.TIME, ElementSize.M, ColorRole.TEXT), Slot.TOP to p(Element.NEXT_PRAYER),
            Slot.CENTER to p(Element.COUNTDOWN, ElementSize.L, ColorRole.TEXT), Slot.BOTTOM to p(Element.HIJRI, ElementSize.S, ColorRole.SOFT),
        ),
        edge = Edge.PRAYER_RING,
        theme = Palette.EMERALD.apply(FaceTheme(font = FaceFont.REGULAR, background = Background.GRADIENT)), ambient = Ambient.MINIMAL,
    )

    /** Classic: a dress watch, numerals and classic hands, the Hijri and Gregorian dates. */
    val CLASSIC = FaceDesign(
        id = "tpl_classic",
        slots = mapOf(Slot.TOP to p(Element.HIJRI, ElementSize.S), Slot.BOTTOM to p(Element.DATE, ElementSize.S)),
        hands = Hands.CLASSIC, marks = Marks.NUMERALS,
        theme = Palette.SILVER.apply(FaceTheme(font = FaceFont.REGULAR, background = Background.SOLID)), ambient = Ambient.MINIMAL,
    )

    /** Traveller: the next prayer, the time, the Qibla's bearing, and the whole day round the edge. */
    val TRAVELLER = FaceDesign(
        id = "tpl_traveller",
        slots = mapOf(
            Slot.UPPER to p(Element.DATE, ElementSize.S), Slot.TOP to p(Element.NEXT_PRAYER), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.QIBLA, ElementSize.S),
        ),
        edge = Edge.DAY_DIAL,
        theme = Palette.OCEAN.apply(FaceTheme(background = Background.GRADIENT)), ambient = Ambient.MINIMAL,
    )

    /** Crescent: the Hijri date first, in the dusk's violet. */
    val CRESCENT = FaceDesign(
        id = "tpl_crescent",
        slots = mapOf(
            Slot.UPPER to p(Element.WEEKDAY, ElementSize.S, ColorRole.SOFT), Slot.TOP to p(Element.HIJRI, ElementSize.L),
            Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.NEXT_PRAYER, ElementSize.S),
        ),
        marks = Marks.DOTS,
        theme = Palette.DUSK.apply(FaceTheme(font = FaceFont.REGULAR, background = Background.GRADIENT)),
    )

    /** Mono: white on black, heavy figures; the most legible in sunlight. */
    val MONO = FaceDesign(
        id = "tpl_mono",
        slots = mapOf(
            Slot.TOP to p(Element.DATE, ElementSize.S), Slot.CENTER to p(Element.TIME, ElementSize.L),
            Slot.BOTTOM to p(Element.NEXT_PRAYER), Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S, ColorRole.SOFT),
        ),
        edge = Edge.PRAYER_RING,
        theme = Palette.MONO.apply(FaceTheme(font = FaceFont.MEDIUM)), ambient = Ambient.TIME_ONLY,
    )

    /** Pilot: slim hands over minute marks, the prayer gauge and the Qibla at either side. */
    val PILOT = FaceDesign(
        id = "tpl_pilot",
        slots = mapOf(
            Slot.TOP to p(Element.HIJRI, ElementSize.S), Slot.LEFT to p(Element.PRAYER_GAUGE), Slot.RIGHT to p(Element.QIBLA),
            Slot.BOTTOM to p(Element.DATE, ElementSize.S),
        ),
        hands = Hands.SLIM, marks = Marks.MINUTES, seconds = true,
        theme = Palette.SAND.apply(FaceTheme(font = FaceFont.REGULAR)), ambient = Ambient.MINIMAL,
    )

    /** Desert: hands over the night dunes, the next prayer under twelve. */
    val DESERT = FaceDesign(
        id = "tpl_desert",
        slots = mapOf(Slot.UPPER to p(Element.HIJRI, ElementSize.S), Slot.TOP to p(Element.NEXT_PRAYER, ElementSize.S)),
        hands = Hands.SLIM, marks = Marks.DOTS,
        theme = FaceTheme(font = FaceFont.REGULAR, background = Background.DUNES), ambient = Ambient.MINIMAL,
    )

    /** Daylight: the Sun's arc over the time, the next prayer and its countdown under it. */
    val DAYLIGHT = FaceDesign(
        id = "tpl_daylight",
        slots = mapOf(
            Slot.UPPER to p(Element.SUN_ARC), Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.NEXT_PRAYER),
            Slot.LOWER to p(Element.COUNTDOWN, ElementSize.S, ColorRole.SOFT),
        ),
        theme = Palette.GOLD.apply(FaceTheme(background = Background.GRADIENT)), ambient = Ambient.MINIMAL,
    )

    /** Bloom: soft rose, the time and the next three prayers side by side. */
    val BLOOM = FaceDesign(
        id = "tpl_bloom",
        slots = mapOf(
            Slot.UPPER to p(Element.DATE, ElementSize.S), Slot.CENTER to p(Element.TIME, ElementSize.L), Slot.BOTTOM to p(Element.PRAYER_TIMES),
        ),
        edge = Edge.PRAYER_RING,
        theme = Palette.ROSE.apply(FaceTheme(font = FaceFont.REGULAR, background = Background.SOLID)), ambient = Ambient.MINIMAL,
    )

    /** Every preset, in the gallery's order: the everyday faces first, Sport among them, then the rest by kind. */
    val all: List<FaceDesign> = listOf(
        HORIZON, SPORT, MINIMAL, DIAL, CHRONO, COUNTDOWN, CLASSIC, TRAVELLER, MONO, CRESCENT, PILOT, DESERT, DAY, DAYLIGHT, TIMETABLE, BLOOM, SUN, KUFI,
    )

    /** The design a watch shows before the phone has sent one. */
    val DEFAULT: FaceDesign = HORIZON

    fun byId(id: String): FaceDesign? = all.firstOrNull { it.id == id }
}
