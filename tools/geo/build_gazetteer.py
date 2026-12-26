#!/usr/bin/env python3
"""Builds Minhad's offline gazetteer from GeoNames (https://www.geonames.org, CC BY 4.0).

Since 0.35 it is the phone's only offline list of places as well as the watch's (world.bin, 7.8 MB, was removed from the
phone: the owner finds the app large enough). The phone names the user's position with Android's geocoder, in the
app's language, and finds small places by hand with the online search; this list is what is left without a network.

Kept, within BUDGET bytes (about 1 MB, the size of the 0.34 gazetteer):
  1. every populated place with 15,000+ inhabitants, and every capital and seat of a first-level division (0.34's
     list was GeoNames' cities15000: the same places);
  2. then, as far as the budget goes, the other towns, villages and city districts shared out fairly among the
     regions (select(), since the second 0.35 build: the first gave Abu Dhabi 544 districts and Ras Al Khaimah one
     place), the Arab world's regions eight times as many as others, a region's districts capped, those with an Arabic
     name (GeoNames' name tagged "ar", else an untagged one in Arabic script) preferred, and none within a few km of a
     kept place, so that the budget is spread over the map rather than spent on one city's suburbs.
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
alternate name in Arabic; empty when there is none (the app then shows the Latin name). Nothing is transliterated. What
GeoNames keeps in its name fields that is no name, and what is no Arabic though in its letters, names.py says (26 December
2026); a name it changed is kept behind a '|' in the same field, for the search and for the places people have saved.

Each place's zone keeps the clock the app's own time-zone map gives its point (--tzmap=app/src/main/assets/tzmap.bin,
tools/geo/tzmap.py, numpy): GeoNames' zone is kept where it keeps the same clock, else the map's is written (all of
Xinjiang, for one, is Asia/Urumqi in GeoNames and Asia/Shanghai on the map, which the app uses for a chosen point).

usage: build_gazetteer.py [--budget=<bytes>] [--tzmap=<tzmap.bin>] <allCountries.zip> <alternateNamesV2.zip> <admin1CodesASCII.txt> <out.tsv.gz>
"""
import collections, io, math, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import names                    # noqa: E402
from worldbin import gzip_best  # noqa: E402  (zopfli when installed)

BUDGET = 1_000_000
SPACING_KM = 4.0
SPACING_SECTION_KM = 1.5
SPACING_ARAB_KM = 2.5      # towns and villages of the Arab world (its small emirates' villages are close together)
ARAB_WEIGHT = 8            # an Arab region's share of the places against any other region's (select())
DISTRICTS_ARAB = 60        # at most this many districts added to one region of the Arab world
DISTRICTS_ELSEWHERE = 6    # and to one region elsewhere
TOWNS_PER_DISTRICT = 0.5   # in a region's own order, two districts after every town (while it has both)
DISTRICT_SHARE = 0.25      # a district counts as a quarter of a place in its region's share
ARAB_FLOOR = 24            # villages with only a Latin name fill an Arab region up to this many places, no further
REGIONS_FAIR = 30          # a country of more regions shares them as if it had sqrt(REGIONS_FAIR * its count)
MAX_TAKEN = 60_000         # more than any budget near 1 MB holds
DEAD = {'PPLQ', 'PPLW', 'PPLH', 'PPLCH'}
ALWAYS = {'PPLC', 'PPLA'}
# The Arab League's members (where an Arabic name is most wanted, and where GeoNames often has no population figures).
ARAB_WORLD = set('AE SA QA BH KW OM YE IQ SY JO LB PS EG LY TN DZ MA MR SD SO DJ KM'.split())


def opened(path, member):
    if path.endswith('.zip'):
        return io.TextIOWrapper(zipfile.ZipFile(path).open(member), encoding='utf-8')
    return open(path, encoding='utf-8')


def clean(s):
    return ' '.join(s.replace('\t', ' ').replace('\n', ' ').split())


