"""(0.27) The horizon that is seen, for the sceneries whose far land closes the true horizon all across (the green
hills): the crest's height over the true horizon, in screen widths, at 41 even steps across the screen, smoothed over
SMOOTH of the width either side (a calm line for the Sun's path to rise and set on, not every bump of the crest).

    python3 tools/medium/rim.py        # prints the arrays for app/src/main/java/com/noor/app/sky/HorizonRim.kt

Medium: the painting's skyline (assets/medium/<id>/meta.json: heights over the horizon in picture widths, the picture
as wide as the screen), less the share of the width the painting is set lower by (PaintedLand.dropOf). High: the real sky's skyline (assets/sky2/land/<id>/land.json: tangents over the horizon, the
first strip on the left of the screen; times the lens, SunLift.FOCAL, they are screen widths).
HorizonRimTest recomputes these from the same files and fails if HorizonRim.kt no longer agrees with them."""
import json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
STEPS, SMOOTH, FOCAL = 41, 0.04, 1.15
# PaintedLand.dropOf: a painting set lower on the screen than painted, as a share of the width.
DROP = {"meadow": 0.04}


def resample(sky):
    """Even steps across the screen (u = i / (STEPS - 1)), each the mean of the skyline within SMOOTH either side."""
    n = len(sky)
    out = []
    for i in range(STEPS):
        u = i / (STEPS - 1)
        a, b = max(0, int((u - SMOOTH) * n)), min(n, int((u + SMOOTH) * n) + 1)
        out.append(round(sum(sky[a:b]) / (b - a), 4))
    return out


def medium(sid):
    sky = json.load(open(os.path.join(ROOT, "app/src/main/assets/medium", sid, "meta.json")))["skyline"]
    return resample([max(0.0, v - DROP.get(sid, 0.0)) for v in sky])


def high(sid):
    # (0.30) In the picture's order: the renderer draws it as it is, its first strip on the left of the screen (until
    # 0.29 this was reversed, and the green hills' path stood on their crest mirrored).
    sky = json.load(open(os.path.join(ROOT, "app/src/main/assets/sky2/land", sid, "land.json")))["skyline"]
    return resample([max(0.0, v) * FOCAL for v in sky])


if __name__ == "__main__":
    for name, arr in [("MEADOW_MEDIUM", medium("meadow")), ("MEADOW_HIGH", high("meadow")), ("DUNES_HIGH", high("dunes"))]:
        print(f"    val {name} = floatArrayOf({', '.join(f'{v}f' for v in arr)})")
