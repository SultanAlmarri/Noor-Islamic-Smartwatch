# 0.32: the Galaxy Watch page, its install guide, and Minhad Studio

The owner, 29 November 2026, with 0.31.0 on his phone (Galaxy Watch 5 Pro on his wrist), three things. Made on the
owner's PC in the worktree `h-studio` (branch `fix/032-studio`, from `main` at 22889bc). **Nothing here has been run on
his phone or his watch**: what was checked, and how, is said under each item.

## 1. "Alerts ring on" opens "Devices and silent mode"

**The owner:** "When I click Galaxy Watch and then I click the button on the bottom that says Alerts ring on, it should
take me to the page that says Devices and silent mode ... immediately, without having me to click that again. And then
I can choose the phone or watch or both."

**Before (0.31):** with a watch that has Minhad and the alerts on, the row was a segmented Phone | Watch | Both on the
Watch page itself; otherwise it opened the Adhan tab's first page (as a tab switch).

**Now:** in every state the row ("Alerts ring on   Both ›", or "Prayer alerts   Off ›" while the alerts are off)
opens the Adhan tab's "Devices and silent mode" page directly, pushed over the Galaxy Watch page; its back chevron and
the system's Back return to the Galaxy Watch page, and the Settings tab stays lit (the page is in Settings' stack).
The segmented control is gone from the Watch page (`WatchActions.alertDevice`/`setAlertDevice` and
`WatchViewModel.setAlertDevice` removed): the choice lives on that page alone.
- Route `adhan/devices` (`Routes.ADHAN_DEVICES`, `MainActivity.kt`): `AdhanScreen(..., onLeave = { popBackStack })`.
- `AdhanScreen`: one new parameter, `onLeave`. Given, the screen starts on its page 1 ("Devices and silent mode"), its
  back goes to `onLeave` (the in-tab `BackHandler` is off, so the system's Back pops the route), and the page carries
  the alerts' own switch at its top ("Prayer alerts"): reached from the watch page the alerts may be off altogether, and
  a choice of devices for alerts that will not sound would be a dead end. Turning it on asks for the notification
  permission exactly as the Adhan tab's switch does. On the Adhan tab itself the page is unchanged (`83_...` render).

**Checked:** `TabReselectTest` (the whole app in Robolectric, driven through its real navigation): Settings → Galaxy
Watch → the "Prayer alerts" row → "Devices and silent mode" with Phone, Watch, Both, the alerts' switch and "Play in
silent mode", and not the Adhan tab's first page ("Alert history" absent) → Back → the Galaxy Watch page again → the
Settings tab → Settings' first page. `ScreenshotTest`: `104_adhan_devices_from_watch_en.png` (the page opened from the
watch page; asserts the switch is there), and the Watch page renders 18–24 with the row as a plain row. Seen on my
emulator: see the end.

## 2. No outside links: the install guide is a page of the app

**The owner:** "I don't want any button in my app to take you to an outside link. Why is it when I press How to put
Minhad on your watch, it takes me to github.com? GitHub is private, that doesn't make sense."

**Now:**
- `INSTALL_GUIDE` (the GitHub URL of docs/INSTALL.md) is gone. "How to put Minhad on your watch" (no watch, or Wear OS
  missing) and "Open the install guide" (step 1 on a copy not from the Play Store) open `watch/guide`
  (`WatchGuideScreen`, `ui/watch/WatchGuide.kt`), in English and Arabic.
