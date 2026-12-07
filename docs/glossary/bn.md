# Bengali (`bn`) glossary, 0.34 (beta)

Made by an AI translator (helper t3, 7 December 2026) without a native speaker. The choices follow the plan's tables
(`docs/LANGUAGES_PLAN.md` 1.5 and 1.6), Bangladeshi usage as printed by its newspapers' daily prayer-time boxes and the
Islamic Foundation Bangladesh (IFB) as far as I know it, and the Unicode CLDR for months and weekdays. One web search
in this session found Bangladeshi newspapers' daily timetables attributed to the IFB but the pages could not be read
(403), so **no spelling was confirmed from an authority's page today.** The plan says Bengali should not ship without
a native reader (5.5).

Files: `app/src/main/res/values-bn/` (7 files), `wear/src/main/res/values-bn/` (3), `alerts/src/main/res/values-bn/`,
`shared/src/main/res/values-bn/strings_core.xml`.

## Register, script and typography

- Address: **আপনি**, polite imperatives in **-ুন** ("খুলুন", "বেছে নিন"). Standard written Bengali (চলিত ভাষা) as
  Bangladeshi apps use it; English loanwords where phone interfaces use them (অ্যাপ, সেটিংস, লোকেশন, উইজেট, ট্যাপ,
  সাউন্ড, ভলিউম, অ্যালার্ম), Bengali words elsewhere.
- Spelling family: the **জ / আজান / নামাজ** spelling of the Bangla Academy and the newspapers (not the older
  য / আযান / নামায); kept consistent (জোহর, জিকির, রোজা, জুমা).
- Full stop **।**; quotation marks “…”; comma ",".
- **Case endings with names and figures**: Bengali attaches -এর / -এ to a noun; a name or a time inserted by the code
  cannot be inflected in place, so the files use the hyphenated ending that Bengali writes after names, numbers and
  foreign words: "ফজর-এর ১০ মিনিট আগে", "৫:১২-এ", "Minhad-এর". A reader may prefer the fused form (ফজরের); the code
  would need a genitive array for that. Frames that need no ending were preferred where natural ("আসর, ১৫ মিনিট পর";
  "ফজর নামাজের সময়"; "আসর পর্যন্ত"; "আসর শুরুর পর থেকে").
- Digits: Bengali digits (০–৯) are the plan's default for Bengali (the code's matter). Numbers written into prose use
  Bengali digits ("৮-এর মতো", "৩০ মিনিট", "ধাপ ১", the widget previews); numbers a user types or that belong to a name
  stay Western ("25.2048, 55.2708", "Wear OS 6", "CC BY 4.0", "12/24 ঘণ্টা" on the watch beside "123").
- AM/PM kept as "AM"/"PM" (CLDR's Bengali, and what Bangladeshi phones show); "পূর্বাহ্ণ/অপরাহ্ণ" is formal and long,
  "সকাল/বিকাল/রাত" is not a clock mark. 12 h is Bangladeshi usage.
- Gregorian calendar = **ইংরেজি** (as Bangladeshis say "ইংরেজি তারিখ"); formal alternative "খ্রিস্টীয়"/"গ্রেগরীয়".

## The prayers

| English | Bengali | Note |
|---|---|---|
| Fajr | ফজর | |
| Shuruq (sunrise) | সূর্যোদয় | |
| Dhuhr | জোহর | plan had যোহর; জোহর matches the জ spelling family and newspaper timetables (see Uncertain) |
| Asr | আসর | (not আছর) |
| Maghrib | মাগরিব | |
| Isha | এশা | (also ইশা) |
| Jumu'ah | জুমা | (also জুমআ, জুমু'আ) |

"Prayer" = নামাজ; "prayer times" = নামাজের সময় (timetable: নামাজের সময়সূচি); the five daily prayers = পাঁচ ওয়াক্ত
নামাজ.

## Religious and calendar terms

