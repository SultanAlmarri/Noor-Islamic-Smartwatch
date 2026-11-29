# Widgets in 0.32: every option in the editor works, or is not offered

The owner, 29 November 2026, on his phone with 0.31.0: "the widget editor. I like that there's a lot of options, but
some of the options don't even work. Like when I turn on Hijri date or Gregorian date, it doesn't show up ... In the
Show section, everything should work in the options. I don't want anything to be broken. Fix everything."

Made by a helper on `fix/032-widgets` (from `main` 22889bc, 0.31.0), on the owner's PC, and finished in a cloud session (section 5). Nothing here was run on the
owner's phone. What was checked, and how, is under each part and at the end.

## 1. What was broken, and why (one cause under most of it)

**The cause.** Since 0.24 the editor (`WidgetConfigActivity`, `WidgetSettings`) showed every choice to every widget of
the prayers, whatever its layout. But each layout (`WidgetDesigns`: the 0.24 compositions, kept whole and scaled since
0.27) draws only some parts. A choice whose part the layout does not draw was saved, read and passed to the renderer,
and changed nothing. The editor's preview and the home screen were never different: both are the same RemoteViews from
`WidgetRender` (checked again: a placed widget's home-screen picture equals the editor's preview, `WidgetEveryOptionTest`).
The update after saving was also fine (`Widgets.refreshAsync` on each change).

Measured, not guessed: a first version of the new test rendered every kind, layout and choice on 0.31's code and
compared the pictures (`app/build/option_probe.txt` while working). On 0.31, in English, with the default options:

| Choice (Show section and others) | Layouts where it changed nothing on 0.31 |
|---|---|
| **Hijri date, Gregorian date** | every layout of every widget, **including** Next prayer's Wide and Tall (the only two that drew them): there the dates were the first thing dropped when the place left no room, so with "Madinat Al Mataar, Dubai" they never showed. Only the Gregorian date alone showed, in Tall. |
| Place | all but Next prayer Wide and Tall |
| Progress bar | all but Square and Tall (Next, Sky) and Full (Today) |
| The next prayers | all but Wide and Tall |
| Icon (Show) and Icons (Look) | Compact (Next, Today, Sky), List and Row (Today, Strip), Ring; on the Sky's arc "Icon off" only moved sunrise's and sunset's times onto their signs (seen on the emulator) |
| Prayer name, Adhan time, Countdown, Seconds, Main number, Countdown style | the list layouts (Today List and Row, the Strip) |
| AM/PM | the Strip (times without AM/PM); everywhere with a 24-hour clock |
| Accent colour | Compact, Banner, Wide (colourful signs carry no accent); Today's Columns and List over the sky (the marked prayer's capsule shows the text's colour there); the Sky's arc (always gold) |
| Prayers shown, Row order, Past prayers, Highlight | every layout that is not a list; Row order also in English (both orders are the same there), and in Today's List and Full (rows, not a row) |
| "Shuruq where there is room" | the same as "With Shuruq" everywhere since 0.27 (each layout is drawn at its own size, where there is room) |
| Alignment | Banner and Wide; the Date's Compact and Banner (and it was not offered on the Sky's and Today's Compact, where it works) |
| Text size | part of the slider: under about 85–95 % the text is held at 11 dp, so the low end did nothing; Today's Row cannot grow past about 95 % (its six columns fill the width) |
| Opacity | part of the slider on some backgrounds: under the level where the text still reads the widget is made more solid by itself |

## 2. What changed

### The dates on every widget of the prayers (`WidgetDesigns`)

Every layout of Next prayer, Today's prayers, Minhad sky, Countdown ring and Prayer strip now draws the dates when the
Hijri or the Gregorian switch is on ("17 Jumada al-Akhirah · 27 Nov"; the Hijri month shortened, "17 Jum II · 27 Nov",
where the full name does not fit; the Hijri over the Gregorian where neither fits on one line). Where: Compact under the
countdown (made a little smaller); Square under the Adhan time; Banner as a third line beside the sign; Wide and Tall on
the place's line where both fit, else on a line of their own under it (never dropped again); Today's Columns under its
header; List over the rows (which close up); Row and the Strip over the row (the cells a little shorter); Full under the
name; the Ring under the ring (a little smaller); the Sky between sunrise's and sunset's times. With both switches off
every widget is drawn exactly as before (the 0.27 tests of sizes and places, `WidgetScaleTest`, are unchanged and pass).

