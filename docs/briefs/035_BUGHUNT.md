# 0.35 bug hunt (7 December 2026): findings and what was done

Five independent helpers each read one area of the code line by line (read-only; no device). Their findings, kept
here so none is lost; each is marked when fixed (commit) or decided against (why).

## A. Home screen and sky (ui/today, sky/)

1. Dragging the sky after rotation / split screen / unfolding: `TodayScreen.kt` `pointerInput(rtl)` captures the first
   height, density, ambient and showScrubHint (scrubTo/release): detents and the disc's height no longer match the
   drawing; an old showScrubHint writes DataStore on every drag. Fix: rememberUpdatedState / key on height, ambient.
2. Clock set back while Today is open: `TodayViewModel.kt:102-110` `next = maxOf(..., last + 1000)` sleeps the size of
   the jump; countdown and sky frozen. Fix: reset `last` when now < last - 1000.
3. Rain animates every frame without limit (`CloudLayer.kt:220` RainLayer `while(true) withFrameNanos`), even scrolled
   away, and allocates gradients per draw. Fix: gate on visibility, ~30 fps, cache gradients.
4. The ambient 30 Hz clock (`LivingSky.kt:513`) runs under the real sky for the breathing ring and birds only. Lower it.
5. `TodayViewModel.refresh()` without try/finally: an exception leaves `refreshing` true for ever (no more automatic
   refreshes) and crashes through viewModelScope. Fix: try/catch/finally.
6. The locate answer is shown again when the tab is left and re-entered within 20 s (`Relocate.kt:227`). Fix: remember
   the last id shown in the view model.
7. Touch targets under 48 dp: row bell 44 dp (`TodayScreen.kt:1543`, `:1504`), PlaceRow 40/44 dp (`:1231`), the
   answer's Turn on 40 dp (`Relocate.kt:256`, `:280`), calendar day cells 44 dp (`CalendarPicker.kt:403`).
8. On DST days the cloud programme's hours drift up to an hour (`RealSkyFrame.of`, `SetClouds.mediumSkyState`:
   fractions × 24 of a 23/25-hour day). Cosmetic.
9. After EGL context loss, night-picture jobs already running deliver twice (`RealSkyEngine.kt:712-728`, `:1047`,
   `:1183`): nightLeft negative, a texture leaked, stars ready early. Fix: a generation counter.
10. `ShaderSky.kt` StarShaderCache: after a failed draw the triple buffer's turn can reach the bitmap on screen (one
    torn frame). Fix: advance only after a successful swap.
11. `PaintedLand.kt`: the 3-entry cache is insertion-ordered: dragging through the day evicts lights in use (the land
    blinks); one failed decode turns painted land off for the process. Fix: access order; retry once.
Suspicions: Relocator.run() has no catch (describe/saveAutomatic/`!!` can throw into container.scope, which has no
handler: crash); the real sky turned off after three starts killed before the first frame (`RealSky.kt` attempts);
state written during composition (SkyText.real, SunLift.skyline); `SkyDirector.yearPhase` on the UTC day.
Edge-line suspects (for the edge work): the cloud sets' ends (layer.frag `gone` fade vs the bitmap's outer columns);
`blur.frag` mode 0 clamps only the upper side while the blur targets use MIRRORED_REPEAT; `LivingSky.screenSky`
(L1118) stretching NX columns to w + 1; `ShaderSky.reducedLayer` ceil sizing; RainPainter's x range.
