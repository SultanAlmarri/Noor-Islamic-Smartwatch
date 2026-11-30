# RENDER: the home screen's scenery in 0.33 (optimisation and bug hunt)

Branch `fix/033-render`. Area: the real sky's renderer (`app/src/main/java/com/noor/app/sky/`, `assets/sky2/*`), the
Medium level's clouds (`ui/today/SetClouds.kt`), the 0.9/Low sky (`ui/today/LivingSky.kt`), the design bench
(`tools/sky3d/bench.js`). The rule for 0.33: no visible or behavioural change except where something was a bug.

## Bugs found and fixed

### 1. Tapping the sky again and again sent the clouds racing (the owner's report; High graphics)

- **Symptom** (the owner, 30 November 2026): "when I repeatedly keep tapping the screen, the clouds seem to move
  quickly."
- **Cause**: a tap on the real sky is a "breath of wind" (`RealSky.gust`). Besides bending the grass, every tap carried
  every set of clouds on by `0.06 × 6 = 0.36°`, at once and for good (`travelNow` in `RealSkyEngine.frame`, added to
  each set's place in `layer`). A low set passes at about a thirtieth of a degree a second, so one tap was some ten
  seconds of drift and ten quick taps a minute and a half of it, shown in a second or two.
- **Fix**: the clouds' place is now one pure function of the moment and the clock, `RealSkyEngine.cloudPlace` (the
  0.32 carry-on from the moment shown to the clock, unchanged); nothing of a touch is added. A tap still bends the
  grass and slants the rain (`uAir.z`), as designed. The unused `travel` parameter of `RealSkyFrame.fill` is gone.
- **Medium and Low**: checked; a tap there does nothing to the clouds (Medium's clouds glide on `cloudSeconds`, the
  ambient clock, anchored when the moment shown changes; the sky has no tap handler below High; during the opening a
  tap only finishes the opening, as designed).
