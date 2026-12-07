package com.noor.app.ui.dua

import androidx.compose.foundation.Canvas
import com.noor.app.ui.components.uiWords
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.R
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.Hairline
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.DuaWindow
import com.noor.prayer.dua.Evidence
import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.NightMarks
import com.noor.prayer.dua.Role as TextRole
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The names of the page's items, in the user's language. */
object DuaNames {
    fun of(kind: DuaTime): Int = of(DuaItem.of(kind))
    fun of(item: DuaItem): Int = when (item) {
        DuaItem.LAST_THIRD -> R.string.dua_last_third
        DuaItem.MIDNIGHT -> R.string.dua_midnight
        DuaItem.DAWUD -> R.string.dua_dawud
        DuaItem.FRIDAY -> R.string.dua_friday
        DuaItem.ARAFAH -> R.string.dua_arafah
        DuaItem.LAST_TEN -> R.string.dua_last_ten
        DuaItem.FASTING -> R.string.dua_fasting
        DuaItem.ADHAN -> R.string.dua_adhan
        DuaItem.AFTER_PRAYER -> R.string.dua_after_prayer
        DuaItem.PROSTRATION -> R.string.dua_prostration
    }
}

/** "1 h 20 min", "35 min", in the user's numerals. */
@Composable
internal fun duaDuration(d: Duration, f: Formatter): String {
    val (h, m) = f.hoursMinutes(d)
    return if (h > 0) stringResource(R.string.hours_minutes, f.number(h.toInt()), f.number(m.toInt())) else stringResource(R.string.minutes_only, f.number(m.toInt()))
}

/** (0.27) The page "Times of du'a", opened from the home screen's sign or from the date sheet. */
@Composable
fun DuaScreen(contentPadding: PaddingValues, onBack: () -> Unit, vm: DuaViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val u = ui ?: return
    // The clock to the second, read only where seconds are shown (the countdown and the bars), never by the page.
    val tick = produceState(Instant.now()) { while (true) { delay(1000L - System.currentTimeMillis() % 1000L); value = Instant.now() } }
    DuaContent(contentPadding, u, clock = { tick.value }, onBack = onBack, onDawudCount = { vm.setDawudFromIsha(it == com.noor.prayer.dua.DawudCount.ISHA) })
}

/**
 * The page for a given state (stateless, so tests can render any moment): what is under way now and the time left
 * (or what comes next); tonight, Maghrib to Fajr, with midnight and the last third; the prayer of Dawud tonight; the
 * times of the year; the times in every prayer. Every item opens its evidence ([EvidenceSheetContent]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuaContent(contentPadding: PaddingValues, u: DuaUi, clock: () -> Instant, onBack: () -> Unit, initialSheet: DuaItem? = null,
               onDawudCount: (com.noor.prayer.dua.DawudCount) -> Unit = {}) {
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = remember(ar, uiw, u.settings.numerals, u.settings.timeFormat) { Formatter(ar, u.settings.numerals, u.settings.timeFormat, uiw) }
    var sheet by rememberSaveable { mutableStateOf(initialSheet) }
    val open: (DuaItem) -> Unit = { sheet = it }
    val zone = u.zone
    NoorPage(stringResource(R.string.dua_title), contentPadding, onBack = onBack) {
        if (zone == null) {
            Text(stringResource(R.string.today_set_location_body), style = MaterialTheme.typography.bodyLarge, color = NoorTheme.colors.textSecondary)
            return@NoorPage
        }
        NowCard(u, zone, f, clock, open)
        // (0.35) Tonight and the prayer of Dawud in one card, on one line of time (NightSky.kt).
        val n = u.night; val plan = u.dawud
        if (n != null && plan != null) Group(stringResource(R.string.dua_tonight)) { TonightCard(n, plan, zone, f, clock, open, onDawudCount) }
        Group(stringResource(R.string.dua_year)) {
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                val kinds = listOf(DuaTime.FRIDAY_AFTER_ASR, DuaTime.ARAFAH, DuaTime.LAST_TEN_NIGHT, DuaTime.FASTING)
                kinds.forEachIndexed { i, k ->
                    if (i > 0) Hairline(inset = 64.dp)
                    YearRow(k, u.next[k], u, zone, f, open)
                }
            }
        }
        Group(stringResource(R.string.dua_prayer)) {
            GlassCard(Modifier.fillMaxWidth(), padding = 0.dp, corner = 24.dp) {
                listOf(DuaItem.ADHAN, DuaItem.AFTER_PRAYER, DuaItem.PROSTRATION).forEachIndexed { i, item ->
                    if (i > 0) Hairline(inset = 16.dp)
                    QuietRow(stringResource(DuaNames.of(item))) { open(item) }
                }
            }
        }
    }
    val shown = sheet
    if (shown != null) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        NoorSheet({ sheet = null }, state) {
            EvidenceSheetContent(shown, f, Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title)
        content()
    }
}

/** The small ⓘ that says an item has its evidence: the whole row opens it, the sign shows that it does. */
@Composable
private fun InfoMark(modifier: Modifier = Modifier) {
    Icon(Icons.Outlined.Info, null, tint = NoorTheme.colors.goldText, modifier = modifier.size(20.dp))
}

