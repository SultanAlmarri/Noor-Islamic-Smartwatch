#!/usr/bin/env python3
"""
The independent reference for the Moon (0.27): what Minhad's own lunar ephemeris (core/prayer, astro/Moon.kt: Meeus's
chapters 47, 48, 14 and 53 with the SPA Sun) is tested against. Nothing here uses Minhad's formulas.

  - positions: JPL's DE421 ephemeris through Skyfield (topocentric, apparent: light time, aberration, deflection,
    precession-nutation, the true equator and equinox of date; WGS84 places at sea level);
  - the Moon's orientation (its pole, its face, the libration): JPL's lunar principal-axis orientation for DE421
    (NAIF kernels moon_pa_de421_1900-2050.bpc and moon_080317.tf, frame MOON_ME_DE421: the mean-Earth/polar-axis
    frame, the frame the Moon's maps are made in);
  - the phase moments: Skyfield's almanac.moon_phases (apparent geocentric ecliptic longitudes of date);
  - moonrise and moonset: the moment the Moon's upper limb stands on the true horizon with the standard 34' of
    refraction (the almanacs' definition: the topocentric airless altitude of the centre is -(34' + its topocentric
    semidiameter)), found on DE421.

Requires: pip install skyfield skyfield-data (skyfield-data carries de421.bsp and finals2000A.all) and the two NAIF
kernels, fetched once into a folder of their own:
  curl -O https://naif.jpl.nasa.gov/pub/naif/generic_kernels/pck/moon_pa_de421_1900-2050.bpc
  curl -O https://naif.jpl.nasa.gov/pub/naif/generic_kernels/fk/satellites/moon_080317.tf
Run: python3 tools/moon/moon_reference.py <folder with the two kernels>
Writes core/prayer/src/test/resources/moon/{positions,risesets,phases}.csv.

Angles on the sky ("from the zenith") are measured as a person sees them, looking at the Moon: from the direction to the
zenith, counter-clockwise (towards the left), degrees 0..360. The bright limb is the direction from the Moon's centre
towards the Sun along the sky; the axis is the Moon's north pole (IAU) as seen projected on its disc.
"""
import datetime
import math
import os
import sys

import numpy as np
import skyfield_data
from skyfield import almanac
from skyfield.api import load, wgs84
from skyfield.planetarylib import PlanetaryConstants
from skyfield.searchlib import find_discrete

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', 'core', 'prayer', 'src', 'test', 'resources', 'moon')
KERNELS = sys.argv[1] if len(sys.argv) > 1 else '.'

DATA = os.path.join(os.path.dirname(skyfield_data.__file__), 'data')
eph = load(os.path.join(DATA, 'de421.bsp'))
ts = load.timescale(builtin=True)
earth, moon, sun = eph['earth'], eph['moon'], eph['sun']
pc = PlanetaryConstants()
pc.read_text(load(os.path.join(KERNELS, 'moon_080317.tf')))
pc.read_binary(load(os.path.join(KERNELS, 'moon_pa_de421_1900-2050.bpc')))
moon_me = pc.build_frame_named('MOON_ME_DE421')

PLACES = [
    ('dubai', 25.2048, 55.2708), ('makkah', 21.4225, 39.8262), ('london', 51.5074, -0.1278),
    ('reykjavik', 64.1466, -21.9426), ('sydney', -33.8688, 151.2093),
]
R_MOON = 1737.4  # km, IAU mean radius


def sky_angle(m, v, up):
    """Angle of direction v projected on the sky at m, from the projected zenith, counter-clockwise as seen (deg)."""
    m = m / np.linalg.norm(m)
    zp = up - np.dot(up, m) * m
    zp /= np.linalg.norm(zp)
    right = np.cross(m, zp)  # in east-north-up, looking along m with zp up: the right-hand side (south, up -> west)
    vp = v - np.dot(v, m) * m
    return math.degrees(math.atan2(-np.dot(vp, right), np.dot(vp, zp))) % 360.0


def at_unix(u):
    return ts.from_datetime(datetime.datetime.fromtimestamp(u, datetime.timezone.utc))


