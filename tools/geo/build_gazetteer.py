#!/usr/bin/env python3
"""Builds Minhad's offline gazetteer from GeoNames (https://www.geonames.org, CC BY 4.0).

Since 0.35 it is the phone's only offline list of places as well as the watch's (world.bin, 7.8 MB, was removed from the
phone: the owner finds the app large enough). The phone names the user's position with Android's geocoder, in the
app's language, and finds small places by hand with the online search; this list is what is left without a network.

Kept, within BUDGET bytes (about 1 MB, the size of the 0.34 gazetteer):
  1. every populated place with 15,000+ inhabitants, and every capital and seat of a first-level division (0.34's
     list was GeoNames' cities15000: the same places);
  2. then, as far as the budget goes, the most populous first in each group: the Arab world's towns and city districts
     with an Arabic name (GeoNames' name tagged "ar", else an untagged one in Arabic script); the rest of the world's
     with one; the Arab world's villages with one that GeoNames gives no population figure; then the others; a place is
     skipped when a kept one is within SPACING_KM (districts: SPACING_SECTION_KM), so that the budget is spread over
     the map rather than spent on one city's suburbs.
Abandoned, destroyed and historical places (PPLQ, PPLW, PPLH, PPLCH) are left out.

Input: allCountries.zip (or .txt), alternateNamesV2.zip (or .txt), admin1CodesASCII.txt (fetch them with curl from
https://download.geonames.org/export/dump/, tools/geo/README.md).
Output: a gzipped UTF-8 TSV (shipped as assets/gazetteer.bin: Android strips ".gz" asset names), one place per line:
  geonameId, name, arabicName, latE5, lonE5, countryCode, admin1Code, admin1Name, population, timezone, elevationM,
  kind (0.35: 0 town or city, 1 district or neighbourhood), admin1ArabicName (0.35)
Since 0.35, to spend the bytes on places: the geonameId is left empty (nothing reads it), the position is rounded to
1e-4 degree (11 m; still written in 1e-5) and the population to two significant figures (it only orders places).
Readers before 0.35 read the first eleven fields and ignore the rest.

The Arabic name is GeoNames' name tagged "ar" chosen as world.bin chose it (preferred, then without diacritics; a
historic or colloquial one only where there is no other), else the first untagged
alternate name written in Arabic script that uses no letters specific to Persian or Urdu; empty when there is none (the
app then shows the Latin name). Nothing is transliterated.

Each place's zone keeps the clock the app's own time-zone map gives its point (--tzmap=app/src/main/assets/tzmap.bin,
tools/geo/tzmap.py, numpy): GeoNames' zone is kept where it keeps the same clock, else the map's is written (all of
Xinjiang, for one, is Asia/Urumqi in GeoNames and Asia/Shanghai on the map, which the app uses for a chosen point).

usage: build_gazetteer.py [--budget=<bytes>] [--tzmap=<tzmap.bin>] <allCountries.zip> <alternateNamesV2.zip> <admin1CodesASCII.txt> <out.tsv.gz>
"""
import collections, io, math, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from worldbin import gzip_best  # noqa: E402  (zopfli when installed)

BUDGET = 1_000_000
SPACING_KM = 4.0
SPACING_SECTION_KM = 1.5
DEAD = {'PPLQ', 'PPLW', 'PPLH', 'PPLCH'}
ALWAYS = {'PPLC', 'PPLA'}
# The Arab League's members (where an Arabic name is most wanted, and where GeoNames often has no population figures).
ARAB_WORLD = set('AE SA QA BH KW OM YE IQ SY JO LB PS EG LY TN DZ MA MR SD SO DJ KM'.split())
ARABIC = re.compile(r'^[؀-ۿ\s\-‌‍\'’ـ]+$')
NOT_ARABIC_LANGS = set('پچژگیکٹڈڑںھہےۀې')


def opened(path, member):
    if path.endswith('.zip'):
        return io.TextIOWrapper(zipfile.ZipFile(path).open(member), encoding='utf-8')
    return open(path, encoding='utf-8')


def clean(s):
    return ' '.join(s.replace('\t', ' ').replace('\n', ' ').split())


