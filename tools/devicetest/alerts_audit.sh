#!/usr/bin/env bash
# (16 December 2026) The alerts' reliability audit on a real Android system (an emulator, with root): that the prayers'
# alarms survive what a phone goes through, and ring at their second with their sound and screen.
#
#   tools/devicetest/alerts_audit.sh <debug apk> <output dir> [scenario ...]
#
# Scenarios (all, in this order, when none is named):
#   reboot    a restart with a PIN (the phone stays locked: Direct Boot): every prayer's next alarm armed again from
#             the copy kept for Direct Boot (dumpsys alarm against the place's times), and the next one rings, before
#             the first unlock, over the lock screen; after the unlock, the same alarms.
#   zone      the phone's time zone Dubai → London → Dubai (the place stays Dubai: the alarms keep their instants); the
#             clock put 1 h forward over a prayer (it comes late: a quiet note, no sound); a prayer that has played, the
#             clock put back over it and forward again (not called twice).
#   update    `adb install -r` of the same build: the alarms are armed again.
#   perms     exact alarms denied: what rings (Android's backup Adhan), and the Adhan tab's warning; then notifications
#             revoked too: what rings (nothing may: no Stop could be shown) and the warning.
#   saver     Battery Saver on and the phone in Doze at the prayer's time: the Adhan rings at its second.
#   overlap   an alarm 25 min before Fajr, snoozed on its screen; its snooze comes back during Fajr's Adhan (the Adhan
#             stays, the alarm comes as a note); then one whose snooze rings just before Fajr (the Adhan takes over). One
#             sound of Minhad's at a time, no Adhan lost.
#   volume    the screen off and locked (a PIN): the Adhan's screen over the lock screen, and Volume down stops it.
#
# Each scenario prints PASS/FAIL lines (steps.txt); the whole logcat is in logcat*.txt, dumpsys alarm and audio
# captures and screenshots beside them. The clock and the time zone are moved (root): run it on an emulator only, then
# put the clock back (`adb shell settings put global auto_time 1`). Needs the debug build (its test hook).
set -u
# (Git Bash on Windows would turn the device paths, /sdcard/..., into Windows ones.)
export MSYS_NO_PATHCONV=1
APK="$1"; OUT="$2"; shift 2
SCEN=("$@"); [ ${#SCEN[@]} = 0 ] && SCEN=(reboot zone update perms saver overlap volume)
PKG=com.noor.smartwatch
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
PIN=1234
FAILURES=0
mkdir -p "$OUT"
log() { echo "[audit $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
# (Never from the caller's stdin: an adb inside a pipeline's $(...) would swallow what the pipe carries.)
adb() { timeout 90 "$(type -P adb)" "$@" < /dev/null; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; FAILURES=$((FAILURES + 1)); }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1.png"; }
# (The phone's clock, ms. Its shell's arithmetic is 32-bit: seconds there, the thousands here.)
now_ms() { echo "$(adb shell date +%s | tr -d '\r')000"; }
hhmm() { date -u -d @$(( $1 / 1000 + 4 * 3600 )) +%H:%M:%S; }   # (Dubai time, for the log)
ready() {
  adb wait-for-device
  for _ in $(seq 1 150); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0
    sleep 2
  done
  return 1
}
LOGN=0; LOGPID=
logcat_start() {
  LOGN=$((LOGN + 1))
  "$(type -P adb)" logcat -v time > "$OUT/logcat$LOGN.txt" 2>&1 &
  LOGPID=$!
}
logcat_stop() { [ -n "$LOGPID" ] && kill "$LOGPID" 2>/dev/null; LOGPID=; true; }
# A hook of the debug build, and its lines (tag NoorE2E) up to "<WORD> done".
hook() {
  local word=$1; shift
  adb logcat -c
  adb shell am broadcast -a com.noor.smartwatch.debug.$word -n $HOOK "$@" >/dev/null
  for _ in $(seq 1 30); do adb logcat -d -s NoorE2E:I | grep -q "$word done" && break; sleep 1; done
  adb logcat -d -s NoorE2E:I | grep -E "$word|RECORD" | sed 's/^.*NoorE2E[^:]*: //'
}
# (Read once, unlocked: before the first unlock after a restart the package list does not answer.)
APP_UID=
app_uid() { [ -z "$APP_UID" ] && APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | sed -n 's/.*uid:\([0-9]*\).*/\1/p'); echo "$APP_UID"; }
players() { local u; u=$(app_uid); adb shell dumpsys audio | grep -E "u/pid:$u/" | grep "state:started" | grep -c "USAGE_ALARM"; }
on_screen() {
  adb shell dumpsys activity activities | grep -E "(topResumedActivity|mResumedActivity|ResumedActivity:)" | grep -q "AdhanAlertActivity" && return 0
  adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | grep -q "AdhanAlertActivity"
}
locked() { adb shell dumpsys window | grep -qE "mDreamingLockscreen=true|isKeyguardShowing=true|mShowingLockscreen=true|KeyguardShowing=true"; }
records() { hook DUMP | grep RECORD; }
# The prayers' alarms Android holds for Minhad (origWhen, epoch ms), sorted; $1: the tag (default the prayers' FIRE).
armed() {
  adb shell dumpsys alarm | tr -d '\r' | awk -v want="${1:-com.noor.alerts.FIRE}" '
    /Alarm\{.* com\.noor\.smartwatch\}/ { for (i = 1; i <= NF; i++) if ($i == "origWhen") w = $(i + 1); next }
    /tag=/ { if (w != "" && index($0, want) > 0) print w; w = "" }' | sort -n | uniq
}
# The place's times (TIMES hook): sets T_<PRAYER>_0 / _1 (today, tomorrow at the place), T_NOW.
times() {
  local out; out="$(hook TIMES --ei days 2)"
  echo "$out" > "$OUT/times_last.txt"
  T_NOW=$(echo "$out" | sed -n 's/.*now=\([0-9]*\).*/\1/p' | head -1)
  local i=0
  while read -r line; do
    for p in FAJR SHURUQ DHUHR ASR MAGHRIB ISHA; do
      eval "T_${p}_$i=$(echo "$line" | sed -n "s/.* $p=\([0-9]*\).*/\1/p")"
    done
    i=$((i + 1))
  done < <(echo "$out" | grep "TIMES day=")
  echo "$out" | head -1
}
# Each of the five prayers' next time after the phone's now (what must be armed), sorted.
expected() {
  times >/dev/null
  for p in FAJR DHUHR ASR MAGHRIB ISHA; do
    for i in 0 1 2; do eval "v=\${T_${p}_$i:-}"; [ -n "$v" ] && [ "$v" -gt "$T_NOW" ] && { echo "$v"; break; }; done
  done | sort -n
}
# The next of the five after now: "<PRAYER> <ms>".
next_prayer() {
  times >/dev/null
  local best="" bp=""
  for p in FAJR DHUHR ASR MAGHRIB ISHA; do
    for i in 0 1 2; do eval "v=\${T_${p}_$i:-}"; if [ -n "$v" ] && [ "$v" -gt "$T_NOW" ]; then
      { [ -z "$best" ] || [ "$v" -lt "$best" ]; } && { best=$v; bp=$p; }; break; fi; done
  done
  echo "$bp $best"
}
# Compares Android's armed prayer alarms with the place's times; $1: what for.
check_armed() {
  local a e; a="$(armed | tr '\n' ' ')"; e="$(expected | tr '\n' ' ')"
  adb shell dumpsys alarm > "$OUT/dumpsys_alarm_$1.txt"
  if [ -n "$e" ] && [ "$a" = "$e" ]; then pass "$1: the five prayers' next alarms are armed at their times ($(for v in $e; do printf '%s ' "$(hhmm $v)"; done))"
  else fail "$1: armed [$(for v in $a; do printf '%s ' "$(hhmm $v)"; done)] but the times are [$(for v in $e; do printf '%s ' "$(hhmm $v)"; done)] (dumpsys_alarm_$1.txt)"; fi
}
set_time() { adb shell cmd alarm set-time "$1" >/dev/null; sleep 3; }
# Sets up the place (Dubai), every prayer's Adhan on ($1 s at most), the real alarms armed.
setup() { hook SETUP --ei max "${1:-20}" --ez scheduled true | grep "SETUP done"; }
# Waits up to $1 s for Minhad sounding on the alarm stream; prints the seconds it took ("" if never).
wait_sound() { for s in $(seq 1 "$1"); do [ "$(players)" -gt 0 ] && { echo "$s"; return 0; }; sleep 1; done; return 1; }
# Waits (up to 120 s) until nothing of Minhad sounds, so one scenario's Adhan never runs into the next one's checks.
quiet() { for s in $(seq 1 120); do [ "$(players)" = 0 ] && return 0; sleep 1; done; log "note: still sounding after 120 s"; }
# The ringing of the prayer due at $2 (ms) named $1, the clock put $3 s before it; checks it sounds at its second, on
# its screen, and what the history says. $4: a tag for files.
ring_check() {
  local p=$1 due=$2 before=$3 tag=$4
  set_time $((due - before * 1000))
  log "clock put at $(hhmm $((due - before * 1000))) (Dubai), $before s before $p at $(hhmm $due)"
  adb shell input keyevent KEYCODE_SLEEP
  [ "${DOZE:-0}" = 1 ] && { adb shell dumpsys deviceidle force-idle >/dev/null; log "Doze forced: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"; }
  local s; s=$(wait_sound $((before + 60)))
  if [ -n "$s" ]; then
    local late=$(( ($(now_ms) - due) / 1000 ))
    [ $late -ge -1 ] && [ $late -le 3 ] && pass "$p sounded at its time (first seen sounding $late s after it, by the phone's clock)" || fail "$p first seen sounding $late s after its time"
    sleep 2; on_screen && pass "$p: the Adhan's screen is up" || fail "$p: the Adhan's screen is not up"
    shot "${tag}_ringing"
    adb shell dumpsys audio > "$OUT/dumpsys_audio_${tag}.txt"
  else
    fail "$p never sounded (waited $((before + 60)) s)"
  fi
  [ "${DOZE:-0}" = 1 ] && adb shell dumpsys deviceidle unforce >/dev/null
}
# The history's line for the prayer $1 due at $2 (ms).
record_of() { records | grep "prayer=$1 " | grep "due=$2 " | head -1; }

reset_phone() {
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell locksettings clear --old $PIN >/dev/null 2>&1
  adb shell wm dismiss-keyguard >/dev/null 2>&1
  adb shell cmd alarm set-timezone Asia/Dubai >/dev/null
  adb shell settings put global low_power 0 >/dev/null
  adb shell dumpsys deviceidle unforce >/dev/null
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
  adb shell cmd media_session volume --stream 4 --set 5 >/dev/null 2>&1
}
ce_unlocked() { adb shell dumpsys user | grep -q "State: RUNNING_UNLOCKED"; }
# The first unlock with the PIN (the Adhan's ended screen, if it is up, closed first with Done: it stands over the lock screen).
unlock() {
  for _ in 1 2 3; do
    adb shell input keyevent KEYCODE_WAKEUP; sleep 1
    on_screen && { tap_text Done; sleep 2; }
    adb shell input keyevent KEYCODE_MENU; sleep 1
    adb shell input swipe 540 2000 540 600 300; sleep 1
    adb shell input text $PIN; sleep 0.5; adb shell input keyevent KEYCODE_ENTER; sleep 3
    ce_unlocked && return 0
  done
  return 1
}

# ---- reboot
s_reboot() {
  log "---- reboot (with a PIN: Direct Boot)"
  setup 20; check_armed reboot_before
  adb shell locksettings set-pin $PIN >/dev/null && log "PIN set"
  adb reboot; sleep 15; ready || { fail "the phone did not come back"; return; }
  logcat_stop; adb root >/dev/null 2>&1; sleep 3; ready; logcat_start
  sleep 25
  ce_unlocked && log "warning: credential storage already unlocked" || log "the phone is locked (credential storage not yet available: $(adb shell dumpsys user | grep -m1 'State:' | tr -d '\r' | sed 's/^ *//'))"
  # (Before the first unlock the app's settings cannot be read, nor the TIMES hook: Android's list against the times read before.)
  local a; a="$(armed | tr '\n' ' ')"; adb shell dumpsys alarm > "$OUT/dumpsys_alarm_reboot_locked.txt"
  [ "$a" = "$EXPECT_BEFORE" ] && pass "after the restart, still locked: the five prayers' alarms are armed again at their times" \
    || fail "after the restart, locked: armed [$a] expected [$EXPECT_BEFORE] (dumpsys_alarm_reboot_locked.txt)"
  read -r P DUE <<<"$NEXT_BEFORE"
  ring_check "$P" "$DUE" 40 reboot_locked
  locked && pass "the lock screen is still there (the Adhan's screen over it)" || log "note: the lock screen is not reported showing"
  sleep 25
  unlock && log "unlocked with the PIN" || fail "could not unlock with the PIN"
  sleep 10
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  echo "$r" | grep -q "outcome=PLAYED" && pass "$P before the first unlock: PLAYED ($(echo "$r" | grep -o 'playedMs=[0-9]*'))" || fail "$P before the first unlock: $r"
  check_armed reboot_unlocked
  adb shell locksettings clear --old $PIN >/dev/null && log "PIN cleared"
}

# ---- zone
s_zone() {
  log "---- time zone and clock"
  setup 20
  check_armed zone_dubai
  local before; before="$(armed | tr '\n' ' ')"
  adb shell cmd alarm set-timezone Europe/London >/dev/null; sleep 6
  log "$(times | sed 's/ exact.*//')"
  local a; a="$(armed | tr '\n' ' ')"; adb shell dumpsys alarm > "$OUT/dumpsys_alarm_zone_london.txt"
  [ "$a" = "$before" ] && pass "phone in London (place still Dubai): the alarms keep their instants" || fail "phone in London: armed [$a], before [$before]"
  adb shell cmd alarm set-timezone Asia/Dubai >/dev/null; sleep 6
  check_armed zone_back_dubai
  # The clock put an hour forward over a prayer: it is 40 minutes late, so a quiet note, no sound.
  read -r P DUE <<<"$(next_prayer)"
  set_time $((DUE - 20 * 60000)); sleep 3
  log "clock at $(hhmm $((DUE - 20 * 60000))), 20 min before $P; then one hour forward"
  set_time $((DUE + 40 * 60000))
  local heard=0; for _ in $(seq 1 30); do [ "$(players)" -gt 0 ] && heard=1; sleep 1; done
  [ $heard = 0 ] && pass "an hour forward over $P: no sound (it would be 40 minutes late)" || fail "an hour forward over $P: Minhad sounded"
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  echo "$r" | grep -q "outcome=LATE" && pass "$P is recorded as late, with a quiet note" || fail "$P after the jump: '$r'"
  adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_zone_late.txt"
  check_armed zone_after_jump
  # A prayer that has played; the clock back over it and forward again: not called twice.
  read -r P DUE <<<"$(next_prayer)"
  ring_check "$P" "$DUE" 30 zone_played
  sleep 30
  set_time $((DUE - 5 * 60000))
  log "clock put back to $(hhmm $((DUE - 5 * 60000))), 5 min before $P that has played"
  adb shell dumpsys alarm > "$OUT/dumpsys_alarm_zone_put_back.txt"
  armed | grep -qx "$DUE" && fail "$P (played) is armed again after the clock was put back" || pass "$P (played) is not armed again after the clock was put back"
  set_time $((DUE + 5000))
  heard=0; for _ in $(seq 1 25); do [ "$(players)" -gt 0 ] && heard=1; sleep 1; done
  [ $heard = 0 ] && pass "past $P a second time: no second Adhan" || fail "past $P a second time: Minhad sounded again"
  [ "$(records | grep "prayer=$P " | grep -c "due=$DUE ")" = 1 ] && pass "one history entry for $P" || fail "$(records | grep "prayer=$P " | grep -c "due=$DUE ") history entries for $P"
}

# ---- update
s_update() {
  log "---- app update (install -r of the same build)"
  setup 20; check_armed update_before
  adb install -r "$APK" | tail -1
  sleep 15
  [ -z "$(adb shell pidof $PKG | tr -d '\r')" ] && log "Minhad's process is not running (not opened)" || log "Minhad's process is running"
  check_armed update_after
}

# ---- perms
s_perms() {
  log "---- permissions"
  setup 20
  for _ in $(seq 1 10); do adb shell appops set $PKG SCHEDULE_EXACT_ALARM deny; adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q deny && break; sleep 1; done
  sleep 5
  log "exact alarms: $(adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r')"
  adb shell am start -W -n $PKG/com.noor.app.MainActivity >/dev/null; sleep 6
  adhan_tab perms_exact_denied
  grep -q "Allow exact alarms" "$OUT/ui_perms_exact_denied.xml" && pass "Adhan tab warns: \"Alerts may come late. Allow exact alarms.\"" || fail "no exact-alarm warning on the Adhan tab (ui_perms_exact_denied.xml)"
  adb shell dumpsys alarm > "$OUT/dumpsys_alarm_perms_exact_denied.txt"
  read -r P DUE <<<"$(next_prayer)"
  adb shell input keyevent KEYCODE_HOME
  set_time $((DUE - 30000)); adb shell input keyevent KEYCODE_SLEEP
  log "clock 30 s before $P at $(hhmm $DUE), exact alarms denied: waiting up to 12 min"
  local got=0 t0; t0=$(date +%s)
  for _ in $(seq 1 144); do
    if [ "$(players)" -gt 0 ]; then log "Minhad's own player sounds ($(( $(date +%s) - t0 - 30 )) s after $P)"; got=1; break; fi
    if adb shell dumpsys notification --noredact | grep -q "channel=noor_adhan_backup"; then log "backup Adhan notification posted ($(( $(date +%s) - t0 - 30 )) s after $P)"; got=2; break; fi
    sleep 5
  done
  adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_perms_exact.txt"
  sleep 20
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  [ $got -gt 0 ] && pass "exact alarms denied: $P still alerted ($([ $got = 1 ] && echo "Minhad's player" || echo "Android's backup Adhan"); $r)" || fail "exact alarms denied: nothing came for $P"
  # Notifications revoked as well.
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1
  adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS; sleep 3
  log "notifications: $(adb shell dumpsys package $PKG | grep -m1 'POST_NOTIFICATIONS' | tr -d '\r' | sed 's/^ *//')"
  adb shell am start -W -n $PKG/com.noor.app.MainActivity >/dev/null; sleep 6
  adhan_tab perms_notifications_revoked
  # (Two problems at once are gathered under "N things to fix" with a Fix button, and the switch's line says "Will not
  # sound": Fix opens the list, which must name the notifications.)
  grep -q "Will not sound" "$OUT/ui_perms_notifications_revoked.xml" && pass "Adhan tab: \"Prayer alerts: Will not sound\"" || log "note: no \"Will not sound\""
  if ! grep -q "Notifications are off for Minhad" "$OUT/ui_perms_notifications_revoked.xml" && tap_text "Fix"; then
    sleep 3; ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_perms_fix_list.xml"; shot perms_fix_list
    adb shell input keyevent KEYCODE_BACK; sleep 1
  fi
  cat "$OUT/ui_perms_notifications_revoked.xml" "$OUT/ui_perms_fix_list.xml" 2>/dev/null | grep -q "Notifications are off for Minhad" \
    && pass "Adhan tab warns: \"Notifications are off for Minhad: no alert can sound.\"" \
    || fail "no notifications warning on the Adhan tab (ui_perms_notifications_revoked.xml, ui_perms_fix_list.xml)"
  adb shell am start -W -n $PKG/com.noor.app.MainActivity >/dev/null; sleep 3; home_shot perms_home_notifications_revoked
  read -r P DUE <<<"$(next_prayer)"
  adb shell input keyevent KEYCODE_HOME
  set_time $((DUE - 30000)); adb shell input keyevent KEYCODE_SLEEP
  local heard=0; for _ in $(seq 1 90); do [ "$(players)" -gt 0 ] && heard=1; sleep 1; done
  sleep 10
  r="$(record_of $P $DUE)"; log "history: $r"
  [ $heard = 0 ] && log "nothing sounded for $P (no notification could carry its Stop)" || log "Minhad sounded for $P with notifications revoked"
  echo "$r" | grep -q "outcome=NO_NOTIFICATIONS" && pass "$P with notifications revoked: recorded as NO_NOTIFICATIONS, silent" || fail "$P with notifications revoked: '$r'"
  reset_phone
}
adhan_tab() {
  ui_dump
  local b; b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -E 'text="Adhan"|content-desc="Adhan"' | grep -o 'bounds="[^"]*"' | head -1 | tr -dc '0-9,[]' )
  if [ -n "$b" ]; then
    local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr '[],' '   ')"
    adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); sleep 4
  else log "the Adhan tab was not found"; fi
  ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_$1.xml"
  shot "$1"
}
home_shot() { shot "$1"; }

