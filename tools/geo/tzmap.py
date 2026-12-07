#!/usr/bin/env python3
"""(0.35) tzmap.bin read in Python: the time zone at many points at once, as core/prayer/.../geo/TimeZoneMap.kt finds it.

Used by build_gazetteer.py (--tzmap) so that each place's zone keeps the clock the app's own map gives its point (GeoNames' zone
and the map's disagree in places: all of Xinjiang is Asia/Urumqi in GeoNames and Asia/Shanghai on the map).
Needs numpy. zones_at() follows TimeZoneMap.zoneAt: inside one polygon, its zone; inside two (a shared border's
simplification), the one the point is deeper inside; inside none, the nearest zone within 0.02 degree, else nautical
time.

usage: tzmap.py <tzmap.bin> <lat> <lon>
"""
import gzip, math, sys

import numpy as np

Q = 1e4
NEAR = 200.0


def _varint(b, i):
    v = 0; shift = 0
    while True:
        c = b[i]; i += 1
        v |= (c & 0x7f) << shift
        if c < 0x80:
            return v, i
        shift += 7


def _unzig(v):
    return (v >> 1) ^ -(v & 1)


def read(path):
    """(zones, polygons): each polygon (zone index, (minx, miny, maxx, maxy), [rings as (xs, ys) int arrays])."""
    b = gzip.open(path, 'rb').read()
    assert b[:4] == b'NTZ1', 'not a Noor time-zone map'
    i = 4
    nz, i = _varint(b, i)
    zones = []
    for _ in range(nz):
        n, i = _varint(b, i); zones.append(b[i:i + n].decode('utf-8')); i += n
    n, i = _varint(b, i)
    polys = []
    for _ in range(n):
        z, i = _varint(b, i)
        box = []
        for _ in range(4):
            v, i = _varint(b, i); box.append(_unzig(v))
        nr, i = _varint(b, i)
        rings = []
        for _ in range(nr):
            count, i = _varint(b, i)
            xs = np.empty(count, np.int64); ys = np.empty(count, np.int64)
            px = py = 0
            for k in range(count):
                v, i = _varint(b, i); px += _unzig(v)
                v, i = _varint(b, i); py += _unzig(v)
                xs[k] = px; ys[k] = py
            rings.append((xs, ys))
        polys.append((z, tuple(box), rings))
    return zones, polys


def ocean_zone(lon):
    n = max(-12, min(12, math.floor((lon + 7.5) / 15.0)))
    return 'Etc/GMT' if n == 0 else (f'Etc/GMT-{n}' if n > 0 else f'Etc/GMT+{-n}')


def _inside(rings, px, py):
    """Even-odd rule over all rings, for arrays of points (float64)."""
    c = np.zeros(px.shape, bool)
    with np.errstate(divide='ignore', invalid='ignore'):
        for xs, ys in rings:
            xj, yj = np.roll(xs, 1), np.roll(ys, 1)
            for xi_, yi_, xj_, yj_ in zip(xs.tolist(), ys.tolist(), xj.tolist(), yj.tolist()):
                if yi_ == yj_:
                    continue
                cross = (yi_ > py) != (yj_ > py)
                if not cross.any():
                    continue
                c ^= cross & (px < (xj_ - xi_) * (py - yi_) / (yj_ - yi_) + xi_)
    return c


def _edge_distance(rings, x, y, lat):
    k = max(0.01, math.cos(math.radians(lat)))
    best = float('inf')
    for xs, ys in rings:
        ax = (np.roll(xs, 1) - x) * k; ay = (np.roll(ys, 1) - y).astype(np.float64)
        bx = (xs - x) * k; by = (ys - y).astype(np.float64)
        dx = bx - ax; dy = by - ay
        ln = dx * dx + dy * dy
        with np.errstate(divide='ignore', invalid='ignore'):
            t = np.where(ln == 0, 0.0, np.clip(-(ax * dx + ay * dy) / ln, 0.0, 1.0))
        qx = ax + t * dx; qy = ay + t * dy
        best = min(best, float((qx * qx + qy * qy).min()))
    return math.sqrt(best)


def zones_at(path, lats, lons):
    """The zone at each point (lists of degrees), as TimeZoneMap.zoneAt."""
    zones, polys = read(path)
    lats = np.asarray(lats, np.float64); lons = np.asarray(lons, np.float64)
    x = np.rint(lons * Q).astype(np.int64); y = np.rint(lats * Q).astype(np.int64)
    n = len(x)
    first = np.full(n, -1, np.int64); count = np.zeros(n, np.int32)
    more = {}                      # point -> the other polygons it is inside
    for pi, (z, (mnx, mny, mxx, mxy), rings) in enumerate(polys):
        idx = np.nonzero((x >= mnx) & (x <= mxx) & (y >= mny) & (y <= mxy))[0]
        if len(idx) == 0:
            continue
        ins = idx[_inside(rings, x[idx].astype(np.float64), y[idx].astype(np.float64))]
        for i in ins[count[ins] > 0].tolist():
            more.setdefault(i, []).append(pi)
        first[ins[first[ins] < 0]] = pi
        count[ins] += 1
    out = [None] * n
    for i in range(n):
        c = count[i]
        if c == 1:
            out[i] = zones[polys[first[i]][0]]
        elif c > 1:
            # Inside two (a shared border's simplification): the one the point is deeper inside (the first on a tie).
            xi, yi, la = int(x[i]), int(y[i]), float(lats[i])
            best = max([int(first[i])] + more[i], key=lambda pi: (_edge_distance(polys[pi][2], xi, yi, la), -pi))
            out[i] = zones[polys[best][0]]
        else:
            out[i] = _nearest(zones, polys, int(x[i]), int(y[i]), float(lats[i]), float(lons[i]))
    return out


def _nearest(zones, polys, x, y, lat, lon):
    """In no zone (a sliver between two borders, a coast's edge): the nearest within 0.02 degree, else nautical time."""
    near = -1; near_d = NEAR
    for pi, (z, (mnx, mny, mxx, mxy), rings) in enumerate(polys):
        if x < mnx - NEAR or y < mny - NEAR or x > mxx + NEAR or y > mxy + NEAR:
            continue
        d = _edge_distance(rings, x, y, lat)
        if d < near_d:
            near_d = d; near = pi
    return zones[polys[near][0]] if near >= 0 else ocean_zone(lon)


if __name__ == '__main__':
    if len(sys.argv) != 4:
        raise SystemExit(__doc__)
    print(zones_at(sys.argv[1], [float(sys.argv[2])], [float(sys.argv[3])])[0])