def row(lat, lon, t):
    top = wgs84.latlon(lat, lon, 0.0)
    obs = earth + top
    am = obs.at(t).observe(moon).apparent()
    asun = obs.at(t).observe(sun).apparent()
    alt, az, dist = am.altaz()
    alt_app, _, _ = am.altaz(temperature_C=10.0, pressure_mbar=1010.0)
    # The place's own frame. Skyfield's rotation_at gives the altazimuth axes north, east, up (a left-handed set: checked
    # below against altaz()); they are turned here into east, north, up, right-handed, for the cross product.
    R0 = top.rotation_at(t)
    P = np.array([[0.0, 1.0, 0.0], [1.0, 0.0, 0.0], [0.0, 0.0, 1.0]])
    R = P @ R0
    m = R @ am.position.km
    s = R @ asun.position.km
    up = np.array([0.0, 0.0, 1.0])
    ca = math.cos(alt.radians)
    check = np.array([ca * math.sin(az.radians), ca * math.cos(az.radians), math.sin(alt.radians)])
    assert np.linalg.norm(m / np.linalg.norm(m) - check) < 1e-9, 'the local frame is not east, north, up'
    sa, sz, _ = asun.altaz()
    cs = math.cos(sa.radians)
    assert np.linalg.norm(s / np.linalg.norm(s) - np.array([cs * math.sin(sz.radians), cs * math.cos(sz.radians), math.sin(sa.radians)])) < 1e-9
    # The Moon's pole and the direction from the Moon to the observer, in the Moon's own frame at the moment the light
    # left it.
    Rm = moon_me.rotation_at(ts.tt_jd(t.tt - am.light_time))
    pole = R @ Rm[2]
    to_obs = Rm @ (-am.position.km)
    lib_lon = math.degrees(math.atan2(to_obs[1], to_obs[0]))
    lib_lat = math.degrees(math.asin(to_obs[2] / np.linalg.norm(to_obs)))
    moon_to_sun = s - m
    i = math.degrees(math.acos(np.dot(moon_to_sun, -m) / np.linalg.norm(moon_to_sun) / np.linalg.norm(m)))
    k = (1 + math.cos(math.radians(i))) / 2
    return (alt.degrees, alt_app.degrees, az.degrees, dist.km, math.degrees(math.asin(R_MOON / dist.km)), k, i,
            sky_angle(m, s, up), sky_angle(m, pole, up), lib_lon, lib_lat)


def positions():
    # Moments through 2026 and into 2027: every 1.93 days plus 1 h 17 min, so the hours of the day and the phases mix.
    start = datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc).timestamp()
    rows = []
    for j in range(200):
        u = round(start + j * (1.93 * 86400 + 4620))
        t = at_unix(u)
        for (name, lat, lon) in PLACES:
            rows.append((name, u) + row(lat, lon, t))
    with open(os.path.join(OUT, 'positions.csv'), 'w') as f:
        f.write('# DE421 via Skyfield (tools/moon/moon_reference.py). place,unix,alt_airless,alt_refracted_10C_1010mb,az,'
                'distance_km_topocentric,semidiameter,illuminated,phase_angle,bright_limb_from_zenith,axis_from_zenith,'
                'libration_lon,libration_lat (topocentric)\n')
        for r in rows:
            f.write(r[0] + ',' + str(r[1]) + ',' + ','.join('%.6f' % x for x in r[2:]) + '\n')
    print('positions', len(rows))


def risesets():
    t0, t1 = ts.utc(2026, 1, 1), ts.utc(2027, 1, 1)
    out = []
    for (name, lat, lon) in PLACES:
        obs = earth + wgs84.latlon(lat, lon, 0.0)

        def up(t):
            alt, _, dist = obs.at(t).observe(moon).apparent().altaz()
            return alt.degrees > -(34.0 / 60.0) - np.degrees(np.arcsin(R_MOON / dist.km))
        up.step_days = 0.004  # under 6 minutes: no brief dip at Reykjavik is stepped over
        times, ups = find_discrete(t0, t1, up)
        for t, u in zip(times, ups):
            out.append((name, t.utc_datetime().timestamp(), 'rise' if u else 'set'))
    with open(os.path.join(OUT, 'risesets.csv'), 'w') as f:
        f.write("# DE421 via Skyfield: the upper limb on the true horizon with 34' of refraction. place,unix,rise|set\n")
        for r in out:
            f.write('%s,%.1f,%s\n' % r)
    print('risesets', len(out))


def phases():
    t, y = almanac.find_discrete(ts.utc(2025, 12, 1), ts.utc(2028, 1, 1), almanac.moon_phases(eph))
    with open(os.path.join(OUT, 'phases.csv'), 'w') as f:
        f.write('# DE421 via Skyfield almanac.moon_phases: unix,phase (0 new, 1 first quarter, 2 full, 3 last quarter)\n')
        for ti, yi in zip(t, y):
            f.write('%.1f,%d\n' % (ti.utc_datetime().timestamp(), yi))
    print('phases', len(t))


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    positions()
    risesets()
    phases()
