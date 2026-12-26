# Adhan and prayer alerts

Version 0.9.0. How Noor alerts at prayer times on the phone and the watch, which Android permissions it uses and why,
and what has and has not been verified.

## What the user can choose

| Choice | Where | Notes |
| --- | --- | --- |
| Alerts on/off | Adhan tab | Off until the user turns it on. Turning it on asks for the notification permission (Android 13+). |
| Alert on: Phone / Watch / Both | Adhan tab | The chosen device alerts; the other stays quiet. With "Both", each device posts its own alert and the phone's notification is local-only, so the watch never shows it twice. (25 December 2026) "Watch" with nothing there that will ring is said on the tab and where it is chosen, with "Alert on this phone": no watch with Minhad, a watch out of reach without alerts set, or a watch that keeps its own settings with its alerts off (`WatchGap`, `WatchReport.silentByItsOwnSettings`; `WatchGapTest`, `WatchSilenceTest`). The phone does not ring in the watch's place by itself. The home screen's bells say the same: "Will not sound", and a touch makes this phone alert (`watchGapIssue`; a watch in reach whose own settings stop its alerts is said on the Adhan tab only). |
| Per prayer: on/off | Adhan tab | Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha. Sunrise is off by default. |
| Per prayer: what plays (0.26) | Prayer page → Sound, or the Adhan tab's "Every prayer" → Sound for all five | The Adhan in a voice, whole or its opening ("Allahu Akbar, Allahu Akbar"); an alert sound; one of my sounds; a notification with the phone's sound; a silent notice. Stored as the modes ADHAN, ADHAN_SHORT, SOUND, CUSTOM, NOTIFICATION, SILENT as before. Sunrise never offers the Adhan. 0.27: one picker for prayers and alarms (`ui/adhan/SoundPicker.kt`): an alert sound whole or short (`PrayerAlert.shortSound`), Random among the alert sounds (`SoundIds.RANDOM_SOUND`, `RandomAdhan.pickSound`), a voice's usual or Fajr Adhan from its row, each row's length, and a player (pause, drag to seek) for previews. |
| Per prayer: sound | Prayer page | Fajr lists Fajr Adhans first; a Fajr Adhan is never offered for other prayers. Choosing a non-Fajr Adhan for Fajr shows a note. |
| Per prayer: volume, vibration, stop after | Prayer page, or for every prayer at once on the Adhan tab (not stop after) | Volume is a percentage of the alarm volume on a perceptual curve. Stop after 30 s, 1, 2 or 3 min, or play to the end (with a short fade); 0.27: or any length up to 10 min set by hand (Custom: minutes and seconds). On the Adhan tab the volume for every prayer is named "Master volume". |
| Reminder before each prayer (0.9.12) | Adhan tab | Off (default), 5, 10, 15, 20 or 30 minutes before. A notification such as "Asr in 15 minutes" (before sunrise: "Fajr time ends in 10 minutes") with the prayer's time and the place, on its own channel `noor_reminder` (the device's notification sound; follows Do Not Disturb like any notification). It comes for every prayer whose alert is on, on the device that alerts (both with "Both"), and disappears when the prayer begins. |
| Start softly (0.26; until 0.25 one "Gradual volume" for every prayer) | Prayer page, or for every prayer on the Adhan tab | Off by default: full volume from the first second. On: rises to the chosen volume over 10 seconds. Each prayer its own (`PrayerAlert.gradualSeconds`); 0.26's first start turns every rise off once. The alarms keep the one global setting (`AlertSettings.gradualSeconds`, 0 after that change). |
| Play in silent mode and Do Not Disturb | Adhan tab | **On by default since 0.9**: the Adhan plays on the alarm stream like an alarm clock, whether the phone is on vibrate, silent or not; under Do Not Disturb the system's own rule for alarms decides (if that rule blocks alarms, Noor says so instead of "playing" silently). Off: while the device is silent, on vibrate or in Do Not Disturb, the alert becomes a silent notification (vibrate-only when the ringer is on vibrate). Up to 0.8 this was off by default, which silenced the Adhan on every phone kept on vibrate: the main cause of "the notification comes but no Adhan". |
| Test this alert | Prayer page, Adhan tab | Arms a real alarm 5 s ahead (0.27; 10 s until 0.26) and runs the whole path (alarm → receiver → player service → notification). This is the way to check alerts on a device. (25 December 2026) Its notification says "Test alert" first on its line, so also folded, as it comes down over an app, and on the note it leaves; the ringing screen reads the plain line (`PlayRequest.screenBody`) and does not say it (`TestAlertSaysSoTest`). |
| Alert history | Adhan tab | The last 40 alerts on this phone and what actually happened to each: played (and for how long), stopped by the user, replaced by the default Adhan, played by the backup channel, quiet and why, late. "Share report" sends it with the phone's alert set-up as plain text. |
| Random from favourites | Prayer page (Adhan or Short Adhan) | Rotates through the Adhans marked ♡ in the library: each plays once before any repeats, never the same twice in a row; Fajr rotates its own (Fajr) recordings; for the full Adhan, favourites that exist only as an opening are skipped. Decided from the date and prayer (`RandomAdhan`), so phone and watch always pick the same; the watch receives every favourite it may need. Alert history names the recording that played. |
| Adhan library | Adhan tab | 18 recordings from 9 countries: search by place, country, mosque or reciter; filter by region, Fajr or favourites; preview at once (tapping another switches, to compare voices); ♡ favourites; "About this recording" with notes, both versions and the full credit. |
| My sounds | Adhan tab | Import MP3, M4A, AAC or WAV (also OGG, Opus, FLAC) up to 40 MB; rename, replace (keeps the id, so prayers using it keep working), delete (prayers using it move to the default Adhan, alarms to the phone's alarm sound; 0.27: the question says so first, and the sound picker's My sounds has Edit to delete from there). |
| The home screen's bell (0.27) | Home, each prayer's row | One touch goes round Sound → Notification → Silent → Sound (`AlertSettings.bellNext`); the sound that was chosen comes back as it was (`PrayerAlert.soundMode`, remembered while the prayer is a notification). A prayer switched off is turned on as it was set. A short line says what it is now ("Fajr: Notification"). |

## How it works

```
core/prayer   AlertSettings (choices, wire format) · AlertPlanner (which alarms; is a firing alarm still valid?)
alerts        AlertScheduler · AlertReceiver · SystemEventsReceiver · AdhanService · AlertPlayer
              AlertNotifications · SoundLibrary · CustomSounds          (Android library used by phone and watch)
app           Adhan screens, settings storage, WatchSoundSender
wear          AlertSection (permissions on the watch), ReceivedSounds
```

- **Same times everywhere.** Alarms are planned from `WatchConfig`, the object the screens, the tile and the
  complication use, including official timetables. `AlertPlanner` is pure Kotlin and unit-tested (DST included).
- **Scheduling.** One alarm per prayer (its next occurrence) with `setExactAndAllowWhileIdle`; without the exact-alarm
  permission, `setAndAllowWhileIdle` (may be late) and the Adhan tab says so. (0.36) Without it, Android may deliver an
  alarm up to three quarters of its wait late, at most an hour, the window counted from when the alarm is set: an Adhan
  armed at noon for Asr could come 50 minutes late and be only the "late" note. So a wake-up (`ACTION_REARM`, one inexact
  alarm, `AlertPlanner.wakeAt`) re-arms everything before the next alert or alarm, early enough that even delivered as
  late as Android may it comes first; each asks for the next, until the last wait is at most 12 minutes (a window of 9,
  under the 10 minutes an alert may be late). It only re-arms (same alarms, same times, same rules: nothing is called
  twice); with exact alarms there is none. The welcome, the Adhan tab, the alarms' page and the history still ask for
  "Alarms & reminders". Re-armed after every alarm, on settings,
  location or timetable changes, after a restart, an app update, a clock or time-zone change, and when the exact-alarm
  permission is granted.
