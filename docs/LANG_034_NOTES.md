# 0.34 languages: the core (steps A and B of docs/LANGUAGES_PLAN.md 2.13)

Branch `feature/034-lang-core`, from `release/034` (0.33.0 + the locate button + Support Minhad). 7 December 2026.
Nothing the user sees changed: English and Arabic write exactly what 0.33 wrote, and the evidence is below. No new
language was added; no resource, screen or setting was touched.

## Step A: the language, its digits, its words and one formatter (`core/prayer/.../text/`)

- `Lang.kt`: `Script`, `Digits` (Western, Arabic-Indic, Persian/Urdu, Bengali; each with its decimal and thousands
  marks and whether Unicode counts it an "Arabic number" for mixed text, plan 1.4's trap), `Lang` (tag, autonym,
  script, direction, capitals, joining letters, default and own digits, default clock, offered, aliases) and `Langs`:
  English, Arabic and the nine of the first wave as plan 1.4 sets them, Indonesian as `in` with `id` accepted
  (`Langs.byTag` takes "in", "id", "id-ID", "tr_TR"...), Persian prepared but `offered = false`.
  `Langs.of(tag, device, among = Langs.shipped)` is the one place that answers "which language": among the shipped
  languages (today English and Arabic) it answers exactly as the watch, the alerts and the face do today.
- `Words.kt`: the interface of plan 2.12 point 2, complete for what `core` and the four formatters need: prayers
  (with `NameForm` for the cases sentences need, and a short form), Jumu'ah, Hijri months (full and short), weekdays
  (full and short), Gregorian months (alone or in a date, full or short), the Islamic days, AM/PM, spans of time
  ("1 h 23 min", "23 min") and "in ...", seconds, kilometres, percent, dates (with or without weekday and year),
  month and year, ranges of days, Hijri dates (with or without year and era), the list separator, the language's own
  decimal mark, Qibla and the compass letters, and the face's words (app name, "Open Minhad", bpm, steps).
  `EnglishWords` and `ArabicWords` (`STANDARD`, `FACE`: see the first finding) write exactly today's texts.
- `TextFormat.kt`: `TextFormat(lang, digits, h24, words)`, the union of `Formatter`, `WearText`, `AlertText` and
  `FaceText`; where they differed, each behaviour is kept under its own name (see the findings).

Nothing uses these in the apps yet.

### The evidence (unit tests on the JVM; not a device)

| Test | Module | Old code compared | Cases compared, all equal |
|---|---|---|---|
| `TextFormatTest.faceTextIsReproducedExactly` | core | 0.33's `FaceText` (frozen copy `FaceText033`) | 1,244,912 |
| `TextFormatTest.coordinatesAreReproducedExactly` | core | `Coordinates.format` | 38,064 |
| `FormatterTextFormatTest` | app | `Formatter` (every function) and the calendar's `hijriShort` | 8,964,128 |
| `WearTextTextFormatTest` | wear | `WearText` (every function that writes text), with `Langs.of` choosing the language | 5,998,569 |
| `AlertTextTextFormatTest` (Robolectric) | alerts | `AlertText.prayer`, `.time`, `.number`, with `Langs.of` choosing the language | 323,676 |

The sweeps: English and Arabic, Western and Arabic-Indic digits, 12 and 24 h; every prayer on every weekday; every
day 2024 to 2028 (the face: 2025 to 2028; the watch: Dec 2025 to Jan 2028) with its Hijri date; every minute of a day
and many durations (seconds from −120 to 400,000), sound lengths, degrees from −400 to 800, distances, counts; the
phone's default locale in English, Arabic, Persian and Bengali (String.format writes their digits); on the watch and in
the alerts the app's language "en", "ar" or "" with the device in English, Arabic, French or Persian. Plus
`LangsTest`-like checks in `TextFormatTest`: plan 1.4 row by row, `in`/`id`, region tags, unknown tags, digits round
trip, `Langs.of` against 0.33's rule for every tag the formats let through.

Honest limits: the phone's `Formatter` and the watch's `WearText` take month and weekday names from java.time's
locale data. On the JVM that is the JDK's CLDR tables, which is what the tests (and every picture test) see; on a
phone or watch it is Android's ICU tables. The built-in words were written to equal the JDK's. I believe Android's
English and Arabic names are the same ("Sep", "الاثنين"), but that was **not checked on a device**.

