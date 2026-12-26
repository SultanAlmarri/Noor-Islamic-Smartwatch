package com.noor.app.ui.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import com.noor.app.R
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.hourString
import com.noor.app.weather.FogOutlook
import com.noor.app.weather.FogRepository
import com.noor.app.weather.Metar
import com.noor.app.weather.Mosmix
import com.noor.app.weather.Station
import com.noor.app.weather.Stations
import com.noor.app.weather.WxWord
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn
import com.noor.prayer.geo.startIn
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * (0.36, fog) Fog and visibility done properly (docs/FOG_036_NOTES.md): DWD MOSMIX's fog chance at the nearest weather
 * station, and the nearest airport's live report (METAR). Two pieces:
 * - [FogAlert] on the weather page, among what is coming that matters, only when fog is forecast for the coming night
 *   or morning; it also keeps the data fresh while the page is open (and so only while Real weather is on);
 * - [FogDetail] on the Visibility page: the live observation, then the fog chance hour by hour.
 */

private val FogTint = Color(0xFFDCE6F2)

/** The station forecast still stands for the place (the place may have moved since it was fetched). */
private fun FogRepository.StationForecast.near(point: GeoPoint) = station.km(point.latitude, point.longitude) <= Stations.MAX_KM

/** The fog line of the weather page, or nothing. Tapping it opens the Visibility page. */
@Composable
internal fun FogAlert(r: WeatherReading, units: WxUnits, point: GeoPoint, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val repo = remember { FogRepository.of(ctx) }
    // (Bug hunt, 10 December 2026) Only while the app is in view (STARTED), as TodayScreen's weather loop: the plain
    // loop went on fetching every quarter hour in the background while Android kept the process.
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(point.latitude, point.longitude, life) {
        life.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                runCatching { repo.refresh(point.latitude, point.longitude) }
                kotlinx.coroutines.delay(15 * 60_000L)
            }
        }
    }
    val kept by repo.mosmix.collectAsState()
    val near by repo.stationNear.collectAsState()
    val mos = kept?.takeIf { it.near(point) }
    // (Until it is known whether a station is near, nothing: the model's guess must not show and then vanish.)
    val fog = remember(mos, near, r.fc, r.now) {
        when {
            mos != null -> FogOutlook.dawnFog(mos.data, null, r.now, r.zone)
            near == false -> FogOutlook.dawnFog(null, r.fc, r.now, r.zone)
            else -> null
        }
    } ?: return
    val f = units.f; val zone = r.zone
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0x2EC9D6EA)).border(1.dp, Color(0x80C9D6EA), shape)
        .clickable(role = Role.Button, onClick = onOpen).padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WeatherSign(SkyKind.FOG, r.isNight(fog.peakAt), 28.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(if (fog.chance == null || !fog.likely) R.string.wx_fog_possible else R.string.wx_fog_likely),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Label)
                Text(whenText(fog, r, units), style = TextStyle(fontSize = 15.5.sp).merge(Tabular), color = Value)
                val between = stringResource(R.string.wx_fog_between, units.time(fog.from, zone), units.time(fog.until, zone))
                val drop = fog.lowestVisibility.takeIf { !it.isNaN() && it < FogOutlook.FOG_METRES }?.let { stringResource(R.string.wx_fog_vis_drop, visText(units, it)) }
                Text(if (drop == null) between else "$between · $drop", style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp).merge(Tabular), color = Label)
            }
        }
        // The chance hour by hour around the fog (MOSMIX only: the model gives no chance).
        val m = mos?.data
        if (m != null && fog.chance != null) {
            val start = maxOf(r.now.epochSecond / 3600 * 3600, (fog.from.epochSecond - 3 * 3600) / 3600 * 3600)
            val end = maxOf(start + 8 * 3600, fog.until.epochSecond + 2 * 3600).coerceAtMost(start + 24 * 3600)
            val n = ((end - start) / 3600).toInt()
            FogBars((0 until n).map { k -> m.stepOf(start + k * 3600L + 1800).let { i -> if (i < 0) Float.NaN else m.fog[i] } }, 40.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, n / 2, n - 1).forEach { k ->
                    Text(units.time(Instant.ofEpochSecond(start + k * 3600L), zone), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label)
                }
            }
        }
        if (fog.likely) Text(stringResource(R.string.wx_fog_care), style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp), color = Value,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        val source = if (mos != null) stringResource(R.string.wx_fog_from_station, repo.nameOf(mos.station, f.arabic), distText(units, mos.station.km(point.latitude, point.longitude).toFloat()))
            else stringResource(R.string.wx_fog_from_model, distText(units, Stations.MAX_KM.toFloat()))
        Text(source, style = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp), color = Color(0x99FFFFFF), modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
    }
}

