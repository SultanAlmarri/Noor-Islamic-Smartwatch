package com.noor.wear.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.noor.prayer.Countdowns
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.ScheduleState
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.qibla.Qibla
import com.noor.wear.R
import com.noor.wear.WearText
import java.time.Duration
import java.time.Instant

/** What the home screen shows besides the times; all of it is optional so the screen also renders in tests. */
data class HomeExtras(
    val tasbihToday: Int = 0,
    /** The place is one the watch has left (its clock is in another zone since): how the look for the new one stands. Null: the place is right. */
    val placeLeft: LocateStatus? = null,
    val onOpen: (String) -> Unit = {},
)

/**
 * The watch app for a configuration, without navigation: the home screen, or the welcome screen when nothing is set
 * up yet. [clock] is replaceable so previews and tests are deterministic.
 */
@Composable
fun NoorWearContent(config: WatchConfig?, clock: () -> Instant = Instant::now, extras: HomeExtras = HomeExtras(), welcome: WelcomeActions = WelcomeActions()) {
    NoorWearTheme(config) { t ->
        NoorScaffold {
            if (config == null) WelcomeScreen(welcome) else HomeScreen(config, t, clock, extras)
        }
    }
}

/**
 * Home (0.25). The first screenful is the moment: the sky as it is now over the user's place, the next prayer, the
 * countdown very large, the time it is at, and the interval drawn round the edge. Turn the crown and the sky gives
 * way to black: the day's times, then the tools.
 */
