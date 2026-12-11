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
- Each frame is one MapLibre raster source and layer, using a WMS GetMap URL in Web Mercator tiles. The shown one is at
  0.85 with no fade; the others sit at 0.001 (round 14: MapLibre loads no tiles for a layer at 0, so each frame was
  blank the first time it was shown, and Play flickered), so their tiles are loaded before they are shown.
- The time bar runs from the first frame to the end of the forecast:
  - The seen stretch is blue and labelled "Radar" or "Satellite", and gets at least a fifth of the bar so it can be
    tapped.
  - Play loops the part the moment is in: the seen frames, or the forecast (round 14; see below).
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

## Round 14 (10 December 2026): one model of time, and controls that answer the first touch

The owner, from the 0.36 release on his phone: "the map is very finicky ... I have to click sometimes multiple times just
for it to register my click. And I hate how it just keeps swapping between satellite view and the whatever other view
we have randomly. Even the UI for the map is not good. It's not how the top apps do it."

**The missed touches.** The bottom panel took every touch event for itself (to keep them from the map under it). Compose
cancels a tap whose movement another has taken, so on the layer buttons, play, Now and the time bar any tap whose finger
moved by a pixel between down and up was lost; a clean tap (no movement) worked. A real finger nearly always moves, adb's
`input tap` never does, so the emulator never showed it. Reproduced on an Android 14 emulator with
`input motionevent DOWN/MOVE/UP` (two moves of 2 px): 6 of 6 such taps on "Temp" (3 of 3 in Arabic), 3 of 3 on Play
and one on the time bar did nothing; one clean tap worked. The same taps on the new controls all answered the first
time (English and Arabic: layers, a layer in the sheet, Play and Pause, the bar, Now, close). The panel now only has to be *hit* to keep a touch from the map (`keepsTouches`: nothing consumed),
the time bar has one gesture detector (a touch lands at once, a drag follows) instead of a tap and a drag detector that
cancelled each other, and every target is 48 dp. On the map itself MapLibre took a finger that moved more
than 4 dp for a drag: it now waits for Android's touch slop (8 dp), as lists do (quick touches that moved 12 px read
the weather 2 times in 4 before). A touch on the map now reads the weather there every time (before, a
second touch only hid the reading, and on a picture seen a touch did nothing). `MapControlsTouchTest` taps every control
once with a finger's movement and checks it answered (and shows the old panel losing the same tap).

**The model of time** (`ui/weather/map/MapTimeline.kt`):
- The time bar is a row of steps: the pictures seen (radar or satellite) before **Now**, the forecast every hour after
  it. Now is the latest picture seen on a layer that has them, else the forecast at this minute; it is marked by a line
  and named on the bar.
- A step always shows the same picture. The moment chosen is kept as a time, so nothing but the user moves it: not a
  zoom or a move of the map, not a new forecast grid (before, the moment was an hour index on whichever grid was on
  hand, so a grid fetched in another hour moved it by an hour), not pictures arriving (before, the map followed "the
  latest picture seen" by itself, so the forecast turned into the satellite's when its times came in, and back when a
  layer changed).
- On a layer that may have pictures seen, Now shows nothing until they have come or failed to come (at most 8 s).
- Play loops the part the moment is in; it never runs from the pictures seen into the forecast. Each forecast hour is
  shown only once its picture is painted (the next is painted while one is shown), and the card says "Loading the
  weather…" while the hour named is not on the map yet. Before, Play ran on at four forecast hours a second, asking
  for a new picture every half hour of it and cancelling the one still being painted, so the label ran ahead of the map
  (on the emulator its title went from the satellite's 5:00 PM straight on into Saturday's forecast).
- Another layer keeps a forecast hour; a moment in the past becomes Now.

**The controls**, laid out as the top apps lay theirs (checked on their own pages on 10 December 2026):
- Apple Weather (support.apple.com/guide/iphone/view-weather-maps-iph0960651f5/ios): one overlay button switches
  between the precipitation, temperature, air quality and wind maps; the timeline is at the bottom.
