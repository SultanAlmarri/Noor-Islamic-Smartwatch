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

## 3. Minhad Studio: more intuitive, five presets, a Sport face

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
    "Design 2 of 5" for TalkBack); each card the face itself, its name and one line saying what it is; the one in use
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

### Presets (`core/.../face/FaceTemplates.kt`): five

A first pass of this branch went from 7 presets to 18. The owner then asked (29 November 2026): "For the watch, I want
only 5 presets ... the 5 presets should be very good ... One will have a sports watch, with the heart rate and the
footsteps." The gallery now holds exactly five, one of each kind, in this order:

1. **Horizon** (`tpl_horizon`, Minhad's signature, the default): the time, Hijri and Gregorian dates, the next prayer and
   its countdown over the night dunes, the prayer ring. Unchanged: it is the face most people already have.
2. **Minimal** (`tpl_minimal`, clean modern digital): the date small and quiet over a large light time, the next prayer
   under it, the thin prayer ring; always-on the time alone. (The date is new to it; until 0.31 the time and the next
   prayer were all.)
3. **Classic** (`tpl_classic`, elegant analogue): numerals and classic hands in gold on deep night blue, the Hijri date
   over the centre and the next prayer under it; always-on the hands and the next prayer.
4. **Sport** (`tpl_sport`): heart rate at the top and today's steps at the foot (Samsung Health's, section 4), the next
   prayer, the time large in Plex Bold with seconds, the countdown large in a high-contrast lime, the prayer ring, on
   black; always-on the time and the next prayer.
5. **Timetable** (`tpl_timetable`, the prayer face): the time, all six of today's times with the next one lit, the Hijri
   date, the prayer ring. Unchanged.

Why these five: each answers a different wish (the face that is Minhad's own, a plain digital, a dress watch, sport,
the whole prayer day) and they differ at a glance (scenery; type alone; hands; heavy figures in lime; a list). The other
presets of 0.31 (Dial, Day dial, Kufi, Sun) are still in the code as `FaceTemplates.retired`: not offered, but a design
made from one (the draft, a saved design, the face on a watch) is a whole design in itself and draws exactly as before,
keeps its name, and Reset still finds where it started. Nothing is migrated or changed behind the user's back. The
eleven presets of the first pass never shipped and are gone. Every place, colour, font, the dial and always-on of each
of the five can be changed in the editor; the four palettes of the first pass stay as colour choices (Lime, Ember,
Ocean, White).