/** "60% chance around 5:00 AM tomorrow", or the model's "The forecast shows fog around 5:00 AM". */
@Composable
private fun whenText(fog: FogOutlook.DawnFog, r: WeatherReading, units: WxUnits): String {
    val at = fog.peakAt.clockIn(r.zone); val today = r.now.dayIn(r.zone)
    val time = units.time(fog.peakAt, r.zone)
    // Tonight: this evening, or after midnight before four; tomorrow: the next day's morning.
    val which = when {
        at.toLocalDate() == today && at.hour >= 18 -> 1
        at.toLocalDate() == today.plusDays(1) && at.hour < 4 -> 1
        at.toLocalDate() != today -> 2
        else -> 0
    }
    val chance = fog.chance
    return if (chance != null) hourString(listOf(R.string.wx_fog_chance_at, R.string.wx_fog_chance_tonight, R.string.wx_fog_chance_tomorrow)[which], units.f.percent(chance), time)
    else hourString(listOf(R.string.wx_fog_model_at, R.string.wx_fog_model_tonight, R.string.wx_fog_model_tomorrow)[which], time)
}

/** Fog chance as bars standing in faint tracks (the weather page's rain bars), each hour at its true height. */
@Composable
private fun FogBars(chances: List<Float>, height: androidx.compose.ui.unit.Dp) {
    Row(Modifier.fillMaxWidth().height(height).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        chances.forEach { c ->
            val v = if (c.isNaN()) 0f else c / 100f
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(0x1AFFFFFF)), contentAlignment = Alignment.BottomCenter) {
                if (!c.isNaN()) Box(Modifier.fillMaxWidth().fillMaxHeight(v.coerceIn(0.05f, 1f))
                    .background(if (c >= FogOutlook.SHOW_CHANCE) FogTint else FogTint.copy(alpha = 0.4f)))
            }
        }
    }
}

/**
 * The Visibility page's own part: the nearest airport's live report (today only), then the station's fog chance through
 * [day], its least visibility, the chance of visibility under 1 km, of thunder, and how far its temperatures usually
 * miss.
 */
