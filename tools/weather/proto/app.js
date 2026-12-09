// Minhad weather, design prototype (0.36): builds the page from Dubai's real forecast (data/*.json) for the owner to judge.
const Q = new URLSearchParams(location.search);
const SCENES = { a: ['wx_a_morning', 10], b: ['wx_b_afternoon', 15.6], c: ['wx_c_maghrib', 17.45], d: ['wx_d_night', 21] };
const scene = SCENES[Q.get('scene') || 'a'];
const AT = +(Q.get('at') || scene[1]);           // the moment shown (local hours on 9 December 2026)
const NOW = +(Q.get('now') || AT);               // the clock's own time (differs from AT while the hours are dragged)
const SCRUB = Q.get('scrub') === '1';
const AR = Q.get('lang') === 'ar';
document.documentElement.lang = AR ? 'ar' : 'en';
document.getElementById('page').dir = AR ? 'rtl' : 'ltr';
document.getElementById('topbar').dir = AR ? 'rtl' : 'ltr';
document.getElementById('sky').style.backgroundImage = `url(sky/${scene[0]}.jpg)`;

const IND = AR && Q.get('digits') === 'arab';   // Arabic-Indic digits, as the app's setting chooses (default: Western, as on the home screen)
const DIR_EN = ['north', 'northeast', 'east', 'southeast', 'south', 'southwest', 'west', 'northwest'];
const DIR_AR = ['شمالية', 'شمالية شرقية', 'شرقية', 'جنوبية شرقية', 'جنوبية', 'جنوبية غربية', 'غربية', 'شمالية غربية'];
const FROM_AR = ['من الشمال', 'من الشمال الشرقي', 'من الشرق', 'من الجنوب الشرقي', 'من الجنوب', 'من الجنوب الغربي', 'من الغرب', 'من الشمال الغربي'];
const LAYER_EN = ['high', 'middle', 'low'], LAYER_AR = ['عالية', 'متوسطة', 'منخفضة'];
const W = {
  en: { place: 'Dubai', H: 'H', L: 'L', today: 'Today', now: 'Now', inPrayers: 'Today in prayers', hours: 'Next 36 hours', days: '15 days',
    fajr: 'Fajr', dhuhr: 'Dhuhr', asr: 'Asr', maghrib: 'Maghrib', isha: 'Isha', sunrise: 'Sunrise', sunset: 'Sunset',
    clear_day: 'Sunny', clear_night: 'Clear', partly_day: 'Partly cloudy', partly_night: 'Partly cloudy', mostly: 'Mostly cloudy', cloudy: 'Cloudy',
    haze_day: 'Hazy', haze_night: 'Hazy', rain: 'Rain', jumuah: "Jumu'ah",
    dayNames: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
   
    tomorrowPrayers: 'Tomorrow',
    afterP: n => `after ${n}`, beforeP: n => `before ${n}`,
    tomorrowSay: (d, windy) => d === 0 ? `Tomorrow is much the same${windy ? ', and windy' : ''}.` : `Tomorrow is about ${Math.abs(d)}° ${d < 0 ? 'cooler' : 'warmer'}${windy ? ' and windy' : ''}.`,
    windSay: o => { let s = `A ${o.adj ? o.adj + ' ' : ''}${DIR_EN[o.from]} wind`; if (o.to !== null) s += ` turns ${DIR_EN[o.to]} ${o.when}`; if (o.dust !== null) s += `${o.to !== null ? ' and' : ''} brings dust${o.dust ? ' ' + o.dust : ''}`; return s + `, gusting to ${o.gust} km/h.`; },
    daySay1: (c, t, w) => `${c}, peaking at ${t} around ${w}.`, daySay1Late: (c, t) => `${c} for the rest of the day; ${t} by Maghrib.`,
    nightSay1: (c, t) => `${c} tonight, cooling to ${t} by Fajr.`,
    nightWind: (d, tr, g) => `The ${DIR_EN[d]} wind ${tr === 'eases' ? 'eases' : tr === 'rises' ? 'picks up' : 'keeps up'} overnight, gusting to ${g} km/h.`,
    hlNight: (lo, hi) => `L ${lo} tonight<span>·</span>H ${hi} tomorrow`,
    tomorrowOn: (d, n) => `Tomorrow · ${d} ${n} Dec`, legend: 'Pale ends: where forecasts differ',
    aqMain: { pm2_5: 'Main pollutant: fine particles (PM2.5), averaged over 24 hours.', pm10: 'Main pollutant: coarse dust (PM10), averaged over 24 hours.', no2: 'Main pollutant: nitrogen dioxide.', o3: 'Main pollutant: ozone.' },
    aqTrend: a => a.length ? `About ${a.map(([v, n]) => `${v} by ${n}`).join(' and ')}.` : '', fajrTomorrow: "tomorrow's Fajr", aqDust: w => `Dust picks up ${w}.`,
    nowShort: 'Now', ugm3: 'µg/m³',
    feelsSame: 'Close to the actual temperature.', feelsWind: 'The breeze makes it feel cooler.', feelsDry: 'Dry air makes it feel cooler.', feelsHumid: 'Humidity makes it feel warmer.', feelsSun: 'The sun makes it feel warmer.',
    uvUntil: t => `Use sun protection until ${t}.`, uvFromTo: (a, b) => `Use sun protection from ${a} to ${b}.`, uvTomorrow: (a, b) => `Tomorrow: sun protection from ${a} to ${b}.`, uvLowAll: 'Low all day.',
    dewWord: ['Dry air.', 'Comfortable air.', 'A little humid.', 'Humid.', 'Very humid and sticky.'],
    gustSay: (n, m, t) => `Gusts ${n} km/h now, up to ${m} at ${t}.`, from: i => `From the ${DIR_EN[i]}`,
    windLine: (i, t) => `From the ${DIR_EN[i]}${t ? `, turning ${DIR_EN[t.to]} ${t.when}` : ''}`, qiblaLine: 'The Qibla from Dubai',
    sunshineSay2: (a, b) => `${a} of sunshine in ${b} of daylight.`,
    cloudSay: l => { const ps = [0, 1, 2].filter(j => l[j] >= 15).map(j => `${l[j] < 50 ? 'thin ' : ''}${LAYER_EN[j]}`); if (!ps.length) return 'A clear sky.'; const t = ps.join(' and ') + ' cloud' + (l[2] < 15 ? '; nothing low.' : '.'); return t[0].toUpperCase() + t.slice(1); },
    visDust: 'Clear, with a little dust haze.', visClear: 'Clear.', visHaze: 'Hazy.', visPoor: 'Poor: dust or fog.',
    presSay: (w, d) => w === 'Steady' ? 'Steady over 3 hours' : `${w} ${d} hPa in 3 hours`, lowP: 'Low', highP: 'High',
    seaSay: h => `Waves ${h.toFixed(1)} m${h < 0.5 ? ', calm' : ''}.`,
    rainOn: d => `chance of rain ${d}`, noRain: 'No rain', noRainFor: 'expected in the next 15 days', rainLast: v => `${v} mm in the last 24 hours.`,
    hShort: 'h', mShort: 'min', sunshineOf: dl => `of ${dl} daylight`,
    disagree: 'The forecasts disagree today: expect changes', updated: t => `Updated ${t}`,
   
   
    air: 'Air quality', aqiWord: ['Good', 'Moderate', 'Unhealthy for sensitive groups', 'Unhealthy', 'Very unhealthy', 'Hazardous'],
   
    dust: 'Dust', feels: 'Feels like', actual: 'Actual',
    uv: 'UV index', uvWord: ['Low', 'Moderate', 'High', 'Very high', 'Extreme'],
    wind: 'Wind', gusts: 'Gusts', qibla: 'Qibla',
    hum: 'Humidity', dew: 'Dew point',
    clouds: 'Clouds', high: 'High', middle: 'Middle', low: 'Low',
    vis: 'Visibility',
    pres: 'Pressure', rising: 'Rising', falling: 'Falling', steady: 'Steady',
    sun: 'Sun', dayLen: 'Daylight 10 h 37 min',
    moon: 'Moon', moonPhase: 'New moon', moonHijri: '29 Jumada al-Akhirah', moonNext: 'Full moon on 24 December',
    sea: 'Sea',
    rain: 'Rainfall', rainSay: 'None expected in the next 15 days.',
    sunshine: 'Sunshine', sunshineSay: 'Thin high cloud dims the Sun now and then.',
    agree: 'The forecasts agree for today',
    sources: 'Forecast: ECMWF and other models through Open-Meteo. Air: Copernicus (CAMS). Sea: Open-Meteo Marine.',
    sourcesLink: 'Sources and credits', kmh: 'km/h', km: 'km', hPa: 'hPa', mm: 'mm',
    scrubbing: t => `Today, ${t} · Forecast`, backNow: 'Let go to return to now',
  },
  ar: { place: 'دبي', H: 'العظمى', L: 'الصغرى', today: 'اليوم', now: 'الآن', inPrayers: 'اليوم في الصلوات', hours: 'الساعات الـ٣٦ القادمة', days: '١٥ يومًا',
    fajr: 'الفجر', dhuhr: 'الظهر', asr: 'العصر', maghrib: 'المغرب', isha: 'العشاء', sunrise: 'الشروق', sunset: 'الغروب',
    clear_day: 'مشمس', clear_night: 'صافٍ', partly_day: 'غائم جزئيًا', partly_night: 'غائم جزئيًا', mostly: 'غائم في معظمه', cloudy: 'غائم',
    haze_day: 'مغبر', haze_night: 'مغبر', rain: 'مطر', jumuah: 'الجمعة',
    dayNames: ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'],
   
    tomorrowPrayers: 'غدًا',
    afterP: n => `بعد ${n}`, beforeP: n => `قبل ${n}`,
    tomorrowSay: (d, windy) => d === 0 ? `وغدًا مشابه${windy ? ' مع رياح نشطة' : ''}.` : `وغدًا ${d < 0 ? 'أبرد' : 'أدفأ'} بنحو ${digits(Math.abs(d))} درجات${windy ? ' مع رياح نشطة' : ''}.`,
    windSay: o => { let s = `رياح ${DIR_AR[o.from]}${{ light: ' خفيفة', fresh: ' نشطة', strong: ' قوية', '': '' }[o.adj]}`; if (o.to !== null) s += ` تتحول ${DIR_AR[o.to]} ${o.when}`; if (o.dust !== null) s += ` وتثير الغبار${o.dust ? ' ' + o.dust : ''}`; return s + `، وتصل هباتها إلى ${o.gust} كم/س.`; },
    daySay1: (c, t, w) => `${c}، وتبلغ الحرارة ذروتها ${t} قرب ${w}.`, daySay1Late: (c, t) => `${c} بقية اليوم، ونحو ${t} عند المغرب.`,
    nightSay1: (c, t) => `${c} الليلة، وتنخفض الحرارة إلى ${t} عند الفجر.`,
    nightWind: (d, tr, g) => `${tr === 'eases' ? 'وتهدأ' : tr === 'rises' ? 'وتشتد' : 'وتستمر'} الرياح ${DIR_AR[d]} خلال الليل، وتصل هباتها إلى ${g} كم/س.`,
    hlNight: (lo, hi) => `الصغرى ${lo} الليلة<span>·</span>العظمى ${hi} غدًا`,
    tomorrowOn: (d, n) => `غدًا · ${d} ${n} ديسمبر`, legend: 'الأطراف الباهتة: اختلاف التوقعات',
    aqMain: { pm2_5: 'الملوث الرئيسي: الجسيمات الدقيقة (PM2.5)، بمتوسط ٢٤ ساعة.', pm10: 'الملوث الرئيسي: الغبار الخشن (PM10)، بمتوسط ٢٤ ساعة.', no2: 'الملوث الرئيسي: ثاني أكسيد النيتروجين.', o3: 'الملوث الرئيسي: الأوزون.' },
    aqTrend: a => a.length ? `نحو ${a.map(([v, n]) => `${v} عند ${n}`).join(' و')}.` : '', fajrTomorrow: 'فجر الغد', aqDust: w => `ويزداد الغبار ${w}.`,
    nowShort: 'الآن', ugm3: 'ميكروغرام/م³',
    feelsSame: 'قريبة من الحرارة الفعلية.', feelsWind: 'النسيم يجعل الجو أبرد.', feelsDry: 'الهواء الجاف يجعل الجو أبرد.', feelsHumid: 'الرطوبة تجعل الجو أدفأ.', feelsSun: 'الشمس تجعل الجو أدفأ.',
    uvUntil: t => `احمِ نفسك من الشمس حتى ${t}.`, uvFromTo: (a, b) => `احمِ نفسك من الشمس من ${a} إلى ${b}.`, uvTomorrow: (a, b) => `غدًا: احمِ نفسك من ${a} إلى ${b}.`, uvLowAll: 'منخفضة طوال اليوم.',
    dewWord: ['هواء جاف.', 'هواء مريح.', 'رطبة قليلًا.', 'رطبة.', 'رطبة جدًا وخانقة.'],
    gustSay: (n, m, t) => `الهبات ${n} كم/س الآن، وحتى ${m} عند ${t}.`, from: i => FROM_AR[i],
    windLine: (i, t) => `${FROM_AR[i]}${t ? `، وتتحول ${DIR_AR[t.to]} ${t.when}` : ''}`, qiblaLine: 'اتجاه القبلة من دبي',
    sunshineSay2: (a, b) => `${a} من سطوع الشمس في ${b} من النهار.`,
    cloudSay: l => { const ps = [0, 1, 2].filter(j => l[j] >= 15).map(j => `سحب ${LAYER_AR[j]}${l[j] < 50 ? ' رقيقة' : ''}`); if (!ps.length) return 'سماء صافية.'; return ps.join(' و') + (l[2] < 15 ? '، ولا سحب منخفضة.' : '.'); },
    visDust: 'رؤية واضحة مع قليل من الغبار.', visClear: 'رؤية واضحة.', visHaze: 'غبار يحجب الرؤية.', visPoor: 'رؤية ضعيفة: غبار أو ضباب.',
    presSay: (w, d) => w === 'ثابت' ? 'ثابت خلال ٣ ساعات' : `${w} ${d} هكتوباسكال في ٣ ساعات`, lowP: 'منخفض', highP: 'مرتفع',
    seaSay: h => `الموج ${digits(h.toFixed(1))} م${h < 0.5 ? '، هادئ' : ''}.`,
    rainOn: d => `احتمال المطر ${d}`, noRain: 'لا مطر', noRainFor: 'متوقع في الأيام الـ١٥ القادمة', rainLast: v => `${v} ملم في آخر ٢٤ ساعة.`,
    hShort: 'س', mShort: 'د', sunshineOf: dl => `من ${dl} من النهار`,
    disagree: 'التوقعات مختلفة اليوم: قد يتغير الطقس', updated: t => `حُدّث ${t}`,
   
   
    air: 'جودة الهواء', aqiWord: ['جيدة', 'مقبولة', 'غير صحية للفئات الحساسة', 'غير صحية', 'غير صحية جدًا', 'خطرة'],
   
    dust: 'الغبار', feels: 'الإحساس', actual: 'الفعلية',
    uv: 'الأشعة فوق البنفسجية', uvWord: ['منخفضة', 'متوسطة', 'مرتفعة', 'مرتفعة جدًا', 'شديدة'],
    wind: 'الرياح', gusts: 'الهبات', qibla: 'القبلة',
    hum: 'الرطوبة', dew: 'نقطة الندى',
    clouds: 'السحب', high: 'عالية', middle: 'متوسطة', low: 'منخفضة',
    vis: 'مدى الرؤية',
    pres: 'الضغط', rising: 'يرتفع', falling: 'ينخفض', steady: 'ثابت',
    sun: 'الشمس', dayLen: 'النهار ١٠ س ٣٧ د',
    moon: 'القمر', moonPhase: 'محاق', moonHijri: '٢٩ جمادى الآخرة', moonNext: 'البدر في ٢٤ ديسمبر',
    sea: 'البحر',
    rain: 'الأمطار', rainSay: 'لا أمطار متوقعة في الأيام الـ١٥ القادمة.',
    sunshine: 'سطوع الشمس', sunshineSay: 'سحب رقيقة عالية تحجب الشمس أحيانًا.',
    agree: 'التوقعات متفقة لليوم',
    sources: 'التوقعات: نموذج ECMWF ونماذج أخرى عبر Open-Meteo. الهواء: كوبرنيكوس (CAMS). البحر: Open-Meteo Marine.',
    sourcesLink: 'المصادر والإشارات', kmh: 'كم/س', km: 'كم', hPa: 'هكتوباسكال', mm: 'ملم',
    scrubbing: t => `اليوم ${t} · توقعات`, backNow: 'اترك للعودة إلى الآن',
  },
}[AR ? 'ar' : 'en'];

