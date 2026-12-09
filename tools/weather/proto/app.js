// Minhad weather, design prototype (0.36): builds the page from Dubai's real forecast (data/*.json) for the owner to judge.
const Q = new URLSearchParams(location.search);
const SCENES = { a: ['wx_a_morning', 10], b: ['wx_b_afternoon', 15.6], c: ['wx_c_maghrib', 17.45], d: ['wx_d_night', 21] };
const scene = SCENES[Q.get('scene') || 'a'];
const AT = +(Q.get('at') || scene[1]);           // the moment shown (local hours on 9 December 2026)
const NOW = +(Q.get('now') || AT);               // the clock's own time (differs from AT while the hours are dragged)
const SCRUB = Q.get('scrub') === '1';
const AR = Q.get('lang') === 'ar';
document.documentElement.lang = AR ? 'ar' : 'en';
document.documentElement.lang = AR ? 'ar' : 'en';
document.getElementById('page').dir = AR ? 'rtl' : 'ltr';
document.getElementById('topbar').dir = AR ? 'rtl' : 'ltr';
document.getElementById('sky').style.backgroundImage = `url(sky/${scene[0]}.jpg)`;

const W = {
  en: { place: 'Dubai', H: 'H', L: 'L', today: 'Today', now: 'Now', inPrayers: 'Today in prayers', hours: 'Next 36 hours', days: '15 days',
    fajr: 'Fajr', dhuhr: 'Dhuhr', asr: 'Asr', maghrib: 'Maghrib', isha: 'Isha', sunrise: 'Sunrise', sunset: 'Sunset',
    clear_day: 'Sunny', clear_night: 'Clear', partly_day: 'Partly cloudy', partly_night: 'Partly cloudy', mostly: 'Mostly cloudy', cloudy: 'Cloudy',
    haze_day: 'Hazy', haze_night: 'Hazy', rain: 'Rain', jumuah: "Jumu'ah",
    dayNames: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
    summaryNight: f => `Partly cloudy tonight and cooling to ${f}° by Fajr. The northwest wind eases after midnight. Tomorrow is about 6° cooler.`,
    tomorrowPrayers: 'Tomorrow',
    summary: 'Warm and hazy, with a fresh south wind that turns northwest after Asr and gusts to 45 km/h. Tomorrow is about 6° cooler.',
    spread: 'The lighter ends show how far the forecasts disagree.',
    air: 'Air quality', aqiWord: ['Good', 'Moderate', 'Unhealthy for sensitive groups', 'Unhealthy', 'Very unhealthy', 'Hazardous'],
    airSay: 'Fine desert dust in the air. Clearing slowly as the northwest wind sets in tonight.',
    dust: 'Dust', feels: 'Feels like', actual: 'Actual', feelsSay: 'The dry breeze makes it feel a little cooler.',
    uv: 'UV index', uvWord: ['Low', 'Moderate', 'High', 'Very high', 'Extreme'], uvSay: 'Use sun protection from 11 AM to 3 PM.',
    wind: 'Wind', gusts: 'Gusts', windFrom: 'From the south, turning northwest after Asr.', qibla: 'Qibla',
    hum: 'Humidity', dew: 'Dew point', humSay: 'Comfortable for December.',
    clouds: 'Clouds', high: 'High', middle: 'Middle', low: 'Low', cloudSay: 'Thin high and middle cloud; nothing low.',
    vis: 'Visibility', visSay: 'Clear view, with a little dust haze.',
    pres: 'Pressure', rising: 'Rising', falling: 'Falling', steady: 'Steady',
    sun: 'Sun', dayLen: 'Daylight 10 h 37 min',
    moon: 'Moon', moonPhase: 'New moon', moonHijri: '29 Jumada al-Akhirah', moonNext: 'Full moon on 24 December',
    sea: 'Sea', seaSay: 'Waves 0.3 m, calm.',
    rain: 'Rainfall', rainSay: 'None expected in the next 15 days.', rainLast: 'in the last 24 hours',
    sunshine: 'Sunshine', sunshineH: '9<small>h</small> 20<small>min</small>', sunshineOf: 'of 10 h 37 min of daylight', sunshineSay: 'Thin high cloud dims the Sun now and then.',
    agree: 'The forecasts agree for today', updated: 'Updated 9:58 AM',
    sources: 'Forecast: ECMWF and other models through Open-Meteo, checked against Dubai airport. Air: Copernicus (CAMS). Sea: Open-Meteo Marine.',
    sourcesLink: 'Sources and credits', kmh: 'km/h', km: 'km', hPa: 'hPa', mm: 'mm',
    scrubbing: 'Today, 5:27 PM · Forecast', backNow: 'Let go to return to now',
  },
  ar: { place: 'دبي', H: 'العظمى', L: 'الصغرى', today: 'اليوم', now: 'الآن', inPrayers: 'اليوم في الصلوات', hours: 'الساعات الـ٣٦ القادمة', days: '١٥ يومًا',
    fajr: 'الفجر', dhuhr: 'الظهر', asr: 'العصر', maghrib: 'المغرب', isha: 'العشاء', sunrise: 'الشروق', sunset: 'الغروب',
    clear_day: 'مشمس', clear_night: 'صافٍ', partly_day: 'غائم جزئيًا', partly_night: 'غائم جزئيًا', mostly: 'غائم في معظمه', cloudy: 'غائم',
    haze_day: 'مغبر', haze_night: 'مغبر', rain: 'مطر', jumuah: 'الجمعة',
    dayNames: ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'],
    summaryNight: f => `غائم جزئيًا الليلة، وتنخفض الحرارة إلى ${f}° عند الفجر. وتهدأ الرياح الشمالية الغربية بعد منتصف الليل. وغدًا أبرد بنحو ٦ درجات.`,
    tomorrowPrayers: 'غدًا',
    summary: 'دافئ مع غبار خفيف، ورياح جنوبية منعشة تتحول شمالية غربية بعد العصر وتصل هباتها إلى ٤٥ كم/س. وغدًا أبرد بنحو ٦ درجات.',
    spread: 'الأطراف الأفتح تبيّن مدى اختلاف التوقعات.',
    air: 'جودة الهواء', aqiWord: ['جيدة', 'مقبولة', 'غير صحية للفئات الحساسة', 'غير صحية', 'غير صحية جدًا', 'خطرة'],
    airSay: 'غبار صحراوي ناعم في الهواء، ينجلي ببطء مع هبوب الرياح الشمالية الغربية الليلة.',
    dust: 'الغبار', feels: 'الإحساس', actual: 'الفعلية', feelsSay: 'النسيم الجاف يجعل الجو أبرد قليلًا.',
    uv: 'الأشعة فوق البنفسجية', uvWord: ['منخفضة', 'متوسطة', 'مرتفعة', 'مرتفعة جدًا', 'شديدة'], uvSay: 'احمِ نفسك من الشمس من ١١ ص إلى ٣ م.',
    wind: 'الرياح', gusts: 'الهبات', windFrom: 'جنوبية، تتحول شمالية غربية بعد العصر.', qibla: 'القبلة',
    hum: 'الرطوبة', dew: 'نقطة الندى', humSay: 'مريحة لشهر ديسمبر.',
    clouds: 'السحب', high: 'عالية', middle: 'متوسطة', low: 'منخفضة', cloudSay: 'سحب رقيقة عالية ومتوسطة، ولا سحب منخفضة.',
    vis: 'مدى الرؤية', visSay: 'رؤية واضحة مع قليل من الغبار.',
    pres: 'الضغط', rising: 'يرتفع', falling: 'ينخفض', steady: 'ثابت',
    sun: 'الشمس', dayLen: 'النهار ١٠ س ٣٧ د',
    moon: 'القمر', moonPhase: 'محاق', moonHijri: '٢٩ جمادى الآخرة', moonNext: 'البدر في ٢٤ ديسمبر',
    sea: 'البحر', seaSay: 'الموج ٠٫٣ م، هادئ.',
    rain: 'الأمطار', rainSay: 'لا أمطار متوقعة في الأيام الـ١٥ القادمة.', rainLast: 'في آخر ٢٤ ساعة',
    sunshine: 'سطوع الشمس', sunshineH: '٩<small>س</small> ٢٠<small>د</small>', sunshineOf: 'من ١٠ س ٣٧ د من النهار', sunshineSay: 'سحب رقيقة عالية تحجب الشمس أحيانًا.',
    agree: 'التوقعات متفقة لليوم', updated: 'حُدّث ٩:٥٨ ص',
    sources: 'التوقعات: نموذج ECMWF ونماذج أخرى عبر Open-Meteo، مقارنة بمطار دبي. الهواء: كوبرنيكوس (CAMS). البحر: Open-Meteo Marine.',
    sourcesLink: 'المصادر والإشارات', kmh: 'كم/س', km: 'كم', hPa: 'هكتوباسكال', mm: 'ملم',
    scrubbing: 'اليوم ٥:٢٧ م · توقعات', backNow: 'اترك للعودة إلى الآن',
  },
}[AR ? 'ar' : 'en'];

