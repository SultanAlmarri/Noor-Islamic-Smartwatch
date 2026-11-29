# The text pass (0.30): less to read on every screen

The owner, 29 November 2026: "I noticed that the app has a lot of unnecessary text. Remove all the unnecessary text,
please." The rule applied to every line of the phone app: a label says what a thing is; a line under it stays only where
the user would otherwise not know what to do or what will happen. 0.27 had already taken a pass at Settings
(`SETTINGS_027_NOTES.md`); this pass covers every screen. It is a text pass: no layout was redesigned.

How it was looked at: every screen rendered before and after (Robolectric software renders: `ScreenshotTest`,
`PagesDesignTest`, `AdhanDesignTest`, `Adhan027DesignTest`, `AlarmsDesignTest`, `StatusBarSetupDesignTest`,
`WelcomeDesignTest`, `WhatsNewDesignTest`, `TimetableDesignTest`, `DuaDesignTest`, `MoonPageDesignTest`, the Islamic
days' renders), English and Arabic. Software renders, not a phone.

Arabic was shortened in the same places, in its own words (not word for word). English and Arabic keep the same
strings (checked with an XML parse: the only English-only string is `widget_preview_count`).

## Strings nobody saw

122 strings (112 in `strings.xml`, 9 in `strings_moon.xml`, 1 in `strings_face.xml`) were no longer used by any
screen (left over from the Adhan library's filters, the old reminder, the old accuracy page, 0.9's sceneries and so
on). They were removed from both languages. 26 more became unused with this pass and went the same way.

## Settings

| Where | Before | After |
|---|---|---|
| Countdown notification → Show the countdown in notifications | "The next prayer and a live countdown, one swipe away." under the switch | the switch alone (the notification is drawn above it) |
| Status bar countdown switch | "Like a timer: the time to the next prayer stays at the top of the screen." | nothing: the picture under the switch shows it. A line only when it cannot work: "Needs Android 16 or later." |
| … when the phone refused it | "Your phone did not show it in the status bar, so the notification keeps Minhad’s own large countdown. Some phones show it only for the apps they choose." | "Your phone did not show it in the status bar." |
| Personal adjustments (sheet) | "Add or subtract minutes for each time" | "In minutes" (the steppers show "+1", "−2": the unit must be said) |

## Status bar countdown → Set it up on this phone

| Before | After |
|---|---|
| "Minhad’s countdown stays at the top of your screen, like a timer. This is what your phone needs for it." under the picture | gone (the picture says it) |
| Step "Allowed for Minhad": "Android lets you turn this off for each app. Turn it on for Minhad." | gone: the step's name and its Allow button |
| Step "Live notifications": "In Developer options, search for “Live notifications” and turn this switch on. Then the countdown shows at the top of your screen." | "In Developer options, search for “Live notifications” and turn it on." |
| "Phones don’t let apps check this switch" | "Minhad cannot check this" |
| "Android accepted the countdown. If it is not at the top of your screen, check the last step." | "If the countdown is not at the top of your screen, check the last step." |
| "Come back here after each step: this page checks again." | "Come back here after each step." |

Kept: the Developer options step's directions (Build number, the PIN), which a person cannot guess.

## Home screen (scenery and graphics)

| Before | After |
|---|---|
| "The landscape under the home screen’s sky." over the page | gone |
| Graphics: "The realistic sky: rendered sceneries, clouds and water." / "The layered sky, lighter on your phone." / "The simplest sky: very light, for any phone." / "Automatic chose Low for this phone." | "The most realistic sky." / "Lighter on your phone." / "The lightest, for any phone." / "Chose Low for this phone." (one line still says what each level costs) |
| Sun's path: "The Sun's arc over the scenery, with the prayers on it" | the switch's name alone |
| Seasons: "Follow the real season where you are." | the switch is named **Real seasons** (الفصول الحقيقية), beside **Real stars**, with no line |
| Real stars: "The stars where they really are tonight." | the switch's name alone |

## Location

| Before | After |
|---|---|
| Use my current location · "Follows you when you travel" | the row's name alone |
| Choose on the map · "Satellite view: put the pin exactly where you are" | the row's name alone |
| Enter coordinates · "Latitude and longitude, in any common format" | the row's name alone |
| A city's centre · "The city as a whole" | the row's name alone |
| Confirm: "UTC+4 · No daylight saving time here." / "UTC+3 · Daylight saving time is in effect now. Clocks change here for daylight saving; prayer times follow automatically." | "UTC+4" / "UTC+3 · Daylight saving time now" / "UTC+1 · Clocks change for daylight saving" |
| Coordinates: "Or paste them in one line, for example 25.2048, 55.2708 or 25°12′17″N 55°16′15″E. A map link works too." | "Or paste them in one line, such as 25.2048, 55.2708, or a map link." |
| Search: "No place matches “x”. Try the city’s name in English or Arabic." | "No place matches “x”." |
| Map: "Move the map to put the pin on your spot" | "Move the map to place the pin" |

Kept: "Prayer times are for" over the place, "Calculated with …" / "Official times published by …" under the day's times
(what the times follow).

## Adhan tab and its pages

| Where | Before | After |
|---|---|---|
| Devices and silent mode, Phone | "The phone alerts; the watch stays quiet." | nothing |
| … Both | "Both alert, each on its own." | nothing |
| … Watch | "The watch alerts on its own, even away from the phone; the phone stays quiet." | "The watch alerts on its own, even away from the phone." (the one thing the word does not say) |
| Play in silent mode and Do Not Disturb, off | "A silent notice while the phone is silent." | the switch alone |
| My sounds row | "Import your own MP3, M4A, AAC or WAV files" / "Imported: 3" | nothing / "3" at the row's end |
| My sounds page, empty | "No sounds yet. Import an MP3, M4A, AAC or WAV file." + "Your sounds stay on this phone." | "No sounds yet." (the button says Import a sound) |
| My sounds page, with sounds | footer "Your sounds stay on this phone." | none |
| Every prayer → Master volume | "Sets every prayer’s volume" | the name alone |
| Start softly, on | "Rises to full volume over 30 seconds" | nothing ("On for some prayers" stays: it explains a switch that is neither on nor off) |
| A prayer's page while alerts are off | "Prayer alerts are off, so this prayer will not alert." | "Prayer alerts are off." over "Turn on prayer alerts" |
| Needs a location | "Set a location first: alerts need prayer times." | "Set a location first." |
| Warnings | "Notifications are off for Minhad, so no alert can appear or sound." / "Your alarm volume is at zero, so the Adhan will be silent." / "… so alarms will be silent." | "Notifications are off for Minhad: no alert can sound." / "Alarm volume is at zero: the Adhan will be silent." / "… alarms will be silent." |
| A watch that has not reported | "Galaxy Watch has not reported its alert status yet. If this stays, update Minhad on the watch." | "Galaxy Watch has not reported yet. If this stays, update Minhad on the watch." |
| Alert history, empty | "Nothing yet. Each alert will appear here." | "No alerts yet." |
| Alarms, empty | "Wake up before Fajr, or be reminded after an Adhan: for example, 25 minutes before Fajr." | "For example, 25 minutes before Fajr." (under "No alarms yet": it says alarms are set from a prayer) |

Kept: every warning's consequence and its button (exact alarms, battery, the Adhan category, the lock screen),
the alert history's outcomes (they are what the page is for), the confirmations before deleting a sound (what each
prayer or alarm will play instead), and the recordings' licence notes (a CC BY-SA recording must say what was changed).

