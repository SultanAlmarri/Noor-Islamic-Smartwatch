package com.noor.app.widget

import com.noor.prayer.sky.SkyPalette

/**
 * A widget's colours as drawn (0.24): the text's and the accent's, from the options, kept legible. A colour of one's
 * own that would not read on the widget's background (white text under 4.5:1 on a pale colour, an accent under 3:1)
 * is not used: the widget falls back to the colour chosen for the background, and the settings page says so
 * ([textFallback], [accentFallback]).
 *
 * (0.33) Until 0.32 each text was judged against the background alone, at three places of it, and a quieter text was
 * given the least strength that read there. Texts came out under the floor (4.5:1; 3:1 over the sky) where the
 * background was not what had been looked at (the middle of a gradient of one's own, which can be darker than both its
 * ends; the foot of the wallpaper's colours; the wallpaper's colours taken for see-through; a see-through background as
 * it is really laid over what is behind it), or where something stands between the background and the text (the marked
 * prayer's capsule under the text's own colour; the ring's name, which stands on the background and not on a capsule;
 * the Sun's glow on the sky's arc; an outline that a large text reaches).
 *
 * Now the colours are chosen as before ([choose]: 0.32's rule, to the letter) and then each is held against the widget
 * as it is really drawn ([real], [onto]): a colour that reads there stays exactly as it was; one that does not is
 * chosen again for the real ground. So a widget whose texts read keeps every pixel.
 */
