// The design bench for Noor's real sky: runs the very shader files the phone runs (app/src/main/assets/sky2) in
// WebGL 2, with the same passes in the same order as the Android renderer (RealSkyEngine.kt), on the same baked
// pictures (assets/sky2/land, assets/sky2/clouds). Serve the repository root with tools/sky3d/serve.py and open
// /tools/sky3d/index.html. Drive it from the console: bench.set({...}), bench.settle(), bench.save('name.png'),
// bench.sheet('name.png', [...]); `await bench.loadSky('cu_fair')` then bench.set({skyLow: 'cu_fair'}) for clouds.

const DIR = '/app/src/main/assets/sky2/';
const q = new URLSearchParams(location.search);
const W = +(q.get('w') || 1080), H = +(q.get('h') || 2340);
const canvas = document.getElementById('c');
canvas.width = W; canvas.height = H;
const gl = canvas.getContext('webgl2', { antialias: false, alpha: false, preserveDrawingBuffer: true });
gl.getExtension('EXT_color_buffer_float'); gl.getExtension('EXT_color_buffer_half_float'); gl.getExtension('OES_texture_float_linear');
const errors = [];
const HEAD = '#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\nprecision highp sampler3D;\n';
const INT_UNIFORMS = new Set(['uFrame', 'uAmort', 'uMode', 'uBiome']);
const LAND_DIR = q.get('land') || '/app/src/main/assets/sky2/land/';
const SKY_DIR = '/app/src/main/assets/sky2/clouds/';
const SKIES = {};      // cloud sets by id: sky.json and pictures as textures

const cache = {};
// (22 December 2026) The Sun's disc is 0.7 of 0.0135 rad (SunDisc.SCALE, scene.frag's R = 0.00945); ?disc=0.5 draws it at
// another scale of 0.0135, for comparing sizes. globalThis.SunPathR: the radius the path is drawn for (another level's
// disc), else the real sky's own.
const DISC_SCALE = +new URLSearchParams(location.search).get('disc') || 0.7;
const sunPathR = () => globalThis.SunPathR || 0.0135 * DISC_SCALE * P.focal * W;
async function src(name) { if (!cache[name]) { let t = await (await fetch(DIR + name)).text();
  if (name === 'scene.frag' && DISC_SCALE !== 0.7) t = t.split('const float R = 0.00945;').join(`const float R = ${(0.0135 * DISC_SCALE).toFixed(6)};`).split('/ 0.00945;').join(`/ ${(0.0135 * DISC_SCALE).toFixed(6)};`);
  cache[name] = t; } return cache[name]; }

function compile(type, text, label) {
  const s = gl.createShader(type);
  gl.shaderSource(s, text); gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) {
    const log = gl.getShaderInfoLog(s);
    errors.push(label + ': ' + log);
    console.error(label, log);
    return null;
  }
  return s;
}

async function program(label, parts, defines = '') {
  const vs = compile(gl.VERTEX_SHADER, HEAD + await src('quad.vert'), label + '.vert');
  let body = HEAD + defines;
  for (const p of parts) body += '\n// ---- ' + p + '\n' + await src(p);
  const t0 = performance.now();
  const fs = compile(gl.FRAGMENT_SHADER, body, label);
  if (!vs || !fs) return null;
  const p = gl.createProgram();
  gl.attachShader(p, vs); gl.attachShader(p, fs); gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) { errors.push(label + ' link: ' + gl.getProgramInfoLog(p)); console.error(gl.getProgramInfoLog(p)); return null; }
  const uniforms = [];
  const n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS);
  for (let i = 0; i < n; i++) {
    const info = gl.getActiveUniform(p, i);
    const name = info.name.replace(/\[0\]$/, '');
    uniforms.push({ name, type: info.type, loc: gl.getUniformLocation(p, info.name) });
  }
  return { p, uniforms, label, ms: performance.now() - t0, chars: body.length };
}

function tex2D(w, h, internal, format, type, filter, wrap, mips = false) {
  const t = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, t);
  gl.texImage2D(gl.TEXTURE_2D, 0, internal, w, h, 0, format, type, null);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, mips ? gl.LINEAR_MIPMAP_LINEAR : filter);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, filter);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, wrap); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, wrap);
  return { t, w, h, target: gl.TEXTURE_2D };
}
const hdr = (w, h, filter = gl.LINEAR) => tex2D(w, h, gl.RGBA16F, gl.RGBA, gl.HALF_FLOAT, filter, gl.CLAMP_TO_EDGE);
const ldr = (w, h, filter = gl.LINEAR) => tex2D(w, h, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, filter, gl.CLAMP_TO_EDGE);

function fbo(...texs) {
  const f = gl.createFramebuffer();
  gl.bindFramebuffer(gl.FRAMEBUFFER, f);
  texs.forEach((t, i) => gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0 + i, gl.TEXTURE_2D, t.t, 0));
  gl.drawBuffers(texs.map((_, i) => gl.COLOR_ATTACHMENT0 + i));
  const st = gl.checkFramebufferStatus(gl.FRAMEBUFFER);
  if (st !== gl.FRAMEBUFFER_COMPLETE) errors.push('fbo incomplete ' + st.toString(16));
  return { f, w: texs[0].w, h: texs[0].h };
}

// ---- State -------------------------------------------------------------------------------------------------------

const P = {
  tod: 0.5, doy: 318, lat: 25.2, lon: 55.27, tz: 4, hijriDay: 5, rtl: false, rim: 'auto',   // rim (0.27): the seen horizon the path stands on: 'auto' (the scenery's, as the app: since 0.30 every scenery's but the ocean's), null, or an array   // (0.23) tod is local clock time; the scene is never mirrored in the app (rtl: old benches only)
  cover: 0.42, kind: 0.42, base: 1.4, density: 60, mid: 0.0, midForm: 0.3, cluster: 0.5, anvil: 1.0,
  cirrus: 0.35, veil: 0.0, showers: 0.0, seed: 3.0, haze: 1.0, time: 100, windLow: 0.012, windMid: 0.02,
  biome: 0, season: 0.3, snow: 0.0, wet: 0.0, mist: 0.0, rain: 0.0, windForce: 0.3, dust: 0.0,
  aurora: 0.0, flash: 0.0, flashAz: 10, flashEl: 9, rainbow: 0.0, waterRough: 0.3, waterClear: 0.2,
 bolt: 0, boltAz: 14, boltTop: 4.5, boltSeed: 3,  // a stroke of lightning to the ground: strength, bearing, its top (degrees), a number of its own (0.14)
 fog: 0,                                        // fog lying on the water or the ground, 0..1 (0.14)
  year: null,                                    // the land's time of year (0 midwinter .. 0.5 midsummer; null: its pictures as they are)
  trueStars: false,                              // the stars where they truly are (off: the finest night sky)
  birds: -1, birdsHeight: 0.14, meteor: 0,       // a flock (0..1 across the sky; -1 none), a shooting star (0..1; 0 none)
  skyHigh: null, skyMid: null, skyLow: null, slideHigh: 0, slideMid: 0, slideLow: 0,     // cloud sets (ids) and where each stands (degrees: how far right of the set's middle the view's middle is, -32..32)
  turnHigh: false, turnMid: false, turnLow: false, turnHigh2: false, turnMid2: false, turnLow2: false,   // a set's picture turned about, left for right (0.14)
  skyHigh2: null, skyMid2: null, skyLow2: null, mixHigh: 0, mixMid: 0, mixLow: 0,         // the next set on the way (it stands 64 degrees along; seen once the first has passed far enough). mix*: unused
  sunPart: 1, halo: 0, shade: 0, overcast: 0,                                                                   // the low clouds stand apart round the Sun; a halo
  focal: 1.15, eye: 60.0, horizon: 911 / 2340, arcTop: 596 / 2340, ground: 1110 / 2340, textBottom: 554 / 2340, panelTop: 1126 / 2340,
  panelTint: 0.5, light: 0, cloudScale: 1.0, sceneScale: 1.0, steps: 1.0, text: 1, panel: 1,
  words: 0, wordsHalf: 0,                        // (16 Dec 2026) words written lower on the sky (the ringing screen's Adhan): their middle and half height (of H); 0 none
};
// The sceneries: where the camera stands in each (m above the datum), its lens, and the water's character.
const BIOMES = [
  { id: 'dunes', water: [0.3, 0.2] },
  { id: 'pnw', water: [0.10, 0.15] },
  { id: 'arctic', water: [0.08, 0.10] },
  { id: 'ocean', water: [0.55, 0.25] },
  { id: 'meadow', water: [0.3, 0.2] },
  { id: 'canyon', water: [0.12, 0.32] },
];
const LAND = {};       // per scenery: its land.json and its pictures as textures
const u = {};          // uniform values by name
const T = {};          // textures by sampler name
const G = { frame: 0, progs: {}, dirty: { noise: true, trans: true, light: true, gbuf: true }, lastHaze: -1, lastLightKey: '' };

