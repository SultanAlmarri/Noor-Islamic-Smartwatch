#!/usr/bin/env python3
"""
The muezzin's voice as light (0.35): a loudness envelope for each Adhan the phone bundles, read by the ringing screen,
which lets its light swell with each phrase of the call and settle in the pauses between them.

    python3 tools/sounds/envelope.py [repo_root]

Reads every Adhan in app/src/main/assets/sounds/library.json (each whole and each opening), exactly the file that
plays, and writes app/src/main/assets/voice/<name>.env next to nothing else. Run by build_library.py after it writes
the sounds, so an envelope always belongs to the file beside it (VoiceEnvelopeTest checks each one's length against
the file's).

How: the file decoded to mono at 8 kHz (ffmpeg); the loudness of each 50 ms (RMS, in dB); set against the file's own
loud phrases (0 at 20 dB under its 95th percentile, 1 at it and above), so a quiet recording swells as fully as a
loud one; then eased as a light is, quickly up (80 ms) and slowly down (450 ms), so the light follows phrases rather
than syllables and never flickers.

The format: the four bytes "ENV1", one byte for the values a second (20), then one byte a value (0..255).
Nothing is recorded or listened to on the phone: this runs here, once, on files already in the repository.
"""
import json
import math
import os
import subprocess
import sys

RATE = 20          # values a second
DECODE_HZ = 8000   # enough for a voice's loudness
RANGE_DB = 20.0   # (30 left the reverberant recordings, Egypt's, almost without pauses)
ATTACK_S = 0.08
RELEASE_S = 0.45
MAGIC = b"ENV1"


def pcm(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(DECODE_HZ), "-f", "s16le", "-"],
                         check=True, capture_output=True).stdout
    n = len(raw) // 2
    import struct
    return struct.unpack("<%dh" % n, raw[:n * 2])


def envelope(samples):
    step = DECODE_HZ // RATE
    dbs = []
    for i in range(0, len(samples), step):
        frame = samples[i:i + step]
        if not frame:
            break
        ms = sum(s * s for s in frame) / len(frame)
        dbs.append(10.0 * math.log10(ms / (32768.0 ** 2)) if ms > 0 else -120.0)
    loud = sorted(dbs)[int(0.95 * (len(dbs) - 1))] if dbs else 0.0
    floor = loud - RANGE_DB
    up = 1.0 - math.exp(-1.0 / (ATTACK_S * RATE))
    down = 1.0 - math.exp(-1.0 / (RELEASE_S * RATE))
    out, v = [], 0.0
    for d in dbs:
        target = min(1.0, max(0.0, (d - floor) / RANGE_DB))
        v += (target - v) * (up if target > v else down)
        out.append(int(round(v * 255)))
    return bytes(out)


def write_all(root):
    phone = os.path.join(root, "app/src/main/assets")
    lib = json.load(open(os.path.join(phone, "sounds/library.json"), encoding="utf-8"))
    out_dir = os.path.join(phone, "voice")
    os.makedirs(out_dir, exist_ok=True)
    wanted = set()
    for e in lib["sounds"]:
        if e.get("kind") != "adhan":
            continue
        for f in [e["file"]] + ([e["short"]["file"]] if e.get("short") else []):
            name = os.path.splitext(os.path.basename(f))[0] + ".env"
            wanted.add(name)
            data = envelope(pcm(os.path.join(phone, f)))
            with open(os.path.join(out_dir, name), "wb") as w:
                w.write(MAGIC + bytes([RATE]) + data)
    for stale in set(os.listdir(out_dir)) - wanted:
        os.remove(os.path.join(out_dir, stale))
    total = sum(os.path.getsize(os.path.join(out_dir, x)) for x in os.listdir(out_dir))
    print(f"{len(wanted)} envelopes, {total // 1024} KB")


if __name__ == "__main__":
    write_all(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", ".."))
