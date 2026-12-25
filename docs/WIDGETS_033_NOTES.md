# 0.33: the widgets, and a second, adversarial pass over the alarms and the Adhan

Area: the phone's home-screen widgets (`app/.../widget/`) and the alerts (`alerts/`, and their planner in
`core/prayer/.../alerts/`). Branch `fix/033-widgets`, from `release/033` with the first background helper's work
(`docs/BACKGROUND_033_NOTES.md`). Everything below was tested in unit tests and Robolectric (software Android, a
software renderer, a simulated AlarmManager and MediaPlayer). **Nothing here was run on a phone or an emulator.**

Contents: A. the widgets (1 the option removed, 2 the colours' rule, 3 bug hunt and cost); B. the alarms and the Adhan;
tests run; not tested; for the lead and the owner.

## A. The widgets

### A1. The Arabic "Row order" option is gone (the owner's request, a visible change in the editor)

The owner, 30 November 2026: "I've noticed some weird options in the widgets ... Don't add these weird options." After
"Friday's Dhuhr as Jumu'ah" (removed by the first helper), the Arabic-only "Row order" ("As the language reads" / "Fajr
on the left") is removed: an Arabic row of prayers always reads right to left, Fajr first on the right, as the app's.

- Gone: `WidgetOptions.rowOrder`, the `RowOrder` enum, the `ORDER` control and its offer rule, the editor's choice, the
  fact `rtl` that only served it, the strings `w_order`, `w_order_lang`, `w_order_ltr` in both languages.
- A widget saved by 0.24 to 0.32 with the other order (`ro=FAJR_LEFT`) reads the line and ignores it; nothing crashes;
  the key is not written again.
- Tests: `WidgetOptionsTest` (old lines with `ro=` and `ju=` read and ignored in any position, not written again);
  `WidgetEveryOptionTest` (the control's probe is removed with the control; new: in every row layout, in both languages,
  Fajr is on the right in Arabic and on the left in English, and a saved `ro=FAJR_LEFT` draws the same picture);
  `WidgetGalleryTest` (its "fajrleft" variant is removed with the option; its random sample's draws are kept, so the 60
  mixes are the ones it always drew).

The other options are kept. Still to decide (as the first helper listed): Prayer name, Language/Digits/Time format,
AM/PM, Past prayers "Normal".

### A2. Texts under the legibility floor (the bug the first helper met in passing)

**Symptom.** `WidgetGalleryTest` checks every text against the pixels under it (4.5:1 over plain backgrounds, 3:1 over
the sky or the wallpaper) but drew only 60 random mixes of options from one seed, none of which failed. Another sample
showed "sky 360×176: set 17:40 4.4:1" and "today 176×372: row_name_marked Maghrib 4.5:1". A sweep written for this
(below) found the two and several more kinds, some far under the floor.

**Cause.** The colours' rule (`WidgetLooks`) judged each text against the background alone, modelled at three places,
and gave a quieter text the *least* strength that reads there. It did not look at:

| What was not looked at | Where it showed | How far under |
|---|---|---|
| The marked prayer's capsule on a light widget (a grey of its own, `#F2F2F7`): only the accent was checked on it, never the text's own colour | A text colour of one's own that reads on white and not on the grey (a dark green: 5.0:1 on white, 4.48:1 on the capsule): the marked prayer's name and time in every list | 4.48:1 ("today … row_name_marked 4.5:1") |
| The Sun's glow on the sky's arc, drawn between the background and the words | Sunrise's and sunset's times as the Sun leaves and nears the horizon, on backgrounds where the text is at its floor already | 4.2 to 4.4:1 ("sky … set 17:40 4.4:1") |
| The ring's name is written in the *capsule's* accent, but stands on the background (the ring has no capsule) | The Countdown ring on a background between dark and pale, on see-through dark or glass, with most accents | down to 2.1:1 |
| The middle of a gradient of one's own: a gradient is drawn channel by channel, and its middle can be darker than both ends (green to magenta passes through grey); only the ends and a perceptual middle were looked at | Dark text chosen for two pale ends, over the darker middle | down to 1.6:1 |
| The wallpaper's colours ("Wallpaper colours") are always drawn solid, but the text was chosen as if the opacity left from another background had made them see-through | A light wallpaper widget with a low opacity saved: white text (which reads on the wallpaper behind) on its own near-white | 1.1 to 1.2:1 (unreadable) |
| The foot of the wallpaper's colours, a little darker than their top | The quietest texts at the foot of a light wallpaper widget (past prayers, the Date's occasion) | 4.4:1 |
| A see-through background as it is really laid over what is behind it (each channel rounded): the rule's own sum cut each channel short, a level darker | Quieter texts at their least strength over see-through colours of one's own | 4.49:1 |
| The morning's sky as drawn (rosier than the evening's, which alone was looked at) | none found below the floor; added for truth | |
| A gradient is drawn dithered (a level more or less at each pixel) | A gradient of one's own on which the dark ink reads only just (4.52:1) between its ends | 4.4 to 4.49:1 |

