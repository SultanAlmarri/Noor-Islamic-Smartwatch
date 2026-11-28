# The notification in 0.28: adaptive where it is drawn

The owner, 29 November 2026, after 0.27: "I want the next update to be totally focused on the notification. I want it
to be adaptive ... always use the most screen real estate it can and take up all the space it can and be adaptive, while
not having any errors or like dots or missing information. Also, the layout should be ... as short as possible. It
should be a normal sized notification."

Read `NOTIFICATION_027_NOTES.md` first (why the seconds were dots, the Live Update's first line, the status bar's page).

## The problem 0.27 left

A notification cannot measure the width the shade gives it. Android's shades differ (One UI's card is narrower than
Android's own; each maker's font differs), and a custom view cannot report its width back to the app. 0.27 estimated the
width (`CountdownFit.room`) and set **sizes** for it: the countdown in dp, the prayer's text beside it. Where the real
shade was narrower than the estimate, the prayer was shortened with dots by its view; where the estimate itself was too
small for the prayer and its time, the time was left out ("Maghrib" alone). Both are what the owner calls "dots or
missing information".

## What 0.28 does: proportions, not sizes

The app now plans only the **balance** of the first row, and Android sizes the texts on the real width:

- **Each text has a box that is a share of the row.** The row is a `FrameLayout` holding two horizontal
  `LinearLayout`s over each other (`status_prayer_box`, gravity start; `status_count_box`, gravity end). Each holds one
  weighted view (`layout_width="0dp"`, weight 1). Its `weightSum` is set through RemoteViews
  (`setFloat(id, "setWeightSum", 1/share)`: `LinearLayout.setWeightSum` is a `@RemotableViewMethod`), so the view gets
  exactly `share` of the row's real width and the leftover lies on the other box's side. (The two countdown views,
  Android's `Chronometer` and Minhad's own text, are both weight 1; one is gone.)
- **Each text sizes itself to its box at drawing** (TextView autosizing, `autoSizeTextType="uniform"`, in the layouts).
  The ceilings are in the layouts: the collapsed countdown 28 dp (the 30 dp row limits it first), the prayer 17 sp; the
  expanded countdown 44 dp (its 48 dp row limits it), the prayer's two lines 18 sp. The floors (7 sp, 9 dp) are only a
  last resort.
- **The shares** (`CountdownFit.collapsed` / `expanded` → `Plan`): the sizes wanted for the estimated room (the
  countdown as large as the row's height allows, the prayer at a title's size; both shrink together where they do not
  fit, the countdown never planned at more than three quarters of the row, nor below 16 dp collapsed / 20 dp expanded,
  the prayer not below 11 sp / 13 sp), then their widths at those sizes, in proportion, over the whole row less the gap.
  So on a shade as estimated both are drawn at the planned sizes; on a narrower one both a little smaller, in the same
  balance; on a wider one both larger, up to their ceilings. Nothing is cut, and the prayer always keeps its time.
- Every digit is measured as the widest of its set, so the shares are the same every second and change only when the
  countdown gains or loses a character (9:59 → 10:00). The countdown's text uses tabular digits, so its autosized size
  is the same every second too (`StatusNotificationFitTest` holds both through two hours of seconds).
- **Collapsed** stays a normal notification: 48 dp, the prayer and its time with the countdown (30 dp), then the date
  and the place (18 dp). The second line has a share of its row too (`CountdownFit.line` → `Line`, `status_line_box`):
  its width at a step under the prayer's drawn size (0.86 of it, at most 12.5 sp), so it is never drawn larger than the
  prayer (the date alone used to grow to 14 sp under an 11 sp prayer), and never so narrow that a shade a fifth narrower
  would need less than 7 sp. What it says is chosen for 90 % of the estimated room: the place whole where it fits at
  that size, by its own name ("Zaa'beel First") where that fits at 9.5 sp, else the date alone (the long "Mohammed Bin
  Rashid Al Maktoum City" on a narrow Galaxy; the usual place on One UI's 360 dp row or at large text). The year without
  "AH" here (the month names a Hijri date; the place keeps its room); the expanded view always has the place and "AH".
- **One baseline**: the prayer and the countdown stand at the row's foot, the prayer raised by the difference of their
  descents at their sizes as drawn (`CountdownFit.baselineLift`, a padding set with RemoteViews). Within 1 dp in every
  layout tested.
- **Expanded**: the prayer's name over its time beside the large countdown (one 48 dp row, the time on the countdown's
  baseline), then the date and the place on their own lines, in the collapsed line's order, wrapped, never cut ("1448 AH"
  is kept together by a no-break space).

