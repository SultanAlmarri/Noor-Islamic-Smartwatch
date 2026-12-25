#!/usr/bin/env bash
# (25 December 2026) The volume keys while the Adhan sounds and another app is in front (alerts/VolumeKeys.kt), and what
# becomes of the headphones' play button, on a real Android system (an emulator), beside a second music app
# (tools/devicetest/otherplayer, silence on the music stream).
#
#   tools/devicetest/volume_keys.sh <debug apk> <other player's apk> <output dir> [scenario ...]
#
#   paused    music paused before the Adhan: after it, the headphones' play button starts that music (every Android)
#   playing   music playing: it goes on by itself after the Adhan, and answers the button (every Android)
#   screen    music playing, the phone lying locked with its screen off: the ringing screen comes, the music pauses for the
#             Adhan and goes on after it (every Android; Android 15 refuses it at first, AlertPlayer.askFocusAgain)
#   key       Settings in front, no ringing screen: from Android 17 on a volume key stops the Adhan and changes no volume;
#             before Android 17 Minhad has no media session and the key does what Android does with it (VolumeKeys.FROM)
#   held      the same with the key held down: its repeats do not turn the media volume (Android 17)
#   call      a phone call while the Adhan sounds: the Adhan ends, a volume key leaves the call alone, and nothing of the
#             Adhan comes back when the call is over (every Android)
#
# Every scenario prints PASS or FAIL (steps.txt); the exit code is the number of failures. What it does not show: a real
# headset or car (the button is sent with `input keyevent`), Bluetooth's own volume, and a phone maker's changes.
set -u
APK="$1"; OTHER="$2"; OUT="$3"; shift 3
SCEN=("$@"); [ ${#SCEN[@]} = 0 ] && SCEN=(paused playing screen key held call)
PKG=com.noor.smartwatch; HOOK=$PKG/com.noor.app.debug.TestHookReceiver; P=dev.test.otherplayer
export MSYS_NO_PATHCONV=1
FAILURES=0; mkdir -p "$OUT"
log() { echo "[volume_keys $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
adb() { timeout 90 "$(type -P adb)" "$@" < /dev/null; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; FAILURES=$((FAILURES + 1)); }
players() { adb shell dumpsys audio | grep -E "u/pid:$APP_UID/" | grep "state:started" | grep -c "USAGE_ALARM"; }
volume() { adb shell cmd media_session volume --stream "$1" --get 2>/dev/null | tr -d '\r' | grep -o 'volume is [0-9]*' | grep -o '[0-9]*'; }
holder() { adb shell dumpsys media_session | tr -d '\r' | grep -i "media button session is" | sed 's/^ *//' | head -1; }
ours() { adb shell dumpsys media_session | grep -c "MinhadRing"; }
said() { adb logcat -d -s OtherPlayer:I | tr -d '\r' | grep -c "OtherPlayer: .*$1"; }
music() { adb shell am start-foreground-service -n $P/.OtherPlayer -a "$1" >/dev/null; sleep 2; }
settings() { adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2; }
ring_window() { adb shell dumpsys window | grep -E "mCurrentFocus" | grep -q "AdhanAlertActivity"; }
quiet() { adb shell am force-stop $PKG; adb shell am force-stop $P; adb shell input keyevent KEYCODE_HOME; sleep 2; }
# The test Adhan in 10 s, at most $1 s long, the phone in use with Settings in front; waits for its sound.
ring() {
  adb logcat -c
  adb shell am broadcast -a com.noor.smartwatch.debug.SETUP -n $HOOK --ei seconds 10 --ei max "$1" --es prayer MAGHRIB >/dev/null
  settings
  for _ in $(seq 1 50); do [ "$(players)" -ge 1 ] && { sleep 2; return 0; }; sleep 0.5; done
  fail "$S: the Adhan did not sound"; return 1
}
silent_within() { for _ in $(seq 1 $(($1 * 2))); do [ "$(players)" = 0 ] && return 0; sleep 0.5; done; return 1; }
# The end of the Adhan: a volume key where that stops it from any app, else its own limit.
finish() { [ "$SDK" -ge 37 ] && adb shell input keyevent KEYCODE_VOLUME_DOWN; silent_within 45 || fail "$S: the Adhan did not end"; sleep 2; }

run() {
  S=$1; log "---- $S ----"
  adb shell cmd media_session volume --stream 3 --set 5 >/dev/null 2>&1
  case "$S" in
  paused|playing)
    settings; music PLAY; [ "$S" = paused ] && music PAUSE
    log "$S: before: $(holder)"
    if ring 25; then
      log "$S: during: $(holder), Minhad's sessions: $(ours)"
      finish; log "$S: after:  $(holder)"
      if [ "$S" = playing ]; then
        # (Android 15's emulator refuses the Adhan the sound's focus, "blocked by hardening": the music is never told to pause, and
        # plays on under it. Seen on every build there, and no matter of the keys: told, not failed.)
        if [ "$(said 'plays by focus')" -ge 1 ]; then pass "$S: the music goes on by itself"
        elif [ "$(said 'pauses by focus')" = 0 ]; then log "$S: the music was never told to pause: $(adb logcat -d | grep -m1 -oE 'Focus request DENIED|focus request blocked by hardening')"
        else fail "$S: the music does not go on"; fi
        adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
        [ "$(said 'pauses by \(button\|command\)')" -ge 1 ] && pass "$S: the button pauses it" || fail "$S: the button does not reach the music app"
      fi
      adb logcat -c; adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 3
      [ "$(said 'plays by \(button\|command\)')" -ge 1 ] && pass "$S: the headphones' play button starts the music after the Adhan" || fail "$S: the headphones' play button does nothing after the Adhan"
    fi ;;
  screen)
    music PLAY; adb shell input keyevent KEYCODE_HOME; adb logcat -c
    adb shell am broadcast -a com.noor.smartwatch.debug.SETUP -n $HOOK --ei seconds 14 --ei max 30 --es prayer MAGHRIB >/dev/null; sleep 3
    adb shell input keyevent KEYCODE_SLEEP
    local front=0; for _ in $(seq 1 60); do ring_window && [ "$(players)" -ge 1 ] && { front=1; break; }; sleep 0.5; done
    if [ $front = 0 ]; then fail "$S: no ringing screen with its Adhan"; else
      for _ in 1 2 3 4 5 6; do [ "$(said 'pauses by focus')" -ge 1 ] && break; sleep 1; done
      log "$S: $(adb logcat -d | grep -cE 'Focus request DENIED|focus request blocked by hardening') time(s) refused by Android"
      [ "$(said 'pauses by focus')" -ge 1 ] && pass "$S: the music pauses for the Adhan" || fail "$S: the music plays on under the Adhan"
      [ "$(players)" -ge 1 ] && pass "$S: the Adhan sounds on" || fail "$S: the Adhan is gone"
      silent_within 60 || fail "$S: the Adhan did not end"; sleep 3
      [ "$(said 'plays by focus')" -ge 1 ] && pass "$S: the music goes on after it" || fail "$S: the music does not go on after the Adhan"
    fi
    adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null; sleep 1 ;;
  key|held)
    if [ "$S" = held ] && [ "$SDK" -lt 37 ]; then log "$S: skipped (Android 17 and later)"; return; fi
    local alarm_before; alarm_before=$(volume 4)
    if ring 40; then
      ring_window && fail "$S: the ringing screen is in front: this shows nothing of the session"
      local before; before=$(volume 3)
      if [ "$SDK" -ge 37 ]; then
        [ "$(ours)" -ge 1 ] && pass "$S: Minhad listens for the keys" || fail "$S: no session of Minhad's"
        if [ "$S" = held ]; then adb shell input keyevent --longpress KEYCODE_VOLUME_DOWN; else adb shell input keyevent KEYCODE_VOLUME_DOWN; fi
        silent_within 4 && pass "$S: a volume key stopped the Adhan with another app in front" || fail "$S: the Adhan goes on after a volume key"
        sleep 4
        [ "$(volume 3)" = "$before" ] && pass "$S: the media volume is as it was ($before)" || fail "$S: the media volume went from $before to $(volume 3)"
        [ "$(volume 4)" = "$alarm_before" ] && pass "$S: the alarm volume is as it was ($alarm_before)" || fail "$S: the alarm volume went from $alarm_before to $(volume 4)"
      else
        adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 3
        [ "$(players)" = 1 ] && pass "$S: before Android 17 the Adhan goes on, as in every release" || fail "$S: the Adhan stopped"
        silent_within 60 || fail "$S: the Adhan did not end"
      fi
      sleep 2; [ "$(ours)" = 0 ] && pass "$S: no session of Minhad's is left" || fail "$S: a session of Minhad's is left"
    fi ;;
  call)
    if ring 60; then
      adb emu gsm call 5550100 >/dev/null; silent_within 12 && pass "$S: the call ended the Adhan" || fail "$S: the Adhan goes on in a call"
      sleep 2; [ "$(ours)" = 0 ] && pass "$S: no session of Minhad's in the call" || fail "$S: Minhad still takes the keys in the call"
      adb logcat -c; adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 2
      adb shell dumpsys telecom | grep -q "RINGING" && pass "$S: the phone still rings for the call after a volume key" || fail "$S: the call no longer rings"
      adb emu gsm cancel 5550100 >/dev/null; sleep 30
      [ "$(players)" = 0 ] && ! adb logcat -d -s NoorAlert:I | grep -q "Sound started" && pass "$S: nothing comes back when the call is over" || fail "$S: the Adhan came back after the call"
    fi ;;
  esac
  quiet
}

log "start"; adb wait-for-device
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r'); log "Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $SDK)"
adb shell settings put system screen_off_timeout 1800000; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard 2>/dev/null
adb install -r -g "$APK" | tail -1; adb install -r -g "$OTHER" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
for _ in 1 2 3 4 5; do adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow; adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q allow && break; sleep 2; done
APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p' | head -1)
timeout 1500 "$(type -P adb)" logcat -v time > "$OUT/logcat.txt" 2>/dev/null &
for s in "${SCEN[@]}"; do run "$s"; done
log "done: $FAILURES failed"
exit $FAILURES
