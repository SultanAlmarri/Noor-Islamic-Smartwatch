# Handover: Noor Islamic Smartwatch

Written 6 November 2026, at version 0.8.0 (commit after `fc2854b`), when development moved from a Claude chat
workspace to Claude Code. It records what exists, how it came to be, the decisions behind it and what remains open,
so work can continue without rebuilding or re-deciding anything. Rules for working on the project are in
`/CLAUDE.md`. Each part is described in detail in the other files in `docs/`.

## 1. State at handover

- `main` is clean and pushed. CI (`Android build and tests`) passed for 0.8.0, and `dev-latest` serves the 0.8.0 APKs.
- Test counts at 0.8.0: `core/prayer` 73 (1 skipped by design: a research assumption for Singapore), `alerts` 10,
  `app` 26, `wear` 22. All pass.
- Nothing has been tested on a real phone or watch. Every result comes from JVM and Robolectric tests and software
  renders. The owner installs the builds himself.
- The handover itself must not change the product. Verify, read, report. Start new work only when the owner asks.

## 2. History

| When (2026) | Version / commit | What happened |
|---|---|---|
| 3 Nov | before this repo | Built the original **Noor Prayer watch face** for the owner's Galaxy Watch 5 Pro (Watch Face Format v4, package `com.noorface.prayer`). Iterated 1.2.1 → 1.3.2: countdown formatting, Always-On Display, the prayer name stuck on Fajr, prayer-info layout, element sizes. **v1.3.2 works on his watch** and is frozen in `legacy/` |
| 4 Nov | research → `c518140` Phase 1 | Owner's "premium ecosystem" brief: accuracy first. Dubai IACAD research (`accuracy/`): official data from 2014 to 2026, conventions deduced, blind test frozen. Prayer engine (`core/prayer`, NREL SPA port), phone app foundation, legacy face preserved |
| 4 Nov | `fd6e757` Phase 3 | Wear OS app, phone↔watch Data Layer sync, tile, complication, Watch Face Push |
| 4 Nov | `caf8b42`, `ff6f93b`, `b5408f7` | Today screen browses any date 2021–2035 with a dual calendar; Qibla compass; Dulook DXB recording used as a regression check |
| 4 Nov | 0.3.0 `1cf2e54` | Phone-to-watch setup: watch detection, opening the Play Store on the watch, face activation from the phone, watch status reports |
| 4 Nov | 0.4.0 `a87aab7` | Worldwide location (precise or approximate naming, offline gazetteer of about 34,000 places), authority registry, bundled official timetables (Dubai IACAD, Singapore MUIS) |
| 4–5 Nov | 0.5.0 `d5842ae` | Adhan and prayer alerts: per-prayer type and sound, imported sounds, phone, watch or both; licensed Adhan recordings and original sounds |
| 5 Nov | 0.6.0 `22058db` | Design transformation of every screen: "the sky is the clock" (live sky colour and sun path on Today), follow-the-sun appearance, redesigned Qibla, Adhan, Watch, Settings and onboarding |
| 5 Nov | 0.7.0 `3626f47` | Watch experience: standalone setup, Qibla, tasbih, Hijri calendar, two tiles, four complications, Ongoing Activity |
| 5 Nov | not committed | A second whole-app visual redesign was started, then **stopped by the owner and fully reverted** (see section 4) |
| 6 Nov | 0.8.0 `fc2854b` | Home screen only: a living natural scene built on the sun path, with drag-the-sun interaction. Every other screen pixel-identical to 0.7.0 |

## 3. What exists now

### Phone app (`app`)

Bottom tabs: **Prayers** (Today, the home screen), **Qibla**, **Adhan**, **Watch**, **Settings**. Also onboarding,
the location screen (0.9.7: search, map, coordinates, country → city → area; [LOCATION.md](LOCATION.md)), the accuracy/source page, and the Adhan sub-pages (prayer page, sound library, My sounds).

- **Home (Today)**: the next prayer and a live countdown over a scene of the real sky at the user's place and moment
  (details in section 5); a date bar with arrows, a calendar sheet and "Today"; a pager of days from 2021 to 2035
  with the day's timeline (Fajr, Shuruq, Dhuhr or Jumu'ah, Asr, Maghrib, Isha); an "Official timetable" badge where
  one applies; a source footer.
- **Location**: automatic (fused location, precise or approximate, named offline) or a chosen city; follows travel;
  works offline.
- **Authorities**: chosen by country and region (`docs/AUTHORITIES.md`). Bundled official timetables are used where
  they exist: Dubai IACAD; Singapore MUIS, refreshed from data.gov.sg at most weekly.
- **Qibla**: Vincenty bearing on WGS-84, true north via the World Magnetic Model, accuracy meter, calibration guide.
- **Adhan and alerts**: `docs/ALERTS.md`. "Test this alert" runs the real alarm path, which is how to check on a
  device.
- **Watch tab**: detects the watch and walks through three steps (Noor on the watch, prayer settings, Noor watch
  face), each confirmed by the watch itself.

### Watch app (`wear`)

`docs/WATCH.md` covers: home with countdown, Qibla, tasbih (tap or bezel), Hijri calendar, settings, on-watch setup
(own location or city search), two tiles, four complications, Ongoing Activity during an Adhan, and the Noor face
packaged from v1.3.2's resources for Watch Face Push (Wear OS 6), validated at every build. The watch keeps working
without the phone, using the last configuration or its own setup.

### Prayer engine and accuracy (`core/prayer`, `accuracy/`)

- NREL SPA port, agreeing with pvlib to 0.007 s on 37,254 Dubai event times.
- Dubai profile "C1": 527 of 588 official IACAD times exact; the other 61 differ by exactly 1 minute and are still
  **unexplained**. No date-specific adjustment is used. `PrayerEngineTest.iacadOfficialAgreementIsAsDocumented` locks
  these numbers. Full detail in `docs/PRAYER_ACCURACY.md`. 16 Nov 2026: shown to be beyond any single calculation rule
  (even Dhuhr's residuals spread over 65 s; simpler ephemerides and refits do no better on unseen days); exact times
  need IACAD's own table. Awqaf profile refitted to the UAE calendar for Abu Dhabi (96.2%, 12/12 on Awqaf's website).
  Every authority's agreement with its own table: `accuracy/results/EVIDENCE.md`.
- Blind test: predictions for Dec 2026 – Jun 2027 are frozen. `iacad-monthly.yml` scores each new IACAD month and
  commits the result, so pull before you push.
- Hijri: Umm al-Qura with a ±2-day user adjustment. It can differ from the UAE calendar by a day.

### Phone ↔ watch

The phone resolves everything into one `WatchConfig` and publishes it on the Data Layer. The watch calculates with
the same engine, so the times match to the minute. Both apps must carry the same package name and signature
(development key in `signing/`). Details: `docs/ARCHITECTURE.md`, `docs/WATCH.md`.

## 4. Design history and the owner's taste

- The owner wants a premium, minimalist, refined, **Apple-inspired** look that keeps Noor's own Islamic identity:
  gold accent, Kufi type for Arabic, sky colours from the real sun. `docs/DESIGN.md` is the design reference.
- 0.6.0 redesigned every screen, and the owner liked it, above all **the sun-path concept** on the home screen.
- On 5 November he asked for another redesign of the whole app. Partway through, he narrowed it: **only the home
  screen may change; every other phone page must stay exactly as it was**, with the same layouts, colours,
  typography, navigation and components. All non-home changes were reverted (never committed), and 0.8.0 was checked
  by pixel-comparing every non-home render against renders taken beforehand. Only screens that show the live clock
  (the watch preview and the Adhan page's next-alert line) differ, and only in the time they show. Treat the non-home
  screens as finished unless he asks for changes.
- Home-screen direction (his words, summarised): build on the sun path rather than replace it; beautiful, immersive,
  atmospheric, a natural environment that evolves through the day (sky, sunlight, clouds, atmosphere, scenery),
  interactive elements that make it feel alive; **natural only, no man-made objects, no people**; it must complement
  the prayer information, not compete with it; performant, readable, accessible.
- Countdown format, from the watch-face days and applied everywhere: no leading zero on hours; two-digit minutes
  when hours are shown (`1:07:35`), otherwise no leading zero (`7:35`); no seconds where the display updates once a
  minute (Always-On).

## 5. The home screen (0.8.0) in brief

Files: `app/src/main/java/com/noor/app/ui/today/TodayScreen.kt` (layout, header, drag-the-sun gesture, timeline),
`LivingSky.kt` (the scene), `HomeSky.kt` (per-prayer sky discs on the timeline). The old `components/SkyBackdrop.kt`
was removed; only the home screen used it. Full description: `docs/DESIGN.md` ("The home screen").

- **Layers, far to near**:
  - sky colours from `SkyPalette`, stars, a faint Milky Way, a rare meteor, and the moon by Hijri day on the sun's arc;
  - soft clouds lit by the time of day, drifting;
  - the sun's halo, rays and path;
  - the land, by `Terrain` (dunes for arid countries, mountains and hills elsewhere; fixed per place), with mist at
    dawn and rim light at golden hour, its nearest ridge fading into the page;
  - the night path, prayer markers (the next one has a breathing gold ring), and birds at dawn and dusk.
- **Drag sideways** across the sky to scrub the sun through the day:
  - it catches on each prayer with a haptic tick;
  - the header shows the elevation, the prayer, the clock time and how far away it is;
  - it springs back to now on release.
- **Performance**: the scene changes per minute, not per second; the paths are cached; the ambient clock runs at about
  30 Hz and pauses off screen; all ambient motion is off under "Remove animations"; short screens (under 800 dp) get a
  compact layout.
- **Not yet seen on a device**: the motion, haptics, frame rate, battery use, and how the soft gradients look on a
  real GPU.
- **Tests**: `LivingSkyTest` (logic), `TodayDesignTest` and `TodaySmallDesignTest` (renders).

## 6. The owner's requirements, and what is still open

From his briefs (paraphrased). **Do not start any of this during the handover.** It is listed so nothing is forgotten.

| Requirement | Status |
|---|---|
| Prayer times exact to the minute against the official local timetable, starting with Dubai; global correctness; no faked accuracy | Engine done; Dubai 89.6% exact, the rest ±1 min, unexplained. Ongoing: blind test. Other authorities use published parameters; most are not yet validated against their own tables (UAE Awqaf provisional 91%) |
| Automatic GPS location, travel updates, time zones, offline-first, manual override | Done; awaiting device test |
| Simplest possible phone-to-watch install | Done within platform limits (a phone cannot install a watch app; the Play Store on the watch can be opened from the phone). One-tap install works only once Noor is on Google Play |
| Date navigation over ten years, dual calendar, "Today" | Done (2021–2035) |
| Accurate Qibla compass with accuracy information and calibration guidance | Done; awaiting device test |
| Complete Adhan system: library, separate Fajr choices, custom sounds | Done; awaiting device test |
| Premium Apple-inspired design | 0.6.0 (all screens) plus 0.8.0 (home) |
| **Watch-face customisation studio**: live preview editor for positions, sizes, fonts, colours, themes, profiles and AOD, keeping the v1.3.2 fonts, colours and icons; no fake controls | **Not started.** The README calls it the "next stage". Watch Face Format is declarative, so check what is genuinely possible before promising anything |
| Pre-prayer reminders | Built in 0.9.12 (section 17) |
| Quiet hours, Jumu'ah reminders, mosque-timetable comparison, weekly timetable view | Not built (from the first brief; Jumu'ah is shown on Fridays) |
| Real-device testing on the Galaxy Watch 5 Pro and a phone | **Not done.** Checklists: `docs/WATCH.md` ("Needs a real watch"), `docs/ALERTS.md`, `docs/ARCHITECTURE.md` (limitations) |
| Commercial release on Google Play and the Galaxy Store | Not started: needs a private upload key with Play App Signing (never in the repo), a privacy policy, a store listing and a distribution plan |

Smaller known limitations are in `docs/ARCHITECTURE.md` ("Known limitations") and `docs/WATCH.md` ("Not done").

## 7. Outside this repository (keep safe, never commit)

- **`noor-release.jks`**: the signing key of the original watch face v1.3.2. Without it, the installed face cannot be
  updated in place. The owner holds copies in his backups: the complete archive
  `noor-watchface-v1.3.2-full-project.tar.gz` (SHA-256 `9721af4e…c89edc7c`) and the 1.3.2 source zip in
  `Downloads\platform-tools-latest-windows` on his Windows computer. Ask him for it only if the v1.3.2 face itself
  must be rebuilt.
- **The owner's original briefs** (watch-face master prompt, ecosystem brief, comprehensive feature brief, design
  brief, home-screen brief) and his screen recording of the official Dulook DXB app. The data taken from the
  recording is in `accuracy/data/dulook_dxb_recording_2026.csv`; this document and `CLAUDE.md` summarise the briefs.

## 8. Installing builds on the owner's devices

- **Phone**: open the phone link on the phone, download, open, and allow installs from the browser once. It installs
  over the previous build because the signing key is the same.
- **Watch**: the owner uses `adb` from the `platform-tools` folder on his Windows computer over wireless debugging
  (`docs/INSTALL.md`). If `adb` says `more than one device/emulator`, run `adb devices` and then
  `adb -s <watch-address:port> install Noor-watch.apk`.
- The original face v1.3.2 (`com.noorface.prayer`) is a separate app. Noor builds never replace it.

## 9. First session in Claude Code: verify, do not change

1. `git pull`, then read `CLAUDE.md`, this file, and the rest of `docs/`.
2. Set up the toolchain (JDK 17, Android SDK 35 and 36, Python 3). In a Claude Code cloud environment, use the setup
   below.
3. Run the four test commands from `CLAUDE.md`. Expect the counts in section 1.
4. Build both release APKs. Optionally check `aapt2 dump badging`: versionName `0.8.0`, versionCode `8`.
5. Check the latest `android.yml` run on GitHub succeeded.
6. Report to the owner in plain language: what you found, whether everything builds and passes, anything that
   differs from this document. Make no product changes, no version bump and no new features until he asks.

### Toolchain in a Claude Code cloud environment

The cloud VM is Ubuntu 24.04 with JDK 21. This project needs JDK 17 and the Android SDK. The SDK is downloaded from
`dl.google.com`, which the default "Trusted" network level may not allow. Set the environment's network access to
**Custom**, keep the default domains, and add `dl.google.com`. Then use this setup script:

```bash
#!/bin/bash
set -e
apt-get update -q && apt-get install -y -q openjdk-17-jdk-headless unzip
export ANDROID_HOME=/opt/android-sdk
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  mkdir -p "$ANDROID_HOME/cmdline-tools" && cd /tmp
  # If this file name has changed, take the current Linux "command line tools" link from developer.android.com/studio
  curl -sSLo clt.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  unzip -q -o clt.zip -d "$ANDROID_HOME/cmdline-tools" && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null || true
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-35" "platforms;android-36" "build-tools;35.0.0" "build-tools;36.0.0"
```

Also add the environment variable `ANDROID_HOME=/opt/android-sdk`. If the SDK still cannot be installed, rely on
GitHub Actions for builds and tests, and say so in reports.

## 10. After the handover: the approved plan (6 November 2026)

The owner approved this plan in full and asked Claude Code to carry it out end to end, deciding technical and design
questions itself. Each phase ships as its own version, with renders to review, and keeps every other screen unchanged.

