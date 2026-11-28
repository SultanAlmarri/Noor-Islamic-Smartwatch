#!/usr/bin/env python3
"""Lists, and optionally downloads for review, the alert-sound candidates on Wikimedia Commons (0.27).

The owner (28 November 2026) wants five alert sounds, each a real recording (no generated or AI-made sound, nothing
that sounds like music), each in a full and a short version: a bird that chirps twice ("chirp chirp"), other clear
songbirds, and clean beeps or chimes of real devices. This script searches Commons for recordings of devices (alarm
clocks, kitchen timers, watches, bells) and of common songbirds (house sparrow, bulbuls, tits, finches...), keeps the
files whose live licence allows redistribution and commercial use (public domain, CC0, CC BY, CC BY-SA; never NC or
ND), sets aside pronunciation recordings and files whose description says they were generated, and writes:
  candidates.json  one object per file: title, page, licence, author, description, length, size, SHA-1, why set aside
  candidates.md    the same as a table
With --download N it also fetches up to N of the kept files (shortest first per group, at most 8 MB each) as FLAC
into audio/<slug>.flac, so they can be looked at as spectrograms. Those files are research material for a person to
judge: a sound reaches the app only after review, through adhan_sources.json and fetch_commons.py.

Requests carry a descriptive User-Agent, run one at a time with a pause, and honour 429/Retry-After (fetch_commons.get).

usage: discover_alerts.py <out_dir> [--download N]
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from fetch_commons import API, get, plain  # noqa: E402

DEVICE_SEARCHES = [
    "alarm clock", "alarm clock beep", "digital alarm clock", "kitchen timer", "egg timer", "timer beep", "timer",
    "beep", "beeping", "beeps", "digital watch", "wristwatch alarm", "watch alarm", "stopwatch", "microwave",
    "oven timer", "reception bell", "service bell", "desk bell", "counter bell", "hand bell", "bell ding",
    "small bell", "doorbell", "door chime", "chime", "elevator bell", "lift arrival", "bicycle bell",
    "pedestrian crossing signal", "Wecker", "Küchenwecker", "Eieruhr", "réveil", "minuteur", "sonnerie", "pdsounds",
]
BIRD_SEARCHES = [
    "Passer domesticus", "house sparrow", "sparrow chirp", "Passer montanus", "Pycnonotus", "bulbul", "Parus major",
    "great tit", "Cyanistes caeruleus", "Cardinalis cardinalis", "northern cardinal", "Fringilla coelebs",
    "Carduelis carduelis", "Erithacus rubecula", "Turdus merula", "Serinus", "Phylloscopus collybita",
    "bird chirping", "chirping",
]
CATEGORIES = ["Category:Alarm clocks", "Category:Audio files of alarm clocks", "Category:Beeps",
              "Category:Audio files of bells", "Category:Sound effects", "Category:PDSounds",
              "Category:Audio files of Passer domesticus", "Category:Sounds of Passer domesticus",
              "Category:Audio files of birds"]
FREE = re.compile(r"^(Public domain|PD\b.*|CC0|CC[- ]BY(-SA)? [0-9.]+( [a-z]+)?|CC BY(-SA)?)$", re.I)
NOT_FREE = re.compile(r"NC|ND", re.I)
PAUSE_S = 1.5
# --download N takes N/2 devices and the rest birds, ranked by these words (title or description), then by length.
PRIORITY = ["passer domesticus", "house sparrow", "pycnonotus", "bulbul", "passer", "parus major", "great tit",
            "cardinal", "alarm clock", "wecker", "réveil", "timer", "minuteur", "watch", "beep", "bell", "chime"]


def api(params):
    params = dict(params, format="json", formatversion="2")
    time.sleep(PAUSE_S)
    return json.loads(get(f"{API}?{urllib.parse.urlencode(params)}"))


def search(q):
    out, cont = [], {}
    q = f'"{q}"' if " " in q else q  # a phrase ("alarm clock"), not its words (which match birds' alarm calls)
    while True:
        r = api(dict(action="query", list="search", srnamespace="6", srlimit="100", srsearch=f"{q} filetype:audio", **cont))
        out += [m["title"] for m in r.get("query", {}).get("search", [])]
        if "continue" not in r or len(out) >= 300:
            return out
        cont = {"sroffset": r["continue"]["sroffset"]}


def members(cat):
    out, cont = [], {}
    while True:
        r = api(dict(action="query", list="categorymembers", cmtitle=cat, cmlimit="500", cmtype="file", **cont))
        out += [m["title"] for m in r.get("query", {}).get("categorymembers", [])]
        if "continue" not in r or len(out) >= 1500:
            return out
        cont = {"cmcontinue": r["continue"]["cmcontinue"]}


def setaside(title, desc, licence, length):
    t, d = title.lower(), desc.lower()
    if not licence or NOT_FREE.search(licence) or not FREE.match(licence.strip()):
        return f"licence {licence!r}"
    if title.startswith("File:LL-") or re.match(r"^File:[A-Z][a-z]{1,2}(-[A-Za-z]{2,4})?-", title) or "pronunciation" in d:
        return "pronunciation"
    if re.search(r"generated|synthes|computer[- ]made|\bsine\b|square wave|created using|made with|chiptune", d + " " + t):
        return "generated"
    if length is not None and (length < 0.4 or length > 600):
        return f"length {length:.1f} s"
    return ""


def main(out, download):
    os.makedirs(out, exist_ok=True)
    groups = {}
    for q in DEVICE_SEARCHES:
        for t in search(q):
            groups.setdefault(t, "device")
    for q in BIRD_SEARCHES:
        for t in search(q):
            groups.setdefault(t, "bird")
    for c in CATEGORIES:
        for t in members(c):
            groups.setdefault(t, "bird" if "bird" in c.lower() or "passer" in c.lower() else "device")
    titles = sorted(groups)
    print(f"{len(titles)} files found", flush=True)
    rows = []
    for i in range(0, len(titles), 50):
        r = api(dict(action="query", titles="|".join(titles[i:i + 50]), prop="imageinfo|categories", cllimit="max",
                     iiprop="url|sha1|size|mime|extmetadata|metadata"))
        for p in r["query"]["pages"]:
            ii = (p.get("imageinfo") or [{}])[0]
            if not ii.get("mime", "").startswith(("audio/", "application/ogg", "video/")):
                continue
            m = {k: v.get("value") for k, v in ii.get("extmetadata", {}).items()}
            md = {x["name"]: x["value"] for x in (ii.get("metadata") or []) if isinstance(x, dict)}
            try:
                length = float(md.get("length") or md.get("playtime_seconds"))
            except (TypeError, ValueError):
                length = None
            desc = plain(m.get("ImageDescription"))
            lic = (m.get("LicenseShortName") or "").strip()
            cats = [c["title"].removeprefix("Category:") for c in p.get("categories", [])]
            rows.append(dict(title=p["title"], group=groups[p["title"]], page=ii.get("descriptionurl"),
                             url=ii.get("url"), sha1=ii.get("sha1"), bytes=ii.get("size"), mime=ii.get("mime"),
                             licence=lic, artist=plain(m.get("Artist")), credit=plain(m.get("Credit")),
                             date=plain(m.get("DateTimeOriginal")), length=length, description=desc[:600],
                             categories=cats[:12], set_aside=setaside(p["title"], desc + " " + " ".join(cats), lic, length)))
    rows.sort(key=lambda r: (r["set_aside"] != "", r["group"], r["length"] or 0))
    if download:
        os.makedirs(os.path.join(out, "audio"), exist_ok=True)
        kept = [r for r in rows if not r["set_aside"] and (r["bytes"] or 0) <= 8_000_000]
        def rank(r):  # the owner's "chirp chirp" bird first, then other common songbirds; recordings of 2-90 s first
            text = (r["title"] + " " + r["description"]).lower()
            first = next((i for i, k in enumerate(PRIORITY) if k in text), len(PRIORITY))
            return (first, not (2 <= (r["length"] or 0) <= 90), r["length"] or 0)
        per = {g: sorted([r for r in kept if r["group"] == g], key=rank) for g in ("device", "bird")}
        pick = per["device"][:download // 2] + per["bird"][:download - min(download // 2, len(per["device"]))]
        for r in pick:
            slug = re.sub(r"[^A-Za-z0-9]+", "_", r["title"].removeprefix("File:").rsplit(".", 1)[0]).strip("_")[:70]
            raw = os.path.join(out, "audio", slug + ".orig")
            try:
                time.sleep(3)
                data = get(r["url"], binary=True)
                if hashlib.sha1(data).hexdigest() != r["sha1"]:
                    raise RuntimeError("SHA-1 mismatch")
                open(raw, "wb").write(data)
                subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", raw, "-vn", "-c:a", "flac",
                                os.path.join(out, "audio", slug + ".flac")], check=True)
                r["audio"] = f"audio/{slug}.flac"
            except Exception as e:  # keep going
                r["audio_error"] = str(e)
            finally:
                if os.path.exists(raw):
                    os.remove(raw)
            print(f"  {r['title']}: {r.get('audio') or r.get('audio_error')}", flush=True)
    json.dump(rows, open(os.path.join(out, "candidates.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    with open(os.path.join(out, "candidates.md"), "w", encoding="utf-8") as f:
        f.write("| group | file | licence | author | s | set aside | description |\n|---|---|---|---|---|---|---|\n")
        for r in rows:
            f.write(f"| {r['group']} | [{r['title']}]({r['page']}) | {r['licence']} | {r['artist'][:40]} | "
                    f"{(r['length'] or 0):.1f} | {r['set_aside']} | {r['description'][:160].replace('|', '/')} |\n")
    print(f"{len(rows)} audio files, {sum(1 for r in rows if not r['set_aside'])} kept, "
          f"{sum(1 for r in rows if r.get('audio'))} downloaded")


if __name__ == "__main__":
    a = sys.argv[1:]
    n = int(a[a.index("--download") + 1]) if "--download" in a else 0
    main(a[0], n)
