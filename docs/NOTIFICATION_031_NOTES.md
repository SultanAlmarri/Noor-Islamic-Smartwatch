# The notification's first line in English as in Arabic (0.31 work, 29 November 2026)

The owner, 29 November 2026, two photos of his Galaxy (One UI, the system in Arabic, so the shade is right to left).
Minhad in Arabic: "−1:39:09  العصر 3:09 م" on one line, then "زعبيل الأولى، دبي", then the Hijri date: three lines,
which he likes. Minhad in English: "−1:39:35  Asr", then "3:09 PM" alone, then "Zaa'beel First, Dubai", then "19 Jumada
al-Akhirah 1448 AH": four lines. His words: "Why do you have to put 3:09 p.m. under Asr? It should be beside it, just
like the Arabic one ... it should be adaptive ... It should always try to maintain this same layout."

## Which notification the photos show

Both are the **Live Update** (`StatusNotification.buildLive`, Android 16's promoted notification, the one with the
status-bar chip), not Minhad's own custom views:

- The Arabic photo's three lines are the Live Update's title (`fitTitle`'s form 0 to 3: countdown, name, time) and its
  expanded text (`BigTextStyle`: the place, then the date). Minhad's own collapsed view puts the date and the place on
  one line, and its expanded view puts the name over the time and the date before the place.
- The English photo is the same template with `fitTitle`'s form 4 of 0.27 ("the name without its time", an em space
  after the countdown): the time left the first line and became the first line of the expanded text, above the place
  and the date. That is the four lines in the photo, in that order.
- Reproduced in Robolectric for the owner's moment (29 November 2026, Asr at 3:09 PM, 1:39:35 before it, 19 Jumada
  al-Akhirah 1448): on One UI's estimated room of a 360 dp phone at the usual text size, and of a 384 dp phone at 1.15x,
  the old code chose exactly these two layouts (English form 4, four lines; Arabic form 2, three lines).

## Why the English line lost its time

Android draws a notification's title at its own fixed size, on one line, and ends it with dots where it is too long
(it removes size spans, so Minhad cannot make it smaller). Minhad therefore measures the line (`titleFits`: 16 sp bold,
the screen less 189 dp on One UI, 6 % margin) and tightens its spacing in four steps; where none fits, the time leaves
the line whole rather than be cut. The English line is a few dp wider than the Arabic one: "PM" is two capitals, about
24 dp at 16 sp, where Arabic writes one letter, "م", 8 dp; "Asr" is only 10 dp narrower than "العصر". At its narrowest
the English line was 161.0 dp against a room of 160.7 dp on a 360 dp Galaxy (0.3 dp too wide), the Arabic one 155 dp.
Nothing else differs between the languages (the same template, the same text views, the same rules).

## What changed

- `fitTitle` has two more forms for a prayer in Latin letters, tried before the time leaves the line: the AM/PM closed up
  to the time by a hair space ("Asr 3:09 PM", form 4), then the gap after the countdown a single thin space and the AM/PM
  joined ("Asr 3:09PM", form 5). The name-only forms are now 6 and 7, the countdown alone 8 (`TITLE_TIGHT`,
  `TITLE_NAME_ONLY`, `TITLE_COUNT_ONLY`). An Arabic prayer keeps exactly the forms it had.
- The Live Update's expanded text keeps "1448 AH" (and "هـ") together with a no-break space, as Minhad's own
  notification already did (in a narrow card "AH" could stand alone on a line).
- `testing/NotificationTests` (the test's descriptions of the forms) lists the new forms.
- Minhad's own notification (custom views) is unchanged: it was already laid out alike in both languages.

## What is and is not possible in the Live Update

- Possible: choosing what the line says and how tightly it is spaced, measured as Android draws it. With the new forms
  the English line keeps its time wherever the Arabic line keeps it **for Asr** (the owner's case) on every phone, text
  size, digit set and shade direction tested, and on One UI at the usual text size for every width from 360 to 448 dp.
- Not possible: making the text smaller (Android fixes the title's size and removes size spans) or letting it wrap (the
  title is one line). So it cannot be adaptive in size the way Minhad's own notification is. Where even the narrowest
  English line with the time is wider than the room, the time still opens the second line, whole, never cut. In the
  test's grid that happens only for **Maghrib** ("Maghrib" is about 35 dp wider than "المغرب"): 36 of 384 layouts
  (narrow phones or larger text, e.g. One UI 384 dp at the usual size, 411 dp at 1.15x and 1.3x).
- The only fully adaptive form is Minhad's own notification (text sized to the width at drawing), shown when the
  status-bar chip is off or Android does not promote the Live Update; it has no status-bar chip. Choosing between the two
  is the owner's decision.

## Tested, and how

All in Robolectric (Android 14, native graphics, Roboto and its Arabic fallback), on the PC:

- `StatusNotificationFitTest` (extended, no check loosened):
  - Minhad's own notification, all 5,280 layouts as before; new: in each, whether the prayer's time is on the line of
    its name and in the countdown's row, and English compared with Arabic in all 2,640 pairs: alike in every one
    (collapsed: beside, always; expanded: the name over the time in both).
  - New: the Live Update's first line in 768 layouts (One UI's and Android's shades; 360, 384, 411, 448 dp; 1.0x, 1.15x
    and 1.3x; both digit sets; −1:41:23 to Maghrib, −10:59:59, +29:59 and the owner's moment −1:39:35 to Asr; both
    shade directions; English and Arabic): the countdown whole; the time whole or not at all, after the name, with its
    AM/PM; every line chosen drawn whole in the room measured, its sign before its digits, the countdown at the line's far
    end; English keeps the time wherever Arabic does unless even its narrowest form with the time is wider than the
    room; never so for the owner's moment; on One UI at 1.0x the English Asr line always keeps its time.
  - Renders of the owner's card: `app/build/screenshots/55_status_notification_fit_live_card_{en,ar}_oneui_{360_100,
    384_115,411_100,411_130}_{rtl,ltr}.png`.
- `LiveUpdateTest`, `NotificationTestsTest`, `StatusNotificationTest`: unchanged and passing.

**Not tested on a phone.** One UI's real room for the title and its font (SamsungOne, or the user's own font) are seen
only there: the change gives the English line about 4 to 7 dp more before the time leaves it, measured in Roboto.
