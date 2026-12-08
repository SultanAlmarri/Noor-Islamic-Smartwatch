# 0.35: the Watch page for every watch, an obvious way into the editor, more of Minhad Studio

The owner, 7 December 2026: "when I go to the Galaxy Watch section, I don't know why it's still called Galaxy Watch.
It shouldn't only be made for the Galaxy Watch ... it's not obvious that I have to click the watch face in order to go
to the editor. I want it more intuitive. As for the editor, it's not bad. But it can definitely be improved ... adding
more options ... And the presets."

## Every Wear OS watch

- The page and its Settings row are called **Watch** (الساعة, and in each of the nine Beta languages). The search
  words (`kw_watch`) still find it by "Galaxy", "Pixel" and "Wear OS".
- The words for a phone without a watch's app name the three companion apps (Galaxy Wearable, Pixel Watch, Wear OS),
  not Samsung's alone: `watch_no_wear_os`, `watch_none_body`, `watch_no_store`, the guide's `guide_pair_body`; "the
  Galaxy Watch page" in the guide and in the Studio's "unsupported" message became the Watch page.
- The store button is **Get <the phone's companion app>** (`watch_get_companion`; `watch_get_wearable` went): on a
  Samsung phone Galaxy Wearable (`com.samsung.android.app.watchmanager`), on a Pixel the Pixel Watch app
  (`com.google.android.apps.wear.companion`), on any other phone Google's Wear OS app (`com.google.android.wearable.app`):
  `WatchScreen.kt`, `WatchCompanion.of(Build.MANUFACTURER, Build.BRAND)`.
- Left as they were: the watch's "Samsung Health" words (`wear/.../strings_health.xml`): the heart rate and steps
  come from Samsung Health's complications where it is installed and from the system's otherwise, and those words are
  shown on every maker's watch. Making them say "your watch's health app" where Samsung Health is absent is a wear
  change for the lead to decide. The guide's developer-options step (`guide_dev_body`) is still told in Samsung's
  menu names (item 10, the one-button install, rewrites the guide).

## The way into the editor (after Apple's Watch app)

`StudioCard.kt`. The watch on the page now looks touchable and says what a touch does:

- a gold pencil badge on its case (at half past four; mirrored in Arabic);
- pressed, the watch gives (`pressScale` 0.97) and a gold ring lights round its screen;
- under it the face's own name ("Horizon"), then whether the watch shows it, then two buttons: **Edit face** (pencil)
  and **All faces** (grid);
- a touch on the watch or on Edit face opens the editor on that face at once (route `watch/studio/edit`, Customise,
  `StudioScreen(startCustomising = true)`); Done and Back there return to the Watch page (`doneLeaves`). All faces opens
  the gallery (route `watch/studio`, as before).
- Before the watch is set up (the small card), one quiet button, "Design your watch face", with the pencil.

## Minhad Studio

