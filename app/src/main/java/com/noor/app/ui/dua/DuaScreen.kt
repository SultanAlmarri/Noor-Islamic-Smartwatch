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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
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
import com.noor.app.ui.components.scaleForWords
import com.noor.app.ui.components.scaled
import com.noor.app.ui.components.withTick
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Plex
import com.noor.app.ui.theme.Tabular
import com.noor.app.ui.theme.tight
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.dua.Book
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.DuaWindow
import com.noor.prayer.dua.Evidence
import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.NightMarks
import com.noor.prayer.dua.Role as TextRole
import com.noor.prayer.dua.Scholar
import com.noor.prayer.dua.Source
import com.noor.prayer.geo.dayIn
import com.noor.prayer.text.Langs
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
        DuaItem.AFTER_ADHAN -> R.string.dua_after_adhan
    }
}

/** "1 h 20 min", "35 min", in the user's numerals. */
@Composable
internal fun duaDuration(d: Duration, f: Formatter): String {
    val (h, m) = f.hoursMinutes(d)
    return when {
        h == 0L -> stringResource(R.string.minutes_only, f.number(m.toInt()))
        m == 0L -> stringResource(R.string.alarm_amount_h, f.number(h.toInt()))   // (16 December 2026) "2 h", not "2 h 0 min"
        else -> stringResource(R.string.hours_minutes, f.number(h.toInt()), f.number(m.toInt()))
    }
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
        // (0.35) The day and the night on one dial, what is under way in its middle (DuaDial.kt); the prayer of Dawud
        // tonight (DawudCard.kt); the times of the year as four tiles; the times in every prayer.
        DuaDial(u, zone, f, clock, open)
        val n = u.night; val plan = u.dawud
        if (n != null && plan != null) DawudCard(n, plan, zone, f, clock, open, onDawudCount)
        Group(stringResource(R.string.dua_year)) {
            // In the order they come (one under way first), so the dates read in order.
            val kinds = listOf(DuaTime.FRIDAY_AFTER_ASR, DuaTime.ARAFAH, DuaTime.LAST_TEN_NIGHT, DuaTime.FASTING)
                .sortedBy { k -> u.next[k]?.let { if (it.contains(u.now)) Instant.MIN else it.start } ?: Instant.MAX }
            // (Journeys, 25 December 2026) No name breaks inside a word ("Дуа постящего / ся", large text): all four are
            // written smaller, together. (Measured here, once: the tiles of a row ask each other's height first.)
            androidx.compose.foundation.layout.BoxWithConstraints {
            val names = kinds.map { stringResource(DuaNames.of(it)) }
            val style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            val density = androidx.compose.ui.platform.LocalDensity.current
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val fit = remember(names, style, constraints.maxWidth, density) {
                val room = with(density) { ((maxWidth - 12.dp) / 2 - 28.dp).roundToPx() }
                names.minOf { measurer.scaleForWords(it, style, room) }.coerceAtLeast(0.7f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                kinds.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { k -> YearTile(k, u.next[k], u, zone, f, open, style.scaled(fit), Modifier.weight(1f)) }
                    }
                }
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
            val note = if (shown == DuaItem.DAWUD) u.dawud?.let { stringResource(if (it.count == com.noor.prayer.dua.DawudCount.ISHA) R.string.dua_dawud_note_isha else R.string.dua_dawud_note_maghrib) } else null
            EvidenceSheetContent(shown, f, Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp), note)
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
internal fun HandsDisc(size: androidx.compose.ui.unit.Dp, look: IconTileLook = DuaLook) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
        drawCircle(Color.White.copy(alpha = 0.18f), r, center, style = Stroke(0.8.dp.toPx()))
        with(DuaHands) { drawHands(center, r * 1.12f, look.glyph) }
    }
}

/** The figure on the right of the card: the countdown's or the hour's. */
@Composable
private fun FigureStyle(text: String) = MaterialTheme.typography.titleLarge.merge(Tabular).copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Light).tight(text, (-0.3).sp)

