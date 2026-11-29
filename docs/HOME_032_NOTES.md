# Four home-screen fixes (0.32, 29 November 2026; a helper on `fix/032-home`)

The owner, 29 November 2026, on his own phone (a Samsung) with 0.31.0, four things on the home screen:

1. "When the sun is rising and setting, for some reason it keeps jittering a little bit and then goes back to normal."
2. "When I have the phone's or the app's language in Arabic, when I scroll through the day, the timer is shifted to the
   left."
3. The sign of the times of du'a (أوقات الاستجابة): "The place is good, but the alignment ... it's too close to the side."
4. "There's a weird thing on the very bottom of the screen on the home screen: it seems to be vertically stretching the
   scenery. Just on the very bottom. Very subtle."

What follows is what was found, what was changed and how it was checked. Nothing here has been run on the owner's
phone. "The emulator" below is an Android 14 emulator on the owner's PC drawing with his own graphics card (AVD
`h-home`, 1080 x 2400, 420 dpi, and 480 dpi for a 360 dp wide screen like his Samsung's).

## 1. The Sun jittered as it rose and set

**Seen first.** On the emulator, the high graphics, the ocean, Dubai, 14 November 2026, the screen recorded from 13:26
to 13:31 UTC (Maghrib 13:35): for the first two minutes the Sun was almost entirely under the horizon, though the true
Sun was still up; then, at once, half a disc stood on the horizon again, and over the next minute and a half it went
down again, faster than the path (`scratchpad` recordings; contact sheets listed at the end). That is the "jitter, then
back to normal".

**Causes** (two, and a third that made both visible):

