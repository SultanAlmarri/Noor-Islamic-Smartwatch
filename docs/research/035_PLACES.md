# Place names: why Arabic shows English, and every place in the world (research, 7 December 2026)

I found five separate ways the Arabic name gets lost, and any one is enough to cause what the owner saw. Every place name is held in English and Arabic only, and the GPS path falls back to English whenever the Arabic name is missing. For "every place in the world", the best plan I measured is: Android's own Geocoder online in the app's language, plus a much larger offline GeoNames file, roughly 20 MB (all populated places would be about 40 MB). No source has non-Latin names for most small villages, so for Arabic, Russian, Urdu and Bengali the offline names will often stay in Latin letters.

Your relayed items from bug hunt E (item 3 and item 12) match what I found and are folded in below. I edited no repository files and ran no Gradle.

## Task 1: why the name shows in English with the app in Arabic

Every screen picks the name the same way: the Arabic name if there is one, else the English (`TodayScreen.kt:1241`, `Relocate.kt:193`, `SettingsScreen.kt:231`, Qibla, Moon, Timetable, the watch's `WearText.kt:55`). So English appears whenever the stored Arabic name is missing, or when it holds Latin text.

**Causes:**
1. **The Arabic lookup fails but the English one works** (`LocationRepository.kt:187-195`). The two Geocoder lookups run side by side, 8 s each. The offline gazetteer is used only if the English lookup fails too (`if (label == null && gaz != null)`). A timeout or error on the Arabic call alone saves the place with no Arabic name.
2. **The missing name is kept for good** (`LocationRepository.kt:180-183`). Within 0.3 km (precise) or 3 km (approximate), `describe` copies the previous names, checking only the English one. The owner at home stays inside 0.3 km, so one failed Arabic lookup is permanent. The locate button and "Refresh location now" go through the same `describe` (`Relocator.kt:117`), so tapping them changes nothing. Changing the language never triggers a new lookup.
3. **The nearby city's Arabic name is never used** (`PrayerProvider.kt:55`). It is used only when the English name is also missing.
4. **Latin text is saved as the Arabic name, unchecked:**
   - The offline fallback `PlaceNaming.label(g, arabic=true)` returns `g.nameAr ?: g.name` (`Gazetteer.kt:139`). Only 9,668 of the gazetteer's 34,197 places (28%) have Arabic, so offline the "Arabic" name is usually English.
   - Its context is always the English region name (`Gazetteer.kt:140`).
   - The Geocoder's answer for `ar` is never checked for Arabic letters. Whether Google returns Latin text for Dubai communities I could not test without a phone.
5. **Hand-picked places:**
   - `SettingsViewModel.choosePlace` (lines 44-50) saves `placeContextAr = null`.
   - `WorldStore.pinned(p, title)` (line 122) saves an online search title, in whatever language the search was typed, as the English name.
   - The pinned path's Arabic name falls back to the English one (`WorldStore.kt:123`).

**Paths affected:**
- GPS refresh, the locate button and background refresh: causes 1, 2, 3 and 4.
- Offline GPS naming: cause 4. It also ignores the phone's own `world.bin` (839k places) and uses only the small 34k gazetteer (`LocationRepository.kt:194`).
- Places chosen by hand: cause 5.
- After a language change: nothing is looked up again.
- The watch, from the phone: it gets `placeEn`/`placeAr` (`WearSync.kt:104-105`), so it inherits every cause above.
- The watch on its own: `WatchLocation.describe` (lines 103-114) uses the gazetteer only, with the same Latin fallback.
- The nine Beta languages: always English names. Country and time-zone names are English or Arabic only (`WorldStore.kt:214`, `zoneText` in `LocationScreen.kt:847`, `regionsWord` at `LocationScreen.kt:395-401`).

**Smallest correct fix, before the larger work:**
- (a) Fill the Arabic name from offline data whenever the Arabic lookup is missing or has no Arabic letters, and never copy English into the Arabic slot.
- (b) On the reuse path, look again when the Arabic name is missing.
- (c) In `PrayerProvider`, use the nearby city's Arabic name whenever it is close, not only when the English name is missing.
- (d) Look the name up again on a language change.
- (e) Country names come from `Locale("", cc).getDisplayCountry(uiLocale)` and time zones from `TimeZone.getDisplayName(…, uiLocale)`. Android has both in all 11 languages, offline.

## Task 2: measurements

These are from GeoNames dumps of 7 December 2026 that I downloaded and processed.

**What the app ships now:**

| File | Size | Places | Languages | Used for |
|---|---|---|---|---|
| `app/.../world.bin` | 8.16 MB | 839,301 (667,921 towns, 171,380 neighbourhoods) | English + Arabic; 8.1% have Arabic | Phone search and hand-picked places |
| `shared/.../gazetteer.bin` (phone and watch) | 0.90 MB | 34,197 | English + Arabic; 28% have Arabic | Offline GPS naming |
| `tzmap.bin` | 2.0 MB | — | — | Time zones |

The phone APK on `dev-latest` is 68.9 MB and the watch APK 11.5 MB.

**a) GeoNames.** There are 5,235,199 populated places, 5,173,254 of them still inhabited. Share with a name tagged in each language:

