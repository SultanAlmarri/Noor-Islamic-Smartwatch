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