**Compatibility with the watch.** Horizon, Classic and Timetable use only what the format of 0.18 (`v=1`)
already has, so any earlier watch app draws them exactly. (Since the review, section 5: Minimal's extra-large stacked time
is level 2 as well; a watch app of 0.31 draws that time at the medium size, on one line.) Sport adds two elements, heart rate (`heart`) and steps
(`steps`): format level 2, written as `v=2` (`FaceDesign.level`; every watch app accepts any `v`). A watch app of 0.31
or earlier drops those two places (its decoder ignores elements it does not know, which `FaceDesignTest` has locked
since 0.18) and draws the rest; it never fails. Gated: the watch now reports the level it draws (`WatchReport.studioLevel`,
2 from this build; absent from older ones), and the phone's editor says "Update Minhad on your watch to show heart rate
and steps. The rest of the face shows already." when a watch with the Studio face reads less (`StudioStatus.UPDATE_HEALTH`).
Locked by `FaceDesignTest.presetsSpeakTheFirstFormat` (0.31's keys and values written out; only Sport may be level 2)
and `anOlderWatchDrawsSportWithoutTheNewPlaces`.

**Bug fixed on the way** (`FaceData.kt`, `FaceText.date`): an English face with Arabic-Indic digits wrote its date in
Western digits ("Mon 16 Nov"); now "Mon ١٦ Nov". Locked by `FaceDesignTest.englishWithArabicIndicDigits`.

### Checked

- `StudioPresetRenderTest` (new; Robolectric, the shared `face` renderer, 450 px round = the Galaxy Watch 5 Pro, 1.0x):
  the five presets and the four retired ones, in English and Arabic, each with Western and Arabic-Indic digits, at 14:09
  and 02:41, active and always-on, and Sport also without a heart rate or steps ("--" for each, checked) (160 pictures). Checked on the texts actually drawn: the language and digit rules; every text's ink inside
  the round screen (within 98.5 % of the radius); no text drawn over another; the face not blank; always-on lighting
  less than the face and under 15 % of the screen. Pictures: `app/build/design/studio032/` (`<preset>_<en|ar>[_aod].png`,
  contact sheets `sheet_en.png`, `sheet_ar.png`, `sheet_en_aod.png`, `sheet_ar_aod.png`, `sheet_en_night.png`).
- `StudioRenderTest`, `FaceDesignTest`, `FaceWffTest` cover the five too (they iterate `FaceTemplates.all`);
  `FaceDesignTest.heartRateAndSteps` (the texts, "--", digits), `StudioHealthWearTest` (watch: default sources with and
  without Samsung Health, numbers from each kind of complication data, touch areas following the design, the face
  page's permission button in English and Arabic, the report's level).
- `StudioEditorTest` (updated for the new layout, same checks): choosing an element through the "On the face" list,
  undo, Reset, the gallery following the design in use and Sport chosen from it with its "samples" line, each section, the send states (and "On your watch" when showing), the
  language rule on every text and label; renders `app/build/screenshots/90`–`100_studio_*`.
- I looked at every contact sheet and the editor's renders myself. My judgement of looks is not the owner's: compare on
  the phone.

## 4. Sport: heart rate and steps from Samsung Health

**The owner:** "One will have a sports watch, with the heart rate and the footsteps", then: "for the footsteps and heart
rate, I wanted to use the Samsung Health app. So it would register everything on Samsung Health."

**How.** Minhad measures nothing. The Studio face (`wear/.../studio/StudioFaceService.kt`, an AndroidX
`WatchFaceService`) now has two complication slots, heart rate (id 101) and steps (id 102) (`wear/.../studio/HealthSlots.kt`).
Their data comes from Samsung Health's own complications, so Samsung Health goes on measuring and recording exactly as
it does now; Minhad only shows the number it publishes.
- **Default sources** (`DefaultComplicationDataSourcePolicy`): primary, Samsung Health's complication for steps / for
  heart rate; fallback, the system's step count (`SystemDataSources.DATA_SOURCE_STEP_COUNT`) and, on Wear OS 4 and
  later, heart rate (`DATA_SOURCE_HEART_RATE`). Type SHORT_TEXT; the slots also take RANGED_VALUE, GOAL_PROGRESS and
  images.
- **Which Samsung Health components: not written in, and not verified.** Samsung does not publish its complication
  sources' names, and I did not download Samsung Health's APK to look (a file from an untrusted source). So the face
  asks Android, when it starts, which complication sources the package `com.samsung.android.wear.shealth` offers (the
  services answering `android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST`; a `<queries>` entry
  for the package in the watch's manifest), and takes the one whose class name contains "step" for steps and "heart"
  (or an "hr" word) for heart rate. It writes what it found to the watch's log (tag `MinhadStudio`, "Samsung Health
  complication sources on this watch: …"), so the names can be read off his watch with `adb logcat -s MinhadStudio`.
  If none matches, the system's sources are the defaults. **Unverified until run on his Galaxy Watch 5 Pro**: no
  emulator has Samsung Health.
- **Caveat from Google's documentation** (androidx `SystemDataSources`): since Wear OS 5, the system's step-count and
  heart-rate sources serve a face that is not built in Watch Face Format with an icon only, not the number. So the
  fallback may show "--" on his watch; Samsung Health's own complications are the way to the numbers. Whether Samsung
  Health serves its numbers to an app-drawn face like this one is also unverified.
- **The user's choice:** both slots can be changed in the watch's own face editor (touch and hold the face →
  Customise). The default applies only to a slot never set.
- **Touch:** a touch on the heart rate or steps opens Samsung Health (the complication's own tap action). The slots'
  touch areas follow where the design draws the two numbers (a `ComplicationTapFilter` reading the current design), so
  a touch elsewhere, or on a design without them, never goes to Samsung Health. Their bounds for the watch's face
  editor are the places Sport gives them (top edge, bottom edge).
- **Permission:** none for body sensors or activity. Only the standard one a watch face needs to receive another app's
  complication data, `com.google.android.wearable.permission.RECEIVE_COMPLICATION_DATA`, asked on the watch's face page
  (Settings → Watch face: "Show Samsung Health on the face"; refused for good, the button opens Minhad's page in the
  watch's settings). The watch reports it (`WatchReport.healthAllowed`) and the phone's editor says where to allow it
  (`StudioStatus.ALLOW_HEALTH`).
- **No number yet:** "--" in the quiet colour, for each. The face takes a short text's whole number ("72", "6,480",
  "٦٬٤٨٠", "72 bpm"), or a range's or goal's value; an icon, no data, a refusal or an abbreviation like "6.4K" shows
  "--" (an abbreviation is not a number the face can stand behind). A heart rate outside 25–250 is not shown. The
  numbers are written in the face's digits and language ("bpm"/"ن/د", "steps"/"خطوة").
- **The phone's preview** has no wrist: it shows sample numbers (72 and 6,480, `FaceHealth.SAMPLE`) and says so under
  the preview and under the Watch page's watch: "Heart rate and steps here are samples. Your watch shows your own."
- A first attempt this afternoon read Health Services directly (passive monitoring, body-sensor permissions); it was
  removed entirely before commit, at the owner's word, in favour of Samsung Health's complications.
- In the WFF prototype (`FaceWff`), heart rate and steps are `[HEART_RATE]` and `[STEP_COUNT]`, which Watch Face Format
  reads itself.

**`wear/` files touched (for the lead's merge):** `src/main/AndroidManifest.xml` (the permission, `<queries>`),
`src/main/java/com/noor/wear/studio/StudioFaceService.kt` (the slots, the numbers, touches),
`src/main/java/com/noor/wear/studio/HealthSlots.kt` (new), `src/main/java/com/noor/wear/ui/HealthAccess.kt` (new),
`src/main/java/com/noor/wear/ui/StudioScreen.kt` (one item on the face page; the page's picture shows the last numbers),
`src/main/java/com/noor/wear/data/StatusPublisher.kt` (two fields of the report), `src/main/res/values/strings_health.xml`
and `src/main/res/values-ar/strings_health.xml` (new), `src/test/java/com/noor/wear/StudioHealthWearTest.kt` (new).
In `core/`: `WatchReport.kt` (`studioLevel`, `healthAllowed`), and the face files.

## 5. The "would Apple ship this?" review of the Studio (finished in a cloud session, 29 November 2026)

An independent review of the software renders listed what Apple would not ship. The fixes were started on the PC
(commit d86c0f2, "WIP (paused)") and finished in a cloud session (worktree `studio`). Each item, and where it stands.
**Where this section and sections 3 and 4 differ, this section is right**: the preset descriptions above are from before it.

Must:
- **Classic's always-on had no hour marks** (the hands alone). Fixed: an analogue face's always-on draws the twelve hour
  marks, dim, the quarters longer (`FaceRenderer.ambientTicks`; not with "Dimmed", which keeps the whole dial).
  Seen in `studio032/classic_*_aod.png` and `sheet_en_aod.png`.
- **The editor's status line was drawn over the chips.** Fixed: the bar at the foot (status line and button) is solid
  sky with a hairline over it, not a gradient over the scrolling controls. Seen in `95_studio_options_sent_en.png`.
- **The selected gallery card's ring hid the face's own ring.** Fixed: the gold ring goes round the card, not the face.
  Seen in `90_studio_en.png`.
- **The pinned preview was too tall** (nearly half the screen with the bar). Fixed: the preview stands beside its tools
  (name, Active | Always-on, Undo, Redo, Reset), 20 % of the height, 130–210 dp; the hint under it shows until the first
  change or place opened (`StudioRepository.hinted`).

Should:
- **Sport: heart rate and steps too small; seconds under "PM".** Heart rate (large, red) just over the time, steps
  (large, lime) just under it, the next prayer at the top edge and the countdown at the foot. The seconds now always sit
  on the line after the minutes; AM/PM goes to the other side, raised (`FaceRenderer.time`). The watch's two complication
  slots moved with them (`HealthSlots`: TOP and BOTTOM). Seen in `sport_en.png`, `sport_ar.png`.
- **Minimal looked like Horizon.** Minimal now has a voice of its own: the hours over the minutes, very large and light,
  the minutes in gold, the date above and the next prayer below, small, no ring (`ElementSize.XL`, offered only for the
  time in the centre, `FaceRenderer.stackedTime`). Format level 2 (above).
- **Timetable's rows too small.** The Hijri date left the foot, so the six rows take the space (`FaceGeometry`
  `CENTER_TALLER`), and the next one's highlight never runs past the round screen.
- **Undo, Redo and Reset need labels; Reset a confirmation.** Each has its name under its sign; Reset asks ("Reset this
  design?", Cancel / Reset design). In Arabic Redo and Reset were both "إعادة": Reset is now "الأصل" ("the original"),
  its dialog "إرجاع التصميم إلى أصله؟" (the owner may prefer other words).
- **Section headers inconsistent.** Two levels, one style each, for the whole page: a section's title (Designs, My
  designs, On the face, Colours and font, Hands and dial, Always-on, Language and numbers) in the title ink, SemiBold;
  under it each choice in the app's small capitals (`SectionHeader`), also inside the place's card. (The first try,
  capitals for both, gave "HANDS AND DIAL" over "HANDS".)
- **The Galaxy Watch page showed two times** (the page's watch telling the time, the picture of the chosen pushed face
  10:08 on 8 November). The pushed faces' pictures are drawn live by the face's renderer from the Studio designs they
  were made as (`FaceEditor.FacePicture`, `pushedDesign`); the gallery cards in the Studio too. The original 1.3.2 face
  is still its picture (it has no Studio design). Seen in `22_watch_done_night_en.png`.
- **"Both" on Devices and silent mode was grey, not gold.** The app's one segmented control (`Segmented`,
  `SegmentedColors`) now fills the chosen segment with gold and writes its label in the ink made for gold (DESIGN.md:
  gold means "can be acted on, or is chosen"). This changes **every** segmented control of the app, not only this page,
  and the Studio's Active | Always-on, which had a gold control of its own, is now that same control. A gold label on
  the old grey thumb was tried first and failed `SegmentedContrastTest` (3.3:1 on a sheet under the morning sky); gold
  fill with its ink passes it. Seen in `104_adhan_devices_from_watch_en.png`. Worth the lead's eye on the other screens
  with a segmented control (the screenshots were not all looked at).
- **The watch's pill button was cut by the round screen.** Inset 22 dp each side. Seen in the watch render
  `wear/build/screenshots/t12_faces_sport_allow.png`.
- **The wording "Minhad measures nothing".** Now "Lets the face show your heart rate and steps. Minhad only shows what
  Samsung Health records." (and the Arabic).

Also:
- **`FaceText.date` in English with Arabic-Indic digits** wrote the day in Western digits. Already fixed and locked on
  this branch before the review (`FaceDesignTest.englishWithArabicIndicDigits`: every preset, English with Arabic-Indic
  digits, no Western digit in any text; "Mon ١٦ Nov").
- A light face's always-on outline is thinner (`r × 0.0045`, was 0.006): at the size of Minimal's stacked time the usual
  outline lit as much as the filled figures, and `StudioRenderTest` (always-on lights less than the face) failed.
- `FaceDesignTest.defaultsAndTolerance` used `size:xl` as its example of an unknown value; "xl" is a size now, so the
  example is `size:xxl` (same check, still unknown).

**Tested (cloud session, Robolectric software renders and unit tests, nothing on a phone or watch):**
`:core:prayer:test` 201 (4 skipped by design), 0 failed. `:app:testDebugUnitTest` for `StudioEditorTest`,
`StudioPresetRenderTest`, `StudioRenderTest`, `SegmentedContrastTest`, `NoWebLinksTest`, `ScreenshotTest`,
`TabReselectTest`, `WatchGuideTest`: all passed (StudioEditorTest and StudioRenderTest run again after the last
changes, passed). `:wear:testDebugUnitTest --tests '*Studio*'` (`StudioWearTest`, `StudioHealthWearTest`): passed. I
looked at the renders named above myself. The whole app suite and the release builds were not run here.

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

No Wear OS emulator was used for section 4: the only Wear OS image on the PC is Wear OS 6, which counts as a watch
that launched with Wear OS 6, where the Studio face is switched off by design (WATCH.md); and no emulator has Samsung
Health.

## Tests

On the PC through `tools/pc/gradle.sh`, final code: `:core:prayer:test` 201 (4 skipped by design),
`:app:testDebugUnitTest` 229, `:wear:testDebugUnitTest` 45; no failures. `:wear:assembleRelease` built (with the
watch faces' validation step). The phone's release build was not made.

**Not tested anywhere:** the owner's phone and watch. In particular: the five presets on the Galaxy Watch 5 Pro's own
screen and always-on; Samsung Health's complications feeding the Sport face (their discovery, whether they serve
numbers to this app-drawn face, the touch opening Samsung Health, the RECEIVE_COMPLICATION_DATA dialog on One UI
Watch); the Studio's feel on his phone; the Samsung menu names in the guide's step 2; the store button on a phone
without Galaxy Wearable.
