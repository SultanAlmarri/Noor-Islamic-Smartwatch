# 0.36: official weather warnings and official forecasts (branch `plan/036-warn`)

Built 9 December 2026 on the owner's PC. The weather page now shows, at its top, the warnings the national weather
service of the prayer place's country has issued, in the agency's own words; and, beside the days, the national
service's own forecast through WMO's World Weather Information Service (WWIS) where a WWIS city is close.

## Sources (each checked live on 9 December 2026, User-Agent `Minhad/0.36 (minhad.app@gmail.com)`)

| Country | Feed (what the phone asks) | Licence / terms (as read) | Credit shown | Limits and notes | Used |
|---|---|---|---|---|---|
| Saudi Arabia | NCM CAP RSS `https://www.ncm.gov.sa/en/cap-alerts` and `/ar/cap-alerts`; each item a CAP file `https://www.ncm.gov.sa/cap/{en,ar}/alerts/{id}.xml` | In the feed: "Copyright (c) 2026, NCM. Licensed under Creative Commons BY 4.0" | "National Center for Meteorology, Saudi Arabia (CC BY 4.0)" | Keyless. 14 items on the day, each CAP about 19 kB with polygons. English and Arabic share ids. Listed in the WMO Register of Alerting Authorities. | Yes |
| Kuwait | `https://www.met.gov.kw/rss_eng/kuwait_cap.xml` → `https://www.met.gov.kw/XML/cap.xml` | In the feed: `<copyright>public domain</copyright>` | "Meteorological Department, State of Kuwait" | One CAP message carries English and Arabic `info` blocks. The CAP URL is fixed and reused (the item guid changes), so the phone keys its copy by guid. `rss_arb` does not exist (404). | Yes |
| Qatar | `https://cap-sources.s3.amazonaws.com/qa-caa-{en,ar}/rss.xml` (WMO alert-hub mirror) | "public domain" in the feed | "Qatar Meteorology Department, Civil Aviation Authority" | English and Arabic are separate messages with separate ids. | Yes |
| Bahrain | `https://cap-sources.s3.amazonaws.com/bh-meteo-{en,ar}/rss.xml` | "public domain" | "Meteorological Directorate, Kingdom of Bahrain" | As Qatar. Live (warning of 8 December). | Yes |
| Oman | `https://cap-sources.s3.amazonaws.com/om-met-{en,ar}/rss.xml` | "public domain" | "Directorate General of Meteorology, Sultanate of Oman" | **Dormant**: English last built 26 Oct 2023, Arabic 12 Feb 2024, no items. Shown as "No data" (never "no warnings") with a link to `met.caa.gov.om`. | Yes (honestly "No data") |
| Jordan | `https://cap-sources.s3.amazonaws.com/jo-meteo-{en,ar}/rss.xml` | "public domain" | "Jordan Meteorological Department" | Live (Arabic built 9 Dec 2026, 8 items; English 7 Dec, 6 items). Added after checking the other Register mirrors (below). | Yes |
| USA (+PR, VI, GU, AS, MP) | `https://api.weather.gov/alerts/active?point={lat},{lon}` (0.01°) | NWS API page: "intended to be open data, free to use for any purpose"; US Government work; asks for a User-Agent with contact | "US National Weather Service (NOAA)" | Rate limit not public, "generous"; direct clients "not likely" to reach it. Point is sent (rounded to ~1 km): the NWS matches its own zones. | Yes |
| Canada | `https://api.weather.gc.ca/collections/weather-alerts/items?f=json&limit=100&bbox=…` (a ~20 km box around the place rounded to 0.05°) | ECCC Data Servers End-use Licence v2.1.1 (August 2026): worldwide, royalty-free, commercial use allowed; "In the case of weather alerts ... no alteration of the content or intent of the alert"; attribution "Data Source: Environment and Climate Change Canada" | "Data Source: Environment and Climate Change Canada" | English and French only (Arabic app shows English, and says so). No CAP severity: warning → severe, watch/advisory → moderate, statement → minor; ECCC's own risk colour wins where given. | Yes |
| UAE | none | No CAP feed in the WMO Register; no API or reuse terms found | — | The page links to NCM's warnings map `https://www.ncm.gov.ae/maps-warnings?lang=en` (`?lang=ar` in Arabic); checked in a browser: "National Center of Meteorology - Warnings". Its contents are not read (no scraping). | Link only |
| Europe | MeteoAlarm Atom feeds `https://feeds.meteoalarm.org/feeds/meteoalarm-legacy-atom-{country}` | Terms (read in full, last updated 15/03/2024): CC BY 4.0-equivalent **with conditions**: the national service named, time of issue shown, a link to www.meteoalarm.org, the disclaimer text, and real-time redistribution ("on average less than five minutes and never longer than ten minutes") | — | **Allowed for apps, not built this round**: a whole-country feed per refresh (Germany's is about 5 MB), areas given as EMMA_ID codes without shapes (matching needs MeteoAlarm's area geometry), and the real-time rule rules out caching. See "Not done". | No (allowed; later) |
| Worldwide | WMO SWIC `https://severeweather.wmo.int/v2/json/wmo_all.json` | Notes to User: "free for re-use by media or other websites"; not a documented API; 1.2 MB per fetch | — | **Rejected**: terms name media and websites, not apps; the JSON is the site's own, undocumented; 1.2 MB per phone per refresh. Its note ("If no warning is found ... it may be due to other reasons") supports the "No data, never no warnings" rule. | No |
| Gulf forecasts | WWIS `https://worldweather.wmo.int/en/json/{id}_en.json`, Arabic `https://worldweather.wmo.int/ar/json/{id}_ar.xml` (documented on the Arabic data guide; JSON inside) | Data guide (English and Arabic): "Acknowledgement must be given to the WMO World Weather Information Service ... as the source of information"; "must be reproduced accurately". No licence, no rate limit stated. Run for WMO by the Hong Kong Observatory. | "WMO World Weather Information Service / {the service, as WWIS names it}" | `Cache-Control: max-age=300`. 62 Gulf cities read once (2 s apart) for their positions; 24 had forecast days and are in the app (UAE 3, Saudi 17, Qatar 3, Bahrain 1; Kuwait's and Oman's cities had none). | Yes |

