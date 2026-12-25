# Times of du'a (أوقات الإجابة), 0.27: the owner's review document

The owner, 28 November 2026: "something in the app for ساعة الاستجابة ... all based on authentic hadith ... Mention
all the times of istijaba ... when the user will press that icon, he will just get the hadith ... a timer for how much
time there is ... minor options like to see نصف الليل and الثلث الأخير من الليل. But the home screen, try to keep it as
much as it is." Then the prayer of Dawud, and: "I really care about verifying the authenticity of all the evidences and
the correct interpretation as the big Sunni scholars define it." And on translations: "keep the original hadith text
that is in Arabic, and for the English version, I don't want you to translate it yourself. Go to the most accredited
and trustworthy translations."

Standard used: sahih or hasan by a recognised Sunni scholar, from any Sunni collection. This document lists **every**
text the app shows, word for word, with where it was read; what the app computes and the scholars' definition behind
it; and what was left out and why. The code that holds the texts is
`core/prayer/src/main/kotlin/com/noor/prayer/dua/DuaEvidence.kt`; the times are `DuaTimes.kt` beside it. Change this
document and the code together.

## 1. Where it is in the app

- **Home screen**: nothing is added under the prayer times; the shape is unchanged. A small disc with two raised hands
  stands in the sky's upper corner (the end opposite the reading start: top right in English, top left in Arabic),
  level with the place. While a timed window is under way it is lit: gold sky, a soft glow, and a thin ring round it
  that empties with the time left; TalkBack reads "Time of du'a: The last third of the night, 1 h 20 min left". (0.30)
  Otherwise it is there all the same, unlit: the hands on a disc of glass like the place's capsule, no ring; TalkBack
  reads "Times of du'a. Next: The last third of the night, in 5 h 10 min" (the owner, 29 November 2026: "I want that
  icon to always remain there"). It has no words on it. Touching it opens the page.
- **The page "Times of du'a" / «أوقات الإجابة»**: opened from the sign. (0.27 also put a button for it in the date
  sheet; 0.30 took it out, the owner: "when I click on the calendar, I don't want to see the times of dua again on the
  bottom".) From the top: what is under way
  now with a live countdown of the time left and the hour it ends (or, when nothing is, what comes next and how soon);
  **Tonight**: a bar from Maghrib to Fajr with midnight and the last third marked, and the four moments with their
  times; **The prayer of Dawud** tonight, three spans; **Through the year**: the hour on Friday, the Day of Arafah, the
  last ten nights, the fasting person's du'a, each with when it comes next; **In every prayer**: at the Adhan and until
  the iqamah, at the end of the obligatory prayers, in prostration (no clock). Every item has a small ⓘ: touched,
  a sheet shows its evidence (the Arabic, the published English translation in English, the reference with the
  grading, the grader and the translator on one small line: the compiler's name and the number, not the book's title,
  the owner, 25 December 2026; section 9). Nothing else.

## 2. How the evidence was checked

Two independent checks were made on 28 November 2026 (the reports are in the session's notes; their findings are
below). Where they differed, the second's corrections were followed.

- **sunnah.com and dorar.net could not be opened**: both answer automated clients with a Cloudflare page (HTTP 403).
  Nobody tried to get past it. **Before release, someone should open each sunnah.com link below in a browser and
  compare** (a few minutes' work).
- Instead, the texts and gradings were read from: the open hadith dataset `fawazahmed0/hadith-api` (it carries the
  voweled Arabic, sunnah.com's numbering and its gradings: al-Albani, Zubair Ali Zai, Ahmad Shakir, Shu'ayb
  al-Arna'ut, Bashar 'Awwad Ma'ruf, Muhyi al-Din 'Abd al-Hamid, Abu Ghuddah); hadithunlocked.com (sunnah.com's numbers,
  including 758a and 1159k, with "أحكام المحدثين"); en.tohed.com (al-Albani's and Zubair Ali Zai's verdicts with the
  takhrij); pages reproducing dorar.net's verdicts (surahquran.com); and for the scholars' definitions binbaz.org.sa,
  islamqa.info, islamweb.net, shamela.ws, hadeethenc.com, islamonline.net, and al-Daraqutni's *al-Ilzamat wa-l-Tatabbu'*
  in the OpenITI corpus.
- **Caution found by the second check**: the dataset numbers Sahih Muslim sequentially (its `758.json` is another
  hadith). Muslim's texts were found by searching the whole book; the numbers below are sunnah.com's ('Abd al-Baqi's,
  with sunnah.com's letters).
- Every Arabic text the app shows was compared, by a script, character for character (harakat and the dataset's
  right-to-left marks included) with the reports' copies: all match. The one deliberate difference is the Laylat
  al-Qadr du'a without «كريم» (section 4.6).

### English translations (the owner: never our own)

The English is the published translation that sunnah.com carries, as the open dataset reproduces it
(`https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/eng-<book>/<n>.json`, and for Muslim the whole
`eng-muslim.min.json`, read on 28 November 2026). Translators:

| Book | Translator shown | Basis |
|---|---|---|
| Sahih al-Bukhari | Muhsin Khan | the dataset names him (`eng-bukhari`: "Muhsin Khan") |
| Sahih Muslim | Abdul Hamid Siddiqui | the dataset names him (`eng-muslim`: "Abdul Hamid Siddiqui"); the texts used are in his style ("reported") |
| Sunan Abi Dawud | Ahmad Hasan | the dataset says "Unknown"; sunnah.com's English of Abu Dawud is Prof. Ahmad Hasan's, and these texts are in his style ("Narrated X: ...") |
| Jami' at-Tirmidhi, Sunan an-Nasa'i | Darussalam | the dataset says "Unknown"; sunnah.com's English of both is Darussalam's, and these texts are in its style ("X narrated:", "It was narrated from") |

**Not verified**: the attribution of the last two rows on sunnah.com itself (403). Check when sunnah.com is opened.

What was changed in a published translation, and only this:
- a space after a colon where the dataset has none ("Abu Huraira:Allah's" → "Abu Huraira: Allah's");
- closing quotation marks and full stops that the dataset trims at the end of a text were put back;
- the transliterations in parentheses that Darussalam adds after a du'a (Tirmidhi 3513, 3585) are not shown;
- in Tirmidhi 3513, the bracketed "[Generous,]" is not shown, as «كريم» is not shown in the Arabic (section 4.6);
- where only part of a hadith is quoted in Arabic (Muslim 612e, 1159l; Abu Dawud 524), the English is the matching
  part of the published translation, marked "…". (Bukhari 935's Arabic begins at «فِيهِ», after "he talked about
  Friday": it is marked "…", and its English is given whole, which says so.)

Where no published English translation exists (al-Albani's Sahih al-Jami' 3030), **the Arabic is shown alone**.

The line above each Arabic text that says whose words they are ("عن أبي هريرة رضي الله عنه، عن النبي ﷺ") is
written by Minhad as a label, in the standard form of a takhrij; it is not part of the hadith. A Companion's question or
words are labelled with his name only ("عن أبي أمامة رضي الله عنه").

## 3. The definitions behind the times

### 3.1 The night: from Maghrib (sunset) to Fajr (true dawn)

- **Ibn Baz**, Nur 'ala ad-Darb (binbaz.org.sa, fatwa 17595), asked whether the night runs to sunrise or to Fajr:
  «الليل من غروب الشمس إلى طلوع الفجر، هذا الليل، من غروب الشمس إلى طلوع الفجر الصادق، وأفضل أوقاته الثلث الأخير
  لقول النبي ﷺ: ينزل ربنا إلى السماء الدنيا كل ليلة حين يبقى ثلث الليل الآخر ...». islamweb.net (English fatwa
  376972) quotes him the same way from Majmu' al-Fatawa.
- **Ibn 'Uthaymin**, Jalasat Ramadaniyya 12/20 (shamela.ws/book/7679/244): «ثلث الليل كم في الوقت الحاضر؟ نحسب من
  غروب الشمس إلى طلوع الفجر».
- **Ibn Hajar**, Fath al-Bari on Bukhari 1145, that the descent lasts until Fajr: «حَتَّى الْفَجْرِ ... حَتَّى يَنْفَجِرَ
  الْفَجْرُ ... حَتَّى يَطْلُعَ الْفَجْرُ. وَكَذَا اتَّفَقَ مُعْظَمُ الرُّوَاةِ عَلَى ذَلِكَ ...».
- A minority view (night to sunrise) is reported from Ibn Taymiyya's al-Ikhtiyarat by AMJA fatwa 22706; not opened,
  not used. No recognised scholar was found who counts the night from Isha.
- **Computed**: `night = Fajr − Maghrib` from the day's own prayer times (the same as the home screen's, official
  timetables included), with the user's Hijri adjustment for the Hijri dates.
- At high latitudes Fajr may come from the app's high-latitude rule (Settings); the night's marks are then only as
  good as that Fajr. The page does not yet say so where that rule is active (open point, section 6).

### 3.2 The last third: `Fajr − night/3` until Fajr

- Every source in 3.1 computes it this way; Ibn Baz (islamweb 376972): a nine-hour night's last third begins at the
  start of its seventh hour.
- Muslim has other wordings (the first third has passed; half; two thirds). At-Tirmidhi (after 446): «وَهُوَ أَصَحُّ
  الرِّوَايَاتِ» of the last-third wording; Ibn Hajar, Fath al-Bari: «قَالَ التِّرْمِذِيُّ: رِوَايَةُ أَبِي هُرَيْرَةَ أَصَحُّ
  الرِّوَايَاتِ فِي ذَلِكَ ... وَأَمَّا الرِّوَايَاتُ الْمُطْلَقَةُ، فَهِيَ مَحْمُولَةٌ عَلَى الْمُقَيَّدَةِ».
- «جوف الليل الآخر» (Tirmidhi 3499) lies inside it: Ibn Rajab, Jami' al-'Ulum wal-Hikam p. 273, as quoted in islamqa
  132950: «جوف الليل الآخر ... وسط النصف الثاني، وهو السدس الخامس من أسداس الليل، وهو الوقت الذي ورد فيه النزول
  الإلهي».

### 3.3 Midnight (نصف الليل): `Maghrib + night/2`, the end of Isha's preferred time, not a time of istijaba

- islamqa 132950: «تحديد نصف الليل يكون بحساب الوقت من مغيب الشمس إلى طلوع الفجر، فنصف ما بينهما هو آخر وقت
  العشاء الاختياري»; islamqa 67911 the same, with a worked example.
- After midnight: the time of those with an excuse until Fajr (Ibn Taymiyya, Ibn Baz, the Permanent Committee, per
  islamqa 132950); Ibn 'Uthaymin held that Isha's time ends at midnight (ash-Sharh al-Mumti' 2/53, as cited there; not
  opened). Both use the same midpoint. The app says "End of Isha's preferred time" («آخر وقت العشاء المختار»), which
  both views accept.

### 3.4 The prayer of Dawud: sleep until midnight, stand until five sixths of the night, sleep the last sixth

- The order sleep, stand, sleep is fixed: **Ibn Hajar**, Fath al-Bari on 1131, on Muslim 1159l's «ثُمَّ»: «وَفِي رِوَايَةِ
  ابْنِ جُرَيْجٍ مِنَ الْفَائِدَةِ تَرْتِيبُ ذَلِكَ بِثُمَّ، فَفِيهِ رَدٌّ عَلَى مَنْ أَجَازَ فِي حَدِيثِ الْبَابِ أَنْ تَحْصُلَ السُّنَّةُ
  بِنَوْمِ السُّدُسِ الْأَوَّلِ مَثَلًا، وَقِيَامِ الثُّلُثِ، وَنَوْمِ النِّصْفِ الْأَخِيرِ، وَالسَّبَبُ فِي ذَلِكَ أَنَّ الْوَاوَ لَا تُرَتِّبُ».
- The standing is the fourth and fifth sixths: **al-Qari**, Mirqat al-Mafatih 1225: «نِصْفَهُ الْأَوَّلَ ... ثُلُثَهُ ...
  وَهُوَ السُّدُسُ الرَّابِعُ وَالْخَامِسُ ... سُدُسُهُ الْأَخِيرُ، ثُمَّ يَقُومُ عِنْدَ الصُّبْحِ».
- **The night is counted from Maghrib to Fajr**, as in 3.1, **and the sleep begins after Isha** (0.35). The owner asked
  (7 December 2026): "how am I going to sleep as soon as Maghrib? Al-Isha prayer will pass me." Two independent studies
  were made (`docs/research/035_DAWUD_NIGHT_A.md` and `_B.md`; each opened the texts itself) and agree:
  - Nobody was found who holds that one sleeps at sunset. **Ibn 'Uthaymin**, asked exactly this in his lesson on Zad
    al-Mustaqni' (Kitab as-Salah 38a, alathar.net), keeps the midnight counted from sunset and answers: «ينام بعد العشاء
    إلى أن ينتصف الليل». **Ibn Baz** (binbaz.org.sa, fatwa 11275) counts the half from sunset: «فإذا كان الليل اثنا عشر؛
    بدأ النصف في أول الساعة السابعة بعد غروب الشمس». **al-Mubarakpuri**, Mir'at al-Mafatih 1232 (4/222), gives two
    readings, the first («الظاهر») that one sleeps from one's usual bedtime until the half of the night, the second that
    the night is counted without the time in which one does not usually sleep; and calls sleeping from sunset
    far-fetched («والقول بأنه ينام من أول الغروب لا يخلو عن بُعد»). islamweb 501544 counts from sunset.
  - **Another recognised view** counts the night from after Isha to Fajr and halves that: **'Abd al-Muhsin al-'Abbad**,
    Sharh Sunan Abi Dawud (13/287 in Shamela's numbering, read in islamqa 194615's quotation: «ينام نصف الليل يعني: بعد
    صلاة العشاء، فيحسب من بعد صلاة العشاء إلى طلوع الفجر»), and islamqa 194615 itself. islamweb 56593 gives both.
  - Neither study found a classical commentator (Ibn Hajar, al-'Ayni, an-Nawawi, al-Qari) saying where the night starts
    for this division.
- **Computed**, the default (Maghrib): sleep from Isha (from Maghrib where Isha does not occur, or falls after midnight)
  to `Maghrib + night/2`, stand to `Fajr − night/6`, sleep to Fajr. **The choice "from Isha"** (on the card, saved as
  `dawudFromIsha`): with `n = Fajr − Isha`, stand from `Isha + n/2` to `Fajr − n/6`. Where Isha does not occur, both are
  the first. `NightMarks.dawud` (core), `DuaTimesTest.theDawudPlanCountsFromMaghribOrFromIsha`. The card says whose
  reckoning each is (Ibn Baz and Ibn 'Uthaymin; al-'Abbad).

### 3.5 Friday: from Asr to Maghrib

- Two views; the stronger, by Ibn al-Qayyim's judgment, is the last hour after Asr: Zad al-Ma'ad (quoted in islamqa
  112165 and on islamonline.net): «وأرجح هذه الأقوال: قولان تضمَّنتهما الأحاديث الثابتة، وأحدهما أرجح من الآخر ...
  القول الثاني: ... بعد صلاة العصر. وهذا أرجح القولين، وهو قول عبد الله بن سلام وأبي هريرة والإمام أحمد وخلق». And
  (1/394): «وعندي: أن ساعة الصلاة ساعة ترجى فيها الإجابة أيضاً، فكلاهما ساعة إجابة، وإن كانت الساعة المخصوصة هي آخر
  ساعة بعد العصر».
- Imam Ahmad, in at-Tirmidhi after 489: «أَكْثَرُ الأَحَادِيثِ فِي السَّاعَةِ الَّتِي تُرْجَى فِيهَا إِجَابَةُ الدَّعْوَةِ أَنَّهَا
  بَعْدَ صَلاَةِ الْعَصْرِ». Ibn Baz: «ما بعد صلاة العصر إلى غروب الشمس» (islamqa 112165, Fatawa 12/401).
- 'Abdullah ibn Salam (his words, Tirmidhi 491, hasan sahih by at-Tirmidhi, sahih by al-Albani): «هِيَ بَعْدَ الْعَصْرِ
  إِلَى أَنْ تَغْرُبَ الشَّمْسُ».
- **Computed**: every Friday from Asr (the user's Asr method) to Maghrib. The texts say "seek it" («فَالْتَمِسُوهَا»),
  so it is shown as the time in which the hour is sought, not a certain minute. Its "last hour" (the day divided in
  twelve, al-'Abbad, Sharh Sunan Abi Dawud 8/133 via hadeethenc 65755) is not drawn separately: no major scholar's
  statement was found on whether the twelve hours start at Fajr or at sunrise.
- **The second view** (from when the imam sits until the prayer ends, Muslim 853) is shown in the sheet as "Another
  view", without a clock. **Its criticism (here only)**: al-Daraqutni, al-Ilzamat wa-t-Tatabbu' item 40, held that
  it is Abu Burdah's own words: «وهذا الحديث لم يسنده غير مخرمة بن بكير عن أبية عن أبي بردة. وقد رواه جماعة عن أبي
  بردة من قوله ... والصواب من قول أبي بردة منقطع»; al-Albani at Abu Dawud 1049 (the same hadith): «ضعيف والمحفوظ
  موقوف». Defended as the Prophet's ﷺ words by Muslim («حديث أبي موسى أجود شيء في هذا الباب وأصحه»), al-Bayhaqi, Ibn
  al-'Arabi, an-Nawawi («هو الصحيح بل الصواب») and Ibn Baz («والصواب ثبوت رفعه»), per islamqa 112165. Ibn 'Uthaymin
  favoured this time (islamqa 112165).

### 3.6 The Day of Arafah: 9 Dhu al-Hijjah, Fajr to Maghrib

- islamweb fatwa 496261: «فيوم عرفة لغير الحاج كغيره من الأيام يبدأ بطلوع الفجر، وينتهي بغروب الشمس ... وجميع نهاره وقت
  مناسب للدعاء».
- Which date: the app's Hijri calendar (Umm al-Qura, with the user's adjustment): islamqa 140011: «يوم عرفة وصيامه هو
  اليوم التاسع من شهر ذي الحجة، ويتحدد لكلّ بلد بحسب رؤيتهم لهلال ذي الحجة». The opposing view (Makkah's date) was not
  researched.
- Whether the virtue of the du'a is for those not at Arafah: disputed; islamqa 70282 holds the stronger view is that it
  covers everyone. The app names the day only ("The Day of Arafah").

### 3.7 The last ten nights of Ramadan: Maghrib to Fajr, from the night of the 21st to the month's last

- islamqa 234012: they begin with the night of the 21st, at sunset after the 20th day, whether the month has 29 or 30
  days; Bukhari 2018 / Muslim 1167: «فَإِذَا كَانَ حِينَ يُمْسِي مِنْ عِشْرِينَ لَيْلَةً تَمْضِي، وَيَسْتَقْبِلُ إِحْدَى وَعِشْرِينَ».
- The odd nights are **not** shown as certain: Ibn Taymiyya, Majmu' al-Fatawa 25/284-285 (quranislam.github.io copy):
  odd nights may be counted from the month's end, «فينبغي أن يتحراها المؤمن في العشر الأواخر جميعه». The app shows
  "Night 27 of Ramadan" as the night's number only, every night alike.
- **Computed**: each night whose next civil day is 21 Ramadan or later in the app's Hijri calendar (29 or 30 days).

### 3.8 The fasting person: Ramadan's days, Fajr to Maghrib

- The fast is from true dawn to sunset: Shams ad-Din Ibn Qudama, ash-Sharh al-Kabir 3/3 (shamela.ws/book/1153/1515):
  «والصوم المشروع هو الإمساك عن المفطرات من طلوع الفجر الثاني إلى غروب الشمس ... وبه قال عطاء وعوام أهل العلم»; Ibn
  'Uthaymin, Majmu' Fatawa 19/11, the same.
- The app knows only Ramadan's fast (it cannot know of a voluntary fast). The evidence (Sahih al-Jami' 3030) names no
  moment; **the moment of iftar is not claimed** (section 5).

## 4. Every text the app shows

Each: the Arabic as shown (the reports' copy from the open dataset / hadithunlocked.com), the English as shown, the
reference, the grading and grader, and the canonical page (not opened: 403).

### 4.1 The last third of the night (also "Tonight → The last third")

**Sahih al-Bukhari 1145 · Sahih Muslim 758a**, Abu Hurayrah. Agreed upon. https://sunnah.com/bukhari:1145,
https://sunnah.com/muslim:758a

> «يَنْزِلُ رَبُّنَا تَبَارَكَ وَتَعَالَى كُلَّ لَيْلَةٍ إِلَى السَّمَاءِ الدُّنْيَا حِينَ يَبْقَى ثُلُثُ اللَّيْلِ الآخِرُ يَقُولُ مَنْ يَدْعُونِي فَأَسْتَجِيبَ لَهُ مَنْ يَسْأَلُنِي فَأُعْطِيَهُ مَنْ يَسْتَغْفِرُنِي فَأَغْفِرَ لَهُ»

Muhsin Khan: Narrated Abu Huraira: Allah's Messenger (ﷺ) said, "Our Lord, the Blessed, the Superior, comes every night
down on the nearest Heaven to us when the last third of the night remains, saying: "Is there anyone to invoke Me, so
that I may respond to invocation? Is there anyone to ask Me, so that I may grant him his request? Is there anyone
seeking My forgiveness, so that I may forgive him?""

**Jami' at-Tirmidhi 3499**, Abu Umamah (his question, the Prophet's ﷺ answer). Hasan: at-Tirmidhi («هَذَا حَدِيثٌ
حَسَنٌ»), al-Albani; also Ahmad Shakir and Bashar 'Awwad: hasan. Zubair Ali Zai: da'if; Ibn al-Qattan: «ما يرويه عبد
الرحمن بن سابط عن أبي أمامة ليس بمتصل». The app says "Hasan: at-Tirmidhi, al-Albani". https://sunnah.com/tirmidhi:3499

> «قِيلَ يَا رَسُولَ اللَّهِ أَىُّ الدُّعَاءِ أَسْمَعُ قَالَ "جَوْفُ اللَّيْلِ الآخِرُ وَدُبُرَ الصَّلَوَاتِ الْمَكْتُوبَاتِ"»

Darussalam: Abu Umamah narrated: "It was said: 'O Messenger of Allah, which supplication is most likely to be listened
to?' He said: '(During) the last part of the night, and at the end of the obligatory prayers.'"

### 4.2 Midnight (Tonight → Midnight: "End of Isha's preferred time")

**Sahih Muslim 612e** ('Abdullah ibn 'Amr), the Prophet's ﷺ words, a part quoted. In Sahih Muslim.
https://sunnah.com/muslim:612e

> «… وَوَقْتُ صَلاَةِ الْعِشَاءِ إِلَى نِصْفِ اللَّيْلِ»

Abdul Hamid Siddiqui (the matching part): … and the time for the night prayer is up to the midnight

(Siddiqui renders Isha as "the night prayer", as he does throughout this chapter. Muslim 612a has «فَإِذَا صَلَّيْتُمُ
الْعِشَاءَ فَإِنَّهُ وَقْتٌ إِلَى نِصْفِ اللَّيْلِ», "When you pray 'Isha, its time is until half of the night has passed", in a
translation the dataset files under Siddiqui but which is not in his style; it was not used, so that no translator is
misnamed. The lead chose 612e.)

### 4.3 The prayer of Dawud

**Sahih al-Bukhari 1131 · Sahih Muslim 1159k**, 'Abdullah ibn 'Amr. Agreed upon. https://sunnah.com/bukhari:1131,
https://sunnah.com/muslim:1159k (The owner pasted «أَحَبُّ الصَّلَاةِ إِلَى اللهِ صَلَاةُ دَاوُدَ، كَانَ يَنَامُ نِصْفَ اللَّيْلِ،
وَيَقُومُ ثُلُثَهُ، وَيَنَامُ سُدُسَهُ»: these words are in both; al-Bukhari's wording, which begins with the prayer as his
does, is shown.)

> «أَحَبُّ الصَّلاَةِ إِلَى اللَّهِ صَلاَةُ دَاوُدَ عَلَيْهِ السَّلاَمُ وَأَحَبُّ الصِّيَامِ إِلَى اللَّهِ صِيَامُ دَاوُدَ وَكَانَ يَنَامُ نِصْفَ اللَّيْلِ وَيَقُومُ ثُلُثَهُ وَيَنَامُ سُدُسَهُ وَيَصُومُ يَوْمًا وَيُفْطِرُ يَوْمًا»

Muhsin Khan: Narrated `Abdullah bin `Amr bin Al-`As: Allah's Messenger (ﷺ) told me, "The most beloved prayer to Allah
is that of David and the most beloved fasts to Allah are those of David. He used to sleep for half of the night and
then pray for one third of the night and again sleep for its sixth part and used to fast on alternate days."

Muslim 1159k's wording (not shown, for reference): «إِنَّ أَحَبَّ الصِّيَامِ إِلَى اللَّهِ صِيَامُ دَاوُدَ وَأَحَبَّ الصَّلاَةِ
إِلَى اللَّهِ صَلاَةُ دَاوُدَ عَلَيْهِ السَّلاَمُ كَانَ يَنَامُ نِصْفَ اللَّيْلِ وَيَقُومُ ثُلُثَهُ وَيَنَامُ سُدُسَهُ وَكَانَ يَصُومُ يَوْمًا
وَيُفْطِرُ يَوْمًا».

**Sahih Muslim 1159l** (Ibn Jurayj's route), labelled «وفي رواية لمسلم», a part quoted. In Sahih Muslim.
https://sunnah.com/muslim:1159l

> «… كَانَ يَرْقُدُ شَطْرَ اللَّيْلِ ثُمَّ يَقُومُ ثُمَّ يَرْقُدُ آخِرَهُ يَقُومُ ثُلُثَ اللَّيْلِ بَعْدَ شَطْرِهِ»

Abdul Hamid Siddiqui (the matching part): … for he slept for half of the night and then stood for prayer and then again
slept. He prayed for one-third of the night after midnight.

The three spans' labels are the hadith's own words: «ينام نصف الليل»، «يقوم ثلثه»، «ينام سدسه» (English: "Sleep half
the night", "Stand a third", "Sleep a sixth").

### 4.4 The hour on Friday

**Sahih al-Bukhari 935 · Sahih Muslim 852a**, Abu Hurayrah. Agreed upon. https://sunnah.com/bukhari:935

> «… فِيهِ سَاعَةٌ لاَ يُوَافِقُهَا عَبْدٌ مُسْلِمٌ، وَهْوَ قَائِمٌ يُصَلِّي، يَسْأَلُ اللَّهَ تَعَالَى شَيْئًا إِلاَّ أَعْطَاهُ إِيَّاهُ". وَأَشَارَ بِيَدِهِ يُقَلِّلُهَا»

Muhsin Khan: Narrated Abu Huraira: Allah's Messenger (ﷺ) talked about Friday and said, "There is an hour (opportune
time) on Friday and if a Muslim gets it while praying and asks something from Allah, then Allah will definitely meet his
demand." And he (the Prophet) pointed out the shortness of that time with his hands.

**Sunan an-Nasa'i 1389 · Sunan Abi Dawud 1048**, Jabir ibn 'Abdullah (an-Nasa'i's wording). Sahih: al-Albani (both;
also Abu Ghuddah: sahih; Zubair Ali Zai: isnad sahih; Ibn Hajar on Abu Dawud's: «إسناده حسن»; an-Nawawi: sahih,
al-Majmu' 4/471). https://sunnah.com/nasai:1389, https://sunnah.com/abudawud:1048

> «يَوْمُ الْجُمُعَةِ اثْنَتَا عَشْرَةَ سَاعَةً لاَ يُوجَدُ فِيهَا عَبْدٌ مُسْلِمٌ يَسْأَلُ اللَّهَ شَيْئًا إِلاَّ آتَاهُ إِيَّاهُ فَالْتَمِسُوهَا آخِرَ سَاعَةٍ بَعْدَ الْعَصْرِ»

Darussalam: It was narrated from Jabir bin 'Abdullah that: The Messenger of Allah (ﷺ) said: "Friday is twelve hours in
which there is no Muslim slave who asks Allah (SWT) for something but He will give it to him, so seek it in the last
hour after 'Asr."

**Another view: Sahih Muslim 853**, Abu Musa al-Ash'ari (through his son Abu Burdah). In Sahih Muslim; its criticism in
3.5. https://sunnah.com/muslim:853

> «هِيَ مَا بَيْنَ أَنْ يَجْلِسَ الإِمَامُ إِلَى أَنْ تُقْضَى الصَّلاَةُ»

Abdul Hamid Siddiqui (the matching part): It is between the time when the Imam sits down and the end of the prayer.

### 4.5 The Day of Arafah

**Jami' at-Tirmidhi 3585**, 'Amr ibn Shu'ayb from his father from his grandfather. Hasan: al-Albani (al-Mishkat 2598,
at-Ta'liq ar-Raghib 2/242, as-Sahihah 1503; hasan li-ghayrihi by its supports). Ahmad Shakir: hasan. At-Tirmidhi:
«حَسَنٌ غَرِيبٌ مِنْ هَذَا الْوَجْهِ», and of Hammad ibn Abi Humayd «لَيْسَ هُوَ بِالْقَوِيِّ»; Ibn Hajar: Hammad is da'if;
Zubair Ali Zai: da'if. The app says "Hasan: al-Albani". Supporting: Muwatta Malik 20/21 (mursal), «أَفْضَلُ الدُّعَاءِ
دُعَاءُ يَوْمِ عَرَفَةَ», Salim al-Hilali: sahih li-ghayrihi (not shown). https://sunnah.com/tirmidhi:3585

> «خَيْرُ الدُّعَاءِ دُعَاءُ يَوْمِ عَرَفَةَ وَخَيْرُ مَا قُلْتُ أَنَا وَالنَّبِيُّونَ مِنْ قَبْلِي لاَ إِلَهَ إِلاَّ اللَّهُ وَحْدَهُ لاَ شَرِيكَ لَهُ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ»

Darussalam: Amr bin Shu`aib narrated from his father, from his grandfather, that the Prophet (ﷺ) said: "The best of
supplication is the supplication of the Day of `Arafah. And the best of what I and the Prophets before me have said is:
None has the right to be worshipped but Allah, Alone, without partner, to Him belongs all that exists, and to Him
belongs the Praise, and He is powerful over all things."

### 4.6 The last ten nights

**Sahih al-Bukhari 2017**, 'A'ishah. In Sahih al-Bukhari. https://sunnah.com/bukhari:2017

> «تَحَرَّوْا لَيْلَةَ الْقَدْرِ فِي الْوِتْرِ مِنَ الْعَشْرِ الأَوَاخِرِ مِنْ رَمَضَانَ»

Muhsin Khan: Narrated `Aisha: Allah's Messenger (ﷺ) said, "Search for the Night of Qadr in the odd nights of the last
ten days of Ramadan."

**Jami' at-Tirmidhi 3513**, 'A'ishah (her question, the Prophet's ﷺ answer). Sahih: al-Albani; at-Tirmidhi: hasan
sahih; Ahmad Shakir: sahih; Bashar 'Awwad: hasan sahih; Zubair Ali Zai: da'if ('Abdullah ibn Buraydah did not hear from
'A'ishah). Also Ibn Majah 3850. https://sunnah.com/tirmidhi:3513

> «قُلْتُ يَا رَسُولَ اللَّهِ أَرَأَيْتَ إِنْ عَلِمْتُ أَىُّ لَيْلَةٍ لَيْلَةُ الْقَدْرِ مَا أَقُولُ فِيهَا قَالَ "قُولِي اللَّهُمَّ إِنَّكَ عَفُوٌّ تُحِبُّ الْعَفْوَ فَاعْفُ عَنِّي"»

Darussalam: Aishah narrated: "I said: 'O Messenger of Allah, what is your view if I know when the Night of Al-Qadr is,
then what should I say in it?" He said: 'Say: "O Allah, indeed You are Pardoning, You love pardon, so pardon me.'"

**«كريم» is left out**, in the Arabic and in the English ("[Generous,]"): al-Albani, as-Silsilah as-Sahihah 13/140, as
quoted in islamqa 260806: «وقع في سنن الترمذي بعد قوله: (عفو) زيادة: (كريم)! ولا أصل لها في شيء من المصادر المتقدمة،
ولا في غيرها ممن نقل عنها، فالظاهر أنها مدرجة من بعض الناسخين أو الطابعين؛ فإنها لم ترِد في الطبعة الهندية من "سنن
الترمذي"». islamqa adds that the critical editions of Bashar 'Awwad (5/490) and al-Arna'ut (6/119) do not have it. The
dataset and hadithunlocked print it; the grading line says "without «كريم», as al-Albani established". Strictly, this
hadith is the du'a for the night, not a statement that du'a is answered in it; the night's worth is the Qur'an's
(al-Qadr) and Bukhari 1901.

### 4.7 The fasting person's du'a

**Sahih al-Jami' 3030** (al-Albani), Abu Hurayrah. Sahih: al-Albani (takhrij «[عق هب] عن أبي هريرة. الصحيحة ١٧٩٧»;
also at-Tabarani, ad-Du'a 1313; al-Bayhaqi, ad-Da'awat al-Kabir 648). Read on surahquran.com/Hadith-44588.html and
en.tohed.com (sahih-al-jami-al-saghir/3030).

> «ثلاثُ دَعَواتٍ مُستجاباتٍ : دعوةُ الصائِمِ ، ودعوةُ المظلُومِ ، ودعوةُ المسافِرِ»

**No English**: no published English translation of Sahih al-Jami' was found; the Arabic is shown alone, in both
languages. (Not to be confused with 3031, «... دعوة الوالد على ولده ...», hasan.)

### 4.8 At the Adhan, and until the iqamah

**Sunan Abi Dawud 521 · Jami' at-Tirmidhi 212**, Anas ibn Malik (Abu Dawud's wording). Sahih: al-Albani (both); Abu
Dawud 521: Muhyi al-Din 'Abd al-Hamid, Zubair Ali Zai, Shu'ayb al-Arna'ut: sahih; Tirmidhi 212: at-Tirmidhi «حَسَنٌ»,
Ahmad Shakir: sahih. https://sunnah.com/abudawud:521, https://sunnah.com/tirmidhi:212

> «لاَ يُرَدُّ الدُّعَاءُ بَيْنَ الأَذَانِ وَالإِقَامَةِ»

Ahmad Hasan: Narrated Anas ibn Malik: The supplication made between the adhan and the iqamah is not rejected.

**Sunan Abi Dawud 2540**, Sahl ibn Sa'd, **without its addition on rain**. "Sahih, without «ووقت المطر»: al-Albani"
(Sahih Abi Dawud, via dorar.net's entry on surahquran.com/Hadith-121730.html and en.tohed.com; Muhyi al-Din: sahih;
Zubair Ali Zai: hasan, the rain route weak). https://sunnah.com/abudawud:2540

> «ثِنْتَانِ لاَ تُرَدَّانِ، أَوْ قَلَّمَا تُرَدَّانِ : الدُّعَاءُ عِنْدَ النِّدَاءِ، وَعِنْدَ الْبَأْسِ حِينَ يُلْحِمُ بَعْضُهُمْ بَعْضًا»

Ahmad Hasan: Narrated Sahl ibn Sa'd: The Prophet (ﷺ) said: Two (prayers) are not rejected, or seldom rejected: Prayer
at the time of the call to prayer, and (the prayer) at the time of fighting, when the people grapple with each other.

**Sunan Abi Dawud 524**, 'Abdullah ibn 'Amr, the Prophet's ﷺ words quoted. Hasan sahih: al-Albani (Muhyi al-Din:
hasan sahih; al-Arna'ut: hasan li-ghayrihi; Zubair Ali Zai: isnad hasan). https://sunnah.com/abudawud:524

> «… قُلْ كَمَا يَقُولُونَ فَإِذَا انْتَهَيْتَ فَسَلْ تُعْطَهْ»

Ahmad Hasan (the matching part): … The Messenger of Allah (ﷺ) said: Say (the same words) as they say, and when you
come to the end, make a petition and that will be granted to you.

### 4.9 At the end of the obligatory prayers

**Jami' at-Tirmidhi 3499**, as in 4.1. «دُبُر» is labelled neutrally, "at the end of the obligatory prayers" («دُبُر
الصلوات المكتوبة»), which fits both views (before the salam, after it); Bukhari 835 supports du'a after the
tashahhud: «ثُمَّ يَتَخَيَّرُ مِنَ الدُّعَاءِ أَعْجَبَهُ إِلَيْهِ فَيَدْعُو».

### 4.10 In prostration

**Sahih Muslim 482**, Abu Hurayrah. In Sahih Muslim. https://sunnah.com/muslim:482

> «أَقْرَبُ مَا يَكُونُ الْعَبْدُ مِنْ رَبِّهِ وَهُوَ سَاجِدٌ فَأَكْثِرُوا الدُّعَاءَ»

Abdul Hamid Siddiqui: Abu Huraira reported: The Messenger of Allah (ﷺ) said: The nearest a servant comes to his Lord is
when he is prostrating himself, so make supplication (in this state).

## 5. Left out, and why

| Left out | Why |
|---|---|
| "Five nights in which du'a is not rejected" (first of Rajab, mid-Sha'ban, Friday night, the two Eid nights) | Mawdu' (fabricated): al-Albani, Da'if al-Jami' 2852 |
| Mid-Sha'ban as a night of du'a (Ibn Majah 1388) | Very da'if: al-Albani, Fu'ad 'Abd al-Baqi; Tirmidhi 739 da'if. Ibn Majah 1390 (hasan by al-Albani) is about forgiveness, not du'a |
| "Ask for 'afiyah" as the du'a between the Adhan and the iqamah (Tirmidhi 3594) | Munkar: al-Albani, Ahmad Shakir |
| The Friday hour "from the iqamah to the end of the prayer" (Tirmidhi 490) | Very da'if: al-Albani, Ahmad Shakir |
| "When the caller calls, the gates of heaven open and du'a is answered" | Weak or very weak by al-Albani (Da'if at-Targhib; a search summary of dorar.net, not opened); Abu Dawud 2540 and 521 are used instead |
| «كريم» in the Laylat al-Qadr du'a | A copyist's addition: al-Albani (4.6) |
| The moment of iftar as a special moment (Ibn Majah 1753; Tirmidhi 3598, "until he breaks his fast") | Disputed: al-Albani da'if (both), Shakir da'if (3598); al-Arna'ut, Zubair Ali Zai, Bashar hasan; al-Busiri: isnad sahih. Sahih al-Jami' 3030 (sahih) is used, which names no moment |
| "Between the two khutbahs" as a separate time | No separate text found; it lies inside the second Friday view |
| Wednesday between Dhuhr and Asr (al-Adab al-Mufrad 704; Ahmad 14563) | Disputed: al-Albani hasan; al-Arna'ut «إسناده ضعيف»; islamqa 170713 rules it weak; and it is a Companion's practice from one event |
| When rain falls (Abu Dawud 2540's tail) | al-Albani excluded it («صحيح دون "ووقت المطر"»); Zubair Ali Zai: the rain route weak. (en.tohed's takhrij note says it is hasan by other routes, citing as-Sahihah 1479: not opened) |
| The rooster's crowing (Bukhari 3303), the traveller, the wronged, the parent (Abu Dawud 1536), "every freed person has an answered du'a" (Ahmad 7450) | Authentic, but not times that can be put on a clock (or, for Ahmad 7450, it names no time) |
| Waking in the night and saying the dhikr (Bukhari 1154) | Sahih, but it depends on the person waking, not on a clock. A candidate for a later note under "Tonight" |
| The whole night (Muslim 757: "an hour in the night ... every night") | Sahih; it frames the night. Not shown separately: the page's "Tonight" is the night, and its last third is the time named |
| The "last hour" of Friday drawn as the twelfth of the day | No major scholar's statement on where the twelve hours start (Fajr or sunrise) was found; the whole Asr-to-Maghrib window is shown |

## 6. Open points for the owner

1. sunnah.com could not be opened from the cloud session: compare each link above in a browser (texts, numbers,
   gradings, translators), especially the translators of Abu Dawud (Ahmad Hasan) and of at-Tirmidhi and an-Nasa'i
   (Darussalam), which the dataset leaves unnamed.
2. Muslim 612e's English is Siddiqui's "the night prayer" for Isha (closest published translation found that is
   surely his). If a translation of 612e that says "'Isha" is found with its translator, it can replace it.
3. The Day of Arafah follows the app's Hijri calendar and the user's adjustment (local sighting); the pilgrims' date in
   Makkah can differ by a day.
4. High latitudes: where the app's Fajr comes from a high-latitude rule, the night's marks follow it; the page does not
   say so yet.

## 7. Every address opened by the two checks and for the translations

Hadith texts and gradings:
- Open dataset (cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/): ara-bukhari/1145, 935, 2017; ara-abudawud/521,
  524, 1048, 1049, 2540; ara-tirmidhi/212, 491, 3499, 3513, 3585, 3598; ara-nasai/1389; ara-ibnmajah/1139, 1753;
  ara-muslim.json; eng-muslim.json. English (28 November 2026): eng-bukhari/1145, 935, 2017, 1131; eng-tirmidhi/3499, 212,
  3585, 3513; eng-abudawud/521, 524, 1048 (and raw.githubusercontent.com/fawazahmed0/hadith-api/1/editions/eng-abudawud/2540.json);
  eng-nasai/1389; eng-muslim.min.json; editions.json (the translators' names).
- hadithunlocked.com: bukhari:1145, 935, 2017, 1131, 1916, 1954; muslim:758a, 852a, 853, 482, 612a–e, 1159a, b, c, g,
  h, i, j, k, l, m; tirmidhi:3499, 212, 491, 489, 490, 3585, 3513, 3598; abudawud:521, 524, 2540, 1048, 1049; nasai:1389;
  ibnmajah:1139, 1753.
- en.tohed.com/hadith/: abu-dawud/521, 524, 1048, 1049, 2540; ibn-majah/1139, 1753; tirmidhi/212, 491, 3499, 3513, 3585,
  3598; nasai/1389 (another hadith under that number); sahih-al-jami-al-saghir/3030, 3031; majmua-daeef/49.
- surahquran.com/Hadith-44588.html, Hadith-44590.html, Hadith-121730.html.
- raw.githubusercontent.com/OpenITI/0400AH/master/data/0385Daraqutni/0385Daraqutni.IlzamatWaTatabbuc/0385Daraqutni.IlzamatWaTatabbuc.Shamela0021474-ara1.completed
- api.alquran.cloud (Al 'Imran 3:17, adh-Dhariyat 51:18).

Scholars' statements:
- binbaz.org.sa/fatwas/17595, /15594, /15929
- islamweb.net/en/fatwa/376972; islamweb.net/ar/fatwa/496261, /13595
- amjaonline.org/fatwa/en/22706
- islamqa.info/ar/answers/132950, /67911, /112165, /260806, /234012, /70282, /140011, /82609, /170713
- islamonline.net (ما هي ساعة الإجابة يوم الجمعة)
- shamela.ws/book/7679/244, /17865/213, 233, 234, 271, 272, /1153/1515, /12293/7285, /38056/275
- hadeethenc.com/ar/browse/hadith/65755 and 5909
- quranislam.github.io/fatwa/ibn-taymiyyah/fatwa364.html

Not opened: sunnah.com and dorar.net (403); al-Mughni, ash-Sharh al-Mumti', al-Ikhtiyarat, at-Tamhid, Jami' al-'Ulum
wal-Hikam, Zad al-Ma'ad and Fath al-Bari in their own editions (quoted through the pages above); as-Silsilah as-Sahihah
itself (1479, 1503, 1797, 3337).

## 8. The du'a after the Adhan, on the Adhan's ringing screen (0.37)

The owner, 11 December 2026: "Maybe put the dua for the end of the adhan. Just put the hadith, put the 2 hadith,
authentic hadiths of course." `DuaItem.AFTER_ADHAN` (core/prayer `DuaEvidence.kt`), shown by `RingDuaCard`
(app `adhan/RingDua.kt`). The card unfolds over the sky once the Adhan has ended (until 16 December 2026: in its last 8 seconds; the owner:
"When the adhan is finished is when you show this dua"; docs/ALERTS.md, "The Adhan's words and Say"). It stays with Done, and keeps the screen on a minute more for reading (each touch: again).
It is shown for a prayer's Adhan from the library only: not Shuruq, not an alarm, not a sound of the user's.

**Sahih al-Bukhari 614**, Jabir ibn 'Abdullah. https://sunnah.com/bukhari:614 (read 11 December 2026). The du'a itself
is these words of the hadith, from «اللَّهُمَّ» to «وَعَدْتَهُ»:

> «مَنْ قَالَ حِينَ يَسْمَعُ النِّدَاءَ اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلاَةِ الْقَائِمَةِ آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ، حَلَّتْ لَهُ شَفَاعَتِي يَوْمَ الْقِيَامَةِ»

Muhsin Khan: Narrated Jabir bin `Abdullah: Allah's Messenger (ﷺ) said, "Whoever after listening to the Adhan says,
'Allahumma Rabba hadhihi-dda`watit-tammah, was-salatil qa'imah, ati Muhammadan al-wasilata wal-fadilah, wa b`ath-hu
maqaman mahmudan-il-ladhi wa`adtahu' [O Allah! Lord of this perfect call (perfect by not ascribing partners to You) and
of the regular prayer which is going to be established, give Muhammad the right of intercession and illustriousness, and
resurrect him to the best and the highest place in Paradise that You promised him (of)], then my intercession for him
will be allowed on the Day of Resurrection".

**Sahih Muslim 384**, 'Abdullah ibn 'Amr ibn al-'As. https://sunnah.com/muslim:384 (read 11 December 2026).

> «إِذَا سَمِعْتُمُ الْمُؤَذِّنَ فَقُولُوا مِثْلَ مَا يَقُولُ ثُمَّ صَلُّوا عَلَىَّ فَإِنَّهُ مَنْ صَلَّى عَلَىَّ صَلاَةً صَلَّى اللَّهُ عَلَيْهِ بِهَا عَشْرًا ثُمَّ سَلُوا اللَّهَ لِيَ الْوَسِيلَةَ فَإِنَّهَا مَنْزِلَةٌ فِي الْجَنَّةِ لاَ تَنْبَغِي إِلاَّ لِعَبْدٍ مِنْ عِبَادِ اللَّهِ وَأَرْجُو أَنْ أَكُونَ أَنَا هُوَ فَمَنْ سَأَلَ لِيَ الْوَسِيلَةَ حَلَّتْ لَهُ الشَّفَاعَةُ»

Abdul Hamid Siddiqui: 'Abdullah b. Amr b. al-As reported Allah's Messenger (ﷺ) as saying: When you hear the Mu'adhdhin,
repeat what he says, then invoke a blessing on me, for everyone who invokes a blessing on me will receive ten blessings
from Allah; then beg from Allah al-Wasila for me, which is a rank in Paradise fitting for only one of Allah's servants,
and I hope that I may be that one. If anyone who asks that I be given the Wasila, he will be assured of my intercession.

How the texts were taken, and the only changes made:
- Both were copied by a script from the two pages' own text, never typed.
- Muslim 384: «إِذَا», which the page prints in the chain's span, is put back at the start of the Prophet's ﷺ words.
  A double space is made one.
- Bukhari 614's English: the page breaks "dda`" and "watit" across two lines; they are joined. Its other line breaks
  are made spaces, and a space is put after "Abdullah:".
- On screen, Typeset only sets the typography (curly quotes, ` as ʿ), as for every hadith in the app.
- `DuaEvidenceTest.theDuaAfterTheAdhanIsBukhari614sOwnWords` checks that the du'a is Bukhari 614's own words, and the
  references, grades and translators.

Translations (as the card shows them since 0.37; checked language by language on 15 December 2026). No translation
of Minhad's own is shown anywhere on the card (rule 7 of this page, the owner, 28 November: "I don't want you to
translate it yourself"). Muslim 384 is not on the card.

| Language | What the card shows of Bukhari 614 | Where it was read |
|---|---|---|
| English | Muhsin Khan's translation in four parts (before the du'a, its Latin spelling, its bracketed meaning, the rest) | https://sunnah.com/bukhari:614 |
| Arabic | The hadith's Arabic matn, the du'a in gold | https://sunnah.com/bukhari:614 |
| Bengali, German, Spanish, Indonesian, Russian, Turkish | The Arabic, the du'a's Latin spelling, then HadeethEnc's translation of the whole hadith (the Prophet's ﷺ words before the du'a, its meaning, the promise of intercession), letter for letter (`PublishedHadith.bukhari614`) | https://hadeethenc.com/<bn, de, es, id, ru, tr>/browse/hadith/10635 |
| Urdu | The Arabic, then HadeethEnc's Urdu of the whole hadith (it has the du'a itself in Arabic), then «بخاری 614» (digits as chosen in Minhad; since 25 December 2026 without the book's title, section 9). No Latin spelling and no Latin letter on the card (15 December 2026: the app's rule for Arabic and Urdu screens) | https://hadeethenc.com/ur/browse/hadith/10635 |
| French | The Arabic, the du'a's Latin spelling and the reference; no meaning | HadeethEnc has no French for 10635 (API 404; its mirror hadeeth.islamcontent.com/…/hadeeth/2070 does not list it), nor sunnah.com. The one recognised printed French translation, O. Houdas and W. Marçais, *El-Bokhâri, Les Traditions islamiques* I (Paris, Leroux, 1903), p. 212 (https://archive.org/details/lestraditionsisl01muamuoft/page/212/mode/1up), was copied and then left out on 15 December 2026: it names the Prophet ﷺ «Mahomet», a name widely felt as dated or offensive by French-speaking Muslims. A modern French Bukhari found online (sounah.com) names no translator or edition, so it was not used |
| Malay | The Arabic, the du'a's Latin spelling and the reference; no meaning | None found: HadeethEnc has no Malay for 10635 (API 404; not listed on its mirror), sunnah.com has no Malay, and no printed Malay Sahih al-Bukhari could be read openly |

`RingDuaTranslationsTest` holds each language to its group and each text to its address; `RingDuaCardLanguagesTest`
shows the card in all eleven and checks that every card, the longest translation's (Bengali) too, stays on the buttons
and under half the screen: what does not fit is made smaller (to 84%) and then scrolls inside the card. The card finds
the Indonesian whichever code Android answers ("in", or "id" on Java 17 and newer Android; until 15 December 2026 it
found it only under "in"). The card's own labels are in all eleven languages.

**The Adhan's words** (the ringing screen's phrases, `AdhanWords.meanings`, Sahih Muslim 385, HadeethEnc 65086; not
the du'a card). A phrase's meaning is shown only where it is published; elsewhere its Latin spelling. Since 15
December 2026, where a language's translation of the hadith spells the phrases out, a meaning may come from
HadeethEnc's own explanation on the same page (`PublishedExplanation.muslim385`, generated from its API), but only
where the explanation gives it as the translation of that very phrase, copied exactly (the quotation marks or brackets
around it and a closing full stop or "!" left out). Where the explanation explains a phrase in other, longer words
("Allah, glorified, is greater than everything, great and majestic"; "I affirm with my tongue and heart ..."; the
reply as "no way to be free of what keeps one from obedience ..."), or glosses the first testimony without its "I bear
witness", nothing is taken; nothing is moved from one phrase to another. T: Allahu akbar; S1, S2: the testimonies;
H1, H2: the two calls; L: lā ilāha illā-llāh; HAWL: the reply at both calls; F: Fajr's «الصلاة خير من النوم».

| Language | Phrases with a meaning | From | No published meaning |
|---|---|---|---|
| English | all eight | Muslim 385's translation (https://hadeethenc.com/en/browse/hadith/65086); HAWL the owner's wording; F Sunan Abi Dawud 500 (sunnah.com) | none |
| German | T S1 S2 H1 H2 L HAWL | the translation (…/de/browse/hadith/65086) | F |
| Russian | T S2 H1 H2 L (explanation), HAWL (translation) | …/ru/browse/hadith/65086 | S1, F |
| Indonesian | T S1 S2 H1 H2 (explanation) | …/id/browse/hadith/65086 | L, HAWL, F |
| Turkish | T H1 H2 HAWL (explanation) | …/tr/browse/hadith/65086 | S1, S2, L, F |
| Spanish | H1 H2 (explanation) | …/es/browse/hadith/65086 | T, S1, S2, L, HAWL, F |
| Bengali | H1 H2 (explanation) | …/bn/browse/hadith/65086 | T, S1, S2, L, HAWL, F |
| Urdu | H1 H2 (explanation; joined with «، ») | …/ur/browse/hadith/65086 | T, S1, S2, L, HAWL, F |
| French, Malay | none | HadeethEnc has no Muslim 385 in either (API 404) | all |
| Arabic | the Arabic itself | | |

`AdhanWordsTest` holds every meaning to its published text (the explanation's letter for letter), and each language to
exactly the phrases above.

On an Urdu screen the Adhan's words are as on an Arabic one (15 December 2026: Urdu readers read the Arabic script):
never a Latin spelling. The phrase in Arabic, its Urdu meaning under it where one is published (the two calls),
nothing where none is; the reply pane «کہیے» (`ring_say`, values-ur) with the reply in Arabic. `RingAdhanWordsUrduTest`
checks that no Latin letter is anywhere in the words.

## 9. How a reference is written on the screens, in the eleven languages (25 December 2026)

The owner, 25 December 2026: "don't mention the book name, but keep the stuff like al-Bukhari and Muslim, stuff like that,
and of course the number." No screen shows or speaks a book's title (Sahih, Sunan, Jami’): the compiler's name and the
number stand there, on the sheets of the times of du'a and of the Islamic days and at the foot of the ringing screen's
card. The titles stay in the data (`DuaEvidence.kt`, `Book`) and in this document, so that every text can still be traced
to its book; the numbers are sunnah.com's, as before.

- English: "Al-Bukhari 1145 · Muslim 758a · Agreed upon · tr. Muhsin Khan". Arabic: «البخاري ١١٤٥ · مسلم ٧٥٨ · متفق عليه».
- The article has a capital only where it begins the line ("An-Nasa’i 1389 · Abu Dawud 1048", "Abu Dawud 521 · at-Tirmidhi
  212"), but where the language's publishers always print one (French; al-Albani in Indonesian).
- The man's name as he stands alone, not as his book's title bends it: Abu Dawud and «أبو داود» (not Abi, «أبي»), Ebû Dâvûd
  (not Ebî), Муслим (not Муслима).
- The fasting person's du'a (4.7): the number 3030 is that of al-Albani's own collection, so his name stands before it, and
  is not said again with the grade: "Al-Albani 3030 · Sahih".

**The rule for the nine other languages.** Not one letter of Minhad's own: a name or a grade is the one an Islamic publisher
or a reference work prints in that language, compared with its page letter by letter by a script. What no page confirmed is
in English. They stand in one place, `DuaEvidence.kt` (`Scholar`, `GradeWord`); `HadithNamesTest` holds every one of them
to these tables.

| Name | Bengali | German | Spanish | French | Indonesian | Malay | Russian | Turkish | Urdu |
|---|---|---|---|---|---|---|---|---|---|
| al-Bukhari | বুখারী | al-Bukhari | al-Bujari | Al Bukhârî | al-Bukhari | al-Bukhari | аль-Бухари | Buhârî | بخاری |
| Muslim | মুসলিম | Muslim | Muslim | Muslim | Muslim | Muslim | Муслим | Müslim | مسلم |
| Abu Dawud | আবু দাউদ | Abu Dawud | Abu Dawud | Abû Dâwud | Abu Dawud | Abu Daud | Абу Дауд | Ebû Dâvûd | ابو داود |
| at-Tirmidhi | তিরমিযী | at-Tirmidhi | at-Tirmidhi | At-Tirmidhî | Tirmidzi | al-Tirmizi | ат-Тирмизи | Tirmizî | ترمذی |
| an-Nasa’i | নাসাঈ | an-Nasai | an-Nasa’i | An-Nassâ'î | Nasa’i | al-Nasa’i | ан-Насаи | Nesâî | نسائی |
| al-Albani | আলবানী | al-Albani | al-Albani | Al Albânî | Al-Albani | al-Albani | аль-Альбани | Elbânî | البانی |

| Grade | Bengali | German | Spanish | French | Indonesian | Malay | Russian | Turkish | Urdu |
|---|---|---|---|---|---|---|---|---|---|
| Agreed upon | (English) | (English) | (English) | (English) | Muttafaq 'alaih | Muttafaqun ‘Alaih | (English) | Muttefekun aleyh | متفق علیہ |
| Sahih | সহীহ | authentisch (sahih) | auténtico | authentique | shahih | sahih | достоверный | sahih | صحیح |
| Hasan | হাসান | gut (hasan) | bueno (hasan) | bon | hasan | hasan | хороший | hasen | حسن |
| Hasan sahih | হাসান সহীহ | hasan sahih | hasan sahih | (English) | (English) | hasan sahih | (English) | (English) | حسن صحیح |

A grade begins with a capital on the screen where the language has capitals.

**Where a page prints the same letters with another capital or mark:** Spanish an-Nasa’i ("An-Nasa'i", a straight mark);
German hasan ("gut (Hasan)"); Spanish hasan ("Bueno (hasan)", at the start of a line) and hasan sahih ("Hasan Sahih",
"Hasan-Sahih"). Malay al-Albani: no Malay page was read that prints it so (a journal has "Al-Albānī"); it is the English
spelling, unchanged. Some publishers of one language differ from each other: the table has one that a page prints.

**Not confirmed, so in English:** "Agreed upon" in Bengali, German, Spanish, French and Russian, whose publishers write a
sentence and not a term; "Hasan sahih" in French, Indonesian, Russian and Turkish.

### How the rest of the line is put together

- Each part between two dots is wholly in one language. Where the grade's word has no confirmed name, the whole grade is in
  English: "Ebû Dâvûd 524 · Hasan sahih: al-Albani".
- The two grades that say what they leave out (Abu Dawud 2540, Tirmidhi 3513) have no published wording in any of the
  nine: English, and in Urdu the Arabic wording above, unchanged to the letter.
- Urdu has no Latin letters on this line but one translator's name (below). Muslim's numbers stand without the letter
  after them (758, not 758a), as in Arabic: it is a Latin letter, and it only tells one route of the hadith from the
  next. The digits are those chosen in Minhad, as on the ringing screen's card.
- The translators in Urdu: محسن خان (https://ur.wikipedia.org/wiki/محمد_محسن_خان, the article on him; one source),
  عبد الحمید صدیقی (the Urdu Wikipedia article on Sahih Muslim; https://www.tarjumanulquran.org/authors), دار السلام
  (https://kitabosunnat.com/nashreen/darussalam-lahore). **Open: Ahmad Hasan** (Sunan Abi Dawud). No Urdu page was found
  that ties an Urdu spelling to him. A translator's credit is never dropped, so his name stays in Latin letters there.
- The English paragraph above the line is the published English translation in every language, and is labelled so.

`HadithGradeNamesTest` holds the grades to this; `HadithNamesLinesTest` reads the whole lines on both sheets in all eleven
languages, on a 320 dp phone with the text at 1.3: no book's title on them or spoken by them, nothing cut, torn inside a
word or past the edge, and in Urdu each number to the left of its name. `RingDuaCompilerNameTest` does the same for the
ringing screen's card.

**Pages read for the names and the grades (25 December 2026):**

- **Bengali**: https://hadeethenc.com/bn/browse/hadith/10635 ; https://islamhouse.com/read/bn/%E0%A6%86%E0%A6%AF%E0%A6%BE%E0%A6%A8-%E0%A6%93-%E0%A6%87%E0%A6%95%E0%A6%BE%E0%A6%AE%E0%A6%A4-356834 ; https://hadeethenc.com/bn/browse/hadith/65086 ; https://hadeethenc.com/bn/browse/hadith/10412 ; https://d1.islamhouse.com/data/bn/ih_books/parts/bn_Riadus_Salehin/bn_02_Riadus_Salehin.pdf ; https://hadeethenc.com/bn/browse/hadith/5511 ; https://hadeethenc.com/bn/browse/hadith/65054 ; https://hadeethenc.com/bn/browse/hadith/65107 ; https://at-tahreek.com/article_details/10222 ; https://islamhouse.com/bn/articles/716558/ ; https://islamhouse.com/bn/articles/2830079/
- **German**: https://hadeethenc.com/de/browse/hadith/10412 ; https://islamhouse.com/read/de/das-buch-des-fastens-174688 ; https://hadeethenc.com/de/browse/hadith/65086 ; https://hadeethenc.com/de/browse/hadith/65054 ; https://islamhouse.com/read/de/ausz%C3%BCge-aus-riyad-us-salihin-die-g%C3%A4rten-der-rechtschaffenen-2829496 ; https://d1.islamhouse.com/data/de/ih_fatawa/single/de_Verfasser_der_sechs_Buecher.pdf ; https://islamqa.info/ge/answers/217496 ; https://islamqa.info/ge/answers/13506
- **Spanish**: https://islamqa.info/es/answers/22438 ; https://hadeethenc.com/es/browse/hadith/10412 ; https://hadeethenc.com/es/browse/hadith/65086 ; https://hadeethenc.com/es/browse/hadith/65054 ; https://islamcontent.com/storage/contents/102/es-cuarenta-hadices-para-ninos.pdf ; https://es.wikisource.org/wiki/Los_cuarenta_hadices
- **French**: https://hadeethenc.com/fr/browse/hadith/10412 ; https://hadeethenc.com/fr/browse/hadith/4304 ; https://hadeethenc.com/fr/browse/hadith/65000 ; https://hadeethenc.com/fr/browse/hadith/65085 ; https://d1.islamhouse.com/data/fr/ih_books/single/risala_fr_hisnulmuslim.pdf ; https://hadeethenc.com/fr/browse/hadith/65054 ; https://islamqa.info/fr/answers/22438 ; https://d1.islamhouse.com/data/fr/ih_books/single/fr-fondements-de-la-foi.pdf
- **Indonesian**: https://muhammadiyah.or.id/2020/08/thaharah/ ; https://almanhaj.or.id/7249-waktuwaktu-mustajab-orangorang-yang-dikabulkan-doanya-dan-tempattempat-mustajab.html ; https://nu.or.id/syariah/hadits-hasan-istilah-asal-muasal-dan-sejarahnya-Z1Yv4 ; https://muslim.or.id/57401-berdoa-antara-adzan-dan-iqamah.html ; https://etheses.iainkediri.ac.id/25205/5/933201919_bab4.pdf ; https://hadeethenc.com/id/browse/hadith/10412 ; https://hadeethenc.com/id/browse/hadith/65054
- **Malay**: https://www.muftiselangor.gov.my/wp-content/uploads/2023/08/10-Asas-Penyucian-Hati_compressed.pdf ; https://myhadith.islam.gov.my/jenis-hadith/11 ; https://www.muftiselangor.gov.my/2026/09/21/127-taudhih-al-hukmi-tazkirah-sebelum-solat-jumaat-antara-hukum-dan-keperluan/ ; https://ukm.my/turath/wp-content/uploads/2024/05/turath_2019_vol.4_no.1_15-23.pdf
- **Russian**: https://hadeethenc.com/ru/browse/hadith/10412 ; https://www.muslim.kz/ru/article/shest-sbornikov-khadisov-al-kutub-as-sitta ; https://hadeethenc.com/ru/browse/hadith/65086 ; https://hadeethenc.com/ru/browse/hadith/5511 ; https://hadeethenc.com/ru/browse/hadith/65054 ; https://hadeethenc.com/ru/browse/hadith/65107 ; https://islamqa.info/ru/answers/260806 ; https://d1.islamhouse.com/data/ru/ih_books/single/ru_a7wal_alnabi_fi_alhajj.pdf ; https://d1.islamhouse.com/data/ru/ih_books/single/ru_facilitate_the_science_of_hadeeth.pdf
- **Turkish**: https://www.islamveihsan.com/sahih-hadis-ne-demektir.html ; https://dergipark.org.tr/tr/download/article-file/117788 ; https://hadeethenc.com/tr/browse/hadith/65086 ; https://d1.islamhouse.com/data/tr/ih_books/single/tr_Hisnul_Muslim.pdf ; https://hadeethenc.com/tr/browse/hadith/5511 ; https://hadeethenc.com/tr/browse/hadith/65054 ; https://hadeethenc.com/tr/browse/hadith/65107 ; https://islamhouse.com/tr/articles/71835/ ; https://hadeethenc.com/tr/browse/hadith/10412 ; https://dergipark.org.tr/tr/download/article-file/162861
- **Urdu**: https://islamqa.info/ur/answers/22438 ; https://magazine.mohaddis.com/home/articledetail/1632 ; https://khateeb.mohaddis.com/dua-ki-qabuliat-ke-auqaat/ ; https://islamqa.info/ur/answers/260806 ; https://kitabosunnat.com/nashreen/darussalam-lahore ; https://ur.wikipedia.org/wiki/%D9%85%D8%AA%D9%81%D9%82_%D8%B9%D9%84%DB%8C%DB%81 ; https://hadeethenc.com/ur/browse/hadith/65054 ; https://www.tarjumanulquran.org/authors ; https://urdufatwa.com/view/1/2369 ; https://islamicurdubooks.com/hadith/hadith-.php?hadith_number=212&bookid=6&tarqeem=1
