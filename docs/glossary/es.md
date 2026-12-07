# Spanish (`es`) glossary — Minhad 0.34 (Beta)

Made by AI (translation helper t2, 7 December 2026), not yet read by a native speaker. Spanish has no single Islamic
authority (LANGUAGES_PLAN.md 1.5): Spain's Islamic Commission (CIE/UCIDE) and Latin American communities write the
prayer names in the international transliteration (Fajr, Dhuhr, Asr, Maghrib, Isha) or in Spanish phonetic spelling
(Fayr, Duhr, Magrib). The plan's table (international spelling) is followed. The neutral `es` folder serves Spain and
Latin America alike: words common to both were preferred (e.g. "Configuración", not region-specific slang); where
Spain and Latin America differ the Spanish-of-Spain term is noted. Confidence marks: **high**, **medium**, **check**.

## Register and typography

- Address: **tú** (common in iOS/Android Spanish). Imperatives in the tú form ("Toca", "Elige").
- Sentence case. Apostrophe ’ (in transliterations only). Opening ¿ ¡ where a question or exclamation is written.
- Quotation marks « » (RAE's recommendation).
- Units: `h`, `min`, `s`, `km`, `MB`, `d` (days, the Moon's age only).
- Clock: 24 h by default (code); for 12 h **a. m. / p. m.** (CLDR Spanish).
- Times: no "a las" before a time in the strings (it would be "a la" before 1:xx): "Hoy, 5:30", "%1$s, %2$s".
- Hijri year mark: **H** ("1448 H") per the plan; alternative "AH"/"d. H." (después de la Hégira). check.
- A date: "miércoles, 4 de noviembre de 2026"; Hijri: "24 de Yumada al-Ula".

## Prayers (plan 1.5) — check

| English | Spanish (main) | Short (≤ 7) | Alternatives and why |
|---|---|---|---|
| Fajr | **Fajr** | Fajr | Fayr (phonetic), Subh. |
| Shuruq | **Salida del sol** | Salida | Shuruq. "Alba" (proposed in the plan as a question) is **rejected**: alba is the first light of dawn, i.e. Fajr's time, not sunrise. "Amanecer" is ambiguous in the same way. |
| Dhuhr | **Dhuhr** | Dhuhr | Duhr, Zuhr. |
| Asr | **Asr** | Asr | — |
| Maghrib | **Maghrib** | Maghrib | Magrib. |
| Isha | **Isha** | Isha | Ishaa. |
| Jumu’ah | **Yumu’a** | Yumu’a | Oración del viernes; Jumu’a. Per the plan (Spanish "y" = English "j"). |

Word for prayer: **oración** (feminine); "prayer times" = **horarios de oración**. Prayer names without article
("Hora de Asr", "15 minutos antes de Fajr"); Spanish "de" does not elide. Past forms are written with verbs that do
not agree in gender ("Asr comenzó hace 20 minutos").

## Religious and calendar words

| English | Spanish | Confidence / note |
|---|---|---|
| Adhan | **Adhan** (llamada a la oración) | medium; the tab's name. |
| Iqamah | **iqama** | medium |
| Qibla | **Qibla** | check. The plan offers "Alquibla" (the RAE's word). Chosen **Qibla**: it is what Spanish-speaking Muslims and Muslim apps write, it matches the watch, the face and the tab, and it is shorter. Alquibla is listed for the reviewer. |
| Kaaba / Masjid al-Haram | **Kaaba / Masjid al-Haram** | high / medium (also "la Mezquita Sagrada") |
| Makkah / Madinah / Al-Quds | **La Meca / Medina / Al-Quds** | high (Spanish exonyms); Al-Quds kept (Jerusalén). |
| du’a | **dua** (súplica) | medium |
| dhikr | **dhikr** | medium (also "zikr", "recuerdo de Allah") |
| tasbih | **tasbih** | medium |
| Suhoor / Iftar | **Suhur / Iftar** | medium |
| Sunnah | **Sunna** | high |
| Allah | **Allah** (never "Dios") | rule |
| Hijri | **hégira**: "Hijri date" = **fecha de la hégira**; "Hijri calendar" = calendario de la hégira | high (RAE: hégira) |
| Ramadan | **Ramadán** | high (RAE) |
| Zakat al-Fitr | **zakat al-fitr** | medium |
| Laylat al-Qadr | **Laylat al-Qadr** (Noche del Destino) | medium |
| obligatory prayers | **oraciones obligatorias** | high |
| prostration | **postración** (suyud) | high |
| night prayer | **oración nocturna** | high |
| sacrifice | **sacrificio** | high |
| The prayer of Dawud | **La oración de Dawud** | medium (David) |

### Islamic days (`IslamicEvent`, named in core) — check

| English | Spanish |
|---|---|
| Tasu’a | Tasua |
| Day of Ashura | Día de Ashura |
| Ramadan begins | Comienza el Ramadán |
| The last ten nights | Las últimas diez noches |
| Eid al-Fitr | Eid al-Fitr (Fiesta de la ruptura del ayuno) |
| The first ten days of Dhu al-Hiyya | Los primeros diez días de Dhu al-Hiyya |
| Day of Arafah | Día de Arafat |
| Eid al-Adha | Eid al-Adha (Fiesta del sacrificio) |
| Days of Tashreeq | Días de Tashriq |
| The white days | Días blancos |

### Hijri months — check

| # | Full | Short |
|---|---|---|
| 1 | Muharram | Muh. |
| 2 | Safar | Saf. |
| 3 | Rabi’ al-Awwal | Rab. I |
| 4 | Rabi’ al-Thani | Rab. II |
| 5 | Yumada al-Ula | Yum. I |
| 6 | Yumada al-Thania | Yum. II |
| 7 | Rayab | Ray. |
| 8 | Sha’ban | Sha. |
| 9 | Ramadán | Ram. |
| 10 | Shawwal | Shaw. |
| 11 | Dhu al-Qa’da | Dhu Q. |
| 12 | Dhu al-Hiyya | Dhu H. |

### Gregorian months and weekdays (standard Spanish, lower case)

enero, febrero, marzo, abril, mayo, junio, julio, agosto, septiembre, octubre, noviembre, diciembre
(short: ene., feb., mar., abr., may., jun., jul., ago., sept., oct., nov., dic.).
lunes, martes, miércoles, jueves, viernes, sábado, domingo (short: lun., mar., mié., jue., vie., sáb., dom.).
Week starts on Monday (Spain; much of Latin America starts on Sunday: the code takes the region).

## The app's own terms

| English | Spanish |
|---|---|
| Minhad, Minhad Studio, Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged |
| Today / Qibla / Adhan / Settings (tabs) | Hoy / Qibla / Adhan / Ajustes |
| watch face | esfera |
| widget | widget |
| tile / complication | tarjeta / complicación |
| countdown | cuenta atrás (Latin America: cuenta regresiva) |
| alarm | alarma |
| snooze | posponer |
| scenery | paisaje |
| Do Not Disturb | No molestar |
| Alarms & reminders (Android) | Alarmas y recordatorios |
| Allow all the time (Android) | Permitir todo el tiempo |
| Unrestricted (battery) | Sin restricciones |
| Developer options | Opciones de desarrollador |
| calculation method | método de cálculo |
| high-latitude rule | regla de latitudes altas |
| Standard / Hanafi (Asr) | Estándar / Hanafí (shafií, malikí, hanbalí) |
| Adhan opening | inicio del Adhan |

## Strings left out (religious source texts, rule 7)

**None**: no hadith text, translation, du’a wording, narrator chain, book reference or dhikr meaning is in the
resource files translated here (they live in core code). Same judgement calls as French: `adhan_source` and
`source_watch` translated (not religious); `tasbih_round_done_body` translated ("Que Allah lo acepte", a courtesy,
not a quoted du’a; remove if the lead disagrees); `dua_translated_by` = "trad. %1$s" (the text shown is the English
one: plan 4.2). Class C strings (`dua_*`, `day030_do_*`) translated: first for the reviewer.

## Uncertain terms (for the reviewer)

1. Qibla vs Alquibla; Yumu’a vs "oración del viernes".
2. "Salida del sol" (long, 14 letters) and its short form "Salida".
3. Spain vs Latin America: "cuenta atrás" (es-ES) vs "cuenta regresiva"; "móvil" avoided ("teléfono" used).
4. Android/One UI setting names (Información del teléfono, Información de software, Número de compilación,
   Depuración inalámbrica, Notificaciones en directo): from memory.
