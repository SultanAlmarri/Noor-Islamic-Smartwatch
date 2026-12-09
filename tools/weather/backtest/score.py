"""Score the archived forecasts against the decoded airport observations.

Reads data/obs_<ICAO>.csv (decode_obs.py) and data/fc/*.json (fetch_forecasts.py).
Writes data/results.json (every number) and data/results.md (the tables used in docs/research/036_ACCURACY_GULF.md).

Conventions
- Lead day 0 = Historical Forecast API (the first hours of each run), lead day N = Previous Runs API
  `_previous_dayN` (the value the model predicted about N x 24 h before the valid hour).
- Local time = UTC+4. Seasons: summer = June-September, winter = December-February.
- Wind in m/s. Wind direction scored only when the observed wind is >= 2 m/s.
- Cloud: SYNOP total cover N (oktas, 0-8; 9 = sky obscured is skipped) at the synoptic hours, as % = N/8*100.
  Categories: clear 0-2 oktas / model < 31.25 %, partly 3-5 oktas, overcast 6-8 oktas / model >= 68.75 %.
- Rain in the hour: model precipitation >= 0.1 mm against reported precipitation in the hour.
  Rain in the day (local day): model daily sum >= 0.5 mm against any reported precipitation that day
  (days with at least 20 reported hours only).
- Fog: observed visibility < 1 km without precipitation or dust. Model: visibility < 1000 m (day 0 only;
  the Previous Runs API does not keep visibility) or weather code 45/48.
"""
import array
import csv
import datetime as dt
import glob
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import DATA, END, START, STATIONS

