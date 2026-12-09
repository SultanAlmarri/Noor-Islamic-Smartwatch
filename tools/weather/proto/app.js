// Minhad weather, design prototype round 4 (0.36): built from Dubai's real forecast (data/*.json) for the owner to judge.
// The best of the world's best apps, fitted to Minhad: Samsung's order (the scenery as a band at the top, the place, the
// temperature; the hours on a line; a small card of one-line insights; yesterday and today at the head of the days),
// Apple's range bars and restraint, Pixel's and Clime's one-line insights, CARROT's and Hello Weather's charts, and
// Minhad's own: its real sky, which you drag through the day from Fajr to Isha, and the prayers standing in the hours.
const Q = new URLSearchParams(location.search);
const AR = Q.get('lang') === 'ar', IND = AR && Q.get('digits') === 'arab';
const NOW = +(Q.get('now') || 10);                       // local hours on 9 December 2026
const FIXED_AT = Q.has('at') ? +Q.get('at') : null;      // a dragged moment, held still for a picture
const SCROLL = +(Q.get('scroll') || 0);
const TRANS = Q.has('trans') ? +Q.get('trans') : null;    // the opening transition held at a point, for a picture
const START_WX = Q.get('view') === 'wx' || SCROLL > 0 || FIXED_AT !== null;
document.documentElement.lang = AR ? 'ar' : 'en';
document.documentElement.dir = AR ? 'rtl' : 'ltr';

// ---- numbers and times ----
const digits = s => IND ? String(s).replace(/[0-9]/g, d => '٠١٢٣٤٥٦٧٨٩'[d]).replace(/\./g, '٫') : String(s);
const r0 = x => digits(Math.round(x));
const T = x => AR ? `⁦${r0(x)}°⁩` : `${r0(x)}°`;
const pct = n => AR ? `⁦${digits(n)}${IND ? '٪' : '%'}⁩` : `${n}%`;
const AMPM = h => (((h % 24) + 24) % 24) < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM');
function clock(h, suffix = true) {
  h = ((h % 24) + 24) % 24; let hh = Math.floor(h), mm = Math.round((h - hh) * 60); if (mm === 60) { hh++; mm = 0; }
  return digits(`${hh % 12 === 0 ? 12 : hh % 12}:${String(mm).padStart(2, '0')}`) + (suffix ? ` ${AMPM(hh)}` : '');
}
function hourWord(h) { const hh = ((Math.round(h) % 24) + 24) % 24; return `${digits(hh % 12 === 0 ? 12 : hh % 12)} ${AMPM(hh)}`; }
const dur = (h, m) => AR ? (h ? `${digits(h)} س ${digits(m)} د` : `${digits(m)} د`) : (h ? `${h} h ${m} min` : `${m} min`);

// Dubai's prayer times on 9 December 2026 (the app computes the real ones; the weather never moves them).
const PRAYERS = [['fajr', 5 + 32 / 60], ['dhuhr', 12 + 13 / 60], ['asr', 15 + 12 / 60], ['maghrib', 17 + 32 / 60], ['isha', 18 + 48 / 60]];
const SUNRISE = 6 + 52 / 60, SUNSET = 17 + 29 / 60, SUNRISE2 = 24 + 6 + 53 / 60;
const isDay = h => { const x = ((h % 24) + 24) % 24; return x > SUNRISE && x < SUNSET; };
const QIBLA = 258.3;   // the Qibla's bearing from Dubai

const DIR_EN = ['north', 'northeast', 'east', 'southeast', 'south', 'southwest', 'west', 'northwest'];
const FROM_AR = ['من الشمال', 'من الشمال الشرقي', 'من الشرق', 'من الجنوب الشرقي', 'من الجنوب', 'من الجنوب الغربي', 'من الغرب', 'من الشمال الغربي'];
const S = AR ? {
  place: 'دبي', yesterday: 'أمس', today: 'اليوم', now: 'الآن', fajr: 'الفجر', shuruq: 'الشروق', dhuhr: 'الظهر', asr: 'العصر', maghrib: 'المغرب', isha: 'العشاء',
  sunrise: 'الشروق', sunset: 'الغروب', dayNames: ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'],
  cond: { clear_day: 'مشمس', clear_night: 'صافٍ', partly_day: 'غائم جزئيًا', partly_night: 'غائم جزئيًا', mostly: 'غائم في معظمه', cloudy: 'غائم', haze_day: 'مغبر', haze_night: 'مغبر', rain: 'مطر' },
  feels: t => `الإحساس ${t}`, forecast: 'توقعات',
  sumDay: (c, t, p) => `${c}، ونحو ${t} قرب ${p}.`, sumNight: (c, t) => `${c} الليلة، ونحو ${t} عند الفجر.`, sumDust: p => ` غبار ${p}.`,
  afterP: n => `بعد ${n}`, beforeP: n => `قبل ${n}`,
  hrs48: 'توقعات ٤٨ ساعة', d15: 'توقعات ١٥ يومًا', fewer: 'أيام أقل', drag: 'اسحب السماء لتتنقل خلال اليوم',
  insDust: 'الغبار', insDustV: (a, b) => `في الأجواء ${a} – ${b}`, insDustNow: b => `في الأجواء الآن حتى ${b}`,
  insSun: 'الغروب', insSunV: (s, m) => `${s}، قبل المغرب بـ${digits(m)} د`,
  insTom: 'غدًا', insTomV: (d, w) => (d === 0 ? 'مشابه لليوم' : `أبرد بنحو ${digits(Math.abs(d))}°`.replace('أبرد', d < 0 ? 'أبرد' : 'أدفأ')) + (w ? ' مع رياح نشطة' : ''),
  moon: 'القمر', moonPh: ['محاق', 'هلال متزايد', 'تربيع أول', 'أحدب متزايد', 'بدر', 'أحدب متناقص', 'تربيع ثانٍ', 'هلال متناقص'], lit: p => `مضاء ${p}`, age: d => `عمره ${d} يوم`,
  moonrise: 'شروق القمر', moonset: 'غروب القمر', dist: 'المسافة', moonNow: 'الآن', below: 'تحت الأفق', up: (dir, h) => `${dir} · ارتفاع ${h}°`,
  qName: ['محاق', 'تربيع أول', 'بدر', 'تربيع ثانٍ'], months: ['يناير', 'فبراير', 'مارس', 'أبريل', 'مايو', 'يونيو', 'يوليو', 'أغسطس', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر'], dirs: ['ش', 'ش ق', 'ق', 'ج ق', 'ج', 'ج غ', 'غ', 'ش غ'],
  air: 'جودة الهواء', aqiWord: ['جيدة', 'مقبولة', 'غير صحية للحساسين', 'غير صحية', 'غير صحية جدًا', 'خطرة'], dustRise: p => `يزداد الغبار ${p}`,
  uv: 'الأشعة فوق البنفسجية', uvWord: ['منخفضة', 'متوسطة', 'مرتفعة', 'مرتفعة جدًا', 'شديدة'],
  feelsT: 'الإحساس', feelsWord: ['قريبة من الفعلية', 'أبرد من الفعلية', 'أدفأ من الفعلية'],
  wind: 'الرياح', windSub: (d, g) => `${FROM_AR[d]} · الهبات ${g}`, qibla: 'القبلة',
  hum: 'الرطوبة', dew: t => `نقطة الندى ${t}`, vis: 'مدى الرؤية', visWord: ['صافٍ', 'غبار خفيف', 'مغبر', 'ضعيف'],
  pres: 'الضغط', presWord: { rising: 'يرتفع', falling: 'ينخفض', steady: 'ثابت' }, sea: 'البحر', waves: h => `الموج ${digits(h)} م`,
  sources: 'Open-Meteo (ECMWF) · كوبرنيكوس (CAMS)', updated: t => `حُدّث ${t}`, kmh: 'كم/س', km: 'كم', hPa: 'هكتوباسكال',
  date: 'الأربعاء <span>٩ ديسمبر ٢٠٢٦</span>', hijri: '٢٩ جمادى الآخرة ١٤٤٨ هـ', hijriShort: '٢٩ جمادى الآخرة', inX: d => `بعد ${d}`, nav: ['اليوم', 'القبلة', 'الأذان', 'الإعدادات'],
  tap: t => `اضغط ⁦${t}⁩ في الأعلى لفتح الطقس`, lang: 'English', homeLink: 'الشاشة الرئيسية',
} : {
  place: 'Dubai', yesterday: 'Yesterday', today: 'Today', now: 'Now', fajr: 'Fajr', shuruq: 'Shuruq', dhuhr: 'Dhuhr', asr: 'Asr', maghrib: 'Maghrib', isha: 'Isha',
  sunrise: 'Sunrise', sunset: 'Sunset', dayNames: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
  cond: { clear_day: 'Sunny', clear_night: 'Clear', partly_day: 'Partly cloudy', partly_night: 'Partly cloudy', mostly: 'Mostly cloudy', cloudy: 'Cloudy', haze_day: 'Hazy', haze_night: 'Hazy', rain: 'Rain' },
  feels: t => `Feels like ${t}`, forecast: 'Forecast',
  sumDay: (c, t, p) => `${c}, ${t} around ${p}.`, sumNight: (c, t) => `${c} tonight, ${t} by Fajr.`, sumDust: p => ` Dust ${p}.`,
  afterP: n => `after ${n}`, beforeP: n => `before ${n}`,
  hrs48: '48-hour forecast', d15: '15-day forecast', fewer: 'Fewer days', drag: 'Drag the sky to move through the day',
  insDust: 'Dust', insDustV: (a, b) => `In the air ${a} – ${b}`, insDustNow: b => `In the air now, until ${b}`,
  insSun: 'Sunset', insSunV: (s, m) => `${s}, ${m} min before Maghrib`,
  insTom: 'Tomorrow', insTomV: (d, w) => (d === 0 ? 'Much the same' : `About ${Math.abs(d)}° ${d < 0 ? 'cooler' : 'warmer'}`) + (w ? ' and windy' : ''),
  moon: 'Moon', moonPh: ['New moon', 'Waxing crescent', 'First quarter', 'Waxing gibbous', 'Full moon', 'Waning gibbous', 'Last quarter', 'Waning crescent'], lit: p => `${p} lit`, age: d => `${d} days old`,
  moonrise: 'Moonrise', moonset: 'Moonset', dist: 'Distance', moonNow: 'Now', below: 'Below the horizon', up: (dir, h) => `${dir}, ${h}° up`,
  qName: ['New moon', 'First quarter', 'Full moon', 'Last quarter'], months: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'], dirs: ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'],
  air: 'Air quality', aqiWord: ['Good', 'Moderate', 'Unhealthy for sensitive groups', 'Unhealthy', 'Very unhealthy', 'Hazardous'], dustRise: p => `Dust rises ${p}`,
  uv: 'UV index', uvWord: ['Low', 'Moderate', 'High', 'Very high', 'Extreme'],
  feelsT: 'Feels like', feelsWord: ['Close to actual', 'Cooler than actual', 'Warmer than actual'],
  wind: 'Wind', windSub: (d, g) => `From the ${DIR_EN[d]} · gusts ${g}`, qibla: 'Qibla',
  hum: 'Humidity', dew: t => `Dew point ${t}`, vis: 'Visibility', visWord: ['Clear', 'Light dust', 'Hazy', 'Poor'],
  pres: 'Pressure', presWord: { rising: 'Rising', falling: 'Falling', steady: 'Steady' }, sea: 'Sea', waves: h => `Waves ${h} m`,
  sources: 'Open-Meteo (ECMWF) · Copernicus (CAMS)', updated: t => `Updated ${t}`, kmh: 'km/h', km: 'km', hPa: 'hPa',
  date: 'Wed <span>9 Dec 2026</span>', hijri: '29 Jumada al-Akhirah 1448 AH', hijriShort: '29 Jumada al-Akhirah', inX: d => `in ${d}`, nav: ['Today', 'Qibla', 'Adhan', 'Settings'],
  tap: t => `Tap ${t} at the top to open the weather`, lang: 'العربية', homeLink: 'Home screen',
};

