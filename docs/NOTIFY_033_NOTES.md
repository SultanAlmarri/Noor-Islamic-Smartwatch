# 0.33: the notification's layout, steady from one second to the next (area NOTIFY)

The owner, 30 November 2026, with a screenshot of his Galaxy (One UI, the phone in Arabic with Arabic-Indic digits,
Minhad in Arabic with Western digits; the notification expanded: «−7:48:06» and «الفجر» on the first line, then
«5:25 ص», «أم سقيم الثانية، دبي», «20 جمادى الآخرة 1448 هـ»): "By the way the notification layout is still changing (how is
this not fixed by now?!)". The screenshot shows where the owner is: kept on the owner's PC,
not here (25 December 2026; so are the other pictures these notes speak of that named the place).

He was right: it had been "fixed" in 0.27, 0.28 and by 0.33's background helper, and each time the tests could not see
the cause. Branch `fix/033-notify`. Everything below was tested in Robolectric (software Android, its own fonts plus
one font of Android's own loaded on purpose): nothing here was run on a phone.

## What his screenshot shows

It is the **Live Update** (Android 16's template, `StatusNotification.buildLive`), not Minhad's own custom view: the
first line is the template's title (bold), holding the countdown and the prayer's name with an em space between them
(form 7, `TITLE_NAME_ONLY`: the prayer's time has been moved off the line); then the template's text, in the order
`buildLive` writes it: the time, the place, the date. (The custom view writes the date above the place, and its prayer's
name over its time beside a large countdown on the time's baseline.) So the lead's first guess (the custom view's text
autosized every second) is not what his screenshot shows; it is a real defect too (below), but his notification was
changing in its Live Update.

## Cause found

**Every decision about the layout depended on the digits of that second, measured in the phone's font, which may draw
its digits at different widths.**

1. **The Live Update's first line.** Each second (`StatusTicker` re-posts it), `fitTitle` chose the line's form by
   measuring the countdown of that second: "−7:48:06  الفجر · 5:25 ص" if it fits, tighter spacings, then the name alone
   with the time on the next line. In a font whose digits differ in width, a line at the edge of its room fits with
   some digits and not with others, so **the prayer's time jumped between the first line and the second, and the
   notification grew and shrank by a line, from one second to the next**. Robolectric's Roboto has tabular digits (all
   one width), so no test could see it. His screenshot is consistent with a font whose digits are not all one width:
   in «1448» the "1" stands 2.5 px closer to the "4" than one "4" to the next (at 1080 px; a tabular "1" in Roboto would
   stand further, not closer). That is evidence, not proof: Samsung's font itself is not available here.
2. **The countdown's size in Minhad's own notification** (when the Live Update is off or not promoted). The countdown
   is autosized by the shade (`autoSizeTextType="uniform"`) in its share of the row; 0.28 relied on `tnum` to keep its
   width the same every second. A font without tabular digits (or without a `tnum` feature) changes the width each
   second, so the autosized size changes, and with it the countdown's baseline and the gap to the prayer.
3. **When the countdown loses a character** (−10:00:00 to −9:59:59, −1:00:00 to −59:59), in any font: the plan (the
   shares of the row) was made for the text of that moment, so at the next rebuild the shares, the prayer's size and the
   countdown's size changed; the Live Update's form could change too.
4. **Android's Chronometer** (where the phone's digits are Minhad's and no Live Update) is autosized the same way, so
   with such a font it would change size each second too.

## Evidence (the new test on the code as it was)

`StatusSteadyTest` renders the notification every second (custom views collapsed and expanded, re-applied each second
onto the views as SystemUI does, and laid out afresh every minute; and the Live Update's lines) with the shade's and
the app's font **Arvo** (one of Android's own fonts, in Robolectric's native graphics; its digits are 40 to 63 px wide
at 100 px: not tabular) and with Robolectric's **Roboto** (tabular). On the code as it was (only a test hook added for
the font), it failed: 78 624 layouts, **33 561 changes from one second to the next**:

| Where | Changes from one second to the next (Arvo) | (Roboto) |
|---|---|---|
| Custom view collapsed: the countdown's size | 3 303 | 31 (at the turns) |
| Custom view collapsed: the countdown's drawn width | 12 655 | 5 |
| Custom view expanded: the countdown's size | 13 203 | 35 (at the turns) |
| Custom view expanded: the countdown's drawn width | 3 855 | 1 |
| Other texts' sizes, views' places (at the turns, the plan changing) | 55 | 48 |

The Live Update with Arvo, on the owner's moment (−7:48:06 to Fajr), as 0.32 chose its first line: on a 356 dp phone in
Arabic the card went from 4 lines (time on its own line) at −7:48:06 to 3 lines at −7:48:05 and back at −7:48:04, and
so on; in English the time lost and regained its AM/PM ("Fajr 5:25",
"Fajr 5:25AM", "Fajr 5:25 AM") from second to second. (The test of 0.32 could not see any of it: with Roboto the digits
are one width.) Counted over 244 runs (61 phone widths from 340 to 460 dp, two languages, ten minutes from his moment and
the two minutes around −1:00:00), 0.32's way of choosing the first line changed it within **77 runs with Arvo**, and
within 39 with Roboto (those at the hour's turn, where the countdown loses two characters); now within none.

## The fix (font-independent)

- **The Live Update's form** is chosen for the countdown as it reads at its longest in its period with every digit the
  widest of its set in the title's font (`liveTitle`, `fitTitle(..., sizing)`, `titleSizing`); the line shown holds the
  real countdown. The choice no longer depends on the digits at all, so it is the same every second whatever the font;
  and a line that fits with the widest digits fits with any.
- **The period** (`Content.periodFrom` / `periodTo`, `longestText`): before a prayer the countdown is longest as it
  begins (but not over 9:59:59 once under ten hours: "Decided" below), after it at the end of its "since" period. The
  notification is planned for that text, so nothing changes at −1:00:00 → −59:59 until the prayer's time.
- **Minhad's own countdown keeps one width** (`CountdownFit.steady`), so the shade's autosizing gives it one size:
  - with a font whose digits are all one width (Roboto, most phones): the text as before; where it has a character
    fewer than the period's longest (−59:59 where it began at −1:00:00), the missing digits and colon are written
    beside it **transparent**, on the side towards the prayer: the same glyphs as the longest form, so exactly its width
    at any size;
  - with a font whose digits differ in width: each digit narrower than the widest of its set stands in the middle of a
    slot of that width, padded by a transparent zero of the same font stretched with a `ScaleXSpan` (a no-break space
    was tried first: it can come from another font, at another width, next to some digits), the view's text laid out
    linear with subpixel positions (`setPaintFlags`, so advances scale exactly with the size; the plan is measured the
    same way), and its height held a little under its planned size (`heightCap`, a top padding; its text stays at the
    row's foot), so that where the shade is as wide as estimated or wider its size is never decided by a few 64ths of a
    pixel of width.
  It is spoken as the plain countdown (`setContentDescription`). All of it survives the notification's trip to the shade
  (spans, paint flags, padding: checked through a Parcel).
- **Android's Chronometer** is used only where the phone's font draws the digits all at one width
  (`CountdownFit.tabular`); otherwise Minhad draws the countdown (the path the owner's phone already uses).

Nothing cut, no dots, nothing left out; the prayer always with its time; the same sizes as before where the countdown
is at its longest; normal height; both languages.

## Tests

**`StatusSteadyTest`** (new, one method, about 3 minutes): with the fix, 78 624 custom-view layouts and 175 924 Live
Update lines, **no change from one second to the next** but these, which it checks separately:

- the Hijri date at midnight (4 runs): what the notification says changed, so its layout may;
- the ten-hour turn (72 runs, −10:00:00 to −9:59:59 in London's long night): the layout changes once, the countdown a
  step larger, never smaller (below, "Decided");
- with Arvo in a shade **narrower than estimated** (×0.8), the countdown took one size and then the next one step apart
  (0.5 dp) in 1 of 36 runs; everything else held. Its width matches its longest form only to within a few 64ths of a
  pixel (glyph advances are laid out in steps of 1/64 px), and where its share of the row falls within that of a size
  step, autosizing can take either. As estimated or wider the countdown's height is held to its plan, so this cannot
  happen there; with a font whose digits are all one width (Roboto, most phones) it cannot happen at all.

What it runs: the owner's case (One UI 411 dp, Minhad in Arabic, Western digits, his screenshot's moment) through three
hours of seconds, collapsed and expanded, re-applied each second onto the views as SystemUI does and laid out afresh
every minute (the same); 360, 384 and 411 dp, Arabic and English, the shade as estimated, a fifth narrower and a fifth
wider, through ten seconds, the two minutes around −1:00:00 and the two around −10:00:00; the countdown's spans, paint
flags and padding written to a Parcel and read back (as Android sends a notification to the shade): the same; the Live
Update on phones 340 to 460 dp wide, every second of ten minutes and of the two minutes around −1:00:00, both languages:
its first line's form and its second line the same throughout. On the code as it was, it failed (above).

Also run, all passing: `StatusNotificationFitTest`, `StatusNotificationTest`, `StatusCountdownServiceTest` (its reading of
the countdown changed: it reads the countdown as spoken, and checks that what is drawn, less the transparent padding, is
the same), `StatusRaceTest`, `StatusRefreshWindowTest`, `StatusBlockedTest`, `StatusTickerTimingTest`, `LiveUpdateTest`,
`NotificationTestsTest`, `ScreenshotTest` (11 classes, one test each; the last run of all of them together passed).

Contact sheets (before | after, each frame under the last, two red lines where the first frame's countdown begins and
ends), kept on the owner's PC (a selection: the owner's case collapsed and expanded, ten seconds at 360/384/411 dp in both
languages, the hour's turn, the ten hours' turn; the Live Update's card as 0.32 chose its lines beside now). The full set
is written by the test to `app/build/steady/` (one sheet per font, run, view, language and phone).

## Decided

- **The last hour.** The countdown is planned for the longest it reads in its period, so at −1:00:00 → −59:59 nothing
  moves, and the countdown keeps its size through the last hour: it no longer grows a step there (0.28's notes: "21.5 dp
  ... to −1:00:00, 23.5 dp from −59:59"). That growth was a change of layout in front of the owner; the lead asked for
  none.
- **Ten hours.** Not planned for: Dubai's winter nights begin at about −10:00:00 after Isha's half hour, so planning the
  night for a tenth character shown for its first minutes would have made the countdown about a step smaller (and the
  Live Update's time more often on its own line) until Fajr. So where a period begins over ten hours the layout changes
  once, at −10:00:00 → −9:59:59, the countdown a step larger.
- **Roboto-like fonts unchanged.** With digits all one width and the countdown at its longest length, the text, its
  paint and every planned size are exactly as in 0.32 (`StatusNotificationFitTest`'s renders compared pixel for pixel:
  all 163 of its renders, `app/build/screenshots/55_status_notification_fit_*.png`, the custom views and the Live
  Update's cards on 360 to 448 dp in both languages, are identical to the code as it was, pixel for pixel).
- **The Live Update's countdown itself** is still drawn by Android in the shade's font: with digits of different widths
  its glyphs shift a little from second to second within the line (as every clock in such a font does). The line around
  it no longer changes.

- **Android's Chronometer** (the phone's digits are Minhad's, no Live Update; not the owner's phone) is ticked by Android,
  whose text Minhad cannot pad: its shares are planned for the period, but at −1:00:00 → −59:59 its text still grows a
  step in its box, as in 0.28. Making it steady would mean Minhad drawing it and re-posting every second with the screen
  on (the service and the ticker), on every phone where it now costs nothing; left as it is.

## Left for the lead and the owner

- **The Live Update tried again once a day.** Where Android does not promote the Live Update (on a Samsung, until
  "Live notifications for all apps" is on), `LivePromotion` shows Minhad's own notification instead and tries the Live
  Update again after 24 hours: for about 1.5 s each day the card changes form, then changes back. Not changed (it is how a
  later change of that Samsung switch is noticed; no app can read the switch). If the owner sees the notification change
  form once a day, this is why.
- **Seconds or minutes.** Where Android refuses to start the countdown's service from the background, the countdown is
  written to the minute ("−7:48") until the next moment it may start (0.22.4); the line is then shorter. Unchanged.

## Also found and fixed

- **A share of the row did not follow on an update** (`StatusNotification.weigh`): `LinearLayout.setWeightSum` does not
  ask for a new layout, and a text view of fixed size whose text changes does not either; so where the shade applied the
  new views onto those it showed, a box kept the share it was first laid out with. At midnight the date line kept
  yesterday's share (drawn at 33 px instead of 36 in the owner's case) until the shade inflated the notification again.
  Each weight sum is now followed by `setMinimumWidth(0)` (its default; View.setMinimumWidth always asks for a layout).
  Test: the fresh-against-re-applied check in `StatusSteadyTest` (36 differences before, none after).
- **The widest digit was chosen with rounded widths at whatever size the paint was last used** (`CountdownFit.widest`;
  `Paint.measureText` rounds up to the whole pixel): with digits of different widths the "widest" could change between
  calls, and the plan with it. Now measured unrounded at one size, ties to the first (0 with even digits, as before).

## Battery (looked at, fine)

- The ticker re-posts each second only while the screen is on: it stops on SCREEN_OFF (the service's receiver and the
  app's), each tick checks `PowerManager.isInteractive` and stops, and a rebuild while the screen is off arms nothing per
  second (`StatusTicker.start` schedules only when interactive). Unchanged.
- New per-second cost: measuring the countdown's digits for its padding (a few `Layout.getDesiredWidth` calls on one
  short string, two views) and one more RemoteViews action per box. Nothing else; nothing while the screen is off.
- Where the phone's font draws digits at different widths, Android's Chronometer is no longer used (it would be drawn at
  another size as its digits change): Minhad draws the countdown, as it already does on the owner's phone (the service and
  the per-second ticker while the screen is on).

## What cannot be tested here, and how the owner can confirm

- **Samsung's font.** Its real digit widths are not available in this session; Arvo stands for "a font whose digits
  are not all one width". The fix does not depend on which font it is: the Live Update's choice does not look at the
  digits, and the custom view's countdown is padded by measuring the digits in the font the app sees (the same system
  font the shade uses, as 0.28's plan already assumed).
- **How One UI draws the Live Update.** Whether Samsung re-lays the card out on each update is Samsung's; the text it is
  given is now the same every second except the countdown's digits.
- **To confirm on the phone:** open the shade with the notification expanded and watch it for a minute, then around a
  whole hour before the prayer (for example from 1:00:10 to 0:59:50 before it): the prayer's time stays where it is,
  the card does not grow or shrink, the countdown does not change size.

---

# Second session: the prayer's name beside its time, always (the owner's decision, 30 November 2026)

His words, with two screenshots of his Galaxy (One UI 8, the phone in Arabic, Minhad in Arabic with Western digits):
**"The prayer name should be beside the prayer time. This screenshot has the layout i want always (both for arabic and
english)."**

- **Wanted** (the owner's screenshot, 29 November, 1:29:52 PM, Minhad 0.31): the Live Update's card in
  three lines: «−1:39:09  العصر 3:09 م» (the countdown on the right, then an en space, the name, the time and «م»; no dot),
  then «زعبيل الأولى، دبي», then «19 جمادى الآخرة 1448 هـ». The first line ends well before the card's middle.
- **Not wanted** (the owner's screenshot, 30 November, 9:36:54 PM): four lines: «−7:48:06    الفجر» (an
  em space: the name without its time, form "name only"), «5:25 ص» on a line of its own, «أم سقيم الثانية، دبي»,
  «20 جمادى الآخرة 1448 هـ».

## The risk in the first session's fix

It chose the line's form once per period for the longest countdown with every digit the widest. On the room estimated
since 0.27 (the screen less 189 dp, then 6 % less) that is a few dp more than 0.32's per-second choice needed, and his Fajr
line already did not fit then: on his phone the time would have gone to its own line nearly always, the form he rejects.

## The measurement (his two screenshots, 1080 × 2520 px; bright pixel columns of the title row)

| | Wanted (Asr) | Not wanted (Fajr) |
|---|---|---|
| The card | x 37 to 1042 | the same |
| Minhad's icon | about 870 to 1002 (40 px from the card's edge) | the same |
| The title's right edge | 824 | 824 |
| The countdown | «−1:39:09» 599 to 824 (226 px) | «−7:48:06» 595 to 824 (230 px) |
| The name | «العصر» about 489 to 572 | «الفجر» 431 to 536 (after a 59 px em space) |
| The whole first line | **289 to 824: 536 px** | (name only) 431 to 824 |
| Digit height, title / date | 38 px / 31 px | the same |

- **The room One UI gives the first line:** from 824 px leftwards to the card's padding (40 px, as on the icon's side):
  about 747 px; 0.22.3 measured a title cut by One UI's dots at 278 dp of a "411 dp" screen: 731 px. So **731 to 747 px**.
  His wanted line used **536 px, 72 %** of it.
- **Minhad's measure against One UI's drawing.** What 0.31 and 0.32 chose on his phone pins it: Asr's line (no dot, en
  space; 536 px drawn) fitted the old estimate; Fajr's narrowest (about 560 px drawn: «الفجر» is 22 px wider than «العصر»)
  did not. The old estimate is (W − 189 dp) × 0.94: 548 px if his screen is 411 dp wide, 482 px if 360 dp. So Minhad
  measures a line at 0.98 to 1.0 of its drawn width (a 411 dp screen, his text about 1.3×) or 0.86 to 0.89 (360 dp at the
  usual size; One UI's title about 17 sp against Minhad's 16 sp, the date's 31 px digits fitting 14 sp at 3 px per dp).
  Which of the two his phone is cannot be told from a screenshot; both agree with every earlier observation (0.31
  reproduced his photos at 360 dp; One UI cut a line of 215 dp, as Minhad measures it at the usual size, on 28 November).
- **So the room, in Minhad's measure:** 731 px × 0.86 to 0.89 / 3 = 210 to 217 dp of a 360 dp screen (the screen less
  143 to 150 dp), or 731 px / 2.625 × 0.99 to 1.0 = 274 to 283 dp of a 411 dp one (less 128 to 137 dp).
  **`StatusNotification.ONE_UI_LIVE_DP` = 145** (was 189 since 0.27), then `LIVE_MARGIN` 0.94 as before: the estimate is
  **about 4 % (360 dp reading) to 12 % (411 dp reading) under the room measured**. 0.27's 189 dp came from that 215 dp line
  with his screen taken for 411 dp at the usual text size: on a 360 dp screen the same line gives 145 dp.

## The rule now

1. **Steady:** the form is still chosen once per period, for the period's longest countdown with every digit the widest of
   its set (first session). Nothing about the choice changed but the room and the forms.
2. **His screenshot's line first:** the countdown, an en space, the name and its whole time: «−1:39:09  العصر 3:09 م»,
   "−1:39:09  Asr 3:09 PM" (form 2, `TITLE_FIRST`). The roomier forms of 0.22 to 0.32 (an em space and a dot,
   "Asr · 3:09 PM", forms 0 and 1) are no longer used, so the line reads as his screenshot whatever the room.
3. **Where it does not fit, the time stays beside the name, step by step:** narrow spaces (3); for a Latin prayer the
   AM/PM closed up, then joined (4, 5); **the time without the AM/PM its prayer implies, now in Arabic too** (6: «العصر 3:09»,
   "Maghrib 5:40"; ص/م or AM/PM dropped only where the prayer says it: never Isha, Maghrib or Fajr after midnight, never a
   Dhuhr before noon, never a 24-hour time; the full time spoken by a TtsSpan and the ticker text); **new: the same with
   narrow gaps** (7, `TITLE_BARE_TIGHT`, only where the countdown does not stand next to the time's digits: an Arabic
   line, or a Latin one in a right-to-left shade; "Maghrib 5:40 −1:41:23" in a left-to-right shade would read as a
   subtraction, the 0.31 review). A shorter time than that does not exist without losing information (a 24-hour "17:32"
   has no marker to drop).
4. **Only then the time on its own line** (8, 9), the countdown alone last (10).
5. **Minhad's own notification** (when the Live Update is not shown): its prayer line written as his screenshot, "Asr 3:09
   PM" / «العصر 3:09 م» (until 0.32 "Asr  ·  3:09 PM"), collapsed and **now expanded too, on one line beside the
   countdown** (until 0.32 the name over its time); expanded, **the place, then the date** (until 0.32 the date first).
   Its least planned sizes expanded are now the collapsed view's (16 dp, 11 sp; were 20 dp, 13 sp), so the expanded row
   holds the line wherever the collapsed one does. The collapsed view keeps its second line "date · place" (one 18 dp row:
   three rows do not fit a collapsed notification's 48 dp).

## Where the time can still leave the first line (StatusLiveLayoutTest, Robolectric's Roboto, One UI's room as now estimated)

Every period of 12 days through 2026 (one in each month, Fridays included) in Dubai, Makkah, London, Istanbul and
Singapore; English and Arabic; Western and Arabic-Indic digits; 12- and 24-hour; both directions of the shade: 6 120 lines
per language and room, 110 160 in all.

| Room | The time on its own line |
|---|---|
| One UI 360, 384, 411, 448 dp at the usual text size (1.0×); Android's own shade 411 dp | **never** (form 2 in all but 10 English lines at 360 dp, form 5) |
| One UI 411 dp at 1.15× and 1.3× | never |
| One UI 360 dp at 1.15× | 14 of 12 240: English **Jumu'ah** only ("−4:49:00  Jumu'ah" with "12:20" at the widest digits does not fit) |
| One UI 360 dp at 1.3× | 837 of 12 240 (7 %): long names (Jumu'ah, Maghrib, الجمعة) with long countdowns |

So: on phones 384 dp and wider at any text size up to 1.3×, and on 360 dp at the usual size, never; on a 360 dp phone with
the text enlarged, sometimes. The owner's own two moments (Arabic and English, both digit sets) give exactly his wanted
line at the usual size on 360 and 411 dp («−1:39:09  العصر 3:09 م», «−7:48:06  الفجر 5:25 ص»), and keep the time on the
line at 1.15× and 1.3× on 411 dp.

## Also found and fixed in this session

- **Device kerning moved Minhad's countdown by a pixel each second** (any font): with hinted text the shade's text engine
  nudges glyph pairs by whole pixels, so in Roboto at 80 px "−7:47:59" was 312 px wide and "−7:48:06" 313 px
  (StatusSteadyTest, found once the expanded row's countdown took that size): its edge moved by a pixel from second to
  second, and in a share at the edge of a size step its autosized size could change too. The countdown is now laid out
  linear in every font (`CountdownFit.steady` sets LINEAR | SUBPIXEL also for fonts with even digits; the plan is measured
  the same way). Glyph positions of the countdown shift by fractions of a pixel against 0.32; nothing else.
- **"12:40 ص" would have lost its ص** (the new Arabic form): the after-midnight check looked for "AM" only. Fixed before it
  shipped; the test holds it (`StatusNotificationFitTest`, Fajr «١٢:٤٠ ص» keeps its marker).

## Tests run (all passing, Robolectric, this cloud machine)

`StatusLiveLayoutTest` (new; fails if, at One UI's measured room on 360 or 411 dp at the usual text size, any first line of
any period lacks the time; and if the owner's two moments are not exactly his wanted line), `StatusSteadyTest` (78 624
custom-view layouts and the Live Update every second: 0 changes), `StatusNotificationFitTest` (updated: the expanded prayer
on one line and beside the countdown in every layout, the place above the date; the Arabic AM/PM rules; no dot; the line
without its PM now first chosen at 1.375× on 411 dp, found by the test instead of fixed at 1.15×; English without its time
where Arabic has it: 4 of 384, was 8), `StatusNotificationTest`, `LiveUpdateTest` (the title now
"−2:27:44  Dhuhr 12:05 PM"), `NotificationTestsTest`, `StatusCountdownServiceTest`, `StatusRaceTest`,
`StatusRefreshWindowTest`, `StatusBlockedTest`, `StatusTickerTimingTest`: 11 classes, one test each, the last run of all of them together passing. `ScreenshotTest` was
not run again in this session (it does not draw the notification).

The first session's statement that with Roboto-like fonts the renders are "identical pixel for pixel" to 0.32 no longer
holds: the line's wording, the expanded view and the countdown's linear layout changed them on purpose.

## Renders (software, Robolectric's Roboto: the layout, not One UI's drawing)

- `docs/notify033/owner_layout_live_update_cards.jpg`: the Live Update's card (first line, then the expanded text) for his
  two moments, Arabic and English, both digit sets, One UI 360 and 411 dp at 1.0×, and 411 dp at 1.15× and 1.3×; under each
  at the usual size, the card on the room as estimated until now (189 dp) with this version's forms (Fajr's Arabic line at
  360 dp then needs form 6, «الفجر 5:24» without ص).
- `docs/notify033/owner_layout_custom_views.jpg`: Minhad's own notification, collapsed and expanded, the same moments, One
  UI 360 and 411 dp.
- Written by the test to `app/build/livelayout/` (PNG).

## What cannot be known here

- **His screen's width in dp and his text size.** The calibration covers both readings (360 dp at 1.0×, 411 dp at about
  1.3×); the estimate is 4 % under the room in the tighter one. If his phone's text size is raised further, or Samsung's
  card changes, the time can again leave the line where the table says it can (it is never cut: Android draws a line that
  does not fit with dots, so Minhad moves the time whole rather than let that happen).
- **Samsung's font.** Measured in Robolectric's Roboto; on the phone Minhad measures with the phone's own font, as One UI
  draws with it, so the estimate follows the font.
- **To confirm on the phone:** open the shade at any time of day; the first line should read like his wanted screenshot
  (countdown, name, time with ص/م), then the place, then the date; and stay so through each second.

---

# Third session: the code review's crash, and the design review's notification items (6 December 2026)

Branch `fix/033-review-notify`. Briefs: the independent code review (a must-fix crash) and
`docs/briefs/033_DESIGN_REVIEW.md` section 5. Everything below was tested in Robolectric (software Android); nothing was run
on a phone.

## The crash (must fix): Minhad stopped on Android 8 to 11 at every rebuild of the notification

- **Symptom (would have been):** on Android 8.0 to 11, as soon as the persistent notification is posted or rebuilt, the
  shade refuses it ("Bad notification posted ... can't use method with RemoteViews"); Android removes the notification and
  stops Minhad. Every rebuild (each prayer, midnight, each change of settings) again.
- **Cause:** the first session's fix for a share of the row that did not follow on an update (`StatusNotification.weigh`)
  added `setInt(box, "setMinimumWidth", 0)`. Android lets a RemoteViews call a view's method by name only where that method
  is marked `@RemotableViewMethod` on the phone's version; `View.setMinimumWidth` is marked only from Android 12 (API 31).
  Checked with `javap` on Android's own classes as Robolectric keeps them (android-all 8.0, 8.1, 9, 10, 11, 12 to 15):
  `setMinimumWidth` not remotable on 8.0 to 11, remotable from 12; `setMinimumHeight` remotable on all. Every other test ran
  at Android 14, so none could see it.
- **Fix:** `setMinimumHeight(0)` instead: remotable on every Android Minhad installs on (minSdk 26), and `View.setMinimumHeight`
  asks for a new layout the same way (it always calls `requestLayout`). The boxes' minimum height is 0 (their layouts set
  none; the test checks it on each version), so nothing else changes; StatusSteadyTest's fresh-against-re-applied check
  (the reason for the call) still passes.
- **Audit of every reflective RemoteViews call** (by method name) of the notification and the widgets, against API 26:
  `LinearLayout.setWeightSum`, `TextView.setPaintFlags`, `Chronometer.setCountDown/setBase/setFormat/setStarted` (via
  `setChronometer`, `setChronometerCountDown`), `View.setContentDescription`, `View.setMinimumHeight`: remotable from 8.0.
  `setViewPadding`, `setTextViewText`, `setTextViewTextSize`, `setImageViewBitmap`, `setViewVisibility`,
  `setOnClickPendingIntent` are RemoteViews' own actions (no reflection), present long before API 26.
  `AnalogClock.setSecondHand`, `setTimeZone`, `setSecondHandTintList` and `setViewLayoutWidth/Height/Margin`: Android 12
  only. The widgets reached them only where the seconds' wheel is offered (`Widgets.wheelSupported`, API 31), but the first
  two were called outside the API check in `WidgetRender.liveCount`; they are now inside it, so no path can send them to an
  older launcher ("Can't load widget"). The size-mapped `RemoteViews(Map)` was already held to 31.
- **Test:** `RemoteViewsOldAndroidTest` (+ `RemoteViewsOldAndroid28Test`, `29`, `30`, `31`: one class per Android version,
  one method each, DataStore). It builds the notification (drawn by Minhad and ticked by Android's Chronometer, with
  seconds and to the minute, English and Arabic), applies and re-applies its collapsed and expanded views and Android's
  decorated template around them, and every widget kind (at one size, and size-mapped), on Android 8.0, 9, 10, 11 and 12
  (Robolectric runs each version's own RemoteViews code, which makes the check). A canary applies the old
  `setMinimumWidth` call and requires it to be refused before Android 12 and applied from 12: it proves the test sees
  such a call (so on the code as it was, the notification's apply would have failed the same way on 8.0 to 11). 5 of 5
  pass. Not run on a real Android 8 to 11 phone.

## The design review's notification items

1. **English Live Update lines right-aligned under an Arabic phone (MUST): what Android really does.** Android's own
   template lays out a notification's title, text and big text with `textAlignment="viewStart"`: each line is aligned to
   the start of the shade's direction (the phone's language), whatever the language of its text. Read from Android 16's
   own layouts (aapt2 on android-36's android.jar: `notification_template_part_line1`, `_text`, `_text_multiline`,
   `_material_big_text`, all `textAlignment` 5 = viewStart); `Notification.Builder` sets no direction, and the template is
   inflated in the shade's configuration. Confirmed in Robolectric's Android 14 template, applied in both directions
   (`StatusLiveLayoutTest` part 3, `docs/notify033/android_template_alignment.jpg`): the English place line stands from x
   219 to 594 of 594 in an Arabic phone's shade, from 0 in an English phone's; the Arabic line the other way round. So on an
   Arabic phone every app's English notification lines are right-aligned, and a Live Update can only be Android's template
   (Android promotes no custom view): **Minhad cannot align them otherwise** (marks or isolates in the text change the
   paragraph's direction, which viewStart ignores). Not forced; the mock-up now says so honestly: the cards are drawn as
   the template draws them, on a phone in Arabic and (new) on a phone in English, where English reads left-aligned.
   Unconfirmed on a Galaxy: One UI could use its own layouts.
   Minhad's own (custom) notification also follows the shade's direction, as the template does: in an Arabic shade its
   row mirrors (the prayer on the right). Not changed. (It could be forced to the app's language with
   `setLayoutDirection` on its root, remotable on every version: a decision for the lead, since the header above it,
   Android's, would stay in the phone's direction.)
2. **The custom view's collapsed second line in the owner's order (MUST):** the place, then the date
   (`CountdownFit.line`; until now "date · place", and the place left out first). Forms, the first that fits the cautious
   room: the place whole and the date at the line's size; at its least planned size the place's own name with the date,
   then with the date without its year ("Zaa’beel First · 19 Jumada al-Akhirah"); then the place's own name alone; the
   date alone only where even the place's own name does not fit (a very long place). The usual place is now never left
   out (`StatusNotificationFitTest`: of 384 collapsed rows, the date alone in 36, all with the very long test place; was
   the usual place too at 360 dp). On One UI's narrowest collapsed row (360 dp: about 162 dp, the line chosen for 90 % of it) in English, place and date
   do not fit together at a readable size: there the place's own name stands alone ("Zaa’beel First", "Umm Suqeim
   Second"); the date is in the expanded view. The Live Update's collapsed second line follows the same order
   (`secondLine`: the place's own name with the date without its year, then the name alone, before the date alone; it
   also never shows an empty line where there is no place).
3. **Hierarchy (SHOULD):** the expanded view's place and date are now sized at 85 % of the prayer's planned size (at most
   their style's own size, at least 9.5 sp; `CountdownFit.detailPx`, `DETAIL_STEP`), the collapsed line at 85 % too (was
   86 %). Their colour is Android's secondary notification colour already (their style, `TextAppearance.Compat.Notification.Line2`
   → `Material.Notification.Info`); the renders now show it (they recoloured both lines alike). Drawn: the prayer 12 to
   14.7 sp, the place and date 10.7 to 12 sp at One UI 360 and 411 dp.
4. **"1448 AH" alone on a fourth line (SHOULD):** the date is shown whole (year and era joined by a no-break space) where it
   fits one line, else without its "AH" / «هـ» (`StatusNotification.hijriFor`), in the expanded custom view (measured at
   its new size and room) and in the Live Update's big text (measured as its line). With the smaller size, the 360 dp
   English expanded view now shows "19 Jumada al-Akhirah 1448 AH" on one line.
5. **Arabic Fajr losing ص at 360 dp (SHOULD):** that card was the comparison drawn for the room as 0.27 to 0.32 estimated
   it (screen less 189 dp), which no longer ships; at the room now estimated the line is the owner's form 2 with ص in every
   Arabic case at 360 and 411 dp at the usual text size (110 160 lines, `StatusLiveLayoutTest`). The comparison is taken out
   of the sheet (it was read as the notification). Also, the line now keeps ص/م a step longer: form 4 (below) applies to
   Arabic too, before the marker is dropped.
6. **"5:25AM" without a space (NIT):** forms 4 and 5 closed a Latin AM/PM up to the time (a hair space, then none). Now form
   4 narrows only the gap after the countdown (one thin space) and the time keeps its narrow no-break space ("5:25 AM"),
   in either language; form 5 is not used. `StatusNotificationFitTest` checks that no line joins a digit to AM/PM. Where an
   English line needed the joined form (10 of 6 120 lines at One UI 360 dp at the usual text size), it now drops the AM/PM
   its prayer implies (form 6, spoken whole), as it already did one step later; the time never leaves the first line there.
7. **Curly apostrophes (NIT):** a place's typewriter apostrophe is written as the typographic one at display
   (`StatusNotification.curly`, in `content`): "Zaa’beel First, Dubai", in the Live Update and Minhad's own views alike.
   Only the notification (this area); the widgets and the app's screens write place names their own way (not checked here).
8. **One minus (NIT):** it already is one character, U+2212, in the Live Update's line, Minhad's own countdown and the chip
   (now asserted in `StatusLiveLayoutTest`). The bold face of the template's title draws it shorter than the regular face
   of the custom view; the owner's own screenshot of One UI shows the same short bold minus. Not changed (the countdown's
   minus stays, the lead's decision).

## Forms of the Live Update's first line now (StatusLiveLayoutTest, 6 120 lines per language and room)

At the usual text size on One UI 360, 384, 411, 448 dp and Android's own 411 dp: form 2 (the owner's line) in every line
but 10 English ones at 360 dp (form 6: the AM/PM its prayer implies left out, the time spoken whole; they were form 5, "5:25AM"-like). The time on its own line: never at
the usual size; at One UI 360 dp 1.15× 14 (English Jumu'ah, as before); at 360 dp 1.3× 659 of 12 240 (was 837; form 4 is now open to Arabic lines too).

## Tests run (Robolectric, this cloud machine; all passing)

`RemoteViewsOldAndroidTest` and its 28/29/30/31 classes (new), `StatusLiveLayoutTest` (renders; part 3 new: Android's
template's alignment; the place's apostrophe; one minus), `StatusNotificationFitTest` (updated: the collapsed line's
forms; form 5 unused and no "5:25AM"; Arabic may take form 4), `StatusNotificationTest` (updated: the collapsed line is
never cut, was "the date whole"), `StatusSteadyTest`, `LiveUpdateTest`, `NotificationTestsTest`,
`StatusCountdownServiceTest`, `StatusRaceTest`, `StatusRefreshWindowTest`, `StatusBlockedTest`, `StatusTickerTimingTest`:
16 classes, one test each.

## Renders (software, Robolectric's Roboto)

`docs/notify033/owner_layout_live_update_cards.jpg` (the cards on a phone in Arabic, and now in English),
`owner_layout_custom_views.jpg` (the place first; secondary lines smaller and dimmer), `android_template_alignment.jpg`
(Android's own template, both directions). Not One UI's drawing; not a phone.

## Left for the lead and the owner

- **English lines on an Arabic phone stay right-aligned** in the Live Update (Android's template; see 1). Confirm on the
  Galaxy whether One UI does the same.
- **The collapsed custom view on One UI 360 dp in English** shows the place without the date (see 2).
- Not run on Android 8 to 11 devices or emulators: `device-alerts.yml` / `widgets.yml` could be run on an older image if
  the lead wants device evidence for the crash fix.
