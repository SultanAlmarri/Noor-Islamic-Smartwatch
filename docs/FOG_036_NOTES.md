# Fog and visibility, done properly (0.36, branch `plan/036-fog`, 9 December 2026)

Dawn fog is Dubai's most common weather danger. This piece adds, behind the Real weather switch only:

- on the weather page, a **fog line** among what is coming that matters, when fog is forecast for the coming night or
  morning ("Fog likely · 60% chance around 5:00 AM tomorrow · From 3:00 AM to 8:00 AM · visibility may drop to 200 m");
- on the **Visibility** page, the nearest airport's **live observation** ("Observed at Dubai International, 6:00 AM ·
  Fog · Visibility 400 m", with temperature, dew point, humidity and wind) and the station's **fog chance hour by hour**
  for the chosen day, with the least visibility, the chance of visibility under 1 km, the thunderstorm chance and the
  usual temperature error;
- `FogOutlook.dawnFog(...)` for the alerts builder.

Nothing was added to the home (Today) screen.

## Sources and their terms (read 9 December 2026)

### Deutscher Wetterdienst, MOSMIX (opendata.dwd.de)

- What: DWD's "Model Output Statistics" forecast for about 5,650 stations worldwide (5,649 in the catalogue),
  correcting ICON and ECMWF IFS with each station's own history. MOSMIX_L: hourly to +240 h, issued 4 times a day
  (files appear at about 04:20, 10:15, 16:18 and 22:15 UTC).
- File: `https://opendata.dwd.de/weather/local_forecasts/mos/MOSMIX_L/single_stations/<id>/kml/MOSMIX_L_LATEST_<id>.kmz`
  (checked live: Dubai 41194, 10,318 bytes; Gulf stations 10–12 KB, German ones about 19 KB; unzipped about 345 KB of
  KML). nginx sends an ETag and Last-Modified; Minhad sends `If-None-Match`, so an unchanged file costs a 304.
- Terms: `https://opendata.dwd.de/README.txt`: "Access is granted without registration"; DWD "stores your IP address
  for a maximum of 7 days in order to optimize and secure the server operation"; the terms are DWD's legal notice
  (`https://www.dwd.de/EN/service/legal_notice/legal_notice_node.html`): re-use "solely under the terms of the
  Creative Commons license BY 4.0 (CC BY 4.0) providing the source is duly acknowledged"; open spatial data "may be
  re-used under the Creative Commons licence conditions CC BY 4.0 providing the source is acknowledged". No rate
  limit, no per-device or traffic rule is stated anywhere I found (nor any welcome for app-scale polling: the
  research notes say the same). Minhad asks for one station's file at most every 3 hours, only with the weather page
  open.
- Credit shown: on the weather page's fog line "Deutscher Wetterdienst (MOSMIX), <station> station, <n> km away";
  on the Visibility page "Source: Deutscher Wetterdienst (MOSMIX). …" with the station, its distance and when DWD
  issued the forecast.
- Elements used (DWD's `MetElementDefinition.xml`, fetched): `VV` visibility (m); `wwM` probability of fog within the
  last hour (%); `VV10` probability of visibility below 1000 m (%); `wwT` probability of thunderstorms within the last
  hour (%); `E_TTT` absolute error of the 2 m temperature (K); `TTT`, `Td` (K). Note: `wwF` is **freezing rain**, not
  fog, and `Rd10` is a precipitation probability: neither is used. `wwT` is "-" (not offered) at German stations such
  as Leipzig; it is offered (as 0 that day) at Dubai.
- The station list (`app/src/main/assets/weather/mosmix_stations.txt`, 190 KB) was made from DWD's catalogue
  `https://www.dwd.de/DE/leistungen/met_verfahren_mosmix/mosmix_stationskatalog.cfg?view=nasPublication` (299,502
  bytes, Latin-1). Its positions are **degrees.minutes** (Dubai "25.15 55.20" = 25.25°, 55.333°, as the station's own
  KML says); one entry (37531 GORI) says "41.60", read as 42.0°. All 5,649 catalogue ids have a single-station
  folder; 396 folders not in the catalogue are ignored. Bundled rather than fetched: choosing on the phone sends no
  position, and the catalogue rarely changes.

### aviationweather.gov Data API (NOAA Aviation Weather Center)

- The owner reports written approval from AWC for METARs fetched from each phone (brief 036). The reply itself is not
  in the repository.
- Endpoint: `https://aviationweather.gov/api/data/metar?ids=OMDB,OMSJ,OMDM&format=json` (checked live: 200, JSON, the
  newest report of each airport, `Cache-control: max-age=60`; 204 when there is none).
- Rules on `https://aviationweather.gov/data/api/` (read 9 December 2026): "All requests are rate limited to 100
  requests per minute"; "Set a custom user agent to prevent automated filtering inadvertently blocking valid
  traffic"; "Consider product update frequency … most METARs update once per hour"; "Undocumented query parameter
  requests are restricted". Minhad sends `Minhad/0.36 (minhad.app@gmail.com)` (the app's existing User-Agent, the
  same Open-Meteo gets), uses only `ids` and `format`, asks one request for up to three airports, at most every
  20 minutes, only with the weather page open, and waits an hour after a 429 or 403.
