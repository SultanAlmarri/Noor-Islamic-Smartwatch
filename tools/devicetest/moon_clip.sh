#!/usr/bin/env bash
# A short film of scrolling the Moon page (11 December 2026): slow drags with the finger held still before it lifts
# (no fling), then quick swipes of growing speed (flings), then one back. For before/after comparisons of the same moves.
#
#   tools/devicetest/moon_clip.sh <device serial> <output.mp4> [route, default moon]
#
# 1080 x 2400 at 420 dpi; the Moon's centre row as moon_reach.sh.
set -u
DEV="$1"; OUT="$2"; ROUTE="${3:-moon}"
PKG=com.noor.smartwatch
adb() { timeout 120 "$(type -P adb)" -s "$DEV" "$@" </dev/null; }
Y=570
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n $PKG/com.noor.app.MainActivity --es noor.route "$ROUTE" >/dev/null
sleep 8
adb shell rm -f /sdcard/moonclip.mp4
adb shell screenrecord --size 540x1200 --bit-rate 6000000 --time-limit 40 /sdcard/moonclip.mp4 &
REC=$!
sleep 2
# Slow drags: down, small moves, a pause, up (the finger stops before lifting, so nothing flings).
slow() { # from to steps
  local x=$1 to=$2 n=$3 dx
  dx=$(( (to - x) / n ))
  adb shell input motionevent DOWN $x $Y
  for i in $(seq 1 $n); do x=$((x + dx)); adb shell input motionevent MOVE $x $Y; done
  sleep 0.6
  adb shell input motionevent UP $x $Y
  sleep 1.5
}
slow 300 700 16
slow 300 800 20
slow 800 300 20
sleep 1
# Flings: the same 300 px at growing speed, then one back the other way.
for ms in 400 250 150; do adb shell input swipe 390 $Y 690 $Y $ms; sleep 3; done
adb shell input swipe 690 $Y 390 $Y 120; sleep 3.5
wait $REC
adb pull /sdcard/moonclip.mp4 "$OUT" >/dev/null && echo "saved $OUT"