def is_arabic(n):
    return bool(n) and ARABIC.match(n) is not None and not (set(n) & NOT_ARABIC_LANGS) and any('ء' <= ch <= 'ي' for ch in n)


def arabic_name(alternates):
    for n in alternates.split(','):
        n = clean(n)
        if is_arabic(n):
            return n
    return ''


def tagged_arabic(path):
    """geonameid -> the best name tagged "ar", as world.bin chose it (0.9.7 to 0.34): preferred first, then one without
    diacritics; colloquial and historic names only where there is no other."""
    best = {}
    with opened(path, 'alternateNamesV2.txt') as f:
        for line in f:
            p = line.split('\t', 4)
            if len(p) < 4 or p[2] != 'ar':
                continue
            gid = int(p[1])
            q = line.rstrip('\n').split('\t')
            n = clean(q[3])
            if not is_arabic(n):
                continue
            pref = len(q) > 4 and q[4] == '1'; short = len(q) > 5 and q[5] == '1'
            colloq = len(q) > 6 and q[6] == '1'; hist = len(q) > 7 and q[7] == '1'
            key = (colloq or hist, not pref, bool(re.search('[ً-ٰٟـ]', n)))
            if gid not in best or key < best[gid][0]:
                best[gid] = (key, n)
    return {g: n for g, (_, n) in best.items()}


def map_zones(rows, tzmap_path):
    """Each place's zone made to keep the clock of the app's own map at its point (in place): the app takes a chosen
    point's zone from the map; GeoNames' zone, kept where it keeps the same clock (it may be an older name of the zone,
    which an Android without the newer one still knows), is replaced where it does not."""
    import datetime, zoneinfo
    import tzmap
    found = tzmap.zones_at(tzmap_path, [r[3] for r in rows], [r[4] for r in rows])
    days = [datetime.datetime(2026, 1, 15, 12, tzinfo=datetime.timezone.utc), datetime.datetime(2026, 7, 15, 12, tzinfo=datetime.timezone.utc)]
    clocks = {}

    def clock(z):
        if z not in clocks:
            try:
                clocks[z] = tuple(d.astimezone(zoneinfo.ZoneInfo(z)).utcoffset() for d in days)
            except Exception:
                clocks[z] = None
        return clocks[z]
    changed = collections.Counter()
    for r, m in zip(rows, found):
        if m != r[8] and clock(m) is not None and clock(m) != clock(r[8]):
            changed[(r[8], m)] += 1
            r[8] = m
    print(f'zones from the map: {sum(changed.values())} places, most: {changed.most_common(6)}', file=sys.stderr)


def two_figures(n):
    """[n] to two significant figures (1,634,500 -> 1,600,000; below 100 as it is)."""
    if n < 100:
        return n
    e = 10 ** (len(str(n)) - 2)
    return round(n / e) * e


