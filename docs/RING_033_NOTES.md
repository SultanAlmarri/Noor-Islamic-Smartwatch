# The ringing screen, redesigned (0.33)

Area: **RING**. Branch `design/033-ring`. The screen shown over the lock screen while the Adhan plays or one of the
user's alarms rings (`app/.../adhan/AdhanAlertActivity.kt`), which the owner asked to be "absolutely professional and
Apple-like and top-notch ... maybe animations or interactive stuff".

Everything said below about how it looks is from software renders (Robolectric, `app/build/design/ring/*.png`) and
everything about how it behaves is from unit tests. **Nothing here has been run on a phone or an emulator**: this
session has neither. What that leaves unproven is listed under "Not tested".

## 1. What was wrong with the old screen

The renders: `app/build/screenshots/92_alarm_ringing_night_en.png`, `93_..._ar.png` (an alarm) and
`app/build/design/adhan/ring_adhan_en.png` (the Adhan), as they were before this branch. Said bluntly, as a senior
designer at Apple would:

1. **Words at the top, a void, buttons at the bottom.** Two fifths of the screen is nothing. The eye has no path: it
   lands on the gold disc (the loudest thing), then has to climb back to find out what is ringing.
2. **The background is a gradient, not a place.** Navy to plum, the same at 4 a.m. and at noon, for Fajr and for
   Maghrib. The whole app lives in the sky of the moment; the one screen that appears at the five most meaningful
   moments of the day does not know what time it is.
3. **Nothing says a sound is playing**, which one, or for how long. A three-minute Adhan and a three-second chime look
   the same, and both screens are perfectly still.
4. **The gold disc is loud and dead.** The largest, brightest object is "Stop": the one touch that, on a wake-up alarm
   before Fajr, costs the user the prayer. It is a plain tap, over the lock screen, in a pocket or under a hand feeling
   for the phone in the dark.
5. **Three actions, no hierarchy that follows from what they cost.** Stop (a filled disc), Snooze (an outline, thinner
   and lower, although it is the forgiving one), "Hide and keep playing" (a line of text). For the Adhan the disc is
   still Stop, as if the Adhan were a nuisance to be silenced.
6. **The time is not in the app's voice.** 64 sp with the AM at half size beside it, heavier than anything else on the
   line. The home screen's large figures are lighter and larger, with small quiet units.
7. **The Adhan's title is the notification's sentence** ("Time for Maghrib" on the phone; the old design render typed
   "Maghrib" by hand, which the app never showed). A lock screen wants the name.
8. **Nothing says Minhad.** Take the small sign away and it is any alarm app's screen.
9. **It ends at a stroke.** When the sound is over the screen vanishes in the middle of a glance; after a short alert
   sound (Sunrise's, three seconds) it flashes up and is gone before it can be read. Stop cuts to the lock screen.
10. **It moves nothing and answers nothing.** No entrance, no feedback under the finger, no haptic on Stop.

Also found while reading the code (kept as it was unless stated): the whole screen was composed again every second
(the clock's state was read at the top of the page); it is now composed only when a minute turns, and then only the
clock's own text.