def arabic_among(alternates, country):
    return next((n for n in map(clean, alternates.split(',')) if names.is_arabic(n, country)), '')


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
            if not names.is_arabic(n):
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


def load(all_countries, alternates, admin1_path):
    """The candidates: [gid, name, arabicName, lat, lon, cc, a1, pop, tz, elev, kind, fcode, GeoNames' own name, its own
    Arabic one] lists; with the regions' names (code -> (name, geonameId)) and Arabic names (code -> name)."""
    admin = {}
    for line in open(admin1_path, encoding='utf-8'):
        code, name, _ascii, gid = line.rstrip('\n').split('\t')
        admin[code] = (clean(name), int(gid))

    tagged = tagged_arabic(alternates)
    print(f'{len(tagged)} places with a name tagged "ar"', file=sys.stderr)
    places = []   # [gid, name, arabicName, lat, lon, cc, a1, pop, tz, elev, kind, fcode, name before, arabicName before]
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
            own = clean(p[1])
            name, behind = names.first_name(own)
            if name is None:        # an editor's note
                continue
            if names.scripts(name) - {'LATIN'} and names.scripts(clean(p[2])) == {'LATIN'}:
                name = clean(p[2])  # (its first name in another alphabet: GeoNames' plain Latin one)
            own_ar = next((n for n in (tagged.get(gid, ''), arabic_among(p[3], p[8]), behind) if names.is_arabic(n, p[8])), '')
            ar = names.arabic_name(own_ar, p[8])
            # A place GeoNames gives no population and no rank is a candidate only with an Arabic name, but in the Arab
            # world, where GeoNames often has no population figures, every village is (those without one only to bring
            # a region with few places up to ARAB_FLOOR: select).
            if pop <= 0 and fcode not in ALWAYS | {'PPLA2', 'PPLX'} and not ar and p[8] not in ARAB_WORLD:
                continue
            places.append([gid, name, ar, float(p[4]), float(p[5]), p[8], p[10], pop, p[17],
                           elev, 1 if fcode == 'PPLX' else 0, fcode, own, own_ar])
    print(f'{len(places)} candidates', file=sys.stderr)
    admin_ar = {code: names.region_name(tagged.get(gid, '')) for code, (_, gid) in admin.items()}
    return admin, admin_ar, places