const DEG = Math.PI / 180;
const smooth = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
const norm = v => { const l = Math.hypot(...v); return v.map(x => x / l); };

// (0.23) The Sun where it truly is (panorama.js, the Almanac's formulas): local midnight of day P.doy of 2026 at P.tz.
const dayStart = () => Date.UTC(2026, 0, 1) + (P.doy - 1) * 86400000 - P.tz * 3600000;
function elevationAt(f) { return SunPanorama.sun(dayStart() + f * 86400000, P.lat, P.lon)[0]; }
function crossing(el, rising) {      // fraction of the day when the Sun crosses elevation el
  const noon = 0.5 - (P.lon / 15 - P.tz) / 24;
  let lo = rising ? 0 : noon, hi = rising ? noon : 1;
  for (let i = 0; i < 40; i++) { const m = (lo + hi) / 2; if ((elevationAt(m) < el) === rising) lo = m; else hi = m; }
  return (lo + hi) / 2;
}
// (0.20) The horizon the home screen uses: the same over every scenery (0.18 to 0.19 lowered it over a high skyline,
// HeroGeometry.horizonFor, for a path lifted onto the skyline; that is gone).
function hz() { return P.horizon; }
// The Sun as it is seen near the horizon (LivingSky.horizonLift): its upper edge, lifted by the air.
function apparent(el) {
  const refr = e => 1.02 / Math.tan((e + 10.3 / (e + 5.11)) * Math.PI / 180) / 60;
  if (el >= -0.8333) return el + refr(el) * (0.5667 / refr(-0.8333)) + 0.2667;
  const t = Math.min(1, Math.max(0, (el + 4) / (4 - 0.8333)));
  return el + 0.8333 * t * t * (3 - 2 * t);
}
// (0.23, SkyGeometry) The Sun's real path: an equal-angle picture facing the noon Sun, one scale across and up, never
// mirrored (panorama.js, a port of SunPanorama.kt). Until 0.22: an even arch in time, its height the sine of the elevation.
let chartMemo = null;
// (0.27, HorizonRim.kt) The green hills' crest, where the app's path stands: the real sky's skyline (tangents, first strip
// on the left) times the lens, at 41 steps across, each the mean within 4 % of the width either side (tools/medium/rim.py).
// (0.30) The sceneries with a seen horizon of their own, as HorizonRim.of(biome, high = true): the green hills, and the
// dunes' far crest. (The skyline in the picture's order, its first strip on the left: until 0.29 it was read reversed.)
function autoRim() {
  const b = BIOMES[P.biome]; const land = b && (b.id === 'meadow' || b.id === 'dunes') && LAND[b.id];
  if (!land || !land.meta.skyline) return null;
  const sky = land.meta.skyline.map(v => Math.max(0, v) * 1.15), n = sky.length;
  return Array.from({ length: 41 }, (_, i) => { const u = i / 40, a = Math.max(0, Math.floor((u - 0.04) * n)), e = Math.min(n, Math.floor((u + 0.04) * n) + 1);
    let t = 0; for (let j = a; j < e; j++) t += sky[j]; return t / (e - a); });
}
function chart() {
  const key = [P.doy, P.lat, P.lon, P.tz, W, H, hz(), P.arcTop, P.ground, P.biome, JSON.stringify(P.rim), !!(BIOMES[P.biome] && LAND[BIOMES[P.biome].id]), P.focal, JSON.stringify(globalThis.SunPanoramaLift || null), globalThis.SunPathR || 0].join();   // (16 Dec 2026: and the bench-only lift comparison, panorama.js)
  if (chartMemo && chartMemo.key === key) return chartMemo;
  const ok = (f, el) => (Math.abs(elevationAt(f) - el) < 0.3 ? f : undefined);
  const rise = ok(crossing(-0.833, true), -0.833), set = ok(crossing(-0.833, false), -0.833), fajr = ok(crossing(-18, true), -18), isha = ok(crossing(-18, false), -18);
  const SP = SunPanorama.track(dayStart(), P.lat, P.lon, { FAJR: fajr, SHURUQ: rise, MAGHRIB: set, ISHA: isha });
  const hy = hz() * H, at = P.arcTop * H, gy = P.ground * H;
  // (16 December 2026, SkyGeometry.sunR) The path is the real sky's disc's own centre's: the disc is its point.
  const g = SunPanorama.geometry(SP, W, hy, at, gy, P.rim === 'auto' ? autoRim() : P.rim, sunPathR());
  // (Round 12b: on a day of the wave the path runs from the true midnight at one edge to the next at the other, its day's
  // part between where it crosses the horizon, g.dayFrom and g.dayTo.)
  chartMemo = { key, dayFrom: g.wave ? g.dayFrom : Math.max(0, Math.min(1, g.rise)), dayTo: g.wave ? g.dayTo : Math.max(0, Math.min(1, g.set)), x: g.x, y: (el, f) => g.y(el, f), discY: (f, r) => (P.sink === false ? g.y(0, f) : g.discY(f, r)), points: g.points, travel: g.travel, facingNorth: g.facingNorth, noonF: SP.noonF, start: g.wave ? g.start : SP.start, end: g.wave ? g.end : SP.end, rise, set, fajr, isha, k: g.k, wave: g.wave };
  return chartMemo;
}
function viewRay(px, py) {
  let x = px - 0.5 * W; if (P.rtl) x = -x;
  return norm([x, hz() * H - py, P.focal * W]);
}
function dirAzEl(az, el) { return [Math.cos(el) * Math.sin(az), Math.sin(el), Math.cos(el) * Math.cos(az)]; }

