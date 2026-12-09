# Accuracy of weather models and free sources, worldwide and for the Arabian Gulf (UAE), for the Minhad weather app

Research date: 9 December 2026. Notes on the evidence:
- "Measured" means verification statistics published by a forecast centre or in a peer-reviewed paper.
- "Claim" means marketing, a vendor's own report, or a statement with no numbers.
- Items marked "(prior knowledge, not re-fetched this session)" are well-established publications I did not re-open during this session. The report writer should treat them as lower-confidence than items I fetched.

Keyless test requests made: one, to DWD MOSMIX for Dubai station 41194, with User-Agent "Minhad-research/1.0". The results are in section 6.

---

## 1. Global verification: which models are most accurate in 2025-2026, by variable, and which are free or on Open-Meteo?

### Takeaway
ECMWF is the reference global centre. Its own 2025 evaluation (published May 2026) shows two things:
- The AI model AIFS now beats its physics model IFS for most surface and upper-air variables, by 5-15% in the medium range.
- The IFS had its biggest skill jump in over a decade in 2025.

ECMWF itself says it "generally does not lead other centres on surface parameters, especially at shorter ranges". For the 0-48 h point weather a phone app shows, no single global model clearly dominates. Precipitation and cloud remain the weak spots, especially for AI models.

### Cited Findings
**ECMWF 2025 evaluation (news item dated 8 May 2026)**
- AIFS outperforms IFS "for most surface and upper-air variables, with errors 5 to 15% lower in the medium range (out to 15 days)". — [ECMWF news, 2025 forecast evaluation](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- AIFS Single and AIFS ENS run at 31 km, against 9 km for the physics IFS. The IFS "remains necessary for high-resolution fields". — [same](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- Results by surface variable (measured):
  - In the ensemble, 2 m temperature and 10 m wind errors fell by 10%.
  - Precipitation skill improved slightly, by 0.5-1%.
  - Scores for 2 m dewpoint and total cloud cover were "largely neutral".
  - For precipitation, AIFS gives a lead-time gain of "up to 1 day".
  - — [same](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- ECMWF "generally does not lead other centres on surface parameters, especially at shorter ranges". Its lead in medium-range upper-air skill grew. The article names no other centre and gives no numbers. — [same](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- Tropical cyclones: AIFS is "substantially better" than IFS on track, but under-predicts intensity. — [same](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- IFS Cycle 50r1 was scheduled for May 2026 and was "expected to bring substantial improvements in some surface variables". Google's WeatherNext deprecation page refers to "IFS Cycle 50r1 update on May 12". — [ECMWF](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation); [Google WeatherNext deprecation](https://developers.google.com/weathernext/guides/deprecation)

**AIFS papers and blogs**
- The 2025 AIFS update (arXiv 2509.18994) reports:
  - 4-6% gains over the previous AIFS version;
  - about a one-day gain in skill relative to IFS;
  - precipitation and cloud cover remain weak spots for models trained on MSE. — [arXiv 2509.18994](https://arxiv.org/html/2509.18994v1)
- An ECMWF blog on winter 2024/25 found AIFS Single had lower 2 m temperature RMSE than the IFS Control over Europe, with "over 15% lower RMSE at just 1.5-day lead time" over flat regions at midday. — [ECMWF AIFS blog](https://www.ecmwf.int/en/about/media-centre/aifs-blog/2025/verifying-2-m-temperature-forecasts-wintertime-anticyclonic)
- The original AIFS paper (2024) found better tropospheric scores but weaker scores near 50-100 hPa. Its day-1 scores looked worse against analyses, but not against radiosondes. — [arXiv 2406.01465](https://arxiv.org/pdf/2406.01465)
- AIFS-CRPS, the ensemble version, is described in [arXiv 2412.15832](https://arxiv.org/pdf/2412.15832).

**Other AI models (peer-reviewed; prior knowledge, not re-fetched this session)**
- GraphCast (Lam et al., *Science*, 2023): beat ECMWF HRES on about 90% of 1,380 verification targets at 0.25°. — [Science doi:10.1126/science.adi2336](https://www.science.org/doi/10.1126/science.adi2336)
- GenCast (Price et al., *Nature*, December 2024): beat ECMWF ENS on 97.2% of 1,320 targets. — [Nature s41586-024-08252-9](https://www.nature.com/articles/s41586-024-08252-9)
- Pangu-Weather (Bi et al., *Nature*, 2023): beat the IFS deterministic forecast on upper-air variables. — [Nature s41586-023-06185-3](https://www.nature.com/articles/s41586-023-06185-3)
- FourCastNet (NVIDIA, 2022). — [arXiv 2202.11214](https://arxiv.org/abs/2202.11214)

**Google WeatherNext**
- Google says WeatherNext 2 (November 2025) beat its predecessor on 99.9% of variables and lead times from 0 to 15 days. This is a claim from Google's own blog, with no independent evaluation found. — [Google blog](https://blog.google/technology/google-deepmind/weathernext-2/?linkId=27987866)
- WeatherNext data is on BigQuery, Earth Engine and GCS, and access needs a request form. It is labelled "experimental". Google says the operational model's accuracy may not match the research model. — [Google WeatherNext 2 guide](https://developers.google.com/weathernext/guides/models-wn2); [Earth Engine catalog](https://developers.google.com/earth-engine/datasets/catalog/projects_gcp-public-data-weathernext_assets_weathernext_2_0_0)
- WeatherNext Gen (GenCast) datasets were deprecated on 29 July 2026, and Google recommends WeatherNext 3. — [Google deprecation page](https://developers.google.com/weathernext/guides/deprecation)

**Availability on Open-Meteo**
- Open-Meteo lists ECMWF IFS 0.25°, ECMWF AIFS 0.25° Single and IFS HRES 9 km. The API model ID is `ecmwf_aifs025_single`. — [Open-Meteo ECMWF open-data post, 1 October 2025](https://openmeteo.substack.com/p/ecmwf-transitions-to-open-data); [Open-Meteo blog search results](https://openmeteo.substack.com/p/best-weather-models-in-one-open-source)
- Open-Meteo's AIFS post says AI models "excel in longer-range forecasts, exceeding 5 days". For short ranges it says high-resolution local models such as ICON-D2 or HRRR remain more suitable. — [Open-Meteo AIFS post](https://openmeteo.substack.com/p/artificial-intelligence-weather-model)

### Inferences
- The best global choices are:
  - **ECMWF IFS 9 km** for days 0-3 and wherever resolution matters (coasts, mountains, sea breeze);
  - **AIFS** for medium range (days 3-10) on temperature and wind.
- Neither model clearly leads on cloud or dewpoint, the variables that drive humidity and "feels like".
- GraphCast, GenCast, WeatherNext, Pangu and FourCastNet are not practical free real-time feeds for a phone app with no server. WeatherNext is gated and experimental; the others are research codes that would need someone to run them. AIFS is the only operational, free, open AI forecast, and Open-Meteo serves it.
- AIFS at 31 km is too coarse to resolve the UAE coastline, the Hajar mountains and urban Dubai. For coastal Gulf cities, IFS 9 km should be preferred for the short range.

### Gaps
- I did not retrieve the WMO Lead Centre for Deterministic NWP Verification scores (hosted by ECMWF), so I have no numbers comparing ECMWF, UKMO, NCEP, DWD, JMA and others for 2025-2026. ECMWF's statement that it "does not lead on surface parameters" suggests other centres (likely UKMO) do better on some surface scores, but I found no numbers.
- I found no NOAA verification numbers for GFS in 2025-2026.
- I found no verification of any model specific to the tropics or the Middle East for 2025-2026.

---

## 2. Is the free ECMWF open data as accurate as HRES? Resolution and latency

### Takeaway
Since 1 October 2025 the full ECMWF catalogue has been open, but the guaranteed free real-time stream was 0.25° (about 25 km). ECMWF made a 9 km subset free with a 2-hour delay; its announcement is dated 20 October 2026, and from that date data on a 0.1° grid is also published.

Open-Meteo says it has redistributed full 9 km HRES since 1 October 2025 "without any additional delay". The 0.25° product is the same HRES forecast on a coarser grid. It is the same model, but it loses detail near coasts and terrain.

### Cited Findings
- **October 2025:** ECMWF made its entire Real-time Catalogue open to all. The free open subset was at 25 km. It was "to be extended to include 9 km resolution forecasts with a 2-hour latency due to the size of the data". — [Science|Business / ECMWF release](https://sciencebusiness.net/network-updates/ecmwf-makes-its-entire-real-time-catalogue-open-all); [ECMWF open data roadmap](https://www.ecmwf.int/node/29013)
- **20 October 2026:** ECMWF "has just made" a subset of its 9 km data free and open, "released with a short delay of two hours rather than in real time". Real-time 9 km data needs a service agreement. "The 25 km data remains freely available in real time for all." Attribution to ECMWF is required. The article gives only qualitative accuracy claims (for example, at 25 km "the flood peak remains diluted and its location smeared"). — [ECMWF news, 9 km free and open data](https://www.ecmwf.int/en/about/media-centre/news/2026/9-km-free-and-open-data-offers-step-change-localised-forecasts)
- Open IFS data is also published at 0.1° alongside 0.25°, produced from the same ~9 km forecast. — [ECMWF Confluence, open data at 0.1°](https://confluence.ecmwf.int/spaces/DAC/pages/738041087/ECMWF+open+data+what+s+new+at+0.1%C2%B0)
- **Open-Meteo (1 October 2025):** it redistributes HRES at "native 9 km resolution", "without any additional delay", updated every six hours, at 1-hour steps. Before this, the open stream was 0.25°, with fewer variables, coarser time steps and a roughly 2-hour delay. — [Open-Meteo blog](https://openmeteo.substack.com/p/ecmwf-transitions-to-open-data)
- **Conflict:** a UCAR forum user said the 9 km dataset "was not yet released" and suggested Open-Meteo may have had privileged access. Meteoblue says it enabled IFS-HRES on 1 October 2025. — [UCAR forum](https://forum.mmm.ucar.edu/threads/ecmwf-9km.24013/); [meteoblue changelog](https://business.meteoblue.com/changelog/ifs-hres-forecast-dataset-api)
- **MET Norway:** Locationforecast's global source is ECMWF HRES at about 9 km, out to 10 days, updated 4 times a day. — [api.met.no datamodel](https://api.met.no/doc/locationforecast/datamodel); [developer.yr.no](https://developer.yr.no/doc/locationforecast/datamodel)

### Inferences
- The 0.25° and 9 km products come from the same model run. Their difference is representativeness, not skill: the 9 km product better separates land and sea points, and mountain and valley.
- For Dubai, Abu Dhabi, Fujairah and Ras Al Khaimah, which are coastal or mountain-adjacent, 9 km should be noticeably better for temperature, humidity and wind. I found no quantified evidence for this.
- Both MET Norway and Open-Meteo give Minhad HRES-9km-grade data for free. MET Norway does so officially as the ECMWF member-state service.

### Gaps
- I found no published head-to-head verification of 0.25° against 9 km point forecasts.
- Open-Meteo's exact licence basis for real-time 9 km data, given ECMWF's 2-hour delay rule, is unclear. A commenter asked about it in May 2026 and got no answer on the page.

---

## 3. Independent comparisons of weather apps and APIs

### Takeaway
No independent, peer-reviewed comparison of free APIs (Open-Meteo, MET Norway) against consumer apps exists that I could find.
- ForecastAdvisor / ForecastWatch is the main third-party verifier. It covers about 2,200 locations worldwide on temperature, precipitation and wind, but its headline "most accurate" results are commercial and are quoted mostly by the vendors themselves (The Weather Company, AccuWeather).
- Evidence for multi-model blending comes from academic and centre studies, and from vendors (meteoblue).

### Cited Findings
- **ForecastAdvisor method:** temperature, precipitation and wind at over 2,200 locations worldwide, on a rolling 12 months updated monthly. Its about page does not name the providers compared. Open-Meteo supplies the 5-day forecast shown on city pages, but is not said to be ranked. MET Norway is not mentioned. — [ForecastAdvisor, How It Works](https://forecastadvisor.com/docs/about)
- I could not get ForecastAdvisor results for Dubai: the city URL returned 404. — [attempted](https://forecastadvisor.com/United-Arab-Emirates/Dubai/)
- **Vendor claims:**
  - The Weather Company says it is the "world's most accurate forecaster" for the eighth year running, based on ForecastWatch studies. — [TWCo](https://www.weathercompany.com/news/twco-widens-lead-as-worlds-most-accurate-forecaster/); [ForecastWatch 2024 key findings](https://www.weathercompany.com/wp-content/uploads/2025/06/Forecast-Watch-2024-Report_Key-Findings.pdf)
  - AccuWeather says it was 23.3% more accurate than the NWS in June 2025. — [AccuWeather](https://www.accuweather.com/en/case-studies/accuweather-proven-most-accurate-in-38-year-forecast-study-outperforming-national-weather-service-again-in-june-2025/1798709)
  - Both are claims from interested parties.
- **Open-Meteo `best_match`** "selects the most suitable high-resolution weather models for any global location". A user reports it is inaccurate for temperature "especially in Middle East area". This is anecdotal. — [Open-Meteo docs](https://open-meteo.com/en/docs); [Open-Meteo blog comments](https://openmeteo.substack.com/p/best-weather-models-in-one-open-source/comments)
- **meteoblue mLM (July 2026, vendor report):** lower MAE than the best raw global model on all six continents for temperature, dewpoint and wind. — [meteoblue](https://business.meteoblue.com/articles/how-do-multiple-weather-models-become-one-forecast)
- **MET Norway post-processing:** MET Norway adds Netatmo citizen stations, which outnumber national stations 40 to 1, to post-process MEPS near-surface temperature in the Nordic countries. I found no source saying this correction applies to the global (ECMWF-based) Locationforecast outside the Nordic area. — [EGU2019-14985](https://meetingorganizer.copernicus.org/EGU2019/EGU2019-14985.pdf); [EMS2024 presentation](https://presentations.copernicus.org/EMS2024/EMS2024-436_presentation.pdf)

### Inferences
- Outside the Nordic area, MET Norway's global Locationforecast is essentially lightly processed ECMWF HRES. Its Nordic-quality post-processing claims should not be transferred to the UAE.
- Minhad cannot cite an independent ranking of Open-Meteo or MET Norway against commercial apps for the UAE.

### Gaps
- I found no ForecastAdvisor or ForecastWatch numbers for 2025-2026 by provider, or for the Middle East.
- I found no academic study of consumer-app point-forecast accuracy in 2024-2026.
- Open-Meteo has published no verification of `best_match` against single models.

---

## 4. Regional high-resolution models: where they beat global models, and whether any covers the Gulf with open output

### Takeaway
Convection-permitting regional models (HRRR, AROME, ICON-D2, MEPS, UKV, JMA MSM) are the accepted best choice for 0-48 h in their own domains; Open-Meteo itself recommends ICON-D2 and HRRR over AI global models for the short range.

For the UAE, the NCM runs a WRF model and research groups have run 2.7 km WRF, but **I found no open, free, machine-readable high-resolution model output covering the Gulf**. Over the Gulf, Minhad depends on global models (IFS 9 km, ICON, GFS, AIFS) plus DWD MOSMIX station forecasts.

### Cited Findings
- **Open-Meteo:** high-resolution local models "like the European 3 km DWD ICON-D2 or the North American HRRR remain more suitable" for shorter ranges than AI global models. — [Open-Meteo AIFS post](https://openmeteo.substack.com/p/artificial-intelligence-weather-model)
- **ICON-D2 on Open-Meteo:** about 2 km, 15-minutely for some variables, 2-day range, updated every 3 hours. It covers Germany, Denmark, the Netherlands, Belgium, Switzerland, Czechia, Austria and parts of neighbouring countries. — [Open-Meteo DWD API docs](https://open-meteo.com/en/docs/dwd-api); [Open-Meteo 15-minutely post](https://openmeteo.substack.com/p/sub-hourly-15-minutely-weather-forecasts)
- **HRRR on Open-Meteo:** CONUS, 3 km, 15-minutely, 18 h range, updated hourly. It is to be replaced by RRFS. — [Open-Meteo GFS/HRRR docs](https://open-meteo.com/en/docs/gfs-api)
- **MEPS 2.5 km** is MET Norway's Nordic model, with Netatmo-based post-processing. — [EGU2019-14985](https://meetingorganizer.copernicus.org/EGU2019/EGU2019-14985.pdf)
- **UAE research WRF:** Branch et al. (2021, GMD 14, 1615) ran a 2.7 km WRF/Noah-MP in daily forecast mode, verified against 48 NCM surface stations, with a focus on 2 m temperature. — [GMD 14, 1615 (2021)](https://gmd.copernicus.org/articles/14/1615/2021/gmd-14-1615-2021.html)
- **Operational WRF fog-probability system (IFDA 2019, Khalifa University co-authors):** detection rate on fog days of 0.7-1, verified against satellite. The bias is linked to how desert land cover is represented. — [IFDA2019-121](https://meetingorganizer.copernicus.org/IFDA2019/IFDA2019-121-1.pdf)

### Inferences
- In Europe, the US and Japan, Minhad should use the local convection-permitting model for 0-48 h through Open-Meteo (or MET Norway in the Nordics), then IFS or AIFS beyond that.
- In the UAE and GCC there is no free open high-resolution model. The best available is IFS 9 km for days 0-3, ICON global (about 13 km) as a second opinion, AIFS for days 3-10, and MOSMIX at airport stations.
- NCM's official forecasts (ncm.gov.ae) are the authoritative local product. I found no documented free API for them.

### Gaps
- I found no documentation of a public data feed from NCM's WRF, Saudi NCM models, or COSMO/ICON-LAM runs over the Middle East.
- I found no Gulf-specific verification comparing regional WRF against IFS or GFS.
- I did not verify whether Open-Meteo includes any model at better than 9 km over the Gulf (for example, ICON at 13 km is the finest DWD option there).

---

## 5. Arabian Gulf specifics: fog, dust, heat, humidity and sea breeze, and the April 2024 flood

### Takeaway
- **The 16 April 2024 flood:** ECMWF's ensemble flagged the extreme signal about 6-7 days ahead through its Extreme Forecast Index. But a 2026 study of 11 operational models' control forecasts found that all of them underestimated the rainfall amounts badly, with a mean bias of -63.6%. The cause was under-predicted moisture transport.
- **Fog:** very frequent in winter (up to 51 days a year at Abu Dhabi airport). Only local high-resolution models show skill; global models and point APIs are weak.
- **Dust:** model skill varies widely by site. I found no Gulf-specific forecast verification of CAMS against MONARCH.

### Cited Findings
**The April 2024 flood**
- Environmental Research Letters 21, 014030, published 6 January 2026 (Wang, ... Hoteit):
  - All 11 TIGGE operational models (ECMWF and NCEP among them) underestimated the rainfall, with a mean bias of -63.6% (SD 23.9%) at 0-84 h.
  - Errors in moisture transport (IVT) averaged -33.8%.
  - The event combined an Arabian Cold Vortex with an exceptionally strong Somali jet, a pairing seen on about 0.006% of days from 1940 to 2024.
  - CPC observed 99.4 mm on 16 April, against 59.3 mm in ERA5.
  - The paper does not report ECMWF and GFS separately.
  - — [IOP ERL](https://iopscience.iop.org/article/10.1088/1748-9326/ae3096)
- ECMWF's case page speaks of "stunning long range predictability for the event, at least in the ECMWF IFS". — [ECMWF Confluence, 202404 Rainfall UAE](https://confluence.ecmwf.int/spaces/FCST/pages/402641144/202404+-+Rainfall+-+UAE)
- ECMWF Newsletter #180: the EFI from 10 April (6-7 days ahead) already flagged extreme rainfall risk. — [ECMWF Newsletter 180](https://www.ecmwf.int/node/29144)
- An ECMWF report on machine learning for NWP uses the UAE April 2024 case. Its ML approach "outperformed the GFS model". — [ECMWF ML for NWP](https://www.ecmwf.int/sites/default/files/elibrary/81699-machine-learning-for-numerical-weather-prediction.pdf)
- A WRF diagnosis of the event, driven by four input datasets including GFS and ERA5, found similar performance, with the GFS-driven run "generally" slightly higher in skill. This is downscaling, not a test of operational GFS skill. — [ResearchGate, Dubai's record precipitation event](https://www.researchgate.net/publication/388095529_Dubai's_record_precipitation_event_of_16_April_2024_-_A_diagnosis)
- A news report (October 2026) says AI models detected signals up to 8 days ahead, without a comparison to physics models. This is a secondary source. — [Daily News Egypt](https://www.dailynewsegypt.com/2026/10/12/ai-models-predict-dubais-record-rainfall-eight-days-ahead/)
- The Imperial College scientific report on the Dubai floods covers attribution. — [Imperial Spiral](https://spiral.imperial.ac.uk/server/api/core/bitstreams/39b9e307-798a-4fef-b6c4-3e02a3b5eddd/content)

**Fog**
- Up to 51 fog days a year at Abu Dhabi airport, mostly in winter. The study modelled radiation fog near Barakah with WRF. — [Abida et al., EGUsphere 2023-956](https://egusphere.copernicus.org/preprints/2023/egusphere-2023-956/egusphere-2023-956.pdf)
- A WRF fog-probability system had a fog-day detection rate of 0.7-1. — [IFDA2019-121](https://meetingorganizer.copernicus.org/IFDA2019/IFDA2019-121-1.pdf)
- Khalifa University reports the first fog microphysics measurements in the UAE, aimed at region-specific models. — [KU news](https://www.ku.ac.ae/?p=72682)

**Dust**
- A 2025 study (NHESS 25, 4961) evaluated eleven operational dust models plus the multi-model median against surface PM in Cyprus, Greece and Israel, not the Gulf:
  - "No model performs optimally across all sites";
  - R ranged from -0.24 to 0.91;
  - NASA-GEOS had the highest overall correlations (0.64-0.71);
  - an earlier analysis found the multi-model median underestimates near-ground PM.
  - — [NHESS 25, 4961 (2025)](https://nhess.copernicus.org/articles/25/4961/2025/nhess-25-4961-2025.html)
- The MONARCH dust reanalysis (not a forecast) correlates with satellite dust optical depth at about 0.8 over the Middle East and the Arabian Sea. — [ACP preprint acp-2022-655](https://acp.copernicus.org/preprints/acp-2022-655/acp-2022-655-manuscript-version2.pdf)
- For WRF-Chem dust forecasts over MENA, the time since the last cold start mattered more than lead time. — [Frontiers 2022](https://frontiersin.org/journals/environmental-science/articles/10.3389/fenvs.2022.981852/full)

### Inferences
- For rare Gulf convective rain, a deterministic model's rainfall amount is not reliable: it was about 60% too low in 2024. An app should present a probability or risk signal (ECMWF ENS/EFI-type information, or the probability of precipitation from several models) rather than a single mm figure. It should also defer to NCM warnings.
- An app should not claim skill at forecasting fog for specific places in the UAE. The MOSMIX fog probability and visibility at airports (section 6) is the best free proxy found.
- For dust, nothing beyond a qualitative "dust risk" from CAMS AOD (which Open-Meteo offers in its air-quality API; not verified this session) is defensible.

### Gaps
- **Extreme heat, humidity and sea breeze:** I found no 2024-2026 verification of 2 m temperature or dewpoint for IFS, GFS, ICON or AIFS in the Gulf. The anecdote that `best_match` temperature is poor in the Middle East is the only signal.
- I found no head-to-head verification of CAMS against MONARCH dust forecasts over the Arabian Peninsula. The SDS-WAS Barcelona centre's evaluation pages would be the next place to look.
- I found no published head-to-head of ECMWF against GFS precipitation for 16 April 2024.

---

## 6. Post-processing and blending: MOSMIX, NBM, MET Norway, and on-phone multi-model blending

### Takeaway
**DWD MOSMIX gives free, statistically post-processed point forecasts for Dubai airport (OMDB, WMO station 41194).** I confirmed this with a live request. The forecasts are hourly out to about 10 days. They are built on ICON and ECMWF IFS, and come with expected-error, visibility and fog-probability elements.

The literature consistently finds that a weighted or bias-corrected multi-model combination beats the best single model for 2 m temperature (about one day of lead-time gain). An unweighted mean helps less, and its gain depends on conditions.

### Cited Findings
**Test request** (9 December 2026; `https://opendata.dwd.de/weather/local_forecasts/mos/MOSMIX_L/single_stations/41194/kml/MOSMIX_L_LATEST_41194.kmz`; HTTP 200, 10.5 KB compressed, 344 KB KML):
- Station: "DUBAI", 55.33E 25.25N, 8 m.
- Issued 2026-12-08T21:00Z. The referenced models are ICON and ECMWF/IFS from the 12Z run.
- 247 hourly steps, out to 2026-12-19T04Z.
- Element list:
  - basics: PPPP, TTT, E_TTT (expected error of temperature), Td, DD, FF, FX gusts;
  - cloud: N, Neff, Nh, Nm, Nl;
  - visibility and weather: VV, VV10, ww, wwM (fog probability), wwT (thunderstorm probability);
  - precipitation: RR1c, R101-R150 and Rd00-Rd50 (precipitation exceedance probabilities);
  - sunshine and radiation: SunD1, Rad1h;
  - other: PEvap.
- Sample: TTT 297.85 K (about 24.7 °C), Td 292.25 K, VV about 8,700 m, E_TTT 0.5 K.
- — [DWD open data, MOSMIX](https://opendata.dwd.de/weather/local_forecasts/mos/); [DWD MOSMIX product page](https://www.dwd.de/EN/ourservices/met_application_mosmix/met_application_mosmix.html)
- DWD describes MOSMIX as covering about 5,400 stations worldwide. (Prior knowledge, not re-fetched this session.) — [DWD MOSMIX](https://www.dwd.de/EN/ourservices/met_application_mosmix/met_application_mosmix.html)

**Blending evidence**
- A machine-learning super-ensemble for 2 m temperature over Germany gave about one day of improvement in forecast gain time over the best single model. — [EGU25-5909](https://meetingorganizer.copernicus.org/EGU25/EGU25-5909.html)
- A weighted multi-model ensemble study (*Atmosphere*, 2022): a forecast "better than a best model is generally possible". For 2 m temperature, variance weighting beat equal weighting. — [DOAJ, Atmosphere 2022](https://doaj.org/article/0abf472a6f6342f98d5855bc15597566)
- An EMS 2006 study found multi-model ensembles beat single models on average, but beat a best-model selection strategy only under certain conditions (ensemble size, skill, overconfidence). — [EMS2006-A-00179](https://meetings.copernicus.org/www.cosis.net/abstracts/EMS2006/00179/EMS2006-A-00179.pdf)
- The Hong Kong Observatory's operational site forecast is a Kalman-filtered, past-performance-weighted multi-model consensus. — [HKO reprint r1064](https://www.hko.gov.hk/tc/publica/reprint/files/r1064.pdf)
- meteoblue's mLM blend beats the best raw global model on all continents. This is a vendor report. — [meteoblue](https://business.meteoblue.com/articles/how-do-multiple-weather-models-become-one-forecast)
- For dust, the multi-model median still underestimated surface PM. — [NHESS 25, 4961](https://nhess.copernicus.org/articles/25/4961/2025/nhess-25-4961-2025.html)

### Inferences
- **Recommended UAE recipe**, for cities near a MOSMIX station:
  - Use MOSMIX for temperature, dewpoint, wind, cloud, visibility, fog probability and precipitation probability. It is a real MOS correction against local observations at the airport.
  - Elsewhere, use IFS 9 km from MET Norway or Open-Meteo, interpolated or adjusted with a lapse rate.
- **Blending on the phone:** with no server and no observation history, Minhad cannot fit Kalman or skill weights. A simple equal-weight mean of IFS 9 km, ICON and AIFS (and perhaps GFS) for temperature and wind is supported weakly: it averages out random error, but cannot remove a bias that all the models share.
  - Precipitation should be blended as a probability (the fraction of models with rain), not by averaging mm.
  - A static weight table could be pre-computed offline, for example favouring IFS and AIFS, but this requires a one-off verification study.
- **Caveat:** MOSMIX files are KML/KMZ in XML (one station's file is about 344 KB uncompressed), and temperatures are in Kelvin. Parsing on the phone is feasible but heavier than JSON.

### Gaps
- I did not verify how many GCC stations are in the MOSMIX catalogue (I tested only 41194), nor any published MOSMIX verification for desert or coastal stations.
- I found no evidence on NBM (US) and its relative skill in 2025-2026 this session.
- I found no study of simple unweighted app-side blends of free APIs.

---

## 7. Nowcasting (0-2 hours): which free sources have real minute-level skill, and where?

### Takeaway
The only minute-level free data found is model output at 15-minute steps:
- ICON-D2 in Central Europe;
- HRRR / RRFS over CONUS;
- MeteoFrance AROME, which Open-Meteo also notes at 15 minutes.

Elsewhere, Open-Meteo interpolates hourly data to 15 minutes, which has no real nowcast skill. **I found no free radar-based minute-level nowcast for the UAE.**

### Cited Findings
- 15-minutely data exists for ICON-D2 (Central Europe) and HRRR (CONUS, 3 km, 18 h). "Where 15-minutely data is unavailable, we use data interpolation to offer 15-minutely data coverage worldwide." — [Open-Meteo 15-minutely post](https://openmeteo.substack.com/p/sub-hourly-15-minutely-weather-forecasts); [Open-Meteo GFS/HRRR docs](https://open-meteo.com/en/docs/gfs-api)
- Open-Meteo offers MeteoFrance data with 15-minute steps. — [Open-Meteo post](https://openmeteo.substack.com/p/global-tilted-irradiance-gti-meteofrance?open=false)
- No results describe a radar-driven minutely nowcast in Open-Meteo. Meteoblue's radar nowcast is commercial. — [meteoblue nowcast](https://content.meteoblue.com/en/research-education/educational-resources/time-dimensions/nowcast)
- MET Norway has a Nowcast product covering only the Nordic area. (Prior knowledge, not verified this session.) — [api.met.no](https://api.met.no/)

### Inferences
- Minhad should not show "rain starting in 12 minutes" type nowcasts in the UAE. Interpolated 15-minute data would imply skill that does not exist.

### Gaps
- I did not check whether NCM's radar is accessible through any free public feed.

---

## Cross-cutting: what to request, for which places, and what accuracy can be claimed (synthesis; mostly inference)

### Takeaway
A defensible, server-free plan, built on the evidence above:

| Place | Days 0-2 | Days 2-10 | Extras |
|---|---|---|---|
| UAE and Gulf | DWD MOSMIX at the nearest station when one is close; otherwise ECMWF IFS 9 km (MET Norway or Open-Meteo) | IFS 9 km and AIFS (optionally averaged with ICON) | Precipitation as a probability; defer to NCM warnings for rain, fog and dust |
| Europe, US, Japan | The local convection-permitting model (ICON-D2, AROME, UKV, HRRR, JMA MSM) via Open-Meteo, or MEPS via MET Norway in the Nordics | Not stated separately | — |

What it can honestly claim:
- "Uses ECMWF, rated the world's leading global forecast centre, plus DWD statistical correction at airport stations."
- It cannot claim to be "most accurate", or any figure for UAE accuracy, because no independent UAE verification exists.

### Cited Findings
- ECMWF does not lead on surface parameters at short range, while AIFS leads in the medium range. — [ECMWF 2025 evaluation](https://www.ecmwf.int/en/about/media-centre/news/2026/2025-forecast-evaluation)
- Every operational model underestimated the 2024 UAE extreme rain by about 64% on average. — [IOP ERL 2026](https://iopscience.iop.org/article/10.1088/1748-9326/ae3096)
- **Licensing constraint:** Open-Meteo's free API is for non-commercial use. Commercial users need a paid tier. — [Open-Meteo pricing](https://open-meteo.com/en/pricing)
- ECMWF data must be attributed to ECMWF. — [ECMWF 9 km news](https://www.ecmwf.int/en/about/media-centre/news/2026/9-km-free-and-open-data-offers-step-change-localised-forecasts)

### Inferences
- Minhad is free, but if it ever carries ads or in-app purchases, Open-Meteo's free tier may not apply. MET Norway (CC BY 4.0, with a User-Agent required) and DWD open data are safer bases for licensing. Another research stream should confirm this.
- **Honest accuracy wording:**
  - Typical day-1 2 m temperature MAE for good global models is about 1-2 °C (general knowledge; no Gulf-specific source found). MOSMIX itself reports an expected error (E_TTT) of about 0.5-0.8 K at Dubai for the first hours.
  - Rain amounts in rare Gulf storms can be off by more than 50%.

### Gaps
- No Gulf-specific, independent verification of any free source exists in the material found. A small offline study, for example comparing archived Open-Meteo or MOSMIX forecasts against OMDB/OMAA METARs, would be needed before quoting any accuracy number for the UAE.
