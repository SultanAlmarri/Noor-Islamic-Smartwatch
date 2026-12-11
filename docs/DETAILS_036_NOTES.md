# Weather detail pages, 0.36 round 13 (branch `plan/036-details`)

The owner, 9 December 2026: every weather card should open, and every page it opens should look world-class,
"especially the moon one". This round redraws the detail pages. It adds a Moon page, a Clouds page and a Sea page,
and makes every card on the weather page open one of them. Nothing on the home screen changes, and prayer times are
never touched by the weather.

## What each page shows

Every page shares one frame:

- the card's sign and title, with a close button;
- a strip of days (today ringed in gold, the chosen day filled);
- the day's own figure in large light numerals (or the value under the finger while the chart is held);
- one chart, then the daily summary in plain sentences, a comparison with the day before, the day's figures, the
  coming days, and an "About" note on what the figure means.

Switching days cross-fades the page.

**The chart** (`DetailChart.kt`) is one design for every page:

- a y-axis with round ticks, and hour labels at 6, 12 and 18;
- night shaded;
- the prayers as thin dashed gold lines, named above the chart, and Shuruq as a faint line named in pale cream (since
  10 December 2026: all six, in up to three rows chosen so no two names overlap, `staggerNames`; they stay while a
  finger reads the chart);
- the hours already past dimmed, and now as a white line with a dot;
- a finger on the chart reads the time and value: the time in a cream pill under its line (in the hours' place), the
  value in the page's large number, whose words say "Earlier · 9:00 AM", "Now" or "Forecast · 9:00 PM" (the Sun's
  and the Moon's heights, worked out rather than forecast, say only the time).

Lines are smoothed with a monotone cubic, so the smoothing never invents a peak. The static drawing is cached for its
size, and the finger's marks are drawn on a separate layer, so dragging redraws only the marks (no allocation per
frame).

| Page | What it shows |
|---|---|
| Conditions (TEMP, opened by a day row or the hourly card) | Temperature with weather signs every three hours; high and low; "warmest around"; feels-like against the air; comparison with the day before |
| UV, Wind, Feels like, Humidity, Rain, Sunshine, Visibility, Pressure, Air | As before, on the new frame, each with a sentence summary and an About note |
| Wind (11 December 2026) | The compass redrawn (`WindCompass.kt`): ticks every 5°, numbers every 30°, the four points lettered in the language, never mirrored; **the arrow shows the way the wind blows: it comes from the feathered end** (an arrow in flight downwind, as Apple Weather; the degrees are the meteorological "from" direction, a left-to-right isolate in Arabic); the bearing and its point in the middle ("270°", "W"), "From the west · 270°" under it; speed, gusts and the day's strongest gust in the units chosen. It follows a finger on the chart and other days (midday), turns the shorter way on a spring, sways a little when gusty. The weather page's tile uses the same compass |
| **Clouds** (new) | Cover as seen, hour by hour; **the sky's layers** (high, middle, low) as a cross-section through the day; a sentence ("Clear skies until 3 PM, then some cloud." and, when so, that it is thin high cloud); the sky at each of the five prayers; average, clearest daylight hour, sunshine; About note |
| Sun | Height of the Sun through the day; sunrise, sunset, daylight, longer or shorter than the day before |
| **Moon** (new, replaces the plain card's lack of a page) | The Moon large, lit and tilted as seen from the place; phase name, % lit, waxing or waning, Hijri date; moonrise, moonset, illumination, age, next full and next new moon with "in N days"; its height through the day with rise and set marked; the four coming phases; a month calendar of phases (a day opens that day; previous and next month); distance on a scale from closest to farthest, with the next perigee and apogee, and a note when it is within two days of either; "Find the Moon" (opens the Moon page's compass); About note |
| **Sea** (new page) | Water temperature; wave height on the sea's own scale (calm, slight, moderate, rough) with a swell drawing; water against the air in a sentence and two bars; About note. The forecast gives the sea now only, so there is no chart |

### Which cards open what

- Every tile in the grid opens its page, as before.
- **New:** the hourly card's line opens the page of the layer it shows (temperature → Conditions, rain, wind, air).
- **New:** the Sea card opens Sea.
- **New:** the Clouds card (new) opens Clouds.
- **Changed:** the Moon card now opens the weather's Moon page. The Moon page's compass is reached from "Find the
  Moon" there.
- Each day row opens that day's Conditions, as before.

## The Moon's figures

Every figure comes from Minhad's own ephemeris: `Moon` (Meeus ch. 47, already tested against JPL), plus the new
`MoonOrbit`.

- `MoonOrbit.distanceKm` is the Earth-centre to Moon-centre distance.
- `MoonOrbit.next` and `MoonOrbit.previous` find perigee and apogee. They step the distance every three hours, then
  refine the turn by golden-section search to five seconds.
