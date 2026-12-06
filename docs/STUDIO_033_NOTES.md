# 0.33: Minhad Studio made again (the watch-face editor on the phone)

The owner, 30 November 2026: "the widget editor and the watch editor ... not really intuitive. I want you to see what's
easy for humans to use. Make it very intuitive and easy to use." (29 November: "the Watch section and Minhad Studio more
intuitive, with exactly FIVE excellent presets, all customisable": 0.32 delivered the five presets and one long page
under a small preview; he still finds the editor not intuitive.)

Branch `design/033-studio` (worktree `studio`). A redesign of the editor's layout and interaction only: the face's
renderer (`face/`), the design format and the five presets (`core/prayer/.../face/`) and the watch (`wear/`) are not
touched. **Nothing here has been run on a phone or a watch**: every picture is a Robolectric software render and every
check a unit test; what that leaves untested is listed at the end.

## 1. What was wrong with 0.32's editor (the critique)

Renders looked at: `app/build/screenshots/90_studio_en.png` … `100_studio_gallery_sport_en.png`, `96`–`98` Arabic (as
they were on release/033 before this branch), `/tmp/claude-0/editors_032.png`.

1. **The thing being designed is the smallest thing on the screen.** The watch is a 150 dp picture in a corner beside
   "Active | Always-on" and three small tools; the gallery card under it shows the same face larger than the preview one
   is editing. The eye lands on the gallery card, not on the editor.
2. **One page, seven sections, five screens long.** Designs, My designs, Save design, On the face (seven rows),
   Colours and font, Hands and dial, Always-on, Language and numbers. Choosing a face and changing one are mixed; nothing
   says which comes first; to change a colour one scrolls two screens, to turn the seconds off three, to set always-on
   four, and the page gives no map of itself.
3. **The instruction is a line of small grey print** ("Tap a place to choose what goes there; hold to move it") that
   goes away for good after the first touch. The face itself shows nothing of what can be touched.
4. **Choosing what a place holds covers the watch.** The card opens at the top of the list, the list scrolls up to it,
   and its row of choices runs off the side of the screen (five of fourteen in sight).
5. **A tap on a gallery card silently replaces the design one was working on** (Undo brings it back for that visit
   only). Looking is choosing.
6. **The words are the engineer's**: "Below the centre", "WHAT GOES HERE", "Round the edge", "The day's dial",
   "On touch", "Accent / Text / Soft", "Pixel shift", "Active" (for the opposite of always-on), "Marks".
7. **Choices that are shapes are offered as words**: hands "Classic / Slim / Bold", marks, the ring, the always-on
   looks, the fonts: chips to read, where a picture would answer at once.
8. **Whether the watch has the design is one grey line among the rest**, the same weight for "waiting", "one step left
   on your watch" and "this watch can never run it".
9. Two real faults found on the way (both fixed, section 6): after the app was closed and opened, a design changed
   since it was sent was shown as "On your watch"; and where a seconds switch lived ("Hands and dial") for a digital
   time was a guess.

## 2. Three concepts, rendered side by side

