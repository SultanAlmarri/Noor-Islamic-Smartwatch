# 0.35: hand-off to the next session (8 December 2026)

**Done.** The steps below were carried out on the owner's PC the same day and 0.35.0 was released from `main`; what was
run and what it found is in HANDOVER.md section 54, "Tested". Kept as the record of the hand-off.

The owner moved to his gaming PC and continues in a new Claude Code chat there. Everything below is on branch
`plan/035` (pushed; last commit before this note: 014709b9). `main` still holds 0.34.0. Read HANDOVER.md section 54
first (what 0.35 holds), then this.

## Where 0.35 stands

- **Every part is merged into `plan/035`**: the owner's requests 1-22 and 25-27 (`docs/briefs/035_OWNER_REQUEST.md`).
  Not in 0.35: 23 (five new alert sounds: the owner has not picked yet; branch `fix/035-sounds`, listening page
  `candidates_035/v4`) and 24 (real weather, for 0.36, `docs/briefs/036_WEATHER_APP.md`).
- **Versions** are already 0.35.0: phone versionCode 59, watch versionCode 42 (the watch must be 42: the phone's
  Bluetooth update compares against it). What's New is edition 35 (five items, eleven languages).
- **Docs** for the release are written: README (status and the 0.35 row), ARCHITECTURE header, HANDOVER section 54,
  CLAUDE.md "Next". Section 54's "Tested" paragraph must be brought up to what the final runs show.

## Tests so far (cloud session, Robolectric only)

- Full suites on the merged branch: core 255, alerts 67, watch 78, phone 467: all passed but
  `ColdStartMainThreadTest` (the alarm volume's recovery read its file on the main thread at start). Fixed by
  `AlarmVolume.recoverSoon` (phone and watch start), with a new test (`AlarmVolumeTest.putBackSoonAtTheAppsStart`);
  that class, `ColdStartMainThreadTest`, `DuaDesignTest`, `WhatsNewDesignTest` and all watch tests then passed.
- The watch release APK was built (11.6 MB). The phone release build failed only because the cloud disk was full; it
  has not been built since.

## The independent "would Apple ship this?" review (done) and what was done about it

Fixed in 014709b9, **tests not yet run** (run: the `com.noor.app.Widget*` tests, `*Ring*Test`, `*Dua*Test`,
`HomeDuaAlignDesignTest`, `LanguageSurfacesTest`, `ScreenshotTest`):
1. Sky widget (`WidgetDesigns.sky4x2`): in Arabic the row of times under the arc was mirrored while the arc is not
   (Isha under sunrise). Now the row keeps the arc's order in every language (`sheet.mirror = false` for the row).
   Remake the sheet `sky_arc.jpg` (not kept here since 25 December 2026): run `WidgetFillTest`, then
   `python tools/widget/sheet.py app/build/widgets035 <out>`, and look at the Arabic rows.
2. Du'a dial (`DuaDial.kt`): two threads under way at once (Ramadan) were drawn 5 dp apart at 3.5 dp wide; now
   6.5 dp apart, the dial's margin 32 dp. Look at `app/build/design/dua_ramadan_en.png`.
3. Ringing screen (`RingScreen.kt`): `BAR_AIR` 6 dp under the status bar, `BAR_GAP_SHORT` 14 dp (was 12): at 200 %
   text on a small phone the words nearly touched the clock. The current renders are in `app/build/design/ring/`
   (the `ring035_*` files at the top of `app/build/design` are old copies).
4. Test fixture: the 3 a.m. alarm says "2 h 12 min before Fajr" (`RingControls035DesignTest`).

Left on purpose: "Noor-watch.apk" in the install texts (the download links keep the Noor names so they keep working);
the Now Bar mock's collapsed Arabic line (a mock of Android's own chronometer, not the app's text); the nice-to-haves
(Theme and "Alerts ring on" could show the chosen word as Feedback does; What's New's straight apostrophe in
"What's New in Minhad" and the title "Minhad on your watch, from the phone" wrapping one word; the Dawud card's
muted gold time; `next_compact` at 4x4 has an empty block above the countdown).

## What remains for the release

1. Run the tests above, then the full suites once more on the PC (`bash tools/pc/gradle.sh ...`, CLAUDE.md "Working
   on the owner's PC again").
2. Remake and look at `sky_arc.jpg` and the Ramadan dial render.
3. Build both release APKs (the phone's release carries the watch APK: build `:wear:assembleRelease` first or let
   Gradle do it). Try both on the `minhad34` emulator where possible (the Adhan screen: tap Stop and the volume keys;
   the widgets; the du'a page). The Wi-Fi install and Bluetooth update need a real watch: say so if not tried.
4. Update HANDOVER section 54 "Tested" with what was actually run. Merge `plan/035` into `main` (pull first), push,
   check the `android.yml` run, and publish (`gh release upload dev-latest ... --clobber` from the PC, as CLAUDE.md
   says), then report to the owner with both download links.

## Open with the owner

- The five alert sounds (request 23): he picks from the listening page; then add five, each full and short.
- Nine watch-face presets or five (he asked for "exactly five" on 29 November; one line in `FaceTemplates.all`).
- The praying figure on the Dawud card was redrawn three times at his word (the last: in a body's proportions, arm
  with palm down and elbow raised, Muslim 494). The reviewer said it can read like "SL" at its smallest; he has not
  asked for more.
- A reminder about the weather app was scheduled in the old cloud session for 8 December 2026, 20:00 Dubai; it fires
  into that session, not this one.
