# 0.36 glance: the weather on the home screen and on the watch

Branch `plan/036-glance`. Versions: phone **0.36.0 (60)**, watch **0.36.0 (43)** (both: the phone sends the watch a new
item and the watch app shows it).

## What

- **Phone: a Weather widget** (`WidgetKind.WEATHER`, `widget/WeatherWidgets.kt`), a new kind in the existing widget
  system: the same backgrounds, colours, text sizes, language and digits, the same editor. Four layouts:
  - 2×2 (the default): the place; the temperature large with the sky's sign at the top's end; at the foot the
    condition, "H:34° L:24°", the next prayer's forecast ("Asr 3:18 PM · 31°", the name in the accent) and
    "Updated 7:07 AM";
  - 4×2: the same head, and under it the next five prayers as columns (name, time, the sky's sign, the temperature,
    the chance of rain from 30 %): the day's weather told through its prayers;
  - 4×1: sign and temperature | condition, high and low, updated | the next prayer and its forecast;
  - 2×1: sign and temperature, condition and high and low | the next prayer's forecast.
  The signs are the weather page's own drawings (`WeatherSigns.kt`), drawn into the widget, with a soft shadow on light
  backgrounds so white clouds keep their shape. English and Arabic (right to left), Western or Arabic-Indic digits,
  °C or °F and the 12/24-hour clock from the settings (and the widget's own language, digits and clock if chosen).
- **Its other states**, written in the widget's own words, never an old forecast as now's:
  - Real weather off: "Real weather is off · Tap to turn it on"; a tap opens Settings → Home scenery, where the switch
    is. Nothing is fetched.
  - On, no forecast for this place yet: "No weather yet · It comes when your phone is online".
  - A forecast that no longer covers now, or older than 12 hours: "Weather out of date · Updated Wed 7:07 AM".
- **It reads only the forecast the phone holds** (`WeatherRepository.forecast`, `filesDir/weather/forecast.json`) and
  never touches the network. A tap opens the weather page (`WeatherNav.requestOpen`).
- **Hidden until Real weather is on**: its receiver is disabled in the manifest and enabled (`WeatherWidgets.reveal`)
  the first time Real weather is turned on (or a forecast arrives); Settings → Widgets lists it only then. A placed
  widget is never taken away (with the switch off it says so).
- **Watch: a snapshot** (`core/.../WatchWeather.kt`): now (temperature, sky, day or night), feels-like, today's high
  and low, the next 13 hours (temperature, chance of rain, WMO code, sky), when fetched, °C/°F, the place. Its own Data
  Layer item `/noor/weather` (key `weather`, about 500 bytes), so `WatchConfig` and older watch apps are untouched.
  `WatchReport.weatherLevel` (`wx=1`) says a watch shows it.
- **Watch: a complication** (`WeatherComplicationService`: short text "31°" + sign, long text "31° · Sunny" under the
  high and low, ranged value low..high) and **a tile** (`WeatherTileService`: place, sign, temperature, condition,
  high and low, the next hours, the next prayer's forecast in gold, "Updated …"). Both have hourly entries (the tile
  also one at each prayer); from three hours after the phone fetched the forecast they show "--°" and
  "Not updated since 2:10 PM"; with none, "No weather from your phone yet"; with the switch off, "Real weather is off
  on your phone". The watch makes no weather calls.

Weather never changes prayer times; nothing was added to the Today screen.

## How (the coordinator's calls)

- After every refresh of the forecast (the hourly `WeatherUpdates.onNewForecast`, and the app's own refreshes):
  **`com.noor.app.weather.WeatherGlance.refreshed(context)`**. It redraws the widgets (`WeatherWidgets.update`, which
  reveals the widget and calls `Widgets.refreshAsync`) and sends the watch its snapshot (`WeatherToWatch.send`, in the
  background; it skips a snapshot identical to the last one sent). Each part can also be called on its own:
  `com.noor.app.widget.WeatherWidgets.update(context)`, `suspend WeatherToWatch.send(context)`.
- When the switch changes: `WeatherGlance.switched(context, on)`; already called from
  `SettingsViewModel.setRealWeather` (one marked line).

Small marked edits in shared files (each with a `(0.36 glance)` comment): `WidgetKind` (the entry, its layouts),
`WidgetRender` (autoLayout, legibleFrom, compose, facts, the tap in build, describe), `WidgetOffer` (two `WidgetFacts`
fields, `parts`, `offer`), `WidgetOptions` (`WidgetTap.WEATHER`, `WEATHER_SETTINGS`, not offered in the editor),
`Widgets.prepare` (redrawn each quarter hour), `MainActivity` (the two taps), `WidgetsScreen` (listed once revealed),
`SettingsViewModel.setRealWeather` (one line), `WeatherSigns.kt` (`draw` private → internal), the manifest, the strings
(one block at the end of each file). Watch: `ConfigListenerService`, `ConfigRepository` (`COMPLICATIONS`,
`refreshSurfaces`), `StatusPublisher`, the manifest, the strings. Core: `WatchReport.weatherLevel`.

## Tested (exactly)

On the owner's PC, `tools/pc/gradle.sh`, 9 December 2026 (Robolectric software renders, JVM unit tests):

- core `WatchWeatherTest`: 5 tests, 0 failures (the trip encode → decode, older and damaged forms read without harm,
  the states and the first stale millisecond, the temperature between the hours, `WatchReport.weatherLevel`).
- app `weather.WeatherGlanceTest`: 5 tests, 0 failures (the widget's words in English and in Arabic with Arabic-Indic
  digits, °F and below zero, the off / waiting / out-of-date states, the watch snapshot from the real Dubai forecast and
  its round trip, off and another place's forecast).
- app `WeatherWidgetRenderTest`: 1 test, 0 failures. Every layout × English/Arabic × sky/dark/light × nine sizes (2×1
  to 5×2 cells and the base size), and the waiting / old / off states: nothing outside the widget, no overlaps, nothing
  under 11 dp where the layout reads, the contrast floor of `WidgetChecks`, the same texts at every size, no empty
  bands at both sides; the tap opens the weather page (`WEATHER`), with the switch off its switch (`WEATHER_SETTINGS`).
  Renders in `app/build/weather036`; the picker's picture made there.
- wear `WeatherGlanceWearTest`: 5 tests, 0 failures (short/long/ranged texts in English and Arabic, °F, the minus
  sign, stale / none / off, the hourly timeline and the stale entry, the store, the tile's texts and renders in
  `wear/build/screenshots/w036_tile_weather_*.png`).
- After the tile's last change (the sky's word moved under the temperature: "Partly cloudy" was cut beside it): every
  core test (260, 4 skipped, 0 failures) and every wear test (83, 0 failures) passed. The app's widget tests
  (`*Widget*`, `*Weather*`, `*Watch*`, LanguageSurfacesTest, RemoteViewsOldAndroidTest: 55 classes, 71 tests) had
  one failure: `WidgetOptionsTest.everyKindHasItsReceiverAndOptions` asked Android for each receiver without
  `MATCH_DISABLED_COMPONENTS`, and the Weather widget's is declared disabled on purpose. The test now asks for
  disabled receivers too and also checks that only the Weather widget's starts disabled; rerun: 7 tests, 0 failures.
  The other 54 classes passed (70 tests, 0 failures).

## Not tested

- **No real phone or watch.** Everything above is unit tests and software renders (Robolectric's native graphics, the
  watch's own tile renderer in Robolectric). Not seen on a launcher, on One UI, or on a Galaxy Watch; the Data Layer
  item has not crossed a real Bluetooth link; a watch face has not shown the complication.
- The widget picker hiding: `setComponentEnabledSetting` on a receiver disabled in the manifest is standard Android,
  but whether a given launcher refreshes its widget list at once was not seen.
- The nine other app languages show the widget's and the watch's new words in English (values and values-ar only, as
  asked).
