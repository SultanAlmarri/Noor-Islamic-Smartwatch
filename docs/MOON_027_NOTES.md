# 0.27: the true Moon at every level, and the Moon page (notes of the Moon helper, 28 November 2026)

The owner, 28 November 2026: "in the low, medium, and high settings, I want the moon to be astronomically accurate, even
in its position in the sky and its face and its phase and everything. It should be 100% accurate." And: "maybe add a
feature for the moon. Like if I click the moon on the home sky, it would open up a new tab and give me more information
and cool astronomy stuff. Make it very high quality."

**What was seen and how.** The ephemeris is checked against JPL's DE421 (below). The drawing is checked by unit tests on
the drawn pixels and by software renders (Robolectric for Low and Medium's Canvas form; the WebGL design bench for High's
shader). Nothing here was run on a phone or an emulator.

## What was wrong (until 0.26)

The Moon was not computed at all. At every level it "rode the Sun's own path, as far behind it as it is old": its place
was the Sun's place on the arch at (now − Hijri day / 29.53 of a day), its phase came from the day of the Hijri month,
its lit side was turned towards where the Sun was drawn, and High's face was always drawn north up, longitude 0 in the
middle.

The moments of the renders below, what 0.26 drew next to the true Moon (`MoonPlacementTest.beforeAndAfter` prints this;
0.26's figures recomputed with its own formula, the true ones from the tested ephemeris):

| Moment (2026) | 0.26 drew | The true Moon |
|---|---|---|
| Dubai, 11 Dec 18:05 (Hijri day 2) | 6.8° up, azimuth 241°, 4% lit | 14.0° up, azimuth 232°, 5.5% lit |
| Dubai, 23 Dec 18:25 (day 14), full Moon rising | 4.4° up, azimuth 118° | 18.0° up, azimuth 68° (50° further north) |
| Dubai, 31 Dec 06:35 (day 22), last quarter | 40.5° up, 52% lit | 55.2° up, 46.7% lit |
| London, 11 Dec 16:50 (day 2) | 0.9° up: not drawn (under 2°) | 4.3° up, 6.1% lit |
| London, 23 Dec 16:40 (day 14), full Moon rising | 20.8° under the horizon: not drawn | 12.3° up |
| London, 31 Dec 07:35 (day 22) | 10.7° up, 52% lit | 25.1° up, 44.6% lit |

- **Place**: the old Moon's height was the Sun's height some hours earlier and its bearing the Sun's; the Moon's own
  declination (up to 28.6° from the equator, against the Sun's 23.4°) and its 5° off the ecliptic were never there.
- **Phase**: from the whole Hijri day (and the calendar can be a day off the sky).
- **Tilt**: the lit side was turned towards the drawn Sun on a stylised arch. The truth depends on how steeply the
  ecliptic stands over the horizon: the second evening after the new moon of 9 December 2026 the young crescent's
  bright limb is 222° from the zenith at Dubai and 250° at London (leaning to the lower right); in March, when the
  evening ecliptic stands upright, Dubai's young crescent lies on its back (MoonPlacementTest).
- **Face**: High drew the map north up whatever the place and hour; the Moon's axis as seen turns through the night
  with the parallactic angle (at the six moments above it is 301°, 68°, 17°, 328°, 36° and 8° from the zenith). Low
  and Medium drew no face at all (Medium's shader had made-up noise for seas).

## What is computed now (core/prayer, `astro/Moon.kt`)

- **Position**: Meeus, Astronomical Algorithms, chapter 47 (ELP-2000/82 truncated to its 60 + 60 largest terms;
  `MoonTables.kt`), nutation, obliquity and the Sun from SPA (the prayer engine's own Sun, `SolarPosition`); the
  topocentric place from the observer's position on the Earth's ellipsoid (parallax is up to 1°); refraction by
  Saemundsson's formula (Meeus 16.4, 10 °C, 1010 mbar).
- **Phase**: the illuminated fraction from the true Sun–Moon–observer angle (vectors), not the day of the month.
- **Bright limb**: the direction from the Moon's centre to the Sun along the sky, measured from the zenith as the person
  sees it (counter-clockwise), from vectors in the place's own frame; the classical form (Meeus 48.5 χ minus the
  parallactic angle q of Meeus 14.1) is computed too and agrees to 0.00001° (MoonTest).
- **Axis and face**: Meeus 53, with Eckhardt's physical libration: the Moon's pole at I + ρ from the ecliptic, node at
  Ω + Δψ + σ/sin I, the prime meridian set so the Earth's centre is at the total libration; then, from the person's own
  direction, the topocentric libration (the point of the Moon at the middle of the disc) and the pole's angle on the sky.
- **Moonrise and moonset**: the moment the upper limb stands on the true horizon with 34′ of refraction (the almanacs'
  definition), found on the ephemeris to a fifth of a second. **New and full Moon (and the quarters)**: the moments the
  apparent geocentric ecliptic longitudes differ by 0°, 90°, 180°, 270°, found on the ephemeris.

### Checked against an independent reference

`tools/moon/moon_reference.py` (Skyfield 1.55 with JPL's DE421 from the skyfield-data package, and NAIF's lunar
orientation kernels `moon_pa_de421_1900-2050.bpc` and `moon_080317.tf`, frame MOON_ME_DE421) wrote
`core/prayer/src/test/resources/moon/`: 1,000 moments (Dubai, Makkah, London, Reykjavik, Sydney; 200 moments through
2026 into 2027, every hour of the day and every phase), all 3,353 moonrises and moonsets of 2026 at the five places, and
the 103 principal phases from December 2025 to December 2027. `MoonTest` compares; the worst differences found, and the
tolerances the test now holds:

| Quantity | Worst difference vs DE421 | Test tolerance |
|---|---|---|
| Place on the sky (topocentric, airless) | 0.0024° | 0.01° |
| Apparent altitude (refraction, above 0.5°) | 0.0028° | 0.01° |
| Distance (observer to centre) | 43 km (0.012%) | 60 km |
| Illuminated fraction | 0.001% | 0.05% |
| Bright limb's angle from the zenith (phase angle 3°..177°) | 0.031° | 0.25° |
| Axis's angle from the zenith | 0.020° | 0.25° |
| Libration (longitude, latitude) | 0.027° | 0.1° |
| Moonrise, moonset (3,353 events, none missed or extra) | 2.7 s | 15 s |
| New, first quarter, full, last quarter (103) | 13.3 s | 30 s |

The reference script itself had one error, found by the test and fixed before the tables were kept: Skyfield's
`rotation_at` for a place gives the axes north, east, up (a left-handed set), which mirrored its angles; the script now
checks its frame against `altaz()` and stops if they disagree.

## Where it is drawn: the Sun's own map (`ui/today/MoonSky.kt`, `MoonMap`)

The home screen is not a lens picture of the sky: the Sun is drawn on a fixed arch (`SimpleArch`) whose ends are the
real sunrise and sunset azimuths on a fixed scale (135° to half the width), whose top is the noon Sun at the arch's top,
evenly in time in between. The Moon is put on the same terms, a map of the whole sky made so that:

- a point where the Sun is at a moment of the day is drawn exactly where the Sun is drawn then (within 0.24 px, tested
  all day at Dubai in November and June, London in June and December, Reykjavik, Sydney; in the tropics' summer, see
  below);
- across: the arch's own time warp inside the azimuths the Sun crosses that day, the fixed scale outside them; up: the
  apparent height of the upper limb (the Sun's path measures the Sun so), on the arch's own scale up to the noon Sun's
  height, then the same scale while it fits and evenly squeezed above so the zenith stays on the screen (at 30% of the
  arch top's height: behind the upper text at most, never under the status bar), and bent along the Sun's day by the
  difference between the arch and the Sun's real height there (fully at the Sun's height, less above and below it, none
  on the horizon or at the zenith);
- monotone both ways and without jumps (tested): what is higher in the sky is higher on the screen, what is to the left
  is to the left; the horizon is the seen horizon (`rimAt`) as for the Sun.

So the Moon after sunset stands low over the place the Sun went down, by its true height and bearing; the full Moon
rises opposite the setting Sun; the Moon at midnight stands as high as it really is, relative to the arch. Distances
are not kept (no flat picture can keep them along a stylised arch). Below the horizon it is not drawn; behind the
land in front of it it is hidden by the land, which is drawn over it at every level, as the Sun is. Beyond 135° of the
noon Sun's bearing it is behind the person and off the screen.

**Approximated, and why.** (1) In the tropics' summer (Makkah in June: the noon Sun north of the zenith) the Sun's
azimuth turns back for hours after sunrise while the arch moves it on; no map that keeps the order of bearings can
follow the drawn Sun there: the stretch where the bearing turns back is found (pooling adjacent violators, the closest
one-way run to the Sun's bearings) and crossed evenly, at a bounded slope. Makkah, 21 June: the Sun's bearing runs
against the arch for about five hours after sunrise and before sunset, and the Sun is on the map (within 1.5 px) for 18
of the 224 samples of its day, around noon. That day the arch itself moves the Sun the wrong way across the sky in the
morning; the Moon is placed by its true bearing. (2) In a polar day the
arch draws the midnight Sun on the horizon while it stands a few degrees up; the map keeps the horizon. (3) The disc is
drawn larger than life: 10 dp at Low and Medium (about twelve times its true size on the arch's scale at Dubai), 0.0135
rad at High (as before; the owner approved those sizes), scaled by its true apparent size against the mean (0.93 at
apogee to 1.08 at perigee, seen from the place). (4) The tilt and the face are drawn as the person sees them in the real
sky; on the stylised map the drawn Sun may stand a little off the direction of the lit side.

## How it is drawn at each level

- **Low** (`SimpleSky.kt`) and **Medium's Canvas form** (`LivingSky.kt`, below Android 13): `MoonDisc` paints the disc
  into a small picture: the lit part by the true light direction (phase angle, bright limb), shaded as lunar soil is
  (Lommel–Seeliger: the full Moon evenly bright to its edge), NASA's LRO map (the same `assets/sky2/night/moon.jpg` High
  draws) turned by the axis and the libration, earthshine on the dark part at night, reddened and dimmed near the
  horizon; made again only when it would look different (`MoonPainter`).
- **Medium on the GPU** (Android 13+): the AGSL sky (`sky_layer.agsl`) no longer draws its procedural disc (its
  `uMoonLight` uniform is gone; the program is smaller); the same `MoonDisc` is drawn over the GPU sky, under the clouds
  and the land. The shader keeps the Moon's glow and moonlight from the Moon's true place.
- **High** (`scene.frag`): the disc's face is turned by three new uniforms `uMoonF0..2` (rows from the disc to the
  Moon's axes; `uMoonF0.w` its size against the mean), set by `RealSkyFrame.fill` and by the bench (`tools/sky3d/bench.js`,
  which also takes `P.moon` with the app's numbers). Its place and lit side come from `SkyLook` as before, now true.
- Moonlight on land, sea and clouds at night (all levels) follows the true Moon (place and lit fraction).

## The Moon page (`ui/moon/MoonScreen.kt`)

A tap on the Moon in the home sky (at every level, while it is up: within 30 dp of its drawn centre, lifted without
moving; the down is never consumed, so the sky's drag and the page's scroll are untouched, and a drag that starts on the
Moon moves the Sun) opens the page: the Moon large, as it looks now from the place (the same `MoonDisc`, up is the
zenith), its phase name and lit share, then: where it is in the sky, its distance and apparent size, its age since the
new moon, today's moonrise and moonset, the next new and full Moons, and the Hijri month as the app's calendar has it.
Every figure is `MoonReport` (core), from the tested ephemeris. Nothing about sighting the crescent or the start of a
month. A phase's name: the principal phases within half a day of their moment (6.1° of elongation), the others between.

## Tests

- `core: MoonTest` (4): position, phase, limb, axis, face against DE421; moonrises and moonsets; phases; the young
  crescent lies on its back at Makkah.
- `app: MoonPlacementTest` (4): the map against the Sun's path, monotone, horizon and zenith; hidden under the horizon;
  the drawn lit side's direction and share measured on `MoonDisc`'s pixels; the face turned by the axis (Mare Crisium
  where it belongs); the crescent on its back at Dubai and leaning at London.
- `app: MoonDesignTest`, `MoonPageDesignTest`: renders (build/design/moon_*, moonpage_*), and the tap: a tap opens the
  page, a drag and a tap elsewhere do not.

## The renders (software)

Low and Medium (its Canvas form) at Dubai and London: the young crescent on 11 December 2026 in the evening, the full
Moon rising on 23 December, the last quarter on the morning of 31 December (`MoonDesignTest`); High in the design bench
with the very numbers the app computed for those moments (`moon_looks.json`, `P.moon`). Looked at, zoomed: the crescent
lit at its lower right at Dubai (bright limb 217° from the zenith) and on its right at London (244°); the full Moons low
in the east-north-east, their faces turned differently (axis 68° at Dubai, 36° at London); the last quarters lit on the
left (108°, 98°), high in the south. At Medium the London full Moon rising (12° up) is behind the forest's trees and the
London crescent (4°) behind the hills, as they would be. A high Moon (Dubai's last quarter, 55° up; London's, 25° above
a 15° noon Sun) stands above the arch's top, behind the upper text. The Moon page's moonrise and moonset for Dubai on 11
December (8:49 and 19:25) are DE421's (08:49:18, 19:25:16).

## Not done, and what to run

- Not run on a phone or an emulator. Worth running: `real-sky.yml` (High) and `home-sky.yml` (Medium's AGSL sky on
  Android 14 and 15) at a night with the Moon up, to see the face turned and the new Medium disc over the GPU sky.
- The widgets still draw a plain disc at the true place (they read `SkyLook`), without phase or face.
- Medium's Ocean painting (`assets/medium/ocean/night.webp`) has a moon glade painted at a fixed place on the far water
  (about three quarters of the way across); it is the owner's painting and was left as it is.

## The design review's findings, and what was changed (28 November 2026, later)

An independent "would Apple ship this?" review of the 0.27 renders. Seen in software renders only (Robolectric), as above.

- **The Moon page's black disc.** The Moon stood on a round window of night: a heavy black disc on the light page, a dark
  ring on the dark one. Now it floats on the page. On the dark page as at night (its dark part faintly in earthshine, a
  little of its light in the air round it); on the light page as by day (the dark part is the page, the lit soil in its
  own greys, `exposure` 0.62, with a soft shade of the page's ink round the lit edge, outside the disc only). Found on the
  way: the page's picture was never made again once made (`produceState` keeps its first value across new keys), so an
  open page kept the Moon of the moment it opened and a theme change kept the other theme's Moon; now it is.
- **The full Moon not drawn at Medium** (London, 23 December 2026, 16:40, 12° up). Two causes. (1) Its visibility came
  to full strength only in full night (`Atmosphere.night`, -14°): with the Sun 7° down it was drawn at two thirds and lost
  in the twilight sky. Now it is whole from the end of civil twilight (`MoonLook.of`; every level and the High sky read
  the same visibility). (2) At Medium it was drawn under the clouds, a picture under a picture: a thin twilight veil whose
  colour is the sky's hid nine tenths of it. Now its disc is drawn over the clouds as it is seen through them
  (`drawMoonOverClouds`: what the clouds let by, read from their own pictures, `SetCloudPainter.coverAt`; at night the
  Moon is far brighter than a cloud, so it shows through one that lets a fifth of it by; by day a sunlit cloud
  outshines it; earthshine does not show through; the cloud round it is lit by it). Its glow stays under the clouds;
  the land is drawn over all of it as before. `MoonSeenTest`: six twilight and night moments at Medium, the Moon drawn and
  not drawn, over the part of its disc the painted land does not cover: the disc must brighten the picture plainly (or,
  behind a storm cloud nothing shows through, its light the cloud round it).
- **The "round discs of cloud texture"** in `sun_path_off_medium.png` (Dubai, 18 November, 15:10). The sharp-edged one is
  the daytime gibbous Moon (24° up) under a cloud that hid 38% of it, its face read as cloud texture: it is now drawn as
  seen through the cloud, by day dimmer than the cloud's opacity says (a sunlit cloud outshines it). The two larger round
  ones are not the Moon's and not a mask in the code: drawn with and without the Moon the picture there is the same; they
  are rounded cumulus heads of that moment's baked low sets (`lo_broken`, `lo_overcast_breaks`), far off and faded into the
  air. Left as baked (changing them means baking the sets again).
- **The Moon behind the countdown.** Its place stays exact; where it stands behind the header's text, the text gets a
  soft dark halo round its letters (`SkyText`), and a tap there opens the Moon page only on the disc itself.
- **Arabic on the page**: the age in Arabic's own number forms ("يومان و١٣ ساعة"), the direction kept on one line, and the
  design test renders the whole page (`moonpage_*_end`).
- **Not the Moon's, done at the same time**: the "Drag the sky to follow the Sun" hint now stands between the path's night
  ends (the Fajr and Isha marks and the Sun's ring on them) where they come down beside it, on two lines if that is
  narrower, and not at all where even two lines do not fit; the opening's newborn star is light before it is a shape
  (soft-edged, glowing, with four rays: `MarkStar.Moment.soft`, `rays`); and the opening's mark, dawn and Earth's edge go
  as the dusk opens, so at 880 ms no ghost of the crescent and no planet curve stand under the scene's land.
