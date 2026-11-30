# The phone app's own speed (0.33, 30 November 2026; a helper on `fix/033-uiperf`)

**The owner** (30 November 2026): "this app should be having amazing performance in general ... absolutely amazing
performance. It should run on everything. It should run on my toaster with no problem. And that should come at no cost
to any of the visuals, functionality, or features. Make sure that there's absolutely no noticeable changes to the app."

**This helper's part**: the whole phone app outside the sky's renderer and the Sun's drag (`fix/033-render` has those):
the cold start, every page's first appearance, scrolling, tab switches, typing and search, the lists, the Compose layer
over the home sky, memory, and what the build gives Android to compile ahead (the baseline profile).

**How**: no phone and no emulator in this session (no KVM). So: (1) counting, exactly, in Robolectric (the app's real
code and Compose's real runtime on a desktop JVM): every composable function that runs, and every file the main thread
touches; (2) the main thread's CPU time for each step of a walk through the whole app, on that JVM (it compares the
code before and after on one machine; it says nothing of a phone's milliseconds); (3) every render test's pictures
before and after, compared pixel by pixel; (4) reading. The emulator's own measurement (`smooth.yml`) is the lead's to
run: `tools/devicetest/smooth.sh` now measures more (below).

Nothing here changes a pixel, a word, a sound, a time or what a tap does.

## What was measured (before: the 0.33 base `862e4922`; after: this branch)

**A walk through the whole app** (`AppWalkPerfTest`, Robolectric, the same machine, one run each; `app/build/perf/walk.txt`).
"Composed" counts every composable function whose body ran (the app's own in brackets); "files" the app's own files the
main thread touched. The CPU times are a desktop JVM's, loaded by other builds at the same time: they say which build
does less, not a phone's milliseconds; the counts are exact and are the same on a phone.

| Step | main-thread CPU ms | composed (the app's own) | files on the main thread |
|---|---|---|---|
| The app starts (`Application.onCreate`) | 0 → 0 | 0 → 0 | **8 → 0** |
| The home screen, from the launch to its first frame | 3575 → 3431 | 8214 (924) → 7658 (812) | 0 → 0 |
| A second on the home screen (each of three) | 32 → 26–32 | 294 (30) → 284 (26) | 0 → 0 |
| The next day (the arrow) | 152 → 144 | 1398 (237) → **970 (107)** | 0 → 0 |
| Back to today (the arrow) | 101 → 64 | 1992 (341) → **640 (79)** | 0 → 0 |
| Tab Qibla, first opening | 187 → 163 | 1698 (153) → **756 (65)** | 0 → 0 |
| Tab Adhan, first opening | 357 → 332 | 3144 (389) → 2198 (301) | 0 → 0 |
| Tab Settings, first opening | 383 → 349 | 2714 (302) → **1474 (171)** | 0 → 0 |
| Tab Today, first opening | 177 → 139 | 4193 (466) → **2436 (243)** | 0 → 0 |
| Tab Qibla, second opening | 63 → 49 | 1689 (153) → 743 (65) | 0 → 0 |
| Tab Adhan, second opening | 106 → 105 | 2945 (332) → 1999 (244) | 0 → 0 |
| Tab Settings, second opening | 107 → 75 | 2701 (301) → 1463 (170) | 0 → 0 |
| Tab Today, second opening | 154 → 125 | 4426 (481) → 2436 (243) | 0 → 0 |
| The location page opens | 178 → 193 | 1247 → 1235 | **9 → 0** |
| The timetable opens | 322 → 287 | 4525 → 4547 | 0 → 0 |
| The Moon's page opens | 230 → 165 | 1728 → 1535 | 0 → 0 |
| The times of du'a open | 184 → 109 | 1666 → 1623 | 0 → 0 |
| The Galaxy Watch page opens | 239 → 167 | 1374 → 1362 | 2 → 2 (left, below) |
| The search: "du" typed | 144 → 113 | 686 → 686 | 0 → 0 |

(The tab bar's own change of item 19 came after this walk: a change of tab composes 2 tabs fewer than counted here.)
The other pages (the sound library, the history, the Adhan's pages, the scenery, the widgets, the privacy policy, the
watch's guide and Studio) compose the same or a dozen fewer, with less CPU in all but the sound library (120 → 135 ms,
within the run-to-run noise of this loaded machine: nothing there changed).

**The locks** (`RecompositionLocksTest`, `app/build/perf/recomposition-locks.txt`): the home screen arriving composes
the 18 rows of its three days once each (0.32: 54); two seconds on it compose the countdown once a second, the sky's
moment (the renderer's, left below) and nothing else of the page; a tab opened again composes its page once (the Qibla
twice: its place arrives a moment after it) and the tab bar's tabs 3 times; nothing is composed while a page rests; the
countries scrolled compose the 34 rows that came into sight. `SearchTypingTest`: one search per letter, off the main
thread, the last of three letters typed at once only, and no row composed again for a letter that changes nothing.
`ColdStartMainThreadTest`: no file touched on the main thread during `Application.onCreate`, and none of the app's
own from the launch to the home screen with its opening played.

**The Compose compiler's own count** (debug build): classes it takes as stable 102 → 114 of 284; arguments it cannot
know to be stable 667 → 577.

**The same pixels** (`tools/perf/same_pictures.py`): the render tests (55 classes: `ScreenshotTest`, every
`*DesignTest`, the widgets' gallery, the status notification's, the Studio's, the scenery cards', the Moon's) run on the
base and on this branch, every PNG compared pixel by pixel.

- With the real clock: **2,291 pictures, 1,602 the same bytes, 689 different.** Every one of the 689 comes from the 12
  classes that draw the moment they run at (the widgets' countdowns, the watch's face, "in 1 h 8 min", the status
  bar's countdown): the two builds were rendered about two hours apart.
- So those 12 classes again, on both builds, with the test processes' wall clock frozen at one moment (libfaketime,
  `FAKETIME="2026-11-30 10:00:00"`, the monotonic clock left running; a Gradle init script outside the repository):
  **1,444 pictures, 1,443 the same bytes.** The one left (`design/adhan027/alarm_24h_en.png`) showed another alarm in
  the base's frozen run: with the clock frozen, the test's alarms are made in the same millisecond and which one the
  page opens is a race; with the real clock that picture was the same bytes in both builds (above).
- Two of them (`WidgetsTest`, `WidgetSettingsDesignTest`) need a clock that moves (they wait on it); run with the clock
  started at the same moment in both builds (`@2026-11-30 10:00:00`): 19 pictures, 3 the same bytes, 16 different
  only in the seconds of a countdown (":27" and ":29") and, in two, the Sun's place on its arc and a ring's end for
  those two seconds: every differing pixel was located and looked at.

These are Robolectric's software renders (the tab bar, every page, the widgets): they show the drawing code draws the
same, not how a phone's GPU shows it.


## What was done

### The start

1. **No disk on the main thread at the start.** Android's StrictMode counted, at every cold start of 0.32 (the baseline
   run's `strictmode.txt`, six starts): 16 reads and 2 writes from the timetable updater's preference file, opened as
   the app's parts were made (R8 names the place `DayCache.<init>`); 16 and 2 from the imported sounds' folder
   (`CustomSounds.<init>`: Android checks, and the first time creates, the app's files folder each time it is asked
   for); and 12 reads from the home sky's preference file, read while the first frame was being composed
   (`SkyQuality.load`, through the activity's own context, whose first look at any preference file asks the disk about
   the folder). Now: the updater's file is opened when first needed (only Singapore's authority has a table to
   refresh), and its check runs off the main thread; the sounds' folder is asked for when the sounds are first listed;
   and what the first frame asked the disk and Android for (the first screen's preference files, the graphics level
   for this phone, whether the real sky can run, the drawn sky's quality, the scenery's skyline, the place) is asked
   behind the launch screen, off the main thread, by the same code, which keeps the answers: the first frame finds
   them there. The launch screen is let go exactly as before, when the settings are read (`first`); the same first
   frame. **Test**: `ColdStartMainThreadTest` (the app made by the test, after a watch on every file the main thread
   touches is in place): none during `Application.onCreate`, none of the app's own files from the launch to the home
   screen with its opening played.
2. **WorkManager is made ready when first asked for, off the main thread.** Its start-up provider made it ready on the
   main thread before `Application.onCreate`, at every start of the process (an alarm, a widget's update, the boot),
   for the six-hourly location refresh that most people do not have on. `NoorApplication` now gives it its (same,
   default) configuration on demand; the first asking is `LocationWorker.sync`, a moment after the start, on a
   background thread, as before. The other libraries' start-up entries stay (the profile installer, the lifecycle).
   **Test**: the same test (the provider's entries; WorkManager ready within seconds, never on the main thread).
3. **The app's type is made ready off the main thread.** The five weights of IBM Plex Sans Arabic and Reem Kufi were
   each read and made the first time a text in them was measured, on the main thread, most while the first frame was
   laid out. They are read at the app's start on a background thread; Android keeps a typeface once made, and the
   pages, the widgets and the notification are handed these same ones.
4. **What the first screen waits for is begun at once.** The sound library's list (the settings cannot be read
   without it) and, once the settings are read, the home screen's own day (the place, its authority's timetable, three
   days of times, today's Sun path) are worked out at the app's start, side by side with the making of the screen,
   instead of each when first asked for. Kept by the code that works them out: the same values, sooner.
5. **The 0.9.9 cloud pictures are no longer decoded at every start.** A picture of 2048 x 832 (7 MB of memory, kept
   for as long as the app ran) was decoded at every start of the process for the home sky's clouds of 0.9.9. Since
   0.22 the home sky draws the real sceneries' clouds (`SetCloudLayer`) and nothing on the home screen reads that
   picture (`CloudLayer`, the only reader in the app's screens, is called from nowhere). Only widgets that draw clouds
   use it, and they read it themselves (`WidgetSky`), as they always did when they came first.
6. **The sky's tables are built when a screen is coming, not at every start of the process.** `Atmosphere.warmUp()`
   (a fraction of a second of the processor) ran at every start, also for an alarm, a widget's update, the boot or the
   watch, when no sky is drawn. It now begins as the first activity is about to be made (a few milliseconds after the
   app's start when the app is opened; never otherwise). A widget that draws the sky builds them itself when it needs
   them, as before. The tables are the same whenever they are built (`AtmosphereTest`).

### The build

7. **The baseline profile covers the whole app.** 0.18's profile named the start, the home screen, the sky, the theme,
   the shared components and the prayer engine. Every other page (the Adhan tab and its pages, the Qibla, Settings, the
   location pages, the timetable, the Moon, the times of du'a, the welcome, the watch's pages), the status
   notification and the widgets (rebuilt at every start and each minute), and the alarm's own path (the alerts'
   receiver, planner and service, the Adhan screen, the sound library, the official timetables) were left to Android's
   interpreter the first times they ran: a tab's first opening, a cold alarm. They are in the profile now.
   Measured in the release APKs' own compiled profile (`assets/dexopt/baseline.prof`, read with the SDK's `profgen
   dumpProfile`): 0.32's (the published APK) names 10,687 methods in 3,063 classes; this branch's (merged with
   `release/033`) 14,061 methods in 3,989 classes, 3,106 of the methods the app's own (by R8's map; R8 inlines most
   small ones). The libraries' own profiles are the same. The profile file itself is 6 KB. The cost: Android compiles
   about a third more methods ahead, on the phone's storage (how much there was not measured), not in the APK (67.97 MB here, 70.00 MB for 0.32,
   the size helper's work). Whether a cold tab or a cold alarm is then faster is for the emulator (`smooth.sh`'s
   `p_` round), not measured here.
8. **Classes of Java and of the prayer engine the Compose compiler may take as stable** (`app/compose-stability.conf`:
   `java.time`'s dates and moments, `GeoPoint`, `HijriDate`, a place of the offline list). The compiler cannot see into
   them, so it compared them by identity: a date worked out again, or a place found again by the next search, made its
   row be composed again although it showed the same. Each is immutable with every field in its `equals`.
9. `-PcomposeReports=1` writes the Compose compiler's own account of the app (`app/build/compose_compiler`): what it
   takes as stable, what it can skip. (Strong skipping is on: Kotlin 2.1.21.) Its counts for the app's debug build, before
   (the 0.33 base) and after item 8: classes it takes as stable 102 → 114 of 284; arguments it cannot know to be stable
   667 → 577 of some 17 300; parameters it lists as unstable in the composables' signatures 258 → 198. (With strong
   skipping an "unstable" argument still lets a composable be skipped, but only when it is the very same object.)

### The pages

10. **A formatter equals another that writes the same.** Settings, the Adhan tab and its pages, the location pages and
    the watch's page made a new `Formatter` each time they were composed, and every row and card it was handed to
    took it for a change: the whole page's rows were composed again whenever anything on the page changed (each
    piece of the Adhan tab's state arriving as it opens, a switch turned, a letter typed in a search). Two formatters
    of the same language, digits and clock are now equal. **Test**: `FormatterTest.formattersThatWriteTheSameAreEqual`
    (all eight: equal exactly when the three are, and everything a formatter writes is the same from two objects).
11. **Settings is no longer composed twice at every opening.** A page counts as "resumed" when it has finished fading
    in, a third of a second after it was composed; Settings counted that resume to read the permissions again, which
    composed the whole page a second time just as it came to rest. The resume within a second of the page's own
    composition is its arrival and is not counted; a later one (back from Android's settings, from the background) is,
    as before.
12. **The location pages' filters.** A list's filter made its patterns again at every call: several times for every
    place of the list at every letter typed, on the main thread (`PlaceText.key`, `en`, `matches`). They are made once,
    and the typed filter is folded once for the list. A region's towns and villages (thousands of names folded and
    sorted in a large region) were worked out again at every recomposition of the page (each letter of the filter,
    each tap, the villages opened): kept until the list changes. The place chosen now was worked out again at every
    recomposition of the location page (twice for each letter typed in the search), and the country of that place at
    every recomposition of the countries' list (each letter of its filter): both kept for the settings in force.
    **Test**: `PlaceTextTest.theFiltersAnswerAs032Did` (0.32's code written out again: 3,584 comparisons of names of
    every kind against filters of every kind, the same answers).
13. **The privacy page's parser** made three of its patterns again for every line of the policy as the page opened:
    made once.
14. **The pagers' neighbours a frame later.** The home screen's list of times stands with yesterday's and tomorrow's
    lists ready either side, and the month's timetable with the months before and after: out of sight, and two thirds
    of what each page's first frame had to make. They are composed in the frame after the first, exactly as before from
    then on.
15. **Each list's kinds of row are named** (`contentType`: the timetable's days and headings, the places, countries and
    regions of the location pages), so a row scrolled out of sight is used again for the next row of its kind.

### The home screen and the tab bar (found by counting what is composed)

16. **The home screen is composed once as it arrives, not three times.** Counted on 0.32, from the launch to the
    settled home screen: each of the 18 rows of the three days' lists of times (the day on show, yesterday's and
    tomorrow's either side) was composed three times, the sky's header five times. (a) With the graphics on Automatic
    (the default), the level for this phone was worked out, and written into the state the screen had just read, while
    the screen was being composed: Compose then composes it all again in the next frame. It is worked out behind the
    launch screen now (item 1), so the first composition finds it. (b) The lists of times and the sky's header each read
    the clock once as they were first composed (the gold line's and the Sun's first place), which made them readers of
    the clock for one second: at the next second all three lists and the header were composed again for nothing, at
    every start and at every return to the Today tab. The clock is read there without being observed
    (`Snapshot.withoutReadObservation`); the same first values. (c) The layout's measures (`HomeLayout`) were a new
    object at each composition and looked like a change to every list: now equal when the measures are.
17. **The countdown is composed once a second, not twice.** The home screen kept the clock in a second state that it
    wrote while it was being composed (`rememberUpdatedState`). What had read it (the countdown, the next prayer's
    "in 2 h 5 min") was composed for the new second and then, the write being noticed only when the composition was
    done, composed a second time in the next frame: two frames of work every second for as long as the home screen is
    open. The clock is now the screen's own state, read where the seconds are counted.
18. **Stepping to another day composes that day's list, not every list.** A step (the arrows, a swipe) composed the
    three lists already there again as well (30 rows for 6 new ones): the layout object of (c).
19. **A change of tab composes the two tabs that changed, once.** The tab bar's two colours (the icon's and the name's)
    glided in a value read while composing, so at each change of tab the tab left and the tab chosen were composed
    again at every frame of the glide: 27 compositions of a tab for one change (counted), in the very frames in which
    the new page is being made. The glide is read where it is drawn: the icon drawn as Material's `Icon` draws it (its
    painter over the icon's 24 dp box, tinted; every tab's icon is a square 24 dp vector, so Material's "fit" is the
    whole box), and the text Material's `Text` is made of, its colour given when it draws. And each tab's action was
    made again with the tab on show at every change of tab, so all four tabs looked changed and were composed: one
    action now, for good, that reads the tab on show when it is tapped (the same tick, the same navigation). Counted:
    a change of tab composes the tabs 3 times, not 5, and not 27 times over the frames of the glide. The same pixels
    (above).
20. **The map's cache folder** was asked of the disk on the main thread as the location page was first composed
    (`TileCache.<init>`, found by the walk): now by the first tile's worker.

### Memory

21. The cloud pictures of item 5 (7 MB) are no longer held by an app that draws no cloud widget.
22. **The map's tiles are let go when Android runs short of memory** with Minhad in the background
    (`onTrimMemory`, `TRIM_MEMORY_BACKGROUND`): up to a sixth of the app's memory (24 to 96 MB once the map has been
    used). They are on the disk; a map still open reads them again when Minhad comes back.