/** The disc of gold sky with the raised hands: the page's own sign, as on the home screen. */
@Composable
private fun HandsDisc(size: androidx.compose.ui.unit.Dp, look: IconTileLook = DuaLook) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
        drawCircle(Color.White.copy(alpha = 0.18f), r, center, style = Stroke(0.8.dp.toPx()))
        with(DuaHands) { drawHands(center, r * 1.12f, look.glyph) }
    }
}

/** The countdown: h:mm:ss in the user's numerals, read from the clock in a scope of its own. */
@Composable
private fun Countdown(end: Instant, clock: () -> Instant, f: Formatter) {
    val c = NoorTheme.colors
    val text = f.timer(Duration.between(clock(), end))
    val cut = text.lastIndexOf(':').takeIf { it > 0 } ?: text.length
    val style = MaterialTheme.typography.displayMedium.merge(Tabular).copy(fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.clearAndSetSemantics { contentDescription = text }) {
            Text(text.substring(0, cut), style = style, color = c.textPrimary, maxLines = 1)
            Text(text.substring(cut), style = style, color = c.textMuted, maxLines = 1)
        }
    }
}

/**
 * (0.35) A span of time as a bar: the part gone filled (gold while a time of du'a is under way, silver while it is awaited),
 * a glowing head where now stands, and the span's two ends at its ends. Drawn from the clock, never recomposed.
 */
