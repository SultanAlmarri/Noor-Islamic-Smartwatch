#!/usr/bin/env python3
"""Lists, and downloads for review, a wide range of alert-sound candidates on Wikimedia Commons (0.35).

The owner (7 December 2026) did not like 0.27's five alert sounds and asked for "a lot" of candidates to listen to,
from which he picks five: songbirds, roosters, doves, water, nature at night, small bells and chimes (never church or
temple bells, singing bowls or other religious sounds), clocks, alarms and timers. Each a real recording under a
licence that allows redistribution and commercial use (public domain, CC0, CC BY, CC BY-SA; never NC or ND), nothing
generated or synthesised. This script works like discover_alerts.py (0.27), with one list of searches per kind:

  candidates.json  one object per file: kind, query, title, page, licence, author, description, length, SHA-1,
                   why set aside, and the review audio's path if it was downloaded
  candidates.md    the same as a table
  audio/<kind>/<slug>.flac   with --download: up to the kind's quota per search, the original's SHA-1 checked, then
                   mixed to mono (left and right averaged), 44.1 kHz 16-bit, at most the first 150 s, for review
                   (spectrograms and measurement). Research material: a sound reaches the app only after the owner
                   chooses it, through adhan_sources.json and fetch_commons.py, which fetch the original again.

Requests carry a descriptive User-Agent, run one at a time with a pause, and honour 429/Retry-After (fetch_commons.get).

A second round (--fetch <list.json>) downloads only the files named in a list made from the first round's
candidates.json (title, url, sha1, kind, query, page), the same way, for the kinds and species that deserved more.

usage: discover_035.py <out_dir> [--download] | <out_dir> --fetch <list.json>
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

# kind -> (downloads per search, [searches]); a search starting "Category:" lists that category's files.
KINDS = {
    "birds": (3, [
        "Category:Audio files of Luscinia megarhynchos", "nightingale song", "Luscinia luscinia",
        "Category:Audio files of Turdus merula", "blackbird song",
        "Category:Audio files of Erithacus rubecula", "robin song",
        "Category:Audio files of Troglodytes troglodytes", "wren song",
        "Category:Audio files of Alauda arvensis", "skylark", "Lullula arborea", "Galerida cristata",
        "Category:Audio files of Serinus canaria", "canary singing", "Serinus serinus",
        "Category:Audio files of Fringilla coelebs", "Category:Audio files of Carduelis carduelis",
        "Chloris chloris", "Pyrrhula pyrrhula", "Category:Audio files of Turdus philomelos", "song thrush",
        "Turdus migratorius", "Hylocichla mustelina", "Catharus guttatus", "Catharus",
        "Category:Audio files of Parus major", "Category:Audio files of Cyanistes caeruleus",
        "Category:Audio files of Phylloscopus collybita", "Phylloscopus trochilus", "Sylvia atricapilla",
        "Category:Audio files of Passer domesticus", "Pycnonotus", "bulbul",
        "Cardinalis cardinalis", "Oriolus oriolus", "Upupa epops", "hoopoe", "Cuculus canorus",
        "Zosterops", "Nectarinia", "Cinnyris", "Acridotheres tristis", "Copsychus saularis",
        "Taeniopygia", "Melopsittacus undulatus", "Spinus tristis", "Melospiza melodia", "Zonotrichia",
        "Sturnella", "Mimus polyglottos", "Thryothorus ludovicianus", "Poecile", "Sitta europaea",
        "Prunella modularis", "Emberiza citrinella", "Motacilla alba", "Hirundo rustica", "Apus apus",
        "dawn chorus", "birdsong",
    ]),
    "doves": (4, [
        "Streptopelia decaocto", "Streptopelia senegalensis", "Spilopelia senegalensis", "Streptopelia turtur",
        "Columba palumbus", "Columba livia", "Zenaida macroura", "dove cooing", "pigeon cooing", "Geopelia",
    ]),
    "roosters": (5, [
        "rooster", "rooster crowing", "cock crow", "Gallus gallus domesticus", "coq chant", "Hahn kräht", "Gallus gallus",
    ]),
    "water": (3, [
        "stream", "brook", "creek", "mountain stream", "babbling brook", "Bach plätschern", "ruisseau", "river water",
        "waterfall", "fountain", "Springbrunnen", "fontaine", "sea waves", "waves beach", "gentle waves", "surf",
        "lake shore", "rain", "light rain", "rain on leaves", "rain on roof", "Regen", "pluie", "water drops",
        "dripping water", "drip", "pouring water", "water poured", "water tap", "faucet", "water jug",
    ]),
    "night": (3, [
        "crickets", "cricket chirping", "Gryllus campestris", "Gryllus bimaculatus", "Oecanthus", "katydid",
        "Grillen", "grillons", "frogs", "frog chorus", "tree frog", "Hyla arborea", "Hyla", "Pseudacris crucifer",
        "Pelophylax", "toad", "night ambience", "night sounds", "Otus scops", "scops owl", "Strix aluco",
        "tawny owl", "Athene noctua", "owl hooting", "nightjar", "Caprimulgus",
    ]),
    "wind": (2, [
        "wind", "desert wind", "wind in trees", "wind in leaves", "leaves rustling", "desert", "sand dunes",
        "wind grass", "breeze",
    ]),
    "bells": (5, [
        "hand bell", "small bell", "little bell", "reception bell", "service bell", "desk bell", "counter bell",
        "bicycle bell", "Fahrradklingel", "sonnette vélo", "wind chime", "wind chimes", "Windspiel", "carillon à vent",
        "cowbell", "cow bells", "Kuhglocke", "sheep bells", "goat bells", "camel bell", "shop bell", "door bell",
        "Category:Audio files of bells", "brass bell", "bell ring", "clochette", "Glöckchen", "tinkle", "ding",
        "glass clink", "glass ring", "triangle",
    ]),
    "clocks": (4, [
        "alarm clock", "Category:Alarm clocks", "Category:Audio files of alarm clocks", "mechanical alarm clock",
        "digital alarm clock", "alarm clock beep", "alarm clock ringing", "Wecker", "Wecker klingelt", "réveil",
        "réveil sonnerie", "kitchen timer", "egg timer", "Küchenwecker", "Eieruhr", "minuteur", "timer beep",
        "timer", "digital watch", "watch beep", "wristwatch", "watch alarm", "stopwatch", "Armbanduhr",
        "clock ticking", "clock tick", "Uhr ticken", "tic tac horloge", "pendulum clock", "grandfather clock",
        "cuckoo clock", "Kuckucksuhr", "clock strike", "beep", "beeps", "beeping", "Category:Beeps",
        "telephone ringing", "old telephone", "Telefonklingel", "sonnerie téléphone", "rotary phone",
    ]),
}
FREE = re.compile(r"^(Public domain|PD\b.*|CC0|CC[- ]BY(-SA)? [0-9.]+( [a-z]+)?|CC BY(-SA)?)$", re.I)
NOT_FREE = re.compile(r"NC|ND", re.I)
# Not for this app: religious bells and objects of other faiths, music and musical instruments, speech, generated sound.
RELIGIOUS = re.compile(r"church|kirch|église|eglise|chiesa|iglesia|temple|tempel|singing bowl|klangschale|tibet|"
                       r"buddh|bouddh|cathedral|kathedral|cathédrale|carillon(?! à vent)|chapel|kapelle|chapelle|"
                       r"campanile|abbey|abbaye|monaster|kloster|minster|angelus|shrine|gong|bell tower|glockenturm|"
                       r"clocher|belfry|hindu|puja|pagoda|mass\b|liturg|christmas|weihnacht|noël|sleigh", re.I)
MUSIC = re.compile(r"\bmusic|musique|musik|melody|mélodie|melodie|song by|composed|composition|orchestra|piano|"
                   r"guitar|violin|flute|glockenspiel|xylophone|marimba|ringtone|jingle|remix|chiptune|"
                   r"\bbeat\b|drum|sample pack|loop\b", re.I)
SPEECH = re.compile(r"pronunciation|spoken|speech|speaking|narrat|interview|lecture|podcast|reading of|poem|"
                    r"wikipedia article|talk\b|voice of|says\b", re.I)
MADE = re.compile(r"generated|synthes|computer[- ]made|\bsine\b|square wave|sawtooth|created using|made with|"
                  r"\bAI\b|text-to|\btts\b|\bmidi\b|chiptune|8-bit|beepbox|audacity tone|tone generator", re.I)
PAUSE_S = 1.5
MAX_BYTES = 40_000_000


def api(params):
    params = dict(params, format="json", formatversion="2")
    time.sleep(PAUSE_S)
    return json.loads(get(f"{API}?{urllib.parse.urlencode(params)}"))


def search(q):
    out, cont = [], {}
    if q.startswith("Category:"):
        while True:
            r = api(dict(action="query", list="categorymembers", cmtitle=q, cmlimit="500", cmtype="file", **cont))
            out += [m["title"] for m in r.get("query", {}).get("categorymembers", [])]
            if "continue" not in r or len(out) >= 1000:
                return out
            cont = {"cmcontinue": r["continue"]["cmcontinue"]}
    q = f'"{q}"' if " " in q else q
    while True:
        r = api(dict(action="query", list="search", srnamespace="6", srlimit="100", srsearch=f"{q} filetype:audio",
                     **cont))
        out += [m["title"] for m in r.get("query", {}).get("search", [])]
        if "continue" not in r or len(out) >= 200:
            return out
        cont = {"sroffset": r["continue"]["sroffset"]}


def setaside(kind, title, desc, cats, licence, length):
    t, d, c = title, desc, " ".join(cats)
    allt = f"{t} {d} {c}"
    if not licence or NOT_FREE.search(licence) or not FREE.match(licence.strip()):
        return f"licence {licence!r}"
    if (title.startswith("File:LL-") or re.match(r"^File:[A-Z][a-z]{1,2}(-[A-Za-z]{2,4})?-", title)
            or SPEECH.search(f"{t} {d}") or re.search(r"pronunciation|Spoken Wikipedia", c, re.I)):
        return "speech"
    if MADE.search(allt) or "Synthetic sounds" in cats or "Electronic music" in c:
        return "generated"
    # (birds and night sounds are often recorded near a temple or a chapel: for them only the title counts)
    if RELIGIOUS.search(allt if kind in ("bells", "clocks", "wind", "water") else t):
        return "religious"
    if MUSIC.search(f"{t} {d}") or re.search(r"Audio files of (electronic )?music|Music files", c):
        return "music"
    if length is not None and (length < 1.5 or length > 1800):
        return f"length {length:.1f} s"
    return ""


def slug(title):
    return re.sub(r"[^A-Za-z0-9]+", "_", title.removeprefix("File:").rsplit(".", 1)[0]).strip("_")[:80]


def fetch(r, out):
    """Downloads r["url"], checks its SHA-1, keeps mono 44.1 kHz FLAC (at most 150 s) in audio/<kind>/."""
    d = os.path.join(out, "audio", r["kind"])
    os.makedirs(d, exist_ok=True)
    s = slug(r["title"])
    raw = os.path.join(d, s + ".orig")
    try:
        time.sleep(2)
        data = get(r["url"], binary=True)
        if hashlib.sha1(data).hexdigest() != r["sha1"]:
            raise RuntimeError("SHA-1 mismatch")
        open(raw, "wb").write(data)
        ch = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
                             "stream=channels", "-of", "csv=p=0", raw], capture_output=True, text=True).stdout
        mix = "pan=mono|c0=0.5*c0+0.5*c1" if ch.strip() == "2" else "anull"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", raw, "-vn", "-t", "150", "-af", mix, "-ac", "1",
                        "-ar", "44100", "-sample_fmt", "s16", "-c:a", "flac", os.path.join(d, s + ".flac")],
                       check=True)
        r["audio"] = f"audio/{r['kind']}/{s}.flac"
    except Exception as e:  # keep going
        r["audio_error"] = str(e)
    finally:
        if os.path.exists(raw):
            os.remove(raw)
    print(f"  {r['title']}: {r.get('audio') or r.get('audio_error')}", flush=True)


def fetch_list(out, lst):
    os.makedirs(out, exist_ok=True)
    rows = json.load(open(lst, encoding="utf-8"))
    for r in rows:
        fetch(r, out)
    json.dump(rows, open(os.path.join(out, "candidates.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"{sum(1 for r in rows if r.get('audio'))} of {len(rows)} downloaded")


def main(out, download, kinds=KINDS, exclude=frozenset(), name="candidates"):
    os.makedirs(out, exist_ok=True)
    found = {}   # title -> (kind, query)
    for kind, (_, queries) in kinds.items():
        for q in queries:
            try:
                hits = search(q)
            except Exception as e:  # keep going
                print(f"search {q!r} failed: {e}", flush=True)
                continue
            for t in hits:
                if t not in exclude:
                    found.setdefault(t, (kind, q))
            print(f"{kind}: {q!r}: {len(hits)}", flush=True)
    titles = sorted(found)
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
            kind, q = found[p["title"]]
            rows.append(dict(kind=kind, query=q, title=p["title"], page=ii.get("descriptionurl"), url=ii.get("url"),
                             sha1=ii.get("sha1"), bytes=ii.get("size"), mime=ii.get("mime"), licence=lic,
                             licence_url=m.get("LicenseUrl"), artist=plain(m.get("Artist")),
                             credit=plain(m.get("Credit")), date=plain(m.get("DateTimeOriginal")), length=length,
                             description=desc[:800], categories=cats[:15],
                             set_aside=setaside(kind, p["title"], desc, cats, lic, length)))
    rows.sort(key=lambda r: (r["set_aside"] != "", r["kind"], r["query"], r["length"] or 0))
    if download:
        def rank(r):  # recordings of 8-150 s first, the nearer 40 s the better; lossless originals first
            n = r["length"] or 0
            lossless = (r["mime"] or "") in ("audio/x-flac", "audio/flac", "audio/wav", "audio/x-wav")
            return (not (8 <= n <= 150), not lossless, abs((n or 1) - 40))
        kept = [r for r in rows if not r["set_aside"] and (r["bytes"] or 0) <= MAX_BYTES]
        pick = []
        for kind, (quota, queries) in kinds.items():
            for q in queries:
                pick += sorted([r for r in kept if r["kind"] == kind and r["query"] == q], key=rank)[:quota]
        print(f"downloading {len(pick)}", flush=True)
        for r in pick:
            fetch(r, out)
    json.dump(rows, open(os.path.join(out, name + ".json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    with open(os.path.join(out, name + ".md"), "w", encoding="utf-8") as f:
        f.write("| kind | query | file | licence | author | s | set aside | description |\n"
                "|---|---|---|---|---|---|---|---|\n")
        for r in rows:
            f.write(f"| {r['kind']} | {r['query']} | [{r['title']}]({r['page']}) | {r['licence']} | "
                    f"{r['artist'][:40]} | {(r['length'] or 0):.1f} | {r['set_aside']} | "
                    f"{r['description'][:160].replace('|', '/')} |\n")
    print(f"{len(rows)} audio files, {sum(1 for r in rows if not r['set_aside'])} kept, "
          f"{sum(1 for r in rows if r.get('audio'))} downloaded")


if __name__ == "__main__":
    a = sys.argv[1:]
    if "--fetch" in a:
        fetch_list(a[0], a[a.index("--fetch") + 1])
    if "--search" in a:   # more searches (0.35's third round): {"kinds": {kind: [quota, [queries]]}, "exclude": [titles]}
        spec = json.load(open(a[a.index("--search") + 1], encoding="utf-8"))
        main(a[0], True, {k: tuple(v) for k, v in spec["kinds"].items()}, frozenset(spec["exclude"]),
             "candidates_search")
    if "--fetch" not in a and "--search" not in a:
        main(a[0], "--download" in a)
