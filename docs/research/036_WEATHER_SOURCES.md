# Free public data can power Minhad's weather

*Research report, 9 December 2026. It builds on the earlier source research for the Real weather sky (MET Norway, Open-Meteo, CAMS, METAR) and on the owner's decisions of 7 and 9 December 2026: MET Norway's terms read and accepted, no server, every free source wanted.*

## In plain words

**Yes: free sources can give Minhad almost everything the world's top weather apps show, and the forecast itself can come from the same place the best apps get theirs.** The world's leading global forecast is made by the European centre ECMWF. Two free services pass it on to any phone, with no key and no bill: **Open-Meteo**, the richest free weather service in the world, and **MET Norway**, whose terms you accepted today. Around that core sit free extras. The German weather service publishes corrected forecasts for about 5,400 places worldwide, Dubai and Abu Dhabi airports among them. National weather services in the US, Canada, much of Europe, Indonesia, Malaysia, Hong Kong and Japan publish their own data. The World Meteorological Organization (WMO) carries official warnings and official city forecasts. EUMETSAT and NASA supply live satellite pictures, and OpenFreeMap supplies the map. Every request goes from the user's phone straight to the source. You pay nothing.

**For Dubai and the Gulf the picture is thinner, and the reason is official, not technical.** The UAE's National Center of Meteorology (NCM) publishes no open feed of forecasts, warnings or radar. Minhad can still show NCM's official daily forecast for Dubai, Abu Dhabi and Ras Al Khaimah, which reaches the world through the WMO. It can also show the German service's corrected forecast for Dubai and Abu Dhabi airports, live airport weather reports, live satellite pictures of cloud and dust, and a dust forecast. Saudi Arabia, Kuwait, Qatar, Bahrain and Oman publish their warnings openly, so users in those countries get official alerts. **What no free source has for the Gulf is rain radar, minute-by-minute rain, pollen, and any UAE warning.** Apple Weather does not have next-hour rain or official warnings in the UAE either.

**Some things stay impossible under your four rules, everywhere or in most places.** Rain radar exists free only in the US, Canada and Germany. "Rain starts in 12 minutes" is real only in central Europe, the US and the Nordic countries. Pollen is free only in Europe. Live lightning alerts are not allowed. Official air-quality stations in the Gulf can only be reached with a key you may not share. One thing matters more than any of these: **if Minhad becomes very popular, both main sources have a clause about large traffic.** MET Norway's terms let a modest app call it directly but require a "caching proxy", which is a server, once traffic is large. Open-Meteo counts its free limits per phone in practice, but it reserves the right to judge a whole app. So Minhad should use MET Norway mainly as a backup, which keeps its traffic small, and should ask Open-Meteo in writing before release.

**Three emails and a few decisions are yours alone.** Write to Open-Meteo to confirm that a free app with a tip jar may call it from every phone. Write to the US Aviation Weather Center to ask whether its 100-requests-a-minute limit applies to each phone or to everyone together. Write to Visual Crossing, whose terms allow exactly Minhad's design only with written approval. Then read and accept each source's terms, as you did for MET Norway, and approve the privacy policy and the Google Play form that list every service. The table at the end of this report says exactly what to ask.

---

## Both free backbones allow direct calls only while traffic stays modest

Everything else in this report depends on two services. Their terms read differently in different notes, so this section settles them first.

### MET Norway: direct calls are allowed at low volume, and a proxy becomes mandatory at high volume

The two quotations the owner was given come from **one paragraph of the same terms page**, revision of 5 November 2026. They do not conflict. The earlier research quoted the paragraph in full: "Browsers and mobile apps should not contact the API directly, but instead use a local proxy (backend for frontend) server ... Low-volume websites and mobile apps may use simple cross-origin Javascript requests and direct image links, provided the sites identifies itself as described above. **If you start generating a lot of traffic against the API, you must set up a caching proxy gateway and route all traffic through this.**" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)). The national-services note, read on 9 December, quoted only the paragraph's first sentence. From that sentence alone it concluded "do not call directly" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)). The apps note gives a shorter wording, "Apps and browsers shouldn't call the API directly. Route traffic through your own backend proxy." That wording does not match the other two notes and is probably a summary made by the page-reading tool ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)).

Read whole, the paragraph has three steps. A proxy is the preferred design ("should"). **Low-volume mobile apps that identify themselves are explicitly allowed to call directly** ("may"). A proxy becomes an obligation ("must") once an app generates "a lot of traffic". One caveat: the exception names "simple cross-origin Javascript requests", wording written with web pages in mind. A native Android app's HTTPS request is the same kind of direct call, and the sentence names "mobile apps" outright, so the reading is reasonable but not airtight. A separate, privacy-motivated recommendation also favours a proxy, "so that the ip addresses of the users are not revealed to us" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)). That is advice, not a condition.

**What this means under the no-server rule.** Minhad may call MET Norway from each phone while its traffic is modest. If MET Norway decides the traffic is "a lot", the only compliant answers are to stop calling it directly or to build a server, and the owner has refused a server. **So MET Norway must never be the one source Minhad cannot do without.** The terms define "a lot" only through one hard number: "Anything over 20 requests/second per application (total, not per client) requires special agreement. If you have a mobile app, this means the total traffic from all installations" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)).

| Daily users | MET requests a second, on average, if every phone uses MET 3 times a day | If MET is only the backup (1 fetch in 10) |
|---|---|---|
| 10,000 | 0.35 | 0.03 |
| 100,000 | 3.5 | 0.35 |
| 576,000 | **20: the hard limit**, on average | 2 |
| 1,000,000 | 35: over the limit | 3.5 |

These figures are my arithmetic from the terms' limit and the earlier research's three fetches a day. Traffic bunches around mornings and prayer times, so the busiest hour will cross 20 a second well before the daily average does. A plausible estimate is **somewhere in the low hundreds of thousands of daily users if MET is the primary source**. "Low-volume" ends earlier than the hard limit, at a point MET Norway alone decides. Its signal is an HTTP 429 response, and deliberate breach "will result in a permanent ban" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)). Minhad has no analytics and cannot learn that phones are receiving 429s, so the app itself must treat a 429 as "stop and switch source". Used as a backup and as the primary source in the Nordic countries, MET Norway stays far below any threshold even at a million daily users.

Two further clauses shape the design. "Applications on mobile devices must not retrieve new data as long as the application is not in use" ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)), so MET Norway data can never be refreshed for a widget, a watch complication or a notification while Minhad is closed. Outside the Nordic area, MET's `complete` forecast still carries **no gusts, no precipitation probability and no thunder probability**. On 31 August 2026 it gained a ready-made feels-like temperature ([MET changelog](https://api.met.no/weatherapi/locationforecast/2.0/changelog)). A test for Dubai on 9 December confirmed the missing fields, and its `Expires` header came about 31 minutes after the request ([MET documentation](https://api.met.no/weatherapi/documentation)).

