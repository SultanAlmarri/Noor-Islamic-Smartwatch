# The ringing screen, redesigned (0.33)

Area: **RING**. Branch `design/033-ring`. The screen shown over the lock screen while the Adhan plays or one of the
user's alarms rings (`app/.../adhan/AdhanAlertActivity.kt`), which the owner asked to be "absolutely professional and
Apple-like and top-notch ... maybe animations or interactive stuff".

Everything said below about how it looks is from software renders (Robolectric, `app/build/design/ring/*.png`) and
everything about how it behaves is from unit tests. **Nothing here has been run on a phone or an emulator**: this
session has neither. What that leaves unproven is listed under "Not tested".

## 1. What was wrong with the old screen

The renders: `app/build/screenshots/92_alarm_ringing_night_en.png`, `93_..._ar.png` (an alarm) and
`app/build/design/adhan/ring_adhan_en.png` (the Adhan), as they were before this branch. Said bluntly, as a senior
designer at Apple would:

1. **Words at the top, a void, buttons at the bottom.** Two fifths of the screen is nothing. The eye has no path: it
   lands on the gold disc (the loudest thing), then has to climb back to find out what is ringing.
2. **The background is a gradient, not a place.** Navy to plum, the same at 4 a.m. and at noon, for Fajr and for
   Maghrib. The whole app lives in the sky of the moment; the one screen that appears at the five most meaningful
   moments of the day does not know what time it is.
3. **Nothing says a sound is playing**, which one, or for how long. A three-minute Adhan and a three-second chime look
   the same, and both screens are perfectly still.
4. **The gold disc is loud and dead.** The largest, brightest object is "Stop": the one touch that, on a wake-up alarm
   before Fajr, costs the user the prayer. It is a plain tap, over the lock screen, in a pocket or under a hand feeling
   for the phone in the dark.
5. **Three actions, no hierarchy that follows from what they cost.** Stop (a filled disc), Snooze (an outline, thinner
   and lower, although it is the forgiving one), "Hide and keep playing" (a line of text). For the Adhan the disc is
   still Stop, as if the Adhan were a nuisance to be silenced.
6. **The time is not in the app's voice.** 64 sp with the AM at half size beside it, heavier than anything else on the
   line. The home screen's large figures are lighter and larger, with small quiet units.
7. **The Adhan's title is the notification's sentence** ("Time for Maghrib" on the phone; the old design render typed
   "Maghrib" by hand, which the app never showed). A lock screen wants the name.
