#!/usr/bin/env python3
"""(0.33) Proves that the assets made smaller in 0.33 read exactly as those of a reference commit (default: 0.32.0).

Compares, for each file, the reference version (from git) with the working tree:
  - gzip data files: the decompressed bytes (world.bin: the decoded places instead, NWP1 -> NWP2, tools/geo/worldbin.py);
  - the land's distance pictures (g.png; g.webp since 0.35): every pixel of every channel, and the PNG header (size,
    depth, colour type) while they are PNGs.
Prints one line per file and exits non-zero on any difference.

usage (from the repository root): python3 tools/size/verify_same.py [<commit>]     (needs pillow, numpy)
"""
import gzip, io, os, subprocess, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
REF = '9a1e6781'    # Release 0.32.0
LANDS = ['arctic', 'canyon', 'dunes', 'meadow', 'ocean', 'pnw']


def old(commit, path):
    return subprocess.run(['git', '-C', ROOT, 'show', f'{commit}:{path}'], check=True, capture_output=True).stdout


def main(commit):
    import numpy as np
    from PIL import Image
    sys.path.insert(0, os.path.join(ROOT, 'tools', 'geo'))
    import worldbin
    bad = 0

    def report(path, same, a, b):
        nonlocal bad
        bad += not same
        print(f'{"same" if same else "DIFFERENT"}  {path}: {len(a)} -> {len(b)} bytes')

    for path in ['app/src/main/assets/tzmap.bin', 'shared/src/main/assets/gazetteer.bin']:
        a, b = old(commit, path), open(os.path.join(ROOT, path), 'rb').read()
        report(path, gzip.decompress(a) == gzip.decompress(b), a, b)
    path = 'app/src/main/assets/world.bin'
    # (0.35) world.bin was removed from the phone (the owner: the app is large enough); compared only where it is still there.
    if os.path.exists(os.path.join(ROOT, path)):
        a, b = old(commit, path), open(os.path.join(ROOT, path), 'rb').read()
        ca, cb = worldbin.read_raw(gzip.decompress(a)), worldbin.read_raw(gzip.decompress(b))
        report(path, all(ca[k] == cb[k] for k in ca) and worldbin.digest(ca) == worldbin.digest(cb), a, b)
    for land in LANDS:
        path = f'app/src/main/assets/sky2/land/{land}/g.png'
        a = old(commit, path)
        # (0.35: the working tree's picture is a lossless g.webp; then the pixels are compared, read as 8-bit RGB.)
        now = path if os.path.exists(os.path.join(ROOT, path)) else path[:-4] + '.webp'
        b = open(os.path.join(ROOT, now), 'rb').read()
        pa, pb = np.asarray(Image.open(io.BytesIO(a)).convert('RGB')), np.asarray(Image.open(io.BytesIO(b)).convert('RGB'))
        header = a[12:29] == b[12:29] if now == path else True
        report(now, header and pa.shape == pb.shape and bool((pa == pb).all()), a, b)
    if bad:
        raise SystemExit(f'{bad} file(s) differ')


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else REF)