**Fix** (`WidgetLooks.kt`, `WidgetDesigns.kt`, `WidgetBack.kt`, `WidgetOffer.kt`). In two stages, so that a widget
whose texts read keeps its colours:

1. The colours are chosen exactly as 0.32 chose them (`WidgetLooks.choose`: its rule, to the letter).
2. Each of them is then held against the widget as it is really drawn (`real`, `onto`): the background also where it
   was not looked at (seven places along a gradient as Android draws it, the foot of the wallpaper's colours, the
   morning's sky, a see-through background as it is laid over what is behind it), and what stands on it (the capsule).
   A colour that reads there stays as it was. One that does not is made right for the real ground: a quieter text as
   strong as it needs; an accent that does not read gives way to the text's colour; where the text's own colour does
   not read, all the colours are chosen again for the real ground, and a see-through background on which neither white
   nor the dark ink then reads is made more solid, 5 % at a time, as 0.32 already does for the places it looks at.
   A gradient on which the text would read only just (under 4.56:1) at a place between its ends is darkened for white
   text, as 0.32 darkens a middle tone (`needsDarkening`).

How a see-through background meets what is behind it depends on who draws it: rounded to the nearest level, or, as
the tests' renderer does (Skia's software on this kind of machine: (v + 255) / 256), a level brighter at times. Both
are looked at (`laid`), so a text reads on either. The one case this decided (light grey text on see-through black)
comes to 4.54:1 with the nearest level and measured 4.49:1 in the tests. (Which of the two a phone's own graphics
give was not measured: no phone here.) The brighter rounding is held at the floor itself (4.5:1), without the margin
the other grounds get, and only for the text's colour and the quieter texts. With the margin (as first written), 1002
see-through widgets whose every text read changed for nothing (905 of them a red, a grey and three gradients of one's
own at 60 % opacity, every variant of each) to fix the one case above; held at the floor, 556 of them still change: the three
gradients at 60 %, whose quieter texts become a step (2 % of their strength) stronger, as their places between the
ends, laid a level brighter, would put them at 4.49:1. Leaving the brighter rounding out altogether changes none of
them, but then the case above fails the test (4.49:1), so it stays.

And where something stands between the background and a text:

- `inkOnCapsule`: the text's own colour on the marked prayer's capsule, or white or the dark ink where it does not read
  there (the marked time, and the marked name where the accent does not read either);
- `markOnBack`: the ring's name in the capsule's accent only where that reads on the background too, else the ink;
- an outlined marked prayer whose large text reaches the outline's stroke: its colour judged with the stroke under it;
- the sky's arc: sunrise's and sunset's times (and the dates between them) are as strong as they need to be over the
  glow where they stand (`strengthUnder`), and where even the text's own colour would not read over it (a background
  where it is at its floor already) the glow gives way, a tenth at a time (`glowK`);
