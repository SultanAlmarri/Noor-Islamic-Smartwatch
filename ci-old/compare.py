# compare.py <before> <after>: on GitHub's machine: two runs' reports side by side
import os, sys, xml.etree.ElementTree as ET
def read(folder):
    r = {}
    for part in sorted(os.listdir(folder)):
        for d, _, fs in os.walk(os.path.join(folder, part)):
            for f in fs:
                if f.startswith('TEST-') and f.endswith('.xml'):
                    e = ET.parse(os.path.join(d, f)).getroot(); bad = []
                    for c in e.iter('testcase'):
                        for x in list(c.findall('failure')) + list(c.findall('error')): bad.append((c.get('name'), x.text or ''))
                    r[e.get('name')] = (part, float(e.get('time')), int(e.get('tests')), bad, {c.get('name'): float(c.get('time')) for c in e.iter('testcase')})
    return r
a, b = read(sys.argv[1]), read(sys.argv[2])
short = lambda c: c.replace('com.noor.', '')
print(f"SUM before {sum(x[1] for x in a.values()):.0f} s in {len(a)} classes, {sum(x[2] for x in a.values())} tests; after {sum(x[1] for x in b.values()):.0f} s in {len(b)} classes, {sum(x[2] for x in b.values())} tests")
for n, r in (('before', a), ('after', b)):
    for p in sorted({x[0] for x in r.values()}): print(f"SUM {n} {p}: {sum(x[1] for x in r.values() if x[0] == p):.0f} s")
ta = {(c, t) for c, x in a.items() for t in x[4]}; tb = {(c, t) for c, x in b.items() for t in x[4]}
print('ONLY before:', sorted(ta - tb)[:20], '\nONLY after:', sorted(tb - ta)[:20])
for n, r in (('before', a), ('after', b)):
    for c, x in r.items():
        for t, m in x[3]: print(f"RED {n} {short(c)}.{t} ({x[0]}, {x[1]:.1f} s)\n" + '\n'.join('RED    ' + l[:210] for l in m.split('\n')[:42]))
both = sorted(set(a) & set(b), key=lambda c: a[c][1] - b[c][1])
print('SLOWER by class (before, after):')
for c in both[:40]: print(f"SLOW {a[c][1]:7.1f} {b[c][1]:7.1f}  {short(c)} ({a[c][0]}, {b[c][0]})")
print('LONGEST now:')
for c in sorted(b, key=lambda c: -b[c][1])[:30]: print(f"LONG {b[c][1]:7.1f}  before {a[c][1] if c in a else 0:7.1f}  {short(c)} ({b[c][0]})")
import collections
g = collections.defaultdict(list)
for c in both:
    if a[c][1] > 5: g[b[c][0]].append(b[c][1] / a[c][1])
for p in sorted(g): v = sorted(g[p]); print(f"RATIO {p}: after/before middle {v[len(v)//2]:.2f} of {len(v)} classes over 5 s")
for c in sorted(b): print(f"SECONDS {c} {max(1, round(b[c][1]))} {round(a[c][1], 1) if c in a else '-'}")