| Group | Places | ar | id | ms | tr | fr | de | es | ru | ur | bn | Wikidata id |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| All inhabited | 5.17M | 2.9% | 4.2 | 0.5 | 0.7 | 1.9 | 1.0 | 6.1 | 7.6 | 0.3 | 0.6 | 4.2 |
| 15,000 people or more | 31,816 | 27.7 | 12.3 | 10.1 | 12.7 | 25.6 | 27.0 | 20.9 | 55.8 | 19.5 | 10.2 | 32.0 |
| 1,000 to 15,000 | 107,857 | 9.9 | 1.5 | 1.9 | 4.0 | 14.3 | 11.3 | 12.1 | 43.4 | 4.7 | 1.2 | 28.5 |
| Neighbourhoods (PPLX) | 171,541 | 5.3 | 1.9 | 0.0 | 0.8 | 0.9 | 1.5 | 28.1 | 6.0 | 0.1 | 0.1 | 4.9 |
| Regions (ADM1) | 3,865 | 58.2 | 56.1 | 83.2 | 54.2 | 83.5 | 83.3 | 83.5 | 64.0 | 56.5 | 82.9 | 87.6 |

- Adding untagged Arabic-script names (as the builders do now) raises Arabic only to 3.7% overall and 30.2% of cities.
- Inside each language's home region: Arabic in Arab countries 55.1%, Russian in RU/BY/KZ/KG 86.8%, Bengali in Bangladesh 53.6%, Urdu in Pakistan 0.4%, Indonesian in Indonesia 82.3%, Turkish in Turkey 43.7%.
- Places on Dubai test points:
  - Have Arabic: Dubai Marina «مرسى دبي», Downtown «وسط مدينة دبي», JLT, Mirdif, Hatta.
  - No Arabic: Al Barsha First, Business Bay, Al Quoz, Dubai Silicon Oasis, JVC's nearest (Dubai Sports City).
  - Nearest-centre naming errs at edges: a point in Dubai Marina comes out as "Al Mina al Seyahi" (0.3 km against 0.8 km).
- Across the UAE: 2,401 inhabited places (1,983 of them neighbourhoods), 1,896 with tagged Arabic.

**Distance to the nearest place.** I used 20,000 random GeoNames mosques, schools, hotels, hospitals and buildings as a stand-in for where people are:

| File contents | Median | 90% within | 99% within | Within 2 km | Within 5 km |
|---|---|---|---|---|---|
| Every inhabited place | 0.75 km | 3.1 km | 8.6 km | 81% | 96.5% |
| `world.bin`-like selection | 1.42 km | 8.6 km | 21.6 km | 58.5% | 79.1% |

**Estimated compressed sizes** (prototype layout: names, coordinates to 1e-4°, region, kind/population, 1° grid; gzip):

| Selection | Places | Base | 10 languages | Total |
|---|---|---|---|---|
| Every inhabited place | 5.17M | 36.6 MB (xz 32.0) | 3.3 MB (ru 391k names, ar 149k, ur 17k, es 19k, others under 9k) | ~40 MB |
| `world.bin`-like | 1.29M | 10.2 MB | 1.5 MB | ~11.7 MB |
| `world.bin`-like plus villages more than ~2.5 km from any kept place | 2.36M | ~17-18 MB (estimate from the names alone, 10.5 MB) | ~2 MB | ~20 MB |

For Latin-script languages a missing tag usually means the default name is already right; the real gaps are Arabic, Russian, Urdu and Bengali.

**b) Android Geocoder.** It is already used. It comes from Google Play services on Samsung phones, so most phones have it and Huawei-type phones without Google do not. Results honour the requested language, there is no key or account, the rate limit is undocumented (failures come back as `onError`), and it does nothing offline.
- Use it for "the area I'm in", asked in the app's language.
- Check the script of every answer (Arabic letters for ar/ur, Cyrillic for ru, Bengali for bn) and discard answers that fail.
- On Wear OS it is not certain to exist and would need the phone's network; I have not verified that.
- Its Arabic quality in Dubai is unmeasured: no device here.

