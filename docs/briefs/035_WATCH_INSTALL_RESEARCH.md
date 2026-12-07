# 0.35: installing Minhad on the watch from the phone (research, 7 December 2026)

The owner: "I want you to figure something out about putting Minhad on my watch quickly and easily from the phone
app ... I just want bingo, one button and it's done." A helper researched it (documents and code only; nothing run on a
device). Summary of its findings:

1. **Google Play** is the only true one tap (Play Store → install on watch; updates by themselves). Needs the owner's
   developer account, the 12-tester/14-day closed test for a new personal account, Play App Signing (a Play build can
   never install over a GitHub build: one uninstall, settings lost), and the blockers already in `docs/RELEASE.md`
   (D1 the Dubai Adhan licence, D4/C10 the Studio face is a `BIND_WALLPAPER` face Play no longer installs, bundles).
   Galaxy Store and Galaxy Wearable cannot install Wear OS apps (Samsung FAQ). Not for this release.
2. **The phone installs the watch app over Wi-Fi itself** (Android's Wireless debugging, the user's own switch and
   pairing code; public APIs only: TLS pairing (SPAKE2) with the key from `android.net.ssl.SSLSockets.exportKeyingMaterial`
   (Android 12+), the ADB connection over TLS, its install service). First time about 2 minutes on the watch: tap
   "Software version" 7 times, turn on ADB debugging and Wireless debugging (same Wi-Fi as the phone), "Pair new device"
   shows a 6-digit code, type it in Minhad → Watch → Install on watch. Code to adapt: Shizuku (Apache-2.0:
   `AdbPairingClient.kt`, `AdbClient.kt`, `AdbKey.kt`, its pairing's native part; replace its hidden Conscrypt call with
   the public SSLSockets one). Avoid libadb-android's pairing (spake2-java is LGPL-3.0). dadb (Apache-2.0) has no TLS or
   pairing. The watch app (11.5 MB) must ride inside the phone app (the repository is private). Risks, untested: the
   watch turning Wi-Fi off while on Bluetooth; mDNS discovery of the watch's port; pairing withdrawn after 7 days unless
   "Disable adb authorization timeout". About 3 to 5 days of work. Not in a Play build (Play forbids it).
3. **The watch app updates itself from the phone over Bluetooth** after the first install: the phone sends the new
   watch APK through the Data Layer (as `WatchSoundSender` sends sounds) and the watch installs it with
   `PackageInstaller`. Silent (`USER_ACTION_NOT_REQUIRED`) only when the installer is the update owner / installer of
   record / updating itself, holds REQUEST_INSTALL_PACKAGES (the user's "Install unknown apps" consent, often hidden on
   Galaxy Watches) and `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, and the app targets API 33+ on Android 15 / 34+ on 16.
   Otherwise one "Install" tap on the watch per update. About 2 days. Not in a Play build.

Recommendation: build 2 and 3 into the GitHub build; keep preparing Play internal testing as the true one button.
Honest message: without Play it cannot be one button the first time (Android makes the user turn on the watch's
developer switches himself); it drops from ~10 minutes with a computer to ~2 minutes with phone and watch, then one tap.
