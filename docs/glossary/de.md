# German (`de`) glossary — Minhad 0.34 (Beta)

Made by AI (translation helper t2, 7 December 2026), not yet read by a native speaker. German has **no single
Islamic authority** (LANGUAGES_PLAN.md 1.5). Two spelling traditions exist: the international transliteration
(Fajr, Dhuhr, Isha) used by most apps and many mosques, and German phonetic spelling (Fadschr, Zuhr, Ischa, used by
the ZMD-style German Muslim press and by scholarship, DMG). Turkish-rooted mosques (DITIB) use the Turkish names
(İmsak, Öğle…). The prayer names follow the plan's table (international spelling); the months follow the plan's
German forms (with ʿ written as ’: the modifier letter ʿ may be missing from the font). Confidence marks: **high**,
**medium**, **check** (a reviewer decides).

## Register and typography

- Address: **Sie** (the convention of iOS/Android in German). Imperatives in the Sie form ("Tippen Sie", or the
  short infinitive style of German UI labels: "Standort wählen").
- Nouns capitalised as German requires; otherwise sentence case. Apostrophe ’.
- Quotation marks „…“.
- Units: `h`, `min`, `s`, `km`, `MB` (SI symbols, short enough for the widgets; "Std."/"Min." were considered and
  rejected for width), `T` (days, in the Moon's age only).
- Clock: 24 h by default (code); for 12 h **AM / PM** (CLDR German).
- Hijri year mark: **n. H.** ("1448 n. H.", "nach der Hidschra") per the plan; alternative "AH". check.
- Ordinal day with a dot: "4. November 2026", "24. Dschumada l-ula".

## Prayers (plan 1.5) — check

| English | German (main) | Short (≤ 7) | Alternatives and why |
|---|---|---|---|
| Fajr | **Fajr** | Fajr | Fadschr (phonetic), Sabah (Turkish). |
| Shuruq | **Sonnenaufgang** | Aufgang | Schuruq. Plain German as in most German timetables; "Aufgang" for the narrow places. |
| Dhuhr | **Dhuhr** | Dhuhr | Zuhr, Duhr, Öğle. |
| Asr | **Asr** | Asr | Assr, İkindi. |
| Maghrib | **Maghrib** | Maghrib | Akşam. |
| Isha | **Isha** | Isha | Ischa, Yatsı. |
| Jumu’ah | **Freitagsgebet** | Freitag | Dschumu’a. Plain German per the plan; long (marked `<!-- long -->`). |

Word for prayer: **Gebet** (neuter); "prayer times" = **Gebetszeiten**. Prayer names are used without article
("Zeit für Asr", "15 Minuten vor Fajr", "seit Asr"). German prepositions vor/nach/seit take the dative; the inserted
durations ("15 Minuten", "1 Stunde", "2 Stunden") have the same form in the dative, so the frames stay grammatical.

## Religious and calendar words

| English | German | Confidence / note |
|---|---|---|
| Adhan | **Adhan** (Gebetsruf) | medium. Kept as the tab's name; "Gebetsruf" used in explanations where clearer. |
| Iqamah | **Iqama** | medium |
| Qibla | **Qibla** (Gebetsrichtung) | medium; "Qibla" kept as the tab's name. |
| Kaaba / Masjid al-Haram | **Kaaba / Masjid al-Haram** (Heilige Moschee) | high / medium |
| Makkah / Madinah / Al-Quds | **Mekka / Medina / Al-Quds** | high for Mekka, Medina (German exonyms); Al-Quds kept (Jerusalem). |
| du’a | **Dua** (Bittgebet) | medium |
| dhikr | **Dhikr** | medium (also Zikr) |
| tasbih | **Tasbih** | medium |
| Suhoor / Iftar | **Suhur / Iftar** | medium |
| Sunnah | **Sunna** | high |
| Allah | **Allah** (never "Gott") | rule |
| Hijri | **Hidschri-**: "Hijri date" = **Hidschri-Datum**, "Hijri calendar" = **Hidschri-Kalender** | check (Duden: Hidschra). Alternatives: "islamisches Datum", "Hijri-Datum". |
| Zakat al-Fitr | **Zakat al-Fitr** | medium |
| Laylat al-Qadr | **Lailat al-Qadr** (Nacht der Bestimmung) | medium |
| obligatory prayers | **Pflichtgebete** | high |
| prostration | **Niederwerfung** (Sudschud) | high |
| night prayer | **Nachtgebet** | high |
| sacrifice | **Opfer** | high |
| The prayer of Dawud | **Das Gebet Dawuds** | medium (David) |

### Islamic days (`IslamicEvent`, named in core) — check

| English | German |
|---|---|
| Tasu’a | Tasu’a |
| Day of Ashura | Aschura-Tag |
| Ramadan begins | Beginn des Ramadan |
| The last ten nights | Die letzten zehn Nächte |
| Eid al-Fitr | Fest des Fastenbrechens (short: Eid al-Fitr; Turkish-rooted: Ramadanfest/Bayram) |
| The first ten days of Dhu l-Hiddscha | Die ersten zehn Tage des Dhu l-Hiddscha |
| Day of Arafah | Tag von Arafat |
| Eid al-Adha | Opferfest (Eid al-Adha) |
| Days of Tashreeq | Taschriq-Tage |
| The white days | Weiße Tage |

### Hijri months — check

| # | Full | Short |
|---|---|---|
| 1 | Muharram | Muh. |
| 2 | Safar | Saf. |
| 3 | Rabi’ al-awwal | Rab. I |
| 4 | Rabi’ ath-thani | Rab. II |
| 5 | Dschumada l-ula | Dsch. I |
| 6 | Dschumada th-thaniya | Dsch. II |
| 7 | Radschab | Radsch. |
| 8 | Scha’ban | Scha. |
| 9 | Ramadan | Ram. |
| 10 | Schawwal | Schaw. |
| 11 | Dhu l-Qa’da | Dhu Q. |
| 12 | Dhu l-Hiddscha | Dhu H. |

Alternatives in wide use: Jumada al-Ula, Rajab, Sha’ban, Shawwal, Dhul-Hijja (international spelling).

### Gregorian months and weekdays (standard German)

Januar, Februar, März, April, Mai, Juni, Juli, August, September, Oktober, November, Dezember
(short: Jan., Feb., März, Apr., Mai, Juni, Juli, Aug., Sept., Okt., Nov., Dez.).
Montag, Dienstag, Mittwoch, Donnerstag, Freitag, Samstag, Sonntag (short: Mo., Di., Mi., Do., Fr., Sa., So.).
Week starts on Monday. A date: "Mittwoch, 4. November 2026".

## The app's own terms

| English | German |
|---|---|
| Minhad, Minhad Studio, Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged |
| Today / Qibla / Adhan / Settings (tabs) | Heute / Qibla / Adhan / Einstellungen |
| watch face | Zifferblatt |
| widget | Widget |
| tile / complication | Kachel / Komplikation |
| countdown | Countdown |
| alarm | Wecker (as Android's Clock app) |
| snooze | Schlummern |
| scenery | Landschaft |
| Do Not Disturb | Nicht stören |
| Alarms & reminders (Android) | Wecker und Erinnerungen |
| Allow all the time (Android) | Immer zulassen |
| Unrestricted (battery) | Nicht eingeschränkt |
| Developer options | Entwickleroptionen |
| calculation method | Berechnungsmethode |
| high-latitude rule | Regel für hohe Breiten |
| Standard / Hanafi (Asr) | Standard / Hanafitisch (Schafiiten, Malikiten, Hanbaliten) |
| Adhan opening | Anfang des Adhan |

## Strings left out (religious source texts, rule 7)

**None**: no hadith text, translation, du’a wording, narrator chain, book reference or dhikr meaning is in the
resource files translated here (they live in core code). Same judgement calls as French: `adhan_source` and
`source_watch` translated (not religious); `tasbih_round_done_body` translated ("Möge Allah es annehmen", a
courtesy, not a quoted du’a; remove if the lead disagrees); `dua_translated_by` = "Übers. %1$s" (the text shown
is the English one: see plan 4.2). Class C strings (`dua_*`, `day030_do_*`) translated: first for the reviewer.

## Uncertain terms (for the reviewer)

1. International (Fajr, Dhuhr, Isha) vs phonetic (Fadschr, Zuhr, Ischa) prayer names; and the months, which follow
   the plan's phonetic forms: consistent with each other? A reviewer may prefer one system throughout.
2. "Freitagsgebet" (long) vs "Dschumu’a".
3. "Hidschri-Datum" vs "islamisches Datum"/"Hijri-Datum".
4. "Wecker" vs "Alarm" for the app's own prayer alarms (chosen: Wecker, as Android's Clock).
5. Android/One UI setting names (Telefoninfo, Softwareinformationen, Buildnummer, Debugging über WLAN, Live-Benachrichtigungen): from memory.
