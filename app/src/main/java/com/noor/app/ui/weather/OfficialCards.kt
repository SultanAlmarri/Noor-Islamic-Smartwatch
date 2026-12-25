package com.noor.app.ui.weather

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.hourString
import com.noor.app.weather.OfficialForecast
import com.noor.app.weather.OfficialForecasts
import com.noor.app.weather.OfficialWarning
import com.noor.app.weather.OfficialWarnings
import com.noor.app.weather.WarningPlace
import com.noor.app.weather.WarningSeverity
import com.noor.app.weather.WarningSource
import com.noor.app.weather.WarningsReport
import com.noor.app.weather.WarningsStatus
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * (0.36, official warnings) The national services' own warnings at the top of the weather page, and their official
 * forecast through WMO WWIS beside the days: each in the agency's own words, unaltered, and credited. The data come from
 * com.noor.app.weather.OfficialWarnings and OfficialForecasts; docs/WARNINGS_036_NOTES.md says what each source allows.
 */

/** Severity colours: ISO 22324 and WMO's (red, orange, yellow, cyan), softened to sit calmly on the sky. */
internal fun severityColor(s: WarningSeverity): Color = when (s) {
    WarningSeverity.EXTREME -> Color(0xFFEF6A5B)
    WarningSeverity.SEVERE -> Color(0xFFF29A4A)
    WarningSeverity.MODERATE -> Color(0xFFF2CF5B)
    WarningSeverity.MINOR -> Color(0xFF86D3E6)
    WarningSeverity.UNKNOWN -> Color(0xFFC9D2E0)
}

@Composable
private fun severityWord(s: WarningSeverity): String = stringResource(when (s) {
    WarningSeverity.EXTREME -> R.string.wxw_sev_extreme; WarningSeverity.SEVERE -> R.string.wxw_sev_severe
    WarningSeverity.MODERATE -> R.string.wxw_sev_moderate; WarningSeverity.MINOR -> R.string.wxw_sev_minor
    WarningSeverity.UNKNOWN -> R.string.wxw_sev_unknown
})

/** The prayer place as the warnings see it, while the Real weather switch is on (null otherwise). */
@Composable
private fun warningPlace(arabic: Boolean): WarningPlace? {
    val app = LocalContext.current.applicationContext as? com.noor.app.NoorApplication ?: return null
    val settings by app.container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return null
    if (!s.realWeather) return null
    val resolved = remember(s) { com.noor.app.data.PrayerProvider.place(s) } ?: return null
    return remember(resolved, arabic) { OfficialWarnings.placeOf(resolved, arabic) }
}

/** A clock that ticks each minute, so "in force" and "checked" stay true while the page is open. */
@Composable
private fun minuteNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L); now = System.currentTimeMillis() / 1000 } }
    return now
}

/** "3:10 PM" today, "Thu 3:10 PM" another day, in the place's clock. */
private fun whenText(units: WxUnits, t: Long, zone: ZoneId, now: Long): String {
    val at = Instant.ofEpochSecond(t)
    val time = units.time(at, zone)
    val day = at.atZone(zone).toLocalDate()
    return if (day == Instant.ofEpochSecond(now).atZone(zone).toLocalDate()) time else units.f.weekdayShort(day.dayOfWeek) + " " + time
}

@Composable
private fun validText(w: OfficialWarning, units: WxUnits, zone: ZoneId, now: Long): String? {
    val until = w.until?.let { whenText(units, it, zone, now) }
    val onset = w.onset?.takeIf { it > now }?.let { whenText(units, it, zone, now) }
    return when {
        onset != null && until != null -> stringResource(R.string.wxw_from_until, onset, until)
        onset != null -> stringResource(R.string.wxw_from, onset)
        until != null -> stringResource(R.string.wxw_until, until)
        else -> null
    }
}

/**
 * The official warnings for the prayer place, at the top of the weather page: those in force in the issuing agency's
 * own words, "No warnings in force" only after the agency's feed answered, "No data" otherwise, and for the UAE (no
 * feed) a link to the National Center of Meteorology. Nothing where no service publishes warnings in a usable feed.
 */
