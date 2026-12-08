#!/usr/bin/env python3
"""Finds single, clean calls in alert-sound candidates (0.35, fourth round).

The owner (8 December 2026), after the 157-sound page: "I want short sounds, like preferably under 1 second ... like
chirp ... or cuckoo". So each short version is now ONE natural call, about 0.25-1.0 s, never over 1.2 s: one chirp,
one "cuck-oo", one coo, one owl note, one cricket chirp, one frog call, one drop.

Nothing can be heard in this session, so the calls are found by measurement (and then looked at as spectrograms):

  * the recording's sound band (from screen_035's "band", widened; a default per kind otherwise);
  * band energy in 5 ms frames; the floor is its 15th percentile; frames 10 dB above the floor are "active";
  * active runs (gaps under 30 ms merged) are chained into a call while the gaps stay short (0.10 s for a songbird's
    syllables, also 0.30 s so that "cuck-oo" or a hoopoe's "oop-oop-oop" stays one call; 0.35 s for doves);
  * a call is kept only if it lasts at most 1.2 s and has quiet around it: the band stays well below the call
    for 0.25 s before and 0.20 s after (doves, whose coos come close together: 0.20 and 0.15 s), and the whole spectrum (above 150 Hz) is quiet there too, so no other bird
    or noise sits next to it;
  * measured for each call: the band's peak over the floor (snr), over the margins (margin), the whole spectrum's
    peak over the margins (bb_margin), the energy outside the band within the call (oob: another bird or noise over
    it), clipping, and digital silence around it (a gated or edited file);
  * score = min(snr, margin + 10, bb_margin + 12), less any out-of-band energy above -12 dB.

The cut starts 8 ms before the call's onset (the first frame 4 dB above the floor) and ends 20 ms after its end; the
renderer fades 8 ms in and 15 ms out. For the full version (3-8 s of the same recording) the cut starts 0.25 s
before the call and ends at the quietest point between 3 and 8 s later.

usage: calls_035.py <list.json> <out.json>   (list: [{"id", "path", "kind", "band": [lo, hi] or null}, ...])
"""
import json
import subprocess
import sys

import numpy as np

SR = 32000
NFFT = 512
HOP = 160                       # 5 ms
FR = HOP / SR
DEFAULT_BAND = dict(birds=(1500, 9000), doves=(250, 1200), night=(300, 6000), water=(300, 8000),
                    roosters=(400, 4000), wind=(150, 4000))
GAPS = dict(birds=(0.10, 0.30), doves=(0.12, 0.35), night=(0.12, 0.30), water=(0.05,), roosters=(0.30,), wind=(0.10,))


def load(path, maxs=180):
    p = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-t", str(maxs), "-ac", "1", "-ar", str(SR),
                        "-f", "f32le", "-"], capture_output=True, check=True)
    return np.frombuffer(p.stdout, np.float32).astype(np.float64)


