#!/usr/bin/env python3
"""Renders the single calls chosen for 0.35's fourth sound page, and writes the page (0.35).

The owner (8 December 2026): each short version is ONE natural call, under a second if possible, never over 1.2 s
(a chirp, a "cuck-oo"). calls_035.py finds the calls; this script renders them:

  short version  the call itself, from 8 ms before its onset to 20 ms after its end (calls_035.py's cut, moved in to
                 the call's loud part by calls_035.tighten, so that nothing faint is heard before it): mono, high-
                 pass, an 8 ms raised-cosine fade in and 15 ms out, then one gain: the call's own loudness (BS.1770
                 K-weighted mean square over the part of the call within 20 dB of its loudest 50 ms) to -15 LUFS, or
                 less if its true peak (4x oversampled) would pass -1.5 dBTP; no limiter, so the call's shape is
                 untouched. The MP3 (and the OGG kept for the app) are decoded again and their true peak checked
                 against -1.0 dBTP; if over, the gain is lowered and the file written again.
  full version   3-8 s of the same recording around the call, as the earlier pages (build_library.render: -17 LUFS,
                 a gentle limiter only if a peak would pass -1.5 dBTP).

On the page the Listen view plays each short version twice with 0.6 s between, as an alert would.

usage: build_calls_035.py <selection.json> <ogg_dir> <page_dir> [<storage_key>]
  <ogg_dir>/candidates.json    every call's source, author, licence, cut and measured levels (the audio stays out of
                               the repository: *.ogg is ignored there)
"""
import json
import os
import subprocess
import sys

import numpy as np
from scipy.io import wavfile
from scipy.signal import lfilter, resample_poly

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_candidates_035 as page  # noqa: E402
from build_library import render  # noqa: E402

SR = 44100
CALL_LUFS = -15.0
CEIL = -1.5          # dBTP aimed at before encoding
LIMIT = -1.0         # dBTP the encoded files must not pass
GROUPS = [
    ("birds", "Birds", "طيور"),
    ("doves", "Doves and pigeons", "حمام ويمام"),
    ("roosters", "Roosters", "ديكة"),
    ("night", "Owls and night", "البوم والليل"),
    ("water", "Water", "ماء"),
]
page.SHORT["night"] = "Owls & night"
page.SEARCH_KIND["night"] = "owls, crickets and frogs"


def biquad(kind, fc, q, gain_db=0.0, fs=SR):
    a_ = 10 ** (gain_db / 40)
    w = 2 * np.pi * fc / fs
    al = np.sin(w) / (2 * q)
    c = np.cos(w)
    if kind == "shelf":
        b = [a_ * ((a_ + 1) + (a_ - 1) * c + 2 * np.sqrt(a_) * al), -2 * a_ * ((a_ - 1) + (a_ + 1) * c),
             a_ * ((a_ + 1) + (a_ - 1) * c - 2 * np.sqrt(a_) * al)]
        a = [(a_ + 1) - (a_ - 1) * c + 2 * np.sqrt(a_) * al, 2 * ((a_ - 1) - (a_ + 1) * c),
             (a_ + 1) - (a_ - 1) * c - 2 * np.sqrt(a_) * al]
    else:  # high-pass
        b = [(1 + c) / 2, -(1 + c), (1 + c) / 2]
        a = [1 + al, -2 * c, 1 - al]
    return np.array(b) / a[0], np.array(a) / a[0]


def call_lufs(x):
    """BS.1770 K-weighting, mean square over the 50 ms windows within 20 dB of the loudest one."""
    for b, a in (biquad("shelf", 1500, 1 / np.sqrt(2), 4.0), biquad("hp", 38, 0.5)):
        x = lfilter(b, a, x)
    n = int(0.05 * SR)
    hop = n // 2
    if len(x) <= n:
        ms = [np.mean(x ** 2)]
    else:
        ms = [np.mean(x[i:i + n] ** 2) for i in range(0, len(x) - n + 1, hop)]
    ms = np.array(ms)
    act = ms[ms >= ms.max() * 10 ** (-20 / 10)]
    return -0.691 + 10 * np.log10(act.mean() + 1e-20)


def true_peak(x):
    return 20 * np.log10(np.max(np.abs(resample_poly(x, 4, 1))) + 1e-12)


def decode(path):
    p = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                       capture_output=True, check=True)
    return np.frombuffer(p.stdout, np.float32).astype(np.float64)