## Step B: Minhad Studio's face on `Lang`, `Words`, `TextFormat`

- `FaceText` is now a thin face of `TextFormat` (its 0.33 constructor kept); it exposes `lang` and `words`, and keeps
  `arabic`/`arabicDigits`/`h24` for code not yet asking `lang`. `FaceText.wordsFor(lang)` gives the face's words.
- `FaceData.build` chooses the language with `Langs.of` and the digits as `Digits`; its words (app name, setup hint,
  units) come from `Words`.
- `FaceDesign`: `FaceLanguage.lang` and `FaceDigits.set` name the `Lang` and `Digits` a choice means. The stored
  format is unchanged (the stored language id is already the language's tag).
- `FaceWff`: the label's default text from the words. `face/FaceRenderer`: direction from `lang.rtl` (five places),
  the Qibla word from the words.

### The evidence

- `FaceGoldenTest` (core): digests taken from 0.33's code before the change, then held: 70,200 `FaceData`
  snapshots (every language × digits × clock choice of a design; no place and a place in each of the app's
  languages, digits and clocks; the watch in English or Arabic, 12 or 24 h; 50 moments over three days with a Friday;
  batteries and health readings known and not), 76.5 million characters, SHA-256 equal; and every template (and two
  with a label and a Qibla) exported as WFF and encoded for the watch in every language × digits × clock, 646,812
  characters, SHA-256 equal.
- `TextFormatTest.faceTextStillWritesWhat033Wrote`: the new `FaceText` against the frozen 0.33 one, the same sweep.
- `FaceWireCompatTest`: the design's language and digits are read as 0.33 read them, both ways (a 0.33 watch reading
  a 0.34 phone's design, a 0.34 watch reading a 0.33 phone's), and a later value ("tr", "persian") falls back to
  "follow" in both; a configuration that says "tr" shows the face in the watch's own language.
- Pixels: the face's render tests were run before and after the change and their pictures compared byte for byte
  (results below).

Pictures before and after (the same tests, run on the code before step B and after it):

- `StudioRenderTest` (42 pictures) and `StudioPresetRenderTest` (43): **byte for byte identical**. Their clock is fixed.
- `StudioWearTest` and `StudioHealthWearTest` (13 pictures): 5 byte-identical; 8 differ, and only where they show the
  live clock: the watch's time at the top (4:10 against 4:13: the runs were three minutes apart) and, on the two face
  pages, the face preview's time, countdown ("in 4 h 3 min" / "in 4 h 0 min") and Sun dot. Looked at side by side;
  nothing else differs. These tests take the wall clock, so they cannot be byte-compared across runs.

## Findings: things today's code does differently in different places (none changed; each would be visible)

1. **Monday in Arabic is spelled two ways.** The face's own table writes الإثنين (with hamza); the phone, the watch's
   screens and the alerts take the platform's الاثنين. `ArabicWords.FACE` and `ArabicWords.STANDARD` keep both. One
   spelling should be chosen (the owner, or the Arabic reviewer); both are correct Arabic.
2. **Three tables of short Hijri months.** The phone's calendar ("Muh.", "Sha‘b.", "Dhul-Q."; Arabic محرّم, شوّال,
   ربيع ١ in the chosen digits), the widgets (`WidgetDesigns.HIJRI_SHORT`: "Muh", "Sha", "Dhu Q"; Arabic uses the full
   names) and the complications (`ToolComplications.SHORT_EN/AR`: "Sha'b"; Arabic محرم, شوال, ربيع ١ always in
   Arabic-Indic digits). `Words.hijriMonth(short = true)` carries the calendar's; the other two stay where they are
   until a designer chooses one form (plan 1.6 asks each language for one short form, not three).
3. **A sound's length takes the language's decimal mark, everything else the digits'.** `Formatter.duration` writes
   "0٫5 ث" in Arabic with Western digits and "٠.٥ s" in English with Arabic-Indic digits, while degrees and distances
   follow the digits. Kept as `TextFormat.soundLength` with `Words.decimalMark`; probably a slip, a one-line change.