### Open-Meteo: free for Minhad by its own definition, with an unknown ceiling for the app as a whole

Open-Meteo's terms suit Minhad almost word for word. Non-commercial use includes "Private or non-profit websites or apps that do not have subscriptions or advertising", and "**Voluntary donations, including contributions through a tip jar, are permitted**" ([Open-Meteo Terms](https://open-meteo.com/en/terms)). The only phrase that could be argued against Minhad is "Commercial products" in the list of commercial examples. The free limits are "Less than 10'000 API calls per day, 5'000 per hour and 600 per minute". The pricing page now adds "300.000 calls / month" ([Open-Meteo pricing](https://open-meteo.com/en/pricing)).

The question is who those limits apply to. **The terms say "Rate limits are applied by IP addresses and application"** ([Open-Meteo Terms](https://open-meteo.com/en/terms)). **The founder says, in public, "Limits are applied on an IP basis"** ([Hacker News](https://news.ycombinator.com/item?id=46591888)). In October 2026 he wrote "We rate-limit by IP which is very efficient", and in the same message: "**Sometimes we also analyse traffic and systematically block certain applications**" ([GitHub issue #2219](https://github.com/open-meteo/open-meteo/issues/2219)). The project README adds: "If your application exceeds 10'000 requests per day, please contact us" ([Open-Meteo README](https://github.com/open-meteo/open-meteo/blob/main/README.md)). Every test response carried per-minute counters that fell with each request from one address, which shows the automatic limit is counted per IP.

The honest reading has two halves. **The automatic limit is per phone, and one phone making 3 to 10 calls a day is about a thousand times below it. The judgement about the app as a whole is Open-Meteo's, made at its discretion.** The README threshold is low. At 3 to 6 calls per user per day, **10,000 requests a day is reached by only about 2,000 to 3,000 daily users**. At 10,000 daily users Minhad would make 30,000 to 60,000 calls a day. At a million, it would make 3 to 6 million a day, 300 to 600 times the "please contact us" figure. Two facts point in opposite directions. Open-Meteo itself lists Breezy Weather, Rain, WeatherMaster and other apps that call it from each device as showcase apps ([Open-Meteo README](https://github.com/open-meteo/open-meteo/blob/main/README.md)), so the design is evidently welcome. But no page or statement grants it at hundreds of thousands of users. And in November 2026 OpenStreetMap's Nominatim service blocked Breezy Weather for exactly this design, quoting its rule that end-user use is acceptable only "provided that your number of users is moderate" ([Breezy issue #3061](https://github.com/breezy-weather/breezy-weather/issues/3061)). Per-application enforcement against apps that call from each device does happen.

There is a second, smaller risk: shared mobile addresses. Carrier-grade NAT puts many users behind one IP, and it is common on Gulf and Asian networks. Third-party projects report refusals on carrier NAT, VPNs and iCloud Private Relay ([weather-4-bike PR](https://github.com/greenido/weather-4-bike/pull/11)). A search summary, not verified, says the free API also allows only one concurrent request per IP ([issue #1650](https://github.com/open-meteo/open-meteo/issues/1650)). The founder blames most overload on "cronjob that run every at every full hour" ([issue #2219](https://github.com/open-meteo/open-meteo/issues/2219)). So random timing, aggressive caching and a fallback on 429 are needed whatever Open-Meteo answers.

Open-Meteo counts calls by weight. "Requests for data covering more than 10 weather variables or extending over a period of more than 2 weeks for a single location are considered multiple API calls" ([Open-Meteo pricing](https://open-meteo.com/en/pricing)). Tests confirmed that 17 variables cost 1.7 calls, and that each extra model in a `models=` list multiplies the cost ([Open-Meteo docs](https://open-meteo.com/en/docs)). Keeping each request to 10 variables or fewer, and avoiding model lists except where they earn their place, halves Minhad's footprint.

### The resulting rule: no single source may be load-bearing

Both backbones end in the same place: **at very large scale, the no-server rule works only if the providers agree in writing.** The defensible design follows from that. Open-Meteo is the primary source, pending its written answer. MET Norway is the automatic fallback and the primary source in the Nordic area. Open national services carry the load in their own countries, which also lowers Open-Meteo's total. Every source can be dropped without losing a whole feature. One forecast fetch on each phone should feed both the home-screen sky and the weather app, so a phone never asks twice.

---

## ECMWF's model is the free backbone; station corrections and national services sharpen it

### What "most accurate" can honestly mean

ECMWF is the reference global centre. Its 2025 evaluation, published in May 2026, found that its AI model AIFS beats its physics model IFS "for most surface and upper-air variables, with errors 5 to 15% lower in the medium range (out to 15 days)". It also states plainly that ECMWF "**generally does not lead other centres on surface parameters, especially at shorter ranges**" ([ECMWF 2025 evaluation](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)). Precipitation skill improved only 0.5 to 1%, and dew point and total cloud were "largely neutral" ([ECMWF](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)). Those are exactly the variables behind humidity, feels-like and rain, so **no free or paid source can promise certainty for the next two days**. AIFS runs at 31 km against IFS's 9 km ([ECMWF](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)). For the UAE's coast, the Hajar mountains and the sea breeze, the 9 km IFS is the better short-range choice. AIFS suits days 3 to 10.

Both free backbones serve this model. MET Norway's global source "is the HRES model from ECMWF" ([MET FAQ](https://docs.api.met.no/doc/locationforecast/FAQ)). Open-Meteo has redistributed HRES at "native 9 km resolution ... without any additional delay" since 1 October 2025 ([Open-Meteo blog](https://openmeteo.substack.com/p/ecmwf-transitions-to-open-data)). In Jakarta, Open-Meteo's default `best_match` blend was measured **identical to `ecmwf_ifs`**. No high-resolution regional model covers the Middle East, North Africa or South and South-East Asia ([Open-Meteo docs](https://open-meteo.com/en/docs)), so the same almost certainly holds in the Gulf, though that was inferred, not measured. One loose end is not Minhad's to solve. ECMWF's own free 9 km stream comes "with a short delay of two hours" ([ECMWF](https://www.ecmwf.int/en/about/media-centre/news/2026/9-km-free-and-open-data-offers-step-change-localised-forecasts)), and a forum user questioned how Open-Meteo has it in real time ([UCAR forum](https://forum.mmm.ucar.edu/threads/ecmwf-9km.24013/)).

The other top apps start from the same raw material. Apple's WeatherKit credits models from NOAA, Environment Canada, DWD, the Met Office and ECMWF, JMA and Météo-France ([WeatherKit attribution](https://developer.apple.com/weatherkit/data-source-attribution/)). Open-Meteo redistributes those same models free. Google runs its own AI model, WeatherNext 2 ([Google blog](https://blog.google/technology/google-deepmind/weathernext-2/)). Open-Meteo serves a WeatherNext 2 ensemble ([Open-Meteo ensemble API](https://open-meteo.com/en/docs/ensemble-api)). Apple's blending and Google's operational model are proprietary, so "the same inputs" is not "the same forecast". No independent study ranks Open-Meteo or MET Norway against the commercial apps. The main third-party verifier had no Dubai page ([ForecastAdvisor](https://forecastadvisor.com/docs/about)). The only Middle East signal found is one user's complaint that `best_match` temperature is poor "especially in Middle East area" ([Open-Meteo blog comments](https://openmeteo.substack.com/p/best-weather-models-in-one-open-source/comments)). A single snapshot illustrates the uncertainty without proving anything. At about 03:30 Dubai time on 9 December, Dubai airport reported 25 °C ([AWC Data API](https://aviationweather.gov/data/api/)). Open-Meteo's current value for central Dubai was 25.0 °C ([Open-Meteo docs](https://open-meteo.com/en/docs)). MET Norway's first hour for a nearby point was 22.8 °C ([MET documentation](https://api.met.no/weatherapi/documentation)). The points and grid cells differ, so this is one sample, not a finding.

What Minhad can honestly claim: **its forecast comes from ECMWF, the world's leading global forecast centre, with the German weather service's statistical correction at airport stations.** It cannot claim to be "the most accurate", nor quote any accuracy figure for the UAE.

### DWD MOSMIX: free, corrected point forecasts for Dubai and about 5,400 other places

The strongest new find is the German weather service's **MOSMIX**. It covers "about 5400 locations around the world, up to +240h", four times a day, with 115 parameters, built from ICON and IFS ([DWD MOSMIX](https://www.dwd.de/EN/ourservices/met_application_mosmix/met_application_mosmix.html)). A MOS forecast is corrected statistically against each station's own past observations. For Dubai station 41194, a live file issued 8 December 21:00 UTC held 247 hourly steps. It carried temperature with its **own expected error (0.5 K in the first hours)**, dew point, wind and gusts, cloud by level, visibility, **fog probability**, **thunderstorm probability**, precipitation exceedance probabilities, sunshine and radiation ([DWD open data](https://opendata.dwd.de/weather/local_forecasts/mos/)). One station's file is about **10 to 14 KB compressed**. Access needs no registration ([DWD README](https://opendata.dwd.de/README.txt)). The licence is CC BY 4.0, with a source credit required ([DWD legal notice](https://www.dwd.de/DE/service/rechtliche_hinweise/rechtliche_hinweise_node.html)). Stations found include Dubai (41194 and F9751), Abu Dhabi (41216, 41217), Riyadh (40438, 40437), Cairo, Jakarta and Karachi, with **250 stations between 12–42°N and 25–63°E** ([DWD open data](https://opendata.dwd.de/weather/local_forecasts/mos/)).

MOSMIX has three costs. Files are zipped KML, not JSON. Temperatures are in Kelvin. And DWD has not said whether it welcomes millions of phones fetching from its server; its README states no limit either way ([DWD README](https://opendata.dwd.de/README.txt)). It is the only raw forecast product that is both phone-sized and clearly licensed. Raw model files are not: refreshing one point from NOAA's GFS files costs about 0.6 to 1 GB, and from ECMWF's open files about 290 MB ([NOAA on AWS](https://registry.opendata.aws/noaa-gfs-bdp-pds/), [ECMWF open data](https://www.ecmwf.int/en/forecasts/datasets/open-data)).

### Blending several models on the phone helps only modestly

Weighted multi-model blends beat the best single model by about a day of lead time for 2 m temperature ([EGU25-5909](https://meetingorganizer.copernicus.org/EGU25/EGU25-5909.html)). Hong Kong runs exactly such a past-performance-weighted consensus ([HKO reprint](https://www.hko.gov.hk/tc/publica/reprint/files/r1064.pdf)). Minhad has no server and no observation history on the phone, so it cannot fit those weights. An equal-weight mean of IFS, ICON and AIFS cancels random error but not a bias the models share. The better free use of several models is **a confidence signal**: how much the models agree, and the share of models or ensemble members that show rain. Open-Meteo's free tier includes ensembles from eight centres, among them ECMWF's 51 members and Google's 64-member WeatherNext 2 ([Open-Meteo ensemble API](https://open-meteo.com/en/docs/ensemble-api)). Each extra model multiplies the call cost, so this suits the 10-day view refreshed rarely, not every fetch.

### The owner's accuracy check need not wait a month

The earlier research proposed saving Minhad's own forecasts for a month and scoring them against Dubai airport's reports. Two free tools make a **backtest possible at once, on the owner's PC rather than on phones**. Open-Meteo's Previous Model Runs API returns what each model predicted one to seven days before any past hour, with archives for most models from January 2024 ([Open-Meteo previous runs](https://open-meteo.com/en/docs/previous-runs-api)). NOAA's GHCNh holds hourly station observations, updated daily ([NCEI GHCNh](https://www.ncei.noaa.gov/products/global-historical-climatology-network-hourly)), and aviationweather.gov keeps 30 days of airport reports ([AWC Data API](https://aviationweather.gov/data/api/)). Scoring IFS, ICON, AIFS and `best_match` against Dubai and Abu Dhabi airport for 2024–2026 would give the first honest UAE accuracy numbers. It would also show which model to favour.

### Other worldwide services: nearly all ruled out by keys or money

Under the four rules, every keyed commercial service fails, usually on the shared-key rule before volume even matters.

| Service | Why it fails or qualifies |
|---|---|
| **Visual Crossing, keyless tier** | Its terms describe Minhad exactly: "genuinely free, non-commercial applications can use the free Weather API directly from individual user installations ... subject to prior written approval" ([Visual Crossing](https://www.visualcrossing.com/resources/documentation/weather-api/free-weather-api-no-key/)). **Possible only with the owner's written approval.** The page does not say whether a tip jar counts as non-commercial. |
| 7Timer! | Keyless and non-commercial, but GFS only, 3-hourly, on a 2012 academic server ([7Timer!](https://www.7timer.info/doc.php)). A weak last resort at most. |
| Pirate Weather | One key with "10,000 Free calls each month" for the whole app ([Pirate Weather](https://pirateweather.net/)). |
| OpenWeatherMap, WeatherAPI.com, Tomorrow.io, AccuWeather, Weatherbit, Meteoblue, Xweather, Meteosource, Stormglass | All need one key. Several forbid exposing keys in apps or forbid commercial use. Quotas run from 10 to about 33,000 calls a day for the whole app ([OpenWeather](https://openweathermap.org/price), [Tomorrow.io terms](https://www.tomorrow.io/terms-of-service/), [AccuWeather](https://developer.accuweather.com/documentation/overview)). AccuWeather's free access became a 14-day trial ([AccuWeather](https://developer.accuweather.com/documentation/overview)). |
| Google Weather and Pollen, Apple WeatherKit | Need a billing account or a US$99 membership, plus a key or private key that would ship inside the app ([Google pricing](https://developers.google.com/maps/billing-and-pricing/pricing), [WeatherKit](https://developer.apple.com/weatherkit/get-started/)). |

### National services: where Minhad can use the official source

Breezy Weather, the open-source Android app that calls every source from the phone, is the proven map of keyless national services ([Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)). Its list does not settle the terms question, because Breezy calls some services in ways their terms discourage. The verdicts below rest on each service's own terms as the notes recorded them.

**Use directly, shown only in that country:**
- **US, NWS:** "free to use for any purpose". It needs an identifying User-Agent, and its alerts come as CAP and GeoJSON ([NWS API](https://www.weather.gov/documentation/services-web-api)).
- **Canada, ECCC:** licence "including for commercial purposes", credit "Data Source: Environment and Climate Change Canada", and warnings must not be altered ([ECCC licence](https://eccc-msc.github.io/open-data/licence/readme_en/)).
- **Denmark, DMI:** "neither registration, nor API key are needed" ([DMI](https://www.dmi.dk/friedata/dokumentation/authentication)). It forbids updating while the app is not active ([DMI terms](https://www.dmi.dk/friedata/dokumentation/terms-of-use)).
- **Sweden, SMHI:** CC BY 4.0. Warnings may be used commercially if they are not changed ([SMHI](https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning)).
- **Finland, FMI:** CC BY 4.0 ([FMI](https://en.ilmatieteenlaitos.fi/open-data-licence)).
- **Austria, GeoSphere:** CC BY 4.0, limited to 240 requests an hour, with a 15-minute nowcast and warnings ([GeoSphere](https://dataset.api.hub.geosphere.at/v1/docs/user-guide/request-limit.html)).
- **Ireland, Met Éireann:** a keyless point forecast, on condition that its warnings are shown too ([data.gov.ie](https://data.gov.ie/dataset/met-eireann-forecast-api)).
- **Iceland, IMO:** "no restrictions ... neither for private nor commercial use" ([IMO](https://en.vedur.is/about-imo/the-web/conditions)).
- **Germany, DWD:** directly, or through Bright Sky, a donation-funded wrapper: "free-to-use for all purposes" ([Bright Sky](https://brightsky.dev/)).
- **Indonesia, BMKG:** keyless, "60 requests per minute per IP", and BMKG must be credited ([BMKG](https://data.bmkg.go.id/prakiraan-cuaca/)).
- **Malaysia, data.gov.my:** forecasts and warnings; "All weather feeds are licensed under CC BY 4.0" ([data.gov.my](https://developer.data.gov.my/realtime-api/weather)).
- **Hong Kong, HKO:** free "for both commercial and non-commercial purposes" with attribution ([DATA.GOV.HK](https://data.gov.hk/en/terms-and-conditions)).
- **Japan, JMA:** Public Data License 1.0 with a credit line, but its JSON endpoints are undocumented and change without notice ([JMA](https://www.jma.go.jp/jma/kishou/info/coment.html)).

**Use with a judgement call:**
- **Portugal, IPMA:** keyless, but use must not serve "finalidades lucrativas" (profit-making purposes), and IPMA asks users to email it ([IPMA](https://api.ipma.pt/)).

**Not usable under the rules:**
- **Netherlands, KNMI:** the anonymous key is allowed in public apps but is shared worldwide at 3,000 requests an hour, and registered keys may not be embedded ([KNMI fair use](https://developer.dataplatform.knmi.nl/fair-use)).
- **UK, Met Office:** 360 calls a day per key, and a key "cannot be transferred from one application to another" ([Met Office FAQ](https://datahub.metoffice.gov.uk/support/faqs)).
- **Spain AEMET, France Météo-France, Korea KMA, Taiwan CWA:** per-user keys or tokens.
- **Italy, Meteo AM:** all rights reserved.
- **Switzerland, MeteoSwiss:** files only until a point-forecast beta "being developed until mid-February 2027" ([MeteoSwiss roadmap](https://opendatadocs.meteoswiss.ch/general/roadmap)).
- **India, IMD:** IP whitelisting ([IMD](https://city.imd.gov.in/citywx/api_request.php)).
- **Pakistan, PMD:** sells its data ([PMD charges](https://www.pmd.gov.pk/rmc/RMCK/images/dataCharges.pdf)).
- **Australia, BoM:** "not for commercial use" ([BoM](https://reg.bom.gov.au/catalogue/data-feeds.shtml)).

**Terms not found:** Türkiye's MGM and Israel's IMS are used by Breezy, but their reuse terms were not found. No Palestinian Meteorological Department feed was found.

In those blocked countries, official warnings still come through the open warning feeds described below.

---

## Dubai and the Gulf: airports, satellites and neighbouring feeds fill the gap NCM leaves

### The UAE publishes nothing open, except through the WMO

No public NCM API, warning feed or radar feed was found. The WMO register of alerting authorities lists the UAE with **no CAP feed address** ([WMO register](https://alertingauthority.wmo.int/rss.xml)). NCM sends warnings by email subscription and in its own app ([NCM app](https://play.google.com/store/apps/details?id=com.uae.ncms)). Its map portals, Rain.ae and Al Bahar, show radar and satellite "updated every 15 minutes", but no developer API or reuse licence was found ([Al Bahar](https://albahar.ncm.gov.ae), [MapTiler story](https://maptiler.com/story/ncm-uae)). Taking data from those portals would be scraping, which Minhad's rules forbid. Dubai Pulse issues a key and secret per user after approval, and it has no weather dataset ([Dubai Pulse](https://www.dubaipulse.gov.ae/about)).

**The one official UAE forecast a phone can fetch is the WMO World Weather Information Service (WWIS).** It carries NCM's daily forecast for **3 cities only: Abu Dhabi (id 222), Dubai (1190) and Ras Al Khaimah (1191)** ([WWIS city list](https://worldweather.wmo.int/en/json/full_city_list.txt)). The Dubai file is keyless JSON, cached for 300 seconds and issued by "The National Center of Meteorology". It holds daily lows and highs, a weather word and an icon. On 9 December it read "Rain", 22–28 °C, for the next day ([WWIS data guide](https://worldweather.wmo.int/en/dataguide.html)). The conditions are short: "Acknowledgement must be given to the WMO World Weather Information Service", and forecasts "must be reproduced accurately". Commercial use is not addressed ([WWIS data guide](https://worldweather.wmo.int/en/dataguide.html)). Minhad can show it as **"NCM's official forecast"**, unaltered, beside the model's hourly forecast, for users whose prayer location is in or near those three emirates. The same files carry climate normals. Elsewhere in the Gulf, WWIS covers Saudi Arabia (17 cities, including Makkah and Madinah), Oman (35), Qatar (4), Kuwait (2) and Bahrain (1). Worldwide it covers 3,598 cities in 175 countries ([WWIS city list](https://worldweather.wmo.int/en/json/full_city_list.txt)).

### The rest of the Gulf publishes warnings openly

**Saudi Arabia is the stand-out.** NCM Saudi's warning feed at `ncm.gov.sa/en/cap-alerts` (and `/ar/`) is keyless, open to direct calls, and states "**Licensed under Creative Commons BY 4.0**". On 9 December it held items such as light fog in Jowf, and the WMO severe-weather site carried 23 active Saudi alerts ([WMO register](https://alertingauthority.wmo.int/rss.xml), [NCM Saudi CAP](https://ncm.gov.sa/en/cap-alerts)). NCM Saudi's forecast API is closed: approval forms and "authorized IPs" only ([NCM EWS guide](https://www.ncm.gov.sa/Ar/EService/Documents/developers/EWS%20APIs%20Technical%20Guide%20V.1.9.pdf)). The other four states have feeds listed in the WMO register ([WMO register](https://alertingauthority.wmo.int/rss.xml)):
- **Kuwait** hosts its own feed (`met.gov.kw/rss_eng/kuwait_cap.xml`).
- **Qatar** (Civil Aviation Authority) and **Bahrain** use feeds on the WMO alert hub's S3 mirror. Bahrain had 2 live alerts on 9 December.
- **Oman**'s mirror says "public domain", but its last build was **26 October 2023** ([Oman feed](https://cap-sources.s3.amazonaws.com/om-met-en/rss.xml)).

Apart from Saudi Arabia and Oman, licences are unstated, so credit each service by name. An empty feed must read as "no data", never "no warnings".

The WMO's Severe Weather Information Centre (SWIC) aggregates the world's live official alerts into one keyless JSON. It held 2,279 items on 9 December. Its notes say the information "is free for re-use by media or other websites", with the issuing service named ([SWIC notes](https://severeweather.wmo.int/note.html), [SWIC JSON](https://severeweather.wmo.int/v2/json/wmo_all.json)). The file is undocumented and about 1 MB for the whole world. It suits countries without their own feed, not routine fetching. **No route carries UAE warnings at all.**

### Airports give real observations; MOSMIX gives corrected forecasts at the same places

Aviation reports (METARs) are the only free, worldwide, real observations. aviationweather.gov lists **70 METAR stations in the six Gulf states**: Saudi Arabia 35, UAE 16, Oman 12, Kuwait 3, Qatar 3 and Bahrain 1. In a three-hour window at night, **38 reported, only 5 of them in the UAE**: Abu Dhabi, Al Ain, Dubai, Fujairah and Ras Al Khaimah ([AWC Data API](https://aviationweather.gov/data/api/)). Each report gives temperature, dew point, wind, visibility, cloud layers and present weather (rain, thunder, fog, mist, haze, dust, sand). For most of Dubai the nearest live station is Dubai International, 5 to 30 km away. Makkah and Madinah have stations too.

The API is keyless, with 30 days of history, a request to "Set a custom user agent", and the rule "**All requests are rate limited to 100 requests per minute**" ([AWC Data API](https://aviationweather.gov/data/api/)). Neither the page nor its testbed says whether the limit applies to each address or to everyone together. The testbed adds "1 request/min per thread". No rate-limit headers are sent ([AWC testbed](https://testbed.aviationweather.gov/data/api/)). A third-party catalogue assumes per IP but admits it has not verified this ([apis.io](https://apis.io/rate-limits/aviationweather/aviationweather-rate-limits/)). If the limit is global, 100 a minute is 144,000 a day for all users, and a popular app would exceed it. Answers are CDN-cached for 60 seconds, so many phones asking for the same station would mostly be served from the cache. That is an inference from the headers, not a stated policy. NOAA's per-station text files (`tgftp.nws.noaa.gov/.../OMDB.TXT`, 70 bytes, no documented limit) are a lighter fallback ([NWS disclaimer](https://www.weather.gov/disclaimer)). NWS data are public domain ([NWS disclaimer](https://www.weather.gov/disclaimer)). The legal status of other countries' METARs was not settled. WMO's open-data policy frees "core" data without conditions ([WMO Unified Data Policy](https://wmo.int/wmo-unified-data-policy-resolution-res1)), but METARs were not on the older "essential" list ([WMO Res. 40](https://community.wmo.int/res-40-annex-i)).

### Satellite pictures for the Gulf come from EUMETSAT, not NASA

NASA's GIBS carries geostationary pictures only from GOES-East, GOES-West and Himawari ([GIBS capabilities](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml)). Those satellites sit over the Americas and the western Pacific, so **GIBS cloud pictures do not reach the Gulf**. GIBS's global satellite rain estimate (IMERG, 30-minute) is still usable, though near-real-time products arrive "within 3.5 hours of observation" ([GIBS visualizations](https://nasa-gibs.github.io/gibs-api-docs/available-visualizations/)).

**EUMETSAT's EUMETView map service covers the Gulf well.** It declares no fees and no access constraints, and offers 21 layers from the Meteosat Indian Ocean service. These include infrared, visible, water vapour, **dust RGB**, air mass, convection, fire and cloud mask. It adds 18 layers from the new MTG satellite, including GeoColour, true colour, dust RGB, high-resolution infrared, **lightning (`li_afa`)** and fire radiative power ([EUMETView capabilities](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0)). An animated dust RGB is a Gulf feature that Apple and Samsung do not offer. The unresolved point is the licence wording. EUMETSAT's data "are not released under Creative Commons licence and remain subject to the rules of EUMETSAT's Data Policy", and its Meteosat licence requires attribution on displayed images ([EUMETSAT Data Policy](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf)). The policy PDF could not be read, so the exact credit line, and whether near-real-time imagery in an app needs a licence, remain open.

### No radar, so rain is shown as forecast and probability

**No free, documented rain radar covers the UAE or the Gulf.** NCM's radar sits behind its own portals. RainViewer is the only keyless global radar mosaic. Since 1 January 2026 it has served past frames only, at most zoom 7, in one colour scheme, with "100 requests/IP/minute" ([RainViewer transition](https://rainviewer.com/api/transition-faq.html)), and "The API is free for personal or educational use" ([RainViewer API](https://www.rainviewer.com/api.html)). Whether its mosaic even includes Gulf radars was not confirmed. The honest substitutes are labelled for what they are: EUMETView convection imagery, IMERG satellite rain, and a "forecast rain" map drawn from model data. The last one is what the LibreWXR project does, using ECMWF precipitation as a 9 km "radar-like" layer ([LibreWXR](https://github.com/JoshuaKimsey/LibreWXR)).

The April 2024 flood shows why. ECMWF's Extreme Forecast Index flagged extreme rain risk from 10 April, six to seven days ahead ([ECMWF Newsletter 180](https://www.ecmwf.int/node/29144)). Yet all 11 operational models **underestimated the rainfall by 63.6% on average** ([ERL 2026](https://iopscience.iop.org/article/10.1088/1748-9326/ae3096)). For rare Gulf storms, Minhad should therefore show **rain as a probability and a risk**, from ensembles and MOSMIX exceedance probabilities, not as a confident millimetre figure. The uncomfortable corollary: on such a day, the official UAE warning is the thing that matters most, and it is the one thing Minhad cannot carry. It can only link out to NCM.

### Fog and dust: useful signals, modest skill

Fog occurs on up to **51 days a year at Abu Dhabi airport**, mostly in winter ([Abida et al.](https://egusphere.copernicus.org/preprints/2023/egusphere-2023-956/egusphere-2023-956.pdf)). Only local high-resolution models show real skill, and no such model's output is open. The best free proxies are MOSMIX's fog probability and visibility at airports, METAR fog reports, and Open-Meteo's visibility. For dust, Open-Meteo's air-quality API serves CAMS dust and aerosol optical depth. Dubai on 9 December read dust 47 µg/m³, AOD 0.29 and US AQI 123, with pollen `null` ([Open-Meteo AQ API](https://open-meteo.com/en/docs/air-quality-api)). Dust models vary widely. A 2025 study of eleven models found "No model performs optimally across all sites" ([NHESS 2025](https://nhess.copernicus.org/articles/25/4961/2025/nhess-25-4961-2025.html)). So Minhad should show "dust risk" in words and levels, not decimals. Official dust warnings reach users only through the Saudi feed.

### Cyclones over the Arabian Sea

India's IMD is the official agency for the Arabian Sea, but it publishes storm tracks only as PDFs ([IMD best track](https://rsmcnewdelhi.imd.gov.in/uploads/report/bestrack.pdf)). GDACS gives keyless GeoJSON for worldwide cyclones ([GDACS API](https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH?eventlist=TC&alertlevel=Green;Orange;Red)). NASA EONET carried "Tropical Cyclone 06B", sourced from the US Joint Typhoon Warning Center ([EONET](https://eonet.gsfc.nasa.gov/api/v3/events?status=open&limit=2)). Those two, credited as non-official, are the Gulf's machine-readable storm route. GDACS's terms disclaim liability but state no reuse licence ([GDACS terms](https://www.gdacs.org/About/termofuse.aspx)).

---

## Maps, warnings and air: what works worldwide without a key

**Radar** is free and tile-ready only regionally:
- **US:** NOAA's MRMS map service, which declares no fees and no access constraints ([opengeo](https://opengeo.ncep.noaa.gov/)).
- **Canada:** ECCC GeoMet, refreshed every 6 minutes with 3 hours kept ([GeoMet radar](https://eccc-msc.github.io/open-data/msc-data/obs_radar/readme_radar_geomet_en)).
- **Germany:** DWD's map server. Its layer names were not verified.
- **Europe:** the European composite OPERA has been CC BY 4.0 since November 2025, but it ships as raw radar files that a phone cannot sensibly turn into maps ([EUMETNET ORD](https://eumetnet.github.io/openradardata-documentation/1-ORD-API-overview/)).

**Satellite** pictures cover nearly the whole world when two services are combined: GIBS for the Americas and Asia-Pacific, EUMETView for Europe, Africa, the Middle East and the Indian Ocean.

**The base map** should be OpenFreeMap: "no limits on the number of map views or requests", "no API keys", commercial use "Yes", attribution required ([OpenFreeMap](https://openfreemap.org/)). A small Protomaps extract bundled in the app serves as the offline fallback (ODbL, OpenStreetMap credit) ([Protomaps](https://docs.protomaps.com/basemaps/downloads)). OpenStreetMap's own tiles are unsuitable: heavy use can be cut off and "Offline use is not permitted" ([OSMF tile policy](https://operations.osmfoundation.org/policies/tiles/)). Keyed map services (CARTO, Esri, Stadia) would run out at a popular app's volume.

**Official warnings** work worldwide through national feeds listed in the WMO register, with SWIC as the aggregator.
- **Europe:** MeteoAlarm covers about 45 countries with keyless Atom feeds under CC BY 4.0, "Data provided by EUMETNET members". That includes the UK, France, the Netherlands, Spain, Italy and Switzerland, whose own APIs Minhad cannot use ([MeteoAlarm feeds](https://feeds.meteoalarm.org/)). The catch is size: Germany's feed was **about 5 MB** per fetch, too heavy for routine phone use, so fetch individual warnings or use the point query once its key status is known.
- **Muslim-majority countries:** keyless CAP feeds exist for Saudi Arabia, Kuwait, Qatar, Bahrain, Oman, Jordan, Iraq, Yemen, Egypt, Libya, Tunisia, Algeria, Sudan, Syria, Indonesia, Senegal, Nigeria, Mali, Niger, Mauritania, Somalia, Djibouti, Kazakhstan, Uzbekistan and the Maldives, among about 40 African feeds ([WMO register](https://alertingauthority.wmo.int/rss.xml)). India's official feed is NDMA's SACHET ([WMO register](https://alertingauthority.wmo.int/rss.xml)).
- **No route found:** the UAE, Pakistan, Bangladesh, Morocco, Lebanon, Palestine, Afghanistan and Brunei.

Most warning licences forbid altering content (ECCC, MeteoSwiss, SMHI, Met Éireann), so Minhad should show official text verbatim. A translation, if offered at all, must be clearly labelled as one.

**Air quality** comes worldwide from Open-Meteo's CAMS service: PM2.5, PM10, ozone, NO₂, SO₂, CO, dust, AOD, UV and European and US AQI, at 0.4° outside Europe ([Open-Meteo AQ API](https://open-meteo.com/en/docs/air-quality-api)). Station networks fail the rules:
- OpenAQ forbids "transfer to another user" of a key ([OpenAQ terms](https://docs.openaq.org/about/terms)).
- WAQI requires each user to "acquire your own token" and bars "paid applications" ([WAQI](https://aqicn.org/api/)). WAQI is nonetheless the only machine-readable route to Dubai Municipality's and Abu Dhabi EAD's official stations.
- openSenseMap is public domain but had one silent sensor in the UAE ([openSenseMap](https://sensebox.de/en/opensensemap)).

**Pollen** is free only in Europe, in season ([Open-Meteo AQ API](https://open-meteo.com/en/docs/air-quality-api)). Google's Pollen API covers Saudi Arabia but costs "10.00 USD per 1000" ([Google Pollen](https://developers.google.com/maps/documentation/pollen/usage-and-billing)).

**UV** comes from Open-Meteo, with currentuvindex.com as a CC BY fallback at "500 requests per IP per day" ([currentuvindex](https://currentuvindex.com/api)).

**Other hazards:**
- **Lightning:** Blitzortung requires apps to fetch "from a separate server and not from the servers of Blitzortung.org" and bans warning uses ([Blitzortung](http://www.blitzortung.org/en/contact.php)). So live lightning is possible only as EUMETView's MTG lightning imagery.
- **Fire:** NASA FIRMS needs a per-user key limited to 5,000 transactions per 10 minutes ([FIRMS](https://firms.modaps.eosdis.nasa.gov/api/map_key/)). Satellite fire layers from EUMETView and GIBS replace it.
- **Earthquakes:** USGS feeds are keyless and open to direct calls ([USGS feed](https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson)).
- **Marine and floods:** Open-Meteo's marine API gives waves, swell, currents and sea temperature ([Open-Meteo Marine](https://open-meteo.com/en/docs/marine-weather-api)). Its flood API gives GloFAS river discharge, which is meaningless in Dubai: it returned a constant 1.89 m³/s ([Open-Meteo Flood](https://open-meteo.com/en/docs/flood-api)).
- **Tides:** worldwide tides need FES2022 constants. Their licence allows "any purpose" but requires registration and about 2 GB of files ([AVISO FES](https://www.aviso.altimetry.fr/en/data/products/auxiliary-products/global-tide-fes.html)).

**Personal weather stations** stay closed. Weather Underground, Netatmo and Ambient serve only a user's own account, and WeatherCloud has no retrieval API ([WeatherCloud FAQ](https://weathercloud.net/en/faq)).

---

## Feature by feature: the source for each region

The feature list follows what Apple, Google Pixel, Samsung, AccuWeather, The Weather Channel, CARROT, Windy and Yr show in 2026 ([Apple](https://support.apple.com/en-gb/105038), [Pixel](https://support.google.com/pixelphone/answer/15266029?hl=en), [CARROT](https://apps.apple.com/us/app/carrot-weather-alerts-radar/id961390574), [AccuWeather](https://www.accuweather.com/en/press/accuweather-launches-improved-app-with-over-50-new-and-enhanced-features/1809373)). "Fallback" means used when the first source fails or refuses.

| Feature | Worldwide default | UAE, Dubai and the Gulf | Better data where it exists | Impossible or missing |
|---|---|---|---|---|
| Current conditions (temperature, feels-like, wind, humidity, cloud) | Open-Meteo `current` (15-minute interval); MET Norway fallback | Same, plus the nearest METAR shown as "observed at Dubai airport" | NWS (US), ECCC (Canada), FMI, HKO, BMKG | Observed values away from airports |
| Hourly forecast, 0–48 h | Open-Meteo `best_match` (ECMWF IFS 9 km in the Gulf and Asia); MET fallback | **MOSMIX** at Dubai, Abu Dhabi, Riyadh and other stations; elsewhere IFS 9 km | Local high-resolution models via Open-Meteo (ICON-D2, AROME, HRRR, JMA MSM); MET Nordic; national services listed above | — |
| Daily forecast to 10–16 days | Open-Meteo (IFS, AIFS for days 3–10) | Same; NCM's official daily forecast for 3 cities via WWIS | National services | — |
| Chance of rain | Open-Meteo (ensemble-based) | Same; MOSMIX exceedance probabilities | MET Norway (Nordic) | MET has none outside the Nordic area |
| Next-hour, minute-by-minute rain | None | None | Germany (Bright Sky), Austria (GeoSphere 15-min), Nordics (MET Nowcast), central Europe and US (15-min models) | Everywhere else, the Gulf included; interpolated 15-minute data has no nowcast skill |
| Rain radar and future radar | None | None | US (NOAA), Canada (GeoMet), Germany (DWD) | Gulf, Asia, Africa, most of Europe; future radar everywhere |
| Satellite cloud animation | GIBS (Americas, Asia-Pacific); EUMETView (Europe, Africa, Middle East, Indian Ocean) | EUMETView Meteosat IODC and MTG | — | — |
| Satellite rain estimate | GIBS IMERG 30-min | Same | — | Hours of delay |
| Temperature, wind and rain map layers | Drawn on the phone from Open-Meteo grid points | Same | — | Windy-style smooth worldwide layers (every point is a call) |
| Official warnings | National CAP feeds; WMO SWIC aggregator | **Saudi NCM (CC BY 4.0)**, Kuwait, Qatar, Bahrain, Oman (dormant) | NWS, ECCC, MeteoAlarm (about 45 European countries), about 60 other national feeds | **UAE**, Pakistan, Bangladesh, Morocco, Lebanon, Palestine |
| Air quality and AQI | Open-Meteo (CAMS) | Same | FMI, GeoSphere, BMKG, Hong Kong EPD | Official Gulf station readings (WAQI token rule) |
| Dust and sand | Open-Meteo dust and AOD; EUMETView dust RGB | Same: the Gulf's headline extra | — | UAE dust warnings |
| Pollen | Open-Meteo (Europe, in season) | None | DWD (Germany) | Middle East and most of Asia |
| UV index | Open-Meteo; currentuvindex.com fallback | Same | ARPANSA (Australia, terms to check) | — |
| Humidity, dew point, pressure, visibility, gusts | Open-Meteo | Same, plus MOSMIX visibility and gusts | — | MET lacks gusts outside the Nordic area |
| Fog | Open-Meteo visibility; MET fog fraction | MOSMIX fog probability; METAR fog reports | — | Reliable fog forecasts for a given street or town |
| Sun, moon, day length | Minhad's own astronomy engine, offline | Same | — | — |
| Compared to yesterday; the past hours | Open-Meteo `past_hours` and Historical Forecast API (model, not observed) | Plus 30 days of airport observations | — | Observed past weather away from airports |
| Averages, normals, records | Open-Meteo ERA5 archive (from 1940); WWIS climate normals | WWIS normals for Abu Dhabi, Dubai, RAK | NCEI (US) | — |
| Model comparison and confidence | Open-Meteo multi-model and Ensemble API | Same | — | Every extra model multiplies cost |
| Lightning | EUMETView MTG lightning imagery | Same | — | Live strike alerts and notifications |
| Tropical cyclones | GDACS, NASA EONET | Same, JTWC-sourced, for the Arabian Sea | NHC cone and track (Atlantic, East Pacific) | IMD's official tracks (PDF only) |
| Marine: waves, swell, sea temperature | Open-Meteo Marine | Same | NOAA CO-OPS (US stations) | Tides worldwide without FES2022 registration |
| Floods | Open-Meteo GloFAS, near real rivers only | Not meaningful | — | Google Flood Hub (key) |
| Fire and smoke | EUMETView and GIBS fire layers; CAMS PM2.5 as smoke | EUMETView | — | NASA FIRMS (shared key) |
| Earthquakes | USGS | Same | BMKG, KMA CAP | — |
| Map base | OpenFreeMap; bundled Protomaps extract offline | Same | — | OpenStreetMap's own tiles |
| Place search | Minhad's offline gazetteer and its prayer location | Same | — | Nominatim (blocked Breezy) |
| Text summary of the day | Written on the phone from the data | Same | — | — |
| Widgets, watch tile and complication, notifications | Refreshed only from fetches made while Minhad is open, or from sources without a background ban | Same | — | Background refresh from MET Norway or DMI |
| Personal weather stations | Bring-your-own account only | Practically none in the UAE | — | Public PWS networks |

---

## What remains impossible under these rules

Some gaps are absolute. **Rain radar does not exist free outside the US, Canada and Germany, and future radar does not exist free anywhere.** Next-hour rain with real skill exists only where radar nowcasts or 15-minute regional models run: central Europe, the US and the Nordic countries. Open-Meteo states that elsewhere it uses "interpolated hourly data" ([Open-Meteo docs](https://open-meteo.com/en/docs)). Showing "rain in 12 minutes" in Dubai would invent skill that does not exist. **Pollen beyond Europe, official air-quality stations in the Gulf, live lightning alerts, and public personal-station networks** are all closed by price, per-user keys or explicit bans.

Some gaps are specific to the owner's home. **UAE official warnings, UAE radar, and NCM forecasts beyond three cities have no lawful machine-readable route.** Apple Weather has the same holes: its severe-weather list names no Gulf state, and its next-hour rain covers only Australia, Ireland, Japan, the UK and the US ([Apple Support](https://support.apple.com/en-gb/105038)). That is a fair comparison point for the owner. In the Gulf, Minhad can match or exceed Apple on dust, satellite imagery and airport observations, but it cannot fill gaps that NCM leaves closed to everyone.

Some limits follow from the rules themselves. **Background refresh is forbidden for MET Norway and DMI**, so a widget or watch complication fed by them updates only when the user opens Minhad. **Accuracy cannot be proven for the UAE** until the owner's backtest exists. And the largest structural limit: **at very large popularity, the no-server rule depends on the goodwill of MET Norway and Open-Meteo.** MET Norway's terms require a proxy for "a lot of traffic", and Open-Meteo reserves the right to judge an application. If both said no at a million users, the remaining keyless sources could not carry a full worldwide forecast. National services, MOSMIX and WWIS cover many places, but not everywhere and not hourly everywhere. That would force a choice between fewer features and the server the owner has refused. It is a decision for later, but he should know it exists.

---

## What only the owner can do

These messages and decisions are his. An agent must not send them. MET Norway asks explicitly not to receive AI-written long emails ([MET Norway Terms of Service](https://api.met.no/doc/TermsOfService)), so short messages in his own words are best everywhere.

| # | What | To whom | The question, in one or two lines | What changes with the answer |
|---|---|---|---|---|
| 1 | Email | Open-Meteo, info@open-meteo.com | "Minhad is a free Islamic prayer app with no ads or subscriptions and an optional Google Play tip. May every installation call your free API directly, at perhaps tens of thousands, later hundreds of thousands, of daily users? What User-Agent should it send?" | Yes: Open-Meteo is the primary source. No: MET Norway, MOSMIX and national services become primary, with fewer extras. |
| 2 | Email | NOAA Aviation Weather Center, through the contact on aviationweather.gov | "Is the 100 requests per minute limit per IP address or for all users together? May a free phone app fetch the nearest airport's METAR from each phone?" | Per IP: live airport observations worldwide. Global: use the tiny per-station text files sparingly, or drop the feature. |
| 3 | Email | Visual Crossing | "We request the prior written approval your terms mention for genuinely free apps calling from each installation. Does a voluntary tip jar still count as non-commercial?" | Yes: a third independent worldwide forecast for model comparison and backup. |
| 4 | Read and decide | EUMETSAT's Data Policy (or EUMETSAT directly) | What credit line is required, and may near-real-time EUMETView images be shown in a free app? | Settles the Gulf's satellite and dust maps. |
| 5 | Read and accept | Each source's terms before release, as he did for MET Norway: Open-Meteo, DWD, WMO WWIS and SWIC, NCM Saudi, the national services used, NASA GIBS, OpenFreeMap | Accept or refuse each one | Only accepted sources ship. |
| 6 | Optional emails | IPMA (webmaster@ipma.pt asks users to describe their use); WAQI (one token for official Dubai and Abu Dhabi stations); RainViewer (is a tip-jar app "personal or educational"?) | As stated | Portugal's official forecast; Gulf station air quality; zoom-7 world radar. |
| 7 | Approve and submit | Minhad's privacy policy (English and Arabic) and Google Play's data-safety form | Every service the phone contacts must be listed before release | Required for release. |

---

## Conclusion

The research changes the shape of the problem. Finding a free forecast was never the hard part: ECMWF's model is free twice over, and a German station correction sharpens it at Gulf airports. The real constraint is not data. **It is two clauses about scale, and one country that publishes nothing.** Minhad's design should therefore be judged less by which source is "best" than by how gracefully it degrades: every feature backed by two sources, MET Norway kept small as a backup, national services carrying their own countries, and the app always ready to drop any one provider that says no.

For Dubai specifically, the most useful thing Minhad can add over Apple is dust and satellite truth, plus the honesty to show storm rain as a risk rather than a number. The most valuable thing it cannot add is NCM's own warnings. The owner's backtest against Dubai and Abu Dhabi airport can run now, from free archives, rather than after a month of waiting. Its results should decide which model leads in the Gulf before any word like "accurate" reaches the store listing.
