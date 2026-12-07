# Urdu (`ur`) glossary, 0.34 (beta)

Made by an AI translator (helper t3, 7 December 2026) without a native speaker. The choices follow the plan's tables
(`docs/LANGUAGES_PLAN.md` 1.5 and 1.6: usage universal in Pakistan and India) and the established Urdu religious
vocabulary as printed in Pakistani timetables and Urdu Islamic books as far as I know them; **no authority's page was
opened in this session.** The plan itself says Urdu should not ship without a native reader (5.5); this file lists
what that reader should look at first.

Files: `app/src/main/res/values-ur/` (7 files), `wear/src/main/res/values-ur/` (3), `alerts/src/main/res/values-ur/`,
`shared/src/main/res/values-ur/strings_core.xml`.

## Register, script and typography

- Address: **آپ**, polite imperatives in **-یں** ("کھولیں", "منتخب کریں"). Calm, plain; English loanwords where Urdu
  phone interfaces use them (ایپ، اسکرین، ویجیٹ، ٹیپ، سیٹ اپ، اپ ڈیٹ، الارم), Urdu words elsewhere.
- Urdu letters, not Arabic forms: ی (not ي), ک (not ك), ہ / ۂ / ھ (not ه), ے. Izafat written with zer where it is
  read: اوقاتِ نماز، طلوعِ آفتاب، یومِ عرفہ، شبِ قدر.
- Punctuation: full stop **۔**, comma **،**, question mark **؟**, quotation marks “…”.
- Latin names (Minhad, Galaxy Watch, Google Play, Wear OS, Android, file names) stay in Latin letters inside the
  right-to-left text; in the long credits the Latin runs are wrapped in isolates (⁦…⁩, as the Arabic file does) so the
  punctuation inside them stays in place.
- Digits: Western by default (Pakistan); the plan's Urdu digits (۰–۹) are the code's choice, not written into strings.
  Fixed numbers in prose use Western digits ("8 کی شکل", "30 منٹ").
