# The Moon at Medium and Low in 0.29: made as High makes it

The owner, 29 November 2026: "fix the moon on the medium and low settings. It looks so out of place and it looks so
unrealistic and weird. In the high setting it looks good, but in the medium and low setting it looks out of place and
weird." (The Moon page's part of 0.29 is in `MOON_PAGE_029_NOTES.md`.)

## What was wrong

0.27 (`MoonDisc.render`, still used by the Moon page) drew Low's and Medium's Moon as a picture of it: a photograph's
greys (dark, contrasty seas on a dull grey disc), opaque over the sky, with a hard edge, at 10 dp (half as large again as
High's), the same by day as by night; its glow one faint disc of colour. High's Moon (`scene.frag`'s `moonDisc` and the
glow in `heavens`, through `final.frag`'s filmic curve) is light: many times brighter than the night sky, its highlands
near white and its seas a soft grey after the curve, added to the sky (by day the blue shows through), with a soft limb
and a halo in three falls. Side by side on the bench (High) and in the design renders (Medium, Low) at the same moments,
the difference was plain.

## What 0.29 does (`ui/today/SkyMoon.kt`)

- **Size**: High's radius, 0.0135 rad in a camera of focal length 1.15 × the view's width: 0.0155 × the width
  (`SkyMoon.radiusPx`); `MoonLook.radius` carries it (times the true size against the mean) to the header's text shade
  and the tap on the Moon.
- **Light** (linear, per pixel): the albedo from NASA's map in absolute terms (`MoonFace.Map.mean` added), High's
  contrast ((face − 0.03) × 3.1), High's lighting (soft terminator, the full Moon flat-lit), High's exposure of it
  (1.2 + 4.2 × night), earthshine 0.03 × night on the dark part, a little of the air's warmth near the horizon.
- **On the sky**: what it adds on screen is the filmic curve (ACES, as `common.glsl`) of the sky's light plus the
  Moon's, less the sky's alone. The sky's light is read from the colours the sky is drawn in round it
  (`SkyMoon.skyOf(zenith, mid)`, the curve undone): a guess from the hour made the twilight sky far too bright and the
  Moon in it too faint. Drawn as two pictures: the shade (the sky and its stars hidden behind the disc at night, 0.85 ×
  night, as High) and the light, added (`BlendMode.Plus`). `SkyMoonPainter` remakes them only when they would change.
- **Halo**: High's e^(−θ/0.022) + e^(−θ/0.09) + e^(−θ/0.30) in a cool white, as added light, out to 34 radii, as
  strong as the Moon is lit, visible and the night dark. Through Medium's clouds the aureole on the cloud is the same
  halo, stronger where the cloud catches the light (`drawMoonOverClouds`).
- Unchanged: its place, phase, the tilt of its lit side, its face and libration (all exact, `docs/MOON_027_NOTES.md`),
  and how it shows through clouds.

## Tested, and how

Software renders only (Robolectric's native graphics), not a phone. `MoonDesignTest` (the Moon at Medium and Low at
six moments) and `MoonSeenTest` (twilight and night: a Moon up and in front of the land must be seen; behind a thick
cloud it must light it; the disc now measured at its drawn size) pass. Compared by eye with High on the design bench
(`tools/sky3d`, WebGL) at the same moments: the same size, brightness and halo.