def select(places):
    """[places] -> (those always kept, the others in the order they are taken until the budget is spent).

    The others are shared out region by region (first-level divisions, GeoNames' admin1), like water poured into a row
    of glasses: the next place is always the next one of the region that holds the fewest places for its weight, its
    always-kept places counted, a district as DISTRICT_SHARE of a place. So a region of villages without population
    figures (Ras Al Khaimah's) is no longer left with its seat alone while one city's suburbs (Abu Dhabi's 1,700
    districts, 544 of them kept in the first 0.35 list) take the budget. A region of the Arab world weighs ARAB_WEIGHT
    times another; a country of more than REGIONS_FAIR regions (Slovenia's 212 municipalities) shares them as if it had
    sqrt(REGIONS_FAIR x their number).

    A region's own order: its towns and villages, the most populous first (then, without a figure, the seats of
    districts, then those named in Arabic; outside the Arab world those named in Arabic come first), with
    1 / TOWNS_PER_DISTRICT districts (the most populous first) after each of them, at most DISTRICTS_ARAB districts in a
    region of the Arab world and DISTRICTS_ELSEWHERE (with a population figure only) in another. An Arab village with
    neither a population figure nor an Arabic name only brings its region up to ARAB_FLOOR places. A place is skipped
    when a kept one is within SPACING_KM (the Arab world's towns and villages: SPACING_ARAB_KM; districts:
    SPACING_SECTION_KM)."""
    import heapq
    base = [r for r in places if r[7] >= 15000 or r[11] in ALWAYS]
    rest = [r for r in places if not (r[7] >= 15000 or r[11] in ALWAYS)]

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
    count = collections.Counter()
    for r in base:
        count[(r[5], r[6])] += DISTRICT_SHARE if r[10] == 1 else 1
    queues = collections.defaultdict(lambda: ([], []))
    for r in rest:
        if r[10] == 1 and r[5] not in ARAB_WORLD and r[7] <= 0:
            continue
        queues[(r[5], r[6])][r[10]].append(r)
    regions = collections.Counter(reg[0] for reg in set(queues) | set(count))
    seat = {'PPLA2': 0, 'PPLA3': 1, 'PPLA4': 2, 'PPLA5': 3}

    def rank(r):
        # Outside the Arab world, those with an Arabic name first (the better known: they are named in Arabic because
        # someone wrote about them).
        return (r[7] <= 0, r[5] not in ARAB_WORLD and not r[2], -r[7], seat.get(r[11], 9), not r[2], r[0])
    state = {}
    heap = []
    for reg, (towns, districts) in queues.items():
        towns.sort(key=rank); districts.sort(key=rank)
        w = (ARAB_WEIGHT if reg[0] in ARAB_WORLD else 1) * min(1.0, math.sqrt(REGIONS_FAIR / regions[reg[0]]))
        cap = DISTRICTS_ARAB if reg[0] in ARAB_WORLD else DISTRICTS_ELSEWHERE
        spacing = SPACING_ARAB_KM if reg[0] in ARAB_WORLD else SPACING_KM
        state[reg] = [towns, districts, 0, 0, 0, 0, w, cap, spacing]   # next town, next district, towns kept, districts kept
        heapq.heappush(heap, (count[reg] / w, reg))

    def take(reg):
        """The region's next place that the spacing allows, or None when it has none left."""
        s = state[reg]
        towns, districts, cap = s[0], s[1], s[7]
        while True:
            d_left = s[3] < len(districts) and s[5] < cap
            t_left = s[2] < len(towns)
            if not d_left and not t_left:
                return None
            if d_left and (not t_left or s[4] >= TOWNS_PER_DISTRICT * (s[5] + 1)):
                r = districts[s[3]]; s[3] += 1
                if not near(r, SPACING_SECTION_KM):
                    s[5] += 1
                    return r
            else:
                r = towns[s[2]]; s[2] += 1
                if not r[2] and r[7] <= 0 and r[11] not in seat and count[reg] >= ARAB_FLOOR:
                    s[2] = len(towns)   # the rest are villages with only a Latin name: enough of them
                    continue
                if not near(r, s[8]):
                    s[4] += 1
                    return r

    order = []
    while heap and len(order) < MAX_TAKEN:
        _, reg = heapq.heappop(heap)
        r = take(reg)
        if r is None:
            continue
        keep(r); order.append(r)
        count[reg] += DISTRICT_SHARE if r[10] == 1 else 1
        heapq.heappush(heap, (count[reg] / state[reg][6], reg))
    return base, order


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

    admin, admin_ar, places = load(all_countries, alternates, admin1_path)

    def line(r):
        a1 = f'{r[5]}.{r[6]}'
        return '\t'.join(['', names.keep_old(r[1], r[12]), names.keep_old(r[2], r[13]), str(round(r[3] * 1e4) * 10), str(round(r[4] * 1e4) * 10), r[5], r[6],
                          admin.get(a1, ('', 0))[0], str(two_figures(r[7])), r[8], str(r[9]), str(r[10]), admin_ar.get(a1, '')])

    base, order = select(places)
    print(f'{len(base)} always kept, {len(order)} more after spacing', file=sys.stderr)
    # What the whole list alone can tell (names.shortened): the rows as they read in English, then in Arabic.
    chosen = base + order
    region = {id(r): admin.get(f'{r[5]}.{r[6]}', ('', 0))[0] for r in chosen}
    for r, n in zip(chosen, names.shortened([(r[5], region[id(r)], r[1]) for r in chosen])):
        r[1] = n
    for r, n in zip(chosen, names.shortened([(r[5], admin_ar.get(f'{r[5]}.{r[6]}') or region[id(r)], r[2] or r[1]) for r in chosen])):
        r[2] = n if r[2] else ''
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
