# The phone app's bug hunt (0.32, 29 November 2026; a helper on `fix/032-phonebugs`)

**The owner** (29 November 2026): "I want the bug hunting to start. Really go thoroughly through the phone's app ...
find all the bugs and fix them. I don't want anything to be broken."

**This helper's part**: everything in the phone app except the home screen and its sky (`ui/today/`, `sky/`,
`assets/sky2`, the AGSL shaders), the widgets (`widget/`), the Galaxy Watch page and Minhad Studio (`ui/watch/`,
`face/`) and the watch app: other helpers own those, and what was found there is listed at the end for them.

**How.** The debug build on an Android 14 emulator on the owner's PC (AVD `h-phonebugs`, the real GPU, no Google Play
services in that system image), driven with `adb` (`uiautomator dump`, taps, screenshots, `dumpsys notification` and
`dumpsys alarm`, logcat): the welcome (location refused, then allowed), the location pages (search, the map, a country's
regions, a region's search), Today, Qibla, the Adhan tab (alerts on, "Test in 5 seconds" played and stopped, the alert
history), an alarm 15 minutes after Isha left to ring with Minhad in the background, Settings (the countdown
notification and its permission, Prayer times and the Hijri stepper, Language & numerals), the du'a page, the Moon page,
the month's timetable; in English and Arabic, Western and Arabic-Indic digits, light and dark, text at 1.3x, portrait
and landscape. Three independent read-only reviews of the code (the Adhan and alert path; the notification and the data
layer; the calendar, Qibla, location and Settings with a script comparing every English and Arabic string) found
candidates; each was checked in the code (and on the emulator where it could be) before anything was changed.

Prayer times: nothing here changes a computed time. Every figure of `docs/PRAYER_ACCURACY.md` is untouched.

## Fixed

Each has a regression test unless said otherwise. "Seen" = reproduced on the emulator before the fix.