## How it works

- `app/src/main/java/com/noor/app/weather/OfficialWarnings.kt`
  - `OfficialWarnings.sourceFor(countryCode)` picks the source by the prayer place's country (`ResolvedPlace.countryCode`,
    else the nearest offline city's). Each source's data are shown only in its country.
  - National CAP feeds (SA, KW, QA, BH, OM, JO): the RSS is fetched; each item from the last 14 days (at most 40) is fetched
    once and kept on the phone (`files/weather/warnings/cap/<source>/`), since a CAP message never changes; copies
    no longer listed are deleted. `Cap.inForce` keeps messages that are `Actual`, `Public`, not `Cancel`, not replaced
    by another message's `references`, and not past `expires`. The info block in the app's language is used (Arabic
    when the app is in Arabic and the feed has it).
  - Area: `Areas.covers` tests the place's point against each polygon or circle (ray casting; within 1 km of an edge
    counts, since the point is the town's). A warning without a shape is kept only when its area words name the
    place, its city or its country (letter forms and case folded). Those in force elsewhere in the country are counted
    ("Warnings in force elsewhere in Saudi Arabia: 5").
  - US and Canada: the services match the place themselves; a shape of the warning's own is checked again on the phone.
  - `OfficialWarnings.status(...)`: `IN_FORCE`, `NONE_IN_FORCE` (only when the feed answered within the last 60
    minutes, whole, and was updated within 45 days), `NO_DATA` (otherwise), `LINK_ONLY` (UAE), `NO_SOURCE` (nothing shown).
  - Refresh: the page asks every minute; `refresh()` goes to the network at most every 15 minutes (5 after a failure).
    State is kept in `files/weather/warnings/state.json`. Turning Real weather off deletes it (`OfficialWarnings.clear`).
  - **For the coordinator:** `suspend fun OfficialWarnings.newSinceLastCheck(context: Context): List<OfficialWarning>`
    refreshes (if the Real weather switch is on; reads the settings and the place itself) and returns the warnings in
    force at the prayer place that it has not returned before; each is returned once (ids remembered 7 days). Glue it
    onto the background worker and post a notification per warning (headline/event, area, `until`, the source's
    credit). It returns an empty list when the switch is off or the country has no feed.