8. **Nothing says Minhad.** Take the small sign away and it is any alarm app's screen.
9. **It ends at a stroke.** When the sound is over the screen vanishes in the middle of a glance; after a short alert
   sound (Sunrise's, three seconds) it flashes up and is gone before it can be read. Stop cuts to the lock screen.
10. **It moves nothing and answers nothing.** No entrance, no feedback under the finger, no haptic on Stop.

Also found while reading the code (kept as it was unless stated): the whole screen was composed again every second
(the clock's state was read at the top of the page); it is now composed only when a minute turns, and then only the
clock's own text.

## 2. The concepts

Three ways the screen could go were drawn as real renders of the same two moments (the Adhan of Fajr a minute in, and
an alarm 25 minutes before Fajr): `app/build/design/ring/concepts_adhan.png` and `concepts_alarm.png` (side by side:
A, B, C; each also alone as `concept_a_edge_*`, `concept_b_ring_*`, `concept_c_player_*`). `RingConceptsDesignTest`
draws them; B and C exist only in that test, so the choice can be seen again.

| | What it is | For it | Against it |
| --- | --- | --- | --- |
| **A. The Earth's edge** | Minhad's own mark come alive: the Earth's edge under the sky of that very moment; the words on the sky, the controls on the Earth; the sound as the light over the edge and a line of gold running out along it. Stop is slid. | It could belong to no other app (it is the app's icon and its welcome). The hour is the picture, so Fajr, Dhuhr and Maghrib are three different screens without one extra word. The fewest parts. Dark where the hands are at every hour. | The line along the edge is a less literal measure than a bar (so the time left is also written). At night the picture is quiet (so: stars, the first light of dawn, and for an alarm rings of light that leave the edge in its beat). |
| **B. The ring** | A ring in the middle of the page that fills as the sound plays, the prayer's name inside it, two plain buttons under it. | The measure is unmistakable. It fills the middle. | It is every timer and every fitness app. The page is a gradient again, not a place. The eye is given a gauge to read, at the one moment that is not about gauges. Stop is again the loud gold button, one touch from silencing a wake-up alarm. |
| **C. The player** | The sky over dunes, the clock as on a lock screen, and what sounds on a card as a music player shows a song: name, bar, times, a stop button. | Familiar; the measure is plain; the clock is where a lock screen's is. | It makes the Adhan a track: a bar with times invites dragging and pausing, which an alert never does. Three layers of furniture (card, pill, line). The dunes are a scenery the user may not have chosen, and drawn without the app's baked pictures they are a cartoon of the home screen. |

**Chosen: A.** B and C are well-made versions of screens that already exist elsewhere; A is the only one that starts
from what Minhad is ("the sky is the clock") and from its own mark. It also answers the old screen's emptiness without
adding an object to look at: the middle of the screen is no longer a void because it is the sky, and the light of the
hour is in it.

## 3. The design, part by part

- **The picture** (`adhan/RingSky.kt`): the sky in the app's own colours for the Sun's height at the user's place at
  that minute (`Sky.colors`, through `rememberSun`, the same reading the pages' backdrop uses), from the top of the
  screen to the Earth's edge; stars by night; the light over the edge (strongest at twilight; from the hour of Fajr the
  morning's edge has a little first light, which the evening's has not); the Sun's own disc while it is low over the
  edge (sunrise, Maghrib); the Earth, dark, under a lit rim. Eleven fills and no picture files: nothing to read from
  storage, nothing to compile on the GPU, nothing that can fail. Never mirrored. Nature only.
- **The words**: a small sign (the prayer's own sign of the sky; an alarm clock for an alarm, so the two are never
  taken for each other, as since 0.17); **what sounds leads** (second pass, section 7): the prayer's name, 60 sp
  Medium, Kufi 56 sp in Arabic as on the home screen, with the time now under it in the home screen's light figures
  (44 sp, tabular, the AM/PM small and regular); an alarm's name, 32 sp SemiBold set in balanced lines ("25 minutes /
  before Fajr", never "25 minutes before / Fajr"), with its time larger under it (64 sp: the time is what an alarm is
  for); one quiet line. The sizes live in one place (`RingType.Chosen`). They stand a little above the middle of the
  sky under the status bar and never lower than 0.72 of the way down it, which is as far as their contrast is
  measured; where they would reach lower (a small phone at the largest text, a small phone lying down) the block is
  drawn smaller as a whole, down to two thirds, as iOS shrinks a label that must fit; nothing is cut. On a phone
  lying down the name and the time stand on one line (baselines aligned), the quiet line under them.
  - A prayer's alert shows the prayer's **name**, not the notification's sentence ("Time for Fajr" is what a screen
    reader says). Friday's Dhuhr is "Jumu’ah". Sunrise keeps the alert's own words: "Sunrise", and under the clock
    "Fajr time has ended" (the alert's existing text, nothing new).
  - Under the clock the Adhan shows the place only while the clock still shows the prayer's own minute (the two would
    say the same time twice, which the 0.25 review removed); once the clock has moved on, the prayer's time joins it
    ("5:12 AM · Dubai"), and it is there in the ended state.
- **The sound, seen**: the light over the edge breathes (4.8 s a breath for the Adhan; an alarm's is its vibration's
  beat, 1.3 s, with two rings of gold leaving the edge and fading as they rise); with "Start softly" the light
  starts low and rises with the player's own curve; a line of gold on the edge grows from its middle to both sides
  as the sound goes on (so it has no direction to mirror); under it three small bars that move, the recording's name
  from the library or the user's own sounds, and the time left as the app writes countdowns ("Makkah · −2:41").
  With "Stop after", the end is the limit's. An alarm rings over and over, so it has no line and no time left.