- Licence: NWS/NOAA information is public domain unless marked (research notes, `observations_aviation_stations.md`).
  Credit shown: "Observation: aviationweather.gov / <ICAO>".
- The JSON's `visib` is in statute miles ("6+"), so the visibility and the weather are read from the report's own text
  (`rawOb`): metres ("0400", "9999" = 10 km or more, CAVOK), or miles in the US ("1/4SM", "1 1/2SM", "P6SM").
- The airport list (`app/src/main/assets/weather/metar_stations.txt`, 305 KB, 7,751 airports) was made from
  `https://aviationweather.gov/data/cache/stations.cache.json.gz` (the stations whose site types include METAR), with
  names tidied ("Intl" → "International") and Arabic names written for 53 airports of the Gulf and the Arab world
  (Zayed International for OMAA, renamed in 2024; Hamad International for OTHH).

The script that made both lists was a one-off in the session's scratch folder (Python, standard library); the steps are
above, and the lists carry their source and date in their first lines.

## How it works

- `weather/Mosmix.kt`: the KMZ is unzipped with `java.util.zip` and the KML read with SAX (only the seven elements
  above are kept); "-" is NaN; `Stations` holds both bundled lists and the nearest-station search (great circle,
  across the date line, within `Stations.MAX_KM` = 50 km).
- `weather/Metar.kt`: the JSON answer, the report's main part (up to TEMPO, BECMG, NOSIG, RMK…), its visibility, its
  present-weather groups, and their words (`WxWord`, 55 kinds: fog, shallow fog, fog patches, mist, haze, dust,
  blowing dust and sand, dust and sand storms, rain, showers, thunderstorms, snow, hail…), in plain English and Arabic
  (`wx_mw_*` strings). Trend and recent weather ("REDZ") are not read as weather now.
