// Minhad's weather signs (design prototype, 0.36): small multicolour drawings on a 32 x 32 grid, one per kind of sky.
// The app will carry the same drawings as vector drawables; here they are SVG strings.
const C = { sun: '#FFCC57', sunDeep: '#FFB23F', moon: '#EEF1FF', cloud: '#FFFFFF', cloudShade: '#D3DCEA', rain: '#8CC8FF', dust: '#E9C79B', wind: '#FFFFFF', gold: '#E3C27E' };

function sunShape(cx, cy, r, rays = true) {
  let s = `<circle cx="${cx}" cy="${cy}" r="${r}" fill="url(#gSun)"/>`;
  if (rays) for (let i = 0; i < 8; i++) {
    const a = i * Math.PI / 4, r1 = r + 2.6, r2 = r + 5.4;
    s += `<line x1="${cx + r1 * Math.cos(a)}" y1="${cy + r1 * Math.sin(a)}" x2="${cx + r2 * Math.cos(a)}" y2="${cy + r2 * Math.sin(a)}" stroke="${C.sun}" stroke-width="2.1" stroke-linecap="round"/>`;
  }
  return s;
}
function moonShape(cx, cy, r) {
  // a crescent: the disc less a disc offset towards the upper right
  return `<path d="M ${cx + r * 0.25} ${cy - r} A ${r} ${r} 0 1 0 ${cx + r} ${cy + r * 0.3} A ${r * 0.82} ${r * 0.82} 0 1 1 ${cx + r * 0.25} ${cy - r} Z" fill="${C.moon}"/>`;
}
function cloudShape(x, y, w, dark = false) {
  // a cumulus outline built of three arcs on a flat base; (x, y) is the base's left end
  const h = w * 0.62, k = w / 22;
  const top = dark ? '#C9D2E0' : '#FFFFFF', bottom = dark ? '#9AA6B8' : C.cloudShade;
  return `<defs><linearGradient id="gc${dark ? 1 : 0}${Math.round(x)}${Math.round(y)}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${top}"/><stop offset="1" stop-color="${bottom}"/></linearGradient></defs>
  <path d="M ${x + 4 * k} ${y} H ${x + 18.5 * k} A ${4.4 * k} ${4.4 * k} 0 0 0 ${x + 18.2 * k} ${y - 8.7 * k} A ${6.3 * k} ${6.3 * k} 0 0 0 ${x + 6.6 * k} ${y - 9.8 * k} A ${4.9 * k} ${4.9 * k} 0 0 0 ${x + 4 * k} ${y} Z" fill="url(#gc${dark ? 1 : 0}${Math.round(x)}${Math.round(y)})"/>`;
}
const DEFS = `<defs><radialGradient id="gSun" cx="0.4" cy="0.35" r="0.7"><stop offset="0" stop-color="#FFE28A"/><stop offset="1" stop-color="${C.sunDeep}"/></radialGradient></defs>`;

const SIGNS = {
  clear_day: () => sunShape(16, 16, 6.2),
  clear_night: () => moonShape(16, 16, 9),
  partly_day: () => sunShape(12.5, 12, 5, true) + cloudShape(6, 27, 23),
  partly_night: () => moonShape(13, 12, 7) + cloudShape(6, 27, 23),
  mostly: () => cloudShape(2, 23, 18, true) + cloudShape(8, 28, 22),
  cloudy: () => cloudShape(4, 25, 25),
  haze_day: () => sunShape(16, 13, 7.5, false) + veil(),
  haze_night: () => moonShape(16, 12, 7.5) + veil(),
  wind: () => `<g fill="none" stroke="${C.wind}" stroke-width="2.2" stroke-linecap="round">
      <path d="M4 12 H19 a3.5 3.5 0 1 0 -3.5 -3.5"/><path d="M4 18 H24 a3.5 3.5 0 1 1 -3.5 3.5"/><path d="M4 24 H13"/></g>`,
  rain: () => cloudShape(4, 19, 25, true) + [9, 15.5, 22].map(x => `<line x1="${x}" y1="23" x2="${x - 2}" y2="29" stroke="${C.rain}" stroke-width="2.3" stroke-linecap="round"/>`).join(''),
  sunrise: () => `<line x1="3" y1="24" x2="29" y2="24" stroke="${C.sun}" stroke-width="2" stroke-linecap="round"/>` + `<path d="M9 24 A7 7 0 0 1 23 24 Z" fill="url(#gSun)"/>` +
    `<path d="M16 6 V13 M12.5 9.5 L16 6 L19.5 9.5" fill="none" stroke="${C.sun}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`,
  sunset: () => `<line x1="3" y1="24" x2="29" y2="24" stroke="${C.sun}" stroke-width="2" stroke-linecap="round"/>` + `<path d="M9 24 A7 7 0 0 1 23 24 Z" fill="url(#gSun)"/>` +
    `<path d="M16 5 V12 M12.5 8.5 L16 12 L19.5 8.5" fill="none" stroke="${C.sun}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`,
};
// a veil of dust: three staggered rows of dots over the lower half of the disc
function veil() {
  let v = '';
  [[18.5, 0], [22.5, 2], [26.5, 0]].forEach(([y, off], r) => { for (let x = 5 + off; x <= 27; x += 4) v += `<circle cx="${x}" cy="${y}" r="${r === 1 ? 1.45 : 1.3}" fill="${C.dust}" opacity="${r === 1 ? 0.95 : 0.8}"/>`; });
  return v;
}
function sign(kind, size = 28) {
  return `<svg class="sign" width="${size}" height="${size}" viewBox="0 0 32 32">${DEFS}${(SIGNS[kind] || SIGNS.cloudy)()}</svg>`;
}
