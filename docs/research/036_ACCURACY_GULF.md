# Which free forecast is most accurate in Dubai and Abu Dhabi: a 2024–2026 backtest

*Research report, 9 December 2026. Every number here was computed on the owner's PC from public archives: NOAA's
hourly airport observations and Open-Meteo's archives of past forecasts. The scripts are in
`tools/weather/backtest/` and rerun from scratch with five commands (see its README). Nothing here was tested on a
phone.*

## In plain words

**We took what each free weather model predicted for Dubai and Abu Dhabi airports over almost three years, and
checked it against what the airports actually measured, hour by hour.** That is about 24,000 hours of real
observations per airport, from January 2024 to 5 December 2026, against up to 14 models.

**1. No model is best everywhere, not even across the UAE.** For tomorrow's temperature (October 2025 to
December 2026, the period in which all the main models can be compared on the same hours):

- At **Abu Dhabi airport**, the German model **ICON** is far ahead. Its typical miss is **0.8 °C**. ECMWF's 9 km
  model, which Open-Meteo serves by default there, misses by **1.6 °C** and is too cold at night.
- At **Dubai airport**, every model is too cold, by up to 4 °C at night. ICON (1.5 °C) and ECMWF's AI model AIFS
  (1.6 °C) are least wrong; ECMWF's 9 km model misses by 1.9 °C; the Japanese, American, Chinese, British,
  French and Canadian models by 2.0 to 3.8 °C.
- **MET Norway**, Minhad's fallback, passes on ECMWF's 9 km model with its own height correction of temperature.
  The 9 km model scored in the middle of the field (1.6 °C at Abu Dhabi, 1.9 °C at Dubai tomorrow); MET Norway's
  correction itself could not be tested, because it keeps no archive.
- The two airports are about 115 km apart. A model that is excellent at one is ordinary at the other. So there is
  no honest claim of "the most accurate source for the UAE", only "the most accurate at this airport".

**2. Averaging three good models is a safe choice everywhere.** The average of **ICON, ECMWF 9 km and AIFS**
missed tomorrow's temperature by 1.4 °C at Dubai (better than any single model) and 1.0 °C at Abu Dhabi (second
only to ICON alone). Unlike any single model, it was never more than 0.2 °C from the best at either airport.
(This trio was picked after seeing the single-model results, so treat it as a strong hint rather than proof; the
blends learned without hindsight point the same way.)