def km(lat1, lon1, lat2, lon2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    h = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    return 2 * 6371.0088 * math.asin(math.sqrt(min(1.0, h)))


def main(args):
    budget = BUDGET
    tz_path = None
    while args and args[0].startswith('--'):
        a = args.pop(0)
        if a.startswith('--budget='):
            budget = int(a[len('--budget='):])
        elif a.startswith('--tzmap='):
            tz_path = a[len('--tzmap='):]
        else:
            raise SystemExit(__doc__)
    if len(args) != 4:
        raise SystemExit(__doc__)
    all_countries, alternates, admin1_path, out = args

    admin = {}
    for line in open(admin1_path, encoding='utf-8'):
        code, name, _ascii, gid = line.rstrip('\n').split('\t')
        admin[code] = (clean(name), int(gid))

    tagged = tagged_arabic(alternates)
    print(f'{len(tagged)} places with a name tagged "ar"', file=sys.stderr)
    places = []   # [gid, name, arabicName, lat, lon, cc, a1, pop, tz, elev, kind, fcode]
    with opened(all_countries, 'allCountries.txt') as f:
        for line in f:
            p = line.rstrip('\n').split('\t')
            if p[6] != 'P' or p[7] in DEAD or not p[17] or not p[8]:
                continue
            pop = int(p[14] or 0)
            dem = p[16] or p[15] or '0'
            elev = int(dem) if dem.lstrip('-').isdigit() and -500 < int(dem) < 9000 else 0
            fcode = p[7]
            gid = int(p[0])
            ar = tagged.get(gid) or arabic_name(p[3])
            # A place GeoNames gives no population and no rank is a candidate only with an Arabic name (in much of the
            # Arab world GeoNames has no population figures).
            if pop <= 0 and fcode not in ALWAYS | {'PPLA2', 'PPLX'} and not ar:
                continue
            places.append([gid, clean(p[1]), ar, float(p[4]), float(p[5]), p[8], p[10], pop, p[17],
                           elev, 1 if fcode == 'PPLX' else 0, fcode])
    print(f'{len(places)} candidates', file=sys.stderr)
    admin_ar = {code: tagged.get(gid, '') for code, (_, gid) in admin.items()}

    def line(r):
        a1 = f'{r[5]}.{r[6]}'
        return '\t'.join(['', r[1], r[2], str(round(r[3] * 1e4) * 10), str(round(r[4] * 1e4) * 10), r[5], r[6],
                          admin.get(a1, ('', 0))[0], str(two_figures(r[7])), r[8], str(r[9]), str(r[10]), admin_ar.get(a1, '')])

    base = [r for r in places if r[7] >= 15000 or r[11] in ALWAYS]
    rest = [r for r in places if not (r[7] >= 15000 or r[11] in ALWAYS)]
    def tier(r):
        arab = r[5] in ARAB_WORLD
        if r[2] and arab and (r[7] > 0 or r[11] in ALWAYS | {'PPLA2', 'PPLX'}):
            return 0
        if r[2] and r[7] > 0:
            return 1
        return 2 if r[2] and arab else 3
    rest.sort(key=lambda r: (tier(r), -r[7], r[0]))

    # The spacing: a grid of SPACING_KM cells holding what is kept.
    cell_deg = SPACING_KM / 111.0
    grid = collections.defaultdict(list)

    def ck(lat, lon):
        return int(math.floor(lat / cell_deg)), int(math.floor(lon / cell_deg))

    def near(r, d):
        a, b = ck(r[3], r[4])
        span = min(60, int(math.ceil(1 / max(0.02, math.cos(math.radians(r[3]))))))
        return any(km(r[3], r[4], la, lo) <= d for i in (-1, 0, 1) for j in range(-span, span + 1) for la, lo in grid.get((a + i, b + j), ()))

    def keep(r):
        grid[ck(r[3], r[4])].append((r[3], r[4]))

    for r in base:
        keep(r)
    order = []
    for r in rest:
        if near(r, SPACING_SECTION_KM if r[10] == 1 else SPACING_KM):
            continue
        keep(r); order.append(r)
    print(f'{len(base)} always kept, {len(order)} more after spacing', file=sys.stderr)
    if tz_path:
        map_zones(base + order, tz_path)

    # As many of [order] as the budget holds (by bisection on the gzip's size; zopfli once at the end).
    import gzip

    def size(n):
        rows = sorted(base + order[:n], key=lambda r: (r[5], r[6], -r[7], r[0]))
        raw = ('\n'.join(line(r) for r in rows) + '\n').encode('utf-8')
        return raw, len(gzip.compress(raw, 9, mtime=0))
    # zopfli is some 6 % smaller than gzip -9 on this list: aim the bisection at the budget plus that (then trimmed if over).
    target = int(budget / 0.94)
    lo, hi = 0, len(order)
    while lo < hi:
        mid = (lo + hi + 1) // 2
        if size(mid)[1] <= target:
            lo = mid
        else:
            hi = mid - 1
    while True:
        raw, _ = size(lo)
        body = gzip_best(raw)
        if len(body) <= budget or lo == 0:
            break
        lo -= max(1, lo // 200)
    with open(out, 'wb') as g:
        g.write(body)
    kept = base + order[:lo]
    print(f'{len(kept)} places ({sum(1 for r in kept if r[2])} with an Arabic name, {sum(1 for r in kept if r[10] == 1)} '
          f'districts) -> {out}: {len(body)} bytes')


if __name__ == '__main__':
    main(sys.argv[1:])
