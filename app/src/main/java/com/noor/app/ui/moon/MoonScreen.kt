package com.noor.app.ui.moon

import androidx.compose.foundation.Canvas
import com.noor.app.ui.components.uiWords
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.ui.components.withTick
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonState
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.astro.MoonReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * (0.27) What opens the Moon page: given by the app's navigation (MainActivity); a tap on the Moon in the home sky calls
 * it (LivingSky). Null where there is no page to open (previews, widgets).
 */
val LocalOpenMoon = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * (0.27) The Moon page: the Moon as it looks now from the user's place (its true phase, the tilt of its lit side and of
 * its face, as on the home sky), then a few figures, every one from the app's own ephemeris ([MoonReport], tested against
 * JPL's DE421): its phase and how much of it is lit, its age since the new moon, where it is in the sky, how far and how
 * large, today's moonrise and moonset, the next new and full moons, and the Hijri month as the app's calendar has it.
 * Nothing about sighting the crescent or the start of a month: that is for the authorities.
 *
 * (0.29) A page to play with (the owner: "make it interactive"): a finger on the Moon, or on the scrubber under it,
 * travels through the month, fifteen days either way ([MoonTravel], [MoonTimeline]): the Moon is drawn as it will be (or
 * was) seen from the place at that moment, and its phase, lit share, age, the day and the Hijri date follow; the four
 * principal phases are marked on the scrubber at their exact moments, with a detent there; "Now" brings it back. Then
 * "Find the Moon" ([FindMoonSection]) points the phone to the real Moon with the Qibla's compass. The rows below stay on
 * now.
 *
 * [at] fixes the moment (tests); otherwise now, kept up to date every half minute. [compass] stands in for the compass
 * in tests (the sensors are not started then).
 */
