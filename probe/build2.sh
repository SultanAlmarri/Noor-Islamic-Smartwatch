#!/usr/bin/env bash
# build2.sh <source folder> <Main.java> <class folder> <out.apk>
set -eu
HERE="$1"; SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"; BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"; JAR="$(ls -d "$SDK"/platforms/android-[0-9]*/android.jar | sort -V | tail -1)"
W="$(mktemp -d)"; echo "tools $BT, $JAR"
"$BT/aapt2" link -o "$W/a.apk" -I "$JAR" --manifest "$HERE/AndroidManifest.xml"; mkdir "$W/classes"
javac -nowarn -source 11 -target 11 -cp "$JAR" -d "$W/classes" "$HERE/$2"
"$BT/d8" --release --min-api 26 --lib "$JAR" --output "$W" "$W"/classes/$3/*.class
(cd "$W" && zip -q a.apk classes.dex); "$BT/zipalign" -f 4 "$W/a.apk" "$W/b.apk"
keytool -genkeypair -keystore "$W/k" -storepass android -keypass android -alias k -dname "CN=test" -keyalg RSA -validity 30 >/dev/null 2>&1
"$BT/apksigner" sign --ks "$W/k" --ks-pass pass:android --out "$4" "$W/b.apk"; ls -la "$4"
