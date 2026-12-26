#!/usr/bin/env python3
"""(0.33) world.bin's columns: read (NWP1 or NWP2), write (NWP2), and the digest the app's reader is held to.

NWP1 (0.9.7 to 0.32) stored every number column as varints; NWP2 (0.33) stores the same values, the large columns as
byte planes (the lowest byte of every row, then the next byte of every row, ...), which deflate packs about 0.9 MB
smaller (9.08 MB -> 8.2 MB with zopfli). Nothing else differs: the same places, in the same order, with the same values.

  "NWP2"
  strings zones, admins, adminNames, adminNamesAr     (as NWP1)
  varint  n
  strings names[n], namesAr[n]                        (as NWP1)
  lat[n], lon[n]   3 planes each: zigzag deltas, 1e-4 degree
  admin[n]         varints: zigzag deltas of the region index (as NWP1)
  pop[n]           4 planes
  zone[n]          varints (as NWP1)
  elev[n]          2 planes: zigzag metres
  kind[n]          1 byte each

usage:
  worldbin.py convert <world.bin> <out.bin>   re-encodes as NWP2 (gzip by zopfli when it is installed), checks the digest
  worldbin.py digest <world.bin>              prints the CRC-32 that WorldPlaces.digest() computes (WorldBinTest)
"""
import gzip, struct, sys, zlib

STRING_BLOCKS = ('zones', 'admins', 'adminNames', 'adminNamesAr')
PLANES = {'lat': 3, 'lon': 3, 'pop': 4, 'elev': 2}


def _varint(d, p):
    v = s = 0
    while True:
        b = d[p]; p += 1; v |= (b & 0x7f) << s; s += 7
        if b < 0x80:
            return v, p


def _put_varint(out, v):
    while v >= 0x80:
        out.append((v & 0x7f) | 0x80); v >>= 7
    out.append(v)


def read_raw(d):
    """The stored columns of an uncompressed world.bin, as stored (zigzag and deltas not undone): dict of lists/bytes."""
    magic = d[:4]
    if magic not in (b'NWP1', b'NWP2'):
        raise ValueError('not Noor world places')
    p = 4; c = {}
    for k in STRING_BLOCKS:
        m, p = _varint(d, p); c[k] = d[p:p + m]; p += m
    n, p = _varint(d, p); c['n'] = n
    for k in ('names', 'namesAr'):
        m, p = _varint(d, p); c[k] = d[p:p + m]; p += m
    for k in ('lat', 'lon', 'admin', 'pop', 'zone', 'elev', 'kind'):
        if magic == b'NWP2' and k in PLANES:
            nb = PLANES[k]; a = [0] * n
            for j in range(nb):
                plane = d[p + j * n:p + (j + 1) * n]
                for i, x in enumerate(plane):
                    a[i] |= x << (8 * j)
            p += nb * n; c[k] = a
        elif magic == b'NWP2' and k == 'kind':
            c[k] = list(d[p:p + n]); p += n
        else:
            a = [0] * n
            for i in range(n):
                a[i], p = _varint(d, p)
            c[k] = a
    if p != len(d):
        raise ValueError('trailing bytes')
    return c


def write_nwp2(c):
    """Uncompressed NWP2 bytes of stored columns (as read_raw gives them, or as build_world.py makes them)."""
    o = bytearray(b'NWP2')
    for k in STRING_BLOCKS:
        _put_varint(o, len(c[k])); o += c[k]
    n = c['n']; _put_varint(o, n)
    for k in ('names', 'namesAr'):
        _put_varint(o, len(c[k])); o += c[k]
    for k in ('lat', 'lon', 'admin', 'pop', 'zone', 'elev', 'kind'):
        a = c[k]
        if len(a) != n:
            raise ValueError(k)
        if k in PLANES:
            nb = PLANES[k]
            if min(a) < 0 or max(a) >= 1 << (8 * nb):
                raise ValueError(f'{k} does not fit {nb} bytes')
            for j in range(nb):
                o += bytes((x >> (8 * j)) & 255 for x in a)
        elif k == 'kind':
            if min(a) < 0 or max(a) > 127:
                raise ValueError(k)
            o += bytes(a)
        else:
            for x in a:
                _put_varint(o, x)
    return bytes(o)