### Measuring

23. `app/src/test/java/com/noor/app/perf`: `Compositions` (every composable that runs, by the Compose compiler's own
    marker), `MainThreadFiles` (every file the main thread touches, with the app's code that asked), and the tests
    that lock what they count: `ColdStartMainThreadTest`, `RecompositionLocksTest` (a second on the home screen composes
    the countdown and nothing of the day's times, the date bar, the place, the tab bar or the frame; a tab opened again
    composes its page once or twice and never at rest; a scrolled list composes the rows that come into sight and
    none at rest), `SearchTypingTest` (a letter typed: one search, off the main thread; a letter that changes nothing in
    what is found composes no row; three letters before a frame: one search), and `AppWalkPerfTest`, which asserts
    nothing and writes the numbers above (`app/build/perf/walk.txt`).
24. `tools/perf/same_pictures.py <before> <after>`: are two folders of rendered pictures the same, pixel by pixel.
25. `tools/devicetest/smooth.sh`: five cold starts a round with their median; each tab's first opening after a cold
    start; the timetable, the sound library and the location page opened by themselves and scrolled; a place typed
    into the search letter by letter; and one more round with the baseline profile compiled (`p_...`), since
    `adb install` leaves the app interpreted, which is the first day of an APK installed by hand and not what a phone
    has from Google Play or from the second day on. The bench build now opens a page directly, as the debug build does
    (`BuildConfig.TEST_ROUTES`; false in the release build). Not run here: no emulator.

## Looked at and found fine

- **Scrolling**: no page reads its scroll position while composing (the bars' fade, the sky's parallax and the home
  page's glass read it in layers and draw blocks): counted, a scroll of the home page, of Settings, of the Adhan tab and
  of the Qibla composes nothing at all, and a frame at rest composes nothing on any tab but the home screen's seconds.
  The countries (some 250 rows) compose the rows that come into sight, once each (34 for one swipe).
- **The pages' sky and glass**: the backdrop is two gradients and, at night, 70 points, drawn without a layer of its
  own; the glass is a translucent fill with a clipped outline (no blur anywhere in the app, no off-screen layers, no
  `Modifier.blur`). A scroll moves the page's own layer; nothing of the backdrop is recorded again.
- **The opening**: its clock is read in draw blocks and through derived states; a frame of it composes the sky's own
  moment (the renderer's) and nothing of the page.
- **The search**: one search per letter after a pause of 0.12 s, the one before it given up, off the main thread
  (`SearchTypingTest`); the world's places (9 MB) and the time-zone map (2 MB) are read once, off the main thread, only
  when a location page or the naming of a point needs them, and kept behind a soft reference.
- **Blocking calls**: the only `runBlocking` is in the watch's request service (a service's own thread); no
  `commit()` on the main thread at the start (the widget editor's and the real sky's are on their own paths); no
  formatter or pattern is made per row any more.
- **The month's timetable**: its times are drawn from a measurer's cache, its rows keyed and typed; a row's spoken
  sentence is built with the row (small).
- **R8**: full mode (the default of this Android Gradle plugin), no keep rule of the app's own (`proguard-rules.pro`
  is empty), one DEX file, so R8's start-up ordering between DEX files has nothing to order; a start-up profile for
  the order inside the file needs the start recorded on a device (the baseline-profile plugin and a phone or emulator
  with Macrobenchmark): not done here, see below.
- **Memory, by reading** (not measured on a phone): the home screen at Medium keeps three of a scenery's seven lights
  at a time, decoded off the main thread at half size (the renderer's); the Moon page keeps up to 44 small and 4 full
  pictures of the Moon while it is open (worked out from their sizes, for the page's 244 dp box: some 9 MB on a small phone with a density of
  2, 16 MB at 2.75, 26 MB at 3.5) and lets them go with the page; the map keeps tiles up to a sixth of the app's memory while a location page is open, lets them go
  when the pages close, and now also when Android is short of memory; the widgets' pictures are handed to the launcher
  and let go. `largeHeap` is not asked for and nothing needs it. In the walk, the home activity, after every tab and
  page had been opened in it, was let go once closed (a weak reference, Robolectric).

## Tests run (30 November 2026)

- Before the merge: 78 classes, 112 tests (the 55 render classes above, the four perf locks, the formatter, place text,
  navigation, timetable, location, tile cache, privacy, method search, atmosphere, day cache, return sweep, migration,
  widgets-change tests, and the alerts' `SoundLibraryTest` for `CustomSounds`): 110 passed; the two that failed were
  this branch's own new locks (the tab bar composed 5 times: fixed, item 19; the search test's hook told of a search as
  it began, so the test looked at the list before the search had ended: the hook now tells of it as it ends) and both
  pass since. The frozen-clock re-runs (both builds, 12 classes): all passed but `WidgetsTest` under the frozen clock
  (it waits on the clock), which passed with the running one.
- After the merge with `release/033`: 17 classes, 47 tests, all passed; `:app:assembleRelease` built (R8, the profile).
- Not run: the whole unit-test suite (141 classes) on the merged branch; `:wear` (nothing of the watch changed here).

## Not tested, honestly

- **Nothing here ran on a phone, a watch or an emulator** (no KVM in this session). Counts of compositions and of the
  main thread's file accesses are exact and are the same on a phone; times are a desktop JVM's and only say which of
  two builds does less. How a slow phone's frames feel is not known from this.
- The baseline profile's effect needs a device: `smooth.sh`'s new `p_` round is where it will show, and on a phone
  only after Android has compiled it (from Google Play at once; an APK installed by hand, after its first night).
- `smooth.sh`'s new moves were written without an emulator to try them on (its helpers were tried by themselves
  here: the median, the text field's place from Android's description of the screen, the CPU reading across a restart).
- WorkManager on demand: tested in Robolectric (ready within seconds, off the main thread, its entry gone from the
  start-up provider); a job started by Android in a process that is not running was not tried.
- The pictures were compared before `release/033` was merged in (the base was the branch's own starting point,
  `862e4922`). After the merge: the four perf locks, the formatter, place-text, navigation, timetable, location flow,
  privacy, migration, widgets-change and day-cache tests (17 classes, 47 tests) and the release build, all passing;
  the render tests were not run again on the merged code.
- The typefaces made ready ahead: the same objects are handed out (AndroidX keeps them by resource); the pictures
  compared are Robolectric's, which draws text with its own fonts' metrics as before.

## Left (for the lead, or a later pass)

- **The sky's composable is composed again each second** (`AtMoment` → `LivingSky`, the renderer's files): since 0.32
  the Sun moves with the clock each second, through a value read while composing. It is most of what a second on the
  home screen still composes at Medium and Low. Read where it is drawn, a second would compose the countdown alone.
