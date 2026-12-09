"""Download Open-Meteo's archived forecasts for the airport points.

- Previous Runs API: what each model predicted N days (N = 1..7) before each hour (`<var>_previous_dayN`).
- Historical Forecast API (day 0: the first hours of each run stitched together), with extra variables
  (visibility, cloud layers) that the Previous Runs API lacks.

One request per station, model, lead day and quarter year. Longer requests behave badly on the archive server:
a quarter not yet in its cache took about 15 s, but half a year took more than 3 minutes, a year from 50 s to more
than 10 minutes, three years up to 15 minutes, and two lead days in one request stalled past 2 minutes. Quarters
are the lightest load for the server even though they mean more requests. Years in which a model has no archive
at all are skipped.

What is fetched (see wanted()): every model at Dubai (OMDB) for day 1; the main candidates (LONG_LEAD_MODELS) at
Dubai and Abu Dhabi (OMAA) for day 0 and days 1-7 (days 2-7 from January 2025 only, plus April-June 2024 at
Dubai, for every model, for the 16 April 2024 case); ECMWF IFS 9 km, ICON and the UK model at day 0 for Al Maktoum (OMDW) and
Sharjah (OMSJ).
Files land in data/fc/<api>_<ICAO>_<model>_d<lead>_<year>q<quarter>.json (whole-year or whole-period files
from earlier runs are also accepted). Existing files are kept, so a rerun only fetches what is missing
(--refresh refetches everything). Arguments narrow the run: pr|hf, station ids, model ids, lead days as d1 d2 ...
"""
import os
import sys
import time
import urllib.parse

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import DATA, END, LAST_HEADERS, START, STATIONS, http_get

# Global models. In the Gulf the "_seamless" ids resolve to these same global models (no regional model covers
# the Middle East); the plain global ids were used because some "_seamless" archive requests stalled.
FETCH_MODELS = [
    "ecmwf_ifs",
    "ecmwf_ifs025",
    "ecmwf_aifs025_single",
    "gfs_global",
    "ncep_aigfs025",
    "icon_global",
    "ukmo_global_deterministic_10km",
    "meteofrance_arpege_world",
    "jma_gsm",
    "gem_global",
    "cma_grapes_global",
    "bom_access_global",
    "kma_gdps",
    "best_match",  # last: its archive requests are the slowest to serve
]

PR_VARS = ["temperature_2m", "dew_point_2m", "wind_speed_10m", "wind_direction_10m", "wind_gusts_10m",
           "cloud_cover", "precipitation", "weather_code"]
HF_VARS = PR_VARS + ["cloud_cover_low", "cloud_cover_mid", "cloud_cover_high", "visibility"]
LEADS_FULL = range(1, 8)
LEADS_SHORT = range(1, 1)  # Al Maktoum and Sharjah: day 0 only
FULL_STATIONS = ("OMDB", "OMAA")
# The archive is slow to serve (each model-year of one lead day reads about 1,500 model runs), so lead days 2-7
# are fetched only for the main candidates, and without gusts and weather code.
LONG_LEAD_MODELS = ("ecmwf_ifs", "ecmwf_ifs025", "ecmwf_aifs025_single", "gfs_global", "icon_global",
                    "ukmo_global_deterministic_10km", "best_match")
LONG_LEAD_VARS = ("temperature_2m", "dew_point_2m", "wind_speed_10m", "wind_direction_10m", "cloud_cover",
                  "precipitation")
# best_match's gusts and weather code are assembled from several models and are very slow to serve
# (about 25 s per month); they are left out for best_match.
SLOW_FOR_BEST_MATCH = ("wind_gusts_10m", "weather_code")

APIS = {
    "pr": "https://previous-runs-api.open-meteo.com/v1/forecast",
    "hf": "https://historical-forecast-api.open-meteo.com/v1/forecast",
}


# (model, api or None for both, year) with no archive at all, from Open-Meteo's documentation and a first pass.
NO_DATA = {
    ("ecmwf_ifs", "pr", 2024),               # its Previous Runs archive starts in 2025
    ("ecmwf_aifs025_single", None, 2024),    # archived from February 2025
    ("ncep_aigfs025", None, 2024),           # archived from January 2026
    ("ncep_aigfs025", None, 2025),
    ("bom_access_global", None, 2026),       # discontinued 26 June 2025
    ("kma_gdps", "pr", 2024),                # Previous Runs archive from February 2025 (found empty for 2024)
}


LONG_LEAD_FROM = 2025  # lead days 2-7 from January 2025 only (they are compared over 2025-2026)