## The Live Update (Android 16's status-bar form)

Its texts are Android's template: their size cannot be set (and Android removes size spans), so it cannot be adaptive
in size. Minhad chooses what each line says so that nothing on it is cut:

- The first line as in 0.27 (`fitTitle`): the countdown, the prayer and its time, the spacing tightened; then the name
  without its time; then the countdown alone. What it leaves out opens the second line.
- **New: the second line** (`secondLine`, measured by `lineFits` at the template's 14 sp): what moved from the first
  line, then the place and the date; the place by its own name; without the place; what moved alone. Expanded
  (BigText), everything, each on its own line.
- The margin for the maker's font and card is now 6 % (`LIVE_MARGIN`, 0.27 had 3 %: the owner's line of 215 dp was cut
  where 0.27 estimated about 215 dp of room).

## The review ("would Apple ship this?")

An independent reviewer read the renders. Fixed: the second line larger than the prayer where it held the date alone;
the second line unreadable in a much narrower shade (its form now chosen for a cautious room, its share never below
what 7 sp needs a fifth narrower); "AH" wrapped alone onto a third line in the expanded view; the prayer's baseline
about 2.7 dp above the countdown's (centred, not baseline-aligned); the expanded view's date and place in the opposite
order from the collapsed line; uneven spacing in the expanded view. Not changed, and why: the Arabic minus sign heavier
than the Arabic-Indic digits (two fonts, the phone's; to be seen on the phone); the countdown on the left of an Arabic
custom view but on the right of an Arabic Live Update's line (0.27's notes, section 1: the right-to-left line was the one
drawn in order); the secondary text colour of the second line (the shade's own style, not Robolectric's, decides it); a
"since" word after "+29:59" (the sign is the app's convention everywhere).

## Tested, and how

All in Robolectric (Android 14, native graphics, Roboto), on the cloud machine:

- `StatusNotificationFitTest`: Minhad's own notification in 5,280 layouts: One UI's and Android's shades; 360, 384,
  411 and 448 dp; text 1.0x and 1.3x; English and Arabic; Western and Arabic-Indic digits; −1:41:23, −10:59:59 and
  +29:59; a usual and a long place; collapsed and expanded; both directions of the shade; and the shade **as estimated,
  a fifth narrower, a third narrower** (phones 384 dp and wider at the usual text size; elsewhere the prayer would need
  less than 7 sp) **and a fifth wider**. In every one: the countdown whole, on one line, inside the row; the prayer with
  its name and its time, whole (one line collapsed, two expanded); the prayer and the countdown not overlapping; the
  collapsed height at most 48 dp; the date line whole on one line (down to a fifth narrower) and never larger than the
  prayer; the prayer's last baseline within 2 dp of the countdown's (1 dp at most, as measured); the expanded place and
  date whole. A wider shade never makes the countdown smaller; Arabic never smaller than English; a wider phone never
  smaller. As estimated, the prayer is 11 sp or more on phones 384 dp and wider at the usual text size and the
  collapsed countdown 15 dp or more at the usual text size; the hardest row (One UI on a 360 dp phone at 1.3x) draws
  the prayer at about 8.5 sp and the countdown at 13 dp, whole. Renders: `app/build/screenshots/55_status_notification_fit_*.png`
  (`_x65`, `_x80`, `_x120`: the same notification in a narrower or wider shade).
- The Live Update's second line on the owner's 411 dp Galaxy, a 360 dp one and at 1.3x: what fits, always whole.
- `NotificationTestsTest` (changed): the longest case's second line fits on the owner's phone; its place is whole in
  the expanded text (until 0.27 it had to be on the second line, where it was cut).
- `LiveUpdateTest`, `StatusNotificationTest`, `StatusCountdownServiceTest`, `StatusTickerTimingTest`,
  `NumeralsInStringsTest`: unchanged and passing.

**Not tested on a phone.** Whether One UI's shade draws the custom view at the width estimated is unknown; that is the
point of 0.28: the texts follow the real width whatever it is. How a maker's own font measures is seen only on the phone.
