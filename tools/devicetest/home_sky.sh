#!/usr/bin/env bash
# The home sky and the Qibla accuracy box on a real Android system (an emulator in CI): the GPU shaders are compiled by
# Android itself and drawn by its renderer, which the JVM tests cannot do.
#
#   tools/devicetest/home_sky.sh <debug apk> <output dir>
#
# - Sets the device clock (UTC) to moments through one day in Dubai (dunes) and Istanbul (hills) and photographs the
#   home screen after the opening has settled.
# - Records the opening, and a drag of the Sun through the day.
# - Opens the Qibla screen and changes the emulator's magnetometer between a normal field and one 90 % too strong
#   (as near metal), photographing the accuracy box straight after each change.
# - Saves the log lines of the sky renderer (it says whether the GPU shaders were built).
#
# The emulator draws with SwiftShader (a software GPU): pictures are faithful, speed is not that of a phone. The stills
# are taken with animations off (the scene still, as under "Remove animations"), so the software GPU is not busy
# redrawing drifting clouds between shots; the recordings are made with animations on.
set -u
APK="$1"; OUT="$2"
PKG=com.noor.smartwatch
ACT=$PKG/com.noor.app.MainActivity
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
mkdir -p "$OUT"
log() { echo "[home_sky $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
# Every adb call is bounded, so one stuck command cannot use up the job's time.
adb() { timeout 60 "$(type -P adb)" "$@"; }

log "start"
adb wait-for-device
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
log "root"
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell wm size | tee -a "$OUT/steps.txt"
adb shell wm density | tee -a "$OUT/steps.txt"
adb install -r -g "$APK" | tail -1
log "installed"
adb logcat -c
# The whole log, as it happens (crashes included), in case the device stops answering.
timeout 2600 "$(type -P adb)" logcat -v time > "$OUT/logcat.txt" 2>&1 &
# (0.27) The runner's own memory and the emulator's, every few seconds: a runner that runs out of memory is shut down
# with nothing in its log (seen on 28 November 2026 just as the opening played with animations on).
( while true; do echo "$(date -u +%H:%M:%S) $(free -m | awk 'NR==2{print "used="$3"MB avail="$7"MB"}') emu_rss=$(ps -C qemu-system-x86_64 -o rss= 2>/dev/null | awk '{s+=$1} END {print int(s/1024)"MB"}')" >> "$OUT/hostmem.txt"; sleep 3; done ) &
MEMMON=$!
alive() { [ "$(adb get-state 2>/dev/null)" = "device" ]; }

animations() { for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k "$1"; done; }
# Since 0.10 the home screen draws the real sky (tools/devicetest/real_sky.sh photographs that one); this test is of
# the 0.9 sky, which remains the fallback, so it is chosen by name ("Classic") each time a city is set.
city() {
  adb shell am broadcast -a com.noor.smartwatch.debug.CITY --es city "$1" -n $HOOK >/dev/null; sleep 2
  adb shell am broadcast -a com.noor.smartwatch.debug.SKY --es graphics MEDIUM -n $HOOK >/dev/null; sleep 1
}
# setclock MMDDhhmmYYYY.ss in UTC
setclock() { adb shell "date -u $1" >/dev/null; }
launch() { adb shell am force-stop $PKG; sleep 1; adb shell am start -W -n $ACT >/dev/null; }
# The emulator's own launcher sometimes stops answering under the software GPU; its "isn't responding" dialog would
# dim the picture. Any that shows is closed before each picture ("Wait").
no_anr() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui_anr.xml" >/dev/null 2>&1
  if grep -q "isn't responding" "$OUT/ui_anr.xml" 2>/dev/null; then
    local xy; xy=$(python3 - "$OUT/ui_anr.xml" <<'PY'
import re, sys
x = open(sys.argv[1], encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*>', x):
    n = m.group(0)
    if re.search(r'text="(Wait|Close app)"', n):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        x1, y1, x2, y2 = map(int, b.groups()); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
    [ -n "$xy" ] && adb shell input tap $xy && log "closed an 'isn't responding' dialog"; sleep 1
  fi
}
shot() { no_anr; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1 ($(stat -c %s "$OUT/$1.png") bytes, $(adb get-state 2>&1))"; }

adb shell settings put secure anr_show_background 0 >/dev/null 2>&1; adb shell settings put global anr_show_background 0 >/dev/null 2>&1

# Dubai is UTC+4, Istanbul UTC+3. 7 November 2026.
DXB="0000:night 0115:fajr 0200:dawn 0228:sunrise 0315:morning 0800:noon 1130:asr 1315:golden 1336:sunset 1352:dusk 1420:isha 1800:late"
IST="0215:fajr 0335:dawn 0405:sunrise 0600:morning 0930:noon 1230:asr 1405:golden 1428:sunset 1445:dusk 1530:isha 2000:night"

run_city() {
  local id=$1 list=$2
  city "$id"
  for item in $list; do
    local hhmm=${item%%:*} name=${item##*:}
    setclock "1107${hhmm}2026.00"
    launch
    # (0.27) 35 s: on the private repository's smaller runners (2 cores) the first frames of a cold start take up to
    # 15 s, and a still at 20 s caught the launch screen.
    sleep 35
    shot "home_${id}_${hhmm}_${name}"
    alive || { log "device gone"; exit 1; }
  done
}

animations 0
# First at the real time, no clock change: is the home screen drawn, and does the device stay up?
shot launcher
city dxb
launch
for t in 4 8 16 30; do sleep 4; done
shot home_dxb_realtime_30s
adb shell dumpsys gfxinfo $PKG > "$OUT/gfxinfo_first.txt"
alive || { log "device gone after the first launch"; exit 1; }
run_city dxb "$DXB"
run_city ist "$IST"
# (0.27) The stills are published now, before the animated part, so they survive a runner that does not.
adb logcat -d > "$OUT/logcat_stills.txt" 2>&1 || true
if [ -n "${GH_TOKEN:-}" ] && command -v gh >/dev/null; then
  (cd "$OUT" && zip -qr "../$(basename "$OUT")-stills.zip" .) && gh release upload home-sky-preview "$(basename "$OUT")-stills.zip" --clobber >/dev/null 2>&1 && log "stills published"
fi
animations 1

# The opening, recorded: a fresh launch an hour after the last one (the full opening plays after half an hour).
city dxb
setclock "110712302026.00"; launch; sleep 6
setclock "110713402026.00"
adb shell am force-stop $PKG; sleep 1
# (0.27: 25 s, not 7: on the smaller runners the launch screen alone lasts about 10 s, and 7 s recorded only it.)
adb shell screenrecord --time-limit 25 --bit-rate 8000000 /sdcard/opening.mp4 &
REC=$!; sleep 1
adb shell am start -n $ACT >/dev/null
wait $REC; sleep 1
adb pull /sdcard/opening.mp4 "$OUT/opening_dxb_1740.mp4" >/dev/null && log "recorded opening"

# Dragging the Sun across the day, slowly, then letting go.
SIZE=$(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
W=${SIZE% *}; H=${SIZE#* }
Y=$((H * 22 / 100))
adb shell screenrecord --time-limit 12 --bit-rate 8000000 /sdcard/drag.mp4 &
REC=$!; sleep 1
adb shell input swipe $((W * 3 / 100)) $Y $((W * 97 / 100)) $Y 9000
wait $REC; sleep 1
adb pull /sdcard/drag.mp4 "$OUT/drag_dxb.mp4" >/dev/null && log "recorded drag"

# Frame timing while dragging (SwiftShader: indicative only).
adb shell dumpsys gfxinfo $PKG reset >/dev/null
adb shell input swipe $((W * 5 / 100)) $Y $((W * 95 / 100)) $Y 4000
adb shell dumpsys gfxinfo $PKG > "$OUT/gfxinfo_drag.txt"

# Qibla: open the tab, lay the phone flat, then change the magnetic field.
# (0.25: the software GPU stalls the app during the long drag above and Android may show "isn't responding": close it
# first, or the tab is looked for under the dialog; seen on both emulators on 22 November 2026.)
sleep 3; no_anr
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null
BOUNDS=$(python3 - "$OUT/ui.xml" <<'PY'
import re, sys
x = open(sys.argv[1], encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*>', x):
    n = m.group(0)
    if re.search(r'(text|content-desc)="Qibla"', n):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups()); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
log "qibla tab at: $BOUNDS"
if [ -n "$BOUNDS" ]; then
  adb shell input tap $BOUNDS; sleep 3
  adb emu sensor set acceleration 0:0:9.81
  # About 45 µT, as the World Magnetic Model expects around Dubai.
  adb emu sensor set magnetic-field 2:28:-35; sleep 3
  shot qibla_normal_field
  # Metal nearby: nearly twice the field.
  adb emu sensor set magnetic-field 4:52:-66; sleep 0.4
  shot qibla_strong_field_after_0_4s
  adb emu sensor set magnetic-field 2:28:-35; sleep 0.4
  shot qibla_normal_again_after_0_4s
  adb emu sensor set magnetic-field 3:33:-41; sleep 0.4
  shot qibla_slightly_off_after_0_4s
fi

SKYPAT="NoorSky|RuntimeShader|AGSL|SkSL|AndroidRuntime|FATAL"
# (0.36) If the emulator itself has gone (seen on API 34 on 9 December 2026: it vanished about 45 s after the Qibla
# sensor step, with no crash in the app), the log streamed to logcat.txt while it ran is read instead, and the
# runner's kernel messages are kept, which say whether the emulator process was killed or crashed.
if alive; then
  adb logcat -d | grep -E "$SKYPAT" > "$OUT/sky_log.txt" || true
else
  log "the emulator is gone: the sky log is read from the streamed logcat.txt"
  grep -E "$SKYPAT" "$OUT/logcat.txt" > "$OUT/sky_log.txt" || true
  { sudo -n dmesg -T 2>/dev/null || dmesg 2>/dev/null; } | tail -120 > "$OUT/host_kernel.txt" || true
fi
kill $MEMMON 2>/dev/null
log "done"