Not changed: the Adhan library page (`SoundLibraryScreen`) still writes "Licensed recording" under the owner's
recordings, from `assets/sounds/library.json` (made by `tools/sounds/build_library.py`), but no screen opens that page
any more (the route is kept, nothing navigates to it), so nobody sees it. If it comes back, take that line out there.

## Galaxy Watch and the watch faces

| Before | After |
|---|---|
| Under each Minhad face's picture: "The time large, the Hijri date, the next prayer and a ring that fills until it, over the dunes." (and the Dial's, Minimal's, Original's) | the face's name alone (the picture shows it) |
| Minhad Studio card: "Design your own watch face and send it with one tap." | "Design your own watch face." |
| Studio, My designs, empty: "Designs you save appear here, ready to put on your watch again." | "Designs you save appear here." |
| Studio, edge: "The prayer ring fills from one prayer to the next. The day’s dial shows the whole day, midnight at the bottom and noon at the top, with the six times and the Sun now." | "The ring fills from one prayer to the next; the day’s dial shows the whole day." |
| Seconds: "A ticking second hand, or seconds beside the time. Uses a little more battery." | "Uses a little more battery." |
| Pixel shift: "Moves the always-on picture a little each minute, against screen burn-in." | "Against screen burn-in." |
| Outlines: "Draws always-on text as outlines: fewer lit pixels, longer battery." | "Fewer lit pixels, longer battery." |
| "On your watch. To show it, touch and hold your watch face, swipe to Minhad Studio and tap it. Wear OS lets you choose the face, not an app; you do this once." | "On your watch. To show it, touch and hold your watch face, then choose Minhad Studio." |
| "Your watch came with Wear OS 6, which runs only faces in the newer format, so Minhad Studio cannot run there. The Minhad faces on the watch page can." | "Minhad Studio cannot run on a watch that came with Wear OS 6. The Minhad faces on the watch page can." |
| "No watch with Minhad in reach. Your design goes to the watch when it next connects." | "No watch in reach. Your design goes to it when it connects." |

