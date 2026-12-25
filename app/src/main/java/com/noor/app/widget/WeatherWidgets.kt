package com.noor.app.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.draw as drawSign
import com.noor.app.util.Formatter
import com.noor.app.util.hourString
import com.noor.app.weather.Forecast
import com.noor.app.widget.Sheet.Align
import com.noor.app.widget.WidgetInk.Line
import com.noor.app.widget.WidgetInk.Run
import com.noor.app.widget.WidgetInk.Weight
import com.noor.prayer.Prayer
import com.noor.prayer.WatchWeather
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * (0.36 glance) The Weather widget: the weather at the prayer place on the home screen, from the forecast the phone
 * already holds (never fetched here). Shown only once the user has turned Real weather on ([reveal]: until then the
 * widget is not offered anywhere, so it stays the hidden reward the owner wants), and with the switch off it says so and
 * a tap opens the switch.
 */
class WeatherWidget : WidgetProvider()

internal object WeatherWidgets {
    /** (Tests) The forecast the widgets read, in place of the phone's. */
    @Volatile internal var source: ((Context) -> Forecast?)? = null
    private val loaded = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Past this the forecast kept is no longer shown as the weather now (a phone offline half a day). */
    const val OLD_SECONDS = 12 * 3600L
    /** A prayer's chance of rain is written from this (percent). */
    const val RAIN_FROM = 30

    /** The forecast the phone holds (read from its file once per process if not yet in memory), or null. */
    fun forecast(app: Context): Forecast? {
        source?.let { return it(app) }
        val repo = (app.applicationContext as? NoorApplication)?.container?.weather ?: return null
        repo.forecast.value?.let { return it }
        if (!loaded.getAndSet(true)) runCatching { kotlinx.coroutines.runBlocking { repo.load() } }
        return repo.forecast.value
    }

    /** The coordinator's call after each refresh of the forecast: every widget redrawn (those unchanged are not handed over again). */
    fun update(context: Context) {
        reveal(context)
        Widgets.refreshAsync(context)
    }

