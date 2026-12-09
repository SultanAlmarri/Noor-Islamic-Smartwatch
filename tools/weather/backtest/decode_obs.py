"""Decode GHCNh files into one clean hourly observation table per station: data/obs_<ICAO>.csv.

For each UTC hour H (valid time H:00):
- Instant values (temperature, dew point, wind, gust, visibility) come from the routine report at H:00, or the
  nearest report within 10 minutes (METAR/SYNOP preferred over SPECI). Values whose GHCNh/ISD quality code marks them
  suspect or erroneous (2, 3, 6, 7) or that carry a GHCNh QC letter flag are dropped.
- At the main synoptic hours GHCNh keeps the SYNOP and drops the METAR, so the decoder reads both: METAR text
  (wind gusts, cloud layers, CAVOK/NSC, weather groups including recent weather RE..) and SYNOP groups (total cloud
  N in oktas, present weather ww, precipitation amounts 6RRRt / 7RRRR).
- "Rain in the hour" (matching a model's hourly precipitation, which is the sum over H-1..H) is 1 if any report in
  (H-60 min, H+10 min] shows precipitation falling, or the H report shows recent precipitation (RE.., SYNOP ww 20-27).
- Fog: visibility < 1 km at H. Dust: DU/SA/BLDU/BLSA/DS/SS/PO (ww 06-09, 30-35, 98). Haze: HZ/FU (ww 04, 05).
"""
import csv
import datetime as dt
import glob
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import DATA, STATIONS

BAD_QC = set("2367")
OK_QC = set("014589ACIMPRU")  # ISD codes that mean "passed" or "not checked"

WX_RE = re.compile(r"^(?:\+|-|VC)?(?:MI|PR|BC|DR|BL|SH|TS|FZ)*(?:DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PY|PO|SQ|FC|SS|DS)*$")
CLOUD_RE = re.compile(r"^(FEW|SCT|BKN|OVC)(\d{3}|///)(CB|TCU|///)?$")
OKTAS = {"FEW": 1.5, "SCT": 3.5, "BKN": 6.0, "OVC": 8.0}
PRECIP = ("DZ", "RA", "SN", "SG", "PL", "GR", "GS", "UP", "IC")
DUST = ("DU", "SA", "DS", "SS", "PO")
HAZE = ("HZ", "FU")


def qc_ok(code):
    if not code:
        return True
    for ch in code:
        if ch in BAD_QC:
            return False
        if ch not in OK_QC:
            return False  # a GHCNh QC letter flag (outlier, spike, ...)
    return True


def fnum(s):
    try:
        return float(s)
    except ValueError:
        return None


def metar_body(rem):
    """Return METAR/SPECI tokens: the observation part, then "|", then what follows the pressure group up to
    any trend or remarks (recent weather RE.., wind shear). None if this is not a METAR."""
    m = re.search(r"(?:METAR|SPECI)?\s*(?:COR\s+)?([A-Z]{4})\s+(\d{6}Z)\s+(.*)", rem)
    if not m or rem.startswith("SYN"):
        return None
    toks = m.group(3).replace("=", " ").split()
    stop = ("RMK", "TEMPO", "BECMG", "NOSIG")
    qi = next((i for i, t in enumerate(toks) if re.match(r"^[QA]\d{4}$", t)), None)
    if qi is None:
        body = []
        for t in toks:
            if t in stop:
                break
            body.append(t)
        return body + ["|"]
    after = []
    for t in toks[qi + 1:]:
        if t in stop:
            break
        after.append(t)
    return toks[:qi] + ["|"] + after


def decode_metar(rem):
    toks = metar_body(rem)
    if toks is None:
        return None
    out = {"wx": [], "re": [], "layers": [], "kind": None, "gust": None, "vis": None}
    after_q = False
    for t in toks:
        if t == "|":
            after_q = True
            continue
        if after_q:
            if t.startswith("RE") and len(t) > 2:
                out["re"].append(t[2:])
            continue
        mw = re.match(r"^(\d{3}|VRB)(\d{2,3})(?:G(\d{2,3}))?(KT|MPS)$", t)
        if mw:
            if mw.group(3):
                g = float(mw.group(3))
                out["gust"] = g * 0.514444 if mw.group(4) == "KT" else g
            continue
        if t in ("CAVOK", "NSC", "NCD", "SKC", "CLR"):
            out["kind"] = t
            if t == "CAVOK":
                out["vis"] = 10.0
            continue
        if out["vis"] is None and re.match(r"^\d{4}(NDV)?$", t):
            out["vis"] = 10.0 if t[:4] == "9999" else int(t[:4]) / 1000.0
            continue
        mc = CLOUD_RE.match(t)
        if mc:
            out["layers"].append(OKTAS[mc.group(1)])
            out["kind"] = out["kind"] or "layers"
            continue
        if re.match(r"^VV(\d{3}|///)$", t):
            out["layers"].append(8.0)
            out["kind"] = "vv"
            continue
        if len(t) >= 2 and WX_RE.match(t) and not t.isdigit() and t not in ("M", "P"):
            out["wx"].append(t)
    return out


