#!/usr/bin/env python3
"""(0.33) Packs the APKs' lossless assets smaller without changing what the apps read from them, and proves it.

  - The gzip data files (app/src/main/assets/tzmap.bin, shared/src/main/assets/gazetteer.bin; world.bin until 0.34): gzip again
    by zopfli (a slower, better deflate; any gzip reader reads it). The file is replaced only if its decompressed bytes
    are byte for byte the same and it is smaller. (tools/geo/build_*.py already write them this way when zopfli is
    installed.)
  - The distance pictures of the real sky (app/src/main/assets/sky2/land/*/g.webp). tools/scenery/bake.py writes them
    as g.png through Blender; (0.35) this turns each g.png into a LOSSLESS WebP (VP8L, libwebp's slowest, best effort,
    `exact`), about a fifth smaller than the best PNG (0.33 had packed the PNGs with oxipng), and removes the PNG. It
    writes the WebP only if its decoded pixels are identical to the PNG's (every channel, every pixel) and the file is
    a lossless WebP. The app (RealSkyEngine.want), the bench (bench.js) and SunSkylineTest read g.webp.

Run it after making any of these files again:  pip install zopfli pillow numpy
  python3 tools/size/shrink_assets.py            (from the repository root; prints what it saved)
  python3 tools/size/shrink_assets.py --check    (changes nothing; fails if a file would still shrink by over 1%)
"""
import glob, gzip, os, struct, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
GZ = ['app/src/main/assets/tzmap.bin', 'shared/src/main/assets/gazetteer.bin']  # (0.35: world.bin removed from the phone)
LANDS = 'app/src/main/assets/sky2/land/*/'


def lossless_webp(d):
    """True if `d` is a WebP whose picture is stored losslessly (a VP8L chunk, no lossy VP8 one)."""
    if d[:4] != b'RIFF' or d[8:12] != b'WEBP':
        return False
    kinds, p = set(), 12
    while p + 8 <= len(d):
        t, n = d[p:p + 4], struct.unpack('<I', d[p + 4:p + 8])[0]
        kinds.add(t); p += 8 + n + (n & 1)
    return b'VP8L' in kinds and b'VP8 ' not in kinds


def pixels(d):
    import io
    import numpy as np
    from PIL import Image
    im = Image.open(io.BytesIO(d))
    return im.mode, np.asarray(im.convert('RGB'))


def same_pixels(a, b):
    """The same size and every channel of every pixel the same, read as 8-bit RGB (the pictures have no alpha)."""
    (ma, pa), (mb, pb) = pixels(a), pixels(b)
    return ma == 'RGB' and mb == 'RGB' and pa.shape == pb.shape and bool((pa == pb).all())


def to_webp(d):
    """A PNG or WebP picture as a lossless WebP (libwebp: quality 100 = the most effort, method 6, exact)."""
    import io
    from PIL import Image
    im = Image.open(io.BytesIO(d))
    if im.mode != 'RGB':
        raise SystemExit(f'expected an 8-bit RGB picture, found {im.mode}')
    b = io.BytesIO()
    im.save(b, 'WEBP', lossless=True, quality=100, method=6, exact=True)
    return b.getvalue()


def distance_pictures(check):
    """g.png -> g.webp (lossless), or a g.webp packed again if that is smaller. Returns (bytes saved, files to do)."""
    saved, todo = 0, []
    for d in sorted(glob.glob(os.path.join(ROOT, LANDS))):
        png, webp = os.path.join(d, 'g.png'), os.path.join(d, 'g.webp')
        src = png if os.path.exists(png) else webp if os.path.exists(webp) else None
        if src is None:
            continue
        rel = os.path.relpath(src, ROOT)
        a = open(src, 'rb').read()
        o = to_webp(a)
        if not (lossless_webp(o) and same_pixels(a, o)):
            raise SystemExit(f'{rel}: the WebP would not read the same; left as it is')
        if src == png:
            print(f'{rel}: {len(a)} -> g.webp {len(o)} ({len(a) - len(o):+d})')
            if check:
                todo.append(rel)
            else:
                open(webp, 'wb').write(o); os.remove(png); saved += len(a) - len(o)
        elif not lossless_webp(a):
            raise SystemExit(f'{rel}: not a lossless WebP: make it again from the bake\'s g.png')
        elif len(o) < len(a):
            print(f'{rel}: {len(a)} -> {len(o)} ({len(a) - len(o):+d})')
            if check and len(a) - len(o) > len(a) // 100:
                todo.append(rel)
            elif not check:
                open(webp, 'wb').write(o); saved += len(a) - len(o)
        else:
            print(f'{rel}: {len(a)} (already as small)')
    return saved, todo


def smaller_gz(d):
    sys.path.insert(0, os.path.join(ROOT, 'tools', 'geo'))
    from worldbin import gzip_best
    return gzip_best(gzip.decompress(d))


def main(check):
    saved, todo = 0, []
    jobs = [(p, smaller_gz, lambda a, b: gzip.decompress(a) == gzip.decompress(b)) for p in GZ]
    for rel, shrink, same in jobs:
        path = os.path.join(ROOT, rel)
        if not os.path.exists(path):
            continue                                            # (a data file the app no longer carries)
        d = open(path, 'rb').read()
        o = shrink(d)
        if not same(d, o):
            raise SystemExit(f'{rel}: the smaller file would not read the same; left as it is')
        gain = len(d) - len(o)
        print(f'{rel}: {len(d)} -> {len(o)} ({gain:+d})' if gain > 0 else f'{rel}: {len(d)} (already as small)')
        if gain > 0:
            if check:
                if gain > len(d) // 100:
                    todo.append(rel)
            else:
                open(path, 'wb').write(o); saved += gain
    more, also = distance_pictures(check)
    saved += more; todo += also
    if check and todo:
        raise SystemExit('not packed yet: ' + ', '.join(todo))
    print(f'saved {saved} bytes')


if __name__ == '__main__':
    main('--check' in sys.argv[1:])
