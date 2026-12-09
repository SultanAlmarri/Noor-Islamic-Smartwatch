# Free maps, imagery, hazard and specialty weather data a phone can load directly (no server), for Minhad

Research date: 9 December 2026. All pages cited were read on 9 Dec 2026 unless noted. "Test" means a live keyless request I made on 9 Dec 2026 with User-Agent `Minhad-research/1.0` (10 requests in total). Where a fact comes from a search-engine summary rather than a page I read in full, it is marked "(search summary)". Treat those as leads and check them before relying on them.

Minhad's context matters for the licence questions. Open-Meteo's terms list "Voluntary donations, including contributions through a tip jar" as non-commercial use, and no-ads/no-subscription apps as non-commercial. That definition is the most favourable one found. Other providers (RainViewer, Stadia, CARTO, BDRC, Google Flood Hub) do not define where a free app with tips falls.

---

## Key question A: For a user in Dubai, what map layers can Minhad legally show, free and without a server?

### Takeaway
For Dubai, the strongest legal no-key, no-server options are these. Satellite cloud, dust and lightning come from EUMETSAT's EUMETView WMS (Meteosat IODC at 45.5°E and the MTG full disk). The base map comes from OpenFreeMap, with a bundled Protomaps extract as the offline fallback. Point data for dust, aerosol, PM, UV, marine and flood comes from Open-Meteo. Cyclone and disaster points come from GDACS and NASA EONET; EONET carries JTWC-sourced North Indian Ocean storms. No free, documented rain radar covers the UAE. RainViewer is capped at zoom 7, past-only, and limited to "personal or educational use", and NCM UAE publishes no public radar API that I could find. NASA GIBS geostationary layers do not reach Dubai well, and Middle East pollen has no free source.

