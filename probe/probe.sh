#!/usr/bin/env bash
# probe.sh <other.apk> <ringer.apk>: who has the headset's button before, during and after a ring, per variant.
set -u
adb() { timeout 60 "$(type -P adb)" "$@" </dev/null; }
adb wait-for-device; adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release | tr -d '\r') API $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
adb install -r -g "$1" | tail -1; adb install -r -g "$2" | tail -1
P=dev.test.otherplayer/.OtherPlayer; R=dev.test.ringer/.Ringer
dump() { adb shell dumpsys media_session | tr -d '\r' | grep -iE "media button session is|last ?media ?button ?receiver|restored" | sed 's/^ */      /' | sed "s/^/   $1/"; }
saw() { adb logcat -d -v time -s OtherPlayer:I Ringer:I | tr -d '\r' | grep -v "^---" | sed -E 's/^[0-9-]+ ([0-9:.]+) I\/(\w+) *\( *[0-9]+\): /        \1 \2: /'; }
one() { # <variant> <paused|playing>
  echo "=== variant $1, other player $2"
  adb shell am force-stop dev.test.otherplayer; adb shell am force-stop dev.test.ringer; sleep 1; adb logcat -c
  adb shell am start-foreground-service -n $P -a PLAY >/dev/null; sleep 2
  [ $2 = paused ] && { adb shell am start-foreground-service -n $P -a PAUSE >/dev/null; sleep 1; }
  dump "before "
  adb shell am start-foreground-service -n $R -a RING --es v $1 >/dev/null; sleep 4
  dump "during "
  adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 1
  adb shell am start-foreground-service -n $R -a STOP >/dev/null; sleep 4
  dump "after  "
  echo "        -- the headset's play button now --" ; saw; adb logcat -c
  [ $2 = playing ] && { adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; }
  adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 3
  saw
  adb logcat -d -s OtherPlayer:I | grep -q "plays by button\|plays by command" && echo "   RESULT $1 $2: the player GOT the button" || echo "   RESULT $1 $2: the player did NOT get the button"
}
for v in none before after late-state buffering mbr-other mbr-own release-late short; do for p in paused playing; do one $v $p; done; done
# During the ring: the button with no session of the ringer's (as today), and with one.
for v in none before; do
  echo "=== during the ring, variant $v"; adb shell am force-stop dev.test.otherplayer; adb shell am force-stop dev.test.ringer; sleep 1
  adb shell am start-foreground-service -n $P -a PLAY >/dev/null; sleep 2; adb shell am start-foreground-service -n $R -a RING --es v $v >/dev/null; sleep 3; adb logcat -c
  adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 2; saw; adb shell am start-foreground-service -n $R -a STOP >/dev/null; sleep 2
done
echo "PROBE DONE"
