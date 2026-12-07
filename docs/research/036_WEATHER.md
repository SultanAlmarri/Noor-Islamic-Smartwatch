# Real weather on the home screen's sky (research and design, 7 December 2026)

The owner's request: a "Real weather" option beside Real seasons and Real stars. With it on, the home screen's sky
shows the real weather where the user is, at the moment shown: the clouds, rain, mist and so on. When the Sun is
dragged, it shows the weather of earlier today and the expected weather later today. "Extremely accurate, just like
real life."

**Short answer.** This can be built honestly, with one important limit. The app can show the **amount and level of
cloud, fog, rain, snow and thunder, hour by hour**, as a weather model has it for a point within a few kilometres
of the user. It cannot show **the shapes or positions of the actual clouds over the user's head**. No free data
source has those, and the renderer draws pre-baked cloud pictures anyway.

- **Data:** MET Norway's Locationforecast 2.0, "complete". It is free and allows commercial use (CC BY 4.0 / NLOD).
  It gives low, middle and high cloud, fog, hourly rain and thunder (through its weather symbols), worldwide.
- **The past hours:** they come from what the app itself saved. MET does not serve past hours.
- **Default:** off, with one invitation.
- **Position sent:** snapped to a 0.05° grid.
- **The sky:** each cloud level's sets are chosen from the data, through a ledger that never changes a set already
  in view.
- **New bakes:** about eight new cloud kinds on the owner's PC, for skies the 20 baked sets cannot show today.

**What I did, and did not do.**
- I read every provider page quoted below on 7 December 2026.
- To check facts the pages do not state, I made three test requests by hand:
  - MET Norway, "complete": Riyadh (24.71, 46.68) and Oslo (59.91, 10.75), one request each.
  - Open-Meteo: one request for Riyadh, with `past_hours`.
  - I also downloaded MET's symbol list from its public GitHub repository.
- The MET requests carried a generic research User-Agent **with no contact address**. MET's terms ask for one, and
  their new clause says a human must accept the terms before the service is used (section 1.1). No more requests
  should be made from agent sessions until the owner has read and accepted MET's terms.
- I wrote no app code and ran no Gradle. Nothing in this document has run on a phone.

---

## 1. Data sources

### 1.1 MET Norway — Locationforecast 2.0 (recommended)