| English | Bengali | Note |
|---|---|---|
| Adhan | আজান | |
| Iqamah | ইকামত | |
| Qibla | কিবলা ("facing the Qibla" = কিবলামুখী) | |
| Kaaba | কাবা | |
| Masjid al-Haram | মসজিদুল হারাম | |
| Makkah / Madinah / Al-Quds / Egypt | মক্কা / মদিনা / আল-কুদস / মিসর | |
| du'a | দোয়া | |
| dhikr | জিকির | |
| tasbih | তাসবিহ | |
| Suhoor / Iftar | সেহরি / ইফতার | Bangladeshi usage (not সাহরি) |
| fasting | রোজা | (not সিয়াম in the interface) |
| Sunnah / hadith | সুন্নাহ / হাদিস | |
| Laylat al-Qadr | লাইলাতুল কদর | (শবে কদর is also common in Bangladesh) |
| Zakat al-Fitr | সদকাতুল ফিতর | (ফিতরা in speech) |
| sacrifice | কোরবানি | |
| good deeds | নেক আমল | |
| prostration | সিজদা | |
| obligatory prayers | ফরজ নামাজ | |
| standard Asr / Hanafi | সাধারণ (শাফেয়ি, মালেকি, হাম্বলি) / হানাফি | see Uncertain |
| Umm al-Qura | উম্মুল কুরা | |
| Hijri (year mark) | হিজরি | |
| "May Allah accept it" | আল্লাহ কবুল করুন | |
| The prayer of Dawud | দাউদ (আ.)-এর নামাজ | Bengali adds (আ.) after a prophet's name |
| Allah | আল্লাহ | |

