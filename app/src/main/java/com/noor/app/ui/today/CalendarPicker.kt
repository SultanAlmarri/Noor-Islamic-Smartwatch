package com.noor.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.weather.phaseSign
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.geo.momentIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.WeekFields

private enum class PickerMode { DAYS, MONTHS, YEARS }

/** Which calendar the picker browses by. Remembered while the app runs, so it opens the way it was last used. */
internal object CalendarChoice { @Volatile var hijri = false }

/**
 * Month calendar with the Hijri day under every Gregorian day; the title switches to a month list and then to a
 * twelve-year grid for fast jumps. Only dates inside [DateWindow] can be chosen.
 */
@Composable
fun CalendarPicker(
    selected: LocalDate,
    today: LocalDate,
    hijriAdjust: Int,
    f: Formatter,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    startHijri: Boolean? = null,
    /** The month's timetable is asked for, for the month on show (ui/timetable); null: no such button. */
    onTimetable: ((com.noor.app.ui.timetable.TableMonth) -> Unit)? = null,
    /** (0.30) An Islamic day's capsule under the days was touched: its sheet (IslamicDaysUi). */
    onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {},
    /** (0.30) The coming great days (IslamicDaysUi.ComingContent); null: no such row. */
    onComing: (() -> Unit)? = null,
    /** (0.37) The Hijri date a day earlier or later, as in Settings; null: no such buttons. */
    onHijriStep: ((Int) -> Unit)? = null,
    /** Where the Hijri days' Moons are seen from ([EveningMoon]); null (no place yet): days without a Moon. */
    moonAt: Pair<com.noor.prayer.GeoPoint, java.time.ZoneId>? = null,
) {
    // Gregorian or Hijri (0.9.4): browse by either; any day picked opens that day's prayer times.
    var hijri by rememberSaveable { mutableStateOf(startHijri ?: CalendarChoice.hijri) }
    Column(modifier.fillMaxWidth()) {
        CalendarSwitch(hijri, f) { hijri = it; CalendarChoice.hijri = it }
        Spacer(Modifier.height(10.dp))
        if (hijri) HijriPicker(selected, today, hijriAdjust, f, onPick, onTimetable, onOpenDay, onHijriStep, moonAt) else GregorianPicker(selected, today, hijriAdjust, f, onPick, onTimetable = onTimetable, onOpenDay = onOpenDay)
        // (0.30: the times of du'a are no longer here, the owner: "I don't want to see the times of dua again on the
        // bottom"; their sign is always in the sky's corner.)
        if (onComing != null) ComingEntry(today, hijriAdjust, f, onComing, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
    }
}

@Composable
private fun CalendarSwitch(hijri: Boolean, f: Formatter, onChange: (Boolean) -> Unit) {
    // 0.14: the app's one segmented control (a full 48 dp to touch, a thumb that slides).
    com.noor.app.ui.adhan.Segmented(
        listOf(false to stringResource(R.string.calendar_gregorian), true to stringResource(R.string.calendar_hijri)), hijri, onChange,
        Modifier.padding(horizontal = 12.dp),
    )
}

@Composable
private fun GregorianPicker(
    selected: LocalDate,
    today: LocalDate,
    hijriAdjust: Int,
    f: Formatter,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    onTimetable: ((com.noor.app.ui.timetable.TableMonth) -> Unit)? = null,
    onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {},
) {
    val c = NoorTheme.colors
    var month by rememberSaveable(stateSaver = YearMonthSaver) { mutableStateOf(YearMonth.from(selected)) }
    var mode by rememberSaveable { mutableStateOf(PickerMode.DAYS) }
    var yearPage by rememberSaveable { mutableStateOf((selected.year - DateWindow.FIRST.year) / 12) }
    val firstMonth = YearMonth.from(DateWindow.FIRST)
    val lastMonth = YearMonth.from(DateWindow.LAST)

    Column(modifier.fillMaxWidth()) {
        // Title row: "November 2026 ⌄"   ‹ ›
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 8.dp)) {
            val title = when (mode) {
                PickerMode.DAYS -> f.monthYear(month)
                PickerMode.MONTHS -> f.number(month.year)
                PickerMode.YEARS -> yearRange(yearPage).let { "${f.number(it.first)} – ${f.number(it.last)}" }
            }
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                    mode = when (mode) { PickerMode.DAYS -> PickerMode.MONTHS; PickerMode.MONTHS -> PickerMode.YEARS; PickerMode.YEARS -> PickerMode.DAYS }
                    yearPage = (month.year - DateWindow.FIRST.year) / 12
                }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Icon(Icons.Rounded.ExpandMore, null, tint = c.gold, modifier = Modifier.size(22.dp).rotate(if (mode == PickerMode.DAYS) 0f else 180f))
            }
            Spacer(Modifier.weight(1f))
            val canBack = when (mode) {
                PickerMode.DAYS -> month > firstMonth
                PickerMode.MONTHS -> month.year > DateWindow.FIRST.year
                PickerMode.YEARS -> yearPage > 0
            }
            val canFwd = when (mode) {
                PickerMode.DAYS -> month < lastMonth
                PickerMode.MONTHS -> month.year < DateWindow.LAST.year
                PickerMode.YEARS -> yearRange(yearPage + 1).first <= DateWindow.LAST.year
            }
            IconButton(onClick = {
                when (mode) {
                    PickerMode.DAYS -> month = month.minusMonths(1)
                    PickerMode.MONTHS -> month = month.minusYears(1)
                    PickerMode.YEARS -> yearPage--
                }
            }, enabled = canBack) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous), tint = if (canBack) c.gold else c.textMuted.copy(alpha = 0.4f))
            }
            IconButton(onClick = {
                when (mode) {
                    PickerMode.DAYS -> month = month.plusMonths(1)
                    PickerMode.MONTHS -> month = month.plusYears(1)
                    PickerMode.YEARS -> yearPage++
                }
            }, enabled = canFwd) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_page), tint = if (canFwd) c.gold else c.textMuted.copy(alpha = 0.4f))
            }
        }
        Spacer(Modifier.height(6.dp))

        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        AnimatedContent(
            targetState = Triple(mode, month, yearPage),
            transitionSpec = {
                val (m0, mo0, y0) = initialState; val (m1, mo1, y1) = targetState
                pageTurn(same = m0 == m1, later = if (m1 == PickerMode.YEARS) y1 > y0 else mo1 > mo0, rtl)
            },
            label = "calendar",
        ) { (m, ym, yp) ->
            when (m) {
                PickerMode.DAYS -> DaysGrid(ym, selected, today, hijriAdjust, f, onPick, onOpenDay)
                PickerMode.MONTHS -> ChoiceGrid(
                    items = Month.entries.map { YearMonth.of(ym.year, it) },
                    label = { f.monthShort(it.month) },
                    isSelected = { it == YearMonth.from(selected) },
                    isCurrent = { it == YearMonth.from(today) },
                    enabled = { it in firstMonth..lastMonth },
                    onClick = { month = it; mode = PickerMode.DAYS },
                )
                PickerMode.YEARS -> ChoiceGrid(
                    items = yearRange(yp).toList(),
                    label = { f.number(it) },
                    isSelected = { it == selected.year },
                    isCurrent = { it == today.year },
                    enabled = { it in DateWindow.FIRST.year..DateWindow.LAST.year },
                    onClick = { month = YearMonth.of(it, month.month).coerceIn(firstMonth, lastMonth); mode = PickerMode.MONTHS },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // (0.25, second review: "Dates from 2021 to 2035" said how the app is made; the arrows and the years simply stop there.)
            Spacer(Modifier.weight(1f))
            GoToToday(there = mode == PickerMode.DAYS && selected == today && month == YearMonth.from(today)) { onPick(today) }
        }
        if (onTimetable != null) com.noor.app.ui.timetable.TimetableEntry({ onTimetable(com.noor.app.ui.timetable.TableMonth.Gregorian(month)) }, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
    }
}

/** "Go to today"; where today is chosen and its month on show ([there]) there is nowhere to go: its room is kept, so that nothing moves. */
@Composable
private fun GoToToday(there: Boolean, onClick: () -> Unit) {
    TextButton(onClick, if (there) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier, enabled = !there) {
        Text(stringResource(R.string.go_to_today), color = NoorTheme.colors.goldText, style = MaterialTheme.typography.titleSmall)
    }
}

private fun yearRange(page: Int): IntRange = (DateWindow.FIRST.year + page * 12).let { it until it + 12 }

/**
 * How either calendar turns: a later page comes in from the side its arrow is on, the old one goes out on the other;
 * between days, months and years ([same] false) they change in place.
 *
 * (0.36) Compose's slides are in screen pixels, not mirrored right to left: in Arabic and Urdu the next month (whose arrow
 * is on the left there) now comes in from the left. Until 0.35 it came in from the right.
 */
private fun pageTurn(same: Boolean, later: Boolean, rtl: Boolean): androidx.compose.animation.ContentTransform {
    if (!same) return fadeIn(tween(180)) togetherWith fadeOut(tween(120))
    val fromRight = later != rtl
    return (slideInHorizontally(tween(220)) { w -> if (fromRight) w / 3 else -w / 3 } + fadeIn(tween(220))) togetherWith
        (slideOutHorizontally(tween(180)) { w -> if (fromRight) -w / 3 else w / 3 } + fadeOut(tween(150)))
}

/**
 * The same calendar by Hijri month (Umm al-Qura with the user's adjustment): the Hijri day large, the Gregorian day
 * small beneath; the title opens the twelve months, then the years. Only days inside [DateWindow] can be chosen.
 */
@Composable
private fun HijriPicker(selected: LocalDate, today: LocalDate, adjust: Int, f: Formatter, onPick: (LocalDate) -> Unit, onTimetable: ((com.noor.app.ui.timetable.TableMonth) -> Unit)? = null,
                        onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {}, onHijriStep: ((Int) -> Unit)? = null,
                        moonAt: Pair<com.noor.prayer.GeoPoint, java.time.ZoneId>? = null) {
    val c = NoorTheme.colors
    val first = remember(adjust) { com.noor.prayer.HijriMonth.of(DateWindow.FIRST, adjust) }
    val last = remember(adjust) { com.noor.prayer.HijriMonth.of(DateWindow.LAST, adjust) }
    var month by rememberSaveable(stateSaver = HijriMonthSaver) { mutableStateOf(com.noor.prayer.HijriMonth.of(selected, adjust)) }
    var mode by rememberSaveable { mutableStateOf(PickerMode.DAYS) }
    var yearPage by rememberSaveable { mutableStateOf((month.year - first.year) / 12) }
    fun monthName(m: com.noor.prayer.HijriMonth) = f.hijriMonth(m.month)
    val era = f.era
    // (26 December 2026) The Moons its days stand on, worked out off the main thread, for the month on show and for both
    // beside it: a month that slides in brings its own. (With the correction they were worked out for: after − or + those of a day
    // before or after stay until the new ones are there, a sliver's difference, where the days stood bare for a moment.)
    val moons = remember(moonAt) { androidx.compose.runtime.mutableStateMapOf<com.noor.prayer.HijriMonth, Pair<Int, List<EveningMoon>>>() }
    LaunchedEffect(month, moons, adjust) {
        val (point, zone) = moonAt ?: return@LaunchedEffect
        for (m in listOf(month, month.plus(1), month.plus(-1))) if (moons[m]?.first != adjust && m in first..last) {
            fun work() = EveningMoon.of(m.days(adjust), zone, point)
            moons[m] = adjust to (if (SkyCompute.synchronous) work() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { work() })
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 8.dp)) {
            val title = when (mode) {
                // (0.30 review: "Dhu al-Hijjah 1448 AH" was cut; the month's own title needs no era, the year says it.)
                PickerMode.DAYS -> "${monthName(month)} ${f.number(month.year)}"
                PickerMode.MONTHS -> "${f.number(month.year)} $era"
                PickerMode.YEARS -> (first.year + yearPage * 12).let { y -> "${f.number(y)} – ${f.number(minOf(y + 11, last.year))} $era" }
            }
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        mode = when (mode) { PickerMode.DAYS -> PickerMode.MONTHS; PickerMode.MONTHS -> PickerMode.YEARS; PickerMode.YEARS -> PickerMode.DAYS }
                        yearPage = (month.year - first.year) / 12
                    }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Rounded.ExpandMore, null, tint = c.gold, modifier = Modifier.size(22.dp).rotate(if (mode == PickerMode.DAYS) 0f else 180f))
                }
            }
            val canBack = when (mode) { PickerMode.DAYS -> month > first; PickerMode.MONTHS -> month.year > first.year; PickerMode.YEARS -> yearPage > 0 }
            val canFwd = when (mode) { PickerMode.DAYS -> month < last; PickerMode.MONTHS -> month.year < last.year; PickerMode.YEARS -> first.year + (yearPage + 1) * 12 <= last.year }
            IconButton(onClick = {
                when (mode) { PickerMode.DAYS -> month = month.plus(-1); PickerMode.MONTHS -> month = month.plus(-12).coerceAtLeast(first); PickerMode.YEARS -> yearPage-- }
            }, enabled = canBack) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous), tint = if (canBack) c.gold else c.textMuted.copy(alpha = 0.4f))
            }
            IconButton(onClick = {
                when (mode) { PickerMode.DAYS -> month = month.plus(1); PickerMode.MONTHS -> month = month.plus(12).coerceAtMost(last); PickerMode.YEARS -> yearPage++ }
            }, enabled = canFwd) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_page), tint = if (canFwd) c.gold else c.textMuted.copy(alpha = 0.4f))
            }
        }
        Spacer(Modifier.height(6.dp))
        // (25 December 2026) Turned as the Gregorian months are; it jumped.
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        AnimatedContent(
            targetState = Triple(mode, month, yearPage),
            transitionSpec = {
                val (m0, mo0, y0) = initialState; val (m1, mo1, y1) = targetState
                pageTurn(same = m0 == m1, later = if (m1 == PickerMode.YEARS) y1 > y0 else mo1 > mo0, rtl)
            },
            label = "hijriCalendar",
        ) { (m, hm, yp) ->
            when (m) {
                PickerMode.DAYS -> HijriDaysGrid(hm, selected, today, adjust, f, onPick, onOpenDay, onMoons = moonAt != null, moons = moons[hm]?.second)
                PickerMode.MONTHS -> ChoiceGrid(
                    items = (1..12).map { com.noor.prayer.HijriMonth(hm.year, it) },
                    label = { monthName(it) },
                    isSelected = { it == com.noor.prayer.HijriMonth.of(selected, adjust) },
                    isCurrent = { it == com.noor.prayer.HijriMonth.of(today, adjust) },
                    enabled = { it in first..last },
                    onClick = { month = it; mode = PickerMode.DAYS },
                    columns = 2,
                )
                PickerMode.YEARS -> ChoiceGrid(
                    items = ((first.year + yp * 12)..minOf(first.year + yp * 12 + 11, last.year)).toList(),
                    label = { f.number(it) },
                    isSelected = { it == com.noor.prayer.HijriMonth.of(selected, adjust).year },
                    isCurrent = { it == com.noor.prayer.HijriMonth.of(today, adjust).year },
                    enabled = { it in first.year..last.year },
                    onClick = { y -> month = com.noor.prayer.HijriMonth(y, month.month).let { if (it < first) first else if (it > last) last else it }; mode = PickerMode.MONTHS },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        val there = mode == PickerMode.DAYS && selected == today && month == com.noor.prayer.HijriMonth.of(today, adjust)
        if (onHijriStep == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_hijri_note), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                modifier = Modifier.weight(1f).padding(start = 12.dp))
            GoToToday(there) { onPick(today) }
        } else HijriNote(there, adjust, f, onHijriStep) { onPick(today) }
        if (onTimetable != null) com.noor.app.ui.timetable.TimetableEntry({ onTimetable(com.noor.app.ui.timetable.TableMonth.Hijri(month)) }, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
    }
}

