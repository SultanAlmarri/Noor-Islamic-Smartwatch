# Settings cleaned and reorganised, the tester's options removed (0.27)

The owner, 28 November 2026, after using 0.26 on his Samsung phone: "there's so much unnecessary text in the settings
... go through entire settings and just remove any unnecessary text." "Remove all the junk and bloat on the app ...
remove all unnecessary features." Each of his points below, what it was, what it is now, and what was removed. Every
sentence that stayed was asked "does a person need this to act?".

## 1. The tab one is in always goes back to its first page

**Before.** Tapping the lit Settings tab went back to Settings' first page only sometimes (the owner: "sometimes it
works, sometimes it doesn't"). Three causes, all in `MainActivity.openTab` and `LocalTabReselect`:

1. The main one, found by the new test: `openTab` decided from the page on show and the tab as they were captured
   when it was last made, and the tab bar was handed it as `::openTab`, a reference to a local function. Kotlin's
   function references are equal whatever they captured, so whenever the tab bar's other arguments were unchanged
   (from Settings to Galaxy Watch, from About to the privacy policy: the same lit tab, the same fade) Compose skipped
   the tab bar and kept its old `openTab`, for which the page on show was still Settings itself: the tap popped
   nothing. From a page whose fade differed (Today to the month's table) the bar was rebuilt and the tap worked:
   hence "sometimes".
2. A page pushed over Settings from one of Settings' own pages (About → the sound library, Prayer times → the accuracy
   page) was popped, but Settings itself stayed on the page it had been pushed from: the count that sends Settings to
   its first page was raised only when Settings itself was on show.
3. The count was one for all four tabs, so a tap on the lit Today tab made Settings (and the Adhan tab) go back to its
   first page the next time it was shown: a page of Settings was lost by touching Today twice.

**Now.** `openTab` reads the page on show and the tab from the back stack at the moment of the tap. Each tab has its
own count (`taps`), given only to that tab's first page (Settings, Adhan); a tap on the tab
one is in pops whatever was pushed over it and raises its count, always, from any depth. Settings reads the count
before it draws, so the first frame after the tap is already its first page (no slide from the old page). Switching to
another tab and back still keeps one's place in a tab, as on iOS; tapping the tab one is in takes one home. (26 December
2026: no longer. Each tab opens at its own first page: a first-time user took the page last used in a tab for the tab
itself, three times. The first page is as it was left, but for Settings' and Adhan's, which start at their top; a page with something
half written is there again. Coming back from another app keeps every page, as before.)

**Test.** `TabReselectTest` (the app itself, its real tab bar and navigation, Robolectric): from Prayer times, from
Prayer times → Calculation method, from About → Privacy policy (a pushed page), from Galaxy Watch, and on the Adhan tab
from Devices and silent mode, the tab takes one to its first page; and Today tapped twice leaves Settings on About.

## 2. Theme: three choices on the row itself

**Before.** Theme opened a sheet of four: Follow the sun (the default: light from sunrise until Maghrib), System,
Night, Day.

**Now.** The Theme row holds the app's segmented control: **System · Day · Night** (the default first, then the day
before the night; mirrored in Arabic: حسب النظام · نهاري · ليلي). One touch, nothing opens. "Follow the sun" is gone:
`ThemeMode` is `SYSTEM, LIGHT, DARK`, a stored `SUN` reads as System (an unknown name falls to the default), and the
default is System. It was not the only way the pages follow the live sky: the pages' sky (`Backdrop`) follows the Sun
at the place in every theme; Follow the sun only switched light and dark at sunrise and Maghrib. (`rememberDaylight`,
which only it used, is gone; `NoorTheme` lost its `daylight` parameter, and `widget/WidgetConfigActivity.kt` its one
use of it.)

## 3. "Language and region" is "Language & numerals"

**Before.** A page of four: Language, Numerals, Time format (each a sheet), and under "Calendar" Adjust Hijri date with
the date it gives and a note on Umm al-Qura.

**Now.** "Language & numerals" ("اللغة والأرقام"; the owner: "it should be like language & numerals"), three rows,
each chosen on the row (segmented): Language (System · English · العربية, each
language named in its own script, as phones list them), Numerals (0123 · ٠١٢٣, each written in its own digits),
Time format (12-hour · 24-hour). The Hijri date adjustment moved to **Prayer times**, where the times and the calendar
are set, with "Today: 8 Jumada al-Akhirah 1448 AH" under it; the Umm al-Qura note under it is gone (one who needs to
adjust knows why).