@Composable
internal fun HomeScreen(c: WatchConfig, t: WearText, clock: () -> Instant, extras: HomeExtras) {
    // (0.33: the second is read only by what changes with it, the countdown and the ring ([HeroCountdown], [HomeRing]);
    // the rest of the page follows the minute, so the list is not composed again every second.)
    val clockState = ticking(1000L) { clock() }
    // Recalculated once per minute at most: the countdown itself only needs the cached state's instants.
    val minuteKey by remember { derivedStateOf { clockState.value.epochSecond / 60 } }
    val now = remember(c, minuteKey) { clockState.value }
    val st = remember(c, minuteKey) { c.state(now) }
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val day = remember(c, st.today.date) { Prayer.entries.map { p -> t.name(p, st.today.date) to (st.today.instant(p)?.let { t.time(it, c.zone) } ?: "—") } }
    val fit = rememberRowFit(day, Screen.width() - 24.dp)

    // The sky of the moment: the phone's own sky colours for the Sun's height here and now.
    val sky = remember(c, minuteKey) {
        val dhuhr = st.today.instant(Prayer.DHUHR)
        WatchSky.stops(SunPath.elevation(now, c.point), evening = dhuhr != null && now.isAfter(dhuhr))
    }
    val qibla = remember(c.point) { Qibla.from(c.point) }
    val nextEvent = remember(c, st.today.date) { IslamicCalendar.upcoming(st.today.date, c.hijriAdjust, limit = 1).firstOrNull() }
    // How far the first screenful has been scrolled away (null once it is out of sight).
    val heroOffset by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }?.offset } }
    val screenPx = with(LocalDensity.current) { Screen.height().toPx() }
    // (0.38) The ring draws itself to now when the app is opened; a prayer that comes in is seen to come; and the day's light
    // goes once through the signs of its times, Fajr to Isha, when they are first turned to.
    val entrance = rememberEntrance()
    val passing = rememberPassing(st.current?.at) { clockState.value }
    val away by remember { derivedStateOf { (heroOffset ?: Int.MIN_VALUE) < -8 } }
    val day6 = rememberDayLight(away)
    fun heroAlpha(): Float = heroOffset?.let { (1f + it / (screenPx * 0.75f)).coerceIn(0f, 1f) } ?: 0f

    ScreenScaffold(
        scrollState = listState,
        // The scroll bar runs where the ring is: it belongs to the black part of the page, and comes as the sky goes.
        scrollIndicator = { ScrollIndicator(listState, Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = 1f - heroAlpha() }) },
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            // The sky and the ring belong to the first screenful: they leave with it, fading into the black below.
            Box(Modifier.fillMaxSize().graphicsLayer { translationY = (heroOffset ?: 0).toFloat(); alpha = heroAlpha(); clip = true }) {
                SkyBackdrop(sky, Modifier.fillMaxSize(), away = { -(heroOffset ?: 0).toFloat() })
                // The interval to the next prayer, drawn around the edge of the screen (gap at the top for the clock).
                HomeRing(clockState, st, entrance, passing)
            }
            ScalingLazyColumn(
                state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp), autoCentering = AutoCenteringParams(itemIndex = 0),
                // No shrinking at the edges here: the first screenful fills the screen edge to edge.
                scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = 1f, edgeAlpha = 1f),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Top),
            ) {
                item { Hero(Modifier.fillParentMaxSize(), c, t, st.next.prayer, st.next.at, clockState, t.name(st.next), HijriDate.of(st.today.date, c.hijriAdjust), extras.placeLeft, entrance, passing) }
                item { Caption(stringResource(R.string.today), t, Modifier.padding(bottom = 2.dp)) }
                Prayer.entries.forEachIndexed { i, p ->
                    item {
                        val at = st.today.instant(p)
                        val isCurrent = st.current?.prayer == p && st.current?.date == st.today.date
                        val isNext = st.next.prayer == p && st.next.date == st.today.date
                        PrayerRow(p, day[i].first, day[i].second, fit,
                            isCurrent = isCurrent, isNext = isNext, isPast = !isCurrent && !isNext && at != null && at.isBefore(now),
                            light = { (day6.value * 8f - i) / 3f }, pane = { passing.value })
                    }
                }
                item { AlertSection(c, t, clock) }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val bearing = t.degrees(qibla.bearingDeg)
                        ToolTile(R.drawable.ic_qibla, Tint.Gold, bearing,
                            stringResource(R.string.qibla) + t.comma + stringResource(R.string.qibla_from_north, bearing), Modifier.weight(1f)) { extras.onOpen(Dest.QIBLA) }
                        val count = t.count(extras.tasbihToday.toLong())
                        // (Nothing counted yet: no figure. An Arabic-Indic zero alone is a dot.)
                        ToolTile(R.drawable.ic_tasbih, Tint.Green, if (extras.tasbihToday > 0) count else "",
                            stringResource(R.string.tasbih) + t.comma + stringResource(R.string.tasbih_today, count), Modifier.weight(1f)) { extras.onOpen(Dest.TASBIH) }
                    }
                }
                item {
                    NoorChip(stringResource(R.string.calendar), R.drawable.ic_calendar, { extras.onOpen(Dest.CALENDAR) }, iconTint = Tint.Indigo,
                        secondary = nextEvent?.let { e -> t.eventName(e.event) + " · " + daysUntilText(e.daysUntil, t) }, modifier = Modifier.padding(top = 4.dp))
                }
                item {
                    val label = stringResource(R.string.settings)
                    Box(Modifier.padding(top = 6.dp).size(48.dp).pressable(CircleShape, Platter) { extras.onOpen(Dest.SETTINGS) }.semantics { contentDescription = label },
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_settings), null, Modifier.size(24.dp), tint = Mist)
                    }
                }
            }
            // The time in the ring's gap, straight on the sky, for as long as the first screenful is in place.
            WatchClock(visible = listState.atTop())
        }
    }
}

/**
 * The ring round the edge: the interval to the next prayer, filling as it passes (it does not drain with the countdown):
 * the same reading as the ring on Minhad's watch faces, where gold is the time gone by. One ring that means two things
 * would be worse than either. (0.33: its own scope, the only part of the page besides the countdown read every second.)
 */
