# Free worldwide point-forecast APIs a phone can call directly (Minhad weather research, 9 December 2026)

Scope: free, worldwide point-forecast sources that each phone could call with no server of Minhad's own. Country-only services are mentioned only where they came up (other notes in this folder cover the national services). This note deepens and checks `Noor/.claude/worktrees/r035/docs/research/036_WEATHER.md` (7 Dec 2026). It does not repeat that file's MET Locationforecast terms, CAMS licence, METAR or WeatherKit material, except where something new was found.

How this was done, so the writer can judge it:
- Pages were read on 9 Dec 2026 (some server clocks still showed 8 Dec UTC) through WebFetch. WebFetch returns a model's extract of the page, so short quotes may be lightly trimmed. Where a page could not be read, this says so.
- Two sub-agents were used, one for the commercial APIs (§4) and one for raw model data (§5). Their findings are marked "(sub-agent)". Their URLs are given, but I did not re-open every page myself.
- **Test requests made by me: 7**, all keyless and documented:
  - Open-Meteo forecast, Dubai;
  - Open-Meteo air quality, Dubai;
  - Open-Meteo multi-model forecast, Jakarta (-6.21, 106.85);
  - Open-Meteo elevation, Dubai and Jakarta;
  - MET Locationforecast `complete`, Dubai;
  - MET Locationforecast `complete`, Jakarta;
  - MET Sunrise 3.0, Dubai.
  - Open-Meteo requests used `User-Agent: Minhad-research/1.0`; MET requests used `Minhad/0.36 research (minhad.app@gmail.com)`.
- **Beyond the 10-request budget: the raw-data sub-agent made more small reads than I asked for.** It reports directory listings, GRIB `.idx`/`.index` files and byte-range header checks on NOAA/ECMWF/Open-Meteo buckets, 8 DWD MOSMIX station files of about 10 KB each, and one NOMADS grib-filter request of 558 bytes. The commercial sub-agent made one 7Timer! request. The owner should know the total exceeded "about 10". No sign-ups, keys or contact with anyone.

---

## 1. Open-Meteo in full depth: every API, model and variable

### Takeaway
Open-Meteo is by far the richest keyless worldwide source. It covers:
- a forecast API that blends about 17 national models;
- 15-minute data (native only in Central Europe and North America);
- ensembles from 8 centres, including ECMWF AIFS and Google WeatherNext 2;
- historical forecasts, previous runs and ERA5;
- marine, air quality with dust and AOD (pollen only in Europe), GloFAS flood, satellite radiation, climate, elevation and geocoding.

In the Gulf and most Muslim-majority countries, `best_match` resolves to ECMWF IFS. Jakarta was measured to be identical to `ecmwf_ifs`. No high-resolution regional model covers the Middle East, North Africa or South/South-East Asia apart from JMA's MSM for Japan.

### Cited Findings

**Forecast API (`api.open-meteo.com/v1/forecast`): models in the selector**
Source: https://open-meteo.com/en/docs, read 9 Dec 2026. Provider-level resolution and length come from the docs' data-source table.

| Provider | Selector entries | Resolution | Length |
|---|---|---|---|
| ECMWF | IFS HRES 9 km, IFS 0.25°, AIFS 0.25° Single | 9–25 km | 15 days |
| NOAA | GFS Seamless, GFS 0.11°/0.25°, RRFS North America, RRFS CONUS, HRRR CONUS, NBM CONUS, NAM CONUS, AIGFS 0.25°, HGEFS 0.25° ensemble mean | 3–25 km | 16 days |
| DWD | ICON Seamless, Global, Global Native, AICON Global Native, EU, EU Native, D2, D2 Native, D2 RUC Native | 2.1–13 km | 7.5 days |
| Météo-France | Seamless, ARPEGE World/Europe, AROME France, AROME France HD | 1–25 km | 4 days |
| UK Met Office | Seamless, Global 10 km, UK 2 km | 2–10 km | 7 days |
| JMA | Seamless, MSM, GSM | 5–55 km | 11 days |
| MeteoSwiss | ICON Seamless, ICON CH1, ICON CH2 | 1–2 km | 5 days |
| MET Norway | Nordic Seamless (with ECMWF), Nordic | 1 km | 2.5 days |
| Canada (GEM) | Seamless, Global, Regional, HRDPS Continental, HRDPS West | 2.5 km | 10 days |
| CMA | GRAPES Global | 15 km | 10 days |
| KNMI | Seamless (with ECMWF), Harmonie AROME Europe/Netherlands | 2 km | 2.5 days |
| DMI | Seamless (with ECMWF), Harmonie AROME Europe | 2 km | 2.5 days |
| ItaliaMeteo | ARPAE ICON 2I | 2 km | 3 days |
| GeoSphere Austria | Seamless, C-LAEF Austria, AROME Austria ("discontinued 2026-11-04") | 1 km | 2.5 days |
| CHMI | Aladin Seamless, Central Europe 2 km, CZ 1 km | 1–2.3 km | 3 days |
| BOM | ACCESS Global ("discontinued 2025-06-26") | 15 km | 10 days |
| KMA | Seamless, LDPS, GDPS ("discontinued 2026-03-31") | 1.5–13 km | 12 days |