- `weather/FogOutlook.kt` (pure, tested): the window is from now to the next 11:00 local that is at least 3 hours
  away. A MOSMIX step's fog chance is for the hour before it. The fog is the run of hours at or above the threshold
  (20% on the page) around the likeliest hour; "likely" from 50%, "possible" below. Where no station is within 50 km,
  Open-Meteo stands in: hours with the fog code (45, 48), or under 1 km of visibility in air at least 90% humid (dust
  also brings the model's visibility down), with **no** percentage shown, and the line says so.
- `weather/FogRepository.kt`: fetches and keeps (files/weather/fog), as described above; `clear()` on the switch
  turned off. It shows nothing from the model until it knows whether a station is near, so a model line never appears
  and then vanishes when the station's file arrives.
- `ui/weather/FogViews.kt`: `FogAlert` (the weather page's line, in a cool silver tint beside the amber rain/dust
  alert; it also keeps the data fresh every 15 minutes while the page is open) and `FogDetail` (the Visibility page).
  A report older than 3 hours is not shown as now; one older than 75 minutes says "(the latest report)". When airports
  are near but none reported lately, the page says so.

### For the alerts builder

```kotlin
val repo = com.noor.app.weather.FogRepository.of(context)
repo.refresh(lat, lon)                       // only while Real weather is on; cheap when fresh
val fog: FogOutlook.DawnFog? = FogOutlook.dawnFog(
    mosmix = repo.mosmix.value?.data,        // null: no station near (or not fetched yet)
    forecast = forecast,                     // the WeatherRepository's Forecast, the stand-in
    now = Instant.now(), zone = zone,
    minChance = FogOutlook.SHOW_CHANCE)      // 20 %; an alert may want more, e.g. LIKELY_CHANCE (50)
// fog.chance (Int?, null = model, no %), fog.from, fog.until, fog.peakAt (start of the likeliest hour),
// fog.lowestVisibility (m, NaN if none), fog.likely, fog.source (MOSMIX or MODEL).
```

Before calling `dawnFog` with only the forecast, check `repo.stationNear.value == false`; otherwise a station's
calibrated chance may be on its way.

## Hooks into shared files (small, marked "0.36 fog")

- `ui/weather/WeatherPage.kt`, `WeatherCards`: one line after `Urgent(...)`: `FogAlert(r, units, point) { open(Detail.VISIBILITY, r.today) }`.
- `ui/weather/WeatherDetails.kt`, `DetailBody`: one line after `Extra(...)`: `if (d == Detail.VISIBILITY) FogDetail(r, units, point, day)`.
- `ui/settings/SettingsViewModel.kt`, `setRealWeather`: one line, `FogRepository.of(app).clear()` when turned off.
- `values/strings.xml` and `values-ar/strings.xml`: one block at the end (96 strings each). Like the rest of the
  weather's strings, English and Arabic only (the nine Beta languages show the English).
- `docs/PRIVACY.md`: one paragraph in English and one in Arabic under "Real weather".

## What was tested (exactly)

Unit tests, run on the PC on 9 December 2026 with `tools/pc/gradle.sh w036-fog <log> :app:testDebugUnitTest --tests
<class>... ` (TEST_FORKS=6), BUILD SUCCESSFUL: FogOutlookTest 6/6, MetarTextTest 5/5, MosmixParseTest 4/4,
StationsTest 5/5, MetarJsonTest 1/1 (21 tests, 0 failures, 0 errors); and the existing NumeralsInStringsTest 1/1
(no Arabic-Indic digit in the new Arabic strings) and ForecastTest 6/6. The app's main code compiled with them (debug).
The whole test suite and the release build were not run.

- `MosmixParseTest` (JVM): the two real KMZ files as fetched (Dubai 41194 and Leipzig 10469, issued 2026-12-09 09:00
  UTC): station, position, issue time, 247 hourly steps, values in their units, "-" as NaN, the hour a step covers.
- `StationsTest` (JVM): the bundled lists (5,649 and 7,751 entries); the nearest station and airports for Al Karama
  (Dubai), Abu Dhabi, Makkah, the Empty Quarter (none), and across the date line (Taveuni); distances checked against
  a separate Python calculation.
- `MetarTextTest` (JVM): real reports of 9 December (OMDB, OMSJ, OMDW, LFOK, LFBL, EPPO, EKYT, LKTB) and US-style
  miles written for the test: visibility, weather of the main part only, and 26 groups in words.
- `FogOutlookTest` (JVM): the window, a made-up Dubai dawn fog (run, peak, threshold, a later fog outside the window,
  the window moving on at 9 AM), a fog under way now, the real Leipzig evening (22%) and Dubai (none) files,
  thunder, and the model stand-in (humid fog yes, dry dust no, an old station file giving way).
- `MetarJsonTest` (Robolectric): the two real JSON answers.

## What was not tested

- **Nothing was run on a phone or an emulator** (the coordinator does device checks). The cards were not rendered
  or seen: their look, spacing, right-to-left layout and Arabic wording on screen are unchecked.
- The network code (`FogRepository`: ETag/304, 404 → next station, 204, back-off, files kept and cleared) was not run;
  only the URLs and answers were checked by hand with curl.
- Android's own SAX parser was not exercised (the tests use the JVM's); both read the file's ISO-8859-1 declaration.
- No real fog case from MOSMIX in the Gulf was available on the day (Dubai's highest fog chance in the ten days was
  2%); the dawn-fog logic is tested on made-up hours and on Leipzig's real 22%.
- How well MOSMIX forecasts fog in the Gulf was not measured; no published verification was found.
