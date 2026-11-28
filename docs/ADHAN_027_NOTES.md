# The Adhan section in 0.27: one sound picker with a player, alert sounds whole or short, the bell, 24-hour alarms

28 November 2026, a helper on its own worktree branch, for the lead to merge. The owner's words after using 0.26 are
quoted with each change. Nothing here has been run on a phone: every picture is a software render (Robolectric), and
what the pages do when touched was checked by the code and by the tests named at the end.

## What changed, item by item

| The owner asked | What 0.27 does |
| --- | --- |
| "for the alert sounds, it should be a switch just like the adhan ... the entire alert or ... a short alert" | The alert sounds have **Full \| Short** at the top of their part, as the Adhan has **Whole Adhan \| Opening only**. Stored as `PrayerAlert.shortSound` (prayers) and the existing `PrayerAlarm.short` (alarms). A sound without a short version plays whole; the switch is shown only when the library has a short version of at least one sound (read from `library.json`'s `short`, never named in code). |
| "why don't I have a random feature for the alert sounds as well?" | **Random** at the end of the alert sounds, for prayers and alarms (`SoundIds.RANDOM_SOUND` = `random.sounds`). Which one plays is decided from the date and the prayer (`RandomAdhan.pickSound`), so the phone and the watch agree; the prayers one after another go through every sound before any repeats, never the same twice running. The alert history names the sound that played. |
| "say master volume, like every Salat will follow this" | On the Adhan tab, "Every prayer" → **Master volume**, with "Every prayer follows it" under the name. The footnote under the group is gone. |
| The home screen's bell as "a 3-way cycle" | One touch: **Sound → Notification → Silent → Sound** (`AlertSettings.bellNext`). A ringing bell (its sound), a bell (a notification with the phone's sound), a struck-through bell in gold (a notice without a sound); grey and struck through = switched off on its page (one touch turns it on as it was). A short line on the screen says what it is now ("Fajr: Notification"). The sound comes back exactly as chosen (the whole Adhan or its opening, an alert sound short or full, a recording): remembered in `PrayerAlert.soundMode` while the prayer is a notification. |
| "it should be able to go to like up to 24 hours" | `PrayerAlarm.MAX_MINUTES` = 1440 (was 239). The hour wheel goes 0–24; at 24 the minute wheel holds only 0. "24 h before Fajr" rings the day before at about Fajr's time; "23 h 59 min after Asr on Fridays" rings on Saturdays. The planner looks for prayers from two days back to two days past the week (`AlarmPlanner`), and plans every alarm over one set of prayer times (`nextOfEach`, `plan`). The notification says "8 hours before Fajr", "1 hour 30 minutes after Isha" (new plurals in `alerts`). |
| One sound picker: "adhan, full, opening only ... sounds, full, short ... each individual one, you can select like a switch" | `ui/adhan/SoundPicker.kt`, used by a prayer's page, "Sound for every prayer" and the alarm's Sound page. Parts: (alarms) **Phone**: alarm sound, ringtone, notification only; **Adhan**: Whole \| Opening only, the voices, Random; **Alert sounds**: Full \| Short, the sounds, Random; (prayers) **Notification only**: notification sound, silent notice; **My sounds**. Each part's switch applies to the row chosen in it (and to the next chosen there). The old alarm page's one "Length: Full \| Short" for both is gone. |
| "I want a way to remove some of my imported sounds" | **Edit** at the end of My sounds' heading in the picker: each recording (a voice's too) gets a red sign; a touch asks "Delete “Grandfather’s Adhan”?" and says what changes: "Asr will play the Adhan instead.", "1 alarm will ring with the phone’s alarm sound." (sunrise: an alert sound). Afterwards a line says "“…” deleted". The My sounds page (Devices and silent mode) asks the same question. |
| "why can't I control the volume of it?" | The alarm editor has **Volume** under Sound (hidden for a notification-only alarm); letting go plays six seconds of its sound at that volume. `PrayerAlarm.volumePercent` (5–100, default 100), written as the entry's 13th field; the alarm rings at it (`AlarmDispatcher`). |
| "I see a lot of unnecessary text ... Remove all the junk" | Gone: the notes under Whole/Opening, "A short sound at the prayer time…", "Phone’s usual sound", "On the screen, without a sound", "A different voice each time", "From a recording of your own", the Fajr footnotes, "For Minhad’s sounds and the Adhan below…", "Heard before the prayer, the Adhan may be taken for its time.", "Sets all prayers at once…", "Lock the phone after pressing it.", "Sunrise ends Fajr time…", "The Adhan plays on your alarm volume…". Labels stay. |
| The Dubai voice: "put a switch to switch between Fajr and the normal one ... do it in a good way" | A voice with a Fajr recording has a small **Adhan \| Fajr Adhan** control on its row (Arabic "الأذان \| أذان الفجر"), named for what each plays. A touch chooses that version and plays it. Shown where the choice means something: Fajr's picker, "every prayer" (it sets what Fajr plays; the others always play the usual Adhan) and an alarm. Not on Dhuhr…Isha, where a Fajr recording is never played. On "every prayer" it reads "At Fajr  Adhan \| Fajr Adhan" (it sets what Fajr alone plays). Fajr may now play a voice's usual Adhan when chosen so (`Plays.Adhan.fajr`). |
| "add a player option ... a progress bar. I can move, and I can pause it, and continue playing it" | The playing row opens under itself: the time gone, a progress bar to drag, the length ("0:58 ━━●── 2:56"). The row's round button is ❚❚ while it plays, ▶ to play on. One sound at a time; leaving the page stops it. `AlertPlayer.pause/resume/seekTo/positionMs/durationMs`; `AdhanViewModel.listen/seekPreview/playerState` (a 200 ms tick while loaded). |
| "it should show me how long it is ... if it's just seconds ... just the seconds" | Every row with a recording shows its length: "3:12" from a minute, "12 s" under it (a sound under a second shows "1 s"), in the user's digits; a voice's whole or opening, an alert sound's full or short, as the part's switch says. |
| Stop after: "presets ... as well" as "manually putting how long you want it" | A sheet: Play to the end, 30 seconds, 1, 2, 3 min, and **Custom** that opens minutes and seconds wheels (up to 10 min) with Done; a length set by hand reads "1 min 35 s". `PrayerAlert.MAX_STOP_SECONDS` = 600 (the old limit, named). |
| "the test in 10 seconds feature should be reduced to 5 seconds" | Every test: 5 s (`AdhanViewModel.TEST_SECONDS`): the tab's row, a prayer's page, the alarm editor. |

