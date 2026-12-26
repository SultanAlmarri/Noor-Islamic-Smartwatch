# gauge.py <out.csv>: on the runner, beside the tests: for every test JVM (Gradle Test Executor N) the seconds of processor by kind
# of thread, how long it stood idle, its memory; and how busy the machine was. Ends when the file <out.csv>.stop appears.
import os, sys, time, re, json
out = sys.argv[1]; HZ = os.sysconf('SC_CLK_TCK'); STEP = 0.5
def kind(c):
    if c.startswith('C2 Comp'): return 'c2'
    if c.startswith('C1 Comp'): return 'c1'
    if c.startswith(('GC Thread', 'G1 ', 'VM Thread', 'VM Periodic', 'Parallel')): return 'gc'
    if c.startswith('Test worker'): return 'test'
    if c.startswith('SDK ') or 'Main Thr' in c: return 'main'
    return 'other'
def stat(p):
    s = open(p).read(); a = s.index('('); b = s.rindex(')'); f = s[b+2:].split()
    return s[a+1:b], int(f[11]) + int(f[12]), int(f[19])
class W: pass
live = {}; done = []; mach = []; boot = float(next(l for l in open('/proc/stat') if l.startswith('btime')).split()[1])
def cpu():
    f = [int(x) for x in open('/proc/stat').readline().split()[1:]]; return sum(f), f[3], f[4]
last = cpu(); lt = time.time()
while True:
    now = time.time(); seen = set()
    for p in os.listdir('/proc'):
        if not p.isdigit(): continue
        try:
            w = live.get(p)
            if w is None:
                cl = open(f'/proc/{p}/cmdline').read()
                m = re.search(r"Gradle Test Executor (\d+)", cl)
                if not m: continue
                w = W(); w.n = int(m.group(1)); w.th = {}; w.start = boot + stat(f'/proc/{p}/stat')[2] / HZ; w.idle = 0.0; w.low = 0.0; w.prev = 0; w.t = now; w.rss = 0; w.series = []; w.cl = cl.replace('\0', ' ')[:1500]
                live[p] = w
                if len(done) + len(live) == 1: print('GAUGE worker:', w.cl, flush=True)
            seen.add(p); tot = stat(f'/proc/{p}/stat')[1]
            for t in os.listdir(f'/proc/{p}/task'):
                try: c, k, _ = stat(f'/proc/{p}/task/{t}/stat'); w.th[t] = (c, k)
                except OSError: pass
            d = (tot - w.prev) / HZ; dt = now - w.t
            if dt > 0:
                if d < 0.08 * dt: w.idle += dt
                elif d < 0.5 * dt: w.low += dt
            w.series.append((round(now - w.start, 1), round(tot / HZ, 2)))
            w.prev = tot; w.t = now; w.tot = tot / HZ
            if len(w.series) % 4 == 0:
                for l in open(f'/proc/{p}/status'):
                    if l.startswith('VmHWM'): w.rss = int(l.split()[1]) // 1024
        except (OSError, ValueError, IndexError): continue
    for p in [p for p in live if p not in seen]:
        w = live.pop(p); done.append(w)
    c = cpu(); n = time.time()
    if c[0] > last[0]: mach.append((round(now, 1), round(100 * (1 - (c[1] - last[1] + c[2] - last[2]) / (c[0] - last[0]))), round(100 * (c[2] - last[2]) / (c[0] - last[0])), len(live)))
    last = c
    if os.path.exists(out + '.stop'): break
    time.sleep(max(0.05, STEP - (time.time() - now)))
done += live.values()
with open(out, 'w') as f:
    for w in done:
        k = {}
        for c, t in w.th.values(): k[kind(c)] = k.get(kind(c), 0) + t / HZ
        names = {}
        for c, t in w.th.values(): names[c] = names.get(c, 0) + t / HZ
        f.write(json.dumps(dict(n=w.n, start=w.start, end=w.t, cpu=getattr(w, 'tot', 0), idle=round(w.idle, 1), low=round(w.low, 1), rss=w.rss, kinds={a: round(b, 1) for a, b in k.items()},
            top=sorted(((round(b, 1), a) for a, b in names.items() if b >= 0.5), reverse=True)[:12], series=w.series[::2])) + '\n')
    f.write(json.dumps(dict(machine=mach)) + '\n')
print(f'GAUGE {len(done)} workers', flush=True)