- **Test**: `SkyTouchTest.tapsNeverMoveTheClouds`: ten taps within a second leave every set where it stands without
  them, at every 100 ms for 8 s after; the low clouds still glide with the clock; and the renderer draws each set at
  `cloudPlace(...)` with no touch read in it (a check of the engine's source, so the old addition cannot come back).

### 2. A tap swept a snowy sky's falling snow sideways (High graphics; found in passing)

- **Symptom** (by reading the shader; not seen on a device): on a snowy scene (the arctic, winter forest or hills with
  precipitation), a tap would throw the flakes sideways and race them for seconds: the same kind of bug as the water
  the owner reported in 0.30.
- **Cause**: `scene.frag` drifts the flakes by `uTime × (0.12 + 0.5 × uAir.z)`, a phase that runs with the renderer's
  clock (thousands of seconds) times the wind, and `uAir.z` holds the wind plus the touch's breath. A breath of 0.8 at
  t = 1000 s moved them by 400 of their cells, and as it died away they swept across at hundreds of cells a second.
- **Fix**: the drift reads the wind without the breath, `uFog.y` (a free component; `RealSkyFrame.fill` sets it to
  `state.wind`, the bench to `P.windForce`, which is what `uAir.z` holds when nothing is touched). Untouched, every
  pixel is as before (the two values are equal); the rain's slant and the grass still feel the breath.
- **Test**: `SkyTouchTest.aTapDoesNotSweepTheSnow` (untouched, the drift's wind equals `uAir.z`; a gust leaves `uFog`
  alone; no `uTime * (...uAir.z...)` phase anywhere in `scene.frag`).

## Optimisations (all invisible: same pictures, same timing)

### 3. The real sky's render thread rests between the pictures of a calm scene

Until 0.32 the render loop woke at the tier's frame pace (`frameMs`: 33 ms on Ultra and High, 40 Medium, 50 Low) for
as long as the home screen was shown, ran the whole CPU side of a frame (all the uniforms, the cloud levels' keys, the
lighting keys, read-ahead, a few dozen small objects) and found, most times, that no picture was due: a calm scene is
drawn only every `stillMs` (or `waterMs` with water), which the frame pace rounds up (High: every 132 ms).

Now (`RealSkyEngine.loop`, `RealSkyFrame.calmWait` and `scenePace`), after a frame of a calm scene the thread sleeps
until the next picture is due at that same pace, or until a flock of birds or a shooting star may set out (each is a
whole number of 210 s / 38 s on the renderer's clock), or until it is told something new (a moment from the home
screen, a picture read, a touch, the surface, visibility). A `kicked` flag set under the lock by every one of those
means no message is lost between the frame and the wait. Dragging, the opening, a set coming in, birds, a meteor and a
thunderhead in view are unchanged (every frame, as before).

- **Same pictures, same moments**: `SkyPaceTest` runs the old loop and the new one over an hour of the renderer's
  clock for every tier, with and without water: in a calm stretch the pictures come at exactly the same moments; no
  calm gap is longer than the old pace; every flight of birds and every shooting star is first drawn no later than
  before (to the millisecond after it begins, where the old loop saw it up to a frame late).
- **Measured** (`SkyPaceTest`'s simulation, an hour of the renderer's clock; the worst case, a flight of birds in every
  210 s period and a meteor in every 38 s, so a third of the time is lively; pictures drawn / render-loop wake-ups):

  | Tier, scene | pictures before → after | wake-ups before → after | in a calm stretch (per second) |
  |---|---|---|---|
  | Ultra, still | 74 623 → 74 655 | 109 091 → 74 732 (−31%) | 30.3 → 15.2 |
  | Ultra, water | 109 091 → 109 126 | 109 091 → 109 126 (0%) | 30.3 → 30.3 |
  | High, still | 57 378 → 57 400 | 109 091 → 57 477 (−47%) | 30.3 → 7.6 |
  | High, water | 74 623 → 74 656 | 109 091 → 74 733 (−31%) | 30.3 → 15.2 |
  | Medium, still | 47 383 → 47 383 | 90 000 → 47 460 (−47%) | 25 → 6.25 |
  | Medium, water | 61 589 → 61 589 | 90 000 → 61 666 (−31%) | 25 → 12.5 |
  | Low, still | 35 580 → 35 580 | 72 000 → 35 657 (−50%) | 20 → 4 |
  | Low, water | 49 230 → 49 230 | 72 000 → 49 307 (−32%) | 20 → 10 |

  (The few extra pictures on Ultra and High: a flight's first frame now comes on its first millisecond, then the
  frame pace's phase is different; one more picture per flight at most.) Each wake that is saved ran the CPU side of
  a frame: every uniform (some 40 small arrays), three cloud levels' keys, the lighting checks, read-ahead.
- What this saves on a phone is CPU time and wake-ups of the render thread, not GPU work (the same pictures are drawn).

### 4. While the first pictures are read, the render thread no longer spins

Before the scenery's pictures were read (the first start, a new scenery; seconds on a slow phone) the loop went round
every 4 ms running the CPU side of a frame that could not be drawn, on a thread of higher priority than the threads
decoding the pictures it was waiting for. Now it waits until a picture comes in (the decoder wakes it), 100 ms at most.
Nothing can be drawn before then, so nothing visible changes; on a phone with few cores the pictures come in sooner.

### 5. Asleep when there is nothing to draw

With no surface, out of sight (home tab away, app in the background) or no moment yet, the render thread looked twice
a second for as long as the app process lived; with animations off and the moment drawn, four times a second. Now it
sleeps until told (every change it waits for is made under its lock and notified; a 30 s timeout is kept as a safety
net). Fewer wake-ups of a background app.

### 6. Lighting keys without strings

`RealSkyEngine.light` built a string key (names, weights, glows) for the land and every set of cloud, twice per set,
at every loop; it now compares the rounded numbers in place (`Baked.litNames`, `litQ`, a mix counter `litGen` for the
cloud levels' own key). The same rounding, so the same decisions to mix again.

### 7. One-channel pictures taken out in bulk

A cloud set's shading and distance pictures (one channel each, up to 1144 × 902) were taken out of the decoded RGBA by
a million single-byte reads and writes of direct buffers, through a pooled 4 MB direct buffer. Now through the reading
thread's own array, in place, and one bulk copy (`RealSkyEngine.redChannel`). `RealSkyDecodeTest`: the same bytes as
the old way for random pictures of several sizes.

### 8. Medium: newly lit cloud pictures made off the main thread

`SetCloudPainter` lit a set on its own thread and then copied the result (about a megabyte) into a `Bitmap` on the main
thread, every time a set was lit again (every few seconds as the Sun moves on). The bitmap is now made on the lighting
thread; the main thread only swaps it in. The same pixels.

## Looked at and found fine (or left, with the reason)

- The real sky stops when the home screen is not shown (`setVisible` on pause, `detach`), and releases its surface
  without the main thread waiting (0.18.2).
- Render targets: the scene at the tier's scale (and capped at 2400 px high), the blur chain at 1/4 and 1/8, the sky at
  1/8: each pass is used and none could be smaller without changing pixels.
- Texture memory: pictures are read on demand, forgotten after 20–30 s unused; decode buffers pooled (24 MB cap,
  emptied on `trimMemory`).
- The Compose side under the real sky: the frame for the renderer is built when the moment changes (once a second
  since 0.32's `nowShown`), not per frame. The LivingSky ambient clock (`clock`, ~25 Hz) still ticks under every level:
  it drives the next prayer's breathing ring and the birds drawn over the scene, which are visible motion; left.
- Medium: a set is lit again whenever the sky's light key, its step of drift (a quarter of a degree) or its amount
  change. The light key (`SkyLight.key`) is fine enough to change every few seconds as the Sun moves; coarsening it
  would save CPU but could change pixels slightly: **not done; for the owner/lead to decide**.
- Battery saver: not acted on: any change of pace or quality under it would be visible.
- A touch's breath of wind also counts as "busy" for ~5 s, so a phone that cannot keep up draws the scene a step
  smaller (`busyScale`) during that time (as while dragging): existing design, left; worth a look on a slow phone.

## What was tested, and what was not

- Unit tests (JVM / Robolectric): `com.noor.app.sky.*` (SkyTouchTest, SkyPaceTest, RealSkyDecodeTest, SkyDirectorTest,
  RealSkyTierTest, SkyLevelsTest and the rest of the package): 29 tests, all pass. `TodayMediumSceneriesDesignTest` (Robolectric software renders of the Medium level, which light the
  clouds through the changed `SetCloudPainter`): passes, clouds drawn (compared by eye, not pixel by pixel against 0.32).
- **Not tested on a device or emulator** (no GPU in this session). The shader change is one uniform swapped for an
  equal one; it was not compiled by a GPU driver here. **The lead should run `.github/workflows/real-sky.yml`** (to see
  the scene compile and draw) and **`smooth.yml`** before/after (main-thread and process CPU while the home screen is
  left alone should drop; frame times on the emulator say little).