- RainViewer (rainviewer.com/guide/tutorial-ios-map-layers.html, tutorial-ios-player.html): "Tap the switcher in the
  bottom-right corner to explore the layers"; "Swipe through frames or hit Play"; past radar and the forecast on one
  timeline; "Tap anywhere on the map" for the data there (rainviewer.com).
- Zoom Earth (zoom.earth): its layer menu keeps "Live Maps" apart from "Forecast Maps".
- Windy (community.windy.com/topic/8400): the vertical line on the timeline "indicates 'now'" and takes the map back
  to it.
- Google's Pixel weather map (support.google.com/pixelphone/answer/15266029): "scroll the timeline at the bottom".

So: close, one layer button (the layer's name; it opens a sheet of the six, each with its colours and "Seen and
forecast" or "Forecast"), back to the place; and one floating card: the moment and what the picture is, the value at
the user's place, play, the slim time bar with Now, a thin key, and the credits.

## Round 15 (11 December 2026): the whole world, one touch per layer, and a loading that shows itself

The owner, 11 December: "It still doesn't load the whole world. When I click on a specific weather setting, I should be
able to see the entire world with that weather setting ... the fact that I have to click twice to change the weather
displayed setting ... make it run very fast and very smooth ... The loading should be displayed a lot better."

What was wrong:
- **No weather over the whole world** (every layer, zoomed out): a view of the whole world asked for a grid whose rows
  reached the poles (−90° and 90°, the lattice in `WeatherGrid.Region.around`); `MapLayer.colours` laid the picture's
  rows from `mercY(south)` to `mercY(north)`, infinite at the poles, so every row was NaN and the picture wholly clear.
  Now the picture stops at the map's edge (`MapLayer.southOf`/`northOf`, ±85.05°).
- **Rain at Now** showed only the satellite's disc (or a radar's box); elsewhere nothing.
- **The base map's tiles** waited behind the pictures seen: all 13 frames were loaded at once, and OkHttp's 64 requests
  were taken by them (the dark band in the first "before" picture). Now only the frame shown and the next two load, and
  the dispatcher allows 128 (16 a host).
- **A world grid could wait for ever**: `GridBudget.take` waited for a minute's share that a grid of more points than
  a minute allows never gets. Now such a grid is refused, and the world's grid is 12° apart (465 points, under 540).
- **Pictures took five seconds to paint** on the emulator: the colour of each pixel was read from a list of boxed
  pairs, and the blur called a lambda per pixel. Now plain arrays: 5.1 s → 0.14 s for a world picture.

What changed:
- **Temperature, wind and rain** come from MET Norway's world forecast tiles (`tiles.yr.no`, `WorldTiles`): numbers
  coded as colours, redrawn on the phone in the map's colours (`MapTileLooks.worldPixels`). The whole world at every
  zoom, only what is on screen fetched, no Open-Meteo calls. Terms: client.yr-maps.met.no/termsofservice (no
  registration, CC BY 4.0, `User-Agent: Minhad/<version> minhad.app@gmail.com`, under 80 requests a second). The
  service calls itself beta: its address is one constant (`WorldTiles.BASE`), and if its list or its tiles are refused
  these layers are drawn from Open-Meteo's grid as before.
- **Clouds, dust and air** (forecast) are drawn from a grid of the whole world (`Region.world()`, asked once with the
  air's fields and kept six hours), widened round the Earth (`WeatherGrid.widened`), with the view's finer grid laid
  over it close in.
- **Rain seen** keeps its source; around the satellite's disc (or the radar's box) the world forecast's rain is drawn,
  masked where the rain seen is, and the card says "forecast elsewhere".
- **Controls**: close and the six layers side by side in one glass bar (a sign and a short name each, one touch, a
  white pill that springs to the layer chosen); back to the place above the card's end; the card's credits one line
  ("Sources", which opens them all in the card). Arabic mirrors all of it.