    /**
     * The widget is offered (in the home screen's list of widgets and in Settings → Widgets) from the first time Real
     * weather is turned on, and stays offered: a widget placed is never taken away (with the switch off it says so).
     */
    fun reveal(context: Context) {
        val c = ComponentName(context.applicationContext, WeatherWidget::class.java)
        runCatching {
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(c) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                pm.setComponentEnabledSetting(c, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        }
    }

    /** Whether the widget is offered yet ([reveal]). */
    fun revealed(context: Context): Boolean = runCatching {
        context.packageManager.getComponentEnabledSetting(ComponentName(context.applicationContext, WeatherWidget::class.java)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }.getOrDefault(false)

    // ---- What it says ----

    enum class State {
        /** Real weather is off: it says so; a tap opens the switch. */
        OFF,
        /** On, but no forecast for this place yet. */
        WAITING,
        /** The forecast kept no longer covers now: it says so and when it was fetched. */
        OLD,
        ON,
    }

    /** A prayer ahead and its forecast. */
    class Col(val prayer: Prayer, val at: Instant, val name: String, val time: String, val temp: String, val kind: SkyKind, val night: Boolean, val rain: String?)

    /** Everything the widget writes, worked out once (the tests read it: [glance]). */
    class Glance(
        val state: State,
        val place: String?,
        val temp: String = "",
        val kind: SkyKind = SkyKind.PARTLY,
        val night: Boolean = false,
        val condition: String = "",
        val highLow: String? = null,
        /** Today's high and low as written in [highLow] ("33°", "24°"). */
        val high: String? = null,
        val low: String? = null,
        /** The next prayers (up to five, across midnight), the first the next. */
        val cols: List<Col> = emptyList(),
        val updated: String? = null,
        /** The message of a state other than [State.ON]: what it is and what to do. */
        val title: String? = null,
        val action: String? = null,
    ) {
        val next: Col? get() = cols.firstOrNull()
        /** It writes numbers (digits, times): the digits and the clock are offered then. */
        val numbers: Boolean get() = state == State.ON || state == State.OLD
    }

    fun glance(r: WidgetCtx): Glance {
        val cfg = r.ws?.config
        // (25 December 2026) And yesterday's Isha where it is still to come (after midnight, in a northern summer): until
        // then Fajr was named as the next prayer from midnight on.
        val prayers = if (cfg == null) emptyList() else listOf(r.today.minusDays(1), r.today, r.today.plusDays(1)).flatMap { d ->
            Prayer.entries.filter { it.isPrayer }.mapNotNull { p -> cfg.day(d).instant(p)?.takeIf { d >= r.today || it > r.now }?.let { p to it } }
        }.sortedBy { it.second }
        val place = r.ws?.place
        return glance(r.ctx, r.f, r.s.realWeather, r.s.fahrenheit, if (r.s.realWeather) forecast(r.app) else null, r.now, r.zone, prayers,
            place?.let { StatusNotification.shortPlace(it.name(r.f.lang)) }?.takeIf { it.isNotBlank() }, place?.point?.latitude ?: Double.NaN, place?.point?.longitude ?: Double.NaN)
    }

    /**
     * What a widget writes at [now] ([prayers]: today's and tomorrow's five, in order; [place] the prayer place's name and
     * where it is). Temperatures in [fahrenheit] or °C, whole degrees; times and digits as [f] writes them.
     */
    fun glance(ctx: Context, f: Formatter, on: Boolean, fahrenheit: Boolean, fc: Forecast?, now: Instant, zone: ZoneId,
               prayers: List<Pair<Prayer, Instant>>, place: String?, lat: Double, lon: Double): Glance {
        if (!on) return Glance(State.OFF, null, title = ctx.getString(R.string.wg_off_title), action = ctx.getString(R.string.wg_off_action))
        if (fc == null || fc.hourly.size == 0 || (!lat.isNaN() && !WatchWeather.near(fc.latitude, fc.longitude, lat, lon)))
            return Glance(State.WAITING, place, title = ctx.getString(R.string.wg_wait_title), action = ctx.getString(R.string.wg_wait_action))
        val updated = ctx.getString(R.string.wx_updated, updatedAt(f, fc.fetchedAt, now, zone))
        if (!fc.covers(now) || now.epochSecond - fc.fetchedAt > OLD_SECONDS)
            return Glance(State.OLD, place, kind = SkyKind.CLOUDY, title = ctx.getString(R.string.wg_old_title), action = updated)
        val r = WeatherReading(fc, now, zone, prayers)
        fun deg(c: Float) = degrees(f, c, fahrenheit)
        val last = fc.hourly.time[fc.hourly.size - 1]
        val cols = prayers.filter { it.second > now && it.second.epochSecond <= last }.take(5).map { (p, at) ->
            val rain = r.rainChanceAt(at).takeIf { !it.isNaN() }?.roundToInt()?.takeIf { it >= RAIN_FROM }
            Col(p, at, f.prayerName(p, at.atZone(zone).toLocalDate()), f.timeAt(at, zone), deg(r.temperatureAt(at)), r.kindAt(at), r.isNight(at),
                rain?.let { f.percent(it) })
        }
        val night = r.isNight(now)
        val kind = r.kindNow
        val hl = if (r.high.isNaN() || r.low.isNaN()) null else ctx.getString(R.string.wg_high_low, deg(r.high), deg(r.low))
        return Glance(State.ON, place, deg(r.temperature), kind, night, ctx.getString(kindRes(kind, night)), hl,
            hl?.let { deg(r.high) }, hl?.let { deg(r.low) }, cols, updated)
    }

    /** "31°", "−3°", in the digits chosen (below zero held left to right, ltrFigure: in Arabic "3°−"). */
    fun degrees(f: Formatter, celsius: Float, fahrenheit: Boolean): String =
        if (celsius.isNaN()) "–" else WatchWeather.degrees(celsius, fahrenheit).let { d -> if (d < 0) com.noor.app.util.ltrFigure("−" + f.number(kotlin.math.abs(d)) + "°") else f.withDegree(f.number(d)) }

    /** When the forecast was fetched: its time today, or its weekday and time on another day. */
    fun updatedAt(f: Formatter, fetchedAt: Long, now: Instant, zone: ZoneId): String {
        val at = Instant.ofEpochSecond(fetchedAt)
        val time = f.timeAt(at, zone)
        val day = at.atZone(zone).toLocalDate()
        return if (day == now.atZone(zone).toLocalDate()) time else f.weekdayShort(day.dayOfWeek) + " " + time
    }

    fun kindRes(k: SkyKind, night: Boolean): Int = when (k) {
        SkyKind.CLEAR -> if (night) R.string.wx_k_clear_night else R.string.wx_k_clear_day
        SkyKind.PARTLY -> R.string.wx_k_partly; SkyKind.MOSTLY -> R.string.wx_k_mostly; SkyKind.CLOUDY -> R.string.wx_k_cloudy
        SkyKind.FOG -> R.string.wx_k_fog; SkyKind.HAZE -> R.string.wx_k_haze; SkyKind.DRIZZLE -> R.string.wx_k_drizzle
        SkyKind.RAIN -> R.string.wx_k_rain; SkyKind.SHOWERS -> R.string.wx_k_showers; SkyKind.SNOW -> R.string.wx_k_snow
        SkyKind.THUNDER -> R.string.wx_k_thunder; SkyKind.SUNRISE -> R.string.wx_sunrise; SkyKind.SUNSET -> R.string.wx_sunset
    }

    /** Where a tap leads: the weather page; with the switch off, the switch (Settings → Home scenery). */
    fun tap(r: WidgetCtx): WidgetTap = if (r.s.realWeather) WidgetTap.WEATHER else WidgetTap.WEATHER_SETTINGS

    /** What a screen reader says of it. */
    fun describe(r: WidgetCtx): String {
        val g = glance(r)
        val comma = r.f.listComma // (22 Dec 2026) The language's comma: Urdu's is «، » too
        if (g.state != State.ON) return listOfNotNull(g.place, g.title, g.action).joinToString(comma)
        val parts = ArrayList<String>()
        parts += if (g.place != null) r.ctx.getString(R.string.wg_cd_now, g.place, g.temp, g.condition) else r.ctx.getString(R.string.wg_cd_now_noplace, g.temp, g.condition)
        if (g.high != null && g.low != null) parts += r.ctx.getString(R.string.wg_cd_hl, g.high, g.low)
        g.next?.let { c -> parts += r.ctx.hourString(R.string.wg_cd_prayer, c.name, c.time, c.temp) + (c.rain?.let { comma + r.ctx.getString(R.string.wg_cd_rain, it) } ?: "") }
        g.updated?.let { parts += it }
        return parts.joinToString(". ")
    }

    /**
     * The editor's choices for this widget ([WidgetOffers.offer]): its look (background, colours, text size), its
     * language; its digits and clock where it writes numbers; the accent where it marks the next prayer. Nothing of the
     * prayers' widgets' content, and not the tap (it always opens the weather, or the switch).
     */
    fun offer(c: WidgetControl, o: WidgetOptions, f: WidgetFacts, general: () -> Offer): Offer = when (c) {
        WidgetControl.BACKGROUND, WidgetControl.TEXT_COLOR, WidgetControl.LANGUAGE, WidgetControl.SKY_LIGHT, WidgetControl.COLOR1,
        WidgetControl.COLOR2, WidgetControl.OPACITY, WidgetControl.TEXT_SIZE -> general()
        WidgetControl.DIGITS, WidgetControl.TIME_FORMAT -> if (f.weatherNumbers) Offer.Yes else Offer.No
        WidgetControl.ACCENT -> if (f.weatherAccent && f.backAccent) Offer.Yes else Offer.No
        else -> Offer.No
    }

    /** The smallest text of each layout at its base size (dp): [WidgetRender.legibleFrom]. */
    fun smallest(layout: WidgetLayout): Float = WeatherDesigns.SMALLEST
}

/**
 * (0.36 glance) The Weather widget's compositions, one per layout, on [d]'s surface: the temperature large, the sign of
 * the sky, the condition, the day's high and low, the next prayer with its forecast ("Asr 3:21 PM · 33°"; the Wide layout
 * the next five prayers as columns, the weather told through the day's prayers), and when the forecast was fetched.
 * Other states (switch off, no forecast yet, an old one) write what they are and what to do. Like every Minhad widget,
 * the same things at every size, spread into the widget's proportions; text never under 11 dp where the layout reads.
 */
internal class WeatherDesigns(private val d: WidgetDesigns) {
    private val r = d.r
    private val sheet = d.sheet
    private val W = sheet.wDp
    private val H = sheet.hDp
    private val gx = W / d.baseW
    private val gy = H / d.baseH
    /** How much the text grows with the widget: with its area, never more than its width allows (a tall widget keeps its lines). */
    private fun grow(cap: Float) = minOf(cap, sqrt(gx * gy), maxOf(1f, gx))
    /** The middle line of the short layouts: their own (as at their base size) in a widget made taller, so they keep to its top. */
    private val cy get() = minOf(H, d.baseH) / 2
    private val k = maxOf(d.minK, r.o.textScaleFactor * r.ctx.resources.configuration.fontScale.coerceIn(0.85f, 1.15f))
    /** The scale the surface is shown at. */
    private val shownAt = sheet.density / r.density
    /**
     * The smallest text here (dp of the surface): 11 dp as shown where the layout reads at this scale; where it is shown
     * smaller than that (a widget made too small for it) its own sizes, as the other widgets do ([WidgetRender.legibleFrom]).
     */
    private var floor = 11f
    /** The text scale under which the smallest text ([SMALLEST] at scale 1) would go under [floor]. */
    private var tMin = 1f
    private val light = d.looks.light
    private val ink = d.ink
    private val sec = d.sec
    private val ter = d.ter
    private val accent = d.looks.accentOnBack
    val g: WeatherWidgets.Glance = WeatherWidgets.glance(r)

    fun draw(layout: WidgetLayout) {
        floor = 11f / maxOf(shownAt, WidgetRender.legibleFrom(WidgetKind.WEATHER, layout))
        tMin = floor / SMALLEST
        if (g.state != WeatherWidgets.State.ON) { message(layout == WidgetLayout.COMPACT || layout == WidgetLayout.BANNER); return }
        when (layout) {
            WidgetLayout.WIDE -> wide()
            WidgetLayout.BANNER -> banner()
            WidgetLayout.COMPACT -> compact()
            else -> square()
        }
    }

    // ---- Parts ----

    private fun ln(text: String, size: Float, weight: Weight, color: Int) = d.line(d.run(text, size, weight, color))
    /** [l] made to fit [w]: never under [atLeast] where it can be helped, smaller only where it cannot (a widget far too small). */
    private fun fitTo(l: Line, w: Float, atLeast: Float = floor): Line = d.fit(l, w, atLeast) ?: d.fit(l, maxOf(1f, w), 0f) ?: l
    private fun wOf(l: Line) = sheet.width(l)

    /**
     * (25 December 2026) The place's name at [size] in [w]: smaller where it is too long, but never under [floor]; then it ends
     * in "…", cut between whole letters. ("Umm Suqeim Second" was written at 10.6 dp, a longer name as small as it took.)
     */
    private fun placeIn(name: String, size: Float, w: Float): Line {
        d.fit(ln(name, size, Weight.SEMIBOLD, ink), w, floor)?.let { return it }
        // Measured at [floor] itself: letters this small run a little narrower than large ones made smaller.
        ln(name, floor, Weight.SEMIBOLD, ink).let { if (wOf(it) <= w) return it }
        val letters = java.text.BreakIterator.getCharacterInstance().apply { setText(name) }
        var end = letters.last()
        while (end > 0) {
            val l = ln(name.substring(0, end).trimEnd(' ', ',', '،', '-') + "…", floor, Weight.SEMIBOLD, ink)
            if (wOf(l) <= w) return l
            end = letters.previous()
        }
        return ln("…", floor, Weight.SEMIBOLD, ink)
    }

    /** The width of the sign beside the place's name in [room], [gap] apart: [size], or as much as a quarter less where the name needs it. */
    private fun signBeside(name: String?, size: Float, room: Float, gap: Float): Float =
        if (name == null) size else (room - gap - wOf(ln(name, floor, Weight.SEMIBOLD, ink)) * 1.01f).coerceIn(size * 0.75f, size)

    /** The sign of the sky (drawn inside the block being made). */
    private fun sign(kind: SkyKind, night: Boolean, x: Float, top: Float, size: Float, alpha: Float = 1f) {
        sheet.shape(x, top, size, size, role = "wx_sign") { c, b -> WeatherSignArt.draw(c, kind, night, b, light, sheet.density, alpha) }
    }

    /** "Asr 3:21 PM · 33°": the name in the accent, its time quieter, the temperature (and [rain], its chance of rain). */
    private fun prayerLine(c: WeatherWidgets.Col, size: Float, rain: Boolean): Line {
        val gap = size * 0.3f
        val runs = arrayListOf(Run(c.name, size, Weight.MEDIUM, accent), Run(c.time, size, Weight.REGULAR, sec, gap),
            Run("·", size, Weight.REGULAR, ter, gap), Run(c.temp, size, Weight.MEDIUM, ink, gap))
        if (rain) c.rain?.let { runs += Run(it, size, Weight.REGULAR, sec, gap) }
        return Line(runs, sheet.rtl)
    }

    /** Baselines of lines of [sizes] stacked up from [bottom] (the last line's foot), top first. */
    private fun upFrom(bottom: Float, sizes: List<Float>): List<Float> = downFrom(bottom - stackH(sizes), sizes)

    /** Baselines of lines of [sizes] stacked down from [top]. */
    private fun downFrom(top: Float, sizes: List<Float>): List<Float> {
        val out = ArrayList<Float>()
        var y = top + sizes.first() * 0.95f
        for (i in sizes.indices) {
            out += y
            if (i + 1 < sizes.size) y += sizes[i] * 0.36f + sizes[i + 1] * 0.95f
        }
        return out
    }

    /** The height of a stack of lines (the first's ascent to the last's descent). */
    private fun stackH(sizes: List<Float>): Float = if (sizes.isEmpty()) 0f else sizes.first() * 0.95f + sizes.zipWithNext { a, b -> a * 0.36f + b * 0.95f }.sum() + sizes.last() * 0.3f

    /** The text scale [t0], smaller only so that what is stacked fits [room] ([need]: its height at scale 1); never under [tMin]. */
    private fun fitScale(t0: Float, room: Float, need: Float): Float = if (need <= 0f) t0 else maxOf(tMin, minOf(t0, room / need))

    /** The large temperature's height above its baseline (its digits' cap height and a little). */
    private fun capH(size: Float) = size * 0.74f

    /** Writes [lines] from [x] in a box [w] wide on [ys]. */
    private fun write(lines: List<Pair<Line, String>>, x: Float, w: Float, ys: List<Float>, align: Align) =
        lines.forEachIndexed { i, (l, role) -> sheet.text(l, x, ys[i], w, align, role) }

    // ---- The layouts ----

    /**
     * Square (176×176), the classic: the place and the temperature large at the top, the sign at the top's end; at the
     * foot the condition, high and low, the next prayer's forecast and when it was fetched.
     */
    private fun square() {
        val p = 14f
        val foot = listOfNotNull(13f, g.highLow?.let { 12f }, g.next?.let { 12f }, g.updated?.let { SMALLEST })
        val headNeed = (if (g.place != null) 13f * 1.3f else 0f) + capH(52f)
        val t = fitScale(k * grow(1.3f), H - 2 * p - 6f, stackH(foot) + headNeed)
        val sz = signBeside(g.place, 36f * t, W - 2 * p, 6f)
        val topW = W - 2 * p - sz - 6f
        sheet.block {
            sign(g.kind, g.night, W - p - sz, p, sz)
            var y = p
            g.place?.let { pl ->
                val l = placeIn(pl, 13f * t, topW)
                val drawn = sheet.text(l, p, y + l.maxSize * 0.95f, topW, Align.START, "wx_place")
                y = maxOf(y + 13f * t * 1.3f, drawn.bottom + NAME_GAP)
            }
            val tl = fitTo(ln(g.temp, 52f * t, Weight.REGULAR, ink), topW, 20f)
            sheet.text(tl, p, y + capH(tl.maxSize), topW, Align.START, "wx_temp")
        }
        val w = W - 2 * p
        val lines = ArrayList<Pair<Line, String>>()
        lines += fitTo(ln(g.condition, 13f * t, Weight.MEDIUM, ink), w) to "wx_condition"
        g.highLow?.let { lines += fitTo(ln(it, 12f * t, Weight.REGULAR, sec), w) to "wx_highlow" }
        g.next?.let { lines += fitTo(prayerLine(it, 12f * t, rain = false), w) to "wx_prayer" }
        g.updated?.let { lines += fitTo(ln(it, SMALLEST * t, Weight.REGULAR, ter), w) to "wx_updated" }
        sheet.block { write(lines, p, w, upFrom(H - p, lines.map { it.first.maxSize }), Align.START) }
    }

    /**
     * Wide (360×176): the place and the temperature at the start; the sign and the condition, high and low and the time
     * fetched at the end; under them the next five prayers as columns, each with its time, its sky and its temperature
     * (and its chance of rain, where there is one).
     */
    private fun wide() {
        val p = 14f
        val endSizes = listOfNotNull(13f, g.highLow?.let { 12f }, g.updated?.let { SMALLEST })
        val startNeed = (if (g.place != null) 13f * 1.3f else 0f) + capH(46f) + 4f
        val colNeed = if (g.cols.isEmpty()) 0f else stackH(listOf(12f, SMALLEST)) + 4f + 24f + 4f + 14f * 1.25f
        val t = fitScale(k * grow(1.25f), H - 2 * p - 8f, maxOf(startNeed, stackH(endSizes) + 4f) + colNeed)
        val half = (W - 2 * p) / 2
        // The start: the place, the temperature.
        var headBottom = 0f
        sheet.block {
            var y = p
            g.place?.let { pl ->
                val l = placeIn(pl, 13f * t, half)
                val drawn = sheet.text(l, p, y + l.maxSize * 0.95f, half, Align.START, "wx_place")
                y = maxOf(y + 13f * t * 1.3f, drawn.bottom + NAME_GAP)
            }
            val tl = fitTo(ln(g.temp, 46f * t, Weight.REGULAR, ink), half, 20f)
            sheet.text(tl, p, y + capH(tl.maxSize), half, Align.START, "wx_temp")
            headBottom = y + capH(tl.maxSize) + 4f * t
        }
        // The end: the sign before the condition, then high and low, then the time fetched.
        val sz = 22f * t
        val cl = fitTo(ln(g.condition, 13f * t, Weight.MEDIUM, ink), half - sz - 6f * t)
        val cw = wOf(cl)
        val lines = ArrayList<Pair<Line, String>>()
        g.highLow?.let { lines += fitTo(ln(it, 12f * t, Weight.REGULAR, sec), half) to "wx_highlow" }
        g.updated?.let { lines += fitTo(ln(it, SMALLEST * t, Weight.REGULAR, ter), half) to "wx_updated" }
        val first = p + maxOf(cl.maxSize * 0.95f, sz / 2 + cl.maxSize * 0.36f)
        val ys = downFrom(first - cl.maxSize * 0.95f, listOf(cl.maxSize) + lines.map { it.first.maxSize })
        sheet.block {
            sign(g.kind, g.night, W - p - cw - 6f * t - sz, ys[0] - cl.maxSize * 0.36f - sz / 2, sz)
            sheet.text(cl, W - p - cw, ys[0], cw, Align.END, "wx_condition")
            write(lines, p + half, half, ys.drop(1), Align.END)
        }
        headBottom = maxOf(headBottom, ys.last() + (lines.lastOrNull()?.first?.maxSize ?: cl.maxSize) * 0.3f)
        // The prayers ahead, as columns.
        if (g.cols.isEmpty()) return
        val n = g.cols.size
        val cw0 = (W - 2 * p) / n
        val nameS = 12f * t; val timeS = SMALLEST * t; val signS = 24f * t; val tempS = 14f * t
        val top = maxOf(headBottom + 6f * t, H - p - colNeed * t)
        val yName = top + nameS * 0.95f
        val yTime = yName + nameS * 0.36f + timeS * 0.95f
        val signTop = yTime + timeS * 0.3f + 4f * t
        val yTemp = signTop + signS + 4f * t + tempS * 0.95f
        val inner = cw0 - 4f
        sheet.block {
            g.cols.forEachIndexed { i, c ->
                val x = p + cw0 * i
                sign(c.kind, c.night, x + (cw0 - signS) / 2, signTop, signS)
                sheet.text(fitTo(ln(c.name, nameS, Weight.MEDIUM, if (i == 0) accent else ink), inner), x + 2f, yName, inner, Align.CENTER, "wx_col_name$i")
                sheet.text(fitTo(ln(c.time, timeS, Weight.REGULAR, sec), inner), x + 2f, yTime, inner, Align.CENTER, "wx_col_time$i")
                val tempLine = if (c.rain != null) Line(listOf(Run(c.temp, tempS, Weight.MEDIUM, ink), Run(c.rain, maxOf(floor, tempS * 0.8f), Weight.REGULAR, sec, tempS * 0.25f)), sheet.rtl)
                    else ln(c.temp, tempS, Weight.MEDIUM, ink)
                sheet.text(fitTo(tempLine, inner), x + 2f, yTemp, inner, Align.CENTER, "wx_col_temp$i")
            }
        }
    }

    /**
     * Banner (360×84): the sign and the temperature at the start; the condition, high and low and the time fetched in
     * the middle; the next prayer and its forecast (with its chance of rain) at the end.
     */
    private fun banner() {
        val p = 12f
        val mid = listOfNotNull(14f, g.highLow?.let { 12f }, g.updated?.let { SMALLEST })
        val t = fitScale(k * grow(1.25f), H - 2 * p, stackH(mid))
        val sz = minOf(H - 2 * p, 44f * t)
        val tl = fitTo(ln(g.temp, 40f * t, Weight.REGULAR, ink), W * 0.22f, 20f)
        val tx = p + sz + 6f * t
        val tw = wOf(tl)
        sheet.block {
            sign(g.kind, g.night, p, cy - sz / 2, sz)
            sheet.text(tl, tx, cy + capH(tl.maxSize) / 2, tw, Align.START, "wx_temp")
        }
        // The end: the next prayer, its forecast under it.
        val endCap = W * 0.3f
        val c = g.next
        val nameLine = c?.let { fitTo(Line(listOf(Run(it.name, 13f * t, Weight.MEDIUM, accent), Run(it.time, 13f * t, Weight.REGULAR, sec, 13f * t * 0.3f)), sheet.rtl), endCap) }
        val fcLine = c?.let { fitTo(if (it.rain != null) Line(listOf(Run(it.temp, 15f * t, Weight.MEDIUM, ink), Run(it.rain, 12f * t, Weight.REGULAR, sec, 15f * t * 0.3f)), sheet.rtl)
            else ln(it.temp, 15f * t, Weight.MEDIUM, ink), endCap) }
        val endW = maxOf(nameLine?.let(::wOf) ?: 0f, fcLine?.let(::wOf) ?: 0f)
        if (nameLine != null && fcLine != null) {
            val sizes = listOf(nameLine.maxSize, fcLine.maxSize)
            val ys = downFrom(cy - stackH(sizes) / 2, sizes)
            sheet.block {
                sheet.text(nameLine, W - p - endW, ys[0], endW, Align.END, "wx_prayer")
                sheet.text(fcLine, W - p - endW, ys[1], endW, Align.END, "wx_prayer_temp")
            }
        }
        // The middle.
        val mx = tx + tw + 14f * t
        val mw = maxOf(20f, W - p - endW - (if (endW > 0f) 14f * t else 0f) - mx)
        val lines = ArrayList<Pair<Line, String>>()
        lines += fitTo(ln(g.condition, 14f * t, Weight.MEDIUM, ink), mw) to "wx_condition"
        g.highLow?.let { lines += fitTo(ln(it, 12f * t, Weight.REGULAR, sec), mw) to "wx_highlow" }
        g.updated?.let { lines += fitTo(ln(it, SMALLEST * t, Weight.REGULAR, ter), mw) to "wx_updated" }
        val sizes = lines.map { it.first.maxSize }
        sheet.block { write(lines, mx, mw, downFrom(cy - stackH(sizes) / 2, sizes), Align.START) }
    }

    /**
     * Compact (176×84): the sign and the temperature at the start, the condition and high and low at the end; at the
     * foot the next prayer's forecast (or, with none, the time fetched).
     */
    private fun compact() {
        val p = 11f
        val t = fitScale(k * grow(1.25f), H - 2 * p - 4f, 24f + stackH(listOf(12f)))
        val sz = 22f * t
        val tl = fitTo(ln(g.temp, 28f * t, Weight.REGULAR, ink), W * 0.35f, 18f)
        val tx = p + sz + 4f * t
        val tw = wOf(tl)
        sheet.block {
            sign(g.kind, g.night, p, p, sz)
            sheet.text(tl, tx, p + sz / 2 + capH(tl.maxSize) / 2, tw, Align.START, "wx_temp")
        }
        val ew = maxOf(20f, W - p - (tx + tw + 6f * t))
        val lines = ArrayList<Pair<Line, String>>()
        lines += fitTo(ln(g.condition, 12f * t, Weight.MEDIUM, ink), ew) to "wx_condition"
        g.highLow?.let { lines += fitTo(ln(it, SMALLEST * t, Weight.REGULAR, sec), ew) to "wx_highlow" }
        val sizes = lines.map { it.first.maxSize }
        sheet.block { write(lines, W - p - ew, ew, downFrom(p + maxOf(0f, (sz - stackH(sizes)) / 2), sizes), Align.END) }
        val fw = W - 2 * p
        val next = g.next
        val foot = if (next != null) fitTo(prayerLine(next, 12f * t, rain = false), fw) to "wx_prayer"
            else g.updated?.let { fitTo(ln(it, SMALLEST * t, Weight.REGULAR, ter), fw) to "wx_updated" }
        if (foot != null) sheet.block { sheet.text(foot.first, p, H - p - foot.first.maxSize * 0.3f, fw, Align.START, foot.second) }
    }

    /**
     * A state other than the weather (the switch off, no forecast yet, an old one): what it is and what to do, and a sign
     * quieter than the weather's. In the short layouts ([short]) the sign at the start and the words beside it; in the
     * others the place and the sign at the top, the words at the foot. A sentence too long for one line is written on
     * two, split where it was chosen at the layout's own size (so the same lines at every size).
     */
    private fun message(short: Boolean) {
        val p = if (short) 12f else 14f
        val title = g.title ?: return
        val alpha = if (g.state == WeatherWidgets.State.OFF) 0.5f else 0.75f
        val titleS = 14f; val actS = 12f
        val signBase = if (short) 30f else 34f
        // Where the words go at the layout's own size, to choose the lines.
        val baseWords = if (short) d.baseW - 2 * p - signBase - 8f else d.baseW - 2 * p
        val titles = split(title, titleS, Weight.SEMIBOLD, baseWords)
        val actions = g.action?.let { split(it, actS, Weight.REGULAR, baseWords) } ?: emptyList()
        val sizes = titles.map { titleS } + actions.map { actS }
        val head = if (!short && g.place != null) 13f * 1.3f else 0f
        val t = fitScale(k * grow(1.25f), H - 2 * p - (if (short) 0f else signBase * 0.6f), stackH(sizes) + head)
        val sz = if (short) signBase * t else signBeside(g.place, signBase * t, W - 2 * p, 8f)
        val lines = titles.mapIndexed { i, s -> ln(s, titleS * t, Weight.SEMIBOLD, ink) to (if (i == 0) "wx_title" else "wx_title$i") } +
            actions.mapIndexed { i, s -> ln(s, actS * t, Weight.REGULAR, sec) to (if (i == 0) "wx_action" else "wx_action$i") }
        if (short) {
            val w = W - 2 * p - sz - 8f * t
            val fitted = lines.map { (l, role) -> fitTo(l, w) to role }
            val fs = fitted.map { it.first.maxSize }
            sheet.block {
                sign(g.kind, g.night, p, cy - sz / 2, sz, alpha)
                write(fitted, p + sz + 8f * t, w, downFrom(cy - stackH(fs) / 2, fs), Align.START)
            }
            return
        }
        sheet.block {
            sign(g.kind, g.night, W - p - sz, p, sz, alpha)
            g.place?.let { pl ->
                val topW = W - 2 * p - sz - 8f
                val l = placeIn(pl, 13f * t, topW)
                sheet.text(l, p, p + l.maxSize * 0.95f, topW, Align.START, "wx_place")
            }
        }
        val w = W - 2 * p
        val fitted = lines.map { (l, role) -> fitTo(l, w) to role }
        sheet.block { write(fitted, p, w, upFrom(H - p, fitted.map { it.first.maxSize }), Align.START) }
    }

    /** [text] on one line where it fits [w] at [size], else on two, split between words where the longer is shortest. */
    private fun split(text: String, size: Float, weight: Weight, w: Float): List<String> {
        if (wOf(ln(text, size, weight, ink)) <= w) return listOf(text)
        val words = text.split(' ').filter { it.isNotEmpty() }
        if (words.size < 2) return listOf(text)
        return (1 until words.size).map { i -> listOf(words.take(i).joinToString(" "), words.drop(i).joinToString(" ")) }
            .minByOrNull { parts -> parts.maxOf { wOf(ln(it, size, weight, ink)) } }!!
    }

    companion object {
        /** The smallest text at scale 1 (dp): the time fetched, high and low in the 2×1, the prayers' times in the columns. */
        const val SMALLEST = 11.5f

        /** (25 December 2026) The air under what the place's name draws: the dots of "دبي" stood on the degree sign. */
        const val NAME_GAP = 2.5f
    }
}

/**
 * (0.36 glance) The weather page's signs ([com.noor.app.ui.weather.WeatherSign], the same drawings) on a widget's canvas:
 * drawn once into a picture of their own, and on a light background over a soft shadow, so white clouds and the Moon
 * keep their shape on white.
 */
internal object WeatherSignArt {
    fun draw(c: Canvas, kind: SkyKind, night: Boolean, box: RectF, light: Boolean, density: Float, alpha: Float = 1f) {
        val px = maxOf(2, (box.width() * density).roundToInt())
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = androidx.compose.ui.graphics.Canvas(Canvas(bmp))
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(px.toFloat(), px.toFloat())) {
            scale(px / 32f, px / 32f, Offset.Zero) { drawSign(kind, night) }
        }
        val a = (255 * alpha).roundToInt().coerceIn(0, 255)
        if (light) runCatching {
            val off = IntArray(2)
            val shadow = bmp.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(maxOf(1f, px * 0.045f), BlurMaskFilter.Blur.NORMAL) }, off)
            val sp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { color = 0x000E1A2B; this.alpha = (a * 0.42f).roundToInt() }
            val s = box.width() / px
            c.drawBitmap(shadow, null, RectF(box.left + off[0] * s, box.top + off[1] * s + box.height() * 0.03f, box.left + (off[0] + shadow.width) * s,
                box.top + (off[1] + shadow.height) * s + box.height() * 0.03f), sp)
            shadow.recycle()
        }
        c.drawBitmap(bmp, null, box, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { this.alpha = a })
        bmp.recycle()
    }
}
