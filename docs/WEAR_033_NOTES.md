# The watch app in 0.33: battery, smoothness, size and a further bug hunt (30 November 2026, branch `fix/033-wear`)

**The owner** (30 November 2026): "the next update totally focused on optimization and bug finding ... I don't want to
see any changes ... using almost no battery life ... the most thorough bug hunt yet." This is the watch's part
(`wear/`, with what it uses from `face/` and `core/prayer`). 0.32's watch bug hunt (docs/BUGS_032_WATCH.md) was not
repeated. **Nothing here has been run on a watch**: this cloud session has no watch and no emulator (no KVM). What
was checked is said with each item: unit tests on the JVM and in Robolectric, and the release build with Google's
face validator.

## Bugs found and mended

1. **The Minhad Studio face froze its figures when the clock went back.** The face builds a snapshot of what it
   shows (the time in figures, the date, the next prayer, the countdown) and kept it until the end of its minute
   (`validUntil`). With the clock set back (by hand, or corrected by the network after a restart with a wrong clock)
   that minute was still ahead: an hour set back left the figures frozen at the old time for an hour while the hands
   (read from each frame) moved on. After a change of time zone (a flight) the figures kept the old zone's hour for up
   to a minute. Mend: the snapshot is also built again when the clock is earlier than the moment it was built for, or
   the zone changed (`StudioSnapshot.stale`, `wear/.../studio/StudioFaceService.kt`). Test:
   `Wear033Test.theFacesFiguresFollowTheClockBackAndAcrossZones` (the 0.32 rule keeps the 2:00 snapshot at 1:00; the
   new one builds "1:00"; London's hour after a zone change).
2. **The watch app came back from sleep with an old time.** Every screen's clock (the time at the top, the home
   screen's countdown, the Studio page's preview, the day for the calendar and the tasbih totals) ran its own loop of
   `delay`s, which count the system's uptime. Uptime stops while the watch sleeps, so after the screen had been off
   and the app came back, the clock at the top showed the time it went to sleep at for up to a minute (the countdown
   for up to a second), and the calendar's "today" for up to a minute (half a minute) after midnight. Mend: one helper,
   `ticking` (`wear/.../ui/Components.kt`), reads the clock again the moment the screen is started and then at each
   boundary of the clock (second or minute), and does not run while the app is not shown. (The calendar's day was
   looked at every 30 s; it is now looked at on each minute's boundary, which is where midnight is.) Not held by a
   unit test (Robolectric does not sleep); the screens' existing tests pass with it.

## Optimisations (no visible change)

| What | Gain | Why it cannot be seen |
|---|---|---|
| `WatchConfig.day` keeps the days it has worked out (`core/prayer`) | see below | A day is a pure function of the configuration and the date; the kept day is the same object. `WatchConfigDaysTest` compares kept and fresh days for six places through all of 2026, and the schedule minute by minute through both changes of clock and midnight. |
| The Studio face listens to the battery only when its design shows it | no rebuild and extra frame (always-on included) at each percent lost, for faces without a battery figure | The battery figure is drawn only by the battery element. |
| Samsung Health's numbers on the Studio face read without compiling a pattern on every frame | two regex compilations and a few strings per frame (each second on a face with seconds) | `Wear033Test.complicationNumbersReadAsBefore`: 0.32's function and the new one agree on 5 000 strings. |
| The watch's configuration flow emits only when it changed (`distinctUntilChanged`) | no redraw of the face and screens when something else in the store is written | Equal configurations draw the same. |
| The default watch face is carried once (`default_watchface.apk`), not also as `faces/horizon_gold.apk` | 117 KB off the APK (123 393 bytes on the watch) | The same bytes, read from the other name (`FacePush.Catalogue.assetOf`); `Wear033AssetsTest` opens every face and checks no file is carried twice. |
| The screens' clocks stop while the app is not shown | no wake-up every second in the background | See bug 2. |

## Looked at and found fine

## Not tested

## For the owner or the lead