/**
 * (0.37) "A month may start a day apart by local moon sighting", and beside it the − and + that put it right, the same as in
 * Settings → Prayer times (a first-time user read the sentence, touched it, and took it that nothing could be done). The
 * buttons stand still: while another month is on show "Go to today" takes the sentence's place, not theirs.
 */
@Composable
private fun HijriNote(there: Boolean, adjust: Int, f: Formatter, onStep: (Int) -> Unit, onToday: () -> Unit) {
    val c = NoorTheme.colors
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val note = @Composable { m: Modifier ->
        Box(m, contentAlignment = Alignment.CenterStart) {
            Text(stringResource(R.string.calendar_hijri_note), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                modifier = (if (there) Modifier else Modifier.alpha(0f).clearAndSetSemantics { }).padding(horizontal = 12.dp))
            if (!there) GoToToday(false, onToday)
        }
    }
    @Composable fun days(d: Int) = androidx.compose.ui.res.pluralStringResource(R.plurals.days_signed, kotlin.math.abs(d), f.signed(d))
    val stepper = @Composable {
        com.noor.app.ui.settings.Stepper(stringResource(R.string.hijri_adjust), days(adjust), { onStep(-1) }, { onStep(+1) }, widest = (-2..2).map { days(it) })
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 6.dp).testTag("hijri_note")) {
        if (maxWidth / scale >= 300.dp) Row(verticalAlignment = Alignment.CenterVertically) { note(Modifier.weight(1f)); stepper() }
        else Column { note(Modifier.fillMaxWidth()); Box(Modifier.padding(start = 12.dp, top = 4.dp)) { stepper() } }
    }
}

