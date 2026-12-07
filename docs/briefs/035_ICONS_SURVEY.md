# Icons in place of words (owner request 25): the survey, 7 December 2026

A read-only survey by a helper; the lead applies it in one pass after 0.35's branches are merged (paths relative to `app/src/main/java/com/noor/app/` unless marked). Not yet decided item by item.

I found 11 places where an icon or a small sample should replace a word, and rejected about a dozen others. The renders I looked at are from before 0.35, so I checked every line against the current code on `plan/035`. Paths below are relative to `app/src/main/java/com/noor/app/` unless marked.

**Two shared pieces would cover most of the list:**
- Move the Dawud card's pattern (`ui/dua/DawudCard.kt:201`: the word in a `PlainTooltip` on tap and long press, plus a `contentDescription`) into a shared `NamedIcon` in `ui/components/`.
- `Segmented` (`ui/adhan/AdhanComponents.kt:147`) and `SettingsSegmented` (`ui/settings/SettingsComponents.kt:278`) only take words. Give them an optional icon list, as `EditorTabs` already has (`ui/components/EditorKit.kt:195`): each option is still named by its word for TalkBack, and the chosen option's tooltip shows its word.

## Candidates, strongest first

1. **Where alerts ring: `ui/adhan/AdhanScreen.kt:326-328`**. "Phone / Watch / Both" becomes `Icons.Rounded.Smartphone`, `Icons.Rounded.Watch` (Settings already uses it for the watch), and the two side by side for Both. Nobody needs to learn these. Word: tooltip and TalkBack.
2. **Alert history status dot: `ui/adhan/AlertHistoryScreen.kt:135`** (colours from `outcomeColor`, :103). Today a green, yellow or red dot is the only sign, so colour alone carries the meaning. Use `Icons.Rounded.CheckCircle` (played), `Icons.Rounded.Error` (played with a stand-in sound) and `Icons.Rounded.Cancel` (did not sound), in the same colours. The tooltip names the group; the sentence below stays.
3. **Widget editor, text position: `widget/editor/EditorPanels.kt:500`**. "At the side / In the middle" becomes `Icons.AutoMirrored.Rounded.FormatAlignLeft` (it flips for Arabic) and `Icons.Rounded.FormatAlignCenter`. These are the standard alignment icons.
4. **Feedback topics: `ui/feedback/FeedbackScreen.kt:144-145`**. Six chips run off the screen (the render cuts the fourth to "T…"). Use `Lightbulb` (idea), `ReportProblem` (problem), `Schedule` (prayer times, the same clock Settings uses), `Translate`, `Favorite` (something I like), `MoreHoriz` (other). The chosen chip shows icon and word; the others show the icon, with the word in a tooltip.
5. **Theme: `ui/settings/SettingsScreen.kt:255, 350`**. "Day / Night" become `Icons.Rounded.LightMode` / `DarkMode`. "System" has no obvious icon: either `BrightnessAuto` or keep the word "System". That choice is a judgement call.
6. **Widget tap action: `widget/editor/EditorPanels.kt:399`**. "Today / Qibla / Adhan" become the tab bar's own icons (`R.drawable.ic_tab_today`, `R.drawable.ic_kaaba`, `Icons.Rounded.Mosque`, from `MainActivity.kt:636-638`), which the user sees on every screen.
7. **Widget highlight style: `widget/editor/EditorPanels.kt:508`**. "Filled / Outline / Colour" become three tiny drawn samples (a filled pill, an outlined pill, gold text). A sample shows the choice better than a word.
8. **Digits as samples: Studio `ui/watch/studio/StudioSheets.kt:379` and widget editor `widget/editor/EditorPanels.kt:393`**. Show "0123" and "٠١٢٣" instead of "Western" and "Arabic-Indic", as Settings already does (`ui/settings/SettingsScreen.kt:258`). This makes the three places match.
9. **Widget countdown style: `widget/editor/EditorPanels.kt:504`**. "Timer / Words" become samples from the formatter ("1:05" and "1 h 5 min").
10. **Buttons that are already icon-only but have no tooltip**: Undo/Redo `BarIcon` (`ui/components/EditorKit.kt:170`), the timetable's Share (`ui/timetable/TimetableScreen.kt:218-230`), and the home screen's du'a hands button. Add the tooltip on long press only, since a tap already does the action.
11. **Watch home, tool tiles: `wear/src/main/java/com/noor/wear/ui/NoorWearUi.kt:147-152`**. Drop the words "Qibla" and "Tasbih" and keep the Kaaba and beads icons with their figure (258°, 33). Space on a round screen is tight, and the full name is already read by TalkBack. Wear has no tooltip, so this is TalkBack only. Lower priority.

**Optional tiny swap on the Qibla screen** (no redesign): the "Qibla" and "Phone" captions (`ui/qibla/QiblaScreen.kt:264`) could become the Kaaba icon and `Smartphone`. "Accuracy" stays, because it opens a page. Only if the owner wants it.

## Considered and rejected

- **Volume label** (alarm and prayer pages): in 0.25 the slider stood alone with an icon, and the owner said "the master volume doesn't really make sense". 0.26 added the word back (`ui/adhan/PrayerAlertScreen.kt:354`).
- **Prayer names in Today's list and the timetable's column heads**: the names are the content. The prayer icons tell Fajr and Isha apart only once learned.
- **Du'a night legend** (Maghrib, Midnight, Last third, Fajr, `ui/dua/DuaDial.kt:170-173`): these are religious times, and midnight and the last third have no obvious icon.
- **"Fajr" badge in the Adhan library**: the word is short, and a Fajr icon is not obvious.
- **"Adhan · Makkah" on the Adhan tab's rows**: an icon cannot tell Adhan, Fajr Adhan and Short Adhan apart.
- **Gregorian/Hijri, Active/Always-on, Auto/High/Medium/Low graphics, Whole/Opening, Full/Short, Dim/Normal/Hide**: no icon says these at a glance.
- **Moon rise and set, distance, size, phases**: Material has no moonrise icon, and quarter-moon icons flip between hemispheres.
- **Prayers/Alarms tabs, Settings rows, section headings**: navigation and headings stay words.
- **"Now" and "in 2 h 11 min" on Today, "Drag the sky…", "Test in 5 seconds", "Go to today", the Fix buttons**: a status a first-time user must read, a hint, or actions.
- **Studio "Asleep" and "Reset" captions**: the moon icon for asleep is not obvious, and Reset must say what it does.
- **Language choices** (English / العربية): languages are named in words by convention.
- **Alarm weekday letters, the watch's "Today 33" under the tasbih**: already compact.

Screens looked at: the Today, Adhan (prayers, alarms, Fajr, library, devices), New alarm, Alert history, Settings, Prayer times, Watch, Qibla, calendar and Studio screenshots, and the du'a, location, feedback and home-scenery renders. The widget editor and the watch app I read in code only. Nothing was edited, built or committed.
