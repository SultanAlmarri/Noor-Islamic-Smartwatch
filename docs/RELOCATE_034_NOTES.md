# RELOCATE: the home screen's locate button (0.34, branch `feature/034-relocate`)

The owner, 6 December 2026: "add a little small refresh location button on the home screen near the location. Make it
very small, just an icon. But should be clear that it will refresh the location to check your current location if you
moved, and make the calculations for that area."

(0.15.2 had taken a refresh button off the sky: "the location follows by itself when Noor opens and when the time zone
changes". It does, but only when the last fix is older than 30 minutes and only from what the phone hands over, which
may be a remembered position; the owner wants to say "look now".)

## 1. What it is

- **The button.** A glass disc (36 dp, the du'a sign's size and glass: white 14 % over a 10 % shade, a 0.5 dp edge at
  22 %) in a 48 dp touch box, on the **leading** side of the place's capsule (left in English, right in Arabic), its box
  ending exactly where the capsule begins. The sign (18 dp, drawn on a Canvas): a dot, the position, inside a circular
  arrow, "where am I, again". The capsule is laid out exactly as before (in the middle, 52 dp clear of each side; a
  `Layout` that repeats the Box's own centring arithmetic), so the button stands in the free 52 dp on its leading side
  whatever the name's length: it can never reach the du'a sign (trailing corner) or move the place's words.
- **Its meaning without words.** TalkBack: "Update to my current location" / «تحديث موقعي الحالي», and while it searches
  the state "Finding your location…" / «جارٍ تحديد موقعك…». A long press shows the same words (Material's plain
  tooltip). The refresh arrow is not mirrored in Arabic (a clockwise turn is not a direction of reading: Material's rule
  for refresh signs).
- **A touch.** A light tick (the app's `withTick`), then:
  - no location permission: Android's own dialog at once (precise and approximate together, as the location page asks;
    the touch on a "locate me" sign is the context). Allowed: the search starts. Refused: the answer "Without location
    access, the times stay for Dubai." Refused for good (Android no longer shows its dialog): Minhad's location page,
    where a city can be chosen by hand (the lead's instruction; that page's "Use my current location" then opens
    Android's page for the app, as since 0.18).
  - location switched off: the answer "Location is off on this phone." with **Turn on** (Android's location settings,
    `ACTION_LOCATION_SOURCE_SETTINGS`: a system page, not an outside link). Back from there with location on, the search
    the user asked for is made by itself (once).
  - otherwise: the arrow turns (once a second; when the search ends it finishes its turn and settles, never jumping
    back; with animations off it dims and stays) while a **fresh** position is taken: Google's fused provider with
    `maxUpdateAge` 10 s and no fallback to its last position, else (no Google Play services, or Google's gave nothing)
    Android's own providers (`PlatformLocation.current`, whatever time is left) with no remembered position older than
    10 s; and any position more than 60 s old by Android's elapsed clock is refused. 15 s in all.
  - the position is named exactly as the automatic location is (`LocationRepository.describe`: the phone's geocoder in
    both languages, else the offline gazetteer; the previous name reused within 300 m / 3 km), saved, and the location
    made automatic in the **same write** (`SettingsRepository.saveLocation(l, automatic = true)`), so nothing that
    follows the settings ever sees the automatic mode with the position from before.
- **The answer**, under the capsule for a few seconds, a dark opaque glass bubble (one line: a capsule; two: a card with
  the same 22 dp corners) that comes down out of the capsule on a spring (animations off: it just appears), with a soft
  shadow over the sky's words beneath. TalkBack reads it as it comes (a polite live region); it stays as long as
  Android's accessibility timeout asks (`calculateRecommendedTimeoutMillis`; 3.5 s for a line, 5.5 s with a second line,
  7 s with "Turn on"); a touch puts it away. An answer is kept 20 s at most, so a screen opened later does not show it
  again.
  - a new place: "Updated · Al Barsha, Dubai" / «تم التحديث · البرشاء، دبي»
  - the same place: "You’re still in Al Barsha" / «ما زلت في البرشاء»
  - a city had been chosen by hand: "Now using your location: Al Barsha, Dubai" / «الأوقات الآن حسب موقعك: البرشاء، دبي»
  - the first place the button ever finds adds one line saying what it means: "Prayer times are now for this place." /
    "Your prayer times are already for here." / "Minhad will follow where you are from now on." (and in Arabic).
  - no fix in 15 s: "Couldn’t find your location. Try again outdoors." / «تعذّر تحديد موقعك. حاول مرة أخرى في مكان مكشوف.»
    The place on show stays; nothing is saved.
- **Everything downstream follows by itself**, as for any change of place: the settings change, and the app's followers
  (NoorApplication: the alarms re-armed, the countdown notification, the widgets, each from `DailyConfig`; `WearSync`
  sends the same configuration to the watch). `RelocateFollowTest` checks the alarms and the configuration.
- **One search at a time** (`Relocator`'s own guard: a touch while one runs does nothing; the permission dialog is a
  `SingleLauncher`). Nothing on the main thread: the search runs in the app's scope on `Dispatchers.Default` (it ends
  and is saved even if the screen is left); the first-use mark is read there too.
- **A race closed on the way** (`LocationRepository.refresh`, the app's quiet refresh on opening): a fix is never saved
  over a newer one taken in the last ten minutes (`keepsNewer`). Opened after a flight, the quiet refresh can fall back
  on Google's remembered position of the city left behind, finish after the button's fresh one, and put the old city
  back. (The ten-minute window means a clock set back can never stop the place from following.)

## 2. Why this design (the choices, criticised)

- **Where.** Inside the capsule would have been the most "one object", but the capsule is centred: anything added
  inside moves the place's words, and the owner's other screens are locked to that layout (`HomeDuaAlignDesignTest`).
  On the trailing side it would have stood between the capsule and the du'a sign: two round glass signs side by side
  on the right, and with a long name no room at all. On the leading side there is always 52 dp of free sky, it reads
  in order (the action, then the place it acts on), and with a long name the two round signs frame the capsule
  symmetrically (see `phone360_en_100_long.png`). With a short name the pair [button][capsule] is a little off-centre;
  I judged that better than moving the words.
- **The sign.** Three drawn side by side (`relocate/concepts.png`): the crosshair of maps says "find me" but nothing of
  "again"; the location arrow is already in the capsule ("this place follows the phone") and would mean the same thing
  twice; the dot inside a turning arrow says both "position" and "refresh", which is what the owner asked it to say.
- **The answer near the capsule, not a snackbar.** The eye is on the capsule when the finger lifts; a snackbar at the
  foot of the screen, over the tab bar, would be read late or not at all. A first render had the bubble at 94 %
  opacity: "Dhuhr" ghosted through it. It is opaque now, with a shadow.
- **"Turn on" and the automatic retry** rather than only a message: the shortest honest path to what the user wanted.

## 3. The files

- `app/src/main/java/com/noor/app/data/Relocator.kt` (new): the flow, testable with a stand-in for the phone.
- `app/src/main/java/com/noor/app/data/LocationRepository.kt`: `Relocator.Source` (permission, location on, a fresh
  fix, naming); `keepsNewer` in `refresh()`; `FRESH_MS`, `isFresh`.
- `app/src/main/java/com/noor/app/data/SettingsRepository.kt`: `saveLocation(l, automatic)`.
- `app/src/main/java/com/noor/app/NoorApplication.kt`: `AppContainer.relocator`.
- `app/src/main/java/com/noor/app/ui/today/Relocate.kt` (new): the button, its sign, the answer and its words.
- `app/src/main/java/com/noor/app/ui/today/TodayScreen.kt`: `PlaceRow` (a `Layout`: the capsule as before, the button
  beside it), the answer's place, the permission and "Turn on" (`rememberLocate`).
- `app/src/main/java/com/noor/app/ui/today/TodayViewModel.kt`: `TodayUi.refreshing` / `lastRefresh` now mean the
  button's search and its answer (they were filled by the quiet refresh and read nowhere); `relocate()`, the
  permission's one-shot ask, the return from location settings.
- Strings: `locate_*` in `values/strings.xml` and `values-ar/strings.xml`.

## 4. Tests

- `RelocatorTest` (8, plain JVM): a new place saved and named, with the timeout asked; the same place; a city chosen by
  hand made automatic (also when it is the same city); permission missing / location off / no fix: nothing saved, the
  city chosen by hand kept, no position asked for without permission or with location off; a second touch while
  searching ignored (one search, one save) and free again after; the first-time line once; same place = same name in
  the same country; `keepsNewer` and `isFresh`.
- `RelocateFollowTest` (Robolectric, real app): Dubai chosen by hand, alerts on, the button finds Makkah: automatic
  mode, Makkah's authority, the configuration every follower gets is Makkah's, the alarms re-armed by the app's own
  follower at Makkah's times (Android holds an alarm at Makkah's next prayer and none at Dubai's). Then the real
  `LocationRepository` on Robolectric's Android without Google Play services: location off is seen; a position Android
  remembers from an hour ago is **not** taken for "now"; a position that comes is.
- `RelocateTouchTest`: a touch asks for the search; TalkBack's words in both languages and the searching state; a long
  press shows the words; the answer is a live region; "Turn on" is passed to the screen and puts the answer away; a
  touch puts it away; it goes by itself; the permission's outcome has no words.
- `RelocateSmallPhone/Phone/Tablet/LandscapeDesignTest` (320 × 640, 360 × 780, 800 × 1280, 780 × 360 dp): for English
  and Arabic, text at 100 % and 200 %, "Dubai" (chosen by hand) and a long automatic name: a 48 dp box, a 36 dp disc,
  level with the capsule, on its leading side, its box ending at the capsule, at least 16 dp from the screen's edges,
  clear of the du'a sign, the capsule still in the middle of the screen.
- `RelocateAnswersDesignTest` / `RelocateAnswersSmallDesignTest`: every answer in both languages, inside the screen and
  under the capsule; the longest ones on a 320 dp phone at 200 %.
- `RelocateGlyphConceptsTest`: the three signs, still and searching, on noon, dusk and night skies; the turn in frames.

**Run here (6 December 2026, Robolectric, software):** every new class above passes (RelocatorTest 8, the other ten
classes 1 each). With them, in one run, the home screen's existing design tests (`TodayDesignTest`, `TodaySmall`,
`TodayTiny`, `TodayFold`, `TodayLow`, `TodaySunset`, `HomeDuaAlign`, `HomeBell`), `ScreenshotTest`, the compatibility
classes (`EveryPhone*` on each Android, `NoPlayServices`, `PlatformLocation`, `SideInsets`, `DeviceKinds`),
`ThemeContrastTest`, `NoOutsideLinksTest`, `NumeralsInStringsTest`, `MainFlowTest`, `DoubleTapNavigationTest`,
`TabReselectTest`: 39 classes, 50 tests, no failure. Then the whole app suite: 214 classes, 362 tests, no failure, none
skipped; `:core:prayer:test` (untouched): 214 tests, no failure (4 skipped, as before this branch). Not run here: the
`alerts` and `wear` suites (untouched) and the release builds.

**Everything else on the home screen is unchanged, pixel for pixel:** the 189 pictures of those eight existing home
design tests were rendered before the change and after it and compared: in every one, the only pixels that differ lie
in one square exactly the button's disc (108 × 108 px at 3×, 72 × 72 px at 2×: 36 dp) on the capsule's leading side;
the capsule, its words, the du'a sign, the countdown, the sky and the list are identical to the pixel.

## 5. Renders (`app/build/design/relocate/`)

- Placement: `<size>_<lang>_<text>_<place>.png`, size `small320`, `phone360`, `tablet800`, `landscape780`; lang `en`,
  `ar`; text `100`, `200`; place `dubai`, `long` (32 pictures).
- Answers: `answer_{updated,updated_first,same,same_first,switched,switched_first,nofix,off,refused}_{en,ar}.png`;
  `answer_small200_{switched_first,nofix,off}_{en,ar}.png`.
- The button searching (animations off): `busy_en.png`, `busy_ar.png`; turning: `spin_{0,250,500,750}ms.png`.
- Skies: `sky_noon_en.png`, `sky_night_en.png`, `sky_dawn_en.png`, `sky_noon_light_en.png`, `sky_noon_light_ar.png`.
- The signs compared: `concepts.png`.

## 6. Not tested (no phone in this session)

- A real GPS / network fix, indoors and outdoors; how long Google's fused provider and Android's own take on a real
  phone; whether 15 s is right outdoors with a cold GPS (it may need a second touch the first time after a long flight).
- Android's real permission dialog (precise / approximate, "Only this time"), the "refused for good" path, and Android's
  location settings page and the return from it (Robolectric has none of them).
- The geocoder's real names (the tests name places with stand-ins; offline naming is the gazetteer's, tested before).
- The tooltip's look (a popup window, not in the screen captures), the spring of the answer and the turn of the arrow
  at 60/120 Hz on a real GPU, TalkBack on a real phone, Samsung's font in the answer.
- The watch and the widgets after a relocation: they follow the same configuration as the alarms (checked), but were
  not run here.

## 7. For the owner / still to improve

- With a short place name the [button][capsule] pair is slightly off-centre (the capsule's words were kept exactly in
  place, as asked). If he prefers, the pair could be centred together (the words would move about 21 dp).
- Settings keeps "Refresh location now" (quiet, no answer); it could use the same flow and answer.
- A "you moved" hint (offering the button when the time zone changes) was not added: new behaviour, his call.
