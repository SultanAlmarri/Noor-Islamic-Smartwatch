#!/usr/bin/env bash
# (16 December 2026) The watch's own prayer alerts, audited on a Wear OS emulator (with root), the watch on its own (no
# phone): set up on the wrist with a city, its alerts on (the opening of the Adhan, vibration on). The watch app shares
# the phone's alert code (the alerts module); this checks what a watch goes through.
#
#   tools/devicetest/wear_alerts_audit.sh <wear debug apk> <output dir> [scenario ...]
#
# Scenarios (all, in this order, when none is named):
#   prayers   each of the five prayers in turn, the watch asleep: it sounds at its second, the watch vibrates once (the
#             notification's vibration), and when the wrist is raised the heads-up is there with Stop; its Stop ends
#             sound and vibration; one is opened on the Adhan's screen (alert/WatchAdhanActivity, from the heads-up's
#             "Open app") and left to end by itself (the screen goes with it); the history says PLAYED. (Google's Wear OS
#             6 emulator never launches the full-screen intent: the screen comes only from the heads-up or the icon.)
#   awake     the same with the watch awake on its face at the prayer's time.
#   reboot    a restart with a PIN (Direct Boot: the watch stays locked): the prayers' alarms are armed again, and the
#             next one rings before the first unlock.
#   zone      the watch's time zone Dubai -> London -> Dubai (the place stays Dubai: the alarms keep their instants); the
#             clock put 1 h forward over a prayer (late: no sound); a played prayer, the clock back and forward over it
#             (not called twice).
#   update    `adb install -r` of the same build: the alarms are armed again.
#   perms     exact alarms denied: what rings; then notifications revoked too: nothing may sound (no Stop could be
#             shown); the watch's own warnings.
#   saver     Battery Saver with Doze forced; then theater mode; then Do Not Disturb with theater mode (what the watch's
#             Bedtime mode turns on). In Battery Saver the Adhan rings at its second and the watch vibrates once. In
#             theater mode Android itself mutes the Adhan and its vibration on the emulator (docs/WATCH.md): KNOWN, as
#             long as the history says so ("muted by theater mode").
#   dismiss   the ways to end it on the watch: an extra button (STEM_1) stops it; Hide puts the screen away and the
#             Adhan plays on, and the Ongoing Activity's icon on the face brings the screen back; Back puts it away too
#             and the heads-up's Stop ends it. With the whole Adhan, as a phone sends it (minutes long: until 25 December
#             2026 the 15 s opening, which on a slow emulator had ended by itself before Stop was pressed).
#
# Each scenario prints PASS/FAIL lines, KNOWN (a limit docs/WATCH.md names, met as described there) and NOT TESTED (the
# sound had ended by itself before the step: neither good nor bad) (steps.txt); logcat, dumpsys captures and screenshots beside them. Moves the
# clock and the time zone: an emulator only (put back at the end). Needs the debug build (its test hook).
set -u
export MSYS_NO_PATHCONV=1
# (adb.exe is a Windows program: on Windows it needs the APK's path in Windows form.)
APK="$(cygpath -m "$1" 2>/dev/null || echo "$1")"; OUT="$2"; shift 2
SCEN=("$@"); [ ${#SCEN[@]} = 0 ] && SCEN=(prayers awake reboot zone update perms saver dismiss)
PKG=com.noor.smartwatch
HOOK=$PKG/com.noor.wear.debug.WatchTestHook
PIN=1234
FAILURES=0; UNTESTED=0; KNOWN=0
VP=; RAISED=; RP=; RDUE=
mkdir -p "$OUT"
log() { echo "[wear $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
adb() { timeout 90 "$(type -P adb)" "$@" < /dev/null; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; FAILURES=$((FAILURES + 1)); }
known() { log "KNOWN: $*"; KNOWN=$((KNOWN + 1)); }
untested() { log "NOT TESTED: $*"; UNTESTED=$((UNTESTED + 1)); }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1.png"; }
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
logcat_start() { LOGN=$((LOGN + 1)); "$(type -P adb)" logcat -v time > "$OUT/logcat$LOGN.txt" 2>&1 & LOGPID=$!; }
logcat_stop() { [ -n "$LOGPID" ] && kill "$LOGPID" 2>/dev/null; LOGPID=; true; }
hook() {
  local word=$1; shift
  adb logcat -c
  adb shell am broadcast -a com.noor.smartwatch.debug.$word -n $HOOK "$@" >/dev/null
  for _ in $(seq 1 30); do adb logcat -d -s NoorWatchTest:I | grep -q "$word done" && break; sleep 1; done
  adb logcat -d -s NoorWatchTest:I | grep -E "$word|RECORD" | sed 's/^.*NoorWatchTest[^:]*: //'
}
APP_UID=
app_uid() { [ -z "$APP_UID" ] && APP_UID=$(adb shell cmd package list packages -U $PKG | tr -d '\r' | grep "package:$PKG " | sed -n 's/.*uid:\([0-9]*\).*/\1/p'); echo "$APP_UID"; }
players() { local u; u=$(app_uid); adb shell dumpsys audio | grep -E "u/pid:$u/" | grep "state:started" | grep -c "USAGE_ALARM"; }
# Minhad's vibration now going (the vibrator service's current vibration is Minhad's, or its notification's).
vibrating() { adb shell dumpsys vibrator_manager | tr -d '\r' | awk '/[Cc]urrentVibration/ {c = 1} /NextVibration/ {exit} c' | grep -q "$PKG"; }
# Every vibration the watch has made lately, one line each, from "Recent vibrations" (a prayer's is one 2.4-second
# pattern, over before most checks): the player's own (Minhad's, usage ALARM) or, since the playing notification
# vibrates, Wear OS's system UI's for it (usage NOTIFICATION). (Not a touch's: the PIN pad's keys vibrate.)
alarm_vibrations() { adb shell dumpsys vibrator_manager | tr -d '\r' | awk '/Recent vibrations/ {c = 1} /Aggregated vibration history/ {exit} c' | grep -E "^ *[0-9]{2}-[0-9]{2} " | grep -E "usage: (ALARM|NOTIFICATION)"; }
# Minhad's playing notification (4100 or 4101) in Android's list: prints its id.
playing_id() { adb shell dumpsys notification --noredact | tr -d '\r' | grep -oE "NotificationRecord\(0x[0-9a-f]+: pkg=$PKG user=UserHandle\{0\} id=410[01] " | grep -oE "id=410[01]" | head -1 | cut -d= -f2; }
awake() { adb shell dumpsys power | grep -q "mWakefulness=Awake"; }
# The watch's Adhan screen in front.
on_screen() { adb shell dumpsys activity activities | grep -E "topResumedActivity|ResumedActivity:" | grep -q "WatchAdhanActivity"; }
# Waits up to $1 s for the Adhan screen to go.
screen_gone() { for s in $(seq 1 "$1"); do on_screen || return 0; sleep 1; done; return 1; }
records() { hook DUMP | grep RECORD; }
armed() {
  adb shell dumpsys alarm | tr -d '\r' | awk -v want="${1:-com.noor.alerts.FIRE}" '
    /Alarm\{.* com\.noor\.smartwatch\}/ { for (i = 1; i <= NF; i++) if ($i == "origWhen") w = $(i + 1); next }
    /tag=/ { if (w != "" && index($0, want) > 0) print w; w = "" }' | sort -n | uniq
}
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
expected() {
  times >/dev/null
  for p in FAJR DHUHR ASR MAGHRIB ISHA; do
    for i in 0 1 2; do eval "v=\${T_${p}_$i:-}"; [ -n "$v" ] && [ "$v" -gt "$T_NOW" ] && { echo "$v"; break; }; done
  done | sort -n
}
next_prayer() {
  times >/dev/null
  local best="" bp=""
  for p in FAJR DHUHR ASR MAGHRIB ISHA; do
    for i in 0 1 2; do eval "v=\${T_${p}_$i:-}"; if [ -n "$v" ] && [ "$v" -gt "$T_NOW" ]; then
      { [ -z "$best" ] || [ "$v" -lt "$best" ]; } && { best=$v; bp=$p; }; break; fi; done
  done
  echo "$bp $best"
}
check_armed() {
  local a e; a="$(armed | tr '\n' ' ')"; e="$(expected | tr '\n' ' ')"
  adb shell dumpsys alarm > "$OUT/dumpsys_alarm_$1.txt"
  if [ -n "$e" ] && [ "$a" = "$e" ]; then pass "$1: the five prayers' next alarms are armed at their times ($(for v in $e; do printf '%s ' "$(hhmm $v)"; done))"
  else fail "$1: armed [$(for v in $a; do printf '%s ' "$(hhmm $v)"; done)] but the times are [$(for v in $e; do printf '%s ' "$(hhmm $v)"; done)] (dumpsys_alarm_$1.txt)"; fi
}
set_time() { adb shell cmd alarm set-time "$1" >/dev/null; sleep 3; }
# The watch set up on its own (Dubai), its alerts on: the opening of the Adhan for the five prayers (vibration on).
setup() {
  hook WATCH_CITY --es city dxb | grep "WATCH_CITY done"
  hook ALERTS --es style "${1:-ADHAN_SHORT}" | grep "ALERTS done"
  sleep 2
}
# After setup: the whole Adhan for the five prayers, as when the phone sends its settings and the recordings to the watch.
setup_full() {
  hook PHONE_FULL | grep "PHONE_FULL done" || { fail "the whole Adhan could not be set"; return 1; }
  local d=files/sounds/received src; src="$(cd "$(dirname "$0")/../.." && pwd)/app/src/main/assets/sounds"
  # (As the app itself, with run-as: the emulator's image gives no root.)
  adb shell run-as $PKG mkdir -p $d
  for x in makkah makkah_fajr; do
    adb push "$(cygpath -m "$src/adhan_$x.ogg" 2>/dev/null || echo "$src/adhan_$x.ogg")" /data/local/tmp/adhan.ogg >/dev/null
    adb shell "cat /data/local/tmp/adhan.ogg | run-as $PKG sh -c 'cat > $d/adhan.$x.ogg'"
  done
  adb shell rm -f /data/local/tmp/adhan.ogg
  local n; n=$(adb shell run-as $PKG ls -l $d | tr -d '\r' | awk '/adhan/ && $5 > 100000 {print $8, $5}' | tr '\n' ' ')
  log "the whole Adhan on the watch: $n"
  [ "$(echo "$n" | wc -w)" = 4 ] || { fail "the recordings are not on the watch"; return 1; }
}
wait_sound() { for s in $(seq 1 "$1"); do [ "$(players)" -gt 0 ] && { echo "$s"; return 0; }; sleep 1; done; return 1; }
quiet() { for s in $(seq 1 150); do [ "$(players)" = 0 ] && { vib_check; return 0; }; sleep 1; done; log "note: still sounding after 150 s"; }
# The watch face in front (on Wear OS 6, Home on the face opens the apps' list instead).
to_face() { adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; }
# ui elements into /sdcard/ui.xml
ui_dump() { for i in 1 2 3 4 5; do adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q "dumped to" && return 0; sleep 2; done; return 1; }
# Taps the element whose text starts with $1, from a fresh dump (or, with $2, from that file: the dump is slow, some
# 4 s, and Wear OS takes a heads-up away after a few seconds).
tap_text() {
  local b
  if [ -n "${2:-}" ]; then b=$(tr '>' '\n' < "$2" | grep -E "(text|content-desc)=\"$1" | grep -o 'bounds="[^"]*"' | head -1)
  else ui_dump; b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -E "(text|content-desc)=\"$1" | grep -o 'bounds="[^"]*"' | head -1); fi
  [ -z "$b" ] && return 1
  local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr -dc '0-9,[]' | tr '[],' '   ')"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
# The prayer $1 due at $2 (ms), the clock put $3 s before it, the watch's screen off: sound at its second, one
# vibration, its notification, and on the wrist raised the heads-up with Stop. $4: a tag for files. OPEN=1: then the
# Adhan's screen opened from the heads-up ("Open app").
ring_check() {
  local p=$1 due=$2 before=$3 tag=$4
  vib_check
  set_time $((due - before * 1000))
  # (The list is kept short per kind: the vibrations are told apart by their time, not counted.)
  local vstart; vstart=$(adb shell date +%m-%d_%H:%M:%S | tr -d '\r' | tr _ ' ')
  log "clock put at $(hhmm $((due - before * 1000))) (Dubai), $before s before $p at $(hhmm $due)"
  to_face
  if [ "${AWAKE:-0}" = 1 ]; then adb shell input keyevent KEYCODE_WAKEUP; else adb shell input keyevent KEYCODE_SLEEP; fi
  RP=$p; RDUE=$due
  [ "${DOZE:-0}" = 1 ] && { adb shell dumpsys deviceidle force-idle >/dev/null; log "Doze forced: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"; }
  local s; s=$(wait_sound $((before + 60)))
  if [ -n "$s" ]; then
    # (What must be seen while it sounds comes first: the short Adhan lasts some 15 s, and Wear OS shows the heads-up
    # on a wrist raised within some seconds of the vibration, as a wearer does when it buzzes. The second it began is
    # the history's delayMs, checked by the callers; the vibrations are counted once it has ended, vib_check.)
    local late=$(( ($(now_ms) - due) / 1000 ))
    VP=$p; VSTART=$vstart; VTAG=$tag
    local wake; wake=$(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*')
    adb shell input keyevent KEYCODE_WAKEUP
    log "$p: sounding, first seen $late s after its time by the watch's clock; the watch was $wake; the wrist raised"
    if [ "${FAST:-0}" != 1 ]; then
      ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_${tag}_raised.xml"; RAISED="$OUT/ui_${tag}_raised.xml"
      shot "${tag}_ringing"
      if grep -q 'text="Time for' "$RAISED" && grep -q 'text="Stop"' "$RAISED"; then pass "$p: the heads-up is up, with Stop"
      elif [ "${NOHU:-0}" = 1 ]; then log "$p: no heads-up (as Wear OS does in theater mode)"
      else fail "$p: no heads-up with Stop on the raised wrist"; fi
    fi
    if [ "${OPEN:-0}" = 1 ]; then
      adb shell input swipe 227 400 227 150 200; sleep 0.5
      tap_text "Open app" && sleep 1
      on_screen && pass "$p: the heads-up's Open app opened the Adhan's screen" || fail "$p: the Adhan's screen did not open from the heads-up"
      shot "${tag}_screen"
    fi
    local id; id=$(playing_id)
    if [ -n "$id" ]; then pass "$p: its notification ($id) is up, with Stop"
    elif ended_itself; then untested "$p: its notification (the sound had ended before the look)"
    else fail "$p: no playing notification"; fi
    adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_${tag}.txt"
  else
    fail "$p never sounded (waited $((before + 60)) s)"
  fi
  [ "${DOZE:-0}" = 1 ] && adb shell dumpsys deviceidle unforce >/dev/null
}
# The vibrations since the clock was put before the last prayer rung ($VSTART): one expected (the notification's, or
# the player's when Android would not vibrate for it; one left out for the other is listed "ignored_...").
vib_check() {
  [ -z "${VP:-}" ] && return 0
  local vibs; vibs=$(alarm_vibrations | awk -v s="$VSTART" '($1 " " $2) >= s' | grep -v "ignored")
  local nv; nv=$(echo -n "$vibs" | grep -c .)
  if [ $nv = 0 ] && [ "${VTHEATER:-0}" = 1 ]; then known "$VP: no vibration (Android mutes Minhad's in theater mode)"
  else [ $nv = 1 ] && pass "$VP: the watch vibrated once ($(echo "$vibs" | tail -1 | grep -oE 'duration: *[0-9]+ms|usage: [A-Z]+|[a-z][a-z.]+ \(uid' | tr '\n' ' '))" \
    || fail "$VP: $nv vibrations (one expected)"; fi
  adb shell dumpsys vibrator_manager > "$OUT/dumpsys_vibrator_${VTAG}.txt"
  VP=
}
record_of() { records | grep "prayer=$1 " | grep "due=$2 " | head -1; }
# The history says it played, and began within 2 s of its time (delayMs: from the alarm's time to the sound's start).
played() { local d; d=$(echo "$1" | grep -o 'delayMs=[0-9]*' | cut -d= -f2); echo "$1" | grep -q "outcome=PLAYED" && [ -n "$d" ] && [ "$d" -le 2000 ]; }
# How the history says the last prayer rung ended: "user" (stopped by hand), "itself" (played to its end), else empty. The
# proof of a Stop: the silence after it says nothing when the sound was at its end anyway.
ended_by() {
  local r i
  for i in 1 2 3 4; do
    r="$(record_of "$RP" "$RDUE")"
    echo "$r" | grep -q "stopped by the user" && { echo user; return; }
    echo "$r" | grep -q "completed" && { echo itself; return; }
    sleep 1
  done
}
ended_itself() { [ "$(players)" = 0 ] && [ "$(ended_by)" = itself ]; }
# After a Stop: silent within 8 s, and by that Stop. $1: what to call it.
stop_check() {
  local gone=""; for s in $(seq 1 8); do [ "$(players)" = 0 ] && { gone=$s; break; }; sleep 1; done
  [ -z "$gone" ] && { fail "$1: still sounding"; return 1; }
  case "$(ended_by)" in
    user) pass "$1: it ended the sound (within $gone s; the history: stopped by the user)";;
    itself) untested "$1: the sound had ended by itself first";;
    *) fail "$1: silent, but the history does not say why: $(record_of "$RP" "$RDUE")";;
  esac
  return 0
}
# Stop on the Adhan's screen (or, with LIST=1 or no screen, in the notification list, up from the foot of the face):
# sound and vibration end, the notification and the screen go. $1: a tag for files.
stop_by_button() {
  local tag=$1
  adb shell input keyevent KEYCODE_WAKEUP
  # (The heads-up's Stop, where the raised wrist's dump found it; else the Adhan's screen's.)
  local ok=1; if [ "${LIST:-0}" != 1 ] && [ -n "${RAISED:-}" ] && ! on_screen; then tap_text Stop "$RAISED" || ok=0; else [ "${LIST:-0}" != 1 ] && tap_text Stop || ok=0; fi
  RAISED=
  if [ $ok = 0 ]; then
    # (The notification list: on Wear OS, up from the foot of the watch face.)
    local W; W=$(adb shell wm size | tr -dc '0-9x' | cut -dx -f1)
    to_face; sleep 2
    adb shell input swipe $((W / 2)) $((W - 30)) $((W / 2)) $((W / 6)) 250; sleep 2
    ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_${tag}_list.xml"; shot "${tag}_list"
    # (The playing notification's card, if Stop is not shown on it at once: opened, then its Stop.)
    tap_text Stop || { adb shell input tap $((W / 2)) $((W / 2)); sleep 2; tap_text Stop; } || {
      ended_itself && untested "$tag: Stop (the sound had ended before it was found)" || fail "$tag: no Stop found on the watch"; vib_check; return 1; }
  fi
  adb exec-out cat /sdcard/ui.xml > "$OUT/ui_${tag}.xml"
  stop_check "$tag: Stop"
  vibrating && fail "$tag: still vibrating after Stop" || pass "$tag: no vibration after Stop"
  sleep 2
  [ -z "$(playing_id)" ] && pass "$tag: the playing notification has gone" || fail "$tag: the playing notification is still there"
  screen_gone 4 && pass "$tag: the Adhan's screen has gone" || fail "$tag: the Adhan's screen is still up"
  shot "${tag}_after"
  vib_check
}

