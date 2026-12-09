# 0.36 weather: background refresh and Minhad's own weather alerts

Branch `plan/036-alerts` (builder A of five), 9 December 2026. What was built, the thresholds and why, how it works,
what was tested, and what was not.

## What was built

1. **The weather refreshes in the background while Real weather is on.**
   - `weather/WeatherRefreshWorker.kt`: WorkManager, periodic about every 60 minutes with a 20-minute flex window,
     only with a network and not on a low battery.
   - It fetches through the same `WeatherRepository.refresh(point, zone)` as the home screen, for the place of the
     prayer times (`PrayerProvider.place(settings)`: the GPS fix or the chosen place, and its time zone). The
     repository's own rules still hold: nothing is fetched while the kept forecast is under 30 minutes old, the position
     is rounded to 0.05°, and a refusal makes it wait.
   - Scheduled while the switch is on and cancelled when it goes off. `weather/WeatherUpdates.start` follows the
     setting from the app's start; the Settings code was not changed for this.
2. **A hook for every new forecast: `weather/WeatherUpdates.kt`.**
   - `WeatherUpdates.onNewForecast(context, forecast)` is called by the worker after a refresh, and for every forecast
     the repository receives, so a foreground refresh from the home screen calls it too. Each forecast is handled once
     (by its `fetchedAt`).
   - Today it checks the weather alerts. A marked line is left there for the coordinator to hook in the widgets and
     the watch.
3. **Minhad's own weather alerts, as notifications.**
   - The kinds: thunderstorms, rain, dust and sand, fog and low visibility, extreme heat, strong wind.
   - The logic, with no Android code: `weather/WeatherAlerts.kt`.
   - The notifications: `weather/WeatherAlertNotifier.kt`. The words: `weather/WeatherAlertWords.kt`, shared by the
     page and the notification.
   - The choices and what was notified: `weather/WeatherAlertPrefs.kt`, kept in their own preference file
     (`minhad_wx_alerts`), so `AppSettings` and `SettingsRepository` were not touched.
4. **The page shows the same alerts.**
   - Rain and dust were already the page's urgent notes. The notifications use those notes as they are: the same
     `WeatherReading.insights()`, the same times and the same chance.
   - Thunder, fog, heat and wind are now shown on the page too, just under the rain and dust note and in its amber
     look, by `ui/weather/WeatherAlertNotes.kt`. It shows exactly what `WeatherAlerts.find` returns, in the same words
     as the notification. Each note opens its detail page.
5. **A tap opens the weather page at the matching detail.** It reuses the in-app alerts' mapping (round 11: rain →
   the rain page, dust → the air page), plus: thunder → rain, fog → visibility, heat → feels like, wind → wind.
6. **Settings.** Under the Real weather switch, after "Open the weather":
   - a "Weather alerts" switch (`ui/settings/WeatherAlertRows.kt`), off until the user turns it on;
   - when it is on, the six kinds as a ticked list, all ticked to begin with.
   - Turning the switch on asks for Android 13's notification permission through the app's own
     `rememberNotificationRequest`. If the permission was refused before, that opens Android's notification settings
     for the app, as the countdown switch does.

## The thresholds, and why

The alerts look 24 hours ahead, as the page's rain note does. Dust follows the page's 14 hours.

| Kind | Shown on the page when | Notifies when | Why |
|---|---|---|---|
| Rain | the page's own note: the first hour in the next 24 with a chance of rain of **40% or more** | the same | Must agree with the page word for word ("70% chance from 3:00 PM"). |
| Thunderstorms | an hour in the next 24 with weather code **95, 96 or 99** (WMO thunderstorm codes, as Open-Meteo gives them) | the same; rain within 3 hours of the storm is folded into the storm's notification, which gives the chance of rain | One event, one notification. |
| Dust and sand | the page's own note: CAMS dust **≥ 60 µg/m³** (`WeatherReading.DUSTY`) in the next 14 hours | only when the spell reaches **≥ 200 µg/m³** (the page's own "heavy" colour step) or brings visibility **under 2 km** | Dust of 60 µg/m³ is common in the Gulf, often daily in summer. A notification for each would be spam. Visibility under 2 km is what the NCM's dust bulletins call poor visibility (from news reports of NCM alerts; not checked against an official NCM table). |
| Fog and low visibility | weather code **45 or 48**, or visibility **under 1 km**, in the night or until 3 hours after sunrise; not when dust is ≥ 60 µg/m³ (that is dust) or rain ≥ 0.2 mm is falling (that is rain) | the same | WMO definition of fog: visibility under 1 km (WMO Cloud Atlas). The NCM's red fog alerts are reported as "visibility less than 1000 m". Daytime hours are left out: model visibility there is mostly rain or dust. |
| Extreme heat | feels-like **≥ 50 °C** | the same | The US National Weather Service's heat index bands: "danger" from 39 °C (103 °F), "extreme danger" from 52 °C (125 °F). In the Gulf, 39 to 46 °C feels-like happens most summer days, and an alert every day trains people to ignore it. 50 °C keeps it for the worst days. **Owner decision** (below). |
| Strong wind | sustained wind **≥ 40 km/h** or gusts **≥ 60 km/h** | the same | Beaufort 6 ("strong breeze") begins at 39 km/h. Gusts of 60 km/h are near-gale gusts (Beaufort 7–8). NCM bulletins describe wind "reaching 40–50 km/h" with blowing dust as strong. NCM's own threshold table was not found online. |