def wx_flags(groups):
    """Flags from METAR weather groups (present weather only, VC excluded for precip)."""
    rain = ts = fog = dust = haze = mist = False
    for g in groups:
        core = g.lstrip("+-")
        if core.startswith("VC"):
            continue
        if any(p in core for p in PRECIP):
            rain = True
        if "TS" in core:
            ts = True
        if "FG" in core and not core.startswith(("MI", "BC", "PR")):
            fog = True
        if any(d in core for d in DUST):
            dust = True
        if any(h in core for h in HAZE):
            haze = True
        if "BR" in core:
            mist = True
    return rain, ts, fog, dust, haze, mist


def ww_flags(ww):
    """Flags from a SYNOP present-weather code ww (0-99). Returns (rain_now, rain_past_hour, ts, fog, dust, haze, mist)."""
    rain_now = 50 <= ww <= 99 and ww not in (76, 77, 78, 98) or ww in (91, 92)
    rain_past = ww in (20, 21, 23, 24, 25, 26, 27)
    ts = ww in (13, 17, 29) or 91 <= ww <= 99
    fog = 41 <= ww <= 49
    dust = ww in (6, 7, 8, 9, 98) or 30 <= ww <= 35
    haze = ww in (4, 5)
    mist = ww == 10
    return rain_now, rain_past, ts, fog, dust, haze, mist


def rrr(v):
    """SYNOP RRR (mm): 990 = trace, 991-999 = 0.1-0.9 mm."""
    if not v.isdigit():
        return None
    v = int(v)
    if v == 990:
        return 0.0
    if v > 990:
        return (v - 990) / 10.0
    return float(v)


PERIOD = {"1": 6, "2": 12, "3": 18, "4": 24, "5": 1, "6": 2, "7": 3, "8": 9, "9": 15}


def decode_synop(rem):
    m = re.match(r"SYN\d{3}(\d{5})\s+(.*)", rem)
    if not m:
        return None
    groups = m.group(2).replace("=", " ").split()
    out = {"N": None, "ww": None, "p": []}  # p: list of (amount mm, period hours)
    if len(groups) < 2:
        return out
    n = groups[1][0]
    if n.isdigit():
        out["N"] = int(n)
    sec = 1
    seen55 = False
    i = 2
    if len(groups) > 2 and groups[2].startswith("00"):
        i = 3  # wind speed >= 99 group
    for g in groups[i:]:
        if g == "333":
            sec = 3
            continue
        if g in ("444", "555") or len(g) != 5:
            if g in ("444", "555"):
                break
            continue
        if sec == 1:
            if g[0] == "6":
                a = rrr(g[1:4])
                if a is not None and g[4] in PERIOD:
                    out["p"].append((a, PERIOD[g[4]]))
            elif g[0] == "7" and g[1:3].isdigit():
                out["ww"] = int(g[1:3])
        else:
            if g.startswith("55"):
                seen55 = True
            if seen55:
                continue
            if g[0] == "6":
                a = rrr(g[1:4])
                if a is not None and g[4] in PERIOD:
                    out["p"].append((a, PERIOD[g[4]]))
            elif g[0] == "7" and g[1:].isdigit():
                v = int(g[1:])
                out["p"].append((0.0 if v == 9999 else v / 10.0, 24))
    return out


def read_station(icao):
    gid = STATIONS[icao][0]
    recs = []
    for path in sorted(glob.glob(os.path.join(DATA, "obs", "GHCNh_%s_*.psv" % gid))):
        with open(path, encoding="utf-8", newline="") as f:
            hdr = f.readline().rstrip("\r\n").split("|")
            ix = {h: i for i, h in enumerate(hdr)}
            for line in f:
                r = line.rstrip("\r\n").split("|")
                if len(r) < len(hdr):
                    continue
                t = dt.datetime.strptime(r[ix["DATE"]], "%Y-%m-%dT%H:%M:%S")

                def val(name):
                    v = r[ix[name]]
                    if v == "" or not qc_ok(r[ix[name + "_Quality_Code"]]):
                        return None
                    return fnum(v)

                rem = r[ix["REM"]]
                rtype = r[ix["REM_Report_Type"]] or r[ix["temperature_Report_Type"]]
                recs.append({
                    "t": t, "type": rtype,
                    "T": val("temperature"), "Td": val("dew_point_temperature"),
                    "ws": val("wind_speed"), "wd": val("wind_direction"), "gust": val("wind_gust"),
                    "vis": val("visibility"),
                    "mw": [r[ix[k]] for k in ("pres_wx_MW1", "pres_wx_MW2", "pres_wx_MW3") if r[ix[k]]],
                    "metar": decode_metar(rem) if "SYN" not in rem[:4] else None,
                    "synop": decode_synop(rem) if rem.startswith("SYN") else None,
                })
    recs.sort(key=lambda x: x["t"])
    return recs


