#!/usr/bin/env python3
"""
(16 December 2026) Where each phrase of a bundled Adhan begins, and where the muezzin's voice in it ends: the end of
his voice, not the end of the echo after it. The ringing screen shows "Say" (what the listener says after him, Sahih
Muslim 385) from that end (`AdhanSay` in RingAdhanWords.kt), so an end read at the echo's foot would bring the reply
late, and one read inside the phrase would bring it while he is still singing (the owner, 16 December 2026: "after he's
finished saying it, that's when the person hearing the adhan says it").

    python tools/sounds/phrase_bounds.py [repo_root] [--anchors=<git rev>] [--write] [--plots=<dir>] [--only=<name>]

Which breath is which phrase comes from the .phr files (`phrases.py` and the hand-checked ones; adhan_dubai_fajr's from
16 December 2026, docs/SOUNDS.md); this measures each breath's bounds again, finer, in the very file that plays. The
breaths it starts from (its anchors) are the .phr files as they are, or as they were at --anchors (the files in the
repository were made with --anchors=ca846114, the .phr files of 15 December 2026, read again with `git show`), so a
second run gives the same result.

How (the file decoded to mono at 8 kHz by ffmpeg, band-passed 150-3500 Hz, its loudness every 10 ms, RMS in dB, eased
over 50 ms; each breath's own loud level is the 90th percentile of its frames):
- START: the frame of the steepest rise within 0.4 s of the anchor's start: the mean of the 50 ms from it less the
  loudest level in the half second before it (never before the last breath's end).
- END, two readings:
  - THRESHOLD (the one used): the last run of at least 150 ms, before the next breath (less 0.15 s), within 12 dB of the
    breath's loud level, or within 6 dB of the pause's median where the pause itself is loud (a steady noise floor:
    Egypt's Fajr and parts of Makkah's Fajr have pauses only 14-15 dB under the voice).
  - CLIFF (the cross-check): the frame where the level falls most for good: the mean of the 50 ms before it less the
    loudest level anywhere after it until the next breath (a dip inside a phrase, after which he sings on, is no cliff).
  Where the two differ by more than 0.4 s (25 of the 143 ends), the end was decided by looking at the spectrogram there
  (`ffmpeg showspectrumpic`, 0-4 kHz, the voice's harmonics against the echo's smear): [HAND] says which reading is the
  end of the voice, and why. Everywhere else the two agree within 0.4 s and the threshold's reading stands.
The structure is checked again on the new bounds ([check]): every pause between breaths longer than every dip left
inside a breath, and each pause's depth. With --write the .phr files are written again (the same breaths, the same
words, new bounds). With --plots, a picture of each file's loudness with the anchors (blue) and the new bounds (green
start, red end), 30 s a row.
"""
import math
import os
import struct
import subprocess
import sys

HZ = 8000
FRAME = 0.01
END_DB = 12.0
FLOOR_DB = 6.0   # where the pause itself is loud: this far above its median
RUN = 15         # frames (150 ms): a run of voice, not a bump of noise
START_WIN = 0.4  # s either side of the anchor's start where the voice may begin

