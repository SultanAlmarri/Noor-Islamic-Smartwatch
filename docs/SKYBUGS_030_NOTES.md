# Three home-screen bugs (0.30, 29 November 2026; a helper on `fix030/skybugs`)

The owner, 29 November 2026, three bugs on the home screen, in his words:

1. "When I interact with it, like scrolling through the day, for some reason the timer shifts to the left."
2. "When I tap the screen, for some reason, the water goes crazy. I don't like that."
3. "There's a bug for the sun. Like when it sets, or when it starts setting or rising, it just disappears, which is
   weird. ... It should be visible all the way down until it fully sets, and from the beginning when it is rising."

What follows is what was found, what was changed and how it was checked. Everything here was checked in software
(Robolectric's native graphics for the medium and low levels, the WebGL design bench for the high level, unit tests); none
of it has been run on a phone.

## 1. The big number slides sideways while the Sun is dragged

**Cause.** While the Sun is dragged, the countdown makes way for the time the Sun stands at ("9:41 AM"), in the same large
type, centred. Its width changed with the time: one hour digit or two (9:59 → 10:00 and 12:59 → 1:00), "AM" and "PM" of
different widths, and in Arabic "ص" more than twice as wide as "م" (1242 against 537 units in Plex). Centred, a wider time
moved its left edge left: dragging from the morning towards noon, the number jumped left at 10:00. The countdown itself has
a second cause, for Arabic-Indic digits: Plex's Western digits are all one width (600 units, tabular), but its
Arabic-Indic digits are not (١ 254 units, ٣ 617), and `tnum` does nothing for them, so with Arabic-Indic digits the
countdown changed width at every tick and slid sideways each second.

**Fix** (`ui/today/TodayScreen.kt`). Every digit now stands in a slot of one width, the widest digit's of its own
numerals (`digitSlot`), in the countdown (`RollingText`) and in the dragged-to time (`SteadyTime`, new). The dragged-to
time's hour is right-aligned in two digit slots and its AM/PM stands in a slot as wide as the wider of the two, so the
colon and the minutes never move; only the digits change. The countdown's size is unchanged (the same fit to the width,
the same maximum).

What it costs, visibly: "9:59 AM" now stands half a digit right of the middle (its hour slot has room for "10"), and
with Arabic-Indic digits the narrow ١ and ٠ stand in slots as wide as ٣, so "١٠:٠٠" is more widely spaced than before
(as any tabular Arabic-Indic face looks). Both are the price of a number that does not move; see the renders.

**Locked by** `HomeSteadyDesignTest` (Robolectric, the real font): the dragged-to time's left and right edges stay within
1 px through twelve moments of a drag from 6:30 to 18:30 across 9:59/10:00, 11:59/12:00 and 12:59/13:00, in English,
English with Arabic-Indic digits, 24-hour, and Arabic; and the countdown's edges stay within 1 px over twelve ticks in
English, English with Arabic-Indic digits and Arabic. Renders: `app/build/design/steady_*`.

## 2. A tap makes the water go wild (high graphics)

