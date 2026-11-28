# 0.27: the home sky's path, the Medium sea, rain, dunes and green hills (notes of the sky helper, 28 November 2026)

The owner's notes of 28 November 2026 on his Samsung phone, item by item: what caused it, what was changed, how it was
checked, what remains. **Everything here was seen in software only**: the design benches (`tools/sky3d` for High,
`tools/skybench` for Medium, headless Chromium with SwiftShader) and Robolectric renders. Nothing was run on a phone or
an emulator. The sheets are in the session's scratchpad (`sky027/`): `medium_before.jpg` / `medium_after.jpg` (every
scenery at Medium, dawn, noon, sunset, night, Dubai 4 November), `high_before.jpg` / `high_after.jpg` (the same at High),
`ocean_before_after_high.jpg`, `medium_rain_ba.jpg`, `sun_path_on_off.jpg`, `cards_after.jpg`.

## 1. Medium sea: the waves did not move

**Cause.** Medium's Ocean is one of the owner's paintings (0.22): seven still pictures, cross-faded by the light. Its
waves were painted into them; nothing moved them, and `PaintedLandLayer` was drawn again only when the light changed.

**Fix.** The painting's sea is repainted from its own colours, without its waves (`tools/medium/ocean.py`: for each line
of the sea, the lines that run to its vanishing point, the painting's median colour along it without its foam, a running
median across lines to take out the old crests, and the short light strokes of its open water; the far band at the
horizon is kept as painted, with the Sun's and the moon's glitter). The waves are drawn over it on the phone,
`PaintedSea.kt`: in the painting's manner (flat colours, sharp shapes, no gradients) and in its colours in each light
(foam, the turquoise face of a breaking wave, the shade under a crest, the wet sand: taken from the painting by the
script, in `meta.json` "sea"). A wave comes in from the far band as a swell line with flecks of foam, steepens into a
turquoise face under a white crest, breaks into white water that thins out with foam flecks behind it, runs up the wet
sand as a thin sheet with a foam edge and slides back, leaving a faint line. One every 7 s (as High's sea), four alive at
a time, none the same along the beach. The clock ticks about 30 times a second while the Ocean is on screen at Medium
(`seaSeconds` in `LivingSky`), and not at all with animations off. The bench draws the same (`tools/skybench/sea.js`).

**Evidence.** Bench frames 2 s apart (`ocean_waves1.jpg`; the crests move in and break, the run-up comes and goes).
**Remains.** Seen only as still frames; the motion, its speed and smoothness, and the cost per frame on a phone are not
measured (each frame: four waves, a few paths of about 90 points and two batches of lines).

## 2. Medium sea: the same camera as High

**Cause.** The painting looked along the beach to the left (its shoreline's vanishing point 0.84 of the width left of
the middle, the sand on the left and in front); High's Ocean looks out to sea with the beach on the right (vanishing point
0.72 of the width right of the middle, `land.json` "shore").

**Fix.** The painting seen in a mirror is High's view: its vanishing point 0.86 of the width right of the middle (High
0.72), its water's edge 52 dp under the horizon in the middle of a 412 dp screen (High 56 dp), the horizon on the same row.
So each light is the mirror image of the painting, the morning's and the evening's lights swapped (the low Sun on the left
is the mirror of the low Sun on the right); nothing of the beach is redrawn. The originals are kept in
`tools/medium/ocean_src` (the pictures as packed in 0.22) so the script can be run again. The Settings card for the
Ocean was made again (`tools/skybench/cards.py`, now with the waves and `crop ocean meadow dunes`).

**Evidence.** `ocean_before_after_high.jpg`: Medium before, Medium after, High, at dawn, noon, sunset and night.
**Remains.** The vanishing points differ by 0.14 of the width and the beach is a little wider in the painting than in
High; a warp could close that, at the cost of stretching the painting. Not done.

## 3. Medium rain looked weird

**Cause.** `RainLayer` (0.9.9) drew one flat 10 % grey veil over everything and 260 streaks of one kind, one slant and
one speed, as bright over the sky (and over the countdown) as over the land: rain pasted on the picture.

**Fix.** `RainPainter` (CloudLayer.kt), as rain is seen in a photograph and as High draws it (scene.frag): a veil the
colour of the light at the horizon, greyed, strongest at the horizon (the far land fades into it) and less towards the
eye; drops at three distances (240 short fine ones far off, 90 middling, 20 long soft ones close), each a faint full
streak with a brighter middle (the blur of one exposure), slanting together with a wind that gusts slowly, and only one
in three drawn against the bright sky, where rain is hardly seen. Plain colours, lines in batches (`drawLines`). The bench
has the same (`clouds.js` `rain`; the old one as `rainOld`, `cfg.oldRain`).