// written Arabic strings carry Arabic-Indic digits; with Western digits chosen they are turned back
if (AR && !IND) for (const k of Object.keys(S)) if (typeof S[k] === 'string') S[k] = S[k].replace(/[٠-٩]/g, c => '٠١٢٣٤٥٦٧٨٩'.indexOf(c));

// ---- the forecast ----
const DATA = window.DATA, F = DATA.forecast, A = DATA.air, M = DATA.marine, SUN = DATA.sun, Y = DATA.yesterday;
const H = F.hourly, D = F.daily, AH = A.hourly;
const at = (arr, h) => { h = Math.max(0, Math.min(arr.length - 1.001, h)); const i = Math.floor(h), f = h - i; return arr[i] + (arr[i + 1] - arr[i]) * f; };
function kind(h) {
  const i = Math.max(0, Math.round(h)), low = H.cloud_cover_low[i], mid = H.cloud_cover_mid[i], high = H.cloud_cover_high[i];
  const dust = AH.dust[Math.min(i, AH.dust.length - 1)], day = isDay(h);
  if (H.precipitation[i] >= 0.2) return 'rain';
  const cover = Math.max(low, mid * 0.9, high * 0.4);
  if (cover >= 85) return 'cloudy';
  if (cover >= 55) return 'mostly';
  if (dust >= 60 && cover < 30) return day ? 'haze_day' : 'haze_night';
  if (cover >= 20) return day ? 'partly_day' : 'partly_night';
  return day ? 'clear_day' : 'clear_night';
}
const RANK = ['clear', 'haze', 'partly', 'mostly', 'cloudy', 'rain'], base = k => k.replace(/_(day|night)$/, '');
function ruling(h0, h1, night) {
  const ks = []; for (let h = Math.ceil(h0); h <= Math.floor(h1); h++) ks.push(base(kind(h)));
  if (!ks.length) ks.push(base(kind(h0)));
  const b = ks.includes('rain') ? 'rain' : RANK[Math.round(ks.reduce((s, q) => s + RANK.indexOf(q), 0) / ks.length)];
  return ['clear', 'haze', 'partly'].includes(b) ? `${b}_${night ? 'night' : 'day'}` : b;
}
const codeKind = (c, night) => c <= 1 ? (night ? 'clear_night' : 'clear_day') : c === 2 ? (night ? 'partly_night' : 'partly_day') : c === 3 ? 'cloudy' : c < 50 ? (night ? 'haze_night' : 'haze_day') : 'rain';
const prayerBefore = h => { let k = null; for (const [n, t] of PRAYERS) if (t <= ((h % 24) + 24) % 24) k = n; return k; };
const afterP = h => { const k = prayerBefore(h); return k ? S.afterP(S[k]) : S.beforeP(S.fajr); };

// One fixed heat scale, built in OKLCH: the same temperature is the same colour everywhere.
const HEAT = [[5, 0.56, 0.14, 262], [10, 0.62, 0.14, 255], [15, 0.72, 0.12, 238], [20, 0.82, 0.05, 222], [22.5, 0.845, 0.015, 150],
  [25, 0.86, 0.10, 92], [30, 0.81, 0.15, 72], [35, 0.75, 0.17, 52], [40, 0.69, 0.19, 36], [45, 0.63, 0.20, 20], [48, 0.60, 0.20, 352]];
function heat(t) {
  t = Math.min(48, Math.max(5, t)); let i = 0; while (i < HEAT.length - 2 && t > HEAT[i + 1][0]) i++;
  const [t0, L0, C0, h0] = HEAT[i], [t1, L1, C1, h1] = HEAT[i + 1], f = (t - t0) / (t1 - t0);
  let dh = h1 - h0; if (dh > 180) dh -= 360; if (dh < -180) dh += 360;
  const L = L0 + (L1 - L0) * f, C = C0 + (C1 - C0) * f, hh = (h0 + dh * f) * Math.PI / 180, a = C * Math.cos(hh), b = C * Math.sin(hh);
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3, m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3, s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3;
  const lin = [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s];
  return `rgb(${lin.map(x => Math.round(255 * enc(x))).join(',')})`;
}
function enc(x) { x = Math.min(1, Math.max(0, x)); return x <= 0.0031308 ? 12.92 * x : 1.055 * x ** (1 / 2.4) - 0.055; }
const lin = c => { c /= 255; return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; };

const tempNow = at(H.temperature_2m, NOW), kNow = kind(NOW);
const night = NOW >= PRAYERS[3][1] || NOW < PRAYERS[0][1];

