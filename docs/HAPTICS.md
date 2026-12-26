# Haptics: Minhad's felt touches (0.35)

The owner, 7 December 2026: "I think the app is really missing some vibrations. Like professional apps, when you use
them, they have vibrations ... I want you to implement that, but don't make it so much that it becomes really annoying."

Until 0.34 the app asked Android's view for `TextHandleMove`, `ContextClick` or `CLOCK_TICK` in about 35 places. Those
are the faintest touches Android has, and a Samsung Galaxy plays them faintly or not at all: that is why the owner felt
none. Since 0.35 the moments that matter are played on the vibrator itself, from one small vocabulary,
`app/src/main/java/com/noor/app/ui/components/Haptics.kt`.

## The vocabulary

| Feeling | For | Android 11+ with the primitives | Android 10+ otherwise | Android 8 and 9 |
|---|---|---|---|---|
| `TICK` | a selection moving | `PRIMITIVE_TICK` at full strength | `EFFECT_TICK` | `CLOCK_TICK` |
| `CLICK` | a switch; a control that changes something | `PRIMITIVE_CLICK` at 0.8 | `EFFECT_CLICK` | `VIRTUAL_KEY` |
| `CONFIRM` | something succeeded | two clicks, 0.5 then 1.0, 60 ms apart ("da-DUM") | `EFFECT_DOUBLE_CLICK` | `LONG_PRESS` |
| `REJECT` | it could not be done | `PRIMITIVE_THUD` (Android 12+); else two firm clicks 110 ms apart | `EFFECT_HEAVY_CLICK` | `LONG_PRESS` |
| `HEAVY` | a long press that starts something | `EFFECT_HEAVY_CLICK` (Android's own long press; the maker tunes it) | `EFFECT_HEAVY_CLICK` | `LONG_PRESS` |

A feeling is a composition only when the phone says (`Vibrator.areAllPrimitivesSupported`) that it plays every
primitive the feeling uses; otherwise the predefined effect, which Android plays on every vibrator (with its own
fallback where the maker gave none). Two ticks closer than 45 ms are one, so a wheel spun fast does not buzz.

How to use it in code:

- `LocalHapticFeedback.current.feel(Feel.TICK)`: `NoorTheme` provides `NoorHapticFeedback` as every screen's
  `LocalHapticFeedback`.
- `withFeel(Feel.TICK) { onSelect(value) }` for a click handler; `withTick<T>(onChange)` (a switch, a check box) plays
  `CLICK`; `withTick(onClick)` (a plain tap that opens something) stays the phone's own light touch.
- Outside a composition: `Haptics.play(view, Feel.CONFIRM)`.
- Compose's own kinds still work and land in the vocabulary: `Confirm` → `CONFIRM`, `Reject` → `REJECT`, `LongPress`
  and `GestureThresholdActivate` → `HEAVY`, `ToggleOn`/`ToggleOff` → `CLICK`, `SegmentTick` → `TICK`. The rest
  (`TextHandleMove`, `ContextClick`, `SegmentFrequentTick`, `VirtualKey`...) stay the phone's own light touch.

## Where each is used

Never on scrolling, never on every frame, never on a plain tap that opens a page or a tab (Apple does not vibrate
there either; the tab bar keeps the phone's own faint `CLOCK_TICK`, and only while Minhad's switch is on).

- **TICK**: the wheels' detents (`Wheel.kt`: the alarm's hours and minutes, ...); segmented choices and choice lists
  (`Page.kt`'s segmented control, Settings' segmented rows and choice sheets, the Adhan pages' segments and radio rows,
  the sound picker's sounds and segments, the widget editor's and Studio's chips and segments); the volume sliders at
  each ten (Adhan, a prayer's page, the alarm); the steppers' − and + (Hijri date, offsets); the home screen's days
  and the timetable's months settling; the home sky's finger passing a prayer (`SkyDetent`); the welcome's day passing
  each prayer; the Moon page's phases (`SegmentTick`); the widget editor's part touched; Studio's piece passing over a
  place.
- **CLICK**: every switch (Settings, the Adhan's, an alarm's, the widget editor's, Studio's, the tri-state "every
  prayer" rows); the home screen's bell (Sound → Notification → Silent).
- **CONFIRM**: the place found (the home screen's locate button, Settings' "Refresh location now", the welcome's
  first location); the Qibla aligned (not again within 2.5 s, as the needle settles); an alarm saved; the ringing
  alarm or Adhan stopped by its Stop button (0.35; it was a slider); a payment thanked (Support Minhad); Studio's piece dropped into a new place; the Moon
  found in the camera.
- **REJECT**: the locate button's search ending without a new place (no fix, location off, permission refused).
- **HEAVY**: a long press that starts something: choosing alarms to delete, lifting a piece of the watch face in
  Studio.

The alarm's "off for today" (skip once), when it lands, should use `CLICK` for its switch and nothing more.
There is no tasbih counter on the phone (the watch has its own).

## How the user turns it off

- **Minhad**: Settings → Appearance → **Vibrate on touch** ("Vibration" until 0.36; on by default; `AppSettings.vibration`, key `vibration`). It is
  mirrored into `Haptics.inApp` by `NoorApplication` so a touch never waits for the disk. Turned on, it is felt at once.
- **The phone**: Android's touch feedback (`Settings.System.HAPTIC_FEEDBACK_ENABLED`; on a Galaxy, Settings → Sounds
  and vibration → System sound/vibration control → "Touch interactions"): off there, Minhad plays nothing.
- **Strength and battery saver**: every effect is played as touch feedback (`VibrationAttributes.USAGE_TOUCH` on
  Android 13+, sonification before), so Android itself scales it to the phone's touch-vibration strength and
  silences it when its battery saver says so.

The prayer alerts' and alarms' own vibration (`alerts/AdhanService`) is separate: it follows each alert's own
Vibrate switch, not this one.

## What was tested, and what was not

- `HapticsTest` (Robolectric, its vibrator records what it is asked): the choice of effect by Android version and by
  the primitives the vibrator says it has; nothing when Minhad's switch or the phone's touch feedback is off or there
  is no vibrator; ticks thinned to one per 45 ms; `USAGE_TOUCH`; the Compose kinds' mapping.
- **Not tested: how it feels.** Nobody can feel a vibration in a cloud session or on an emulator. Whether the ticks
  are felt but light, the clicks crisp and the confirm distinct on a Galaxy needs the owner's phone. If a feeling is too
  strong or too faint there, its scale is one number in `Haptics.plan`.
