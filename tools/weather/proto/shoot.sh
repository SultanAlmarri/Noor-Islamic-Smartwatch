#!/bin/bash
# Renders prototype pages to PNG with headless Chrome. Usage: bash shoot.sh name 'query' [name 'query' ...]
# Needs the bench server (tools/sky3d/serve.py) on port 8765. Each shot gets its own Chrome profile, so they run side by
# side; a shot that comes out blank (the sky picture not loaded in time: under 200 kB) is taken again, up to 4 times.
CH="/c/Program Files/Google/Chrome/Application/chrome.exe"
OUT="$(cd "$(dirname "$0")" && pwd -W)/out"
TMPD="$(cd "${TEMP:-/tmp}" && pwd -W)"
PAGE="${PAGE:-index.html}"
shot() {
  rm -f "$OUT/$1.png"
  for try in 1 2 3 4; do
    "$CH" --headless=new --hide-scrollbars --window-size=412,915 --force-device-scale-factor=2.625 --virtual-time-budget=10000 \
      --user-data-dir="$TMPD/wxshot_$1" --screenshot="$OUT/$1.png" "http://127.0.0.1:8765/tools/weather/proto/$PAGE?$2" >/dev/null 2>&1
    [ "$(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)" -gt 500000 ] && return 0
  done
  echo "blank: $1"
}
while [ $# -ge 2 ]; do shot "$1" "$2" & shift 2; done
wait