**Cause.** A tap on the real sky sends "a breath of wind" through it (`RealSky.gust`): the clouds slide on, the grass
bends. It also raised the water's roughness by up to 0.22 for a few seconds (`RealSkyFrame.fill`: `uWater.x +=
0.22 * gust`). The waves' length follows the roughness (scene.frag, `waterSlope`: `lambda × mix(0.35, 1, uWater.x)`)
while their phase runs on the renderer's clock (`k·x − t·√(g·k)`, t in thousands of seconds), so a change of k of a few
per cent moved every wave by many wavelengths in a fraction of a second: the swell raced, then raced back as the gust
faded. The medium graphics' painted sea has no reaction to touch (checked: no pointer input reaches `PaintedSea`).

**Fix.** The touch no longer reaches the water: `uWater` comes from the weather and the scenery alone
(`RealSkyFrame.water`). The breath of wind still moves the clouds, the grass and the rain. The shader and the bench are
unchanged (the bench never had the gust; `uTouch` is declared in scene.frag and read nowhere).

**Locked by** `SkyTouchTest`: for every scenery, `uWater` is the same with a gust of 0, 0.3, 0.7 and 1 (and the wind
uniform does change, so the test sees the gust); and scene.frag reads no `uTouch`.

**Not fixed, worth knowing.** The same mechanism makes the waves race if the roughness itself changes quickly. It changes
with the weather of the hour over the ocean (`rough` grows with a storm): dragging the Sun quickly through a stormy day
over the ocean may show a little of it. A full cure is a wave clock that integrates the change (a uniform the engine
accumulates); left for later, as it changes the look of every wave.

## 3. The Sun disappears as it begins to set

There were several causes, by level. (The Sun's path has one mode since 0.27, the arch, `SimpleArch`: the "Real sky"
path mode the task named no longer exists.)

**High graphics (the real sky): the land was read mirrored.** The ring that shows the Sun behind the land (0.20) is placed
from the scenery's skyline (`SunLift.skylineY`). It read the skyline reversed, "the picture's first strip is on the right
of the screen", a leftover from when the scene was mirrored; since 0.23 the scene never is, and the renderer draws the
picture as it is (common.glsl, `landUv`). Measured against the pictures themselves (their g.png), the reversed reading was
off by tens of pixels over every scenery with land standing up (the red rock, the forest, the Arctic). So the ring stood
where nothing hid the Sun (over the Arctic at 20° to 30°, a ring was drawn on top of a Sun in open sky) and was missing
where the land did hide it: over the red rock, the Sun went behind Cathedral Rock in the afternoon and simply vanished,
with no ring. The bench had the same reversal. The same reversal put the green hills' path (0.27, `HorizonRim`) on their
crest mirrored at the high graphics. The medium graphics were right (their skyline was reversed twice).

Fix: `SunLift.skylineY` reads the skyline in the picture's order (mirrored only for a mirrored scene, which no longer
exists); `PaintedLandPainter` no longer reverses its copy; `tools/medium/rim.py` and the bench no longer reverse;
`HorizonRim.MEADOW_HIGH` regenerated. `LivingSkyTest.theSkylineGivesTheTopOfTheLand` held the reversed reading as
correct; it now holds the picture's order, and `SunSkylineTest` (new) checks the reading against the land pictures
themselves (mean error under 2 px on a 1000 px screen, every scenery).

**High graphics, the dunes: the last minutes behind a crest of a few pixels.** The far dunes stand 1 to 11 thousandths of
the width over the true horizon (2 to 5 dp). The path ended on the true horizon, so in the last few minutes before Maghrib
(and the first after Shuruq) the crest hid most of the disc and the ring took its place: the Sun seemed to go just as it
began to set. Fix: the dunes get a seen horizon (`HorizonRim.DUNES_HIGH`, made by rim.py from their skyline like the
green hills' in 0.27), so the path's ends stand on the crest; the arch is the same shape, a few dp shorter.

**Medium and low graphics: the disc faded too early.** The Canvas Sun (medium below Android 13, and Robolectric) and the
low graphics' Sun faded with `smoothstep(-2.5, 0.5, elevation)`: from 0.5° up (about three minutes before Maghrib) and
at half strength at the moment of sunset. The GPU sky of the medium graphics (Android 13 and later) had no elevation rule
for the disc at all: only the horizon line cut it, so after Maghrib half a disc stayed on the horizon while the path's
night part went down about two pixels a minute (read from the shader and the arch's scale; not seen). Fix: one rule for the disc at every level, as the real sky has had
since 0.13: whole until the moment of sunset (the true centre at −0.80°, Maghrib being −0.83°: its upper edge on the
horizon), gone at −1.10° (a minute or so later), the same at sunrise the other way (`sunDiscShown`, and the same
`smoothstep(-1.10, -0.80, uSunEl)` in sky_layer.agsl). The glow (halo, rays) keeps a slower fade, whole until −0.5° and
gone at −2.5° (`sunGlowShown`): it lingers a little after the disc, as the light of the air does.

**Everywhere: the next prayer's ring and the passed marks were drawn over the Sun.** The marks layer is drawn over the
Sun at every level. At the arch's ends stand the marks of Shuruq and Maghrib; as the Sun reached Maghrib's mark, the next
prayer's gold ring (5.5 dp, its glow 9 to 12 dp) lay on the disc (7 to 8.5 dp) and the setting Sun read as a ring; at
sunrise the white dot of Shuruq lay on it. And the ring that shows a Sun hidden by land (`sunHidden`) began while three
fifths of the disc still showed over the land. Fix: a mark gives way where the Sun's disc stands on it (it fades out within
9 to 20 dp of the disc's centre, only while the disc is drawn: at night the marks stay), in the app and on the bench; the
hidden-Sun ring begins when the disc's centre is a fifth of its radius over the land (until 0.29 three fifths), still
softly, over a little more than the disc's height.

**The medium graphics' dunes** are drawn from their own ridges (`LandProfile`, not a painting), and stand a few dp over
the horizon where the Sun sets: they hide the lower half of the disc in its last minute or two, as a crest does. Left
as it is.

**Locked by** `SunSetsInSightTest`: the disc is whole for every elevation from 30° down to −0.8° and gone at −1.1°, with no
jump between; over the dunes and the green hills (high graphics), in Dubai and London at the equinox, the solstices and
4 November, rising and setting, at 2°, 1° and 0.3° the disc's centre is at most a third of its radius under the land's top, and at
−0.4° and −0.8° part of the disc is still over the land. `HorizonRimTest` recomputes `DUNES_HIGH` and `MEADOW_HIGH` from
the pictures' skylines (now in their order) and checks the ends stand on them.

**Not changed: the Sun behind tall land.** The forest's firs, the red rock and its trees, and the Arctic's peaks stand a
third of the arch's height and more over the true horizon where the Sun sets (pnw up to 0.4 of the screen's width at the
high graphics). The path's ends were tried on them on the bench (every scenery given a seen horizon): the arch was
flattened to less than half its height, and the Sun still went behind the trees and the peaks. Rejected. There the Sun
goes behind the land before it sets, as in real life (the owner's choice, 18 November 2026), and the ring, now in the
right place, shows where it is. If the owner wants the Sun seen to the horizon there too, it is his decision how: another
viewpoint for those sceneries, or the Sun drawn in front of the land (against the rule that the land hides it).

## What was tested, and how

- Unit tests (JVM): `SkyTouchTest`, `SunSkylineTest`, `SunSetsInSightTest`, `HorizonRimTest`, `LivingSkyTest`,
  `SkyShaderSizeTest`, `SkyShaderCompileTest` (the AGSL change compiles in Robolectric's SkSL; it adds one smoothstep).
- Robolectric renders (software, the Canvas renderer, not a phone's GPU): `HomeSteadyDesignTest`
  (`app/build/design/steady_*`) and `TodaySunsetDesignTest` (`app/build/design/sunset_*`: every scenery at the medium
  and the low graphics in Dubai, the medium in London, at 6°, 2°, 1°, 0.2°, −0.4° and at sunset in the evening, at sunrise,
  0.2° and 2° in the morning).
- The design bench (WebGL, the same shader files, headless Chromium with SwiftShader), in the worktree's
  `tools/sky3d/out/` (git-ignored): `skybugs_high_before_*.jpg` (whole screens, before), `skybugs_high_after_*.jpg`
  (after the skyline and dunes fixes, before the marks' and the ring's changes), `skybugs_high_sunset_before.jpg` / `skybugs_high_sunset_after.jpg` and
  `skybugs_high_sunrise_after.jpg` (crops round the Sun at 8°, 2°, 1°, 0.3°, −0.4°, sunset; after = everything in this
  change), `skybugs_high_afternoon_before_top_after_bottom.jpg` (the Sun behind Cathedral Rock and in the Arctic's open sky,
  40° to 12°: before, no ring behind the rock and a ring over a Sun in open sky; after, the reverse).
- The full `:app:testDebugUnitTest` (112 classes, 217 tests, all passed, 29 November 2026) and `:app:assembleRelease`
  (built) on this branch.

Not tested: anything on a phone or an emulator. The medium graphics' GPU sky (Android 13 and later) cannot be drawn in
Robolectric: its disc change was compiled, not seen. The high graphics were seen only on the bench.
