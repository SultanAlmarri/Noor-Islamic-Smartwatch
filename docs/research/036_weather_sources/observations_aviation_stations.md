# Free sources of real observed weather (aviation, station networks, air quality, lightning) for a serverless phone app

Scope and method. All pages below were read on 9 December 2026 (Dubai date; the servers' clocks said 8 December 23:30–23:45 UTC). Quotes are as returned by the page fetch. Starting point: Minhad's own `docs/research/036_WEATHER.md` (7 Dec 2026), which left open whether aviationweather.gov's "100 requests per minute" is per IP or global.

Test requests made (9 in total, User-Agent `Minhad-research/1.0`, no keys, no sign-ups):
1. `https://aviationweather.gov/api/data/metar?ids=OMDB&format=json&hours=2` → 200, 1,168 bytes, three OMDB METARs (latest `METAR OMDB 082300Z 13005KT 090V160 CAVOK 25/17 Q1010 NOSIG`). Headers: `Cache-control: max-age=60`, `ETag`, `x-azure-ref` (Azure Front Door CDN), **no rate-limit headers** (no `X-RateLimit-*`, no `Retry-After`).
2. `https://aviationweather.gov/api/data/stationinfo?bbox=16,34,30,60&format=json` → 200, 20,542 bytes, 104 stations; `Cache-control: max-age=300`; no rate-limit headers.
3. `https://aviationweather.gov/api/data/metar?bbox=16,34,30,60&hours=3&format=json` → 145 reports from 45 stations (38 in the six Gulf states).
4–5. `https://tgftp.nws.noaa.gov/data/observations/metar/stations/OMDB.TXT` (HEAD + GET) → 200, 70 bytes, the same 23:00Z OMDB METAR; Apache, `Cache-Control: no-cache, private`, `Last-Modified`; no rate-limit headers.
6. HEAD `https://aviationweather.gov/data/cache/metars.cache.csv.gz` → 200, 242,798 bytes (all current METARs worldwide, gzipped), `Last-Modified` 1 minute earlier, `Cache-Control: max-age=30`.
7. GET `https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson` → 200, `Access-Control-Allow-Origin: *`, `Cache-Control: public, max-age=60`.
8. `https://api.opensensemap.org/boxes?bbox=51,22,60,27&minimal=true` (UAE box) → 200, 1 box, none reporting since 1 Dec 2026.
9. `https://data.sensor.community/airrohr/v1/filter/area=25.2,55.3,100` (100 km round Dubai) → 200, 0 sensors.

---

## What each source offers, and on what terms (the catalogue)

### Takeaway
Only a handful of observation sources are keyless, documented, licence-clean and worldwide: the NOAA/AWC aviation feeds (METAR/TAF), NOAA's own files (tgftp text files, GHCNh), USGS earthquakes, and two tiny open sensor networks (openSenseMap, Sensor.Community). Almost everything else either needs a per-developer key whose terms forbid sharing it (OpenAQ, WAQI, AirNow, IQAir, Meteostat/RapidAPI, CheckWX, PurpleAir), is owner-only (Weather Underground, Ambient, Netatmo), non-commercial/research-only (Synoptic, IOC, Blitzortung), or has no retrieval API at all (WeatherCloud).

### Cited Findings

#### A. Aviation

**A1. aviationweather.gov Data API (NOAA Aviation Weather Center): METAR, TAF, PIREP/AIREP, SIGMET/AIRMET, station info**
- Variables: METAR JSON gives `temp`, `dewp`, `wdir`, `wspd`, `visib`, `altim`, `clouds`/`cover`, `rawOb` (present weather such as RA, TS, FG, BR, HZ, DU, SA is in the raw text), `fltCat`, `lat/lon/elev`, `name` — measured in test request 1. Products on the API page: METAR, TAF, PIREPs/AIREPs, SIGMETs, G-AIRMETs, AIRMETs, CWAs, station info, airport info, NAVAID data — [AWC Data API](https://aviationweather.gov/data/api/) (version label "v4.40").
- Update rate: METARs are normally hourly or half-hourly (OMDB reported at :00 and :30 in test request 1), plus SPECIs; the API's CDN caches each answer for 60 s (`max-age=60`, test 1).
- History: "The weather database currently allows access to up to the previous 30 days of data." — [AWC Data API](https://aviationweather.gov/data/api/)
- Rate limit (main page): "All requests are rate limited to 100 requests per minute." and "Exceeding request limits will result in access being blocked." — [AWC Data API](https://aviationweather.gov/data/api/)
- Rate limit (testbed page, version "v3.28"): "All requests are rate limited to 100 requests per minute and all API endpoints should not be consumed more frequently than 1 request/min per thread."; "Exceeding request limits will result in access being temporarily blockeds."; "Most endpoints return a maximum of 1,000 entries."; "Cross-origin resource sharing is not permitted at this time." — [AWC testbed Data API](https://testbed.aviationweather.gov/data/api/)
- User agent: "Set a custom user agent to prevent automated filtering inadvertently blocking valid traffic." — [AWC Data API](https://aviationweather.gov/data/api/)
- Per IP or global: **neither the API page nor the testbed page says**. The only "per" wording is "1 request/min per thread". A third-party catalogue says "Limits are enforced per source IP", but itself says the profile "has not been verified against a page the provider published" — [apis.io AWC rate limits](https://apis.io/rate-limits/aviationweather/aviationweather-rate-limits/). No rate-limit headers are sent (tests 1–3).
- Mobile apps: the API page "doesn't mention mobile apps"; the changelog page (latest "v4.40", undated) and the "Upcoming changes" page contain no entry on the Data API's limits, user agents or apps; the only Data API entry is that the old Text Data Server "was discontinued with the website upgrade in 2023 and has been replaced by the Data API" — [AWC changelog](https://aviationweather.gov/help/changelog/); [AWC upcoming changes](https://aviationweather.gov/help/upcoming/)
- Terms/licence: the API page has no data-use, commercial or redistribution terms — [AWC Data API](https://aviationweather.gov/data/api/). NWS's general disclaimer: NWS information "are in the public domain, unless specifically noted otherwise", usable "without charge for any lawful purpose", provided you do not "claim it is your own", imply endorsement, or present modified content as official; "Third-party information and imagery are used under license by the individual third-party provider." — [NWS disclaimer](https://www.weather.gov/disclaimer)
- Blocking: NWS "may find it necessary to block IP addresses or query types"; retries "to 1 minute intervals"; unblocking via sdm@noaa.gov — [NWS abusive-user block](https://www.weather.gov/abusive-user-block)
- Attribution: none required by the API page; NWS name/logo "may not be used without permission" — [NWS disclaimer](https://www.weather.gov/disclaimer)

**A2. Bulk cache files (aviationweather.gov/data/cache/)**
- "routinely updated full datasets", "Once a minute" for most cache files, "Once a day" for station listings; "All files are gzipped compressed text data"; recommended "instead of making excessively large or frequent custom queries" — [AWC Data API](https://aviationweather.gov/data/api/); [testbed](https://testbed.aviationweather.gov/data/api/)
- Size measured: `metars.cache.csv.gz` = 242,798 bytes, refreshed within the last minute, `max-age=30` (test 6).

**A3. NOAA raw METAR/TAF text files (tgftp.nws.noaa.gov)**
- One small text file per station (`/data/observations/metar/stations/OMDB.TXT`, 70 bytes: a timestamp line and the raw METAR), served by Apache with `Last-Modified`, no CDN caching (`no-cache, private`), no rate-limit headers (tests 4–5).
- No API page or documented limit found for tgftp; the NWS disclaimer and abusive-user rules above apply — [NWS disclaimer](https://www.weather.gov/disclaimer); [NWS abusive-user block](https://www.weather.gov/abusive-user-block)

**A4. Legal status of non-US METARs**
- WMO Resolution 40 (1995) Annex I's "essential" data list: six-hourly SYNOP from RBSNs, marine in-situ, aircraft reports (AMDAR, AIREP), upper-air, CLIMAT, WMC/RSMC products, severe-weather warnings, agreed satellite data. **METAR is not listed and hourly observations are not mentioned** — [WMO Res 40 Annex I](https://community.wmo.int/res-40-annex-i)
- NOAA keeps some SYNOP reports in a separate "restricted" store not to be exported or given to commercial entities making products for sale — [NCEP restricted SYNOP page, via search summary](https://www.nco.ncep.noaa.gov/pmb/docs/restricted_data/r40synop/) (not opened directly).
- Resolution 40 is superseded by the WMO Unified Data Policy (Res. 1, Cg-Ext 2021): core data are "Free and unrestricted: available for use, re-use and sharing without charge and with no conditions on use"; conditions "may be applied only to recommended data"; attribution "strongly encouraged" but not a condition; which data are core is set in the Technical Regulations (WMO-No. 49), not on the page — [WMO Unified Data Policy](https://wmo.int/wmo-unified-data-policy-resolution-res1) (page updated 19 Nov 2026).
- GBON requires hourly surface observations to be exchanged internationally (from January 2023, per ECMWF) — [WMO GBON news](https://wmo.int/node/20969); [ECMWF](https://www.ecmwf.int/node/20271) (search summaries, not opened).
- Ogimet's licence page states for coded reports (SYNOP, METAR): "the copyright are from every country or source institution", governed by WMO Resolution 40 — [Ogimet licence](https://www.ogimet.com/license.phtml)

**A5. CheckWX API**
- Free plan: "200 Daily Requests"; Station, METAR, TAF; no card needed. Paid: Starter 3,000/day, Developer 50,000, Business 250,000, Enterprise 500,000 per day; prices not readable on the page — [CheckWX pricing](https://www.checkwxapi.com/pricing)
- Terms (effective 20 Dec 2025): "You may not misuse the Services (e.g., for non-aviation purposes or unauthorized automation)."; commercial use, key embedding, rate limits and attribution not addressed — [CheckWX terms](https://www.checkwxapi.com/terms)

**A6. AVWX**
- "The basic METAR and TAF parsing services are free, but other features require monthly or yearly paid plans"; tiers hobby, pro, enterprise; "Most reports are pulled from NOAA ADDS" (i.e. aviationweather.gov) — [AVWX info](https://info.avwx.rest/). The plans page URL I tried returned 404; key terms not found.

**A7. Ogimet**
- "This is a free service in a narrow bandwidth server ... so we ask you not to abuse it."; "No any critical mission should use this data."; data "mainly from NOAA" — [Ogimet home](https://www.ogimet.com/index.phtml.en)
- Licence page: maps usable if "(c) Ogimet" stays visible and with a link; tables with a link; **no statement on automated access or commercial use**; the site carries Google AdSense — [Ogimet licence](https://www.ogimet.com/license.phtml)

#### B. Synoptic and government station data

**B1. NOAA GHCNh (successor to ISD)**
- "replaces the Integrated Surface Dataset (ISD)"; from NOAA, USAF and other national services; variables: wind, gust, temperature, dew point/wet bulb, RH, cloud, pressure, altimeter, present weather, visibility, precipitation, snow depth; bulk PSV or Parquet — [NCEI GHCNh](https://www.ncei.noaa.gov/products/global-historical-climatology-network-hourly)
- "updated daily"; by-station files `GHCNh_<station>_por.psv` and `GHCNh_<station>_<YYYY>.psv`; also on AWS Open Data — [GHCNh metadata (search summary)](https://www.ncei.noaa.gov/metadata/geoportal/rest/metadata/item/gov.noaa.ncdc:C01688/html); [AWS registry](https://registry.opendata.aws/noaa-ghcnh/)
- No use restriction or licence text on the product page — [NCEI GHCNh](https://www.ncei.noaa.gov/products/global-historical-climatology-network-hourly)

**B2. NCEI Access Data Service**
- Base `https://www.ncei.noaa.gov/access/services/data/v1`; "all the datasets are NOT available"; examples: daily-summaries, global-marine, global-summary-of-the-year; `global-hourly` not mentioned; no token, rate-limit or terms statement — [NCEI ADS docs](https://www.ncei.noaa.gov/support/access-data-service-api-user-documentation)

**B3. Meteostat**
- Licence (current): "Creative Commons Attribution 4.0 International (CC BY 4.0)"; commercial use allowed; "You must give credit to Meteostat and its meteorological data providers", example "Source: Meteostat, Deutscher Wetterdienst"; applies "only to data redistributed by Meteostat" — [Meteostat licence](https://meteostat.net/docs/license). (So the older "CC BY-NC" belief is outdated as of this reading.)
- JSON API: "Please sign up on RapidAPI to get an API key"; must subscribe to a plan; "a free plan with a hard limit of 500 requests per month"; key in `X-RapidAPI-Key` — [Meteostat API](https://meteostat.net/docs/api)
- Terms: "Meteostat may discontinue or block access to the services at any time without prior notice."; data credited to "NOAA, Deutscher Wetterdienst and Environment Canada" — [Meteostat terms](https://meteostat.net/docs/terms)
- Bulk data: not described on the pages read (gap).

**B4. WMO OSCAR/Surface** — the URL fetched showed only a test-environment shell; no API or terms read — [OSCAR](https://oscar.wmo.int/surface/) (gap).

**B5. WIS 2.0**
- Global Brokers republish notifications from all WIS2 nodes over MQTT; Global Caches download and republish the data; surface observations are mostly BUFR (encoded with ecCodes) — [ECMWF Newsletter 177](https://www.ecmwf.int/en/newsletter/177/computing/running-global-broker-part-new-wmo-data-sharing-solution); [Met Office WIS2 Global Cache datasheet](https://www.metoffice.gov.uk/binaries/content/assets/metofficegovuk/pdf/data/wis2-global-cache-on-aws-datasheet.pdf); [wis2box docs](https://wis2box.readthedocs.io/en/latest/user/public-services-setup.html) (search summaries).

#### C. Personal weather station (PWS) networks

**C1. Weather Underground / The Weather Company PWS API** — free keys only for registered, active PWS owners uploading data; ~1,500 calls/day and 30/minute; old public API retired 2019 — [Home Assistant WU PWS README (third party)](https://github.com/cytech/Home-Assistant-wundergroundpws/blob/master/README.md); [Homey forum (third party)](https://community.homey.app/t/app-pro-weather-underground-pws-app-release-4-0-11-test-4-0-12/26309.md?page=14). WU's own API-keys and data-rights pages rendered without text for me (gap).

**C2. Netatmo Weathermap (getpublicdata)** — client-credentials (password) grant deprecated October 2022; authorization-code grant required; access tokens last ~3 hours — [Home Assistant community](https://community.home-assistant.io/t/netatmo-client-credentials-grant-type-method-will-be-completely-removed/446844) (third party). Netatmo guideline: app-wide and per-user rate limits; "if you are using Netatmo Weather API for commercial purposes, please reach out" — [Netatmo guideline, via search](https://dev.netatmo.com/guideline) (page shell only; exact getpublicdata quota not confirmed).

**C3. Ambient Weather** — two keys: `applicationKey` (developer, "limited to 3 requests per second", shared) and the user's own `apiKey` ("1 request per second"); the user key gives access to that user's own devices — [Ambient Weather FAQ (search summary)](https://ambientweather.com/faqs/question/view/id/2362/); [Nango docs](https://nango.dev/docs/api-integrations/ambient-weather/connect). No public-network terms found.

**C4. CWOP / APRS / MADIS** — CWOP packets flow APRS-IS → findU → MADIS; newer MADIS ingest directly from APRSWXNET/CWOP servers — [MADIS CWOP FAQ](https://madis.ncep.noaa.gov/faq_cwop.shtml) (search summary). MADIS: "Some of the datasets are restricted to certain users." — [MADIS datasets](https://madis.ncep.noaa.gov/madis_datasets.shtml); "Redistribution of data in distribution categories other than 'full distribution' is not allowed."; mesonet providers "request that users not redistribute or place the data on web pages without notifying NOAA"; access via a Data Application Form — [MADIS restrictions](https://madis.ncep.noaa.gov/madis_restrictions.shtml)

**C5. Synoptic Data** — "Open Access (non-commercial)": "researchers and academic institutes have access to all publicly available weather and geophysical data"; commercial customers get a "14-day Free Trial"; prices by quote — [Synoptic pricing](https://synopticdata.com/pricing/)

**C6. WeatherCloud** — "No. We currently do not offer an API for data retrieval."; data older than 30 days "is private and can only be accessed by the device owner" — [WeatherCloud FAQ](https://weathercloud.net/en/faq). Only unofficial reverse-engineered clients exist — [weathercloud-js on npm](https://www.npmjs.com/package/weathercloud-js)

**C7. Meteoclimatic** — site returned 403 to the fetcher; no feed or terms read (gap).

**C8. openSenseMap** — "All published measurements are available as open data under the Public Domain Dedication and License 1.0."; "The open API provides access to all sensor data for use in other systems." — [senseBox openSenseMap](https://sensebox.de/en/opensensemap). Keyless; no documented numeric limit found ([Jentic, third party](https://jentic.com/apis/api.opensensemap.org/opensensemap)). Test 8: 1 box in the UAE, not reporting.

**C9. Sensor.Community (formerly luftdaten.info)** — `https://data.sensor.community/static/v2/data.json` ("average of all measurements per sensor of the last 5 minutes for all sensors"), `.../airrohr/v1/filter/area={lat,lon,km}`; last-minute endpoint updated every minute, 24-hour endpoint every 5 minutes; daily CSV archive; "The client needs to send a user agent header"; do not use api.sensor.community for reading — [Sensor.Community API wiki](https://github.com/opendata-stuttgart/meta/wiki/EN-APIs). Licence **not stated** there; third parties say DbCL 1.0 ([sensoto](https://sensoto.io/en/sources/luftdaten-info/)) or ODbL (a Luxembourg republication, [data.public.lu](https://data.public.lu/en/datasets/air-quality-sensor-network-for-luxembourg/)) — conflicting. sensor.community itself returned 403. Test 9: 0 sensors within 100 km of Dubai.

#### D. Air quality

**D1. OpenAQ v3** — "60 / minute", "2,000 / hour"; "API rate limits are scoped to the user API key"; "Adherence to OpenAQ Terms of Use is required, including source attribution" — [OpenAQ rate limits](https://docs.openaq.org/using-the-api/rate-limits). Terms: "An individual is permitted to register for only one API key."; "Unauthorized use of your API key, including transfer to another user, is prohibited."; attribution to OpenAQ and original sources; per-source licences vary ("sometimes under bespoke terms"); products that "substantially duplicate or directly compete with OpenAQ's core offerings" prohibited — [OpenAQ terms](https://docs.openaq.org/about/terms). Website terms last updated 5 Nov 2025 — [openaq.org/terms](https://openaq.org/terms/)

**D2. WAQI / aqicn.org** — "A valid key must be used"; "acquire your own token for all API access"; default quota "1,000 (one thousand) requests per second"; "The data can not be used in paid applications or services."; "Public usage by for-profit corporations requires explicit agreement" with WAQI; "Attribution to the World Air Quality Index Project as well as originating EPA is mandatory."; "The data can not be redistributed as cached or archived data." — [WAQI API](https://aqicn.org/api/) (page generated 2026-12-08). WAQI carries Dubai Municipality and Abu Dhabi EAD stations (e.g. H8033, H8369, H8370, H8705) — [aqicn data platform](https://aqicn.org/data-platform/api/H8705/) (search summary).

**D3. US EPA AirNow** — key shown on the Web Services page; per-service hourly cap, "the web service will not return data until the next hour" once met — [AirNow FAQ](https://docs.airnowapi.org/faq); ~500 requests/hour per key per service — [Home Assistant AirNow (third party)](https://home-assistant.io/integrations/airnow). Data Use Guidelines PDF could not be read (gap). Coverage is US-centred; Gulf coverage not shown (gap).

**D4. EEA up-to-date air quality** — viewer gives "hourly and daily information at monitoring station level" for six pollutants over "the 30 previous days"; download via the EEA datahub, no API named on the FAQ — [EEA FAQ](https://www.eea.europa.eu/en/about/contact-us/faqs/where-can-i-access-the-latest-air-quality-data-in-europe). Download service gives zipped Parquet; E2a (unverified, recent) legacy download "to be discontinued from the end of 2024" — [EEA AQ portal](https://aqportal.discomap.eea.europa.eu/download-data). Licence not found (gap). Europe only.

**D5. PurpleAir** — points-based API; new users get 1 million points; more must be bought (a forum user reported 1,000,000 points for $10); sensor owners can get free points for their own sensors — [PurpleAir community: API pricing](https://community.purpleair.com/t/api-pricing/4523); [API points for sensor owners](https://community.purpleair.com/t/api-points-for-sensor-owners/7525). Official develop site rendered no text (gap on exact terms).

**D6. IQAir AirVisual** — Community plan free: "5/minute, 500/day, 10,000/month"; Startup 100/min, 100,000/day, 1,000,000/month — [IQAir API](https://www.iqair.com/air-pollution-data-api) (search summary). Non-commercial terms not found (gap).

**D7. Gulf official air-quality data** — Dubai Municipality's Dubai Air Environment site shows real-time data hourly from 24 stations and says data are not official until validated — [Gulf News](https://gulfnews.com/amp/story/uae%2Fenvironment%2Fwebsite-to-show-real-time-air-quality-in-dubai-1.60481352); [dubaiairenvironment.dm.gov.ae](https://dubaiairenvironment.dm.gov.ae/noise) (search summaries). No documented public API found for Dubai Municipality, Dubai Pulse or EAD; their station data are reachable through WAQI's token API — [aqicn](https://aqicn.org/city/uae/abu-dhabi-city/hamdan-street/) (search summary).

#### E. Lightning

**E1. Blitzortung.org** — "All applications that use our data must be freely accessible."; they "have to retrieve their data from a separate server and not from the servers of Blitzortung.org"; "All data remain under the CC-BY-SA 4.0 license."; "The project may not represent commercial interests."; raw data "allowed only to the participants of the project or to those we explicitly have allowed it"; "The source of the data must be clearly identified."; data may not be used for storm warning systems — [Blitzortung contact/terms](http://www.blitzortung.org/en/contact.php). Raw sferics only for station owners, "for all non-commercial purposes"; "There are no fees, terms and conditions, and no contracts." — [Blitzortung cover your area](https://www.blitzortung.org/en/cover_your_area.php). Recent forum threads show apps asking for written approval — [forum thread 4247](https://forum.blitzortung.org/showthread.php?tid=4247).

**E2. NOAA GOES GLM** — GOES-19 bucket `noaa-goes19` (AWS us-east-1), prefix `GLM-L2-LCFA`, NetCDF files every ~20 s; "20 sec product latency"; Provisional maturity 13 Mar 2025 — [GLM19 provisional PS-PVR](https://noaasis.noaa.gov/pdf/ps-pvr/goes19/GLM/Provisional/GLM19_PROV_PS-PVR_13Mar2025.pdf); [Earth2Studio GOESGLM docs](https://nvidia.github.io/earth2studio/main/modules/generated/data/dataframe/GOESGLM/) (search summaries).

**E3. EUMETSAT MTG Lightning Imager (LI)** — operational dissemination since 31 Oct 2024; LFL product = flash points (time, lat, lon, radiance) — [EUMETSAT](https://eumetsat.int/first-dissemination-operational-data-meteosat-third-generation) (search summary). Data Store access needs EUMETSAT credentials — [Earth2Studio MeteosatLI](https://nvidia.github.io/earth2studio/1.0.0/modules/generated/data/dataframe/MeteosatLI/). EUMETSAT Data Policy amended 25 Nov 2025 mentions a CC-BY-4.0 category and licensed "Recommended Data" — [EUMETSAT data policy PDF, Jan 2026](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf) (search snippet only; PDF is encrypted, eumetsat.int returned 403).

#### F. Others

**F1. USGS earthquakes** — keyless GeoJSON summary feeds; test 7: `Access-Control-Allow-Origin: *`, `Cache-Control: public, max-age=60`, refreshed each minute. (USGS licence page not read; US federal data is generally public domain — inference.)

**F2. NOAA CO-OPS (tides and currents)** — products include water_level, air_temperature, water_temperature, wind, air_pressure, visibility, humidity, predictions; no key; optional `application` parameter; throttles "a single customer during heavy load", suggests sleeps between calls; 1-minute data limited to 4 days per request — [CO-OPS Data API](https://api.tidesandcurrents.noaa.gov/api/prod/). All examples are US stations (coverage effectively US).

**F3. IOC Sea Level Station Monitoring Facility** — "Data and products available on this web-site may not be used for any commercial purposes."; "has not undergone any quality control"; data under the IOC Oceanographic Data Exchange Policy; citation to VLIZ/IOC, DOI 10.14284/482; no statement on automated access — [IOC SLSMF disclaimer](https://www.ioc-sealevelmonitoring.org/disclaimer.php)

**G. What Breezy Weather (open-source Android weather app) uses for "current"** — national services (DWD via Bright Sky, ECCC, FMI, JMA, NWS, HKO, etc.) and Open-Meteo; **no METAR, PWS, WAQI, OpenAQ, Netatmo or lightning source** is listed — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

### Inferences
- Verdict table for Minhad (free, no server, no shared key, 10k–1M daily users):

| Source | Key? | Licence/commercial | Direct from phone at scale | Verdict |
|---|---|---|---|---|
| aviationweather.gov Data API (METAR/TAF/station) | none | US gov public domain; non-US METAR status not stated | Allowed technically; whether 100/min is per IP is undocumented | **Best candidate; owner should ask AWC in writing before relying on it** |
| AWC cache files | none | same | 240 KB per pull is too heavy per phone | Not for phones |
| tgftp per-station METAR/TAF text | none | public domain (NWS disclaimer) | Tiny files, no documented limit | **Good fallback/alternative** to the API |
| CheckWX | per-dev key | "non-aviation purposes" = misuse | 200/day | No |
| AVWX | key | paid beyond basic | — | No |
| Ogimet | none | asks not to abuse; ads site; no API terms | Not a documented API | No (would be scraping) |
| GHCNh | none | US gov | Daily updates, big PSV files | Accuracy studies only (offline) |
| Meteostat API | RapidAPI key | CC BY 4.0 | 500/month total | No (bulk data maybe for offline studies) |
| WIS 2.0 | none / MQTT | core data free | BUFR over MQTT firehose | No |
| WU, Ambient, Netatmo | owner/user keys | owner-centred | Each user would need own account | Only as "connect your own station" |
| CWOP/MADIS | application | restricted redistribution | — | No |
| Synoptic | token | non-commercial research | — | No |
| WeatherCloud | — | no API | — | No |
| openSenseMap | none | PDDL (public domain) | Keyless, but ~0 Gulf stations | Optional extra outside Gulf |
| Sensor.Community | none | licence unclear (DbCL/ODbL claims) | Keyless; 0 sensors near Dubai | Optional extra (Europe), after confirming licence |
| OpenAQ v3 | per-person key, no transfer | per-source | 60/min per key | No (shared key forbidden) |
| WAQI | per-user token | not in "paid applications"; no cached redistribution | Quota generous but one token per app | Probably no without WAQI's written OK (see Q3) |
| AirNow | key | US gov | ~500/hour per key | No |
| EEA | none | not found | bulk Parquet | No (Europe-only, needs server) |
| PurpleAir | paid points | — | — | No |
| IQAir Community | key | not found | 10,000/month | No |
| Blitzortung | — | CC BY-SA but must use own server, no warnings | Forbidden from Blitzortung servers | No |
| GOES GLM | none (S3) | US gov | 20 s NetCDF files, Americas only | No (no Gulf coverage; needs server to reduce) |
| MTG LI | EUMETSAT login | policy unclear | — | No |
| USGS quakes | none | US gov | CORS open, 60 s cache | Yes (optional extra) |
| NOAA CO-OPS | none | US gov | US-only | US-only extra |
| IOC SLSMF | none | non-commercial only | — | Probably yes for a free app, but no API terms; low value |

- GOES-East/West are geostationary over the Americas (75.2°W / 137.2°W), so GLM cannot see the Gulf; MTG (0°) can see the Gulf near its disk edge. (From general knowledge of satellite positions, not from a page read today.)
- Because AWC answers are CDN-cached for 60 s (`max-age=60`, Azure Front Door), identical URLs requested by many phones (e.g. `ids=OMDB`) would likely be absorbed by the CDN edge rather than the origin, which reduces load whatever the limit's scope. This is an inference from headers, not a stated policy.

### Gaps
- Whether AWC's 100 requests/minute is per IP, per user agent or global: not documented anywhere I could read; no rate-limit headers to infer from. Only AWC can answer (owner should ask; agents must not contact them).
- Whether hourly METARs from non-US states are "core" data under the WMO Unified Data Policy (WMO-No. 49 annex not read); METARs are exchanged mainly under ICAO Annex 3 rules (not verified).
- Netatmo getpublicdata exact quota and terms; WU data-rights text; PurpleAir official terms; IQAir terms; AirNow data-use guidelines PDF; EEA licence; Meteostat bulk endpoints; Meteoclimatic feeds; OSCAR/Surface API; EUMETSAT LI licence — pages were JS shells, 403s, or encrypted PDFs.
- GHCNh real latency (only "updated daily").

---

## Which observation sources can legally and practically be called from every phone directly, worldwide?

### Takeaway
Realistically only NOAA's aviation data (aviationweather.gov API, or the tgftp per-station text files) gives worldwide, keyless, licence-clean real observations that a phone can fetch itself — and even that rests on an undocumented reading of AWC's "100 requests per minute". USGS earthquakes is the only other clean keyless worldwide feed; openSenseMap/Sensor.Community are keyless but nearly empty outside Europe.

### Cited Findings
- AWC API: keyless, JSON, worldwide METAR/TAF, 30 days of history, asks for a custom user agent, limit 100/min with scope unstated, blocking on excess — [AWC Data API](https://aviationweather.gov/data/api/); [testbed](https://testbed.aviationweather.gov/data/api/)
- NWS data are public domain, usable for any lawful purpose without charge — [NWS disclaimer](https://www.weather.gov/disclaimer)
- tgftp serves one raw METAR per station file (tests 4–5); NWS may block IPs that impact service — [NWS abusive-user block](https://www.weather.gov/abusive-user-block)
- USGS feeds: keyless, CORS `*`, 60 s cache (test 7).
- openSenseMap PDDL, keyless — [senseBox](https://sensebox.de/en/opensensemap); Sensor.Community keyless, asks for a contactable UA — [API wiki](https://github.com/opendata-stuttgart/meta/wiki/EN-APIs)
- Shared-key sources explicitly forbid or constrain sharing: OpenAQ "transfer to another user, is prohibited" — [OpenAQ terms](https://docs.openaq.org/about/terms); WAQI "acquire your own token" — [WAQI API](https://aqicn.org/api/); Meteostat free plan 500/month — [Meteostat API](https://meteostat.net/docs/api); CheckWX 200/day and "non-aviation purposes" — [CheckWX](https://www.checkwxapi.com/pricing), [terms](https://www.checkwxapi.com/terms)

### Inferences
- If AWC's limit is global, 100/min = 144,000/day, which a 100k-user app fetching a few METARs per open would exceed; if per IP (the norm for a keyless CDN-fronted API, and what a third-party catalogue assumes), each phone is far under it. The design should in any case: request only the nearest 1–3 stations, honour the 60 s cache (never more often than every ~10–30 minutes per station, since METARs change half-hourly/hourly), send `Minhad/<version> (contact)` as UA, and back off on 429/403.
- tgftp per-station files are a lighter-weight, equally public alternative (70 bytes each), though they carry only the latest report (no 30-day history), so "earlier today" would need the app to keep its own fetches or use the AWC API's `hours=` parameter.
- For "checking forecasts", METARs are ideal (temperature, dew point, wind, cloud, visibility, weather) at airports; for "now", they represent the airport, which can be tens of km from the user.

### Gaps
- AWC rate-limit scope and stance on mobile apps (undocumented; ask AWC).
- Whether NOAA would object to very many phones hitting tgftp (no published policy beyond the generic NWS notice).

---

## In the Gulf (UAE, Saudi Arabia, Qatar, Oman, Kuwait, Bahrain): how many METAR stations are there, and are there other public observation sources?

### Takeaway
AWC lists 70 METAR stations in the six Gulf states (SA 35, AE 16, OM 12, KW 3, QA 3, BH 1), and 38 of them reported in a 3-hour window at night (03:30 Dubai). Other public observation sources in the Gulf are thin: official air-quality networks in Dubai (24 stations) and Abu Dhabi exist but are only machine-readable through WAQI's token API; open PWS/sensor networks are essentially empty there.

### Cited Findings
- Station list (test 2, `stationinfo` bbox 16–34°N, 34–60°E, read 9 Dec 2026 03:33 Dubai): AE 16 (OMAA, OMAB, OMAD, OMAH, OMAJ, OMAL, OMAM, OMDB, OMDL, OMDM, OMDW, OMFJ, OMLW [no site type], OMRK, OMSJ, OMSN); SA 35 (incl. OERK, OEJN, OEMA, OEMK Makkah, OEDF, OEDR …); OM 12 (OOMS, OOSA, OODQ, OOKB, OOSH, OOSR, OOTH, OOSQ, OOBR, OOMA, OOAD, OOFD); KW 3 (OKBK, OKKK, OKAS); QA 3 (OTHH, OTBD, OTBH); BH 1 (OBBI). Source: [AWC stationinfo API](https://aviationweather.gov/data/api/) via test request 2.
- METARs actually received in the previous 3 hours (test 3, ~23:30 UTC): 38 Gulf stations — OBBI; 25 Saudi (OEAH, OEAO, OEBA, OEBH, OEDM, OEDR, OEGN, OEGS, OEHL, OEJN, OEKM, OEMA, OENG, OEPA, OEPS, OERF, OERK, OESH, OESK, OETB, OETF, OEWD, OEWJ, OEYN); KW 2 (OKAS, OKKK); AE 5 (OMAA, OMAL, OMDB, OMFJ, OMRK); OM 5 (OOAD, OODQ, OOKB, OOMS, OOSA); QA 1 (OTHH). Several listed UAE stations (OMDW, OMSJ, OMAD, military/offshore sites) had no report in that window.
- Dubai Municipality: real-time hourly data from 24 stations on its Dubai Air Environment site, "not official until validated" — [Gulf News](https://gulfnews.com/amp/story/uae%2Fenvironment%2Fwebsite-to-show-real-time-air-quality-in-dubai-1.60481352) (search summary)
- Dubai Municipality and Abu Dhabi EAD stations appear on WAQI's token API — [aqicn data platform](https://aqicn.org/data-platform/api/H8705/) (search summary)
- openSenseMap: 1 box in the UAE box, not reporting since 1 Dec (test 8). Sensor.Community: 0 sensors within 100 km of Dubai (test 9).
- Blitzortung's own coverage requires local stations; data use restricted as above — [Blitzortung](http://www.blitzortung.org/en/contact.php)

### Inferences
- In the UAE, airport METARs cover the coastal belt (Abu Dhabi, Dubai, Sharjah, RAK, Fujairah, Al Ain) reasonably, but many reports are absent at night or sporadic; a Dubai user's nearest live station is OMDB (~5–30 km for most of the city). Inland desert and mountain users are far from any station.
- Makkah (OEMK) and Madinah (OEMA) have METAR stations: useful for pilgrims.
- Counts are a single night-time snapshot; daytime counts would likely be higher (not measured).

### Gaps
- National met services' own public APIs (UAE NCM, Saudi NCM, Qatar, Oman, Kuwait, Bahrain) were not researched; I found no documented public observation API in passing.
- Daytime and 24-hour reporting counts per Gulf station not measured.
- Whether EAD or Dubai Pulse offer a documented API (not found).

---

## Which free PWS or air-quality networks allow use inside a free app without a server?

### Takeaway
None of the major PWS or air-quality networks offers keyless, licence-clean, worldwide access suitable for a free app without a server, except openSenseMap (public domain) and, with a licence check, Sensor.Community — both useful in Europe and nearly empty in the Gulf. WAQI is the only route to Gulf official air-quality data, but its terms require each user to have their own token and forbid paid apps; Minhad's free status helps, but a shared embedded token needs WAQI's explicit agreement.

### Cited Findings
- openSenseMap: PDDL 1.0, open API — [senseBox](https://sensebox.de/en/opensensemap)
- Sensor.Community: keyless endpoints, UA required; licence not stated by the project; third parties say DbCL or ODbL — [API wiki](https://github.com/opendata-stuttgart/meta/wiki/EN-APIs); [sensoto](https://sensoto.io/en/sources/luftdaten-info/); [data.public.lu](https://data.public.lu/en/datasets/air-quality-sensor-network-for-luxembourg/)
- WAQI: own token required; "can not be used in paid applications"; attribution to WAQI and the originating agency; no cached/archived redistribution; for-profit public use needs agreement — [WAQI API](https://aqicn.org/api/)
- OpenAQ: one key per individual, no transfer, 60/min per key — [OpenAQ terms](https://docs.openaq.org/about/terms); [rate limits](https://docs.openaq.org/using-the-api/rate-limits)
- IQAir free 10,000 calls/month — [IQAir](https://www.iqair.com/air-pollution-data-api); PurpleAir paid points — [PurpleAir community](https://community.purpleair.com/t/api-pricing/4523); AirNow per-key hourly caps — [AirNow FAQ](https://docs.airnowapi.org/faq)
- WU keys for PWS owners only (~1,500/day) — [Home Assistant WU PWS README](https://github.com/cytech/Home-Assistant-wundergroundpws/blob/master/README.md); Netatmo needs authorization-code OAuth — [HA community](https://community.home-assistant.io/t/netatmo-client-credentials-grant-type-method-will-be-completely-removed/446844); Ambient needs the user's own apiKey — [Ambient FAQ](https://ambientweather.com/faqs/question/view/id/2362/); WeatherCloud has no retrieval API — [FAQ](https://weathercloud.net/en/faq); Synoptic open access is non-commercial research — [Synoptic pricing](https://synopticdata.com/pricing/); MADIS restricts redistribution — [MADIS restrictions](https://madis.ncep.noaa.gov/madis_restrictions.shtml)

### Inferences
- A "bring your own key/station" option (WU, Ambient, Netatmo, PurpleAir owner keys) is legal and serverless — the user pastes their own key or signs in — but serves only station owners.
- For Gulf air quality without a server, the honest path is: model data (CAMS via Open-Meteo, covered in 036_WEATHER.md) plus, if WAQI agrees in writing, WAQI station readings with its attribution. Asking each user to obtain their own WAQI token is legal but unrealistic for most users.
- Minhad being free with only a voluntary tip likely satisfies WAQI's "not paid applications" condition, but the per-user token rule is the real blocker.

### Gaps
- Sensor.Community's official licence statement (site returned 403).
- WAQI's position on a single token embedded in a free app (needs the owner's own enquiry).
- Exact Netatmo getpublicdata quotas and whether public-data display in third-party apps is allowed.
