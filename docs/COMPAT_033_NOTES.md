# 0.33: every Android phone, every Wear OS watch (COMPAT)

The owner, 30 November 2026: "I want it to work for all types of phones" and "all types of watches". This is the
audit of the Android phone app (`app`, Android 8.0 to 16) and the Wear OS app (`wear`, Wear OS 4 to 6) for devices that
are not the owner's Samsung phone and Galaxy Watch 5 Pro. (iPhone and Apple Watch are a separate project.)

**Nothing here was run on a real phone or watch.** The evidence is: reading the code, the manifests and the released
0.32.0 APKs (`aapt2 dump badging`, `zipalign`, `readelf`), Android's own lint (`NewApi` and the rest) on all five
modules, and Robolectric tests, which run the apps' real code against each Android version's real classes but have no
maker's changes to Android, no real GPU, no real radio or sensor. Where the table below says "works", read "nothing
found that would stop it, by these means".

Rule of the release: no visible change on a device where it works today. Every fix below changes only what was broken
on some other kind of device; what would be visible everywhere is under "Proposals for the owner".

## Bugs found and fixed

### 1. The watch app could be refused by a watch that lacks Wear OS's "wear-sdk" library

- **Symptom**: Android does not install an app whose manifest requires a system library the device lacks
  (`INSTALL_FAILED_MISSING_SHARED_LIBRARY`), and Google Play does not offer it. The released 0.32.0 watch APK says
  `uses-library:'wear-sdk'` (required), where every other library is `uses-library-not-required`.
- **Cause**: `androidx.wear.watchfacepush:1.0.0` declares `<uses-library android:name="wear-sdk"
  android:required="true"/>`, and that was merged into the app's manifest. Watch Face Push is only used on Wear OS 6
  (`FacePush.systemSlots` returns null below API 36), and every other androidx.wear library (Compose, tiles,
  complications, remote interactions) declares the same library optional. Whether every Wear OS 4 and 5 watch of every
  maker ships that library is not something this project has ever checked (the watch app has only run on the owner's
  watch and a Wear OS 6 emulator), so the app must not depend on it to install.
- **Fix**: `wear/src/main/AndroidManifest.xml` declares it `android:required="false"` (`tools:replace`). Where the
  library is there it is loaded exactly as before.
- **Test**: `wear` `EveryWatchTest` reads the built (merged) manifest: `wear-sdk` is declared and optional, and no
  library is required. Fails on 0.32's manifest.

### 2. Google Play would hide both apps from devices without location hardware (and the phone app from devices without a touchscreen)