- the wallpaper's colours are judged as the solid colours they are; the editor no longer offers the opacity slider for
  that background (it changed nothing of it: 0.32's rule, "every option works, or is not offered").

**Tests.** `WidgetContrastTest` (new) so that it cannot hide again: the dimensions that decide a colour, exhaustively,
on the layouts that draw each kind of text (36 backgrounds: the sky at every light, glass, dark, light, as the phone is
and the wallpaper's colours by day and by night, none, 14 colours and 9 gradients of one's own × opacity 100/60/20 × 10
text colours × 8 accents × the three highlights × past prayers; the sky's arc at four places of the Sun), 21 426
widgets; and 4 000 random mixes of every option (40 seeds × 100, colours from the whole cube, every layout at
several sizes, day and night), against the gallery's 60. About seven minutes. `WidgetChecks` holds the one definition
of the floor for both tests (the gallery's own, moved there unchanged).

Result (the last run, on `release/033` merged in): **21 426 swept and 4 000 random widgets, none under the floor**
(before the fix, on 0.32's rule, the same sweep found 2 665 of these 25 426 under it). Each widget's picture (its pixels
under the texts and every text's words, place, size and colour) was compared with the one 0.32's rule draws:

| | widgets |
|---|---|
| the same picture | 21 861 |
| changed, and under the floor before | 2 665 |
| changed, though every text read before | 900 (3.5 %; see "For the lead") |
| under the floor now | 0 |

### A3. Bug hunt and cost of the widgets' drawing

Bugs found and fixed:

1. **The wallpaper-colours widget with a low opacity saved: white on white** (A2 above; `WidgetContrastTest`).
2. **A widget whose pictures exceed what Android allows was refused whole, silently.** Android refuses an update whose
   pictures together take more than a screen and a half of pixels (AppWidgetService, 6 bytes for each pixel of the
   screen) and only logs it: the widget stops changing. On Android 12 and later a widget is handed a layout for each
   size the home screen may show it at, and each again a little shorter (Samsung's 4×1). On a 1233×2673 px phone
   Android allows 19.3 MB; a sky widget stretched over most of the screen (380×700 dp, and 684×420 dp turned on its
   side) has backgrounds of 9.6 and 10.3 MB alone: refused. A home screen that reports more than two sizes (a folding
   phone) passes it sooner: sixteen large sizes would have taken about 46 MB. Fix
   (`Widgets.viewsFor`): the sizes are added in the home screen's order while they fit in three quarters of what Android
   allows (the first always is), and two sizes with the same layout and scale share their pictures
   (`WidgetRender.Composed`: the home screen holds them once). Test: `WidgetCostTest`.
3. **A home screen that reports a list of sizes with nothing of use in it** (all noughts) left the widget with no size at
   all: it was never built again (the error was swallowed). Now the sizes it reports otherwise are used
   (`Widgets.sizesDp`). Test: `WidgetsHandOverTest`.
4. **A screen reader said the next prayer's countdown for the Date widget** (which does not show it), and **nothing at
   all for the invitation "Open Minhad to choose your place"** (it is a picture). Now the Date widget says its date
   ("Wednesday, 24 Jumada al-Ula 1448, 4 November 2026"), and the invitation says its words (`WidgetRender.describe`,
   `message`). Test: `WidgetsHandOverTest`.
5. **The invitation "Open Minhad to choose your place" was cut at both ends** where it is too long for one line at
   10 dp (a 2×1 widget in English, every prayer widget at its smallest size): it was written at 10 dp all the same and
   the widget's edges cut it. Now it is written in two lines, or three, split so that the longest is as short as can
   be (`WidgetRender.message`); where one line fits, nothing changes. Test: `WidgetHardCasesTest` (the three prayer
   kinds at eight sizes in both languages: every line inside the widget, 10 dp or more).
6. **The editor wrote to the disk on the main thread at every step of a slider** (`WidgetOptionsStore.save` used
   `commit`, which waits for the disk, dozens of times a second while a slider is dragged). Now `apply`: kept in memory
   at once and written behind; every reader is in the same process and reads what was just kept. `WidgetOptionsTest`
   and `WidgetEveryOptionTest` pass unchanged.

Optimisations (no visible change):

1. **The same views are not handed to the home screen twice** (`Widgets.push`, `Fingerprint`). Each widget's views get
   a fingerprint of everything they hold: every picture's pixels and place, the countdown's picture, wheel and sizes,
   where a tap leads, what a screen reader says (two checksums, 64 bits). An update whose fingerprint is the one last
   handed over is not handed over: the Date widget beside a countdown (each minute until 0.32), every other widget when
   one widget's options change in the editor, an update asked for twice. What the system itself asks for (its own
   update, a new size, a restore) is always handed over, and so is one that could not be handed over before. Why
   invisible: the home screen keeps the very views an update would have given it; `WidgetsHandOverTest` draws the kept
   widget beside a fresh update's, pixel for pixel, through three minutes, an option change, a tap change and midnight.
   Saved: for each widget kept, the hand-over to the system and the home screen's own work of taking the pictures and
   inflating the views (the larger part of an update), each minute.
2. **Android's half-hourly update with the screen off builds nothing** (`Widgets.restingOff`). The widgets declare
   `updatePeriodMillis` = 30 minutes; Android delivers that update with an alarm that *wakes a sleeping phone*, and until
   0.32 it built every widget at every size, all night, though the screen-off rule of the first helper covered only the
   app's own minute updates. Now, in a process that has already handed the widgets their pictures, the update is left
   for the screen coming on (and the app's own non-waking alarm is armed, in case it was not). A process just started
   builds as before. (The wake itself remains: see "For the lead and the owner".)
3. **Two sizes of one widget with the same layout and scale are composed once** (`WidgetRender.Composed`): a wide
   widget and "the same a little shorter" share one composition and its pictures. Pixel for pixel the same (a
   composition depends on the widget's size only through its layout and scale: `WidgetDesigns` reads the layout's
   base size and never the widget's own; shared only where the scale is the same to the last bit).
4. **A background of one colour is an 8×8 picture** (dark, light, as the phone is, a colour of one's own;
   `WidgetBack.draw`), stretched by the home screen: the same colour at every pixel, a few hundred bytes instead of up
   to a megabyte for each size of a large widget. (The gallery's pictures are the same to the last pixel: below.)

Measurements (`WidgetCostTest`, a 1233×2673 px screen at density 3, sky background with both dates, each layout
with a portrait and a landscape size as launchers report, each also a little shorter; `build/widgets033/cost.txt`):

| | pictures handed over | of the 19.3 MB Android allows |
|---|---|---|
| each layout at its own size (2×1 to 4×4) | 0.6 MB (Date 2×1) to 9.0 MB (Today, full) | 3 to 47 % |
| filling the screen's width at its own shape | 1.6 to 13.0 MB (the ring at 380×380 dp) | 8 to 68 % |
| stretched to 380×700 dp | 5.9 to 14.3 MB | 30 to 74 %, one size left out in 5 of the 16 layouts |
| sixteen large sizes asked for at once | 11.6 MB, 12 sizes left out | 60 % (refused whole until 0.32) |

Building one widget's update (all its sizes) took 13 to 118 ms here, in a JVM drawing in software: good for comparing
one layout with another, not a phone's time. A widget built twice gives the same fingerprint, in every layout (so an
unchanged widget is never handed over again).

Looked at and found fine (by reading, and by the tests named):

- Every kind × layout × size, English and Arabic, both digit sets, 12 and 24 hours, Samsung's shorter 4×1:
  `WidgetGalleryTest`, `WidgetScaleTest` (unchanged, pass).
- The editor (`WidgetConfigActivity`): each change is saved at once and the home screen updated, so nothing is lost on
  rotation (the page reads the saved options again) or on Back; a cancelled creation cannot leave a ghost widget (the
  result is OK from the start, the widget's defaults are good); editing a placed widget and editing the defaults go
  through the same page. Its preview is the home screen's own views.
- No place chosen: the prayer widgets show the invitation; the Date widget needs no place.
- Days without some of the times (polar): a missing time is written "—", is left out of "the prayers after it", and
  the sky's arc draws its path without a Sun.
- `WidgetHardCasesTest` (new; 1 472 widgets built, each text inside the widget and inside its own picture, none
  over another, none under 11 dp, the countdown and the marked time 12): the invitation before a place is chosen;
  Tromsø at midsummer (only Dhuhr and Asr have a time) and in the polar night (no sunrise, no Maghrib), every layout
  in both languages; a place with a very long name in both languages (73 letters in English), at the phone's font sizes 0.85, 1, 1.3 and 2,
  Arabic-Indic digits and 24 hours, on a Friday in Ramadan before noon (every widget counts to Jumu'ah) and at
  midnight itself, every layout at its own size and half as large again. One pair of boxes met by measurement only
  (the Date banner's "العشر الأواخر" over "بعد ١٦ يومًا" at the smallest font): its picture was looked at, the letters
  do not touch.
- Midnight (the listed day, the date, the update armed for it): `WidgetsChangeTest`, `WidgetsHandOverTest`.
- Friday: every widget names Dhuhr Jumu'ah (`WidgetEveryOptionTest`).
- The widget picker's previews are fixed pictures. Since 25 December 2026 there is a set for each of the eleven languages
  (`res/drawable-nodpi`, `res/drawable-<language>-nodpi`), drawn by `WidgetPickerPicturesTest` for the city of Dubai and
  never a finer place; the test says when one is out of date. To make them again: run it, then `tools/widget/previews.py`.

## B. The alarms and the Adhan: a second pass, with tests that try to break them

The first pass read the code and found it fine. This pass did not take its word: it built a simulated phone
(`alerts/src/test/.../SimPhone.kt`) and walked the real scheduler, receiver, dispatcher, service and player through
what a phone does to them. To make that possible the alarms read the clock in one place (`AlertClock`, the phone's
clock in the app; a test steps its own): no behaviour changes.

Defects found and fixed (each with its test; the tests of 1, 2, 3 and 5 were also run against the code as it was,
with only the clock's seam added, and failed there: "London's Dhuhr armed for tomorrow", the user's alarm replaced by
tomorrow's, "expected Time for Maghrib but was 20 minutes after Maghrib", and 439 Adhans started for 301 prayers):

1. **After travelling west, the prayers already called that day were silent at the place arrived at.** A prayer of a
   day counted as "dealt with" by its date alone (0.22, so the same Adhan is never called twice). After Dubai's Dhuhr,
   London's Dhuhr of the same date, four hours later, was never called (nor Asr, if Dubai's had come in flight), though
   the home screen counted down to it. Fix (`AlertStore`): the mark keeps the prayer's time; a prayer counts as dealt
   with while its time is that one or within 30 minutes of it (an alarm a little early, the clock put back, the user's
   minutes nudged); a time more than that later is another prayer time and is called. Marks written by 0.22 to 0.32
   (no time) count as before. Test: `AlarmAdversityTest.arrivingFurtherWestThePrayersOfThePlaceAreCalled` (Dubai to
   London the same day; Tokyo to Dubai back across midnight; and east again: nothing twice).
2. **One of the user's alarms, due and not yet delivered, was replaced by the next day's ring.** Anything that re-armed
   the alarms in that moment (the app opened, a setting saved, a prayer's own alarm, a restart of the phone a few
   minutes after the alarm's time) planned "the next ring after now": today's was gone and never rang. The moment is
   milliseconds with alarm-clock alarms, and minutes where Android may only set inexact ones. (The prayers' own alarms
   have been kept through it since 0.22.) Fix (`AlertScheduler.keepDue`, `AlertStore.armedAlarms`/`claimAlarm`): what
   is armed is remembered; one whose time has come within ten minutes and is not delivered keeps its ring (armed at its
   own time, so Android delivers it at once, and it rings up to ten minutes late, as before); a ring is claimed as it
   is delivered, so the same ring delivered twice rings once. Test:
   `AlarmAdversityTest.aUsersAlarmDueAndNotYetDeliveredIsNotReplacedByTomorrows`.
3. **An alarm due in the same minute as a prayer could cut the Adhan short.** "An Adhan sounding now is never cut short
   by an alarm" was decided by the dispatcher before the Adhan had begun; with both due at once the alarm reached the
   service second and replaced the Adhan a moment after it began (an alarm "80 minutes after Maghrib" on the days Isha
   is 80 minutes after it). Fix (`AdhanService`): the service, where the order is known, keeps the Adhan and posts the
   alarm as a notification. Test: `AdhanAdversityTest.theNextAlertWhileAnAdhanPlays`.
4. **An Adhan that the next alert replaced stayed in the history as "Started playing; Android closed Minhad before the
   end could be recorded".** Now it is closed as what was heard of it ("Played for …"; `AdhanService`,
   `AlertPlayer.playedMs`). Same test.
5. **Two deliveries of one prayer alarm at the same moment could each start the Adhan** (each found the prayer "not
   dealt with yet" before the other had marked it; possible when a re-arming puts a due alarm back just as Android
   delivers it). Fix (`AlertReceiver.handle`): one prayer alarm is looked at and marked at a time. Test:
   `AlarmAdversityTest.anAlarmDeliveredTwiceOrTwiceAtOnceCallsOnce` (300 prayers each delivered twice at once).
   On the code as it was, 138 of the 300 double deliveries started the Adhan twice.
6. **Snooze pressed in the moment an Adhan took a ringing alarm's place ended the Adhan.** The service's "snooze"
   ended whatever was sounding, also something that cannot be snoozed: the Adhan stopped with no notification left and
   "started" for good in the history. Now it snoozes only an alarm that can be snoozed, and otherwise ends nothing but
   an empty service (`AdhanService`). Test: `AdhanAdversityTest.theNextAlertWhileAnAdhanPlays`.

An optimisation: `AlertPlanner.reminders` and `afterReminders` no longer work out ten days of prayer times when no
prayer has a reminder (the usual case since 0.17 made reminders alarms on the phone): the same (empty) answer, a third of
each re-arming's work on the watch, where days are calculated. `AlertPlannerTest` passes unchanged.

The rules as they are (written down because the question was asked; none changed):

- **A prayer alarm delivered late**: up to 10 minutes late the Adhan is still called; later, up to 3 hours, a quiet
  notice only ("This alert could not sound on time … The time began at …") and "late" in the history; later still,
  nothing. So an Adhan 20 minutes late (Doze with inexact alarms, a phone switched on again) is **not** played: that is
  the intended rule (`AlertPlanner.MAX_LATENESS`, `LATE_LIMIT`), and it holds in every path tried (a restart, the clock
  set forward, an inexact alarm). One of the user's alarms more than 10 minutes late does not ring and leaves no notice.
- A prayer of a day is called once: not when its alarm is delivered again, nor when the clock is put back.
- Silent, vibrate and Do Not Disturb, with each choice (all 30 combinations, `build/silent_modes.txt`): by default the
  Adhan plays as an alarm clock does whatever the ringer says, and only a Do Not Disturb that blocks alarms silences it
  (with a notification that says so); with "stay quiet when my phone is silent" any Do Not Disturb, vibrate or silent
  makes it a silent notification (one vibration on vibrate, if the prayer vibrates). The user's alarms never follow the
  ringer.
- The rise in volume is the player's own gain: the phone's alarm volume is never changed, so there is nothing to
  restore if the service is ended in the middle of it.
- Another app's sound does not end the Adhan; a call ringing or in progress ends it within a second, its notification
  stays, and the history says why.

Looked at with tests and found sound: restarts (also before the first unlock, and an app update); the clock set forward
across a prayer (late rule) and back (not twice); a prayer exactly at midnight and two prayers in the same minute; the
exact-alarm permission taken away while alarms are armed (Android cancels them and tells nobody: nothing rings until
Minhad runs again, then inexact alarms, then alarm clocks again when it is allowed); notifications turned off while
alarms are armed (nothing sounds, the history says why, nothing is called late afterwards); the storage full when the
history is written (the Adhan is called all the same; the history goes on when there is room); a snoozed alarm across a
restart; a missing, deleted or unknown recording (the fallback chain down to Android's own backup Adhan); the days the
clocks change (London and New York, inside the year below).

**A year of days at six places** (`AlarmYearWalkTest`: 1 January 2027 to 3 January 2028, every alarm the real
scheduler arms delivered at its time to the real receiver, the alarms armed again after each as the app does; the
five prayers and sunrise set to sound, and three of the user's alarms: 30 minutes before Fajr every day, 10 minutes
after Isha on Fridays, and a whole day before Dhuhr, which on many days falls in the very minute of the day before's
Dhuhr):

| Place | Prayer alerts rung once at their minute | User's alarms | Days without a time |
|---|---|---|---|
| Dubai, Makkah, London, Singapore, New York | 2202 of 2202 each | 787 of 787 each | none |
| Tromsø | 1822 of 1822 | 707 of 707 | Fajr and Isha 70, sunrise and Maghrib 119, Asr 2: nothing rings for a time that does not exist, and nothing is left armed for it |

Nothing rang twice, nothing rang at another minute, nothing was left over.

## Tests run (Robolectric and unit tests, this machine)

The last run, on this branch with `release/033` merged in (30 November 2026), every test passed:

| Where | Tests | Result |
|---|---|---|
| `:alerts` (all 18 classes, among them `AlarmAdversityTest` 11, `AdhanAdversityTest` 5, `AlarmYearWalkTest` 1, and the other helpers' `AudioOutputsTest`, `PreviewYieldsTest`) | 47 | passed |
| `:core:prayer` `AlertPlannerTest`, `Alerts027Test`, `PrayerAlarmTest` | 36 | passed |
| `:wear` unit tests compiled against the changed `alerts` | | compiled |
| `:app` every `Widget*` class (`WidgetContrastTest`, `WidgetCostTest`, `WidgetEveryOptionTest`, `WidgetGalleryTest`, `WidgetHardCasesTest`, `WidgetOptionsTest` 7, `WidgetPreviewDrawTest`, `WidgetScaleTest`, `WidgetsChangeTest`, `WidgetsHandOverTest`, `WidgetsSleepTest`, `WidgetsTest`), `WidgetSettingsDesignTest`, `ui.adhan.*` (`AlarmDoubleSaveTest`, `DayLettersContrastTest`, `EveryPrayerTest` 5, `SoundPickerModelTest` 6) | 32 | passed |

The alerts' and planner's tests ran with the colours' last change not yet made (it touches only `WidgetLooks`); the
app's ran after it. Not run here: the rest of the app's tests (the other helpers' areas; GitHub runs them all on
the lead's merge) and the release builds.

## Not tested (honestly)

No phone or emulator in this session. In particular:

- Samsung's One UI launcher and any real home screen: how it takes a widget's update, the sizes it reports, whether it
  ever comes near Android's limit on a widget's pictures, how it draws an 8×8 background stretched (an ordinary
  `fitXY` picture; software renders are identical to before).
- Android's own behaviour that the simulated phone only imitates: Doze and the batching of inexact alarms, Android
  cancelling alarms when "Alarms & reminders" is turned off, the refusal to start the Adhan's service from an inexact
  alarm in the background (the backup Adhan then: `BackupChannelTest` covers the channel, not the refusal), Direct Boot
  on a real restart, the alarm-clock icon.
- Sound: Robolectric's MediaPlayer plays nothing. Headphones and Bluetooth are not simulated at all (an alarm's sound
  goes to the speaker and the headset by Android's own routing; Minhad does nothing of its own there); nor is the
  loudness of the rise, nor audio focus as Android 17 withdraws it.
- Android ending Minhad's whole process during an Adhan: the service's end is tested, the process's is not (the
  prayer's notification goes with the process, and the history keeps "started", as it says).
- TalkBack itself (what is said was checked, not how it is spoken).

## For the lead and the owner

- **A layout shown much smaller than it was designed gives the dates the room and takes it from the rest** (0.32's
  design, not changed: what gives way to what is a design decision, and any change is visible). Measured at each
  layout's smallest legible scale (`WidgetHardCasesTest`, `build/widgets033/hard.txt`): Next and Sky in the *square*
  layout at half size (measured at 89×89 dp; a 2×1 widget of 116×89 dp with the square layout chosen by hand is
  drawn the same) with **both** dates on: the countdown is 5 to 7 dp, and 1.3 dp at the phone's larger font sizes, where the dates grow and the countdown gets
  what is left; Next and Sky *banner* at 233×55 dp with both dates: the prayer's time 8.3 dp. Without the dates both
  are 11 dp or more. A layout chosen by the size (the default) does not come to this. Two smaller ones: the Today row
  at 310×73 dp on a Friday writes its names at 10.4 dp (Jumu'ah is a longer word than Dhuhr), and the Date square at
  165×165 dp writes the occasion at 10.4 dp. A possible rule: the dates give way (one, then none, and the editor says
  so as it already does when both do not fit) before the countdown goes under 12 dp.
- **The widgets wake the phone every half hour.** `res/xml/widget_*_info.xml` set `updatePeriodMillis="1800000"`;
  Android runs it with a waking alarm for each kind of widget placed (its documentation: "the device will wake up in
  order to perform the update"), about 48 times a day, more than all the prayer alarms. The first helper's table of
  wake-ups does not list it. Minhad keeps its widgets up to date by itself with non-waking alarms; the half-hourly
  update is only a backstop. Setting it to 0 in the six files would end the wake-ups, at the price of the backstop on
  phones whose makers hold back an app's own alarms. Not done here (it cannot be judged without a phone: it needs a
  night's `dumpsys alarm` on the owner's Galaxy with a widget placed, before and after); what is done is that this
  update no longer builds anything while the screen is off.
- (Visible, small) The editor no longer offers the opacity slider for "Wallpaper colours", where it changed nothing.
- (Visible in the history only) An Adhan cut short by the next alert now reads "Played for …" instead of "Android
  closed Minhad …".
- Not changed, for a decision: a user's alarm that comes more than ten minutes late (the phone was off) leaves no
  trace; a quiet "missed alarm" notice, as the prayers have, would be a new behaviour.
- Not changed: a widget whose background follows the phone (dark or light, the wallpaper's colours) follows a change
  of theme or wallpaper within a quarter of an hour, not at once.
- Dead code seen (not removed; the release build strips it): `WidgetSky.picture` and `WidgetArt` (0.9 to 0.23's
  drawing) are used by no widget; one test still calls `WidgetArt.ring`.
- `WatchConfig` keeps 8 days (`DAYS_KEPT`), but `events(now, 8)` asks for 10: where days are calculated (not from the
  phone's weeks) each call works all ten out again. On the phone the weeks are a table, so it costs nothing there;
  since the core helper's day cache (merged into `release/033`) the watch mostly finds them made too.
- The colours' fix also changes some widgets whose every text already read in the sweep (900 of the sweep's 25 426): each in a
  class where the same rule had to change for texts that did not read elsewhere (the dark green and red colours of
  one's own at 20 % opacity, whose capsule's words or ring's name met the floor only where the sweep measured them;
  the sky's arc of light-to-dark gradients and glass at sunrise and the golden hour, the Sun's glow; the wallpaper's
  colours by day at their foot; the ring's name on mid tones: 344), and the quieter texts of three gradients of one's
  own at 60 % opacity a step stronger (556; A2, the rounding a level brighter). A colour moves only as far as it needs to read; the
  list is `build/widgets033/pictures1.txt` to `pictures9.txt` (one per part since round 11) against the 0.32 rule's (kept by the lead's helper, not in the repository).
- The editor's files (`WidgetConfigActivity`, `WidgetOffer`, `WidgetSheet`) are touched in two small places (the
  "Row order" choice and the opacity slider for Wallpaper colours removed): design/033-wedit rewrites the editor, so
  its merge should keep both removals.
