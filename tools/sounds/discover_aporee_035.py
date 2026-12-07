#!/usr/bin/env python3
"""Lists and fetches, for review, alert-sound candidates from radio aporee's archive on the Internet Archive (0.35).

radio aporee ::: maps publishes field recordings on archive.org, each item with its recordist's licence
(`licenseurl`). Only items under a licence that allows redistribution and commercial use are kept: Creative Commons
BY or BY-SA, CC0, or the Public Domain Mark; never NC or ND. archive.org's own search and metadata APIs are used
(advancedsearch.php, /metadata/<id>), one request at a time with a pause; the original audio file is downloaded from
/download/<id>/<file>, its SHA-1 checked against the item's metadata, and kept for review as mono 44.1 kHz FLAC, at
most the first 240 s (mixed as build_library.py mixes: left and right averaged).

usage: discover_aporee_035.py <out_dir> [--round2]

--round2 (the owner asked for many more sounds): other searches, more items per search, and Creative Commons BY,
BY-SA or CC0 only (the Public Domain Mark is a label, not a waiver, so it is left out); items fetched before are
skipped.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

UA = "NoorIslamicSmartwatch-SoundResearch/1.0 (https://github.com/SultanAlmarri/Noor-Islamic-Smartwatch)"
FREE = re.compile(r"creativecommons\.org/(licenses/(by|by-sa)/|publicdomain/(zero|mark)/)", re.I)
# kind -> (items per query, title queries)
QUERIES = {   # (birds come from Commons and the NPS libraries; archive.org is slow, so few items per query)
    "water": (6, ["stream", "brook", "creek", "fountain"]),
    "water ": (3, ["waterfall", "waves", "rain", "dripping", "drops"]),
    "night": (3, ["crickets", "frogs", "owl", "cicadas"]),
    "roosters": (5, ["rooster", "cock"]),
    "wind": (4, ["wind", "desert", "dunes"]),
}
QUERIES2 = {
    "water": (8, ["stream", "brook", "creek", "river", "rain", "waves", "sea", "waterfall"]),
    "wind": (8, ["wind", "leaves", "forest", "breeze"]),
    "night": (6, ["crickets", "frogs", "cicadas", "night", "owl"]),
    "birds": (6, ["birds", "birdsong", "nightingale", "blackbird", "dawn"]),
    "roosters": (4, ["rooster"]),
}
FREE2 = re.compile(r"creativecommons\.org/(licenses/(by|by-sa)/|publicdomain/zero/)", re.I)
AVOID = re.compile(r"traffic|road|street|car\b|cars\b|city|urban|market|people|voices|talk|children|kids|church|"
                   r"temple|bells|music|concert|train|station|airport|construction|industrial|motorway|autobahn|"
                   r"highway|festival|crowd|mosque|adhan|azan|prayer|tram|bus\b|harbour|harbor|engine|machine|"
                   r"thunder|storm", re.I)


def get(url, binary=False, deadline=240):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                t0, parts = time.time(), []
                while True:   # a download that crawls is given up (archive.org is sometimes very slow)
                    b = r.read(1 << 20)
                    if not b:
                        break
                    parts.append(b)
                    if time.time() - t0 > deadline:
                        raise TimeoutError("download too slow")
                data = b"".join(parts)
                return data if binary else data.decode("utf-8")
        except TimeoutError:
            raise
        except Exception:
            if attempt == 3:
                raise
            time.sleep(10 * (attempt + 1))


def search(q):
    query = f'collection:radio-aporee-maps AND title:("{q}")'
    url = ("https://archive.org/advancedsearch.php?" + urllib.parse.urlencode(
        {"q": query, "fl[]": ["identifier", "title", "licenseurl", "creator"], "rows": "200", "output": "json"},
        doseq=True))
    time.sleep(1)
    return json.loads(get(url))["response"]["docs"]


def main(out, round2=False, skip=()):
    os.makedirs(os.path.join(out, "audio"), exist_ok=True)
    rows, seen = [], set(skip)
    free = FREE2 if round2 else FREE
    for kind, (quota, qs) in (QUERIES2 if round2 else QUERIES).items():
        for q in qs:
            docs = [d for d in search(q) if d["identifier"] not in seen and free.search(d.get("licenseurl") or "")
                    and not AVOID.search(d.get("title") or "")]
            print(f"{kind}: {q!r}: {len(docs)} free", flush=True)
            for d in docs[:quota]:
                seen.add(d["identifier"])
                try:
                    time.sleep(1)
                    meta = json.loads(get(f"https://archive.org/metadata/{d['identifier']}"))
                    m = meta["metadata"]
                    files = [f for f in meta["files"] if f.get("source") == "original"
                             and re.search(r"\.(mp3|wav|flac|ogg|m4a)$", f["name"], re.I)]
                    if not files:
                        raise RuntimeError("no original audio")
                    f = files[0]
                    if int(f.get("size") or 0) > 30_000_000:
                        raise RuntimeError("too large")
                    raw = os.path.join(out, "audio", d["identifier"] + ".orig")
                    flac = os.path.join(out, "audio", d["identifier"] + ".flac")
                    if os.path.exists(flac):   # fetched (and its SHA-1 checked) by an earlier run
                        raw = None
                    if raw:
                        data = get(f"https://archive.org/download/{d['identifier']}/{urllib.parse.quote(f['name'])}",
                                   binary=True)
                        if hashlib.sha1(data).hexdigest() != f.get("sha1"):
                            raise RuntimeError("SHA-1 mismatch")
                        open(raw, "wb").write(data)
                        ch = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
                                             "stream=channels", "-of", "csv=p=0", raw], capture_output=True,
                                            text=True).stdout.strip()
                        mix = "pan=mono|c0=0.5*c0+0.5*c1" if ch == "2" else "anull"
                        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", raw, "-t", "240", "-af", mix, "-ac", "1",
                                        "-ar", "44100", "-sample_fmt", "s16", "-c:a", "flac", flac], check=True)
                        os.remove(raw)
                    rows.append(dict(kind=kind.strip(), query=q, id=d["identifier"], title=m.get("title"),
                                     creator=m.get("creator"), date=m.get("date"), licence_url=m.get("licenseurl"),
                                     description=(m.get("description") or "")[:800] if isinstance(m.get("description"), str) else "",
                                     coverage=m.get("coverage"), page=f"https://archive.org/details/{d['identifier']}",
                                     file=f["name"], file_url=f"https://archive.org/download/{d['identifier']}/{urllib.parse.quote(f['name'])}",
                                     sha1=f.get("sha1"), bytes=int(f.get("size") or 0), length=f.get("length"),
                                     audio=f"audio/{d['identifier']}.flac"))
                    print(f"  {d['identifier']}: {m.get('title')!r} ({m.get('licenseurl')})", flush=True)
                    json.dump(rows, open(os.path.join(out, "aporee.json"), "w", encoding="utf-8"),
                              ensure_ascii=False, indent=1)
                except Exception as e:  # keep going
                    print(f"  {d['identifier']}: {e}", flush=True)
    json.dump(rows, open(os.path.join(out, "aporee.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"{len(rows)} fetched")


if __name__ == "__main__":
    skip = ()
    if "--round2" in sys.argv and os.path.exists(os.path.join(sys.argv[1], "..", "aporee", "aporee.json")):
        skip = [r["id"] for r in json.load(open(os.path.join(sys.argv[1], "..", "aporee", "aporee.json")))]
    main(sys.argv[1], "--round2" in sys.argv, skip)