reset_watch() {
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell cmd alarm set-timezone Asia/Dubai >/dev/null
  adb shell settings put global low_power 0 >/dev/null
  adb shell settings put global theater_mode_on 0 >/dev/null
  adb shell cmd notification set_dnd off >/dev/null 2>&1
  adb shell dumpsys deviceidle unforce >/dev/null
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
  adb shell cmd media_session volume --stream 4 --set 5 >/dev/null 2>&1
}
ce_unlocked() { adb shell dumpsys user | grep -q "State: RUNNING_UNLOCKED"; }
unlock() {
  for _ in 1 2 3; do
    adb shell input keyevent KEYCODE_WAKEUP; sleep 1
    adb shell input swipe 225 400 225 100 200; sleep 1
    adb shell input text $PIN; sleep 0.5; adb shell input keyevent KEYCODE_ENTER; sleep 3
    ce_unlocked && return 0
  done
  return 1
}

# ---- prayers
s_prayers() {
  log "---- each prayer on the watch"
  setup
  check_armed prayers_before
  local n
  for n in 1 2 3 4 5; do
    read -r P DUE <<<"$(next_prayer)"
    [ $n != 3 ] && ring_check "$P" "$DUE" 30 "prayer_$P"
    if [ $n = 3 ]; then
      OPEN=1 ring_check "$P" "$DUE" 30 "prayer_$P"
      log "$P left to play to its end"
      quiet; sleep 5
      adb shell dumpsys notification --noredact > "$OUT/dumpsys_notification_prayer_${P}_ended.txt"
      grep -q "pkg=$PKG user=UserHandle{0} id=410[01] " "$OUT/dumpsys_notification_prayer_${P}_ended.txt" && fail "$P: the playing notification stayed after the end" || pass "$P: the playing notification went at the end"
      screen_gone 5 && pass "$P: the Adhan's screen went by itself at the end" || fail "$P: the Adhan's screen stayed after the end"
      vibrating && fail "$P: still vibrating after the end" || pass "$P: no vibration after the end"
      shot "prayer_${P}_ended"
    else
      stop_by_button "prayer_$P"
    fi
    sleep 4
    local r; r="$(record_of $P $DUE)"; log "history: $r"
    played "$r" && pass "$P recorded PLAYED ($(echo "$r" | grep -o 'playedMs=[0-9]*'), $(echo "$r" | grep -o 'delayMs=[0-9]*'))" || fail "$P: $r"
  done
  check_armed prayers_after
}