@Composable
internal fun FogDetail(r: WeatherReading, units: WxUnits, point: GeoPoint, day: LocalDate) {
    val ctx = LocalContext.current
    val repo = remember { FogRepository.of(ctx) }
    LaunchedEffect(point.latitude, point.longitude) { runCatching { repo.refresh(point.latitude, point.longitude) } }
    val kept by repo.mosmix.collectAsState()
    val obs by repo.metar.collectAsState()
    val f = units.f; val zone = r.zone
    if (day == r.today) {
        val o = obs?.near(point.latitude, point.longitude)   // (bug hunt: the airports near this place, not the last one's)
        val now = o?.current(r.now.epochSecond)
        if (now != null) Observation(now.first, now.second.first, now.second.second, r, units)
        else if (o != null) DetailCard {
            CardLabel(stringResource(R.string.wx_obs_title), Glyph.EYE)
            Text(stringResource(R.string.wx_obs_none, distText(units, Stations.MAX_KM.toFloat())), style = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp), color = Value,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
    val mos = kept?.takeIf { it.near(point) } ?: return
    val m = mos.data
    val start = day.startIn(zone).epochSecond; val end = day.plusDays(1).startIn(zone).epochSecond
    val chances = (0 until ((end - start) / 3600).toInt()).map { k -> m.stepOf(start + k * 3600L + 1800).let { i -> if (i < 0) Float.NaN else m.fog[i] } }
    if (chances.count { !it.isNaN() } < 6) return
    val a = Instant.ofEpochSecond(start); val b = Instant.ofEpochSecond(end)
    Card(padding = 0.dp) {
        Column(Modifier.padding(start = CardInset, end = CardInset, top = DetailInsetV, bottom = 8.dp)) {
            CardLabel(stringResource(R.string.wx_fog_title), Glyph.EYE)
            val peakK = chances.indices.filter { !chances[it].isNaN() }.maxBy { chances[it] }
            val peak = chances[peakK]
            Text(if (peak >= 10f) hourString(R.string.wx_fog_peak, f.percent(peak.roundToInt()), units.time(Instant.ofEpochSecond(start + peakK * 3600L), zone))
                else stringResource(R.string.wx_fog_none, f.percent(10)),
                style = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value, modifier = Modifier.padding(top = 6.dp))
        }
        FogBars(chances, 56.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal = CardInset, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            // (Bug hunt, 10 December 2026) Spread evenly, four labels stand at 0, 1/3, 2/3 and the end of the bars: label those hours.
            val n = chances.size
            listOf(0, n / 3, 2 * n / 3, n).forEach { hr -> Text(units.time(Instant.ofEpochSecond(start + hr * 3600L), zone), style = TextStyle(fontSize = 11.sp).merge(Tabular), color = Label) }
        }
        Column(Modifier.padding(start = CardInset, end = CardInset, top = 10.dp, bottom = DetailInsetV)) {
            val pairs = mutableListOf<Pair<String, String>>()
            FogOutlook.lowestVisibility(m, a, b)?.let { (t, v) ->
                pairs += stringResource(R.string.wx_fog_lowest) to hourString(R.string.wx_fog_around, visText(units, v), units.time(t, zone))
            }
            FogOutlook.peakOf(m, m.lowVisibility, a, b).takeIf { !it.isNaN() }?.let {
                pairs += stringResource(R.string.wx_fog_under, visText(units, FogOutlook.FOG_METRES)) to f.percent(it.roundToInt())
            }
            if (m.offers(m.thunder)) FogOutlook.peakOf(m, m.thunder, a, b).takeIf { !it.isNaN() }?.let {
                pairs += stringResource(R.string.wx_fog_thunder) to f.percent(it.roundToInt())
            }
            meanOf(m, m.tempError, a, b).takeIf { !it.isNaN() }?.let { k ->
                val e = if (units.fahrenheit) k * 1.8f else k
                pairs += stringResource(R.string.wx_fog_terror) to "±" + f.decimal(String.format(java.util.Locale.ROOT, "%.1f", e)) + "°"
            }
            if (pairs.isNotEmpty()) DetailGrid(pairs)
            Spacer(Modifier.height(12.dp))
            Text(listOf(stringResource(R.string.wx_fog_station_title, repo.nameOf(mos.station, f.arabic)),
                stringResource(R.string.wx_obs_away, distText(units, mos.station.km(point.latitude, point.longitude).toFloat())),
                stringResource(R.string.wx_fog_issued, units.time(Instant.ofEpochSecond(m.issued), zone) + dayWord(m.issued, r, units))).joinToString(" · "),
                style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label)
            Text(stringResource(R.string.wx_fog_about), style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp), color = Color(0x99FFFFFF), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** " (Tue)" when [epochSec] is not today at the place, so an old issue time is not read as today's. */
@Composable
private fun dayWord(epochSec: Long, r: WeatherReading, units: WxUnits): String {
    val d = Instant.ofEpochSecond(epochSec).dayIn(r.zone)
    return if (d == r.today) "" else " (" + d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, units.f.locale) + ")"
}

private fun meanOf(m: Mosmix, v: FloatArray, a: Instant, b: Instant): Float {
    val xs = m.time.indices.filter { m.time[it] > a.epochSecond && m.time[it] - 3600 < b.epochSecond && !v[it].isNaN() }.map { v[it] }
    return if (xs.isEmpty()) Float.NaN else xs.average().toFloat()
}

/** The airport's report: where and when, what it reports, and its measures. */
@Composable
private fun Observation(m: Metar, s: Station, km: Double, r: WeatherReading, units: WxUnits) {
    val f = units.f
    DetailCard {
        CardLabel(stringResource(R.string.wx_obs_title), Glyph.EYE)
        val name = if (f.arabic && s.nameAr.isNotBlank()) s.nameAr else s.name
        val time = units.time(Instant.ofEpochSecond(m.observed), r.zone)
        val old = r.now.epochSecond - m.observed > 75 * 60
        Text(stringResource(R.string.wx_obs_at, name, time) + if (old) " (" + stringResource(R.string.wx_obs_latest) + ")" else "",
            style = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp).merge(Tabular), color = Label, modifier = Modifier.padding(top = 6.dp))
        val words = m.words.mapIndexed { i, w -> stringResource(wordRes(w)).let { if (i > 0 && !f.arabic && f.locale.language != "de") it.replaceFirstChar { c -> c.lowercase(f.locale) } else it } }
        val vis = if (m.visibility.isNaN()) null else stringResource(if (m.visibilityAtLeast) R.string.wx_obs_vis_plus else R.string.wx_obs_vis, visText(units, m.visibility))
        val head = listOfNotNull(words.joinToString(f.listComma).ifEmpty { null }, vis).joinToString(" · ")
        if (head.isNotEmpty()) Text(head, style = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold).merge(Tabular), color = Value,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        val kmh = stringResource(speedUnit(units))
        val wind = when {
            m.windKt.isNaN() -> "–"
            m.windKt < 1f -> stringResource(R.string.wx_obs_calm)
            else -> units.speed(m.windKt * 1.852f) + " " + kmh + " · " + (if (m.windFrom == -1) stringResource(R.string.wx_obs_variable) else if (m.windFrom >= 0) stringResource(R.string.wx_wind_from, compassWord(m.windFrom.toFloat())) else "") +
                (if (!m.gustKt.isNaN() && m.gustKt > m.windKt) f.listComma + stringResource(R.string.wx_obs_gusts, units.speed(m.gustKt * 1.852f) + " " + kmh) else "")
        }
        DetailGrid(listOf(
            stringResource(R.string.wx_obs_temp) to units.temp(m.temperature),
            stringResource(R.string.wx_obs_dew) to units.temp(m.dewPoint),
            stringResource(R.string.wx_obs_humidity) to m.humidity.let { if (it.isNaN()) "–" else f.percent(it.roundToInt()) },
            stringResource(R.string.wx_obs_wind) to wind,
        ))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.wx_obs_away, distText(units, km.toFloat())) + " · " + stringResource(R.string.wx_obs_credit, m.icao),
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp).merge(Tabular), color = Label)
    }
}