@Composable
private fun SpanBar(from: Instant, to: Instant, lit: Boolean, clock: () -> Instant, zone: ZoneId, f: Formatter) {
    val c = NoorTheme.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fill = if (lit) c.gold else c.textSecondary
    Canvas(Modifier.fillMaxWidth().height(16.dp).clearAndSetSemantics { }) {
        val total = Duration.between(from, to).seconds.coerceAtLeast(1).toFloat()
        val p = (Duration.between(from, clock()).seconds / total).coerceIn(0f, 1f)
        val h = 6.dp.toPx(); val y = (size.height - h) / 2f
        drawRoundRect(c.textMuted.copy(alpha = if (c.isDark) 0.24f else 0.18f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        val wpx = (size.width * p).coerceAtLeast(h)
        val left = if (rtl) size.width - wpx else 0f
        drawRoundRect(
            Brush.horizontalGradient(listOf(fill.copy(alpha = 0.45f), fill), startX = if (rtl) size.width else 0f, endX = if (rtl) size.width - wpx else wpx),
            Offset(left, y), Size(wpx, h), CornerRadius(h / 2),
        )
        val head = Offset(if (rtl) size.width - wpx + h / 2 else wpx - h / 2, size.height / 2f)
        drawCircle(Brush.radialGradient(listOf(fill.copy(alpha = 0.55f), fill.copy(alpha = 0f)), head, 8.dp.toPx()), 8.dp.toPx(), head)
        drawCircle(c.background, 5.dp.toPx(), head)
        drawCircle(fill, 3.5.dp.toPx(), head)
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(f.timeAt(from, zone), style = MaterialTheme.typography.bodySmall.merge(Tabular), color = c.textMuted, modifier = Modifier.weight(1f))
        Text(f.timeAt(to, zone), style = MaterialTheme.typography.bodySmall.merge(Tabular), color = c.textMuted)
    }
}

/** The page's sign, ringed by how much of the span on show is gone (the same as the bar under it). */
@Composable
private fun RingedHands(from: Instant?, to: Instant?, lit: Boolean, clock: () -> Instant) {
    val c = NoorTheme.colors
    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        if (from != null && to != null) {
            val fill = if (lit) c.gold else c.textSecondary
            Canvas(Modifier.size(56.dp).clearAndSetSemantics { }) {
                val total = Duration.between(from, to).seconds.coerceAtLeast(1).toFloat()
                val p = (Duration.between(from, clock()).seconds / total).coerceIn(0f, 1f)
                val sw = 3.dp.toPx()
                val inset = sw / 2
                val arc = Size(size.width - sw, size.height - sw)
                drawArc(c.textMuted.copy(alpha = if (c.isDark) 0.24f else 0.18f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(sw))
                val sweep = 360f * p
                drawArc(fill, -90f, if (layoutDirection == LayoutDirection.Rtl) -sweep else sweep, false, Offset(inset, inset), arc, style = Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
        HandsDisc(42.dp)
    }
}

/** A day near or far: "Today", "Tomorrow", "Fri 4 Dec", "Fri 4 Dec 2027". */
@Composable
private fun dayText(d: LocalDate, today: LocalDate, f: Formatter): String = when (d) {
    today -> stringResource(R.string.today)
    today.plusDays(1) -> stringResource(R.string.tomorrow)
    else -> "${f.weekdayShort(d.dayOfWeek)} ${f.number(d.dayOfMonth)} ${f.monthShort(d.month)}" + if (d.year != today.year) " ${f.digits(d.year.toString())}" else ""
}

/** A window's name, with the night of Ramadan's last ten. */
@Composable
private fun windowName(w: DuaWindow, f: Formatter): String =
    if (w.kind == DuaTime.LAST_TEN_NIGHT && w.night > 0) stringResource(R.string.dua_last_ten_night, f.number(w.night)) else stringResource(DuaNames.of(w.kind))

/**
 * What is under way now, and the time left: the hands ringed by the time gone, its name, the countdown and the hour it
 * ends, and a bar from its start to its end. (0.35, the owner: "for the next time of dua, I want the progress to be
 * shown, like time left") When nothing is under way: what comes next, counted down the same way when it is less than a
 * day and a half away (the bar from the last time of its kind: this morning's Fajr, for tonight's last third); further
 * off, its day and hour.
 */
@Composable
private fun NowCard(u: DuaUi, zone: ZoneId, f: Formatter, clock: () -> Instant, open: (DuaItem) -> Unit) {
    val c = NoorTheme.colors
    val first = u.active.firstOrNull()
    val next = if (first == null) u.next.values.minByOrNull { it.start } else null
    val w = first ?: next ?: return
    val waitFrom = if (first == null) u.since else null
    GlassCard(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).clickable(role = Role.Button, onClick = withTick { open(DuaItem.of(w.kind)) }).testTag("dua_now"),
        highlighted = true, corner = 30.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingedHands(first?.start ?: waitFrom, first?.end ?: waitFrom?.let { w.start }, first != null, clock)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (first != null) R.string.dua_sign else R.string.dua_next), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    color = c.goldText, maxLines = 1)
                Text(windowName(w, f), style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            }
            // (0.27 review: at large text the (i) jammed into the title's first line: it has room of its own now, at the
            // card's top corner beside the small heading, where it stays whatever the title's length.)
            Spacer(Modifier.width(10.dp))
            InfoMark(Modifier.align(Alignment.Top))
        }
        Spacer(Modifier.height(14.dp))
        if (first != null) {
            Countdown(first.end, clock, f)
            val endsAt = if (first.kind == DuaTime.LAST_THIRD || first.kind == DuaTime.LAST_TEN_NIGHT) Prayer.FAJR else Prayer.MAGHRIB
            Text(stringResource(R.string.dua_left_until, f.prayerName(endsAt), f.timeAt(first.end, zone)), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            Spacer(Modifier.height(14.dp))
            SpanBar(first.start, first.end, true, clock, zone, f)
            // Another under way at the same time (a night of the last ten is in its last third too).
            u.active.drop(1).forEach { o ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(c.gold))
                    Spacer(Modifier.width(10.dp))
                    Text(windowName(o, f), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.cd_until, f.timeAt(o.end, zone)), style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = c.textSecondary)
                }
            }
        } else if (waitFrom != null) {
            val day = w.start.atZone(zone).toLocalDate()
            Countdown(w.start, clock, f)
            Text(stringResource(R.string.dua_until_begins, dayText(day, u.today!!, f) + " " + f.timeAt(w.start, zone)), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            Spacer(Modifier.height(14.dp))
            SpanBar(waitFrom, w.start, false, clock, zone, f)
        } else {
            val day = w.start.atZone(zone).toLocalDate()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(f.timeAt(w.start, zone), style = MaterialTheme.typography.displayMedium.merge(Tabular).copy(fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp),
                    color = c.textPrimary, maxLines = 1)
            }
            Text(dayText(day, u.today!!, f) + " · " + stringResource(R.string.today_in, duaDuration(Duration.between(clock(), w.start), f)),
                style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
    }
}

private fun iconOf(k: DuaTime): Pair<ImageVector, Color> = when (k) {
    DuaTime.FRIDAY_AFTER_ASR -> Icons.Rounded.Mosque to Tints.Gold
    DuaTime.ARAFAH -> Icons.Rounded.Terrain to Tints.Orange
    DuaTime.LAST_TEN_NIGHT -> Icons.Rounded.NightsStay to Tints.Indigo
    DuaTime.FASTING -> Icons.Rounded.WbTwilight to Tints.Red
    DuaTime.LAST_THIRD -> Icons.Rounded.NightsStay to Tints.Indigo
}

/** A time of the year: its sign, its name and when it is, and when it comes next (or "Now"). */
@Composable
private fun YearRow(k: DuaTime, w: DuaWindow?, u: DuaUi, zone: ZoneId, f: Formatter, open: (DuaItem) -> Unit) {
    val c = NoorTheme.colors
    val (icon, tint) = iconOf(k)
    val rule = when (k) {
        DuaTime.FRIDAY_AFTER_ASR -> stringResource(R.string.dua_friday_when)
        DuaTime.ARAFAH -> stringResource(R.string.dua_arafah_when, f.number(9))
        DuaTime.LAST_TEN_NIGHT -> stringResource(R.string.dua_last_ten_when)
        DuaTime.FASTING -> stringResource(R.string.dua_fasting_when)
        DuaTime.LAST_THIRD -> ""
    }
    val now = w != null && w.contains(u.now)
    val whenText = when {
        w == null -> null
        now -> stringResource(R.string.now) + " · " + stringResource(R.string.cd_until, f.timeAt(w.end, zone))
        else -> dayText(w.start.atZone(zone).toLocalDate(), u.today!!, f)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = withTick { open(DuaItem.of(k)) }).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.noor.app.ui.settings.IconTile(icon, tint)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(DuaNames.of(k)), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
            Text(rule, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = c.textMuted)
            // When it comes next (or that it is under way), on a line of its own: the row's words keep its width.
            if (whenText != null) Text(whenText, style = MaterialTheme.typography.bodyMedium.merge(Tabular), color = if (now) c.goldText else c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        InfoMark()
    }
}

/** A time that is not on a clock: its name, and its evidence. */
@Composable
private fun QuietRow(title: String, onClick: () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = withTick(onClick)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        InfoMark()
    }
}

