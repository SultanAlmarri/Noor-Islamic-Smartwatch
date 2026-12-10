# The best free map stack for Minhad's weather page

*Research report, 9 December 2026. No accounts were created and nothing was installed. Every live fact below (file lists, sizes, tile limits) was checked on 9 December 2026 with plain web requests. Where something is unverified, the report says so.*

## Recommendation (short)

1. **Keep MapLibre and OpenFreeMap as the base map.** It is the only option that is free, needs no key or account, allows commercial use, and leaves every label under our control, including the Palestine label. Upgrade MapLibre from 11.13.5 to the current stable 13.8.0. Effort: small.
2. **Fix the "blobby" layers first, using data we already have.** Draw the 15x15 grid into a much larger picture with smooth (bicubic) interpolation, and turn on linear resampling. Effort: 1 to 2 days, with no new source.
3. **Next, read Open-Meteo's open map files (".om") straight from Amazon S3.** These are the same files that drive maps.open-meteo.com: ECMWF at 9 km, GFS at 13 km, ICON, and CAMS dust and air quality. They are CC BY 4.0, so commercial use is allowed, with no key and no stated limits. The catch is that the only readers (C, Rust, Swift, Python, TypeScript) are **GPL-2.0**, and there is no Java or Kotlin reader. Before we ship this, the owner must either get Open-Meteo's written OK for a different licence or accept GPL obligations for the app. Effort: 2 to 4 weeks.
4. **Add observed satellite cloud and dust from EUMETSAT's Meteosat-9 view (45.5°E, covers the Gulf).** This is the only free *observed* cloud picture over the UAE that updates every 15 minutes. (10 December 2026: the owner spoke to EUMETSAT, who said Minhad's use is fine.) Effort: 1 day.
5. **Do not use Google, Mapbox, MapTiler or Stadia.** Google needs a billing-enabled key and cannot rename country labels. Mapbox needs an account and a token, and carries a per-user cost risk. MapTiler and Stadia forbid commercial use on their free plans.
6. **Use RainViewer radar only if the app stays personal or non-commercial.** It does carry UAE radar, but its free API has been "personal and educational use only" since January 2026, and it now stops at zoom 7.

---

## 1. Open-Meteo map data (.om files)