function updateUniforms() {
  const ch = chart();
  const f = ((P.tod % 1) + 1) % 1;
  const el = elevationAt(f);
  const sx = ch.x(f), sy = ch.y(el, f);
  // (0.31, RealSkyFrame) The disc sinks into the horizon (0.32: in time, panorama.js sinkAt; P.sink = false: as until 0.30).
  const drawn = viewRay(sx, ch.discY(f, sunPathR()));
  const az = Math.atan2(drawn[0], drawn[2]);
  const drawnEl = Math.asin(drawn[1]) / DEG;
  const night = 1 - smooth(-14, -1, el);
  // The moon rides the Sun's path, as far behind it as it is old (the bench's own sketch). (0.27) The app draws the true
  // Moon (MoonLook: core's Moon on the Sun's map); give its numbers as P.moon = {x, y (px of this view), light: [3],
  // face: [[3], [3], [3]], vis, illum, size} to draw exactly that Moon (MoonLook's own values, e.g. from MoonPlacementTest).
  const age = ((P.hijriDay - 1) + 0.5) / 29.53;
  const mf = (((f - age) % 1) + 1) % 1;
  let mel = elevationAt(mf);
  let mx = ch.x(mf), my = ch.y(mel, mf);
  if (P.moon) { mx = P.moon.x; my = P.moon.y; mel = Math.max(0.7, Math.atan2(hz() * H - my, P.focal * W) / DEG); }
  const moonDir = viewRay(mx, my);
  const phase = 2 * Math.PI * (P.hijriDay / 29.53), pa = Math.PI - phase;
  let lx = sx - mx, ly = sy - my; const ll = Math.max(1, Math.hypot(lx, ly)); lx /= ll; ly /= ll;
  let moonVis = mel > 2 ? Math.min(1, 0.35 + 0.65 * night) * smooth(2, 8, mel) : 0;
  let moonLitV = [lx * Math.sin(pa), ly * Math.sin(pa), Math.cos(pa)];
  let illum = (1 - Math.cos(phase)) / 2;
  const face = P.moon && P.moon.face ? P.moon.face : [[0, 0, 1], [1, 0, 0], [0, -1, 0]];
  if (P.moon) { moonVis = P.moon.vis; moonLitV = P.moon.light; illum = P.moon.illum; }
  G.moonBearing = moonVis > 0 ? Math.atan2(moonDir[0], moonDir[2]) / DEG * (P.rtl ? -1 : 1) : undefined;
  // The light falls from where the land was rendered under it (bake.py): low Suns stand where the Sun is seen, higher
  // ones swing to the side, the morning's on the left and the afternoon's on the right, crossing over the top at noon.
  const moonLight = el < -6;
  const lightEl = moonLight ? Math.max(mel, 0.7) : Math.max(el, 0.7);
  const lightF = moonLight ? mf : f;
  const noonF = moonLight ? (ch.noonF + age) % 1 : ch.noonF;
  let dF = lightF - noonF; dF -= Math.round(dF);
  // (0.23) The side of the sky the Sun is on: the afternoon's on the right where the Sun moves left to right.
  const side = Math.max(-1, Math.min(1, Math.sin(2 * Math.PI * dF) / 0.4258)) * ch.travel * (P.rtl ? -1 : 1);
  const lw = lightWeights(lightEl, side, false);
  // (Clouds are lit from under the horizon too, after sunset and before sunrise.)
  const cw = lightWeights(moonLight ? Math.max(mel, 0.7) : el, side, true);
  // (25 December 2026) The glow is the Sun's own: it keeps the Sun's side while the Moon is the light (RealSkyFrame.of).
  const gr = smooth(-1, 1, Math.max(-1, Math.min(1, Math.sin(2 * Math.PI * (f - ch.noonF)) / 0.4258)) * ch.travel * (P.rtl ? -1 : 1));
  lw.glow = [1 - gr, gr]; cw.glow = [1 - gr, gr];
  let light = lw.dir;
  if (moonLight && moonVis <= 0) light = [0, 1, 0];
  // (The weights are found for the screen as it is seen; the scene's own x runs the other way when mirrored.)
  if (P.rtl) light = [-light[0], light[1], light[2]];
  G.landLight = lw; G.cloudLight = cw;
  Object.assign(u, {
    uView: [W, H], uTime: P.time, uFrame: G.frame,
    uCam: [P.focal * W, hz() * H, P.eye, P.rtl ? 1 : 0],
    uWater: [P.waterRough, P.waterClear, P.time / Math.sqrt(0.35 + 0.65 * P.waterRough), 0],
    uSunDir: drawn, uLightDir: light, uSunTrue: dirAzEl(az, el * DEG), uSunEl: el,
    uMoon: [...moonDir, illum], uMoonLit: [...moonLitV, moonVis],
    uMoonF0: [...face[0], P.moon && P.moon.size ? P.moon.size : 1], uMoonF1: face[1], uMoonF2: face[2],
    uNight: night, uHaze: P.haze,
    uCloudA: [P.cover, P.kind, P.base, P.density], uCloudB: [P.mid, P.midForm, P.cluster, P.anvil],
    uCloudC: [P.seed, P.cirrus, P.veil, P.showers],
    uWind: [P.time * P.windLow + P.tod * 24 * 9, P.time * P.windLow * 0.25, P.time * P.windMid + P.tod * 24 * 14, P.time * P.windMid * 0.2],
    uSteps: P.steps,
    uSky: [P.aurora, 0, P.flash, P.rainbow], uFlash: [Math.sin(P.flashAz * DEG) * Math.cos(P.flashEl * DEG), Math.sin(P.flashEl * DEG), Math.cos(P.flashAz * DEG) * Math.cos(P.flashEl * DEG), P.flash], uLand: [P.biome, P.season, P.snow, P.wet], uAir: [P.mist, P.rain, P.windForce, P.dust], uFog: [P.fog, P.windForce, 0, 0], uBolt: [P.boltAz, P.boltTop, P.bolt, P.boltSeed],
    uTouch: [0, 0, 1e3, 0], uBiome: P.biome,
    uSunPart: [P.sunPart, P.halo, P.shade, P.overcast], uBirds: [P.birds, P.birdsHeight, P.seed, 1], uMeteor: [P.meteor, 0.62, 0.10, 0.9],
    uText: [P.text ? P.textBottom * H : 0, P.words * H, P.wordsHalf * H, 0],
    uPanel: [P.panel ? P.panelTop * H : H * 2, 30 * 2.625, P.panelTint, (P.light ? 1 : -1) * (P.panelShown ?? 1)],
    uPanelTint: P.light ? [0.965, 0.955, 0.935] : [0.027, 0.039, 0.078], uFade: 1,
  }, celestial());
  const key = [el.toFixed(3), sx.toFixed(1), sy.toFixed(1), P.haze, P.hijriDay, P.rtl, P.focal, hz()].join();
  if (key !== G.lastLightKey) { G.lastLightKey = key; G.dirty.light = true; }
  if (P.haze !== G.lastHaze) { G.lastHaze = P.haze; G.dirty.trans = true; G.dirty.light = true; }
  G.info = { el, sx, sy, drawnEl, night, mel, illum };
}