## Formats (shared with the watch)

All new fields stand at the end of their line; readers up to 0.26 stop before them.

- A prayer's line: `enabled,mode,sound,volume,vibrate,stop` (every version) `,days,before,after` (0.16) `,rise` (0.26)
  `,short,soundMode` (0.27). Each tail field is written only when it or one after it is set, so a prayer with none of
  them still has six fields. A watch on 0.26 reads a short alert sound as the whole sound, and a prayer the bell set to
  a notification as a notification (as it is).
- An alarm's entry: 12 fields (0.18) then `,volume` (0.27). Older readers ignore it (and alarms ring on the phone only).
- `random.sounds` passes `SoundIds.isValid`; a watch on 0.26 that cannot resolve it plays its default alert sound.
- **For the lead, outside my files:** `data/SettingsRepository.kt` `phoneAlerts` kept only `random.favourites` among
  ids the library does not list, so `random.sounds` was reset to the default sound on every save. One line now keeps
  both (`SoundIds.isRandom`). Without it the alert sounds' Random does not stick.

## Decisions the owner may want otherwise

1. The bell's Silent is a **silent notice** (on the lock screen, no sound), not "off": off stays on the prayer's own
   switch. A prayer switched off shows a grey struck bell; touching it turns it on as it was set, then the cycle runs.
2. The "Adhan | Fajr Adhan" control is not shown on Dhuhr, Asr, Maghrib and Isha's pickers (a Fajr recording never
   plays there). On "every prayer" the row itself plays the usual Adhan; touching "Fajr Adhan" plays the Fajr one.
3. The alert sounds are listed by length, shortest first (as the library sorts them).
4. The player's two figures are the time gone and the whole length (not the time left).
5. Removed with the junk: the alarm Adhan warning ("Heard before the prayer, the Adhan may be taken for its time.").
6. In the alarm picker the "Add the Al-Quds Adhan" row is not offered (it sets a voice for the prayers); Import is.