**Evidence.** `medium_rain_ba.jpg` (before / after, green hills, Ocean, Pacific Northwest, dunes, under an overcast).
**Remains.** Not compared with the phone; no photographs were fetched for this (I judged against the High renderer's
rain and what rain looks like in photographs generally). The veil is a screen-space gradient, so near trees standing over
the horizon are hazed a little as if they were far.

## 4. Medium dunes: the path did not set on the exact horizon

**Cause.** The layered dunes (`LandProfile` DUNES) had their farthest layer up to 13 dp over the true horizon and the
next up to 4 dp, all across: the path's ends (on the true horizon) sat inside the dunes.

**Fix.** A far plain on the true horizon and no dune over it, whatever the header's depth (`LandProfile.neverOverHorizon`:
each layer's base at least its height under the horizon; the far layer 1.5 dp, flat). The same in the Canvas fallback
and the bench. As High's dunes, whose far land was removed at the owner's word in 0.20.

**Evidence.** `medium_after.jpg` row "dunes", `work/zoom_meadow_dunes.png`; `LandProfileTest` passes.
**Remains.** The dunes look a little lower than before (the far crests are gone). The widget's land uses the same profile
(the widgets' helper may want to look).

## 5. Maghrib → Isha too close (the Simple path)

**Cause.** Under the horizon `SimpleArch` drew a fixed shallow dip whose depth grew with the distance across from sunset
to the screen's edge: Isha sat 6 dp under Maghrib in Dubai in November, where the Sun is 17° down and the arch is 81 dp for
a 45° noon Sun. Not the Sun's depth at all.

**Fix.** Under the horizon the path goes as deep as the Sun really is: its apparent depression (SPA, `scene.elevationAt`,
measured from where the Sun is at the Shuruq/Maghrib mark) on the arch's own vertical scale `kArch` (the arch's height
for the noon Sun's apparent elevation). So the drop from Maghrib to Isha stands to the arch as the Sun's depth at Isha to
its height at noon. Across, Fajr and Isha stay at their real azimuths on the arch's fixed scale (at least 3 % of the width
outside sunrise and sunset). Only where Fajr or Isha would not fit 62 % of the room under the horizon on that scale is the
night's scale smaller (`kNight`, the same for morning and evening): London on 21 December (noon 15°, Isha 17° down) gets
half the arch's scale. Beyond Fajr and Isha the night goes on down softly (never deeper than 88 % of the room) to the
screen's edges. No offsets; prayer times untouched.

**Evidence.** `SunPathNightTest` (new), against the SPA engine minute by minute (`SunPath.elevation`, not the scene's
samples), Dubai Nov/Jun/Dec, Makkah Jun/Jan, London Jun/Dec, two screen sizes: depth = kNight × depression within
0.35 dp every minute from Maghrib to Isha and from Fajr to Shuruq; Maghrib→Isha drop / arch height = depression at Isha
/ noon apparent elevation within 1 %; deep night monotone to solar midnight. At 412 dp (arch 81 dp): Dubai 18 Nov
Maghrib→Isha 30 dp down (was 6), Dubai 21 Jun 16 dp (noon 88°), Makkah 15 Jan 29 dp, London 21 Jun 16 dp (Isha 12° by
the high-latitude rule), London 21 Dec 44 dp at half scale.
**Remains.** The arch itself is still a fixed shape (the owner's "the shape should not change"): its height is not the
noon elevation on any common scale with the width, only the night is tied to the arch's own height.

## 6. Green hills (Medium and High): the path covered by the terrain

**Cause.** The hills close the horizon all across: their crest stood 21 to 33 dp (High) and 37 to 56 dp (Medium) over the
true horizon, where the path rose and set. Its ends and the lower part of the arch were inside the hills.

**Fix.** The path's ends stand on the horizon that is seen: `SkyScene.rim` (set by `LivingSky` for the level drawn:
`HorizonRim.MEADOW_HIGH` / `MEADOW_MEDIUM`), the crest's height over the true horizon at 41 steps across, smoothed over
4 % of the width, from the sceneries' own skylines (`tools/medium/rim.py`; `HorizonRimTest` recomputes them from the
files). The arch runs from those ends to the same top. At Medium the painting is also set 0.04 of the width lower
(`PaintedLand.dropOf`: "as if the eye stood a little higher"; the reservoir still shows whole), so its crest stands where
High's does and the arch keeps 45 to 55 dp of its 81 (High 49 to 52). No other scenery has a rim: the sea, the lakes, the
fjord and the desert floor show the true horizon where the Sun rises and sets. The path's day and night parts are now
told apart by the time, not clipped at the horizon line (`LivingSky` layer 4b and both benches), so an arch ending over
the horizon is drawn whole. Also fixed on the way: at Medium the Sun's ring was asked of the 0.9 land's ridges, not of the
painting's own skyline.