- `MoonOrbit.highest` finds the day's highest point. It samples every 20 minutes, then refines by ternary search.

`MoonOrbitTest` checks these against outside figures:

- **Meeus's worked example 50.a:** apogee on 7 October 1988 at 20:29 TT, 405 968 km away. Ours is 2 minutes later and
  405 978 km.
- **timeanddate.com's 2026 table:** all 14 perigees and 13 apogees (times and distances). The worst difference is
  0.11 hours and 5 km. The test allows 3 hours (4 for perigees) and 60 km.
- **The 2026 eclipses:** the new and full moons fall on their dates.
- **The highest point of a day in Dubai** is a true maximum, on the meridian. It is usually due south, but due north
  on 22 December 2026: 2025–26 is a major lunar standstill, so the Moon reaches about +28.5° declination, north of
  Dubai's zenith.

The page shows the distance from Earth's centre, so it agrees with the perigee and apogee it names.

The southern hemisphere is handled two ways:

- **The large picture** turns the Moon by its bright limb's angle as seen from the place.
- **The calendar's signs** light the right side when the Moon is waxing in the north or waning in the south, and the
  left side otherwise.

**Refused by the owner, and not built:** any crescent sighting or visibility forecast, anything about Ramadan or Eid
weather, the last third of the night, and Makkah or Madinah specials. The page shows the Hijri date (with the user's
own adjustment) and nothing about sighting.

## Principles taken from the best apps (and what we did differently)

- **Apple Weather.**
  - Taken: every tile opens one consistent page, with a day picker, a chart you can scrub, a written daily summary, a
    comparison, and an "About" section.
  - Taken for the Moon (iOS 17): a big Moon, illumination, rise and set, next full moon, distance, a month calendar,
    and About notes. Their About note says illumination ignores cloud; ours says so too.
  - Different: we add the Moon's height through the day as a chart (like the Sun's), the four coming phases, the next
    new moon, perigee and apogee, and the Hijri date. The page is tied to the user's place, so the picture is tilted
    as the Moon stands in their sky.
- **meteoblue.**
  - Taken: the sky as a cross-section (cloud against height and time) with night shaded and now marked; low, middle
    and high cloud shown apart and **never added up**; the warning that ground-level cloud may be fog (in our About
    note).
  - Different: three soft bands in Minhad's glass instead of a grey grid, with the prayers marked on it, and the sky
    at each prayer as its own row.
