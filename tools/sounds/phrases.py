#!/usr/bin/env python3
"""
(0.37) Where each phrase of a bundled Adhan begins and ends, for the ringing screen's live words: each phrase of the
call appears as the muezzin says it.

    python3 tools/sounds/phrases.py [repo_root] [--report]

Reads every Adhan in app/src/main/assets/sounds/library.json (each whole and each opening), exactly the file that
plays, and writes app/src/main/assets/voice/<name>.phr next to its .env. A file whose phrases cannot be found with
confidence gets no .phr at all, and the screen shows no words with it: never wrong words.

How:
- The file decoded to mono at 8 kHz (ffmpeg); the loudness of each 50 ms of the voice band (RMS in dB, after a
  250-2500 Hz band-pass, so rumble and hiss do not count), against the file's own loud phrases (its 95th percentile).
- Voiced: within VOICED_DB of that. Runs of voice closer than JOIN_S are one (a breath inside a phrase, an echo's dip).
- The pauses between runs are the candidates for the breaks between phrases. The Adhan's structure is known; for
  each count of breaths it can be sung in, the longest pauses are taken as the breaks, and kept only if they are
  clearly longer than every pause left inside a phrase (CLEAR times, and at least MIN_BREAK_S).

The structure (Sunni, as the library's Adhans are), in the units the screen shows ("T" one takbir):
  T T T T  S1 S1  S2 S2  H1 H1  H2 H2  [F F]  T T  L          15 units (17 at Fajr, F: as-salatu khayrun min an-nawm)
The takbirs may be sung one to a breath or two to a breath: the opening four as 4 or 2 breaths, the closing two as 2
or 1. Every other phrase is one breath. So the whole call is 12-15 breaths (14-17 at Fajr); the opening (the first
two takbirs only) 1 or 2.
Where one count of breaths could be read two ways (Fajr: 15 is 4+...+1 or 2+...+2), the file is not given words.

The format, text: one line per breath, "<start ms> <end ms> <units>", units the codes above joined by "+" ("T+T").
Nothing is recorded or listened to on the phone: this runs here, once, on files already in the repository.

Checked by hand (11 December 2026): five files this finder cannot read (reverb, or a steady noise floor, so that the
pauses never go quiet) were segmented from where each breath begins (a sudden rise in loudness) and each kept only where
three independent checks agreed: one count of breaks fits the structure with a clear margin over every dip inside a
phrase; every break is a visible gap on a spectrogram; and the muezzin's repeated melodies (the same words sung to the
same tune: the opening and closing takbirs, the two halves of each pair, the last F and L) match the labels, which a
reading shifted by one phrase would not. Their .phr files are kept as they are ([HAND_CHECKED]); this script does not
remove them. adhan_dubai_fajr fitted two readings (its own non-Fajr recording disagreed with the likelier one): it has
no words.

(16 December 2026) Do not run this to remake the .phr files: it would undo what follows. Its ends were read 24 dB
down, in the echo, and the screen's "Say" now comes when the muezzin's voice ends, so tools/sounds/phrase_bounds.py
read every start and end again from these breaths (with --anchors=ca846114) and wrote the .phr files the app uses;
adhan_dubai_fajr got its words then, from a speech recogniser run on each breath (docs/SOUNDS.md, "Where each phrase
is"). This script stays as the record of how the breaths were first found.
"""
import json
import math
import os
import struct
import subprocess
import sys

DECODE_HZ = 8000
FRAME_S = 0.05
VOICED_DB = 24.0
JOIN_S = 0.30
MIN_BREAK_S = 0.55
CLEAR = 1.35
MIN_PHRASE_S = 0.6
# Segmented and checked by hand (see above): kept whatever this finder makes of them.
HAND_CHECKED = {"adhan_egypt", "adhan_egypt_fajr", "adhan_makkah_fajr", "adhan_madinah_fajr", "adhan_dubai"}


def pcm(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-af", "highpass=f=250,lowpass=f=2500", "-ac", "1",
                          "-ar", str(DECODE_HZ), "-f", "s16le", "-"], check=True, capture_output=True).stdout
    n = len(raw) // 2
    return struct.unpack("<%dh" % n, raw[:n * 2])


def loudness(samples):
    step = int(DECODE_HZ * FRAME_S)
    out = []
    for i in range(0, len(samples) - step + 1, step):
        fr = samples[i:i + step]
        ms = sum(s * s for s in fr) / len(fr)
        out.append(10.0 * math.log10(ms / (32768.0 ** 2)) if ms > 0 else -120.0)
    return out