**Evidence.** `HorizonRimTest` (the ends on the crest, the half-sine shape from the line between them, Dubai and London,
three dates, both levels); `high_after.jpg` and `medium_after.jpg` rows "meadow"; every other scenery at both levels
unchanged above the horizon.
**Remains.** The arch is lower over the hills than over the other sceneries, and its two ends can differ by up to 15 dp
(the crest is not level). TodayScreen's drag and opening build `SkyGeometry` from the scene without the rim: the drag
only uses x (unchanged by the rim); the opening's light point can be up to the rim's height off for the first second.

## 7. The "Real sky" Sun path option removed

The choice is gone from Settings → Home screen, and so is the real path's code (`SkyGeometry`'s equal-angle picture, its
Hermite night, `SunPanorama`'s bounds, the benches' "real" mode). `SunPanorama` stays: the one path takes from it where
the Sun rises and sets, Fajr's and Isha's azimuths, the Sun's direction and the part of the day under the horizon.
`SunPathRealTest` was removed with the code it tested; `LivingSkyTest` and `SunMarkTest` now check the one path (the same
rules: same over every scenery, symmetric in time, marks where the Sun is). The stored `sun_path` key is no longer read.
**Shim** (because `TodayScreen.kt` and `WidgetSky.kt` belong to other helpers): `SunPathMode` and `AppSettings.sunPath`
(always SIMPLE) and `SkyScene.realPath` (ignored) are kept, deprecated. The last commit on this branch removes them and
the two lines that still pass them (TodayScreen 458/463, WidgetSky 52): take it after merging the others, or drop it.

## 8. The "Countdown" option removed

It was "Time since each prayer" (for 30 minutes after a prayer begins the countdown shows the time since it, the "+"
period): `AppSettings.elapsedAfterPrayer`, default on. The switch is gone from the Home screen page and from Settings'
search; the stored key is no longer read, so it is always the default (on). The widgets keep their own choice (`AfterAdhan`);
`WidgetsChangeTest` now turns the "+" period off with the widget's own option and expects what the widget then shows.

## 9. (Added by the lead) A switch for the Sun's path

Settings → Home screen, under the graphics level: "Sun's path", on by default (`AppSettings.sunPathShown`, its own key
`sun_path_shown`, which earlier versions do not read). Off: no path, no prayer marks on it, no ring for a hidden Sun; the
Sun itself, the sky, the scenery, the birds and the countdown stay. Dragging the sky still works the same way: the finger
moves the Sun along the same, now unseen, path and still catches at each prayer with a tick (`SkyGeometry.dragX` does not
depend on drawing). `LivingSky` reads the setting itself (from the settings repository; a `pathShown` parameter overrides
it), so `TodayScreen` needs nothing new. Tests: `SceneryScreenTest` (on by default, turned off and kept),
`SunPathSwitchTest` (Robolectric, Medium Canvas and Low: off changes only pixels within 14 dp of the path and its marks;
`build/design/sun_path_on|off_*.png`); bench: `sun_path_on_off.jpg`.

## Emulator runs to do after the push

- `real-sky.yml`, tier **MEDIUM**, sceneries **ocean**, **meadow**, **dunes**, moments dawn / noon / sunset / night:
  the Ocean looks out to sea with the beach on the right and waves on it (two stills a few seconds apart should differ);
  the green hills' path ends on the crest; the dunes' path ends on a level horizon; Fajr and Isha marks well under
  Shuruq and Maghrib (about 30 dp in November). Check `shader_log.txt` is clean (no AGSL was changed, so it should be).
- `real-sky.yml`, tier **HIGH** (or the default), **meadow** at dawn and sunset: the path's ends on the hills' crest, the
  Sun at Shuruq half behind the crest with its ring.
- `home-sky.yml` (Android 14/15): the Medium land and the dunes' new profile on the GPU shader; a rainy moment if the
  workflow can force weather (the tester's options can).
- On the phone: Medium Ocean for a minute (are the waves smooth, is the phone warm), a rainy day at Medium, and
  Settings → Home screen → Sun's path off and on.
