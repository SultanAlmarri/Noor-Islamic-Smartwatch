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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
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

/**
 * The agency's own page, for the whole warning or forecast. (The owner, 29 November 2026: "I don't want any button in my
 * app to take you to an outside link": NoOutsideLinksTest.) The browser is not opened: the address is copied, and a note
 * says so, to be pasted wherever one likes.
 */
private fun openLink(context: Context, url: String) {
    val u = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(u, u))
        android.widget.Toast.makeText(context, context.getString(R.string.wxw_link_copied, u), android.widget.Toast.LENGTH_LONG).show()
    }
}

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
    var busy by remember(place.key) { mutableStateOf(source.kind != WarningSource.Kind.LINK_ONLY) }
    if (source.kind != WarningSource.Kind.LINK_ONLY) LaunchedEffect(place.key) {
        // (Asked when the page opens, then each minute: refresh() asks the agency again only every 15 minutes.)
        while (true) { runCatching { OfficialWarnings.refresh(context, place) }; busy = false; delay(60_000L) }
    }
    val now = minuteNow()
    val r = report?.takeIf { it.sourceId == source.id && it.key == place.key }
    var opened by remember { mutableStateOf<OfficialWarning?>(null) }
    opened?.let { w -> WarningSheet(w, source, units, zone, now, r?.checkedAt ?: 0L) { opened = null } }
    val agency = stringResource(source.name)
    when (OfficialWarnings.status(source, r, place, now)) {
        WarningsStatus.IN_FORCE -> InForce(OfficialWarnings.shown(r, now), source, r!!, units, zone, now) { opened = it }
        WarningsStatus.NONE_IN_FORCE -> StatusLine(
            title = stringResource(R.string.wxw_none),
            sub = stringResource(R.string.wxw_checked, agency, units.time(Instant.ofEpochSecond(r!!.checkedAt), zone)),
            more = r.elsewhere.takeIf { it > 0 }?.let { n ->
                stringResource(R.string.wxw_elsewhere, com.noor.app.data.WorldStore.countryName(place.countryCode ?: "", units.f.arabic), units.f.number(n))
            },
            onClick = { openLink(context, source.page(units.f.arabic)) },
        )
        WarningsStatus.NO_DATA -> if (busy && r == null) StatusLine(stringResource(R.string.wxw_title), stringResource(R.string.wxw_checking, agency), null, null)
            else StatusLine(
                title = stringResource(R.string.wxw_no_data),
                sub = stringResource(when {
                    r?.stale == true -> R.string.wxw_no_data_stale
                    r?.incomplete == true -> R.string.wxw_no_data_partial
                    else -> R.string.wxw_no_data_unreached
                }, agency),
                more = stringResource(R.string.wxw_open, agency),
                onClick = { openLink(context, source.page(units.f.arabic)) },
            )
        WarningsStatus.LINK_ONLY -> StatusLine(
            title = stringResource(R.string.wxw_title),
            sub = stringResource(R.string.wxw_link_only, agency),
            more = stringResource(R.string.wxw_open, agency),
            onClick = { openLink(context, source.page(units.f.arabic)) },
        )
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

/** One line of state (none in force, no data, the UAE's link): quiet glass, never a tick that reads as "safe". */
@Composable
private fun StatusLine(title: String, sub: String, more: String?, onClick: (() -> Unit)?) {
    Card(padding = 0.dp, onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            WarnSign(Label)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value)
                Text(sub, style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp).merge(Tabular), color = Label)
                if (more != null) Text(more + if (onClick != null) " ›" else "", style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium), color = Color(0xFFF1E1B8))
            }
        }
    }
}

@Composable
private fun InForce(items: List<OfficialWarning>, source: WarningSource, r: WarningsReport, units: WxUnits, zone: ZoneId, now: Long, onOpen: (OfficialWarning) -> Unit) {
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
                    Text(w.event.ifBlank { w.headline ?: "" }, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp), color = Value)
                    w.headline?.takeIf { it.isNotBlank() && it != w.event }?.let {
                        Text(it, style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp), color = Value.copy(alpha = 0.88f), maxLines = 3)
                    }
                    if (w.areaDesc.isNotBlank()) Text(w.areaDesc, style = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp), color = Label, maxLines = 2)
                    validText(w, units, zone, now)?.let { Text(it, style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
                }
                Text("›", style = TextStyle(fontSize = 20.sp), color = Label, modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp))
            }
        }
        Text(stringResource(R.string.wxw_checked, stringResource(source.credit), units.time(Instant.ofEpochSecond(r.checkedAt), zone)),
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp))
    }
}

