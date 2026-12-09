# Minhad's weather app: the design (0.36)

The owner's idea and decisions are in `036_WEATHER_APP.md`; the data sources in `docs/research/036_WEATHER_SOURCES.md`.
This file says what the weather app looks like and does, piece by piece, so it can be built exactly. Its pictures come
from the prototype in `tools/weather/proto` (see "The prototype" below): a web page drawn over Minhad's own sky
pictures, with Dubai's real forecast of 9 December 2026. **These are design pictures, not the app**: nothing here has run
on a phone yet.

Status: written 9 December 2026, for the owner's judgement. No app code is written until he approves the pictures.

## The idea in one paragraph

Every weather app tells the day by the clock. Minhad tells it by the prayers: what the sky will be at Fajr, Dhuhr,
Asr, Maghrib and Isha comes first, and the hours run with the prayers and the Sun's rising and setting standing between
them. Behind every page is Minhad's own real sky, showing the real weather of the moment (the same renderer as the
home screen). The rest is what the best apps have, made calmer and more honest: one sentence that says what matters
today, the next 36 hours, 15 days with how sure the forecast is, air and dust, and a set of tiles. Nothing is invented:
where the data are thin, the page says so.

## How it is reached

1. **Settings → Real weather** (next to Real sky and Real seasons). One switch, one line under it ("The sky shows the
   real weather, and the degrees on the home screen open Minhad's weather."), and a button "Open the weather".
   Off: nothing anywhere changes, no data is fetched.
2. **On the home screen: the degrees, and nothing else.** A circle in the top corner that is empty today, mirroring
   the du'a circle: top-left in English, top-right in Arabic (pictures `home_night_en`, `home_ar`). Same size (72 px
   in the render, 27.5 dp), same glass, same border as the du'a circle; the number in Plex Medium. Three digits or a
   minus sign widen it into a pill instead of shrinking the text. Tapping it opens the weather app.
   - It shows the temperature now at the prayer location, in °C or °F (Settings → Real weather → Units).
   - While the user drags the sky to another time, the circle shows that hour's forecast temperature, so the degrees
     always belong to the sky on screen. It returns to now with the sky.
   - No data yet, or data older than 3 hours: the circle is not shown (never a stale or made-up number).
   - TalkBack reads "31 degrees. Opens the weather".
