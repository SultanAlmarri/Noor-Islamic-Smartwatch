# The Islamic days and their evidence (0.30): the owner's review document

The owner, 29 November 2026: "you should put an icon for each event that happens on the calendar on the home screen.
Like the white days ... When the user taps it, it will give the hadith, authentic hadith for that specific event. And I
don't like the way you implemented it. Like every event in the calendar, it will just push the calendar up ... there
should be a feature to know when the beginning of Ramadan is, or when Eid is, or when Arafah is, instead of having to
look for it yourself." And, as for the times of du'a (docs/DUA_TIMES.md): "I really care about verifying the
authenticity of all the evidences and the correct interpretation as the big Sunni scholars define it", no bid'ah,
nothing Shia, Arabic as published, English only from a published translation.

Standard used (the same as 0.27): a text from Sahih al-Bukhari or Sahih Muslim, or a text of the Sunan graded sahih or
hasan by al-Albani (with the other graders the sources list). This document lists **every** text the app shows for the
Islamic days, with where it was read and how it was checked, and what was left out and why. The code that holds the
texts is `core/prayer/src/main/kotlin/com/noor/prayer/calendar/IslamicDays.kt` (the days themselves are
`IslamicCalendar.kt` beside it, unchanged since 0.27); `IslamicDaysTest` locks the references, the graders and the
translators. Change this document and the code together.

## 1. Where it is in the app

- **Home screen**: on a day that is one of the Islamic days, the Hijri date under the sky is followed by the day's sign
  (a small disc of sky), its name and a small ⓘ: "13 Rajab 1448 AH  (sign) White Days ⓘ". The line keeps its height
  whether a day has one or not. Touched, it opens the day's **sheet**: the sign and the name, what to do in one line
  (only what the hadith shown says), then each text as the times of du'a show theirs: whose words they are, the Arabic,
  the published English translation (in English), and the reference, grading, grader and translator on one small line
  (the compiler's name and the number, not the book's title: the owner, 25 December 2026; DUA_TIMES.md section 9).
  A text cut at its start or end shows "…" there.
- **The calendar** (touch the date): the days marked in the grid itself, a small dot in each kind's colour (a smaller
  dot for a day of a span: the last ten nights, the first ten of Dhu al-Hijjah, Tashreeq, the White Days). Under the
  days, one line of fixed height holds the month's Islamic days as small capsules (sign, day(s), name, ⓘ), scrolled
  sideways when there are more than fit; the one that holds the day on show is outlined in gold. A capsule opens the
  same sheet. The grid always has six rows, so the calendar keeps its height from month to month. The 0.27 list of the
  month's days under the grid and the "Times of du'a" button are gone (the owner: "I don't want to see the times of
  dua again on the bottom").
- **Coming days** (a row in the calendar: "Coming days · Ramadan begins · in 81 days ›"): the start of Ramadan, Eid
  al-Fitr, the Day of Arafah, Eid al-Adha and Ashura, soonest first, each with its weekday, Gregorian and Hijri date and
  "In 81 days" / "Tomorrow" / "Today", by the app's Hijri calendar (Umm al-Qura) and the user's Hijri adjustment; and one
  line: "By the Umm al-Qura calendar, with your Hijri adjustment. A month begins when its crescent is sighted, so the
  day the authorities announce may differ by one." (Bukhari 1909, shown in Ramadan's sheet, is the evidence for that.)
  A row opens the day's sheet.

The signs (no words on them): the dawn's sun for Tasu'a and Ashura (the days of fasting, as the times of du'a show the
fast), the crescent and stars for Ramadan, sparkles for its last ten nights, the mosque for the two Eids (their
prayer), the mountain for Arafah, the sun for the first ten days of Dhu al-Hijjah and for the days of Tashreeq, the full
Moon for the White Days.

## 2. How the texts were checked (29 November 2026)

- **sunnah.com and dorar.net could not be opened**: both answer automated clients with HTTP 403 (as in 0.27). Nobody
  tried to get past it. **The owner should open each sunnah.com link below once in a browser and compare.**
