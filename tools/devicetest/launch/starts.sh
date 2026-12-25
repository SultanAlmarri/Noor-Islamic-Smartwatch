#!/bin/bash
# (25 December 2026) Cold starts of Minhad on a running emulator, one line each: did Android's 2 seconds for the launch
# screen's hand-over run out, how late did the hand-over come, and does the app stand too low afterwards (the offset of
# Android's own launch animation, read from SurfaceFlinger, and the black rows at the top of a screenshot)?
# Usage: SERIAL=emulator-5574 bash starts.sh <folder for the results> <label> <count> <seconds to wait> [am start extras...]
# "drawn" and "handover" are known only for a build with the measuring knobs (knobs.patch, never for a release).
H=$(cd "$(dirname "$0")" && (pwd -W 2>/dev/null || pwd)); A="${ADB:-adb} -s ${SERIAL:?which emulator}"; PY="${PYTHON:-python}"
R=$1; L=$2; N=$3; T=$4; shift 4; O=$R/$L; mkdir -p "$O"
have=$(ls "$O"/*.am 2>/dev/null | wc -l)   # (called again with the same label, it goes on counting)
for i in $(seq $((have + 1)) $((have + N))); do
  $A shell am force-stop com.noor.smartwatch; sleep 1.5; $A logcat -c
  $A shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n com.noor.smartwatch/com.noor.app.MainActivity "$@" > "$O/$i.am" 2>&1
  sleep "$T"
  $A logcat -d -v epoch > "$O/$i.log"; $A shell dumpsys SurfaceFlinger > "$O/$i.sf"; $A exec-out screencap > "$O/$i.raw" 2>/dev/null
  $PY "$H/line.py" "$O/$i" "$L"; rm -f "$O/$i.raw"
done | tee -a "$R/$L.txt"
