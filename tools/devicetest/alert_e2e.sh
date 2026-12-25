#!/usr/bin/env bash
# End-to-end Adhan test on a real Android system (an emulator in CI, or a phone over adb).
#
# For each scenario it installs the debug app, sets it up through the debug-only hook (Dubai, alerts on, the Adhan
# limited to 30 s), arms a real test alarm, then kills Noor's process, turns the screen off and (where the scenario
# allows) forces Doze. It passes only if Android itself reports the Adhan playing on the alarm stream from Noor's
# process (dumpsys audio), keeps playing, and Noor's own history records how long it played.
#
#   normal    exact alarms allowed, ringer normal          → the chosen Adhan must play ≥ 25 s
#   vibrate   exact alarms allowed, ringer on vibrate      → the chosen Adhan must still play ≥ 25 s (the 0.9 fix)
#   no-exact-closed  "Alarms & reminders" denied, Noor closed, the countdown's service (below) ended → Android refuses
#             Noor's player; the backup notification (a short Adhan played by Android) must be posted. This is what Noor
#             promises without exact alarms, on every version of Android; nothing else counts here
#   no-exact  the same as the phone is, the service left alone → that backup, or the chosen Adhan ≥ 25 s where Android
#             lets it start. (25 December 2026) It does while Noor's own foreground service holds the prayer
#             notification's countdown (StatusCountdownService: as a Live Update, from Android 16, or in digits that are
#             not the phone's); Android's reason ("code PROC_STATE_FGS") and whether that service ran are printed. It is
#             no promise: the notification may be off, or the service ended. Until then this scenario waited ten minutes
#             on Android 17 for a backup that was not needed, and failed
#   scheduled the real prayer alarm, not the test button: the device clock is moved to 45 s before the next prayer
#             and the scheduled path fires (alarm → planner → receiver → service) → the Adhan must play ≥ 25 s
#   scheduled-hardened  the same with Android 17's background-audio hardening forced to its strictest level
#             (cmd audio set-enable-hardening enable; skipped below Android 17)
#
# "Noor's process killed": `am kill` leaves a process that a foreground service holds, so on Android 17 it lives on in
# every scenario but the first (which runs before the service has started) and no-exact-closed; the log says which.
#
# Usage: alert_e2e.sh <app-debug.apk> [normal|vibrate|no-exact|no-exact-closed|scheduled|scheduled-hardened|all]
# What this does not prove: that a person hears it (emulators have no speaker), or how a specific phone maker's battery
# manager behaves. Those need a real phone: see docs/ALERTS.md, "Testing on a phone".
set -u
APK="$1"; WHICH="${2:-all}"
# E2E_LOG=<file>: also write everything to that file (CI keeps it as an artifact).
if [ -n "${E2E_LOG:-}" ]; then exec > >(tee -a "$E2E_LOG") 2>&1; fi
PKG=com.noor.smartwatch
HOOK="$PKG/com.noor.app.debug.TestHookReceiver"
FAILURES=0

say() { echo "[alert-e2e:$S] $*"; }
# Ready means more than "booted": Android's package and settings services answer (on a slow emulator they can come up
# minutes after boot, or restart once after it).
wait_ready() {
  adb wait-for-device
  for _ in $(seq 1 150); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && adb shell pm path android >/dev/null 2>&1 \
      && adb shell settings get global auto_time >/dev/null 2>&1; then return 0; fi
    sleep 2
  done
  echo "[alert-e2e] Android did not become ready"; return 1
}
records() {
  adb logcat -c
  adb shell am broadcast -a com.noor.smartwatch.debug.DUMP -n "$HOOK" >/dev/null
  for _ in $(seq 1 20); do adb logcat -d -s NoorE2E:I | grep -q "DUMP done" && break; sleep 1; done
  adb logcat -d -s NoorE2E:I | grep "RECORD" | sed 's/^.*RECORD /  /'
}
alarm_players() { adb shell dumpsys audio | grep -E "u/pid:$APP_UID/" | grep "state:started" | grep -c "USAGE_ALARM"; }
# Does the prayer notification's countdown hold Noor in the foreground now?
COUNTDOWN="$PKG/com.noor.app.notify.StatusCountdownService"
held() { adb shell dumpsys activity services "$COUNTDOWN" | grep -q "isForeground=true"; }
# Android's own line on whether, and why, the Adhan's player may start: "Allowed" or "Disallowed", and its code.
why_started() {
  adb logcat -d -s ActivityManager:V | grep "Background started FGS" | grep "act=com.noor.alerts.PLAY" | tail -1 \
    | sed -E 's/^.*Background started FGS: ([A-Za-z]+) .*uidState: *([A-Z]+).*code:([A-Z_]+);.*reasonCode:([A-Z_]+).*/\1, uidState \2, code \3 (the broadcast: \4)/; s/^.*Background started FGS: ([A-Za-z]+) .*uidState: *([A-Z]+).*code:([A-Z_]+);.*/\1, uidState \2, code \3/'
}