## Files

Mine: `ui/adhan/SoundPicker.kt` (new), `PrayerSound.kt`, `VoiceScreen.kt`, `AlarmScreen.kt`, `PrayerAlertScreen.kt`,
`AdhanScreen.kt`, `AdhanViewModel.kt`, `AdhanComponents.kt` (`NoorSlider(small)`), `SoundLibraryScreens.kt` (the delete
question); the bell in `ui/today/TodayScreen.kt` (`rememberBellCycle`, the bell's icon and touch in `TimelineRow`, one
unused import removed); `core/.../alerts/AlertSettings.kt`, `PrayerAlarm.kt`; `alerts/` `AlertPlayer.kt`,
`AlertReceiver.kt`, `SoundLibrary.kt`, `AlertText.kt` and its strings; `docs/ALERTS.md`. Outside: the one line in
`data/SettingsRepository.kt` above. `TodayViewModel.setAlert` is no longer called (left for the lead to remove).

Strings: added at the end of both files under `<!-- 0.27 adhan -->` (`a027_*`, numbers as arguments). Removed (made
unused): `a026_every_prayer_footer`, `a026_whole_note`, `a026_opening_note`, `a026_fajr_version`,
`a026_alert_sounds_note`, `a026_silent_detail`, `r026_fajr_note_all`, `r026_fajr_note_fajr`, `adhan_hint_notification`,
`voice_random_detail`, `voice_add_named_detail`, `alarm_length_title`, `alarm_length_note`, `alarm_adhan_before_warn`,
`alarm_sound_add`, `history_test_hint`, `adhan_sunrise_note`, `adhan_volume_note`, `adhan_delete_used`.

## Two rounds of "would Apple ship this, and would the owner find it intuitive?"

Looked at with the Read tool, English, Arabic, light, text at 1.3, 360 dp (renders in `app/build/design/adhan027`,
`bell027_*`, `alarms/`).

First round, and what changed:
- Lengths under a second read "0.8 s" and "1.0 s" (the shared formatter): the picker now writes whole seconds ("1 s").
- On "every prayer", Dubai's "Adhan | Fajr Adhan" did not say it was about Fajr: "At Fajr" now stands before it there.
- At 1.3 "Fajr Adhan" was cut to "Fajr" (the control was squeezed beside its label): the words no longer wrap, and the
  control goes under "At Fajr" when the two do not fit.
- The alarm's hour wheel was sized for one digit: "24" was cut by its "h". The four wheels were re-weighed (hours wider,
  its number share larger); checked at 1.0 and 1.3 in English and Arabic.