def runs(db):
    """The voiced runs, [(start_s, end_s)], with short dips inside a phrase joined."""
    loud = sorted(db)[int(0.95 * (len(db) - 1))]
    on = [d >= loud - VOICED_DB for d in db]
    rs, start = [], None
    for i, v in enumerate(on + [False]):
        if v and start is None:
            start = i
        elif not v and start is not None:
            rs.append([start * FRAME_S, i * FRAME_S]); start = None
    joined = []
    for r in rs:
        if joined and r[0] - joined[-1][1] < JOIN_S:
            joined[-1][1] = r[1]
        else:
            joined.append(r)
    # (A click or a breath alone is not a phrase.)
    return [r for r in joined if r[1] - r[0] >= 0.25]


def layouts(fajr, opening):
    """Each way the call can be sung: a list of breaths, each the units it holds."""
    if opening:
        return [[["T", "T"]], [["T"], ["T"]]]
    out = []
    for first in (4, 2):
        for last in (2, 1):
            b = [["T"]] * 4 if first == 4 else [["T", "T"], ["T", "T"]]
            b = b + [["S1"], ["S1"], ["S2"], ["S2"], ["H1"], ["H1"], ["H2"], ["H2"]]
            if fajr:
                b = b + [["F"], ["F"]]
            b = b + ([["T"], ["T"]] if last == 2 else [["T", "T"]]) + [["L"]]
            out.append(b)
    return out


def find(rs, fajr, opening):
    """(breaths, why): the breaths [(start, end, units)] if the call's structure is found with confidence."""
    if not rs:
        return None, "no voice"
    gaps = [(rs[i + 1][0] - rs[i][1], i) for i in range(len(rs) - 1)]
    best = None
    by_count = {}
    for lay in layouts(fajr, opening):
        by_count.setdefault(len(lay), []).append(lay)
    tried = []
    for n, lays in sorted(by_count.items()):
        if len(lays) > 1:
            tried.append("%d breaths: ambiguous" % n)
            continue
        if n - 1 > len(gaps):
            tried.append("%d breaths: only %d runs" % (n, len(rs)))
            continue
        chosen = sorted(gaps, reverse=True)[:n - 1]
        rest = sorted(gaps, reverse=True)[n - 1:]
        shortest = min((g for g, _ in chosen), default=99.0)
        longest_left = max((g for g, _ in rest), default=0.0)
        ratio = shortest / max(longest_left, 0.05)
        cut = sorted(i for _, i in chosen)
        bounds, s = [], 0
        for i in cut + [len(rs) - 1]:
            bounds.append((rs[s][0], rs[i][1])); s = i + 1
        short = min(e - b for b, e in bounds)
        ok = shortest >= MIN_BREAK_S and ratio >= CLEAR and short >= MIN_PHRASE_S
        tried.append("%d breaths: shortest break %.2f s, longest pause kept inside %.2f s (x%.2f), shortest phrase %.2f s%s"
                     % (n, shortest, longest_left, ratio, short, "" if ok else " -> no"))
        if ok and (best is None or ratio > best[0]):
            best = (ratio, [(b, e, u) for (b, e), u in zip(bounds, lays[0])])
    if best is None:
        return None, "; ".join(tried)
    # (Two clear readings of one file would be one too many: only the clearest is kept, and only if it stands out.)
    return best[1], "; ".join(tried)


def analyse(path, fajr, opening):
    return find(runs(loudness(pcm(path))), fajr, opening)


def write_all(root, report=False):
    phone = os.path.join(root, "app/src/main/assets")
    lib = json.load(open(os.path.join(phone, "sounds/library.json"), encoding="utf-8"))
    out_dir = os.path.join(phone, "voice")
    results = []
    for e in lib["sounds"]:
        if e.get("kind") != "adhan":
            continue
        fajr = "fajr" in e["id"]
        for f, opening in [(e["file"], False)] + ([(e["short"]["file"], True)] if e.get("short") else []):
            name = os.path.splitext(os.path.basename(f))[0]
            breaths, why = analyse(os.path.join(phone, f), fajr, opening)
            target = os.path.join(out_dir, name + ".phr")
            if name in HAND_CHECKED and os.path.exists(target):
                results.append((name, [l for l in open(target, encoding="ascii").read().splitlines() if l.strip()], "checked by hand"))
                continue
            if breaths:
                with open(target, "w", encoding="ascii", newline="\n") as w:
                    for b, e2, u in breaths:
                        w.write("%d %d %s\n" % (round(b * 1000), round(e2 * 1000), "+".join(u)))
            elif os.path.exists(target):
                os.remove(target)
            results.append((name, breaths, why))
    if report:
        ok = sum(1 for r in results if r[1])
        for name, breaths, why in results:
            print("%-28s %s" % (name, ("%d breaths" % len(breaths)) if breaths else "NOT VALIDATED"))
            print("    " + why)
        print("%d of %d validated" % (ok, len(results)))
    return results


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    write_all(args[0] if args else os.path.join(os.path.dirname(__file__), "..", ".."), report="--report" in sys.argv)
