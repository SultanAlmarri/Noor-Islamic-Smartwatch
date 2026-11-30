#!/usr/bin/env bash
# How smooth Minhad is, measured the same way every time on an Android emulator (0.18.2): the bench build (the release
# build exactly as the owner installs it, plus the test hooks, StrictMode and profileable; app/build.gradle.kts) goes
# through a fixed set of moves - cold starts, the home screen left alone, the sky dragged, the page scrolled, the tabs
# switched, the Adhan and Settings pages scrolled - and Android's own frame statistics are summarised for each
# (tools/devicetest/framestats.py): the main thread's time per frame (what Minhad's code decides), the render thread's
# and how many frames came late. StrictMode's log lists every disk access on the main thread.
#
#   tools/devicetest/smooth.sh <bench apk> <output dir> [rounds, default 2]
#
# (0.33) Also: five cold starts a round with their median; each tab's first opening after a cold start; pages opened
# by themselves (the month's timetable, the sound library, the location page) and scrolled; a place typed into the
# location search, letter by letter; and, after the rounds, one more round with the app's baseline profile compiled
# (names beginning "p_"): `adb install` leaves the app interpreted, as an APK installed by hand is until Android's
# first background compilation (usually the first night); from Google Play the profile is compiled as the app is
# installed. The rounds before it are the first day of a hand-installed APK, the "p_" round every day after.
#
# An emulator draws with a software GPU (SwiftShader): its render-thread times and late frames are far worse than a
# phone's and say little. Compare the main-thread times between builds, run on the same kind of machine.
set -u
APK="$1"; OUT="$2"; ROUNDS="${3:-2}"
PKG=com.noor.smartwatch
ACT=$PKG/com.noor.app.MainActivity
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
log() { echo "[smooth $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
adb() { timeout 120 "$(type -P adb)" "$@"; }

log "start"
adb wait-for-device
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell wm size 720x1600; adb shell wm density 280
# Animations at their normal speed: they are part of what is measured.
for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 1; done
adb install -r -g "$APK" | tail -1
adb logcat -c
timeout 3000 "$(type -P adb)" logcat -v time > "$OUT/logcat.txt" 2>&1 &
adb shell am broadcast -a com.noor.smartwatch.debug.CITY --es city dxb -n $HOOK >/dev/null; sleep 3
# A fixed moment (14 November 2026, 10:00 in Dubai: the morning sky, Dhuhr next) so every run draws the same thing.
adb shell "date -u 111406002026.00" >/dev/null
JSON="$OUT/results.jsonl"; : > "$JSON"

# CPU time (clock ticks of 10 ms, user + system) used so far by the app's main thread, and by the whole app. Unlike the
# frame times, not inflated by waiting for the emulator's slow software GPU: the work Minhad's code itself does.
# (0.33: with the process's number first. A set of moves that starts the app from nothing ends in another process than
# it began in: its CPU time is then all of the new process's, start included.)
cpu() {
  local pid; pid=$(adb shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}')
  [ -n "$pid" ] || { echo "0 0 0"; return; }
  echo -n "$pid "
  adb shell "cat /proc/$pid/task/$pid/stat /proc/$pid/stat" 2>/dev/null | tr -d '\r' \
    | awk '{ sub(/^.*\) /, ""); print $12 + $13 }' | tr '\n' ' '
}

measure() {   # <name> then the moves as a function name
  local name="$1"; shift
  adb shell dumpsys gfxinfo $PKG reset >/dev/null
  local before; before=$(cpu)
  "$@"
  sleep 2
  local after; after=$(cpu)
  adb shell dumpsys gfxinfo $PKG framestats > "$OUT/gfx_$name.txt"
  python3 "$HERE/framestats.py" "$name" "$OUT/gfx_$name.txt" "$JSON" | tee -a "$OUT/summary.txt"
  echo "$before $after" | awk -v n="$name" '{ if ($1 != $4) { $2 = 0; $3 = 0 } printf "%-28s CPU ms: main thread %6d | whole app %6d%s\n", n, ($5-$2)*10, ($6-$3)*10, ($1 != $4 ? " (from the start of a new process)" : "") }' | tee -a "$OUT/summary.txt" "$OUT/cpu.txt"
}

swipe() { adb shell input swipe "$@"; }
tap() { adb shell input tap "$1" "$2"; sleep "${3:-2.5}"; }
# The tab bar at 720x1600, density 280: Today, Qibla, Adhan, Settings.
TODAY="117 1484"; QIBLA="278 1484"; ADHAN="440 1484"; SETTINGS="600 1484"

idle() { sleep 10; }
drag_sky() { for i in 1 2 3; do swipe 120 560 620 560 1500; sleep 0.5; swipe 620 560 120 560 1500; sleep 0.5; done; }
scroll_home() { for i in 1 2; do swipe 360 1300 360 600 400; sleep 1.2; swipe 360 600 360 1300 400; sleep 1.2; done; }
tabs() { for i in 1 2; do tap $QIBLA; tap $ADHAN; tap $SETTINGS; tap $TODAY; done; }
scroll_page() { for i in 1 2; do swipe 360 1250 360 450 350; sleep 1.2; swipe 360 450 360 1250 350; sleep 1.2; done; }
adhan_page() { tap $ADHAN 3; scroll_page; }
settings_page() { tap $SETTINGS 3; scroll_page; tap $TODAY 3; }

# (0.33) Cold starts: the time to the first frame as Android reports it (TotalTime, ms), five times, and their median.
cold_starts() {   # <label>
  local times=""
  for i in 1 2 3 4 5; do
    adb shell am force-stop $PKG; sleep 2
    local line; line=$(adb shell am start -W -n $ACT | grep -E "TotalTime|WaitTime" | tr -d '\r' | tr '\n' ' ')
    echo "cold start $1.$i: $line" | tee -a "$OUT/summary.txt"
    times="$times $(echo "$line" | sed -n 's/.*TotalTime: \([0-9]*\).*/\1/p')"
    sleep 6
  done
  echo "$times" | tr ' ' '\n' | grep -E '^[0-9]+$' | sort -n | awk -v l="$1" '{ v[NR] = $1 } END { if (NR) printf "cold start %s median: %d ms of %d starts (fastest %d, slowest %d)\n", l, v[int((NR + 1) / 2)], NR, v[1], v[NR] }' | tee -a "$OUT/summary.txt"
}
# A start from nothing, then each tab opened for the first time in that process.
cold() { adb shell am force-stop $PKG; sleep 2; adb shell am start -W -n $ACT "$@" >/dev/null; sleep 8; }
tabs_first() { cold; adb shell dumpsys gfxinfo $PKG reset >/dev/null; tap $QIBLA 3; tap $ADHAN 3; tap $SETTINGS 3; tap $TODAY 3; }
# A page opened by itself in a new process (the bench build's direct route), then scrolled.
page() { cold --es noor.route "$1"; adb shell dumpsys gfxinfo $PKG reset >/dev/null; scroll_page; }
# The middle of the first text field on the screen ("x y"), from Android's own description of the screen; empty if none.
field() {
  adb shell uiautomator dump /sdcard/smooth_ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/smooth_ui.xml 2>/dev/null | python3 -c '
import re, sys
m = re.search(r"class=\"android.widget.EditText\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", sys.stdin.read())
print("%d %d" % ((int(m.group(1)) + int(m.group(3))) // 2, (int(m.group(2)) + int(m.group(4))) // 2) if m else "")'
}
# A place typed into the location page's search, a letter at a time (the offline list answers each one).
search_typing() {
  cold --es noor.route cities
  local at; at=$(field); [ -n "$at" ] || at="360 175"
  tap $at 1.5
  adb shell dumpsys gfxinfo $PKG reset >/dev/null
  for ch in d u b a i; do adb shell input text "$ch"; sleep 0.8; done
  for i in 1 2 3; do adb shell input keyevent 67; sleep 0.6; done
  sleep 1
}
# One whole set of moves; <prefix> names its results.
moves() {
  local r="$1"
  cold_starts "$r"
  measure "${r}_home_idle" idle
  measure "${r}_drag_sky" drag_sky
  measure "${r}_scroll_home" scroll_home
  measure "${r}_tabs" tabs
  measure "${r}_adhan" adhan_page
  measure "${r}_settings" settings_page
  measure "${r}_tabs_first" tabs_first
  measure "${r}_page_timetable" page timetable/now
  measure "${r}_page_sounds" page adhan/library
  measure "${r}_page_location" page cities
  measure "${r}_search_typing" search_typing
  adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $ACT >/dev/null; sleep 6
}

for round in $(seq 1 "$ROUNDS"); do
  log "round $round"
  moves "r${round}"
  [ "$(adb get-state 2>/dev/null)" = "device" ] || { log "device gone"; break; }
done

# (0.33) The real sky (High graphics, chosen by hand: Automatic leaves it to phones with a GPU) dragged, after the rounds
# so the measures above stay comparable with older runs. The renderer logs its own account of each drag when the finger
# lifts ("NoorRealSky: drag frames=... cpu_ms p50/p90/p99/max ... over8.3/16.7/33 ... uploads ... decodes ... links"):
# the render thread's CPU time per picture, which the emulator's software GPU inflates less than its frame times.
log "high graphics"
adb shell am broadcast -a com.noor.smartwatch.debug.SKY --es graphics HIGH -n $HOOK >/dev/null
adb shell am force-stop $PKG; sleep 2; adb shell am start -n $ACT >/dev/null
# (The software GPU takes tens of seconds over the first picture.)
for i in $(seq 1 60); do grep -q "Real sky shown" "$OUT/logcat.txt" 2>/dev/null && break; sleep 2; done
sleep 5
measure "high_drag_sky" drag_sky
sleep 3
grep -E "NoorRealSky.*(drag frames=|Picture:|Real sky built|Made ready)" "$OUT/logcat.txt" | sed 's/^.*NoorRealSky[^:]*: /real sky: /' | tee -a "$OUT/summary.txt"
adb shell am broadcast -a com.noor.smartwatch.debug.SKY --es graphics AUTO -n $HOOK >/dev/null

# (0.33) Once more with the baseline profile compiled, as on a phone that has the app from Google Play, or had a night
# to compile it. ProfileInstaller hands the profile to Android (it would by itself a few seconds after a start); then
# Android is told to compile it now.
if [ "$(adb get-state 2>/dev/null)" = "device" ]; then
  log "the baseline profile, compiled"
  adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE -n $PKG/androidx.profileinstaller.ProfileInstallReceiver 2>&1 | tail -1 | tee -a "$OUT/steps.txt"
  sleep 3
  adb shell am force-stop $PKG
  timeout 900 "$(type -P adb)" shell cmd package compile -f -m speed-profile $PKG 2>&1 | tail -1 | tee -a "$OUT/steps.txt"
  adb shell dumpsys package dexopt 2>/dev/null | grep -A3 "\[$PKG\]" | tee -a "$OUT/steps.txt" | sed 's/^/compiled: /' | tee -a "$OUT/summary.txt"
  moves "p"
fi

# Main-thread disk access and slow calls, as StrictMode logged them: the count, and the place each first happened.
grep -E "StrictMode" "$OUT/logcat.txt" > "$OUT/strictmode.txt" 2>/dev/null
grep -cE "StrictMode policy violation" "$OUT/strictmode.txt" | sed 's/^/StrictMode violations: /' | tee -a "$OUT/summary.txt"
grep -A12 "StrictMode policy violation" "$OUT/strictmode.txt" | grep -E "at com\.noor|policy violation" | sed 's/.*StrictMode[^:]*: //' \
  | awk '/policy violation/{v=$0; next} {print v " <- " $0}' | sed 's/~duration=[0-9]* ms//' | sort | uniq -c | sort -rn | head -40 > "$OUT/strictmode_places.txt"
adb exec-out screencap -p > "$OUT/last.png"
log "done"
