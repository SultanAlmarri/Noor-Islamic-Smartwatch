package com.noor.app.ui.weather

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.app.util.Formatter
import com.noor.prayer.geo.dayIn
import java.time.Instant
import kotlin.math.roundToInt

/**
 * (Bug hunt) Small guards the weather page calls in place of its own code, kept here so the page's files change by a
 * word or two:
 * - [pct]: a whole number from a value that may be missing (NaN): "–" then (Float.NaN.roundToInt() throws, and closed
 *   the page where Open-Meteo left an hour's humidity, UV or cloud empty);
 * - [updatedLine]: "Updated 3:12 PM", with the day when it was not today, and a line saying the weather is not up to
 *   date when the forecast is more than six hours old ([WeatherReading.stale]).
 */
internal fun pct(f: Formatter, v: Float, unit: String = ""): String = if (v.isNaN()) "–" else f.number(v.roundToInt()) + unit
/** (Polish hunt, 16 December 2026) A share as the language writes it ([Formatter.percent]): "٣٪" in Arabic, "50 %" in
 *  German, "%50" in Turkish; the weather added a bare "%" ("%٠" in Arabic). */
internal fun share(f: Formatter, v: Float): String = if (v.isNaN()) "–" else f.percent(v.roundToInt())

/** "Updated 9:40 PM (Thu)": the time, with the day when it was not today. */
@Composable
private fun updatedAt(r: WeatherReading, units: WxUnits): String {
    val at = Instant.ofEpochSecond(r.fc.fetchedAt)
    val day = at.dayIn(r.zone)
    val time = units.time(at, r.zone) +
        if (day == r.today) "" else " (" + day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, units.f.locale) + ")"
    return stringResource(R.string.wx_updated, time)
}

@Composable
internal fun updatedLine(r: WeatherReading, units: WxUnits): String =
    updatedAt(r, units).let { if (r.stale) it + "\n" + stringResource(R.string.wx_stale) else it }

/**
 * (Night hunt, 25 December 2026) "Weather out of date · Updated 9:40 PM (Thu)", in the widget's own words: over the hours in
 * the place of the day's sentence once the forecast is more than six hours old ([WeatherReading.stale]). "Sunny, 22° around
 * Asr." is just what an old forecast cannot say, and that it was old stood only at the page's foot.
 */
@Composable
internal fun oldLine(r: WeatherReading, units: WxUnits): String = stringResource(R.string.wg_old_title) + " · " + updatedAt(r, units)