1. **The backup Adhan could be silent on a phone that has had Minhad a while** (`alerts`, `AlertNotifications`).
   When Android does not let Minhad start its player (no "Alarms & reminders" permission), the prayer's notification
   goes on a channel whose own sound is a short Adhan. Its sound was saved as the resource's number
   (`android.resource://…/2131755011`), and Android keeps a channel's sound as first saved; every raw file added since
   0.9.0 renumbered the resources (on the emulator the number was `0x7f100003`; in 0.9.0 it named another), so on an
   older install it pointed at a text file or a shader. Now the channel is `noor_adhan_backup_2`, its sound named by
   the file's name (`…/raw/noor_backup_adhan`), and the old channel is deleted. `BackupChannelTest`. Seen: the channel's
   saved sound in `dumpsys notification`. After the fix, on the emulator updated from the 0.31 build: the old channel
   deleted, the new one holding the name; a test alert fired with Minhad in the background and without exact alarms
   went to `noor_adhan_backup_2`, and Android's own player started on the alarm stream at that second (`dumpsys
   audio`). (Heard: no; the emulator runs without audio.)
2. **An alarm or an Adhan could ring past its limit after two player errors** (`AlertPlayer`). A recovery reopened the
   player with no limit and passed that on, so after a second one the alarm's 10 minutes, or the Adhan's "Stop after",
   no longer applied; a fade cut short by an error was taken as still under way. The play's own limit is kept.
   `PlayerLimitAfterRecoveryTest`.
3. **Stop in the second before the Adhan's sound starts lost the prayer's notification** and left its history entry
   "starting" for good (`AdhanService`). Now it ends as a stop by the user. `StopBeforeSoundTest`.
4. **A snooze before the first unlock after a restart had no "Snoozed until … / Dismiss" note** (`AlertScheduler`):
   it read the app's settings, which cannot be read then; now the alarms' own copy, as every other path. (By reading;
   the Direct Boot test harness does not reach the snooze.)
5. **Two re-armings at once could finish in the wrong order** (`AlertScheduler.reschedule`), leaving the alarms of the
   settings before a change. One at a time now (a lock). A failure while re-arming after a system event no longer ends
   the app (`SystemEventsReceiver`, now caught as `AlertReceiver` does). (By reading.)
6. **The countdown notification did not appear after its permission was granted** (Settings → Countdown notification
   → switch → Allow, and the welcome's Adhan page). The notification is on by default, so granting the permission
   changed no setting and nothing rebuilt it until Minhad was next opened. Now it is shown at once. Seen: nothing in
   `dumpsys notification` after Allow. After the fix (permission revoked with `pm revoke`, the switch, Allow): the
   notification is there at once. (No unit test: Android's permission dialog.)
7. **Without "Alarms & reminders" the countdown notification could run on an hour past a prayer** (`StatusNotification`).
   Where Android's own timer counts (the phone's digits are Minhad's, no Live Update), the only rebuild is an alarm at
   the next prayer, armed inexact: Android may deliver it three quarters of the wait late (the emulator: a window of
   +13 min for a wait of 17.5 min). Now a window of a minute is asked (Android gives at most 10 minutes).
   `StatusRefreshWindowTest`.
8. **Nothing is ticked or held for a notification Android hides** (notifications refused, or the countdown's category
   turned off in Android's settings): the foreground service, the second-by-second ticker and the minute alarm ran for
   nothing. Allowed again, Android tells the app (two broadcasts added to `StatusRefreshReceiver`). `StatusBlockedTest`.
9. **A new official timetable did not reach the notification or the widgets** until their next rebuild
   (`NoorApplication`): they follow the settings, and a timetable is not a setting. (By reading.)
10. **A damaged settings file would close Minhad at every start** (`SettingsRepository`): DataStore now replaces a file
    it cannot read with an empty one (the defaults). (By reading; not reproduced.)
11. **"Use my current location" did nothing at all on a phone without Google Play services** (`LocationRepository`):
    only Google's location service was asked. Android's own is now asked when it has nothing. Seen on the emulator
    (no Play services): the home screen stayed on "Set location"; after the fix, with the emulator's GPS set to Abu
    Dhabi, the home screen read «أبوظبي, الموقع الحالي». (No unit test: Android's location service.)
12. **A last-known position was saved as if fresh** (`LocationRepository`): an hours-old fix (another city's, after a
    flight) was stamped "now", and the home screen did not look again for 30 minutes. It keeps its own time.
13. **Arabic coordinates had a Western point between Arabic-Indic digits** ("٢٥.٠٧٧٢٠°"): now "٢٥٫٠٧٧٢٠°", as the
    Qibla and Moon pages write numbers. Seen on the map page; after the fix the page reads «٢٤٫٤٥٣٩٠° ش، ٥٤٫٣٧٧٣٠° ق». `PlaceTextTest`.
14. **With Arabic-Indic digits the degree sign stood on the wrong side of its number** (Qibla "°٢٥٩", the phone
    "°٢", the Moon's directions, coordinates). Arabic-Indic digits are "Arabic numbers" to Unicode's bidirectional
    rules, and a unit after them goes to their left even inside left-to-right marks; Western digits were right. A
    left-to-right mark between the number and its unit (`Formatter.bidiJoin`, only for Arabic-Indic digits, so every
    Western string is unchanged). Seen on the Qibla page, and after the fix it reads «٢٥٩°» and «٢°». `FormatterTest.degreesStayBesideArabicIndicNumbers`
    (`java.text.Bidi`, the same rules), `QiblaDegreesTest`.
15. **The Hijri date stepper moved under the finger** (Settings → Prayer times): "0 days" → "+1 day" → "−2 days"
    changed the width before the buttons, so a second tap on + landed on −. The value keeps the room of its widest.
    Seen: three taps on + gave +1. After the fix four taps at one spot went −2, −1, 0, +1, +2 (a first version still
    let the buttons move 10 dp: the room was given to the value with its margin; corrected, and on the final build five
    taps on − and on + at one spot each stepped once, the buttons not moving a pixel).
16. **"−٢ يومان"** under the Hijri stepper ("minus 2, two days"): the dual already says two. Now "−٢ يوم", as for the
    other counts. Seen.
17. **A region's own search could find nothing** (Location → Browse by country → a region): the country's 300 best
    matches were taken first and then filtered to the region. Seen: Saudi Arabia → Northern Borders → "al": "No place
    matches". Now the whole country is searched before the region is kept; after the fix, "al" there lists «الجديدة»,
    «الجميمة» and the rest.
18. **"Largest: … · 2 places" in Arabic read «٢ مكانًا»** (and "1 places" in English): the count is now its plural.
    Seen; after the fix «مكانان», «١٦٨ مكانًا».
19. **Online results repeated offline ones in Arabic** (the geocoder names places in Arabic; they were compared with
    the English name only). `OnlineDuplicateTest`.
20. **The watch's own city search ignored the forms of alef, alef maqsura and diacritics in Arabic** (`core`,
    `Gazetteer.search`): «دبي» found nothing (the list writes «دبى»), nor «ابوظبي» («أبوظبي»). Folded as the phone's
    search folds. `GeoNamingTest.arabicSearchIgnoresHamzaSeatsAlefMaqsuraAndDiacritics`.
21. **The last ten nights stopped on the 29th** (`core`, `IslamicEvent.LAST_TEN_NIGHTS`): in a Ramadan of 30 days
    the 30th was unmarked, and on it the card counted to next year's. `docs/ISLAMIC_DAYS_030.md` says "21 Ramadan to
    the month's end". `IslamicCalendarTest.theLastTenNightsRunToTheEndOfRamadan`.
22. **Other scripts' digits went through** (`Formatter.digits`): with Minhad following the phone's language, a phone in
    Bengali, Marathi, Nepali or Burmese had times and countdowns in those digits whatever was chosen.
    `FormatterTest.everyScriptsDigitsBecomeMinhads`.

23. **The sound library's "Source" and "Licence" opened web pages in the browser** (the owner, 29 November 2026: "I
    don't want any button in my app to take you to an outside link"). They are now written out under each credit as
    text that can be selected and copied ("Source: https://…", the address kept left to right in Arabic); the author,
    the recording, the licence's name and its address are all on the page, which is what the CC BY licences ask. No
    other page in this helper's part opened a web or store link (searched for `ACTION_VIEW`, `LocalUriHandler`,
    `openUri`). `NoOutsideLinksTest` (every page's source, except the Galaxy Watch page, done by another helper).

## Found, not fixed

- **Without "Alarms & reminders", the Adhan and the alarms come late and quiet** (Android's rule, not a code error).
  The prayers are then armed inexact (`setAndAllowWhileIdle`: Android gave Fajr a window of an hour on the emulator),
  and Android refuses to start the player from such an alarm ("Background started FGS: Disallowed"): the alarm 15
  minutes after Isha came 1 min 52 s late as a plain notification with the notification sound, the Adhan as the backup
  notification (fixed item 1 is what makes that one audible). The Adhan tab warns ("Alerts may come late. Allow exact
  alarms. Fix") and the welcome asks when the Adhan is turned on. Declaring `USE_EXACT_ALARM` (granted at install) is
  a Google Play policy question for the owner (Play allows it for alarm and calendar apps).
- **An alarm due while the phone restarts is lost** (the prayers have "pending" handling since 0.22; the user's alarms
  do not): rare, and a change to the alarm planner that needs its own tests.
- **The Adhan screen cannot show before the first unlock** (`AdhanAlertActivity` is not Direct Boot aware; making it so
  needs the settings it reads moved): needs a real phone restarted at night to judge.
- **The location page's place in a country's lists is not kept** when Android rebuilds the screen (a font-size change,
  or the app killed in the background): it starts again at the location page's first list.
- **"Rises tomorrow" for a moonrise two days away** (Find the Moon, a few minutes once a month just before midnight).
- **The evening of 20 Ramadan**: the du'a page counts the 21st night as begun, the Islamic days' card says the last ten
  nights are "tomorrow" (days, not nights). Wording for the owner.
- **In Arabic with Arabic-Indic digits, the "·" between facts can read as a zero** («مختصر · ٢ ث», "short · 2 s",
  looks like «مختصر ٢٠ ث», "20 s"; «كامل · ٨ ث» like "08 s"), wherever "·" stands next to a number (the sound
  library, the Adhan rows, the notification). A choice of separator for the owner (for example «،» or a wider gap), not
  changed here because it is everywhere in the app.
- **The Arabic countdown's sign stands at the number's left** («−٩:٤٣:٠٥» in the notification, «+٢٠:١٠» on the home
  screen), the same bidirectional rule as item 14; in Arabic that is after the number in reading order. Left as it is:
  the owner has seen the Arabic notification (0.31) and the home screen is another helper's; noted in case it is not
  meant.
- **Two regions named "Other places"** in some countries (places the offline list gives no region), and a few places
  with only an English name in the Arabic lists (data).
- **A compass with a magnetometer but no rotation-vector sensor and no accelerometer** would wait forever on the Qibla
  page (very rare hardware; not seen).
- Suspicions not shown to happen: the notification coming back after being turned off if its rebuild is slower than
  300 ms; the countdown's service stopped in the instant before it goes foreground.

## In other helpers' areas (not touched)

- **Home screen, no location yet** (`ui/today/TodayScreen.kt`, `NoLocation`): the "Set location" button is under the
  tab bar (the box ignores the page's bottom padding). Seen after refusing location in the welcome: only the 28 px
  under the bar could be tapped. Fix: pad the column's bottom by the content padding's bottom.
- **Outside links on the Galaxy Watch page** (`ui/watch/WatchScreen.kt`: the install guide, the Play Store) and
  `data/WatchSetup.openPlayStoreOnWatch` (asks the watch to open its store page): left to the helper of that page.

## What was tested, and what was not

- Unit and render tests on the PC (`tools/pc/gradle.sh`, `:alerts:testDebugUnitTest :app:testDebugUnitTest
  :core:prayer:test`, with `:app:assembleDebug`): **alerts 27, phone 233, prayer engine 199 (4 skipped by design), no
  failures**. New tests: `BackupChannelTest`, `PlayerLimitAfterRecoveryTest`, `StopBeforeSoundTest` (alerts);
  `StatusRefreshWindowTest`, `StatusBlockedTest`, `NoOutsideLinksTest`, `OnlineDuplicateTest`, and new cases in
  `FormatterTest`, `PlaceTextTest` (phone); new cases in `GeoNamingTest`, `IslamicCalendarTest` (engine). Assertions
  changed only to the new truth, each saying so: the Arabic-Indic degree strings in `FormatterTest` and
  `QiblaDegreesTest` (a left-to-right mark before the unit; the Western strings are unchanged).
- The emulator, as described at the top; each "Seen" and "after the fix" above was read there (`uiautomator`,
  `dumpsys`, screenshots), on the debug build.

**Not tested**: anything on the owner's phone or watch. The emulator has no Google Play services (no fused location,
no Wear OS Data Layer), no real compass, and its notification shade is Android's, not One UI's.
