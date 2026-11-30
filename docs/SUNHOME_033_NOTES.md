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

**Cause.** The disc keeps moving across the screen with the path at the path's even pace, and 0.32 took it down from the
path along (1 − u)² of the sink's time (`SunSink.k`): a pace into the horizon that grows to the very end. With the
across-motion even, that is a parabola: the disc bends away from the path more and more steeply and falls almost straight
down as it goes under. Measured on the arch of a common phone (411 dp wide, 28 dp high; the medium disc, 7.5 dp):
Dubai, 29 November: the path comes down at 23° from the horizontal; over the sink's 7 minutes the disc moved 6 px
across and 23 px down, its direction turning from 23° to some 82°. London, 21 December: 29° to about 80° over 12
minutes. The same at every level (High, Medium, Low: all draw the disc at `SkyGeometry.discY`, the real sky through
`SkyLook.sunDiscY` and `RealSkyFrame`), over every scenery, and the other way at sunrise. (Since 0.27 there is one Sun's
path, the arch; the "Real sky" path mode was removed, so there is no second mode to fix.)

**What a real Sun does.** It goes down along a straight line, slanted at about 90° minus the latitude (65° in Dubai,
38.5° in London). The drawn arch is a stylised path, much flatter than the sky at its ends (23° to 29° on a common
phone), and the disc is drawn three times the Sun's size, so it must leave that line to be under the horizon at the
true sunset: a change of direction cannot be avoided (every straight line that touches an arch from below would have to
pass over it). What can be avoided is the curve itself.

**Fix** (`SunSink.k`, SimpleArch.kt; the bench's `panorama.js` the same). The same sink, at the same moments, to the
same place: in its first 40% (`SunSink.TURN`) the disc's pace into the horizon grows smoothly from nothing (it leaves the
path along it, no corner, no jerk: the pace's own rate of change is continuous too); from there on the pace is even, so
with the even motion across the disc goes down into the horizon along one straight, slanted line, at an even speed,
still moving as it goes under (a quarter quicker than the sink's average pace, where 0.32 went under at twice it). Its
upper edge is on the horizon at the true sunset exactly, as 0.32 locked. The straight line's slope comes from the sink's
time (as long as the true Sun takes to go down through the drawn disc's height) and the path's pace across: about 70° to
76° in Dubai, 65° to 70° in London, near the real Sun's in the Gulf. The path, the marks, the times and the sink's
moments are unchanged.

**Locked by** `SunSetsStraightTest` (new): every level's disc (the real sky's, 7 dp, 8.5 dp), over the level horizon,
the dunes' and the green hills' seen horizons, on the 28 dp arch and a tall one, in Dubai, London, Singapore, Sydney (the
Sun right to left) and Oslo, four dates, setting and rising: from the end of the turn to the moment it is under, the
disc's centre stays within half a pixel of one straight line; through the whole sink its direction turns one way only,
never more than 1.5° between samples a hundredth of the sink apart. The test also works 0.32's track back from the
drawn one and asserts it was curved (the "fails without the fix" check). `SunSinksTest.theRule` keeps every rule it had
but one, rewritten for the new rule as strictly: 0.32's "goes under at nearly twice the even pace" is now "after its
turn, one even pace, a quarter over the even pace of the whole". `SunSinksTest`, `SunSmoothTest`, `SunSetsInSightTest`
pass unchanged.

**Pictures** (`app/build/design/sun_straight_{dxb,lon}_{set,rise}.png`, written by the test): the horizon, the dashed
path, the disc every half minute, 0.32's centre track in red and 0.33's in gold, four times larger. Software drawings
of the geometry, not screenshots.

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