- The guide: a drawn picture at the top (a phone and a round watch joined by a dotted line, the crescent on both, in
  the theme's colours), one sentence on why a computer is needed until Minhad is on Google Play, then six steps, each a
  card with its sign on a small sky (the app's `IconTileLook`, larger) and a gold number: pair the watch (with the
  "Get Galaxy Wearable" store button); developer mode on the watch; ADB and wireless debugging, and Pair new device;
  the two files on the computer; the three `adb` lines in a dark box, left to right in both languages, with example
  numbers and a note on the two different ports; open Minhad on the watch. Then: turn wireless debugging off again;
  once on Google Play this becomes one button; Done. Content from docs/INSTALL.md ("Watch").
  **Not checked:** the Samsung menu names in step 2 ("About watch → Software information → Software version", tapped
  five times) are One UI Watch's as I know them, not read off his watch; INSTALL.md did not have that step.
- "Get Galaxy Wearable" opens the phone's store app only (`market://details?id=com.samsung.android.app.watchmanager`).
  Until 0.31, when no store app answered it fell back to Google Play's web page; now it shows a short message ("Open
  your phone's app store and search for Galaxy Wearable.") instead (`openWearableInStore`).
- Strings in their own files (`values/strings_watch032.xml`, `values-ar/strings_watch032.xml`).

**Checked:** `WatchGuideTest` (Robolectric render, English and Arabic, `102_watch_guide_top_*`, `103_watch_guide_commands_*`:
six steps, no web address anywhere, the language rule with product names and the typed commands allowed, Done goes
back); `NoWebLinksTest` (no `http://`/`https://` in any source of `ui/watch/` and `ui/watch/studio/`; every
`ACTION_VIEW` there is `market://`).

**Other outside links in the phone app** (searched: `ACTION_VIEW`, `Uri.parse("http…")`, `https://` in `app/src/main`,
strings included), for the lead, not changed here:
- `ui/adhan/SoundLibraryScreens.kt:188-189`: in the sound library's credits, "Source" and "Licence" open each
  recording's source page and its licence (Wikimedia Commons, Freesound, Creative Commons) in the browser. Note: CC BY
  asks for a link or URI to the source and licence; showing the address as text would still meet it.
- Not links (no button opens a browser), listed for completeness: `data/TimetableUpdater.kt:44` (Singapore's MUIS
  timetable from data.gov.sg), `data/WorldStore.kt:179` (place search, photon.komoot.io; its User-Agent at line 200
  names the GitHub repository), `ui/location/TileMap.kt:73-76` (map tiles, ArcGIS). `data/WatchSetup.kt:94` opens the
  Play Store app on the watch (`market://`).

## 3. Minhad Studio: more intuitive, a Sport face, many more designs

**The owner:** "The section for the watch, I feel like it could be more intuitive. There should be better options, and
the editor should be fairly improved. Add a sport watch preset as well, and many more designs, and just make it more
intuitive. The Minhad Studio."

### The editor (`ui/watch/studio/StudioScreen.kt`)

Until 0.31: a preview that scrolled away, a row of seven place chips ("Top edge", "Above the centre"…), and five
panels behind chips (Designs, Style, Dial, Always-on, "Options"), one shown at a time. Now:
- **The face stays in view.** The live preview (the watch's own renderer, to the second) is held at the top under the
  page's bar, about a quarter of the screen high, with Undo, Redo and **Reset** (back to the preset or saved design it
  started from, as one more step that Undo takes back) and Active | Always-on beside it, the design's name and the hint
  under it. Everything below scrolls under it, so every change shows at once where the eye already is.
- **One page of plainly named sections**, in the order they are used, instead of hidden panels:
  - **Designs:** the presets as large cards, swiped one at a time (a pager with the neighbours peeking, a row of dots,
    "Design 2 of 18" for TalkBack); each card the face itself, its name and one line saying what it is; the one in use
    marked with a green tick; a touch puts it on the preview (undoable), and the gallery follows the design in use.
    Then **My designs** and "Save design".
  - **On the face:** the seven places as a list in the order they stand on the face, each row the element's sign and
    name with the place under it ("Add" for an empty place); a touch opens what goes there, its size, colour and touch,
    at the top of the list, right under the face (the list scrolls up to it). The face itself still opens a place on a
    tap and moves an element on touch-and-hold.
  - **Colours and font** (11 palettes, the three colours and the background's, background, font), **Hands and dial**
    (hands, marks, round the edge, seconds), **Always-on**, **Language and numbers** (was "Options").
- **The watch's answer, clear:** the line over the button has a dot (green: the watch shows this very design; gold: you
  changed it since; red: it failed or cannot run there), "Your changes are not on your watch yet." when changed, and
  once the watch shows it unchanged the button itself says "On your watch" with a tick, in the quieter kind (a touch
  sends it again).
- Strings in their own files (`values/strings_studio032.xml`, `values-ar/strings_studio032.xml`).

### Presets (`core/.../face/FaceTemplates.kt`): 7 → 18

In the gallery's order (new ones in bold): Horizon, **Sport**, Minimal, Dial, **Sport dial** (`tpl_chrono`),
**Countdown**, **Classic**, **Traveller**, **Mono**, **Crescent**, **Pilot**, **Desert**, Day dial, **Daylight**,
Timetable, **Bloom**, Sun, Kufi. Four palettes added: Lime (`volt`), Ember, Ocean, White (`mono`).
- **Sport:** black, the time large in Plex Bold with seconds, the countdown to the next prayer large in a
  high-contrast lime, the next prayer and its time above, the date, the battery, the prayer ring; always-on the time
  and next prayer as outlines. **No heart rate or steps:** the face's renderer has no such data (the watch app reads no
  body sensors and holds no permission for them; adding them would mean new permissions and sensor code on the watch),
  so, as asked, it is sporty in layout and contrast with the prayer data. **Sport dial:** bold hands over minute marks,
  ember orange, the prayer gauge and battery as two sub-dials.