# The ends decided on the spectrogram, (file, breath from 0) -> "cliff" or "threshold" (the threshold's is the default;
# listed only where the two readings differ by more than 0.4 s). Seen 16 December 2026:
HAND = {
    # Al-Quds: each takbir breath ends in a short low "-bar" after the long note (the same in all three, so his voice,
    # not an echo); the threshold stops before it.
    ("adhan_alquds", 0): "cliff", ("adhan_alquds", 1): "cliff", ("adhan_alquds", 10): "cliff",
    ("adhan_alquds_short", 0): "cliff", ("adhan_alquds_fajr", 12): "cliff",
    # Al-Quds: the harmonics carry on, quieter, to the cliff (a soft end of the phrase, not the echo's smear).
    ("adhan_alquds", 7): "cliff", ("adhan_alquds_fajr", 2): "cliff", ("adhan_alquds_fajr", 13): "cliff",
    # Dubai: a voiced syllable after the threshold's end (formants), then the cliff.
    ("adhan_dubai", 7): "cliff", ("adhan_dubai", 8): "cliff",
    # Dubai's Fajr opening: its cliff is the file's own fade-out at its end; the whole recording (the same audio, 0.02 s
    # apart) falls smoothly from 10.3 s, an echo: the threshold's end, as in the whole one.
    ("adhan_dubai_fajr_short", 0): "threshold",
    # Dubai S2: the low band carries on past the cliff to the threshold's end (the later of the two kept).
    ("adhan_dubai", 4): "threshold",
    # Egypt: the harmonics fade on to the cliff.
    ("adhan_egypt", 4): "cliff", ("adhan_egypt", 5): "cliff",
    # Egypt's Fajr: a sharp cliff into a loud noise floor; the threshold's end lies in the noise.
    ("adhan_egypt_fajr", 8): "cliff",
    # Madinah: the voice's harmonics stop at the threshold's end; after it only the mosque's long echo (a smear), whose
    # own fall makes a later cliff.
    ("adhan_madinah", 6): "threshold", ("adhan_madinah", 11): "threshold",
    # Madinah's closing takbirs: the low voice with its consonants goes on past the cliff to the threshold's end.
    ("adhan_madinah", 10): "threshold",
    # Madinah's Fajr, the first breath: the voice stops sharply at the cliff; after it the echo.
    ("adhan_madinah_fajr", 0): "cliff", ("adhan_madinah_fajr_short", 0): "cliff",
    # Makkah's Fajr, the second shahada: after a dip he sings on (the same spectrum) to the threshold's end.
    ("adhan_makkah_fajr", 3): "threshold",
    # Dubai's Fajr (a steady drone under the whole recording): the voice's lowest harmonic fades out between the two
    # readings, which cannot be told apart for certain; the later of the two is kept, so the reply never comes early.
    ("adhan_dubai_fajr", 2): "cliff", ("adhan_dubai_fajr", 3): "threshold", ("adhan_dubai_fajr", 10): "cliff",
    ("adhan_dubai_fajr", 14): "threshold",
}

# A file that had no .phr before 16 December 2026: its breaths as first found (the voiced runs within 12 dB of its loud
# level, 95th percentile, pauses under 0.4 s joined, runs under 0.25 s dropped), each named from the Adhan's order
# and checked by a speech recogniser breath by breath (docs/SOUNDS.md, "Where each phrase ends").
SEEDS = {
    "adhan_dubai_fajr": """160 10250 T+T
11910 21260 T+T
22790 33740 S1
34540 45850 S1
46870 58150 S2
59150 68860 S2
70370 81830 H1
82910 93320 H1
96390 107170 H2
109240 119430 H2
124200 134390 F
136500 146990 F
149290 157120 T
158310 167010 T
168490 180970 L
""",
}


def pcm(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-af", "highpass=f=150,lowpass=f=3500", "-ac", "1",
                          "-ar", str(HZ), "-f", "s16le", "-"], check=True, capture_output=True).stdout
    n = len(raw) // 2
    return struct.unpack("<%dh" % n, raw[:n * 2])


def loudness(s):
    step = int(HZ * FRAME)
    out = []
    for i in range(0, len(s) - step + 1, step):
        fr = s[i:i + step]
        ms = sum(x * x for x in fr) / len(fr)
        out.append(10.0 * math.log10(ms / 32768.0 ** 2) if ms > 0 else -120.0)
    return out


def pct(xs, p):
    xs = sorted(xs)
    return xs[int(p * (len(xs) - 1))]


def parse_phr(text):
    out = []
    for line in text.splitlines():
        if line.strip():
            a, b, u = line.split()
            out.append((int(a), int(b), u))
    return out


def smooth(db, k=3):
    """Each frame the mean of itself and its neighbours ([k] on each side)."""
    n = len(db)
    return [sum(db[max(0, i - k):min(n, i + k + 1)]) / (min(n, i + k + 1) - max(0, i - k)) for i in range(n)]


