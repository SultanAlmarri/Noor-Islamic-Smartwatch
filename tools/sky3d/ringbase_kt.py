"""Writes app/src/main/java/com/noor/app/adhan/RingBaseTables.kt from tools/sky3d/out/ringbase.json (tools/sky3d/ringbase.js).
Usage: python tools/sky3d/ringbase_kt.py. Standard library only."""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
SRC = os.path.join(ROOT, 'tools', 'sky3d', 'out', 'ringbase.json')
DST = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'noor', 'app', 'adhan', 'RingBaseTables.kt')


def rgb(c):
    r, g, b = (max(0, min(255, int(round(v)))) for v in c)
    return '0x%02X%02X%02X' % (r, g, b)


def table(rows):
    return 'intArrayOf(' + ', '.join(rgb(c) for c in rows) + ')'


def main():
    d = json.load(open(SRC))
    els, alts = d['els'], d['alts']
    out = []
    out.append('package com.noor.app.adhan\n')
    out.append('// Written by tools/sky3d/ringbase_kt.py from the bench\'s measurements (tools/sky3d/ringbase.js): do not edit by hand.')
    out.append('// What the ringing screen\'s scene itself shows (display sRGB, 0xRRGGBB), by the Sun\'s height [ELS], for its own sky')
    out.append('// under the scene (RingBase): the sky under a closed deck and under a high veil at the heights [ALTS], and each')
    out.append('// scenery\'s land near the horizon and at the foot of the screen, clear and under the deck.')
    out.append('internal object RingBaseTables {')
    out.append('    val ELS = doubleArrayOf(' + ', '.join('%s' % float(e) for e in els) + ')')
    out.append('    val ALTS = doubleArrayOf(' + ', '.join('%s' % float(a) for a in alts) + ')')
    out.append('    /** [ELS] x [ALTS]: the sky under a closed deck (lo_overcast). */')
    out.append('    val DECK = arrayOf(\n' + ',\n'.join('        ' + table(r) for r in d['deck']) + ',\n    )')
    out.append('    /** [ELS] x [ALTS]: the sky under a high veil of ice (hi_veil, its halo whole). */')
    out.append('    val VEIL = arrayOf(\n' + ',\n'.join('        ' + table(r) for r in d['veil']) + ',\n    )')
    out.append('    /** By land (assets/sky2/land/<id>): near the horizon, at the foot; then the same under the deck; each by [ELS]. */')
    out.append('    val LAND = mapOf(')
    for b, v in d['land'].items():
        out.append('        "%s" to arrayOf(%s, %s, %s, %s),' % (b, table(v['near']), table(v['foot']), table(v['nearOv']), table(v['footOv'])))
    out.append('    )')
    out.append('}')
    open(DST, 'w', newline='\n').write('\n'.join(out) + '\n')
    print('wrote', DST)


if __name__ == '__main__':
    main()