@Composable
fun MoonScreen(contentPadding: PaddingValues, onBack: () -> Unit, at: Instant? = null, compass: TestCompass? = null) {
    val ar = isArabicUi()
    val c = NoorTheme.colors
    val st = androidx.lifecycle.viewmodel.compose.viewModel<SettingsViewModel>().settings.collectAsStateWithLifecycle().value
    val numerals = st?.numerals ?: com.noor.app.data.Numerals.WESTERN
    val timeFormat = st?.timeFormat ?: com.noor.app.data.TimeFormat.H12
    val uiw = uiWords()
    val f = remember(ar, uiw, numerals, timeFormat) { Formatter(ar, numerals, timeFormat, uiw) }
    val now = at ?: com.noor.app.ui.components.momentNow(30_000)
    val place = st?.let { PrayerProvider.place(it) }
    val scope = rememberCoroutineScope()
    val travel = remember(at, place?.point) { MoonTravel(scope) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    NoorPage(stringResource(R.string.moon_title), contentPadding, onBack = onBack) {
        if (place == null) return@NoorPage
        val point = place.point; val zone = place.zone
        val minute = now.epochSecond / 60
        val report = computed(minute, point, zone, firstAtOnce = true) { MoonReport.of(Instant.ofEpochSecond(minute * 60), point, zone) }
        val events = computed(minute, point) { MoonSkyEvents.of(Instant.ofEpochSecond(minute * 60), point) }
        // The next of each principal phase, in date order (the scrubber shows all four).
        val coming = computed(minute, firstAtOnce = true) {
            val t = minute * 60.0
            (0..3).map { k -> k to Instant.ofEpochMilli((Moon.nextPhase(t, k) * 1000).toLong()) }.sortedBy { it.second }
        }
        // The month is built round the moment the page opened, and again when now has moved half an hour on (while
        // the page shows now).
        var anchor by remember(at, point) { mutableStateOf(now) }
        LaunchedEffect(now) { if (travel.atNow && abs(now.epochSecond - anchor.epochSecond) > 1800) anchor = now }
        val timeline = computed(anchor, point, zone) { MoonTimeline.build(anchor, zone, point, MoonTimeline.PAGE_DAYS) }
        SideEffect { if (timeline != null && travel.timeline !== timeline) travel.timeline = timeline }
        if (report == null) return@NoorPage

        val dark = c.isDark
        val sizePx = with(LocalDensity.current) { MOON_BOX.roundToPx() }
        val assets = LocalContext.current.assets
        val pictures = remember(sizePx) { MoonPictures(assets, sizePx) }
        PicturesAhead(travel, pictures, dark)
        // (December 2026) What follows the moment shown is composed by itself: a finger travelling through the month
        // composes the Moon, its words and the scrubber again at each stop, never the rest of the page (until then the
        // whole page, Find the Moon and the rows included, was composed again at every day the finger passed).
        MoonHeader(travel, report, now, zone, point, f, ar, st?.hijriAdjust ?: 0, place.name(com.noor.app.ui.components.uiLang()), pictures, rtl)
        // (Changes only when the page leaves now or comes back.)
        val onNow = travel.atNow
        FindMoonSection(report.now, events, point, zone, now, f, compass, offNow = !onNow, onBackToNow = { travel.backToNow() }, travelling = { travel.moving })

        val m = report.now
        SettingsSection(stringResource(R.string.moon_group_now)) {
            FactRow(stringResource(R.string.moon_distance), f.kilometres(m.distanceKm))
            Divider()
            FactRow(stringResource(R.string.moon_size), arcminutes(f, ar, 2 * m.semidiameter * 60))
        }
        SettingsSection(stringResource(R.string.moon_group_today)) {
            FactRow(stringResource(R.string.moon_rise), report.rise?.let { f.timeAt(it, zone) } ?: stringResource(R.string.moon_none_today))
            Divider()
            FactRow(stringResource(R.string.moon_set), report.set?.let { f.timeAt(it, zone) } ?: stringResource(R.string.moon_none_today))
        }
        // (Review: in date order, all four principal phases; the Hijri month is in the headline.)
        if (coming != null) SettingsSection(stringResource(R.string.moon_group_next)) {
            coming.forEachIndexed { i, (kind, t) ->
                if (i > 0) Divider()
                FactRow(stringResource(PHASES[2 * kind]), moment(f, t, zone))
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * (December 2026) The part of the page that follows the moment shown (the Moon, its phase, lit share, age, day and Hijri
 * date, the scrubber and the line under it), composed by itself so that travelling through the month composes only it.
 * The Moon itself follows the finger every frame in its drawing ([MoonPicture] with [travel]), not here.
 */
@Composable
private fun MoonHeader(
    travel: MoonTravel, report: MoonReport, now: Instant, zone: ZoneId, point: com.noor.prayer.GeoPoint, f: Formatter, ar: Boolean,
    hijriAdjust: Int, placeName: String, pictures: MoonPictures, rtl: Boolean,
) {
    val c = NoorTheme.colors
    // (Set here, not after the composition: the picture below is drawn in now's sky from the first frame.)
    travel.nowIs(report.now)
    val stop = travel.stop
    val tl = travel.timeline
    val onNow = stop == null || stop.isNow || tl == null
    val shown = if (onNow) report.now else tl!!.state(stop!!)
    val shownAt = if (onNow) now else tl!!.moment(stop!!)
    val age = if (onNow) report.ageSeconds else tl!!.ageSeconds(shownAt)
    val res = LocalContext.current.resources
    val today = now.atZone(zone).toLocalDate()
    val phaseName = stringResource(PHASES[Moon.phaseIndex(shown.elongation)])
    val lit = percent(f, ar, shown.illuminated)
    val litLine = stringResource(R.string.moon_lit, lit)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // (Review: the Moon's box keeps its size, for the glow round it at night, but takes only a little more than the
        // disc's height in the page, so the scrubber and Find the Moon come up.)
        Box(Modifier.fillMaxWidth().height(MOON_ROW), contentAlignment = Alignment.Center) {
            // (11 December 2026) Off now, the stop's Moon in now's sky ([MoonTravel.seen]): it no longer turns with the
            // sky's daily turn from one day to the next.
            MoonPicture(if (onNow) shown else travel.seen(shown), pictures, travel.moving, Modifier.requiredSize(MOON_BOX).moonDrag(travel, rtl)
                .semantics { contentDescription = "$phaseName, $litLine" }, travel)
        }
        Spacer(Modifier.height(10.dp))
        Text(phaseName, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, letterSpacing = 0.sp),
            color = c.textPrimary, textAlign = TextAlign.Center)
        Text("$litLine  ·  " + stringResource(R.string.moon_age_old, ageText(age, res, f)), style = MaterialTheme.typography.titleMedium.merge(Tabular),
            color = c.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(2.dp))
        Text(whenText(res, f, shownAt, zone, today) + "  ·  " + hijriUnbroken(f, HijriDate.of(shownAt.atZone(zone).toLocalDate(), hijriAdjust)),
            style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = c.textMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        MoonScrubber(travel, stringResource(R.string.moon_scrub_label), stringResource(R.string.moon_day_today), stringResource(R.string.moon_now),
            stringResource(R.string.moon_back_now), point.latitude < 0, onBackToNow = { travel.backToNow() },
            offsetLabel = { d -> res.getQuantityString(if (d > 0) R.plurals.moon_offset_later else R.plurals.moon_offset_earlier, abs(d), f.number(abs(d))) },
            describe = { s ->
            val t = travel.timeline ?: return@MoonScrubber ""
            val st0 = if (s.isNow) report.now else t.state(s)
            val at0 = if (s.isNow) now else t.moment(s)
            whenText(res, f, at0, zone, today) + ", " + res.getString(PHASES[Moon.phaseIndex(st0.elongation)]) + ", " +
                res.getString(R.string.moon_lit, percent(f, ar, st0.illuminated))
        })
        // One line under it (review: two grey lines were one too many): where it is seen from, and at now how to
        // travel. Both laid out, one shown, so nothing below moves when the page leaves now.
        Box(contentAlignment = Alignment.TopCenter) {
            val hint = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            Text(stringResource(R.string.moon_seen_from_hint, placeName), style = hint, color = c.textMuted.copy(alpha = if (onNow) 1f else 0f),
                textAlign = TextAlign.Center, modifier = if (onNow) Modifier else Modifier.clearAndSetSemantics { })
            Text(stringResource(R.string.moon_seen_from_then, placeName), style = hint, color = c.textMuted.copy(alpha = if (onNow) 0f else 1f),
                textAlign = TextAlign.Center, modifier = if (onNow) Modifier.clearAndSetSemantics { } else Modifier)
        }
    }
}

/**
 * Every day of the month (and its phases) made ahead in the small size, nearest first, once the page has settled:
 * travelling through the month then never waits for a picture. (December 2026) Only where the Moon is drawn from pictures:
 * the GPU Moon ([MoonShader]) needs none.
 */
@Composable
internal fun PicturesAhead(travel: MoonTravel, pictures: MoonPictures, dark: Boolean) {
    if (com.noor.app.ui.today.SkyCompute.synchronous || MoonShader.possible()) return
    val tl = travel.timeline
    LaunchedEffect(tl, dark) {
        val t = tl ?: return@LaunchedEffect
        delay(400)
        val stops = (-t.days..t.days).sortedBy { abs(it) }.map { t.dayStop(it) } + t.phases.map { t.stopAt(it.position) }
        for (s in stops) withContext(MoonPictures.renderer) { pictures.make(travel.seen(t.state(s)), dark, MoonPictures.Res.LOW) }
    }
}

/** The large Moon's box (the disc is [MoonPictures.MOON_SHARE] of it across, from its middle), and the height it takes in the page. */
private val MOON_BOX = 244.dp
private val MOON_ROW = 194.dp

/** The Hijri date as one unit, never broken inside ("1448 AH" or "هـ" alone on a line at large text): no-break spaces. */
private fun hijriUnbroken(f: Formatter, h: HijriDate): String = f.hijri(h).replace(' ', '\u00A0')

/**
 * A value computed off the main thread (the ephemeris: a moonrise search is a few hundred positions of the Moon), the
 * last one kept on screen until the next is ready; at once where the sky is computed on the spot (renders in tests).
 */
@Composable
private fun <T> computed(vararg keys: Any?, firstAtOnce: Boolean = false, compute: () -> T): T? {
    if (com.noor.app.ui.today.SkyCompute.synchronous) return remember(*keys) { compute() }
    // ([firstAtOnce]: the first value on the spot, so the page opens whole, as until 0.28; the later ones off the main thread.)
    var v by remember { mutableStateOf<T?>(if (firstAtOnce) compute() else null) }
    val made = remember { arrayOf<List<Any?>?>(if (firstAtOnce) keys.toList() else null) }
    LaunchedEffect(*keys) {
        if (made[0] == keys.toList()) return@LaunchedEffect
        v = withContext(Dispatchers.Default) { compute() }; made[0] = keys.toList()
    }
    return v
}

internal val PHASES = intArrayOf(
    R.string.moon_phase_new, R.string.moon_phase_waxing_crescent, R.string.moon_phase_first_quarter, R.string.moon_phase_waxing_gibbous,
    R.string.moon_phase_full, R.string.moon_phase_waning_gibbous, R.string.moon_phase_last_quarter, R.string.moon_phase_waning_crescent,
)

private const val LRM = "‎"
private fun percent(f: Formatter, ar: Boolean, share: Double) = f.number((share * 100).roundToInt()) + if (ar) "٪" else "%"
private fun arcminutes(f: Formatter, ar: Boolean, m: Double): String {
    val s = f.digits(String.format(java.util.Locale.US, "%.1f", m)).let { if (ar && it.any { ch -> ch in '٠'..'٩' }) it.replace('.', '٫') else it }
    return "$LRM$s${f.bidiJoin}′$LRM"
}
private fun moment(f: Formatter, t: Instant, zone: ZoneId): String {
    val d = t.atZone(zone).toLocalDate()
    // (The time kept whole at large text: "10:59 PM" never broken before "PM".)
    return "${f.weekdayShort(d.dayOfWeek)} ${f.number(d.dayOfMonth)} ${f.monthShort(d.month)}, ${f.timeAt(t, zone).replace(' ', '\u00A0')}"
}

/** "Today, 6:05 PM", "Tomorrow, …", "Yesterday, …", else "Fri 18 Dec, 6:05 PM": the moment shown. */
private fun whenText(res: android.content.res.Resources, f: Formatter, t: Instant, zone: ZoneId, today: java.time.LocalDate): String {
    val d = t.atZone(zone).toLocalDate()
    val day = when (java.time.temporal.ChronoUnit.DAYS.between(today, d)) {
        0L -> res.getString(R.string.moon_day_today)
        1L -> res.getString(R.string.moon_day_tomorrow)
        -1L -> res.getString(R.string.moon_day_yesterday)
        else -> "${f.weekdayShort(d.dayOfWeek)} ${f.number(d.dayOfMonth)} ${f.monthShort(d.month)}"
    }
    return res.getString(R.string.moon_when, day, f.timeAt(t, zone))
}

/** The age in the language's own forms (0.27 review): "يومان و١٣ ساعة", "2 d 13 h"; a part that is 0 is left out. */
private fun ageText(seconds: Double, res: android.content.res.Resources, f: Formatter): String {
    val days = floor(seconds / 86400).toInt(); val hours = floor((seconds % 86400) / 3600).toInt()
    val dayPart = res.getQuantityString(R.plurals.moon_age_days, days, f.number(days))
    val hourPart = res.getQuantityString(R.plurals.moon_age_hours, hours, f.number(hours))
    return when {
        days == 0 -> hourPart
        hours == 0 -> dayPart
        else -> res.getString(R.string.moon_age_join, dayPart, hourPart)
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = NoorTheme.colors.separator)

/**
 * A name and its figure. (25 December 2026) The figure stands at the row's end, the name has the room it leaves: each had a fixed
 * share of the row until then, so the figures stood in the middle and "Monduntergang" broke inside the word. Where the two do
 * not fit on one line, the figure goes under the name.
 */
@Composable
private fun FactRow(label: String, value: String) {
    val c = NoorTheme.colors
    val names = MaterialTheme.typography.bodyLarge
    val figures = names.merge(Tabular)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = LocalDensity.current
        val beside = remember(label, value, names, constraints.maxWidth, density, measurer) {
            fun wide(text: String, style: androidx.compose.ui.text.TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
            wide(label, names) + with(density) { 12.dp.roundToPx() } + wide(value, figures) <= constraints.maxWidth
        }
        if (beside) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = names, color = c.textPrimary, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(value, style = figures, color = c.textSecondary)
        } else Column(Modifier.fillMaxWidth()) {
            com.noor.app.ui.components.WholeWords(label, names, c.textPrimary)
            Text(value, style = figures, color = c.textSecondary, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * The Moon as it is seen from the place at the moment shown, drawn by the home sky's own disc ([MoonDisc]) at the size of
 * the page, floating on the page itself (0.27 review: until then on a round window of night). Up on the picture is up in
 * the sky there (the zenith). Pictures come from [MoonPictures], off the main thread: while a finger travels through the
 * month ([moving]) the small one (made ahead), when it rests the full one; until a picture is ready the last one stays.
 *
 * (Round 10) On both pages the Moon is as photographed at night: the whole disc, its dark part in earthshine (the owner:
 * "the unlit part of the moon is just gone. it should be like real life"). On the dark page a little of its light is in
 * the air round it; on the light page the lit soil is in its printed greys with a soft shade round the disc, so that it
 * does not vanish into a pale page. Its phase, the tilt of its lit side and its face are the same on both.
 */
@Composable
internal fun MoonPicture(state: MoonState, pictures: MoonPictures, moving: Boolean, modifier: Modifier, travel: MoonTravel? = null) {
    val dark = NoorTheme.colors.isDark
    val sync = com.noor.app.ui.today.SkyCompute.synchronous
    // (December 2026) On Android 13 and later the Moon is drawn by the GPU every frame ([MoonShader]): while a finger
    // travels ([travel]), going smoothly from stop to stop under it ([MoonTimeline.lookAt]) instead of a day at a time; at
    // rest, the stop's own Moon. Until the face's map is read, nothing (as until the first picture); if the GPU program
    // is refused, pictures.
    if (!sync && MoonShader.possible() && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        val assets = LocalContext.current.assets
        val gpu by androidx.compose.runtime.produceState(MoonShader.ready()?.takeIf { dark || pictures.shadeReady() != null }.let { (it != null) to it }, dark) {
            MoonShader.ready()?.let { if (dark || pictures.shadeReady() != null) { value = true to it; return@produceState } }
            value = true to withContext(MoonPictures.renderer) {
                val map = com.noor.app.ui.today.MoonFace.map ?: com.noor.app.ui.today.MoonFace.load(assets) ?: return@withContext null
                if (!dark) pictures.shade()
                MoonShader.of(map)
            }
        }
        if (!gpu.first || gpu.second != null) { GpuMoonPicture(gpu.second, state, pictures, dark, travel, modifier); return }
    }
    val key = pictures.key(state, dark)
    val now = if (sync) remember(key) { pictures.make(state, dark, MoonPictures.Res.FULL) } else null
    var latest by remember { mutableStateOf<MoonPictures.Picture?>(null) }
    if (!sync) LaunchedEffect(key, moving) {
        pictures.cached(key)?.let { latest = it; if (it.res == MoonPictures.Res.FULL || moving) return@LaunchedEffect }
        if (!pictures.has(key, MoonPictures.Res.LOW)) latest = withContext(MoonPictures.renderer) { pictures.make(state, dark, MoonPictures.Res.LOW) }
        if (!moving) {
            delay(60)
            latest = withContext(MoonPictures.renderer) { pictures.make(state, dark, MoonPictures.Res.FULL) }
        }
    }
    val pic = now ?: latest?.takeIf { it.key.endsWith(" $dark") }
    val lit = state.illuminated.toFloat()
    Canvas(modifier) {
        val cx = size.width / 2; val cy = size.height / 2
        val moonR = size.minDimension * MoonPictures.MOON_SHARE
        if (dark) {
            // Its light in the air round it, as on the home sky at night: faint, and only as much as it is lit.
            val r = moonR * 1.55f
            drawCircle(Brush.radialGradient(0f to Color(0xFFDCE4FF).copy(alpha = 0.10f * lit + 0.02f), 0.62f to Color(0xFFDCE4FF).copy(alpha = 0.04f * lit),
                1f to Color.Transparent, center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
        }
        pic?.let { p ->
            val img = p.image
            val scale = if (p.res == MoonPictures.Res.FULL) 1f else 2f
            val w = (img.width * scale).roundToInt(); val h = (img.height * scale).roundToInt()
            drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt()), dstSize = IntSize(w, h))
        }
    }
}

/**
 * (December 2026) [MoonPicture] on the GPU: the glow round it on the dark page and the shade round it on the light page
 * as before, and the Moon itself drawn by [MoonShader] from its look: while [travel] moves, the look where the finger is
 * between two stops (read here, in the drawing, so each frame draws again without composing anything); at rest, [state]'s.
 * Placed as a full picture is (its box on whole pixels), so nothing shifts between the two.
 */
@androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.TIRAMISU)
@Composable
private fun GpuMoonPicture(shader: MoonShader?, state: MoonState, pictures: MoonPictures, dark: Boolean, travel: MoonTravel?, modifier: Modifier) {
    val rest = remember(state) { FloatArray(MoonTimeline.LOOK).also { MoonTimeline.looks(state, it) } }
    val live = remember { FloatArray(MoonTimeline.LOOK) }
    Canvas(modifier) {
        val look = travel?.lookWhileMoving(live) ?: rest
        val lit = look[12]
        val cx = size.width / 2; val cy = size.height / 2
        val moonR = size.minDimension * MoonPictures.MOON_SHARE
        if (dark) {
            // Its light in the air round it, as on the home sky at night: faint, and only as much as it is lit.
            val r = moonR * 1.55f
            drawCircle(Brush.radialGradient(0f to Color(0xFFDCE4FF).copy(alpha = 0.10f * lit + 0.02f), 0.62f to Color(0xFFDCE4FF).copy(alpha = 0.04f * lit),
                1f to Color.Transparent, center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
        }
        val sh = shader ?: return@Canvas
        val n = (moonR * 2).toInt() + 4 + if (dark) 0 else 2 * MoonPictures.SHADE_PAD
        val left = (cx - n / 2f).roundToInt(); val top = (cy - n / 2f).roundToInt()
        if (!dark) pictures.shadeReady()?.let { drawImage(it, Offset(left.toFloat(), top.toFloat())) }
        drawIntoCanvas {
            sh.draw(it.nativeCanvas, left + n / 2f, top + n / 2f, moonR, look, if (dark) 1f else MoonPictures.LIGHT_PAGE_EXPOSURE, MoonPictures.NIGHT)
        }
    }
}