@Composable
private fun HomeRing(clock: State<Instant>, st: ScheduleState, entrance: Animatable<Float, *>, passing: Animatable<Float, *>) {
    val now = clock.value
    val progress = st.current?.let {
        val total = Duration.between(it.at, st.next.at).seconds.toFloat()
        (Duration.between(it.at, now).seconds / total).coerceIn(0f, 1f)
    } ?: 0f
    // The interval to the next prayer, drawn around the edge of the screen (gap at the top for the clock). (0.33: in a
    // layer of its own, so its step each second draws the ring again and not the sky under it as well.)
    // (0.38: a prayer come in: the interval that is over runs out of the ring at its end, and the new one begins.)
    Canvas(Modifier.fillMaxSize().padding(4.dp).graphicsLayer()) {
        val over = passing.value
        ring(if (over < 1f) 1f else progress * entrance.value, if (over < 1f) over else 0f, Gold, Color.White.copy(alpha = 0.20f), 5.dp.toPx(), 60f)
    }
}

/** The first screenful: the next prayer over the sky, and the place and date on the dunes. */
@Composable
private fun Hero(modifier: Modifier, c: WatchConfig, t: WearText, next: Prayer, at: Instant, clock: State<Instant>, name: String, hijri: HijriDate, placeLeft: LocateStatus?, entrance: Animatable<Float, *>, passing: Animatable<Float, *>) {
    val h = Screen.height()
    Box(modifier) {
        // (0.38: a prayer come in: its own words go up and out, the next one's come after them. Faded letter by letter: a layer
        // faded as one picture is cut at its box, and the Arabic letters' feet stand below it.)
        val kept = remember { arrayOfNulls<Triple<Prayer, Instant, String>>(1) }
        val before = remember(next, at, name) { kept[0].also { kept[0] = Triple(next, at, name) } }
        val going by remember(passing) { derivedStateOf { passing.value < 1f } }
        if (going && before != null) HeroCountdown(Modifier.align(Alignment.Center).offset(y = -h * 0.06f).clearAndSetSemantics { }
            .graphicsLayer { translationY = -22.dp.toPx() * passing.value }.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1f - passing.value * 3.6f).coerceIn(0f, 1f) }, c, t, before.first, before.second, clock, before.third) { 1f }
        HeroCountdown(Modifier.align(Alignment.Center).offset(y = -h * 0.06f)
            .graphicsLayer { translationY = 16.dp.toPx() * (1f - passing.value) }.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = ((passing.value - 0.27f) / 0.33f).coerceIn(0f, 1f) }, c, t, next, at, clock, name) { minOf(entrance.value, passing.value) }
        // On the dunes: the Hijri date, and the place below it where the round screen is narrowest (it is the shorter).
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.07f)) {
            // 0.34: kept inside the round screen's chord at this height, the size stepping down for a long date (the
            // Spanish "23 de Yumada al-Ula de 1448"); a date that fits keeps its size.
            val size = Screen.sp(11f, 12.5f)
            // (25 December 2026) Above a place the watch has left, instead of the date: that the new one is being looked for,
            // or could not be found.
            val note = when (placeLeft) {
                null -> null
                LocateStatus.Idle, LocateStatus.Working -> stringResource(R.string.locating)
                LocateStatus.NoPermission -> stringResource(R.string.location_denied_title)
                LocateStatus.Unavailable -> stringResource(R.string.location_unavailable_title)
                LocateStatus.NotSaved -> stringResource(R.string.not_saved)
            }
            // (In one line, or two small ones where it is long; as wide as is clear of the ring at this height.)
            if (note != null) WholeText(note, Type.detail.copy(fontSize = size, lineHeight = size * 1.15f), Ink, width = Screen.width() - Screen.dp(39f, 50f) * 2, height = 25.dp, lines = 2, least = 9.dp)
            else BasicText(t.hijri(hijri), style = Type.detail.copy(fontSize = size, color = Ink, textAlign = TextAlign.Center), maxLines = 1,
                overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = size, stepSize = 0.5.sp),
                modifier = Modifier.padding(horizontal = Screen.dp(20f, 30f)))
            PlaceLine(t.placeWithFlag(c), t.place(c), foot = h * 0.07f, lines = if (note == null) 2 else 1)
        }
    }
}