**Sources.** The UAE NCM's official alert criteria were not found published online: only news reports of its fog
alerts, where red means visibility under 1000 m. The WMO's dust-storm visibility classes (under 1 km, severe under
200 m) are from memory and were not verified in this session. Minhad's thresholds therefore do not claim to be the
NCM's. Each alert says it is Minhad's forecast, not an official warning.

## How it works

1. **The worker runs about hourly.**
   - It fetches if the forecast kept on the phone is old.
   - It hands a new forecast to `WeatherUpdates`.
   - Then it always calls `WeatherAlertNotifier.check`, so an alert held back by the night, or one that has come close,
     is posted even when no new forecast arrived.
2. **`check` posts nothing unless all of these hold:**
   - the phone has been unlocked since starting;
   - Real weather is on and Weather alerts is on;
   - the notification permission is granted;
   - the kept forecast covers now and is at most 3 hours old.
3. **What `check` works out.**
   - It builds the page's own `WeatherReading`, from the same forecast, with today's and tomorrow's prayer times from
     `PrayerProvider.resolve`, as the home screen has them.
   - It calls `WeatherAlerts.find`, then `toNotify` (the kinds the user chose, only alerts strong enough to
     interrupt, rain folded into thunder), then `plan` (once only, see below).
4. **Once only (`WeatherAlerts.plan`).** One record per kind is kept: when the alert starts and ends, its value, and
   whether it is shown.
   - **New event:** no record, or one starting more than 6 hours after the last episode's end. It is shown once.
   - **The same event again:** nothing happens, unless one of these changed:
     - its start moved by 1 hour or more (ignored while it is under way, because its start then moves with "now");
     - its end moved by 2 hours or more;
     - it got worse: rain or thunder chance +20 points, dust +100 µg/m³, fog visibility down 300 m or newly under
       1 km, heat +2 °C, wind +15 km/h.

     Then the same notification is updated quietly (`setSilent`, `setOnlyAlertOnce`). It is never a second
     notification, because there is one notification id per kind.
   - **Dropped by the forecast, or over:** the notification is taken down. If the event comes back in the same episode,
     it is put back quietly.
   - **Forgotten:** a record is forgotten 12 hours after its episode ends.
   - **Timeout:** each notification also times out by itself an hour after its event ends.
5. **The night.** From 22:00 to 06:00 on the phone's own clock (the night of the person holding it, not the prayer
   place's; changed in the 0.36 bug hunt), a new alert waits until 06:00, unless it is under way or starts
   within 90 minutes. The 90 minutes is the hourly refresh plus a margin. Fog forecast for dawn is said in the evening,
   before 22:00, when the refresh sees it.
6. **The notification.**
   - Its own channel, "Weather alerts" (`minhad_weather_alerts`): importance default, no sound and no vibration by
     default. The user can change that in Android's settings.
   - **Title:** for example "Rain likely".
   - **Text:** the page's words, for example "70% chance from 3:00 PM", "Around Fajr, 4:00 AM – 8:00 AM tomorrow ·
     visibility down to 0.6 km", or "Gusts up to 64 km/h from 2:00 PM tomorrow".
   - **Header (sub-text):** "Minhad forecast, not an official warning", shown folded and open.
   - It follows the app's language, digits, 12/24-hour clock and °C/°F (km/h or mph).
   - **Tap:** `MainActivity` gets `Widgets.EXTRA_OPEN = "WEATHER:<DETAIL>"`, opens the home tab and asks for the
     weather page (`WeatherNav`) and the detail (`WeatherAlertsNav`). The page opens that detail as soon as its cards
     are there. A request not taken up within a minute is dropped.
7. **Switching off.**
   - Real weather off: the worker is cancelled and every weather alert is taken down and forgotten. The existing
     `clear()` still deletes the kept forecast.
   - Weather alerts off: the alerts are taken down.
   - A kind unticked: that kind's alert is taken down.

## Hooks in shared files (each a line or two, marked "0.36, weather alerts")

- `NoorApplication.kt`, in `start()`: `runCatching { com.noor.app.weather.WeatherUpdates.start(this) }`.
- `MainActivity.kt`, in the widget-tap `LaunchedEffect`:
  `if (open.startsWith("WEATHER")) com.noor.app.ui.weather.WeatherAlertsNav.open(open)`.
