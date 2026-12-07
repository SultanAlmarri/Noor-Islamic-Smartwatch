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
| 2 | Safar | Safar |
| 3 | Rabi’ al-awwal | Rab. I |
| 4 | Rabi’ ath-thani | Rab. II |
| 5 | Dschumada l-ula | Dsch. I |
| 6 | Dschumada th-thaniya | Dsch. II |
| 7 | Radschab | Radsch. |
| 8 | Scha’ban | Scha’b. |
| 9 | Ramadan | Ram. |
| 10 | Schawwal | Schaw. |
| 11 | Dhu l-Qa’da | Dhul-Q. |
| 12 | Dhu l-Hiddscha | Dhul-H. |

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

## Core words (`shared/.../values-de/strings_core.xml`)

Dates: "Mittwoch, 4. November 2026", "4.–6. Nov.", Hijri "24. Dschumada l-ula 1448 n. H.". Decimal mark ",",
percent "45&#160;%", compass N O S W, heart rate "S/min" (Schläge pro Minute; "bpm" also seen), steps "Schritte",
Palestine = "Palästina". **"Sonnenaufgang" (13 letters) and "Freitagsgebet" are long for complications and small
widgets**; the core file has one form per prayer, so the lead should check the watch renders (or add a short form:
"Aufgang").

## Pass 2: back-translation of the 40 hardest strings (7 December 2026)

| String | German → back into English | Verdict |
|---|---|---|
| noor_alert_title | "Time for %1$s" | = |
| noor_alert_title_sunrise | "Sunrise · The Fajr time is over" | = |
| noor_after_title | "%1$s began %2$s ago" | = (vor + dative: "vor 15 Minuten", "vor 1 Stunde") |
| noor_after_title_sunrise | "Sunrise was %1$s ago" | = |
| noor_alarm_before | "%1$s before %2$s" | = |
| noor_remind_title_sunrise | "The Fajr time ends in %1$s" | = |
| dua_midnight_note | "End of the preferred time for Isha" | = |
| dua_last_third | "The last third of the night" | = |
| dua_dawud_stand | "Pray a third" | = (stand in prayer, made explicit) |
| dua_friday_when | "Friday, from Asr to Maghrib" | = |
| dua_adhan | "At the Adhan and until the iqama" | = |
| dua_after_prayer | "At the end of the obligatory prayers" | = |
| dua_fasting | "The du’a of the one fasting" | = |
| day030_do_ramadan | "Fasting, from the sighting of the crescent moon" | = |
| day030_do_last_ten | "Night prayer and the search for Laylat al-Qadr" | = |
| day030_do_fitr | "Zakat al-Fitr before the prayer · dates before going out · no fasting" | = |
| day030_do_first_ten | "Good deeds · whoever wants to sacrifice cuts neither hair nor nails" | = (indicative used as a rule; a reviewer may prefer "schneidet … nicht") |
| day030_do_adha | "The prayer, then the sacrifice · no fasting" | = |
| day030_do_tashreeq | "Eating, drinking and the remembrance of Allah · no fasting" | = |
| day030_do_white | "Fasting on the 13th, 14th and 15th" | = |
| calendar_hijri_note | "A month can begin a day earlier or later depending on local moon sighting" | = |
| basis_parameters | "The method it uses according to its documentation; not yet checked against its timetable" | = |
| basis_recognised | "A widely used method: it stands for no official timetable" | = (pass 2 reworded) |
| timetable_basis_some | "Its own published times where it gave some; the other days by its method" | = |
| timetable_ramadan_note | "Ramadan: Suhur ends with Fajr, Iftar is at Maghrib" | = |
| cd_since | "since the beginning of %s" | = |
| qibla_antipode | "You are opposite Mecca: every direction is almost equally short" | = |
| history_o_late | "The phone was idle: over ten minutes late, so a quiet notice instead" | = |
| history_o_no_settings | "Minhad had no location and no settings yet and so could not know which prayer was due" | = |
| adhan_warn_battery | "If an alert comes late, set Minhad’s battery use to „Not restricted“" | = |
| widget_cd_after | "%1$s at %2$s, %3$s ago" | = |
| moon_find_rises_on | "Rises on Friday at 18:20 in the east (90°)" | = (im + Osten: all directions masculine) |
| support_note | "A one-time payment via Google Play. It unlocks nothing and is not a charitable donation." | = |
| studio_edge_over_numbers | "Hour numbers would jut into this place: if you choose something here, they become lines" | = |
| studio_dial_digital | "…If you choose hands or hour numbers, the digits go" | = |
| noor_alert_sub_locked | "The phone was restarted and is not unlocked yet, so your recording cannot be read: the default Adhan played" | = |
| noor_channel_silent_desc | "Prayers set to „Silent“, alerts muted by DND and the time after a sound ends" | = |
| w032_needs_count_main | "Only if the large number is the remaining time" | = |
| tasbih_round_done_body | "May Allah accept it" | = |
| a027_delete_prayers | "For %1$s the Adhan will be played instead" | = (pass 2 reworded) |

Other pass-2 corrections: `adhan_device_both` "Beide", `a027_delete_sunrise`, `history_o_stopped` (wrong pronoun),
`face_design_dial` "Analog" (was "Skala"), `ago_days` "vor %1$s T." (no wrong plural after 1).