- **Apple WeatherKit's cloud bands** (low to 1.8 km, middle to 6.3 km, high above). These are the bands we name. Our
  data (Open-Meteo's low, mid and high cover) uses the same idea.
- **Samsung Weather.**
  - Taken: one plain sentence on each card and page.
  - Different: our sentences are worked out from the day's own figures, in English and in natural Arabic, never a
    canned label.
- **Google Pixel Weather.**
  - Taken: tapping a card opens a plain-language explanation of the figure.
  - Different: ours sits at the foot of a full page, under the data.
- **CARROT Weather.**
  - Taken: nothing visual. CARROT's cloud cover is a map layer, and Minhad already has its own map.
  - Its Moon-phase notifications were not copied either: notifications are outside this round.
- **Windy.**
  - Taken: the wave height is the total sea (wind waves and swell together), and we name it plainly as "waves".
  - Different: no swell or period figures (the forecast Minhad already fetches gives only the height).

No artwork, icons or text were copied from any app. Every sign, picture and sentence is Minhad's own.

## Proof

Each row cites only pages that were opened: those listed in
`ProjectMinhad\reports\Top weather apps evidence.md` (opened on 9 Dec 2026 during that research), plus two opened
for this round on the same day (timeanddate.com's Moon distance table and Windy's wave thread).

| Feature on our page | App(s) | Source URL | Short quote or description | What we took / what we did differently |
|---|---|---|---|---|
| Every card opens a page specific to it | Apple Weather | https://support.apple.com/guide/iphone/check-the-weather-iph1ac0b35f/18.0/ios/18.0 | "Tap a weather detail for more features and information specific to that detail." (Apple) | Took: every card opens. Different: also the hourly line, the Sea, Clouds and Moon cards and each day row |
| Chart + written daily summary on each page | Apple Weather (iOS 16) | https://www.macrumors.com/guide/ios-16-weather/ | Each module gained a chart and a written daily summary | Took the pairing. Our sentences are built from the day's figures, in both languages |
| Read a value under the finger; choose a day | Apple Weather (Mac) | https://support.apple.com/guide/weather-mac/apdw93f0ea3e/mac | Interactive charts: hover to read values, click a date to see that day | Took: drag to read, day strip. Different: prayers marked on every chart, the hours past dimmed |
| Comparison with the day before | Apple Weather (Mac) | https://support.apple.com/guide/weather-mac/apdw93f0ea3e/mac | The details include a comparison with yesterday | Took. Two bars and a one-line verdict ("Warmer than the day before") |
| One plain sentence per card | Samsung Weather | https://sammyguru.com/samsung-weather-app-visual-tweak/ | "This makes it easier to understand conditions at a glance." (SammyGuru) | Took the idea. Our words, not theirs |
| Plain-language explanation of each figure | Google Pixel Weather | https://9to5google.com/2024/09/06/pixel-weather-accomplished | "I like how you can tap on each card for more information" (9to5Google) | Took: an About note on every page |
| Show a figure only when it matters | Apple Weather (iOS 18) | https://9to5mac.com/2024/07/03/apples-weather-app-gets-two-new-features-in-ios-18 | "will only appear when it's relevant" (9to5Mac) | Took for the Moon's perigee/apogee note and the thin-high-cloud sentence, which appear only when true |
| Moon page: big Moon, illumination, rise/set, next full moon, distance, calendar, About | Apple Weather (iOS 17) | https://www.macstories.net/reviews/the-weather-app-adds-more-detailed-data-in-ios-17-ipados-17-and-macos-sonoma/ | Moon detail with distance, a time dial, a month calendar marking new and full moon, About notes | Took the contents. Different: the Moon's own height chart, four coming phases, next new moon, perigee/apogee dates, Hijri date, a picture tilted for the user's sky; no copied artwork |
| Moon module exists since iOS 17 | Apple Weather | https://www.macrumors.com/guide/ios-17-weather-app/ | "a moon module that shows the current status of the moon" (MacRumors) | Date checked: iOS 17, not 18 |
| Draggable timeline on the Moon page | Apple Weather (Mac) | https://support.apple.com/guide/weather-mac/apdw93f0ea3e/mac | Clicking the Moon detail opens an interactive timeline you drag | Took: drag the Moon's height chart to read its height at any time of the day |
| Illumination ignores cloud (About note) | Apple Weather | https://www.macstories.net/reviews/the-weather-app-adds-more-detailed-data-in-ios-17-ipados-17-and-macos-sonoma/ | About Illumination notes that clouds and moonrise do not change it (per the evidence report's viewed screenshot) | Took the honesty. Our own wording |
| Compact Moon card that opens a rich page | Samsung Weather | https://sammyguru.com/samsung-weather-app-visual-tweak/ | The April 2026 update made the moon-phase card more compact | Kept our card as it is. It now opens the full page |
| Distance between perigee and apogee | timeanddate.com | https://www.timeanddate.com/astronomy/moon/distance.html | "Minumum (perigee) and maximum (apogee) distances from the Moon to the Earth." (timeanddate) | Not an app design: used as the **test reference** for `MoonOrbit` (all 27 rows of 2026). Our page draws the distance on a scale between the two |
| Clouds: sky cross-section, height against time, now line | meteoblue | https://content.meteoblue.com/en/private-customers/website-help/forecast/meteograms/7-days/ | Cloud plotted against altitude and time; a dashed line marks now | Took the idea. Drawn as three soft glass bands (high, middle, low) with night shaded and prayers marked |
| Clouds: ground-level cloud may be fog | meteoblue | https://content.meteoblue.com/en/private-customers/website-help/forecast/meteograms/7-days/ | "it can either mean low clouds or fog" (meteoblue) | Took into the About note |
| Clouds: layers are never added up | meteoblue | https://content.meteoblue.com/en/research-education/specifications/weather-variables/clouds/ | "can not be derived from the cloud cover of individual layers" (meteoblue) | Took. Total cover is its own figure; the card's note says the layers overlap |
| Clouds: day and night shaded on the meteogram | meteoblue | https://content.meteoblue.com/en/private-customers/website-help/forecast/meteograms/all-in-one/ | Daylight and night shaded differently; a cloud panel by height | Took night shading on every chart and on the cross-section |
| Clouds: the three heights named | Apple WeatherKit | https://developer.apple.com/documentation/weatherkit/cloudcoverbyaltitude.md | "Contains the percentage of sky covered by low, medium and high altitude cloud." (Apple Developer) | Took the three bands and their meaning (About note). Data is Open-Meteo's, already fetched |
| Clouds: layer heights | Windy | https://community.windy.com/topic/36010/clouds-layer-base | Staff give low 0–2000 m, medium 2000–6500 m, high above 6500 m | Confirms the bands. No cloud base shown (not in our data) |
| Clouds: layers beside the times that matter | Clear Outside | https://clearoutside.com/page/app/ | "Reliable weather forecasts for astronomers with an emphasis on cloud cover." (Clear Outside) | Took the pairing for prayers: the sky at each prayer |
| Clouds: sunshine against day length | meteoblue Pictocast | https://content.meteoblue.com/en/private-customers/website-help/7-day-weather/pictocast/ | "Amount of sunshine hours compared to the total day length." (meteoblue) | Took into the Sunshine page's summary ("X of bright sunshine out of Y of daylight") |
| Cloud as a map only | CARROT Weather | https://support.meetcarrot.com/weather | Cloud cover is a map layer for members | Not taken: our clouds get a page of their own |
| Sea: waves are the total sea | Windy | https://community.windy.com/topic/10066/difference-between-wave-and-swell | "Waves layer corresponds to what we call the sea state or total sea" (idefix37, Windy moderator) | Took the plain naming: "Waves". No swell or period (not in our data) |

## Tested, and not tested

- `MoonOrbitTest` (core) checks the Moon's figures against Meeus, timeanddate.com and the 2026 eclipses.
- `WeatherDetailsDesignTest` renders every page in English and Arabic to `app/build/design/details` (43 pictures).
  The set includes the conditions with a finger on the chart, other days, the Moon on three dates, the Moon seen from
  Sydney, and the weather cards. It fails if any page shows text in the other language, or if any card cannot be
  tapped.
- `NumeralsInStringsTest` passes: no Arabic string carries a digit.
- `PagesDesignTest`, `ScreenshotTest` and `ForecastTest` were run. Each has **one failure that this round did not
  cause**:
  - the two screen tests fail on the Privacy page's Arabic text, which names Open-Meteo's web addresses;
  - ForecastTest fails `theSunsDayIsItsOwnWhateverTheClock` (the Sun page's day spacing on a clock 12 hours off).

  The same three tests were run on this branch's base commit (`1c46a2e6`) in a temporary checkout. They fail the
  same way, with the same messages; the screen tests flag the same texts. They are left for whoever owns those parts.
- These are **software renders** (Robolectric), not a phone. Nothing in this round has been run on a phone.

## 10 December 2026: empty space, the prayers' names, past hours (branch `fix/wxdet-1210`)

The owner's words: "there's so much empty space"; "shuruq is not there, and when I scroll through the day ... the
names just disappear"; "I look at time which has already passed ... it still says forecast. But that already
happened."

- **Space.** Measured on an emulator (1080 x 2400, 2.625 px a dp) with the app's own pages: the sheet was always 92% of
  the screen, so a short page (the Sea: 84 dp of nothing at its foot) ended in an empty band; the large number's three
  lines took about 115 dp, some 20 dp of it the font's own room above and under the digits. Now the sheet is as tall as
  its page (at most 92%), the number is cut to its digits (`digitsOnly`), and the pages use the weather page's own
  measures, which were taken from the owner's Samsung recordings (`reports/rec-1210b/measurements.txt`: 10 dp side
  margin, 10 dp between cards, 22 dp text inset): `CardMargin`, `CardGap`, and `DetailCard` (CardInset across, 16 dp
  above and below).
- **Names.** They were drawn only while no finger was on the chart (`if (sel == null)` in `DayChart`): the moment's
  time took their place. Shuruq was filtered out (`isPrayer`). Now all six are drawn always, staggered; the clouds'
  layers carry the same names (`PrayerNames`). The times are `WeatherReading.prayers`, the app's own, never moved by
  the weather.
- **Past hours.** The weather hero's scrub pill said "Today 5:31 AM · Forecast" for a morning already gone, and a
  detail page's number under a finger gave only the time. A moment gone now says earlier (`wx_scrub_past`,
  `wx_at_earlier`): Open-Meteo's past hours are its model's values for those hours, not measurements, so the words claim
  neither forecast nor observation. Now is "Now"; a moment to come keeps "Forecast" (`wx_at_forecast`).
- Apple's own words on these pages, read on 10 December 2026: "Move your pointer over a chart to see data for specific
  times" (https://support.apple.com/guide/weather-mac/apdw93f0ea3e/mac); MacRumors on iOS 17's details: they "offer a
  'daily summary' instead of a forecast" (https://www.macrumors.com/guide/ios-17-weather-app/).
- Tests: `PrayerMarksTest` (the rows never overlap, every name placed, a moment gone is never a forecast) and
  `WeatherDetailsDesignTest` (with a finger on the chart, all six names are on it and the moment is "Earlier", in both
  languages). Seen on an emulator (not a phone) in Arabic and English: the pictures before the change with Open-Meteo's
  Dubai answer kept in the tests (`forecast_blend.json`) moved by a day, as Open-Meteo refused this PC's requests that
  afternoon (its daily limit); the pictures after it with Open-Meteo's live answer, fetched at 5:53 PM Dubai time once
  the limit was lifted: `reports/wxdet-1210/`.