- **The hands**:
  - *An alarm*: **Snooze** is the large gold target (64 dp high, full width): touched by mistake, the alarm rings
    again in ten minutes. **Stop is slid**: a knob drawn along a track of glass to its far end (let go before 68% of
    the way and it springs back; a quick flick past 30% counts). This is how a locked iPhone is answered and switched
    off, for the same reason: over the lock screen a touch is not always meant, and here a touch that is not meant
    would cost Fajr. An alarm without Snooze has the slide alone.
  - *The Adhan*: nothing needs doing for it to play to its end, so nothing is the primary action. **Stop is slid**
    (the same control, so the hand learns one gesture); **Hide and keep playing** is a quiet line under it.
  - "Hide and keep playing" is **not shown for an alarm** any more (it was the third of three actions there, and an
    alarm hidden but still ringing is not something anyone means to do). Back still does exactly that, as before. If
    the owner wants the line back for alarms it is one condition in `RingScreen.kt` (`if (!ui.alarm) HideButton`).
  - A touch anywhere on the track makes the knob start and spring back, with a tick: it teaches the gesture. A light
    runs through "Slide to stop" towards where the knob is to go, every 3.4 s. In Arabic the knob starts at the right.
  - A screen reader, Switch Access or Voice Access get plain buttons: "Stop" (the track's own click action), the
    Snooze, Hide, Done.
  - Haptics: a tick on taking the knob and on a touch; the phone's long-press buzz when Stop is committed; a tick on
    Snooze, Hide and Done (the app's `withTick`).
- **How it comes and goes**: the sky comes up out of the window's own dark (no flash at 4 a.m.), then the words rise
  14 dp into place one after the other, then the controls: one critically damped spring, about 0.7 s in all. Stop,
  Hide and Done dissolve the page (0.24 s) while the light settles, and the window then fades to what is behind it.
  Snooze says "Snoozed until 4:57 AM" on the Earth for 1.8 s first.
- **When the sound has played to its end** the screen used to vanish. Now the controls give way to one glass button,
  **Done**, the line of gold stands whole, the light is still, and the screen no longer holds the phone awake: it
  closes with the screen's own timeout, after half a minute at most, or with Done. A sound that is *stopped* (the
  notification's Stop, a call coming in, an alarm that rang its ten minutes unanswered) still closes the screen, as
  before. How the two are told apart: `RingState.endedByItself`.
- **Cost**: nothing on the page is composed again as time passes except the clock's text (once a minute) and the time
  left (once a second); everything that moves is a layer's alpha, scale or offset, read while drawing, at most 30
  times a second, and only while the activity is started (screen on and in sight). With "Remove animations" nothing
  moves by itself: no breathing, no rings, no light through the words, entrances and exits are immediate; the knob
  still follows the finger and the line of gold still grows (it is information).

## 4. Every state and its render

All in `app/build/design/ring/` (written by `RingDesignTest`; a fake status bar's clock and gesture bar are drawn over
the stills by the test, and the screen is given a phone's insets for them, 32 dp over and 24 dp under, 24 and 20 lying
down, as a phone gives them: Robolectric has none). 360 x 800 dp unless said. `_en` English, `_ar` Arabic.

| State | Files |
| --- | --- |
| What leads, three sizes side by side (the first pass's, the chosen, a larger name) | `type_adhan_en`, `type_adhan_ar`, `type_alarm_en`, `type_alarm_ar` |
| An alarm, 25 minutes before Fajr, deep night | `alarm_fajr_en`, `alarm_fajr_ar` |
| The Adhan of Fajr (first light on the edge), a minute in | `adhan_fajr_en`, `adhan_fajr_ar` |
| Sunrise's alert (an alert sound; "Fajr time has ended") | `shuruq_en`, `shuruq_ar` |
| Dhuhr at noon (the bright sky, white text) | `adhan_dhuhr_en`, `adhan_dhuhr_ar` |
| Asr | `adhan_asr_en` |
| Maghrib (the Sun on the edge) | `adhan_maghrib_en`, `adhan_maghrib_ar` |
| Isha | `adhan_isha_en`, `adhan_isha_ar` |
| Friday's Dhuhr: Jumu’ah | `jumuah_en` |
| The clock has moved on from the prayer's minute (its time joins the place) | `adhan_maghrib_clock_moved_on_en` |
| Before the player has said where it is, or a sound without a name (no line under the edge yet) | `adhan_before_the_sound_en` |
| An alarm without Snooze (the slide alone) | `alarm_no_snooze_en` |
| An alarm with a name of the user's | `alarm_named_en` |
| An alarm by day (10 minutes after Dhuhr) | `alarm_by_day_en` |
| 24 hours | `adhan_isha_24h_en`, `alarm_fajr_ar_indic_24h` |
| Arabic-Indic digits | `adhan_fajr_ar_indic`, `alarm_fajr_ar_indic` |
| The sound played to its end: Done | `ended_fajr_en`, `ended_fajr_ar`, and `<size>_ended_en` |
| Snoozed | `snoozed_en`, `snoozed_ar` |
| Text at 85%, 130%, 200% | `alarm_text_085_en` … `alarm_text_200_en`, `adhan_text_085_en` … `adhan_text_200_en`, `adhan_text_*_ar` |
| A small phone, 320 x 568 | `small_alarm_*`, `small_adhan_*`, `small_ended_en`, and at 200%: `small_alarm_text_200_en`, `small_adhan_text_200_en` |
| A tall phone, 412 x 915 | `tall_alarm_*`, `tall_adhan_*`, `tall_ended_en` |
| A foldable's inner screen, 673 x 841 | `fold_alarm_*`, `fold_adhan_*`, `fold_ended_en` |
| A phone lying down, 800 x 360 and 568 x 320 | `landscape_alarm_*`, `landscape_adhan_*`, `landscape_ended_en`, `landscape_*_text_200_en`, `landscape_small_*` |
| The sky at fourteen heights of the Sun, night to night | `sky_through_the_day` (one row), `sky_00_…` to `sky_13_…` |
| "Start softly": the light at 5%, 30%, 65%, 100% of the sound | `motion_start_softly`, `motion_soft_*` |
| The knob being drawn: at rest, 30%, 70%, the end | `motion_slide`, `motion_slide_*` |
| The entrance at 0, 120, 240, 400, 600, 900, 1400 ms | `motion_entrance`, `motion_entrance_*` |
| The Adhan's breathing over a breath | `motion_breath`, `motion_breath_*` |
| An alarm's beat: the rings leaving the edge | `motion_alarm_beat`, `motion_alarm_beat_*` |
| Leaving (Stop, Hide, Done): the page dissolving | `motion_leaving`, `motion_leaving_*` |
| The sound's end: the controls giving way to Done | `motion_ending`, `motion_ending_*` |
| With animations off | every still above is drawn with them off: that is what the screen then looks like |
| The concepts | `concepts_adhan`, `concepts_alarm`, `concept_*` |

Also changed to show the new screen: `app/build/screenshots/92_alarm_ringing_night_en.png`, `93_…_ar.png` (the alarm,
now under its own night sky) and two new ones, `105_adhan_ringing_maghrib_en.png`, `106_…_ar.png` (ScreenshotTest now
writes 64 pictures, not 62: CLAUDE.md's count is the lead's to change); `app/build/design/adhan/ring_alarm_*`,
`ring_adhan_*` (`AdhanDesignTest`: real titles and the sky of the moment).

States that are not pictures:
- **A call comes while it rings**: the player ends the sound itself (`AlertPlayer.callWatch`, unchanged); the screen
  sees a sound that was stopped and leaves (`RingStateTest.playedToItsEndItStaysAndStoppedItGoes`), and the call's own
  screen is in front.
- **The phone is in use** when the alert fires: Android shows the heads-up notification with Stop (and Snooze)
  instead of this screen, as before. Nothing of the notification was changed.
- **The Adhan replaces an alarm that is ringing** (the service's rule): the screen turns from the alarm to the Adhan in
  place (a new `nowPlaying`), without closing.
- **Before the first unlock after a restart** the screen is not shown (the notification is), as before.

## 5. What changed outside the screen

**`alerts/` (the other helper's ground; kept to one file, read-only additions):** `AdhanService.kt`
- `Playing` (what the screen is told is sounding) gained fields at its end, all with defaults, so every existing
  caller compiles unchanged: `prayer`, `asset`, `file`, `gradualSeconds`, `maxSeconds`, `loop`, `snoozeMinutes`. They
  are copied from the request at the one place `Playing` was already made.
- `AdhanService.progress`: where the player is (`AlertPlayer.positionMs` / `durationMs`, which already existed for
  the previews), or null. For it the service remembers its own running instance (`live`, set in `onCreate`, cleared
  in `onDestroy`).
- Nothing else: no intent, no timing, no player call, no notification was touched. `alerts/src/test/.../
  RingScreenFeedTest` holds what the screen is fed.
- If `fix/033-widgets` (or anyone) has edited the same lines of `AdhanService.kt`, the merge is: keep their logic,
  add the named arguments to the `Playing(...)` call, the two lines for `live`, and the `progress` getter.

**`app`:** `adhan/AdhanAlertActivity.kt` (the activity and `RingState`), `adhan/RingScreen.kt`, `adhan/RingSky.kt`
(new); three strings in each language (`ring_slide_stop`, `ring_left`, `ring_snoozed_until`); the activity now draws
edge to edge (`enableEdgeToEdge`, as `MainActivity`), so the sky is under the status bar on Android 8 to 14 as on 15.
The window's flags (`setShowWhenLocked`, `setTurnScreenOn`, `FLAG_KEEP_SCREEN_ON` while ringing), the manifest entry
and the full-screen intent are as they were; `FLAG_KEEP_SCREEN_ON` is now cleared once a sound has ended by itself.
`ringingFacts` (the old screen's helper) became `ringUi`.

**Found on the way, not mine to change (visible elsewhere):** IBM Plex Sans Arabic has forms of the digits 4 and 7
with small serifs meant for Arabic text (its `locl` feature), and Android's shaper gives them to any run of text
that holds no Latin letter. So a time that stands alone in its own `Text` ("4:47" on the old ringing screen, an
alarm's time in the alarms' list, a countdown on the home screen) is set with serifed 4s and 7s, while "Fajr 5:12
AM" beside it has plain ones: this is the "serif-looking thin face" of the old screen. On the ringing screen the
plain forms are now asked for in English (`fontFeatureSettings = "tnum, locl=0"`, `RingScreen.kt`, `LatinFigures`).
Doing the same in `Tabular` (`ui/theme/Type.kt`) would put it right everywhere, but it changes pixels on other
screens, which 0.33 forbids: the owner's or the lead's call.

## 6. On an emulator (for the lead)

- **`.github/workflows/device-alerts.yml`** runs `tools/devicetest/alert_e2e.sh`. That script never looks at the
  screen: it arms alarms through the debug hook and reads `dumpsys audio` and the alert history. **Nothing in it
  needs updating** for the new screen, and it does not photograph it.
- **`tools/devicetest/phone_097.sh`** (run by `phone-preview.yml`) photographs the screen (`adhan_full_screen.png`).
  Updated: it now also waits for the test Adhan's end and photographs the ended state
  (`adhan_full_screen_ended.png`). Its `shot` first asks uiautomator for a dump to look for an "isn't responding"
  dialog; on a screen whose picture is alive that dump waits its ten seconds out, so the first picture is now taken
  about 13 s into the 30 s test Adhan (still while it plays).
- **New: `tools/devicetest/ring_screen.sh <debug apk> <out dir>`**: the screen's own test on a device. It rings a
  test Adhan with the screen off, photographs it, checks that a touch on the track does not stop the sound and that
  the knob drawn to the end does (by `dumpsys audio`, as `alert_e2e.sh` reads it), then lets a second one play to its
  end and checks that the screen stays with Done and that Done closes it. It turns the phone's animations off first
  (uiautomator cannot read a screen that never stands still). It looks for the texts `Hide and keep playing`,
  `Done` and the description `Stop`, and swipes from the track's left end to its right (English).
  **It has not been run**: there is no emulator in this session, so its first run is also the test of the script.
- **`device-alerts.yml` now runs it** (second pass; the task asked for the device test to be in that workflow), right
  after `alert_e2e.sh` in the same emulator, as `... ring_screen.sh ... ring-screen-api<image> || true`, and uploads
  `ring-screen-api<image>/` (pictures, `steps.txt` with its PASS/FAIL lines, the uiautomator dumps). It is not a gate
  yet (`|| true`) because it has never run: once a run shows it passing on Android 14 and 15, remove the `|| true`.
  It adds about two minutes to each emulator job; the workflow runs on pushes to `main` that touch the app, so the lead
  may prefer to merge this one line separately.

## 7. The second pass: critique and fixes (30 November 2026, after the usage limit stopped the first)

The first pass was a good base: one idea (the Earth's edge under the sky of the moment), the hands on the Earth, Stop
slid. Looked at again as a demanding designer would, across every state:

**Round 1**
1. *The hierarchy said the opposite of the brief.* The clock (88 sp) was the largest thing on every screen; the
   prayer's name (44 sp) sat over it like a caption, and an alarm's name (22 sp) like a footnote. The task is "the
   prayer's name or the alarm's label as the hero". Three sizes were drawn side by side (`type_*`: the first pass's;
   name 60 / time 44; name 72 / time 34). Chosen: **name 60 sp Medium (Kufi 56 in Arabic), time 44 sp Light** for the
   Adhan: "Fajr" leads, the time is still read at a glance; at 72 the name began to shout and the time became a
   caption. For an alarm: **name 32 sp SemiBold, time 64 sp**: the name leads by place and weight, the time (what an
   alarm is for) stays large. Weight: SemiBold at 60 sp was heavy; Medium with -0.02 em is closer to how Apple sets a
   large title.
2. *An orphan.* At 30 sp "25 minutes before / Fajr" broke with one word alone. The alarm's name is now set as a
   heading with balanced lines (`LineBreak.Heading`): "25 minutes / before Fajr", "Wake the children / for suhoor".
3. *The renders hid the status bar's room.* Robolectric has no window insets, so the words were measured against a
   screen with no status bar, and at 200% on a small phone the title ran under the fake bar's clock. The screen now
   takes its insets as a parameter (`insets`, the system's `safeDrawing` by default) and the renders give it a
   phone's; the words' top inset is applied in the layout itself (so the words can be fitted without moving them
   under the bar).
4. *Large text and small screens pushed the words into the light over the edge* (where their contrast is no longer
   measured): small phone at 200% reached 0.87 of the way down, a small phone lying down 0.96. Two fixes: on a phone
   lying down the name and the time now stand on one line, baselines aligned, with the quiet line under them (the
   column was too tall for 360 dp); and where the words still do not fit above the line (only at the largest text on
   the smallest screens), the block is drawn smaller as a whole, down to two thirds, rather than cut or moved into
   the glow (`RingDesignTest` still fails if any words reach below `TEXT_FLOOR` or leave the screen).
5. *"Hide and keep playing" broke onto two lines* beside the slide on a phone lying down; it is now one line, and the
   slide takes the rest of the row.
6. *A frame of the wrong sky.* Before the settings were read, the screen drew the blue hour without a clock, then
   changed at a stroke to the real hour with its clock. Now the window's own dark (night_900, the theme's window
   background) stays until the settings are read (a few milliseconds), or 0.4 s at most, then the screen comes up
   whole. At 4 a.m. nothing flashes and nothing jumps.
7. *Snoozed said it in words alone*: the line now carries the snooze sign in gold beside "Snoozed until 4:57 AM".

**Round 2** (on the renders of round 1)
8. *The words sat high.* With the smaller block of round 1 the words' middle came to about a third of the screen,
   leaving a hole between the place and the light over the edge. They now stand at 0.46 of the room under the
   status bar (it was 0.42 in round 1), nearer the optical middle of the sky; still never under `TEXT_FLOOR`.
9. *A named alarm's quiet line broke where it filled* ("25 minutes before Fajr · Fajr 5:12 AM" / "Dubai"). With a
   name of its own, an alarm's line about the prayer is now on a line of its own, and the prayer's time and the place
   under it.
10. *On a small phone at 200% the alarm's name broke into three short lines* inside 28 dp margins; the margins are
    20 dp on a short screen.
11. *Lying down, an alarm's name was smaller than everything around it* (20 sp beside a 40 sp time): it is drawn at
    three quarters of its upright size there (24 sp), so it still leads the line.
12. Locked by tests: `RingScreenTest` now also checks that the prayer's name is larger than the time and stands over it,
    and that an alarm's name stands over its time.

**Round 3** (every state again, at full size, and the motion strips)
13. *The ending's middle frame showed two controls at once* (`motion_ending_0100`: "Slide to stop" and "Done" each half
    there, on top of each other). Now they take turns: the slide and Hide are gone by the half-way point and Done
    (or "Snoozed until") begins there, rising the last 6 dp into place. No frame holds both.
14. Looked at and kept: the entrance (sky out of the dark, then the name, the time, the line, the controls); the slide
    (the light filling behind the knob; the knob springs back short of 68%); "Start softly" (the light over the edge
    rises with the sound); Arabic in every size (Kufi name, the knob from the right, the sky not mirrored);
    Arabic-Indic digits and 24 hours; noon's bright sky (white text measured at 4.5:1 down to `TEXT_FLOOR` at every
    height of the Sun by `RingContrastTest`); the alarm by day; the foldable and the tall phone (the controls hold
    440 dp at most, so they do not stretch).

## 8. What was tested (all software: Robolectric on this machine, no device)

Run on 30 November 2026, all passing:
- `:alerts` `RingScreenFeedTest` (1): what the service tells the screen, and that it is gone after the sound.
- `:app` `RingStateTest` (11): when the screen stays (played to its end) and when it goes (stopped elsewhere, a
  call, an alarm nobody answered), "Stop after", a sound too short to catch, an alarm never ending by itself,
  Snooze's minutes, "Start softly" following the player's curve, a new alert after the end, the default sound not
  given the chosen name, the words for each kind of alert.
- `RingScreenTest` (1 method, many checks): a touch, a short pull and a pull off the knob do not stop; the knob
  drawn to the end stops, once; right to left in Arabic; a screen reader's click ("Stop", role Button) stops; an
  alarm has Snooze (64 dp) and no Hide, the Adhan Hide (48 dp) and no Snooze; snoozed and ended screens offer nothing
  that has gone, to touch or to read out; Done closes; the prayer's name is larger than the time and over it, an
  alarm's name over its time; the page is not composed again as time passes (only the clock and the time left are);
  the picture's clock stops when the screen is out of sight.
- `RingContrastTest` (3): words on the sky and controls on the Earth at every Sun height from -90° to 90°, morning
  and evening.
- `RingDesignTest` (1, about 140 pictures with the concepts): fails if any screen shows text of the other language, if any words leave the
  screen, or if the words reach the light over the edge.
- `RingConceptsDesignTest`, `AdhanDesignTest`, `Adhan027DesignTest`, `AlarmsDesignTest`, `ScreenshotTest` (64
  pictures; 92/93 the alarm, 105/106 the Adhan of Maghrib).

## 9. What was not tested (needs an emulator or a phone)

- Anything on a device: how the screen looks over a real lock screen (and a phone maker's), the status bar and
  cutouts as a real phone gives them, the haptics, the spring of the knob under a real finger, 120 Hz, how the
  breathing light looks on an OLED at 4 a.m. `device-alerts.yml` now runs `ring_screen.sh` (section 6) on Android
  14/15/17 emulators: the screen up with the screen off, a touch not stopping, the slide stopping, the ended screen
  staying with Done, Done closing it, with pictures. **It has never run.**
- TalkBack itself: the semantics are tested (labels, roles, the click action, nothing hidden is read), not TalkBack's
  speech or its order on a device.
- The 0.4 s wait for the settings (the window's dark until then): in the activity, not covered by a unit test.
- Frame times: the design keeps the page out of recomposition and moves only layers (tested), but no frame was
  measured; `smooth.yml` does not cover this screen.

## 10. What I would still improve

- The Arabic alarm name uses Plex Sans Arabic SemiBold, not Kufi (Kufi is kept for the prayers' names, as on the
  home screen); a label typed by the user in Kufi could be tried.
- A real device's first look may ask for the words a little lower on very tall phones (20:9 and longer), where the
  sky above them is large.
- The serifed 4 and 7 of IBM Plex Sans Arabic in times that stand alone elsewhere in the app (section 5): the
  lead's or the owner's call, since it changes other screens.

## 11. The review round (1-6 December 2026): the design review's items and the code review's A-D

### The design review (docs/briefs/033_DESIGN_REVIEW.md, section 2)

- **MUST, the ended screen** (`ended_fajr_en/ar`): it now says what has finished, over Done: "Adhan finished · Makkah"
  (an Adhan of the library), "Sound finished · <name>" (anything else), never a place floating alone.
- **MUST, the snoozed screen** (`snoozed_en/ar`): the large time is the time it rings again (4:57), under "Snoozed
  until" in gold with the snooze sign; the time now gives way to it in place (the words do not move). Snooze has gone;
  the slide stays and is now "Stop alarm" (for a screen reader too): drawn to its end it cancels the snooze through the
  service (`AdhanService.cancelSnooze`, handled after the Snooze it follows), as the snoozed note's Dismiss does, and a
  cancel that comes before that note is posted leaves no note behind (`CancelSnoozeTest`). The snoozed screen stays
  half a minute at most, as the ended one, without holding the screen on.
- **SHOULD, the voice read as a place**: the line under the edge is "Makkah Adhan · −2:52". The review asked for
  "2:52 left"; the lead kept the countdown's leading minus (the app's established form), so the minus stays on the
  screen and a screen reader says "2:52 left". (The first commit of this round wrote "2:52 left"; put back here.)
- **SHOULD, Shuruq**: the alert and its screen say "Shuruq" (as the home screen and the welcome do), not "Sunrise",
  in the alert's title, the iqamah reminder and the few phone strings that said "sunrise" for the prayer time.
- **SHOULD, the title under the status bar** (`small_alarm_text_200_en`): the words never start less than 24 dp + a
  gap under the top (`MIN_BAR`, `BAR_GAP`; 12 dp on a short screen), whatever the window reports.
- **SHOULD, one top anchor** (`alarm_no_snooze_en`): the words' top stands at `ANCHOR` (0.17 of the room under the
  status bar) unless the light over the edge needs them higher, and every alarm of a size now puts it in one place:
  with or without Snooze, by night or by day, ringing or snoozed. The first commit of this round tried one height for
  every screen and its own test (run here for the first time) showed it did not hold: the alarm's taller controls lift
  the Earth's edge, so its words were pushed up (alarm 140 dp, no Snooze 179, snoozed 108, Adhan 179, and the words
  jumping 31 dp when snoozed). Now an alarm is placed as if "Snoozed until" were already open over its time (the part
  not yet open is kept free under the words; it opens with the fade, and the words' top does not move) and as if its
  controls held Snooze (an alarm without it has a lower Earth, not lower words). The Adhan, its ended screen and Shuruq
  share their own top (179 dp on 360 x 800). An alarm's words stand higher than the Adhan's: different pages, and the
  alarm's controls are taller; one height for both would put the Adhan's name against the status bar. A user's long
  alarm name rises (with its snoozed screen) rather than reach the light. `RingDesignTest` checks the groups,
  `RingScreenTest` that snoozing does not move the words.
- **NIT, the Arabic snooze** (`alarm_fajr_ar`): "غفوة ١٠ دقائق", the minutes in full (a plural, so 3-10 take دقائق and
  11+ دقيقة), in the button and the notification.

### The independent code review (A-D)

- **A. A setting change called a prayer twice** (`AlertStore`). Since 0.33 a prayer counted as "already called" only
  while its new time was within 30 minutes of the time it was called at (for travellers going west); so a same-day
  setting that moved it more than half an hour later called it again (Asr called at 15:30, the Hanafi school chosen at
  15:45: Asr again at 16:30; Isha's minutes; another method; a new table). Fix: the mark keeps the place too
  (`placeKey`, the point to two decimals), and a later time is another prayer only at **another place**; places within
  25 km are one place (`samePlace`), so a GPS fix a few hundred metres off is not a journey. Marks without a place (none
  released: 0.32 kept the date alone, which already counted as handled) and configs without a point count as the same
  place. Tests: `AlarmAdversityTest.aSettingThatMovesAPrayerAlreadyCalledDoesNotCallItAgain` (Hanafi Asr, Isha's
  minutes, the next day as ever), `aLocationThatWandersALittleIsStillThePlace` (a fix across the key's last figure,
  distances), and the travel test `arrivingFurtherWestThePrayersOfThePlaceAreCalled` still passing (London's Dhuhr,
  Asr, Maghrib, Isha called after Dubai's). docs/ALERTS.md says the rule.
- **B. The slide could not be reached without touch or TalkBack.** It is now focusable (keyboard, D-pad, switch
  access), shows focus with a brighter 2 dp ring, and Enter / NumPad Enter / the D-pad's centre / Space stop it once,
  on key up (`RingScreenTest`: focus, Enter stops, a second press does nothing).
- **C. Stop or Hide could be called off.** `LaunchedEffect(now, sound)` runs again when the sound's name and length
  have been read; after Stop or Hide, before the close, the same `now` told again set the phase back to RINGING and the
  close was cancelled (the Adhan screen staying up after Stop). `RingState.onNow` now starts afresh only for another
  sound, or one after an ended or snoozed one (`RingStateTest.leavingIsNotCalledOffByTheSameSoundToldAgain`).
- **D. "Snoozed until" shown for a Snooze that was ignored.** The service ignores a Snooze as the Adhan takes the
  alarm's place; the screen still said "Snoozed until …". Now Snooze only asks; the screen says until when once the
  service has done it (the sound stops within 5 s of the press, `SNOOZE_ANSWER_MS`); an ignored Snooze leaves the
  screen ringing and it turns to the Adhan; a Snooze long unanswered is not taken for the answer when the alarm ends
  after its ten minutes (`RingStateTest.snooze`, extended).

### Tested in this round (software only)

Run on 6 December 2026 in this worktree, all passing at the end:
- every `:alerts` test: 52 in 20 classes, 0 failures (among them `AlarmAdversityTest` with the two handled-rule
  tests and the travel test, `CancelSnoozeTest` (2), `RingScreenFeedTest` (1)).
- `:app` `RingStateTest` (12), `RingScreenTest` (1 method), `RingContrastTest` (3), `RingDesignTest` (1, 162 pictures),
  `AdhanDesignTest`, `Adhan027DesignTest`, `AlarmsDesignTest`, `ScreenshotTest` (1 each).

The first run of the round's own new tests (they had never run) found, besides the anchor above:
- `CancelSnoozeTest` left its services playing, and `AdhanService`'s state is static: the next test in the same JVM
  saw an Adhan still sounding (`RingScreenFeedTest` failed at its first line; the alarm of `CancelSnoozeTest`'s other
  method never rang, as an alarm does not interrupt an Adhan). Its services are now destroyed after each test.
- `aSettingThatMovesAPrayerAlreadyCalledDoesNotCallItAgain` stopped day two at 16:00, before its Hanafi Asr (16:30).
- `RingScreenTest` used, for the alarm, the slide that had just stopped the Adhan (a slide that has stopped stays
  done); it now gives the alarm a screen of its own, as the phone does.
- The keyboard test needed `@OptIn(ExperimentalTestApi::class)` to compile.
That the settings test fails without A follows from the old rule (a time more than 30 minutes later was another
prayer, at any place); the test was not run against the old code.

Renders looked at: `alarm_fajr_en`, `alarm_no_snooze_en`, `snoozed_en`, `alarm_by_day_en`, `adhan_fajr_en`,
`ended_fajr_en` side by side (the alarms' words in one place, "Makkah Adhan · −2:52", "Adhan finished · Makkah"),
`alarm_fajr_ar`, `snoozed_ar`, `alarm_named_en`, `snoozed_named_en`, `small_alarm_text_200_en`,
`small_snoozed_text_200_en`, `adhan_fajr_ar`, and ScreenshotTest's 92, 93, 105, 106.

Kept, a judgement: the snoozed screen's slide still reads "Slide to stop" on the track (a screen reader hears "Stop
alarm"): under the snooze sign, "Snoozed until" and the alarm's name it can only mean the alarm, and "Slide to stop
alarm" would not fit the track of a small phone at the largest text.

Not tested: all of it on a device (the keyboard and D-pad path, the snooze answer's timing against a real service,
the cancel of a real snooze from the screen); `ring_screen.sh` on the emulators has still never run.
