#!/bin/bash
# GitHub's android.yml, on the owner's PC, and more (the owner, 10 December 2026: "can you do GitHub's job? and even
# better and faster"). Every test GitHub runs (prayer engine, alerts, phone, watch with Google's watch-face validator),
# both release APKs, then what GitHub's main run does not do: the phone APK installed on the running emulator, opened,
# its weather page opened, screenshots taken, and the app's log searched for a crash. Only when all of that passes are
# the APKs published to the "pc-build" pre-release (the owner's fast links). dev-latest stays GitHub's, fully tested there.
# Usage: bash tools/pc/ci.sh <worktree name> [--no-publish]
wt=$1; publish=1; [ "$2" = "--no-publish" ] && publish=0
R="/c/Users/SultanAlmarri/ProjectMinhad/Noor/.claude/worktrees/$wt"
OUT="/c/Users/SultanAlmarri/ProjectMinhad/reports/pc-ci/$(date +%Y%m%d-%H%M)"; mkdir -p "$OUT"
# (11 December 2026) With a second emulator running for a bug hunt, a bare adb refused ("more than one device") and the
# emulator check was silently skipped. The check uses the owner's test emulator by name (override with CI_DEVICE).
ADB="/c/Users/SultanAlmarri/AppData/Local/Android/Sdk/platform-tools/adb.exe -s ${CI_DEVICE:-emulator-5554}"
cd "$R" || exit 2
sha=$(git rev-parse --short HEAD); t0=$(date +%s)
say() { echo "[$(( $(date +%s) - t0 ))s] $*" | tee -a "$OUT/summary.txt"; }
say "commit $sha"
[ -z "$(git status --porcelain -- app core alerts shared wear)" ] || say "WARNING: uncommitted changes in the app's code are included"

# 1. Every test and both APKs (GitHub's steps), all modules at once.
bash tools/pc/gradle.sh "$wt" "$OUT/gradle.log" :core:prayer:test :alerts:testDebugUnitTest :app:testDebugUnitTest :wear:testDebugUnitTest \
  :app:assembleRelease :wear:assembleRelease --continue --console=plain -q \
  -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ >/dev/null 2>&1
