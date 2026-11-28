# The countdown notification in 0.27: never cut, sized to its room; the status bar's page

The owner's notes (28 November 2026, Galaxy with One UI, the phone in Arabic, Minhad in English, a screenshot of the
shade): "sometimes it shows the seconds as dots ... especially when the time ... is very long", and the countdown "should
be adaptive ... smaller considering the room, and ... larger considering how much space it has". Then, on Settings →
the notification bar's page: take out "Minhad's icon beside the timer" (the icon always on) and "Timer counted by the
phone itself" ("extremely small ... just remove it"); add a small picture to "Countdown in the status bar"; and make the
Samsung steps work, show how, and detect what can be detected.

## 1. Why the seconds were dots

The screenshot is the **Live Update** (the form shown when "Countdown in the status bar" is on and Android 16 promotes
it): Android's own template, whose title is one line that Android ends with "…" when it is too long. The title was
"Maghrib · 5:32 PM", a wide space, then the countdown; 0.22.3 chose the spacing by measuring the line against an
estimate of the shade's width. Two faults:

1. **The measurement was of a line the shade never draws.** 0.22.3 made the AM/PM 0.8 and the seconds 0.86 of the
   size (spans) and measured that. Android removes every size span from a notification's texts
   (`Notification.safeCharSequence` → `removeTextSizeSpans`, in Android 12 to 16's source), so the shade drew the line
   full size. For the owner's line: 205.7 dp measured, 215.0 dp drawn (Roboto bold, 16 sp; `StatusNotificationFitTest`
   prints both). The spans never showed on any phone.
2. **Android shortens a title at its end, and the countdown was the end.** Whatever the estimate, a line a little too
   long lost the countdown's seconds first.

Also, the estimate of One UI's room was too generous: 0.22.3 measured 133 dp of margins on the owner's 411 dp Galaxy (278 dp
for the title), but a line 215 dp long was cut on 28 November, so the title has less than about 222 dp there now (his
screenshot also shows Minhad's icon at the card's end). One UI's margin is now 189 dp; Android's own shade 140 dp (from
its dimensions: 16 dp each side, 52 dp before the content, 56 dp for the expand button).

**The fix** (`StatusNotification.fitTitle`): the line is measured as drawn (plain text; the spans are gone), and the
countdown is **first in the text**, with direction marks that keep it at the line's far end on screen (RLM in a
left-to-right shade, LRM in a right-to-left one; the shade's direction is the phone's language, `shadeRtl`), the prayer
embedded left to right (LRE .. PDF). On screen nothing moves for the owner (Minhad in English): in his Arabic shade the
countdown on the left and the prayer on the right, in an English one the other way round. But where the line is still
too long (a maker's wider font, a narrower card than estimated), Android's dots fall in the prayer's time
("Maghrib · 5:3…"), never in the countdown. So the seconds are never taken out any more (0.22.3 dropped them where no
spacing fitted).

**Minhad in Arabic:** an Arabic prayer's line is right to left in either shade: the countdown on the right (read first
in Arabic), the prayer on its left, in its own order. The other way (the countdown on the left of an Arabic shade) needs
an Arabic run inside a left-to-right line, and Android's text layout in Robolectric drew that out of order
("٥:٣٢ مالمغرب ·"), isolated or embedded, in every way tried; the right-to-left line was drawn right. The Unicode
algorithm says both should work; the one seen to work was chosen. `StatusNotificationFitTest` checks each script in each
shade: the countdown's side, its sign before its digits, the prayer's name, dot, time and AM/PM in reading order.

The chip in the status bar (`setShortCriticalText`) is unchanged; Android and One UI draw it, and its width is theirs.

## 2. The countdown sized to its room (Minhad's own notification)

When the status-bar countdown is off, or the phone does not promote it, Minhad's own notification shows (custom views,
`notification_status.xml` collapsed, `notification_status_big.xml` expanded). Its countdown was a fixed 23 dp
collapsed and 32 sp expanded, whatever the room.

**The Live Update's size cannot be changed by an app**: its title is the template's, and Android removes size spans (see
above). Only Minhad's own notification can size its countdown. That is now done by `notify/CountdownFit`:

- **Why not autosize** (`autoSizeTextType`): Android's autosizing needs a view of fixed width; the countdown's width is
  what is being decided (it stands beside the prayer, which gives way to it). A notification's custom view cannot report
  its width back to the app either. So the size is worked out in code and set with `setTextViewTextSize`.
