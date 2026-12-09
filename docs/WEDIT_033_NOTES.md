# 0.33: the widget editor made again

The owner, 30 November 2026: "the widget editor and the watch editor ... not really intuitive. I want you to see what's
easy for humans to use. Make it very intuitive and easy to use."

Branch `design/033-wedit` (worktree `wedit`). A redesign of the editor only: what a widget draws (`WidgetRender`,
`WidgetDesigns`), its options and how they are kept (`WidgetOptions.encode`: a widget saved by 0.23 to 0.32 opens as it
was) and which choices a layout is offered (`WidgetOffers.offer`) are as they were. **Nothing here was run on a phone**:
every picture is a Robolectric software render and every check a unit test. What that leaves untested is at the end.

Its sibling, Minhad Studio (the watch-face editor), was made again at the same time on `design/033-studio`; the two share
their pattern: the thing edited at the top, always in view and touchable; four tabs under it, the app's segmented control
with a sign over each word; Undo and Redo; "Tap anything on the … to change it."

## 1. What was wrong with 0.32's editor (the critique)

Looked at: `/tmp/claude-0/editors_032.png` (the lead's sheet), `app/build/widgets/settings_*.png` as 0.32 drew them
(one page, 2 800 dp tall: three and a half screens of a common phone).

1. **Most choices are made blind.** The widget is at the top of a page three and a half screens long. By the second
   chip of "Background" it has begun to leave; from "Text colour" on it is gone. Someone turns on "Hijri date" two
   screens down and has to scroll back to see whether anything happened (the owner's own complaint in 0.32 was "it
   doesn't show up": the editor made it impossible to tell a choice that does nothing from one whose result is off screen).
2. **A wall of equal things.** About fifteen groups, sixty chips and ten switches, all the same size, the same grey,
   the same weight. "Language", "Digits", "Time format" and "When tapped, open" (set once in a lifetime, if ever) are as
   loud as the background. Nothing says "start here", and nothing says "you can stop now".
3. **Nothing to start from.** To get a good-looking widget one must understand Background × Opacity × Text colour ×
   Accent × Icons and combine them oneself. The editor offers parts, never a result.
4. **Words, where the thing is a picture.** The shapes are "Compact / Square / Banner / Wide / Tall": names the app made
   up. Nine backgrounds are nine grey words in four ragged rows ("Follow the phone", "Wallpaper colours", "Transparent").
5. **The engineer's words.** "Main number", "Countdown style: Timer / In words", "Opacity", "Accent colour", "As in the
   app", "Count to the next prayer", "Prayers shown: With Shuruq / The five prayers", "Alignment: Start / Centre",
   "Digits". Each is exact and none is what a person would say.
6. **The way out is at the far end.** "Reset to default", "Apply to all my widgets" and "Done" come after the last
   section; and there is no way back from a mistake except Reset, which throws away everything, including what was
   right before this visit.
7. **A choice and what it depends on are far apart.** "Seconds in the countdown" (Show) waits for "Countdown" (Show) and
   for "Main number" (Content, a screen up); "Icons: One colour" (Look) for "Icon" (Show, two screens down). 0.32 wrote
   the reason under each ("Turn on Icon under Show"), which is honest, and still a walk.
8. Smaller things: the ragged wrap of chips makes every section a different height, so nothing can be found by place;
   the preview's backdrop is one fixed dusk, whatever the phone's wallpaper; a touch on the preview opens the app (the
   widget's own tap) and leaves the editor; colour swatches are read to a blind person as "#2F7FD8".

## 2. Three concepts, rendered side by side

`app/build/design/wedit/concepts/side_by_side_en.png` and `_ar.png` (`WidgetEditorConceptsDesignTest`: the three are
built from the same real parts, each at its opening state and with the countdown chosen).

- **A. The widget pinned; four tabs, the first holding the ready-made looks and the shapes** (`a_open`, `a_countdown`).
- **B. The lead's direction to the letter**: the widget pinned, the ready-made looks always in view under it, then four
  tabs (Layout, Look, Show, More) (`b_open`, `b_countdown`).
- **C. No tabs**: the widget pinned, then one row naming its parts ("Looks, Background, Icon, Prayer name, …, More"),
  and the panel of the one chosen (`c_open`, `c_countdown`). Pointing is the only way in.

What each costs:

- **B** keeps the looks one touch away at every moment, and pays for it with about 100 dp of every screen: on a common
  phone (360×760 dp) the room under the tabs falls to under 300 dp, so Show and Look scroll, which is the fault being
  mended; and once a person has chosen a look and gone on to the countdown, a row of seven pictures that would throw
  away their colours stays under their thumb. The looks are where one starts, not what one needs all the time.
- **C** is the purest ("point at it") and the most beautiful still, but ten names in a row that scrolls sideways hide
  most of the editor off screen (0.32's "wall" laid on its side); the things that are not parts of the widget (its
  language, what a touch opens) have to pretend to be; and a screen reader, which cannot point at a picture, gets a
  list of ten radio buttons with no order to them.
- **A** opens on exactly what B opens on (the looks are the first thing under the widget), gives the room back as soon
  as one moves on, and keeps a map of four words. Pointing at the widget works in every tab and is never the only way.

**Chosen: A.** It is the lead's direction with these changes, each argued:

1. **The looks live in the first tab (with the shapes), not in a row of their own**: the reason above. The tab is
   called Style and is where the page opens; "most people are done there" still holds.
2. **A look sets the colours, never what is shown.** The brief said "complete combinations of background, colour,
   content". A look that also turned parts on and off would undo a person's choices behind their back (hide the Hijri
   date they just turned on, bring back the icon they hid) every time they tried another colour. So a look is complete
   in what it sets (background, the sky's hour, transparency, text colour, highlight colour, the icons' colours, the
   next prayer's mark: all of them, so the same look is the same look whatever the widget wore before) and leaves the
   shape, the text's size and every part alone. "Text only" is the minimal one: no background at all.
3. **A part's panel replaces the tab's content under Show; the tabs stay.** Touching the countdown on the widget and
   touching "Countdown ›" in Show open the same panel, so there is one mental model (Show is the list of parts; a part
   opens) and a screen reader has the whole of it. Back closes the panel first, then the page.
4. **Undo and Redo in the bar; Done only, no back arrow.** Every change is kept at once (as before), so there is
   nothing to save or cancel: one way out, saying what it is. The phone's Back does the same. A cancelled first visit
   leaves the widget placed with its defaults (the result is OK from the start), exactly as Android 12 and later place
   it without opening the page at all: never an empty widget.
5. **The rare choices are one line each** (More): the name, what is chosen under it, and the choices only when the line
   is opened. Language, Numbers, Clock (and AM/PM), Right after the Adhan, A tap opens.

## 3. What was built

New: `app/src/main/java/com/noor/app/widget/editor/` — `EditorModel.kt` (the state, where every choice lives, the
ready-made looks, the parts under a finger, Undo), `EditorStage.kt` (the widget, touchable), `EditorControls.kt` (the
tabs, rows, tiles, sliders), `EditorPanels.kt` (the four tabs, a part's panel, every choice), `WidgetEditor.kt` (the
page). `WidgetConfigActivity.kt` keeps the activity and the helpers others use (`previewSize`, `provisionalFacts`,
`plain`, `draw`, `SWATCHES`); the old page's composables are gone. `WidgetSheet.kt`/`WidgetDesigns.kt`: where a sign,
the bar, the ring and the arc stand is now written down as the widget is composed (`Spot`, four lines; never read for
the home screen, and no pixel changes: `WidgetEveryOptionTest` and the gallery compare pictures).

### The page

- **The bar**: Undo, Redo, the widget's name, Done.
- **The widget** (`EditorStage`): the home screen's own views, live (the seconds turn), on a backdrop of the phone's
  wallpaper colours (Android 8.1 and later gives an app the wallpaper's three main colours, never the picture: no
  permission; elsewhere a neutral dusk), as large as the room allows, at most 30 % of the screen's height. It never
  scrolls. A new picture fades in over the old in 180 ms (not while a slider is dragged; not with animations off); when
  the shape changes the stage's height follows on a spring.
- **It is touchable.** A touch on the name, the Adhan time, the countdown, the icon, the bar, the place's line, the
  dates, the next prayers, the list, the ring or the Sun's path chooses that part: a light outline (with a dark one
  under it, so it shows on a sky, on white and on a wallpaper) springs round it, and its panel opens. A touch on the
  background leads to Colours. A second touch on the chosen part lets it go. (The widget's own touch, which opens
  Minhad, no longer leaves the editor.) Where the parts are comes from what the widget really drew (`Design.drawn`
  and `Design.spots`), so the outline is never beside the thing.
- **The first moment teaches it**: a moment after the page opens, every part that can be touched glows once (a faint
  gold wash in a light outline, 0.4 s in, 0.5 s held, 0.65 s out), then the widget is plain again. Once a visit; not
  with animations off; gone at the first touch. Drawn in the draw phase only (the page is not composed again for it).
- **One line under it**: "Tap anything on the widget to change it." It stays while a part is chosen (round 1: it used
  to go, leaving a 40 dp hole and moving the tabs). The Hijri date widget, which has no parts, has 12 dp of air instead.
- **Four tabs** (three for the Hijri date widget):
  - **Style**: *Ready-made* (Sky, Dark, Light, Glass, Sunset, Night, Text only: each a small picture of this very
    widget in that look; the one worn is ringed and ticked), *Shape* (the layouts as small pictures of this widget in
    each; "Automatic" too for the defaults of new widgets), *Text size* (a slider between a small and a large sign,
    only the sizes this widget can show), *Text position* (At the side / In the middle, where the layout has it).
  - **Colours**: *Background* as nine small pictures (Sky, Dark, Light, Like the phone, Glass, None, Colour, Two
    colours, Wallpaper); under it what the one chosen needs (the sky's hour: Live, Dawn, Day, Sunset, Night; or twelve
    named colours and one's own); *Transparency* (as Samsung's own widgets call it; from none to the most at which the
    text still reads); *Text colour*; *Highlight colour*. A colour that would not read is said in place, as before.
  - **Show**: one row for each part this shape has, with its switch, in the order the widget reads: Icon, Prayer name,
    Adhan time, Countdown, Progress bar, Place, Hijri date, Gregorian date, The next prayers, Shuruq; and "Prayer list".
    A row whose part has more to choose leads on to its panel (a chevron after its name; the switch still turns it),
    and says under its name what is chosen there ("As a clock · Seconds", "Colourful", "Area and city"), as a phone's
    own settings write a choice under its name (round 2).
  - **More**: Language, Numbers, Clock, AM/PM, Right after the Adhan, A tap opens; then "Add to home screen" (defaults),
    "Make all my widgets like this" (a placed widget), "Back to the original look" (which Undo takes back).
- **A part's panel**: its name, its switch, and its own choices: the countdown's (The large number: Time left / Adhan
  time; Time left shown: As a clock / In words; Seconds), the icon's (Colourful / One colour; its colour), the Adhan
  time's (AM/PM), the bar's, ring's and Sun's path's (colour), the place's (Area and city / Area only; and the dates,
  which share its line), the next prayers' (Shuruq), the list's (Shuruq; Prayers already past; Marking the next prayer;
  colour). A choice that waits for another is faint, with the reason under it ("Turn on Countdown first").
- **On its side** (a phone turned, under 520 dp tall): the widget on one half, the tabs on the other.

### Words changed (English; Arabic beside each in `values-ar`)

| 0.32 | 0.33 |
|---|---|
| Look / Content / Show / Language / When tapped, open | Style · Colours · Show · More |
| (the layout chips) | Shape |
| Opacity | Transparency |
| Accent colour | Highlight colour |
| Alignment: Start / Centre | Text position: At the side / In the middle |
| Main number: Countdown / Adhan time | The large number: Time left / Adhan time |
| Countdown style: Timer / In words | Time left shown: As a clock / In words |
| Seconds in the countdown | Seconds |
| Prayers shown: With Shuruq / The five prayers | Shuruq (a switch) |
| Place: Area and city / Area only / Off | Place (a switch); Area and city / Area only |
| Icons: Colourful / One colour | Icon colours: Colourful / One colour |
| Past prayers / Next prayer | Prayers already past / Marking the next prayer |
| Background: Follow the phone / Transparent / Colour / Gradient / Wallpaper colours | Like the phone / None / Colour / Two colours / Wallpaper |
| Sky: Follows the time of day / Golden hour | Live / Sunset |
| As in the app | Same as the app |
| Digits / Time format | Numbers / Clock |
| After the Adhan: Show the time since / Count to the next prayer | Right after the Adhan: Time since the Adhan / Time to the next prayer |
| When tapped, open | A tap opens |
| Reset to default | Back to the original look |
| Apply to all my widgets | Make all my widgets like this |
| "Turn on Icon under Show", "Only when the main number is the countdown" … | "Turn on Icon first", "Only when the large number is the time left" … |
| a colour read as "#2F7FD8" | "Blue", "Deep blue", "Navy" … |

## 3b. The critique rounds on the renders (this session)

The first renders came out of the first build of this branch (the previous helper had written it all but never compiled
it: two errors, a `maxHeight` read outside its scope). Looked at as a first-time user and as a demanding designer:

**Round 1** (`next_wide_*`, `today_*`, `small_*`, `font200_*`, `light_*`, `side_*`, `fold_*`, the other kinds):
1. *The outline of a list was eighteen little boxes* (one round each sign, name and time). Now one outline round the
   whole part, whatever it is made of (`PartSpots.outlines`).
2. *The hint vanished when a part was chosen*, leaving a hole between the widget and the tabs, and the tabs jumped. It
   stays (it is as true then).
3. *Nothing said the widget could be touched except one grey line.* Added the first moment's glow (above): the hand
   sees what it can touch before it reads anything.
4. *A page opened on "Two colours" showed five backgrounds, none ticked*: the one worn was off the edge of its row.
   The chosen picture now brings itself into view (rows of looks, shapes, backgrounds).
5. *The list's panel offered "Highlight colour — Shows when the icon is in one colour" with no way to make it so*: the
   list's signs are the list's, so its panel now holds "Icon colours" too.
6. At 200 % text the hint took two large lines from the choices: it grows to 130 % at most.
7. "تم" (Done in Arabic) was 40 dp wide to touch: 48 dp at least now.

**Round 2**:
1. *Show's rows that lead on said nothing of what is behind them* ("Countdown ›"): each now says what is chosen there,
   under its name.
2. *Words on the page's own sky did not read in the light theme at night.* Measured (WidgetEditorModelTest, every
   height of the Sun, every point of the page): the light theme's night sky is a mid grey blue on which the app's
   secondary ink falls to 3.8:1, its muted ink (the groups' names) to 3.6:1 and its gold (Done) to 3.7:1. (On glass
   they read: `ThemeContrastTest` checks glass only. The same holds on every page of the app where words stand on the
   sky itself, e.g. Settings' section names: reported to the lead, not changed here, as it is outside this screen.)
   In the editor, words on the sky take their usual ink where it reads on the whole page and the primary ink, a little
   softened, where it does not (`inkOn`): nothing changes in the dark theme or by day.
3. *"Like the phone" under its picture was "Like the p…"*: names under the pictures take two lines where they need them.

What was looked at and kept: the bar (Undo, Redo, the name, Done: one way out, no back arrow), the four tabs with a
sign over each word (the Studio's), the order of the tabs, the stage's height (30 % of the screen at most), the
panel's header (chevron, name, the part's own switch), the side-by-side layout on a phone turned, the Arabic page
(mirrored throughout; the widget mirrors itself; the stage is never mirrored).

## 4. Six things a person would try: touches, old and new

On a common phone (360×760 dp), a placed Next prayer widget in the Wide shape, a first-time user, from the page as it
opens. "New" is counted by `WidgetEditorTest` on the real page: every touch, and a swipe wherever what is to be touched
was not on the screen; the widget's options are checked after each task (build/widgets033/editor1.txt to editor5.txt: one per part since round 11). "Old" is
counted on 0.32's page from its render (`app/build/widgets/settings_next_dates_en.png`, the same widget: 2 800 dp tall;
where each control stood, and a swipe taken as moving about 600 dp).

| Task | 0.32 (where it was) | 0.33 | How, in 0.33 |
|---|---|---|---|
| 1. Make it dark | 1 (Background, 550 dp: on the first screen) | **1** | Style is open: touch "Dark" |
| 2. Show the Hijri date | 4 (Show, 2 290 dp: 3 swipes, 1 touch) | **2** | Show, Hijri date |
| 3. Make the text bigger | 2 (Text size, 1 320 dp: 1 swipe, 1 drag) | **1** | Style is open: drag the slider |
| 4. Switch to the small shape | 1 (the shapes, 360 dp) | **1** | Style is open: touch "Compact" |
| 5. Hide the countdown's seconds | 4 (Show, 2 230 dp: 3 swipes, 1 touch) | **2** | touch the countdown on the widget, Seconds |
| 6. The next prayers without Shuruq | 3 (Content, 1 720 dp: 2 swipes, 1 touch) | **2** | touch the next prayers on the widget, Shuruq |
| Put back two changes | 5, and it is not possible: Reset (2 700 dp, 4 swipes) throws away everything, not the last two changes | **2** | Undo, Undo (Redo brings them back) |
| Everything back to the kind's own look | 5 (4 swipes, Reset) | **2** | More, Back to the original look (Undo takes it back) |
| (Show Shuruq on the strip) | (not measured: 0.32's strip page was not rendered) | **2** | Show, Shuruq |

Sum of the six: 0.32 **15**, 0.33 **9**; and every 0.33 task is done without leaving the widget's sight, where four of
0.32's six were done with the widget scrolled off the screen (one could not see that it had worked).

## 5. Tests

All Robolectric (software rendering, the JVM), one test method per class (DataStore). Run on this branch after
merging `release/033` (with `fix/033-widgets`: "Row order" gone, the transparency slider not offered for the
wallpaper's colours, options written in the background), through the build lock:

- `WidgetEditorTest` — the real page driven as a hand would: (1) for every kind and layout, in English and Arabic, and
  with the choices others wait for made, the choices on the page (every tab, every panel a row leads to) are exactly
  those `WidgetOffers.offer` offers, no more and no fewer; the defaults for new widgets likewise; (2) the tasks above,
  touches and swipes counted, the options checked after each; a touch on the background leads to Colours, a second
  touch on the chosen part lets it go; Undo, Redo, the original look and its Undo; (3) no Arabic on the English page
  and no English on the Arabic one (words, labels, states); everything that can be touched is named and at least
  48×44 dp; (4) on 320×568 and 360×760 dp, in both languages, at 100 %, 130 % and 200 % text, no words cut on any tab,
  panel or opened line of More (at 200 % the names under the small pictures and the bar's title may end in "…").
  Report: build/widgets033/editor1.txt to editor5.txt (one per part since round 11).
- `WidgetEditorModelTest` — every choice has a home (`EditorMap`) and is reachable without pointing (a screen reader
  cannot point); Undo/Redo (a slider's drag is one step; 40 steps kept; survives being written down); the looks (each
  worn after it is put on, only one at a time, never changes what is shown, the shape or the text size, and every kind's
  own defaults wear one); the switches; the parts under a finger on every layout as really drawn in both languages
  (every part found is offered, found again at its centre, its outline inside the widget, the corner is the
  background); and the editor's inks at every height of the Sun, both themes, every point of the page: the tabs, the
  hint, the groups' names, Done, Undo at 4.5:1; the chosen part's outline at 3:1 on any colour.
- `WidgetEditorRestoreTest` — the page made again from its saved state (a turn of the phone, the process ended)
  keeps the options, the tab, the part chosen and what can be undone and redone; the real activity for a placed widget
  returns OK with the widget's id from its first moment (Back never takes a widget away) and reads its options again.
- `WidgetEveryOptionTest` (the widgets' own, unchanged here) — every choice offered changes the widget, none other
  does: the offer logic the editor follows.
- `WidgetPreviewDrawTest`, `WidgetOptionsTest` (saved options of 0.23 to 0.32 still load), `ThemeContrastTest`.
- Renders: `WidgetEditorDesignTest` (build/design/wedit/, below), `WidgetEditorConceptsDesignTest`
  (build/design/wedit/concepts/), `WidgetSettingsDesignTest` (Settings → Widgets, build/widgets/settings_widgets_page_*).

Results (30 November 2026, on the branch after merging release/033 at e7cf1ed6): **20 tests in 10 classes, all
passing** (WidgetEditorTest 1, WidgetEditorModelTest 1, WidgetEditorRestoreTest 1, WidgetEveryOptionTest 1,
WidgetPreviewDrawTest 1, WidgetOptionsTest 7, ThemeContrastTest 5, and the three render classes). WidgetEditorTest
walked 92 widgets for (1) and looked at 192 pages for (4).

### Every render (app/build/design/wedit/)

- The first moment's glow, held at half and full: `next_wide_open_glow50_{en,ar}`, `next_wide_open_glow100_{en,ar}`,
  `today_open_glow100_{en,ar}`, `next_tall_open_glow100_en`.
- Next prayer, Wide, the four tabs: `next_wide_{style,colours,show,more}_{en,ar}`; its parts touched:
  `next_wide_part_{countdown,icon,place,later}_{en,ar}`, the dates on: `next_wide_part_place_dates_{en,ar}`.
- Today's prayers: `today_style_{en,ar}`, `today_show_{en,ar}`, `today_part_list_{en,ar}`.
- The small widget: `next_compact_{style,show}_{en,ar}`; the tall one: `next_tall_{style,show}_en`.
- A small phone (320×568): `small_next_wide_{style,show,colours}_{en,ar}`.
- 200 % text: `font200_next_wide_{style,show,more,part_countdown}_{en,ar}`.
- Other kinds: `sky_style_en`, `sky_part_arc_en`, `ring_style_en`, `ring_part_ring_en`, `strip_{style,show}_en`,
  `date_{style,colours}_en`; the defaults for new widgets: `defaults_today_{style,more}_en`.
- Colours: `today_colours_warning_en` (a colour that would not read, said in place), `next_wide_colours_gradient_en`
  (two colours, the chosen picture brought into view), `next_wide_colours_glass_lightwall_en` (glass on a light
  wallpaper).
- The light theme: `light_next_wide_{style,show,colours}_en`. A phone on its side: `side_next_wide_{style,show}_en`.
  A foldable's inner screen: `fold_today_style_en`.
- The three concepts: `concepts/side_by_side_{en,ar}` and each one's `a_/b_/c_{open,countdown}_{en,ar}`.

## 6. Not tested, honestly

- **Nothing here ran on a phone.** There is no emulator in this session. Every picture is a Robolectric software render
  and every check a JVM test. In particular not seen: the real feel of the touch on the widget (a finger is wider than
  Robolectric's click; the parts are found within 8 dp of a touch), the glow's and the outline's motion at 60/120 fps,
  the wallpaper's colours as Android 8.1+ reports them, haptics, and how a real launcher shows the page's result.
- **A widget left by Back before Android 12** is now drawn at once by the page (`Widgets.refreshAsync` on open); the
  tests cannot hold this, as Robolectric's widget manager draws a widget itself when it creates one. The result being
  OK from the start (so the widget is never removed) is tested.
- TalkBack was not run; the page's semantics are checked by the tests (every touchable named, tabs as tabs, switches
  with their state, the widget as one sentence, the colours by name).
- Smoothness was not measured (`smooth.yml` does not cover this page; an emulator run would be the next step): the
  glow and the outline animate in the draw phase only, the widget's pictures are built off the main thread, and the
  options are written in the background (fix/033-widgets).

## 7. What I would still improve

- **The light theme's sky at night, app-wide**: words standing on the page's sky itself (Settings' section names,
  footnotes, gold actions) read at about 3.6–3.8:1 there; `ThemeContrastTest` checks only glass. The editor works
  round it (`inkOn`); the right fix is in `Backdrop` or a test for words on the sky, for the lead to decide (it would
  change other screens).
- A finger-sized check on a device of what the touch on a small widget (the Compact shape, 176×84 dp shown at about
  1.15×) finds: the parts there are close together.
- The ready-made looks could be previewed live on the stage while a finger rests on one (press and hold), as Apple's
  wallpaper picker does; left out to keep one meaning per touch.
- "Show Shuruq on the strip" takes 2 touches either way; on the strip a touch on the list leads to its panel too.

## 8. The review round (`fix/033-review-editors`, 1 and 6 December 2026)

The independent review (`docs/briefs/033_DESIGN_REVIEW.md`, section 4 and "Both editors") said "ship after fixes"; the
lead kept the countdown's leading minus (the app's established form). The widget editor and Minhad Studio were mended
on one branch so that they are one system (`ui/components/EditorKit.kt`; Studio's notes, section 11, say what the
system is). Software renders and unit tests only: nothing was run on a phone.

- **One bar, one tab control, one slider with Studio.** The bar (`EditorBar`: Undo and Redo at the start, the widget's
  name centred and never ending in "…", **Done** at the end) and the tabs (`EditorTabs`: the gold segmented control with
  a sign over each word, signs alone with TalkBack names where a word would not fit) are now the same code as Studio's.
  Both editors keep every change at once and both end with "Done".
- **Hue, Saturation and Brightness show the colour** (`today_colours_warning_en`, `light_today_colours_custom_en`): the
  hue track is the rainbow, saturation runs from grey to the colour, brightness from black to it, and the thumb is the
  colour chosen inside a white ring. A label that does not fit its 92 dp takes two lines.
- **Show: one tap target per row, the chevron at the end** (`next_wide_show_en|ar`, `small200_next_wide_show_*`): a row
  with more to choose opens its part when the row is touched; its switch alone turns the part on and off; the chevron
  stands after the switch, at the very end; rows without more keep the chevron's room so all switches stand in one column.
- **Text size: 100 % marked, no second handle** (`next_wide_style_en`): a short line across the track at 100 % with
  "100%" under it (in the app's digits), no stop dot at the end of the track.
- **No chip cut at the edge**: the text colour's and other single choices wrap onto a second line instead of running off
  the screen ("Nigh…"); rows of pictures that scroll sideways (ready-made looks, shapes, backgrounds, swatches) fade at the
  side where more is hidden (`next_wide_colours_en`, `light_next_wide_colours_en`).
- **The hint under the widget wraps** at large text instead of ending in "…".
- `WidgetEditorTest`'s 200 % check now allows "…" only for the names under the small pictures (two lines, made to): the
  bar's title and the tabs' words may no longer end in "…" (they are set smaller, or shown as signs).
- New renders: `small200_next_wide_style_<en|ar>`, `small200_next_wide_show_<en|ar>` (320×568 dp at 200 %),
  `light_today_colours_custom_en`, `light_next_wide_part_countdown_en`.
- Tests (6 December 2026): `WidgetEditorTest`, `WidgetEditorRestoreTest`, `WidgetEditorModelTest`,
  `WidgetEveryOptionTest`, `WidgetEditorDesignTest`, `WidgetEditorConceptsDesignTest`, `ThemeContrastTest`,
  `SegmentedContrastTest`, `ScreenshotTest` pass (the run's one failure, the "100%" mark cut at large text, was fixed and
  re-run). Software renders: nothing was tried on a phone.
- Still open: at 200 % on a small phone the widget's name in the bar takes two lines ("Next / prayer"), which is
  allowed by design (never "…"), but costs 30 dp.