@Composable
private fun HijriDaysGrid(month: com.noor.prayer.HijriMonth, selected: LocalDate, today: LocalDate, adjust: Int, f: Formatter, onPick: (LocalDate) -> Unit,
                          onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {}, onMoons: Boolean = false, moons: List<EveningMoon>? = null) {
    val c = NoorTheme.colors
    val firstDow = WeekFields.of(f.locale).firstDayOfWeek
    val dates = remember(month, adjust) { month.days(adjust) }
    // (26 December 2026) The Hijri month is the Moon's: each day stands on the Moon of its evening. Where they are not
    // worked out yet they come up softly, and the numbers have their colours from the first frame.
    val risen = androidx.compose.animation.core.animateFloatAsState(if (moons != null) 1f else 0f, tween(180), label = "moons")
    val ink = if (!onMoons) null else if (c.isDark) MoonInk.Night else MoonInk.Day
    Column {
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                val d = firstDow.plus(i.toLong())
                Text(f.weekdayShort(d), Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Clip,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = if (f.arabic) 9.sp else 11.sp),
                    color = if (d == DayOfWeek.FRIDAY) c.goldText else c.textMuted)
            }
        }
        Spacer(Modifier.height(6.dp))
        val lead = ((dates.first().dayOfWeek.value - firstDow.value) + 7) % 7
        // (0.30) Always six rows, so that the calendar keeps its height from month to month.
        val rows = 6
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val i = r * 7 + col - lead
                    Box(Modifier.weight(1f).aspectRatio(0.92f), contentAlignment = Alignment.Center) {
                        dates.getOrNull(i)?.let { date ->
                            // The Gregorian day beneath; on the 1st of a Gregorian month (or the first cell), its month too.
                            val g = when {
                                date.dayOfMonth != 1 && i != 0 -> f.number(date.dayOfMonth)
                                f.other != null -> f.shortDate(date)
                                else -> "${f.number(date.dayOfMonth)} ${f.monthShort(date.month).take(if (f.arabic) 6 else 3)}"
                            }
                            DayCell(date, date == selected, date == today, date in DateWindow, HijriDate.of(date, adjust), f,
                                primary = f.number(i + 1), secondary = g, secondaryAccent = date.dayOfMonth == 1,
                                moon = moons?.getOrNull(i), ink = ink, risen = { risen.value }) { onPick(date) }
                        }
                    }
                }
            }
        }
        MonthDaysLine(remember(dates, adjust) { dayRuns(dates, adjust) }, selected, adjust, hijriDays = true, f = f, onOpen = onOpenDay)
    }
}

