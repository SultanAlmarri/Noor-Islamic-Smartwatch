#!/usr/bin/env python3
"""Are two sets of rendered pictures the same? (0.33, the proof that an optimisation changed nothing on screen.)

The phone app's render tests write PNGs (app/build/screenshots, design, cards, compat, widgets). Run them on the code
before a change and on the code after it, keep both folders, and compare:

    tools/perf/same_pictures.py <before dir> <after dir> [--show N]

For every PNG found under either folder (by its path below the folder): the same bytes; if not, the same pixels (two
encodings of one picture); if not, how many pixels differ and by how much at most. A picture in only one of the two
folders is listed. Exit status 0 when every picture is in both and has the same pixels, 1 otherwise.

Needs Pillow and NumPy (pip install pillow numpy). Software renders compared with software renders: this says the
drawing code draws the same, not how a phone's GPU shows it.
"""
import sys
from pathlib import Path


def pngs(root: Path):
    return {p.relative_to(root).as_posix(): p for p in sorted(root.rglob("*.png"))}


def main(argv):
    show = 40
    args = [a for a in argv[1:] if not a.startswith("--")]
    if "--show" in argv:
        show = int(argv[argv.index("--show") + 1])
        args = [a for a in args if a != str(show)]
    if len(args) != 2:
        print(__doc__)
        return 2
    before, after = Path(args[0]), Path(args[1])
    a, b = pngs(before), pngs(after)
    names = sorted(set(a) | set(b))
    same_bytes = same_pixels = 0
    different, only = [], []
    for n in names:
        if n not in a or n not in b:
            only.append((n, "after" if n in b else "before"))
            continue
        if a[n].read_bytes() == b[n].read_bytes():
            same_bytes += 1
            continue
        import numpy as np
        from PIL import Image
        x = np.asarray(Image.open(a[n]).convert("RGBA")).astype(np.int16)
        y = np.asarray(Image.open(b[n]).convert("RGBA")).astype(np.int16)
        if x.shape != y.shape:
            different.append((n, "sizes %s and %s" % (x.shape[1::-1], y.shape[1::-1])))
            continue
        d = np.abs(x - y).max(axis=2)
        if not d.any():
            same_pixels += 1
            continue
        count = int((d > 0).sum())
        different.append((n, "%d of %d pixels differ (%.3f%%), by %d of 255 at most" % (count, d.size, 100.0 * count / d.size, int(d.max()))))
    print("%d pictures compared: %d the same bytes, %d the same pixels in another encoding, %d different; %d in only one folder"
          % (len(names) - len(only), same_bytes, same_pixels, len(different), len(only)))
    for n, why in different[:show]:
        print("  DIFFERENT %s: %s" % (n, why))
    if len(different) > show:
        print("  ... and %d more" % (len(different) - show))
    for n, where in only[:show]:
        print("  ONLY %s: %s" % (where, n))
    return 0 if not different and not only else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