The dates are never shown under 11 dp as the widget is shown (`readable`). At a widget's smallest sizes there may be no
room for both: then the Hijri date alone is shown and the editor says so under the switches ("No room for both dates at
this size. Make the widget larger, or turn one off."). The test found this only in the Compact and Banner layouts made
much smaller than their own size (114×55 and 233×55 dp), and Compact in Arabic at 176×84 before a last change (the two
dates closer together and a little smaller before one is given up): see "Not checked".

### The editor offers only what changes the widget (`WidgetOffer.kt`, `WidgetConfigActivity.kt`)

- `WidgetControl`: every choice of the editor. `WidgetOffers.parts(kind, layout)`: the parts each layout draws.
  `WidgetOffers.offer(...)`: `Yes` (shown, works), `Needs(why)` (shown faint and still, with a short line saying what it
  waits for: "Turn on Countdown", "Only when the main number is the countdown", "Turn on Icon under Show", "Turn on The
  next prayers", "Turn on Prayer name", "Turn on Adhan time", "Shown on the icon when Icons is One colour"), or `No`
  (not shown). A short footer under the Show section: "Only what this layout shows is listed here. Other layouts show
  more." Choosing another layout in the chips at the top changes the list.
- What it needs to know of the widget as drawn (`WidgetFacts`, worked out only for the editor and the tests, never for
  the home screen): its language's direction (Row order only in Arabic), its clock (AM/PM only in 12 hours), the
  lowest opacity it honours (the slider starts there), the text sizes it honours (found by composing the widget at them:
  the slider covers only the sizes that change it), whether its dates found room, where an accent can show.
- Jumu'ah says "On Fridays"; "After the Adhan" says "For the 30 minutes after each Adhan" (both work only then, and are
  tested then).
- Icons: Colourful | One colour (the 0.24 "Off" chip did the same as the Show section's Icon switch, which made that
  switch do nothing while "Off" was chosen; a widget saved with "Off" shows the Icon switch off).
- Prayers shown: With Shuruq | The five prayers ("Shuruq where there is room" drew as "With Shuruq").
- The defaults for new widgets (Settings → Widgets, layout Automatic) offer what any of the kind's layouts would show.
- New strings, in English and Arabic: `w032_*` at the end of both `strings.xml`.

### Choices that now work where they did not

- The Sky's arc is drawn in the accent chosen (always gold before, on dark and sky backgrounds); its sunrise and sunset
  signs follow the Icon switch (before: the sign stayed and the time was drawn over it).
- The Ring's prayer name no longer changes colour with the lists' Highlight (the Ring has no list); it is drawn as with
  the default highlight, as before.
- Alignment is offered wherever it works (Next, Today and Sky Compact and Square, Next Tall, the Date's Square).

### Other widget bugs found and fixed (`Widgets.kt`)

- **A Hijri date widget over the live sky kept the sky of its last update all day.** The Date widget is updated only at
  midnight (it has no countdown), so its default sky (the sky of the moment) stayed midnight's night sky through the day;
  one dark or light "as the phone is", or in the wallpaper's colours, changed only at midnight. Now a widget whose
  background follows the time or the phone is redrawn every quarter of an hour (a non-waking alarm, as the others).
- **The editor asked for a full update of every widget at each change**, a slider dozens of times a second, each waiting
  for the one before. Now at most one waits; it reads the options as they are when it starts (`refreshAsync`).

## 3. The test (`app/src/test/java/com/noor/app/WidgetEveryOptionTest.kt`)

For every kind, every layout it has, in English and Arabic, every choice of the editor: the widget is built with the
choice changed, its RemoteViews applied and drawn as a home screen draws them (the seconds wheel hidden, since it turns
with the test's own clock; whether it is shown is counted), and compared with the picture before. Offered (`Yes`): the
picture must change (every background, both ends of the text size slider, the lowest opacity; a text colour may instead
give way to a legible one, which the editor says beside it, or be the colour already drawn). Not offered or waiting: the
picture must not change. The choices that wait for another are also tried with that other choice made (no countdown,
the Adhan time as the large number, the countdown in words, no signs, signs in one colour, no bar, no next prayers, no
name, no Adhan time, dark and light backgrounds for the accent, ...). Moments: Friday 27 November 2026 in Dubai at 11:00
(Jumu'ah, past prayers), 12 minutes after its Adhan ("After the Adhan"), 22:00 and 04:30 (Shuruq and Jumu'ah among the
prayers after the one counted). AM/PM again with a 24-hour clock (not offered, changes nothing). The tap: each choice
opens Minhad at its place. Other sizes: each layout at the smallest size it reads at and 1.5 times its own: the dates,
the text size, the countdown and the name; each date alone always finds room, both only where the editor says so, never
under 11 dp. The home screen: a placed widget of each kind with its options saved as the editor saves them, updated as
the editor asks: it shows the dates, and its picture is the editor's preview. About 7 600 widgets drawn; report in
`app/build/widgets032/report.txt`.

## 4. Before and after on an emulator (the owner's PC, real GPU)

Android 14 emulator `h-widgets` (x86_64, host GPU), the widget host (`tools/widgethost`, a launcher stand-in: Android's
own RemoteViews inflation in a restricted context), driven by a new script `tools/widgethost/options.sh` with the pages
in `tools/widgethost/options_pages.txt`: each layout of each kind at its own size, as it is and with the dates on, the
smallest sizes, and a few other choices, in English and in Arabic (Western digits), Friday 27 November 2026 11:00 in
Dubai. "Before" is a debug build of `main` (0.31.0's widget code, unchanged); "after" this branch.

- `build/widgets032-emu/before_en`, `before_ar`: with the Hijri and Gregorian switches on, every widget the same as with
  them off; the Sky's arc gold with Teal chosen; the Sky with Icon off drawing the times over the signs.
- `build/widgets032-emu/after_en`, `after_ar`: the dates on every layout; the arc in Teal; the signs gone with Icon off.

(These folders are git-ignored; the script makes them again.) Found on the way: the debug app's `WIDGET_OPTIONS` hook
needs its options quoted for the device's shell (`--es options "'bg=DARK;hi=true'"`): unquoted, the device's shell cut
the command at the first `;` and nothing was saved. `options.sh` quotes them, and so (since the finishing pass) do the comment
in `TestHookReceiver` and the `on_bound` description in `widgets.yml`.

## 5. Tests run

The helper on the owner's PC paused (the PC was turned off) before its tests were all run: its commit 611de46 is
marked WIP. A second helper finished the branch in a cloud session (29 November 2026; 4 cores, no emulator, no phone):
it checked that the work was complete (no part left half-done) and that the app and its tests compile, then ran, one
class at a time through the shared Gradle lock (`:app:testDebugUnitTest --tests ...`, Robolectric, software renders):

| Test class | Methods | Result |
|---|---|---|
| `WidgetEveryOptionTest` | 1 | passed: 7 618 widgets drawn, 0 problems (`app/build/widgets032/report.txt`) |
| `WidgetGalleryTest` | 1 | passed |
| `WidgetScaleTest` | 1 | passed |
| `WidgetsTest` | 1 | passed |
| `WidgetsChangeTest` | 1 | passed |
| `WidgetOptionsTest` | 7 | passed |
| `WidgetPreviewDrawTest` | 1 | passed |
| `WidgetSettingsDesignTest` | 1 | passed |

These are all the test classes that touch the widgets. The whole `:app:testDebugUnitTest` suite was not run on this
branch (the lead runs it after merging).

Looked at (software renders, Read as pictures): the widgets with both dates on (`app/build/widgets/opt_*_dates.png`:
Next prayer Wide, Today's Columns and List, the Strip, the Ring, the Sky's arc): the dates are drawn, nothing overlaps
or is cut. The editor (`app/build/widgets/settings_*.png`): its renders were 1 700 dp tall and stopped before the Show
section; `WidgetSettingsDesignTest` now draws the page 2 800 dp tall (the whole page) and adds one page, Next prayer in
the Wide layout with both dates on (`settings_next_dates_en/ar.png`): the preview shows "Dubai · 24 Jum I · 4 Nov"
(Arabic: "دبي · 24 جمادى الأولى · 4 نوفمبر"), the two switches are on, the Show section lists only what Wide draws, the
footer under it reads in both languages.

Also fixed: the comment in `TestHookReceiver` and the `on_bound` description in `widgets.yml` now show the options
quoted twice (`--es options "'bg=DARK;hi=true'"`), as `options.sh` does.

## 6. Not checked

- Nothing on the owner's phone or any real phone: Samsung's One UI launcher (its cell sizes, its shorter 4×1), the
  editor on the phone.
- At a widget's very smallest sizes (Compact at 116×56 dp) the dates take 11 dp and the countdown is made smaller to
  make room: the countdown is then about as large as the dates. It reads, but it is not the design's proportion.
- Both dates in Arabic in a Compact widget at its own size: after the last change (closer together, smaller to 11 dp)
  the unit test passed; the emulator's Arabic pictures were taken before it.
- The quarter-hourly update for widgets whose background follows the time: unit-level only (`Widgets.nextChange`), not
  watched through a day on a device.
- The emulator's launcher is the widget host, not a home screen; pictures with a light system theme and a neutral grey
  background only.