private val HijriMonthSaver = androidx.compose.runtime.saveable.Saver<com.noor.prayer.HijriMonth, String>(
    { "${it.year}-${it.month}" }, { s -> s.split('-').let { com.noor.prayer.HijriMonth(it[0].toInt(), it[1].toInt()) } })

@Composable
private fun DaysGrid(
    ym: YearMonth, selected: LocalDate, today: LocalDate, hijriAdjust: Int, f: Formatter, onPick: (LocalDate) -> Unit,
    onOpenDay: (com.noor.prayer.calendar.IslamicEvent) -> Unit = {},
) {
    val c = NoorTheme.colors
    val firstDow = WeekFields.of(f.locale).firstDayOfWeek
    val days = (0 until 7).map { firstDow.plus(it.toLong()) }
    Column {
        Row(Modifier.fillMaxWidth()) {
            for (d in days) Text(
                f.weekdayShort(d), Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Clip,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = if (f.arabic) 9.sp else 11.sp),
                color = if (d == DayOfWeek.FRIDAY) c.goldText else c.textMuted,
            )
        }
        Spacer(Modifier.height(6.dp))
        val lead = ((ym.atDay(1).dayOfWeek.value - firstDow.value) + 7) % 7
        val cells = lead + ym.lengthOfMonth()
        // (0.30) Always six rows, so that the calendar keeps its height from month to month.
        val rows = 6
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNum = r * 7 + col - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(0.92f), contentAlignment = Alignment.Center) {
                        if (dayNum in 1..ym.lengthOfMonth()) {
                            val date = ym.atDay(dayNum)
                            DayCell(date, date == selected, date == today, date in DateWindow, HijriDate.of(date, hijriAdjust), f) { onPick(date) }
                        }
                    }
                }
            }
        }
        val days = remember(ym) { (1..ym.lengthOfMonth()).map { ym.atDay(it) } }
        MonthDaysLine(remember(days, hijriAdjust) { dayRuns(days, hijriAdjust) }, selected, hijriAdjust, hijriDays = false, f = f, onOpen = onOpenDay)
    }
}