# ---- saver
s_saver() {
  log "---- Battery Saver and Doze"
  setup 20
  adb shell settings put global low_power 1; sleep 2
  log "battery saver: $(adb shell settings get global low_power | tr -d '\r'), power mode: $(adb shell dumpsys power | grep -m1 -o 'mBatterySaverEnabled=[a-z]*' | tr -d '\r')"
  read -r P DUE <<<"$(next_prayer)"
  DOZE=1 ring_check "$P" "$DUE" 40 saver
  sleep 25
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  echo "$r" | grep -q "outcome=PLAYED" && pass "$P in Battery Saver and Doze: PLAYED ($(echo "$r" | grep -o 'playedMs=[0-9]*'), $(echo "$r" | grep -o 'delayMs=[0-9]*'))" || fail "$P in Battery Saver and Doze: $r"
  adb shell settings put global low_power 0
}

# ---- overlap
# The alarm's ringing screen: taps the button whose text starts with $1.
# The screen's elements into /sdcard/ui.xml (uiautomator sometimes finds no window at the first try).
ui_dump() { for i in 1 2 3 4 5; do adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q "dumped to" && return 0; sleep 2; done; return 1; }
tap_text() {
  ui_dump
  local b; b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -E "(text|content-desc)=\"$1" | grep -o 'bounds="[^"]*"' | head -1)
  [ -z "$b" ] && return 1
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr -dc '0-9,[]' | tr '[],' '   ')"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
# Samples until $2 s after the moment $1 (ms, the phone's clock): "<s from $1>:<Minhad's players on the alarm stream>" each.
sample() { local t; while :; do t=$(( ($(now_ms) - $1) / 1000 )); [ $t -gt $2 ] && break; echo -n "$t:$(players) "; done; echo; }
s_overlap() {
  log "---- an alarm 25 min before Fajr, snoozed into Fajr"
  setup 60
  times >/dev/null
  # Fajr's next time.
  local F=""; for i in 0 1 2; do eval "v=\${T_FAJR_$i:-}"; [ -n "$v" ] && [ "$v" -gt "$T_NOW" ] && { F=$v; break; }; done
  # (a) Snooze 25: the snooze comes back a few seconds after Fajr, while its Adhan plays.
  hook ALARM --ei id 1 --es prayer FAJR --ei minutes 25 --ei snooze 25 --es label Wake | grep "ALARM done" | tee -a "$OUT/steps.txt"
  local RING=$((F - 25 * 60000))
  set_time $((RING - 20000)); adb shell input keyevent KEYCODE_SLEEP
  log "clock 20 s before the alarm at $(hhmm $RING) (Fajr $(hhmm $F))"
  local s late; s=$(wait_sound 60) && { late=$(( ($(now_ms) - RING) / 1000 )); [ $late -ge -1 ] && [ $late -le 3 ] && pass "the alarm sounded at its time (first seen $late s after it, by the phone's clock)" || fail "the alarm first seen sounding $late s after its time"; } || fail "the alarm never sounded"
  sleep 3; on_screen && pass "the alarm's screen is up" || fail "the alarm's screen is not up"; shot overlap_alarm_ringing
  tap_text Snooze && log "tapped Snooze" || { fail "no Snooze button on the alarm's screen"; adb shell input keyevent KEYCODE_VOLUME_DOWN; }
  local pressed; pressed=$(now_ms); sleep 3
  [ "$(players)" = 0 ] && pass "Snooze stopped the alarm" || fail "the alarm still sounds after Snooze"
  adb shell dumpsys alarm > "$OUT/dumpsys_alarm_overlap_snoozed.txt"
  local SN; SN=$(armed "com.noor.alerts.ALARM" | awk -v p=$pressed '$1 > p' | head -1)
  log "snooze armed for $(hhmm ${SN:-0}) (Fajr $(hhmm $F))"
  set_time $((F - 20000))
  log "clock 20 s before Fajr"
  # (The snooze's note during the Adhan stays a minute (an alarm before a prayer is over once the prayer begins): the
  # shade is read 5 s after the snooze, while the sampling goes on.)
  ( while [ "$(now_ms)" -lt $((${SN:-0} + 5000)) ]; do sleep 1; done; adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_overlap_snooze.txt" ) &
  local NPID=$!
  local w; w=$(sample $F 70)
  wait $NPID 2>/dev/null
  log "Minhad's players (s from Fajr:count): $w"
  echo "$w" | tr ' ' '\n' | grep -q ":[2-9]" && fail "two of Minhad's sounds at once" || pass "never two of Minhad's sounds at once"
  local first; first=$(echo "$w" | tr ' ' '\n' | grep -m1 ":[1-9]" | cut -d: -f1)
  [ -n "$first" ] && [ "$first" -ge -1 ] && [ "$first" -le 3 ] && pass "Fajr's Adhan began at its time (first seen at $first s)" || fail "Fajr's Adhan first seen at '${first:-never}' s"
  local holes; holes=$(echo "$w" | tr ' ' '\n' | awk -F: -v f="${first:-999}" '$1 > f && $1 < f + 55 && $2 == 0' | wc -l)
  [ "$holes" = 0 ] && pass "the Adhan sounded without a break while the snooze came" || fail "the Adhan was silent in $holes samples while the snooze came"
  adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_overlap_a.txt"
  sleep 10
  records > "$OUT/records_overlap_a.txt"
  local r; r="$(grep "prayer=FAJR " "$OUT/records_overlap_a.txt" | grep "due=$F " | head -1)"; log "history: $r"
  echo "$r" | grep -q "outcome=PLAYED" && ! echo "$r" | grep -q "ended by the next alert" && pass "Fajr's Adhan played to its limit, not cut short ($(echo "$r" | grep -o 'playedMs=[0-9]*'))" || fail "Fajr: $r"
  grep -q "Wake" "$OUT/dumpsys_notification_overlap_snooze.txt" && pass "the snoozed alarm came as a notification during the Adhan (dumpsys_notification_overlap_snooze.txt)" || fail "the snoozed alarm is nowhere 5 s after its time (dumpsys_notification_overlap_snooze.txt)"
  # (b) The next day, Snooze 24: its snooze rings a minute before Fajr, and Fajr's Adhan takes its place.
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1
  times >/dev/null
  F=""; for i in 0 1 2; do eval "v=\${T_FAJR_$i:-}"; [ -n "$v" ] && [ "$v" -gt "$T_NOW" ] && { F=$v; break; }; done
  hook ALARM --ei id 1 --es prayer FAJR --ei minutes 25 --ei snooze 24 --es label Wake | grep "ALARM done" | tee -a "$OUT/steps.txt"
  RING=$((F - 25 * 60000))
  set_time $((RING - 20000)); adb shell input keyevent KEYCODE_SLEEP
  log "(b) clock 20 s before the alarm at $(hhmm $RING) (Fajr $(hhmm $F))"
  s=$(wait_sound 60) && { late=$(( ($(now_ms) - RING) / 1000 )); [ $late -ge -1 ] && [ $late -le 3 ] && pass "(b) the alarm sounded at its time ($late s)" || fail "(b) the alarm first seen sounding $late s after its time"; } || fail "(b) the alarm never sounded"
  sleep 3; tap_text Snooze && log "tapped Snooze" || { fail "(b) no Snooze button"; adb shell input keyevent KEYCODE_VOLUME_DOWN; }
  pressed=$(now_ms); sleep 3
  SN=$(armed "com.noor.alerts.ALARM" | awk -v p=$pressed '$1 > p' | head -1)
  log "(b) snooze armed for $(hhmm ${SN:-0}) (Fajr $(hhmm $F))"
  set_time $((SN - 10000))
  log "(b) clock 10 s before the snooze ($(( (F - SN) / 1000 )) s before Fajr)"
  w=$(sample $F 70)
  log "(b) Minhad's players (s from Fajr:count): $w"
  echo "$w" | tr ' ' '\n' | grep -q ":[2-9]" && fail "(b) two of Minhad's sounds at once" || pass "(b) never two of Minhad's sounds at once"
  echo "$w" | tr ' ' '\n' | awk -F: '$1 < -2 && $2 > 0' | grep -q . && pass "(b) the snoozed alarm rang before Fajr" || fail "(b) the snoozed alarm was not heard before Fajr"
  # (The hand-off itself, the alarm's player stopped and the Adhan's started, may show as one silent sample, a fraction
  # of a second; more is a gap.)
  local gaps; gaps=$(echo "$w" | tr ' ' '\n' | awk -F: '$1 >= 0 && $1 <= 50 && $2 == 0' | wc -l)
  [ "$gaps" -le 1 ] && pass "(b) sound throughout from Fajr's time (the Adhan took the alarm's place; silent samples at the hand-off: $gaps)" || fail "(b) silence after Fajr's time in $gaps samples (an Adhan lost or late?)"
  adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_overlap_b.txt"
  sleep 10
  records > "$OUT/records_overlap_b.txt"
  r="$(grep "prayer=FAJR " "$OUT/records_overlap_b.txt" | grep "due=$F " | head -1)"; log "(b) history: $r"
  echo "$r" | grep -q "outcome=PLAYED" && pass "(b) Fajr's Adhan played ($(echo "$r" | grep -o 'playedMs=[0-9]*'))" || fail "(b) Fajr: $r"
  grep -c "Wake" "$OUT/dumpsys_notification_overlap_b.txt" | sed 's/^/(b) notification lines naming the alarm: /' | tee -a "$OUT/steps.txt"
}

# ---- volume
s_volume() {
  log "---- the screen off and locked (a PIN); Volume down"
  setup 60
  adb shell locksettings set-pin $PIN >/dev/null && log "PIN set"
  read -r P DUE <<<"$(next_prayer)"
  ring_check "$P" "$DUE" 30 volume_locked
  locked && pass "locked: the lock screen is behind the Adhan's screen" || log "note: the lock screen is not reported showing"
  sleep 4
  adb shell input keyevent KEYCODE_VOLUME_DOWN
  local gone=""; for s in $(seq 1 8); do [ "$(players)" = 0 ] && { gone=$s; break; }; sleep 1; done
  [ -n "$gone" ] && pass "Volume down stopped the Adhan (within $gone s)" || fail "the Adhan still sounds after Volume down"
  sleep 3; on_screen && fail "the Adhan's screen is still up after Volume down" || pass "the Adhan's screen has gone"
  shot volume_after
  sleep 5
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  echo "$r" | grep -q "stoppedByUser=true\|outcome=PLAYED" && pass "$P recorded: $(echo "$r" | grep -o 'outcome=[A-Z_]* playedMs=[0-9]*')" || fail "$P: $r"
  adb shell locksettings clear --old $PIN >/dev/null && log "PIN cleared"
}

# ---- run
log "start: ${SCEN[*]}"
ready || { log "device not ready"; exit 1; }
adb root >/dev/null 2>&1; sleep 3; ready
logcat_start
adb shell settings put global auto_time 0 >/dev/null
adb shell settings put global auto_time_zone 0 >/dev/null
adb shell settings put system screen_off_timeout 1800000
adb install -r -g "$APK" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell appops set $PKG USE_FULL_SCREEN_INTENT allow 2>/dev/null
APP_UID=$(app_uid); log "Minhad's uid: $APP_UID"
# (Minhad in English, whatever the phone's language, for the warnings' words; put back to the phone's at the end.)
hook LANG --es lang en --es numerals western | grep "LANG done"
reset_phone
for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 0; done
log "device: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r'); clock $(adb shell date | tr -d '\r')"
for s in "${SCEN[@]}"; do
  if [ "$s" = reboot ]; then setup 20 >/dev/null; EXPECT_BEFORE="$(expected | tr '\n' ' ')"; NEXT_BEFORE="$(next_prayer)"; fi
  "s_$s"
  quiet
  reset_phone
done
hook LANG --es lang system --es numerals western | grep "LANG done"
logcat_stop
log "done: $FAILURES failed"
exit $FAILURES
