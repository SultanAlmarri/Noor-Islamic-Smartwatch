package com.noor.app.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.moon.FindMoonSection
import com.noor.app.ui.moon.MoonPicture
import com.noor.app.ui.moon.MoonScrubber
import com.noor.app.ui.moon.MoonSkyEvents
import com.noor.app.ui.moon.MoonTimeline
import com.noor.app.ui.moon.MoonTravel
import com.noor.app.ui.moon.moonDrag
import com.noor.app.ui.moon.MoonPictures
import com.noor.app.ui.moon.PHASES
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonOrbit
import com.noor.prayer.astro.MoonState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * (Round 13) The Moon's page (the owner, 9 December: "especially the moon one ... this does not look like a world-class
 * app"), after Apple's Moon page (iOS 17: a large Moon, its illumination, rise and set, the next full moon, its distance,
 * a month's calendar of phases, and what each figure means), all from Minhad's own ephemeris ([Moon], tested against
 * JPL's DE421; [MoonOrbit]): the Moon large, lit and tilted as it is seen from the place (its lit side where it is in the
 * southern hemisphere too); its phase, how much is lit, waxing or waning, and the Hijri date; moonrise, moonset, its age
 * and the next full and new moons; its real height through the day as a chart (like the Sun's); the coming phases as
 * Minhad's own pictures; the month's calendar of phases (a day opens it); how far it is between its closest and its
 * farthest; and the way to find it in the sky (the Moon page's compass). Nothing about sighting the crescent.
 */
internal class MoonDay(
    val moment: Instant, val state: MoonState, val rise: Instant?, val set: Instant?, val ageDays: Double,
    val phases: List<Pair<Int, Instant>>, val phaseStates: List<MoonState>, val distanceKm: Double,
    val nextPerigee: MoonOrbit.Apsis, val nextApogee: MoonOrbit.Apsis, val prevPerigee: MoonOrbit.Apsis, val prevApogee: MoonOrbit.Apsis,
    val chart: ChartData,
) {
    companion object {
        fun of(day: LocalDate, today: Boolean, now: Instant, zone: ZoneId, point: GeoPoint, sp: Spec): MoonDay {
            val moment = if (today) now else MoonOrbit.highest(day, zone, point).first
            val t = moment.epochSecond.toDouble()
            val state = Moon.at(moment, point)
            val (rise, set) = Moon.riseSet(day, zone, point)
            val age = (t - Moon.previousPhase(t, Moon.NEW)) / 86400.0
            val phases = (0..3).map { k -> k to Instant.ofEpochMilli((Moon.nextPhase(t, k) * 1000).toLong()) }.sortedBy { it.second }
            // (Each coming phase as it looks when it stands highest that day: at the phase's instant it may be below the
            // horizon and drawn lit from underneath.)
            val phaseStates = phases.map { (_, at) -> Moon.at(MoonOrbit.highest(at.atZone(zone).toLocalDate(), zone, point).first, point) }
            val start = day.atStartOfDay(zone).toEpochSecond(); val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
            return MoonDay(moment, state, rise, set, age, phases, phaseStates, MoonOrbit.distanceKm(t),
                MoonOrbit.next(t, true), MoonOrbit.next(t, false), MoonOrbit.previous(t, true), MoonOrbit.previous(t, false), chartData(sp, start, end))
        }
    }
}

/** A month of phases for the calendar: each day's lit share and whether it waxes, and the principal phases' days. */
internal class MoonMonth(val month: YearMonth, val lit: FloatArray, val waxing: BooleanArray, val principal: Map<Int, Int>) {
    companion object {
        fun of(month: YearMonth, zone: ZoneId, point: GeoPoint): MoonMonth {
            val n = month.lengthOfMonth()
            val lit = FloatArray(n); val wax = BooleanArray(n)
            for (d in 1..n) {
                // (At nine in the evening: the Moon as the night shows it.)
                val s = Moon.at(month.atDay(d).atTime(21, 0).atZone(zone).toInstant(), point)
                lit[d - 1] = s.illuminated.toFloat(); wax[d - 1] = s.waxing
            }
            val principal = HashMap<Int, Int>()
            val a = month.atDay(1).atStartOfDay(zone).toEpochSecond().toDouble() - 3600.0
            val b = month.plusMonths(1).atDay(1).atStartOfDay(zone).toEpochSecond().toDouble()
            for (k in 0..3) {
                var t = Moon.nextPhase(a, k)
                // (Night hunt, 25 December 2026) Only this month's: a phase in the hour before it (looked for from there) is the
                // month before's, and was marked on this month's day of the same number.
                while (t < b) {
                    val on = Instant.ofEpochSecond(t.toLong()).atZone(zone).toLocalDate()
                    if (YearMonth.from(on) == month) principal[on.dayOfMonth] = k
                    t = Moon.nextPhase(t + 86400.0, k)
                }
            }
            return MoonMonth(month, lit, wax, principal)
        }
    }
}

/** A value worked out off the main thread (the ephemeris: a moonrise is a few hundred positions), at once in renders. */
@Composable
internal fun <T> offMain(vararg keys: Any?, compute: () -> T): T? {
    if (com.noor.app.ui.today.SkyCompute.synchronous) return remember(*keys) { compute() }
    val v by produceState<T?>(null, *keys) { value = withContext(Dispatchers.Default) { compute() } }
    return v
}

@Composable
internal fun MoonBody(day: LocalDate, r: WeatherReading, units: WxUnits, point: GeoPoint, hijriAdjust: Int, onDay: (LocalDate) -> Unit, onFind: (() -> Unit)?, previewSel: Float?) {
    val f = units.f; val zone = r.zone
    val isToday = day == r.today
    val sp = specOf(Detail.MOON, r, units, point)
    val info = offMain(day, point, zone, if (isToday) r.now.epochSecond / 300 else 0L) { MoonDay.of(day, isToday, r.now, zone, point, sp) }
    if (info == null) { Spacer(Modifier.height(640.dp)); return }
    var sel by remember(day) { mutableStateOf(previewSel) }
    // (The owner, 10 Dec 2026: "I can't interact with the moon ... why is it when I click on find the moon, you just take
    // me to the old section?") The Moon page's travel through the month, here: a finger drags the Moon (or the scrubber
    // under it) back and forth through the days and phases; letting go rests on a day, and "Now" comes back.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val travel = remember(day, point) { MoonTravel(scope) }
    val timeline = offMain(info.moment.epochSecond / 1800, point, zone) { MoonTimeline.build(info.moment, zone, point, MoonTimeline.PAGE_DAYS) }
    androidx.compose.runtime.SideEffect { if (timeline != null && travel.timeline !== timeline) travel.timeline = timeline }
    val sizePx = with(LocalDensity.current) { 280.dp.roundToPx() }
    val assets = LocalContext.current.assets
    val pictures = remember(sizePx) { MoonPictures(assets, sizePx) }
    com.noor.app.ui.moon.PicturesAhead(travel, pictures, dark = true)
    // (December 2026) What follows the moment shown is composed by itself (the Moon and its words, the figures' card): a
    // finger travelling through the month composes them again at each stop, never the chart, the calendar or the rest.
    MoonBodyHeader(travel, info, isToday, units, point, zone, hijriAdjust, pictures, rtl)

    // Where to look for it now: the compass, here on the page (it was a page of its own).
    if (isToday) {
        val events = offMain(r.now.epochSecond / 60, point) { MoonSkyEvents.of(Instant.ofEpochSecond(r.now.epochSecond / 60 * 60), point) }
        val offNow = !travel.atNow
        NoorTheme(ThemeMode.DARK) {
            FindMoonSection(info.state, events, point, zone, r.now, f, null, offNow = offNow, onBackToNow = { travel.backToNow() }, travelling = { travel.moving })
        }
    }

    MoonFacts(travel, info, units, day, zone)

    // Its height through the day, as the Sun's: moonrise and moonset on the horizon.
    DetailCard {
        Text(stringResource(R.string.wx_c_moon), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = Value)
        Spacer(Modifier.height(4.dp))
        val events = listOfNotNull(info.rise?.let { ChartEvent(it.epochSecond, true) }, info.set?.let { ChartEvent(it.epochSecond, false) })
        DayChart(sp, info.chart, day, r, units, sel, { sel = it }, events = events)
        val read = sel?.let { fr ->
            val t = info.chart.start + (fr * (info.chart.end - info.chart.start)).toLong()
            val a = sp.series[0].v(t)
            units.time(Instant.ofEpochSecond(t), zone) + " · " + if (a > 0f) stringResource(R.string.wx_moon_up_deg, f.number(a.roundToInt())) else stringResource(R.string.wx_moon_below)
        }
        Text(read ?: stringResource(R.string.wx_d_slide), style = TextStyle(fontSize = if (read != null) 14.sp else 12.sp, fontWeight = if (read != null) FontWeight.SemiBold else FontWeight.Normal).merge(Tabular),
            color = if (read != null) Value else Label.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp))
    }

    // The coming phases, as Minhad draws the Moon.
    val smallPx = with(LocalDensity.current) { 44.dp.roundToPx() }
    val small = remember(smallPx) { MoonPictures(assets, smallPx) }
    DetailCard {
        CardLabel(stringResource(R.string.wx_moon_next))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            info.phases.forEachIndexed { i, (k, t) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    NoorTheme(ThemeMode.DARK) { MoonPicture(info.phaseStates[i], small, false, Modifier.size(44.dp)) }
                    Spacer(Modifier.height(6.dp))
                    // (Polish hunt) Three lines with large text: at 2.0 "First Quarter" lost "Quarter" in a quarter of the row.
                    // (Polish hunt, 16 December 2026) Growing up to 1.3 and no further: a quarter of the row is a fixed column
                    // under a fixed picture, and at 2.0 "Quarter" broke inside the word.
                    val grow = com.noor.app.ui.components.limitedGrowth(1.3f)
                    Text(stringResource(PHASES[2 * k]), style = TextStyle(fontSize = (11.5f * grow).sp, lineHeight = (14 * grow).sp), color = Label, maxLines = 3, textAlign = TextAlign.Center)
                    // (Polish hunt, 16 December 2026) Two lines where one is not enough: with large text the dates and times
                    // of the four phases lost their second half ("17", "10:59").
                    Text(f.number(t.atZone(zone).dayOfMonth) + " " + f.monthShort(t.atZone(zone).month), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 2, textAlign = TextAlign.Center)
                    Text(units.time(t, zone), style = TextStyle(fontSize = 11.5.sp).merge(Tabular), color = Label, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }

    MoonCalendar(day, r, units, point, onDay)
    MoonDistance(info, r, units)
    About(Detail.MOON)
}

/** (December 2026) The Moon page's head here: the Moon, large, as it is seen from here at the moment shown, its words and the scrubber. */
@Composable
private fun MoonBodyHeader(travel: MoonTravel, info: MoonDay, isToday: Boolean, units: WxUnits, point: GeoPoint, zone: ZoneId, hijriAdjust: Int, pictures: MoonPictures, rtl: Boolean) {
    val f = units.f
    val stop = travel.stop; val tl = travel.timeline
    val onNow = stop == null || stop.isNow || tl == null
    val s = if (onNow) info.state else tl!!.state(stop!!)
    val shownAt = if (onNow) info.moment else tl!!.moment(stop!!)
    val shownDay = shownAt.atZone(zone).toLocalDate()
    // (11 December 2026) Day 0 is the Moon shown at rest, and every other moment is drawn in its sky's turn ([MoonTravel.seen]).
    travel.nowIs(info.state)

    // The Moon, large, as it is seen from here.
    val phaseName = stringResource(PHASES[Moon.phaseIndex(s.elongation)])
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(when {
                !onNow -> f.weekdayShort(shownDay.dayOfWeek) + " " + f.number(shownDay.dayOfMonth) + " " + f.monthShort(shownDay.month) + " · " + units.time(shownAt, zone)
                isToday -> stringResource(R.string.wx_now)
                else -> stringResource(R.string.wx_moon_highest_at, units.time(info.moment, zone))
            },
            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Cream)
        Box(Modifier.fillMaxWidth().height(226.dp), contentAlignment = Alignment.Center) {
            // A faint light round it, as much as it is lit (the Moon page's own glow, a little wider here).
            Canvas(Modifier.requiredSize(300.dp)) {
                val lit = s.illuminated.toFloat()
                drawCircle(Brush.radialGradient(0f to Color(0xFFDCE4FF).copy(alpha = 0.05f + 0.10f * lit), 0.55f to Color(0xFFDCE4FF).copy(alpha = 0.02f + 0.04f * lit), 1f to Color.Transparent), size.minDimension / 2)
            }
            NoorTheme(ThemeMode.DARK) { MoonPicture(if (onNow) s else travel.seen(s), pictures, travel.moving, Modifier.requiredSize(280.dp).moonDrag(travel, rtl), travel) }
        }
        Text(phaseName, style = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold), color = Value, textAlign = TextAlign.Center)
        Text(stringResource(R.string.wx_moon_lit, litPercent(f, s.illuminated)) + " · " + stringResource(if (s.waxing) R.string.wx_moon_waxing else R.string.wx_moon_waning),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Label, textAlign = TextAlign.Center)
        Text(f.hijri(HijriDate.of(shownDay, hijriAdjust)), style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Gold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        val res = LocalContext.current.resources
        NoorTheme(ThemeMode.DARK) {
            MoonScrubber(travel, stringResource(R.string.moon_scrub_label), stringResource(R.string.moon_day_today), stringResource(R.string.moon_now),
                stringResource(R.string.moon_back_now), point.latitude < 0, onBackToNow = { travel.backToNow() },
                offsetLabel = { d -> res.getQuantityString(if (d > 0) R.plurals.moon_offset_later else R.plurals.moon_offset_earlier, abs(d), f.number(abs(d))) },
                describe = { st ->
                    val t = travel.timeline ?: return@MoonScrubber ""
                    val st0 = if (st.isNow) info.state else t.state(st)
                    val at0 = if (st.isNow) info.moment else t.moment(st)
                    at0.atZone(zone).toLocalDate().let { d -> f.weekdayShort(d.dayOfWeek) + " " + f.number(d.dayOfMonth) + " " + f.monthShort(d.month) } + listComma(f) +
                        res.getString(PHASES[Moon.phaseIndex(st0.elongation)]) + listComma(f) + res.getString(R.string.moon_lit, litPercent(f, st0.illuminated))
                }, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

/** (December 2026) The figures, for the moment shown (its lit share follows the finger; the rest are the day's). */
@Composable
private fun MoonFacts(travel: MoonTravel, info: MoonDay, units: WxUnits, day: LocalDate, zone: ZoneId) {
    val f = units.f
    val stop = travel.stop; val tl = travel.timeline
    val s = if (stop == null || stop.isNow || tl == null) info.state else tl.state(stop)
    // The figures.
    val next = { k: Int -> info.phases.first { it.first == k }.second }
    @Composable fun inDays(t: Instant): String {
        val n = ChronoUnit.DAYS.between(day, t.atZone(zone).toLocalDate()).toInt()
        return when (n) { 0 -> stringResource(R.string.wx_today); 1 -> stringResource(R.string.wx_ins_tomorrow); else -> pluralStringResource(R.plurals.wx_moon_in_days, n, f.number(n)) }
    }
    // (The day and month large, the weekday and how far off beneath: "Thu 24 Dec" does not fit one line in Arabic.)
    fun date(t: Instant) = t.atZone(zone).let { f.number(it.dayOfMonth) + " " + f.monthShort(it.month) }
    fun weekday(t: Instant) = f.weekdayShort(t.atZone(zone).dayOfWeek)
    val full = next(Moon.FULL); val new = next(Moon.NEW)
    Card(padding = 0.dp) {
        val facts = listOf(
            Triple(stringResource(R.string.wx_moonrise), info.rise?.let { units.time(it, zone) } ?: "–", ""),
            Triple(stringResource(R.string.wx_moonset), info.set?.let { units.time(it, zone) } ?: "–", ""),
            Triple(stringResource(R.string.wx_moon_illum), litPercent(f, s.illuminated), stringResource(if (s.waxing) R.string.wx_moon_waxing else R.string.wx_moon_waning)),
            Triple(stringResource(R.string.wx_moon_age), info.ageDays.roundToInt().let { n -> pluralStringResource(R.plurals.wx_moon_age_days, n, f.number(n)) }, stringResource(R.string.wx_moon_age_of)),
            Triple(stringResource(R.string.wx_moon_next_full), date(full), weekday(full) + " · " + inDays(full)),
            Triple(stringResource(R.string.wx_moon_next_new), date(new), weekday(new) + " · " + inDays(new)),
        )
        // (Polish hunt, 16 December 2026) With very large text one fact a row: half the card's width broke
        // "Illumination" inside the word at 2.0.
        facts.chunked(if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.6f) 1 else 2).forEachIndexed { row, pair ->
            if (row > 0) Box(Modifier.fillMaxWidth().padding(horizontal = CardInset).height(1.dp).background(Color(0x14FFFFFF)))
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (k, v, sub) ->
                    Column(Modifier.weight(1f).padding(horizontal = CardInset, vertical = 12.dp)) {
                        // (Polish hunt, 16 December 2026) Two lines where one is not enough ("Next full moon", "Thu · in 15 days").
                        Text(k, style = TextStyle(fontSize = 12.5.sp), color = Label, maxLines = 2)
                        Text(v, style = TextStyle(fontFamily = Plex, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, maxLines = 2)
                        if (sub.isNotEmpty()) Text(sub, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp).merge(Tabular), color = Label, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** A small chevron pointing onward (to the end side). */
@Composable
internal fun Chevron(color: Color = Label) {
    Canvas(Modifier.size(16.dp).mirrorRtl()) {
        val w = size.width; val h = size.height
        drawLine(color, Offset(w * 0.38f, h * 0.2f), Offset(w * 0.68f, h * 0.5f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.5f), Offset(w * 0.38f, h * 0.8f), 2.dp.toPx(), StrokeCap.Round)
    }
}

/**
 * The phase as a sign (the calendar's): the disc dark, its lit part bounded by the limb and the terminator (an ellipse).
 * [litRight]: the lit side on the right (waxing seen from the north, waning seen from the south).
 */
internal fun DrawScope.phaseSign(c: Offset, rad: Float, lit: Float, litRight: Boolean, litColour: Color = Color(0xFFEDEFF5)) {
    drawCircle(Color(0x2EFFFFFF), rad, c)
    if (lit <= 0.01f) { drawCircle(Color(0x40FFFFFF), rad, c, style = Stroke(1f)); return }
    if (lit >= 0.99f) { drawCircle(litColour, rad, c); return }
    val s = if (litRight) 1f else -1f
    val rx = rad * abs(1f - 2f * lit)
    val p = Path().apply {
        moveTo(c.x, c.y - rad)
        arcTo(Rect(c.x - rad, c.y - rad, c.x + rad, c.y + rad), -90f, s * 180f, false)
        // The terminator back to the top: towards the lit side for a crescent, away from it for a gibbous Moon.
        arcTo(Rect(c.x - rx, c.y - rad, c.x + rx, c.y + rad), 90f, if (lit < 0.5f) -s * 180f else s * 180f, false)
        close()
    }
    drawPath(p, litColour)
}

/** The month's calendar of phases (Apple's): each day its phase as a sign, the principal phases named in gold; a day opens it. */
@Composable
private fun MoonCalendar(day: LocalDate, r: WeatherReading, units: WxUnits, point: GeoPoint, onDay: (LocalDate) -> Unit) {
    val f = units.f; val zone = r.zone
    var month by remember(day) { mutableStateOf(YearMonth.from(day)) }
    val m = offMain(month, point, zone) { MoonMonth.of(month, zone, point) }
    val south = point.latitude < 0
    val first = WeekFields.of(f.locale).firstDayOfWeek
    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardLabel(stringResource(R.string.wx_moon_calendar), Glyph.CALENDAR)
                Text(f.monthYear(month), style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, modifier = Modifier.padding(top = 2.dp))
            }
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_d_prev_month)) { month = month.minusMonths(1) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(16.dp).then(Modifier.mirrorRtl())) { Canvas(Modifier.size(16.dp)) {
                    drawLine(Label, Offset(size.width * 0.62f, size.height * 0.2f), Offset(size.width * 0.32f, size.height * 0.5f), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(Label, Offset(size.width * 0.32f, size.height * 0.5f), Offset(size.width * 0.62f, size.height * 0.8f), 2.dp.toPx(), StrokeCap.Round)
                } }
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.wx_d_next_month)) { month = month.plusMonths(1) }, contentAlignment = Alignment.Center) { Chevron() }
        }
        Spacer(Modifier.height(10.dp))
        // (Polish hunt, 16 December 2026) The month's grid has seven fixed columns and rows of 58 dp: its weekdays and day
        // numbers grow with the phone's text up to 1.3, no further ("Wed", "Mon" were clipped at 2.0).
        val cal = com.noor.app.ui.components.limitedGrowth(1.3f)
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { k ->
                Text(f.weekdayShort(first.plus(k.toLong())), style = TextStyle(fontSize = (if (f.arabic) 9.5.sp else 11.sp) * cal, fontWeight = FontWeight.Medium), color = Label, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(4.dp))
        val lead = ((month.atDay(1).dayOfWeek.value - first.value) + 7) % 7
        val cells = lead + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (row in 0 until rows) Row(Modifier.fillMaxWidth()) {
            for (col in 0 until 7) {
                val dnum = row * 7 + col - lead + 1
                if (dnum < 1 || dnum > month.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(58.dp)); continue }
                val date = month.atDay(dnum)
                val on = date == day; val today = date == r.today
                val principal = m?.principal?.get(dnum)
                Column(Modifier.weight(1f).height(58.dp).padding(2.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x2EFFFFFF) else Color.Transparent)
                    .then(if (today && !on) Modifier.border(1.dp, Gold.copy(alpha = 0.7f), RoundedCornerShape(12.dp)) else Modifier)
                    .clickable(role = Role.Button) { onDay(date) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (m != null) Canvas(Modifier.size(if (principal != null) 24.dp else 20.dp)) {
                        val lit = m.lit[dnum - 1]
                        phaseSign(center, size.minDimension / 2, lit, m.waxing[dnum - 1] != south, if (principal != null) Color(0xFFFFF4DA) else Color(0xFFE3E7F0))
                    } else Spacer(Modifier.size(20.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(f.number(dnum), style = TextStyle(fontSize = 11.5.sp * cal, lineHeight = 13.sp * cal, fontWeight = if (today || principal != null) FontWeight.SemiBold else FontWeight.Normal).merge(Tabular),
                        color = if (principal != null) Gold else if (today) Cream else Value.copy(alpha = 0.85f), maxLines = 1)
                }
            }
        }
        // (The principal phases' key, two by two so no name is cut.)
        listOf(listOf(Moon.NEW to 0.002f, Moon.FIRST_QUARTER to 0.5f), listOf(Moon.FULL to 1f, Moon.LAST_QUARTER to 0.5f)).forEachIndexed { i, pair ->
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 10.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                pair.forEach { (k, lit) ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(14.dp)) { phaseSign(center, size.minDimension / 2, lit, (k == Moon.FIRST_QUARTER) != south, Color(0xFFFFF4DA)) }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(PHASES[2 * k]), style = TextStyle(fontSize = 12.sp), color = Gold.copy(alpha = 0.9f), maxLines = 2)
                    }
                }
            }
        }
    }
}

/** How far the Moon is: the distance, on a scale from its closest to its farthest, with the next of each. */
@Composable
private fun MoonDistance(info: MoonDay, r: WeatherReading, units: WxUnits) {
    val f = units.f; val zone = r.zone
    val d = info.distanceKm
    val near = abs(info.moment.epochSecond - info.nextPerigee.unixSeconds) < 2 * 86400 || abs(info.moment.epochSecond - info.prevPerigee.unixSeconds) < 2 * 86400
    val far = abs(info.moment.epochSecond - info.nextApogee.unixSeconds) < 2 * 86400 || abs(info.moment.epochSecond - info.prevApogee.unixSeconds) < 2 * 86400
    // The orbit's own range over the years (Meeus 50: about 356 400 to 406 700 km between the centres).
    val lo = 356_400.0; val hi = 406_700.0
    fun date(a: MoonOrbit.Apsis) = a.instant.atZone(zone).let { f.number(it.dayOfMonth) + " " + f.monthShort(it.month) }
    DetailCard {
        CardLabel(stringResource(R.string.wx_moon_distance))
        Text(f.kilometres(d), style = TextStyle(fontFamily = Plex, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.padding(top = 4.dp))
        if (near || far) Text(stringResource(if (near) R.string.wx_moon_near_perigee else R.string.wx_moon_near_apogee), style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp), color = Gold, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(22.dp).mirrorRtl()) {
            val w = size.width; val y = size.height / 2
            drawLine(Brush.horizontalGradient(listOf(Color(0xFFFFE6B0), Color(0x66DCE4FF))), Offset(0f, y), Offset(w, y), 6.dp.toPx(), StrokeCap.Round)
            fun x(km: Double) = (w * ((km - lo) / (hi - lo))).toFloat().coerceIn(0f, w)
            listOf(info.nextPerigee.distanceKm, info.nextApogee.distanceKm).forEach { km -> drawCircle(Color(0x99FFFFFF), 2.5.dp.toPx(), Offset(x(km), y)) }
            drawCircle(Ink, 10.dp.toPx(), Offset(x(d), y)); drawCircle(Color.White, 8.dp.toPx(), Offset(x(d), y))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.wx_moon_perigee), style = TextStyle(fontSize = 12.5.sp), color = Label, maxLines = 2)
                Text(date(info.nextPerigee), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 2)
                Text(f.kilometres(info.nextPerigee.distanceKm), style = TextStyle(fontSize = 12.sp).merge(Tabular), color = Label, maxLines = 2)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.wx_moon_apogee), style = TextStyle(fontSize = 12.5.sp), color = Label, maxLines = 2)
                Text(date(info.nextApogee), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, maxLines = 2)
                Text(f.kilometres(info.nextApogee.distanceKm), style = TextStyle(fontSize = 12.sp).merge(Tabular), color = Label, maxLines = 2)
            }
        }
    }
}

