#!/usr/bin/env python3
"""Mends the names of the list Minhad ships (shared/src/main/assets/gazetteer.bin) by the rules of names.py, without
building a new one from today's GeoNames, which would change the places in it too.

Only the names change (the two of the place, and its region's Arabic one), and the rows that are no place go. Every other field, every other row and their order stay
byte for byte, and with the points the ids of the places people have saved (SavedPlace.idOf is made of the point).

usage: mend_names.py [--zipalign=<the Android SDK's zipalign>] <gazetteer.bin> <out.bin> [<what changed.txt>]
(zipalign -z holds the same zopfli that worldbin.gzip_best wants, for a PC that has no Python package of it.)
"""
import gzip, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import names                                    # noqa: E402
from worldbin import gzip_best                  # noqa: E402

NAME, NAME_AR, COUNTRY, REGION, REGION_AR = 1, 2, 5, 7, 12


def mend(row):
    """The row with its names mended, or None where it is no place. (Of names mended before, the one shown is looked at.)"""
    r = list(row)
    (old, *before), (old_ar, *before_ar) = r[NAME].split('|'), r[NAME_AR].split('|')
    new, behind = names.first_name(old)
    if new is None:
        return None
    r[NAME] = '|'.join([names.keep_old(new, old)] + before)
    r[NAME_AR] = '|'.join([names.keep_old(names.arabic_name(old_ar or behind, r[COUNTRY]), old_ar)] + before_ar)
    r[REGION_AR] = names.region_name(r[REGION_AR])
    return r


def shorten(rows):
    """What only the whole list can tell (names.shortened), in place: the rows as they read in English, then in Arabic."""
    def shown(r, field):
        return r[field].split('|')[0]
    for field, read in ((NAME, lambda r: (r[COUNTRY], r[REGION], shown(r, NAME))),
                        (NAME_AR, lambda r: (r[COUNTRY], r[REGION_AR] or r[REGION], shown(r, NAME_AR) or shown(r, NAME)))):
        for r, n in zip(rows, names.shortened([read(r) for r in rows])):
            old, *before = r[field].split('|')
            if old:                                 # (a row without an Arabic name reads its Latin one)
                r[field] = '|'.join([names.keep_old(n, old)] + before)


def main(args):
    zipalign = None
    if args and args[0].startswith('--zipalign='):
        zipalign = args.pop(0)[len('--zipalign='):]
    if len(args) not in (2, 3):
        raise SystemExit(__doc__)
    lines = gzip.decompress(open(args[0], 'rb').read()).decode('utf-8').split('\n')
    rows = [l.split('\t') for l in lines if l]
    mended = [mend(r) for r in rows]
    out = [m for m in mended if m is not None]
    shorten(out)
    told = ['\t'.join([r[COUNTRY], r[REGION], r[REGION_AR], r[NAME], r[NAME_AR], '->', *(['no place'] if m is None else [m[REGION_AR], m[NAME], m[NAME_AR]])])
            for r, m in zip(rows, mended) if m != r]
    raw = ('\n'.join('\t'.join(r) for r in out) + '\n').encode('utf-8')
    body = gzip_best(raw, zipalign)
    if gzip.decompress(body) != raw:
        raise SystemExit('gzip round trip failed')
    open(args[1], 'wb').write(body)
    if len(args) == 3:
        open(args[2], 'w', encoding='utf-8', newline='\n').write('\n'.join(told) + '\n')
    print(f'{len(rows)} places, {len(told)} changed, {len(rows) - len(out)} left out -> {args[1]}: {len(body)} bytes')


if __name__ == '__main__':
    main(sys.argv[1:])