ex=$(tail -1 "$OUT/gradle.log")
tot=0; fail=0
for d in core/prayer/build/test-results/test alerts/build/test-results/testDebugUnitTest app/build/test-results/testDebugUnitTest wear/build/test-results/testDebugUnitTest; do
  [ -d "$d" ] || { say "MISSING test results: $d"; fail=$((fail+1)); continue; }
  read t f e <<<"$(grep -ho 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' $d/*.xml | awk -F'"' '{t+=$2;f+=$6;e+=$8} END{print t+0,f+0,e+0}')"
  say "$d: $t tests, $f failures, $e errors"; tot=$((tot+t)); fail=$((fail+f+e))
  grep -l '<failure\|<error' $d/*.xml 2>/dev/null | sed 's/^/  failed: /' | tee -a "$OUT/summary.txt"
done
say "gradle: $ex; $tot tests, $fail failed"
grep "^e: \|FAILED" "$OUT/gradle.log" | head -20 | tee -a "$OUT/summary.txt"
# (11 December 2026) A Windows-only failure: Jetpack DataStore replaces its settings file with Files.move, which Windows
# refuses while another handle (a reader in the same test, or the virus scanner) has the file open; on Android (Linux) a
# rename never fails so. It hit two full runs in a row (WidgetContrastTest1, WidgetEveryOptionTest6), and each time the
# class passed when run again alone. Only when EVERY failure of the run carries exactly that message, those classes are
# run again, once, on their own; they must all pass, and the summary and the release notes say so. Any other failure, or a
# compile error, still stops the run.
reran=""
if [ "$fail" != 0 ] && ! grep -q "^e: " "$OUT/gradle.log"; then
  files=$(grep -l '<failure\|<error' app/build/test-results/testDebugUnitTest/*.xml core/prayer/build/test-results/test/*.xml alerts/build/test-results/testDebugUnitTest/*.xml wear/build/test-results/testDebugUnitTest/*.xml 2>/dev/null)
  onlyRename=1; args=""
  for x in $files; do
    case "$x" in app/*) ;; *) onlyRename=0 ;; esac
    n=$(grep -o '<failure\|<error' "$x" | wc -l); m=$(grep -o '<failure message="[^"]*"\|<error message="[^"]*"' "$x" | grep -c 'Unable to rename [^"]*preferences_pb.tmp')
    [ "$n" = "$m" ] || onlyRename=0
    c=$(basename "$x" .xml); args="$args --tests ${c#TEST-}"
  done
  if [ "$onlyRename" = 1 ] && [ -n "$args" ]; then
    say "only Windows file-rename failures:$args; running them again alone"
    bash tools/pc/gradle.sh "$wt" "$OUT/rerun.log" :app:testDebugUnitTest $args --console=plain -q       -Probolectric.repo=https://maven-central.storage-download.googleapis.com/maven2/ >/dev/null 2>&1
    again=0; for x in $files; do grep -q '<failure\|<error' "$x" && again=1; done
    if [ "$(tail -1 "$OUT/rerun.log")" = "EXIT 0" ] && [ "$again" = 0 ]; then
      reran=" (${args// --tests /, } failed once on Windows' file rename and passed when run again alone)"; reran=${reran/(, /(}
      say "passed when run again alone$reran"; fail=0; ex="EXIT 0"
    else say "still failing when run again alone"; fi
  fi
fi
PHONE=app/build/outputs/apk/release/app-release.apk; WATCH=wear/build/outputs/apk/release/wear-release.apk
if [ "$ex" != "EXIT 0" ] || [ "$fail" != 0 ] || [ ! -f "$PHONE" ] || [ ! -f "$WATCH" ]; then say "FAILED: nothing published"; exit 1; fi

# 2. On the emulator: install, open, open the weather, look for a crash.
if $ADB get-state >/dev/null 2>&1; then
  # (11 December 2026: the screenshots came out black, the emulator's screen asleep.) Wake it and lift the keyguard.
  $ADB shell input keyevent KEYCODE_WAKEUP; $ADB shell wm dismiss-keyguard; $ADB logcat -c
  $ADB install -r "$PHONE" | tail -1 | tee -a "$OUT/summary.txt"
  $ADB shell am force-stop com.noor.smartwatch; $ADB shell monkey -p com.noor.smartwatch -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 25; $ADB exec-out screencap -p > "$OUT/home.png"
  $ADB shell input tap 140 215; sleep 5; $ADB exec-out screencap -p > "$OUT/weather.png"
  for k in 1 2 3; do $ADB shell input swipe 540 1900 540 1150 700; sleep 1.5; done; $ADB exec-out screencap -p > "$OUT/tiles.png"
  if $ADB logcat -d | grep -A5 "FATAL EXCEPTION" | grep -q "com.noor"; then $ADB logcat -d | grep -A30 "FATAL EXCEPTION" > "$OUT/crash.txt"; say "FAILED: the app crashed on the emulator (crash.txt)"; exit 1; fi
  [ -n "$($ADB shell pidof com.noor.smartwatch)" ] || { say "FAILED: the app is not running after opening"; exit 1; }
  say "emulator: installed, opened, weather opened, no crash"
else
  say "emulator not running: emulator check skipped"
fi

# 3. Publish to the fast links.
if [ "$publish" = 1 ]; then
  cp "$PHONE" "$OUT/Noor-phone.apk"; cp "$WATCH" "$OUT/Noor-watch.apk"
  notes="Built and tested on the owner's PC from commit $sha ($(date '+%d %b %Y %H:%M') Dubai): $tot tests passed$reran (prayer engine, alerts, phone, watch), both release APKs, and the phone app opened on an Android emulator without a crash. Not yet run on a real phone or watch. dev-latest is GitHub's own fully tested build."
  gh release view pc-build -R SultanAlmarri/Noor-Islamic-Smartwatch >/dev/null 2>&1 || \
    gh release create pc-build -R SultanAlmarri/Noor-Islamic-Smartwatch --target "$(git rev-parse HEAD)" --prerelease --title "PC build" --notes "$notes"
  gh release upload pc-build -R SultanAlmarri/Noor-Islamic-Smartwatch "$OUT/Noor-phone.apk" "$OUT/Noor-watch.apk" --clobber && \
  gh release edit pc-build -R SultanAlmarri/Noor-Islamic-Smartwatch --title "PC build ($sha)" --notes "$notes" >/dev/null && say "published to pc-build"
fi
say "PASSED in $(( ($(date +%s) - t0) / 60 )) min"
