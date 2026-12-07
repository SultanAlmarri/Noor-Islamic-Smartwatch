#!/usr/bin/env python3
"""(0.33) Packs the APKs' lossless assets smaller without changing what the apps read from them, and proves it.

  - The gzip data files (app/src/main/assets/tzmap.bin, shared/src/main/assets/gazetteer.bin; world.bin until 0.34): gzip again
    by zopfli (a slower, better deflate; any gzip reader reads it). The file is replaced only if its decompressed bytes
    are byte for byte the same and it is smaller. (tools/geo/build_*.py already write them this way when zopfli is
    installed.)
  - The distance pictures of the real sky (app/src/main/assets/sky2/land/*/g.png, written by tools/scenery/bake.py
    through Blender, which compresses PNG poorly): optimised by oxipng with every reduction off, so each stays an 8-bit
    RGB, non-interlaced PNG with the same chunks (SunSkylineTest's own reader needs that); replaced only if the decoded
    pixels are identical (every channel, every pixel) and it is smaller.

Run it after making any of these files again:  pip install zopfli pyoxipng pillow numpy
  python3 tools/size/shrink_assets.py            (from the repository root; prints what it saved)
  python3 tools/size/shrink_assets.py --check    (changes nothing; fails if a file would still shrink by over 1%)
"""
import glob, gzip, os, struct, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
GZ = ['app/src/main/assets/tzmap.bin', 'shared/src/main/assets/gazetteer.bin']  # (0.35: world.bin removed from the phone)
PNGS = 'app/src/main/assets/sky2/land/*/g.png'


def chunks(d):
    out, p = [], 8
    while p < len(d):
        n, t = struct.unpack('>I4s', d[p:p + 8])
        out.append((t, d[p + 8:p + 8 + n])); p += 12 + n
    return out


def png_same(a, b):
    """Same header, same ancillary chunks in the same order, same pixels."""
    import io
    import numpy as np
    from PIL import Image
    ca, cb = chunks(a), chunks(b)
    if ca[0] != cb[0]:
        return False                                            # IHDR: size, depth, colour type, interlace
    anc = lambda cs: [c for c in cs if c[0] != b'IDAT']
    if anc(ca) != anc(cb):
        return False
    pa = np.asarray(Image.open(io.BytesIO(a))); pb = np.asarray(Image.open(io.BytesIO(b)))
    return pa.dtype == pb.dtype and pa.shape == pb.shape and bool((pa == pb).all())


def smaller_png(d):
    import oxipng
    return oxipng.optimize_from_memory(
        d, level=6, strip=oxipng.StripChunks.none(), optimize_alpha=False, interlace=None,
        bit_depth_reduction=False, color_type_reduction=False, palette_reduction=False, grayscale_reduction=False,
        deflate=oxipng.Deflaters.libdeflater(12))


def smaller_gz(d):
    sys.path.insert(0, os.path.join(ROOT, 'tools', 'geo'))
    from worldbin import gzip_best
    return gzip_best(gzip.decompress(d))


def main(check):
    saved, todo = 0, []
    jobs = [(p, smaller_gz, lambda a, b: gzip.decompress(a) == gzip.decompress(b)) for p in GZ]
    jobs += [(os.path.relpath(p, ROOT), smaller_png, png_same) for p in sorted(glob.glob(os.path.join(ROOT, PNGS)))]
    for rel, shrink, same in jobs:
        path = os.path.join(ROOT, rel)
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
    if check and todo:
        raise SystemExit('not packed yet: ' + ', '.join(todo))
    print(f'saved {saved} bytes')


if __name__ == '__main__':
    main('--check' in sys.argv[1:])
