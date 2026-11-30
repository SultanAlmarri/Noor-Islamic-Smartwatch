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

# Round 2: the drag ("sometimes it's a bit choppy", the owner on his Samsung at High)

What the owner sees is hitches, not the average. Everything below is about the High level's drag unless said.

## Where the time goes (measured on the JVM, `DragPathBenchmark`: 600 moments across a day)

Per moment, the main thread's part of the High sky is small:

| Stage | µs per moment | bytes allocated per moment |
|---|---|---|
| `SkyLook.at` (with the Moon's ephemeris) | 16.2 | 2 476 |
| `RealSkyFrame.of` (with `SkyLook.at`, the director, the read-ahead legs) | 40.1 | 6 560 |
| `SkyDirector.at` (High) | 9.7 | 1 752 |
| `lightAt` | 6.6 | 800 |
| **`SkyGeometry(...)` made at every move of the finger (`scrubTo`)** | **33.1** | **57 570** |
| `SkyLight` table (Medium/Low sky only, on a background thread) | 3 085 | 53 720 |

So the High drag's main-thread cost is about 0.1 ms per frame, and the one heavy item was garbage: 57 KB per move of the
finger (at 120 Hz touch reporting, some 7 MB a second for the collector). The hitches must come from the render
thread, which this session cannot measure (no GPU). Reading the engine for what can stall it in the middle of a drag:

## Fixed (High)

1. **Drawing paced to the screen, not to a timer** (`RealSkyEngine.loop`). While dragging, the render thread drew a
   picture, slept 4 ms, drew the next, whatever the screen's refresh. A `TextureView`'s pictures are shown at the
   screen's next refresh, so a timer that beats against the refresh gives some refreshes two pictures (one never seen)
   and some none (the last one again): an uneven, now-and-then choppy motion. Now, while the Sun is dragged or the
   opening runs, the next picture is drawn as soon as the home screen hands over the next moment (once per screen frame,
   at its refresh, 60 or 120 Hz), else after one refresh (`refreshMs()` from the display). This also takes up to a
   picture of delay out of the finger-to-Sun path (the moment drawn is the newest one).
2. **No big texture uploads in the middle of a drag.** Up to 6 MB of pictures could go to the GPU in one frame of a
   drag (a several-ms stall), and all of them at once in one calm frame. Now 2 MB a frame while moving, 4 MB when calm,
   once the scene is on show (all at once before the first picture, as before; the first upload of a frame always goes).
3. **The land's pictures for the whole day are read ahead** (`askDay`): once the scene is on show and calm, the
   land's shading under every rendered Sun of the day (19 pictures) is decoded and uploaded in the background, behind
   everything the screen needs. Until 0.32 they were read as a drag reached each light, and while being read the land
   was lit from the pictures at hand. Memory: the land never let go of a shading picture while on show, so a single
   drag through the day already held all of them; now they are there from the start (about 33 MB on a High phone, 8 MB
   on a Low tier, which reads land pictures at half size).
4. **Garbage per move of the finger**: `SkyGeometry.of` gives back the geometry made last time for the same scene and
   sizes (it holds nothing that changes); used by the drag (`scrubTo`) and by the 0.9 Canvas sky and land, which made one
   per picture. `SkyGeometryCacheTest`: the same object, and the same answers as a new one, to the bit.
5. **The land's description read once** (`Baked.landFrame`, `seasonOthers`, `shore`, `eyeZ`...): it was looked up and
   its lists made anew at every frame.

Not found (looked for): no shader program is built during a drag (all ten are built when the renderer starts, and their
compiled forms are kept on disk, `glProgramBinary`); the smaller scene while dragging (`busyScale`) only changes the
viewport, no render target is made or freed at the drag's start or end; nothing is decoded on the main thread.

## The renderer's own account of each drag (new; for smooth.yml)

`FrameStats`: while the Sun is dragged, the render thread notes each picture's CPU time and wall time, and the uploads
(count, ms, bytes), decodes asked and programs built; when the finger lifts it logs one line, e.g.
`NoorRealSky: drag frames=412 cpu_ms p50=… p90=… p99=… max=… wall_ms p50=… over8.3=… over16.7=… over33=… uploads=… decodes=… links=…`.
`tools/devicetest/smooth.sh` now ends with a High-graphics drag (chosen by hand through the test hook, since Automatic
leaves the real sky to phones with a GPU) and copies these lines, and the renderer's start-up lines, into summary.txt.
On the emulator the GPU is software, so the numbers are slow in absolute terms; compare builds. The same line in a
phone's log (`adb logcat -s NoorRealSky`) is the measure that matters.

## The GPU's work for one High picture, pass by pass (1080 × 2400 screen, High tier 0.85)

| Pass | Target | When it runs |
|---|---|---|
| `trans` | 256 × 64 RGBA16F | when the haze changes (by a step of the weather) |
| `meter`, `sky` | 10 × 1, 135 × 300 RGBA16F | when the Sun or Moon moves by a step (`lightKey`) |
| `lit` (land) | 1080 × 1604 RG8, 5 Suns + 2 glows mixed | when the light's weights change by 1/400 |
| `lit` (each cloud set, up to ~6) | 2068 × 902 RG8 | the same |
| `layer` × 3 levels | 1144 × 902 RGBA16F, 1–2 sets each | every 200 ms calm, every frame while dragged |
| `scene` | 918 × 2040 RGBA16F (smaller while a slow phone is dragged) | each picture |
| `stars` (points) | into the scene | each picture at night only |
| `blur` × 4 | 230 × 510, 115 × 255 × 3 | each picture |
| `final` | the screen | each picture |

Calm, everything above the scene already runs only when its inputs change (round 1 and earlier). While dragged the
light changes every frame, so the lit and layer passes run every frame: that is the drag's real GPU cost, and the lit
passes are pure functions of their inputs. **Left, with the reason**: lighting only the part of each cloud set that is
in view (about half its width) would roughly halve the cloud `lit` work while dragging, with identical pixels where
sampled; it needs the view's window in the set's own coordinates worked out on the Kotlin side (offset, turned, the
swirl's margin) and a check on a GPU that no stale column is ever sampled. Without a GPU here to prove it, not done;
it is the next step if the drag is still heavy on a phone (the `drag` log line will say).

## Medium (the emulator's level) during a drag

Two background threads are busy for the whole drag at Medium: the sky's table (`SkyLight.compute`, 3 ms per new moment)
and the clouds' lighting (`SetClouds.compose`, per set, every moment). Making them faster would only make the clouds
follow the finger more closely, not use less CPU (each starts again as soon as it ends); using less would mean lighting
them less often, which is visible. Left as it is; noted for the owner.

## Round 2: tests run

`com.noor.app.sky.*` (with the new `FrameStatsTest`, `DragPathBenchmark`), `SkyGeometryCacheTest`, the home sky's Sun
tests (`com.noor.app.ui.today.*Sun*`) and `TodayMediumSceneriesDesignTest`: all pass (JVM and Robolectric). After the
change a drag's move of the finger reuses the geometry (a lookup among four: no allocation) instead of 33 µs and 57 KB.
**Not tested on a device or emulator**: the pacing, the staged uploads and the land read ahead are render-thread changes
that only a GPU can show. smooth.yml (now with the High drag and its `drag` lines) and real-sky.yml should be run; on
the owner's phone, `adb logcat -s NoorRealSky` while dragging shows the same account.
