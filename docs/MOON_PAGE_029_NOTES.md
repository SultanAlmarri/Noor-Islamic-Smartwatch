# 0.29: the Moon page made interactive (notes of the Moon page helper, 29 November 2026)

The owner, 29 November 2026: "when you press on the moon, I want you to make that section better, make it interactive.
Figure out a good idea." The page was a large picture of the Moon as it is now and rows of facts. It now has two things
to play with, and every figure is still the tested ephemeris's (`core/prayer` `astro/Moon.kt`, checked against JPL's
DE421: docs/MOON_027_NOTES.md).

**How it was seen.** Unit tests (plain JVM) and software renders (Robolectric, `MoonPageDesignTest`). Nothing here has
been run on a phone or an emulator: not the touch, not the haptics, not the compass, not TalkBack, not the frame rate.

## 1. Travel through the month

- **The gesture.** A horizontal drag on the large Moon, or on the slim scrubber under it, moves the moment shown up to
  15 days either way (30 since 11 December 2026). On the Moon, 14 dp of finger is one day (24 since 11 December); on the scrubber the thumb follows the finger (a tap goes to
  a day). The thumb follows the finger to the right for later in English, to the left in Arabic (the track is mirrored;
  the Moon and the phase glyphs are not, they are pictures of the sky). Vertical movement is left to the page's scroll.
