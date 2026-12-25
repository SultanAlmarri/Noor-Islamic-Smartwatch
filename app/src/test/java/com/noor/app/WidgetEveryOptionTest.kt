package com.noor.app

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.TimeFormat
import com.noor.app.widget.AfterAdhan
import com.noor.app.widget.Built
import com.noor.app.widget.CountStyle
import com.noor.app.widget.DigitChoice
import com.noor.app.widget.HighlightStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.LanguageChoice
import com.noor.app.widget.MainNumber
import com.noor.app.widget.Offer
import com.noor.app.widget.PastStyle
import com.noor.app.widget.PlaceMode
import com.noor.app.widget.ShuruqChoice
import com.noor.app.widget.SkyLight
import com.noor.app.widget.TextColor
import com.noor.app.widget.TimeChoice
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetAlign
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetFacts
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOffers
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.WidgetTap
import com.noor.app.widget.Widgets
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.32) The owner (29 November 2026, on 0.31): "some of the options don't even work. Like when I turn on Hijri date or
 * Gregorian date, it doesn't show up ... In the Show section, everything should work in the options. I don't want
 * anything to be broken."
 *
 * Every kind, every layout it has, in English and Arabic: for every choice of the editor ([WidgetControl]) the widget is
 * built with the choice changed and drawn as a home screen draws it (its RemoteViews applied; the seconds wheel, which
 * turns with the test's own clock, hidden and only whether it is shown counted). Where the editor offers the choice
 * ([WidgetOffers.offer]: what the page shows, enabled) the picture must change; where it does not (not shown, or shown
 * waiting for another choice) it must not. The choices that depend on another are also tried with that other choice
 * made (no countdown, the Adhan time as the large number, no signs, ...); those that show at a moment only at that
 * moment (Jumu'ah on a Friday, "after the Adhan" just after one, Shuruq among the prayers after Isha).
 *
 * Also: the dates at each layout's smallest legible size and at a larger one (each date alone always finds room; both
 * together may not only where the page says so), and a placed widget whose options are saved shows the dates on the
 * home screen after the update (the same picture as the editor's preview). A report in build/widgets032/report.txt.
 * Software renders (Robolectric), not a phone. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WidgetEveryOptionTest(part: Int) {
    /**
     * (Round 11) Every widget's layouts in both languages dealt among [PARTS] processes side by side
     * ([com.noor.app.Part]); the first part also checks the rest (24 hours, Jumu'ah, the taps).
     */
    private val cases = com.noor.app.Part(part, PARTS)
    private val out = File("build/widgets032").apply { mkdirs() }

    /** A choice changed: its name, the options with it changed (from [base]), and the moment it is seen at. */
    private class Probe(val name: String, val change: (WidgetOptions) -> WidgetOptions)

    @Test fun everyOfferedOptionChangesTheWidgetAndNoOtherDoes() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dxb = com.noor.prayer.Places.byId("dxb")!!
        repo.setManualPlace(com.noor.app.data.KnownLocation(dxb.point, dxb.zoneId, "Umm Suqeim Second", dxb.countryCode, dxb.region, 0L,
            "أم سقيم الثانية", "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
        repo.setTimeFormat(TimeFormat.H12)
        val dubai = ZoneId.of("Asia/Dubai")
        // Friday 27 November 2026 in Dubai, 11:00: counting to Jumu'ah; Fajr and Shuruq past.
        val friday = ZonedDateTime.of(2026, 11, 27, 11, 0, 0, 0, dubai).toInstant()
        val cfg = com.noor.app.data.WearSync.configFor(repo.current(), friday.toEpochMilli(), app.container.timetables)!!
        // Twelve minutes after its Adhan (the time since it is shown), and 22:00 (counting to tomorrow's Fajr, Shuruq next).
        val afterAdhan = cfg.day(LocalDate.of(2026, 11, 27)).instant(Prayer.DHUHR)!!.plusSeconds(12 * 60)
        val night = ZonedDateTime.of(2026, 11, 27, 22, 0, 0, 0, dubai).toInstant()
        // 04:30 on the Friday: counting to Fajr, Jumu'ah among the prayers after it.
        val dawn = ZonedDateTime.of(2026, 11, 27, 4, 30, 0, 0, dubai).toInstant()
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>()
        val report = StringBuilder()
        var renders = 0

        class Shot(val sig: Int, val built: Built)
        suspend fun shot(kind: WidgetKind, o: WidgetOptions, w: Int, h: Int, at: Instant): Shot {
            var built: Built? = null
            val views = Widgets.previewBuilt(app, kind, o, w, h, at) { built = it }!!
            renders++
            return Shot(signature(app, views, w, h, d, built), built!!)
        }

        // The choices, each tried as the page offers it.
        val probes: Map<WidgetControl, List<Probe>> = mapOf(
            WidgetControl.BACKGROUND to WidgetBackground.entries.filter { it != WidgetBackground.YOU }.map { b -> Probe("bg=$b") { it.copy(background = b) } },
            WidgetControl.TEXT_SIZE to emptyList(), WidgetControl.OPACITY to emptyList(), WidgetControl.TEXT_COLOR to emptyList(), WidgetControl.LANGUAGE to emptyList(),
            WidgetControl.SKY_LIGHT to listOf(SkyLight.DAWN, SkyLight.GOLDEN, SkyLight.NIGHT).map { l -> Probe("sky=$l") { it.copy(skyLight = l) } },
            WidgetControl.COLOR1 to listOf(Probe("color1") { it.copy(color1 = 0xFF2E7D5B.toInt()) }),
            WidgetControl.COLOR2 to listOf(Probe("color2") { it.copy(color2 = 0xFF2E7D5B.toInt()) }),
            WidgetControl.ICON_STYLE to listOf(Probe("icons=MONO") { it.copy(icons = IconStyle.MONO) }),
            WidgetControl.ACCENT to listOf(WidgetAccent.TEAL, WidgetAccent.ROSE, WidgetAccent.BLUE, WidgetAccent.WHITE).map { a -> Probe("accent=$a") { it.copy(accent = a) } },
            WidgetControl.ALIGN to listOf(Probe("align=CENTER") { it.copy(align = WidgetAlign.CENTER) }),
            WidgetControl.MAIN to listOf(Probe("main=ADHAN") { it.copy(main = MainNumber.ADHAN) }),
            WidgetControl.COUNT_STYLE to listOf(Probe("count=WORDS") { it.copy(countStyle = CountStyle.WORDS) }),
            WidgetControl.PLACE to listOf(Probe("place=AREA") { it.copy(placeMode = PlaceMode.AREA) }, Probe("place=OFF") { it.copy(place = false, placeMode = PlaceMode.OFF) }),
            // (The page's two choices: with Shuruq, or the five prayers; the strip starts without Shuruq.)
            WidgetControl.PRAYERS to listOf(Probe("prayers=other") { if (it.shuruqShown == ShuruqChoice.HIDE) it.copy(shuruq = true, shuruqChoice = ShuruqChoice.SHOW) else it.copy(shuruq = false, shuruqChoice = ShuruqChoice.HIDE) }),
            WidgetControl.PAST to listOf(Probe("past=NORMAL") { it.copy(past = PastStyle.NORMAL) }, Probe("past=HIDE") { it.copy(past = PastStyle.HIDE) }),
            WidgetControl.HIGHLIGHT to listOf(Probe("hl=OUTLINE") { it.copy(highlight = HighlightStyle.OUTLINE) }, Probe("hl=COLOR") { it.copy(highlight = HighlightStyle.COLOR) }),
            WidgetControl.AFTER to listOf(Probe("after=NEXT") { it.copy(after = AfterAdhan.NEXT) }),
            WidgetControl.SHOW_ICON to listOf(Probe("icon") { it.copy(showIcon = !it.showIcon) }),
            WidgetControl.SHOW_NAME to listOf(Probe("name") { it.copy(showName = !it.showName) }),
            WidgetControl.SHOW_TIME to listOf(Probe("time") { it.copy(showTime = !it.showTime) }),
            WidgetControl.COUNTDOWN to listOf(Probe("countdown") { it.copy(countdown = !it.countdown) }),
            WidgetControl.SECONDS to listOf(Probe("seconds") { it.copy(seconds = !it.seconds) }),
            WidgetControl.BAR to listOf(Probe("bar") { it.copy(showBar = !it.showBar) }),
            WidgetControl.HIJRI to listOf(Probe("hijri") { it.copy(hijri = !it.hijri) }),
            WidgetControl.GREGORIAN to listOf(Probe("gregorian") { it.copy(gregorian = !it.gregorian) }),
            WidgetControl.LATER to listOf(Probe("later") { it.copy(showLater = !it.showLater) }),
            WidgetControl.AMPM to listOf(Probe("ampm") { it.copy(ampm = !it.ampm) }),
            WidgetControl.DIGITS to listOf(Probe("digits=INDIC") { it.copy(digits = DigitChoice.ARABIC_INDIC) }),
            WidgetControl.TIME_FORMAT to listOf(Probe("time=24") { it.copy(timeFormat = TimeChoice.H24) }),
        )
        /** The moments a choice is tried at: it changes the widget at one of them at least. */
        fun moments(c: WidgetControl) = when (c) {
            WidgetControl.AFTER -> listOf(afterAdhan)
            WidgetControl.PRAYERS -> listOf(friday, night)
            else -> listOf(friday)
        }
        /** The other choices a choice depends on, made: it is tried there too (to be offered or waiting as the page says). */
        val bases: Map<WidgetControl, List<(WidgetOptions) -> WidgetOptions>> = mapOf(
            WidgetControl.SECONDS to listOf({ o -> o.copy(countdown = false) }, { o -> o.copy(main = MainNumber.ADHAN) }, { o -> o.copy(countStyle = CountStyle.WORDS) }),
            WidgetControl.COUNT_STYLE to listOf({ o -> o.copy(countdown = false) }, { o -> o.copy(main = MainNumber.ADHAN) }),
            WidgetControl.SHOW_TIME to listOf({ o -> o.copy(main = MainNumber.ADHAN) }),
            WidgetControl.ICON_STYLE to listOf({ o -> o.copy(showIcon = false) }),
            WidgetControl.ACCENT to listOf({ o -> o.copy(showBar = false) }, { o -> o.copy(icons = IconStyle.MONO) }, { o -> o.copy(highlight = HighlightStyle.COLOR) },
                { o -> o.copy(background = WidgetBackground.DARK) }, { o -> o.copy(background = WidgetBackground.LIGHT) }, { o -> o.copy(showBar = false, showIcon = false) }),
            WidgetControl.PRAYERS to listOf({ o -> o.copy(showLater = false) }),
            WidgetControl.AMPM to listOf({ o -> o.copy(showTime = false) }, { o -> o.copy(main = MainNumber.ADHAN) }, { o -> o.copy(showLater = false) }),
            WidgetControl.SKY_LIGHT to listOf({ o -> o.copy(background = WidgetBackground.SKY) }, { o -> o.copy(background = WidgetBackground.DARK) }),
            WidgetControl.COLOR1 to listOf({ o -> o.copy(background = WidgetBackground.SOLID) }, { o -> o.copy(background = WidgetBackground.GRADIENT) }),
            WidgetControl.COLOR2 to listOf({ o -> o.copy(background = WidgetBackground.GRADIENT) }, { o -> o.copy(background = WidgetBackground.SOLID) }),
            WidgetControl.OPACITY to listOf({ o -> o.copy(background = WidgetBackground.DARK) }, { o -> o.copy(background = WidgetBackground.LIGHT) },
                { o -> o.copy(background = WidgetBackground.GLASS) }, { o -> o.copy(background = WidgetBackground.CLEAR) }),
            WidgetControl.HIJRI to listOf({ o -> o.copy(gregorian = true) }),
            WidgetControl.GREGORIAN to listOf({ o -> o.copy(hijri = true) }),
        )

        /** [c] on [kind] in [layout] at [w]×[h] from [base]: offered ⇔ it changes the picture. */
        suspend fun check(kind: WidgetKind, layout: WidgetLayout, lang: String, c: WidgetControl, base: WidgetOptions, w: Int, h: Int, tag: String) {
            for (at in moments(c)) {
                val b0 = shot(kind, base, w, h, at)
                val f: WidgetFacts = b0.built.design.facts!!
                val offer = WidgetOffers.offer(kind, c, base, f)
                val tried: List<Pair<String, WidgetOptions>> = when (c) {
                    WidgetControl.OPACITY -> listOf("opacity=${f.minOpacity}" to base.copy(opacity = f.minOpacity), "opacity=100" to base.copy(opacity = 100)).filter { it.second.opacity != base.opacity }
                    WidgetControl.TEXT_SIZE -> if (offer.works) listOf("text=${f.textMax}" to base.copy(textScale = f.textMax))
                        else listOf("text=80" to base.copy(textScale = 80), "text=130" to base.copy(textScale = 130))
                    WidgetControl.TEXT_COLOR -> listOf(TextColor.WHITE, TextColor.BLACK, TextColor.CUSTOM).map { "text=$it" to base.copy(textColor = it, textCustom = 0xFFFFE0A0.toInt()) }
                    WidgetControl.LANGUAGE -> listOf("lang" to base.copy(language = if (lang == "en") LanguageChoice.ARABIC else LanguageChoice.ENGLISH))
                    else -> probes[c]!!.map { it.name to it.change(base) }.filter { it.second != base }
                }
                // The text size: the slider's two ends draw differently (the size given is drawn as its nearest end).
                val b = if (c == WidgetControl.TEXT_SIZE && offer.works) shot(kind, base.copy(textScale = f.textMin), w, h, at) else b0
                val changed = tried.map { (n, o) ->
                    val s = shot(kind, o, w, h, at)
                    // A text colour that would not read gives way to one that does, and the page says so beside it; or it
                    // is the colour the widget already has.
                    val explained = c == WidgetControl.TEXT_COLOR && (s.built.design.looks?.textFallback == true || s.built.design.looks?.ink == b.built.design.looks?.ink)
                    Triple(n, s.sig != b.sig, explained)
                }
                val line = "$tag ${c.name} ${if (offer is Offer.Needs) "waits" else if (offer.works) "offered" else "not offered"}: " +
                    changed.joinToString { "${it.first}${if (it.second) " changes" else if (it.third) " gives way (said)" else " same"}" }
                report.append(line).append('\n')
                when {
                    // Offered: it changes the widget (at one of its moments at least, checked below), every value of a
                    // colour or a background unless the page says why.
                    offer.works && c == WidgetControl.TEXT_COLOR -> if (changed.any { !it.second && !it.third }) problems += line
                    offer.works && (c == WidgetControl.BACKGROUND || c == WidgetControl.TEXT_SIZE || c == WidgetControl.OPACITY) -> if (changed.any { !it.second }) problems += line
                    offer.works -> if (changed.none { it.second }) { if (at == moments(c).last()) problems += line else continue }
                    else -> if (changed.any { it.second }) problems += line
                }
                return
            }
        }

        val controls = WidgetControl.entries.filter { it != WidgetControl.TAP }
        for (lang in listOf("en", "ar")) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC)
            for (kind in WidgetKind.entries) for (layout in kind.layouts) {
                if (!cases.mine()) continue
                val base = kind.defaults.copy(layout = layout)
                val tag = "${kind.name} ${layout.name} $lang ${layout.baseW}x${layout.baseH}"
                for (c in controls) {
                    check(kind, layout, lang, c, base, layout.baseW, layout.baseH, tag)
                    for (b in bases[c].orEmpty()) check(kind, layout, lang, c, b(base), layout.baseW, layout.baseH, "$tag (base ${b(base).encode().let { e -> e.split(';').filter { it !in base.encode().split(';') } }})")
                }
                // Other sizes: the smallest at which the layout reads (WidgetRender.legibleFrom), and half as large again.
                if (kind.prayers) for (scale in listOf(WidgetRender.legibleFrom(kind, layout), 1.5f)) {
                    val w = (layout.baseW * scale).toInt() + 1; val h = (layout.baseH * scale).toInt() + 1
                    val t = "${kind.name} ${layout.name} $lang ${w}x$h"
                    for (c in listOf(WidgetControl.HIJRI, WidgetControl.GREGORIAN, WidgetControl.TEXT_SIZE, WidgetControl.COUNTDOWN, WidgetControl.SHOW_NAME)) check(kind, layout, lang, c, base, w, h, t)
                    // Each date alone always finds room; both together, if not, only where the page says so.
                    for ((n, o) in listOf("hijri" to base.copy(hijri = true), "gregorian" to base.copy(gregorian = true), "both" to base.copy(hijri = true, gregorian = true))) {
                        val s = shot(kind, o, w, h, friday)
                        val dates = s.built.design.drawn.filter { it.role == "date" || it.role == "place" }
                        val cut = s.built.design.facts!!.datesCut
                        report.append("$t dates $n: ${dates.joinToString(" | ") { "%s %.1fdp".format(it.text, it.size) }}${if (cut) " (no room for both: said)" else ""}\n")
                        if (cut && n != "both") problems += "$t: $n alone found no room"
                        if (dates.isEmpty()) problems += "$t: $n not drawn"
                        for (x in s.built.design.drawn.filter { it.role == "date" }) if (x.size < 10.95f) problems += "$t: the date under 11 dp (%.1f)".format(x.size)
                    }
                }
            }
        }
        if (cases.part == 0) run {
        // AM/PM in 24 hours: not offered, and changes nothing.
        repo.setLanguage(Language.ENGLISH); repo.setTimeFormat(TimeFormat.H24)
        for (kind in WidgetKind.entries) for (layout in kind.layouts)
            check(kind, layout, "en", WidgetControl.AMPM, kind.defaults.copy(layout = layout), layout.baseW, layout.baseH, "${kind.name} ${layout.name} en 24h")
        repo.setTimeFormat(TimeFormat.H12)

        // (0.33, the owner: "display ظهر as جمعة on Fridays ... goes without saying ... don't add these weird options".) No
        // option any more: on a Friday every widget names Dhuhr Jumu'ah, as the app does, in both languages and in every
        // layout, also one saved by 0.23-0.32 with the old option turned off ("ju=false", read and ignored).
        var namedJumuah = 0
        for (lang in listOf("en", "ar")) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC)
            val (jumuah, dhuhr) = if (lang == "en") "Jumu’ah" to Prayer.DHUHR.en else "الجمعة" to Prayer.DHUHR.ar
            for (kind in WidgetKind.entries.filter { it.prayers }) for (layout in kind.layouts) {
                val o = WidgetOptions.decode("ju=false;ly=${layout.name}", kind.defaults)
                val texts = shot(kind, o, layout.baseW, layout.baseH, friday).built.design.drawn.map { it.text }
                val tag = "${kind.name} ${layout.name} $lang"
                report.append("$tag Friday names: ${texts.filter { it.contains(jumuah) || it.contains(dhuhr) }}\n")
                if (texts.none { it.contains(jumuah) } && texts.any { it.contains(dhuhr) }) problems += "$tag: Friday's Dhuhr not named $jumuah"
                if (texts.any { it.contains(dhuhr) }) problems += "$tag: '$dhuhr' written on a Friday"
                if (texts.any { it.contains(jumuah) }) namedJumuah++
            }
        }
        // Every kind that names the prayer counted to does so here (the next, today, sky, strip widgets at least).
        if (namedJumuah < 8) problems += "Jumu'ah named in only $namedJumuah layouts on a Friday"
        repo.setLanguage(Language.ENGLISH)

        // (0.33, the owner: "Don't add these weird options".) The Arabic-only "Row order" (Fajr on the left) is gone too: a
        // row of prayers reads as its language does, Fajr first on the right in Arabic and on the left in English, also on
        // a widget saved by 0.24-0.32 with the other order ("ro=FAJR_LEFT", read and ignored: the same picture).
        for (lang in listOf("en", "ar")) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC)
            val (fajr, isha) = if (lang == "en") Prayer.FAJR.en to Prayer.ISHA.en else Prayer.FAJR.ar to Prayer.ISHA.ar
            for ((kind, layout) in listOf(WidgetKind.TODAY to WidgetLayout.COLUMNS, WidgetKind.TODAY to WidgetLayout.ROW, WidgetKind.STRIP to WidgetLayout.ROW)) {
                val base = kind.defaults.copy(layout = layout)
                val tag = "${kind.name} ${layout.name} $lang"
                val plain = shot(kind, base, layout.baseW, layout.baseH, friday)
                val old = shot(kind, WidgetOptions.decode(base.encode() + ";ro=FAJR_LEFT", kind.defaults), layout.baseW, layout.baseH, friday)
                val names = plain.built.design.drawn.filter { it.role.startsWith("col_name") }
                val f = names.firstOrNull { it.text == fajr }; val i = names.firstOrNull { it.text == isha }
                report.append("$tag row: ${names.sortedBy { it.ink.left }.joinToString(" ") { it.text }}; an old 'Fajr on the left' draws the same ${plain.sig == old.sig}\n")
                if (plain.sig != old.sig) problems += "$tag: a saved 'Fajr on the left' still changes the row"
                if (f == null || i == null) problems += "$tag: the row does not name Fajr and Isha ($fajr, $isha)"
                else if (lang == "ar" && f.ink.left <= i.ink.right) problems += "$tag: an Arabic row does not start with Fajr on the right"
                else if (lang == "en" && f.ink.right >= i.ink.left) problems += "$tag: an English row does not start with Fajr on the left"
            }
        }
        repo.setLanguage(Language.ENGLISH)

        // Where a tap leads: the views' tap opens the app at the place chosen.
        for (tap in WidgetTap.entries) {
            val views = Widgets.previewBuilt(app, WidgetKind.NEXT, WidgetKind.NEXT.defaults.copy(tap = tap), 176, 84, friday)!!
            val frame = FrameLayout(app)
            val v = views.apply(app, frame)
            frame.addView(v)
            v.findViewById<View>(android.R.id.background).performClick()
            val started = shadowOf(app).nextStartedActivity
            val opened = started?.getStringExtra(Widgets.EXTRA_OPEN)
            report.append("tap $tap opens ${started?.component?.className} $opened\n")
            if (opened != tap.name) problems += "a tap with tap=$tap opened $opened"
        }

        // The home screen: a placed widget of each kind, its options saved as the editor saves them, updated as the editor
        // asks: it shows the dates, the same picture as the editor's preview.
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        Widgets.clock = { friday }
        try {
            val shadow = shadowOf(AppWidgetManager.getInstance(app))
            for (kind in WidgetKind.entries.filter { it.prayers }) {
                val id = shadow.createWidget(kind.provider, R.layout.widget_v3)
                val (w, h) = kind.previewDp
                val o = kind.defaults.copy(layout = kind.layouts.first(), hijri = true, gregorian = true)
                WidgetOptionsStore.save(app, id, o)
                Widgets.refresh(app, friday)
                val placed = Widgets.builtFor(id)!!
                val home = signature(app, null, w, h, d, placed, shadow.getViewFor(id))
                val preview = shot(kind, o, w, h, friday)
                val without = shot(kind, o.copy(hijri = false, gregorian = false), w, h, friday)
                val dates = placed.design.drawn.filter { it.role == "date" || it.role == "place" }.map { it.text }
                report.append("home ${kind.name}: dates ${dates}; same as the preview ${home == preview.sig}; differs from no dates ${home != without.sig}\n")
                if (dates.isEmpty()) problems += "home ${kind.name}: no dates on the home screen"
                if (home != preview.sig) problems += "home ${kind.name}: the home screen's widget is not the editor's preview"
                if (home == without.sig) problems += "home ${kind.name}: the dates changed nothing on the home screen"
            }
        } finally {
            Widgets.sizeMaps = { true }; Widgets.inProcess = true; Widgets.clock = Instant::now
        }

        }
        File(out, "report${cases.part + 1}.txt").writeText("renders: $renders\nproblems: ${problems.size}\n" + problems.joinToString("\n") + "\n\n" + report)
        problems.take(60).forEach { println("  $it") }
        assertTrue("every choice offered changes the widget, and none other does (${problems.size}):\n" + problems.take(60).joinToString("\n"), problems.isEmpty())
    }

    /**
     * The picture a home screen shows for [views] (or the [shown] view a home screen made) at [w]×[h] dp, with the seconds
     * wheel hidden (it turns with the test's clock) and counted as shown or not, with its scale.
     */
    private fun signature(app: android.content.Context, views: android.widget.RemoteViews?, w: Int, h: Int, d: Float, built: Built?, shown: View? = null): Int {
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val frame = FrameLayout(app)
        val v = shown?.also { (it.parent as? android.view.ViewGroup)?.removeView(it) } ?: views!!.apply(app, frame)
        frame.addView(v, FrameLayout.LayoutParams(pw, ph))
        val wheelShown = frame.findViewById<View>(R.id.widget_count_window)?.visibility == View.VISIBLE &&
            frame.findViewById<View>(R.id.widget_count_slot)?.visibility == View.VISIBLE
        frame.findViewById<View>(R.id.widget_count_wheel)?.visibility = View.INVISIBLE
        frame.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        frame.layout(0, 0, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { frame.draw(Canvas(it)) }
        val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
        return listOf(px.contentHashCode(), wheelShown, built?.secondsScale).hashCode()
    }
}

private const val PARTS = 6
class WidgetEveryOptionTest1 : WidgetEveryOptionTest(0)
class WidgetEveryOptionTest2 : WidgetEveryOptionTest(1)
class WidgetEveryOptionTest3 : WidgetEveryOptionTest(2)
class WidgetEveryOptionTest4 : WidgetEveryOptionTest(3)
class WidgetEveryOptionTest5 : WidgetEveryOptionTest(4)
class WidgetEveryOptionTest6 : WidgetEveryOptionTest(5)
