# The phone's pages, offline and start-up (0.33, 30 November 2026; a helper on `fix/033-screens`)

**The owner** (30 November 2026): "the next update totally focused on optimization and bug finding ... I don't want to
see any changes ... the most thorough bug hunt yet ... this app must be able to work fully offline."

**This helper's part**: every phone page except the home screen and the sky (Settings and its pages, Location with its
search, map and country lists, Qibla, the Adhan tab and the sound library, the month's timetable, the Moon page, the
du'a page, the welcome, the Galaxy Watch page and Minhad Studio, the privacy page, What's new), the app's start-up and
its navigation, and every use of the network in the phone app.

How: reading the code of each page, its ViewModel and the data layer under it (no phone or emulator in this session:
no KVM), with the 0.32 bug hunt's notes (`docs/BUGS_032_PHONE.md`) as the list of what was already looked at; each
candidate checked in the code, and where a test can hold it, a test written first and seen to fail.

Nothing here changes a prayer time, a picture, a word or a layout. Every figure of `docs/PRAYER_ACCURACY.md` is untouched.

## Fixed

1. **Two quick taps acted twice** (`MainActivity`, the navigation). A page that is left stays on screen while it
   slides out (a third of a second), and a second tap that landed on it acted again: Back tapped twice on a page
   opened over Settings left Settings too (seen in the test: Settings → About Minhad → Privacy policy, Back twice →
   Today instead of About); from a page opened from Today (the Moon, the du'a page, the timetable) the second Back
   popped Today itself and left an **empty screen**; a row tapped twice (a prayer's alert, Galaxy Watch, Privacy
   policy) opened its page twice, so the first Back seemed to do nothing; "Save" on the location page tapped twice
   could close the page under it. Now a page acts on the navigation only while it is the page on top
   (`NavBackStackEntry.ifTop`): the second tap finds it already leaving and does nothing; taps on the page coming in
   are unaffected, and the system's back gesture is Android's own as before. `DoubleTapNavigationTest` (the real app
   in Robolectric, the two taps delivered before any frame): **fails without the fix** (run on the unfixed code:
   "two taps on Back left About Minhad (Settings) as well"), passes with it.
2. **A compass with only a magnetometer said "Starting the compass" for ever** (`shared/CompassSensor`; 0.32's
   "found, not fixed"). A heading needs the rotation-vector sensor or a magnetometer with an accelerometer; with the
   magnetometer alone the Qibla page and Find the Moon were told a compass was there and waited for a reading that
   never came. They now say there is no compass, as on a phone without one. Every other set of sensors is as before
   (the watch's Qibla uses the same class: also as before except on such hardware). `CompassAvailabilityTest`.
3. **The satellite map offline** (`ui/location/TileMap.kt`):
   - **It redrew itself several times a second for as long as it stayed open** without a network: each of the six
     tile workers redrew the map after every failed tile (every 400 ms), and each redraw asked for the same tiles
     again. A failed tile changes nothing on screen, so only a tile that came redraws it now. The tiles are still
     tried again (every 4 s, while a map is on screen: a timer does what the redraws did), so when the network comes
     back they arrive without the map being touched; with no map on screen nothing is tried.
   - **A tile kept on the phone from more than 30 days ago was not shown offline** (the map was dark there instead).
     Kept tiles are used without the network for 30 days, as before; past that, a fresh one is fetched as before, and
     only when it cannot be had is the old one shown (the note "The map needs the internet" stays up then).
   `TileCacheOfflineTest` (the network a stand-in: an old tile shown offline and the note up; no redraw while tiles
   fail; the wanted tile arriving by itself once "online"; nothing fetched with no map on screen). It needs the new
   test hooks (`TileCache.fetcher`, `fileFor`, `shown`), so it cannot run on the unfixed code; on that code the old
   tile was never read past 30 days and every failure bumped `version` (by reading).

4. **Save tapped twice on a new alarm made two alarms** (`ui/adhan/AlarmScreen.kt`). A new alarm has no number
   until it is saved, so each tap saved the draft as a new alarm before the page had gone, and both rang. Save acts
   once now. `AlarmDoubleSaveTest` (the editor opened as the app opens it, Save delivered twice before any frame):
   **fails without the fix**, passes with it (see "Tests").
5. **The map's "my location" button did nothing without Google Play services** (`LocationViewModel.lastPosition`),
   or when Google's service had no last position (after a restart): 0.32 fixed "Use my current location" for such
   phones, not this button. It now takes Android's own last-known position, else the last automatic fix Minhad saved;
   without the location permission the button is not shown, as before. Nothing new is asked of the GPS. Google's answer
   is also given 3 s at most (it waited without limit). `MapMyLocationTest` (Robolectric has no Play services, as such
   phones): before the fix it returned nothing.
6. **The location page went back to its first list when Android rebuilt the screen** (a language changed in Android's
   settings while it was open, or the app ended in the background; 0.32's "found, not fixed"). Its steps are now
   saved as text (`LocSteps`) and brought back: from the world list when it is loaded (always, after a rebuilt screen),
   up to the step before one that names its places when it is not yet (after the app was ended), and the confirmation
   only while its place is there. `LocationStepsRestoreTest` (every kind of step through its text and back, the three
   cases of bringing back, and the page itself through a save and restore of its state).
   Also on this page: **two quick taps on a place, on "Use these coordinates" or on the map's button pushed the
   confirmation twice**, and Back then left the second one "Finding the place's name…" for ever (the place had been
   let go with the first). The same step is never pushed twice in a row now. Same test: "Use these coordinates"
   delivered twice before any frame, then one Back is back on the search.
7. **Importing voices asked for the file's name on the main thread** (`AdhanViewModel.importVoice`): a call to the app
   that holds the file (a cloud drive's, maybe), which can take a while. Off the main thread now; the same name.
8. **Allowing the location on the welcome page could stop the first fix half way** (`SettingsViewModel`): the fix
   was looked for in the page's own scope, and the welcome is left within seconds of allowing the location (Settings'
   "Refresh location" too, if the page was left); the home screen then started a new one from nothing, a wait of up to
   25 s more. It now runs in the app's scope, as the location page's "Use my current location" already did. (By
   reading; no test can hold Google's location service here.)
9. **A full Adhan sent to the watch and cut short was kept by the watch as whole, and never sent again**
   (`data/WatchSoundSender.kt`; found by the watch's helper). The stream to the watch was closed however the copy
   ended, and closing it is what tells the watch the file is complete: a send stopped by its 120 s limit, or by an
   error part way, ended the file there; the watch stored the part, reported having the sound, and the phone (which
   sends only what a watch lacks) never sent it again, so that Adhan stopped part way at the prayer. Now (a) the stream
   is closed only after every byte has gone; cut short, the channel is closed with an error code instead and the
   stream is left unended; (b) each send is remembered on the phone ("noor_watch_sounds") from before its first byte
   until it has gone whole, and a remembered send is made again at the next sync (Minhad's start, a change of the
   alert settings, the Adhan tab) whatever the watch reports; the new whole file replaces the part on the watch (the
   watch keeps one file per sound). `WatchSoundTransferTest` (whole: every byte and the end; an error part way and
   the limit passed: no end, the channel closed; a remembered send is sent again although the watch reports the sound,
   per watch, and kept across a restart). By reading and that test: the Data Layer itself cannot run here.
   **Watch side, for fix/033-wear** (not changed here): the watch reads until the stream ends and cannot tell a closed
   channel from an ended file. Two ways it could refuse a part by itself: register a `ChannelClient.ChannelCallback`
   and, for `onChannelClosed`/`onInputClosed` with a non-zero `appSpecificErrorCode` (the phone now closes with 1), or
   any close reason other than a normal close, delete the `.part` instead of renaming it; and for Ogg files (every
   bundled Adhan), keep the file only if its last Ogg page has the end-of-stream flag (byte 5 of the page header,
   `0x04`). With (b) above the phone repairs it either way, at the next sync.

## Optimisations (no visible change)

10. **The eight weeks of times were worked out four times over at every start and every change of a setting**
   (`NoorApplication`): the alerts' follower, the countdown notification's, the widgets' and the watch's each called
   `WearSync.configFor` itself (58 days of the solar-position algorithm, or an official table's window), and the
   Studio page once more. The alerts', notification's and widgets' followers, Minhad Studio, `alertConfig()` (asked
   by every alert and every re-arming) and "Sync now" now take `DailyConfig`'s one result, which the pages already
   used: exactly `configFor(s, 0L, tables)` (its key is the settings, the timetables' version, the place's zone and
   date), stamped with the moment where the moment was used (`configFor(s, now)` differs from `configFor(s, 0L)` only
   in `updatedAtEpochMs`). `DailyConfigShareTest` checks the shared result equals `configFor` for five places and
   setting sets (official Dubai, Abu Dhabi Hanafi with a Hijri day, London with an offset and Arabic digits, a point
   chosen by hand, automatic), and that the stamped copy equals `configFor(s, now)`. Measured (desktop JVM, not a
   phone): see "Measured" below. Left as they were, in other helpers' files: `StatusNotification.refresh` and
   `Widgets` still call `configFor(s, now)` themselves (each could take `DailyConfig.get(s, tables)?.copy(updatedAtEpochMs = now)`).
11. **Naming a place waited for the English and the Arabic name in turn** (`WorldStore.pinned`, the map and typed
   coordinates; `LocationRepository.describe`, automatic location): each asks the phone's geocoder with a limit of 6 s
   (8 s), so offline or on a slow network the confirmation, or the new place on the home screen, could wait twice
   that. Both are asked at once now: the same two answers, used the same way, in at most one wait. (By reading: the
   two calls are independent and their results are combined exactly as before; no test can stand in for Android's
   geocoder here.)

## Offline: every use of the network in the phone app

Found by searching the phone app, `alerts` and `shared` for addresses, `HttpURLConnection`, `URL(`, `Geocoder`,
OkHttp, downloadable fonts, Play services and outside links. There are five; everything else in the app (prayer times,
alerts and the Adhan, the countdown notification, widgets, the home sky and its pictures, Qibla, the Moon, du'a times,
the calendar and timetable, the offline world list of places and its search, the time-zone map, the gazetteer, the
sound library, Minhad Studio) is bundled and works with no network at all.

| What | Where | Offline |
|---|---|---|
| Satellite and street map tiles (Esri) | Location → Map, the confirmation's picture | Tiles seen in the last 30 days come from the phone; older kept ones now too; elsewhere the map's dark ground and the note "The map needs the internet". The pin, the search over the map (offline list) and choosing a point all work. Fixed above: no more redraw storm. |
| Online place search (the phone's geocoder; Photon on phones without one) | Location's search box | The offline list's results come at once as before; "Searching online…" shows until the geocoder gives up (at most 8 s, on a background thread), then nothing more. Coordinates and map links are read offline. |
| Naming a point (the phone's geocoder) | the map, coordinates, automatic location | Named from the offline world list / gazetteer, else by its coordinates; the country (which chooses the authority) from the offline time-zone map. Now one wait instead of two. |
| MUIS timetable refresh (data.gov.sg) | Singapore only, at most once a week | The bundled table is used; a failed check is not retried for a week (left: retrying sooner needs a choice about the privacy policy's "at most once a week"). |
| Google's location service (fused) | automatic location | GPS needs no network (Android's own service is asked without Play services, 0.32); a network-only fix may not come offline, and the home screen then keeps the last place. |

The Galaxy Watch link (Wear OS Data Layer) uses Bluetooth, not the internet. No page opens a web page (0.32's
`NoOutsideLinksTest`); the Galaxy Watch page's Play Store button opens the store app (not a network call by Minhad).

## Looked at and found fine

- Start-up (`NoorApplication.onCreate`, `MainActivity.onCreate`): the parts are plain objects (no disk read in their
  constructors); the first settings read, the notification channels, the preference files, the sky's tables and the
  location worker are already off the main thread; the launch screen waits for the settings only. The big assets
  (`world.bin` 9 MB, `tzmap.bin` 2 MB) are read once, on `Dispatchers.IO`, only when the location pages or naming need
  them, kept behind a soft reference; `gazetteer.bin` once, on IO; official timetables once each, cached.
- Main-thread work on the pages: Settings' "basis" line computes one day of times in composition (a few ms; moving it
  would leave the line empty for a frame); the privacy page reads its small asset in composition (once per language);
  the country list is sorted once. None worth a visible risk.
- ViewModels: the location search cancels the search before it, and only the place asked for last is resolved; the
  Adhan tab's loops sleep until the next event (a prayer, an alarm, midnight), and its previews stop when their page is
  left; the timetable, du'a, Watch and Studio flows stop 5 s after their page goes; the compass is registered only
  while the Qibla page or Find the Moon is on screen and on a thread of its own.
- Permissions: refused, and refused for good (Android's page for the app is opened instead), on the location page,
  Settings and the welcome (0.18, 0.32).
- Rotation and dark/light: the activity handles them itself (no rebuild), so no page loses its place.

## Found, not fixed (for the owner or a later pass)

- **The Qibla page redraws its whole page with every compass reading** (up to 50 a second). Smooth on the emulator in
  0.32; on a slow phone it could cost frames. Moving the reading into the dial's drawing only is a larger change than
  this pass should make without a phone to measure on (`smooth.yml` does not cover the Qibla page).
- **"Rises tomorrow" for a moonrise two days away** (Find the Moon, a few minutes a month just before midnight): needs a
  new string ("Rises on Friday"), a wording choice.
- **The MUIS refresh is not retried for a week after a failed check** (above).
- **"Import" tapped twice on My sounds opens Android's file picker twice** (the second over the first); and two quick
  taps on the welcome's first button can open the location question before its page is read. Small; each needs a
  guard of its own.
- **The Galaxy Watch page logs a warning with its stack every 15 s on a phone without Google Play services** (only
  while the page is open; nothing on screen). Harmless; could be logged once.
- **Settings → Home scenery decodes its six pictures on the main thread** as the page opens (small WebP files: a few
  milliseconds each on a slow phone). Could be decoded beforehand off the main thread.
- For the lead (other helpers' files): `StatusNotification.refresh` and `Widgets` still work out the eight weeks
  themselves (item 10); and four drawables are unused (`scenery_dunes`, `scenery_hills`, `scenery_mountains`,
  `scenery_sea`, 65 KB; the release's resource shrinking should already drop them).

## What was tested, and what was not

Phone unit and Robolectric tests, on this branch, through the machine-wide Gradle lock (`:app:testDebugUnitTest`
with `--tests` filters; the full suite was not run here, to leave the machine to the other helpers):

- Run 1 (with every fix of items 1-3, 6-8, 10-11): 24 classes, 28 tests, **all passed**: `DoubleTapNavigationTest`,
  `TileCacheOfflineTest`, `CompassAvailabilityTest`, `DailyConfigShareTest`, `MapMyLocationTest`,
  `LocationStepsRestoreTest` (new) and `TabReselectTest`, `MainFlowTest`, `AdhanMigrationTest`, every test in
  `ui/location` (`LocationFlowTest`, `LocationSmallScreenTest`, `LocationWideScreenTest`, `TileMapTest`,
  `OnlineDuplicateTest`, `PlaceTextTest`), in `data` (`WearSyncTest`, `WatchSoundSenderTest`, `CountryNamesTest`) and in
  `ui/watch` (Studio and Galaxy Watch page renders, `NoWebLinksTest`).
- Run 2 (items 4, 5, 9 and the location page's double tap): 12 classes, 21 tests, **all passed**:
  `AlarmDoubleSaveTest`, `MapMyLocationTest`, `LocationStepsRestoreTest`, `WatchSoundTransferTest` (new),
  `WatchSoundSenderTest`, `AlarmsDesignTest`, `StatusNotificationTest`, `WidgetsChangeTest`, `NoOutsideLinksTest`,
  and every test in `ui/adhan`.
- **Seen to fail on the code before the fix**: `DoubleTapNavigationTest` ("two taps on Back left About Minhad
  (Settings) as well"), `AlarmDoubleSaveTest` ("expected 1 alarm but was 2"), `MapMyLocationTest` ("the saved fix was
  not used"), `LocationStepsRestoreTest`'s double tap ("a second confirmation was left after Back"). The others need
  hooks the fix adds (`TileCacheOfflineTest`, `WatchSoundTransferTest`) or test a rule directly
  (`CompassAvailabilityTest`).
- Measured (`DailyConfigShareTest`, a desktop JVM, London's 58 calculated days): three followers each working the
  weeks out, 108.5 ms; sharing one result, 34.0 ms (one calculation; the other two are kept). On a slow phone the
  share is the same, the milliseconds larger: about two thirds of that work saved at every start and every change of
  a setting, and every alert's own calculation saved when the result is kept.

**Not tested**: anything on a phone or a watch (no emulator in this session: no KVM). Robolectric renders and unit
tests are not device tests. Not run here: the release builds (`:app:assembleRelease`, R8), the full unit-test suite,
`smooth.yml`. The geocoder's parallel naming (item 11), the location fix's scope (item 8) and the Data Layer itself
(item 9's channel) were changed by reading only.
