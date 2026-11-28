"""(0.27) The medium graphics' Ocean, re-packed from the owner's chosen painting (HANDOVER 33: "the Ocean style 4 without
the distant land") so that it looks out to sea as the high graphics' Ocean does, and so that its waves can move.

    python3 tools/medium/ocean.py            # reads tools/medium/ocean_src/<state>.webp, writes app/src/main/assets/medium/ocean/

The owner, 28 November 2026: "in the medium setting, the ocean scenery, the waves don't work. I want the waves to work.
... ocean orientation is different, like the camera angle. I want them to have the same camera angle but keep the exact
same style."

- **The camera.** The painting looked along the beach to the left: its shoreline and its waves ran to a vanishing point on
  the horizon 0.84 of the width left of the middle, the sand on the left and in front. The high graphics' Ocean (baked in
  Blender, land.json `shore`) looks out to sea with the beach on the right: its shoreline runs to a point 0.72 of the
  width right of the middle and meets the middle of the view 56 dp under the horizon. The painting seen in a mirror is
  that view: its vanishing point 0.84 of the width right of the middle, its water's edge 52 dp under the horizon in the
  middle (at 412 dp). So each light is the mirror image of the painting, the morning's and the evening's lights swapped
  (the low Sun on the left is the mirror of the low Sun on the right). Nothing of the painting is redrawn but its sea.
- **The sea.** The painted waves were part of the picture and could not move. The sea between the far band at the
  horizon (kept as painted, with the Sun's and the moon's glitter) and the water's edge is painted again from the
  painting's own colours: for each line of the sea (the lines that run to the vanishing point, each one distance out),
  the painting's own median colour along it, without the white of its foam, and the short light strokes of its open water.
  The phone draws the waves on it, moving, in the painting's manner (PaintedSea.kt): their colours, taken here from the
  painting in each light, are in meta.json, with the sea's geometry.

The originals (tools/medium/ocean_src) are the seven pictures as packed in 0.22 (assets/medium/ocean at 9bd364b).
"""
import json, os, sys
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
SRC = os.path.join(os.path.dirname(os.path.abspath(__file__)), "ocean_src")
DST = os.path.join(ROOT, "app/src/main/assets/medium/ocean")
STATES = ["night", "twilight", "golden_left", "day_left", "noon", "day_right", "golden_right"]
MIRROR = {"golden_left": "golden_right", "golden_right": "golden_left", "day_left": "day_right", "day_right": "day_left"}
W, H, HZ = 1080, 1440, 900


def load(state):
    """The painting's light that, seen in a mirror, is [state]: mirrored, as float RGBA 0..1."""
    im = Image.open(os.path.join(SRC, MIRROR.get(state, state) + ".webp")).convert("RGBA").transpose(Image.FLIP_LEFT_RIGHT)
    return np.asarray(im).astype(np.float64) / 255.0


def water_edge(a):
    """Rows where the sea ends on the wet sand, per column (the first run of sand-grey under the water)."""
    rgb = a[:, :, :3]
    r, g, b = rgb[:, :, 0], rgb[:, :, 1], rgb[:, :, 2]
    sea = (b - r > 0.08) | ((r > 0.85) & (g > 0.85) & (b > 0.85))          # blue water or white foam
    edge = np.zeros(W)
    for x in range(W):
        col = sea[HZ + 2:HZ + 400, x]
        # the last sea pixel of the first long run of sea pixels from the horizon down
        rows = np.where(col)[0]
        last = 0
        for y in rows:
            if y - last > 6 and last > 0: break
            last = y
        edge[x] = HZ + 2 + last + 1
    return edge


def fit_vp(edge):
    """The water's edge as a straight line through the horizon: its vanishing point x and its slope (rows per px)."""
    xs = np.arange(40, W - 40)
    m, c = np.polyfit(xs, edge[xs], 1)              # row = m x + c
    xv = (HZ - c) / m                                # where it meets the horizon
    return xv, m