// ---- the sky: 53 renders of Minhad's own sky, every 20 minutes from 4:30 to 21:50, crossfaded as the day is dragged ----
const FR0 = 4.5, FSTEP = 1 / 3, NF = 53, DL0 = 4.6, DL1 = 21.6;
const frameUrl = k => `sky/day/day_${String(k).padStart(2, '0')}.jpg`;
const pageCol = new Array(NF).fill(null);
const imgs = [];
for (let k = 0; k < NF; k++) {
  const im = new Image(); im.src = frameUrl(k); imgs.push(im);
  im.decode().then(() => { pageCol[k] = colourOf(im); if (Math.abs(k - frameK(cur)) < 1.5) paint(cur, true); }).catch(() => {});
}
// The page under the band takes the sky's own colour, brought down to a depth white text reads well on (Samsung's
// page is the scene's colour too: deep navy at night, blue by day, warm at sunset).
function colourOf(im) {
  const c = document.createElement('canvas'); c.width = 24; c.height = 26; const g = c.getContext('2d', { willReadFrequently: true });
  g.drawImage(im, 0, 0, 24, 26); const px = g.getImageData(0, 0, 24, 16).data;
  // weighted by colourfulness: the blue between the clouds (or the sunset's orange), not the grey of the clouds
  let r = 0, gg = 0, b = 0, n = 0; for (let i = 0; i < px.length; i += 4) { const w = 0.02 + ((Math.max(px[i], px[i + 1], px[i + 2]) - Math.min(px[i], px[i + 1], px[i + 2])) / 255) ** 2; r += w * lin(px[i]); gg += w * lin(px[i + 1]); b += w * lin(px[i + 2]); n += w; }
  let e = [r / n, gg / n, b / n]; const L = 0.2126 * e[0] + 0.7152 * e[1] + 0.0722 * e[2];
  const Lt = Math.min(0.07, Math.max(0.014, L * 0.28)); e = e.map(x => x * Lt / Math.max(L, 1e-4));
  const gL = 0.2126 * e[0] + 0.7152 * e[1] + 0.0722 * e[2]; e = e.map(x => Math.max(0, gL + (x - gL) * 1.6));
  e = e.map((x, j) => x * 0.74 + [0.0056, 0.0103, 0.0252][j] * 0.26);   // a quarter of Minhad's navy, so a sunset page is plum-warm, not brown
  return e.map(x => 255 * enc(x));
}
const HOME_NAVY = [17, 26, 44];
const frameK = t => Math.min(NF - 1, Math.max(0, (t - FR0) / FSTEP));
const phone = document.getElementById('phone'); if (Q.has('w')) phone.style.cssText = `width:${Q.get('w')}px;max-width:none;margin:0;position:absolute;left:0;top:0`;
document.getElementById('clock').textContent = clock(NOW, false);
if (!Q.has('w')) document.body.classList.add('live');
const f0 = document.getElementById('f0'), f1 = document.getElementById('f1');
let cur = FIXED_AT !== null ? FIXED_AT : NOW, shownK = [-1, -1], P = 0;
function paint(t, force) {
  const k = frameK(t), k0 = Math.min(NF - 2, Math.floor(k)), fr = k - k0;
  if (force || shownK[0] !== k0) { f0.style.backgroundImage = `url(${frameUrl(k0)})`; f1.style.backgroundImage = `url(${frameUrl(k0 + 1)})`; shownK = [k0, k0 + 1]; }
  f1.style.opacity = fr.toFixed(3);
  const a = pageCol[k0], b = pageCol[k0 + 1];
  const wx = a && b ? a.map((x, j) => x + (b[j] - x) * fr) : a || b || HOME_NAVY;
  const e = P <= 0 ? 0 : Math.min(1, P / 0.6);
  const col = HOME_NAVY.map((x, j) => Math.round(x + (wx[j] - x) * e));
  phone.style.setProperty('--page', `rgb(${col.join(',')})`);
  document.querySelector('meta[name=theme-color]').content = `rgb(${col.join(',')})`;
}

// ---- small drawings ----
function ic(path, sz = 15, sw = 1.6) { return `<svg width="${sz}" height="${sz}" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${path}</svg>`; }
const ic_ = (path, sz = 15, sw = 1.6) => `<svg width="${sz}" height="${sz}" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${path}</svg>`;
const KAABA = 'M4,7.2 L12,4 L20,7.2 L12,10.4 Z M3.4,8.3 L11.4,11.5 L11.4,21 L3.4,17.8 Z M12.6,11.5 L20.6,8.3 L20.6,17.8 L12.6,21 Z M3.4,10.6 L11.4,13.8 L11.4,15 L3.4,11.8 Z M12.6,13.8 L20.6,10.6 L20.6,11.8 L12.6,15 Z';
const kaaba = (sz = 16, fill = '#fff') => `<svg width="${sz}" height="${sz}" viewBox="0 0 24 24"><path d="${KAABA}" fill="${fill}" fill-rule="evenodd"/></svg>`;
const pin = `<svg width="15" height="18" viewBox="0 0 15 18"><path d="M7.5 1A6 6 0 0 0 1.5 7c0 4.3 6 10 6 10s6-5.7 6-10a6 6 0 0 0-6-6z" fill="none" stroke="#fff" stroke-width="1.8"/><circle cx="7.5" cy="7" r="2.2" fill="#fff"/></svg>`;
const drop = `<svg width="9" height="11" viewBox="0 0 10 12"><path d="M5 1s3.6 4 3.6 6.4a3.6 3.6 0 0 1-7.2 0C1.4 5 5 1 5 1z" fill="#8CC8FF"/></svg>`;
const chev = (dir = 'down') => `<svg width="14" height="14" viewBox="0 0 14 14" style="${dir === 'end' ? `transform:scaleX(${AR ? -1 : 1})` : ''}"><path d="${dir === 'down' ? 'M3 5l4 4 4-4' : 'M5 3l4 4-4 4'}" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
const ICONS = {
  clock: ic('<circle cx="8" cy="8" r="6.3"/><path d="M8 4.6V8l2.3 1.5"/>'),
  leaf: ic('<path d="M2.5 8.5c3-1 7-1 11 0M2.5 5c3-1 7-1 11 0M2.5 12c3-1 7-1 11 0"/>'),
  sun: ic('<circle cx="8" cy="8" r="2.8"/><path d="M8 1.5v1.6M8 12.9v1.6M1.5 8h1.6M12.9 8h1.6M3.4 3.4l1.1 1.1M11.5 11.5l1.1 1.1M3.4 12.6l1.1-1.1M11.5 4.5l1.1-1.1"/>'),
  thermo: ic('<path d="M6.5 9.6V3a1.5 1.5 0 0 1 3 0v6.6a3 3 0 1 1-3 0z"/>'),
  wind: ic('<path d="M2 6h8a2 2 0 1 0-2-2M2 10h10a2 2 0 1 1-2 2"/>'),
  drop: ic('<path d="M8 2s4.5 4.8 4.5 8a4.5 4.5 0 0 1-9 0C3.5 6.8 8 2 8 2z"/>'),
  eye: ic('<path d="M1.5 8s2.4-4.5 6.5-4.5S14.5 8 14.5 8 12.1 12.5 8 12.5 1.5 8 1.5 8z"/><circle cx="8" cy="8" r="2"/>'),
  gauge: ic('<path d="M2.5 11.5a5.5 5.5 0 1 1 11 0"/><path d="M8 11.5l2.5-3.5"/>'),
  wave: ic('<path d="M1.5 6c1.6-1.4 3.2-1.4 4.4 0s2.8 1.4 4.3 0 3.1-1.4 4.3 0M1.5 10.5c1.6-1.4 3.2-1.4 4.4 0s2.8 1.4 4.3 0 3.1-1.4 4.3 0"/>'),
  sunset: ic('<path d="M1.5 12.5h13M4.5 12.5a3.5 3.5 0 0 1 7 0M8 2.5v3.5M6 4.5l2 2 2-2"/>'),
  dust: ic('<path d="M2 5.5h7.5M4 8.5h9.5M2 11.5h6.5"/><circle cx="12.5" cy="5.5" r="0.9" fill="currentColor"/><circle cx="11" cy="11.5" r="0.9" fill="currentColor"/>', 20),
  hand: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M9 11V5a1.5 1.5 0 0 1 3 0v5M12 10V8.5a1.5 1.5 0 0 1 3 0V11M15 10.5a1.5 1.5 0 0 1 3 0V15a6 6 0 0 1-6 6h-1a6 6 0 0 1-5-2.7L3.6 14.6a1.5 1.5 0 0 1 2.4-1.8L8 15V11"/><path d="M4 4.5h-2M2 4.5l1.4-1.4M2 4.5l1.4 1.4M19 4.5h2M21 4.5l-1.4-1.4M21 4.5l-1.4 1.4"/></svg>`,
};

