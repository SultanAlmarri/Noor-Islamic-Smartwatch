#!/usr/bin/env python3
"""Screens alert-sound candidates by measurement and proposes their cuts (0.35).

Nothing in this session can be heard, so each recording is judged by measurement, as in 0.27 (README.md, "How the
cut points were chosen"), and the promising ones are then looked at as spectrograms:

  * the sound's own band (the band where its loudest frames rise above the quiet ones), its energy in 20 ms frames;
  * the background floor (10th percentile) and the calls' level above it (99.5th percentile): "snr";
  * events: runs of frames well above the floor (gaps under 80 ms merged); their spacing;
  * intrusions: for a high sound (birds, bells, beeps), energy in 100-900 Hz rising 15 dB above its own floor
    (voices, traffic, handling noise); for every sound, broadband frames far above the window's typical level;
  * clipping: runs of samples flat at the recording's maximum.

Event sounds (birds, doves, roosters, bells, clocks) are cut, as the app's alert sounds are, in the quiet before a
call: the short version ends in the quiet after the first call or two (1-4 s; a rooster's crow or a dove's coo up to
5.5 s), the full version starts at the same point and ends in the quiet after a later call (8-20 s). Continuous
sounds (water, rain, wind, a chorus of crickets or frogs) take their steadiest stretch: the short version its first
4 s, the full one 18 s, with gentle fades.

usage: screen_035.py <list.json> <out.json>   (list: [{"id", "path", "kind"}, ...])
"""
import json
import subprocess
import sys

import numpy as np

SR = 32000
HOP = 640          # 20 ms
WIN = 1024
FR = SR / HOP      # frames per second

# kind -> (search band Hz, short max s, full max s, continuous?)
KIND = {
    "birds": ((1000, 12000), 4.0, 20.0, False),
    "doves": ((250, 2000), 5.5, 20.0, False),
    "roosters": ((300, 6000), 5.5, 20.0, False),
    "bells": ((300, 12000), 5.0, 20.0, False),
    "clocks": ((300, 12000), 4.0, 20.0, False),
    "night": ((300, 12000), 4.0, 18.0, None),     # None: decided by the recording (a chorus, or single calls)
    "water": ((100, 12000), 4.0, 18.0, True),
    "wind": ((60, 8000), 4.0, 18.0, True),
}


def load(path, sr=SR, maxs=240):
    p = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-t", str(maxs), "-ac", "1", "-ar", str(sr),
                        "-f", "f32le", "-"], capture_output=True, check=True)
    return np.frombuffer(p.stdout, np.float32).astype(np.float64)


def clipping(path):
    x = load(path, 44100)
    m = np.max(np.abs(x)) if x.size else 0
    if m < 0.89:
        return 0, float(m)
    near = np.abs(x) >= m * 0.999
    runs, n = 0, 0
    for v in near:
        if v:
            n += 1
        else:
            if n >= 3:
                runs += 1
            n = 0
    return runs, float(m)


