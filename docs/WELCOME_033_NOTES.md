# The welcome of 0.33: notes

30 November 2026. The first-run welcome of the phone app, redesigned. The owner's words: "the first time you install
and open the app, the intro screens ... the welcoming screens should be professional like Apple, and brief, not too
long, not too short ... I really care about the design of them and the appearance. Maybe animations or interactive
stuff. Do what you see fit. Ask yourself if Apple would ship this."

Everything here was judged on software renders (Robolectric, the app's real code). **Nothing was run on a phone or an
emulator** (this session has neither): Android's own permission dialogs, the sound of the Adhan's preview, the feel
of the finger on the sky, the haptics and all the motion are untested there. See "What was tested" at the end.

## 1. What was wrong with the welcome of 0.25 to 0.32 (as a designer at Apple would say it)

Renders studied: `app/build/design/welcome/0_cover … 4_minute` of 0.32, and the motion frames.

1. **It asks four times before it has shown anything.** Five pages, four of them requests. The one page that gives
   something, the cover, gives a list.
2. **The cover is a brochure.** Four rows of sign, bold words and a quiet line ("Exact prayer times / For the very
   place you are") tell what could be shown. Four tiles in four colours (gold, blue, purple, indigo) compete with
   the one gold the app owns. A first screen should be one picture one remembers; this is a features table.
3. **The app's identity is absent.** Minhad is the sky of the moment with the Sun on its path. The welcome had a
   picture of its own (the Earth's edge from orbit) that the app shows nowhere else, and nothing of the home screen:
   no path, no Sun, no prayer on it. Somebody who finishes the welcome meets the home screen as a stranger.
4. **The symbols are stock.** A map pin in a ring, a clock in a ring: any app's permission pages. Their "signals"
   (rings going out, dots stepping) move without meaning anything.
5. **Nothing can be touched but the buttons.** The home screen's signature (the Sun follows the finger) is learnt
   later, by a hint.
6. **The composition has a hole in it.** Symbol, title and paragraph float in the upper half; the buttons stand on the
   Earth at the foot; between them a third of the screen is empty sky. The question and its answers are a hand apart.
7. **Paragraphs.** Three and four centred lines of 17 sp to say why. The background location's page carries a
   sentence written for a policy reviewer ("even when the app is closed or not in use ... choose “Allow all the time”").
8. **It asks for more than a first minute should.** "Allow all the time" before the first prayer time has been seen.
   Apple asks for the least it can at the start and for the rest where it is used.
9. **A whole page for a system switch** (exact alarms), and it is a fifth page under four dots.
10. **Pages that slide like any pager.** The motion says "next slide", not "the same place, a little later".
11. **A phone on its side is the upright layout squeezed** (the rows two by two, the buttons side by side under them).
12. **The way out is a cut.** The welcome's sunrise, then the home screen with another sky in another style.

## 2. Three ideas, drawn, and the one chosen

The three were drawn side by side: A by `WelcomeDesignTest` (it is the one built), B and C as sketches by
`WelcomeConceptsTest` (`app/build/design/welcome_concepts/`).

- **A. "The day's own sky"** (chosen). The welcome is built as the home screen is: its own low sky above (one
  gradient, the Sun, the Moon, the stars, the dunes; the Sun's path and the prayers over it), the land flowing into
  the page, the words and the buttons on the page. What is asked and what answers it are together, at the foot, on
  the page's plain colour; the sky is a picture and nothing but what belongs to it is written on it.
- **B. "The Earth's edge"** (`B_edge_*.png`). 0.25's picture kept, the Sun's path added over the planet's edge, the
  words in the sky as before. Least work, and continuity with the icon. But the picture stays one the app shows
  nowhere else; a planet from orbit has no day to pass through (it would have to be the dawn for ever, or a planet
  lit at noon, which reads as a billiard ball); the words stay far from the buttons; and the sky can only be dark,
  because the words are written on it.
- **C. "Written on the sky"** (`C_onsky_*.png`). The home screen's sky filling the screen and the words written on
  it above the arch, as the home screen's header is. The most immersive of the three. But a title above the picture
  and its buttons below it splits the question from its answers; the paragraph on a noon or a sunset sky needs a
  shade or a plate to be read (white on the palest blue is under 4.5:1), and the cover's sky passes through every
  hour; and large text on a busy picture is what makes a screen look like a poster rather than a product.

Why A: it is the only one where the picture is the app (the same code draws the home screen at its lowest
graphics level, so it costs nothing at a first launch and looks the same on any phone), where the day can really
pass, where every word keeps its contrast whatever the sky does, and where leaving is not a change of place: the
home screen has the same sky, the same arch, the same land, the place and the prayer written where the welcome
wrote them.

## 3. What it is now

Three moments on one sky.

1. **The cover.** Minhad's mark and name at the top of the sky. Under them the day passes by itself: the Sun comes
   up on the left, crosses its arch and sets on the right; the part of the path it has travelled turns gold; each
   prayer's mark turns gold as the Sun reaches it and a ring of light leaves it; a small capsule of glass under the
   arch names whose time it is (with the prayer's own little sky, as in the home screen's list). The sky's colours,
   the dunes' light, the stars and the Moon are the home screen's. The night passes quickly, and it begins again.
   A finger dragged across the sky takes the Sun along its path, with a tick at each prayer, as on the home screen;
   let go, the day goes on from there. On the page: "Prayer times from the sky above you", the home screen's own
   hint under it ("Drag the sky to follow the Sun", which goes once the sky has been dragged), and one button.
2. **The place.** The Sun stands in the middle of the morning. On the land, "you are here": a point of light with
   rings lying on the ground round it. "Prayer times for where you are", the reason in two short sentences (the
   words of 0.25, which say truthfully where the location goes), "Use my location", "Choose a city instead".
   - Allowed: the buttons go; at the top of the sky, where the home screen has them, the place's name appears on
     glass ("Finding your place…" until it is known) and under it its next prayer and time ("Asr · 3:09 PM"); a
     ring of light goes out from the point on the land, the phone gives a tap, and a second and a half later the
     welcome goes on by itself. If the place is not found within three seconds it goes on anyway, and the name
     appears when it comes.
   - Refused, or "Choose a city instead": the location page opens over the welcome. Closing it (a city chosen or
     not) comes back to the welcome, at the Adhan; a chosen city's name and next prayer are then in the sky.
3. **The Adhan.** The hour before sunset. Under the arch a round button of glass: it plays the opening of the
   default voice (Makkah: the first two takbirs, about fifteen seconds), with its sound going out in rings and a
   line of gold round the button for how far it has come; touched again, it stops. "Hear the Adhan at each prayer",
   "Change it any time on the Adhan tab.", "Turn on the Adhan", "Not now".
   - "Turn on the Adhan" turns the alerts on and Android asks for notifications (13 and later). Then, only where
     Android does not yet let Minhad ring at an exact time, the words of this same moment change ("The Adhan, on the
     minute"; "Allow “Alarms & reminders” so the Adhan sounds on the minute. Without it, it may come late.") and
     the button opens Android's page for it. No page of its own.
4. **The way out.** The words and the buttons go, the Sun goes round its path (the shorter way) to the start of the
   prayer time it really is, and the home screen comes in with its own opening (the one it plays when Minhad
   returns after a long while: its sky runs on from there to this moment, the place, the prayer and the countdown
   settle, the day's times come up). The place and the prayer are where the welcome had written them.

**Progress** is the Sun: the morning, the evening, now. There are no dots.

**Sizes.** One build for every screen: the sky above at the whole width, the land flowing into the page, the words
and the buttons on the page.
- The horizon stands as low as the longest of the welcome's four texts allows (between 26 % and 53 % of the height),
  so it does not move from one moment to the next, and the buttons are always in the same place.
- The arch is as high as the room under the mark allows and never higher than two fifths of the width. Where that
  would leave it under most of its height (a small phone), the mark stands beside its name instead of over it.
- A tablet or an unfolded phone, upright or on its side: larger type, the sky as a panorama, and the words and the
  buttons together as one group in the middle of their part (no thumb has to reach the foot of a tablet).
- A phone on its side (too low for words over buttons): the mark and the place go to the corner of the sky where
  reading starts, so the arch has the sky's whole height; under the sky the words stand on the side where reading
  starts and the buttons beside them.
- A first version of the wide layout put the sky in one pane and the words in another, with the sky running out into
  the page along a seam. It was dropped on its renders: the seam fell on the sunset's end of the path (Maghrib and
  Isha faded into it), and a sky cut at its side is no longer a sky.
- The sky itself is never mirrored (the Sun rises on the left in Arabic too); the words and the buttons are.
- Text made larger in Android's settings: the lines one reads grow all the way; the titles and the buttons' words,
  large already, grow by at most a fifth and a third (as large titles do on an iPhone). Where even so the words do
  not fit (the largest text on a phone), they scroll under a fading edge and the buttons stay where they are.
- The upper sky is a little deeper than the home screen's (a shade from the top that is nothing at the horizon), so
  that the small words written on it ("MINHAD", the time's "PM") keep 4.5:1 at noon; measured at every hour.

**Both themes.** The page under the sky is the theme's own colour, as the home screen's.

**Motion** (when Android's "Remove animations" is off):
- The way in: the mark is drawn where the launch screen had it and settles to its place on a spring; the name, the
  Sun's path, the capsule, the line and the button follow one after another while the night turns to dawn.
- The day on the cover: one value (the fraction of the day shown) moved by one clock (`DayClock`): by itself, to a
  moment, or after the finger; always as a weight on a critically damped spring, so a change of mind keeps its speed
  and nothing bounces or cuts. Every move takes the shorter way round the day.
- From one moment to the next: the Sun travels to its new hour (about a second); what stands in the sky (the mark,
  the capsule, the point on the land, the place's header, the round button) comes and goes on springs; the words
  change in the reading direction on a spring and the buttons' words cross-fade in place.
- What is alive while a moment rests: the Sun's ring breathes (cover), the rings round the place go out, the
  Adhan's rings go out while it plays.
- What it costs: the moment shown is read while drawing. As the day passes nothing is composed again but the sky's
  own small holder (which hands the moment to the home screen's sky layer) and, six times a day, the capsule; the
  test counts it. At rest (the place, the Adhan) the clock asks for no frames at all.
- With "Remove animations" on nothing moves: the cover stands at a morning just after sunrise, each moment is simply
  there, the finger still takes the Sun (at once), and the test compares two frames four seconds apart, pixel for pixel.
- Haptics: the app's tick on every button; a tick at each prayer passed under the finger; a firmer tap when the
  place is found.

**TalkBack.** The sky is one thing: "The sky through a day, with the five prayers on the Sun's path. Drag to move
the Sun.", its state the prayer whose time it is, adjustable as a slider. Each moment's title is a heading and a
pane title (said when it comes). The place and its next prayer are said as one sentence when they appear ("Dubai.
Next prayer: Asr, 3:09 PM."), and "Finding your place…" before. The round button says "Listen to the Adhan" or "Stop".

## 4. What changed in what the welcome does

What each answer records is as it was: `setLocationMode(AUTO)` when the location is allowed (and the place is
looked for in the app's own scope); `setAlertsEnabled(true)` on "Turn on the Adhan" (off again on "Not now" after
going back from the exact alarms' words); Android's notification permission, then exact alarms where needed, as in
0.25; `completeOnboarding` at the end, and the welcome is left only once that is written. The differences:

1. **Background location is not asked on the way in.** It lives where it always did: Settings → Location →
   "Background updates" (shown while the location follows the phone), with the same disclosure in a dialog before
   Android asks. Nothing new was needed there. Until the user turns it on, the place is refreshed whenever Minhad is
   opened (as it always was for whoever said "Not now").
2. **A city is chosen in the middle, not at the end.** Until 0.32 "Choose a city instead" (or a refusal) went on to
   the Adhan's page and opened the location page after the welcome was done; the welcome then ended in a list. Now
   the location page opens at once, over the welcome (`MainActivity`: it is no longer put in the welcome's place),
   and closing it returns to the welcome. So everyone leaves through the home screen, a chosen city gets the same
   moment of recognition, and a refusal leads straight to the other way of giving a place. Nobody is held: closing
   the location page without a city goes on to the Adhan, and the welcome ends on a home screen that says "Set
   location", as before.
3. **A refusal of the location** opens the location page at once (it used to go on silently to the Adhan first).
4. **A button tapped twice acts once.** From a tap until the next moment has settled (0.42 s) nothing else is taken.
   The helper of the phone's screens had found that two quick taps on the cover's button answered the place's
   question too (with the permission already given, it skipped that page). The buttons also keep their place from
   one moment to the next now, which is what made that possible, so the guard matters more.
5. **The exact alarms' words** are part of the Adhan's moment, not a page.
6. **The status bar's and the navigation bar's signs**: the navigation bar's are dark in the light theme on the
   welcome too (its foot is the page's colour now, not the Earth's night).

## 5. Honest wording

- The location's reason is 0.25's audited text, unchanged: "Minhad uses your location to work out your prayer
  times. Your location is never sent to Minhad." (Not "it stays on this phone": Android's geocoder, the map when it
  is open, the user's own watch and Android's backup can receive it.)
- The sky of the cover is a model day (Makkah on 19 April 2026, a spring day, by the app's own engine): it shows no time in
  figures and claims nothing about the user's times. The first real figures are the user's own place and next
  prayer, from the engine, for their place.
- No religious text was added. The words under the arch are the prayers' names.

## 6. The files

- `app/src/main/java/com/noor/app/ui/onboarding/OnboardingScreen.kt`: the three moments, what each answer does,
  the layout for every size (`Spec`), the pieces written in the sky.
- `.../onboarding/WelcomeSky.kt`: the model day (`WelcomeDay`), the clock (`DayClock`), the sky with the path, the
  marks and the point on the land (`WelcomeSky`, over the home screen's `SimpleSkyLayer`).
- `.../onboarding/WelcomeArt.kt`: the mark, and What's New's sign tile (the four symbols of 0.25 are gone).
- `MainActivity.kt`: the location page opens over the welcome; the navigation bar's signs.
- Strings: six new (`welcome_sky_desc`, `welcome_finding`, `welcome_place_next`, `welcome_listen`, `welcome_stop`,
  `welcome_volume_off`), eight gone (the cover's four rows), in both languages.

## 7. The critique rounds after the build (a second helper, 30 November 2026)

The first helper was stopped by a usage limit in the middle of its critique rounds; a second one went on from its
branch. Every round: the renders read one by one (English and Arabic, every size, the motion frames as stills) as a
designer at Apple would read them, what is not yet right written down, fixed, drawn again.

**Round 1** (on the renders the first helper left):
1. *A word cut in half while it changes.* In the motion frames the gold button's words, changing from "Continue" to
   "Use my location", were drawn in the old words' box for a moment ("Jse my locatior"). Words that change in place
   are never clipped now (`Label`: `SizeTransform(clip = false)`).
2. *Two things through each other.* Going from the cover to the place, the place's name and next prayer came in at
   the top of the sky while the mark was still leaving the same place: "Asr" through "منهاد". The mark now fades in
   the first part of its spring, and the place's header comes in only once the mark is all but gone.
3. *The place's question under its own answer.* Where a place was already known (a second pass through the welcome,
   a restored backup), the place's name stood in the sky over "Prayer times for where you are · Use my location":
   the answer shown before the question. The question is now asked under an empty sky; the place appears there when
   it is given (found, or a city chosen) and on the Adhan's moment.
4. *A ring cut by the screen's side.* Deep in the night the Sun's mark under the horizon runs along the path off the
   screen's side, and at one in the morning it was a half ring at the edge. It now fades out before it reaches the side.
5. *Arabic a size too small.* Plex Sans Arabic at the Latin's size reads a size smaller (its letters sit low in the
   line, with marks above and below): the Arabic reason and hint are a point larger, their lines two points taller.
6. *The Latin name's letter spacing grew with the text size* while its letters did not ("M  I  N  H  A  D" at 200 %).
7. *Words touching the button* at the largest text: a breath (8 dp) is always kept between the words and the buttons
   (the words scroll under their fading edge before they would touch).
8. *The mark crowding the arch* on a short wide screen (an unfolded phone on its side): 12 dp more air over the arch
   where the mark stands beside its name.
9. *The volume's note on the disc's ring*: it now stands just under it.

**Round 2** (on the renders of round 1, and what the design test measured on them):
1. *"MINHAD" at 4.2 to 4.5:1* on the pale tops of the sky just after sunrise and before sunset (the test's every
   half hour; the first helper's deeper sky had not been measured yet). The shade from the top of the sky is a little
   deeper and held through the upper half (where the mark stands) before it fades out at the horizon: 4.5:1 at every
   half hour, and the gold name in a landscape corner over 3:1.
2. *A button squeezed under 48 dp* (45 dp) on an unfolded phone on its side: the room the horizon leaves for the
   words and buttons now counts the gap that is really drawn between them (28 dp on a large screen, the breath on a
   phone).
3. *The reason not whole at 130 % text on a small phone* once the breath was added: the air over the words gives way
   first (at least 6 dp), so the breath costs the words nothing.
4. *The rule of the mark and the place, held by a test*: the two are never seen at once at any point of either
   spring (`markAlpha`, `placeAlpha`, `WelcomeMotionTest`), so the round 1 fix cannot quietly come undone.

**Round 3** (on the renders of round 2): nothing clipped, crossed or squeezed in any size or language, every word at
its contrast at every hour. What is left is judgment, in section 10.

## 8. The renders (`app/build/design/welcome/`, written by `WelcomeDesignTest`)

`<size>` is one of `phone` (412 × 915 dp), `phone_150` and `phone_200` (text at 150 % and 200 %), `small` (360 × 640),
`small_130`, `tiny` (320 × 568), `fold` (an unfolded phone, 673 × 841), `fold_turned` (841 × 673), `landscape`
(a phone on its side, 915 × 412), `tablet` (800 × 1280) and `tablet_turned`; `<lang>` is `en` or `ar`. Dark theme
unless named.

| State | Files |
|---|---|
| The cover | `0_cover_<size>_<lang>.png` |
| The cover through the day (every two hours, phone, English) | `0_cover_day_01h.png` … `0_cover_day_23h.png` |
| The place's question | `1_place_<size>_<lang>.png` |
| The place found (name and next prayer in the sky) | `1_place_found_<size>_<lang>.png`; Arabic-Indic digits and 24 h: `1_place_found_digits_24h_phone_ar.png` |
| The Adhan | `2_adhan_<size>_<lang>.png`; no place found: `2_adhan_noplace_phone_en.png`; playing: `2_adhan_playing_phone_en.png`; alarm volume off: `2_adhan_volume_off_phone_en.png` |
| The Adhan, exact alarms | `3_adhan_exact_<size>_<lang>.png` |
| Light theme | `light_0_cover_phone_<lang>.png`, `light_1_place_phone_<lang>.png`, `light_2_adhan_phone_<lang>.png` |
| Animations off ("Remove animations") | `still_soon.png`, `still_later.png` (the same pixels four seconds apart) |
| Motion, as stills (ms after the start of each) | `motion_in_*` (the way in from the launch screen), `motion_day_*` (the day passing by itself), `motion_drag_*` (a finger on the sky), `motion_to_place_*`, `motion_found_*`, `motion_to_adhan_*`, `motion_listen_*` (the preview playing), `motion_out_*` (the way out to the home screen) |

The three concepts side by side: `app/build/design/welcome_concepts/` (`WelcomeConceptsTest`). The old welcome
(0.25 to 0.32), for comparison: the five pages of `WelcomeDesignTest` in 0.32.

## 9. What was tested, and what was not

Tested (Robolectric, the app's real code, software renders; no phone, no emulator):
- `WelcomeDesignTest` (one test, many parts): every state above drawn; every word measured against the pixels
  really under it (the same frame drawn again without its words): 4.5:1, 3:1 for large words on the sky; the cover at
  every half hour of its day on a phone, a small phone and a phone on its side, in both languages; no word cut off
  (text up to 130 %; larger may scroll, and every word must still be there); no two texts overlapping; every button
  whole and at least 48 × 48 dp; one heading per moment; English shows no Arabic but the logo, Arabic no Latin
  letters; what each answer records (the location allowed, refused, a city instead; the Adhan on with notifications,
  then exact alarms not allowed and Android's own page for this app; "Not now"; back from the exact alarms' words
  and "Not now" turns the Adhan off again); that the background location is not asked; the way back, and that on the
  cover the back gesture is Android's; a button tapped twice acts once (each of the three); the preview plays the
  default voice's opening at 70 % (35 % on a phone set to silent), stops on a second tap, when the moment is left,
  going back, and the welcome ending; with the alarm volume at nothing it says so and plays nothing; the app's own
  player takes the opening; TalkBack hears the place and its next prayer as one sentence; with animations off the next
  moment comes at once and nothing moves after; with motion on, seventeen seconds of the day passing recompose the
  welcome at most twice.
- `MainFlowTest`: the app started as a phone starts it: cover, "Choose a city instead", the location page over the
  welcome, a city chosen, back to the welcome at the Adhan's moment with the city in its sky, "Not now", the home
  screen for that city, the welcome recorded as done.
- `WelcomeDayTest` (the model day, its moments, its pace, where the way out goes), `WelcomeMotionTest` (the mark
  and the place never through each other).
- `ScreenshotTest` (`42_onboarding_en`, `43_onboarding_ar`), `PagesDesignTest`, `WhatsNewDesignTest`,
  `WelcomeConceptsTest` still pass.

Not tested, because there is no phone or emulator here:
- Android's real permission dialogs and the order they come in, the exact alarms' settings page, coming back from it.
- The sound of the preview (Robolectric's player is silent), its volume, and the audio focus with other apps.
- The feel: the finger on the sky, the springs at 60 and 120 Hz, the haptics, the frame time on an old phone (the
  welcome draws the home screen's lowest sky, no shader, which should cost little; `smooth.yml` on an emulator would
  measure it, and the lead can run it).
- TalkBack itself (only the semantics it reads were checked), gesture and three-button navigation bars, display
  cutouts on a real phone.

## 10. What I would still improve

- **At 200 % text the title and the reason are nearly one size** (the title grows to 1.2 times, the reason all the
  way). The title stays bold, so the order still reads, but iOS keeps a larger step at its largest sizes. Letting
  titles grow further costs room on small phones; it wants a device to judge.
- **The place's question has an empty upper sky** until it is answered (the answer appears there). It is the
  story of the moment, but a designer could ask for something there; I would not add words.
- **The day on the cover is a model day** (a spring day in Makkah). A welcome that knew the phone's time zone could
  show the sky of the user's own hour before asking anything; it would still have to be honest that the times come
  only once the place is given.
- **The preview's sound has never been heard** in this design: its level against the haptics and the rings wants a
  phone.
- **Motion was judged in stills.** The springs' stiffness and the order of the way in were chosen on frames, not on a
  screen in the hand.

## 11. The review round (`fix/033-review-welcome`, 30 November 2026)

The independent review ("would Apple ship this?", `docs/briefs/033_DESIGN_REVIEW.md`, section 1) said: ship after
fixes. Every point of it was acted on, and one more from the lead's code review.

**MUST**
1. *The Sun said another hour than the place's header.* "Asr · 3:09 PM" stood over a Sun low in the morning (the
   place's moment) and then over a Sun near sunset (the Adhan's): the sky contradicted the time it showed. Now, once a
   place is known and shown (found, or on the Adhan's moment), the Sun goes to where the hour is there: between the
   marks of the prayer whose time it is and of the next (the one the header names), as far along as the place is
   between those two prayers (`WelcomeDay.between`, `PlaceFound.sky`). The model day's clock times are not the
   place's, so the Sun is placed by the prayers, not by the clock: the next mark ahead of the Sun is always the prayer
   the header names, at any hour, through midnight too. When the place is found the Sun travels from the morning to
   that hour, and stays there on the Adhan's moment; the way out goes from there to the start of that prayer's time,
   where the home screen's own sweep begins. Without a place, the morning and the evening as before.
   Locks: `WelcomeDayTest.aPlacesHourIsBetweenItsPrayersMarks` (every pair of prayers, every point between),
   `WelcomeDesignTest` (`sunWhereTheHourIs`: on every `1_place_found_*` and `2_adhan_*` the Sun is in the time of the
   prayer before the header's and the next mark ahead of it is the header's).
2. *An empty foot of the screen while the place is shown.* Both buttons went and nothing replaced them. Now the gold
   button stays where it is and says "Continue" (the welcome still goes on by itself a moment later; a tap goes at
   once); "Choose a city instead" goes, and is hidden from TalkBack too. Lock: `1_place_found_*` must show a whole
   "Continue" button (`page`), and a scenario that "Continue" there goes on at once.

**SHOULD**
3. *"Shuruq" floating in the middle of the sky*, far from the Sun rising at the arch's foot (worst on a phone on its
   side). The cover's tag now stands beside the Sun, on the inside of its arch (`SunTag`, placed by `BesideSun` in
   the layer at each frame: nothing is composed or measured again as it moves, the composition count of the day's
   seventeen seconds is still held). It follows the Sun through the day and under the finger; deep in the night,
   where the Sun is far under the land, it goes back to the middle of the arch, smoothly. Locks:
   `WelcomeDayTest.theTagStandsBesideTheSun` (on a phone, a small phone and a phone on its side, at 2001 moments of
   the day: inside the sky over the land, clear of the Sun's ring, within 60 dp of the Sun while it is up, at rest in
   the arch's middle at night, never a jump of more than 12 dp between neighbouring moments; Shuruq's tag on the
   rising side, Asr's on the setting side), `WelcomeDesignTest` (the still cover's tag on the rising side at every
   size and language; no text overlapping it at any half hour of the cover's day).
4. *"Alarm volume is off", a small capsule on the horizon.* The note is now in the moment's words, in place of the
   line under the title: a plate with the sign of a muted speaker, the Adhan tab's own sentence ("Alarm volume is at
   zero: the Adhan will be silent.") and a gold "Turn up". It is said as soon as the Adhan's moment comes (the Adhan
   rings at the alarm volume, so it matters before anything is played), and again when Minhad comes back to the front.
   "Turn up" is the user's own tap: the alarm volume is set to six tenths of its range with Android's own volume panel
   shown (`AudioManager.setStreamVolume(STREAM_ALARM, …, FLAG_SHOW_UI)`, an ordinary call that needs no permission),
   and the opening plays at it; where Android does not let it be changed (Do Not Disturb on some phones), Android's
   sound settings open instead, as the Adhan tab's "Open sound settings" does. The horizon counts the note's height,
   so nothing moves when it comes. Lock: the volume scenario (said at once, "Turn up" raises the volume, plays, and
   the note goes) and its renders at five sizes in both languages.
5. *Two Arabic words for prayer times.* The cover said «أوقات الصلاة», the place «مواقيت الصلاة». The app says
   «أوقات الصلاة» everywhere else (eight strings against one), so the place's title is «أوقات الصلاة حيث تكون».
   (Outside the welcome, two strings still say «مواقيت»: Studio's `studio_tpl_timetable_desc` and the watch's
   `settings_times`; they belong to other helpers' areas and were left for the lead.)

**NIT**
6. *"م3:09".* The AM/PM's space was written into its own text (" م"), and in Arabic a space at the start of a
   right-to-left text is lost. Now the header's large time and its marker stand one space apart, the space of the
   marker's own type, as the rest of the app writes a time ("5:28 ص" on the Adhan tab, `Formatter.timeText`: a plain
   space); the capsule's one-line form uses a no-break space of the same width. (The first draft of this round used a
   thin space, 0.6 of the digits' own; the lead asked for the rest of the app's spacing, so it is a whole space now.)
   Lock: `thinSpace` on every `1_place_found_*` (between 2 and 8 dp, on the side where reading ends).
7. *A tablet's column was a phone's.* On a tablet (and a large unfolded screen) everything is a size larger: title
   48 sp (was 40), the reason 23 sp (20), the hint 19 sp (17), the buttons' words 20 sp and the button 64 dp, the
   column 600 dp, the round button 100 dp, the mark 68 dp and its name 56 sp, the place's header and the moment's tag
   a size up, a 40 dp gap between the words and the buttons.

**The lead's code review: Back from the location page.** Opening the location page from the welcome and pressing
Back without choosing a city went on to the Adhan's moment, and the welcome could end with no place at all. Now
coming back from the location page goes on to the Adhan only where a place is known (read from the settings store
itself, which the location page has just written); otherwise the place's question is asked again. There is no way to
skip the place: the question always offers "Choose a city instead". The one way on without a place's name is the
location allowed and not found within three seconds: the place follows the phone and comes by itself, and until it
does the home screen shows its "Set location" state (`NoLocation`). Lock: `MainFlowTest` (Back from the location page
with nothing chosen: the place's question again, not the Adhan's, the welcome not done; then a city chosen: the Adhan).

### 11.1 Finished (6 December 2026, after the usage-limit pause)

The round above was written on 30 November and saved unbuilt when the helper stopped. On 6 December it was built,
tested, looked at and finished:

- **Built and run.** The work-in-progress compiled. One lock was wrong, not the screen: `WelcomeDayTest.theTagStandsBesideTheSun`
  asked Asr's tag to have its centre in the setting half of a 360 dp phone, but the tag stands on the arch's inside
  (towards its middle), and a 120 dp tag beside a Sun 0.6 of the way across has its centre just left of the middle.
  The lock now says what is meant: Asr's Sun is in the setting half, its tag reaches 8 dp or more into that half, and
  it stands on the arch's inside of the Sun (never across on the rising side).
- **The volume note at 200 % text** (`2_adhan_volume_off_phone_200_en`) set its sentence in a column of two words a
  line, four lines beside "Turn up". Where the words beside "Turn up" would take four lines or more, "Turn up" now
  stands under them at the end where reading ends (`Spec.cardStacked`, measured with the rest of the words' height so
  the buttons still never move), and the sign grows with the text (up to 1.5 times) and stands by the first line.
  Lock: on every volume render (five sizes, two languages) the note's words take no more than three lines and "Turn
  up" is whole on its plate.
- **The AM/PM's space** is the app's own plain space (item 6 above).
- **Looked at, every changed picture** (`app/build/design/welcome/`): `1_place_found_*` (the Sun between the Dhuhr
  and Asr marks under "Asr · 3:09 PM", "Continue" where the buttons were), `2_adhan_*` (the same Sun),
  `motion_found_*` and `motion_to_adhan_*` (the Sun travels from the morning to the place's hour as the name comes in,
  and stays there on the Adhan's moment), `motion_out_*` (from there back to the start of Dhuhr's time, where the
  home screen's own sweep begins), `0_cover_day_*h` and `0_cover_*` (the tag beside the Sun all day: Fajr's in the
  arch's middle at night, Shuruq's by the rising Sun, Dhuhr's under the top, Asr's and Maghrib's on the setting side),
  `2_adhan_volume_off_*`, the tablet's `*_tablet_*` and the Arabic `1_place_found_*_ar` ("3:09 م").

**Tests run** (Robolectric, no phone): `WelcomeDayTest` (7), `WelcomeDesignTest`, `WelcomeMotionTest`, `MainFlowTest`
and `ScreenshotTest` (one method each, the last with its onboarding shots `42_onboarding_en`, `43_onboarding_ar`):
all pass.

**Not done, and why**
- *On a phone on its side the cover's tag lies over the Sun's path* just after sunrise (`0_cover_landscape_*`): the
  arch is shallow there and the tag, beside the Sun on the arch's inside and kept above the land, meets the rising
  line at its own left end; the line runs under the glass. It reads as the path leading to the name, and moving the tag
  off the line would take it far from the Sun (what the review asked against) or below the horizon. Left as it is.
- *No device:* the volume panel that "Turn up" brings up (`FLAG_SHOW_UI`), Do Not Disturb's refusal, TalkBack's
  reading of the note and the springs in the hand are all untested on a phone.
- *Outside this area:* two strings still say «مواقيت» (Studio's `studio_tpl_timetable_desc`, the watch's
  `settings_times`, plus the widget description `widget_today_desc`); they were left for the lead.