// ---- the hero, in the band ----
const hero = document.getElementById('hero');
hero.innerHTML = `<div class="place hx">${pin}<span>${S.place}</span></div>
  <div class="temp" id="hTemp">${r0(tempNow)}°</div>
  <div class="cond hx" id="hCond">${S.cond[kNow]}</div>
  <div class="hl hx" id="hLine"></div>`;
const hTemp = document.getElementById('hTemp'), hCond = document.getElementById('hCond'), hLine = document.getElementById('hLine');
const hlNow = `↑${T(D.temperature_2m_max[0])} ↓${T(D.temperature_2m_min[0])}<span class="sep">·</span>${S.feels(T(at(H.apparent_temperature, NOW)))}`;
function heroAt(t, scrubbing) {
  hTemp.textContent = `${r0(at(H.temperature_2m, t))}°`;
  hCond.textContent = S.cond[kind(t)];
  hLine.innerHTML = scrubbing ? `<span class="when">${S.today} ${clock(t)} · ${S.forecast}</span>` : hlNow;
}

// ---- the day line: the five prayers on the dunes; the sky is dragged along it ----
const dl = document.getElementById('dayline');
const posOf = t => { const f = (Math.min(DL1, Math.max(DL0, t)) - DL0) / (DL1 - DL0) * 100; return AR ? 100 - f : f; };
dl.innerHTML = `<div class="track"></div>` + PRAYERS.map(([k, t]) => `<div class="pd" style="left:${posOf(t)}%"></div><div class="pl ${{ fajr: AR ? 'e' : 's', maghrib: 'up', isha: AR ? 'e' : 's' }[k] || ''}" data-k="${k}" style="left:${posOf(t)}%">${S[k]}</div>`).join('') + `<div id="thumb"></div>`;
const thumb = document.getElementById('thumb'), pls = [...dl.querySelectorAll('.pl')];
function lineAt(t) {
  thumb.style.left = posOf(t) + '%';
  pls.forEach((el, i) => el.classList.toggle('hit', Math.abs(PRAYERS[i][1] - t) < 0.2));
}
const hint = document.getElementById('hint');
hint.innerHTML = `${ICONS.hand}${S.drag}`;
if (Q.get('hint') !== '1') hint.style.opacity = 0;

