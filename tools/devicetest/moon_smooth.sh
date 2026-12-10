#!/usr/bin/env bash
# How smooth the Moon page's travel through the month is (December 2026, the owner: "it's a bit choppy ... it should be
# silky smooth"): the page opened by itself (the bench or debug build's direct route), then the Moon dragged slowly and
# flicked, and the scrubber under it dragged, each measured by Android's own frame statistics (framestats.py: the main
# thread's time per frame, the render thread's, the whole frame's, and how many came late) and the system's janky-frame
# count. Android keeps the timings of the last 120 frames only, so each move is measured by itself (reset, move, glide,
# dump) and the dumps of a scenario are summarised together.
#
#   tools/devicetest/moon_smooth.sh <device serial> <output dir> [route, default moon]
#
# The coordinates are for a 1080 x 2400 screen at 420 dpi (the PC's h-phonebugs emulator). An emulator's GPU and CPU are
# not a phone's (its GPU time per frame is ~15 ms even for Android's own Settings): compare builds on the same emulator,
# and read the main thread's times as what the app's own code costs.
set -u
DEV="$1"; OUT="$2"; ROUTE="${3:-moon}"
PKG=com.noor.smartwatch
ACT=$PKG/com.noor.app.MainActivity
HERE="$(cd "$(dirname "$0")" && pwd)"
PY="${PY:-python3}"
mkdir -p "$OUT"
adb() { timeout 120 "$(type -P adb)" -s "$DEV" "$@" </dev/null; }
JSON="$OUT/results.jsonl"; : > "$JSON"; : > "$OUT/summary.txt"

adb shell settings put system screen_off_timeout 1800000
for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 1; done
adb shell am force-stop $PKG; sleep 2
adb logcat -c
adb shell am start -W -n $ACT --es noor.route "$ROUTE" >/dev/null
sleep 12   # the page settles, the month's pictures are made ahead

MOON_Y=570; TRACK_Y=1200
# CPU time (ms, user + system) the app's main thread and the whole app have used so far (as smooth.sh): unlike the frame
# times, hardly touched by the emulator's GPU or by other work on the computer.
cpu() {
  local pid; pid=$(adb shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}')
  [ -n "$pid" ] || { echo "0 0"; return; }
  adb shell "cat /proc/$pid/task/$pid/stat /proc/$pid/stat" 2>/dev/null | tr -d '\r' | awk '{ sub(/^.*\) /, ""); printf "%d ", ($12 + $13) * 10 }'
}
one() {   # <dump file> <pause after> <swipe args...>: one move measured by itself
  local f="$1" pause="$2"; shift 2
  adb shell dumpsys gfxinfo $PKG reset >/dev/null
  adb shell input swipe "$@"
  sleep "$pause"
  adb shell dumpsys gfxinfo $PKG framestats >> "$f"
}
measure() {   # <name> <pause> then lines of swipe args on stdin
  local name="$1" pause="$2" f="$OUT/gfx_$1.txt"
  : > "$f"
  # (A debug build's counters of compositions and drawings, if it has them: the line before and after the moves.)
  adb logcat -d -s MoonProbe:I | tail -1 | sed "s/^/  $name probe before: /" | tee -a "$OUT/summary.txt"
  local c0; c0=$(cpu)
  while read -r a; do [ -n "$a" ] && one "$f" "$pause" $a; done
  local c1; c1=$(cpu)
  echo "$c0 $c1" | awk -v n="$name" '{ printf "  %s CPU ms: main thread %d | whole app %d\n", n, $3 - $1, $4 - $2 }' | tee -a "$OUT/summary.txt"
  "$PY" "$HERE/framestats.py" "$name" "$f" "$JSON" | tee -a "$OUT/summary.txt"
  grep -E "^Total frames rendered:|^Janky frames:" "$f" | awk -v n="$name" '/Total frames/ { t += $4 } /^Janky frames:/ { j += $3 } END { printf "  %s system: janky %d of %d frames (%.1f%%)\n", n, j, t, (t ? 100 * j / t : 0) }' | tee -a "$OUT/summary.txt"
  adb logcat -d -s MoonProbe:I | tail -1 | sed "s/^/  $name probe after: /" | tee -a "$OUT/summary.txt"
}

printf '%s\n' "300 $MOON_Y 800 $MOON_Y 1500" "800 $MOON_Y 300 $MOON_Y 1500" "300 $MOON_Y 800 $MOON_Y 1500" "800 $MOON_Y 300 $MOON_Y 1500" | measure moon_slow 0.8
adb exec-out screencap -p > "$OUT/after_moon_slow.png"
printf '%s\n' "380 $MOON_Y 700 $MOON_Y 120" "700 $MOON_Y 380 $MOON_Y 120" "380 $MOON_Y 700 $MOON_Y 120" "700 $MOON_Y 380 $MOON_Y 120" | measure moon_flick 1.6
printf '%s\n' "110 $TRACK_Y 970 $TRACK_Y 1800" "970 $TRACK_Y 110 $TRACK_Y 1800" "110 $TRACK_Y 970 $TRACK_Y 1800" "970 $TRACK_Y 110 $TRACK_Y 1800" | measure scrub 0.8
adb exec-out screencap -p > "$OUT/after_scrub.png"
printf '%s\n' "540 1900 540 700 350" "540 700 540 1900 350" "540 1900 540 700 350" "540 700 540 1900 350" | measure scroll 1.2