// Which of the rendered Suns the light of the moment lies between, and how much of each: `el` its elevation (degrees),
// `side` -1 in the morning (light from the left) .. +1 in the afternoon. `under`: the picture also has Suns under the
// horizon (clouds have: lu0, lu1, ru0, ru1); the land keeps its lowest Sun's shading then. Mirrors RealSkyFrame.
const SUN_EL = [0.7, 2.5, 5.0, 9.0, 14.0, 22.0, 34.0, 50.0];
const UNDER_EL = [-1.5, -4.0];
const sunAz = e => 14.7 + 62 * smooth(8, 40, e);
function lightWeights(el, side, under) {
  const wr = smooth(-1, 1, side), wl = 1 - wr;
  let a, b, f, ea, eb, top = 0;
  if (el >= SUN_EL[0] || !under) {
    const e = Math.min(Math.max(el, SUN_EL[0]), SUN_EL[SUN_EL.length - 1]);
    let i = 0; while (i < SUN_EL.length - 2 && e > SUN_EL[i + 1]) i++;
    f = (e - SUN_EL[i]) / (SUN_EL[i + 1] - SUN_EL[i]);
    a = '' + i; b = '' + (i + 1); ea = SUN_EL[i]; eb = SUN_EL[i + 1];
    top = 4 * wl * wr * smooth(24, 46, e) * 0.85;
  } else if (el >= UNDER_EL[0]) {
    f = (el - UNDER_EL[0]) / (SUN_EL[0] - UNDER_EL[0]); a = 'u0'; b = '0'; ea = UNDER_EL[0]; eb = SUN_EL[0];
  } else {
    const e = Math.max(el, UNDER_EL[1]);
    f = (e - UNDER_EL[1]) / (UNDER_EL[0] - UNDER_EL[1]); a = 'u1'; b = 'u0'; ea = UNDER_EL[1]; eb = UNDER_EL[0];
  }
  const names = ['l' + a, 'l' + b, 'r' + a, 'r' + b, 'top'];
  const w = [wl * (1 - top) * (1 - f), wl * (1 - top) * f, wr * (1 - top) * (1 - f), wr * (1 - top) * f, top];
  const dirs = [dirAzEl(-sunAz(ea) * DEG, ea * DEG), dirAzEl(-sunAz(eb) * DEG, eb * DEG), dirAzEl(sunAz(ea) * DEG, ea * DEG), dirAzEl(sunAz(eb) * DEG, eb * DEG), dirAzEl(0, 68 * DEG)];
  let d = [0, 0, 0];
  for (let k = 0; k < 5; k++) for (let c = 0; c < 3; c++) d[c] += dirs[k][c] * w[k];
  if (el < SUN_EL[0]) d = [d[0], Math.sin(el * DEG), d[2]];
  return { names, w, glow: [wl, wr], dir: norm(d) };
}

async function loadPicture(url, filter = gl.LINEAR, mips = false) {
  const bmp = await createImageBitmap(await (await fetch(url + '?' + Date.now())).blob(), { premultiplyAlpha: 'none', colorSpaceConversion: 'none' });
  const t = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, t);
  gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, bmp);
  if (mips) gl.generateMipmap(gl.TEXTURE_2D);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, mips ? gl.LINEAR_MIPMAP_LINEAR : filter); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, filter);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  return { t, w: bmp.width, h: bmp.height, target: gl.TEXTURE_2D };
}

// The two seasons a time of year lies between: Seasons.between in RealSkyFrame.kt (the two must agree).
const SEASONS = ['winter', 'spring', 'summer', 'autumn'];
const SEASON_FULL = [0.085, 0.335, 0.585, 0.865];
function seasonsBetween(year) {
  let y = year - Math.floor(year), i = 3;
  if (y < SEASON_FULL[0]) y += 1; else { i = 0; while (i < 3 && y >= SEASON_FULL[i + 1]) i++; }
  const next = (i + 1) % 4, end = next === 0 ? SEASON_FULL[0] + 1 : SEASON_FULL[next];
  const t = Math.min(1, Math.max(0, (y - SEASON_FULL[i]) / (end - SEASON_FULL[i])));
  const uu = Math.min(1, Math.max(0, (t - 0.3) / 0.4));
  return { from: i, to: next, mix: uu * uu * (3 - 2 * uu) };
}

async function loadLand(id) {
  if (LAND[id] !== undefined) return LAND[id];
  LAND[id] = null;
  try {
    const meta = await (await fetch(LAND_DIR + id + '/land.json?' + Date.now())).json();
    const load = (name, filter, mips) => loadPicture(LAND_DIR + id + '/' + name, filter, mips);
    // (The land's picture and its mask also in smaller, softer copies: water mirrors the land blurred by its ripples.)
    const L = { meta, a: await load('a.webp', gl.LINEAR, true), k: await load('k.webp'), g: await load('g.webp', gl.NEAREST), s: {} };
    for (const sun of meta.suns) L.s[sun.name] = await load('s_' + sun.name + '.webp');
    for (const n of ['gl', 'gr']) { try { L.s[n] = await load('s_' + n + '.webp'); } catch (e) { L.s[n] = T.tZero; } }
    L.m = meta.mask ? await load('m.webp', gl.LINEAR, true) : null;
    // The land's colours in its other seasons (0.14; Seasons in RealSkyFrame.kt).
    L.seasons = {};
    for (const n of meta.seasons || []) { try { L.seasons[n] = { a: await load('a_' + n + '.webp', gl.LINEAR, true), k: await load('k_' + n + '.webp') }; } catch (e) { console.warn('no pictures of', id, n); } }
    // How high the skyline stands where the Sun rises and sets (RealSky.sunLift in the app).
    try {
      const bmp = await createImageBitmap(await (await fetch(LAND_DIR + id + '/a.webp?' + Date.now())).blob(), { premultiplyAlpha: 'none' });
      const cv = document.createElement('canvas'); cv.width = bmp.width; cv.height = bmp.height;
      const cx = cv.getContext('2d'); cx.drawImage(bmp, 0, 0);
      const px = cx.getImageData(0, 0, bmp.width, bmp.height).data;
      const at = uu => { let low = 1e9; for (let c = uu - 0.0125; c <= uu + 0.0125; c += 0.0025) { const xx = Math.min(bmp.width - 1, Math.max(0, Math.floor(c * bmp.width))); let yy = 0; while (yy < bmp.height && px[(yy * bmp.width + xx) * 4 + 3] < 128) yy++; low = Math.min(low, (meta.horizon - (meta.top + yy * meta.height / bmp.height)) / (meta.focal * meta.width)); } return Math.min(0.5, Math.max(0, low)); };
      L.lift = [at(0.5 - 0.3024), at(0.5 + 0.3024)];
    } catch (e) { L.lift = [0, 0]; }
    L.lit = tex2D(L.a.w, L.a.h, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, gl.LINEAR, gl.CLAMP_TO_EDGE);
    L.fLit = fbo(L.lit);
    LAND[id] = L;
  } catch (e) { console.warn('no land for', id, e); }
  return LAND[id];
}

// A set of clouds (tools/scenery/skybake.py).
async function loadSky(id) {
  if (SKIES[id] !== undefined) return SKIES[id];
  SKIES[id] = null;
  try {
    const meta = await (await fetch(SKY_DIR + id + '/sky.json?' + Date.now())).json();
    const load = name => loadPicture(SKY_DIR + id + '/' + name);
    const S = { meta, a: await load('a.webp'), f: await load('f.webp'), k: await load('k.webp'), g: await load('g.webp'), s: {} };
    for (const sun of meta.suns) S.s[sun.name] = await load('s_' + sun.name + '.webp');
    S.lit = tex2D(S.a.w, S.a.h, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, gl.LINEAR, gl.CLAMP_TO_EDGE);
    S.fLit = fbo(S.lit);
    S.out = hdr(S.a.w, S.a.h);
    S.fOut = fbo(S.out);
    SKIES[id] = S;
  } catch (e) { console.warn('no cloud set', id, e); }
  return SKIES[id];
}

function use(prog, target, extra = {}) {
  gl.bindFramebuffer(gl.FRAMEBUFFER, target ? target.f : null);
  const w = target ? target.w : W, h = target ? target.h : H;
  gl.viewport(0, 0, w, h);
  gl.useProgram(prog.p);
  const vals = Object.assign({}, u, { uRes: [w, h] }, extra);
  let unit = 0;
  for (const un of prog.uniforms) {
    if (un.type === gl.SAMPLER_2D || un.type === gl.SAMPLER_3D) {
      const t = extra[un.name] || T[un.name];
      if (!t) { continue; }
      gl.activeTexture(gl.TEXTURE0 + unit); gl.bindTexture(t.target, t.t); gl.uniform1i(un.loc, unit); unit++;
      continue;
    }
    const v = vals[un.name];
    if (v === undefined) continue;
    if (un.type === gl.INT) gl.uniform1i(un.loc, v);
    else if (typeof v === 'number') gl.uniform1f(un.loc, v);
    else if (v.length === 2) gl.uniform2fv(un.loc, v);
    else if (v.length === 3) gl.uniform3fv(un.loc, v);
    else gl.uniform4fv(un.loc, v);
  }
}
const draw = () => gl.drawArrays(gl.TRIANGLES, 0, 3);

