package com.noor.app

import android.view.View
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.widget.AfterAdhan
import com.noor.app.widget.Built
import com.noor.app.widget.CountStyle
import com.noor.app.widget.DigitChoice
import com.noor.app.widget.HighlightStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.LanguageChoice
import com.noor.app.widget.MainNumber
import com.noor.app.widget.PastStyle
import com.noor.app.widget.PlaceMode
import com.noor.app.widget.ShuruqChoice
import com.noor.app.widget.SkyLight
import com.noor.app.widget.TextColor
import com.noor.app.widget.TimeChoice
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetAlign
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetInk
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) Every text of every widget reads on what is drawn under it, whatever the options: 4.5:1 over plain backgrounds,
 * 3:1 over the sky or the wallpaper, measured on the pixels (the widget drawn without its text, as `WidgetGalleryTest`
 * measures it: [WidgetChecks.lowContrast]).
 *
 * Until 0.32 only `WidgetGalleryTest` looked, at 60 mixes of options drawn at random from one fixed seed, and that sample
 * happened to hold no failing mix: a different sample (0.33's first helper met one) showed two, "sky 360×176: set 17:40
 * 4.4:1" and "today 176×372: row_name_marked Maghrib 4.5:1". The colours' rule (`WidgetLooks`) judged each text against
 * the background alone, at three samples of it, and not against what stands between the background and the text (the
 * marked prayer's capsule on a light widget, the Sun's glow on the sky's arc) nor against the places it was not sampled
 * at (the middle of a gradient of one's own, the foot of the wallpaper's colours).
 *
 * So here, so that it cannot hide again:
 * - the dimensions that decide a colour, exhaustively, on the layouts that draw each kind of text: every background
 *   (the sky at every light and moment, glass, dark, light, as the phone is by day and by night, the wallpaper's
 *   colours by day and by night, none, a colour and a gradient of one's own from a spread of colours) × opacity × the
 *   text's colour × the accent × the highlight × past prayers;
 * - many mixes of every option at random (a spread of seeds, colours from the whole cube, every layout at several
 *   sizes), far more than the gallery's 60.
 * One test method (DataStore allows one instance per process). Software renders (Robolectric), not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WidgetContrastTest(part: Int) {
    /**
     * (Round 11) The sweep's widgets one by one, and the random part's seeds whole (each seed draws its mixes in turn
     * from one generator), dealt among [PARTS] processes side by side ([com.noor.app.Part]). Nothing is compared between
     * widgets: each part writes its own pictures and contrast files (pictures1.txt ... and contrast1.txt ...).
     */
    private val cases = com.noor.app.Part(part, PARTS)
    private val out = File("build/widgets033").apply { mkdirs() }
    private val failures = ArrayList<String>()
    private val pictures = StringBuilder()
    private var drawn = 0

    @Test fun everyTextReadsInEveryMixOfOptions() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dxb = com.noor.prayer.Places.byId("dxb")!!
        repo.setManualPlace(com.noor.app.data.KnownLocation(dxb.point, dxb.zoneId, "Umm Suqeim Second", dxb.countryCode, dxb.region, 0L,
            "أم سقيم الثانية", "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
        val dubai = ZoneId.of("Asia/Dubai")
        // Wednesday 4 November 2026 in Dubai (sunrise 06:27, noon 12:05, sunset 17:36): before sunrise, the Sun just up
        // (beside sunrise's time on the sky's arc), at noon (over the header), by day, at the golden hour (beside
        // sunset's time), at night.
        fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 11, 4, h, m, 0, 0, dubai).toInstant()
        val moments = listOf("dawn" to at(5, 50), "sunup" to at(6, 50), "noon" to at(12, 5), "day" to at(14, 10), "golden" to at(17, 15), "night" to at(21, 0))
        val d = app.resources.displayMetrics.density
        val t0 = System.nanoTime()

        suspend fun check(name: String, kind: WidgetKind, o: WidgetOptions, w: Int, h: Int, at: Instant) {
            var built: Built? = null
            // (Drawn without its text: what is under each text; what it says is in the model whether drawn or not.)
            WidgetInk.hideText = true
            val views = try { Widgets.previewBuilt(app, kind, o, w, h, at) { built = it }!! } finally { WidgetInk.hideText = false }
            val b = built ?: return
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            val frame = WidgetChecks.lay(app, views, pw, ph)
            frame.findViewById<View>(R.id.widget_count_row)?.visibility = View.INVISIBLE
            val sky = o.background == WidgetBackground.SKY || o.background == WidgetBackground.CLEAR
            val (lows, picture) = WidgetChecks.examine(b, frame, pw, ph, sky)
            for (low in lows) failures += "$name: $low  [${o.encode()}]"
            // (Each widget's picture, to compare two versions of the colours' rule: build/widgets033/pictures1.txt ..., one per part.)
            pictures.append(name).append('\t').append(Integer.toHexString(picture)).append('\t').append(if (lows.isEmpty()) "ok" else "LOW").append('\n')
            drawn++
        }

        // ---- The dimensions that decide a colour, on the layouts that draw each kind of text ----
        // A spread of colours of one's own: the page's twelve, the gallery's, and tones between dark and pale where
        // neither white nor dark text reads easily; pairs of them for gradients (also complementary ones, whose middle
        // is darker than both ends).
        val tones = listOf(0xFF2F7FD8, 0xFF0B1430, 0xFF6A4C9C, 0xFFE0896A, 0xFF2E7D5B, 0xFF1C1C1E, 0xFFF2F2F7, 0xFFE5484D, 0xFFFFD36B, 0xFF808080,
            0xFF909090, 0xFF9A9A9A, 0xFFB0B0B0, 0xFF00FF00, 0xFFFF00FF, 0xFFFFFFFF, 0xFF000000).map { it.toInt() }
        val pairs = listOf(0 to 3, 5 to 6, 6 to 5, 13 to 14, 14 to 13, 8 to 4, 12 to 6, 7 to 15, 2 to 8).map { tones[it.first] to tones[it.second] }
        // (Of the colours of one's own as one flat colour: those between dark and pale, and the ends; the rest are in the gradients and the random part.)
        val flats = listOf(0, 1, 3, 4, 6, 7, 8, 9, 10, 11, 12, 14, 15, 16).map { tones[it] }
        class Ground(val name: String, val night: Boolean, val set: (WidgetOptions) -> WidgetOptions)
        val grounds = ArrayList<Ground>()
        for (l in SkyLight.values()) grounds += Ground("sky-$l", false) { it.copy(background = WidgetBackground.SKY, skyLight = l) }
        for (b in listOf(WidgetBackground.GLASS, WidgetBackground.DARK, WidgetBackground.LIGHT, WidgetBackground.CLEAR)) grounds += Ground(b.name.lowercase(), false) { it.copy(background = b) }
        for (b in listOf(WidgetBackground.AUTO, WidgetBackground.YOU)) for (n in listOf(false, true)) grounds += Ground(b.name.lowercase() + if (n) "-night" else "-day", n) { it.copy(background = b) }
        for (c in flats) grounds += Ground("solid-%06X".format(c and 0xFFFFFF), false) { it.copy(background = WidgetBackground.SOLID, color1 = c) }
        for ((a, b) in pairs) grounds += Ground("gradient-%06X-%06X".format(a and 0xFFFFFF, b and 0xFFFFFF), false) { it.copy(background = WidgetBackground.GRADIENT, color1 = a, color2 = b) }
        val inks: List<Pair<String, (WidgetOptions) -> WidgetOptions>> = listOf<Pair<String, (WidgetOptions) -> WidgetOptions>>(
            "auto" to { it }, "white" to { it.copy(textColor = TextColor.WHITE) }, "black" to { it.copy(textColor = TextColor.BLACK) }) +
            listOf(0xFF2E7D5B, 0xFFFFD36B, 0xFF808080, 0xFF2F7FD8, 0xFFE5484D, 0xFF3A3A3C, 0xFFC8C8CC).map { c -> "text-%06X".format(c and 0xFFFFFF) to { o: WidgetOptions -> o.copy(textColor = TextColor.CUSTOM, textCustom = c.toInt()) } }
        val accents: List<Pair<String, (WidgetOptions) -> WidgetOptions>> = listOf(WidgetAccent.GOLD, WidgetAccent.TEAL, WidgetAccent.WHITE, WidgetAccent.YOU).map { a -> a.name.lowercase() to { o: WidgetOptions -> o.copy(accent = a) } } +
            listOf(0xFF6BFFB0, 0xFF202022, 0xFF808080, 0xFFE5484D).map { c -> "accent-%06X".format(c and 0xFFFFFF) to { o: WidgetOptions -> o.copy(accent = WidgetAccent.CUSTOM, accentCustom = c.toInt()) } }
        // The text's colour with the usual accent, and each accent with the usual text's colours (an accent is judged
        // against the text's colour only as its fallback).
        val looks: List<Pair<String, (WidgetOptions) -> WidgetOptions>> = inks.map { (n, f) -> "$n gold" to f } +
            accents.drop(1).flatMap { (an, af) -> listOf(inks[0], inks[1], inks[2], inks[3]).map { (n, f) -> "$n $an" to { o: WidgetOptions -> af(f(o)) } } }
        val inksOnly = inks.map { (n, f) -> "$n gold" to f }
        // (Fewer, where the layout adds nothing of its own to the colours: each text's colour, and each accent with the usual text.)
        val some = inksOnly + accents.drop(1).map { (an, af) -> "auto $an" to af }
        val accentsOnly = accents.drop(1).flatMap { (an, af) -> listOf(inks[0], inks[2]).map { (n, f) -> "$n $an" to { o: WidgetOptions -> af(f(o)) } } }
        // Where each kind of text is drawn, and what decides its colour there: the lists with a marked prayer on its
        // capsule, in an outline or in colour only (columns in full; rows and the strip filled); the ring's name; the
        // sky's arc with the Sun's glow at each place of the Sun; the place and the prayers after; the Date's words in
        // the accent.
        class Where(val kind: WidgetKind, val layout: WidgetLayout, val opacities: List<Int>, val looks: List<Pair<String, (WidgetOptions) -> WidgetOptions>>,
                    val styles: List<Pair<HighlightStyle, PastStyle>>, val moments: List<String>)
        val filled = listOf(HighlightStyle.FILLED to PastStyle.DIM)
        val places = listOf(
            Where(WidgetKind.TODAY, WidgetLayout.COLUMNS, listOf(100, 60, 20), looks, filled, listOf("day")),
            Where(WidgetKind.TODAY, WidgetLayout.COLUMNS, listOf(100, 60, 20), inksOnly, listOf(HighlightStyle.OUTLINE to PastStyle.DIM), listOf("day")),
            Where(WidgetKind.TODAY, WidgetLayout.COLUMNS, listOf(100, 60, 20), accentsOnly, listOf(HighlightStyle.COLOR to PastStyle.NORMAL), listOf("day")),
            Where(WidgetKind.TODAY, WidgetLayout.LIST, listOf(100, 60), some, filled, listOf("day")),
            Where(WidgetKind.TODAY, WidgetLayout.FULL, listOf(100, 60), some, filled, listOf("day")),
            Where(WidgetKind.STRIP, WidgetLayout.ROW, listOf(100, 60), some, filled, listOf("day")),
            Where(WidgetKind.RING, WidgetLayout.RING, listOf(100, 20), looks, filled, listOf("day")),
            Where(WidgetKind.SKY, WidgetLayout.ARC, listOf(100, 60), inksOnly, filled, listOf("sunup", "noon", "golden", "night")),
            Where(WidgetKind.NEXT, WidgetLayout.WIDE, listOf(100, 60, 20), inksOnly, filled, listOf("day")),
            Where(WidgetKind.DATE, WidgetLayout.SQUARE, listOf(100, 60), looks, filled, listOf("day")),
            Where(WidgetKind.DATE, WidgetLayout.BANNER, listOf(100), some, filled, listOf("day")),
        )
        var night = false
        fun setNight(n: Boolean) { if (n != night) { RuntimeEnvironment.setQualifiers(if (n) "+night" else "+notnight"); night = n } }
        for (g in grounds) {
            setNight(g.night)
            for (p in places) for (op in p.opacities) for ((look, f) in p.looks) for ((hl, past) in p.styles) {
                // The sky of the moment at every moment (of the Sun's own arc), and at dawn and at night elsewhere.
                val whens = if (g.name != "sky-LIVE") moments.filter { it.first in p.moments } else if (p.layout == WidgetLayout.ARC) moments
                    else moments.filter { it.first == "dawn" || it.first == "day" || it.first == "night" }
                for ((mn, m) in whens) {
                    if (!cases.mine()) continue
                    val o = f(g.set(p.kind.defaults.copy(layout = p.layout, opacity = op, highlight = hl, past = past, hijri = p.layout != WidgetLayout.ROW, gregorian = p.layout == WidgetLayout.ARC)))
                    check("${g.name} ${p.kind.name}/${p.layout.name} op$op $look $hl $past $mn", p.kind, o, p.layout.baseW, p.layout.baseH, m)
                }
            }
        }
        setNight(false)
        val sweep = drawn
        val tSweep = System.nanoTime()

        // ---- Every option at random: a spread of seeds, colours from the whole cube, every layout at several sizes ----
        val named = tones + com.noor.app.widget.SWATCHES
        for (seed in SEEDS) {
            // (A seed whole to one part: its mixes are drawn in turn from its own generator, the same in every part.)
            if (!cases.mine()) continue
            val rnd = java.util.Random(seed * 0x9E3779B97F4A7C15uL.toLong() + 24)
            fun <E> pick(v: Array<E>) = v[rnd.nextInt(v.size)]
            fun colour(): Int = if (rnd.nextInt(3) == 0) named[rnd.nextInt(named.size)]
                else android.graphics.Color.HSVToColor(floatArrayOf(rnd.nextFloat() * 360f, rnd.nextFloat(), rnd.nextFloat()))
            for (i in 0 until PER_SEED) {
                val kind = pick(WidgetKind.values())
                val layout = kind.layouts[rnd.nextInt(kind.layouts.size)]
                // At its own size, or made smaller (as far as it reads) or larger, or stretched.
                val least = WidgetRender.legibleFrom(kind, layout)
                val sw = if (rnd.nextBoolean()) 1f else least + rnd.nextFloat() * (1.6f - least)
                val sh = if (rnd.nextInt(3) == 0) sw * (0.85f + rnd.nextFloat() * 0.5f) else sw
                val w = (layout.baseW * sw).toInt() + 1; val h = (layout.baseH * maxOf(least, sh)).toInt() + 1
                setNight(rnd.nextInt(4) == 0)
                repo.setLanguage(if (rnd.nextBoolean()) Language.ENGLISH else Language.ARABIC)
                repo.setNumerals(if (rnd.nextInt(3) == 0) Numerals.ARABIC_INDIC else Numerals.WESTERN)
                val o = WidgetOptions(
                    background = pick(WidgetBackground.values()), opacity = listOf(100, 100, 85, 60, 40, 20, 0)[rnd.nextInt(7)], accent = pick(WidgetAccent.values()),
                    seconds = rnd.nextBoolean(), countdown = rnd.nextInt(4) != 0, place = rnd.nextBoolean(), hijri = rnd.nextBoolean(),
                    skyLight = pick(SkyLight.values()), color1 = colour(), color2 = colour(),
                    textColor = pick(TextColor.values()), textCustom = colour(), accentCustom = colour(),
                    icons = pick(IconStyle.values()), textScale = listOf(0, 80, 100, 115, 130)[rnd.nextInt(5)], align = pick(WidgetAlign.values()),
                    main = pick(MainNumber.values()), showIcon = rnd.nextBoolean(), showName = rnd.nextInt(4) != 0, showTime = rnd.nextBoolean(),
                    showBar = rnd.nextBoolean(), placeMode = pick(PlaceMode.values()), gregorian = rnd.nextBoolean(), showLater = rnd.nextBoolean(),
                    countStyle = pick(CountStyle.values()), timeFormat = pick(TimeChoice.values()), ampm = rnd.nextBoolean(),
                    digits = pick(DigitChoice.values()), language = pick(LanguageChoice.values()), past = pick(PastStyle.values()),
                    highlight = pick(HighlightStyle.values()), after = pick(AfterAdhan.values()), shuruqChoice = pick(ShuruqChoice.values()), layout = layout,
                )
                val (mn, m) = moments[rnd.nextInt(moments.size)]
                check("mix $seed.$i ${kind.name}/${layout.name} ${w}x$h ${if (night) "night " else ""}$mn", kind, o, w, h, m)
            }
        }
        setNight(false)
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN)
        val summary = "part ${cases.part + 1} of $PARTS: sweep: $sweep widgets in ${(tSweep - t0) / 1_000_000_000} s; random: ${drawn - sweep} in ${(System.nanoTime() - tSweep) / 1_000_000_000} s; under the floor: ${failures.size}"
        println(summary)
        File(out, "pictures${cases.part + 1}.txt").writeText(pictures.toString())
        // By the kind of text and the background, to see what is wrong.
        val groups = failures.groupBy { f -> f.substringAfter(": ").substringBefore(' ') + " | " + Regex("bg=([A-Z]+)").find(f)?.groupValues?.get(1) }
        File(out, "contrast${cases.part + 1}.txt").writeText(summary + "\n\n" + groups.entries.sortedByDescending { it.value.size }.joinToString("\n") { "${it.value.size}  ${it.key}" } + "\n\n" + failures.joinToString("\n"))
        groups.entries.sortedByDescending { it.value.size }.take(30).forEach { println("  ${it.value.size}  ${it.key}   e.g. ${it.value.first().take(400)}") }
        assertTrue("every text reads (${failures.size} under the floor; build/widgets033/contrast${cases.part + 1}.txt):\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
    }

    @After fun restore() { WidgetInk.hideText = false }

    private companion object {
        /** The random part: this many seeds, each this many mixes. */
        val SEEDS = 1L..40L
        const val PER_SEED = 100
    }
}

private const val PARTS = 9
class WidgetContrastTest1 : WidgetContrastTest(0)
class WidgetContrastTest2 : WidgetContrastTest(1)
class WidgetContrastTest3 : WidgetContrastTest(2)
class WidgetContrastTest4 : WidgetContrastTest(3)
class WidgetContrastTest5 : WidgetContrastTest(4)
class WidgetContrastTest6 : WidgetContrastTest(5)
class WidgetContrastTest7 : WidgetContrastTest(6)
class WidgetContrastTest8 : WidgetContrastTest(7)
class WidgetContrastTest9 : WidgetContrastTest(8)