def rec_flags(rec):
    """(rain_now, rain_recent, ts, fog, dust, haze, mist) for one report."""
    rain_now = rain_recent = ts = fog = dust = haze = mist = False
    if rec["metar"]:
        rain_now, ts, fog, dust, haze, mist = wx_flags(rec["metar"]["wx"])
        for g in rec["metar"]["re"]:
            if any(p in g for p in PRECIP):
                rain_recent = True
    ww = None
    if rec["synop"] and rec["synop"]["ww"] is not None:
        ww = rec["synop"]["ww"]
    elif not rec["metar"]:
        for c in rec["mw"]:  # GHCNh-decoded present weather, e.g. "RA:61"
            m = re.search(r"(\d{2})$", c)
            if m:
                ww = int(m.group(1))
                break
    if ww is not None:
        a, b, c, d, e, f, g = ww_flags(ww)
        rain_now |= a
        rain_recent |= b
        ts |= c
        fog |= d
        dust |= e
        haze |= f
        mist |= g
    return rain_now, rain_recent, ts, fog, dust, haze, mist


def main():
    want = [a for a in sys.argv[1:]] or list(STATIONS)
    for icao in want:
        recs = read_station(icao)
        if not recs:
            print("no data for", icao)
            continue
        by_hour = {}
        for rec in recs:
            h = rec["t"].replace(minute=0, second=0)
            if rec["t"].minute > 30:
                h += dt.timedelta(hours=1)
            by_hour.setdefault(h, []).append(rec)
        t0 = recs[0]["t"].replace(minute=0, second=0)
        t1 = recs[-1]["t"].replace(minute=0, second=0)
        out_path = os.path.join(DATA, "obs_%s.csv" % icao)
        cols = ["time", "T", "Td", "ws", "wd", "gust", "vis_km", "synop_N", "metar_oktas", "metar_kind",
                "rain", "ts", "fog", "dust", "haze", "mist", "p_amount", "p_hours", "type"]
        n = 0
        with open(out_path, "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f)
            w.writerow(cols)
            h = t0
            while h <= t1:
                near = []
                for hh in (h - dt.timedelta(hours=1), h, h + dt.timedelta(hours=1)):
                    near.extend(by_hour.get(hh, []))
                # The routine report for H: nearest within 10 minutes, routine types first.
                cands = [r for r in near if abs((r["t"] - h).total_seconds()) <= 600]
                if not cands:
                    h += dt.timedelta(hours=1)
                    continue
                cands.sort(key=lambda r: (r["type"] == "FM16", abs((r["t"] - h).total_seconds())))
                main_rec = cands[0]

                def pick(key):
                    """The variable from the preferred report that has it."""
                    for r in cands:
                        if r[key] is not None:
                            return r[key]
                    return None

                for r in cands:
                    if r["metar"] and r["metar"]["vis"] is not None:
                        r["vis"] = r["metar"]["vis"]  # METAR text is cleaner than GHCNh's converted value
                # Everything at exactly H (a SYNOP and a METAR can share it) for cloud and weather.
                window = [r for r in near if h - dt.timedelta(minutes=60) < r["t"] <= h + dt.timedelta(minutes=10)]
                rain = ts = False
                for r in window:
                    if r["t"] > h:
                        continue
                    rn, rr, t_, fg, du, hz, br = rec_flags(r)
                    if rn:
                        rain = True
                    if t_:
                        ts = True
                rn, rr, t_, fog, dust, haze, mist = rec_flags(main_rec)
                if rr:
                    rain = True
                vis = pick("vis")
                if vis is not None and vis < 1.0 and not rain and not dust:
                    fog = True  # low visibility without precipitation or dust: fog (or fog-like mist)
                synop_N = None
                p_amount = p_hours = ""
                metar_oktas = metar_kind = ""
                gust = pick("gust")
                for r in cands:
                    if r["synop"]:
                        if r["synop"]["N"] is not None and synop_N is None:
                            synop_N = r["synop"]["N"]
                        if r["synop"]["p"] and p_amount == "":
                            # Prefer the 24 h amount if present, else the first period group.
                            best = sorted(r["synop"]["p"], key=lambda x: -x[1])[0]
                            p_amount, p_hours = best
                    if r["metar"] and metar_kind == "":
                        m = r["metar"]
                        metar_kind = m["kind"] or ""
                        if m["layers"]:
                            metar_oktas = max(m["layers"])
                        elif m["kind"] in ("NCD", "SKC", "CLR"):
                            metar_oktas = 0.0
                        if m["gust"] is not None and gust is None:
                            gust = m["gust"]
                wd = pick("wd")
                T, Td, ws = pick("T"), pick("Td"), pick("ws")
                if wd is not None and (wd < 1 or wd > 360):
                    wd = None
                w.writerow([
                    h.strftime("%Y-%m-%dT%H:00"),
                    "" if T is None else T,
                    "" if Td is None else Td,
                    "" if ws is None else ws,
                    "" if wd is None else wd,
                    "" if gust is None else round(gust, 1),
                    "" if vis is None else vis,
                    "" if synop_N is None else synop_N,
                    metar_oktas, metar_kind,
                    int(rain), int(ts), int(fog), int(dust), int(haze), int(mist),
                    p_amount, p_hours, main_rec["type"],
                ])
                n += 1
                h += dt.timedelta(hours=1)
        print(icao, n, "hours ->", out_path)


if __name__ == "__main__":
    main()
