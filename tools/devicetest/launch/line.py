"""One line about one cold start (starts.sh): line.py <path of its files, without the ending> <label>."""
import re
import struct
import sys

p, label = sys.argv[1], sys.argv[2]
log = open(p + '.log', encoding='utf-8', errors='replace').read().splitlines()


def when(line):
    return float(re.match(r'\s*([\d.]+)', line).group(1))


def first(*words):
    return next((when(x) for x in log if all(w in x for w in words)), None)


def ms(a, b):
    return '-' if a is None or b is None else str(round((a - b) * 1000))


shown = first('Displayed com.noor.smartwatch')
timeout = first('transferring splash screen timeout')
drawn, handover = first('NOORL', 'first frame drawn'), first('NOORL', ' handover')
sf = open(p + '.sf', encoding='utf-8', errors='replace').read()
offset = [m.group(1) for m in re.finditer(
    r'\+ Layer \(Surface\(name=\S+ com\.noor\.smartwatch/com\.noor\.app\.MainActivity\)\S* - animation-leash of starting_reveal#\d+\)'
    r'[^\n]*\n(?:[^\n]*\n){3,5}?[^\n]*pos=\(0,([^)]*)\)', sf)]
d = open(p + '.raw', 'rb').read()
rows = '?'
if len(d) > 12:
    w, h = struct.unpack('<II', d[:8])
    at, rows = len(d) - w * h * 4, 0
    while rows < 200 and not any(any(d[at + (rows * w + x) * 4:at + (rows * w + x) * 4 + 3]) for x in range(0, w, 8)):
        rows += 1
print(f"{label}: Android's 2 s {'RAN OUT ' + ms(timeout, shown) + ' ms after Displayed' if timeout else 'kept'}"
      f" | first frame to hand-over {ms(handover, drawn)} ms, after the 2 s {ms(handover, timeout)} ms"
      f" | app too low by {offset[0] if offset else '0 (no animation of Android)'} px, {rows} black rows")