internal class WidgetLooks(
    /** The text is dark (the background light). */
    val light: Boolean,
    val ink: Int,
    /** The accent: the next prayer's sign and capsule, the bar, the ring. */
    val accent: Int,
    /** The accent as text straight on the background (the "colour only" highlight): the accent where it reads, else the ink. */
    val accentOnBack: Int,
    /** The background is a colour or a picture under the text (the quieter text then less quiet). */
    val vivid: Boolean,
    val textFallback: Boolean,
    val accentFallback: Boolean,
    /** The quieter text's strengths (of the ink): secondary, tertiary, past; each the design's, or more where it must read. */
    val secK: Float = 0.72f,
    val terK: Float = 0.55f,
    val pastK: Float = 0.5f,
    /** The background's opacity as drawn (0..100): the one chosen, or more where its text needs it. */
    val opacity: Int = 100,
    /** The next prayer's capsule: white at 18 % (on light #F2F2F7), or black at 18 % where white text needs it. */
    val capsule: Int = 0x2EFFFFFF,
    /** The marked prayer's words on its capsule: the accent where it reads there, else the text's colour there ([inkOnCapsule]). */
    val markOnCapsule: Int = 0xFFFFFFFF.toInt(),
    /**
     * (0.33) The text's colour on the marked prayer's capsule: the ink, or, where the ink does not read on the capsule
     * (a dark green of one's own reads on white and not on the capsule's grey), white or the dark ink.
     */
    val inkOnCapsule: Int = ink,
    /**
     * (0.33) The capsule's accent as words that stand on the background itself (the ring's name): [markOnCapsule] where
     * it reads there too, else the ink.
     */
    val markOnBack: Int = markOnCapsule,
    /** (0.33) The background as it is really drawn (opaque colours, over a middling wallpaper where it is see-through), or null when unknown (no background). */
    private val real: List<Int>? = null,
    /** (0.33) The floor a text must read at on it; what is allowed for rounding where it is judged; and the contrast a text chosen anew is given. */
    private val floor: Double = 4.5,
    private val slack: Double = 0.01,
    private val goal: Double = 4.55,
) {
    private fun at(k: Float) = (ink and 0x00FFFFFF) or ((255 * k).toInt() shl 24)

    /**
     * (0.33) Whether [c] reads where something stands between the background and it ([veil]: a colour and its alpha: the
     * Sun's glow on the sky's arc, an outline the text reaches).
     */
    fun readsUnder(c: Int, veil: Int): Boolean = real?.all { b -> over(veil, b).let { contrast(over(c, it), it) >= floor + slack } } ?: true

    /** (0.33) Whether the ink itself reads with [veil] between the background and it. */
    fun inkReadsUnder(veil: Int): Boolean = readsUnder(ink, veil)

    /**
     * (0.33) The strength (of the ink) of a quieter text with [veil] between the background and it: [base] where it
     * still reads there, else the least strength that does; the ink's own (1) where nothing less does.
     */
    fun strengthUnder(base: Float, veil: Int): Float {
        val under = real?.map { over(veil, it) } ?: return base
        if (under.all { contrast(over(at(base), it), it) >= floor + slack }) return base
        var a = base
        while (a < 1f && under.any { contrast(over(at(a), it), it) < goal }) a += 0.02f
        return a.coerceAtMost(1f)
    }

    /**
     * (0.33) These colours held against [on], the widget as it is really drawn: each stays as it is where it reads there
     * (at [floor], and [slack] for rounding); one that does not is chosen for it: the whole of them again ([redo]) where
     * the ink itself does not read, else the one text made as strong as it needs, an accent given up for the ink. The
     * ink and the quieter texts are also held, at the floor itself, against [upOn]: a see-through background as the
     * tests' renderer lays it, a level brighter at times ([real]'s `up`).
     */
    private fun onto(on: List<Int>, upOn: List<Int>, floor: Double, slack: Double, goal: Double, redo: (() -> WidgetLooks)?): WidgetLooks {
        fun reads(c: Int, grounds: List<Int>, least: Double) = grounds.all { g -> contrast(over(c, g), g) >= least }
        fun readsAll(c: Int, least: Double) = reads(c, on, least) && reads(c, upOn, floor)
        if (redo != null && !readsAll(ink, floor + slack)) return redo()
        fun strength(k: Float): Float {
            if (k >= 1f || readsAll(at(k), floor + slack)) return k
            var a = k
            while (a < 1f && !readsAll(at(a), goal)) a += 0.02f
            return a.coerceAtMost(1f)
        }
        // The capsule: its own grey on a light widget (looked at as it is); a veil of white or black elsewhere, laid
        // over the background with the rounding that brings (judged with 0.32's own margin for it).
        val cap = on.map { over(capsule, it) }
        val capSlack = if ((capsule ushr 24) == 255) slack else maxOf(slack, 0.05)
        val inkCap = if (reads(ink, cap, floor + capSlack)) ink else if (worst(WHITE, cap) >= worst(INK, cap)) WHITE else INK
        val markCap = if (markOnCapsule != ink && reads(markOnCapsule, cap, floor + capSlack)) markOnCapsule else inkCap
        val markBack = if (reads(markCap, on, floor + slack)) markCap else ink
        val accBack = if (accentOnBack == ink || reads(accentOnBack, on, floor + slack)) accentOnBack else ink
        return WidgetLooks(light, ink, accent, accBack, vivid, textFallback, accentFallback, strength(secK), strength(terK), strength(pastK), opacity,
            capsule, markCap, inkCap, markBack, on, floor, slack, goal)
    }

    companion object {
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val INK = 0xFF1C1C1E.toInt()
        /** What is under a see-through widget, for judging it: a middling wallpaper (the gallery's). */
        const val WALLPAPER = 0xFF7A6A72.toInt()

        fun contrast(a: Int, b: Int) = SkyPalette.contrast(a or 0xFF000000.toInt(), b or 0xFF000000.toInt())

        private fun over(c: Int, under: Int): Int {
            val a = (c ushr 24) / 255f
            fun ch(s: Int) = (((c shr s) and 255) * a + ((under shr s) and 255) * (1 - a)).toInt()
            return 0xFF000000.toInt() or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /**
         * [c] (with its alpha) over [under] as a picture is drawn over another: its colour stored times its alpha,
         * rounded; then what is under it times the rest, rounded ([up] false: a phone's graphics, and Skia's software
         * on ARM), or as Skia's software does it elsewhere ((v + 255) / 256, a level more at times: an emulator, the
         * tests' renderer).
         */
        private fun laid(c: Int, under: Int, up: Boolean = false): Int {
            val a = c ushr 24
            fun ch(s: Int): Int {
                val p = (((c shr s) and 255) * a + 127) / 255; val v = ((under shr s) and 255) * (255 - a)
                return (p + if (up) (v + 255) / 256 else (v + 127) / 255).coerceIn(0, 255)
            }
            return 0xFF000000.toInt() or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /**
         * The colours the widget's text stands on (as opaque colours over a middling wallpaper), or null when unknown: as
         * they were looked at until 0.32 (the sky's and a gradient's two ends and a middle, the wallpaper's colours as if
         * the opacity applied to them), which [choose] goes by.
         */
        fun backs(r: WidgetCtx, opacity: Int = r.o.opacity): List<Int>? {
            val o = r.o
            val a = (opacity.coerceIn(0, 100) * 255 + 50) / 100
            fun alpha(c: Int) = (c and 0x00FFFFFF) or (a shl 24)
            val raw = when (r.pal.background) {
                WidgetBackground.CLEAR -> return null
                WidgetBackground.SKY -> WidgetBack.skyLook(WidgetBack.elevationFor(r)).let { l -> listOf(l.zenith, l.mid, l.horizon).map { WidgetBack.clampColor(it) } }
                // (Darkened where the picture is: [needsDarkening], which since 0.33 looks along the whole gradient.)
                WidgetBackground.SOLID, WidgetBackground.GRADIENT -> endsAndMiddle(o).let { cs -> if (needsDarkening(o)) cs.map { WidgetBack.clampColor(it) } else cs }
                WidgetBackground.DARK -> listOf(0xFF1C1C1E.toInt())
                WidgetBackground.LIGHT -> listOf(WHITE)
                // (With the soft light along its top, 8 % white.)
                WidgetBackground.GLASS -> return glass(::alpha)
                WidgetBackground.YOU -> listOf(if (r.pal.fill != 0) r.pal.fill else 0xFF232327.toInt())
                WidgetBackground.AUTO -> listOf(if (r.pal.light) WHITE else 0xFF1C1C1E.toInt())
            }
            return raw.map { over(alpha(it or 0xFF000000.toInt()), WALLPAPER) }
        }

        private fun glass(alpha: (Int) -> Int) = listOf(0xFF2A2D36.toInt(), 0xFF15171D.toInt()).map { over(0x14FFFFFF, over(alpha(it), WALLPAPER)) } + over(alpha(0xFF15171D.toInt()), WALLPAPER)

        /**
         * (0.33) The widget's background as it is really drawn, at [opacity]: what [backs] has, and: the sky of the
         * morning (rosier than the evening's); a gradient of one's own at seven places between its ends; the wallpaper's
         * colours solid, as they always are, with their foot a little darker; a see-through background as it is laid
         * over what is behind it (each channel rounded, where [over] cuts it short); with [up], also as the tests'
         * renderer lays it, a level brighter at times ([laid]): the text's colour and the quieter texts are judged there
         * at the floor itself, without the margin (with it, a thousand see-through widgets whose texts read changed for
         * nothing).
         */
        private fun real(r: WidgetCtx, opacity: Int, up: Boolean = false): List<Int>? {
            val o = r.o
            val solid = r.pal.background == WidgetBackground.YOU
            val a = if (solid) 255 else (opacity.coerceIn(0, 100) * 255 + 50) / 100
            fun alpha(c: Int) = (c and 0x00FFFFFF) or (a shl 24)
            val raw = when (r.pal.background) {
                WidgetBackground.CLEAR -> return null
                WidgetBackground.SKY -> (listOf(WidgetBack.skyLook(WidgetBack.elevationFor(r))) + listOfNotNull(WidgetBack.skyLook(WidgetBack.elevationFor(r), true).takeIf { WidgetBack.morning(r) }))
                    .flatMap { l -> listOf(l.zenith, l.mid, l.horizon).map { WidgetBack.clampColor(it) } }
                WidgetBackground.SOLID, WidgetBackground.GRADIENT -> customColors(o).let { cs -> if (needsDarkening(o)) cs.map { WidgetBack.clampColor(it) } else cs }
                WidgetBackground.DARK -> listOf(0xFF1C1C1E.toInt())
                WidgetBackground.LIGHT -> listOf(WHITE)
                WidgetBackground.GLASS -> return glass(::alpha)
                WidgetBackground.YOU -> (if (r.pal.fill != 0) r.pal.fill else 0xFF232327.toInt()).let { fill -> listOf(fill, WidgetBack.youFoot(fill, r.pal.light)) }
                WidgetBackground.AUTO -> listOf(if (r.pal.light) WHITE else 0xFF1C1C1E.toInt())
            }
            return raw.flatMap { c -> alpha(c or 0xFF000000.toInt()).let { listOfNotNull(over(it, WALLPAPER), laid(it, WALLPAPER), if (up) laid(it, WALLPAPER, up = true) else null) } }.distinct()
        }

        private fun worst(fg: Int, backs: List<Int>) = backs.minOf { contrast(fg, it) }

        /** A colour (or gradient) of one's own as it was looked at until 0.32: the colour; a gradient's two ends and a middle between them. */
        private fun endsAndMiddle(o: WidgetOptions): List<Int> = if (o.background == WidgetBackground.SOLID) listOf(o.color1 or 0xFF000000.toInt())
            else listOf(o.color1, o.color2, SkyPalette.mix(o.color1, o.color2, 0.5f)).map { it or 0xFF000000.toInt() }

        /**
         * A colour (or gradient) of one's own, as its colours. (0.33) A gradient also as it is drawn between its ends
         * ([between]): its middle can be darker than both (green to magenta passes through grey), where dark text chosen
         * for the two ends did not read.
         */
        fun customColors(o: WidgetOptions): List<Int> = if (o.background == WidgetBackground.SOLID) endsAndMiddle(o)
            else (endsAndMiddle(o) + between(o.color1, o.color2).map { it or 0xFF000000.toInt() }).distinct()

        /** A gradient from [a] to [b] as Android draws it (each channel straight from one to the other), at seven places between. */
        private fun between(a: Int, b: Int): List<Int> = (1..7).map { i ->
            fun ch(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * i / 8f + 0.5f).toInt().coerceIn(0, 255)
            0xFF000000.toInt() or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /**
         * Whether a colour of one's own is a middle tone on which neither white nor the ink reads at 4.5:1 (a mid blue
         * gives 4.1:1 and 4.2:1): it is then darkened just enough for white text, its hue kept, as the sky is.
         */
        fun needsDarkening(o: WidgetOptions): Boolean {
            fun best(colors: List<Int>) = maxOf(worst(WHITE, colors), worst(INK, colors))
            val all = best(customColors(o))
            // (0.33) Also a gradient on which the text would read only just (under 4.56:1), and that at a place between
            // its ends: a gradient is drawn dithered, a level more or less at each pixel, and the text there came out
            // under the floor. (A colour, or a gradient at its ends: as 0.32 judged them.)
            return all < 4.5 || (all < 4.56 && all < best(endsAndMiddle(o)))
        }

        fun of(r: WidgetCtx): WidgetLooks {
            // As 0.32 chose them; then held against the widget as it is really drawn.
            val was = choose(r, r.o.opacity.coerceIn(0, 100), null, 0.0)
            val on = real(r, was.opacity) ?: return was
            val upOn = real(r, was.opacity, up = true) ?: on
            val floor = if (r.pal.background == WidgetBackground.SKY) 3.0 else 4.5
            val (slack, goal) = margins(r, was.opacity, floor)
            return was.onto(on, upOn, floor, slack, goal) { again(r, was.opacity, floor) }
        }

        /**
         * What is allowed for rounding where a colour is judged on the widget as drawn, and the contrast a colour chosen
         * anew is given. A see-through background is laid over what is behind it ([laid]: looked at as it is laid), a
         * little more is allowed there. Kept small: 0.32 gives a quieter text the least strength that reads (4.55:1),
         * and a wide margin here would change every such text that reads.
         */
        private fun margins(r: WidgetCtx, opacity: Int, floor: Double): Pair<Double, Double> {
            val through = opacity < 100 && r.pal.background != WidgetBackground.YOU
            return (if (through) 0.02 else 0.01) to floor + (if (through) 0.08 else 0.05)
        }

        /**
         * (0.33) The colours where the text 0.32 chose does not read on the widget as it is really drawn: chosen for the
         * real ground ([choose] with it given). A see-through background on which neither white nor the ink then reads
         * (a gradient of one's own whose middle, laid over what is behind it, is darker than the three places 0.32
         * looked at) is made more solid still, 5 % at a time, as 0.32 does for the places it looks at.
         */
        private fun again(r: WidgetCtx, from: Int, floor: Double): WidgetLooks {
            var opacity = from
            while (true) {
                val on = real(r, opacity) ?: return choose(r, opacity, null, 0.0)
                val upOn = real(r, opacity, up = true) ?: on
                val (slack, goal) = margins(r, opacity, floor)
                val looks = choose(r, opacity, upOn, goal)
                if (opacity >= 100 || r.pal.background == WidgetBackground.YOU || upOn.all { g -> contrast(looks.ink, g) >= floor + slack }) return looks.onto(on, upOn, floor, slack, goal, null)
                opacity = minOf(100, opacity + 5)
            }
        }

        /**
         * The colours by 0.32's rule, from [backs] ([given] null); or (0.33, where those did not read on the widget as
         * it is really drawn) by the same rule from [given], each text read at [goal].
         */
        private fun choose(r: WidgetCtx, chosenOpacity: Int, given: List<Int>?, goal: Double): WidgetLooks {
            val o = r.o
            // A see-through background is made as much more solid as its text needs to read over a middling
            // wallpaper (4.5:1), in steps of 5 %.
            var opacity = chosenOpacity
            var backs = backs(r, opacity)
            // (With the real ground [given], the opacity is the caller's: [again].)
            while (given == null && backs != null && opacity < 100 && r.pal.background != WidgetBackground.CLEAR) {
                val best = maxOf(worst(WHITE, backs), worst(INK, backs), if (r.pal.light) worst(INK, backs) else worst(r.pal.text, backs))
                if (best >= 4.6) break
                opacity = minOf(100, opacity + 5); backs = backs(r, opacity)
            }
            if (given != null) backs = given
            // The text chosen for the background: white or the ink, whichever reads better (on a colour of one's own),
            // or the palette's (the sky, dark, light, the wallpaper's colours).
            val auto = when {
                backs != null && (r.pal.background == WidgetBackground.SOLID || r.pal.background == WidgetBackground.GRADIENT || opacity < 100) ->
                    if (worst(WHITE, backs) >= worst(INK, backs)) WHITE else INK
                r.pal.light -> if (r.pal.background == WidgetBackground.YOU) r.pal.text else INK
                else -> r.pal.text
            }
            val chosen = when (o.textColor) {
                TextColor.AUTO -> auto
                TextColor.WHITE -> WHITE
                TextColor.BLACK -> INK
                TextColor.CUSTOM -> o.textCustom or 0xFF000000.toInt()
            }
            // Over no background the wallpaper is unknown: only white or the ink chosen for it.
            val readable = if (backs == null) chosen == auto || chosen == WHITE else worst(chosen, backs) >= 4.5
            val ink = if (readable) chosen else auto
            val light = SkyPalette.contrast(ink, INK) < SkyPalette.contrast(ink, WHITE)
            val defaultAccent = if (!light && o.accent == WidgetAccent.GOLD) 0xFFFFD36B.toInt()
                else WidgetPalette.accentOn(if (o.accent == WidgetAccent.CUSTOM) WidgetAccent.GOLD else o.accent, light, r.ctx).let { if (!light && o.accent == WidgetAccent.CUSTOM) 0xFFFFD36B.toInt() else it }
            val custom = o.accentCustom or 0xFF000000.toInt()
            val customReads = o.accent == WidgetAccent.CUSTOM && (backs == null || worst(custom, backs) >= 3.0)
            val accent = if (o.accent == WidgetAccent.CUSTOM && customReads) custom else defaultAccent
            // Words in the accent straight on the background (a date's days to come, a highlight in colour only).
            // (The least a quieter text or an accent is read at: over the sky 3:1, elsewhere 4.5:1, and a margin.)
            val target = if (given != null) goal else if (r.pal.background == WidgetBackground.SKY) 3.05 else 4.55
            val accentOnBack = if (backs != null && worst(accent, backs) >= target) accent else ink
            val vivid = r.pal.background !in setOf(WidgetBackground.DARK, WidgetBackground.LIGHT, WidgetBackground.AUTO) || o.opacity < 90 ||
                (backs != null && worst(ink, backs) < 7.0)
            // The quieter text: the design's strength (72 %, 52 %, 50 %; on light 72 %, 62 %, 60 %), raised where it would
            // read under 4.5:1 on its background (3:1 over the sky, which varies): the least strength that reads.
            fun least(base: Float): Float {
                if (backs == null) return maxOf(base, 0.8f)
                var a = base
                while (a < 1f && backs.any { contrast(over((ink and 0x00FFFFFF) or ((255 * a).toInt() shl 24), it), it) < target }) a += 0.02f
                return a.coerceAtMost(1f)
            }
            val past = if (o.past == PastStyle.NORMAL) 1f else least(if (light) 0.6f else 0.5f)
            // The capsule under the next prayer, and its words: as the design (white 18 %, gold), or, where the text
            // would not read on it, black 18 % and the ink.
            val capsule = when {
                light -> 0xFFF2F2F7.toInt()
                backs != null && worst(ink, backs.map { over(0x2EFFFFFF, it) }) < target -> 0x2E000000
                else -> 0x2EFFFFFF
            }
            val onCapsule = backs?.map { over(capsule, it) }
            val markOnCapsule = if (onCapsule != null && worst(accent, onCapsule) >= target) accent else ink
            return WidgetLooks(light, ink, accent, accentOnBack, vivid, textFallback = !readable, accentFallback = o.accent == WidgetAccent.CUSTOM && !customReads,
                secK = least(0.72f), terK = least(if (light) 0.62f else 0.52f), pastK = past, opacity = opacity,
                capsule = capsule, markOnCapsule = markOnCapsule)
        }
    }
}