- Others: Countdown (the time left to the next prayer is the face), Classic (numerals, classic hands, both dates),
  Traveller (Qibla bearing, the day's dial round the edge), Mono (white on black, heavy figures), Crescent (Hijri date
  first), Pilot (slim hands, gauge and Qibla), Desert (hands over the night dunes), Daylight (the Sun's arc over the
  time), Bloom (rose, the next three prayers side by side).

**Compatibility with the watch.** Every new preset is built only from what the format of 0.18 (`v=1`) already has:
existing elements, hands, marks, edges, backgrounds, fonts and always-on looks, with their own colours (colours travel as
ARGB). So a watch running any earlier Minhad with the Studio face decodes and draws each preset exactly as this one
does; the format and `FaceDesign.VERSION` are unchanged, and no new enum value was added. Locked by
`FaceDesignTest.presetsSpeakTheFirstFormat` (0.31's keys and values written out in the test; a later preset that needs
something new fails it until it is gated on the watch's version). The watch only uses `FaceTemplates.DEFAULT`
(Horizon, unchanged) before a design arrives, so **no change in `wear/`** was needed.

**Bug fixed on the way** (`FaceData.kt`, `FaceText.date`): an English face with Arabic-Indic digits wrote its date in
Western digits ("Mon 16 Nov"); now "Mon ١٦ Nov". Locked by `FaceDesignTest.englishWithArabicIndicDigits`.

### Checked

- `StudioPresetRenderTest` (new; Robolectric, the shared `face` renderer, 450 px round = the Galaxy Watch 5 Pro, 1.0x):
  every preset in English and Arabic, each with Western and Arabic-Indic digits, at 14:09 and 02:41, active and
  always-on (288 pictures). Checked on the texts actually drawn: the language and digit rules; every text's ink inside
  the round screen (within 98.5 % of the radius); no text drawn over another; the face not blank; always-on lighting
  less than the face and under 15 % of the screen. Pictures: `app/build/design/studio032/` (`<preset>_<en|ar>[_aod].png`,
  contact sheets `sheet_en.png`, `sheet_ar.png`, `sheet_en_aod.png`, `sheet_ar_aod.png`, `sheet_en_night.png`).
- `StudioRenderTest`, `FaceDesignTest`, `FaceWffTest` cover the new presets too (they iterate `FaceTemplates.all`).
- `StudioEditorTest` (updated for the new layout, same checks): choosing an element through the "On the face" list,
  undo, Reset, choosing Sport in the gallery, each section, the send states (and "On your watch" when showing), the
  language rule on every text and label; renders `app/build/screenshots/90`–`100_studio_*`.
- I looked at every contact sheet and the editor's renders myself. My judgement of looks is not the owner's: compare on
  the phone.

## The Galaxy Watch page as a whole

- The order stays (the user's face; the watch's set-up steps, or the empty state; the alerts row). Wording unchanged
  except the row's behaviour.
- Fixed: while the watch is still being set up, the Studio card under the steps had no button at all (only the picture
  opened it, which nothing said); it now has a quiet text button "Design your watch face" (`StudioCard`, compact).
- Not changed, worth the lead's eye: when one of the pushed Minhad faces (not the Studio face) is in use, the page's
  large watch still shows the Studio design (0.25's choice), while step 3 says the other face is in use.

## Seen on an emulator

My own Android 14 emulator on the PC (AVD `h-studio`, the PC's graphics card; a debug build; no watch paired, so the
page was in its "Set up your watch first" state, alerts off). Galaxy Watch page → "Prayer alerts   Off ›" opened
"Devices and silent mode" at once (the alerts' switch, Phone | Watch | Both, silent mode, My sounds); Back returned to the
Galaxy Watch page. "How to put Minhad on your watch" opened the guide (scrolled to its end: the commands box, step 6,
Done). "Design your watch face" (the new quiet button) opened the Studio in the light theme; the gallery swiped card by
card and a touch put that design on the preview. Not exercised there: anything with a real watch (sending, the
watch's status line), the store button (the emulator image has no Play Store).

## Tests

On the PC through `tools/pc/gradle.sh`, final code: `:core:prayer:test` 199 (4 skipped by design), `:app:testDebugUnitTest`
229, `:wear:testDebugUnitTest` 44; no failures. Release builds were not made (not asked of this branch).

**Not tested anywhere:** the owner's phone and watch. In particular: the new presets on the Galaxy Watch 5 Pro's own
screen and always-on, the Studio's feel on his phone (scrolling under the held preview, swiping the gallery), the
Samsung menu names in the guide's step 2, and the store button on a phone without Galaxy Wearable.