- **Firing.** The receiver re-checks the alarm against current times and choices: on time → alert; more than 10 minutes
  late (device off or in deep sleep) → a quiet "the time began at …" notification instead of a late Adhan (0.36: it stays
  90 minutes; it stayed until the next prayer, so one posted after that, Fajr's after sunrise, went in a minute); moved,
  turned off or moved to the other device → nothing. A prayer's notification (and the one left after its Adhan) goes
  when the next prayer begins, at most 90 minutes later (0.22: it always stayed 90 minutes, so Maghrib's was still
  shown at Isha, and Fajr's after sunrise); so does every note of an alarm set before a prayer.
- **Reminders (0.9.12).** `AlertPlanner.reminders` gives each alerting prayer's next reminder; `AlertScheduler` arms
  one plain exact alarm per prayer for it (not an alarm-clock alarm, so Android's "next alarm" stays the Adhan; inexact
  without the exact-alarm permission), re-armed with the prayer alarms. A reminder that would come before the previous
  prayer has begun (short gaps at high latitudes or with large personal offsets) is left out. (0.36) One whose time has
come and which Android has not delivered yet keeps that time when everything is re-armed (`keepDueReminders`, as the
prayers' and the alarms' own); a reminder is claimed as it is delivered (`AlertStore.claimReminder`). When it fires,
  `AlertPlanner.onRemind` re-checks it: turned off, times moved later, or under a minute left → nothing; a little
  late → it states the minutes really left. Reminders are not recorded in Alert history (they are only a
  notification). Stored as `pre=<minutes>` in `AlertSettings`, written only when set, so watches up to 0.9.11 ignore
  it and settings without a reminder encode exactly as before.
- **Never silently failing (0.9).** Every alert ends in one recorded outcome (`AlertLog`, shown as Alert history). If
  the chosen sound cannot be played, Noor's default short Adhan plays instead and the notification says so. If Android
  refuses to let Noor start its player at all (Android 12+ forbids starting it from the background without the
  "Alarms & reminders" permission, with exceptions: "Without exact alarms: what is promised" below), the **backup channel** `noor_adhan_backup_2` is used (0.32: `noor_adhan_backup` until
  0.31, deleted; it named its sound by the resource's number, which later builds gave to other files): its own sound is the short
  Makkah Adhan (`alerts/res/raw/noor_backup_adhan.ogg`, byte-identical to the credited library file, checked by
  `BackupSoundTest`), which Android's notification system plays itself on the alarm stream, so no permission is needed.
  The player no longer gives up when another app keeps audio focus, and a player that is not ready within 8 s counts
  as a failure rather than hanging in silence.
- **Playing.** A foreground service (`mediaPlayback`) plays on the alarm stream with audio focus (music pauses; a call
  stops the Adhan), a wake lock while playing, the gradual rise, the optional limit with fade, and a notification with
  **Stop** (dismissing it stops too). Nothing ever plays without a visible Stop: if notifications are not allowed,
  nothing plays.
- **Substitutions are always stated.** If the chosen sound cannot be used (an imported file was removed, a recording has
  only its opening, a full recording has not reached the watch yet), the notification says what played instead.
- **Watch.** The watch carries the short Adhans and the alert sounds. A full Adhan or an imported sound chosen for a
  prayer that alerts on the watch is sent from the phone over a Data Layer channel (`/noor/sound/<id>/<ext>`) once;
  the watch reports what it holds (`WatchReport.sounds`) and removes files no longer used. The watch also reports
  whether it may post notifications and set exact alarms; the phone shows that in the Adhan tab.

### Android 17 and audio started from the background (0.9.7)

Android 17 restricts audio that an app starts while it is not visible: focus can be refused and playback silenced
unless the app is running a suitable foreground service or the user can see it. The owner's Fold (Android 17) logged
every scheduled Adhan as "played 0 s" while tests played. Since 0.9.7:

- Prayer alarms are **alarm-clock alarms** (`AlarmManager.setAlarmClock`, `AlertHost.alarmClockAlarms`, phone): shown to
  the user as the next alarm, exempt from Doze and from the background-start limits.
- The Adhan notification has a **full-screen alert** (`AdhanAlertActivity`: over the lock screen, turns the screen on,
  Stop; 0.33: redesigned, "The ringing screen (0.33)" below) where Android allows it (`USE_FULL_SCREEN_INTENT`; on Android 14+ the user can turn this off). The
  playing notification must not use `setSilent()`: that makes it a "silent" group child, for which Android suppresses
  heads-up and full-screen alerts (the Adhan channel has no sound of its own; `setOnlyAlertOnce` is used instead).
- (Wear alerts audit, 16 December 2026) **The watch's vibrating Adhan channel** `noor_adhan_buzz` ("Adhan · Vibrate",
  `AlertHost.buzzingNotice`, the watch only). Google's Wear OS 6 does not launch full-screen intents, and brings up as a
  heads-up only a notification that vibrates; the quiet `noor_adhan` never came to the watch's screen. On the watch a
  prayer set to vibrate (or any prayer on a device with no speaker) now posts its playing notification on
  `noor_adhan_buzz`: importance high, no sound, the player's single pattern (0, 500, 250, 500, 250, 900 ms), the
  alarm's usage asked for. (On the Wear OS 6 emulator it is Wear's own system UI that vibrates for a notification, with
  the channel's pattern but as a notification's vibration, whatever the channel asks.) The player then does not
  vibrate (`AdhanService`: never twice), except when Android will not vibrate for the notification: in Do Not Disturb
  (any filter but "all", which is what the watch's Bedtime mode turns on) and in Wear's theater mode
  (`AlertNotifications.noticeVibrates`): then the player vibrates too, as an alarm. On the emulator, theater mode muted the
  Adhan itself too (Android's "play audio" app op: the player ran, nothing was heard), nothing vibrated and no heads-up
  came (Stop is in the notification list and behind the icon); the history then records the alert as `QUIET_BY_CHOICE`
  with the detail "muted by theater mode" (`AdhanService.mutedByTheater`, `TheaterModeHistoryTest`), not as played; in Do Not Disturb (priority, alarms allowed) the Adhan sounded, the heads-up came on a raised wrist,
  and Wear's system UI did vibrate for it, but a filter that holds alarms back would not. When both vibrations come at
  once, Android keeps the alarm's and leaves the notification's out (listed "ignored_for_higher_importance" in
  `dumpsys vibrator_manager`): seen on the emulator, the watch vibrated once.
  Updates do not vibrate again (`setOnlyAlertOnce`); an alert taking another's place
  is posted anew and does. **Migration:** existing watches have only `noor_adhan`. It is neither deleted nor changed:
  it stays, with whatever the user set on it, for prayers set not to vibrate. `noor_adhan_buzz` is a new ID, made the
  first time at no higher an importance than the user left `noor_adhan` at (turned off stays off, turned down does not
  pop up). Whenever `noor_adhan_buzz` cannot vibrate and pop up (the user turned it down or its vibration off, or
  notifications are off; `AlertNotifications.canBuzz`), the quiet channel is used and the player vibrates, as before. The
  phone has no such channel (`PhoneAdhanChannelUnchangedTest`). On the watch the notice's tap opens the watch's Adhan
  screen (`NoorWearApp.decoratePlaying`), and its Stop action is on the heads-up itself. Wear OS never vibrates for or
  brings up a notification that is an Ongoing Activity, so the watch's Ongoing Activity (its icon on the face) is now a
  quiet notification of its own (id 4102, `noor_adhan`), put up with the playing notification and taken away when the
  sound ends (`AlertHost.playingEnded`).
- `AdhanService` starts the sound only once Android reports it in the foreground (it waits up to 1 s).
- `AlertPlayer` no longer stops when audio focus is lost or refused: only a phone call stops the Adhan. If playback ends
  early or the player fails once sound has come out, it resumes where it was (at most three times). The history records
  why it ended. (25 December 2026) The user's own recording that ends before its stated length is first read through for
  its last sound: an mp3 without the header that gives its length is only guessed at, and its ending was heard again up
  to three times (`WrongLengthRecordingTest`). A player reopened that never becomes ready counts as one more error.
- (25 December 2026) Where Android refuses the foreground to the service already started (Android 15 and later, in the 20
  seconds after a restart's broadcast), Android plays the backup itself (`ForegroundRefusedTest`), as where it refuses
  the start.

`AdhanPlaybackTest` covers the alarm type and the focus and call rules; `tools/devicetest/alert_e2e.sh` has `scheduled`
and `scheduled-hardened` scenarios that let the real prayer alarm fire (device clock moved to 45 s before it), the latter
with Android 17's hardening at its strictest (`cmd audio set-enable-hardening enable`).

### Without exact alarms: what is promised (25 December 2026)

With "Alarms & reminders" off (Android 12 and later):

- **Promised: the backup.** Android itself plays the short Adhan with a notification (`noor_adhan_backup_2`), whatever
  sound was chosen. It needs what every alert needs: notifications allowed, and the alarm volume up.
- **Not promised: the minute.** Android may deliver the alarm minutes late ("Scheduling" above); an alarm more than 10
  minutes late becomes the quiet "the time began at …" note, without an Adhan.
- **Not promised: the full, chosen Adhan.** It often plays all the same, and that rests on the prayer notification's
  countdown. Where Minhad draws that countdown itself (a Live Update, from Android 16; or digits that are not the
  phone's), its foreground service `StatusCountdownService` runs, Android counts Minhad as in the foreground, and lets
  the Adhan's player start; its log says `Allowed … code:PROC_STATE_FGS`. Where Android's own Chronometer counts, no
  service runs and Android refuses (`Disallowed … code:DENIED`). The service is no ground for a promise: the
  notification can be turned off, Android can end the service and then allows it back only at certain moments, and
  Android's list of exceptions
  (developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) does not name a running
  foreground service. That list does name an app on screen and battery optimisation turned off for it; Minhad's Adhan
  was not tested for those two.

- **Not promised: that a ring which Android cuts short goes on.** The spare alarm under it must be exact ("The net under a ring").

Seen with exact alarms off, the test alarm, the app closed (`alert_e2e.sh`, `no-exact` and `no-exact-closed`):

| Android | The countdown's service | Android on the start | What sounded |
|---|---|---|---|
| 14, 15 | not needed (the phone's digits) | `DENIED` | the backup |
| 14, Arabic digits | running | `PROC_STATE_FGS` | the chosen Adhan, 31.9 s |
| 14, Arabic digits | ended | `DENIED` | the backup |
| 17 | running | `PROC_STATE_FGS` | the chosen Adhan, 31.9 s |
| 17 | ended | `DENIED` | the backup |

The alarms came 0.6 to 68 s late, set 45 or 90 s ahead; a real prayer's is set hours ahead. With exact alarms on, the
alarm itself gives the right to start, and none of this matters.

For the day Minhad targets Android 17 (API 37; now 35): Android's page on background audio
(developer.android.com/about/versions/17/changes/bg-audio) asks more of an app that targets it, and waives that for the
alarm stream only with the exact-alarm permission. The full Adhan without exact alarms may then start and be silent.
Not tested; `no-exact` must be looked at again with that change.

### A quick start, and "played" means heard (11 December 2026)

Found at Asr on an emulator whose computer was heavily loaded: Android reported Noor "not responding"
("executing service AdhanService, waited 21203ms"), and the Adhan was never heard although the history would have said
it played.

- **Android gives the service 20 seconds** for `onCreate` and `onStartCommand` together, counted until
  `onStartCommand` returns, not until the notification is up. The notification went up in time (about 5 s in), but the
  sound was then set up inside `onStartCommand`: the alarm volume (`AlarmVolume.take`: a dozen calls to Android's audio
  service and two writes to the disk), audio focus and opening the player took over 16 s more on that machine. Now
  `onStartCommand` only puts the service in the foreground (with the notification and Stop) and returns; the sound
  starts in the next message on the main thread, a moment later. A Stop that comes in between ends the alert, with the
  history closed as "stopped" (`AdhanService.sounding` tells the sound being replaced from the new one's).
- `onCreate` makes the notification categories only if one is missing (`ensureChannelsIfMissing`: one call to Android
  instead of about ten; the apps make and rename them at their start and when the language changes).
- The service's history changes are written off the main thread, in order (`AlertLog.updateSoon`, on `alertScope`);
  `AlertLog.all` first waits for those already asked, so the history never reads behind them.
- **"Played" means sound came out.** The player used to count a sound as started as soon as it was told to start. On
  that emulator the decoder then failed four times in a row before any sound came out; each failure was "recovered" as
  though the Adhan were sounding, for 3.5 minutes, and neither the fallback nor Android's backup Adhan came. Now
  `AlertPlayer` counts a sound as heard only once the player's place has moved past 0 (it looks every 250 ms after
  telling it to start), or the sound ran to its end. A failure before that is nothing heard: the service goes on to Noor's
  short Adhan, then Android's backup Adhan, as for a file that cannot be opened, and the history says why ("player error
  ... before any sound came out"). A player whose place has not moved 8 s after it was told to start counts the same
  ("no sound came out within 8 s"), like one that is not ready within 8 s. Only a sound that has been heard is resumed
  after an error. A sound that took 2 s or more to come out is noted in the history.

`AdhanServiceStartTest` covers both: nothing of the sound is set up before `onStartCommand` returns, Stop in between,
a decoder failing before any sound (no recovery, not "played"), and the fallback, then the backup, with their history.
The emulator's ANR itself came from the load on its computer (other apps on it stopped responding at the same moment);
the change makes Noor's part of the wait short, which matters most on slow watches and busy phones.

## Alarms before and after the prayers (0.17)

0.27: up to 24 hours before or after the prayer (`PrayerAlarm.MAX_MINUTES` = 1440; 239 until 0.26): "24 h before
Fajr" rings the day before, at about Fajr's time; the planner looks for prayers from two days back to two days past the
week. Each alarm has its own volume (`PrayerAlarm.volumePercent`, the 13th field of its entry; 100 when absent, as every
alarm rang until 0.26), and may ring with a voice or an alert sound at random.

The user's own alarms, a number of minutes before or after a prayer ("25 minutes before Fajr"), live in
`AlertSettings.alarms` (`PrayerAlarm`, core). They ring on the phone only (`AlertHost.ringsAlarms`), whether or not
the Adhan is on. `AlertScheduler` arms one alarm-clock alarm for each that is on (its next ring from
`AlarmPlanner.next`); `AlertReceiver` checks it again as it fires (`AlarmPlanner.onFire`: turned off or deleted, the
prayer moved later, or more than 10 minutes late: no ring. 0.36: more than 10 minutes and up to 3 hours late, an alarm or
its snooze posts a quiet "Missed alarm: Wake up, 4:30 AM" (`AlarmPlanner.missed`, `AlarmDispatcher.missed`, 90 minutes,
in the language and digits chosen) and a line in Alert history (`ALARM_MISSED`, with the alarm's name); until 0.35 it
vanished without a word. After a restart the scheduler keeps such a ring, and a snooze, up to those 3 hours so that
it is said. A snooze's "Snoozed until …" note now goes as it is delivered, before anything else) and `AlarmDispatcher.ring` sounds it through `AdhanService`
like the Adhan (same quiet rules, same foreground service and full-screen screen), but with the phone's alarm sound
(`SoundSource.System`), or the user's recording, over and over for at most 10 minutes, with a repeating vibration and
Snooze. An alarm never plays the Adhan, and never falls back to the backup Adhan. A notification-only alarm posts on
the reminder channel. Snooze arms a one-off alarm (request code 7100 + 200 + id) and posts "Snoozed until …" with
Dismiss. "Try it" arms a one-off alarm in 5 seconds that carries the alarm itself.

0.35, "Skip" (off for one ring, back by itself, as Samsung's Clock does): `PrayerAlarm.skipDate`, the 14th field of
its entry (written only when set, so an alarm with none encodes exactly as in 0.34; older readers stop before it),
names the skipped ring by its **prayer date** (`PlannedAlarm.date`), never by its time or the phone's calendar date
("3 h after Isha" rings after midnight, "24 h before Fajr" the day before). `AlarmPlanner.nextIn` passes that ring
over (so the plan, the list, the header and Android's next alarm follow), `onFire` and `AlertScheduler.keepDue` refuse
it, and a snooze of that day does not ring. Skip targets `AlarmPlanner.skipTarget`, the next ring strictly after now;
it cancels the alarm's snooze. Turning the alarm off or on, or saving it from the editor, clears the skip; a skip more
than two days gone is cleared when another is set. The card shows "Skip"; skipped, it is a little dimmed and says
"Skipped today · Rings again Thu 4:27 AM" with Undo (`AlarmCard`, `Rings.skipped`; since 0.37 "tomorrow" or "today" when it is).

### Snooze as Samsung's Clock has it (15 December 2026)

The owner: "Implement the same thing as the Samsung Clock app [for snoozing an alarm] ... Implement it the same way
that Samsung does." What Samsung's own pages say, with sources, and what they do not: `reports/snooze-1215/SAMSUNG.md`
(outside the repository).

- **Per alarm, Interval and Repeat** (`PrayerAlarm.snoozeMinutes`, `snoozeRepeat`). Interval 5, 10, 15 or 30 minutes
  (`SNOOZE_CHOICES`), or Custom, any of 1 to 60 (`MAX_SNOOZE`); 0 is Snooze off. Repeat 3 times, 5 times or Forever
  (`REPEAT_CHOICES`, `SNOOZE_FOREVER` = 0). A new alarm has Samsung's default, 5 minutes and 3 times. Until then the
  choices were 5, 10 or 15 and a new alarm had 10, with no limit.
- **Migration.** The repeat is the 15th field of an alarm's entry. It is written only when it is not 3, after the
  skipped date or an empty field, so an alarm with 3 encodes exactly as before, and every alarm saved before reads as 3.
  The interval and the on/off switch stay as the user had them (`SnoozeRepeatTest`).
- **The count.** Each snooze of a ring carries how many times it has been snoozed: on its alarm
  (`EXTRA_SNOOZE_COUNT`), in the snooze kept for a restart (`noor_snoozes`: `alarmId|date|at|alarmText|count`; an
  entry from before reads 0), and in the ring's `PlayRequest.snoozeCount`. A restart or an app update re-arms the
  snooze with its count. A call's 5-minute put-off passes the count on unchanged.
- **The last ring has no Snooze.** `PrayerAlarm.canSnooze(snoozed)` is the one place that decides. With 3 the alarm
  rings, then up to three snoozed rings, and the third of those has no Snooze. The dispatcher then sends
  `snoozeMinutes` 0 and no label, so the ringing screen, its notification and the volume keys all offer Stop only (no
  change to the ringing screen's code). Samsung's pages say only that the alarm stops snoozing at its count, so this is
  behind one switch, `PrayerAlarm.LAST_RING_HAS_NO_SNOOZE`. Turned off, Snooze stays on every ring and the count limits
  only the snoozes an alarm makes by itself.
- **Left ringing, it snoozes by itself** while its repeats last (Samsung: "if you miss the alarm while snooze is on, it
  keeps sounding up to the set count"; `PrayerAlarm.snoozesByItself`, `PlayRequest.snoozeByItself`,
  `AdhanService.ended`). It rings for its 10 minutes (`RING_SECONDS`; a Galaxy user reports one minute on Samsung, which
  is UNCONFIRMED), then is snoozed with its interval, counted. On its last ring it stops and stays in the shade, as before.
- **The snoozed notification** (`AlertNotifications.snoozedNote`): the alarm's name; "Snoozed until 6:05 AM", the time
  it rings again (Samsung before One UI 8.5); a countdown to it where a notification's time stands (One UI 8.5's live
  countdown; Android writes it in the phone's digits, so only where those are the app's: Minhad in Arabic digits on an
  English phone showed "00:37" there on the emulator, `phoneWritesDigitsOf`); and **Dismiss**. It can be swiped away, as Samsung's can (Samsung Japan: once it is gone, the alarm is
  turned off in Clock); the snooze still rings. Until then it was ongoing.
- **The list.** A snoozed alarm's card says "Snoozed · Rings again today 6:05 AM" with **Dismiss**
  (`AlarmScreen.SnoozedStrip`, `AlertScheduler.snoozed`, a StateFlow kept by every snooze made, claimed or cancelled).
  Samsung's own list is not documented (UNCONFIRMED); the line makes a snooze whose notification was swiped away still
  easy to stop.
- **The editor.** Snooze is a page of its own, as Samsung's: its switch at the top, then Interval (5, 10, 15, 30 minutes,
  Custom on a wheel of 1 to 60) and Repeat (3 times, 5 times, Forever). A choice made while it is off turns it on. The
  row says "5 minutes, 3 times".
- Not done: Samsung's ± on the ringing screen to change the snooze length while it rings (the ringing screen is
  another branch's work).
- Debug hook: `com.noor.smartwatch.debug.ALARM` takes `--ei snooze 1 --ei repeat 3` (repeat 0 is Forever).

0.35 bug hunt, the alarms' failures: a snooze is claimed as it is delivered (`AlertScheduler.claimSnooze`, as
`AlertStore.claimAlarm` claims a ring): one dismissed, replaced or delivered twice does not ring, and `rearmSnoozes`
works under the same lock. A call no longer drops an alarm: one due during a call, or ringing when a call comes, is put
off 5 minutes ("A call came in: snoozed until …"), for at most an hour after its time (a call app that leaves the phone
"in a call"); then the silent note as before. The Adhan keeps its rule (a call ends it). Where Minhad cannot start the
player for an alarm (no exact alarms on Android 12+, or the player failed), Android rings the phone's alarm sound with
an insistent notification on `noor_alarm_backup` (`postAlarmBackup`), and the note says why. Without exact alarms the
Alarms page shows a blocking "Alarms cannot ring…", and the editor asks for them on Save (a word on why, then Android's
own "Alarms & reminders" page). Before the first unlock an alarm rings with `DEFAULT_ALARM_ALERT_URI` (the media file's
own address cannot be read then). `AdhanService` holds a 15 s wake lock from a play request until the sound has started,
stops for its latest start only (`stopSelf(startId)`), and a sound that takes another's place alerts again (its screen
and heads-up come back). A tried alarm's notes use slot 0. A periodic job (`AlertsSafetyWorker`, every 12 h) re-arms
everything, should Android have removed the exact alarms when "Alarms & reminders" was turned off.

## An alarm's notice before it rings (0.37, 11 December 2026; Samsung's since 15 December 2026)

The owner: "Whenever a user has an active alarm scheduled, the app must automatically send a notification exactly 30
minutes before the alarm is scheduled to ring. And it would give the user the option to skip the alarm for today or
not." (`alerts/.../UpcomingAlarms.kt`; the times in `AlarmPlanner.HEADS_UP`, `headsUp`, `ringOf`.) Then, on 15 December
2026: "even for the notification that asks you if you want to dismiss the upcoming alarm. Implement it the same way that
Samsung does." Samsung Clock's "Upcoming alarms" notification has Dismiss, which turns off that one ring. Its lead
time is not on any Samsung page: Galaxy users on One UI 7 and the S25 report 30 minutes, others an hour or a few minutes
(`reports/snooze-1215/SAMSUNG.md`). Then Samsung's own Galaxy S22 User Guide (Clock, Alarm settings, p. 76): "Tap
Upcoming alarm notification to choose the number of minutes before an upcoming alarm". So since 15 December 2026 it is
the user's choice, for every alarm: the Alarms tab's ⋮ > Settings (`AlarmSettingsPage`), "Upcoming alarm notification",
5, 10, 15 or 30 minutes (`AlertSettings.ALARM_NOTICE_CHOICES`; Samsung's list of choices is not printed anywhere found),
30 by default (`alarmNoticeMinutes`, written as `anotice=` only when not 30: settings written before read 30;
`AlarmPlanner.leadOf`). Under the choices, a row opens Android's settings of the "Upcoming alarms" channel: its switch
turns the notices off, as on a Galaxy.

- **Which rings.** The next ring of every alarm that is on, as `AlertScheduler` arms it (the same plan: a skipped ring is
  passed over, a ring due and not yet delivered is kept), on the device that rings the alarms (the phone). Every alarm
  repeats, and all of them are tied to a prayer ("30 min before Fajr"), so the notice moves with the prayer. Never for a
  prayer's Adhan, a snooze or an alarm being tried, nor for an alarm whose sound is "Notification" (it does not ring: a
  notice half an hour before a notice would be noise; its skip from the list is still in the history).
- **When.** The lead time chosen (30 minutes unless changed) before the ring, by a plain exact alarm (request code 7500 + id; not an alarm-clock alarm, so
  Android's "next alarm" stays the alarm itself). It is worked out again at every re-arming: a restart (also before the
  first unlock, from the Direct Boot copy), an app update, a clock or time-zone change, a prayer time that moved, an
  alarm saved, turned on or off, deleted or skipped, the lead time changed. An alarm made, turned on or moved with less
  than the lead time and more than a minute to go gets its notice at once (so does one whose lead time is made longer
  than what is left); a notice already shown earlier than a lead time made shorter since goes, and comes again at its
  new time (`UpcomingLeadTest`); in the last minute, none (`AlarmPlanner.HEADS_UP_LAST`). The notice's own
  alarm does nothing but re-arm: the re-arming posts it from the times and alarms as they are then, so a notice of a ring
  changed meanwhile never shows. Without "Alarms & reminders" it is armed inexactly and the scheduler's wake-ups bring it
  forward, as the reminders' (it can then come up to about 9 minutes late, still before the ring; the re-arming says so
  in the log, and a skip made then is recorded with exact alarms off, as the history shows for alarms).
- **The notice.** Its own category, `noor_upcoming` ("Upcoming alarms"): default importance, no sound, no vibration, no
  heads-up, no full screen, category "reminder", local to the phone. Since 15 December 2026 "Upcoming alarm", under it
  the time and the alarm's name ("5:30 AM · Wake up · 30 minutes before Fajr"), in the language, digits and 12/24-hour
  clock chosen in Minhad. One button, **Dismiss** (the phone must be unlocked: `setAuthenticationRequired`, because the
  skip is written to the app's settings, which cannot be read before the first unlock, and nobody should skip an alarm
  from a locked phone in a pocket). Until then "Alarm at 5:30 AM" with Skip today and Keep. The notice's wording and
  its button's label are not on any Samsung page; they follow the category's name and the snoozed notification's
  Dismiss. A tap opens the Alarms tab. It goes by itself at the ring's time, when the alarm rings, and when the ring it
  names is no longer the alarm's next ring (edited, turned off, deleted, skipped in the list, moved). Swiping it away
  changes nothing, and it does not come back for that ring.
  (25 December 2026) On Dismiss it goes only once the skip is written. Where it cannot be (the phone's storage full), it stays
  and says so: "This could not be saved. Your alarm will still ring." Where the settings are not there at that moment, the
  ring is looked up in the alarms' copy; until 0.37 the notice then went without a word, and the alarm rang. The skip itself
  is not kept with the alarms' copy: the next re-arming goes by the settings, and the alarm's card would show it unskipped.
  `SkipNotSavedTest` (a prayer's Adhan sounds in every case).
- **Dismiss** (until 15 December 2026 "Skip today") writes `PrayerAlarm.skipDate` for that ring's prayer date (`AlertHost.setAlarmSkip`; on the phone the
  same transaction as the list's own Skip), cancels a snooze of the alarm, and re-arms, all while no other re-arming runs
  (`AlertScheduler.exclusive`): the ring's alarm and its notice go, the next ring and its notice are armed. Only that
  ring: the alarm stays on, and a repeating alarm rings on its next day. The notice goes, with nothing in its place, as
  Samsung's does; the alarm's card in the list says "Skipped today" with Undo. (0.37 put "Skipped" · "Your 5:30 AM alarm
  won't ring today" with **Undo** in its place, and had **Keep**. Neither is posted now. Their buttons on a notice posted
  before the update still work: Undo, while the ring is still to come, lifts the skip; Keep puts the notice away for
  good.)
- **The list** shows the skipped ring as it has since 0.35 (with Undo): the notice writes the same skip. Since 0.37 it
  names the next ring as an alarm clock does: "Skipped today · Rings again tomorrow 4:27 AM" (or "today"), and the
  weekday only two days or more ahead ("Rings again Thu 4:27 AM"). Until then always the weekday, so a daily alarm
  skipped on a Monday said "Tuesday" (`ringsAgain` in `AlarmScreen.kt`, `AlarmRingsAgainTest`, which also checks the
  ring named is the very next one).
- **One-time alarms.** Minhad has none: every alarm rings on the days of the week chosen, at least one (the editor allows
  no fewer). Dismiss is therefore always "this ring only"; the alarm rings on its next day by itself. The nearest
  thing to a one-time alarm, one set for a single day of the week, rings again a week later. Nothing turns an alarm off.
- **History.** Every skip of a ring still to come, from the notice or the list, is a line in Alert history
  (`AlertOutcome.ALARM_SKIPPED`: the alarm's name, the ring's time, when and from where it was skipped, whether exact
  alarms were allowed). A skip lifted before its ring while the alarm is still on (Undo, or the alarm saved from the
  editor) becomes `ALARM_SKIP_UNDONE` ("it rings as set"); one turned off or deleted while skipped stays a skip (it did
  not ring), with why. Worked out at every re-arming (`UpcomingAlarms.reconcileSkips`), so every way a skip begins or
  ends is caught. The history's row shows no "on time"/"late" for these: a skip is set before its ring.
- **After a restart** Android empties the shade: a notice of a ring still to come is posted again, once
  (`Settings.Global.BOOT_COUNT` is kept with it). A dismissed ring has nothing to post.
- **The watch.** The watch does not ring the alarms (`AlertHost.ringsAlarms` is false there; the watch app has no alarms
  at all), so a skipped ring cannot ring on the watch; the watch arms and shows no notice, and the phone's notice is
  local to the phone, as every alert of Minhad's.
- Debug hooks (debug builds only): `com.noor.smartwatch.debug.ALARM` (`--ei in 31 --es label "Wake up"`: an alarm ringing
  31 minutes from now) and `ALARM_STATE`.

## The ringing screen (0.33)

The full-screen alert of the Adhan and of the alarms (`app/.../adhan/AdhanAlertActivity.kt`, `RingScreen.kt`,
`RingSky.kt`; the design is in DESIGN.md, "The ringing screen (0.33)", and RING_033_NOTES.md). What it does to the
sound is what it always did; what changed is how it looks and how it is touched:

| On the screen | What it does |
| --- | --- |
| **Stop** (0.35: the Adhan's, and an alarm's without Snooze, one large gold button, tapped; an alarm's with Snooze, a pane of glass above its gold Snooze (0.37: the gold one at the foot, Snooze the glass above); it was "Slide to stop" in 0.33 and 0.34, see below) | `AdhanService.stop`, as the old Stop button; the screen is gone at once (a 200 ms exit) |
| **Snooze** (an alarm with Snooze; 0.35: the large gold button at the foot; 0.37: the pane of glass above Stop) | `AdhanService.snooze`, as before; "Snoozed until …" shows for 2.5 s with nothing to touch, then the screen goes (the notification keeps "Stop alarm") |
| **A volume key** (0.35, while it rings; from Android 17 on with another app in front too, "The volume keys outside the ringing screen") | the Adhan stops; an alarm with Snooze snoozes; an alarm without Snooze stops |
| **Hide and keep playing** (the Adhan and the prayers' other alerts, 0.35: at the top under the status bar; 0.37: a pane of glass directly above Stop, at the foot; Back does the same for an alarm, as before) | the screen goes, the sound plays on, Stop stays in the notification; a touch on the notification brings the screen back (26 December 2026) |
| the sound plays to its end | the screen stays, with what sounded and **Done**, for at most half a minute, no longer holding the phone's screen on; it closes when the screen goes off. (Until 0.32 it vanished at once.) |
| the sound is stopped elsewhere (the notification's Stop, a call, an alarm nobody stopped in its ten minutes) | the screen goes, as before |

The screen only reads the service: `AdhanService.nowPlaying` (0.33: also the prayer, what was asked to play, the rise,
the limit, the alarm's Snooze minutes) and `AdhanService.progress` (where the player is in the sound; read four times
a second while the screen is in sight, for the line of light and the time left). `RingScreenFeedTest` holds both.
The window's flags (over the lock screen, turn the screen on, keep it on while ringing), the full-screen intent and
the heads-up fallback are unchanged.

**Android 16's grouping (alerts audit, 16 December 2026).** The playing notification is *colorized* (Minhad's gold
behind it in the shade). On Android 16, with two or more of Minhad's notifications in the shade (the morning's "Fajr"
note and the playing one, for example), Android put the playing one into the app's automatic group and marked it
silent, and SystemUI then refused its full-screen intent ("FSI suppressed: suppressive setSilent notification"): Dhuhr
sounded on time with the screen off, but its screen, and so a volume key's Stop, never came. Android never groups a
colorized foreground-service notification. `PlayingNotForceGroupedTest` holds it.
(25 December 2026) Android 7 to 15 group by themselves too, from an app's fourth notification on, whatever has neither a
group nor a sort key: the Adhan sounding was one line in Minhad's folded group, its Stop two touches away. There the
playing notification has a sort key, which keeps it out of that group.
Its gold measured in the shade (English and Arabic, light and dark theme): the text 5.3:1 on the gold, the Stop
button 13:1.

**One alert taking another's place (alerts audit, 16 December 2026).** Android 16's SystemUI decides on the
full-screen screen only for a notification newly posted; an update of one already there gets only a heads-up decision,
refused while the phone sleeps ("PEEK suppressed: device not in use"). So an alarm whose screen had been put away,
replaced by Fajr's Adhan with the phone asleep, sounded with no screen. The playing notification now changes id when an
alert takes another's place (4100 and 4101 in turn, `AlertNotifications.ID_PLAYING_2`): the service is put in the
foreground with the new one first, then the old one is taken away, so there is never a moment without one. Stop,
Snooze and a volume key act on whichever is current. `PlayingReplacedPostsAnewTest` holds it; on the emulator the
case (an alarm's screen put away with Back, the phone asleep, Fajr replacing it) brought Fajr's screen up three times
out of three.

**The main thread on the alert path (alerts audit, 16 December 2026).** Two ANRs on an emulator starved by a busy PC
were looked into: in both, Android itself was frozen (system_server's watchdog fired four times, 15 to 17 s, and
SystemUI's input timed out), and Minhad's main thread was waiting in Android's own code. StrictMode on the bench build,
a prayer alarm reaching a cold process with the phone asleep: the receivers hand their work to a coroutine
(`goAsync`), the services' `onCreate` and `onStartCommand` read no settings and work out no times, the ring screen's
pictures load on a thread of their own. What was left on the main thread was the alerts' preference files opened through
a device-protected storage made afresh at every call, each opening looking for the folder on the disk again (some twenty
`File.exists` in each Adhan, 1 to 80 ms each there): it is made once per process now (`DeviceStorageOnceTest`). Two
writes stay on purpose: the phone's alarm volume written down before Minhad raises it (if the process died a moment
later, the phone's own volume could not be put back otherwise), and the note cleared when it is put back (an `apply`
there would be written on the main thread all the same, as Android finishes pending writes when the service stops).

### 0.37: the living scene, the motion, real buttons, and the du'a after the Adhan

The owner, 11 December 2026: the screens "don't look that beautiful ... none of the animations that I wanted"; Hide and
keep playing "doesn't even look like a button"; "make sure they have breathtaking animations"; and, on the first draft,
"why does the screen still look so bland and empty and dead". What changed (the sound, Stop, Snooze, the volume keys,
the notification, the window's flags and the screen before the first unlock are as they were):

- **The scene, a draft rejected**: the home screen's own live sky and scenery behind the words was tried and shown
  to the owner, who rejected it ("makes no sense. i hate this idea. make something more breathtaking"). It was taken
  out again (it is in the branch's history), as were three abstract concepts that followed it (rejected too). The
  screen keeps the 0.33 picture: the Earth's edge under the sky of the moment.
- **The motion** (`RingScreen.kt`): one entrance of 1.8 s, which starts when the window is in sight.
  - The light opens in bloom over the horizon and settles into its breath.
  - The sign, the name, the time and the place come up on a soft spring, one after another. The buttons come in first of
    all, with the scene (25 December 2026; until then they were last).
  - (25 December 2026) Over the lock screen Stop is there with the window's first frame, before the screen is composed:
    a light view of its own (`EarlyStop`), the same button at the same place (`EarlyStopMatchesTest`, all eleven
    languages, the largest text), which gives way to the screen's own once that is whole. It keeps the same guard: a
    touch in its first 350 ms, beside it or sliding off it does nothing (`EarlyStopTest`). While the
    window comes up Android's lock screen still keeps every touch and key, until its own transition ends (`input_focus` in
    Android's event log; on the busy emulator 0.7 to 4.0 s after the window's first frame): no Stop of ours works before.
  - (26 December 2026) Everything stands clear of the system's bars where they will be, shown or not (`ringBars`,
    `StopStandsStillTest`). The lock screen hides the bar at the foot and shows it as the ringing screen takes over: Stop and
    what stands above it then jumped up by its height (48 dp with three buttons), under the finger.
  - The light breathes with the Adhan's voice (`VoiceEnvelope`). A soft gold halo and faint rays turn slowly round the
    prayer's sign, as bright as the voice is loud.
  - Without the scene, three rings of light rise from the Earth's edge with the voice, and the stars come out one by
    one and twinkle.
  - With "Remove animations" the screen is the still picture (`RingMotionTest`).
- **Buttons, one group at the foot** (the owner: "why is one button on the top of the screen and the other is on the
  bottom? That doesn't really make sense"). Stop is always the large gold button, under the thumb, with its sign.
  Directly above it, 20 dp apart, a pane of glass with its sign: the Adhan's "Hide and keep playing" (at the top in
  0.35 and 0.36), or an alarm's Snooze (0.35 had an alarm's the other way round, the gold one snoozing; the volume keys
  still snooze it). Lying down, the two stand side by side. When the Adhan has ended, Done (with a check) stands where
  Stop stood. Nothing stands at the top.
- **Time left in Arabic and Urdu**: the words say it («بقي ٠:١٩»), the figures isolated left to right. A minus there stood
  after the figures as the eye reads.
- **The du'a after the Adhan** (`RingDua.kt`; texts and sources in DUA_TIMES.md section 8). It unfolds once the Adhan
  has ended and stays with Done (until 16 December 2026 it unfolded in the Adhan's last 8 seconds, or as its last
  words ended, while the sound still played: the owner rejected that; see "The Adhan's words and Say" below).
  - One hadith only, Sahih al-Bukhari 614 (the owner: "it should just be one hadith"). Its chain line is small (in other
    languages under Muhsin Khan's own opening, "Narrated Jabir bin ʿAbdullah: Allah's Messenger (ﷺ) said,"). The
    hadith's exact Arabic follows in three parts on their own lines: «مَنْ قَالَ حِينَ يَسْمَعُ النِّدَاءَ» small and
    quiet, the du'a large in gold, «حَلَّتْ لَهُ شَفَاعَتِي يَوْمَ الْقِيَامَةِ» small and quiet.
  - In Arabic, only the reference «البخاري ٦١٤» follows (the compiler's name and the
    number, never the book's title: the owner, 25 December 2026; DUA_TIMES.md section 9). In every other language, the du'a's transliteration
    (in gold, shown at once), the published translation of the whole hadith where there is one, and "Al-Bukhari 614"
    follow (15 December 2026, which language has which and from where: DUA_TIMES.md section 8; French and Malay
    have none published, and show no meaning). In Urdu, no Latin letter: no transliteration (the published Urdu has
    the du'a in Arabic), and the reference «بخاری 614», digits as chosen. Nothing opens or expands. Muslim 384 stays in DUA_TIMES.md and on the
    Du'a page.
  - The card stands on the buttons, at most half the screen's height, over the land down to just above the line under the edge (as in the owner's mock), every word in sight at the usual text size.
    The prayer's name, time and place stay in sight above it: they move up and become smaller (to 45% at least) as it
    comes. At large text sizes its words scroll inside it; it does not grow. Its glass is nearly opaque.
  - Once the Adhan has ended, the screen stays on a minute more while the du'a is there, each touch again. Then it
    behaves as before.
- Debug only: `TestHookReceiver` ALARM (an alarm in a few seconds) and RING_SKY (the sky at another hour of
  today, for pictures).

### The Adhan's words and Say (16 December 2026)

The owner, after watching videos of 0.37: "How are you showing the dua after the adhan even if the adhan did not finish
yet? When the adhan is finished is when you show this dua ... why is the section that says 'say this' appeared for
only a short period of time that is not even enough to read it? ... when the muezzin says Allahu Akbar, after he
finished saying Allahu Akbar, then you say Allahu Akbar, not as he's saying it. And each phrase, it's like that ... it's
not exactly for Hayya ala Salah." What the ringing screen does now (`AdhanSay` and `LiveAdhanWords` in
`RingAdhanWords.kt`, `RingState.soundClockAt`, `RingScreen`'s `wordsHold`):
- **The phrase** he is saying shows from his start (0.25 s before, so its fade is done as his voice begins) until he
  starts the next. The bounds are measured in each recording (docs/SOUNDS.md, "Where each phrase is": the end of his
  voice, not of the echo); all twenty bundled Adhans have them since Dubai's Fajr got its words that day.
- **"Say"** comes only when he has finished the phrase (its measured end), and stays until he starts the next phrase,
  and never for less than its reading time: 0.6 s plus 0.33 s a word shown (the reply and, where shown, its meaning:
  about three words a second, the pace subtitles are usually timed to), at least 2.5 s, the reading time itself at most
  6 s. Where he starts the next phrase sooner, the reply stays over his next words until its time is up, and the next
  reply takes its place in a cross-fade. Both the phrase and the reply fade in and out over 250 ms (none with
  "Remove animations"); neither moves; the reply's pane keeps its place whatever the phrase. A late reading of the
  player never takes a reply away and brings it back: the words' clock only goes forward.
- **What it says** (Sahih al-Bukhari 611, Sahih Muslim 385): the same words as his; at both «حي على» «لا حول ولا قوة إلا
  بالله»; at Fajr's «الصلاة خير من النوم» the same words. In Arabic and Urdu the reply in Arabic (Urdu: and its Urdu
  meaning where published); in the other languages its Latin spelling and the published meaning the app already has
  for that language (DUA_TIMES.md section 8), or the spelling alone where none is published.
- **The du'a** comes only once the sound has stopped: played to its end, or to its "Stop after" (the player's 1.5 s
  fade included), never while anything still sounds; and, with the Adhan's words, once the reply on the screen has had
  its time (the Makkah recording ends 0.4 s after "Lā ilāha illā-llāh": its reply stays its 3.6 s in English, over the
  ended screen with Done, then the du'a). Until then the words stay; then they fade (250 ms) as the du'a unfolds.
  - "Stop after" cutting a phrase in the middle: no reply to it (he did not finish it), no phrase after it, and the du'a
    as the sound stops (or once the reply still on the screen has had its time).
  - Stopped (Stop, a volume key, the notification's Stop, a call): the screen goes at once, as before, with no du'a.
  - An opening alone (the short Adhan: the first two takbirs): the same; the du'a after it ends. (The du'a is said
    after the Adhan is heard; with the opening alone the screen still offers it as the prayer comes in, as it did. It
    never comes while the opening sounds.)
  - (The du'a is for a prayer's Adhan from the library only: DUA_TIMES.md section 8. Every one of them has its phrases
    now; one without would show the du'a as it ends.)
- **The clock** is the player's own position (`MediaPlayer.currentPosition`, read four times a second, carried on
  between readings at most one reading's time, `AdhanSay.forward`): never the time since the Adhan began, which on a
  slow or stalled player would drift (the emulators played 4-15 % slow on a loaded PC, 16 December 2026). Each change
  is logged with the position it was decided at (logcat tag `NoorSay`: `phrase=<n> say=<n> at=<ms>`, `ended at=<ms>`,
  `dua`), so a device test compares them with the phrase table whatever the screen's frame rate.
- Tests: `AdhanSayTest` (every bundled Adhan in all eleven languages, walked 10 ms at a time: each reply from its
  phrase's end, never before; to the next phrase or its reading time; in one piece; the replies' words; the du'a after
  the end; the sound's clock after it; a player 8 % slow and frozen 3 s followed within 250 ms), `RingDuaCardTest` (not while it rings, not while the last reply is read, then
  there), `RingAdhanWordsUrduTest`, `AdhanWordsTest`.

### 0.35: why the slide could not be done, and the button that replaced it

The owner, 8 December 2026, from his Galaxy: "The adhan on my phone just went off ... and I couldn't swipe to turn it
off ... maybe you were asleep and you woke up by the adhan ... Make it ... easy to use even for sleeping people."
What the code of 0.33/0.34 (`SlideToStop` in `RingScreen.kt`) asked of a hand, read from the code (his phone could not
be examined, so which of these he met is not known):

1. **Only the knob could be drawn.** The drag was on the 56 dp knob alone (`draggable` on the knob); a swipe that began
   anywhere else on the track (across the words "Slide to stop", which are most of it, where the eye and the thumb go)
   did nothing, and, ending on the track, counted as a tap that only nudged the knob. `RingScreenTest` even held this
   as a rule ("a pull that does not start on the knob does not stop").
2. **It had to go most of the way.** Let go before 68% of the track (about 200 dp on a 360 dp phone, 240 dp on a
   412 dp one), or flung slower than 1400 dp/s, the knob sprang back without a word. A short, slow or curved swipe of a
   hand half asleep fails both.
3. **The Back gesture**: the knob started 28 dp from the screen's edge (24 dp margin and 4 dp inset), inside the band
   where gesture navigation takes a sideways swipe for Back. The track did ask Android not to (`systemGestureExclusion`
   on the whole track, 64 dp of the 200 dp Android allows an edge), so by the code Back should not have taken it; that
   One UI honoured it over the lock screen was never seen on a phone. Had Back taken it, the screen would have closed
   (the activity's default Back), not stayed as he describes.
4. Not the cause, by the code: the slide was enabled the whole time it rang, and nothing on the page lay over it.

0.35 (`RingScreen.kt`, `AdhanAlertActivity.kt`):

- **Stop is one large button, tapped** (an alarm with Snooze: Snooze is, below): the foot's whole width (440 dp at
  most), 76 dp high (68 on a short phone, 64 lying down), in the app's gold with "Stop" / «إيقاف» (`adhan_screen_stop`). It acts when the finger lifts, not when it
  lands (a finger that slides off first does nothing), once, with the phone's firm buzz. The light over the Earth's
  edge gathers into it: a halo of gold around it breathes with the sound (the Adhan slowly, an alarm in its beat).
  Pressed, it gives a little (96%) and brightens from inside.
- **An alarm that has Snooze** (the lead's decision, which the owner left to him, after the second review): the large
  gold button at the foot is **Snooze** ("Snooze 10 min"), as an iPhone's alarm has it, so that the screen and the
  volume keys agree (a volume key snoozes it too); **Stop** is a pane of glass above it, 20 dp apart, narrower (86%) and
  lower (58 dp at least), plainly "Stop": to be chosen, not hit by a hand feeling for the big button. An alarm without
  Snooze, and every Adhan, have Stop as the large gold button. The glass button's words keep to one line: a little
  smaller where they need it (to 14 sp), and only past that on two; it is never taller than the gold button (the
  review found the glass one taller at 200% on a small phone). The gold button's words are drawn a little smaller
  rather than cut ("Snooze 10 min" in the largest text). The alert writes "Snooze 10 min" with a space that does not
  break between the number and its unit, in all eleven languages.
- **Hide and keep playing** (the Adhan) is a quiet line at the top, under the status bar, with a sign pointing down
  (0.35 review: under Stop it was the sleepy thumb's likeliest miss, and the worst one: the screen goes and the Adhan
  plays on). 48 dp high; read on the sky at every hour (`RingContrastTest`). On a phone lying down it stands in the
  top corner at the end of a line (right in English, left in Arabic) beside the words, where there is room, so the
  words keep their place above the light over the edge.
- **Snoozed**, nothing is left to touch: "Snoozed until 4:57" is said over the time for 2.5 s
  (`AdhanAlertActivity.SNOOZED_STAYS_MS`) and the screen goes. (In the first round of 0.35, as in 0.33, a "Stop alarm"
  stayed where Stop had been for half a minute: a second drowsy tap there cancelled the snooze with no way back. The
  snoozed notification keeps its "Stop alarm".)
- **Touches by mistake**: a touch that begins in the first 350 ms the controls are in sight (`TAP_GUARD_MS`, counted
  from the first frame), or in the first 600 ms after the screen changes (`PHASE_GUARD_MS`: Done coming where Stop was),
  does nothing, shows no press, and does nothing when it lifts later either (`EarlyPress` in `RingScreen.kt`: a
  button keeps itself off until a finger that landed during the guard has lifted; a screen reader or a keyboard are
  not touches and are not held). Nothing more: a button that asks for more is the slide again.
- **A volume key** while it rings does what the largest button does: stops the Adhan, snoozes an alarm that has Snooze,
  stops one that has none, as Google's and Samsung's clocks do; the key is taken (its repeats and release too), so the
  volume does not change (`AdhanAlertActivity.dispatchKeyEvent`, `RingState.onVolumeKey`). Not ringing (snoozed,
  ended), the keys set the volume as ever. The power key is Android's; an app cannot have it. No line on the screen
  says so (the foot holds enough).
- **Nothing waits** (the owner: "if I turn off my alarm, I should be able to use my phone's screen immediately"):
  Stop, a volume key's Stop, Hide and Done stop what they stop and close the window in the same moment
  (`AdhanAlertActivity.close`, `RingLeavesAtOnceTest`); the only motion after is the window's own exit, 200 ms
  (`res/anim/ring_leave.xml`: it fades and opens a little outwards from the foot, letting go of its light), during
  which what is behind it is already the user's. The buttons are there from the first frame (the sky and the words come
  in over about half a second, `ENTER_MS`); the guard (350 ms) is the only wait. Nothing flashes: the alarm's light
  swells and settles in its 1.3 s beat.
- **The light of the moment**: the sky is the sky of the Sun's height at the user's place as it rings (`RingSky.of`,
  from 0.33: Fajr's blues with stars, Dhuhr's day, Asr's late light, Maghrib's sunset with the Sun on the edge, Isha's
  night); Stop's gold and its halo take their colour from it: the full lamp-gold at night, a deeper, quieter gold by
  day (`goldFor`), the halo tinted by the light on the Earth's edge.
- **Each prayer its own light** (0.35 review: five prayers gave three looks, Fajr like Isha and Dhuhr like Asr), all
  of it from the moment itself (`ringSkyAt`, worked out off the main thread; the screen waits for it as it waits for
  the settings, 400 ms at most):
  - **Fajr**: the true dawn, al-fajr al-sadiq, a thin white light lying along the whole curve of the horizon
    (`RingSky.dawn`: from the Sun 19.5° down, fullest at 17°, lost in the day's light by 3°; never in the evening, so
    Isha at the same depth has none), the stars low in the sky thinned under it.
  - **Dhuhr**: the high clear day, as before.
  - **Asr**: the afternoon's late light, warmer and lower (the sky over the edge, the light on it and the rim), by how
    far the afternoon has gone from the Sun's highest to sunset (`afternoonAt`), not by the Sun's height alone, which at
    Asr is high in summer; it gives way to sunset's own colours as the Sun nears the edge.
  - **Maghrib**: the Sun on the edge, now over the Adhan's line (the line passes behind it, takes some of the rim's
    light, and has lost the wider line under it that showed as a dark seam).
  - **Isha** (and any night): the stars, and the Moon where it is up, in its true phase and turned as it is seen
    (`RingMoon`, from `Moon.at`: lit part and bright limb), on its own side of the sky at its height (0° at the edge,
    90° at the top), never across the words; not to scale.
  - By day the Earth takes a little of the sky's blue (it was the same navy at noon and at midnight).
  - An alarm gets the light of its own moment in the same way.
- **The light follows the muezzin** (Adhans of the library): each one's loudness through its length was worked out
  offline from the very file that plays (`tools/sounds/envelope.py`, run by the sound pipeline: 20 values a second,
  eased 80 ms up and 450 ms down, set against its own loud phrases; `app/src/main/assets/voice/*.env`, 45 KB for all
  twenty files). Where the player is is read four times a second and moved on between readings
  (`RingState.positionAt`); Stop's halo then goes from half (a pause) to full (a phrase) and the light over the Earth's
  edge swells with it, passing from its own breathing to the voice over a second (never at a stroke). No microphone,
  no capture of what plays, no permission. An alarm, a sound of the user's, or the time before the player is heard:
  the light breathes as before. With the phone's animations off, it is still.
- The alarm's rings of light leaving the edge fade out by six tenths of their rise (in a still they read as a second
  horizon).
- **The home screen's real sky behind it** (asked to consider): not done. It is built from pictures and GPU programs
  read when the home screen opens; behind a screen that must be up in the first frame over the lock screen, on any
  phone, it would add that loading (and its failures) to the one path that must not fail. The ring's sky is drawn
  from a handful of fills in the first frame.
- The concepts it was chosen from (GOLD, GLOW, ORB, PAIR; `RingControls`): rendered by `RingControls035DesignTest`
  in `app/build/design/ring/c035_*`, with the chosen way at each prayer over Dubai on 13 November 2026 and an alarm at
  3 a.m. on 25 November (`c035_day_*`), and the light following Makkah's voice (`c035_voice_*`).
- A screen reader, a switch or a keyboard reach the same buttons (Enter stops). `SlideToStop` and its string
  (`ring_slide_stop`, in all eleven languages) are gone, and so is `ring_stop_alarm` (0.35 review).
- Once the clock has moved on from the prayer's time, the prayer's own line says whose time it is ("Fajr 5:12 AM ·
  Dubai", «الفجر 5:12 ص · دبي»), not two unlabelled times one over the other.
- (In the first round of 0.35 an alarm's Stop was the gold button and Snooze the glass one; the lead decided as above.)

## Minhad's own volume (0.35)

The owner, 8 December 2026: "if I ... reduce the alarm sound volume, no matter what volume I set in Minhad, it will
always be limited by the settings one ... I want Minhad to be independent"; and "even if I have ... phone alarms volume
to 0 ... Minhad does not care. It will use the volume that is set in the app." Until 0.35 a sound played at Minhad's
volume times the phone's alarm volume, so an alarm volume at zero silenced the Adhan.

Now (`alerts/.../AlarmVolume.kt`, used by every `AlertPlayer`: the Adhan, the alarms and the app's previews):

- **As a sound starts**, the phone's alarm volume (`STREAM_ALARM`, and that alone) is written down and set to the
  quietest step that holds Minhad's level, read from Android's own volume curve (`AudioManager.getStreamVolumeDb`, the
  built-in speaker); the player makes up the rest within that step. So what is heard is Minhad's level of the alarm
  stream's full loudness, whatever the phone's alarm volume was, from zero too. Where the curve cannot be read (Android
  before 9, or a curve that does not fall), the stream goes to its top and the player alone sets the level.
- **As it ends**, however it ends (Stop, Snooze, its end, a call, an error, the service ended), the alarm volume is put
  back. Several players of one process at once (a preview as an Adhan begins): the last to start sets it, and it is
  put back when the last lets go.
- **If the process dies while it sounds**, what the volume was is in `noor_alarm_volume` (device storage, readable
  before the first unlock), and it is put back at the process's next start (`NoorApplication`, `NoorWearApp`,
  `AlertReceiver`), unless a sound of that process holds it.
- **A change somebody else makes while it sounds** (the user, in the phone's settings; the volume keys now stop the
  sound instead) is left alone, not undone.
- **Android's own limits stay**: Do Not Disturb set to block alarms is obeyed exactly as before (Minhad never touches
  the ringer mode or Do Not Disturb; where Android keeps the stream where it is, the sound plays as before and the log
  says so); a phone whose volume is fixed (`isVolumeFixed`), or a `SecurityException`, plays as before 0.35, at
  Minhad's volume times the phone's alarm volume. The other streams are never touched.
- The warnings "Alarm volume is at zero: the Adhan will be silent" (the Adhan tab, the welcome) and the history's
  "Alarm volume was zero" now show only on a phone whose volume is fixed, the one kind where they are still true
  (`AlertPlayer.ownVolume`).
- Tests: `AlarmVolumeTest` (alerts; Robolectric's audio manager, whose curve is -100 dB to 0 evenly): Minhad's level
  heard with the phone's alarm volume at 0, 1, half and full, put back on Stop; on Snooze and at the sound's end;
  after a process that died; not over the user's change; a fixed-volume phone untouched; a preview and an Adhan at
  once. `AdhanAdversityTest` was changed with it (it held the old rule that the alarm volume is never touched; it now
  holds that it is put back when the service is ended in the middle). Not tried on a phone: how a phone maker's
  curve and One UI's own volume rules answer.

## Permissions

| Permission | Why | If refused |
| --- | --- | --- |
| `POST_NOTIFICATIONS` | Show alerts and the Stop button | No alert can appear or sound; the Adhan tab shows "Allow". |
| `SCHEDULE_EXACT_ALARM` | Alert at the exact minute; start the Adhan from the alarm | Alerts use inexact alarms and may be minutes late; on Android 12+ the full Adhan may be unable to start from the background: then Android plays the short backup Adhan, and the notification says so. Only the backup is promised ("Without exact alarms: what is promised"). |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep the Adhan playing with the screen off | — (granted at install) |
| `RECEIVE_BOOT_COMPLETED` | Re-arm after a restart | — |
| `VIBRATE`, `WAKE_LOCK` | Vibration; keep playing with the screen off | — |
| `USE_FULL_SCREEN_INTENT` (phone, since 0.9.7) | The Adhan screen over the lock screen while the Adhan plays, as an alarm clock's | Granted at install up to Android 13; on Android 14+ Android may withhold it (Google Play grants it to calling and alarm apps) and the user can turn it off: then a heads-up notification with Stop shows instead, and the Adhan tab says so. |

Not requested, deliberately: `USE_EXACT_ALARM` (Google Play reserves it for alarm-clock and calendar apps),
`ACCESS_NOTIFICATION_POLICY` (Noor never changes Do Not Disturb), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (the tab
links to the system's battery page instead). A user who force-stops Noor cancels its alarms until Noor is opened again;
that is Android's rule.

## Never twice, never lost, and before the first unlock (0.22)

- **Each prayer of each day is dealt with once.** When a prayer alarm fires and alerts (or leaves the "late" note),
  that prayer and its date are remembered (`AlertStore`, the last four days per prayer). A remembered prayer is never
  planned or called again, so putting the clock back, or an alarm that came within the 90 s early tolerance, cannot
  call the same Adhan twice.
  (0.33) The mark keeps the prayer's time and the place (`AlertStore.placeKey`, its point to two decimals) as well: it
  holds for that time and for any within 30 minutes of it, and at the same place for any time at all. A time later
  than that on the same date **at another place** is another prayer time (the phone carried west: London's Dhuhr four
  hours after Dubai's) and is called. At the same place a later time is the same prayer, whatever moved it: Asr
  called at 15:30, then the Hanafi school chosen at 15:45 (Asr 16:30), Isha's own minutes, another method or a new
  official table do not call it a second time (the first 0.33 rule, time alone, did). "The same place" is within
  25 km (`AlertStore.samePlace`), so a GPS fix a few hundred metres off is not a journey. A mark written before the
  place was kept, or a config without a place, counts as the same place. Two deliveries of one alarm at the same
  moment are looked at one after the other.
  (Alerts audit, 16 December 2026) A mark for a time more than 30 minutes after now cannot be real: a clock that ran
  ahead (a wrong date set by hand, a bad network time) made it, and has been put right. It is forgotten at every
  re-arming (a change of the clock or the time zone re-arms) and before a prayer alarm is looked at
  (`AlertStore.forgetImpossible`). Kept, the marks of days ahead silenced those days' prayers when they came, and they
  filled the four days kept, so the prayer called now was dropped as soon as it was marked, armed again at its past time
  and delivered again every five seconds: on an emulator its Adhan began again every five seconds without end. A clock
  put back by less than 30 minutes still leaves the prayer dealt with. `AlarmAdversityTest.
  theClockRunDaysAheadAndPutRightSilencesNoRealPrayer` holds it. (25 December 2026) The user's alarms have the same:
  a ring marked by a clock that ran ahead made the real one, the same day and time, look like its second delivery
  (`theClockRunAheadAndPutRightSilencesNoAlarm`).
- **The times may move while a ring is near** (25 December 2026, `MovedTimesTest`): Minhad opened in the last minute before
  Maghrib brings a new position, and Maghrib is a minute earlier or later. A prayer, one of the user's alarms or a
  reminder that was armed and has not come, and whose new time has just passed, comes at once (a prayer or an alarm up to
  the ten minutes a late one may ring; until then the next day's took its place and that day's was silent). One that has
  come does not come again: an alarm and a reminder are remembered by their prayer's date and by what the person set
  ("10 minutes before Fajr"), no longer by the exact moment, with the prayers' own rule for another place (more than 25
  km away and more than 30 minutes later is another ring). An alarm the person changes, or turns off and on, is a new one;
  one they set to a time already past is the next day's.
  A ring kept by an earlier version does not say what the alarm was set to: it counts for that very moment only, so on the
  day of the update an alarm may ring once more, and none is silent (`onTheDayOfTheUpdateNothingIsLost`; seen on the emulator).
- **An armed alarm is never silently replaced.** The alarm armed for each prayer is remembered too. If the alarms are
  re-armed after a prayer's time but before Android delivered that prayer's alarm (an inexact alarm running late, the
  app starting or a setting saved at that moment, a restart at the prayer time), the alarm is armed again at its own
  time instead of the next day's: Android delivers it at once and the usual rules decide (within 10 minutes the
  alert, up to 3 hours the quiet "late" note, later nothing). An alarm being delivered at that moment is marked as it
  arrives, so it is not armed again.
  (0.33) The same now holds for the user's own alarms (`AlertScheduler.keepDue`): one whose time has come within
  ten minutes and was not delivered keeps its ring instead of being planned for the next day, and a ring is claimed
  as it is delivered, so one delivered twice rings once.
- **(0.33) In the service, an Adhan sounding is never cut short by an alarm.** An alarm due in the same minute as a
  prayer reaches the service a moment after the Adhan began: the Adhan goes on and the alarm is posted as a
  notification. An Adhan replaced by the next prayer's alert is closed in the history as what was heard of it.
  Snooze snoozes only an alarm that can be snoozed.
- **Before the first unlock after a restart (Direct Boot, phone).** Android keeps an app's own files locked until the
  phone is first unlocked after a restart, and Samsung phones restart themselves at night by default; until 0.21 the
  alarms were armed again only after the unlock (`BOOT_COMPLETED`), so Fajr could be missed. Now the boot receiver also
  takes `LOCKED_BOOT_COMPLETED`, and it, the alarm receiver and the Adhan service are `directBootAware` (in the phone's
  manifest only; the watch is unchanged). Each time the alarms are armed, a copy of what they need (the times for the
  coming weeks and the alert choices, as sent to the watch) is kept in device-protected storage
  (`createDeviceProtectedStorageContext()`), with the remembered prayers, the snoozes and the alert history. Before
  the unlock the alarms are armed and fired from that copy; the rest of the app (settings, status bar notification,
  widgets, watch sync) does not start until the unlock. The bundled recordings play as usual; a prayer set to the
  user's own recording plays the default Adhan instead, and its notification and Alert history say why. (0.36) The Adhan
  screen over the lock screen is shown before the unlock too (`directBootAware`): it then reads only that copy
  (`ringPrefs`: digits, 12/24 hours, place), never the app's settings, which cannot be read then (until 0.35 only the
  notification with Stop showed). Tested in Robolectric (`RingBeforeUnlockTest`), not yet on a phone. After the unlock,
  `BOOT_COMPLETED` arms everything from the real settings again. No permission is involved: Direct Boot is Android's
  documented way for alarm apps to work after a restart.
- **Settings that are not there** (25 December 2026; their file damaged, or away for a moment). Re-arming asks for them
  once more after 300 ms and changes nothing meanwhile (`AlertScheduler.reschedule`, `AlertSchedulerTest`). At the moment
  of a ring the Adhan, the user's alarm and the reminder come from the same copy (`AlertReceiver.configAtRing`,
  `NoSettingsAtTheRingTest`), and the Adhan's entry in the shared history says so; until then that prayer passed in
  silence. Settings that are there decide alone.
- **The phone's settings file damaged on the disk** (25 December 2026; after 0.37). It is replaced by an exact copy of itself
  (`SettingsCopy`, `DamagedPhoneSettingsTest`), so the place, the method and whether it was chosen, the times to the second and
  every alarm are as before; until then by an empty file, and all alarms were taken away. Not made from the alarms' copy: that
  has the automatic choices worked out already and does not say which they were. The copy is written 2 s after a change has
  settled, never for the notification, the widgets or a prayer (`SettingsCopyDayTest`), inside the settings store's own write
  lock, only from settings read whole and only once Minhad is set up. It has a length and a checksum, and lies in the folder
  Android leaves out of backups. No copy, or a damaged one: the settings begin anew, as before.
- **Storage that is full** (25 December 2026; the phone). Every write of a setting goes through `SettingsRepository.saving`
  (`choose`: the person's, `keep`: the app's own). One the disk refuses leaves what was there, and the writer ends in
  `NotSaved`, a cancellation: nothing that follows the choice is done as if it held, and neither the app nor an Adhan
  sounding in it ends (until then the IOException did that from any page's scope, and from the app's scope, an alarm saved
  or deleted, it was only logged). For a choice one line says "This could not be saved." in Minhad's language; what the app
  writes by itself is only logged. The same for the names of recordings, the saved weather places and a widget's options.

## Sounds

Eighteen Adhan recordings from Wikimedia Commons (CC0, public domain, CC BY 3.0, CC BY-SA 3.0 and 4.0) and fourteen
original alert sounds. Credits, licences, provenance and the exact edits: [SOUNDS.md](SOUNDS.md). Pipeline: `tools/sounds/README.md`.

(25 December 2026) The library's own words on its page (where a sound was recorded, "Licensed recording", an effect's description)
are in all eleven languages (`strings_library.xml`, `SoundTitles`); `library.json` has them in English and Arabic only, and the
page was English in the other nine. The credit (the recordist's name, the licence, the addresses) stays as the licence gives it.

## Stop on the folded notification (25 December 2026)

Folded, as on the lock screen, Android shows no action of a notification, so the Stop of a sounding Adhan was two touches away.
From Android 12, on a phone, the folded view is Minhad's own (`notification_ringing.xml`): the same name and line, and a Stop
button at their end. Opened, and as it comes down over an app, it stays Android's own with its actions. What the folded line
gave up: Android's "now", and the button's width. The words stand on a plate in the card's gold, not seen on Android's gold card;
where a phone does not paint the card gold, the dark letters stay readable on it. In large text the button and the second line
stop growing at 18 and 20 dp, and a long name grows smaller before it would be cut; `FoldedStopTest` holds every prayer's line in
all eleven languages at text 1.0, 1.3 and 2.0 (sunrise's sentence may lose its end, as on Android's own line; on a 360 dp phone 1 to 3 letters
sooner in four languages).

## A touch on a notice (26 December 2026)

| The notice | A touch on it opens |
| --- | --- |
| the Adhan, a prayer's alert or an alarm **while it sounds** | its ringing screen, with the large Stop (and an alarm's Snooze) |
| a prayer's, once its sound is over; its reminder; one whose sound could not start | Today |
| an alarm's, once it is over; snoozed; one whose sound could not start | the app as it was left |
| an alarm's before it rings | the alarms |

With the phone in use Android shows only the notice, not the ringing screen. Until 26 December a touch on it opened the app, which has
no Stop, and after "Hide and keep playing" nothing led back to the screen. Now it does (`AlertNotifications.ringTouch`), as in Android's
own clock and on the watch since 16 December. Opened by a touch:

- the screen is there at once (`AdhanAlertActivity`, `EXTRA_TOUCHED`): on its picture, else on the colour of the moment, with Stop from
  its first frame; it does not wait out of sight for its scene, as it may when Android opens it by itself;
- Back and "Hide and keep playing" lead back to the app that was in use, and the sound goes on;
- a second touch brings back the screen that is there; there is never a second one (it has a task of its own, `singleTask`);
- should the sound have ended under the finger, the touch does what the notice does once it is over.

## The net under a ring (25 December 2026)

Android may end Minhad in the middle of the Adhan (memory, a phone maker's battery rules). It then went silent for good. `RingNet`
keeps one spare alarm 20 s ahead while a ring sounds, and moves it on every 8 s: it never comes due while Minhad lives. If Minhad
is gone, it does, Android starts Minhad for it, and the ring goes on:

- from where it would be by then, never from its beginning; an alarm's sound, which goes round and round, begins again;
- softly, over 8 s at least; once only: a ring that was brought back has no net of its own;
- not at all with less than 15 s left, in a call, or when its prayer or alarm was turned off meanwhile: the prayer's note stays.

The silence between is 12 to 20 s and the time Minhad takes to start. Every way a ring ends takes the spare away, Stop and Snooze in
the touch itself. It is a plain exact alarm: no alarm clock in the status bar, never Android's "next alarm". It stands in nothing
Minhad stores.

**When it does not bring the ring back**, beside those above:

- The user stopped the ring, by any way of Minhad's own, also just before its sound began.
- The user ended Minhad: a force stop takes the alarm away. "Stop" in Android's list of active apps (Android 13 and later) does not,
  so the spare asks Android why the process ended (`ApplicationExitInfo`): for `REASON_USER_REQUESTED` or `REASON_USER_STOPPED` only
  the prayer's note is left. Android gives the first of the two also when it ends an app because it was swiped out
  of the recent apps: the user closed Minhad, so the Adhan stays silent then too, and the prayer's note stays. (Stock Android does
  not end an app that plays for that: swiped away on an Android 14 emulator, the Adhan went on. Samsung: not tested.)
- The phone was restarted.
- Another alert or alarm began in the silence: that one sounds alone, and the one cut short leaves its note; also when the spare
  comes due in the moment between the other's start and its first sound.
- Android refuses the player its foreground when it comes back: the note is left. (The backup would begin the Adhan anew.)
- "Alarms & reminders" is off: there is no net at all ("Without exact alarms: what is promised").

The alert history has one more field, `closed`, only on a ring that was cut short. For one that
was brought back, whatever became of it after, the app says "the sound went on from where it would have been"; for one that was not,
"and the sound stopped". The shared report keeps its form; older entries read as before. Tests: `RingNetTest`, `RingNetLeavesItTest`, `RingCutShortHistoryTest`; on emulators `tools/devicetest/ring_net.sh`.

## The volume keys outside the ringing screen (25 December 2026)

The ringing screen takes the volume keys itself ("A volume key", above), but only while it is in front. With another app in front,
or behind the lock screen until Android hands the screen the input, a key turned the media volume and the Adhan went on. **From
Android 17 on** a media session of Minhad's (`VolumeKeys`) takes them there too: a key stops the Adhan, snoozes an alarm that has
Snooze, stops one that has none. It is there from just before the sound to its end (and until a key still held is let go). A test
alert goes through the same service, so a key stops it as well; listening to a voice in the lists does not, and there the keys set
the volume as ever.

**Up to Android 16 it is as before**, on purpose. The play button of headphones, a watch or a car goes to the app that last played a
sound and has a media session. Up to Android 16 any sound counts, an alarm's too: with such a session Minhad took the button, and
when the session went nobody had it. Android 17 leaves alarm sounds out of the count (`MediaSessionService`,
`IGNORED_AUDIO_USAGE_TYPES_FOR_PLAYBACK_TRACKING`; in 16's second update behind a switch an app cannot read). Measured on emulators
with a stand-in ring and a second music app, 25 December 2026; who gets the play button **after** the ring:

| Android | No session of the ring's (as released) | With one, music was playing | With one, music was paused before |
|---|---|---|---|
| 13, 14, 15, 16 | the music app | the music app | **nobody** |
| 17 | the music app | the music app | the music app |

When the session is made, its state, and when it is let go made no difference on 13 to 16 (nine ways tried). Giving the button back
worked only by reading a system setting Android does not document, after it had refused the plain question; that is not done.

Tests: `VolumeKeysTest`; on emulators `tools/devicetest/volume_keys.sh`, with a second music app (`tools/devicetest/otherplayer`).
**Not tested:** Samsung's own Android 17, a real headset or car, and Bluetooth's own volume keys (a headset that sets its volume
itself sends Android no key).

## Verified so far

| What | How | Result |
| --- | --- | --- |
| Planning, firing decisions, DST, settings format | `core/prayer` unit tests (`AlertPlannerTest`) | Pass |
| Alarms armed and cancelled, inexact fallback, quiet reasons, notification channels and text (English, Arabic, Jumu'ah) | `alerts` Robolectric tests | Pass |
| Sound library: every file present, credited, allowed licence; defaults exist; Fajr rules | `app` `BundledDataTest`, `alerts` `SoundLibraryTest` | Pass |
| Imported sounds: import, reject non-audio, rename, replace, delete, survive restart | `alerts` `SoundLibraryTest` (audio check replaced by a test probe) | Pass |
| Screens | Software-rendered screenshots (phone 26–35, watch w05–w06) | Rendered |
| Fallback chain, backup channel, history, vibrate no longer silencing the Adhan | `alerts` `AlertReliabilityTest`, `AlertSchedulerTest` (Robolectric) | Pass |
| The service returns from `onStartCommand` before setting the sound up; a decoder failing before any sound goes to the fallback, then the backup, and is not recorded as played (11 December 2026) | `alerts` `AdhanServiceStartTest` (Robolectric) | See the commit's test run |
| Alarm → Adhan on a real Android system, the app closed and the screen off: normal and on vibrate in Doze, the real scheduled prayer alarm, and without exact alarms (the backup required with the countdown's service off, `no-exact-closed`; `no-exact` says what the phone does as it is). On Android 17 the countdown's service keeps the process alive in most of them; the log says so | `tools/devicetest/alert_e2e.sh` on Android 14, 15 and 17 emulators (`.github/workflows/device-alerts.yml`; since 25 December 2026 a failure on 17 fails the run too); passes only if Android itself reports Noor playing on the alarm stream for at least 25 s, or, without exact alarms, posts the backup | See the workflow's latest run |
| An alarm's notice 30 minutes before (0.37, 11 December 2026): exact time, repeating and one-day alarms, Skip today, Undo, Keep, edit, turn off, delete, restart, clock, time zone, DST, less than 30 minutes to go, Arabic/English/Turkish text, none on the watch | `core/prayer` `AlarmHeadsUpTest` (3), `alerts` `UpcomingAlarmsTest` (16), and `AlarmYearWalkTest` now checks that every ring of a year had its notice exactly 30 minutes before (Robolectric) | Pass |
| The same on an Android 14 emulator (debug build, `ALARM` hook, clock moved with `date`): the notice came from its own alarm at 04:51:00 for a 05:21 ring; Skip today replaced it with "Skipped" and Undo; the skipped 05:21 did not ring (only `ALARM_SKIPPED` in the history); the next day's notice came at 04:51 and its ring played at 05:21:00 on the alarm stream; Arabic text; un-skipping in the list brought the notice back and logged `ALARM_SKIP_UNDONE`. After a manual clock jump to just before the ring, the "Skipped" notice stays until its own timer (real time) ends; at normal time it goes at the ring | Emulator, screenshots kept outside the repository | Pass |
| Snooze as Samsung's Clock (15 December 2026): Interval and Repeat per alarm, the count to the last ring (which has no Snooze), Forever, each interval, a call's put-off not counted, the count kept through a restart and an app update, an alarm left ringing snoozing by itself while its repeats last, the snoozed notification (title, "Snoozed until", Dismiss, countdown only in the app's digits, swipeable), old alarms read as 3 repeats | `core/prayer` `SnoozeRepeatTest` (5), `PrayerAlarmTest`; `alerts` `SnoozeSamsungTest` (8), `CancelSnoozeTest` (Robolectric) | Pass |
| The same on an Android 14 emulator (debug build, `ALARM` hook with `snooze 1`, `repeat 3`, English and Arabic): "Upcoming alarm" with Dismiss, Dismiss skipping that ring; Snooze from the ringing screen and its notification; "Snoozed until 4:30 PM" with Dismiss, which stopped the snooze; the list's "Snoozed" line and its Dismiss; the third snoozed ring with Stop only; the editor's Snooze page and Custom wheel. Found and fixed there: Android's countdown in Western digits over Arabic text | Emulator, screenshots kept outside the repository | Pass |
| Reliability audit on an Android 16 emulator (16 December 2026, debug build): a restart with a PIN (re-armed before the first unlock, the next prayer rang over the lock screen), a time-zone round trip and a clock jump of an hour (nothing stale or late sounded), an app update, exact alarms and notifications revoked (warnings, the backup Adhan, nothing silent sounding), Battery Saver with Doze, an alarm snoozed into Fajr, Volume down with the screen off and locked. Found and fixed there: the full-screen screen refused on Android 16 when other Minhad notifications were in the shade (above) | `tools/devicetest/alerts_audit.sh` (debug build, one emulator; the `TIMES` hook gives the engine's times) | See the branch's report |
| Real playback heard on a phone, a phone maker's battery manager, lock screen, watch transfer | Needs a real phone and watch | **Not yet tested** (see "Testing on a phone") |

The audio decoding check for imported files (`MediaMetadataRetriever`) cannot run under Robolectric, so it is only
exercised on a device.

## Testing on a phone

Emulators prove the Android side; only a phone proves that a person hears the Adhan, and that the phone maker's battery
manager (Samsung's "sleeping apps", for example) lets the alarm through. The steps, for anyone:

1. Install the latest `Noor-phone.apk`, open Noor, go to **Adhan**, turn **Prayer alerts** on and press every **Allow**
   the screen shows (notifications, "Alarms & reminders").
2. Open **Alert history** and press **Test the Adhan in 10 seconds**, then lock the phone straight away.
3. The Adhan should start within about 10 seconds, with the screen off. Let it play a little, then press **Stop**.
4. Repeat with the phone on **vibrate**: the Adhan must still play (unless "Play in silent mode and Do Not Disturb" was
   turned off on purpose).
5. Leave the phone alone until the next real prayer time. Afterwards, Alert history shows what happened, on time or late.
6. If anything did not sound, press **Share report** and send the report: it lists each alert, what Android allowed and
   what Noor did, which is enough to find the cause without developer tools.

With a computer and `adb`, `tools/devicetest/alert_e2e.sh` (debug build) runs the same scenarios as on the emulators.

