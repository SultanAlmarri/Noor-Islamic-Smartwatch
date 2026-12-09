# 0.36: the notification's layout, the same all day (round 11, 9 December 2026)

The owner, 9 December 2026: "Sometimes of the day it works just fine, the exact layout I want. Other times of the day,
when the countdown timer is a bit bigger or something, or the prayer time is a longer name, it changes the layout ...
This time you have no excuse because I gave you my PC. You can test everything before giving it to me."

## Cause

0.33 made the layout steady *within* a period (from one second to the next). Each period was still laid out for itself:

- **The Live Update's first line** (the prayer and its time) took the first of its forms that fitted *that prayer*: in
  English on One UI's Now Bar, "Fajr 5:30 AM" kept its AM, "Maghrib 5:33" lost its PM; at a larger text size a long
  name could send its time to the second line while a short one kept it.
- **Its second line** (the countdown, then the place and the date) was chosen for the longest countdown *of that
  period*. In the owner's own case (Dubai, Minhad in Arabic, Western digits, 360 dp) it read «دبي · 29 جمادى الآخرة»
  before Fajr at −5:25:00 and «دبي» alone at −10:06:00 the same night: the date went and came back with the countdown's
  tenth character.
- **Minhad's own notification** sized its row for that period's prayer line and countdown.

## Fix

- `StatusNotification.Content.week`: every prayer line of today and tomorrow (and Jumu'ah's name). The Live Update's first
  line takes the one form the longest of them needs (each measured with its digits the widest), for every prayer.
- `longestText` is never shorter than a ten-hour countdown with its seconds ("−10:00:00"): every period, before and after
  a prayer, with seconds or to the minute, is laid out for it. (0.33 decided the opposite: one change a night at
  −10:00:00, the countdown a step larger after it. The owner's words overrule it.)
- Minhad's own notification: its row planned for the longest prayer line of the two days
  (`CountdownFit.widestTitle`), the line shown padded to its width with a transparent stretched zero on the countdown's
  side (`CountdownFit.titleSteady`, spoken as the plain line), so every prayer is drawn at one size.
- Two pixel-level causes found on the way: a transparent padding ending in a colon (taken from another font where the
  digits are Arabic-Indic: 12 px wider at 200 px) and a "+" narrower than the "−" it was planned for; both now padded
  exactly (`CountdownFit.filled`, `steady`, `widest`).

What it costs: the countdown in Minhad's own notification is planned for nine characters all day, a step smaller than
0.33 drew it in the last ten hours of a period; English Live Update lines show the time without the AM/PM its prayer
implies for every prayer (spoken in full), as 0.31 already did for the long ones.

## Proof

`StatusDayTest` (new): through whole days (every ten minutes, and a second either side of every prayer and of the
countdown's ten-hour and one-hour turns), Dubai in December and June and London in December, English and Arabic, both
digit sets, both shade directions, One UI at 360, 384 and 411 dp: the Live Update's first line in one form, its second
line in one form, and Minhad's own notification (collapsed and expanded) with its prayer line and countdown at one size
in one place. On the code before this fix it failed at once (the owner's case above); now it passes.

Not tested on a phone: One UI's own drawing and Samsung's font are seen only there.