const digits = s => IND ? String(s).replace(/[0-9]/g, d => '٠١٢٣٤٥٦٧٨٩'[d]).replace(/\./g, '٫') : String(s);
const r0 = x => digits(Math.round(x));
// a temperature: in Arabic the degree sign stays after the number (an LTR isolate), as does the percent sign
const T = x => AR ? `\u2066${r0(x)}°\u2069` : `${r0(x)}°`;
const pct = n => AR ? `\u2066${digits(n)}${IND ? '٪' : '%'}\u2069` : `${n}%`;
// written strings carry Arabic-Indic digits; with Western digits chosen they are turned back
const N = t => AR && !IND ? t.replace(/[٠-٩]/g, c => '٠١٢٣٤٥٦٧٨٩'.indexOf(c)).replace(/(\d)٫(\d)/g, '$1.$2') : t;
function hourWord(h) { const hh = ((Math.round(h) % 24) + 24) % 24; return `${digits(hh % 12 === 0 ? 12 : hh % 12)}\u00a0${hh < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM')}`; }
function clock(h, suffix = true) {
  h = ((h % 24) + 24) % 24;
  let hh = Math.floor(h), mm = Math.round((h - hh) * 60); if (mm === 60) { hh++; mm = 0; }
  const ap = hh < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM');
  const h12 = hh % 12 === 0 ? 12 : hh % 12;
  return digits(`${h12}:${String(mm).padStart(2, '0')}`) + (suffix ? `\u00a0${ap}` : '');
}
function hourLabel(h) {
  const hh = ((Math.round(h) % 24) + 24) % 24, ap = hh < 12 ? (AR ? 'ص' : 'AM') : (AR ? 'م' : 'PM');
  return digits(hh % 12 === 0 ? 12 : hh % 12) + (AR ? ' ' : '') + `<tspan font-size="10.5" dx="${AR ? 0 : 1.5}">${ap}</tspan>`;
}
// Sample prayer times for Dubai on 9 December 2026 (the app computes the real ones).
const PRAYERS = [['fajr', 5 + 32 / 60], ['dhuhr', 12 + 13 / 60], ['asr', 15 + 12 / 60], ['maghrib', 17 + 32 / 60], ['isha', 18 + 48 / 60]];
const SUNRISE = 6 + 52 / 60, SUNSET = 17 + 29 / 60, SUNRISE2 = 24 + 6 + 53 / 60, SUNSET2 = 24 + 17 + 29 / 60;
const isDay = h => { const x = ((h % 24) + 24) % 24; return x > SUNRISE && x < SUNSET; };