/** The countdown: h:mm:ss in the user's numerals, read from the clock in a scope of its own; no wider than [room]. */
@Composable
internal fun Countdown(end: Instant, clock: () -> Instant, f: Formatter, big: Boolean = false, room: androidx.compose.ui.unit.Dp? = null) {
    val c = NoorTheme.colors
    // (Journeys, 25 December 2026) As the home screen counts: the moment less what the phone's clock shows. It ran a second short of it.
    val text = f.timer(com.noor.prayer.Countdowns.timeLeft(clock(), end))
    val cut = text.lastIndexOf(':').takeIf { it > 0 } ?: text.length
    val full = if (big) BigFigure(text) else FigureStyle(text)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val k = if (room == null) 1f else remember(text.length, full, room, density) { measurer.scaleForWords(text, full, with(density) { room.roundToPx() }, asOneLine = true) }
    val style = full.scaled(k)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.clearAndSetSemantics { contentDescription = text }) {
            Text(text.substring(0, cut), style = style, color = c.textPrimary, maxLines = 1)
            // The seconds dimmed, in Western digits only: Arabic-Indic zero is a dot, and dimmed it read as "··".
            Text(text.substring(cut), style = style, color = if (text.any { it in '0'..'9' }) c.textMuted else c.textPrimary, maxLines = 1)
        }
    }
}

/** A day near or far: "Today", "Tomorrow", "Fri 4 Dec", "Fri 4 Dec 2027". */
@Composable
internal fun dayText(d: LocalDate, today: LocalDate, f: Formatter): String = when (d) {
    today -> stringResource(R.string.today)
    today.plusDays(1) -> stringResource(R.string.tomorrow)
    else -> f.shortDate(d, weekday = true, year = d.year != today.year)
}

/** A window's name, with the night of Ramadan's last ten. */
@Composable
internal fun windowName(w: DuaWindow, f: Formatter): String =
    if (w.kind == DuaTime.LAST_TEN_NIGHT && w.night > 0) stringResource(R.string.dua_last_ten_night, f.number(w.night)) else stringResource(DuaNames.of(w.kind))

private fun iconOf(k: DuaTime): Pair<ImageVector, Color> = when (k) {
    DuaTime.FRIDAY_AFTER_ASR -> Icons.Rounded.Mosque to Tints.Gold
    DuaTime.ARAFAH -> Icons.Rounded.Terrain to Tints.Orange
    DuaTime.LAST_TEN_NIGHT -> Icons.Rounded.NightsStay to Tints.Indigo
    DuaTime.FASTING -> Icons.Rounded.WbTwilight to Tints.Red
    DuaTime.LAST_THIRD -> Icons.Rounded.NightsStay to Tints.Indigo
}

/**
 * A time of the year as a tile: its sign in its own colour (and a glow of it behind), its name, and when it comes next
 * (or "Now", in gold, until when). Its rule ("Friday, from Asr to Maghrib") is in the sheet it opens.
 */
@Composable
private fun YearTile(k: DuaTime, w: DuaWindow?, u: DuaUi, zone: ZoneId, f: Formatter, open: (DuaItem) -> Unit, name: androidx.compose.ui.text.TextStyle, modifier: Modifier) {
    val c = NoorTheme.colors
    val (icon, tint) = iconOf(k)
    val now = w != null && w.contains(u.now)
    val whenText = when {
        w == null -> null
        now -> stringResource(R.string.now) + " · " + stringResource(R.string.cd_until, f.timeAt(w.end, zone))
        else -> dayText(w.start.dayIn(zone), u.today!!, f)
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
    GlassCard(modifier.fillMaxHeight().clip(shape).clickable(role = Role.Button, onClick = withTick { open(DuaItem.of(k)) }), padding = 0.dp, corner = 22.dp,
        highlighted = now) {
        Box(Modifier.fillMaxWidth().drawBehind {
            // Its colour, as light falling from the tile's top corner.
            val at = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width else 0f, 0f)
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = if (c.isDark) 0.26f else 0.18f), Color.Transparent), at, size.width * 0.9f), size.width * 0.9f, at)
        }.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Column {
                // Its sign, and the arrow that says the tile opens its hadith.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    com.noor.app.ui.settings.IconTile(icon, tint)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(DuaNames.of(k)), style = name, color = c.textPrimary, minLines = 2)
                if (whenText != null) Text(whenText, style = MaterialTheme.typography.bodySmall.merge(Tabular).copy(fontSize = 13.sp), color = if (now) c.goldText else c.textSecondary,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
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
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textMuted, modifier = Modifier.size(22.dp))
    }
}