**Hijri months:** মহররম, সফর, রবিউল আউয়াল, রবিউস সানি, জমাদিউল আউয়াল, জমাদিউস সানি, রজব, শাবান, রমজান, শাওয়াল,
জিলকদ, জিলহজ. Short (`core_hijri_months_short`): মহররম, সফর, রবি. আউ., রবি. সানি, জমা. আউ., জমা. সানি, রজব, শাবান,
রমজান, শাওয়াল, জিলকদ, জিলহজ (Bengali has no customary abbreviations; made so the two Rabi's and Jumadas differ).

**The Islamic days:** তাসুআ, আশুরা, রমজানের শুরু, শেষ দশ রাত, ঈদুল ফিতর, জিলহজের প্রথম দশ দিন, আরাফার দিন,
ঈদুল আজহা, আইয়ামে তাশরিক, আইয়ামে বীজ.

**Weekdays** (Monday first, CLDR): সোমবার, মঙ্গলবার, বুধবার, বৃহস্পতিবার, শুক্রবার, শনিবার, রবিবার; short সোম,
মঙ্গল, বুধ, বৃহস্পতি, শুক্র, শনি, রবি. **Months** (CLDR): জানুয়ারি … ডিসেম্বর; short জানু, ফেব, মার্চ, এপ্রি, মে,
জুন, জুল, আগ, সেপ, অক্টো, নভে, ডিসে. **Compass:** উ, পূ, দ, প.

## The app's own words

| English | Bengali |
|---|---|
| Minhad, Minhad Studio | Minhad, Minhad Studio (Latin; see Uncertain) |
| Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Play Store, Wear OS | unchanged |
| settings / location | সেটিংস / লোকেশন (Android's Bengali) |
| alert / alarm | অ্যালার্ট / অ্যালার্ম |
| notification | বিজ্ঞপ্তি (Android's Bengali) |
| exact alarms ("Alarms & reminders") | সঠিক সময়ের অ্যালার্ম ("অ্যালার্ম ও রিমাইন্ডার") |
| Do Not Disturb | "বিরক্ত করবে না" (Android's Bengali) |
| countdown | কাউন্টডাউন |
| widget / watch face | উইজেট / ওয়াচ ফেস |
| scenery / home screen | দৃশ্য / হোম স্ক্রিন |
| snooze | স্নুজ |
| Support (the payment) | সমর্থন (never দান, সদকা or অনুদান for the payment: it is not charity) |

## Strings left out (religious source texts)

**None.** The resource files hold no hadith text, translation, du'a wording, narrator chain or book reference (those
live in code and stay in Arabic with the published English). `adhan_source` ("Source" of a recording: উৎস) and
`source_watch` ("Set on this watch") matched the brief's name filter but are interface labels, and were translated.
Class C wording (du'a times, `day030_do_*`) was compared line by line with the Arabic and `docs/DUA_TIMES.md` 3.

## Uncertain: the choices, the alternatives, why

1. **Dhuhr = জোহর** (newspapers, the জ family) instead of the plan's **যোহর** (IFB's older য spelling, with নামায,
   আযান). The plan itself marks Bengali spellings "check". If the IFB's current timetable prints যোহর, change it in
   `core_prayers` and the widget previews together.
2. **Isha = এশা** vs ইশা; **Jumu'ah = জুমা** vs জুমআ.
3. **"Minhad" in Latin letters**: never translated per the brief; Bengali readers would also accept **মিনহাদ**.
4. **Standard Asr = "সাধারণ"** (general/common). Alternatives: "জুমহুর" (the scholarly term, unknown to most
   users), "স্ট্যান্ডার্ড", or naming the madhhabs only. To confirm.
5. **"এশার পছন্দনীয় সময়ের শেষ"** for "End of Isha's preferred time": "মুস্তাহাব" was avoided on purpose, because in
   Hanafi fiqh (Bangladesh's) Isha's mustahabb time ends at a third of the night, not at midnight.
6. **"জুমার দিনের মুহূর্ত"** for "The hour on Friday" (the hour in which du'a is answered); a reader may prefer
   "জুমার দিনের দোয়া কবুলের সময়".
7. **Case endings** with a hyphen (see above): correct but less elegant than fused forms.
8. **Units in full** ("ঘণ্টা", "মিনিট") in `core_hours_minutes` and the app's durations: Bengali abbreviations
   (ঘ., মি.) are uncommon; the countdown notification and widgets need a look on screen. "bpm" kept for heart rate.
9. **Gregorian = ইংরেজি** (everyday) vs খ্রিস্টীয়/গ্রেগরীয় (formal).
10. **Watch menu names** in the install guide are given in Bengali with the English in brackets; to check.
11. **Font**: the plan (3.4) found no Bengali font bundled and none known on the watch; every Bengali text on the watch
    may be empty boxes until that is solved. Not a wording question, but it decides whether these strings are seen.

## Second pass: back-translation of the 40 hardest strings

| String | Bengali | Back into English | Same meaning? |
|---|---|---|---|
| noor_alert_title | %1$s নামাজের সময় | Fajr prayer's time | yes |
| noor_alert_title_sunrise | সূর্যোদয় · ফজরের সময় শেষ | Sunrise · Fajr's time over | yes |
| noor_remind_title | %1$s, %2$s পর | Asr, after 15 minutes | yes |
| noor_after_title | %1$s শুরু হয়েছে %2$s আগে | Asr started 20 minutes ago | yes |
| noor_alarm_before | %2$s-এর %1$s আগে | 10 minutes before Fajr | yes |
| noor_alarm_after | %2$s-এর %1$s পরে | 10 minutes after Fajr | yes |
| noor_alert_late | ডিভাইস বন্ধ বা গভীর ঘুমে থাকায় এই অ্যালার্ট সময়মতো বাজতে পারেনি… | Because the device was off or in deep sleep this alert could not sound on time… | yes |
| noor_alert_dnd_blocks_alarms | নীরব, কারণ “বিরক্ত করবে না” অ্যালার্ম আটকাতে সেট করা… | Silent, because Do Not Disturb is set to block alarms… | yes |
| noor_channel_backup_desc | শুধু তখন, যখন Android, Minhad-কে আজান শুরু করতে দেয় না… | Only when Android does not let Minhad start the Adhan… | yes |
| cd_until | %s পর্যন্ত | until Asr / until 21:30 | yes (works for names and times) |
| cd_since | %s শুরুর পর থেকে | since Asr's start | yes |
| dua_left_until | %1$s পর্যন্ত বাকি · %2$s | remaining until Fajr · 05:12 | yes |
| dua_midnight_note | এশার পছন্দনীয় সময়ের শেষ | End of Isha's preferred time | yes |
| dua_last_third | রাতের শেষ তৃতীয়াংশ | The last third of the night | yes |
| dua_dawud_sleep_half | রাতের অর্ধেক ঘুম | Sleep for half the night | yes |
| dua_dawud_stand | এক-তৃতীয়াংশ নামাজে দাঁড়ানো | Standing in prayer for a third | yes |
| dua_adhan | আজানের সময়, এবং ইকামত পর্যন্ত | At the time of the Adhan, and until the iqamah | yes |
| dua_after_prayer | ফরজ নামাজের শেষে | At the end of the obligatory prayers | yes |
| dua_view | আরেকটি মত | Another opinion | yes («قول آخر») |
| dua_fasting_when | রমজানের দিন, ফজর থেকে মাগরিব | Ramadan's days, Fajr to Maghrib | yes |
| day030_do_ramadan | রোজা, চাঁদ দেখে | Fasting, upon seeing the moon | yes |
| day030_do_last_ten | রাতের নামাজ, ও লাইলাতুল কদর অন্বেষণ | Night prayer, and seeking Laylat al-Qadr | yes |
| day030_do_fitr | নামাজের আগে সদকাতুল ফিতর · বের হওয়ার আগে খেজুর · রোজা নেই | Sadaqat al-Fitr before the prayer · dates before going out · no fasting | yes |
| day030_do_first_ten | নেক আমল · কোরবানি দিতে চাইলে চুল ও নখ কাটবেন না | Good deeds · if you want to sacrifice, do not cut hair and nails | yes |
| day030_do_tashreeq | খাওয়া, পান করা ও আল্লাহর জিকির · রোজা নেই | Eating, drinking and the remembrance of Allah · no fasting | yes |
| calendar_hijri_note | উম্মুল কুরা। স্থানীয় চাঁদ দেখা অনুযায়ী মাস এক দিন আগে-পরে শুরু হতে পারে। | Umm al-Qura. By local moon sighting the month may start a day earlier or later | yes |
| basis_parameters | যে পদ্ধতি তারা ব্যবহার করে বলে নথিতে আছে; এখনো তাদের সময়সূচির সাথে মেলানো হয়নি | The method the documents say they use; not yet compared with their timetable | yes |
| timetable_ramadan_note | রমজান: সেহরি শেষ হয় ফজরে, ইফতার মাগরিবে | Ramadan: Suhoor ends at Fajr, Iftar at Maghrib | yes |
| qibla_antipode | আপনি মক্কার ঠিক বিপরীত দিকে আছেন: প্রতিটি দিকই প্রায় সমান কাছে | You are exactly opposite Makkah: every direction is nearly equally near | yes |
| qibla_very_close | আপনি কাবার কাছে আছেন: মসজিদুল হারামের দিকে মুখ করুন | You are near the Kaaba: face the Masjid al-Haram | yes |
| moon_find_rises_on | %1$s %2$s-এ %3$s দিকে উঠবে (%4$s) | On Friday at 21:30 it will rise towards the north-east (45°) | yes |
| studio_dial_digital | এই ফেস অঙ্কে সময় দেখায়। কাঁটা বা ঘণ্টার সংখ্যা বেছে নিলে অঙ্কগুলো সরে যায়। | This face shows the time in digits. Choosing hands or hour numbers removes the digits | yes |
| studio_edge_over_numbers | ঘণ্টার সংখ্যা এই জায়গার উপর পড়বে: এখানে কিছু বেছে নিলে সেগুলো রেখায় বদলে যাবে | The hour numbers will fall on this place: choosing something here turns them into lines | yes |
| w032_hidden_note | শুধু এই আকৃতি যা দেখাতে পারে তা-ই তালিকায় আছে। অন্য আকৃতি আরও দেখায়। | Only what this shape can show is listed. Other shapes show more | yes |
| support_note | Google Play-এর মাধ্যমে এককালীন পেমেন্ট। এতে কিছু আনলক হয় না, এবং এটি দাতব্য দান নয়। | A one-time payment through Google Play. It unlocks nothing and is not a charitable donation | yes |
| guide_open_body | …Galaxy Watch পাতার প্রতিটি ধাপ সবুজ হয়ে যায়, আর আপনার নামাজের সেটিংস নিজে থেকেই ঘড়িতে পৌঁছে যায় | …each step on the Galaxy Watch page turns green, and your prayer settings reach the watch by themselves | yes |
| history_o_late | ফোন ঘুমিয়ে ছিল: দশ মিনিটের বেশি দেরি, তাই এর বদলে একটি নীরব বিজ্ঞপ্তি | The phone was asleep: over ten minutes late, so a silent notification instead | yes |
| locate_first_switched | এখন থেকে আপনি যেখানে যাবেন, Minhad সেখানকার সময় দেখাবে | From now on, wherever you go, Minhad will show that place's times | yes (freer than "will follow where you are", same sense) |
| a027_delete_prayers | %1$s: এর বদলে আজান বাজবে | Asr, Isha: the Adhan will play instead | yes |
| locate_refused | লোকেশনের অনুমতি ছাড়া সময় %1$s-এরই থাকবে | Without location permission the times will stay Dubai's | yes |

## Lengths

Bengali is often wider than English at the same size and needs a taller line (plan 3.4); strings more than 40 %
longer in characters (vowel signs that take room counted, marks above and below not) carry `<!-- long -->`. Tight
places: the countdown notification and widgets with full "ঘণ্টা"/"মিনিট", `adhan_dnd`, the watch's tiles.