`app/build/design/studio033/concepts.png` (`StudioConceptsTest`; A is the real page, B and C are sketches built from the
app's real parts: the face's renderer, the page's sky, its buttons).

- **A. Two modes round one watch** (`concept_a_choose.png`, `concept_a_customise.png`, `concept_a_place.png`).
  Choose: the faces themselves, one to a page, with a name, one line and two buttons. Customise: the same watch moves up
  and is the editor; four tabs under it; a place opens as a sheet that never covers the watch.
- **B. One page** (`concept_b_one_page.png`): the watch held at the top, a strip of small designs under it, then the
  tabs and their content. One screen, one tap to another design. But it keeps what was wrong with 0.32: choosing and
  editing on one screen (a tap on the strip replaces the design being edited), the designs are thumbnails again, and the
  strip takes the height the editing needs: the list under the tabs no longer fits.
- **C. The watch alone** (`concept_c_watch_alone.png`): the watch as large as the screen allows and one row of choices
  at a time under it, the kind of choice changed by swiping, as on the watch itself. The most beautiful still, and the
  watch is truly the hero. But one row at a time hides the map (fourteen things a place can hold in one row that scrolls
  sideways is 0.32's fault again), which kind of choice one is on is small type, there is no room for words where
  words are needed (what the ring means, what always-on keeps), and a screen reader has nothing to hold on to.

**Chosen: A**, which is the lead's direction, with these arguments and four changes of my own:
- It is the only one in which someone who wants a good face and nothing else never meets the editor: swipe, one button.
- The watch is large in both modes, and it is one watch: it does not cut from a gallery picture to an editor picture,
  it moves (section 4).
- My changes to the direction: (1) **each face keeps its own changes**: a design left for another is not thrown away
  but stays on its page, marked "Edited" (the lead asked that nothing be lost on Back, rotation and process death;
  this adds "by looking at another face", which 0.32 lost and which a gallery makes more likely); (2) the tabs are the
  app's segmented control with **a sign over each word**, so four of them stay readable at 320 dp, at large type and in
  Arabic, and can be told apart without reading; (3) **Undo, Redo, Always-on and Reset stand beside the watch**, in the
  room a round watch leaves at its sides, each with its name, instead of in the bar or in a row that would cost the
  panel 60 dp; (4) what a place can hold is shown as **the watch's own drawing of each thing** in this face's colours
  and font, not as signs.

## 3. What was built

Files (new unless said): `ui/watch/studio/StudioHome.kt` (the page, its two modes, the gallery's words, the tools),
`StudioStage.kt` (the watch one edits on: places, tap, drag), `StudioPanels.kt` (the tabs and their four screens, the
small pictures), `StudioSheets.kt` (a place's sheet; own colours; language and numbers; the colour picker, moved here),
`StudioSend.kt` (the state at the button), `StudioNames.kt` (the words), `values/strings_studio033.xml` and
`values-ar/strings_studio033.xml`. `StudioScreen.kt` is now the page's door only (the view model's state handed to
`StudioHome`); `StudioPreview.kt` keeps `FaceCanvas` (the old `StudioPreview` composable is gone, replaced by
`StudioStage`). `StudioCard.kt`, `WatchScreen.kt`, `FaceEditor.kt`: unchanged (the Galaxy Watch page leads into the
Studio as before: its watch and its button).

### Choose (the gallery)
- One face to a page, in a drawn watch case, its neighbours showing at the sides; under it its name (28 sp), one line,
  and dots (a wider gap where one's own designs begin; "3 of 14" in words beyond twelve). Swipe, or tap a neighbour.
- Two buttons at the foot: **Customise** and **Set on my watch**. A tap on the watch itself is Customise too.
  When the page's face is already on the watch, "Set on my watch" becomes the quiet "On your watch ✓" and Customise
  becomes the gold one: one main action in each state.
- Looking is not choosing: swiping changes nothing. The design in use changes only by one of the two buttons.
- One's own designs come after the five, tagged "My design", with Rename and Delete under the name. Delete acts at once
  and says "Deleted “Friday” · Undo" for six seconds. A changed preset is tagged "Edited".
- A design that is neither one of the five nor saved (one of 0.31's presets, a saved design deleted while in use) has a
  page of its own after the five, so the design in use is never missing from the gallery.

### Customise
- **The watch is the editor** (`StudioStage`). Entering, every place is outlined softly, the free ones with a plus;
  after a second and a half the outlines fade and the face is itself (free places keep a faint plus); any touch brings
  them back. With the phone's animations off they stay, quietly: nothing is said by motion alone.
  - **Tap** a place: its sheet rises from the foot to just under the watch, the place ringed in gold on the watch.
  - **Drag** what a place holds onto another place: the piece lifts (grows a tenth, a shadow, a tick under the finger),
    the other places show as dashed targets, the one under the finger lights gold (a tick each), and on release the
    piece springs into it (a firmer tick) and the two swap. Touch and hold lifts too. The lifted piece is the face's
    own picture of that place, cut out, so it cannot look different from what the watch will draw.
  - Without a drag: every sheet has **Move to** with each other place (a small watch with that place lit, and its name),
    and for TalkBack every row of the list has the actions "Move to Top", "Move to Upper" …
- **Beside the watch**: Undo and Redo on one side, Asleep (a switch: how the face looks while the watch sleeps) and
  Reset (asks first) on the other, each a sign in a round of glass with its name under it.
- **One line under the watch**: on Layout, "Tap anything on the watch to change it. Drag to move it."; on a face with
  heart rate or steps, that the phone's numbers are samples (said once, where the numbers are); asleep, "This is how it
  looks while your watch sleeps."
- **Four tabs**, each one screen on the owner's phone:
  - **Layout**: the seven places top to bottom, each with a small watch showing where it is, what it holds (or "Add"),
    and its name. The same thing as the watch, in words: for a screen reader, and for the two places a wide time covers.
  - **Colours**: eleven sets as swatches of their colour, and one's own behind the twelfth; the background as four small
    faces; the font as the time drawn in each; and "Language and numbers" (a sheet of three segmented controls).
  - **Dial**: hands, hour marks, the ring, each choice a small face showing it; what the two rings mean, in one line;
    the seconds.
  - **Always-on**: the watch above goes to sleep while this tab is open; four pictures of this very face asleep each
    way; "You choose" lists what is on the face with a switch each; "Protect the screen" and "Outlined numbers".
- **A place's sheet** (`PlaceSheet`): **Show here**: every element as the watch itself draws it in this face's colours,
  font, language and digits, all fifteen in sight in a grid ("Nothing" clears the place); for words, the words; **Size**;
  for the time, **Show seconds**; **Colour** (the face's three, ten more, one's own); **A tap on the watch opens**;
  **Move to**. Done, Back, or a tap on the same place closes it.
- **Save** in the bar: "Name this design", asked on the page (`StudioAlert`), with a name already in the field ("My
  face 3", or the design's own) and the keyboard up. Reset asks the same way.

### The watch's answer, at the button (`StudioSend.kt`)
One state, always, made from what the watch reported and what the phone knows (`sendState`, a plain function with a test
of every case); the line over the button is a headline and, where there is one, the single step that mends it:

| State | Says | Button |
|---|---|---|
| a watch in reach, nothing sent | "Galaxy Watch5 Pro is connected" (green dot) | Set on my watch |
| no watch | "No watch connected" / "Your design is sent when your watch connects." | Set on my watch (works) |
| sending | | "Sending…", cannot be pressed twice |
| sent, no answer yet | "Sent. Waiting for your watch…" | Set on my watch |
| the watch shows it | | "On your watch ✓" (quiet; a touch sends again) |
| changed since | "Your changes are not on your watch yet." (gold) | Set on my watch |
| on the watch, another face in use | "One step left, on your watch" / "Touch and hold the watch face, then choose Minhad Studio." | Set on my watch |
| the watch's Minhad is old | "Your watch needs an update" / what to update | Set on my watch |
| heart rate not allowed yet | "Allow heart rate and steps" / "On your watch: open Minhad, then Settings, then Watch face." | Set on my watch |
| a watch that came with Wear OS 6 | "This watch cannot use Minhad Studio" / where its faces are (red) | disabled |
| sending failed | "Could not send" / "Wear OS did not answer on this phone." (red) | Try again |

On another page of the gallery than the design in use, only "connected" or "no watch" is said: what the watch reported
was about the design in use, not about the one being looked at.

### The words (English; the Arabic beside each in `values-ar/strings_studio033.xml`)

| 0.32 | 0.33 |
|---|---|
| Top edge, Above the centre, Centre, Below the centre, Bottom edge | Top, Upper, Middle, Lower, Bottom (each with a small watch showing the place) |
| WHAT GOES HERE | Show here |
| On touch: Nothing, Open Minhad … | A tap on the watch opens: Nothing, Minhad … |
| Round the edge: Nothing, Prayer ring, The day's dial | Ring: None, Next prayer, Whole day |
| Marks: None, Dots, Minutes, Numerals | Hour marks: None, Dots, Lines, Numbers |
| Active \| Always-on | (the watch awake) and a switch, "Always-on" |
| Always-on look: Dimmed design | While your watch sleeps, show: Everything, dimmed |
| Shown always-on | Keep showing |
| Pixel shift: Against screen burn-in. | Protect the screen: Moves the face a little every minute. |
| Outlines: Fewer lit pixels, longer battery. | Outlined numbers: Lights fewer pixels: saves battery. |
| Accent, Text, Soft | Highlights, Main text, Small text |
| Designs / My designs / On the face / Colours and font / Hands and dial | Layout, Colours, Dial, Always-on (tabs) |
| Save design | Save (in the bar; "Name this design") |

Arabic places keep 0.32's natural words (فوق الوسط، تحت الوسط) with الأعلى and الأسفل for the two ends. The owner may
prefer other words anywhere: they are all in the two string files.

## 4. Motion

`StudioMotionTest` writes stills at several moments (the test's own clock):
- **Choose → Customise** (`sheet_motion_mode.png`: 0, 80, 160, 260, 400, 700 ms): the watch is the same node in both
  modes (the pager's page); a layer moves it up and scales it with a spring (damping 0.86, stiffness 260); the
  neighbours fade; the gallery's words rise and fade in the first third; the tools, the tabs and their screen come up
  28 dp and fade in over the last two thirds. Back is the same film backwards and can be interrupted at any point.
- **The places** (`sheet_motion_places.png`): shown, then fading from 1.5 s, gone by 2.6 s.
- **A drag** (`sheet_motion_drag.png`: touched, lifting, lifted, on its way, over its place, let go, done).
- **A place's sheet** (`sheet_motion_sheet.png`): rises with a spring from the foot; the page under it does not move.
- Only transform and alpha on layers move. Measured in the test: the whole page is composed at most 6 times during the
  change of mode (some forty frames), not at all during a drag, and the watch a handful of times in sixteen moves.
- Haptics: lift (long-press), each place passed (a tick), drop (confirm); tabs and pictures tick as the app's controls do.
- Animations off (Android's "Remove animations", and the tests): the mode changes at once, the sheet appears at once,
  the places stay outlined, a drop is immediate.

## 5. The six tasks: taps in 0.32 and in 0.33

Counted from opening the Studio with Horizon in use, on the owner's phone (412 by 915 dp); a swipe of the gallery or a
scroll of the page counts as one gesture. Each new path is driven through the real page in `StudioEditorTest`.

| Task | 0.32 | 0.33 |
|---|---|---|
| Use the Sport face | 3 swipes, tap the card, tap Set on my watch = **5**; nothing says the card must be tapped | 3 swipes, Set on my watch = **4** |
| Make the time bigger | tap the time on the small preview, tap a size = **2** (if the grey line was read; else scroll to the list first: 3) | Customise, tap the time, tap a size = **3** (2 once customising) |
| Put the Hijri date at the top | tap the top of the preview, tap Hijri date (4th of a row that runs off the screen) = **2** | Customise, tap the top of the watch, tap its picture = **3** (2 once customising; or one drag) |
| Change the colour to green | 2 to 3 scrolls to "Colours and font", tap Emerald = **3–4** | Customise, Colours, the green swatch = **3**, no scrolling |
| Remove the seconds | 3 to 4 scrolls to "Hands and dial" (a guess for a digital time), tap Seconds = **4–5** | Customise, tap the time, Show seconds = **3** |
| Always-on shows only the time | 4 to 5 scrolls to "Always-on", tap Time only = **5–6** | Customise, Always-on, the picture "Time only" = **3**; the watch shows it asleep as one chooses |
| All six in one visit | about **21–24** gestures, 9 to 12 of them scrolls of a five-screen page | **15** (Customise once), none of them a scroll |

Honest reading: for the two things that were already one touch away in 0.32 (a place on the preview), 0.33 costs one tap
more when one starts from the gallery, because Customise is a step. What it buys: every task is three taps or fewer,
none needs a hunt down a long page, each starts from something in sight (the watch, or one of four named tabs), and the
person who only wants a face meets none of it.

The first-time walk ("reads nothing") through the renders, and what it changed: see section 7.

## 6. Changes outside the layout (for the lead's merge)

All in `ui/watch/studio/`; no change to `face/`, `core/`, `wear/`, `app/.../widget/`.
- `StudioViewModel` / `StudioRepository` / `StudioState`, additions only:
  - `StudioState.kept` and `StudioRepository.kept()/keep()/forget()`: a design left for another (`use`, or Undo/Redo
    across designs) while it differs from its preset or its saved form is kept under its id; the gallery shows it;
    leaving it unchanged forgets it. `delete` forgets too.
  - `rename(id, name)` (in place; also the design in hand, a kept copy and the steps of Undo) and `restore(design)`
    (Undo of a deletion), with `StudioActions.rename` / `.restore`.
  - **Bug fixed**: the design last sent is stored with its stamp (`sent_design`) and read when the editor opens. Until
    now `sentDesign` lived only in memory, so after the app was closed a design changed since it was sent was shown as
    "On your watch". Locked by `StudioLogicTest`.
  - `StudioRepository.save`: a new design's id is never one already saved (two saves in one millisecond could collide).
  - The screens helper's two behaviours are kept: a send under way cannot be started twice (the view model's guard, and
    the button is disabled and says "Sending…"); a name being typed survives a rebuild (`rememberSaveable`, now also for
    Rename; `StudioRestoreTest`).
- When a place's element is replaced, a size the new element does not offer (extra large, kept from the time) becomes
  Large. (0.32 kept "extra large" on anything.)
- Strings: the new ones in `strings_studio033.xml`; 0.32's that the page no longer uses are listed at the end.

## 7. Critique rounds on the renders

The first renders of the built page (`sheet_en.png`, `sheet_ar.png`, `sheet_states.png`, `sheet_light.png`, every
picture alone beside them) were looked at twice: as someone who opens the Studio for the first time and reads nothing,
and as a designer at Apple who has to sign it off. What each round found, and what was done.

**Round 1** (the first complete set of renders).
1. *The pictures of what a place can hold were cut*: "un 29 No", "Jumada al-Akhir", "6,480 step", the next prayer's
   line cut at both ends, the fonts' "PM" cut. A fixed window onto the face, narrower than the wider elements. A picture
   that is cut looks broken, and it is the first thing one sees in a place's sheet. **Now** each element is drawn once,
   alone on black, by the watch's renderer, the picture is cropped to what was drawn and fitted into its tile: every
   element whole (`ElementPicture`, drawn once per element and look, never per frame).
2. *The dial's pictures said nothing*: hands, hour marks and the ring were 48 dp faces in which "Dots", "Lines" and
   "Numbers", or "None", "Next prayer" and "Whole day", could not be told apart. **Now** every small face fills its tile
   (up to 76 dp), in Dial, Colours (background) and Always-on.
3. *"Galaxy Watch5 Pro is connected" stood over the button in every tab*, in the ink of the headings, taking the room
   the tab's list needed (the Dial tab's last row was under it). Nothing is wrong when a watch is connected. **Now** it
   is said quietly (smaller, secondary ink) in the gallery, and not at all while customising; anything the watch needs
   is still said, in full, in both modes.
4. *Two controls called "Always-on"*: the tab, and the switch beside the watch. Which is which? **Now** the switch is
   "Asleep" (Arabic السكون, as the line under the watch says "while your watch sleeps"), and TalkBack reads "Show how it
   looks while your watch sleeps".
5. *The list under the watch was cut hard by the bar at the foot*, a row's words halved. **Now** the tab's screen fades
   out over its last 20 dp (and its first 8, under the tabs): a mask on one layer, no blur.
6. *Each row of Layout carried three signs*: where the place is (the small watch), a sign for what it holds, and the
   chevron. The middle one repeated the words beside it. **Removed.**
7. *The places' outlines, with animations off, stood at 60%*: the face looked caged. **Now** 50%: still there (nothing
   is said by motion alone), quieter.
8. *The gallery's watch was smaller than the page allowed*, with an empty band between its words and the buttons.
   **Now** 82% of the column (was 74%).
9. *Contrast*: by day (the light theme) at night the page's sky is a dusky blue, and the greys of the words that stand
   on it read at 2.7–2.8:1 at its foot (`StudioContrastTest` found it). **Now** words on the sky use `onSky`: the ink as
   it is wherever it reads at 4.5:1, else the nearest colour towards the main text that does (the dark theme, and the
   light theme by day, are unchanged). The names of the pictures in a place's sheet are in the main text's ink (the
   grey read 4.4:1 at dawn). The tick on a chosen swatch is dark or white, whichever stands out more (white on the pink
   swatch read 2.1:1).
10. A fault found on the way: Undo after deleting one's own design brought it back with the changes it had been left
    with, as if they had been saved. **Now** it comes back as it was saved (`StudioEditorTest` holds it).

**Round 2** (the renders after round 1, and the fit test's first honest run).
1. *The pictures were whole but of every size*: "Minhad" filled its tile and shouted, "Today's times" was a speck.
   **Now** a picture is fitted, but never drawn larger than a face 2.4 tiles wide would draw it.
2. *Names cut on small phones*: "Night dunes" at 360 dp, "Time and next prayer" and "Everything, dimmed" at 320 dp
   (`StudioFitTest`). **Now** a picture's name may take a second line and every tile of its row takes the same height;
   the four always-on pictures stand two by two wherever four in a row would not leave each its two lines.
3. *"Save" in the bar was clipped at large type* (360 dp, text at 130%): a 50 dp button in a 56 dp bar. **Now** the
   app's compact text button (36 dp to see, 48 dp to touch), as a bar's action is on iOS.
4. *The gallery's watch and its words sat high*, an empty band under them, over the buttons. **Now** the group stands
   lower (0.6 of the free height above it, was 0.4): the eye goes from the face to its name to the buttons without a
   gap in the middle.

**Round 3** (the small phone, and the two questions; also: Reset's answer is gold, not red, since Undo takes it back, and
red read 3.7:1 on the question's pane).
1. *"Countdow-n"*: on a 320 dp phone the place sheet's grid had four columns and one-word names broke inside the word.
   **Now** a cell is at least 68 dp (growing with large type), three columns there, five on the owner's phone; and
   `StudioFitTest` fails on any one-word name that takes two lines.
2. *The two questions were Material dialogs*, in a window of their own: the system's grey card, not the page's glass,
   invisible to the renders that are judged (a window capture cannot see another window), and, with a text field in
   them, impossible to run under Robolectric (see section 8). **Now** "Name this design" and "Reset this design?" are
   asked on the page itself (`StudioAlert`): the page dimmed, a pane of its own glass in the middle, raised over the
   keyboard, the answers at its foot, Back or a touch beside it for Cancel, the page hidden from TalkBack while it is
   asked; the name's field takes the focus as it opens, so the keyboard comes with it, as on iOS. Rendered:
   `edit_save_en/ar.png`, `edit_reset_en/ar.png`.

## 8. Tests

All Robolectric (software rendering, JVM), run on this branch with `--tests '*Studio*'` plus the app's contrast and
wording checks; results at the end of this section. Every class has one `@Test` (the app's rule: one DataStore per
process), except `StudioContrastTest` (two, no DataStore).

| Test | What it holds |
|---|---|
| `StudioLogicTest` (new) | The view model: nothing is lost (a left design keeps its changes on its page, across closing the app; Undo/Redo across designs; Reset; save, rename everywhere, delete and restore; the design in hand deleted keeps a page; an 0.31 preset in hand has a page); the design last sent survives closing the app, so a design changed since is not said to be on the watch (the bug of section 6, fails without the fix); `sendState` for every combination of what the watch reported, a watch in reach or not, a send under way, changes since, another page of the gallery. |
| `StudioEditorTest` (rewritten) | The page used as a person uses it, English and Arabic: the six tasks of section 5 by their counted touches (swipes, the watch touched at a place, the sheet, the tabs), and everything 0.32 could do reached once (size, colour, a tap's action, Move to, Words, Nothing, a drag that swaps two places, Undo/Redo, the list's rows, palettes, background, font, own colours, language/digits/clock, hands, marks, ring, seconds, the always-on looks and "You choose", Protect the screen, Outlined numbers, Reset with its question, saving with a suggested name, rename, delete and its Undo (as saved: round 1's fault), every state at the button); no text of the other language on any screen; the page composed at most twice for a move. Writes the Studio's shots in `build/screenshots` (section 10). |
| `StudioRestoreTest` (new) | After Android rebuilds the screen (`StateRestorationTester`): still customising, on the same tab, and the name being typed is still in its field and is what is saved (the screens helper's fix, kept). |
| `StudioFitTest` (new) | Ten screen sizes and text sizes (320×568 to a tablet, a foldable's inner screen, two phones on their side; text at 100%, 130%, 200%), both languages, the gallery and every tab and a place's sheet: nothing off the screen, every control at least 48×42 dp, no word cut and no one-word name broken over two lines (to 130%), and the parts of the page never over each other (the watch, its tools, the tabs, the bar, the gallery's name and buttons). |
| `StudioContrastTest` (new) | Every word the page sets on the bare sky (in its `onSky` ink), on a chosen picture, on a place's sheet and on a question's pane, at every height of the Sun, morning and evening, both themes: 4.5:1 (3:1 for the 28 sp name and the tools' signs); the tick on every swatch 3:1. |
| `StudioMotionTest` (new) | Stills of the change of mode, the places fading, a drag and a sheet rising (section 4); the page composed at most 6 times for the whole change of mode (measured: 2), not at all during a drag, the watch at most 8 times in 16 moves. |
| `StudioDesignTest` (new) | Every mode, tab, place, question and state at the button, both languages, both themes: the renders of section 10. |
| `StudioConceptsTest` (new) | The three concepts of section 2. |
| `StudioRenderTest`, `StudioPresetRenderTest` (unchanged) | The face's renderer and the five presets, as before: the face itself is not changed by this branch. |
| `ThemeContrastTest`, `SegmentedContrastTest`, `NumeralsInStringsTest`, `NoOutsideLinksTest`, `NoWebLinksTest` | Run again for the new words and colours. |

**Results** (30 November 2026, this branch after merging release/033 at 02f921d5): `--tests '*Studio*'` plus
`ThemeContrastTest`, `SegmentedContrastTest`, `NumeralsInStringsTest`, `NoOutsideLinksTest`, `NoWebLinksTest`: 20 tests,
20 passing (the last change, Reset's answer in gold, re-run with `StudioContrastTest`, `StudioDesignTest` and
`StudioEditorTest`: 4 of 4). Not run here: the whole suite, the release builds, the emulator workflows (`smooth.yml`
would measure the change of mode and the drag on an emulator: worth running before release).

**Two things the test harness could not do, and how they were met** (no change to what is tested):
- A text field inside a dialog *window* never lets Robolectric's clock come to rest (a probe with nothing but Material's
  `AlertDialog` and a field, in this session, timed out the same way; a field on the page was fine). This is one of the
  reasons the questions moved onto the page (round 3); they are now driven by the tests like the rest.
- `performScrollTo` on the last chip of "Move to" (a row that scrolls sideways inside a sheet that scrolls down) never
  returned under Robolectric; the chip is touched by its accessibility action instead, which is what TalkBack does.
  Counted frame by frame, the page is composed once for the move (no loop in the page).

## 9. Not tested, and what I would still improve

**Not tested** (no phone, watch or emulator in this session; every picture is a software render):
- On a phone: the feel of the drag (the lift, the springs, the haptic ticks: Robolectric has no vibrator), the change of
  mode at 60/120 fps, the keyboard rising under a question (`imePadding`), TalkBack reading the page and its actions,
  the system's Back and predictive back, three-button navigation, display cutouts. The motion was judged from stills.
- On the watch: nothing here changes what the watch receives (the design format and the sending are 0.32's), but "Set
  on my watch" was not pressed against a real watch.
- Light theme at night: the page's words take a darker ink there (`onSky`); judged on the contrast numbers and one
  render set by day (`light_*`), not at night.
- A design test of a phone on its side exists in the fit sheets (`sheet_fit_side*.png`), but the side layout had no
  critique round of its own.

**What I would still improve**
1. The gallery could show the design in use first and the others greyed until swiped, as Apple's watch face gallery
   does; and a long press on a gallery face could offer Rename/Delete without the buttons under the name.
2. "Move to" by drag only reaches the five centred places and the two side places when they are free; a side place
   under a wide time is reached from the list. A drag onto a covered place could make room (shrink the time).
3. The colour picker (one's own colour) is 0.32's three sliders; a wheel or a grid of tones would be nicer.
4. The element pictures are drawn on the main thread when a sheet opens (fifteen 360-px pictures, a few ms each on a
   phone, measured nowhere): they could be drawn ahead, off the main thread.
5. The owner may prefer other words anywhere (all in `strings_studio033.xml`, both languages).

## 10. The renders (app/build/design/studio033, and the shots in app/build/screenshots)

Each alone, and on sheets (`sheet_en`, `sheet_ar`, `sheet_states`, `sheet_light`, `sheet_fit_<size>`,
`sheet_motion_*`, `concepts`):
- Choose, both languages: `choose_horizon|minimal|classic|sport|timetable|mine|edited|on_watch_<en|ar>`.
- Customise: `edit_layout`, `edit_place` (Upper), `edit_place_time` (Sport's time, with Show seconds), `edit_place_empty`,
  `edit_place_words`, `edit_colours`, `edit_dial`, `edit_aod`, `edit_aod_custom`, `edit_sport`, `edit_save`,
  `edit_reset`, each `_en` and `_ar`.
- The state at the button: `state_ready|no_watch|sending|sent|pick|showing|changed|update|health|unsupported|failed|
  gallery_pick_<en|ar>`.
- By day: `light_choose`, `light_edit_layout|place|colours|dial|aod`.
- Sizes: `fit_<small|short|short_130|phone|phone_200|small_200|tablet|fold|side|side_small>_<en|ar>_<choose|mine|layout|
  place|colours|dial|aod>`.
- Motion: `motion_mode_<0|80|160|260|400|700>`, `motion_places_<shown|fading_start|fading|gone>`,
  `motion_drag_<0_touched..6_done>`, `motion_sheet_<60|140|260|600>`.
- Concepts: `concept_a_choose|customise|place`, `concept_b_one_page`, `concept_c_watch_alone`.
- The app's screenshots (CI's `screenshots.zip`), written by `StudioEditorTest`: `90_studio_en` (the gallery),
  `100_studio_gallery_sport_en`, `91_studio_customise_en`, `92_studio_place_en`, `93_studio_colours_en`,
  `94_studio_dial_en`, `95_studio_aod_en`, `96_studio_mine_en`, `97_studio_one_step_en`, `98_studio_ar`,
  `101_studio_customise_ar`, `102_studio_place_ar`, `103_studio_aod_unsupported_ar`, `99_studio_card_en` (the Galaxy
  Watch page's card, unchanged). 0.32's `91_studio_inspector_en`, `92_studio_style_en`, `93_studio_dial_en`,
  `94_studio_aod_en`, `95_studio_options_sent_en`, `96_studio_ar`, `97_studio_designs_ar`, `98_studio_aod_unsupported_ar`
  are gone with the page they showed.

## 11. The review round (`fix/033-review-editors`, 1 and 6 December 2026)

The independent review (`docs/briefs/033_DESIGN_REVIEW.md`, section 3) said "not yet"; the lead decided that the
countdown's minus stays and the face's renderer is not changed. Studio and the widget editor were mended together, on
one branch, so that they are one system. The work was begun on 1 December, stopped by the usage limit as an unbuilt WIP
commit, and finished on 6 December. Everything below is software renders and unit tests: nothing ran on a phone or a watch.

### One system for both editors (`ui/components/EditorKit.kt`, new)
- **`EditorBar`**: Undo and Redo at the start (48 dp signs, faint and said "unavailable" to TalkBack when there is nothing
  to undo), the name of what is edited centred, **Done** at the end in gold. Both editors keep every change as it is
  made, so both say "Done" (it ends the editing: Studio goes back to its gallery, the widget editor to the home screen);
  neither says "Save". While a place's sheet (or a sheet over the page) is open, the bar's Done steps aside and the
  sheet's own Done closes it: never two "Done"s on one screen doing two things.
- **`FitTitle`**: the bar's title is never "Minhad S…": it grows with the phone's text to 130 %, then is set smaller (to
  13 sp), and only then takes a second line.
- **`EditorTabs`**: the app's segmented control (gold thumb on a spring, `SegmentedContrastTest`'s inks) with a sign over
  each word in both editors (the Studio's chosen tab was a grey glass pane, the widget editor's gold: gold won, it is
  every other chosen thing in Minhad). Where any word would not fit its tab on one line, every tab shows its sign alone,
  larger, still named by its word for TalkBack (`fit_small_200_*`: four signs, no "Always-…").
- **One selected style by day and by night**: `SegmentedColors.thumb` is now `goldFill` in both themes (by day it was
  the darker `gold`, mustard, with white-on-it looking like a second style). At night the two are the same colour:
  nothing changes there; by day every segmented control in the app takes the true gold with its dark ink (re-checked by
  `SegmentedContrastTest`).
- **`EditorSlider`**: a round thumb (the chosen colour inside a white ring on a colour track), no stop dot at the track's
  end, tracks that show what they choose (hue: the rainbow; strength: grey to the colour; lightness: dark to the colour),
  and a mark where the usual value is. The Studio's own-colour sheet and the widget editor's own colour use the same one.
- **`fadeSides`**: a row that scrolls sideways fades at the side where more is hidden, instead of cutting a tile in two.

### Studio's MUSTs and SHOULDs
- **Small phone, 200 % text** (`fit_small_200_en|ar_*`): the gallery's words scroll above the fixed footer (fading at
  their foot while more is below) and never run under "Galaxy Watch5 Pro is connected" or "Customise"; the description
  and the hint under the watch wrap instead of ending in "…"; a long design name takes two lines; the tabs fall back to
  signs; the title fits. The customising watch is never smaller than 100 dp on screen (the WIP had let it shrink to 78
  dp at 200 %; now the case is sized from the screen inside it, `WatchScreenInset`).
- **Under a place's sheet** the words and tabs fade out (in the layer, not by composing the page again), so no fragment
  of the hint shows in the gap between the watch and the sheet (it did in Arabic at 200 %).
- **Hands and numbers over a digital layout** (the renderer is not changed; the editor steers, and says so before the
  choice):
  - Hands and a time in digits are two ways of telling the time: choosing hands takes the digits off (their place is
    left free); putting the time in digits on a face with hands takes the hands off. The Dial tab says it first ("This
    face shows the time in digits. Choosing hands, or hour numbers, takes the digits off."), a place's sheet says it
    when hands are on, and Undo brings everything back.
  - Hour numbers stand round the edge, where whatever is at the face's Top and Bottom runs into 11, 12, 1 and 5, 6, 7.
    They are offered only when Top and Bottom are empty (the tile faint and not touchable otherwise, and the tab says
    "Hour numbers need Top and Bottom to be empty."); chosen, they bring hands (and take the digits off) and set what is
    just above and below the middle small, as on Classic, so 10 and 2, 4 and 8 stay clear. Putting something at Top or
    Bottom while numbers are on turns them into lines, said first in that place's sheet. Every preset with numbers has
    their room (tested). `94_studio_dial_en` now shows Horizon with Lines and the whole-day ring, nothing crossing.
- **Outlines that do not overlap** (`outlineBoxes`, `91_studio_customise_en`, `92_studio_place_en`): each place's outline
  is padded at its sides (its words no longer touch it), and any two closer than 0.05 of the radius are moved apart at the
  middle of the space between them. A free middle with free sides (an empty face, Classic) is drawn narrow between the
  sides, where a touch finds it, not as three dashed boxes over each other. Computed once per design, not per frame.
- **Places named as places** (Layout tab): each row is "Left" over "Empty" with a gold + at its end (a chevron for a place
  that holds something), not "Add / Left"; each row's sign is a small watch with that place drawn larger and in gold (an
  outline when free), the others faint, so seven rows have seven signs.
- **Legible pictures in "Show here"**: "Next prayer" is drawn as its name and time in the face's colours, as large as the
  tile allows; "Today's times" as three rows, the next one lit. Both are sized in the tile's own measure, so they fit at
  200 % too (the first try was set in sp and cut "Fajr" at 200 % in Arabic).
- **Undo/Redo** moved to the bar (the widget editor's place); beside the watch stay only the two tools about the watch:
  Asleep (a switch) and Reset (asks first).
- **Saving**: the bar has no Save any more (Done keeps everything). A changed preset says "Edited" in the gallery with
  **Save as my design** under its name (asks a name, suggests one); one's own design changed since it was saved has
  **Save changes** (at once, under its name); Rename and Delete as before. The buttons wrap onto a second line when the
  text is large.

### Tests added or changed (none weakened)
- `StudioOutlineTest` (new, plain JVM): for every preset, the retired presets, an empty face, an extra-large time and a
  wide time with both sides used: no two outlines closer than 0.05 of the radius, room at the sides of what each holds,
  no outline squeezed below 80 % of its height; an empty face shows seven outlines with the middle between the sides.
  And the steering rules: hands take the digits off and nothing else; numbers are not offered on Horizon; with Top and
  Bottom free they bring hands and set Top/Bottom's neighbours small; something at Top or Bottom turns numbers into
  lines; every preset with numbers has room for them.
- `StudioFitTest`: now **no word may be cut at any text size, 200 % included** (it was "to 130 %"), the title too; every
  tab must be named (word or TalkBack label); and **no two lines of words may lie over each other** anywhere on the page
  (the review's faults at 200 %), counting only words not hidden behind a sheet (the page under a place's sheet is
  cleared from TalkBack because the sheet covers it). Undo must be in the bar above the watch.
- `StudioEditorTest`: Undo/Redo by their TalkBack names in the bar; one "Done" at a time; the Dial tab's note and hands
  taking the digits' place (and Undo putting it back); Numbers not offered on Horizon, its note shown, nothing changed
  by a touch on it; Lines chosen instead; Done back to the gallery, "Edited" and "Save as my design" there, "Save
  changes" on one's own changed design.
- `StudioDesignTest`: new renders `edit_dial_digital_<en|ar>` (the notes on a digital face) and
  `edit_place_analogue_<en|ar>` (a place's sheet with hands on); `edit_save_<en|ar>` now opens from the gallery.

### Results (6 December 2026, this branch; Robolectric, software rendering)
One run of `WidgetEditor*`, `WidgetEveryOptionTest`, `ui.watch.Studio*`, `design.Studio*`, `design.WidgetEditor*`,
`StudioContrastTest`, `SegmentedContrastTest`, `ThemeContrastTest` and `ScreenshotTest`: 26 tests, 25 passing; the one
failure was real (`WidgetEditorTest`: the slider's "100%" mark was cut at 130 % and 200 % text, its line a fixed 16 dp
high) and was fixed; `WidgetEditorTest`, `WidgetEditorRestoreTest` and `WidgetEditorDesignTest` were then run again: 3
of 3. Not run: the whole suite, the release builds, the emulator workflows (`smooth.yml` would measure the page on an
emulator), and nothing on a phone or a watch.

### The renders of this round
- `app/build/design/studio033/`: `fit_small_200_<en|ar>_<choose|mine|layout|place|colours|dial|aod>` (the review's
  worst case), every other `fit_*` size, `edit_dial_digital_<en|ar>`, `edit_place_analogue_<en|ar>`,
  `edit_layout_<en|ar>`, `light_edit_layout` (the one selected style by day), `edit_save_<en|ar>`.
- `app/build/screenshots/`: `91_studio_customise_en` (outlines apart, places named, Undo/Redo in the bar),
  `92_studio_place_en` (legible pictures), `94_studio_dial_en` (no hands over digits), `101_studio_customise_ar`.

### Still open
- The gallery's words at 200 % on a 320×568 phone scroll above the buttons; the fade at their foot is the only sign that
  more is there (Rename and Delete of one's own design are below it).
- The face renderer still draws whatever a design asks for: a design saved before this round with hands over a digital
  time, or numbers over the dates, draws as before (the editor only steers new choices).
