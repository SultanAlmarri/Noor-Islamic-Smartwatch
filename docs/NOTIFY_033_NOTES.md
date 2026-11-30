# 0.33: the notification's layout, steady from one second to the next (area NOTIFY)

The owner, 30 November 2026, with a screenshot of his Galaxy (One UI, the phone in Arabic with Arabic-Indic digits,
Minhad in Arabic with Western digits; the notification expanded: «−7:48:06» and «الفجر» on the first line, then
«5:25 ص», «مدينة المطار، دبي», «20 جمادى الآخرة 1448 هـ»): "By the way the notification layout is still changing (how is
this not fixed by now?!)". The screenshot is `docs/owner/notification_033_owner.jpg`.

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
so on (see `docs/notify033/arvo_live_ar_356.jpg`); in English the time lost and regained its AM/PM ("Fajr 5:25",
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
ends): `docs/notify033/` (a selection: the owner's case collapsed and expanded, ten seconds at 360/384/411 dp in both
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
