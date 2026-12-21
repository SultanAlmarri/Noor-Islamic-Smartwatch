// (0.23) The Sun's path for the benches: a port of the app's SunPanorama.kt and SkyGeometry / SimpleArch (0.27: the one path).
// Shared by the Medium bench (tools/skybench/render.js) and the High bench (tools/sky3d/bench.js).
// The Sun's position comes from the Astronomical Almanac's low-precision formulas (about 0.01°; the app uses SPA).
// An equal-angle picture facing the noon Sun, one scale (px per degree) across and up, never mirrored.
(function (root) {
  const DEG = Math.PI / 180;
  const wrap = (a) => { let x = a % 360; if (x > 180) x -= 360; if (x <= -180) x += 360; return x; };

  /** [elevation, azimuth from north towards east] (degrees) at unix ms. */
  function sun(ms, lat, lon) {
    const n = ms / 86400000 + 2440587.5 - 2451545.0;
    const g = (357.528 + 0.9856003 * n) * DEG;
    const lam = (280.460 + 0.9856474 * n + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)) * DEG;
    const eps = (23.439 - 0.0000004 * n) * DEG;
    const ra = Math.atan2(Math.cos(eps) * Math.sin(lam), Math.cos(lam));
    const dec = Math.asin(Math.sin(eps) * Math.sin(lam));
    const h = ((18.697374558 + 24.06570982441908 * n) * 15 + lon) * DEG - ra;
    const p = lat * DEG;
    const el = Math.asin(Math.sin(p) * Math.sin(dec) + Math.cos(p) * Math.cos(dec) * Math.cos(h));
    const az = Math.atan2(Math.sin(h), Math.cos(h) * Math.sin(p) - Math.tan(dec) * Math.cos(p)) / DEG + 180;
    return [el / DEG, ((az % 360) + 360) % 360];
  }

  // LivingSky.horizonLift: the Sun's visible upper edge, lifted by the air near the horizon.
  const refr = (e) => { const h = Math.max(e, -1.9); return 1.02 / Math.tan((h + 10.3 / (h + 5.11)) * DEG) / 60; };
  function apparent(el) {
    if (el >= -0.8333) return el + refr(el) * (0.5667 / refr(-0.8333)) + 0.2667;
    const t = Math.min(1, Math.max(0, (el + 4) / (4 - 0.8333)));
    return el + 0.8333 * t * t * (3 - 2 * t);
  }

  /**
   * The day's track: startMs (local midnight), lat, lon; events: {FAJR, SHURUQ, MAGHRIB, ISHA} as fractions of the day
   * (any may be missing). Returns { fr, el, across, facingNorth, travel, start, end, across bounds, highest, lowest }.
   */
  function track(startMs, lat, lon, events) {
    const fr = [], el = [], az = [];
    const coarse = []; for (let m = 0; m <= 1440; m += 6) coarse.push(m);
    let top = 0, topEl = -99;
    coarse.forEach((m) => { const s = sun(startMs + m * 60000, lat, lon); if (s[0] > topEl) { topEl = s[0]; top = m; } });
    const mins = topEl > 70 ? coarse.filter(m => m <= top - 60 || m >= top + 60).concat(Array.from({ length: 119 }, (_, i) => top - 59 + i)).sort((a, b) => a - b) : coarse;
    mins.forEach((m) => { const s = sun(startMs + m * 60000, lat, lon); fr.push(m / 1440); el.push(s[0]); az.push(s[1]); });
    const n = fr.length;
    let ti = 0; for (let i = 0; i < n; i++) if (el[i] > el[ti]) ti = i;
    const NZ = 89;
    let noonAz;
    if (el[ti] < NZ) noonAz = az[ti];
    else {
      let later = n - 1; for (let i = ti; i < n; i++) if (el[i] < NZ - 4) { later = i; break; }
      let earlier = 0; for (let i = ti; i >= 0; i--) if (el[i] < NZ - 4) { earlier = i; break; }
      noonAz = Math.cos(az[later] * DEG) + Math.cos(az[earlier] * DEG) > 0 ? 0 : 180;
    }
    const facingNorth = Math.cos(noonAz * DEG) > 0, facing = facingNorth ? 0 : 180, travel = facingNorth ? -1 : 1;
    const step = (d) => (Math.abs(d) > 90 && d * travel < 0 ? d + 360 * travel : d);
    const acr = new Array(n).fill(NaN), ok = el.map(e => e < NZ);
    let first = ti, best = 1e9; for (let i = 0; i < n; i++) if (ok[i] && Math.abs(i - ti) < best) { best = Math.abs(i - ti); first = i; }
    acr[first] = wrap(az[first] - facing);
    let last = first; for (let i = first + 1; i < n; i++) if (ok[i]) { acr[i] = acr[last] + step(wrap(az[i] - az[last])); last = i; }
    last = first; for (let i = first - 1; i >= 0; i--) if (ok[i]) { acr[i] = acr[last] - step(wrap(az[last] - az[i])); last = i; }
    for (let i = 0; i < n; i++) if (isNaN(acr[i])) {
      let a = i; while (a >= 0 && isNaN(acr[a])) a--; let b = i; while (b < n && isNaN(acr[b])) b++;
      acr[i] = a >= 0 && b < n ? acr[a] + (acr[b] - acr[a]) * (fr[i] - fr[a]) / (fr[b] - fr[a]) : a >= 0 ? acr[a] : b < n ? acr[b] : 0;
    }
    const noonF = fr[ti], hour = 1 / 24;
    let s = events.FAJR ?? (events.SHURUQ !== undefined ? events.SHURUQ - hour : undefined); if (!(s > 0 && s < noonF)) s = 0;
    let e = events.ISHA ?? (events.MAGHRIB !== undefined ? events.MAGHRIB + hour : undefined); if (!(e < 1 && e > noonF)) e = 1;
    const lerp = (v, f) => {
      if (f <= fr[0]) return v[0]; if (f >= fr[n - 1]) return v[n - 1];
      let lo = 0, hi = n - 1; while (hi - lo > 1) { const m = (lo + hi) >> 1; if (fr[m] <= f) lo = m; else hi = m; }
      return v[lo] + (v[hi] - v[lo]) * (f - fr[lo]) / (fr[hi] - fr[lo]);
    };
    const T = { fr, el, across: acr, facingNorth, travel, start: s, end: e, noonF, events, maxEl: Math.max(...el), minEl: Math.min(...el), acrossAt: f => lerp(acr, f), elAt: f => lerp(el, f) };
    let a = Math.min(T.acrossAt(s), T.acrossAt(e)), b = Math.max(T.acrossAt(s), T.acrossAt(e));
    let hi = Math.max(T.elAt(s), T.elAt(e)), lo = Math.min(T.elAt(s), T.elAt(e));
    for (let i = 0; i < n; i++) if (fr[i] >= s && fr[i] <= e) { a = Math.min(a, acr[i]); b = Math.max(b, acr[i]); hi = Math.max(hi, el[i]); lo = Math.min(lo, el[i]); }
    Object.assign(T, { acrossMin: a, acrossMax: b, highest: hi, lowest: lo });
    return T;
  }

  // (0.23; 0.27) SimpleArch.kt: the one path. One fixed half-sine arch to the arch's top, its ends where the Sun really
  // rises and sets on a fixed scale (half the width = 135 degrees from the noon Sun), evenly in time, standing on the seen
  // horizon (`rim`: the crest's height over the true horizon in screen widths at even steps across, or null); under the
  // horizon the Sun's real depth on the arch's own vertical scale (smaller only where Fajr and Isha would not fit), Fajr
  // and Isha at their real azimuths, and on, softly deeper, to the edges; polar day and night fallbacks.
  function simpleArch(T, w, hy, arcTop, ground, rim, sunR = 0) {
    const HALF = 135, MARGIN = 0.03, EDGE = 0.04, GAP = 0.03, FIT = 0.62, CAP = 0.88, MAX_RIM = 0.6;
    const travel = T.travel, height = Math.max(hy - arcTop, 0);
    const dip = ground - hy > 1 ? 0.5 * (ground - hy) : 0.3 * height;
    const kA = 0.5 * w / HALF;
    const X = (a) => Math.min((1 - MARGIN) * w, Math.max(MARGIN * w, w / 2 + kA * a));
    const rimAt = (x) => {
      if (!rim) return 0;
      const u = Math.min(1, Math.max(0, x / w)) * (rim.length - 1), i = Math.max(0, Math.min(rim.length - 2, Math.floor(u)));
      return Math.min((rim[i] + (rim[i + 1] - rim[i]) * (u - i)) * w, MAX_RIM * height);
    };
    const ev = T.events, noon = T.noonF, up = T.maxEl > -0.8333;
    let r = ev.SHURUQ !== undefined && ev.SHURUQ < noon ? ev.SHURUQ : undefined;
    let s = ev.MAGHRIB !== undefined && ev.MAGHRIB > noon ? ev.MAGHRIB : undefined;
    const polar = up && r === undefined && s === undefined;
    const polarDay = polar && T.minEl > -0.8333;
    let rise, set, arch = true, xr, xs;
    const start = travel > 0 ? MARGIN * w : (1 - MARGIN) * w, end = travel > 0 ? (1 - MARGIN) * w : MARGIN * w;
    // (Round 12b, SimpleArch.wave) On a day with a sunrise and a sunset the day is one wave: across, time, evenly, the true
    // midnight at both edges and noon in the middle; up, the Sun's own height on one scale (waveY below).
    const wave = up && r !== undefined && s !== undefined;
    const waveX = (t) => w / 2 + travel * (t - noon) * w;
    if (r !== undefined && s !== undefined) { rise = r; set = s; xr = wave ? waveX(r) : X(T.acrossAt(r)); xs = wave ? waveX(s) : X(T.acrossAt(s)); }
    else if (r !== undefined) { rise = r; set = 2 * noon - r; xr = X(T.acrossAt(r)); xs = w - xr; }
    else if (s !== undefined) { set = s; rise = 2 * noon - s; xs = X(T.acrossAt(s)); xr = w - xs; }
    else if (polar) { rise = noon - 0.5; set = noon + 0.5; xr = start; xs = end; }
    else { rise = noon; set = noon; arch = false; xr = w / 2; xs = w / 2; }
    const baseR = hy - rimAt(xr), baseS = hy - rimAt(xs);
    const noonApp = apparent(T.maxEl);
    const kArch = !arch || noonApp < 0.5 ? NaN : ((baseR + baseS) / 2 - arcTop) / noonApp;
    const dep = (t) => Math.max(0, -apparent(T.elAt(Math.max(0, Math.min(1, t)))));
    const from = travel > 0 ? -EDGE * w : (1 + EDGE) * w, to = travel > 0 ? (1 + EDGE) * w : -EDGE * w;
    const outside = (x, f0, dir) => { const gap = GAP * w; const h = (x - f0) * dir < gap ? f0 + dir * gap : x; return Math.min(0.99 * w, Math.max(0.01 * w, h)); };
    const curve = (pts) => {
      const xs_ = pts.map(p => p[0]), ys = pts.map(p => travel * p[1]); const n = xs_.length;
      const d = [], m = [];
      for (let i = 0; i < n - 1; i++) d.push((ys[i + 1] - ys[i]) / (xs_[i + 1] - xs_[i]));
      for (let i = 0; i < n; i++) m.push(i === 0 ? d[0] : i === n - 1 ? d[n - 2] : (d[i - 1] * d[i] <= 0 ? 0 : (d[i - 1] + d[i]) / 2));
      for (let i = 0; i < n - 1; i++) { if (d[i] === 0) { m[i] = 0; m[i + 1] = 0; continue; } const a = m[i] / d[i], b = m[i + 1] / d[i], q = a * a + b * b; if (q > 9) { const k = 3 / Math.sqrt(q); m[i] = k * a * d[i]; m[i + 1] = k * b * d[i]; } }
      return (v) => { let i = 0; while (i < n - 2 && xs_[i + 1] <= v) i++; const h = xs_[i + 1] - xs_[i], t = Math.max(0, Math.min(1, (v - xs_[i]) / h)), t2 = t * t, t3 = t2 * t;
        return travel * ((2 * t3 - 3 * t2 + 1) * ys[i] + (t3 - 2 * t2 + t) * h * m[i] + (-2 * t3 + 3 * t2) * ys[i + 1] + (t3 - t2) * h * m[i + 1]); };
    };
    const fajr = ev.FAJR !== undefined && ev.FAJR < rise - 1e-4 ? ev.FAJR : undefined;
    const isha = ev.ISHA !== undefined && ev.ISHA > set + 1e-4 ? ev.ISHA : undefined;
    const depR = rise >= 0 && rise <= 1 ? dep(rise) : 0, depS = set >= 0 && set <= 1 ? dep(set) : 0;
    const depF = fajr !== undefined ? Math.max(0, dep(fajr) - depR) : 0, depI = isha !== undefined ? Math.max(0, dep(isha) - depS) : 0;
    const room = Math.max(ground - Math.max(baseR, baseS), 1);
    const fit = FIT * room / Math.max(depF, depI, 1);
    const kNight = isNaN(kArch) ? fit : Math.min(kArch, fit);
    const cap = CAP * room, kneeM = kNight * depF, kneeE = kNight * depI;
    const depth = (t, d0, knee) => { const raw = kNight * Math.max(0, dep(t) - d0); if (raw <= knee) return raw; const span = cap - knee; return span <= 1e-3 ? knee : knee + span * Math.tanh((raw - knee) / span); };
    const xF = fajr !== undefined ? outside(X(T.acrossAt(Math.max(0, Math.min(1, fajr)))), xr, -travel) : undefined;
    const xI = isha !== undefined ? outside(X(T.acrossAt(Math.max(0, Math.min(1, isha)))), xs, travel) : undefined;
    const morning = rise > 1e-4 ? curve(fajr !== undefined && fajr <= 1e-4 ? [[0, xF], [rise, xr]] : [[0, from], ...(fajr !== undefined ? [[fajr, xF]] : []), [rise, xr]]) : null;
    const evening = set < 1 - 1e-4 ? curve(isha !== undefined && isha >= 1 - 1e-4 ? [[set, xs], [1, xI]] : [[set, xs], ...(isha !== undefined ? [[isha, xI]] : []), [1, to]]) : null;
    const held = (f0) => Math.max(Math.min(0, rise), Math.min(Math.max(1, set), f0));
    const x = (f0) => { const t = held(f0);
      if (t < rise) return morning ? morning(t) : xr; if (t > set) return evening ? evening(t) : xs;
      if (set - rise < 1e-9) return xr; return xr + (xs - xr) * (t - rise) / (set - rise); };
    const y = (el, f0) => { const t = held(f0);
      if (!arch) { const d = Math.min(1, Math.abs(x(t) - w / 2) / (0.5 * w)); return hy - rimAt(w / 2) + dip * (1 / 3 + 2 / 3 * Math.sin(Math.PI / 2 * d)); }
      if (t >= rise && t <= set) { const u = (t - rise) / (set - rise), base = baseR + (baseS - baseR) * u; return base - (base - arcTop) * Math.sin(Math.PI * u); }
      if (polarDay) return t < rise ? baseR : baseS;
      return t < rise ? baseR + depth(t, depR, kneeM) : baseS + depth(t, depS, kneeE); };
    // (0.31, SimpleArch.horizonUnder / discY, SunSink) The disc sinks into the horizon over its last radius r (px):
    // centred on the path while the path is r or more over the horizon, a radius under it at the path's end (Maghrib).
    const risesHere = ev.SHURUQ !== undefined && ev.SHURUQ < noon, setsHere = ev.MAGHRIB !== undefined && ev.MAGHRIB > noon;
    const horizonUnder = (f0) => { if (!arch) return null; const t = held(f0); if (t < noon ? !risesHere : !setsHere) return null;
      if (t < rise) return baseR; if (t > set) return baseS; return baseR + (baseS - baseR) * (t - rise) / (set - rise); };
    // (0.32, SimpleArch.sinkAt) The disc leaves the path before the true sunset and goes from it to a radius under it, its
    // upper edge on the horizon at the moment; the other way in the morning (0.33 round 3: below).
    const DRAWN = 0.0135 * 180 / Math.PI, minute = 1 / 1440;
    const crossing = (near, rising, el, win) => { let lo = Math.max(0, Math.min(1, near - win)), hi = Math.max(0, Math.min(1, near + win));
      const under = (t) => T.elAt(t) < el; if (under(lo) !== rising || under(hi) === rising) return null;
      for (let i = 0; i < 40; i++) { const m = (lo + hi) / 2; if (under(m) === rising) lo = m; else hi = m; } return (lo + hi) / 2; };
    // (0.33 round 3, SimpleArch.Sink / SunSink.Shape) What sinks is the Sun as it is seen (here the real sky's disc, r px):
    // it leaves the path tangent to it, its direction turning evenly per px across (c) from the path's own to at most where
    // it goes down 0.4 of its radius a minute, then straight; its upper edge on the horizon at the true moment (the bench's
    // events are the true crossings: no lead); at least half of it shows 3 minutes before where a turn of at most 66 degrees
    // a reference radius across (SunSink.TURN_PER_REF) allows it, else as much as that turn allows; the window at most 8
    // radii and a sixth of the arch. The other way in the morning.
    const paceOf = (at, rising) => { const a0 = rising ? at : at - minute, a1 = a0 + minute;
      const across = Math.abs(x(a1) - x(a0)), down = Math.abs(y(0, a1) - y(0, a0)); return { across, slope: across > 1e-9 ? down / across : 0 }; };
    const shapeOf = (r, at, rising) => {
      const { across, slope } = paceOf(at, rising), pace = Math.max(across, 1e-3), depth = r;
      const t3 = rising ? at + 3 * minute : at - 3 * minute, hb = horizonUnder(t3), over3 = (hb === null ? y(0, t3) : hb) - y(0, t3);
      const widest = Math.min(8 * r, Math.abs(xs - xr) / 6);
      const m = Math.max(0, Math.min(5, slope)), th0 = Math.atan(m);
      const thEnd = Math.min(Math.max(Math.atan(0.4 * r / pace), th0 + 0.2), 88 * Math.PI / 180);
      const make = (c) => {
        const deep = (u) => Math.log(Math.cos(th0) / Math.cos(th0 + c * u)) / c - m * u;
        const x1 = (thEnd - th0) / c, d1 = deep(x1), g = Math.tan(thEnd) - m;
        let win;
        if (d1 >= depth) { let lo = 0, hi = x1; for (let i = 0; i < 60; i++) { const mid = (lo + hi) / 2; if (deep(mid) < depth) lo = mid; else hi = mid; } win = (lo + hi) / 2; }
        else win = x1 + (depth - d1) / g;
        const depthAt = (dd) => { if (dd >= win) return 0; const u = win - dd; return Math.max(0, Math.min(depth, u <= x1 ? deep(u) : d1 + g * (u - x1))); };
        return { win, depthAt, depth };
      };
      const target = 1.02 * r, lo0 = Math.log(1e-7), hi0 = Math.log((thEnd - th0) / 0.01);
      const least = (p) => { if (!p(make(Math.exp(hi0)))) return hi0; if (p(make(Math.exp(lo0)))) return lo0;
        let lo = lo0, hi = hi0; for (let i = 0; i < 50; i++) { const mid = (lo + hi) / 2; if (p(make(Math.exp(mid)))) hi = mid; else lo = mid; } return hi; };
      const half = least((sh) => over3 + r - sh.depthAt(3 * pace) >= target), narrow = least((sh) => sh.win <= widest);
      const cap = Math.log((66 * Math.PI / 180) / (0.0135 * 1.15 * w));
      return { ...make(Math.exp(Math.max(narrow, Math.min(half, cap)))), across };
    };
    const shapes = new Map();
    const shape = (r, rising) => { const key = (rising ? 'r' : 's') + r; if (!shapes.has(key)) shapes.set(key, shapeOf(r, rising ? rise : set, rising)); return shapes.get(key); };
    const sinkAt = (f0, r) => { if (horizonUnder(f0) === null || !(r > 0)) return 0; const t = held(f0); const rising = t < noon;
      if (rising ? !risesHere : !setsHere) return 0;
      const before = rising ? (t - rise) : (set - t); if (before <= 0) return 1;
      const sh = shape(r, rising); return sh.depthAt(before / minute * sh.across) / sh.depth; };
    const discY = (f0, r) => { const y0 = y(0, f0), hb = horizonUnder(f0); if (hb === null || !(r > 0)) return y0;
      return y0 + r * sinkAt(f0, r); };
    const fractions = []; for (let i = 0; i <= 480; i++) fractions.push(i / 480);
    if (rise >= 0 && rise <= 1) fractions.push(rise); if (set >= 0 && set <= 1) fractions.push(set);
    fractions.sort((a, b) => a - b);
    const points = (f0 = 0, f1 = 1) => { const pts = [[x(f0), y(0, f0)]]; fractions.forEach(f => { if (f > f0 && f < f1) pts.push([x(f), y(0, f)]); }); pts.push([x(f1), y(0, f1)]); return pts; };
    const out = { k: kA, kArch, kNight, x, y, discY, sinkAt, horizonUnder, fractions, points, travel, facingNorth: T.facingNorth, elAt: T.elAt, rise, set, start: T.start, end: T.end, dayFrom: rise, dayTo: set, wave };
    if (!wave) return out;
    // (Round 12b and 16 December 2026, SimpleArch.waveY) The wave: the horizon under it the seen one at sunrise and at
    // sunset, smoothly from one to the other; over it, the centre of a disc of radius r at its upper edge's height (the
    // Sun's apparent upper edge, 0 at the true sunrise and sunset) on one scale, base + r - k*e, noon's centre at the
    // arch's top; under it the same scale held to the room under the horizon. The path is the drawn disc's own (sunR):
    // the disc is always its point, evenly in time, its upper edge on the horizon at the true sunrise and sunset.
    const sstep = (a, b, v) => { const q = Math.min(1, Math.max(0, (v - a) / (b - a))); return q * q * (3 - 2 * q); };
    const waveBase = (t) => t <= rise ? baseR : t >= set ? baseS : baseR + (baseS - baseR) * sstep(rise, set, t);
    const archBase = waveBase(noon);
    // (16 December 2026, the first bend, kept for comparison: mode 'ln') A disc's path climbed on e0·ln(1 + e/e0), bent so
    // that at the horizon the disc's diameter stood for 2.5 degrees of the Sun's height; the point Sun's (rr 0) on the even
    // scale.
    const E = Math.max(0.5, noonApp);
    const e0For = (rr) => { if (!(rr > 0)) return Infinity; const q = (2 * rr / 2.5) / ((archBase + rr - arcTop) / E); if (q <= 1.0001) return Infinity;
      let lo = -12, hi = 12; for (let i = 0; i < 60; i++) { const m = (lo + hi) / 2, x = Math.exp(m); if (x / Math.log(1 + x) < q) lo = m; else hi = m; }
      return E / Math.exp((lo + hi) / 2); };
    const e0Memo = new Map();
    // (16 December 2026, SimpleArch.lift) 'foot', the app's: the even scale above footDeg degrees (LIFT_FOOT_DEG), the
    // lowest footDeg bent (slope m at the horizon easing smoothly to 1 at footDeg) so that the disc's diameter stands for
    // footDisc degrees (LIFT_DISC_DEG) at the horizon. For comparison only (root.SunPanoramaLift = { mode, ... }): 'ln' the
    // first bend above (2.5 degrees: a top hat), 'main' the point Sun's even scale (origin/main's shape, no sink).
    const LM = Object.assign({ mode: 'foot', footDeg: 8, footDisc: 2.5, easeDeg: 1.0 }, root.SunPanoramaLift || {});
    const footM = new Map();
    const footC = () => { const E1 = LM.footDeg; return E1 / 3 * (1 - Math.pow(1 - Math.min(E, E1) / E1, 3)); };
    const mFor = (rr) => { if (!(rr > 0)) return 1; let m = footM.get(rr); if (m !== undefined) return m;
      const H = archBase + rr - arcTop, c = footC(), den = LM.footDisc * H - 2 * rr * c;
      m = den <= 0 ? 60 : Math.min(60, Math.max(1, 2 * rr * (E - c) / den)); /* LIFT_M_MAX */ footM.set(rr, m); return m; };
    const footLift = (e, rr) => { const m = mFor(rr), E1 = LM.footDeg;
      return e < E1 ? e + (m - 1) * E1 / 3 * (1 - Math.pow(1 - e / E1, 3)) : e + (m - 1) * E1 / 3; };
    const lift = (e, rr) => { if (LM.mode === 'main' || !(rr > 0)) return e; if (LM.mode === 'foot') return footLift(e, rr);
      let e0 = e0Memo.get(rr); if (e0 === undefined) { e0 = e0For(rr); e0Memo.set(rr, e0); } return isFinite(e0) ? e0 * Math.log(1 + e / e0) : e; };
    const kFor = (rr) => (archBase + rr - arcTop) / lift(Math.max(0.5, noonApp), rr);
    const drift = T.elAt(1) - T.elAt(0);
    const elevAt = (t) => t >= 0 && t <= 1 ? T.elAt(t) : t < 0 ? T.elAt(t + 1) - drift : T.elAt(t - 1) + drift;
    const waveY = (t, rr) => { const e = apparent(elevAt(t)), base = waveBase(t), k = kFor(rr);
      if (e >= 0) return base + rr - k * lift(e, rr);
      // (Under the horizon the slope it meets the horizon with: k itself on the ln scale, k·m on the foot's.)
      const kb = LM.mode === 'foot' && rr > 0 ? k * mFor(rr) : k;
      // (16 December 2026, SimpleArch.waveY) Leaving the horizon at k·m (no corner), easing within some easeDeg degrees to
      // the even scale k: the disc is hidden there, and the steep foot carried on down read as a mesa's legs at night.
      const s1 = LM.easeDeg, d = -e, depth = kb > k && s1 > 0 ? k * d + (kb - k) * s1 * (1 - Math.exp(-d / s1)) : kb * d;
      const room2 = Math.max(cap - rr, 1); return base + rr + room2 * (1 - Math.exp(-depth / room2)); };
    const hw = (f0) => Math.max(noon - 0.5, Math.min(noon + 0.5, f0));
    const R0 = LM.mode === 'main' ? 0 : Math.max(0, sunR);
    out.x = (f0) => waveX(hw(f0));
    out.y = (el, f0) => waveY(hw(f0), R0);
    out.discY = (f0, rr) => waveY(hw(f0), rr > 0 && LM.mode !== 'main' ? rr : 0);
    out.liftM = (rr) => LM.mode === 'foot' ? mFor(rr) : null;
    out.horizonUnder = (f0) => waveBase(hw(f0));
    out.sinkAt = (f0, rr) => { if (!(rr > 0)) return 0; const h = waveBase(hw(f0)); return Math.min(1, Math.max(0, (out.discY(f0, rr) - (h - rr)) / (2 * rr))); };
    const crossAt = (rising) => { let lo = rising ? noon - 0.5 : noon, hi = rising ? noon : noon + 0.5; const over = (t) => waveY(t, R0) < waveBase(t);
      if (over(lo) === over(hi)) return rising ? rise : set; const o = over(lo);
      for (let i = 0; i < 48; i++) { const m = (lo + hi) / 2; if (over(m) === o) lo = m; else hi = m; } return (lo + hi) / 2; };
    out.dayFrom = R0 > 0 ? crossAt(true) : rise; out.dayTo = R0 > 0 ? crossAt(false) : set;
    out.start = noon - 0.5; out.end = noon + 0.5;
    out.points = (f0 = out.start, f1 = out.end) => { const pts = [[out.x(f0), out.y(0, f0)]]; const n = 960;
      for (let i = 1; i < n; i++) { const f = out.start + i / n; if (f > f0 && f < f1) pts.push([out.x(f), out.y(0, f)]); } pts.push([out.x(f1), out.y(0, f1)]); return pts; };
    return out;
  }

  /** SkyGeometry: w (px), horizonY, arcTopY, groundY, the seen horizon (rim, or null). Returns { x(f), y(el, f), points, rise, set, ... }. (0.27: the real path is gone.) */
  // (16 December 2026) sunR: the radius (px) of the disc drawn on the path (SkyGeometry.sunR): the path is its centre's.
  function geometry(T, w, hy, arcTop, ground, rim, sunR = 0) {
    return simpleArch(T, w, hy, arcTop, ground, Array.isArray(rim) ? rim : null, sunR);
  }

  root.SunPanorama = { sun, apparent, track, geometry };
})(typeof window !== 'undefined' ? window : globalThis);
