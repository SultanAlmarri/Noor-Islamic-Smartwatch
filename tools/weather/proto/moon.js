// The Moon for the prototype: Meeus, Astronomical Algorithms, chapters 47 and 48 (the main terms: about 0.05° in
// position, a minute or two in rise and set). The app uses Minhad's own astronomy in core/prayer instead.
const MOON = (() => {
  const R = Math.PI / 180, sn = x => Math.sin(x * R), cs = x => Math.cos(x * R), nrm = x => ((x % 360) + 360) % 360;
  const LON = [[0, 0, 1, 0, 6288774, -20905355], [2, 0, -1, 0, 1274027, -3699111], [2, 0, 0, 0, 658314, -2955968], [0, 0, 2, 0, 213618, -569925],
    [0, 1, 0, 0, -185116, 48888], [0, 0, 0, 2, -114332, -3149], [2, 0, -2, 0, 58793, 246158], [2, -1, -1, 0, 57066, -152138], [2, 0, 1, 0, 53322, -170733],
    [2, -1, 0, 0, 45758, -204586], [0, 1, -1, 0, -40923, -129620], [1, 0, 0, 0, -34720, 108743], [0, 1, 1, 0, -30383, 104755], [2, 0, 0, -2, 15327, 10321],
    [0, 0, 1, 2, -12528, 0], [0, 0, 1, -2, 10980, 79661], [4, 0, -1, 0, 10675, -34782], [0, 0, 3, 0, 10034, -23210], [4, 0, -2, 0, 8548, -21636],
    [2, 1, -1, 0, -7888, 24208], [2, 1, 0, 0, -6766, 30824], [1, 0, -1, 0, -5163, -8379], [1, 1, 0, 0, 4987, -16675], [2, -1, 1, 0, 4036, -12831]];
  const LAT = [[0, 0, 0, 1, 5128122], [0, 0, 1, 1, 280602], [0, 0, 1, -1, 277693], [2, 0, 0, -1, 173237], [2, 0, -1, 1, 55413], [2, 0, -1, -1, 46271],
    [2, 0, 0, 1, 32573], [0, 0, 2, 1, 17198], [2, 0, 1, -1, 9266], [0, 0, 2, -1, 8822], [2, -1, 0, -1, 8216], [2, 0, -2, -1, 4324], [2, 0, 1, 1, 4200]];
  // JD from a UTC time in milliseconds
  const jd = ms => ms / 86400000 + 2440587.5;
  function at(ms) {
    const T = (jd(ms) - 2451545) / 36525;
    const Lp = 218.3164477 + 481267.88123421 * T, D = 297.8501921 + 445267.1114034 * T, M = 357.5291092 + 35999.0502909 * T;
    const Mp = 134.9633964 + 477198.8675055 * T, F = 93.2720950 + 483202.0175233 * T, E = 1 - 0.002516 * T;
    let l = 0, r = 0, b = 0;
    for (const [d, m, mp, f, sl, sr] of LON) { const a = d * D + m * M + mp * Mp + f * F, e = Math.abs(m) === 1 ? E : 1; l += sl * e * sn(a); r += sr * e * cs(a); }
    for (const [d, m, mp, f, sb] of LAT) { const a = d * D + m * M + mp * Mp + f * F, e = Math.abs(m) === 1 ? E : 1; b += sb * e * sn(a); }
    const lam = nrm(Lp + l / 1e6), bet = b / 1e6, dist = 385000.56 + r / 1000;
    const C = (1.914602 - 0.004817 * T) * sn(M) + 0.019993 * sn(2 * M) + 0.000289 * sn(3 * M), sunLam = nrm(280.46646 + 36000.76983 * T + C);
    const i = 180 - D - 6.289 * sn(Mp) + 2.1 * sn(M) - 1.274 * sn(2 * D - Mp) - 0.658 * sn(2 * D) - 0.214 * sn(2 * Mp) - 0.11 * sn(D);
    const eps = 23.439291 - 0.0130042 * T;
    const ra = Math.atan2(sn(lam) * cs(eps) - Math.tan(bet * R) * sn(eps), cs(lam)) / R, dec = Math.asin(sn(bet) * cs(eps) + cs(bet) * sn(eps) * sn(lam)) / R;
    return { lam, bet, dist, elong: nrm(lam - sunLam), illum: (1 + cs(i)) / 2, ra, dec, gmst: nrm(280.46061837 + 360.98564736629 * (jd(ms) - 2451545)) };
  }
  // height above the horizon (topocentric, the Moon's centre) and the bearing from north
  function sky(ms, lat, lon) {
    const m = at(ms), H = m.gmst + lon - m.ra;
    const alt = Math.asin(sn(lat) * sn(m.dec) + cs(lat) * cs(m.dec) * cs(H)) / R;
    const az = nrm(Math.atan2(-cs(m.dec) * sn(H), sn(m.dec) * cs(lat) - cs(m.dec) * sn(lat) * cs(H)) / R);
    const par = Math.asin(6378.14 / m.dist) / R;
    return { alt: alt - par * cs(alt), az, m };
  }
  // the upper limb on the horizon with refraction: the centre at about -0.83° topocentric
  function riseSet(dayStartMs, lat, lon) {
    const h0 = -0.833, out = { rise: null, set: null }; let prev = sky(dayStartMs, lat, lon).alt - h0;
    for (let k = 1; k <= 288; k++) {
      const t = dayStartMs + k * 300000, v = sky(t, lat, lon).alt - h0;
      if (prev < 0 && v >= 0 && out.rise === null) out.rise = t - 300000 * v / (v - prev);
      if (prev >= 0 && v < 0 && out.set === null) out.set = t - 300000 * v / (v - prev);
      prev = v;
    }
    return out;
  }
  // the next moments the Moon is new, at first quarter, full, at last quarter (elongation 0, 90, 180, 270)
  function phases(fromMs, n) {
    const out = []; let t = fromMs, e0 = at(t).elong;
    while (out.length < n) {
      const t1 = t + 3600000 * 6, e1 = at(t1).elong;
      for (const q of [0, 90, 180, 270]) {
        const a = nrm(e0 - q + 180) - 180, b = nrm(e1 - q + 180) - 180;   // signed distance to the phase, through 0 going up
        if (a < 0 && b >= 0 && b - a < 90) {
          let lo = t, hi = t1; for (let j = 0; j < 30; j++) { const mid = (lo + hi) / 2; (nrm(at(mid).elong - q + 180) - 180 < 0) ? lo = mid : hi = mid; }
          out.push({ q, t: (lo + hi) / 2 });
        }
      }
      t = t1; e0 = e1;
    }
    return out;
  }
  function lastNew(ms) { let t = ms; while (at(t).elong > 12) t -= 86400000 / 2; return phases(t - 86400000 * 2, 4).filter(p => p.q === 0 && p.t <= ms).pop()?.t ?? ms; }
  return { at, sky, riseSet, phases, lastNew };
})();