0.27 had already taken the watch page itself down to its steps; they were left as they are.

## Welcome

| Before | After |
|---|---|
| Location: "Minhad uses your location to work out your prayer times. It has no account and no server of its own: your location is never sent to Minhad." | "Minhad uses your location to work out your prayer times. Your location is never sent to Minhad." (what the permission is for, and the privacy promise, stay) |
| Adhan: "Even with the phone locked. Change it any time on the Adhan tab." | "Change it any time on the Adhan tab." |
| Exact alarms: "Android lets Minhad sound the Adhan at the exact minute only if you allow “Alarms & reminders”. Without it, the Adhan may come late." | "Allow “Alarms & reminders” so the Adhan sounds on the minute. Without it, it may come late." |

Kept word for word: the background location dialog ("… even when the app is closed or not in use …"): Google Play
requires that disclosure as it is. The cover's four lines were kept (one short line under each, the pattern of
Apple's own welcome screens).

## Today, the calendar, the coming days, the timetable

| Before | After |
|---|---|
| Coming days: "By the Umm al-Qura calendar, with your Hijri adjustment. A month begins when its crescent is sighted, so the day the authorities announce may differ by one." | the calendar's own one line: "Umm al-Qura. A month may start a day apart by local moon sighting." |
| No location: "Choose your location to see today’s times, the sky above you and the Qibla." | "Choose your location to see today’s times." |

Kept: the home screen's "until Isha" / "since Asr began" and the drag hint (they teach the sign and the drag), the
calendar's Umm al-Qura line, the timetable's Ramadan line and what the times follow ("Its own published times, for
each day." and the other statements of how the times are made: CLAUDE.md's honesty rule).

## Widgets

| Before | After |
|---|---|
| Widgets page, where the launcher cannot add one: "Touch and hold an empty part of your home screen, tap Widgets, find Minhad, then drag the widget you want onto the screen. Touch and hold a widget, then tap Settings (or the pencil) to customise it." | "Touch and hold an empty part of your home screen, tap Widgets, then find Minhad." (the page itself customises each one) |
| Widget settings: "That accent colour would be hard to see on this background, so the widget uses a visible one." | "Hard to see on this background: shown in a visible colour." (as the text colour's line already said) |
| The launcher's widget list, e.g. "All of today’s prayer times, the next one marked, with the place, the Hijri date and the countdown" | "Today’s prayer times, the next one marked" (each of the six shortened to what the widget is) |

## Not touched, on purpose

- The du'a and Islamic days' texts, their references and translators; "End of Isha’s preferred time"; the days'
  "what is done" lines (all from the evidence, `DUA_TIMES.md`, `ISLAMIC_DAYS_030.md`).
- The privacy policy (its text is `docs/PRIVACY.md`) and the acknowledgements (their notices are what the licences ask).
- The Qibla page (liked as it is; its lines are instructions: calibration, no compass).
- TalkBack labels (`contentDescription`, `onClickLabel`): none was shortened; none described a line that is gone.
- The watch app's own strings.
- The Moon page and What's New (each line already one short sentence).

## Tests changed to the new text

- `MainFlowTest`: the location page's new sentence.
- `SceneryScreenTest`: the Sun's path switch is found by its name, and the line under it and the page's intro are
  checked to be gone.
- `Adhan027DesignTest`: "Master volume" is shown and "Sets every prayer’s volume" is checked to be gone.
- `StatusBarSetupDesignTest`: its picture of the switch's row draws the row as the page does, with no line.
