#!/usr/bin/env bash
# 0.35: "Install on watch" over Wi-Fi, end to end on one Android emulator that plays the watch's part itself: Minhad
# (the debug build) pairs with the emulator's OWN Wireless debugging with the six-digit code Android shows, connects to
# it over TLS with the key it paired, and installs an APK through Android's package manager, as it does on a watch.
#
# What it proves: Minhad's pairing (SPAKE2 inside TLS, Android 12+'s keying material from android.net.ssl.SSLSockets),
# its ADB connection over TLS, and the install stream, against a real adbd and a real package manager. What it does not
# prove: finding the watch on the Wi-Fi (Minhad leaves out the phone's own addresses on purpose, so the addresses are
# given here as the user would type them), a Galaxy Watch's Wireless debugging (Samsung's Wear OS), or a real Wi-Fi.
#
# Usage: watch_wifi_install.sh <app-debug.apk> <test.apk> [test package]
#   <test.apk>: any small app that is not Minhad (CI: the widget host, tools/widgethost, package com.noor.widgethost).
# Needs an emulator with Android 12 or later, a Google APIs image (adb root, to open Wireless debugging's page) and its
# virtual Wi-Fi connected (the default). Not run in a session yet; CI would run it from a workflow like device-alerts.yml.
set -u
APK="$1"; TEST_APK="$2"; TEST_PKG="${3:-com.noor.widgethost}"
PKG=com.noor.smartwatch
HOOK="$PKG/com.noor.app.debug.TestHookReceiver"
OUT="${OUT:-build/devicetest/wifi_install}"; mkdir -p "$OUT"
say() { echo "[wifi-install] $*"; }
fail() { say "FAILED: $*"; adb exec-out screencap -p > "$OUT/failed.png" 2>/dev/null; adb logcat -d -s NoorE2E:I NoorWifiInstall:* NoorAdbKey:* adbd:* > "$OUT/logcat.txt" 2>/dev/null; exit 1; }

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml; }
# Taps the centre of the first node whose text matches $1 (an extended regex).
tap_text() {
  local b
  b=$(dump | tr '>' '\n' | grep -E "text=\"$1\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  [ -n "$b" ] || return 1
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}

adb wait-for-device
[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 31 ] || fail "needs Android 12 or later (the pairing's keying material)"
adb root >/dev/null 2>&1; adb wait-for-device
adb uninstall "$TEST_PKG" >/dev/null 2>&1
adb install -r -g "$APK" >/dev/null || fail "install of Minhad"
# The APK Minhad will install, in Minhad's own storage (a debug build: run-as).
adb exec-in run-as $PKG sh -c 'cat > files/test.apk' < "$TEST_APK" || fail "copy of the test APK"

say "turning on Wireless debugging"
adb shell settings put global adb_wifi_enabled 1
adb shell am start -n com.android.settings/.SubSettings --es ":settings:show_fragment" com.android.settings.development.WirelessDebuggingFragment >/dev/null
sleep 4
# Allow on this network, if Android asks.
tap_text "(Allow|Always allow on this network)" && sleep 2
CONNECT=$(dump | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | head -1)
[ -n "$CONNECT" ] || fail "Wireless debugging's address not shown"
say "Wireless debugging listens at $CONNECT"

tap_text "Pair device with pairing code" || fail "no \"Pair device with pairing code\""
sleep 3
UI=$(dump)
CODE=$(echo "$UI" | grep -oE 'text="[0-9]{6}"' | head -1 | grep -oE '[0-9]{6}')
PAIR=$(echo "$UI" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:[0-9]+' | grep -v "^$CONNECT\$" | head -1)
[ -n "$CODE" ] && [ -n "$PAIR" ] || fail "pairing code or address not shown"
adb exec-out screencap -p > "$OUT/pairing_dialog.png"
say "pairing at $PAIR with code $CODE (the dialog stays open on screen meanwhile)"

adb logcat -c
adb shell am broadcast -a com.noor.smartwatch.debug.WIFI_INSTALL -n "$HOOK" --es pair "$PAIR" --es code "$CODE" --es connect "$CONNECT" >/dev/null
for _ in $(seq 1 120); do adb logcat -d -s NoorE2E:I | grep -q "WIFI_INSTALL done" && break; sleep 1; done
adb logcat -d -s NoorE2E:I NoorWifiInstall:* > "$OUT/logcat.txt"
RESULT=$(grep "WIFI_INSTALL done" "$OUT/logcat.txt" | tail -1)
say "${RESULT:-no result in 120 s}"
adb exec-out screencap -p > "$OUT/after.png"
echo "$RESULT" | grep -q "ok=true" || fail "Minhad's install over Wi-Fi did not succeed"
adb shell pm list packages | grep -q "package:$TEST_PKG\$" || fail "$TEST_PKG is not installed although the package manager said Success"

# Again without a code: the pairing is kept (Minhad's key is known to adbd now).
adb uninstall "$TEST_PKG" >/dev/null 2>&1
adb logcat -c
adb shell am broadcast -a com.noor.smartwatch.debug.WIFI_INSTALL -n "$HOOK" --es connect "$CONNECT" >/dev/null
for _ in $(seq 1 120); do adb logcat -d -s NoorE2E:I | grep -q "WIFI_INSTALL done" && break; sleep 1; done
RESULT=$(adb logcat -d -s NoorE2E:I | grep "WIFI_INSTALL done" | tail -1)
say "without a code: ${RESULT:-no result}"
echo "$RESULT" | grep -q "ok=true" || fail "the second install (paired before) did not succeed"
adb shell pm list packages | grep -q "package:$TEST_PKG\$" || fail "$TEST_PKG not installed the second time"
say "PASSED"
