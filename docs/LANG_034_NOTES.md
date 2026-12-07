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

---

# 0.34 languages: the wiring (branch `feature/034-lang-wire`, 7 December 2026)

The lead's faster plan: not the full migration of plan 2.13 first, but the nine languages through Android's own
resources, with only what visibly breaks fixed. **English and Arabic take exactly 0.33's code paths**: every place that
chose between English and Arabic text keeps both branches untouched and gains a third, taken only for the nine.

## What was wired

- **The choice.** `Language` gains INDONESIAN ("in"), MALAY, TURKISH, FRENCH, GERMAN, SPANISH, RUSSIAN, URDU, BENGALI;
  the stored names of 0.33 (SYSTEM, ENGLISH, ARABIC) keep their meaning, an unknown name still reads as SYSTEM. Settings
  → Language & numerals → Language is now a row that opens the list sheet (`ChoiceDialog`): "System" (the existing
  `lang_system`), English, العربية and the nine in their own names (`Lang.autonym`), the nine with a small "Beta" tag
  (`lang_beta`; `Langs.beta`). This is the one visible change in English and Arabic: the three-part segmented control
  could not hold twelve choices. `AppCompatDelegate.setApplicationLocales` with the tag, as before;
  `generateLocaleConfig` lists every `values-*` folder by itself (it reads the project's own resources only: checked
  in the generated `_generated_res_locale_config.xml`), so no list to maintain. `MainActivity.onResume` matches the
  system's per-app choice by `Langs.byTag` (Indonesian is "in" on Android, "id" on newer JVMs).
- **core**: `Langs.shipped` = English, Arabic and the nine; `Langs.shippedTag`; `WatchConfig`/`LocalSetup` carry any
  shipped tag (0.33 dropped all but "", "en", "ar"; a 0.33 watch still turns "tr" into "the watch's own language").
  `Words.provider` (installed by both apps: `CoreWords.install`), `Words.of(lang)`: the built-in words for English and
  Arabic, the resources for the others, English when there are none. `Words.stepsUnit(count)` (plural; en/ar = the
  word as before). `FaceData.build(deviceLang = …)` lets a watch in one of the nine follow its own language; the face
  without a place uses Western digits in the nine (0.33: Arabic-Indic for Arabic, Western for English).
- **shared/res `strings_core.xml`**: the words `core` writes (prayers, short and "until" forms, Jumu'ah, Hijri and
  Gregorian months, weekdays, events, AM/PM, spans, date templates, era, list comma, decimal mark, Qibla, compass,
  face words, steps plural, Palestine). `values/` and `values-ar/` equal the built-in words exactly (`CoreWordsTest`).
  `ResWords` reads it; a missing short or genitive form falls back to the language's own full name, never to English;
  a file that cannot be read (an array of the wrong length) gives English words instead of a crash.
- **Phone**: `Formatter(arabic, numerals, timeFormat, words)`, `words` from `uiWords()` (null in English and Arabic):
  prayer names, Jumu'ah, AM/PM, dates, months, weekdays, Hijri dates and era, events, km, sound lengths, the compass,
  `prayerNameUntil` (Russian "до Асра" under the countdown), `prayerNameShort` (widget columns). Passed in every screen
  that builds a Formatter, the notification (`StatusNotification.content(..., words)`, the era trimmed by
  `CoreWords.withoutEra` for any language), the widgets (`Widgets.frame`/`ctxFor`), the ringing screen, the calendar
  (short Hijri months, event names, era), the Islamic days, the timetable's era, the bell line, Qibla and Moon compass
  letters. Section headers' capitals in the screen's locale (Turkish İ). No letter-spacing on Bengali titles.
- **Watch**: `WearText.lang` (= `Langs.of(config.language, device)`), `other` words for the nine (names, AM/PM, spans,
  dates, ranges, Hijri, events, comma), direction from `lang.rtl` (Urdu), capitals by locale, the tile's dynamic
  countdown in the language's own order (its template cut at the numbers), complication titles and the tile's line
  of following prayers from the short names, the Hijri complication's short month and era, the tools tile mirrored for
  any right-to-left language, the watch's own language chip stepping through all twelve.