/** A reference line: "Sahih al-Bukhari 1145 · Sahih Muslim 758a · Agreed upon · tr. Muhsin Khan". */
@Composable
internal fun referenceLine(e: Evidence, f: Formatter): String {
    val refs = e.sources.joinToString(" · ") { s ->
        if (f.arabic) "${s.book.ar} ${f.number(s.number)}" else "${s.book.en} ${s.number}${s.letter}"
    }
    val tr = when {
        f.arabic || e.english == null -> ""
        // (0.34) In the nine new languages the English shown is the published English translation, said in the screen's
        // language: "English translation (Muhsin Khan)" (never a translation of ours: rule 7, docs/LANGUAGES_PLAN.md 4.2).
        f.other != null -> " · " + (e.translator?.let { stringResource(R.string.dua_english_translation_by, it.en) } ?: stringResource(R.string.dua_english_translation))
        e.translator != null -> " · " + stringResource(R.string.dua_translated_by, e.translator!!.en)
        else -> ""
    }
    // (A text in one of the two Sahihs needs no grading beside its reference: "Sahih Muslim 853 · In Sahih Muslim" said it twice.)
    val grade = if (e.grade == Grade.IN_BUKHARI || e.grade == Grade.IN_MUSLIM) "" else " · " + (if (f.arabic) e.grade.ar else e.grade.en)
    return refs + grade + tr
}

