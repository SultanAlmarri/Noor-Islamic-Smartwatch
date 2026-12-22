#!/usr/bin/env bash
# (16 December 2026) The Sun at sunrise and sunset on the home screen, on an emulator or a phone, as the owner sees it:
# the bench (or debug) build, Dubai over the dunes, the home screen's moment set by the HOME_CLOCK hook (the phone's own
# clock untouched), recorded through the sunrise and the sunset at a chosen pace, at each graphics level, in English and
# Arabic; stills at chosen minutes from the true sunrise and sunset; a drag across the sunset.
#
# (The moment is set after the app has started: it lives in the app's process, which a launch's force-stop ends.)
#
#   tools/devicetest/sun_rise_set.sh <serial> <apk or -> <out dir> <step> [args]
#     install                        installs the APK, Dubai, dunes, onboarding done, stays on
#     lapse <HH:MM:SS> <speed> <secs> <graphics> <lang> <name>   a recording from HH:MM:SS (Dubai) at speed x real time
#     still <HH:MM:SS> <graphics> <lang> <name>                  one full-size picture of that moment (the clock held)
#     drag <graphics> <lang> <name>                              the Sun dragged from noon past the sunset and back
#     live <secs> <graphics> <lang> <name>                       the real moment, recorded for secs (in parts of 170 s)
#
# Needs MSYS_NO_PATHCONV=1 under Git Bash. Never restarts the adb server.
set -u
S="$1"; APK="$2"; OUT="$3"; STEP="$4"; shift 4
ADB=${ADB:-/c/Users/SultanAlmarri/AppData/Local/Android/Sdk/platform-tools/adb.exe}
PKG=com.noor.smartwatch
ACT=$PKG/com.noor.app.MainActivity
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
mkdir -p "$OUT"
a() { timeout 240 "$ADB" -s "$S" "$@"; }
log() { echo "[sun $(date +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
hook() { a shell am broadcast -a "com.noor.smartwatch.debug.$1" -n $HOOK "${@:2}" >/dev/null; }
setup() { # graphics lang
  hook SKY --es scenery "${SCENERY:-DUNES}" --es graphics "$1"; sleep 1
  hook LANG --es lang "$2"; sleep 1
}
awake() { a shell input keyevent KEYCODE_WAKEUP; a shell wm dismiss-keyguard; a shell input swipe 540 1900 540 600 200; sleep 1; }
# The moment: HH:mm[:ss] today (Dubai), or ms:<epoch ms> for another day.
clock() { case "$1" in ms:*) hook HOME_CLOCK --el atMs "${1#ms:}" --ef speed "$2" ;; *) hook HOME_CLOCK --es at "$1" --ef speed "$2" ;; esac; }
launch() { awake; a shell am force-stop $PKG; sleep 1; a shell am start -W -n $ACT >/dev/null; }
case "$STEP" in
  install)
    a install -r -g "$APK" | tail -1
    a shell settings put system screen_off_timeout 1800000
    a shell svc power stayon true
    a shell settings put global stay_on_while_plugged_in 7
    a shell locksettings set-disabled true
    hook CITY --es city dxb; sleep 2
    a shell wm size | tee -a "$OUT/steps.txt"; a shell wm density | tee -a "$OUT/steps.txt"
    log "installed $APK" ;;
  lapse)
    at=$1; speed=$2; secs=$3; g=$4; lang=$5; name=$6
    setup "$g" "$lang"
    launch; sleep 4; clock "$at" 0; sleep 6
    log "lapse $name: from $at x$speed for ${secs}s ($g, $lang)"
    a shell rm -f /sdcard/sun.mp4
    a shell screenrecord --time-limit "$secs" --bit-rate 12000000 /sdcard/sun.mp4 &
    rec=$!; sleep 1.5
    clock "$at" "$speed"
    wait $rec; sleep 2
    a pull /sdcard/sun.mp4 "$OUT/$name.mp4" >/dev/null && log "saved $name.mp4"
    hook HOME_CLOCK --es at now ;;
  still)
    at=$1; g=$2; lang=$3; name=$4
    setup "$g" "$lang"
    launch; sleep 4; clock "$at" 0; sleep 10
    a exec-out screencap -p > "$OUT/$name.png" && log "still $name ($at, $g, $lang)"
    hook HOME_CLOCK --es at now ;;
  drag)
    g=$1; lang=$2; name=$3
    setup "$g" "$lang"
    launch; sleep 4; hook HOME_CLOCK --es at 16:50 --ef speed 0; sleep 8
    size=$(a shell wm size | tail -1 | sed 's/.*: //'); W=${size%x*}
    a shell rm -f /sdcard/sun.mp4
    a shell screenrecord --time-limit 30 --bit-rate 12000000 /sdcard/sun.mp4 &
    rec=$!; sleep 1.5
    # From the Sun's place near noon (the screen's middle) to the right edge slowly, then quickly back to the middle.
    y=$(( ${size#*x} * 21 / 100 ))
    a shell input swipe $((W / 2)) $y $((W * 74 / 100)) $y 6000
    sleep 2
    a shell input swipe $((W / 2)) $y $((W * 74 / 100)) $y 700
    sleep 3
    wait $rec; sleep 2
    a pull /sdcard/sun.mp4 "$OUT/$name.mp4" >/dev/null && log "saved $name.mp4 (drag)"
    hook HOME_CLOCK --es at now ;;
  live)
    secs=$1; g=$2; lang=$3; name=$4; from=${5:-now}
    # (from "pc": the home screen's moment is this PC's clock, going on at speed 1, for an emulator whose own clock is off.)
    setup "$g" "$lang"; launch; sleep 4
    if [ "$from" = pc ]; then clock "ms:$(date +%s%3N)" 1; else hook HOME_CLOCK --es at now; fi; sleep 2
    left=$secs; k=0
    while [ "$left" -gt 0 ]; do
      part=$(( left > 180 ? 180 : left )); k=$((k + 1))
      log "live $name part $k (${part}s) from $(TZ=Asia/Dubai date +%H:%M:%S)"
      # (Each part to its own file, pulled at the end: no gap between parts but the recorder's own restart.)
      a shell screenrecord --time-limit "$part" --bit-rate 8000000 /sdcard/sun_live_$k.mp4
      left=$(( left - part ))
    done
    for i in $(seq 1 $k); do a pull /sdcard/sun_live_$i.mp4 "$OUT/${name}_$(printf %02d $i).mp4" >/dev/null; a shell rm -f /sdcard/sun_live_$i.mp4; done
    log "saved $k parts of $name" ;;
  *) echo "unknown step $STEP"; exit 2 ;;
esac