@Composable
fun OfficialWarningsCard(units: WxUnits, zone: ZoneId) {
    val context = LocalContext.current
    val place = warningPlace(units.f.arabic) ?: return
    val source = OfficialWarnings.sourceFor(place.countryCode) ?: return
    val report by OfficialWarnings.report.collectAsStateWithLifecycle()
    // (Bug hunt, 10 December 2026) Only while the app is in view (STARTED), as TodayScreen's weather loop: a plain loop
    // went on asking the agency in the background while Android kept the process, costing battery and data.
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    if (source.kind != WarningSource.Kind.LINK_ONLY) LaunchedEffect(place.key, life) {
        // (Asked when the page opens, then each minute: refresh() asks the agency again only every 15 minutes.)
        life.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) { runCatching { OfficialWarnings.refresh(context, place) }; delay(60_000L) }
        }
    }
    val now = minuteNow()
    val r = report?.takeIf { it.sourceId == source.id && it.key == place.key }
    var opened by remember { mutableStateOf<OfficialWarning?>(null) }
    opened?.let { w -> WarningSheet(w, source, units, zone, now, r?.checkedAt ?: 0L) { opened = null } }
    val agency = stringResource(source.name)
    when (OfficialWarnings.status(source, r, place, now)) {
        WarningsStatus.IN_FORCE -> InForce(OfficialWarnings.shown(r, now), source, r!!, units, zone, now) { opened = it }
        // (The owner, 10 Dec 2026: "why is the first thing I see just to copy a link? ... that does not look nice and
        // professional") Only warnings in force are shown, as the top weather apps do; nothing when none are, when the
        // agency could not be reached, or where it publishes no feed (the UAE): never a card that only copies an address.
        WarningsStatus.NONE_IN_FORCE, WarningsStatus.NO_DATA, WarningsStatus.LINK_ONLY -> Unit
        WarningsStatus.NO_SOURCE -> Unit
    }
}

/** The small warning sign: a triangle with its mark, in [color]. */
@Composable
private fun WarnSign(color: Color, size: androidx.compose.ui.unit.Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension; val w = s * 0.1f
        val tri = Path().apply { moveTo(s * 0.5f, s * 0.1f); lineTo(s * 0.94f, s * 0.88f); lineTo(s * 0.06f, s * 0.88f); close() }
        drawPath(tri, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(s * 0.5f, s * 0.4f), Offset(s * 0.5f, s * 0.62f), w, StrokeCap.Round)
        drawCircle(color, w * 0.7f, Offset(s * 0.5f, s * 0.75f))
    }
}

@Composable
internal fun InForce(items: List<OfficialWarning>, source: WarningSource, r: WarningsReport, units: WxUnits, zone: ZoneId, now: Long, onOpen: (OfficialWarning) -> Unit) {
    val top = severityColor(items.first().severity)
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.verticalGradient(listOf(top.copy(alpha = 0.24f), top.copy(alpha = 0.12f))))
        .border(1.dp, top.copy(alpha = 0.5f), shape).padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            WarnSign(top, 16.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.wxw_official), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Label)
        }
        items.forEach { w ->
            val col = severityColor(w.severity)
            val sev = severityWord(w.severity)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(role = Role.Button) { onOpen(w) }
                .semantics { contentDescription = sev }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(col))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    // (The agency's own words: its name for the event, then its headline where that says more.)
                    AgencyText(w.event.ifBlank { w.headline ?: "" }, TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp), Value)
                    w.headline?.takeIf { it.isNotBlank() && it != w.event }?.let {
                        AgencyText(it, TextStyle(fontSize = 14.sp, lineHeight = 19.sp), Value.copy(alpha = 0.88f), maxLines = 3)
                    }
                    if (w.areaDesc.isNotBlank()) AgencyText(w.areaDesc, TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp), Label, maxLines = 2)
                    validText(w, units, zone, now)?.let { Text(it, style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
                }
                Text("›", style = TextStyle(fontSize = 20.sp), color = Label, modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp))
            }
        }
        Text(hourString(R.string.wxw_checked, stringResource(source.credit), units.time(Instant.ofEpochSecond(r.checkedAt), zone)),
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp))
    }
}

