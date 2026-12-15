#!/usr/bin/env bash
# How far one swipe on the Moon carries the month (11 December 2026, the owner: "I have to scroll my finger multiple
# times to get to a certain place"): the Moon page opened afresh each time (the bench or debug build's direct route), one
# swipe across the Moon at a given speed, then the day the page comes to rest on, read from its own words (uiautomator).
#
#   tools/devicetest/moon_reach.sh <device serial> <output dir> [route, default moon]
#
# Coordinates for a 1080 x 2400 screen at 420 dpi (2.625 px a dp), as moon_smooth.sh. Each swipe is 300 px (114 dp) long;
# the finger's speed is set by its duration. `input swipe` lifts while still moving, so every swipe but the slowest flings.
set -u
DEV="$1"; OUT="$2"; ROUTE="${3:-moon}"
PKG=com.noor.smartwatch
ACT=$PKG/com.noor.app.MainActivity
mkdir -p "$OUT"
adb() { timeout 120 "$(type -P adb)" -s "$DEV" "$@" </dev/null; }
MOON_Y=570
: > "$OUT/reach.txt"
for ms in 1500 600 400 250 150 100; do
  adb shell am force-stop $PKG; sleep 1
  adb shell am start -W -n $ACT --es noor.route "$ROUTE" >/dev/null
  sleep 9
  adb shell input swipe 390 $MOON_Y 690 $MOON_Y $ms
  sleep 4
  adb shell uiautomator dump /sdcard/reach.xml >/dev/null 2>&1
  adb shell cat /sdcard/reach.xml | tr '>' '\n' | grep -o 'text="[^"]*"' | sed 's/text="//; s/"$//' | grep -E '·|lit' | head -3 | tr '\n' '|' > "$OUT/reach_$ms.txt"
  dps=$(awk -v ms=$ms 'BEGIN { printf "%.0f", 300 / 2.625 / (ms / 1000) }')
  echo "swipe 114 dp in $ms ms (~$dps dp/s): $(cat "$OUT/reach_$ms.txt")" | tee -a "$OUT/reach.txt"
  adb exec-out screencap -p > "$OUT/reach_$ms.png"
done