## 4. The privacy policy in the app; the acknowledgements kept out of sight

**Before.** About Minhad: the mark, the name, a tagline ("Prayer times from the sky above you."), Adhan library
("Sources and licences"), Privacy policy (opened GitHub in the browser), Acknowledgements (a page), Version.

**Now.** About Minhad: the mark, the name, "Version 0.27.0" under it, one row, **Privacy policy**, and at the page's
foot a quiet line, **Acknowledgements**. The owner first asked for the acknowledgements to be removed, then (the same
day): "keep the acknowledgement section and just keep it hidden in the About Minhad section. And please don't put this
credit line with each recording." So the page is kept as it was (whose work Minhad stands on, with the notices their
licences ask for, in both languages), reached only from that line: it is not a row of Settings' lists and search does
not find it (ScreenshotTest checks that). The Privacy policy row opens a
page of the app (`ui/settings/PrivacyScreen.kt`, route `settings/privacy`) with the policy itself in the app's
language. Its text is `docs/PRIVACY.md`, copied into the app's assets when the app is built
(`app/build.gradle.kts`, `privacyPolicyAsset`), so the page and the published policy cannot differ; `PrivacyPolicy`
reads the English or the Arabic half, leaves out the notes for the owner, the review marks (**[CHECK]**, [للمراجعة]) and
what is still to be filled in (`[DATE]`, `[PUBLISHER NAME]`, `[CONTACT EMAIL]`): the effective-date line and the
Contact section are not shown until the owner fills them in, and then appear by themselves. The table of permissions
becomes one entry per permission. `PrivacyPolicyTest` checks both halves. The tagline and the library's row (the library is on the Adhan tab) are gone.

## 5. Galaxy Watch, with the least text

**Before.** Under the watch card: a row "Prayer alerts on the watch · Adhan › Devices and silent mode: choose Watch or
Both", and a section "On the watch" of five rows that went nowhere (the app, two tiles, four complications, Minhad
watch faces, works without your phone) with a footer. In the card: "· Wear OS 5" after the watch's name, and a
sentence under each step, even where its button says it all.

**Now.** One row under the card, **Alert on   Phone ›** (or Watch, Both, Off: the Adhan tab's own words, which it
opens). The "On the watch" section is gone. The steps say only what is needed: "Installed · version 0.26.0", "Tap
Install on your watch.", "The watch did not answer. Wake it and try again.", "Not installed yet.", "This copy of
Minhad is not from the Play Store: install the watch app with the guide.", "After step 1.", "Received at 9:41 PM.",
"Sent at 9:41 PM. Waiting for the watch.", "Needs Wear OS 6 (this watch has 5).", "Confirm on your watch.", "Added to
your watch faces.", "To show it, touch and hold your watch face, then choose Minhad.", "Open Minhad on the watch
once."; no sentence where the button below says it ("Install on watch", the faces with "Show on my watch"). The face
chooser lost "Sample picture. Your watch shows..." and "Your watch shows the change at once...". The Settings row is
"Galaxy Watch" without "Install, sync, watch face" under it.

## 6. Prayer-time accuracy removed

**Before.** Prayer times → Prayer-time accuracy ("How the times are checked, and the sources"): the method in use and
its measured figures, every method's statement.