# ---- awake
s_awake() {
  log "---- the watch awake on its face at the prayer's time"
  setup
  local n
  for n in 1 2; do
    read -r P DUE <<<"$(next_prayer)"
    AWAKE=1 ring_check "$P" "$DUE" 30 "awake_$P"
    stop_by_button "awake_$P"
    sleep 4
    local r; r="$(record_of $P $DUE)"; log "history: $r"
    played "$r" && pass "$P (awake) recorded PLAYED" || fail "$P (awake): $r"
  done
}

# ---- reboot
s_reboot() {
  log "---- reboot (with a PIN: Direct Boot)"
  setup; check_armed reboot_before
  local expect next; expect="$(expected | tr '\n' ' ')"; next="$(next_prayer)"
  adb shell locksettings set-pin $PIN >/dev/null && log "PIN set"
  adb reboot; sleep 15; ready || { fail "the watch did not come back"; return; }
  logcat_stop; adb root >/dev/null 2>&1; sleep 3; ready; logcat_start
  sleep 30
  ce_unlocked && log "warning: credential storage already unlocked" || log "the watch is locked (credential storage not yet available)"
  local a; a="$(armed | tr '\n' ' ')"; adb shell dumpsys alarm > "$OUT/dumpsys_alarm_reboot_locked.txt"
  [ "$a" = "$expect" ] && pass "after the restart, still locked: the five prayers' alarms are armed again at their times" \
    || fail "after the restart, locked: armed [$a] expected [$expect] (dumpsys_alarm_reboot_locked.txt)"
  read -r P DUE <<<"$next"
  ring_check "$P" "$DUE" 40 reboot_locked
  sleep 25
  unlock && log "unlocked with the PIN" || fail "could not unlock with the PIN"
  sleep 10
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  played "$r" && pass "$P before the first unlock: PLAYED ($(echo "$r" | grep -o 'playedMs=[0-9]*'))" || fail "$P before the first unlock: $r"
  check_armed reboot_unlocked
  adb shell locksettings clear --old $PIN >/dev/null && log "PIN cleared"
}