run() {
  S="$1"
  say "---- scenario $S ----"
  local installed=0
  for _ in 1 2 3; do
    if adb install -r -g "$APK" >/dev/null; then installed=1; break; fi
    say "install failed; waiting for Android to be ready"; wait_ready
  done
  # A scenario that could not even install the app has failed: it must never count as passed.
  [ $installed = 1 ] || { say "FAILED (install)"; FAILURES=$((FAILURES + 1)); return 1; }
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
  local installed_at=$SECONDS
  local NOEXACT=false; case "$S" in no-exact*) NOEXACT=true ;; esac
  local want=allow; [ $NOEXACT = true ] && want=deny
  # Right after an install, Android can take a moment to apply the app-op: wait until it reads back as set.
  for _ in $(seq 1 20); do
    adb shell appops set $PKG SCHEDULE_EXACT_ALARM $want
    adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q "$want" && break
    sleep 1
  done
  adb shell cmd media_session volume --stream 4 --set 5 >/dev/null 2>&1 || adb shell media volume --stream 4 --set 5 >/dev/null 2>&1 || true
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
  APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p')
  VIB=false; [ "$S" = vibrate ] && VIB=true
  local expect_exact=true; [ $NOEXACT = true ] && expect_exact=false
  # (More time where the service is ended first.)
  local secs=45; [ "$S" = no-exact-closed ] && secs=90
  local SCHED=false; case "$S" in scheduled*) SCHED=true ;; esac
  if [ "$S" = scheduled-hardened ]; then
    adb shell cmd audio set-enable-hardening enable && say "background-audio hardening: enable (strictest)"
  fi
  for attempt in 1 2 3; do
    adb logcat -c
    adb shell am broadcast -a com.noor.smartwatch.debug.SETUP -n "$HOOK" --ei seconds $secs --ei max 30 --ez vibrate $VIB --ez scheduled $SCHED >/dev/null
    for _ in $(seq 1 30); do adb logcat -d -s NoorE2E:I | grep -q "SETUP done" && break; sleep 1; done
    local line; line="$(adb logcat -d -s NoorE2E:I | grep 'SETUP done' | sed 's/^.*SETUP/SETUP/')"
    say "$line"
    # The scenario is only meaningful if the app saw the permission state the scenario is about.
    echo "$line" | grep -q "exact=$expect_exact" && break
    say "exact alarms not yet as expected; setting again (attempt $attempt)"
    adb shell appops set $PKG SCHEDULE_EXACT_ALARM $want; sleep 3
  done
  if [ "$SCHED" = true ]; then
    # Move the clock to 45 s before the next real prayer alarm; Android re-arms Noor's alarms on the time change.
    local next_ms; next_ms=$(echo "$line" | sed -n 's/.*NEXT at=\([0-9]*\).*/\1/p')
    [ -z "$next_ms" ] && { say "FAIL: no next prayer alarm armed"; FAILURES=$((FAILURES + 1)); return; }
    local t=$(( next_ms / 1000 - 45 ))
    adb shell "date -u $(date -u -d @$t +%m%d%H%M%Y.%S)" >/dev/null
    say "clock moved to $(date -u -d @$t +%H:%M:%S) UTC, 45 s before the next prayer alarm ($(date -u -d @$((next_ms / 1000)) +%H:%M:%S) UTC)"
    sleep 4
  fi
  # Noor in the background, its process killed, the screen off, the device in Doze: as at a real prayer time at night.
  adb shell input keyevent KEYCODE_HOME; sleep 3
  if [ "$S" = no-exact-closed ]; then
    # For 20 s after an update Android lets the countdown's service start again; ended after that, it stays ended.
    while [ $((SECONDS - installed_at)) -lt 25 ]; do sleep 1; done
    adb shell am stopservice -n "$COUNTDOWN" >/dev/null 2>&1; sleep 1
  fi
  # (Android may still count an app that has just left the screen as in use: asked again, unless a service holds it.)
  for _ in 1 2 3 4; do
    adb shell am kill $PKG; sleep 2
    [ -z "$(adb shell pidof $PKG | tr -d '\r')" ] && break; held && break
  done
  if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then say "Noor's process is gone"
  elif held; then say "Noor's process lives on: the countdown's foreground service holds it"
  else say "warning: Noor's process is still alive"; fi
  adb shell input keyevent KEYCODE_SLEEP
  [ $NOEXACT = false ] && adb shell dumpsys deviceidle force-idle >/dev/null && say "device forced into Doze"

  local ok=1 full=0
  if [ $NOEXACT = true ]; then
    # Inexact alarms may come late; wait up to 10 minutes for the Adhan, or for the backup notification.
    ok=0
    for _ in $(seq 1 120); do
      if [ "$(alarm_players)" -gt 0 ]; then
        full=1; ok=1; say "Android reports Noor playing on the alarm stream, without exact alarms"
        say "Android on its start: $(why_started); the countdown's service: $(held && echo running || echo "not running")"
        sleep 15
        [ "$(alarm_players)" -gt 0 ] && say "still playing 15 s later" || { say "FAIL: playback stopped within 15 s"; ok=0; }
        break
      fi
      if adb shell dumpsys notification --noredact | grep -q "channel=noor_adhan_backup"; then
        ok=1
        say "Android on the Adhan's start: $(why_started); the countdown's service: $(held && echo running || echo "not running")"
        # Informational: Android's own notification player (system uid 1000) sounding on the alarm stream.
        sleep 2
        if adb shell dumpsys audio | grep -E "u/pid:1000/" | grep "state:started" | grep -q "USAGE_ALARM"; then
          say "Android's notification player is sounding the backup Adhan on the alarm stream"
        else
          say "note: Android's player was not seen sounding (it may already have finished, or the ringer setting held it back)"
        fi
        break
      fi
      sleep 5
    done
    if [ $full = 0 ]; then
      [ $ok = 1 ] && say "backup notification posted (Android plays its short Adhan)" || say "FAIL: neither the Adhan nor a backup notification"
    fi
  else
    local seen=0
    for _ in $(seq 1 60); do
      if [ "$(alarm_players)" -gt 0 ]; then seen=1; break; fi
      sleep 2
    done
    if [ $seen = 1 ]; then
      say "Android reports Noor playing on the alarm stream"
      sleep 15
      [ "$(alarm_players)" -gt 0 ] && say "still playing 15 s later" || { say "FAIL: playback stopped within 15 s"; ok=0; }
    else
      say "FAIL: Android never reported Noor playing on the alarm stream"; ok=0
      adb shell dumpsys audio | grep -E "u/pid:$APP_UID/" | head -5
    fi
  fi
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell input keyevent KEYCODE_WAKEUP
  sleep 20 # let a 30 s Adhan finish and the history be written
  local list; list="$(records)"
  echo "$list"
  adb logcat -d | grep -i "AudioHardening" | grep -i "$PKG" | head -5 | sed 's/^/  [hardening] /'
  case "$S" in
    scheduled*)
      echo "$list" | grep -q "test=false outcome=PLAYED " || { say "FAIL: history has no scheduled (non-test) PLAYED entry"; ok=0; }
      local ms; ms=$(echo "$list" | grep "test=false" | grep -m1 "outcome=PLAYED " | sed -n 's/.*playedMs=\([0-9]*\).*/\1/p')
      [ "${ms:-0}" -ge 25000 ] && say "scheduled Adhan played ${ms} ms" || { say "FAIL: scheduled Adhan played only ${ms:-0} ms"; ok=0; } ;;
    normal|vibrate)
      echo "$list" | grep -q "outcome=PLAYED " || { say "FAIL: history does not say PLAYED"; ok=0; }
      local ms; ms=$(echo "$list" | grep -m1 "outcome=PLAYED " | sed -n 's/.*playedMs=\([0-9]*\).*/\1/p')
      [ "${ms:-0}" -ge 25000 ] && say "played ${ms} ms" || { say "FAIL: played only ${ms:-0} ms"; ok=0; } ;;
    no-exact*)
      # The test alarm's own entry: a real prayer may fall into the wait.
      local mine; mine=$(echo "$list" | grep -m1 "test=true")
      local late; late=$(echo "$mine" | sed -n 's/.*delayMs=\([0-9]*\).*/\1/p')
      if [ $full = 1 ] && [ "$S" = no-exact-closed ]; then
        say "FAIL: the chosen Adhan started though nothing should have let it: the promised backup was not tested"; ok=0
      elif [ $full = 1 ]; then
        local ms; ms=$(echo "$mine" | grep "outcome=PLAYED " | sed -n 's/.*playedMs=\([0-9]*\).*/\1/p')
        [ "${ms:-0}" -ge 25000 ] && say "the chosen Adhan played ${ms} ms, ${late:-?} ms late (better than promised: the promise is no-exact-closed)" || { say "FAIL: the chosen Adhan played only ${ms:-0} ms"; ok=0; }
      else
        echo "$mine" | grep -q "outcome=BACKUP_SOUND" && say "the backup came ${late:-?} ms late" || { say "FAIL: history does not say BACKUP_SOUND"; ok=0; }
      fi ;;
  esac
  [ "$S" = vibrate ] && adb shell cmd audio set-ringer-mode NORMAL >/dev/null 2>&1
  [ "$S" = scheduled-hardened ] && adb shell cmd audio set-enable-hardening disable >/dev/null 2>&1
  if [ $ok = 1 ]; then say "PASS"; else say "FAILED"; FAILURES=$((FAILURES + 1)); fi
}

wait_ready || { echo "Scenarios failed: device not ready"; exit 1; }
# The scheduled scenarios move the device clock, which needs root (emulator images allow it).
adb root >/dev/null 2>&1; sleep 3; wait_ready || { echo "Scenarios failed: device not ready after adb root"; exit 1; }
adb shell settings put global auto_time 0 >/dev/null 2>&1
# (Android's line on the Adhan's start must still be there when it is read.)
adb logcat -G 16M >/dev/null 2>&1
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "Device: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
if [ "$WHICH" = all ]; then
  for s in normal vibrate no-exact no-exact-closed scheduled; do run "$s"; done
  [ "${SDK:-0}" -ge 37 ] && run scheduled-hardened
else run "$WHICH"; fi
echo "Scenarios failed: $FAILURES"
exit $FAILURES
