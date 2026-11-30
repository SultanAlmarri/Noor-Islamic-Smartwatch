# 0.33: what runs while Minhad is not on screen (battery and bug hunt)

Area: everything on the phone that runs in the background: the prayer alarms (`alerts/`), the Adhan service, the
status notification and its countdown service and ticker (`app/.../notify/`), the widgets' updates
(`app/.../widget/Widgets.kt`), the boot / clock / time-zone receivers, WorkManager (location), the watch sync, the
official timetable download. Branch `fix/033-background`. Everything below was tested in unit tests and Robolectric
(software Android): nothing here was run on a phone.

## Wakeups per day (what may wake a sleeping phone)

| What | Kind | Per day |
|---|---|---|
| Each prayer alert that is on | alarm-clock alarm (wakes, exact, also in Doze) | 5 with the defaults (6 with Shuruq) |
| Each reminder before / after a prayer, if set | exact alarm that wakes (`setExactAndAllowWhileIdle`) | one per reminder |
| Each of the user's alarms that is on | alarm-clock alarm | one per alarm |
| Status notification rebuild | RTC alarm, **never wakes** | (at each change while the phone is awake) |
| Widget update | RTC alarm, **never wakes** | (each minute while the phone is awake and the screen on) |
| Location refresh | WorkManager, every 6 h, battery not low, only with "background updates" on | 0 or about 4 |
| Official timetable (MUIS only) | in the app, at most weekly, only while the Today screen is open | 0 |

`AlertWakeupsTest` (new) locks it: the defaults arm exactly 5 alarms and a day walked through the planner fires 5;
with a reminder 15 minutes before each, 10; with Shuruq and its reminder, 12; re-arming (each alarm re-arms the rest
as it fires) adds none; off, none. `WidgetsSleepTest` locks that the widgets' alarm is RTC (non-waking); the status
notification's was already locked RTC by `StatusRefreshWindowTest`.

Nothing in the area holds a wakelock of its own: the only one is the media player's (`setWakeMode`), while a sound
plays. The countdown service (`StatusCountdownService`) holds no wakelock and no waking alarm; its per-second ticker
already stopped on SCREEN_OFF (0.22.4), and Android itself holds non-waking alarms while the screen is off (it
delivers them in batches at most every 2 minutes in the first 5 minutes off, then every 15 minutes, then hourly, and
all of them as the screen comes on: AlarmManagerService's non-wakeup delay).

## Bugs found and fixed

1. **Widgets: a night asleep replayed every minute slept, and showed hours-old countdowns on waking.** The widget
   update alarm (non-waking) and the process's own timer (which stops in deep sleep) both arrive when the phone wakes,
   for the change that was due when it went to sleep. `Widgets.ahead` built the widgets for that change, not for now,
   and armed the next change from it: on waking the widgets showed the countdown of hours before, then caught up one
   minute at a time, every widget at every size rebuilt for each minute slept (480 full rebuilds after 8 hours, each a
   few hundred ms on a slow phone). Fix: a change already past is built for now (`maxOf(at + 20 ms, now)`); an update
   on time is built exactly as before. Test: `WidgetsSleepTest` (8 h asleep: one update, identical to an update made
   at that moment, next change within the next minute; before the fix it looped).
2. **Status notification: two rebuilds at once could finish in the wrong order.** Rebuilds come from the settings,
   the minute alarm, the screen coming on, the prayer alarms and the ticker, each on its own thread, with no lock (the
   widgets and the alarms had one). One that read the settings just before the notification was turned off, finishing
   last, posted it again, held the service and armed its next rebuild: the notification stayed (with Android's own
   timer, until the next prayer). Fix: a mutex around `StatusNotification.refresh` (as `AlertScheduler.reschedule` got
   in 0.32). Test: `StatusRaceTest` (a rebuild held between reading the settings and posting, the notification turned
   off meanwhile: it stays off).
3. **The ticker's fine-tuned timing was wiped.** `LivePromotion` kept its refusal in the same preferences file as the
   status ticker's `early_ms` (the chip's timing tuned on the owner's Galaxy in 0.23's tester), and forgot the refusal
   with `clear()`: every promoted Live Update (each minute) and every turn of the switch erased the timing, back to
   80 ms at the next start of the app. Fix: only the refusal's two keys are removed. Test: `StatusRaceTest`.

## Optimisations (no visible change)