// ---- the cards ----
let html = '';
// 1. the day in a line or two, then the hours (Samsung's first card)
{
  let s;
  let ds = null; for (let h = Math.ceil(NOW); h <= Math.ceil(NOW) + 14; h++) if (AH.dust[h] >= 60) { ds = h; break; }
  if (!night) {
    let pk = -99, ph = 12; for (let h = 0; h < 24; h++) if (H.temperature_2m[h] > pk) { pk = H.temperature_2m[h]; ph = h; }
    const near = PRAYERS.reduce((b, p) => Math.abs(p[1] - ph) < Math.abs(b[1] - ph) ? p : b);
    s = S.sumDay(S.cond[ruling(NOW, SUNSET, false)], T(pk), S[near[0]]) + (ds !== null && ds > NOW ? S.sumDust(afterP(ds)) : '');
  } else {
    const end = NOW < PRAYERS[0][1] ? PRAYERS[0][1] : PRAYERS[0][1] + 24;
    s = S.sumNight(S.cond[ruling(NOW, end, true)], T(at(H.temperature_2m, end)));
  }
  const items = [{ h: NOW, type: 'now' }];
  const start = Math.floor(NOW);
  for (let h = start + 1; h <= start + 24; h++) items.push({ h, type: 'hour' });
  for (const day of [0, 24]) for (const [k, t] of PRAYERS) if (t + day > NOW + 0.05 && t + day < start + 24) items.push({ h: t + day, type: 'pr', k });
  for (const h of [SUNRISE, SUNRISE2]) if (h > NOW && h < start + 24) items.push({ h, type: 'sun', k: 'sunrise' });
  items.sort((a, b) => a.h - b.h);
  const temps = items.map(it => at(H.temperature_2m, it.h)), tmin = Math.min(...temps), tmax = Math.max(...temps);
  const rainy = items.some(it => H.precipitation_probability[Math.round(it.h)] >= 20);
  const GY = v => 50 - (v - tmin) / Math.max(1, tmax - tmin) * 24, CW = 56;
  const cols = items.map((it, i) => {
    const v = temps[i], y = GY(v);
    const li = AR ? i + 1 : i - 1, ri = AR ? i - 1 : i + 1;   // the neighbours as seen: in Arabic the hours run right to left
    const yl = li >= 0 && li < items.length ? (y + GY(temps[li])) / 2 : y, yr = ri >= 0 && ri < items.length ? (y + GY(temps[ri])) / 2 : y;
    const vl = li >= 0 && li < items.length ? (v + temps[li]) / 2 : v, vr = ri >= 0 && ri < items.length ? (v + temps[ri]) / 2 : v;
    const isNow = it.type === 'now';
    const sk = it.type === 'sun' ? 'sunrise' : it.type === 'pr' && it.k === 'maghrib' && Math.abs(it.h - SUNSET) < 0.3 ? 'sunset' : kind(it.h);
    const t1 = isNow ? S.now : it.type === 'pr' ? S[it.k] : it.type === 'sun' ? S.sunrise : hourWord(it.h);
    const t0 = it.type === 'pr' || it.type === 'sun' ? clock(it.h, false) : '';
    const rp = H.precipitation_probability[Math.round(it.h)];
    const g = `<svg class="graph" width="${CW}" height="62" viewBox="0 0 ${CW} 62" style="display:block">
      <defs><linearGradient id="g${i}" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="${CW}" y2="0"><stop offset="0" stop-color="${heat(vl)}"/><stop offset="1" stop-color="${heat(vr)}"/></linearGradient></defs>
      <path d="M0 ${yl.toFixed(1)} L${CW / 2} ${y.toFixed(1)} L${CW} ${yr.toFixed(1)}" fill="none" stroke="url(#g${i})" stroke-width="2.6" stroke-linecap="${li < 0 || li >= items.length || ri < 0 || ri >= items.length ? 'round' : 'butt'}"/>
      <circle cx="${CW / 2}" cy="${y.toFixed(1)}" r="${isNow ? 5 : 3.4}" fill="${isNow ? '#F1E1B8' : '#fff'}" ${isNow ? 'stroke="#fff" stroke-width="1.5"' : ''}/>
      <text x="${CW / 2}" y="${(y - 10).toFixed(1)}" text-anchor="middle" font-size="14" font-weight="${isNow ? 600 : 500}" fill="#fff" font-family="Plex, 'IBM Plex Sans Arabic'">${T(v)}</text></svg>`;
    return `<div class="hc ${it.type}" data-h="${it.h}"><div class="t1">${t1}</div><div class="t0">${t0}</div><div class="sg">${sign(sk, 28)}</div>${rainy ? `<div class="rp">${rp >= 20 ? pct(rp) : ''}</div>` : ''}${g}</div>`;
  }).join('');
  html += `<div class="card wxc"><div class="sum">${s}</div><div class="rule"></div><div class="strip" id="strip">${cols}</div>
    <div class="more">${S.hrs48}${chev('end')}</div></div>`;
}
// 2. insights: one line each (dust when it comes; the sunset beside Maghrib; tomorrow)
{
  const slides = [];
  let ds = null, de = null;
  for (let h = Math.max(0, Math.floor(NOW)); h <= Math.floor(NOW) + 14; h++) { if (AH.dust[h] >= 60) { if (ds === null) ds = h; de = h + 1; } else if (ds !== null) break; }
  if (ds !== null) slides.push([ICONS.dust, S.insDust, ds <= NOW ? S.insDustNow(hourWord(de)) : S.insDustV(hourWord(ds), hourWord(de)), '#E2C49A']);
  if (NOW < SUNSET) slides.push([ICONS.sunset.replace('width="15" height="15"', 'width="20" height="20"'), S.insSun, S.insSunV(clock(SUNSET), Math.round((PRAYERS[3][1] - SUNSET) * 60)), '#FFC978']);
  const dT = Math.round(D.temperature_2m_max[1] - D.temperature_2m_max[0]);
  let wmax = 0; for (let h = 30; h <= 42; h++) wmax = Math.max(wmax, H.wind_speed_10m[h]);
  slides.push([ICONS.thermo.replace('width="15" height="15"', 'width="20" height="20"'), S.insTom, S.insTomV(Math.abs(dT) < 2 ? 0 : dT, wmax >= 28), '#9FD0FF']);
  html += `<div class="card ins"><div class="slides" id="slides">${slides.map(([i, k, v, c]) => `<div class="slide"><div class="ic" style="color:${c}">${i}</div><div><div class="k">${k}</div><div class="v">${v}</div></div></div>`).join('')}</div>
    <div class="dots" id="dots">${slides.map((_, i) => `<b class="${i ? '' : 'on'}"></b>`).join('')}</div></div>`;
}
// 3. the days: yesterday and today first, then six more; the rest of the fifteen opens below
{
  const rows = [{ name: S.yesterday, lo: Y.daily.temperature_2m_min[0], hi: Y.daily.temperature_2m_max[0], kd: codeKind(Y.daily.weather_code[0], false), kn: codeKind(Y.daily.weather_code[0], true), pp: Y.daily.precipitation_probability_max[0], y: true }];
  for (let i = 0; i < 15; i++) {
    const wd = new Date(D.time[i] + 'T12:00:00Z').getUTCDay();
    rows.push({ name: i === 0 ? S.today : S.dayNames[wd], lo: D.temperature_2m_min[i], hi: D.temperature_2m_max[i], kd: ruling(i * 24 + 9, i * 24 + 15, false), kn: ruling(i * 24 + 20, i * 24 + 28, true), pp: D.precipitation_probability_max[i], today: i === 0 });
  }
  const gmin = Math.floor(Math.min(...rows.map(r => r.lo))) - 1, gmax = Math.ceil(Math.max(...rows.map(r => r.hi))) + 1;
  const pos = t => (t - gmin) / (gmax - gmin) * 100, side = AR ? 'right' : 'left';
  const row = r => `<div class="day ${r.y ? 'y' : ''}"><div class="dn">${r.name}</div><div class="rp">${r.pp >= 20 ? drop + pct(r.pp) : ''}</div>
    <div class="sg2">${sign(r.kd, 26)}${sign(r.kn, 26)}</div><div class="lo">${T(r.lo)}</div>
    <div class="bar"><i style="${side}:${pos(r.lo)}%;width:${pos(r.hi) - pos(r.lo)}%;background:linear-gradient(to ${AR ? 'left' : 'right'}, ${heat(r.lo)}, ${heat(r.hi)})"></i>${r.today ? `<b style="${side}:${pos(tempNow)}%"></b>` : ''}</div>
    <div class="hi">${T(r.hi)}</div></div>`;
  html += `<div class="card days">${rows.slice(0, 8).map(row).join('')}<div id="extra" style="height:${Q.get('days') === '15' ? 'auto' : '0px'}">${rows.slice(8).map(row).join('')}</div>
    <div class="expand ${Q.get('days') === '15' ? 'open' : ''}" id="expand"><span>${Q.get('days') === '15' ? S.fewer : S.d15}</span>${chev()}</div></div>`;
}
// 4. the Sun and the Moon
{
  const before = NOW < SUNSET && NOW > SUNRISE;
  const big = before ? SUNSET : NOW < SUNRISE ? SUNRISE : SUNRISE2, other = before ? SUNRISE : SUNSET;
  const f = Math.min(1, Math.max(0, (NOW - SUNRISE) / (SUNSET - SUNRISE)));
  const bz = t => [(1 - t) * (1 - t) * 10 + 2 * (1 - t) * t * 75 + t * t * 140, (1 - t) * (1 - t) * 56 + 2 * (1 - t) * t * -16 + t * t * 56];
  const [sx, sy] = bz(f);
  const arc = `<svg width="150" height="66" viewBox="0 0 150 66" style="flex:none"><line x1="2" y1="56" x2="148" y2="56" stroke="rgba(255,255,255,0.3)"/>
    <path d="M10 56 Q75 -16 140 56" fill="none" stroke="rgba(255,255,255,0.3)" stroke-width="1.5" stroke-dasharray="1.5 4" stroke-linecap="round"/>
    <path d="M10 56 Q75 -16 140 56" fill="none" stroke="#FFD27A" stroke-width="2.2" stroke-dasharray="${f * 170} 400" stroke-linecap="round"/>
    ${night ? '' : `<circle cx="${sx}" cy="${sy}" r="10" fill="rgba(255,210,122,0.25)"/><circle cx="${sx}" cy="${sy}" r="5.2" fill="#FFE39A"/>`}</svg>`;
  const [bn, bt] = before || NOW >= SUNSET ? [before ? S.sunset : S.sunrise, big] : [S.sunrise, big];
  html += `<div class="card"><div class="label">${ICONS.sunset}${bn}</div><div class="sunrow"><div><div class="big">${clock(bt, false)}<small>${AMPM(bt)}</small></div>
    <div class="sub">${before ? S.sunrise : S.sunset} ${clock(other)}</div></div><div style="${AR ? 'transform:scaleX(-1)' : ''}">${arc}</div></div>
    </div>`;
}
// 4b. the Moon: Minhad computes it itself, offline (here: moon.js; in the app: core/prayer's astronomy)
{
  const LAT = 25.2048, LON = 55.2708, TZ = 4, day0 = Date.UTC(2026, 11, 9) - TZ * 3600000, nowMs = day0 + NOW * 3600000;
  const s = MOON.sky(nowMs, LAT, LON), m = s.m, rs = MOON.riseSet(day0, LAT, LON);
  const e = m.elong, ph = e < 7 || e >= 353 ? 0 : e < 83 ? 1 : e < 97 ? 2 : e < 173 ? 3 : e < 187 ? 4 : e < 263 ? 5 : e < 277 ? 6 : 7;
  const loc = ms => (ms - day0) / 3600000, dmy = ms => { const d = new Date(ms + TZ * 3600000); return AR ? `${digits(d.getUTCDate())} ${S.months[d.getUTCMonth()]}` : `${d.getUTCDate()} ${S.months[d.getUTCMonth()]}`; };
  // the Moon as it looks: the lit side towards the Sun (on the right while it waxes, seen from the north), the terminator an ellipse
  const disc = (illum, waxing, r) => {
    const w = r * Math.abs(2 * illum - 1), lit = waxing ? 1 : 0, gib = illum > 0.5 ? 1 : 0;
    const d = illum < 0.005 ? '' : illum > 0.995 ? `M${r} 0 A${r} ${r} 0 1 1 ${r} ${2 * r} A${r} ${r} 0 1 1 ${r} 0Z`
      : `M${r} 0 A${r} ${r} 0 0 ${lit} ${r} ${2 * r} A${w} ${r} 0 0 ${lit ^ gib ^ 1 ? 1 : 0} ${r} 0Z`;
    return `<svg width="${2 * r + 4}" height="${2 * r + 4}" viewBox="-2 -2 ${2 * r + 4} ${2 * r + 4}" style="flex:none">
      <defs><radialGradient id="mg${r}" cx="0.42" cy="0.4" r="0.7"><stop offset="0" stop-color="#FFF8E4"/><stop offset="1" stop-color="#D9CFB6"/></radialGradient></defs>
      <circle cx="${r}" cy="${r}" r="${r}" fill="#1b2130"/><circle cx="${r}" cy="${r}" r="${r}" fill="none" stroke="rgba(255,255,255,0.22)" stroke-width="1"/>
      ${d ? `<path d="${d}" fill="url(#mg${r})"/>` : ''}</svg>`;
  };
  const age = (nowMs - MOON.lastNew(nowMs)) / 86400000;
  const next = MOON.phases(nowMs, 4);
  const where = s.alt > 0 ? S.up(S.dirs[Math.round(s.az / 45) % 8], r0(s.alt)) : S.below;
  const tm = h => h === null ? '—' : clock(loc(h));
  html += `<div class="card"><div class="label">${ic('<path d="M12.5 10.2A5.5 5.5 0 0 1 5.8 3.5a5.5 5.5 0 1 0 6.7 6.7z"/>')}${S.moon}</div>
    <div class="mtop">${disc(m.illum, e < 180, 30)}<div><div class="big">${S.moonPh[ph]}</div><div class="sub">${S.lit(pct(Math.round(m.illum * 100)))} · ${S.hijriShort}</div></div></div>
    <div class="mcells"><div><div class="k">${S.moonrise}</div><div class="v">${tm(rs.rise)}</div></div><div><div class="k">${S.moonset}</div><div class="v">${tm(rs.set)}</div></div>
      <div><div class="k">${S.moonNow}</div><div class="v">${where}</div></div><div><div class="k">${S.dist}</div><div class="v">${digits(Math.round(m.dist / 100) * 100 === 0 ? 0 : (Math.round(m.dist / 100) * 100).toLocaleString('en-US'))} ${S.km}</div></div></div>
    <div class="mstrip">${next.map(p => `<div>${disc([0, 0.5, 1, 0.5][p.q / 90], p.q < 180, 13)}<b>${dmy(p.t)}</b><span>${S.qName[p.q / 90]}</span></div>`).join('')}</div></div>`;
}
// 5. details: a value, its word, a small drawing; no sentences
{
  const i0 = Math.round(NOW), aqi = AH.us_aqi[i0], band = aqi <= 50 ? 0 : aqi <= 100 ? 1 : aqi <= 150 ? 2 : aqi <= 200 ? 3 : aqi <= 300 ? 4 : 5;
  const AQC = ['#5BC97A', '#E6D35A', '#F09A44', '#E8604C', '#A767D6', '#8E3A52'];
  let dustRise = null; if (AH.dust[i0] < 60) for (let h = i0 + 1; h <= i0 + 12; h++) if (AH.dust[h] >= 60) { dustRise = h; break; }
  const side = AR ? 'right' : 'left', grad = cs => `linear-gradient(to ${AR ? 'left' : 'right'}, ${cs})`;
  const uv = at(H.uv_index, NOW), uvB = Math.round(uv) < 3 ? 0 : Math.round(uv) < 6 ? 1 : Math.round(uv) < 8 ? 2 : Math.round(uv) < 11 ? 3 : 4;
  const feels = at(H.apparent_temperature, NOW), fd = feels - tempNow;
  const ws = at(H.wind_speed_10m, NOW), wg = at(H.wind_gusts_10m, NOW), wd = H.wind_direction_10m[i0];
  const rh = at(H.relative_humidity_2m, NOW), dp = at(H.dew_point_2m, NOW), vis = H.visibility[i0] / 1000, dust = AH.dust[i0];
  const p = at(H.pressure_msl, NOW), pd = p - at(H.pressure_msl, Math.max(0, NOW - 3)), trend = pd > 0.5 ? 'rising' : pd < -0.5 ? 'falling' : 'steady';
  const tile = (icon, label, body, wide) => `<div class="card ${wide ? 'wide' : ''}"><div class="label">${icon}${label}</div>${body}</div>`;
  let g = '';
  g += tile(ICONS.leaf, S.air, `<div class="big">${digits(aqi)}<small style="color:${AQC[band]}">${S.aqiWord[band]}</small></div>
    <div class="meter" style="background:${grad('#5BC97A 0 16%, #E6D35A 17% 33%, #F09A44 34% 50%, #E8604C 51% 67%, #A767D6 68% 84%, #8E3A52 85%')}"><b style="${side}:${Math.min(98, aqi / 300 * 100)}%"></b></div>
    ${dustRise !== null ? `<div class="sub" style="margin-top:10px">${S.dustRise(afterP(dustRise))}</div>` : ''}`, true);
  g += tile(ICONS.sun, S.uv, `<div class="big">${r0(uv)}<small>${S.uvWord[uvB]}</small></div><div class="foot"><div class="meter" style="background:${grad('#6FD07F, #E8E15A 25%, #F3A23D 50%, #EE5A4A 72%, #B067D8')}"><b style="${side}:${Math.min(98, uv / 11 * 100)}%"></b></div></div>`);
  g += tile(ICONS.thermo, S.feelsT, `<div class="big">${T(feels)}</div><div class="sub foot">${S.feelsWord[Math.abs(fd) < 1.5 ? 0 : fd < 0 ? 1 : 2]}</div>`);
  // the wind's compass, with the Kaaba standing on its rim at the Qibla's bearing
  const R = 44, cx = 52, cy = 52, PT = (r, deg) => [cx + r * Math.cos((deg - 90) * Math.PI / 180), cy + r * Math.sin((deg - 90) * Math.PI / 180)];
  let cs = `<svg width="104" height="104" viewBox="0 0 104 104" style="flex:none"><circle cx="${cx}" cy="${cy}" r="${R + 6}" fill="rgba(255,255,255,0.05)"/>`;
  for (let a = 0; a < 360; a += 6) { const [x1, y1] = PT(R, a), [x2, y2] = PT(a % 90 === 0 ? R - 7 : R - 3.5, a); cs += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="rgba(255,255,255,${a % 90 === 0 ? 0.85 : 0.25})" stroke-width="${a % 90 === 0 ? 1.7 : 1}"/>`; }
  (AR ? ['ش', 'ق', 'ج', 'غ'] : ['N', 'E', 'S', 'W']).forEach((l, j) => { const [x, y] = PT(R - 16, j * 90); cs += `<text x="${x}" y="${y + 4}" text-anchor="middle" font-size="11" font-weight="600" fill="rgba(255,255,255,0.6)" font-family="Plex, 'IBM Plex Sans Arabic'">${l}</text>`; });
  const to = wd + 180, [tx, ty] = PT(R - 8, wd), [hx, hy] = PT(R - 4, to), [bx, by] = PT(R - 14, to), n = [Math.cos(to * Math.PI / 180), Math.sin(to * Math.PI / 180)];
  cs += `<line x1="${tx}" y1="${ty}" x2="${bx}" y2="${by}" stroke="#fff" stroke-width="2.4" stroke-linecap="round"/><circle cx="${tx}" cy="${ty}" r="3" fill="none" stroke="#fff" stroke-width="2"/>`;
  cs += `<path d="M ${hx} ${hy} L ${bx + 5 * n[0]} ${by + 5 * n[1]} L ${bx - 5 * n[0]} ${by - 5 * n[1]} Z" fill="#fff"/>`;
  const [qx, qy] = PT(R + 1, QIBLA);
  cs += `<circle cx="${qx}" cy="${qy}" r="9.5" fill="#1d2433" stroke="rgba(255,255,255,0.5)" stroke-width="1"/><g transform="translate(${qx - 6.5},${qy - 6.8}) scale(0.54)"><path d="${KAABA}" fill="#fff" fill-rule="evenodd"/></g></svg>`;
  g += tile(ICONS.wind, S.wind, `<div class="windrow">${cs}<div><div class="big" style="margin-top:0">${r0(ws)}<small>${S.kmh}</small></div>
    <div class="sub">${S.windSub(Math.round((((wd % 360) + 360) % 360) / 45) % 8, r0(wg))}</div><div class="qib">${kaaba(15)}${S.qibla}</div></div></div>`, true);
  g += tile(ICONS.drop, S.hum, `<div class="big">${pct(Math.round(rh))}</div><div class="sub foot">${S.dew(T(dp))}</div>`);
  g += tile(ICONS.eye, S.vis, `<div class="big">${r0(vis)}<small>${S.km}</small></div><div class="sub foot">${S.visWord[vis >= 20 ? (dust >= 25 ? 1 : 0) : vis >= 10 ? 2 : 3]}</div>`);
  g += tile(ICONS.gauge, S.pres, `<div class="big">${r0(p)}<small>${S.hPa}</small></div><div class="sub foot">${trend === 'rising' ? '↑' : trend === 'falling' ? '↓' : '→'} ${S.presWord[trend]}</div>`);
  g += tile(ICONS.wave, S.sea, `<div class="big">${T(M.current.sea_surface_temperature)}</div><div class="foot"><svg width="100%" height="22" viewBox="0 0 150 22" preserveAspectRatio="none" style="display:block;margin:8px 0 4px"><path d="M0 11 q 9 -8 18.75 0 t 18.75 0 t 18.75 0 t 18.75 0 t 18.75 0 t 18.75 0 t 18.75 0 t 18.75 0" fill="none" stroke="rgba(160,210,255,0.8)" stroke-width="2"/></svg><div class="sub" style="margin-top:0">${S.waves(M.current.wave_height.toFixed(1))}</div></div>`);
  html += `<div class="grid">${g}</div><div class="sources">${S.sources}<br>${S.updated(clock(NOW - 2 / 60))}</div>`;
}
const cardsEl = document.getElementById('cards');
cardsEl.innerHTML = html;
const cardEls = [...cardsEl.querySelectorAll(':scope > .card, :scope > .grid, :scope > .sources')];

// ---- the home screen (a stand-in for the app's: the same band, the prayers under it) ----
{
  const f = Math.min(1, Math.max(0, (NOW - SUNRISE) / (SUNSET - SUNRISE)));
  const bz = t => [(1 - t) * (1 - t) * 93 + 2 * (1 - t) * t * 206 + t * t * 319, (1 - t) * (1 - t) * 304 + 2 * (1 - t) * t * 164 + t * t * 304];
  const [sx, sy] = bz(f);
  const flag = `<svg width="24" height="16" viewBox="0 0 24 16" style="border-radius:2px"><rect width="24" height="16" fill="#fff"/><rect width="24" height="5.33" fill="#00732F"/><rect y="10.67" width="24" height="5.33" fill="#000"/><rect width="7" height="16" fill="#FF0000"/></svg>`;
  const since = NOW - SUNRISE, hh = Math.floor(since), mm = Math.floor((since - hh) * 60);
  document.getElementById('homeHero').innerHTML = `
    <div class="hround" style="inset-inline-start:93px">${ic('<path d="M13 8a5 5 0 1 1-1.5-3.6M13 2.5v3h-3"/>', 20, 1.7)}</div>
    <div class="pill">${flag}<span>${S.place}</span>${chev()}</div>
    <div class="hround" style="inset-inline-end:25px"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.6" stroke-linejoin="round"><path d="M7 21v-4l-3-5V6a1.4 1.4 0 0 1 2.8 0v5M10 21v-5l1-3V4a1.4 1.4 0 0 1 2.8 0v7M17 21v-4l3-5V6a1.4 1.4 0 0 0-2.8 0v5"/></svg></div>
    <div class="hp">${S.shuruq}<span>· ${clock(SUNRISE)}</span></div>
    <div class="cd">+${hh}<span>:${String(mm).padStart(2, '0')}</span></div>
    <svg class="arc" width="100%" height="400" viewBox="0 0 412 400" preserveAspectRatio="xMidYMin meet">
      <path d="M93 304 Q206 164 319 304" fill="none" stroke="rgba(255,255,255,0.4)" stroke-width="2" stroke-dasharray="2 5" stroke-linecap="round"/>
      <path d="M93 304 Q206 164 319 304" fill="none" stroke="#FFF1C8" stroke-width="3" stroke-dasharray="${f * 280} 600" stroke-linecap="round"/>
      <circle cx="93" cy="304" r="5" fill="#fff"/><circle cx="206" cy="234" r="5" fill="#fff"/><circle cx="81" cy="329" r="8" fill="rgba(20,24,36,0.6)"/><circle cx="81" cy="329" r="4" fill="#fff"/>
      <circle cx="331" cy="329" r="8" fill="rgba(20,24,36,0.6)"/><circle cx="331" cy="329" r="4" fill="none" stroke="#fff" stroke-width="2"/>
      <circle cx="${sx}" cy="${sy}" r="16" fill="rgba(255,236,190,0.3)"/><circle cx="${sx}" cy="${sy}" r="8" fill="#FFF4D6"/></svg>`;
  const rows = [['fajr', 5 + 32 / 60, 'clear_night'], ['shuruq', SUNRISE, 'sunrise'], ['dhuhr', 12 + 13 / 60, 'clear_day'], ['asr', 15 + 12 / 60, 'clear_day'], ['maghrib', 17 + 32 / 60, 'sunset'], ['isha', 18 + 48 / 60, 'clear_night']];
  const curI = rows.reduce((b, r, i) => r[1] <= NOW ? i : b, -1), nxI = curI + 1;
  const tm = h => { const c = clock(h, false), ap = AMPM(h); return `${c}<small>${ap}</small>`; };
  const left = rows[nxI] ? rows[nxI][1] - NOW : 0;
  document.getElementById('homeBody').innerHTML = `<div class="hdate">${S.date}</div><div class="hhijri">${S.hijri}</div><div style="height:12px"></div>` +
    rows.map(([k, t, sg], i) => `<div class="prow ${i === curI ? 'cur' : ''} ${i === nxI ? 'nx' : ''} ${i < curI ? 'past' : ''}"><div class="pi">${sign(sg, 22)}</div>
      <div><div>${S[k]}</div>${i === curI ? `<div class="s2">${S.now}</div>` : i === nxI ? `<div class="s2">${S.inX(dur(Math.floor(left), Math.round((left % 1) * 60)))}</div>` : ''}</div><div class="pt">${tm(t)}</div></div>`).join('');
  const navI = [`<svg width="28" height="22" viewBox="0 0 28 22" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M3 19h22M7 19a7 7 0 0 1 14 0"/><circle cx="18" cy="6" r="3.5" fill="currentColor" stroke="none"/></svg>`,
    kaaba(26, 'currentColor'),
    `<svg width="26" height="24" viewBox="0 0 26 24" fill="currentColor"><path d="M13 3c3 1.8 5.5 3.6 5.5 7H7.5c0-3.4 2.5-5.2 5.5-7zM6 11h14v11h-4.5v-4a2.5 2.5 0 0 0-5 0v4H6zM2.5 8h2v14h-2zM21.5 8h2v14h-2z"/></svg>`,
    `<svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor"><path d="M10.3 2h3.4l.5 2.7 1.7.7 2.3-1.6 2.4 2.4-1.6 2.3.7 1.7 2.7.5v3.4l-2.7.5-.7 1.7 1.6 2.3-2.4 2.4-2.3-1.6-1.7.7-.5 2.7h-3.4l-.5-2.7-1.7-.7-2.3 1.6-2.4-2.4 1.6-2.3-.7-1.7L2 13.7v-3.4l2.7-.5.7-1.7-1.6-2.3 2.4-2.4 2.3 1.6 1.7-.7zM12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z"/></svg>`];
  document.getElementById('nav').innerHTML = S.nav.map((n, i) => `<div class="${i ? '' : 'on'}">${navI[i]}<span>${n}</span></div>`).join('');
}
const chip = document.getElementById('degChip'), tapHint = document.getElementById('tapHint');
chip.innerHTML = `<span id="chipT">${r0(tempNow)}°</span>`;
chip.style.insetInlineStart = '25px';
tapHint.textContent = S.tap(r0(tempNow) + '°');
document.getElementById('back').innerHTML = `<svg width="20" height="20" viewBox="0 0 20 20" style="transform:scaleX(${AR ? -1 : 1})"><path d="M12.5 4 6.5 10l6 6" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
document.getElementById('title').innerHTML = `${S.place} <span>${T(tempNow)}</span>`;

// ---- the opening: home -> weather. The band stays where it is (the same sky); the prayers step down and away, the
// degrees grow into the temperature, the weather rises in after them. One progress value drives it all. ----
const seg = (p, a, b) => Math.min(1, Math.max(0, (p - a) / (b - a)));
const easeOut = x => 1 - (1 - x) ** 3, easeInOut = x => x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) ** 3 / 2;
const spring = x => x >= 1 ? 1 : 1 - Math.exp(-6.5 * x) * Math.cos(x * 5.2);   // a soft spring: a touch past, then settles
const homeHero = document.getElementById('homeHero'), homeBody = document.getElementById('homeBody'), nav = document.getElementById('nav');
const hxs = [...hero.querySelectorAll('.hx')], topRounds = [...document.querySelectorAll('#topbar .round')];
let flip = null;
function measureFlip() {
  const prev = hTemp.style.transform; hTemp.style.transform = 'none';
  const a = document.getElementById('chipT').getBoundingClientRect(), b = hTemp.getBoundingClientRect();
  hTemp.style.transform = prev;
  const s = a.height / b.height * 1.12;
  flip = { dx: (AR ? a.right - b.right : a.left - b.left), dy: a.top - b.top - (b.height * s - a.height) * 0.3, s };
}
function applyP(p) {
  P = p; document.body.classList.toggle('home', p < 1);
  homeHero.style.opacity = 1 - easeOut(seg(p, 0, 0.32)); homeHero.style.transform = `translateY(${-16 * easeOut(seg(p, 0, 0.4))}px)`;
  homeBody.style.opacity = 1 - seg(p, 0, 0.3); homeBody.style.transform = `translateY(${40 * easeInOut(seg(p, 0, 0.45))}px)`;
  homeBody.style.pointerEvents = p > 0 ? 'none' : '';
  nav.style.transform = `translateY(${120 * easeInOut(seg(p, 0, 0.42))}px)`;
  chip.style.opacity = 1 - seg(p, 0, 0.18); chip.style.pointerEvents = p > 0 ? 'none' : '';
  tapHint.style.opacity = p > 0 ? 0 : 1;
  if (!flip) measureFlip();
  const e = spring(seg(p, 0.02, 0.9));
  hTemp.style.opacity = p > 0 ? 1 : 0;
  hTemp.style.transform = p >= 1 ? 'none' : `translate(${(flip.dx * (1 - e)).toFixed(2)}px, ${(flip.dy * (1 - e)).toFixed(2)}px) scale(${(flip.s + (1 - flip.s) * e).toFixed(4)})`;
  hxs.forEach((el, i) => { const q = easeOut(seg(p, 0.32 + i * 0.07, 0.78 + i * 0.07)); el.style.opacity = q; el.style.transform = `translateY(${(1 - q) * 12}px)`; });
  dl.style.opacity = easeOut(seg(p, 0.5, 0.95));
  topRounds.forEach(el => { el.style.opacity = easeOut(seg(p, 0.35, 0.8)); el.style.pointerEvents = p >= 1 ? '' : 'none'; });
  cardEls.forEach((el, i) => { const q = spring(seg(p, 0.22 + 0.05 * Math.min(i, 5), 0.95 + 0.05 * Math.min(i, 5))); el.style.opacity = Math.min(1, seg(p, 0.22 + 0.05 * Math.min(i, 5), 0.6 + 0.05 * Math.min(i, 5))); el.style.transform = `translateY(${((1 - q) * 90).toFixed(1)}px)`; });
  cardsEl.style.visibility = p > 0 ? 'visible' : 'hidden';
  paint(cur);
}
let anim = null;
function animateTo(target, ms) {
  cancelAnimationFrame(anim); const p0 = P, t0 = performance.now();
  if (target > 0) { document.getElementById('scroller').scrollTop = 0; }
  const step = now => { const x = Math.min(1, (now - t0) / ms); applyP(p0 + (target - p0) * x); if (x < 1) anim = requestAnimationFrame(step); else if (target === 1 && !hintShown) showHint(); };
  anim = requestAnimationFrame(step);
}
chip.addEventListener('click', () => animateTo(1, 820));
document.getElementById('back').addEventListener('click', () => { closeMenu(); animateTo(0, 560); });

// ---- dragging the sky through the day; let go and it returns to now ----
const bandEl = document.getElementById('band');
let drag = null, ret = null, hintShown = false;
function showHint() { hintShown = true; if (Q.get('hint') === '0' || FIXED_AT !== null || TRANS !== null || SCROLL) return; hint.style.opacity = 1; setTimeout(() => hint.style.opacity = 0, 4200); }
function setMoment(t, scrubbing) { cur = t; paint(t); lineAt(t); heroAt(t, scrubbing); }
bandEl.addEventListener('pointerdown', e => {
  if (P < 1 || e.target.closest('.round')) return;
  cancelAnimationFrame(ret); drag = { x: e.clientX, t: cur, id: e.pointerId, moved: false };
});
bandEl.addEventListener('pointermove', e => {
  if (!drag || e.pointerId !== drag.id) return;
  const dx = e.clientX - drag.x; if (!drag.moved && Math.abs(dx) < 6) return;
  if (!drag.moved) { drag.moved = true; try { bandEl.setPointerCapture(e.pointerId); } catch (_) {} bandEl.classList.add('dragging'); hint.style.opacity = 0; }
  const w = dl.getBoundingClientRect().width;
  setMoment(Math.min(DL1, Math.max(DL0, drag.t + dx / w * (DL1 - DL0) * (AR ? -1 : 1))), true);
  syncStrip(cur);
});
const endDrag = () => {
  if (!drag) return; const moved = drag.moved; drag = null; bandEl.classList.remove('dragging'); if (!moved) return;
  const t0 = cur, s0 = performance.now();
  const step = now => { const x = Math.min(1, (now - s0) / 700), t = t0 + (NOW - t0) * easeOut(x); setMoment(t, x < 1); if (x < 1) ret = requestAnimationFrame(step); else syncStrip(NOW); };
  ret = requestAnimationFrame(step);
};
bandEl.addEventListener('pointerup', endDrag); bandEl.addEventListener('pointercancel', endDrag);
// the hours follow the sky: the strip scrolls to the dragged hour
const strip = document.getElementById('strip');
function syncStrip(t) {
  const cols = [...strip.children]; let c = cols.find(el => +el.dataset.h >= t - 0.01) || cols[cols.length - 1];
  const want = c.offsetLeft - strip.clientWidth * 0.25;
  strip.scrollLeft = AR ? want - (strip.scrollWidth - strip.clientWidth) : want;
}

// ---- small interactions ----
const slidesEl = document.getElementById('slides'), dotsEl = [...document.querySelectorAll('#dots b')];
slidesEl.addEventListener('scroll', () => { const i = Math.round(Math.abs(slidesEl.scrollLeft) / slidesEl.clientWidth); dotsEl.forEach((d, j) => d.classList.toggle('on', i === j)); });
const extra = document.getElementById('extra'), expand = document.getElementById('expand');
expand.addEventListener('click', () => {
  const open = !expand.classList.contains('open'); expand.classList.toggle('open', open);
  expand.querySelector('span').textContent = open ? S.fewer : S.d15;
  const full = extra.scrollHeight; extra.style.height = (open ? 0 : full) + 'px'; requestAnimationFrame(() => { extra.style.height = (open ? full : 0) + 'px'; });
});
const menu = document.getElementById('menu');
menu.innerHTML = `<div id="mLang">${S.lang}</div><div id="mHome">${S.homeLink}</div>`;
const closeMenu = () => menu.classList.remove('open');
document.getElementById('more').addEventListener('click', e => { e.stopPropagation(); menu.classList.toggle('open'); });
document.addEventListener('click', e => { if (!e.target.closest('#menu')) closeMenu(); });
document.getElementById('mLang').addEventListener('click', () => { const q = new URLSearchParams(location.search); if (AR) q.delete('lang'); else q.set('lang', 'ar'); q.set('view', P >= 1 ? 'wx' : 'home'); location.search = q.toString(); });
document.getElementById('mHome').addEventListener('click', () => { closeMenu(); animateTo(0, 560); });
const scroller = document.getElementById('scroller');
scroller.addEventListener('scroll', () => {
  const y = scroller.scrollTop; phone.style.setProperty('--cond', Math.min(1, Math.max(0, (y - 250) / 70)).toFixed(3));
  f0.style.transform = f1.style.transform = `translateY(${(y * 0.35).toFixed(1)}px)`;
});

// ---- first paint ----
setMoment(cur, FIXED_AT !== null && Math.abs(FIXED_AT - NOW) > 0.01);
if (FIXED_AT !== null) syncStrip(cur);
document.fonts.ready.then(() => {
  flip = null;
  applyP(TRANS !== null ? TRANS : START_WX ? 1 : 0);
  if (SCROLL) { scroller.scrollTop = SCROLL; scroller.dispatchEvent(new Event('scroll')); }
  if (START_WX && TRANS === null && !SCROLL && FIXED_AT === null) showHint();
});
applyP(TRANS !== null ? TRANS : START_WX ? 1 : 0);