@Composable
private fun DayCell(
    date: LocalDate, isSelected: Boolean, isToday: Boolean, enabled: Boolean, hijri: HijriDate, f: Formatter,
    primary: String? = null, secondary: String? = null, secondaryAccent: Boolean = false,
    /** The day stands on the Moon ([ink] its colours; null: it does not); [moon] once it is worked out, [risen] how far it has come up. */
    moon: EveningMoon? = null, ink: MoonInk? = null, risen: () -> Float = { 1f }, onClick: () -> Unit,
) {
    val c = NoorTheme.colors
    val onMoon = ink != null && enabled
    val fg = when {
        // (On its Moon the chosen day is a gold ring, so that the Moon stays seen.)
        onMoon -> if (isToday) ink!!.accent else ink!!.number
        isSelected -> c.onGold
        !enabled -> c.textMuted.copy(alpha = 0.35f)
        // (26 December 2026) Today is a gold number by either calendar (it was a thin ring): a ring is the chosen day's.
        isToday -> c.goldText
        else -> c.textPrimary
    }
    // (0.30 review) A Hijri month's first day carries its short name, never one two months share ("Dhu", "Rabi'", "Jumad").
    val hijriLabel = if (hijri.day == 1) hijriShort(hijri.month, f) else f.number(hijri.day)
    // 0.15: the year's great days (Ramadan's first, the two Eids, Arafah, the new year, Ashura) carry a gold dot.
    val occasion = occasionOf(hijri)
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
    // The circle (chosen, the touch) under the day's two numbers.
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .then(if (onMoon) Modifier.drawBehind {
                // (A new Moon is a dark one like its neighbours, without the rim the Moon page's sign has.)
                if (moon != null) risen().let { a ->
                    if (moon.lit <= 0.01f) drawCircle(ink!!.dark.copy(alpha = a), 18.5.dp.toPx())
                    else phaseSign(center, 18.5.dp.toPx(), moon.lit, moon.litRight, ink!!.lit.copy(alpha = a), ink.dark.copy(alpha = a))
                }
                if (isSelected) drawCircle(c.gold, size.minDimension / 2 - 1.25.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
            } else if (isSelected) Modifier.background(c.gold) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                this.selected = isSelected
                contentDescription = f.weekday(date) + " " + f.gregorianDate(date) + ", " + f.hijri(hijri) + (occasion?.let { ", " + f.event(it) } ?: "")
            },
    )
    // (0.21) The numbers are not cut to the circle: a month's name under its first day ("10 December" in Arabic, in
    // the Hijri view) is wider than the circle and was cut off. It runs a little past it, into the gap between days.
    Column(
        Modifier.wrapContentWidth(unbounded = true),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(primary ?: f.number(date.dayOfMonth), style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 18.sp),
            color = fg, fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal)
        val accent = if (secondary != null) secondaryAccent else hijri.day == 1
        Text(secondary ?: hijriLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
            color = when { onMoon -> if (accent) ink!!.accent else ink!!.small; isSelected -> c.onGold.copy(alpha = 0.75f); accent -> c.goldText; else -> c.textMuted },
            maxLines = 1, softWrap = false)
    }
    // (0.30) Each kind of day its own colour (EventLook: the colour of its sign in the line under the days and in its
    // sheet); a day of a span (the last ten nights, the White Days) a smaller dot than a single great day.
    // (0.30 review) Not on the chosen day: its gold disc says enough, and the line under the days names it.
    if (occasion != null && !isSelected) {
        val mark = EventLook.mark(occasion)
        Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp).size(if (occasion.span) 5.dp else 7.dp).clip(CircleShape).background(mark))
    }
    }
}