- **What is shown at a position** (`MoonTimeline.stopAt`): the nearest whole day, at the same clock time as now
  (day n = now + n days at the place's clock; a day with a clock change is 23 or 25 hours, and positions follow it); or
  one of the four principal phases (new moon, first quarter, full moon, last quarter) at its exact moment, when the
  position is within a quarter of a day of it: a detent, so "Full Moon" is shown at the moment of the full moon
  (e.g. "Thu 24 Dec, 5:28 AM", 100% lit), not on a day near it. "Now" keeps a fifth of a day of its own. On release the
  thumb glides to the stop shown.
- **What follows it**: the Moon picture (its true phase, lit side, tilt and face as seen from the place at that moment,
  up = the zenith, as before), the phase name, the lit share, the age since the last new moon, the day and time ("Today,
  6:05 PM", "Tomorrow, ...", "Mon 14 Dec, 6:05 PM") and the Hijri date of that civil day as the app's calendar has it
  (`HijriDate.of`, with the user's adjustment). The rows lower on the page stay on now.
- **The scrubber**: a thin track, a tick per day (longer every seventh from today), today's in gold with "Today" under it,
  the four phases as small Moons over the track at their exact moments (night-blue and moonlight in both themes; the
  quarters' lit halves as seen from the northern hemisphere, mirrored for a place in the southern), the thumb.
- **"Now"**: while another moment is shown, a gold "Now" capsule under today's tick (the track's middle), where "Today" is
  written at now; it glides back. (Until the review it stood at the Moon's top corner, far from the thumb.) While a finger
  moves the thumb, the offset from today stands over it ("+3 days", "−2 days"; Arabic "بعد ٣ أيام", "قبل يومين", in its
  plural forms). A tap on a phase's small Moon goes to that phase.
- **Haptics**: a light tick (`SegmentFrequentTick`) for each day the finger passes, a firmer one (`SegmentTick`) on a phase
  and on now, a confirmation when the phone points at the Moon; all through `LocalHapticFeedback`, i.e.
  `View.performHapticFeedback`, which follows the phone's own touch-feedback setting.
- **TalkBack**: the scrubber is an adjustable control (`progressBarRangeInfo` + `setProgress`, range -15..15, 29 steps,
  so one swipe is one day; a step can land on a phase's detent when it is within a quarter day), named "Travel through the
  month", its value read as "Mon 14 Dec, 6:05 PM, Waxing Crescent, 25% lit". The "Now" button is named "Back to now".
- **Smoothness** (`MoonPictures`): the month (31 days and its phases) is built once off the main thread (`MoonTimeline.build`,
  8 ms on the desktop JVM, so some tens of ms on a phone), then only read. The Moon picture is made off the main thread,
  one at a time (a request made stale is dropped before it starts), at half resolution while a finger moves (a quarter of
  the work) and at full resolution when it rests; every day of the window and every phase is made ahead at half resolution
  once the page has settled, nearest first, and kept (about 12 MB at xxhdpi), so a drag never waits for a picture. Until a
  picture is ready the last one stays. During a drag only the scrubber is redrawn each frame; the page recomposes when the
  stop changes. The light page's shade round the Moon is now baked into the same picture (one image per look).
  Not measured on a device (`smooth.yml` was not run).

## 2. Find the Moon

A card under the scrubber, about now only:

- **A dial that turns with the phone** (heading up: the phone's direction is the mark at the top, N/E/S/W stay on the real
  directions), the Moon on its rim at its true azimuth, drawn as it looks now (a small `MoonDisc`, its phase and tilt), a
  gold line to it from the middle; green, with a confirmation tick, when the phone points within 6° of it. Under it:
  "Turn right 132°" / "Turn left 12°" (the Qibla page's own words) or "In front of you", then "14° above the horizon, in
  the southwest (232°)" and "Sets at 7:25 PM".
- **How high**: a quarter circle seen from the side (horizon to zenith), the Moon on it at its apparent altitude, the
  figure under it.
- **Below the horizon**: "Below the horizon", "Rises at 8:49 AM in the southeast (119°)" (or "tomorrow at"), its rising
  point on the dial, faint; the altitude gauge shows it under the horizon. Near the poles, where it may not rise for days:
  "It does not rise in the next two days". The rise and set are the almanacs' (`Moon.risesAndSets`: upper limb on the
  horizon with 34′ of refraction; `MoonSkyEvents`), searched 48 hours ahead.
- **The compass** is the Qibla page's: `CompassSensor(steady = true)`, the heading of the top of the phone corrected to
  true north by the World Magnetic Model's declination for the place; "Hold your phone flat" and "Calibrate the compass"
  (a tap opens the Qibla page's calibration guide) as there. The sensors are registered only while the card is on the
  screen (its bounds in the window are not empty) and the app is started; they stop when it scrolls away, the page closes
  or the app goes to the background. No permission is asked.
- **No compass**: no dial; "In the southwest", "232° from north", the altitude gauge, "This phone has no compass."

## The page now

The Moon (draggable) → phase name → "6% lit · 2 d 13 h old" → "Today, 6:05 PM · 2 Rajab 1448 AH" → the scrubber, "Today"
or "Now" under it → "As seen from Dubai now · Drag the Moon to change the day" → Find the Moon → Now (distance, apparent
size) → Today (moonrise, moonset) → Coming (the next of the four principal phases, in date order; after the review). The age moved into the
headline (it follows the scrub); "In the sky" is now said by Find the Moon (direction in words and degrees, altitude).
Nothing about sighting the crescent or the start of a month: "New Moon" is the astronomical conjunction only.

Files: `app/src/main/java/com/noor/app/ui/moon/` `MoonScreen.kt` (the page), `MoonTimeline.kt`, `MoonTravel.kt` (state,
gesture, scrubber, `ScrubGeometry`), `MoonPictures.kt`, `FindMoon.kt`, `MoonPointing.kt` (`MoonPointing`,
`MoonSkyEvents`); strings in `strings_moon.xml` (English and Arabic). The home sky's Moon (`ui/today`) is untouched; the
page calls `MoonDisc.render`, `MoonFace` and `MoonLook.lightOf/faceOf` as they are.

## Tests

- `MoonTravelTest` (9, JVM; the ninth, after the review: the dial's Moon sign lit on its true side): days and positions (and a 25-hour day across London's clock change); the principal phases
  in the window are the ephemeris's moments (elongation within 0.01° of 0/90/180/270; the next new and full are
  `MoonReport`'s to a second; the full moon of 24 December 2026 at 12.474 days); the detents (a phase within a quarter
  day, now's own room, clamping, every stop within half a day of the finger); each stop's age, lit share and phase name
  against `MoonReport` for every day of the window; the scrubber's geometry both ways in both directions; where the dial
  puts the Moon (relative bearing, "ahead", compass points); the next rise and set (Dubai, 11 December 2026: 08:49 and
  19:25, DE421's 08:49:18 and 19:25:16; the azimuth at rise).
- `MoonPageDesignTest` (one test, Robolectric): as before, plus the page scrubbed to the full moon and to a waning
  crescent through TalkBack's own action, in English and Arabic, dark and light and at 1.3x; a drag on the Moon (three
  days on: "Mon 14 Dec"), "Now" back (and the button gone); a drag along the scrubber to its end ("Sat 26 Dec"); Find the
  Moon with the Moon up, the phone pointing away and at it, the Moon down, no compass.
- Renders (software, `app/build/design/`): `moonpage_en_dark` (top of the page), `moonpage_full_*`,
  `moonpage_crescent_*`, `moonpage_dragged_en_dark`, `moonpage_scrubbed_end_en_dark`, `moonpage_find_away_*`,
  `moonpage_find_ahead_*`, `moonpage_find_down_*`, `moonpage_find_nocompass_*`.

## Not done, not known

- Not run on a phone: the feel of the drag and the detents, the haptics (Android below 14 maps the segment ticks to older
  effects), the frame rate, the memory of the pictures, TalkBack's reading, the compass card's starting and stopping of the
  sensors as it scrolls.
- The compass reads the top of the phone held flat (as the Qibla page). Raising the phone to the sky makes it say "Hold
  your phone flat"; an augmented view (the camera, the phone held up) would need the full orientation and is not built.
- On the light page a crescent's dark part is the page (by day, as the 0.27 review chose), so a thin crescent floats.
- ~~The tilt shown for another day is the true one at that clock time~~ (until 11 December 2026). Since then every
  moment of the month is drawn in the sky's turn of the moment shown at rest (now): its phase, the position angle of
  its lit side and of its axis, and its libration are its own, but not the sky's daily turn (the parallactic angle),
  which at a fixed clock time differs from day to day by tens of degrees, up to half a turn near the zenith, and made
  the Moon swing "up and down and left and right" under the finger (the owner). `MoonTimeline.turned`, `lookAt(north)`,
  `MoonTravel.seen`; `MoonSteadyTest`. Flings slow exponentially and run on by the square of the finger's speed
  (`MoonTravel.planFling`, `GLIDE_K`: v² / 2000 dp; a slow lift a few hours, ~450 dp/s about 4 days, ~1100 dp/s four
  weeks) instead of Android's list fling, which carried a gentle flick under two days; the drag is 24 dp a day, one to
  one, and the window a lunation and a day either side (`MoonTimeline.PAGE_DAYS`). Measured: `reports/moonwind-1211`.

## The design review's findings, and what was changed (29 November 2026, later)

An independent "would Apple ship this?" review of the renders above. Seen in software renders only (Robolectric).

- **Find the Moon looked like it followed the drag.** It stays about now (it finds the real Moon), and now says so: off now
  its title is "The Moon right now" ("القمر في هذه اللحظة"), its contents are dimmed to 60%, and it has a "Back to now"
  button (the same action as the capsule).
- **"Coming" out of date order** (the new moon of 8 January above the full moon of 24 December). Now the next of each of
  the four principal phases (first and last quarter too, as the scrubber shows them), in date order; the "Hijri month" row
  is gone (the headline gives the Hijri date). A design test checks the order.
- **"Starting the compass…" was the card's largest text.** The direction is the headline ("In the southwest", "Turn right
  132°", "In front of you"); what the compass is doing ("Starting the compass…", "Hold your phone flat", "Calibrate the
  compass", tappable) is a small line under it. A compass that sends nothing within 3 seconds is treated as none: the
  direction in words and degrees, "The compass is not answering."
- **The Moon on the dial read as a dark hole.** It is now a sign of its phase, 28 dp: moonlight (#F3EBD8) where lit, grey
  where not, its lit side turned as it is seen (`litShape`, `litTurn`, tested), a thin ring; the same in both themes.
- **The light dial vanished into its white card**: filled #F7F7F9 with a 1 dp ring at 8% black.
- **"Altitude" was jargon**: "Above the horizon" ("فوق الأفق"), and below it "Below the horizon" with how far (never
  "−23° above the horizon"); the gauge's ticks are gone.
- **The light page's crescent floated by itself**: the unlit disc is now drawn faintly in the page's ink (6% at its edge),
  as earthshine shows it on the dark page. (The 0.27 review had removed a round window of night as too heavy; this is
  the lighter of the two choices the review offered.)
- **Space above the Moon**: its box keeps its size (for the glow) but takes 194 dp of the page instead of 252 dp; the
  scrubber and the top of Find the Moon come up by about 70 dp.
- **Two grey hint lines** are one ("As seen from Dubai now · Drag the Moon to change the day"; off now "As seen from Dubai";
  both laid out so nothing below moves).
- **Large text**: the Hijri date is one unit (no-break spaces: "1448 AH" and "هـ" never alone on a line); a time in the
  Coming list is never broken before "PM".
- **The end of the page**: the renders scrolled only until the last row showed, so the last card looked cut; the page
  already ends above the tab bar (its padding includes the bars); 32 dp more room was added under the last card, and the
  design test now scrolls to the very end.
- Not changed: the terminator's softness (it is `MoonDisc.render`'s, in ui/today, left to the lead); the facts rows
  (FactRow as it is).
- New renders: `moonpage_dragging_en_dark`, `moonpage_dragging_ar_light` (the offset over the thumb),
  `moonpage_find_offnow_en_dark`, `moonpage_coming_en_dark`.