**c) Wikidata and OpenStreetMap.**
- Wikidata (CC0): 216,658 inhabited GeoNames places carry a Wikidata id. In a random sample of 400 of them, 94% under 15,000 people, Wikidata has an Arabic label for 17%, adding 5 points over GeoNames; Russian 23% (+6), Urdu 20% (+14), Bengali 6% (+5). French, German and Spanish labels are high but mostly copies of the local name. The UAE has only about 440 settlements typed in Wikidata, against 2,401 in GeoNames.
- So Wikidata is not a better primary source for small-town names. It could top up places that already have a Wikidata id, through its official API or dump, not by scraping. The API rate-limited me (HTTP 429) and the query service timed out, so the sample is small.
- OpenStreetMap (ODbL): its main value is neighbourhood boundaries and `name:ar`. A bundled file made from it is a derived database: it needs "© OpenStreetMap contributors" shown, and the file itself must be offered under ODbL. Only the data file, not the app's code, falls under ODbL.
- I could not measure OSM: Geofabrik reset every connection from this session. I did not retry other routes.

**d) Choosing "the area I'm in".**
- GeoNames has points, not boundaries, so "smallest area containing the point" is impossible offline without OSM or official boundaries.
- Neighbourhood (precise location only): the nearest PPLX within about 1.5 km.
- Town: the nearest place weighted by size, accepted only within a radius that grows with population (about 3 km for a hamlet to 15 km for a city).
- Further than that: "near X" up to about 25 km; beyond, region and country. The country comes from the time-zone map, so there is always an answer.
- Never write a transliteration ourselves (rule 6). If a place has no name in the user's script, show the Latin name, or the parent place's name in the user's script (e.g. «البرشاء» for "Al Barsha First").

## Recommended design

**Sources:**
- Online: Android Geocoder in the app's language, script-checked, for the user's own position.
- Offline: GeoNames under CC BY 4.0. It already has a credit string, `geonames_credit`, "Place names: GeoNames (geonames.org), CC BY 4.0." Keep it and add it to the watch's About.
- Keep OSM out of the bundled file unless the owner accepts ODbL terms for it. Dubai's own community boundaries (Dubai Pulse) would be a separate, Dubai-only option; its licence is unchecked.

**What to bundle on the phone:**
- About 20 MB, replacing `world.bin` (8.2 MB) and the 34k gazetteer: the `world.bin`-like selection plus villages more than ~2.5 km from any kept place (2.36M places).
- Ten languages' names, stored only where they differ from the default name.
- Region names (ADM1, plus ADM2 for context) in all 11 languages.
- Every place, 5.17M, would be about 40 MB, making the APK about 100 MB.

**Format:** loading everything into memory, as `WorldPlaces` does now (25 MB raw for 839k), will not scale.
- One-degree tiles, each deflated separately, plus an index.
- Stored uncompressed in the APK (`noCompress`) for random access.
- Naming reads only the 3×3 tiles around the point.
- Search needs its own sorted, folded-name prefix index on disk.

**Saved state:** save the offline place's GeoNames id plus the Geocoder's name per language, not just English and Arabic. Any language can then be named again offline after a language change.

**Watch:**
- The phone sends the name in the watch's language (WatchConfig already carries `language`).
- When the watch locates itself, the phone pushes the tiles of its home area over the Data Layer, a few hundred KB.
- Keep a small world file on the watch, the current 34k places, as a last resort.

## Build steps

1. Hotfix: the five causes above, with tests: an Arabic lookup that fails, and one that returns Latin text.
2. `tools/geo/build_places.py`. It streams `allCountries.zip` and `alternateNamesV2.zip` (my `pass1.py`/`pass2.py` do this in about a minute each) and does three things:
   - picks each language's best name: preferred, then not colloquial, not historic, not short;
   - takes `in` as Indonesian, alongside GeoNames' `id`;
   - adds script-checked untagged Arabic, Russian and Bengali names.

   It writes `app/src/main/assets/places/` (tiles, index, search index, `regions.bin`), with a digest test like `WorldBinTest`.
3. A reader in `core/prayer/.../geo` with:
   - `PlaceIndex.near(point)`
   - `Naming.choose(point, precise, lang)`
   - search

   `WorldStore` and `GazetteerStore` move onto it.
4. `LocationRepository.describe`: Geocoder in the UI language, script check, offline fallback, and the "near X" / region rules.
5. Country, region and time-zone names in all 11 languages.
6. Watch: the localized name in WatchConfig, plus tile push.
7. Measure APK size, loading time and memory on the emulator.

## Risks

- Google's Arabic answers and the Geocoder on the watch are untested on a device.
- GeoNames' Arabic names for non-Arab places may be machine-made; they are unchecked.
- Nearest-centre naming in dense cities will sometimes name the neighbouring district.
- Most villages have no Arabic, Russian, Urdu or Bengali name in any open source, so they will show Latin text. This needs saying plainly to the owner.
- APK size grows by about 12 MB (40 MB if every place is included).
- The `spots` stand-in for "where people are" leans toward well-mapped countries.

The downloads and working files (about 1.2 GB) are in `/tmp/claude-0/places035/dl` and `/tmp/claude-0/places035/work`, kept for the build step; the scripts are in `/tmp/claude-0/places035/scripts`.
