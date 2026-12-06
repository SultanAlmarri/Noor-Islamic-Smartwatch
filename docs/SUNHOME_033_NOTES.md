# The Sun's setting line and a bug hunt of the home screen (0.33, 30 November 2026; a helper on `fix/033-sunhome`)

The owner, 30 November 2026, of 0.32: "when the sun is rising and setting, there has been an improvement, it is visible,
but there's a weird bug where its path seems to be a bit curved just as it rises and sets. I want you to fix that bug."
And for 0.33 as a whole: no visible change but the bugs, the most thorough bug hunt yet.

Nothing here has been run on a phone or an emulator (this session has neither). What was checked, and how, is said for
each item: unit tests on the geometry every level draws with, and software drawings of that geometry.

## 1. The Sun bent as it went down into the horizon, and as it came up

**What he saw.** Since 0.32 the disc leaves the drawn path a few minutes before the true sunset and goes down under the
horizon, its upper edge on it at the true sunset (`SimpleArch.sinkAt`, `SunSink`; docs/HOME_032_NOTES.md section 1). It
went down along a curve.

**Where he sees it** (the lead's reading, which I share): while dragging the Sun through sunset or sunrise. In real time
the disc creeps about 0.3 dp a minute and no one sees a track; in a drag the screen's x is time, and 0.32's sink (the
few minutes the true Sun takes to go down through the drawn disc's height: 7 minutes in Dubai) is 6 px of the path's
travel across on a common phone, a third of the disc's radius. In that room the disc dropped its whole diameter: a hook
at the end of the path, from the arch's 23° to 78° (Dubai), turning 8° to 47° per dp of travel across.

**First attempt, not kept: a straight line at the real Sun's angle.** In this session I first made the last 60% of the
sink one straight line at the real Sun's angle to the horizon (65° in Dubai, 32° to 38° in London), moving the disc a
little across. It is principled but does not answer the complaint: the bend is still made in the same few pixels (Dubai
23° to 63°; near the equator worse than 0.32, the real Sun being nearly upright there). The lead rejected it; its track
is kept in the pictures (gold) for comparison.

**Fix (the lead's rule): the sink is a window in space** (`SimpleArch.sink`, `SunSink`; `tools/skybench/panorama.js`
the same). The same (1 − u)², u even in time and so in x: the disc leaves the path tangent to it, its slope growing
evenly from the path's m to m + 2·depth/W, still going down at the end; its upper edge on the horizon at the true sunset
(and sunrise) exactly, as 0.31 and 0.32 locked; after it, nothing changes. Every level draws its disc at
`SkyGeometry.discY` (the real sky's Sun direction follows it, 0.32), so High, Medium and Low all change. The window W is
the narrowest of:
- 8 reference radii (the real sky's disc, 0.0155 of the width, 6.4 dp on a 411 dp phone) of the path's travel across;
- a sixth of the arch's width (a third of its half: Tromsø's short days);
- the widest that still lets the disc go down at the end by a reference radius in 16 minutes (one pixel of a 3x screen a
  minute), so its last pixel goes under within a minute of the true sunset, never lingering (0.31's last pixels crawled
  for five minutes, the lead's "hidden 6 minutes early" report).

**Where I depart from the brief: W is about 2.5 radii on a common phone, not 5 to 8.** On the 28 dp arch the path's end
comes down only 0.3 to 0.5 px a minute; with W = 6 radii the disc's last pace into the horizon is 0.6 to 0.7 px a minute,
and its last pixel (of a 3x screen) lingers 1.5 to 2 minutes: the lead's own invariant 4 then fails. The third bound is
what holds W there to 2 to 3 radii (40 to 60 minutes of the path's travel); on a tall arch, where the path's end comes
down fast, it does not bind and W is 4 to 8 radii (80 to 130 minutes). Matching the arch's own curvature, or ending along
the faint night line, would want W wider still on the common phone (the night line starts at 22° to 59° under the
horizon, `sun_gently.txt` "night"); the final directions are 45° to 57° on the 28 dp arch, 54° to 73° on the tall one.

**Measured** (`app/build/sun_gently.txt`; turning per dp of travel across, the most along the track; 7 dp disc, level
horizon, setting; rising the same):

| | window | final angle | 0.33 | 0.32 | straight line (first attempt) | the arch's own top |
|---|---|---|---|---|---|---|
| Dubai 29 Nov, 28 dp arch | 2.6 r, 52 min | 53° | 2.7° | 38.6° | 33.6° | 0.4° |
| Dubai 21 Jun, 28 dp | 3.0 r, 45 min | 45° | 2.0° | 26.4° | 27.3° | 0.1° |
| London 21 Dec, 28 dp | 3.1 r, 60 min | 51° | 1.7° | 16.6° | 7.0° | 0.6° |
| Singapore 21 Dec, 28 dp | 2.0 r, 46 min | 56° | 3.9° | 43.1° | 58.2° | 0.4° |
| Sydney 21 Dec, 28 dp | 2.8 r, 42 min | 45° | 2.3° | 30.3° | 23.4° | 0.1° |
| Dubai 29 Nov, tall arch | 5.3 r, 108 min | 69° | 0.7° | 11.5° | 0.7° | 1.9° |
| London 21 Dec, tall | 4.1 r, 78 min | 73° | 1.1° | 3.3° | 1.1° | 3.1° |
| Tromsø 25 Nov, 28 dp (an hour's day) | 0.8 r, 15 min | 79° | 13.2° | 13.2° | 13.2° | 13.7° |

So the hook is 10 to 15 times gentler than 0.32's on a common phone and spread over 40 to 60 minutes of the path; on a
tall arch gentler than the arch's own top. Over the seen horizons of the dunes and the green hills (the High graphics;
the hills also at Medium), which raise the arch's ends and flatten it further, the window is narrower and the turn up to
8.5° a dp (Singapore, the 8.5 dp disc; on Tromsø's shortest days over those horizons up to 12°, the arch itself
there a hump turning 5.5° a dp): the last-pixel bound and the sixth of the arch are what hold it there. On Tromsø's shortest days the whole arch is a narrow hump and every rule is
the same.

**What it costs, seen in the renders (please judge).** Starting the sink 50 minutes early lowers the disc under the path
long before the sunset. On the Low graphics (a pale disc on dark land) that reads well: the disc slips into the land
gradually and a cap of it shows until the last minute. On the Medium graphics over the dunes (Canvas renderer) the disc
itself is a soft orange close to the sky's colour and what reads as "the Sun" is its small white core (3.2 dp): with the
new rule that core goes under the land some 10 minutes before the true sunset (from about −11 minutes only the glow's
cap shows); with 0.32 it stayed over the land until about −3 minutes. That is the look the owner and the lead disliked
in 0.31 ("gone six minutes early"), for a different reason. Options, not taken here: keep the white core's top (not the
7 dp disc's) on the horizon until the true sunset (deepen the window's end, steeper again), or start the window later on
the common arch (more of a hook). The film strips show both rules side by side.

**Locked by** `SunSetsGentlyTest` (new; replaces this session's `SunSetsStraightTest`): every level's disc (the real
sky's, 7 dp, 8.5 dp), over the level horizon and the dunes' and the green hills' seen horizons, on the 28 dp arch and a
tall one, in Dubai, London, Singapore, Sydney, Oslo and Tromsø (two short days before the polar night, January, March),
setting and rising, 864 cases: its upper edge on the horizon at the true moment within half a pixel; one way only; a
minute before the true moment at least one pixel of a 3x screen shows; and nowhere along its track does its direction
turn more than 12° over one dp of travel across, or than the arch's own top does where that is more (Tromsø) — the lock
against any future hook (0.32 broke it in every case on the common phone's arch over the level horizon; the test asserts so). `SunSinksTest`: two of its
time-based assertions rewritten for the new rule, as strictly as the rule allows: "three minutes before, a fifth of the
disc; a minute before, a twentieth" (0.32's quick end) is now "a minute before, a pixel of a 3x screen; three minutes
before, more than twice that"; "an hour and a half away, on the path" is now four hours (on the tall arch the window is
some two hours). `theRule` is unchanged (the rule's shape, (1 − u)², is 0.32's). `SunSmoothTest`, `SunSecondsTest`,
`SunSetsInSightTest` unchanged and passing. A timetable that rounds Maghrib a few seconds before the true sunset (MWL in
London) puts the disc under at Maghrib, as 0.32 did (`SunSinksTest` locks Maghrib); the minute's check then counts from
Maghrib.

**Pictures** (build outputs, not committed): `app/build/design/sun_gently_{dxb,lon}_{28dp,tall}_{set,rise}.png`: the
horizon, the path solid and its night part dotted, the disc every minute (0.33), the centre's track of 0.32 (red), the
straight line (gold) and 0.33 (white), four times larger. `app/build/design/strip_{033,032}_{medium_dunes,low}_{set,rise}.png`:
real home-screen renders (Robolectric, Canvas renderer), Dubai 29 November 2026, every minute from 30 before the true
sunset to 3 after (3 before the true sunrise to 30 after), cropped round where the Sun sets at three times
(`TodaySunsetStripDesignTest`, new).

**Another reading, not changed.** The drawn path itself has a corner where it meets the horizon: the arch comes down at
its own angle (23° in Dubai on a common phone) and its faint night part under the horizon starts off at another (49° in
Dubai in November; 22° to 59° across the cases, `sun_gently.txt` "night"). If "its path seems to be a bit curved" means
that line, it is a change to the path's drawn shape, left to the owner ("the shape should not change").

## 2. The dragged-to time's "ago" was a minute off, and the next minute read "Now"

**Symptom.** While the Sun is dragged, the line under the time says how far it is from now. At 10:00:20, 9:59 read "2
min ago", 9:55 "6 min ago" (a minute too many, for most of every minute), and 10:01 read "Now".

**Cause.** `ScrubReadout` took the time from the clock to the second (`Duration.between(clock, at)`) and wrote it with
the next prayer's rounding (up: right for a time to come, "in 5 min" with 4 min 40 s left), and "Now" for anything
under a whole minute either way.

**Fix.** Minute to minute, as the clocks show both (`scrubOffset`, TodayScreen.kt): the time shown is a whole minute
already. A time to come reads as before; a time gone reads one minute less; the next minute reads "in 1 min".

**Locked by** `ScrubOffsetTest` (new).

## 3. Looked at and found sound

- `HomeSkySweepTest` (new): sixteen places (Tromsø, Longyearbyen, Reykjavik, Murmansk, McMurdo, Ushuaia, Kiritimati,
  Apia, the Chatham Islands, Lord Howe, Kathmandu, Mecca, Quito, London, Santiago, New York): every fifth day of 2026 and
  the days the clocks change with the days either side; two header sizes; every minute of the day and beyond its ends:
  the path, the disc, the sink, the Moon and the sky's look are finite and on the header, the finger's axis runs one
  way and undoes the path's x. (Polar days and nights, the days between, the date line, half- and three-quarter-hour
  zones, 23- and 25-hour days.)
- The moment shown (`nowShown`): to the second from the clock, held to the day; at midnight the path and the moment
  change in the same state (the view model derives the day from the same instant).
- The du'a sign lights at the minute (the home screen's state is to the minute), as the du'a page does: the two agree.
  It may light up to a minute after a window's start to the second; not changed (it would be a change of behaviour, and
  the page would then disagree).

## 4. Not tested

No device, no emulator: the new sink was checked on the geometry all levels draw with, drawn in software, and rendered
in Robolectric's Canvas renderer (the medium graphics as phones below Android 13 draw them; not the GPU shaders, not the
real sky). The owner's eye on his phone, dragging the Sun through a sunset, is the test that matters; and the Medium
graphics' white core going under some 10 minutes early (section 1, "What it costs") wants a look on a device before
this ships.

## 5. Round 3: the sink on the Sun each level shows (1 to 6 December 2026)

**The lead's rule, after round 2** (its white core under some ten minutes early at the medium graphics, the "set too
early" look the owner rejected in 0.31): what sinks is the Sun as it is seen at each level, its upper edge on the horizon
exactly at the true sunset (sunrise), the glow round it free to show a little after; round 2's shape kept (leave the
path tangentially over a window in space, still moving at the end), scaled with the visible radius. Asked for: (a) its
top not under the horizon before the true sunset less half a minute, and three minutes before at least half of it
showing, at every level on a common phone (Dubai, London, Singapore, Sydney; Tromsø told); (b) SunSetsGentlyTest's
turning bound per dp kept, still failing 0.32's hook; (c) mirrored at sunrise; (d) every level and the bench.

**The visible Sun of each level** (`SunSink`, measured from the code that draws it):
- High (the real sky): its disc, 0.0135 of the focal length (scene.frag), 6.4 dp on a 411 dp phone. The renderer's Sun
  direction is taken from where the disc is drawn (`RealSkyFrame.of`: `look.sunDiscY(0.0135 focal)`), so it follows.
- Medium on the GPU (Android 13 and later): the 7.5 dp disc of sky_layer.agsl (`SunSink.GPU_DISC_DP`, `ShaderSky`).
- Medium on the Canvas (below Android 13; what Robolectric renders): the 3.2 dp white core (`SunSink.CORE_DP`); the pale
  7 to 8.5 dp disc round it reads as part of the glow. Until round 3 the core sat at the centre of the 7 dp disc and sank
  with it: under 2 to 3.5 minutes before the true sunset in 0.32, nearly 10 in round 2.
- Low: the pale 7 to 8.5 dp disc (`SimpleSky`).
The path layer's ring and line fade use the same radius (`LivingSky`, `seenFixed`).

**(a) and (b) cannot both hold on a common phone's arch: (b) is kept.** On the 28 dp arch the path's centre comes down
only a pixel or two in the last three minutes (Dubai: 0.9 px across and 0.4 px down a minute). With its top on the
horizon at the true sunset and half of it showing three minutes before, the Sun must drop a whole radius (8 to 22 px)
in under 3 px of travel across: a turn of 30 to 60 degrees a dp (the first round 3 build, solving for half, measured
26 to 60, worse than 0.32's 17 to 50). So the rule (`SunSink.Shape.solve`): an even turn (the same angle over each px
across: the gentlest there is for the drop to be made), from the path's own direction to at most where it goes down 0.4 of
its radius a minute, then straight; its top on the horizon at the true moment; the gentlest turn that shows half three
minutes before, but never sharper than `SunSink.TURN_PER_REF` (66 degrees over a reference radius of travel: 10.3 degrees
a dp on a 411 dp phone, 11.8 on a 360 dp one; the lock is 12); and at least as sharp as keeps the window within a sixth
of the arch (Tromsø's short days). On the common phone's arch the cap binds everywhere and a quarter to a third of the
Sun shows three minutes before; on a tall arch (137 dp) half does. If the owner prefers half at three minutes with a
sharper bend, `TURN_PER_REF` is the one number to change (a model of Dubai's and London's path ends, scratch
Python, not the app: 100 gives 40% at a 15.6-degree turn a dp, 130 gives 44% at 20, half needs about 250, 40 degrees a
dp, as sharp as 0.32's hook; the test's 12-degree bound would then have to go).

**Measured** (`app/build/sun_gently.txt`, SunSetsGentlyTest; 28 dp arch, level horizon, setting, sunrise mirrored to
within 0.3 degrees and one percent; turn = the most its direction turns over one dp across; the shares of the visible
Sun's height; "half under" in minutes before the true moment. For the Canvas core, 0.32's and round 2's columns are the
core as they drew it, at the 7 dp disc's centre):

| | turn per dp: 0.32 / round 2 / round 3 | shown at −3 min | shown at −1 min | half under at | top on the horizon at |
|---|---|---|---|---|---|
| Dubai 29 Nov, High (6.4 dp) | 36.4 / 2.5 / 10.5 | 38% / 9% / 29% | 14% / 3% / 12% | −4.5 / −18.3 / −7.3 | 0 / 0 / 0 |
| Dubai, Medium GPU (7.5 dp) | 26.9 / 2.8 / 10.5 | 37% / 9% / 29% | 14% / 3% / 12% | −4.8 / −19.8 / −7.8 | 0 / 0 / 0 |
| Dubai, Medium Canvas core (3.2 dp) | 35.8 / 2.7 / 10.4 | 22% / 0% / 33% | 0% / 0% / 13% | −4.8 / −19.0 / −5.3 | −2.3 / −9.8 / 0 |
| Dubai, Low (7 dp) | 38.0 / 2.7 / 10.5 | 37% / 9% / 29% | 14% / 3% / 12% | −4.8 / −19.0 / −7.5 | 0 / 0 / 0 |
| London 21 Dec, High | 19.1 / 1.5 / 10.5 | 25% / 9% / 31% | 9% / 3% / 13% | −7.0 / −17.5 / −6.5 | 0 / 0 / 0 |
| London, Medium Canvas core | 18.0 / 1.7 / 10.5 | 0% / 0% / 36% | 0% / 0% / 14% | −7.3 / −18.3 / −5.0 | −3.5 / −9.5 / 0 |
| London, Low (7 dp) | 17.9 / 1.7 / 10.6 | 25% / 9% / 31% | 9% / 3% / 13% | −7.3 / −18.3 / −6.8 | 0 / 0 / 0 |
| Singapore 21 Dec, High | 32.3 / 3.4 / 10.5 | 38% / 9% / 25% | 15% / 3% / 10% | −4.8 / −18.8 / −9.0 | 0 / 0 / 0 |
| Singapore, Medium Canvas core | 29.6 / 3.8 / 10.4 | 22% / 0% / 27% | 0% / 0% / 10% | −5.0 / −19.5 / −6.8 | −2.3 / −9.8 / 0 |
| Sydney 21 Dec, High | 32.5 / 2.1 / 10.4 | 33% / 9% / 28% | 12% / 3% / 12% | −5.8 / −19.3 / −8.0 | 0 / 0 / 0 |
| Sydney, Medium Canvas core | 29.5 / 2.3 / 10.4 | 11% / 0% / 31% | 0% / 0% / 12% | −6.0 / −20.0 / −6.0 | −2.5 / −9.8 / 0 |
| Tromsø 25 Nov (an hour's day), High | 13.2 / 13.2 / 13.2 (the arch's own top 13.7) | 33% / 39% / 51% | 11% / 13% / 19% | −4.8 / −4.0 / −3.0 | 0 / 0 / 0 |
| Dubai 29 Nov, tall arch (137 dp), High | 9.7 / 0.4 / 4.4 | 60% / 19% / 51% | 22% / 6% / 20% | −2.5 / −8.0 / −3.0 | 0 / 0 / 0 |

("0" = within the last quarter minute; the GPU disc and the 8.5 dp low disc are within a percent and a tenth of a degree
of the rows shown; Singapore's and Sydney's other levels likewise; every case is in the file.) Outside Tromsø the most
turning anywhere is 10.8 degrees a dp (over the dunes' and the hills' seen horizons too); 0.32 broke the 12-degree bound
in all 160 common-phone cases over the level horizon, and the test asserts that it does. The least shown three minutes
before, outside Tromsø: 24% over the level horizon, 19% over the seen horizons; a minute before: 10% and 7%.

So, against 0.32: the bend is a third to a quarter as sharp (10.5 against 17 to 50 degrees a dp), spread over 11 to 20
minutes instead of 4 to 7; the High, GPU and Low discs show a little less three minutes before in Dubai (29% against
37%) and a little more in London (31% against 25%); the Canvas core, which in 0.32 went under 2 to 3.5 minutes early,
now stays to the true sunset. Against round 2: three times as much shows three minutes before, and the core is not gone
ten minutes early; the bend is sharper (10.5 against 1.5 to 4.5 degrees a dp), which is the price of (a).

**Locked by** `SunSetsGentlyTest` (1440 cases: five visible Suns, two arches, three horizons, six places, four dates,
set and rise): top on the horizon at the true moment within half a pixel and over it half a minute before; one way only;
the turn bound (12 degrees a dp, or 1.1 times the arch's own top); half three minutes before or the turn at its allowed
most; at least a sixth three minutes before and a twentieth a minute before outside Tromsø; a pixel of a 3x screen a
minute before everywhere; 0.32 over the bound in every common-phone case. `SunSinksTest`: the same Suns, and again "a
sixth three minutes before, a twentieth a minute before" (round 2 had dropped them). The bench
(`tools/skybench/panorama.js`, `discY(f, r)`, `sinkAt(f, r)`) has the same rule; checked in node against the same
places on the same 1080 px header: 10.4 to 10.7 degrees a dp, 25% to 35% at −3 min, 10% to 14% at −1, the top on the
horizon at the true moment (its Sun position is the Almanac's, not SPA, so the shares differ by a percent or two). The
bench's render.js still draws the Sun at the path's own y (it never called discY), as before this round.

**Pictures** (build outputs, not committed): `app/build/design/strip_{032,033,033b}_{medium_dunes,low}_{set,rise}.png`
and `strip_{032,033,033b}_lon_{medium_dunes,low}_set.png` (0.32, round 2, round 3; Dubai and London, 29 November 2026;
every minute from −30 to +3, rising the other way; Robolectric's Canvas renderer, cropped round the setting point, three
times larger). All 18 were made by the same code in one run (`TodaySunsetStripDesignTest`); the 0.32 and round 2 medium
sheets draw the white core at the 7 dp disc's centre as those versions did (a tests-only switch in `LivingSky` on
`SunSink.ruleForTests`; the app always takes round 3's branch). The High level (the real sky) and the GPU medium sky
cannot be rendered in Robolectric and have no strip. `sun_gently_*.png`: the three tracks (0.32 red, round 2 gold, round
3 white) for the GPU disc.

**What the strips show (looked at, side by side):**
- Medium over the dunes, Dubai setting: 0.32's white core is whole to −4, a cap at −3, gone from −2; round 2's is gone
  from before −9 (only the pale disc's dome shows); round 3's is whole to −4, a cap at −2 and −1, under at 0. At 0 round
  3 still shows a dome of the pale 7 dp disc, about a third of its height (the core's top is on the horizon, the pale disc
  round it is larger), which fades out in the next minute with the true Sun's height (`sunDiscShown`, unchanged since
  0.30): the "glow a little after" the lead allowed. If that dome reads as the Sun still up, the pale disc could fade
  with the core's share instead; not done (a change of look, the lead's call).
- London setting, medium: the same; round 3's core holds a little longer than 0.32's (0.32's was gone by −2).
- Low, Dubai and London setting: round 3 and 0.32 look much alike in the last ten minutes (the pale disc is the Sun there
  and was already 0.32's sinking disc); round 2's disc is half under from before −9. In Dubai at the low graphics a dome of
  the pale disc still shows at 0 in all three: the low land's line under the Sun stands lower than the geometry's horizon
  there (seen in 0.32 too; not changed here, noted for the lead).
- Rising (Dubai, medium and low): the mirror; round 3 and 0.32 alike from +1 on, round 2 low and dim until past +10.
- The turn itself cannot be judged in a minute-by-minute strip (the Sun moves a pixel across a minute on this arch); its
  shape is in `sun_gently_dxb_28dp_set.png` and the numbers above.

**Also changed this round:** `SunSink.MAX_FALL` 0.5 to 0.4 of the visible radius a minute: with 0.5 the High level's Sun
direction moved 0.030 degrees in five seconds on a 2400 px wide phone in Dubai over the meadow, at SunSmoothTest's limit
(0.03): now within it. Tests run: all `com.noor.app.ui.today.*` and `com.noor.app.sky.*` classes and
`TodaySunsetStripDesignTest`: 36 classes, 89 tests, all passing (Robolectric, this session). Not run on a device or an
emulator.
