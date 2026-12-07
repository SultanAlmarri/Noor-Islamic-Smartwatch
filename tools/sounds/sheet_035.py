#!/usr/bin/env python3
"""Contact sheets of spectrograms for reviewing alert-sound candidates by eye (0.35; nothing can be heard here).

Each tile is the proposed full cut with 1 s on either side, 0-12 kHz, darker = quieter (a 70 dB range below the
tile's loudest point), with lines at the cut's start (green), the short version's end (yellow) and the full
version's end (red), and the candidate's name and measurements.

usage: sheet_035.py <screen.json> <out_prefix> [ids...]   (no ids: every candidate whose cut was found)
"""
import json
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, __import__("os").path.dirname(__file__))
from screen_035 import load  # noqa: E402

TW, TH, COLS, ROWS = 760, 190, 2, 8
SR = 24000


def tile(r):
    a = max(0.0, r["start"] - 1.0)
    b = r["full_end"] + 1.0
    x = load(r["path"], SR, maxs=b + 1)[int(a * SR):int(b * SR)]
    win, hop = 512, max(1, int(len(x) / TW))
    n = max(1, (len(x) - win) // hop)
    idx = np.arange(win)[None, :] + hop * np.arange(n)[:, None]
    S = np.abs(np.fft.rfft(x[idx] * np.hanning(win)[None, :], axis=1)).T ** 2
    D = 10 * np.log10(S + 1e-14)
    D = np.clip((D - (D.max() - 70)) / 70, 0, 1)
    img = Image.fromarray((255 * D[::-1]).astype(np.uint8)).resize((TW, TH - 30))
    img = img.convert("RGB")
    t = Image.new("RGB", (TW, TH), (20, 20, 20))
    t.paste(img, (0, 30))
    d = ImageDraw.Draw(t)
    span = b - a
    for v, col in ((r["start"], (0, 255, 0)), (r["short_end"], (255, 220, 0)), (r["full_end"], (255, 40, 40))):
        px = int((v - a) / span * TW)
        d.line([(px, 30), (px, TH)], fill=col, width=2)
    label = (f"{r['id'][:70]}  [{r['kind']}]\n snr {r.get('snr')} call {r.get('call_level', r.get('steadiness_db'))} "
             f"n {r.get('calls_full', '')} {r['start']}-{r['short_end']}-{r['full_end']} s "
             f"intr {r.get('intrusion_win', r.get('spikes'))} clip {r.get('clip_runs')} band {r.get('band')}")
    d.text((4, 2), label, fill=(255, 255, 255))
    return t


def main(screen, prefix, ids):
    res = json.load(open(screen))
    rs = [res[i] for i in ids] if ids else [r for r in res.values() if r.get("cut_ok")]
    per = COLS * ROWS
    for s in range(0, len(rs), per):
        sheet = Image.new("RGB", (COLS * TW, ROWS * TH), (0, 0, 0))
        for k, r in enumerate(rs[s:s + per]):
            try:
                sheet.paste(tile(r), ((k % COLS) * TW, (k // COLS) * TH))
            except Exception as e:  # keep going
                print(r["id"], e)
        sheet.save(f"{prefix}_{s // per:02d}.jpg", quality=80)
        print(f"{prefix}_{s // per:02d}.jpg")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3:])