def wanted(api, icao, model, lead):
    """What is fetched. The archive server is slow (15-60 s per quarter-year request), so the full set of 14
    models is fetched only for Dubai at day 1; elsewhere only the main candidates."""
    if icao == "OMDB" and api == "pr" and lead >= 1:
        return True  # days 2-7 of the other models: April-June 2024 only, for the flood case (see main)
    if icao in FULL_STATIONS:
        return model in LONG_LEAD_MODELS
    # Al Maktoum and Sharjah: day 0 of the 9 km ECMWF model, of ICON (what best_match serves in the UAE) and of the
    # UK model (whose archive keeps visibility, for fog: Al Maktoum has the most fog of the four airports)
    return model in ("ecmwf_ifs", "icon_global", "ukmo_global_deterministic_10km")


def url_for(api, icao, model, lead, d0, d1):
    _, _, _, lat, lon = STATIONS[icao]
    vs = [v for v in (PR_VARS if api == "pr" else HF_VARS)
          if not (model == "best_match" and v in SLOW_FOR_BEST_MATCH)
          and not (lead >= 2 and v not in LONG_LEAD_VARS)]
    if api == "pr":
        hourly = ",".join("%s_previous_day%d" % (v, lead) for v in vs)
    else:
        hourly = ",".join(vs)
    q = {
        "latitude": "%.4f" % lat, "longitude": "%.4f" % lon,
        "hourly": hourly, "models": model,
        "start_date": d0, "end_date": d1,
        "timezone": "GMT", "wind_speed_unit": "ms",
    }
    return APIS[api] + "?" + urllib.parse.urlencode(q, safe=",")


def main():
    args = sys.argv[1:]
    refresh = "--refresh" in args
    want_leads = [int(a[1:]) for a in args if len(a) == 2 and a[0] == "d" and a[1].isdigit()]  # e.g. d1 d3
    apis = [a for a in ("pr", "hf") if a in args] or ["pr", "hf"]
    stations = [a for a in args if a in STATIONS] or list(STATIONS)
    models = [a for a in args if a in FETCH_MODELS] or FETCH_MODELS
    out = os.path.join(DATA, "fc")
    os.makedirs(out, exist_ok=True)
    n = 0
    for api in apis:
        for icao in stations:
            leads = [0] if api == "hf" else list(LEADS_FULL if icao in FULL_STATIONS else LEADS_SHORT)
            if want_leads:
                leads = [l for l in leads if l in want_leads]
            for lead in leads:
                for model in models:
                    if not wanted(api, icao, model, lead):
                        continue
                    whole = os.path.join(out, "%s_%s_%s_d%d.json" % (api, icao, model, lead))
                    if os.path.exists(whole) and not refresh:
                        continue
                    for year in range(int(START[:4]), int(END[:4]) + 1):
                        if (model, api, year) in NO_DATA or (model, None, year) in NO_DATA:
                            continue
                        case_only = lead >= 2 and year < LONG_LEAD_FROM
                        if case_only and icao != "OMDB":
                            continue
                        if lead >= 2 and model not in LONG_LEAD_MODELS and not case_only:
                            continue
                        dest = os.path.join(out, "%s_%s_%s_d%d_%d.json" % (api, icao, model, lead, year))
                        if os.path.exists(dest) and not refresh:
                            continue
                        for q, (m0, m1) in enumerate((("01-01", "03-31"), ("04-01", "06-30"),
                                                       ("07-01", "09-30"), ("10-01", "12-31"))):
                            q0 = max(START, "%d-%s" % (year, m0))
                            q1 = min(END, "%d-%s" % (year, m1))
                            if q0 > q1:
                                continue
                            if case_only and not (year == 2024 and q == 1):
                                continue  # only April-June 2024, for the 16 April 2024 case study
                            qdest = dest.replace(".json", "q%d.json" % (q + 1))
                            if not refresh and (os.path.exists(qdest) or os.path.exists(qdest + ".error")):
                                continue
                            t = time.time()
                            ok = http_get(url_for(api, icao, model, lead, q0, q1), qdest, tries=2, timeout=300,
                                          wait=60)
                            n += 1
                            print("%s %s %s d%d %dq%d: %s %.1f s, cost %s" % (
                                api, icao, model, lead, year, q + 1, "ok" if ok else "FAILED", time.time() - t,
                                LAST_HEADERS.get("x-ratelimit-cost", "?") if ok else "-"), flush=True)
                            time.sleep(1.0)
    print("requests made:", n)


if __name__ == "__main__":
    main()
