# 0.35 bug hunt (7 December 2026): findings and what was done

Five independent helpers each read one area of the code line by line (read-only; no device). Their findings, kept
here so none is lost; each is marked when fixed (commit) or decided against (why).

## A. Home screen and sky (ui/today, sky/)

1. Dragging the sky after rotation / split screen / unfolding: `TodayScreen.kt` `pointerInput(rtl)` captures the first
   height, density, ambient and showScrubHint (scrubTo/release): detents and the disc's height no longer match the
   drawing; an old showScrubHint writes DataStore on every drag. Fix: rememberUpdatedState / key on height, ambient.
2. Clock set back while Today is open: `TodayViewModel.kt:102-110` `next = maxOf(..., last + 1000)` sleeps the size of
   the jump; countdown and sky frozen. Fix: reset `last` when now < last - 1000.
3. Rain animates every frame without limit (`CloudLayer.kt:220` RainLayer `while(true) withFrameNanos`), even scrolled
   away, and allocates gradients per draw. Fix: gate on visibility, ~30 fps, cache gradients.
4. The ambient 30 Hz clock (`LivingSky.kt:513`) runs under the real sky for the breathing ring and birds only. Lower it.
5. `TodayViewModel.refresh()` without try/finally: an exception leaves `refreshing` true for ever (no more automatic
   refreshes) and crashes through viewModelScope. Fix: try/catch/finally.
6. The locate answer is shown again when the tab is left and re-entered within 20 s (`Relocate.kt:227`). Fix: remember
   the last id shown in the view model.
7. Touch targets under 48 dp: row bell 44 dp (`TodayScreen.kt:1543`, `:1504`), PlaceRow 40/44 dp (`:1231`), the
   answer's Turn on 40 dp (`Relocate.kt:256`, `:280`), calendar day cells 44 dp (`CalendarPicker.kt:403`).
8. On DST days the cloud programme's hours drift up to an hour (`RealSkyFrame.of`, `SetClouds.mediumSkyState`:
   fractions × 24 of a 23/25-hour day). Cosmetic.
9. After EGL context loss, night-picture jobs already running deliver twice (`RealSkyEngine.kt:712-728`, `:1047`,
   `:1183`): nightLeft negative, a texture leaked, stars ready early. Fix: a generation counter.
10. `ShaderSky.kt` StarShaderCache: after a failed draw the triple buffer's turn can reach the bitmap on screen (one
    torn frame). Fix: advance only after a successful swap.
11. `PaintedLand.kt`: the 3-entry cache is insertion-ordered: dragging through the day evicts lights in use (the land
    blinks); one failed decode turns painted land off for the process. Fix: access order; retry once.
Suspicions: Relocator.run() has no catch (describe/saveAutomatic/`!!` can throw into container.scope, which has no
handler: crash); the real sky turned off after three starts killed before the first frame (`RealSky.kt` attempts);
state written during composition (SkyText.real, SunLift.skyline); `SkyDirector.yearPhase` on the UTC day.
Edge-line suspects (for the edge work): the cloud sets' ends (layer.frag `gone` fade vs the bitmap's outer columns);
`blur.frag` mode 0 clamps only the upper side while the blur targets use MIRRORED_REPEAT; `LivingSky.screenSky`
(L1118) stretching NX columns to w + 1; `ShaderSky.reducedLayer` ceil sizing; RainPainter's x range.


## B. Alarms, alerts, notifications (the hunter's report, as written)

I read every file in my area, plus the core planners they depend on (`AlarmPlanner`, `AlertPlanner`, `PrayerAlarm`, `AlertSettings`, `WatchConfig`). I did not edit anything or run Gradle, so everything below comes from reading the code.

Overall the prayer-alarm path is well defended: it keeps a due alarm across a re-arming, never calls the same prayer twice, works before the first unlock, and its request codes don't collide (checked every `PendingIntent` in the app). Most of the problems are in the **user's own alarms**.

### Findings, ranked

### 1. HIGH (missed alarm) — Without "Alarms & reminders", a user alarm never rings and the app only says alerts "may come late"
- **Scenario:** a fresh install on Android 14 or later (`targetSdk 35`, where exact alarms are now off by default). The user saves "25 min before Fajr" and only allows notifications. At ring time they get one ordinary notification ding, "The alarm could not play its sound.", and nothing more.
- **Why:**
  - `AlertScheduler.kt:274-285` falls back to `setAndAllowWhileIdle`. An inexact alarm gives no exemption for starting a foreground service from the background on Android 12+ (ALERTS.md says this for the Adhan; the comments in `StatusCountdownService` say the same).
  - `AlarmDispatcher.ring` (`AlertReceiver.kt:418-423`) catches the refusal and posts `noor_alarm_failed` on `CHANNEL_NOTIFY`. Alarms deliberately never use the backup channel, so there is no sound at all.
  - Snoozes (`armSnooze`, :188-194) and "Try it" (:236-244) fail the same way.
  - The UI understates it: `phoneIssues(forAlarms = true)` (`AdhanScreen.kt:442-446`) shows "Alerts may come late. Allow exact alarms." with `blocking = false`. Save (`AlarmScreen.kt:145-149`) asks only for the notification permission.
- **Fix:**
  - For alarms, make this a blocking issue ("Alarms will not ring"), and ask for exact alarms on Save (`ACTION_REQUEST_SCHEDULE_EXACT_ALARM`) the way notifications are asked.
  - Make `noor_alarm_failed` say why in this case.
  - Add a last resort for alarms: a channel such as `noor_alarm_backup` that uses `USAGE_ALARM`, has a non-Adhan alarm tone as its own sound and `CATEGORY_ALARM`, mirroring the Adhan's backup, so a sleeper is still woken.

### 2. MEDIUM (missed alerts) — Revoking exact alarms cancels everything, and nothing re-arms
- **Scenario:** the user turns off "Alarms & reminders" for Minhad in Android's settings. Android kills the app and removes all its exact alarms. Every prayer alarm, user alarm, snooze and the countdown's minute alarm is exact.
- **Why:** `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` is only sent when the permission is granted. `SystemEventsReceiver` (`AlertReceiver.kt:173-183`) therefore never hears about a revoke. Nothing re-arms until the process starts again (the app is opened, a widget updates, a reboot, a clock change). Until then the phone is completely silent, not "late".
- **Fix:** a safety net that survives the revoke and calls `AlertScheduler.reschedule`: a WorkManager periodic job (6–12 h), or an inexact `setWindow` daily alarm (inexact alarms are not removed).