- **Check 1**, text and English: the open hadith dataset `fawazahmed0/hadith-api`
  (`https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/ara-<book>.min.json` and `eng-<book>.min.json`), which
  carries sunnah.com's text and English and, for the Sunan, the gradings of al-Albani, Shu'ayb al-Arna'ut, Muhyi al-Din
  'Abd al-Hamid, Ahmad Shakir, Bashar 'Awwad, Zubair Ali Zai, Abu Ghuddah. Its Sahih Muslim is numbered in sequence;
  Muslim's texts were found by searching the whole book and by its `arabicnumber` (1162.01 = 1162a and so on).
- **Check 2**, text and English again: a second dataset taken from sunnah.com by someone else,
  `AhmedBaset/hadith-json` v1.2.0 (`db/by_book/the_9_books/<book>.json`), searched by the text (its own numbers differ).
- **Check 2**, number and grading: **hadithunlocked.com** (sunnah.com's numbers with their letters, the Arabic, and
  "أحكام المحدّثين"), one page per reference; the page's Arabic was compared with the text without its vowels (it writes
  ﷺ where the datasets write «صلى الله عليه وسلم»).
- A script compared the app's Kotlin file itself with both datasets: every Arabic text is, character for character
  (vowels and the datasets' right-to-left marks included), a part of the hadith in both datasets; the letters of every
  English text are, whole and in order, in both datasets' English (the second dataset writes "(p.b.u.h)" for "(ﷺ)" in
  Bukhari 951, and breaks lines; nothing else differed). All 20 texts passed, byte for byte. The script is
  `tools/hadith/check_texts.py` (it downloads the two datasets and reads only); `IslamicDaysTest` keeps what can be kept
  in a unit test: references, graders, translators, no letter changed by the typesetting.
