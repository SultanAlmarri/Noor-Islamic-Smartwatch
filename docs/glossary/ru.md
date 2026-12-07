# Russian (`ru`) glossary, 0.34 (beta)

Made by an AI translator (helper t3, 7 December 2026) without a native speaker. Every choice below is from the plan's
tables (`docs/LANGUAGES_PLAN.md` 1.5 and 1.6) and from general knowledge of Russian-language Muslim usage (the
muftiates' timetables and sites as I know them); **no authority's page was opened in this session**, so "sure" below
means "standard as far as I know", not "read today". A native reviewer who knows Russian Muslim usage should read the
"Uncertain" section first.

Files: `app/src/main/res/values-ru/` (7 files), `wear/src/main/res/values-ru/` (3), `alerts/src/main/res/values-ru/`,
`shared/src/main/res/values-ru/strings_core.xml`.

## Register and typography

- Address: **вы**, lower case, as in Apple's and Google's Russian interfaces. Buttons are infinitives
  ("Сохранить", "Отменить", "Добавить"); instructions are imperatives ("Откройте…", "Выберите…").
- Quotation marks «…»; names of other apps' menus in «…» ("«Сведения о телефоне»").
- "Вкл." / "Выкл." for On/Off (short state labels).
- Units: ч, мин, с, км, МБ; "г." after a year in dates ("4 ноября 2026 г."); decimal comma; percent with a no-break
  space ("50 %").
- Clock: 24 h is Russian usage; AM/PM stays "AM"/"PM" when a user chooses 12 h (Russian has no short form in
  everyday use; CLDR keeps AM/PM).

## The prayers (the names, and the forms a sentence needs)

| English | Name (nominative) | Genitive ("до …", "после …") | Gender | Short (watch) |
|---|---|---|---|---|
| Fajr | Фаджр | Фаджра | m | Фаджр |
| Shuruq (sunrise) | Восход | Восхода | m | Восход |
| Dhuhr | Зухр | Зухра | m | Зухр |
| Asr | Аср | Асра | m | Аср |
| Maghrib | Магриб | Магриба | m | Магриб |
| Isha | Иша | Иши | f | Иша |
| Jumu'ah | Джума | Джумы | f | Джума |

- "Prayer" = **намаз** (not "молитва", which reads Christian); "prayer times" = "время намаза".
- The code inserts a prayer's name in the nominative only. Every frame that holds a name was written so the
  nominative is grammatical: "Аср через 15 минут", "Время намаза Фаджр", "Фаджр · за 10 минут до начала",
  "Аср: время наступило 20 минут назад", "Звук: Аср", "Оповещение: Аср". Where the name is fixed in the text, it is
  declined ("от Асра до Магриба", "Азан Фаджра", "Время Фаджра закончится через…").
- **For the code (not fixable in the strings):** `cd_until` ("until %s") is used both with a time ("до 21:30",
  correct) and, under the home countdown, with a prayer's name ("до Аср": should be "до Асра"). It was kept as
  "до %s"; the indeclinable use occurs in Russian Muslim speech but a reader will notice it. A genitive array (the
  column above) would fix it.
- Gender matters only for past verbs ("Иша началась"); no translation uses a past verb that agrees with a name.

## Religious and calendar terms

| English | Russian | Note |
|---|---|---|
| Adhan | азан | (not "адан", "эзан"; "азан" is the muftiates' usage) |
| Iqamah | икамат | |
| Qibla | кибла (Кибла as a title) | |
| Kaaba | Кааба | |
| Masjid al-Haram | Заповедная мечеть | the usual Russian name (also "Масджид аль-Харам") |
| Makkah / Madinah / Al-Quds | Мекка / Медина / Аль-Кудс | Al-Quds kept as the recording's name, as in English |
| du'a | дуа | indeclinable |
| dhikr | зикр | |
| tasbih | тасбих | |
| Suhoor / Iftar | сухур / ифтар | |
| Sunnah / hadith | Сунна / хадис | |
| Laylat al-Qadr | Ляйлят аль-Кадр | (also "Ночь предопределения") |
| Zakat al-Fitr | закят аль-фитр | (also "закят-уль-фитр", "садака аль-фитр") |
| prostration | земной поклон (суджуд) | |
| obligatory prayers | обязательные намазы | |
| Hanafi / the standard Asr | ханафитский / стандартный (шафииты, маликиты, ханбалиты) | |
| Umm al-Qura | Умм аль-Кура | |
| Hijri (calendar) | хиджра; "дата по хиджре", "календарь хиджры" | |
| Hijri year mark | г. х. | (also "г. х.", "AH") |
| "May Allah accept it" | Да примет Аллах | |
| Allah | Аллах | never "Бог" |

**Hijri months** (`core_hijri_months`, capitalised as proper names; `core_hijri_months_short` for the calendar's labels):
Мухаррам (Мух.), Сафар (Сафар), Раби аль-авваль (Раби I), Раби ас-сани (Раби II), Джумада аль-уля (Джум. I),
Джумада ас-сани (Джум. II), Раджаб (Раджаб), Шаабан (Шаабан), Рамадан (Рамад.), Шавваль (Шавв.), Зуль-када (Зуль-К.),
Зуль-хиджа (Зуль-Х.).

**The Islamic days** (`core_event_*`): День Тасуа, День Ашура, Начало Рамадана, Последние десять ночей, Ураза-байрам
(Eid al-Fitr: the official holiday name), Первые десять дней месяца Зуль-хиджа, День Арафа, Курбан-байрам (Eid
al-Adha), Дни ат-ташрик, Белые дни.

**Weekdays** (Monday first): Понедельник, Вторник, Среда, Четверг, Пятница, Суббота, Воскресенье; short Пн Вт Ср Чт Пт
Сб Вс. **Months** standing alone: Январь … Декабрь; inside a date, genitive: января … декабря; short (CLDR): янв.,
февр., мар., апр., мая, июн., июл., авг., сент., окт., нояб., дек. Week starts Monday.

## The app's own words

| English | Russian |
|---|---|
| Minhad, Minhad Studio | Minhad, Minhad Studio (Latin letters, never translated) |
| Galaxy Watch, Galaxy Wearable, Samsung Health, Google Play, Wear OS | unchanged; "Play Store" → **Play Маркет** (Google's Russian name for the store) |
| alert (prayer alert) | оповещение |
| alarm | будильник |
| notification | уведомление |
| exact alarms ("Alarms & reminders") | точные будильники («Будильники и напоминания») |
| Do Not Disturb | «Не беспокоить» |
| countdown | отсчёт |
| widget | виджет |
| watch face | циферблат |
| tile / complication | плитка / усложнение (only in search keywords) |
| scenery | пейзаж |
| home screen | главный экран |
| snooze | отложить |
| location | местоположение (setting), геопозиция (access) |

## Strings left out (religious source texts)

**None.** The resource files hold no hadith text, translation, du'a wording, narrator chain or book reference (those
live in code, `DuaEvidence.kt` and `IslamicDays.kt`, and stay in Arabic with the published English). Two names matched
the brief's filter but are interface labels, not religious texts, and were translated: `adhan_source` ("Source", the
origin of an Adhan recording: "Источник") and `source_watch` ("Set on this watch"). Class C wording (the du'a times'
headings, `day030_do_*`) was translated and compared line by line with the Arabic and with `docs/DUA_TIMES.md` 3.

## Uncertain: the choices, the alternatives, why

1. **Sunrise = "Восход"** (plan). Alternatives: "Шурук" (transliteration, rare in Russian timetables), "Восход
   солнца" (too long). Chosen as the plan and the timetables I know.
2. **"Зухр"** vs "Зухр/Зуhр/Обеденный"; **"Иша"** vs "Иша/Ишаа/Ясту" (Tatar). Kept the plan's.
3. **Eid names**: "Ураза-байрам" / "Курбан-байрам" are the official Russian holiday names (Tatar-Turkic); Arabists
   write "Ид аль-Фитр" / "Ид аль-Адха". Chose the established ones (plan: "sure").
4. **"Ляйлят аль-Кадр"** in the Ramadan line; "Ночь предопределения" is the common translation. Kept the plan's.
5. **Hijri month spellings** ("Джумада ас-сани" vs "Джумада аль-ахира"; "Зуль-када" vs "Зуль-каада"): plan's.
6. **Short Hijri months**: invented on the English pattern (no standard Russian abbreviations exist).
7. **Weekday capitalisation**: Russian writes weekdays and months in lower case; they are capitalised in
   `core_weekdays` and `core_months` because they head lines ("Среда, 4 ноября 2026 г.") and titles ("Ноябрь 2026").
   Mid-sentence they then read "Восход: Пятница, 21:30" (acceptable after a colon). A reviewer may prefer lower case.
8. **Steps unit "шагов"**: correct for most counts, wrong for numbers ending in 1 or 2–4 (1 шаг, 2 шага); a plural
   resource would fix it in code.
9. **"Время намаза %1$s"** for "Time for Fajr" (apposition, nominative): natural in Russian Muslim apps; alternative
   "Наступило время намаза: Фаджр".
10. **Watch menu names** in the install guide ("Сведения о часах", "Сведения о ПО", "Версия ПО", "Отладка по
    Wi-Fi", "Сопряжение нового устройства") are my best guesses of Samsung's Russian One UI Watch wording: to check
    on a watch in Russian.
11. **"Живые уведомления"** for Android's "Live notifications" (the developer option itself is searched by its
    English name, which is kept).

## Second pass: back-translation of the 40 hardest strings

| String | Russian | Back into English | Same meaning? |
|---|---|---|---|
| noor_alert_title | Время намаза %1$s | Time of the %1$s prayer | yes |
| noor_after_title | %1$s: время наступило %2$s назад | Asr: the time began 20 minutes ago | yes |
| noor_alarm_before | %2$s · за %1$s до начала | Fajr · 10 minutes before the start | yes |
| noor_alarm_after | %2$s · через %1$s после начала | Fajr · 10 minutes after the start | yes |
| noor_remind_title_sunrise | Время Фаджра закончится через %1$s | Fajr's time will end in 15 minutes | yes |
| noor_alert_title_sunrise | Восход · время Фаджра закончилось | Sunrise · Fajr's time has ended | yes |
| noor_alert_sub_locked | …вашу запись нельзя прочитать: прозвучал стандартный азан | …your recording cannot be read: the standard Adhan sounded | yes |
| noor_channel_backup_desc | Только когда Android не позволяет Minhad запустить азан… | Only when Android does not let Minhad start the Adhan… | yes |
| history_o_late | Телефон спал: опоздание больше десяти минут, поэтому вместо азана — тихое уведомление | The phone slept: over ten minutes late, so a quiet notification instead of the Adhan | yes (adds "of the Adhan" for clarity) |
| history_o_starting | Воспроизведение началось; Android закрыл Minhad раньше, чем удалось записать окончание | Playing started; Android closed Minhad before the end could be recorded | yes |
| cd_since | с начала намаза %s | since the start of the %s prayer | yes |
| cd_until | до %s | until %s | yes (see the note on the genitive) |
| dua_left_until | осталось до намаза %1$s · %2$s | left until the %1$s prayer · 05:12 | yes |
| dua_midnight_note | Конец предпочтительного времени Иши | End of Isha's preferred time | yes |
| dua_dawud_stand | Намаз: треть ночи | Prayer: a third of the night | yes (Arabic "يقوم ثلثه") |
| dua_adhan | Во время азана и до икамата | During the Adhan and until the iqamah | yes |
| dua_after_prayer | В конце обязательных намазов | At the end of the obligatory prayers | yes |
| dua_view | Другое мнение | Another (scholarly) opinion | yes (Arabic «قول آخر»; first draft "Другой вид" was wrong, fixed) |
| dua_friday | Час в пятницу | The hour on Friday | yes |
| dua_arafah_when | %1$s Зуль-хиджа, от Фаджра до Магриба | 9 Dhu al-Hijjah, from Fajr to Maghrib | yes |
| day030_do_ramadan | Пост, по наблюдению молодого месяца | Fasting, upon sighting the new crescent | yes |
| day030_do_fitr | Закят аль-фитр до намаза · финики перед выходом · без поста | Zakat al-Fitr before the prayer · dates before going out · no fasting | yes |
| day030_do_first_ten | Благие дела · если будете приносить жертву, не стригите волосы и ногти | Good deeds · if you will offer a sacrifice, do not cut hair and nails | yes |
| day030_do_tashreeq | Еда, питьё и поминание Аллаха · без поста | Eating, drinking and remembering Allah · no fasting | yes |
| day030_do_white | Пост %1$s, %2$s и %3$s числа | Fasting on the 13th, 14th and 15th | yes |
| calendar_hijri_note | …Месяц может начаться на день раньше или позже по местному наблюдению луны | …A month may start a day earlier or later by local moon sighting | yes |
| basis_parameters | Метод, который, по документам, используется; ещё не сверен с расписанием | The method that, by the documents, is used; not yet checked against the timetable | yes |
| timetable_basis_some | Опубликованное время там, где оно дано; остальные дни — по методу | Published times where given; other days by the method | yes |
| qibla_antipode | Вы на противоположной от Мекки стороне Земли: все направления почти одинаково коротки | You are on the opposite side of the Earth from Makkah: all directions are almost equally short | yes |
| bg_perm_body | …выберите «Разрешить в любом режиме» | …choose "Allow in any mode" (Android's Russian label) | yes |
| moon_find_rises_on | Восход: %1$s, %2$s · %3$s (%4$s) | Rise: Friday, 21:30 · north-east (45°) | yes (reframed so the nominative direction is grammatical) |
| moon_find_towards | Смотрите на %1$s | Look to the north-east | yes |
| studio_edge_over_numbers | Цифры часов налезут на это место: если выбрать здесь что-то, они станут линиями | The hour numbers would run into this place: if you choose something here they become lines | yes |
| studio_dial_digital | …Если выбрать стрелки или цифры часов, цифровое время исчезнет | …If you choose hands or hour numbers, the digital time disappears | yes |
| w032_needs_count_main | Только когда крупное число — оставшееся время | Only when the large number is the time left | yes |
| support_note | Разовый платёж через Google Play. Он ничего не открывает и не является благотворительным пожертвованием | A one-time payment through Google Play. It unlocks nothing and is not a charitable donation | yes |
| guide_send_note | В первой строке — адрес из «Сопряжения нового устройства»… у него другой порт | The first line has the address from Pair new device… it has another port | yes |
| step_sync_own | …Выключите на часах «Задано на этих часах», чтобы следовать телефону | …Turn off "Set on this watch" on the watch to follow the phone | yes: names the watch's own switch as the watch shows it (`source_watch`); the English names it "Use this watch's settings", an older label |
| a027_delete_prayers | %1$s: вместо этого будет звучать азан | Asr, Isha: the Adhan will sound instead | yes |
| locate_refused | Без доступа к геопозиции время остаётся для места: %1$s | Without location access the times stay for the place: Dubai | yes |

## Lengths

Russian runs longer than English; strings more than 40 % longer than the English carry `<!-- long -->` in the files
for a look on screen (count in the report). The tightest: `adhan_dnd`, `alarm_before`/`alarm_after` (the frame adds
"до начала"), `history_o_late`, the widget option labels, `studio_aod` ("Всегда на экране").