def refine(db, breaths, length_ms, name=""):
    """[(start_ms, end_ms, units, loud_db, threshold_end_ms, cliff_end_ms)] for each breath (see the note above)."""
    L = smooth(db, 2)
    n = len(L)
    f = lambda ms: int(ms / 1000 / FRAME)
    out = []
    for k, (a, b, u) in enumerate(breaths):
        nxt = f(breaths[k + 1][0]) if k + 1 < len(breaths) else n
        prev_end = f(out[-1][1]) if out else 0
        loud = pct(db[f(a):min(n, f(b)) + 1], 0.90)
        # Start.
        best, st = -1e9, f(a)
        for i in range(max(prev_end + 10, f(a) - int(START_WIN / FRAME), 1), min(n - 5, f(a) + int(START_WIN / FRAME))):
            before = L[max(prev_end + 2, i - 50, 0):i - 1] or [L[i - 1]]
            score = sum(L[i:i + 5]) / 5 - max(before)
            if score > best:
                best, st = score, i
        # End: the threshold's reading.
        stop = (nxt - int(0.15 / FRAME)) if k + 1 < len(breaths) else n
        pause = L[min(f(b), stop - 1):stop]
        thr = loud - END_DB
        if len(pause) >= 30:
            thr = max(thr, pct(pause, 0.5) + FLOOR_DB)
        en, run = st, 0
        for i in range(stop - 1, st, -1):
            run = run + 1 if L[i] >= thr else 0
            if run >= RUN:
                en = i + RUN
                break
        # The cliff's.
        hi = min(stop - int(0.35 / FRAME), max(f(b), en) + int(0.5 / FRAME))
        best, cl = -1e9, en
        for i in range(st + int(0.5 / FRAME), hi):
            score = sum(L[i - 5:i]) / 5 - max(L[i + 2:stop])
            if score > best:
                best, cl = score, i
        te, ce = min(length_ms, round(en * FRAME * 1000)), min(length_ms, round(cl * FRAME * 1000))
        end = ce if HAND.get((name, k)) == "cliff" else te
        out.append((round(st * FRAME * 1000), end, u, loud, te, ce))
    return out


def check(db, bounds):
    """What the pauses and the breaths say: [(text, ok)]."""
    notes = []
    # The deepest and longest dip inside each breath, against the pauses between breaths.
    inner = []
    for a, b, u, loud, *_ in bounds:
        i0, i1 = int(a / 1000 / FRAME), int(b / 1000 / FRAME)
        run = best = 0
        for i in range(i0, i1):
            run = run + 1 if db[i] < loud - END_DB else 0
            best = max(best, run)
        inner.append(best * FRAME)
    gaps = [(bounds[k + 1][0] - bounds[k][1]) / 1000 for k in range(len(bounds) - 1)]
    if gaps:
        notes.append(("shortest pause between breaths %.2f s, longest quiet inside a breath %.2f s" % (min(gaps), max(inner)),
                      min(gaps) > max(inner)))
    # Each pause: how quiet, below the breaths on either side.
    for k, g in enumerate(gaps):
        e, s = bounds[k][1], bounds[k + 1][0]
        mid = db[int(e / 1000 / FRAME):int(s / 1000 / FRAME)]
        if mid:
            q = pct(mid, 0.5)
            ref = min(bounds[k][3], bounds[k + 1][3])
            if ref - q < 15:
                notes.append(("pause %d (%.2f-%.2f s) only %.1f dB under the voice" % (k + 1, e / 1000, s / 1000, ref - q), False))
    # Pairs: the same words to the same tune.
    by = {}
    for a, b, u, loud, *_ in bounds:
        by.setdefault(u, []).append((b - a) / 1000)
    for u, ds in by.items():
        if len(ds) == 2 and u != "T":
            r = max(ds) / min(ds)
            notes.append(("%s twice: %.1f s and %.1f s (x%.2f)" % (u, ds[0], ds[1], r), True))
    return notes