/**
 * Where a hadith is: "Al-Bukhari 1145 · Muslim 758a", «البخاري ١١٤٥ · مسلم ٧٥٨», "Buhârî 1145 · Müslim 758a". (The owner, 25
 * December 2026: no book's title on any screen, only its compiler's name and the number; the titles stay in the data,
 * [com.noor.prayer.dua.Book].) One source for this page's sheet, the Islamic days' and the ringing screen's card.
 *
 * The letter after Muslim's numbers ("758a") tells one route of the hadith from the next in sunnah.com's numbering. It is a
 * Latin letter, which Arabic and Urdu screens do not have, and has no written form of its own there: in both, the number
 * stands without it, and still finds the hadith (its routes stand together under it). In both, the digits chosen in Minhad.
 */
internal fun referencesOf(sources: List<Source>, f: Formatter): String = sources.joinToString(" · ") { s ->
    s.book.by.name(f.lang.tag) + " " + if (f.arabic || f.lang == Langs.UR) f.number(s.number) else "${s.number}${s.letter}"
}.replaceFirstChar { it.titlecase() } // (The article has a capital only where it begins the line.)

/** A reference line: "Al-Bukhari 1145 · Muslim 758a · Agreed upon · tr. Muhsin Khan". */
@Composable
internal fun referenceLine(e: Evidence, f: Formatter): String {
    val refs = referencesOf(e.sources, f)
    val tr = when {
        f.arabic || e.english == null -> ""
        // (0.34) In the nine new languages the English shown is the published English translation, said in the screen's
        // language: "English translation (Muhsin Khan)" (never a translation of ours: rule 7, docs/LANGUAGES_PLAN.md 4.2).
        f.other != null -> " · " + (e.translator?.let { stringResource(R.string.dua_english_translation_by, it.name(f.lang.tag)) } ?: stringResource(R.string.dua_english_translation))
        e.translator != null -> " · " + stringResource(R.string.dua_translated_by, e.translator!!.en)
        else -> ""
    }
    // (A text in one of the two Sahihs needs no grading beside its reference: "Sahih Muslim 853 · In Sahih Muslim" said it twice.
    // Nor does al-Albani's own collection need his name again: "Al-Albani 3030 · Sahih".)
    val own = Scholar.ALBANI.takeIf { e.sources.all { it.book == Book.SAHIH_JAMI } }
    val grade = if (e.grade == Grade.IN_BUKHARI || e.grade == Grade.IN_MUSLIM) "" else " · " + e.grade.name(f.lang.tag, own)
    return refs + grade + tr
}

/**
 * The evidence for an item: for each text, whose words they are, the Arabic (large, right to left), the published
 * English translation in English, and the reference, grading and translator on one small line. Nothing else.
 */
@Composable
fun EvidenceSheetContent(item: DuaItem, f: Formatter, modifier: Modifier = Modifier, note: String? = null) {
    val c = NoorTheme.colors
    Column(modifier.fillMaxWidth().testTag("dua_evidence"), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(stringResource(DuaNames.of(item)), style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp).semantics { heading() })
        // (0.35) How the app counts it (the prayer of Dawud's night: from Maghrib or from Isha, and whose reckoning).
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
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
            // (25 December 2026) Laid out left to right in Urdu too, as the Arabic above is right to left in every language: on that
            // right-to-left screen the English had its full stop at its start and ﷺ on the wrong side of the words around it.
            Text((if (e.englishExcerpt) "… " else "") + com.noor.prayer.dua.Typeset.english(english) + (if (e.englishTrails) " …" else ""), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp, textDirection = TextDirection.Ltr, textAlign = TextAlign.Start),
                color = c.textSecondary, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("dua_english"))
        }
        Text(referenceLine(e, f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.textMuted, modifier = Modifier.padding(top = 10.dp).testTag("dua_reference"))
    }
}