- *The high graphics' Sun direction switched between two Suns.* `RealSkyFrame.of` drew the Sun where the path puts it
  while its true elevation was above 0°, and below 0° at the higher of the drawn disc and the true Sun. Since 0.31 the
  disc sinks under the path before the true sunset (`SunSink`), so in the minutes before sunset the drawn disc was
  already under the level horizon while the true Sun was still over it. As the true elevation passed 0° the disc jumped
  up to the true Sun (on the arch of a common phone, most of its radius), ran down with it for three or four minutes,
  faster than the path, and gave way to the drawn disc again; at sunrise the same backwards (up with the true Sun after
  the true sunrise, then a drop back at 0°). The medium graphics had a smaller form of the same switch for the sky's
  glow (`SkyLook.drawAltitude`: the path's altitude above 0°, the true elevation below, a step of up to 0.6° at 0°) and
  for the clouds' light (`SetClouds.lightOf`, `sunElSeen`).
- *0.31's sink was measured in the path's height.* The disc left the path over the path's last radius with a
  smoothstep. On a common phone (411 x 914 dp; and the owner's 360 dp) the text above leaves the arch 28 dp high, and
  its ends come down well under a pixel a minute: the sink took most of an hour, and its last pixels, coming down as
  slowly as the path (a smoothstep is flat at its end), took some five minutes. That is also what the lead saw on the
  medium graphics' painted ocean (the disc "fully hidden about 6 minutes before the true sunset"): the painted sea's
  line is the true horizon (the Maghrib mark stands on it, measured on the emulator's picture), but only two or three
  pixels of the disc were left over it for the last five minutes. All levels had this; at the high graphics the jump
  above hid it.
- *The sky was told the moment once a minute.* The home screen's state changes once a minute, and the Sun with it: where
  the disc moves fastest on the screen (going under the horizon) it moved in steps at each new minute.

**Fixes.**

- `RealSkyFrame.of`: where the disc goes down into the horizon (`look.sunHorizon`, the half of the day the Sun really
  rises or sets through the arch's end) the Sun is always where the disc is drawn. The true direction is still used
  where it was meant to be (a polar night's dip). `SkyLook.drawAltitude` and `SetClouds`' `sunElSeen` are now the
  path's altitude plus the true depth below 0° (`altitudeAt(sunY) + min(el, 0)`): the same above 0° and once the path
  is under the horizon, and continuous between.
- `SunSink` is measured in time (`SimpleArch.sinkAt`): the disc leaves the path as long before the true sunset as the
  true Sun takes to go down through the drawn disc's height (2 x 0.0135 rad, about 1.5°: some 7 minutes in Dubai, 10 to
  12 in London; never under 3 nor over 25 minutes), along (1 − u)², so it leaves the path smoothly and goes under the
  horizon still moving, as fast as the true Sun. Its upper edge is on the horizon at the true sunset exactly, as in
  0.31 (Maghrib's minutes of precaution: `lead`); the path, the marks and the times are unchanged. The same at sunrise.
  The bench (`tools/skybench/panorama.js`) does the same. The ring for a Sun hidden by land keeps off both while the
  path is within a radius of the horizon (0.31's rule) and while the disc sinks.
- The Sun follows the clock to the second (TodayScreen, `nowShown`): with animations on, the moment the sky shows moves
  on every second with the clock the countdown reads (the scene itself still changes once a minute). A step is now
  about a tenth of a pixel. The clouds are carried on from the moment shown to the clock's own (`RealSkyEngine`: from
  `shownAtMs`, whole within a minute, less and less to three; the medium clouds' `intoMinute` likewise), so they do not
  glide twice as fast. Without animations the sky keeps to the minute, as before.

**Locked by** `SunSmoothTest` (new: every scenery, Dubai and London, four dates, rising and setting, on a 28 dp and a
tall arch, every five seconds from 40 minutes before Maghrib to 15 after: the high graphics' Sun direction, the medium
disc and the medium glow move one way only and never more than the true Sun does in five seconds; it failed before the
fix, on the glow at the 0° crossing and on the high Sun turning back), `SunSecondsTest` (new: the moment shown follows
the clock second by second round Maghrib, never back, across a minute's turn; to the minute without animations),
`SunSinksTest` (now also on the 28 dp arch; its `theRule` rewritten for the rule in time, as strict), `SunSetsInSightTest`.

## 2. The dragged-to time stood left of the middle in Arabic

**Cause.** 0.30 (docs/SKYBUGS_030_NOTES.md) kept the dragged-to time still by keeping room at both ends for its widest
form (two hour digits, the wider of AM and PM) and centring that room; what is drawn then stands off the middle by half
of the room not used. In English "AM" and "PM" are about as wide. In Arabic "ص" is more than twice as wide as "م"
(1242 and 537 units in Plex), and drawn as large as the digits: from noon on, the unused part of "ص"'s room was a third
of a digit on the right, and the time stood left of the middle, the most at 10, 11 and 12 PM. Arabic-Indic digits made
it worse: the hour's first slot was as wide as the widest digit (٣), though in the 12-hour clock only ١ ever stands
there (less than half as wide). The phone in Arabic and the app in Arabic are the same case (the app follows the
phone's language unless set); the app in English on a phone in Arabic was checked too (the phone's locale writes
String.format's digits; `Formatter.digits` mends them).

**Fix** (`SteadyTime`, TodayScreen.kt): the AM/PM is drawn small (0.38 of the digits, on their baseline, as the day's
rows write "5:15 AM"); the hour's first slot is as wide as the digits that can stand there; and the whole is set off by
the one amount that leaves the drawn time closest to the middle whatever the time. Still nothing moves while the Sun
is dragged: the colon and the minutes stand still, only digits change.

**Locked by** `HomeSteadyDesignTest`, extended: Arabic with Western digits, Arabic with the 24-hour clock, and the app
in English on a phone in Arabic, besides English, English with Arabic-Indic digits, English 24-hour and Arabic; on into
the night (22:10, 23:41) and 1:05 AM; the edges still within 1 px, and now the drawn time's middle (its white pixels)
within 3.5% of the screen's width of the screen's middle at every moment. The countdown's edges in the same languages.

**Finished in the cloud session (29 November 2026).** The WIP commit had the middle check switched off (`true || ...`),
and it failed once switched on: Arabic with Western digits stood 44 px off the middle at 6:30 (1236 px screen, 3.6%).
Three changes: the AM/PM now stands in the middle of its slot (it stood at the slot's start, so all of the narrower
"م"'s unused room was on the right: the morning/evening swing halves); the balance is reckoned on the letters' ink (each
hour digit 1 to 9 in its slot, the first digit's "1", each AM/PM in its slot), not their boxes; and the hour's first
digit is centred over its slot unbounded (that slot is narrower than the digit's advance; a Text given less than its
width was laid out from its start and clipped at the slot's end, so it did not stand where the reckoning put it). The
measured offsets now (px of 1236, worst either way; + is right of the middle): English -25..+30.5, English with
Arabic-Indic digits -16..+25.5, Arabic -20.5..+33 (+33 at 1:05 AM), Arabic with Western digits -29.5..+38, the 24-hour
forms within -17..+9.5. What remains cannot go while
the colon stands still: a one-digit hour (1 to 9) leaves the hour's first slot empty on the left, and the drawn time's
middle moves by half a slot (some 55 px here) between 9:59 and 10:00 in every 12-hour form; balanced about the middle,
that alone is 2.2% each way, and the wider "ص" of the morning adds about 0.5%. So the bound is 3.5% (43 px), not 3%.
The owner's case (Arabic, Arabic-Indic digits, 10 to 12 PM) is now 20.5 px left at most, 1.7% (6.6 dp on his 360 dp
screen).

## 3. The du'a sign stood too close to the side

**Cause.** It stood 4 dp from the screen's edge in its 48 dp box: its 36 dp disc 10 dp from the edge, out of line with
everything else on the home screen (the panel's side is 16 dp, the day's arrows' discs 22 dp).

**Fix.** It stands in the column of the day's arrows (the same 48 dp box and 36 dp disc): the panel's own side (16 dp,
within the same 840 dp maximum width), so its disc is over the next-day arrow, 22 dp from the edge, still level with
the place's capsule. Both languages (top right in English, top left in Arabic, over the arrow on that side). The place's
capsule keeps clear of it (the capsule's room ends 72 dp from the edge; the sign's box 64 dp).

**Locked by** `HomeDuaAlignDesignTest` (new; 360 dp, the owner's width): the sign's centre over the next-day arrow's
(1 px), level with the place (1.5 px), its disc 22 dp from the edge, English and Arabic. Renders `dua_align_en/ar`.

## 4. The scenery stretched at the very foot of the screen

**Cause.** At the high graphics the scenery runs to the foot of the screen under the glass of the day's times. Each
land is rendered once into a frame 1080 px wide whose horizon is row 1056 and whose foot is row 2640: 1.47 widths of
land under the horizon. On a screen taller than that for its width, the last rows of the screen fall past the
picture's last row, and the renderer read that last row for all of them (scene.frag: `min(luv.y, 0.9995)`): the land's
last row drawn out downwards. On a 360 dp wide phone of 1080 x 2400 (the owner's width) the horizon stands at about
805 px and the screen's foot falls 11 rows past the picture: vertical streaks along the very bottom (seen on the
emulator at 480 dpi). Also: the glass's soft copy (a blur that reaches some 40 px) was read clamped at the screen's
edge, drawing the last rows out a little more.

**Fix.** Past the picture's last row the rows are read back up from it, mirrored (more of the same ground, under the
glass); the soft copies (`b4`, `b8a`, `b8b`) are read mirrored past their edges. Every land picture reaches its frame's
foot (checked). The medium graphics (painted land: its foot is 540 rows under its horizon, far below the header's foot;
the layered land and the low graphics are drawn, not pictures) cannot stretch.

**Locked by** `LandFrameTest` (new): every land picture ends at its frame's foot; the screens whose foot falls past it
(computed from the home screen's own layout: a foldable's cover screen, split screen); scene.frag mirrors there, before
the land is first read; the soft copies are mirrored.

## 5. The medium graphics' painted ocean hid the Sun some 6 minutes before the true sunset

The lead saw this on the emulator with 0.31. It is fix 1's second cause (the sink measured in the path's height): over a
level horizon the disc kept only two or three pixels over the line for its last five minutes. With the sink measured in
time it leaves the path some 7 minutes before the true sunset in Dubai and goes under still moving.
`SunSinksTest.withMinutesOfPrecautionItSetsAtTheTrueSunset` (Dubai, IACAD's 2 minutes, the level horizon and the dunes)
now also runs on the 28 dp arch of a common phone, and asserts that three minutes before the true moment at least a
fifth of the disc's height shows, and a minute before at least a twentieth (0.31 failed that). Checked in unit tests
only, on the drawn geometry; the painted sea's line being the true horizon is the earlier helper's measurement on the
PC's emulator, not repeated here.

## 6. "Set location" lay under the tab bar after location was refused

`NoLocation` (TodayScreen.kt) now takes the page's bottom padding (the floating tab bar and the system's bar) and stands
over it; until 0.31 its column stood 48 dp from the screen's foot and the button lay under the bar. **Locked by**
`NoLocationDesignTest` (360 x 780 dp, English and Arabic, text at 100% and 130%: the button's foot above the bar's top).
Renders `no_location_en/ar_100/130`, looked at: the button is whole and clear of the bar in all four.

## Also in the WIP commit (not asked for by name)

- The medium and low skies fade at their foot into the page's own backdrop colour at that height (`LocalBackdrop`),
  not the theme's plain background: a darker (or paler) band ending in a hard line at the foot of the scenery was seen
  on the emulator. Covered by the existing `Today*DesignTest` renders (they pass); not checked by a dedicated test.
- The bench (`tools/sky3d/bench.js`) now reads its soft copies mirrored past their edges too, as `RealSkyEngine` does
  (added in the cloud session; the shaders are the same files, so the land's mirroring in scene.frag was already shared).
  `node --check` passes for bench.js and panorama.js; the bench itself was not run in this session.

## What was tested, and how

In the cloud session (Linux, 4 cores), 29 November 2026, Robolectric unit tests and software renders only. **Nothing was
run on a phone, a watch or an emulator in this session.** (The emulator observations in sections 1, 4 and 5 are the
earlier helper's, on the owner's PC, before the PC was turned off; they were not repeated.)

- `:app:testDebugUnitTest --tests '*Sun*' --tests '*Sky*' --tests '*Today*' --tests '*Home*' --tests '*Land*'
  --tests '*NoLocationDesignTest'`: 46 classes, 89 tests, 0 failures. It includes the new `SunSmoothTest`,
  `SunSecondsTest`, `LandFrameTest` (2), `HomeDuaAlignDesignTest`, `NoLocationDesignTest`, `HomeSteadyDesignTest`
  (with the middle check switched on), `SunSinksTest` (4), `SunSetsInSightTest` (2), and the existing sky and home tests
  (`SkyDirectorTest` 16, `LivingSkyTest` 9, `SkyShaderCompileTest`, `SkyShaderSizeTest`, every `Today*DesignTest`,
  `PaintedLandTest`, `SetCloudsTest`, `ThemeContrastTest`, ...).
- Renders looked at: `dua_align_en/ar` (the sign over the next-day arrow, level with the place, in both languages),
  `no_location_*` (the button above the tab bar), `steady_scrub_*` (the dragged-to time in English, Arabic, Western and
  Arabic-Indic digits, 12- and 24-hour).
- The whole app suite and the release builds were not run (the lead runs them after merging).

## Not checked

- Nothing on the owner's phone, and nothing on any device or emulator in the cloud session.
- The Sun's movement each second (`nowShown`) and the clouds carried on from the moment shown: `SunSecondsTest` checks
  the moment shown; the smoothness on a screen was not seen.
- The mirrored land at the screen's foot (scene.frag) and the mirrored soft copies: `LandFrameTest` checks the code
  and the pictures; no picture of a tall screen's foot was taken in this session.
- Seen in passing, not changed: in the Arabic-Indic 12-hour form the dragged-to time ("١٠:١٠ م") looks sparse, its
  narrow ١ and ٠ each in a slot as wide as the widest digit (0.30's slots); and in the Robolectric render of Arabic with
  Western digits the line "الشمس تحت الأفق بـ62°" draws its degree sign left of the number (may be the renderer's bidi;
  not checked on a phone).
