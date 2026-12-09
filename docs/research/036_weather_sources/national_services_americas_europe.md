# Free, open national weather-service APIs (Americas and Europe) usable directly from a phone, for Minhad

All pages were read on 9 December 2026 unless stated otherwise. "Quote" means wording taken from the page as read that day; some quotes came back through a fetch tool that summarised the page, so treat wording as near-verbatim. Four test requests were made with User-Agent `Minhad-research/1.0`: api.weather.gov alerts, the MeteoAlarm Atom feed for Germany, the api.weather.gc.ca collection list, and the data.geo.admin.ch STAC collection list.

Minhad's rules used for the verdicts: the owner pays nothing; there is no server or proxy; only documented services, used within their terms; a shared key baked into the app is accepted only if the terms clearly allow it at scale.

---

## Q1. Americas: what each national service offers, its terms, and a verdict

### Takeaway
The USA (NWS api.weather.gov) and Canada (MSC GeoMet / api.weather.gc.ca) are excellent: keyless, documented, licensed for any use including commercial, with CAP alerts and radar WMS. Latin America is weak. Brazil's INMET publishes CAP alerts that are listed in the WMO register, but nothing in Mexico or Argentina is a documented, keyless point-forecast API.

### Cited Findings

**USA: NWS api.weather.gov**
- What it offers: points (`/points/{lat},{lon}`), forecast (`/gridpoints/{office}/{x},{y}/forecast`), hourly and raw gridpoint data, alerts (`/alerts/active?area=`), and station observations (`/stations/{id}/observations`). The radar endpoints give "status data only", not display imagery. — [NWS API docs](https://www.weather.gov/documentation/services-web-api)
- Alert formats: CAP (`application/cap+xml`), JSON-LD, GeoJSON and ATOM. — [NWS API docs](https://www.weather.gov/documentation/services-web-api)
- Terms: "All of the information presented via the API is intended to be open data, free to use for any purpose." No key is needed, but "A User Agent is required to identify your application" (example: `(myweatherapp.com, contact@myweatherapp.com)`). — [NWS API docs](https://www.weather.gov/documentation/services-web-api)
- Rate limit: "reasonable rate limits in place to prevent abuse". The figure is not published, and a request over the limit can be retried, typically after about 5 seconds. Apps "may cache the grid for a location". — [NWS API docs](https://www.weather.gov/documentation/services-web-api)
- Test request on 9 Dec 2026: `GET /alerts/active?point=40.71,-74.0` returned HTTP 200 with `Access-Control-Allow-Origin: *` and `Cache-Control: public, max-age=5`, and a GeoJSON FeatureCollection with no active alerts. — test request (api.weather.gov)
- Radar imagery: NWS mapservices offers "Quality Controlled 1km x 1km CONUS Radar Base Reflectivity" as an ArcGIS MapServer and ImageServer with WMS capability and a four-hour time slider. — [mapservices.weather.noaa.gov radar_base_reflectivity](https://mapservices.weather.noaa.gov/eventdriven/rest/services/radar/radar_base_reflectivity/MapServer); [ImageServer](https://mapservices.weather.noaa.gov/eventdriven/rest/services/radar/radar_base_reflectivity_time/ImageServer)
- MRMS composite radar: NCEP's opengeo directory lists CONUS MRMS WMS layers BREF QCD (base reflectivity) and CREF QCD (composite reflectivity). — [opengeo.ncep.noaa.gov](https://opengeo.ncep.noaa.gov/)
- nowCOAST: a 2023 notice gives a GeoServer WMS for weather radar observations (NWS base reflectivity mosaic for CONUS, Hawaii, Puerto Rico and Alaska). It is dated 2023, so the current URL is not verified. — [nowCOAST status attachment, 2023](https://www.lstsrv.ncep.noaa.gov/pipermail/ncep.list.nos-nowcoast-status/attachments/20230306/993054da/attachment-0001.pdf)
- NHC: basin GIS RSS feeds (gis-at.xml, gis-ep.xml, gis-cp.xml) and a static-name `CurrentStorms.json` with an `activeStorms` array. NHC calls the feeds "experimental" and says they "may not be available 24 hours a day, seven days a week". — [NHC GIS RSS](https://www.nhc.noaa.gov/gis/rss.php); [NHC Tropical Cyclone Status JSON reference](https://www.nhc.noaa.gov/productexamples/NHC_Tropical_Cyclone_Status_JSON_File_Reference.pdf)
- Breezy Weather uses NWS (keyless) for forecast, current conditions and alerts in the US, Puerto Rico and the US Virgin Islands. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Canada: ECCC / MSC (GeoMet, api.weather.gc.ca, Datamart)**
- Licence: "Environment and Climate Change Canada Data Services End-use Licence", v2.1.1, dated August 2026. It grants a "worldwide, royalty-free, perpetual, non-exclusive licence to use the Information, including for commercial purposes". Attribution: "Data Source: Environment and Climate Change Canada". For watches and warnings, the content and intent must not be altered, and users must not imply endorsement by ECCC. — [MSC open data licence](https://eccc-msc.github.io/open-data/licence/readme_en/)
- Usage policy: a threshold of about 86,400 requests per day (roughly one per second). "Any consistent usage over this limit may be subject to having access limited or otherwise revoked". Datamart wget/curl access is for ad hoc retrieval; systematic retrieval should use AMQPS. — [MSC usage policy](https://eccc-msc.github.io/open-data/usage-policy/readme_en) (via search summary)
- Test request on 9 Dec 2026: the `https://api.weather.gc.ca/collections` list includes `weather-alerts`, `citypageweather-realtime`, `swob-realtime`, `aqhi-forecasts-realtime` and `aqhi-observations-realtime`. — test request (api.weather.gc.ca)
- Alerts: CAP XML on the MSC Datamart, plus a GeoMet WMS layer `Current-Alerts`. — [MSC alerts readme](https://eccc-msc.github.io/open-data/msc-data/alerts/readme_alerts_en/)
- Radar: GeoMet WMS radar layers (for example RADAR_1KM_RRAI, the 1 km rain-rate mosaic over North America) refresh every 6 minutes and keep the last 3 hours. — [MSC radar on GeoMet](https://eccc-msc.github.io/open-data/msc-data/obs_radar/readme_radar_geomet_en); [Open Canada record](https://open.canada.ca/data/en/dataset/37aecae5-7783-4274-b595-df02aa003ac3)
- Breezy Weather uses ECCC keyless for forecast, current conditions, alerts and normals. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Brazil: INMET**
- The WMO Register of Alerting Authorities lists INMET with a CAP feed at `http://alert-as.inmet.gov.br/cap_12/rss/alert-as.rss`. — [WMO register, INMET](https://alertingauthority.wmo.int/authorities.php?recId=22)
- A WIS2 discovery record "CAP Alerts published by br-inmet" describes warnings in CAP format. — [WIS2 GDC record](https://wis2-gdc.weather.gc.ca/collections/wis2-discovery-metadata/items/urn:wmo:md:br-inmet:alerts?f=html)
- `apiprevmet3.inmet.gov.br/avisos/rss` is known only from a third-party aggregator. No official API documentation or terms were found. — [Feeder listing](https://feeder.co/discover/59096e20ca/alertas2-inmet-gov-br)

**Argentina: SMN**
- SMN data policy: the open-data category is published under Creative Commons Atribución 2.5 Argentina, citing SMN. — [SMN data policy, argentina.gob.ar](https://argentina.gob.ar/normativa/361173_disp25_pdf/archivo) (via search summary)
- datos.gob.ar holds SMN file datasets: a 5-day forecast, hourly data, stations, and "alertas 365 días" (last updated 2019). These are downloadable files, not an API. — [datos.gob.ar SMN](https://www.datos.gob.ar/dataset?organization=smn); [alerts dataset](https://datos.gob.ar/ar/dataset/smn-alertas-meteorologicas-365-dias)

**Mexico: SMN / CONAGUA**
- No official API documentation was found. Third parties describe a gzip-compressed national daily municipal-forecast JSON, and a Tamaulipas state wrapper says its data "proviene directamente de la API oficial de CONAGUA". — [Tamaulipas docs](https://documentacion.tamaulipas.gob.mx/books/servicio-de-informacion-meteorologica/page/servicios-web/export/pdf); [ClimaMX MCP](https://glama.ai/mcp/servers/hn7cjltqdl)

**Other Americas coverage seen in Breezy Weather**
- Météo-France covers French Guiana, Guadeloupe, Martinique, St Barthélemy, St Martin and St Pierre & Miquelon. DMI covers Greenland (forecast). The Met Office covers the Falklands (key required). — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

### Inferences
- **USA verdict: USE.** Forecast, hourly, observations and CAP/GeoJSON alerts are all keyless, and a CORS `*` response suggests the API is designed for direct clients. For the required User-Agent, use a single app-level string with a contact URL or email. Radar comes from mapservices.weather.noaa.gov (WMS/ImageServer) or the MRMS WMS on opengeo. Add the NHC `CurrentStorms.json` for hurricane season.
- **Canada verdict: USE.** The licence expressly allows commercial use. The about-86,400-requests-a-day threshold reads as a per-client figure, which one phone will never approach. citypageweather and weather-alerts come from the OGC API, and radar from GeoMet WMS. Show "Data Source: Environment and Climate Change Canada" and do not alter warnings.
- **Brazil verdict: CAP alerts only, after checking.** The feed is listed in the WMO register, but there are no documented reuse terms, so it is a candidate for alerts and needs a terms check. There is no documented forecast API.
- **Argentina and Mexico verdict: SKIP for now.** There is no documented phone-friendly API. A global model, or the WMO-registered CAP feeds if they exist (not verified for these two), would have to fill the gap.

### Gaps
- Whether NWS sets a rate limit per IP or per User-Agent is not stated. The exact current nowCOAST WMS URL (after 2023) and the opengeo GeoServer layer names were not verified.
- SPC feeds (convective outlooks RSS/GeoJSON, mesoscale discussions) were not found in this session, and their terms are unverified. NOAA content is generally US-government work, but that was not confirmed on an SPC page.
- The languages in ECCC CAP were not confirmed on the alerts page (ECCC normally publishes English and French). The update cadence of the CAP Datamart feed was not stated.
- No licence was found for INMET CAP. Other Latin American services (Chile DMC, Colombia IDEAM, Peru SENAMHI, Uruguay INUMET, Caribbean) were not researched. The WMO Register of Alerting Authorities (alertingauthority.wmo.int) is the best lead for their CAP feeds.

---

## Q2. Europe: what each national service offers, its terms, and a verdict

### Takeaway
The clear "use directly" group is the Nordic and central services with CC BY 4.0 and no key: DMI (keyless since 2025-26), SMHI, FMI, GeoSphere Austria, DWD open data (and Bright Sky on top of it), Met Éireann, IPMA (but non-profit only), and Iceland's IMO. Several big services are blocked by Minhad's no-server or no-shared-key rules: MET Norway's terms say mobile apps should go through a proxy, KNMI forbids distributing keys in apps, and the Met Office, AEMET and Météo-France all need per-account keys. MeteoSwiss is open (CC BY 4.0) but offers files only, with a point-forecast API due as a beta by mid-February 2027.

### Cited Findings

**UK: Met Office Weather DataHub**
- Free site-specific (Global Spot) plan: up to 360 calls per day. "Any unused data will not be carried over to the following day". Paid tiers start at 900 calls per day for £8.00. — [DataHub site-specific pricing](https://datahub.metoffice.gov.uk/pricing/site-specific); [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- Warnings API: "free to access within the usage limits", with a daily quota of 20,000 calls. — [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- Licence: "a perpetual, worldwide, non-exclusive, non-transferable licence". A key "cannot be transferred from one application to another". Attribution: "Powered by Met Office data". Commercial use: "Yes. Subject to the terms of the licence granted to you." — [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- The FAQ does not say whether a key may be embedded in a distributed mobile app. — [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- Breezy Weather requires each user to subscribe to the free Global Spot product and enter their own key. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Ireland: Met Éireann**
- Point forecast API: `http://openaccess.pf.api.met.ie/metno-wdb2ts/locationforecast?lat=..;long=..`. It is keyless, "best-effort", with no published rate limit. — [data.gov.ie Met Éireann forecast API](https://data.gov.ie/dataset/met-eireann-forecast-api)
- Licence: "Met Eireann Custom Open Data Licence", based on CC BY 4.0, with the condition "if you use the API to display forecast data on a public website, you must also display our warnings". Warnings must be kept current, expired ones removed, and their material content not altered. Attribution: "Met Éireann must be acknowledged as the source." — [data.gov.ie forecast API](https://data.gov.ie/dataset/met-eireann-forecast-api); [data.gov.ie weather warnings](https://data.gov.ie/en_GB/dataset/weather-warnings)
- Warnings feeds: RSS at `met.ie/warningsxml/rss.xml` and JSON at `met.ie/Open_Data/json/warning_IRELAND.json`. — [data.gov.ie weather warnings](https://data.gov.ie/en_GB/dataset/weather-warnings)
- The forecast uses HARMONIE for 0–54 h hourly, then ECMWF. — [UCC summary](https://ucc.ie/en/eel/posts/met-eireann-public-forecast-data.html)

**Germany: DWD open data, and Bright Sky**
- opendata.dwd.de: access needs no registration, and the data is free under DWD's legal mandate. — [opendata.dwd.de README](https://opendata.dwd.de/README.txt)
- Licence: CC BY 4.0 since 2024 (CDC change log v24.03). The terms PDF is dated May 2024 and refers to dwd.de/copyright. — [DWD Terms of use PDF](https://opendata.dwd.de:443/climate_environment/CDC/Terms_of_use.pdf); [CDC change log](https://opendata.dwd.de/climate_environment/CDC/Change_log_CDC_ftp.txt)
- Attribution: "Source: Deutscher Wetterdienst" for unaltered data. This comes from a third-party summary; DWD's own template page could not be opened (dwd.de/copyright returned 404 to the fetcher). — [wradlib attribution notes](https://docs.wradlib.org/projects/radolan/en/latest/data/ATTRIBUTION.html)
- DWD GeoServer (maps.dwd.de) offers OGC WMS and WFS for selected open data, including warning areas. openHAB's "DWD Unwetter" binding pulls warnings from it. — [Brandenburg workshop slides, 2019](https://geoportal.brandenburg.de/fileadmin/publicdata/gdi-brandenburg/veranstaltungen/2019-06-13_ap-ws_bb/2019-06-13_wetterdaten_dwd_rudoplh.pdf); [openHAB DWD Unwetter](https://next.openhab.org/addons/bindings/dwdunwetter/)
- Bright Sky (third party, a JSON wrapper over DWD): "No API key required!" and "free-to-use for all purposes". "the DWD's Terms of Use apply to all data you retrieve through the API". Endpoints include `/weather`, `/current_weather`, `/radar` and `/alerts`. No rate limit is published. It runs on donations and sponsorship, and self-hosting is possible. — [brightsky.dev](https://brightsky.dev/)
- Breezy Weather uses Bright Sky for forecast, current conditions, nowcast and alerts in Germany. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**France: Météo-France**
- portail-api.meteofrance.fr requires an account and a subscription to each API, then generating a token, API key or Application ID. Tokens last at most 1 hour (from community wrappers, not official docs). — [meteofrance-publicapi (PyPI)](https://pypi.org/project/meteofrance_publicapi); [GitHub wrapper](https://github.com/antoinetavant/meteofranceapi)
- Vigilance (warnings) dataset: licence "Licence Ouverte / Open Licence version 2.0", with the note "ces données ne sont accessibles que via le portail API de Météo-France". It offers JSON bulletins and risk timelines plus PNG maps. The dataset was marked archived, last updated 1 April 2026. — [data.gouv.fr API Vigilance](https://www.data.gouv.fr/datasets/api-vigilance-meteorologique-en-temps-reel)
- meteo.data.gouv.fr (launched 2024) hosts Météo-France open data files (AROME, observations) on data.gouv.fr. — [data.gouv.fr post](https://www.data.gouv.fr/posts/lancement-de-meteo-data-gouv-fr); [Météo-France datasets](https://www.data.gouv.fr/organizations/meteo-france/datasets)
- The portail-api FAQ is a JavaScript application and could not be read. No official rate limit or app-distribution terms were found. — [portail-api FAQ](https://portail-api.meteofrance.fr/web/fr/faq)
- Breezy Weather lists Météo-France as keyless, with forecast, current conditions, nowcast and alerts. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Netherlands: KNMI Data Platform**
- Anonymous key: "provides unregistered access to open data and is shared among all unregistered users"; "available till the 1st of August 2027". Limits: 50 requests per minute and 3,000 requests per hour, both shared among all anonymous users. Registered key: 200 requests per second and 1,000 requests per hour. "For normal usage, we recommend to use the registered key." — [KNMI Open Data API](https://developer.dataplatform.knmi.nl/open-data-api)
- Fair-use policy: the anonymous key is for "public, unauthenticated clients". "Accounts and keys are personal" and "should not be shared with, resold to, or distributed to third parties". Do not "embed an API key in a public web client, mobile app, browser extension or WMS client configuration that you distribute to your users"; use a backend proxy instead. Most datasets are CC BY 4.0. — [KNMI fair use](https://developer.dataplatform.knmi.nl/fair-use)
- APIs: Open Data API (file download), Notification Service, EDR API and WMS all require a key. A search summary of the KNMI docs says WMS anonymous access is 1 request per second per IP and 1,000 per hour shared. — [KNMI APIs](https://developer.dataplatform.knmi.nl/apis); [KNMI WMS](https://developer.dataplatform.knmi.nl/wms)

**Belgium: RMI / KMI**
- opendata.meteo.be offers INSPIRE data and an OWS/WMS endpoint at `opendata.meteo.be/service/ows`. "part of our data is freely available via our Open data platform", and other data must be requested. — [opendata.meteo.be](https://opendata.meteo.be); [meteo.be data](https://www.meteo.be/nl/diensten/data)
- AWS data is CC BY 4.0, according to a third party (wetterdienst). No licence was found for radar. — [wetterdienst RMI](https://wetterdienst.readthedocs.io/en/latest/data/provider/rmi/index.html)

**Switzerland: MeteoSwiss Open Data (2025)**
- Terms: CC BY 4.0. Data may be reused "without restriction", even commercially, with the credit "Source: MeteoSwiss" and no implied endorsement. Warnings must be reproduced "promptly and without altering the content". Excessive access frequency or repeated downloads of the same content are prohibited. — [MeteoSwiss OGD terms of use](https://opendatadocs.meteoswiss.ch/general/terms-of-use)
- Access is files only. "The available data can either be downloaded manually or obtained automatically as files." Query API: "this option will not be available before end of 2026." — [opendatadocs.meteoswiss.ch](https://opendatadocs.meteoswiss.ch/)
- Roadmap (read 9 Dec 2026): a beta of "Local forecast data" via an FSDI OGC Feature API "is being developed until mid-February 2027", alongside an OGC EDR API for ICON-CH1/2-EPS. Hourly pollen is updated every 20 minutes. Radar real-time provision was improved by the end of August 2026. — [MeteoSwiss roadmap](https://opendatadocs.meteoswiss.ch/general/roadmap)
- Open data started in 2025. Sources differ on the date (1 April or 22 May 2025). — [MeteoSwiss press release 2025](https://www.meteoswiss.admin.ch/about-us/media/press-releases/2025/weather-and-climate-data-freely-available.html)

**Austria: GeoSphere Data Hub**
- "All data that is publicly accessible without authentication is licensed under" CC BY 4.0. — [GeoSphere Dataset API docs](https://dataset.api.hub.geosphere.at/v1/docs/)
- Limits: "5 requests per second" and "240 requests per hour"; HTTP 429 when exceeded. Request size is capped at 1,000,000 values for JSON or CSV. — [GeoSphere request limit](https://dataset.api.hub.geosphere.at/v1/docs/user-guide/request-limit.html)
- Credit: "Data source: GeoSphere Austria". — [Data Hub legal](https://data.hub.geosphere.at/en/legal)
- Datasets: a nowcast `nowcast-v1-15min-1km` (added 2023) and warnings `warnungen-v1` per municipality, which do not cover high alpine areas. — [GeoSphere changelog](https://dataset.api.hub.geosphere.at/v1/docs/changelog.html); [warnungen-v1](https://data.hub.geosphere.at/en/dataset/warnungen-v1)
- Breezy uses GeoSphere keyless for forecast, air quality, nowcast and alerts. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Spain: AEMET OpenData**
- A key is required. "El API Key se genera a partir de la dirección de correo electrónico del usuario." Keys count and attribute each user's access. Reuse: "Autorizado el uso de la información y su reproducción citando a Aemet como autora de la misma." Data is free under Law 18/2015 on public-sector reuse. The page says nothing about rate limits or distributing keys in apps. — [AEMET OpenData info](https://opendata.aemet.es/centrodedescargas/info)
- Breezy says: "This source requires an API key." — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Portugal: IPMA**
- Keyless JSON at api.ipma.pt. It offers 5-day city forecasts, warnings (`/open-data/forecast/warnings/warnings_www.json`, up to 3 days), station observations, a UV forecast (3 days), sea state and fire risk. Forecasts are updated twice a day. — [api.ipma.pt](https://api.ipma.pt/)
- Conditions: "O Utilizador deve referir, sempre, a fonte de informação." Use is allowed for personal or public use "desde que dessa utilização não decorram finalidades lucrativas ou ofensivas" (provided it does not serve profit-making or offensive purposes). IPMA asks users to email webmaster@ipma.pt describing their use. No rate limits are stated. — [api.ipma.pt](https://api.ipma.pt/)

**Italy**
- Meteo AM (Aeronautica Militare) reserves all rights over its forecasts and observations, and third-party value-added use needs a licence. No public API was found. — [Meteo AM conditions](https://www.meteoam.it/page/condizioni-di-utilizzo-disclaimer)
- ECMWF became fully open data from 1 October 2025 (Real-time Catalogue under CC BY 4.0), as noted by Meteo AM. — [Meteo AM news](https://www.meteoam.it/it/in-primo-piano/meteorologia---da-ottobre-entra-in-vigore-la-nuova-data-policy-dell-ecmwf-)
- Breezy uses Meteo AM keyless (forecast and current) for Italy, San Marino and the Vatican. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Poland: IMGW-PIB**
- A keyless public API at `danepubliczne.imgw.pl/api/data` (observations, hydro and warnings) is documented only by example URLs at /pl/apiinfo. Rules: `danepubliczne.imgw.pl/regulations` and the regulamin PDF (not read). — [apis.io IMGW](https://apis.io/providers/imgw-pl/); [imgw_api_client](https://github.com/kowalpy/imgw_api_client)
- A separate IMGW terms page covers use "for business purposes, on websites containing advertisements". — [IMGW terms (aviation site)](https://awiacja.imgw.pl/?p=150)

**Czechia: ČHMÚ**
- CAP warnings on opendata.chmi.cz with a CAP profile document. The distribution scope is "Public – unrestricted". Radar product descriptions are also on opendata.chmi.cz. — [ČHMÚ CAP documentation](https://opendata.chmi.cz/meteorology/weather/alerts/metadata/Dokumentace_CAP.pdf); [radar description](https://opendata.chmi.cz/meteorology/weather/radar/radar_popis_cz.pdf)

**Nordics**
- **SMHI (Sweden):** open data under "Creative Commons Erkännande 4.0 SE" (CC BY 4.0), commercial use allowed. Impact-based warnings (terms effective 26 Oct 2021) are free including commercial use: "Informationen får inte ändras och källan till informationen skall alltid anges." Use only documented APIs, cache, and do not bulk-request. The page was last updated 15 June 2026. — [SMHI villkor](https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning)
- **FMI (Finland):** CC BY 4.0 for FMI open datasets and air-quality data. — [FMI open data licence](https://en.ilmatieteenlaitos.fi/open-data-licence). Breezy uses FMI keyless for forecast, current conditions, air quality (4 days), alerts and normals. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- **DMI (Denmark):** "you can now access all endpoints directly, neither registration, nor API key are needed". Old keys "will just be ignored". Fair use applies and rate limiting may follow misuse. — [DMI authentication](https://www.dmi.dk/friedata/dokumentation/authentication). The licence is CC BY 4.0 (terms changed 30 Nov 2023), commercial use allowed. "Applications for mobile units may not update data through DMI's web services when the application is not active", and continuous background updating should be avoided. — [DMI terms of use](https://www.dmi.dk/friedata/dokumentation/terms-of-use). Older govcloud docs still describe per-API keys and are stale. — [opendatadocs.dmi.govcloud.dk](https://opendatadocs.dmi.govcloud.dk/Basics). The forecast EDR `/grib` endpoint was removed on 1 Nov 2026. — (search summary of [DMI docs](https://www.dmi.dk/friedata/dokumentation-paa-engelsk))
- **MET Norway (api.met.no, including MetAlerts):** the Terms of Service were last revised 2026-11-05. "Browsers and mobile apps should not contact the API directly, but instead use a local proxy (backend for frontend) server". "Applications on mobile devices must not retrieve new data as long as the application is not in use." Keep traffic under 20 requests per second "per application (total, not per client)". A User-Agent is required, and generic ones such as okhttp or Dalvik are rejected with 403. The licence is CC BY 4.0. — [api.met.no Terms of Service](https://api.met.no/doc/TermsOfService); [nowcast 2.0 docs](https://api.met.no/weatherapi/nowcast/2.0/documentation)
- **MetAlerts 2.0:** CAP XML per alert, RSS listing, and GeoJSON (beta); languages `no` and `en`; endpoints `/current`, `/all`, `/archive`, with lat/lon filtering. "Do not download each CAP file more than once." — [MetAlerts 2.0 docs](https://api.met.no/weatherapi/metalerts/2.0/documentation)

**Iceland: Veðurstofa Íslands (IMO)**
- "Unless stated otherwise, there are no restrictions on the use of IMO data, neither for private nor commercial use." Credit IMO and the download date. IMO "reserves the right to close access to data without notice". — [IMO conditions](https://en.vedur.is/about-imo/the-web/conditions)
- The island.is CKAN lists an IMO weather API (OpenAPI), an active-warnings feed, and CAP forecast-area definitions. — [ckan.island.is vedur](https://ckan.island.is/dataset/vedur)
- Breezy uses IMO keyless for forecast, current conditions and alerts. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Baltic countries**
- Breezy uses Estonia's Ilmateenistus (forecast, 4-day hourly), Latvia's LVĢMC (forecast, current conditions, air quality; alerts in progress) and Lithuania's LHMT (forecast, current conditions, alerts), all keyless. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**Greece: EMY / HNMS**
- Third-party projects describe keyless public endpoints at `api.emy.gr` (forecasts, CAP alerts in Greek and English, marine, climate) with no live observations. No official EMY terms were found. — [EMY MCP server](https://glama.ai/mcp/servers/aristath/EMY-MCP)

**Turkey: MGM**
- Breezy uses MGM keyless for forecast, current conditions, alerts and normals. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md). A search found no documented MGM open-data API or terms.

### Inferences
**Per-country verdicts for Minhad**
- **Denmark (DMI): USE.** Keyless, CC BY 4.0, commercial use allowed. Obey the rule against background refresh when the app is inactive, which also affects Wear OS complications and widgets.
- **Sweden (SMHI): USE.** CC BY 4.0, and warnings may be used commercially if unaltered.
- **Finland (FMI): USE.** CC BY 4.0. Confirm the WFS limits first (see Gaps).
- **Austria (GeoSphere): USE.** CC BY 4.0, keyless, with a 15-minute nowcast and warnings. The 240-requests-an-hour limit appears to be per client; if it were global, it would be unusable.
- **Ireland (Met Éireann): USE.** Keyless point forecast and warnings JSON. The licence obliges Minhad to show Met Éireann warnings wherever it shows the forecast.
- **Iceland (IMO): USE**, subject to confirming that the api.vedur.is endpoints are the documented ones.
- **Germany (DWD): USE.** CC BY 4.0. DWD open data itself is file-based (MOSMIX KMZ, radar composites) and not phone-friendly. DWD GeoServer WMS works for radar and warning maps, with layer names to be confirmed.
- **Bright Sky: USE WITH CAUTION.** Its terms allow any purpose, but it is a donation-funded third party with no stated capacity for a popular app. Self-hosting would break the no-server rule.
- **Portugal (IPMA): PROBABLY USE.** Keyless and phone-friendly. However, "não decorram finalidades lucrativas" (no profit-making purpose) must be weighed: a free app with an optional tip arguably qualifies, but this is a legal judgement for the owner.
- **Norway (MET Norway): DO NOT CALL DIRECTLY.** The ToS says mobile apps should use a proxy, and the 20-requests-a-second limit is per application in total. Breezy calls it directly regardless, but that is not "within terms". Get Norwegian warnings from MeteoAlarm instead.
- **Netherlands (KNMI): NOT VIABLE AT SCALE.** The anonymous key is permitted in public clients, but 3,000 requests an hour shared by every anonymous user in the world is far too little, and registered keys may not be embedded. Get Dutch warnings from MeteoAlarm.
- **UK (Met Office): ONLY AS "BRING YOUR OWN KEY".** 360 calls a day per key cannot be shared across users, and keys are tied to one application. Use MeteoAlarm for UK warnings, which the UK publishes there.
- **Spain (AEMET): ONLY AS "BRING YOUR OWN KEY".** Keys are tied to a user's email, and the terms are silent on embedding.
- **France (Météo-France): NOT DIRECT** without a per-account token from the portal. Use MeteoAlarm for French warnings and a global model for forecasts. Breezy's keyless Météo-France access is probably not via the documented portail-api (unverified, see Gaps).
- **Switzerland (MeteoSwiss): WAIT.** Open and commercial-friendly, but the files are not phone-sized until the OGC Feature API beta (due mid-February 2027). Use MeteoAlarm for Swiss warnings.
- **Italy (Meteo AM): SKIP**, because the terms are restrictive. Use MeteoAlarm for warnings and ECMWF-based global data, which is open since October 2025.
- **Poland, Czechia, Belgium, Greece, Turkey and the Baltics: PENDING TERMS.** Feeds exist (IMGW API, ČHMÚ CAP, RMI WMS, EMY, MGM), but their reuse terms were not confirmed. Use MeteoAlarm in the meantime.

### Gaps
- FMI WFS request limits and whether a key is needed (historically 20,000 requests a day and keyless) could not be confirmed this session; the manual was not read.
- The Met Office DataHub T&Cs were not read for any clause on embedding keys in distributed apps.
- The Météo-France portail-api CGU, rate limits and whether a token may ship in an app could not be read (JavaScript site). How Breezy gets keyless Météo-France data was not verified; it may use the Météo-France app's own endpoints, which would not count as a documented public service.
- The DWD copyright page returned 404. DWD's exact attribution template and the current maps.dwd.de layer names (radar and warnings) were not verified.
- Bright Sky's `/radar` details (5-minute interval, roughly 2-hour forecast) could not be read; the docs page is a JavaScript application.
- Not read: the IMGW regulamin, the ČHMÚ open-data licence, the RMI radar licence, EMY's official terms, MGM's API and terms, the licences for Estonian, Latvian and Lithuanian APIs (for example api.meteo.lt), Italy's ItaliaMeteo/ARPAE licence, and the Belgian and Luxembourg (MeteoLux) terms.
- Whether GeoSphere's 240-requests-an-hour limit applies per IP or across all users is not stated.
- The MET Norway MetAlerts licence text was not read separately; it falls under the same api.met.no ToS.

---

## Q3. Europe-wide: MeteoAlarm and the EUMETNET OPERA radar composite

### Takeaway
MeteoAlarm's Atom feeds at feeds.meteoalarm.org are keyless, carry a CC BY 4.0 licence link and "Data provided by EUMETNET members", and link to per-warning CAP files. That makes them the best single source of official warnings for roughly 45 European countries. They are heavy, though: the Germany feed is about 5 MB. A newer MeteoGate public API (OGC EDR) exists, but whether it needs a key is unclear. The OPERA composite has been CC BY 4.0 since November 2025 and open via MeteoGate since 20 May 2026, but it ships as raw radar files, not map tiles.

### Cited Findings
- feeds.meteoalarm.org: one Atom feed per country (about 45 countries), with WebSub subscription links. The footer shows "License (CC BY 4.0)" and "Data provided by EUMETNET members". It also links to an API Portal and the contact meteoalarm@geosphere.at. — [feeds.meteoalarm.org](https://feeds.meteoalarm.org/)
- Test request on 9 Dec 2026: `GET https://feeds.meteoalarm.org/feeds/meteoalarm-legacy-atom-germany` returned HTTP 200 with `content-length: 5048952` (about 5 MB) and `cache-control: max-age=0, private, must-revalidate`. It held about 5,744 entries carrying `cap:` fields (event, onset, expires, areaDesc, geocode and so on), each linking to a CAP file such as `https://feeds.meteoalarm.org/api/v1/warnings/feeds-germany/{uuid}` (`type="application/cap+xml"`). — test request (feeds.meteoalarm.org)
- api.meteoalarm.org lists four groups:
  - "MeteoGate Public API": "Free access to the public", with data from 33 EUMETNET members and a "Get your API key" link.
  - "MeteoAlarm Direct APIs": MQTT and EDR, with "Token-based access for approved re-users".
  - The Hub API, for members only, used to submit CAP 1.2.
  - The Atom feeds.

  The OGC EDR endpoint is `https://api.meteoalarm.org/edr/v1`. No rate limits are stated. — [api.meteoalarm.org](https://api.meteoalarm.org/)
- The MeteoAlarm terms-and-conditions and redistribution-hub pages are JavaScript applications, and their body text could not be read. — [terms page](https://www.meteoalarm.org/en/live/page/terms-and-conditions); [redistribution hub](https://meteoalarm.org/en/live/page/redistribution-hub)
- OPERA: "The property rights of OPERA composite products are held by EUMETNET, which has decided to distribute these products under the CC BY 4.0 license." Composites were approved for CC BY 4.0 and open delivery from the OPERA 2025b release (18 Nov 2025). Onboarding of the Open Radar Data API on MeteoGate was finalised on 20 May 2026, and "whitelisting is no longer needed". Single-site data licences vary by provider (Météo-France's is Etalab 2.0). — [EUMETNET ORD docs](https://eumetnet.github.io/openradardata-documentation/1-ORD-API-overview/); [ORD access docs](https://eumetnet.github.io/openradardata-documentation/2-ORD-API-discovering-and-accessing-data/)
- The OPERA composite is produced every 15 minutes at 2 km resolution. — [RMI weather radars page](https://www.meteo.be/en/instruments/weather-radars) (via search summary)

### Inferences
- **MeteoAlarm verdict: USE the Atom feeds for European warnings.** They are keyless, CC BY 4.0, and include official national warnings from countries whose own APIs Minhad cannot use (UK, France, Netherlands, Norway, Spain, Italy, Switzerland). However, a full-country Atom feed of 5 MB per refresh is a bad fit for phones, and especially for watches. Prefer filtering per region, fetching CAP files individually, or the MeteoGate EDR point query once its key requirement is confirmed.
- **OPERA verdict: NOT PHONE-READY.** The licence is fine (CC BY 4.0), but the product is HDF5/ODIM composites every 15 minutes. A phone would have to download and render each composite itself, with no tile service, so it does not fit a no-server app.

### Gaps
- MeteoAlarm's own terms text (attribution wording, rules on altering warnings, redistribution conditions) could not be read.
- Whether the MeteoGate public EDR needs a key, and if so whether it may be embedded, is unknown.
- The languages in MeteoAlarm CAP: the Germany Atom entries were tagged `hreflang="en"`, but the multilingual content of the CAP files themselves was not checked.
- Whether MeteoGate offers OPERA as WMS or tiles was not checked.

---

## Q4. Which services give official CAP warnings a phone can fetch directly, and in which languages?

### Takeaway
Keyless CAP or CAP-derived warnings were confirmed from NWS (US), ECCC (Canada), MeteoAlarm (about 45 European countries), MET Norway (no/en, but the proxy rule applies), ČHMÚ (Czechia), INMET (Brazil, via the WMO register) and Iceland. Ireland, Portugal, Austria and SMHI publish warnings as JSON, RSS or datasets rather than confirmed CAP.

### Cited Findings
- NWS: CAP, JSON-LD, GeoJSON and ATOM, keyless (English; Spanish not checked). — [NWS API docs](https://www.weather.gov/documentation/services-web-api)
- ECCC: CAP XML on Datamart, OGC API `weather-alerts`, and WMS `Current-Alerts`. — [MSC alerts](https://eccc-msc.github.io/open-data/msc-data/alerts/readme_alerts_en/); test request
- MeteoAlarm: Atom feeds with CAP links, CC BY 4.0. — [feeds.meteoalarm.org](https://feeds.meteoalarm.org/); test request
- MET Norway MetAlerts: CAP, languages `no` and `en`. — [MetAlerts docs](https://api.met.no/weatherapi/metalerts/2.0/documentation)
- ČHMÚ: CAP XML profile, distribution "Public – unrestricted". — [ČHMÚ CAP doc](https://opendata.chmi.cz/meteorology/weather/alerts/metadata/Dokumentace_CAP.pdf)
- INMET: CAP 1.2 RSS. — [WMO register](https://alertingauthority.wmo.int/authorities.php?recId=22)
- Iceland: active-warnings feed and CAP areas. — [ckan.island.is](https://ckan.island.is/dataset/vedur)
- Ireland: RSS and JSON warnings. — [data.gov.ie](https://data.gov.ie/en_GB/dataset/weather-warnings)
- Portugal: JSON warnings. — [api.ipma.pt](https://api.ipma.pt/)
- Austria: warnings dataset per municipality. — [warnungen-v1](https://data.hub.geosphere.at/en/dataset/warnungen-v1)
- Greece: CAP in Greek and English, according to a third party. — [EMY MCP](https://glama.ai/mcp/servers/aristath/EMY-MCP)

### Inferences
- A practical design is NWS and ECCC CAP for North America plus MeteoAlarm for Europe, with national feeds as an upgrade where the terms are clear (DMI, SMHI, FMI, GeoSphere, Met Éireann, IPMA).
- Most licences (ECCC, MeteoSwiss, SMHI, Met Éireann) forbid altering warning content, so Minhad should show the official text verbatim, translating only as a clearly labelled extra if at all.

### Gaps
- The languages per country inside MeteoAlarm CAP were not checked. The Spanish-language NWS alerts and ECCC French CAP were not confirmed in this session.

---

## Q5. Which give free radar imagery usable as map tiles from a phone?

### Takeaway
Keyless WMS radar suitable for phone map overlays: NWS/NOAA (mapservices and MRMS on opengeo), ECCC GeoMet (6-minute refresh, 3 hours of history, all of North America) and DWD GeoServer (Germany, layer names not verified). KNMI WMS needs a key. MeteoSwiss and OPERA radar are files only.

### Cited Findings
- NWS 1 km CONUS base reflectivity as MapServer and ImageServer with WMS and a 4-hour time slider. — [mapservices.weather.noaa.gov](https://mapservices.weather.noaa.gov/eventdriven/rest/services/radar/radar_base_reflectivity_time/ImageServer)
- MRMS BREF and CREF WMS. — [opengeo.ncep.noaa.gov](https://opengeo.ncep.noaa.gov/)
- ECCC GeoMet radar WMS (RADAR_1KM_RRAI and others), 6-minute refresh, 3 hours kept. — [MSC radar GeoMet](https://eccc-msc.github.io/open-data/msc-data/obs_radar/readme_radar_geomet_en)
- DWD GeoServer WMS. — [Brandenburg slides](https://geoportal.brandenburg.de/fileadmin/publicdata/gdi-brandenburg/veranstaltungen/2019-06-13_ap-ws_bb/2019-06-13_wetterdaten_dwd_rudoplh.pdf); Bright Sky `/radar` JSON. — [brightsky.dev](https://brightsky.dev/)
- KNMI WMS needs a key, and keys may not be embedded in apps. — [KNMI fair use](https://developer.dataplatform.knmi.nl/fair-use)
- RMI WMS at opendata.meteo.be (radar licence unknown). — [opendata.meteo.be](https://opendata.meteo.be)
- MeteoSwiss radar is files via FSDI. — [MeteoSwiss radar products](https://opendatadocs.meteoswiss.ch/d-radar-data/d1-precipitation-radar-products)
- OPERA is HDF5 via MeteoGate. — [ORD docs](https://eumetnet.github.io/openradardata-documentation/1-ORD-API-overview/)

### Inferences
- WMS GetMap with a 256-pixel bounding box per tile works from Android map SDKs (osmdroid or MapLibre raster sources), so NWS, ECCC and DWD can serve as tile sources without a server. Europe outside Germany has no keyless radar tile source confirmed here.

### Gaps
- Rate limits and acceptable-use rules for the NOAA mapservices and opengeo WMS were not found. DWD GeoServer layer names and limits were not verified. Radar WMS from FMI, SMHI, DMI, ČHMÚ and GeoSphere was not checked.

---

## Q6. Which give minute-by-minute (or near) rain nowcasts?

### Takeaway
No service confirmed a true 1-minute rain nowcast. The closest are MET Norway nowcast (2-hour, updated every 5 minutes, Nordic only, but the proxy rule blocks direct use), GeoSphere Austria (15-minute, 1 km), DWD radar via Bright Sky (Breezy lists it as nowcast) and Météo-France (Breezy lists nowcast for metropolitan France, via an unclear route).

### Cited Findings
- MET Norway nowcast 2.0: "Two-hour weather forecasts", updated every 5 minutes, covering Norway, Sweden, Finland and Denmark. It returns a `RadarCoverage` flag. — [nowcast 2.0 docs](https://api.met.no/weatherapi/nowcast/2.0/documentation)
- GeoSphere `nowcast-v1-15min-1km`. — [GeoSphere changelog](https://dataset.api.hub.geosphere.at/v1/docs/changelog.html)
- Breezy marks "Precipitation nowcasting" for Météo-France (metropolitan France), GeoSphere, Bright Sky (from v6.2.3) and MET Norway. — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

### Inferences
- For Germany (Bright Sky/DWD radar) and Austria (GeoSphere), Minhad can build a "rain in the next hour or two" chart without a server. NWS and ECCC offer no point nowcast, so the app would have to sample radar pixels from WMS itself (GetFeatureInfo on GeoMet is a possibility, not verified).

### Gaps
- Bright Sky's radar forecast horizon and step were not verified. Météo-France "pluie dans l'heure" availability on portail-api, and its terms, were not verified. Whether DMI, SMHI or FMI offer point nowcasts was not checked.

---

## Q7. Which need registration or a key, and may that key ship inside a free app?

### Takeaway
Keyless: NWS, ECCC, DMI (since 2025-26), SMHI, FMI, GeoSphere (public data), DWD, Bright Sky, Met Éireann, IPMA, IMO, MeteoAlarm Atom, MET Norway (keyless but needs a proxy). Key-bound, and not clearly allowed in a shipped app: the Met Office (per application, 360 calls a day), AEMET (tied to an email), Météo-France (account token), KNMI (registered keys expressly banned from apps; the anonymous key is allowed in public clients but its quota is shared globally), and the MeteoAlarm Direct APIs (approved re-users only).

### Cited Findings
- KNMI: do not "embed an API key in a public web client, mobile app ... that you distribute to your users". The anonymous key is for "public, unauthenticated clients", with shared limits of 50 requests a minute and 3,000 an hour. — [KNMI fair use](https://developer.dataplatform.knmi.nl/fair-use); [KNMI Open Data API](https://developer.dataplatform.knmi.nl/open-data-api)
- Met Office: a key "cannot be transferred from one application to another"; 360 calls a day free. — [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- AEMET: keys are generated from the user's email and count that user's access. — [AEMET info](https://opendata.aemet.es/centrodedescargas/info)
- DMI: "neither registration, nor API key are needed". — [DMI authentication](https://www.dmi.dk/friedata/dokumentation/authentication)
- MET Norway: mobile apps "should not contact the API directly". — [api.met.no ToS](https://api.met.no/doc/TermsOfService)

### Inferences
- No key-based service in scope clearly allows one shared key inside a popular free app. The only compliant way to offer the Met Office or AEMET is an optional "enter your own free key" setting, as Breezy does.

### Gaps
- The full text of the Met Office, AEMET and Météo-France terms on key distribution was not read.

---

## Q8. Which expressly allow commercial reuse, or reuse under CC BY or an equivalent?

### Takeaway
Most do, by express licence or CC BY 4.0:
- Express licence or open data: ECCC (commercial use stated), NWS ("any purpose"), the Met Office (commercial use under its licence), IMO (commercial use stated).
- CC BY 4.0: DWD, MeteoSwiss, DMI, SMHI, FMI, GeoSphere, KNMI (most datasets), MET Norway, MeteoAlarm feeds, OPERA composites, ECMWF (since October 2025).
- Other open licences: Met Éireann (CC BY-based custom licence), France (Etalab 2.0), Argentina (CC BY 2.5 AR).

The exceptions are IPMA (non-profit use only), Meteo AM (all rights reserved) and the unverified services.

### Cited Findings
- ECCC: "including for commercial purposes". — [ECCC licence](https://eccc-msc.github.io/open-data/licence/readme_en/)
- NWS: "free to use for any purpose". — [NWS](https://www.weather.gov/documentation/services-web-api)
- MeteoSwiss: CC BY 4.0, "even commercially". — [MeteoSwiss terms](https://opendatadocs.meteoswiss.ch/general/terms-of-use)
- DMI: CC BY 4.0, commercial use allowed. — [DMI terms](https://www.dmi.dk/friedata/dokumentation/terms-of-use)
- SMHI: CC BY 4.0, and warnings free for commercial use. — [SMHI](https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning)
- FMI: CC BY 4.0. — [FMI](https://en.ilmatieteenlaitos.fi/open-data-licence)
- GeoSphere: CC BY 4.0. — [GeoSphere docs](https://dataset.api.hub.geosphere.at/v1/docs/)
- DWD: CC BY 4.0. — [DWD terms PDF](https://opendata.dwd.de:443/climate_environment/CDC/Terms_of_use.pdf)
- KNMI: mostly CC BY 4.0. — [KNMI fair use](https://developer.dataplatform.knmi.nl/fair-use)
- MET Norway: CC BY 4.0. — [api.met.no ToS](https://api.met.no/doc/TermsOfService)
- MeteoAlarm: CC BY 4.0 link. — [feeds.meteoalarm.org](https://feeds.meteoalarm.org/)
- OPERA: CC BY 4.0. — [ORD docs](https://eumetnet.github.io/openradardata-documentation/1-ORD-API-overview/)
- Met Éireann: CC BY-based custom licence. — [data.gov.ie](https://data.gov.ie/dataset/met-eireann-forecast-api)
- France vigilance: Etalab 2.0. — [data.gouv.fr](https://www.data.gouv.fr/datasets/api-vigilance-meteorologique-en-temps-reel)
- IMO: commercial use allowed. — [IMO conditions](https://en.vedur.is/about-imo/the-web/conditions)
- Met Office: commercial use under its licence. — [DataHub FAQ](https://datahub.metoffice.gov.uk/support/faqs)
- Argentina: CC BY 2.5 AR. — [SMN policy](https://argentina.gob.ar/normativa/361173_disp25_pdf/archivo)
- ECMWF: CC BY 4.0 since 1 Oct 2025. — [Meteo AM news](https://www.meteoam.it/it/in-primo-piano/meteorologia---da-ottobre-entra-in-vigore-la-nuova-data-policy-dell-ecmwf-)
- IPMA: use allowed only if it does not serve "finalidades lucrativas". — [api.ipma.pt](https://api.ipma.pt/)
- Meteo AM: rights reserved. — [Meteo AM conditions](https://www.meteoam.it/page/condizioni-di-utilizzo-disclaimer)

### Inferences
- Minhad needs an attribution screen that credits each national source with the wording its licence asks for:
  - "Data Source: Environment and Climate Change Canada"
  - "Source: MeteoSwiss"
  - "Source: Deutscher Wetterdienst"
  - "Data source: GeoSphere Austria"
  - "Powered by Met Office data"
  - Met Éireann credit
  - SMHI, DMI, FMI, MET Norway, IMO and IPMA credits
  - "Data provided by EUMETNET members" for MeteoAlarm

  CC BY 4.0 sources also need a link to the licence and a note of any changes made.

### Gaps
- No licence was confirmed for INMET, SMN Mexico, IMGW, ČHMÚ, RMI radar, EMY, MGM or the Baltic services.
