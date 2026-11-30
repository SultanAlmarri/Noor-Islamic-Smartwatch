# More languages for Minhad: the plan for 0.34 (30 November 2026)

The owner, 30 November 2026: "I want to add more languages to the app. Look at the most popular Muslim languages or
most popular languages in the world. Or maybe you could add all the languages in the world. Do what you see fit."

This is a plan, not work done. No code was changed and Gradle was not run. What was done to write it:

- the code was read (phone, watch, `core/prayer`, `alerts`, `face`, the tools) and counted with `grep`;
- the bundled fonts were opened with Python fontTools and their character tables read;
- one address was opened on the internet: the list of editions of the open hadith dataset the app's English
  translations were read from (`cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions.json`), to see which languages
  it carries and whether it names their translators.

Everything else (numbers of speakers, each language's religious terms, what Android and Play do) is **from the
author's own knowledge and is marked as an estimate or "to check"**. No native speaker has seen any of it. Where a term
is uncertain it says so; nothing here should be copied into the app without the glossary step of section 5.

---

## 0. The short version, for the owner

**Recommendation.** Do not add "all the languages in the world". Add nine in 0.34, done properly, then more in waves.
A language that reads like a machine wrote it, or that calls a prayer by a name nobody in that country uses, makes the
whole app look careless, and in an app about prayer that costs trust. Nine languages done to a standard a native
speaker respects reach roughly two thirds of the world's Muslims in a language they read (estimate); a hundred
machine-translated ones would add little reach and a lot of embarrassment.

**The nine (with English and Arabic, eleven):**

- Wave 1A, Latin letters, lowest risk: **Indonesian, Malay, Turkish, French, German, Spanish**.
- Wave 1B, a new alphabet or a new font: **Russian, Urdu, Bengali**.
- **Persian is moved to the second wave**, first in line (reasons in section 1.3: Iran's own calendar, and a question
  about religious content that is yours to answer).

**What is yours to decide** (each has a recommendation; details in the sections named):

| # | Decision | Recommendation |
|---|---|---|
| 1 | The list and the order (1.2) | the nine above; Persian first in wave 2 |
| 2 | Hadith in the new languages (4) | never our own translation. Show the Arabic, and under it a **published** translation in that language only where its publisher is known and it was checked twice; otherwise the published English one, labelled as English. Today that means: Arabic + English for every new language until the research of 4.3 is done |
| 3 | Prayer names (1.5) | each country's own established names (Turkish İmsak, Öğle...; Indonesian Subuh, Zuhur...), following its religious authority; not Arabic names in Latin letters everywhere |
| 4 | Translations without native reviewers (5) | ship them marked "Beta" inside the app, say honestly how they were made, add "Suggest a correction" (an e-mail, works offline). **Do not ship Urdu or Bengali, and do not translate the Play listing into any language, until one native speaker has reviewed it** |
| 5 | Urdu letters (3.3) | Naskh (the app's own typeface, which already has every Urdu letter) in 0.34; ask the Urdu reviewer about Nastaliq before promising more |
| 6 | Size (3.5) | accept about +1.5 to 2 MB on the phone and about +1 MB on the watch (estimates) for fonts and texts; it gives back what 0.33 saved, for nine languages |
| 7 | The privacy policy (2.11) | translate it for every language shipped, with a line that the English text is the binding one |

**What I am least sure of:** the exact spellings each community prefers (section 1.5 marks every one), whether a
watch has letters for Bengali at all (3.4), and how long the per-language picture tests will take on the small cloud
machine (7.4).

---

## 1. Which languages, in which waves, and why

### 1.1 The ranking

Figures are **rough estimates from memory**, rounded, not read from a source in this session. "Muslims who read it"
means people for whom it is a language of school, signs and phones, not only a mother tongue (most Pakistanis read
Urdu, most Indonesians read Indonesian, whatever they speak at home).

| Language | Muslims who read it (estimate) | Where | Phones and watches there | Wave |
|---|---|---|---|---|
| Arabic | ~380 million | Arab world | in the app | done |
| English | second language of perhaps 300 million Muslims | South Asia, Nigeria, diaspora | in the app | done |
| Indonesian | ~230 million | Indonesia | very large Android market; Galaxy Watch sold widely | 1A |
| Urdu | ~200 million (most as a second language) | Pakistan, India, Gulf workers | large Android market; few watches | 1B |
| Bengali | ~190 million | Bangladesh, West Bengal, Assam | large Android market; few watches | 1B |
| French | ~100 million as a main written language, more as a second | West and Central Africa, Maghreb (beside Arabic), France (~6 million) | Africa: Android; France: many watches | 1A |
| Turkish | ~80 million | Türkiye, Germany, Cyprus | large Android market; many watches | 1A |
| Persian | ~100 million (Iran ~85, Afghanistan's Dari readers) | Iran, Afghanistan | Play works poorly in Iran | 2 (first) |
| Hausa | ~70 million | northern Nigeria, Niger | Android, low-cost phones | 2 |
| Russian | ~20 million as a first language, perhaps 60 million reach | Russia's Muslims; Central Asia and the Caucasus as the shared language | Android; watches in Russia and Kazakhstan | 1B |
| Hindi (Devanagari) | perhaps 60 to 100 million of India's ~200 million Muslims (very uncertain) | India | very large Android market | 2 |
| Pashto | ~55 million | Afghanistan, Pakistan | Android | 2 |
| Swahili | perhaps 30 to 40 million (uncertain) | Tanzania, Kenya, eastern Congo | Android | 2 |
| Uzbek | ~33 million | Uzbekistan | Android | 2 |
| Kurdish (Sorani, Kurmanji) | ~30 million | Iraq, Türkiye, Iran, Syria | Android | 2 |
| Azerbaijani | ~10 million in Latin letters (Iran's Azeris read Persian) | Azerbaijan | Android | 2 |
| Malay | ~25 million | Malaysia, Brunei, Singapore | strong market; many watches | 1A |
| Somali | ~22 million | Somalia, Ethiopia, Kenya, diaspora | Android | 2 |
| Kazakh | ~13 million | Kazakhstan | Android, watches | 2 |
| Malayalam / Tamil | ~10 / ~7 million Muslims | Kerala; Tamil Nadu, Sri Lanka, Malaysia | Android | 2 |
| German | ~6 million Muslims (Germany, Austria, Switzerland) | | wealthy market; **many Wear OS watches** | 1A |
| Albanian / Bosnian | ~4.5 / ~2 million | Balkans, diaspora | Android | 2 |
| Spanish | ~3 to 4 million Muslims; the world's 4th language | Spain, Latin America | large store reach | 1A |
| Italian / Dutch / Portuguese | ~2.5 / ~1.3 / ~6 million (Mozambique) | | store reach | 2 |
| Chinese (Simplified) | Hui ~11 million | China | no Google Play in mainland China | 3 |

Not planned, with the reason: Western Punjabi, Sindhi, Javanese, Sundanese (their readers read Urdu or Indonesian on
a phone); Uyghur (no store reach); Tajik, Kyrgyz, Turkmen, Tatar, Chechen (served by Russian first; wave 3); Amharic,
Oromo, Yoruba, Wolof, Fula (wave 3: no way today to check a translation's quality).

### 1.2 The waves

**Wave 1A (0.34): Indonesian (`in`), Malay (`ms`), Turkish (`tr`), French (`fr`), German (`de`), Spanish (`es`).**
Latin letters, left to right, Western digits. Five of the six need no new font (measured, section 3.1); Turkish needs
five letters added. The religious terms of Indonesian, Malay and Turkish are fixed by a state authority the app
already follows for the prayer times (Kemenag, JAKIM, Diyanet), so the glossary has something to stand on. German,
French and Spanish are where Wear OS watches are most common among Muslims outside the Gulf.

**Wave 1B (0.34, same release if the reviews are done; otherwise 0.34.1): Russian (`ru`), Urdu (`ur`), Bengali (`bn`).**
Each brings something new: Russian a new alphabet and four plural forms; Urdu a second right-to-left language with
its own digits; Bengali a tall script, its own digits, and a font the app does not have. They are in the first wave
because Urdu and Bengali are the second and third largest Muslim readerships after Indonesian. They are **gated**:
Urdu and Bengali do not ship without a native review (section 5.5).

**Wave 2 (0.35 and later), in this order:** Persian, Hausa, Hindi, Pashto, Swahili, Uzbek, Kurdish (Sorani in Arabic
letters, Kurmanji in Latin), Azerbaijani, Kazakh, Somali, Bosnian, Albanian, Portuguese, Italian, Dutch, Malayalam,
Tamil. Each needs a native reviewer before it ships; for most of them a machine translation cannot be checked well
enough by another machine.

**Wave 3:** Chinese, Tajik, Tatar, Kyrgyz, Amharic, Yoruba and the rest, as reviewers appear.

**"All the languages in the world":** no. The app has about 1,250 texts and about 5,100 words (counted, section 2),
religious terms that differ by country, and layouts fitted to the pixel. Two hundred languages would be two hundred
unreviewed translations. What the architecture of section 2.12 gives instead: after 0.34, adding a language is adding
files, not changing code, so a volunteer's reviewed translation can go in within a day.

### 1.3 Why Persian waits

1. **Iran and Afghanistan do not use the Gregorian calendar.** Their civil calendar is the Solar Hijri one (Farvardin,
   Ordibehesht...; in Afghanistan with other month names: Hamal, Sawr...). A Persian app that shows "30 November" is
   second-rate there. The app has the Gregorian and the lunar Hijri calendars only; a third calendar touches the date
   sheet, the month's timetable, the widgets and the watch.
2. **A question that is the owner's.** The evidence the app shows is from the Sunni collections, graded by Sunni
   scholars (his standard, `docs/DUA_TIMES.md`). Persian is read mostly in Iran, where most people are Shia: "Ashura:
   fasting" and the rest of the Islamic days' page would read as another school's teaching. Afghanistan's Dari readers
   are mostly Sunni (Hanafi) and call the prayers by other names (پیشین، دیگر، شام، خفتن). Whether Minhad in Persian is
   for Iran, for Afghanistan, or shows the Islamic days at all, is his to decide.
3. Persian digits and the letters are no obstacle: the bundled font has them all (3.1).

### 1.4 Each first-wave language: script, digits, clock, week, plurals

Android's resource folder is given because two are traps: Indonesian is `values-in` (Android's old code; `Locale`
answers "in" on older Android and "id" on newer: code must accept both), and the plural forms a folder must hold
differ.

| | Script, direction | Digits by default → also offered | Clock by default | Week starts | Plural forms | Font today |
|---|---|---|---|---|---|---|
| English (now) | Latin, LTR | Western → Arabic-Indic (kept) | 12 h | Sunday | one, other | complete |
| Arabic (now) | Arabic, RTL | Western → Arabic-Indic ٠١٢٣ | 12 h | by country | zero, one, two, few, many, other | complete |
| Indonesian `in` | Latin, LTR | Western | 24 h | Sunday | other | complete |
| Malay `ms` | Latin, LTR | Western | 12 h | Monday | other | complete |
| Turkish `tr` | Latin, LTR | Western | 24 h | Monday | one, other | **5 letters missing** (ğ Ğ ş Ş İ) |
| French `fr` | Latin, LTR | Western | 24 h | Monday | one, many, other | complete but the narrow no-break space |
| German `de` | Latin, LTR | Western | 24 h | Monday | one, other | complete |
| Spanish `es` | Latin, LTR | Western | 24 h (Spain) | Monday | one, many, other | complete |
| Russian `ru` | Cyrillic, LTR | Western | 24 h | Monday | one, few, many, other | **no Cyrillic at all** |
| Urdu `ur` | Arabic, RTL | Western → Urdu ۰۱۲۳ | 12 h | Sunday | one, other | complete (Naskh; see 3.3) |
| Bengali `bn` | Bengali, LTR | **Bengali ০১২৩** → Western | 12 h | Sunday | one, other | **none** |
| (Persian `fa`) | Arabic, RTL | **Persian ۰۱۲۳** → Western | 24 h | Saturday | one, other | complete |

Notes and recommendations:

- **Digits.** Today the setting is Western or Arabic-Indic, Western by default in both languages, and chosen
  independently of the language (`Formatter`, "numerals chosen independently of the language"). Keep that idea: the
  default comes from the language (the table above follows the Unicode consortium's defaults as I remember them:
  Bengali and Persian use their own digits, Urdu in Pakistan and every Latin and Cyrillic language use Western ones),
  and the Numerals row offers "Western" and the language's own. English and Arabic keep Western as their default, so
  nothing changes for today's users. Urdu and Persian digits are the same Unicode characters (U+06F0 to U+06F9) with
  different shapes for 4, 6 and 7: the bundled font draws the Urdu shapes only when the text is marked as Urdu
  (its `locl` feature has an Urdu entry: measured), so every text must carry its language (2.12).
- **A trap found while reading:** to Unicode's rules for mixed right-to-left text, Arabic-Indic digits (٠ to ٩) are
  "Arabic numbers" but Persian/Urdu digits (۰ to ۹) are "European numbers", like Western ones. `Formatter.bidiJoin`
  and the notification's marks were tuned for the first kind (0.32's "°٢٥٩" bug). Urdu needs its own checks, not a
  copy of Arabic's.
- **Clock.** Today a new installation shows 12 h whatever the phone says. Recommended for 0.34: a new installation
  takes the phone's own 12/24 setting (`DateFormat.is24HourFormat`), the best sign of what its owner reads; the
  table's column is only the fallback (the watch set up alone). People who already have the app keep what they see
  (write the present value into their settings on upgrade, then change the default).
- **AM and PM.** Arabic has ص and م written into the code. Malay writes PG and PTG, Turkish ÖÖ and ÖS, Spanish
  a. m. and p. m.; Urdu and Bengali have no short form everyone uses (the Unicode data keeps "AM"/"PM" for both, as I
  remember it; Bengali media write সকাল, বিকাল, রাত). To check per language in the glossary step; where there is no
  good short form, the 12-hour time needs a second look in the narrow places (widgets, the watch).
- **The time separator** stays ":" everywhere, countdown included (Indonesian's formal "17.05" is not what its prayer
  timetables print).
- **Week start.** Today it comes from the *language* (`WeekFields.of(f.locale)` in `CalendarPicker.kt:311`,
  `AlarmScreen.kt:392`, `AdhanComponents.kt:544`), which is wrong in principle (Arabic in the UAE and in Morocco start
  on different days; English in Britain on Monday). With eleven languages it should come from the phone's region.
- **Plurals.** Checked: the app uses `plurals` correctly today. All 17 plural texts (13 phone, 2 watch, 2 alerts) have
  `one, other` in English and all six forms in Arabic, and the code always goes through `getQuantityString` (28
  calls). Russian needs `one, few, many, other` (1 минута, 2 минуты, 5 минут, 1,5 минуты); French and Spanish need
  `many` only for millions (harmless to give). A test must hold each language to its own set (7.3).
- **Grammatical case, the hard part.** Several sentences put a prayer's name into a frame: `noor_alarm_before`
  ("%1$s before %2$s"), `noor_remind_title` ("%1$s in %2$s"), `noor_after_title`, `dua_friday_when`. In Russian the
  name changes its ending (до Фаджр**а**, до Иш**и**), in Turkish it takes a suffix that depends on its vowels
  (İkindi'**den** önce, Akşam'**dan** önce), in Bengali too (ফজর**ের** আগে). Two remedies, both needed: (a) write
  frames that keep the name on its own ("Asr · in 15 minutes": Аср · через 15 минут); (b) where a sentence is wanted,
  the glossary carries each prayer's name in the forms that language needs (name, "before ...", "after ...") as
  arrays of seven (six events and Jumu'ah). German, French, Spanish, Indonesian, Malay and Urdu need (a) only.
- **Grammatical gender** matters little here (the app does not address the user by gender), except Arabic, already
  written, and Russian/French/Spanish past participles ("Fajr began 20 minutes ago": начался/началась agree with the
  prayer's gender: Иша is feminine). Remedy (a) again: frames without a verb that agrees.
- **Dates.** `Formatter.gregorianDate` builds "4 November 2026" by joining day, month and year with spaces and takes
  the month in its *standalone* form. German needs "4. November 2026", Spanish "4 de noviembre de 2026", Russian the
  month in the genitive ("4 ноября", not "4 ноябрь": the standalone form is wrong inside a date). Dates must come from
  one pattern per language with the month in the right form (2.12).
- **Capitals.** The app writes section headers in capitals with `uppercase()` (12 places in the phone, `WearText.caps`
  on the watch), which uses no language: Turkish "ikindi" would become "IKINDI" instead of "İKİNDİ". Urdu, Bengali and
  Arabic have no capitals; German ß and French accents need the language's rules.

### 1.5 The names: prayers, sunrise, Friday

**Rule proposed:** each language uses the names its own Muslims use, as its main religious authority prints them in
its timetables. Where there is no such authority (German, French, Spanish, Russian), the usage of the largest
Islamic bodies writing in that language. Communities differ in every language; the last column says where, and
"check" means **I am not sure and it must be confirmed in the glossary step before a single string is translated**.

| | Fajr | Sunrise | Dhuhr | Asr | Maghrib | Isha | Friday | Follows / where communities differ |
|---|---|---|---|---|---|---|---|---|
| English (now) | Fajr | Shuruq | Dhuhr | Asr | Maghrib | Isha | Jumu’ah | the app today |
| Arabic (now) | الفجر | الشروق | الظهر | العصر | المغرب | العشاء | الجمعة | the app today |
| Indonesian | Subuh | Terbit | Zuhur | Asar | Magrib | Isya | Jumat | the official dictionary's spelling (KBBI). Everyday spelling differs widely: Dzuhur/Dhuhur/Zhuhur, Ashar, Maghrib, Isya'. **Check which spelling Kemenag's own timetable prints** and follow that |
| Malay | Subuh | Syuruk | Zohor | Asar | Maghrib | Isyak | Jumaat | JAKIM (e-Solat) and MUIS in Singapore; Brunei spells some differently |
| Turkish | İmsak | Güneş | Öğle | İkindi | Akşam | Yatsı | Cuma | Diyanet's timetable. The first *prayer* is "Sabah"; Diyanet's timetable labels its *time* "İmsak". Recommended: İmsak in the timetable, as Diyanet; a reviewer should confirm the alert's wording ("Sabah namazı vakti") |
| French | Fajr | Chourouq | Dhohr | Asr | Maghrib | Icha | Joumou’a | **check.** No single authority. Maghrebi usage also has Sobh, Dohr, Maghreb; West Africa has its own (Tabaski for Eid al-Adha in Senegal). Candidates to put to a reviewer |
| German | Fajr | Sonnenaufgang | Dhuhr | Asr | Maghrib | Isha | Freitagsgebet | **check.** No single authority. Two traditions: the international spelling (here) and German phonetic spelling (Fadschr, Assr, Ischa); Turkish-rooted mosques use the Turkish names |
| Spanish | Fajr | Salida del sol | Dhuhr | Asr | Maghrib | Isha | Yumu’a | **check.** International spelling here; Spanish phonetic spelling exists (Fayr, Duhr, Magrib). I do not know which Spain's Islamic Commission prints |
| Russian | Фаджр | Восход | Зухр | Аср | Магриб | Иша | Джума | Russian-language usage of the muftiates as I know it. Tatar, Bashkir and Central Asian languages have their own names, but in Russian text these are standard. The word for the prayer is "намаз" |
| Urdu | فجر | طلوعِ آفتاب | ظہر | عصر | مغرب | عشاء | جمعہ | universal in Pakistan and India. Not "اشراق" for sunrise: that is a voluntary prayer after it |
| Bengali | ফজর | সূর্যোদয় | যোহর | আসর | মাগরিব | এশা | জুমা | Islamic Foundation Bangladesh's usage as I know it. Spellings vary (জোহর, আছর, ইশা, জুমআ): **check** the Foundation's timetable |
| (Persian) | صبح | طلوع آفتاب | ظهر | عصر | مغرب | عشا | جمعه | Iran. Afghanistan (Dari): بامداد، پیشین، دیگر، شام، خفتن |

A complication on a watch face may show about seven characters: "Sonnenaufgang" and "Salida del sol" do not fit. The
glossary needs a **short form** of every name for the watch and the smallest widgets (German "Aufgang"? Spanish
"Alba"? French "Lever"?: for the reviewers).

An option worth offering later, not in 0.34: "Prayer names: local / Arabic", for the German Turk who wants "Öğle" and
the Indonesian who prefers "Dzuhur". One good default first.

### 1.6 The other religious and calendar words

| | The prayer / "prayer times" | Qibla | Adhan | Tasbih | Suhoor / Iftar | Du’a | Hijri year mark |
|---|---|---|---|---|---|---|---|
| Indonesian | salat (everyday: shalat, sholat) / Jadwal Salat | Kiblat | Azan (everyday: Adzan) | Tasbih | Sahur / Buka puasa | Doa | H |
| Malay | solat / Waktu Solat | Kiblat | Azan | Tasbih | Sahur / Berbuka puasa | Doa | H |
| Turkish | namaz / Namaz Vakitleri | Kıble | Ezan | Tesbih (the counter: "Zikirmatik" in speech) | Sahur / İftar | Dua | H. |
| French | prière / Horaires de prière | Qibla | Adhan (appel à la prière) | Tasbih | Souhour / Iftar | Dou’a (invocation) | H |
| German | Gebet / Gebetszeiten | Qibla (Gebetsrichtung) | Adhan (Gebetsruf) | Tasbih | Suhur / Iftar | Dua (Bittgebet) | n. H. |
| Spanish | oración / Horarios de oración | Alquibla (also Qibla) | Adhan (llamada a la oración) | Tasbih | Suhur / Iftar | Dua (súplica) | H |
| Russian | намаз / Время намаза | Кибла | Азан | Тасбих | Сухур / Ифтар | Дуа | г. х. |
| Urdu | نماز / اوقاتِ نماز | قبلہ | اذان | تسبیح | سحری / افطار | دعا | ھ |
| Bengali | নামাজ / নামাজের সময়সূচি | কিবলা | আজান | তাসবিহ | সেহরি / ইফতার | দোয়া | হিজরি |

Uncertain here: every French, German and Spanish spelling (several are in use); Indonesian salat/shalat/sholat (a
real argument among Indonesians: follow Kemenag); Bengali নামাজ/নামায and আজান/আযান; the Hijri year marks. "Allah"
stays "Allah" in every language (never Dieu, Gott, Бог), and ﷺ stays as it is. Suhoor and Iftar are not words the app
shows today; they are in the glossary for when it does.

**The Hijri months** (1 to 12):

| | |
|---|---|
| Indonesian (KBBI; everyday spellings differ: Muharram, Rabiul Awal, Sya'ban, Ramadhan, Dzulhijjah) | Muharam, Safar, Rabiulawal, Rabiulakhir, Jumadilawal, Jumadilakhir, Rajab, Syakban, Ramadan, Syawal, Zulkaidah, Zulhijah |
| Malay (JAKIM) | Muharam, Safar, Rabiulawal, Rabiulakhir, Jamadilawal, Jamadilakhir, Rejab, Syaaban, Ramadan, Syawal, Zulkaedah, Zulhijah |
| Turkish (Diyanet) | Muharrem, Safer, Rebiülevvel, Rebiülahir, Cemaziyelevvel, Cemaziyelahir, Recep, Şaban, Ramazan, Şevval, Zilkade, Zilhicce |
| French (check) | Mouharram, Safar, Rabi’ al-awwal, Rabi’ ath-thani, Joumada al-oula, Joumada ath-thania, Rajab, Cha’bane, Ramadan, Chawwal, Dhou al-qi’da, Dhou al-hijja |
| German (check) | Muharram, Safar, Rabiʿ al-awwal, Rabiʿ ath-thani, Dschumada l-ula, Dschumada th-thaniya, Radschab, Schaʿban, Ramadan, Schawwal, Dhu l-Qaʿda, Dhu l-Hiddscha |
| Spanish (check) | Muharram, Safar, Rabi’ al-Awwal, Rabi’ al-Thani, Yumada al-Ula, Yumada al-Thania, Rayab, Sha’ban, Ramadán, Shawwal, Dhu al-Qa’da, Dhu al-Hiyya |
| Russian | Мухаррам, Сафар, Раби аль-авваль, Раби ас-сани, Джумада аль-уля, Джумада ас-сани, Раджаб, Шаабан, Рамадан, Шавваль, Зуль-када, Зуль-хиджа |
| Urdu | محرم، صفر، ربیع الاول، ربیع الثانی، جمادی الاولیٰ، جمادی الاخریٰ، رجب، شعبان، رمضان، شوال، ذوالقعدہ، ذوالحجہ |
| Bengali | মহররম, সফর, রবিউল আউয়াল, রবিউস সানি, জমাদিউল আউয়াল, জমাদিউস সানি, রজব, শাবান, রমজান, শাওয়াল, জিলকদ, জিলহজ |

The app also has short forms ("Jum. I", "Dhul-H.": `CalendarPicker.kt:443`, `WidgetDesigns.HIJRI_SHORT`,
`ToolComplications.SHORT_EN/AR`): each language needs its own, from its reviewer.

**The Islamic days the app names** (`IslamicEvent`), with the established local name where I know one:

| | Ashura | Day of Arafah | Eid al-Fitr | Eid al-Adha | Laylat al-Qadr | Days of Tashreeq | White Days |
|---|---|---|---|---|---|---|---|
| Indonesian | Hari Asyura | Hari Arafah | Idulfitri | Iduladha | Lailatulqadar | Hari Tasyrik | Ayyamul Bidh |
| Malay | Hari Asyura | Hari Arafah | Hari Raya Aidilfitri | Hari Raya Aidiladha | Lailatulqadar | Hari Tasyrik | Hari-hari Putih (check) |
| Turkish | Aşure Günü | Arefe Günü | Ramazan Bayramı | Kurban Bayramı | Kadir Gecesi | Teşrik günleri | Eyyâm-ı Bîz |
| French | Achoura | Jour d’Arafat | Aïd el-Fitr | Aïd el-Adha | Laylat al-Qadr (Nuit du Destin) | Jours de Tachriq | Jours blancs |
| German | Aschura | Tag von Arafat | Fest des Fastenbrechens (Eid al-Fitr) | Opferfest (Eid al-Adha) | Lailat al-Qadr | Taschriq-Tage | Weiße Tage |
| Spanish | Ashura | Día de Arafat | Eid al-Fitr | Eid al-Adha | Laylat al-Qadr | Días de Tashriq | Días blancos |
| Russian | День Ашура | День Арафа | Ураза-байрам | Курбан-байрам | Ляйлят аль-Кадр | Дни ат-ташрик | «Белые дни» |
| Urdu | یومِ عاشورہ | یومِ عرفہ | عید الفطر | عید الاضحیٰ | شبِ قدر | ایامِ تشریق | ایامِ بیض |
| Bengali | আশুরা | আরাফার দিন | ঈদুল ফিতর | ঈদুল আজহা | লাইলাতুল কদর | আইয়ামে তাশরিক | আইয়ামে বীজ |

Sure of: Turkish, Russian (the two Eids are the official holiday names), Urdu, Indonesian. To check: Malay "White
Days", every French, German and Spanish spelling, the Bengali spellings. The other three events (Tasu'a, "Ramadan
begins", "The first ten days of Dhu al-Hijjah", "The last ten nights") are ordinary phrases plus the month names.

---

## 2. What in the code assumes exactly two languages

Counted in the worktree at commit `862e4922` (main code only, tests apart).

**Texts.** 1,254 strings in resources (phone 1,039 in five files, watch 173, `alerts` 42), about 5,100 English words
(phone ~4,100, watch ~630, alerts ~380), plus 17 plural texts. English and Arabic hold the same keys (the only
English-only one is `widget_preview_count`, marked not translatable). 159 strings take arguments: **every one with two or more uses
numbered arguments** (`%1$s`, `%2$s`), so none breaks when a language reorders them (21 with a single argument use a
plain `%s`, which is harmless). That part is in good order.

**The `arabic` Boolean.** The word `arabic` names a value on **229 lines in 48 files** (phone 141, watch 38,
`core/prayer` 34, `alerts` 10, `face` 6), and `isArabicUi()` is called in **35 more places in 24 phone files**. (The
lead counted 187; the difference is what one counts: these are all lines where the word stands as a value, comments
left out.) By kind, roughly (a line can be of two kinds):

| Kind of use | About | Examples |
|---|---|---|
| Passing the value along or defining it | 50 | `Formatter(val arabic: Boolean, ...)` (`app/.../util/Format.kt:16`), `WearText.arabic` (`wear/.../WearText.kt:14`), `AlertText.arabic` (`alerts/.../AlertText.kt:17`), `FaceText(arabic, arabicDigits, h24)` (`core/.../face/FaceData.kt:177`) |
| Choosing between two **texts written in the code** | 55 | AM/PM `"ص"/"م"/"AM"/"PM"` (`Format.kt:40`, `WearText.kt:53`, `FaceData.kt:196`); `"الجمعة"/"Jumu’ah"` in four places (`Format.kt:84`, `WearText.kt:38`, `FaceData.kt:205`, and a resource in `AlertText.kt:29`); `" هـ"/" AH"` (`Format.kt:78`, `WidgetDesigns.kt:871`, `CalendarPicker.kt:240`, `ToolComplications.kt:78`); units `" ث"/" s"`, `" كم"/" km"`, `"س"/"د"/"h"/"min"` (`Format.kt:93,126`, `WearText.kt:79`, `FaceData.kt:222`, `PrayerTileService.kt:168`); compass letters (`QiblaScreen.kt:457`, `FindMoon.kt:262`, `core/.../geo/Coordinates.kt:98`); `"القبلة "/"Qibla "` (`FaceData.kt:237`, `FaceRenderer.kt:666`); `"منهاد"/"Minhad"`, `"افتح منهاد"/"Open Minhad"`, `"ن/د"/"bpm"`, `"خطوة"/"steps"` (`FaceData.kt:147-153`); short Hijri months (`CalendarPicker.kt:443-454`); `"فلسطين"/"Palestine"` (`WorldStore.kt:213`) |
| Choosing the **Arabic or English field of data** | 45 | `p.ar`/`p.en` (`Prayer`, `core/.../Model.kt:4`), `monthNameAr`/`monthNameEn` (`Hijri.kt`), `IslamicEvent.ar/.en`, `placeAr`/`placeEn` (`WatchConfig`, `KnownLocation`, `ResolvedPlace`), `nameAr`/`nameEn` (`Places.kt` 39 cities, `Profiles.kt` about 40 method names, `Authorities.kt` about 30 authorities), `titleAr`/`titleEn` and four more pairs in the sound library (`alerts/.../SoundLibrary.kt:26-45`, `assets/sounds/library.json`), `Book.ar/.en`, `Grade.ar/.en` (`dua/DuaEvidence.kt`) |
| Choosing a **locale** for names of days and months | 20 | `if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH` (`Format.kt:70,87`, `WearText.kt:95,104,121`, `WorldStore.kt:134`); `FaceData.kt:253-256` carries its own English and Arabic tables of weekdays and months |
| **Punctuation and list separators** | 22 | `"، "` or `", "` (`TimetableScreen.kt:498`, `AlarmScreen.kt:400`, `WidgetDesigns.kt:471,931`, `StatusNotification.kt:652`, `WorldStore.kt:140,199`, `WearText.comma`), the Arabic decimal and thousands marks (`Format.kt:94,109,126`), `"٪"/"%"` (`FaceData.kt:247`) |
| **Font size, letter-spacing** | 14 | `fontSize = if (f.arabic) 9.sp else 11.sp` (`CalendarPicker.kt:318,361`), no letter-spacing for Arabic (`Backgrounds.kt:87`, `Page.kt:155`, `wear/.../Theme.kt:110`), `size * (if (r.f.arabic) 0.72f else 0.62f)` for AM/PM (`WidgetDesigns.kt:97`) |
| **Direction and order** | 10 | the watch's whole direction: `LocalLayoutDirection provides if (t.arabic) Rtl else Ltr` (`wear/.../Theme.kt:158`); `val rtl = data.text.arabic` six times in `face/.../FaceRenderer.kt`; `tools.reversed()` (`ToolsTileService.kt:162`); the notification's marks (`StatusNotification.kt:509-521`) |
| **Capitals and cutting words short** | 7 | `if (arabic) it else it.uppercase()` (`WidgetDesigns.kt:319,872`, `wear/.../Theme.kt:108`); weekday `.take(3)` (`Format.kt:132`, `FaceData.kt:212`); month `.take(if (f.arabic) 6 else 3)` (`CalendarPicker.kt:333`) |

The phone's own screens mostly use layout direction properly (`LocalLayoutDirection`, about 40 places) and take their
words from resources; the damage is concentrated in a dozen files: `Format.kt`, `WearText.kt`, `FaceData.kt`,
`AlertText.kt`, `WidgetDesigns.kt`, `StatusNotification.kt`, `CalendarPicker.kt`, `WorldStore.kt`.

**Sentences built by joining pieces**, which other grammars break (about 60 places join texts with `" "` or
`"${a} ${b}"`): dates (`Format.kt:74,78,140`; `WearText.date`, `longDate`, `dateRange`; `FaceData.kt:210-215`), the
remaining time `"in $h h $m min"` / `"بعد $h س $m د"` (`FaceData.kt:222`; the tile builds it from three pieces,
`"in "`, `" h "`, `" min"`, at `PrayerTileService.kt:168`: Turkish says "1 sa 23 dk sonra", the word goes last),
`name + "  " + time` (`WearText.eventLine`), the alarm's line (`AlertText.alarmBody`), a spoken description
(`CalendarPicker.kt:414`), the widgets' `"$year · ${day} ${month}"` (`WidgetDesigns.kt:874`), the settings' search
words (`SettingsScreen.kt:315`).

### 2.1 `Formatter` and numbers (`app/.../util/Format.kt`)

One class, built as `Formatter(arabic, numerals, timeFormat)`. Digits are two systems: `'٠' + d` or `'0' + d`
(`Format.kt:29`; the same in `WearText.kt:27`, `AlertText.kt:47`, `FaceData.kt:183`). `Numerals` is
`WESTERN | ARABIC_INDIC` (`AppSettings.kt:11`); on the wire it is the Boolean `arabicDigits`. AM/PM, units, the Hijri
year mark and the Friday name are literals. Dates are joined by hand. `locale` is English or Arabic.

### 2.2 The watch's text (`wear/.../WearText.kt`) and the alerts' (`alerts/.../AlertText.kt`)

`WearText.arabic` is true for `"ar"`, false for `"en"`, else the watch's own language being Arabic: any other
language becomes English. Same in `AlertText.kt:17-21`. Both then repeat `Formatter`'s work with their own literals.
`localizedFor(config)` (`WearText.kt:136-142`) and `AlertText.ctx` make a resource context for the chosen tag: that part
already works for any language.

### 2.3 The watch face's words, made in `core` (`core/.../face/FaceData.kt`, `FaceDesign.kt`, `FaceWff.kt`)

`core/prayer` is plain Kotlin with no Android resources, and Minhad Studio's face must read the same in the phone's
editor and on the watch, so its words are **written in `core`**: `FaceText(arabic, arabicDigits, h24)` holds AM/PM,
the weekday and month tables in two languages, "in ... h ... min", "Qibla", "%", and `FaceData.of` adds "Minhad",
"Open Minhad", "bpm", "steps". The design's own choice is `FaceLanguage { FOLLOW, EN, AR }` and
`FaceDigits { FOLLOW, WESTERN, ARABIC }` (`FaceDesign.kt:274-275`), stored as text ("follow", "en", "ar"); a value
it does not know reads as FOLLOW, so an older watch is safe. `FaceWff.kt:84` writes "منهاد" or "Minhad" into the
exported face.

### 2.4 The phone-to-watch formats (`WatchConfig.kt`, `LocalSetup.kt`)

`WatchConfig.language` is `"en"`, `"ar"` or `""`, and the reader **throws away anything else**:
`m["lang"]?.takeIf { it in setOf("", "en", "ar") } ?: ""` (`WatchConfig.kt:116`, `LocalSetup.kt:135`). So a 0.33 watch
that receives "tr" from a 0.34 phone falls back to the watch's own language (English or Arabic): safe, not right.
Digits travel as `arabicDigits=true/false`; the place as `placeEn` and `placeAr`. `WatchReport` has no language.
The watch's own settings page steps through `"" → en → ar` on one chip (`wear/.../SettingsScreens.kt:249`).

### 2.5 Widgets (`app/.../widget/`)

Each widget has its own language option `LanguageChoice { APP, ENGLISH, ARABIC }` (`WidgetOptions.kt:58`), shown as
three chips (`WidgetConfigActivity.kt:311`), stored by name. `Widgets.localized` knows `"ar"` and `"en"`
(`Widgets.kt:447`). `WidgetDesigns.kt` has 25 uses of `arabic`: it lays out each line in **the language and "the other
language"** (`r.other`, `fitsBoth`, `place(!r.f.arabic)`: `WidgetDesigns.kt:477-487`) so that a widget keeps its shape
when the language changes: with eleven languages "the other" has no meaning and the rule must become "fits in the
widest of the shipped languages" or be dropped. `WidgetInk.kt:58-59` takes a line's height as fixed shares of its
size (`ascent = size * 0.74`, `descent = size * 0.26`): true for the bundled font, false for Bengali (3.4).

### 2.6 The countdown notification (`app/.../notify/StatusNotification.kt`, `CountdownFit.kt`)

`content(config, s, now, arabic)` (line 85) and `arabic = locales[0].language == "ar"` (137). The line that carries the
countdown, the prayer and its time is built with direction marks chosen by whether the prayer's name is "Arabic" or
"Latin" (`rightToLeft(name)`, 509-525) and drops AM/PM only for Latin names (`impliedMarkerDropped`, 544). Cyrillic
and Bengali names are left to right but not Latin; Urdu is right to left with other digits. `CountdownFit` measures
with the real texts, so it adapts, but its ceilings were tuned on "Maghrib" and "المغرب": "Sonnenaufgang" is twice as
long.

### 2.7 Tiles and complications (`wear/.../tile/`, `wear/.../complication/`)

They use `WearText` and `localizedFor`, so they follow whatever those become. Their own two-language spots:
`ToolComplications.kt:65,78` (short Hijri months, the year mark), `PrayerTileService.kt:164-168` (the countdown's
three pieces; and with Arabic-Indic digits it falls back to a static text: the same will be true of Urdu and Bengali
digits), `ToolsTileService.kt:158,162`.

### 2.8 The pushed Watch Face Format faces (`tools/watchface/`)

15 faces, each with `res/values` and `res/values-ar` holding six strings (the face's name, "Seconds", "Next prayer",
"Hijri date", "Left", "Right"); `noor_face.py:368` copies exactly those two folders. Their digits font
(`noor_digits.ttf`, a subset made by `digits_font`) holds Western and Arabic-Indic digits only: no Urdu or Bengali
digits. The date line is `[DAY_OF_WEEK_S] [DAY] [MONTH_S]` (`noor_face.py:173`): the **watch's** language, not
Minhad's, which is already so today. The prayer's name and the Hijri date come from the watch app's complications,
in Minhad's language. Any change to these faces changes their bytes and so the validator's tokens (the build makes
them again; `docs/SIZE_033_NOTES.md` on the 0.33 branch says why they were left alone).

### 2.9 The per-app language setting

`Language { SYSTEM, ENGLISH, ARABIC }` (`AppSettings.kt:10`), applied with
`AppCompatDelegate.setApplicationLocales` (`SettingsViewModel.kt:78`), shown as a three-part segmented control
(`SettingsScreen.kt:353`): eleven languages need a list, each written in its own language (Türkçe, اردو, বাংলা).
`generateLocaleConfig = true` is on in both apps (`app/build.gradle.kts:59`, `wear/build.gradle.kts:43`, with
`resources.properties` saying `en-US`), so Android's own per-app language page will list whatever `values-*` folders
exist: a half-translated folder would be offered to users. The 0.33 size notes propose
`localeFilters += listOf("en", "ar")` to drop the libraries' other languages: **if that is taken in 0.33, 0.34 must
extend it to the shipped languages**, or the libraries' own words (date pickers, TalkBack's labels) will be English
inside a Turkish app.

### 2.10 Tests that assume two languages

216 test files; **63 mention Arabic** (`"ar"`, `arabic = true`, `Language.ARABIC`, `values-ar`), and **14 hold a
"wrong language" check**: `ScreenshotTest.kt:487-539` (62 pictures; an English screen may show no Arabic letter, an
Arabic one no Latin letter outside a list of allowed names), and the same idea in `PagesDesignTest`, `DuaDesignTest`,
`IslamicDaysDesignTest`, `TimetableDesignTest`, `QiblaCalibrateDesignTest`, `StudioEditorTest`, `StudioRenderTest`,
`WatchGuideTest`, `LocationFlowTest`, `PrivacyPolicyTest` and the watch's `WearScreensTest`, `StudioWearTest`,
`StudioHealthWearTest`, `OtherWatchesTest`. The check works because the two languages use different alphabets; it
**cannot tell Turkish from English**. Many tests also find their screen by an English or Arabic sentence
(`shot("42_onboarding_en", "Prayer times from the sky above you")`), and `NumeralsInStringsTest` looks only at
`values-ar`. `WidgetEveryOptionTest`, `WidgetGalleryTest`, `StatusNotificationFitTest` and `FormatterTest` walk
"both" languages. None of these may be weakened (rule 4): they are to be widened (7.3).

### 2.11 Data and pages

- **The offline places** (`app/src/main/assets/world.bin`, 839,301 places, from GeoNames; `shared/.../gazetteer.bin`
  on the watch too): two names each, GeoNames' main name (Latin letters, usually the English or international form:
  "Munich", "Istanbul") and an Arabic name where GeoNames has one (`tools/geo/build_world.py`: names tagged `ar`,
  else an alternate name in Arabic letters "with no letters specific to Persian or Urdu"). In any new language a
  place shows its English name: acceptable in Indonesian or Malay, poor in Russian, Urdu or Bengali, and a German
  expects "München". GeoNames has names tagged by language; adding them for the first wave is possible but costs
  size, and 0.33 has just rewritten the file's format (NWP2, `tools/geo/worldbin.py` on `fix/033-size`): build on
  that, after it is merged. The search folds letters (`WorldPlaces.fold`) by dropping every combining mark, spacing
  ones too: in Bengali that drops the vowel signs, so Bengali needs its own rule. The curated list (`Places.kt`, 39
  cities) has English and Arabic names in the code.
- **Country names** come from Android (`Locale("", cc).getDisplayCountry(locale)`, `WorldStore.kt:214`), which works
  in any language. **Rule 9 holds by code, not by name**: `Flags.displayCountry("IL")` gives `PS` for the flag
  (`core/.../geo/Flags.kt`), and the name is replaced when the *code* maps to PS (`WorldStore.kt:197,213`), with
  "Palestine"/"فلسطين" written in the code because Android's own name for PS is "Palestinian Territories". Each
  language needs that one word in resources (Filistin, Palestina, Palestine, Palästina, Палестина, فلسطین, ফিলিস্তিন),
  and a test in every language (7.3).
- **Online search**: Android's geocoder is asked in the app's locale (works for any); Photon is asked with
  `&lang=en` or nothing (`WorldStore.kt:184`); as far as I know Photon answers in English, German and French only.
- **Official timetables** (`shared/.../assets/timetables/*.csv`): numbers only. The authorities' and methods' names
  are English/Arabic pairs in `Profiles.kt` and `Authorities.kt`, with English-only notes (`validationEn`,
  `sourceNoteEn`).
- **The privacy page**: `docs/PRIVACY.md` is copied into the app when it is built and cut into its English half or
  its Arabic half by the headings "## English" and "## العربية" (`PrivacyScreen.kt:110-114`). About 1,600 English
  words. Recommended: one file per language, the policy translated for each language shipped (people in France and
  Germany are entitled to read it in a language they understand), each with a line that the English text is the
  binding one; until a language's policy is reviewed, show the English one under a translated line saying so.
- **What's New**: ordinary strings (`news27_*` and their like, `ui/components/WhatsNew.kt`): they follow the rest.
- **The sound library** (`assets/sounds/library.json`, 15 sounds): `title_en`/`title_ar`, `place_*`, `country_*`,
  `note_*`. `VoiceScreen.kt:93` matches a recording's name against "fajr" and "الفجر".
- **The store listing**: `docs/STORE_LISTING.md`, English and Arabic (section 6).
- **`legacy/`** (the frozen v1.3.2 face): English and Arabic, and it stays so (rule 2).

### 2.12 The target architecture

1. **A language is an object, not a Boolean.** In `core/prayer` (new package `com.noor.prayer.text`):

   ```kotlin
   enum class Script { LATIN, ARABIC, CYRILLIC, BENGALI }           // later DEVANAGARI, ...
   enum class Digits(val zero: Char) { WESTERN('0'), ARABIC_INDIC('٠'), PERSIAN('۰'), BENGALI('০') }
   class Lang(
       val tag: String,            // "tr", "ur", "in"...
       val script: Script,
       val rtl: Boolean,
       val cased: Boolean,         // may be written in capitals (false: Arabic, Urdu, Bengali)
       val joined: Boolean,        // letters join: never letter-spaced, never cut with take(3)
       val defaultDigits: Digits,
       val ownDigits: Digits?,     // what the Numerals row offers beside Western
       val default24h: Boolean,
   )
   object Langs { val all: List<Lang>; fun of(tag: String?, device: Locale): Lang }
   ```

   Everything that asks `arabic` today asks the right question instead: `lang.rtl` (direction, order), `lang.cased`
   (capitals), `lang.joined` (letter-spacing, abbreviations), `lang.script` (font, sizes), the digits setting
   (digits and their separators). `Langs.of` is the one place that answers "which language for this tag or this
   device", for the phone, the watch, the alerts and the face alike.

2. **Words come from one place, including the words `core` needs.** An interface in `core`:

   ```kotlin
   interface Words {
       fun prayer(p: Prayer, form: NameForm = NameForm.NAME, short: Boolean = false): String
       val jumuah: String
       fun hijriMonth(month: Int, short: Boolean = false): String
       fun weekday(d: DayOfWeek, short: Boolean = false): String
       fun month(m: Month, inDate: Boolean, short: Boolean = false): String
       fun event(e: IslamicEvent): String
       fun ampm(pm: Boolean): String
       fun remaining(hours: String, minutes: String): String        // "in 1 h 23 min", "1 sa 23 dk sonra"
       fun date(day: String, month: String, year: String?): String  // "4. November 2026", "4 de noviembre de 2026"
       fun hijriDate(day: String, month: String, year: String?): String
       val listComma: String; val qibla: String; val compass: List<String>   // ...
   }
   ```

   implemented once from Android resources (a `strings_core.xml` per language in the `shared` module, which both apps
   already use) and handed to `Formatter`, `WearText`, `AlertText` and `FaceData.of`. `core` keeps a small built-in
   English and Arabic `Words` for its own tests and as the last fallback. `Prayer.en`/`.ar`, `monthNameEn` and the
   other pairs **stay** as they are (tests, logs and the wire use them); they stop being what the screen shows.
   Month and weekday names come from these resources, not from the phone (`getDisplayName`): the phone's own tables
   differ between Android versions and from the test machine's, and `core` cannot ask the phone at all.

3. **One formatter.** `Formatter`, `WearText`, `AlertText` and `FaceText` do the same work four times with small
   differences that have already caused bugs (0.18, 0.22, 0.32 notes in their comments). One `TextFormat(lang, digits,
   h24, words)` in `core`, with the four as thin faces of it or gone.

4. **Every text from resources, with numbered arguments.** No sentence joined from pieces; lists joined with the
   language's own separator; no `uppercase()` without the language; no `take(3)`.

5. **Fonts by script** (section 3): one function answers "the typeface for this script and weight", for Compose, for
   the widgets' and the face's Canvas, and for the pushed faces' subsets. Text carries its language (Compose
   `localeList`, `Paint.textLocale`) so the font's Urdu shapes and the phone's fallback work.

6. **The formats grow without breaking.** `WatchConfig`/`LocalSetup`: `lang` accepts any tag the reader's own
   `Langs` knows, else `""`; a new key `digits=western|arab|persian|bengali` beside `arabicDigits` (still written, for
   older watches); a new key `placeLocal` (the place in the chosen language) beside `placeEn`/`placeAr`.
   `FaceLanguage`/`FaceDigits` become a tag and a `Digits`, "follow" kept. `LanguageChoice` in the widgets becomes
   "as the app" or a tag, the stored `ENGLISH`/`ARABIC` still read. `Language`/`Numerals` in the phone's settings
   likewise: stored names keep their meaning.

7. **A pseudo-language test** that fails on any text not from resources (7.3): the widened form of the "wrong
   language" check, for languages that share an alphabet with English.

### 2.13 The order of the migration, sized

"Helper-day" = one helper agent working about a day in a cloud session. These are **rough guesses**.

| Step | What | Size |
|---|---|---|
| A | `core`: `Lang`, `Digits`, `Words`, `TextFormat` and their tests (new files; nothing uses them yet) | 1.5 |
| B | `core`'s face (`FaceData`, `FaceText`, `FaceWff`, `FaceDesign`) and `face/FaceRenderer` on `Lang`/`Words` | 1.5 |
| C | `alerts` (`AlertText`, `AlertNotifications`, `SoundLibrary`'s titles) | 1 |
| D | `wear`: `WearText` gone into `TextFormat`, `Theme`, tiles, complications, the settings' language chip as a list | 2 |
| E | phone: `Formatter` and `isArabicUi()` out of 48 files; literals to resources; dates, lists, capitals | 3 |
| F | phone: widgets (`WidgetDesigns`' "other language", `WidgetInk`'s line heights) and the notification's line | 2.5 |
| G | settings: the language list, the Numerals row by language, the clock's default, stored values carried over; the formats (2.12 point 6) and their old-and-new tests | 1.5 |
| H | the tests widened (2.10): parameters instead of "en and ar", the pseudo-language, completeness | 2.5 |
| I | fonts in (section 3) | 1.5 |
| | **The code, before any translation** | **about 17** |

Order: A alone first; then B, C, D can run side by side (different modules), E and F side by side (different
folders), G after E, H alongside from the start. After A to I the app must build and pass every test **with English
and Arabic only and look exactly as 0.33 does** (the screenshot tests compare): that is the proof the migration broke
nothing, before a single new language goes in.

---

## 3. Fonts and size

### 3.1 What is bundled (measured with fontTools on the files in the repository)

- `app/src/main/res/font/plex_arabic_{light,regular,medium,semibold,bold}.ttf`: **IBM Plex Sans Arabic 1.101**, five
  weights, 1,208,196 bytes together; the watch has four of them (the same bytes) and no bold. There is **no separate
  Latin Plex**: the Latin letters are the ones inside the Arabic family (`Type.kt:11`: "IBM Plex Sans Arabic carries
  both Latin and Arabic with one consistent voice").
- Each weight has 1,032 characters:

  | Needed for | In the font? |
  |---|---|
  | English, Indonesian, Malay, German, Spanish, Portuguese, Italian, Dutch, Albanian, Swahili, Somali | complete |
  | French | complete except the narrow no-break space (U+202F) French puts before ; : ! ? (use the ordinary no-break space, which is there) |
  | **Turkish** | **missing ğ Ğ ş Ş İ** (ı, ç, ö, ü are there). Azerbaijani also lacks ə Ə |
  | Bosnian, Polish | missing č ć đ and others |
  | Hausa | missing ɓ ɗ ƙ ƴ |
  | **Russian, Kazakh, any Cyrillic** | **nothing** |
  | Arabic | complete, with ﷺ and the honorific signs |
  | **Urdu** (ٹ ڈ ڑ ں ے ھ ک گ پ چ ژ ی ۓ ہ ۂ ۔) | **complete**, with Urdu-specific shapes (`locl`, language `URD`) |
  | **Persian** (پ چ ژ گ ک ی), Pashto (ټ ډ ړ ڼ ښ ږ ځ څ ې ۍ), Sorani (ڕ ڵ ۆ ێ ە ڤ) | complete |
  | Arabic-Indic digits ٠-٩ and Persian/Urdu digits ۰-۹ | both complete |
  | **Bengali, Devanagari, Chinese** | nothing |

  Also measured: Western digits are all the same width (600 units), so countdowns do not jiggle; **Arabic-Indic and
  Persian/Urdu digits are not** (263 to 630 units) and the font has no `tnum` feature, so `Tabular` (`Type.kt:21`)
  does nothing for them (the app already works round this by measuring the widest digit).
- `reem_kufi.ttf` (Reem Kufi 2.000, 127 KB; the logo and Arabic display names): has Turkish and Azerbaijani letters,
  Urdu, Persian and Sorani; lacks nine Pashto letters, the Arabic decimal and thousands marks, ﷺ; no Cyrillic.
- `noor_digits.ttf` in each pushed face: a 7 KB subset with Western and Arabic-Indic digits only.

What a missing letter looks like: Android draws it from the phone's own font. In "Akşam" or "Öğle" one letter in the
middle of the word would be in Roboto or Samsung's font, visibly different from its neighbours, in the largest text
on the home screen. Russian and Bengali would be entirely in the phone's font: tidy, but not Minhad's look, and
different on every make of phone.

### 3.2 Recommendation for Latin and Cyrillic

Add the missing letters **from IBM Plex Sans itself** (the Latin family the Arabic one was drawn to match; it has
extended Latin and Cyrillic; SIL Open Font License, like the fonts already bundled), merged into the app's fonts by a
script (`tools/fonts/build.py`: fontTools' subsetter and merger), so that one file per weight holds Arabic, Latin
with Turkish, Azerbaijani, Bosnian and Hausa letters, and Russian/Kazakh Cyrillic. One file per weight keeps
Compose's `FontFamily`, the widgets' `Typeface` and the face's `FaceFonts` exactly as they are (Android can chain
custom fonts only from Android 10; the app supports Android 8).

- Size: a guess of **+40 to 80 KB per weight** (about +0.3 MB phone, +0.25 MB watch); to be measured by the script.
- I did not download IBM Plex Sans in this session; that its letters sit well beside Plex Sans Arabic's Latin (same
  height and weight) is expected, since they are one design, and must be looked at in renders.
- **A licence point found while reading, for the owner to know:** the Open Font License lets anyone subset and merge
  these fonts, but IBM reserves the name "Plex" for the unmodified ones. The pushed faces' `noor_digits.ttf` is
  already a modified copy that still names itself "IBM Plex Sans Arabic Light" inside (measured). The tidy thing is
  for every subset or merged file to carry another internal name ("Minhad Sans"), which the new script should do for
  the old subset too. I am not a lawyer; this is a housekeeping item, not an alarm.
- A test reads every font's character table and fails if any character of any shipped language's texts (and of its
  glossary and digits) is missing from the font that draws it (7.3).

### 3.3 Urdu: Naskh or Nastaliq, honestly

Plex Sans Arabic is a Naskh-style design. Urdu is traditionally written and printed in **Nastaliq**, and Urdu readers
generally find Naskh readable but foreign ("Arabic-looking"); as far as I know both Apple and Android now draw their
own Urdu interface in Nastaliq. So "would Apple ship Urdu in Naskh?": probably not.

Against that: Nastaliq lines are about half as tall again as Naskh ones (words slope downward, dots stack), and the
app's tightest surfaces (widgets, the watch's tile and face, the notification's 30 dp row, list rows) are fixed in
height; the one free Nastaliq font good enough (Noto Nastaliq Urdu) is large (several hundred KB, an estimate) and
comes in one or two weights against Plex's five; and Naskh Urdu is common in apps and on the web, so nobody will find
it unreadable.

**Recommendation:** 0.34 ships Urdu in the app's own typeface (Naskh), for one voice and safe layouts, and says so to
the Urdu reviewer with pictures of the same screens both ways, asking exactly this question. If the answer is
"Nastaliq or nothing", Urdu waits for a layout pass of its own (taller rows for Urdu) in 0.35 rather than shipping
cramped Nastaliq. Do not mix the two on one screen.

### 3.4 Bengali (and Devanagari later)

No Plex Bengali exists as far as I know. The choice is the phone's own Bengali font or a bundled one.

- **Phone:** every Android phone has a Bengali font, but which one, in which weights and at what height differs by
  maker. The picture tests run on the build machine, where I do not know that a Bengali font exists at all (if not,
  every Bengali render is empty boxes and proves nothing).
- **Watch:** I do not know whether Wear OS or Samsung's watches carry Bengali letters. If they do not, Bengali on the
  watch is empty boxes. **This must be photographed on a Wear OS emulator before anything is promised** (7.4).
- **Recommendation:** bundle **Noto Sans Bengali** (Open Font License), two weights (regular and semibold), subset to
  what Bengali needs, in both apps: a guess of **+0.3 to 0.45 MB each**. Then the renders are real, the widgets and
  the watch face can draw it, and the watch question disappears. Light and bold fall back to the nearest weight
  (the large countdown uses digits; Bengali digits come from the same font).
- **Height.** Bengali hangs from a head line and stacks marks above and below: it needs a taller line than Latin at
  the same size. Places with fixed heights or fixed metrics, each to be rendered in Bengali and fixed: the widgets
  (`WidgetInk.kt:58-59`, ascent and descent as fixed shares of the size), the notification's first row
  (`CountdownFit.ROW_DP = 30`), the watch face's elements (`FaceRenderer` sizes text from its box), the tiles'
  fixed sizes, the calendar's small labels (`CalendarPicker.kt:318`), the home screen's prayer list. The countdown's
  digits themselves are safe (digits have no stacked marks).
- "Downloadable fonts" (fetched by Google Play services when first needed) are **not** recommended: the app works
  offline and, since 0.33's compatibility work, without Play services; widgets and the watch face cannot wait for a
  download.

### 3.5 Size, in sum (all estimates until measured)

| | Phone | Watch |
|---|---|---|
| Latin additions and Cyrillic in the five (four) weights | +0.3 MB | +0.25 MB |
| Bengali, two weights | +0.4 MB | +0.4 MB |
| Nine languages of texts (about 0.05 to 0.1 MB each in the phone; the watch has a seventh of the texts) | +0.6 MB | +0.1 MB |
| Place names in the new languages, if taken (2.11; to be measured first) | +0.3 to 1.5 MB | 0 to +0.2 MB |
| Urdu and Bengali digits in the pushed faces' subset | 0 | a few KB |
| **About** | **+1.5 to 2.8 MB** (68.4 → about 70 to 71 MB) | **+0.8 to 1 MB** (11.2 → about 12 MB) |

0.33 saved 1.64 MB on the phone. If the libraries' unused languages are dropped as 0.33's notes offer (−0.69 MB),
keeping only the shipped ones gives most of that saving still.

---

## 4. Religious content (rule 7)

### 4.1 Every religious text in the app

| # | What | Where | Whose words |
|---|---|---|---|
| 1 | **16 hadith texts** for the times of du'a: Bukhari 1145 · Muslim 758a; Tirmidhi 3499; Muslim 612e; Bukhari 1131 · Muslim 1159k; Muslim 1159l; Bukhari 935 · Muslim 852a; Nasa'i 1389 · Abu Dawud 1048; Muslim 853; Tirmidhi 3585; Bukhari 2017; Tirmidhi 3513 (the Laylat al-Qadr du'a, without «كريم»); Sahih al-Jami' 3030 (Arabic alone: no published English); Abu Dawud 521 · Tirmidhi 212; Abu Dawud 2540; Abu Dawud 524; Muslim 482 | `core/.../dua/DuaEvidence.kt`, reviewed in `docs/DUA_TIMES.md` | the Arabic as published; the English as published (Muhsin Khan, Siddiqui, Ahmad Hasan, Darussalam) |
| 2 | **20 hadith texts** for the Islamic days: Muslim 1134b; Muslim 1162a (two parts); Bukhari 2004; Bukhari 38 · Muslim 760a; Bukhari 1909; Bukhari 2024 · Muslim 1174; Abu Dawud 1134; Bukhari 1503; Bukhari 953; Bukhari 1990 · Muslim 1137; Abu Dawud 2438 · Tirmidhi 757; Muslim 1977c; Muslim 1348; Bukhari 951; Muslim 1141a; Muslim 1141b; Bukhari 1997; Tirmidhi 761; Bukhari 1981 | `core/.../calendar/IslamicDays.kt`, reviewed in `docs/ISLAMIC_DAYS_030.md` | as above |
| 3 | The line above each text saying whose words they are ("عن أبي هريرة رضي الله عنه، عن النبي ﷺ") | `Evidence.chainAr` | Minhad's label, in Arabic, in the standard form |
| 4 | The books' names, the gradings and their graders ("Agreed upon", "Sahih: al-Albani"...), the translators' names | `Book`, `Grade`, `Translator` in `DuaEvidence.kt` | terms of the science of hadith |
| 5 | The du'a page's headings and notes ("The last third of the night", "End of Isha's preferred time", "The prayer of Dawud: sleep half the night, stand a third, sleep a sixth", "At the Adhan, and until the iqamah"...) | about 30 strings `dua_*` | Minhad's words, from the scholars' definitions in `DUA_TIMES.md` section 3 |
| 6 | The Islamic days' line of what to do ("Fasting the 9th", "Zakat al-Fitr before the prayer · dates before going out · no fasting"...) | 10 strings `day030_do_*` | Minhad's words, from the texts shown |
| 7 | The names of the ten Islamic days | `IslamicEvent` | established names (1.6) |
| 8 | **Eight phrases of dhikr**, each in Arabic, in Latin letters, and with an English meaning ("Glory be to Allah"...); the long tahlil cites Sahih Muslim 597 | `core/.../dhikr/Tasbih.kt` | the Arabic is the dhikr; **the English meanings are translations of religious text** and I found no note of where they were taken from |
| 9 | Prayer names, Hijri months, "Jumu'ah", Qibla, Adhan | everywhere | terms (1.5, 1.6) |
| 10 | The wording of alerts about prayer ("Fajr time ends in 15 minutes", "Asr began 20 minutes ago") | `alerts` strings | Minhad's words; touch on the times' rulings |

### 4.2 The rule for the new languages

**No hadith, no du'a and no dhikr is translated by us, in any language.** That is the owner's rule for English
(28 November 2026: "I don't want you to translate it yourself. Go to the most accredited and trustworthy
translations") and it holds nine times over. Three classes, three treatments:

- **Class A, the 36 hadith texts and the dhikr meanings (rows 1, 2, 8): quoted, never translated.** The Arabic is
  always shown, in every language, exactly as today. Under it: a published translation in the screen's language
  **only if** its publisher or translator is known, it was read from the publication (or the publisher's own site)
  by two independent checks, and it is recorded in the owner's review documents with where it was read. Otherwise:
  the published English translation the app already has, under a small line in the screen's language, "English
  translation (Muhsin Khan)", so nobody takes it for a missing translation. Where there is no English either
  (Sahih al-Jami' 3030), the Arabic alone, as today.
- **Class B, terms (rows 4, 7, 9): the glossary.** Each language's established words, fixed before translation, from
  its authority, checked by a native reviewer.
- **Class C, Minhad's own religious wording (rows 3, 5, 6, 10): translated, but under watch.** These are our words
  already; they say what a hadith on the same screen says. They go through the same two-pass process as other texts
  **plus** a comparison, line by line, with the Arabic and the English and with the definitions in `DUA_TIMES.md`
  section 3, and they are the first thing given to the native reviewer, who should be someone who knows the terms of
  fiqh in that language (a fasting "day", "obligatory prayer", "preferred time" have fixed words). Row 3 stays in
  Arabic (it is part of the Arabic block).

### 4.3 Is there a published translation of these exact hadith, per language?

**Verified in this session (one address read, 30 November 2026):** the open dataset the app's English was read from
(`fawazahmed0/hadith-api`) lists editions in these languages, and **names almost none of their translators**:

| Language | Books it has, of the five needed (Bukhari, Muslim, Abu Dawud, Tirmidhi, Nasa'i) | Translator named? |
|---|---|---|
| Urdu | all five | "Unknown" for every one |
| Indonesian | all five | "Unknown" |
| Turkish | all five | "Unknown" |
| Bengali | all five | "Unknown" |
| French | four (no Tirmidhi) | "Unknown" |
| Russian | three (Bukhari, Muslim, Abu Dawud) | Bukhari: "Abdullah Nirsha and editors of Daura.com" (source isnad.link); the others "Unknown" |
| German, Spanish, Malay, Persian | none | |

So texts exist for six of the nine, but **a text whose translator and publisher are not known is not a "published
translation" in the owner's sense**: nobody can say whose it is, how good it is, or whether it may be quoted. They
cannot be used as they stand.

**From memory, not verified** (each to be established in a research step, by edition):

- **Urdu:** printed translations of all six books exist and are widely trusted (for Bukhari, Maulana Muhammad Dawud
  Raz; Darussalam's Urdu editions of the six books); sunnah.com shows Urdu for the major collections. The most
  likely language to reach full coverage with named editions.
- **Indonesian:** printed translations of all the major books exist; I cannot name the editions with confidence. The
  dataset's Indonesian text may come from a commercial encyclopedia, which would bar its use: to check.
- **Turkish:** Diyanet has published hadith works in Turkish; translations of Bukhari and Muslim by named scholars
  (Mehmed Sofuoğlu, Ahmed Davudoğlu) and of the six books together exist. To be cited by edition.
- **Bengali:** the Islamic Foundation Bangladesh has published translations of the six books (with its own
  numbering, which must be matched text by text).
- **French:** Bukhari was translated a century ago by Houdas and Marçais (old, in the public domain, its own
  numbering); modern partial translations exist. Full coverage of the 36 is unlikely.
- **Russian:** translations of the abridged Bukhari and Muslim exist (Nirsha; Kuliev); Tirmidhi and Nasa'i I do not
  know of. Partial at best.
- **German, Spanish, Malay:** selections exist (German: excerpts from Bukhari; Spanish: an abridged Bukhari and a
  Muslim; Malay: Malaysian editions). Coverage of all 36 is unlikely; I cannot cite any by edition today.
- **One source worth checking first for every language:** HadeethEnc.com, an encyclopedia of translated hadith from
  a Saudi da'wah office, publishes reviewed translations of several thousand well-known hadith in some twenty
  languages (French, Spanish, Turkish, Urdu, Indonesian, Russian, Bengali, Bosnian, Persian, Hausa among them, as I
  remember), with a named institutional publisher and, I believe, terms that allow quoting unchanged with
  attribution. `DUA_TIMES.md` already lists it among the pages read for the scholars' definitions. Many of the 36
  are famous texts and likely to be there; not all will be. **Not opened in this session.**

**A point about rights, for the owner (I am not a lawyer):** a published translation belongs to its publisher. The
app already quotes short English passages with the translator's name, as countless Islamic apps and sites do, but no
permission is recorded. Before the Play release it is worth either asking (Darussalam for its English), or
preferring sources whose terms allow quoting. This concerns today's English as much as any new language.

### 4.4 What 0.34 should do

1. Ship every new language with **Arabic + the published English translation, labelled as English**, on the du'a
   and Islamic-days sheets. This is honest and available today.
2. Run the research as its own task (7.1, helper R): for each of the 36 texts and each language, find a published
   translation with its edition; read it twice independently; write it into `docs/DUA_TIMES.md` and
   `docs/ISLAMIC_DAYS_030.md` (new columns) for the owner's review, exactly as the English was. Texts found go into
   the app language by language, text by text (a sheet may show a Turkish translation for one hadith and the English
   for the next: each labelled).
3. **The dhikr meanings** (row 8): for the new languages show the Arabic and its reading in the language's letters
   where readers need one (none for Urdu: its readers read Arabic letters), and a meaning only where a published one
   is cited (Hisn al-Muslim, "Fortress of the Muslim", which contains these very phrases, has published translations
   in most first-wave languages, as I remember: to verify by edition). And record where today's English meanings
   came from, or replace them with cited ones: a gap in today's app, found while writing this.
4. `Evidence` gains a map of published translations by language, each with its translator and edition, beside
   `english`; `TypesetTest`'s rule ("no letter of any text changes") is extended to them.

---

## 5. How the translations are made and checked

No native speaker of any of the nine is on the team. What follows is the best process without one, and it does not
replace one.

### 5.1 Before any translation: the glossary and the context

1. **The glossary, per language, fixed first** (`lang/glossary/<tag>.tsv`, a new folder): the terms of sections 1.5
   and 1.6 (prayer names with their short forms and the forms sentences need; Hijri and Gregorian months, long, short
   and inside a date; weekdays; the ten Islamic days; Qibla, Adhan, iqamah, du'a, tasbih, the gradings of hadith; AM
   and PM; units; the app's own vocabulary: scenery, countdown, widget, watch face, alarm), each with **where it was
   read** (the authority's timetable or site) and a confidence mark. Two helpers build each language's glossary
   independently; a third reconciles and lists every disagreement for the native reviewer. Nothing marked "check" in
   section 1 may be used until someone has read the authority's own page.
2. **The context sheet** (`lang/context.tsv`): for each of the 1,254 strings, where it is shown (the screen, the
   picture's file name in `ScreenshotTest`'s output), what its arguments are, whether it is a button, a title or a
   sentence, and the room it has (the longest text the layout takes before it shrinks or wraps, measured from the
   renders). Translators without context translate "Left" (direction? remaining?) wrongly; this sheet is what makes
   two machine passes worth comparing. It is written from the code, once, and kept beside the strings.
3. **Style rules per language** (`lang/style/<tag>.md`): formal or familiar address (German "du" as Muslim apps do, or
   "Sie"? Turkish "siz"? French "vous"?), sentence case, quotation marks, the language's punctuation (French spaces,
   Spanish ¿ ¡, Urdu's ۔, Bengali's ।), how numbers and units are written. The owner's 0.30 rule carries over:
   **few words**; a label says what a thing is.

### 5.2 The passes

For each language, on a branch of its own that touches only that language's files:

1. **Pass A and pass B**: two helpers, started separately, each given the English, the **Arabic** (a second source
   that often says the religious meaning more exactly, and from which Urdu, Turkish, Malay and Indonesian borrow),
   the glossary, the style rules and the context sheet, each translating everything without seeing the other.
2. **Reconciling**: a third helper sees both, takes the better of each pair, and writes down every place where A
   and B differ in **meaning** (not wording): those are the strings most likely wrong, and they go on the native
   reviewer's list.
3. **Back-translation**: a fourth helper, given only the reconciled text (no English), translates it back into
   English; a script lines the result up with the source and a helper marks every pair that does not say the same
   thing. This catches a wrong sense; it does **not** catch stiff, unnatural or regionally odd wording.
4. **Machine checks** (scripts in `tools/lang/`, also run as unit tests, 7.3): same arguments as the English; the
   right plural forms; no digit written into a text; the glossary's words used and its rejected variants absent;
   punctuation rules; every character in the font; length against the room in the context sheet.
5. **Renders**: every screen in the language through the existing picture tests; a helper looks at every picture for
   text cut off, shrunk below the floor, wrapped where it should not, or overlapping, and fixes the translation first
   (a shorter word), the layout second.
6. **The review sheet for a native speaker**: one PDF or web page per language with every screen's picture beside
   its texts, the glossary with its open questions on top, the disagreements of step 2 marked. A reviewer can do it
   in two or three hours without installing anything.
7. **"Would Apple ship this?"** per language, as every release has had, on the renders.

### 5.3 What the owner must be told, plainly

- The translations are **made by AI and checked by AI**. That finds wrong meanings fairly well and unnatural language
  poorly. For Indonesian, Turkish, French, German, Spanish and Russian I expect a result a native speaker finds
  correct with a few odd phrases; for Malay somewhat less sure (it is easily contaminated with Indonesian); for Urdu
  and Bengali I would not vouch for the register without a reader.
- The religious terms were chosen from what each country's authority prints, **as far as could be read**; every
  choice and its source will be in the glossary for him and for reviewers to see.
- **Recommendation: one native reviewer per language before the Play listing claims that language.** The Play
  listing is a public promise; the in-app language can honestly be a beta. Family, colleagues, a mosque's
  volunteers, or a paid reviewer on a freelance site for a few hours each: the review sheet is made for that.

### 5.4 In the app

- A language not yet reviewed by a native speaker is marked **"Beta"** in the language list, and its Language page
  says in that language: "This translation is new. If something reads wrong, tell us."
- **"Suggest a correction"**: a row on the Language page that opens the phone's e-mail app with a message to
  `minhad.app@gmail.com` (already the contact address in the app), the language, the app's version and the screen
  written in for him. It works offline (the mail app sends when it can), Minhad itself sends nothing, and the privacy
  policy needs only a line saying that such an e-mail is the user's own. No link leaves the app otherwise
  (`NoOutsideLinksTest` stays true: an e-mail is not a web link, but the test's rule should be read first).
- The beta mark comes off, language by language, when a reviewer has signed its sheet; the handover records who and
  when.

### 5.5 Languages I would not ship without a native review

- **Urdu and Bengali** in wave 1. Largest audiences, least checkable by machine, each with a typographic question
  only a reader can settle (Nastaliq; Bengali line heights and digits). If no reviewer is found in time, 0.34 ships
  without them.
- **Every wave 2 language outside Europe**: Persian, Hausa, Hindi, Pashto, Swahili, Uzbek, Kurdish, Azerbaijani,
  Kazakh, Somali, Malayalam, Tamil.
- In **every** language, the Class C religious wording (4.2) should be read by a native speaker who knows the
  religious terms before the beta mark comes off.

---

## 6. Play Store

- **The listing is translated only for languages a native speaker has reviewed.** Where it is not translated, Play
  shows the English listing (or its own automatic translation, marked as such), which promises nothing.
- Per language: the name (30 characters: "Minhad: Namaz Vakitleri ve Ezan" is 31, so each needs its own fitting, not
  a translation), the short description (80), the full description (4,000), the release notes (500 per language).
  `docs/STORE_LISTING.md` grows a section per language; its rules stay (no "most accurate", no "official", not
  affiliated with any authority, and saying so). Words Play objects to ("best", "#1", "free") have equivalents in
  every language: the checks of 5.2 include them.
- **Do not name an authority in a way that suggests endorsement** ("Diyanet vakitleri" as a title would): say
  "calculated with Diyanet's method", as the English says.
- **Screenshots per language**: Play takes 2 to 8 phone pictures per listing language and separate Wear OS ones.
  Each language's pictures must show that language. The device-test workflows can photograph an emulator with the
  app set to each language (GitHub minutes are limited: one run per language, once, at release). The pictures the
  listing needs are listed in `STORE_LISTING.md` section 6; the same list, per language. The feature graphic should
  carry no words, so one serves all.
- **Play's language codes** (as I remember them; the Console shows the real list): Indonesian `id`, Malay `ms` or
  `ms-MY`, Turkish `tr-TR`, French `fr-FR` (and `fr-CA`), German `de-DE`, Spanish `es-ES`, `es-419` and `es-US`,
  Russian `ru-RU`, Urdu `ur`, Bengali `bn-BD`, Persian `fa` (and `fa-IR`, `fa-AF`). Spanish for Latin America and
  Spain can share one text at first.
- **The app's own locale list** comes from its resource folders (`generateLocaleConfig`, 2.9): a language appears in
  Android's per-app language page the moment its folder exists. So a language's folder is merged into `main` only
  when it is complete in **all three** modules (`app`, `wear`, `alerts`, and the new core words): a test holds this
  (7.3). The library filter (`localeFilters`) lists exactly the shipped languages.
- The watch app is a separate listing surface with the same languages; its texts are a seventh of the phone's.
- The data-safety form does not change (no new data is collected); "Suggest a correction" is an e-mail the user
  sends.

---

## 7. The work for 0.34

### 7.1 Helpers and branches

All branches from `main` **after 0.33 is merged**, except the preparation (7.2). Worktrees in `.claude/worktrees/`,
each with its own `local.properties`; Gradle only through the lock
(`flock /tmp/noor-gradle.lock ./gradlew --no-parallel -Dorg.gradle.jvmargs=-Xmx3g ...`).

| Helper | Branch | Does | Touches | Needs Gradle |
|---|---|---|---|---|
| G (two, then a third) | `lang/glossary` | the glossaries and style rules of the nine (5.1), every "check" of section 1 resolved from the authority's own page or listed for the reviewer | `lang/glossary/`, `lang/style/` (new) | no |
| X | `lang/context` | the context sheet for 1,254 strings | `lang/context.tsv` (new) | once, for the renders |
| T | `lang/tools` | `tools/lang/`: export and import between XML and the working sheets, the checks of 5.2 step 4, the review sheet's maker | `tools/lang/` (new) | no |
| R (two, independent) | `lang/hadith` | section 4.4 step 2: published translations by edition, read twice | `docs/` only | no |
| F | `lang/fonts` | `tools/fonts/build.py`, the merged fonts, Bengali, the coverage test (section 3) | `res/font/` of both apps, `tools/fonts/` | yes |
| P | `lang/places` | measure GeoNames' names per language and their size; then, if worth it, the names in `world.bin` (NWP2) and the search's folding | `tools/geo/`, `WorldPlaces.kt`, `world.bin` | yes |
| A1 | `lang/core` | steps A, B of 2.13 | `core/prayer`, `face` | yes |
| A2 | `lang/alerts-wear` | steps C, D | `alerts`, `wear` | yes |
| A3 | `lang/phone` | step E | `app` except widgets and notification | yes |
| A4 | `lang/surfaces` | step F | `app/.../widget`, `app/.../notify` | yes |
| A5 | `lang/settings` | step G | settings, formats | yes |
| Q | `lang/tests` | step H, and the per-language runs | tests of all modules | yes |
| L-xx (nine, a few at a time) | `lang/in`, `lang/tr`... | passes A and B, reconciling, back-translation, renders, the review sheet (5.2) | only `values-<tag>/` in `app`, `wear`, `alerts`, `shared`; `lang/<tag>/` | for the renders |
| S | `lang/store` | the listing and the privacy policy per reviewed language | `docs/` | no |

Order: (1) preparation; (2) A1; (3) A2, A3, A4, F side by side; (4) A5 and Q's widening, then **the checkpoint: the
app with English and Arabic only, every test green, every picture as in 0.33**; (5) the Latin languages, three
helpers at a time (translation passes need no Gradle; their renders queue at the lock); (6) Russian, then Urdu and
Bengali; (7) the reviews, fixes, the release.

Rough size: the code about 17 helper-days (2.13); preparation about 9; each language about 2 to 2.5 (glossary half a
day, passes and reconciling one, renders and fixes up to one), so about 20 for nine; reviews, store and release
about 6. **About 50 helper-days**, perhaps eight to ten calendar days with three or four helpers on the small
machine, where Gradle and the picture tests, not the translating, set the pace. These are guesses.

### 7.2 What can be prepared before 0.33 is merged, without conflict

Only **new files**, and research:

- G, T, R in full (new folders; documents).
- X's first draft (to be refreshed for the welcome and ringing screens, whose texts 0.33 is changing).
- A1's new package `core/.../text/` with its tests, **not yet used by anything** (new files only; `fix/033-core`
  touches other files).
- F's script and the size measurements (no font is replaced until after the merge).
- P's measurements (GeoNames' files must be downloaded again: nothing outside the repository survives a session).
- The Wear OS emulator photograph of 3.4 (does a watch have Bengali, Urdu and Cyrillic letters?), since its answer
  changes the font plan.

Not before the merge: anything in `app/src/main/res/values*`, the onboarding and the ringing screen (being redesigned
on `design/033-welcome` and `design/033-ring`), `WorldPlaces.kt` and `tools/geo/` (rewritten on `fix/033-size`),
`wear/.../ui/` (changed on `fix/033-wear`), the widgets (`fix/033-widgets`).

### 7.3 Tests to add (none of today's is weakened)

| Test | Module | Fails when |
|---|---|---|
| `LangsTest` | core | a language lacks a word of `Words`; digits do not round-trip; `Langs.of` answers wrongly for "in"/"id", for an unknown tag, for a region tag |
| `WireCompatTest` | core | 0.33's reader (kept as a copy in the test) cannot read 0.34's `WatchConfig`, `LocalSetup` or `FaceDesign`, or reads "tr" as anything but "the watch's own language"; or the reverse |
| `StringsCompleteTest` | app, wear, alerts, shared | a key is missing in a shipped language; arguments differ from the English; a plural lacks a form its language needs or has one it does not; a digit is written into a text (today's `NumeralsInStringsTest`, widened); a language is complete in one module and not another |
| `GlossaryTest` | app | a text uses a rejected variant of a glossary term ("Dzuhur" where the glossary says "Zuhur"), or a prayer's name differs between `app`, `wear`, `alerts` and the core words |
| `NoWrittenTextTest` | all | a source file chooses between two written texts by language, calls `uppercase()` or `take()` on shown text without the language, or builds a locale from "ar"/"en" (a scan of the source, with a short allow-list) |
| `PseudoLanguageTest` | app, wear | on any screen of `ScreenshotTest`, `PagesDesignTest` and the watch's screens, drawn in a made-up language whose every text is bracketed and a third longer, a text is shown without its brackets (it did not come from resources, or was joined from pieces) or is cut off. (Android's own pseudo-languages `en-XA`/`ar-XB` if Robolectric sees them; else a generated folder in the debug build only: to be settled in step H) |
| "Wrong language", widened | the 14 tests of 2.10 | by alphabet as today for Arabic, Urdu, Russian and Bengali screens; for Latin-letter languages, a text equal to its English source that is not on the allow-list |
| `FontCoverageTest` | app, wear | a character of a shipped language's texts, glossary, digits or punctuation is not in the font that draws it (reads the fonts' tables) |
| Fit tests per language | app, wear | `WidgetGalleryTest`, `WidgetEveryOptionTest`, `StatusNotificationFitTest`, the watch's tile and complication tests (a short text over seven characters), `StudioRenderTest`: with each language's longest names (German "Sonnenaufgang", Russian month names, Bengali line heights) |
| `PluralsTest` | app, alerts | 0, 1, 2, 3, 5, 11, 21, 22, 25, 101 through every plural in every language leaves an argument unfilled or picks the wrong form (Russian 21 минута, 22 минуты, 25 минут) |
| `CasingTest` | app | Turkish "ikindi" in capitals is not "İKİNDİ"; a language without capitals is changed |
| `BidiDigitsTest` | app | Urdu digits beside °, %, a minus or AM/PM come out in the wrong order (the 0.32 "°٢٥٩" case, for the other digit set) |
| `DisplayRuleTest` | core, app | in any language, a place in IL shows any flag or country name but Palestine's (rule 9) |
| `PublishedTextTest` | core | a quoted translation differs by one character from the text recorded in the owner's review documents; a text is shown without its translator |
| `Language034MigrationTest` | app | a 0.33 user's stored language, numerals, clock, widget options or face design reads differently after the update |
| Device runs | workflows | a Wear OS emulator photograph of each new alphabet (are the letters there?); `widgets.yml` once per new alphabet; a phone emulator set to each language for the store pictures |

### 7.4 Risks

1. **Merging with 0.33's welcome and ringing screens.** Both are being redesigned now; their texts will change and
   their layouts are tight. Remedy: nothing in 0.34 touches them before they are on `main`; they are the last screens
   to get their context and their translations; their designers should be told now that every label must survive a
   text a third longer (German) and a taller line (Bengali).
2. **The picture tests multiply.** 62 + 55 + the design tests, times eleven languages, on a machine with four cores
   where each test class runs in its own process. Remedy: by default the suite runs English, Arabic, the
   pseudo-language and **one "worst case" language per alphabet** (German for length, Russian, Urdu, Bengali); every
   language in full only on its own branch and before a release (`-PallLanguages`). GitHub's minutes are limited
   since the repository went private: `android.yml` must not grow elevenfold.
3. **A phone and a watch on different versions.** Covered by the formats' design (2.12 point 6) and `WireCompatTest`,
   but the watch can only be updated by the owner by hand: for a while a 0.34 phone in Turkish will talk to a 0.33
   watch in English. Say so in the release report.
4. **Fonts on the watch** (3.4): unknown until photographed. If a watch lacks an alphabet and the bundled font is the
   only way, the watch grows.
5. **Text grows.** German and Russian run a quarter to a third longer than English; the three-part controls
   (language, theme, numerals), the tab bar's labels and the widgets are the tight places. Fix the wording first.
6. **Terms that offend.** A wrong prayer name is a small error; "Ashura: fasting" in a Shia country, or a festival
   name one community rejects, is not. The glossary's "where communities differ" column is for this; Persian waits
   for the owner's answer (1.3).
7. **Malay contaminated with Indonesian** (and the reverse): the two are close and machine translation mixes them.
   Each needs its own glossary and its own reviewer; a check lists words that are specific to the other.
8. **Rights to published translations** (4.3): to be settled before more are added.
9. **The "other language" rule in the widgets** (2.5): removing it can change English and Arabic widgets by a pixel.
   The checkpoint of 7.1 (pictures as in 0.33) will show it; any difference must be explained, not accepted.
10. **Honesty of the result.** Renders and unit tests are not a phone; an AI's review is not a reader's. The release
    report for 0.34 must say for each language: made how, reviewed by whom (or by no one yet), seen on which device
    (or none).

### 7.5 What "done" means for 0.34

- The app, the watch app, the widgets, the notification, the tiles, the complications and Minhad Studio's faces read
  entirely in each shipped language, with its own prayer names, months, digits, plural forms and date order; nothing
  on any screen is English by accident (the tests of 7.3 hold it).
- English and Arabic look exactly as in 0.33.
- Each language has: a glossary with sources, a review sheet, a record of who reviewed it (or "beta"), and the list
  of what remains open.
- The hadith are shown as the owner's rule requires: Arabic always; a translation only if published and cited.
- `README.md`, `docs/ARCHITECTURE.md`, `docs/HANDOVER.md`, `docs/DESIGN.md` and `CLAUDE.md` (languages, the display
  rule in every language, "how to add a language") are updated.