# ---- zone
s_zone() {
  log "---- time zone and clock"
  setup
  check_armed zone_dubai
  local before; before="$(armed | tr '\n' ' ')"
  adb shell cmd alarm set-timezone Europe/London >/dev/null; sleep 8
  log "$(times | sed 's/ exact.*//')"
  local a; a="$(armed | tr '\n' ' ')"; adb shell dumpsys alarm > "$OUT/dumpsys_alarm_zone_london.txt"
  [ "$a" = "$before" ] && pass "watch in London (place still Dubai): the alarms keep their instants" || fail "watch in London: armed [$a], before [$before]"
  adb shell cmd alarm set-timezone Asia/Dubai >/dev/null; sleep 8
  check_armed zone_back_dubai
  read -r P DUE <<<"$(next_prayer)"
  set_time $((DUE - 20 * 60000)); sleep 3
  log "clock at $(hhmm $((DUE - 20 * 60000))), 20 min before $P; then one hour forward"
  set_time $((DUE + 40 * 60000))
  local heard=0; for _ in $(seq 1 30); do [ "$(players)" -gt 0 ] && heard=1; sleep 1; done
  [ $heard = 0 ] && pass "an hour forward over $P: no sound (it would be 40 minutes late)" || fail "an hour forward over $P: Minhad sounded"
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  echo "$r" | grep -q "outcome=LATE" && pass "$P is recorded as late, with a quiet note" || fail "$P after the jump: '$r'"
  check_armed zone_after_jump
  read -r P DUE <<<"$(next_prayer)"
  ring_check "$P" "$DUE" 30 zone_played
  quiet; sleep 5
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
  setup; check_armed update_before
  # (Not force-stopped first: that alone cancels every alarm of the app, which is not what an update does. The update
  # itself ends the process.)
  local res; res=$(adb install -r "$APK" 2>&1 | tail -1); log "install -r: $res"
  [ "$res" = "Success" ] || fail "the update did not install: $res"
  sleep 15
  [ -z "$(adb shell pidof $PKG | tr -d '\r')" ] && log "Minhad's process is not running (not opened)" || log "Minhad's process is running"
  check_armed update_after
  read -r P DUE <<<"$(next_prayer)"
  ring_check "$P" "$DUE" 30 update_ring
  quiet
}

