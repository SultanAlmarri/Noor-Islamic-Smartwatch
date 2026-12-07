# French (`fr`) glossary — Minhad 0.34 (Beta)

Made by AI (translation helper t2, 7 December 2026), not yet read by a native speaker. French has **no single
Islamic authority** whose timetable every community follows (LANGUAGES_PLAN.md 1.5): the choices below follow the
plan's tables, which use the spelling common in French-language Muslim publications in France (Musulmans de France,
mosque timetables, French-made apps such as Mawaqit), and every one marked **check** must be put to a native reviewer.
Confidence: **high** = standard French; **medium** = in wide use, alternatives exist; **check** = a reviewer decides.

## Register and typography

- Address: **vous** (the convention of iOS/Android in French). Imperatives in the vous form ("Touchez", "Choisissez").
- Sentence case. Apostrophe: typographic ’ (never a bare ', so nothing needs escaping).
- A no-break space (`&#160;`) before `:` `;` `?` `!` and inside « », as French typography requires (the plan notes
  the bundled font lacks the narrow no-break space U+202F, so the ordinary no-break space is used).
- Quotation marks « … ».
- Units: `h`, `min`, `s`, `km`, `Mo` (megabytes), `j` (days, in the Moon's age only).
- Clock: 24 h by default (code); for 12 h, **AM / PM** (CLDR French keeps AM/PM).
- Hijri year mark: **H** ("1448 H"; alternative "AH" = *anno Hegirae*, also seen; chosen: H, shorter and per the plan).

## Prayers (the plan's table, 1.5) — check

| English | French (main) | Short (≤ 7, watch/widgets) | Alternatives and why |
|---|---|---|---|
| Fajr | **Fajr** | Fajr | Sobh (Maghrebi usage, Grande Mosquée de Paris timetables). Fajr is the most widespread in apps. |
| Shuruq (sunrise) | **Chourouq** | Lever | Chourouk, Shourouq; "Lever du soleil" in plain French. Chourouq per the plan. Short form "Lever" (= lever du soleil). |
| Dhuhr | **Dhohr** | Dhohr | Dohr (Paris), Dhouhr, Zuhr. Dhohr per the plan. |
| Asr | **Asr** | Asr | — |
| Maghrib | **Maghrib** | Maghrib | Maghreb (also the region's name, ambiguous: avoided). |
| Isha | **Icha** | Icha | Isha (English spelling, also common). Icha per the plan (French "ch" = sh). |
| Jumu’ah | **Joumou’a** | Joumou’a | Jumu’a, prière du vendredi. Per the plan. |

The words for prayer: **prière** (feminine); "prayer times" = **horaires de prière**; "the prayer" = la prière.
Grammar: French elides *de* before a vowel (d’Asr, d’Icha), so no sentence in the files puts a prayer name after
"de"; frames keep the name on its own ("Asr dans 15 minutes", "%1$s&#160;: c’est l’heure", "Alerte&#160;: %1$s").
Prayer names are used without an article and without gender agreement ("Asr a commencé il y a 20 minutes": the
passé composé with *avoir* does not agree).

## Religious and calendar words

| English | French | Confidence / note |
|---|---|---|
| Adhan | **Adhan** (appel à la prière) | medium. Kept as the tab's name and in "Adhan de La Mecque" style labels; "Azan/Athan" rejected. |
| Iqamah | **iqama** | medium (dua_adhan "jusqu’à l’iqama") |
| Qibla | **Qibla** | high in Muslim usage (French dictionaries: "qibla") |
| Kaaba | **Kaaba** | high |
| Masjid al-Haram | **Masjid al-Haram** | medium (also "la Mosquée sacrée") |
| Makkah / Madinah / Al-Quds | **La Mecque / Médine / Al-Qods** | high for La Mecque and Médine (standard French exonyms; as voice names "La Mecque", "Médine"). Al-Qods: medium (also "Jérusalem"; kept as the app's name of the voice, French spelling Al-Qods). |
| du’a | **dou’a** (invocation) | check. Alternatives: doua, du’a. |
| dhikr | **dhikr** | medium (also "zikr", "rappel") |
| tasbih | **tasbih** | medium |
| Suhoor / Iftar | **Souhour / Iftar** | medium |
| Sunnah | **Sunna** | high |
| Allah | **Allah** (never "Dieu") | rule |
| Hijri | **hégirien / de l’hégire**; "Hijri date" = **date de l’hégire** | high |
| Umm al-Qura | Umm al-Qura | name |
| Zakat al-Fitr | **zakat al-fitr** | medium |
| Laylat al-Qadr | **Laylat al-Qadr** (Nuit du Destin) | medium |
| obligatory prayers | **prières obligatoires** | high |
| prostration | **prosternation** (soujoud) | high |
| night prayer | **prière de la nuit** | high |
| sacrifice (udhiyah) | **sacrifice** | high |
| The prayer of Dawud | **La prière de Dawud** | medium (also "David", "Daoud"; kept the Arabic-derived name as the English does) |

### Islamic days (`IslamicEvent`, named in core) — check

| English | French |
|---|---|
| Tasu’a | Tassou’a |
| Day of Ashura | Jour d’Achoura |
| Ramadan begins | Début du Ramadan |
| The last ten nights | Les dix dernières nuits |
| Eid al-Fitr | Aïd el-Fitr |
| The first ten days of Dhu al-Hijja | Les dix premiers jours de Dhou al-hijja |
| Day of Arafah | Jour d’Arafat |
| Eid al-Adha | Aïd el-Adha (West Africa: Tabaski; France also "Aïd el-Kébir") |
| Days of Tashreeq | Jours de Tachriq |
| The white days | Jours blancs |

### Hijri months (full; short for widgets/complications) — check

| # | Full | Short |
|---|---|---|
| 1 | Mouharram | Mouh. |
| 2 | Safar | Safar |
| 3 | Rabi’ al-awwal | Rab. I |
| 4 | Rabi’ ath-thani | Rab. II |
| 5 | Joumada al-oula | Jou. I |
| 6 | Joumada ath-thania | Jou. II |
| 7 | Rajab | Rajab |
| 8 | Cha’bane | Cha’b. |
| 9 | Ramadan | Ram. |
| 10 | Chawwal | Chaw. |
| 11 | Dhou al-qi’da | Dhou-Q. |
| 12 | Dhou al-hijja | Dhou-H. |

A Hijri date: "24 Joumada al-oula 1448 H" (day, month, year; no article).

### Gregorian months and weekdays (standard French, lower case inside a sentence)

janvier, février, mars, avril, mai, juin, juillet, août, septembre, octobre, novembre, décembre
(short: janv., févr., mars, avr., mai, juin, juil., août, sept., oct., nov., déc.).
lundi, mardi, mercredi, jeudi, vendredi, samedi, dimanche (short: lun., mar., mer., jeu., ven., sam., dim.).
Week starts on Monday. A date: "mercredi 4 novembre 2026".

## The app's own terms

| English | French |
|---|---|
| Minhad, Minhad Studio, Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged |
| Today (tab) / Qibla / Adhan / Settings | Aujourd’hui / Qibla / Adhan / Réglages |
| watch face | cadran |
| widget | widget |
| tile / complication | vignette / complication |
| countdown | compte à rebours |
| alarm | alarme |
| snooze | répéter (Android Clock's word) |
| scenery | paysage |
| Do Not Disturb | Ne pas déranger |
| Alarms & reminders (Android) | Alarmes et rappels |
| Allow all the time (Android) | Toujours autoriser |
| Unrestricted (battery) | Non restreinte |
| Developer options | Options pour les développeurs |
| calculation method | méthode de calcul |
| high-latitude rule | règle des hautes latitudes |
| Standard (Asr) / Hanafi | Standard / Hanafite (school names: chaféite, malékite, hanbalite) |
| sound / alert sound | son / son d’alerte |
| Adhan opening (short Adhan) | début de l’Adhan |

## Strings left out (religious source texts, rule 7)

None of the resource files this helper translates holds a hadith text, a translation of one, a du’a's wording, a
narrator chain, a book reference or a dhikr meaning: those live in core code (`DuaEvidence.kt`, `IslamicDays.kt`,
`Tasbih.kt`), not in these resources. **No string was left out for that reason.**

Judgement calls, recorded for the lead:
- `adhan_source` ("Source", the recording's source) and the watch's `source_watch` ("Set on this watch") have
  "source" in their names but are not religious texts: **translated**.
- `tasbih_round_done_body` ("May Allah accept it", Arabic «تقبّل الله منك») is a conventional courtesy said after
  worship, not a quoted du’a from a text: **translated** ("Qu’Allah l’accepte"). Remove it from the file if the lead
  reads it as du’a wording.
- `dua_translated_by` ("tr. %1$s", the translator of the **English** text shown): translated "trad. %1$s". In the new
  languages the text under it is English, so the plan (4.2) wants "English translation (…)": that is a code/string
  decision for the lead.
- Class C strings (`dua_*` headings, `day030_do_*`) are Minhad's own wording and were translated, with care to keep
  the fiqh meaning (LANGUAGES_PLAN.md 4.2): first on the native reviewer's list.

## Uncertain terms (for the reviewer)

1. Prayer spellings Chourouq / Dhohr / Icha / Joumou’a (vs Chourouk, Dohr, Isha, Jumu’a).
2. "dou’a" vs "du’a"/"doua".
3. The Android/Samsung setting names ("Notifications en direct", "Numéro de version", "Informations sur le
   logiciel", "Débogage sans fil", "Associer un nouvel appareil"): written as the French Android/One UI labels are
   remembered, not read on a device.
4. "répéter" for snooze (Google Clock) vs "rappel"/"snooze".

## Core words (`shared/.../values-fr/strings_core.xml`)

Prayer names, months, weekdays and the Islamic days as in the tables above. Dates per CLDR French, lower case
("mercredi 4 novembre 2026", Hijri "24 Joumada al-oula 1448 H"). Decimal mark ",", percent "45&#160;%", compass
N E S O, heart rate "bpm", steps "pas". "Chourouq" (8 letters) is the only prayer name over 7 letters.

## Pass 2: back-translation of the 40 hardest strings (7 December 2026)

Back-translated literally into English by the same helper and compared with the source. "=" means same meaning.

| String | French → back into English | Verdict |
|---|---|---|
| noor_alert_title | "%1$s: it is time" | = (frame avoids "d’Asr" elision) |
| noor_alert_title_sunrise | "Chourouq · The time of Fajr is over" | = |
| noor_after_title | "%1$s began %2$s ago" | = (*a commencé*: no gender agreement) |
| noor_after_title_sunrise | "Chourouq, %1$s ago" | = (shorter) |
| noor_alarm_before | "%1$s before %2$s" | = |
| noor_remind_title_sunrise | "The time of Fajr ends in %1$s" | = |
| dua_midnight_note | "End of Isha’s preferable time" | = ; fiqh term to confirm (temps préférable / temps choisi) |
| dua_last_third | "The last third of the night" | = |
| dua_dawud_stand | "Pray a third" | = (English "stand" = stand in prayer; made explicit) |
| dua_friday_when | "Friday, from Asr to Maghrib" | = |
| dua_adhan | "At the Adhan, and until the iqama" | = |
| dua_after_prayer | "At the end of the obligatory prayers" | = |
| dua_fasting | "The du’a of the one who fasts" | = |
| day030_do_ramadan | "Fasting, from the sighting of the crescent" | = |
| day030_do_last_ten | "Night prayer, and seeking Laylat al-Qadr" | = |
| day030_do_fitr | "Zakat al-fitr before the prayer · dates before going out · no fasting" | = |
| day030_do_first_ten | "Good deeds · if you will sacrifice, cut neither hair nor nails" | = |
| day030_do_adha | "The prayer, then the sacrifice · no fasting" | = |
| day030_do_tashreeq | "Eating, drinking and remembering Allah · no fasting" | = (pass 2 fixed "invoquer", too narrow) |
| day030_do_white | "Fast of the %1$s, %2$s and %3$s" | = |
| calendar_hijri_note | "A month may begin a day earlier or later by local moon sighting" | = |
| basis_parameters | "The method it is supposed to use; not yet checked against its timetable" | = |
| basis_recognised | "A widely used method: no official timetable is implied here" | = |
| timetable_basis_some | "Its own published times where it gave them; the other days by its method" | = |
| timetable_ramadan_note | "Ramadan: suhoor ends at Fajr, iftar is at Maghrib" | = |
| cd_since | "since %s" | ≈ ("began" dropped; elision-safe) |
| qibla_antipode | "You are opposite Makkah: every direction is almost as short" | = |
| history_o_late | "The phone was asleep: over ten minutes late, so a discreet notice instead" | = |
| history_o_no_settings | "Minhad had no place or settings yet: it could not know which prayer was due" | = |
| adhan_warn_battery | "If an alert comes late, set Minhad’s battery use to «Unrestricted»" | = |
| widget_cd_after | "%1$s at %2$s, %3$s ago" | = |
| moon_find_rises_on | "Rises Friday at 18:20, direction east (90°)" | = (direction words without article: no "au est") |
| support_note | "A one-time payment via Google Play. It unlocks nothing, and it is not a charitable donation." | = |
| studio_edge_over_numbers | "Hour numerals would run into this place: choosing something here replaces them with lines" | = |
| studio_dial_digital | "…Choosing hands or hour numerals removes the digital display" | = |
| noor_alert_sub_locked | "The phone restarted and is not unlocked yet, so your recording cannot be read: the default Adhan played" | = |
| noor_channel_silent_desc | "Prayers set to «Silent», alerts silenced by DND, and the time after a sound ends" | = |
| w032_needs_count_main | "Only if the large number is the time left" | = |
| tasbih_round_done_body | "May Allah accept it" | = |
| a027_delete_prayers | "%1$s will play the Adhan instead" | = |

Other pass-2 corrections: `loc_areas_title` (elision "de Abu Dhabi" → "Zones&#160;: %1$s"), `alarm_none_week` (a
digit removed), `widget_in_days` one = "Demain", the Studio positions (Haut / Supérieur / Centre / Inférieur / Bas),
`timetable_title` = "Horaires".