3. The moon menu on the home screen is not touched (owner's rule): it still opens only by tapping the Moon.

## The page, top to bottom

The page is one scroll over the fixed sky. Pictures: `a_top`, `a_days`, `a_tiles`, `a_end` (10:00, partly cloudy),
`b_top` (15:36, mostly cloudy), `c_scrub` (dragging to 5:27 PM), `d_top` (21:00, night), `ar_top`, `ar_tiles` (Arabic).

### The sky behind the page

- Minhad's real sky for the prayer location at this moment: its scenery, the Sun or the Moon and stars where they
  are, and clouds chosen from the forecast's three cloud levels (high, middle, low), haze and dust from the air data,
  rain and fog when they come (the new cloud and rain pictures are baked on the PC: see the build order).
- It does not move with the page; the cards slide over it. Below the horizon the land fades into Minhad's night ink
  (#080C14), so the lower cards always sit on a dark ground and stay readable whatever the scenery.
- A soft darkening behind the hero text keeps white text at 4.5 : 1 or better on the brightest cloud (DESIGN.md rule).

### 1. The hero

- The place, with the location arrow when it is the prayer location found by GPS (a chosen place shows no arrow).
- The temperature now, very large and light (Plex Light, 112 sp).
- The sky in two words ("Partly cloudy"). **The words come from the cloud layers, not from the provider's weather
  code**: Open-Meteo's code said "clear" under 96 % high cloud in our test, so Minhad works it out itself (rain if
  ≥ 0.2 mm; else the cover = the largest of low, 0.9 × middle and 0.4 × high cloud; cloudy ≥ 85 %, mostly cloudy
  ≥ 55 %, hazy when dust ≥ 60 µg/m³ and the cover is under 30 %, partly cloudy ≥ 20 %, else sunny or clear).
- High and low of the day. **At night** (from Maghrib until Fajr) it gives what is still ahead instead: "L 22° tonight ·
  H 24° tomorrow" (picture `d_top`).
- While dragging (below): a gold pill "Today, 5:27 PM · Forecast" (or "Earlier: model estimate" for the past), so it
  is never mistaken for now.
- While dragging, a smaller line under the pill says "Let go to return to now".
- On scroll the hero shrinks into the top bar: "Dubai · 27° Partly cloudy" on frosted glass that also covers the
  status bar, with a soft fade at its lower edge so the cards slide under it.

### 2. The day told through the prayers (the heart of the app)

One card, two parts:
- **One sentence** that says what matters today, **generated on the phone from the data, never a fixed text**: the
  feel of the day and its peak by prayer ("peaking at 30° around Dhuhr"), the wind and when it turns (told by prayer:
  "after Asr"; a turn counts when the wind settles 80° or more away from where it blows now, for two hours running),
  dust if it rises, gusts if 40 km/h or more, rain if any, and how tomorrow differs. When the dust and the turn come at
  the same prayer the time is said once ("turns northwest after Asr and brings dust"). Late in the day it speaks of
  what is left ("Mostly cloudy for the rest of the day; 25° by Maghrib"); at night of the night ("Partly cloudy
  tonight, cooling to 22° by Fajr. The northwest wind keeps up overnight, gusting to 44 km/h"). Rules: at most three
  short sentences; only facts the data hold (an early draft said the wind eases after midnight when the data said it
  did not: every clause is now computed); no advice about worship (refused features below).
- **The five prayers**, each with its time, the sky at that minute (a sign) and the temperature. Under the prayers:
  the chance of rain when 20 % or more (blue), else the wind with its sign when 25 km/h or more. When one prayer
  needs this row, all five show it, so the row reads as one line.
  - The prayer whose time we are in carries a small "Now" under it (picture `b_top`: Asr).
  - The next prayer is framed in gold; prayers already past are dimmed (Fajr counts as past from sunrise).
  - **An hour after Isha the card turns to tomorrow** ("Tomorrow · Thu 10 Dec" above it, with a calendar sign; Fajr
    framed): at night nobody needs today's Dhuhr weather, they need tomorrow's Fajr (picture `d_top`).
  - The prayer times are Minhad's own, from the user's calculation settings: the same numbers as the home screen.

### 3. The next 36 hours

- One column an hour, with **the prayers and the Sun's rising and setting placed between the hours at their exact
  minute** (gold for prayers, white for the Sun). Each hour: the hour, the sky's sign, the temperature, the chance of
  rain when ≥ 20 %. The temperatures are joined by a smooth line in gold.
- Every column is the same width (56 dp). **When the Sun rises or sets within 15 minutes of a prayer, the two share
  one column**: the prayer's gold label, the Sun's sign on the line, and a small "Sunset 5:29" under it (Maghrib in
  Dubai comes three minutes after sunset: two columns would collide).
- The line's scale is never tighter than 8° from top to bottom, so a 2° day does not look like a cliff. The row for
  rain or the Sun's time appears only when a column on screen needs it; otherwise the card is shorter.
- The strip fades out at its trailing edge (the left edge in Arabic) to show it scrolls.
- It scrolls sideways. **Dragging it moves the whole page in time**: the sky behind changes to that hour (the same
  sky the home screen shows when dragged), the hero shows that hour, and a gold cursor stands at the exact minute.
  The cursor carries its time in a gold pill under the line ("5:27"); a Sun label under the cursor gives way to it.
  Letting go springs back to now ("Let go to return to now"). Picture `c_scrub`.
- Arabic: the hours run right to left; the text stays upright.

### 4. 15 days

- Day, sign, low, a bar for the range, high. The bar sits on one scale for all 15 days and is coloured by
  temperature (cool blue to hot red), with a dot for now on today's bar.
- **How sure the forecast is, shown honestly**: the bar's lighter ends show how far the different forecast models
  disagree for that day (from the multi-model data). Narrow = sure; wide = unsure. The pale ends are the bar's own
  colour at 40 %, set off by a small gap, and a small legend in the card's header says what they mean ("Pale ends:
  where forecasts differ").
- Fridays say "Jumu'ah" under the day.
- The day's sign comes from the same cloud-layer rule over the daytime hours, so a day never contradicts its hours.
- Tapping a day opens it (a later page: its hours, its prayers, its tiles).

### 5. Air quality

- The index (US AQI, the scale most users know; the European index in Europe, as a choice), its band in words, a
  coloured bar with the value on it.
- One sentence, generated: the main pollutant and how the index is made ("Main pollutant: fine particles (PM2.5),
  averaged over 24 hours", since the US AQI for particles is a 24-hour average, which is why it can read 111 while
  the PM2.5 now is 25 µg/m³), where it is heading by Maghrib and by tomorrow's Fajr, and whether dust rises.
- A "Now" row: dust, PM2.5 and PM10 in µg/m³, the readings of this hour.
- Source: Copernicus CAMS through Open-Meteo: a model, not a station. The sources line says so.

### 6. The tiles (two columns)

Each tile: a small sign and a title in capitals, the value large, one line of meaning, **every line computed from
the data**. One card material for all: dark glass (10, 16, 28 at 52 %, blur 24), labels at 72 % white. The wind is
a full-width card; the other ten are tiles in pairs. All are in the pictures:

| Tile | What it shows | Its line |
|---|---|---|
| Feels like | The apparent temperature; "Actual 27°" under it | Why it differs (breeze, sun, humidity), or "Close to the actual temperature" |
| UV index | Number, band, bar | When to use sun protection, by the clock ("from 11 AM to 4 PM"), from the hours with UV 3 or more |
| Wind (full width, between the first pair and the rest) | The speed large; a compass beside it: the arrow points where the wind blows, N E S W inside the ring, **the Qibla's bearing as a gold diamond on the rim** | Where it comes from and when it turns ("From the south, turning northwest after Asr"), gusts now and the day's strongest with its hour, "◆ The Qibla from Dubai" |
| Humidity | Percent; the dew point under it | How it feels for the season |
| Clouds | High, middle and low cover as three bars | What is up there, in words ("Thin high and middle cloud; nothing low") |
| Visibility | km (mi in °F mode) | Why (dust haze, fog, clear) |
| Pressure | A gauge with the value, "Low" and "High" at its ends | Rising, falling or steady over the past 3 hours, with the change |
| Sun | The Sun's arc with where it is now; sunrise and sunset under it | Hours of sunshine in the day's daylight ("9 h 20 min of sunshine in 10 h 37 min of daylight") |
| Moon | The phase as it looks tonight, its name, the Hijri date in gold | The next full or new moon; **tapping opens the Moon section** |
| Sea | Sea temperature, waves (only near a coast; hidden inland) | Wave height in words |
| Rainfall | When rain is next expected, or "No rain / expected in the next 15 days" | mm in the last 24 hours |

### 7. The sources line (the foot of the page)

- A dot and one sentence on agreement: green "The forecasts agree for today", amber "The forecasts disagree today:
  expect changes", from the model spread.
- Where each number comes from, in words ("Forecast: ECMWF and other models through Open-Meteo. Air: Copernicus
  (CAMS). Sea: Open-Meteo Marine."), the time of the last update, and "Sources and credits ›" (every provider's
  licence and attribution, as their terms require). "Checked against Dubai airport" appears only when the page
  really shows an airport observation (rule 2): the prototype has none, so it does not say it.

### The Moon section (reached from the Moon tile)

"Everything about the Moon", as the owner asked, on its own page over the night sky: the phase drawn from Minhad's
astronomy, illumination, age in days, the Hijri day and month, moonrise and moonset, where it stands now (azimuth and
height, on a small compass with the Qibla), distance, the next new, first quarter, full and last quarter with dates,
and the month's phases as a strip. All from Minhad's own engine, offline. (Not yet in the pictures: next round.)

## The rules every piece keeps

1. **Never a number without a source.** If a value is missing, the tile is hidden, not filled with a guess.
2. **Forecast, model estimate and observation are never confused.** "Observed at Dubai airport" only for METAR
   readings; the past hours of a forecast are labelled as model estimates.
3. **Old data says it is old.** After 1 hour the update time turns amber; after 6 hours the page shows "Last updated
   …" in the hero instead of pretending to be live; the home degrees disappear after 3 hours.
4. **Country data only in its country** (owner's decision): official warnings, airport observations and national
   forecasts appear only where they exist, and say whose they are.
5. **The prayers are never moved or changed by the weather.** The weather app reads Minhad's prayer times; it never
   writes to them.
6. **No advice about worship.** It tells the weather at each prayer; it does not say when to leave, whether to pray
   at the masjid, or anything about the crescent.
7. **Signs before words** (0.35): every value has its sign; the words are short.

## Refused by the owner: never build

The crescent-sighting forecast; "leave for the masjid before the rain"; Ramadan Suhoor and Iftar weather; the
Eid-morning forecast; the last-third-of-the-night sky; special places for Makkah and Madinah.

## Language, units, access

- English and Arabic. Arabic mirrors the layout (the topbar, the cards, the hours run right to left); **the sky is
  never mirrored** (the Sun rises where it rises). Arabic-Indic or Western digits follow the app's setting (Western by
  default, as on the home screen).
- In Arabic every temperature is set left to right inside the sentence (Unicode isolates, U+2066 … U+2069), so the
  degree sign always follows the number ("30°", never "°30").
- °C or °F; km/h, m/s, mph or knots; mm or inches; hPa or inHg; km or mi. Defaults follow the country.
- Times in 12 or 24 hours following the app's setting.
- Large text: tiles grow taller rather than cutting text; the hours keep their widths and shrink their labels last.
- TalkBack: every card is read as one sentence ("Dhuhr, 12:13 PM, sunny, 29 degrees"); the hours can be stepped
  through hour by hour.
- Contrast: every text is checked at 4.5 : 1 against the brightest sky it can stand on.

## How it moves

- Opening from the home degrees: the circle grows into the page while the home sky stays where it is (it is the same
  sky), the cards rise in after it. 350 ms, no bounce.
- The sky behind changes only the way the home sky does (clouds glide; nothing appears at a stroke:
  `SkyDirectorTest.theCloudsNeverChangeAtAStroke` holds here too).
- Dragging the hours: the sky follows the finger frame by frame; letting go springs back in 400 ms.

## Compared with Apple Weather and Samsung Weather (what we do that they do not)

- The day told through the five prayers, with the hours showing the prayers at their exact minute.
- A real rendered sky of the user's own scenery, matching the forecast, that can be dragged through time.
- The forecast's certainty for every day (model spread), not one number pretending to be sure.
- The weather sign words worked out from the cloud layers, so "clear" never sits under a sky full of cloud.
- The Qibla on the wind compass; the Hijri date on the Moon tile; Jumu'ah on Fridays.
- Every source named on the page; old data says it is old.

What they have and Minhad cannot have free in the Gulf: rain radar and next-hour rain (no free source there; shown as
forecast and chance instead, and the page never pretends otherwise), and official UAE warnings (none are published
openly). Elsewhere (US, Canada, Germany, Europe) radar and warnings come from the national sources (see the sources
report).

## Still to design (next round of pictures)

- The Moon section; a day's page (tapping a day); the warnings banner (where a country publishes them);
  the radar/satellite map (where a free source exists); rain and fog states of the sky; loading, offline and
  "no data" states; Settings → Real weather; light text mode (the home screen's day look) if the owner wants it.
- The watch: the complication (the degrees and the sign) and the tile (now, and the next two prayers' weather).
- Found by the design review, missing against Apple and Samsung: **a page behind each tile** (the day's curve of
  that value: UV by hour, wind by hour, air by hour, …); **saved places** besides the prayer location (swipe between
  them); **normals** ("3° cooler than usual for December", from a free climate source); **weather-only
  notifications** the user turns on (strong wind, dust, rain within the day; never about worship); **home-screen
  widgets** with the degrees and the next prayer's weather.

## Round 3 (9 December 2026): the research-led redesign

The owner was not satisfied with round 2's pictures and asked for research on the world's best weather apps, with
Samsung Weather as a light inspiration ("better as well"). The research report is
`ProjectMinhad/reports/Best weather apps for Minhad.md` (notes in `research_notes/Best weather apps for Minhad/`).
What changed in the prototype, and what the phone must copy:

- **The material.** Cards were one fixed dark tint over a changing sky, which read as muddy. Each card is now tinted
  by the sky actually behind it (the app draws that sky, so it knows its colour): the colour under the card is
  sampled, brought down to a luminance of about 0.11 (0.055 over the land) so white text stays near 7 : 1, made a
  little richer, and laid as a top-to-bottom gradient; then a thick blur (30), a faint light layer at the top, grain
  at 7 %, a 1 dp lit edge brighter on top. Radius 28 for full-width cards, 24 for half tiles.
- **Type: four sizes.** Hero 104 (Plex Light, as the home screen), values 32, body 15–15.5, labels 14 Medium at
  72 % white, sentence case, no small caps (they do not exist in Arabic). Tabular figures everywhere.
- **Colour.** One fixed heat scale for temperature, built in OKLCH (5 °C blue … 22.5 °C neutral … 48 °C deep red);
  the same temperature is the same colour on every card. Gold (a pale champagne, `#F1E1B8`) means *now* and nothing
  else: the now line, the now dot, the next-prayer chip, the drag time.
- **Hero (Samsung's order).** The place in a glass pill, the temperature start-aligned with the sign on the other
  side, the sky in words, "H · L · Feels like", then Minhad's own line: a chip "Dhuhr in 2 h 13 min · 12:13 PM".
  After Maghrib the range reads "L tonight · H tomorrow".
- **A contextual card only when something is coming.** Here: the dust forecast (dust ≥ 60 µg/m³ within 12 hours),
  calm, sand-coloured, tagged "Forecast", never yellow/orange/red (those belong to official warnings). Air quality is
  named only when the dust makes it worse than now.
- **The prayer day card (the signature).** Five columns: name, time, a small window onto Minhad's own sky at that
  prayer (`sky/prayers/pr_*.jpg`, bench renders) with the sign standing in it, the temperature, and one measure
  chosen by what matters (rain ≥ 20 % → rain; dust ≥ 60 → dust; UV ≥ 3 → UV; else wind). Under them one continuous
  temperature curve whose x axis is stretched so each prayer stands under its column; behind it the likely range
  (5–95 % of ECMWF's 51-run ensemble, as offsets around the main forecast); the dust drawn as a band at the hours it
  is in the air; dotted prayer lines; the champagne now line. Footer: a reliability class (Meteoblue's five) and
  "Rain 10 % · Dry 90 %" from the ensemble, rounded to 10 %. An hour after Isha it rolls to tomorrow's prayers.
  Past prayers are dimmed.
- **Hourly (Samsung's card).** Hour, sign, temperature, rain only when some hour reaches 20 %; prayers stand between
  the hours at their minute as outlined capsules (sunset merged into Maghrib). Sky / Rain / Wind tabs.
- **15 days.** Samsung's rows (day and night signs, rain with a drop), Apple's range bar on one shared track,
  coloured by the heat scale, with faint ends showing how far the ensemble could go, and the now dot on today.
  Fridays carry "Jumu'ah" in English (Arabic already says الجمعة).
- **Details.** Value, its word, one plain sentence; labels in sentence case. The Moon tile gives the phase,
  illumination and Hijri date. The Qibla diamond on the wind compass is white (gold means now).
- **Living landscape.** In a dusty hour a low sand veil lies over the horizon and the first card's top edge takes
  a sand light; the screen's edges glow with the colour of this hour's horizon (One UI's edge glow, from our sky).
- **Collapsed header.** "27° · Dhuhr 12:13 PM" with a blur that fades out instead of ending at a line.

Pictures: `tools/weather/proto/out/r3_*.png` (git-ignored; made with `shoot.sh`). These are browser renders of a
prototype, not phone tests.

## The prototype

`tools/weather/proto`: `index.html`, `app.js` (builds the page from `data/`), `signs.js` (the weather signs, drawn on
a 32 × 32 grid), `sky/` (the four sky pictures, from the sky bench `tools/sky3d`: dunes, Dubai, 9 December, at 10:00,
15:36, 17:27 and 21:00, clouds chosen for the forecast), `data/` (Dubai's real forecast of 9 December 2026 from
Open-Meteo: forecast, air quality, marine, models; CC BY 4.0), `home.html` (the home screen with the degrees, over the
app's own Robolectric render copied into `home/`, which is git-ignored).

Run the bench server from the repository root (`python tools/sky3d/serve.py 8765`), then open
`http://127.0.0.1:8765/tools/weather/proto/index.html?scene=a` (query: `scene` a|b|c|d, `lang=ar`, `digits=arab`,
`scrub=1&now=10`, `scroll=<px>`). The JSON in `data/` is packed into `data/data.js` by `data/pack.py` (run it after
refetching), so the page is built at once, with no fetch, and the fonts are preloaded: a screenshot never catches it
half drawn. `bash tools/weather/proto/shoot.sh name 'query' …` renders phone-sized PNGs into `proto/out`
(git-ignored) with headless Chrome. The prayer times in the prototype are fixed samples for Dubai, not computed: the
app will use Minhad's own engine.

## Round 4 (9 December 2026): the scenery as a band, the order of the best apps, much less text

The owner's verdict on round 3: the sky filled the whole screen, there was far too much text, dust stood at the top,
fifteen days at once was too much, and the Qibla was a diamond. "Notice how the entire scenery is just near the top
of the screen, and then it ends, and then the information comes. This is what Minhad should do." The owner asked for the
best idea of each top app, fitted to Minhad, not a copy of Samsung's. Round 4 replaces round 3's page entirely.

What each app gave (from their store pictures and published screenshots):
- **Samsung (One UI 7/8)**: the scenery as a band in the top ~40% of the screen, the place, temperature, condition
  and high/low start-aligned in it; the band fades into a solid page colour taken from the scene; then the order:
  a one-line summary over the hours, a small card of one-line insights you swipe, the days starting with yesterday.
- **Apple**: restraint; the day's range bars on one shared scale with a dot for now.
- **Pixel and Clime**: an insight is one line, not a paragraph.
- **CARROT and Hello Weather**: the hourly temperature drawn as a line, coloured by heat.
- **Weawow and Today Weather**: one card for the Sun and Moon together.

What Minhad does in it (prototype: `tools/weather/proto`, opened on a stand-in home screen):
- **The band is the home screen's band** (400 dp): the same sky, so opening the weather keeps the sky where it is.
  Tapping the degrees: the prayers step down and fade, the "27°" grows into the big temperature (a soft spring),
  the place and condition rise in after it, the cards rise in one after another, and the page colour turns from
  the home's navy to the sky's. Back reverses it.
- **Drag the sky through the day** (Fajr to Isha): 53 renders of Minhad's own sky (`proto/sky/day`, every 20
  minutes from 4:30 to 21:50, from the bench; the app will draw them live) crossfade under the finger. The
  temperature, the condition, a "Today 5:27 PM · Forecast" pill, the prayer under the thumb, the page colour and the
  hourly row all follow. Let go and it glides back to now. A thin line on the dunes carries the five prayers.
- **The page colour** is the sky's own colour, weighted toward its colourful parts (the blue between the clouds,
  the sunset's orange), brought down to a depth white text reads on, with a quarter of Minhad's navy in it.
- **Order**: (1) one line for the day ("Partly cloudy, 30° around Dhuhr. Dust after Asr.") over the hours, with the
  prayers standing in the row as highlighted columns; (2) insights, one line each: dust, the sunset beside Maghrib,
  tomorrow; (3) yesterday, today and six more days, with "15-day forecast" opening the rest; (4) the Sun and the
  Moon; (5) details as a value and a word: air quality, UV, feels like, wind (with the Kaaba on the compass's rim
  at the Qibla's bearing, the app's own Kaaba icon), humidity, visibility, pressure, sea; (6) one line of sources.
- Dust moved from the top to an insight and a line in air quality.

Not decided yet: whether the ⋯ menu holds anything beyond language; the 48-hour view behind "48-hour forecast";
how the band looks when the real weather (rain, dust) is drawn into the sky by the app rather than these fixed
frames (they show one partly cloudy day).

## Round 5 (9 December 2026): checked against the apps' real screens

The owner asked for proof that the best apps were really studied. The earlier report was built from written reviews
only, and round 4's "what each app gave" was partly from memory. This round, the real screenshots of 16 apps were
opened on their official store pages and read one by one (Samsung Weather from SammyGuru's April 2026 phone
screenshots and SammyFans' gallery, as it is not in the Play Store). The pictures and notes are outside the repository
(store screenshots are not ours to publish): `ProjectMinhad/reports/Weather apps seen - proof.pdf`, made from
`ProjectMinhad/research_notes/Weather app screens/proof.html`.

Corrections to round 4:
- **Samsung's scenery does not end in a flat colour.** The scene is in the top ~40% on opening, and its sky carries
  on behind see-through glass cards; the land shows through them lower down; the place pill stays pinned.
- **Sun and Moon.** Samsung has a Sun card (a wave with the Sun on it, sunrise, sunset) and a separate Moon card (a
  real Moon picture, phase name, moonrise, moonset). Today Weather lists the next phases with dates.
- **The interactive scenery's model is YoWindow** (10M+ downloads, 4.8★): drag a marker along the hours, the whole
  scene goes to that hour, the readout shows that time, and the time *stays* until "← LIVE" is tapped.

What changes in Minhad:
- Detail tiles follow Samsung: small label with icon → one plain verdict ("Lower than yesterday", "The air is dry")
  → the big number → a small gauge.
- Below the band, the sky continues behind see-through cards.
- A Sun card and a Moon card (the Moon as drawn by Minhad, phase, % lit, Hijri date, moonrise, moonset, the next
  four phases); tapping the Moon card opens Minhad's Moon page.
- Drag the sky or the hourly row to any time; letting go keeps that time; a "Now" pill returns (was: glide back).
- Touch an hour or a prayer column for a small panel of that hour's details (Mercury).
- Kept, now with evidence: the prayers as columns in the hours (CARROT, Mercury and The Weather Channel put sunset in
  the row the same way); one sentence over the hours (Samsung, Google, The Weather Channel, Hello Weather); one-line
  insights (Samsung, Google, WetterOnline), with "Rain starting at …" added; yesterday first and shared-scale
  heat-coloured range bars with a now dot (Samsung, Apple, CARROT).
- Not taken: people and buildings in the scene (Minhad: nature only), AI-written summaries, news, pollen, radar (no
  free radar for the Gulf without a server: an honest gap).

## Built (9 December 2026, branch plan/036)

- Settings, Home screen: "Real weather" (off by default), °C/°F, "Open the weather". Off deletes the kept forecast.
- Home: the degrees, top start (the du'a sign's mirror), only with the switch on and a forecast covering now. A tap
  opens the weather on the home screen itself, over the same live sky: the prayer text and the Sun's path step back
  (`SkyHeader` `wxOpen`, `LivingSky` `pathFade`), the weather's words come in, and the cards take the place of the day's
  times (`ui/weather/WeatherPage.kt`). Back closes it.
- Dragging the sky with the weather open keeps the chosen moment (YoWindow): the words follow it, a pill says when it
  is and brings now back.
- Cards in round 5's order: the day's line over the hours with the prayers as their own columns (tap: that hour's
  details); insights (swiped); yesterday and seven days, fifteen on request, one heat scale; the Sun; the Moon
  (Minhad's own Moon picture, phase, lit, Hijri date, rise and set, where it is, the next four phases; opens the Moon
  page); tiles (air with the dust's coming, UV, feels like, wind with the Kaaba at the Qibla's bearing, humidity,
  visibility, pressure, sea); sources. In Arabic, everything that runs with time or a scale runs from the right; the
  wind's compass never mirrors.
- The real sky follows the real weather (`sky/Observed.kt`): the director chooses the baked sets by the real low,
  middle and high cloud hour by hour, thunder where the forecast has it, real rain, fog and dust. A newer forecast
  changes only the hours still to come. `ObservedSkyTest` locks that nothing changes at a stroke, even under a squall
  that comes within the hour. The Low graphics level draws no clouds at all, so there only the degrees and the page
  are real.

## Round 6 (9 December 2026): the order, from the apps' real screens

The owner asked for the order the top apps use, most useful first, and for me to check my own work rather than wait
to be corrected. Read again from the screenshots in the research folder (outside the repository: store pictures stay
out of it):

| App | Top to bottom |
|---|---|
| Samsung (One UI 8.5, real phone, SammyGuru and SammyFans) | hero → sentence + hours (+ rain amounts when wet) → swiped notes ("same as yesterday", "don't miss the sunset") → yesterday + days → air quality → pollen → UV, humidity → wind, dew point → pressure, visibility → Sun → Moon → map → videos |
| Apple Weather | hero → sentence + hours → 10 days → map and tiles |
| Google Pixel Weather | hero → warning (only when there is one) → brief → "Rain starting soon" (only when it is) → hours → 10 days → UV, sunrise, air quality, visibility, pressure, humidity, pollen |
| CARROT, Mercury, AccuWeather, The Weather Channel | hero → the next rain / an alert (only when it applies) → hours → days |

What 0.36's first build had wrong, and the change:
1. Rain or dust on its way was a swiped page under the hours, beside the sunset's time. Every app puts what is coming
   that matters above the hours, and only then. Now: its own card above the hours, only when there is rain or dust
   in the coming hours; the day's line then does not say it again.
2. The Sun and the Moon stood before the details. Samsung and Apple put them after. Now after.
3. "Feels like" had a large tile in the second row, though it is in the words over the sky (as in every app). Now the
   tiles: air quality and UV; wind (with the Qibla) and humidity; visibility and pressure; feels like and the sea.

## Round 7 (9 December 2026): each card against the best app's version of it

The owner asked for every card to be judged against how the best apps build that same card, by me, not by them.
Compared card by card with the screenshots in the research folder. What was short, and what it is now:

| Card | What fell short | Best version seen | Now |
|---|---|---|---|
| Top of the page | A large drawn sign sat on the real sky, as if the sky were not there | Apple, Google, Samsung: the sky is the picture; Google puts a small sign by the word | No large sign; a small one beside the condition |
| Rain or dust coming | A sentence only: when, but not how it builds | Google's "Rain starting soon" bars, CARROT, Mercury, AccuWeather's air bars | The sentence, then hour bars from now to the end of the spell (12 to 24 hours), coloured by strength, with times under them |
| Hours | Temperature only; a touch gave one run-on line | Apple's, TWC's, CARROT's, AccuWeather's switch; Today Weather's wind arrows; Mercury's hour grid | A switch: temperature, rain (bars, chance, mm), wind (an arrow the way it blows, speed, gusts), air (index bars). A touch opens a two-column grid: feels like, rain chance, wind and from where, gusts, humidity, UV, cloud, air |
| Days | A day could not be opened | Mercury, Apple | A touch opens the day: sunrise, sunset, highest UV, strongest wind, rain chance and amount |
| Air quality | A small tile with a word | AccuWeather: index, what to do, the next 24 hours as coloured bars | A full-width card: index, word, advice, when the dust rises, 24 coloured hour bars. In the Gulf this matters most after the hours and days |
| UV | "Low" now, even on a morning the sun will be strong | Samsung: "Low for the rest of the day" | When it is strong today, from when to when ("Moderate, 11:00 AM – 4:00 PM"); "Low for the rest of the day" when it will not be |
| Wind | A number and a small compass | Samsung: the speed inside the compass, words for it | Beaufort words ("Gentle breeze"), from where and the gusts, the speed in the middle of a larger compass, the Kaaba on its rim |
| Humidity | A number | Samsung, Google: what it means, the dew point | "Dry / Comfortable / Humid / Muggy" by the dew point, the dew point under it |
| Feels like | "Cooler" or "warmer" with no reason | Apple: "Wind is making it feel cooler" | Says why: the wind, or the humidity |
| Visibility | Never said why it was low | | "Dust is lowering it" when the dust is high |
| Pressure | A number and a word | Samsung's and Google's dials | A dial with the value in it, the trend in words and as an arrow |
| Sun | Rise and set only | Samsung, Apple | Rise, set and the length of the day between them |

Still short, honestly: the visibility and sea tiles leave empty space (Samsung's do too); the hours' rain view shows
0% bars on a dry day, which says little but is true; there is no rain map (none is free and serverless worldwide).
The Gulf backtest (`docs/research/036_ACCURACY_GULF.md`) shows the default model choice is not the most accurate at
Dubai International: choosing models and correcting them from airport reports is the next step, not yet done.

## Round 8 (9 December 2026): the owner's verdict, and an honest critique

The owner, on the web copy and the emulator screens: "this does not look like a world-class app ... A lot of data that
I want is missing. There's absolutely no map ... Criticize yourself, look at the visuals, look at the features, look
at the data, look at what we're missing, and fix everything."

### What is wrong (Claude's own critique, from the 9 December screens)

Visuals
- Every card is the same flat, translucent steel blue. Nothing has more weight than anything else, and the page looks
  like a template. Below the scenery the live sky is gone: a plain blue gradient, the same at dawn, noon and dusk.
- The hero's 92 sp light numerals sit on bright cloud: the condition and the high/low beside them can barely be read.
- The tiles are uneven: the values sit at the foot with large empty holes above (UV "1", Visibility "28 km"), the sea
  tile stands alone with a gap beside it, and the gauges are small.
- The hours: small signs, a thin flat line, and in the Air view 30 bars of the same yellow that say nothing.
- The days: thin bars, the rain chance only past 20%, nothing to tap toward.
- The prayer app's tab bar (Today, Qibla, Adhan, Settings) floats over the weather and hides its foot: the weather
  never feels like its own app.
- The weather signs are small, flat drawings next to a photographic sky.

Features and data the best apps have that Minhad does not
- A weather map: none at all (Apple, Google, Samsung, Windy, CARROT, AccuWeather all have one).
- Each condition's own page: Apple opens every tile into a ten-day chart with its own explanation. Ours open nothing.
- The next two hours of rain, quarter-hour by quarter-hour (Open-Meteo minutely_15).
- How today compares with normal (Apple's averages), and the day's records.
- Sunshine hours, the day's strongest gusts and dominant wind, the hours of rain, the feels-like high and low.
- Official warnings (country by country): not yet; sources to be checked one by one.

### What is being built (in this order)
1. The weather map: MapLibre (BSD) on OpenFreeMap's tiles (free, keyless, no limits; credit OpenMapTiles and
   OpenStreetMap), drawn dark so the weather stands out, Arabic or English names. Layers drawn on the phone from a grid
   of Open-Meteo points (one request for the whole view, kept an hour): rain, temperature, wind (moving streaks, as
   Windy), clouds, dust and air (CAMS). A time bar over 48 hours with play, the day's prayers marked on it, a legend,
   and a touch anywhere to read the weather there. A small live map card on the weather page opens it.
2. The page made its own app: the tab bar hidden while the weather is open; the sky's mood carried under the cards
   (dawn, day, dusk, night, dust); cards of different weight; even, square tiles whose values lead.
3. The missing data above, each with its own page and chart.

## Round 9 (9 December 2026): spacing, and the map's sources

The owner, on the round 8 screens: "fix all the spacing and weird gaps and empty space. That looks horrible. No
professional app looks like that", and to use the best, most accurate map there is.

### What was wrong (our own critique, screen by screen)

- Tiles: a row's two tiles were stretched to the taller one's height, so the shorter one's content floated over a
  blank band (UV, Visibility, Rain). Wind and Pressure had no big number (it sat inside a dial); the others did.
  Units sat under the number's baseline. The dry Rain tile showed a dashed line; later 24 empty stripes.
- A whole card for one line ("Sunset 5:29 PM, 3 min before Maghrib", with page dots) and the sunset again on the Sun
  card further down.
- The dust and air bars stood on nothing: calm hours were tiny stubs under a blank band.
- The Moon at new Moon was an empty dark disc. The Sun card had no name.
- The map card had a colour strip without numbers, overlapping the map's credits; its header was in another style.
- The map's layer chips scrolled off the screen (Dust and Air hidden in English); the scale's numbers stood in equal
  columns, not under their colours; "300 US AQI" crowded "200".
- The page ended in a band of empty space (room kept for the tab bar, which is hidden while the weather is open).

### What changed

- Every tile has one fixed structure: name and sign, the number large with its unit on the same baseline, one word,
  a 56 dp picture, two lines. The pictures are data: UV through the day coloured by strength, felt against real
  temperature for 12 hours, humidity, visibility and pressure for 24 hours, the next day's rain chance (on a dry day:
  the next chance in the coming days, or how many days stay dry), the sunshine ring beside tomorrow's hours, a small
  compass (the Kaaba on its rim) beside the gusts.
- The thin notes card is gone: tomorrow against today heads the days card, Maghrib's time sits under the sunset.
- Faint tracks behind every bar; a rim on the Moon's disc; names and signs on the Sun, Moon, days, air and map cards.
- The map: six equal layer tabs in one row; each scale number under its colour, the unit with the value above.
- Numbers inside sentences (24 hours, 5 km, 15 days) are now passed in, so they follow the Arabic-digit setting.

### The map's sources (docs/research/036_MAP_STACK.md)

- Base map: MapLibre with OpenFreeMap (OpenStreetMap's data, the same as most apps' base maps) stays. It is the only
  free choice with no key and every label under our control (the Palestine rule). Google's map is free on phones but
  can only hide country names, not rename them; Mapbox needs an account and is paid past 25,000 users a month;
  MapTiler's and Stadia's free plans forbid commercial use.
- The weather layers are the weak part: drawn from at most 15 by 15 forecast points. Open-Meteo publishes its models
  as map files at full resolution (ECMWF 9 km, hourly; CAMS dust), free under CC BY 4.0, readable in parts. But every
  reader of that file format, and Open-Meteo's map layer, is GPL-2.0, and there is none in Java or Kotlin: using them
  would oblige Minhad to publish its own source under the GPL. Owner's decision (or a reader of our own, or Open-Meteo's
  written permission).
- Observed rain: there is no free radar for the UAE for an app that may be sold (RainViewer's UAE radar is free for
  personal and educational use only). EUMETSAT's Meteosat images (cloud and dust every 15 minutes) cover the Gulf;
  their terms for apps must be asked first.

## Round 10 (9 December): every card opens, the real Sun, the real Moon

The owner: "making every tab clickable … showing a lot more info … improving the moon", "the main priority is the
actual app", and "the unlit part of the moon is just gone. it should be like real life".

- **Detail pages** (`ui/weather/WeatherDetails.kt`): every tile (UV, wind, feels like, humidity, rain, sunshine,
  visibility, pressure), the air card, the Sun card and each day of the daily forecast open a sheet over the weather,
  the sky still showing above it. Each has the days to choose from, the measure now in a word, the whole day as a
  chart (night shaded, the prayers as gold lines named above them, now as a white line, a finger reads any moment),
  the day's highest, lowest and average (rain: the total and the likeliest hour; UV: when the sun is strong), what
  else the measure has (the wind's compass with the Kaaba and the strongest gust, the air's PM2.5, PM10 and dust, a
  day's sunrise, sunset, UV, wind and rain), the coming days as bars on a fixed scale, and what it means. A dry day
  draws no chart of empty bars (they read as a barcode) but the next chance of rain. Charts only for days the hours
  cover in full (20 hours or more), so a half-covered day never shows a false highest.
- **The Sun card** draws the Sun's real height (Minhad's own `SunPath`, the Sun the prayer times come from) from an
  hour before Fajr to an hour after Isha, each prayer marked where the Sun is at its time and named in two rows.
- **The Moon card**: its age and distance, its path across today's sky, and the coming phases as Minhad's own Moon
  pictures, each as it looks when it stands highest that day.
- **The Moon as in real life, everywhere** (the owner: "it should look exactly like real life … don't make it an
  option. Implement it smartly"). One rule, no switch: a *picture of the Moon* (the Moon page on either theme, the
  weather card, the phase pictures) is the Moon as photographed at night, the whole disc, its dark part the night in
  front of it lit by earthshine (`MoonDisc.render(ground = …)` from `MoonPictures`); the *Moon in a sky* (the home
  screen) stays as the eye sees it there, its dark part the sky's own colour by day, in earthshine at night. Earthshine
  now follows the Earth's real phase as seen from the Moon (Lambert's law, `MoonDisc.earthPhase`: 1 at new Moon, about
  0.32 at the quarters, 0 at full), so a thin crescent shows its dark side and its seas, a gibbous Moon's dark side is
  black. The small phase symbols (the Moon page's timeline, the card's sign) stay symbols.
- **The map's Dust layer**: clean air was fully clear, so a clean patch among dusty air showed the dark map through it
  as a black hole (west of Abu Dhabi). The scale is now continuous from clean air up.
