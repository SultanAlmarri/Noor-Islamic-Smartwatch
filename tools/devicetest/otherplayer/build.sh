#!/usr/bin/env bash
# Builds the other player (OtherPlayer.java) for net_and_keys.sh with the Android SDK's own tools, signed with a key made here
# and thrown away: tools/devicetest/otherplayer/build.sh <out.apk>
set -eu
HERE="$(cd "$(dirname "$0")" && pwd)"; OUT="$1"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?no Android SDK}}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"; JAR="$(ls -d "$SDK"/platforms/android-[0-9]*/android.jar | sort -V | tail -1)"
W="$(mktemp -d)"
"$BT/aapt2" link -o "$W/a.apk" -I "$JAR" --manifest "$HERE/AndroidManifest.xml"
mkdir "$W/classes"
javac -nowarn -source 11 -target 11 -cp "$JAR" -d "$W/classes" "$HERE/OtherPlayer.java" 2>&1 | grep -v "^warning\|^Note\|^1 warning\|^[0-9]* warnings" || true
"$BT/d8" --release --min-api 26 --lib "$JAR" --output "$W" "$W"/classes/dev/test/otherplayer/*.class
(cd "$W" && zip -q a.apk classes.dex)
"$BT/zipalign" -f 4 "$W/a.apk" "$W/b.apk"
keytool -genkeypair -keystore "$W/k" -storepass android -keypass android -alias k -dname "CN=test" -keyalg RSA -validity 30 >/dev/null 2>&1
"$BT/apksigner" sign --ks "$W/k" --ks-pass pass:android --out "$OUT" "$W/b.apk"
echo "built $OUT"
