# Weather apps landscape (top commercial apps + serverless open-source apps): features and data sources

Research date: 9 December 2026. Context: Minhad (free, no ads, optional tip; Android + Wear OS) plans a built-in weather app with no server, where every request goes from the phone to a free data source. Abbreviations: F = forecast, C = current, N = nowcast/minutely, Al = alerts, AQ = air quality, P = pollen, Nm = normals, S = place search, A = address lookup (reverse geocoding).

---

## 1. What is the full list of features a "top tier" weather app has in 2026? (feature checklist)

### Takeaway
A top-tier 2026 app goes well beyond forecasts. It has current, hourly and 10-15-day forecasts, next-hour rain (with notifications), radar and future radar, severe alerts (now including alerts for places you are likely to travel to), air quality and pollen, UV, sun and moon, averages and "compared to yesterday", AI or text daily summaries, customizable layouts, many widget sizes, Live Activities or lock screen, and a watch app. Paid leaders (CARROT, Windy, TWC) add multi-model or ensemble forecasts, lightning, wildfire/smoke, tides and marine, and personal weather station data.

### Cited Findings

**Apple Weather (WeatherKit), iOS 17 to iOS 27**
- 10-day forecast in most countries. Severe weather information in Australia, Brazil, Canada, Hong Kong, India, Japan, Mexico, New Zealand, Thailand, US and most of Europe (QWeather in mainland China). Next-hour precipitation forecasts and notifications only in Australia, Ireland, Japan, UK and US. Air quality (BreezoMeter) in about 19 countries. Temperature, wind and 12-hour precipitation maps in most countries. Next-hour precipitation maps only in AU/IE/JP/UK/US. Page published 10 June 2026 — [Apple Support 105038](https://support.apple.com/en-gb/105038)
- iOS 17 added daily comparisons (UV, humidity, feels-like, visibility) versus yesterday, a previous-day option on the 10-day forecast, monthly averages and average precipitation, and a moon module (phase, illumination, moonrise and moonset, days to next full moon, calendar and a slider of about 90 days). Visibility and pressure got detail panels, with per-metric units — [MacRumors iOS 17 Weather guide](https://www.macrumors.com/guide/ios-17-weather-app/)
- iOS 18 merged the Feels Like detail into "Actual / Feels Like" tabs within Conditions — [Gadget Hacks](https://ios.gadgethacks.com/how-to/apples-weather-app-just-got-13-new-features-and-changes-latest-iphone-software-update-0385607/) (secondary)
- iOS 26 (June 2025 announcement, fall 2025 release) added severe-weather alerts for predicted destinations, using on-device Significant Locations, plus widgets for those destinations — [MacRumors, 10 Jun 2025](https://www.macrumors.com/2025/06/10/ios-26-severe-weather-predicted-destinations/); [MacTrast](https://www.mactrast.com/2025/06/ios-26-watchos-26-brings-severe-weather-alerts-and-widgets-for-locations-you-may-visit/)
- iOS 27 (article 23 Jun 2026, launch planned Sept 2026) added a "Highlights" section at the top, Conditions toggles (temperature, precipitation, wind) that also re-render the 10-day view, an extra-large Home Screen widget, and "no new AI features" — [MacRumors iOS 27 Weather guide](https://www.macrumors.com/guide/ios-27-weather/)

**Google Weather (Pixel app and Search)**
- Pixel Weather has a 10-day forecast and an hourly block, AQI, humidity, precipitation, wind, pressure, visibility, and pollen (FR, DE, IT, JP, UK, US). It has a 6-hour precipitation map with a timeline (US, UK, most of the EU, plus partial Canada and Japan), an AI "Weather Brief" summary (Pixel 8 and later, hidden during severe alerts), extreme-weather alerts at the top, and Gemini "personal weather insights" from Calendar and Gmail (Pixel 10, US and JP). It also has AI-suggested locations, rearrangeable blocks, precipitation notifications, and "immersive weather vibrations", which are animated backgrounds with haptics. Undated page, ©2026 — [Google Pixel Help](https://support.google.com/pixelphone/answer/15266029?hl=en)
- Search weather redesign (29 Nov 2025): the hourly forecast sits above the mascot card, a 10-day carousel drives the hourly view, and expandable precipitation, wind, humidity and air quality rows sit below — [9to5Google, 29 Nov 2025](https://9to5google.com/2025/11/29/google-weather-android-app/)

**Samsung Weather (One UI 7/8)**
- One UI 7 added a "Life forecast" for activities such as camping, cycling, running and golf, and gradient backgrounds that change with conditions. One UI 8 added more realistic animated backgrounds and 3D avatars dressed for the forecast (leak-based reporting) — [Android Central](https://www.androidcentral.com/apps-software/android-os/samsungs-one-ui-8-leak-reveals-enhanced-weather-app-with-upgraded-animations); [SamMobile, Apr 2025](https://www.sammobile.com/news/one-ui-7-weather-app-improvements/)
- The pollen index disappeared after One UI 8.0 and was restored. Tapping it opens a Weather Channel page — [SamMobile, 3 Dec 2025](https://www.sammobile.com/news/pollen-tracking-is-back-in-samsung-weather-no-need-for-one-ui-8-5/)

**AccuWeather**
- The August 2025 redesign is built around MinuteCast (precipitation minute by minute for the next 4 hours, with start and end times), RealFeel and RealFeel Shade (feels-like using sun intensity, wind, humidity and air density), and an hour-by-hour air quality view. Some users complained that hourly graphs were removed. Premium stopped selling to new buyers on 2 Sept 2025 — [AccuWeather press release](https://www.accuweather.com/en/press/accuweather-launches-improved-app-with-over-50-new-and-enhanced-features/1809373); [App Store listing](https://apps.apple.com/app/id300048137); [AccuWeather support FAQ](https://support.accuweather.com/)

**The Weather Channel**
- The free app has 24-hour future radar, and Premium has 72-hour future radar. Premium adds a 30-mile lightning detection layer. The app tracks UV, pollen and humidity, and has allergy and flu forecasts. Premium is about US$29.99 a year. The separate Storm Radar app has 6-hour global future radar and 100-mile lightning — [Weather Company blog](https://www.weathercompany.com/blog/make-your-weather-app-work-harder-for-you/); [TWC App Store](https://apps.apple.com/us/app/the-weather-channel-radar/id295646461); [Storm Radar App Store](https://apps.apple.com/us/app/id1216396545)

**CARROT Weather (the most feature-dense paid app; App Store version history read 9 Dec 2026)**
- Features: weather alerts; precipitation, lightning and storm-cell notifications; custom data-point notifications, including barometric pressure changes; next-hour radar, individual radar stations and "super-res" radar; air quality and smoke maps; a wildfire layer; tide charts. Also an Almanac or daily weather record, Year in Review, historical data import, "high scores" and a History section. A Trip Planner and a Multi-Model (ensemble) Forecast (Ultra), Storm Prediction Center outlooks, NWS area forecast discussions, and European pollen (Aug 2026). Plus an AI Layout Assistant, Highlights and Activities sections, Lock and Home Screen widgets, Live Activities, Apple Watch complications, CarPlay, AR mode and a "Show both °F and °C" toggle. It has compared yesterday's temperature since v6.0 (May 2024) — [CARROT App Store](https://apps.apple.com/us/app/carrot-weather-alerts-radar/id961390574)
- Tiers: Premium Mini, Premium (about $4.99/mo or $19.99/yr) and Premium Ultra (prices of $7.99 to $39.99 listed) — [CARROT App Store](https://apps.apple.com/us/app/carrot-weather-alerts-radar/id961390574)

**Windy.com**
- Users can choose between models: meteoblue AI, ECMWF, GFS (NOAA) and ICON (DWD) globally, plus regional models such as HRRR, NAM, ICON-D2 and AROME. A "Compare" feature shows models side by side. Layers include wind, temperature, precipitation, clouds and humidity, plus webcams. Premium adds 1-hour time steps and AROME updates 8 times a day, and users complain that the 10-day forecast and radar history beyond 1 hour are now paywalled — [Windy App Store](https://apps.apple.com/gb/app/windy-com/id1161387262); [Windy Community](https://community.windy.com/topic/26304/understanding-the-compare-forecast-feature-in-windy-com)

**Yr (MET Norway and NRK)**
- Forecasts come from MET Norway. The "live precipitation forecast" (nowcast) covers the next 90 minutes from radar, is updated every 5 minutes, and is available for most Nordic locations. Outside Scandinavia, forecasts are automatic — [Yr help](https://hjelp.yr.no/hc/en-us/articles/209295525); [Yr App Store](https://apps.apple.com/us/app/-/id490989206)

**Ventusky / Zoom Earth**
- Ventusky has map layers from many models (GFS, HRRR, NAM, NBM, RTOFS from NOAA; ICON, ICON-EU, ICON-D2 from DWD; ECMWF), GOES and METEOSAT satellite, and radar per country — [Ventusky sources](https://www.ventusky.com/sources)
- Zoom Earth uses national radar sources such as DWD, Météo-France, SMHI and NOAA MRMS — [Zoom Earth radar sources](https://zoom.earth/legal/radar/)

**Open-source baseline (features the free apps already ship)**
- QuickWeather has fullscreen radar, current conditions (temperature, precipitation, wind, humidity, pressure, dew point), graphs, notifications for current weather and alerts, 48-hour hourly, a 7-day forecast and daily UV — [QuickWeather GitHub](https://github.com/TylerWilliamson/QuickWeather)
- Rain (Flutter, MIT) has current, hourly and 12-day forecasts, an offline cache, European/US AQI with pollutant breakdown, an OSM map, scheduled forecast notifications, a persistent status tile, three widget sizes, Material You and 38 languages — [Rain GitHub](https://github.com/darkmoonight/Rain)

**Consolidated checklist.** Y = confirmed by the cited source above; Y* = partial or regional; ? = not verified in this research. Columns: Apple / Google Pixel / Samsung / AccuWeather / TWC / CARROT / Windy / Yr / Breezy (OSS).

| Feature | Apple | Pixel | Samsung | Accu | TWC | CARROT | Windy | Yr | Breezy |
|---|---|---|---|---|---|---|---|---|---|
| Current conditions, hourly, daily | Y (10-day) | Y (10-day) | Y | Y | Y | Y | Y | Y | Y |
| Feels-like (incl. sun/shade variant) | Y | ? | ? | Y (RealFeel + Shade) | ? | ? | ? | ? | ? |
| Next-hour / minutely rain + notification | Y* (5 countries) | Y* (6-h map, notifications) | ? | Y (MinuteCast 4 h) | ? | Y | ? | Y* (90 min, Nordics) | Y* (source-dependent N) |
| Radar / future radar | Y* (next-hour map in 5 countries) | Y* (6-h precipitation map) | ? | ? | Y (24 h; 72 h Premium) | Y (super-res, stations) | Y (Premium history) | Y* | ? (not documented) |
| Temperature / wind / AQ map layers | Y | ? | ? | ? | ? | Y (+smoke, wildfire) | Y (40+ layers in API) | ? | ? |
| Severe alerts | Y* (national services) | Y | ? | ? | ? | Y | ? | ? | Y (many sources) |
| Alerts for predicted destinations | Y (iOS 26) | Y (Gemini event insights, Pixel 10) | ? | ? | ? | Y (Trip Planner) | ? | ? | ? |
| Air quality | Y* | Y | ? | Y (hourly AQ) | ? | Y (+PurpleAir) | ? | ? | Y |
| Pollen | ? | Y* (6 countries) | Y (restored Dec 2025) | ? | Y | Y (EU) | ? | ? | Y* |
| UV, humidity, pressure, visibility, dew point | Y | Y | Y | ? | Y (UV) | Y | ? | ? | ? |
| Averages / normals, history | Y (monthly averages) | ? | ? | ? | ? | Y (Almanac, history) | ? | ? | Y (normals) |
| Compared to yesterday | Y | ? | ? | ? | ? | Y | ? | ? | ? |
| Moon module | Y | ? | ? | ? | ? | ? | ? | ? | ? |
| AI / text daily summary | ? (iOS 27 Highlights; no AI) | Y (Weather Brief) | ? | ? | ? | Y (chatbot, layout AI) | ? | ? | ? |
| Activity / life indices | ? | ? | Y (Life forecast) | Y* (Health & Activities, unverified) | Y (allergy/flu) | Y (Activities) | ? | ? | ? |
| Lightning | ? | ? | ? | ? | Y (Premium) | Y (Ultra) | ? | ? | ? |
| Multi-model / user picks model or source | N | N | N | N | N | Y | Y | N | Y (per-feature sources) |
| Tides / marine | ? | ? | ? | ? | ? | Y (tides) | ? | ? | ? |
| Widgets (incl. XL), Live Activities, watch | Y (XL in iOS 27) | ? | ? | ? | ? | Y | ? | ? | ? |
| Animated / immersive backgrounds | ? | Y (haptics) | Y (3D avatars) | ? | ? | ? | ? | ? | ? |

### Inferences
- The parity target for Minhad is roughly Apple's iOS 17-27 module set: averages, moon, compared-to-yesterday, conditions toggles, Highlights and next-hour rain. On top of that come Pixel's AI or text summary and pollen, plus CARROT-style power features (multi-source choice, custom notifications such as pressure drops, and an almanac or history). Ventusky and Windy set the bar for map layers.
- Apple's own next-hour rain and air quality are absent in most of the Middle East (next-hour rain covers only AU/IE/JP/UK/US, and AQ about 19 countries). A free app using worldwide model data (for example Open-Meteo minutely or AQ) could beat Apple in the Gulf on coverage, though not necessarily on accuracy.
- "Compared to yesterday", averages and the moon module are cheap to replicate from free historical or climate APIs and astronomy formulas. They are high-visibility, low-cost parity wins. This is an inference; the sources were not checked for API availability in this note.

### Gaps
- I did not verify feature lists for Clime, MyRadar, Today Weather, Overdrop or Weawow beyond data-source claims, or the marine and aviation features of any app.
- I found no official Samsung changelog; the One UI 8 details are leak or press based. Whether Apple shows pollen was not confirmed.
- I did not find Apple's official list of "2026 additions" beyond the iOS 27 guide, or whether Apple added marine or tide features (the WeatherKit attribution search snippet mentioned "Marine Data – Tidetech", but the fetched attribution page did not list it).

---

## 2. Which data providers do the top apps use? (source map: commercial)

### Takeaway
The big platforms run their own model blends: Apple uses its own models plus national services, and Google uses WeatherNext 2 from DeepMind. Samsung relies on The Weather Channel. Power apps (CARROT, Weawow, Overdrop, Today Weather, Hello Weather) let users pick among commercial APIs. Map apps (Windy, Ventusky, Zoom Earth) display raw national-model and national-radar output.

### Cited Findings
- **Apple WeatherKit attribution:** models from NOAA/NWS, Environment and Climate Change Canada, DWD, Met Office/ECMWF, JMA and Météo-France. Station data from NOAA and JMA. Radar from NOAA and the Met Office. Severe alerts from NWS, ECCC, Servicio Meteorológico Nacional (Mexico) and EUMETNET-Meteoalarm — [WeatherKit Data Sources](https://developer.apple.com/weatherkit/data-source-attribution/)
- **Apple support page:** air quality and AQ maps come from BreezoMeter (QWeather in China). Temperature, precipitation and wind map data is from "Apple Weather" unless stated otherwise — [Apple Support 105038, 10 Jun 2026](https://support.apple.com/en-gb/105038)
- The Weather Channel supplied the iOS app's data from iOS 8 to iOS 15, and Apple has used its own forecast data since iOS 16 — [Wikipedia: Weather (Apple)](https://www.wikipedia.org/wiki/WeatherKit) (secondary)
- **Google:** WeatherNext 2 (Google DeepMind and Google Research, announced 17 Nov 2025) powers Search, Gemini, Pixel Weather and the Google Maps Platform Weather API. It is 8x faster, has up to 1-hour resolution and leads of 0-15 days — [Google blog, 17 Nov 2025](https://blog.google/technology/google-deepmind/weathernext-2/); [9to5Google](https://9to5google.com/2025/11/17/google-weathernext-2/). The Pixel help page references "Google nowcasting" for the precipitation map — [Pixel Help](https://support.google.com/pixelphone/answer/15266029?hl=en)
- **Samsung:** detail taps for UV, AQI and humidity open The Weather Channel pages, and pollen links to TWC — [SamMobile Dec 2025](https://www.sammobile.com/news/pollen-tracking-is-back-in-samsung-weather-no-need-for-one-ui-8-5/). A Korean community user claims that from One UI 8 the app is still TWC but appears to pull from the Korea Meteorological Administration (user claim, unverified) — [Samsung Community KR](https://r1.community.samsung.com/t5/%EA%B0%A4%EB%9F%AD%EC%8B%9C-s/%EB%82%A0%EC%94%A8-%EC%A0%95%EB%B3%B4%EA%B0%80-%EC%9E%98-%EC%95%88%EB%A7%9E%EB%84%A4%EC%9A%94/m-p/34656754/highlight/true)
- **CARROT (2026):** users pick among Foreca, The Weather Channel (added v6.4, Feb 2026), AccuWeather and Apple Weather. Extras include NOAA regional data, SPC outlooks, NWS discussions, Weather Underground stations, Netatmo and Tempest personal stations, and PurpleAir AQ — [CARROT App Store](https://apps.apple.com/us/app/carrot-weather-alerts-radar/id961390574). CARROT's own support page is outdated: it still lists Dark Sky as default plus ClimaCell, MeteoGroup, AerisWeather, Environment Canada, WillyWeather (AU, BoM), WeatherFlow, Netatmo and PWSweather. It also says sources "may be removed... due to significant pricing changes, low usage, or changes to the source's terms of service." — [CARROT support](https://support.meetcarrot.com/weather/datasources-mobile.html)
- **Windy:** offers meteoblue AI, ECMWF, GFS, ICON and regional models — [Windy App Store](https://apps.apple.com/gb/app/windy-com/id1161387262)
- **Ventusky:** GFS, HRRR, NAM, NBM, RTOFS and STOFS from NOAA; ICON, ICON-EU and ICON-D2 from DWD; ECMWF; GOES satellite (NOAA CIRA); METEOSAT (EUMETSAT). Radar per country, with the world layer from EUMETSAT and RainViewer — [Ventusky sources](https://www.ventusky.com/sources)
- **Weawow (free, donation-supported):** user-switchable among MET Norway, Apple Weather, Weatherbit, World Weather Online, OpenWeatherMap, NWS, DWD, AEMET and Météo-France. AccuWeather and Foreca are unlocked by donation — [Weawow App Store](https://apps.apple.com/gb/app/id1209810737?l=en-gb)
- **Today Weather:** claims more than 10 sources, including Foreca, Weatherbit and OpenWeatherMap; listings variously say "UK Met Office" or "NOAA/NWS" — [Today Weather App Store](https://apps.apple.com/us/app/-/id1214962662)
- **Overdrop:** reportedly Apple Weather, Visual Crossing, Weatherbit and Foreca, with the user choosing the provider — [Overdrop App Store](https://apps.apple.com/app/overdrop-weather-widgets/id1459855011); [AlternativeTo](https://alternativeto.net/software/overdrop/?p=2) (secondary)
- **Hello Weather:** AccuWeather, CustomWeather, Foreca, OpenWeather, Pirate Weather, The Weather Company, Tomorrow.io, Visual Crossing, Weatherbit and Xweather — [Hello Weather App Store](https://apps.apple.com/ca/app/id978393692)
- **Yr:** MET Norway's own forecast and radar nowcast — [Yr help](https://hjelp.yr.no/hc/en-us/articles/209295525)

### Inferences
- "Let the user choose the source" is a recognized premium pattern (CARROT, Weawow, Overdrop, Hello Weather, Breezy). Offering it free would surpass Apple and Samsung, which offer no source choice.
- Apple's model inputs (GFS/NOAA, ICON/DWD, ECMWF, Météo-France, JMA, GEM/ECCC) are largely the same models Open-Meteo redistributes for free, so a well-blended Open-Meteo forecast is built on the same raw inputs. This is an inference; Apple's blending and post-processing are proprietary.

### Gaps
- MyRadar and Clime data sources: no results found.
- Whether Weawow calls providers directly from the device or through its own server is not documented. AlternativeTo says Weawow is proprietary, while a Gizmodo download page calls it open-source; this was not resolved.

---

## 3. Which free sources power the serverless open-source apps, by country? (proven list)

### Takeaway
Breezy Weather is the reference implementation. Its free, keyless worldwide backbone is **Open-Meteo** (F, C, AQ, P, S), **WMO Severe Weather** (alerts), **NCEI** (normals), **Nominatim** or the Android Geocoder (address lookup) and the **FOSS Public Alert Server** (alerts, experimental). On top of these it adds about 40 keyless national services. Smaller apps (Bura, Rain, QuickWeather) mostly use Open-Meteo alone, with no key. Sources that need a key (Pirate Weather, AEMET, CWA, Met Office, GeoNames, Infoplaza, OpenWeather One Call 3.0) use bring-your-own-key.

### Cited Findings

**Breezy Weather: worldwide sources** (docs/SOURCES.md, fetched 9 Dec 2026) — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- Open-Meteo: F, C, AQ, P, S. Free and open source, no key. The detail table also shows nowcast; the summary and detail tables are inconsistent.
- AccuWeather: F, C, AQ, P, N, Al, Nm, S, A. Key bundled, user may use their own (but see section 4: AccuWeather ended free API access in 2025).
- OpenWeather: F, C, AQ. Key bundled and "often rate-limited", user may use their own. It must use the regular free API, not One Call.
- Pirate Weather: F, C, N, Al. User key required. It replaced Dark Sky, which shut down 31 Mar 2023.
- Infoplaza (added v6.2.0, May 2026): F, C, N. User key.
- WMO Severe Weather: Al, keyless. FOSS Public Alert Server: Al, keyless, early testing. NCEI: Nm, keyless, saved locations only.
- Nominatim: A, keyless. Android Geocoder: A, needs Play Services or a backend. GeoNames: S, user key.

**Breezy Weather: national sources** (keyless unless noted) — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- Americas: NWS for the US and territories (F, C, Al, A; normals via NCEI); ECCC for Canada (F, C, Al, Nm, A).
- Europe:
  - Bright Sky / DWD for Germany (F, C, N, Al)
  - Météo-France for France and overseas (F, C, N, Al, Nm, A)
  - MET Norway for Norway (F, N, AQ, Al) and Svalbard (F, Al)
  - SMHI for Sweden (F)
  - DMI for Denmark, Faroe Islands and Greenland (F, Al, A)
  - FMI for Finland (F, C, AQ, Al, Nm)
  - KNMI for the Netherlands (F, Al, Nm)
  - GeoSphere for Austria (F, AQ, N, Al)
  - IPMA for Portugal (F, Al, A)
  - AEMET for Spain (F, C, Nm; key)
  - Meteo AM for Italy (F, C, A)
  - MeteoLux for Luxembourg (F, C, Al, A)
  - Met Éireann for Ireland (F, Al, A)
  - Met Office for the UK (F, A; key, free Global Spot)
  - Veðurstofa Íslands for Iceland (F, C, Al, A)
  - Estonia (Ilmateenistus F, A; EKUK AQ), LVĢMC for Latvia (F, C, AQ, A), LHMT for Lithuania (F, C, Al, A)
  - MGM for Türkiye (F, C, Al, Nm, A)
  - Cyprus Department of Meteorology (C)
  - French regional Atmo agencies (AQ), Atmo France (P), Recosanté (P, since removed)
- Asia:
  - JMA for Japan (F, C, Al, Nm, A)
  - China: Beijing Met Service, ColorfulClouds and CNEMC (F, C, AQ, N, Al, A)
  - HKO and EPD for Hong Kong (F, C, Al, Nm, A; AQ)
  - SMG for Macao (F, C, AQ, Al, Nm)
  - CWA for Taiwan (key), plus NCDR (Al) and NLSC (A)
  - IMD for India (F), BMD for Bangladesh (F, A)
  - BMKG for Indonesia (F, C, AQ, Al, A)
  - PAGASA for the Philippines (F, C)
  - NAMEM for Mongolia (F, C, AQ, Nm, A)
  - IMS for Israel (F, C, Al, A)
- Africa: ClimWeb (WMO) gives alerts for 17 countries (Benin, Burkina Faso, Burundi, Chad, DR Congo, Ethiopia, Gambia, Ghana, Guinea-Bissau, Malawi, Mali, Niger, Seychelles, South Sudan, Sudan, Togo, Zimbabwe), and normals for 6 of them.
- No national source is listed for any Gulf state (UAE, Saudi Arabia, Qatar, etc.). The Middle East is covered only by worldwide sources, plus IMS (Israel) and MGM (Türkiye).

**Breezy key handling and flavors**
- "Most sources have a small free quota shared by all app users." When the quota runs out, the fix is for the user to get their own key, so the limit applies only to them. "API access unauthorized" can mean the wrong product or plan — [Breezy HELP.md](https://github.com/breezy-weather/breezy-weather/blob/main/HELP.md)
- The Freenet flavor supports fewer sources (only free/libre network services). Since v6.0.9-beta, non-free services are named in source lists — [Breezy HELP.md](https://github.com/breezy-weather/breezy-weather/blob/main/HELP.md); [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md)
- BMKG "should now work without any API key or token" (v6.2.3, unreleased) — [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md)

**Other open-source apps**
- **Bura** (GPL-3.0, Compose): Open-Meteo for forecast and geocoding (CC BY 4.0), no key, offline use. Air quality, alerts and widgets are still on the roadmap. It is a "spiritual successor to Prognoza" — [Bura GitHub](https://github.com/davidtakac/bura)
- **Rain** (MIT, Flutter): Open-Meteo for weather, AQ and geocoding, plus OSM tiles. "Free APIs, no key required." Has gms and floss flavors — [Rain GitHub](https://github.com/darkmoonight/Rain)
- **QuickWeather:** Open-Meteo (no key) or OpenWeatherMap, where the user brings a One Call 3.0 "One Call by Call" key — [QuickWeather GitHub](https://github.com/TylerWilliamson/QuickWeather)
- **WeatherMaster** (GPL-3.0, Android, "inspired by Pixel weather"): Open-Meteo, MET Norway, NWS, SMHI, DWD, Météo-France, FMI, ECCC, BMKG, China, AccuWeather, Meteo AM, IPMA, WeatherAPI.com, Gismeteo, Met Office, AEMET, IMD, WMO SWIC, FOSS Public Alert Server, CWA, Pirate Weather, JMA, IMET, OpenWeather, MGM, KMI, MOENV and Meteofor. "Some sources need a free API key from the provider", entered by the user in Settings — [WeatherMaster GitHub](https://github.com/PranshulGG/WeatherMaster)
- **Forecastie:** OpenWeatherMap public API. v1.23 was added to F-Droid on 8 Dec 2025. IzzyOnDroid flags it with the "non-free network" anti-feature — [F-Droid](https://f-droid.org/en/packages/cz.martykan.forecastie/); [IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/apk/cz.martykan.forecastie?repo=main)
- **Geometric Weather** (Breezy's ancestor): the repo shows F-Droid, Google Play and "public" build variants (the public variant includes closed-source SDKs). The README does not list sources or key handling — [Geometric Weather GitHub](https://github.com/WangDaYeeeeee/GeometricWeather)

**Free-source terms relevant to a serverless app**
- **Open-Meteo:** free for non-commercial use. Commercial includes "apps that have subscriptions or display advertisements", but "voluntary donations, including contributions through a tip jar, are permitted." Limits are under 10,000 calls a day, 5,000 an hour and 600 a minute (300k a month), applied "per IP address and per application". Data is CC BY 4.0 — [Open-Meteo Terms](https://open-meteo.com/en/terms)
- **MET Norway (api.met.no):** requires an identifying User-Agent (fake or random strings are abuse) and under 20 requests a second per application. Coordinates must be truncated to 4 decimals (5+ returns 403). Clients must cache and honour Expires and If-Modified-Since, avoid on-the-hour bursts, avoid fetching while the app is unused, and poll at most every 10 minutes. Crucially: "Apps and browsers shouldn't call the API directly. Route traffic through your own backend proxy." Excess traffic gets 429, and circumvention can mean a permanent ban. Last revised 5 Nov 2026 — [MET Norway TOS](https://api.met.no/doc/TermsOfService)

### Inferences
- For Minhad (no ads, no subscriptions, tip only), Open-Meteo's terms explicitly fit: the tip jar is allowed. But the 10k/day limit is also counted "per application", so at scale a popular app could be throttled as a whole even though each phone has its own IP. The Nominatim incident (section 4) shows that per-application limits do get enforced against direct-from-device apps.
- MET Norway's TOS discourages exactly the serverless architecture Minhad plans. Breezy and WeatherMaster call it directly anyway, which is a compliance risk to flag. Using it as an optional, secondary source with strict caching and a proper User-Agent is the safer pattern.
- A proven keyless stack for the Gulf, based on what Breezy ships: Open-Meteo (F, C, minutely, AQ, pollen where available), WMO Severe Weather or FOSS Public Alert Server (alerts), NCEI or Open-Meteo climate (normals), and the Android Geocoder (A). Everything else needs a key or is country-locked.

### Gaps
- Clima and Tempest/WeatherFlow were not researched (no search results); Tempest is a personal-station API and is not a free public source.
- I did not verify whether WMO SWIC or FOSS Public Alert Server actually carries alerts for UAE, Saudi Arabia or Qatar (NCM).
- Open-Meteo pollen coverage (believed Europe-only, CAMS) was not verified in this research.
- I did not verify whether Breezy has radar maps; HELP.md does not mention them.

---

## 4. Which free sources have open-source apps lost, and why? (blocks, rate limits, terms changes)

### Takeaway
Losses are frequent and come from three causes:
- **Commercial providers ending free tiers:** HERE (Aug 2025), AccuWeather (Jul-Sep 2025), OpenWeather One Call 2.5 (June 2024) and Dark Sky (Mar 2023).
- **Free community services enforcing per-app usage policies against direct-from-device traffic:** Nominatim blocked Breezy in Nov 2026.
- **Free radar tile services restricting their tiers:** RainViewer from Jan 2026.

The sources that have stayed reliable are government open-data services and Open-Meteo.

### Cited Findings
- **HERE:** removed from Breezy in v6.0.6-alpha (24 Aug 2025), "following recent restrictions on free API" — [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md)
- **Recosanté** (French pollen): removed from source selection in v6.2.1 (7 Jun 2026). It had stopped producing data as of an April 2025 update — [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md); [SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- **Met Office UK:** address lookup removed in v6.0.5-alpha (23 Aug 2025), no reason given — [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md)
- **Nominatim (OSM) block, Breezy issue #3061, opened about 21 Nov 2026, still open and pinned:**
  - Users got "API access unauthorized" errors (HTTP 403 on uncached requests carrying the app's User-Agent).
  - A debug build with a different identifier was also blocked.
  - OSM cited a usage-policy violation and offers no support.
  - The maintainer quoted OSM's policy that end-user-triggered use is acceptable "provided that your number of users is moderate" and that limits apply per application, which is hard for a decentralised app to guarantee.
  - Breezy responded by making the Android Geocoder the default address lookup for new locations "to relieve a bit the load" (v6.2.3), and by adding a server-instance preference in v6.0.12.
  — [Breezy issue #3061](https://github.com/breezy-weather/breezy-weather/issues/3061); [Breezy CHANGELOG](https://github.com/breezy-weather/breezy-weather/blob/main/CHANGELOG.md)
- **Open-Meteo outage:** Breezy issue #3080 reports the "server unavailable for all endpoints (forecast, precipitation nowcast, current weather)". I did not read the details — [Breezy issue #3080](https://github.com/breezy-weather/breezy-weather/issues/3080)
- **NCEI** normals data repository address change, Breezy issue #3021 — [Breezy issue #3021](https://github.com/breezy-weather/breezy-weather/issues/3021)
- **AccuWeather:** free limited trials for Core Weather and MinuteCast were retired with the new developer portal (notices Jul-Aug 2025) and replaced by 14-day trials (Core 500 calls a day, MinuteCast 50 a day). Old keys expired around 9 Sep 2025, which broke Home Assistant's integration — [Michael Tsai, 4 Aug 2025](https://mjtsai.com/blog/2025/08/04/accuweather-to-discontinue-free-api); [Home Assistant alert](https://alerts.home-assistant.io/alerts/accuweather/); [AccuWeather developer FAQ](https://developer.accuweather.com/faq). Conflict: Breezy's SOURCES.md still lists AccuWeather with a bundled key. Whether it still works in Breezy (for example under a special arrangement) is unverified.
- **OpenWeather One Call 2.5:** deprecated or closed June 2024 (one email cited 4 Nov 2024). The replacement, One Call 3.0, needs a card on file, with 1,000 free calls a day and pay-per-call after that. Home Assistant dropped 2.5 — [OpenWeather One Call 2.5 deprecated](https://openweathermap.org/one-call-1-deprecated); [OpenWeather transfer guide](https://openweathermap.org/one-call-transfer); [Arduino forum](https://forum.arduino.cc/t/openweathermap-api-2-5-to-be-closed-this-june-2024/1250604). As a result, QuickWeather requires the user's own One Call 3.0 key, and Breezy's bundled OpenWeather key is "often rate-limited" and uses only the regular free API — [QuickWeather](https://github.com/TylerWilliamson/QuickWeather); [SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- **Dark Sky API:** shut down 31 Mar 2023. Pirate Weather is the drop-in replacement, but it needs a user key — [SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- **RainViewer radar tiles** (the common free radar layer; Ventusky uses it for its world radar layer):
  - Free users were capped at zoom 10 from Sept 2025, and the planned cap for all users is zoom 7 from 1 Jan 2026.
  - The nowcast (future radar) API was discontinued on 1 Jan 2026.
  - Free use is limited to 1,000 requests per IP per minute.
  - A third party (LibreWXR) says the post-2026 free tier has a single colour scheme, no satellite, no forecast and PNG only.
  — [RainViewer transition FAQ](https://www.rainviewer.com/api/transition-faq.html); [RainViewer Weather Maps API](https://rainviewer.com/api/weather-maps-api.html); [LibreWXR](https://github.com/JoshuaKimsey/LibreWXR) (secondary)
- CARROT, a paid app, also warns that sources may be removed over pricing changes, low usage or ToS changes — [CARROT support](https://support.meetcarrot.com/weather/datasources-mobile.html)

**What providers say about apps that embed keys or call directly**
- MET Norway: apps should route through their own proxy, must identify themselves, and impersonation or circumvention can mean a permanent ban — [MET Norway TOS](https://api.met.no/doc/TermsOfService)
- Open-Meteo: limits apply per IP and per application, and the tip jar is permitted — [Open-Meteo Terms](https://open-meteo.com/en/terms)
- OSM Nominatim: end-user-triggered use is acceptable only for a "moderate" number of users, with limits per application (as quoted in [Breezy #3061](https://github.com/breezy-weather/breezy-weather/issues/3061))
- Breezy's practical answer: shared bundled keys run out, so users bring their own key — [Breezy HELP.md](https://github.com/breezy-weather/breezy-weather/blob/main/HELP.md)

### Inferences
- Any commercial free tier (AccuWeather, OpenWeather, HERE, RainViewer, Tomorrow.io, WeatherAPI) should be treated as likely to disappear. For a serverless app, embedding a shared key is fragile; bring-your-own-key is the proven fallback pattern.
- Radar is the hardest feature to get free and serverless in 2026. RainViewer's free tier is now zoom 7, past frames only and no nowcast. Alternatives would be model precipitation maps (for example rendering Open-Meteo or other model grids) or national radar WMS services where they exist.
- Using the Android Geocoder for reverse geocoding (the Breezy default since Nov 2026) avoids Nominatim's per-app policy risk on Play-Services devices. Wear OS devices typically have Play Services; this was not verified.

### Gaps
- I found no public statement from any provider directly asking Breezy or another open-source app to stop. The Nominatim block is the closest case, and OSM gave no public explanation.
- Details of Open-Meteo issue #3080 (cause and duration) were not read.
- I did not investigate whether Geometric Weather lost sources (for example its AccuWeather or CaiYun keys) before Breezy forked it.

---

## 5. What do the top apps do visually that people praise? (2-3 patterns per app)

### Takeaway
The praised patterns are glanceable top summaries (Apple Highlights, Pixel Weather Brief), animated condition-aware backgrounds (Pixel with haptics, Samsung 3D avatars and gradients, CARROT's glassy redesign), compact customizable module grids, and interactive charts or toggles (Apple conditions toggles, Yr graphs, Windy's model comparison).

### Cited Findings
- **Apple:** a top "Highlights" section; toggles (temperature, precipitation, wind) that re-render both hourly and 10-day views; extra-large widgets (iOS 27) — [MacRumors iOS 27](https://www.macrumors.com/guide/ios-27-weather/). The moon detail has a calendar and a 90-day slider — [MacRumors iOS 17](https://www.macrumors.com/guide/ios-17-weather-app/)
- **Pixel:** an AI Weather Brief at the top; rearrangeable blocks; "immersive weather vibrations" (animated backgrounds with haptics) — [Pixel Help](https://support.google.com/pixelphone/answer/15266029?hl=en)
- **Google Search:** the 10-day carousel drives the hourly chart, with expandable detail rows. One outlet criticised it as "cluttered" with no fullscreen view — [9to5Google](https://9to5google.com/2025/11/29/google-weather-android-app/)
- **Samsung:** condition-aware gradient backgrounds (One UI 7); realistic wallpaper-like scenes and 3D avatars dressed for the forecast (One UI 8) — [Android Central](https://www.androidcentral.com/apps-software/android-os/samsungs-one-ui-8-leak-reveals-enhanced-weather-app-with-upgraded-animations)
- **CARROT:** a "glassy" redesign (v6.3, Sept 2025); a "Sky" layout; compact data sections with an AI layout assistant; snarky personalities and secret locations for engagement — [CARROT App Store](https://apps.apple.com/us/app/carrot-weather-alerts-radar/id961390574)
- **AccuWeather:** MinuteCast as a bar graph (users preferred the old rotating wheel, and some complained hourly graphs were removed) — [AccuWeather App Store](https://apps.apple.com/app/id300048137)
- **Yr:** reviewers praise its accurate, detailed graphs, though many dislike the redesign — [Yr App Store](https://apps.apple.com/us/app/-/id490989206)
- **Windy:** side-by-side model "Compare" and animated wind particle layers — [Windy Community](https://community.windy.com/topic/26304/understanding-the-compare-forecast-feature-in-windy-com)

### Inferences
- For a prayer-times app, a "Highlights" or brief card (which could include prayer-relevant items such as heat at Dhuhr or rain at Maghrib) plus condition-aware backgrounds would match what users praise, without needing extra data.

### Gaps
- I found no 2025-2026 hands-on reviews from The Verge, 9to5Mac or Android Police comparing these apps visually. The design praise above rests mostly on release notes, app-store reviews and help pages.
- I did not research visual patterns for Ventusky, Zoom Earth, MyRadar, Clime, Today Weather, Overdrop or Weawow.