/** A warning's whole text, as issued, with its source and a link to it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WarningSheet(w: OfficialWarning, source: WarningSource, units: WxUnits, zone: ZoneId, now: Long, checkedAt: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val col = severityColor(w.severity)
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = state, containerColor = Color(0xFF16233B), contentColor = Value, scrimColor = Color(0x4D000000),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = null, tonalElevation = 0.dp,
    ) {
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
                Text(w.event.ifBlank { w.headline ?: "" }, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp), color = Value)
                w.headline?.takeIf { it.isNotBlank() && it != w.event }?.let { Text(it, style = TextStyle(fontSize = 16.sp, lineHeight = 22.sp), color = Value) }
                validText(w, units, zone, now)?.let { Text(it, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium).merge(Tabular), color = Value) }
                if (w.sent > 0) Text(stringResource(R.string.wxw_issued, whenText(units, w.sent, zone, now)), style = TextStyle(fontSize = 13.sp).merge(Tabular), color = Label)
                if (w.areaDesc.isNotBlank()) Section(stringResource(R.string.wxw_area), w.areaDesc)
                w.description?.let { Section(stringResource(R.string.wxw_details), it) }
                w.instruction?.let { Section(stringResource(R.string.wxw_instruction), it) }
                if (units.f.arabic && !w.arabic) Text(stringResource(R.string.wxw_english_only), style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp), color = Label)
                Spacer(Modifier.height(4.dp))
                val credit = stringResource(source.credit)
                Text(listOfNotNull(w.sender?.takeIf { it.isNotBlank() && !it.contains('@') }, credit).distinct().joinToString("\n") + "\n" + stringResource(R.string.wxw_unaltered) +
                    if (checkedAt > 0) "\n" + stringResource(R.string.wxw_checked_at, units.time(Instant.ofEpochSecond(checkedAt), zone)) else "",
                    style = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp).merge(Tabular), color = Label)
                val link = w.web?.takeIf { it.isNotBlank() } ?: source.page(units.f.arabic)
                Box(Modifier.clip(CircleShape).background(Color(0x26FFFFFF)).clickable(role = Role.Button) { openLink(context, link) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.wxw_open, stringResource(source.name)) + " ›", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFF1E1B8))
                }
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
        Text(body, style = TextStyle(fontSize = 15.sp, lineHeight = 22.sp), color = Value)
    }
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
    LaunchedEffect(place.key) {
        while (true) {
            fc = runCatching { OfficialForecasts.load(context, place.point, place.countryCode, place.arabic, LocalDate.now(zone)) }.getOrNull()
            delay(30 * 60_000L)
        }
    }
    val o = fc ?: return
    val f = units.f
    Card(padding = 0.dp, onClick = { openLink(context, o.page) }) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CardLabel(stringResource(R.string.wxo_title), Glyph.CALENDAR)
            Spacer(Modifier.weight(1f))
            Text(o.cityName, style = TextStyle(fontSize = 13.sp), color = Label, maxLines = 1)
        }
        val today = LocalDate.now(zone)
        o.days.take(7).forEach { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (d.date == today) stringResource(R.string.wx_today) else f.weekdayShort(d.date.dayOfWeek),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Value, modifier = Modifier.width(64.dp), maxLines = 1)
                Text(d.weather, style = TextStyle(fontSize = 14.5.sp), color = Value.copy(alpha = 0.9f), modifier = Modifier.weight(1f), maxLines = 2)
                val hi = if (units.fahrenheit) d.maxF else d.maxC; val lo = if (units.fahrenheit) d.minF else d.minC
                Text("↑" + (if (hi.isEmpty()) "–" else f.digits(hi) + "°") + "  ↓" + (if (lo.isEmpty()) "–" else f.digits(lo) + "°"),
                    style = TextStyle(fontSize = 14.5.sp).merge(Tabular), color = Value)
            }
        }
        val issued = o.issued?.let { stringResource(R.string.wxo_issued, f.number(it.dayOfMonth) + " " + f.monthShort(it.month) + ", " + f.timeText(it.hour * 60 + it.minute)) }
        val near = if (o.distanceKm >= 5) stringResource(R.string.wxo_near, o.cityName, f.number(o.distanceKm.toInt())) else null
        Text(listOfNotNull(stringResource(R.string.wxo_credit, o.org), issued, near).joinToString("\n"),
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp))
    }
}