def spec(x):
    n = 1 + max(0, (len(x) - WIN) // HOP)
    idx = np.arange(WIN)[None, :] + HOP * np.arange(n)[:, None]
    fr = x[idx] * np.hanning(WIN)[None, :]
    return (np.abs(np.fft.rfft(fr, axis=1)) ** 2).T + 1e-14   # [freq, time]


def db(v):
    return 10 * np.log10(v + 1e-14)


def runs_of(mask):
    out, start = [], None
    for i, v in enumerate(mask):
        if v and start is None:
            start = i
        elif not v and start is not None:
            out.append((start, i))
            start = None
    if start is not None:
        out.append((start, len(mask)))
    return out


def analyse(path, kind):
    band, short_max, full_max, cont = KIND[kind]
    x = load(path)
    dur = len(x) / SR
    if dur < 2:
        return dict(ok=False, why="too short", dur=dur)
    S = spec(x)
    f = np.fft.rfftfreq(WIN, 1 / SR)
    sb = (f >= band[0]) & (f <= band[1])
    e_search = db(S[sb].sum(0))
    # the sound's own band: where the loudest frames exceed the quiet ones
    hi = e_search >= np.percentile(e_search, 97)
    lo = e_search <= np.percentile(e_search, 30)
    excess = np.maximum(S[:, hi].mean(1) - S[:, lo].mean(1), 0) * sb
    if excess.sum() <= 0:
        return dict(ok=False, why="no signal", dur=dur)
    c = np.cumsum(excess) / excess.sum()
    flo, fhi = float(f[np.searchsorted(c, 0.05)]), float(f[min(np.searchsorted(c, 0.95), len(f) - 1)])
    flo, fhi = max(band[0], flo * 0.85), min(band[1], fhi * 1.15)
    ob = (f >= flo) & (f <= fhi)
    e = db(S[ob].sum(0))
    floor = float(np.percentile(e, 10))
    peak = float(np.percentile(e, 99.5))
    snr = peak - floor
    thr = floor + max(10.0, min(20.0, 0.4 * snr))
    act = e > thr
    ev = runs_of(act)
    merged = []
    for a, b in ev:   # merge gaps under 80 ms
        if merged and a - merged[-1][1] < 4:
            merged[-1] = (merged[-1][0], b)
        else:
            merged.append((a, b))
    events = [(a, b, float(e[a:b].max())) for a, b in merged if b - a >= 2]
    coverage = float(act.mean())
    # intrusions below a high sound's band (voices, traffic, handling)
    lb = (f >= 100) & (f <= 900)
    el = db(S[lb].sum(0))
    lfloor = float(np.percentile(el, 20))
    intr = (el > lfloor + 15) if flo >= 900 else np.zeros_like(act)
    broadband = db(S[(f >= 60)].sum(0))
    clip_runs, maxabs = clipping(path)
    if cont is None:
        cont = coverage > 0.45 or len(events) > dur * 3
    res = dict(ok=True, dur=round(dur, 2), band=[round(flo), round(fhi)], floor=round(floor, 1), snr=round(snr, 1),
               coverage=round(coverage, 3), events=len(events), clip_runs=clip_runs, maxabs=round(maxabs, 3),
               continuous=bool(cont), intrusion_frac=round(float(np.mean(intr)), 3))
    if cont:
        res.update(cut_continuous(e, broadband, intr, dur, full_max))
    else:
        res.update(cut_events(e, events, floor, thr, intr, broadband, dur, short_max, full_max, kind))
    return res


def block_levels(e, a, b):
    """1 s block mean levels (dB) of frames a..b."""
    n = int(FR)
    return np.array([db(np.mean(10 ** (e[i:i + n] / 10))) for i in range(a, max(a + 1, b - n + 1), n)])


def cut_continuous(e, broadband, intr, dur, full_max):
    L = min(full_max, dur - 0.2)
    if L < 6:
        return dict(cut_ok=False, cut_why="too short for a steady stretch")
    n = int(L * FR)
    best = None
    for s in range(int(0.1 * FR), max(int(0.1 * FR) + 1, len(e) - n), int(FR)):
        bl = block_levels(broadband, s, s + n)
        spread = float(bl.max() - bl.min()) if bl.size else 99
        # sudden loud frames over the window's median (a passing car, a voice, a bump)
        w = broadband[s:s + n]
        spikes = float(np.mean(w > np.median(w) + 8))
        score = spread + 40 * spikes + 20 * float(np.mean(intr[s:s + n]))
        if best is None or score < best[0]:
            best = (score, s, spread, spikes)
    score, s, spread, spikes = best
    start = round(s / FR, 2)
    return dict(cut_ok=True, mode="continuous", start=start, short_end=round(start + 4.0, 2),
                full_end=round(start + L, 2), fade_in=0.3, fade_out=1.5, short_fade_out=0.8,
                steadiness_db=round(spread, 1), spikes=round(spikes, 3), score=round(-score, 2))


def cut_events(e, events, floor, thr, intr, broadband, dur, short_max, full_max, kind):
    if len(events) < 1:
        return dict(cut_ok=False, cut_why="no distinct calls")
    quiet = floor + 6
    best = None
    for i, (a, b, pk) in enumerate(events):
        pre = e[max(0, a - int(0.15 * FR)):a]
        if a < int(0.12 * FR) or (pre.size and pre.max() > max(quiet, thr - 4)):
            continue   # no quiet just before this call: the cut could not start cleanly here
        start = max(0.0, a / FR - 0.1)

        def gap_after(j):
            return (events[j + 1][0] - events[j][1]) / FR if j + 1 < len(events) else (len(e) - events[j][1]) / FR

        short_end = None
        for j in range(i, len(events)):
            end = events[j][1] / FR + min(0.3, gap_after(j) * 0.6)
            if end - start > short_max:
                break
            if gap_after(j) >= 0.15:
                short_end = end
                if j - i >= 1 and end - start >= 1.4:
                    break   # two calls: "chirp chirp"
        if short_end is None:
            continue
        full_end, nfull = None, 0
        for j in range(i, len(events)):
            end = events[j][1] / FR + min(0.35, gap_after(j) * 0.6)
            if end - start > full_max:
                break
            if gap_after(j) >= 0.25 and end - start >= short_end - start + 1:
                full_end, nfull = end, j - i + 1
        if full_end is None or full_end - start < 6:
            continue
        a0, b0 = int(start * FR), int(full_end * FR)
        evs = [x for x in events if x[0] >= a0 and x[1] <= b0]
        level = float(np.median([x[2] for x in evs])) - floor
        loc_floor = float(np.percentile(e[a0:b0], 10)) - floor
        bl = block_levels(broadband, a0, b0)
        spikes = float(np.mean(broadband[a0:b0] > np.percentile(broadband[a0:b0], 50) + 25)) if kind == "birds" else 0
        gaps = [(evs[k + 1][0] - evs[k][1]) / FR for k in range(len(evs) - 1)]
        maxgap = max(gaps) if gaps else 0.0
        # an alert wants its calls close together: long silences inside the full version count against it
        score = (level - 2 * max(0, loc_floor) - 60 * float(np.mean(intr[a0:b0])) - 30 * spikes
                 + min(full_end - start, 16) * 0.6 + min(nfull, 8) - 3 * max(0.0, maxgap - 2.5))
        if best is None or score > best["score"]:
            best = dict(cut_ok=True, mode="events", start=round(start, 2), short_end=round(short_end, 2),
                        full_end=round(full_end, 2), calls_full=nfull, call_level=round(level, 1),
                        intrusion_win=round(float(np.mean(intr[a0:b0])), 3), max_gap=round(maxgap, 2),
                        score=round(score, 2))
    if best is None:
        return dict(cut_ok=False, cut_why="no call with quiet before and after it fits the lengths")
    fo = {"bells": 0.8, "doves": 0.3, "roosters": 0.3}.get(kind, 0.25)
    best.update(fade_in=0.03 if kind in ("bells", "clocks") else 0.05, fade_out=fo,
                short_fade_out=min(fo, 0.4) if kind != "bells" else 0.5)
    return best


def digital_silence(path, a=0.0, b=None):
    """Share of 20 ms frames between a and b s at or below -80 dBFS: a recording that falls to digital silence
    between its calls has been noise-gated or edited (0.35: such files are left out)."""
    x = load(path, SR, maxs=(b or 240) + 1)
    x = x[int(a * SR):int(b * SR) if b else None]
    n = len(x) // HOP
    if n < 5:
        return 0.0
    fr = x[:n * HOP].reshape(n, HOP)
    rms = 10 * np.log10((fr ** 2).mean(1) + 1e-20)
    return round(float((rms[2:-2] <= -80).mean()), 3)


def main(lst, out):
    items = json.load(open(lst))
    res = {}
    for it in items:
        try:
            r = analyse(it["path"], it["kind"])
            r["dig_all"] = digital_silence(it["path"])
            if r.get("cut_ok"):
                r["dig_cut"] = digital_silence(it["path"], r["start"], r["full_end"])
        except Exception as ex:  # keep going
            r = dict(ok=False, why=str(ex)[:200])
        r.update(id=it["id"], kind=it["kind"], path=it["path"])
        res[it["id"]] = r
        print(it["id"], {k: r.get(k) for k in ("snr", "events", "continuous", "cut_ok", "start", "short_end",
                                               "full_end", "score", "why", "cut_why")}, flush=True)
    json.dump(res, open(out, "w"), indent=1)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