- **Alerts**: `AlertText.lang` the same way; the nine take their words (and their own AM/PM: not the platform's);
  notification channels named in any shipped language.
- **Du'a and Islamic days evidence** in the nine: the published English translation, credited on the reference line as
  "English translation (Muhsin Khan)" (`dua_english_translation_by`; `dua_english_translation` where no translator is
  named), never a translation of ours (rule 7, plan 4.2). English and Arabic unchanged ("tr. …", none in Arabic).

## Digits (a choice, noted)

The Numerals setting stays Western / Arabic-Indic for 0.34; every new language starts on Western (the setting's
default, which 0.33 users keep). Bengali's own ০–৯ and Urdu's ۰–۹ are not offered yet; Arabic-Indic still works in
every language (tested). `Lang.BN.defaultDigits` in core says Bengali; nothing in the apps reads it except the face
without a place, which was made Western for the nine.

## Fonts (looked at)

`FontFallbackTest` draws Turkish (İ ğ ş), Russian, Bengali, Urdu, French, German, Spanish and Indonesian through the
app's Plex Arabic, in Compose (three weights) and on a plain Canvas (widgets', notification's, face's way), and checks
`Paint.hasGlyph` for every letter: no boxes; the missing letters come from the system's fonts letter by letter, as
the plan said. Under Robolectric those are Robolectric's fonts, not a phone's; Bengali has fewer weights (its light
looks regular). Urdu digits drawn on a Canvas without a locale take the Persian shapes (the font's `locl` needs the
text marked Urdu): only visible with Urdu digits, which 0.34 does not offer.

## The lead's later asks (done)

- `core_prayers_short` / `core_jumuah_short` (en/ar = the names 0.33 shows, so nothing changes there): the watch's
  short and ranged complication titles, the prayer tile's line of the prayers that follow, the widgets' columns
  (`Formatter.prayerNameShort`). Until a language fills them, its full names stand in (Spanish "Salida del sol" and
  German "Sonnenaufgang" are still squeezed in the Today widget's columns: the translators' short forms fix it).
- `core_prayers_genitive` / `core_jumuah_genitive` (en/ar = the names): `cd_until` under the home countdown takes it
  (`Formatter.prayerNameUntil`): Russian "до Асра". The Russian values were copied from the translator's own table in
  `docs/glossary/ru.md`. The alarms' "before/after" sentences keep the nominative: the Russian, Turkish and Bengali
  translations were written for it ("Аср · за 25 минут до начала").
- `core_steps_unit_count` (plurals; en/ar one word for every count, as 0.33): the face's steps unit (Russian шаг, шага,
  шагов; the Russian values are the wiring helper's, standard grammar, for the translator to confirm).
- Du'a and Islamic-days evidence: "English translation (Muhsin Khan)" on the reference line in the nine.

## What the renders showed, and what was fixed