const digits = s => AR ? String(s).replace(/[0-9]/g, d => '٠١٢٣٤٥٦٧٨٩'[d]).replace(/\./g, '٫') : String(s);
const r0 = x => digits(Math.round(x));
function clock(h, suffix = true) {
  h = ((h % 24) + 24) % 24;
  let hh = Math.floor(h), mm = Math.round((h - hh) * 60); if (mm === 60) { hh++; mm = 0; }
  const ap = hh < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM');
  const h12 = hh % 12 === 0 ? 12 : hh % 12;
  return digits(`${h12}:${String(mm).padStart(2, '0')}`) + (suffix ? ` ${ap}` : '');
}
function hourLabel(h) {
  const hh = ((Math.round(h) % 24) + 24) % 24, ap = hh < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM');
  return digits(hh % 12 === 0 ? 12 : hh % 12) + (AR ? ' ' : '') + `<tspan font-size="10.5" dx="${AR ? 0 : 1.5}">${ap}</tspan>`;
}
// Sample prayer times for Dubai on 9 December 2026 (the app computes the real ones).
const PRAYERS = [['fajr', 5 + 32 / 60], ['dhuhr', 12 + 13 / 60], ['asr', 15 + 12 / 60], ['maghrib', 17 + 32 / 60], ['isha', 18 + 48 / 60]];
const SUNRISE = 6 + 52 / 60, SUNSET = 17 + 29 / 60, SUNRISE2 = 24 + 6 + 53 / 60, SUNSET2 = 24 + 17 + 29 / 60;
const isDay = h => { const x = ((h % 24) + 24) % 24; return x > SUNRISE && x < SUNSET; };