- **Every row of the day's times is composed again when the opening ends** (`Modifier.arrives` reads "arriving" while
  composing, so that the rows carry no layer afterwards): one frame's work as the opening comes to rest, 18 rows.
  Reading it in the layer would keep a layer on every row for good; left.
- **`CloudLayer` (ui/today/CloudLayer.kt) is called from nowhere** since 0.22; `CloudAtlas`, `CloudPainter` and
  `CloudField` are still the widgets'. The composable itself can go (the renderer's file).
- **A start-up profile** (R8 orders the DEX file's classes by the start) and a **generated** baseline profile
  (Macrobenchmark on an emulator in CI, instead of rules written by hand): both need a device run; the hand-written
  rules name whole packages, which compiles more than is strictly hot (more compiled code on the phone; not measured).
- **What follows the settings at every start** (the alarms armed again, the status notification and the widgets
  rebuilt, the watch sent the times) runs 0.3 to 0.5 s after the start on background threads, while the opening
  plays. On a phone with four slow cores it competes with the first frames. Holding it until the first screen is up
  would be invisible, but three widget tests wait a fixed 1.5 s for that first rebuild (`WidgetsChangeTest`,
  `WidgetsTest`, `WidgetsSleepTest`), so it was left for a pass that can also run the emulator.
- **The Galaxy Watch page** reads two small preference files on the main thread as it opens (`WatchSetup`,
  `StudioRepository`): a page seldom opened; `fix/033-screens` was in those files.
- **Settings → Widgets** asks Android for the widgets placed (`AppWidgetManager`, a call to another process) while
  the page is first composed, and whether the launcher can place one at every composition of the page: small, and the
  widget editor's redesign (`design/033-wedit`) is in that page; moving the first off the main thread would show the
  page a frame without its placed widgets (visible), so it was left.
- **The month's timetable's scroll lock** (`RecompositionLocksTest` part 3) counted 0 rows on a scroll on its tall test
  screen (the whole month already composed): it holds nothing until it runs on a shorter screen.
- `release/033` was merged into this branch (30 November, evening; `smooth.sh`: the renderer's High drag block and this
  branch's profile round both kept, the drag first).