/**
 * 0.38: the place's name whole, inside the ring at the height it stands: [text] (its flag before it) on one line, a little
 * smaller, or on two short ones; then the [name] without the flag; then the part before its first comma or stroke. Until
 * 0.37 a long one was cut ("Dubai Internati…"). [foot]: how far its last line ends over the screen's lower edge.
 */
@Composable
private fun PlaceLine(text: String, name: String, foot: Dp, lines: Int) {
    val own = Type.note.copy(fontWeight = FontWeight.Medium, color = Mist, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val wide = Screen.width()
    val put = remember(text, name, own, density, wide, lines) { placeLines(measurer, density, text, name, own, wide, foot, lines) }
    // (Its own line ends only. With "…" for an overflow and no wrapping Compose writes one line, whatever the text has.)
    if (put.whole) Text(put.text, style = put.style, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.padding(bottom = put.lift))
    else Text(put.text, style = put.style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 46.dp))
}

/** [PlaceLine]'s words with their line ends, their style, how much higher they stand than one line does, and whether they are inside the ring so. */
internal class PlaceWords(val text: String, val style: TextStyle, val lift: Dp, val whole: Boolean)

internal fun placeLines(measurer: androidx.compose.ui.text.TextMeasurer, density: androidx.compose.ui.unit.Density, text: String, name: String, own: TextStyle, wide: Dp, foot: Dp, lines: Int): PlaceWords = with(density) {
    // (The ring's inner edge with 2 dp of air: 4 dp from the screen's edge, 5 dp thick.)
    val inner = wide.toPx() / 2 - 11.dp.toPx(); val lowest = wide.toPx() / 2 - foot.toPx()
    val first = own.fontSize.toPx(); val least = minOf(first, 9.dp.toPx())
    val sizes = generateSequence(first) { it - 0.5f.dp.toPx() }.takeWhile { it >= least - 0.01f }.toList()
    fun style(px: Float) = own.copy(fontSize = px.toSp(), lineHeight = (px * 1.15f).toSp())
    /** Whether each line of [rows] is inside the ring at its own height. */
    fun fits(rows: List<String>, px: Float, lift: Dp): Boolean {
        val line = px * 1.15f
        return rows.withIndex().all { (i, s) ->
            val drawn = measurer.measure(s, style(px), softWrap = false, maxLines = 1)
            // (Down to the letters' feet: where the line is written on.)
            val feet = lowest - lift.toPx() - (rows.size - i) * line + drawn.firstBaseline
            val half = inner * inner - feet * feet
            half > 0f && drawn.size.width / 2f <= kotlin.math.sqrt(half)
        }
    }
    fun one(s: String, from: Float, lift: Dp = 0.dp) = sizes.firstOrNull { it >= from && fits(listOf(s), it, lift) }?.let { PlaceWords(s, style(it), lift, true) }
    /** On two lines, parted at a space or after a hyphen, as large as it can be (they push the date up) and as even; the flag stays with the word after it. */
    fun two(s: String, lift: Dp) = s.indices.filter { s[it] in " -–" && it < s.length - 1 && s[it + 1] != ' ' && s.take(it).any(Char::isLetter) }.map { listOf(s.take(it + 1).trimEnd(), s.drop(it + 1)) }.let { ways ->
        sizes.filter { it <= 10.5f.dp.toPx() }.firstNotNullOfOrNull { px -> ways.filter { fits(it, px, lift) }.minByOrNull { r -> r.maxOf { it.length } }?.let { PlaceWords(it.joinToString("\n"), style(px), lift, true) } }
    }
    val short = name.split('،', ',', '/', '(').first().trim()
    if (lines == 1) return@with listOf(text, name, short).firstNotNullOfOrNull { one(it, 0f) } ?: PlaceWords(text, style(least), 0.dp, false)
    // On one line as long as it reads well, then on two, then those a little higher, where the ring is wider.
    val ways = listOf<(String) -> PlaceWords?>({ one(it, first * 0.85f) }, { two(it, 0.dp) }, { two(it, 4.dp) }, { one(it, 0f, 4.dp) })
    for (s in listOf(text, name, short).distinct()) ways.firstNotNullOfOrNull { it(s) }?.let { return@with it }
    // (No room for all of it at the least size: as many of its words as there is room for, never a part of one, nor a last
    // "de", "of" or "el" with nothing after it.)
    for (at in short.indices.reversed()) if (short[at] in " -–") { val s = short.take(at).replace(Regex("([ –-]+(\\p{Ll}{1,3})?)+$"), "") + "…"; (two(s, 4.dp) ?: one(s, 0f, 4.dp))?.let { return@with it } }
    PlaceWords(text, style(least), 0.dp, false)
}

