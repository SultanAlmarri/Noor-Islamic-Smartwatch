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
- High and low of the day.
- While dragging (below): a gold pill "Today, 5:27 PM · Forecast" (or "Earlier: model estimate" for the past), so it
  is never mistaken for now.
- On scroll the hero shrinks into the top bar: "Dubai · 27° Partly cloudy" on frosted glass that also covers the
  status bar.

### 2. The day told through the prayers (the heart of the app)

One card, two parts:
- **One sentence** that says what matters today, written on the phone from the data: the feel of the day, the wind
  and when it turns (told by prayer: "after Asr"), gusts if strong, rain if any, and how tomorrow differs. At night it
  speaks of the night: "Partly cloudy tonight and cooling to 22° by Fajr." Rules: at most three short sentences; only
  facts the data hold; no advice about worship (refused features below).
- **The five prayers**, each with its time, the sky at that minute (a sign) and the temperature. Under a prayer: the
  chance of rain when 20 % or more (blue), else the wind with its sign when 25 km/h or more.
  - The next prayer is framed in gold; prayers already past are dimmed (Fajr counts as past from sunrise).
  - **An hour after Isha the card turns to tomorrow** ("Tomorrow" above it; Fajr framed): at night nobody needs
    today's Dhuhr weather, they need tomorrow's Fajr (picture `d_top`).
  - The prayer times are Minhad's own, from the user's calculation settings: the same numbers as the home screen.

### 3. The next 36 hours

- One column an hour, with **the prayers and the Sun's rising and setting placed between the hours at their exact
  minute** (gold for prayers, white for the Sun). Each hour: the hour, the sky's sign, the temperature, the chance of
  rain when ≥ 20 %. The temperatures are joined by a smooth line, warm to cool.
- It scrolls sideways. **Dragging it moves the whole page in time**: the sky behind changes to that hour (the same
  sky the home screen shows when dragged), the hero shows that hour, and a gold cursor stands at the exact minute.
  Letting go springs back to now ("Let go to return to now"). Picture `c_scrub`.
- Arabic: the hours run right to left; the text stays upright.

### 4. 15 days

- Day, sign, low, a bar for the range, high. The bar sits on one scale for all 15 days and is coloured by
  temperature (cool blue to hot red), with a dot for now on today's bar.
- **How sure the forecast is, shown honestly**: the bar's lighter ends show how far the different forecast models
  disagree for that day (from the multi-model data). Narrow = sure; wide = unsure. One line under the list says so.
- Fridays say "Jumu'ah" under the day.
- The day's sign comes from the same cloud-layer rule over the daytime hours, so a day never contradicts its hours.
- Tapping a day opens it (a later page: its hours, its prayers, its tiles).

### 5. Air quality

- The index (US AQI, the scale most users know; the European index in Europe, as a choice), its band in words, a
  coloured bar with the value on it, one sentence on why (in the Gulf it is nearly always dust) and when it clears.
- Dust, PM2.5 and PM10 in µg/m³.
- Source: Copernicus CAMS through Open-Meteo: a model, not a station. The sources line says so.

### 6. The tiles (two columns)

Each tile: a small sign and a title in capitals, the value large, one line of meaning. All twelve are in the
pictures:

| Tile | What it shows | Its line |
|---|---|---|
| Feels like | The apparent temperature; "Actual 27°" under it | Why it differs (breeze, sun, humidity) |
| UV index | Number, band, bar | When to use sun protection, by the clock |
| Wind | A compass: the arrow points where the wind blows; speed in the centre; N E S W outside the ring; **the Qibla's bearing as a gold diamond on the rim** | Gusts, and "◆ Qibla" |
| Humidity | Percent; the dew point under it | How it feels for the season |
| Clouds | High, middle and low cover as three bars | What is up there, in words ("Thin high and middle cloud; nothing low") |
| Visibility | km (mi in °F mode) | Why (dust haze, fog, clear) |
| Pressure | A gauge with the value | Rising, falling or steady over 3 hours |
| Sun | The Sun's arc with where it is now; sunrise and sunset under it | — |
| Moon | The phase as it looks tonight, its name, the Hijri date in gold | The next full or new moon; **tapping opens the Moon section** |
| Sea | Sea temperature, waves (only near a coast; hidden inland) | Wave height in words |
| Rainfall | mm in the last 24 hours | When rain is next expected, or "None expected in the next 15 days" |
| Sunshine | Hours of sun of the day's daylight | What dims it |

### 7. The sources line (the foot of the page)

- A dot and one sentence on agreement: green "The forecasts agree for today", amber "The forecasts disagree today:
  expect changes", from the model spread.
- Where each number comes from, in words ("Forecast: ECMWF and other models through Open-Meteo, checked against
  Dubai airport. Air: Copernicus (CAMS). Sea: Open-Meteo Marine."), the time of the last update, and "Sources and
  credits ›" (every provider's licence and attribution, as their terms require).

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
  never mirrored** (the Sun rises where it rises). Arabic-Indic or Western digits follow the app's setting.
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

## The prototype

`tools/weather/proto`: `index.html`, `app.js` (builds the page from `data/`), `signs.js` (the weather signs, drawn on
a 32 × 32 grid), `sky/` (the four sky pictures, from the sky bench `tools/sky3d`: dunes, Dubai, 9 December, at 10:00,
15:36, 17:27 and 21:00, clouds chosen for the forecast), `data/` (Dubai's real forecast of 9 December 2026 from
Open-Meteo: forecast, air quality, marine, models; CC BY 4.0), `home.html` (the home screen with the degrees, over the
app's own Robolectric render copied into `home/`, which is git-ignored).

Run the bench server from the repository root (`python tools/sky3d/serve.py 8765`), then open
`http://127.0.0.1:8765/tools/weather/proto/index.html?scene=a` (query: `scene` a|b|c|d, `lang=ar`, `scrub=1&now=10`,
`scroll=<px>`). `bash tools/weather/proto/shoot.sh name 'query' …` renders phone-sized PNGs into `proto/out`
(git-ignored) with headless Chrome. The prayer times in the prototype are fixed samples for Dubai, not computed: the
app will use Minhad's own engine.