def stft_power(x):
    n = 1 + max(0, (len(x) - NFFT) // HOP)
    w = np.hanning(NFFT)
    out = np.empty((n, NFFT // 2 + 1))
    for a in range(0, n, 4096):           # in blocks, to keep memory small
        b = min(n, a + 4096)
        idx = np.arange(NFFT)[None, :] + HOP * np.arange(a, b)[:, None]
        out[a:b] = np.abs(np.fft.rfft(x[idx] * w, axis=1)) ** 2
    return out


def runs(mask):
    d = np.diff(np.concatenate([[0], mask.astype(np.int8), [0]]))
    return list(zip(np.where(d == 1)[0], np.where(d == -1)[0]))


def db(v):
    return 10 * np.log10(v + 1e-12)


def analyse(path, kind, band=None, top=12):
    x = load(path)
    if len(x) < SR:
        return []
    S = stft_power(x)
    f = np.fft.rfftfreq(NFFT, 1 / SR)
    lo, hi = band or DEFAULT_BAND.get(kind, (300, 8000))
    lo, hi = max(150.0, lo * 0.75), min(15000.0, hi * 1.3)
    inb = S[:, (f >= lo) & (f <= hi)].sum(1)
    outb = S[:, ((f >= 150) & (f < lo)) | (f > hi)].sum(1)
    bb = S[:, f >= 150].sum(1)
    E, B = db(inb), db(bb)
    floor = np.percentile(E, 15)
    act = E > floor + 10
    ev = [(a, b) for a, b in runs(act)]
    merged = []
    for a, b in ev:                                   # gaps under 30 ms are one event
        if merged and a - merged[-1][1] < 6:
            merged[-1] = (merged[-1][0], b)
        else:
            merged.append((a, b))
    minlen = 4 if kind == "water" else 6
    merged = [(a, b) for a, b in merged if b - a >= minlen]
    n = len(E)
    peak_abs = np.max(np.abs(x))
    pre, post = (int(0.20 / FR), int(0.15 / FR)) if kind == "doves" else (int(0.25 / FR), int(0.20 / FR))
    found = {}
    for gap in GAPS.get(kind, (0.12,)):
        g = int(gap / FR)
        i = 0
        while i < len(merged):
            j = i
            while j + 1 < len(merged) and merged[j + 1][0] - merged[j][1] < g:
                j += 1
            a, b = merged[i][0], merged[j][1]
            i = j + 1
            if (b - a) * FR > 1.2 or a - pre < 0 or b + post >= n:
                continue
            on = a
            while on > 0 and a - on < 10 and E[on - 1] > floor + 4:
                on -= 1
            off = b
            while off < n - 1 and off - b < 20 and E[off] > floor + 4:
                off += 1
            t0, t1 = max(0.0, on * FR - 0.008), off * FR + 0.02
            dur = t1 - t0
            if dur > 1.2 or dur < (0.04 if kind == "water" else 0.10):
                continue
            if on - pre < 0 or off + post > n:
                continue
            mpre, mpost = E[on - pre:on], E[off:off + post]
            if len(mpost) < post // 2:
                continue
            marg = max(mpre.max(), mpost.max())
            pk = E[a:b].max()
            snr, margin = pk - floor, pk - marg
            bbm = B[a:b].max() - max(B[on - pre:on].max(), B[off:off + post].max())
            oob = db(outb[a:b].sum()) - db(inb[a:b].sum())
            if snr < 22 or margin < 12 or bbm < 10:
                continue
            seg = x[int(t0 * SR):int(t1 * SR)]
            clip = int(peak_abs >= 0.98 and np.sum(np.abs(seg) >= 0.985 * peak_abs) >= 3)
            wa, wb = max(0, int((t0 - 0.5) * SR)), min(len(x), int((t1 + 0.5) * SR))
            fr = x[wa:wb][:(wb - wa) // 640 * 640].reshape(-1, 640)
            dig = float(np.mean(10 * np.log10((fr ** 2).mean(1) + 1e-20) <= -80)) if len(fr) else 1.0
            spec = S[a:b][:, (f >= lo) & (f <= hi)].sum(0)
            fpk = float(f[(f >= lo) & (f <= hi)][np.argmax(spec)])
            score = min(snr, margin + 10, bbm + 12) - max(0.0, oob + 12)
            # the full version: from 0.25 s before the call to the quietest point 3-8 s later
            fs = max(0.0, t0 - 0.25)
            ka, kb = int((fs + 3) / FR), min(n - 1, int((fs + 8) / FR))
            if kb - ka > 10:
                sm = np.convolve(E, np.ones(10) / 10, "same")
                fe = (ka + int(np.argmin(sm[ka:kb]))) * FR
            else:
                fe = n * FR - 0.05
            fp = np.log10(np.add.reduceat(S[a:b].sum(0)[1:], np.linspace(0, NFFT // 2 - 1, 33).astype(int)[:-1])
                          + 1e-12)
            key = (round(t0, 2), round(t1, 2))
            found[key] = dict(t0=round(t0, 3), t1=round(t1, 3), dur=round(dur, 3), snr=round(float(snr), 1),
                              margin=round(float(margin), 1), bb_margin=round(float(bbm), 1),
                              oob=round(float(oob), 1), clip=clip, dig=round(dig, 3), fpk=round(fpk),
                              score=round(float(score), 1), full=[round(fs, 2), round(min(fe, len(x) / SR - 0.05), 2)],
                              fp=[round(float(v), 2) for v in (fp - fp.max())])
    calls = sorted(found.values(), key=lambda c: -c["score"])
    return [c for c in calls if not c["clip"] and c["dig"] == 0][:top]


def tighten(path, t0, t1, kind, band=None):
    """Moves a call's cut in to its loud part: the onset is the first frame from which the sound stays, for 20 ms (10 ms
    for water), within 24 dB of the call's loudest such stretch (20 dB for water), less up to 30 ms while the sound stays within 34 dB; the end is the last frame within 30 dB, plus up to
    60 ms of tail within 40 dB. Faint sounds before the call (which would be heard as a pause) are left out."""
    a = max(0.0, t0 - 0.05)
    p = subprocess.run(["ffmpeg", "-v", "error", "-ss", f"{a:.4f}", "-i", path, "-t", f"{t1 - a + 0.1:.4f}", "-ac", "1",
                        "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True)
    x = np.frombuffer(p.stdout, np.float32).astype(np.float64)
    S = stft_power(x)
    f = np.fft.rfftfreq(NFFT, 1 / SR)
    lo, hi = band or DEFAULT_BAND.get(kind, (300, 8000))
    lo, hi = max(150.0, lo * 0.75), min(15000.0, hi * 1.3)
    E = db(S[:, (f >= lo) & (f <= hi)].sum(1))
    c = NFFT / 2 / SR                                         # a frame's centre, from its start
    i0, i1 = int((t0 - a) / FR), min(len(E), int((t1 - a) / FR) + 1)
    seg = E[i0:i1]
    w = 2 if kind == "water" else 4                           # a click (one or two frames) is not an onset
    sus = np.array([seg[j:j + w].min() for j in range(len(seg))])
    pk = sus.max()
    on = i0 + int(np.argmax(sus >= pk - (20 if kind == "water" else 24)))
    k = 0
    while on > i0 and k < 6 and E[on - 1] > pk - 34:
        on -= 1
        k += 1
    off = min(i1 - 1, i0 + len(seg) - 1 - int(np.argmax(sus[::-1] >= pk - 30)) + w - 1)
    k = 0
    while off < i1 - 1 and k < 12 and E[off + 1] > pk - 40:
        off += 1
        k += 1
    n0 = max(t0, a + on * FR + c - FR - 0.008)
    n1 = min(t1, a + off * FR + c + FR + 0.02)
    return round(n0, 3), round(n1, 3)


def main(lst, out):
    items = json.load(open(lst))
    res = {}
    for k, it in enumerate(items):
        try:
            res[it["id"]] = analyse(it["path"], it["kind"], it.get("band"))
        except Exception as e:  # noqa: BLE001 - a broken file is reported and skipped
            res[it["id"]] = []
            print(it["id"], "error", e, flush=True)
        c = res[it["id"]]
        print(k, it["id"], len(c), c[0]["score"] if c else None, flush=True)
    json.dump(res, open(out, "w"))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
