# CORE — 0.33 bug hunt and optimisation of `core/prayer` and `shared`

Branch `fix/033-core`. Everything below was found and measured on the JVM (desktop JDK 17) with probes run against
the 0.32 classes and the new ones side by side, and with `:core:prayer:test`. None of it has been run on a phone or
a watch.

## Optimisations

### 1. The engine remembers the last 64 days it worked out (`PrayerEngine.compute`)

- **Why.** Every caller asks for the same few days again and again, and only the phone's home screen (`DayCache`) kept
  them: `WatchConfig.day` / `state` / `events` (the watch's screens, tiles and complications, the Studio face, the
  phone's notification and widgets, the alert planner and alarms on both devices) worked each day out afresh. A day
  costs about a hundred NREL SPA solar positions (~0.43 ms on a desktop JIT; tens of times more on a watch). The
  countdown's `state()` works out three days each time; one alert plan looks at 10–12 days four times
  (`plan`, `reminders`, `afterReminders`, the alarms).
- **What.** `compute` looks the day up by everything it depends on (date, place, zone, method, user adjustments,
  Ramadan), and otherwise calls `computeUncached` (the old body, unchanged) and keeps the result (LRU, 64 days,
  synchronised; worked out outside the lock).
- **Why identical.** The engine is a pure function of the key; the day handed out is the object `computeUncached` makes.
  `Engine033Test.cachedDaysAreTheDaysTheEngineWorksOut` compares cached and fresh days (minutes, and the raw bits of
  every unrounded second) for 12 places (odd offsets, the date line, the poles) × 27 methods × 4 high-latitude rules ×
  6 dates, with and without Ramadan and user offsets (7,776 days); `theCacheIsSafeAcrossThreads` does it from 8 threads.
  A probe printing the sum of every countdown for a day gives the same number before and after.
- **Measured** (desktop JDK 17, Dubai, the IACAD method):

  | | 0.32 | 0.33 |
  |---|---|---|
  | `WatchConfig.state()` once a minute through a day (1,440 calls) | 1,210–1,530 ms | 19–31 ms (235 ms cold) |
  | `state()` when its days are known | ~1,000,000 ns | 1,350 ns |
  | one alert plan's four looks at 10 days | 15.8 ms | 0.094 ms |
  | `PrayerEngine.compute`, a day already known | 300,000 ns | 117 ns |

### 2. `SunPath.of` remembers the last 8 paths

- 241 solar positions per path (1.3 ms desktop). The phone's home screen already kept its own (`SunPaths` in
  `TodayViewModel`); the widgets (`WidgetScene`) made today's path at every update. Same key/LRU scheme; a path is
  immutable (its `track` is a synchronised `lazy`). `cachedSunPathsAreTheSunPathsMadeAfresh` compares every sample's
  bits and the track with `SunPath.make` (the old body). 1.27 ms → 1.7 µs per widget update.

Not done (on purpose): any change inside the SPA arithmetic or the Newton solver (an analytic derivative would cut
two-thirds of the solar positions, but moves the unrounded seconds by tiny amounts that can flip a rounding on rare
days; the accuracy tests and the rule "same output" both forbid that).

## Bugs fixed

All four change times only at high latitudes or in damaged data. A world grid (24 latitudes from 84° S to 84° N, two
longitudes, all 27 methods, all 4 high-latitude rules, a day every 6 days of 2027: 329,400 days) printed by the 0.32
engine and by this one differs on 655 days, every one at 63° or more north or south, every one in the cases below.

1. **Asr before Dhuhr** (near polar night). With the Sun barely above the horizon at noon, one more shadow length
   comes within a minute of noon, and a method adding more minutes to Dhuhr than to Asr (Dubai +2/0, Moonsighting
   Committee +5/0, Morocco +5/0, Awqaf, MUIS, JAKIM, Kemenag, Türkiye, Bosnia...) put Asr first: Tromsø 19 Jan 2026,
   Dubai method, Dhuhr 11:58, Asr 11:57; the countdown ran to Asr before Dhuhr. Fix: the method's Asr minute is never
   earlier than its Dhuhr minute (user offsets apply after). Test: `asrIsNeverBeforeDhuhr` (4 Arctic/Antarctic
   places × 27 methods × a year).
2. **No Maghrib with Tehran or Jafari at high latitudes in summer.** Maghrib by angle (4.5°, 4°) was never bounded by
   the high-latitude rule, so where the Sun does not go that far down it was missing (Trondheim 18 Jun 2027: sunset
   23:37, Isha 00:25, no Maghrib) while Fajr and Isha were given. Fix: only when it is missing, Maghrib = sunset +
   the rule's portion of the night, as praytimes.org's reference code for these methods does (`adjustHighLats`).
   Where Maghrib occurs it is left exactly as it was (a first version bounded it whenever it was later than the
   bound, as praytimes.org does; that moved real Maghribs earlier by up to 15 minutes at 56° N, so it was not kept).