/**
 * The Moon a day of the Hijri calendar stands on: the app's own Moon at nine in that evening at the user's place, as in the
 * Moon page's calendar. [litRight]: its lit side as it is seen from there, the other way round south of the equator.
 */
internal class EveningMoon(val lit: Float, val litRight: Boolean) {
    companion object {
        fun of(dates: List<LocalDate>, zone: java.time.ZoneId, point: com.noor.prayer.GeoPoint): List<EveningMoon> = dates.map { d ->
            val s = com.noor.prayer.astro.Moon.at(d.atTime(21, 0).momentIn(zone), point)
            EveningMoon(s.illuminated.toFloat(), s.waxing != (point.latitude < 0))
        }
    }
}

/** The colours of a day on its Moon: every number at least 4.5:1 on the lit part and on the dark one (HijriMoonsTest). */
internal enum class MoonInk(val dark: androidx.compose.ui.graphics.Color, val lit: androidx.compose.ui.graphics.Color, val number: androidx.compose.ui.graphics.Color,
                            val small: androidx.compose.ui.graphics.Color, val accent: androidx.compose.ui.graphics.Color) {
    Night(androidx.compose.ui.graphics.Color(0xFF252E42), androidx.compose.ui.graphics.Color(0xFF47526B), androidx.compose.ui.graphics.Color(0xFFF5F2EA),
        androidx.compose.ui.graphics.Color(0xFFC6CCD8), androidx.compose.ui.graphics.Color(0xFFE8CB8E)),
    Day(androidx.compose.ui.graphics.Color(0xFFC9CEDC), androidx.compose.ui.graphics.Color(0xFFEDEFF6), androidx.compose.ui.graphics.Color(0xFF17191F),
        androidx.compose.ui.graphics.Color(0xFF3F4552), androidx.compose.ui.graphics.Color(0xFF654A17)),
}