/** The next prayer, the countdown very large, and the time it is at (read every second). */
@Composable
private fun HeroCountdown(modifier: Modifier, c: WatchConfig, t: WearText, next: Prayer, at: Instant, clock: State<Instant>, name: String, light: () -> Float) {
    // (0.32: rounded up to the whole second, as the phone has done since 0.24, so the countdown is the prayer's time less
    // the clock's: it reaches 0:00 on the Adhan's instant. Rounded down, the watch read a second less than the phone.)
    val until = Countdowns.timeLeft(clock.value, at)
    // Same order as the phone: the prayer, the countdown, the time.
    val spoken = stringResource(R.string.a11y_next_prayer, name, t.remaining(until), t.time(at, c.zone))
    val countdown = t.countdown(until)
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrayerSky(next, Modifier.size(Screen.dp(20f, 22f)), arrived = light)
            Spacer(Modifier.width(6.dp))
            // (0.37: a long name, "Sonnenaufgang", steps down in size to stay whole and inside the ring, as on the Adhan's
            // screen; one that fits keeps its size.)
            val size = if (t.arabic) Screen.sp(21f, 24f) else Screen.sp(18f, 21f)
            BasicText(name, style = (if (t.arabic) Type.kufi(size) else Type.title.copy(fontSize = size)).copy(color = Ink), maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size, stepSize = 0.5.sp),
                modifier = Modifier.widthIn(max = Screen.width() * 0.74f - Screen.dp(20f, 22f) - 6.dp))
        }
        // The owner's format: no leading zero on the hours, "1:07:35", "7:35"; the shorter it is, the larger.
        val size = when {
            countdown.length <= 5 -> Screen.sp(48f, 58f)
            countdown.length <= 7 -> Screen.sp(40f, 48f)
            else -> Screen.sp(35f, 42f)
        }
        Numeral(countdown, size, softColons = c.arabicDigits)
        Text(stringResource(R.string.at_time_watch, t.time(at, c.zone)), style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Ink, maxLines = 1)
    }
}

/**
 * How the day's six rows are written, all alike, so that every prayer's name stands whole (0.37: until 0.36 the name
 * gave way, down to its first letters beside "Now", in English at normal text). What gives way, in this order and only as
 * far as this language, screen and text size need it:
 * 1. the gaps ([RowRoom.TIGHT]);
 * 2. "Now", which goes under the name in a row that has no room for both ([below]);
 * 3. the letters, together, but not under [EASY] dp; then the prayers' signs ([RowRoom.BARE]); then the letters to [LEAST].
 * Someone who asked for larger letters keeps them: then the time goes under the name ([twoLines]).
 */
internal class RowFit(val room: RowRoom, val twoLines: Boolean, val scale: Float, val below: List<Boolean>, val nowScale: Float) {
    /** "Now" on a line of its own under the time: beside it it would be too small to read (French "Maintenant"). */
    val nowAlone = twoLines && nowScale < 0.8f
}

/** A row's gaps, dp: each side, the prayer's sign (0: none), between the parts, before "Now". */
internal enum class RowRoom(val side: Float, val sign: Float, val gap: Float, val now: Float) {
    LOOSE(12f, 20f, 9f, 6f), TIGHT(6f, 18f, 6f, 4f), BARE(8f, 0f, 6f, 4f);
    /** What a row [width] wide leaves for its words, a dp to spare. */
    fun words(width: Float) = width - side * 2 - (if (sign > 0f) sign + gap else 0f) - 1f
}