- **Gallery**: a grid button on its bar opens **All faces**: every face (presets and one's own) as live small faces,
  three to a row, the one in view ringed in gold; a touch turns the gallery to it (`StudioHome.kt`, `FaceGrid`).
- **Nine presets** (the five of 0.32 first and unchanged, then four): **Night** (the Moon tonight over the Hijri day,
  a large time, the next prayer, over stars), **Mosaic** (classic hands and quarters over a geometric star pattern,
  the Hijri date, the Moon), **Daylight** (the Sun's arc, the day's dial round the edge, copper), **Pilot** (bold hands,
  bars and seconds, the prayer gauge and the battery, ember). On 29 November the owner asked for "exactly five
  excellent presets"; the lead's 0.35 brief asked for 8 to 10. Going back to five is one line (`FaceTemplates.all`).
- **New options** (all drawn by `face`'s `FaceRenderer`, so the phone's picture is the watch's face):
  - the **Moon** as an element: today's Moon from the app's own engine (`astro/Moon.kt`: the lit fraction and the
    angle of its bright limb, at the watch's place, Makkah before it has one) with the day of the Hijri month (the
    user's Hijri adjustment applied); three forms by place (a disc over the day; side by side; the disc and the date);
  - backgrounds **Stars** (150 fixed stars, brighter toward the rim, a few in the accent) and **Geometric** (an
    eight-pointed khatam lattice in the accent, faded toward the centre); 
  - marks **Bars** (twelve batons, the quarters wider, twelve in the accent) and **Quarters** (12, 3, 6, 9 in the
    face's digits, lines at the other hours; numerals' rules: the places above and below the centre must be empty);
  - four colour sets: **Ruby**, **Sage**, **Copper**, **Ivory** (fifteen in all). The Dial tab shows grounds and marks
    as rows of three.
- **Older watches**: everything above but the colour sets is format level 3 (`FaceDesign.LEVEL = 3`, `v=3`). A 0.34
  watch decodes such a design without failing: an unknown ground is black, unknown marks are none, the Moon's place
  is left empty; the phone says the watch needs updating (`StudioStatus.UPDATE_LEVEL`). The WFF export (pushed face)
  draws stars and pattern as the gradient and leaves the Moon out, with a note (`FaceWff.kt`). **The watch app must be
  rebuilt and released with 0.35** for the watch to draw them.

## Live on the watch

The owner, 7 December 2026: "anytime I change the watch face in the editor, it would be a simple click and boom ... it
would update on my watch in real time. I don't want any hassle."

- While the editor is open and a watch in reach shows the Studio face and reads the design's format (`liveOn`), every
  change (an edit, Undo, Redo, a preset chosen) goes to the watch by itself: 400 ms after the last touch, the design in
  hand then and only that one, the same urgent DataItem with its stamp as "Show on my watch" sends (`LiveSender` in
  `StudioLive.kt`, used by `StudioViewModel`). One send at a time; a send under way is not cut off, and what changed
  meanwhile follows it. Closing the editor drops what is still waiting.
- The bar at the foot says **Live on your watch**, small, with a dot: green once the watch has reported the latest
  stamp back (its report arrives through the Data Layer listener at once), grey while a change is on its way. The
  button reads "On your watch" (quiet). A live send that fails says nothing: the next change, or the button, sends
  again. What needs the user (heart rate to allow, an update) is said as before.
- Not live (no watch in reach, or the watch shows another face): as before; **Show on my watch** sends and opens the
  watch's face page, where Android asks to confirm the change of face.
- Tested: `StudioLiveTest` (a run of changes is one send of the last; a send under way is not cut off and the latest
  follows it; closing drops what waits; when it is live; the line's states), with the waits held by the test, not a
  clock. **Not tested with a watch**: how quickly the Data Layer delivers to a real watch, and that the face redraws at
  once there, are unverified.

## Bug hunt C11: the Watch page's messages

- **"Sync failed" stuck**: it was a Boolean that outranked "received" for every watch until the next manual sync.
  Now the failure's time is kept, and a watch whose receipt is later says it received the settings
  (`syncFailedShows`).
- **"Sending" when nothing was sent**: "Send the face" recorded a pending send when the face's page on the watch opened
  even if the face itself was not sent. Now the page opens only after a send, and only a send reads as sending.
- **"No Wear OS" flickered**: one failed look among good ones showed the "no Wear OS" card for 15 s. Now up to two
  failed looks in a row after a good one are not shown (`WatchSetup.Steady`); a phone without Wear OS says so at once.

## Tests and pictures

- `core/prayer`: `FaceDesignTest.anOlderWatchDrawsTheNewOptionsWithout`, `theMoon` (the Moon is the engine's, its day
  the Hijri day, nearly full on days 13 to 16 and nearly dark on days 28 to 2 over sixty days, Arabic-Indic digits),
  `presetsSpeakTheFirstFormat` (nine presets, the first five unchanged, level 3 only where it is used);
  `FaceGoldenTest` keeps the 0.33 export of the first five byte for byte.
- `app`: `WatchPage035Test` (C11 and the companion app), `StudioLiveTest` (live sending), `Studio035DesignTest` (pictures: every preset, the grid, the
  new options, an older watch; English and Arabic, dark and light: `app/build/design/studio035`);
  `StudioPresetRenderTest` draws the nine through `FaceRenderer` in four language and digit combinations, day and
  night, active and always-on, and checks text stays inside the round screen and never overlaps.
- The contact sheet: `docs/briefs/035_watch/`.
- Software renders and unit tests only: **nothing was run on a phone or a watch.**