4. **The face's Qibla bearing is not wrapped**: 359.6° shows "360°" on the face (`%.0f`), "0°" on the watch's screens
   (0.32 fixed that there with `wholeDegrees`). Kept as `TextFormat.bearingRounded`; a bug, but a visible one.
5. **The face without a place** shows Arabic-Indic digits when it is in Arabic, while the app's default for Arabic is
   Western. Kept; for a new language the face then uses the language's default digits (`lang.defaultDigits`).
6. **`Coordinates.format`** always writes Western digits (what maps accept), with Arabic cardinal letters in Arabic.
   Kept as `TextFormat.coordinates`.

## On the plan (what I would change)

- `Words.remaining(hours, minutes)` (2.12) is not enough: the watch shows the span without "in" ("1 h 23 min") and
  the face both. Split into `hoursMinutes`/`minutes` (the span) and `inTime` (the frame); `remaining` stays as their
  composition.
- `Words.date(day, month, year?)` needs company: a weekday before a date, month and year, ranges of days within a
  month and across months, a Hijri date with or without the era. All in `Words` now, each a template a translator
  fills, so that German's "4." and Spanish's "de" are the language's business.
- `Langs.of` must choose among the **shipped** languages, not all the known ones, or a watch would show a language
  the moment its tag exists in core, before its texts do. Done with `among = Langs.shipped`.
- `FaceLanguage`/`FaceDigits` need no format change: the stored ids are already tags ("en", "ar") and every reader
  already turns an unknown value into "follow". Step G can add languages to the enum (or replace it with a tag)
  without touching the format.
- The plan lists Bengali's own digits as the default *and* the alternative; the Numerals choice is then Western or
  Bengali (`Lang.digitChoices`). The decimal and thousands marks of Persian/Urdu digits are set as Arabic's (٫ ٬): to
  check in the glossary step.
- The plan's "month names from resources, not getDisplayName" is right, but the switch is where English and Arabic
  could change on a device whose ICU tables differ from the JDK's: worth one emulator photograph of a date in each
  language when step E lands.

## Tests run

All through the Gradle lock, in this session (JVM unit tests and Robolectric renders; no phone, watch or emulator):

- `:core:prayer:test`, all of it, after step B: 46 classes, 226 tests, 0 failed (4 skipped: the research tools, which
  run only with `-Pnoor.research=true`).
- app: `FormatterTextFormatTest`, `FormatterTest`, every test in `com.noor.app.ui.watch` (Studio render, preset render,
  editor, logic, outline, restore, `FaceEditorTest`...), `design.Studio*`, `StudioContrastTest`: 16 classes, 28 tests,
  0 failed.
- wear: `WearTextTextFormatTest`, `WearTextTest`, `StudioWearTest`, `StudioHealthWearTest`, `Wear033Test`,
  `Bugs032SurfacesTest`, `Bugs032TextTest`, `Bugs032ScreensTest`, `FacePushTest`: 0 failed.
- alerts: `AlertTextTextFormatTest`: passed.
- Not run: the release builds, the full app/wear/alerts suites (only `core` and `face` code changed in main sources;
  the face module has no tests of its own; its renderer is exercised by the studio render tests above), any emulator
  workflow.

# Step E: the phone app's screens on `Lang` (widgets and the countdown notification excepted: step F)

Branch `feature/034-lang-phone`, from `release/034` (a47a2405). 7 December 2026. English and Arabic write and draw
exactly what 0.33 did (evidence below). No language added, no setting changed, no layout touched.

## What changed