(([F, A, M, MO, SUN]) => {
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
  // the kind that rules a stretch of hours (the middle of their ranks, rain if any hour rains)
  const RANK = ['clear', 'haze', 'partly', 'mostly', 'cloudy', 'rain'];
  const base = k => k.replace(/_(day|night)$/, '');
  function ruling(h0, h1, night) {
    const ks = []; for (let h = Math.ceil(h0); h <= Math.floor(h1); h++) ks.push(base(kind(h)));
    if (!ks.length) ks.push(base(kind(h0)));
    const b = ks.includes('rain') ? 'rain' : RANK[Math.round(ks.reduce((s, q) => s + RANK.indexOf(q), 0) / ks.length)];
    return ['clear', 'haze', 'partly'].includes(b) ? `${b}_${night ? 'night' : 'day'}` : b;
  }
  const tempNow = at(H.temperature_2m, AT), kNow = kind(AT);
  const MAGHRIB = PRAYERS[3][1], FAJR2 = PRAYERS[0][1] + 24;
  const night = NOW >= MAGHRIB || NOW < PRAYERS[0][1];
  const page = document.getElementById('page');
  let html = '';

  // ---- words made from the data ----
  const dirOf = d => Math.round((((d % 360) + 360) % 360) / 45) % 8;
  const turnDiff = (a, b) => Math.abs(((a - b + 540) % 360) - 180);
  const prayerBefore = h => { let k = null; for (const [n, t] of PRAYERS) if (t <= ((h % 24) + 24) % 24) k = n; return k; };
  const afterP = h => { const k = prayerBefore(h); return k ? W.afterP(W[k]) : W.beforeP(W.fajr); };
  const maxOver = (arr, h0, h1) => { let m = -1e9, mh = h0; for (let h = Math.ceil(h0); h <= h1; h++) if (arr[h] > m) { m = arr[h]; mh = h; } return [m, mh]; };
  const tMaxToday = D.temperature_2m_max[0], tMaxTomorrow = D.temperature_2m_max[1];
  const [windTomorrow] = maxOver(H.wind_speed_10m, 30, 42);
  const dT = Math.round(tMaxTomorrow - tMaxToday);
  const sTomorrow = W.tomorrowSay(Math.abs(dT) < 2 ? 0 : dT, windTomorrow >= 28);
  function findTurn(h0, h1) {   // the hour the wind settles 80 degrees or more away from where it blows now
    const d0 = H.wind_direction_10m[Math.round(h0)];
    for (let h = Math.ceil(h0); h < h1; h++) if (turnDiff(H.wind_direction_10m[h], d0) >= 80 && turnDiff(H.wind_direction_10m[h + 1], d0) >= 80) return { h, to: dirOf(H.wind_direction_10m[Math.min(h + 2, 70)]), when: afterP(h) };
    return null;
  }
  function windSentence(h0, h1) {
    const d0 = H.wind_direction_10m[Math.round(h0)];
    let turn = null;
    for (let h = Math.ceil(h0); h < h1; h++) if (turnDiff(H.wind_direction_10m[h], d0) >= 80 && turnDiff(H.wind_direction_10m[h + 1], d0) >= 80) { turn = h; break; }
    const [gmax] = maxOver(H.wind_gusts_10m, h0, h1), [smax] = maxOver(H.wind_speed_10m, h0, h1);
    let dust = null;
    if (AH.dust[Math.round(h0)] < 60) for (let h = Math.ceil(h0); h <= h1; h++) if (AH.dust[h] >= 60) { dust = h; break; }
    return W.windSay({ from: dirOf(d0), to: turn !== null ? dirOf(H.wind_direction_10m[Math.min(turn + 2, 70)]) : null, when: turn !== null ? afterP(turn) : '',
      adj: smax < 12 ? 'light' : smax >= 39 ? 'strong' : smax >= 29 ? 'fresh' : '', dust: dust !== null ? (turn !== null && afterP(dust) === afterP(turn) ? '' : afterP(dust)) : null, gust: r0(gmax) });
  }
  let summary;
  if (!night) {
    const cond = ruling(NOW, SUNSET, false);
    const [tPeak, hPeak] = maxOver(H.temperature_2m, 0, 23);
    const near = PRAYERS.find(([, t]) => Math.abs(t - hPeak) <= 1.2);
    const s1 = hPeak > NOW ? W.daySay1(W[cond], T(tPeak), near ? W[near[0]] : hourWord(hPeak)) : W.daySay1Late(W[cond], T(at(H.temperature_2m, MAGHRIB)));
    summary = [s1, windSentence(NOW, 23), sTomorrow].join(' ');
  } else {
    const end = NOW < PRAYERS[0][1] ? PRAYERS[0][1] : FAJR2;
    const cond = ruling(NOW, end, true);
    const s0 = H.wind_speed_10m[Math.round(NOW)], s1 = at(H.wind_speed_10m, end), [gmax] = maxOver(H.wind_gusts_10m, NOW, end);
    const trend = s1 < s0 * 0.7 ? 'eases' : s1 > s0 * 1.3 ? 'rises' : 'stays';
    summary = [W.nightSay1(W[cond], T(at(H.temperature_2m, end))), W.nightWind(dirOf(H.wind_direction_10m[Math.round(NOW)]), trend, r0(gmax)), sTomorrow].join(' ');
  }

  // ---- the hero: place, temperature, the sky in words, the day's range ----
  const navSign = `<svg width="15" height="15" viewBox="0 0 16 16" style="transform:scaleX(${AR ? -1 : 1})"><path d="M14.5 1.5 1.8 7.1c-.6.3-.5 1.1.1 1.3l5 1.5 1.6 5c.2.6 1 .7 1.3.1z" fill="#fff"/></svg>`;
  let lowTonight = 1e9; for (let h = Math.ceil(NOW); h <= FAJR2 + 1; h++) lowTonight = Math.min(lowTonight, H.temperature_2m[h]);
  const range = night && !SCRUB ? W.hlNight(T(lowTonight), T(tMaxTomorrow)) : `${W.H} ${T(tMaxToday)}<span>·</span>${W.L} ${T(D.temperature_2m_min[0])}`;
  html += `<div class="hero">
    <div class="place">${navSign}${W.place}</div>
    <div class="temp"><span class="num">${r0(tempNow)}<span class="deg">°</span></span></div>
    <div class="cond">${W[kNow]}</div>
    <div class="hl">${range}</div>
    ${SCRUB ? `<div class="when"><svg width="14" height="14" viewBox="0 0 14 14"><circle cx="7" cy="7" r="5.6" fill="none" stroke="#E8CB8E" stroke-width="1.6"/><path d="M7 3.8V7l2.2 1.4" fill="none" stroke="#E8CB8E" stroke-width="1.6" stroke-linecap="round"/></svg>${W.scrubbing(clock(AT))}</div><div class="whenHint">${W.backNow}</div>` : ''}
  </div>`;

  // ---- the day in prayers ----
  const rolled = NOW >= PRAYERS[4][1] + 1;   // an hour after Isha the card shows tomorrow's prayers
  const DAY = rolled ? 24 : 0;
  const curIdx = rolled ? -1 : PRAYERS.reduce((c, p, i) => p[1] <= NOW ? i : c, -1);
  const nextIdx = rolled ? 0 : PRAYERS.findIndex(p => p[1] > NOW);
  const PT = PRAYERS.map(([k, t]) => [k, t + DAY]);
  const showRain = PT.some(([, t]) => H.precipitation_probability[Math.round(t)] >= 20);
  const showWind = !showRain && PT.some(([, t]) => at(H.wind_speed_10m, t) >= 25);
  let pr = '';
  PT.forEach(([k, t], i) => {
    const temp = at(H.temperature_2m, t), ws = at(H.wind_speed_10m, t), pp = H.precipitation_probability[Math.round(t)];
    let extra = '';
    if (showRain) extra = `<span style="color:#9FD0FF;font-weight:600">${pct(pp)}</span>`;
    else if (showWind) extra = `<svg width="13" height="13" viewBox="0 0 32 32">${SIGNS.wind()}</svg>${r0(ws)}`;
    const over = !rolled && (i < curIdx || (i === 0 && curIdx === 0 && NOW > SUNRISE));
    const isCur = !rolled && i === curIdx && !over;
    const cls = i === nextIdx ? 'next' : over ? 'past' : isCur ? 'cur' : '';
    pr += `<div class="pr ${cls}"><div class="n">${W[k]}</div><div class="t">${clock(t % 24)}</div><div class="s">${sign(kind(t), 30)}</div><div class="v">${T(temp)}</div>${extra ? `<div class="x">${extra}</div>` : ''}${isCur ? `<div class="c">${W.now}</div>` : ''}</div>`;
  });
  const tmrw = new Date(D.time[1] + 'T12:00:00Z');
  html += `<div class="card"><div class="summary">${summary}</div><div class="sep"></div>${rolled ? `<div class="label" style="margin:14px 0 0">${calSign()}${W.tomorrowOn(W.dayNames[tmrw.getUTCDay()], digits(tmrw.getUTCDate()))}</div>` : ''}<div class="prayers">${pr}</div></div>`;

  // ---- the hours: an hour every 56 px; the prayers and the Sun's rising and setting between them at their minute ----
  const items = [];
  const start = Math.floor(NOW);
  items.push({ h: NOW, type: 'now' });
  for (let h = start + 1; h <= start + 36; h++) items.push({ h, type: 'hour' });
  const prayerMarks = [], sunMarks = [];
  for (const day of [0, 24]) for (const [k, t] of PRAYERS) prayerMarks.push({ h: t + day, type: 'prayer', k });
  for (const [k, h] of [['sunrise', SUNRISE], ['sunset', SUNSET], ['sunrise', SUNRISE2], ['sunset', SUNSET2]]) sunMarks.push({ h, type: 'sun', k });
  // a rising or setting within 15 minutes of a prayer shares its column (sunset and Maghrib are minutes apart)
  for (const s of sunMarks) { const p = prayerMarks.find(q => Math.abs(q.h - s.h) <= 0.25); if (p) p.sun = s; else prayerMarks.push(s); }
  for (const m of prayerMarks) if (m.h > NOW + 0.05 && m.h < start + 36) items.push(m);
  items.sort((a, b) => a.h - b.h);
  const COL = 56;
  const k0 = SCRUB ? Math.max(0, items.findIndex(it => it.h >= AT) - 2) : 0, vis7 = items.slice(k0, k0 + 7);
  const hasRain = vis7.some(it => it.type === 'hour' && H.precipitation_probability[Math.round(it.h)] >= 20);
  const hasSub = vis7.some(it => it.type === 'prayer' && it.sun);
  const tv = items.map(i => at(H.temperature_2m, i.h)), tmin = Math.min(...tv), tmax = Math.max(...tv), span = Math.max(tmax - tmin, 8);
  const ty = t => 111 - (t - (tmin + tmax) / 2) / span * 40;
  const HH = hasRain || hasSub ? 150 : 132, SUBY = HH - 4;
  const subLabels = [];
  let x = 8; const pts = [];
  let svg = '';
  for (const it of items) {
    const cx = x + COL / 2, t = at(H.temperature_2m, it.h), y = ty(t);
    if (it.type === 'prayer') {
      svg += `<line x1="${cx}" y1="50" x2="${cx}" y2="${HH - (hasSub || hasRain ? 18 : 4)}" stroke="#E3C27E" stroke-opacity="0.5" stroke-width="1" stroke-dasharray="2 3"/>`;
      svg += `<rect x="${cx - 27}" y="9" width="54" height="40" rx="10" fill="rgba(227,194,126,0.12)"/>`;
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="#E8CB8E" font-size="12.5" font-weight="600">${W[it.k]}</text>`;
      svg += `<text x="${cx}" y="42" text-anchor="middle" fill="#E8CB8E" font-size="11.5" font-weight="500">${clock(it.h % 24, false)}</text>`;
      if (it.sun) {
        svg += `<g transform="translate(${cx - 12},52) scale(0.75)">${DEFS}${SIGNS[it.sun.k]()}</g>`;
        subLabels.push([cx, `<text x="${cx}" y="${SUBY}" text-anchor="middle" fill="rgba(255,255,255,0.72)" font-size="10.5" font-weight="500">${W[it.sun.k]} ${clock(it.sun.h % 24, false)}</text>`]);
      }
      svg += `<circle cx="${cx}" cy="${y}" r="4" fill="#E3C27E" stroke="rgba(14,20,34,0.7)" stroke-width="1.5"/>`;
    } else if (it.type === 'sun') {
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="rgba(255,255,255,0.9)" font-size="12.5" font-weight="600">${W[it.k]}</text>`;
      svg += `<text x="${cx}" y="42" text-anchor="middle" fill="rgba(255,255,255,0.72)" font-size="11.5" font-weight="500">${clock(it.h % 24, false)}</text>`;
      svg += `<g transform="translate(${cx - 12},52) scale(0.75)">${DEFS}${SIGNS[it.k]()}</g>`;
    } else {
      const label = it.type === 'now' ? `<tspan font-weight="700">${W.now}</tspan>` : hourLabel(it.h % 24);
      svg += `<text x="${cx}" y="26" text-anchor="middle" fill="#fff" font-size="13.5" font-weight="500">${label}</text>`;
      svg += `<g transform="translate(${cx - 13},36) scale(0.8125)">${DEFS}${SIGNS[kind(it.h)]()}</g>`;
      svg += `<text x="${cx}" y="${y - 10}" text-anchor="middle" fill="#fff" font-size="16.5" font-weight="500">${T(t)}</text>`;
      const pp = H.precipitation_probability[Math.round(it.h)];
      if (pp >= 20) svg += `<text x="${cx}" y="${SUBY}" text-anchor="middle" fill="#9FD0FF" font-size="11.5" font-weight="600">${pct(pp)}</text>`;
    }
    pts.push([cx, y, it]);
    x += COL;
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
  // the cursor stands at the exact moment dragged to, between the columns, under the signs and words, with its own time
  const j1 = Math.max(1, pts.findIndex(p => p[2].h >= AT)), q0 = pts[j1 - 1], q1 = pts[j1], qf = (AT - q0[2].h) / (q1[2].h - q0[2].h);
  const cxAt = q0[0] + (q1[0] - q0[0]) * qf, cyAt = q0[1] + (q1[1] - q0[1]) * qf, CX = 120;
  const shift = SCRUB ? -(cxAt - CX) : 0;
  for (const [sx, t] of subLabels) if (!SCRUB || Math.abs(sx - cxAt) > 36) svg += t;
  const cursorUnder = SCRUB ? `<line x1="${CX}" y1="52" x2="${CX}" y2="${HH - 20}" stroke="#E3C27E" stroke-width="2" stroke-linecap="round"/>` : '';
  const cursor = SCRUB ? `<circle cx="${CX}" cy="${cyAt}" r="6" fill="#E3C27E" stroke="#fff" stroke-width="2"/><rect x="${CX - 25}" y="${HH - 20}" width="50" height="19" rx="9.5" fill="#E3C27E"/><text x="${CX}" y="${HH - 6.5}" text-anchor="middle" fill="#121826" font-size="11.5" font-weight="700">${clock(AT, false)}</text>` : '';
  const flip = AR ? `transform="translate(380,0) scale(-1,1)"` : '';
  // In Arabic the hours run right to left; the text stays upright (it is drawn unmirrored on mirrored positions).
  let hoursSvg = `${cursorUnder}<g transform="translate(${shift},0)">${svg}${line}</g>${cursor}`;
  if (AR) hoursSvg = hoursSvg.replace(/<text x="([\d.]+)"/g, (m, xx) => `<text transform="translate(${2 * xx},0) scale(-1,1)" x="${xx}"`);
  html += `<div class="card"><div class="label">${clockSign()}${W.hours}</div>
    <div class="hours"><svg width="380" height="${HH}" viewBox="0 0 380 ${HH}"><g ${flip}>${hoursSvg}</g></svg></div></div>`;

  // ---- fifteen days ----
  const MK = Object.keys(MO.daily).filter(k => k !== 'time');
  const all = [];
  for (let i = 0; i < 15; i++) all.push(D.temperature_2m_min[i], D.temperature_2m_max[i]);
  const gmin = Math.floor(Math.min(...all)) - 1, gmax = Math.ceil(Math.max(...all)) + 1;
  const pos = t => (t - gmin) / (gmax - gmin) * 100;
  let days = '', rainNext = null;
  for (let i = 0; i < 15; i++) {
    const date = new Date(D.time[i] + 'T12:00:00Z'), wd = date.getUTCDay();
    const name = i === 0 ? W.today : W.dayNames[wd];
    const lo = D.temperature_2m_min[i], hi = D.temperature_2m_max[i];
    const mins = MK.filter(k => k.includes('min')).map(k => MO.daily[k][i]).filter(v => v != null);
    const maxs = MK.filter(k => k.includes('max')).map(k => MO.daily[k][i]).filter(v => v != null);
    const ulo = Math.min(lo, ...mins), uhi = Math.max(hi, ...maxs);
    const k = ruling(i * 24 + 9, i * 24 + 15, false);
    const pp = D.precipitation_probability_max[i];
    if (rainNext === null && pp >= 30) rainNext = [name, pp];
    const side = AR ? 'right' : 'left';
    const grad = `linear-gradient(to ${AR ? 'left' : 'right'}, ${tcol(lo)}, ${tcol(hi)})`;
    const gap = 1.2;   // the pale ends stand 1 px off the sure part
    days += `<div class="day"><div class="dn">${name}${wd === 5 ? `<small>${W.jumuah}</small>` : ''}</div>
      <div class="ds">${sign(k, 26)}</div><div class="rp">${pp >= 20 ? pct(pp) : ''}</div>
      <div class="lo">${T(lo)}</div>
      <div class="bar">${pos(lo) - pos(ulo) > gap + 0.5 ? `<div class="u" style="${side}:${pos(ulo)}%;width:${pos(lo) - pos(ulo) - gap}%;background:${tcol(lo)}"></div>` : ''}
        ${pos(uhi) - pos(hi) > gap + 0.5 ? `<div class="u" style="${side}:${pos(hi) + gap}%;width:${pos(uhi) - pos(hi) - gap}%;background:${tcol(hi)}"></div>` : ''}
        <div class="r" style="${side}:${pos(lo)}%;width:${pos(hi) - pos(lo)}%;background:${grad}"></div>
        ${i === 0 ? `<div class="now" style="${side}:${pos(tempNow)}%"></div>` : ''}</div>
      <div class="hi">${T(hi)}</div></div>`;
  }
  html += `<div class="card"><div class="label">${calSign()}${W.days}<span class="legend"><i></i>${W.legend}</span></div><div style="margin-top:4px">${days}</div></div>`;

  // ---- air and dust ----
  const ai = Math.round(AT), aqi = AH.us_aqi[ai], dust = AH.dust[ai];
  const band = aqi <= 50 ? 0 : aqi <= 100 ? 1 : aqi <= 150 ? 2 : aqi <= 200 ? 3 : aqi <= 300 ? 4 : 5;
  const subs = { pm2_5: AH.us_aqi_pm2_5[ai], pm10: AH.us_aqi_pm10[ai], no2: AH.us_aqi_nitrogen_dioxide[ai], o3: AH.us_aqi_ozone[ai] };
  const main = Object.entries(subs).sort((a, b) => b[1] - a[1])[0][0];
  const aqLater = [[MAGHRIB, W.maghrib], [FAJR2, W.fajrTomorrow]].filter(([h]) => h > AT).map(([h, n]) => [AH.us_aqi[Math.round(h)], n]);
  let dustRise = null; if (dust < 60) for (let h = ai + 1; h <= ai + 14; h++) if (AH.dust[h] >= 60) { dustRise = h; break; }
  html += `<div class="card"><div class="label">${leafSign()}${W.air}</div>
    <div class="big" style="font-size:30px">${digits(aqi)}<small style="font-size:16px">${W.aqiWord[band]}</small></div>
    <div class="aqbar"><i style="left:${Math.min(98, aqi / 300 * 100)}%"></i></div>
    <div class="say" style="margin-top:9px">${W.aqMain[main]} ${W.aqTrend(aqLater.map(([v, n]) => [digits(v), n]))}${dustRise !== null ? ' ' + W.aqDust(afterP(dustRise)) : ''}</div>
    <div class="kv"><span class="now">${W.nowShort}</span><span>${W.dust} <b>${digits(Math.round(dust))}</b></span><span>PM2.5 <b>${digits(Math.round(AH.pm2_5[ai]))}</b></span><span>PM10 <b>${digits(Math.round(AH.pm10[ai]))}</b></span><span class="u">${W.ugm3}</span></div></div>`;

  // ---- the tiles ----
  const i0 = Math.round(AT);
  const feels = at(H.apparent_temperature, AT), uv = at(H.uv_index, AT), ws = at(H.wind_speed_10m, AT), wg = at(H.wind_gusts_10m, AT), wd = H.wind_direction_10m[i0];
  const rh = at(H.relative_humidity_2m, AT), dp = at(H.dew_point_2m, AT), vis = H.visibility[i0] / 1000, p = at(H.pressure_msl, AT), pPast = at(H.pressure_msl, Math.max(0, AT - 3));
  const uvR = Math.round(uv), uvBand = uvR < 3 ? 0 : uvR < 6 ? 1 : uvR < 8 ? 2 : uvR < 11 ? 3 : 4;
  // when the UV is 3 or more: today's window, or tomorrow's once today's has passed
  const uvWin = off => { const hs = []; for (let h = off; h < off + 24; h++) if (H.uv_index[h] >= 3) hs.push(h); return hs.length ? [hs[0], hs[hs.length - 1] + 1] : null; };
  const wToday = uvWin(0), wTomorrow = uvWin(24);
  const uvSay = wToday && AT < wToday[1] ? (AT >= wToday[0] ? W.uvUntil(hourWord(wToday[1])) : W.uvFromTo(hourWord(wToday[0]), hourWord(wToday[1])))
    : wTomorrow ? W.uvTomorrow(hourWord(wTomorrow[0] % 24), hourWord(wTomorrow[1] % 24)) : W.uvLowAll;
  const fd = feels - tempNow;
  const feelsSay = Math.abs(fd) < 1.5 ? W.feelsSame : fd < 0 ? (ws >= 15 ? W.feelsWind : W.feelsDry) : (rh >= 50 ? W.feelsHumid : W.feelsSun);
  const humSay = W.dewWord[dp < 10 ? 0 : dp < 16 ? 1 : dp < 20 ? 2 : dp < 24 ? 3 : 4];
  const [gMax, gMaxH] = maxOver(H.wind_gusts_10m, AT, night ? FAJR2 : 23);
  const layers = [H.cloud_cover_high[i0], H.cloud_cover_mid[i0], H.cloud_cover_low[i0]];
  const visSay = vis >= 20 ? (dust >= 25 ? W.visDust : W.visClear) : vis >= 10 ? W.visHaze : W.visPoor;
  const pd = p - pPast, trend = pd > 0.5 ? 'rising' : pd < -0.5 ? 'falling' : 'steady';
  let tiles = '';
  const windCard = `<div class="card wide"><div class="label">${windMini()}${W.wind}</div>${windBody(wd, ws, wg)}</div>`;
  tiles += tile(W.feels, thermoSign(), `<div class="big">${T(feels)}</div><div class="mid sub">${W.actual} ${T(tempNow)}</div>`, feelsSay);
  tiles += tile(W.uv, sunMini(), `<div class="big">${r0(uv)}<small>${W.uvWord[uvBand]}</small></div><div class="uvbar"><i style="${AR ? 'right' : 'left'}:${uv / 11 * 100}%"></i></div>`, uvSay);
  tiles += windCard;
  tiles += tile(W.hum, dropSign(), `<div class="big">${pct(Math.round(rh))}</div><div class="mid sub">${W.dew} ${T(dp)}</div>`, humSay);
  tiles += tile(W.clouds, cloudMini(), `<div class="layers">${['high', 'middle', 'low'].map((k, j) => `<div class="row"><span>${W[k]}</span><div class="track"><div class="fill" style="width:${Math.max(3, layers[j])}%"></div></div><span class="pc">${pct(layers[j])}</span></div>`).join('')}</div>`, W.cloudSay(layers));
  tiles += tile(W.vis, eyeSign(), `<div class="big">${r0(vis)}<small>${W.km}</small></div>`, visSay);
  tiles += tile(W.pres, gaugeSign(), gauge(p), `${trend === 'rising' ? '↑' : trend === 'falling' ? '↓' : '→'} ${W.presSay(W[trend], digits(Math.abs(pd).toFixed(1)))}`);
  const sh = SUN.daily.sunshine_duration[0] / 3600, dl = SUN.daily.daylight_duration[0] / 3600;
  tiles += tile(W.sun, sunsetMini(), sunArc(), W.sunshineSay2(hm(sh), hm(dl)));
  tiles += tile(W.moon, moonMini(), moonTile(), W.moonNext, true);
  tiles += tile(W.sea, waveSign(), `<div class="big">${T(M.current.sea_surface_temperature)}</div>${waves()}`, W.seaSay(M.current.wave_height));
  tiles += tile(W.rain, rainSign(), rainNext ? `<div class="big">${pct(rainNext[1])}</div><div class="mid sub">${W.rainOn(rainNext[0])}</div>` : `<div class="big" style="font-size:26px">${W.noRain}</div><div class="mid sub">${W.noRainFor}</div>`, W.rainLast(digits(0)));
  html += `<div class="grid">${tiles}</div>`;

  // ---- sources and how sure ----
  const todayMax = MK.filter(k => k.includes('max')).map(k => MO.daily[k][0]).filter(v => v != null), spr = Math.max(...todayMax) - Math.min(...todayMax);
  html += `<div class="sources"><div class="agree"><i style="background:${spr <= 2.5 ? '#7BD88F' : '#F2C14E'}"></i>${spr <= 2.5 ? W.agree : W.disagree}</div><div style="margin-top:6px">${W.sources}</div><div style="margin-top:4px">${W.updated(clock(NOW - 2 / 60))} · <a>${W.sourcesLink} ›</a></div></div>`;
  page.innerHTML = N(html);

  // the top bar: back, and the compact title once the hero has scrolled away
  document.getElementById('back').innerHTML = `<svg width="20" height="20" viewBox="0 0 20 20" style="transform:scaleX(${AR ? -1 : 1})"><path d="M12.5 4 6.5 10l6 6" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
  document.getElementById('compact').innerHTML = N(`${W.place} · <b>${T(tempNow)}</b> ${W[kNow]}`);
  document.getElementById('clock').textContent = clockPlain(NOW);
  const sc = +(Q.get('scroll') || 0);
  if (sc > 0) {   // (headless shots: the page is moved, not scrolled, so the fixed sky and the glass render alike)
    document.body.style.height = '915px'; document.body.style.overflow = 'hidden';
    page.style.transform = `translateY(${-sc}px)`; if (sc > 230) document.getElementById('topbar').classList.add('condensed'); }
  document.body.dataset.ready = '1';

  // ---- pieces ----
  function tile(label, icon, body, say, opens) { return `<div class="card"><div class="label">${icon}${label}${opens ? `<span class="chev">${AR ? '‹' : '›'}</span>` : ''}</div>${body}${say ? `<div class="say">${say}</div>` : ''}</div>`; }
  function hm(h, small) { const hh = Math.floor(h), mm = Math.round((h - hh) * 60); return small ? `${digits(hh)}<small>${W.hShort}</small> ${digits(mm)}<small>${W.mShort}</small>` : `${digits(hh)} ${W.hShort} ${digits(mm)} ${W.mShort}`; }
  function windBody(dir, speed, gust) {
    const R = 44, cx = 56, cy = 56, L = AR ? ['ش', 'ق', 'ج', 'غ'] : ['N', 'E', 'S', 'W'], P = (r, deg) => [cx + r * Math.cos((deg - 90) * Math.PI / 180), cy + r * Math.sin((deg - 90) * Math.PI / 180)];
    let s = `<svg width="112" height="112" viewBox="0 0 112 112" style="flex:none">`;
    for (let a = 0; a < 360; a += 5) {
      const [x1, y1] = P(R, a), [x2, y2] = P(a % 90 === 0 ? R - 7 : a % 30 === 0 ? R - 5 : R - 3, a);
      s += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="rgba(255,255,255,${a % 90 === 0 ? 0.85 : a % 30 === 0 ? 0.55 : 0.25})" stroke-width="${a % 90 === 0 ? 1.7 : 1}"/>`;
    }
    [0, 90, 180, 270].forEach((a, j) => { const [x, y] = P(R - 15, a); s += `<text x="${x}" y="${y + 4}" text-anchor="middle" font-size="11" font-weight="600" fill="rgba(255,255,255,0.62)" font-family="Plex">${L[j]}</text>`; });
    const [qx, qy] = P(R + 1, 258.3);   // the Qibla's bearing from Dubai, a gold diamond on the rim
    s += `<rect x="${qx - 4.2}" y="${qy - 4.2}" width="8.4" height="8.4" fill="#E3C27E" stroke="rgba(14,20,34,0.85)" stroke-width="1.2" transform="rotate(45 ${qx} ${qy})"/>`;
    const to = dir + 180, [tx, ty] = P(R - 6, dir), [hx, hy] = P(R - 2, to), [bx, by] = P(R - 13, to), n = [Math.cos(to * Math.PI / 180), Math.sin(to * Math.PI / 180)];
    s += `<line x1="${tx}" y1="${ty}" x2="${bx}" y2="${by}" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/><circle cx="${tx}" cy="${ty}" r="3.2" fill="rgba(14,20,34,0.6)" stroke="#fff" stroke-width="2"/>`;
    s += `<path d="M ${hx} ${hy} L ${bx + 5.5 * n[0]} ${by + 5.5 * n[1]} L ${bx - 5.5 * n[0]} ${by - 5.5 * n[1]} Z" fill="#fff" stroke="#fff" stroke-width="1.2" stroke-linejoin="round"/></svg>`;
    return `<div style="display:flex;align-items:center;gap:16px;margin-top:8px">${s}<div style="min-width:0">
      <div class="big" style="margin-top:0">${r0(speed)}<small>${W.kmh}</small></div>
      <div class="mid sub" style="margin-top:4px;line-height:1.4">${W.windLine(dirOf(dir), findTurn(AT, night ? FAJR2 : 23))}</div>
      <div style="font-size:13.5px;margin-top:6px;line-height:1.4">${W.gustSay(r0(gust), r0(gMax), hourWord(gMaxH % 24))}</div>
      <div style="font-size:12.5px;color:var(--t2);margin-top:6px"><span style="color:var(--goldText)">◆</span> ${W.qiblaLine}</div></div></div>`;
  }
  function gauge(p) {
    const t = Math.min(1, Math.max(0, (p - 990) / 50)), a0 = Math.PI * 0.8, a1 = Math.PI * 2.2, a = a0 + (a1 - a0) * t, cx = 74, cy = 54, R = 40;
    let s = `<svg width="148" height="98" viewBox="0 0 148 98" style="margin:4px auto 0;display:block">`;
    for (let k = 0; k <= 40; k++) { const b = a0 + (a1 - a0) * k / 40; s += `<line x1="${cx + R * Math.cos(b)}" y1="${cy + R * Math.sin(b)}" x2="${cx + (R - (k % 5 ? 4 : 7)) * Math.cos(b)}" y2="${cy + (R - (k % 5 ? 4 : 7)) * Math.sin(b)}" stroke="rgba(255,255,255,${k % 5 ? 0.3 : 0.6})" stroke-width="1.2"/>`; }
    s += `<line x1="${cx + (R - 12) * Math.cos(a)}" y1="${cy + (R - 12) * Math.sin(a)}" x2="${cx + (R + 2) * Math.cos(a)}" y2="${cy + (R + 2) * Math.sin(a)}" stroke="#fff" stroke-width="3" stroke-linecap="round"/>`;
    const lo = [cx + (R + 2) * Math.cos(a0), cy + (R + 2) * Math.sin(a0)], hi = [cx + (R + 2) * Math.cos(a1), cy + (R + 2) * Math.sin(a1)];
    s += `<text x="${lo[0] - 2}" y="${lo[1] + 12}" text-anchor="middle" font-size="9" fill="rgba(255,255,255,0.6)" font-family="Plex">${W.lowP}</text><text x="${hi[0] + 2}" y="${hi[1] + 12}" text-anchor="middle" font-size="9" fill="rgba(255,255,255,0.6)" font-family="Plex">${W.highP}</text>`;
    s += `<text x="${cx}" y="${cy + 2}" text-anchor="middle" font-size="20" font-weight="500" fill="#fff" font-family="Plex">${r0(p)}</text><text x="${cx}" y="${cy + 16}" text-anchor="middle" font-size="10" fill="rgba(255,255,255,0.7)" font-family="Plex">${W.hPa}</text></svg>`;
    return s;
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
  function sunshineSign() { return ic('<circle cx="8" cy="8.5" r="3.9"/><path d="M8 6.6v2l1.3.9M8 1.3v1.5M2.6 3.5l1 1M13.4 3.5l-1 1M1.3 8.5h1.5M13.2 8.5h1.5"/>'); }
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
})(['forecast', 'air', 'marine', 'models', 'sun'].map(n => window.DATA[n]));