Renders: `LanguageScreensTest` (17 phone screens per language), `LanguageSurfacesTest` (12 widgets at day and night,
the notification collapsed and expanded), `WearLanguagesTest` (the watch's home, its list of times and the calendar),
`FontFallbackTest`; first with pseudo-translations (accented +40 % German, Cyrillic, Urdu letters, Bengali letters with
conjuncts, generated in the worktree and removed: not committed), then with the translators' files (t1, t2, t3 merged).

- Fixed: the ringing screen's preview path (`AdhanScreen(now, ...)`) wrote the prayer in English (it built its own
  Formatter without the words). The widgets' column names overflowed their columns with long names (short forms now,
  shrunk to fit where they can). Section headers in capitals used the root locale (Turkish "IKINDI" instead of
  "İKİNDİ"). The calendar cut every short month to three letters (Bengali's joined letters broken). The notification
  kept "AH"/"هـ" logic only: other eras were not trimmed where the line is short (`CoreWords.withoutEra`).
- Seen and fine: Urdu lays out right to left everywhere (phone from the locale, watch from `lang.rtl`); Bengali's taller
  letters fit the prayer list, the notification (48 dp) and the widgets (their model checks pass: nothing outside,
  nothing overlapping, nothing under the floor); Russian and German lengths wrap where the layouts allow (the home's
  date line can take two lines with +40 % pseudo-text; the real German does not).
- Not fixed (each needs a decision or data, not wiring): place names stay English in the nine (the place data has
  English and Arabic only: plan 2.11); the calendar's first weekday comes from the language without a region (Sunday
  for "de"); AM/PM: since the lead's pass, a user who has not chosen a clock gets the language's own
  (`Lang.default24h`: German, French, Spanish, Russian, Turkish, Indonesian 24-hour; English, Arabic, Malay, Urdu, Bengali
  12-hour, as 0.33; `SettingsRepository.defaultClock`, `DefaultClockTest`; the renders set their clock themselves); the widgets' own language option still offers only As the
  app / English / Arabic; the watch face's pushed WFF faces (`tools/watchface`) still carry English and Arabic only
  (their date line is the watch's own language); the dhikr meanings on the watch's tasbih stay English in the nine;
  "Suggest a correction" and the "This translation is new" line of plan 5.4 are not built.
- Not checked: any phone or watch (no emulator here). In particular: Android's per-app language list with `in`
  (Indonesian) as the generated locale config writes it; whether a Galaxy Watch has Bengali and Cyrillic letters
  (plan 3.4); Urdu digits' shapes.

## Tests run (this session, JVM and Robolectric through the Gradle lock; no device)

- `:core:prayer:test` all: passed. `:alerts:testDebugUnitTest` all: 53 tests, 0 failed. `:wear:testDebugUnitTest` all:
  68 tests, 0 failed (before `WearLanguagesTest` was added; it passed on its own afterwards).
- `:app:testDebugUnitTest` all, in three batches (design, ui, the rest): 397 tests in 222 classes, 0 failed.
- `CoreWordsTest`, `FormatterTextFormatTest`, `LanguageScreensTest` and `LanguageSurfacesTest` with all nine,
  `WearLanguagesTest` with all nine: passed, after the last merge of the translations.
- `:app:assembleRelease` and `:wear:assembleRelease`: built (phone 68.9 MB, watch 11.5 MB). The generated locale
  config lists en-US, ar, bn, de, es, fr, in, ms, ru, tr, ur in both.
- Updated tests (the shipped list changed, not weakened): `TextFormatTest` (shipped list; a device in one of the nine
  now chooses it, the 0.33 rule kept for every other device; Persian still falls back), `FaceWireCompatTest` (the
  "language the watch does not have" is now Persian; "tr" now goes through), `FormatterTextFormatTest` (shipped list),
  `WearTextTextFormatTest`/`AlertTextTextFormatTest` (compare with `Words.of`, which is the built-in words for en/ar).

## The lead's pass (7 December 2026)

- Short names filled where the full ones are long: German and Spanish Sunrise "Shuruq" (as English's short form),
  German Jumu'ah "Jumu’a", Urdu "طلوع" (the timetables' own short form). The other six languages' names are already short.
- Turkish "until": "%s vaktine kadar" (the old "bitiş %s" read "end İkindi"), as its "since" ("%s vaktinden beri").
- The watch's Hijri date on the first screen steps its size down to stay inside the round screen (the Spanish
  "23 de Yumada al-Ula de 1448" touched the edge); a date that fits keeps its size (English: the same size, the line
  drawn by `BasicText` now, a pixel's difference).
- The clock default above.
- The design review's findings (`docs/briefs/034_DESIGN_REVIEW.md`, branch `feature/034-review-fixes`): the
  language's own number marks, Urdu's days, the privacy policy's direction and its English-only line, short names in
  the alarm's wheel (every language now writes `core_prayers_short` and `core_jumuah_short`, read as given), the
  home date's short form where the long one does not fit, the year and its era kept together, and the smaller items.