3. **Isha before Maghrib** (same methods, one seventh or angle-based rule, above ~55°): the rule's bound on Isha could
   fall before a late Maghrib by angle. Fix: Isha never before Maghrib. Test for 2 and 3:
   `maghribByAngleAtHighLatitudes` (6 places × 2 methods × 4 rules × a year).
4. **Watch offsets shifted onto the neighbouring prayer** (`WatchConfig.decode`): an unreadable value in `offsets=` was
   dropped, so every later prayer took its neighbour's offset. Each value now keeps its place
   (`watchOffsetsKeepTheirPlaces`).

`ordinaryLatitudesAreUnchanged` locks Tehran (Tehran method) and London (Jafari) on 21 June to 0.32's minutes. All
accuracy tests (IACAD 527/588, Dulook 39/42, MUIS, the research reference to < 0.5 s, every authority) pass unchanged.
`docs/AUTHORITIES.md` notes 2 and 3 on the Tehran and Jafari rows.

## Looked at and found fine

- **Root finding.** Every sunrise, sunset, Fajr and Isha (3 methods, no high-latitude rule) was compared with a
  minute-by-minute scan of the Sun's height on 114,480 cases from 89° S to 89° N: all agree within 30 s except 5
  polar edge cases (see below). No event was ever taken from the wrong side of noon or a falling crossing for a rising one.
- **Odd offsets and the date line** (+5:45 Kathmandu, +14 Kiritimati, +13 Tonga, −9:30 Marquesas, −11 Pago Pago):
  each day's six events fall on that day (tested). **DST days**: minutes count from midnight at the noon offset,
  `instant()` uses the same, so instants are right on change days; the times shown are right for every event after the
  change (all of them in practice).
- **Ramadan Isha** (Umm al-Qura 90/120), Portugal's 3 + 77, rounding up/nearest per prayer (Awqaf's per-prayer rounding),
  Kazakhstan's latitude-dependent temkin, Moonsighting Committee's seasonal minutes (checked against adhan-js's
  `daysSinceSolstice`, including leap years and the southern offset).
- **Phone and watch** compute with the same engine and the same `WatchConfig` resolution, so rounding cannot differ
  between them when both run the same version.
- **Qibla**: Vincenty vs great circle over a 1° world grid (64,619 points): never more than 1.5° apart outside the
  antipode zone, one non-converging point (the antipode), which falls back to the great circle and is flagged
  `nearAntipode`; at the Kaaba `veryClose`.
- **Hijri**: `HijrahDate` covers 1300–1600 AH (1882–2174); the app's dates stay in 2021–2035.
- **Thread safety**: the only shared mutable state in `core/prayer` is the two new caches (synchronised); `shared`'s
  `OfficialTimetables` is synchronised, `GazetteerStore` double-checked with a mutex.
- `WatchReport`, `AlertSettings`, `PrayerAlarm`, `LocalSetup` decoders: every field optional, unknown values default;
  no index-shifting like bug 4.

## Not fixed — for the owner (each would change what some users see)

1. **Polar-night Asr.** When the Sun does not rise at all, the shadow formula still yields an "Asr" (sometimes after
   Maghrib by angle, or after Isha in Antarctic June with 12–15° methods). Whether Asr should then be blank, or follow
   a nearby latitude, is a religious ruling; nothing changed.
2. **Middle of the night rule**: Isha and the next Fajr both at midnight; with a method's minutes (Dubai's Fajr −2)
   the next Fajr is shown a minute or two before Isha. Inherent to the rule. (Fixed in 0.35: docs/PRAYER_ACCURACY.md,
   "High latitudes: the order of the night".)
3. **Isha by interval (Umm al-Qura, Qatar, Portugal) above ~65° in summer** can fall after the next day's Fajr: these
   methods have no high-latitude provision for Isha. (Fixed in 0.35, as item 2.)
4. **5 polar edge cases** (|latitude| > 76°, with the high-latitude rule off) where the Newton solver misses a dawn or
   dusk that grazes the angle; with the default rule on, the bound gives a time anyway.
5. **A newer phone method on an older watch**: `WatchConfig.decode` turns a method id it does not know into MWL without
   a word. No method was added since 0.18, so no current pair is affected; a future method should send its
   parameters too.
6. **`OfficialTimetables.get`** keeps the bigger of the bundled and downloaded tables, not the newer: a fresh download
   shorter than the bundled table would be ignored.
7. (App area, not changed here) `MoonSky.at` calls `Moon.at` (~12 µs on desktop) each time the home sky draws the Moon.

## Tests run

- `:core:prayer:test`: 206 tests, all passed (including the 7 new ones in `Engine033Test`).
- `:alerts:testDebugUnitTest` (27 tests) and `:wear:testDebugUnitTest` (56), all passed; the app's tests that use
  `SunPath` and the engine (`*SunPath*`, `SunSmoothTest`, `SunSecondsTest`, `SunSinksTest`, `LivingSkyTest`,
  `TodaySunsetDesignTest`: 19), all passed. The full app suite was not run here.