/** A Hijri month's short name, unambiguous (the two Rabi's, the two Jumadas, Dhu al-Qa'dah and Dhu al-Hijjah). */
internal fun hijriShort(month: Int, f: Formatter): String = f.other?.let { f.digits(it.hijriMonth(month, short = true)) } ?: when (month) {
    1 -> if (f.arabic) "محرّم" else "Muh."
    2 -> if (f.arabic) "صفر" else "Safar"
    3 -> if (f.arabic) "ربيع\u00A0" + f.number(1) else "Rab.\u00A0I"
    4 -> if (f.arabic) "ربيع\u00A0" + f.number(2) else "Rab.\u00A0II"
    5 -> if (f.arabic) "جمادى\u00A0" + f.number(1) else "Jum.\u00A0I"
    6 -> if (f.arabic) "جمادى\u00A0" + f.number(2) else "Jum.\u00A0II"
    7 -> if (f.arabic) "رجب" else "Rajab"
    8 -> if (f.arabic) "شعبان" else "Sha‘b."
    9 -> if (f.arabic) "رمضان" else "Ram."
    10 -> if (f.arabic) "شوّال" else "Shaw."
    11 -> if (f.arabic) "القعدة" else "Dhul-Q."
    else -> if (f.arabic) "الحجة" else "Dhul-H."
}

/** The significant day of the Islamic year a Hijri date is or falls in, if any (0.27: spans and the White Days too). */
internal fun occasionOf(h: HijriDate): com.noor.prayer.calendar.IslamicEvent? =
    com.noor.prayer.calendar.IslamicEvent.on(h.month, h.day)

@Composable
private fun <T> ChoiceGrid(
    items: List<T>, label: (T) -> String, isSelected: (T) -> Boolean, isCurrent: (T) -> Boolean, enabled: (T) -> Boolean, onClick: (T) -> Unit,
    columns: Int = 3,
) {
    val c = NoorTheme.colors
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in items.chunked(columns)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (it in row) {
                    val sel = isSelected(it); val on = enabled(it)
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                            .then(if (sel) Modifier.background(c.gold) else Modifier)
                            .clickable(enabled = on) { onClick(it) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label(it), style = MaterialTheme.typography.titleMedium, maxLines = 1,
                            color = when { sel -> c.onGold; !on -> c.textMuted.copy(alpha = 0.35f); isCurrent(it) -> c.goldText; else -> c.textPrimary })
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val YearMonthSaver = androidx.compose.runtime.saveable.Saver<YearMonth, String>({ it.toString() }, { YearMonth.parse(it) })