// The celestial axes in the view's frame for a place and a moment (NightSky.frame in the app).
function celestial() {
  // By default the night sky at its finest (RealSkyFrame.showcaseSky): the Milky Way's centre in the picture.
  if (!P.trueStars) {
    const hour = (((P.tod % 1) + 1) % 1) * 24;
    const sN = Math.min(1, Math.max(0, ((hour + 6) % 24) / 12));
    const mb = G.moonBearing;          // where the Moon is drawn (degrees right of the middle), or undefined
    const aside = (mb === undefined || mb === null) ? 0 : -8 * Math.max(-1, Math.min(1, mb / 6));
    const az = (-5 + 10 * sN + aside) * DEG, el = (11 + 4 * Math.sin(Math.PI * sN)) * DEG, lean = (58 + 10 * sN) * DEG;
    const c = dirAzEl(az, el), r = [Math.cos(az), 0, -Math.sin(az)];
    const uy = norm([-c[1] * c[0], 1 - c[1] * c[1], -c[1] * c[2]]);
    const t = [0, 1, 2].map(i => -Math.cos(lean) * r[i] + Math.sin(lean) * uy[i]);
    const n = [c[1] * t[2] - c[2] * t[1], c[2] * t[0] - c[0] * t[2], c[0] * t[1] - c[1] * t[0]];
    const cel = (ra, dec) => [Math.cos(dec * DEG) * Math.cos(ra * DEG), Math.cos(dec * DEG) * Math.sin(ra * DEG), Math.sin(dec * DEG)];
    const gc = cel(266.40499, -28.93617), gn = cel(192.85948, 27.12825);
    const gm = [gn[1] * gc[2] - gn[2] * gc[1], gn[2] * gc[0] - gn[0] * gc[2], gn[0] * gc[1] - gn[1] * gc[0]];
    const axis = k => [0, 1, 2].map(i => c[i] * gc[k] + n[i] * gn[k] + t[i] * gm[k]);
    const m = v => P.rtl ? [-v[0], v[1], v[2]] : v;
    return { uCelX: m(axis(0)), uCelY: m(axis(1)), uCelZ: m(axis(2)), uGalN: m(n), uGalC: m(c) };
  }
  const lon = P.lon, lat = P.lat;
  const utcHours = (P.tod * 24 - P.tz + 24) % 24;
  const d = (Date.UTC(2026, 0, 1) / 86400000 + 2440587.5 - 2451545.0) + (P.doy - 1) + utcHours / 24;
  const lst = (((280.46061837 + 360.98564736629 * d) % 360) + 360) % 360 + lon;
  const a0 = (chart().facingNorth !== P.rtl ? 0 : 180) * DEG, phi = lat * DEG;
  const view = (ra, dec) => {
    const h = (lst - ra) * DEG, dd = dec * DEG;
    const up = Math.sin(phi) * Math.sin(dd) + Math.cos(phi) * Math.cos(dd) * Math.cos(h);
    const north = Math.cos(phi) * Math.sin(dd) - Math.sin(phi) * Math.cos(dd) * Math.cos(h);
    const east = -Math.cos(dd) * Math.sin(h);
    const v = [east * Math.cos(a0) - north * Math.sin(a0), up, east * Math.sin(a0) + north * Math.cos(a0)];
    return P.rtl ? [-v[0], v[1], v[2]] : v;
  };
  return { uCelX: view(0, 0), uCelY: view(90, 0), uCelZ: view(0, 90), uGalN: view(192.85948, 27.12825), uGalC: view(266.40499, -28.93617) };
}

async function loadStars() {
  const dv = new DataView(await (await fetch('/app/src/main/res/raw/stars.bin')).arrayBuffer());
  const n = dv.getInt32(0);
  const data = new Float32Array(n * 7);
  let o = 4;
  for (let i = 0; i < n; i++) {
    const ra = dv.getFloat32(o) * DEG, dec = dv.getFloat32(o + 4) * DEG, mag = dv.getFloat32(o + 8), k = dv.getInt16(o + 12) / 100; o += 14;
    let r, g, b;
    if (k <= 66) { r = 255; g = 99.47 * Math.log(k) - 161.12; b = k <= 19 ? 0 : 138.52 * Math.log(k - 10) - 305.04; }
    else { r = 329.70 * Math.pow(k - 60, -0.1332); g = 288.12 * Math.pow(k - 60, -0.0755); b = 255; }
    const c = x => (Math.min(255, Math.max(0, x)) * 0.45 + 255 * 0.55) / 255;
    data.set([Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec), mag, c(r), c(g), c(b)], i * 7);
  }
  const vao = gl.createVertexArray(), vbo = gl.createBuffer();
  gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, vbo); gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 3, gl.FLOAT, false, 28, 0);
  gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 4, gl.FLOAT, false, 28, 12);
  gl.bindVertexArray(null);
  G.stars = { vao, n };
}

async function starProgram() {
  const vs = compile(gl.VERTEX_SHADER, HEAD + await src('stars.vert'), 'stars.vert');
  const fs = compile(gl.FRAGMENT_SHADER, HEAD + await src('stars.frag'), 'stars.frag');
  if (!vs || !fs) return null;
  const p = gl.createProgram();
  gl.attachShader(p, vs); gl.attachShader(p, fs); gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) { errors.push('stars link: ' + gl.getProgramInfoLog(p)); return null; }
  const uniforms = [];
  const n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS);
  for (let i = 0; i < n; i++) { const info = gl.getActiveUniform(p, i); uniforms.push({ name: info.name.replace(/\[0\]$/, ''), type: info.type, loc: gl.getUniformLocation(p, info.name) }); }
  return { p, uniforms, label: 'stars', ms: 0, chars: 0 };
}

