"""Turn data/results.json (score.py) into markdown tables: data/results.md.

The research note docs/research/036_ACCURACY_GULF.md quotes these tables; rerun this after score.py.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import DATA, STATIONS
from score import LABEL, MODELS

LEADS = list(range(8))


def f1(x, nd=1):
    return "–" if x is None else ("%.*f" % (nd, x))


def pct(x):
    return "–" if x is None else "%.0f%%" % (100 * x)


def table(headers, rows):
    out = ["| " + " | ".join(headers) + " |", "|" + "|".join("---" for _ in headers) + "|"]
    for r in rows:
        out.append("| " + " | ".join(str(c) for c in r) + " |")
    return "\n".join(out) + "\n"


def km(lat1, lon1, lat2, lon2):
    p = math.pi / 180
    a = (math.sin((lat2 - lat1) * p / 2) ** 2
         + math.cos(lat1 * p) * math.cos(lat2 * p) * math.sin((lon2 - lon1) * p / 2) ** 2)
    return 2 * 6371 * math.asin(math.sqrt(a))


def lab(m):
    return LABEL.get(m, m)


def models_in(d):
    return [m for m in MODELS if m in d]


def section_station(icao, r):
    s = []
    name = STATIONS[icao][2]
    s.append("## %s (%s)\n" % (name, icao))
    s.append("Observed hours: %d. Rain hours: %d. Days with rain: %d of %d. Fog hours: %d; nights with fog: %d of %d. "
             "Dust hours: %d; haze hours: %d.\n" % (
                 r["obs_hours"], r["obs_rain_hours"], r["obs_rain_days"], r["obs_days"], r["obs_fog_hours"],
                 r["obs_fog_nights"], r["obs_nights"], r["obs_dust_hours"], r["obs_haze_hours"]))

    # availability
    rows = []
    lat0, lon0 = STATIONS[icao][3], STATIONS[icao][4]
    for m in models_in(r["models"]):
        g = r["grid"].get(m) or (None, None, None)
        cov = r["models"][m]["coverage"]
        dist = "–" if g[0] is None else "%.0f km" % km(lat0, lon0, g[0], g[1])

        def c(lead):
            x = cov.get(str(lead))
            return "–" if not x else "%s → %s (%d h)" % (x["first"], x["last"], x["n"])
        rm = r["models"][m].get("removed", {})
        rows.append([lab(m), dist, c(0), c(1), c(7) if "7" in cov else "–",
                     ", ".join("%s %d" % (k, v) for k, v in rm.items()) or "none"])
    s.append("### Archive coverage (temperature)\n")
    s.append(table(["Model", "Grid point from airport", "Day 0", "Day 1", "Day 7", "Impossible values removed"],
                   rows))

    # best_match identity
    bm = r.get("best_match_identity", {})
    if bm:
        s.append("### What `best_match` serves here (share of hours with identical temperature)\n")
        rows = []
        for lead in ("0", "1"):
            if lead not in bm:
                continue
            top = sorted(bm[lead].items(), key=lambda kv: -kv[1]["same"])[:3]
            rows.append(["Day %s" % lead] + ["%s %s" % (lab(m), pct(v["same"])) for m, v in top])
        s.append(table(["Lead", "1st", "2nd", "3rd"], rows))

    names = {"temperature_2m": "Temperature (°C)", "dew_point_2m": "Dew point (°C)",
             "wind_speed_10m": "Wind speed (m/s)"}
    for var, title in names.items():
        cv = r["cont"].get(var, {})
        s.append("### %s: each model on its own archive period\n" % title)
        for metric in ("mae", "bias", "rmse"):
            rows = []
            for m in models_in(cv):
                rows.append([lab(m)] + [f1(cv[m].get(str(l), {}).get(metric), 2) for l in LEADS])
            s.append("**%s**\n\n" % {"mae": "Mean absolute error", "bias": "Bias (forecast − observed)",
                                     "rmse": "RMSE"}[metric])
            s.append(table(["Model"] + ["Day %d" % l for l in LEADS], rows))
        # common samples
        cm = r["common"].get(var, {})
        for setname, title2 in (("long", "the models archived since early 2024"),
                                ("recent", "the models archived since 1 October 2025")):
            per = {}
            members = []
            for l in LEADS:
                x = cm.get(str(l), {}).get(setname)
                if not x:
                    continue
                per[l] = "%s → %s, %d h" % (x["first"], x["last"], x["n"])
                for m in x["members"]:
                    if m not in members:
                        members.append(m)
            if not per:
                continue
            rows = []
            for m in [mm for mm in MODELS if mm in members]:
                row = [lab(m)]
                for l in LEADS:
                    x = cm.get(str(l), {}).get(setname)
                    a1 = x["scores"].get(m) if x else None
                    a2 = x["scores_rc"].get(m) if x else None
                    row.append("%s (%s)" % (f1(a1["mae"], 2), f1(a2["mae"], 2)) if a1 else "–")
                rows.append(row)
            row = ["Mean of the models (no best_match)"]
            for l in LEADS:
                x = cm.get(str(l), {}).get(setname)
                row.append("%s (%s)" % (f1(x["mean_raw"]["mae"], 2), f1(x["mean_rc"]["mae"], 2)) if x else "–")
            rows.append(row)
            s.append("**MAE on the common sample of %s (in brackets: after the rolling 30-day, no-peek bias "
                     "correction by hour of day)**\n\n" % title2)
            s.append(table(["Model"] + ["Day %d" % l for l in LEADS], rows))
            s.append("Periods: " + "; ".join("day %d: %s" % (l, p) for l, p in per.items()) + "\n\n")
        # pairwise against IFS 0.25
        pw = r["pair"].get(var, {}).get("ecmwf_ifs025", {})
        if pw:
            rows = []
            for m in models_in(pw):
                if m == "ecmwf_ifs025":
                    continue
                row = [lab(m)]
                for l in LEADS:
                    x = pw[m].get(str(l))
                    row.append("–" if not x else "%.2f vs %.2f" % (x["mae"], x["ref_mae"]))
                rows.append(row)
            s.append("**MAE of each model vs ECMWF IFS 0.25° on the same hours (model vs IFS 0.25°)**\n\n")
            s.append(table(["Model"] + ["Day %d" % l for l in LEADS], rows))

    # temperature by hour and season
    th = r["t_hour"]
    for lead in ("0", "1", "3", "5"):
        rows = []
        for m in models_in(th):
            x = th[m].get(lead)
            if not x:
                continue
            rows.append([lab(m)] + ["%s (%s)" % (f1(x.get(str(b), {}).get("mae"), 2),
                                                 f1(x.get(str(b), {}).get("bias"), 1)) for b in range(8)])
        s.append("### Temperature MAE (bias) by local hour, day %s\n" % lead)
        s.append(table(["Model"] + ["%02d–%02d" % (3 * b, 3 * b + 3) for b in range(8)], rows))
    ts = r["t_season"]
    rows = []
    for m in models_in(ts):
        row = [lab(m)]
        for lead in ("0", "1", "3", "5", "7"):
            for sn in ("summer", "winter"):
                x = ts[m].get(lead, {}).get(sn)
                row.append("–" if not x else "%s (%s)" % (f1(x["mae"], 2), f1(x["bias"], 1)))
        rows.append(row)
    s.append("### Temperature MAE (bias) by season: summer = Jun–Sep, winter = Dec–Feb\n")
    s.append(table(["Model", "D0 summer", "D0 winter", "D1 summer", "D1 winter", "D3 summer", "D3 winter",
                    "D5 summer", "D5 winter", "D7 summer", "D7 winter"], rows))

    # wind direction
    wd = r["wdir"]
    rows = [[lab(m)] + [f1(wd[m].get(str(l), {}).get("mae"), 0) for l in LEADS] for m in models_in(wd)]
    s.append("### Wind direction: mean absolute angular error (degrees), observed wind ≥ 2 m/s\n")
    s.append(table(["Model"] + ["Day %d" % l for l in LEADS], rows))

    # gusts
    gu = r["gust"]
    rows = []
    for m in models_in(gu):
        row = [lab(m)]
        for l in ("0", "1", "3"):
            x = gu[m].get(l)
            row.append("–" if not x else "%s / %s (n=%d)" % (f1(x["mae"], 1), f1(x["bias"], 1), x["n"]))
        rows.append(row)
    s.append("### Gusts, only hours when the METAR reported a gust: MAE / bias (m/s)\n")
    s.append(table(["Model", "Day 0", "Day 1", "Day 3"], rows))

    # cloud
    cl = r["cloud"]
    rows = []
    for m in models_in(cl):
        row = [lab(m)]
        for l in ("0", "1", "3", "5", "7"):
            x = cl[m].get(l)
            row.append("–" if not x else "%s / %s / %s" % (f1(x["mae"], 0), f1(x["bias"], 0), pct(x["cat_hit"])))
        rows.append(row)
    clim = r["cloud_clim"]
    tot = sum(clim) or 1
    s.append("### Total cloud vs SYNOP oktas: MAE (%%) / bias (%%) / category hit rate\n\n"
             "Observed categories at the synoptic hours: clear %s, partly %s, overcast %s (n=%d). "
             "Always forecasting \"clear\" would score %s.\n\n" % (
                 pct(clim[0] / tot), pct(clim[1] / tot), pct(clim[2] / tot), tot, pct(clim[0] / tot)))
    s.append(table(["Model", "Day 0", "Day 1", "Day 3", "Day 5", "Day 7"], rows))
    cav = r.get("cavok_vs_synop", {})
    if cav:
        parts = []
        for k, d in cav.items():
            n = sum(d.values())
            zero = d.get("0", 0)
            parts.append("%s on both sides: %d cases, SYNOP N = 0 in %s, N ≥ 3 in %s" % (
                k, n, pct(zero / n), pct(sum(v for kk, v in d.items() if int(kk) >= 3) / n)))
        s.append("CAVOK/NSC check (SYNOP total cover at hours whose neighbouring METARs both said CAVOK or NSC): "
                 + "; ".join(parts) + ".\n\n")

    # precipitation
    for key, title in (("rain_hour", "Rain in the hour (model ≥ 0.1 mm)"),
                       ("rain_day", "Rain in the local day (model ≥ 0.5 mm)")):
        d = r[key]
        rows = []
        for m in models_in(d):
            row = [lab(m)]
            for l in ("0", "1", "3", "5", "7"):
                x = d[m].get(l)
                row.append("–" if not x else "%s / %s / %s / %s (%d)" % (
                    pct(x["pod"]), pct(x["far"]), pct(x["csi"]), f1(x["fbias"], 1), x["hits"] + x["miss"]))
            rows.append(row)
        s.append("### %s: POD / FAR / CSI / frequency bias (observed events)\n" % title)
        s.append(table(["Model", "Day 0", "Day 1", "Day 3", "Day 5", "Day 7"], rows))

    # fog
    for key, title in (("fog_hour", "Fog hours"), ("fog_night", "Fog nights (20:00–10:00 local)")):
        d = r[key]
        rows = []
        for m in models_in(d):
            row = [lab(m)]
            for l in ("0", "1", "3"):
                x = d[m].get(l)
                row.append("–" if not x else "%d/%d hit, %d false; POD %s, FAR %s" % (
                    x["hits"], x["hits"] + x["miss"], x["false"], pct(x["pod"]), pct(x["far"])))
            rows.append(row)
        s.append("### %s (day 0: visibility < 1 km or code 45/48; days 1+: code 45/48 only)\n" % title)
        s.append(table(["Model", "Day 0", "Day 1", "Day 3"], rows))
    d = r["dust"]
    rows = []
    for m in models_in(d):
        x = d[m].get("0")
        if x:
            rows.append([lab(m), "%d/%d" % (x["hits"], x["hits"] + x["miss"]), pct(x["pod"]), x["false"],
                         pct(x["far"])])
    s.append("### Dust or haze reported with visibility < 5 km vs model visibility < 5 km (day 0; rain and fog hours, and hours where the report and the visibility disagree, excluded)\n")
    s.append("Dust or haze hours with observed visibility < 5 km: %d.\n\n" % r["obs_dust_low_vis"])
    s.append(table(["Model", "Caught", "POD", "False alarms", "FAR"], rows))

    # blends
    bl = r["blend"]
    for var, title in names.items():
        if var not in bl:
            continue
        for wname in ("long", "recent"):
            rows = []
            x0 = None
            mems = []
            for l in LEADS:
                x = bl[var].get(str(l), {}).get(wname)
                if not x:
                    continue
                x0 = x0 or x
                mems.append("day %d: %s" % (l, ", ".join(lab(m) for m in x["members"])))
                st = x["single_test"]
                best_real = min(st, key=lambda m: st[m]["mae"])
                rows.append(["Day %d" % l, "%s %s" % (lab(x["best_train"]), f1(st[x["best_train"]]["mae"], 2)),
                             "%s %s" % (lab(best_real), f1(st[best_real]["mae"], 2)),
                             f1(x["mean_all"]["mae"], 2), f1(x["mean_top3"]["mae"], 2),
                             f1(x["best_corrected"]["mae"], 2), f1(x["top3_corrected"]["mae"], 2),
                             f1(x["best_rolling"]["mae"], 2), f1(x["top3_rolling"]["mae"], 2),
                             "%d / %d" % (x["n_train"], x["n_test"])])
            if rows:
                s.append("### Blends for %s, window \"%s\": learned on %s → %s, MAE on %s → %s\n" % (
                    title, wname, x0["train_period"][0], x0["train_period"][1], x0["test_period"][0],
                    x0["test_period"][1]))
                s.append("Members: %s. Corrected = minus the training part's bias by local hour and season; "
                         "rolling = minus the last 30 days' bias by hour, known at issue time.\n\n"
                         % "; ".join(mems))
                s.append(table(["Lead", "Best on training part (its test MAE)", "Best on test part (hindsight)",
                                "Mean of all", "Mean of best 3", "Best, corrected", "Best 3, corrected",
                                "Best, rolling", "Best 3, rolling", "Train / test hours"], rows))
    return "\n".join(s)


def section_case(r):
    s = ["## Case study: 16 April 2024 at Dubai International\n"]
    c = r["case"]
    s.append("Observed (local days, UTC+4):\n")
    for day, x in c["obs"].items():
        s.append("- %s: %d hours with rain reported; SYNOP amounts (UTC hour, mm, hours covered): %s\n" % (
            day, x["rain_hours"], ", ".join("%s: %s mm/%dh" % (h, f1(a), int(p)) for h, a, p in x["synop_amounts"])
            or "none"))
    s.append("\nModel rain total for the local day 16 April (mm), by lead:\n\n")
    rows = []
    for m in models_in(c["fc"]):
        d = c["fc"][m].get("2024-04-16", {})
        rows.append([lab(m)] + [f1(d.get(str(l))) for l in reversed(LEADS)])
    s.append(table(["Model"] + ["Day %d" % l for l in reversed(LEADS)], rows))
    s.append("\nModel rain total for the local day 15 April (mm), by lead:\n\n")
    rows = []
    for m in models_in(c["fc"]):
        d = c["fc"][m].get("2024-04-15", {})
        rows.append([lab(m)] + [f1(d.get(str(l))) for l in reversed(LEADS)])
    s.append(table(["Model"] + ["Day %d" % l for l in reversed(LEADS)], rows))
    return "\n".join(s)


def main():
    with open(os.path.join(DATA, "results.json"), encoding="utf-8") as f:
        res = json.load(f)
    parts = []
    for icao in ("OMDB", "OMAA", "OMDW", "OMSJ"):
        if icao in res:
            parts.append(section_station(icao, res[icao]))
    if "OMDB" in res:
        parts.append(section_case(res["OMDB"]))
    with open(os.path.join(DATA, "results.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(parts))
    print("wrote", os.path.join(DATA, "results.md"))


if __name__ == "__main__":
    main()
