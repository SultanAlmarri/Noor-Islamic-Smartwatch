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

MEASURED_SECTION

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
   PROFILE_NUMBERS
8. **Classes of Java and of the prayer engine the Compose compiler may take as stable** (`app/compose-stability.conf`:
   `java.time`'s dates and moments, `GeoPoint`, `HijriDate`, a place of the offline list). The compiler cannot see into
   them, so it compared them by identity: a date worked out again, or a place found again by the next search, made its
   row be composed again although it showed the same. Each is immutable with every field in its `equals`.
9. `-PcomposeReports=1` writes the Compose compiler's own account of the app (`app/build/compose_compiler`): what it
   takes as stable, what it can skip. (Strong skipping is on: Kotlin 2.1.21.) COMPOSE_REPORT_NUMBERS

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
    recomposition of the location page (twice for each letter typed in the search): kept for the settings in force.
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

### Memory

16. The cloud pictures of item 5 (7 MB) are no longer held by an app that draws no cloud widget.
17. **The map's tiles are let go when Android runs short of memory** with Minhad in the background
    (`onTrimMemory`, `TRIM_MEMORY_BACKGROUND`): up to a sixth of the app's memory (24 to 96 MB once the map has been
    used). They are on the disk; a map still open reads them again when Minhad comes back.

### Measuring

18. `app/src/test/java/com/noor/app/perf`: `Compositions` (every composable that runs, by the Compose compiler's own
    marker), `MainThreadFiles` (every file the main thread touches, with the app's code that asked), and the tests
    that lock what they count: `ColdStartMainThreadTest`, `RecompositionLocksTest` (a second on the home screen composes
    the countdown and nothing of the day's times, the date bar, the place, the tab bar or the frame; a tab opened again
    composes its page once or twice and never at rest; a scrolled list composes the rows that come into sight and
    none at rest), `SearchTypingTest` (a letter typed: one search, off the main thread; a letter that changes nothing in
    what is found composes no row; three letters before a frame: one search), and `AppWalkPerfTest`, which asserts
    nothing and writes the numbers above (`app/build/perf/walk.txt`).
19. `tools/perf/same_pictures.py <before> <after>`: are two folders of rendered pictures the same, pixel by pixel.
20. `tools/devicetest/smooth.sh`: five cold starts a round with their median; each tab's first opening after a cold
    start; the timetable, the sound library and the location page opened by themselves and scrolled; a place typed
    into the search letter by letter; and one more round with the baseline profile compiled (`p_...`), since
    `adb install` leaves the app interpreted, which is the first day of an APK installed by hand and not what a phone
    has from Google Play or from the second day on. The bench build now opens a page directly, as the debug build does
    (`BuildConfig.TEST_ROUTES`; false in the release build). Not run here: no emulator.

LOOKED_SECTION