**What it gives.** These are the variables I found in the data model page
(https://docs.api.met.no/doc/locationforecast/datamodel). I checked against the two responses I fetched:

| Variable | Unit | Riyadh (global) | Oslo (Nordic) | Notes |
|---|---|---|---|---|
| `cloud_area_fraction` | % | yes | yes | total cloud |
| `cloud_area_fraction_low` | % | yes | yes | data model: "below 2000 m" |
| `cloud_area_fraction_medium` | % | yes | yes | "between 2000 and 5000 m" |
| `cloud_area_fraction_high` | % | yes | yes | "above 5000 m" |
| `fog_area_fraction` | % | yes (short range) | yes | share of the area in fog, visibility under 1 km; not in long-range steps |
| `relative_humidity`, `dew_point_temperature`, `air_temperature`, `apparent_air_temperature` | %, °C | yes | yes | `apparent_air_temperature` added 31 August 2026 (changelog) |
| `wind_speed`, `wind_from_direction` | m/s, ° | yes | yes | **10 m above ground only** |
| `wind_speed_of_gust` | m/s | **no** | yes | |
| `next_1_hours.precipitation_amount` | mm | yes | yes | the hour starting at the timestamp |
| `precipitation_amount_min/max`, `probability_of_precipitation` | mm, % | **no** | yes | |
| `probability_of_thunder` | % | **no** | yes | outside the Nordic area, thunder is known only from the symbol |
| `symbol_code` (1, 6, 12 h) | text | yes | yes | 40 symbols, e.g. `rainshowersandthunder`, `heavyrain`, `fog`, `lightsnow` (https://github.com/metno/weathericons, `weather/legend.csv`); **no dust or haze symbol** |
| `ultraviolet_index_clear_sky`, `air_pressure_at_sea_level` | | yes | yes | |

**Model, resolution, coverage.**
- The FAQ (https://docs.api.met.no/doc/locationforecast/FAQ, signed 19 June 2020) says: "The source for the global
  weather forecasts is the HRES model from ECMWF". Locally, the only adjustments are interpolation to the point and
  a height correction of temperature.
- The Nordic countries and the Arctic use MEPS / AROME at 2.5 km (temperature at 1 km), post-processed with
  observations.
- The FAQ gives no grid size for the global model. ECMWF's HRES is about 9 km. That figure is mine, not from MET's
  page.
- Coverage is worldwide.
- Update rate (documentation page): "Data for locations in the Nordic region are updated every hour; for the rest
  of the world every 6 hours."

**Time steps, measured.**
- Riyadh: 63 hourly steps, then 6-hourly steps, to 9+ days ahead (90 entries).
- The model run was `updated_at` 19:16 UTC. I asked at 21:16 UTC.
- MET's documentation says the Nordic data is hourly for 0–60 hours.

**Past hours: none.**
- Riyadh, asked at 21:16 UTC: the first timestep was 21:00 UTC.
- Oslo, asked the same minute: the first was 20:00 UTC.
- So the series starts at the current hour, or one hour back.
- The documentation says: "While we only serve current forecasts via the API, you can find historical forecast
  model data in NetCDF format on https://thredds.met.no/thredds/metno.html . Due to licensing issues we can only
  distribute model data for the Nordic and Arctic regions. For global model data, please contact ECMWF."
- **So "earlier today" with MET means what the app saved when it fetched** (section 1.5).

**Size.**
- Riyadh: 62,574 bytes, 4,488 bytes gzipped.
- Oslo: 89,256 bytes, 6,003 bytes gzipped.

**Its terms**, read 7 December 2026. The terms page is https://api.met.no/doc/TermsOfService, "The last revision
was on 2026-11-05". Quoted:
- Identification: "All requests must (if possible) include an identifying User Agent-string (UA) in the request with
  the application/domain name, optionally version number. You should also include a company email address or a link
  to the company website where we can find contact information. If we cannot contact you in case of problems, you
  risk being blocked without warning." Examples given: `"AcmeWeatherApp/0.9 github.com/acmeweatherapp"`.
  - The documentation adds that a missing or generic UA gets "403 Forbidden", and names banned ones:
    "okhttp Dalvik fhttp Java".
  - **Minhad's current `WorldStore.USER_AGENT` gives the GitHub address of a repository that is now private.** Use
    the public contact address instead, e.g. `Minhad/0.36.0 (Android; minhad.app@gmail.com)`.
- Traffic: "Keep total traffic below 20 requests per second." "Anything over 20 requests/second per application
  (total, not per client) requires special agreement. If you have a mobile app, this means the total traffic from
  all installations."
- Request rhythm: "Don't schedule many requests at the same time, e.g. every hour on the dot ... Add a random number
  of minutes to the scheduled hour".
- Coordinates: "When using requests with latitude/longitude, truncate all coordinates to max 4 decimals. ... For
  new products, requests with 5+ decimals will return a 403 Forbidden."
- **Mobile apps:**
  - "Avoid continuous updating of mobile devices, e.g. whenever the GPS location changes by a few metres.
    **Applications on mobile devices must not retrieve new data as long as the application is not in use.**"
  - This rules out a background fetch at dawn (section 4).
- Caching: "Never repeat requests until the time indicated in the Expires response header. Use the
  If-Modified-Since request header to avoid repeatedly downloading the same data." "the If-Modified-Since header
  should be identical to the previous Last-Modified".
  - Locationforecast documentation: "Identical requests should not be repeated more often than every 30 mins for
    the Nordic region, or every 3rd hour for the rest of the world."
  - Measured: Riyadh `Expires` came 31 minutes after the response; Oslo's 30 minutes after.
- Direct calls from apps: "Browsers and mobile apps should not contact the API directly, but instead use a local
  proxy (backend for frontend) server ... Low-volume websites and mobile apps may use simple cross-origin Javascript
  requests and direct image links, provided the sites identifies itself as described above. **If you start
  generating a lot of traffic against the API, you must set up a caching proxy gateway and route all traffic through
  this.**"
- Personal data: "If you call the API directly from an app or browser, the user's IP address will be stored in our
  logs, along with any possible geocoordinates used in requests. To guarantee anonymity we recommend using a proxy
  gateway so that the ip addresses of the users are not revealed to us. All api.met.no access logs are stored in our
  own data center in Oslo, Norway."
- Telling the user how old the data is: "It is desirable that you inform your users about the time you retrieved
  the data".
- Naming: "You are not allowed to make services/sites that appear to be made by Yr, NRK or The Norwegian
  Meteorological Institute." Never say "Yr" anywhere in Minhad.
- Breaches: "requests will start getting a 429 HTTP status code instead of any content. Always check response Status
  headers and limit traffic immediately". Deliberate breach "will result in a permanent ban".
- **AI agents (new):**
  - "The Terms of Service constitute a legally binding agreement which must be read, understood and accepted by a
    human in authority before using our service. When using AI tools for code generation it is your responsibility
    to ensure that the code follows the TOS."
  - Also: "please don't send us AI-generated long emails asking us to explain the terms ... Nor can we 'confirm' your
    design specification".
  - **The owner must read and accept these terms himself before release.** No session should email MET on his
    behalf.

**Licence and credit, read 7 December 2026.**
- https://api.met.no/doc/License: "all data and products are licensed under the Norwegian Licence for Open
  Government Data (NLOD) 2.0" and "Creative Commons 4.0 BY International".
- The terms add: "All open data require attribution as specified in the CC BY 4.0 license: You must give appropriate
  credit, provide a link to the license, and indicate if changes were made."
- Suggested credit: «Data from MET Norway» / «Based on data from MET Norway».
- https://www.met.no/en/free-meteorological-data/Licensing-and-crediting: "Data produced by us is free to use."
- No page I read restricts commercial use. CC BY 4.0 itself allows it. Minhad is free with an optional tip, so the
  question hardly arises.

**Cost:** none. **Key:** none.

### 1.2 Open-Meteo (richer, but its free tier is not a safe base for a published app)

**What it gives** (https://open-meteo.com/en/docs, read 7 December 2026, and one test request):
- Cloud cover:
  - `cloud_cover_low`: "low level clouds and fog", up to about 3 km.
  - `cloud_cover_mid`: about 3–8 km.
  - `cloud_cover_high`: above about 8 km.
  - These are different bands from MET's (2 and 5 km).
- `visibility` in metres.
- Precipitation:
  - `precipitation`, split into `rain` (large-scale) and `showers` (convective). This separation is valuable for
    choosing heaped or layered cloud.
  - `snowfall`.
  - `precipitation_probability`.
- `weather_code` (WMO; 95–99 are thunderstorms) and `cape`.
- Wind at 10/80/120/180 m and **at pressure levels** (850 hPa, about 1.5 km; 500 hPa, about 5.6 km; and others):
  real drift directions for each cloud level.
- `past_hours`, `past_days` (0–92) and `forecast_hours`.
  - Measured: `past_hours=24&forecast_hours=24`, asked at about 00:16 Riyadh time, returned 48 hourly rows from
    00:00 on 7 December.
  - The docs say past days are "archived forecasts", stitched as each model run arrives. They are **model data from
    recent runs, not observations**.
- `models=best_match` mixes ECMWF IFS, DWD ICON and NOAA GFS with regional models where they exist.
- Its air-quality API (https://open-meteo.com/en/docs/air-quality-api) gives `dust` (µg/m³ near the surface) and
  `aerosol_optical_depth` ("to indicate haze").
  - These come from CAMS global: 0.4°, 3-hourly, 5 days, updated every 12 hours.
  - This is the only practical source of **dust and haze for the Gulf** that I found.

**Its terms** (https://open-meteo.com/en/terms, read 7 December 2026). Quoted:
- "Less than 10'000 API calls per day, 5'000 per hour and 600 per minute. You may only use the free API services for
  non-commercial purposes."
- "**Rate limits are applied by IP addresses and application.**"
- "Non-commercial use is defined as elaborated by creative commons." Examples of non-commercial use: "Private or
  non-profit websites or apps that do not have subscriptions or advertising." "**Voluntary donations, including
  contributions through a tip jar, are permitted.**"
- Examples of commercial use: "Websites or apps that have subscriptions or display advertisements. Commercial
  products or promotional activities."
- "We reserve the right to block applications and IP addresses that misuse our service without prior notice."

**Is Minhad commercial under these terms?**
- Minhad is free, with no ads and no subscriptions. "Support Minhad" is a voluntary tip through Google Play.
- By Open-Meteo's own examples it reads as **non-commercial**. "Commercial products" is the one phrase that could be
  argued against it.
- The binding problem is volume. The limits are applied "by ... application", so 10,000 calls a day would be the
  whole app's ceiling. Without a server in between, about 2,500 daily users fetching four times a day would reach
  it.
- I could not find whether Open-Meteo would treat every installation of one app as "the application". **Ask
  info@open-meteo.com in writing** (the owner, not an agent) before relying on the free tier.

**A licence** (https://open-meteo.com/en/pricing, read 7 December 2026):
- Standard: "1M calls/month", commercial use, the endpoint `customer-api.open-meteo.com` with `&apikey=`.
- Professional: "5M calls/month". Historical, ensemble and satellite APIs "require the Professional API Plan or
  higher".
- **The page shows no prices.** Open-Meteo's own post of 12 June 2023
  (https://openmeteo.substack.com/p/api-subscriptions-for-commercial) gave **$29 a month** for Standard and **$99**
  for Professional. Not verified as current.
- An API key inside an APK can be extracted. With a paid plan, the key should sit behind a small proxy. That means a
  server, which changes the privacy policy's "We run no server".
- Counting: "Requests for data covering more than 10 weather variables or extending over a period of more than 2
  weeks for a single location are considered multiple API calls" (fractional counts).
- Licence: the data is CC BY 4.0, attribution required. The air-quality page also requires credit to CAMS.

**Privacy** (same page): "We may collect non-personal information, such as IP addresses ... we keep webserver log
files that may contain sensitive information such as geographical coordinates ... All log files will be deleted
after a period of 90 days."

### 1.3 Other sources considered

| Source | What it adds | Licence / terms (read 7 Dec 2026) | Verdict |
|---|---|---|---|
| **CAMS** (Copernicus Atmosphere Monitoring Service), dust and aerosol optical depth | Dust and haze for the Gulf; the dunes' most common "weather" | https://apps.ecmwf.int/datasets/licences/cams: "This License is free of charge, worldwide, non-exclusive, royalty free and perpetual". Allows "reproduction; distribution; communication to the public; adaptation, modification and combination". Credit: "Generated using Copernicus Atmosphere Monitoring Service Information [Year]", or for modified data "Contains modified Copernicus Atmosphere Monitoring Service Information [Year]", and the publication must say "neither the European Commission nor ECMWF is responsible for any use that may be made of the information it contains". Commercial use is not named on that page; the licence grants every use listed. | **Phase 2.** Practical only through Open-Meteo's air-quality API (same terms question as 1.2) or a server that reads CAMS files. |
| **METAR airport observations** (aviationweather.gov Data API, https://aviationweather.gov/data/api/) | **Real observations**: cloud layers (FEW/SCT/BKN/OVC with heights), visibility, present weather (RA, SHRA, TS, FG, BR, HZ, DU, SA). The only true "what happened" here. Coverage: airports (good in the Gulf). | "All requests are rate limited to 100 requests per minute." "Set a custom user agent". "Please keep requests limited in scope and frequency." "Exceeding request limits will result in access being blocked." History "up to the previous 30 days". I found **no statement on commercial use or redistribution** on that page. US Government data is generally public domain, and other countries' METARs are exchanged under WMO rules, but **I did not verify either**. | **Not for v1.** 100 requests a minute is a shared ceiling far too small for direct calls from every phone. Useful later on a server, and now for **checking accuracy** by hand (section 1.6). CAVOK reports no cloud below 1,500 m and no high cloud: it does not mean a clear sky. |
| **ECMWF open data** (IFS, AIFS) | The same global model MET uses, raw | From search summaries (I did not open ECMWF's own pages): CC BY 4.0 since 2025; the whole real-time catalogue opened 1 October 2025; a rolling archive of about 12 runs; GRIB files. | Needs a server to cut a point out of GRIB files. No gain over MET for an app without one. |
| **Apple WeatherKit REST** | Hourly forecast with cloud by level; possibly past hours (not verified) | https://developer.apple.com/weatherkit/get-started/: "up to 500,000 API calls a month per Apple Developer Program membership". REST "can be used for websites and other platforms". Attribution: "must clearly display the Apple Weather trademark (Weather), as well as the legal link to other data sources". | Requests must be signed with a private key, which **cannot ship in an APK**, so it needs a server. Worth a look when the iPhone app (HANDOVER section 50, item 4) brings an Apple membership. |
| **MET Nowcast** (precipitation radar, every 5 minutes) | Minute-by-minute rain | Nordic area only | Nice for Nordic users; not worldwide. |
| Commercial APIs (Tomorrow.io, OpenWeather, Google Weather and others) | Various | Paid, or restrictive free tiers | Not investigated in depth; no reason to prefer them over MET. |

### 1.4 Recommendation

**Primary: MET Norway Locationforecast 2.0 `complete`, called from the phone.**
- Free, a stable licence that allows every use, no key, worldwide, and it has exactly the fields the renderer needs:
  three cloud levels, fog, hourly rain, and thunder by symbol.
- One fetch covers about 60 hours hourly, so one fetch a day already "knows" the whole of today and tomorrow.
- Its costs:
  - no past hours (the app keeps its own);
  - 10 m wind only;
  - outside the Nordic area, thunder only through the symbol;
  - no dust;
  - and the duty to move to a caching proxy if MET ever finds the traffic high.

**What would change the recommendation.**
- If the owner is willing to run a small server (for example a Cloudflare Worker):
  - It can hide users' IP addresses from MET (MET's own advice).
  - It can cache one answer per grid cell for everyone in that cell.
  - It can add Open-Meteo's levels' winds and CAMS dust under a paid key.
  - It can read METARs.
- It also ends "We run no server". That is the owner's decision (section 7).

### 1.5 What "the weather that truly happened earlier today" can honestly mean

| Meaning | With MET (recommended) | With Open-Meteo | With METAR (a server) |
|---|---|---|---|
| **What the app knew at the time**: for each past hour, the forecast the app had saved just before that hour | **Yes.** It is what the user's sky showed then, and its first hours (0–6 h ahead) are a model's best short-range estimate. | Yes, if saved | — |
| **A model's best estimate after the fact** (archived short-range runs) | No: MET serves no past hours outside the Nordic THREDDS archive | Yes: `past_hours` | — |
| **Observed**: what was seen at the nearest airport | No | No | Yes, within some tens of km of an airport |

**What to say in the app and docs.** Earlier hours show "the weather as forecast for that hour, a few hours ahead".
They are not observations.
- If the app was not opened yesterday or earlier today, the hours before its first fetch today come from yesterday's
  saved forecast (12–30 hours ahead), if one was saved.
- If none was saved, those hours fall back to the Showcase director.
- The scrub never invents a "real" past it does not have.

### 1.6 What accuracy can be claimed

**Claimable**, as a forecast and not as fact: for a point within about 5 km of the user (section 2) and for each
hour —
- how much low, middle and high cloud there is;
- fog;
- whether rain or snow falls, and roughly how hard;
- whether thunder is likely;
- wind strength and direction near the ground.

Accurate to the extent ECMWF's 9 km model (MEPS 2.5 km in the Nordic countries) is right.

**Not claimable:**
- the shapes, sizes or positions of individual clouds;
- whether a cloud is in front of the Sun at a given minute;
- the exact minute rain starts;
- where a single shower or thunderstorm will pass.

Showers and thunderstorms are the weakest part of any model: hours off and kilometres off are common. Fair-weather
cumulus is often under-forecast. Coastal fog in the Gulf is also hard to time.

**I have no measured error figures for MET at Gulf points.** To get some honestly:
- Save the app's own forecasts for one month at one place, for example Dubai airport's coordinates.
- Compare them hour by hour with that airport's METARs (cloud amount in oktas, fog, rain), in the spirit of the
  IACAD blind test in `accuracy/`.
- Report the hit rate in plain words before any "accurate" claim reaches the store listing.

**One thing "just like real life" can never mean:** the land is a fixed picture of somewhere else (dunes, a
Norwegian fjord). Real weather makes the **sky** the user's; the land stays the chosen scenery (section 3.4, snow).

---

## 2. Privacy

**How much to round.**
- MET allows four decimals (about 11 m). Nothing near that is needed: the global model's grid is about 9 km.
- **Recommendation: snap the position to the nearest 0.05° in latitude and in longitude** before sending. That is
  about 5.6 km north to south; east to west, 5.0 km at 25°N and 2.8 km at 60°N.
  - The area of such a cell is at least 15 km² anywhere below 60° latitude.
  - That is **"approximate location"** in Google Play's sense: "User or device physical location to an area greater
    than or equal to 3 square kilometers" (https://support.google.com/googleplay/android-developer/answer/10787469,
    read 7 December 2026).
- Loss in weather: none for the global model. A little in the Nordic area (2.5 km grid) and on coasts, where fog
  and sea breezes can differ within 5 km.
- If the owner prefers detail, 0.02° (about 2.2 km) keeps most of it. Above about 45° latitude it falls under 3 km²,
  i.e. "precise".
- Send **no `altitude`**. It would add information (it is a height for the exact spot). MET then corrects
  temperature with its own coarse terrain.
- A snapped cell also means a user who moves within it does not cause a new request, and many users share one
  answer in MET's cache.

**What MET receives:**
- the snapped position;
- the request time;
- the user's IP address, which by itself already reveals roughly the city;
- the User-Agent: the app's name and version and the publisher's contact address, which is the same for every user.

MET says it stores the IP addresses and coordinates in its logs in Oslo. The terms page does not state how long it
keeps them. MET's separate privacy statement was not read.

**Turned off: nothing is sent.**

**`docs/PRIVACY.md`** (English and Arabic) gains a fourth connection under "When information leaves your device":

> 4. **Real weather (only if you turn it on).** To draw today's real clouds, rain and fog, Minhad asks the Norwegian
>    Meteorological Institute (MET Norway, `api.met.no`) for the weather forecast at a point near you: your position
>    rounded to about 5 km. It does so when you open the app and at most every few hours while it is open, never
>    while it is closed. The request carries Minhad's name and version and our contact address, as MET Norway
>    requires. MET Norway stores the request, including your device's IP address and the rounded position, in its
>    logs in Norway (see its privacy policy). The forecast is kept on your device to show earlier hours of the day.
>    Turn Real weather off and nothing more is sent.

Other changes to `PRIVACY.md`:
- "Minhad itself connects to the internet in three situations only" becomes four.
- The Internet row of the permissions table changes to match.
- The summary's list of outside services gains "a weather service, if you turn on Real weather".
- "Where it is kept" gains "the weather forecast for your area (today's and tomorrow's), if Real weather is on".

**Google Play data safety** (`docs/RELEASE.md`, "Data safety form").
- **Location → Approximate location** stays "Collected: yes". Its purpose stays App functionality, and it is still
  optional.
- The question is **"Shared"**. MET is not a service provider working for Minhad; it is a third party with its own
  logs. Google exempts transfers "based on a specific user-initiated action, where the user reasonably expects the
  data to be shared". A switch the user turns on, worded as above, arguably is such an action.
- In RELEASE.md's "careful" spirit (understating is what Google acts against), **mark Approximate location as Shared
  too**, purpose App functionality, unless the form's help text clearly exempts it.
- Precise location gains nothing new: the weather request never carries a precise position.
- The form describes what the app *can* do, so these lines are needed whether the switch is on or off by default.

**Off by default, with a one-time invitation. My recommendation, for five reasons:**
1. **History.** In November 2020 Vice's Motherboard reported that Muslim Pro sent users' location data to the broker
   X-Mode, which sold to US defence contractors
   (https://www.vice.com/en/article/muslim-pro-location-data-military-xmode). Muslim Pro called the report "incorrect
   and untrue" and cut its ties with X-Mode. In 2021 Salaat First was reported to send location data to Predicio
   (https://www.vice.com/en/article/muslim-app-location-data-salaat-first/). Muslim users have good reason to watch
   which prayer apps send their position anywhere.
2. **Minhad's promise.** The policy's first lines are "We run no server", "Nothing you do in Minhad is sent to us"
   and times that "work without the internet". A connection that sends a position several times a day should be
   chosen, not found.
3. **The owner's own pattern.** Real seasons and Real stars are off by default: the Showcase sky is the default as
   the most beautiful view.
4. **Google's reading.** A switch the user turns on is the clearest "user-initiated action".
5. **Beauty.** Real weather is often plainer than Showcase: weeks of empty blue in a Gulf summer, grey days in the
   north. Users who choose it know why their sky is plain.

**The invitation.** Show it once: on the release's What's New page, and as one dismissible card on the Today screen
in the first days after the update. Its words:
- Title: "Your own weather in the sky?"
- Text: "Minhad can show today's real clouds, rain and fog where you are, and later today's forecast when you drag
  the Sun. It asks MET Norway, the Norwegian weather service, for the weather near you: your position rounded to
  about 5 km, a few times a day while the app is open. Nothing reaches us."
- Buttons: "Turn on" / "Not now".

The case for **on by default**: more people would see the feature, and the position sent is coarse. It is weaker:
it breaks the policy's spirit for every user who never reads it.

---

## 3. From the data to the renderer

### 3.1 How the sky is directed today (Showcase)

- `SkyDirector.weather` draws the day's character from a seed: clear, fair, convective, stormy, layered, overcast,
  rainy or mixed. It is weighted by scenery.
- `SkyDirector.programme` walks the day. For each level it chooses one baked set per **leg**: low 0.55 h, middle
  1.0 h, high 1.9 h; `PITCH` 64° from one set's middle to the next. Rules:
  - never the same set twice running;
  - closedness changes by at most 2 steps a leg;
  - a closed sky holds at most 3 legs, and at most 4.5 hours of any 12;
  - the hours of colour keep room for the Sun;
  - deep night is mostly clear;
  - storms only in storm hours;
  - the sky clears for a moment at midnight (`midnight` weight).
- `SkyDirector.legs` places the sets side by side, moving at a fixed pace. The direction is a coin toss per day
  (`dir`).
- `SkyDirector.at` derives the rest:
  - `overcast`, `shade` and `sunPart` from the sets on show (`CLOSES`, `closedness`);
  - `rain` only out of a closed sky (`falling`);
  - morning `fog` on chosen mornings;
  - `mist`, `haze` and `dust` per scenery and season;
  - `wind` from a hash.
- The shaders read these values:
  - `uAir` = (mist, rain, wind, dust);
  - `uFog` = (fog, wind);
  - `uSunPart`;
  - `uLand.z` (lying snow), which also decides whether what falls is snow (`scene.frag`: `snowing = uLand.z > 0.5`);
  - rain lean and snow drift, **always to one side**: the wind has no sign.
- The **Medium graphics level** uses the same `SkyDirector.at` (`SetClouds.kt`). Real weather would reach Medium with
  no extra work. Low draws no clouds and stays as it is.
- Lock: `SkyDirectorTest.theCloudsNeverChangeAtAStroke`.
  - Minute by minute, a set may only move by `speed × 60 s`.
  - Its weight may change by less than 0.08 a minute.
  - No set may appear or vanish in the middle of the view.
  - `sunPart` and `shade` may change by less than 0.2 a minute, `overcast` by less than 0.1.
  - No set may pass faster than 2.5° a minute.
  - `theNextSetsAreKnownBeforeTheyComeIn`: every set is announced (`ahead`) before it enters.

**One fact shapes the design.** A leg's `weight` fades a set's opacity: `layer.frag`, `o = vec4(c, a) * uLay.z`. Half
a weight is a ghost, not fewer clouds. DESIGN.md says so of thunderheads: "half of one is a ghost". So **how much
cloud there is must come from which set is chosen, not from its weight.** The baked sets' own coverage
(`sky.json` → `cover`, measured from the files) is the ladder:

| Level | Set: cover of its window |
|---|---|
| low | `lo_few` 0.04 · `lo_cb_line` 0.05 · `lo_cb_far` 0.07 · `lo_scattered` 0.11 · `lo_towers` 0.16 · `lo_congestus` 0.17 · `lo_front` 0.26 · `lo_storm` 0.27 · `lo_broken` 0.48 · `lo_overcast_breaks` 0.84 · `lo_overcast` 0.99 |
| middle | `mi_patches` 0.24 · `mi_veil` 0.27 (altostratus) · `mi_bands` 0.45 · `mi_sheet` 0.70 |
| high | `hi_ripples` 0.13 · `hi_wisps` 0.21 · `hi_veil` 0.24 (cirrostratus) · `hi_sprays` 0.25 · `hi_mixed` 0.36 |

**Gaps in the ladder:**
- low, between 0.48 and 0.84: a "mostly cloudy" sky of 6–7 oktas, very common;
- middle, above 0.70;
- high, above 0.36: a full milky cirrostratus, which is common in the Gulf's winter.

### 3.2 The hourly table

The app keeps a **`WeatherDay`**: one row per hour from yesterday 00:00 to tomorrow 24:00, local time. Each row
holds:
- low, middle and high cover (%);
- fog (%);
- relative humidity and dew-point spread;
- temperature;
- precipitation (mm in the hour);
- thunder: a probability where MET gives one, else 1 if the hour's symbol contains `thunder`;
- showery: the symbol contains `showers`;
- the phase: snow or sleet in the symbol, or temperature ≤ 0.5 °C;
- 10 m wind speed and direction;
- and **which fetch the row came from**.

Instant values (cover, fog, wind) sit at the hour. Precipitation and symbols belong to the hour after their
timestamp and sit at its middle (h + 0.5). In between, everything is interpolated linearly. Continuous values then
change by a sixtieth of an hour's change each minute: under the stroke limits even when the cover goes from 0 to
100 % in one hour.

### 3.3 Each level, and what it is drawn with

**Low sets: a real walk (`walkLowReal`), replacing `lowLean` when Real weather has data for the hour.**
- The target closedness comes from the low cover averaged over the time the leg's middle is in view:

| Low cover | Oktas | Closedness | Sets allowed |
|---|---|---|---|
| < 3 % | 0 | empty | none: **the low level may be empty** (Showcase never leaves it empty; Riyadh this week is mostly empty) |
| 3–15 % | 1–2 (FEW) | 0 | `lo_few` |
| 15–35 % | 2–3 (SCT) | 1 | `lo_scattered`; `lo_towers` if showery or a convective afternoon |
| 35–55 % | 3–4 | 2 | `lo_front`; `lo_congestus` if showery |
| 55–75 % | 5–6 (BKN) | 3 | `lo_broken`; *new `lo_mostly`* |
| 75–92 % | 6–7 | 4 | `lo_overcast_breaks` (*`lo_mostly`* towards 75) |
| ≥ 92 % | 8 (OVC) | 5 | `lo_overcast`; *new `lo_rain_deck`* if ≥ 0.3 mm/h and not showery; *new `lo_stratus`* if fog is lifting or drizzle |

- Thunder in the leg's hours (±1 h):
  - with ≥ 1 mm/h here: `lo_storm` (or *new `lo_shelf`*);
  - otherwise: `lo_cb_far` / `lo_cb_line` (a storm in the region, not overhead).
- Kept rules:
  - **never the same set twice running.** It is about variety, and two consecutive legs of a real sky are never the
    same clouds.
  - **closedness changes by at most 2 steps a leg.** It is physical: even a front takes an hour to close the sky,
    and it keeps an overcast from standing wall to wall against a clear sky.
- Dropped in real mode:
  - the 3-leg and 4.5-of-12-hours limits;
  - the hours of colour;
  - deep night clearing;
  - the midnight clearing.
  - Each of these would make the sky untrue.
- Tie-breaking among sets of equal closedness: by the existing hash, so a long overcast still varies in its pictures
  (`Turns`).

**Middle sets.**
- Below 10 %: empty.
- 10–30 %: `mi_patches`.
- 30–55 %: `mi_bands`.
- 55–85 %: `mi_sheet`. Use `mi_veil` instead when the high cover is also over 50 % or rain falls from a sky with
  little low cloud (altostratus).
- ≥ 85 %: *new `mi_deck`*.
- Hidden when the low cover is ≥ 95 %: nothing is seen through an overcast.

**High sets.**
- Below 8 %: empty.
- 8–25 %: `hi_ripples` / `hi_wisps`.
- 25–45 %: `hi_sprays` / `hi_wisps`.
- 45–70 %: `hi_mixed` / `hi_veil`.
- ≥ 70 %: *new `hi_sheet`* (milky sky, halo).
- Hidden when low ≥ 90 % or middle ≥ 90 %.

**Calibration.** A model's cover is the share of the area covered as seen from above. An observer's sky looks
cloudier near the horizon, where the sides of clouds close the gaps. The thresholds above are a first guess. Tune
them against the month of METAR comparison (section 1.6) and photographs, as the owner judges every sky. They live in
one table, under test.

**The Sun and the land.** `overcast`, `shade` and `sunPart` stay derived from the sets on show, as now. So they move
with the sets and never at a stroke. `sunPart`'s "is a cloud in front of the Sun now" stays a dice throw weighted by
the sets on show. It is honest that no data says which minute a cloud covers the Sun.

### 3.4 Fog, mist, haze, dust, rain, snow, thunder, wind

**Fog.**
- `SkyState.fog` = `smooth(5 %, 60 %)` of `fog_area_fraction`, interpolated.
- Today's fog is a shallow morning bank, tens of metres deep, with clear sky above it.
- Real fog over 60 % (radiation fog, Gulf sea fog) is often deep: the sky itself white-grey, the Sun a pale disc.
  It needs a **deep-fog mode in `scene.frag`** (the fog's depth and a veil over the sky). This is shader work, judged
  on a GPU; no bake.

**Mist and haze.**
- Mist (visibility 1–5 km): relative humidity ≥ 90 % with a dew-point spread under 2 °C and no fog. It drives
  `mist` from 0.2 to 0.6.
- Haze: MET has no visibility. Keep each scenery's seasonal haze. With CAMS later:
  - `haze = 1 + 0.8 × AOD`;
  - `dust` (`uAir.w`) from surface dust, about 200 µg/m³ upwards: the white-skied dusty Gulf days, honestly.

**Rain.**
- `rain = √(mm/h ÷ 6)`, capped at 1:
  - 0.1 mm/h: barely;
  - 1.5 mm/h: about half;
  - 6 mm/h: full.
- Keep "it rains only out of a closed sky". In real mode, if the data says rain but the low sky is open (showers), it
  falls as **far rain shafts** (`showers`, and *new `lo_showers`*), and on the land only once the low cover reaches
  about 60 %.

**Snow.**
- What falls should follow the user's temperature or symbol: a **new uniform flag** for falling snow, separate from
  lying snow (`uLand.z`). Today falling snow is decided by lying snow.
- Lying snow stays the scenery's own (the season rules).
- **Snow falling on the Arabian dunes** when it snows where the user is would be true to his sky and odd on that
  land. My suggestion: show it, since the sky is the user's. **The owner decides** (section 7).

**Thunder.**
- Thunderheads come in as described in section 3.3.
- Lightning's rate (now a 30 % chance about each second while a thunderhead is in view) is scaled by the thunder
  probability where MET gives one.
- Outside the Nordic area there is only the symbol for the hour. A thunder symbol means "thunder likely in the area",
  not "a storm overhead"; the far-storm sets say exactly that.

**Wind and the clouds' drift.**
- The view faces the noon Sun: south in most of the northern hemisphere, north in the southern; `facingNorth`. The
  cross-view part of the wind is `u = V · cos(φ − (A + 90°))`, where:
  - φ = the direction the wind blows **to**, which is `wind_from_direction` + 180°;
  - A = the view's azimuth;
  - positive u moves the clouds to the right of the unmirrored scene.
- Today's low pace (64° in 0.55 h = 0.032° a second) is what a 5.6 m/s wind does to a cloud 10 km away. So
  `pace = today's pace × u / 5.6 m/s`, with a minimum magnitude of 0.5× (below it the sky would answer the forecast
  too slowly: a leg would last over an hour).
- **The cap:** the stroke test allows no more than 2.5° a minute. The low clouds already go 1.94° a minute, so they
  can be at most **1.29×** today's pace (middle 2.3×, high 4.4×). A gale is drawn as a brisk day.
  - The test is not loosened (rule 4).
  - The pace is the picture's, never a measurement. Say so in DESIGN.md.
- **With MET only the 10 m wind is known.**
  - The low clouds follow it.
  - The middle and high levels move the same way at their own paces.
  - Over land, the wind turns 20–40° with height, and the jet stream often drives cirrus across the low clouds. With
    MET data the high clouds' direction is therefore often wrong.
  - Open-Meteo's 850/500/250 hPa winds would give each level its own true direction (phase 2).
- **Making the pace variable needs a change in how legs are placed.** Today a leg's index is `floor(h / d)`, a fixed
  time grid. Changing `d` with the hour would jump.
  - In real mode, each level gets a **position** `X(t) = ∫ pace dt` in degrees, worked out once per table from the
    hourly winds (piecewise linear pace, so piecewise quadratic X).
  - The leg is `floor(X / PITCH)` and its offset comes from `X mod PITCH`.
  - Leg k's hour, used to choose its set, is the first time its middle crosses the view.
  - A wind that turns round slows the sets, stops them and brings them back. It is continuous, and it is what real
    clouds do when the wind backs.
- The rain's lean and the snow's drift get the wind's **sign**: a small change in `scene.frag`.

### 3.5 Nothing at a stroke: the ledger

Real data changes under a sky already on screen: a new fetch, data arriving for the first time, a fetch failing, the
day turning. A recomputed walk could then put a different set where one already stands. The rule:

- **`SkyLedger`**: for each level and each leg index, the set and its turn once fixed, plus the position `X` at "now".
- **A leg is fixed once any part of it has been in view.** Legs only announced as ahead may still change, as long as
  the new one is announced before it enters, so its pictures are read in time. `theNextSetsAreKnownBeforeTheyComeIn`
  keeps guarding that.
- **A new table:** the walk continues from the last fixed leg, with the same rules: no repeat, at most 2 steps.
  `X(t)` continues from `X(now)` with the new winds.
- **Showcase → real when data first arrives while the sky is shown:**
  - The sets in view finish passing.
  - The real sky arrives within about 33 minutes for the low level, 1 hour for the middle and 2 hours for the high.
  - Continuous values (rain, fog, mist) ease over 10 minutes.
  - If the forecast is already stored when the home screen opens, the very first picture is real; there is nothing
    to protect yet.
- **Real → Showcase** (data too old or missing): the same in reverse, silently.
- **Midnight:** the ledger runs across it. In real mode the `midnight` weight (the sky clearing for a moment at 00:00)
  is not applied: under a real overcast that would be a lie.
- Persisted: a small file in the app's private storage, a few kilobytes a day, two days kept. A restart shows the
  same sky.

**New tests, all pure Kotlin like `SkyDirectorTest`:**
- `theRealSkyNeverChangesAtAStroke`: the existing minute-by-minute checks, run over hundreds of generated tables.
  Include the worst cases: 0 → 100 % low cover in one hour, a thunder hour, a fetch every 3 h with different numbers,
  data arriving at 10:17 under a Showcase sky, data lost at 15:00, the turn of midnight, and both wind signs and a
  reversal.
- `aClearHourHasNoLowCloud`, `anOvercastWithRainIsClosedAndRains`, `thunderBringsAStormWithinALeg`,
  `fogFollowsTheFogFraction`, `theCoverLadderIsMonotone`.
- `theWindSetsTheDrift`: facing north and facing south.
- `theScrubIsReproducible`: the same past hour gives the same sky after a restart.
- `theLedgerSurvivesARestart`.
- `staleOrMissingDataFallsBackToShowcase`.
- The existing Showcase tests stay untouched and keep holding (rule 4).

### 3.6 The scrub: dragging the Sun through the day

- **Past hours:**
  - Legs fixed in the ledger show exactly what was shown.
  - Legs never shown are walked from the saved rows, each hour from the last fetch made before that hour ended
    (section 1.5), and then written into the ledger, so dragging back again shows the same sky.
  - Hours with no saved row: Showcase.
- **Future hours:** walked from the latest forecast. They are not fixed until they are lived. If a later forecast
  differs, the future sky changes; that is honest.
- **During a drag** the sky changes as fast as the finger moves time, as it does today. The stroke test is about the
  clock running, not about the finger.
- **The drag spans today's path.** MET's hourly data covers it from the first fetch onward.
- **A whisper of honesty while dragging** (an idea for the owner):
  - "Forecast" in small type beside the time while the Sun stands in the future.
  - "As forecast earlier" in the past.
  - Nothing at the present moment.

### 3.7 Cloud kinds that are missing, and would need new bakes (`tools/scenery`, on the owner's PC)

| New set | Why the data needs it | Notes |
|---|---|---|
| `hi_sheet`: full cirrostratus, milky white-blue sky, halo | high cover ≥ 70 %: very common (Gulf winter, ahead of fronts). Today's maximum high cover is 0.36. | `sky_high.py` family; a halo is drawn already for `hi_veil` |
| `mi_deck`: full altostratus/altocumulus overcast, the Sun a dim disc | middle cover ≥ 85 % | `sky_mh.py` family |
| `lo_mostly`: stratocumulus at 6–7 oktas, a few blue gaps | low cover 55–90 %: the widest gap in the ladder | `sky_lo.py` family, CGHEVEN volumes |
| `lo_rain_deck`: nimbostratus, dark, nearly featureless, ragged scud (pannus) under it | steady rain ≥ 0.3 mm/h | Today's `lo_overcast` (base 1.1 km) is a textured stratocumulus deck, too bright and too formed for a rainy day |
| `lo_stratus`: low grey stratus at 200–500 m, hill tops in it | fog lifting into low cloud; drizzle; Nordic winter | The scenery's far land must fade into it: check against each skyline |
| `lo_showers`: cumulus congestus with rain shafts and virga under them | showery hours with an open sky | Rain shafts exist only inside `lo_cb_far` today |
| `lo_shelf`: the shelf (arcus) cloud of a storm arriving, dark under, a lighter band beneath | thunder overhead with heavy rain | The most dramatic real sky; photographs exist under free licences |
| `lo_haboob`: a dust wall on the horizon | phase 2, with CAMS dust; Gulf summer | Rule 10: nature only. Dust is nature. |

- Fog banks and dust haze are better as **shader** work (deep fog mode, `uAir.w`) than as bakes.
- Size: today's 20 sets weigh 11 MB, about 0.55 MB each. Eight more add about 4.5 MB to the APK.
- Bake time per set: not recorded anywhere I found. Each set is 27 pictures rendered at up to 1,024 samples and 96
  bounces of volumes (`skybake.py`). That is GPU work for the owner's RX 6900 XT, one at a time. On a cloud machine's
  4 CPU cores it would take many hours per set.
- The CGHEVEN volumes live outside the repository and must not be committed (CLAUDE.md).

---

## 4. Fetch schedule, caching, battery

**MET's terms decide most of this:**
- "must not retrieve new data as long as the application is not in use";
- never before `Expires`;
- identical requests at most every 3 hours outside the Nordic area, every 30 minutes inside;
- not on the hour;
- not at every GPS change.

**The schedule:**
1. **When the home screen is shown.** If the stored forecast is older than the allowed interval and past `Expires`,
   fetch it on a background thread with `If-Modified-Since: <stored Last-Modified>`. A 304 keeps the stored one.
   - The interval is 3 h outside, 30 min inside a box round the Nordic countries; or tell them apart by the response,
     which in the Nordic area carries `probability_of_thunder`.
   - The first picture always uses what is stored, so the opening is never kept waiting.
2. **While the home screen stays open in the foreground:** check every 15 minutes, with the same rule. Users' own
   opening times spread the requests over the hour, as MET asks; add a random 0–10 minutes to the timer anyway.
3. **Never in the background.** No WorkManager job, no fetch at dawn. It is not needed: one fetch gives about 60
   hours of hourly data, so yesterday evening's fetch already covers all of today.
   - (The terms forbid it for MET. With a proxy of the owner's own, one background fetch a day would be allowed
     towards MET, since the proxy is not "a mobile device". But a background job that sends the position needs its
     own line in the policy. Not recommended.)
4. **When the place changes:** fetch for the new point only when the snapped 0.05° cell changes (a new place, or a
   move of several km), at most once per 30 minutes.
5. **Errors:**
   - 429: stop until `Retry-After`, or 1 hour, doubling up to 12 hours.
   - 403: stop for the day, and log it (a UA problem).
   - 5xx or no network: try again at the next opening.
   - **Never retry in a loop.**
   - A 203 means the product is deprecated: log it for the next release.

**The store.**
- After each successful fetch, the rows from 00:00 yesterday to 24:00 tomorrow are kept: about 72 rows of 15 numbers,
  a few kilobytes.
- Each past hour keeps the row from the last fetch made before it ended.
- Also stored: the response's `Last-Modified`, `Expires`, the time of the fetch and the snapped cell.
- Use the stored data while it covers the moment and the fetch is under 36 hours old. Beyond that, fall back to
  Showcase silently (section 3.5).
- Settings shows "Updated 14:05", as MET asks.

**Battery and data.**
- At most a few HTTPS requests a day. Each is about 5–6 KB on the wire gzipped (measured: 4.5 KB Riyadh, 6.0 KB
  Oslo), with a 60–90 KB JSON to parse once into the table.
- That is negligible next to the renderer, which draws the sky several times a second.
- Android's `HttpURLConnection` (which `WorldStore` already uses) asks for gzip and unpacks it by itself. I believe
  so; confirm it in the code.
- No location fix is requested for weather: it uses the position the app already has.

**Traffic towards MET:**
- 10,000 daily users × 3 requests ≈ 30,000 a day ≈ 0.35 a second on average.
- MET's limit is 20 a second, total.
- Whether MET counts that as "low-volume" is theirs to say. Watch for 429s in the field (the app cannot report them
  home: no analytics) and be ready for the proxy.

---

## 5. Settings, words, credit, and ideas

**Where:** Settings → **Home screen**, the scenery page, `SceneryScreen.kt`. Put it in the section that holds Real
seasons and Real stars, as its third row:

| Row | Icon | Title | Subtitle |
|---|---|---|---|
| Real seasons | Park | (as now) | (as now) |
| Real stars | AutoAwesome | (as now) | (as now) |
| **Real weather** | a cloud (`Icons.Rounded.Cloud`) | **Real weather** | off: "Clouds, rain and fog as they are where you are" · on: "MET Norway · updated 14:05" (or "Waiting for the weather" / "No connection: showing Minhad's own sky") |

**Turning it on** shows a short sheet. Same text as the invitation (section 2), with "Turn on" / "Cancel". The policy
link sits under it.

**Credit.**
- CC BY needs credit, a licence link and a note of changes.
- Under the section, small, when Real weather is on: "Weather data from MET Norway, licensed under CC BY 4.0, drawn as
  a sky by Minhad." Link "MET Norway" to `https://api.met.no` and "CC BY 4.0" to the licence.
- Add the same to the app's licences/credits page.
- Never "Yr".
- Phase 2 with CAMS: "Contains modified Copernicus Atmosphere Monitoring Service information 2027", plus the
  responsibility sentence.

**Strings:** every new string in all eleven languages (CLAUDE.md). English and Arabic by the owner's reading; the nine
Beta languages as before.

**Graphics levels:**
- High (the real sky) and Medium (which uses the same director) show it.
- Low has no clouds. The switch's subtitle can say "Shown with High and Medium graphics" when Low is chosen.

**Ideas worth offering the owner. Each is cheap once the data is in; each is his call.**
1. **The temperature**, small, beside the place name on the Today screen ("Dubai · 24°"). Users of every weather app
   look for it. It needs a unit setting (°C/°F, from the locale by default).
2. **Weather at the prayers:** a quiet line on a prayer's row when the forecast shows rain (≥ 0.5 mm/h) or thunder in
   that prayer's hour, within the next 12 hours: "Rain likely around Asr". For someone walking to the mosque it is
   genuinely useful. Always worded as a forecast ("likely"); never on the Adhan screen; never a notification unless
   he asks for one.
3. **"Forecast" / "As forecast earlier" while the Sun is dragged** (section 3.6): honest, and it explains why the sky
   changed.
4. **A rainbow**, the one natural spectacle real data can time honestly: rain falling or just ended, a low Sun (under
   42°) behind the viewer, a break in the cloud towards the Sun. It needs a shader and an estimate of when one can
   occur; rare by nature.
5. Later: the watch tile and complications could carry the temperature and "Rain around Asr" from the phone's table
   (the watch must not fetch on its own; the phone sends it, as it sends the times).

Not recommended: weather alerts or warnings. They are a separate product (MET's MetAlerts covers Norway only), with
duties of accuracy and timeliness Minhad should not take on.

---

## 6. Build plan

Sizes are rough, in sessions of the kind that made 0.33–0.35.

### Phase A: on a small cloud machine (no GPU needed)

| Step | What | Size | Tested by |
|---|---|---|---|
| A0 | **The owner reads and accepts MET's terms** (required by the terms) and decides the questions in section 7 | — | — |
| A1 | Data layer: `weather/MetWeather.kt` (HTTPS, the UA with the public contact address, the 0.05° snap, `If-Modified-Since`, `Expires` and interval rules, back-off, 203 and 403 logging, foreground only); `WeatherTable` (JSON → hourly rows, the past-hours archive, the store); the `realWeather` setting in `AppSettings` and DataStore | ~600 lines + ~400 lines of tests | Unit tests on recorded responses. **Record the fixtures from the owner's own first requests**, after A0 (MET data is CC BY, so the files can be committed with a credit line). Test the rules with a fake clock: never before `Expires`, never two in 3 h, never in the background, snapping. |
| A2 | Director: `RealWeatherDirector` (`walkLowReal`, `walkMidReal`, `walkHighReal`, the cover ladder table, `X(t)` from the wind, the `SkyLedger`); `SkyDirector.at` takes an optional `RealWeather` and the Showcase path stays untouched; fog, mist, rain, snow and thunder mapping | ~700 lines + ~600 lines of tests | Section 3.5's tests, pure Kotlin, hundreds of generated tables |
| A3 | Shader edits: signed wind for rain lean and snow drift; a falling-snow flag apart from lying snow; deep fog. Mirrored in `tools/sky3d/bench.js` (uniforms by name in both); `SkyShaderSizeTest` / compile tests where they apply | ~150 lines | Bench sheets in headless Chromium (swiftshader) for layout only. **Judging the look needs a GPU** (phase B). |
| A4 | Settings row, confirm sheet, invitation card, What's New entry; strings in 11 languages; `PRIVACY.md` (English and Arabic), `RELEASE.md` data-safety answers, DESIGN.md "Weather", ARCHITECTURE.md, the credits page | ~300 lines + docs | `ScreenshotTest` renders of the page in English and Arabic; the contrast test |
| A5 | Medium graphics: confirm `SetClouds` follows the real director through `SkyDirector.at`; the widgets keep the 0.9 sky (unchanged) | small | a Robolectric render of Medium under a recorded overcast-with-rain table |
| A6 | Accuracy notebook: one month of the app's saved forecasts for one public point against its airport's METARs, scored in plain words (section 1.6). The METARs are read by hand or by a script within aviationweather.gov's limits | small, runs for a month | — |

**What phase A can ship:**
- the real weather with today's 20 sets;
- the ladder's gaps filled by the nearest set (a 6–7 okta sky shows as `lo_overcast_breaks`, a milky high sky as
  `hi_mixed`);
- shallow fog only.

It is honest, if less complete. It is better shipped as **Beta**, like the nine languages, until phase B.

### Phase B: on the owner's PC (GPU)

| Step | What | Size |
|---|---|---|
| B1 | Bake the new sets in order of need: `hi_sheet`, `lo_mostly`, `lo_rain_deck`, `mi_deck`, `lo_showers`, `lo_stratus`, `lo_shelf` (and `lo_haboob` with phase 2). One bake at a time. Each judged next to free-licence photographs of the real kind, as every cloud set has been. | 1–2 sessions per two or three sets; bake times unknown |
| B2 | Add them to `SETS`, the ladder and `CLOSES`/`HOW_CLOSED`; check `theDirectorChoosesCloudSetsThatExist` | small |
| B3 | Deep fog and the new rain and snow, judged in the bench with the PC's WebGL and on the `minhad34` emulator with the real GPU. Play back a week of recorded real tables at speed (an overcast morning in Oslo, a clear Riyadh week, a Gulf fog morning, a thunderstorm afternoon) and watch every hand-over between sets | 1–2 sessions |
| B4 | "Would Apple ship this?" review of the renders, beside photographs of the same weather (the release rule) | 1 session |
| B5 | **The owner's own test:** his phone, Real weather on, for some days, looking from the sky to the window. Only this says whether it feels "just like real life". | days |

### Phase 2 (only if the owner wants a server)

A small caching proxy (one answer per 0.05° cell for everyone in it):
- hides users' IP addresses from MET;
- holds an Open-Meteo key for winds by level, visibility and CAMS dust and haze;
- reads METARs for observed past hours near airports;
- could prefetch the day for each active cell.

Costs:
- a server to run and pay for: Open-Meteo Standard was $29 a month in 2023, not verified as current; a Worker is
  near free;
- "We run no server" leaves the privacy policy.

---

## 7. Decisions that are the owner's

1. **Read and accept MET Norway's terms** (https://api.met.no/doc/TermsOfService). The terms require a human in
   authority to do it.
2. **Off by default with one invitation** (recommended) or on by default.
3. **How coarse the position:** 0.05°, about 5 km (recommended: "approximate" for Google), or 0.02°, about 2 km.
4. **Snow falling on sceneries that never see snow** (the dunes) when it snows where he is: show it (recommended:
   the sky is his) or not.
5. **Temperature on the Today screen** and **"Rain likely around Asr"**: yes or no.
6. **A server** (phase 2), now or never.
7. **Ship phase A as Beta** before the new bakes, or wait for phase B.

## 8. Not verified, and why

- **ECMWF HRES's grid at about 9 km:** from knowledge. MET's FAQ names the model but not its grid.
- **MET's log retention period:** not on the terms page. MET's separate privacy statement was not read.
- **Open-Meteo's current prices:** not shown on its pricing page. $29 and $99 come from its 2023 post.
- **Open-Meteo:** whether all installations of an app count as one "application" against the free limits. Not stated;
  ask them.
- **aviationweather.gov:** licence and commercial terms not stated on its API page.
- **ECMWF open data's licence details:** from search summaries, not ECMWF's own pages.
- **WeatherKit past hours:** not checked.
- **Thresholds:** the cover-to-set thresholds, the rain curve and the fog curve are first guesses, to be tuned against
  observations and photographs.
- **Whether `HttpURLConnection` on all supported Android versions sends `Accept-Encoding: gzip` by itself:** to
  confirm in the code.
- **Bake times for new cloud sets:** not recorded in the repository.
- **The test requests:** the requests made for this research (MET ×2, Open-Meteo ×1) used a generic User-Agent
  without a contact address.