# ---- perms
s_perms() {
  log "---- permissions"
  setup
  for _ in $(seq 1 10); do adb shell appops set $PKG SCHEDULE_EXACT_ALARM deny; adb shell appops get $PKG SCHEDULE_EXACT_ALARM | grep -q deny && break; sleep 1; done
  sleep 5
  log "exact alarms: $(adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r')"
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell am start -W -n $PKG/com.noor.wear.ui.MainActivity >/dev/null; sleep 6
  ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_perms_exact_denied.xml"; shot perms_exact_denied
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
  shot perms_exact_ring
  quiet; sleep 5
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  [ $got -gt 0 ] && pass "exact alarms denied: $P still alerted ($([ $got = 1 ] && echo "Minhad's player" || echo "Android's backup Adhan"); $r)" || fail "exact alarms denied: nothing came for $P"
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS; sleep 3
  log "notifications: $(adb shell dumpsys package $PKG | grep -m1 'POST_NOTIFICATIONS' | tr -d '\r' | sed 's/^ *//')"
  adb shell am start -W -n $PKG/com.noor.wear.ui.MainActivity >/dev/null; sleep 6
  ui_dump; adb exec-out cat /sdcard/ui.xml > "$OUT/ui_perms_notifications_revoked.xml"; shot perms_notifications_revoked
  read -r P DUE <<<"$(next_prayer)"
  adb shell input keyevent KEYCODE_HOME
  set_time $((DUE - 30000)); adb shell input keyevent KEYCODE_SLEEP
  local heard=0; for _ in $(seq 1 90); do [ "$(players)" -gt 0 ] && heard=1; sleep 1; done
  sleep 10
  r="$(record_of $P $DUE)"; log "history: $r"
  [ $heard = 0 ] && log "nothing sounded for $P (no notification could carry its Stop)" || log "Minhad sounded for $P with notifications revoked"
  echo "$r" | grep -q "outcome=NO_NOTIFICATIONS" && pass "$P with notifications revoked: recorded as NO_NOTIFICATIONS, silent" || fail "$P with notifications revoked: '$r'"
  reset_watch
}