async function init() {
  const p = G.progs;
  p.noise = await program('noise', ['noise.frag']);
  p.trans = await program('trans', ['common.glsl', 'atmosphere.glsl', 'trans.frag']);
  p.meter = await program('meter', ['common.glsl', 'atmosphere.glsl', 'meter.frag']);
  p.sky = await program('sky', ['common.glsl', 'atmosphere.glsl', 'sky.frag']);
  p.lit = await program('lit', ['common.glsl', 'lit.frag']);
  p.layer = await program('layer', ['common.glsl', 'atmosphere.glsl', 'layer.frag']);
  p.scene = await program('scene', ['common.glsl', 'atmosphere.glsl', 'scene.frag']);
  p.blur = await program('blur', ['common.glsl', 'blur.frag']);
  T.tZero = tex2D(2, 2, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, gl.LINEAR, gl.CLAMP_TO_EDGE);
  { const f = fbo(T.tZero); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT); }
  for (const b of BIOMES) await loadLand(b.id);
  try {
    T.tMilky = await loadPicture('/app/src/main/assets/sky2/night/milkyway.webp');
    gl.bindTexture(gl.TEXTURE_2D, T.tMilky.t); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
  } catch (e) { T.tMilky = T.tZero; }
  try { T.tMilkyHi = await loadPicture('/app/src/main/assets/sky2/night/starfield.webp'); } catch (e) { T.tMilkyHi = T.tZero; }
  try { T.tMoon = await loadPicture('/app/src/main/assets/sky2/night/moon.jpg'); } catch (e) { T.tMoon = T.tZero; }
  p.final = await program('final', ['common.glsl', 'atmosphere.glsl', 'final.frag']);
  p.stars = await starProgram();
  await loadStars();
  if (errors.length) { document.getElementById('log').textContent = errors.join('\n'); return false; }

  // The flat noise tile, built once.
  gl.useProgram(p.noise.p);
  T.tNoise2D = tex2D(256, 256, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, gl.LINEAR, gl.REPEAT);
  const f2 = fbo(T.tNoise2D);
  gl.viewport(0, 0, 256, 256);
  gl.uniform1i(gl.getUniformLocation(p.noise.p, 'uMode'), 1);
  gl.uniform1f(gl.getUniformLocation(p.noise.p, 'uSize'), 256);
  draw();
  gl.bindTexture(gl.TEXTURE_2D, T.tNoise2D.t);
  gl.generateMipmap(gl.TEXTURE_2D);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);

  T.tTrans = hdr(256, 64); G.fTrans = fbo(T.tTrans);
  T.tMeter = hdr(10, 1, gl.NEAREST); G.fMeter = fbo(T.tMeter);
  T.tSky = hdr(Math.ceil(W / 8), Math.ceil(H / 8)); G.fSky = fbo(T.tSky);
  T.tStars = ldr(4, 4);
  sizeBuffers();
  return true;
}

function sizeBuffers() {
  const sw = Math.ceil(W * P.sceneScale), sh = Math.ceil(H * P.sceneScale);
  T.tScene = hdr(sw, sh); G.fScene = fbo(T.tScene);
  // (0.32, RealSkyEngine) The soft copies are read mirrored past their edges (not clamped: the screen's foot drawn out).
  const soft = (w, h) => tex2D(w, h, gl.RGBA16F, gl.RGBA, gl.HALF_FLOAT, gl.LINEAR, gl.MIRRORED_REPEAT);
  G.b4 = soft(Math.ceil(sw / 4), Math.ceil(sh / 4)); G.fB4 = fbo(G.b4);
  G.b8a = soft(Math.ceil(sw / 8), Math.ceil(sh / 8)); G.fB8a = fbo(G.b8a);
  G.b8b = soft(Math.ceil(sw / 8), Math.ceil(sh / 8)); G.fB8b = fbo(G.b8b);
  T.tBlur = G.b8a;
  G.sized = [P.cloudScale, P.sceneScale].join();
}

function frame(amort = 16) {
  if (G.sized !== [P.cloudScale, P.sceneScale].join()) sizeBuffers();
  updateUniforms();
  const p = G.progs;
  if (G.dirty.trans) { use(p.trans, G.fTrans); draw(); G.dirty.trans = false; }
  if (G.dirty.light) { use(p.meter, G.fMeter); draw(); use(p.sky, G.fSky); draw(); G.dirty.light = false; }
  const swap = n => n === 'top' ? n : (n[0] === 'l' ? 'r' : 'l') + n.slice(1);
  const lit = (pic, lw, target) => {
    const names = P.rtl ? lw.names.map(swap) : lw.names;
    const gn = P.rtl ? ['gr', 'gl'] : ['gl', 'gr'];
    const glow = smooth(12, 2, G.info.el);
    const sx = n => pic.s[n] || T.tZero;
    use(p.lit, target, { tS0: sx(names[0]), tS1: sx(names[1]), tS2: sx(names[2]), tS3: sx(names[3]), tS4: sx(names[4]), tG0: sx(gn[0]), tG1: sx(gn[1]),
      uLitW: lw.w.slice(0, 4), uLitV: [lw.w[4], lw.glow[0] * glow, lw.glow[1] * glow, P.rtl ? 1 : 0] });
    draw();
  };
  // The land's pictures for this scenery, and its shading under the light of the moment.
  const land = LAND[(BIOMES[P.biome] || BIOMES[0]).id];
  if (land) {
    const m = land.meta;
    u.uLandFrame = [m.width, m.horizon, m.top, m.height];
    u.uLandInfo = [1, m.water || 0, m.sMax, land.m ? 1 : 0];
    u.uShore = m.shore || [0, 0, 0, 0];
    T.tLandA = land.a; T.tLandK = land.k; T.tLandG = land.g; T.tLandLit = land.lit; T.tLandM = land.m || T.tZero;
    // The season (P.year: 0 midwinter .. 0.5 midsummer; null: the scenery's own pictures as they are).
    const pic = i => (SEASONS[i] !== m.season && land.seasons[SEASONS[i]]) || land;
    const turn = P.year === null || P.year === undefined ? { from: 0, to: 0, mix: 0, none: true } : seasonsBetween(P.year);
    const s1 = turn.none ? land : pic(turn.from), s2 = turn.none ? land : pic(turn.to);
    T.tLandA = s1.a; T.tLandK = s1.k; T.tLandA2 = s2.a; T.tLandK2 = s2.k;
    const winterShown = m.winterBaked && !turn.none ? (turn.from === 0 ? 1 - turn.mix : 0) + (turn.to === 0 ? turn.mix : 0) : 0;
    u.uSeason = [s1 === s2 ? 0 : turn.mix, 1 - winterShown, 0, 0];
    // (The land's picture is not mirrored here: scene.frag mirrors the lookup. Only the Suns change sides.)
    const rtl = P.rtl; P.rtl = false;
    const lw = Object.assign({}, G.landLight, rtl ? { names: G.landLight.names.map(swap), glow: [G.landLight.glow[1], G.landLight.glow[0]] } : {});
    lit(land, lw, land.fLit);
    P.rtl = rtl;
  } else { u.uShore = [0, 0, 0, 0]; u.uLandFrame = [1080, 1056, 0, 1]; u.uLandInfo = [0, 0, 2, 0]; T.tLandA = T.tZero; T.tLandK = T.tZero; T.tLandG = T.tZero; T.tLandLit = T.tZero; T.tLandM = T.tZero; T.tLandA2 = T.tZero; T.tLandK2 = T.tZero; u.uSeason = [0, 1, 0, 0]; }
  // The three layers of cloud, each in the light of the moment.
  let cover = 0, any = 0;
  // (Each layer is drawn into a window of the sky round the view; a set is a wider window, turned by its drift.)
  if (!G.win) G.win = [0, 1, 2].map(() => { const t = hdr(1144, 902); return { t, f: fbo(t) }; });
  [[P.skyHigh, P.slideHigh, P.skyHigh2, P.turnHigh, P.turnHigh2], [P.skyMid, P.slideMid, P.skyMid2, P.turnMid, P.turnMid2], [P.skyLow, P.slideLow, P.skyLow2, P.turnLow, P.turnLow2]].forEach(([id, slide, id2, turn, turn2], i) => {
    // (The sets of a level pass side by side, 64 degrees from one middle to the next: the second is the next on the way.)
    const sets = [[id, slide, 1, turn], [id2, slide - 64, 1, turn2]].filter(e => e[0] && SKIES[e[0]] && Math.abs(e[1]) < 73);
    if (!sets.length) { T['tCloud' + i] = T.tZero; return; }
    // (A set turned about is lit from the other side: RealSkyEngine.layer. Each set is lit just before it is drawn,
    // since the bench keeps one lit picture a set and the same set may be on show both ways round.)
    const turnedLight = { ...G.cloudLight, names: G.cloudLight.names.map(swap), glow: [G.cloudLight.glow[1], G.cloudLight.glow[0]] };
    const W = G.win[i];
    gl.bindFramebuffer(gl.FRAMEBUFFER, W.f.f); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE);
    sets.forEach(([sid, sl, share, turned]) => {
      const S = SKIES[sid], m = S.meta;
      gl.disable(gl.BLEND);
      lit(S, turned ? turnedLight : G.cloudLight, S.fLit);
      gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE);
      const level = typeof m.layer === 'number' ? m.layer : m.layer === 'high' ? 2 : m.layer === 'mid' ? 1 : 0;
      use(p.layer, W.f, { tA: S.a, tF: S.f, tK: S.k, tG: S.g, tLit: S.lit, uLay: [m.rMax, level, share, (P.rtl ? 1 : 0) + (turned ? 2 : 0)],
        uLayFrame: [m.azHalf || 29.4, m.elMin === undefined ? -1 : m.elMin, m.elMax || 40, sl] });
      draw();
      cover = 1 - (1 - cover) * (1 - (m.coverSeen === undefined ? m.cover : m.coverSeen) * share * Math.min(1, Math.max(0, (Math.min(26, 32 - sl) - Math.max(-26, -32 - sl)) / 52)));
    });
    gl.disable(gl.BLEND);
    T['tCloud' + i] = W.t; any = 1;
  });
  u.uCloudD = [0, 0, 0, any];
  u.uCloudF0 = u.uCloudF1 = u.uCloudF2 = [1080, 1056, 1350, 1080];
  u.uCover = cover;
  use(p.scene, G.fScene); draw();
  if (u.uNight > 0.05 && G.stars) {
    use(p.stars, G.fScene);
    gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE);
    gl.bindVertexArray(G.stars.vao); gl.drawArrays(gl.POINTS, 0, G.stars.n); gl.bindVertexArray(null);
    gl.disable(gl.BLEND);
  }
  // (uSrcScale, uSceneScale: the whole target holds the picture; the phone draws smaller only while dragged.)
  use(p.blur, G.fB4, { tSrc: T.tScene, uMode: 0, uDir: [1 / T.tScene.w, 1 / T.tScene.h], uSrcScale: [1, 1] }); draw();
  use(p.blur, G.fB8a, { tSrc: G.b4, uMode: 0, uDir: [1 / G.b4.w, 1 / G.b4.h], uSrcScale: [1, 1] }); draw();
  use(p.blur, G.fB8b, { tSrc: G.b8a, uMode: 1, uDir: [1.6 / G.b8a.w, 0], uSrcScale: [1, 1] }); draw();
  use(p.blur, G.fB8a, { tSrc: G.b8b, uMode: 1, uDir: [0, 1.6 / G.b8a.h], uSrcScale: [1, 1] }); draw();
  use(p.final, null, { uSceneScale: [1, 1, 0.5 / T.tScene.w, 0.5 / T.tScene.h] }); draw();
  G.frame++;
}