- **One place answers "which language"**: `app/.../util/AppLang.kt`. On a screen, `appLang()` (`ui/components/Locale.kt`,
  replacing `isArabicUi()`) takes the language Android resolved the resources in (the app's language setting, applied
  by `AppCompatDelegate`, or the phone's) and asks `Langs.of` among the shipped languages; outside a screen
  `AppLang.current()` (the setting, else the default locale: the Adhan page's view model). Both answer exactly as
  `isArabicUi()` and the view model's own test did (Arabic for "ar…", English otherwise; `FormatterTextFormatTest`
  checks every locale the JVM knows). Words, digits and direction therefore always come from one language.
- **`Formatter` is a thin face of `TextFormat`**: `Formatter(lang, numerals, timeFormat)`, with `text` (the
  `TextFormat`) and `words`. Every function delegates; the 0.33 Boolean constructor and `arabic` stay only for the
  widgets and the notification (step F). New: `percent`, `dayMonth`. It is `@Immutable` (Compose keeps skipping rows
  handed an equal formatter, as when its fields were a Boolean and two enums) and `Lang` is in `compose-stability.conf`.
- **Month and weekday names**: `AppLang.words(lang)` = `PlatformCalendarWords`: core's built-in words, with the
  Gregorian months' and weekdays' names taken from the platform exactly as 0.33's `Formatter` took them
  (`getDisplayName`, the same styles), so that on a phone whose ICU tables differ from the JDK's nothing changes
  (step A's caution). Two exceptions, both the same text by construction: the English short weekday is the built-in
  "Mon" (0.33 took the platform's and cut it to three letters, which is those three letters), and the calendar's month
  under a day no longer goes through `take(3)`/`take(6)` (the platform's English short months are three letters and
  every Arabic month name has at most six: the cut never cut). On the JVM the platform's names equal the built-in
  ones (tested); switching English and Arabic to the built-in tables is one line in `AppLang.kt`, once an emulator
  photograph of a date in each language shows them equal on a phone.
- **Every `arabic`/`isArabicUi()` in the screens now asks the question it meant**:
  - direction and order: `lang.rtl` (the timetable's shared lines, the UTC offset's marks, coordinates);
  - letter-spacing of titles: `lang.joined` (Page, Backgrounds, Support; 0.33 looked for Arabic letters in the title,
    which for the app's own titles is the same answer); the calendar's weekday heads, smaller where the short weekday
    is the whole word: `lang.joined`;
  - fonts and sizes made for Arabic letters (Kufi names, taller lines, the onboarding's point larger, Plex's Arabic
    figures on the ringing screen, the week's narrow letters, "MINHAD" under the Kufi wordmark): `lang.script == ARABIC`;
  - words: `Words` (prayers, Jumu'ah, Hijri months and short months, Islamic days, compass letters, list separator,
    percent, dates, month and year, the language's decimal mark after Arabic-Indic digits on the Moon page);
  - data held in English and Arabic only (places, regions, methods, authorities, sound titles, hadith books and
    grades, the privacy policy's half): `lang.pick(en, ar)` / `lang.readsArabicData`, documented as such (a language
    added later shows the English field until its data has one, plan 2.11);
  - modules not yet on `Lang` (`StatusNotification.content`, the alerts' `SoundEntry.title/place/note`, core's
    `WorldPlaces.regions`): `lang.legacyArabic` / `lang.readsArabicData` at the call.
- **Texts joined from pieces, to resources or `Words`** (`res/values*/strings_lang034.xml`, numbered arguments): the
  regions' heading (five words that were in the code), "Automatic for my location: …", the Qibla compass's spoken
  "Qibla 258°", the Moon page's "Fri 18 Dec, 6:05 PM"; to `Words`/`TextFormat`: the Hijri calendar's titles
  ("Ramadan 1448", "1448 AH", "1448 – 1459 AH": new `Words.hijriMonthYear`, `hijriYear`, `hijriYears` in core), the
  timetable's spans ("Jumada al-Ula – Jumada al-Akhirah 1448 AH", "18 February – 19 March 2026", via
  `Words.dateRange`), the short dates of the Moon page, the times of du'a and the home screen's narrow date bar
  (`TextFormat.date(short = true)`), the calendar's day under a Hijri day, the place's name and its context.
- **Capitals with the language's locale**: every `uppercase()` of a screen (section heads, Hero's overline, the sky's
  line) and the settings' search `lowercase()` take `lang.locale` (for English and Arabic the same letters).
- `WorldStore.countryName(code, lang)`, `searchOnline(query, lang)`, `PlaceText.of(…, lang)`, `ringUi`/`ringSound`,
  `PrivacyPolicy.parse`, `zoneText`, the Studio previews (`deviceLang`, and `FaceData.build(deviceLang = …)` in core,
  next to `deviceArabic`, which the watch still passes) take a `Lang`; the tests that called them with `true`/`false`
  now pass `Langs.AR`/`Langs.EN` (same assertions).
- `MethodSearch` names countries in each shipped language (`Langs.shipped`: English and Arabic, as before).