| Phase | Version | Content | State |
|---|---|---|---|
| 1 · Adhan reliability | 0.9.0 | Adhan plays like an alarm (also on vibrate); never fails silently (default Adhan, then a backup channel whose sound Android plays itself); Alert history with Share report; emulator end-to-end test in CI | Done in code and on emulators; **phone test pending** (`docs/ALERTS.md`, "Testing on a phone") |
| 2 · Language separation | 0.9.1 | English mode entirely English, Arabic entirely Arabic (no second-language names, tasbih transliterated in English), on phone, watch and notifications; automated script-mixing check | Done; checked on 54 phone and all watch renders. Exceptions kept on purpose: the Kufi logo, device, licence and product names, web addresses, credited recordists. Known limit: a place with no Arabic name in the gazetteer shows its Latin name |
| 3 · Home screen | 0.9.2 | All five prayers visible without scrolling; no "Official timetable" badge or source line (method moves to Settings); fix the midnight star/cloud edge and the sun path cutting through mountains; a truer sky (sun-side glow, Earth's shadow, Belt of Venus, twilight steps); a < 1 s opening time-lapse | Done (renders and tests); motion, smoothness and battery need a phone |
| 4 · Persistent notification | 0.9.3 | Ongoing notification: next prayer, time, live countdown with seconds (system chronometer, no wake-ups), Hijri date, place; updated at each prayer, midnight and on changes | Done (tests and render); needs a phone to see it in the real shade |
| 5 · Calendar, Settings, Qibla | 0.9.4 | Gregorian/Hijri switch in the date picker; Settings in clearer groups with search and the method choice; Qibla accuracy box of fixed height with hysteresis, mini meter in the calibration tips (three levels kept: the sensor is too coarse for four) | Done (tests and renders); the compass behaviour itself needs a phone |
| 6 · Adhan library | 0.9.5 | Much larger, diverse collection (countries, regions, mosques, reciters) from verified licensed sources; browse, search, preview, compare, favourites; Random Adhan; more alert sounds | Done: 18 Adhans from 9 countries (was 7 from 6), 14 alert sounds (was 7), library with search, regions, favourites and previews, Random from favourites. Every recording found on Commons was reviewed; growing further needs the owner (see below) |

Owner decisions: scenery stays artistic and offline (no weather service); build the library from the best available
licensed sources and explore ways to obtain more (famous reciters need permission from rights holders); Claude Code
runs every test it can and guides the owner, in simple steps, through tests that need his phone.

Owner action, done: GitHub's default branch is now `main` (checked 8 November 2026), so the monthly blind test runs
on its schedule (first scoring due once IACAD publishes December 2026).

Growing the Adhan library further (needs the owner):

- **Freesound** holds many more freely licensed Adhan field recordings (CC0 and CC BY: Istanbul, Cairo, Jerusalem,
  Marrakech and more). Its API needs a free personal key: the owner registers at freesound.org and pastes the key into
  the secure form Claude Code offers (`request_credential`); it is never put in the repository. Only CC0 and CC BY
  would be used (no "non-commercial" licences, since a store release is planned).
- **Famous muezzins** (the Haramain, well-known reciters) are copyrighted by broadcasters or labels. They can only be
  added with written permission from the rights holder, or by commissioning recordings; both are the owner's business
  decisions.

## 11. Home sky, opening, scrubbing and Qibla (0.9.6, 7 November 2026)

The owner asked for a dramatically more beautiful, immersive and realistic home screen (top priority), a rethought
opening, smooth transitions when dragging the Sun past Fajr, Shuruq, Maghrib and Isha, and a Qibla accuracy box that
changes at once. Done as follows (details in [DESIGN.md](DESIGN.md#the-home-screen)):

- **Rendering**: the sky is now computed by a physical model (`Atmosphere.kt`: single scattering by air, haze and ozone
  over a round Earth with its shadow, daylight white balance, twilight exposure, filmic tone curve) into a small table
  per moment, off the main thread. On Android 13+ two AGSL shaders (`app/src/main/res/raw`) draw the sky (Sun, moon
  with its real phase, stars, Milky Way, cirrus, cloud banks, cumulus lit by marching light through them) at reduced
  resolution in a cached layer, and the land (mountains and wooded hills, or dunes with lit and shaded faces; haze,
  rim light, cloud shadows, mist) at full resolution. Below Android 13 the Canvas renderer draws the same computed sky.
- **Readability**: a graduated darkening keeps white text at 4.5:1 (3:1 for the large countdown) at every Sun height,
  tested; the Sun itself is never dimmed.
- **Opening**: two to three seconds, from the start of the current prayer's time to now (fade up, Sun runs and
  settles, clouds run fast then slow, land rises, path and prayers draw in); brief fade if seen in the last half hour;
  a touch takes over.
- **Dragging**: soft detents instead of snapping, a quick spring instead of jumps, twilight given more width (measured:
  peak colour change per pixel about a third lower), prayer marks fill gradually, no on/off switches in the lighting.
- **Qibla**: the hold (1 s, 0.6 s in the tips) and the fades are gone; the level shown is always the latest reading's;
  the magnetometer is read at the heading's rate. `QiblaAccuracyTest` proves the change appears on the next frame.

How it was checked: unit tests (sky model contrast and continuity, detents, Qibla), software renders of the Canvas
renderer, a browser bench that compiles the same shader files (WebGL, headless Chromium) for whole-day contact sheets,
and the `home-sky.yml` workflow on Android 14 and 15 emulators (the GPU shaders compiled and drawn by Android itself,
photographs through the day, recordings of the opening and of a drag, the Qibla box with injected magnetic fields).
Emulators draw with a software GPU: the pictures are faithful, but frame rate and battery use on a real phone are not
measured yet. The first emulator run found that Android refused the first sky shader ("program is too large": SkSL
unrolls loops and inlines calls, limit ~100 000 operations); the clouds were rewritten to ~44 000 and guarded by
`SkyShaderSizeTest`. A slow phone steps the sky down by itself (`SkyQuality`): lower resolution, then the Canvas sky.

Still needs the owner's phone: smoothness of the opening and of dragging, battery use with the home screen open, the
look on a real OLED screen, and a real compass near metal (the emulator check injected magnetometer readings).

## 12. Countdown, notification, Qibla, Adhan, location, Sun marks (0.9.7, 7 November 2026)

Phone app only (the watch is unchanged). What the owner asked, and what was done:

- **Countdown − / +** (`core/prayer` `Countdowns`): before a prayer "−1:23:45"; once it has come, "+04:12" since it
  began, for a while, then the next prayer's "−". How long: Fajr 25 min, Shuruq 15 (the time after sunrise before
  prayer is allowed), Dhuhr, Asr and Isha 20, Maghrib 10 — about the wait between Adhan and iqama in most mosques, as
  prayer apps that show elapsed time do; it ends earlier if the next prayer comes first. The home screen and the
  persistent notification use the same function and format (h:mm:ss, or mm:ss under an hour, as Android's own
  Chronometer writes it); a test compares them at every 97 s over two days across midnight.
- **Notification**: Android's own Chronometer ticks the seconds, always counting from the prayer's time (it writes
  "−00:17" before it; "+04:12" after it, with Noor's plus); rebuilt half a second after each change and at midnight. If
  the rebuild comes late, it passes through "00:00" (an emulator run showed the first design, a count-down with
  Noor's own minus, reading "−−00:01" for a moment; fixed and tested on the Chronometer's text). Collapsed (Android allows 48 dp): prayer and time with the large countdown, then the Hijri date and the
  place on one line that shrinks to fit (the date first, so only an extremely long place name can be shortened there).
  Expanded: the place and the date each on their own lines, wrapped, never cut. Renders: `55_status_notification_*`.
- **Qibla flicker**: a reading near a limit crossed it many times a second. Now (phone only, `CompassTracker`) the
  field strength, the sensor's estimate and the tilt are averaged over 0.1 s, a level gets worse at once at the same
  limits, and better only once clearly past them (field 12 %/21 %, estimate 8.5°/21°, flat 25°); no timer. The label
  has a fixed-width slot so the meter does not move. Tests: noisy readings at each limit (≤ 1 change in 10 s, where
  judging each reading alone changes 50+ times), and real changes shown within 0.1 s (0.25 s for a 35° estimate jump).
- **Adhan stopping after 1–2 s** (the owner's report: Samsung Fold, Android 17, every scheduled entry "played 0 s",
  tests fine): Android 17 restricts audio started from the background, and the player stopped on any loss of audio
  focus. Now: prayer alarms are alarm-clock alarms (`setAlarmClock`, which Android treats as user-visible), the Adhan
  notification has a full-screen alert (`AdhanAlertActivity`, over the lock screen, with Stop; the emulator showed it
  never opened while the notification was marked "silent", which Android never lets interrupt: fixed, and
  `AdhanFullScreenTest` fails on the old code), the service waits until
  it is really in the foreground before starting the sound, a focus loss no longer stops the Adhan (only a phone call
  does), and an early end or player error resumes where it was (up to 3 times). The alert history now records the
  reason an Adhan ended. Checked on Android 14 and 15 emulators with a real scheduled prayer alarm (clock moved to just
  before the prayer, Noor's process killed, screen off, Doze): the full test Adhan plays (31.5 s), even with audio
  focus refused. The Android 17 emulator image does not run reliably on GitHub's machines (its system services drop
  out after boot), so Android 17 itself is checked only on the owner's phone: after installing, the alert history
  should show "played" with the whole duration at the next prayer.
- **Location**: redesigned completely ([LOCATION.md](LOCATION.md)).
- **Sun marks and the black Sun** (committed earlier the same day): Shuruq and Maghrib marks exactly where the drawn
  path meets the horizon (the Sun's upper edge with refraction), Fajr and Isha below ground at the Sun's real
  depression; the land opens a little where the Sun rises and sets so it is never hidden; the Sun's disc colour comes
  from its light through the air (it reddens and dims, never black). `SunMarkTest` covers five cities from Reykjavik to
  Jakarta, three dates and two screen sizes.

Evidence: unit and Robolectric tests (counts in the release notes), software renders in `app/build/screenshots`, the
`device-alerts.yml` emulator runs, and `phone-preview.yml` (Android 15 emulator photographs of the countdown before and
after a prayer, the notification, the location screens with real satellite imagery, the Qibla box held at its limit,
the full-screen Adhan), published to the `phone-preview` pre-release.

On the emulator, at a prayer's time the notification switched from "−" to "+" 5 to 10 seconds late (showing "00:05"
meanwhile, never a wrong sign); the device log shows nothing wrong, the emulator was slow (software GPU, constant screen
captures). On a phone the switch should come within about a second.

Tests at 0.9.7: `core/prayer` 97 (1 skipped by design), `alerts` 14, `app` 46, `wear` 22; all pass.

Still needs the owner's phone: the scheduled Adhan on Android 17 (the decisive check), the full-screen Adhan over the
lock screen, the notification's switch at a prayer's time, map gestures and imagery speed, the phone's geocoder
results, and the compass near metal.

## 13. Notification digits, location regions, smooth map, scenery, night sky, clouds, the watch face (0.9.8, 8 November 2026)

What the owner asked, and what was done:

- **Notification digits** (the owner's photo: Noor in English, the phone in Arabic, the countdown in Arabic-Indic
  digits). Three causes, all fixed: (1) Android's Chronometer writes its digits in the phone's language and cannot be
  told otherwise; now, when the phone's digits differ from Noor's, Noor writes the countdown itself (`StatusTicker`:
  once a second, only while the screen is on). (2) To know the phone's language Noor must ask Android
  (`LocaleManager`): on Android 13+ the language chosen in Noor is applied to its whole process, so the process's own
  configuration said "English" on an Arabic phone (found on the emulator: Noor in Arabic on an English phone showed
  Western digits). (3) Noor's formatter wrote numbers in the process's default locale and only ever converted Western
  digits to Arabic-Indic, never back (found on the emulator: "−٣:٠٤:٢٣" with Noor in English on an Arabic phone); every
  formatted number, on the phone and on the watch, is now normalised to the chosen digits. Tests: every combination of
  phone and Noor digits (`StatusNotificationTest`), the formatter under ar-SA, ar-EG, fa-IR and en-US default locales
  (`FormatterTest`, `WearTextTest`), and Android 15 emulator photographs and logs (`phone_098.sh`). The emulator's
  language switch is not always complete (sometimes the status bar stays half English), so the decisive check is the
  owner's phone.
- **"Next prayer" twice** in the expanded notification: the header line Android draws already says it; the layout's
  own caption is gone (the design is otherwise unchanged).
- **Time since each prayer** (the "+" after a prayer): longer, and now with a switch (Settings → Time since each
  prayer). Fajr, Dhuhr, Asr and Isha 30 minutes, Maghrib 15, Shuruq 20. Why: the "+" should last while a person is
  plausibly still between the Adhan and the end of the congregation. The wait from Adhan to iqama is commonly about
  20–25 minutes at Fajr and 15–20 at Dhuhr, Asr and Isha, and short at Maghrib (about 5–10); the prayer itself takes
  another 5–10 minutes. 30 / 15 covers the iqama wait and the prayer in most
  mosques without lingering into the next part of the day. Shuruq's 20 minutes is about how long after sunrise the Sun
  takes to rise "a spear's length", when the forbidden time ends and Duha may be prayed. It always ends earlier if the
  next prayer comes first.
- **Arabic Settings title** (الإعدادات's last letter dropping): the screen titles used negative letter spacing, which
  breaks Arabic joining; Arabic titles now have none.
- **Location: country → state/emirate/region → city → area** ([LOCATION.md](LOCATION.md)): for countries with many
  places, the country opens on its largest cities and its regions (emirates, states, governorates, provinces,
  regions: named as each country does).
- **Map** (no dark tiles while panning and zooming): one tile cache for the whole app (kept between screens), tiles
  fetched nearest the centre first by six workers, old requests dropped as the view moves, the parent tile (up to six
  levels up) or the children shown while a tile loads, and a zoom level that changes with hysteresis.
- **Home scenery** (Settings → Home scenery): Automatic (by place: high places and alpine countries mountains,
  islands the sea, arid countries dunes, the rest hills; removed in 0.30 at the owner's word, the dunes are the
  default), or Dunes, Hills, Mountains (snow on the summits) or Sea
  (water mirroring the sky, the Sun's glitter and the moon's glade, a beach).
- **Night** ([DESIGN.md](DESIGN.md#the-home-screen)): the real sky for the user's place and the moment shown, 1,600
  catalogue stars, the Milky Way where it is, moonlight on the sky, clouds and land by the moon's phase, airglow,
  shooting stars.
- **Clouds**: real cumulus, rendered offline as volumes and relit on the phone for the Sun or the moon; sharper and
  cheaper to draw. Checked on Android 14 and 15 emulators (`home-sky.yml`: the GPU shaders compiled and drew every
  moment).
- **Watch face** ([WATCH.md](WATCH.md#the-noor-watch-face-098)): the error in the owner's photo ("The maximum number of
  attempts to set the watch face as active has been reached") came from the watch app asking Wear OS again to make its
  face active; Wear OS allows that once per app. It now asks at most once and otherwise guides the user to pick Noor
  on the watch. The face the watch app installed was still the 1.3.2 design; there is now a new Noor face (Horizon,
  Dial, Minimal, in five colours; the original stays available) that shows Noor's own data through Noor's
  complications. A watch-face editor on the phone's Watch page (and on the watch) chooses design and colour; the watch
  replaces the face in place, so it changes at once. After the watch app is updated, an older Noor face is replaced
  with the new one automatically.

Evidence: unit and Robolectric tests (counts below), software renders in `app/build/screenshots` and
`wear/build/screenshots`, all 16 watch faces validated by Google's Watch Face Push validator at every build, the
`home-sky.yml` (Android 14/15), `phone-preview.yml` (`phone_098.sh`, Android 15) and `watch-face.yml` (Wear OS 6.0
emulator: the watch app installs the face, makes it active and switches designs in place; photographs) runs, published
to the `home-sky-preview`, `phone-preview` and `watch-face-preview` pre-releases.

Tests at 0.9.8: `core/prayer` 101 (1 skipped by design), `alerts` 14, `app` 53, `wear` 29; all pass.

Still needs the owner's devices: the notification's digits on the owner's phone in Arabic (the emulator's language
switch is not always complete), the Noor face on a real watch (it is installed, activated, filled with Noor's data
and switched between designs on a Wear OS 6.0 emulator; Samsung's One UI 8 Watch may differ), the face's ring and
seconds over a full day, the phone editor's "Show on my watch" over Bluetooth, and the new clouds and night sky on a
real phone's GPU.

## 14. Clouds from photographs, weather, scenery, speed (0.9.9, 8 November 2026)

What the owner asked (phone app only; the watch app was not part of this round): 0.9.8 started with nice clouds,
then after a few seconds switched to old, poor clouds with bad performance; the clouds looked like rectangles, few,
bland, and bigger than the mountains; the hills and the beach looked like artifacts. Later: much more variety —
isolated clouds, clusters, broken and layered skies, overcast, towering storms, lightning, rain, rain shafts and virga —
evolving naturally through day and night, at a realistic scale and perspective.

What was found and done:

- **The switch to the old clouds** was the app protecting itself: 0.9.8 drew the star picture on the main thread
  nearly every frame during the opening and while dragging at night, and computed every cloud for every pixel of the
  sky 15 times a second; the frames slowed, and the quality guard switched the phone to the old Canvas renderer and
  remembered it. Now the stars are drawn in the background, the guard only lowers the resolution (never switches
  renderer, and starts afresh under a new key), and the clouds left the sky shader (about 21 600 → 15 000 operations,
  the new overcast and cloud-layer parts skipped when the weather has none); the sky shader redraws once a second by
  day instead of 15 times (4 times under an overcast, 15 at night for the stars). The emulators draw on the CPU, so
  their frame times say nothing about a phone's GPU; how smooth it is must be judged on a phone.
- **Clouds** ([DESIGN.md](DESIGN.md#the-home-screen)): real clouds cut out of public-domain and CC0 photographs
  (`tools/sky/photo_clouds.py`, `tools/sky/photos/manifest.json`), placed in true perspective (6 to 110 km away), lit
  by the moment with one colour matrix each, the same on every phone (Canvas sky included). The computer-generated
  clouds tried first in this round were dropped: the owner rightly found them unrealistic.
- **Weather**: a character for each day and place, evolving hour by hour; clusters, layers, overcast, storms with
  lightning, rain, rain shafts and virga (`Weather`, `CloudField`, `CloudLayer.kt`).
- **Grey boxes**: the text-readability limit dimmed any cloud behind the text to grey; clouds now fade out below the
  text instead.
- **Time since each prayer**: 30 minutes after every prayer, Shuruq and Maghrib included (the owner's choice; 0.9.8
  had Maghrib 15 and Shuruq 20), on the home screen and in the notification; it still ends earlier if the next prayer
  comes first, and Settings → Time since each prayer still turns it off.
- **Scenery**: hills soft (groves, meadows, round tree crowns near) instead of blocky noise; mountains shaded and
  snowed by altitude (no vertical bands); a plain beach of dry and wet sand; the headland slopes into the sea; gentler
  crest rims; sea glitter sparkles rather than a white blot; land and sea lit flat and grey under an overcast.

Evidence: unit and Robolectric tests (`CloudFieldTest`: every kind of day comes up, a day evolves without jumps,
storms flash, sizes and places, lighting; `CloudAtlasTest`: every cloud whole and where the table says; the shaders'
size and compilation), design-bench renders of every weather and time of day, and the `home-sky.yml` Android 14/15
emulator run (GPU sky, clouds and land drawn by Android itself), published to the `home-sky-preview` pre-release.

Tests at 0.9.9: `core/prayer` 101 (1 skipped by design), `alerts` 14, `app` 58, `wear` 29; all pass.

Still needs the owner's phone: how smooth it feels on a real (and an old) phone's GPU, and how the clouds, weather and
scenery look on a real screen. Phones older than Android 13 get the new clouds and weather but keep the simpler Canvas
land.

## 15. Home-screen widgets (0.9.10, 8 November 2026)

The owner asked for widgets. Three, designed to match the home screen ([DESIGN.md](DESIGN.md#home-screen-widgets-0910-0911)):
**Next prayer** (2×1), **Today's prayers** (4×2) and **Noor sky** (4×2, the home sky in small with the Sun's path and
the prayers). They show the same countdown as the home screen and the notification, in Noor's language and digits,
and update themselves at each prayer, at midnight and every 15 minutes for the picture, without waking a sleeping
phone. Tested with Robolectric on a simulated home screen (`WidgetsTest`: content, Arabic, the phone's other digits,
the next update, pictures); not yet seen on a real launcher.

## 16. The widgets' countdown, as on the home screen (0.9.11, 8 November 2026)

The owner wanted the widgets to show the home screen's countdown exactly: −/+, hours, minutes and seconds, ticking.
0.9.10 already ticked seconds where the phone's digits matched Noor's, but on the owner's phone (Arabic phone, Noor in
English) it fell back to "−1 h 23 min". Now every widget shows "−1:23:45" / "+13:00" with "−1:23" bright and ":45"
quieter, whatever the phone's language: Android ticks it (a Chronometer, so Noor need not run), and Noor's own fonts,
built by `tools/widget/count_fonts.py` from Plex, draw whatever digits Android writes as Noor's digits and leave the
seconds out of the bright copy laid over a quieter one ([DESIGN.md](DESIGN.md#home-screen-widgets-0910-0911)). The
per-minute updates of 0.9.10's fallback are gone. `WidgetsTest` checks the text Android writes ("−1:27:00" at 14:10,
"+13:00" at 15:50 in Istanbul on 4 November 2026), that on a screen it ticks by itself, one second each second with
no update from Noor, the pair shown for each choice of digits and the next update, and saves pictures of each state. The fonts' shaping was checked with HarfBuzz. Not yet seen on a real launcher: whether
every launcher applies a widget's own fonts is the thing to look at on the phone (if one did not, the countdown would
still tick, but in the system font and the phone's digits, with the seconds bright).

## 17. Reminder before each prayer (0.9.12, 13 November 2026)

Started on the owner's PC after 0.9.8 and left unsaved there; saved, moved onto 0.9.11 and finished in the first
session on the PC. Adhan tab → **Reminder before each prayer**: Off (default), 5, 10, 15, 20 or 30 minutes. A
notification "Asr in 15 minutes" (before sunrise "Fajr time ends in 10 minutes"), with the time and the place, in
Noor's language and digits, for every prayer whose alert is on, on the device that alerts; it goes away when the
prayer begins. It uses the device's notification sound and Do Not Disturb, not the alarm stream. Never before the
previous prayer has begun; re-checked when it fires, like the Adhan. The watch acts on it from 0.9.12 (both apps
moved to 0.9.12; earlier watches ignore the setting). Details: [ALERTS.md](ALERTS.md).

Evidence: `AlertPlannerTest` (4 new: setting round trip and old settings unchanged, which prayers and when, never
before the previous prayer, re-check and minutes left) and `AlertSchedulerTest` (2 new, Robolectric: alarms armed
beside the Adhan alarms and cancelled when off or moved to the watch; the notification's channel, English and Arabic
titles with Arabic-Indic digits, singular minute, the sunrise wording, removed when the prayer is called). Not yet
seen on a phone or watch: that the reminder arrives on time on a real device and how it looks in the shade.

Also fixed for building on Windows: `tools/watchface/build_pushed_face.py` now finds `apksigner.bat`.

Tests at 0.9.12 (run on the owner's PC): `core/prayer` 105 (1 skipped by design), `alerts` 16, `app` 59, `wear` 29; all pass.
## 18. Widget countdown on a real phone (0.9.13, 13 November 2026, phone only)

The owner's first look at the widgets on his Samsung phone (Arabic phone, Noor in English with Western digits): the
countdown showed the phone's Arabic-Indic digits ("−١:٤٤") and its seconds as "...", so it looked stuck. Cause: a home
screen builds widgets in a restricted mode in which a TextView does not load an app's font resources, so 0.9.11's
countdown fonts (which drew any digits as Noor's and blanked the seconds of a bright copy) were never used outside the
Robolectric tests; the "..." was the text being cut short. Fix: where the phone writes Noor's digits, Android's
Chronometer ticks the seconds as before (one copy, the phone's light font); otherwise Noor writes the countdown in its
own digits to the minute ("−1:44", "+0:13") and updates it as each minute turns (non-waking alarm, so only while the
phone is awake), as 0.9.10 did but in the home screen's h:mm form. The countdown is never ellipsized. The fonts and
`tools/widget/count_fonts.py` are removed. To get ticking seconds back on such a phone, the owner can choose the same
digits in Noor as the phone uses (or set the phone's numbers to Western, where One UI offers it).

Evidence: `WidgetsTest` (the owner's case simulated: phone writes Arabic-Indic, Noor Western → "−1:27" in Western
digits on all three widgets, "−1:26" a minute later, next update half a second after the minute turns; matching digits
→ Android's ticking countdown; Noor Arabic-Indic on a Western phone → "+٠:١٣"); pictures `90_widget_*_minutes.png`.
Not yet seen on the owner's phone after the fix. Tests at 0.9.13: `app` 59, all pass (other modules unchanged).
## 19. Real-time seconds in Noor's digits on the widgets (0.9.14, 13 November 2026, phone only)

The owner asked for the widgets' seconds in real time, and the numerals always Noor's, whatever the phone's language.
Android's digital clocks cannot do both on a phone whose language writes other digits (above), so the seconds are now
a wheel of Noor's digits turned by an AnalogClock's second hand, seen through a one-label window, and the hours and
minutes a picture Noor draws each minute (partial update, sky pictures untouched). Details and limits:
[DESIGN.md](DESIGN.md#home-screen-widgets-0910-0911-0913-0914). Android 12 or later; older phones keep 0.9.13.

The wheel's drawables are generated: `java tools/widget/SecondsWheel.java` from the repository root (JDK 17) rewrites
`res/drawable/noor_sec_*`, `noor_wheel_*` and `res/values/noor_wheel.xml` (change the size or font there, not by hand).

Evidence: `WidgetsTest` draws widgets and reads the second shown in the window against the real clock (counting up
after Asr, down before it, Western and Arabic-Indic digits, and the owner's case: phone writing Arabic-Indic, Noor
Western), checks the picture of "−1:27" / "+13" pixel for pixel, the minute's update (armed at the minute, partial,
picture untouched), and the old-Android fallbacks. Not yet seen on a real phone: whether Samsung's home screen turns an
AnalogClock's second hand once a second (Android's default) as the emulator-free tests assume, and how the wheel looks.
Tests at 0.9.14: `app` 59, all pass (other modules unchanged).

## 20. The real sky (0.10.0, 14 November 2026, phone only)

The owner's brief (evening of 13 November): "When someone opens Noor, they should see a real place through a window,
at this moment, with a sky more beautiful than they expected." The 0.9 clouds looked flat to him. He asked for
something real and breathtaking, never cartoonish, changing through the day, the night and the year by itself, and
answering to touch; the clouds matter most, and sunrise and sunset must take the breath away. His decisions: a fixed
camera; quality tiers, automatic by default; six sceneries as different as possible, the Pacific Northwest among them
(his favourite); seasons by date and hemisphere; invented "Showcase" weather by default, with real local weather
possible later; Sun, moon and stars true to place and time; only distant birds, nothing man-made; graphics only (no
sound, no live wallpaper yet). Claude Fable 5.2 worked through the night as the maintainer of the home screen's
graphics, free to set CLAUDE.md's rules aside where that clearly made the graphics better, except four: prayer
times and their tests, honest reports, the signing keys, `legacy/`.

**What was built.** A 3D renderer for the home screen, described in [DESIGN.md](DESIGN.md#the-real-sky-010): volumetric
clouds lit by the real Sun and moon, a physical atmosphere, six 3D sceneries with seasons, a weather director, the
real stars and aurora, the whole screen as the window with the day's times on frosted glass, a breath of wind on
touch. The 0.9 sky is untouched and is the fallback ("Classic").

| What | Where |
|---|---|
| Shaders (GLSL ES 3.00), shared by the phone and the design bench | `app/src/main/assets/sky/` |
| Renderer: its own thread, EGL, passes, caches, tiers | `app/src/main/java/com/noor/app/sky/RealSkyEngine.kt`, `RealSky.kt` |
| The moment as the renderer needs it; the weather director | `RealSkyFrame.kt` (`SkyDirector`, `SkyState`, `RealSkyFrame`) |
| Where it joins the home screen | `LivingSky.kt` (`real` parameter), `TodayScreen.kt` (`RealSkyLayer` behind the page) |
| Settings → Home scenery: six sceneries, Sky quality | `SceneryScreen.kt`, `AppSettings.kt` (`Scenery`, `SkyGraphics`) |
| Design bench (the same shaders in a browser) | `tools/sky3d/` |
| Pictures on an Android emulator | `tools/devicetest/real_sky.sh`, `.github/workflows/real-sky.yml` (pre-release `real-sky-preview`) |
| Tests | `app/src/test/java/com/noor/app/sky/SkyDirectorTest.kt`, `SceneryScreenTest.kt` |

**Decisions, and why**

- *A renderer of our own in OpenGL ES 3.0*, not more AGSL: volumetric clouds need 3D textures, several render
  targets and float buffers, and AGSL refuses programs of that size (section 11). ES 3.0 is on nearly every phone
  since 2014; where float render targets are missing the 0.9 sky is used.
- *The camera never moves* (the owner's decision), which is what makes it affordable: the land is found in 3D once
  and only relit; one cloud pixel in sixteen is redone per update; the clear sky is drawn small.
- *The Sun is drawn where the day's path puts it* (0.9's chart), and the direction through the camera lights the
  scene; its colour comes from its true elevation. By day its light falls from the side (where it rose in the morning,
  where it will set in the afternoon), so land and clouds are modelled by light and shade.
- *0.10.0, not 1.0*: nothing of it has been seen on a phone yet.
- *Old scenery choices carry over*: Hills → rainforest, Mountains → red rock, Sea → open ocean, Dunes → dunes;
  Automatic picks by place (Arctic above 60° latitude, dunes in arid countries, ocean on islands, savanna on
  grasslands, red rock for rock or high ground, otherwise the rainforest).
- *Real local weather is not built.* It would plug in at `SkyDirector.at`, which returns the `SkyState` everything
  else draws from.

**Rules of CLAUDE.md set aside** (as the brief allowed), and why

- Rule 5 ("change only what the task needs", the home screen and the scenery screen as they were): the home screen
  is recomposed (scene behind the whole page, times on glass) and Settings → Home scenery now offers six sceneries
  and a quality choice. That was the task.
- The 0.9 guarantee of 4.5:1 for bare white text on the sky does not hold over the real sky: the limits behind the
  text are 0.34 and 0.50 with a deeper letter shadow, because a sky dimmed further looked dull. The guarantee and its
  tests still stand for the classic sky.
- Kept: prayer times and their tests (not touched), honest reporting, the keys, `legacy/`, nature-only scenery
  (rule 10), Palestine (rule 9), no scraping, no unlicensed assets (the renderer ships no pictures or recordings at
  all: every texture is computed on the phone; the six scenery cards in Settings are renders of our own shaders).

**Found on the way**

- `SkyDirector.weather` seeded `java.util.Random` with neighbouring numbers for neighbouring days, which gives nearly
  the same first values: every day of a week got the same kind of weather. The seed is scrambled first now.
- Rays that skim flat ground or water ran out of steps in the land pass and left a strip of sky showing through the
  land (canyon, savanna), and the foot of a far mountain missing. The shortest step now grows with distance.
- Bright scenes were clipped to one tone by the glass; it now dims in proportion.
- In the light theme the white text on the sky would have stood on the cream page for the seconds before the
  scene's first picture: a dusky "waiting sky" now holds its place.
- An overcast day showed blue gaps once heaped clouds stood on flat bases (the noise that shapes them is read in
  columns): where much of the sky is covered the gaps now fill in.
- On this PC `avdmanager` writes sizes in Arabic-Indic digits into an emulator's `config.ini` (the Windows locale),
  which the emulator cannot read; they have to be rewritten in Western digits.

**The owner's PC and emulators.** An Android emulator cannot run on the owner's PC as it is: hardware
virtualisation is switched off in its BIOS ("Virtualization Enabled In Firmware: No"), and without it the emulator
does not start the system (it sat at "offline" using no CPU until it was stopped). The emulator and an Android 14
system image were installed under the SDK (`emulator`, `system-images;android-34;default;x86_64`, about 2.6 GB) and
left there for a later session; the virtual device made for the attempt was removed. With "SVM Mode" enabled in
the BIOS, a device made with `avdmanager` and started with `-gpu host` would draw the real sky with the PC's own
graphics card (far closer to a phone than GitHub's software GPU).

**How it was tested**

- *By eye, in the design bench* (`tools/sky3d`): the phone's own shader files in Chromium (WebGL 2) on the owner's
  PC (a Radeon RX 6900 XT): every scenery at many moments from Fajr to deep night, the director's own weather for
  the coming days in Dubai, storms, rain, overcast, dust, mist, the seasons, both themes, Arabic mirroring, the three
  lower tiers, with the header's text drawn in to judge how it reads. That card is many times faster than any phone:
  the bench shows the look, not the speed.
- *Unit tests*: `app` 67 (the 59 of 0.9.14 and 8 new in `SkyDirectorTest`), all pass; `core/prayer` 105, `alerts`
  16, `wear` 29, unchanged and passing. Both release APKs build.
- *On Android* (GitHub's Android 14 emulator, whose GPU is software, 360x800, Low tier, the dunes): the renderer
  compiled every shader, built itself, drew the land, kept it and loaded it from the cache on the next start, and
  showed the scene inside the Today screen with the times on glass, in the dark and the light theme (log: "Real sky
  built", "Land drawn", "Land from the cache", "Real sky shown: dunes"; screenshots half an hour after sunrise with
  its lit cloud bands, at midday, in the early afternoon, just after sunset and at dusk; the first two of the final
  build). The log's timings say where that emulator's ten minutes per picture go: about 3.5 minutes in the land
  and nearly 5 in the *first* drawing of the scene, which is its shader compiler at work; once compiled, the same
  scene takes it 50 ms and sixteen cloud updates 40 ms. A real phone compiles in its GPU driver instead (and Noor
  keeps the compiled programs), but how long that takes on a given phone is not known: the first start may show
  the waiting sky for a while. The rainforest could not be photographed there: while that emulator compiled its
  land shader the Android system around it gave up and restarted ("The system died"), as it had at a larger screen
  size. Earlier in the night the old home-sky test, which closes the app after 20 seconds, did so three times before
  a first picture: the three-starts guard switched to the 0.9 sky, as designed.
- *GitHub's runs on `main`* (three pushes, the last `fb71184`): every test, both APKs, the watch face validation,
  the Adhan on Android 14 and 15 emulators, and the 0.9 sky's emulator test (which now asks for "Classic") passed
  each time; the download links carry the last build.

**Not tested: any phone.** Unknown until the owner opens it: the speed, the battery use and warmth, the look on a
real screen, whether a real phone's GPU driver (Adreno, Mali, Xclipse) accepts every shader (if one does not, the 0.9
sky is shown), the first start's wait while the shaders are compiled (later starts use the cache), the breath of wind
and dragging the Sun over the new scene, TalkBack, Arabic and the light theme on a device.

**Open work**

1. The owner's phone first. `adb logcat -s NoorRealSky` shows the GPU, the tier, how long the land and each picture
   took ("Picture: scene N ms, finish N ms"): tune the tiers (`RealSky.Tier`, `RealSky.guess`) from that.
2. Real local weather as an option (at `SkyDirector.at`).
3. Ideas not built: a long press that fast-forwards the day; each prayer's own sky sign; rainbows, Sun dogs, meteor
   showers on their dates; the widgets and the notification still use the 0.9 pictures.
4. Known weak spots: the foregrounds under the glass are plain (the rainforest's bluff, the savanna's grass); cloud
   edges show a fine stipple, coarser at the Low tier; the emulator pictures are too few and too small to judge
   anything but that it runs.

## 21. The real sky from pictures of real places (0.11.0, 14 November 2026, phone only)

The owner opened 0.10.0 and was "severely disappointed": the sceneries "bland and empty... lifeless", the clouds
"absolutely disgusting", "the sun doesn't even appear". His brief for 0.11: "completely redo everything... I want the
app to look like real life... indistinguishable from real life", six sceneries (no savanna), complete freedom to use
his PC and the web, as much time as needed; the same four untouchable rules as in section 20. Through the day he
judged previews and gave these decisions, all in force:

- **Photorealism is judged against photographs**, by him. "Nothing should look flat and artificial. It should have
  depth and look photorealistic." Whatever was shaped by formulas he called fake at once (0.10's land and clouds, a
  first procedural beach, the first noise clouds of 0.11).
- **Natural skylines.** "What I don't like is cutting mountains in order to have the sunrise and set on the
  ground... make everything look natural." A level sunrise is fine where the place has one.
- **Exact times all the same**: he asked for "a clever solution" (below: the Sun's path stands on the skyline).
- **Beauty first by default**: seasons and the true stars for the place are switches in Settings → Home scenery,
  both off by default ("by default it should show the most beautiful views that app has to offer").
- **The beach**: real sand colour, waves that come in on the shore, no rocks in the way of the sunrise, depth.
- Do not make dialogs pop up on his screen (downloads are fetched with curl, not through a browser's save dialog).

**What 0.11 is.** Everything that does not move is rendered once, offline, as a film would render it, through
Noor's fixed camera under a set of unit Suns, and the phone only relights and composes those pictures; what moves is
drawn live (sky, Sun, Moon, stars, water, waves, birds, weather). [DESIGN.md](DESIGN.md#the-real-sky-011) describes
what is seen and how it is put together; `tools/scenery/README.md` is the brief a scenery must meet.

| What | Where |
|---|---|
| Baking: the framework, one script per scenery, clouds, the night sky | `tools/scenery/` (`bake.py`, `skybake.py`, `<scenery>.py`, `sky_low.py`, `sky_high.py`, `nightsky.py`, `geotiff.py`, `lift.py`) |
| Every source and licence | `tools/scenery/sources/*.md` |
| The pictures the app ships | `app/src/main/assets/sky2/land/<id>`, `.../clouds/<id>`, `.../night` |
| Shaders (GLSL ES 3.00), shared with the bench | `app/src/main/assets/sky2/*.frag`, `*.glsl` |
| Renderer, sceneries and tiers, the moment and the weather director | `app/src/main/java/com/noor/app/sky/` |
| Design bench (the same shaders on the same pictures, WebGL 2) | `tools/sky3d/` (`python tools/sky3d/serve.py`, then `/tools/sky3d/index.html`) |
| Blender 4.5 LTS, downloads, work files (not in the repository) | `%USERPROFILE%\ProjectMinhad\NoorTools` (`blender-4.5.16-windows-x64`, `assets`, `work`) |

**The six sceneries, and what each is made from**

| Scenery (`Biome` id) | The place | Real data | Still made by formula |
|---|---|---|---|
| Arabian dunes (`dunes`) | a sand sea | none exists at this scale: a Werner sand-transport simulation | all of it; the far ranges are unbroken |
| Pacific Northwest (`pnw`) | a lake under Mount Rainier | USGS elevation model (the mountain), Poly Haven scans (stones, logs, ferns, bark, twigs) | tree trunks and branching, the shores' outlines |
| Arctic (`arctic`) | Reinefjorden, Lofoten | Kartverket's 5 m model and Copernicus GLO-30, as they are; Poly Haven snow and shore rocks | where snow lies, crags finer than 5 m |
| Ocean (`ocean`) | a beach south of Ras Al Khaimah, looking towards Musandam | ambientCG sand scans (toned to beach sand), Copernicus GLO-30 for the mountains across the water | the beach's simple profile; the sea is drawn live |
| Green hills (`meadow`) | the Diablo Range over Calaveras Reservoir, in spring | USGS 10 m model as it is; Poly Haven grass, flowers, stones | the oaks |
| Red rock (`canyon`) | Monument Valley from the valley floor | USGS 10 m model as it is; Poly Haven rock, earth, brush | wall relief finer than 10 m |

**Clouds.** Twelve sets (`clouds/<id>`), each path traced under the same lights plus Suns under the horizon, a white
sky and white ground. The first sets, made from noise fields, looked computer-made beside photographs (blobs,
"metaballs") and were thrown away. The heaped kinds are now built from film-quality cumulus volumes: CGHEVEN's free
cloud VDBs (author Ammar Khan; free also commercially in finished work such as renders and games; the files
themselves may not be redistributed, so only pictures made from them are in the repository). Low clouds are fields
of them on one base; altocumulus and cirrocumulus are thousands of small copies in ranks, rolls and ripples; cirrus
and the veils are procedural.

**Decisions, and why**

- *Baked pictures, not a 3D renderer on the phone.* 0.10 proved that what a phone can raymarch in real time looks
  like a game. A path tracer gives real shadows, light bouncing in a forest, light inside a cloud; the fixed camera
  makes it affordable (a scenery is about 3 to 4 MB).
- *Real data first.* Elevation models for shapes, photogrammetry for surfaces. Where the owner could tell, he
  preferred the real thing every time; the two sceneries first arranged by formula (Arctic's lone peak, Red rock's
  buttes) were rebuilt from real viewpoints, nothing moved or cut.
- *The Sun's path stands on the scenery's own skyline* (`bake.sun_lift` writes `lift` into `land.json`;
  `RealSky.sunLift`, `SunLift`, `SkyGeometry.y(el, fraction)`): it clears the land exactly at Shuruq and goes behind
  it exactly at Maghrib, over a mountain as over the sea. Prayer times themselves are untouched.
- *A showcase night by default* (`RealSkyFrame.showcaseSky`): the Milky Way's centre stands in the picture every
  clear night; the true sky for the place is the "Real stars" switch.
- *The sea on a beach is drawn, not baked* (`uShore`, `scene.frag`): waves with real height (the view ray is walked
  onto them), breaking by size, foam in patches, a sheet running up the sand in lobes and leaving it wet. A sea is
  darker and bluer than its sky because unseen waves tilt it: rough-surface Fresnel, and the sky above the horizon
  mirrored; far off, the Sun's road is the sum of its glints (drawn wave by wave it flickered in dashes).
- *The Sun is drawn at no more than 60* in a half-float picture (0.10 wrote up to 60 000: the likely reason it was
  black on the owner's phone), and the text filter no longer dims it under the header.

**Rules of CLAUDE.md set aside**, and why: rule 5 again (the home screen and Settings → Home scenery are changed:
that was the task; `Scenery.SAVANNA` now shows Green hills). Kept: prayer times and their tests, honest reports,
the keys, `legacy/`, nature only (the coastal plain in front of Musandam is pressed flat so nothing built on it is
in the picture; a reservoir's dam is outside the Green hills' frame), no scraping (files are fetched one by one from
pages that offer them free, or from public APIs and buckets), every source and licence written down.

**Found on the way**

- Several Blender jobs at once starve each other: at normal priority a bake could be fed the GPU at under 10 %.
  Three at a time, the baking one at AboveNormal priority, was the fastest.
- Cycles takes volume density per object unit: a VDB enlarged k times renders k times thinner.
- `WidgetsTest` failed on a PC busy rendering: it accepted only the first and last second of its look at the
  widget's seconds wheel, and the look took more than a second. It now accepts every second of the look.
- The mirror image of a far shore broke into dashes of sky where the search for it ended on the water in front of
  the shore; and far waves that a pixel cannot show flickered. Both fixed in `scene.frag`.
- On GitHub's emulator (a software GPU) a picture takes over a minute and Android shows "isn't responding" for its
  own launcher and for Noor over the screenshots. The renderer does not hold the main thread; the one thing 0.11
  did there, decoding a picture to find the skyline, is gone (`lift`).

**How it was tested**

- *By eye, in the design bench* (the phone's own shader files on the phone's own pictures, in Chromium on the
  owner's PC): every scenery from before sunrise to deep night with the header's text and the glass panel drawn
  in, every cloud set over several sceneries at midday, low Sun and after sunset, the beach's waves at several
  moments of their cycle. Each picture was put beside photographs of such places and its faults named before it was
  accepted; the owner saw the previews as they were made and sent several back. The bench shows the look, not the
  speed, and not a phone's screen.
- *Unit tests*: `app` 71 (among them `SkyDirectorTest`: the director, the light weights, the camera, that every
  cloud set the director can choose exists, the showcase night; `LivingSkyTest`: the Sun's path on a skyline),
  `core/prayer` 105, `alerts` 16, `wear` 29: all pass. Both release APKs build.
- *On Android* (GitHub's Android 14 emulator, a software GPU, 720x1600, High tier; `real-sky.yml`): the beach and
  the dunes at sunrise, midday and sunset: every shader compiled, the pictures were read and "Real sky shown"
  logged, with no GL error. A picture takes that emulator over a minute, and Android showed "isn't responding"
  dialogs over the screenshots (see above): the pictures prove that it runs there, nothing about speed.
- *GitHub's run on `main`* (`05ee9d7`, 14 November 2026): "Android build and tests" passed (every test, both
  APKs, the watch face validation) and republished the download links: `Noor-phone.apk` is 0.11.0, 59.8 MB (the
  pictures are about 28 MB of it). On the work branch before the merge, `real-sky.yml` photographed all six
  sceneries at midday and sunset on the emulator: each logged "Real sky shown" with its skyline's lift, no error.

**Not tested: any phone.** Everything that only a phone can tell is still unknown: whether the Sun is seen on the
owner's phone (0.10's was not), the speed and the wait at the first start, battery and warmth, the look on a real
screen, whether a real GPU driver accepts every shader (if one does not, the 0.9 sky is shown), Arabic and the
light theme on a device, TalkBack.

**Open work**

1. The owner's phone first (`adb logcat -s NoorRealSky`: the GPU, the tier, how long each picture took).
2. Size: the six sceneries and twelve cloud sets add about 30 MB to the APK. The lit pictures tolerate more
   compression than they have; `bake.run` should take samples and pack quality as arguments (three scenery
   scripts wrap it to set them).
3. Known weak spots: on ruffled water the mirror image of a far shore breaks into hard little dashes; the
   thunderhead's anvil has a ruled-straight top; the Pacific Northwest's far forest is one even dark wall, its
   mountain is in shade at low Sun (no alpenglow), and one tall fir crosses the countdown's digits; the Arctic's
   snow slopes are smoother than Reine's; Red rock's buttes are small in the frame; the dunes are a simulation,
   not a real place; the oaks of Green hills are grown by formula.
4. Real local weather as an option (`SkyDirector.at`); the widgets and the notification still use the 0.9
   pictures; the watch has no part in any of this.
5. The work branches of this version (`sky/photoreal`) can be deleted once merged.

## 22. The sky: clouds that vary and drift, the Sun through them, a sharp night (0.12.0, 15 November 2026, phone only)

The owner installed 0.11.0 on his phone: it works, and the Sun shows (0.10's did not). His verdict, which set this
version: the clouds are the hardest thing and the next update must be "totally" about them. "During some times of the
day, the entire sky, all the clouds in the sky suddenly transform into a different type of cloud." "It's not the
entire sky is just one type of cloud and they're all evenly spaced apart. No, that looks fake and artificial and
bland. In real life there's variety... isolated clouds, scattered clouds, broken clouds, and then overcast... There's
randomness." The Sun "is close to being invisible, as it always appears behind clouds". The night: "the direction
you are going is nice, but it's not up to my level". And: "you are the decision maker... finish the job."

**What was wrong, and what replaced it** ([DESIGN.md](DESIGN.md#the-real-sky-011), the 0.12 paragraphs)

| Complaint | Cause | Now |
|---|---|---|
| The whole sky transforms at certain times | `SkyDirector.at` chose the cloud sets again from values that depend on the Sun's height (the hour of colour, after sunset, night), and the renderer cross-faded all three levels in seven seconds | Each level's sets are legs of a slow drift (`SkyDirector.legs`): a set crosses the view in 1.6 to 3.1 hours and gives way over a fifth of that; the choice never depends on the Sun; a test forbids any step |
| One kind of cloud, evenly spaced | Each set was one kind, scattered evenly; three sets at once, each thinned by an amount | Seventeen composed skies (structure first, mixed kinds and sizes), twice the view wide, drifting |
| The Sun always behind cloud | It is drawn within 14 degrees of the horizon, where far clouds stack up | The weather decides whether it is covered (`sunPart`); otherwise low and middle cloud stands apart round it, thin parts first |
| Clouds bland on the phone | The filter that keeps the header's white text readable darkened the whole upper sky to a third: every bright cloud there was grey | The darkening is a soft oval behind the text only |
| The night not good enough | The Milky Way was a 2048-pixel map of the whole sky: 270 pixels across the screen | NASA's 8k star map at the screen's sharpness round the galactic centre, glow and real stars |

**How the cloud sets are made now.** `skybake.py` bakes "the wide sky": an equal-angle window, 47 degrees to either
side of the view's middle and from 1 degree under the horizon to 40 over it (2068 x 902), so that a set can turn
past the view as the sky does (`sky.json`: `projection`, `azHalf`, `elMin`, `elMax`, `coverSeen`). `layer.frag`
draws each level's sets, each turned by its drift, into a window of the sky round the view (26 degrees to either
side: `SKYWIN_*` in `common.glsl`), and `scene.frag` reads the three windows. `sky_lo.py` composes the low sets,
`sky_mh.py` the middle and high ones (both have a `plan` step that draws the structure before anything is baked).
The twelve sets of 0.11 are no longer in the app (kept in `NoorTools/work/clouds_011`).

**Found on the way**

- The helpers' first new sets repeated the fault (a sprinkling of equal puffs). What worked was the instruction
  "structure first": a large-scale mask of where cloud is, then the filling.
- Far towers were flat ghosts in 0.11's first tests because `layer.frag` hazed every far cloud equally; haze now
  thins with height.
- `layer.frag` took a set's level from its slot (0 high) while it meant 0 low: high clouds were lit with the low
  clouds' sunlight. It now reads the set's own `layer`.
- `stars.vert` has its own copy of the cloud lookup: it has to be changed with `layerAt`.
- Under the full overcast the land was in full sunshine with hard shadows: a cloud's shadow was looked up where the
  cloud stands in the picture, and the cloud that shades the land near us is overhead, outside it. The land now
  also gets what the sky as a whole takes from the Sun (`SkyState.shade`, `overcast`; `uSunPart.z`, `.w`), and a
  closed sky lights it evenly in grey ([DESIGN.md](DESIGN.md), "The land under the clouds").
- `mi_sheet` (the dense middle sheet) took four tries. Cellular pads read as bubble wrap; a deck with too high a
  floor of thickness was a flat slab. What shipped is a fractal deck thinning gradually into a few breaks. Its
  weak points: little relief at midday (it is fine with a low Sun) and a straight end at the far right of its
  window, seen only at the very end of its drift while it is already fading. `hi_ripples` needed real grain
  (cells in ripple rows); the first was a smooth sheet.
- In the bench, drawing a sheet before the page says "ready" leaves every later picture black: reload.
- On this PC `python3` in Git Bash is the Microsoft Store stub and does nothing, silently: a patch script run that
  way changes no file. Use the Edit tool, or Blender's Python by its full path.

**How it was tested**

- Unit tests on the owner's PC, on the final content: phone 72, watch 29, alerts 16, no failures (the prayer engine
  was not touched; its 105 tests were not run again). `SkyDirectorTest` has two new locks: every set the director
  can choose has its day and exists (`theDirectorChoosesCloudSetsThatExist`, which also checks that under a full
  overcast the Sun is not seen and the land is not in sunshine), and from one minute to the next no set comes or
  goes by more than a small step, at any hour, in any weather (`theCloudsNeverChangeAtAStroke`).
- Both release builds on the PC, and GitHub's build of `main` (run 43719326009, 15 November 2026: every test,
  both APKs, the watch face's validation; `dev-latest` republished with 0.12.0).
- The design bench (the phone's shader files and pictures in a web page): every one of the seventeen sets at three
  places of its drift and four hours, whole skies of three levels with the header's text over them, the overcast
  over all six sceneries, the night. Sheets in `tools/sky3d/out` (not in the repository).
- An Android 14 emulator on GitHub (`real-sky.yml`, software GPU): the shaders build and the sky is shown for all
  six sceneries at sunrise, afternoon, sunset and night. In the long run (24 pictures) the emulator starved: the
  system's "Pixel Launcher isn't responding" dialog lies over every picture, and "Noor isn't responding" over
  three ("GPU hang", "timed out while trying to bind": the software GPU needs 85 seconds for a first picture).
  Of the five short runs (two sceneries, two moments) four are clean (dunes and the forest lake three times, the
  canyon and the green hills once) and one starved as well (arctic and sea: 93 seconds for a first picture, the
  launcher frozen, Noor "timed out while trying to bind" at start). So the arctic and the sea were seen on Android
  only under those dialogs.

- The Adhan test on emulators (`device-alerts.yml`, Android 14, 15 and 17): its first run on this release failed
  one scenario of five on each emulator, the one that was running at 13:35 UTC, 5:35 pm in Dubai: that day's
  Maghrib. The emulator's real Maghrib alarm fired with the test's own alarm, both records stayed at `STARTING`,
  and the test did not find `PLAYED`. Run again a few minutes later it passed on all three. So: a run of that
  workflow that overlaps a prayer time in Dubai can fail one scenario; run it again before looking for a fault.
  (What Noor does when a test Adhan and a real one start in the same second has not been looked at.)

**What was not tested**

- Nothing of 0.12 has been seen on a real phone. In particular: how the clouds look at the phone's own sharpness,
  the drift and the hand-over between sets in real time (a set takes hours to cross; the bench and the emulator
  show stills), the cost on a real GPU of drawing each level's window, and whether the emulator's "not responding"
  is only the emulator's (0.11 showed the same dialogs there and ran well on the owner's phone).
- The weather director's choices over many real days were tested as numbers, not looked at as pictures.

**Open after 0.12**

- `mi_sheet` at midday and the body of `lo_storm`'s anvil are the two weakest pictures; `mi_patches` could carry
  more shading at midday.
- The Sun still shows faintly through the storm's tower (the tower's picture is not fully opaque there).
- Leftovers in the code from 0.11's cloud lay-out (`slides`, `uCloudF*`, `SkyDirector.slide`) do nothing and can go.
- Reflections of the sky on rippled water still break into hard dashes (known since 0.11).

## 23. A living sky: depth at midday, water's mirror, clouds that pass and change (0.13.0, 15 November 2026, phone only)

After 0.12.0 was released (not yet seen on his phone) the owner asked where to go next. Three things were proposed
and he said: "Ok do all three." He also said "Delete them" of the merged work branches.

**Branches.** Twelve branches whose content is in `main` (checked: an ancestor of `main`, or the same tree as a
commit of `main`) were deleted on GitHub and on the PC. Three hold work that never reached `main` and were left:
`probe/emu37`, `adhan/097-repro` (abandoned emulator experiments) and `noor/0912` (a first widget countdown that
0.9.13 replaced). Deleting those needs his yes.

**1. Clouds at midday** ([DESIGN.md](DESIGN.md#the-real-sky-011), "The day's exposure")

The helper who baked the low clouds had noted that their pictures hold strong modelling and that the flatness was
the phone's. Measured in the bench (`bench.meter()`, new): on a solid cloud the Sun's light runs from 0.01 to 0.5
and the light from sky and ground adds 0.2: ten to one. The filmic curve then maps 0.25 to 1.25 onto 0.65 to 0.93
of the display: the whole midday picture sat on the curve's shoulder. Lowering the ambient light changed nothing
visible; exposing the day at 0.7 did (a deeper blue, shaded sides, white tops). The land gets some of it back.
A thunderhead now hides the Sun altogether (0.12 let 15 % of the disc through its tower).

**2. Water** ("Water, live")

The hard dashes were not aliasing of the waves but of the mirror: each pixel asked the land's picture once, so the
image of a treeline was there or not there. Now four heights across what the pixel's facets and its unseen ripples
spread, each read from a mipmap of the land's picture (`a` and `m` now have mipmaps; the land itself is read with
`textureLod(..., 0.0)`, as before). Tried and dropped on the way: eight sharp samples with a dither (a stipple
under the far shore); smearing by the sea's own roughness (`rough`: the mirror vanished, since that number was
tuned for the sea's look, not as a slope; `smear` is the separate, physical one). Waves are drawn from fifteen
pixels of length (they were a ruling of lines at three), ripples are judged by a pixel's long side.

**3. Life** ("They pass, and never jump", "They are alive", "Rain and snow")

- 0.12's drift was 41 degrees in 1.6 to 3.1 hours: a tenth of a pixel a second, and since the home screen tells the
  moment once a minute, a hop of ten pixels each minute. Now the sets pass side by side, the low ones at a thirtieth
  of a degree a second, and the renderer carries them on between frames (`CloudLeg.speed`, `shownAtMs`).
- The join between two sets took four tries: an upright ragged end (a wall with a white rim), a leaning seam that
  both sets knew by a number (still a line; the 94-degree window leaves too little room to lean it far), a noise
  threshold of smooth fields (a wavy coast), and what shipped: the noise tile's cells with large lobes, so the
  sheet ends in patches. An overcast is also never next to an open sky now.
- The first swirl and feed could not be seen at all: the tile's smooth fields vary by about 0.2 round 0.5, not
  by 0.5. Its channels are: R, G smooth (4 and 8 cells to the tile), B cells, A grain.
- `uSky.z` (lightning) had been set since 0.10 and read by no shader. `uFlash` is the stroke's direction and
  strength; it strikes only while `lo_storm` is in the view, where its tower stands in the set.
- `sq` is a function in common.glsl: a local variable of that name (waterSlope has one) hides it. `half` and `out`
  are reserved words in GLSL ES.

**What the emulator's timings showed, and what was done**

The first emulator run of 0.13 took 2.6 to 2.9 seconds for a picture after the first (0.12: 0.7 to 1.1): two or
three sets of each level are on show now (0.12: one, two while it changed), each with more to work out, and the
levels' windows were drawn again at every frame. So: a level's window is drawn again five times a second (the
clouds move under a pixel a second; at once when the light or the sets change, at every frame while the Sun is
dragged), and a set works nothing out where it has given way to its neighbour or where its sky is open. On the
emulator that gave 1.5 to 2.2 seconds (it is too slow for the five-a-second gate to bite: every frame of its is
later than that). On a phone the windows cost less than in 0.12, which drew them at every frame; the scene pass
itself is heavier where there is water (the mirror's four heights, the second slope for the pixel below). The
first picture, where the emulator compiles the scene shader, took 102 to 111 seconds (0.12: 67 to 93): the shader
is longer. On a phone that is the GPU driver's compile at the first start after the update (Noor keeps the
compiled programs); how long it takes there is not known.

**How it was tested**

- Unit tests on the owner's PC, on the final content: phone 72, watch 29, alerts 16, prayer engine 105, no
  failures. `SkyDirectorTest.theCloudsNeverChangeAtAStroke` was rewritten for the new order: from one minute to
  the next every set has only moved on at its own speed (never more than 2.5 degrees) and changed its amount by a
  small step; a set appears or disappears only where it has no part of the view; the Sun's window, the land's
  shade and the overcast change by small steps. `theDirectorChoosesCloudSetsThatExist` also checks that the
  shaders' `SKY_PITCH` is the director's `PITCH`.
- Both release builds on the PC, and GitHub's build of `main` (run 43741720244, 15 November 2026: every test,
  both APKs, the watch face's validation; `dev-latest` republished with 0.13.0). The Adhan test on emulators
  (`device-alerts.yml`, Android 14, 15 and 17) passed on the same commit.
- The design bench: the day's exposure on all six sceneries and through the morning and evening; the water of the
  forest lake, the arctic, the green hills and the sea at full size; one set passing into the next (broken into
  overcast, a middle sheet into patches); the same sky 0, 20 and 60 seconds apart; lightning by day, at dusk and
  at night; rain and snow. Stills only: the bench does not run the clock.
- An Android 14 emulator on GitHub (`real-sky.yml`), three runs of two sceneries at two moments: the shaders build
  and the sky is shown, no GL errors. The emulator starved in all three (the launcher's "isn't responding" dialog
  over every picture; once Noor's own, "timed out while trying to bind" at start, with Google's services timing
  out beside it), so no picture of 0.13 from Android can be judged.

**What was not tested**

- Nothing of 0.13 has been seen on a real phone, and nothing of it has been seen moving anywhere: the glide, the
  swirl and the lightning's flicker were checked as numbers and as stills. Whether the swirl reads as a cloud
  billowing or as a picture wobbling is the first thing to ask the owner.
- The cost on a real GPU, the first start's compile time, heat and battery.
- 0.12 itself had not been seen on the owner's phone when 0.13 was built on it.

**Open after 0.13**

- The Sun in near water is still a few hard white patches (it lies under the glass panel at midday).
- `mi_sheet` at midday and the body of `lo_storm`'s anvil (as after 0.12).
- Leftovers that do nothing: `uCloudF*`, the bench's `mix*` values, `uSky.z` (the flash is `uFlash` now).
- A thunderhead's tower is taken to stand 14 degrees right of its set's middle (the helper's note); the stroke is
  placed by that number, not by the picture.

## 24. Off the PC; far land, sunsets, variety, fog, lightning, seasons, a new interface, tester's options (0.14.0, 16 November 2026, phone only)

**What the owner asked.** On 15 November, an hour after 0.13.0, he installed it ("it's fine") and wrote a long
list into the PC's chat: sunrise and sunset "really beautiful... it reflects its colors on the clouds", judged by
photographs; the beach without its distant land ("open ocean"); the Pacific Northwest's mountain "a chain of
mountains"; "distant terrain just turns invisible during midday... in all sceneries"; the red rock "totally
redone... I hate the way it looks"; real seasons ("it's just snow and that's it. The trees don't change color");
tester's options ("where I can control the seasons and times and location... a demo... just for me, the
developer... removed once the app is released"); an opening animation ("as soon as I open the app"); the
interface ("totally revolutionize the user interface and keep the Apple aesthetic... a lot more intuitive");
bugs; "finish the job... This update should bring us very close to releasing the app." With that he lifted rule 5
of CLAUDE.md for the interface (not for the Qibla screen's design, which he likes). The PC chat worked on it for
seven minutes; then the PC was gone.

On 16 November, in a cloud session from his phone, he added: "the same cloud types just keep cycling over and
over again, which is extremely boring... It's just overcast, and then it's overcast again... I want the entire day
to have a lot of variety"; "distant thunderstorms with lightning... look at actual photos of cumulonimbus
clouds"; "early in the morning, you might have fog"; "If you think of more features. And I want you to finish
the job. Prove it how you see fit."

**The PC is gone ("I lost access to my PC for a long time").** Nothing on it can be reached: the seven minutes of
0.14 work (branch `sky/014`, never pushed), Blender and `NoorTools` (the downloaded scans, elevation models and
cloud volumes; the work files), `adb` for the watch, and one of the two copies of `noor-release.jks` section 7
names (the other is in the owner's backup archive: he was asked to make sure that archive is not on the PC too).
Everything in the repository was safe. Development moved to Claude Code cloud sessions the same day, and
everything the PC did was shown to work there (CLAUDE.md, "Working in a cloud session"):

- the Android build and its tests (JDK 17 and the SDK are fetched by the environment's set-up script; Maven
  Central answers "429 Too Many Requests" there, so Gradle asks Google's mirror of it first);
- the design bench, in the session's headless Chromium (a software GPU: about a minute for a sheet of a dozen
  tiles);
- Blender 4.5.16 with Cycles on the CPU: the dunes preview took 66 seconds where the PC took a quarter of a
  minute. Four cores and 15 GB are all there is: one bake at a time, a second Blender only for composing, and a
  render that takes more than the machine has is killed without a word (it happened to the red rock's helper
  once).

**What 0.14.0 is** (each is in [DESIGN.md](DESIGN.md#the-real-sky-011) under its own heading)

1. *Far land stays in sight.* Two causes of "invisible at midday", both in `landAt`: mist was spread through the
   whole depth of the air (the forest lake always has some, and it took the mountain), and the air in front of far
   land had the colour of the sky right behind that land (a hazy mountain painted in exactly what it stood
   against). The PC chat had suspected 0.13's rain veil: that too is gentler now (a far ridge fades to a shape),
   and it rains only out of a closed sky.
2. *The beach has an open horizon* (`tools/scenery/open_horizon.py`: nothing rendered again).
3. *Sunrise and sunset*, beside photographs from Wikimedia Commons: each cloud has the Sun of the place where it
   stands (far clouds stay gold after sunset, the high ones last), light through thin cloud near the Sun, light
   catching the folds of cloud undersides, slate shade, less salmon in the last light, ozone 1.5 instead of 2.2
   times the real amount, bright colours toned channel by channel, the hour of colour exposed for its sky.
4. *The day is a walk through different skies* (`SkyDirector.programme`), and every set also passes turned about.
5. *Morning fog* (`SkyState.fog`, `uFog`).
6. *Lightning that lights the cloud, and strokes to the ground* (`uBolt`).
7. *Seasons as pictures* (`Seasons`; `a_<season>.webp`, `k_<season>.webp`): the mechanism. Which sceneries have
   such pictures is said below.
8. *The interface* ([UI_014_NOTES.md](UI_014_NOTES.md), the helper's own account: one page system, grouped
   lists, sheets, the tab bar, Today's bells and floating "Today", Adhan in order of use, Settings in order of
   need, 17 bugs fixed) and *the opening* ("first light": the launch screen is the sky's waiting colour with
   Noor's mark; light gathers, travels to where the Sun is, and the dusk opens from there; 2.3 s at most, a touch
   skips it; it waits up to 0.7 s for the real sky's first picture, `RealSky.waitingForPicture`).
9. *Tester's options* (`com.noor.app.testing`: `Tester`, `TestingScreen`, `TesterBanner`; Settings → Testing):
   time of day, a day that runs by itself, season, kind of weather and "another sky of this kind", fog, scenery,
   the place chooser, and a demo of nine stops (every scenery through a whole day in a season and a weather of
   its own). Nothing is stored; only the home screen's sky is changed; a strip over the tab bar says so while it
   is on. **For testing only: to be removed before release** (the owner's word). Search for `Tester.` and
   `Routes.TESTING`.

**How it was made.** The lead did the sky (shaders, director, engine, bench) and the tester's options; helpers
in git worktrees of their own did the interface, the red rock and the cumulonimbus sets (one Blender bake at a
time). The lead looked at every picture a change made, beside photographs where the owner had asked for that.

**Decisions taken for the owner** (he wants technical and design decisions made; these are the ones he may want
to change)

- The opening replays when Noor comes back to the home screen after 15 minutes away, not only on a cold start
  (Android keeps the app alive, so "as soon as I open the app" would otherwise seem to work only sometimes).
  `Opening.RETURN_AFTER_MS`.
- The desert keeps the most open sky (one day in four shows three kinds of low cloud, not four or more).
- Tester's options are English only and are not stored.
- Released in parts rather than held for the slowest bake: what needs Blender arrives as each bake is done.

**How 0.14.0 was tested**

- Unit tests in the cloud session, on the merged work: prayer engine 105 (1 skipped by design), alerts 16, phone
  83, watch 29, no failures. New: `SkyDirectorTest.theDayIsAWalkThroughDifferentSkies`,
  `someMorningsHaveFogAndTheSunBurnsItOff`, `theSeasonsTurnSmoothlyAndEachHasItsTime`; the helper's
  `MainFlowTest` (the real `MainActivity` from onboarding to the location page) and `OpeningTest`. The director's
  older tests pass unchanged.
- The design bench (stills, a software GPU): far land at midday in mist and rain on four sceneries; the sunset
  and the sunrise at five heights of the Sun under several skies on all six sceneries, beside photographs; a
  rainy midday and the night on all six; fog at dawn, sunrise and mid-morning on all six; a set both ways round;
  lightning by day, at dusk and by night; the seasons' turning with made-up pictures.
- An Android 14 emulator on GitHub (`real-sky.yml`, run 43843501616, on the commit with the far land, the open
  ocean, the sunset and the seasons' shader): the shaders build with Android's own compiler and the sky is shown,
  no GL errors; the beach has its open horizon, the lake its golden evening. The emulator starved as before (the
  first picture of a start took 137 to 156 seconds, later ones 2.4 to 4 seconds; "isn't responding" dialogs over
  three of eight pictures).
- Software renders of every screen (`ScreenshotTest`, 62 pictures; the opening frame by frame): looked at by the
  helper and by the lead.
- GitHub's build of `main` (run 43852204944, 16 November 2026, commit `6463d4a`: every test, both APKs, the watch
  face's validation; `dev-latest` republished: the phone link was downloaded and reads 0.14.0, versionCode 28,
  the watch link 0.9.12). The Adhan test on emulators (`device-alerts.yml`, run 43852204892) passed on the same
  commit.

**What was not tested**

- **Nothing of 0.14 has been seen on a phone.** Not the sky, not the interface, not the opening, not the
  tester's options. The owner is the first to see it move.
- The cost of the heavier shaders on a real GPU: the clouds' pass now looks up the air's table and works two
  powers for every pixel of cloud, the scene has the fog and the stroke. On the emulator a picture after the
  first took 2.4 to 4 seconds (0.13: 1.5 to 2.2), but that machine was starved in both runs; nothing can be
  concluded from it for a phone.
- The opening's hand-over from Android's launch screen, haptics, TalkBack itself, dialogs and sheets (they open
  in windows of their own, which the renders cannot capture).
- Lightning, fog banks, the demo and a running day were seen as stills or not at all: they move.

**Open after 0.14.0**

- The red rock redone, cumulonimbus sets, the Pacific Northwest's chain of mountains and the seasons' pictures
  need Blender bakes on a CPU: they follow as each is done (see below, as they are added).
- Sunbeams through broken cloud at a low Sun were tried as a screen effect (what is bright along the line to the
  Sun) and dropped: it made ghosts of the clouds and washed the picture out. If wanted, it needs the clouds'
  shadow worked out in the air, not a smear of the picture.
- The evening's horizon is still one bright band under a deck of cloud (true to photographs, but flat).
- A scenery's water mirrors the base season's outline of the land while the seasons turn.
- Tester's options: English only; cannot yet be driven from the emulator workflow.
- Leftovers from 0.13 stay: `uCloudF*`, the bench's `mix*` values.

## 25. The app lives in the sky; a chain of mountains, Red Rock's seasons, a line of storms (0.15.0 and 0.15.1, 16 November 2026, phone only)

Made in a cloud session (Claude Opus, picking up from Claude Fable when its limit was reached).

**What the owner asked**

- Of 0.14's interface, the same day: "I see absolutely nothing changed with the user interface. I want you to
  totally revolutionize the user interface, make it better in every single way." (0.14 had reordered and regrouped
  every page but kept the look: flat ink or paper and solid cards, so on the phone it read as the same app.)
- Still open from 0.14's list: the Pacific Northwest's mountain as "a chain of mountains", real seasons ("the trees
  don't change color"), cumulonimbus and distant thunderstorms with lightning.

**What was done**

- **The interface** (DESIGN.md, "The interface of 0.15"): every page stands on the sky of the moment at the user's
  place (`Backdrop`, `SkyBackdrop`; `rememberSun` re-reads the Sun's height every minute); lists and cards are glass
  with a lit edge; the tab bar is a floating capsule of glass with a sliding lens (`NoorTabBar`; the pages run on
  under it, `TabBarSpace`); Adhan and Settings open on hero cards (`HeroCard`). The leftover solid tiles (a prayer's
  kinds of alert, the sceneries, the location fields) are glass. Contrast is locked for every text colour on the
  glass at every height of the Sun in both themes (`ThemeContrastTest`); the dark theme's greys were lightened and
  its danger red softened for it, the light theme's muted grey and gold text darkened.
- **Pacific Northwest: the Stuart Range** behind the forest lake (pnw.py, pnw_dem.py, pnw_chain.py; sources/pnw.md):
  USGS 3DEP one-arc-second elevation, the chain baked alone through the same camera and Suns and laid behind the
  0.13 pictures by distance (the whole scene is too heavy for this machine).
- **Red Rock's seasons**: autumn (the cottonwoods gold, unevenly) and winter (bare trees, red willow stems, snow on
  the ledges; `winterBaked`) and spring (small fresh leaves; it is the scenery's own season when the seasons are not
  followed, so its Settings picture is spring's).
- **A line of thunderstorms on the horizon** (`lo_cb_line`, sky_cb.py): three storms 72 to 90 km off at different
  stages, lightning from each (`SkyDirector.THUNDER`). Five near cumulus that had lined up on one bearing and read
  as a column of flat cloudlets were taken out of its pictures (tools/scenery/erase_clouds.py).
- **How it is organised** (the owner, the same evening: "see how professionals in user interface design... understand
  the human mind... organizing all the features and settings and options... intuitive... world class"; DESIGN.md,
  "How Noor is organised (0.15)"). A helper inventoried every page, row, option, entry point, duplicate and test
  that depends on the structure; the rules came from Apple's Human Interface Guidelines, Android's settings
  guidelines, Nielsen Norman Group (the ten heuristics, progressive disclosure, mobile navigation) and the laws of
  interaction design. Settings' first page: the place's card, then Prayer (Prayer times, Adhan & alerts, the
  notification bar), Appearance (Theme, Home screen, Language and region), the watch, About, Testing: nine rows,
  was twenty. Two pages below it, inside `SettingsScreen` (`SettingsPage`): Prayer times (a card with what the times
  follow and on what grounds; the method, Asr, adjustments; the high-latitude rule with a footer; accuracy) and
  Language and region (language, numerals, time format, the Hijri date). Search reaches every row of every page,
  says where it lives and works it from the results. Renamed: Calculation method, Theme, Home screen, Language and
  region. "Time since each prayer" moved to the Home screen page (Countdown). Alert history is on the Adhan tab only
  (search still finds it from Settings). The tab bar is on every page except the welcome and the location chooser
  (`Routes.withoutTabBar`), lighting the tab the page belongs to (the nearest tab in the back stack); the lit tab
  tapped again goes back to its first page (`LocalTabReselect` for Settings' own pages). The Watch tab's "Choose
  Watch or Both in the Adhan tab" is a link. The welcome has a third step that offers the Adhan (alerts start off),
  also on the way to choosing a city by hand. The home screen's drag is said once on the sky
  (`AppSettings.scrubHintDone`, set at the first drag).

- **Two more rounds of self-critique** (the owner: "look at your own work and criticize yourself... keep improving
  the software... until it's becoming so intuitive"; DESIGN.md, "Self-critique and review"). Two independent
  reviewers, each given only the renders and the facts (not the design's reasoning), ranked what still fell short;
  the second judged the first round's changes and said what remained, ending "not yet" at the level of the best
  apps for the alert controls and the watch and compass error states. Done in rounds 2 and 3: the countdown's
  caption; the bell as a switch; prayers always listed on the Adhan tab, "Off · would play …" while off, a button to
  turn the Adhan on for every prayer; blocking problems on the hero in the danger colour and first, each fix named
  for what it does; "Test the Adhan" on the tab; "♪" before recordings; three-word descriptions of each kind of
  alert and "Plays: …"; Asr's school named; the high-latitude rule only where it matters; the Hijri row's date; the
  calendar's great days; the Qibla's "Calibrate first" as its main line when the compass is unsure (it opens the
  guide); the Watch tab's no-watch state with "Get Galaxy Wearable" and the guide; recent history records carry
  their fix; the other day's view says the sky's countdown is "Today, now". Kept on purpose: "Shuruq", the
  countdown's sign, the Watch tab (the owner's choices).

**What was tested, and how**

- Unit and render tests on this machine: the phone app's 84 tests pass (`:app:testDebugUnitTest`),
  including `ThemeContrastTest.textOnTheGlassOverThePagesSkyIsAlwaysReadable` (new), `MainFlowTest` through the
  welcome's new step (it checks that "Not now" leaves the alerts off), and `ScreenshotTest` with three new pictures
  (80 and 82: the Prayer times page in English and Arabic; 81: Language and region) and its language check on every
  picture. `SkyDirectorTest` passes with the storm line.
- The renders were looked at: every page in the dark theme at the afternoon of the test's clock, Settings, Adhan and
  a prayer's alert by day, Arabic Settings, Adhan and the Prayer times page, the tab bar's lens in Arabic.
- The sceneries on the design bench (software GPU): the chain at sunrise, morning, noon, afternoon, sunset, dusk,
  night and in winter; Red Rock's autumn and winter at morning and evening; the storm line by day, at sunset, at dusk
  with lightning and at night, before and after the column was taken out.

**What was not tested**

- **Nothing of 0.15 has been seen on a phone**: not the sky behind the pages, the glass, the floating tab bar, the
  hero cards, the new Settings pages, the welcome's Adhan step (its notification permission request runs only on a
  device), the drag hint, the chain of mountains, Red Rock's seasons or the storm line.
- On a real GPU the pages' sky costs one gradient and a few dozen dots per page: nothing was measured.

**Open after 0.15.0**

- The container restarted at about 13:49 UTC and killed the running renders (Red Rock's spring, the towering
  cumulus `lo_congestus`); they were started again (`/opt/noortools/work/queue_after_restart.sh`); Red Rock's spring
  is in. The green hills' summer and autumn colour passes were killed once more for lack of memory while the release
  APKs were built (a Gradle daemon holds 3 GB; the meadow's colour pass needs about 6): never build while a meadow
  pass runs. They run again after its winter (`meadow_redo.sh`). `lo_congestus` and the green hills' seasons are
  added when they are done (0.15.1).
- The Testing page is still English only, and goes before release with `com.noor.app.testing`.
- 0.15.1 (versionCode 30) carries the two rounds of review, Red Rock's spring and `lo_congestus` (swelling cumulus,
  a few towering near; a column of flat cloudlets taken out of it as from `lo_cb_line`). GitHub's build of the work
  branch with the third round (run 43898096062, workflow_dispatch): every test, both APKs, the watch face's check.
  The green hills' seasons are still rendering and come in a later update.
- 0.15.2 (versionCode 31), "priority by use" (DESIGN.md): four tabs (the Watch page opens from Settings; `Routes.tabs`
  no longer holds WATCH, the route stays for the debug hook and the device scripts); the Adhan tab in two levels
  (`AdhanScreen`, page 0 and "Alert options"; `LocalTabReselect` returns to the first); the home screen's place on
  one line, no refresh button on the sky; Settings without the Adhan row. `ScreenshotTest` scrolls to and opens
  "Alert options" (83 English, 84 Arabic) and waits there for "Gradual volume" and "Alert on". The green hills'
  winter is rendered; its summer and autumn passes were started again by hand at 15:51 (a stale shell still held
  the name the redo script waited on).
- The green hills' winter is in 0.15.2 (`a_winter`, `k_winter`; new green grass, no flowers, the blue and valley oaks
  bare, the live oaks evergreen), seen on the design bench beside spring.

## 26. The Adhan section redone; no tones; fewer words (0.16.0, 16 November 2026, phone and watch)

**What the owner asked**: change the Adhan for all prayers at once; reminders before and after the Adhan, on chosen
days of the week; the Adhans of his Al-Fajr desk clock by the same names (its dial: Makkah, Madinah, Al-Quds, Egypt,
Riyadh, Random; he sent a photograph); no music, nothing that sounds like it (the generated tones); fewer words ("Some
things which long can be said in one or two words... use icons"). On the clock's recordings: told they belong to
Al-Fajr and cannot be shipped in a public repository without its permission, he said he will buy the licences before
release; they were not copied (none is published by Al-Fajr; copies online are unauthorised; the repository is
public, so committing them would publish them at once).

**What was done** (DESIGN.md, "The Adhan section (0.16)"):

- core: `PrayerAlert.days` (a bit a day, Monday lowest), `beforeMinutes`, `afterMinutes`, new fields at the end of a
  prayer's line (older readers stop before them; settings without them encode as before); the single 0.9.9 lead
  still serves every prayer until one is set on its own (`AlertSettings.beforeOf`, `withBefore`, `withBeforeForAll`);
  "pre" is still written for watches up to 0.9.12 when the leads agree. `AlertPlanner` looks 8 days ahead, skips days
  that are off (also when an alarm fires) and plans after-reminders (`afterReminders`, `onAfter`). AlertPlannerTest:
  three new tests.
- alerts: the after-reminder's alarm (request code base + 30 + prayer, `EXTRA_AFTER`) and notification ("Asr began 20
  minutes ago", English and Arabic); a missing default tone falls back to the default Adhan's opening.
- phone: the voices page (`VoiceScreen`, route `adhan/voice/{p}`, `ClockVoice`), "Adhan voice" on the tab,
  `AdhanViewModel.applyVoice` / `importVoice` / `setDays` / `setBefore` / `setAfter` and the "every prayer" setters;
  a prayer's page (kind, voice, when, sound, test; `DaysRow`); the phone's library without the 14 alt tones
  (`build_library.py`: `PHONE_ALTS = False`; the watch keeps them) and `SettingsRepository.phoneAlerts` (a prayer set
  to a tone becomes a notification). Shorter English and Arabic texts; the Qibla's method note removed.
- watch: no code of its own changed, but it is rebuilt with the shared core and alerts (days, reminders after, the
  fallback), so its version moves to 0.16.0 (versionCode 18).

**Tests**: core 108 (all pass, 3 new); `ScreenshotTest` with the voices page (85, 86) and sunrise with a reminder
after and five days (29); `DateNavigationTest` now checks the phone's library has no tones. The whole suite and both
APKs on GitHub (see below).

**Not tested**: on a phone or watch: the voices, the after-reminder's notification at a real prayer time, the days.
Al-Quds, Egypt and Riyadh have no licensed recording in Noor.


## 27. Alarms before and after the prayers; the Adhan tab simplified (0.17.0, 16 November 2026, phone; watch rebuilt)

**What the owner asked**: "what I meant with the alarms is not what you implemented... like your phone clock app...
set this alarm, let's say 10 minutes after Dhuhr Adhan, or set another alarm 25 minutes before Al-Fajr Adhan"; the
Adhan tab "not intuitive"; "completely redo and revolutionize the Adhan section... criticize yourself a lot, put
yourself in the place of the user. Is it too overwhelming?"

**What was done** (DESIGN.md, "Alarms and the Adhan tab (0.17)"):

- core: `PrayerAlarm` (id 1..20, prayer, minutes 1..239, before/after, days, label, `AlarmSound` PHONE_ALARM /
  NOTIFICATION / CUSTOM, vibrate, snooze 0/5/10/15) in `AlertSettings.alarms`, written as a new field `alarms=`
  (entries joined by `|`, the label percent-encoded; old readers ignore it); `withAlarm`, `withoutAlarm`,
  `nextAlarmId`; `remindersAsAlarms` turns the 0.9.9/0.16 reminders into notification alarms (applied on read by
  `SettingsRepository.phoneAlerts`). `AlarmPlanner.next` / `plan` / `onFire` (on time within 90 s early to 10 min
  late; days are the prayer's day; "after Isha" can ring after midnight). `PrayerAlarmTest`: 7 tests.
- alerts: one alarm-clock alarm per alarm (request code 7100 + 100 + id), snooze (+ 200 + id), a tried alarm (+ 60;
  the alarm travels in the intent). `AlarmDispatcher.ring` uses the Adhan's quiet rules, then `AdhanService` with
  `SoundSource.System` (the phone's alarm sound; else its ringtone), looping, 10 minutes at most, repeating vibration,
  Snooze in the notification and on the ringing screen; if nothing can play, a notification (never the backup
  Adhan). `AlertHost.ringsAlarms`: the phone only.
- phone: `AlarmScreen` (route `adhan/alarm/{id}`, 0 = new) and `AlarmRow`; the Adhan tab regrouped (prayers with
  today's times and a line only where they differ; Alarms; test; More settings); the reminder rows and setters
  removed; `AdhanAlertActivity` with Snooze and an alarm clock sign for alarms.
- watch: rebuilt with the shared code; nothing changes on it (its alerts follow the phone's device choice; the alarms
  do not ring there).

**Then the owner** (same day, on the editor's − and + and preset minutes): "Make it more intuitive. Don't give me
presets for the amount of time. I want to control the exact amount of time like my clock app. Also I want to name the
alarms... Make it like the clock app but specialised for prayer times." So, still in 0.17.0: scroll wheels for hours,
minutes, before/after and the prayer (`Wheel`), the time it rings in large type above them, the name as its own row
("Alarm name"), Cancel and Save in a bar at the bottom; up to 3 h 59 min (`PrayerAlarm.MAX_MINUTES` 239); and the
alarms on a page of their own under the Adhan tab's switch (Adhan | Alarms), as cards with the next ring time large.

**Tests**: core (all pass, 7 new); `ScreenshotTest` 87–93 (the alarms list in English and Arabic, a new alarm, an
alarm being edited in Arabic and by day, ringing in English and Arabic). The whole suite and both APKs on GitHub.

**Independent review** (a separate agent reading the code, before release) found, and 0.17.0 fixes:
- An Adhan sounding is never cut short by an alarm; the alarm comes as a notification instead.
- An alarm cut short by the Adhan or by another alarm stays in the shade, and its vibration stops.
- A label could not take a space while typed: the label is trimmed only when stored.
- The Adhan's "quiet in silent mode" no longer silences alarms; as the Clock app's, they ring on vibrate.
- A tried alarm's snooze has its own slot (0), so it never replaces a real alarm's.
- A snooze more than 10 minutes late does not ring.
- Saving a changed alarm cancels its pending snooze.
- Save and Delete run in the app's scope, so leaving the editor cannot interrupt them.
- A recording added from the editor is applied to the current draft.
- An alarm left to ring out stays in the shade.
- The watch-only set-up keeps its reminders (they are not turned into phone alarms).

**Not tested**: on a phone: an alarm ringing at a real prayer-relative time, Snooze, the phone's alarm sound,
notification-only alarms.

## 28. Minhad; the owner's sounds; a calmer Adhan tab; authorities for every country; a review (0.18.0, 16–17 November 2026, phone and watch)

**What the owner asked** (16 November, evening and night): set one Adhan for every prayer at once ("why do I have to
go to every individual prayer"); only the voices Makkah, Madinah, Al-Quds, Egypt and Dubai (the Dubai Mall Adhan)
and Random, each whole and its opening; five real sound effects (birds and four more, no music), each whole and short;
a master volume; the alarms' sounds to include the phone's ringtone, the voices and the effects; a light vibration on
touches throughout; no redundant button or text; then, before sleeping, to find and fix every bug in both languages
and on the home screen's sky, to make the app much faster, prayer times exact for IACAD and Awqaf and every authority
of the world chosen by GPS, the app renamed **Minhad (منهاد)**, and evidence of the accuracy at the end.

**What was done**:
- Sounds (a helper agent, then the lead): the library is `adhan.makkah`, `adhan.madinah` (Commons, CC BY 3.0),
  `adhan.dubai` and `adhan.dubai_fajr` (the owner's files, who states he holds the rights; their tags name YouTube
  uploads, written down in SOUNDS.md), each with its opening; `fx.birds`, `fx.rooster`, `fx.waves`, `fx.rain`,
  `fx.stream` (US National Park Service, public domain; radio aporee, CC BY 3.0), whole and short, raised to about
  −18 LUFS. `adhan.egypt`: a rooftop at Khan el-Khalili, Cairo (Freesound 511003, CC0; fetched by the Fetch
  workflow on GitHub, because Freesound refuses the cloud session; licence checked in Openverse's index), the only one
  of six Egyptian candidates with a whole, clear Adhan (checked with band energy and faster-whisper; cut 90.0–295.3 s,
  opening 90.0–112.6 s). Al-Quds: the one candidate (Holy Sepulchre) holds no phrase the recogniser could hear; it
  takes the user's own. The Dubai Mall recording on YouTube was not downloaded (YouTube's terms; rule 7). Fajr's
  default is Dubai's Fajr Adhan; a voice's Fajr recording plays at Fajr (Dubai's, or the user's "<voice> Fajr").
  `build_library.py` does not yet hold the Dubai entries (added by hand): add them before running it again.
- Adhan tab: `VoiceCard` (six tiles, the voice for every prayer, its opening heard on touch) and one volume for all
  (`setVolumeAll`); prayers list without the voice row; no "turn on" button, fewer footers; a prayer can be set to a
  Sound (the effects); the library is a plain list with credits (no favourites or filters).
- Alarms: `AlarmSound.RINGTONE` and `LIBRARY` (with `short`), the sound page in four groups with Full | Short; one
  band across the wheels, more room for "Before"; snoozes kept across a restart.
- Haptics: `withTick` on buttons, rows, switches, tabs and choices; wheels and sliders tick.
- Rebrand: every visible name (app, watch app, watch faces, notifications, wordmark منهاد in Kufi, MINHAD).
- Authorities (a helper agent): profiles for Morocco, Algeria, Tunisia, Jordan, Portugal, Russia, Brunei, Moonsighting
  Committee (UK; seasonal twilight in the engine), UOIF (France), Shia Ithna Ashari (manual), regional methods; every
  ISO country mapped; the country from the offline time-zone map when there is no network (`ZoneCountries`). See
  AUTHORITIES.md.
- Review (an independent agent reading all the code but the sky): 24 findings, all fixed (permissions that did
  nothing after two refusals, Isha not lit after it began, the status notification sharing Fajr's reminder id,
  Arabic units, digits by the user's choice, the language set in Android's settings, a warning when the Adhan screen
  may not show over the lock screen, the watch's Jumu'ah and 24-hour times, the watch's official times refreshed daily,
  and more).

- Accuracy (a helper agent): IACAD's tables cannot be reproduced exactly by any single rule (Dhuhr's official-minus-
  calculated spread is 65 s, over a minute; simpler ephemerides do no better); C1 stays (527/588). Awqaf refitted from
  the official UAE Hijri Calendar for Abu Dhabi (2,038/2,118, 96.2%, held-out months 95.8% and 95.3%; Awqaf's own
  website 12/12). Routes to exact times: IACAD needs its permission (its feed refuses servers); Awqaf has an official
  API that needs a key the owner must register for. `accuracy/results/EVIDENCE.md`, `OfficialAgreementTest`.
- Authorities round 2: Karachi with the Hanafi Asr by default in Pakistan, India, Bangladesh and Afghanistan; JAKIM,
  Kemenag refitted from their own 2026 years (58–67% and 93–94% exact); Kazakhstan (DUMK, 90–94%) and Bosnia (Takvim,
  56%, an approximation) added. `accuracy/results/authorities_measurements.md`, `AuthorityTablesTest`.
- Home sky (a helper agent; `docs/sky-018/CHANGES.md`): the path behind the land above each scenery's skyline
  (`land.json` "skyline", `tools/scenery/skyline.py`), the horizon lowered where a skyline would hide the Sun at rise
  and set (`HeroGeometry.horizonFor`), the progress line fading into the Sun, cloud sets kept while their shading
  loads and read ahead (`SkyDirector.ahead`), the drift easing in near now, `RealSky.prewarm` behind the launch screen,
  pictures decoded on worker threads into reused buffers, a baseline profile; treeline specks in fog mended.
- The emulator crash (16–17 November, night): after the sky work every `real-sky.yml` run lost the emulator a few
  seconds after the app started ("device 'emulator-5554' not found", no picture, no message from the emulator and no
  out-of-memory kill). Found by experiments on the work branch (A–N in its history): not the prewarm, not the
  parallel readers, not the skyline clip, not the runner's memory; the code before `fe11503` passed and `fe11503`
  alone failed; with only the progress line's radial gradient replaced by plain colours the whole new code passed.
  A gradient brush on the path's strokes (one of them dashed) kills the emulator's graphics (SwiftShader through gfxstream); the line is
  now drawn in plain colours in a layer of its own and the same fade taken out around the Sun with one gradient-filled
  circle (`BlendMode.DstOut`). The full run then lost the emulator again as the forest lake's jagged treeline came
  in: the clip of the region above the land (360 steps) went too; the land's outline (72 steps, `SunLift.land`) is
  taken out of the same layer instead. Whether a phone's GPU minded either is not known (never on a phone). The emulator also
  crashed now and then without it (once in five runs of the code before the sky work), so one crash alone proves little.
- The green hills' autumn pictures (the colour pass of 16 November).
- Minhad Studio (a helper agent; docs/WATCH.md): `FaceDesign` (core), the `face` module's renderer, the watch's
  `StudioFaceService` (androidx.wear.watchface; not on watches that launched with Wear OS 6, where the app says so),
  the phone's editor (route `watch/studio`), the watch's settings in one page with details; the future route to every
  watch (FaceDesign → WFF on the device → Watch Face Push) and a tested prototype generator `FaceWff`.

**Tests**: see the release report; unit tests, software renders and the emulator only. **Not tested**: on a phone or
watch.

## 29. Smoothness (0.18.2, 17 November 2026, phone; watch rebuilt)

**What the owner asked**: "completely optimize the app... smooth as butter".

**How it is measured** (new, keep using it): the `bench` build type (app/build.gradle.kts) is the release build as the
owner installs it (R8, shrunk, not debuggable; names kept, `bench-rules.pro`) plus the debug test hooks, StrictMode
logging main-thread disk access from the start (`app/src/bench`) and `profileable`. `.github/workflows/smooth.yml`
(dispatch, input `label`) runs `tools/devicetest/smooth.sh` on an Android 14 emulator: cold starts, the home screen
left alone, the sky dragged, the page scrolled, the tabs, the Adhan and Settings pages, twice; `framestats.py` sums up
Android's frame statistics as the main thread's time per frame (what Minhad's code decides; the render thread and the
"late" frames are the emulator's software GPU and say little). Results on the `smooth-preview` pre-release
(`smooth-<label>.zip`: summary.txt, per-scenario gfxinfo, StrictMode places). The workflow had to be on `main` to be
dispatched. Compare builds, not absolute numbers.

**What was found and fixed** (an audit by a helper agent, verified file by file; two helpers in worktrees and the lead):
- Home: the screen's state changed every second (the clock), so the whole home screen, the sky header and the three
  pages of times were composed again each second. Now `TodayScreen` holds the state to the minute and gives the clock
  (`clock: () -> Instant`) only to what counts seconds: `LiveCountdown`, `RowStatus` ("in 2 h 5 min"), the gold line
  (an `Animatable` fed by `snapshotFlow`, read only in the Canvas). The scrub readout and the sky's hint appear through
  derived states. Days ±2 are worked out ahead off the main thread. The 0.9 sky's stars, grain, dust, land are lazy
  and its clocks stop under the real sky.
- Theme: Material's `ColorScheme` was a new instance at every recomposition (every minute, every settings change),
  recomposing every screen; now remembered per day/night. `LocalBackdrop` is no longer static.
- Settings: decoded once off the main thread and shared (`SettingsRepository.settings`, shareIn); `current()` still
  reads the store.
- Watch page: 58 days of prayer times were calculated every second on the main thread (`watchPreview`) and again per
  recomposition; now `data/DailyConfig` (configFor kept per settings, zone, date and timetable version, worked out on
  Default). The alarm editor's "next ring" no longer recalculates at every wheel step; the Adhan tab's flows run on
  Default, its system queries and `reschedule` off the main thread, its refresh once on entry.
- Qibla: compass readings on their own thread (they were ~100 callbacks a second on the main thread), Paints, brushes,
  strings and the formatter kept. (The whole Qibla screen still recomposes per reading: a bigger change, left.)
- Leaving the home tab no longer waits up to 800 ms for the sky's render thread (`RealSkyEngine.detach`, `retired`).
- The status notification's ticker and the Studio preview's per-second work off the main thread / out of composition.
- Start: notification channels off the main thread, the first screen's preference files preloaded.
- Real sky: while the Sun is dragged on a phone whose frames come slower than ~48 a second, the scene is drawn a step
  smaller (to 0.6) and enlarged by the last pass (`busyScale`, `uSrcScale` in blur.frag, `uSceneScale` in final.frag;
  the bench sets both to 1); each new drag tries a step finer; still pictures always whole.

**Numbers** (17 November 2026, smooth.yml, two rounds per run). The frame times are useless on the emulator: its
software GPU takes 150-350 ms a frame on the render thread and the main thread's time includes waiting for it (three
runs of the same old code gave a drag median of 1.3 to 12.7 ms). So smooth.sh also reads the CPU time the main thread
uses in each set of moves (/proc, `cpu.txt`): before (fd6f379; 3 complete rounds) → after (c7c4528; 4 rounds), mean
main-thread CPU: home left alone 407 → 288 ms (-29%), sky dragged 590 → 320 (-46%), home scrolled 330 → 160 (-52%),
tabs 830 → 372 (-55%), Adhan page 340 → 192 (-44%), Settings 463 → 242 (-48%): about half. (The whole app's CPU is
mostly the emulator's software rendering and did not change.) The Watch page (58 days a second before) is not in the
moves. The emulator died now and then in these runs with the old code as with the new (no message, no out-of-memory
kill): its own fault, not counted. **Not tested**: on a phone or watch.

## 30. Graphics levels: Automatic, High, Medium, Low (0.19.0, 17 November 2026, phone; watch rebuilt)

**What the owner asked** (after trying 0.18.2): "3 graphic settings: low, medium, high. The current one ... should be
high, and for medium ... the old graphics ... kind of 2D but kind of 3D a little bit ... available for all of the
sceneries. And for the low ... 2D, but even simpler ... can run on a potato ... for all sceneries, and of course an
automatic graphics setting ... on by default ... sees your phone and chooses the one that suits you."

**What was done** (the lead: settings and choice; a helper: Medium's land; a helper: Low):
- `SkyGraphics` is AUTO, HIGH, MEDIUM, LOW, stored under `sky_level`; the 0.10-0.18 choice (`sky_graphics`) is carried
  over: Ultra/High/Medium/Low (steps of the real sky) → High, Classic → Medium (`SkyGraphics.fromOld`). Settings →
  Home scenery → Graphics shows the four with what each is; Automatic says which level it chose.
- `sky/SkyLevels`: HIGH = the real sky (it still chooses its own steps, `RealSky.Tier`, no longer set in Settings),
  MEDIUM = the 0.9 sky (GPU shaders on Android 13+, Canvas below), LOW = `ui/today/SimpleSky.kt`. Automatic guesses
  from Android's own figures (`SkyLevels.guess`: a low-memory device, under ~2.6 GB or Android 7 → Low; OpenGL ES 3,
  Android 9+ and ≥3.5 GB → High; Android 13+ → Medium; else Low) and steps down a level when the frames prove it too
  slow (the real sky at its lowest step: `RealSky.stepDown`; the 0.9 sky at its lower resolution or on the Canvas:
  the frame watcher in `LivingSky`), kept until the app is updated (`sky_auto_level`, keyed by version). A level
  chosen by hand is never changed; where the real sky cannot run (no ES 3, failed starts) the home screen draws
  Medium, as before. Locked by `SkyLevelsTest`.
- Every level draws the same scenery for a place: `Terrain.of(Biome)` (`terrainFor` now takes the latitude); Terrain
  gained FOREST, ARCTIC and CANYON (MEADOW is the 0.9 HILLS). Medium: their own land in `land_layer.agsl`
  (the forest's conifer treelines and lake, the arctic's snowy massifs over a fjord, the red rock's mesas and buttes),
  `LandProfile`, the Canvas fallback and the widget; the shader's land loop now shades only the three layers a pixel
  shows (`land_layer` ~57 100 of 65 000); the older four are pixel-identical (bench). Tests: `LandProfileTest`,
  `TodayMediumSceneriesDesignTest`.
- Low (`SimpleSkyLayer`, plain Canvas, Android 8+): one sky gradient, the Sun and the moon, 90 fixed stars, two to four
  flat land silhouettes per scenery coloured by the light of the moment, the nearest into the page; everything built
  once per day, size and scenery; drawn again only when the moment shown changes; under it LivingSky stops every
  clock, the clouds, rain, birds and the breathing ring. The land is held under the Sun's path where the path is in
  the sky. Test: `TodayLowDesignTest` (all six at four moments).
- `real_sky.sh`/`real-sky.yml` photograph any level (input `tier`: HIGH, MEDIUM or LOW); `home_sky.sh` uses MEDIUM.
- Pitfall met: the first Medium drew no land at all on the emulator, for every scenery, while the WebGL bench and
  `SkyShaderCompileTest` were fine. Skia's own log (`shader_log.txt`, now saved by `real_sky.sh`) said
  "'_6_s' : undeclared identifier" in the GLSL it generated: the forest's `conifers()` had a small loop reading a
  local declared before it. Writing the loop out was not enough ("'_6_sp'" next): Android copies a function called once,
  with its only return at the end, into its caller, and copied into edgeDetail's `if (...) return conifers(...)` it
  lost the function's first local. A function that can return early is never copied: `conifers` and `spire` now begin
  with an early return that changes no result. `real_sky.sh` also saves Skia's messages whole and in order
  (`skia_log.txt`: the GLSL it generated, line by line). Check every AGSL change with `real-sky.yml`, `tier` MEDIUM.
- Time to prepare the land program: on the emulator, 0.18's Medium held its first frame 10-14 s while SwiftShader
  translated it, the first 0.19 one 25-40 s: `render` called `layerColor` in three places and the GPU's driver copies
  a function into every place it is called. Shaded in a loop of three with one call (pixel-identical on the bench,
  49 pictures). That alone did not shorten it on the emulator (24-28 s): the program held all seven terrains' code.
  Now the app builds the land program for the scenery shown (`SkyShaders.landSource`: `terrainId()` made a constant,
  so the compiler drops the other terrains; a new scenery builds its own); pixel-identical on the bench for each of
  the seven, and `SkyShaderCompileTest` compiles all seven. Compare these times (`Davey` in `shader_log.txt`) after
  any change to the land's structure.
- **Open (follow-up): Medium's land costs about 1.45 times 0.18's per frame.** Timed on the bench (headless Chromium
  draws with SwiftShader, like the emulator; `run.js` prints each pass's ms), dunes at seven moments, 0.18 and 0.19
  run alternately: 0.18 ~300 ms, 0.19 ~440 ms (the first 0.19 with three calls of layerColor was ~1 400, one call
  ~550, one terrain per program ~440). What is left is structure: 0.18 shaded inside the layer loop, where the
  driver can unroll and fold every `layer == n`; 0.19 finds the shown layers first and shades them with a layer known
  only at run time. Going back to 0.18's form makes the all-terrain source estimate past 65 000 in `SkyShaderSizeTest`,
  so that test would have to size the per-terrain programs the app compiles (folding `terrainId()`). On the emulator
  the first frames at night were 17-29 s against 0.18's 9-10 s. On a phone this is unmeasured: the land is a cached
  layer redrawn when the moment shown changes, and the frame watcher lowers the resolution, then the level.
- `real_sky.sh`'s `shader_log.txt` keeps 80 lines sorted by count, then by text: with equal counts the latest clock
  times come first, so it over-represents the night shots. `skia_log.txt` is complete.

**Not tested**: on a phone or watch. Emulator photographs and software renders only (release report).

**The dunes without the far range (High level, 17 November 2026).** The owner: "on the high setting, on the sand dunes,
I don't want the distant terrain. Remove the distant terrain from the sand dunes. I just want the sand dunes." The
range of bare rock along the horizon (`mountains()` in `tools/scenery/dunes.py`, 46-70 km off) is gone from the
script, and the scenery was baked again in a cloud session (Blender 4.5.16, CPU, `-t 3`, four `bakepart`s and
`packparts`: 20 minutes; each part held about 7.5-8.1 GB, mostly the diced ground, so parts do not save much here).
The far great dunes were lowered (`GREAT` 3.6 to 2.4): left alone on the skyline, the highest one showed against a low
Sun as a long flat-topped ridge. `lift` went from 0.0209/0.0225 to 0.0081/0.0032 (the Sun now rises and sets on a
lower skyline), the Settings picture was made again on the bench. Two things found: `STAND = 6` picked another view in
the cloud (the stand list comes out in another order on the regenerated surface), so the stand is now pinned by its
place (`STAND = (3383.75, 2305.0, -120.3)`, the 0.11 view); and that regenerated surface is not quite the PC's (near
crest about 0.8 degree lower). With no range to stand in front of it, the lowest Suns (0.7 degree, `s_l0`/`s_r0`) now
light the sand (our own slope and the far crests' rims); before, the range shadowed all of it. Sources and the thumbnail's recipe: `tools/scenery/sources/dunes.md`. Seen in the
design bench at dawn, sunrise, midday, golden hour, sunset and night; not yet on the emulator or a phone.

### 30.1 The medium graphics overhauled: the real sky's clouds, natural skylines, the red rock and the arctic redone (0.19.1 work, 17 November 2026, a helper on `medium/overhaul`)

**What the owner said** (after trying 0.19.0): "I'm disappointed with the medium quality setting. It looks so bad ...
There seems to be a problem with the clouds. Clouds kind of have straight lines coming out of them, and artifacts which
look very unrealistic, and the clouds don't seem to appear above a certain level ... there's like a line blocking them
... totally fix the clouds on the medium setting. I want this to be world class." And, for every level's dunes: only
dunes.

**Why it looked so.** The "line": the 0.9 sky deliberately kept its clouds below the text written on the sky (the
sprites faded out above `cloudTopY`, the shader's cirrus paled there). The "straight lines": the shader's cirrus was
noise drawn out a hundred times along one direction (long straight streaks across the sky), and some photographed
sprites had straight cut edges; the "artifacts": small grey cut-outs and dark backlit sprites. On the land, far ranges
were shaded by the depth below the crest straight above, so every notch let a vertical streak of light down the face;
the canyon's walls were a grid of bands and lines (they read as brickwork) over terraces; the arctic's snow was
blotches with holes and its shore black domes.

**What changed.**
- Clouds (`ui/today/SetClouds.kt`): the medium sky now shows the real sky's own baked sets
  (`assets/sky2/clouds/<id>`), chosen by the real sky's director (`SkyDirector.at`, with `SkyDirector.weather` for the
  scenery's sky, `skyBiomeOf(terrain)`, in the scenery's `signatureYear`; the tester's weather and season are honoured):
  the same sets at the same places as on High for a place and day, passing side by side and giving way to one another
  in patches along a line that wanders (an overcast's end was first a straight wall). Each set is read once at half
  size on a background thread (`CloudSets`: opacity, distance, sky light, ground light; the Sun pictures as the light
  needs them, at most 10 kept per set, at most 6 sets kept), lit for the moment into one picture (`SetClouds.compose`,
  a port of `layer.frag`'s light with the medium sky's own `Atmosphere.Light`: the Sun as high as it stands over each
  cloud, the twilight glow, the dome, light through thin cloud, undersides from below, haze to the air's colour; the
  lower clouds parting round the Sun as `parted()`; the Sun's glare over them), and drawn as one bitmap
  (`SetCloudPainter`, `SetCloudLayer`), on the GPU sky and on the Canvas sky alike. A set is lit again only when the
  light changes or it has drifted a quarter of a degree; between, it glides (`CloudLeg.speed`, anchored to the seconds
  into the minute shown, so the next minute's places follow on without a jump). The text stays readable as on High:
  behind it the brightest parts of the clouds are eased down (`SetClouds.TEXT_CAP`, 0.34 linear luminance at the
  countdown, an oval fading out). Constants: `FOCAL` 1.15 (the real sky's lens), `AMBIENT` 3.0, `GLARE` 0.8.
- The sky shader (`sky_layer.agsl`) lost its cirrus, banks, stratocumulus and overcast deck (about 7 300 of 65 000
  now); the overcast pales the bare sky a little. `Atmosphere` gained `sunlight(h, el)` and `Light.glow`.
- The director's state drives the rest: `weatherNow` for the medium sky is built from `SkyState` (overcast, storm,
  falling rain: the land's even light, the rain layer). The 0.9.9 sprites (`CloudField`, `CloudAtlas`) remain only for
  the widget.
- Land (`land_layer.agsl`, `LandProfile.kt`, the bench's `scene.js`): no notch where the Sun rises and sets (the lead's
  new path is drawn in front of the land), no cloud shadows of the shader's own; every farthest layer shaded by
  altitude; the canyon's walls in soft uneven strata with fluting, varnish streaks and a pale cap rock over rough talus,
  its near layers a desert floor of red sand with sage (rolling ground in `LandProfile`); the arctic's massifs pointed
  (`massifs`: `(1-|t|)^1.25`), dark rock on their upper cliffs with snow on the ledges, smooth snow aprons below, the
  fjord mirroring them, its near layer rocks standing in the water (layer 3 is water under its waterline; `ARCTIC`
  layer 3 is 16 dp high at 56 dp); the forest lake runs in between the wooded knolls the same way; the dunes' slip faces
  stay in shade (less bounce) and their ripples show. The dunes were already only dunes.
- `LandProfile.skylineY(x, w, geometry)`: the top of the land at x as the shader draws it (fine relief left out).
  `skylineAt(..., riseX, setX)` keeps the 0.19.0 notch rule only for SunMarkTest, until the lead rewrites that part.
- Bench (`tools/skybench`): `msets.js` ports SetClouds (scenes give their sets: `legs`), the land program is
  specialised per terrain as in the app, and `cfg.perf` times one frame of each shader (median of n, each waited for).

**Measured** (bench, headless Chromium + SwiftShader, 618 × 600 px, ms per frame, mean of the 49 scenes of
`scenes.py 1.5 terrains`, before and after run back to back): PERF.

**Tests**: `SetCloudsTest` (a set fills the whole sky up to the top of the header, sane colours at noon, sunset and
night; prints the time to light a set); the existing sky, land, cloud, director and Medium design tests pass.

**Not tested**: on a phone or the emulator (the lead runs `real-sky.yml`, tier MEDIUM). Bench and Robolectric renders only.

**Open**:
- Photograph Medium on the emulator (`real-sky.yml`, tier MEDIUM) for all six sceneries at sunrise, midday, golden
  hour, sunset and night, and on a day with an overcast and a storm (the tester's weather): the clouds' first
  appearance (they fade in over 0.6 s once lit), a drag through the day (sets change light behind the finger: is
  the lag visible?), the text over bright clouds, and Skia's log for the land program (`Davey`, compile time).
- The land is still layered and painted; next to the real sky's photographs it is plainly a drawing (the arctic's and
  the red rock's land especially: no real elevation data behind them). The near layers are thin bands under a tall
  sky. The forest's near bank and the arctic's snow bank are plain.
- Lightning, rain shafts and virga were part of the sprites; the sets have none (High draws its own).
- The widget still draws the 0.9.9 sprites (`CloudField`).

### 30.2 Candidate: the medium land from the real sky's own pictures (a helper on `medium/land`, 17 November 2026)

**Withdrawn** (30.3). Shipped in 0.20.0; the owner rejected it: "I cannot believe you just copied the high settings.
That's not at all what I wanted. I wanted something between the high settings and the low settings."

**Why.** After 30.1 the medium sky's clouds were the real sky's, but its land was still the layered land the shader
draws: next to the real sky's sceneries (Blender renders of real elevation data and scans) plainly a painting; the
red rock read as brickwork. The lead asked for a candidate built from the real sky's own land pictures, as the clouds are.

**What it does** (`ui/today/PictureLand.kt`; the bench's port is `tools/skybench/mland.js`):
- `LandPictures` reads a scenery's pictures (`assets/sky2/land/<id>`, read only: `a` colours and coverage, `k` lit by a
  white sky, `g` distance, `m` the mask, `s_*` the unit Suns) at half size on a background thread, only the band the
  medium header shows: from the picture's top down to 440 px of the real sky's 1080-wide frame under its horizon (0.41
  of the width). Every picture is read by the same normalised coordinates as the real sky samples it (the open sea's
  mask is not of its picture's proportions).
- `PictureLand.compose` lights it for the moment with the medium sky's own `Atmosphere.Light`, by the real sky's
  `landAt` (scene.frag): `LightWeights.of` the unit Suns (the moon's at night), sunlight on the colours, the glow round a
  low Sun, skylight on the sky picture (with the night's blue), an overcast's even light, `SkyState.shade`; the hour of
  colour lifted; the haze and the morning fog of the air between by distance and height, towards the horizon's colour
  in each column. Placement is the real sky's (`landUv`): the frame's horizon row on the medium horizon, its width the
  screen's; mirrored in Arabic.
- Water: the mask's red (the lake, the fjord, the pool, the meadow's lake); the open sea (no mask) where the ground the
  picture shows lies under the sea's level (`water` in land.json), as the real sky's beach works it out. A still mirror
  about the water's far edge in each column: the land above it (with a faint static ruffle and a little sky through it)
  or Medium's sky at the mirrored height; darker and bluer than what it mirrors, more so seen from above (Fresnel); the
  Sun's glade on it while the Sun is up. Wet sand mirrors a little. No waves, no wind, no seasons, no snow lying
  (the base pictures; the seasons follow the real sky's signature time of year only through its weather).
- The nearest land fades into the page at the header's foot. `PictureLandPainter` lights again only when the light of the
  moment changes (`SkyLight`, shade, overcast, fog, size, page colour), off the main thread, the last request winning;
  a new picture cross-fades over the last (350 ms; the first fades in over 600 ms over the layered land, which is drawn
  until then and wherever a scenery's pictures cannot be read: `LandPictures.hasFailed`, the 0.9 mountains). Under it
  the GPU land shader is not drawn and the land's clock does not run.
- `tools/skybench/cards.py` makes the Settings cards with it (and a fair afternoon's clouds): regenerated.

**Measured.** Lighting one picture on the JVM (`PictureLandTest`, after warm-up): dunes 19 ms, meadow 26, ocean 18,
forest 72-140, arctic 32, canyon 20 (a phone is unmeasured). Memory per scenery: the band 1.3-3.0 MB (forest and red rock
the tallest, 540 × 482), plus up to 10 Sun pictures of 0.12-0.26 MB each, plus the bitmap on show and the one fading out
(up to 1 MB each). Bench (software GPU): the layered land costs ~337 ms per frame and is drawn again whenever the moment
or its clock changes; the candidate draws one bitmap, and lights it in ~62 ms (JS, mean of 42 scenes) when the light
changes.

**Comparison** (sheets in the review folder): the candidate is the real sky's own scenery, so it is far nearer High than
the layered land in every scenery; against High it lacks the waves, the wind in the grass, the seasons and the glass's
exposure (a little darker and flatter at midday); tall sceneries (forest, red rock, arctic) rise into the upper sky as on
High, closer under the text because the medium horizon is higher on the screen.

**For the Sun's path**: with the candidate the land's skyline is the real sky's (`RealSky.skyline(context, biome)` with
`SunLift.skylineY`), not `LandProfile.skylineY`.

**Not tested** on a phone or the emulator (photograph `real-sky.yml` tier MEDIUM).

### 30.3 Medium painted again: all six sceneries in the style of the dunes (a helper on `medium/painted`, 17 November 2026; draft for section 32)

**What the owner said** (of 0.20.0): "I am very disappointed with this medium settings sceneries. I cannot believe you
just copied the high settings. That's not at all what I wanted. I wanted something between the high settings and the
low settings. I want you to remake all the sceneries in the medium settings, and I really liked the earlier sand dunes
design ... I like this design, and I want you to actually improve the medium settings and not just copy the high." His
screenshot was the 0.19.1 layered dunes (smooth painted ranks of dunes fading into haze, soft shade on the slip faces,
fine ripples, warm sand) under a calm sky, the new path in front.

**What was done.**
- PictureLand (30.2) is out entirely: `PictureLand.kt`, `PictureLandTest`, the bench's `mland.js`, its wiring in
  `LivingSky` and the path layer (Medium's ring uses `LandProfile.skylineY` again). The clouds (SetClouds, 30.1) stay.
- The dunes are untouched: their code path is pixel-identical on the bench at all seven moments.
- The other five are painted in the dunes' manner (`land_layer.agsl`): every face of a hill, a mountain or a butte is
  lit as one smooth surface by the light of the moment (`faceSlope`: the crest's slope over a window that widens down
  the face, so the seam between two faces runs down from each summit and softens, as the dunes' crests do); colour in
  broad soft fields; fine texture only near (ripples on sand, grass across the near hills); haze from layer to layer. The
  grids of crowns and cones, the strata, gullies, varnish and blotches of 0.19 are gone. A steep face takes its skylight
  from the dome (`skyUp`), and the air in front of a high face is the air higher up, so snow at dusk is blue-violet and
  pink at sunset rather than brown.
  - Green hills (the meadow): far soft hills, rounded hills, a reservoir (layer 2, still water like the forest lake),
    its near shore rising at the sides and standing in the water, a bank; woods in soft darker fields; round crowns of
    oaks along crests in groves (`crowns`).
  - Ocean: the open sea as before; the beach painted as drifts with ripples; the far headland lit as a face.
  - Pacific Northwest: a snow-capped volcano (`LandProfile.volcano`: one broad cone with a blunt summit over a low
    range; snow from its shoulders up over grey rock and dark forest), a fir treeline across the lake (its columns break up
    down the stand, no stripes), taller firs framing the lake on the near shore, the lake a calm mirror.
  - Arctic: snowy peaks lit face by face, dark rock on the steep upper faces with snow in the couloirs between its ribs,
    snow aprons; rocks standing in the fjord, grey, a cap of snow on each; a snow bank in front.
  - Red rock: a great butte after Cathedral Rock (`LandProfile.cathedral`: a rounded base on its talus, five spires of
    different heights, a smaller butte elsewhere) over a far rim of mesas; walls in faint soft strata, a little fluted,
    a paler cap; a band of cottonwoods along the floor (crowns on its skyline), red sand in drifts, a pool in the near
    bank (`banks`), a sand bank in front.
- Water: the lake, the reservoir, the pool and the fjord's near water are the calm mirror (sky and far shore, darker and
  bluer with Fresnel); the haze over water follows its height on the screen, so the lake and the water in the near shore
  meet without a step. Nothing stands on a near shore where it lies under the water.
- The Canvas renderer (Medium below Android 13) draws the hills, the forest, the arctic and the red rock from the same
  profiles (five layers), as the Canvas can.
- Profiles changed (Kotlin `LandProfile` and the bench's `scene.js`): HILLS (spec and lake), FOREST layer 0, CANYON
  layers 1-3 (spec too); haze distances: hills 40/12/4, forest's volcano 22 km, arctic 10/5, red rock 20/6.
- `LandProfileTest`: the still-water test now includes the hills' reservoir; the shore-rising test covers the forest, the
  hills and the red rock's pool; the red rock test checks the far rim and the great butte (layers 0-1: flat tops on sheer
  walls) and its spires (layer 2 is now the floor). Same strictness, the new places.
- Settings cards for Medium regenerated (`cards.py`, a fair afternoon's sets).

**Measured** (bench, SwiftShader, 618 x 600, ms per frame, mean of the 42 scenes of six sceneries at seven moments, run
back to back): land 329.5 (0.19.1 layered land) → 312.6; sky 19.0 → 18.6. The land program estimates 46 300 nodes of
65 000 (0.19.1: 59 000).

**Not tested** on a phone or the emulator: photograph `real-sky.yml`, tier MEDIUM, all six (look for the AGSL pitfalls:
the new helpers `crowns` and `faceSlope` begin with an early return).

## 31. The Sun's path, Medium from the real sceneries, the level over the pictures (0.20.0, 17 November 2026, phone; watch rebuilt)

**What the owner asked** (after trying 0.19.0): Medium "looks so bad ... I want it to look absolutely breathtaking";
its clouds had "straight lines coming out of them" and did not "appear above a certain level ... like a line blocking
them"; in Settings the scenery pictures did not change with the level ("even if I select low ... they stay to the
high"), and the level should be chosen "without having to scroll up and down repeatedly"; the Sun's path: "I don't like
that part of it gets hidden behind mountains ... zero consistency between the sun path on each scenery ... make a smart
fix"; and on High "remove the distant terrain from the sand dunes". "I want this to be world class."

**What was done** (the lead: the path, Settings, merging and checks; helpers: Medium in sections 30.1 and 30.2, the
dunes at the end of section 30):
- **The Sun's path** (`SkyGeometry`, `LivingSky` layer 4b, `SunLift`): one arch over every scenery and every level.
  Its height is in proportion to the sine of the Sun's apparent elevation (a cosine of the time through the day) and
  the time runs evenly between sunrise and sunset (`timeWarp`'s day segment straight), so it is an even, round arch
  in every place and season; in proportion to the elevation it rose almost straight from the horizon near the tropics
  and met itself at noon in a point (Medium's "tent"). No lift onto each scenery's skyline any more and no horizon
  lowered per scenery (`HeroGeometry.horizonFor`, `RealSky.sunLift`, `LIFT_SHARE` removed; `lift` in land.json is no
  longer read). It is drawn after the land (Medium, Low) and with nothing cut out of it (High): never hidden. Where
  the land stands in front of the Sun itself, a ring on the path shows where it is (`SunLift.skylineY` from land.json's
  `skyline` for High and for Medium's picture land; `LandProfile.skylineY` for the layered fallback; Low keeps its land
  under the path). Prayer times are untouched; the marks stay where the Sun is at each prayer (`SunMarkTest`; its
  retired rule, the land opened where the Sun meets the horizon, replaced). `LivingSkyTest` locks the arch (symmetry,
  a round top, the same over every terrain) and the skyline lookup. The bench (`tools/sky3d/bench.js`) does the same.
- **Settings → Home scenery** (`SceneryScreen`): a four-way picker (Auto, High, Medium, Low) at the top, what the level
  is under it (for Auto, the level chosen for the phone), and every scenery picture shown as that level draws it,
  fading from one to the other. Pictures: High as before (the dunes' made again); Medium from the bench
  (`tools/skybench/cards.py`, the picture land and the cloud sets); Low from the app's own code in a software render
  (`SceneryCardPicturesTest`). `SceneryScreenTest` chooses Low and checks it is saved and described.
- **Medium** (30.1, 30.2): the real sky's cloud sets, chosen by its director and lit on the CPU (`SetClouds`), over
  the whole sky; the land from the real sky's own pictures lit on the CPU (`PictureLand`), with a still mirror for the
  water; the layered land of 0.19 kept as the fallback. Light: no GL ES 3; pictures relit off the main thread only
  when the light changes.
- **High dunes**: the far rock range removed and the scenery baked again in the cloud (end of section 30).

**Tested**: unit tests and design renders; the bench; High on the Android 14 emulator (dunes, Pacific Northwest,
Arctic, Red rock at sunrise and midday: the same arch everywhere, the ring at sunrise behind the land; two of the
eight photos lost to the emulator's slowness, a locked screen and an "isn't responding" just after the first frame).
Medium on the emulator: release report. **Not tested**: on a phone or watch.

## 32. Medium painted again (0.21.0, 17 November 2026, phone; watch rebuilt)

**What the owner said** (after trying 0.20.0, with a screenshot of the layered dunes): "I am very disappointed with
this medium settings sceneries. I cannot believe you just copied the high settings. That's not at all what I wanted. I
wanted something between the high settings and the low settings. I want you to remake all the sceneries in the medium
settings, and I really liked the earlier sand dunes design ... I want you to actually improve the medium settings and
not just copy the high."

**Decision**: Medium is its own drawn sky, between High (rendered pictures of real places) and Low (flat shapes). The
lead had chosen to light High's own land pictures for Medium (section 30.2); that is withdrawn. The owner's
screenshot of the layered dunes (section 30.1's land) is the standard every Medium scenery is held to.

**What was done** (a helper on `medium/painted`; section 30.3 has the detail): `PictureLand` removed; the dunes
unchanged; the other five painted again in the dunes' language (smooth faces lit by the moment, haze from layer to
layer, soft colour fields, fine texture only near): Green hills over a reservoir, the beach and the open sea, the
Pacific Northwest's snowy volcano over a fir-lined lake, the Arctic's peaks lit face by face over a fjord, Red rock's
great butte with its spires over red sand and a pool. The clouds stay the real sky's sets lit for Medium (`SetClouds`).
The Canvas fallback draws the same shapes. Bench land 329 to 313 ms a frame; the size estimate 59 000 to 46 300. The
Settings cards for Medium were made again. Not yet on a phone.

## 33. Medium from the owner's paintings, and a bug hunt (0.22.0, 18 November 2026, phone; watch rebuilt)

**What the owner said**: 0.21's painted layered land was never released; he rejected it from its pictures ("the trees
look so ugly", the Arctic, the ocean's dunes in front, the green hills, the red rock) and asked for original styles:
first 5, then 10 concept styles for every scenery, made one scenery at a time with constant self-criticism, each
sitting between High and Low. Of the sixty he chose (18 November 2026): **the dunes keep the old layered land** ("i did
not like any of the 10"); **the Pacific Northwest** style 6 (anime background) with the layout of style 5; **Green
hills** style 4 (bold illustration); **the Arctic** style 5 (painted relief) with the front rocks of style 9; **the
Ocean** style 4 without the distant land; **Red rock** style 6. And: "btw i am stilling noticing some bugs in the app. i
wont tell you what the bugs are so you would actually work hard to fix all the bugs."

**PaintedLand** (`ui/today/PaintedLand.kt`). The five chosen paintings are pictures, not shaders: each was painted
again (by helpers, in Python, in the cloud session: `/tmp/claude-0/medium_styles/work4..6`, not kept) in seven lights,
night, twilight, the low Sun at the left and at the right, day at the left and at the right, noon: land and water only,
the sky transparent, 1080 x 1440 with the true horizon on row 900, the same framing in all seven. `tools/medium/pack.py`
turns them into `assets/medium/<id>/<state>.webp` (2.3 MB for the five) and `meta.json` (the skyline, for the Sun's
ring). The Settings cards (`scenery_medium_<id>.webp`, all six) are then made by the bench from these pictures under
the app's own sky (`tools/skybench/cards.py`: run it after `pack.py`, which writes the painter's own card first). The phone draws its own sky, Sun, moon and clouds (the real
sky's sets, `SetClouds`), then the two lights nearest the moment cross-faded by the Sun's height and side
(`PaintedLand.weights`: smooth, the morning's light from the left, the evening's from the right; mirrored in Arabic),
muted by an overcast sky (a colour filter). Pictures are decoded in the background at about the size they are shown,
three at most kept. If they cannot be read, the 0.21 layered land is drawn instead (still in `land_layer.agsl`). The
dunes and the 0.9 mountains keep the layered land.

Rules learned on the way, locked by `PaintedLandTest` and the packer:
- The phone shows the picture down to about row 1110 (the page covers the rest): everything that matters stands
  between the skyline and row ~1100, nothing near is cut by the frame (the first Green hills cut its oak in half).
- **The land stays below the countdown**: at most 0.225 of the width over the horizon (row 662). The first Arctic's
  snowy peak stood behind the white digits and made the time unreadable; its range was lowered by scaling the heights,
  not flattening the tops, and the Pacific Northwest's firs and Red rock's spires were made to the same rule.

How they were reviewed: each scenery under the app's own sky in the bench (`tools/medium/review.py`, seven moments over
Dubai with the real sky's clouds, `tools/skybench`), criticised, and sent back until right.

**Bugs** (two helpers: the screens on `fix/bugs-ui`, the logic on `fix/bugs-logic`; both merged):
- Screens (software renders at 360 dp, both languages, text at 1.3 and 1.5; new `HomeFrameDesignTest`,
  `PagesDesignTest`): the tester's banner covered Isha's row (now the page keeps room for it, `AppFrame`); with large
  text Isha went under the tab bar; labels cut ("Mediu", voice names, "Hour-s", "Always / -on", the Qibla readouts'
  names, the hero cards' overline); "PM" alone on a line; alarms listed in the order made (now by prayer); the
  tester's page black on the night sky; the alarm editor's bar let rows show through; a Hijri month's first day
  clipped; Arabic: "متابعة الأذان" on alarms, a doubled "الساعة", "°10±".
- Logic (each with a test but 6 and 7): (1) a notification-only alarm before a prayer stayed an hour after the prayer
  began; (2) the watch's times could run out, and it kept the old time zone's hours after travel (the phone now sends
  again when the day or the zone changes); (3) with Random Adhan the watch deleted the full recordings the next day;
  (4) a replaced recording never reached the watch, and was sent on the main thread; (5) a newer official timetable
  waited for a restart; (6) the Watch page's preview ignored the official timetables; (7) the High sky's step down was
  kept for ever (now until the next update); (8) the likely cause of "isn't responding" on High's first start (the
  surface bound under the main thread's lock while the GPU finished: `glFinish` now first, outside it; not confirmed
  on a device).
- The lead: tapping the Adhan tile on a prayer with the user's own recording put the Makkah voice in its place;
  Settings said "Automatic: High" where the real sky cannot run and the home screen draws Medium.
**Second bug hunt** (the owner: "you still have not found the bug i was talking about ... Find all the bugs in the app
and fix them"; four helpers, one per area, each bug proven by a test that fails on the old code where possible):
- Widgets named the old prayer next to the next one's countdown for up to 15 minutes after each change (the minute's
  update came before the full one: `Widgets.shown`); automatic location refreshed only on the first screen (now each
  time the app comes back); "Israel" written in place lists (now Palestine, rule 9).
- A prayer's notification stayed 90 minutes (now until the next prayer); **the same prayer never alerts twice** (the
  handled (prayer, date) pairs are kept: clock put back, early firing); **an alarm due but not yet delivered is never
  lost** (and a prayer missed while the phone was off gets its Adhan or the late note at the boot); **Direct Boot**:
  after a restart before the first unlock (Samsung phones restart themselves at night) the prayer alarms run from a
  copy of the times in device-protected storage (`AlertStore`; only `SystemEventsReceiver`, `AlertReceiver` and
  `AdhanService` are direct-boot aware; `NoorApplication.container` is made after the unlock; a user's own recording
  falls back to the default Adhan then). Not yet confirmed by a real locked restart.
- Watch: timetables compared by value (any phone setting re-sent everything to the watch); the tasbih complication's
  old count came back; the Studio face's Jumu'ah; an honest "Updated ... ago"; a watch set up alone takes newer
  official times at once; two-digit hours on the tile with 24 h.
- Home: after a while away the Sun ran to the moment the app had left, then jumped.
- The tester's demo keeps the user's own scenery on disk (Start again lost it; an app closed mid-demo never gave it back).

**The owner's two bugs** (screenshots, 18 November 2026): the notification cut the prayer's time ("Dhuhr · 12:0…": the
title now shrinks to fit, the collapsed line names the place by its own name; `StatusNotificationTest` at the Galaxy's
220dp); the readout while the Sun is dragged had its last line squeezed into 20 px, a row of dots (now three lines in
the countdown's place; `HomeFrameDesignTest.assertWhole`). Both tests fail on the old code.

**The countdown in the status bar** (the owner, with a screenshot of Samsung Clock's timer chip): Android 16's Live
Updates. `StatusNotification.buildLive`: Android's own template (custom views are never promoted), its chronometer
counting to the prayer (or from it in the "since" period), the promotion requested both ways Android 16 reads
(`android.requestPromotedOngoing`, `FLAG_PROMOTED_ONGOING`), `POST_PROMOTED_NOTIFICATIONS` in the manifest, compileSdk 36.
Settings: the notification (now on by default; its switch shows on only with the notification permission) and
"Countdown in the status bar" (on by default; "Needs Android 16" below it; a note and a way to Android's settings when
the user turned promotion off for Minhad). Below Android 16, Minhad's own notification as before. **Not seen on a phone**:
Robolectric stops at Android 15.

- Found, not fixed: the bundled IACAD timetable ends on 30 November 2026 (from 1 December Dubai's times are
  calculated, about 90 % exact, the rest within a minute, until IACAD's next tables are added); an alarm whose time
  passed while the phone was off is skipped without a "missed" note; a few small file reads on the main thread
  (`AlertLog.update` from `AdhanService`, Studio's settings file, `rememberDaylight`'s once-a-minute calculation); the
  tester's banner and page are English only (to be removed before release).

## 34. The owner's notes on 0.22.0 (0.22.1, 18 November 2026, phone; watch rebuilt)

**What the owner said** (with a screenshot of the shade): the notification's countdown "shows up very small and it is
in Arabic numerals, even though I have the Western numerals in the app settings. It should always follow the app
settings regardless of my phone language settings. Also, there's no need to write next prayer ... nothing shows up in
the status bar, like a timer ... Like Samsung clock app"; "I really don't like the sun path line ... in the medium and
high settings. They mostly only appear inside the terrain, and the sun is not really visible most of the time ... find a
smart solution"; and the compass's poor-accuracy text "should display the figure 8 or something ... visually appealing".

**The notification.** 0.22.0's Live Update used Android's chronometer: the phone's digits (Arabic-Indic on his Arabic
Galaxy) and small, in the card's header. Now Minhad writes the countdown itself, in the app's digits, as the title (and
the chip's text, `setShortCriticalText`), every second while the screen is on (`StatusTicker`, `Ticking.live`). "Next
prayer" is gone from both looks. **The chip**: Android decides, and a maker may add rules (in One UI 8's betas other
apps' Live Updates needed a developer option, "Live notifications for all apps"; reports differ on the stable release).
`LivePromotion` looks a moment after posting: `FLAG_PROMOTED_ONGOING` stays only on a promoted notification. Not
promoted: Minhad's own notification comes back (its large countdown) and Live Updates are not tried for a day or until
the switch, the permission or the version changes; Settings says what happened (accepted / not shown by the phone /
turned off for Minhad, with a way to Android's promotion settings). So the next report from the owner says whether
Android or the phone is in the way. Not seen on a phone.

**The Sun's path.** A helper made it a "dial" (`fix/sunpath`: one arch on a baseline over the land, the Sun drawn in
front of everything). The owner, from its description: "i really dont like how you did the new sunpath. it does not make
sense", then "i want the most accurate and exactly like real life sun path". The dial was reverted before release
(it made the Sun rise and set in mid-air); 0.22.1 keeps 0.20's path, and the real Sun's path is the next work (section 35).

**The compass.** The poor-accuracy hint is a glass card with an animated figure 8: a phone held screen up, its top away,
tilting in 3D as it travels the figure (the owner's reference video; the first versions leaned in the picture's plane,
stood upright, or turned along the line, and none looked like a phone in a hand), a fading gold trail, one line of text.
Its own perspective (Robolectric ignores `android.graphics.Camera`). `QiblaCalibrateDesignTest`.

## 35. The Sun's real path (0.22.2, 18 November 2026, phone; watch rebuilt; a helper on `sun/real`)

**What the owner asked**: "i want the most accurate and exactly like real life sun path", "exactly like real life
anywhere in the world", "regardless of app language setting"; and, shown how tall the land is on the path's true scale,
"Hidden like real life" (the Sun hidden behind land that stands in front of it; the ring on the path shows where).

**What was done**:
- `core`: `SolarPosition.horizontal` (SPA's azimuth beside the elevation, the elevation computed exactly as before;
  `elevation` itself untouched), `SunPath.track` (every 6 minutes, every minute for an hour round a noon above 70°),
  `SunPath.azimuthAt`. `SunAzimuthTest` against the Astronomical Almanac's low-precision Sun (0.05° el, 0.08° az).
- `SunPanorama` (app): the side the noon Sun is on decides the facing (south, or north in the southern hemisphere and on
  the tropics' poleward-noon days); azimuth from the noon Sun's, unwrapped from noon; within 1° of the zenith the azimuth
  is not used and the track goes on evenly in time along the top (the zenith day is continuous, no NaN); a step across the
  zenith goes the way the Sun travels. The window shown exactly: Fajr..Isha (missing: sunrise an hour before / sunset an
  hour after; missing too: the whole day).
- `SkyGeometry` (rewritten, no `rtl`): `k` px per degree = min(width·0.86 / the window's azimuth span, (horizon − arc
  top) / noon's apparent elevation, (foot − horizon) / the deepest apparent elevation in the window); centred. `y` =
  horizon − k·apparent(el) above and below. Before Fajr and after Isha a monotone Hermite carries the moment to the edge
  the Sun comes from / goes to. `dragX`/`fractionAt`: the path's x wherever it runs one way; where the tropics' path turns
  back on itself (Makkah in June: the Sun's azimuth moves away from north after sunrise until about 67° up), the dragging
  axis goes straight on in time across the turn (the finger and the drawn Sun part there by up to about 25° of azimuth).
  `SkyDetent` uses `dragX`.
- No mirroring of the scene in Arabic: `LivingSky` and the widget pass `rtl = false` into everything of the scene; the
  light's side (`RealSkyFrame`, `SetClouds`), the painted land's light (`sunRight`) and the stars' facing
  (`SkyView.facingNorth`) follow the Sun's real side. The gold "day so far" is the path up to the Sun (not a side of the
  screen); under the horizon the path goes on faint and dashed from Fajr to sunrise and from sunset to Isha.
- Benches: `tools/skybench/panorama.js` (a port, the Almanac's Sun) used by the Medium bench and the High bench.

**Tested**: `SunPathRealTest` (19 place-days: Dubai Nov/Jun/Dec, Makkah 27 May zenith day, 21 Jun, 15 Jul, Jakarta,
Nairobi, Sydney Jun/Dec, Johannesburg, London, Oslo Jun/Dec, Tromsø Jun (midnight Sun)/Dec (polar night), Reykjavik; three
header sizes): every drawn angle across and up / k equals the Almanac's within 0.12°, Shuruq/Maghrib marks within 0.6 dp of
the horizon, every mark on screen, dragging monotone the way the Sun moves and invertible each minute, no step over a fifth
of the width, no NaN. `SkyLanguageTest`: the sky renders identically in Arabic and English (medium Canvas and low).
`LivingSkyTest`, `SunMarkTest` updated. **Not tested**: on a phone or an emulator.

**Weakness, honestly**: on the true scale the arch is small on a short header: Dubai in November k = 1.77 dp/degree, the
arch 81 dp tall and about 240 dp wide on a 412 x 400 dp header; in June k = 0.92 (noon 88°), a steep climb and a flat top.
The land at the sides (High's PNW, Arctic, Red rock) hides the low Sun for hours (the owner chose that).

### 35.1 The Sun's path: Simple (default) or Real sky (0.23 work, 18 November 2026, a helper on `sun/modes`)

**What the owner asked**: "there should be an option to show the real accurate sun path depending on the date and
location, but the default option should be to show the same sun path consistently anywhere you are"; then "the default
sun path, which is consistent, it should have some realism ... like where the sun rises and sets, depending on your
location. But the shape should not change."

**What was done**: `AppSettings.sunPath: SunPathMode { SIMPLE, REAL }`, default SIMPLE (DataStore key `sun_path`), chosen on
Settings → Home scenery under the graphics level (two segments in the same capsule, "Simple" / "Real sky", one line under
it; English and Arabic). `SkyScene.realPath` carries it to `SkyGeometry`, so every Sun and path follows it (Compose layers,
High's frame through `SkyLook`, Low, the widget; the benches' `sunPath` option).
`SimpleArch` (Simple): y = horizon − (horizon − arc top)·sin(π·u), u the day's progress from Shuruq to Maghrib: always the
same half sine, top at the arch's top at the middle of the day. Its ends at the real azimuths of sunrise and sunset from
the noon Sun's (facing the noon Sun as the real path does: in the southern hemisphere it rises on the right), on one fixed
scale: half the width = 135°, held 3 % of the width from the edges. Evenly in time. Under the horizon a fixed dip (half of
the depth under the horizon at the edges) to Fajr and Isha at their real azimuths (at least 3 % of the width outside
sunrise/sunset), and on to the edges in deep night (monotone curves). Fallbacks: polar day: the arch over the whole day, its
ends at the margins, on the horizon outside it; polar night: no arch, the whole day in the dip, highest at noon in the middle;
only one of sunrise/sunset: the other mirrored about noon; Fajr before midnight or Isha after it: the night's part ends at its
mark. In Dubai the arch is 196 dp wide on 21 December, 211 dp on 18 November and 356 dp on 21 June (412 dp screen), always 81 dp
tall on a 400 dp header.

**Tested**: `SunPathSimpleTest` (Dubai Nov/Jun/Dec, Makkah 27 May and 21 Jun, Sydney Jun/Dec, Oslo Jun/Dec, Tromsø Jun/Dec;
two sizes): the normalised shape is sin(π·u) within 1e-4 everywhere, x even in time, the ends at the Almanac's azimuths within
0.2° (or held at the margin), the Sun's direction, marks (Shuruq/Maghrib on the horizon, Fajr/Isha under it, Dhuhr at the top),
polar day never under the horizon and polar night never over it, dragging monotone and invertible minute by minute, no NaN.
`SceneryScreenTest`: Simple by default, Real sky chosen and kept. The real path's tests (`SunPathRealTest`, `LivingSkyTest`,
`SunMarkTest`) run with `realPath = true`. **Not tested**: on a phone.

**Weakness**: with a fixed height and real ends, a short winter day far north is a narrow, tall hump (Oslo 21 December:
121 dp wide, 81 dp tall).

**The status-bar countdown on Samsung (confirmed on the owner's phone, 18 November 2026).** With 0.22.1 Settings said
"Android accepted it" but no chip showed; the owner then turned on Developer options → "Live notifications for all apps"
and the countdown appeared in the status bar. So on One UI (8) Android promotes Minhad's Live Update and Samsung shows
it only with that developer switch. 0.22.2: on Samsung phones the setting says so and opens the steps (and Developer
options, or "About phone" where they are turned on). The countdown's sign was drawn after the digits in a right-to-left
shade ("2:08:17−"): it is now kept left to right (LRI + LRM, `StatusNotification.ltr`; Robolectric's text engine needs
the mark); and the Live Update is one line shorter: the prayer and the countdown on its first line (`titleLine`).

**0.22.3 (18 November 2026, phone; watch rebuilt).** The owner (screenshot): the Live Update's first line read
"Maghrib · 5:34 PM  −1:…" on his Galaxy: a notification's title is one line and the shade ends it with dots.
`StatusNotification.fittedTitle` keeps everything and its order and tightens the spacing step by step (two gaps, one gap,
no dot, narrow spaces), with AM/PM at 0.8 and the seconds at 0.86 (as the home screen writes a countdown), until
`titleFits` (the notification title's own text size with the font scale, bold, across the screen less 133 dp as measured
on his 411 dp Galaxy, less 3 %) says it fits; only where nothing fits (360 dp at 1.3× for long lines) the seconds go.
`LiveUpdateTest` tries 1800 combinations (longest names, times, ten-hour countdowns, both languages and digit sets, 1.0–1.3×,
360–448 dp): all fit with their seconds from 411 dp at up to 1.15×; every real case fits from 384 dp; three real lines are
too long at 360 dp and 1.3× (reported). The place line now has its city (`withCity`, as the widgets: "Umm Suqeim Second,
Dubai"). Not yet seen on the phone.

## 37. The countdown keeps ticking when Minhad is closed (0.22.4, 18 November 2026, phone; watch rebuilt; a helper on `fix/live-ticker`)

**What the owner said** (Galaxy, One UI 8 / Android 16, the phone in Arabic with Arabic-Indic digits, Minhad in English
with Western digits): the status-bar countdown "works well. But ... sometimes it doesn't work when I close the application
totally ... the countdown timer freezes ... I want it to always work no matter what."

**Why it froze.** Where Minhad writes the countdown itself (the phone's digits differ from the app's, his case, and
always for the Live Update, whose title and chip are Minhad's), `StatusTicker` rewrote it every second inside the app's
process. Swiped away (or put to sleep by One UI), the process ended and nothing rewrote it until the next minute alarm,
which a closed or restricted app may not get promptly.

**What was done.**
- `notify/StatusCountdownService`: a foreground service of the documented "special use" type (Android 14+:
  `FOREGROUND_SERVICE_SPECIAL_USE`, the manifest's `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` gives the reason), `stopWithTask`
  false, `START_STICKY`. It holds the status notification (same id, 4600) only while Minhad writes the countdown; it stops
  (and gives the notification back to the ordinary path, `STOP_FOREGROUND_DETACH`) when Android's Chronometer can tick it,
  and takes it away when the notification is turned off. The notifications ask to be shown at once
  (`FOREGROUND_SERVICE_IMMEDIATE`).
- Battery: no wakelock, no waking alarm. The ticker runs only while the screen is interactive; the service's own
  SCREEN_ON / USER_PRESENT receiver rebuilds and restarts it the moment the screen comes on, SCREEN_OFF stops it.
  Nothing runs while the notification is off or ticked by Android.
- `StatusNotification.refresh` → `StatusCountdownService.keep`. **Where Android lets it start** (Android 12+ forbids a
  foreground service from the background except in documented cases): Minhad on screen (the settings flow, and
  `MainActivity.onStart` rebuilds it if the service is gone); `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`
  (`StatusRefreshReceiver`); `TIME_SET`, `TIMEZONE_CHANGED`, `LOCALE_CHANGED` (same receiver; listed exemptions); a
  prayer alarm (`onPrayerAlarm`: the prayer alarms are alarm-clock alarms when the exact-alarm permission is granted,
  which Android exempts; without that permission they are inexact and this path falls back); any time where the user
  turned battery optimisation off for Minhad; always below Android 12. **Where it is refused**: the non-waking minute
  alarm alone, the service's own restart by Android after it ended the process (`START_STICKY` with no intent: it tries
  `startForeground` and stops if refused), any other background rebuild while the service is not running (one already
  running is kept: nothing needs starting).
- **The fallback** (never a crash, never a loop): `ForegroundServiceStartNotAllowedException` is caught; the countdown is
  then written **to the minute** (h:mm, `Widgets.minuteCountdown`, ticked as its minute changes, `Ticking.seconds`
  false), so it is never seen frozen on a second; the non-waking alarm is armed at the countdown's next minute
  (`Widgets.nextMinute`) as the safety net. If the service itself fails to go foreground after a start it stops, says so
  in the log, and is not started again for 15 minutes (`brokenUntil`).
- **The tester's Notification tests** (the owner: "a way for me to test the notifications ... the longest possible
  combination"): Settings → Testing → Notification tests (`testing/NotificationTests`). Presets (Longest English
  "Jumu'ah · 12:07 PM −10:27:15, Mohammed Bin Rashid Al Maktoum City, Dubai", Longest Arabic, Arabic-Indic digits, After a
  prayer +29:5x, Ten hours to Fajr, Maghrib late at 10:45 PM, Just before the Adhan −00:05 then +, Sunrise), switches
  (Live Update or Minhad's own, digits, 12/24 h, language), and a line saying what was posted (Live Update or own; drawn by
  Minhad or Android's Chronometer; held by the service or to the minute; which spacing `fitTitle` chose and whether the
  seconds were kept) and what Android did with the chip (`LivePromotion`). It goes through the same `show` as the real
  notification (`StatusNotification.test`), the same id, service and ticker. "Back to the real notification", leaving the
  Testing page or the Testing strip gives the real one back; Minhad being swiped away does not (so the test can be seen
  ticking with the app closed), and the strip says "notification test" on every page meanwhile.
- Tests: `StatusCountdownServiceTest` (the start, foreground with the special-use type, the app's digits on a phone in
  Arabic and the other way round, the sign first, survives `onTaskRemoved`, ticks only while interactive and resumes on
  SCREEN_ON, the refused start falls back to the minute with the alarm armed, no service when the digits match, stops and
  removes the notification when turned off) and `NotificationTestsTest` (every preset as a Live Update and as Minhad's own,
  12 and 24 h: posted under the real id, the first line fits at 411 dp and keeps the prayer, its time and the whole
  countdown). Robolectric, Android 14: **not seen on a phone**. Whether One UI keeps the service through "Close all", its
  "Sleeping apps" / "Deep sleeping apps" lists or a force stop is seen only on the phone (a force stop ends every app's
  services and alarms until it is opened again; that is Android's rule, not bypassed).

## 38. The widgets redone (0.23.0, 18 November 2026, phone; watch rebuilt; a helper on `widgets/v2`)

The owner: "totally improve the widgets. The next update will be totally about widgets... a lot of options" and, of
the first renders, "it's better to have the prayer Adhan time next to the prayer name, and display the area name next to
the city name". A helper built it on `widgets/v2` (not merged, no version bump), the lead and an independent design
reviewer criticising each round of renders. Details: [DESIGN.md](DESIGN.md#home-screen-widgets-0910-0911-0913-0914),
"The widgets of 0.23".

- **Six kinds** (`widget/WidgetKind.kt`): Next prayer, Today's prayers and Minhad sky (the three receivers placed before
  keep their class names, so placed widgets survive the update, with 0.22's look as their defaults), and new: Countdown
  ring, Prayer strip, Hijri date. Each chooses its layout for its size (`WidgetRender`).
- **Options per widget** (`WidgetOptions`, `WidgetOptionsStore`, keyed by the widget's id, removed in `onDeleted`, moved
  in `onRestored`), on a settings page with the widget itself live at its top (`WidgetConfigActivity`,
  `android:configure` with `reconfigurable|configuration_optional`).
- **Layouts** are generated by `tools/widget/layouts.py` (each with a shadow-free twin for light backgrounds, since a home
  screen cannot change a text's shadow); the signs of the six times by `tools/widget/icons.py`; the seconds wheel
  (`tools/widget/SecondsWheel.java`) regenerated at 40 dp in Plex Regular, Arabic-Indic digits at their own advances and
  15 % larger (they are smaller than Western ones in Plex), and drawn smaller per widget by shrinking its AnalogClock.
- **Not used, on purpose**: Android 12's `RemoteViews(Map<SizeF, RemoteViews>)`. AOSP's `mergeRemoteViews` (how a home
  screen applies a partial update) does not look into the map, so the countdown's minute (a partial update) would never
  change on a sized widget. Each widget is rebuilt for its size when the launcher reports a new one instead.
- **Fixed on the way**: a home screen lays a widget out in the phone's direction (an Arabic phone mirrored an English
  widget): the root's direction is now set from the app's language. Tinting the seconds wheel filled its square (an empty
  `<shape>` takes the tint): its size is now a transparent colour item.

Evidence (software renders and Robolectric, not a launcher): `WidgetGalleryTest` draws every kind at 3–9 sizes, in
English and Arabic, over sky, glass, light and other options, after a prayer, with the phone in Arabic and the app in
English, with Arabic-Indic digits and 24 hours, at font size 1.3, into `app/build/widgets` (the picker's pictures:
`WidgetPickerPicturesTest` and `tools/widget/previews.py`), and fails on any text cut short, wider than its view, squeezed, outside the widget,
overlapping another, in the other digits, a countdown not left to right, a layout not the one for its size, or a text under 4.5:1 (3:1 over the sky or the
wallpaper) against the pixels drawn under it. `WidgetOptionsTest`: options per id saved,
read, removed, moved; defaults; receivers declared; contrast of every palette; the ring's progress; the sign first in
both digit sets; the next occasion and its days with the Hijri adjustment. `WidgetsTest` and `WidgetsChangeTest` (0.9.14,
0.22) adapted: the seconds wheel read against the real clock at the widget's scale, the minute's partial update, the old
prayer never beside a new countdown. `WidgetSettingsDesignTest`: the settings page in both languages.
**Not verified**: on a real launcher (One UI or Pixel): the restricted-mode fonts, the shrunken AnalogClock wheel, the
settings entry in the widget's long-press menu, the partial updates of the new kinds, `setViewLayoutWidth` on the
wheel, the system corner radius, Material You colours.

## 39. Widgets on a real system (0.23.0, 18 November 2026; a helper on `widgets/harness`; testing only, nothing for users)

**Why**: Robolectric's renders of the widgets have differed from the owner's Samsung phone more than once (sections 16
and 18: a home screen inflates a widget in a restricted context in which a TextView ignores an app's fonts). So the
widgets are now also photographed as a real Android system draws them, on an emulator.

**How it works**:
- `tools/widgethost` (module `:widgethost`, package `com.noor.widgethost`): a tiny separate app that is a widget host,
  as a launcher is. It must be another app: Android's `RemoteViews` gives a host of the *same* package the app's own,
  unrestricted context (`getContextForResourcesEnsuringCorrectCachedApkPaths`: same package → the host's context,
  otherwise `createApplicationContext(..., CONTEXT_RESTRICTED)`), so a host inside the phone app would load resources a
  launcher ignores. It is built only by the workflow and never given to users; the phone app is unchanged.
- The host (`HostActivity`) deletes what an earlier launch bound, allocates widget ids on its `AppWidgetHost`, binds
  them with `bindAppWidgetIdIfAllowed` (allowed by `adb shell appwidget grantbind --package com.noor.widgethost`, the
  documented developer path) with the size in the options bundle (min = max = the size, host category home screen,
  Android 12+ also `OPTION_APPWIDGET_SIZES`) and, on its host views, `updateAppWidgetSize` with the list of sizes, as a
  launcher does. Binding makes Android send the provider its `APPWIDGET_UPDATE`: the app's own `onUpdate` →
  `Widgets.refresh`; nothing is simulated. Its theme is the system's DeviceDefault (light or dark), since a widget's
  theme attributes resolve against the host's theme. Background: the system wallpaper (`FLAG_SHOW_WALLPAPER`) or a
  neutral grey; the system bars hidden.
- Which widgets: `spec=auto` (default) takes every provider the app declares (`getInstalledProvidersForPackage`, in the
  manifest's order), each at its target cells (Android 12+), its smallest resize, the whole width and one row more, a
  launcher cell taken as 90×110 dp with 8 dp between cells. So new widget kinds appear by themselves. Exact sizes:
  `Provider=WxH,WxH;Provider=WxH` (dp; simple or full class name); `+key=value` after a size puts strings in that
  widget's options bundle. Each provider starts a page; sizes that do not fit the screen go on to the next page.
- It logs (tag `NoorWidgetHost`, each line with the launch's token): PROVIDERS, BOUND (id, provider, size), UPDATE
  (each RemoteViews received, with its layout), ERROR (the host had to show its error view: the widget could not be
  inflated), READY when every widget has had an update and none came for 4 s (TIMEOUT after 120 s), then BOUNDS and
  VIEW lines: every visible text as Android shows it, with its size, colour, lines and whether it is cut short.
- `tools/devicetest/widgets.sh <app apk> <host apk> <out>`: Dubai chosen (manual, `TestHookReceiver` CITY), time zone
  Asia/Dubai, a fixed clock for each picture (`TIMES`, default 18 November 2026 07:00 UTC = 11:00 in Dubai); for each
  pass (`PASSES`, default `en-US:en:western ar-SA:en:western ar-SA:ar:arabic`: phone in English; phone in Arabic with
  Minhad in English and Western digits, the owner's phone; phone and Minhad in Arabic with Arabic-Indic digits), each
  system theme (`THEMES`: `cmd uimode night`) and background (`BGS`), every page: `screencap` → `<name>.png`, the host's
  lines → `<name>.txt`. `ON_BOUND` runs a command for each bound widget (`$ID $PROVIDER $SIZE $OPTIONS`), for widgets
  whose own options are saved per id (the host then waits `HOLD` ms). `widget_crops.py` cuts each widget out
  (`crops/<Provider>_<W>x<H>/`, and a labelled sheet per widget and size).
- `.github/workflows/widgets.yml`: on a push to `widgets/**` that touches the harness, or by hand (inputs: API levels as
  a JSON list, passes, themes, backgrounds, times, spec). One job builds the debug app and the host; one emulator job per
  API level (pixel_6 profile, 1080×2400 at 420 dpi = 411 dp wide). Each publishes `widgets-<branch>-api<N>.zip` on the
  pre-release `widgets-preview` (pictures, crops, the host's lines, `widgets_log.txt`: the host's, the app's process's
  and the widget service's lines, and the whole logcat gzipped).

**How to run it**: Actions → "Widgets on real Android (emulator)" → Run workflow on the branch (a push to `widgets/**`
that changes the harness also runs it with the defaults). Then download
`https://github.com/SultanAlmarri/Noor-Islamic-Smartwatch/releases/download/widgets-preview/widgets-<branch with - for />-api<N>.zip`
(curl works from a cloud session). A full run (3 passes × 2 themes × 2 backgrounds × 3 pages = 36 screens per Android
version) takes about 12 minutes of emulator time after a 6-minute build; a page settles in 10–15 s.

**To add a widget kind, size or option**: a new provider in the app's manifest is picked up by `spec=auto` with no
change here. For chosen sizes: `spec`, e.g. `TodayWidget=270x110,320x160+style=ring;SkyWidget=380x200` (the
`+key=value` pairs go into the options bundle and are printed under the widget). For options saved per widget id by the
app itself, the workflow's `on_bound` (the script's `ON_BOUND`) runs a command for each bound widget with `$ID
$PROVIDER $SIZE $OPTIONS` set, e.g. `adb shell am broadcast -a <a debug action> --ei id $ID ... -n
com.noor.smartwatch/com.noor.app.debug.TestHookReceiver`; the host waits 15 s after binding before the page counts as
ready, and the app must refresh that widget when its options change. The host does not open a widget's configuration
activity (it logs a NOTE when one is declared).

**First results (18 November 2026, Android 14, 15 and 16 emulators; nothing here was seen on a phone)**: every widget
bound, updated through the app's own path and drawn without an error view, in all 36 screens per version. Phone in
Arabic with Minhad in English: the countdown, times and dates in Western digits, the prayer names in English; Minhad in
Arabic: Arabic names and Arabic-Indic digits throughout. What the pictures show that the Robolectric renders did not:
at the providers' smallest resize sizes the content does not fit (NextPrayer 110×40 dp: the time cut to "…" and the
countdown hidden; Today 180×110 dp: three of six prayers, cut to "…", the next rows cut off; Sky 180×90 dp: the
prayer's name cut to "…"; Today 270×110 dp shows three prayers); the sky picture's rounded corners are a little smaller
than the background's, so a thin blue or sand rim shows at some corners. The Android 16 image (API 36) ran reliably.

**Limits**: an emulator's launcher is not Samsung's One UI: the host reproduces what Android itself does (binding,
options, restricted inflation, the system's digits and fonts), not One UI's own cell sizes, padding, corner rounding or
dimming of the wallpaper in dark mode. The automatic sizes take a launcher cell as 90×110 dp, which is only roughly a
phone's. The pictures are the system's drawing with a software GPU (faithful, slow). The clock is set to the same moment
before every page, so the countdowns agree to a second or two. `widgets_log.txt` has "Widget host dead" errors from the
widget service: the previous page's host was stopped while the app was still updating its widgets; harmless.

## 40. The countdown exact against the clock, the timer without the icon (0.23.1, 18 November 2026, phone; watch rebuilt)

**The owner:** the status-bar timer was "a bit off from my phone's actual time. I want it to be exact" (his screenshots:
the chip one second behind the widget), and "I don't want the app's logo to appear in the Samsung clock style timer".

- **Rounding.** The time left was rounded down: at 20:27:52 it read 8:50:07 to a 05:18:00 Fajr, one second short of
  the clock's own reckoning. `Countdowns.timeLeft` (core) rounds it up, so the countdown is the prayer's time less the
  time the clock shows, and reaches 0 on the Adhan; the time since stays rounded down (+00:52 at 05:18:52). Followed by
  `Content.countdown`, the widgets (`Widgets.elapsedSeconds`, the wheel's shift −p, `nextMinute` one second after a
  whole minute), Android's Chronometer in the notification (base 999 ms later before a prayer) and the watch preview.
- **Latency.** The notification's next second was built only once that second had begun; `StatusTicker` now builds it
  300 ms ahead for the instant just after the change (`nextChange`) and posts it 12 ms before it. The home screen's
  ticker gives each second 110 ms ahead (0 without animations), so its digits' 320 ms roll is half done on the second.
  `StatusTickerTimingTest`. On the phone, the shade and the launcher still take a frame or so to draw.
- **The icon.** Android draws a Live Update's chip from the notification's small icon and its short text, with no API to
  leave the icon out; at the owner's word the Live Update now carries the crescent made transparent
  (`ic_notification_clear`), unless Settings → "Minhad's icon beside the timer" is on (`AppSettings.statusChipIcon`, off
  by default). The shade's card still names Minhad in its header. Whether One UI keeps an empty gap for the icon is seen
  only on the phone.

**0.23.2 (18 November 2026).** The owner (screenshot): the timer still "a few milliseconds off", and a gap where the
icon was ("there absolutely is a way to get rid of the space ... only after you have exhausted every single method ...
make the space the prayer's symbol"). Android's documentation says the chip always includes an icon, and One UI's Live
Notifications take a chip icon (`android.ongoingActivityNoti.chipIcon`) in place of the small icon; whether either
slot takes the icon's own width is seen only on the phone. So `StatusNotification.slotMode` (Testing → Notification
tests, default 3): 0 the transparent crescent, 1 a transparent icon 1 × 48 px, 2 that given as One UI's chip icon, 3
both, 4 the coming prayer's symbol. Timing: each second is handed over 80 ms ahead (`StatusTicker.earlyMs`, tuned there
against the phone's clock drawn to the second), and "Timer counted by the phone itself" (`statusChipSystemTimer`)
gives the Live Update Android's chronometer instead (exact on the phone's clock, in its digits, without the sign).

## 41. The widgets redesigned (0.24.0, 19 November 2026, phone; watch rebuilt; a helper on `widgets/v3`)

The owner installed 0.23 and was "very disappointed": small, hard to read, not Apple-like. His Galaxy photos showed
two real bugs: a second, smaller corner inside Samsung's clip (our background drew its own rounded card and outline)
and the 4×1 strip's bottom row cut off (Samsung's real height is smaller than the size we built for). The lead drew a
mock-up; the owner asked for it "better and more Apple-like" (vivid skies, SemiBold, colourful signs) and for complete
customisation. DESIGN.md, "The widgets of 0.24", says how it is built now. In short:

- **Plex everywhere, as pictures**: every text drawn in IBM Plex into pictures (a home screen ignores an app's fonts),
  placed by padding in one layout (`widget_v3.xml`); the countdown's minutes at full size and the seconds wheel (now in
  SemiBold) at up to 40 dp on their baseline. The old layouts (`tools/widget/layouts.py`'s), `WidgetSky`'s land and
  clouds and `WidgetArt`'s cards are no longer drawn (still in the tree; remove when 0.24 is out).
- **One corner**: no corner of our own; the root is `@android:id/background` clipped to the system radius.
- **The real size**: a map of layouts by size on Android 12+, each also 16 % shorter (Samsung).
- **Every minute a full update, on its instant**: built 800 ms ahead, handed over 50 ms before the change (the seconds
  wheel turns on the clock's second; until 0.23 the minutes changed several hundred ms late). In process while it
  lives, an alarm as backstop. The lead's countdown rounding (0.24: the time left rounded up) is followed throughout.
- **Customisation**: every option the owner listed, plus row order and the prayers shown; a page with a live preview
  at small, wide and large; Settings → Widgets; legibility kept by computation (`WidgetLooks`), with warnings.

Rounds: r1 Next and Today, r2 the rest, r3 the customisation (sheets were in /tmp/claude-0/widgets3/r1..r3 during the
session). Tested: the widget tests above, Robolectric software renders only. Not tested on a phone: Samsung's real
sizes against the map of layouts, the hand-over timing on a real launcher (its redraw takes its own time), memory with
several sizes' pictures per widget (each picture is as small as its ink; the background is drawn at 1 px per dp),
the picker's previews. `widgets.yml` (section 39) should be run on this branch before a release.

**0.24.1 (19 November 2026).** The owner tried 0.23.2's slot modes 1 to 3 on his Galaxy: the gap stayed ("keep trying").
Two more, in the same list: 5, One UI's Now Bar path (`android.ongoingActivityNoti.automation`, as the tigerduck app
found One UI 8.5 needs) with the narrow chip icon; 6, One UI's own Live Notification card (`style` 1, primary info,
`chipExpandedText`, the narrow `chipIcon`, and the manifest's `com.samsung.android.support.ongoing_activity`), which One
UI shows only for apps on its list. Next if both fail: the coming prayer's symbol (mode 4), the owner's last resort.
Also: the Adhan starts at full volume by default (`AlertSettings.gradualSeconds` 0; the owner); phones that still had
the old default, 10 seconds, are changed once (`noor_migrations`/`adhan_full_from_start`).


## 42. As if Apple had made it: a new mark, the watch redesigned, a month's timetable, a new welcome, the phone's finish (0.25.0, 22 November 2026, phone and watch)

**The owner** (22 November 2026, a new cloud session): "take over the Minhad app ... totally improve the app in every way
possible. All the features, the user interface ... from the widgets to the smartwatch app, to the settings ... really
focus on Apple's design philosophy. Really, make this application as if it was made by Apple themselves ... everything
from the opening animation to how settings are organized ... The app's logo, anything you can think of ... You have
full freedom, and I give you permission to do anything you want."

**How it was done.** The lead first rendered every phone and watch screen of 0.24.1 and looked at each (the tests'
software renders; all tests passed before anything was touched). Finding: the phone's pages were already one system
(0.14) in the sky (0.15) with good widgets (0.24); what still told Minhad from an app of Apple's was listed (DESIGN.md,
"The interface of 0.25") and each item done. Three helpers worked in git worktrees of their own at the same time, on
parts that stand alone: the watch app, the month's timetable, the welcome. Gradle ran through one lock
(`flock /tmp/noor-gradle.lock ./gradlew --no-parallel ...`): two builds at once do not fit in this machine's memory.

**What 0.25.0 is**

- **A new mark** (`tools/brand/logo.py` writes all of it: run it after changing it): the crescent and the khatam star
  in pale gold over the Earth's edge at first light. Phone and watch launcher icons (adaptive, with a one-colour layer),
  the launch screen's mark, the status bar's sign and its transparent twin (`ic_notification_clear`). The old flat navy
  icon with the off-centre crescent is gone. Six candidates were compared at launcher sizes first.
- **The opening** shows the Earth's edge rising with the dawn under the mark before the dusk opens (`Opening.DAWN_MS`).
- **The phone's finish** (DESIGN.md, "The interface of 0.25"): a colour for every kind of sign in the lists (`Tints`);
  pages that slide over one another and follow Android's predictive back gesture; touches that give (`pressScale`);
  Settings with a page for the notification bar and a page About Minhad; "What's New" once after the update
  (`WhatsNew.EDITION`: raise it and rewrite the rows when a later version has news); quick actions on the launcher icon
  (touch and hold Minhad's icon: Qibla, Adhan; `res/xml/shortcuts.xml`, opened like a widget's tap); the action of each
  "Needs your attention" row as a capsule.
- **A wide screen** (`HomeLayout.columns`, from 600 dp): the day's times in two columns and a taller sky. The lead
  rendered the home screen at the size of the owner's Galaxy Fold opened out (`TodayFoldDesignTest`, 690 × 830 dp) and
  found the Sun's path flat and running through the countdown's caption; that is what this mends.
- **The watch app redesigned** (a helper; `docs/WATCH_025_NOTES.md`, WATCH.md "The look of the watch app (0.25)"):
  the home screen's first screenful is the next prayer alone over the sky of the moment with a much larger countdown;
  black pages with dark platters, a coloured disc for each sign, green switches, one type scale in Plex with the real
  SemiBold; the Qibla's arrival a green field; both tiles redrawn. What it computes, its formats and its tiles' logic
  are untouched. An independent reviewer then ranked 20 findings ("three-quarters of the way": engineer's wording in
  Settings, craft at the round screen's edges, two highlight styles); the helper worked through them (the notes say
  which, and what still falls short).
- **A month's timetable** (a helper; `docs/TIMETABLE_NOTES.md`; `ui/timetable/`, route `timetable/{month}`): from the
  date sheet's "Month's timetable" button, a whole Gregorian or Hijri month as a table (today lit, the next prayer in
  gold, Fridays and Ramadan marked), swiped month to month, shared as text. Each day comes from
  `PrayerProvider.resolve` as the home screen's does; `TimetableTest` compares 797 days with the home screen's path
  (Dubai's official IACAD month among them). It was in the owner's first brief and had never been built.
- **The Adhan and alarms area** (a helper, on the review's findings; `docs/ADHAN_025_NOTES.md`, DESIGN.md "The Adhan
  and alarms area (0.25)"): the tab opens on one switch always named "Prayer alerts"; what is in the way is one row
  with one Fix button (a sheet lists several); one row "Adhan voice" for every prayer in place of the six tiles; the
  prayers with coloured signs; one segmented control in the whole app, readable by night (`SegmentedContrastTest`);
  Minhad's own slider; a prayer's kinds of alert as a list with a check; everything under a switch that is off looks
  off; alarms as one grouped list; the editor with units in the wheel's band and Cancel and Save in the bar; the
  ringing screen with the time at the top.
- **Qibla, the watch page, accuracy, location** (a helper, on the review's findings; `docs/PAGES_025_NOTES.md`): whole
  degrees ("Turn right 83°"; the exact bearing once, quietly: 258.3°), the dial's letters and numbers in Plex, one
  line where there were two, a calibration sheet of three steps with Done; the watch page shows one watch (the user's
  Minhad Studio face, drawn live); the accuracy page's dozen cards are two cards and three grouped lists, each
  statement word for word as before (`AccuracyGroupsTest`); the location page's rows are the Settings ones.
- **The welcome** (a helper; `docs/WELCOME_025_NOTES.md`): see that file; it also carries the release audit's three
  corrections (the location sentence made true, the background-location disclosure as Google Play asks for it, a
  step that leads to exact alarms on Android 12 and later).
- **For a release** (a helper read the code; `docs/RELEASE_AUDIT.md`, `docs/RELEASE.md`, `docs/PRIVACY.md`,
  `docs/STORE_LISTING.md`): what Google Play will ask, what the apps send and store, every licence's obligations, and
  a checklist from today to "published" with nine decisions that are the owner's (D1 to D9). Done in 0.25 from it:
  the privacy policy's row and the Acknowledgements page under About, the true location sentence, the exact-alarm
  step, the tester's options out of a store build (`-Pminhad.store=true`, `BuildConfig.TESTER`). **Not done, and
  waiting for his answers**: the rest of RELEASE.md Part 2, first of all D1 (proof of the rights to the two Dubai
  Adhan recordings, one of which is the default Fajr Adhan), then the private upload key, the target API level, the
  bundles, and whether Minhad Studio's face may ship.

**The owner, later the same day:** "you don't have to follow all the rules 100% ... you can break some of the rules if
you see fit ... criticize the app and criticize your decisions ... is this the best we can do? Is this what Apple would
do? ... I want you to finish the job." How this was read is in CLAUDE.md ("The owner"). So: independent reviewers who
saw only the renders judged the phone (39 findings) and the watch (20); every "must" and nearly every "should" was acted
on (the notes files say what was not, and why); the Qibla page, until then protected, was corrected (not restyled).

**Seen on Android itself** (GitHub's emulators, software GPU; `home-sky.yml` on the work branch, Android 14 and 15):
the new launcher icon in a real launcher; the opening (the Earth's edge and the dawn rise under the mark, the dusk
opens); the home screen with the real sky at eleven moments in two places; the Qibla page. The first run's Android 14
job lost its emulator after the first launch ("Pixel Launcher isn't responding" before Minhad had started; the second
run of both passed). That run also showed a drag of the Sun begun at the screen's edge taken by the back gesture and
closing the app: hence `systemGestureExclusion` on the sky (the second run's Qibla pictures follow the drag, so the app
stayed). **Smoothness** (`smooth.yml`, main thread CPU per set of moves, ms): 0.24.1 on `main`, three rounds: tabs 330,
290, 310; Adhan 120, 170, 140; Settings 150, 160, 200; home scrolled 140, 150, 150; sky dragged 160, 300, 420. The work
branch, five rounds after a first run on a visibly slower machine: tabs 270, 850, 330, 300, 310; Adhan 120, 130, 140,
150, 140; Settings 160, 180, 160, 170, 160; home scrolled 120, 200, 150, 150, 200; sky dragged 340, 540, 160, 280, 310.
Level within the emulator's noise (one outlier in the tabs): the new motion and signs cost nothing that can be measured
there.

**The second review** (`docs/REVIEW2_025_NOTES.md`). With everything merged, a second independent reviewer judged the
finished phone app "about nine-tenths of the way" and listed 30 findings; all the "must" and "should" ones were done
the same evening (see that file, and ADHAN_025_NOTES.md and PAGES_025_NOTES.md, "Second review"). Halfway through, the
session's model reached its usage limit; the owner switched the session to Claude Opus, which finished the work from
where it had stopped (a helper's half-done changes were read, compiled, kept and completed). New tests:
`NumeralsInStringsTest`, `ButtonContrastTest`, `AccuracyStatementsTest`, `PlaceTextTest`, `QiblaKaabaContrastTest`.

**Released** (22 November 2026): `main` at `ceccf72`. GitHub on that commit: `android.yml` run 113 passed (every test,
both APKs, the watch faces validated) and republished `dev-latest`: the phone link was downloaded and reads Minhad
0.25.0, versionCode 50; the watch link 0.25.0, versionCode 36. `device-alerts.yml` (the real alarm → Adhan path on
Android 14 and 15 emulators) passed (run 53); `watch-face.yml` (Wear OS 6 emulator) passed (run 18). `home-sky.yml`
(run 42) photographed the sky at every moment, the opening and the drag on both emulators, then failed at its last step:
a "Minhad isn't responding" dialog, raised by the emulators' software GPU during the 9-second drag (seen in earlier
runs too), hid the Qibla tab from the script. `home_sky.sh` now closes such a dialog first (`3a940a5`); that run and
the other two the push started were cancelled after a few minutes by something outside the session (not a failure;
not re-run). Locally, on the final code: prayer engine 154 tests (4 skipped by design), alerts 20, phone 161, watch 44,
no failures; both release APKs built. **Nothing of 0.25 has been run on a phone or a watch.**

## 43. The Adhan tab redesigned, alarms like the phone's clock, Qibla on one screen, signs of the sky, real alert sounds (0.26.0, 27 November 2026, phone and watch)

**The owner** (27 November 2026, after using 0.25): "make the next update focusing on the UI as well. I want the modern
Apple aesthetic ... I didn't say copy Apple 100%. I just said take inspiration ... Some of the colors and icons I don't
really like." In order: the Qibla tab must "fit all in the screen, like I don't have to scroll up and down for the
compass accuracy"; the Adhan section "totally redesign[ed] ... intuitive": the master volume "doesn't really make sense"
(all Adhans at once, or each its own), "All prayers" and "Adhan voice" were weird, "why can't I hear the Fajr version",
"why is it that the Adhan is still starting up gradually? ... by default it should be at the normal volume from the
beginning", "use the icons you used on the home screen", days easy to choose, per prayer vibrate / start gradually /
volume / days, and a better way than "Adhan, short Adhan, sound, notification, silent"; the sounds replaced by five
real (never AI-generated) short alert sounds, "beep beep ... birds chirp chirp", and the short Adhan "just says the
first Allahu Akbar, Allahu Akbar"; the alarms "should look very similar to the Samsung clock app ... Even when you set
an alarm"; the settings' icons not "copy and pasted Apple"; the app icon's crescent centred. During the work: "I
actually want the crescent centered, like in the middle, vertically and horizontally"; "the horizon, it's not like
showing. It's too small"; on Qibla, "remove unnecessary stuff ... people don't need to read this. I don't want you to
squish everything down and make the compass look horrible"; and "all the icons in the app, like in the settings and
stuff, should have the same relative theme [as the prayer icons]. But it wouldn't make sense for the other icons to
show different times of day."

**How it was done.** Three helpers in git worktrees at once (the Adhan section; the sounds; the alarms), the lead on
the mark, the signs and Qibla; then an independent review of every render ("not ready to ship yet": four MUST, about
fifteen SHOULD); a fourth helper fixed the Adhan and alarm findings while the lead fixed the rest.

- **The mark** (`tools/brand/logo.py`, `place()`): the drawn crescent's box on the field's centre both ways, the star
  inside its curve, the crescent 19 (was 22) so the Earth's edge shows; the edge at 75.5 (the review: still readable
  at 48 px). The welcome's `Mark` reads the same numbers.
- **Signs of the sky** (`IconTile`, `IconTileLook`, `Tints`): every sign of the app is a small disc of sky of its
  colour, deeper at the top and warmer towards its horizon, a hairline of light on the rim and the sign in white, as
  the home screen's `SkyDisc`; only the sky's colours (day blue, night indigo, dusk violet, dawn coral, sunset amber,
  sea teal, gold, sand, stone). The welcome's signs and What's New use the same disc (`SignTile`). A first version
  (faint tinted discs) was replaced the same day at the owner's word. `IconTileContrastTest`.
- **Qibla** (`QiblaScreen.kt`, `QiblaFit`): the page fits the screen (the dial takes what the rest leaves, never under
  260 dp; only a screen too short scrolls); "Turn right 83°" with the way to turn drawn; one card with the Qibla, the
  heading and the accuracy (its meter: a button to the calibration guide); the note under the readings (the exact
  bearing, the phone's estimate in words), the accuracy card and "Hold your phone flat" across the needle are gone.
  `QiblaFitDesignTest` (360×740: fits, dial at least 280 dp), `ScreenshotTest` (every Qibla shot fits a 915 dp phone).
- **The Adhan tab** (`docs/ADHAN_026_NOTES.md`): the prayers with their sky discs, time and what each plays; "Every
  prayer" (sound, volume, Start softly, vibrate; "Mixed" shown as a bare slider and a third switch state; a change
  that overwrites prayers that differed says so, with Undo); a prayer's page (sound, volume, Start softly, vibrate,
  stop after, days, test); one sound picker (Adhan: whole or opening only, each voice with its Fajr version to hear;
  alert sounds; notification only; my sounds). **Start softly is per prayer and off by default**; why the Adhan still
  rose: 0.24.1's one-time change reset the global rise only when it was exactly 10. A new one-time change
  (`adhan_full_from_start_026`) turns every rise off once. Format: `PrayerAlert.gradualSeconds` as a 10th field and
  `pgrad=1`, older readers ignore both; a watch still on 0.25 plays such a prayer at full volume from the start.
- **Alarms** (`docs/ALARMS_026_NOTES.md`): Samsung Clock's list (next-alarm header, one card per alarm, long press to
  select, Delete in a solid bar) and editor (the ring time large, the wheels, the day letters, name, Sound / Vibration
  / Snooze rows, Cancel and Save at the foot on a solid bar, no tab bar). One day selector everywhere (`WeekDays`,
  `DayLettersContrastTest`).
- **Sounds**: five real recordings (`docs/SOUNDS.md`): three beeps of a microwave oven (PDSounds, public domain) and a bedside alarm clock beeping in fours (Mathieu Kappler, CC BY-SA 4.0), a chickadee, pygmy nuthatches' "pip-pip" and a solitaire's whistle (US National Park Service, public domain); one version each, 1.6–4 s, about −17 LUFS. Old ids read as their replacements (`SoundIds.RENAMED`: birds → chickadee, rooster → pip-pip, waves → whistle, rain → three beeps, stream → alarm clock; `SoundIdsTest`). Commons' file host refused this cloud session with "429 Too Many Requests" for hours (never worked around): the beep candidates were added to `tools/sounds/adhan_sources.json` and fetched by GitHub's `fetch-sounds.yml` (run on the work branch; Commons' API re-checked each licence), then judged from spectrograms and envelopes. Every Adhan opening is now exactly the first "Allahu Akbar, Allahu Akbar" (cut points from the voice band's energy, spectrograms and faster-whisper "medium" in Arabic; Egypt's held all four takbirs before; the others end in the pause with a short fade); `build_library.py` holds every cut and writes SOUNDS.md (`--keep-whole` leaves the whole Adhans byte for byte). Nothing was heard: the owner should listen.
- What's New written for 0.26 (EDITION 26).

**Tests and what was not tested**: locally on the final code: prayer engine 161 tests (4 skipped by design), alerts 21, phone 173, watch 44, no failures; both release APKs built (phone 0.26.0, versionCode 51, 59.5 MB; watch 0.26.0, versionCode 37, 10.2 MB). New tests: `IconTileContrastTest`, `QiblaFitDesignTest`, `SoundIdsTest`, `SoftStartTest`, `SoftStartDispatchTest`, `AdhanMigrationTest`, `EveryPrayerTest`, `DayLettersContrastTest`, `AlarmsDesignTest`, `AlarmsPhoneDesignTest`, `PrayersDesignTest`. Assertions changed only to the new truth (each says so: the Qibla note and the exact bearing no longer shown, "Hold your phone flat" under the dial, the alert sounds' ids). **Not tested**: anything on a phone or a watch (the layouts, the wheels and long press under a thumb, the sounds' loudness and the volume preview, the one-time change on an updated phone); the sounds were judged from spectrograms and measurements, never heard; the emulator workflows were not run for 0.26 before release.

**Released** (27 November 2026): `main` at `e2ea692`. GitHub's `android.yml` run 116 on that commit passed (every test,
both APKs) and republished `dev-latest`: the phone link was downloaded and reads Minhad 0.26.0, versionCode 51; the
watch link 0.26.0, versionCode 37. **Nothing of 0.26 has been run on a phone or a watch.**

## 44. The owner's second list: times of du'a, the exact Moon, the star's opening, his Adhans, simpler everywhere (0.27.0, 28 November 2026, phone and watch)

**The owner** (28 November 2026, after using 0.26), in order: Medium's sea (waves, High's camera), Medium rain, the
Sun's path on the dunes' and hills' horizons, Maghrib→Isha true to astronomy, remove the Real sky path and the
countdown option; Settings without unnecessary text, the privacy policy inside the app, Acknowledgements (first "remove
it", then "keep it hidden in About"), "Language & numerals", the Settings tab always to its root, Theme in one tap,
a shorter Watch page, remove the accuracy page and the tester's options, search for calculation methods; widgets with
a working preview, real pictures and the same look at every size; alert sounds Full | Short and Random, replaced again
("a bird chirping 2 times"), Master volume, the bell Sound → Notification → Silent, alarms to 24 hours with a volume,
delete my sounds, the voice's Fajr switch, a real player, durations, custom Stop after, tests in 5 seconds; Qibla
steady, "Hold your phone flat" on the compass; the notification's countdown cut into dots, and sized to its room;
the status bar's icon and phone-timer options removed, a picture and working steps. Then new: times of du'a with
authentic evidence ("I really care about verifying the authenticity of all the evidences and the correct
interpretation as the big Sunni scholars define it"; English only from published translations), the prayer of Dawud,
the Islamic days in the calendar ("not some random Shia day ... I don't want any bid'ah"), the Sun's path switch, the
Moon "100% accurate" and a Moon page, an opening built on the logo's star, and eight Adhans he bought (Makkah,
Madinah, Al-Quds, Egypt, each normal and Fajr), the repository made private for them.

**How it was done.** Ten helpers in worktrees (sky; widgets; Adhan and alarms; sounds; settings; notification; times
of du'a; moon; opening; integration), the lead on Qibla, the calendar, What's New, merging and review. The religious
content was checked twice independently (two researchers; sunnah.com and dorar.net refused automated access, so open
datasets that mirror sunnah.com and pages that reproduce dorar.net's verdicts were used; the owner should open the
sunnah.com links once: `docs/DUA_TIMES.md`). The eight Adhans' Fajr versions were confirmed by speech recognition
(faster-whisper hearing «الصلاة خير من النوم»); two files' own tags name Egyptian sources for the Fajr Adhans (the
owner chose to keep his naming: the "Al-Quds Fajr" file is tagged «أذان الفجر مصر»); before a store release the owner
must confirm with the seller that his purchase covers these exact recordings (tags: Quran Radio, alaa mazzika, Yahia
Elbashar). Notes per part: `docs/SKY_027_NOTES.md`, `WIDGETS_027_NOTES.md`, `ADHAN_027_NOTES.md`,
`SETTINGS_027_NOTES.md`, `NOTIFICATION_027_NOTES.md`, `DUA_TIMES.md`, `MOON_027_NOTES.md`, `SOUNDS.md`.

**The review** ("would Apple ship this?", two independent reviewers over the software renders of every changed
screen, then fixed): Settings (the Hijri stepper on its own line, a value that does not fit goes whole under its title,
Asr shows only "Standard"/"Hanafi"), the Adhan section (Master volume's line, "Fajr tomorrow" when the next alert is
not today, four bell shapes so colour is never the only difference, alarms' heading on one line), the notification (a
time is never cut: the Live Update drops the time whole, then the name), the du'a page's (i); the Moon page (no black
window, its picture remade when the Moon or the theme changes, Arabic plurals), the full Moon in twilight at Medium
(drawn over the clouds as seen through them, whole from the end of civil twilight: `MoonSeenTest`), the header's halo
where the Moon stands behind it, the "Drag the sky" hint kept off the Fajr/Isha marks, the newborn star (light before
shape; no ghost crescent as the dusk opens: `MarkStarTest`). Commits `dc1a5c4` and `0ae7ace`.

**Tested.** Unit and render tests in this session: core 191 (4 skipped by design), alerts 24, wear 44, app 202, all
passing; both release builds (phone 0.27.0, versionCode 52; watch 0.27.0, versionCode 38). On emulators (GitHub,
software GPU): the sky at Medium (`real-sky.yml`, Android 14), every widget bound and photographed on
Android 14 and 16 (`widgets.yml`), the home sky through a day in Dubai and Istanbul on Android 15 (`home-sky.yml`: the
dunes' and hills' Sun paths, the du'a sign at midnight). **Not tested:** anything on a real phone or watch (the
owner's purchased Adhans, the alarms, the notification's Live Update, the Moon page, the opening on a phone); the
Qibla sensor part of `home_sky.sh` has found no Qibla tab since 0.26 (its uiautomator dump finds nothing while the sky
animates), so the compass was checked by the JVM tests only.

**The test machines.** Since the repository is private (28 November 2026) GitHub runs its workflows on smaller
machines (2 cores, 7 GB, 14 GB of disk instead of 4, 16 and 72): the emulator jobs first ran out of disk ("Not
enough space to create userdata partition": every emulator workflow now frees disk first), then the home-sky job ran
out of memory as its animated part began, with nothing in its log but "The runner has received a shutdown signal"
(the emulator with the software GPU takes 5 GB; the Gradle daemon is now stopped before it, as in `real-sky.yml` and
`smooth.yml`), and a cold start takes up to 15 s there, so the stills are now taken 35 s after the launch (at 20 s
some showed the launch screen still fading). `home_sky.sh` logs the runner's memory (`hostmem.txt`) and publishes the
stills before the animated part (`home-sky-api*-stills.zip` in the `home-sky-preview` pre-release); `home-sky.yml`
takes the Android versions as an input (`apis`, e.g. `[35]`) to spend fewer minutes.

**The privacy policy** has its contact (minhad.app@gmail.com) and publisher (منهاد, Minhad in English) from the
owner (28 November 2026); its date is filled in the day it is published on the Play Store.

**Released** 28 November 2026 (`3763a72`, Android build and tests run 46188064011; the `dev-latest` APKs read
0.27.0 / 52 and 0.27.0 / 38 with aapt2). Its first build was cut at 40 minutes, the job's old limit, on the smaller
runners (now 90). On the release pushes: the Adhan alarm path on Android 14 and 15 (`device-alerts.yml`) and the sky
at Medium (`real-sky.yml`) passed; `home-sky.yml` photographed the whole day on both, then found the Qibla tab for
the first time since 0.26 and the emulator went offline as the sensors were set (the runner had memory to spare; not
seen before, not yet explained), so its shader check had no log to read. **Open:** the opening's recording on those
runners (25 s, animations on) shows only the launch screen, never the opening or the home screen: a cold start there
takes over 10 s, but the screen not changing for 25 s is not explained either. Check it on the owner's phone first
(does the star's opening play and the home screen come within a second or two?), then on an emulator with more room.

## 45. The notification, adaptive (0.28.0, 29 November 2026, phone only)

**The owner** (29 November 2026): "I want the next update to be totally focused on the notification ... adaptive ...
always use the most screen real estate it can ... while not having any errors or like dots or missing information ...
as short as possible ... a normal sized notification."

**Why 0.27 could not.** A notification cannot measure the width the shade gives it; 0.27 set sizes for an estimate of
that width, so a narrower shade cut the prayer with dots and a tight estimate left the prayer's time out.

**What 0.28 does** (`docs/NOTIFICATION_028_NOTES.md`): Minhad plans only proportions. Each row of its own notification
is shared out with weight sums set through RemoteViews (`LinearLayout.setWeightSum` is remotable), and each text sizes
itself at drawing to the width it really gets (TextView autosizing). On any shade the countdown is as large as its share
allows, the prayer always has its time, nothing is cut, and the collapsed view stays 48 dp. The date line has a share
too, a step under the prayer; the prayer and the countdown stand on one baseline. The Live Update (Android's template:
its sizes cannot be set) now fits its second line as well as its first, with a 6 % margin.

**Tested**: `StatusNotificationFitTest` lays out 5,280 notifications (One UI's and Android's shades; 360 to 448 dp; text
1.0x and 1.3x; English and Arabic; both digit sets; three moments; two places; collapsed and expanded; both shade
directions; the shade as estimated, a fifth and a third narrower, a fifth wider): every one whole. The phone's 202 unit
tests pass. An independent "would Apple ship this?" review of the renders; its findings fixed or answered (the notes,
"The review"). **Not tested on a phone**: One UI's real card width and font are seen only there.

**The watch** is unchanged (0.27.0, versionCode 38): no need to reinstall it.


**Released** 29 November 2026 (`3063514`, Android build and tests run 46204639310; the `dev-latest` phone APK reads 0.28.0 / 53 with aapt2, the watch APK 0.27.0 / 38).

## 46. The Moon, the opening from the star, the Islamic days, the owner's list (0.30.0, 29 November 2026, phone only)

**The owner** (29 November 2026), in two messages: the Moon at Medium and Low "looks out of place and weird" (High looks
good), and the Moon page should be "interactive"; then a list: the countdown "shifts to the left" while the sky is
dragged; remove the Automatic scenery, the dunes the default; his new Egypt Adhan for the normal one; a tap makes "the
water go crazy"; the opening should "expand from the star ... make the whole screen appear"; the old silent icon back;
the Sun "just disappears" as it sets or rises; the du'a sign should "always remain there"; no times of du'a under the
calendar; an icon per Islamic day with its authentic hadith, without pushing the calendar; a way to know when Ramadan,
Eid and Arafah are; "remove all the unnecessary text". 0.29.0 (the Moon) was never released: it ships in 0.30.0.

**How it was done.** The lead: the sky's Moon (`docs/MOON_029_NOTES.md`), the opening, integration. Helpers in worktrees:
the Moon page (`docs/MOON_PAGE_029_NOTES.md`), the home's bugs (`docs/SKYBUGS_030_NOTES.md`), the calendar and du'a sign
with the Islamic days' evidence (`docs/ISLAMIC_DAYS_030.md`: every text checked against two copies of sunnah.com's
collection; the owner should open the links), settings and sounds (scenery, Egypt, silent bell), and a text pass over
every screen (`docs/TEXT_030_NOTES.md`). Two independent "would Apple ship this?" reviews (the Moon; then the whole
release), their findings acted on.

**The opening** (`ui/opening/Opening.kt`): after the star is born, the dusk opens through a window in the shape of the
logo's star at the star's own place and size, growing (slowly, then faster), turning an eighth of a turn, with a gold
rim; the veil is gone by 1.44 s as before (`OpeningTest`).

**The Egypt Adhan** is the owner's new file (a normal Adhan, by speech recognition), but it is a 16 kbps MP3 whose
sound stops at about 5.5 kHz (the old one reached 19 kHz): it sounds duller than the other voices. The owner has been
asked for the original file.

**Open for the owner**: on the tall sceneries (forest, red rock, Arctic) the Sun still goes behind the land before it
sets (with a ring on the path), as in life; on the dunes (the default) it is seen to the horizon. His choice whether
the Sun should never hide behind land.

## 47. The Sun into the horizon, the grey silent bell, "Alerts ring on" in place, the English notification (0.31.0, 29 November 2026, phone only)

**The owner** (29 November 2026), three fixes: the Sun "pops in and out at the horizon" (on the ocean it "just vanishes
into thin air instead of sinking"; it should slip under the horizon line partly hidden, and rise the same way, on every
scenery and level, the times exact); the silent bell should be "a greyed-out bell with a cross (slash) through it", as
before 0.27; Settings → Galaxy Watch's "Alerts ring on: Both" took him to the Adhan tab instead of letting him choose
there. Then, mid-way: the English notification put "3:09 PM" under "Asr" where the Arabic one keeps the time beside the
name ("keep the same layout as the Arabic one ... adaptive").

**Where.** Made on the owner's PC again (CLAUDE.md, "Working on the owner's PC again"; `tools/pc/gradle.sh`), in a
worktree of `main` (`fix/031`); the notification by a helper in another (`fix/031-notification`), merged.

**What changed** (details: `docs/FIXES_031_NOTES.md`, `docs/NOTIFICATION_031_NOTES.md`):
- The Sun: `SunSink`. At Maghrib the path's end is on the horizon; the disc used to be centred there, half over it, and
  then put out in a minute. Now over its last radius the disc goes down a little faster than the path, its upper edge
  on the horizon exactly at Maghrib (Shuruq the other way), the land or sea hiding what is under the line. Every level
  (real sky, GPU sky, Canvas, Low) and the bench. Its glow goes under with it (the review: at medium and low a halo
  stood on the horizon after sunset like a flat-bottomed second Sun), and the ring for a Sun hidden behind land is not
  drawn while it sinks into the horizon itself. The path, marks and times are unchanged. `SunSinksTest`.
- The bell: Silent is 0.26's solid struck bell in grey (55 %); Off the hollow struck bell, fainter (30 %, 42 % by day).
- The watch page: with a watch that has Minhad and the alerts on, "Alerts ring on" is the segmented Phone | Watch |
  Both, saved at once to `AlertSettings.device` (the Adhan tab's setting); with no watch, or the alerts off ("Prayer
  alerts   Off ›"), it opens the Adhan tab as before.
- The notification in his photos is the Live Update (Android's template: its first line has a fixed size, it cannot
  shrink). The English line was 0.3 dp too wide on his phone, so the time went to a line of its own. English now tries
  tighter spacings, then the time without the AM/PM its prayer implies ("Maghrib 5:40"; spoken in full through a
  `TtsSpan`, the ticker "Maghrib 5:40 PM"), before the time leaves the line. Of 384 layouts tested (shades 360–448 dp,
  text 1.0–1.3x, both digit sets, both shade directions), English now loses its time where Arabic keeps it in 8 (6 before the review widened
  the gap before the countdown, so that "5:40 −1:41:23" never reads as a subtraction), all
  Maghrib at 1.15–1.3x text (it was 36); in the owner's Asr case, never. Minhad's own notification (no status-bar chip)
  sizes its text to the width; the Live Update cannot.

**The reviews** ("would Apple ship this?", two independent reviewers: the sky, bell and watch row; then the
notification). Acted on: the glow and the ring at the horizon, the watch row with no watch, "Prayer alerts  Off", Off's
bell by day. Not acted on, written down: on the red rock a soft white glare lies over the rock face beside the Sun as
it goes behind Cathedral Rock (the bright sky's bloom, older than 0.31); over the forest's lake a little of the Sun's
reflection shows while the trees hide the Sun (older too).

**Tested.** Unit and render tests on the PC: core 197 (4 skipped by design), alerts 24, wear 44, app (see the release
line below), all passing; both release builds. The design bench (high graphics; with and without clouds; before and
after: `tools/sky3d/out/sink_*`, `clouds_compare.jpg`, git-ignored). GitHub's emulators (`real-sky.yml`, Android 14,
software GPU, sea and dunes, every few minutes up to sunset, the first 0.31 commit): at medium the disc sinks whole into
the horizon (half under about ten minutes before, a sliver about five before, gone at sunset); at high it is gone by
sunset with no half disc left. The emulator's clock runs on while it waits for the slow renderer, so its pictures'
names are not their moments: the countdown on each picture is. Two things seen there and not yet explained: at high,
twelve and five minutes before sunset over the sea and the dunes, the low Sun showed as a cluster of bright vertical
streaks instead of a round disc (a gold cloud bank lay on the horizon; the bench, on a real GPU with clouds, draws a
clean disc before and after the change); and the ring for a hidden Sun was drawn at the horizon (fixed after that run
by the review's change, not seen again on an emulator). **Not tested on a phone**: anything here.

**The PC at full power** (the owner, 29 November 2026: "use every single processor ... My PC is fully yours"): tests run
ten classes at once (`-PtestForks`, `tools/pc/gradle.sh`): every suite and both release builds in 12 minutes (about 50
before). The owner enabled SVM in the BIOS (ASUS ROG STRIX B450-F, Ryzen 7 5700X); the Android Emulator hypervisor
driver (AEHD 2.2, from the SDK) was installed with his approval; an Android 14 emulator (`minhad34`, 8 cores, 6 GB) draws
with his Radeon RX 6900 XT (boots in 30 s; the real sky's frame in about 20 ms). `tools/devicetest/real_sky.sh` runs on it
directly. It showed the last sliver put out two minutes early in Dubai (Maghrib's minutes of precaution): fixed, the disc
now goes under at the true sunset (`docs/FIXES_031_NOTES.md`).

**Open for the owner**: on the tall sceneries (forest, red rock, Arctic) the Sun goes behind the trees and peaks one to
two and a half hours before sunset, gradually, as in life; unchanged. Look at a cloudy sunset at High on the phone (the
emulator's streaks).

## 48. 0.32 in progress: paused on the owner's PC, to be finished in a cloud session (29 November 2026, ~21:00 Dubai)

**State.** 0.31.0 is released (phone versionCode 55; watch 0.27.0 / 38) and on `main` (`22889bc`); GitHub's
`android.yml` for it passed. 0.32 was being made on the owner's PC by five helpers in worktrees, each on its own branch
from `22889bc`, when the owner turned the PC off. Every branch is pushed; the unfinished ones end in a commit titled
"WIP (paused ...)": their work is incomplete and their tests were NOT all run. Nothing of 0.32 is on `main` or released.

**The owner's list for 0.32** (29 November 2026, on his phone with 0.31): the Sun jitters a little as it rises and sets;
in Arabic the timer shifts left while the day is dragged; the أوقات الاستجابة (du'a times) sign sits too close to the
side; the scenery is stretched vertically at the very bottom of the home screen; "Alerts ring on" on the Galaxy Watch
page must open "Devices and silent mode" directly; no button may open an outside link ("How to put Minhad on your
watch" went to github.com); the widget editor's Show options must all work (Hijri and Gregorian dates did not show);
the Watch section and Minhad Studio more intuitive, with exactly FIVE excellent presets, all customisable, one a sports
watch showing heart rate and steps FROM SAMSUNG HEALTH (its complications; Minhad measures nothing); a thorough bug
hunt through the phone app and the watch app.

| Branch | State | Notes |
|---|---|---|
| `fix/032-phonebugs` | **Done**, tests passed (alerts 27, app 233, core 199/4 skipped) | 23 fixes, 11 left with reasons: `docs/BUGS_032_PHONE.md`. Two decisions for the owner there (USE_EXACT_ALARM; the "·" separator in Arabic) |
| `fix/032-studio` | Done up to `c7530eb` (tests passed: core 201, app 229, wear 45, `:wear:assembleRelease`); then **WIP** `d86c0f2`: the "would Apple ship this?" review's fixes, unfinished | `docs/STUDIO_032_NOTES.md`. Five presets (Horizon, Minimal, Classic, Sport, Timetable); Sport uses Samsung Health's complications (providers found at run time, unverified without his watch); "Alerts ring on" → `adhan/devices`; the install guide in the app. The review's list (must: Classic always-on has no hour marks; the editor's status line drawn over the chips; the selected card's ring hides the face's ring; the pinned preview too tall. should: Sport's heart rate/steps too small, seconds under "PM"; Minimal too like Horizon; Timetable rows too small; Undo/Redo/Reset unlabeled; section headers inconsistent; two different times on the watch page; Devices page "Both" grey not gold; the watch's pill cut by the round screen and "Minhad measures nothing" → "Minhad only shows what Samsung Health records"; nits) is in the lead's message, and repeated here so it can be finished |
| `fix/032-home` | **WIP** `8dcf145` | `docs/HOME_032_NOTES.md`; new tests `SunSmoothTest`, `SunSecondsTest`, `LandFrameTest`, `HomeDuaAlignDesignTest`, `NoLocationDesignTest`. Also asked: at Medium on the painted ocean the Sun is fully hidden ~6 minutes before the true sunset (the painting's horizon above the sink's base); the "Set location" button under the tab bar after refusing location (found by the phone bug hunt) |
| `fix/032-widgets` | **WIP** `611de46` | `docs/WIDGETS_032_NOTES.md`; `WidgetOffer.kt` (options offered only where they can show), `WidgetEveryOptionTest`, `tools/widgethost/options.sh` |
| `fix/032-wearbugs` | **WIP** `eb8c6de` | `docs/BUGS_032_WATCH.md`; touches `tools/watchface/` (the pushed faces' WFF) and `wear/ui` |
| `release/032` | `fix/032-studio` (`c7530eb`) and `fix/032-phonebugs` merged, cleanly; tests not yet run on it | Merge the others here when finished; version 0.32.0 (phone 56; watch 0.32.0 / 39: the watch changed) |

**To finish in a cloud session:** set up (`bash tools/cloud/setup.sh`), check out each WIP branch, read its notes file,
finish it, run its tests (`flock /tmp/noor-gradle.lock ./gradlew --no-parallel -Dorg.gradle.jvmargs=-Xmx3g ...`), merge
into `release/032` (`fix/032-studio` and `fix/032-wearbugs` both touch `wear/`; merge carefully), run every suite and
both release builds, an independent "would Apple ship this?" review of the changed screens, then `main`, `android.yml`,
the APK's version through the API, and the report. Honest limits to state: Samsung Health's data on the Sport face, the
watch's menus in the guide, and everything else run only on emulators and software renders, not on his phone or watch.
The PC's emulators and `tools/pc/gradle.sh` are not available in the cloud.

## 49. 0.32.0 finished in a cloud session (phone 0.32.0 / 56, watch 0.32.0 / 39; 29–30 November 2026)

The five branches of section 48 were finished by four helpers in worktrees of one cloud session (4 cores; Gradle through
`flock /tmp/noor-gradle.lock`), each finishing its WIP commit, running its tests and pushing; the lead merged them into
`release/032`: `fix/032-wearbugs` (8a89966: the 12 fixes were complete; the wear suite and `:wear:assembleRelease`
with the faces' validation passed; the 15 generated faces regenerate identically), `fix/032-widgets` (4bc42de: complete;
`WidgetSettingsDesignTest` now draws the whole editor; every widget test passed, `WidgetEveryOptionTest` 7 618 widgets,
0 problems), `fix/032-studio` (4e5df7d: every review item; the chosen segment of the shared segmented control is now
filled with gold, dark text, everywhere in the app; Reset in Arabic is "الأصل"), `fix/032-home` (3f585a6: the Arabic
timer's check had been switched off in the WIP and failed: finished, see HOME_032_NOTES.md; its limit is 3.5% of the
width, not the WIP's 3%, which never passed: a one-digit hour leaves its slot empty so the colon stays still).
Each branch's notes file says what was done and tested.

**Every suite on the merge:** core 203, alerts 27, wear 56, app 243 (130 classes): no failures, none skipped. Both
release builds.

**Second "would Apple ship this?" review** (an independent reviewer on the renders of every changed screen), acted on:
always-on faces fill small words instead of outlining them (`FaceRenderer.drawWords`, under a fifth of the radius:
Arabic outlines were a smudge); the dragged readout says "Sun on the horizon" within half a degree, never "0° below";
the watch's "Original" face sketch no longer reads as a minus sign; the watch face page's "Minhad Studio · In use" line
is inset so the round edge does not cut it; "100%" without a space. Not taken: a neutral (not gold) chosen segment (the
first review asked for gold; gold with dark text passes the contrast test); "Jum I" spelled out (a known short form,
used only where the full name has no room).

**Not tested anywhere:** the owner's phone and watch: Samsung Health's complications on the Sport face, the five
presets on the Galaxy Watch 5 Pro, the Sun's per-second motion on his Samsung, One UI's launcher with the widgets.

**For the owner to decide** (docs/BUGS_032_PHONE.md): USE_EXACT_ALARM; the "·" separator in Arabic. Before the Play
Store: the sunnah.com links, the Adhan licence, the privacy policy's date.

## 50. 0.33 in progress: the state of everything, written so that any later session can carry on (30 November 2026)

**Read this first if you are a new session picking the work up** (the owner may switch models; nothing here depends on
the session that wrote it). 0.32.0 is released and on `main` (`9a1e6781`). 0.33 is being made on `release/033` by helper
agents in worktrees (`.claude/worktrees/<name>`, one branch each), merged by the lead as each finishes. Every branch is
pushed; a worktree is only a checkout of its branch. The briefs the helpers were given are in `docs/briefs/`
(`033_COMMON_BRIEF.md`: the rules of the release; `033_DESIGN_BRIEF.md`: the bar for the redesigned screens); each
helper's own notes are `docs/<AREA>_033_NOTES.md` on its branch. A cloud session: `bash tools/cloud/setup.sh`, then
Gradle only through `flock /tmp/noor-gradle.lock ./gradlew --no-parallel -Dorg.gradle.jvmargs=-Xmx3g ...`; never
`./gradlew --stop` while helpers build.

### What the owner asked for (30 November 2026, in his words where it matters)

1. **0.33: optimisation and bugs, nothing visible changed**: "fully optimize the app ... without reducing any of the
   quality and I don't want to see any changes ... run on a potato ... almost no battery ... the size, 70 megabytes, it's
   a bit much ... the most thorough bug hunt yet ... run like butter even on the highest settings ... this app must be
   able to work fully offline". Later: "sometimes when I move my finger across the home screen to look at the day and
   night cycle, it's a bit choppy sometimes" and "amazing performance in general ... on my toaster ... absolutely no
   noticeable changes".
2. Bugs he named: the Sun's "path seems to be a bit curved just as it rises and sets" (after 0.32's sink); "when I
   repeatedly keep tapping the screen, the clouds seem to move quickly" (fixed, merged); the widget option "display ظهر
   as جمعة on Fridays ... goes without saying ... Don't add these weird options" (removed, merged).
3. **Screens to redesign to Apple's level** (visible changes he asked for): the first-run welcome ("professional like
   Apple, and brief ... maybe animations or interactive stuff"), the screen shown when an alarm or the Adhan rings, and
   "the widget editor and the watch editor ... not really intuitive ... make it very intuitive and easy to use".
4. **All Android phones and all Wear OS watches** (done, merged); **iPhone and Apple Watch** as a separate project
   after 0.34 (he has no Apple device, no Mac, no developer account: build on GitHub's macOS runners, test on
   simulators; before the App Store he gets the US$99 account and one tester with an iPhone through TestFlight; he
   accepted this plan. Limits told to him: notification sounds are 30 s at most on iOS, no custom watch faces).
5. **More languages (0.34)**: plan in `docs/LANGUAGES_PLAN.md` on `plan/034-languages`. Decided with him: nine languages
   (Indonesian, Malay, Turkish, French, German, Spanish, Russian, Urdu, Bengali; Persian next, after a Solar Hijri
   calendar), each marked "Beta" in the app until a native speaker confirms it, with an offline "Suggest a correction"
   e-mail; the Play listing stays English and Arabic until then; he reviews Arabic and English himself ("I'm fluent in
   both"); hadith are never translated by us (Arabic + the published English).
6. **"Support Minhad" (0.34)**: a tip jar through Google Play Billing (one-time consumable products `support_tier_1..6`),
   never worded as charity; a Settings row and one gentle card shown once after real use; `docs/SUPPORT_SETUP.md` tells
   him what only he can do in Play Console. Branch `feature/034-support`. He was told: Google keeps 15%, "any amount" is
   not possible with store billing, and to check the UAE's rules for receiving such payments as an individual.
7. He said: "you really have all the time in the world ... I want the best work in the world ... Take as much time as
   you need", "You are the boss, you organize", and asked that nothing be lost if the model changes (this section).

### Merged into `release/033` so far (each with its notes file)

`fix/033-wear` (WEAR), `fix/033-background` (BACKGROUND: also the Jumu'ah option removed), `fix/033-screens` round 1
(SCREENS), `fix/033-core` (CORE), `fix/033-compat` (COMPAT; conflicts resolved in `LocationViewModel.lastPosition` and
`CompassSensor`: the audit's rule "a rotation vector without a magnetometer is not a compass" kept, `availabilityOf` on
top of it), `fix/033-render` round 1 (RENDER: taps never move the clouds), `fix/033-size` (SIZE: 70.00 → 68.36 MB phone,
11.43 → 11.22 MB watch; the default watch face kept once: the watch helper's `assetOf`). The merge compiles
(`:app:compileDebugUnitTestKotlin :wear:compileDebugUnitTestKotlin`); the full suites have NOT been run on it yet.

### Branches still being worked on (not merged)

| Branch | What | State when this was written |
|---|---|---|
| `fix/033-sunhome` | The Sun's curve at rise and set; home-screen bug hunt | Round 1 (a straight line at the real Sun's angle) NOT accepted by the lead: still a hook within ~3 dp of a drag. Round 2 asked: leave the path gently over 5–8 disc radii of sideways travel (lowered by r·u²), upper edge on the horizon exactly at the true sunset, a test bounding the track's turning per dp; film-strip renders for the lead to judge. `ScrubOffsetTest`'s fix is good |
| `fix/033-render` | Round 2: the drag (hitches: pictures decoded/uploaded and programs linked in mid-drag, GC, pacing against vsync, input latency), the GPU cost of a High picture pass by pass, a replay harness and frame-time logging in the bench build and `smooth.sh` | In progress |
| `fix/033-uiperf` | Cold start (62 main-thread disk operations at start in the 0.32 baseline), baseline profile, scrolling, tabs, recomposition tests, memory | In progress |
| `fix/033-widgets` | "Row order" option removed; the contrast rule that two random mixes failed; widget drawing bugs and cost; a second, adversarial pass over the alarms and the Adhan | In progress |
| `fix/033-screens` | Round 2: Qibla recomposition, "Rises tomorrow", double taps, the watch side of a cut-short sound, deeper hunt | In progress |
| `design/033-welcome` | The welcome in three moments (a living sky that follows the finger; the place; the Adhan with a preview), background location left to Settings | In progress |
| `design/033-ring` | The ringing screen: the sky of the moment, the sound made visible, a clear hierarchy of actions, a calm end | In progress |
| `design/033-wedit` | The widget editor: the preview pinned and touchable, ready-made styles, 3–4 tabs, plain words | Started |
| `design/033-studio` | Minhad Studio: Choose (gallery, "Set on my watch") and Customise (the watch as the editor, a bottom sheet, tabs) | Started |
| `feature/034-support`, `plan/034-languages` | 0.34 (see above) | Support in progress; the plan written |

### What the lead still has to do for 0.33

1. Merge each branch as it finishes (read its notes; look at every render of the redesigns yourself; send work back
   when it is not good enough: the owner's bar is "would Apple ship this?").
2. An independent review of the redesigned screens' renders, and an independent code review of the whole
   `main..release/033` diff with the alarms and the prayer engine read most carefully.
3. Version: phone 0.33.0 (versionCode 57), watch 0.33.0 (versionCode 40: the watch changed); README, ARCHITECTURE,
   CLAUDE.md's "Current version", this file.
4. Every suite and both release builds on the merge; then on GitHub: `smooth.yml` with label `after-033` (the baseline
   `smooth-before-032.zip` is in the `smooth-preview` pre-release; its summary is in
   `docs/briefs/smooth-before-032/`), `real-sky.yml` (a shader changed: `scene.frag`'s snow drift), `device-alerts.yml`
   (the ringing screen changed), `widgets.yml` if the widgets' drawing changed.
5. `main`, `android.yml`, the APKs' versions through the API, the report with both links.

### Decisions waiting for the owner (tell him in the 0.33 report)

- **Size**: 68 MB is the floor with identical content. Offered: (B) re-make the Adhans from his originals
  (`tools/sounds/owner/`) in Opus, with before/after samples for his ears (about −6 MB, an estimate); (C) bundle one
  scenery and one or two voices and download the rest once (about 38 MB, breaks "fully offline" until downloaded). The
  lead recommended keeping everything in the app and trying B. Also: `localeFilters` en+ar would save 0.7 MB but must
  not be done now that languages are coming.
- **Engine** (CORE notes): an Asr shown during polar night; Isha after the next Fajr in far-north summers with fixed
  intervals.
- **Compatibility** (COMPAT notes): a help page for makers' battery managers; Samsung-only wording ("Galaxy Watch",
  "Galaxy Wearable"); Persian/Urdu/Hebrew phones show English laid out right to left; Wear OS 3 (minSdk 33 today).
- From 0.32: USE_EXACT_ALARM; the "·" separator in Arabic. Before the Play Store: the sunnah.com links, the Adhan
  licence, the privacy policy's date; (from the languages plan) the source of the dhikr phrases' English meanings and
  permission for the published hadith translations.
- His old 0.13 edits on the PC are in the stash "owner-0.13-sky014-unsaved-edits-2026-11-29" (`git stash apply` on
  `sky/014`).

## 51. 0.33: where it stood on 6 December 2026 (after the weekly usage limit stopped every helper on 1 December)

Merged into `release/033` since section 50: render round 2 (the drag paced by the display), the welcome, the widgets and
the alarms' second pass, the notification (one layout: the prayer's name beside its time, the owner's screenshot), the
whole app's performance (same pixels: 2,291 pictures compared), the ringing screen, Minhad Studio, the widget editor;
the version 0.33.0 (phone 57, watch 40); two code-review fixes by the lead (the watch's sound check, the widgets'
screen-on mark). The full suites on the merge (before those two fixes): core 214, alerts 48, wear 67, app 330 (194
classes): no failures. The independent design review and the lead's decisions: `docs/briefs/033_DESIGN_REVIEW.md`.

Still open, each on its branch with a WIP commit where it stopped (restarted 6 December):
- `fix/033-review-notify`: **must-fix crash**: `StatusNotification.weigh` sends `setMinimumWidth` through RemoteViews,
  remotable only from Android 12: Android 8–10 (11?) force-close; then the review's notification items.
- `fix/033-review-ring`: the review's ringing-screen items; the code review's: a second Adhan after a same-day
  settings change (`AlertStore`'s 30-minute rule: re-call only when the place changed), Stop by keyboard, a late
  `onNow` cancelling a close, "Snoozed until" shown before the service confirms.
- `fix/033-review-welcome`: the review's welcome items; Back from the location page must not end the welcome placeless.
- `fix/033-review-editors`: one system for both editors; Studio's fit at 200 % (verdict "not yet"); the widget
  editor's sliders and rows.
- `fix/033-sunhome` round 3: the sink on the visible Sun of each level (round 2 hid Medium's white core ~12 min early).
Then: merge them, every suite, both release builds, `smooth.yml` (label after-033), `real-sky.yml`,
`device-alerts.yml`, `main`, `android.yml`, the report.

## 52. 0.33.0 released (phone 0.33.0 / 57, watch 0.33.0 / 40; 6 December 2026)

Everything of sections 50 and 51 merged into `release/033`, then `main`. Each area's account is its notes file
(`docs/<AREA>_033_NOTES.md`: WEAR, BACKGROUND, SCREENS, CORE, COMPAT, RENDER, SIZE, WIDGETS, UIPERF, WELCOME, RING,
WEDIT, STUDIO, NOTIFY, SUNHOME); the helpers' briefs and tasks, the independent design review and the 0.32 smoothness
baseline are in `docs/briefs/`.

**Tests on the final code:** core 214, alerts 52, wear 67, app 345 (204 classes): no failures, none skipped. Both
release builds. An independent code review (its must-fix, a crash on Android 8–11 from `setMinimumWidth` in the
notification's RemoteViews, fixed and locked by `RemoteViewsOldAndroid*` tests on API 26–31; its should-fixes fixed:
a second Adhan after a same-day settings change, the watch refusing sounds on a remote close, Stop by keyboard, the
widgets' screen-on race, two ringing-screen timing slips, Back from the welcome's place page) and an independent design
review (acted on: `docs/briefs/033_DESIGN_REVIEW.md`). GitHub runs on `release/033`: `smooth.yml` (after-033),
`real-sky.yml`, `device-alerts.yml`:
- `device-alerts.yml`: Android 14 and 15: every alert scenario and the new `ring_screen.sh` pass (the first run's
  "Done did not close the screen" was the script's: a finished screen's task stays among the recent tasks; its log
  showed the window closed a second after the tap; `on_screen` now asks for the resumed/focused activity). Android
  17 (experimental image): `no-exact` failed (no backup notification): to look at when Android 17 is final.
- `real-sky.yml`: the sky drawn at every moment of the dunes and the rainforest, no crash of Minhad; the emulator
  starved as in every run since 0.2x ("isn't responding" over two pictures; the first picture 330 s, later ones
  4.5 s) and was lost before the other sceneries.
- `smooth.yml` (`after-033` lost its emulator; `after-033b`, one round, summary in `docs/briefs/smooth-after-033/`;
  0.32's in `docs/briefs/smooth-before-032/`). Main-thread ms per frame, p50 / p90 (0.32 → 0.33 as installed by hand →
  0.33 with its baseline profile compiled, as from Google Play or after a night): home scrolled 65–90 / 148–151 →
  36 / 77 → 6 / 12; tabs 17–60 / 102–210 → 48 / 183 → 5 / 11; Adhan tab 1.6–4 / 16–82 → 42 / 77 → 11 / 13; Settings
  1.6–2.5 / 23–41 → 41 / 81 → 4 / 14. Cold start (median): 0.32 3.3–6.8 s → 5.1 s → 2.3 s compiled. StrictMode: the
  main-thread disk reads at start (AppContainer, CustomSounds, DayCache, NoorApplication) are gone; what is left is
  the harness's forced profile install and `SkyLevels.auto`. The drag at Medium used more CPU in the interpreted round
  (22.6 s against 0.32's 14.5–15.4 s; 9.0 s compiled): it now draws at the display's pace. A High drag on that GPU:
  main thread p50 20 ms. The emulator's numbers are noisy (one round): compare them as a shape, not to the millisecond.

**The Sun at rise and set** (the owner's "curved" path): three rounds; round 3 kept: the visible Sun of each level sinks
along an even turn capped at 66° per reference radius (~10.5°/dp; 0.32's hook was 17–50°/dp), its top on the horizon
exactly at the true sunset; on a 28 dp arch about a third shows at −3 min (half would need ~40°/dp: a hook again).
`SunSink.TURN_PER_REF` is the one number to change. The pale disc's dome fades in the minute after sunset (natural
twilight): ask the owner if it reads as the Sun still up.

**Decisions waiting for the owner** (tell him; none blocks):
- Size: 68 MB is the floor with identical content; (B) re-make the Adhans in Opus from his originals with samples for
  his ears; (C) download sceneries/voices once (breaks "fully offline" until downloaded). Recommended: keep, try B.
- Widgets' `updatePeriodMillis` (30 min, can wake the phone ~48 times a day): could be 0 since Minhad updates them
  itself; check on his phone first.
- A "missed alarm" notice for a user alarm more than 10 minutes late (new behaviour).
- The engine: an Asr during polar night; Isha after the next Fajr in far-north summers with fixed intervals.
- Compatibility: a help page for makers' battery managers; Samsung-only wording ("Galaxy Watch", "Galaxy Wearable");
  Persian/Urdu/Hebrew phones; Wear OS 3.
- Minhad's own notification could follow the app's language direction (`setLayoutDirection`); the Live Update follows
  the phone's (Android's template: English lines right-aligned on an Arabic phone, not changeable).
- The snoozed screen's track says "Slide to stop" (TalkBack: "Stop alarm").
- Three strings still say «مواقيت» (`studio_tpl_timetable_desc`, the watch's `settings_times`, `widget_today_desc`).
- From earlier: USE_EXACT_ALARM; the "·" separator in Arabic; before the Play Store: the sunnah.com links, the Adhan
  licence, the privacy policy's date, the dhikr meanings' source, permission for the published hadith translations.

**Not tested anywhere but in software:** everything on his phone and watch; in particular the drag's smoothness on a
real GPU, Samsung's font in the notification, the Live Update's alignment on One UI, Samsung Health on the Sport face,
the new ringing screen over a real lock screen, the editors in the hand, battery over a day.

## 53. 0.34.0 released (phone 0.34.0 / 58, watch 0.34.0 / 41; 7 December 2026)

**What it holds** (branch `release/034`, then `main`):
- **Nine more languages, each marked Beta**: Indonesian (`in`, `id` accepted), Malay, Turkish, French, German, Spanish,
  Russian, Urdu (right to left) and Bengali, on the phone, the watch, the widgets, the notification, the alerts and the
  Studio face. The way it was done (the owner: "there has to be a more efficient way"): the groundwork in core
  (`text/`: `Lang`, `Langs`, `Digits`, `Words`, `TextFormat`; English and Arabic proved identical to 0.33 over about 17
  million cases), then three translation helpers in parallel (three languages each: a glossary, a translation, a
  second pass as a native reader, the hardest strings translated back; `docs/glossary/<tag>.md`,
  `docs/briefs/034_TRANSLATE_BRIEF.md`), then one helper wiring them in and fixing what the renders showed
  (`docs/LANG_034_NOTES.md`), then the lead's pass and an independent design review
  (`docs/briefs/034_DESIGN_REVIEW.md`, every must-fix fixed). English and Arabic keep their own code paths for text.
  Hadith stay in their published English translation, credited "English translation (Muhsin Khan)" in the nine.
  The clock follows the language until the user chooses one (`Lang.default24h`: 24-hour in de/fr/es/ru/tr/in).
  Numbers take the language's own marks with Western digits ("1.633 km" in German).
- **The locate button** beside the place on Today (the owner's request): a fresh position, its name, its times
  (`docs/RELOCATE_034_NOTES.md`).
- **Support Minhad** («ادعم منهاد»): a tip jar through Google Play Billing, a row under the place's card in Settings;
  it works only once the owner creates the products in Play Console (`docs/SUPPORT_SETUP.md`,
  `docs/SUPPORT_034_NOTES.md`). In a build not installed from Google Play the page says so.
- **What's New** (edition 34): the nine languages, the locate button, and 0.33's speed and battery (never announced).

**Tests on the final code:** prayer engine 226 (4 research tools skipped, as always: they run on request), alerts 53, watch 69 and phone 405, all passing, with every language's renders (`-Pnoor.langs=all`); both release builds (phone 0.34.0/58, 69 MB; watch 0.34.0/41, 11.5 MB, checked with `aapt2`). An independent design review of every phone, widget, notification and watch render in the nine (`docs/briefs/034_DESIGN_REVIEW.md`); its must-fix items were fixed and checked in fresh renders (the Turkish "ÖÖ/ÖS" it took for lower case are capitals: Plex's round Ö at 12 sp, the height of English "AM"). Software renders and unit tests only: nothing was run on a phone or a watch.

**After the release, on GitHub:** `android.yml` passed (tests, both APKs, the `dev-latest` links; the published files checked with `aapt2`: 0.34.0/58 and 0.34.0/41); the home sky and the Wear OS 6 face on their emulators passed. The Adhan path (`device-alerts.yml`) was stopped by GitHub on Android 14 and 17, twice ("The runner has received a shutdown signal" as the app installed): the runner (7 GB) ran out of memory with Gradle's daemons still holding the build's. The workflow now stops them first, as the other emulator workflows did (tried on `adhan/034-memory`): Android 14 and 15 then passed every case (normal, vibrate, no exact alarms, the real scheduled alarm: the Adhan played 31.5 s each time) and Android 17, experimental, every case but `no-exact`, which failed the same way on 0.33 (see section 52). Emulators, not phones.

**Not done, for later** (none blocks):
- Place names stay English in the nine (the place data has English and Arabic only).
- "Suggest a correction" (plan 5.4) is not built; the widgets' own language option still offers only the app's
  language, English or Arabic; the pushed WFF watch faces carry English and Arabic only; the watch's tasbih shows the
  dhikr meanings in English in the nine; Bengali and Urdu digits are not offered (Western and Arabic-Indic are).
- Urdu's AM/PM marker stands on the leading side in the rows (as Arabic's), after the time in the header.
- The calendar's first weekday comes from the language, not the region.

**Decisions waiting for the owner** (besides section 52's):
- In Urdu and Bengali, the app's name in their letters (منہاد / মিনহাদ) or "Minhad" (kept "Minhad" for now).
- The nine have had no native reader. A native speaker's look at each, before the Play Store, would turn Beta into a
  plain language.

**Not tested anywhere but in software:** everything on a phone or watch; in particular Android's per-app language
list with Indonesian's "in", whether a Galaxy Watch has Bengali and Cyrillic letters, Urdu's right-to-left layout on a
device, and Support Minhad with real Play products.

## 54. 0.35.0 released (phone 0.35.0 / 59, watch 0.35.0 / 42; 8 December 2026)

The owner's requests of 7 and 8 December, word for word and numbered 1 to 27: `docs/briefs/035_OWNER_REQUEST.md`. The
bug hunt's findings (A home and sky, B alarms, C widgets and watch page, D watch app and core, E settings and location):
`docs/briefs/035_BUGHUNT.md`. Made on branch `plan/035` (lead) with helpers' `fix/035-*` branches merged into it, then
`main`.

**What it holds:**
- **The Adhan and alarm screen (26, 27)**: `adhan/RingScreen.kt`, `RingControls`. A large tap Stop, no slide (it failed
  on the owner's phone); a touch begun in the first 350 ms, or 600 ms after a change of phase, does not count. The volume
  keys stop the Adhan, snooze an alarm with Snooze and stop one without (`AdhanAlertActivity.dispatchKeyEvent`). An
  alarm with Snooze: the big gold button snoozes, a glass Stop above it (the owner: "do what you see fit"); every other
  case: the big gold Stop. Hide at the top; "Snoozed until" for 2.5 s, then it closes. Each prayer in its own light
  (Fajr's true-dawn band at 18 degrees, Asr warmer, Maghrib's setting Sun, Isha night, the real Moon), a halo that follows
  the muezzin's voice (`assets/voice/*.env` from `tools/sounds/envelope.py`, `VoiceEnvelope`). Minhad's own volume
  (`alerts/AlarmVolume`): the alarm stream set to the step that holds Minhad's level while it sounds and put back after,
  also after a process that died (`recoverSoon` at start, off the main thread); never over the user's own change; not on
  fixed-volume phones. The home screen's real sky is not drawn behind it (it must appear at once over the lock screen).
- **Alarms (5)**: skip the next ring once, with Undo (off today, back tomorrow); alarms during calls, exact-alarm checks
  and a safety re-arm (bug hunt B).
- **Widgets (8)**: seven kinds (a Qibla widget added), every shape fills its widget, the countdown's sizes, the bar on
  more shapes, Minhad Sky shows the day; bug hunt C1–C10. Contact sheets: `docs/briefs/035_widgets/` (without the three that showed a place).
- **Watch (9, 10)**: the page is "Watch" (every Wear OS watch); the face on it opens the editor (pencil badge, press
  feedback); nine presets (the owner asked for "exactly five" on 29 November: cutting back is one line in
  `FaceTemplates.all`, his decision), the Moon, Stars and Geometric options, live editing, face format v=3
  (`docs/WATCH_035_NOTES.md`). Installing from the phone (`ui/watch/WatchInstallSection.kt`,
  `docs/briefs/035_WATCH_INSTALL_RESEARCH.md`, docs/INSTALL.md): the first time over Wi-Fi with the watch's Wireless
  debugging (adb pairing with SPAKE2, no computer), afterwards one tap over Bluetooth (the watch installs its own update,
  `WatchUpdate`). The release phone app carries the watch APK (`-Pminhad.carryWatchApp=false` leaves it out).
- **Du'a (14, 15, 16, 20, 21)**: the page redesigned around a dial of the day and night; Tonight in one card
  (`ui/dua/NightSky.kt`); the prayer of Dawud's card (`DawudCard.kt`: a bed, a figure in sujood redrawn three times
  at the owner's word, the last with the palm down and the elbow raised, Muslim 494; then a bed), counted from Maghrib
  by default or from Isha (`DuaTimes.dawud(DawudCount)`; research `docs/research/035_DAWUD_NIGHT_A.md`, `_B.md`,
  `docs/DUA_TIMES.md` 3.4).
- **Places (2, 3)**: names in the app's language or English, `world.bin` removed (-8 MB), the gazetteer's budget
  shared fairly among regions (44,167 places; the Emirates' regions no longer nearly empty); research
  `docs/research/035_PLACES.md`.
- **The rest**: the home screen's edge lines (1; `docs/briefs/035_edges/`), Support Minhad's own row (4), Settings'
  refresh feedback and the last section titled Minhad (12), Send feedback (13, `docs/FEEDBACK.md`, PRIVACY item 9), clearer
  names (11), the Now Bar's countdown once (17, `docs/briefs/035_nowbar/`), the bell's answer inside its row and felt
  touches with a Vibration switch (18, 19), icons in place of words (25, `NamedIcon`, `docs/briefs/035_icons/`,
  `docs/briefs/035_ICONS_SURVEY.md`), performance (7: a lighter ambient clock, rain gated, a baseline profile), the
  distance pictures as lossless WebP (`docs/SIZE_035_NOTES.md`), a What's New page (edition 35).

**Tested.** In the cloud session: the full suites on the merged branch, which found `ColdStartMainThreadTest` (the alarm
volume's recovery opened its file on the main thread at start; fixed by `AlarmVolume.recoverSoon`, with a test), and an
independent "would Apple ship this?" review of the renders, whose findings were fixed (014709b9). Then on the owner's PC
(8 December 2026, the release run; the owner: "use my computer to the fullest"), on the final code:
- Unit tests: prayer engine 255 (the 4 research tools skipped, as always), alerts 68, watch 78, phone 467: no failures,
  nothing else skipped. The review's fixes looked at in fresh renders: the sky widget's row of times in the arc's order
  in Arabic, the Ramadan du'a dial's two threads apart, air under the status bar on the ringing screen at 200 % text, the
  3 a.m. alarm's "2 h 12 min before Fajr".
- `RecompositionLocksTest` failed now and then (2 runs in 8 on 0.35, 1 in 8 on 0.34: older than 0.35): opening Settings
  again composed the tab bar's tabs 5 times (4 allowed). The Today and Qibla tabs' painters came from `painterResource`,
  which keeps a vector only weakly: after a garbage collection the next change of tab got a new painter for each, so both
  tabs were composed again for nothing. They are now built once and remembered (`ImageVector.vectorResource` +
  `rememberVectorPainter`, as the Adhan and Settings tabs were), and the test forces a collection before each tab is
  opened again, so it fails every time without the fix (checked: 2 of 2) and passes with it (3 compositions each tab).
- The watch-install pairing tests (`watchinstall/adb`) had always been skipped on Windows ("no Android SDK here": they
  looked for `adb`, not `adb.exe`). Run here for the first time against Google's real adb (37.0.1): all 13 pass, Minhad's
  SPAKE2 pairing pairs with it and a wrong code fails on both sides. On Windows adb takes the user's own key folder
  whatever the environment says (`AdbTool.androidDir`): read, not changed.
- Both release builds (phone 0.35.0/59, 72.6 MB with the watch APK inside; watch 0.35.0/42, 11.6 MB), checked with
  `aapt2`. The phone release installed over 0.31 on the `minhad34` emulator (Android 14, the PC's GPU): What's New
  (edition 35), the home screen with its real sky and countdown, the du'a page (night 5:33 PM to 5:30 AM: midnight
  11:31 PM, the last third 1:31 AM, as they should be), the Qibla page and tab bar.
- On that emulator, the debug build: `alert_e2e.sh all`, every case passed (normal and vibrate: the Adhan played 31.5 s;
  no exact alarms: the backup notification; the real scheduled Maghrib alarm: 31.5 s); `ring_screen.sh`, 11 of 11 after
  three corrections to the script itself (its first run on a real system: the screen dump never reached Git Bash on
  Windows, the volume was read during the sound, when Minhad holds its own level, and the button was measured by its
  word, 91 px, not the 200 px button); `widgets.sh`, every widget in three language passes, two themes and two
  backgrounds, 109 pages, no errors.
- GitHub's run of the merged `main` failed twice on render tests that pass on the PC: `WidgetEditorDesignTest`
  ("performMeasureAndLayout called during measure layout") and, on the re-run, `WelcomeDesignTest` ("main looper can only
  be controlled from main thread", in "the place found and the Adhan", as on 6 December). The cause is the Compose test
  rule's default dispatcher, which is "unconfined": after a `withContext(Dispatchers.Default)` a screen's own coroutine
  carried on on the background thread (the editor: 400 of 420 times, measured), where on a phone it comes back to the main
  thread; on GitHub's 2-core machine that background work now and then met the main thread's layout. Both tests now give
  the rule a `StandardTestDispatcher`, so that work comes back to the main thread as on a phone (420 of 420, measured);
  both pass. It then waits in that dispatcher's queue until the main thread runs it: the welcome's own waits did not
  (they only ran Android's messages), and the first push of this failed on GitHub ("exact alarms: the home screen
  opened", 10 s waited while the welcome's last step stood in the queue); they now run both (`pump`), as a phone's main
  loop does. Not the app's code: nothing changed in it. The other 79 test classes with a Compose rule still use the
  default; the earlier one-off failures of `ScreenshotTest`, `PagesDesignTest` and `LocationFlowTest` may be the same.
Not tested: anything on a real phone or watch; the Wi-Fi install end to end with a watch and the Bluetooth update (they
need a real watch: the pairing is proved against adb, not against Wear OS); the volume keys on a phone with a maker's own
volume panel; battery over a day.

**Not done, for later:**
- The five alert sounds (23): the owner listens to the candidates (`fix/035-sounds`, page `candidates_035/v4`) and
  picks; then five, each full and short, in a small update.
- Real weather (24) is for 0.36.
- What 0.34 left (section 53): place names in the nine languages, the widgets' own language choice, the pushed faces'
  languages.

**Waiting for the owner:** nine presets or five; the decisions of sections 52 and 53.

The owner's weather idea for later (not 0.35; not to be started until he says so): the Real weather switch shows
only a small temperature on the home screen, and a tap on it opens Minhad's own weather app, built around the
prayers, with a full Moon section. His words, his do's and don'ts, and the proposals: `docs/briefs/036_WEATHER_APP.md`.

## 55. 0.36.0 released (phone 0.36.0 / 60, watch 0.36.0 / 43; 9 December 2026)

What the owner asked for: real weather (request 24 of 0.35, `docs/briefs/035_OWNER_REQUEST.md`) and Minhad's own weather
app behind a small temperature on the home screen (their words of 7 December and the reading of them:
`docs/briefs/036_WEATHER_APP.md`; sources, terms and privacy: `docs/research/036_WEATHER.md`,
`docs/research/036_WEATHER_SOURCES.md`). On 9 December, while it was being built, they added: every weather card opens a
page, and the detail pages are made world-class, the Moon's above all, with a new Clouds page; on the map, after play and
pause, a way back to now; the home Sun never leaves its drawn path near sunrise or sunset; the home Sun path as one full
wave a day (lowest at midnight at both edges of the screen, highest at noon in the middle) that shows progress, the part
already travelled looking different from the part ahead, designed creatively, and adjusted if the realistic path does not
look good; Weather in the bottom bar (Today, Weather, Qibla, Adhan, Settings); and the weather page's proportions: "I like
the Samsung Weather app proportion of scenery to the data". While they were away: bug hunts across the whole app with the
findings fixed, and comparisons with the top apps with cited proof (`reports\Top weather apps evidence.md` in the owner's
project folder, sent to them). The lead's work log: `reports\0.36 work log.md` in the same folder.

**What it holds:**
- **Real weather** (the Real weather switch in Settings, off by default; °C or °F): Open-Meteo's forecast, air and
  dust (Copernicus CAMS) and sea (marine), asked from the phone for the place of the prayer times rounded to 0.05°
  (`weather/WeatherRepository`), about every 30 minutes while the home screen is open and about hourly in the background
  while the switch is on (`WeatherRefreshWorker`, WorkManager, with a network and not on a low battery). The forecast is a
  blend (`Forecast.BLEND_MODELS`): Open-Meteo's own choice for the place, with the mean of ECMWF's 9 km model, ECMWF's AI
  model (AIFS) and DWD's ICON for temperature and dew point and Canada's GEM added for the wind, because a year of
  forecasts against Dubai's and Abu Dhabi's airport observations showed the blend more accurate (as recorded there: the
  day-ahead temperature error from 1.67 to 1.48 °C in Dubai and from 1.55 to 0.95 °C in Abu Dhabi); rain, the weather
  code, UV, visibility and gusts stay Open-Meteo's own. The backtest: `docs/research/036_ACCURACY_GULF.md`. How sure the
  forecast is comes from Open-Meteo's Ensemble API (ECMWF, 51 runs): a faint band behind the hours, a halo on each day's
  range, short honest lines. The home sky follows the day's real weather (`sky/Observed.kt`, `SkyLook.withReal`), and only
  a small temperature is added to the home screen; a tap on it opens the weather page.
- **The weather page and the Weather tab**: lit glass cards over the same living sky; hourly and daily forecasts with the
  prayers; tiles that each open a detail page. A Weather tab in the bar (`Routes.WEATHER`, `WeatherNav`) opens it; with
  Real weather off it explains and offers the switch; the bar stays while the weather is open and steps aside only for the
  map. The page in Samsung Weather's proportions, measured on the owner's own Samsung screenshot: its first card starts at
  38.5% of the screen (ours started at 48.5%), so the cards were lifted, with a 48 dp fade and no hard sheet edge, and the
  large temperature went from 92 to 76 sp (seen on the emulator at 38.6%).
- **The detail pages** (`ui/weather/WeatherDetails.kt`, `DetailChart.kt`; `docs/DETAILS_036_NOTES.md`): one design for
  every page (a strip of days, a large figure, one chart with night shaded, the prayers marked, past hours dimmed, now
  as a line, a finger to read it; a summary in sentences, the day before, the coming days, an About note). New: the Moon
  page (`MoonDetail.kt`: the Moon as seen from the place, its phase, rise and set, height through the day, the coming
  phases, a month of phases, distance between perigee and apogee from core `astro/MoonOrbit`, Find the Moon; no crescent
  sighting, as the owner asked), the Clouds page (`CloudsDetail.kt`: cover hour by hour, the high, middle and low layers
  as a cross-section, the day in a sentence from this hour on, the sky at each prayer) and the Sea page (water
  temperature, waves on the sea's scale, water against the air). The Moon card now opens the Moon page; its distance is
  now geocentric.
- **The weather map** (`ui/weather/map/`, MapLibre on OpenFreeMap tiles, `docs/research/036_MAP_STACK.md`): rain,
  temperature, wind, clouds, dust and air from an Open-Meteo grid (`WeatherGrid`: a missing point is weighted out, so it
  no longer leaves a clear disc), 48 hours to play with the prayers on the time bar, and a "Now" button and mark to come
  back to now. The rain seen live (`RadarSources`, `docs/RADAR_036_NOTES.md`): NOAA's radar in the United States, ECCC's
  in Canada, EUMETSAT's satellite estimate in the Gulf, the Middle East, Africa, Europe and South Asia.
- **Official warnings and forecasts** (`weather/OfficialWarnings.kt`, `OfficialForecast.kt`, `ui/weather/OfficialCards.kt`,
  `docs/WARNINGS_036_NOTES.md`): CAP feeds of Saudi Arabia's NCM, Kuwait, Qatar, Bahrain, Oman and Jordan, the US National
  Weather Service and Environment Canada, matched to the place on the phone where the feed allows; "none in force" only
  after a fresh, complete answer; new warnings also as notifications, taken down when no longer in force. The WMO's
  official forecast (World Weather Information Service) for a Gulf city within 50 km. The agency's page is copied, not
  opened (the owner's rule of 29 November: no button opens an outside link; `NoOutsideLinksTest` caught it).
- **Fog and visibility** (`weather/Mosmix.kt`, `Metar.kt`, `FogOutlook.kt`, `FogRepository.kt`, `ui/weather/FogViews.kt`,
  `docs/FOG_036_NOTES.md`): DWD's MOSMIX forecast from the nearest station within 50 km (fog chance, chance under 1 km)
  and the nearest airports' live METAR reports (55 kinds of weather in plain words); Open-Meteo stands in without a
  station, with no percentage; fog shown once on the page.
- **Minhad's own weather alerts** (`weather/WeatherAlerts.kt`, `WeatherAlertNotifier.kt`, `docs/WXALERTS_036_NOTES.md`):
  thunderstorms, rain, dust and sand, fog at dawn, extreme heat and strong wind, worked out on the phone from the same
  forecast, on their own calm channel, each labelled "Minhad forecast, not an official warning", once per event, held at
  night unless close; a tap opens the matching detail page. A switch under Real weather, off until turned on.
- **Saved places** (`weather/SavedPlaces.kt`, `PlaceForecasts.kt`, `ui/weather/PlacesWeather.kt`,
  `docs/PLACES_036_NOTES.md`): up to ten pages to swipe between: page 0 is always the place of the prayer times, then up
  to nine places from the offline gazetteer, each with its own forecast, time zone and prayer times worked out as Minhad
  would there (a line says the user's own times and alerts do not change); fetched only when the page is viewed and stale.
- **The Weather widget and the watch's weather** (`widget/WeatherWidgets.kt`, core `WatchWeather`, `wear/.../weather/`,
  `WeatherComplicationService`, `WeatherTileService`; `docs/GLANCE_036_NOTES.md`): a widget kind in four sizes from the
  forecast the phone holds (it never fetches; hidden until Real weather is first turned on; honest when off, waiting or
  out of date); a snapshot sent to the watch on its own Data Layer item (`/noor/weather`) for a weather complication
  (short, long, ranged) and a Weather tile, honest when stale (over 3 hours), missing or off. Each new forecast reaches
  both through `WeatherUpdates.onNewForecast`.
- **The home Sun path as one wave** (`ui/today/SimpleArch.kt`: `wave`, `waveX`, `waveY`, `edgeStart`/`edgeEnd`;
  `LivingSky.kt`): the Sun's real apparent height through the whole day on one scale, the true midnight at both edges,
  noon at the top, the horizon crossed at the true sunrise and sunset. The way already travelled is lit (gold by day,
  silver by night) and the way ahead dotted; prayers passed are filled, those to come are rings. The disc keeps to its
  path and sets at the true moment (a 4-minute speed-up along it; on a shallow path, as in London, a straight drop over
  the last 4 minutes). Polar days and nights keep the earlier drawing. `WeatherReading.sunDay` counts from today's solar
  noon (the Sun page's day in its own time zone).
- **Prayer alerts** (`0a9ff18a`, `docs/AUTHORITIES.md`): without the exact-alarm permission, one inexact wake-up
  (`AlertPlanner.wakeAt`, `ACTION_REARM`) re-arms everything before the next alert, so Android's inexact window stays under
  the 10-minute lateness limit; it only re-arms, so nothing is called twice. A user's alarm more than 10 minutes and up to
  3 hours late is said as missed ("Missed alarm", and a line in Alert history) instead of vanishing. Reminders due keep
  their time on a re-arm; the ringing screen reads only the device-protected copy before the first unlock; the watch's
  sound transfer closed in the right order after an abort. Umm al-Qura's Ramadan Isha (+120) checked against KACST's
  official tables for 1447 and 1448: the app already matched; no logic change, now held by `RamadanIshaBoundaryTest`.
- **Bug hunts and fixes**: the weather (`eedda875`: a forecast tied to its place and time zone, guards for missing values,
  a rain alert under way not posted again each hour, a stale forecast said as such, warnings taken down); the home screen,
  widgets and watch (`cde7df3c`: the watch's thousands marks in each language, the widget timer, the day kept behind the
  weather, the Settings card's day, and four small fixes); the status notification keeps one layout all day
  (`docs/NOTIFY_036_NOTES.md`); and what the emulator check found (below).
- **Eleven languages** (`667ea743`): 594 strings in each of the nine Beta languages (566 phone, 25 watch, 3 shared),
  translated by Claude from the English with the Arabic for meaning, validated (the files parse, no key missing, the same
  format arguments, plurals per language); not read by native speakers. English and Arabic were written with the code.

**Decisions made, and why:**
- The blend, not one model: the backtest found no model best everywhere, even across the UAE, and the mean of three good
  models never far from the best at either airport. Rain stays Open-Meteo's own: too few rainy hours to prove a blend
  better.
- Page 0 is always the prayer place and the live sky stays the prayer place's: added places never change prayer times,
  alerts or the home screen.
- Minhad's alerts never claim to be official: the UAE NCM's alert criteria were not found published, so the thresholds
  are Minhad's own, with their reasons in `docs/WXALERTS_036_NOTES.md`.
- The watch fetches nothing and the widget never fetches: both show only what the phone holds, and say when it is old.
- The Samsung proportion was first estimated from a published screenshot (about 42%) and corrected to 38.5% when the owner
  sent a real one.
- The "Today" capsule at the top of the weather page now repeats the Today tab; it stays because the owner asked for it
  in round 11.
- Release: the translations were to be waited for only if they landed within about 1.5 hours; they did, so 0.36 is
  complete in all eleven languages.

**Tested.** On the owner's PC (`tools/pc/gradle.sh`), each branch's own tests first (for example: the weather alerts' 29
tests; `SavedPlacesTest`, `EnsembleTest` on real saved answers, `PlacesPagerTest`; `MoonOrbitTest` against Meeus's example
50.a, timeanddate.com's 27 apsides of 2026 (worst 0.11 h, 5 km) and the 2026 eclipses; `WeatherDetailsDesignTest`, 43
pages in English and Arabic; the Sun tests restated for the wave, each marked Round 12b, 104 of 104; the warnings, fog and
radar on real answers of 9 December). Then the full suites (all modules, all unit tests) on `plan/036-merge`:
- merge2: 433 test classes, 12 failing: 9 already fixed on `plan/036` (the Sun tests, `sunDay`, the privacy page's web
  addresses), and two new, fixed in the merge (the warnings card opening the agency's site; the details' language check
  not knowing DWD, MOSMIX and METAR).
- merge3 (with the wave and the Weather tab): 14 failing, among them 11 tests that tap Settings rows. With five tabs, the
  test's scroll left a row under the floating tab bar and the tap reached Qibla (with four tabs the screen's middle fell
  between two pills, by luck). A test helper (`scrollClearOfTabBar`) scrolls the row clear first, as a person would; no
  assertion changed. Not a bug a user meets: on a phone you tap what you see. Also fixed: the Gulf's web addresses in the
  Arabic privacy check, and `WelcomeDayTest`'s arch restated for the wave.
- merge4 (with all the translations): 433 classes, all green but `WidgetContrastTest4`, which failed on a Windows file
  lock ("Unable to rename … preferences_pb.tmp"), not the app; its rerun and the reruns after the later fixes (merge5 to
  merge8: widget contrast, weather UI, details design, language and screenshot tests) ended without failure.
- The Android emulator on the PC: the build of 18:03 in English and Arabic (the Weather tab, the first card
  at 38.6%, the wave); the merged build in German and Arabic (the five tabs, "Einstellungen" fits; the Weather tab;
  warnings, dust, hourly, daily, tiles, the Sun and Moon cards; Arabic right to left); the rain map's satellite frames,
  labels, key, time bar and play in Dubai in English and Arabic. What it found was fixed: decimals in the language's own
  mark (9,6 h; ٩٫٦), a cut-off feels-like verdict (autosized, shorter German, Indonesian and Malay words), a thin
  crescent shown as 0% lit (now one decimal under 10%), and below zero in Arabic reading 3°− (now −3°).
Not tested: anything on a real phone or watch. The emulator and Robolectric are not device tests: One UI, Samsung's font,
a real launcher's widget list, the Galaxy Watch's complication and tile, the Data Layer over a real Bluetooth link, the
notifications on a phone, WorkManager's own scheduling (not run in the tests), the fog files' network code, and the
battery cost of the hourly background fetch were not seen. How well MOSMIX forecasts fog in the Gulf was not measured.

**Known limits:**
- The weather map's place names are in English in the nine Beta languages (the map tiles' own labels).
- The WMO official forecast's text is the source's own, in English or Arabic only.
- The UAE has no warnings feed: the card offers the NCM's address, copied. `docs/PRIVACY.md` item 4 still says that link
  opens in the browser; since `44a69ff3` it is copied, and the policy should say so.
- No warnings for Europe (MeteoAlarm, below), and the WMO register's other feeds checked (Iraq, Egypt, Yemen, Libya,
  Tunisia) were dormant, so not added. No live rain over the UAE from its own radar (the NCM's is not published for
  reuse); RainViewer's worldwide mosaic is for personal use only; DWD's radar draws "no rain" as opaque white.
- No What's New page for 0.36: `WhatsNew.EDITION` is still 35.

**Waiting for the owner:**
- Prayer times on the pages of added places (shown now, with a line that the user's own times do not change) or none;
  and the ten-place limit (the prayer place and nine) (`docs/PLACES_036_NOTES.md`).
- MeteoAlarm for Europe: its terms allow apps with conditions (the national service named, the time of issue, the
  disclaimer, a link to meteoalarm.org, and fetching within minutes) (`docs/WARNINGS_036_NOTES.md`).
- The position sent to the US National Weather Service, rounded to about 1 km, because it works out which of its zones
  the place is in (Canada gets a box of about 20 km; the other feeds no position at all).
- The thresholds: extreme heat at 50 °C feels-like; whether rain at 40% notifies; whether Weather alerts start on once
  Real weather is on (`docs/WXALERTS_036_NOTES.md`); and the fog's (a chance of 20% shown on the page, "likely" from 50%;
  under 1 km of visibility for the alert; `docs/FOG_036_NOTES.md`).
- Permission from RainViewer or the NCM for radar, if wanted (`docs/RADAR_036_NOTES.md`).
- Still from 0.35: the five alert sounds (section 54, `fix/035-sounds`); nine presets or five; the decisions of sections
  52 and 53. The iPhone and Apple Watch app (section 50, item 4) is next.

**Branches and worktrees** (all under `Noor\.claude\worktrees\` on the owner's PC): rounds 1 to 11 (up to `d8daca73`)
were already on `main`. The release branch is `plan/036-merge` (worktree `w036-merge`); merged into it: `plan/036` (the
lead's main line in `w036`: `1c46a2e6`, then `181f3617`, the wave, the tab and the proportions), `plan/036-alerts`,
`plan/036-warn`, `plan/036-fog`, `plan/036-places`, `plan/036-glance`, `plan/036-homefix`, `plan/036-details`,
`plan/036-alertsfix` and `plan/036-i18n` (each in its own `w036-*` worktree), with the glue on `plan/036-merge` itself
(official warnings as notifications, station fog in the fog alert, `WeatherGlance` hooked into `WeatherUpdates`, the
weather bug hunt, the emulator check's fixes). The repository: one object in a pack (a cloud picture, `s_r6.webp`) was
found corrupt on 9 December (`git fsck` found only that one); a clean pack from the GitHub mirror was added (the
multi-pack-index was moved aside to the session's scratchpad). The cause is unknown; a `git repack -a -d` when no one is committing would tidy it up.

## 56. The night of 25 December 2026: a hunt for bugs through the whole app (still 0.36.0 / 60, watch 43)

The owner, going to sleep at about 00:40: "Find and fix all the problems and bugs in the app. And improve the aspects that
need improving." Seven parts were searched side by side (prayer engine and places, Adhan and alarms, home and sky, weather
and maps, widgets and the notification, the watch, the use of the whole app). Every fault was first shown by a failing test
or a picture, then mended. The commits say what was wrong and how it was seen; this section keeps what they do not.

**Released** on `pc-build` and `main`: first version `90d0ee3c` / `bfc442f8`; second version `b4edb3fe` (GitHub run
51710021555, 1,469 tests, none failed; `main`'s emulator runs for the Adhan, the home sky and the real sky passed). Third to
sixth in the course of the day (`92e830ae`), the seventh `700df78a`. The eighth is gathered on `rel/1226a`.

**Rules that came out of it, for whoever changes these parts next:**
- A word that must be read is never cut or broken: `ui/components/WholeWords.kt` (letters step down, whole words), not
  `maxLines = 1` with an ellipsis. It measures itself: not where a parent asks for intrinsic sizes.
- Sheets leave the status bar as the page under them had it (`SheetBars`); dark pages say so (`PageBars.darkTop`).
- Short dates come from `Formatter.shortDate`; `ShortDatesTest` fails if a screen puts one together by hand.
- Android's permission dialog may no longer appear after two refusals: `rememberRefusal` (phone, `Permissions.kt`) and
  `rememberLocationRequest` (watch) lead to the settings then, and only then.
- A test that walks through pages must prove which page it is looking at (`OtherScreensWholeTest` once looked one page late).
- The owner's area is not written in this repository. Tests use "Umm Suqeim Second" and "Zaa'beel First". Pictures that
  showed the place are on the owner's PC only.
- GitHub: `android.yml` cancels an older run on the same branch when a new one starts.

**The owner's word** (25 December, 20:28: "Okay, add the things that you listed. Make sure you implement them in the best
way."). All ten are in the seventh version of the day, `700df78a` (GitHub run 51829292320 and, for the Adhan on Android 14, 15 and
17, 51829396262; both green), on `pc-build` and `main` since 23:10:
1. The Adhan goes on by itself, after usually 15 to 25 s of silence, if Android ends the app partway through (`docs/ALERTS.md`).
2. Hadiths name the compiler and the number ("Al-Bukhari 614"), never the book's title: the owner, 21:10 and 21:14. The names in
   the languages come from published sources (listed with their pages in the PC's `reports/night-1225/hadith-books.md`).
3. A place chosen in another country keeps its own clock on phones whose time-zone data lack its zone's new name (Kyiv, Ciudad
   Juarez, Coyhaique, Qostanay, Kanton); the watch has the same stand-ins.
4. No days without Fajr, sunrise or Asr near the date line (twelve places in New Zealand among them).
5. The night the clocks change, from about 61 degrees north: one time was shown an hour off.
6. The watch without a phone looks for its place again after travel.
7. The watch face after Isha: tomorrow's Fajr; Saturday's Dhuhr is not Jumu'ah.
8. The place is asked for again across a border, and named on its own side of it.
9. The volume keys end the Adhan from its first moment, in any app: from Android 17 on only. Below it the wider way left the play
   button of headphones without effect after an Adhan.
10. Six dp more between the temperature and the sky's word in Arabic and Urdu on the weather page.
Also his: "go through the whole app and make it more alive" (21:10; the plan and what the best apps do are in the PC's
`reports/alive-1225`), and "Do what you see fit" to Minhad carrying its own newest time-zone data (22:27): first where the
place is not in the phone's own zone; where the phone's own clock is wrong in its own country, the figure would differ from the
status bar, and he hears of it first.

**Known and open:** Android 12 and older was never run on a device; nothing of this night was run on a real phone or
watch, only on Android 14 emulators and in tests. (The soft shade behind the weather header's words, which greyed the Sun
where it passed under them since 10 December, is mended in version eight: 5e745175, HeroLeavesTheDiscsAloneTest.)