**`best_match` logic** (https://open-meteo.com/en/docs)
- The docs say: "Every forecast is built on a global backbone of DWD ICON, NOAA GFS and ECMWF IFS". Higher-resolution regional models are added where they apply. Regions are checked top to bottom and the first match decides; where a finer model lacks a variable, the next coarser one fills it.
- **"Precipitation probability always comes from ensemble models."**
- **Measured (Jakarta, 9 Dec 2026 06:00–07:00 local):** `best_match` temperature (25.9, 27.1), `precipitation_probability` (6, 8) and precipitation (0, 0) were **identical** to `ecmwf_ifs`. The other models' 06:00 temperatures were: AIFS 27.0, ICON 26.6, GFS 28.6, JMA 28.6, CMA 26.5.
  - JMA and CMA return `precipitation_probability: null` (unit "undefined"): no ensemble behind them.
  - Inference: in South-East Asia (and very likely the Gulf) `best_match` is ECMWF IFS.

**Variables** (https://open-meteo.com/en/docs, read 9 Dec 2026)
- **Hourly:**
  - temperature and humidity: `temperature_2m`, `relative_humidity_2m`, `dew_point_2m`, `apparent_temperature`, wet-bulb temperature;
  - precipitation: `precipitation_probability`, `precipitation`, `rain`, `showers`, `snowfall`, `snow_depth`, `weather_code`;
  - pressure and cloud: `pressure_msl`, `surface_pressure`, `cloud_cover` (+ `_low`, `_mid`, `_high`), `visibility`;
  - evaporation: `evapotranspiration`, `et0_fao_evapotranspiration`, `vapour_pressure_deficit`;
  - wind: speed and direction at 10/80/120/180 m, `wind_gusts_10m`;
  - temperatures at 80/120/180 m;
  - soil temperature and moisture by depth;
  - `uv_index`, `uv_index_clear_sky`, `is_day`, `sunshine_duration`, total column water vapour, `cape`, lifted index, convective inhibition, `freezing_level_height`, boundary-layer height;
  - solar radiation (GHI, direct, diffuse, DNI, GTI, terrestrial, plus `_instant` variants);
  - pressure-level variables from 1000 to 30 hPa.
- **Daily:**
  - `temperature_2m_max/min`, `apparent_temperature_max/min`;
  - `uv_index_max`, `uv_index_clear_sky_max`;
  - `sunrise`, `sunset`, `daylight_duration`, `sunshine_duration`, `moonrise`, `moonset`, `moon_phase`;
  - `rain_sum`, `showers_sum`, `snowfall_sum`, `precipitation_sum`, `precipitation_hours`, `precipitation_probability_max`;
  - `wind_speed_10m_max`, `wind_gusts_10m_max`, `wind_direction_10m_dominant`;
  - `shortwave_radiation_sum`, `et0_fao_evapotranspiration`, `weather_code`;
  - plus mean/max/min aggregates (CAPE, cloud, dew point, visibility, gusts and others).
- **Current:** `temperature_2m`, `relative_humidity_2m`, `apparent_temperature`, `is_day`, `precipitation`, `rain`, `showers`, `snowfall`, `weather_code`, `cloud_cover`, `pressure_msl`, `surface_pressure`, `wind_speed_10m`, `wind_direction_10m`, `wind_gusts_10m`.
  - Measured: other hourly variables are also accepted under `current`. `visibility` was returned.
  - Measured: Dubai `current` came with `"interval":900`, i.e. 15-minute current conditions.
- **minutely_15:** temperature, humidity, dew point, apparent temperature, precipitation, rain, snowfall, `snowfall_height`, `freezing_level_height`, `sunshine_duration`, `weather_code`, wind at 10/80 m, gusts, `visibility`, `cape`, `lightning_potential`, `is_day`, radiation; plus `showers` and `hail` for some models.
- **Parameters:** `latitude`/`longitude` (several points per request), `elevation`, `cell_selection` (land/sea/nearest), `models`, `timezone`, `timeformat`, `past_days` (0–92), `forecast_days` (0–16, default 7), `forecast_hours`, `past_hours`, `forecast_minutely_15`, `past_minutely_15`, `start_date`/`end_date`, units, and `apikey` ("only for commercial use").

**15-minute coverage** (https://open-meteo.com/en/docs)
- "Only available in Central Europe and North America. Other regions use interpolated hourly data."
- Native 15-minute sources are NOAA RRFS, DWD ICON-D2 and ICON-D2 RUC, and Météo-France AROME.
- Measured, Dubai: `minutely_15` returned 4 steps (03:30–04:15). Temperature 25.0, 25.1, 25.2, 25.3 rose smoothly, consistent with interpolation.

**Measured fields, Dubai** (9 Dec 2026, 03:30 local): all of these were returned with values:
- `precipitation_probability`, `wind_gusts_10m` (13–18 km/h), `visibility` (25,840–31,000 m), `uv_index`, `cape`, `freezing_level_height` (4,420–4,510 m), `snow_depth`, `sunshine_duration`, `is_day`, `weather_code` (0).
- Response headers: `X-RateLimit-Cost: 1.7`, `X-RateLimit-Limit: 600.0`, `X-RateLimit-Remaining: 598.3`, `X-RateLimit-Window: 60`, `X-RateLimit-Reset` (epoch).
- Body `deflate`-compressed.
- The grid cell chosen was 25.219, 55.261, elevation 0.

**How calls are counted**
- https://open-meteo.com/en/pricing, read 9 Dec 2026: "Requests for data covering more than 10 weather variables or extending over a period of more than 2 weeks for a single location are considered multiple API calls … a request for 2 weeks of data with 15 weather variables will be calculated as 1.5 API calls."
- Measured:
  - 17 variables cost 1.7;
  - 3 variables × 7 models cost 2.1 (so models multiply the variable count);
  - elevation for 2 points cost 2.0 (each location counts).

**Ensemble API** (https://open-meteo.com/en/docs/ensemble-api, read 9 Dec 2026)

| Model | Coverage | Resolution and step | Members | Length | Updates |
|---|---|---|---|---|---|
| ICON-D2-EPS | Central Europe | 2 km, hourly | 20 | 2 d | 3-hourly |
| ICON-EU-EPS | Europe | 6.5 km | 40 | 5 d | 6-hourly |
| ICON-EPS | Global | 13 km | 40 | 7.5 d | 12-hourly |
| GFS Ensemble 0.25° | Global | 3-hourly | 31 | 10 d | 6-hourly |
| GFS Ensemble 0.5° | Global | — | 31 | 35 d | 6-hourly |
| AIGFS 0.25° | Global | 6-hourly | 31 | 16 d | 6-hourly |
| RRFS CONUS | US and Canada | 3 km | 5 | 2.5 d | 6-hourly |
| ECMWF IFS 0.25° | Global | 3-hourly | 51 | 15 d | 6-hourly |
| ECMWF AIFS 0.25° | Global | 6-hourly | 51 | 15 d | 6-hourly |
| IFS Europe native | Europe | 9 km | 51 | 15 d | 0z and 6z runs only |
| AIFS Europe N320 | Europe | 31 km | 51 | 15 d | 6-hourly |
| GEM | Global | 3-hourly | 21 | 16 d (39 d Mon/Thu) | 12-hourly |
| BOM ACCESS-GE | Global | 40 km | 18 | 10 d | "no updates since 2025-06-26" |
| MOGREPS-UK | UK | 2 km | 3 | 5 d | hourly |
| MOGREPS-G | Global | 20 km | 18 | 8 d | 6-hourly |
| MeteoSwiss ICON CH1 | Switzerland | 1 km | 11 | 33 h | 3-hourly |
| MeteoSwiss ICON CH2 | Switzerland | 2 km | 21 | 12 h | 6-hourly |
| **Google WeatherNext 2** | Global | 0.25°, 6-hourly | 64 | 15 d | 12-hourly |

- The navigation also lists a "Google WeatherNext 3" page (not read).

**Historical Forecast API** (https://open-meteo.com/en/docs/historical-forecast-api, read 9 Dec 2026)
- What it is: archived forecasts "stitched" from the first hours of each run, starting around 2021–2022.
- Start dates by model:

| Model | Since |
|---|---|
| ECMWF IFS HRES 9 km | 2017-01-01 |
| IFS 0.25° | 2024-02-03 |
| AIFS | 2025-02-20 |
| GFS | 2021-03-23 |
| HRRR | 2018 |
| JMA MSM/GSM | 2016 |
| UKMO | 2022-03-01 |
| ICON | 2022-11-24 |
| CMA | 2023-12-31 |
| BOM | no updates since 2025-06-26 |
| NAM | no updates since 2026-11-01 |

**Previous Model Runs API** (https://open-meteo.com/en/docs/previous-runs-api)
- What it gives: "Requesting temperature_2m_previous_day1 returns the value predicted 24 hours before valid time", with `previous_day1`–`previous_day7`.
- Archive: most models from January 2024; GFS 2 m temperature from March 2021; JMA from 2018.
- A separate Single Runs API stores each run, queried with `&run=`.
- This is directly useful for verifying forecast skill per location.

**Historical Weather (archive) API**, as described on the historical-forecast page:
- ERA5 at 0.25° from 1940;
- ERA5-Land at 0.1° from 1950;
- ECMWF IFS analysis at 9 km from 2017;
- "optimised for long-term consistency rather than day-to-day accuracy."

**Climate API** (https://open-meteo.com/en/docs/climate-api)
- Seven CMIP6 HighResMIP models, downscaled to 10 km with ERA5-Land, daily data, 1950–2050.

**Marine API** (https://open-meteo.com/en/docs/marine-weather-api)
- Models:
  - Météo-France MFWAM waves, 8 km, 10 d;
  - Météo-France SMOC currents and tides, and SST, 8 km;
  - ECMWF WAM 9 km and 0.25°, 15 d;
  - NCEP GFS Wave 0.25° and 0.16°, 16 d;
  - DWD EWAM (Europe) and GWAM;
  - ERA5-Ocean from 1940.
- Variables: waves, swell (secondary and tertiary), sea level with tides, SST, currents.
- Disclaimer: "not suitable for coastal navigation and does not replace your nautical almanac."

**Air Quality API** (https://open-meteo.com/en/docs/air-quality-api, read 9 Dec 2026)
- Sources:
  - CAMS Europe: 0.1°, hourly, 4 d, updated every 24 h;
  - CAMS global: 0.4°, 3-hourly, 5 d, updated every 12 h.
- Variables: PM10, PM2.5, CO, CO₂, NO₂, SO₂, O₃, AOD, dust, UV index (and clear-sky), NH₃, CH₄, European and US AQI, pollen (alder, birch, grass, mugwort, olive, ragweed).
- Pollen: "only in Europe, and only during the pollen season", 4-day forecast.
- Attribution to CAMS is required.
- **Measured, Dubai:**
  - dust 47.0 µg/m³, AOD 0.29, PM2.5 44.6, US AQI 123, European AQI 68;
  - `birch_pollen` null;
  - `current` interval 3600 (hourly, not 15-minute, outside Europe);
  - `X-RateLimit-Cost: 1.0`.

**Flood API** (https://open-meteo.com/en/docs/flood-api)
- Source: GloFAS v4 at 0.05° (5 km), global, daily `river_discharge`.
- Forecast: 30 d plus a 7-month seasonal forecast, 50 members, updated daily.
- Reanalysis: 1984 to July 2022.
- The page warns the nearest river may be picked wrongly at 5 km.

**Satellite Radiation API** (https://open-meteo.com/en/docs/satellite-radiation-api)
- Sources: EUMETSAT MTG (DWD), MSG, IODC (Europe, Africa, India, land only), SARAH3, Himawari-9 (Asia, Australia), GOES-19 (Americas).
- Steps of 10–30 minutes.
- Variables: radiation and sunshine duration only.
- The Middle East is not named explicitly.

**Elevation and Geocoding**
- Elevation: measured, `/v1/elevation?latitude=25.20,-6.21&longitude=55.27,106.85` returned `{"elevation":[0.0, 14.0]}` at cost 2.0. Its DEM was not stated on the pages read.
- Geocoding (https://open-meteo.com/en/docs/geocoding-api): "Location data based on GeoNames". Parameters `name`, `count` (up to 100), `language`, `countryCode`. Returns admin1–4, timezone, population and postcodes. Attribution to GeoNames (CC BY) and circle-flags is required.

**Plan coverage of these APIs** (https://open-meteo.com/en/pricing, read 9 Dec 2026)
- Forecast, Air Quality, Elevation, Flood, Geocoding and Marine are in every plan.
- Satellite, Climate, Seasonal, Ensemble, Historical Weather, Historical Forecast, Previous Runs and Single Runs are in **Free** and Professional/Enterprise, but marked ❌ for Standard.

### Inferences
- For Minhad's main markets (Gulf, Middle East, North Africa, Pakistan, Indonesia, Malaysia), Open-Meteo's default is ECMWF IFS. That is the same backbone as MET Norway's global Locationforecast (ECMWF HRES per MET's FAQ, in 036_WEATHER.md).
  - Open-Meteo's extra value there is not a better model. It is the extras: `precipitation_probability` from ensembles, gusts, visibility, CAPE, freezing level, sunshine duration, `is_day`, WMO `weather_code`, 15-minute interpolation, `past_hours`, dust and AOD, AQI.
  - It also offers several models in one request, which allows a "model agreement" or confidence indicator.
- A Minhad weather screen can stay inside about 1 call per request:
  - ≤10 variables per request; split current/hourly/daily sensibly;
  - avoid `models=` lists, which multiply cost;
  - avoid >14 days.
- The Ensemble and Previous Runs APIs are free-tier-available today (unlike the paid Standard plan). That allows a "how confident is this forecast" feature and a skill-verification notebook at no cost.

### Gaps
- Open-Meteo's own region order for `best_match` (which polygon wins where) is not published as a list on the page read. The Gulf result is inferred from the Jakarta measurement and the "global backbone" statement, not measured for Dubai with a model comparison.
- Google WeatherNext 3 page not read. The Elevation API's DEM source not confirmed on a page.
- Prices of paid plans: the pricing page shows none (the 2023 figures of $29/$99 in 036_WEATHER.md remain unverified).

---

## 2. Open-Meteo's terms: non-commercial, tip jar, per-IP vs per-application, the founder's statements, apps that call it from devices

### Takeaway
- **Non-commercial and tip jar:** the terms define non-commercial by Creative Commons and explicitly allow "a tip jar". A free, ad-free, subscription-free app with a voluntary Google Play tip fits the non-commercial examples.
- **Per-IP limits:** enforcement is by IP. The founder said in public: "Limits are applied on an IP basis" and "We rate-limit by IP". So each phone has its own 10,000-a-day budget.
- **The application-level risk:** the terms also say limits apply "by IP addresses **and application**". The README says "If your application exceeds 10'000 requests per day, please contact us". The founder says they "systematically block certain applications".
- **Other apps:** Open-Meteo itself lists Breezy Weather, Rain, WeatherMaster and others (apps that call it from each device) as showcase apps, so it has not objected to that model. I found **no explicit founder statement** about a popular app with hundreds of thousands of installs calling it directly.

### Cited Findings

**Terms** (https://open-meteo.com/en/terms, read 9 Dec 2026; no "last updated" date; the page says changes are tracked on GitHub)
- "Less than 10'000 API calls per day, 5'000 per hour and 600 per minute."
- "Rate limits are applied by IP addresses and application."
- "If you are using providers like Vercel, Netlify, Render, or Google Sheets you might be rate-limited earlier then expected." / "Consider using Cloudflare Workers, as we apply limits per Cloudflare user."
- Non-commercial is defined by the Creative Commons interpretation (linked).
  - Non-commercial examples: "Private or non-profit websites or apps that do not have subscriptions or advertising." "Personal home automation purposes." "Public research conducted at public institutions." "Use in educational content."
  - Commercial examples: "Websites or apps that have subscriptions or display advertisements." "Commercial products or promotional activities." "Undisclosed research at commercial entities."
- "Voluntary donations, including contributions through a tip jar, are permitted."
- "We reserve the right to block applications and IP addresses that misuse our service without prior notice."
- Licence: "The data obtained through the API is provided under the terms of the CC-BY 4.0 licence."
- Privacy: logs "may contain sensitive information such as geographical coordinates", deleted after 90 days.

**Pricing page** (https://open-meteo.com/en/pricing, read 9 Dec 2026)
- Free tier: "600 calls / min", "5.000 calls / hour", "10.000 calls / day", **"300.000 calls / month"** (the monthly figure is new compared with 036_WEATHER.md); commercial use ❌.
- FAQ: "The free API is for non-commercial use, rate-limited to 10,000 calls/day, and carries no uptime guarantee."
- Standard: 1M calls/month. Professional: 5M. Enterprise: >50M. No prices are shown: "Plans are priced on a monthly call budget".

**README** (https://github.com/open-meteo/open-meteo/blob/main/README.md, read 9 Dec 2026)
- "Open-Meteo APIs are free for open-source developers and non-commercial use. We do not restrict access, but ask for fair use."
- "If your application exceeds 10'000 requests per day, please contact us."
- Attribution: "Include an attribution link next to any location where Open-Meteo data is displayed", e.g. "Weather data by Open-Meteo.com".
- **Apps listed by Open-Meteo itself:**
  - Breezy Weather ("A feature-rich, free and open source Material 3 Expressive Android weather app");
  - Rain;
  - WeatherMaster ("A Weather app for android inspired by the Google Pixel weather app");
  - QuickWeather, AndroidWeather, Clima, Overmorrow, Cirrus, OSS Weather (Android and iOS), CycleWeather (iOS), WeatherGraph (Apple Watch), Meteograph, solXpect, Slideshow, ShackScreen.

**Founder statements**
- Hacker News, user `open-meteo`, about 10–11 months before Dec 2026, thread "Open-Meteo is a free and open-source weather API for non-commercial use" (https://news.ycombinator.com/item?id=46591888, thread https://news.ycombinator.com/item?id=46589849):
  - "The limits are 600 calls / min, 5.000 calls / hour and 10.000 calls / day. Limits are applied on an IP basis. This is not ideal for shared hosting services like cloudflare workers, but is the easiest and privacy-friendly way to limit access to fair-use."
  - "The free tier is cross-financed by commercial customers … There is no external funding … I intent to continue running the free API service as is."
  - He did not mention mobile apps or tip jars.
- GitHub issue #2219, "Free tier API KEY proposal", patrick-zippenfenig, 18 Oct 2026 (https://github.com/open-meteo/open-meteo/issues/2219):
  - "We rate-limit by IP which is very efficient." "Sometimes we also analyse traffic and systematically block certain applications." "A sign-up system for free API keys will also create more potential for bots to abuse."
  - "The smaller 'API overloaded' issues … are mostly caused by cronjob that run every at every full hour. We will add new servers".
  - "it is unlikely that we will introduce a cheaper subscription tier." "We implement per application limits using Cloudflare workers: #1129."
- Earlier HN: "Creator from Open-Meteo here, I build a small, but very fast and precise weather forecast API for non-commercial use" (2021 Show HN, https://news.ycombinator.com/item?id=28504740; from the search snippet, not opened).

**Concurrency and shared IPs**
- A search summary of GitHub issue #1650 says the free API allows only one concurrent request per IP, with a queue and an error beyond about five queued requests (https://github.com/open-meteo/open-meteo/issues/1650). Not opened by me; treat as unverified.
- Third-party projects report refusals on shared networks: carrier NAT, VPN, iCloud Private Relay (https://github.com/greenido/weather-4-bike/pull/11; search summary).

**Breezy Weather** (https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md, read 9 Dec 2026)
- Open-Meteo is its default worldwide source, with no key, for forecast, current, air quality, pollen (Europe), nowcasting and search. Breezy calls it "the only free and open source weather source on this list".
- Breezy runs no proxy: every install calls the providers directly. This is my reading of the sources doc, which lists per-source keys the user may supply, and of the app's design.

**Measured headers**
- Every Open-Meteo response carried `X-RateLimit-Limit: 600.0` and `X-RateLimit-Window: 60`.
- `X-RateLimit-Remaining` fell from 598.3 to 595.9 across my requests from one IP, so the per-minute window is counted per IP and by weighted cost.

### Inferences
- **Commercial or not:** by Open-Meteo's own examples, Minhad (no ads, no subscriptions, voluntary tip) is non-commercial. "Commercial products" is the only phrase that could be argued.
- **Per-device volume is not a problem.** A phone making 3–10 weighted calls a day is about 1,000× below the per-IP daily limit.
- **The real risks:**
  1. **Application-level judgement.** With 10,000 daily users the app's total would be about 30,000–60,000 calls a day; with 1,000,000 users, 3–6 million a day. That is far above the README's "If your application exceeds 10'000 requests per day, please contact us", and Open-Meteo blocks "certain applications" at its discretion.
     - Breezy Weather and others are listed by Open-Meteo itself, which strongly suggests that a free, non-commercial app calling from devices is welcome. But no page or statement grants that explicitly at Minhad's scale.
     - The owner (not an agent) should email info@open-meteo.com, as 036_WEATHER.md already recommended.
  2. **Shared mobile IPs (carrier-grade NAT)**, common in the Gulf and South/South-East Asia, can put many users behind one IP's 600/min and one-concurrent-request budget. That causes occasional 429s that are not Minhad's fault.
     - Mitigations: cache aggressively; add random jitter; never fetch on the hour (the founder blames "cronjob that run … at every full hour"); fall back to MET Norway on 429.
- How Open-Meteo identifies an "application" (User-Agent? Referer? traffic patterns?) is not stated. A distinctive User-Agent makes Minhad identifiable, which cuts both ways: it is easier to contact, and easier to block.

### Gaps
- No written Open-Meteo statement found on whether a free app with hundreds of thousands of installs, each calling directly, is acceptable. Not on the terms, the README, HN or GitHub.
- I did not find whether Open-Meteo ever objected to Breezy, Rain or WeatherMaster. The fact that it lists them argues no objection.
- Issue #1129 (per-application limits via Cloudflare Workers) and issue #1650 (concurrency) were not opened.
- Open-Meteo's Substack had no indexed 2026 posts. Its 2025–2026 blog changes are unknown.

---

## 3. MET Norway beyond Locationforecast (coverage, terms, the "complete" variant, 2026 changes)

### Takeaway
- Only **Locationforecast** and **Sunrise** are worldwide.
- Nowcast, Radar and Subseasonal are Nordic. MetAlerts, Textforecast and Airqualityforecast are Norway-only. Oceanforecast covers north-west Europe.
- The `complete` variant is still current, not deprecated. On 31 Aug 2026 it gained `apparent_air_temperature`. Outside the Nordic area it still has no gusts, precipitation probability or thunder probability.
- MET's terms (revision 2026-11-05) are as described in 036_WEATHER.md.

### Cited Findings

**Product list** (https://api.met.no/weatherapi/documentation, read 9 Dec 2026)

| Product | Version | Coverage |
|---|---|---|
| Locationforecast | 2.0 | "Any location on Earth" |
| Sunrise | 3.0 | Global: "Sun and moon event calculations" |
| Nowcast | 2.0 | Nordic area |
| Radar | 2.0 | Various areas in the Nordic region |
| Subseasonal | 1.0 | Nordic area |
| Oceanforecast | 2.0 | North-western Europe |
| Airqualityforecast | 0.1 | Norway |
| Textforecast | 3.0 | Norwegian land and sea areas |
| MetAlerts | 2.0 | Norway |
| Sigmets | 2.0 | Norway |

- Also listed, with no geography stated: Tafmetar 1.0 (airports), Frost 0.9 (observations), Geosatellite, Polarsatellite, Gribfiles (Norwegian coast), THREDDS (archive) and others.
- The page defines Normal, Beta and Deprecated statuses but does not assign them per product.

**Nowcast 2.0** (https://api.met.no/weatherapi/nowcast/2.0/documentation, read 9 Dec 2026)
- Coverage: "Norway, Sweden, Finland and Denmark". Radar-based, "updated every 5 minutes", "two-hour weather forecasts".
- Returns a `radarCoverage` field; `classic.xml` returns 404 outside MEPS.
- Changelog entry on 2026-09-07 adding apparent temperature.

**MetAlerts 2.0** (https://api.met.no/weatherapi/metalerts/2.0/documentation, read 9 Dec 2026)
- Norwegian "land, coastal and sea regions". Formats: CAP, RSS, experimental GeoJSON. Languages `no`/`en`.
- Last changelog entry 2024-09-13.

**Locationforecast changes**
- HowTo (https://docs.api.met.no/doc/locationforecast/HowTO, signed 30 June 2020): "Complete: This is the same format as compact, but with more data". Not marked deprecated.
- Changelog (https://api.met.no/weatherapi/locationforecast/2.0/changelog, read 9 Dec 2026): the only 2025–2026 entry is "2026-08-31 Added 'apparent_air_temperature' … No longer necessary to calculate the 'feels like' temperature yourself". Probabilities were added to `complete` on 2021-05-10.

**Measured, `complete`, Dubai (25.20, 55.27), 9 Dec 2026 03:35 local:**
- HTTP 200, 4,573 bytes gzipped (62,663 bytes raw), `updated_at` 2026-12-08T23:21:29Z.
- `Expires` 31.6 min after the request.
- `Access-Control-Allow-Origin: *`. No rate-limit headers.
- 90 steps from 23:00Z to 2026-12-18T12:00Z.
- Instant fields: pressure, temperature, `apparent_air_temperature`, cloud (total, low, medium, high), dew point, `fog_area_fraction`, RH, `ultraviolet_index_clear_sky`, wind direction and speed.
- **No** gust, precipitation probability or thunder probability.
- First-hour temperature 22.8 °C. Open-Meteo's `current` for nearly the same point and time was 25.0 °C (different grid cell, interpolation and post-processing; one sample, not an accuracy finding).

**Measured, `complete`, Jakarta:** the same field set, 61 hourly steps of 90, `Expires` about 31 min.

**Measured, Sunrise 3.0, Dubai** (`/sunrise/3.0/sun?lat=25.20&lon=55.27&date=2026-12-09&offset=+04:00`): sunrise 06:52, sunset 17:29, solar noon 12:11 (elevation 41.97°), with `"copyright":"MET Norway"`. Minhad's own SPA engine already computes this; it is only a cross-check.

**Breezy Weather's use of MET** (https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md): MET Norway is offered as a national source for Norway and Svalbard (forecast, Nordic nowcasting, Norway air quality and alerts). Breezy does not list it as worldwide, although Locationforecast is worldwide.

### Inferences
- For Minhad outside the Nordic area, MET Norway adds no product beyond Locationforecast (and Sunrise, which Minhad does not need).
- MET is the best **fallback/secondary** worldwide source:
  - keyless, CC BY 4.0, commercial use allowed;
  - the same ECMWF backbone;
  - but thinner fields, a 20 requests/s total cap, and a "proxy if high traffic" clause (036_WEATHER.md §1.1).
- `Expires` was about 31 minutes for both Dubai and Jakarta. That is below the documented "every 3rd hour for the rest of the world" re-request interval, so the app must apply the 3-hour rule itself.

### Gaps
- No 2026 change to MET's terms found beyond the 2026-11-05 revision already covered. The terms page was not re-read today.
- Frost (observations) access rules were not read. From general knowledge it needs a client ID; unverified.
- Coverage of Tafmetar was not stated on the product page.

---

## 4. Other free or keyless global options: ruled in or out

### Takeaway
Under the owner's rules (no money ever, no server, no shared extractable key unless explicitly allowed at scale), **every keyed commercial API is OUT**.

The only other worldwide candidates are:
- **Visual Crossing's new keyless tier.** Per-IP limits; its terms forbid each installation calling directly unless the app is "genuinely free, non-commercial" **and has prior written approval**. Possible only if the owner asks and gets that approval.
- **7Timer!** Keyless and non-commercial, but GFS-only, 3-hourly, a 2012-era academic server with no stated limits. A weak fallback at best.

**Pirate Weather** (one key, 10,000 calls a month), **wttr.in** (no terms) and **Bright Sky** (Germany only, keyless, a national source) do not change the picture.

### Cited Findings
(Sub-agent, unless marked "me"; all pages read 9 Dec 2026.)

| Provider | Free limit; counted per | Key / card | Embedding a key in an app | Commercial on free tier | Attribution | Verdict |
|---|---|---|---|---|---|---|
| **Open-Meteo** (me, §1–2) | 10k/day, 5k/h, 600/min, 300k/month; per IP "and application" | none / none | n/a | non-commercial; "tip jar … permitted" | link "Weather data by Open-Meteo.com", CC BY 4.0 | **IN (primary)**, with written confirmation from Open-Meteo advised |
| **MET Norway** (036_WEATHER.md; me) | 20 req/s total per application | none (UA with contact) | n/a | allowed (CC BY 4.0 / NLOD) | "Data from MET Norway" | **IN (secondary)** |
| **Visual Crossing**, keyless | per IP: "We do not currently publish a fixed request allowance"; 429 when exceeded | none | Distributed apps: "do not configure each installation to make its own anonymous requests … use a shared application backend"; exception: "genuinely free, non-commercial applications can use the free Weather API directly from individual user installations … subject to prior written approval from Visual Crossing" | allowed | "Weather data provided by Visual Crossing Weather." | **Conditional**: only with written approval (owner to ask) |
| Visual Crossing, keyed | 1,000 records/day | key | "API Keys may not be exposed in … client-side code, mobile applications…" | yes | yes | OUT |
| **7Timer!** | not stated | none | n/a | "use or redistribute them as long as you are not using them for commercial purpose" | not stated | **Weak fallback**: GFS only, 3-hourly, 8 d, single academic server |
| Pirate Weather (me) | "10,000 Free calls each month"; $2/month donation raises it to 20,000 | key | not addressed | not addressed | not stated | **OUT**: one shared key, about 333 calls a day for the whole app |
| WeatherAPI.com | 100k/month | key, no card | "not embed them in … client-side code" | yes | credit by name or logo | OUT |
| Tomorrow.io | 500/day, 25/h; per key | key | not addressed | "Commercial use is strictly prohibited" (self-signup) | "Powered by Tomorrow.io" | OUT |
| OpenWeatherMap "Current & Forecast" | 60/min, 1M/month per account | key | not addressed | yes (ODbL) | mandatory | OUT: 1M/month ≈ 33k/day shared by all users |
| OpenWeatherMap One Call 3.0/4.0 | 1,000/day free, then US$0.0015/call | key **+ payment details** | not addressed | yes | yes | OUT (card; owner would pay overage) |
| AccuWeather | "14-day trial, 500 daily calls"; Starter $2/month | key | keys "confidential" | Starter is non-commercial | name and logo | OUT |
| Weatherbit | 50/day | key | — | "Non-Commercial Use" | do-follow link | OUT |
| Meteoblue | "10 million credits", about 2,500 calls a **year** | key | — | yes | visible reference | OUT |
| Google Maps Platform Weather API | 10,000 free events/month, then $0.15/1k | key **+ billing account** | web-service keys "not expected to be publicly exposed"; proxy "strongly" recommended | yes | Google logo / "Includes weather data from Google." | OUT |
| Xweather (Aeris) | 15,000/month | client ID + secret, no card | not addressed | "non-commercial use only" | "powered by Vaisala Xweather" | OUT |
| Stormglass | 10/day | key | — | evaluation / non-commercial | — | OUT |
| Meteomatics | official free-account pages returned 404; snippets say 500/day, non-commercial | user/password | — | no | — | OUT (offer possibly withdrawn) |
| Meteosource | 400/day, 10/min | key, no card | — | "only available for non-commercial use" | mention and backlink | OUT |
| Apple WeatherKit REST | 500k/month per membership | US$99/year membership; JWT signed with a private key | the private key would have to ship in the APK | yes | Apple Weather mark and legal link | OUT (costs money; key exposure) |
| wttr.in | not stated (README: about 100M queries/day) | none | n/a | no terms; upstream WorldWeatherOnline | none stated | OUT (no grant of rights) |
| Bright Sky (me) | not stated ("more than two million requests per day") | "No API key required!" | CORS open to all | "free-to-use for all purposes"; "the DWD's Terms of Use apply" | DWD credit (CC BY 4.0, §5) | **Germany only**: show only in Germany |

Sources for the table:
- Open-Meteo: https://open-meteo.com/en/terms
- Visual Crossing:
  - https://www.visualcrossing.com/resources/documentation/weather-api/free-weather-api-no-key/ (page dated 28 Oct 2026)
  - https://www.visualcrossing.com/weather-services-terms ("Updated November 2026")
  - https://www.visualcrossing.com/weather-api/
- 7Timer!: https://www.7timer.info/doc.php ("Last Update: November 1, 2012")
- Pirate Weather: https://pirateweather.net/ and https://docs.pirateweather.net/en/latest/
  - Plans page https://pirate-weather.apiable.io/products/weatherdata/plans could not be read.
  - Data: NOAA GFS, HRRR and NBM, ECMWF, FMI, CMC, optional AIFS/AIGFS; minutely precipitation and alerts; version 2.10.4.
- WeatherAPI.com: https://www.weatherapi.com/pricing.aspx and https://www.weatherapi.com/terms.aspx
- Tomorrow.io: https://www.tomorrow.io/terms-of-service/ (last updated 28 Oct 2026) and https://docs.tomorrow.io/reference/rate-limiting
- OpenWeatherMap:
  - https://openweathermap.org/price
  - https://m.openweathermap.org/faq.md ("All keys associated with your account share the applicable subscription limits")
  - https://openweathermap.org/api/one-call-4
- AccuWeather: https://developer.accuweather.com/documentation/overview and https://developer.accuweather.com/documentation/terms-of-use
- Weatherbit: https://www.weatherbit.io/pricing and https://www.weatherbit.io/terms ("UPDATED: May 1st, 2025")
- Meteoblue: https://business.meteoblue.com/products/weather-apis/free-weather-api
- Google: https://developers.google.com/maps/billing-and-pricing/pricing and https://developers.google.com/maps/api-security-best-practices
- Xweather: https://www.xweather.com/pricing/weather-api-subscription and https://www.xweather.com/legal/data-and-maps (DOC261003-B, 8 July 2026)
- Stormglass: https://stormglass.io/pricing/
- Meteosource: https://www.meteosource.com/pricing and https://www.meteosource.com/faq
- Apple: https://developer.apple.com/weatherkit/get-started/
- wttr.in: https://github.com/chubin/wttr.in
- Bright Sky: https://brightsky.dev/

### Inferences
- The owner's key rule eliminates every commercial provider before volume does. Even the most generous shared quota (OpenWeatherMap's 1M/month, about 33k/day) is below the 10,000-user case at 3–4 calls/user/day.
- Visual Crossing is the only provider whose terms describe Minhad's exact architecture (per-install keyless calls by a free, non-commercial app). Its value as a third, independent blend depends on (a) written approval and (b) whether it accepts a voluntary tip as "genuinely free, non-commercial". Its page does not say.
- 7Timer! adds nothing over Open-Meteo's GFS. Its value is only as an independent last-resort host. Its 2012 documentation asks developers to notify the author, which the owner would have to do.

### Gaps
- Several primary pages could not be read: Pirate Weather plans, Tomorrow.io pricing (404) and support (403), AccuWeather packages (403), Stormglass terms (404), Meteomatics free account (404), Meteosource terms (404). Those rows rely on the readable pages or on search snippets, as marked.
- Visual Crossing's keyless rate allowance is unpublished, and the approval process was not explored (no contact allowed).

---

## 5. Raw model data a phone could read without a server

### Takeaway
Raw GRIB on a phone is impractical:
- **GFS:** about 0.6–1 GB per point refresh via `.idx` byte ranges, because each message must be fully decoded.
- **ECMWF open data:** about 290 MB per point refresh.
- **NOMADS:** its filter is tiny per request but needs one request per forecast hour, under a 120 hits/min per-IP cap with a 10-second-spacing request.

Two forms are realistic:
- **DWD MOSMIX_L single-station files:** about 10–14 KB per refresh, CC BY 4.0, about 5,400–6,000 stations worldwide including Dubai, Abu Dhabi, Riyadh, Cairo, Jakarta and Karachi. Station-based, ICON+IFS statistical blend, 240 h.
- **Open-Meteo's own `.om` files on AWS:** about 30 KB–1 MB per point, CC BY 4.0. Undocumented for client use; GPL-2.0 reader; files overwritten in place.

### Cited Findings
(Sub-agent; measured items are its own small reads, 8–9 Dec 2026.)

**NOMADS grib filter**
- How it works: "repackages Grib2 files based on the user-selected area subset"; one request = one model file = one forecast hour (https://nomads.ncep.noaa.gov/info.php?page=gribfilter).
- Measured: 3 variables, 3×3 points → 558 bytes in 0.48 s.
- Limits:
  - "restrict individual user access to 120 hits/minute … applied as a sum of hits per user Internet Protocol (IP) address" (SCN 21-32, https://www.weather.gov/media/notification/pdf2/scn21-32nomad_changes.pdf);
  - "include a 10 second wait between fetches … the server may mistake excessive requests as denial-of-service attack and block the user" (grib filter help).
- NWS data is "in the public domain … may be used without charge for any lawful purpose" (https://www.weather.gov/disclaimer).
- Computed: GFS needs 209 requests per point refresh.

**NOAA NODD (AWS, Google, Azure)**
- Terms: "open to the public and can be used as desired" (https://registry.opendata.aws/noaa-gfs-bdp-pds/); "no use restrictions", "no egress charges" (https://www.noaa.gov/node/5943).
- Measured:
  - a GFS 0.25° file is about 485–518 MB, with a 31–40 KB `.idx`;
  - one global field is 358–994 KB (2 m temperature 864 KB);
  - packing is template 5.3, so the whole field must be decoded.
- Computed: about 1 GB per point refresh for 7 variables × 209 steps.

**Cloud-optimised copies**
- dynamical.org Icechunk/Zarr (CC BY 4.0, https://dynamical.org/catalog/noaa-gfs-forecast/): chunks of 5.9 MiB uncompressed, so about 12 MiB per variable per point. "data.dynamical.org access ends September 30, 2026". No Android Icechunk client was found.
- HRRR-Zarr (Utah): US only.

**ECMWF open data**
- Licence: since 1 Oct 2025 "entire Real-time Catalogue open to all", CC BY 4.0. But "A free and open subset … is published online … at 25 km resolution" (https://www.ecmwf.int/node/29497).
- **New since 20 Oct 2026:** "A finer 0.1° resolution is now published alongside the existing 0.25°, for the IFS streams", about 2 h after the 0.25° data (https://www.ecmwf.int/en/forecasts/datasets/open-data).
- Steps: IFS 0–144 h 3-hourly then 6-hourly to 360 h (00/12z); AIFS 0–360 h 6-hourly. Rolling 12 runs.
- Limit: "limited to between 500 and 2000 simultaneous connections".
- Index files: JSON `_offset`/`_length` per field, so single-field byte ranges are possible (https://confluence.ecmwf.int/x/_5z9Kw).
- Mirrors: AWS `ecmwf-forecasts`, Google; Azure needs a SAS token.
- Measured:
  - one 0.25° field is about 310–740 KB (CCSDS, template 5.42);
  - one 0.1° 2 m temperature field is 1.37 MB.
- Computed: about 290 MB per point refresh.

**Open-Meteo open data on AWS** (`s3://openmeteo`, https://registry.opendata.aws/open-meteo/, CC BY 4.0, hourly updates)
- Chunks "typically range from 1–4 KiB".
- Measured: `ecmwf_ifs025/temperature_2m/chunk_1600.om` is 54.9 MB; chunk shape 1×29×104; lookup table 56 KB.
- Reader library `om-file-format` is **GPL-2.0**, with no Java/Kotlin binding (https://github.com/open-meteo/om-file-format).
- Direct-access instructions are "upcoming" (https://github.com/open-meteo/open-data).
- Per-source licences (https://open-meteo.com/en/licence): UK Met Office is CC BY-SA; NOAA, Météo-France and JMA have their own terms.

**DWD open data**
- Licence: CC BY 4.0, source credit required: "Ist der DWD als Quelle identifizierbar, muss ein Quellenvermerk angebracht werden" (https://www.dwd.de/DE/service/rechtliche_hinweise/rechtliche_hinweise_node.html).
- "Access is granted without registration"; no stated rate limit; IPs kept up to 7 days (https://opendata.dwd.de/README.txt).
- **ICON GRIB path changed:** `/weather/nwp/icon/grib/` now returns 404. Data is under `/weather/nwp/v1/m/icon/p/…` (measured; no announcement found).
- **MOSMIX:** "about 5400 locations around the world", "up to +240h", "MOSMIX_L (4x daily, 115 parameters)", from ICON and IFS (https://www.dwd.de/EN/ourservices/met_application_mosmix/met_application_mosmix.html).
  - Measured: a single-station KMZ is about 10–14 KB, and unzips to about 344 KB of KML (Dubai: 114 elements, 247 hourly steps).
  - Stations found: Dubai 41194 and F9751, Abu Dhabi 41216 and 41217, Riyadh 40438 and 40437, Cairo 62366, Jakarta 96749, Karachi 41780; 250 stations in 12–42°N, 25–63°E.

### Inferences
- For Minhad, none of the raw routes beats Open-Meteo plus MET as a primary source.
- **MOSMIX** is the only raw product that is both phone-sized and clearly licensed for direct use (CC BY 4.0, no registration, no stated limit). It is a statistically post-processed point forecast, often more accurate at its stations than raw model grid points. MOS is generally designed for that, but this research did not measure it.
  - It is a credible **third independent source** for users near one of about 5,400 stations (airports and major cities in the Muslim world).
  - Costs to the app: a station-picker by distance, KMZ (zip) plus KML parsing, and a DWD credit line.
  - Whether DWD's server welcomes millions of phones polling it is not stated. Its README states no limit.
- Open-Meteo's `.om` route is technically feasible but undocumented for clients, GPL-encumbered (Minhad's licence would matter), and less robust than the API. Not recommended.

### Gaps
- MOSMIX's suitability for app-scale direct polling: no DWD statement either way.
- Compressed Zarr chunk sizes were not documented.
- ECMWF's "500–2000 simultaneous connections" is not stated as per-user or global.

---

## 6. Changes in 2025–2026 across these services

### Takeaway
The free landscape shifted in three ways:
- **Free tiers shrank or disappeared:** AccuWeather moved to a 14-day trial; OpenWeatherMap One Call needs payment details; Google's $200 credit became 10k free events a month.
- **New keyless options appeared, but with conditions:** Visual Crossing's keyless tier (Oct 2026); ECMWF went fully open under CC BY 4.0 (Oct 2025) and added 0.1° open data (Oct 2026).
- **Several models were retired:** BOM ACCESS (Jun 2025), KMA GDPS (Mar 2026), GeoSphere AROME (Nov 2026), and NOAA NAM, replaced by RRFS (Nov 2026).

Open-Meteo's free terms are unchanged in substance, plus a stated 300k/month cap, and its founder says the free API will continue.

### Cited Findings

**Open-Meteo**
- Free tier now also states "300.000 calls / month" (https://open-meteo.com/en/pricing).
- No cheaper tier: "unlikely that we will introduce a cheaper subscription tier" (issue #2219, 18 Oct 2026, https://github.com/open-meteo/open-meteo/issues/2219).
- "I intent to continue running the free API service as is" (https://news.ycombinator.com/item?id=46591888).

**Models discontinued in Open-Meteo**
- BOM ACCESS-G "discontinued 2025-06-26";
- KMA GDPS "2026-03-31";
- GeoSphere AROME Austria "2026-11-04";
- NAM "no updates since 2026-11-01";
- new: AIGFS and HGEFS (archived from 2026-01-07), Google WeatherNext 2 ensemble.
- Source: https://open-meteo.com/en/docs and the historical-forecast and ensemble pages.

**MET Norway**
- `apparent_air_temperature` added to Locationforecast on 2026-08-31 and to Nowcast on 2026-09-07 (changelogs above).
- Terms revised 2026-11-05 (036_WEATHER.md), including the "human in authority" acceptance clause.

**ECMWF**
- Whole catalogue CC BY 4.0 from 1 Oct 2025 (https://www.ecmwf.int/node/29497).
- 0.1° IFS open data from 20 Oct 2026 (https://www.ecmwf.int/en/forecasts/datasets/open-data). Sub-agent.

**NOAA**
- RRFS replaced NAM, SREF, HiresW and HREF "Effective Tuesday, November 3, 2026" (https://www.weather.gov/media/notification/pdf_2026/scn26-89_RRFS_Downstream.pdf).
- GFS v17 is "now planned for late 2027", with directory changes (https://www.weather.gov/media/notification/pdf_2026/pns26-29_Updated_Science_for_GFSv17_aaa.pdf). Sub-agent.

**DWD**
- ICON GRIB path moved to `/weather/nwp/v1/…`; the old path returns 404 (sub-agent, measured).

**Visual Crossing**
- Keyless free API page dated 28 Oct 2026; terms "Updated November 2026" (URLs in §4). Sub-agent.

**OpenWeatherMap**
- One Call 2.5 "deprecated in June 2024" (https://openweathermap.org/one-call-1-deprecated.md).
- One Call 4.0 launched 11 Jun 2026 (https://openweather.co.uk/blog/post/one-call-api-40-now-live).
- 3.0 is "planned for deprecation in the near future". Sub-agent.

**AccuWeather**
- Free access is now a 14-day trial; terms "Last modified on December 2, 2026" (https://developer.accuweather.com/documentation/overview). Sub-agent; the retirement of old free accounts is from a search snippet only.

**Google Weather API**
- Preview 8 Apr 2025, GA 30 Jun 2025, alerts GA 18 Nov 2025 (https://developers.google.com/maps/documentation/weather/release-notes).
- From 1 Mar 2025: "replaced the USD $200 monthly credit with free monthly calls per SKU" (https://mapsplatform.google.com/pricing/). Sub-agent.

**Others (sub-agent)**
- Tomorrow.io terms updated 28 Oct 2026, with self-signup accounts non-commercial.
- Xweather service description 8 Jul 2026 ("Developer tier is for non-commercial use only").
- Weatherbit terms 1 May 2025.

**dynamical.org**
- data.dynamical.org URLs ended 30 Sep 2026 (https://dynamical.org/catalog/noaa-gfs-forecast/). Sub-agent.

### Inferences
- The trend favours Minhad's two keyless, institution-backed sources: MET Norway, a government agency, and Open-Meteo, which is open source with an AWS open-data mirror and self-hostable.
- Commercial free tiers are getting smaller and more often tied to a card. Nothing in 2025–2026 opened a keyed commercial API to serverless, zero-cost, popular apps.

### Gaps
- No 2025–2026 Open-Meteo blog posts were found (the Substack archive was not indexed).
- The Meteomatics free tier's status in 2026 is unclear (pages 404).

---

## 7. Catalogue verdict for Minhad (the objective: which sources, in what order)

### Takeaway
Recommended stack, no server, no money, no shared keys:
1. **Open-Meteo Forecast API** as primary worldwide (`best_match` = ECMWF IFS in Minhad's main markets), plus its **Air Quality API** for dust, AOD and AQI.
   - Only after the owner obtains written confirmation from Open-Meteo that a free, ad-free app with a voluntary tip may call it from each device at the expected scale.
2. **MET Norway Locationforecast `complete`** as the automatic fallback (on 429, 5xx or block), and as the primary source in the Nordic area. Within MET's terms (UA with contact, `Expires`, 3-hour re-request rule, foreground only).
3. Optional third source: **DWD MOSMIX_L** for users near one of about 5,400 stations, as an independent "second opinion" (CC BY 4.0, about 12 KB per refresh).
4. Country-specific keyless sources where they exist, shown only in that country, e.g. Bright Sky / DWD for Germany. Other notes in this folder cover the national services; Breezy Weather's list is a useful map of keyless national APIs: https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md.
5. **Visual Crossing keyless** only if the owner gets its written approval.

Everything keyed (WeatherAPI, Tomorrow.io, OpenWeatherMap, AccuWeather, Weatherbit, Meteoblue, Google, Xweather, Stormglass, Meteomatics, Meteosource, Pirate Weather, WeatherKit) is **OUT**. Raw GRIB is **OUT**.

### Cited Findings
- Each component's evidence is in §1–§6 above.
- Attribution that would be required on screen:
  - "Weather data by Open-Meteo.com" with a link next to the data (https://open-meteo.com/en/licence);
  - a CAMS credit for air quality (https://open-meteo.com/en/docs/air-quality-api);
  - "Data from MET Norway" (CC BY 4.0, 036_WEATHER.md);
  - a DWD "Quellenvermerk" for MOSMIX (https://www.dwd.de/DE/service/rechtliche_hinweise/rechtliche_hinweise_node.html);
  - Open-Meteo's licence page also lists per-model sources: UK Met Office CC BY-SA; JMA, NOAA and Météo-France under their own pages. If Minhad shows a named non-ECMWF model, that source's terms matter too.

### Inferences
- **Load arithmetic.** 1,000,000 daily users × 3 requests × about 1–1.5 weighted calls = 3–4.5 million Open-Meteo calls a day. Per IP that is trivial; per application it is 300–450× the README's "contact us" threshold. This is the single biggest uncertainty in the whole plan, and only Open-Meteo can resolve it.
- **Engineering to reduce load and risk.**
  - Snap the position to 0.05° (as 036_WEATHER.md proposes).
  - Cache per cell, and respect a 1–3 hour freshness. One request returning hourly plus daily for 7–10 days covers the whole UI.
  - Never fetch on the hour; add random jitter.
  - Keep ≤10 variables per call where possible.
  - Fall back to MET on 429.
  - Store the last good forecast so the app degrades gracefully.
- **Competing with Apple or Samsung Weather.** Their edges (minute-by-minute radar nowcasts, observed current conditions, severe-weather alerts) are not available from free worldwide sources outside Europe and North America (15-minute data native only there; MET Nowcast is Nordic only). Minhad should present the forecast honestly, and use "model agreement" across `models=` as a confidence cue, at a call-cost premium, rather than claim minute-level precision.

### Gaps
- Written terms from Open-Meteo for an app at this scale: unresolved, and only the owner can ask.
- No accuracy comparison between Open-Meteo `best_match`, MET and MOSMIX at Gulf points. See the accuracy note in this folder; one Dubai sample differed by 2.2 °C between MET and Open-Meteo, which proves nothing alone.
