#!/usr/bin/env bash
# 0.33: the ringing screen (the Adhan's and the alarms' full-screen alert, app/.../adhan/RingScreen.kt) on a real
# Android system (an emulator in CI, or a phone over adb): what Android draws, and that the hand's ways work there.
#
#   tools/devicetest/ring_screen.sh <debug apk> <output dir>
#
# Three test alerts of the Adhan (Maghrib, through the debug build's hook, with the screen off, as at a prayer's time):
#   1. Stopped by hand. Photographed while it plays (ring_playing.png). (0.35) A tap on Stop must stop it: Android must
#      report no sound on the alarm stream from Minhad's process soon after, and the screen must be gone.
#   2. (0.35) Stopped by a volume key (Volume down): the same, and the alarm stream's volume must not have changed.
#   3. Left to play to its end (limited to 20 s). The screen must stay, with Done (ring_ended.png, photographed a few
#      seconds after the sound has ended); Done must close it. (0.37) The du'a after the Adhan is there then, and no
#      "Adhan finished" line (the owner, on the approved preview: the du'a and Done are all there is).
# Exit code: the number of checks that failed.
#
# The phone's animations are switched off for this (as GitHub's emulator jobs do): the screen's picture is alive while
# a sound plays, and uiautomator cannot read a screen that never stands still; with animations off the screen is still
# (that is also its "Remove animations" path). Pictures of the moving screen are in the app's own renders
# (RingDesignTest, build/design/ring/motion_*).
# What this does not show: how it looks on the owner's phone, or over a phone maker's own lock screen.
# First run on a real system with 0.35 (the owner's PC, the minhad34 emulator, 8 December 2026): 11 of 11 after three
# corrections to this script (the screen dump on Windows, the volume read before the alert, the button's own size).
# On the PC, reset the phone's language and clock first if widgets.sh ran before it (it leaves them changed).
set -u
APK="$1"; OUT="$2"
PKG=com.noor.smartwatch
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
FAILURES=0
mkdir -p "$OUT"
log() { echo "[ring_screen $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
adb() { timeout 90 "$(type -P adb)" "$@"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1 ($(stat -c %s "$OUT/$1.png") bytes)"; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; FAILURES=$((FAILURES + 1)); }
ready() {
  adb wait-for-device
  for _ in $(seq 1 150); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && adb shell pm path android >/dev/null 2>&1 && return 0
    sleep 2
  done
  return 1
}
# (0.35) The phone's path passed as it is (Git Bash on Windows rewrote "/sdcard/ui.xml" into a path of its own, so no
# dump was ever read on the owner's PC), and read back through adb's output rather than "adb pull" to a local path.
dump() {
  rm -f "$OUT/ui.xml"
  MSYS_NO_PATHCONV=1 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  MSYS_NO_PATHCONV=1 adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null
  grep -q '<hierarchy' "$OUT/ui.xml" 2>/dev/null || rm -f "$OUT/ui.xml"
}
# The bounds "x1 y1 x2 y2" of what the finger presses for the first element whose text or description is exactly $1:
# the smallest clickable element around it (0.35: Compose gives the button's word its own element, the word's height
# only; the first run measured that, 91 px, for a 200 px button), or the element itself when nothing around it is.
bounds() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
try: x = open(sys.argv[1], encoding='utf-8').read()
except OSError: sys.exit(0)
want = sys.argv[2]
nodes = []
for m in re.finditer(r'<node[^>]*>', x):
    n = m.group(0)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if b: nodes.append((n, tuple(int(v) for v in b.groups())))
for n, b in nodes:
    t = re.search(r' text="([^"]*)"', n); d = re.search(r'content-desc="([^"]*)"', n)
    if (t and t.group(1) == want) or (d and d.group(1) == want):
        around = [c for m, c in nodes if 'clickable="true"' in m and c[0] <= b[0] and c[1] <= b[1] and c[2] >= b[2] and c[3] >= b[3]]
        best = min(around, key=lambda c: (c[2] - c[0]) * (c[3] - c[1])) if around else b
        print(*best); break
PY
}
# (16 December 2026) The phone's density (dpi): an override if one is set, or else the screen's own. Sizes are judged in
# dp, as the app sets them: GitHub's emulators are 320 x 640 at 160 dpi (1 dp = 1 px), where 0.36's and 0.37's 76 dp Stop
# is 76 px, and the first threshold, 150 px, written for a phone of about 420 dpi (76 dp = 200 px there), failed it.
density() { adb shell wm density | tr -d '\r' | awk -F': *' '/Override/ { o = $2 } /Physical/ { p = $2 } END { print (o != "" ? o : p) }'; }
alarm_players() { adb shell dumpsys audio | grep -E "u/pid:$APP_UID/" | grep "state:started" | grep -c "USAGE_ALARM"; }
# (0.33: "on screen" means the activity is resumed or its window has the focus. A finished screen's task stays in the
# recent tasks that `dumpsys activity activities` lists, so a plain grep there saw a closed screen as still open: the
# first emulator run read "Done did not close the screen" while its log showed the window closed a second after the tap.)
on_screen() {
  adb shell dumpsys activity activities | grep -E "(topResumedActivity|mResumedActivity|ResumedActivity:)" | grep -q "AdhanAlertActivity" && return 0
  adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q "AdhanAlertActivity"
}
# Arms a test Adhan in $1 seconds, limited to $2 seconds, turns the screen off and waits for the ringing screen.
ring() {
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
  adb logcat -c
  adb shell am broadcast -a com.noor.smartwatch.debug.SETUP --ei seconds "$1" --ei max "$2" --es prayer MAGHRIB -n $HOOK >/dev/null
  for _ in $(seq 1 30); do adb logcat -d -s NoorE2E:I | grep -q "SETUP done" && break; sleep 1; done
  adb shell input keyevent KEYCODE_SLEEP
  for _ in $(seq 1 60); do on_screen && [ "$(alarm_players)" -gt 0 ] && return 0; sleep 1; done
  return 1
}

log "start"; ready || { log "device not ready"; exit 1; }
adb shell settings put system screen_off_timeout 1800000
adb shell settings put secure anr_show_background 0
adb install -r -g "$APK" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
for _ in 1 2 3 4 5; do
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow
  adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q allow && break; sleep 2
done
adb shell appops set $PKG USE_FULL_SCREEN_INTENT allow 2>/dev/null
for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 0; done
adb shell cmd media_session volume --stream 4 --set 5 >/dev/null 2>&1 || true
APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p')
timeout 600 "$(type -P adb)" logcat -v time > "$OUT/logcat.txt" 2>&1 &

# ---- 1. Stopped by hand.
if ring 12 120; then
  sleep 3; shot ring_playing
  dump; cp "$OUT/ui.xml" "$OUT/ui_playing.xml" 2>/dev/null
  grep -q 'text="Hide and keep playing"' "$OUT/ui.xml" && pass "the Adhan's screen offers Hide and keep playing" || fail "Hide and keep playing is not on the screen"
  read -r X1 Y1 X2 Y2 <<<"$(bounds Stop)"
  if [ -n "${X1:-}" ]; then
    DPI=$(density); DPI=${DPI:-160}; DP=$(((Y2 - Y1) * 160 / DPI))
    # (56 dp: what 150 px was at 420 dpi; the smallest Stop the app draws is 64 dp, lying down, and a touch target 48 dp.)
    [ "$DP" -ge 56 ] && pass "Stop is large ($DP dp, $((Y2 - Y1)) px at $DPI dpi)" || fail "Stop is only $DP dp high ($((Y2 - Y1)) px at $DPI dpi)"
    adb shell input tap $(((X1 + X2) / 2)) $(((Y1 + Y2) / 2))
    for _ in $(seq 1 8); do [ "$(alarm_players)" = 0 ] && break; sleep 1; done
    [ "$(alarm_players)" = 0 ] && pass "a tap on Stop stopped the sound" || fail "the sound still plays after a tap on Stop"
    sleep 2; on_screen && fail "the screen is still there after Stop" || pass "the screen has gone after Stop"
    shot ring_after_stop
  else
    fail "Stop was not found on the screen (see ui_playing.xml)"
    adb shell am force-stop $PKG
  fi
else
  fail "the ringing screen did not come up with the Adhan playing"; shot ring_missing_1
fi

# ---- 2. (0.35) Stopped by a volume key.
alarm_volume() { adb shell cmd media_session volume --stream 4 --get 2>/dev/null | tr -d '\r' | grep -o 'volume is [0-9]*' | grep -o '[0-9]*'; }
# (The user's own alarm volume, read before the alert: while it sounds Minhad holds the stream at its own level
# (alerts/AlarmVolume), and puts the user's back when the sound ends. Read during the sound, as until this was first
# run, it was Minhad's level, which a correct put-back then "changed".)
BEFORE=$(alarm_volume)
if ring 12 120; then
  sleep 3
  adb shell input keyevent KEYCODE_VOLUME_DOWN
  for _ in $(seq 1 8); do [ "$(alarm_players)" = 0 ] && break; sleep 1; done
  [ "$(alarm_players)" = 0 ] && pass "Volume down stopped the sound" || fail "the sound still plays after Volume down"
  sleep 2; on_screen && fail "the screen is still there after Volume down" || pass "the screen has gone after Volume down"
  if [ -z "$BEFORE" ]; then log "(the alarm volume could not be read: not checked)"
  else [ "$(alarm_volume)" = "$BEFORE" ] && pass "the volume key did not change the volume ($BEFORE)" || fail "the volume changed from $BEFORE to $(alarm_volume)"; fi
else
  fail "the ringing screen did not come up for the volume key"; shot ring_missing_vol
fi

# ---- 3. Left to play to its end.
if ring 12 20; then
  for _ in $(seq 1 40); do [ "$(alarm_players)" = 0 ] && break; sleep 1; done
  sleep 3
  on_screen && pass "the screen stays when the Adhan has played to its end" || fail "the screen went at the Adhan's end"
  shot ring_ended
  dump; cp "$OUT/ui.xml" "$OUT/ui_ended.xml" 2>/dev/null
  # (0.37, the approved preview: when an Adhan has played to its end, the du'a after the Adhan and Done are all there
  # is; the owner did not want "Adhan finished". 0.33 to 0.36 said "Adhan finished · <voice>" here.)
  grep -q -i -E 'text="DU[^ "]{1,3}A AFTER THE ADHAN"' "$OUT/ui.xml" && pass "the ended screen shows the du'a after the Adhan" || fail "the du'a after the Adhan is not on the ended screen (see ui_ended.xml)"
  grep -q -E 'text="(Adhan|Sound) finished' "$OUT/ui.xml" && fail "the ended screen still says the sound has finished" || pass "no \"finished\" line on the ended screen"
  read -r X1 Y1 X2 Y2 <<<"$(bounds Done)"
  if [ -n "${X1:-}" ]; then
    grep -q -E '(text|content-desc)="Stop"' "$OUT/ui.xml" && fail "Stop is still offered after the end" || pass "after the end only Done is offered"
    adb shell input tap $(((X1 + X2) / 2)) $(((Y1 + Y2) / 2)); sleep 3
    on_screen && fail "Done did not close the screen" || pass "Done closed the screen"
  else
    fail "Done was not found after the Adhan's end (see ui_ended.xml)"
  fi
else
  fail "the ringing screen did not come up the third time"; shot ring_missing_2
fi

adb shell input keyevent KEYCODE_WAKEUP
adb logcat -d | grep -E "AndroidRuntime|FATAL|NoorE2E" > "$OUT/app_log.txt" || true
log "done: $FAILURES failed"
exit $FAILURES