**Where the files are.** Open-Meteo publishes everything to a public AWS Open Data bucket, `s3://openmeteo` (us-west-2). It is free to read with no account and no key ([open-data README](https://github.com/open-meteo/open-data), [AWS registry](https://registry.opendata.aws/open-meteo/)). Map files use this pattern:

- Index: `https://openmeteo.s3.amazonaws.com/data_spatial/<model>/latest.json` (also `in-progress.json`). It lists `reference_time`, `valid_times` and `variables`.
- Data: `https://openmeteo.s3.amazonaws.com/data_spatial/<model>/<YYYY>/<MM>/<DD>/<HHMM>Z/<YYYY-MM-DDTHHMM>.om`. One file holds **all variables for one time step**, and files are kept for 7 days.
- `data-spatial.open-meteo.com` is the official maps site's mirror. It only accepts requests from `*.open-meteo.com` or localhost, so it is **not** usable by us. It returned 403 when tested ([weather-map-layer README](https://github.com/open-meteo/weather-map-layer)).

The S3 server answers range requests (`Accept-Ranges: bytes`, a 206 reply was tested), allows any origin (CORS `*`), and the bucket listing is public.

**Models checked live today (useful for the Gulf):**

| Model folder | Grid | Time steps (this run) | Surface variables relevant to us | One time-step file |
|---|---|---|---|---|
| `ecmwf_ifs` | **9 km** (O1280 reduced Gaussian, not a lat/lon grid) | hourly, 109 steps, 6 days | temperature_2m, precipitation, showers, cloud_cover (total/low/mid/high), wind u/v 10 m, 100 m and 200 m, gusts, visibility, CAPE, pressure | 118 MB |
| `ecmwf_ifs025` | 0.25° (about 25 km) | 3-hourly, 49 steps | same as above, plus precipitation_type | 43 MB |
| `ncep_gfs013` | 0.13° (about 13 km) | hourly, 209 steps, 16 days | temperature, precipitation, clouds, wind u/v 10 m, UV | 38 MB |
| `dwd_icon_global_native` | ICON native grid (about 13 km) | hourly, 93 steps | temperature, rain, showers, clouds, wind, gusts, weather_code | 141 MB |
| `cams_global` | about 0.4° | hourly, 121 steps | **dust**, pm10, pm2_5, aerosol_optical_depth, ozone, NO2, SO2, CO, UV index | 1.9 MB |

Other folders exist too: `ukmo_global_deterministic_10km`, `ecmwf_aifs025_single`, `meteofrance_arpege_world025`, `cma_grapes_global`, `jma_gsm`, plus Europe/US/Japan regional models. **No model in the bucket covers the Gulf at higher resolution than the global ones.** The best available there is ECMWF at 9 km. ECMWF made its 9 km data open in 2026 ([ECMWF news](https://www.ecmwf.int/en/about/media-centre/news/2026/9-km-free-and-open-data-offers-step-change-localised-forecasts)), and Open-Meteo lists IFS HRES at 9 km, updated every 6 hours ([Open-Meteo ECMWF docs](https://open-meteo.com/en/docs/ecmwf-api)). Models update every 1 to 12 hours, and the map files are written first ([open-data README](https://github.com/open-meteo/open-data)).

**Licence and terms.** The bucket data is **CC BY 4.0** ([AWS registry](https://registry.opendata.aws/open-meteo/)). We must credit Open-Meteo and the source (ECMWF, NOAA, DWD, CAMS). The "non-commercial only, 10,000 calls a day" rule belongs to the free *API* ([terms](https://open-meteo.com/en/terms)), not to the S3 bucket. That bucket is paid for by AWS's Open Data sponsorship. No request limits are published for it. *Unsure:* whether Open-Meteo would object to millions of phones reading S3 directly. Ask them, together with the API question already raised in 036_WEATHER_SOURCES.md.

**Can Android read .om?** Not without help.
- [om-file-format](https://github.com/open-meteo/om-file-format) has readers in C (the core, "sans-IO", ARM NEON supported through `sse_neon.h`), Swift and Rust, and separate [Python](https://github.com/open-meteo/python-omfiles) and [TypeScript/WASM](https://github.com/open-meteo/typescript-omfiles) readers. **There is no Java or Kotlin reader.** The Kotlin/Java "SDKs" on the AWS page are for the API, not for .om files.
- The C library could be built with the Android NDK and called through JNI, or the Rust crate with cargo-ndk.
- **Every one of these repositories, and the map layer, is GPL-2.0.** Linking one into Minhad would oblige us to publish the app's source under a GPL-compatible licence. Writing our own decoder is the alternative, but the repository has no written format specification, so we would effectively port GPL code (legally grey). This is the owner's decision. Open-Meteo may grant an exception if asked. *(Not legal advice.)*
- The format is chunked (about 1 to 4 KiB chunks) and built for "reading and decompressing only the required chunks", so **range reads of just the visible area work** ([open-data README](https://github.com/open-meteo/open-data)). The web map layer already limits reads to the visible area.
- MapLibre Android has no JavaScript `addProtocol`. Two native routes would work: give MapLibre our own OkHttp client (`HttpRequestUtil.setOkHttpClient`) that answers made-up tile addresses with pictures drawn on the phone, or keep today's `ImageSource` and fill it from the decoded grid. A `CustomGeometrySource` can draw wind arrows.

**Data per view (estimate, not measured).** For one variable over the Gulf box (22–30°N, 48–60°E, about 0.2% of the globe):
- `ecmwf_ifs` holds about 3.4 MB per variable worldwide, so the Gulf box is about 7 KB of compressed data. Partly used chunks and the file index make that **roughly 20 to 60 KB per variable per hour**.
- `ecmwf_ifs025` holds about 0.36 MB per variable worldwide, so the box is **a few KB**.
- Compare one 15x15 API reply today. *Unverified until a reader is built.*

## 2. MET Norway / Yr map tiles

Public, no registration. The index is `https://tiles.yr.no/met/available.json`, and tiles follow `https://tiles.yr.no/api/<dataset>/<uuid>/<time>/tiles/{z}/{x}/{y}.webp|png` ([usage](https://client.yr-maps.met.no/usage)). Checked live:

- **Global:** `air-temperature` (zoom 0 to 5), `precipitation-amount` (0 to 5), `wind` (0 to 6), and `sea-temperature`. `cloud-area-fraction` is listed but its index returned 404 today.
- **Nordic only** (bounds 8°W to 41°E, 53°N to 74°N): `precipitation-observations` (radar) and `precipitation-nowcast`. **No radar for the Gulf.**
- The tiles hold **numbers coded as colours** (a red-only picture), not finished pictures. The app must decode and recolour them ([NRK yr-map-docs](https://github.com/nrkno/yr-map-docs)).
- **Terms** ([ToS](https://client.yr-maps.met.no/termsofservice)): CC BY 4.0. Every request must identify the app with a User-Agent. Traffic must average under 80 requests a second per application. The service is still beta. Commercial use is not addressed.
- At zoom 5 or less, these tiles are only slightly finer than our grid. They would be a quick improvement, not the best one.

## 3. Other free weather pictures

| Source | What it is over the UAE | Terms | Verdict |
|---|---|---|---|
| **RainViewer** | **Real radar.** Its server holds a UAE composite (`AECOMP2`, every 5 minutes), plus Oman (`OMCOMP`) and Bahrain. Past 2 hours only. **Zoom 7 maximum** (zoom 8 returns a "Zoom Level Not Supported" tile). Nowcast and satellite were removed 1 January 2026. | "Personal and educational use" only. 100 requests per minute per IP. Credit required ([API](https://www.rainviewer.com/api.html), [transition FAQ](https://www.rainviewer.com/api/transition-faq.html)). | Best observed rain, but not allowed for a commercial app |
| **EUMETSAT EUMETView** WMS (`view.eumetsat.int/geoserver`) | **Observed.** `msg_iodc:*` layers from Meteosat-9 at 45.5°E: natural colour, IR 10.8, **dust RGB**, cloud mask, cloud-top height, every 15 minutes. Meteosat-9 is planned to run until 2027 ([EUMETSAT](https://www.eumetsat.int/msg-services)). | Capabilities say fees "none". The [data policy](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf) could not be read (encrypted PDF), and other EUMETSAT licences restrict commercial use. **Confirmed fine by EUMETSAT to the owner (10 December 2026).** | Best observed cloud and dust for the Gulf |
| **NASA GIBS** | `IMERG_Precipitation_Rate_30min`: satellite-estimated rain, global. **About 6 hours late** (latest frame 23:30Z at 05:52Z today). `VIIRS_*_TrueColor`: once a day. **No Meteosat or geostationary layer for the Gulf** (only GOES and Himawari). | Fees and access constraints "none" in WMTS capabilities. NASA open data, credit requested. | Good for "yesterday's" rain and true colour, not live |
| **OpenWeatherMap** Maps 1.0 | clouds/precipitation/temp/wind/pressure tiles, model-based (source not stated) | Free plan includes maps, 60 calls a minute, **needs an API key** (an account) ([pricing](https://openweathermap.org/price), [maps](https://openweathermap.org/api/weathermaps)) | Adds nothing Open-Meteo lacks |

**Real observed rain over the UAE:** only RainViewer (licence-restricted) and IMERG (6 hours late). **Real observed cloud and dust:** EUMETSAT IODC (live) and GIBS VIIRS (daily). Zoom Earth credits the UAE's NCM for its radar ([Zoom Earth radar sources](https://zoom.earth/legal/radar/)), so the UAE radar comes from NCM, which has no open feed of its own.

## 4. Base maps

| Option | Cost and keys | Palestine rule | Arabic | Notes |
|---|---|---|---|---|
| **OpenFreeMap** (current) | Free, **no key, no account, no limits, commercial OK**, credit required, no SLA, donation-funded ([openfreemap.org](https://openfreemap.org/)) | Full control (our own style) | `name:ar` from OSM | Weekly updates |
| **Protomaps** (PMTiles) | Planet file about 120 GB, ODbL ([downloads](https://docs.protomaps.com/basemaps/downloads)). A Middle East extract is a few GB, but **it must be hosted somewhere**, which breaks "no server" unless free static hosting is used. MapLibre Android reads `pmtiles://` since 11.7/11.8 ([docs](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)) | Full control | Yes | A good fallback if OpenFreeMap ever goes down |
| **MapTiler** | Free: 5,000 sessions and 100,000 requests a month, **non-commercial only**, logo required, pauses until the next month once exceeded ([pricing](https://www.maptiler.com/cloud/pricing/)) | Full control | Yes | Too small |
| **Stadia** | 200,000 credits a month, **commercial use not allowed** ([pricing](https://stadiamaps.com/pricing/)) | Full control | Yes | No |
| **Mapbox** v11 | Free up to 25,000 monthly active users, then $4 per 1,000 ([pricing](https://www.mapbox.com/pricing)). **Needs an account and an access token.** Proprietary SDK. | Classic styles: full control. Standard style: internal layers are closed, so labels can only be switched off by config (*unverified detail*) | Yes | Used by The Weather Channel and AccuWeather ([TWC](https://www.mapbox.com/showcase/the-weather-company), [AccuWeather](https://www.mapbox.com/showcase/accuweather)) |
| **Google Maps SDK** | Mobile map loads listed as "Unlimited", no price ([pricing](https://developers.google.com/maps/billing-and-pricing/pricing)), but **billing must be enabled and an API key used** ([billing](https://developers.google.com/maps/documentation/android-sdk/usage-and-billing)) | **Cannot rename.** Country labels can only be hidden by styling, and Google's own borders stay | Yes | Weather only as tile or ground overlays. No vector styling |

**What top apps use.** Weather Channel and AccuWeather use Mapbox. Apple Weather uses Apple Maps, and Google uses Google Maps (their own). Zoom Earth credits OpenStreetMap for labels and Meteosat, GOES and Himawari for satellite ([llms.txt](https://zoom.earth/llms.txt)). Windy has credited HERE, Mapy.cz and OSM in the past ([Windy credits](https://community.windy.com/topic/6/credits-who-and-what-helped-windy)). Ventusky, Yr and MyRadar were not verified. **The quality of top apps comes from their weather data and drawing, not from the base map.**

**Gulf accuracy.** At weather zooms (about 3 to 10) only coastlines, borders and city names matter, and OSM is fully adequate for those in the UAE, with Arabic names widely tagged. Google and Mapbox are better for addresses and points of interest, which a weather map does not need. *Not measured here.*

## 5. Ranked plan

| # | Step | Owner must do | Cost risk | Effort |
|---|---|---|---|---|
| 1 | MapLibre 13.8.0 upgrade, smooth interpolation of the current grid, linear raster resampling | nothing | none | 1–2 days |
| 2 | EUMETSAT Meteosat-9 IODC cloud/dust layer (WMS with `{bbox-epsg-3857}`) | done: confirmed by EUMETSAT to the owner, 10 December 2026 | none | 1 day |
| 3 | Open-Meteo `.om` reader (ECMWF 9 km and CAMS dust), drawn as tiles through an OkHttp handler | decide on GPL-2.0, or get Open-Meteo's written exception; confirm S3 use from phones | none (S3 egress is sponsored) | 2–4 weeks |
| 4 | Yr global temperature/wind/precipitation tiles (decode and recolour) | none (CC BY, User-Agent) | none | 3–5 days |
| 5 | NASA GIBS IMERG (6 hours late) and VIIRS true colour | none | none | 1 day |
| 6 | RainViewer UAE radar | only if the app stays non-commercial | licence | 1 day |
| — | Protomaps extract as an OpenFreeMap backup | free static hosting | low | 2–3 days |
| ✗ | Google, Mapbox, MapTiler, Stadia | accounts, keys or billing | yes | — |