/**
 * (Round 13) The sea's page: the water's temperature large, the waves on the sea's own scale (calm, slight, moderate,
 * rough), the water against the air, and what the figures mean. The forecast gives the sea now only, so no chart.
 */
@Composable
internal fun SeaBody(r: WeatherReading, units: WxUnits) {
    val sea = r.fc.sea ?: return
    val f = units.f; val res = LocalContext.current.resources
    val wh = sea.waveHeight
    val word = when { wh.isNaN() -> null; wh < 0.5f -> R.string.wx_sea_0; wh < 1.25f -> R.string.wx_sea_1; wh < 2.5f -> R.string.wx_sea_2; else -> R.string.wx_sea_3 }
    Hero(stringResource(R.string.wx_now), units.temp(sea.temperature), null, null, stringResource(R.string.wx_sea_temp) + (word?.let { " · " + stringResource(it) } ?: ""))
    if (!wh.isNaN()) DetailCard {
        CardLabel(stringResource(R.string.wx_d_waves), Glyph.WAVES)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(f.decimal(String.format(java.util.Locale.ROOT, "%.1f", wh)), style = TextStyle(fontFamily = Plex, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, modifier = Modifier.alignByBaseline())
            Text(" " + stringResource(R.string.wx_m_unit), style = TextStyle(fontSize = 15.sp), color = Label, modifier = Modifier.alignByBaseline())
            Spacer(Modifier.width(12.dp))
            if (word != null) Text(stringResource(word), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Value, modifier = Modifier.alignByBaseline())
        }
        Spacer(Modifier.height(12.dp))
        // The sea's scale: four steps, the waves now marked on it (0 to 4 m).
        val steps = listOf(0f to 0.5f, 0.5f to 1.25f, 1.25f to 2.5f, 2.5f to 4f)
        val cols = listOf(Color(0xFF7FD3E8), Color(0xFF6FB8E8), Color(0xFF5A8FD8), Color(0xFF4A62B8))
        Canvas(Modifier.fillMaxWidth().height(18.dp).mirrorRtl()) {
            val w = size.width; val y = size.height / 2; val gap = 3.dp.toPx()
            steps.forEachIndexed { k, (a, b) -> drawLine(cols[k], Offset(w * a / 4f + (if (k > 0) gap / 2 else 0f), y), Offset(w * b / 4f - (if (k < 3) gap / 2 else 0f), y), 6.dp.toPx(), StrokeCap.Round) }
            val x = w * (wh / 4f).coerceIn(0f, 1f)
            drawCircle(Ink, 9.dp.toPx(), Offset(x, y)); drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
        }
        // (Polish hunt, 16 December 2026) The scale's words are part of its drawing: they grow with the font size up to 1.3
        // and no further, or at 2.0 they broke inside a word under their narrow steps ("Cal/m", "Sligh/t", "Moderat/e").
        // Where a word is still wider than its step (Urdu's "پُرسکون" under the narrow "calm" at 1.3), the four words share
        // the width evenly.
        val scale = com.noor.app.ui.components.limitedGrowth(1.3f)
        val seaWords = listOf(R.string.wx_sea_0, R.string.wx_sea_1, R.string.wx_sea_2, R.string.wx_sea_3).map { it to stringResource(it) }
        val seaStyle = TextStyle(fontSize = (11 * scale).sp, lineHeight = (13 * scale).sp)
        val seaMeasurer = androidx.compose.ui.text.rememberTextMeasurer(); val seaDensity = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val even = seaWords.withIndex().any { (k, w) ->
                val room = maxWidth * ((steps[k].second - steps[k].first) / 4f)
                w.second.split(" ").any { part -> with(seaDensity) { seaMeasurer.measure(part, seaStyle, maxLines = 1).size.width.toDp() } > room }
            }
            Row(Modifier.fillMaxWidth()) {
                seaWords.forEachIndexed { k, (id, w) ->
                    Text(w, style = seaStyle, color = if (id == word) Value else Label, maxLines = 2, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(if (even) 1f else steps[k].second - steps[k].first))
                }
            }
        }
        // The swell, its height following the waves.
        val amp = (wh / 2.5f).coerceIn(0.15f, 1f)
        Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(40.dp).clipToBounds()) {
            for (k in 0..2) {
                val y0 = size.height * (0.3f + 0.27f * k); val a = 7.dp.toPx() * amp * (1f - 0.25f * k); val len = size.width / (2.2f + 1.5f * amp)
                val p = Path(); var x = -len * 0.3f * k; p.moveTo(x, y0)
                while (x < size.width) { p.cubicTo(x + len * 0.25f, y0 - a, x + len * 0.25f, y0 - a, x + len * 0.5f, y0); p.cubicTo(x + len * 0.75f, y0 + a, x + len * 0.75f, y0 + a, x + len, y0); x += len }
                drawPath(p, Color(0xFF7FD3E8).copy(alpha = 0.6f - 0.15f * k), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
    // The water against the air.
    val air = r.temperature
    if (!air.isNaN() && !sea.temperature.isNaN()) {
        val diff = units.t(sea.temperature) - units.t(air)
        DetailCard {
            CardLabel(stringResource(R.string.wx_d_summary))
            Text(when {
                abs(diff) < 1 -> res.getString(R.string.wx_sum_sea_same)
                diff > 0 -> res.getString(R.string.wx_sum_sea_warmer, f.withDegree(f.number(abs(diff))))
                else -> res.getString(R.string.wx_sum_sea_cooler, f.withDegree(f.number(abs(diff))))
            }, style = TextStyle(fontSize = 16.sp, lineHeight = 23.sp).merge(Tabular), color = Value, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
            val lo = minOf(sea.temperature, air) - 4f; val hi = maxOf(sea.temperature, air) + 2f
            listOf(stringResource(R.string.wx_d_water) to sea.temperature, stringResource(R.string.wx_d_air_now) to air).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, style = TextStyle(fontSize = 14.sp), color = Label, maxLines = 1, modifier = Modifier.width(76.dp))
                    Canvas(Modifier.weight(1f).height(8.dp).mirrorRtl()) {
                        val y = size.height / 2
                        drawLine(Color(0x1FFFFFFF), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                        drawLine(heat(v), Offset(0f, y), Offset(maxOf(size.height, size.width * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)), y), size.height, StrokeCap.Round)
                    }
                    Text(units.temp(v), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                }
            }
        }
    }
    About(Detail.SEA)
}