// ---- The sun path over the scene ------------------------------------------------------------------------------
//
// The app draws the Sun's path and the prayers on it over the renderer's picture (LivingSky.kt, layers 3 and 5, in
// Compose). `P.arc`: 0 = none; 1 = drawn here the way LivingSky draws it, so sheets show the screen as a whole.
const DP = () => W / 412;
const hexRgb = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const mixRgb = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t);
const rgba = (c, a) => `rgba(${c.map(v => Math.round(v)).join(',')},${a})`;
function prayerFractions() {
  const ch = chart();
  const decl = -23.44 * Math.cos(2 * Math.PI * (P.doy + 10) / 365);
  const asrEl = Math.atan(1 / (1 + Math.tan(Math.abs(P.lat - decl) * DEG))) / DEG;
  const out = { FAJR: ch.fajr, SHURUQ: ch.rise, DHUHR: ch.noonF + 2 / 1440, ASR: crossing(asrEl, false), MAGHRIB: ch.set, ISHA: ch.isha };
  for (const k of Object.keys(out)) if (out[k] === undefined) delete out[k];
  return out;
}
function overlay(g, ox = 0, oy = 0, s = 1) {
  if (!P.arc) return;
  const ch = chart(), dp = DP();
  const f = ((P.tod % 1) + 1) % 1;
  const el = elevationAt(f);
  const hy = hz() * H;
  const golden = smooth(0, 1, 1 - Math.abs(el - 1) / 10);
  const sunCore = mixRgb(hexRgb('#FFEDC2'), hexRgb('#FFC27A'), golden * 0.75);
  const sunGlow = mixRgb(hexRgb('#FFD58C'), hexRgb('#FF9A62'), golden * 0.6);
  g.save();
  g.translate(ox, oy); g.scale(s, s);
  // (0.27) The day's arch and the night's parts told apart by the time (the arch may end over the true horizon).
  const pts = ch.dayTo > ch.dayFrom ? ch.points(ch.dayFrom, ch.dayTo) : [];
  const trace = (ps) => { g.beginPath(); ps.forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y)); };
  const path = () => trace(pts);
  const passed = f > ch.dayFrom && ch.dayTo > ch.dayFrom ? ch.points(ch.dayFrom, Math.min(f, ch.dayTo)) : [];
  const stroke = 1.6 * dp;
  const sx = ch.x(f), sy = ch.y(el, f);
  g.lineCap = 'round'; g.lineJoin = 'round';
  if (P.legacy) {
    // As until 0.17: cut at the level horizon, the line cut square across the Sun.
    g.save(); g.beginPath(); g.rect(0, 0, W, hy); g.clip();
    g.setLineDash([2 * dp, 5 * dp]); g.strokeStyle = 'rgba(255,255,255,0.5)'; g.lineWidth = stroke * 0.8; path(); g.stroke(); g.setLineDash([]);
    g.beginPath(); g.rect(P.rtl ? sx : 0, 0, P.rtl ? W - sx : sx, hy); g.clip();
    g.strokeStyle = rgba(sunGlow, 0.24); g.lineWidth = stroke * 4; path(); g.stroke();
    g.strokeStyle = rgba(sunCore, 0.95); g.lineWidth = stroke; path(); g.stroke();
    g.restore();
  } else {
    // (0.20, LivingSky layer 4b) In front of the land, above the level horizon; meeting the Sun softly; a soft shade
    // under the line, stronger by day.
    const land = LAND[(BIOMES[P.biome] || BIOMES[0]).id];
    const sky = land && land.meta.skyline;
    g.save(); g.beginPath(); g.rect(0, 0, W, hy); g.clip();
    const disc = 0.0135 * DISC_SCALE * P.focal * W, reach = disc * 3.2;
    const day = smooth(-4, 12, el);
    const meet = c => { const gr = g.createRadialGradient(sx, sy, 0, sx, sy, reach); gr.addColorStop(0, 'rgba(0,0,0,0)'); gr.addColorStop(0.24, 'rgba(0,0,0,0)'); gr.addColorStop(0.62, c); gr.addColorStop(1, c); return gr; };
    const shade = `rgba(0,0,0,${0.04 + 0.08 * day})`;
    g.strokeStyle = meet(shade); g.lineWidth = stroke * 2.4; path(); g.stroke();
    g.setLineDash([2 * dp, 5 * dp]);
    g.strokeStyle = meet('rgba(255,255,255,0.5)'); g.lineWidth = stroke * 0.8; path(); g.stroke();
    g.setLineDash([]);
    // (0.23) The day so far, in gold: the path up to the Sun.
    g.strokeStyle = meet(rgba(sunGlow, 0.24)); g.lineWidth = stroke * 4; trace(passed); g.stroke();
    g.strokeStyle = meet(rgba(sunCore, 0.95)); g.lineWidth = stroke; trace(passed); g.stroke();
    g.restore();
    // (0.23) Under the horizon, Fajr to Isha: the path at the Sun's real depth, faint and dashed.
    g.save();
    g.setLineDash([2 * dp, 5 * dp]); g.strokeStyle = 'rgba(255,255,255,0.30)'; g.lineWidth = stroke * 0.8;
    if (ch.start < ch.dayFrom) { trace(ch.points(ch.start, ch.dayFrom)); g.stroke(); }
    if (ch.end > ch.dayTo) { trace(ch.points(ch.dayTo, ch.end)); g.stroke(); }
    g.setLineDash([]);
    g.restore();
    // Where the land stands in front of the Sun, a ring on the path shows where it is (SunLift.skylineY in the app).
    if (sky && el > -1) {
      const n = sky.length, u = Math.min(0.9999, Math.max(0, sx / W)), k = Math.min(n - 1, Math.floor(u * n));
      const top = Math.min(hy, hy - sky[P.rtl ? n - 1 - k : k] * P.focal * W);   // (0.30: the picture's order; until 0.29 reversed)
      const hidden = smooth(-disc * 0.2, disc * 1.4, sy - top) * smooth(-1, -0.4, el);   // (0.30: as LivingSky.sunHidden)
      if (hidden > 0.01) {
        const ring = (r, c, fill, wdt) => { g.beginPath(); g.arc(sx, sy, r, 0, 7); if (fill) { g.fillStyle = c; g.fill(); } else { g.strokeStyle = c; g.lineWidth = wdt; g.stroke(); } };
        ring(disc * 1.9, `rgba(0,0,0,${0.16 * hidden})`, true);
        ring(disc * 1.6, rgba(sunGlow, 0.30 * hidden), true);
        ring(disc * 1.15, rgba(sunCore, 0.95 * hidden), false, 1.6 * dp);
        ring(disc * 0.32, `rgba(255,255,255,${0.85 * hidden})`, true);
      }
    }
  }
  // The prayers on the path (layer 5).
  const marks = prayerFractions();
  // (0.30, LivingSky's marks) Where the Sun's disc stands on a mark, the mark gives way to it.
  const sunShown = smooth(-1.10, -0.80, el);
  for (const [p, mf] of Object.entries(marks)) {
    const x = ch.x(mf), y = ch.y(elevationAt(mf), mf);
    const passed = smooth(-1, 1, (f - mf) / (4 / 1440));
    const a = 1 - sunShown * (1 - smooth(9 * dp, 20 * dp, Math.hypot(x - sx, y - sy)));
    if (y > hy + 2 * dp) { g.fillStyle = `rgba(0,0,0,${0.28 * a})`; g.beginPath(); g.arc(x, y, 7 * dp, 0, 7); g.fill(); }
    if (passed < 1) { g.strokeStyle = `rgba(255,255,255,${0.8 * (1 - passed) * a})`; g.lineWidth = 1.2 * dp; g.beginPath(); g.arc(x, y, 3.4 * dp, 0, 7); g.stroke(); }
    if (passed > 0) { g.fillStyle = `rgba(255,255,255,${0.95 * passed * a})`; g.beginPath(); g.arc(x, y, (3.4 - 0.4 * passed) * dp, 0, 7); g.fill(); }
  }
  g.restore();
}