def main():
    noon = load("noon")
    edge = water_edge(noon)
    xv, m = fit_vp(edge)
    # q: rows under the horizon per px towards the vanishing point; the water's edge is q_edge.
    q_edge = -m if xv > W else m
    xs = np.arange(W)[None, :].astype(np.float64)
    ys = np.arange(H)[:, None].astype(np.float64)
    q = (ys - HZ) / (xv - xs)                         # (rows under the horizon) / (px to the vanishing point)
    print(f"vanishing point x {xv:.0f} px ({(xv - W / 2) / W:+.3f} of the width from the middle), water's edge q {q_edge:.4f}"
          f" ({q_edge * (xv - W / 2):.0f} px under the horizon in the middle)")
    edge_line = HZ + q_edge * (xv - np.arange(W))
    # The far band, kept as painted: down to where the painting's first white foam begins.
    white_q = []
    for st in STATES:
        a = load(st)
        lum = a[:, :, :3].mean(axis=2)
        sat = a[:, :, :3].max(axis=2) - a[:, :, :3].min(axis=2)
        foam = (lum > 0.8) & (sat < 0.12) & (ys > HZ + 3) & (ys < edge_line[None, :] - 3)
        if foam.any(): white_q.append(np.percentile(q[foam], 1))
    q_far = min(white_q) * 0.9
    print(f"far band kept to q {q_far:.4f} ({q_far * (xv - W / 2):.0f} px in the middle)")

    meta = json.load(open(os.path.join(DST, "meta.json")))
    colors = {}
    NB = 240
    for st in STATES:
        a = load(st)
        rgb = a[:, :, :3]
        lum = rgb.mean(axis=2); sat = rgb.max(axis=2) - rgb.min(axis=2)
        inside = (ys >= HZ + 1) & (ys < edge_line[None, :] - 1) & (np.arange(W)[None, :] >= 0)
        foam = (lum > 0.78) & (sat < 0.16)
        # The base colour of each line of the sea: the painting's median along it, without the foam.
        qn = np.clip(q / q_edge, 0, 1)
        bins = np.minimum((qn * NB).astype(int), NB - 1)
        base = np.zeros((NB, 3)); light = np.zeros((NB, 3))
        for k in range(NB):
            sel = inside & ~foam & (bins == k)
            if sel.sum() < 20:
                base[k] = base[k - 1] if k else rgb[HZ + 2, W // 2]; light[k] = light[k - 1] if k else base[k]; continue
            px = rgb[sel]
            base[k] = np.median(px, axis=0)
            l = px.mean(axis=1)
            light[k] = np.median(px[l >= np.percentile(l, 85)], axis=0)
        # Smooth across lines: a running median over an eighth of the sea takes out the lines the painted crests left in the
        # medians (their foam is off-white in a low light); then a short box takes out the steps of a bin.
        def runmed(v, n):
            p = np.pad(v, n, mode="edge")
            return np.array([np.median(p[i:i + 2 * n + 1]) for i in range(len(v))])
        ker = np.ones(9) / 9
        for c in range(3):
            base[:, c] = np.convolve(np.pad(runmed(base[:, c], 15), 4, mode="edge"), ker, mode="valid")
            light[:, c] = np.convolve(np.pad(runmed(light[:, c], 15), 4, mode="edge"), ker, mode="valid")
        sea = base[bins]
        # The open water's short light strokes along the lines (as painted: thin, a few px long far off, longer near).
        rng = np.random.default_rng(27)
        strokes = np.zeros((H, W), bool)
        for _ in range(320):
            qq = q_far + (0.75 * q_edge - q_far) * rng.random() ** 1.4
            x0 = rng.uniform(-40, W)
            ln = 6 + 70 * (qq / q_edge) ** 1.3 * rng.uniform(0.5, 1.4)
            th = 1 if qq < 0.5 * q_edge else 2
            for x in range(int(x0), int(x0 + ln)):
                if 0 <= x < W:
                    y = int(round(HZ + qq * (xv - x)))
                    strokes[y:y + th, x] = True
        sea = np.where(strokes[:, :, None], light[bins] * 0.5 + sea * 0.5, sea)
        # Where it is drawn: the sea under the far band, down to the water's edge; the far band blends in over 3 px.
        out = a.copy()
        t = np.clip((q - q_far) / (3.0 / max(1.0, xv - W / 2)), 0, 1)
        region = inside & (q > q_far)
        out[:, :, :3] = np.where(region[:, :, None], rgb * (1 - t[:, :, None]) + sea * t[:, :, None], rgb)
        img = Image.fromarray((np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8), "RGBA")
        img.save(os.path.join(DST, st + ".webp"), "WEBP", quality=90, alpha_quality=90, method=6)
        # The waves' colours in this light: foam, the face of a breaking wave (the painting's turquoise), the shade under a crest.
        fsel = inside & foam & (q > q_far)
        # (At night the painting's foam is not white: its lightest strokes in the sea are.)
        if fsel.sum() > 50: foam_c = np.median(rgb[fsel], axis=0)
        else:
            sea_px = rgb[inside & (q > q_far)]; sl0 = sea_px.mean(axis=1)
            foam_c = np.median(sea_px[sl0 >= np.percentile(sl0, 99)], axis=0)
        g, b, r = rgb[:, :, 1], rgb[:, :, 2], rgb[:, :, 0]
        tsel = inside & ~foam & (g - r > 0.2) & (np.abs(g - b) < 0.12) & (q > 0.5 * q_edge)
        face_c = np.median(rgb[tsel], axis=0) if tsel.sum() > 50 else base[int(0.8 * NB)]
        ssel = inside & ~foam & (q > q_far) & (q < 0.7 * q_edge)
        sl = lum[ssel]
        shade_c = np.median(rgb[ssel][sl <= np.percentile(sl, 12)], axis=0)
        wet = rgb[(ys > edge_line[None, :] + 4) & (ys < edge_line[None, :] + 14)].reshape(-1, 3)
        colors[st] = {"foam": [round(v, 3) for v in foam_c], "face": [round(v, 3) for v in face_c],
                      "shade": [round(v, 3) for v in shade_c], "wet": [round(v, 3) for v in np.median(wet, axis=0)]}
        print(st, colors[st])
    meta["sea"] = {"vp": round(xv / W, 4), "edge": round(q_edge, 5), "far": round(q_far, 5), "colors": colors}
    # (The land's outline, the skyline, is the sea's level horizon: all zero, the same mirrored.)
    json.dump(meta, open(os.path.join(DST, "meta.json"), "w"))
    print("written", DST)


if __name__ == "__main__":
    main()