def digest(c):
    """CRC-32 of the decoded places in the order of WorldPlaces.digest()."""
    def unzig(v): return (v >> 1) ^ -(v & 1)
    def short(v): return max(-32768, min(32767, v))
    def cum(a):
        out, s = [], 0
        for v in a:
            s += unzig(v); out.append(s)
        return out
    def i32(v): return ((v + 2 ** 31) % 2 ** 32) - 2 ** 31
    crc = 0
    for k in STRING_BLOCKS:
        crc = zlib.crc32(c[k], crc)     # joined by '\n' as stored
    crc = zlib.crc32(c['names'] + b'\n', crc); crc = zlib.crc32(c['namesAr'] + b'\n', crc)
    cols = [cum(c['lat']), cum(c['lon']), [short(v) for v in cum(c['admin'])], [i32(v) for v in c['pop']],
            [short(v) for v in c['zone']], [short(unzig(v)) for v in c['elev']], [((v + 128) % 256) - 128 for v in c['kind']]]
    for col in cols:
        crc = zlib.crc32(struct.pack(f'<{len(col)}i', *col), crc)
    return crc


def gzip_best(raw, zipalign=None):
    """gzip of the bytes, by zopfli when it is installed (pip install zopfli: about 4% smaller, same contents), else by the
    zopfli in the Android SDK's [zipalign] (its path, 26 December 2026: the same bytes, nothing to install), else level 9."""
    try:
        import zopfli.gzip
        return zopfli.gzip.compress(raw, numiterations=15, blocksplitting=True)
    except ImportError:
        return _by_zipalign(raw, zipalign) if zipalign else gzip.compress(raw, compresslevel=9, mtime=0)


def _by_zipalign(raw, zipalign):
    """The deflate stream zipalign -z makes of [raw] in a zip, in gzip's own head and tail."""
    import os, subprocess, tempfile, zipfile
    with tempfile.TemporaryDirectory() as d:
        a, b = os.path.join(d, 'a.zip'), os.path.join(d, 'b.zip')
        with zipfile.ZipFile(a, 'w') as z:
            z.writestr(zipfile.ZipInfo('x'), raw, zipfile.ZIP_DEFLATED)
        subprocess.run([zipalign, '-z', '4', a, b], check=True)
        with zipfile.ZipFile(b) as z:
            i = z.getinfo('x')
        data = open(b, 'rb').read()
        start = i.header_offset + 30 + sum(struct.unpack_from('<HH', data, i.header_offset + 26))
        return b'\x1f\x8b\x08\0\0\0\0\0\x02\x03' + data[start:start + i.compress_size] + struct.pack('<II', zlib.crc32(raw), len(raw) & 0xffffffff)


def main(argv):
    if len(argv) == 2 and argv[0] == 'digest':
        print(digest(read_raw(gzip.decompress(open(argv[1], 'rb').read()))))
    elif len(argv) == 3 and argv[0] == 'convert':
        c = read_raw(gzip.decompress(open(argv[1], 'rb').read()))
        raw = write_nwp2(c)
        back = read_raw(raw)
        if digest(back) != digest(c) or any(back[k] != c[k] for k in c):
            raise SystemExit('re-encoding changed the places')
        out = gzip_best(raw)
        if gzip.decompress(out) != raw:
            raise SystemExit('gzip round trip failed')
        open(argv[2], 'wb').write(out)
        print(f'{c["n"]} places, digest {digest(c)}: {argv[2]} {len(out)} bytes')
    else:
        raise SystemExit(__doc__)


if __name__ == '__main__':
    main(sys.argv[1:])
