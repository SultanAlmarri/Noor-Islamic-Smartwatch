# Noor on the watch (0.7.0; watch face 0.9.8)

How the Wear OS app is put together, what it does on its own, how it works with the phone, and what has and has not
been verified. Written for maintainers; the user-facing install guide is [INSTALL.md](INSTALL.md).

## What the watch offers

| Surface | What it shows / does |
| --- | --- |
| **Home** (app) | 0.25: the first screenful is the moment alone: the sky as it is now over the user's place (the phone's sky colours, stars at night, dunes along the bottom), the next prayer's sign and name, the countdown very large, the time it is at, the interval drawn round the edge, the Hijri date and the place on the dunes. Scrolling, the sky leaves with it and the page is black: today's six times (one highlight: the next one tinted gold with gold text; the current one white with a small gold "Now"; those gone by grey), prayer-alert status when alerts are on the watch, then the tools: Qibla (bearing) and Tasbih (today's count) as two tiles side by side, the Hijri calendar (next event and how far), and a round Settings button |
| **Qibla** (app) | A compass for the wrist: the bezel turns with the world (cardinal letters in English or Arabic, North in red), the Kaaba rides the rim with a beam as wide as the sensor's own uncertainty, a faint arc shows the way to turn, a fixed mark at 12 o'clock. Centre: degrees to turn, large, and "Turn right/left" with an arrow on that side; on arrival the whole screen turns to a green field with a check and "Facing the Qibla" (success haptic). One order at a time: while the wrist is tilted, the calibration is poor or the compass is starting, only the instruction is shown with its sign (a spirit level, a figure 8) and no figure that cannot be trusted. Under the figure, "Qibla 258°" and the distance say what the second number is. The app never draws the time on this screen. A static bearing on watches without a compass; a plain message inside Makkah. Keeps the screen on for up to 3 minutes, sensors only while visible |
| **Tasbih** (app) | Whole screen is the button. Tap, or turn the bezel/crown clockwise, to count; counter-clockwise or ↶ to take one back. "After prayer" walks 33 SubhanAllah, 33 Alhamdulillah, 33 Allahu Akbar and the completing tahlil (Sahih Muslim 597); single-phrase presets (33 or 100) and a free counter (mark every 33). Haptics: tick, firmer pulse at a phrase change, celebration at a round. Day total (starts at midnight: the place's midnight since 0.35, as the home screen, tile and complication count the day) and all-time total; stays on the watch. In English the phrase is shown transliterated with its meaning; in Arabic, in Arabic script |
| **Hijri calendar** (app) | Today's Hijri date large, Gregorian date, day of month; then Ramadan, Eid al-Fitr, Day of Arafah, Eid al-Adha, Islamic New Year, Ashura and the next White Days, each with its date and "in N days". Umm al-Qura with the user's Hijri adjustment, and a note that the actual day can follow local moon sighting |
| **Settings** (app) | 0.18: one page whose rows say their state and open the details: Watch face (Minhad Studio and the Minhad faces), where the times come from (Sync right there; the phone or this watch, place, Asr, Hijri adjustment), Prayer alerts (set here when the watch is set up on its own, otherwise what the phone chose and whether the watch is ready), Language and numbers (watch set-up only: language, digits, 12/24-hour clock), "Minhad for your phone" when no phone app is found, method and version. The crown or bezel scrolls every page |
| **Welcome / Location** (app) | First run without a phone: "Use my location" (watch GPS or the phone's position, named offline) or "Choose a city" (voice/keyboard search across ~34,000 places, plus the curated cities) |
| **Prayer times tile** | 0.25: the next prayer in gold, its time very large, under it a countdown the watch keeps current itself ("in 1 h 23 min", every minute, rounded up like the app; "Now" if the tile has not switched yet), the two prayers after it in one quiet line, "All times" on the bottom button; switches at each prayer from a two-day timeline (the countdown expression and the timeline are unchanged) |
| **Noor tile** | The next prayer and its time on the top line, the Hijri date, three round shortcuts each in its colour (Qibla gold, Tasbih green, Calendar indigo; ordered right-to-left in Arabic), their names in one line under them with today's tasbih count ("Qibla · Tasbih 254 · Calendar"), "All times" on the bottom button. Its timeline has one entry for each stretch between prayers and midnights for two days (`ToolsTimeline`, tested) |
| **Complications** | Next prayer (short, long, ranged; countdown drawn by the watch face), Hijri date (short: day + month; long: full date; switches at midnight), Qibla (short: bearing; monochrome image; opens the compass), Tasbih (short: today's count; opens the counter; resets at midnight) |
| **Adhan screen** | (16 December 2026, the wear alerts audit) When a prayer's alert sounds on the watch, the playing notification asks for this screen over the watch face (its full-screen intent, as for the phone's ringing screen). **On Google's Wear OS 6 emulator a full-screen alert is not launched** (asleep or awake; the app's own start of the screen is refused as a launch from the background): what Wear OS shows is a heads-up, and only for a notification that vibrates, at once when the watch is awake and when the wrist is raised when it is asleep. So a prayer set to vibrate has its notification vibrate (channel `noor_adhan_buzz`, "Adhan · Vibrate", the player's single 2.4-second pattern; the player does not vibrate as well), the heads-up carries Stop, and a tap on it opens this screen; a prayer set not to vibrate stays quiet in the notification list, as before. (25 December 2026) On its charger Google's Wear OS neither vibrated for that notification nor brought it up, so there the player vibrates itself (`WatchOnChargerTest`); on a wireless charger Wear OS drops every vibration, an alarm's too, and no app can change that. Samsung's watch is untested: it may open the full-screen alert itself. The screen: the prayer's name in gold (Jumu'ah on a Friday), its own time, the place, "Hide and keep playing" (a quiet pill), and a large gold Stop filling the foot of the round screen. Stop, or a watch's extra button (or a volume key), ends the sound and the vibration and the screen goes; Hide, Back or a swipe only put the screen away while it plays on; the screen goes by itself when the sound ends. Until then the watch had no screen: the Adhan sounded with the screen dark, and Stop was only in the notification list (`alert/WatchAdhanActivity.kt`) |
| **Ongoing Activity** | While an Adhan plays on the watch, Noor's icon appears on the watch face and in Recents; a tap on it opens the Adhan screen, with Stop (until 16 December 2026 it opened the app, which has no Stop). Since then it is a quiet notification of its own (id 4102): Wear OS never vibrates for or brings up a notification that is an Ongoing Activity, and the playing notification must do both |

## The look of the watch app (0.25)

The owner asked (22 November 2026) for the app "as if it was made by Apple themselves". The watch app is on one
system of its own since then, in place of stock Wear Material's navy pills; what each screen computes, its gestures
and haptics, the tiles' timelines and the complications did not change. The details, the decisions the owner may want
to change and what was and was not tested are in [WATCH_025_NOTES.md](WATCH_025_NOTES.md).

- **Black, platters, one accent.** Pages are pure black. Every row and card sits on a neutral dark platter with an
  18 dp corner (`Platter`, `PlatterShape`; `NoorChip` is the row). Gold is the accent: the next prayer, the page's
  one main action (`PrimaryButton`, or a row with `prominent = true`), the rings. Green means done (the Qibla found, a
  round complete, a switch that is on).
- **Round signs.** Settings rows and the home screen's tools carry their icon on a disc of colour, one meaning each
  (`RoundSign`, `Tint`): blue for where the times come from, red for alerts, indigo for the calendar and the face,
  green for the tasbih and a finished sync, orange for the Asr choice and sound, teal for language, grey for
  secondary things.
- **Type.** IBM Plex Sans Arabic with real SemiBold (`plex_arabic_semibold.ttf`, the phone's file), from one scale
  (`Type`). Large figures go through `Numeral`: tabular, always left to right, in a box as tall as the figures (Plex
  Arabic's own line is 1.6 times its size). Quiet labels are small tracked capitals in English (`Caption`), untracked
  in Arabic. Arabic display names stay in Reem Kufi.
- **The sky of the moment** (`WatchSky.kt`). The home screen's first screenful is drawn over the phone's own sky
  colours for the Sun's height at the user's place (`SkyPalette`), zenith to horizon, each darkened only as far as
  needed for the text (`WatchSky.readable`: 5:1 for white, the same hue and saturation), with stars as night comes
  (never among the countdown's figures) and two dunes along the bottom that end in the page's black. Nature only. No
  ambient motion: nothing on the watch app animates by itself.
- **The time** (`WatchClock`, `NoorScaffold`). The system's time text is never used: `NoorScaffold` is the app's frame
  with it turned off, and a page writes the time itself, straight on the page with no capsule behind it, in the digits
  and the 12/24-hour clock chosen for Minhad. Lists show it until they leave their top (`PageScaffold`); the home
  screen while its first screenful is in place (the top of the sky is darkened a little under it); the compass never.
- **Lists** (`NoorList`). The title sits a fifth of the way down; rows are not shrunk or dimmed at the edges; below the
  last item there is room (30 % of the screen) for it to rise to the middle, and a closing line (`Footnote`) is never
  wider than 60 % of the screen, so the last words can always be read on a round screen. The scroll bar is Wear's own:
  it shows only while scrolling and fades by itself; on the home screen it is hidden while the ring is in view (they
  share a radius).
- **The ring** (`Ring`). One drawing for the interval to the next prayer and a phrase of the tasbih: a track, the
  part done in gold, a bright head, a gap at the top for the clock. Plain colours (no gradient on a stroke).
- **Motion.** Things that can be pressed give a little and spring back (`pressable`); a bead of the tasbih goes over at
  each count; the Qibla's check lands with a spring. All of it follows the watch's "Remove animations" setting, because
  Compose scales its animations by the system's animator scale.
- **What moves by itself (0.38, `ui/Alive.kt`).** Short movements that say something true, each over by itself; at rest
  nothing is drawn again. None is on a watch face or a tile, and all are off with "Remove animations" and in the battery
  saver. No time waits for one: the words stand whole from the first picture (`AliveTest`).
  - The app is opened: the ring draws itself to now (400 ms).
  - A prayer comes in while the page is looked at: the interval that is over runs out of the ring, the old words go up and
    out, the next prayer's come after them, and the gold pane goes down to its row (700 ms). TalkBack hears the new words only.
  - The sign of each time of prayer (`PrayerSky`) is a small window on the sky as it is then, in the app's sky colours
    (`SkyPalette`): Fajr's band of light, the Sun rising, high, low and setting, the crescent. When the day's times are
    first turned to, the light goes once through them, Fajr to Isha (420 ms).
  - The page is turned away with the crown: the near dune goes with it, the far one a little behind, the sky least.
  - The tasbih's ring is a string of beads, as many as the phrase is said (33 where one counts freely): each count takes one
    over the free thread, by touch or as far as the crown is turned; let go part of the way, it goes back. A phrase done, the
    string goes back for the next.

## The Noor watch face (0.9.8)

The watch app carries the Noor watch face and installs it with Watch Face Push (Wear OS 6 and later). It is written in
Watch Face Format and shows **Noor's own data through Noor's complications**: the next prayer (name, countdown, and a
ring that fills through the interval to it) and the Hijri date, so the face always agrees with the app (same place,
method, official timetable and adjustments). Nothing about prayer times is calculated in the face itself.

| Design | What it shows |
| --- | --- |
| Horizon | Time large in the middle; Hijri and Gregorian date above; next prayer and countdown below; the prayer ring round the edge; the night dunes of the home screen at the bottom |
| Dial | Hands and minute ticks; the prayer ring inside the ticks; Hijri date; next prayer below; two complications chosen on the watch (Noor's Qibla bearing and the battery by default) |
| Minimal | Time very large on black; next prayer and countdown in one line; a thin ring (the lightest on the battery) |
| Original | The v1.3.2 face, resources unchanged |

Each design comes in gold, emerald, turquoise, rose and silver (16 faces). On the watch's own editor (touch and hold
the face) the user can turn the seconds on or off and, on the Dial, choose its two complications. Ambient mode keeps
the time and the next prayer, dimmed, and drops the background, ring and dunes.

**Choosing a face.** On the phone: Watch page → Noor watch face: a picture of each (0.25: said to be a sample; the
page's one large watch is the user's Minhad Studio face, drawn live), design, colour, "Show on my watch". The
phone publishes the choice (`/noor/face`, Data Layer); the watch app replaces the face in its slot in place
(`updateWatchFace`, same package and slot), so the face stays active, the user's watch-editor settings are kept, and
the change shows at once. The same choice is available on the watch (Settings → Noor watch face, or the face screen).
The watch reports the face in its slot, the face asked for, and whether it is active back to the phone.

**Making it the active face.** Wear OS lets an app do this only once, with the user's permission. The watch app asks
at most once (remembered); if the system says that chance has been used (0.9.7 asked again each time and showed "The
maximum number of attempts to set the watch face as active has been reached"), it says instead: "Added to your watch
faces. To show it, touch and hold your watch face, then choose Noor." That is a normal state, not an error.

**Keeping it current.** After the watch app is updated (`MY_PACKAGE_REPLACED`), a Noor face from an older build is
replaced in place with this build's: 0.9.7's face (the original design) becomes the Horizon face in gold, unless the
user chooses otherwise. The Horizon face in gold is also the face Wear OS adds by itself when the watch app is first
installed (`assets/default_watchface.apk`); since 0.33 that file is also where the watch app reads the Horizon face in
gold from (`FacePush.Catalogue.assetOf`): it is carried once, not a second time in `assets/faces/`.

**Checked on Wear OS 6.0** (an emulator in CI, `watch-face.yml` and `tools/devicetest/watch_face.sh`, photographs in
the `watch-face-preview` pre-release): Wear OS adds the Horizon face by itself when the watch app is installed; the
watch app makes it the active face (after the permission); Noor's complications fill it (next prayer and countdown,
the prayer ring, the Hijri date; on the Dial the Qibla bearing and the battery); every switch between designs and
colours (eight in a row, and the original) appears on the watch in place; opening the face screen again does not ask
again. The emulator also found faults that Google's validator does not catch, all fixed (the first two now checked
at build time): a complication fallback type not among a slot's supported types (Wear OS then refuses the whole face,
even when the user picks it), `max()` in an expression (WFF has no `min`/`max`: the element silently disappears), a
complication's drawing clipped to its bounding box (the ring round the edge needs the whole face as its box; found
with diagnostic builds), Watch Face Push called from a broadcast receiver (the manager then fails for every later
call), and the Hijri date too long for its space. The emulator's one activation attempt failed before the slot fix
("unknown error") and succeeded after it.

**Building.** `tools/watchface/noor_face.py` draws the designs (XML, the dunes, hands, a digits-only subset of IBM Plex
Sans Arabic Light, the picker previews) into `tools/watchface/faces/<id>/res`, committed, and the phone editor's
pictures; `tools/watchface/build_pushed_face.py` packages all 16 under one package name, signs them with the public
development key and validates each with Google's validator at every build (about 20 s), writing the tokens for the
watch app. `WatchFacesTest` checks the phone's list of faces against the build's.

## Minhad Studio: the face the user designs (0.18)

The owner asked for "a watch face editor on the phone app, unlike any app in the world": what is shown, the theme,
colour, font, seconds, the always-on look, and one tap to put it on the watch. The pushed faces above cannot do that:
each Watch Face Push face is a prebuilt APK with a validation token made at build time. So the studio face is drawn
by the watch app itself, and the phone's editor shows it with the very same drawing code.

**How it is built.**

| Part | Where | What |
| --- | --- | --- |
| The design | `core/prayer/.../face/FaceDesign.kt` | Seven places on the round face (`Slot`: top edge, above, centre, below, bottom edge, left, right), each holding one element (`Element`: time, date, weekday, Hijri date, the Moon (0.35), next prayer, countdown, today's six times, prayer gauge, Sun's arc, Qibla, battery, words), with a size, a colour (the theme's accent/text/soft or one's own) and a touch action (open Minhad, Qibla, tasbih, calendar, nothing); under them hands (classic, slim, bold), marks (dots, minutes, numerals; 0.35: bars, quarters) and an edge (prayer ring or the day's dial); a theme (seven palettes or one's own colours; black, colour, gradient or night-dunes background (0.35: also stars and a geometric star pattern); Plex Light/Regular/Bold or Reem Kufi); seconds; always-on (dimmed design, time and next prayer as outlines, time only, or chosen places; pixel shift; outlines); language, digits and clock (or as the app). Tolerant `key=value` format like `WatchConfig` |
| Geometry | `FaceGeometry.kt` | Where each place sits (fractions of the radius); used by the renderer, the editor's taps and drags, and the watch's touch targets |
| The data | `FaceData.kt` | What the face writes, built from the same `WatchConfig` and engine as the rest of the app (next prayer, countdown rounded up like the app, the interval, the six times, Hijri date with the user's adjustment, Qibla bearing, Sun's place), in the design's language and digits, from Minhad's own word tables (not the platform's locale data, so phone, watch and tests write the same). Rebuilt once a minute or at the next prayer, whichever is sooner |
| Templates | `FaceTemplates.kt` | 0.32 (the owner: five presets): Horizon, Minimal, Classic, Sport (Samsung Health's heart rate and steps), Timetable; 0.35 (the owner: "the presets. A lot of things can be improved") four more after them, Night, Mosaic, Daylight and Pilot (`FaceTemplates.FIVE` keeps the first five for the 0.33 export's golden test); Dial, Day dial, Kufi and Sun of 0.18–0.31 kept as `retired` (not offered; designs made from them draw as before). Eleven palettes (`docs/STUDIO_032_NOTES.md`), fifteen since 0.35 (Ruby, Sage, Copper, Ivory). What 0.35 adds is format level 3 (`v=3`): a 0.34 watch draws it as a black ground, no marks and an empty place for the Moon, and the phone says to update (`docs/WATCH_035_NOTES.md`). 0.38: from the day's last time until midnight a list of the whole day's times (Timetable) is the next day's, with "Tomorrow" under it (`FaceData.tomorrow`, `FaceAfterIshaTest`); after midnight it is that day's own again |
| Heart rate and steps (0.32) | `wear/.../studio/HealthSlots.kt` | Two complication slots of the Studio face whose default sources are Samsung Health's complications (found on the watch among `com.samsung.android.wear.shealth`'s sources; the system's step count and heart rate as fallback); Minhad measures nothing; a touch opens Samsung Health; changeable in the watch's face editor; needs RECEIVE_COMPLICATION_DATA, asked on the watch's face page. Format level 2 (`v=2`): older watch apps drop the two places, the phone says to update (`WatchReport.studioLevel`). Unverified on a Galaxy Watch |
| The renderer | `face/` (new Android library, plain `android.graphics`) | `FaceRenderer.draw(canvas, bounds, design, data, frame)`: paints, paths and shaders made once; a frame allocates nothing on the watch (the strings come from `FaceData`) |
| The watch face | `wear/.../studio/StudioFaceService.kt` | `androidx.wear.watchface` 1.2.1 `WatchFaceService` with `CanvasRenderer2`; reads the design (`StudioStore`, a preferences file) and the app's configuration, redraws the moment either changes; a frame a second with seconds, every 15 s without; once a minute always-on (the system's pace), with pixel shift; battery from the sticky broadcast (no permission); touches go to the element's action |
| Sending | `app/.../ui/watch/studio/StudioRepository.kt` → `/noor/studio` → `wear/.../data/ConfigListenerService.kt` | The design and a stamp over the Data Layer; the watch stores it and reports `studioSupported`, `studioActive` and the stamp back in `WatchReport` |
| The editor | `app/.../ui/watch/studio/` | `StudioScreen` (route `watch/studio`, the gallery, from the Watch page's "All faces"; since 0.35 route `watch/studio/edit`, the editor on the current face, from the Watch page's watch and its "Edit face") |

**The editor.** A large live preview (the watch's renderer, the watch's data, to the second) is the editor itself:
tap a place on the face (or its chip, for TalkBack and small places) to open what goes there, its size, colour and
touch action; touch and hold an element and drag it to another place (the two swap; a haptic tick at each place it
passes, the place under the finger lit). Undo and redo for every change; "Active / Always-on" switches the preview,
and the Always-on panel shows it by itself. Panels: Designs (templates and one's saved designs, as small faces), Style
(palettes, the three colours with a colour picker, background, font), Dial (hands, marks, edge, seconds), Always-on,
Options (language, digits, clock). One button held at the bottom, "Set on my watch", sends the design; if a watch in
reach has the studio face but is not showing it, the watch app opens on its face page there. The line above the
button says what the watch reported: showing now; on the watch but not chosen (with how to choose it); the watch
cannot run it; Minhad on the watch needs updating.
**Since 0.32** the preview is held at the top while the rest scrolls under it (with Undo, Redo, Reset), and the panels
are one page of named sections: Designs (a swiped gallery of large cards, then one's own), On the face (the places as a
list), Colours and font, Hands and dial, Always-on, Language and numbers (`docs/STUDIO_032_NOTES.md`). Heart rate and
steps show sample numbers on the phone, said to be samples.
**Since 0.33** (the owner: "not really intuitive ... see what's easy for humans to use") the editor is two modes round
one watch (`StudioHome.kt`, `docs/STUDIO_033_NOTES.md`). **Choose**: the faces themselves, one to a page, to swipe
through (the five presets, then one's own), with a name, one line and two buttons, "Customise" and "Set on my watch".
**Customise**: the same watch moves up and is the editor (`StudioStage.kt`): the places that can hold something show
themselves and fade, a tap opens a place as a sheet that rises to just under the watch and never over it (what can go
there as the watch's own drawings of each thing, then size, colour, what a tap opens, "Move to"), and a drag moves what a
place holds to another (the piece lifts and settles with a spring; ticks under the finger). Beside the watch: Undo, Redo,
Asleep (how the face looks while the watch sleeps), Reset. Naming a design and Reset ask on the page itself
(`StudioAlert`), not in a dialog window. Under it four tabs, each one screen: Layout, Colours, Dial, Always-on (the watch sleeps while that tab
is open). The watch's answer is one state at the button (`StudioSend.kt`, `sendState`): connected, no watch, sending,
sent, on your watch, changed since, one step left on the watch, an update needed, heart rate to allow, cannot run,
could not send. Each face keeps its own unsaved changes when another is chosen (`StudioState.kept`); saved designs can
be renamed, and deleted with Undo. The words were made plain (Top, Upper, Middle, Lower, Bottom; Ring; Hour marks).

Why places and not free positions (the owner left the interaction open): on a 1.2-inch round screen free positions
make it easy to build a face that is crowded, clipped at the round edge, unreadable or hard to tap. Seven places tuned
to the round screen keep every design balanced and legible, still let anything go anywhere, and make the editor
quick: two taps to change what a place shows. Dragging stays where it helps: moving an element from one place to
another.

**Choosing the face on the watch.** Wear OS lets the user, not an app, choose an app-drawn watch face. The watch's
Settings → Watch face page shows the design live, whether it is in use, and a "Show Minhad Studio" button that asks
the system to show it with its own confirmation (`WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER`); where the system
has no such screen the page says how: touch and hold the watch face, swipe to Minhad Studio, tap it. Once chosen,
every later design shows at once.

**Which watches can run it.** Checked 16 November 2026 against Google's documents:

- "Watches that launch with Wear OS 6 only support watch faces that use the Watch Face Format"
  ([Wear OS 6 behaviour changes](https://developer.android.com/training/wearables/versions/6/changes)).
- Since 14 January 2026 legacy (AndroidX/Jetpack) faces cannot be installed from Google Play on any watch, cannot
  be updated there, and faces already installed "will continue to work"
  ([Android Developers Blog, June 2025](https://android-developers.googleblog.com/2025/06/upcoming-changes-to-wear-os-watch-faces.html);
  [Watch Face Format](https://developer.android.com/training/wearables/wff)).

So: the owner's Galaxy Watch 5 Pro (launched with Wear OS 3.5, updated since) runs it; Minhad is installed from
GitHub, not Play. A watch that launched with Wear OS 6 (Galaxy Watch 8, Pixel Watch 4) does not: there the watch app
disables the studio face at start (it reads the public `ro.product.first_api_level` property; unknown counts as an
updated watch) and says so on its face page and to the phone, whose editor then says the Minhad faces work instead. A
Play release of the watch app with this face would meet Play's legacy-face rules.

**The route that works everywhere (for later).** Google's Watch Face Push guide names exactly this use: "a phone app
that allows users to ... design and customize watch faces for installation directly on their Wear OS watch", and
offers a validator that runs on Android (`validator-push-android`) and the Pack library "for building APKs on-device,
for use with the Android-based validator" ([Watch Face Push](https://developer.android.com/training/wearables/watch-face-push)).
The route: `FaceDesign` → Watch Face Format XML → an APK built and signed on the phone or watch (Pack) → validated
there → installed and updated in place with Watch Face Push, as the pushed faces are now. The design format is kept
independent of the renderer for this. `FaceWff.kt` is a first, tested prototype of the first step (not wired to
anything): it writes a design as WFF with Minhad's complications for prayer data, and lists what WFF cannot yet show
from that data (the whole timetable, the Sun's arc, the day's dial, the dunes picture and hand pictures until they
are packed as resources). The cost: the WFF face is drawn by the system, so the phone's preview would be close to,
not the same pixels as, the watch.

**Tested here** (software, not on a watch): `FaceDesignTest` (core: every template and a design using every option
survive the trip; defaults; unknown keys and values from a newer phone ignored; label escaping; moving and swapping;
every place is found by a tap at its centre and stays inside the round face; the face's six times are the engine's
own to the minute; an Arabic face writes no Latin letter and, with Arabic-Indic digits, no Western digit, at four
times of day, for every template; an English face no Arabic letter; without a place it still tells the time),
`FaceWffTest` (core: well-formed WFF for every template), `StudioRenderTest` (phone, Robolectric: every template and
two variants drawn by the shared renderer in English and Arabic, by day and by night, active and always-on, to
`app/build/design/studio`; checks the texts actually drawn for the language rule, that no face is blank and that
always-on lights far fewer pixels), `StudioEditorTest` (phone, 0.33: the six things a person tries first done through the screen itself, then
everything the editor can do reached once, each send state, in English and Arabic; language check on every text and
label; renders in `app/build/screenshots`, 90–103), `StudioLogicTest` (nothing is lost; the state at the button),
`StudioFitTest` (ten screen and text sizes), `StudioMotionTest`, `StudioRestoreTest`, `StudioContrastTest`,
`StudioDesignTest` (every state, `app/build/design/studio033`), `StudioWearTest` (watch: the new settings pages and the face page in use,
not chosen, and unsupported, in English and Arabic).

**Needs a real watch.** That the face appears in the Galaxy Watch 5 Pro's face list and draws as the renders show; the
"Show Minhad Studio" confirmation on Samsung's One UI Watch (or only the touch-and-hold guidance); always-on look,
pixel shift and its battery cost over a day; touch actions; the redraw when a design arrives; the frame pace with
seconds; the Arabic text shaping of Reem Kufi at small sizes. The watch-face emulator workflow (`watch-face.yml`)
covers the pushed faces only; it has not been extended to the studio face.

## Working without the phone

The watch is declared standalone (`com.google.android.wearable.standalone = true`): it is fully usable with no phone app.

- `LocalSetup` (core) holds the watch's own choices: place, Asr school, language/digits/clock (default: follow the
  watch), Hijri adjustment, and alerts (on/off, one sound style for all prayers, which prayers).
- `LocalSetup.toConfig()` turns them into the same `WatchConfig` the phone would send: the authority comes from
  `Authorities.forPlace` (country + region), the authority's bundled official timetable is attached when the place is in
  its area (Dubai IACAD, Singapore MUIS), and the same engine calculates. A position from the watch's own location uses
  the watch's time zone (follows travel); a chosen city keeps its own zone.
- Location: `WatchLocation` asks the fused provider for a balanced-power fix (city level is enough: one minute of
  prayer time is roughly 25 km east–west), falls back to the platform's last known fix, and names it with the offline
  gazetteer. No network geocoding; the position never leaves the watch.
- After a journey (0.37): a place the watch found itself is looked for again when the app is opened (or is open while the
  clock moves to another zone), if the watch's zone is another than the place's or the place is more than a day old
  (`WatchLocation.due`, `WearViewModel.followPlace`). Only a position of the last ten minutes counts. Until one is found
  the old place's times and alarms stand, and the first screen says, in the date's place, what is missing. A place found
  that the watch's full storage refuses is kept and written again until it is taken. A place chosen by hand, and the
  phone's settings, are never touched; with the app closed Android gives no position, so only the clock follows.
  Its limit: a position up to ten minutes old is taken as today's. Whoever crosses into another time zone within ten minutes
  of the last look (a land border) keeps the place from before it, at most those ten minutes' way off, until a day has gone
  or "Use my location" is touched. A shorter limit would say "No location yet" more often indoors (seen on a Wear OS
  emulator, 25 December 2026; kept so on purpose).
- A zone newer than the watch's Android ("Europe/Kyiv" on Wear OS 4): `KnownZones` gives its old name, or a zone that keeps
  the same clock, whether the phone sent it or the city was chosen on the watch. The phone's offset stands in only where
  neither is known or the two clocks have parted since. A zone's new name is no journey (`KnownZones.same`).
- When a zone's clocks change is Minhad's own knowledge where the watch's Android has an older one (`ZoneLaw`, 26 December 2026;
  [LOCATION.md](LOCATION.md)), for a place sent by the phone only if the phone's offset agrees with it.
- The gazetteer and timetables moved from the phone app to the `shared` Android library, so both apps bundle the same data.
- `ConfigRepository.refreshLocal()` rebuilds the watch's own configuration when the time zone or 12/24-hour setting
  changed or it is a week old (keeps the official-times window fresh). It runs on app start and on time/zone broadcasts.

## Phone and watch together

- **Which settings win.** The phone's settings are used whenever the phone has sent some (`ConfigSource.PHONE`).
  If the user set the watch up on the watch, that choice is kept even when phone settings arrive later; Settings then
  shows "Use this watch's settings" so they can switch either way. The phone's Watch page reports which one is used
  (`WatchReport.usingWatchSettings`).
- **Sync with phone.** The watch sends `/noor/sync-request` (MessageClient) to reachable nodes with the
  `noor_phone_app` capability; the phone's `WatchRequestService` republishes `WatchConfig`. The watch waits up to
  8 s for it and says "Up to date" or "Phone not reachable" (the watch keeps working either way).
  (25 December 2026) It also looks in the Data Layer for the Studio design and the weather as the phone last sent them
  (`PhoneItems`; no new message): what came while the watch app was not there to receive it. Only what was sent later than
  the watch's own is taken, so weather turned off on the phone stays off and a design replaced since does not come back
  (`SyncFetchesMoreTest`). The watch face is not among them: one can be chosen on the watch too, and the watch does not keep
  when, so an old choice on the phone could replace a newer one on the wrist.
- **What cannot be saved** (25 December 2026; the watch's storage full). Every choice is written with a catch
  (`WearViewModel.change`): what was there before stays, on the screen and in the alarms, and one line says "Could not be
  saved." Until 0.37 the exception ended the app, and an Adhan sounding in it. The tasbih is the exception: a bead touched is
  a bead counted, saved or not; "Could not be saved." stands where the day's total does until a write is taken, and that one
  holds the whole count. Closed before that, the last count saved stands. `WriteErrorTest`.
- **Get the phone app.** With no phone settings and no phone app reachable, Settings offers "Noor for your phone",
  which opens the download page on the paired phone (RemoteActivityHelper).
- Status publishing to the phone is bounded by a timeout so alarms and set-up never wait on the connection.

## Installed from the phone (0.35)

Builds from GitHub only (the `dev-latest` APKs): Google Play installs Minhad on a watch itself and does not allow an app
that installs others, so the phone's Watch page shows none of this when the phone app came from Play
(`WatchInstallViewModel.fromPlay`). Where the watch app comes from:

- **Carried** (the default; the owner's choice in 0.35, over the phone app's size): the release build carries the
  watch app's release APK as an asset (`assets/watch/minhad-watch.apk` and `.properties`: package, version, size,
  SHA-256; written by `WatchApkAsset` in `app/build.gradle.kts` from `:wear:assembleRelease`, checked with aapt2). It
  adds the watch APK's size to the phone app.
- **A file the user chose** with `-Pminhad.carryWatchApp=false` (`PickedWatchApp`): the Watch page asks for Noor-watch.apk, downloaded to the
  phone, through Android's own file picker (no storage permission), copies it into Minhad's private storage and keeps
  it only if it is Minhad's package, made for watches (`android.hardware.type.watch`: not the phone APK, which has the
  same package) and signed with the phone app's own key.

What the phone offers for each watch is `WatchUpdate.offer` (core, tested). It offers it by itself: the Watch page shows
it, and `WatchUpdateNotifier` posts "Update Minhad on your watch" once per watch and version when a watch reports an
older Minhad (it opens the Watch page). One tap updates by the quietest route there is: over Wi-Fi when this phone is
paired with the watch's Wireless debugging (`WifiPairing`) and finds it on the Wi-Fi (Android installs it with nothing
to do on the watch), else over Bluetooth:

- **Update over Bluetooth**, when the watch's Minhad is older than the one the phone carries and says it can take one
  (`WatchReport.updateLevel` ≥ 1: watch apps from 0.35 on). The phone sends the APK on a Data Layer channel,
  `/noor/apk/<versionCode>/<sha256>` (`WatchApkSender`, built on `WatchSoundSender.transfer`). The watch
  (`update/ApkUpdate.kt`) keeps the file only if its SHA-256 is the one announced and `ApkCheck` passes it: the same
  package, the same signing certificate as the running app, a higher versionCode, the one announced. It then gives it to
  Android's installer (a `PackageInstaller` session with `USER_ACTION_NOT_REQUIRED`: Android 12+ lets an app update
  itself without asking once the user allowed it to install apps). Without that leave, the watch asks on Android's own
  "Install unknown apps" page (`UpdateActivity`, `noor://update`, opened by a notification or from the phone's "Show on
  watch"); if Android still wants a confirmation, its own dialog is shown. Where it stands goes back to the phone in
  `WatchReport.updateState` (receiving, consent, confirm, installing, refused, failed) and `updateVersion`.
- **Install over Wi-Fi**, when the watch has no Minhad, or one from 0.34 or earlier (which has no receiver for the
  above: the first update to 0.35 is always over Wi-Fi or a computer). The user turns on the watch's Developer options,
  ADB debugging and Wireless debugging, and types the six-digit code from "Pair new device". The phone finds the watch's
  Wireless debugging with Android's service discovery (`WatchFinder`: `_adb-tls-pairing._tcp`, `_adb-tls-connect._tcp`;
  typed addresses as a fallback), pairs (`AdbPairing`: TLS 1.3, then SPAKE2 over Ed25519 with the code and the TLS
  keying material, then the phone's adb public key, encrypted with AES-128-GCM), connects (`AdbConnection`: CNXN, STLS,
  TLS with the paired key), streams the APK to `cmd package install -S <size>`, as `adb install` does, and opens Minhad
  on the watch (`am start`). The pairing is remembered (`WifiPairing`): later, with Wireless debugging on, no code. Public APIs
  only; the keying material needs `android.net.ssl.SSLSockets` (Android 12+: older phones are told to use a computer).
  The phone's adb key is made once and kept sealed by an Android keystore key in no-backup storage (`AdbKeyStore`), so
  later installs need no code while the watch remembers the pairing.

The SPAKE2 is Minhad's own Kotlin (`Spake2.kt`), written from BoringSSL's `spake25519.cc` and AOSP's `pairing_auth`
(Apache 2.0; no LGPL code: spake2-java was not used). Tests (JVM): `Spake2Test` checks the curve and BoringSSL's
precomputed tables; `AdbPairingInteropTest` pairs Minhad's server with the real `adb pair` of the Android SDK (and a
wrong code fails on both sides); `AdbConnectionTest` installs over TLS against a stand-in adbd; `AdbKeyTest` checks
the key format against `adb keygen`; `PairingCipherTest`, `WatchInstallLogicTest`, core `WatchUpdateTest`, wear
`UpdateCheckTest`. Renders: `WatchInstallDesignTest` (phone), `UpdateScreenTest` (watch). The whole Wi-Fi path on a real
adbd is `tools/devicetest/watch_wifi_install.sh` (an emulator pairing with its own Wireless debugging). None of this has
run on a Galaxy Watch yet: see "Needs a real watch".

## The weather at a glance (0.36)

With Real weather on in the phone app, the phone sends the watch a small weather snapshot (`WatchWeather`, core:
the weather now and its sky, feels-like, today's high and low, the next 13 hours with their temperature, chance of rain
and sky, when the phone fetched the forecast, °C or °F, the place, day or night). It is its own Data Layer item,
`/noor/weather` (key `weather`, text lines `key=value`, format `v=1`), sent by `WeatherToWatch.send` (app) after each
refresh of the forecast and when the switch changes (off: only "off" is sent). `WatchConfig` does not change: a 0.35 watch
app ignores the new path, and a new watch app without a snapshot says it has none. The watch says it can show it in
`WatchReport.weatherLevel` (`wx=1`, from 0.36).

The watch fetches nothing. `ConfigListenerService` keeps the snapshot (`WatchWeatherStore`) and redraws:
- the **Weather complication** (`WeatherComplicationService`): short text "31°" with the sky's sign, long text
  "31° · Sunny" under "H:34° L:24°", ranged value (now between the day's low and high); an entry for each hour;
- the **Weather tile** (`WeatherTileService`): the place, the sign and the temperature large, the sky's word and the
  day's high and low, four hours ahead (three on small watches), the next prayer's forecast in gold ("Asr 3:14 PM · 30°")
  and "Updated 2:10 PM"; an entry for each hour and each prayer.

From three hours after the phone fetched it (or past its last hour) both show "--°" and "Not updated since 2:10 PM",
never an old temperature as now's; with no snapshot, "No weather from your phone yet"; with the switch off, "Real weather
is off on your phone". Weather never changes prayer times. Versions: phone 0.36.0 (60), watch 0.36.0 (43). Tests: core
`WatchWeatherTest`, app `WeatherGlanceTest`, wear `WeatherGlanceWearTest`. Not yet seen on a real watch
(`docs/GLANCE_036_NOTES.md`).

## Code map (wear)

| File | Role |
| --- | --- |
| `ui/NoorWearNav.kt` | Navigation (`SwipeDismissableNavHost`), permissions (location, notifications), voice/keyboard search, deep links |
| `ui/WearViewModel.kt` | State and actions: config, tasbih, phone status, sync, locate, search, setup changes |
| `ui/NoorWearUi.kt` | Home screen (`HomeScreen`) and `NoorWearContent` (no-navigation entry for tests) |
| `ui/QiblaScreen.kt`, `ui/TasbihScreen.kt`, `ui/CalendarScreen.kt`, `ui/SettingsScreens.kt` | The screens; each takes plain state so tests render them directly |
| `ui/Theme.kt`, `ui/Components.kt` | Colours (`Platter`, `Tint`), the type scale (`Type`), screen-size scaling, haptics; the shared parts of 0.25: the platter row (`NoorChip`), `RoundSign`, `NoorSwitch`, `PrimaryButton`, `Numeral`, `Ring`, `Header`, `Caption` |
| `ui/Alive.kt` | 0.38: what moves in the app, and when: whether it may, once at each opening |
| `tile/ToolsTimeline.kt` | 0.25: the stretches of the Minhad tile's timeline (pure Kotlin, tested) |
| `ui/WatchSky.kt` | 0.25: the sky behind the home screen: its colours for a Sun height (pure functions, tested), the stars, the dunes |
| `data/ConfigRepository.kt` | Phone config, watch setup, the choice between them, rebuilding, refreshing tiles and complications |
| `data/TasbihRepository.kt`, `data/WatchLocation.kt`, `data/PhoneLink.kt` | Counter storage, own location, phone link |
| `tile/PrayerTileService.kt`, `tile/ToolsTileService.kt` | Tiles |
| `complication/*` | Next prayer, Hijri date, Qibla, Tasbih complications |
| `NoorWearApp.kt` | App container; the Adhan screen (`AlertHost.adhanScreen`) and the Ongoing Activity for the Adhan (`AlertHost.decoratePlaying`) |
| `alert/WatchAdhanActivity.kt` | (16 December 2026) The watch's Adhan screen: opened by the playing notification's full-screen intent and by the Ongoing Activity's icon |
| `facepush/FacePush.kt`, `facepush/FaceUpdateReceiver.kt`, `ui/FaceSetup.kt` | The Noor watch face: install, switch in place, activate once, update after an app update; the face screen and on-watch picker |
| `studio/StudioFaceService.kt`, `studio/StudioStore.kt`, `ui/StudioScreen.kt` | Minhad Studio (0.18): the face the app draws (shared renderer in the `face` module), the design from the phone, whether the watch can run it; the watch face page |
| `ui/SettingsScreens.kt` | 0.18: Settings page and its detail pages (times, alerts, language and numbers) |

Core additions: `dhikr/Tasbih.kt` (counter state machine), `calendar/IslamicCalendar.kt` (events), `LocalSetup.kt`.

## Tests

- Core (JVM): `TasbihTest` (8: the 33/33/33/1 sequence, undo across phrase and round boundaries, free counting
  milestones, day rollover, storage format), `IslamicCalendarTest` (5: published Umm al-Qura dates for 1447, adjustment
  inverse, ordering, today, White Days rules), `LocalSetupTest` (5: round trip, same authority and zone as the phone,
  own-location zone and clock, alert mapping).
- Watch (Robolectric): `ConfigRepositoryTest` (watch setup → phone settings arriving → switching → travel → city,
  through real DataStore), `MainActivityNavTest` (real activity: welcome → set up → home → tasbih → count → back,
  count stored), `ShortcutLaunchTest` (tile/complication deep link opens the Qibla), `WearScreensTest` (every screen
  rendered at 225 dp, counting/undo/round completion through the UI, Qibla wording and alignment hysteresis, tile and
  complication content), `WearSmallScreenTest` (key screens at 192 dp).
- (16 December 2026) `WatchAdhanFullScreenTest` (the playing notification's full-screen intent and the Ongoing
  Activity's icon open the Adhan screen; an extra button stops it; it goes when the sound ends), and
  `WatchAdhanScreen192Test`, `208Test`, `225Test` (the screen in English, Arabic and Urdu, each text whole and inside
  the round screen, Stop at least 48 dp tall and apart from Hide; `adhan_<size>_<lang>.png`), `WatchAdhanHeadsUpTest`
  (a prayer set to vibrate: the notification on `noor_adhan_buzz` vibrates and the player does not; its tap opens the
  screen and it carries Stop; set not to vibrate, or the category's vibration turned off by the user: the quiet channel;
  the first time, the user's level on the quiet category carries over).
- Renders are in `wear/build/screenshots` (CI artifact). They are software renders: the test renderer for tiles drops
  ProtoLayout's large "display" and "label large" text styles (the prayer name and the edge-button label), so the tests
  check those texts in the layout itself instead.

- 0.25: `WatchSkyTest` (4, plain JVM: white text reads at 4.5:1 or better on every colour of the sky at every Sun
  height from -90° to 90° in quarter degrees, morning and evening; a sky that already reads is left as the phone has
  it; darkening keeps the hue; the sky is still blue by day, warm at the evening horizon, near black at night; no
  star among the countdown's figures). `WearScreensTest.homeThroughTheDay` renders the first screenful at six
  moments of a day and in Arabic (`h01`–`h09`), and the home test now also checks the first screenful's texts, each
  of the six times by name and time, and what the tools say to a screen reader. `StudioWearTest` renders the Minhad
  faces' picker by itself (`t11`).

- 0.9.8: `FacePushTest` (5, against a stand-in for Watch Face Push: switching designs is an in-place update, never a
  second face; the activation is asked for at most once and "attempts used" becomes guidance, not an error; 0.9.7's
  face is replaced after an update), `WatchFacesTest` (core: the phone's list matches the build; the report carries
  the face), `FaceEditorTest` (phone: every face has a picture; design and colour choices).

## Needs a real watch

Not verifiable here (no emulator or device in this environment):

- Compass direction on the wrist: sign of the heading with the watch worn on either wrist, and with Wear OS's
  "crown on the left" orientation (the code applies the display rotation the system reports); calibration hints.
- Bezel/crown counting: one count per bezel click on Galaxy watches, a comfortable amount of crown turn on Pixel
  watches, and that clockwise counts up.
- Haptic feel of tick / phrase / round patterns, and that counting keeps up with fast tapping.
- Location on the watch: GPS fix time, phone-provided location while connected, permission dialog wording.
- The tile countdown rendering in the real tile renderer, and both tiles' look (the test renderer drops some styles).
- Complications on real watch faces (Samsung and Pixel faces), including midnight switching.
- Ongoing Activity icon on the watch face during an Adhan. (16 December 2026: seen on a Wear OS 6 emulator, the crescent at
  the foot of the face; a tap opens the Adhan screen.)
- The Adhan screen on a real watch (checked on a Wear OS 6 emulator only, 16 December 2026, where the full-screen intent is
  never launched and the heads-up of the vibrating notification leads to it): whether Samsung's Wear OS opens it from the
  full-screen intent and wakes the screen, how its heads-up looks and whether it shows Stop, what its Bedtime and
  theater modes do (on the emulator theater mode silences the Adhan and its vibration for apps, through Android's own
  app permissions, and shows no heads-up; Minhad does not get round that, and its history records the alert as
  quiet, "muted by theater mode" (`AdhanService.mutedByTheater`; until 16 December it said PLAYED with vol=0); before the first unlock after a restart the Adhan sounds at its time and vibrates, but the PIN pad comes
  first on a raised wrist, not the heads-up), and which of a Galaxy watch's buttons reach it (the Back
  key is the system's: it puts the screen away; an extra button stops the Adhan).
- "Sync with phone" round trip and "Noor for your phone" opening the browser on the phone.
- Battery: sensors only on the Qibla screen, keep-screen-on capped at 3 minutes, no periodic wakeups added.
- 0.35, installed from the phone: whether Samsung's Wear OS shows the "Install unknown apps" page for Minhad (if not,
  the watch opens Minhad's app info page instead, and the update over Bluetooth may need Android's confirmation each
  time or be refused); whether Android lets the update go through without a confirmation; how long 12 MB takes over
  Bluetooth; and the Wi-Fi install against a Galaxy Watch's Wireless debugging (its pairing dialog, its service
  discovery on a home router, the watch's Wi-Fi going to sleep part way).

## Not done (deliberately or for later)

- No ambient (always-on) mode for the app itself; the watch face shows the time when the screen dims.
- The tile countdown is omitted when Arabic-Indic digits are chosen (the tile renderer formats numbers its own way), and
  (0.35) when Western digits are chosen on a watch whose own language writes other digits (Arabic, Bengali...): the
  renderer formats live numbers in the watch's language, so the line says "Next" rather than show the other digits.
- Per-prayer sound choice and imported sounds are set on the phone; the watch's own setup offers one sound for all prayers.
- No dhikr sync to the phone (counts stay on the watch by design).

## Credits

- Watch icons for settings, location, city, search, sync, undo, more, phone, watch, bell, check, reset, vibrate,
  calendar and the arrow (0.25) are Google's Material icons (Apache License 2.0). The prayer-bead, Kaaba and crescent
  marks, and 0.25's globe, clock, number sign and speaker, are Noor's own.
- Place names: GeoNames (CC BY 4.0), as on the phone.