- **Symptom**: `aapt2 dump badging` of the released 0.32.0 APKs: `uses-feature: name='android.hardware.location'` with
  `uses-implied-feature ... reason='requested android.permission.ACCESS_COARSE_LOCATION permission, and requested
  android.permission.ACCESS_FINE_LOCATION permission'`, on phone and watch. Google Play filters on it: a tablet or
  watch that reports no location hardware is not offered the app, though Minhad works there with a city chosen by
  hand (or, on the watch, the phone's position). Every app is also assumed to need a touchscreen unless it says
  otherwise: a Chromebook with a mouse and no touchscreen is not offered the phone app.
- **Fix**: both manifests now declare `android.hardware.location`, `.location.gps`, `.location.network` and
  `android.hardware.sensor.compass` with `required="false"`; the phone also `android.hardware.touchscreen` and
  `android.hardware.sensor.accelerometer`. Nothing else in either app implies a feature (no camera, microphone,
  Bluetooth, telephony or Wi-Fi permission). The watch still requires `android.hardware.type.watch`, as it must.
- **Test**: `app` `DeviceKindsTest` and `wear` `EveryWatchTest` read the built manifest: each of those is declared and
  not required, nothing is required on the phone, only "watch" on the watch; and if a permission that implies a
  feature is ever added (camera, microphone, Bluetooth, telephony, Wi-Fi, body sensors) the test fails until the
  feature is declared optional.

### 3. A phone without Google Play services: "Use my location" asked too little of Android itself

- **Symptom** (Huawei since 2019, phones sold in China, phones with Google removed): 0.32 added a fall-back to
  Android's own location service, but (a) it asked for a fresh position on Android 11 and later only: on Android 8 to
  10 (Huawei's P40 and Mate 30 run Android 10) it took whatever position Android happened to remember, or nothing;
  (b) it asked one provider only, GPS first: indoors GPS used up the 20 seconds and the answer was again only a
  remembered position.
- **Fix**: `shared/.../location/PlatformLocation.kt` (new, used by phone and watch): every provider that is on is
  asked at once (GPS with the precise permission, the network, Android 12's own fused provider) and the first answer
  is used; with the precise permission a rough first answer waits 5 seconds for a sharper one; on Android 8 to 10 a
  single update is asked for (androidx `LocationManagerCompat.getCurrentLocation`); then the newest remembered
  position. One fix on demand, no tracking, as before. `LocationRepository.refresh` and the map's "my location"
  (`LocationViewModel.lastPosition`, which had no fall-back at all) use it.
- **Test**: `app` `PlatformLocationTest` (Android 14) and `PlatformLocationAndroid10Test` (Android 10): the network's
  answer while GPS is silent, the sharper fix preferred, the rough one after the wait, the remembered one, nothing
  when location is off, without waiting. `NoPlayServicesTest`: `LocationRepository.refresh()` on an Android without
  Play services returns the network's position as it comes (0.32 took over 20 seconds: the test's time limit fails).

### 4. A watch without Google Play services found its place only by luck

- **Symptom**: `WatchLocation.platform()` looked only for a position Android remembered from the last hour.
- **Fix**: on a watch without Play services a fresh position is asked of Android's providers
  (`PlatformLocation.current`), then the remembered one. On a watch with Play services nothing changes: Google's
  provider is asked as before, and after it only a remembered position, as before (no extra waiting).
- **Test**: `wear` `EveryWatchTest`: with only a two-hour-old remembered position, "Use my location" waits for and
  returns the fresh GPS fix, named offline.

### 5. Without Google Play services, every Wear OS and location call still went into Google's library

- **Symptom**: at each start, each change of a setting and every 15 seconds on the Watch page the app called Google's
  Wear OS client; each call failed and was caught. Google's library answers a failed connection on a phone without
  Play services by posting its own notification about them ("... won't run without Google Play services ..."): this is
  its documented behaviour for apps that call it without checking; it was **not** observed here (Robolectric does not
  reproduce it), so it is a risk removed, not a seen bug.
- **Fix**: `PlayServices.available(context)` (phone: `app/.../data/PlayServices.kt`; watch:
  `wear/.../data/PlayServices.kt`), Google's own check (`GoogleApiAvailabilityLight`), kept for a minute, is asked
  before every use: `WearSync` (push, status), `WatchSetup` (states, snapshot, sendFace, opening a screen on the
  watch), `WatchSoundSender`, `StudioRepository.send`, both location paths; on the watch `PhoneLink`,
  `StatusPublisher`, `ConfigRepository.pullFromDataLayer`, `WatchLocation`. The phone's Watch page gets its calm
  "Set up your watch first" state at once instead of after a failed call. With Play services present the same calls
  are made as before.
- **Test**: `app` `NoPlayServicesTest`, `wear` `EveryWatchTest` (each answer comes at once, within the tests' time
  limits; no notification about Google Play is posted); `EveryPhone` tests open the Watch page on such a phone.

### 6. A rotation sensor without a magnetometer counted as a compass

- **Symptom**: `CompassSensor.availability` said "no compass" only when the device had neither a magnetometer nor a
  rotation-vector sensor. Some cheap phones and tablets report a rotation-vector sensor made of the accelerometer and
  gyroscope alone: its "north" is wherever the device pointed when it was switched on, and the Qibla (and "Find the
  Moon") would have been drawn from it as if it were a compass. And a device with a magnetometer but neither a
  rotation-vector sensor nor an accelerometer waited for a heading that could never come.
- **Fix**: a compass needs a magnetometer (any: the default one, a wake-up or uncalibrated one, or the device
  declaring `android.hardware.sensor.compass`) with the rotation-vector sensor, or the magnetometer and accelerometer
  the class reads itself. Otherwise the existing "This phone has no compass sensor ..." / "No compass on this watch."
  is shown. A device with a magnetometer is judged as before.
- **Test**: `app` `DeviceKindsTest` (the rule, and through Android's sensor service: no sensors; rotation vector and
  accelerometer without a magnetometer; with one).

### 7. A watch with no speaker gave no sign of the Adhan unless vibration was on

- **Symptom**: the Adhan "played" (its notification said so) into nothing.
- **Fix**: `alerts/.../AudioOutputs.kt`: when the device plainly cannot be heard (a watch that declares no audio
  output and lists no output device, or a device whose only outputs are the earpiece or the telephone line), the
  Adhan vibrates as well, whatever the vibration setting. A speaker, or headphones of any kind (a watch plays to
  Bluetooth headphones), and nothing changes: no change on any phone, or on a watch with a speaker.
- **Test**: `alerts` `AudioOutputsTest` (the rule; and the Adhan's service: with a speaker and vibration off no
  vibration; on a silent watch it vibrates; with Bluetooth headphones it does not).

### 8. "Import a sound" closed the app on a phone without Android's file picker

- **Symptom**: `ActivityResultLauncher.launch` throws `ActivityNotFoundException` where no app answers
  `ACTION_OPEN_DOCUMENT` (a few makers remove or disable Android's "Files"); five call sites did not catch it. Every
  other screen the app opens outside itself was already guarded.
- **Fix**: `launchSafely` (`ui/components/Permissions.kt`) at the five call sites (`SoundPicker.kt`,
  `SoundLibraryScreens.kt`): nothing happens instead.
- **Test**: `app` `DeviceKindsTest` (a launcher that throws; one that works).

### 9. Held sideways, a page ran under the camera cut-out and the three-button navigation bar

- **Symptom**: `AppFrame` kept a page clear of the system bars at the top and the foot only. In landscape a phone's
  cut-out is at one side and, with three-button navigation, the navigation bar at the other: the page's edge (a row's
  switch or arrow) lay under them.
- **Fix**: the page (not the sky behind it, not the tab bar, which already did this) is padded by the side insets
  (`WindowInsets.safeDrawing`, horizontal). Upright these are zero: nothing changes. (One kind of phone differs
  upright: the few with "waterfall" screens that curve far round the sides and report that edge as unsafe, Huawei's
  Mate 30 Pro and Motorola's Edge; there the pages now keep off the curve. Samsung's curved screens are not known to report any; not checked on one.)
- **Test**: `app` `SideInsetsTest` (insets as a phone reports them: none, the full width as before; a cut-out and a
  navigation bar at the sides, the page between them).

## Looked at and found fine

By reading the code, unless a test or tool is named.

**Android versions 8.0 to 16 (API 26 to 36).**
- Android lint, every check, on `app`, `wear`, `alerts`, `shared`, `face` (`lintDebug`, report only): **no `NewApi`
  error in any module.** The 8 `InlinedApi` warnings are constants used behind a version check (the wallpaper colours
  of Android 12 in `WidgetStyle.you`, `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` on a page only met on Android 12+,
  `ACCESS_BACKGROUND_LOCATION` asked only from Android 10). The errors lint does report are not about devices:
  `MissingPermission` on `notify()` calls that are already inside `runCatching` after `areNotificationsEnabled`,
  `ScheduleExactAlarm` on calls already inside `canScheduleExact` + `runCatching`, `RestrictedApi` and test-only
  Compose hints, `RtlCompat` in the notification's layouts, an experimental font weight in a tile. Left as they are.
- Notifications permission (13): asked only on 13+ (`OnboardingScreen`, `rememberNotificationRequest`, watch
  `Permissions.kt`). Exact alarms (12/13/14): `AlertScheduler.canScheduleExact`, every arming inside `runCatching`
  with an inexact fall-back; the welcome's "exact alarms" page opens Android's page inside `runCatching`. Foreground
  service types (14): `ServiceCompat.startForeground` with `mediaPlayback` from 10, `specialUse` from 14, a refused
  start caught. Full-screen intent (14): `canUseFullScreenIntent` checked, a warning row when refused. Live Updates
  (16): every use behind `SDK_INT >= 36`. Predictive back: `enableOnBackInvokedCallback`, androidx back handlers.
  Per-app language: AppCompat's `AppLocalesMetadataHolderService` below 13, `generateLocaleConfig` from 13. Edge to
  edge (15): `enableEdgeToEdge`, the pages padded by the system bars (and now the sides, fix 9). Themed icon: the
  adaptive icons have a `monochrome` layer. Background location: asked only from Android 10; below, the toggle just
  turns on.
- `EveryPhone` tests (new): the app started and walked through on Android 8.0, 10, 12, 13 and 15 (Robolectric;
  results below).

**Graphics.** OpenGL ES 3 is checked before the real sky is tried (`RealSky.usable`), three failed starts or a failed
float target fall back to the 0.9 sky, AGSL only from Android 13 with the Canvas sky below or when a shader fails,
`isLowRamDevice` (Go edition) and under 2.6 GB give the simplest sky (`SkyLevels.guess`), and Automatic steps down
when frames are slow. Nothing changed here (the renderer is another helper's); see "For the lead".

**Makers' battery managers.** The app arms the Adhan and the alarms as alarm-clock alarms (`setAlarmClock`), which
Android's own Doze does not delay, re-arms after a restart (also before the first unlock), an update and a clock
change, and records every alert with what Android allowed ("Alert history", "Share report"). It reads
`isIgnoringBatteryOptimizations` and shows "If an alert comes late, set Minhad's battery use to 'Unrestricted'" with a
button to Android's page on the Alert history page (`AlertHistoryScreen`), falling back to the app's own settings page
where a maker removed that page (`Context.open`). What a maker adds on top (Xiaomi's "Autostart", Huawei's "App
launch", Oppo's and Vivo's "auto-launch", Samsung's "Sleeping apps") cannot be read by an app: see the proposals.

**Missing hardware.** No compass: said on the Qibla and "Find the Moon" (fix 6 widens when). No gyroscope: the
rotation-vector sensor still works without one; without it the app fuses accelerometer and magnetometer itself. No
GPS: a city by hand, or the network's position (fix 3). No vibrator: `hasVibrator()` is checked (phone and watch). No
telephony: nothing needs it. No Geocoder: `Geocoder.isPresent()` is checked and the offline gazetteer names the
place.

**Screens.** The orientation is not locked on any activity, and `MainActivity` handles rotation, resizing, folding and
dark mode itself (`configChanges`), so nothing is rebuilt or lost on a fold or a resize; pages scroll, and the system
bars' insets are applied at top and foot (three-button and gesture navigation), the sides since fix 9. Existing design
tests cover a fold's inner screen and small and tiny phones (`TodayFoldDesignTest`, `TodaySmallDesignTest`,
`TodayTinyDesignTest`, `OpeningStarFoldDesignTest`); the new `EveryPhone` tests add 320 dp with 200% text, a tablet
and a phone sideways, and a Persian system language.

**The APKs.** Native code for all four ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`): 32-bit-only phones are
served. Both libraries are aligned for 16 KB pages (`readelf`: LOAD alignment 0x4000; `zipalign -c -P 16`: passes),
which Android 15 devices with 16 KB pages need. No `<supports-screens>` or `<compatible-screens>` narrows the screens.

**Watches.** Watch Face Push only from Wear OS 6 (`FacePush.systemSlots`), "unsupported" below, never an error
(checked in `EveryWatchTest`); the Studio face is switched off on watches that launched with Wear OS 6
(`StudioStore.enableForDevice`). Heart rate and steps: Samsung Health's complications first where that app exists,
else the system's own step count and (Wear OS 4+) heart rate (`HealthSlots.policies`, `StudioHealthWearTest`); the
query for Samsung Health's package finds nothing on another maker's watch and that is handled. Rotating bezel or
crown: optional everywhere (lists scroll by touch; the tasbih counts by touch, the crown is an extra). GPS: optional
(`hasGps`, the phone's position otherwise). Vibrator: checked. Round and square: Wear Compose's lists and the app's
own screens size from the screen's width (`Theme.scale`, 192 dp and up); `SquareWatchTest` (new) renders the key
screens on a 201×238 dp square watch.

## Device kinds

"Works?" means: nothing found that would stop it, by the evidence named. Nothing was run on a real device.

| Device kind | Works? | Evidence |
|---|---|---|
| Samsung phone, Android 14 to 16 (the owner's kind) | Yes (the owner's own use; unchanged here) | Every fix is behind a condition that is false there; the full unit test suites |
| Pixel, Motorola, Nokia, Sony (Google's Android) | Yes | Code reading; `EveryPhone` Android 8 to 15 |
| Xiaomi, Oppo, Vivo, OnePlus, Realme, Honor (Google Play services, the maker's battery manager) | Yes, but an Adhan can be late or missing until the user allows "Autostart"/"no restrictions" for Minhad; the app cannot read or open those settings | Code reading; proposal 1 |
| Huawei since 2019, phones sold in China, phones with Google removed (no Play services) | Yes, alone: prayer times, Adhan, widgets, Qibla, location from Android itself. No watch link (it needs Play services); the Watch page says "Set up your watch first" | `NoPlayServicesTest`, `PlatformLocationTest`, `PlatformLocationAndroid10Test`, `EveryPhone` (Robolectric has no Play services) |
| Android 8.0 / 8.1 / 9 | Yes; the 0.9 sky's Canvas drawing or the simplest sky | `Android8Test`; lint |
| Android 10 / 11 | Yes | `Android10Test`; lint |
| Android 12 / 12L | Yes | `Android12Test`; lint |
| Android 13 | Yes | `Android13Test`; lint |
| Android 14 | Yes | The existing suites run on it (Robolectric API 34); `device-alerts.yml` emulators earlier |
| Android 15 | Yes | `Android15Test`; `device-alerts.yml` emulators earlier |
| Android 16 | Yes by reading (Live Updates behind version checks); Robolectric 4.14 has no Android 16 | Code reading; the `widgets.yml` workflow has an Android 16 emulator (not run for this work) |
| Android Go / low-memory phone | Yes: the simplest sky is chosen | `SkyLevelsTest` (existing), code reading |
| Phone with OpenGL ES 2 only, or a driver that fails | Yes: the 0.9 sky (or the simplest) | Code reading (`RealSky.usable`, `fail`, three-attempts rule) |
| 32-bit-only phone | Yes | `aapt2 dump badging`: `armeabi-v7a`, `x86` |
| Phone with 16 KB memory pages (Android 15+) | Yes | `readelf`, `zipalign -c -P 16` |
| Phone or tablet with no compass | Yes: says so, shows the bearing | `DeviceKindsTest`; every `EveryPhone` run opens the Qibla with no sensors |
| Phone with a rotation sensor but no magnetometer | Yes since fix 6 (was: a false compass) | `DeviceKindsTest` |
| Wi-Fi tablet with no GPS / no location hardware | Yes; Google Play now offers it (fix 2) | `DeviceKindsTest`; `aapt2 dump badging` of the built APK (below) |
| Chromebook, a mouse and no touchscreen | Offered by Google Play since fix 2; every control is a clickable; not tried with a mouse | `DeviceKindsTest`; code reading |
| Tablet, landscape; Android 16 large screens (orientation locks ignored: Minhad has none) | Yes: the pages keep a column's width in the middle, the home screen puts the day in two columns under the sky | `TabletLandscapeTest` and its pictures (looked at) |
| Phone held sideways | Yes: the home screen has its own sideways form (the day in two columns); since fix 9 clear of the cut-out and the side navigation bar. One blemish, proposal 4 | `PhoneLandscapeTest` and its pictures (looked at), `SideInsetsTest` |
| Foldable, inner and outer screens, folding while open | Yes: nothing is rebuilt (`configChanges`) | Code reading; `TodayFoldDesignTest`, `OpeningStarFoldDesignTest` (existing) |
| Small phone (320 dp) with 200% text | Works, every tab opens and pages scroll, but it is cramped: see proposal 4 | `SmallPhoneLargestTextTest` and its pictures (looked at) |
| System language Persian, Urdu, Hebrew (right to left, not Arabic) | Works, in English, laid out right to left by Android: titles at the right, arrows mirrored (proposal 3) | `PersianSystemTest` and its pictures (looked at) |
| No vibrator, no telephony, no Geocoder | Yes | Code reading |
| Phone without Android's file picker | Yes since fix 8 (was: closed on "Import a sound") | `DeviceKindsTest` |
| Galaxy Watch 4 to 8 (Wear OS 4 to 6) | Yes (the owner's Watch 5 Pro; a Wear OS 6 emulator earlier) | Existing suites; unchanged here |
| Pixel Watch 1 to 4, OnePlus Watch 2/3, TicWatch Pro 5, Xiaomi Watch 2 Pro (Wear OS 4 to 6) | Yes by reading: prayer times, tiles, complications, alerts, tasbih, Qibla; Minhad's pushed faces on Wear OS 6 only; heart rate and steps on the Studio face from the system's sources | `WearOs4AppTest`, `WearOs5AppTest`, `EveryWatchTest`, `StudioHealthWearTest` (existing) |
| Watch that launched with Wear OS 6 (Galaxy Watch 8, Pixel Watch 4) | Yes; the Studio face is switched off there, the pushed faces work | Code reading (`StudioStore.enableForDevice`), existing tests |
| Wear OS 3 watches never updated (Fossil Gen 6, Skagen Falster Gen 6, TicWatch Pro 3 / E3, Montblanc Summit 3, TAG Heuer Calibre E4) | **No**: the watch app needs Wear OS 4 (`minSdk 33`) | `wear/build.gradle.kts`; see "Left for the owner" |
| Watch without Google Play services (sold in China) | Yes, on its own (no phone link); its place from Android's providers since fix 4 | `EveryWatchTest` |
| Watch with no GPS | Yes: the phone's position, or a city | Code reading (`WatchLocation.attempts`) |
| Watch with no speaker | Vibrates for the Adhan since fix 7 | `AudioOutputsTest` |
| Watch with no compass | Says so, shows the bearing | `SquareWatchTest`, `WearScreensTest` (existing) |
| Square watch; small round watch (192 dp) | Lays out | `SquareWatchTest` and its pictures; `WearSmallScreenTest` (existing) |
| Watch with no crown or bezel | Yes: nothing needs one | Code reading |
| Watch paired through the Pixel Watch app, Mobvoi Health, OHealth (not Galaxy Wearable) | The link works the same (Google's Wear OS Data Layer, whatever the companion app); the phone's words say "Galaxy" (proposal 2) | Code reading (`WearSync`, `WatchSetup`) |

## Tests

All Robolectric or plain JVM; none on a device. None of the new tests was run against 0.32's code: that each fails
there is by reading (the manifests lacked the declarations, the compass rule and the page's side padding were
different, the watch looked only for a remembered position, the Adhan's service did not vibrate), except where a test
exercises code that is new.

New (20 test classes, one method each):

| Module | Test | What it holds |
|---|---|---|
| `app` | `compat.DeviceKindsTest` | The built manifest requires no hardware and no library; the compass rule; the file picker guarded |
| `app` | `compat.NoPlayServicesTest` | A phone without Play services: starts, Watch page calm at once, nothing sent or waited for, location from Android |
| `app` | `compat.PlatformLocationTest`, `PlatformLocationAndroid10Test` | Android's own location providers, Android 14 and 10 |
| `app` | `compat.SideInsetsTest` | The page clear of a cut-out and a navigation bar at the sides |
| `app` | `compat.Android8Test`, `Android10Test`, `Android12Test`, `Android13Test`, `Android15Test` | The real app started on each Android: every tab, the Qibla with no compass, the Watch page, alarms armed, the countdown notification, the widgets |
| `app` | `compat.SmallPhoneLargestTextTest`, `TabletLandscapeTest`, `PhoneLandscapeTest`, `PersianSystemTest` | The same walk on those screens and that language; pictures in `app/build/compat` |
| `wear` | `EveryWatchTest` | The built manifest (wear-sdk optional, only "watch" required); Wear OS 4/5 "unsupported" for pushed faces; a watch without Play services |
| `wear` | `SquareWatchTest` | Key screens on a square watch; pictures in `wear/build/compat` |
| `wear` | `WearOs4AppTest`, `WearOs5AppTest` | The real watch app started and set up on its own on Android 13 and 15 |
| `alerts` | `AudioOutputsTest` | A device that cannot be heard vibrates for the Adhan; one that can does not |

Runs in this session (30 November 2026, the cloud machine), all passed:

- `:alerts:testDebugUnitTest`, the whole module: 13 classes, 28 tests, 0 failures.
- `:wear:testDebugUnitTest`, the whole module: 24 classes, 60 tests, 0 failures.
- `:app:testDebugUnitTest`, the new tests and the existing ones of the touched areas (`compat.*`, `MainFlowTest`,
  `TabReselectTest`, `design.HomeFrameDesignTest`, `design.Qibla*`, `ui.qibla.*`, `ui.watch.*`, `ui.location.*`,
  `data.*`, `ui.adhan.*`, `ScreenshotTest`, `design.TodayFoldDesignTest`): 42 classes, 56 tests, 0 failures. The
  whole `app` suite was **not** run here (the machine is shared by seven helpers): the lead's merge run covers it.
- `lintDebug` on `app`, `wear`, `alerts`, `shared`, `face`: no `NewApi` finding (the task itself ends "failed" on the
  unrelated errors listed above, as it did before this work; lint is not part of the project's build).
- `:app:assembleRelease` and `:wear:assembleRelease` (R8, shrunk): both built. `aapt2 dump badging` of the two APKs
  built from this branch: phone, `uses-feature-not-required` for location, location.gps, location.network,
  touchscreen, sensor.compass and sensor.accelerometer, no `uses-feature` and no `uses-implied-feature` line at all,
  `uses-library-not-required:'wear-sdk'`; watch, `uses-feature: android.hardware.type.watch` (and Android's default
  "faketouch"), the location and compass features not required, no implied feature from a permission,
  `uses-library-not-required:'wear-sdk'`. Both pass `zipalign -c -P 16`. Sizes: phone 70,003,071 bytes (0.32.0:
  70,002,883), watch 11,443,179 (0.32.0: 11,426,715).

## What could not be tested

- Any real phone or watch, any maker's Android (MIUI, EMUI, ColorOS, One UI's "Sleeping apps"), any real GPU, compass,
  speaker, or location provider. Robolectric's Android is Google's, unmodified.
- A phone without Play services for real: Robolectric has none, which is the same condition for Minhad's code, but
  Huawei's own location providers and their permissions were not exercised. Whether Google's library really posts its
  notification on such a phone (fix 5) was not seen.
- Whether any Wear OS 4 or 5 watch really lacks the `wear-sdk` library (fix 1): the fix makes the question harmless.
- Android 16 under Robolectric (4.14 stops at Android 15).
- Google Play's own filtering: read from `aapt2 dump badging`, not from a Play Console upload.
- A mouse on a Chromebook; a hardware keyboard.

## For the lead: what Automatic graphics could also consider (not changed here; the renderer is fix/033-render's)

`SkyLevels.guess` reads memory, the Android version, `isLowRamDevice` and OpenGL ES 3. It could also read, all without
measuring: (1) a 32-bit-only phone (`Build.SUPPORTED_64_BIT_ABIS.isEmpty()`): these are entry phones, some sold with
4 GB (Galaxy A12/A13 class), which the memory rule sends to HIGH; MEDIUM or LOW is the safer first guess, the frames
can still raise nothing but they would not have to lower it either. (2) `ActivityManager.memoryClass` (the app's heap
limit): under about 192 MB the real sky's pictures are a tight fit whatever the total memory. (3) A Chromebook or
other translated-graphics device (`PackageManager.hasSystemFeature("org.chromium.arc")` or `"android.hardware.type.pc"`):
ES 3 is reported but slow; start at MEDIUM. (4) A foldable's inner screen or a tablet draws three to four times a
phone's pixels: the first guess could go by the window's size in pixels as well as memory. The measured step-down
(`SkyLevels.lower`) already catches all four after a few slow seconds; these only spare the user those seconds.

## Proposals for the owner (each would be visible, so none was made)

1. **A maker's battery manager.** On Xiaomi, Redmi, Poco, Huawei, Honor, Oppo, Realme, Vivo and OnePlus phones the
   maker's own manager can stop an app's alarms unless the user allows "Autostart" (or "App launch: manage manually",
   "Allow background activity"). Android gives an app no way to read those switches, and each maker's settings page
   has a different, unpublished address. Proposal: on the Adhan tab's warnings, only when `Build.MANUFACTURER` is one
   of those makers and the Adhan is on, one more row, "On this phone, also allow Minhad to start by itself", opening a
   short page of the app with that maker's steps in words (no outside link, as for the watch guide), and a button
   that opens the app's own page in Android's settings. And, for everyone, Android's direct "allow unrestricted
   battery use" dialog (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, a new permission that Google Play allows for
   alarm apps) instead of the list page the present button opens.
2. **The Watch page speaks only of Samsung.** Its title is "Galaxy Watch", the empty states say "Install the Galaxy
   Wearable app and pair your watch" / "Pair your watch with the Galaxy Wearable app", and "Get Galaxy Wearable"
   opens Samsung's app in the store, also on a Pixel phone with a Pixel Watch, where the right app is Google's Pixel
   Watch app (or the maker's: Mobvoi Health, OHealth). Proposal: title "Watch"; "Pair your watch with its app
   (Galaxy Wearable, Pixel Watch, or your watch maker's), then come back here"; the store button shown only on a
   Samsung phone (or opening the Pixel Watch app on a Pixel). On the watch, "Minhad only shows what Samsung Health
   records" / "Heart rate and steps come from Samsung Health" are shown on every maker's watch: on a watch without
   Samsung Health the words should say "your watch's own health app". The install guide's steps (Developer options,
   Wi-Fi debugging) are the same on every Wear OS watch; only the names of the menus differ a little.
3. **Persian, Urdu and Hebrew phones.** Minhad has English and Arabic. On a phone set to another right-to-left
   language Android lays the English pages out right to left (text at the right, arrows mirrored): correct by
   Android's rules, odd to read. Either lay English out left to right whatever the system's direction (one line at the
   root of the app), or offer Arabic by default to those users, or add those languages. The owner's choice.
4. **The smallest phone with the largest text, and a phone sideways.** Tablets and landscape are already designed
   for (pages keep a column's width; the home screen puts the day in two columns). Two blemishes seen in the new
   pictures: on a 320 dp phone with Android's text at 200% the home screen's countdown lies over the Sun's path,
   "Shuruq" and "Dhuhr" are cut ("Sh…", "…"), the tab bar's "Settings" is cut ("Setti…") and the day no longer fits
   above the tab bar (it scrolls); and on a phone held sideways the countdown is drawn over the falling half of the
   Sun's path. Both are the home screen's layout at sizes nobody designed it for; a limit on how far the home screen's
   text grows (Apple's own clock does this), or a form for them, is a design decision.
5. **Wear OS 3 watches** (Fossil Gen 6, Skagen, TicWatch Pro 3 and E3, Montblanc, TAG Heuer; never updated to Wear OS
   4): the watch app does not install there (`minSdk 33`). Lowering it to Wear OS 3 (API 30) means overriding the
   Watch Face Push library's own minimum and re-checking every screen and alert on API 30, with no such watch or
   emulator image tested so far. Worth doing only if the owner wants those watches; say so and it is a task of its own.
6. **`QUICKBOOT_POWERON`.** Some older HTC and Xiaomi phones send their own "fast boot" broadcast instead of Android's
   after a restart; listening to it as well would re-arm the alarms there. Invisible, but untestable here and of
   doubtful worth on Android 8 and later, so it is left for the lead's judgment.
