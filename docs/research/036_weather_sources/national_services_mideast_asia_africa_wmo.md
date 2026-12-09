# Free official weather data from national services in the Middle East, Africa, Asia and Oceania, and global WMO channels, for a serverless phone app (Minhad)

All pages were read on 9 December 2026 unless a different date is given. "Tested" means a request I sent on 9 Dec 2026 (UTC) with User-Agent `Minhad-research/1.0`. I sent 8 test requests in total.

Labels used below:
- **Verdict** is my judgement for Minhad: free, no server, and no shared key baked into the app.
- **[3rd-party]** marks a claim that comes from a non-official source and was not confirmed on the service's own page.

---

## For the UAE and the other Gulf states, what official weather data can a free app legally show, and how?

### Takeaway
- **UAE:** NCM UAE has no public API, CAP feed or radar feed that I could find. The only official machine-readable UAE forecast a phone can call directly is the WMO World Weather Information Service (WWIS) JSON. It carries NCM's daily city forecasts for just 3 cities (Abu Dhabi, Dubai, Ras Al Khaimah), with attribution to WWIS.
- **Saudi Arabia:** this is the stand-out Gulf source. NCM Saudi publishes a keyless CAP RSS feed of official warnings, licensed CC BY 4.0.
- **Kuwait, Qatar, Bahrain and Oman:** each has a CAP RSS feed listed in the WMO Register of Alerting Authorities. Kuwait hosts its own feed; Qatar, Bahrain and Oman are hosted on the WMO/Alert-Hub S3 bucket. Bahrain's alerts were live on WMO SWIC on 9 Dec 2026. Oman's feed looked dormant: its last build was in October 2023.

### Cited Findings

