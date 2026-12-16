// The ringing screen's own sky under its scene (app: adhan/RingBase.kt): what the scene itself shows, measured on the
// bench (the phone's own shaders and pictures), for the parts of that sky the screen's quick model cannot give alone.
// Load in the bench page after it is ready, then `await ringBaseMeasure()`: it writes tools/sky3d/out/ringbase.json,
// which tools/sky3d/ringbase_kt.py turns into app/src/main/java/com/noor/app/adhan/RingBaseTables.kt.
//
// For each height of the Sun in ELS (on the ringing screen's layout: a 1080 x 2400 screen, the horizon at 0.65, Dubai
// in December; over 41 degrees, in June), the mean colour across the screen (display sRGB, 0..255):
//  - deck: the sky at the heights ALTS (degrees over the horizon) under a closed deck (lo_overcast, the director's
//    overcast 1);
//  - veil: the same under a high veil of ice (hi_veil, its halo 1), the rest of the sky clear;
//  - land.<scenery>: the land near the horizon (NEAR px under it) and at the screen's foot (FOOT), clear and overcast.
// Morning and afternoon are averaged (the land is lit from either side). No Moon (the first of the month).
window.ringBaseMeasure = async function () {
  const ELS = [-18, -15, -12, -9, -7, -5, -4, -3, -2, -1, 0, 1, 2.5, 4, 6, 9, 13, 18, 25, 33, 41, 52, 65];
  const ALTS = [1, 3, 6, 10, 15, 22, 30, 40, 52];
  const BIOMES = ['dunes', 'pnw', 'arctic', 'ocean', 'meadow', 'canyon'];
  const W = 1080, H = 2400, HZ = 0.65 * H, F = 1.15 * W, NEAR = [12, 160], FOOT = [2160, 2400];
  const base = Object.assign({}, RING, { skyHigh: null, skyMid: null, skyLow: null, skyHigh2: null, skyMid2: null, skyLow2: null, sunPart: 1, halo: 0, shade: 0, overcast: 0,
    cover: 0, cirrus: 0, veil: 0, mid: 0, hijriDay: 1, words: 0, wordsHalf: 0, text: 0, panel: 0, fog: 0, mist: 0, birds: -1 });
  const deckOn = { skyLow: 'lo_overcast', sunPart: 0, shade: 1, overcast: 1 };
  const veilOn = { skyHigh: 'hi_veil', halo: 1 };
  for (const s of ['lo_overcast', 'hi_veil']) await bench.loadSky(s);
  const c = document.createElement('canvas'); c.width = W; c.height = H; const g = c.getContext('2d', { willReadFrequently: true });
  function shot(o) { bench.set(Object.assign({}, base, o)).settle(); g.drawImage(document.querySelector('canvas'), 0, 0, W, H); }
  function band(y0, y1) {
    const d = g.getImageData(0, y0, W, y1 - y0).data; const s = [0, 0, 0]; const n = d.length / 4;
    for (let i = 0; i < n; i++) for (let k = 0; k < 3; k++) s[k] += d[i * 4 + k];
    return s.map(v => v / n);
  }
  const rows = () => ALTS.map(a => { const y = Math.round(HZ - F * Math.tan(a * Math.PI / 180)); return band(Math.max(0, y - 2), Math.max(1, y + 2)); });
  function todFor(el, morning) {
    let lo = morning ? 0.15 : 0.5, hi = morning ? 0.5 : 0.85;
    const up = t => bench.elevationAt(t);
    for (let i = 0; i < 50; i++) { const m = (lo + hi) / 2; if ((up(m) < el) === morning) lo = m; else hi = m; }
    return (lo + hi) / 2;
  }
  const avg = (a, b) => a.map((v, i) => Array.isArray(v) ? avg(v, b[i]) : Math.round((v + b[i]) / 2 * 10) / 10);
  const out = { els: ELS, alts: ALTS, deck: [], veil: [], land: {} };
  for (const b of BIOMES) out.land[b] = { near: [], foot: [], nearOv: [], footOv: [] };
  for (const el of ELS) {
    const doy = el > 41 ? 172 : 350;
    bench.set(Object.assign({}, base, { doy }));
    const sides = [true, false].map(m => todFor(el, m));
    const per = sides.map(tod => {
      const r = { land: {} };
      shot({ doy, tod, biome: 'dunes', ...deckOn }); r.deck = rows();
      shot({ doy, tod, biome: 'dunes', ...veilOn }); r.veil = rows();
      for (const b of BIOMES) {
        shot({ doy, tod, biome: b }); const near = band(HZ + NEAR[0], HZ + NEAR[1]), foot = band(FOOT[0], FOOT[1]);
        shot({ doy, tod, biome: b, ...deckOn }); const nearOv = band(HZ + NEAR[0], HZ + NEAR[1]), footOv = band(FOOT[0], FOOT[1]);
        r.land[b] = { near, foot, nearOv, footOv };
      }
      return r;
    });
    out.deck.push(avg(per[0].deck, per[1].deck)); out.veil.push(avg(per[0].veil, per[1].veil));
    for (const b of BIOMES) for (const k of ['near', 'foot', 'nearOv', 'footOv']) out.land[b][k].push(avg(per[0].land[b][k], per[1].land[b][k]));
  }
  await fetch('/save/ringbase.json', { method: 'POST', body: JSON.stringify(out) });
  return out;
};