/** The letters' sizes in a row, dp: read with ease, and the least. */
private const val EASY = 14f
private const val LEAST = 12f
/** How much of the size asked for a larger text keeps in one line: less than one step of the watch's own text setting. */
private const val KEPT = 0.95f

/** [RowFit] of the day's [rows] (name and time) in a list [width] wide, measured in the app's own letters. */
@Composable
internal fun rememberRowFit(rows: List<Pair<String, String>>, width: Dp): RowFit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val now = stringResource(R.string.now)
    return remember(rows, width, density, now) {
        fun wide(text: AnnotatedString, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width / density.density
        /** Every row's name and time at [scale], dp. (Measured at each size: letters round to whole pixels, so widths are not in proportion.) */
        fun widths(scale: Float) = rowStyle(scale).copy(fontWeight = FontWeight.SemiBold).let { bold ->
            rows.map { wide(AnnotatedString(it.first), bold) to wide(rowTime(it.second, scale), bold.copy(fontFeatureSettings = "tnum")) }
        }
        val whole = widths(1f)
        fun nowWide(scale: Float) = wide(AnnotatedString(now), Type.note.copy(fontWeight = FontWeight.SemiBold, fontSize = Type.note.fontSize * scale))
        val asked = with(density) { ROW_SIZE.toPx() } / density.density
        val larger = density.fontScale > 1.01f
        /** The largest scale at which [taken] of every row fits in [words] dp; with "Now" where it fits after [beside]. */
        fun fit(room: RowRoom, twoLines: Boolean, words: Float, taken: (Pair<Float, Float>) -> Float, beside: (Pair<Float, Float>) -> Float): RowFit {
            var scale = 1f; var now = whole
            while (now.maxOf(taken) > words && scale > 0.5f) { scale = minOf(scale - 0.01f, scale * words / now.maxOf(taken) + 0.02f); now = widths(scale) }
            val below = now.map { beside(it) + nowWide(1f) + room.now > words }
            var small = 1f
            if (below.any { it }) { val left = words - now.maxOf { it.second } - room.now; while (small > 0.6f && nowWide(small) > left) small -= 0.02f }
            return RowFit(room, twoLines, scale, below, small)
        }
        fun one(room: RowRoom) = fit(room, false, room.words(width.value) - room.gap, { it.first + it.second }, { it.first + it.second })
        fun two(room: RowRoom) = fit(room, true, room.words(width.value), { maxOf(it.first, it.second) }, { it.first })
        val loose = one(RowRoom.LOOSE); val tight = one(RowRoom.TIGHT)
        val least = if (larger) asked * KEPT else EASY
        when {
            loose.scale == 1f && loose.below.none { it } -> loose
            tight.scale * asked >= least -> tight
            !larger -> one(RowRoom.BARE).let { if (it.scale * asked >= LEAST) it else two(RowRoom.TIGHT) }
            else -> two(RowRoom.TIGHT).let { if (it.scale >= KEPT) it else two(RowRoom.BARE) }
        }
    }
}

private val ROW_SIZE = 16.sp
private fun rowStyle(scale: Float) = Type.row.copy(fontSize = ROW_SIZE * scale)

/** "3:14" at the row's size, "PM" small and light beside it. */
private fun rowTime(time: String, scale: Float): AnnotatedString {
    val cut = time.indexOf(' ')
    return if (cut > 0) buildAnnotatedString {
        append(time.substring(0, cut))
        withStyle(SpanStyle(fontSize = 11.sp * scale, fontWeight = FontWeight.Normal)) { append(time.substring(cut)) }
    } else AnnotatedString(time)
}

/**
 * One of the day's six times. One highlight only: the next prayer's row is tinted gold with gold text. The prayer we
 * are in has no fill: full white, with a small gold "Now" after its name. Those gone by are grey.
 */
