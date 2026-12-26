# gaugeread.py <gauge.csv> <suites.txt> [cls]: work and waiting of every test class, by the settings tried
import sys, json, collections, statistics as S
W = {}; mach = []
for l in open(sys.argv[1], encoding='utf-8'):
    d = json.loads(l)
    if 'machine' in d: mach = d['machine']
    else: W[d['n']] = d
rows = []
for l in open(sys.argv[2], encoding='utf-8', errors='replace'):
    f = l.strip().split('|')
    if len(f) < 8 or not f[2].startswith('Gradle Test Executor '): continue
    n = int(f[2].split()[-1]); w = W.get(n)
    if not w: print('no gauge for', f[3]); continue
    s, e = int(f[4]) / 1000, int(f[5]) / 1000
    # what the JVM used until the class began, and after it ended
    def used(t):
        v = 0.0
        for dt, c in w['series']:
            if w['start'] + dt <= t: v = c
        return v
    idle_in = 0.0; p = None
    for dt, c in w['series']:
        t = w['start'] + dt
        if p and s <= p[0] and t <= e + 0.6 and (c - p[1]) < 0.10 * (t - p[0]): idle_in += t - p[0]
        p = (t, c)
    rows.append(dict(label=f[1], cls=f[3], own=e - s, before=s - w['start'], after=w['end'] - e, cpu=w['cpu'], idle=idle_in, rss=w['rss'], k=w['kinds'], s=s, e=e, top=w['top'], ucpu=used(e) - used(s)))
labels = list(dict.fromkeys(r['label'] for r in rows))
for lab in labels:
    v = [r for r in rows if r['label'] == lab]; a, b = min(r['s'] for r in v), max(r['e'] for r in v)
    ks = collections.Counter()
    for r in v:
        for k, x in r['k'].items(): ks[k] += x
    m = [x for x in mach if a <= x[0] <= b]
    print(f"{lab}: {len(v)} classes in {b-a:.0f} s; own {sum(r['own'] for r in v):.0f} s, idle in it {sum(r['idle'] for r in v):.0f}; JVM start {sum(r['before'] for r in v):.0f}, end {sum(r['after'] for r in v):.0f}; "
          f"processor {sum(r['cpu'] for r in v):.0f} s: " + ', '.join(f"{k} {x:.0f} ({100*x/max(1,sum(ks.values())):.0f} %)" for k, x in ks.most_common()) +
          f"; machine busy {S.mean(x[1] for x in m):.0f} % (4 places: {S.mean([x[1] for x in m if x[3]>=4] or [0]):.0f} %), waits for disk {S.mean(x[2] for x in m):.1f} %; memory {S.median(r['rss'] for r in v):.0f} MB middle, {max(r['rss'] for r in v)} most")
if len(labels) == 1:
    print('\nmost idle:')
    for r in sorted(rows, key=lambda r: -r['idle'])[:20]: print(f"  idle {r['idle']:6.1f} of {r['own']:6.1f} s, processor {r['cpu']:6.1f}: {r['cls'][13:]}")
    print('\nmost processor:')
    for r in sorted(rows, key=lambda r: -r['cpu'])[:14]: print(f"  {r['cpu']:6.1f} s in {r['own']:6.1f} (idle {r['idle']:.1f}): {r['cls'][13:]}  {r['k']}")
    small = sorted((r for r in rows if 5 < r['own']), key=lambda r: r['own'])
    print('\nthe ordinary class (over 5 s, the middle of them):')
    for r in small[len(small)//3:len(small)//3+6]: print(f"  {r['own']:.1f} s, processor {r['cpu']:.1f}: {r['cls'][13:]} {r['top'][:9]}")
else:
    names = [r['cls'] for r in rows if r['label'] == labels[0]]
    print(f"\n{'class':52}" + ''.join(f"{l:>22}" for l in labels))
    for c in names:
        print(f"{c[13:][-50:]:52}" + ''.join((lambda r: f"{r['own']:10.1f}/{r['cpu']:5.0f} cpu " if r else ' ' * 22)(next((r for r in rows if r['label'] == l and r['cls'] == c), None)).rjust(22) for l in labels))