**Now.** Gone: the page (`AccuracyScreen.kt`), its route, its row, its strings, and the two tests that tested only that
page (`AccuracyGroupsTest`, `AccuracyStatementsTest`). `docs/PRAYER_ACCURACY.md` and every accuracy test of the engine
are untouched. The Prayer times page still opens on what the times follow and in one line on what grounds ("Its own
method, checked against its published timetable."). The home screen's `onOpenSource` (never called) is given nothing.

## 7. A search field on the calculation methods

**Before.** A sheet of 28 methods (each with a line on its kind of evidence), no search.

**Now.** A page of its own from Prayer times (a list of 28 with a keyboard over it is a page's work; the sheet could
not be checked in a render either), with a search field at its top: "Search by name or country". A method is found by
its name, the authorities that use it, the countries where Minhad chooses it by itself (the Muslim World League for
every country without an authority of its own), each in English and Arabic and as its ISO code, and its Fajr and Isha
angles; in either digits (١٥ finds 15°); accents, case and the forms of alef do not matter (`MethodSearch`, with the
location search's folding). The evidence lines are gone (accuracy is no longer told). Automatic first; the one in use
in gold with a check; a touch chooses it and goes back. `MethodSearchTest`.

## 8. The tester's options removed

**Removed:** Settings → Testing and its row, `TestingScreen.kt` (the time, season, weather, fog, scenery, demo,
notification tests), the route `testing`, the banner over the tab bar (`TesterBanner`, and the room `AppFrame` kept for
it), `BuildConfig.TESTER` and `-Pminhad.store`, their strings, and the renders of the page and the banner
(`PagesDesignTest`, `HomeFrameDesignTest`).

**Kept, because something needs it:** `NotificationTests` moved to the unit tests (`app/src/test/.../testing/`):
`NotificationTestsTest` checks with it that the longest notifications fit on the owner's phone and keep their
information, through `StatusNotification.test` (the hook is now used by that test only). `Tester` is a handful of
constants that `ui/today/LivingSky.kt` still reads (always "as it really is"; remove them with those reads, in the home
sky's files) and `restoreAfterDemo` (gives a user's scenery back if the app was closed during a demo;
`DemoRestoreTest`). Nothing in `.github/workflows` or `tools/devicetest` used the page: they use `TestHookReceiver` and
the `noor.route` start extra (debug builds), both untouched.

**Left to settle (RELEASE.md C1):** the status-bar timer's slot mode and lead time were chosen on the tester's page
only. A phone that stored a choice there keeps it, and it can no longer be changed (other than by clearing the app's
data); every other phone has the defaults (mode 3, 80 ms).

## 9. Text taken out elsewhere in Settings

| Where | Removed | Now |
|---|---|---|
| Update in the background | "On: checks every few hours using low-power location" / "Off: updates when you open the app..." | the switch |
| Location precision | "Precise: neighbourhood names, best Qibla bearing" (or the approximate sentence) | "Precise" / "Approximate" at the row's end |
| Prayer times row | the authority under the title | the authority at the row's end |
| Calculation method (when automatic) | "Automatic for my location: IACAD — Dubai (Dulook DXB)" | "Automatic for my location" (the card above names the authority) |
| Galaxy Watch, About Minhad | two cards of one row each | one group |
| Personal adjustments | "Add or subtract minutes for each time" when none are set | nothing (the sheet still says it) |
| High-latitude rule | "Only matters far north or far south." (the row shows only there) | nothing |

The countdown notification's page (its switch, the status-bar timer's options, `StatusPreview`) is the notification
helper's part of 0.27 and is left exactly as it was here (its rows in `SettingsScreen.kt` are 0.26's, word for word).

## Tested, and how

Software renders (Robolectric) and unit tests, not a phone. Renders looked at: Settings, Prayer times, the
calculation methods (and searched), Language, the countdown notification, About, the privacy policy, the watch page in
its states; English and Arabic, night and day, text at 1.3 and 1.5. Not tested on a phone: the segmented rows under a
finger, the keyboard over the methods' search, the language changed from its row (the activity is recreated: the
Language page stays open), the privacy page's length on a small screen.

## 10. After the "would Apple ship this?" review of the 0.27 renders

| The review | Now |
|---|---|
| "Adjus / t Hijri / date" broke mid-word at large text, squeezed beside the stepper | The row is **Hijri date** (التاريخ الهجري); the stepper has a line of its own under the name, at any text size. |
| Arabic theme "حسب النظام" on two lines | **النظام** (the segment fits). |
| The Prayer times row's value cut, "دائرة الشؤون الإسلام…" | `SettingsItem`: a value at the row's end that does not fit whole goes under the title, whole (as with large text). Applies to every such row; no value is cut any more. |
| Asr: "Standard (Shafi'i, Maliki, Hanbali) · Method default" | "Standard" or "Hanafi" at the row's end; who follows it and "Method default" stay in its sheet (search still finds the full name). |
| "very light, for any phone Higher settings use more battery" (no full stop) | Each graphics line ends with a full stop; "Higher settings use more battery" is gone (each line already says how light it is). |
| Galaxy Watch: "Alert on   Off" | **Alerts ring on   Phone / Watch / Both / Off** (Arabic "التنبيه على"); also the heading of Devices and silent mode. |
| "Countdown in the status / bar" | **Status bar countdown** (Arabic unchanged: it fits). |

Renders looked at: Prayer times (EN/AR, 1.0 and 1.5), Settings (EN/AR, dark/light, 1.5), Galaxy Watch, Home screen's
graphics line, the status-bar row and page. Software renders, not a phone.