/**
 * The evidence for an item: for each text, whose words they are, the Arabic (large, right to left), the published
 * English translation in English, and the reference, grading and translator on one small line. Nothing else.
 */
@Composable
fun EvidenceSheetContent(item: DuaItem, f: Formatter, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    Column(modifier.fillMaxWidth().testTag("dua_evidence"), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(stringResource(DuaNames.of(item)), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp).semantics { heading() })
        EvidenceTexts(item.evidence, f)
    }
}

/**
 * (0.30: shared with the Islamic days' sheet, ui/today/IslamicDaysUi) The texts of an item: for each, whose words they
 * are, the Arabic (large, right to left), the published English translation in English, and the reference, grading and
 * translator on one small line. A text cut at its start or its end shows "…" there.
 */
@Composable
fun EvidenceTexts(evidence: List<Evidence>, f: Formatter) {
    val c = NoorTheme.colors
    evidence.forEachIndexed { i, e ->
        if (i > 0) { Spacer(Modifier.height(18.dp)); Hairline(); Spacer(Modifier.height(4.dp)) }
        if (e.role == TextRole.VIEW) Text(stringResource(R.string.dua_view), style = MaterialTheme.typography.labelLarge, color = c.goldText, modifier = Modifier.padding(top = 12.dp))
        val arabicStyle = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 21.sp, lineHeight = 40.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Start)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(Modifier.fillMaxWidth()) {
                Text(e.chainAr, style = arabicStyle.copy(fontSize = 13.sp, lineHeight = 20.sp), color = c.textMuted, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                Text("«" + (if (e.excerpt) "… " else "") + com.noor.prayer.dua.Typeset.arabic(e.arabic) + (if (e.trails) " …" else "") + "»", style = arabicStyle, color = c.textPrimary, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        val english = e.english
        if (!f.arabic && english != null) {
            Text((if (e.englishExcerpt) "… " else "") + com.noor.prayer.dua.Typeset.english(english) + (if (e.englishTrails) " …" else ""), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp), color = c.textSecondary, modifier = Modifier.padding(top = 10.dp))
        }
        Text(referenceLine(e, f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.textMuted, modifier = Modifier.padding(top = 10.dp))
    }
}