# ---- saver
# Theater mode (docs/WATCH.md, "Needs a real watch"): on the emulator Android mutes the Adhan, and the history must say so.
theater_result() {
  if played "$2"; then pass "$1: PLAYED"
  elif echo "$2" | grep "outcome=QUIET_BY_CHOICE" | grep -q "muted by theater mode"; then known "$1: silent, and recorded so (muted by theater mode)"
  else fail "$1: $2"; fi
}
s_saver() {
  log "---- Battery Saver with Doze; theater mode; Do Not Disturb with theater mode (Bedtime)"
  setup
  adb shell settings put global low_power 1; sleep 2
  log "battery saver: $(adb shell settings get global low_power | tr -d '\r')"
  read -r P DUE <<<"$(next_prayer)"
  DOZE=1 ring_check "$P" "$DUE" 40 saver
  quiet; sleep 5
  local r; r="$(record_of $P $DUE)"; log "history: $r"
  played "$r" && pass "$P in Battery Saver and Doze: PLAYED ($(echo "$r" | grep -o 'playedMs=[0-9]*'), $(echo "$r" | grep -o 'delayMs=[0-9]*'))" || fail "$P in Battery Saver and Doze: $r"
  adb shell settings put global low_power 0
  adb shell settings put global theater_mode_on 1; sleep 2
  log "theater mode: $(adb shell settings get global theater_mode_on | tr -d '\r')"
  read -r P DUE <<<"$(next_prayer)"
  NOHU=1 ring_check "$P" "$DUE" 30 theater
  VTHEATER=1 quiet; sleep 5
  r="$(record_of $P $DUE)"; log "history: $r"
  theater_result "$P in theater mode" "$r"
  adb shell cmd notification set_dnd priority >/dev/null 2>&1; sleep 2
  log "Do Not Disturb: $(adb shell settings get global zen_mode | tr -d '\r') (1 = priority: alarms allowed, as Bedtime mode), theater mode on"
  read -r P DUE <<<"$(next_prayer)"
  NOHU=1 ring_check "$P" "$DUE" 30 bedtime
  VTHEATER=1 quiet; sleep 5
  r="$(record_of $P $DUE)"; log "history: $r"
  theater_result "$P in Do Not Disturb with theater mode (Bedtime)" "$r"
  adb shell cmd notification set_dnd off >/dev/null 2>&1
  adb shell settings put global theater_mode_on 0
}