/** A warning's whole text, as issued, with its source and a link to it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WarningSheet(w: OfficialWarning, source: WarningSource, units: WxUnits, zone: ZoneId, now: Long, checkedAt: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val col = severityColor(w.severity)
    val under = com.noor.app.ui.components.darkIconsUnderSheet()
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = state, containerColor = Color(0xFF16233B), contentColor = Value, scrimColor = Color(0x4D000000),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null, tonalElevation = 0.dp,
    ) {
        com.noor.app.ui.components.SheetBars(under, darkSheet = true)
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(col.copy(alpha = 0.22f), Color(0x00000000)), endY = 700f))) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(col))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wxw_official) + " · " + severityWord(w.severity), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Label)
                }
                AgencyText(w.event.ifBlank { w.headline ?: "" }, TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp), Value)
                w.headline?.takeIf { it.isNotBlank() && it != w.event }?.let { AgencyText(it, TextStyle(fontSize = 16.sp, lineHeight = 22.sp), Value) }
                validText(w, units, zone, now)?.let { Text(it, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
                if (w.sent > 0) Text(stringResource(R.string.wxw_issued, whenText(units, w.sent, zone, now)), style = TextStyle(fontSize = 13.sp).merge(Tabular), color = Label)
                if (w.areaDesc.isNotBlank()) Section(stringResource(R.string.wxw_area), w.areaDesc)
                w.description?.let { Section(stringResource(R.string.wxw_details), it) }
                w.instruction?.let { Section(stringResource(R.string.wxw_instruction), it) }
                if (com.noor.app.ui.components.uiLang() != com.noor.prayer.text.Langs.EN && !w.arabic) Text(stringResource(R.string.wxw_english_only), style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp), color = Label)
                Spacer(Modifier.height(4.dp))
                val credit = stringResource(source.credit)
                Text(listOfNotNull(w.sender?.takeIf { it.isNotBlank() && !it.contains('@') }, credit).distinct().joinToString("\n") + "\n" + stringResource(R.string.wxw_unaltered) +
                    if (checkedAt > 0) "\n" + hourString(R.string.wxw_checked_at, units.time(Instant.ofEpochSecond(checkedAt), zone)) else "",
                    style = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp).merge(Tabular), color = Label)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column {
        Text(title, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Label)
        Spacer(Modifier.height(2.dp))
        AgencyText(body, TextStyle(fontSize = 15.sp, lineHeight = 22.sp), Value)
    }
}

/**
 * (25 December 2026) The agency's own words, laid out from the side their language is read from, whatever the app's: an English
 * warning on an Arabic or Urdu screen had its full stops before the words they end, and its brackets on the wrong side.
 */
@Composable
private fun AgencyText(text: String, style: TextStyle, color: Color, maxLines: Int = Int.MAX_VALUE) =
    Text(text, style = style.copy(textDirection = readFrom(text), textAlign = TextAlign.Start), color = color, maxLines = maxLines, modifier = Modifier.fillMaxWidth())

/** The side [text] is read from, by the letters most of it is written in; the screen's side for a text without letters. */
internal fun readFrom(text: String): TextDirection {
    var left = 0; var right = 0
    for (ch in text) if (ch.isLetter()) when (Character.getDirectionality(ch)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> right++
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> left++
    }
    return if (left == 0 && right == 0) TextDirection.Unspecified else if (right > left) TextDirection.Rtl else TextDirection.Ltr
}

/**
 * (0.36) The national service's own forecast for the nearest WWIS city (within 50 km, in the place's country), as WMO's
 * World Weather Information Service publishes it: the service's words and numbers unaltered, credited to WWIS and the
 * service. Nothing where no WWIS city stands for the place.
 */