- AM/PM: kept as "AM"/"PM" (CLDR's Urdu, and what Pakistani phones show); "صبح/شام" is speech, too long and not
  exact. 12 h is Pakistani usage.
- Gregorian calendar = **عیسوی**; week starts Sunday in Pakistan (the code's matter).

## The prayers

| English | Urdu | Note |
|---|---|---|
| Fajr | فجر | |
| Shuruq (sunrise) | طلوعِ آفتاب | in sentences and lists; "طلوع" alone is a possible short form for a watch complication (not used: one name everywhere). **Not** اشراق (a voluntary prayer) |
| Dhuhr | ظہر | |
| Asr | عصر | |
| Maghrib | مغرب | (also the word for "west": the compass uses مغرب for the direction, the context separates them) |
| Isha | عشاء | with hamza, as printed in timetables (also عشا) |
| Jumu'ah | جمعہ | also the weekday Friday |

Urdu names never change form after a postposition, so every frame simply puts one after the name: "فجر کا وقت",
"فجر سے 10 منٹ پہلے", "فجر کے 10 منٹ بعد", "عصر تک", "عصر کے آغاز سے", "عصر کی آواز". Prayers are feminine
(نماز); where a verb would agree with a name, the sentence agrees with "وقت" instead ("عصر کا وقت 20 منٹ پہلے شروع
ہوا").

## Religious and calendar terms

| English | Urdu | Note |
|---|---|---|
| prayer / prayer times | نماز / اوقاتِ نماز | |
| Adhan | اذان | feminine ("اذان بجے گی") |
| Iqamah | اقامت | |
| Qibla | قبلہ | |
| Kaaba | کعبہ (خانہ کعبہ) | |
| Masjid al-Haram | مسجد الحرام | |
| Makkah / Madinah / Al-Quds | مکہ / مدینہ / القدس | (مکہ مکرمہ، مدینہ منورہ in formal writing; short forms used as recording names) |
| du'a | دعا | |
| dhikr (pl.) | ذکر (اذکار) | |
| tasbih | تسبیح | |
| Suhoor / Iftar | سحری / افطار | "Suhoor ends" = سحری ختم |
| fasting | روزہ | (not صوم: Urdu usage) |
| Sunnah / hadith | سنت / حدیث | |
| Laylat al-Qadr | شبِ قدر | (not لیلۃ القدر: Urdu usage) |
| Zakat al-Fitr | صدقۂ فطر | **the established Urdu term** (not زکاۃ الفطر) |
| sacrifice (Eid al-Adha) | قربانی | |
| night prayer (the last ten) | قیام اللیل | |
| prostration | سجدہ | |
| obligatory prayers | فرض نمازیں | |
| the standard Asr / Hanafi | جمہور (شافعی، مالکی، حنبلی) / حنفی | جمہور mirrors the Arabic «الجمهور»; see Uncertain |
| Umm al-Qura | ام القریٰ | |
| moon sighting | رویتِ ہلال | |
| Hijri / the year mark | ہجری / ھ (1448ھ) | |
| "May Allah accept it" | اللہ قبول فرمائے | |
| The prayer of Dawud | حضرت داؤد کی نماز | Urdu adds an honorific to a prophet's name; حضرت chosen over the sign ؑ (font support not checked) |
| Allah | اللہ | |

**Hijri months:** محرم، صفر، ربیع الاول، ربیع الثانی، جمادی الاولیٰ، جمادی الاخریٰ، رجب، شعبان، رمضان، شوال،
ذوالقعدہ، ذوالحجہ. Short forms (`core_hijri_months_short`): the same, except جمادی الاول and جمادی الثانی (Urdu has
no customary abbreviations; the two Rabi's and two Jumadas stay distinct).

**The Islamic days:** یومِ تاسوعا، یومِ عاشورہ، رمضان کا آغاز، آخری دس راتیں، عید الفطر، ذوالحجہ کے پہلے دس دن،
یومِ عرفہ، عید الاضحیٰ، ایامِ تشریق، ایامِ بیض.

**Weekdays** (Monday first): پیر، منگل، بدھ، جمعرات، جمعہ، ہفتہ، اتوار (short forms the same). **Months:** جنوری،
فروری، مارچ، اپریل، مئی، جون، جولائی، اگست، ستمبر، اکتوبر، نومبر، دسمبر (no abbreviations in Urdu; the same inside a
date).

**Compass letters:** ش (شمال)، مش (مشرق)، ج (جنوب)، مغ (مغرب): مشرق and مغرب both begin with م, so two letters each.

## The app's own words

| English | Urdu |
|---|---|
| Minhad, Minhad Studio | Minhad, Minhad Studio (Latin; see Uncertain) |
| Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged |
| settings | ترتیبات |
| location | مقام (جگہ for "your place") |
| alert | الرٹ (pl. الرٹس) |
| alarm | الارم (pl. الارمز) |
| notification | اطلاع (pl. اطلاعات, as Android's Urdu) |
| exact alarms ("Alarms & reminders") | درست وقت کے الارمز ("الارمز اور یاد دہانیاں") |
| Do Not Disturb | "ڈسٹرب نہ کریں" (Android's Urdu) |
| countdown | الٹی گنتی |
| widget | ویجیٹ |
| watch / watch face | گھڑی / واچ فیس |
| scenery / home screen | منظر / ہوم اسکرین |
| snooze | مؤخر کریں |
| timetable | نظام الاوقات |
| Support (the payment) | معاونت (never صدقہ، خیرات or عطیہ for the payment: it is not charity) |

## Strings left out (religious source texts)

**None.** The resource files hold no hadith text, translation, du'a wording, narrator chain or book reference (those
live in code and stay in Arabic with the published English). `adhan_source` ("Source" of a recording: ماخذ) and
`source_watch` ("Set on this watch") matched the brief's name filter but are interface labels, and were translated.
Class C wording (du'a times, `day030_do_*`) was compared line by line with the Arabic and `docs/DUA_TIMES.md` 3.

## Uncertain: the choices, the alternatives, why

1. **"Minhad" in Latin letters.** The brief says it is never translated. Urdu readers would also accept **منہاد**
   (the Arabic brand منهاد in Urdu letters). Kept Latin for one brand everywhere; the owner may prefer منہاد.
2. **Sunrise = طلوعِ آفتاب** everywhere (also the widget previews and the watch). Short alternative: طلوع.
3. **Standard Asr = جمہور.** Mirrors the Arabic «الجمهور» and is understood in fiqh writing (جمہور علماء), but lay
   apps often show "شافعی" against "حنفی", or "معیاری" (standard). To confirm.
4. **Isha = عشاء** (with hamza) vs **عشا**: both printed; chose the hamza.
5. **Hijri months**: "جمادی الاخریٰ" (plan) vs "جمادی الثانی" (also common in Pakistan); "ذوالقعدہ/ذیقعد". The short
   array uses جمادی الاول / جمادی الثانی so the two Jumadas differ visibly.
6. **Alerts = الرٹ / الرٹس** (a loanword, as Urdu phone menus use it) vs **انتباہ** (formal, unusual in apps).
7. **Exact alarms = "درست وقت کے الارمز"**: my wording; Android's own Urdu label for the permission ("الارمز اور یاد
   دہانیاں") is used where the user must find it.
8. **Gregorian = عیسوی** (Urdu usage) vs "گریگورین".
9. **Units**: "گھنٹے" and "منٹ" in full (Urdu has no customary abbreviations): the countdown notification and the
   widgets need a look on screen. "bpm" kept for heart rate (no short Urdu unit; "دھڑکن فی منٹ" is long).
10. **Watch menu names** in the install guide are given in Urdu with the English in brackets (Samsung's watches show
    English menus to most Urdu readers); to check.
11. **Nastaliq vs Naskh**: not a wording question, but the reviewer's main typographic question (plan 3.3).

## Second pass: back-translation of the 40 hardest strings

| String | Urdu | Back into English | Same meaning? |
|---|---|---|---|
| noor_alert_title | %1$s کا وقت | Time of Fajr | yes |
| noor_alert_title_sunrise | طلوعِ آفتاب · فجر کا وقت ختم | Sunrise · Fajr's time over | yes |
| noor_remind_title | %1$s، %2$s میں | Asr, in 15 minutes | yes |
| noor_after_title | %1$s کا وقت %2$s پہلے شروع ہوا | Asr's time began 20 minutes ago | yes |
| noor_alarm_before | %2$s سے %1$s پہلے | 10 minutes before Fajr | yes |
| noor_alarm_after | %2$s کے %1$s بعد | 10 minutes after Fajr | yes |
| noor_alert_late | یہ الرٹ وقت پر نہیں بج سکا کیونکہ آلہ بند تھا یا گہری نیند میں تھا… | This alert could not sound on time because the device was off or in deep sleep… | yes |
| noor_alert_sub_locked | فون دوبارہ شروع ہوا ہے اور ابھی ان لاک نہیں ہوا… طے شدہ اذان بجی | The phone restarted and is not unlocked yet… the default Adhan played | yes |
| noor_channel_silent_desc | وہ نمازیں جو “خاموش” پر ہیں، “ڈسٹرب نہ کریں” سے خاموش کیے گئے الرٹس… | Prayers set to Silent, alerts silenced by Do Not Disturb… | yes |
| noor_channel_backup_desc | صرف تب جب Android، Minhad کو اذان شروع کرنے نہ دے… | Only when Android does not let Minhad start the Adhan… | yes |
| cd_since | %s کے آغاز سے | since the start of Asr | yes |
| since_prayer | نماز کا وقت شروع ہونے سے اب تک | From the prayer's time beginning until now | yes |
| dua_left_until | %1$s تک باقی · %2$s | left until Fajr · 05:12 | yes |
| dua_midnight_note | عشاء کے مختار وقت کا اختتام | End of Isha's chosen (preferred) time | yes (mirrors «آخر وقت العشاء المختار») |
| dua_last_third | رات کا آخری تہائی حصہ | The last third part of the night | yes |
| dua_dawud_stand | ایک تہائی قیام | Standing (in prayer) a third | yes |
| dua_friday | جمعہ کی گھڑی | The hour (moment) of Friday | yes: the established Urdu term for this hour |
| dua_adhan | اذان کے وقت، اور اقامت تک | At the time of the Adhan, and until the iqamah | yes |
| dua_after_prayer | فرض نمازوں کے آخر میں | At the end of the obligatory prayers | yes |
| dua_view | دوسرا قول | Another (scholarly) saying | yes («قول آخر») |
| dua_fasting | روزہ دار کی دعا | The fasting person's du'a | yes |
| day030_do_ramadan | روزہ، چاند دیکھ کر | Fasting, on seeing the moon | yes (the hadith's own Urdu phrase) |
| day030_do_last_ten | قیام اللیل، اور شبِ قدر کی تلاش | Night prayer, and seeking Laylat al-Qadr | yes |
| day030_do_fitr | نماز سے پہلے صدقۂ فطر · نکلنے سے پہلے کھجوریں · روزہ نہیں | Sadaqat al-Fitr before the prayer · dates before going out · no fast | yes |
| day030_do_first_ten | نیک اعمال · اگر قربانی کرنی ہو تو بال اور ناخن نہ کاٹیں | Good deeds · if you are to sacrifice, do not cut hair and nails | yes |
| day030_do_white | %1$s، %2$s اور %3$s تاریخ کے روزے | The fasts of the 13th, 14th and 15th | yes |
| calendar_hijri_note | ام القریٰ۔ مقامی رویتِ ہلال کے مطابق مہینہ ایک دن آگے پیچھے شروع ہو سکتا ہے۔ | Umm al-Qura. By local moon sighting a month may begin a day earlier or later | yes |
| calendar_note (watch) | …اصل دن آپ کے علاقے میں رویتِ ہلال کے اعلان کے مطابق ہو سکتا ہے | …The actual day may follow the moon-sighting announcement in your area | yes |
| basis_recognised | ایک عام استعمال ہونے والا طریقہ: یہاں کسی سرکاری نظام الاوقات کا دعویٰ نہیں | A commonly used method: no official timetable is claimed here | yes |
| qibla_antipode | آپ مکہ کے بالکل مخالف سمت میں ہیں: ہر سمت تقریباً برابر مختصر ہے | You are exactly opposite Makkah: every direction is about equally short | yes |
| qibla_no_sensor | …نیچے دیا گیا رخ الگ قطب نما کے ساتھ استعمال کریں | …Use the bearing given below with a separate compass | yes |
| moon_find_rises_on | %1$s کو %2$s پر %3$s میں طلوع ہوگا (%4$s) | On Friday at 21:30 it will rise in the north-east (45°) | yes |
| studio_edge_over_numbers | گھنٹوں کے ہندسے اس جگہ سے ٹکرائیں گے: یہاں کچھ منتخب کرنے سے وہ لکیروں میں بدل جائیں گے | The hour numbers will collide with this place: choosing something here turns them into lines | yes |
| studio_numbers_room | گھنٹوں کے ہندسوں کے لیے “سب سے اوپر” اور “سب سے نیچے” خالی ہونے چاہییں | For hour numbers "Top" and "Bottom" must be empty | yes |
| w032_needs_timer | صرف جب باقی وقت گھڑی کی صورت میں ہو | Only when the time left is in the form of a clock | yes |
| support_note | Google Play کے ذریعے ایک بار کی ادائیگی۔ اس سے کچھ نیا نہیں کھلتا، اور یہ خیراتی عطیہ نہیں ہے۔ | A one-time payment through Google Play. Nothing new opens with it, and it is not a charitable donation | yes |
| guide_lead | …جب تک یہ Play Store میں نہیں آتی، اسے ایک بار کمپیوٹر سے گھڑی پر ڈالا جاتا ہے… | …Until it comes to the Play Store, it is put on the watch once from a computer… | yes |
| history_o_late | فون سویا ہوا تھا: دس منٹ سے زیادہ تاخیر ہوئی، اس لیے اس کے بجائے خاموش اطلاع دی گئی | The phone was asleep: more than ten minutes late, so a silent notification was given instead | yes ("quiet" → "silent": the same thing here) |
| a027_delete_prayers | اس کے بجائے %1$s پر اذان بجے گی | Instead, the Adhan will play at Asr, Isha | yes |
| locate_refused | مقام کی اجازت کے بغیر، اوقات %1$s کے ہی رہیں گے | Without location permission, the times will stay those of Dubai | yes |

## Lengths

Urdu in Naskh is usually no wider than English; strings more than 40 % longer (counted in characters, without vowel
marks) carry `<!-- long -->`. The likely tight places: the full units ("گھنٹے", "منٹ") in the notification and the
widgets, "طلوعِ آفتاب" on the watch, and `adhan_dnd`.
