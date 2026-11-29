# 0.31: the Sun goes down into the horizon, the grey silent bell, "Alerts ring on" chosen in place

The owner, 29 November 2026, three things to fix (the English notification is in `docs/NOTIFICATION_031_NOTES.md`).
Everything here was checked in software (unit tests, Robolectric renders, the WebGL design bench) and, for the sky, on
GitHub's emulators where noted; none of it has been run on the owner's phone.

## 1. The Sun popped in and out at the horizon

**The owner:** on the ocean "when the Sun starts to set it just vanishes into thin air instead of sinking. When it rises,
it suddenly appears ... stay visible as it goes down, slip gradually below the horizon line (partly hidden while it
sinks) until it is fully under, and rise the same way". 0.30 (docs/SKYBUGS_030_NOTES.md) had kept the disc whole until
the moment of sunset, but not solved it.

**Cause.** The Sun's disc is drawn centred on the path, and the path's end stands on the horizon at Maghrib (the times
are the engine's). So at the moment of sunset half the disc still stood over the horizon; the rule that puts the disc out
after sunset (−0.80° to −1.10°, about a minute, kept everywhere since 0.13) then took that half away where it stood.
Seen at any level, over any scenery whose horizon is open (the ocean most of all: nothing but the sea's line): half a
Sun on the horizon, then nothing. At sunrise the same backwards. Before: `tools/sky3d/out/sink_set_before.jpg`.

**Fix.** `SunSink` (in `ui/today/SimpleArch.kt`): over its last radius the disc goes down a little faster than the path.
While the path stands one disc radius or more over the horizon, the disc is centred on it; as the path comes down that
last radius, the disc's centre moves from the path to one radius under it (a smoothstep, so no change of speed at either
end; at most 2.5 times the path's own speed). Its lower edge meets the horizon as the path is a radius over it, and its
upper edge goes under exactly at the path's end, Maghrib; the land or the sea in front hides the part below the line, so
it slips under partly hidden. Rising, the same the other way: its upper edge appears at Shuruq. The path, the marks and
the prayer times are unchanged; only the disc is drawn lower, by at most its radius, in the minutes round sunrise and
sunset. A Sun that does not set (a polar day) does not sink (`SimpleArch.horizonUnder` is null there).

Where each level draws it: `SkyGeometry.discY(f, r)` (the Canvas sky, the Low sky, the path line's fade round the disc),
`SkyLook.sunDiscY(r)` (the GPU sky's `uSunPos`, 7.5 dp; the real sky's ray in `RealSkyFrame.of`, 0.0135 of the focal
length), and the bench (`tools/skybench/panorama.js` `discY`, `tools/sky3d/bench.js`; `P.sink = false` draws it as
0.30 did, for comparisons). How long it takes: as long as the path takes to come down one disc radius, about 10 to 20
minutes in Dubai (the path moves about a pixel a minute near its ends), longer at a London midsummer.

**The true sunset, not Maghrib.** On an emulator drawing with the owner's own graphics card (29 November 2026, after
SVM was enabled on the PC) the last sliver of the disc was put out two or three minutes before the path's end in Dubai:
IACAD's Maghrib is 2 minutes after the true sunset (and its Shuruq 4 minutes before the true sunrise; some authorities
use up to 7), so the path's end is the prayer, a few pixels on from the true sunset, where the old rule (−0.80° to
−1.10°) already took the disc away. Now the disc's upper edge goes under the horizon at the true sunset (−0.8333°, found
by `SimpleArch.trueCrossing`), wherever the path then stands (`leadRise`, `leadSet`, `SunSink`'s `lead`), and stays
under to the prayer; at sunrise it comes up at the true sunrise. Locked by
`SunSinksTest.withMinutesOfPrecautionItSetsAtTheTrueSunset` (Dubai's own profile, four dates, the level horizon and the
dunes'; an independent bisection for the true moment). The bench's events are the true crossings, so its lead is 0.

**The tall sceneries.** Over the forest, the Arctic and the red rock the land stands far over the horizon where the Sun
sets: there the Sun goes behind the trees and the peaks one to two and a half hours before Maghrib, gradually (the land
hides it pixel by pixel), and the ring shows where it is (`tools/sky3d/out/tall_track.jpg`). Unchanged; the owner's
choice since 18 November 2026 (and the 0.30 notes' open question).

**Locked by** `SunSinksTest`: for the real sky's disc and the Canvas/GPU discs, over the level horizon and the seen
horizons of the dunes and the green hills, in Dubai and London at the equinox, the solstices and 29 November, rising and
setting: the path's end on the horizon at Maghrib and Shuruq; the disc's upper edge on it then (0.5 px); from an hour
before to ten minutes after, every 15 s, less and less of it showing, never more, never a jump of more than 8 % of its
height; at least three minutes partly hidden; something of it a minute away, more five minutes away; on the path an
hour and a half away; and none of it after Maghrib. A polar day does not sink. `SunSetsInSightTest` (0.30) still holds:
it is about the path's point, which is unchanged.

**Seen**: the bench (high graphics; `sink_set_after.jpg`, `sink_rise_after.jpg`, `sink_set_after_others.jpg`), the
Robolectric renders of the medium (Canvas) and low graphics (`app/build/design/sunset_*`; zoomed in
`tools/sky3d/out/sink_canvas_zoom.jpg`), and GitHub's emulators (`real-sky.yml`, sea and dunes, medium and high, every
few minutes up to sunset: see HANDOVER.md section 47 for what they showed).

## 2. The silent bell

**The owner:** "I remember the earlier silent icon being a greyed-out bell with a cross (slash) through it."

**History.** Until 0.26 the bell was on or off: off was `Icons.Rounded.NotificationsOff` (a solid bell with a slash) in
the muted text colour at 55 %: the grey struck bell he remembers. 0.27 made the bell a cycle (Sound → Notification →
Silent) and drew Silent as that same struck bell but in gold (it alerts); its review changed Silent to a bell with a "z"
(`dc1a5c4`); 0.30 brought the struck bell back, still gold (`f25a928`).

**Now** (`ui/adhan/BellSigns.kt`, `bellTone`): Silent is the solid struck bell in grey at 55 %, exactly 0.26's look.
Off stays the hollow struck bell (another shape), fainter (30 %). Sound (ringing bell) and Notification (outlined bell)
are gold as before. Locked by `HomeBellDesignTest` (shapes and tones). Renders: `app/build/design/bell027_*`.

## 3. Settings → Galaxy Watch, "Alerts ring on"

**Before:** the row said "Alerts ring on   Both ›" and opened the Adhan tab. **Now** (`ui/watch/WatchScreen.kt`): while
the alerts are on, the row is the app's segmented row (as Theme and Language are): its title, then Phone | Watch | Both;
one touch saves at once into `AlertSettings.device`, the setting the Adhan tab's "Alerts ring on" sets
(`WatchViewModel.setAlertDevice`), so both stay in step. While the alerts are off altogether it still says "Off ›" and
opens the Adhan tab, where they are switched on with the notification permission and the checks that go with it
(choosing "Phone" here should not switch every alert on behind the owner's back, nor skip the permission). Render:
`app/build/screenshots/18_watch_none_night_en.png`.

## Found on the way, not changed

- On the red rock, about two and a half hours before sunset, a soft white band lies over the rock face beside the Sun as
  it goes behind Cathedral Rock (`tools/sky3d/out/canyon_track.jpg`): the camera's glare drawn over the land. Older than
  0.31.
