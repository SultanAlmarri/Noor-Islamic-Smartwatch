# Noor architecture

Living document: each development phase adds its section. Last updated 9 December 2026 (0.36.0, phone and watch: real weather in a new `weather/` package (`Forecast` with Open-Meteo's forecast, air (CAMS) and marine answers and the model blend `BLEND_MODELS`, `WeatherRepository` (one per place, the position rounded to 0.05°, `Forecast.isFor` its place and zone), `Ensemble`/`Confidence` (the ECMWF ensemble), `SavedPlaces`/`PlaceForecasts`, `WeatherGrid` (the map's grid, a missing point weighted out), `Radar`/`RadarSources` (NOAA, ECCC, EUMETSAT), `OfficialWarnings` (CAP feeds, NWS, ECCC), `OfficialForecast` (WMO WWIS), `Mosmix` and `Metar` with `FogOutlook` and `FogRepository`, `WeatherAlerts`/`WeatherAlertNotifier` (Minhad's own alerts), `WeatherRefreshWorker` (the hourly background fetch), `WeatherUpdates.onNewForecast` feeding `WeatherGlance` and `WeatherToWatch`), `sky/Observed.kt` and `SkyLook.withReal` (the home sky following the real weather), `ui/weather/` (`WeatherPage`, `WeatherReading`, `WeatherDetails` with `DetailChart` (one chart for every detail page), `MoonDetail` (with core `astro/MoonOrbit`), `CloudsDetail`, `OfficialCards`, `FogViews`, `PlacesWeather`, `ConfidenceUi`, `WeatherNav`, and `map/` (MapLibre on OpenFreeMap, `MapLayers`, `WeatherMapScreen`)), the Weather tab (`Routes.WEATHER`, the fifth tab in `MainActivity`'s bar, opening the home screen's weather through `WeatherNav`), `widget/WeatherWidgets.kt` (`WidgetKind.WEATHER`, its receiver disabled until Real weather is on), core `WatchWeather` (the snapshot sent to the watch on `/noor/weather`) and the watch's `weather/` (`WatchWeatherStore`, `WeatherSurfaces`, `WeatherWords`) with `WeatherComplicationService` and `WeatherTileService`, `ui/today/SimpleArch.kt`'s wave (`wave`, `waveX`/`waveY`, `edgeStart`/`edgeEnd`) and `LivingSky`'s trail of light, core `AlertPlanner.wakeAt` with alerts' `ACTION_REARM` (re-arming without exact alarms) and `AlarmPlanner.missed` (a late alarm said as missed), see HANDOVER.md section 55 and docs/WXALERTS_036_NOTES.md, WARNINGS_036_NOTES.md, FOG_036_NOTES.md, PLACES_036_NOTES.md, GLANCE_036_NOTES.md, DETAILS_036_NOTES.md, RADAR_036_NOTES.md, NOTIFY_036_NOTES.md; 0.35.0, phone and watch: `adhan/RingScreen.kt` and `RingControls` (tap Stop, the volume keys, `VoiceEnvelope` from `assets/voice/*.env`), alerts `AlarmVolume` (Minhad's own volume, put back after), the alarms' skip-once, `widget/` seven kinds (`WidgetKind.QIBLA`), `ui/watch/WatchInstallSection.kt` with the Wi-Fi install (adb pairing, SPAKE2) and the Bluetooth update (`WatchUpdate`), Studio's nine presets and face format v=3, `ui/dua/` (the dial, `NightSky.kt`, `DawudCard.kt`, `DuaTimes.dawud(DawudCount)`), `ui/feedback/`, `ui/components/NamedIcon.kt` (icons in place of words), the gazetteer rebalanced and `world.bin` removed, see HANDOVER.md section 54 and docs/WATCH_035_NOTES.md, SIZE_035_NOTES.md; 0.34.0, phone and watch: core `text/` (`Lang`, `Langs`, `Digits`, `Words`, `TextFormat`), the nine languages' resources (`values-<tag>/`, the shared words in `shared/.../strings_core.xml`), `Language` with the nine, `SettingsRepository.defaultClock`, `data/Relocator.kt` and `ui/today/Relocate.kt` (the locate button), `ui/support/` (Support Minhad, Play Billing), see HANDOVER.md section 53 and docs/LANG_034_NOTES.md, RELOCATE_034_NOTES.md, SUPPORT_034_NOTES.md; 0.33.0, phone and watch: day and Sun-path caches in core (`PrayerEngine.compute`, `SunPath.of`, `WatchConfig.day`), `DailyConfig`/`WearSync.configFor` kept weeks, `PlayServices`/`PlatformLocation` (phones without Google Play), `ui/components/EditorKit.kt` (the editors' shared system), `widget/editor/` (the widget editor), Studio's two modes, `adhan/RingScreen.kt` (the ringing screen), the welcome's three moments, `SunSink`'s even turn on the visible Sun, the renderer paced by the display, see HANDOVER.md sections 50–52 and docs/*_033_NOTES.md; 0.32.0, phone and watch: `widget/WidgetOffer.kt` (the editor offers only what a layout draws), the dates on every widget layout, `SimpleArch.sinkAt` (the Sun's sink measured in time), `SteadyTime` re-centred, Minhad Studio's five presets (`FaceTemplates`, `FaceSize.XL`, `wear/studio/HealthSlots.kt`), the watch's `WatchLocation.attempts` and `ConfigRepository.COMPLICATIONS`, see HANDOVER.md section 49; 0.31.0, phone: `SunSink`, `SimpleArch.horizonUnder`/`discY`, `SkyGeometry.discY`, `SkyLook.sunDiscY` (the Sun's disc sinks into the horizon), `BellTone`, `WatchViewModel.setAlertDevice`, the Live Update's tighter English forms, see HANDOVER.md section 47; 0.30.0, phone: `ui/today/IslamicDaysUi.kt` and core `calendar/IslamicDays.kt` (the days' evidence, `IslamicCalendar.coming`), `HomeDuaSign` always shown, `SteadyTime`/`digitSlot` (the countdown steady), `sunDiscShown`, `SunLift` reading the skyline unmirrored, the opening's star window, `Scenery` without Automatic, see HANDOVER.md section 46; 0.29.0 (folded into 0.30.0), `ui/today/SkyMoon.kt` (the sky's Moon at Low and Medium as High makes it, `SkyMoonPainter`, `MoonLook.radius`), the Moon page's `ui/moon/MoonTimeline`, `MoonTravel`, `MoonPictures`, `FindMoon`, `MoonPointing`, see HANDOVER.md section 46; 0.28.0, phone: `notify/CountdownFit` plans shares of the notification's rows (`Plan`), the layouts autosize in weight-summed boxes, `StatusNotification.secondLine`/`lineFits`, see HANDOVER.md section 45 and docs/NOTIFICATION_028_NOTES.md; 0.27.0: core `dua/` (DuaTimes, DuaEvidence), `astro/Moon*` (the Moon's ephemeris), `IslamicEvent.on`, `SoundIds.RANDOM_SOUND`, `PrayerAlert` short/soundMode and `PrayerAlarm.volumePercent` (fields at the end), app `ui/dua`, `ui/moon`, `ui/opening/Star.kt`, `ui/adhan/SoundPicker.kt`, `notify/CountdownFit.kt`, `ui/settings/StatusBarSetup.kt` and `PrivacyScreen.kt`, `widget/WidgetLayout` (one layout scaled), `sky/HorizonRim`, `PaintedSea.kt`; the testing package and the accuracy page removed; see HANDOVER.md section 44; 0.26.0: ui/adhan redesigned (PrayerSound, EveryPrayer, WeekDays, FootBar), `PrayerAlert.gradualSeconds` per prayer (`pgrad=1`), `SoundIds.RENAMED`, the alert sounds and Adhan openings (tools/sounds), `QiblaFit`, `IconTileLook` (signs of the sky), `SignTile`, `logo.py` `place()`, see HANDOVER.md section 43; 0.25.0: tools/brand (the mark), ui/timetable (the month; route `timetable/{month}`), ui/onboarding rewritten (WelcomeSky, WelcomeArt), `Tints`/`IconTile`, `NoorColors.goldFill`, `HomeLayout.columns`, `WhatsNew`, `res/xml/shortcuts.xml`, predictive back, `BuildConfig.TESTER`, the watch app's new look (wear/ui), see HANDOVER.md section 42 and DESIGN.md "The interface of 0.25"; 0.24.1: AlertSettings.gradualSeconds 0 by default, StatusNotification slot modes 5 and 6, see HANDOVER.md section 40; 0.24.0: the widgets redesigned and customisable (widget/, WidgetLooks, size-mapped RemoteViews), see DESIGN.md "The widgets of 0.24" and HANDOVER.md section 41; 0.23.2: StatusTicker.earlyMs (80 ms, tuned in Testing), AppSettings.statusChipSystemTimer, StatusNotification.slotMode, see HANDOVER.md section 40; 0.23.1: the countdown rounded up (Countdowns.timeLeft), the ticker built ahead (StatusTicker.nextChange), the chip without the icon (AppSettings.statusChipIcon), see HANDOVER.md section 40; 0.23.0: the widgets redone, six kinds with per-widget options (widget/WidgetKind, WidgetRender, WidgetOptions, WidgetConfigActivity), and the emulator harness for widgets (tools/widgethost, widgets.yml), see HANDOVER.md sections 38 and 39; 0.22.4: the countdown kept ticking with Minhad closed by a foreground service (StatusCountdownService), the tester's Notification tests (testing/NotificationTests.kt), see HANDOVER.md section 37; 0.22.3: the notification title fitted (StatusNotification.fittedTitle, titleFits) and the place with its city (withCity); 0.22.2: the Sun's real path (SunPanorama, SkyGeometry with one scale k, SolarPosition.horizontal, SunPath.track), the sky scene not mirrored in Arabic, see HANDOVER.md section 35; 0.22.1: the notification's countdown drawn in the app's digits with Live Updates only where promoted (LivePromotion), the Qibla calibration figure, see HANDOVER.md section 34; 0.22.0: Medium from the owner's chosen paintings, seven lights cross-faded (PaintedLand, assets/medium), the dunes' layered land kept, a bug hunt, see HANDOVER.md section 33; 0.21.0, never released: Medium painted again, PictureLand withdrawn, see HANDOVER.md section 32; 0.20.0: the Sun's path one arch in front of the land (SkyGeometry, SunLift.skylineY), Medium from the real sky's pictures and clouds lit on the CPU (PictureLand, SetClouds), the graphics level chosen over the scenery pictures; 0.19.0: graphics levels Automatic/High/Medium/Low, SkyLevels, SimpleSky, the 0.9 sky for every scenery; 0.18.2: smoothness, measured by the bench build and smooth.yml; 0.18.1: the Egypt voice, the Sun line drawn without a gradient on its strokes; 0.18.0: the app renamed Minhad; the owner's sound set; Minhad Studio, the watch-face editor, with the new `face` module (renderer shared by phone and watch) and `core/prayer/.../face`; authorities for every country; the home sky's fixes and speed work; see HANDOVER.md section 28; phone 0.17.0: alarms before and after the prayers, see DESIGN.md "Alarms and the Adhan tab (0.17)" and HANDOVER.md section 27; phone and watch 0.16.0: the Adhan section redone, see DESIGN.md "The Adhan section (0.16)" and HANDOVER.md section 26; 0.15.2: four tabs, the Adhan tab in two levels, see DESIGN.md "Priority by use"; 0.15.1: two rounds of self-critique and review, see DESIGN.md; 0.15.0: the pages on the sky of the moment, glass, a floating tab bar, Settings organised in two levels, the welcome offers the Adhan, the chain of mountains, Red Rock's seasons, a line of storms, see DESIGN.md and HANDOVER.md section 25; 0.14.0: far land in sight, sunrise and sunset, a day's walk through different skies, morning fog, lightning, seasons as pictures, a new interface on one page system, an opening, tester's options, development moved to cloud sessions, see DESIGN.md and HANDOVER.md section 24; 0.13.0: clouds that pass in real time and change shape, depth at midday, water that mirrors through its ripples, lightning, rain with distance, see DESIGN.md; 0.12.0: clouds that vary, the Sun through them, a sharp night; 0.11.0: the real sky from path-traced pictures; watch 0.9.12).

## Modules

| Module | What it holds | Android? |
| --- | --- | --- |
| `core/prayer` | Prayer engine, calculation profiles, Hijri date, schedule, phone↔watch formats (`WatchConfig`, `WatchReport`), the watch's own set-up (`LocalSetup`), Qibla geodesy, compass maths, country flags, tasbih counter, Islamic calendar events | No (pure Kotlin, tested on the JVM) |
| `app` | Phone app: Today, Qibla, Adhan, Watch, Settings; location, Data Layer sync (and the watch's sync requests), watch setup | Yes |
| `shared` | Compass sensor, offline gazetteer, official timetables: code and bundled data used by both apps | Yes (Android library) |
| `alerts` | Prayer alerts shared by phone and watch: alarm scheduling, Adhan player service, notifications, sound library, imported sounds | Yes (Android library) |
| `wear` | Watch app: home, Qibla, tasbih, Hijri calendar, settings, on-watch set-up; two tiles, four complications, Ongoing Activity, Watch Face Push, settings receiver, status reporter, prayer alerts ([WATCH.md](WATCH.md)) | Yes (Wear OS 4+) |
| `legacy/watchface-v1.3.2` | The original watch face, frozen | Resources only |

Anything that must give the same answer on phone and watch lives in `core/prayer`, so both run the same code.

## Prayer times for any date (Today screen)

- The Today screen is a pager over every day from 1 January 2021 to 31 December 2035 (`DateWindow`, 5,478 days).
  Each page is calculated on demand by the engine and cached (last 96 days), so there is no stored timetable and no
  network use. Arrows step one day; the calendar jumps anywhere; "Today" returns.
- The range starts in 2021 because every date is calculated with today's conventions; for Dubai those are IACAD's
  conventions in force since 20 August 2020. Older IACAD timetables used other conventions (see `PRAYER_ACCURACY.md`).
- Time zones and daylight saving: each day is calculated in the place's zone with the offset in force at local noon;
  instants are derived with that same offset, so clock-change days are correct (tests: `DaylightSavingTest`).
- The Hijri date is the Umm al-Qura calendar (`java.time.chrono.HijrahDate`) plus the user's ±2-day adjustment. It
  matched every Hijri date in the official Dulook DXB app recording (17 dates, Apr–Dec 2026).
- Fridays show Dhuhr as Jumu'ah.
- The date picker browses by Gregorian or Hijri month (0.9.4): `HijriMonth` (core) maps each Hijri day to the Gregorian
  date on which the app shows it, with the user's adjustment; `HijriMonthTest` checks every day of 2021–2035 under
  every adjustment in both directions.

## Qibla

- **Bearing** (`core/.../qibla/Qibla.kt`): initial bearing of the shortest path on the WGS-84 ellipsoid to the Kaaba
  (21.422487° N, 39.826206° E), by Vincenty's inverse formula. The classical great-circle bearing on a sphere is
  computed too; the two differ by up to about 0.2°. Tested against GeographicLib (Karney) for 13 cities: agreement
  better than 0.001° and 10 m.
- **Edge cases**: within 5 km of the Kaaba the screen says to face the Masjid al-Haram directly; near the point
  opposite Makkah (where all directions are nearly equally short and Vincenty does not converge) it uses the
  great-circle bearing and says so.
- **Heading**: Android's rotation-vector sensor (fused magnetometer, accelerometer, gyroscope), remapped for the screen
  rotation, converted to true north with the World Magnetic Model declination (`GeomagneticField`). Fallback without
  that sensor: accelerometer + magnetometer. Smoothed as a unit vector with a 180 ms time constant (no 359°→0° swing).
  Sensors are registered only while the Qibla screen is visible.
- **Accuracy meter** (`CompassAssessor`), from what the phone actually reports:
  the rotation-vector sensor's own heading-accuracy estimate (good ≤ 10°, fair ≤ 25°), the magnetometer status
  (Android's high/medium/low/unreliable), and the measured field strength against the strength the World Magnetic
  Model expects at that place (> 15 % off: fair, > 25 %: poor, reported as interference). The worst of these is shown.
- Degrees are shown with two decimals as requested; the screen states the sensor's estimated accuracy next to them.
- Immediate display (0.9.6): the accuracy level shown is always the one the latest sensor reading gives, with no hold,
  delay or fade (the 0.9.4 one-second hold was removed at the owner's request): bring the phone near metal and it reads
  Poor at once, move away and it reads Good at once. The magnetometer is read at the heading's rate (about 50 times a
  second on the phone) so the field strength is never stale. The estimate is shown in steps (whole degrees to 5°, then
  fives); the box keeps a fixed height. "Calibrate first" replaces "Poor" when the sensor itself
  reports it is unreliable. Three levels are kept: phones report heading accuracy too coarsely for a fourth to mean
  anything, and every level shown is one the sensor reported.

## Phone → watch installation

What Android and Google Play allow (researched November 2026):

- A phone app **cannot install** an app on a watch. Installation always goes through the Play Store, with the user
  confirming.
- When the phone and watch apps share one Play listing (same package name, which Noor uses), the phone's Play Store
  offers the watch in its Install button's device list, and the watch shows a notification offering the install.
- A phone app can open its own Play Store page **on the watch** (`RemoteActivityHelper.startRemoteActivity` with
  `market://details?id=com.noor.smartwatch`); the user taps Install on the watch.
- A phone app can open a screen of its installed watch app the same way (deep link `noor://…`).
- On Wear OS 6, a watch app can add its own watch face (Watch Face Push) and, after a one-time permission the user
  grants on the watch, make it active. Other watch faces are never changed.

What Noor does (`app/.../data/WatchSetup.kt`, Watch tab):

1. Detects watches (`NodeClient`) and which have Noor (`CapabilityClient`, capability `noor_watch_app`), live.
2. "Install on watch" opens Noor's Play Store page on that watch and shows progress until the capability appears;
   after five minutes without it, offers to open the page again. Development builds (not installed by Play) show the
   install guide instead, because the Play page does not exist yet.
3. As soon as a watch has Noor but has not confirmed receiving settings, the phone re-sends them.
4. "Use the Noor watch face" opens the watch app's face setup (`noor://face/activate`), which adds or updates the face
   and asks the user once for permission to make it active.
5. The watch reports back (`WatchReport`, Data Layer item `/noor/watch/status`): app version, Wear OS level, face
   installed/active, and when it received settings. The phone shows only what the watch has confirmed.

Still required for the one-tap Play experience: publishing on Google Play (owner's developer account).

## Phone ↔ watch sync

- The phone resolves place, zone, authority, Asr school, high-latitude rule, minute offsets, Hijri adjustment,
  language, numerals and clock format into `WatchConfig` and publishes it (`/noor/config`) whenever it changes.
- The watch stores it and calculates with the same engine, offline.
- Both formats are versioned `key=value` text: unknown keys are ignored, missing keys default, values are clamped.
- The watch can also be set up on its own (`LocalSetup` → the same `WatchConfig`); the phone's settings win unless the
  user chose the watch's own on the watch. "Sync with phone" sends `/noor/sync-request`; the phone's
  `WatchRequestService` republishes. See [WATCH.md](WATCH.md).

## Worldwide location, authorities and official timetables

Full details and sources: `AUTHORITIES.md`.

- **Precise or approximate**: Android asks the user; Noor works with either. Precise → high-accuracy fix and
  neighbourhood names; approximate → balanced-power fix and town names.
- **Names**: Android Geocoder in English and Arabic, cached while the user stays within 300 m (precise) or 3 km
  (approximate); offline fallback to the bundled GeoNames gazetteer (44,167 places since 0.35, about 1 MB, phone and
  watch). Manual mode (0.9.7, phone): the location screen ([LOCATION.md](LOCATION.md)) with the offline places
  (`core/prayer` `WorldPlaces`: since 0.35 the gazetteer's, `WorldPlaces.of`; world.bin, 839,301 places and 7.8 MB, was
  removed at the owner's word), offline time-zone boundaries (`TimeZoneMap`, `tzmap.bin`), typed
  coordinates (`Coordinates`), online search through Android's Geocoder (`app` `WorldStore`) and a satellite map
  (`ui/location/TileMap.kt`, Esri tiles, Web Mercator, own gesture handling and tile cache). The exact point and its
  zone are stored.
- **Authority** (`Authorities.forPlace`): one registry, used by phone and watch. Each entry records its coverage,
  category (official timetable / validated calculation / authority parameters / recognised method) and source URL.
- **Official timetables** (`authority/Timetable.kt`, `assets/timetables`): IACAD Dubai (carried days) and MUIS Singapore
  2024–2026 are used exactly as published when the user is in the authority's area; MUIS is refreshed from data.gov.sg
  (open data) when Minhad is opened and the table is in use: at most weekly, daily while the table has under 14 days left
  or is over; a look that failed again after 15 minutes (`TimetableUpdater`). The downloaded table is joined to the carried
  one. A day further than 10 minutes from the calculation is left out and calculated; a new year with more than 5 such or
  missing days is refused. The watch receives the next eight weeks of official times in `WatchConfig`; a watch used
  without the phone has the carried table only and calculates the days after it (known; Singapore from 1 January 2027).
- **Reference points** apply only within 60 km: IACAD's city timetable for Dubai, but IACAD's conventions at the user's
  own position elsewhere.
- **Flags** (`geo/Flags.kt`): shared by phone and watch; Israel shows the Palestinian flag (product decision).

## Adhan and prayer alerts

Full details: `ALERTS.md`; sounds and credits: `SOUNDS.md`.

- Choices live in `AlertSettings` (core), stored on the phone and carried to the watch inside `WatchConfig`.
- 0.9: the Adhan plays like an alarm by default (vibrate and silent no longer stop it); every alert ends in a recorded
  outcome (`AlertLog`, the Alert history page); a failing sound falls back to the default Adhan, and when Android forbids
  Noor's player, a backup notification channel whose own sound is a short Adhan is used (played by Android itself).
  `tools/devicetest/alert_e2e.sh` runs the real alarm path on emulators in CI (`device-alerts.yml`).
- `AlertPlanner` (core, pure Kotlin) decides which alarms to arm and whether a firing alarm is still valid; both devices
  use it with the same `WatchConfig`, so alerts happen exactly at the displayed times.
- The `alerts` library does the Android side: `AlertScheduler` (AlarmManager, exact when allowed), `AlertReceiver`,
  `AdhanService` (foreground media playback with Stop), `AlertPlayer` (alarm stream, focus, gradual volume, limit),
  `AlertNotifications` (three channels), `SoundLibrary` and `CustomSounds`.
- Phone/Watch/Both: each device alerts only when chosen; phone notifications are local-only, so nothing is duplicated.
- Full Adhans and imported sounds for watch alerts travel over a Data Layer channel; the watch reports what it holds.

## Countdown (0.9.7)

`core/prayer` `Countdowns.of(state, now)`: before a prayer, − time left; after it, + time since it began for a set
while (`sinceWindow`), then the next prayer. The home screen (`countdownText`) and the notification (`StatusNotification`
with Android's Chronometer counting down or up) use it, in the same format (`Formatter.timer`, the Chronometer's).

## Persistent prayer notification (0.9.3)

`app/notify/StatusNotification.kt`, switched on in Settings → Notification bar.

- Shows the next prayer and its time, the place and the Hijri date, and a large countdown with seconds. The seconds are
  ticked by Android (a `Chronometer` counting down inside the notification's own layout), so Noor does not run between
  updates: no foreground service, no per-second work.
- Rebuilt only when its content changes: one second after each prayer, just after midnight (the date line), and on
  any change of place, times, language, digits or clock format (the app's settings flow), on restart, app update,
  clock, time-zone and language change (`StatusRefreshReceiver`). Its own updates use non-waking alarms (`RTC`): they
  run as soon as the phone wakes, the only time the notification can be seen. A prayer alarm, which does wake the
  phone, also refreshes it (`AlertHost.onPrayerAlarm`), so it is right as the screen lights up for the Adhan.
- Its own silent, low-importance channel (`noor_status`), `CATEGORY_STATUS`, local only (not mirrored to the watch).
- Limits: on Android 14+ the user can swipe it away (it returns at the next update); the countdown's digits follow the
  phone's language, not Noor's digit setting (Android formats them); if exact alarms are not allowed, an update can come
  a little late and the countdown can briefly show a negative time until it does.
- Tested by `StatusNotificationTest` (content at fixed moments, Friday, Arabic, channel, ongoing, next update armed,
  turning off); render `55_status_notification_en.png`.
- (0.9.8 to 0.22) Where the phone's digits differ from the app's, and for the Live Update (0.22), Minhad writes the
  countdown itself (`StatusTicker`, each second while the screen is on). (0.22.4) Then `StatusCountdownService`, a
  "special use" foreground service, holds the notification so it keeps ticking with the app closed; where Android
  refuses to start it from the background, the countdown is written to the minute. HANDOVER.md section 37;
  `StatusCountdownServiceTest`. The tester's Notification tests: `testing/NotificationTests`, `NotificationTestsTest`.

## Design system

Full description: `DESIGN.md`.

- `core/prayer`: `astro/SunPath` (the day's solar elevation curve) and `sky/SkyPalette` (sky colours by elevation, OKLab
  blending) are pure Kotlin, so the phone's sky and the watch's glow are the same colours.
- `app/ui/today/LivingSky` (0.8.0, home screen only): the layered scene (sky, stars and Milky Way, moon by Hijri day,
  clouds, sun and sun path, land by terrain, mist, birds), `SkyGeometry` (time warp and elevation scale) and the
  `Terrain` choice by country; `TodayScreen.SkyHeader` adds the drag-the-sun interaction (`SkyDetent`, 0.9.6) and the
  opening (`OpeningSky`).
- 0.9.6 home sky renderer: `Atmosphere` (pure Kotlin: the sky model, a 48 × 32 table of display colours per moment and
  the light of the moment; JVM-tested for text contrast and continuity), `SkyLook`/`SkyView`/`Weather` (where things
  are drawn, the day's weather), `LandProfile` (five skylines per place, also a 1024 × 2 table for the GPU),
  `ShaderSky` (two `RuntimeShader`s from `res/raw/sky_common.agsl`, `sky_layer.agsl`, `land_layer.agsl`; the sky at
  ~1.5 px/dp in a cached offscreen layer scaled up, the land at full resolution; Android 13+, hardware canvas only,
  otherwise the Canvas renderer). The table is computed off the main thread, the latest request winning. `app/ui/components`: `Motion`
  (timings, the ambient-motion switch), `ScreenTitle`, `PillButton`, grouped-list rows (`settings/SettingsComponents`).
- `ThemeMode.SUN` follows Shuruq and Maghrib at the current place (`MainActivity.rememberDaylight`).

## The real sky (0.11, phone)

The home screen's scene is drawn by a renderer of its own (`com.noor.app.sky`), not by Compose: a `TextureView`
behind the Today page, an OpenGL ES 3.0 context on one render thread (`RealSkyEngine`), the shaders in
`app/src/main/assets/sky2` (GLSL ES 3.00; `tools/sky3d` runs the same files in a browser), and pictures: the land of
each scenery (`assets/sky2/land/<id>`), twelve sets of clouds (`assets/sky2/clouds/<id>`), the Milky Way and the Moon
(`assets/sky2/night`). The pictures are made on a workstation by a path tracer (`tools/scenery`, Blender Cycles) and
only put together on the phone. Compose tells the renderer the moment: `LivingSky` builds a `RealSkyFrame` (camera,
where the Sun and Moon are drawn, which rendered Suns light the land and the clouds now (`LightWeights`), the weather
and its cloud sets from `SkyDirector`, where the text and the glass are) and hands it over through `RealSkyBridge`;
the renderer never calls back into Compose. The sun path and the prayers' marks are still Compose, drawn over it.
Passes, tiers and fallbacks: [DESIGN.md](DESIGN.md#the-real-sky-011).

- It is used when `RealSky.usable` says so: the setting (Settings → Home scenery → Sky quality) is not "Classic",
  the phone has OpenGL ES 3, and this version has not failed to start three times (`noor_ui` preferences:
  `real_sky_attempts`, `real_sky_failed_for`). Otherwise `LivingSky` draws the 0.9 sky exactly as before.
- Pictures are read from the APK's assets on a loader thread as they are needed and freed when unused; compiled
  programs are kept in `cache/sky-programs`.
- It reads no sensors and no network, and stores nothing but that cache and the tier it stepped down to.

## Known limitations (0.9.7)

- The real sky (0.11) has not been run on a phone by its maker: its speed, its battery use and its look on a real screen and a real phone GPU driver are known only from an emulator (a software GPU) and the design bench. 0.10's Sun could not be seen on the owner's phone (most likely a half-float overflow, removed in 0.11); whether 0.11's is, only his phone can say.
- 0.9.7's Adhan changes for Android 17 are checked on Android 14 and 15 emulators with a real scheduled alarm; the
  Android 17 emulator image does not run reliably on GitHub's machines, so Android 17 needs the owner's phone.
- The map's imagery and gestures, and the phone's geocoder, are checked in software and on an emulator only.

- The home screen's GPU renderer (0.9.6) is checked on Android 14 and 15 emulators, which draw with a software GPU:
  the pictures are faithful, but frame rate, heat and battery use on a real phone are not measured yet. The sky layer
  is drawn at reduced resolution and both layers are cached to keep the cost down; a phone test is still needed.
- Nothing in this version has been tested on a real phone or watch yet; all results above come from unit tests and
  software-rendered screens. Alerts in particular (alarm timing, playback, lock screen, Do Not Disturb, watch transfer)
  need a device test; "Test this alert" exists for that.
- Wear OS may not show a settings page for exact alarms on every watch; the watch then falls back to the app's settings
  page, and alerts there may be a few minutes late until it is allowed.
- The Play Store install path cannot be exercised until Noor is published on Google Play.
- The Hijri date follows Umm al-Qura; months decided by local moon sighting can differ by a day (user adjustment ±2).
- The watch's compass, bezel counting, haptics, own location, tiles and complications are tested only in software;
  the list of what needs a real watch is in [WATCH.md](WATCH.md#needs-a-real-watch).
