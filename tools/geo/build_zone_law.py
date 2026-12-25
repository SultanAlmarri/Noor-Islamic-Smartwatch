#!/usr/bin/env python3
"""The newest laws of the clock, for the zones Minhad uses: ZoneLawData.kt (core/prayer), read by ZoneLaw.kt.

Source: IANA's time zone database (https://www.iana.org/time-zones), in the public domain by its own LICENSE file. Fetch a
release's tzdata<version>.tar.gz, compile it with IANA's own compiler, and run this over the result:

    zic -b slim -d compiled africa antarctica asia australasia europe northamerica southamerica etcetera backward
    python3 build_zone_law.py compiled names.txt 2026f ZoneLawData.kt      (names.txt: the zones of the place list and the map)

With --old, the laws of an older release, change by change to 2037, only of the zones whose clock differs from the newest (for the tests):

    python3 build_zone_law.py --old compiled-2022a compiled 2022a names.txt >> old-laws.txt

A line is one law: its zones | minutes ahead of UTC on 1 January 2020 | each later change that is not the yearly rule's
(minutes since 1970 in base 36 : minutes ahead of UTC from then) | the yearly rule, as POSIX writes it, from then on (or none).
"""
import datetime as dt
import os
import re
import struct
import sys

FROM = 1577836800  # 1 January 2020, UTC: Minhad shows no older day's times by a place's clock


def read(path):
    """The changes of a compiled zone (TZif version 2 or later, RFC 8536): [(second, seconds ahead of UTC)], the first offset, the yearly rule."""
    b = open(path, "rb").read()

    def head(p):
        assert b[p:p + 4] == b"TZif", path
        return struct.unpack(">6l", b[p + 20:p + 44])

    ut, std, leap, times, types, chars = head(0)
    p = 44 + times * 5 + types * 6 + chars + leap * 8 + std + ut
    ut, std, leap, times, types, chars = head(p)
    p += 44
    at = struct.unpack(f">{times}q", b[p:p + 8 * times]); p += 8 * times
    kind = b[p:p + times]; p += times
    off = [struct.unpack(">lBB", b[p + 6 * i:p + 6 * i + 6])[0] for i in range(types)]; p += 6 * types + chars + leap * 12 + std + ut
    foot = b[p:].decode().strip("\n")
    return [(t, off[k]) for t, k in zip(at, kind)], off[0], foot


NAME = r"(?:[A-Za-z]{3,}|<[^>]+>)"


def rule(foot):
    """(standard, summer, begins, ends) of a POSIX rule with a summer time, in seconds; (standard,) of one without."""
    m = re.fullmatch(rf"{NAME}([-+]?[\d:]+)(?:{NAME}([-+]?[\d:]+)?,([MJ][^,]+),([MJ][^,]+))?", foot)
    assert m, foot

    def sec(s):
        g = -1 if s.startswith("-") else 1
        q = [int(x) for x in s.lstrip("+-").split(":")] + [0, 0]
        return g * (q[0] * 3600 + q[1] * 60 + q[2])
    s = -sec(m.group(1))
    if not m.group(3):
        return (s,)

    def day(x):
        d, _, t = x.partition("/")
        return d, sec(t) if t else 7200
    return s, -sec(m.group(2)) if m.group(2) else s + 3600, day(m.group(3)), day(m.group(4))


def day_of(year, d):
    """Days since 1970 of a rule's day: "M10.5.4", the 5th (that is, the last) Thursday of October; "J80", the 80th of a year without 29 February."""
    if d[0] == "J":
        return (dt.date(2021, 1, 1) + dt.timedelta(days=int(d[1:]) - 1)).replace(year=year).toordinal() - dt.date(1970, 1, 1).toordinal()
    mo, w, wd = map(int, d[1:].split("."))
    first = dt.date(year, mo, 1)
    d = first + dt.timedelta(days=(wd - first.isoweekday() % 7) % 7 + 7 * (w - 1))
    while d.month != mo:
        d -= dt.timedelta(days=7)
    return (d - dt.date(1970, 1, 1)).days


def by_rule(r, year):
    """The two changes of a year by a rule with a summer time."""
    s, u, a, b = r
    return sorted([(day_of(year, a[0]) * 86400 + a[1] - s, u), (day_of(year, b[0]) * 86400 + b[1] - u, s)])


def changes(path, until):
    """Every change of a zone's clock from [FROM] on, to the end of the year [until]: (offset on FROM, [(second, offset)], the index the rule begins at)."""
    at, first, foot = read(path)
    r = rule(foot)
    last = at[-1][0] if at else -(1 << 62)
    said = [(t, o) for t, o in at]
    ruled = [] if len(r) == 1 else [c for y in range(1970, until + 1) for c in by_rule(r, y) if c[0] > last]
    now = first
    out = []
    n = None
    for i, (t, o) in enumerate(said + ruled):
        if t <= FROM:
            now = o
            continue
        if i >= len(said) and n is None:
            n = len(out)
        if o != (out[-1][1] if out else now):
            out.append((t, o))
    if not said and not ruled:
        now = r[0]
    if len(r) == 1:
        assert (out[-1][1] if out else now) == r[0], path
    return now, out, len(out) if n is None else n, foot


def b36(n):
    s = ""
    while n:
        n, d = divmod(n, 36)
        s = "0123456789abcdefghijklmnopqrstuvwxyz"[d] + s
    return s or "0"


def line(path, until=None):
    """A law as it is written; with [until], every change to the end of that year and no rule."""
    now, out, n, foot = changes(path, until or 2100)
    if until:
        n, foot = len(out), "UTC0"
    for t, o in out:
        assert t % 60 == 0 and o % 60 == 0, path
    summer = foot if len(rule(foot)) > 1 else ""
    assert "J" not in summer, path  # (YearlyRule.kt reads none: no zone has had such a rule since Iran's)
    return f"{now // 60}|" + " ".join(f"{b36(t // 60)}:{o // 60}" for t, o in out[:n]) + "|" + summer


def main(a):
    if a[0] == "--old":
        _, old, new, version, names = a
        for z in open(names, encoding="utf8").read().split():
            p = f"{old}/{z}"
            if not os.path.isfile(p):
                print(f"{version} {z}|unknown")
            elif changes(p, 2037)[:2] != changes(f"{new}/{z}", 2037)[:2]:
                print(f"{version} {z}|{line(p, 2037)}")
        return
    compiled, names, version, out = a
    laws = {}
    for z in open(names, encoding="utf8").read().split():
        laws.setdefault(line(f"{compiled}/{z}"), []).append(z)
    text = "\n".join(f"{' '.join(zs)}|{l}" for l, zs in laws.items())
    assert "$" not in text and '"""' not in text
    with open(out, "w", encoding="utf8", newline="\n") as f:
        f.write(f'''package com.noor.prayer.geo

/**
 * The laws of the clock in the {sum(map(len, laws.values()))} zones Minhad uses, {len(laws)} of them, from 2020 on, by the release {version} of IANA's time zone database (public
 * domain). Written by tools/geo/build_zone_law.py, which says how a line is read; never by hand. Read by [ZoneLaw].
 */
internal object ZoneLawData {{
    const val VERSION = "{version}"
    const val LAWS = """{text}"""
}}
''')
    print(f"{version}: {sum(map(len, laws.values()))} zones, {len(laws)} laws, {len(text)} bytes")


if __name__ == "__main__":
    main(sys.argv[1:])