def plot(db, old, new, path, title_rows=30.0):
    """Rows of 30 s, 50 px a second; loudness -70..0 dB; old bounds blue, new start green, new end red."""
    secs = len(db) * FRAME
    rows = int(math.ceil(secs / title_rows))
    W, H = int(title_rows * 50), 140
    img = bytearray(W * H * rows * 3)

    def px(x, y, c):
        if 0 <= x < W and 0 <= y < H * rows:
            o = (y * W + x) * 3
            img[o:o + 3] = bytes(c)
    for i, d in enumerate(db):
        t = i * FRAME
        r, x = int(t // title_rows), int((t % title_rows) * 50)
        h = int(max(0.0, min(1.0, (d + 70) / 70)) * (H - 20))
        for y in range(H - 10 - h, H - 10):
            px(x, r * H + y, (170, 170, 170))
    for (a, b, *_), color_a, color_b, y0, y1 in [(o, (60, 90, 255), (60, 90, 255), 0, 60) for o in old] + \
                                                  [(n, (0, 200, 0), (230, 0, 0), 60, 130) for n in new]:
        for t, c in ((a / 1000, color_a), (b / 1000, color_b)):
            r, x = int(t // title_rows), int((t % title_rows) * 50)
            for y in range(y0, y1):
                px(x, r * H + y, c)
    for r in range(rows):
        for x in range(W):
            px(x, r * H + H - 1, (0, 0, 0))
        for s in range(0, int(title_rows) + 1):
            for y in range(H - 10, H):
                px(s * 50, r * H + y, (0, 0, 0) if s % 5 else (255, 0, 255))
    ppm = path + ".ppm"
    with open(ppm, "wb") as f:
        f.write(b"P6 %d %d 255\n" % (W, H * rows))
        f.write(img)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", ppm, path], check=True)
    os.remove(ppm)


def anchors(root, assets, name, rev):
    """The breaths to start from: the .phr file as it is, or as it was at git [rev] (None: it had none)."""
    rel = "app/src/main/assets/voice/%s.phr" % name
    if rev:
        r = subprocess.run(["git", "-C", root, "show", "%s:%s" % (rev, rel)], capture_output=True)
        if r.returncode == 0:
            return parse_phr(r.stdout.decode("ascii"))
        if name in SEEDS:
            return parse_phr(SEEDS[name])
    path = os.path.join(assets, "voice", name + ".phr")
    return parse_phr(open(path, encoding="ascii").read()) if os.path.exists(path) else None


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    opts = dict(a[2:].split("=", 1) if "=" in a else (a[2:], "1") for a in sys.argv[1:] if a.startswith("--"))
    root = args[0] if args else os.path.join(os.path.dirname(__file__), "..", "..")
    assets = os.path.join(root, "app/src/main/assets")
    names = sorted(f[:-4] for f in os.listdir(os.path.join(assets, "voice")) if f.endswith(".phr"))
    if "only" in opts:
        names = [n for n in names if n == opts["only"]]
    for name in names:
        snd = os.path.join(assets, "sounds", name + ".ogg")
        db = loudness(pcm(snd))
        length_ms = round(len(db) * FRAME * 1000)
        old = anchors(root, assets, name, opts.get("anchors"))
        new = refine(db, old, length_ms, name)
        print("== %s (%.2f s)" % (name, length_ms / 1000))
        print("   %-6s %8s %8s   %8s %8s   %8s %8s" % ("units", "start", "end", "anchor", "anchor", "thresh.", "cliff"))
        for (a, b, u), (na, nb, _, loud, te, ce) in zip(old, new):
            hand = HAND.get((name, len([1 for x in new if x[0] < na])))
            print("   %-6s %8.2f %8.2f   %8.2f %8.2f   %8.2f %8.2f%s" % (u, na / 1000, nb / 1000, a / 1000, b / 1000, te / 1000, ce / 1000,
                  ("  (spectrogram: %s)" % hand) if hand else ("  <-- differ" if abs(te - ce) > 400 else "")))
        for text, ok in check(db, new):
            print("   %s %s" % ("ok " if ok else "!! ", text))
        if "plots" in opts:
            os.makedirs(opts["plots"], exist_ok=True)
            plot(db, old, new, os.path.join(opts["plots"], name + ".png"))
        if "write" in opts:
            with open(os.path.join(assets, "voice", name + ".phr"), "w", encoding="ascii", newline="\n") as w:
                for a, b, u, *_ in new:
                    w.write("%d %d %s\n" % (a, b, u))


if __name__ == "__main__":
    main()