NAN = float("nan")
T0 = dt.datetime.strptime(START, "%Y-%m-%d")
T1 = dt.datetime.strptime(END, "%Y-%m-%d") + dt.timedelta(hours=23)
NH = int((T1 - T0).total_seconds() // 3600) + 1
LEADS = list(range(0, 8))
LOCAL = 4
SPLIT = dt.datetime(2025, 7, 1)  # first half: training (bias, model choice); second half: test
ISPLIT = int((SPLIT - T0).total_seconds() // 3600)
NH_OBS = int((dt.datetime(2026, 12, 6) - T0).total_seconds() // 3600)  # the observations end on 5 December 2026
# Two comparison windows. "long": the models archived since early 2024 (leads 0-1 only; days 2-7 were fetched from
# 2025). "recent": from 1 October 2025, when the 9 km ECMWF archive starts; all lead days.
WINDOWS = {"long": (0, ISPLIT), "recent": (int((dt.datetime(2025, 10, 1) - T0).total_seconds() // 3600), None)}


def window_members(fcs, models, var, lead, w0, need=0.8):
    """Models with forecasts for at least `need` of the hours from w0 to the end of the observations."""
    out = []
    for m in models:
        f = series(fcs[m], var, lead)
        if f is None:
            continue
        n = sum(1 for i in range(w0, NH_OBS) if f[i] == f[i])
        if n > need * (NH_OBS - w0):
            out.append(m)
    return out

PR_VARS = ["temperature_2m", "dew_point_2m", "wind_speed_10m", "wind_direction_10m", "wind_gusts_10m",
           "cloud_cover", "precipitation", "weather_code"]
HF_EXTRA = ["cloud_cover_low", "cloud_cover_mid", "cloud_cover_high", "visibility"]

MODELS = [
    "best_match", "ecmwf_ifs", "ecmwf_ifs025", "ecmwf_aifs025_single", "gfs_global", "ncep_aigfs025",
    "icon_global", "ukmo_global_deterministic_10km", "meteofrance_arpege_world", "jma_gsm", "gem_global",
    "cma_grapes_global", "bom_access_global", "kma_gdps",
]
LABEL = {
    "best_match": "Open-Meteo best_match",
    "ecmwf_ifs": "ECMWF IFS HRES 9 km",
    "ecmwf_ifs025": "ECMWF IFS 0.25°",
    "ecmwf_aifs025_single": "ECMWF AIFS 0.25° (AI)",
    "gfs_global": "NOAA GFS",
    "ncep_aigfs025": "NOAA AIGFS (AI)",
    "icon_global": "DWD ICON",
    "ukmo_global_deterministic_10km": "UK Met Office global",
    "meteofrance_arpege_world": "Météo-France ARPEGE",
    "jma_gsm": "JMA GSM",
    "gem_global": "Canada GEM",
    "cma_grapes_global": "CMA GRAPES",
    "bom_access_global": "BOM ACCESS-G",
    "kma_gdps": "KMA GDPS",
}


def nan_array():
    return array.array("d", [NAN]) * NH


def idx(tstr):
    t = dt.datetime.strptime(tstr, "%Y-%m-%dT%H:%M")
    return int((t - T0).total_seconds() // 3600)


def when(i):
    return T0 + dt.timedelta(hours=i)


def isnan(x):
    return x != x


# ---------------------------------------------------------------- loading

def load_obs(icao):
    cols = ["T", "Td", "ws", "wd", "gust", "vis_km", "synop_N", "rain", "ts", "fog", "dust", "haze", "mist",
            "p_amount", "p_hours"]
    o = {c: nan_array() for c in cols}
    o["metar_kind"] = [""] * NH
    path = os.path.join(DATA, "obs_%s.csv" % icao)
    with open(path, encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            i = idx(r["time"])
            if i < 0 or i >= NH:
                continue
            for c in cols:
                if r[c] != "":
                    o[c][i] = float(r[c])
            o["metar_kind"][i] = r["metar_kind"]
            o["have"] = o.get("have", 0) + 1
    return o


# Gross-error limits for forecast values (the CMA archive holds about -50 °C for weeks in April-May 2024).
LIMITS = {"temperature_2m": (-20.0, 60.0), "dew_point_2m": (-40.0, 40.0), "wind_speed_10m": (0.0, 60.0),
          "wind_gusts_10m": (0.0, 80.0), "cloud_cover": (0.0, 100.0), "precipitation": (0.0, 300.0)}


def sanitize(fc):
    removed = {}
    for var, (lo, hi) in LIMITS.items():
        for lead, a in fc.get(var, {}).items():
            for i in range(NH):
                v = a[i]
                if v == v and (v < lo or v > hi):
                    a[i] = NAN
                    removed[var] = removed.get(var, 0) + 1
    fc["_removed"] = removed
    return fc


def load_model(icao, model):
    """fc[var][lead] -> array over the hourly index (NaN where missing)."""
    fc = {}
    for path in sorted(glob.glob(os.path.join(DATA, "fc", "pr_%s_%s_*.json" % (icao, model)))):
        with open(path, encoding="utf-8") as f:
            d = json.load(f)
        if "hourly" not in d:
            continue
        times = [idx(t) for t in d["hourly"]["time"]]
        for key, vals in d["hourly"].items():
            if key == "time" or "_previous_day" not in key:
                continue
            var, lead = key.rsplit("_previous_day", 1)
            a = fc.setdefault(var, {}).setdefault(int(lead), nan_array())
            for i, v in zip(times, vals):
                if v is not None and 0 <= i < NH:
                    a[i] = v
        fc["_grid"] = (d.get("latitude"), d.get("longitude"), d.get("elevation"))
    for path in sorted(glob.glob(os.path.join(DATA, "fc", "hf_%s_%s_*.json" % (icao, model)))):
        with open(path, encoding="utf-8") as f:
            d = json.load(f)
        if "hourly" not in d:
            continue
        times = [idx(t) for t in d["hourly"]["time"]]
        for var, vals in d["hourly"].items():
            if var == "time":
                continue
            a = fc.setdefault(var, {}).setdefault(0, nan_array())
            for i, v in zip(times, vals):
                if v is not None and 0 <= i < NH:
                    a[i] = v
        fc.setdefault("_grid_hf", (d.get("latitude"), d.get("longitude"), d.get("elevation")))
    return sanitize(fc) if fc else fc


def series(fc, var, lead):
    return fc.get(var, {}).get(lead)


# ---------------------------------------------------------------- metrics

def cont(obs, f, sel=None):
    n = 0
    s = sa = s2 = 0.0
    rng = sel if sel is not None else range(NH)
    for i in rng:
        o = obs[i]
        p = f[i]
        if o != o or p != p:
            continue
        e = p - o
        n += 1
        s += e
        sa += abs(e)
        s2 += e * e
    if n == 0:
        return None
    return {"n": n, "mae": sa / n, "bias": s / n, "rmse": math.sqrt(s2 / n)}


def angdiff(a, b):
    d = abs(a - b) % 360.0
    return 360.0 - d if d > 180.0 else d


def dir_err(o, f, sel=None):
    n = 0
    s = 0.0
    rng = sel if sel is not None else range(NH)
    for i in rng:
        if isnan(o["wd"][i]) or isnan(o["ws"][i]) or o["ws"][i] < 2.0 or isnan(f[i]):
            continue
        n += 1
        s += angdiff(o["wd"][i], f[i])
    return {"n": n, "mae": s / n} if n else None


def contingency(pairs):
    """pairs: iterable of (obs_bool, fc_bool). Returns POD, FAR, CSI, frequency bias, counts."""
    a = b = c = d = 0
    for ob, fb in pairs:
        if ob and fb:
            a += 1
        elif fb:
            b += 1
        elif ob:
            c += 1
        else:
            d += 1
    r = {"hits": a, "false": b, "miss": c, "neg": d}
    r["pod"] = a / (a + c) if a + c else None
    r["far"] = b / (a + b) if a + b else None
    r["csi"] = a / (a + b + c) if a + b + c else None
    r["fbias"] = (a + b) / (a + c) if a + c else None
    return r


def _season(m):
    if m in (6, 7, 8, 9):
        return "summer"
    if m in (12, 1, 2):
        return "winter"
    return "transition"


# Calendar lookups, computed once.
_LH = [(when(i).hour + LOCAL) % 24 for i in range(NH)]
# the hour ending at H (UTC) belongs to the local day of H+4h-1min
_LDAY = [(when(i) + dt.timedelta(hours=LOCAL, minutes=-1)).date() for i in range(NH)]
_MON = [when(i).month for i in range(NH)]
_SEA = [_season(m) for m in _MON]


def local_hour(i):
    return _LH[i]


def local_day(i):
    return _LDAY[i]


def month(i):
    return _MON[i]


def season(i):
    return _SEA[i]


def coverage(f):
    """First and last date with data and count."""
    first = last = None
    n = 0
    for i in range(NH):
        if f[i] == f[i]:
            n += 1
            if first is None:
                first = i
            last = i
    if not n:
        return None
    return {"n": n, "first": when(first).strftime("%Y-%m-%d"), "last": when(last).strftime("%Y-%m-%d")}


# ---------------------------------------------------------------- per station

def score_station(icao):
    obs = load_obs(icao)
    fcs = {}
    for m in MODELS:
        fc = load_model(icao, m)
        if fc:
            fcs[m] = fc
    res = {"station": icao, "obs_hours": obs.get("have", 0), "models": {}, "grid": {}}
    models = [m for m in MODELS if m in fcs]

    # Coverage
    for m in models:
        res["grid"][m] = fcs[m].get("_grid") or fcs[m].get("_grid_hf")
        cov = {}
        for lead in LEADS:
            f = series(fcs[m], "temperature_2m", lead)
            cov[lead] = coverage(f) if f is not None else None
        res["models"][m] = {"coverage": cov, "removed": fcs[m].get("_removed", {})}

    # best_match: which model does it copy? fraction of hours with identical day-1 temperature
    bm = {}
    if "best_match" in fcs:
        for lead in (0, 1):
            fb = series(fcs["best_match"], "temperature_2m", lead)
            if fb is None:
                continue
            for m in models:
                if m == "best_match":
                    continue
                fm = series(fcs[m], "temperature_2m", lead)
                if fm is None:
                    continue
                n = same = 0
                for i in range(NH):
                    if fb[i] == fb[i] and fm[i] == fm[i]:
                        n += 1
                        same += abs(fb[i] - fm[i]) < 0.05
                if n:
                    bm.setdefault(lead, {})[m] = {"n": n, "same": same / n}
    res["best_match_identity"] = bm

    # Continuous scores, each model on its own hours
    contv = {"temperature_2m": "T", "dew_point_2m": "Td", "wind_speed_10m": "ws"}
    sc = {}
    for var, ov in contv.items():
        for m in models:
            for lead in LEADS:
                f = series(fcs[m], var, lead)
                if f is None:
                    continue
                r = cont(obs[ov], f)
                if r:
                    sc.setdefault(var, {}).setdefault(m, {})[lead] = r
    res["cont"] = sc

    # Matched comparisons: every model against every other on shared hours is too much; use the
    # common sample of all models that have the lead, and a pairwise table against ECMWF IFS 0.25.
    res["common"] = {}
    for var, ov in contv.items():
        for lead in LEADS:
            out = {}
            for setname, (w0, _) in WINDOWS.items():
                members = window_members(fcs, models, var, lead, w0 + 24 * 45 if w0 == 0 else w0)
                if len(members) < 2:
                    continue
                fs = {m: series(fcs[m], var, lead) for m in members}
                rc = {m: rolling_correct(obs[ov], fs[m], lead) for m in members}
                sel = [i for i in range(w0, NH) if obs[ov][i] == obs[ov][i]
                       and all(fs[m][i] == fs[m][i] and rc[m][i] == rc[m][i] for m in members)]
                if len(sel) < 500:
                    continue
                blend_members = [m for m in members if m != "best_match"]
                mean_raw = nan_array()
                mean_rc = nan_array()
                for i in sel:
                    mean_raw[i] = sum(fs[m][i] for m in blend_members) / len(blend_members)
                    mean_rc[i] = sum(rc[m][i] for m in blend_members) / len(blend_members)
                out[setname] = {"members": members, "n": len(sel),
                                "first": when(sel[0]).strftime("%Y-%m-%d"),
                                "last": when(sel[-1]).strftime("%Y-%m-%d"),
                                "scores": {m: cont(obs[ov], fs[m], sel) for m in members},
                                "scores_rc": {m: cont(obs[ov], rc[m], sel) for m in members},
                                "mean_raw": cont(obs[ov], mean_raw, sel),
                                "mean_rc": cont(obs[ov], mean_rc, sel)}
            res["common"].setdefault(var, {})[lead] = out

    # Pairwise against a reference (matched hours)
    res["pair"] = {}
    for var, ov in contv.items():
        for ref in ("ecmwf_ifs025", "gfs_global"):
            if ref not in fcs:
                continue
            for m in models:
                for lead in LEADS:
                    fm = series(fcs[m], var, lead)
                    fr = series(fcs[ref], var, lead)
                    if fm is None or fr is None:
                        continue
                    sel = [i for i in range(NH) if obs[ov][i] == obs[ov][i] and fm[i] == fm[i] and fr[i] == fr[i]]
                    if len(sel) < 500:
                        continue
                    a = cont(obs[ov], fm, sel)
                    b = cont(obs[ov], fr, sel)
                    res["pair"].setdefault(var, {}).setdefault(ref, {}).setdefault(m, {})[lead] = {
                        "n": len(sel), "mae": a["mae"], "ref_mae": b["mae"],
                        "first": when(sel[0]).strftime("%Y-%m-%d"), "last": when(sel[-1]).strftime("%Y-%m-%d")}

    # Temperature by local hour (3-hour blocks) and by season, on each model's own hours
    res["t_hour"] = {}
    res["t_season"] = {}
    for m in models:
        for lead in (0, 1, 3, 5, 7):
            f = series(fcs[m], "temperature_2m", lead)
            if f is None:
                continue
            for blk in range(8):
                sel = [i for i in range(NH) if local_hour(i) // 3 == blk]
                r = cont(obs["T"], f, sel)
                if r:
                    res["t_hour"].setdefault(m, {}).setdefault(lead, {})[blk] = r
            for sname in ("summer", "winter"):
                sel = [i for i in range(NH) if season(i) == sname]
                r = cont(obs["T"], f, sel)
                if r:
                    res["t_season"].setdefault(m, {}).setdefault(lead, {})[sname] = r

    # Wind direction
    res["wdir"] = {}
    for m in models:
        for lead in LEADS:
            f = series(fcs[m], "wind_direction_10m", lead)
            if f is None:
                continue
            r = dir_err(obs, f)
            if r:
                res["wdir"].setdefault(m, {})[lead] = r

    # Gusts: only where the METAR reported a gust (G group); small sample, conditional on gusty hours
    res["gust"] = {}
    for m in models:
        for lead in LEADS:
            f = series(fcs[m], "wind_gusts_10m", lead)
            if f is None:
                continue
            r = cont(obs["gust"], f)
            if r and r["n"] >= 10:
                res["gust"].setdefault(m, {})[lead] = r

    # Cloud cover against SYNOP N
    res["cloud"] = {}
    ocl = nan_array()
    ocat = [None] * NH
    for i in range(NH):
        n = obs["synop_N"][i]
        if n == n and 0 <= n <= 8:
            ocl[i] = n / 8.0 * 100.0
            ocat[i] = 0 if n <= 2 else (2 if n >= 6 else 1)

    def fcat(p):
        return 0 if p < 31.25 else (2 if p >= 68.75 else 1)

    for m in models:
        for lead in LEADS:
            f = series(fcs[m], "cloud_cover", lead)
            if f is None:
                continue
            r = cont(ocl, f)
            if not r:
                continue
            hit = n = 0
            confusion = [[0, 0, 0], [0, 0, 0], [0, 0, 0]]
            for i in range(NH):
                if ocat[i] is None or f[i] != f[i]:
                    continue
                n += 1
                c = fcat(f[i])
                confusion[ocat[i]][c] += 1
                hit += c == ocat[i]
            r["cat_hit"] = hit / n if n else None
            r["confusion"] = confusion
            res["cloud"].setdefault(m, {})[lead] = r
    # what SYNOP N said when the METARs either side said CAVOK / NSC
    cav = {}
    for i in range(1, NH - 1):
        n = obs["synop_N"][i]
        if n != n:
            continue
        k1, k2 = obs["metar_kind"][i - 1], obs["metar_kind"][i + 1]
        if k1 == k2 and k1 in ("CAVOK", "NSC"):
            cav.setdefault(k1, {}).setdefault(str(int(n)), 0)
            cav[k1][str(int(n))] += 1
    res["cavok_vs_synop"] = cav
    # observed climatology of categories
    clim = [0, 0, 0]
    for c in ocat:
        if c is not None:
            clim[c] += 1
    res["cloud_clim"] = clim

    # Precipitation occurrence: hourly and daily
    res["rain_hour"] = {}
    res["rain_day"] = {}
    days = {}
    for i in range(NH):
        if obs["rain"][i] == obs["rain"][i]:
            days.setdefault(local_day(i), []).append(i)
    good_days = {d: ii for d, ii in days.items() if len(ii) >= 20}
    res["obs_rain_hours"] = sum(1 for i in range(NH) if obs["rain"][i] == 1.0)
    res["obs_rain_days"] = sum(1 for d, ii in good_days.items() if any(obs["rain"][i] == 1.0 for i in ii))
    res["obs_days"] = len(good_days)
    for m in models:
        for lead in LEADS:
            f = series(fcs[m], "precipitation", lead)
            if f is None:
                continue
            pairs = [(obs["rain"][i] == 1.0, f[i] >= 0.1) for i in range(NH)
                     if obs["rain"][i] == obs["rain"][i] and f[i] == f[i]]
            if len(pairs) > 1000:
                res["rain_hour"].setdefault(m, {})[lead] = contingency(pairs)
            dp = []
            for d, ii in good_days.items():
                # need the model for all 24 hours ending in that local day
                first = ii[0]
                hours = [j for j in range(first - 30, first + 30)
                         if 0 <= j < NH and local_day(j) == d]
                if len(hours) < 24 or any(f[j] != f[j] for j in hours):
                    continue
                tot = sum(f[j] for j in hours)
                dp.append((any(obs["rain"][j] == 1.0 for j in ii), tot >= 0.5))
            if len(dp) > 50:
                res["rain_day"].setdefault(m, {})[lead] = contingency(dp)

    # Fog and dust / haze
    res["fog_hour"] = {}
    res["fog_night"] = {}
    res["dust"] = {}
    res["obs_fog_hours"] = sum(1 for i in range(NH) if obs["fog"][i] == 1.0)
    nights = {}
    for i in range(NH):
        if obs["fog"][i] != obs["fog"][i]:
            continue
        lh = local_hour(i)
        if lh >= 20 or lh <= 10:
            # a night runs 20:00-10:00 local; label it by the morning's date
            key = (when(i) + dt.timedelta(hours=LOCAL + 4)).date()
            nights.setdefault(key, []).append(i)
    nights = {k: v for k, v in nights.items() if len(v) >= 10}
    res["obs_fog_nights"] = sum(1 for k, v in nights.items() if any(obs["fog"][i] == 1.0 for i in v))
    res["obs_nights"] = len(nights)
    for m in models:
        for lead in LEADS:
            wc = series(fcs[m], "weather_code", lead)
            vis = series(fcs[m], "visibility", lead)
            if wc is None and vis is None:
                continue

            def fog_fc(i):
                v = False
                known = False
                if wc is not None and wc[i] == wc[i]:
                    known = True
                    v = v or wc[i] in (45.0, 48.0)
                if vis is not None and vis[i] == vis[i]:
                    known = True
                    v = v or vis[i] < 1000.0
                return v if known else None

            pairs = []
            for i in range(NH):
                if obs["fog"][i] != obs["fog"][i]:
                    continue
                fb = fog_fc(i)
                if fb is None:
                    continue
                pairs.append((obs["fog"][i] == 1.0, fb))
            if len(pairs) > 1000:
                r = contingency(pairs)
                r["source"] = "+".join(x for x, s in (("weather_code", wc), ("visibility", vis)) if s is not None)
                res["fog_hour"].setdefault(m, {})[lead] = r
            np_ = []
            for k, ii in nights.items():
                fbs = [fog_fc(i) for i in ii]
                if any(x is None for x in fbs):
                    continue
                np_.append((any(obs["fog"][i] == 1.0 for i in ii), any(fbs)))
            if len(np_) > 100:
                res["fog_night"].setdefault(m, {})[lead] = contingency(np_)
            # dust/haze: does the model's visibility drop below 5 km when dust or haze is reported?
            if vis is not None:
                dp = []
                for i in range(NH):
                    if obs["dust"][i] != obs["dust"][i] or vis[i] != vis[i]:
                        continue
                    if obs["rain"][i] == 1.0 or obs["fog"][i] == 1.0:
                        continue
                    ov_ = obs["vis_km"][i]
                    if ov_ != ov_:
                        continue
                    ev = obs["dust"][i] == 1.0 or obs["haze"][i] == 1.0
                    if ev != (ov_ < 5.0):
                        continue  # dust or haze reported with good visibility, or poor visibility without it
                    dp.append((ev, vis[i] < 5000.0))
                if len(dp) > 1000:
                    res["dust"].setdefault(m, {})[lead] = contingency(dp)
    res["obs_dust_hours"] = sum(1 for i in range(NH) if obs["dust"][i] == 1.0)
    res["obs_haze_hours"] = sum(1 for i in range(NH) if obs["haze"][i] == 1.0)
    res["obs_dust_low_vis"] = sum(1 for i in range(NH) if (obs["dust"][i] == 1.0 or obs["haze"][i] == 1.0)
                                  and obs["vis_km"][i] == obs["vis_km"][i] and obs["vis_km"][i] < 5.0)

    # Blends, trained on the first half, tested on the second half
    res["blend"] = blends(obs, fcs, models)

    # Case study: 16 April 2024 at this station (daily totals of each model per lead)
    res["case"] = case_study(obs, fcs, models)
    return res


def rolling_correct(o, f, lead, window=30, min_n=10):
    """Forecast minus its own recent bias at the same hour of day: the mean error over the `window` previous days,
    using only valid times older than the forecast's issue time (valid time - (lead + 1) days), so there is no
    peeking. This is what a simple server (or a phone keeping its own history) could do in real time."""
    out = nan_array()
    s = [0.0] * 24
    n = [0] * 24
    k0 = 24 * (lead + 1)
    k1 = 24 * (lead + 1 + window)
    for i in range(NH):
        h = i % 24
        j = i - k0  # newest error allowed into the window
        if j >= 0 and o[j] == o[j] and f[j] == f[j]:
            s[h] += f[j] - o[j]
            n[h] += 1
        j = i - k1  # error leaving the window
        if j >= 0 and o[j] == o[j] and f[j] == f[j]:
            s[h] -= f[j] - o[j]
            n[h] -= 1
        if f[i] == f[i] and n[h] >= min_n:
            out[i] = f[i] - s[h] / n[h]
    return out


def blends(obs, fcs, models):
    """Blends, learned on the first part of a window and scored on the rest (no peeking).
    Window "long": members archived since early 2024, split at 1 July 2025 (leads 0-1).
    Window "recent": members archived since 1 October 2025, split at the middle of the shared hours (all leads)."""
    contv = {"temperature_2m": "T", "dew_point_2m": "Td", "wind_speed_10m": "ws"}
    out = {}
    members_all = [m for m in models if m != "best_match"]
    for var, ov in contv.items():
        o = obs[ov]
        for lead in LEADS:
            for wname, (w0, wsplit) in WINDOWS.items():
                mem = window_members(fcs, members_all, var, lead, w0 + 24 * 45 if w0 == 0 else w0)
                if len(mem) < 3:
                    continue
                avail = {m: series(fcs[m], var, lead) for m in mem}
                hours = [i for i in range(w0, NH) if o[i] == o[i] and all(avail[m][i] == avail[m][i] for m in mem)]
                if len(hours) < 2000:
                    continue
                split = wsplit if wsplit is not None else hours[len(hours) // 2]
                train = [i for i in hours if i < split]
                test = [i for i in hours if i >= split]
                if len(train) < 1000 or len(test) < 1000:
                    continue
                tr = {m: cont(o, avail[m], train) for m in mem}
                ranked = sorted(mem, key=lambda m: tr[m]["mae"])
                best, top3 = ranked[0], ranked[:3]
                te = {m: cont(o, avail[m], test) for m in mem}
                mean_all = nan_array()
                mean3 = nan_array()
                for i in hours:
                    mean_all[i] = sum(avail[m][i] for m in mem) / len(mem)
                    mean3[i] = sum(avail[m][i] for m in top3) / 3.0

                def static_correct(f):
                    """Bias by local hour and season (DJF, MAM, JJA, SON) learned on the training part; where a
                    season has too few training hours, by local hour alone."""
                    acc, acch = {}, {}
                    for i in train:
                        e = f[i] - o[i]
                        k = (local_hour(i), (month(i) % 12) // 3)
                        s_, n_ = acc.get(k, (0.0, 0))
                        acc[k] = (s_ + e, n_ + 1)
                        s_, n_ = acch.get(k[0], (0.0, 0))
                        acch[k[0]] = (s_ + e, n_ + 1)
                    c = nan_array()
                    for i in test:
                        k = (local_hour(i), (month(i) % 12) // 3)
                        s_, n_ = acc.get(k, (0.0, 0))
                        if n_ < 20:
                            s_, n_ = acch.get(k[0], (0.0, 0))
                        c[i] = f[i] - (s_ / n_ if n_ >= 20 else 0.0)
                    return c

                out.setdefault(var, {}).setdefault(lead, {})[wname] = {
                    "members": mem, "best_train": best, "top3_train": top3,
                    "n_train": len(train), "n_test": len(test),
                    "train_period": [when(train[0]).strftime("%Y-%m-%d"), when(train[-1]).strftime("%Y-%m-%d")],
                    "test_period": [when(test[0]).strftime("%Y-%m-%d"), when(test[-1]).strftime("%Y-%m-%d")],
                    "single_test": te,
                    "mean_all": cont(o, mean_all, test),
                    "mean_top3": cont(o, mean3, test),
                    "best_corrected": cont(o, static_correct(avail[best]), test),
                    "top3_corrected": cont(o, static_correct(mean3), test),
                    "best_rolling": cont(o, rolling_correct(o, avail[best], lead), test),
                    "top3_rolling": cont(o, rolling_correct(o, mean3, lead), test),
                }
    return out


def case_study(obs, fcs, models):
    """Rain at the station on 16 April 2024 (local day; 15 Apr 20:00 UTC to 16 Apr 20:00 UTC) per model and lead,
    plus the two days around it."""
    out = {"obs": {}, "fc": {}}
    for day in ("2024-04-14", "2024-04-15", "2024-04-16", "2024-04-17"):
        d = dt.date.fromisoformat(day)
        # hours ending 21:00 UTC the day before ... 20:00 UTC (= 01:00 ... 24:00 local)
        start =int((dt.datetime.combine(d, dt.time()) - dt.timedelta(hours=LOCAL) - T0).total_seconds() // 3600) + 1
        hours = list(range(start, start + 24))
        rain_h = sum(1 for i in hours if obs["rain"][i] == 1.0)
        syn = [(when(i).strftime("%H"), obs["p_amount"][i], obs["p_hours"][i]) for i in hours
               if obs["p_amount"][i] == obs["p_amount"][i]]
        out["obs"][day] = {"rain_hours": rain_h, "synop_amounts": syn}
        for m in models:
            for lead in LEADS:
                f = series(fcs[m], "precipitation", lead)
                if f is None:
                    continue
                vals = [f[i] for i in hours]
                if any(v != v for v in vals):
                    continue
                out["fc"].setdefault(m, {}).setdefault(day, {})[lead] = round(sum(vals), 1)
    return out


def main():
    stations = [a for a in sys.argv[1:] if a in STATIONS] or [s for s in STATIONS
                                                              if os.path.exists(os.path.join(DATA, "obs_%s.csv" % s))]
    allres = {}
    for s in stations:
        print("scoring", s, flush=True)
        allres[s] = score_station(s)
    with open(os.path.join(DATA, "results.json"), "w", encoding="utf-8", newline="") as f:
        json.dump(allres, f, indent=1, default=str)
    print("wrote", os.path.join(DATA, "results.json"))


if __name__ == "__main__":
    main()