/** A distance in km (or miles): "12 km", "8.4 km". */
@Composable
private fun distText(units: WxUnits, km: Float): String = stringResource(if (units.fahrenheit) R.string.wx_fog_mi else R.string.wx_fog_km, units.dist(km))

/** A visibility: metres under 1 km ("400 m", to 50 m), km above ("4.5 km", "10 km"); miles with °F. */
@Composable
internal fun visText(units: WxUnits, metres: Float): String {
    val f = units.f
    if (units.fahrenheit) {
        val mi = metres / 1609.344f
        return stringResource(R.string.wx_fog_mi, f.decimal(String.format(java.util.Locale.ROOT, if (mi < 1f) "%.2f" else if (mi < 10f) "%.1f" else "%.0f", mi).removeSuffix(".0")))
    }
    if (metres < 1000f) return stringResource(R.string.wx_fog_m, f.number(((metres / 50f).roundToInt() * 50).coerceAtLeast(0)))
    val km = metres / 1000f
    return stringResource(R.string.wx_fog_km, f.decimal(String.format(java.util.Locale.ROOT, if (km < 10f) "%.1f" else "%.0f", km).removeSuffix(".0")))
}

/** The words for a METAR weather group (English and Arabic in the string resources). */
internal fun wordRes(w: WxWord): Int = when (w) {
    WxWord.FOG -> R.string.wx_mw_fog; WxWord.FOG_SHALLOW -> R.string.wx_mw_fog_shallow; WxWord.FOG_PATCHES -> R.string.wx_mw_fog_patches
    WxWord.FOG_PARTIAL -> R.string.wx_mw_fog_partial; WxWord.FOG_FREEZING -> R.string.wx_mw_fog_freezing; WxWord.FOG_NEARBY -> R.string.wx_mw_fog_nearby
    WxWord.MIST -> R.string.wx_mw_mist; WxWord.HAZE -> R.string.wx_mw_haze; WxWord.SMOKE -> R.string.wx_mw_smoke; WxWord.ASH -> R.string.wx_mw_ash
    WxWord.DUST -> R.string.wx_mw_dust; WxWord.DUST_BLOWING -> R.string.wx_mw_dust_blowing; WxWord.DUST_DRIFTING -> R.string.wx_mw_dust_drifting
    WxWord.SAND -> R.string.wx_mw_sand; WxWord.SAND_BLOWING -> R.string.wx_mw_sand_blowing; WxWord.SAND_DRIFTING -> R.string.wx_mw_sand_drifting
    WxWord.DUSTSTORM -> R.string.wx_mw_duststorm; WxWord.DUSTSTORM_HEAVY -> R.string.wx_mw_duststorm_heavy
    WxWord.SANDSTORM -> R.string.wx_mw_sandstorm; WxWord.SANDSTORM_HEAVY -> R.string.wx_mw_sandstorm_heavy
    WxWord.STORM_NEARBY -> R.string.wx_mw_storm_nearby; WxWord.WHIRLS -> R.string.wx_mw_whirls; WxWord.SQUALLS -> R.string.wx_mw_squalls
    WxWord.FUNNEL -> R.string.wx_mw_funnel; WxWord.TORNADO -> R.string.wx_mw_tornado
    WxWord.DRIZZLE_LIGHT -> R.string.wx_mw_drizzle_light; WxWord.DRIZZLE -> R.string.wx_mw_drizzle; WxWord.DRIZZLE_HEAVY -> R.string.wx_mw_drizzle_heavy
    WxWord.DRIZZLE_FREEZING -> R.string.wx_mw_drizzle_freezing
    WxWord.RAIN_LIGHT -> R.string.wx_mw_rain_light; WxWord.RAIN -> R.string.wx_mw_rain; WxWord.RAIN_HEAVY -> R.string.wx_mw_rain_heavy; WxWord.RAIN_FREEZING -> R.string.wx_mw_rain_freezing
    WxWord.SHOWERS_LIGHT -> R.string.wx_mw_showers_light; WxWord.SHOWERS -> R.string.wx_mw_showers; WxWord.SHOWERS_HEAVY -> R.string.wx_mw_showers_heavy
    WxWord.SHOWERS_NEARBY -> R.string.wx_mw_showers_nearby
    WxWord.THUNDER -> R.string.wx_mw_thunder; WxWord.THUNDER_RAIN -> R.string.wx_mw_thunder_rain; WxWord.THUNDER_RAIN_HEAVY -> R.string.wx_mw_thunder_rain_heavy
    WxWord.THUNDER_HAIL -> R.string.wx_mw_thunder_hail; WxWord.THUNDER_NEARBY -> R.string.wx_mw_thunder_nearby
    WxWord.SNOW_LIGHT -> R.string.wx_mw_snow_light; WxWord.SNOW -> R.string.wx_mw_snow; WxWord.SNOW_HEAVY -> R.string.wx_mw_snow_heavy
    WxWord.SNOW_SHOWERS -> R.string.wx_mw_snow_showers; WxWord.SNOW_BLOWING -> R.string.wx_mw_snow_blowing; WxWord.SLEET -> R.string.wx_mw_sleet
    WxWord.HAIL -> R.string.wx_mw_hail; WxWord.HAIL_SMALL -> R.string.wx_mw_hail_small; WxWord.ICE_PELLETS -> R.string.wx_mw_ice_pellets
    WxWord.ICE_CRYSTALS -> R.string.wx_mw_ice_crystals; WxWord.SNOW_GRAINS -> R.string.wx_mw_snow_grains; WxWord.PRECIPITATION -> R.string.wx_mw_precipitation
}