**3. The biggest gain is not choosing a model, it is correcting it.** A model's error at an airport is mostly the
same night after night: Dubai airport is warmer at night than the model's grid square, which mixes sea, sand and
suburbs. Subtracting each model's average error at each hour of the day over the last 30 days (using only reports
that were already in the past when the forecast was made) **halves the error at Dubai**: tomorrow's typical miss
falls from 1.5–1.9 °C to **0.8–0.9 °C**. The three-model average, corrected this way, missed by **0.7 °C at both
airports** tomorrow, and by 0.9 °C five days ahead. The German weather service's MOSMIX forecasts are built on
the same idea (a statistical correction against each station's own past reports), which makes MOSMIX the source
most worth testing next at the two airports. MOSMIX keeps no public archive, so it could not be tested here.

**4. For other things, other models win** (typical miss tomorrow, both airports):

| What | Best here | How good | Avoid |
|---|---|---|---|
| Temperature | ICON at Abu Dhabi; the ICON + ECMWF 9 km + AIFS average at Dubai | 0.8–1.4 °C raw; 0.7 °C corrected | Canada's GEM, Korea's KMA, Australia's BOM, France's ARPEGE (2.9–3.8 °C at Dubai) |
| Humidity (dew point) | ECMWF (9 km or 0.25°), or the average of five models | 1.8–2.1 °C | GFS (3.3 °C, far too dry) |
| Wind speed | The average of five models (ICON, ECMWF 9 km, AIFS, GFS, UK) | about 0.9 m/s | ECMWF or ICON alone (too weak by about 1 m/s) |
| Wind direction | ECMWF, AIFS, ICON (all close) | 24–29° off on average | – |
| Rain on a given day | ECMWF AIFS (fewest false alarms); ECMWF and UK catch more but with more false alarms | about 5 to 6 rain days in 10 caught | GFS and ICON (miss half or more at Abu Dhabi) |
| Fog | Only ECMWF 9 km (today), the UK model and ICON ever forecast fog | 1 to 2 fog nights in 5 caught, with more false alarms than hits | All the others never forecast fog |
| Dust and haze | None: weather models' visibility catches only 6–16 % of dusty hours | very weak | – |
| Cloud cover | None beats the rule "the sky is clear", which is right 81–82 % of the time here | weak | – |

**5. Open-Meteo's default (`best_match`) is not one model in the UAE.** In the archive and live today it serves
**ICON at Dubai airport** (except at day 7, where it switches to ECMWF) and **ECMWF 9 km at Abu Dhabi airport**.
At Abu Dhabi that makes the default twice as wrong as ICON (1.6 °C against 0.8 °C tomorrow). The earlier research
had inferred that `best_match` would be ECMWF everywhere in the Gulf; that is wrong for Dubai.

**6. The 16 April 2024 flood.** Dubai airport recorded 142 mm of rain in 24 hours. ECMWF already gave the
airport 76 mm for that day a week ahead, and ICON 58 mm six days ahead; from four days out ICON and ECMWF gave
65–135 mm. GFS caught on only four days ahead, and China's CMA never did (34 mm at most).

**What Minhad should do**, in order:

1. **Ask Open-Meteo for named models, not `best_match`**: ICON, ECMWF IFS 9 km, ECMWF AIFS, GFS and the UK Met
   Office model. Show the average of the first three for temperature, and the average of all five for humidity and
   wind. Open-Meteo counts each extra model as an extra call, so this is five calls per refresh, which matters for
   its free limits.
2. **Correct the forecast with the nearest airport's own reports where one is close.** The phone could do this
   alone: fetch the last 30 days of the airport's reports (aviationweather.gov keeps 30 days) and the same models'
   forecasts for that point over the same 30 days (Open-Meteo's Previous Runs API), and subtract each hour's
   average error. Here that halved the temperature error at Dubai. (Whether aviationweather.gov's request limit
   allows this from every phone is still the open question from the sources report.) This is a design suggestion: the method was
   backtested on the PC; nothing was built, and nothing was tried on a phone. How far from the airport the
   correction still helps is not known; the Al Maktoum and Sharjah results below give a first hint.
3. **Compare MOSMIX live for a month** at Dubai and Abu Dhabi airports before deciding how to use it. It is built
   on the same idea as step 2, but it has no archive to test.
4. **Show rain as a chance, fog and dust as a risk, never as a certainty.** Even the best model catches only about
   6 rain days in 10 and 2 fog nights in 5, and none catches dust from its visibility; for dust, use a dust model
   (not tested here).
5. **Never claim "the most accurate weather in the UAE".** What Minhad can honestly say, if it does steps 1 and 2:
   "built from the world's leading models, checked against Dubai and Abu Dhabi airports".

---

## How the test was done

### Observations: what the airports reported

- **Source:** NOAA's Global Historical Climatology Network hourly (GHCNh), one file per station and year, 12 files
  ([NCEI GHCNh](https://www.ncei.noaa.gov/products/global-historical-climatology-network-hourly)). NOAA's older
  ISD access service stops on 24 August 2025 for these stations, so GHCNh was used for every year.
- **Stations:** Dubai International (OMDB, WMO 41194), Abu Dhabi Zayed International (OMAA, WMO 41217; 41216 is
  Al Bateen, the old city airport), Dubai Al Maktoum (OMDW, no WMO number of its own) and Sharjah (OMSJ, 41196).
- **Decoding:** GHCNh's own values, with suspect or erroneous ones dropped by their quality codes, plus the raw
  METAR and SYNOP text kept in each record: gusts, visibility (CAVOK and 9999 = 10 km), cloud layers, present and
  recent weather (rain, thunder, fog, mist, dust, sand, haze), SYNOP total cloud in eighths (oktas) and SYNOP rain
  amounts. For each UTC hour the report at :00 (or within 10 minutes) is used; routine reports are preferred.
- **Events:** rain in an hour = rain, drizzle, showers or thunderstorms with rain reported in that hour, or "recent
  rain" in that hour's report. Fog = visibility below 1 km without rain or dust, or fog reported. Dust = dust, sand,
  duststorm or sandstorm reported; haze = haze or smoke.
- **What there was to find** (1 January 2024 to 5 December 2026):

| Airport | Hours | Hours with rain | Days with rain | Fog hours (nights) | Dust hours | Haze hours |
|---|---|---|---|---|---|---|
| Dubai (OMDB) | 24,404 | 129 | 33 of 1,007 | 12 (7) | 877 | 881 |
| Abu Dhabi (OMAA) | 24,417 | 109 | 35 of 1,009 | 48 (20) | 389 | 860 |
| Al Maktoum (OMDW) | 24,153 | 112 | 32 of 1,003 | 117 (37) | 958 | 993 |
| Sharjah (OMSJ) | 24,411 | 161 | 43 of 1,009 | 41 (19) | 363 | 864 |

  Rain, fog and dust are rare. Scores for them rest on a few dozen events and are rough.

### Forecasts: what each model had predicted

- **Day 0** (the first 24 hours of each run, stitched together) from Open-Meteo's Historical Forecast API; **days 1
  to 7** from its Previous Runs API, where "day N" is the value the model gave about N × 24 hours before the hour
  ([Open-Meteo previous runs](https://open-meteo.com/en/docs/previous-runs-api)). All at the airports'
  coordinates, in UTC; local time is UTC+4.
- **Models** (Open-Meteo's names): `best_match`, ECMWF IFS 9 km (`ecmwf_ifs`), ECMWF IFS 0.25° (`ecmwf_ifs025`),
  ECMWF AIFS (`ecmwf_aifs025_single`), NOAA GFS (`gfs_global`), NOAA AIGFS (`ncep_aigfs025`), DWD ICON
  (`icon_global`), UK Met Office 10 km (`ukmo_global_deterministic_10km`), Météo-France ARPEGE
  (`meteofrance_arpege_world`), JMA GSM, Canada GEM (`gem_global`), CMA GRAPES, Australia BOM ACCESS-G, and Korea
  KMA GDPS.
- **What was fetched**, to keep the load on Open-Meteo modest: all 14 models at Dubai for day 1; seven main
  candidates (ECMWF 9 km, 0.25° and AIFS, GFS, ICON, UK, `best_match`) at Dubai and Abu Dhabi for day 0 and days 1
  to 7 (days 2 to 7 from January 2025 only, plus April–June 2024 at Dubai for the flood); ECMWF 9 km, ICON and the
  UK model at day 0 for Al Maktoum and Sharjah. Days 2 to 7 leave out gusts and weather codes.
- **Archive periods differ, and they matter.** For Dubai below; Abu Dhabi has the same periods, with grid points
  1 to 12 km from the airport (ECMWF 0.25° the farthest). "Jan 2024 →" means from January 2024 (some from the
  19th) to December 2026.

| Model | Its grid point, distance from Dubai airport | Day 0 | Day 1 |
|---|---|---|---|
| Open-Meteo best_match | 3 km | Jan 2024 → | Jan 2024 → |
| ECMWF IFS 9 km | 2 km | Jan 2024 → | **only from 1 Oct 2025** |
| ECMWF IFS 0.25° | **14 km, inland** | Feb 2024 → | Feb 2024 → |
| ECMWF AIFS (AI) | 14 km | from Feb 2025 | from Feb 2025 |
| NOAA GFS | 7 km | Jan 2024 → | Jan 2024 → |
| NOAA AIGFS (AI) | 14 km | – | **2026 only** |
| DWD ICON | 2 km | Jan 2024 → | Jan 2024 → |
| UK Met Office | 6 km | Jan 2024 → | from Aug 2024 |
| Météo-France ARPEGE | 12 km | – | Jan 2024 → |
| JMA GSM | 30 km | – | Jan 2024 → |
| Canada GEM | 6 km | – | Jan 2024 → |
| CMA GRAPES | 6 km | – | Jan 2024 → (−50 °C values for weeks in April–May 2024 removed) |
| BOM ACCESS-G | 8 km | – | **ended July 2025** |
| KMA GDPS | 3 km | – | **Feb 2025 to Apr 2026 only** |

### Scores

- **Typical miss** = mean absolute error (MAE): the average size of the error, whichever way. **Bias** = the
  average error with its sign (negative = forecast too cold, too dry or too weak). RMSE is in the full tables.
- Models with different archive periods are compared **on the same hours only** ("common sample"). Two windows:
  **"long"**, February 2024 to December 2026, for the models archived since early 2024; **"recent"**, 1 October
  2025 to 5 December 2026, which adds ECMWF 9 km, AIFS and the UK model.
- **Wind direction**: average angle between forecast and observed direction, only when the wind was at least
  2 m/s. **Cloud**: forecast cloud cover (%) against SYNOP total cloud (oktas × 12.5 %), and the share of hours in
  the right class (clear 0–2 oktas, partly 3–5, overcast 6–8). **Rain, fog, dust**: hit rate (POD: share of events
  forecast), false-alarm ratio (FAR: share of warnings that did not happen), critical success index (CSI: hits ÷
  (hits + misses + false alarms), 1 = perfect) and frequency bias (how many times more often the model forecast the
  event than it happened).
- **Corrections, never peeking.** "Rolling": subtract the model's average error at the same hour of day over the
  last 30 days, counting only hours that were already observed when the forecast was issued. "Learned":
  subtract the average error by hour and season learned on the first part of the period, scored on the second
  part. **Blends**: the mean of all models, and the mean of the three best on the first part, scored on the second
  part; and two fixed averages chosen after seeing the single-model results: ICON + ECMWF 9 km + AIFS, and those
  three plus GFS and the UK model. (Those two were picked with hindsight, so their scores flatter them slightly;
  the learned blends above do not.)

---

## Results

### Temperature: tomorrow, every model (Dubai, February 2024 to December 2026)

Typical miss (MAE, °C) of tomorrow's forecast (day 1), each model over its own archive period, and its bias
(negative = too cold). Dubai is the only airport for which all 14 models were fetched.

| Model | Typical miss | Bias | Hours scored |
|---|---|---|---|
| ECMWF AIFS (AI), from Feb 2025 | **1.70** | −0.77 | 14,376 |
| DWD ICON | **1.84** | −1.47 | 23,780 |
| Open-Meteo best_match (= ICON here) | 1.84 | −1.47 | 23,780 |
| ECMWF IFS 9 km, from Oct 2025 | 1.93 | −1.76 | 9,026 |
| NOAA AIGFS (AI), 2026 only | 2.09 | −1.29 | 5,279 |
| JMA GSM | 2.13 | −1.53 | 24,224 |
| NOAA GFS | 2.23 | −1.48 | 23,780 |
| CMA GRAPES | 2.33 | −1.98 | 21,769 |
| ECMWF IFS 0.25° (grid point 14 km inland) | 2.36 | −1.57 | 23,408 |
| UK Met Office, from Aug 2024 | 2.55 | −2.15 | 14,677 |
| Météo-France ARPEGE | 2.91 | −2.30 | 23,780 |
| KMA GDPS, Feb 2025 – Apr 2026 | 3.23 | −3.03 | 8,826 |
| Canada GEM | 3.67 | −3.54 | 23,663 |
| BOM ACCESS-G, to Jul 2025 | 3.75 | −3.67 | 12,683 |

Periods differ, so this table only sorts the field roughly; the fair comparisons are the ones below, on identical
hours.

### Temperature on the same hours, by lead day (1 October 2025 to 5 December 2026)

Typical miss in °C; in brackets, after the rolling 30-day correction. "Day 0" is today, "day 1" tomorrow, and so
on. ICON and the UK model have no day-7 forecast in the archive, so the two averages stop at day 6. Each column
scores 7,000 to 8,800 hours on which all its models had a forecast.

**Dubai International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.6 (0.8) | 1.9 (0.8) | 2.1 (0.9) | 2.1 (1.0) | 2.3 (1.1) | 2.3 (1.1) | 2.3 (1.2) | 2.4 (1.3) |
| ECMWF 0.25° | 2.1 (0.8) | 2.3 (0.9) | 2.5 (1.0) | 2.6 (1.0) | 2.7 (1.0) | 2.7 (1.1) | 2.5 (1.2) | 2.5 (1.3) |
| ECMWF AIFS | 1.7 (0.8) | 1.6 (0.8) | 1.7 (0.9) | 1.7 (0.9) | 1.7 (0.9) | 1.7 (0.9) | 1.7 (1.0) | 1.8 (1.0) |
| ICON | 1.5 (0.9) | 1.5 (0.9) | 1.7 (1.1) | 1.7 (1.1) | 1.7 (1.1) | 1.7 (1.2) | 1.8 (1.3) | – |
| GFS | 2.2 (0.9) | 2.4 (0.9) | 2.4 (1.1) | 2.4 (1.1) | 2.5 (1.2) | 2.5 (1.2) | 2.5 (1.3) | 2.5 (1.5) |
| UK Met Office | 2.4 (1.0) | 2.5 (1.1) | 2.5 (1.1) | 2.5 (1.2) | 2.7 (1.3) | 2.7 (1.3) | 2.5 (1.4) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 1.4 (0.7) | 1.4 (0.7) | 1.5 (0.8) | 1.6 (0.9) | 1.6 (0.9) | 1.6 (0.9) | 1.7 (1.0) | – |
| **Average of those and GFS, UK** | 1.6 (0.7) | 1.7 (0.7) | 1.8 (0.8) | 1.8 (0.9) | 1.9 (0.9) | 1.9 (0.9) | 1.9 (1.0) | – |

**Abu Dhabi International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.3 (0.7) | 1.6 (0.8) | 1.7 (0.9) | 1.9 (1.0) | 1.9 (1.0) | 2.0 (1.1) | 2.0 (1.2) | 2.1 (1.3) |
| ECMWF 0.25° | 1.2 (0.7) | 1.5 (0.8) | 1.7 (0.8) | 1.8 (0.9) | 1.9 (1.0) | 2.0 (1.1) | 2.0 (1.2) | 2.1 (1.3) |
| ECMWF AIFS | 1.2 (0.7) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.9) | 1.5 (0.9) | 1.5 (1.0) |
| ICON | 0.7 (0.6) | 0.8 (0.7) | 0.9 (0.8) | 0.9 (0.9) | 1.0 (1.0) | 1.0 (1.0) | 1.1 (1.1) | – |
| GFS | 1.7 (0.9) | 1.8 (0.9) | 1.8 (1.1) | 1.8 (1.1) | 1.9 (1.2) | 1.9 (1.2) | 2.0 (1.4) | 2.1 (1.5) |
| UK Met Office | 1.6 (0.9) | 1.7 (1.0) | 1.8 (1.0) | 1.9 (1.1) | 2.0 (1.2) | 2.0 (1.3) | 2.1 (1.4) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 0.8 (0.6) | 1.0 (0.7) | 1.0 (0.7) | 1.1 (0.8) | 1.2 (0.8) | 1.2 (0.9) | 1.3 (0.9) | – |
| **Average of those and GFS, UK** | 1.0 (0.6) | 1.1 (0.7) | 1.2 (0.7) | 1.3 (0.8) | 1.3 (0.8) | 1.3 (0.8) | 1.4 (0.9) | – |

**Reading this:**

- **At Abu Dhabi, ICON is in a class of its own** for temperature: 0.7–1.0 °C up to day 5, with almost no bias
  at any hour (−0.6 to +0.5 °C in every 3-hour block). Every other model is 1.2–2.1 °C, and too cold at night.
- **At Dubai, every model is too cold, by 0.8 to 2.0 °C on average and by 1.3 to 4 °C at night** (21:00–06:00
  local; ICON is the least cold at night, the UK model and ECMWF 0.25° the most).
  ICON and AIFS are least wrong raw; after correction all the good models land at 0.8–0.9 °C tomorrow.
- **ECMWF's AI model AIFS loses accuracy most slowly**: at day 7 it is still at 1.8 °C (Dubai) and 1.5 °C (Abu
  Dhabi), while ECMWF's own physics model has drifted to 2.1–2.4 °C. The earlier research expected AIFS to be too
  coarse for the coast; at these two airports it is not. One weakness: AIFS jumps between its 6-hourly outputs, so
  it is about 2 °C too warm at Abu Dhabi between 06:00 and 09:00 and too cold at midday (Open-Meteo fills the hours
  between AIFS's 6-hourly values; this explanation is an inference).
- **ECMWF 9 km beats ECMWF 0.25° at Dubai** (1.9 against 2.3 °C tomorrow), as expected from its grid point being
  2 km from the airport rather than 14 km inland. At Abu Dhabi they are equal.
- **The correction matters more than the choice of model.** At Dubai it halves every model's error. At Abu Dhabi it
  helps every model, ICON least (0.8 to 0.7 °C), because ICON has little bias to remove.
- **Seasons:** at Dubai the errors are larger in summer (June–September: ICON 2.0, ECMWF 9 km 2.1, AIFS 1.7 °C
  tomorrow) than in winter (1.5, 1.8, 1.5 °C).

### Blends, learned on the first part and tested on the second

Typical miss tomorrow (°C), on the hours where all members exist. "Best" = the model that was best on the
training part. "Rolling" = minus the last 30 days' bias by hour. Window "long": learned on February 2024 to June
2025, tested on July 2025 to December 2026. Window "recent": learned on October 2025 to May 2026, tested on May to
December 2026.

| Airport, window (members) | Best single model | Mean of all | Mean of best 3 | Best, rolling | Best 3, rolling |
|---|---|---|---|---|---|
| Dubai, long (7: ECMWF 0.25°, GFS, ICON, ARPEGE, JMA, GEM, CMA) | ICON 1.92 | 2.18 | 1.94 | 1.08 | **0.90** |
| Dubai, recent (10, with ECMWF 9 km, AIFS, UK) | ICON 1.61 | 1.96 | 1.56 | 0.93 | **0.82** |
| Abu Dhabi, long (3: ECMWF 0.25°, GFS, ICON) | ICON 0.84 | 1.14 | 1.14 | 0.79 | **0.69** |
| Abu Dhabi, recent (6, with ECMWF 9 km, AIFS, UK) | ICON 0.82 | 1.21 | 1.11 | 0.76 | **0.71** |

- **A plain average of many models is worse than the best model** at both airports, because the poor models pull
  it away. At Dubai an average of the three best is about as good as the best one; at Abu Dhabi ICON alone beats
  every average.
- **Average-then-correct is best everywhere**, by 0.05–0.2 °C over correcting the best single model. A correction
  "learned once" by hour and season (in `results.md`) is 0.04–0.09 °C worse than the rolling 30-day one at both
  airports.
- For tomorrow, the model that was best on the training part stayed best on the test part in all four cases, so
  choosing by past performance worked. (For today's forecast at Dubai, ECMWF 9 km overtook ICON in the test part.)

### Humidity (dew point), wind and direction

Dew point, typical miss in °C (after correction in brackets), same hours and window as above:

**Dubai International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.6 (1.6) | 2.1 (2.0) | 2.2 (2.1) | 2.3 (2.3) | 2.5 (2.5) | 2.6 (2.6) | 2.8 (2.8) | 3.0 (2.9) |
| ECMWF 0.25° | 1.8 (1.6) | 2.2 (2.0) | 2.3 (2.2) | 2.4 (2.3) | 2.6 (2.5) | 2.8 (2.7) | 2.9 (2.9) | 3.1 (3.0) |
| ECMWF AIFS | 1.7 (1.7) | 2.1 (1.8) | 2.2 (2.0) | 2.3 (2.0) | 2.4 (2.1) | 2.5 (2.2) | 2.6 (2.3) | 2.7 (2.5) |
| ICON | 2.4 (1.9) | 2.7 (2.1) | 2.8 (2.3) | 2.9 (2.3) | 3.0 (2.4) | 3.1 (2.5) | 3.1 (2.6) | – |
| GFS | 2.9 (2.2) | 3.3 (2.3) | 3.7 (2.6) | 3.9 (2.6) | 4.2 (3.0) | 4.2 (3.1) | 4.2 (3.2) | 4.4 (3.4) |
| UK Met Office | 2.6 (2.2) | 2.4 (2.4) | 2.6 (2.4) | 2.7 (2.6) | 3.0 (2.9) | 3.2 (3.1) | 3.2 (3.0) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 1.6 (1.5) | 2.0 (1.8) | 2.1 (1.9) | 2.2 (2.0) | 2.3 (2.1) | 2.4 (2.2) | 2.4 (2.3) | – |
| **Average of those and GFS, UK** | 1.6 (1.5) | 1.8 (1.8) | 1.9 (1.9) | 2.0 (2.0) | 2.1 (2.2) | 2.2 (2.2) | 2.3 (2.3) | – |

**Abu Dhabi International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.5 (1.4) | 1.9 (1.9) | 2.1 (2.0) | 2.3 (2.3) | 2.6 (2.6) | 2.8 (2.9) | 3.0 (3.0) | 3.2 (3.2) |
| ECMWF 0.25° | 1.5 (1.5) | 1.9 (1.9) | 2.0 (2.0) | 2.3 (2.3) | 2.6 (2.6) | 2.8 (2.8) | 2.9 (2.9) | 3.1 (3.1) |
| ECMWF AIFS | 1.7 (1.6) | 2.2 (1.8) | 2.3 (2.0) | 2.4 (2.1) | 2.5 (2.3) | 2.7 (2.4) | 2.8 (2.5) | 2.9 (2.6) |
| ICON | 1.8 (1.6) | 2.3 (2.0) | 2.5 (2.2) | 2.6 (2.3) | 2.8 (2.6) | 2.9 (2.6) | 3.0 (2.7) | – |
| GFS | 2.9 (2.3) | 3.3 (2.5) | 3.7 (2.7) | 3.9 (2.9) | 4.2 (3.2) | 4.2 (3.3) | 4.3 (3.5) | 4.4 (3.6) |
| UK Met Office | 2.5 (2.2) | 2.4 (2.4) | 2.6 (2.6) | 2.8 (2.7) | 3.1 (3.0) | 3.1 (3.1) | 3.3 (3.3) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 1.4 (1.4) | 1.8 (1.7) | 2.0 (1.9) | 2.1 (2.0) | 2.3 (2.2) | 2.4 (2.3) | 2.5 (2.4) | – |
| **Average of those and GFS, UK** | 1.5 (1.5) | 1.7 (1.8) | 1.9 (1.9) | 2.0 (2.1) | 2.2 (2.3) | 2.3 (2.4) | 2.4 (2.5) | – |

- **ECMWF is the best single model for humidity**: 1.5–2.3 °C up to day 3, with a bias under 1 °C. **GFS is far
  too dry** (2.2–3.5 °C too low), and ICON and AIFS too humid (+1.3 to +2.3 °C from day 1). Because GFS errs dry
  and ICON and AIFS err humid, **the average of all five beats ECMWF alone** from day 1 on, by 0.2–0.5 °C.
  Corrections help much less than for temperature, probably because humidity errors here come and go with the sea
  breeze and the wind direction rather than repeating every night (an inference, not tested).

Wind speed, typical miss in m/s (after correction in brackets):

**Dubai International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.4 (0.7) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.8) | 1.5 (0.9) | 1.6 (0.9) | 1.6 (1.0) |
| ECMWF 0.25° | 1.3 (0.8) | 1.3 (0.9) | 1.4 (0.9) | 1.4 (0.9) | 1.4 (0.9) | 1.5 (0.9) | 1.5 (1.0) | 1.5 (1.0) |
| ECMWF AIFS | 1.1 (0.8) | 1.1 (0.9) | 1.1 (0.9) | 1.1 (0.9) | 1.1 (0.9) | 1.2 (1.0) | 1.2 (1.0) | 1.3 (1.1) |
| ICON | 1.4 (0.7) | 1.4 (0.8) | 1.4 (0.8) | 1.4 (0.8) | 1.5 (0.9) | 1.5 (0.9) | 1.5 (1.0) | – |
| GFS | 1.0 (1.0) | 1.0 (1.0) | 1.1 (1.0) | 1.1 (1.1) | 1.1 (1.1) | 1.2 (1.1) | 1.2 (1.2) | 1.3 (1.2) |
| UK Met Office | 1.0 (0.9) | 1.0 (1.0) | 1.0 (1.0) | 1.0 (1.0) | 1.1 (1.0) | 1.1 (1.1) | 1.2 (1.1) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 1.2 (0.7) | 1.2 (0.7) | 1.2 (0.7) | 1.2 (0.7) | 1.3 (0.8) | 1.3 (0.8) | 1.3 (0.8) | – |
| **Average of those and GFS, UK** | 1.0 (0.7) | 0.9 (0.7) | 1.0 (0.7) | 1.0 (0.8) | 1.0 (0.8) | 1.0 (0.8) | 1.0 (0.8) | – |

**Abu Dhabi International**

| Model | Day 0 | Day 1 | Day 2 | Day 3 | Day 4 | Day 5 | Day 6 | Day 7 |
|---|---|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.1 (0.8) | 1.1 (0.8) | 1.2 (0.9) | 1.2 (0.9) | 1.3 (1.0) | 1.3 (1.0) | 1.3 (1.1) | 1.3 (1.1) |
| ECMWF 0.25° | 1.0 (0.8) | 1.1 (0.9) | 1.1 (0.9) | 1.2 (0.9) | 1.2 (1.0) | 1.3 (1.1) | 1.3 (1.1) | 1.3 (1.2) |
| ECMWF AIFS | 1.1 (0.8) | 1.0 (0.9) | 1.0 (0.9) | 1.1 (0.9) | 1.1 (1.0) | 1.1 (1.0) | 1.2 (1.1) | 1.2 (1.1) |
| ICON | 1.1 (0.8) | 1.1 (0.8) | 1.2 (0.9) | 1.2 (0.9) | 1.2 (1.0) | 1.3 (1.0) | 1.3 (1.1) | – |
| GFS | 1.0 (1.0) | 1.1 (1.0) | 1.1 (1.0) | 1.1 (1.1) | 1.2 (1.1) | 1.2 (1.1) | 1.3 (1.2) | 1.3 (1.3) |
| UK Met Office | 1.0 (0.9) | 1.1 (1.0) | 1.1 (1.0) | 1.1 (1.1) | 1.1 (1.1) | 1.2 (1.2) | 1.3 (1.3) | – |
| **Average of ICON, ECMWF 9 km, AIFS** | 1.0 (0.7) | 1.0 (0.8) | 1.0 (0.8) | 1.1 (0.8) | 1.1 (0.9) | 1.1 (0.9) | 1.1 (1.0) | – |
| **Average of those and GFS, UK** | 0.8 (0.7) | 0.8 (0.8) | 0.9 (0.8) | 0.9 (0.8) | 0.9 (0.9) | 1.0 (0.9) | 1.0 (1.0) | – |

- **For wind speed, the average of all five is best** (0.8–1.0 m/s up to day 6, 0.7–1.0 after correction). ECMWF
  and ICON alone are too weak by 0.7–1.3 m/s; GFS and the UK model have little bias (−0.4 to +0.5 m/s).
- **Wind direction** (typical angle off, wind ≥ 2 m/s): tomorrow ECMWF 24–28°, AIFS 24–26°, ICON 26–29°, GFS
  29–31°; at day 7 AIFS 32–34° against 38–45° for the others. The other models at Dubai were 30–36° tomorrow.
- **Gusts** are badly underestimated by every model on the few hours when the airports reported a gust (50–56
  hours each): by 2.5–3.5 m/s for ECMWF 9 km and the UK model, 4–6 m/s for GFS, ICON and GEM. Gust forecasts
  should be shown as "gusts possible", not as numbers to trust.

### Cloud

At the 3-hourly synoptic hours, Dubai's sky was clear (0–2 oktas) 81 % of the time and Abu Dhabi's 82 %. **No
model clearly beats the rule "always clear"** at getting the class right: ECMWF 0.25° and Canada's GEM match it
(80–82 %), because they rarely forecast cloud; most others score 66–80 %, because they forecast cloud too often
(bias up to +15 percentage points). Korea's KMA scored 85 % at Dubai, but only over its 14 months, whose clear-sky
share was not computed separately, so that is not a proven win. Cloud forecasts are good enough for a picture of the sky, not for a promise.

### Rain

Hours with rain (model ≥ 0.1 mm in the hour) are poorly forecast by every model: even on day 0 the best CSI is
0.24–0.28, with about 7 false alarms for every 3 hits. **Whole days** (model ≥ 0.5 mm in the local day, against
any rain reported that day) are better, at days 0 and 1:

| Model | Dubai: caught / false-alarm ratio / CSI (rain days) | Abu Dhabi: caught / false-alarm ratio / CSI (rain days) |
|---|---|---|
| ECMWF AIFS, day 1 (from Feb 2025) | 62 % / 11 % / 0.57 (13) | 50 % / 29 % / 0.42 (10) |
| ECMWF 9 km, day 0 | 64 % / 48 % / 0.40 (33) | 51 % / 42 % / 0.38 (35) |
| ECMWF 0.25°, day 1 | 57 % / 43 % / 0.40 (30) | 45 % / 35 % / 0.37 (33) |
| UK Met Office, day 0 | 79 % / 32 % / 0.58 (33) | 54 % / 49 % / 0.36 (35) |
| ICON, day 1 | 52 % / 35 % / 0.40 (33) | 29 % / 23 % / 0.27 (34) |
| GFS, day 1 | 42 % / 30 % / 0.36 (33) | 26 % / 50 % / 0.21 (34) |

With only 10 to 35 rain days per model, a difference of 0.1 in CSI is within chance. What is clear: GFS and ICON
miss half or more of the rain days at Abu Dhabi; the UK model and ECMWF catch more but cry wolf more; AIFS has the
fewest false alarms. At days 5–7 most models' rain-day CSI falls to 0.1–0.3 (ECMWF 0.25° still scored 0.48 at
day 5 at Dubai); with 8 to 22 rain days per model in that period, these longer-range numbers are rough.

### Fog

Fog (visibility below 1 km) is rare at Dubai airport (12 hours on 7 nights in three years) and more common at
Abu Dhabi (48 hours, 20 nights) and Al Maktoum (117 hours). Only models that forecast visibility or a fog weather
code ever forecast fog:

| Model | Dubai fog nights: caught, false alarms | Abu Dhabi fog nights: caught, false alarms |
|---|---|---|
| ECMWF 9 km, day 0 (visibility) | 4 of 7, 10 false | 8 of 20, 16 false |
| UK Met Office, day 1 (code) | 2 of 5, 4 false | 5 of 15, 8 false |
| ICON, day 1 (code) | 2 of 7, 13 false | 3 of 20, 14 false |
| ECMWF 0.25°, AIFS, GFS and every other model | never forecast fog | never forecast fog |

At **Al Maktoum**, the foggiest of the four airports (37 fog nights), today's forecast caught 12 of the 37 nights
with ICON (8 false alarms), 7 with ECMWF 9 km (6 false) and 6 with the UK model (1 false). At Sharjah (19 fog
nights): ICON 8 (9 false), ECMWF 9 km 4 (9 false), UK 2 (2 false).

How often a fog warning came true ranged from about 1 in 6 (ICON at Dubai) to 6 in 7 (the UK model at Al Maktoum,
which rarely warns), and most fog nights came without any warning. That is useful as "fog possible tonight", not more.

### Dust and haze

On the 317–363 hours per airport when dust or haze was reported with visibility below 5 km, the models' own
visibility dropped below 5 km only 6–16 % of the time (ECMWF 9 km 15–16 %, UK 8–14 %, GFS never). Weather models'
visibility does not carry dust. Dust needs a dust model (CAMS, served by Open-Meteo's air-quality API), which was
not tested here.

### Open-Meteo's `best_match` in the UAE

Share of hours where `best_match` gave exactly the same temperature as a named model:

| Airport | Day 0 | Day 1 | Live check, 9 December 2026 |
|---|---|---|---|
| Dubai | ICON 95 % | ICON 95 % | identical to `icon_seamless` for all 72 hours |
| Abu Dhabi | ECMWF 9 km 100 % | ICON in 2024, ECMWF 9 km 100 % since October 2025 | identical to `ecmwf_ifs` for all 168 hours |

At day 7, where ICON has no forecast, `best_match` at Dubai switches to ECMWF. So `best_match` changes with the
place, the lead day and the date, which makes it hard to say what a user is shown. Asking for named models avoids
that.

### Al Maktoum and Sharjah (today's forecast only)

Only today's forecast (day 0) of three models was fetched for these two airports, January 2024 to December 2026
(about 23,700 hours each). Typical miss, raw (after the rolling correction):

| | Al Maktoum: temperature (°C) | dew point (°C) | wind (m/s) | Sharjah: temperature (°C) | dew point (°C) | wind (m/s) |
|---|---|---|---|---|---|---|
| ECMWF 9 km | 1.00 (0.84) | 1.75 (1.69) | 0.91 (0.85) | 1.18 (0.86) | 1.90 (1.76) | 0.96 (0.83) |
| ICON | 0.94 (0.84) | 1.86 (1.81) | 1.12 (0.89) | 1.06 (0.91) | 1.92 (1.82) | 1.05 (0.82) |
| UK Met Office | 1.33 (1.03) | 2.76 (2.35) | 1.09 (1.03) | 1.64 (1.08) | 2.67 (2.46) | 1.07 (0.96) |
| Average of the three | 0.87 (0.77) | 1.63 (1.56) | 0.82 (0.79) | 1.05 (0.80) | 1.76 (1.65) | 0.79 (0.75) |

- **Both airports behave like Abu Dhabi, not like Dubai International**: ECMWF 9 km and ICON are almost unbiased
  (−0.5 to +0.2 °C on average) and miss by about 1 °C. So the large night-time cold bias at Dubai International
  belongs to that airport (the city around it), not to Dubai as a whole. That is the strongest evidence here that
  a correction learned at one airport should not be applied far from it.
- ECMWF 9 km and ICON are close at both; the UK model is clearly worse. Wind direction: 22–27° off for all three.
- Al Maktoum sends no SYNOP reports, so its cloud could not be scored.

### 16 April 2024: the flood at Dubai airport

What the airport reported: rain in 19 hours of 16 April (local time), 44 mm in the six hours to 10:00, 45 mm in
the six hours to 22:00, and **142 mm in the 24 hours to 04:00 on 17 April** (the 6-hour report for 12:00–16:00
is missing from NOAA's file). What each model forecast for the local day 16 April at the airport point, in mm,
counting back from 7 days before:

| Model | 7 days before | 6 | 5 | 4 | 3 | 2 | 1 day before | Same day |
|---|---|---|---|---|---|---|---|---|
| ECMWF IFS 0.25° | **76** | **85** | 36 | **110** | **97** | 66 | **90** | 59 |
| DWD ICON (= `best_match` here) | – | 58 | 77 | **117** | 72 | 65 | **134** | **101** |
| NOAA GFS | 11 | 23 | 25 | 97 | 62 | 64 | 78 | **158** |
| Météo-France ARPEGE | – | – | – | – | **143** | 81 | **155** | – |
| JMA GSM | 52 | 26 | **120** | 31 | 17 | 70 | 80 | – |
| Canada GEM | 52 | 179 | 97 | 58 | 49 | 50 | 96 | – |
| CMA GRAPES | 7 | 7 | 17 | 16 | 12 | 11 | 34 | – |
| BOM ACCESS-G | 74 | 30 | 127 | 105 | 224 | 235 | 150 | – |
| ECMWF IFS 9 km | not archived for 2024 | | | | | | | 87 |
| UK Met Office | not archived for 2024 | | | | | | | 147 |

(ECMWF AIFS, NOAA AIGFS and KMA have no archive for April 2024. "–": the model's archive has no forecast that far
ahead, or none for that day. Models forecast for a grid square, the airport is a point, and the local day runs
00:00–24:00 UTC+4 while the airport's 24-hour total ends at 04:00 on the 17th, so only differences of tens of
millimetres mean anything.)

- **ECMWF saw it first.** A week ahead, ECMWF already gave the airport 76 mm for that day, then 85 mm six days
  ahead. No other model held such a signal that early except
  Australia's (74 mm), which then wavered.
- **ICON and ECMWF were in the right range from four days out** (65–135 mm), mostly somewhat below the 142 mm
  observed. **GFS caught on only four days ahead**; at five to seven days it gave 11–25 mm. **China's CMA never
  saw it** (7–34 mm). Australia's and Canada's models swung widely from day to day (30–235 mm).
- **The lesson for Minhad** is the one the earlier research drew: a week ahead, several models agreed on a very
  wet day, but the amounts jumped from run to run. Showing "very heavy rain likely" when most models agree, rather
  than one model's millimetres, would have been right here. One event proves nothing about the next.

---

## Limits: what this test cannot say

- **An airport is a point; a model is a grid square.** A 9 to 30 km square mixes sea, desert, city and irrigated
  land, so part of every error is the square not being the airport. The night cold bias at Dubai is probably the
  city and the airport's own heat, which no global model resolves. The results apply to the airports; a user in
  Al Barsha or Khalifa City may see different errors. The ECMWF 0.25° grid point used for Dubai is 14 km inland,
  which helps explain why it is worse than the 9 km version.
- **Archive periods differ.** ECMWF 9 km has day 1 onward only from October 2025; AIFS from February 2025; AIGFS
  2026 only; BOM ended in July 2025; KMA ended in April 2026. The "recent" window compares them fairly but covers
  only 14 months, one summer.
- **Observation gaps.** NOAA's file has few reports for March 2026 (about 80 hours per airport) and April 2026
  (about 180), and ends on 5 December 2026. SYNOP reports, which give total cloud and rain amounts, are 3-hourly
  and sparse in 2026.
- **Rounding and reporting.** METAR temperatures are whole degrees, so even a perfect forecast would show a typical
  miss of about 0.25 °C at most hours. CAVOK ("no cloud of operational importance") and NSC are not "clear sky": when both METARs around a SYNOP
  said CAVOK, the SYNOP still reported 3 or more oktas in about 15 % of cases. That is why cloud was scored against
  the SYNOP oktas, not the METAR.
- **Rare events.** About 110–130 rain hours and 33–35 rain days per airport, a dozen fog hours at Dubai and 48 at
  Abu Dhabi. The rain, fog and dust scores could change a lot with one more stormy winter.
- **Not everything was fetched.** To stay polite to Open-Meteo, days 2 to 7 cover only the seven main candidates,
  from 2025 (all models for April–June 2024, for the flood only); Abu Dhabi has the seven main candidates only;
  Al Maktoum and Sharjah have day 0 only, for three models. ICON and the UK model have no day-7 forecast in the
  archive, and ARPEGE none beyond day 3.
- **Not tested:** DWD MOSMIX (no public archive), MET Norway (no archive; its worldwide forecast is ECMWF 9 km with
  a height correction of temperature, so `ecmwf_ifs` here is the closest stand-in, but its correction may change
  the temperature results), Visual Crossing, NCM's official forecast, CAMS dust forecasts, and ensembles. The
  correction methods were backtested on the PC; they were not built into the app or tried on a phone.
- **Open-Meteo load.** The brief asked for a few hundred requests. The archive server answered long requests very
  slowly (a year at a time took from 50 seconds to over 10 minutes and sometimes blocked further requests for 15
  minutes), so the downloads were cut into quarter-years: about 1,120 requests in all, one at a time, with a total
  weighted cost of about 5,550 "calls" by Open-Meteo's own count (its free limit is 10,000 a day). That count
  includes the timed-out first attempts and about a dozen hand-made test requests. Open-Meteo refused requests
  with "Too many concurrent requests" several times during the first attempts, after long requests had been
  abandoned; the downloader then waited, and the quarter-year requests met no refusals.

## Reproduce

See `tools/weather/backtest/README.md`. Raw downloads and derived files go to `tools/weather/backtest/data/`, which
is git-ignored. `data/results.md` holds every table for every airport, lead day and model, including RMSE.