- **How:** the paints of the layouts' own text views (inflated from the same layouts: font, `tnum`, style), the
  countdown's text with every digit made the widest digit of its set, so a size holds every second and changes only
  when the text gains or loses a character (9:59 → 10:00, seconds shown or not); the Chronometer case (Android ticks it)
  is sized for the longest text it reads before the next rebuild (after a prayer, the time since grows: "+29:59").
  Both the countdown and the prayer shrink together from their largest until both fit the estimated room; the countdown
  never takes more than three quarters of it (`COUNT_SHARE`), so a shade a fifth narrower than estimated still holds
  it whole. Sizes in half-dp steps; the last sixteen answers are kept, so the ticker's second-by-second rebuilds measure
  nothing.
- **Ranges:** collapsed 16 to 26 dp (less where the 30 dp row cannot hold the line; Android gives a collapsed custom view
  48 dp in all); the prayer beside it 11 to 16 sp (its own autosizing). Expanded 20 to 40 dp; at 40 dp with room to spare
  the whole prayer line beside it, otherwise the prayer's name over its time (a two-line stack beside a large countdown),
  the prayer 13 sp at least. The countdown views draw with their own font's line height (`fallbackLineSpacing` false):
  the Arabic font's taller line, made for its marks, had held Arabic-Indic digits to 22 dp and left them high in the
  row with empty room under them.
- **The room** (`CountdownFit.room`): the screen's shorter side (at most 600 dp) less the shade's chrome: on Android's own
  shade 140 dp collapsed, 100 dp expanded (from its dimensions); on One UI 191 dp (the owner's Galaxy gave the collapsed
  row 220 dp of 411, measured from a screenshot in 0.22; nothing is known of One UI's expanded custom view, so it gets
  no more); then 4 % less.
- **Never cut, whatever the real room:** the layout measures the countdown first (it is not weighted); the prayer takes
  what is left, shrinks to 11 sp and only then is shortened with dots. `StatusNotificationFitTest` lays every case out
  at the estimated room and at a fifth less, in both directions of the shade (1920 layouts).

**Limits.** The room is an estimate: One UI's real width is known only from the owner's screenshots, other makers' not at
all. Too generous an estimate makes the prayer shrink more than planned (the countdown stays whole); too small, the
countdown is smaller than it could be. On One UI on a 360 dp phone the collapsed row is about 160 dp: there the prayer
is shortened with dots in English ("Maghrib · 5:4…") beside even the smallest countdown (it was in 0.26 too).

## 3. Settings → the notification bar

