# Choosing a location (0.9.7)

How the phone app lets the user say where prayer times are for, where the data comes from, and why those providers.
The watch uses the same offline gazetteer (`shared`; since 0.35 also the phone's only offline list; see [WATCH.md](WATCH.md)).

## What the user sees

Settings → **Location mode** opens one screen (`app/.../ui/location/LocationScreen.kt`):

- **Prayer times are for**: what is chosen now (0.25: its name and where it lies; the coordinates are shown where a
  point is chosen or confirmed: the coordinates' dialog, the map and the confirmation).
- **One search box** for everything: cities, towns, villages, districts, addresses (online), coordinates in any common
  format and map links (`geo:`, `?q=lat,lon`, `/@lat,lon,`). Offline results appear at once; online results a moment
  later under "More places (online)".
  A city is found with its country too, in either order ("Birmingham UK", «طرابلس ليبيا»: `WorldPlaces.search`).
  The app's own cities are found by the names it shows them with in its other languages («Мекка», "Kairo", «مکہ»).
- **Use my current location**: automatic mode (asks for the location permission if needed).
- **Choose on the map**: a full-screen map (satellite with place names, or a street map) with a fixed pin in the
  middle: the user moves the map until the pin is on their spot. Pinch, double-tap and fling work; the map has its own
  search (results move the map there), zoom buttons and "my location". The bottom card names the place under the pin
  and shows its coordinates live.
- **Enter coordinates**: latitude and longitude in two fields, or one pasted line.
- **Browse by country**: country (flags, the user's own country first) → (0.9.8, for large countries) its largest
  cities and its states, emirates, provinces or regions → city, town or village (largest first, with a filter; small
  villages folded) → area (the city's districts and suburbs, alphabetical, with a filter; "centre" and "pin your exact spot on
  the map" at the top). A village or town without districts goes straight to the confirmation.

Every way ends on **Confirm the location**: the point on the satellite picture, its name and context, the exact
coordinates, the time zone (its name, its offset now, whether daylight saving applies), and **today's prayer times
there, computed exactly as the app will compute them** (same authority choice, official timetable where one applies).
"Use this location" saves; "Adjust on the map" opens the map at that point.

How names are shown (0.25, second review; display only, nothing saved or searched changes): GeoNames writes the places
of the Arab world, Iran and Afghanistan in a scholarly romanisation ("Abū Hayl", "Al ‘Usbij"); in English these are
shown in plain letters ("Abu Hayl", "Al Usbij"), and every other name exactly as written (`PlaceText`). A filter
matches both forms. A point named after a district (the map, coordinates) is confirmed under its city, the district
under it. The time zone reads "Arabian Standard Time" and "UTC+3", without the database's id.

## Names in the app's language, and the offline places (0.35)

The owner, 7 December 2026: the area was shown in English in the Arabic app, and "the app is large enough".

- **The rule** (`PlaceNaming.shown`, used by every screen, the notification and the widgets through
  `ResolvedPlace.name/context` and `PlaceText`): the place's own name in the app's language where a real source has
  one (Android's geocoder asked in that language, or GeoNames' name in it), written in that language's script
  (`PlaceScript`); otherwise the English name with its English context ("Al Barsha First, Dubai" in the Arabic app).
  Never a name translated or transliterated by Minhad, never the city put in a district's place, never two scripts in
  one line ("Al Barsha First، دبي"). A geocoder's answer in another script than the language asked for is never stored
  as that language's name (0.34 did, and showed it).
- **Online** (the main source for the user's own position): Android's geocoder names the precise neighbourhood, in
  English, Arabic and the app's language; the online search finds small places when choosing by hand.
- **Under the pin of the place map** (25 December 2026, `PinName`): the offline list's name in the app's language; where
  it has none in the app's script (30 of Dubai's 57 places have no Arabic name), Android's geocoder is asked in that
  language, once each time the map comes to rest, never while it moves. Without an answer in the script, the place and
  its country are both in English.
- **Offline**: world.bin (7.8 MB, 839,301 places) was removed. What is left is the gazetteer (`gazetteer.bin`, about
  1 MB, shared with the watch, `tools/geo/build_gazetteer.py`): every place of 15,000+ people, every capital and
  regional seat, then as many smaller towns and city districts as the megabyte holds, shared out fairly region by region
  (first-level divisions), a region of the Arab world eight times another's share, a region's districts capped, those
  with Arabic names preferred (44,166 places, 14,976 named in Arabic; 0.34's had 34,197 and 9,668; in the Arab world
  8,241 places, 5,152 named in Arabic, 0.34's 1,617). The first 0.35 build had put the bytes in order of kind, not of
  region: Abu Dhabi had 544 districts and Ras Al Khaimah its seat alone ("1 place"); now the browse screen shows every
  emirate with 5 (Ajman, a small one) to 24 towns and villages (Ras Al Khaimah 23, Fujairah 24), districts besides
  (Dubai 43, Abu Dhabi 18). Offline, the position is named after the nearest of them (at least the city), the search and the browse by
  country show what it holds, without a word about being offline (the owner's choice).
- **Names that are no names** (26 December 2026, `tools/geo/names.py`, `mend_names.py`): GeoNames keeps editors' and offices'
  notes in its name fields ("Redford DUPLICATE OF https://…", "City of Milford (balance)"), an Arabic name behind the Latin
  one, and Uyghur, Kurdish, Sindhi or Persian names tagged as Arabic. 83 names were mended by rules (nothing is translated or
  guessed: a name in another language is none, and the English one is shown), one row went. What a name was stands behind a
  `|` in the same field: never shown, found by the search, and how a place saved before is known to take today's name
  (`Gazetteer.at`, `GazPlace.namesToday`, `namesOfToday` on phone and watch, once). Nine places in Belarus and North Macedonia
  are still named in Cyrillic: their Latin names are in GeoNames' files, not in the list.
- **The region behind a comma** (26 December 2026): 161 names had it («سان فرانسيسكو، قرطبة»), and it stands under the name
  wherever a place is chosen. It is cut from the name (15 regions' Arabic names had their country so, too), unless two rows of a
  search would then read the same, line for line. The two typed together, with the comma or without, in either order and in
  English or Arabic, find the place on phone and watch (`PlaceSpellings.placeAndRegion`): after the names that have it all,
  and on the phone after the countries.

## What is saved, and how times follow

`KnownLocation` (unchanged format): the exact point (full double precision), the IANA zone id, names in English and
Arabic, context, country and region codes. Prayer times are computed for that point (`PrayerProvider` → engine), in
that zone; java.time applies the zone's daylight-saving rules per date, so times stay right across clock changes.
Alerts, the notification and the watch follow automatically (they already react to any settings change).

- **Time zone**: from the offline time-zone map for every chosen point (list, search, map or coordinates).
- **The clock's law** (26 December 2026): when a zone's clocks change comes from the phone's own time-zone data, which old
  phones never renewed: with Android 13's own data (2022a) Cairo has no summer time, Mexico City still has one, and 3,388
  of the 44,167 offline places have their times an hour out (one in Antarctica three hours) for part of the year or all of it;
  with Android 15's (2024a) it is 671, in Morocco, Western Sahara, Paraguay, Cuba and Canada. (Counted on a PC, over the years
  2026 to 2030, with Java given those releases: every place's clock was compared with the newest law's, and the times were
  reckoned day by day wherever the clock had changed and for one in fifty of the other places.)
  Minhad therefore carries the newest laws itself: `core/prayer` `geo/ZoneLaw.kt` (how they are used) and `geo/ZoneLawData.kt`
  (87 laws of 419 zones, 12 kB, by IANA's release 2026f). Every zone made from a place's name comes from `ZoneLaw.of`. It is the
  phone's own zone wherever that keeps the same clock, and always where the phone's data is as new as Minhad's, so nothing
  changes there. The phone's own clock is left as it is: for a place that keeps the phone's own zone the times are shown by the
  phone's clock, right or wrong, as every clock on that phone does. A zone's saved and sent name stays the plain one.
  **To renew it** when IANA publishes a release (https://www.iana.org/time-zones, usually a few times a year): compile it with
  IANA's `zic`, run `tools/geo/build_zone_law.py` as its first lines say, and run `ZoneLawTest`, which compares every zone with
  the laws of four older releases.
- **Country and region** (for the authority, e.g. IACAD for Dubai emirate): from the geocoder when online, else from
  the nearest offline place.
- **Elevation**: the offline place's (from GeoNames' DEM) when chosen from the list; 0 for a pin or coordinates. Only
  profiles that use elevation (none of the defaults) are affected.

## Data and providers

| Need | Chosen | Why | Alternatives considered |
|---|---|---|---|
| Offline places | **GeoNames** (CC BY 4.0). Since 0.35 the gazetteer only, `tools/geo/build_gazetteer.py` into `shared/src/main/assets/gazetteer.bin` (about 1 MB, 43,425 places, phone and watch); from 0.9.7 to 0.34 also `app/src/main/assets/world.bin` (839,301 places, 7.8 MB, `tools/geo/build_world.py`), removed in 0.35 (the owner: the app is large enough) | Free, worldwide, includes districts (PPLX), Arabic names (tagged `ar`), time zones; works with no network and sends nothing | OSM extracts (much larger, heavy processing); Who's On First (good but larger, fewer Arabic names) |
| Online search and naming | **Android's Geocoder** (the platform service; Google's on phones with Play services) | No account, key or cost; strong coverage of addresses, neighbourhoods and villages; Arabic results; Noor sends only the words typed | Google Places (key, billing, per-request cost); Mapbox (key; its terms forbid keeping results); HERE (key); Nominatim (1 request/s, no type-ahead) |
| Online search without a geocoder | **Photon** (komoot, OpenStreetMap data) | No key; designed for search-as-you-type; used only on phones without a Geocoder | Nominatim (stricter policy) |
| Map imagery | **Esri World Imagery** + **World Boundaries and Places** (labels); **World Street Map** | Sub-metre imagery in most cities, worldwide; free for non-commercial use with attribution (shown under the map); no key | Google Maps SDK (needs a Cloud project with billing, the owner's decision); Mapbox/MapTiler satellite (keys, quotas); Sentinel-2 cloudless (10 m: too coarse to place a pin on a house) |
| The clocks' laws | **IANA's time zone database**, release 2026f (public domain), built by `tools/geo/build_zone_law.py` into `ZoneLawData.kt` (12 kB) | The source Android's own data is made from; no licence to carry | The phone's data alone (never renewed on many phones) |
| Time zones | **timezone-boundary-builder** (OpenStreetMap data, ODbL), built by `tools/geo/build_timezones.py` into `tzmap.bin` (2 MB) | Exact IANA zone boundaries, offline; borders kept to ~100 m; open sea in 15° nautical bands | Google Time Zone API (key, billing); GeoNames web service (account, limits); nearest-city zone (wrong near borders) |

Privacy: nothing is sent while browsing the list or typing coordinates. Online search sends only the typed words to
the phone's geocoder. The map fetches imagery tiles for the area shown (as any map does); tiles are cached in the app's
cache folder (at most ~150 MB, 30 days). Reverse naming of a pinned point uses the phone's geocoder.

Limits and costs: none of the providers needs an account or key. The public Photon instance and Esri's tiles have no
service guarantee; if either stops, the offline list and coordinates still work, and the provider can be swapped in
one place (`WorldStore`, `MapLayer`).

## Accuracy checks (automated)

- `core/prayer` `LocationDataTest`: 43 points worldwide (including Dubai/Sharjah, El Paso, the Indiana–Illinois line,
  Hebron/Jerusalem) get the right zone; open sea gets nautical time; every zone in the map exists in java.time; the
  list's zone and the map's agree for 99.7 %+ of a 1-in-97 sample of all places (any difference keeps the same clock);
  browsing UAE → Dubai → its districts; search in English and Arabic (Alexandria by any common Arabic spelling);
  coordinates in 16 formats accepted and 11 malformed inputs refused.
- `WorldTimesTest`: for 20 places on every continent (zones from the map) and 22 dates around 2026's daylight-saving
  changes, sunrise and sunset match an independent NOAA calculation within 2 minutes (800+ checks), each shown in the
  place's own offset that day; Dhuhr moves smoothly through every day of 2026 (no hour jumps at clock changes).
- `app` `LocationFlowTest`: the real screens, end to end: coordinates typed (Makkah) → saved exactly with Asia/Riyadh;
  a district by name (Dubai Marina) → Asia/Dubai and IACAD's region; UAE → Dubai → Al Karama; the map offline; Arabic
  search and confirmation, with no Latin letters on the Arabic confirmation. Renders: `app/build/screenshots/6x_*`, `7x_*`.

Not yet checked on the owner's phone: map gestures and imagery speed on a real device, and the phone's geocoder results
(the tests run without Play services).