Promise.all(['forecast', 'air', 'marine', 'models'].map(n => fetch(`data/${n}.json`).then(r => r.json()))).then(([F, A, M, MO]) => {
  const H = F.hourly, D = F.daily, AH = A.hourly;
  const at = (arr, h) => { const i = Math.floor(h), f = h - i; return arr[i] + (arr[i + 1] - arr[i]) * f; };
  function kind(h) {
    const i = Math.round(h), low = H.cloud_cover_low[i], mid = H.cloud_cover_mid[i], high = H.cloud_cover_high[i];
    const dust = AH.dust[Math.min(i, AH.dust.length - 1)], day = isDay(h);
    if (H.precipitation[i] >= 0.2) return 'rain';
    const cover = Math.max(low, mid * 0.9, high * 0.4);
    if (cover >= 85) return 'cloudy';
    if (cover >= 55) return 'mostly';
    if (dust >= 60 && cover < 30) return day ? 'haze_day' : 'haze_night';
    if (cover >= 20) return day ? 'partly_day' : 'partly_night';
    return day ? 'clear_day' : 'clear_night';
  }
  const tempNow = at(H.temperature_2m, AT), kNow = kind(AT);
  const page = document.getElementById('page');
  let html = '';

  // ---- the hero: place, temperature, the sky in words, the day's range ----
  const navSign = `<svg width="15" height="15" viewBox="0 0 16 16" style="transform:scaleX(${AR ? -1 : 1})"><path d="M14.5 1.5 1.8 7.1c-.6.3-.5 1.1.1 1.3l5 1.5 1.6 5c.2.6 1 .7 1.3.1z" fill="#fff"/></svg>`;
  html += `<div class="hero">
    <div class="place">${navSign}${W.place}</div>
    <div class="temp">${r0(tempNow)}<span class="deg">°</span></div>
    <div class="cond">${W[kNow]}</div>
    <div class="hl">${W.H} ${r0(D.temperature_2m_max[0])}°<span>·</span>${W.L} ${r0(D.temperature_2m_min[0])}°</div>
    ${SCRUB ? `<div class="when"><svg width="14" height="14" viewBox="0 0 14 14"><circle cx="7" cy="7" r="5.6" fill="none" stroke="${'#E8CB8E'}" stroke-width="1.6"/><path d="M7 3.8V7l2.2 1.4" fill="none" stroke="#E8CB8E" stroke-width="1.6" stroke-linecap="round"/></svg>${W.scrubbing}</div>` : ''}
  </div>`;

  // ---- the day in prayers ----
  const rolled = NOW >= PRAYERS[4][1] + 1;   // an hour after Isha the card shows tomorrow's prayers
  const DAY = rolled ? 24 : 0;
  const curIdx = rolled ? -1 : PRAYERS.reduce((c, p, i) => p[1] <= NOW ? i : c, -1);
  const nextIdx = rolled ? 0 : PRAYERS.findIndex(p => p[1] > NOW);
  let pr = '';
  PRAYERS.map(([k, t]) => [k, t + DAY]).forEach(([k, t], i) => {
    const temp = at(H.temperature_2m, t), ws = at(H.wind_speed_10m, t), pp = H.precipitation_probability[Math.round(t)];
    let extra = '';
    if (pp >= 20) extra = `<span style="color:#9FD0FF;font-weight:600">${digits(pp)}%</span>`;
    else if (ws >= 25) extra = `<svg width="13" height="13" viewBox="0 0 32 32">${SIGNS.wind()}</svg>${r0(ws)}`;
    const over = !rolled && (i < curIdx || (i === 0 && curIdx === 0 && NOW > SUNRISE));
    const cls = i === nextIdx ? 'next' : (over ? 'past' : '');
    pr += `<div class="pr ${cls}"><div class="n">${W[k]}</div><div class="t">${clock(t % 24)}</div><div class="s">${sign(kind(t), 30)}</div><div class="v">${r0(temp)}°</div><div class="x">${extra}</div></div>`;
  });
  html += `<div class="card"><div class="summary">${NOW >= 18 || NOW < 4 ? W.summaryNight(r0(at(H.temperature_2m, PRAYERS[0][1] + 24))) : W.summary}</div><div class="sep"></div>${rolled ? `<div class="label" style="margin:14px 0 0">${clockSign()}${W.tomorrowPrayers}</div>` : ''}<div class="prayers">${pr}</div></div>`;

  // ---- the hours: an hour every 56 px, the prayers and the Sun's rising and setting between them, the temperature as a line ----
  const items = [];
  const start = Math.floor(NOW);
  items.push({ h: NOW, type: 'now' });
  for (let h = start + 1; h <= start + 36; h++) items.push({ h, type: 'hour' });
  const marks = [];
  for (const day of [0, 24]) for (const [k, t] of PRAYERS) marks.push({ h: t + day, type: 'prayer', k });
  marks.push({ h: SUNRISE, type: 'sun', k: 'sunrise' }, { h: SUNSET, type: 'sun', k: 'sunset' }, { h: SUNRISE2, type: 'sun', k: 'sunrise' }, { h: SUNSET2, type: 'sun', k: 'sunset' });
  for (const m of marks) if (m.h > NOW + 0.05 && m.h < start + 36) items.push(m);
  items.sort((a, b) => a.h - b.h);
  const COL = 56, MARK = 62;
  let x = 8; const pts = [];
  let svg = '';
  const tmin = Math.min(...items.map(i => at(H.temperature_2m, i.h))), tmax = Math.max(...items.map(i => at(H.temperature_2m, i.h)));
  const ty = t => 124 - (t - tmin) / (tmax - tmin + 0.001) * 30;
  for (const it of items) {
    const w = it.type === 'hour' || it.type === 'now' ? COL : MARK, cx = x + w / 2;
    const t = at(H.temperature_2m, it.h), y = ty(t);
    if (it.type === 'prayer') {
      svg += `<line x1="${cx}" y1="10" x2="${cx}" y2="132" stroke="#E3C27E" stroke-opacity="0.55" stroke-width="1" stroke-dasharray="2 3" y2x="1"/>`;
      svg += `<rect x="${cx - 27}" y="9" width="54" height="40" rx="10" fill="rgba(14,20,34,0.55)"/>`;
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="#E8CB8E" font-size="12.5" font-weight="600">${W[it.k]}</text>`;
      svg += `<text x="${cx}" y="42" text-anchor="middle" fill="#E8CB8E" font-size="11.5" font-weight="500">${clock(it.h % 24, false)}</text>`;
      svg += `<circle cx="${cx}" cy="${y}" r="4" fill="#E3C27E" stroke="rgba(14,20,34,0.7)" stroke-width="1.5"/>`;
    } else if (it.type === 'sun') {
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="rgba(255,255,255,0.86)" font-size="12.5" font-weight="600">${W[it.k]}</text>`;
      svg += `<text x="${cx}" y="42" text-anchor="middle" fill="rgba(255,255,255,0.72)" font-size="11.5" font-weight="500">${clock(it.h % 24, false)}</text>`;
      svg += `<g transform="translate(${cx - 12},${y - 34}) scale(0.75)">${DEFS}${SIGNS[it.k]()}</g>`;
    } else {
      const label = it.type === 'now' ? `<tspan font-weight="700">${W.now}</tspan>` : hourLabel(it.h % 24);
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="#fff" font-size="13.5" font-weight="500">${label}</text>`;
      svg += `<g transform="translate(${cx - 14},40) scale(0.875)">${DEFS}${SIGNS[kind(it.h)]()}</g>`;
      svg += `<text x="${cx}" y="${y - 10}" text-anchor="middle" fill="#fff" font-size="16.5" font-weight="500">${r0(t)}°</text>`;
      const pp = H.precipitation_probability[Math.round(it.h)];
      if (pp >= 20) svg += `<text x="${cx}" y="134" text-anchor="middle" fill="#9FD0FF" font-size="11.5" font-weight="600">${digits(pp)}%</text>`;
    }
    pts.push([cx, y, it]);
    x += w;
  }
  // the temperature line (Catmull-Rom through the points)
  let d = `M ${pts[0][0]} ${pts[0][1]}`;
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[Math.max(0, i - 1)], p1 = pts[i], p2 = pts[i + 1], p3 = pts[Math.min(pts.length - 1, i + 2)];
    d += ` C ${p1[0] + (p2[0] - p0[0]) / 6} ${p1[1] + (p2[1] - p0[1]) / 6}, ${p2[0] - (p3[0] - p1[0]) / 6} ${p2[1] - (p3[1] - p1[1]) / 6}, ${p2[0]} ${p2[1]}`;
  }
  const line = `<defs><linearGradient id="tl" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#FFD27A"/><stop offset="0.45" stop-color="#FFE7B0"/><stop offset="1" stop-color="#BFD8FF"/></linearGradient></defs>
    <path d="${d}" fill="none" stroke="url(#tl)" stroke-width="2.2" stroke-linecap="round" opacity="0.9"/>` +
    pts.filter(p => p[2].type !== 'prayer').map(p => `<circle cx="${p[0]}" cy="${p[1]}" r="2.6" fill="#fff"/>`).join('');
  const total = x + 8;
  // the cursor stands at the exact moment dragged to, between the columns, under the signs and words
  const j1 = Math.max(1, pts.findIndex(p => p[2].h >= AT)), q0 = pts[j1 - 1], q1 = pts[j1], qf = (AT - q0[2].h) / (q1[2].h - q0[2].h);
  const cxAt = q0[0] + (q1[0] - q0[0]) * qf, cyAt = q0[1] + (q1[1] - q0[1]) * qf;
  const shift = SCRUB ? -(cxAt - 92) : 0;
  const cursorUnder = SCRUB ? `<rect x="80" y="2" width="24" height="132" rx="12" fill="rgba(227,194,126,0.10)"/><line x1="92" y1="52" x2="92" y2="132" stroke="#E3C27E" stroke-width="2" stroke-linecap="round"/>` : '';
  const cursor = SCRUB ? `<circle cx="92" cy="${cyAt}" r="6" fill="#E3C27E" stroke="#fff" stroke-width="2"/>` : '';
  const flip = AR ? `transform="translate(380,0) scale(-1,1)"` : '';
  // In Arabic the hours run right to left; the text stays upright (it is drawn unmirrored on mirrored positions).
  let hoursSvg = `${cursorUnder}<g transform="translate(${shift},0)">${svg}${line}</g>${cursor}`;
  if (AR) hoursSvg = hoursSvg.replace(/<text x="([\d.]+)"/g, (m, xx) => `<text transform="translate(${2 * xx},0) scale(-1,1)" x="${xx}"`);
  html += `<div class="card"><div class="label">${clockSign()}${W.hours}</div>
    <div class="hours"><svg width="380" height="136" viewBox="0 0 380 136"><g ${flip}>${hoursSvg}</g></svg></div></div>`;

  // ---- fifteen days ----
  const MK = Object.keys(MO.daily).filter(k => k !== 'time');
  const all = [];
  for (let i = 0; i < 15; i++) all.push(D.temperature_2m_min[i], D.temperature_2m_max[i]);
  const gmin = Math.floor(Math.min(...all)) - 1, gmax = Math.ceil(Math.max(...all)) + 1;
  const pos = t => (t - gmin) / (gmax - gmin) * 100;
  let days = '';
  for (let i = 0; i < 15; i++) {
    const date = new Date(D.time[i] + 'T12:00:00Z'), wd = date.getUTCDay();
    const name = i === 0 ? W.today : W.dayNames[wd];
    const lo = D.temperature_2m_min[i], hi = D.temperature_2m_max[i];
    const mins = MK.filter(k => k.includes('min')).map(k => MO.daily[k][i]).filter(v => v != null);
    const maxs = MK.filter(k => k.includes('max')).map(k => MO.daily[k][i]).filter(v => v != null);
    const ulo = Math.min(lo, ...mins), uhi = Math.max(hi, ...maxs);
    const ks = [9, 11, 13, 15].map(hh => kind(i * 24 + hh)), rank = ['clear_day', 'haze_day', 'partly_day', 'mostly', 'cloudy', 'rain'];
    const k = ks.includes('rain') ? 'rain' : rank[Math.round(ks.reduce((s, q) => s + rank.indexOf(q), 0) / ks.length)];
    const pp = D.precipitation_probability_max[i];
    const side = AR ? 'right' : 'left';
    const grad = `linear-gradient(to ${AR ? 'left' : 'right'}, ${tcol(lo)}, ${tcol(hi)})`;
    days += `<div class="day"><div class="dn">${name}${wd === 5 ? `<small>${W.jumuah}</small>` : ''}</div>
      <div>${sign(k, 26)}</div><div class="rp">${pp >= 20 ? digits(pp) + '%' : ''}</div>
      <div class="lo">${r0(lo)}°</div>
      <div class="bar"><div class="u" style="${side}:${pos(ulo)}%;width:${pos(uhi) - pos(ulo)}%;background:${grad}"></div>
        <div class="r" style="${side}:${pos(lo)}%;width:${pos(hi) - pos(lo)}%;background:${grad}"></div>
        ${i === 0 ? `<div class="now" style="${side}:${pos(tempNow)}%"></div>` : ''}</div>
      <div class="hi">${r0(hi)}°</div></div>`;
  }
  html += `<div class="card"><div class="label">${calSign()}${W.days}</div><div style="margin-top:4px">${days}</div><div class="foot">${W.spread}</div></div>`;

  // ---- air and dust ----
  const ai = Math.round(AT), aqi = AH.us_aqi[ai], dust = AH.dust[ai];
  const band = aqi <= 50 ? 0 : aqi <= 100 ? 1 : aqi <= 150 ? 2 : aqi <= 200 ? 3 : aqi <= 300 ? 4 : 5;
  html += `<div class="card"><div class="label">${leafSign()}${W.air}</div>
    <div class="big" style="font-size:30px">${digits(aqi)}<small style="font-size:16px">${W.aqiWord[band]}</small></div>
    <div class="aqbar"><i style="left:${Math.min(98, aqi / 300 * 100)}%"></i></div>
    <div class="say" style="margin-top:8px">${W.airSay}</div>
    <div class="kv"><span>${W.dust} <b>${digits(dust)}</b> µg/m³</span><span>PM2.5 <b>${digits(Math.round(AH.pm2_5[ai]))}</b></span><span>PM10 <b>${digits(Math.round(AH.pm10[ai]))}</b></span></div></div>`;

  // ---- the tiles ----
  const i0 = Math.round(AT);
  const feels = at(H.apparent_temperature, AT), uv = at(H.uv_index, AT), ws = at(H.wind_speed_10m, AT), wg = at(H.wind_gusts_10m, AT), wd = H.wind_direction_10m[i0];
  const rh = at(H.relative_humidity_2m, AT), dp = at(H.dew_point_2m, AT), vis = H.visibility[i0] / 1000, p = at(H.pressure_msl, AT), p3 = at(H.pressure_msl, AT + 3);
  const uvR = Math.round(uv), uvBand = uvR < 3 ? 0 : uvR < 6 ? 1 : uvR < 8 ? 2 : uvR < 11 ? 3 : 4;
  let tiles = '';
  tiles += tile(W.feels, thermoSign(), `<div class="big">${r0(feels)}°</div><div class="mid" style="color:var(--t2);font-weight:400;font-size:14px">${W.actual} ${r0(tempNow)}°</div>`, W.feelsSay);
  tiles += tile(W.uv, sunMini(), `<div class="big">${r0(uv)}</div><div class="mid">${W.uvWord[uvBand]}</div><div class="uvbar"><i style="${AR ? 'right' : 'left'}:${uv / 11 * 100}%"></i></div>`, W.uvSay);
  tiles += tile(W.wind, windMini(), compass(wd, ws, wg), '');
  tiles += tile(W.hum, dropSign(), `<div class="big">${r0(rh)}%</div><div class="mid" style="color:var(--t2);font-weight:400;font-size:14px">${W.dew} ${r0(dp)}°</div>`, W.humSay);
  tiles += tile(W.clouds, cloudMini(), `<div class="layers">${['high', 'middle', 'low'].map((k, j) => { const v = [H.cloud_cover_high, H.cloud_cover_mid, H.cloud_cover_low][j][i0]; return `<div class="row"><span>${W[k]}</span><div class="track"><div class="fill" style="width:${Math.max(3, v)}%"></div></div><span class="pc">${digits(v)}%</span></div>`; }).join('')}</div>`, W.cloudSay);
  tiles += tile(W.vis, eyeSign(), `<div class="big">${r0(vis)}<small>${W.km}</small></div>`, W.visSay);
  tiles += tile(W.pres, gaugeSign(), gauge(p, p3), '');
  tiles += tile(W.sun, sunsetMini(), sunArc(), '');
  tiles += tile(W.moon, moonMini(), moonTile(), `${W.moonNext}`);
  tiles += tile(W.sea, waveSign(), `<div class="big">${r0(M.current.sea_surface_temperature)}°</div>${waves()}`, W.seaSay);
  tiles += tile(W.rain, rainSign(), `<div class="big">${digits(0)}<small>${W.mm}</small></div><div class="mid" style="color:var(--t2);font-weight:400;font-size:14px">${W.rainLast}</div>`, W.rainSay);
  tiles += tile(W.sunshine, sunMini(), `<div class="big">${W.sunshineH}</div><div class="mid" style="color:var(--t2);font-weight:400;font-size:14px">${W.sunshineOf}</div>`, W.sunshineSay);
  html += `<div class="grid">${tiles}</div>`;

  // ---- sources and how sure ----
  html += `<div class="sources"><div class="agree"><i></i>${W.agree}</div><div style="margin-top:6px">${W.sources}</div><div style="margin-top:4px">${W.updated} · <a>${W.sourcesLink} ›</a></div></div>`;
  page.innerHTML = html;

  // the top bar: back, and the compact title once the hero has scrolled away
  document.getElementById('back').innerHTML = `<svg width="20" height="20" viewBox="0 0 20 20" style="transform:scaleX(${AR ? -1 : 1})"><path d="M12.5 4 6.5 10l6 6" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
  document.getElementById('compact').innerHTML = `${W.place} · <b>${r0(tempNow)}°</b> ${W[kNow]}`;
  document.getElementById('clock').textContent = clockPlain(NOW);
  const sc = +(Q.get('scroll') || 0);
  if (sc > 0) {   // (headless shots: the page is moved, not scrolled, so the fixed sky and the glass render alike)
    document.body.style.height = '915px'; document.body.style.overflow = 'hidden';
    page.style.transform = `translateY(${-sc}px)`; if (sc > 230) document.getElementById('topbar').classList.add('condensed'); }
  if (SCRUB) document.body.insertAdjacentHTML('beforeend', `<div class="hint" style="bottom:28px"><div>${W.backNow}</div></div>`);
  document.fonts.ready.then(() => { document.body.dataset.ready = '1'; });

  // ---- pieces ----
  function tile(label, icon, body, say) { return `<div class="card"><div class="label">${icon}${label}</div>${body}${say ? `<div class="say">${say}</div>` : ''}</div>`; }
  function compass(dir, speed, gust) {
    const R = 39, cx = 74, cy = 57, L = AR ? ['ش', 'ق', 'ج', 'غ'] : ['N', 'E', 'S', 'W'], P = (r, deg) => [cx + r * Math.cos((deg - 90) * Math.PI / 180), cy + r * Math.sin((deg - 90) * Math.PI / 180)];
    let s = `<svg width="148" height="114" viewBox="0 0 148 114" style="margin:6px auto 0;display:block">`;
    for (let a = 0; a < 360; a += 6) {
      const [x1, y1] = P(R, a), [x2, y2] = P(a % 90 === 0 ? R - 7 : a % 30 === 0 ? R - 5 : R - 3, a);
      s += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="rgba(255,255,255,${a % 90 === 0 ? 0.85 : a % 30 === 0 ? 0.55 : 0.28})" stroke-width="${a % 90 === 0 ? 1.8 : 1}"/>`;
    }
    [0, 90, 180, 270].forEach((a, j) => { const [x, y] = P(R + 10, a); s += `<text x="${x}" y="${y + 4}" text-anchor="middle" font-size="11" font-weight="600" fill="rgba(255,255,255,0.72)" font-family="Plex">${L[j]}</text>`; });
    const [qx, qy] = P(R, 258.3);   // the Qibla's bearing from Dubai
    s += `<rect x="${qx - 4.2}" y="${qy - 4.2}" width="8.4" height="8.4" fill="#E3C27E" stroke="rgba(14,20,34,0.8)" stroke-width="1.2" transform="rotate(45 ${qx} ${qy})"/>`;
    const to = dir + 180, [tx, ty] = P(R - 9, dir), [hx, hy] = P(R - 4, to), [bx, by] = P(R - 14, to);
    const n = [Math.cos((to) * Math.PI / 180), Math.sin((to) * Math.PI / 180)];
    s += `<line x1="${tx}" y1="${ty}" x2="${bx}" y2="${by}" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/><circle cx="${tx}" cy="${ty}" r="3.3" fill="none" stroke="#fff" stroke-width="2"/>`;
    s += `<path d="M ${hx} ${hy} L ${bx + 5.5 * n[0]} ${by + 5.5 * n[1]} L ${bx - 5.5 * n[0]} ${by - 5.5 * n[1]} Z" fill="#fff" stroke="#fff" stroke-width="1.2" stroke-linejoin="round"/>`;
    s += `<circle cx="${cx}" cy="${cy}" r="18.5" fill="rgba(14,20,34,0.78)"/><text x="${cx}" y="${cy + 3}" text-anchor="middle" font-size="17" font-weight="600" fill="#fff" font-family="Plex">${r0(speed)}</text><text x="${cx}" y="${cy + 13.5}" text-anchor="middle" font-size="8.5" fill="rgba(255,255,255,0.75)" font-family="Plex">${W.kmh}</text>`;
    s += `</svg><div class="say" style="margin-top:0;display:flex;justify-content:space-between"><span>${W.gusts} ${r0(gust)}</span><span><span style="color:var(--goldText)">◆</span> ${W.qibla}</span></div>`;
    return s;
  }
  function gauge(p, p3) {
    const t = Math.min(1, Math.max(0, (p - 990) / 50)), a0 = Math.PI * 0.8, a1 = Math.PI * 2.2, a = a0 + (a1 - a0) * t, cx = 74, cy = 60, R = 44;
    let s = `<svg width="148" height="96" viewBox="0 0 148 96" style="margin:8px auto 0;display:block">`;
    for (let k = 0; k <= 40; k++) { const b = a0 + (a1 - a0) * k / 40; s += `<line x1="${cx + R * Math.cos(b)}" y1="${cy + R * Math.sin(b)}" x2="${cx + (R - (k % 5 ? 4 : 7)) * Math.cos(b)}" y2="${cy + (R - (k % 5 ? 4 : 7)) * Math.sin(b)}" stroke="rgba(255,255,255,${k % 5 ? 0.3 : 0.6})" stroke-width="1.2"/>`; }
    s += `<line x1="${cx + (R - 12) * Math.cos(a)}" y1="${cy + (R - 12) * Math.sin(a)}" x2="${cx + (R + 2) * Math.cos(a)}" y2="${cy + (R + 2) * Math.sin(a)}" stroke="#fff" stroke-width="3" stroke-linecap="round"/>`;
    const trend = p3 - p > 0.4 ? 'rising' : p3 - p < -0.4 ? 'falling' : 'steady';
    s += `<text x="${cx}" y="${cy + 2}" text-anchor="middle" font-size="20" font-weight="500" fill="#fff" font-family="Plex">${r0(p)}</text><text x="${cx}" y="${cy + 17}" text-anchor="middle" font-size="10" fill="rgba(255,255,255,0.7)" font-family="Plex">${W.hPa}</text></svg>`;
    return s + `<div class="say">${trend === 'rising' ? '↑' : trend === 'falling' ? '↓' : '→'} ${W[trend]}</div>`;
  }
  function sunArc() {
    const w = 148, h = 66, f = Math.min(1, Math.max(0, (AT - SUNRISE) / (SUNSET - SUNRISE)));
    const arc = `M 12 56 Q 74 -22 136 56`, bez = t => [(1 - t) * (1 - t) * 12 + 2 * (1 - t) * t * 74 + t * t * 136, (1 - t) * (1 - t) * 56 + 2 * (1 - t) * t * -22 + t * t * 56];
    const [px, py] = bez(f);
    return `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="margin:10px auto 0;display:block;${AR ? 'transform:scaleX(-1)' : ''}">
      <line x1="2" y1="56" x2="146" y2="56" stroke="rgba(255,255,255,0.35)" stroke-width="1"/>
      <path d="${arc}" fill="none" stroke="rgba(255,255,255,0.32)" stroke-width="1.5" stroke-dasharray="1.5 4" stroke-linecap="round"/>
      <path d="${arc}" fill="none" stroke="#FFD27A" stroke-width="2.2" stroke-dasharray="${f * 166} 400" stroke-linecap="round"/>
      <circle cx="${px}" cy="${py}" r="10" fill="rgba(255,210,122,0.22)"/><circle cx="${px}" cy="${py}" r="5.2" fill="#FFE39A"/></svg>
      <div style="display:flex;justify-content:space-between;margin-top:auto;font-size:13px;color:var(--t2)"><div>${W.sunrise}<div style="color:var(--t1);font-size:16px;font-weight:500">${clock(SUNRISE)}</div></div><div style="text-align:end">${W.sunset}<div style="color:var(--t1);font-size:16px;font-weight:500">${clock(SUNSET)}</div></div></div>`;
  }
  function moonTile() {
    return `<div style="display:flex;align-items:center;gap:12px;margin-top:12px">
      <svg width="50" height="50" viewBox="0 0 50 50"><defs><radialGradient id="mn" cx="0.42" cy="0.4" r="0.65"><stop offset="0" stop-color="#424A60"/><stop offset="1" stop-color="#1B1F2C"/></radialGradient></defs>
      <circle cx="25" cy="25" r="22" fill="url(#mn)" stroke="rgba(255,255,255,0.28)" stroke-width="1"/></svg>
      <div class="mid" style="font-size:17px">${W.moonPhase}</div></div>
      <div style="font-size:13.5px;color:var(--goldText);margin-top:10px;white-space:nowrap">${W.moonHijri}</div>`;
  }
  function waves() { return `<svg width="148" height="40" viewBox="0 0 148 40" style="margin-top:8px"><path d="M0 22 q 9 -8 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0" fill="none" stroke="rgba(160,210,255,0.85)" stroke-width="2"/><path d="M0 32 q 9 -6 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0" fill="none" stroke="rgba(160,210,255,0.45)" stroke-width="2"/></svg>`; }
  function tcol(t) { const st = [[10, [110, 168, 255]], [18, [127, 211, 196]], [23, [183, 224, 122]], [27, [245, 200, 90]], [32, [255, 154, 76]], [40, [255, 90, 76]]]; for (let i = 0; i < st.length - 1; i++) { const [a, ca] = st[i], [b, cb] = st[i + 1]; if (t <= b) { const f = Math.max(0, (t - a) / (b - a)); return `rgb(${ca.map((v, j) => Math.round(v + (cb[j] - v) * f)).join(',')})`; } } return 'rgb(255,90,76)'; }
  function clockPlain(h) { let hh = Math.floor(h), mm = Math.round((h - hh) * 60); return `${hh}:${String(mm).padStart(2, '0')}`; }
  function ic(path, vb = 16) { return `<svg width="14" height="14" viewBox="0 0 ${vb} ${vb}" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">${path}</svg>`; }
  function clockSign() { return ic('<circle cx="8" cy="8" r="6.3"/><path d="M8 4.6V8l2.3 1.5"/>'); }
  function calSign() { return ic('<rect x="2" y="3" width="12" height="11" rx="2"/><path d="M2 6.5h12M5.5 1.6v2.6M10.5 1.6v2.6"/>'); }
  function leafSign() { return ic('<path d="M2.5 8.5c3-1 7-1 11 0M2.5 5c3-1 7-1 11 0M2.5 12c3-1 7-1 11 0"/>'); }
  function thermoSign() { return ic('<path d="M6.5 9.6V3a1.5 1.5 0 0 1 3 0v6.6a3 3 0 1 1-3 0z"/>'); }
  function sunMini() { return ic('<circle cx="8" cy="8" r="2.8"/><path d="M8 1.5v1.6M8 12.9v1.6M1.5 8h1.6M12.9 8h1.6M3.4 3.4l1.1 1.1M11.5 11.5l1.1 1.1M3.4 12.6l1.1-1.1M11.5 4.5l1.1-1.1"/>'); }
  function windMini() { return ic('<path d="M2 6h8a2 2 0 1 0-2-2M2 10h10a2 2 0 1 1-2 2"/>'); }
  function dropSign() { return ic('<path d="M8 2s4.5 4.8 4.5 8a4.5 4.5 0 0 1-9 0C3.5 6.8 8 2 8 2z"/>'); }
  function cloudMini() { return ic('<path d="M4.5 12.5h7a2.8 2.8 0 0 0 .3-5.6A4 4 0 0 0 4.2 8a2.3 2.3 0 0 0 .3 4.5z"/>'); }
  function eyeSign() { return ic('<path d="M1.5 8s2.4-4.5 6.5-4.5S14.5 8 14.5 8 12.1 12.5 8 12.5 1.5 8 1.5 8z"/><circle cx="8" cy="8" r="2"/>'); }
  function gaugeSign() { return ic('<path d="M2.5 11.5a5.5 5.5 0 1 1 11 0"/><path d="M8 11.5l2.5-3.5"/>'); }
  function sunsetMini() { return ic('<path d="M1.5 12.5h13M4.5 12.5a3.5 3.5 0 0 1 7 0M8 2.5v3.5M6 4.5l2 2 2-2"/>'); }
  function moonMini() { return ic('<path d="M12.5 10A5.5 5.5 0 0 1 6 3.5a5.5 5.5 0 1 0 6.5 6.5z"/>'); }
  function waveSign() { return ic('<path d="M1.5 6c1.6-1.4 3.2-1.4 4.4 0s2.8 1.4 4.3 0 3.1-1.4 4.3 0M1.5 10.5c1.6-1.4 3.2-1.4 4.4 0s2.8 1.4 4.3 0 3.1-1.4 4.3 0"/>'); }
  function rainSign() { return ic('<path d="M4.5 9.5h7a2.8 2.8 0 0 0 .3-5.6A4 4 0 0 0 4.2 5a2.3 2.3 0 0 0 .3 4.5zM5.5 12l-.8 2M8.5 12l-.8 2M11.5 12l-.8 2"/>'); }
});
