# The live rain map (0.36, 9 December 2026)

The owner asked: "Make sure to add the live rain radar map ... use the best free map available ... Add it in the best
way possible." This adds the rain that has actually been *seen* to the weather map's Rain layer. It comes before the
forecast on the same time bar.

## What it shows, and where

There is no single free rain radar for the whole world. The Gulf has none at all: the UAE's and Saudi Arabia's radars
are not published for reuse. So the map uses the best free source for the place of the prayer times
(`weather/RadarSources.kt`):

| Where | Source | What it is | Licence and credit |
|---|---|---|---|
| United States | NOAA NWS MRMS, `conus_bref_qcd` (`opengeo.ncep.noaa.gov`) | Radar | Public domain |
| Canada | ECCC GeoMet, `RADAR_1KM_RRAI` (`geo.weather.gc.ca`) | Radar | Open licence; "Data Source: Environment and Climate Change Canada" |
| Gulf, Middle East, South Asia, east Africa | EUMETView, `msg_iodc:h63` (`view.eumetsat.int`) | Satellite rain estimate (H SAF H63, every 15 min) | CC BY 4.0; "Contains modified EUMETSAT H SAF data <year>" |
| Europe, west Africa | EUMETView, `msg_fes:h60b` | Satellite rain estimate (H SAF H60B) | as above |
| Elsewhere | none | The Rain layer shows the forecast only | — |

A satellite estimate is not radar. It sees rain from above, coarser and less sure, and can miss light drizzle. So the
map calls it **"Satellite"** ("قمر صناعي"), never "Radar".

## How it works

- `RadarSources.load` reads the chosen service's capabilities (WMS `GetCapabilities`) once when the map opens, and
  takes the picture times of the last 2 hours (radar) or 3 hours (satellite).
  - At most 13 frames are kept, evenly thinned (`radar()`).
  - Both time forms are parsed: `start/end/PTnM` and a comma list (`times()`, tested on the exact text each server
    returned on 9 December).
- Each frame is one MapLibre raster source and layer, using a WMS GetMap URL in Web Mercator tiles. All the frames sit
  at opacity 0, and the shown one is at 0.85 with no fade, so stepping between frames does not flicker.
- The time bar runs from the first frame to the end of the forecast:
  - The seen stretch is blue and labelled "Radar" or "Satellite", and gets at least a fifth of the bar so it can be
    tapped.
  - Play runs through the seen frames, then the forecast, then loops.
- While a seen frame is shown:
  - The title gives the frame's time, and the subtitle says "Rain seen by satellite" or "Rain seen by radar".
  - The forecast grid is hidden.
  - The key below the bar is the source's own colours and steps (`Radar.scale`; H SAF's are read from EUMETView's
    legend), so the key matches the picture.
- The credit line adds "Rain seen: <credit>".

## Not used, and why

- **DWD (Germany) radar:** its WMS draws "no rain" as opaque white (alpha averaged 173 on a dry tile). That would
  cover the map.
- **RainViewer** (a worldwide radar mosaic): its free API is for "personal and educational use". Using it in the app
  needs the owner to ask RainViewer for permission.
- **UAE NCM radar:** not published for reuse. Its use would need the National Center of Meteorology's permission
  (an owner decision).

## Privacy

Added to `docs/PRIVACY.md` (English and Arabic). The chosen service learns the map area being viewed and the IP
address. There is no account and no identifier.

## Tested

- `RadarSourcesTest`:
  - time parsing in every form the servers returned on 9 December;
  - the last-hours window and the 13-frame limit;
  - which source serves Dubai, Makkah, London, New York, Edmonton and Sydney (none).
- The live endpoints, by hand on 9 December: every GetMap returned 200 and a transparent PNG.
- On the Android 14 emulator, Dubai, English and Arabic: the satellite frames, labels, key, time bar and play.
  - The first frames can be empty for a moment while their pictures download.
  - This is an emulator, not a phone.