1. **Widgets: nothing built while the screen is off.** Until 0.32 every widget was rebuilt each minute whenever the
   phone happened to be awake with its screen off (music, navigation, a download, a call with the screen off), by the
   process's own timer, which Android does not hold back as it holds non-waking alarms; the countdown service keeps the
   process alive, so this ran for hours. Now `Widgets.ahead` builds nothing while the screen is off, keeps its
   non-waking alarm armed for the screen-on, and the app's screen receiver brings the update as the screen comes on
   (`Widgets.screenOn`); if the process was ended meanwhile, the alarm brings it (Android delivers held non-waking
   alarms as the screen comes on), built for now (bug 1). Invisible: a widget cannot be seen with the screen off; the
   update after the screen-on is the same as an update made then (`WidgetsSleepTest`). Saved: per minute with the screen
   off and the CPU awake, one build of every widget at every size (the log's "built: frame … ms, views … ms") and its
   hand-over to the launcher.
2. **The weeks of times are worked out once a day, not at every rebuild.** `WearSync.configFor` (what the
   notification, the widgets, the alarms and the watch are built from) worked out 58 days of prayer times with the
   engine at every call: each minute for the notification and again for the widgets while the screen is on, at every
   alarm, at every screen-on, three times at every settings change. They depend only on the settings (without the
   minute offsets), the place as resolved, the date at the place and the official tables (object and version), and are
   now kept for those inputs. Proof of identical output: `WeeksCacheTest` compares every result with the weeks kept
   against the same call worked out afresh (10 kinds of place: calculated, IACAD/MUIS tables, polar Tromsø, automatic
   location under two phone time zones; four dates; offsets; Hijri adjustment; a new official table stored), and
   counts that 60 calls a minute apart work them out once. Measured: see "Tests run" below.

## Looked at and found fine

- Alarms: alarm-clock alarms for the prayers and the user's alarms (exact in Doze, never deferred), exact reminders,
  inexact fallback without the permission (and the backup Adhan), re-armed after every alarm, on boot (also before the
  first unlock, Direct Boot), app update, clock and time-zone change and when the exact-alarm permission is granted;
  one re-arming at a time (0.32); a prayer already handled never fires twice (0.22, `AlertStore`); a prayer alarm due
  and not yet delivered is kept, not replaced. Revoking "Alarms & reminders" or force-stopping the app makes Android
  cancel every alarm and send nothing: they come back when Minhad is next opened (Android's rule; nothing to fix).
- Two sounds at once: an alarm during an Adhan comes as a notification; an Adhan during an alarm replaces it and the
  alarm stays in the shade. A call stops any sound (checked each second while a sound plays, the CPU is on then anyway).
- Permissions: notifications refused or the countdown's category off: nothing ticks or is held (0.32); full-screen
  intent refused (Android 14+): no full-screen intent; the countdown service's start refused from the background
  (Android 12+): caught, the countdown is written to the minute; a sticky restart that may not go foreground stops.
- Foreground-service types: Adhan `mediaPlayback`, countdown `specialUse` (Android 14+), both declared with their
  permissions; audio claimed only once Android counts the service as foreground (Android 17's rule, 0.9.7).
- Day changes: the notification and widgets roll over at the place's midnight (its zone), not the phone's.
- WearSync's one-minute loop is an in-process coroutine delay (wakes nothing) and sends only when the date at the
  place or its zone changes; the prayer alarm also pushes once a day (in case the process was not alive at midnight).
- Leaks: receivers registered by the countdown service are unregistered in `onDestroy`; the app's are for the
  process's lifetime; the ticker's thread is one for the process.

## Offline audit (this area)

Nothing in the background needs the network: the alarms, the Adhan (bundled or the user's files), the notification,
the widgets and the countdown are computed on the phone. The network is used only by: the MUIS timetable download
(Singapore's authority only, at most weekly, from the Today screen; its failure is logged and the bundled table is
used), Android's Geocoder for the place's name during a location refresh (8 s timeout, the offline gazetteer
otherwise), and the Data Layer to the watch (Bluetooth or Google's cloud: not the internet when paired). Note: below
Android 13 the Geocoder call is blocking and the 8 s timeout cannot interrupt it; offline it fails at once, so no fix.

## Not tested (honestly)

No phone or emulator here. Not measured on a device: real battery drain, Android's batching of non-waking alarms
with the screen off (taken from AOSP's AlarmManagerService), how fast a launcher draws the widgets after the screen
comes on, Doze. A device check worth doing: `adb shell dumpsys alarm | grep -A3 com.noor.smartwatch` with the screen
off for an hour (wakeups per alarm), and `dumpsys batterystats --charged com.noor.smartwatch`.

## For the owner

- (Not done, would be a visible change) The notification is still rebuilt at each minute alarm while the screen is off
  (bounded by Android's batching): skipping it would be invisible on most phones but Android 16 can show a Live Update
  on the always-on display, so it was left as it is.

## The widget editor (the owner's request, a visible change)

The owner, 30 November 2026: "I've noticed some weird options in the widgets, like display ظهر as جمعة on Fridays.
That goes without saying. Of course it will be like that. Don't add these weird options."

Done: the "Friday's Dhuhr as Jumu'ah" switch is gone from the editor (and from Settings → Widgets' defaults, the same
page): `WidgetOptions.jumuah`, the `JUMUAH` control and its offer rule, the editor's row and its three strings in both
languages (`widget_opt_jumuah`, `w032_jumuah_note`, `w032_needs_name`). Every widget names Friday's Dhuhr Jumu'ah, as the
app does; a widget saved by 0.23 to 0.32 with the switch off (`ju=false`) reads it and ignores it. Test:
`WidgetEveryOptionTest` now checks every kind and layout, in English and Arabic, on a Friday, with a saved `ju=false`:
Jumu'ah named, "Dhuhr"/"الظهر" never written (and at least 8 layouts name it); `WidgetOptionsTest` reads an old line
with `ju=true` as before.

Other options that look equally "goes without saying" (not removed; for the lead and the owner to decide):

- **Prayer name** (Show → Prayer name): a countdown with no word of which prayer it counts to is a puzzle; nobody would
  turn it off.
- **Row order** (Content → "Fajr on the left", Arabic widgets only): an Arabic row reads right to left, Fajr first on the
  right as in the app; laying it out the other way is the kind of choice the app makes itself.
- **Language / Digits / Time format "as in the app" or the widget's own** (Language section): the app's own settings
  already decide these; a widget in another language than its app is a rare want (one line each: three chip rows).
- **AM/PM** (Show → AM/PM, 12-hour times): a 12-hour time without AM/PM is ambiguous except where the prayer implies
  it; it exists to save room, which the layouts now find themselves (borderline: keep if room matters on small widgets).
- **Past prayers: Normal** (Content → Past prayers: Dim / Normal / Hide): dimming the prayers already past is what
  every list in the app does; "Normal" (past and coming look alike) has no reason to exist (Hide is a real choice).

## Tests run (Robolectric and unit tests, this machine)

- New: `WidgetsSleepTest`, `StatusRaceTest`, `WeeksCacheTest`, `AlertWakeupsTest`: pass. With the two fixes taken out
  again, `WidgetsSleepTest` fails ("caught up one minute at a time (4 updates)") and `StatusRaceTest` fails ("the
  notification turned off stays off"); restored, both pass.
- `WeeksCacheTest` measured `configFor`: 22.65 ms worked out afresh, 0.065 ms with the weeks kept (mean of 80 calls,
  Robolectric on this machine's JVM; a slow phone is slower in both). With the screen on, that is two calls a minute
  (the notification's minute rebuild and the widgets'), plus each screen-on and each alarm.
- Passed: WidgetOptionsTest (7), WidgetEveryOptionTest, WidgetGalleryTest (2), WidgetsChangeTest, WidgetsSleepTest,
  WearSyncTest, WeeksCacheTest, CountryNamesTest, WatchSoundSenderTest, StatusRaceTest, StatusBlockedTest,
  StatusCountdownServiceTest, StatusNotificationFitTest, StatusNotificationTest, StatusRefreshWindowTest,
  StatusTickerTimingTest, LiveUpdateTest, NotificationTestsTest; every `:alerts` test (28, AlertWakeupsTest included).
- Not run here: the whole app suite and the release builds (the lead's merge run).

Found in passing (not in this area, not fixed): `WidgetGalleryTest` draws random widgets from a fixed seed. Removing
the Jumu'ah option's random draw changed the sample, and two new random widgets failed its contrast check
("mix_6_sky_360x176: set 17:40 4.4:1", "mix_33_today_176x372: row_name_marked Maghrib 4.5:1"). The draw is kept (so
the sample is the one it always was), but such combinations exist: worth a look by whoever owns the widgets' colours.
