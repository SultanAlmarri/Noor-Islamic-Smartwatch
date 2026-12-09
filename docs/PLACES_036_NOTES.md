# Plan 036, places: saved places to swipe between, and the forecast's confidence

Branch `plan/036-places` (9 December 2026). Items 7 and 8 of section 5 of the report "Minhad weather vs the best apps".

## What the user sees

**Saved places.** The weather page now holds up to ten places, swiped between with the cards (a `HorizontalPager`,
right to left in Arabic):

- **Page 0 is always the place of the prayer times** (the owner, 7 December: "the weather follows the place the prayer
  times are for"). A small gold tag, "Prayer place" (مكان المواقيت), stands at the start of the slim line over the
  cards. It cannot be removed or moved: it is not in the saved list at all.
- The other nine are places the user adds, from a sheet opened by the list button at the end of that line (or by the
  added place's name on the sky): a search of the offline list of places (the Location page's gazetteer, on the phone:
  nothing is sent while typing), and for each place up, down and remove buttons. No special place is built in (no
  Makkah or Madinah: the owner refused that). A place within 5 km of one already there (or of the prayer place) is not
  added twice. An added place where the prayer place now is (the user travelled there) is hidden, not deleted.
- The line over the cards shows the page dots (the prayer place's dot is a small ring when it is not on show), the tag
  on page 0, and on another page that place's local time. The dots have a spoken description ("Abu Dhabi, place 2 of 3").
- On an added place's page, the big temperature and words on the sky are that place's (crossfading as you swipe), its
  name and local time stand in a glass capsule where the prayer place's name is, and **the live sky behind is veiled**
  by that place's own weather colours (`weatherMood`: day, night, cloud, dust, dusk), so the prayer place's sky never
  pretends to be somewhere else. The veil also takes the touches meant for the prayer place's name and locate button.
- Every card is the same as the prayer place's (now, hours, days, details, Sun, Moon, the detail pages), in the added
  place's own time zone. **The prayers among the hours, the Sun card's prayer marks and the "near Asr" line are that
  place's own prayer times**, worked out exactly as Minhad would if the user moved there (`PrayerProvider.resolve` with
  the user's settings: the same path the Location page uses to preview a place). A line at the foot of the page says so,
  and that the user's own prayer times and alerts do not change. Two things stay the prayer place's only: **the map card**
  (the map's radar source is chosen by the prayer place: not shown on other pages) and the Moon card's link to the
  home screen's Moon menu.
- The home screen's degrees, the home sky's real weather, the map, the notification and the widgets read only
  `AppContainer.weather` (the prayer place), which this work does not touch except for one constructor parameter.
- Closing the weather goes back to page 0, so the degrees always open on the prayer place.

**Forecast confidence.** From ECMWF's ensemble (the IFS at 0.25°, 51 runs: control and 50 members, 15 days), through
Open-Meteo's Ensemble API:

- **The hours**: a faint white band behind the temperature line, as wide as the 10th to 90th percentile of the runs,
  centred on Minhad's own forecast line (the ensemble's grid and model are not the forecast's, so its middle is not
  drawn: only how far the runs spread around it). Its height uses the line's scale, but at least 3 °C to the line's
  height, so a flat day does not blow half a degree up into a wall.
- **The days**: each day's range bar has a faint halo reaching to where most runs put the low and the high.
- **A short line under a day, only where it matters** (`Confidence.Day.say`):
  - "Uncertain: 40% of forecasts bring rain" when 30% to 70% of the runs bring at least 1 mm in the day;
  - "Forecasts agree: rain" when 90% or more do and the forecast's own chance of rain is under 50%;
  - "Forecasts agree: dry" when 10% or fewer do and the forecast's own chance is 40% or more;
  - otherwise "Uncertain: high between 4° and 11°" when the high's 10th to 90th percentiles are 5 °C or more apart;
  - nothing at all otherwise (a dry, sure Gulf day says nothing).
  The brief's example said "Models agree"; the runs are one model's, so the app says "Forecasts agree" (التوقعات متفقة).
- **The temperature and rain detail pages** (a day of the days card, or the Rain card) get a "Forecast confidence" card:
  "24 of 51 forecasts bring at least a millimetre of rain", "Most forecasts put the high between 9° and 11°", the line
  above when there is one, and one plain sentence on what it is.
- An ensemble older than two days is not shown.

## How

New files:

- `app/src/main/java/com/noor/app/weather/SavedPlaces.kt`: `SavedPlace`, `WeatherPlace` (Prayer or Extra),
  `SavedPlacesRules` (add, remove, move, the pages, at most 10, JSON) and `SavedPlacesStore` (one file,
  `files/weather_places.json`, written through a temporary file).
- `app/src/main/java/com/noor/app/weather/PlaceForecasts.kt`: one `WeatherRepository` per added place (its own file,
  `files/weather/places/<id>.json`): so the same request, 0.05° rounding, User-Agent, parsing, 30-minute freshness and
  back-off as the prayer place, with no parsing duplicated. And the ensembles: fetched at most every 6 hours per place
  (30 minutes after a failure, 2 hours after a 429), kept in `files/weather/ensemble/<key>.json` ("prayer" or the
  place's id) with the rounded position they are for. `clear()` deletes both folders (the switch turned off).
- `app/src/main/java/com/noor/app/weather/Ensemble.kt`: `Ensemble.parse` (any number of members, the control first) and
  `Confidence` (hourly 10th/50th/90th percentiles and the share of runs with at least 0.1 mm in the hour; daily high and
  low percentiles and the share of runs with at least 1 mm in the day, from the hours that end in it, as Open-Meteo's
  precipitation is the hour before each time; a day needs 20 hours).
- `app/src/main/java/com/noor/app/ui/weather/PlacesWeather.kt`: `rememberWxPlaces` (the list, pager, readings, fetching
  only the settled page while the weather is open), `PlacesHero`, `PlacesVeil`, `PlacesTitle`, `PlacesPager` (the line,
  the pager), the places' sheet.
- `app/src/main/java/com/noor/app/ui/weather/ConfidenceUi.kt`: `LocalWxConfidence` (provided around each page's cards),
  the band, the halo, the line under a day, the detail card.

Hooks in shared files (kept to single lines where possible):

- `WeatherRepository.kt`: a second constructor parameter, `name` (default `"forecast"`: the prayer place's file is
  exactly as before); the file and its temporary file use it.
- `WeatherPage.kt`: `HoursCard` reads `hoursBand(r, cols)` and draws `confidenceBand(...)` first in its Canvas;
  `DaysCard` reads `confidenceDay(r, d.date)`, draws `confidenceHalo(...)` after the track and puts `ConfidenceLine(...)`
  under each day's row. Five lines; nothing moved.
- `WeatherDetails.kt`: one line after `Extra(...)`: `ConfidenceCard` on the temperature and rain pages.
- `TodayScreen.kt` (the weather page lives on the home screen): `rememberWxPlaces(...)` after `wxVisible`; the hero
  lambda wraps the old one in `PlacesHero { ... }`; a new `SkyHeader` parameter `wxVeil`, invoked just before the hero;
  `PlacesTitle` after the way-back capsule; the cards' mood follows the page on show; the old `WeatherCards(...)` call is
  wrapped, unchanged, in `PlacesPager { ... }`. With no added place there is no pager: page 0 is drawn as before, under
  the slim line (tag and places button).
- `SettingsViewModel.kt`: turning Real weather off also calls `PlaceForecasts.of(app).clear()`.
- Strings: one block at the end of `values/strings.xml` and `values-ar/strings.xml` ("plan 036 places"): `wx_pl_*` and
  `wx_cf_*`. Numbers are arguments formatted with the app's digits (NumeralsInStringsTest).
- `docs/PRIVACY.md`, item 4, both languages: the added places and the Ensemble service.

## Sources and terms

- **Open-Meteo Ensemble API**, `https://ensemble-api.open-meteo.com/v1/ensemble`, read live on 9 December 2026
  (open-meteo.com/en/docs/ensemble-api): the global ensembles on offer are DWD ICON-EPS (40 members, 7.5 days), NOAA
  GFS ensemble (31, 10 or 35 days), NOAA AIGFS (31, 16 days), ECMWF IFS 0.25° (51, 15 days, every 6 hours), ECMWF
  AIFS 0.25° (51, 15 days, 6-hourly steps), Canada's GEM (21), the UK Met Office's MOGREPS-G (18, 8 days), Google
  WeatherNext 2 (64, 15 days, 6-hourly). **Chosen: `ecmwf_ifs025`**: the same centre as the forecast Minhad shows,
  ECMWF's IFS ensemble, the reference global ensemble, the same everywhere (the Gulf included), 51 runs and 15 days
  (the 10-day view and more). The request: `latitude`, `longitude` (0.05° rounded), `timezone`, `timeformat=unixtime`,
  `models=ecmwf_ifs025`, `hourly=temperature_2m,precipitation`, `forecast_days=15` (about 180 KB, gzip on the wire).
- Terms: Open-Meteo's free API, with the owner's written approval for direct calls from each phone (brief 036, "The
  providers' answers"); its data are CC BY 4.0 and the page already credits Open-Meteo and ECMWF (`wx_sources`). The
  docs page says long requests and many variables count as several calls; with 51 members and two variables an
  ensemble request may count as several. At most 4 a day per place viewed, 10 places: well within the free daily
  limit for one user. To revisit with the traffic clauses when users reach the thousands (brief 036).
- No new source otherwise: the added places' forecasts are the same Open-Meteo forecast, air and marine requests.

## Tested (exact)

Unit tests run on the owner's PC with `tools/pc/gradle.sh` (Robolectric for org.json and the render):

`:app:testDebugUnitTest` with `TEST_FORKS=6`, 9 December 2026, on branch base 27629239 plus this work:

| Class | Tests | Result |
|---|---|---|
| `weather.SavedPlacesTest` (new) | 5 | passed: add (order, no doubles within 5 km, refused when full), at most 10 pages, the prayer place first and not movable or removable, an added place at the prayer place hidden, remove and reorder (clamped), the store kept across a reload |
| `weather.EnsembleTest` (new) | 7 | passed: parse and statistics on two real saved answers (`app/src/test/resources/weather/ensemble_london.json`, `ensemble_dubai.json`, fetched with the app's own request on 9 December 2026); the expected numbers come from a separate Python script, not from the Kotlin; the phrases' rules; the request (only the rounded position and the asked-for fields); a plain forecast refused as an ensemble; staleness |
| `ui.weather.PlacesPagerTest` (new, Robolectric render) | 1 | passed: prayer place first with its tag and dots ("Prayer place, place 1 of 2"), a swipe to Abu Dhabi: its own reading in its time zone, its own prayer times, its local time, the dots ("Abu Dhabi, place 2 of 2"), the prayers note, both confidences loaded; the sheet's search field and remove button. Pictures `app/build/design/places_1_prayer_place.png`, `places_2_added_place.png` (looked at: right) |
| `weather.ForecastTest` (existing) | 6 | passed |
| `RadarSourcesTest` (existing) | 3 | passed |
| `NumeralsInStringsTest` | 1 | passed |
| `LanguageScreensTest` | 1 | passed |
| `design.TodayDesignTest` (home screen, weather off) | 1 | passed |
| `ui.settings.PrivacyPolicyTest` | 1 | passed (with the new paragraphs) |
| `ScreenshotTest` | 1 | **failed, not from this work**: the Arabic privacy screen's item 4 holds NOAA, EUMETSAT, `geo.weather.gc.ca` and `view.eumetsat.int` (the rain map's paragraph, in the base commit 27629239), which the language check does not allow. The same text with this work's two paragraphs alone passes the check (checked with a copy of its rules). It reported no other screen. |
| `design.PagesDesignTest` | 1 | **failed, same cause** (the same check, same paragraph) |

The tests named `*Weather*` in the brief match no class here (the weather's tests are `ForecastTest` and `RadarSourcesTest`, run above).


## Not tested, not done

- **No device or emulator test** (the coordinator does device checks). The pager inside the page's vertical scroll,
  the hours' horizontal scroll handing over to the pager at its ends, the veil over the real (GPU) sky, the sheet with
  the keyboard, TalkBack, and right-to-left swiping were not seen on a phone. Robolectric's pictures are software
  renders of the pager and sheet only, not of the whole home screen.
- The places sheet is a window of its own, which the render test cannot picture: its words were checked, its look was not seen.
- No network call was made by the tests; the live API was called by hand (curl) only to save the two samples.
- The ensemble's hourly rain share is computed and tested but not shown (nothing on the page needed it without clutter).
- Added places' names are English and Arabic only (the nine Beta languages show the English name, as the weather's
  strings are English and Arabic only).
- No drag-to-reorder: up and down buttons (simpler, and accessible).
- The map card is not on added places' pages (see above); opening the map at an added place would need the map's radar
  choice to follow the place shown, which the brief keeps on the prayer place.

## Owner decisions

1. **Prayer times on other places' pages.** Built: an added place's hours show that place's own prayer times, worked out
   as Minhad would there with your settings, with a line saying your own times and alerts do not change. The other
   honest choice is to show no prayers on other places' pages. Which do you prefer?
2. **The ten-place limit** (the prayer place and nine): fine, or fewer/more?