// ---- Console API -------------------------------------------------------------------------------------------------

const bench = {
  P, G, T, gl, errors,
  set(o) {
    if (o.biome !== undefined && typeof o.biome === 'string') o.biome = BIOMES.findIndex(b => b.id === o.biome);
    if (o.biome !== undefined && o.biome !== P.biome) { const b = BIOMES[o.biome]; Object.assign(P, { waterRough: b.water[0], waterClear: b.water[1] }); }
    Object.assign(P, o); return bench;
  },
  frame,
  // Draws until every cloud pixel has been redone for the current state.
  settle() { frame(); frame(); gl.finish(); return bench; },
  time(n = 30, amort = 16) { gl.finish(); const t0 = performance.now(); for (let i = 0; i < n; i++) frame(amort); gl.finish(); return (performance.now() - t0) / n; },
  async save(name, scale = 1) {
    const c = document.createElement('canvas');
    c.width = Math.round(W * scale); c.height = Math.round(H * scale);
    c.getContext('2d').drawImage(canvas, 0, 0, c.width, c.height);
    overlay(c.getContext('2d'), 0, 0, scale);
    const data = c.toDataURL(name.endsWith('.jpg') ? 'image/jpeg' : 'image/png', 0.9);
    await fetch('/save/' + name, { method: 'POST', body: data });
    return name;
  },
  // A contact sheet: each entry is a set of overrides; tiles are drawn at `scale` of the full size.
  async sheet(name, list, cols = 4, scale = 0.33, crop = 1) {
    const tw = Math.round(W * scale), th = Math.round(H * scale * crop);
    const rows = Math.ceil(list.length / cols);
    const c = document.createElement('canvas');
    c.width = tw * cols; c.height = th * rows;
    const g = c.getContext('2d');
    list.forEach((o, i) => {
      bench.set(o).settle();
      g.drawImage(canvas, 0, 0, W, H * crop, (i % cols) * tw, Math.floor(i / cols) * th, tw, th);
      g.save(); g.beginPath(); g.rect((i % cols) * tw, Math.floor(i / cols) * th, tw, th); g.clip();
      overlay(g, (i % cols) * tw, Math.floor(i / cols) * th, tw / W);
      g.restore();
    });
    await fetch('/save/' + name, { method: 'POST', body: c.toDataURL(name.endsWith('.jpg') ? 'image/jpeg' : 'image/png', 0.9) });
    return name;
  },
  // A cropped picture round the horizon (the scenery cards in Settings): saved at w x h.
  async thumb(name, w = 560, h = 420, above = 0.62) {
    const hy = hz() * H;
    const sh = W * h / w, sy = Math.max(0, hy - sh * above);
    const c = document.createElement('canvas');
    c.width = w; c.height = h;
    c.getContext('2d').drawImage(canvas, 0, sy, W, sh, 0, 0, w, h);
    const mime = name.endsWith('.webp') ? 'image/webp' : name.endsWith('.jpg') ? 'image/jpeg' : 'image/png';
    await fetch('/save/' + name, { method: 'POST', body: c.toDataURL(mime, 0.86) });
    return name;
  },
  // The light of the moment as the shaders have it (tMeter: skylight from above and from the horizon, sunlight on the
  // ground, at the three cloud levels, the disc, moonlight, the glow): for looking into what a picture is made of.
  meter() {
    gl.bindFramebuffer(gl.FRAMEBUFFER, G.fMeter.f);
    const a = new Float32Array(40);
    gl.readPixels(0, 0, 10, 1, gl.RGBA, gl.FLOAT, a);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    return Array.from({ length: 10 }, (_, i) => Array.from(a.slice(i * 4, i * 4 + 3)).map(v => +v.toFixed(3)));
  },
  compileTimes() { return Object.values(G.progs).map(p => p && `${p.label}: ${p.ms.toFixed(0)} ms, ${p.chars} chars`).join('\n'); },
};
bench.loadSky = loadSky; bench.SKIES = SKIES; bench.LAND = LAND;
bench.crossing = crossing; bench.elevationAt = elevationAt; bench.overlay = overlay; bench.chart = chart;
window.bench = bench;

init().then(ok => {
  window.benchReady = ok;
  if (ok) { bench.settle(); document.getElementById('log').textContent = 'ready\n' + bench.compileTimes(); }
});
