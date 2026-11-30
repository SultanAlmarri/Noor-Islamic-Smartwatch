# The watch app in 0.33: battery, smoothness, size and a further bug hunt (30 November 2026, branch `fix/033-wear`)

**The owner** (30 November 2026): "the next update totally focused on optimization and bug finding ... I don't want to
see any changes ... using almost no battery life ... the most thorough bug hunt yet." This is the watch's part
(`wear/`, with what it uses from `face/` and `core/prayer`). 0.32's watch bug hunt (docs/BUGS_032_WATCH.md) was not
repeated. **Nothing here has been run on a watch**: this cloud session has no watch and no emulator (no KVM). What
was checked is said with each item: unit tests on the JVM and in Robolectric, and the release build with Google's
face validator.

## Bugs found and mended

1. **The Minhad Studio face froze its figures when the clock went back.** The face builds a snapshot of what it
   shows (the time in figures, the date, the next prayer, the countdown) and kept it until the end of its minute
   (`validUntil`). With the clock set back (by hand, or corrected by the network after a restart with a wrong clock)
   that minute was still ahead: an hour set back left the figures frozen at the old time for an hour while the hands
   (read from each frame) moved on. After a change of time zone (a flight) the figures kept the old zone's hour for up
   to a minute. Mend: the snapshot is also built again when the clock is earlier than the moment it was built for, or
   the zone changed (`StudioSnapshot.stale`, `wear/.../studio/StudioFaceService.kt`). Test:
   `Wear033Test.theFacesFiguresFollowTheClockBackAndAcrossZones` (the 0.32 rule keeps the 2:00 snapshot at 1:00; the
   new one builds "1:00"; London's hour after a zone change).
2. **The watch app came back from sleep with an old time.** Every screen's clock (the time at the top, the home
   screen's countdown, the Studio page's preview, the day for the calendar and the tasbih totals) ran its own loop of
   `delay`s, which count the system's uptime. Uptime stops while the watch sleeps, so after the screen had been off
   and the app came back, the clock at the top showed the time it went to sleep at for up to a minute (the countdown
   for up to a second), and the calendar's "today" for up to a minute (half a minute) after midnight. Mend: one helper,
   `ticking` (`wear/.../ui/Components.kt`), reads the clock again the moment the screen is started and then at each
   boundary of the clock (second or minute), and does not run while the app is not shown. (The calendar's day was
   looked at every 30 s; it is now looked at on each minute's boundary, which is where midnight is.) Not held by a
   unit test (Robolectric does not sleep); the screens' existing tests pass with it.

## Optimisations (no visible change)

| What | Gain | Why it cannot be seen |
|---|---|---|
| `WatchConfig.day` keeps the days it has worked out (`core/prayer`) | 600 minutes' schedules (what the face, always-on included, and the home screen ask for in 10 hours): 625 ms worked out afresh, 1 ms from the kept days, on this computer's JVM (a watch's CPU is several times slower): three days of the solar engine no longer run every minute | A day is a pure function of the configuration and the date; the kept day is the same object. `WatchConfigDaysTest` compares kept and fresh days for six places through all of 2026, and the schedule minute by minute through both changes of clock and midnight. |
| The Studio face listens to the battery only when its design shows it | no rebuild and extra frame (always-on included) at each percent lost, for faces without a battery figure | The battery figure is drawn only by the battery element. |
| Samsung Health's numbers on the Studio face read without compiling a pattern on every frame | two regex compilations and a few strings per frame (each second on a face with seconds) | `Wear033Test.complicationNumbersReadAsBefore`: 0.32's function and the new one agree on 5 000 strings. |
| The watch's configuration flow emits only when it changed (`distinctUntilChanged`) | no redraw of the face and screens when something else in the store is written | Equal configurations draw the same. |
| The default watch face is carried once (`default_watchface.apk`), not also as `faces/horizon_gold.apk` | release APK 11 426 715 → 11 309 244 bytes (−117 471); 123 393 bytes less on the watch | The same bytes, read from the other name (`FacePush.Catalogue.assetOf`); `Wear033AssetsTest` opens every face and checks no file is carried twice. |
| The screens' clocks stop while the app is not shown | no wake-up every second in the background | See bug 2. |
| The home screen reads the second only in the countdown and the ring (`HeroCountdown`, `HomeRing`); the rest of the page and its list follow the minute; the ring is drawn in a layer of its own | the page and its list composed once a minute instead of every second; the sky no longer drawn again with each step of the ring | The same composables with the same values: the day's state, the sky, "Now" and the rows gone by change only at the minute (prayer times are whole minutes); the existing screenshot tests draw the same screens. |
| Heart rate and steps on the Studio face laid out in two arrays kept by the renderer (`face/.../FaceRenderer.kt`, `metric`) | two arrays less per element per frame | The same numbers in the same order. |
| The watch's first Android level (whether Minhad Studio's face can run) read once and kept | a `getprop` process no longer started each time the app's process starts (every tile, complication, alarm and face start) | The number never changes on a watch. |

## Looked at and found fine

- **The Studio face's frames.** Interactive: once a second only when the design shows seconds, every 15 s otherwise
  (frames line up with the clock, so the minute changes on time); always-on: once a minute, as the system decides.
  Always-on draws no background, no progress arcs and no seconds, outlines large figures, dims by 0.72 and walks the
  pixel shift. Per frame the renderer allocates almost nothing (paints, paths and shaders are made once; the seconds'
  figures are made once per face); the snapshot of words and figures is built once a minute. Kept as it is: the 15 s
  interactive step (at 60 s the prayer ring's head would move in visible steps of up to ~5° on short intervals).
  Not done: a bitmap cache of the face's still parts. On a hardware canvas the bitmap would be drawn by software and
  scaled back in, and its antialiasing would not be the same pixels; the GPU draws these few shapes cheaply anyway.
- **Tiles and complications.** Both tiles carry two days of entries and ask to be refreshed every 6 h; the next-prayer
  complication two days of entries (refresh every 6 h only to extend them), the Hijri date three midnights, the tasbih
  count a reset at midnight and no schedule, the Qibla none (refreshed when the place changes, 0.32's mend). Countdowns
  are drawn by the watch face itself (no update per minute from the app).
- **Alerts on the watch**: exact alarms (`setExactAndAllowWhileIdle`) only for the alerts the user turned on, re-armed
  after a restart, a change of clock or zone, and an update (`alerts` module's receiver). No periodic alarm.
- **Sensors**: the Qibla compass is collected with the screen's lifecycle (`collectAsStateWithLifecycle`): the
  sensors stop when the screen goes; the screen is kept on for at most 3 minutes.
- **Location (0.32's GPS fallback)**: at most 15 s balanced + 45 s GPS (each with 5 s of slack), cancelled when the
  page goes away; asked only on "Use my location". The last-known position it falls back to was the one wait without
  a limit: now 5 s (a fault of Google's location service would have left "Finding your location…" on screen for good).
- **Data Layer**: the watch reads the phone's item when the app opens and when the phone publishes (the listener
  service); it reports to the phone when something changed. "Sync now" polls for 8 s at most. No periodic sync.
- **Wakelocks and foreground services**: none of the watch app's own; the Adhan's playback service is the `alerts`
  module's, running only while it plays.
- **Midnight, daylight saving, zones**: the home screen's state follows the minute; the tiles' and complications'
  timelines are built with the zone's rules; `WatchConfigDaysTest` runs London's schedule minute by minute across both
  changes of clock.
- **The pushed WFF faces** (`tools/watchface`): always-on hides the backgrounds, the dunes and the ring's head and dims
  the rest; the time stays lit (as every face does). Not changed (it would be visible).

## Not tested

- Nothing was run on a watch or an emulator (none in this session). Battery and frame times were not measured on a
  device: the gains above are counted (work no longer done) or measured on this computer's JVM, not in milliamperes.
  `smooth.yml` measures the phone only; there is no watch workflow that measures frames.
- The clocks after sleep (bug 2) are reasoned from how Android's `delay` counts time and Wear OS stops the app's
  screen, not seen on a watch.
- Samsung Health's complications on the Studio face (as in 0.32: no emulator has Samsung Health).

## For the owner or the lead

- **A sound from the phone cut short is kept as if whole** (phone side, `app/.../data/WatchSoundSender.kt`). When
  sending a full Adhan takes longer than its 120 s limit (a slow Bluetooth link), the phone's `use { }` closes the
  output stream normally as the timeout unwinds, so the watch reads an ordinary end of file, stores the part it got as
  the sound, and reports it present: the phone never sends it again, and that Adhan stops part way on the watch. The
  watch cannot tell (no length is sent). A phone-side mend: on failure close the channel before the stream (or send
  the length in the channel's path and let the watch check it). Not changed here: it is the phone's file and changes
  the conversation between the two.
- **Size candidates** (watch APK 11.4 MB in 0.32; not done here):
  - `assets/faces/original.apk`, 1.73 MB compressed: the frozen v1.3.2 face packaged for Watch Face Push. Its
    `watchface.xml` is 1 MB (26 KB compressed) and it carries ten fonts twice (`t08_v7` and `t08i_v7`, 309 KB each, and
    so on). The resources come from `legacy/` and must not change: left as it is.
  - `resources.arsc`, 632 KB stored: the libraries' strings in about ninety languages. Keeping only English and
    Arabic (`androidResources.localeFilters`) would save several hundred KB, but on a watch set to another language the
    libraries' few words (system dialogs of Play services, accessibility labels) would then be English, and the
    system's per-app language list would offer two languages instead of ninety (it offers ninety today, though Minhad
    speaks two). A visible change: the owner's decision.
  - The four IBM Plex Sans Arabic weights and Reem Kufi (1.1 MB of fonts, 474 KB compressed) are all used; subsetting
    them is the size helper's (shared with the phone).
  - `classes.dex`, 3.76 MB stored (R8 on): libraries. The largest packages: DataStore's preferences with the protobuf
    it carries inside (`androidx.datastore.preferences`, 239 KB, and `androidx.datastore`, 119 KB), ProtoLayout for
    the tiles (190 KB), Play services (330 KB). Moving the watch's three small stores to SharedPreferences would save
    perhaps 350 KB of code, but every installed watch's settings would have to be carried over: a risk for little; not
    done.
  - `studio_preview.png` (73 KB) and `face_dunes.png` (17 KB) are already optimally compressed (PIL's optimiser gains
    nothing).
- The tasbih day on the Minhad tile with a city in another time zone (0.32's list) is still as it was.

## Tests run (cloud session, JDK 17, 30 November 2026)

- `:wear:testDebugUnitTest`: **61 tests in 22 classes, all passed**, none skipped (0.32: 55 in 19). New: `Wear033Test`
  (4: the face's snapshot after the clock goes back and across zones, the battery only when shown, 0.32's and 0.33's
  reading of complication numbers agree on 5 000 strings, the default face's asset), `Wear033AssetsTest` (every face
  of the catalogue opens from the built app's assets; no file carried twice). The screens' tests (`WearScreensTest`,
  `WearScreenshotTest`, `Bugs032ScreensTest`, `StudioWearTest`, `StudioHealthWearTest`) pass with the home screen's
  new structure and the clocks' helper; these are Robolectric software renders, not a watch.
- `:core:prayer:test` for the classes touched or depending on it: `WatchConfigDaysTest` (3, new), `WatchConfigTest`,
  `FaceDesignTest`, `AlertPlannerTest`: 40 tests, all passed. (The whole of `:core:prayer:test` was left to the lead's
  full run; nothing in the engine itself was changed.)
- `:wear:assembleRelease`: built; `buildPushedFace` packaged the original face and the 15 generated ones and Google's
  validator passed all 16. The APK holds 15 faces in `assets/faces/` and the default as `default_watchface.apk`.