- `app/src/main/java/com/noor/app/weather/OfficialForecast.kt`: `OfficialForecasts.nearest` (within 50 km, same
  country) and `load` (cached 3 hours in `files/weather/wwis/`); `OfficialForecast.parse` keeps WWIS's words and
  numbers as given (°F from WWIS's own °F values, never converted by Minhad).
- `app/src/main/java/com/noor/app/ui/weather/OfficialCards.kt`: `OfficialWarningsCard` (top of the page: warnings in
  force in a card tinted by the most severe, each row a coloured bar, the event, the agency's headline, the area, the
  valid times, the credit and "checked" time; a tap opens the whole text, description and instruction, the issue time,
  "Shown exactly as issued" and a link to the agency's page) and `OfficialForecastCard` (after the days).
  Severity colours: ISO 22324 / WMO red, orange, yellow, cyan, softened.

## Hooks in shared files

- `ui/weather/WeatherPage.kt`, `WeatherCards`: `OfficialWarningsCard(units, r.zone)` before `Urgent(...)`, and
  `OfficialForecastCard(units, r.zone)` after `DaysCard(...)` (two lines, each marked `0.36 official`).
- `ui/settings/SettingsViewModel.kt`, `setRealWeather`: on off, `OfficialWarnings.clear(app)` and
  `OfficialForecasts.clear(app)` (one marked line).
- `res/values/strings.xml`, `res/values-ar/strings.xml`: one block at the end (`wxw_*`, `wxo_*`).
- `docs/PRIVACY.md`: the warnings and the official forecast under item 4, in English and Arabic.

## Tested (exact)

Run on the owner's PC, 9 December 2026 (`tools/pc/gradle.sh w036-warn ... :app:testDebugUnitTest --tests ...`, which
also compiles the app's Kotlin): **21 tests in 6 classes, 0 failures, 0 errors.**

- `OfficialWarningsCapTest` (plain JUnit, 11 tests) on the real saved feeds in `app/src/test/resources/weather/warnings/`:
  NCM's RSS in English and Arabic (14 items, same ids); NCM's CAP message in both languages (event, headline,
  description, severity, sent/onset/expiry, both areas, sender, link); Kuwait's two-language message; Qatar's and
  Bahrain's `cap:`-prefixed messages; Oman's empty, 2023 feed; area matching by polygon (Riyadh and Diriyah in,
  Jeddah and Al Kharj out; Kuwait City, Doha and Manama in; Dubai not in Qatar's), the 1 km edge and a circle; the
  words-only fallback (English, Arabic letter forms, a too-short name); cancelled, replaced, exercise and expired
  messages dropped; whole-feed reports (Riyadh in force; Jeddah none here and 1 elsewhere; a missing message makes
  "No data", never "none"; Kuwait on 9 Dec "none in force"; Oman stale so "No data"); "none in force" only within 60
  minutes of an answer, for the same place and language; the UAE link, a country without a source, Israel without
  one; new warnings returned once, the most severe first.
- `NwsEcccWarningsTest` (Robolectric, 1 test): NWS Alaska's 8 alerts (fields, event end apart from message expiry,
  kept although shapeless), NWS's empty answer; ECCC's statement (severity, area, end, polygon: Antigonish in,
  Halifax out, dropped after its message expired).
- `WarningsKeptTest` (Robolectric, 1 test): the kept report reads back exactly.
- `OfficialForecastTest` (Robolectric, 1 test): WWIS Dubai in English and Arabic as given; past days dropped; city
  choice (Dubai Marina to Dubai, Makkah, Al Ain none within 50 km, Doha only when the place is in Qatar).
- Also run, unchanged and passing: `NumeralsInStringsTest` (no Arabic-Indic digits in the new Arabic strings) and
  `ForecastTest` (6 tests).

**Not tested**: no device or emulator run (the cards' look, the sheet, the links opening, RTL layout); no release build
or lint; the live network code paths (`refresh`, `newSinceLastCheck`, `OfficialForecasts.load`) only compiled, not
run (the feeds themselves were fetched live with curl, as above); the full app test suite was not run.

## Not done, and why

- **Not run on a phone or emulator.** The cards are compiled and their logic unit-tested; how they look on a device
  was not seen (the coordinator does device checks).
- **MeteoAlarm (Europe)**: its terms allow apps with conditions (above). Needs: per-region filtering (EMMA_ID shapes),
  the 5-minute real-time rule (fetch on every page open, no cache), the disclaimer text and a link to meteoalarm.org.
- **Other WMO Register feeds**: checked 9 December 2026 on the alert-hub mirror, all "public domain" but dormant, so
  not added (they would only ever say "No data"): Iraq (last built Dec 2023), Egypt (Aug 2026), Yemen (Mar 2026), Libya
  (Mar 2025), Tunisia (Dec 2018). Not checked: Algeria, Sudan, much of Africa and Asia;
  the same CAP-RSS machinery would serve them (one line each in `SOURCES`) once their liveness and terms are checked.
- **WWIS outside the Gulf**: 2,000+ cities; their positions need one read each (a build-time tool, at a polite pace).
- **Notifications**: the function exists; the background worker and the notification are the coordinator's.