- **"Minhad's icon beside the timer" is gone**, and the icon always shows (`AppSettings.statusChipIcon`, its stored
  value and the tester's icon-slot experiments, `slotMode`, are gone; a stored "off" is no longer read).
- **"Timer counted by the phone itself" is gone** (`statusChipSystemTimer` and its code path: the Live Update's countdown
  is always Minhad's).
- **"Countdown in the status bar" has a picture** under it (`StatusBarPicture`): the top of a phone's screen drawn in
  Compose (the clock, Minhad's countdown in a gold pill with Minhad's sign, plain signal and battery signs, the camera),
  counting, in the app's language, digits and theme, mirrored in Arabic as a phone's status bar is. No maker's own
  picture or icons.
- **The steps work now.** Until 0.26 they were a dialog behind a tap on the switch's row, but a switch row never calls
  its tap (`SettingsScreen.item` renders a `SettingsSwitch`, which ignores `onClick`): they could not be opened at all.
  Now a row "Set it up on this phone" (with "Ready" or "Steps left: n") opens a page (`StatusBarSetupPage`):
  1. **Allowed for Minhad** — read with `NotificationManager.canPostPromotedNotifications()`; "Allow" opens Android's
     promotion settings for Minhad (`ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS`).
  2. (Samsung) **Developer options** — read with `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` (any app may read it);
     the steps (About phone → Software information → tap Build number 7 times), a drawing of that row with a tap ×7,
     and "Open About phone" (`ACTION_DEVICE_INFO_SETTINGS`).
  3. (Samsung) **Live notifications for all apps** — Samsung's switch in Developer options. **No app can read it**:
     the page says so plainly, shows a drawing of the switch on, and "Open Developer options"
     (`ACTION_APPLICATION_DEVELOPMENT_SETTINGS`, once Developer options are on).
  Then what Android did with the last countdown (`LivePromotion`: accepted; on a Samsung, "if it is not at the top of
  your screen, check the last step"; or not shown). The page reads everything again each time the user comes back to
  it, and where Android now allows the countdown but showed none, offers it to Android again. Nothing is read by
  reflection or any private setting.

## 4. After the "would Apple ship this?" review: never a cut time

The countdown was never cut, but the prayer's time was ("Maghrib · 5:…", "Mag…"). Now:

- **Live Update's first line** (`fitTitle`): after the whole line's four spacings, the name without its time (two
  spacings), then the countdown alone. Nothing on the line is cut where the room is as measured; what it leaves out
  opens the second line (`buildLive`: "5:32 PM · Zaa'beel, Dubai · …", or "Maghrib · 5:32 PM · …"). The owner's line
  on his Galaxy at the usual font is unchanged (whole); at 1.15x it is "−1:46:17  Maghrib" with the time below.
- **Minhad's own notification:** where the prayer and its time do not fit beside the countdown even at the prayer's
  smallest size (11 sp), the collapsed row shows the name alone; the expanded view keeps the time. Measured at the size
  the view really draws (its autosizing rounds to whole pixels: an Arabic line measured as fitting at 42.9 px was cut at
  43 px; `CountdownFit.drawnPx`). Across the 1920 layouts as estimated: no prayer cut, the time left out whole in 44
  (One UI at 360 dp, and large fonts).
- **Limit, said plainly:** where a shade is narrower than Minhad estimates (the test's "a fifth narrower"), Android's
  view still shortens the prayer with dots (counted: 174 of those layouts); the countdown stays whole there too. A
  notification cannot measure the room it is given.

## What was tested, and how

All in Robolectric (Android 14, native graphics, its own fonts), on this cloud machine:

- `StatusNotificationFitTest` (new, one method): the owner's 0.26 line reproduced (cut in its countdown in a
  right-to-left shade) and measured (205.7 dp with the spans 0.22.3 measured, 215.0 dp as drawn); Android removing size
  spans from a posted title; the Live Update's line for a Latin and an Arabic prayer in both directions of the shade,
  whole and too long (the countdown never in the dots, its side, its sign first, the prayer in reading order); the
  owner's line on One UI at 411 dp fits at 1.0× and, at 1.15×, keeps its countdown whole; Minhad's own notification in
  1920 layouts (One UI and Android's shade; 360, 384, 411, 448 dp; font 1.0 and 1.3; English and Arabic; Western and
  Arabic-Indic digits; −1:41:23, −10:59:59, +29:59; a usual and a long place; collapsed and expanded; the room as
  estimated and a fifth narrower; both directions of the shade): the countdown never cut, on one line, within the row,
  within its range, collapsed ≤ 48 dp; the prayer whole as estimated on 384 dp and wider at the usual font (44 layouts
  shorten it, all on One UI at 360 dp or at 1.3×, printed); never smaller in Arabic than in English, never smaller on a
  wider phone; the same size every second for a text of one length, through two hours of seconds before Maghrib on
  One UI at 411 dp (21.5 dp while it reads "−1:55:00" to "−1:00:00", 23.5 dp from "−59:59"); the Chronometer sized for "+29:59". Renders:
  `app/build/screenshots/55_status_notification_fit_*.png`.
- `LiveUpdateTest` (changed): 1800 titles: the countdown whole in every one; every one fits at the usual font from
  384 dp; real cases fit at the usual font everywhere and up to 1.15× from 411 dp (0.22.3 required them up to 1.15× from
  384 dp, measured 4 % too narrow, with the seconds dropped where nothing fitted: that requirement was not true as
  drawn); 339 too long (small phones, large fonts) are counted. The icon and phone-timer checks now check the icon is
  always there and the countdown always Minhad's.
- `StatusCountdownServiceTest` (changed only in its start): it now waits for the app's own background rebuild (300 ms
  after a settings change) before its own; the first build now measures text, and that late rebuild had landed after
  the test's, twice in a row on this busy machine.
- Unchanged and passing: `NotificationTestsTest`, `StatusNotificationTest`, `StatusTickerTimingTest`,
  `NumeralsInStringsTest`, `ScreenshotTest`.
- `StatusBarSetupDesignTest` (new): the row with its picture and the steps page (Samsung before anything is done, half
  done, done; another phone with Android's switch off and done; refused) in English and Arabic, dark and light:
  `app/build/design/status027_*.png`.
- **Not tested on a phone.** Software renders are Android's layout with Robolectric's fonts, not One UI's shade or font.
  Whether One UI keeps the line's order with the direction marks, and how wide its card really is, is seen only on the
  owner's Galaxy (the tester's page that posted "Longest English", "Ten hours to Fajr", "Longest Arabic" is gone in 0.27: SETTINGS_027_NOTES.md section 8; `NotificationTests` now runs them in the unit tests only). The setup
  page's buttons open Android's screens by their public actions; whether a Samsung opens each one there is seen on the
  phone.