# ---- dismiss
# (FAST=1: the heads-up is not looked at first, only opened. The screen's own buttons at their places on the
# 454-pixel round screen: Hide at its middle, Stop at its foot, the icon at the foot of the face.)
s_dismiss() {
  log "---- ending it on the watch"
  setup; setup_full || return
  # (a) An extra button (STEM_1) on the Adhan's screen: the Adhan stops and the screen goes, as the phone's volume keys do.
  read -r P DUE <<<"$(next_prayer)"
  FAST=1 OPEN=1 ring_check "$P" "$DUE" 30 dismiss_a
  adb shell input keyevent KEYCODE_STEM_1
  stop_check "(a) the extra button" || stop_by_button dismiss_a
  screen_gone 4 && pass "(a) the screen went" || fail "(a) the screen is still up"
  [ -z "$(playing_id)" ] && pass "(a) the notification went" || fail "(a) the notification is still there"
  # (b) Hide: the screen goes, the Adhan plays on; the icon on the face brings the screen back; its Stop ends it.
  read -r P DUE <<<"$(next_prayer)"
  FAST=1 OPEN=1 ring_check "$P" "$DUE" 30 dismiss_b
  adb shell input tap 227 263; sleep 1
  screen_gone 2 && pass "(b) Hide put the screen away" || fail "(b) the screen is still up after Hide"
  if [ "$(players)" -gt 0 ]; then pass "(b) the Adhan plays on after Hide"
  elif ended_itself; then untested "(b) the Adhan after Hide (it had ended by itself)"
  else fail "(b) the Adhan stopped with Hide"; fi
  shot dismiss_b_hidden
  # (Behind the screen the heads-up is still up: swiped down to the face, then the icon at its foot.)
  adb shell input swipe 227 200 227 440 150; sleep 1
  adb shell input tap 227 428; sleep 2
  on_screen && pass "(b) the icon on the face brought the Adhan's screen back" || fail "(b) the icon on the face did not bring the screen back"
  shot dismiss_b_back
  if on_screen; then adb shell input tap 227 380; else tap_text Stop; fi
  stop_check "(b) the screen's Stop"
  screen_gone 3 && pass "(b) the screen went" || fail "(b) the screen is still up after Stop"
  sleep 2; [ -z "$(playing_id)" ] && pass "(b) the notification and the icon went" || fail "(b) the notification is still there"
  adb shell dumpsys notification | grep -q "pkg=$PKG user=UserHandle{0} id=4102 " && fail "(b) the icon's notification stayed" || pass "(b) the icon's notification went"
  # (c) Back: the screen goes, the Adhan plays on; the heads-up's Stop, behind it, ends it.
  read -r P DUE <<<"$(next_prayer)"
  FAST=1 OPEN=1 ring_check "$P" "$DUE" 30 dismiss_c
  adb shell input keyevent KEYCODE_BACK; sleep 1
  screen_gone 2 && pass "(c) Back put the screen away" || fail "(c) the screen is still up after Back"
  [ "$(players)" -gt 0 ] && pass "(c) the Adhan plays on after Back" || log "(c) the Adhan stopped with Back"
  stop_by_button dismiss_c
  quiet
}

# ---- run
log "start: ${SCEN[*]}"
ready || { log "device not ready"; exit 1; }
adb root >/dev/null 2>&1; sleep 3; ready
logcat_start
adb shell settings put global auto_time 0 >/dev/null
adb shell settings put global auto_time_zone 0 >/dev/null
adb install -r -g "$APK" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
APP_UID=$(app_uid); log "Minhad's uid: $APP_UID"
# (On the wrist, off the charger. The emulator starts on its charger, and there, seen on 25 December 2026, Wear OS neither
# vibrates for the notification nor shows its heads-up on a raised wrist: the Adhan sounds alone.)
adb shell dumpsys battery unplug
reset_watch
log "device: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r'); clock $(adb shell date | tr -d '\r')"
for s in "${SCEN[@]}"; do
  "s_$s"
  quiet
  reset_watch
done
adb shell dumpsys battery reset
logcat_stop
log "done: $FAILURES failed, $UNTESTED not tested, $KNOWN known"
exit $FAILURES