- The same script over 0.27's texts (`DuaEvidence.kt`), as a further check of them: 12 of the 14 it can check pass (in
  Unicode's canonical order of the vowel marks, which is how 0.27's file stores them); Tirmidhi 3513 differs as
  intended (without «كريم», DUA_TIMES.md 4.6), and Bukhari 1131 differs only in punctuation (0.27 copied hadithunlocked's
  print, without the dataset's dashes around «عَلَيْهِ السَّلاَمُ» and two commas): no letter differs.
- **Caution found**: the English the two datasets give for Muslim 1977e ("If anyone has in his possession a
  sacrificial animal …") translates 1977d's wording («وعنده أضحية»), not 1977e's («إذا رأيتم هلال ذي الحجة»). 1977e
  was therefore not used; 1977c, whose English matches its Arabic in both datasets and on hadithunlocked, is shown.
- The two datasets are two copies of sunnah.com, not two printed editions; hadithunlocked follows the same numbering.
  What was checked twice is that the app copies sunnah.com's text, number, grading and English faithfully.

### English translations (never our own)

As in 0.27: Sahih al-Bukhari, Muhsin Khan; Sahih Muslim, Abdul Hamid Siddiqui; Sunan Abi Dawud, Ahmad Hasan; Jami'
at-Tirmidhi, Darussalam (the last two attributions as sunnah.com gives them; the dataset says "Unknown": see
DUA_TIMES.md 2). What was changed, and only this: a space after a colon where the dataset has none; the closing full
stop or quotation mark the first dataset trims at the end of a text was put back as the second dataset has it; where
only part of a hadith is quoted in Arabic, the English is the matching part of the published translation and both are
marked "…". The English keeps the translators' own wording, including Siddiqui's "hair or nails" for «شعره وبشره»
(Muslim 1977c), "the 9th" (1134b), and Ahmad Hasan's "The Messenger of Allah (ﷺ) as saying:" (Abu Dawud 2438).

The line above each Arabic text that says whose words they are («عن أبي قتادة رضي الله عنه، عن النبي ﷺ») is written
by Minhad as a label; it is not part of the hadith. So is the line of what to do under the day's name (section 4).

## 3. Every text the app shows

Each: the reference(s), the grading as the app shows it, what both checks found, the translator, the page to open.

### Tasu'a (9 Muharram)

**Sahih Muslim 1134b**, Ibn 'Abbas. In Sahih Muslim. Shown to «التَّاسِعَ»; the narrator's gloss after it («وَفِي
رِوَايَةِ أَبِي بَكْرٍ قَالَ يَعْنِي يَوْمَ عَاشُورَاءَ») is left out (marked "…"): it is not the Prophet's ﷺ words, and
read alone it can be taken for Ibn 'Abbas's own view that Ashura is the ninth; the majority fast the ninth with the tenth
(Muslim 1134a: «فَإِذَا كَانَ الْعَامُ الْمُقْبِلُ إِنْ شَاءَ اللَّهُ صُمْنَا الْيَوْمَ التَّاسِعَ», read, not shown). Both
datasets: the same Arabic and English; hadithunlocked muslim:1134b: «صحيح (مسلم)». Siddiqui. https://sunnah.com/muslim:1134b

> «لَئِنْ بَقِيتُ إِلَى قَابِلٍ لأَصُومَنَّ التَّاسِعَ …»
>
> Abdullah b 'Abbas reported that the Messenger of Allah (ﷺ) had said: If I live till the next (year), I would definitely observe fast on the 9th …

### Ashura (10 Muharram)

**Sahih Muslim 1162a**, Abu Qatadah, the part on Ashura (the long hadith of the Prophet's ﷺ fasting). In Sahih Muslim.
Both datasets and hadithunlocked muslim:1162a agree («صحيح (مسلم)»). Siddiqui. https://sunnah.com/muslim:1162a

> «… وَصِيَامُ يَوْمِ عَاشُورَاءَ أَحْتَسِبُ عَلَى اللَّهِ أَنْ يُكَفِّرَ السَّنَةَ الَّتِي قَبْلَهُ»

**Sahih al-Bukhari 2004**, Ibn 'Abbas: he ﷺ fasted it and ordered it to be fasted. "Agreed upon": hadithunlocked
bukhari:2004 «متفق عليه (عبد الباقي)» (al-Lu'lu' wa-l-Marjan); its counterpart in Muslim (1130, the same route through
Ayyub and 'Abdullah ibn Sa'id ibn Jubayr) was found in the first dataset. Muhsin Khan. https://sunnah.com/bukhari:2004

### Ramadan begins (1 Ramadan)

**Sahih al-Bukhari 38 · Sahih Muslim 760a**, Abu Hurayrah. Agreed upon: the same words in both, read in both datasets
and on hadithunlocked (bukhari:38, muslim:760a). Muhsin Khan. https://sunnah.com/bukhari:38, https://sunnah.com/muslim:760a

> «مَنْ صَامَ رَمَضَانَ إِيمَانًا وَاحْتِسَابًا غُفِرَ لَهُ مَا تَقَدَّمَ مِنْ ذَنْبِهِ»

**Sahih al-Bukhari 1909**, Abu Hurayrah: fast at the sighting of the crescent. Agreed upon: hadithunlocked «متفق عليه
(عبد الباقي)»; Muslim 1081b and 1081c (the same route, Muhammad ibn Ziyad) read on hadithunlocked. Muhsin Khan.
https://sunnah.com/bukhari:1909

> «صُومُوا لِرُؤْيَتِهِ، وَأَفْطِرُوا لِرُؤْيَتِهِ، فَإِنْ غُبِّيَ عَلَيْكُمْ فَأَكْمِلُوا عِدَّةَ شَعْبَانَ ثَلاَثِينَ»

### The last ten nights (21 Ramadan to the month's end)

**Sahih al-Bukhari 2024 · Sahih Muslim 1174**, 'A'ishah (al-Bukhari's wording). Agreed upon (hadithunlocked «متفق عليه
(عبد الباقي)»; both read). Muhsin Khan. https://sunnah.com/bukhari:2024

> «كَانَ النَّبِيُّ صلى الله عليه وسلم إِذَا دَخَلَ الْعَشْرُ شَدَّ مِئْزَرَهُ، وَأَحْيَا لَيْلَهُ، وَأَيْقَظَ أَهْلَهُ»

Then the two texts the times of du'a already show for these nights, as they are (DUA_TIMES.md 4.6): **Bukhari 2017**
(seek Laylat al-Qadr in the odd nights of the last ten) and **Tirmidhi 3513** (its du'a, without «كريم»).

### Eid al-Fitr (1 Shawwal)

**Sunan Abi Dawud 1134**, Anas, the Prophet's ﷺ words (the start, the people's two days of play, is left out, "…").
Sahih: al-Albani (both checks; also Muhyi al-Din: sahih, al-Arna'ut: «إسناده صحيح», Zubair Ali Zai: isnad sahih).
Ahmad Hasan. https://sunnah.com/abudawud:1134

> «… إِنَّ اللَّهَ قَدْ أَبْدَلَكُمْ بِهِمَا خَيْرًا مِنْهُمَا يَوْمَ الأَضْحَى وَيَوْمَ الْفِطْرِ»

**Sahih al-Bukhari 1503**, Ibn 'Umar: Zakat al-Fitr, paid before the people go out to the prayer. In Sahih al-Bukhari
(both checks). Muhsin Khan (with his note "One Sa' = 3 Kilograms approx.", as published). https://sunnah.com/bukhari:1503

**Sahih al-Bukhari 953**, Anas: he ﷺ did not go out on the day of al-Fitr until he had eaten dates, an odd number. In
Sahih al-Bukhari (both checks). Muhsin Khan. https://sunnah.com/bukhari:953

**Sahih al-Bukhari 1990 · Sahih Muslim 1137**, 'Umar: the two days on which the Prophet ﷺ forbade fasting. Agreed upon
(hadithunlocked «متفق عليه (عبد الباقي)»; Muslim 1137 read on hadithunlocked, in another edition's spelling). Al-Bukhari's
own note after it (on the name of Abu 'Ubayd's patron) is left out ("…"). Muhsin Khan. https://sunnah.com/bukhari:1990

### The first ten days of Dhu al-Hijjah (1–8; the 9th is Arafah's own)

**Sunan Abi Dawud 2438 · Jami' at-Tirmidhi 757**, Ibn 'Abbas (Abu Dawud's wording, which names the ten). Sahih:
al-Albani on both (both checks; also on 2438 Muhyi al-Din and al-Arna'ut: sahih; on 757 at-Tirmidhi «حسن صحيح غريب»,
Ahmad Shakir: sahih, Bashar 'Awwad: hasan sahih, Zubair Ali Zai: sahih). Ahmad Hasan. https://sunnah.com/abudawud:2438,
https://sunnah.com/tirmidhi:757 (Al-Bukhari has it as 969, but in the editions its wording differs and al-Bukhari placed it
under the days of Tashreeq; the clearer wording, which says "the ten", is shown.)

> «مَا مِنْ أَيَّامٍ الْعَمَلُ الصَّالِحُ فِيهَا أَحَبُّ إِلَى اللَّهِ مِنْ هَذِهِ الأَيَّامِ. يَعْنِي أَيَّامَ الْعَشْرِ …»

**Sahih Muslim 1977c**, Umm Salamah: who will sacrifice takes nothing of his hair or skin once the ten begin. In Sahih
Muslim (both checks; hadithunlocked muslim:1977c). Sufyan's remark after it is left out ("…"). Siddiqui.
https://sunnah.com/muslim:1977c

> «إِذَا دَخَلَتِ الْعَشْرُ وَأَرَادَ أَحَدُكُمْ أَنْ يُضَحِّيَ فَلاَ يَمَسَّ مِنْ شَعَرِهِ وَبَشَرِهِ شَيْئًا …»

### The Day of Arafah (9 Dhu al-Hijjah)

**Sahih Muslim 1162a**, Abu Qatadah, the part on Arafah ("…" at both ends). In Sahih Muslim. Siddiqui.

> «… صِيَامُ يَوْمِ عَرَفَةَ أَحْتَسِبُ عَلَى اللَّهِ أَنْ يُكَفِّرَ السَّنَةَ الَّتِي قَبْلَهُ وَالسَّنَةَ الَّتِي بَعْدَهُ …»

**Sahih Muslim 1348**, 'A'ishah: no day on which Allah frees more from the Fire. In Sahih Muslim (both checks;
hadithunlocked muslim:1348). Siddiqui. https://sunnah.com/muslim:1348

Then **Tirmidhi 3585** (the best du'a is the du'a of the Day of Arafah), as the times of du'a show it (DUA_TIMES.md
4.5: hasan by al-Albani; Zubair Ali Zai: da'if).

### Eid al-Adha (10 Dhu al-Hijjah)

**Sunan Abi Dawud 1134**, as for Eid al-Fitr. **Sahih al-Bukhari 951**, al-Bara': first the prayer, then the
sacrifice (the Arabic from the Prophet's ﷺ words, "…"; the English whole). In Sahih al-Bukhari (both checks). Muhsin
Khan. https://sunnah.com/bukhari:951. **Bukhari 1990 · Muslim 1137**, as for Eid al-Fitr.

### The days of Tashreeq (11–13 Dhu al-Hijjah)

**Sahih Muslim 1141a**, Nubayshah al-Hudhali: «أَيَّامُ التَّشْرِيقِ أَيَّامُ أَكْلٍ وَشُرْبٍ». In Sahih Muslim (both
checks). Siddiqui. https://sunnah.com/muslim:1141a

**Sahih Muslim 1141b** (labelled «وفي رواية لمسلم»): «… وَزَادَ فِيهِ وَذِكْرٍ لِلَّهِ», Siddiqui: "… with this addition:
"And remembrance of Allah."" https://sunnah.com/muslim:1141b

**Sahih al-Bukhari 1997**, 'A'ishah and Ibn 'Umar: fasting on them was allowed only to the pilgrim without a sacrifice.
In Sahih al-Bukhari (both checks). Muhsin Khan. https://sunnah.com/bukhari:1997

### The White Days (13–15 of each month but Ramadan and Dhu al-Hijjah)

**Jami' at-Tirmidhi 761**, Abu Dharr. "Hasan sahih: al-Albani" (both checks; also at-Tirmidhi: hasan, Ahmad Shakir:
hasan sahih, Bashar 'Awwad: hasan, Zubair Ali Zai: isnad hasan; hadithunlocked adds Ibn Hibban: sahih). At-Tirmidhi's
notes after it are left out ("…"). Darussalam. https://sunnah.com/tirmidhi:761 (Also an-Nasa'i 2424, hasan by
al-Albani, read, not shown.)

> «يَا أَبَا ذَرٍّ إِذَا صُمْتَ مِنَ الشَّهْرِ ثَلاَثَةَ أَيَّامٍ فَصُمْ ثَلاَثَ عَشْرَةَ وَأَرْبَعَ عَشْرَةَ وَخَمْسَ عَشْرَةَ …»

**Sahih al-Bukhari 1981**, Abu Hurayrah: three days of every month (in al-Bukhari's chapter «باب صيام أيام البيض: ثلاث
عشرة وأربع عشرة وخمس عشرة»). In Sahih al-Bukhari (both checks). Muhsin Khan. https://sunnah.com/bukhari:1981

## 4. The line of what to do (Minhad's words, from the texts shown)

| Day | English | Arabic | From |
|---|---|---|---|
| Tasu'a | Fasting the 9th | صيام التاسع | Muslim 1134b |
| Ashura | Fasting | الصيام | Muslim 1162a, Bukhari 2004 |
| Ramadan begins | Fasting, from the sighting of the crescent | الصيام لرؤية الهلال | Bukhari 38, 1909 |
| The last ten nights | Night prayer, and seeking Laylat al-Qadr | إحياء الليل، وتحرّي ليلة القدر | Bukhari 2024, 2017 |
| Eid al-Fitr | Zakat al-Fitr before the prayer · dates before going out · no fasting | زكاة الفطر قبل الصلاة · تمرات قبل الخروج · لا صيام | Bukhari 1503, 953, 1990 |
| The first ten of Dhu al-Hijjah | Good deeds · whoever will sacrifice leaves his hair and skin | العمل الصالح · من أراد أن يضحّي فلا يمسّ من شعره وبشره شيئًا | Abu Dawud 2438, Muslim 1977c |
| Arafah | Fasting · du'a | الصيام · الدعاء | Muslim 1162a, Tirmidhi 3585 |
| Eid al-Adha | The prayer, then the sacrifice · no fasting | الصلاة ثم النحر · لا صيام | Bukhari 951, 1990 |
| Tashreeq | Eating, drinking and remembering Allah · no fasting | أكل وشرب وذكر لله · لا صيام | Muslim 1141a-b, Bukhari 1997 (the pilgrim without a sacrifice excepted, as the text shown says) |
| White Days | Fasting days 13, 14 and 15 | صيام أيام ١٣ و١٤ و١٥ | Tirmidhi 761 |

Arafah's "Fasting" is the text's (Muslim 1162a); whether the pilgrim at Arafah fasts is not addressed (most scholars
hold he does not: Bukhari 1988, the Prophet ﷺ drank at Arafah; not researched further, not shown).

## 5. Left out, and why

| Left out | Why |
|---|---|
| Al-Bukhari 969 as the shown text for the ten days | Its wording differs between the editions and al-Bukhari placed it under the days of Tashreeq; Abu Dawud 2438 / Tirmidhi 757 (sahih) say "the ten" plainly |
| Fasting the nine days of Dhu al-Hijjah (Abu Dawud 2437) | Disputed (and 'A'ishah's report in Muslim 1176); not researched to this standard. "Good deeds" (Abu Dawud 2438) covers it |
| "Fast a day before it or after it" for Ashura (Musnad Ahmad) | Not researched to this standard; the app shows only Muslim 1134b (the ninth) |
| Takbir in the ten days, the Eid's ghusl, takbir on the way | Companions' practice or texts not checked to this standard; not shown |
| Muslim 1977e (the crescent of Dhu al-Hijjah) | Its English in both datasets belongs to 1977d (section 2); 1977c is shown |
| The Islamic New Year, the Prophet's birthday, Isra' and Mi'raj, mid-Sha'ban, the first of Rajab | Not among the days (0.27: no authentic text marks them for an act of worship) |

## 6. What the owner should open himself

1. Each sunnah.com link above, in a browser (sunnah.com refused this session): the number, the Arabic, the English and
   its translator, and for the Sunan the grading (Abu Dawud 1134, Abu Dawud 2438, Tirmidhi 757, Tirmidhi 761).
2. Optionally dorar.net for the same four gradings (al-Albani's verdicts).
3. The dates in "Coming days" follow Umm al-Qura and the Hijri adjustment in Settings; the day is fixed by the
   authorities' sighting of the crescent and may differ by one (the app says so on that page).

## 7. Addresses read (29 November 2026)

- cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/: ara- and eng-bukhari, -muslim, -abudawud, -tirmidhi, -nasai (.min.json).
- raw.githubusercontent.com/AhmedBaset/hadith-json/v1.2.0/db/by_book/the_9_books/: bukhari, muslim, abudawud, tirmidhi, nasai, ibnmajah (.json).
- hadithunlocked.com/: muslim:1134a, 1134b, 1162a, 1162b, 760a, 1174, 1137, 1977a–f, 1348, 1141a, 1141b, 1081a–c;
  bukhari:2004, 38, 1909, 2024, 1503, 953, 1990, 951, 1997, 1981; abudawud:1134, 2438; tirmidhi:757, 761; nasai:2424.
- Not opened: sunnah.com and dorar.net (403).
