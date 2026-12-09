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
// ---- words added for the second design (research-led: Samsung's order, Apple's craft, the prayers as the spine) ----
Object.assign(W, AR ? {
  feelsLike: t => `الإحساس ${t}`, nextIn: (p, d) => `${p} بعد ${d}`, dur: (h, m) => h ? `${digits(h)} س ${digits(m)} د` : `${digits(m)} د`,
  prayerDay: 'اليوم في الصلوات', prayerDayTomorrow: d => `غدًا في الصلوات · ${d}`,
  hourly: 'التوقعات بالساعة', modes: ['الأجواء', 'المطر', 'الرياح'], days15: 'توقعات ١٥ يومًا',
  reliab: ['توقعات موثوقة: من المستبعد جدًا أن تتغير', 'موثوقة إلى حد ما: من المستبعد أن تتغير', 'متوسطة الثقة: قد تتغير', 'غير مؤكدة نسبيًا: يرجح أن تتغير', 'غير مؤكدة: يرجح جدًا أن تتغير'],
  rainDry: (r, d) => `المطر ${r} · الجفاف ${d}`, bandNote: 'المظلل: المدى المرجح للحرارة',
  dustTitle: 'توقع الغبار', forecastTag: 'توقع', dustWord: 'غبار',
  dustBody: (a, b, w, v) => `غبار في الأجواء من نحو ${a} حتى ${b}.${w ? ` قد تصل جودة الهواء إلى «${w}».` : ''} ويُتوقع أن يبقى مدى الرؤية فوق ${v} كم.`, dustBodyNow: (a, b, w, v) => `غبار في الأجواء الآن حتى نحو ${b}.${w ? ` قد تصل جودة الهواء إلى «${w}».` : ''} ويُتوقع أن يبقى مدى الرؤية فوق ${v} كم.`, reliabShort: ['توقعات موثوقة', 'موثوقة إلى حد ما', 'متوسطة الثقة', 'غير مؤكدة نسبيًا', 'غير مؤكدة'],
  legend15: 'الأطراف الباهتة: المدى المحتمل', illum: p => `الإضاءة ${p}`, moonNextShort: 'البدر ٢٤ ديسمبر',
  uvM: n => `الأشعة ${n}`, condensed: (t, p, c) => `${t} · ${p} ${c}`, nowCap: 'الآن',
  sources2: 'التوقعات: ECMWF ونماذج أخرى عبر Open-Meteo، والمدى المرجح من ٥١ تشغيلًا لنموذج ECMWF. الهواء: كوبرنيكوس (CAMS). البحر: Open-Meteo Marine.',
  places: 'دبي', visClearW: 'واضحة', visHazeW: 'غبار خفيف', aqiNowRow: 'الآن',
  dayNight: 'نهارًا / ليلًا', windFrom: 'الاتجاه', strongest: 'الأقوى اليوم',
} : {
  feelsLike: t => `Feels like ${t}`, nextIn: (p, d) => `${p} in ${d}`, dur: (h, m) => h ? `${h} h ${m} min` : `${m} min`,
  prayerDay: 'Today in prayers', prayerDayTomorrow: d => `Tomorrow in prayers · ${d}`,
  hourly: 'Hourly forecast', modes: ['Sky', 'Rain', 'Wind'], days15: '15-day forecast',
  reliab: ['Reliable forecast: very unlikely to change', 'Fairly reliable: unlikely to change', 'Moderately sure: may change', 'Fairly uncertain: likely to change', 'Uncertain: very likely to change'],
  rainDry: (r, d) => `Rain ${r} · Dry ${d}`, bandNote: 'Shaded: the likely range',
  dustTitle: 'Dust forecast', forecastTag: 'Forecast', dustWord: 'Dust',
  dustBody: (a, b, w, v) => `Dust in the air from about ${a} to ${b}.${w ? ` Air quality may reach “${w}”.` : ''} Visibility should stay above ${v} km.`, dustBodyNow: (a, b, w, v) => `Dust in the air now, until about ${b}.${w ? ` Air quality may reach “${w}”.` : ''} Visibility should stay above ${v} km.`, reliabShort: ['Reliable forecast', 'Fairly reliable', 'Moderately sure', 'Fairly uncertain', 'Uncertain'],
  legend15: 'Faint ends: how far it could go', illum: p => `Illumination ${p}`, moonNextShort: 'Full moon 24 Dec',
  uvM: n => `UV ${n}`, condensed: (t, p, c) => `${t} · ${p} ${c}`, nowCap: 'Now',
  sources2: "Forecast: ECMWF and other models through Open-Meteo; likely ranges from ECMWF's 51-run ensemble. Air: Copernicus (CAMS). Sea: Open-Meteo Marine.",
  places: 'Dubai', visClearW: 'Clear', visHazeW: 'Light dust', aqiNowRow: 'Now',
  dayNight: 'Day / night', windFrom: 'Direction', strongest: 'Strongest today',
});

// ---- one fixed heat scale for the Gulf, built in OKLCH: the same temperature is the same colour everywhere ----
const HEAT = [[5, 0.56, 0.14, 262], [10, 0.62, 0.14, 255], [15, 0.72, 0.12, 238], [20, 0.82, 0.05, 222], [22.5, 0.845, 0.015, 150],
  [25, 0.86, 0.10, 92], [30, 0.81, 0.15, 72], [35, 0.75, 0.17, 52], [40, 0.69, 0.19, 36], [45, 0.63, 0.20, 20], [48, 0.60, 0.20, 352]];
function oklch(L, C, h) {
  const a = C * Math.cos(h * Math.PI / 180), b = C * Math.sin(h * Math.PI / 180);
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3, m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3, s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3;
  const lin = [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s];
  return lin.map(x => { x = Math.min(1, Math.max(0, x)); return Math.round(255 * (x <= 0.0031308 ? 12.92 * x : 1.055 * x ** (1 / 2.4) - 0.055)); });
}
function heat(t) {
  t = Math.min(48, Math.max(5, t));
  let i = 0; while (i < HEAT.length - 2 && t > HEAT[i + 1][0]) i++;
  const [t0, L0, C0, h0] = HEAT[i], [t1, L1, C1, h1] = HEAT[i + 1], f = (t - t0) / (t1 - t0);
  let dh = h1 - h0; if (dh > 180) dh -= 360; if (dh < -180) dh += 360;
  return `rgb(${oklch(L0 + (L1 - L0) * f, C0 + (C1 - C0) * f, h0 + dh * f).join(',')})`;
}