@Composable
internal fun PrayerRow(p: Prayer, name: String, time: String, fit: RowFit, isCurrent: Boolean, isNext: Boolean, isPast: Boolean,
    /** How far the day's light has come to this time's sign, and [pane] how far the gold pane has come from the time before (1: there). */
    light: () -> Float = { 1f }, pane: () -> Float = { 1f }) {
    val text = when {
        isNext -> Gold
        isCurrent -> Ink
        isPast -> Quiet
        else -> Ink.copy(alpha = if (p.isPrayer) 1f else 0.85f)
    }
    val style = rowStyle(fit.scale).copy(fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Medium)
    val room = fit.room
    val under = isCurrent && fit.below[p.ordinal]
    val nameText = @Composable { Text(name, style = style, color = text, maxLines = 1, softWrap = false) }
    val timeText = @Composable {
        Text(rowTime(time, fit.scale), style = style.copy(fontFeatureSettings = "tnum"), color = text, maxLines = 1, softWrap = false)
    }
    val now = @Composable {
        Text(stringResource(R.string.now), style = Type.note.copy(fontWeight = FontWeight.SemiBold, fontSize = Type.note.fontSize * (if (under && !fit.nowAlone) fit.nowScale else 1f)),
            color = Gold, maxLines = 1, softWrap = false)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(room.gap.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .drawBehind {
                if (isNext) translate(top = -(size.height + 2.dp.toPx()) * (1f - pane().coerceIn(0f, 1f))) { drawRoundRect(Gold.copy(alpha = 0.20f), cornerRadius = CornerRadius(15.dp.toPx())) }
            }
            .padding(horizontal = room.side.dp, vertical = if (under || fit.twoLines) 4.dp else 0.dp),
    ) {
        if (room.sign > 0f) PrayerSky(p, Modifier.size(room.sign.dp), alpha = if (isPast) 0.55f else 1f, arrived = { light().coerceIn(0f, 1f) })
        if (fit.twoLines) Column(Modifier.weight(1f)) {
            WordsAndNow(nameText, if (isCurrent && !under) now else null, room.now.dp)
            WordsAndNow(timeText, if (under && !fit.nowAlone) now else null, room.now.dp)
            if (under && fit.nowAlone) now()
        } else {
            Column(Modifier.weight(1f)) {
                WordsAndNow(nameText, if (isCurrent && !under) now else null, room.now.dp)
                if (under) now()
            }
            timeText()
        }
    }
}

/** [words], and "Now" after them where the prayer is the current one and has it there. */
@Composable
private fun WordsAndNow(words: @Composable () -> Unit, now: (@Composable () -> Unit)?, gap: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) { words(); now?.invoke() }
}

/** One of the two tools side by side: its sign, what it says now (the bearing, today's count), its name. */
@Composable
private fun ToolTile(@DrawableRes icon: Int, tint: Color, value: String, spoken: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // (0.35, the owner: "use icons where possible ... don't overdo it") The Kaaba and the beads, with their figure, and
    // no word under them: a round screen has little room, and TalkBack reads the tile's whole name ([spoken]).
    Row(
        modifier.heightIn(min = 52.dp).pressable(PlatterShape, Platter, onClick = onClick).semantics { contentDescription = spoken }
            .padding(start = Screen.dp(8f, 10f), end = Screen.dp(9f, 12f), top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        // (No figure yet, nothing counted today: the sign alone, in the tile's middle.)
        horizontalArrangement = if (value.isEmpty()) Arrangement.Center else Arrangement.Start,
    ) {
        RoundSign(icon, tint, size = Screen.dp(26f, 30f))
        if (value.isNotEmpty()) {
            // The figure at its size, smaller where it would not fit beside the sign (the smallest watches, a count in
            // the thousands): never cut at the tile's edge.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).padding(start = 4.dp), contentAlignment = Alignment.CenterEnd) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val want = Screen.sp(17f, 20f)
                val room = with(LocalDensity.current) { maxWidth.roundToPx() }
                val size = remember(value, want, room) {
                    var v = want.value
                    while (v > 11f && measurer.measure(value, Type.numeral(value, v.sp), maxLines = 1, softWrap = false).size.width > room) v -= 0.5f
                    v.sp
                }
                Numeral(value, size)
            }
        }
    }
}
