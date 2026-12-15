package com.noor.app.ui.weather

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.app.util.Formatter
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

@Composable
internal fun updatedLine(r: WeatherReading, units: WxUnits): String {
    val at = Instant.ofEpochSecond(r.fc.fetchedAt)
    val day = at.atZone(r.zone).toLocalDate()
    val time = units.time(at, r.zone) +
        if (day == r.today) "" else " (" + day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, units.f.locale) + ")"
    val updated = stringResource(R.string.wx_updated, time)
    return if (r.stale) updated + "\n" + stringResource(R.string.wx_stale) else updated
}