def render_call(src, t0, t1, hp, mp3_out, ogg_out, kbps=128):
    p = subprocess.run(["ffmpeg", "-v", "error", "-ss", f"{max(0.0, t0 - 0.2):.4f}", "-i", src, "-t",
                        f"{t1 - t0 + 0.4:.4f}", "-ac", "1", "-ar", str(SR), "-af", f"highpass=f={hp}:poles=2",
                        "-f", "f32le", "-"], capture_output=True, check=True)
    y = np.frombuffer(p.stdout, np.float32).astype(np.float64)
    a = int(round((t0 - max(0.0, t0 - 0.2)) * SR))            # the filter settles in the 0.2 s before the cut
    x = y[a:a + int(round((t1 - t0) * SR))].copy()
    fi, fo = int(0.008 * SR), int(0.015 * SR)
    x[:fi] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(fi) / fi)
    x[-fo:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(fo) / fo)
    loud, tp = call_lufs(x), true_peak(x)
    gain = min(CALL_LUFS - loud, CEIL - tp)
    for _ in range(4):
        z = x * 10 ** (gain / 20)
        wav = mp3_out + ".wav"
        wavfile.write(wav, SR, (np.clip(z, -1, 1) * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libmp3lame", "-b:a", f"{kbps}k",
                        mp3_out], check=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        "-map_metadata", "-1", ogg_out], check=True)
        os.remove(wav)
        tps = max(true_peak(decode(mp3_out)), true_peak(decode(ogg_out)))
        if tps <= LIMIT:
            break
        gain -= tps - LIMIT + 0.2
    return dict(call_lufs=round(float(call_lufs(z)), 1), true_peak=round(float(tps), 2),
                gain_db=round(float(gain), 1), peak_bound=bool(CEIL - tp < CALL_LUFS - loud))


def main(sel_path, ogg_dir, page_dir, key="minhad-sound-picks-035-v4"):
    sel = json.load(open(sel_path, encoding="utf-8"))
    os.makedirs(ogg_dir, exist_ok=True)
    os.makedirs(os.path.join(page_dir, "a"), exist_ok=True)
    order = {g[0]: i for i, g in enumerate(GROUPS)}
    sel.sort(key=lambda c: (order[c["group"]], c.get("order", 0)))
    records = []
    for n, c in enumerate(sel, 1):
        base = f"{n:03d}_{page.slug(c['name'])}"
        so, fo_ = os.path.join(ogg_dir, base + "_short.ogg"), os.path.join(ogg_dir, base + ".ogg")
        sm = render_call(c["src"], c["t0"], c["t1"], c["highpass"], os.path.join(page_dir, "a", f"{n:03d}_short.mp3"),
                         so)
        fa, fb = c["full"]
        _, lim = render(c["src"], fa, fb, fo_, 0.05, 0.3, c["highpass"], 5, page.FX_LUFS, page.FX_TRUE_PEAK,
                        limit=True)
        page.mp3(fo_, os.path.join(page_dir, "a", f"{n:03d}_full.mp3"), 96)
        li, lt = page.measured(fo_)
        rec = dict(num=n, file=base, **{k: v for k, v in c.items() if k != "src"}, src_file=os.path.basename(c["src"]),
                   short_s=round(c["t1"] - c["t0"], 2), full_s=round(page.dur(fo_), 2),
                   measured=dict(short=sm, full_lufs=li, full_tp=lt, full_limited=bool(lim)))
        rec["changes"] = (f"short version {c['t0']:.3f}-{c['t1']:.3f} s of the original (one call), 8 ms fade-in, "
                          f"15 ms fade-out, {c['highpass']} Hz high-pass, call loudness to {CALL_LUFS:.0f} LUFS or "
                          f"less (true peak at most {LIMIT} dBTP); full version {fa:.2f}-{fb:.2f} s, loudness to "
                          f"{page.FX_LUFS:.0f} LUFS")
        records.append(rec)
        print(f"#{n} {c['name']}: short {rec['short_s']} s ({sm['call_lufs']} LUFS, {sm['true_peak']} dBTP"
              f"{', peak-bound' if sm['peak_bound'] else ''}), full {rec['full_s']} s ({li:.1f} LUFS, {lt:.1f} dBTP)",
              flush=True)
    json.dump(records, open(os.path.join(ogg_dir, "candidates.json"), "w", encoding="utf-8"), ensure_ascii=False,
              indent=1)
    page.write_page(records, page_dir, key, groups_def=GROUPS, repeat=2, gap_ms=600,
                    lead="Each sound is one short call, played twice as an alert would.",
                    each="each one short call under 1.2 s (played twice, as an alert) with a few seconds more as "
                         "the full version")


if __name__ == "__main__":
    main(*sys.argv[1:5])