**UAE (NCM, ncm.gov.ae)**
- A web search found no official live NCM UAE API. NCM datasets on the Abu Dhabi open data portal (addata.gov.ae) are historical climate statistics: temperature, rainfall, wind, solar radiation and humidity, as CSV or API. The rainfall, humidity and station sets cover 2003-2019. — [addata.gov.ae NCM group](https://addata.gov.ae/group/national-center-meteorology) (from search-result summary); [Bayanat.ae](https://bayanat.ae/)
- An open-source project, "uae-weather", says it found no documented NCM feed and links out to NCM instead. — [GitHub dubaibyte-ctrl/uae-weather](https://github.com/dubaibyte-ctrl/uae-weather) (search-result summary) [3rd-party]
- NCM gives early warnings to the public by free email subscription and on a web table. No machine-readable feed was found. The NCM "UAE Weather" Android app carries nowcasts and forecasts, and its listing gives development@ncm.gov.ae as the developer contact. — [NCM early warnings page (centric.ae host)](https://ncmpublic.centric.ae/en/early-warning/74716); [UAE Weather on Google Play](https://play.google.com/store/apps/details?id=com.uae.ncms)
- The WMO Register of Alerting Authorities lists the UAE "Meteorological Department" with **no CAP feed URL**. — [WMO Register RSS](https://alertingauthority.wmo.int/rss.xml)
- WWIS has 3 UAE cities: Abu Dhabi (id 222), Dubai (1190) and Ras Al Khaimah (1191). — [WWIS city list](https://worldweather.wmo.int/en/json/full_city_list.txt) (tested)
- Test of `https://worldweather.wmo.int/en/json/1190_en.json` (Dubai):
  - Response: HTTP 200, `application/json`, `Cache-Control: max-age=300`, no key.
  - Content: the member is "United Arab Emirates", org "The National Center of Meteorology". The forecast was issued 2026-12-08 12:00 with daily min/max temperatures, a weather text and an icon code. The 10 Dec 2026 day read "Rain", 22-28 °C. — tested
- **Dubai Pulse:** no weather dataset from Dubai Municipality or RTA was found.
  - Dubai Pulse APIs issue each end user an "API Key" and "API Secret" per dataset after permission is granted, so access is not keyless.
  - Dubai Municipality's open-data terms require the source to be credited. — [Dubai Pulse](https://www.dubaipulse.gov.ae/about); [DM open data](https://dm.gov.ae/open-data/) (search-result summaries)

**Saudi Arabia (NCM, ncm.gov.sa)**
- CAP feed `https://ncm.gov.sa/en/cap-alerts` (Arabic: `/ar/cap-alerts`) is listed in the WMO Register. — [WMO Register RSS](https://alertingauthority.wmo.int/rss.xml)
- Test of that feed: it 301-redirects to `www.ncm.gov.sa/en/cap-alerts`, then returns HTTP 200 `application/xml`.
  - The channel `<copyright>` reads: "Copyright (c) 2026, NCM. Licensed under Creative Commons BY 4.0".
  - Headers include `Cache-Control: max-age=60` and `Access-Control-Allow-*` (CORS).
  - Each item links a CAP XML file, for example `https://www.ncm.gov.sa/cap/en/alerts/{guid}.xml`. On 9 Dec 2026 it held items such as "Light fog, Jowf". — tested
- On 8-9 Dec 2026 WMO SWIC carried 23 active Saudi NCM alerts (`sa-ncm-en`). — tested (`severeweather.wmo.int/v2/json/wmo_all.json`)
- **NCM's forecast/observation API ("EWS API")** is not open. Its technical guide v1.9 describes JSON current, today and 5-day forecasts. The lookup tables "will be provided when the APIs request form submitted and approved", only "authorized IPs can access the APIs", and caching is required. — [NCM EWS API Technical Guide v1.9 (PDF)](https://www.ncm.gov.sa/Ar/EService/Documents/developers/EWS%20APIs%20Technical%20Guide%20V.1.9.pdf) (search-result summary)
  - The api-doc.ncm.gov.sa documentation site returned 404 to my fetch.
- WWIS carries 17 Saudi cities, including Makkah (700), Madinah (695), Riyadh (216) and Jeddah (699). — tested

**Kuwait, Qatar, Bahrain, Oman: CAP feeds in the WMO Register**
- Kuwait Meteorological Department: `https://www.met.gov.kw/rss_eng/kuwait_cap.xml` — [WMO Register](https://alertingauthority.wmo.int/rss.xml)
- Qatar Civil Aviation Authority: `https://cap-sources.s3.amazonaws.com/qa-caa-en/rss.xml` and `.../qa-caa-ar/rss.xml`. A second Qatar entry has no URL. — [WMO Register](https://alertingauthority.wmo.int/rss.xml)
- Bahrain Meteorological Service: `https://cap-sources.s3.amazonaws.com/bh-meteo-en/rss.xml` and `.../bh-meteo-ar/rss.xml`. 2 active Bahrain alerts were on SWIC on 9 Dec 2026. — [WMO Register](https://alertingauthority.wmo.int/rss.xml); tested
- Oman Directorate General of Meteorology: `https://cap-sources.s3.amazonaws.com/om-met-en/rss.xml` and `.../om-met-ar/rss.xml`.
  - Test: HTTP 200 `text/xml`, `<copyright>public domain</copyright>`.
  - `pubDate`/`lastBuildDate` were "Thu, 26 Oct 2023", so the feed is stale or quiet. — [WMO Register](https://alertingauthority.wmo.int/rss.xml); tested
- WWIS city counts: Oman 35, Qatar 4, Kuwait 2, Bahrain 1 (Manama). — tested

### Inferences
- **UAE:** the only legal official layer today is WWIS city forecasts (3 cities, daily) plus a deep link to NCM's site or app for warnings. CAP alerts for UAE users would have to come from a non-NCM source. Nothing official exists for UAE radar, nowcasts or dust warnings in machine-readable form.
- **Saudi Arabia:** the CC BY 4.0 licence explicitly allows commercial reuse with attribution, and the feed is keyless. This is the strongest Gulf source: show Saudi CAP warnings to users in KSA, credited "Source: National Center for Meteorology (NCM), Saudi Arabia, CC BY 4.0".
- **S3-hosted feeds (Qatar, Bahrain, Oman and others):** these are mirrors operated for WMO's alert hub (the RSS declares `alert-hub.appspot.com` as hub). Oman's declares "public domain". The licences of the underlying national alerts are not stated beyond that.
- **Kuwait's feed** is hosted by the national service itself. Its terms were not checked.

### Gaps
- I did not open ncm.gov.ae itself. Whether NCM UAE's website exposes any documented feed (rain radar, dust or "Early Warning System for All") remains unverified. NCM's terms of use were not read.
- I did not search the Bayanat catalogue directly for a live NCM API. The search found only historical datasets.
- Terms of use for Kuwait's, Qatar's and Bahrain's CAP feeds were not found.
- I could not confirm whether Saudi NCM's forecast API has a public self-service tier in 2026: api-doc.ncm.gov.sa returned 404.

---

## Which countries in these regions publish CAP warnings openly, and what are the feed URLs?

### Takeaway
- The WMO Register of Alerting Authorities RSS (`https://alertingauthority.wmo.int/rss.xml`) is the master list. It names a CAP feed URL for many Middle East, African and Asian services, and most are keyless RSS/Atom.
- Many of them are WMO/Alert-Hub mirrors on `cap-sources.s3.amazonaws.com/{source-id}/rss.xml`. Several dozen African services use the ClimWeb pattern `https://{site}/api/cap/rss.xml`.
- Registered with **no feed URL**: UAE, Iran, Pakistan, Bangladesh BMD, Afghanistan, Malaysia (MetMalaysia), Brunei, Myanmar, Japan (JMA), Lebanon, Türkiye, Morocco, Vietnam, Mongolia, Tajikistan, Fiji and Macao.
- Israel and Iran still had active alerts on WMO SWIC, so SWIC can be a route for those two.

### Cited Findings
All feed URLs below are from the [WMO Register of Alerting Authorities RSS](https://alertingauthority.wmo.int/rss.xml), read 9 Dec 2026, unless noted.

**Middle East and North Africa**
- Saudi Arabia NCM: `https://ncm.gov.sa/en/cap-alerts`, `https://ncm.gov.sa/ar/cap-alerts` (CC BY 4.0, tested)
- Kuwait: `https://www.met.gov.kw/rss_eng/kuwait_cap.xml`
- Qatar CAA: `https://cap-sources.s3.amazonaws.com/qa-caa-en/rss.xml`, `.../qa-caa-ar/rss.xml`
- Bahrain: `https://cap-sources.s3.amazonaws.com/bh-meteo-en/rss.xml`, `.../bh-meteo-ar/rss.xml`
- Oman: `https://cap-sources.s3.amazonaws.com/om-met-en/rss.xml`, `.../om-met-ar/rss.xml` (last build Oct 2023, tested)
- Jordan JMD: `https://cap-sources.s3.amazonaws.com/jo-meteo-en/rss.xml`, `.../jo-meteo-ar/rss.xml` (1 active on SWIC 9 Dec 2026)
- Iraq IMOS: `https://cap-sources.s3.amazonaws.com/iq-imos-en/rss.xml`, `.../iq-imos-ar/rss.xml`
- Yemen YMS: `https://cap-sources.s3.amazonaws.com/ye-yms-ar/rss.xml`
- Syria (Ministry of Emergency and Disaster Management): `https://climweb.med.gov.sy/api/cap/rss.xml`
- Egypt EMA: `https://cap-sources.s3.amazonaws.com/eg-ema-en/rss.xml`, `.../eg-ema-ar/rss.xml`
- Tunisia INM: `https://cap-sources.s3.amazonaws.com/tn-meteo-en/rss.xml`, `.../tn-meteo-ar/rss.xml`, `.../tn-meteo-fr/rss.xml`
- Libya LNMC: `https://cap-sources.s3.amazonaws.com/ly-nmc-en/rss.xml`, `.../ly-nmc-ar/rss.xml` (active on SWIC)
- Algeria ONM: `https://ametvigilance.meteo.dz/rss/rss_meteo_dz.xml` (active on SWIC as `dz-onm-fr`)
- Sudan SMA: `https://meteosudan.sd/api/cap/rss.xml`
- No feed URL in the Register:
  - UAE, Lebanon, Türkiye MGM, Morocco DMN and Iran IRIMO.
  - Israel IMS was also listed without a CAP feed.
  - However, on 9 Dec 2026 SWIC carried active alerts from `il-met-en` (Israel) and `ir-irimo-en` (Iran). — tested SWIC JSON

**Sub-Saharan Africa**
- Kenya KMD: `https://meteo.go.ke/api/cap/rss.xml`
- Nigeria NiMet: `https://cap-sources.s3.amazonaws.com/ng-nimet-en/rss.xml`, `.../ng-nimet-ha/rss.xml` (Hausa)
- Senegal ANACIM: `https://cap-sources.s3.amazonaws.com/sn-anacim-fr/rss.xml`
- South Africa SAWS: `http://caps.weathersa.co.za/Home/RssFeed`
- Tanzania TMA: `https://cap-sources.s3.amazonaws.com/tz-tma-en/rss.xml`
- Ethiopia: `https://www.ethiomet.gov.et/api/cap/rss.xml`
- Ghana: `https://www.meteo.gov.gh/api/cap/rss.xml`
- Uganda: `https://wids.mwe.go.ug/api/v1/cap/feed`
- Somalia: `https://meteosomalia.so/api/cap/rss.xml`
- Mali: `https://www.malimeteo.ml/api/cap/rss.xml`
- Niger: `https://www.niger-meteo.ne/api/cap/rss.xml`
- Chad: `https://www.meteotchad.org/api/cap/rss.xml`
- Mauritania: `https://meteomauritanie.mr/api/cap/rss.xml`
- Guinea: `https://anmeteo.gov.gn/api/cap/rss.xml`
- Gambia: `https://meteogambia.gm/api/cap/rss.xml`
- Djibouti: `https://meteodjibouti.dj/api/cap/rss.xml`
- Comoros: `https://meteocomores.km/api/cap/rss.xml`
- Burkina Faso: `https://www.meteoburkina.bf/api/cap/rss.xml`
- Benin: `https://www.meteobenin.bj/api/cap/rss.xml`
- Togo: `https://meteotogo.tg/api/cap/rss.xml`
- Sierra Leone: `https://slmet.gov.sl/api/cap/rss.xml`
- Liberia: `https://meteoliberia.com/api/cap/rss.xml`
- Guinea-Bissau: `https://meteoguinebissau.gw/api/cap/rss.xml`
- Cameroon: `https://cap-sources.s3.amazonaws.com/cm-meteo-fr/rss.xml` (also `-en`, `-ha`)
- Mozambique: `https://cap-sources.s3.amazonaws.com/mz-inam-pt/rss.xml`
- Malawi: `https://www.metmalawi.gov.mw/api/cap/rss.xml`
- Zambia: `https://zmd.gov.zm/api/cap/rss.xml`
- Zimbabwe: `https://www.weatherzw.org.zw/api/cap/rss.xml`
- South Sudan: `https://meteosouthsudan.com.ss/api/cap/rss.xml`
- Burundi: `https://www.igebu.bi/api/cap/rss.xml`
- DR Congo: `https://meteordcongo.cd/api/cap/rss.xml`
- Congo: `https://dirmet.cg/api/cap/rss.xml`
- Seychelles: `https://www.meteo.sc/api/cap/rss.xml`
- Botswana: `https://cap-sources.s3.amazonaws.com/bw-met-en/rss.xml`
- Mauritius: `https://cap-sources.s3.amazonaws.com/mu-mms-en/rss.xml`
- Lesotho: `https://cap-sources.s3.amazonaws.com/ls-lms-en/rss.xml`
- Eswatini: `https://cap-sources.s3.amazonaws.com/sz-met-en/rss.xml`
- Breezy Weather consumes many of these as "ClimWeb" alert sources: alerts plus normals for Benin, Chad, Ethiopia, Malawi, Niger and Seychelles, and alerts only for about 11 others. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

**South Asia**
- India: the official CAP source is NDMA SACHET, not IMD: `https://sachet.ndma.gov.in/cap_public_website/rss/rss_india.xml`
- Sri Lanka DoM: `https://was.meteo.gov.lk/cap/en/rss.xml` (also `/si/` and `/ta/`)
- Maldives MMS: `https://cap.meteorology.gov.mv/rss/alerts/`
- Registered but no feed URL: Pakistan PMD, Bangladesh BMD (and BWDB), Afghanistan.

**Southeast Asia**
- Indonesia BMKG:
  - weather nowcast CAP `https://www.bmkg.go.id/alerts/nowcast/en` (and `/id`)
  - earthquake/tsunami (InaTEWS) CAP Atom `https://bmkg-content-inatews.storage.googleapis.com/capatomlast40event.xml`
- Singapore MSS: `https://www.weather.gov.sg/files/rss/rsscapalert/rsscapalert.xml`; PUB (flood): `https://d2x63xuv21a9h4.cloudfront.net/IWMS/rsscapalert.xml`
- Thailand TMD: `https://www.tmd.go.th/en/api/xml/CAP` (Thai: `/api/xml/CAP`). It was active on SWIC as `th-tmd-th`.
- Philippines PAGASA: `https://publicalert.pagasa.dost.gov.ph/feeds/`
- Timor-Leste: `https://ms-api.dnmg.gov.tl/cap/feed/rss.xml`
- Registered but no feed URL: Malaysia MetMalaysia (and DID), Brunei, Myanmar, Vietnam.

**East Asia**
- Hong Kong HKO: `https://alerts.weather.gov.hk/V1/cap_atom.xml`
- Korea KMA: `https://www.weather.go.kr/w/rss/cap/warning.do`; earthquakes: `https://www.weather.go.kr/w/rss/cap/eqk.do`
- China CMA: `http://www.12379.cn/rss/china_rss.xml`
- Registered but no feed URL: Japan JMA, Macao SMG. Macao alerts did appear on SWIC as `mo-smg-xx`.

**Central Asia** (feeds hosted on Roshydromet's meteoinfo.ru)
- Kazakhstan Kazhydromet: `https://meteoalert.meteoinfo.ru/kazakhstan/cap-feed/en/atom.xml` (and `/ru/`). 219 alerts were active on SWIC.
- Uzbekistan Uzhydromet: `https://meteoalert.meteoinfo.ru/uzbekistan/cap-feed/en/atom.xml` (and `/ru/`)
- Kyrgyzstan: `https://meteoalert.meteoinfo.ru/kyrgyzstan/cap-feed/en/atom.xml`
- Tajikistan: no feed URL.

**Oceania**
- Australia BoM: `https://severeweather.wmo.int/v2/cap-alerts/au-bom-en/rss.xml` (a WMO-hosted mirror)
- New Zealand:
  - MetService `https://alerts.metservice.com/cap/rss`
  - NEMA `https://alerthub.civildefence.govt.nz/rss/pwp`
  - GeoNet quakes `http://api.geonet.org.nz/cap/1.2/GPA1.0/feed/atom1.0/quake`
- Pacific mirrors: Vanuatu, Tuvalu, Niue and FSM on `cap-sources.s3.amazonaws.com`. Fiji, Samoa, Tonga and PNG have no feed URL.

**Snapshot of live alerting authorities**
- Test of `https://severeweather.wmo.int/v2/json/wmo_all.json`: HTTP 200 JSON, `itemCount` 2279, lastUpdated "2026-12-08 23:33:03".
- In-scope source ids with active alerts: `sa-ncm-en` 23, `bh-meteo-en` 2, `jo-meteo-en`, `il-met-en`, `ir-irimo-en`, `ly-nmc-en`, `dz-onm-fr`, `kz-kazhydromet-ru` 219, `th-tmd-th`, `hk-hko-xx`, `mo-smg-xx`, `id-inatews-id`, `au-bom-en` 24, `nz-nms-en` 13, `sc-meteo-en`, `bi-meteo-fr`. — tested

### Inferences
- **Coverage for Minhad's Muslim-majority markets:** CAP warnings can legally be shown keyless for KSA, Kuwait, Qatar, Bahrain, Oman (likely dormant), Jordan, Iraq, Yemen, Egypt, Libya, Tunisia, Algeria, Sudan, Indonesia, Malaysia (via data.gov.my, not CAP; see the catalogue), Senegal, Nigeria, Mali, Niger, Mauritania, Somalia, Kazakhstan, Uzbekistan, the Maldives and Djibouti. Iran and Israel are possible via SWIC.
- **No CAP route found:** UAE, Pakistan, Bangladesh, Morocco, Türkiye (outside Breezy's MGM source), Lebanon, Palestine, Afghanistan and Brunei.
- **Feed health:** the S3-mirrored feeds vary in liveness (Oman's last build was in 2023). Minhad should treat an empty feed as "no data", not "no warnings", in line with SWIC's own note 4 on missing CAP.

### Gaps
- Only the Oman, Saudi, SWIC, BMKG, HKO and WWIS endpoints were tested. Liveness and licence statements of the other feeds were not checked, to stay within the test budget.
- The Palestinian Meteorological Department did not appear in the parts of the Register I read, and I found no PMD Palestine feed.
- Per-feed reuse terms are mostly unstated in the Register. Only Saudi Arabia (CC BY 4.0) and the Oman S3 mirror ("public domain") state a licence inside the feed.

---

## Is the WMO WWIS JSON usable by an app, and how many cities and countries does it cover?

### Takeaway
- **Access:** WWIS gives keyless per-city JSON at `https://worldweather.wmo.int/en/json/{CityId}_en.json`.
- **Content:** each file holds the official national service's daily forecast plus climate normals.
- **Coverage:** 3,598 cities in 175 countries/territories, including 521 Indonesian cities.
- **Terms:** a WMO data-guide page asks users to credit WWIS and reproduce forecasts accurately. Commercial use is not addressed.
- **Verdict for Minhad:** usable, with attribution, as an "official national forecast" card for cities in the list. It is coarse: daily only, and only one or a few cities in many Gulf countries.

### Cited Findings
- The data guide says: "The forecast and climatological information of each city are available for downloading at" `/en/json/[City ID]_en.json`, and "The data file is coded in JSON format", with a schema at `/en/json/WWIS_json_schema_v2.json` and a city list at `/en/json/full_city_list.txt`. — [WWIS Data Guide](https://worldweather.wmo.int/en/dataguide.html)
- Notes to users on the data guide:
  - "Acknowledgement must be given to the WMO World Weather Information Service"
  - "The forecast and climatological information of the WWIS website must be reproduced accurately."
  - Commercial use is not addressed. — [WWIS Data Guide](https://worldweather.wmo.int/en/dataguide.html)
- The WWIS disclaimer says WMO and contributing NMHSs "make no warranty". It also says the site "is operated on behalf of WMO by Hong Kong Observatory of Hong Kong, China". It has no reuse clause. — [WWIS Disclaimer](https://worldweather.wmo.int/en/disclaimer.html)
- `full_city_list.txt` has 3,598 city rows (format "Country";"City";"CityId") and 175 distinct country names. — tested
- Selected counts:
  - Indonesia 521, Oman 35, Iran 30, Saudi Arabia 17, Malaysia 17, Pakistan 12, Morocco 9, Egypt 6, Iraq 6
  - Qatar 4, UAE 3, Jordan 3, Kuwait 2, Bahrain 1 — tested
- Dubai JSON test: the forecast block has `issueDate`, then a daily `forecastDay[]` with `minTemp`, `maxTemp`, `weather` and `weatherIcon`. It names the issuing member org "The National Center of Meteorology". Response header `Cache-Control: max-age=300`. — tested

### Inferences
- The JSON is a static per-city file, keyless and cache-friendly, so per-device direct calls are technically fine. No rate limit is published.
- **Licence risk:** the data guide's attribution-and-accuracy conditions are the only stated terms. A free app that credits "WMO World Weather Information Service / [national service]" and does not alter values appears to comply. Commercial use is silent, which matters only if the voluntary tip is seen as commercial.
- **Best use:** as the "official forecast from NCM / Saudi NCM / PME etc." layer beside a model-based hourly forecast from another source.

### Gaps
- No formal licence (CC or similar) or rate-limit statement was found for the WWIS JSON.
- The "Participating Members" count was not retrieved. The 175 figure is distinct country names in the city list.

---

## What can WIS 2.0 give a client app?

### Takeaway
- **What it is:** WIS 2.0 Global Brokers are MQTT 5 pub/sub servers. The Météo-France broker `globalbroker.meteo.fr` accepts the public credentials `everyone/everyone` over MQTTS 8883 or WebSockets 443.
- **What it carries:** notifications that point to data files (BUFR observations such as SYNOP, model products, metadata), on topics like `cache/a/wis2/{centre}/data/core/weather/...`.
- **Licence:** core data is "free and unrestricted".
- **Verdict:** technically subscribable from a phone, but it is a firehose of decode-heavy, operational data. I found no documented warnings or CAP topic. It is not a practical or intended per-phone feed for Minhad.

### Cited Findings
- "MQTT v5.0 is preferred for connecting to Global Brokers"; standard ports "8883 for Secure MQTT (MQTTS) and 443 for Secure Web Socket (WSS)". "Global Brokers shall use a user and password based mechanism." — [WIS2 Guide](https://wmo-im.github.io/wis2-guide/guide/wis2-guide-APPROVED.html)
- Core-data consumers "must subscribe to the `cache` topic hierarchy". An example topic is `origin/a/wis2/ca-eccc-msc/data/core/weather/surface-based-observations/synop`, and there is an experimental level. — [WIS2 Guide](https://wmo-im.github.io/wis2-guide/guide/wis2-guide-APPROVED.html)
- Under the WMO Unified Data Policy:
  - Core data are "provided on a free and unrestricted basis, without charge and with no conditions on use".
  - Recommended data "may be provided with conditions on use and/or subject to a license".
  - Consumers "should attribute the source of the data". — [WIS2 Guide](https://wmo-im.github.io/wis2-guide/guide/wis2-guide-APPROVED.html)
- WMO/wis2box training material gives the Météo-France Global Broker as host `globalbroker.meteo.fr`, port 8883 (or 443 WSS), MQTT 5, TLS, username/password "everyone", subscribing with `cache/a/wis2/#`. — [WMO community, WIS 2.0 Global Services](https://community.wmo.int/node/37801); [wis2box training: connecting to WIS2 over MQTT](https://training.wis2box.wis.wmo.int/practical-sessions/connecting-to-wis2-over-mqtt) (search-result summaries)
- In the WIS2 Guide text I read, no "warnings" or "advisories" topic appeared. — [WIS2 Guide](https://wmo-im.github.io/wis2-guide/guide/wis2-guide-APPROVED.html)

### Inferences
- A phone could connect over WSS:443 and subscribe to a narrow topic, for example one centre's synop observations. However:
  - messages are notifications that link to BUFR/GRIB files needing a decoder;
  - the brokers serve the WMO data-exchange community, not consumer apps;
  - broker credentials and hosts may change.
- For Minhad, WIS2 is at most a research curiosity, not a production feed.

### Gaps
- I did not test an MQTT connection; that is outside the allowed request types.
- Whether any NMHS publishes CAP warnings into WIS2 (for example under a `data/core/weather/advisories-warnings` topic) is unverified.

---

## Country-by-country catalogue (forecasts, observations, warnings, radar, dust, air quality) with verdicts for Minhad

### Takeaway
- **Best fully keyless, licence-clear official sources:**
  - Saudi NCM CAP (CC BY 4.0)
  - Malaysia data.gov.my weather API (CC BY 4.0, keyless)
  - Indonesia BMKG forecast JSON (keyless, 60 req/min/IP, must credit BMKG)
  - Hong Kong HKO API (DATA.GOV.HK terms: free, commercial allowed, attribution)
  - Japan JMA bosai JSON (Public Data License v1.0, attribution; undocumented endpoints)
  - WWIS JSON (attribution)
  - the many CAP RSS feeds in the WMO Register
- **Need a personal key, so a shared baked-in key is a problem:** Korea KMA (data.go.kr ServiceKey), Taiwan CWA, data.gov.sg (keyless allowed but rate-limited; keys give higher limits), MetService NZ data platform.
- **Not usable:** India IMD (registration plus IP whitelisting), Pakistan PMD (paid data), BoM feeds ("not for commercial use", redistribution restricted), SDS-WAS dust numerical data (registration; research/education wording), UAE NCM (no API).

### Cited Findings

#### Gulf and Middle East
- **UAE NCM:** see the Gulf section above.
  - **Offers:** WWIS daily city forecasts (3 cities).
  - **Missing:** no API, CAP feed, radar feed, or dust/air-quality feed was found.
  - **Verdict:** WWIS only, plus a deep link to NCM.
- **Saudi NCM:** CAP RSS (CC BY 4.0, keyless, CORS, tested). The forecast API is by application with IP whitelisting.
  - **Verdict:** use the CAP feed for KSA users; WWIS for forecasts (17 cities).
- **Kuwait, Qatar, Bahrain, Oman:** CAP RSS feeds (URLs above). WWIS cities: Oman 35, Qatar 4, Kuwait 2, Bahrain 1.
  - **Verdict:** use the CAP feeds with attribution to each service. Terms are not stated, except the Oman mirror's "public domain".
- **Jordan, Iraq, Yemen, Egypt, Tunisia, Libya, Algeria, Syria, Sudan:** CAP RSS (URLs above).
  - **Verdict:** usable warnings for local users. Forecast APIs were not found.
- **Israel (IMS):** Breezy Weather has an IMS source giving forecast, current and alerts for Israel, the West Bank and the Gaza Strip. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - The Register lists no CAP URL, but `il-met-en` alerts appear on SWIC. — tested
  - IMS reuse terms were not checked.
- **Palestine (Palestinian Meteorological Department):** no open API or CAP feed found.
- **Lebanon, Morocco, Türkiye:** registered with no CAP URL.
  - Türkiye MGM: Breezy lists "Türkiye, MGM" as a source with forecast, current, alerts and normals. MGM's terms for its `servis.mgm.gov.tr` JSON were not found. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- **Iran IRIMO:** registered with no feed URL. An active alert appears on SWIC. — [WMO Register](https://alertingauthority.wmo.int/rss.xml); tested

#### South Asia
- **India IMD:**
  - IMD's API portal (api.imd.gov.in) requires "Create Account"/"Register" and lists endpoints such as `/api/v1/cityforecast` and `/api/v1/current_wx`. — [IMD Official Data Access Portal](https://api.imd.gov.in/); [IMD API reference](https://api.imd.gov.in/public/api_reference.html) (search summary)
  - IMD's whitelisting form takes one public IP at a time and needs email approval. — [IMD API whitelisting request](https://city.imd.gov.in/citywx/api_request.php)
  - An IMD RTI reply says IMD does not permit AWS data for commercial purposes. — [IMD RTI 20260112_rti_211](https://internal.imd.gov.in/section/rti/rticases/20260112_rti_211.pdf) (search summary)
  - **Verdict:** not usable from phones (IP whitelisting). Use NDMA SACHET CAP RSS for Indian warnings instead.
- **Pakistan PMD:**
  - No open API was found. PMD publishes data charges, for example hourly surface data at PKR 18,000 per station per year per parameter. — [PMD data charges (PDF)](https://www.pmd.gov.pk/rmc/RMCK/images/dataCharges.pdf)
  - A planned PMD web API by LMKT was described as letting customers "purchase and download weather related data". — [LMKT](https://lmkt.com/lmkt-develop-weather-api-mobile-application-pakistan-meteorological-department/)
  - **Verdict:** no open API. Pakistan has 12 WWIS cities.
- **Bangladesh BMD:** Breezy lists BMD (forecast). — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - Registered with no CAP URL. Terms were not checked.

#### Southeast Asia
- **Indonesia BMKG:**
  - **Endpoint:** `https://api.bmkg.go.id/publik/prakiraan-cuaca?adm4={kode}`. JSON, 3 days at 3-hour steps, updated twice daily.
  - **Rate limit:** "60 requests per minute per IP".
  - **Attribution:** "Wajib untuk mencantumkan BMKG" ("BMKG must be credited").
  - **Other datasets:** earthquake data and "Peringatan Dini Cuaca" nowcast warnings. — [BMKG data portal, prakiraan cuaca](https://data.bmkg.go.id/prakiraan-cuaca/)
  - **Test:** HTTP 200 JSON for Kemayoran, Jakarta, keyless. It has `t`, `tcc`, `tp`, `weather_desc` and `weather_desc_en`, and wind fields. — tested
  - **CAP:** nowcast `https://www.bmkg.go.id/alerts/nowcast/en`; InaTEWS earthquake CAP Atom (Register).
  - Breezy uses BMKG for forecast, current, air quality and alerts. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - **Verdict:** strong, keyless, per-IP limit suits per-device calls; credit BMKG. Commercial-use terms are not stated.
- **Malaysia (MET Malaysia via data.gov.my):**
  - Endpoints: `GET https://api.data.gov.my/weather/forecast` (7-day, updated daily, Malay text), `/weather/warning` (English and Malay), `/weather/warning/earthquake`.
  - "All weather feeds are licensed under CC BY 4.0". No auth shown. — [data.gov.my Weather API](https://developer.data.gov.my/realtime-api/weather)
  - My test returned HTTP 301 (probably a URL canonicalisation redirect; not followed).
  - A legacy api.met.gov.my (2022 mirror) listed 10 req/min burst and 2,000/day. — [gist mirror](https://gist.github.com/tnwei/96c657a35ad2c8af72aea8773b500106) [3rd-party]
  - **Verdict:** excellent for Malaysian users (keyless, CC BY 4.0). Check the portal's rate-limit page.
- **Singapore (data.gov.sg / NEA, MSS):**
  - Real-time weather API at `api-open.data.gov.sg/v2/real-time/api/weather` [3rd-party client].
  - data.gov.sg introduced rate limits; enforcement was postponed to 31 Dec 2025. Free keys from data.gov.sg (`x-api-key`) give "higher API rate limits". — [data.gov.sg](https://data.gov.sg/collections/849/view); [guide.data.gov.sg](https://guide.data.gov.sg/llms-full.txt) (search summaries)
  - MSS CAP RSS (Register).
  - **Verdict:** keyless calls at the default rate are probably adequate per device. Do not bake in a key. The exact keyless limit was not confirmed.
- **Philippines PAGASA:** CAP feeds `https://publicalert.pagasa.dost.gov.ph/feeds/` (Register). Breezy lists PAGASA forecast and current. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - Terms were not checked.
- **Thailand TMD:** CAP `https://www.tmd.go.th/en/api/xml/CAP` (Register). Forecast API terms were not checked.
- **Brunei, Vietnam:** registered with no CAP URL. No open API found.

#### East Asia
- **Hong Kong HKO:**
  - Open Data API docs: `https://data.weather.gov.hk/weatherAPI/doc/HKO_Open_Data_API_Documentation.pdf`. — [HKO open data intro](https://www.hko.gov.hk/en/abouthko/opendata_intro.htm)
  - Test of `weather.php?dataType=warnsum&lang=en`: HTTP 200 JSON, keyless. It returned an active Thunderstorm Warning. — tested
  - DATA.GOV.HK terms (v1.2, last updated 26 May 2025): data are provided "on a free-of-charge basis" for "both commercial and non-commercial purposes". Users must "give proper attribution to the Government, the Relevant Organisations and DATA.GOV.HK". — [DATA.GOV.HK Terms](https://data.gov.hk/en/terms-and-conditions)
  - CAP Atom feed (Register).
  - **Verdict:** excellent.
  - HKO's own readme page failed to load (ECONNRESET), so HKO-specific terms are unverified.
- **Japan JMA:**
  - JMA site content may be used under 「公共データ利用規約（第1.0版）」 (Public Data License v1.0) unless otherwise marked. Required credit: 「出典：気象庁ホームページ（URL）」. If content is edited, state so. Edited information must not be presented as government-made. — [JMA ホームページについて](https://www.jma.go.jp/jma/kishou/info/coment.html)
  - The bosai JSON (`forecast/data/forecast/{office}.json`, `common/const/area.json`) is keyless but not a documented API. [3rd-party, codeagent.jp] reports a warnings path change to `warning/data/r8/{office}.json` from 2026-05-28. — [codeagent.jp](https://codeagent.jp/posts/jma-weather-json-ai-agent/); [issoh.co.jp](https://www.issoh.co.jp/tech/details/20071/)
  - **Verdict:** usable with attribution. Endpoints may change without notice.
- **South Korea KMA:**
  - The data.go.kr "기상청_단기예보 조회서비스" (short-term forecast) needs a personal ServiceKey. Development account: 10,000 calls (daily); production increase after registering a use case. Free; approval is automatic. — [data.go.kr 15084084](https://www.data.go.kr/data/15084084/openapi.do) (search summary)
  - KMA CAP RSS (Register).
  - **Verdict:** forecast API needs a shared key, so it is a problem. CAP RSS is usable.
- **Taiwan CWA:** Breezy marks CWA as requiring a key (forecast, current, AQ, partial alerts; NCDR for full alerts). — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - The CWA terms page did not render.
  - **Verdict:** key needed, so it is a problem.
- **China CMA:** CAP `http://www.12379.cn/rss/china_rss.xml` (Register). Breezy's China source aggregates the Beijing Meteorological Service, ColorfulClouds and CNEMC. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - Terms were not checked.

#### Oceania
- **Australia BoM:**
  - Data-feeds page (last updated 23 Feb 2026): "These products are free to access and are not for commercial use." They are subject to the Bureau's default copyright terms; the Bureau "does not guarantee the availability". There is no API; it offers anonymous FTP, 72-hour observations (XML/JSON) and warning RSS. — [BoM data feeds](https://reg.bom.gov.au/catalogue/data-feeds.shtml)
  - BoM's FTP guide: "Users intending to publish Bureau data should do so as Registered Users." — [BoM Anonymous FTP user guide](https://www.bom.gov.au/catalogue/Bureau_of_Meteorology_Anonymous_FTP_Service_user_guide.pdf) (search summary)
  - **Verdict:** do not call BoM directly. BoM CAP warnings are reachable via the WMO mirror `severeweather.wmo.int/v2/cap-alerts/au-bom-en/rss.xml`, under SWIC's media/website reuse note.
- **New Zealand MetService:**
  - CAP RSS `https://alerts.metservice.com/cap/rss` (Register).
  - The data platform needs an API key ("make your first call for free"); plans are not public. — [data.metservice.com](https://data.metservice.com/)
  - The API terms (version dated 3 Dec 2026) require registering and selecting a plan, and attribution. — [MetService terms](https://data.metservice.com/terms-service) (search summary)
  - **Verdict:** CAP alerts yes; forecasts no.
  - NIWA was not researched.

#### Africa
- **Kenya, Nigeria, Senegal, South Africa and ~35 others:** CAP RSS (see the CAP section). Forecast APIs were not found.
  - **Verdict:** alerts only.

#### Central Asia
- **Kazakhstan, Uzbekistan, Kyrgyzstan:** CAP Atom feeds via meteoinfo.ru (see the CAP section). Kazakhstan's feed is very active (219 alerts on SWIC).

#### Global channels
- **WMO SWIC:**
  - Notes to users: "The information is free for re-use by media or other websites", and "it should be indicated that they are issued by the respective Tropical Cyclone RSMCs, TCWCs or NMHSs". — [SWIC Notes](https://severeweather.wmo.int/note.html)
  - The site is operated for WMO by HKO. — [SWIC](https://severeweather.wmo.int/)
  - The aggregated JSON `https://severeweather.wmo.int/v2/json/wmo_all.json` works keyless (2,279 items, tested) but is undocumented. Breezy uses "WMO Severe Weather" for alerts. — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
  - **Verdict:** the best single global CAP aggregator for a phone. It is about 1 MB for the whole world, so cache or filter by country prefix.
- **IFRC/WMO Alert Hub:**
  - A free aggregator of official CAP alerts; "199 CAP feeds from 131 countries" (2023). — [ITU WSIS 2023 session](https://www.itu.int/net4/wsis/forum/2023/Agenda/Session/286); [IFRC Alert Hub FAQ](https://preparecenter.org/?p=26279)
  - No documented public developer API was found. The S3 feeds declare `alert-hub.appspot.com` as WebSub hub. — tested Oman feed
- **Google Public Alerts:**
  - The consumer site closed 31 March 2021. — [Wikipedia](https://en.wikipedia.org/wiki/Google_Public_Alerts)
  - The developer documentation describes how alerting authorities submit CAP feeds to Google. — [Google Public Alerts developer overview](https://developers.google.com/public-alerts/guides/overview); [Google CAP requirements](https://developers.google.com/public-alerts/guides/cap-requirements/overview)
  - No outbound API for app developers was found.
  - **Verdict:** not available to developers.
- **WMO Barcelona Dust Regional Center (SDS-WAS):**
  - Numerical forecast download needs registration. THREDDS access is "normally limited" to NMHSs and contributors.
  - One version of the policy limits use to "research and education purposes" and "not for commercial purposes"; another mirror says "any purpose".
  - Acknowledgement is required. — [BDRC data policy](https://dust.aemet.es/products/products/daily-dust-products/@@documentation); [BDRC FAQ on downloading](https://dust.aemet.es/faq/how-can-i-access-and-download-numerical-data-of-the-dust-forecasts) (search summaries)
  - **Verdict:** not callable from phones (registration, and the policy is ambiguous). Official dust warnings are best taken from national CAP feeds; for example, Saudi NCM issues dust/visibility alerts.

### Inferences
- **For Muslim-majority markets, a workable "official" layer is:**
  1. National CAP feeds (Register URLs), with WMO SWIC JSON as fallback and aggregator.
  2. WWIS daily city forecasts.
  3. Rich country APIs where keyless and licensed: BMKG (Indonesia), data.gov.my (Malaysia), HKO, JMA.
- **Radar and nowcast tiles:** I found none from Gulf or Middle East services that are open. JMA nowcast tiles exist in the bosai system but were not verified.
- **Air quality from national services:** only via Breezy-listed sources (BMKG, HK EPD, CWA). None were found for the Gulf.

### Gaps
- Not researched due to tool budget: China CMA forecast APIs and terms; Vietnam; Brunei; Thailand's TMD forecast API and registration terms; PAGASA's API terms; Taiwan CWA's terms text; NIWA; SAWS, Kenya and Nigeria forecast APIs; Kazakhstan and Uzbekistan forecast APIs; Egypt, Morocco, Algeria and Tunisia forecast APIs; Israel IMS and Türkiye MGM reuse terms; JMA nowcast tile terms.
- The exact keyless rate limits for data.gov.sg and api.data.gov.my were not confirmed.
- I could not find whether a voluntary Google Play tip makes Minhad "commercial" under BoM's or BDRC's wording. That is a legal-interpretation gap.
