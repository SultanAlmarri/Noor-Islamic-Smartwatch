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

**Cause.** The disc keeps moving across the screen with the path, at the path's even pace, and 0.32 took it straight
down from the path (`SunSink.k`, along (1 − u)² of the sink's time). The arch is a stylised path, far flatter at its
ends than the sky: on a common phone (411 dp wide, the arch 28 dp high) it comes down at 23° from the horizontal in
Dubai (29 November) and 29° in London (21 December). Going down a radius and more in a few minutes while creeping across
at the path's pace, the disc turned from that to a dive of 76° to 82°: a hook at the end of the path (Dubai: 6 px across,
23 px down in 7 minutes, the medium disc of 7.5 dp). The same at every level (High, Medium, Low all draw the disc at
`SkyGeometry.discY`, the real sky through `SkyLook.sunDiscY` and `RealSkyFrame`), over every scenery, and the other way
at sunrise. (Since 0.27 there is one Sun's path, the arch; the "Real sky" path mode was removed, so there is no second
mode.)

**What a real Sun does.** It goes down along a straight line slanted at about 90° less the latitude at the equinoxes (65°
in Dubai, 38.5° in London, nearly upright at the equator; the exact angle depends on the day): it does not dive
vertically, and it does not bend.

**What cannot be had.** A disc that never leaves the path's line: it would have to go on along the arch's own 23° past
the path's end until its upper edge is under, setting 15 to 35 dp beyond the Maghrib mark (35 dp in London in June, where
the arch ends at 12°), and glide across up to eight times faster than the path in its last minutes; the 0.32 tests
(`SunSmoothTest`: no jump of the high graphics' azimuth; `SunSinksTest`: plainly visible a minute before the true sunset)
forbid that, rightly. So the disc has to turn from the arch's direction; what can be chosen is where to and how.

**Fix** (`SunSink.k`, `SimpleArch.discX` and `Sink.across`, SimpleArch.kt; `SkyGeometry.discX`, `SkyLook.sunDiscX`;
every level's disc: LivingSky's Canvas Sun and the path's fade round it, SimpleSky, ShaderSky's `uSunPos`,
`RealSkyFrame.of`; the bench's `panorama.js` the same). The same sink, at the same moments: in its first 40%
(`SunSink.TURN`) the disc's pace into the horizon grows smoothly from nothing (it leaves the path along it: no corner, no
jerk); from there on it goes down into the horizon along one straight line, at an even pace, still moving as it goes
under, at the real Sun's angle to the horizon (from the engine's exact positions a minute either side of the true
crossing), or along the path's own direction where that is steeper (a tall arch far north: no turn at all, never
outwards). To meet that angle the disc moves a little across as well as down, at most its own depth (radius and lead,
`SunSink.MAX_ACROSS`): it goes under within about its radius of the path's end, by the Maghrib mark (Dubai 2 to 2.5 dp
on, Singapore 1.3 dp back, Sydney 3 to 4 dp; London and Oslo 7 dp on, where the cap makes the line steeper than the
Sun's, still straight). Its upper edge is on the horizon at the true sunset exactly, as 0.32 locked. The path, the marks,
the times and the sink's moments are unchanged.

Measured (`app/build/sun_straight.txt`, 28 dp arch, 7 dp disc, level horizon, setting; the path's angle at its end,
0.32's dive, 0.33's line, the real Sun's): Dubai 29 November 23°, 78.5°, 63°, 63°; Dubai 21 June 14°, 73.5°, 62°, 62°;
London 21 December 29°, 71°, 40.6° (the cap), 32°; London 21 June 13°, 65.5°, 36° (the cap), 31°; Oslo 21 December
36°, 65°, 41° (the cap), 20.5°; Singapore 23°, 80°, 89°, 89°; Sydney (right to left) 14°, 72°, 53°, 53°. Rising the
same, mirrored. The turn left is the line's angle less the path's, spread over the first 40% of the sink: in London in
winter 11° (0.32: 42°), in Dubai 40° (0.32: 55°); in the tropics larger than 0.32's (the real Sun goes down nearly
upright there, and so does the disc now). 588 of the 720 cases are at the real Sun's angle (or the path's) within a
degree; the rest are held by the cap, steeper, never shallower.

**Locked by** `SunSetsStraightTest` (new): every level's disc (the real sky's, 7 dp, 8.5 dp), over the level horizon,
the dunes' and the green hills' seen horizons, on the 28 dp arch and a tall one, in Dubai, London, Singapore, Sydney (the
Sun right to left) and Oslo, four dates, setting and rising: from the end of the turn to the moment it is under, the
disc's centre stays within half a pixel of one straight line (the worst of the 720 cases: 0.009 px); that line is at
the real Sun's angle (or the path's, where that is steeper) within a degree, computed in the test from the engine's
azimuth and elevation, or, where the cap holds it, steeper, never shallower; the direction turns one way only, never
more than 8° between samples a hundredth of the sink apart (the turn, 10° to 70°, is spread over 40 hundredths; a corner
would take it at once); it goes under within its depth across of the path; and its turn is never larger than 0.32's
(worked back in the test from the drawn track) except in the tropics, where the real Sun goes down steeper than 0.32's
dive. It writes `app/build/sun_straight.txt`: for each case the path's angle, 0.32's, 0.33's and the
real Sun's. `SunSinksTest.theRule` keeps every rule it had but one, rewritten as strictly for the new rule: 0.32's "goes
under at nearly twice the even pace" is now "after its turn, one even pace, a quarter over the even pace of the whole".
`SunSinksTest`, `SunSmoothTest`, `SunSetsInSightTest` pass unchanged (with the rest of `com.noor.app.ui.today.*` and
`com.noor.app.sky.*`: 35 classes, 88 tests, no failure, in this session).

**Pictures** (`app/build/design/sun_straight_{dxb,lon}_{set,rise}.png`, written by the test): the horizon, the dashed
path, the disc every half minute, 0.32's centre track in red and 0.33's in gold, four times larger. Software drawings of
the geometry, not screenshots.

**Another reading, not changed.** The drawn path itself has a corner where it meets the horizon: the arch comes down at
its own angle (23° in Dubai on a common phone) and the faint night part under the horizon (Maghrib to Isha, at the Sun's
real depth) starts off at another (about 45° to 50° in Dubai; see the pictures: the white line bends at the horizon). If
"its path seems to be a bit curved just as it rises and sets" means that line, it is a separate change to the path's
drawn shape under the horizon (its night part would start along the arch's direction), which these notes leave to the
owner: the path's shape is his ("the shape should not change").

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

No device, no emulator: the straight line was checked on the geometry all levels draw with, and drawn in software. The
owner's eye on his phone is the test that matters: the disc should now leave the path, turn, and go down into the sea or
the land along a straight line.