- The delete question and the Stop after sheet showed English words in the Arabic render (a dialog is a window of its
  own, made with the activity's resources; on a phone the app's locale applies everywhere, but the words are now read in
  the page's language before the window is made, so it cannot happen).
- The renders did not show sheets and dialogs at all (they are their own windows): the test now draws them over the
  page, dimmed, so they can be looked at.

Second round: the tab (Master volume, Test in 5 seconds), the pickers for every prayer, Fajr, Dhuhr (short sound, then
Random) and the alarm, the player open and held, Edit and the delete question, Stop after with Custom, the alarm editor
at 24 hours with its volume, and the home bells (kinds, then Maghrib touched three times) read as one calm system;
nothing explains itself in a sentence any more. What I would still check on a phone: the drag of the progress bar
with a thumb (a 16 dp knob on a 48 dp touch area), that the progress follows smoothly (it is polled every 200 ms), the
sound of pause and resume on Samsung's player, and the bell's line ("Fajr: Notification") as a toast over the sky.

## Tests

Through Gradle on the cloud machine (one lock, `--no-parallel`), on the final code. Unit tests and software renders only.

- `:core:prayer:test`: 35 classes, 173 tests, 0 failures, 4 skipped (skipped before). New **`Alerts027Test`** (13 tests):
  24-hour alarms (limits; 24 h before Fajr rings the day before, on one weekday only the Sunday before; 24 h after Isha
  the day after; 23 h 59 min after Asr on Fridays rings Saturdays; `plan` and `nextOfEach` agree with `next`); an
  alarm's volume (13th field, old entries 100, damaged values, a 12-field reader); Random for alarms; the short alert
  sound's field (11 fields, a 10-field reader reads it whole, never for the Adhan); Random sounds take fair turns;
  the bell's cycle (each kind of sound comes back exactly, through storage mid-way; a notification set on the page;
  sunrise; switched off; all alerts off); what the bell remembers is written only while needed; Stop after any value to
  10 min. **Changed:** `PrayerAlarmTest` normalised 999 minutes to the limit; 999 is now within it, so it uses 9999
  (the limit's new truth).
- `:alerts:testDebugUnitTest`: 9 classes, 24 tests, 0 failures. New **`AlertSounds027Test`** (3 tests): an alert
  sound short / whole / without a short version / only the short on the device; Random picks only alert sounds, the
  same each time; an alarm's file for each choice (short, whole, Adhan opening, Random sound, Random voice).
- `:wear:testDebugUnitTest`: 16 classes, 44 tests, 0 failures (the watch compiles and passes with the new `core`).
- `:app:testDebugUnitTest --tests ScreenshotTest, design.*, ui.adhan.*, *Contrast*, NumeralsInStringsTest`: 33 classes,
  45 tests, 0 failures. New: **`Adhan027DesignTest`** (40 pictures; asserts Master volume and its line, Test in 5, no
  footnotes, Whole/Opening and Full/Short, "Fajr Adhan" on Dubai's row, lengths, the player's figures, choosing Dubai's
  usual Adhan for Fajr and back, Full/Short applying to the chosen sound, Random sound stored short, the delete question
  naming Asr and 1 alarm, "1 min 35 s", "24 h before Fajr", 60%), **`HomeBellDesignTest`** (the bells' kinds; Maghrib
  touched three times goes Notification, Silent, its Adhan as it was), **`SoundPickerModelTest`** (5 tests: the picker's
  model for prayers and alarms, every kind of sound read back as stored). **Changed:** `PrayersDesignTest` asserted the
  0.26 chip "Fajr version" and its footnote; it now asserts "Fajr Adhan" on the row and that no footnote explains it.
- Not run: the rest of `:app:testDebugUnitTest`, the release builds, the emulator workflows.

## Not tested

Nothing on a phone or a watch: hearing a short alert sound, Random, an alarm at 60%, the player's pause, resume and
seeking on a real MediaPlayer (Robolectric renders the player from a set state), the toast, the 24-hour alarm ringing,
TalkBack. A watch on 0.26 reading 0.27's settings was reasoned from its decoder, not run.

## After the "would Apple ship this?" review of the 0.27 renders

- **Master volume** says what it does: "Sets every prayer's volume" ("يضبط صوت كل صلاة"). Moving it sets all; a
  prayer's own Volume then changes that prayer alone, and the Master shows Mixed (as it already did). "Every prayer
  follows it" was not true once a prayer had its own volume.
- **The tab's card** names the day when the next alert is not today: "Next: Fajr tomorrow 5:24 AM" ("التالي: الفجر غدًا
  ٥:٢٤ ص"), a weekday further on (`heroDay`). The list under it is today's times; no time was changed. Where the line
  does not fit beside the switch it is "Fajr tomorrow 5:24 AM", breaking only between words.
- **Sound picker:** "At Fajr  Adhan | Fajr Adhan" only under the voice chosen, and under a voice being heard from its
  round button (so a voice can be tried in both versions before it is chosen); no longer under all five.
- **The home screen's bell**, one shape for each state (`ui/adhan/BellSigns.kt`, `bellSign`): ringing bell (its sound),
  outlined bell (notification), bell with a "z" (silent notice), bell struck through (off). Silent and Off differed by
  colour only. The line after a touch ("Maghrib: Notification") is worded by `rememberBellLine`, used by the home
  screen's toast and by `HomeBellDesignTest`, which draws it (a stand-in for the system toast) and checks the three lines.
  (Two small changes in `ui/today/TodayScreen.kt` call these.)
- **Start softly** has nothing under it when off ("Full volume from the start" repeated the switch).
- **Test in 5 seconds** is the same quiet gold text button on the tab (under its last group) as on a prayer's page and
  in the alarm editor.
- **Alarms:** the heading reads "Alarm in 8 h 42 min" on one line (it shrinks to three quarters of its size before it
  would wrap), with "+" at its end; the line under it is at the start. While choosing, All and Cancel keep their row.