(([F, A, M, MO, SUN, ENS]) => {
  const H = F.hourly, D = F.daily, AH = A.hourly, EH = ENS.hourly;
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
  const RANK = ['clear', 'haze', 'partly', 'mostly', 'cloudy', 'rain'];
  const base = k => k.replace(/_(day|night)$/, '');
  function ruling(h0, h1, night) {
    const ks = []; for (let h = Math.ceil(h0); h <= Math.floor(h1); h++) ks.push(base(kind(h)));
    if (!ks.length) ks.push(base(kind(h0)));
    const b = ks.includes('rain') ? 'rain' : RANK[Math.round(ks.reduce((s, q) => s + RANK.indexOf(q), 0) / ks.length)];
    return ['clear', 'haze', 'partly'].includes(b) ? `${b}_${night ? 'night' : 'day'}` : b;
  }
  // the ensemble: 51 runs of ECMWF. Its spread gives the likely range; its runs that rain give the chance of rain.
  const memT = Object.keys(EH).filter(k => k.startsWith('temperature_2m')), memP = Object.keys(EH).filter(k => k.startsWith('precipitation'));
  const qtl = (arr, p) => { const s = [...arr].sort((a, b) => a - b), i = (s.length - 1) * p, lo = Math.floor(i); return s[lo] + (s[Math.ceil(i)] - s[lo]) * (i - lo); };
  const bandAt = h => { const i = Math.round(h), v = memT.map(k => EH[k][i]), md = qtl(v, 0.5); return [qtl(v, 0.05) - md, qtl(v, 0.95) - md]; };
  const rainFrac = (h0, h1) => { let n = 0; for (const k of memP) for (let h = Math.ceil(h0); h <= Math.floor(h1); h++) if (EH[k][h] >= 0.1) { n++; break; } return n / memP.length; };
  const round10 = f => Math.round(f * 10) * 10;
  const reliabOf = d => { const v = memT.map(k => Math.max(...EH[k].slice(d * 24, d * 24 + 24))); const sp = qtl(v, 0.9) - qtl(v, 0.1); return sp <= 1.5 ? 0 : sp <= 3 ? 1 : sp <= 5 ? 2 : sp <= 8 ? 3 : 4; };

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
  function findTurn(h0, h1) {
    const d0 = H.wind_direction_10m[Math.round(h0)];
    for (let h = Math.ceil(h0); h < h1; h++) if (turnDiff(H.wind_direction_10m[h], d0) >= 80 && turnDiff(H.wind_direction_10m[h + 1], d0) >= 80) return { h, to: dirOf(H.wind_direction_10m[Math.min(h + 2, 70)]), when: afterP(h) };
    return null;
  }
  function windSentence(h0, h1) {
    const d0 = H.wind_direction_10m[Math.round(h0)], t = findTurn(h0, h1);
    const [gmax] = maxOver(H.wind_gusts_10m, h0, h1), [smax] = maxOver(H.wind_speed_10m, h0, h1);
    let dust = null;
    if (AH.dust[Math.round(h0)] < 60) for (let h = Math.ceil(h0); h <= h1; h++) if (AH.dust[h] >= 60) { dust = h; break; }
    return W.windSay({ from: dirOf(d0), to: t ? t.to : null, when: t ? t.when : '',
      adj: smax < 12 ? 'light' : smax >= 39 ? 'strong' : smax >= 29 ? 'fresh' : '', dust: dust !== null ? (t && afterP(dust) === t.when ? '' : afterP(dust)) : null, gust: r0(gmax) });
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

  // ---- the prayer day: today's five, or tomorrow's an hour after Isha ----
  const rolled = NOW >= PRAYERS[4][1] + 1, DAY = rolled ? 24 : 0;
  const PT = PRAYERS.map(([k, t]) => [k, t + DAY]);
  const nextIdx = rolled ? 0 : PRAYERS.findIndex(p => p[1] > NOW);
  const nextP = nextIdx >= 0 ? PT[nextIdx] : [PRAYERS[0][0], FAJR2];
  const untilNext = nextP[1] - NOW;

  // ---- the hero (Samsung's order: the place in a pill, the temperature, the sky, the day's range; then Minhad's own line: the next prayer) ----
  const navSign = `<svg width="13" height="13" viewBox="0 0 16 16" style="transform:scaleX(${AR ? -1 : 1})"><path d="M14.5 1.5 1.8 7.1c-.6.3-.5 1.1.1 1.3l5 1.5 1.6 5c.2.6 1 .7 1.3.1z" fill="#fff"/></svg>`;
  let lowTonight = 1e9; for (let h = Math.ceil(NOW); h <= FAJR2 + 1; h++) lowTonight = Math.min(lowTonight, H.temperature_2m[h]);
  const range = night && !SCRUB ? W.hlNight(T(lowTonight), T(tMaxTomorrow)) : `${W.H} ${T(tMaxToday)}<span>·</span>${W.L} ${T(D.temperature_2m_min[0])}`;
  const feelsNow = at(H.apparent_temperature, AT);
  const nextLine = W.nextIn(W[nextP[0]], W.dur(Math.floor(untilNext), Math.round((untilNext % 1) * 60)));
  html += `<div class="hero">
    <div class="pill">${navSign}<span>${W.place}</span></div>
    <div class="heroRow">
      <div class="temp"><span class="num">${r0(tempNow)}<span class="deg">°</span></span></div>
      <div class="heroSign">${sign(kNow, 64)}</div>
    </div>
    <div class="cond">${W[kNow]}</div>
    <div class="hl">${range}<span>·</span>${W.feelsLike(T(feelsNow))}</div>
    ${SCRUB ? `<div class="when"><i></i>${W.scrubbing(clock(AT))}</div><div class="whenHint">${W.backNow}</div>`
      : `<div class="nextChip"><i></i>${nextLine}<span>${clock(nextP[1] % 24)}</span></div>`}
  </div>`;

  // ---- a contextual card, only when something is coming: here, Minhad's own dust forecast (calm, labelled a forecast) ----
  let ds = null, de = null;
  for (let h = Math.max(0, Math.round(AT)); h <= Math.round(AT) + 12; h++) { if (AH.dust[h] >= 60) { if (ds === null) ds = h; de = h + 1; } else if (ds !== null) break; }
  if (ds !== null && !SCRUB) {
    let vmin = 1e9, amax = 0; for (let h = ds; h < de; h++) { vmin = Math.min(vmin, H.visibility[h] / 1000); amax = Math.max(amax, AH.us_aqi[h]); }
    const bandA = amax <= 50 ? 0 : amax <= 100 ? 1 : amax <= 150 ? 2 : amax <= 200 ? 3 : amax <= 300 ? 4 : 5;
    const a0 = AH.us_aqi[Math.round(AT)], band0 = a0 <= 50 ? 0 : a0 <= 100 ? 1 : a0 <= 150 ? 2 : a0 <= 200 ? 3 : a0 <= 300 ? 4 : 5;
    html += `<div class="card alert"><div class="label">${dustSign()}${W.dustTitle}<span class="tag">${W.forecastTag}</span></div>
      <div class="say2">${(AT >= ds ? W.dustBodyNow : W.dustBody)(AT >= ds ? '' : hourWord(ds), hourWord(de % 24), bandA > band0 ? W.aqiWord[bandA] : null, r0(Math.floor(vmin / 5) * 5))}</div></div>`;
  }

  // ---- the signature: the day told through the prayers ----
  const CW = 348;   // the card's inner width (412 - 2 x 16 margin - 2 x 16 padding)
  const colX = i => { const c = (i + 0.5) * CW / 5; return AR ? CW - c : c; };
  const tL = PT[0][1] - 0.9, tR = PT[4][1] + 0.9;
  const xs = [0, ...PT.map((_, i) => (i + 0.5) * CW / 5), CW], ts = [tL, ...PT.map(p => p[1]), tR];
  const xOf = t => { t = Math.min(tR, Math.max(tL, t)); let j = 0; while (j < ts.length - 2 && t > ts[j + 1]) j++; const x = xs[j] + (xs[j + 1] - xs[j]) * (t - ts[j]) / (ts[j + 1] - ts[j]); return AR ? CW - x : x; };
  const measure = (t, t1, k) => {
    const pp = round10(rainFrac(t, t1));
    if (pp >= 20) return `${rainDrop()}<b>${pct(pp)}</b>`;
    const dmax = Math.max(...[0, 1, 2].map(j => AH.dust[Math.round(t) + j] || 0));
    if (dmax >= 60) return `${dustSign(12)}${W.dustWord}`;
    const uv = at(H.uv_index, t); if (uv >= 3) return W.uvM(r0(uv));
    return `${windSign(12)}${r0(at(H.wind_speed_10m, t))}`;
  };
  let cols = '';
  PT.forEach(([k, t], i) => {
    const t1 = i < 4 ? PT[i + 1][1] : t + 2;
    const past = !rolled && (i < 4 ? PT[i + 1][1] <= NOW : NOW > t + 2.5);
    const isNext = i === nextIdx;
    cols += `<div class="pc ${past ? 'past' : ''}">
      <div class="pn">${W[k]}</div><div class="pt">${clock(t % 24)}</div>
      <div class="win" style="background-image:url(sky/prayers/pr_${k}.jpg)">${sign(kind(t), 30)}</div>
      <div class="pv">${T(at(H.temperature_2m, t))}</div>
      <div class="pm">${measure(t, t1, k)}</div>
</div>`;
  });
  // the curve: temperature from before Fajr to after Isha, the prayers standing at their columns, the likely range shaded behind
  const CH = 92, Y0 = 16;
  const samples = []; for (let t = tL; t <= tR + 1e-6; t += 1 / 6) samples.push([t, at(H.temperature_2m, t)]);
  const temps = samples.map(s => s[1]), lo = Math.min(...temps), hi = Math.max(...temps), mid = (lo + hi) / 2, spanT = Math.max(hi - lo + 3, 7);
  const yOf = v => Y0 + (CH - Y0 - 22) / 2 - (v - mid) / spanT * (CH - Y0 - 22) + 4;
  const curve = samples.map(([t, v]) => [xOf(t), yOf(v)]);
  const path = pts => pts.map((p, i) => `${i ? 'L' : 'M'}${p[0].toFixed(1)} ${p[1].toFixed(1)}`).join(' ');
  const upper = samples.map(([t, v]) => [xOf(t), yOf(v + bandAt(t)[1])]), lower = samples.map(([t, v]) => [xOf(t), yOf(v + bandAt(t)[0])]).reverse();
  let chart = `<defs><linearGradient id="hc" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="${CW}" y2="0">${samples.filter((_, i) => i % 3 === 0).map(([t, v]) => `<stop offset="${(xOf(t) / CW).toFixed(3)}" stop-color="${heat(v)}"/>`).sort((a, b) => parseFloat(a.split('"')[1]) - parseFloat(b.split('"')[1])).join('')}</linearGradient></defs>`;
  // dust drawn on the timeline at the hours it is in the air (Weather Strip's idea)
  let dspan = null; for (const [t] of samples) { const dv = at(AH.dust, t); if (dv >= 60) { if (!dspan) dspan = [t, t]; dspan[1] = t; } }
  if (dspan) { const a = xOf(dspan[0]), b = xOf(Math.min(tR, dspan[1] + 1)); const x0 = Math.min(a, b), x1 = Math.max(a, b);
    chart += `<rect x="${x0}" y="${CH - 11}" width="${x1 - x0}" height="5" rx="2.5" fill="url(#dustFill)"/><defs><pattern id="dustFill" width="4" height="4" patternUnits="userSpaceOnUse"><rect width="4" height="4" fill="rgba(226,190,140,0.45)"/><circle cx="1" cy="1" r="0.8" fill="rgba(255,236,205,0.9)"/></pattern></defs>`;
    chart += `<text x="${AR ? x0 : x1}" y="${CH - 18}" text-anchor="end" font-size="10.5" font-weight="600" fill="rgba(236,212,172,0.95)">${W.dustWord}</text>`; }
  PT.forEach((_, i) => { chart += `<line x1="${colX(i)}" y1="${Y0 - 10}" x2="${colX(i)}" y2="${CH - 20}" stroke="rgba(255,255,255,0.22)" stroke-width="1" stroke-dasharray="1.5 3"/>`; });
  chart += `<path d="${path(upper)} L${path(lower).slice(1)} Z" fill="rgba(255,255,255,0.11)"/>`;
  chart += `<path d="${path(curve)}" fill="none" stroke="url(#hc)" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>`;
  PT.forEach(([, t], i) => { chart += `<circle cx="${colX(i)}" cy="${yOf(at(H.temperature_2m, t))}" r="3.6" fill="${heat(at(H.temperature_2m, t))}" stroke="rgba(10,14,24,0.55)" stroke-width="1.5"/>`; });
  // the Sun's rising and setting: small marks on the baseline
  // now (gold means now, and only now), or the dragged moment with its time
  const tMark = SCRUB ? AT : NOW;
  if (tMark > tL && tMark < tR) {
    const x = xOf(tMark), y = yOf(at(H.temperature_2m, tMark));
    chart += `<line x1="${x}" y1="${Y0 - 10}" x2="${x}" y2="${CH - 20}" stroke="#F1E1B8" stroke-width="${SCRUB ? 2 : 1.4}" stroke-linecap="round"/>`;
    chart += `<circle cx="${x}" cy="${y}" r="9" fill="rgba(241,225,184,0.22)"/><circle cx="${x}" cy="${y}" r="5" fill="#F1E1B8" stroke="#fff" stroke-width="1.6"/>`;
    if (SCRUB) chart += `<rect x="${x - 26}" y="${CH - 21}" width="52" height="19" rx="9.5" fill="#F1E1B8"/><text x="${x}" y="${CH - 7.5}" text-anchor="middle" font-size="11.5" font-weight="700" fill="#1A1E2A">${clock(AT, false)}</text>`;
    else chart += `<text x="${x}" y="${Y0 - 13}" text-anchor="middle" font-size="10.5" font-weight="600" fill="#F1E1B8">${W.nowCap}</text>`;
  }
  const rainToday = round10(rainFrac(Math.max(NOW, DAY), DAY + 23));
  const rel = reliabOf(rolled ? 1 : 0);
  const tmrw = new Date(D.time[1] + 'T12:00:00Z');
  html += `<div class="card prayerDay">
    <div class="label">${mosqueArch()}${rolled ? W.prayerDayTomorrow(`${W.dayNames[tmrw.getUTCDay()]} ${digits(tmrw.getUTCDate())}`) : W.prayerDay}</div>
    <div class="summary">${summary}</div>
    <div class="pcols">${cols}</div>
    <svg class="pchart" width="${CW}" height="${CH}" viewBox="0 ${Y0 - 22} ${CW} ${CH - Y0 + 22}">${chart}</svg>
    <div class="pfoot"><span class="rel r${rel}"><i></i>${W.reliabShort[rel]}</span><span>${W.rainDry(pct(rainToday), pct(100 - rainToday))}</span></div>
  </div>`;

  // ---- hourly (Samsung's card: hour, sign, temperature, rain; the prayers standing between the hours at their minute) ----
  const items = [{ h: NOW, type: 'now' }];
  const start = Math.floor(NOW);
  for (let h = start + 1; h <= start + 24; h++) items.push({ h, type: 'hour' });
  const marks = [];
  for (const day of [0, 24]) for (const [k, t] of PRAYERS) marks.push({ h: t + day, type: 'prayer', k });
  for (const [k, h] of [['sunrise', SUNRISE], ['sunset', SUNSET], ['sunrise', SUNRISE2], ['sunset', SUNSET2]]) { const p = marks.find(q => q.type === 'prayer' && Math.abs(q.h - h) <= 0.25); if (p) p.sun = { k, h }; else marks.push({ h, type: 'sun', k }); }
  for (const m of marks) if (m.h > NOW + 0.05 && m.h < start + 24) items.push(m);
  items.sort((a, b) => a.h - b.h);
  const showRainRow = items.some(it => it.type === 'hour' && H.precipitation_probability[Math.round(it.h)] >= 20);
  let hcols = '';
  for (const it of items) {
    const t = at(H.temperature_2m, it.h);
    if (it.type === 'prayer') hcols += `<div class="hc pr"><div class="hl1">${W[it.k]}</div><div class="hl2">${clock(it.h % 24, false)}</div><div class="hs">${it.sun ? sign(it.sun.k, 26) : sign(kind(it.h), 26)}</div><div class="ht">${T(t)}</div></div>`;
    else if (it.type === 'sun') hcols += `<div class="hc sun"><div class="hl1">${W[it.k]}</div><div class="hl2">${clock(it.h % 24, false)}</div><div class="hs">${sign(it.k, 26)}</div><div class="ht">${T(t)}</div></div>`;
    else hcols += `<div class="hc ${it.type}"><div class="hl1">${it.type === 'now' ? W.now : hourWord(it.h)}</div><div class="hl2">&nbsp;</div><div class="hs">${sign(kind(it.h), 26)}</div><div class="ht">${T(t)}</div>${showRainRow ? `<div class="hr">${H.precipitation_probability[Math.round(it.h)] >= 20 ? pct(H.precipitation_probability[Math.round(it.h)]) : ''}</div>` : ''}</div>`;
  }
  html += `<div class="card"><div class="label">${clockSign()}${W.hourly}<span class="seg">${W.modes.map((m, i) => `<b class="${i ? '' : 'on'}">${m}</b>`).join('')}</span></div>
    <div class="hours">${hcols}</div></div>`;

  // ---- 15 days (Samsung's day and night signs; Apple's range bar on one shared track, coloured by the fixed scale; the faint ends from the ensemble) ----
  const ensDay = d => { const mins = memT.map(k => Math.min(...EH[k].slice(d * 24, d * 24 + 24))), maxs = memT.map(k => Math.max(...EH[k].slice(d * 24, d * 24 + 24))); return [qtl(mins, 0.1), qtl(maxs, 0.9), qtl(mins, 0.5), qtl(maxs, 0.5)]; };
  const all = []; for (let i = 0; i < 15; i++) all.push(D.temperature_2m_min[i], D.temperature_2m_max[i]);
  const gmin = Math.floor(Math.min(...all)) - 2, gmax = Math.ceil(Math.max(...all)) + 1;
  const pos = t => Math.min(100, Math.max(0, (t - gmin) / (gmax - gmin) * 100));
  let days = '', rainNext = null;
  for (let i = 0; i < 15; i++) {
    const date = new Date(D.time[i] + 'T12:00:00Z'), wd = date.getUTCDay();
    const name = i === 0 ? W.today : W.dayNames[wd];
    const dlo = D.temperature_2m_min[i], dhi = D.temperature_2m_max[i];
    const [elo, ehi, emlo, emhi] = ensDay(i), ulo = Math.min(dlo, dlo + (elo - emlo)), uhi = Math.max(dhi, dhi + (ehi - emhi));
    const kd = ruling(i * 24 + 9, i * 24 + 15, false), kn = ruling(i * 24 + 20, i * 24 + 28, true);
    const pp = D.precipitation_probability_max[i];
    if (rainNext === null && pp >= 30) rainNext = [name, pp];
    const side = AR ? 'right' : 'left';
    days += `<div class="day"><div class="dn">${name}${wd === 5 && !AR ? `<small>${W.jumuah}</small>` : ''}</div>
      <div class="drp">${pp >= 20 ? `${rainDrop()}${pct(pp)}` : ''}</div>
      <div class="dsg">${sign(kd, 24)}${sign(kn, 24)}</div>
      <div class="lo">${T(dlo)}</div>
      <div class="bar"><div class="u" style="${side}:${pos(ulo)}%;width:${pos(uhi) - pos(ulo)}%;background:linear-gradient(to ${AR ? 'left' : 'right'}, ${heat(ulo)}, ${heat(uhi)})"></div>
        <div class="r" style="${side}:${pos(dlo)}%;width:${pos(dhi) - pos(dlo)}%;background:linear-gradient(to ${AR ? 'left' : 'right'}, ${heat(dlo)}, ${heat(dhi)})"></div>
        ${i === 0 ? `<div class="now" style="${side}:${pos(tempNow)}%"></div>` : ''}</div>
      <div class="hi">${T(dhi)}</div></div>`;
  }
  html += `<div class="card"><div class="label">${calSign()}${W.days15}<span class="legend"><i></i>${W.legend15}</span></div>${days}</div>`;

  // ---- details (Samsung's two-column cards: small title, big value with its word, one plain sentence) ----
  const ai = Math.round(AT), aqi = AH.us_aqi[ai], dust = AH.dust[ai];
  const band = aqi <= 50 ? 0 : aqi <= 100 ? 1 : aqi <= 150 ? 2 : aqi <= 200 ? 3 : aqi <= 300 ? 4 : 5;
  const subs = { pm2_5: AH.us_aqi_pm2_5[ai], pm10: AH.us_aqi_pm10[ai], no2: AH.us_aqi_nitrogen_dioxide[ai], o3: AH.us_aqi_ozone[ai] };
  const main = Object.entries(subs).sort((a, b) => b[1] - a[1])[0][0];
  const aqLater = [[MAGHRIB, W.maghrib], [FAJR2, W.fajrTomorrow]].filter(([h]) => h > AT).map(([h, n]) => [AH.us_aqi[Math.round(h)], n]);
  let dustRise = null; if (dust < 60) for (let h = ai + 1; h <= ai + 14; h++) if (AH.dust[h] >= 60) { dustRise = h; break; }
  const AQC = ['#5BC97A', '#E6D35A', '#F09A44', '#E8604C', '#A767D6', '#8E3A52'];
  const i0 = Math.round(AT);
  const uv = at(H.uv_index, AT), ws = at(H.wind_speed_10m, AT), wg = at(H.wind_gusts_10m, AT), wd = H.wind_direction_10m[i0];
  const rh = at(H.relative_humidity_2m, AT), dp = at(H.dew_point_2m, AT), vis = H.visibility[i0] / 1000, p = at(H.pressure_msl, AT), pPast = at(H.pressure_msl, Math.max(0, AT - 3));
  const uvR = Math.round(uv), uvBand = uvR < 3 ? 0 : uvR < 6 ? 1 : uvR < 8 ? 2 : uvR < 11 ? 3 : 4;
  const uvWin = off => { const hs = []; for (let h = off; h < off + 24; h++) if (H.uv_index[h] >= 3) hs.push(h); return hs.length ? [hs[0], hs[hs.length - 1] + 1] : null; };
  const wToday = uvWin(0), wTomorrow = uvWin(24);
  const uvSay = wToday && AT < wToday[1] ? (AT >= wToday[0] ? W.uvUntil(hourWord(wToday[1])) : W.uvFromTo(hourWord(wToday[0]), hourWord(wToday[1])))
    : wTomorrow ? W.uvTomorrow(hourWord(wTomorrow[0] % 24), hourWord(wTomorrow[1] % 24)) : W.uvLowAll;
  const fd = feelsNow - tempNow;
  const feelsSay = Math.abs(fd) < 1.5 ? W.feelsSame : fd < 0 ? (ws >= 15 ? W.feelsWind : W.feelsDry) : (rh >= 50 ? W.feelsHumid : W.feelsSun);
  const dewI = dp < 10 ? 0 : dp < 16 ? 1 : dp < 20 ? 2 : dp < 24 ? 3 : 4;
  const [gMax, gMaxH] = maxOver(H.wind_gusts_10m, AT, night ? FAJR2 : 23);
  const layers = [H.cloud_cover_high[i0], H.cloud_cover_mid[i0], H.cloud_cover_low[i0]];
  const visSay = vis >= 20 ? (dust >= 25 ? W.visDust : W.visClear) : vis >= 10 ? W.visHaze : W.visPoor;
  const pd = p - pPast, trend = pd > 0.5 ? 'rising' : pd < -0.5 ? 'falling' : 'steady';
  let tiles = '';
  tiles += `<div class="card wide"><div class="label">${leafSign()}${W.air}</div>
    <div class="row2"><div class="big">${digits(aqi)}<small style="color:${AQC[band]}">${W.aqiWord[band]}</small></div></div>
    <div class="aqbar"><i style="${AR ? 'right' : 'left'}:${Math.min(98, aqi / 300 * 100)}%"></i></div>
    <div class="say">${W.aqMain[main]} ${W.aqTrend(aqLater.map(([v, n]) => [digits(v), n]))}${dustRise !== null ? ' ' + W.aqDust(afterP(dustRise)) : ''}</div>
    <div class="kv"><span class="now">${W.aqiNowRow}</span><span>${W.dust} <b>${digits(Math.round(dust))}</b></span><span>PM2.5 <b>${digits(Math.round(AH.pm2_5[ai]))}</b></span><span>PM10 <b>${digits(Math.round(AH.pm10[ai]))}</b></span><span class="u">${W.ugm3}</span></div></div>`;
  tiles += tile(W.feels, thermoSign(), `<div class="big">${T(feelsNow)}</div><div class="sub">${W.actual} ${T(tempNow)}</div>`, feelsSay);
  tiles += tile(W.hum, dropSign(), `<div class="big">${pct(Math.round(rh))}</div><div class="sub">${W.dew} ${T(dp)}</div>`, W.dewWord[dewI]);
  tiles += `<div class="card wide"><div class="label">${windMini()}${W.wind}</div>${windBody(wd, ws, wg)}</div>`;
  tiles += tile(W.uv, sunMini(), `<div class="big">${r0(uv)}<small>${W.uvWord[uvBand]}</small></div><div class="uvbar"><i style="${AR ? 'right' : 'left'}:${uv / 11 * 100}%"></i></div>`, uvSay);
  tiles += tile(W.vis, eyeSign(), `<div class="big">${r0(vis)}<small>${W.km}</small></div><div class="sub">${dust >= 25 ? W.visHazeW : W.visClearW}</div>`, visSay);
  const sh = SUN.daily.sunshine_duration[0] / 3600, dl = SUN.daily.daylight_duration[0] / 3600;
  tiles += tile(W.sun, sunsetMini(), sunArc(), W.sunshineSay2(hm(sh), hm(dl)));
  tiles += tile(W.moon, moonMini(), moonTile(), W.moonNextShort, true);
  tiles += tile(W.pres, gaugeSign(), gauge(p), `${trend === 'rising' ? '↑' : trend === 'falling' ? '↓' : '→'} ${W.presSay(W[trend], digits(Math.abs(pd).toFixed(1)))}`);
  tiles += tile(W.sea, waveSign(), `<div class="big">${T(M.current.sea_surface_temperature)}</div>${waves()}`, W.seaSay(M.current.wave_height));
  tiles += tile(W.clouds, cloudMini(), `<div class="layers">${['high', 'middle', 'low'].map((k, j) => `<div class="row"><span>${W[k]}</span><div class="track"><div class="fill" style="width:${Math.max(3, layers[j])}%"></div></div><span class="pcv">${pct(layers[j])}</span></div>`).join('')}</div>`, W.cloudSay(layers));
  tiles += tile(W.rain, rainSign(), rainNext ? `<div class="big">${pct(rainNext[1])}</div><div class="sub">${W.rainOn(rainNext[0])}</div>` : `<div class="big" style="font-size:27px">${W.noRain}</div><div class="sub">${W.noRainFor}</div>`, W.rainLast(digits(0)));
  html += `<div class="grid">${tiles}</div>`;

  html += `<div class="sources"><div style="margin-top:2px">${W.sources2}</div><div style="margin-top:6px">${W.updated(clock(NOW - 2 / 60))} · <a>${W.sourcesLink} ›</a></div></div>`;
  page.innerHTML = N(html);

  // ---- the top bar ----
  document.getElementById('back').innerHTML = `<svg width="20" height="20" viewBox="0 0 20 20" style="transform:scaleX(${AR ? -1 : 1})"><path d="M12.5 4 6.5 10l6 6" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
  document.getElementById('compact').innerHTML = N(W.condensed(`<b>${T(tempNow)}</b>`, W[nextP[0]], clock(nextP[1] % 24)));
  document.getElementById('clock').textContent = clockPlain(NOW);
  if (Q.get('dust') !== '0' && at(AH.dust, AT) >= 60) document.body.classList.add('dusty');
  const sc = +(Q.get('scroll') || 0);
  if (sc > 0) { document.body.style.height = '915px'; document.body.style.overflow = 'hidden'; page.style.transform = `translateY(${-sc}px)`; if (sc > 240) document.getElementById('topbar').classList.add('condensed'); }

  // ---- the material: every card is tinted by the sky actually behind it (Minhad draws that sky, so it knows its colour) ----
  const img = new Image(); img.src = `sky/${scene[0]}.jpg`;
  img.decode().then(() => {
    const cv = document.createElement('canvas'); cv.width = 103; cv.height = 229;
    const g = cv.getContext('2d', { willReadFrequently: true }); g.drawImage(img, 0, 0, 103, 229);
    const veil = document.getElementById('veil'), vg = getComputedStyle(veil);
    const px = g.getImageData(0, 0, 103, 229).data;
    const lin = c => { c /= 255; return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; };
    const enc = x => { x = Math.min(1, Math.max(0, x)); return 255 * (x <= 0.0031308 ? 12.92 * x : 1.055 * x ** (1 / 2.4) - 0.055); };
    const avg = (x0, y0, x1, y1) => { let r = 0, gg = 0, b = 0, n = 0; for (let y = Math.max(0, y0 >> 2); y < Math.min(229, (y1 >> 2) + 1); y++) for (let x = Math.max(0, x0 >> 2); x < Math.min(103, (x1 >> 2) + 1); x++) { const k = (y * 103 + x) * 4; r += lin(px[k]); gg += lin(px[k + 1]); b += lin(px[k + 2]); n++; } return n ? [r / n, gg / n, b / n] : [0.01, 0.012, 0.02]; };
    // the land fades towards night ink under the veil: the colour behind is the sky's, dimmed the same way
    const veilAt = y => { const f = y / 915; const stops = [[0, 0.30], [0.22, 0.20], [0.4, 0.08], [0.56, 0.0], [0.64, 0.10], [0.72, 0.42], [0.82, 0.62], [1, 0.70]]; let i = 0; while (i < stops.length - 2 && f > stops[i + 1][0]) i++; const [a, va] = stops[i], [b, vb] = stops[i + 1]; return va + (vb - va) * Math.min(1, Math.max(0, (f - a) / (b - a))); };
        function tintOf(c, y) {
      const LT = y > 560 ? 0.055 : 0.11;
      const v = veilAt(y), ink = [0.0028, 0.0040, 0.0071];
      const bg = c.map((x, j) => x * (1 - v) + ink[j] * v);
      const L = 0.2126 * bg[0] + 0.7152 * bg[1] + 0.0722 * bg[2];
      let e = L > LT ? bg.map(x => x * LT / L) : bg.map(x => x * 1.0);
      const gL = 0.2126 * e[0] + 0.7152 * e[1] + 0.0722 * e[2]; e = e.map(x => Math.max(0, gL + (x - gL) * 1.3));   // a little richer, never grey
      const B = bg.map(enc), E = e.map(enc);
      let a = 0.28; for (let j = 0; j < 3; j++) if (B[j] > 1) a = Math.max(a, 1 - E[j] / B[j] + 0.04);
      a = Math.min(0.9, a);
      const Ct = E.map((x, j) => Math.max(0, Math.min(255, (x - B[j] * (1 - a)) / a)));
      return `rgba(${Ct.map(Math.round).join(',')},${a.toFixed(2)})`;
    }
    for (const el of document.querySelectorAll('.card')) {
      const r = el.getBoundingClientRect(); const top = Math.max(0, Math.min(905, r.top)), bot = Math.max(10, Math.min(915, r.bottom)), m = (top + bot) / 2;
      const c1 = avg(Math.round(r.left), Math.round(top), Math.round(r.right), Math.round(m)), c2 = avg(Math.round(r.left), Math.round(m), Math.round(r.right), Math.round(bot));
      el.style.backgroundColor = 'transparent';
      el.style.backgroundImage = `linear-gradient(180deg, ${tintOf(c1, (top + m) / 2)}, ${tintOf(c2, (m + bot) / 2)})`;
    }
    // the screen's edges glow with the sky of this hour (One UI 8.5's edge glow, sampled from Minhad's own sky)
    const hz = avg(0, 560, 412, 600), hzS = hz.map(enc).map(Math.round);
    document.getElementById('glow').style.setProperty('--glow', `rgb(${hzS.join(',')})`);
    document.body.dataset.ready = '1';
  });

  // ---- pieces ----
  function tile(label, icon, body, say, opens) { return `<div class="card"><div class="label">${icon}${label}${opens ? `<span class="chev">${AR ? '‹' : '›'}</span>` : ''}</div>${body}${say ? `<div class="say">${say}</div>` : ''}</div>`; }
  function hm(h, small) { const hh = Math.floor(h), mm = Math.round((h - hh) * 60); return small ? `${digits(hh)}<small>${W.hShort}</small> ${digits(mm)}<small>${W.mShort}</small>` : `${digits(hh)} ${W.hShort} ${digits(mm)} ${W.mShort}`; }
  function windBody(dir, speed, gust) {
    const R = 46, cx = 58, cy = 58, L = AR ? ['ش', 'ق', 'ج', 'غ'] : ['N', 'E', 'S', 'W'], P = (r, deg) => [cx + r * Math.cos((deg - 90) * Math.PI / 180), cy + r * Math.sin((deg - 90) * Math.PI / 180)];
    let s = `<svg width="116" height="116" viewBox="0 0 116 116" style="flex:none"><circle cx="${cx}" cy="${cy}" r="${R + 6}" fill="rgba(255,255,255,0.05)"/>`;
    for (let a = 0; a < 360; a += 5) {
      const [x1, y1] = P(R, a), [x2, y2] = P(a % 90 === 0 ? R - 7 : a % 30 === 0 ? R - 5 : R - 3, a);
      s += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="rgba(255,255,255,${a % 90 === 0 ? 0.85 : a % 30 === 0 ? 0.5 : 0.22})" stroke-width="${a % 90 === 0 ? 1.7 : 1}"/>`;
    }
    [0, 90, 180, 270].forEach((a, j) => { const [x, y] = P(R - 16, a); s += `<text x="${x}" y="${y + 4}" text-anchor="middle" font-size="11" font-weight="600" fill="rgba(255,255,255,0.62)" font-family="Plex">${L[j]}</text>`; });
    const [qx, qy] = P(R + 1, 258.3);   // the Qibla's bearing from Dubai: a small diamond on the rim, white (gold means now)
    s += `<rect x="${qx - 4.2}" y="${qy - 4.2}" width="8.4" height="8.4" fill="#fff" stroke="rgba(14,20,34,0.85)" stroke-width="1.2" transform="rotate(45 ${qx} ${qy})"/>`;
    const to = dir + 180, [tx, ty] = P(R - 6, dir), [hx, hy] = P(R - 2, to), [bx, by] = P(R - 13, to), n = [Math.cos(to * Math.PI / 180), Math.sin(to * Math.PI / 180)];
    s += `<line x1="${tx}" y1="${ty}" x2="${bx}" y2="${by}" stroke="#fff" stroke-width="2.6" stroke-linecap="round"/><circle cx="${tx}" cy="${ty}" r="3.2" fill="rgba(14,20,34,0.6)" stroke="#fff" stroke-width="2"/>`;
    s += `<path d="M ${hx} ${hy} L ${bx + 5.5 * n[0]} ${by + 5.5 * n[1]} L ${bx - 5.5 * n[0]} ${by - 5.5 * n[1]} Z" fill="#fff" stroke="#fff" stroke-width="1.2" stroke-linejoin="round"/></svg>`;
    return `<div style="display:flex;align-items:center;gap:18px;margin-top:10px">${s}<div style="min-width:0">
      <div class="big" style="margin-top:0">${r0(speed)}<small>${W.kmh}</small></div>
      <div class="sub" style="line-height:1.4">${W.windLine(dirOf(dir), findTurn(AT, night ? FAJR2 : 23))}</div>
      <div class="say" style="margin-top:8px">${W.gustSay(r0(gust), r0(gMax), hourWord(gMaxH % 24))}</div>
      <div class="sub" style="font-size:12.5px;margin-top:6px">◆ ${W.qiblaLine}</div></div></div>`;
  }
  function gauge(p) {
    const t = Math.min(1, Math.max(0, (p - 990) / 50)), a0 = Math.PI * 0.8, a1 = Math.PI * 2.2, a = a0 + (a1 - a0) * t, cx = 74, cy = 50, R = 38;
    let s = `<svg width="148" height="86" viewBox="0 0 148 86" style="margin:2px auto 0;display:block">`;
    for (let k = 0; k <= 40; k++) { const b = a0 + (a1 - a0) * k / 40; s += `<line x1="${cx + R * Math.cos(b)}" y1="${cy + R * Math.sin(b)}" x2="${cx + (R - (k % 5 ? 4 : 7)) * Math.cos(b)}" y2="${cy + (R - (k % 5 ? 4 : 7)) * Math.sin(b)}" stroke="rgba(255,255,255,${k % 5 ? 0.3 : 0.6})" stroke-width="1.2"/>`; }
    s += `<line x1="${cx + (R - 12) * Math.cos(a)}" y1="${cy + (R - 12) * Math.sin(a)}" x2="${cx + (R + 2) * Math.cos(a)}" y2="${cy + (R + 2) * Math.sin(a)}" stroke="#fff" stroke-width="3" stroke-linecap="round"/>`;
    const lo = [cx + (R + 2) * Math.cos(a0), cy + (R + 2) * Math.sin(a0)], hi = [cx + (R + 2) * Math.cos(a1), cy + (R + 2) * Math.sin(a1)];
    s += `<text x="${lo[0] - 2}" y="${lo[1] + 12}" text-anchor="middle" font-size="9.5" fill="rgba(255,255,255,0.62)" font-family="Plex">${W.lowP}</text><text x="${hi[0] + 2}" y="${hi[1] + 12}" text-anchor="middle" font-size="9.5" fill="rgba(255,255,255,0.62)" font-family="Plex">${W.highP}</text>`;
    s += `<text x="${cx}" y="${cy + 3}" text-anchor="middle" font-size="21" font-weight="500" fill="#fff" font-family="Plex">${r0(p)}</text><text x="${cx}" y="${cy + 17}" text-anchor="middle" font-size="10" fill="rgba(255,255,255,0.7)" font-family="Plex">${W.hPa}</text></svg>`;
    return s;
  }
  function sunArc() {
    const w = 148, h = 60, f = Math.min(1, Math.max(0, (AT - SUNRISE) / (SUNSET - SUNRISE)));
    const arc = `M 12 52 Q 74 -22 136 52`, bez = t => [(1 - t) * (1 - t) * 12 + 2 * (1 - t) * t * 74 + t * t * 136, (1 - t) * (1 - t) * 52 + 2 * (1 - t) * t * -22 + t * t * 52];
    const [px, py] = bez(f);
    return `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="margin:8px auto 0;display:block;${AR ? 'transform:scaleX(-1)' : ''}">
      <line x1="2" y1="52" x2="146" y2="52" stroke="rgba(255,255,255,0.35)" stroke-width="1"/>
      <path d="${arc}" fill="none" stroke="rgba(255,255,255,0.32)" stroke-width="1.5" stroke-dasharray="1.5 4" stroke-linecap="round"/>
      <path d="${arc}" fill="none" stroke="#FFD27A" stroke-width="2.2" stroke-dasharray="${f * 166} 400" stroke-linecap="round"/>
      <circle cx="${px}" cy="${py}" r="10" fill="rgba(255,210,122,0.22)"/><circle cx="${px}" cy="${py}" r="5.2" fill="#FFE39A"/></svg>
      <div class="sunTimes"><div>${W.sunrise}<b>${clock(SUNRISE)}</b></div><div style="text-align:end">${W.sunset}<b>${clock(SUNSET)}</b></div></div>`;
  }
  function moonTile() {
    return `<div style="display:flex;align-items:center;gap:12px;margin-top:12px">
      <svg width="46" height="46" viewBox="0 0 50 50" style="flex:none"><defs><radialGradient id="mn" cx="0.42" cy="0.4" r="0.65"><stop offset="0" stop-color="#3E465C"/><stop offset="1" stop-color="#191D29"/></radialGradient></defs>
      <circle cx="25" cy="25" r="22" fill="url(#mn)" stroke="rgba(255,255,255,0.32)" stroke-width="1"/></svg>
      <div class="mid" style="font-size:17px">${W.moonPhase}</div></div>
      <div class="sub" style="margin-top:10px">${W.illum(pct(0))}</div><div class="sub" style="margin-top:2px">${W.moonHijri}</div>`;
  }
  function waves() { return `<svg width="148" height="36" viewBox="0 0 148 36" style="margin-top:8px"><path d="M0 18 q 9 -8 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0" fill="none" stroke="rgba(160,210,255,0.85)" stroke-width="2"/><path d="M0 28 q 9 -6 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0 t 18.5 0" fill="none" stroke="rgba(160,210,255,0.45)" stroke-width="2"/></svg>`; }
  function clockPlain(h) { let hh = Math.floor(h), mm = Math.round((h - hh) * 60); return `${hh}:${String(mm).padStart(2, '0')}`; }
  function ic(path, vb = 16, sz = 15) { return `<svg width="${sz}" height="${sz}" viewBox="0 0 ${vb} ${vb}" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">${path}</svg>`; }
  function clockSign() { return ic('<circle cx="8" cy="8" r="6.3"/><path d="M8 4.6V8l2.3 1.5"/>'); }
  function calSign() { return ic('<rect x="2" y="3" width="12" height="11" rx="2"/><path d="M2 6.5h12M5.5 1.6v2.6M10.5 1.6v2.6"/>'); }
  function mosqueArch() { return ic('<path d="M3 14.5V8.2C3 5.6 5.3 3.9 8 2.2c2.7 1.7 5 3.4 5 6v6.3M1.5 14.5h13M6.2 14.5v-3.2a1.8 1.8 0 0 1 3.6 0v3.2"/>'); }
  function leafSign() { return ic('<path d="M2.5 8.5c3-1 7-1 11 0M2.5 5c3-1 7-1 11 0M2.5 12c3-1 7-1 11 0"/>'); }
  function dustSign(sz = 15) { return ic('<path d="M2 5.5h7.5M4 8.5h9.5M2 11.5h6.5"/><circle cx="12.5" cy="5.5" r="0.9" fill="currentColor"/><circle cx="11" cy="11.5" r="0.9" fill="currentColor"/>', 16, sz); }
  function windSign(sz = 12) { return ic('<path d="M2 6h8a2 2 0 1 0-2-2M2 10h10a2 2 0 1 1-2 2"/>', 16, sz); }
  function rainDrop() { return `<svg width="10" height="12" viewBox="0 0 10 12"><path d="M5 1s3.6 4 3.6 6.4a3.6 3.6 0 0 1-7.2 0C1.4 5 5 1 5 1z" fill="#8CC8FF"/></svg>`; }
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
})(['forecast', 'air', 'marine', 'models', 'sun', 'ensemble'].map(n => window.DATA[n]));