@Composable
fun OfficialForecastCard(units: WxUnits, zone: ZoneId) {
    val context = LocalContext.current
    val place = warningPlace(units.f.arabic) ?: return
    if (OfficialForecasts.nearest(place.point, place.countryCode) == null) return
    var fc by remember(place.key) { mutableStateOf<OfficialForecast?>(null) }
    // (Bug hunt, 10 December 2026) Only while the app is in view (STARTED): the plain loop fetched every half hour in
    // the background too.
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(place.key, life) {
        life.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                fc = runCatching { OfficialForecasts.load(context, place.point, place.countryCode, place.arabic, LocalDate.now(zone)) }.getOrNull()
                delay(30 * 60_000L)
            }
        }
    }
    val o = fc ?: return
    val f = units.f
    // (21 December 2026) WWIS publishes in English and Arabic only. In the other languages the city is named in the
    // language where Minhad has its name (Urdu «دبئی»: Places.namesFor), and the service's own words, which stay as
    // published, are labelled with their language under the days (Urdu showed an English card, unexplained).
    val lang = com.noor.app.ui.components.uiLang()
    val english = !o.arabic && lang != com.noor.prayer.text.Langs.EN
    val cityName = (if (english) com.noor.prayer.Places.namesFor(o.city.name, place.countryCode)[lang.tag] else null) ?: o.cityName
    Card(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CardLabel(stringResource(R.string.wxo_title), Glyph.CALENDAR)
            Spacer(Modifier.weight(1f))
            Text(cityName, style = TextStyle(fontSize = 13.sp), color = Label, maxLines = 1)
        }
        val today = LocalDate.now(zone)
        // (10 December 2026, seen on the emulator) A bulletin the service has not renewed for more than a day still
        // fills "Today" (issued 8 Dec: "Today: Rain", while the models said 0%): said under the title, where it is read,
        // not only in the small credit line at the bottom.
        val issuedOn = o.issued?.toLocalDate()
        if (issuedOn != null && issuedOn.isBefore(today.minusDays(1)))
            Text(stringResource(R.string.wxo_stale, f.shortDate(issuedOn)),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Color(0xFFF1D58A),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
        o.days.take(7).forEach { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (d.date == today) stringResource(R.string.wx_today) else f.weekdayShort(d.date.dayOfWeek),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value, modifier = Modifier.width(64.dp), maxLines = 1)
                Text(d.weather, style = TextStyle(fontSize = 14.5.sp), color = Value.copy(alpha = 0.9f), modifier = Modifier.weight(1f), maxLines = 2)
                val hi = if (units.fahrenheit) d.maxF else d.maxC; val lo = if (units.fahrenheit) d.minF else d.minC
                Text(com.noor.app.util.bidiJoined(listOf("↑" + (if (hi.isEmpty()) "–" else f.withDegree(f.digits(hi))), "↓" + (if (lo.isEmpty()) "–" else f.withDegree(f.digits(lo)))), "  ",
                    androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl),
                    style = TextStyle(fontSize = 14.5.sp).merge(Tabular), color = Value)
            }
        }
        val issued = o.issued?.let { stringResource(R.string.wxo_issued, f.shortDate(it.toLocalDate()) + f.listComma + f.timeText(it.hour * 60 + it.minute)) }
        val near = if (o.distanceKm >= 5) stringResource(R.string.wxo_near, cityName, f.number(o.distanceKm.toInt())) else null
        val inEnglish = if (english) stringResource(R.string.wxo_english_only) else null
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Text(listOfNotNull(inEnglish, stringResource(R.string.wxo_credit, providerName(o.org, rtl)), issued, near).joinToString("\n"),
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp))
    }
}

/**
 * (22 December 2026, seen on the emulator in Urdu) The national service's name as WWIS gives it, in the credit line. On a
 * right-to-left page a name in Latin letters ("The National Center of Meteorology") ran on after the Urdu or Arabic words
 * and broke in two, its first words at the line's left end and "Meteorology" alone under them. It now starts its own line,
 * kept whole as one left-to-right run (an isolate), under the credit's own words.
 */
internal fun providerName(org: String, rtl: Boolean): String =
    if (rtl && org.any { it in 'A'..'Z' || it in 'a'..'z' }) "\n\u2068" + org + "\u2069" else org