### Cited Findings
- EUMETView WMS GetCapabilities (test) declares `<Fees>none` and `<AccessConstraints>none`. It lists 21 `msg_iodc:` layers (Meteosat Indian Ocean service), including `ir108`, `vis006`, `wv062`, `rgb_dust`, `rgb_airmass`, `rgb_natural`, `rgb_convection`, `fire` and `clm`. It also lists 18 `mtg_fd:` layers (MTG FCI full disk), including `rgb_geocolour`, `rgb_truecolour`, `rgb_dust`, `ir105_hrfi`, `vis06_hrfi`, `li_afa` (lightning), `frp` (fire radiative power) and `rgb_firetemperature`. It has 25 `msg_fes:` layers (0° service) as well — [EUMETView WMS capabilities, test](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0)
- The EUMETSAT Data Policy describes EUMETView as providing "functionalities for displaying visualisations and creating maps from EUMETSAT Data and Products, without providing access to original numerical data". The policy was last amended 25 Nov 2025, and its Article 6 covers redistribution and attribution (search summary; I could not extract the PDF text) — [EUMETSAT Data Policy (Jan 2026 file)](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf)
- NASA GIBS (EPSG:3857 "best" WMTS capabilities, test, 6.5 MB XML) lists geostationary layers for GOES-East, GOES-West and Himawari only. It has no Meteosat or MTG layer. The geostationary identifiers are `GOES-East/West_ABI_{Air_Mass, Band13_Clean_Infrared, Band2_Red_Visible_1km, Dust, FireTemp, GeoColor}` and `Himawari_AHI_{Air_Mass, Band13_Clean_Infrared, Band3_Red_Visible_1km}`. The precipitation layers are `IMERG_Precipitation_Rate` and `IMERG_Precipitation_Rate_30min` — [GIBS WMTS capabilities, test](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml)
- Open-Meteo Air Quality for Dubai (25.2N, 55.27E) returned these values (test): dust 47.0 µg/m³, aerosol_optical_depth 0.29, pm10 71.5 µg/m³ and uv_index 0.00 (night). `grass_pollen` and `birch_pollen` were `null` — [Open-Meteo AQ API, test](https://air-quality-api.open-meteo.com/v1/air-quality?latitude=25.2&longitude=55.27&current=dust,uv_index,aerosol_optical_depth,pm10,grass_pollen,birch_pollen&forecast_days=1)
- Open-Meteo terms say non-commercial covers "private or non-profit" apps without subscriptions or advertising, and "Voluntary donations, including contributions through a tip jar, are permitted". The free limits are under 10,000 calls/day, 5,000/hour and 600/minute ("Rate limits are applied by IP addresses and application"). Data is CC BY 4.0 — [Open-Meteo Terms](https://open-meteo.com/en/terms)
- NCM UAE runs map portals (Rain.ae, built with MapTiler, and albahar.ncm.gov.ae with "satellite and radar images that are updated every 15 minutes"). No developer API or reuse licence was found (search summary) — [MapTiler NCM story](https://maptiler.com/story/ncm-uae), [Al Bahar](https://albahar.ncm.gov.ae)
- NASA EONET returned an open "Tropical Cyclone 06B" (Severe Storms) event sourced from JTWC, with link `metoc.navy.mil/jtwc/products/io0626.tcw` (test). EONET therefore carries North Indian Ocean storms as keyless JSON — [EONET v3 events, test](https://eonet.gsfc.nasa.gov/api/v3/events?status=open&limit=2)
- I found no machine-readable (KML, GIS or GeoJSON) track feed from IMD RSMC New Delhi, only PDF reports with best-track tables (search summary) — [IMD RSMC best-track PDF](https://rsmcnewdelhi.imd.gov.in/uploads/report/bestrack.pdf)

### Inferences
- A Dubai map stack built only from documented, keyless and free sources would look like this:
  - **Base map:** OpenFreeMap vector tiles, plus a bundled Protomaps extract for low zooms or offline use.
  - **Clouds:** EUMETView `msg_iodc:ir108` or `mtg_fd:ir105_hrfi` as animated WMS frames, with `rgb_dust` (a dust-storm view that Apple and Samsung do not offer), `rgb_geocolour` and `li_afa` lightning.
  - **Precipitation:** NASA GIBS `IMERG_Precipitation_Rate_30min` as a satellite stand-in for radar (latency of hours, not minutes).
  - **Cyclones and disasters:** GDACS GeoJSON and EONET points.
  - **Gridded values:** dust, AOD, UV, wave and current data rendered client-side from Open-Meteo point or grid calls.
- Himawari sits at 140.7°E and GOES much further west, so Dubai (55°E) is at or beyond the edge of the Himawari disk. GIBS geostationary layers are therefore not a usable Dubai cloud picture; EUMETSAT IODC and MTG are the right source for the Gulf. This is inferred from satellite positions and the GIBS layer list above.
- RainViewer can technically show UAE radar if RainViewer ingests it, but at zoom 7 or lower, only for "personal or educational use", and with a FAQ warning against "high-volume commercial applications". Its use in a 1M-user app is legally doubtful even with tips classed as non-commercial.

### Gaps
- I did not read the exact EUMETSAT Data Policy Article 6 wording. The PDF is encrypted and Python was not available to extract it. Need the required credit line and whether near-real-time imagery in a free app needs a licence (EUMETSAT historically licensed "Recommended" Meteosat data and real-time use).
- I could not confirm whether RainViewer's composite includes UAE or Saudi radars (check rainviewer.com/sources.html).
- I found no NCM UAE or Saudi NCM (ncm.gov.sa) public radar API or terms.

---

## 1. Worldwide rain radar

### Takeaway
RainViewer's free API was cut sharply during 2025 and on 1 Jan 2026. It still exists, keyless, but is now past-only (2 h at 10-min steps), max zoom 7, one colour scheme (Universal Blue), no satellite IR, 100 requests/IP/minute, and "for personal or educational use". No other free, keyless global radar composite exists. Good free regional radar exists (US via NOAA opengeo WMS, Europe via the OPERA composite under CC BY 4.0, Canada via GeoMet). Only the US WMS is directly tile-ready for a phone; OPERA ships HDF5 files that need processing.

### Cited Findings
**RainViewer (global composite of national radars)**
- Transition timeline:
  - 1 Aug 2025: "Processed radar data images discontinued", WLD world files ended, and single-radar data was limited to the last 6 images.
  - 1 Sep 2025: composite images ended for free users and the closed beta API shut.
  - 31 Dec 2025: the Weather Radar Database API was discontinued and Patreon support ended.
  - 1 Jan 2026: nowcast (future) radar and satellite IR were discontinued, all colour schemes except Universal Blue were removed, max zoom was set to 7, and "100 requests/IP/minute" took effect.

  — [RainViewer API Transition Summary](https://rainviewer.com/api/transition-faq.html)
- Radar path identifiers changed from timestamps to hashes in March 2026 (search summary of the same page) — [Transition Summary](https://rainviewer.com/api/transition-faq.html)
- The weather-maps.json test returned HTTP 200 and `cache-control: no-cache`. It held 13 `past` frames with hashed paths (e.g. `/v2/radar/5aa0140b5f26`), `"nowcast":[]` and `"satellite":{"infrared":[]}`, with host `https://tilecache.rainviewer.com`. This confirms that nowcast and satellite are gone — [RainViewer weather-maps.json, test](https://api.rainviewer.com/public/weather-maps.json)
- Terms text on the API page:
  - "The API is free for personal or educational use."
  - "There's no fee or paid tier currently."
  - The free service is "not intended for high-volume commercial applications"; commercial integration means contacting RainViewer.
  - "There are no hard rate limits posted." This conflicts with the transition page's 100/IP/min.
  - Attribution: "We kindly ask you to mention the RainViewer API as a source of the data on your website with a link". The FAQ calls attribution "mandatory".

  The page also still says nowcast frames are provided, which is stale and contradicted by the transition page and the test — [RainViewer API page](https://www.rainviewer.com/api.html)
- An older RainViewer examples page still says "max zoom 10 for free users" (stale) — [RainViewer API Examples](https://www.rainviewer.com/api/examples.html)

**Alternatives**
- LibreWXR is an AGPL-3.0, self-hostable "drop-in replacement for the Rain Viewer API". It uses NOAA MRMS/IEM for the US, MET Norway, and DWD, plus ECMWF IFS precipitation via Open-Meteo as a 9 km global "radar-like" layer. A public instance runs at api.librewxr.net (search summary) — [LibreWXR GitHub](https://github.com/JoshuaKimsey/LibreWXR)
- The FlowX forum reported "RainViewer is officially gone" for its feed in early 2026 (search summary) — [FlowX forum](https://forum.flowx.io/t/rainviewer-is-officially-gone/2138)

**US: NOAA/NWS opengeo WMS (MRMS)**
- The `conus/conus_bref_qcd` WMS GetCapabilities test returned `<Fees>none`, `<AccessConstraints>none` — [opengeo WMS caps, test](https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?service=wms&version=1.3.0&request=GetCapabilities)
- opengeo radar layers are generated by MRMS. NWS GIS pages point to opengeo for radar and warnings WMS, and I found no retirement notice (search summary) — [opengeo directory](https://opengeo.ncep.noaa.gov/), [NWS GIS web services](https://www.weather.gov/gis/cloudgiswebservices)

**Europe: EUMETNET OPERA**
- "The property rights of OPERA composite products are held by EUMETNET, which has decided to distribute these products under the CC BY 4.0 license" (search summary).
- Access is via the Open Radar Data (ORD) API on MeteoGate ("whitelisting is no longer needed") and an S3 bucket `openradar-24h`. Formats are ODIM HDF5, with cloud-optimised GeoTIFF "TBD".
- The products are CIRRUS (max reflectivity, 1 km, 5 min) and NIMBUS (rain rate, 2 km, 15 min). ODYSSEY was shut by 30 Oct 2024.

— [ORD API overview](https://eumetnet.github.io/openradardata-documentation/1-ORD-API-overview/), [EUMETNET OPERA](https://eumetnet.eu/?p=1081)

**Canada: MSC GeoMet**
- The radar layers (e.g. the 1 km North American composite) are on GeoMet WMS. Use is governed by the ECCC end-user licence and the "MSC Open Data Service Usage Policy" (search summary; licence text not read) — [GeoMet radar readme](https://eccc-msc.github.io/open-data/msc-data/obs_radar/readme_radar_geomet_en), [Open Gov record](https://open.canada.ca/data/en/dataset/37aecae5-7783-4274-b595-df02aa003ac3)

**Australia: BoM**
- Products on the anonymous FTP fall under the default copyright notice, which permits personal or in-organisation use. "some of our content – such as radar images … may be subject to a data licence agreement" (search summary) — [BoM anon FTP](https://www.bom.gov.au/catalogue/anon-ftp.shtml), [BoM copyright](https://www.bom.gov.au/copyright)

**Open-source apps**
- Breezy Weather's SOURCES.md lists no map or radar source. It covers forecasts, AQ, pollen, alerts and nowcasting only, with nowcast from Open-Meteo, AccuWeather, Pirate Weather, Bright Sky, Météo-France, GeoSphere and MET Norway — [Breezy Weather SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)

### Inferences
- RainViewer remains the only keyless global radar mosaic, but three things undercut it for a polished Minhad map: the zoom-7 cap (about 1.2 km/pixel at the equator, coarse city view), no nowcast, and the "personal or educational" wording. At 100 requests per IP per minute, per-phone direct loading is technically fine.
- Whether a free, tip-only app with up to 1M users is "personal or educational" is unclear. Written permission from RainViewer would be prudent, but the brief forbids contacting anyone, so this stays a risk.
- The usable radar overlays, each shown only in its own country or region, are:
  - **US:** opengeo WMS. No fees or constraints are declared, it is public-domain US Government data, and phones can request GetMap tiles directly.
  - **Canada:** GeoMet WMS, subject to the ECCC licence check.
  - **Europe:** OPERA is legally best (CC BY 4.0), but HDF5 files cannot be shown on a phone without processing. A phone could decode a 0.4–2 MB file itself, but that is heavy.

  None of these covers the Gulf.
- LibreWXR needs a server (self-host) unless the public instance's terms allow app use. I did not verify them.
- A satellite-derived precipitation layer (GIBS IMERG 30-min, or EUMETView `msg_iodc:h63`, a precipitation product whose name suggests H-SAF) can serve as a global "rain map" fallback where radar is missing.

### Gaps
- Not researched with sources: DWD radar WMS (maps.dwd.de, GeoNutzV licence), JMA nowcast tiles, KMA, HKO and Saudi NCM radar. I did not read their terms, so I make no claims.
- Not researched: nowCOAST current status (a 2023 notice only), and Weawow's map sources.
- No Breezy Weather GitHub issue about dropping RainViewer was found.

---

## 2. Satellite imagery

### Takeaway
There are two keyless, tile-ready, animatable geostationary sources. NASA GIBS covers the Americas and Asia-Pacific (GOES-East, GOES-West and Himawari at 10-minute cadence, plus IMERG precipitation). EUMETSAT EUMETView covers Europe, Africa, the Middle East and the Indian Ocean (MSG 0°, MSG IODC and MTG FCI). Together they make a near-global cloud picture; Dubai needs EUMETView. GIBS terms are not stated on its access page. EUMETView is governed by the EUMETSAT Data Policy, whose attribution and real-time wording I could not read.

### Cited Findings
- GIBS endpoints: WMTS (REST and KVP), WMS 1.1.1/1.3.0, TWMS, and XYZ-style URLs derived from WMTS REST, on `gibs.earthdata.nasa.gov`. Projections are EPSG:4326, 3857, 3413 and 3031. The access page mentions no API key, rate limit or attribution — [GIBS Access Basics](https://nasa-gibs.github.io/gibs-api-docs/access-basics/)
- GIBS near-real-time products are "generated within 3.5 hours of observation" (general footnote) — [GIBS Available Visualizations](https://nasa-gibs.github.io/gibs-api-docs/available-visualizations/)
- A GIBS tile test returned `GOES-East_ABI_Band13_Clean_Infrared`, EPSG:3857, `GoogleMapsCompatible_Level6`, z2, as HTTP 200 `image/png` (121,792 bytes) with no key — [GIBS tile, test](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/GOES-East_ABI_Band13_Clean_Infrared/default/2026-12-08T12:00:00Z/GoogleMapsCompatible_Level6/2/1/1.png)
- GIBS geostationary layer IDs present in Dec 2026 are listed under Key question A. They include `GOES-East/West_ABI_GeoColor`, `_Dust` and `_FireTemp`, Himawari Air Mass, Clean IR and Red Visible, and no Meteosat or MTG — [GIBS capabilities, test](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml)
- NASA Earthdata introduced "a rolling month of geostationary imagery from GOES-East, GOES-West, and Himawari-8 at 10 minute increments" (Red Visible, Clean Infrared, Air Mass) (search summary) — [Earthdata blog](https://earthdata.nasa.gov/news/blog/view-earth-every-10-minutes-geostationary-imagery)
- EUMETView WMS has no fees and no access constraints declared, with layer groups `msg_fes` (25), `msg_iodc` (21), `msg_rss` (4), `mtg_fd` (18), `copernicus`, `eps`, `osmgray` and `backgrounds` (test) — [EUMETView caps, test](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0)
- EUMETSAT satellite data "are not released under Creative Commons licence and remain subject to the rules of EUMETSAT's Data Policy". The Meteosat manufacturer licence "requires attribution when displaying or publishing images" (search summary) — [EUMETSAT Data Policy](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf), [Meteosat data licence](https://www-cdn.eumetsat.int/files/2020-05/pdf_meteosat_data_licence.pdf)
- JMA Himawari real-time images: "All usage of True Color Reproduction (TCR) imagery … is subject to the Terms of Use for the MSC/JMA website". MSC site terms are based on the Public Data License 1.0, compatible with CC BY 4.0, and required notices 1)–3) must accompany TCR use (search summary; the notices were not read) — [JMA TCR terms](https://www.jma.go.jp/jma/jma-eng/satellite/introduction/TCR.html), [MSC legal notice](https://ds.data.jma.go.jp/mscweb/en/general/note.html)

### Inferences
- For animated clouds, use GIBS WMTS with a TIME dimension in the Americas and Asia-Pacific, and EUMETView WMS (time-enabled GeoServer) for the EMEA and Indian Ocean region. Both are keyless with no declared fees. GIBS is NASA US Government work, generally treated as no-copyright. EUMETView needs the Data Policy attribution.
- The JMA MSC web images are single images, not tiles. They are CC BY-compatible but need the TCR notices. GIBS Himawari is the easier route to tiled Himawari.

### Gaps
- NOAA STAR GOES CDN (cdn.star.nesdis.noaa.gov) terms and image cadence were not researched (no source read).
- GIBS layer retention and cadence: the "rolling month" figure is from a 2019-era blog.
- Not checked whether the current GIBS geostationary layers keep 10-minute steps, or whether GIBS will add MTG or Meteosat.
- No GIBS or Earthdata usage-policy text: the Earthdata data-use page returned HTTP 403.
- Exact EUMETSAT attribution string and real-time redistribution conditions are unknown.

---

## 3. Base map tiles without a server

### Takeaway
OpenFreeMap is the best fit: free, keyless, no request limits, commercial use allowed, attribution to OpenMapTiles and OpenStreetMap, and usable with MapLibre. The OSM Foundation tiles (tile.openstreetmap.org) are a poor fit for a popular app because the policy allows cut-off for heavy use and bans offline or pre-fetching. Protomaps PMTiles (ODbL) can be bundled as a regional or low-zoom extract for offline use. CARTO, Esri and Stadia all need an API key with monthly caps that a 1M-DAU app would exceed or that bar commercial use.

### Cited Findings
- OSMF tile policy:
  - "heavy or inappropriate use harms others' ability to edit and view the map"; access can be cut without notice.
  - A "clear, unique User-Agent" is required; library defaults "will be blocked".
  - "If your cache cannot read them, cache each tile for at least 7 days."
  - "Offline use is not permitted on `tile.openstreetmap.org`", and any "'download for offline' button" is banned.
  - Commercial or donation-seeking services risk that "access may be withdrawn at any point".
  - No last-updated date is shown.

  — [OSMF Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/)
- OpenFreeMap:
  - "completely free", with "no limits on the number of map views or requests" and "no API keys".
  - Commercial use: "Yes".
  - "Attribution is required" (OpenMapTiles + OpenStreetMap; MapLibre adds it automatically).
  - Offline downloads are capped at 3,000 tiles / 50 MB per download, with at most 4 parallel requests and a unique User-Agent.
  - Styles: Positron, Bright, Liberty, Dark, Fiord, 3D.

  — [OpenFreeMap](https://openfreemap.org/)
- Protomaps:
  - Daily planet builds are about 120 GB (z0–15).
  - Regions can be extracted with the `pmtiles extract` CLI and `--maxzoom`; "each added zoom level roughly doubles file size".
  - Licence is ODbL, "OpenStreetMap attribution required".
  - Hotlinking the builds is discouraged ("URLs may change"); copy to your own storage instead.

  — [Protomaps downloads](https://docs.protomaps.com/basemaps/downloads)
- CARTO: free "up to 5 million requests a month for non-commercial use and 1 million for commercial". An API key is required but free with no approval queue. CARTO and OSM credit are required, and keys can be suspended without it (search summary) — [CARTO basemaps FAQ](https://docs.carto.com/faqs/carto-basemaps), [CARTO basemap terms](https://www.carto.com/legal/basemap-terms/)
- Esri: "two million free tiles per month, then $0.15 per 1,000 tiles", or 1,000 free basemap sessions. An API key is required, and maps reportedly stop when the free limit is exceeded unless pay-as-you-go is enabled (search summary) — [ArcGIS Location Platform pricing](https://location.arcgis.com/pricing/)
- Stadia Maps: the free plan has 200,000 credits/month (shared pool) and is non-commercial only. "Commercial use is not permitted on the Stadia Maps free plan" (search summary) — [Stadia pricing](https://stadiamaps.com/pricing/), [Stadia FAQs](https://stadiamaps.com/faqs/)

### Inferences
- At 10k–1M DAU, a single baked key for CARTO (5M/month), Esri (2M tiles/month) or Stadia (200k credits) would be exhausted quickly. For example, 100k DAU × 30 tiles = 90M tiles/month. That rules all three out under the owner's rules.
- Recommended stack:
  1. MapLibre Native (Android) with an OpenFreeMap style.
  2. A bundled small PMTiles file (world z0–5 plus, optionally, the user's country to z8–10, created once from a Protomaps build) as the offline fallback. MapLibre reads it locally, so no server is needed.
  3. Never `tile.openstreetmap.org`.
- OpenFreeMap is a donation-funded single operator. It has no SLA (none stated), so the bundled fallback guards against outages.

### Gaps
- I did not read OpenFreeMap's /tos/ page in full.
- The ODbL "share-alike" implication of bundling a derived PMTiles database in an APK was not analysed. Produced-work attribution is clearly required.
- Exact size of a z0–5 world PMTiles extract: not measured.

---

## 4. Tropical cyclones and hurricanes

### Takeaway
NHC provides keyless JSON, KMZ, shapefile and RSS feeds for the Atlantic and East Pacific. GDACS gives worldwide cyclone events as keyless GeoJSON. NASA EONET carries JTWC-sourced storms, including the North Indian Ocean, as keyless JSON. IBTrACS is a US Government archive with no copyright. IMD RSMC New Delhi, the official agency for the Arabian Sea, publishes PDFs only. For a Dubai user, GDACS plus EONET/JTWC is the practical machine-readable route.

### Cited Findings
- NHC CurrentStorms.json test: HTTP 200, `{"activeStorms": []}` (no active storms on 9 Dec 2026) — [NHC CurrentStorms.json, test](https://www.nhc.noaa.gov/CurrentStorms.json)
- NHC GIS:
  - Forecast track, cone, watches/warnings, preliminary best track, arrival-time products and wind probabilities in shapefile and KML/KMZ.
  - One RSS GIS feed per basin.
  - An "Active KML Feed" that is a prototype which "may not be available around the clock".
  - An ArcGIS MapServer at mapservices.weather.noaa.gov.

  (search summary) — [NHC GIS](https://www.nhc.noaa.gov/gis/), [NHC GIS RSS](https://www.nhc.noaa.gov/gis/rss.php), [NHC JSON reference](https://www.nhc.noaa.gov/productexamples/NHC_Tropical_Cyclone_Status_JSON_File_Reference.pdf)
- GDACS API test: HTTP 200 `application/json` GeoJSON FeatureCollection. It returned e.g. "Green Tropical Cyclone BERTRAND-27 … from: 03 Dec 2026 to: 08 Dec 2026", with point geometry, eventid and episodeid — [GDACS event list, test](https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH?eventlist=TC&alertlevel=Green;Orange;Red)
- EONET listed "Tropical Cyclone 06B" with source JTWC (test) — [EONET, test](https://eonet.gsfc.nasa.gov/api/v3/events?status=open&limit=2)
- IBTrACS: NOAA data "is not subject to copyright and can be used for any lawful purpose" (Earth Engine catalogue). NCEI asks users to cite the BAMS paper and DOI 10.25921/82ty-9e16, and invites voluntary registration (search summary) — [Earth Engine IBTrACS](https://developers.google.com/earth-engine/datasets/catalog/NOAA_IBTrACS_v4), [IBTrACS DOI](https://dx.doi.org/10.25921%2F82ty-9e16)
- IMD RSMC New Delhi: only PDFs (best-track document, per-storm preliminary reports with best-track tables) were found, with no KML, GIS or API (search summary) — [IMD best track PDF](https://rsmcnewdelhi.imd.gov.in/uploads/report/bestrack.pdf)

### Inferences
- Minhad can draw worldwide storm points and tracks from GDACS (episodes give positions over time) plus EONET geometry arrays. In the US basins it can add the NHC cone. All are keyless JSON or KMZ, fetched directly.
- For Arabian Sea storms the official IMD forecast track is not machine-readable. JTWC-derived data via EONET and GDACS is the fallback, and the attribution should say so.

### Gaps
- Not researched: JTWC's own feeds and terms (metoc.navy.mil), and ATCF (ftp.nhc.noaa.gov/atcf) format and terms.
- GDACS cone and track geometry endpoints (getgeometry) were not tested.
- GDACS reuse licence was not found (see topic 5).

---

## 5. Disasters and global alerts

### Takeaway
GDACS (keyless GeoJSON API, worldwide earthquakes, cyclones, floods, volcanoes, droughts and fires) and NASA EONET (keyless JSON) are directly usable from phones. GDACS's own terms page disclaims liability but does not state a reuse licence. ReliefWeb has required a pre-approved `appname` since 1 Nov 2025. That is effectively a per-app identifier baked into the app; it is free but needs a request to OCHA.

### Cited Findings
- GDACS terms page: information "as is" without warranty; GDACS does "NOT ASSUME ANY RESPONSIBILITY OR LIABILITY WHATSOEVER"; the JRC "is not responsible for any damage or loss". Reuse and copyright point to a separate EC legal notice that I did not read — [GDACS Terms of use](https://www.gdacs.org/About/termofuse.aspx)
- GDACS API returns JSON/GeoJSON keylessly (test above) — [GDACS API, test](https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH?eventlist=TC&alertlevel=Green;Orange;Red)
- ReliefWeb began "enforcing the use of unique appname identifiers". "From 1 November 2025, appnames that have not been requested will be disabled." Every API URL needs a pre-approved appname, and requests are reviewed by email (search summary) — [ReliefWeb blog](https://reliefweb.int/blogpost/upcoming-changes-reliefweb-api-what-you-need-know), [ReliefWeb API docs](https://apidoc.reliefweb.int/)
- EONET v3 events are keyless JSON with categories (e.g. severeStorms) and sources (test) — [EONET, test](https://eonet.gsfc.nasa.gov/api/v3/events?status=open&limit=2)

### Inferences
- GDACS and EONET can be read directly per phone with light polling. GDACS should be credited to "GDACS (EC JRC / UN OCHA)" pending the EC legal notice; European Commission reuse policy is generally CC BY 4.0, but that is unverified here.
- ReliefWeb is text and reports, not map layers, and its appname rule makes it awkward. It is low value for a weather map.

### Gaps
- EC legal notice and copyright terms for GDACS were not read.
- Copernicus EMS (rapid mapping GeoRSS or API) was not researched.
- USGS earthquakes were not researched (note only).

---

## 6. Floods

### Takeaway
Open-Meteo's Flood API (GloFAS river discharge, keyless, CC BY 4.0, Open-Meteo non-commercial terms) works from a phone. It is meaningful only near real rivers; for Dubai it returns a constant small number. Google's Flood Forecasting API is free and CC BY 4.0, but it needs a waitlist, a Google Cloud API key and "primarily non-commercial" use, so it fails the no-baked-key rule.

### Cited Findings
- Open-Meteo Flood test for Dubai: `river_discharge` was 1.89 m³/s on each of 8–10 Dec 2026 — [Open-Meteo Flood API, test](https://flood-api.open-meteo.com/v1/flood?latitude=25.2&longitude=55.27&daily=river_discharge&forecast_days=3)
- Google Flood Forecasting API: "join a waitlist, obtain an API key, and enable the API within a Google Cloud Project". It is offered at no charge, data is CC BY 4.0, use is "primarily limited to non-commercial use", and "A Google account is required" (search summary) — [Google Flood Forecasting dev page](https://developers.google.com/flood-forecasting), [Flood Forecasting resources](https://sites.research.google/gr/floodforecasting/resources/)

### Inferences
- Show GloFAS discharge only where the nearest grid cell is a real river (discharge well above a threshold). Hide it in the Gulf, where flash flooding from rain (like Dubai in April 2024) is better shown with precipitation forecasts and official alerts.
- Google Flood Hub needs a per-app key, which conflicts with the owner's rule against a shared key.

### Gaps
- Copernicus GloFAS direct access (CEMS EWDS, needs an account) and its WMS-T were not researched.
- No research on whether Flood Hub allows client-side key use.

---

## 7. Dust, sandstorms and air-quality forecasts

### Takeaway
For a phone, Open-Meteo's CAMS-based Air Quality API is the practical route: keyless, small JSON (under 1 KB per point), with dust, AOD, PM10, PM2.5 and UV. It works for Dubai (test: dust 47 µg/m³). For dust maps, EUMETView's `msg_iodc:rgb_dust` and `mtg_fd:rgb_dust` satellite layers and GIBS GOES dust layers are keyless imagery. WMO Barcelona Dust Regional Center numerical data needs registration and has conflicting licence statements. CAMS via ADS needs a key and gives heavy files.

### Cited Findings
- Open-Meteo AQ test for Dubai: dust 47.0 µg/m³, AOD 0.29, PM10 71.5 µg/m³; response under 1 KB — [Open-Meteo AQ, test](https://air-quality-api.open-meteo.com/v1/air-quality?latitude=25.2&longitude=55.27&current=dust,uv_index,aerosol_optical_depth,pm10,grass_pollen,birch_pollen&forecast_days=1)
- Open-Meteo terms: CC BY 4.0, non-commercial including tip jars, under 10,000 calls/day per IP/app — [Open-Meteo Terms](https://open-meteo.com/en/terms)
- BDRC (WMO Barcelona Dust Regional Center):
  - Numerical forecasts are on a THREDDS server, and "you need to register. If you are not registered, please, send us an email to request user access".
  - One FAQ says products "may be used solely for research and education purposes. Products may not be used for commercial purposes".
  - The data policy page says data "may be used for any purpose".

  (search summary; conflicting) — [BDRC FAQ](https://dust.aemet.es/faq/how-can-i-access-and-download-numerical-data-of-the-dust-forecasts), [BDRC data policy](https://dust.aemet.es/products/products/daily-dust-products/@@documentation)
- EUMETView has `rgb_dust` for msg_fes, msg_iodc and mtg_fd (test); GIBS has `GOES-East/West_ABI_Dust` (test) — [EUMETView caps](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0), [GIBS caps](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml)

### Inferences
- A Dubai dust experience could combine three parts:
  1. A dust concentration and visibility forecast from Open-Meteo, at about 1 KB per location per refresh.
  2. A live "Dust RGB" satellite animation from EUMETView IODC or MTG, where dust shows as magenta and pink.
  3. An optional client-rendered dust heat-map built from a coarse grid of Open-Meteo points. Many points per refresh multiply calls, so keep the grid small.
- BDRC model maps are images on its website. Without a documented tile service and a clear licence, they fail the rules.

### Gaps
- Not researched: NASA GEOS-CF and GEOS-FP (OPeNDAP access and sizes), NOAA NGAC, the CAMS ADS licence text, and the BDRC WMS endpoint.
- The "phone can read it" size for OPeNDAP subsets is not measured.

---

## 8. Pollen

### Takeaway
Free pollen data exists only for Europe and a few national services. Open-Meteo's CAMS European pollen returns `null` for Dubai (test). DWD offers a keyless Germany JSON, `s31fg.json`. Google's Pollen API covers more countries, including Saudi Arabia, but costs $10 per 1,000 requests and needs a key. I found no free pollen source for the Middle East or most of Asia.

### Cited Findings
- Open-Meteo pollen variables (alder, birch, olive, grass, mugwort, ragweed) are Europe-only, per Breezy Weather's list. The Dubai test returned `null` for grass and birch — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md), [Open-Meteo AQ, test](https://air-quality-api.open-meteo.com/v1/air-quality?latitude=25.2&longitude=55.27&current=dust,uv_index,aerosol_optical_depth,pm10,grass_pollen,birch_pollen&forecast_days=1)
- Breezy Weather pollen sources: Open-Meteo (Europe), AccuWeather (US, Canada, Europe; key), Atmo France, Recosanté (France, "temporarily not producing any data") and EKUK (Estonia, planned) — [Breezy SOURCES.md](https://github.com/breezy-weather/breezy-weather/blob/main/docs/SOURCES.md)
- DWD Pollenflug-Gefahrenindex is published as `https://opendata.dwd.de/climate_environment/health/alerts/s31fg.json`. It covers eight pollen types for today plus 2 days by region, with documented JSON (search summary) — [DWD s31fg description PDF](https://opendatao.dwd.de/climate_environment/health/alerts/Beschreibung_pollen_s31fg.pdf)
- Google Pollen API: "0.01 USD per each (10.00 USD per 1000)" for 0–100,000 monthly requests (forecast and heatmapTiles), 6,000 QPM, and key required. A $200/month credit exists, but I could not confirm whether Pollen qualifies. Saudi Arabia is listed in coverage (search summary) — [Pollen API Usage and Billing](https://developers.google.com/maps/documentation/pollen/usage-and-billing), [Pollen coverage](https://developers.google.com/maps/documentation/pollen/coverage)
- Middle East: Airmine publishes Riyadh, Jeddah and Abu Dhabi pollen forecast web pages (satellite vegetation plus a statistical model). Commercial weather sites show pollen for Saudi cities. No free API was found (search summary) — [Airmine Abu Dhabi](https://airmine.ai/pollen/united-arab-emirates/abu-dhabi/)

### Inferences
- In Europe, show Open-Meteo pollen, with DWD in Germany. Elsewhere, including the UAE and the rest of the Gulf, hide the pollen card rather than use paid Google or Ambee data. Google at 1M DAU would cost about $10k per day.

### Gaps
- Not researched: European Aeroallergen Network/Polleninfo.org terms (EAN is generally non-free or partner-only, unverified), US NAB, UK Met Office pollen, MeteoSwiss open data pollen, Ambee and Tomorrow.io free tiers.
- No free Asian national pollen API (e.g. Japan or Korea) was verified.

---

## 9. UV index

### Takeaway
Open-Meteo gives a UV index forecast in both its forecast and AQ APIs, keyless. currentuvindex.com is keyless, CC BY 4.0 with "personal and commercial purposes" allowed, but limited to 500 requests per IP per day, which is fine for per-phone use. ARPANSA's live XML (Australia only) is keyless but its non-commercial clause is unclear.

### Cited Findings
- currentuvindex.com: a single endpoint giving current UV plus about 120 h hourly forecast. Accessing it "requires no signup or API Key". The rate limit is "500 requests per IP per day", reset 00:00 UTC. Licence is CC BY 4.0, "free to use the data for personal and commercial purposes" with credit linking to currentuvindex.com (search summary) — [currentuvindex.com API](https://currentuvindex.com/api)
- ARPANSA:
  - Real-time XML at `uvdata.arpansa.gov.au/xml/uvvalues.xml`, updated "approximately once every minute".
  - Attribution "UV observations courtesy of ARPANSA".
  - The developer page has a "Non-commercial use" heading whose text I could not read.

  (search summary) — [ARPANSA UV data for developers](https://www.arpansa.gov.au/services/monitoring/ultraviolet-radiation-monitoring/ultraviolet-radation-data-information)
- Open-Meteo AQ returned `uv_index` for Dubai (test) — [Open-Meteo AQ, test](https://air-quality-api.open-meteo.com/v1/air-quality?latitude=25.2&longitude=55.27&current=dust,uv_index,aerosol_optical_depth,pm10,grass_pollen,birch_pollen&forecast_days=1)

### Inferences
- Use Open-Meteo UV (already in the forecast call) as the primary source. currentuvindex.com is a free CC BY fallback, and ARPANSA observed UV is an Australia-only extra, pending its non-commercial wording.

### Gaps
- Not researched: TEMIS/KNMI UV terms, MET Norway UV, and NOAA/EPA UV forecast (EPA Envirofacts) terms.

---

## 10. Wildfires and smoke

### Takeaway
NASA FIRMS needs a free MAP_KEY (email sign-up) for its API and WMS, with 5,000 transactions per 10 minutes per key. A single key baked into a popular app would breach the spirit of a per-user key and would hit the limit, so FIRMS fails the rules. Keyless alternatives exist: GIBS GOES `FireTemp` and EUMETView `mtg_fd:frp`, `msg_iodc:fire` and `rgb_firetemperature` satellite fire layers.

### Cited Findings
- FIRMS: "request free MAP_KEY"; "MAP_KEY limit is 5000 transactions / 10-minute interval". The page does not say whether a key can be shared — [FIRMS map_key](https://firms.modaps.eosdis.nasa.gov/api/map_key/)
- FIRMS WMS puts the key in the path, as `/mapserver/wms/fires/YourMapKey/...`. Layers include VIIRS and MODIS for 24 h, 48 h, 72 h and 7 days, "updated once every 15 mins" (search summary) — [FIRMS WMS info](https://firms2.modaps.eosdis.nasa.gov/mapserver/wms-info/), [Earthdata FIRMS WMS tutorial](https://www.earthdata.nasa.gov/learn/tutorials/firms-information-web-mapping-service-wms-web-feature-service-wfs)
- Keyless fire imagery: GIBS `GOES-East/West_ABI_FireTemp`, and EUMETView `mtg_fd:frp`, `mtg_fd:rgb_firetemperature`, `msg_iodc:fire` and `msg_fes:fire` (tests) — [GIBS caps](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml), [EUMETView caps](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0)

### Inferences
- With 100k DAU each opening a fire map once, requests far exceed 5,000 per 10 minutes, so a shared FIRMS key is not workable. Use EUMETView MTG FRP for EMEA (including the Gulf) and GIBS layers elsewhere.
- GIBS likely also hosts VIIRS/MODIS thermal-anomaly layers, but my grep did not check for them.
- Smoke: Open-Meteo AQ (CAMS) PM2.5 can serve as a smoke proxy.

### Gaps
- Not researched: NOAA HRRR-Smoke tiles, CAMS smoke maps, and the GIBS VIIRS fire layer IDs and cadence.

---

## 11. Marine

### Takeaway
Open-Meteo Marine is the simple global route (same terms as Open-Meteo; not tested here). For tides, a worldwide model on the phone needs licensed constants. FES2022 elevations are usable "for any purpose (scientific, commercial…)" under the AVISO licence agreement, but the files are about 2 GB and need registration. TPXO's prediction software is licensed for non-commercial use only.

### Cited Findings
- FES2022: heights and loading tides "can be used for any purpose (scientific, commercial,…)", per the licence agreement. Tidal currents are "distributed only on demand and for scientific studies". Data is about 2.2 GB for heights (search summary) — [AVISO FES](https://www.aviso.altimetry.fr/en/data/products/auxiliary-products/global-tide-fes.html), [FES2022 release](https://www.aviso.altimetry.fr/en/data/products/auxiliary-products/global-tide-fes/release-fes22.html)
- TPXO: OTPS (the OSU prediction software) is "licensed for non-commercial use". No commercial terms were found (search summary) — [pyTMD (reads TPXO and FES)](https://pypi.org/project/pyTMD/)

### Inferences
- A practical offline tide option would be:
  1. Pre-extract FES2022 harmonic constants for coastal points (a few dozen constituents per point, a few KB each).
  2. Bundle or ship them as a static asset.
  3. Compute tides on the phone with a harmonic formula.

  This needs one-time AVISO registration (the owner's rule allows no sign-up during research, but the owner could register later) and a licence check.
- Elsewhere, use Open-Meteo Marine for waves and swell, and NOAA CO-OPS for US station tides (US Government data, assumed public domain; unverified).

### Gaps
- Not researched: Open-Meteo Marine model list, NOAA WaveWatch III tiles, and NOAA CO-OPS API terms and limits.
- FES2022 licence agreement text was not read.

---

## Key question B: Which global layers are realistically usable at the scale of a popular app (10k–1M daily users)?

### Takeaway
At scale without a server, the safe global layers are keyless, institution-hosted services that rate-limit per IP or not at all:
- NASA GIBS (satellite and IMERG precipitation) and EUMETView (Meteosat and MTG satellite, dust, lightning, fire);
- OpenFreeMap base map plus a bundled PMTiles fallback;
- Open-Meteo point data (forecast, AQ, dust, UV, flood, marine), where non-commercial is explicitly defined to include tip-jar apps;
- GDACS and EONET hazard points;
- NOAA NHC and opengeo for the US.

RainViewer is only technically usable at scale (100 req/IP/min) because its licence says personal or educational. Everything key-based fails at scale or under the no-shared-key rule: FIRMS, Google Pollen, Google Flood Hub, CARTO, Esri, Stadia and ReliefWeb.

### Cited Findings
- Open-Meteo limits are "applied by IP addresses and application" (10k/day, 600/min) — [Open-Meteo Terms](https://open-meteo.com/en/terms)
- RainViewer: "100 requests/IP/minute" and "free for personal or educational use" — [Transition Summary](https://rainviewer.com/api/transition-faq.html), [RainViewer API](https://www.rainviewer.com/api.html)
- OpenFreeMap: "no limits on the number of map views or requests", commercial use "Yes" — [OpenFreeMap](https://openfreemap.org/)
- OSMF tiles: heavy use can be cut off; offline is banned — [OSMF policy](https://operations.osmfoundation.org/policies/tiles/)
- GIBS and EUMETView: no key; EUMETView declares no fees or access constraints (tests) — [GIBS caps](https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/1.0.0/WMTSCapabilities.xml), [EUMETView caps](https://view.eumetsat.int/geoserver/ows?service=WMS&request=GetCapabilities&version=1.3.0)
- FIRMS: 5,000 transactions per 10 min per key — [FIRMS map_key](https://firms.modaps.eosdis.nasa.gov/api/map_key/)
- CARTO 5M requests per month (non-commercial); Esri 2M tiles per month; Stadia 200k credits (non-commercial) — [CARTO FAQ](https://docs.carto.com/faqs/carto-basemaps), [Esri pricing](https://location.arcgis.com/pricing/), [Stadia pricing](https://stadiamaps.com/pricing/)

### Inferences
- **Verdict table** (my synthesis from the findings above):

  | Source | Verdict |
  |---|---|
  | OpenFreeMap | USE |
  | Protomaps bundled extract | USE (offline) |
  | OSM tiles | AVOID |
  | CARTO, Esri, Stadia | AVOID (key and caps) |
  | NASA GIBS | USE (Americas and Asia-Pacific satellite, IMERG, GOES dust and fire) |
  | EUMETView | USE (EMEA and Indian Ocean satellite, dust, lightning, fire), pending the attribution wording |
  | JMA MSC images | Optional (CC BY-compatible, TCR notices) |
  | RainViewer | CONDITIONAL (licence risk, z≤7, past-only) |
  | NOAA opengeo radar | USE in the US |
  | OPERA | Legal (CC BY 4.0) but not tile-ready |
  | GeoMet | Likely usable in Canada, licence to check |
  | BoM radar | AVOID (copyright or data licence) |
  | NCM UAE | No API |
  | NHC | USE (US basins) |
  | GDACS | USE (licence text to confirm) |
  | EONET | USE |
  | IBTrACS | USE (archive, no copyright) |
  | IMD | Not machine-readable |
  | ReliefWeb | AVOID (appname approval) |
  | Open-Meteo flood | USE near rivers |
  | Google Flood Hub | AVOID (key, waitlist) |
  | Open-Meteo AQ (dust, AOD, PM, UV) | USE |
  | BDRC | AVOID (registration, unclear licence) |
  | Open-Meteo pollen | USE (Europe only) |
  | DWD pollen | USE (Germany) |
  | Google Pollen | AVOID (paid) |
  | Middle East pollen | None |
  | Open-Meteo UV | USE |
  | currentuvindex.com | USE (fallback) |
  | ARPANSA | Australia, check non-commercial clause |
  | FIRMS | AVOID (shared key) |
  | Satellite fire layers | USE |
  | FES2022 constants | Possible offline tides after registration |
  | TPXO | AVOID (non-commercial software) |

- Per-phone direct calls spread load across user IPs. That suits Open-Meteo's and RainViewer's per-IP limits, but users behind carrier-grade NAT (common on mobile networks in the Gulf) may share IPs. The app should cache aggressively, e.g. 10-minute radar frames and hourly AQ.
- For Open-Meteo, the "application" part of its rate limiting is undefined. At 1M DAU the total load is large even if per-IP limits hold, so an attribution link and a courtesy note (e.g. User-Agent) are advisable. Open-Meteo offers paid plans if they object.

### Gaps
- No provider among GIBS, EUMETView, GDACS and EONET publishes explicit per-client rate limits that I found.
- EUMETSAT and NASA/Earthdata usage-policy texts for imagery in apps were not read in full: the EUMETSAT PDF could not be extracted and the Earthdata page returned 403.
- No source states whether Open-Meteo's "application" limit counts all installs of one app together.