- **Loading**: the last picture stays until the new one is in, then the two cross-fade (`MapCanvas`, on MapLibre's
  render thread); while the weather comes a soft band of light sweeps across the map, the chosen layer's pill shimmers,
  and a capsule under the layers says so, or says "No connection" or "The weather service is busy". Nothing moves when
  the phone's animations are off.
- The city's name no longer lies under the place's dot (an unseen symbol over it, placed first).

Tests: `MapControlsTouchTest` (one touch per layer, English and Arabic; the loading's sweep and capsule; the sources),
`MapGridViewTest.everyLayerCoversTheWholeWorldZoomedOut` (no clear pixel on any layer, the old pole lattice kept as a
case), `MapWorldTilesTest` and `WorldTilesParseTest` (reading the tiles, the rain kept apart, the list of hours, the
User-Agent).

Panning (measured after the first round 15 commit: slower than before). The bench build (R8, as users get it, plus the
test hooks) of origin/main with the hook (e89776b5) against this branch, on emulator-5560, in the order before, after,
after, before, each pan six 250 ms swipes (`dumpsys gfxinfo framestats`, `tools/devicetest/framestats.py`):
- Found and fixed: the screen collected `MapTileLooks.net` whole, which changes as every tile is asked for and answered,
  so the whole screen was composed again twice per tile while the map moved. It now collects only the failure and
  whether the pictures seen are on their way. Each tile's decoding, redrawing and encoding runs at background priority.
  The glass surfaces (the layers' bar, the card, the buttons) are kept as offscreen pictures.
- After these, the main thread and the render thread are as before while panning (main p99 6–22 ms against 21 ms,
  render p50 14–15 against 14–16 ms), but a close-in pan on the temperature still totals about 9 ms more per frame at
  the median (34 against 25 ms) and draws half the frames: the map itself (MapLibre, on its own thread, on the
  emulator's software GPU) draws and fetches the forecast's tiles as it moves, where before it drew one picture. Not
  yet fixed: drawing the world forecast as one picture (as the grids are) would remove it, at the cost of detail close in.

## Round 16 (11 December 2026): panning close in, back to before round 15

Measured on the bench build (R8, as users get it, plus the test hooks) on emulator-5560, origin/main (b648b7af)
against this branch, in the order main, branch, branch, main; six 250 ms swipes per pan, `dumpsys gfxinfo framestats`.

- **The cause**: the ten frames of the rain seen by satellite are raster layers kept at no opacity under every layer.
  At no opacity a layer is still "visible" to MapLibre, which loads (and has redrawn, `MapTileLooks.Redraw`) its tiles
  wherever the map moves. Found with the test hook's `dump` and `hide` (layers listed; layers turned off by name while
  panning): turning those ten off alone took a close-in pan from about 50 frames to about 104 and its median frame from
  29–34 ms to 23.5 ms; turning off the forecast's own picture as well changed nothing more.
- **The fix**: `MapCanvas` turns a layer off (visibility none) once it has faded out, and on before it fades in; the
  pictures seen are added off. Close-in pan on the temperature: median frame 25.3–25.6 ms against 31.0–31.8 ms on main
  (before round 15, e89776b5: about 25 ms), 98–120 frames against 49–50; zoomed out 19.1–21.6 against 34.8–36.1 ms.
- **The forecast's tiles as one picture** (`TileStitch`): the view and a tile around it, at the zoom's own level of
  detail, made again only when the map comes to rest beyond it; while the map moves it is one picture and nothing is
  asked for. On its own (before the fix above) it did not change the close-in pan (34–35 against 30–32 ms on main); it
  is kept because the map then asks nothing while it moves (fewer requests to MET Norway) and its tiles are kept,
  recoloured, for the next picture. Beyond the tile to spare, a fast pan shows the map without the forecast until it
  comes to rest. While Play runs, each new hour shows "Loading the weather…" while its tiles come.
- Test: `TileStitchTest` (the tiles chosen cover the view with a tile to spare, at the map's detail, within the
  picture's limit, round the Earth when wider; a pan within the spare tile needs no new picture).