- `ui/weather/WeatherPage.kt`, in `WeatherCards`, after `Urgent(...)`: `WeatherAlertNotes(r, units) { open(it, r.today) }`.
- `ui/settings/SceneryScreen.kt`, under "Open the weather": `WeatherAlertRows()`.
- `res/values/strings.xml` and `res/values-ar/strings.xml`: one block (`wxa_*`) at the end of each.
- `docs/PRIVACY.md`, item 4 in English and Arabic: the hourly background fetch, and that the alerts are worked out on
  the phone. No new network service was added: the same Open-Meteo calls as before.

## Tested

Run on the owner's PC, 9 December 2026: `bash tools/pc/gradle.sh w036-alerts <log> :app:testDebugUnitTest --tests
...WeatherAlertsTest --tests ...WeatherAlertsOnceTest --tests ...WeatherAlertNotificationTest --tests ...ForecastTest
--tests ...PrivacyPolicyTest --tests ...NumeralsInStringsTest` (TEST_FORKS=6). The result: `EXIT 0`, no `e:` lines, and
29 tests with 0 failures, 0 errors and 0 skipped:
- WeatherAlertsTest: 11
- WeatherAlertsOnceTest: 9
- WeatherAlertNotificationTest: 1
- ForecastTest: 6
- PrivacyPolicyTest: 1
- NumeralsInStringsTest: 1

The tests:

- `app/src/test/.../weather/WeatherAlertsTest.kt` (plain JUnit, 11 tests), on a made-up Dubai forecast
  (`WxFixture.kt`):
  - a calm forecast gives no alerts;
  - rain is the page's own note (same start, same chance);
  - the 40% threshold and the 24-hour limit;
  - thunder from codes 95, 96 and 99 only, with rain folded into it, but not when thunder is unticked or far from the
    rain;
  - dust equals the page's note and interrupts only when heavy or under 2 km of visibility;
  - dust under way;
  - fog at dawn around Fajr, from visibility or from the code alone, with 1 km itself not counted as fog;
  - no fog in the afternoon, in dust or in rain;
  - heat at 50 °C and not at 49.5 °C, with its peak and under way;
  - wind at 40 km/h or gusts of 60 km/h, and not below;
  - only the chosen kinds;
  - the quiet hours and what counts as imminent.
- `app/src/test/.../weather/WeatherAlertsOnceTest.kt` (plain JUnit, 9 tests):
  - one event gives one notification over repeated refreshes;
  - quiet updates for a moved start, a moved end and a worsening, and none for an improvement;
  - an alert under way whose start moves with "now" is not a change;
  - an alert dropped by the forecast is taken down and put back quietly;
  - an alert that is over is taken down, and a new episode is new;
  - records are forgotten after 12 hours;
  - the night: a new alert is held until 06:00 unless close or under way, and dawn fog is said in the evening;
  - each kind is handled on its own;
  - records survive being written and read;
  - the worsening steps.
- `app/src/test/.../weather/WeatherAlertNotificationTest.kt` (Robolectric, one test):
  - the channel's name, importance, no sound and no vibration;
  - the English title, text and "not an official warning" header;
  - the time-out;
  - the tap's `WEATHER:RAIN`;
  - a quiet update is set to alert only once;
  - "tomorrow" in a time and in a span;
  - fog's text with its visibility;
  - the Arabic title, header and text;
  - the tap's way to the weather page and the air detail.
- Also run: `ForecastTest` (the existing weather reading) and `PrivacyPolicyTest` (the policy's two halves still match
  after the edit).

## Not done, or not tested

- **Nothing was run on a phone or an emulator** (the coordinator does device checks). Not seen on a device:
  - the worker running under Doze;
  - the notification's look;
  - the permission dialog from the new switch;
  - the tap opening the weather page and its detail;
  - the new notes on the page and the Settings rows.
- **WorkManager itself was not tested.** There is no `work-testing` dependency, and none was added.
- **The worker's whole path was not run in a test:** `check()` with a real container, settings and repository.
  Its parts are tested separately: `find`, `toNotify` and `plan` in plain JUnit, and the notification in Robolectric.
- **No screenshot** of the new Settings rows or page notes was rendered.
- **Wider test runs were not done.** The full `:app:testDebugUnitTest` and release builds were left to the coordinator.
- **The nine Beta languages** (Indonesian, Malay, Turkish, French, German, Spanish, Russian, Urdu, Bengali) have no
  `wxa_*` strings, like the rest of the weather's `wx_*` strings: they show English.
- **The page's existing rain and dust note** still writes a time without "tomorrow". The notification and the new notes
  add "tomorrow" when the time is on the next day.
- **Owner decisions:**
  - the extreme-heat threshold (50 °C feels-like);
  - whether rain at 40% (the page's own threshold) should notify, or only at a higher chance;
  - whether Weather alerts should start on rather than off once Real weather is on.