### 3. MEDIUM (rings twice, timing-dependent) — A snooze is not claimed when it is delivered
- **Scenario:** a snooze alarm fires, and a re-arming runs at the same moment (the app opened, a settings change, a timetable update, or the process's own cold start).
- **Why:**
  - Prayer alarms are marked in flight synchronously (`AlertStore.begin`), and user alarms are claimed synchronously (`claimAlarm`, `AlertReceiver.kt:47-50`). Snoozes are explicitly excluded from that claim.
  - The snooze entry is only removed inside the coroutine, after `configFor` has suspended: `snoozeDone`, :100-102 after :94.
  - Meanwhile `rearmSnoozes` (`AlertScheduler.kt:211-221`) re-arms every stored snooze whose time is within 10 minutes. It re-arms this one in the past, Android delivers it at once, and the alarm starts again. `AdhanService` replaces the first ring and posts it as a silent "missed" note.
  - The same race lets a snooze ring after its note's Dismiss: `cancelSnooze` (:224-230) holds `snoozeNotes`, but `rearmSnoozes` reads the entries outside that lock.
- **Fix:** in `onReceive`, synchronously remove the snooze entry (remembering its `at`, the way `claimAlarm` does) before launching the coroutine. Run `rearmSnoozes` under `snoozeNotes` and re-read each entry before arming it.

### 4. MEDIUM (missed alarm) — A user alarm is dropped for good by a call, or by anything that looks like one
- **Why:**
  - `quietReason` (`AlertReceiver.kt:203`) treats `MODE_IN_CALL`/`MODE_IN_COMMUNICATION` as a call. For alarms, :379-393 then posts one silent "Silent during a call." note.
  - `AlertPlayer.callWatch`/`inCall()` (`AlertPlayer.kt:249-257`, which also counts `MODE_RINGTONE`) ends a ringing alarm as soon as a call rings. `AdhanService.ended` (:226-229) posts a silent note. There is no snooze and no re-ring after the call.
- **Scenario:** a WhatsApp or Teams call before Fajr, or a VoIP app that leaves `MODE_IN_COMMUNICATION` set, means no wake-up alarm at all. Clock apps instead ring quietly in the call or ring again afterwards.
- This is right for the Adhan (the owner's rule), but not for alarms. **Fix:** for alarms (`alarmId != 0`), on a call, auto-snooze with a short interval and post "Snoozed until …" rather than dropping the alarm.

### 5. MINOR (wrong text) — Arabic header has a grammar error
- `app/src/main/res/values-ar/strings.xml:678`, "المنبه بعد %1$s", combined with the `alarm_minutes` plural's `two` form "دقيقتان" (:596) produces "المنبه بعد دقيقتان".
- After بعد it must be the genitive, "دقيقتين" (the alerts module's own `noor_remind_minutes` already uses "دقيقتين").
- **Fix:** use `alarm_minutes_long` there, or a separate plural for that phrase.

### 6. MINOR (wrong text) — "Alarm in 8 h 42 min" goes stale for up to an hour
- `AlarmScreen.kt:501` computes `Instant.now()` during composition. Recomposition is driven by `rings`, which re-emits only at the next ring, at midnight, or after up to an hour (`AdhanViewModel.kt:129-130`).
- With the Adhan tab open, the header stays at the same figure.
- **Fix:** a one-minute ticker for the header.

### 7. MINOR — The ringing screen does not come back when one sound replaces another
- The playing notification always uses `ID_PLAYING` with `setOnlyAlertOnce(true)` (`AlertNotifications.kt:158`; `AdhanService.kt:130-132`).
- If the user pressed Hide on one sound and an alarm or Adhan then replaces it, the full-screen intent and heads-up do not fire again. The new sound plays with only the shade entry.
- **Fix:** when `current` is replaced, post the notification fresh (cancel it first, or alert again).

### 8. MINOR — The failure note doesn't explain itself, and alarms can be blocked with no record
- `noor_alarm_failed` is posted for every failure to start, with no reason (see item 1).
- `AlarmDispatcher` returns silently on `NO_NOTIFICATIONS` (`AlertReceiver.kt:381`), leaving nothing in the shade or the history. That includes the case where only the "Adhan" category is blocked. The Adhan tab does warn about this, so it is low impact.

### Suspicions I could not confirm without a device

- **The phone's alarm sound before the first unlock.** `phoneAlarmSound` (`AlertReceiver.kt:454-459`) prefers `getActualDefaultRingtoneUri(TYPE_ALARM)`, a `content://media/...` address. MediaProvider is normally not available before unlock; Android keeps a device-protected cache only behind `Settings.System.DEFAULT_ALARM_ALERT_URI`. If so, an alarm before the first unlock fails and falls back (:407) to `DEFAULT_NOTIFICATION_URI` on a loop: a notification ding instead of the alarm tone. Suggest using `DEFAULT_ALARM_ALERT_URI` first, then a bundled tone.
- **Wake-lock gap.** Nothing holds a CPU wake lock between the end of the alarm broadcast (`pending.finish()`) and `MediaPlayer.start()`. `setWakeMode` only covers playback; `whenForeground` and `prepareAsync` use main-thread delays. With the screen off and no full-screen intent (Android 14+ permission withheld), the CPU could sleep before the sound starts. The emulator end-to-end tests passed with the screen off, so it is probably fine. Robust alarm clocks hold a short `PARTIAL_WAKE_LOCK` from `onStartCommand(ACTION_PLAY)` until prepared or ended.
- **Crash risk in `AdhanService`.**
  - `shutdown()` uses `stopSelf()` without a start id (`AdhanService.kt:294-299`). If a new `startForegroundService` (an alarm due as an Adhan ends) is queued but not yet delivered, stopping unconditionally takes the service down while Android still waits for `startForeground`, which Android answers by crashing the app, and that alarm is lost.
  - The same applies to the theoretical `PlayRequest.from == null` path at :117.
  - Fix: `stopSelf(lastStartId)`, and call `startForeground` before any early stop.
- **`MODE_IN_COMMUNICATION` stuck on.** Some VoIP apps leave this mode set. That would make every Adhan "Silent during a call" and stop it after one second (item 4 above, for the Adhan too). The share report would show it.
- **Small id collision.** A new alarm's draft and "Try it" use id 20 (`PrayerAlarm.MAX`) even when a real alarm 20 exists, so their notification ids (4420) collide. Cosmetic.

**Checked and fine:** manifest exports (every non-widget receiver and service is `exported=false`; immutable `PendingIntent`s), request codes, foreground-service types on Android 14/15 (`mediaPlayback` is never started from `BOOT_COMPLETED`, `specialUse` is allowed there), DST and time-zone handling (every alarm is armed at an absolute instant and re-armed on `TIME_SET`/`TIMEZONE_CHANGED`), the clock put back (`claimAlarm` and the handled-prayer record prevent a repeat), alarms across midnight and up to ±24 h (the look-ahead window is enough), prayers that don't occur at high latitude (skipped cleanly), two alarms in the same minute, a prayer and an alarm together (the Adhan wins by design), the volume rise and fade (the limit survives the player's recoveries), wake-lock release, the countdown's battery cost (ticks only while the screen is on, minute alarms don't wake the phone), and plurals in all 11 languages (Russian and Arabic forms are complete).

### Design notes: "skip once" (off for today, back on tomorrow, as in Samsung's Clock)

**What to change in the model:**
- Add `skipDate: LocalDate?` to `PrayerAlarm`, appended as the 14th encoded field (`f.getOrNull(13)`).
- It must name the occurrence by its **prayer date** (`PlannedAlarm.date`), not the phone's calendar date. "30 min after Isha" rings after midnight, and "24 h before Fajr" rings the day before, so "today" is ambiguous; the prayer date is not.
- Older readers (the watch) stop at field 12 and ignore it.
- Keeping it in `AlertSettings` means it travels in `WatchConfig`. That triggers the existing settings-driven re-arming and also lands in the copy used before the first unlock.

**What to change in the planner and scheduler:**
- `AlarmPlanner.nextIn` filters out `it.date == alarm.skipDate`. That covers `plan`, `next` and `nextOfEach`, so the list, the editor, the header and Android's "next alarm" all update by themselves.
- `onFire` returns null when `date == skipDate`.
- `AlertScheduler.keepDue` must also refuse it.
- A stale date is harmless (dates never come back). Clear it on save if it is more than two days in the past.

**Semantics:**
- "Skip" targets `AlarmPlanner.next(config, alarm, now)`, the next ring strictly after now. Skipping while an alarm rings or sits in its 10-minute window therefore skips the next one, not the current one.
- If the alarm is snoozed, Skip should also cancel the snooze (`cancelSnooze`).
- Turning the switch off and on, or editing the alarm, clears the skip (as Samsung and Pixel do).

**UI:**
- On the card: a "Skip next" action from the long-press menu or a chip. The card then shows "Skipped · rings Wed 4:27" with an Undo.
- Optionally an "Upcoming alarm" notification 1–2 h ahead with a Skip action. That needs a new receiver action with its own request code (for example 7450 + id, a different action from Dismiss). Before the first unlock the settings cannot be written, so keep pending skips in device-protected storage, as the snoozes are, and merge them in after unlock.

**Pitfalls:**
- Never key the skip by `at` (it moves when settings or the place change) or by the phone's zone.
- An alarm that rings only some weekdays must still skip exactly one ring.
- Travelling changes the place's date only within the same occurrence.
- The prayers' own "off today" already exists in substance as `AlertStore.markHandled(prayer, date)`, which could back a bell "off for today".
- Tests to add: midnight crossing, ±24 h, a daylight-saving week, `keepDue` with a skip set inside the due window, and skip together with a snooze.


## E. Settings, location, onboarding, support (the hunter's report, as written)

# Settings, location, onboarding, support and shared code: bug review (read-only)

I edited no files and ran no Gradle; everything here comes from reading the code. You committed `0ab70c4f` while I was reviewing. Each finding says whether it is in 0.34 as released, in the new commit, or in both. Line numbers are as I read them and may have shifted a few lines.

### Findings, most severe first

### HIGH

**1. "Refresh location now" gives no feedback (0.34 as released)**
- **Where:** `ui/settings/SettingsViewModel.kt`, `fun refreshLocation() = container.scope.launch { runCatching { container.location.refresh() } }`.
- **What the code does:** the result is thrown away, and the row gives only the usual tick.
- **What the user sees:**
  - With no permission or location off, `refresh()` finds nothing and nothing happens.
  - With a fix in the same place, `describe()` reuses the old names (the 0.3 km / 3 km reuse path) and nothing on screen changes.
  - With no fresh fix within 20 to 25 s, `LocationRepository.refresh()` falls back to `lastLocation` of any age. The app then "succeeds" with a stale position and still shows nothing.
  - In every case: one tap, a tick, no spinner, no result.
- **Fix:** route the row through `Relocator` (`0ab70c4f` does this) and show each outcome: Found, NoPermission, ServicesOff, NoFix.

**2. Problems the new refresh row in `0ab70c4f` brings**
- (a) The first time permission is refused, the row runs `context.startActivity(appDetailsSettings(...))`. Someone who has just tapped "Don't allow" is sent to Android's App info page. Only send them there after a *permanent* refusal (`shouldShowRequestPermissionRationale` is false after a request), and explain it in a line of text first.
- (b) `RefreshMark`'s `LaunchedEffect(found, running) { … Confirm }` fires again every time the screen is entered while the relocator's result is still within `EXPIRES_MS` (20 s). Going back into Settings buzzes "confirmed" again. Key the haptic to a one-time event id, not to state.
- (c) The same result is also shown on Today, so one refresh is announced twice. `firstUse` is used up by the Settings tap.
- **Fix for all three:** make the result an event that is used once, and have only the screen that asked show it.

**3. The place name stays in English when the app is in Arabic (both versions)**
- There are several causes. Any one is enough.
- **Arabic look-up failure is kept.** In `data/LocationRepository.kt` (`describe`), the English and Arabic geocoder calls run side by side, each with an 8 s timeout. When English succeeds and Arabic fails or times out, `nameAr` is null. The only fallback is `if (label == null && gaz != null) { label = …; labelAr = … }`, so the gazetteer's Arabic name is used only when *English* also failed.
- **The null stays.** The reuse path (same place within 0.3 km / 3 km) copies the old names forward. Once `nameAr` is null, it stays null for as long as the user stays put. Changing the language never triggers a new look-up.
- **The display falls back to English.** `data/PrayerProvider.kt`: `nameAr = last.placeNameAr ?: if (closeToCity && last.placeName == null) near.nameAr else null`. Because `placeName` is not null, the nearby city's Arabic name is never used, and the English name is shown.
- **Arabic look-ups can come back in Latin letters.** Android's geocoder often returns Latin script for `ar` in smaller places. That is stored as `nameAr` and never checked.
- **Places picked by hand:** `choosePlace` sets `placeContextAr = null`. In `WorldStore`, a pinned online (Photon) result stores its `title`, in whatever language Photon answered, as `nameEn`. In `SettingsScreen`, `placeTitle` uses `nameAr ?: nameEn` without going through `PlaceText.en`.
- **Fix:**
  - Fill `labelAr` from the gazetteer on its own whenever the Arabic result is missing or contains no Arabic letters.
  - On the reuse path, try the Arabic look-up again when `nameAr` is null.
  - In `PrayerProvider`, use `near.nameAr` whenever `closeToCity`, not only when `placeName == null`.
  - Look the name up again when the language changes.

### MEDIUM

**4. Welcome asks "Where are you?" twice (both versions)**
- **Where:** `ui/onboarding/OnboardingScreen.kt` (around 303–387): `LaunchedEffect(Unit)` with `cityAsked` → `step = if (place != null) ADHAN else PLACE`.
- **Scenario:**
  1. On the place step, the user opens the location page and taps "Use my current location".
  2. `LocationViewModel.useAutomatic` (143–147) sets AUTO, starts `refresh()` and calls `done()` at once.
  3. Back in Welcome, `place` is still null, because the fix takes seconds. The place question is shown again.
- **Fix:** treat "AUTO with the permission granted" as answered, or wait for the fix the same way the welcome's own button does (`seeking`).

**5. "Use my current location" with location switched off fails silently (both versions)**
- **Where:** `useAutomatic` and the onboarding foreground path.
- **What happens:** the mode becomes AUTO and `refresh()` returns nothing, because `PlatformLocation.askable` filters out every provider that is off. The old place stays, or there is no place at all. Welcome's 3 s `seeking` gives up without a word, and no one offers to open location settings.
- `0ab70c4f` handles location being off only on the Settings refresh row (`ACTION_LOCATION_SOURCE_SETTINGS`).
- **Fix:** check `LocationManagerCompat.isLocationEnabled` first and use the same prompt.

**6. The Support page in a build not installed from Play (both versions)**
- **What happens:** `PlaySupportStore.connected()` returns OFFLINE when billing cannot connect. The page then shows "Support needs the internet and Google Play" with a "Try again" button.
- **Why it is wrong:** the owner installs from `dev-latest`, so he will always see this message. It is untrue for a phone that is online, and "Try again" can never succeed. HANDOVER §53 describes this case as handled.
- `fromStore` / `storeOnPhone` are used only in `cardDue`, not on the page.
- **Fix:** if the app was not installed by Play, say "Support is available in the Google Play version" and hide "Try again".

**7. A thank-you can be counted twice (both versions)**
- **Where:** `support/Support.kt` (`SupportSettler`, started at `appOpened` plus 4 s) and the Support page both settle pending purchases.
- **Scenario:** a purchase is pending, the user opens the app, and the page is open within the same few seconds. Both call consume. The loser gets `ITEM_NOT_OWNED`, and `PlaySupportStore.finish` treats that as Ok. Both paths then record the tip, so the record and the thank-you happen twice.
- Also: on timeout, `connected()` returns `c to OFFLINE` with the client still connected. It is never ended, so there is a small leak of the connection.
- **Fix:**
  - Settle through one mutex or a single owner.
  - Treat `ITEM_NOT_OWNED` as "already done", without recording it.
  - Call `endConnection()` on timeout.

**8. Quick taps are lost on the steppers (both versions)**
- **Where:**
  - `SettingsScreen` Hijri adjustment: `vm.setHijriAdjust(s.hijriAdjust + 1)`.
  - `OffsetsSheet`: `onSet(p, m + 1)`.
- **Why:** both compute the new value from the last state collected. Two taps before DataStore emits again both write the same value. The user taps twice, sees +1, and the day count is off by one from what they meant.
- **Fix:** do the change in the repository's `edit { }` relative to the stored value (`old + delta`, then coerce).

**9. Background location and the precision row (both versions)**
- Asking for "Allow all the time" without foreground or one-time permission first fails silently, because Android ignores the request.
- The precision row says "Approximate" when there is no location permission at all.
- **Fix:** ask for foreground first and show "Not allowed" when there is none.

**10. The map's search leaks into the place list (both versions)**
- **Where:** `ui/location/LocationScreen.kt`. `MapPane` (around 687) and `HomePane` (around 284) share `vm.setQuery`.
- **What the user sees:** text typed in the map's search appears as a filter on the home list after Back.
- **Fix:** give each pane its own query, or clear it when the pane changes.

**11. Search misses Turkish ı and Arabic spelling variants (both versions)**
- `WorldPlaces.fold` strips accents, but ı (dotless i) has none to strip, so it stays ı. "Diyarbakır", typed on a Turkish keyboard, does not match the data's "Diyarbakir".
- The Settings search does no Arabic folding: أ/إ/آ against ا, ة against ه, ى against ي.
- **Fix:** map ı to i in `fold`, and add the Arabic letter folding.

**12. English fragments in the nine Beta languages (both versions)**
- `regionsWord` (`LocationScreen.kt` 395–401) has English and Arabic only.
- `WorldStore.countryName` is English for every language except Arabic.
- `zoneText` uses Arabic or English only (`Locale ar else ENGLISH`).
- **Fix:** use `Locale("", cc).getDisplayCountry(uiLocale)` and `TimeZone.getDisplayName(…, uiLocale)`, plus string resources for the regions word.

**13. The map's "offline" banner flickers (both versions)**
- **Where:** `TileMap` / `TileCache`. The offline flag takes the last result, and a 404 counts as offline.
- **What the user sees:** with ocean tiles or tiles past the zoom range, the banner flickers while the user is online.
- **Fix:** set offline only on IO or connection errors, and clear it on any successful response.

### LOW

**14. The Support banner in `0ab70c4f`**
- An infinite 9 s transition redraws for as long as Settings is visible, which costs battery and frames. Settings should be static.
- The star's rotation, `22.5f + 30f * t * s.speed`, jumps back at every restart of the loop.
- `remember { Support.recordNow … ?: false }` is read once. During the first 4 s after start, before the settler has run, the banner shows "not yet supported", and it never updates.
- **Fix:** read the record as a flow; animate only once on appearance, or use an angle that keeps running.

**15. Qibla's compass restarts when the place updates.** `QiblaViewModel` uses `flatMapLatest` on the point. Each AUTO refresh produces a new point and re-registers the sensor, so the needle jumps or settles again. Fix: `distinctUntilChanged` on the rounded position.

**16. `FindMoon` can show a stale reading** after the device is moved (it holds the last sensor value).

**17. `cardDue` calls PackageManager (the installer check) on the main thread.** Fix: compute it once on IO.

**18. The default time format does not follow the phone.** Changing the phone's 24-hour setting or language while the app runs does not update the time format until the stored settings change.

### Suspected but not confirmed

- **The language sheet may open again after a language change.** `dialog` is `rememberSaveable`. `ChoiceDialog` calls `onSelect` (which calls `setApplicationLocales`, so the activity is recreated) before `sheet.hide()` completes and clears `dialog`. The saved state would restore the sheet. I have not run this on a device.
- **Tab labels may be shortened with "…"** in German "Einstellungen", French "Aujourd'hui" and Russian "Настройки" on narrow phones or with large font. The screenshot tests cover English and Arabic only.

### Checked and found sound

- Compass: the sensor is unregistered (`awaitClose`), the declination comes from `GeomagneticField`, and the axes are remapped for orientation.
- Qibla collects only while the screen is visible.
- `PlatformLocation`: the providers race, waiting for a sharper fix works, and permission errors are caught.
- `TimetableUpdater` reads digits correctly, Arabic-Indic included.
- The privacy page covers billing, Esri, Photon and the geocoder.
- Language sync with AppCompat below Android 13.

### List 1: Settings section titles as the user sees them

**Main Settings page (0.34 as released):**
1. "LOCATION": only shown when the place is set automatically
2. "PRAYER"
3. "APPEARANCE"
4. No title: Galaxy Watch, About Minhad, Support Minhad. **This confirms the owner's report.** In `0ab70c4f` this group is titled "MINHAD" (Arabic "منهاد") and the Support banner sits above it.

**Pages inside Settings:**
- **Prayer times:** untitled groups (calculation method, Asr, adjustments), then Hijri with a footnote, then high latitude, also untitled.
- **Language:** one group, no title.
- **Countdown:** untitled, then "STATUS BAR".
- **About:** untitled.
- **Home scenery:** "SKY GRAPHICS", then an untitled Sun's path group, the scenery heading, then untitled seasons and stars groups.

### List 2: names that read oddly or are not translated

- **"Pacific Northwest"** is a US regional name and means little elsewhere. Its translations read as clumsy literal renderings: "Kuzeybatı Pasifik", "Pazifischer Nordwesten", "شمال غرب المحيط الهادئ", "Тихоокеанский северо-запад". Better: "Forest and mountains", or name the type of land.
- **"Galaxy Watch"** in every language: brand-specific, and wrong for other Wear OS watches. Better: "Watch" (ساعة).
- **"Minhad" in Latin letters** in the Urdu and Bengali group title. Urdu's `support_title` mixes scripts.
- **"System"** for the language choice, while Arabic says "لغة النظام". The nine should match the Arabic sense: "phone's language".
- **"Auto"** is left in English or as an abbreviation in several of the nine.
- **Malay and Indonesian "Bukit pasir" / "Bukit hijau"** are odd scenery names ("sand hill", "green hill"). "Gumuk pasir" is the usual Indonesian word for dunes.
- **"Red rock" / "Roca roja"**: Roca roja reads as a single stone. "Rocas rojas" or "Cañón rojo" is better.
- **Words that stay in English in the nine** (findings 3 and 12): the regions word, country names, time-zone names, and place names from the Photon or English geocoder.


## C. Widgets, Watch page, the Studio face (the hunter's report, as written)

I found 11 real bugs; none is critical. The worst is a countdown that shows one minute too many for 30 minutes after every prayer, when a widget's own option differs from the app's setting. I read the code only: nothing was built, run or tested on a device, and the size numbers in the audit are worked out from the code. "Base size" below means the fixed size each widget shape is designed at (for example Today "Full" is 360×372 dp).

### Bugs, most serious first

**1. Medium-High: the countdown shows one minute too many for 30 minutes after each prayer** (`Widgets.kt:367-382`, with `ctxFor` at 171-185)
- **When:** the app's "time since the Adhan" is on (the default) and a widget's own "After the Adhan" is set to "Next prayer".
- **Why:** `ctxFor` gives that widget its own countdown to the next prayer, but `nextChange` schedules updates only from the app's countdown (`val c = p.content`, which is `fr.c`). The app's "+mm" display changes at second :00, while a countdown to the next prayer changes one second later.
- **Effect:** the widget is redrawn at about :00.02 and keeps showing "−1:24" from :01 to :59 while the seconds wheel shows 58, 57 and so on. The correct reading is −1:23:xx.
- **Fix:** collect every widget's own content in `prepare` and take the earliest next change across all of them.

**2. Medium: on Samsung the widgets shrink by up to 16% and sit off-centre** (`Widgets.kt:286`)
- **How sizes are chosen:** each size gets one extra layout at 84% of its height. Android shows the closest layout that fits, and a layout only fits if the real size is at least as large in both directions.
- **When:** the real height is just 1–2 dp under what the launcher reports, which is the Samsung case that comment describes. The full-height layout then no longer fits, and Android uses the 84% one.
- **Effect:**
  - Shapes limited by their height lose up to 16% of their scale. Example: Today Full at 380×400 goes from scale 1.056 to 0.903, leaving about 27 dp of empty space on each side.
  - Shapes limited by their width stay the same size but are centred in the top 84%, so the extra space collects at the bottom.
  - The editor's preview, drawn at the reported size, never shows this.
- **Fix:** offer finer height steps (for example 0.98, 0.95, 0.90, 0.84) and also widths a few dp narrower.

**3. Medium (likely, not checked on a device): the minute can lag the seconds by up to about 45 s** (`Widgets.kt:549-557`, 342-345)
- **Why:** the minute update relies on a timer inside the app plus an alarm as a backstop. On Android 14, a fresh install does not get the exact-alarm permission unless the user grants it, so the code falls back to an inexact alarm (`am.set(RTC)`). Android may deliver that up to 75% of the wait late, about 45 s for a one-minute wait.
- **When:** Android 14 also freezes apps running in the background, which stops the in-app timer.
- **Effect:** the hours and minutes picture can be up to about 45 s behind the seconds wheel.
- **Fix:** at least tell the user that exact alarms keep the widget's minute on time, or find a way to tick the minutes on the home screen's side.

**4. Medium-Low: Android 8–11 tablets and landscape home screens show broken widgets** (`Widgets.kt:284`, `WidgetRender.views:307`, `widget_v3.xml`)
- **Why:** before Android 12 only the first size is built: the portrait one (minWidth × maxHeight). Each picture sits in a full-size image view, placed by padding and scaled with `fitStart`.
- **Effect:** in landscape (wider and shorter) each picture's box loses the height difference, so pictures shrink by different amounts or vanish entirely. The countdown, which is not scaled, drifts away from the text around it.
- The same thing happens on Android 12+ whenever the layout shown is not the real size (see suspicion a).
- **Fix:** give each picture a fixed size and a margin (Android 12+) or use a gravity-based container. Before Android 12, build for landscape too and pick one by orientation.

**5. Low-Medium: the editor's preview countdown is a minute too high for 59 seconds of every minute** (`EditorStage.kt:109`)
- **Why:** the preview is rebuilt at :00.04 each minute, but a countdown's minute changes one second after the whole minute.
- **Effect:** the preview shows "−1:24" next to a turning wheel at :59, :58 and so on.
- **Fix:** time the rebuild with `Widgets.nextMinute(c, now)`.

**6. Low: Turkish date banner shows "Sali" and "Pazartesi̇"** (`WidgetDesigns.kt:1003`)
- `d.weekday` is upper-cased in Turkish ("SALI", "PAZARTESİ") and then lower-cased with `.lowercase()`, which does not use Turkish rules.
- The result is "sali" instead of "salı", and "pazartesi" with a stray combining dot.
- **Fix:** use `f.weekday(today)` directly.

**7. Low (depends on the launcher): the editor can fix the wrong shape at placement** (`WidgetConfigActivity.kt:49-52`, `Widgets.sizeDp:468-473`)
- **When:** before Android 12, the settings page opens as the widget is placed. Launchers that don't report a size at that point make `sizeDp` fall back to the preview size, so the page picks a shape for that size (for example Columns for Today).
- **Effect:** the first change made on the page saves that shape for good. A 2×2 Today can end up permanently in Columns: tiny, with large empty bands.
- **Fix:** don't save a shape chosen while the size is unknown; leave it on Auto.

**8. Low: a widget tap is replayed when the app's screen is rebuilt** (`MainActivity.kt:153`)
- `widgetOpen` is read from the launch intent on every `onCreate`, including after Android restores the app or the app's language changes.
- Rotation and dark mode don't trigger it (`configChanges` covers them).
- **Effect:** the app jumps back to the tab the widget opened (by default Today).
- **Fix:** ignore it when `savedInstanceState != null`.

**9. Low: one failed update stops all further updates** (`Widgets.kt:77`, 344)
- If `frame` or `prepare` throws, the error is swallowed and `armNext` never runs.
- With the alarm already used up, the widgets freeze until Android's own half-hourly update.
- **Fix:** arm a fallback alarm (for example one minute later) in `finally`.

**10. Low: Date widgets lag after dark mode or wallpaper changes**
- Nothing listens for a dark-mode or wallpaper change.
- A Date widget with the "As the phone is" or "Wallpaper colours" background updates only at the next quarter hour (`QUARTER`). Prayer widgets catch up within a minute.

**11. Low: Watch page messages can be wrong or flicker**
- **"Sync failed" sticks** (`WatchScreen.kt:276`): it outranks "received", is shared by every watch, and stays until the next manual sync, even after the watch confirms it received the settings.
- **"Sending" when nothing was sent** (`WatchViewModel.sendFace:79-80`): if sending fails but opening the face page on the watch works, the step shows "Sending…" for 5 minutes.
- **"No Wear OS" flicker** (`WatchSetup.snapshot`): any single failed check returns "unavailable", so the page briefly shows "No Wear OS" between the 15-second checks.

### Suspicions I could not confirm
- **a.** If the launcher draws a widget even 1 dp narrower than it reports, no layout fits and Android uses the smallest one. Each picture is then rescaled on its own and misaligned.
- **b.** On large widgets or foldables, the memory cap for pictures (`allowed`) can drop the landscape layouts, which then leads to (a).
- **c.** Several fallbacks draw text at a fixed 12 dp without checking it fits (for example `next4x1` line 377). Long names in the new languages, with a two-digit hour, may run into the countdown.
- **d.** At 130% text size with the phone's font size at 115% or more, Today Full's rows are 32 dp apart but 34 dp tall, so the highlight on the next prayer overlaps its neighbours.

### Empty-space audit

**How every widget is sized (`WidgetRender.design`, 208-221):**
1. Each shape is drawn once at its base size: Compact 176×84; Square, List and Ring 176×176; Banner and Row 360×84; Wide, Columns and Arc 360×176; Tall and Full 360×372.
2. The drawing surface is always exactly the base size (`compose`, line 233). So none of the layout code ever sees the widget's real proportions. The branches written for narrow or short widgets are dead code (`today4x4` narrow, `next2x1` under 64 dp, `date2x1` under 60 dp, `strip4x1` under 64 dp, `nextTall` narrow).
3. The drawing is then scaled evenly by s = min(width ÷ base width, height ÷ base height) and centred. Whichever direction has room to spare gets an empty band on both sides.
4. On top of that:
   - The shape is fixed when the widget is first placed and kept at every size (`withLayout`).
   - The editor offers any shape at any size.
   - Samsung's 84% layout (bug 2) adds shrinkage.

**Today, Full (360×372, about square):** any widget whose height is less than about 1.03 × its width is limited by height, and the leftover goes to the left and right.
- A 4×3 at 380×300 scales to 0.81: about 45 dp empty each side, plus 16 dp of inner padding.
- A 4×4 hit by bug 2 loses about 27 dp each side.
- Inside, the rows are a fixed 34 dp and text never grows past its designed size (`f = min(1, …)`).

**Row (360×84, 4.3:1):** a 4×1 widget is taller than that ratio, so it is limited by width and the leftover goes to top and bottom.
- At 380×110: 13 dp bands, plus 10.6 dp padding, plus about 14 dp of slack inside each cell (a 37 dp block of text centred in a 64 dp cell). That is about 38 dp empty above the names.
- Bug 2 adds more space at the bottom. Resized to two rows, the empty bands double.

**List (176×176 square):**
- In a wide widget the leftover is left and right: about 90 dp each side at 4×2.
- The rows use a fixed 22 dp height and text stops at its designed size, so even a square List never grows its text.

**Columns, Wide, Arc (360×176):** these roughly fit a 4×2. Taller widgets get bands at top and bottom.

**Next Tall (360×372):** same behaviour as Full.

**Compact (176×84, also Today's Compact):** limited by width on most 2×1 widgets. Inside, the name and countdown block (about 50 dp) is centred in 84 dp, and the left alignment leaves the right side empty.

**Ring:** the ring is a fixed 150 dp in 176 dp. Non-square widgets get side or top/bottom bands.

**Date Banner:** drawn at H ÷ 96, so only 87.5% even at its exact base size. Date at 4×2 automatically picks Banner (360×84 in about 360×176), leaving about 46 dp empty at top and bottom. The code comment says "4×2 the same enlarged", but the even scaling can never enlarge it.

**Why the countdown looks odd:**
- The seconds wheel's pictures are made for at most 40 dp text, so when a widget is enlarged the seconds stop growing while the minutes keep growing. At 1.3× scale they are about 57% of the minutes' size instead of the designed 74%.
- The countdown then comes out narrower than the room reserved for it, and the gap stays (for example beside the name in Today's header).
- The countdown picture's height also includes empty room below the digits (0.848 × size against a 0.773 × size baseline), so there is a few dp of extra gap under it.

**What a fill-the-space layout would need:**
- **Draw on the real proportions.** Keep the same scale s, but make the drawing surface (width ÷ s) × (height ÷ s) instead of the base size. The layout code already lays out from W and H (row spacing, bottom-anchored countdowns, centring, column widths), so List, Full and Row would spread to fill. The picture cache key (`Composed`) would have to include the proportions.
- **Let text grow, within limits.** Allow text to grow into spare room up to a cap: for example Row's times, List's rows (`f = min(1, …)`) and Full's 34 dp rows.
- **Limit stretching.** Cap the stretch (for example 1.5× the base proportions) and centre beyond that, so a List at 4×1 is still sensible.
- **Re-check.** Re-run the size and render tests at many proportions.
- **Seconds wheel and Samsung fit.** Generate larger wheel pictures (or limit the minutes to the same ratio). Replace the 84% step with finer heights and widths (bug 2).
- **Owner's decision:** whether a resized widget may re-pick its shape. He asked on 28 November that it "remain the same", and that rule is a big part of why the space is empty. It should be put to him.


## D. Watch app and the core engine (the hunter's report, as written)

I read every file in my area. I did not edit anything or run Gradle; all findings come from reading the code. Below are four confirmed bugs, four smaller confirmed issues, and a short list of things I could not confirm without a watch.

### Confirmed bugs, most serious first

### 1. Wrong time shown: a chosen Hanafi Asr is ignored wherever an official timetable applies
- **Where:** `core/prayer/.../WatchConfig.kt:60` and `core/prayer/.../authority/Timetable.kt:35-44`. The phone does the same in `app/.../data/PrayerProvider.kt` (`resolve`).
- **Scenario:** The place is inside an authority's area (Singapore, whose table runs to 31 Dec 2026, or a Dubai table day). The user sets Asr to Hanafi, either on the phone or with the watch's own Asr chip. Asr is still shown at the table's Standard time, about an hour early. The watch's Times page says "Hanafi" right next to the wrong time. The tile, complication, face and alerts all use this same time.
- **Why:** `compute()` returns `official?.day(date, zone, profileId, user)` whenever the date is in the table. `Timetable.day` only applies `user.minuteOffsets`; it never looks at `user.asrSchool`. `TimetableTest` only checks that the table matches the home screen, so it does not catch this.
- **Fix:** When `user.asrSchool` is set and differs from the profile's, don't use the table's Asr. Either calculate that day with the engine, or keep the table's other five times and take Asr from `PrayerEngine.compute(...)`. Put the same rule in `PrayerProvider.resolve` so phone and watch still agree.

### 2. Wrong order: with the "Middle of the night" rule, Fajr can come before the previous night's Isha
- **Where:** `PrayerEngine.kt:177-199`, which then feeds `Schedule.state`, `WatchConfig.events` and `AlertPlanner`.
- **Scenario:** Oslo in August, MWL, rule set to Middle of the night. Neither 17° nor 18° is reached, so both times are clamped.
  - Isha(day N) works out to `mid_N + 43200 + (sunrise_N + sunset_N)/2`.
  - Fajr(day N+1) works out to `mid_N + 43200 + (sunrise_N+1 + sunset_N+1)/2`.
  - So Fajr(N+1) minus Isha(N) equals the day-to-day drift of solar noon, which is about −12 s a day in mid-August.
  - MWL rounds both to the nearest minute, so on roughly one day in five Fajr lands a minute before Isha. The countdown and alerts then go Maghrib → Fajr → Isha → Shuruq: the Fajr Adhan rings, then the Isha Adhan a minute later.
- **Why:** each day is calculated on its own night (`86400 - (sunset - shuruq)`), never on the real night between sunset N and sunrise N+1. The other rules can't overlap (angle-based uses at most 18/60 + 18/60 of the night; one-seventh uses 2/7), so only this rule is affected.
- **Fix:** In `WatchConfig.events` / `Schedule.state`, clamp each Fajr to be no earlier than the previous day's Isha. Or, for this rule, calculate Fajr from the previous day's sunset to this day's sunrise.

### 3. Wrong number on the Studio face: steps of 1,000 or more are misread in several 0.34 languages
- **Where:** `wear/.../studio/HealthSlots.kt:155-167` (`parse` and `NUMBER`).
- **Scenario:** The health slots ask for SHORT_TEXT, so the provider's own locale-formatted text is parsed.
  - **French or Russian watch:** "6 480" uses a no-break space (U+202F or U+00A0). The regex only accepts `[,٬ ]`, so it falls back to `\d+`, which matches "6". The rest is trimmed as whitespace, so the face shows **6 steps**.
  - **German, Turkish or Indonesian watch:** "6.480" also matches "6", but what follows starts with ".", so it returns null and the face shows "--" all day once steps pass 999.
  - **Bengali digits:** `\d` matches ASCII only, so there is never a match.
- **Fix:** Accept `.`, `'`, U+00A0, U+202F and U+2009 as group marks when exactly three digits follow. Convert any Unicode digit with `Character.digit` before matching. Treat "6.4" (one or two digits after the dot) as a decimal, not "6.480".

### 4. Choosing a tasbih preset or resetting can be lost (likely; needs an emulator check)
- **Where:** `wear/.../ui/TasbihScreen.kt:85` together with `NoorWearNav.kt:101, 109-110`.
- **Scenario:** Counter → ⋯ → pick "Astaghfirullah". `onChoose` starts a DataStore write and pops straight back. The counter screen is composed again with `tasbih?.let { initial -> ... }` and `var s by remember { mutableStateOf(initial) }`. That `remember` has no key, so `s` is fixed to whatever `tasbih` held at that frame. The DataStore write, which includes an fsync, often lands after that frame. The counter then still shows the old preset, and the next tap saves `s.increment(...)` with the old preset, overwriting the user's choice. Reset is affected the same way.
- **Fix:** Key the remember on the stored state (`remember(initial.preset, initial.stepIndex, initial.rounds) { ... }`). Better: keep the counter's state in the ViewModel, update it at once there, and let DataStore save it.

### Smaller issues (confirmed in code)

### 5. A time zone the watch doesn't recognise becomes UTC with no warning
- **Where:** `WatchConfig.kt:107` and `LocalSetup.kt:124`.
- **Problem:** The phone sends the IANA id from its own tzdata or from the timezone-boundary-builder map (e.g. "Europe/Kyiv", "America/Ciudad_Juarez"). If the watch's tzdata is older, `ZoneId.of` throws and every time is shown in UTC, hours off. This is unlikely while the watch's minimum is SDK 33 (tzdata is updatable there), but the fallback is the worst possible choice.
- **Fix:** Fall back to the watch's own time zone, or also send the offset at noon and fall back to `ZoneOffset`.

### 6. A race can bring back old watch settings
- **Where:** `ConfigRepository.refreshLocal` (lines 133-147).
- **Problem:** It reads the setup, builds a config (timetable I/O included), then writes `keyLocal` without checking the setup again. If the user saves new settings while a time-zone/12-24 h/weekly rebuild is running, the old config is written over the new one. The watch then calculates from the old settings (for example the old city) until the next rebuild, which can be up to 7 days.
- **Fix:** Do the build and write inside one `store.edit {}`, or only write if `p[keySetup]` still equals the setup that was read.

### 7. The DATE_CHANGED entry in the watch manifest never fires
- **Where:** `wear/src/main/AndroidManifest.xml:224`.
- **Problem:** `ACTION_DATE_CHANGED` is not on Android 8+'s list of broadcasts a manifest receiver can still get, so it is never delivered there. Today's timelines cover midnight, so nothing visible breaks, but this backup does not exist.
- **Fix:** Remove it, or rely only on the timelines.

### 8. Day boundaries disagree when the chosen city is in another time zone
- **Tools tile tasbih count:** `ToolsTileService` reads the count with the watch's date (`todayOn(LocalDate.now())`) but places it in the entry for the city's date (`s.date == today`). Between the two midnights the tile shows 0, or yesterday's count.
- **Studio face Hijri date:** `FaceData.kt:151` uses the watch's own date (`today = local.toLocalDate()`). The home screen, tile and Hijri complication use the city's date. For example, with the watch in Dubai and the city set to London, the face shows the next Hijri day from 20:00 to 24:00 Dubai time.
- **Fix:** Pick one rule (the city's date, as 0.25 decided) for both.

### Small cost and race issues
- **Daily rebuild of the watch's own settings.** The `moreOfficial` check (`ConfigRepository.kt:144`) is true every day while the table runs past today+56, because the window end moves forward daily. Once a day the watch then:
  - rewrites `keyLocal`,
  - refreshes every complication and tile,
  - reschedules alerts,
  - sends an urgent status item to the phone.

  It does nothing visible. Comparing against the table's own last date instead of the window's end would stop it.
- **Sound download cut short.** `ReceivedSounds.prune` deletes `*.part` files, so a settings arrival during a sound download removes the file being written. The rename then fails, the receive returns false, and the phone sends it again.
- **Face file shared between two calls.** `FacePush.installOrUpdate` always writes `cacheDir/noor_face.apk`. If the phone's choice (`ConfigListenerService`) and `FaceUpdateReceiver` run at the same time, one call can delete the file while the other reads it. Use a temporary file per call.

### Not confirmed (needs a device)
- **Tile countdown digits:** `PrayerTileService.countdown` uses `DynamicInt32.format()`, which the tile renderer formats in the watch's system language. With Western digits chosen in Minhad but the watch set to Arabic or Bengali, the tile may read "in ٢ h ٣ min". The code already guards the opposite case (Arabic-Indic chosen), not this one.
- **Ranged complication over 100%:** The NextPrayer RANGED_VALUE live value is not clamped to its maximum. Third-party faces might draw more than 100% for a moment before the next entry takes over. The pushed WFF faces clamp it themselves.

### Checked and found correct
- Next/current prayer at the exact minute, across midnight and after Isha (`!isAfter` / `isAfter` agree in `Schedule` and `Intervals`).
- Clock-change days: minutes are counted on the noon offset and converted back the same way; neither bundled timetable is in a zone with clock changes.
- Countdowns rounding up on the watch, tile, face and in `TextFormat`.
- Old and new message formats between phone and watch: unknown keys are ignored, unknown languages fall back to "follow the watch", the alarm label is percent-encoded so it can't break the format.
- Zero-length intervals are skipped; `Schedule` never runs out of events because Dhuhr always exists.
- Polar Asr is already guarded (Engine033Test).
- The Qibla's Vincenty fallback near the antipode.
- Gazetteer region codes (AE-DU).
- The Israel→Palestine flag mapping.

One data note, not a code bug: the bundled `iacad_dubai.csv` holds 100 days ending 2026-11-30, so Dubai's times are calculated now; `muis_singapore.csv` ends 2026-12-31.
