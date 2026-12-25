#!/usr/bin/env bash
# (25 December 2026) The net under a ring (alerts/RingNet.kt) on a real Android system (an emulator, with root): Android
# ends Minhad in the middle of an Adhan (kill -9, as for memory or a phone maker's battery rule), and the ring must come
# back by itself, once; never after the user's own stop.
#
#   tools/devicetest/ring_net.sh <debug apk> <output dir> [scenario ...]
#
#   cut        ended after 4 s: the sound is back (how long it was silent is printed; the owner was told 15 to 24 s), the
#              ringing screen too; Stop's key stops it, and it does not come back again
#   twice      ended again after it came back: silent for good (once only)
#   stop-kill  stopped by a volume key and Minhad ended at once: it never comes back
#   active     stopped in Android's own list of active apps (Android 13+; cmd activity stop-app): never comes back
#   force      force-stopped: never comes back
#   alarm      one of the user's alarms comes in the silence: it sounds alone, the Adhan does not come back over it, and the
#              prayer's note is in the shade
#   limit      "Stop after" 60 s: it comes back and ends 60 s after its own beginning, not later
#   own        one of the user's own recordings: goes on in that recording
#   saver      Battery Saver, unplugged, the phone in Doze: it comes back all the same
#
# Every scenario prints PASS or FAIL (steps.txt); the exit code is the number of failures. What it does not show: a phone
# maker's own battery rules, or Android's own reasons for ending an app that plays (kill -9 stands for them).
set -u
APK="$1"; OUT="$2"; shift 2
SCEN=("$@"); [ ${#SCEN[@]} = 0 ] && SCEN=(cut twice stop-kill active force alarm limit own saver)
PKG=com.noor.smartwatch; HOOK=$PKG/com.noor.app.debug.TestHookReceiver
NOTE=4204   # (AlertNotifications.idFor(MAGHRIB))
export MSYS_NO_PATHCONV=1
FAILURES=0; mkdir -p "$OUT"
log() { echo "[ring_net $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
adb() { timeout 90 "$(type -P adb)" "$@" < /dev/null; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; FAILURES=$((FAILURES + 1)); }
ready() {
  adb wait-for-device
  for _ in $(seq 1 150); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && adb shell pm path android >/dev/null 2>&1 && return 0; sleep 2; done
  return 1
}
pid() { adb shell pidof $PKG | tr -d '\r'; }
players() { adb shell dumpsys audio | grep -E "u/pid:$APP_UID/" | grep "state:started" | grep -c "USAGE_ALARM"; }
# When a sound of Minhad's began, by the phone's clock (ms), one line each.
starts() { adb logcat -d -v epoch -s NoorAlert:I | tr -d '\r' | grep "Sound started" | sed -E 's/^ *([0-9]+)\.([0-9]{3}).*/\1\2/'; }
on_screen() {
  adb shell dumpsys activity activities | grep -E "(topResumedActivity|mResumedActivity|ResumedActivity:)" | grep -q "AdhanAlertActivity" && return 0
  adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q "AdhanAlertActivity"
}
locked() { adb shell dumpsys window policy | tr -d '\r' | grep -qE "showing=true|isStatusBarKeyguard=true|mShowingLockscreen=true"; }
# The sounding Adhan's own notification (AlertNotifications.ID_PLAYING or ID_PLAYING_2), with its button.
playing_note() { adb shell dumpsys notification --noredact | tr -d '\r' | awk -v p="pkg=$PKG" '/NotificationRecord\(/{on=index($0,p) && ($0 ~ / id=410[01] /)} on && /"Stop"/{found=1} END{exit !found}'; }
note() { adb shell dumpsys notification --noredact | tr -d '\r' | grep -E "NotificationRecord\(" | grep "pkg=$PKG" | grep -q " id=$NOTE "; }
spare() { adb shell dumpsys alarm | tr -d '\r' | grep -A12 "Alarm{" | grep -c "tag=.*com.noor.alerts.SPARE"; }
hook() { local word=$1; shift; adb shell am broadcast -a com.noor.smartwatch.debug.$word -n $HOOK "$@" >/dev/null; for _ in $(seq 1 30); do adb logcat -d -s NoorE2E:I | grep -q "$word done\|${word%_*} done" && return 0; sleep 1; done; return 1; }
record() { adb shell am broadcast -a com.noor.smartwatch.debug.DUMP -n $HOOK >/dev/null; sleep 3; adb logcat -d -s NoorE2E:I | grep "RECORD.*test=true" | tail -1 | sed 's/^.*RECORD //' | cut -c1-260; }
quiet() { adb shell input keyevent KEYCODE_WAKEUP; adb shell am force-stop $PKG; sleep 2; }
# The test Adhan (Maghrib) in 12 s, at most $1 s long, the screen off; waits for its sound. $2...: more for the hook.
ring() {
  local max=$1; shift
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
  adb logcat -c
  hook SETUP --ei seconds 12 --ei max "$max" --es prayer MAGHRIB "$@" || { fail "$S: the hook did not answer"; return 1; }
  adb shell input keyevent KEYCODE_SLEEP
  for _ in $(seq 1 60); do [ -n "$(starts)" ] && return 0; sleep 0.5; done
  fail "$S: the Adhan did not sound"; return 1
}
KILLED=0
kill_it() { # (as Android does it: no word to the app)
  local p; p=$(pid); KILLED=$(adb shell "date +%s%3N; kill -9 $p" | tr -d '\r' | head -1)
  sleep 1; log "$S: process $p ended $(( KILLED - $(starts | tail -1) )) ms after its sound began"
}
# Waits up to $1 s for a sound begun after the last kill: sets SILENT (ms), or fails.
SILENT=
back() {
  SILENT=
  for _ in $(seq 1 "$1"); do
    local s; s=$(starts | awk -v k="$KILLED" '$1 > k' | head -1)
    [ -n "$s" ] && { SILENT=$((s - KILLED)); return 0; }; sleep 1
  done
  return 1
}
stays_silent() { # <s> <why>
  for _ in $(seq 1 $(($1 / 3))); do
    [ -n "$(starts | awk -v k="$KILLED" '$1 > k' | head -1)" ] && { fail "$S: the sound came back $2"; return 1; }
    sleep 3
  done
  [ "$(players)" = 0 ] && pass "$S: silent for $1 s $2" || { fail "$S: still sounding $2"; return 1; }
}
# The user's Stop: a volume key where that stops it (the ringing screen in front, or Android 17), else the notification's Stop
# (the same intent its button sends; the shell may send it because the emulator runs adb as root).
HOW=
stop_it() {
  if on_screen || [ "$SDK" -ge 37 ]; then HOW="a volume key"; adb shell input keyevent KEYCODE_VOLUME_DOWN
  else HOW="the notification's Stop"; adb shell am startservice -n $PKG/com.noor.alerts.AdhanService -a com.noor.alerts.STOP >/dev/null; fi
}
now() { adb shell date +%s%3N | tr -d '\r'; }

run() {
  S=$1; log "---- $S ----"
  case "$S" in
  cut|saver)
    if [ "$S" = saver ]; then adb shell dumpsys battery unplug >/dev/null; adb shell settings put global low_power 1; fi
    if ring 170; then
      sleep 4; [ "$S" = saver ] && { adb shell dumpsys deviceidle force-idle >/dev/null; log "Doze: $(adb shell dumpsys deviceidle get deep | tr -d '\r'), saver: $(adb shell settings get global low_power | tr -d '\r')"; }
      kill_it
      if back 60; then
        [ "$SILENT" -le 30000 ] && pass "$S: back by itself after $SILENT ms of silence" || fail "$S: back only after $SILENT ms of silence"
        # (Locked: the ringing screen. Unlocked and in use, as an emulator without a lock is once the first ringing screen has
        # gone with its process: Android shows the notification with its Stop instead, as for any ring.)
        sleep 5
        if on_screen; then pass "$S: the ringing screen is there"
        elif locked; then fail "$S: locked, and no ringing screen"
        else playing_note && pass "$S: the phone is unlocked: the notification with Stop is there" || fail "$S: neither the ringing screen nor its notification"; fi
        [ "$(players)" = 1 ] && pass "$S: one sound" || fail "$S: $(players) sounds"
        adb exec-out screencap -p > "$OUT/$S-back.png"
        stop_it; KILLED=$(now); sleep 3
        stays_silent 33 "after $HOW"; [ "$(spare)" = 0 ] && pass "$S: no spare left" || fail "$S: a spare alarm is left"
        log "$S: $(record)"
      else fail "$S: the sound did not come back within 60 s"; fi
    fi
    [ "$S" = saver ] && { adb shell dumpsys deviceidle unforce >/dev/null; adb shell settings put global low_power 0; adb shell dumpsys battery reset >/dev/null; } ;;
  twice)
    if ring 170; then
      sleep 4; kill_it
      if back 60; then
        log "$S: back after $SILENT ms"; sleep 12; [ "$(spare)" = 0 ] && pass "$S: no net under the second part" || fail "$S: a second spare alarm"
        kill_it; stays_silent 45 "once ended a second time"; log "$S: $(record)"
      else fail "$S: the sound did not come back the first time"; fi
    fi ;;
  stop-kill)
    if ring 170; then
      for _ in $(seq 1 15); do on_screen && break; sleep 1; done; sleep 3
      local p; p=$(pid); KILLED=$(adb shell "input keyevent KEYCODE_VOLUME_DOWN; date +%s%3N; kill -9 $p" | tr -d '\r' | head -1)
      stays_silent 45 "stopped by a key, then ended at once"; log "$S: $(record)"
    fi ;;
  active)
    [ "$SDK" -ge 33 ] || { log "$S: skipped (Android 13 and later)"; return; }
    if ring 170; then
      sleep 4; KILLED=$(now); adb shell cmd activity stop-app $PKG; sleep 2
      log "$S: process now: '$(pid)', Android's reason: $(adb shell dumpsys activity exit-info $PKG | tr -d '\r' | grep -m1 -oE "reason=[^)]*\) subreason=[^)]*\)|reason=.*" | cut -c1-90)"
      [ "$(spare)" -ge 1 ] && log "$S: Android left the spare alarm standing"
      stays_silent 45 "after the user's Stop in the list of active apps"
      note && pass "$S: the prayer's note is in the shade" || fail "$S: no note of the prayer"
      log "$S: $(record)"
    fi ;;
  force)
    if ring 170; then
      sleep 4; KILLED=$(now); adb shell am force-stop $PKG; sleep 1; [ "$(spare)" = 0 ] && pass "$S: Android has taken the spare away" || fail "$S: the spare stands"
      stays_silent 45 "after a force stop"
    fi ;;
  alarm)
    if ring 170; then
      sleep 2; adb shell am broadcast -a com.noor.smartwatch.debug.ALARM_RING -n $HOOK --ei seconds 12 --ei snooze 5 --es label Bus >/dev/null; sleep 3
      kill_it
      if back 40; then
        log "$S: a sound after $SILENT ms"; sleep 25
        [ "$(players)" = 1 ] && pass "$S: one sound" || fail "$S: $(players) sounds"
        [ "$(starts | awk -v k="$KILLED" '$1 > k' | wc -l)" = 1 ] && pass "$S: the alarm goes on alone, the Adhan does not come back over it" || fail "$S: more than one sound began"
        note && pass "$S: the prayer's note is in the shade" || fail "$S: no note of the prayer"
        log "$S: $(record)"
      else fail "$S: the alarm did not sound"; fi
    fi ;;
  limit)
    if ring 60; then
      local first; first=$(starts | tail -1); sleep 3; kill_it
      if back 60; then
        log "$S: back after $SILENT ms"
        for _ in $(seq 1 80); do [ "$(players)" = 0 ] && break; sleep 0.5; done
        # (What is left of the limit is set as the spare comes, and counts from the sound's return, seconds later on a busy emulator.)
        local whole=$(( $(now) - first )); [ $whole -ge 55000 ] && [ $whole -le 75000 ] && pass "$S: over $whole ms after its own beginning (60 s asked)" || fail "$S: over $whole ms after its own beginning (60 s asked)"
        log "$S: $(record)"
      else fail "$S: the sound did not come back"; fi
    fi ;;
  own)
    # (170 s of silence, 8000 Hz, 8 bits: 1360000 bytes of sound after the 44 of the header.)
    { printf 'RIFF\xa4\xc0\x14\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x01\x00\x40\x1f\x00\x00\x40\x1f\x00\x00\x01\x00\x08\x00data\x80\xc0\x14\x00'
      head -c 1360000 /dev/zero | tr '\0' '\200'; } > "$OUT/own.wav"
    printf '[{"id":"custom.own","name":"My recording","seconds":170,"ext":"wav","bytes":%s,"added":1}]' "$(stat -c %s "$OUT/own.wav")" > "$OUT/index.json"
    adb push "$OUT/own.wav" /data/local/tmp/own.wav >/dev/null; adb push "$OUT/index.json" /data/local/tmp/index.json >/dev/null; adb shell chmod 644 /data/local/tmp/own.wav /data/local/tmp/index.json
    adb shell "run-as $PKG sh -c 'mkdir -p files/sounds/custom; cp /data/local/tmp/own.wav /data/local/tmp/index.json files/sounds/custom/; ls files/sounds/custom'" | tr -d '\r' | tr '\n' ' '; echo
    if ring 0 --es mode CUSTOM --es sound custom.own; then
      sleep 4; kill_it
      if back 60; then
        pass "$S: back after $SILENT ms"; sleep 6; stop_it; sleep 3
        local r; r=$(record); log "$S: $r"; echo "$r" | grep -q "outcome=PLAYED " && pass "$S: the history: played, in the chosen recording" || fail "$S: the history does not say PLAYED"
      else fail "$S: the sound did not come back"; fi
    fi ;;
  esac
  quiet
}

log "start"; ready || { log "device not ready"; exit 1; }
adb root >/dev/null 2>&1; sleep 3; ready || { log "device not ready after adb root"; exit 1; }
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r'); log "Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $SDK)"
adb shell settings put system screen_off_timeout 1800000; adb shell settings put secure anr_show_background 0
adb install -r -g "$APK" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
for _ in 1 2 3 4 5; do adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow; adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q allow && break; sleep 2; done
adb shell appops set $PKG USE_FULL_SCREEN_INTENT allow 2>/dev/null
for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 0; done
adb logcat -G 16M >/dev/null 2>&1
APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p')
timeout 2400 "$(type -P adb)" logcat -v epoch > "$OUT/logcat.txt" 2>/dev/null &
for s in "${SCEN[@]}"; do run "$s"; done
log "done: $FAILURES failed"
exit $FAILURES
