# Gulf forecast backtest

Scores the free global forecast models that Open-Meteo archives against hourly airport observations at
Dubai International (OMDB), Abu Dhabi International (OMAA), Dubai Al Maktoum (OMDW) and Sharjah (OMSJ),
January 2024 to December 2026. The findings are written up in `docs/research/036_ACCURACY_GULF.md`.

Plain Python 3 with the standard library only (no numpy, no pip). On the owner's PC:

```
cd tools/weather/backtest
set PY=%LOCALAPPDATA%\Programs\Python\py312-embed\python.exe
%PY% fetch_obs.py            # NOAA GHCNh hourly files, one station and one year per request (12 files, ~110 MB)
%PY% decode_obs.py           # -> data/obs_<ICAO>.csv, one clean row per UTC hour
%PY% fetch_forecasts.py      # Open-Meteo archives: many small requests, several hours; reruns fetch only what is missing
%PY% score.py                # -> data/results.json
%PY% report.py               # -> data/results.md (the tables quoted in the research note)
```

From Git Bash use the full path `C:/Users/<you>/AppData/Local/Programs/Python/py312-embed/python.exe`;
`python3` there is the Microsoft Store stub and silently does nothing.

Everything downloaded or derived goes to `data/`, which is git-ignored. Downloads are skipped when the file
already exists, so a rerun only fetches what is missing. To bring the current year up to date, use
`fetch_obs.py --refresh` and `fetch_forecasts.py --refresh` (the second refetches every forecast file).

## Files

| File | What |
|---|---|
| `common.py` | Stations (ICAO, GHCNh id, WMO id, coordinates), period, User-Agent, a polite downloader that backs off on HTTP 429 and server errors and never loops |
| `fetch_obs.py` | GHCNh by-year files from NCEI. NCEI's ISD Access Data Service (`global-hourly`) stops on 24 August 2025 for these stations; GHCNh is its successor and continues to the present |
| `decode_obs.py` | Decodes GHCNh values (dropping suspect or erroneous ones by their quality codes) and the raw METAR and SYNOP text kept in each record: gusts, visibility, cloud layers, CAVOK/NSC, present and recent weather, SYNOP total cloud in oktas, SYNOP rain amounts |
| `fetch_forecasts.py` | Open-Meteo Previous Runs API (lead days 1-7) and Historical Forecast API (day 0) for up to 14 global models, at the airport coordinates; `wanted()` says which station, model and lead day are fetched |
| `score.py` | Every score: errors by lead day, hour of day and season, wind direction, gusts, cloud, rain, fog, dust/haze, a rolling 30-day bias correction that never peeks, blends learned on the first part of a period and tested on the rest, and the 16 April 2024 case. Forecast values outside physical limits are dropped and counted (the CMA archive holds about −50 °C for weeks in April–May 2024) |
| `report.py` | Markdown tables from the scores |

## Politeness

- User-Agent `Minhad/0.36 (minhad.app@gmail.com)` on every request.
- NCEI: one station-year per request, sequential, 2 s apart (12 files).
- Open-Meteo: one stream of requests, one at a time, 1 s apart. Each request asks for one station, one model, one
  lead day and one quarter year. That is many more requests than planned (the brief hoped for a few hundred long
  ones), but long requests turned out to be the heavy ones for the archive server: a quarter not yet in its cache
  took about 15 s; half a year more than 3 minutes; a year from 50 s to more than 10 minutes; three years up to 15
  minutes; two lead days in one request stalled. Open-Meteo's own accounting (the `X-RateLimit-Cost` header,
  logged per request in `data/fetch.log`) weighs a request by variables x days, so the total weighted cost is the
  same whichever way the period is cut; quarters keep each request short.
- To keep the volume and the time down (each request took 2-60 s), not everything is fetched (`wanted()` in
  `fetch_forecasts.py`): all 14 models at Dubai for day 1; the main candidates (ECMWF IFS 9 km and 0.25°, AIFS,
  GFS, ICON, UK Met Office, best_match) at Dubai and Abu Dhabi for day 0 and days 1-7, with days 2-7 from January
  2025 only and without gusts and weather code (plus every model for April-June 2024 at Dubai, for the flood case);
  ECMWF IFS 9 km, ICON and the UK model at day 0 for Al Maktoum and Sharjah.
- The full run of December 2026 made about 1,110 requests to Open-Meteo (weighted cost about 5,550 by its own
  count, against a free limit of 10,000 a day) and took about two hours once requests were cut into quarters.
- On HTTP 429 the downloader waits 60 s, doubling up to 10 minutes per wait and 40 minutes in all; it stops at once
  on a "Daily ... limit" message. On a timeout or server error it tries once more after a pause, then leaves a
  `.error` file so a rerun skips it (delete the `.error` files to retry).
- Do not kill the downloader in the middle of a request. After abandoned long requests, new requests from the
  same address were refused with "Too many concurrent requests" for 10 to 20 minutes, as if the server were still
  working on them (an inference: Open-Meteo does not document this).
