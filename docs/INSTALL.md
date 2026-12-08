# Installing the development build

Two files from the [latest development build](https://github.com/SultanAlmarri/Noor-Islamic-Smartwatch/releases/tag/dev-latest):

| File | Goes on |
| --- | --- |
| `Noor-phone.apk` | the Android phone |
| `Noor-watch.apk` | the watch: any Wear OS watch (Galaxy Watch, Pixel Watch and others; Wear OS 4 or newer; the watch face part needs Wear OS 6) |

Both carry the same app id (`com.noor.smartwatch`) and the same development signature, which the phone and the watch need
in order to talk to each other. The original watch face **Noor Prayer 1.3.2** (`com.noorface.prayer`) is a separate app;
nothing here replaces or changes it.

## Phone

1. Open the link above on the phone and download `Noor-phone.apk`.
2. Open it. Android asks once to allow installs from the browser: allow, then install.
3. Open Noor, choose automatic location or a city.

If an earlier development build is installed and Android refuses the update ("package conflicts"), uninstall Noor first:
builds before 0.2.0 were signed with a temporary key.

## Watch from the phone, without a computer (0.35)

The phone app carries the watch app. On the phone: Minhad → Settings → **Watch** → **Install on watch**. The first time,
Android requires three things on the watch, which the page explains in plain words: turn on Developer options (tap
Software version several times), turn on ADB debugging and Wireless debugging (the watch on the same Wi-Fi as the phone),
and open **Pair new device**. The phone finds the watch on the Wi-Fi by itself; type the six-digit code the watch shows,
and the phone installs Minhad and opens it on the watch. The phone needs Android 12 or newer for this.

After that, updates are one tap: the phone notices that the watch has an older Minhad, says so in a notification and on
the Watch page (**Update watch**), and sends it the quietest way available: over Wi-Fi if Wireless debugging is still on
and the pairing remembered (nothing to do on the watch), otherwise over Bluetooth (the first time, the watch asks you to
let Minhad install its own updates on Android's "Install unknown apps" page: turn on the switch for Minhad and go back).
A watch forgets a paired phone after 7 days without a connection unless **Disable adb authorization timeout** is on in
its Developer options; the Bluetooth route does not need the pairing.

(A phone build made with `-Pminhad.carryWatchApp=false` does not carry the watch app: the Watch page then asks for a
`Noor-watch.apk` downloaded to the phone, through Android's file picker.)

## Watch (same method as Noor Prayer 1.3.2)

On the watch: **Settings → Developer options → ADB debugging** on, and **Wireless debugging** on. Under
**Wireless debugging → Pair new device** the watch shows an address with a port and a six-digit code.

On the computer, in the `platform-tools` folder:

```
adb pair <address:pair-port> <code>
adb connect <address:port shown on the Wireless debugging screen>
adb install Noor-watch.apk
```

If `adb` answers `more than one device/emulator` (for example, the phone is also connected), run `adb devices` and name
the watch: `adb -s <the watch's address:port from that list> install Noor-watch.apk`.

## Connect them

1. On the phone: Noor → **Watch** tab. Your watch appears with three steps: Noor on the watch, prayer settings,
   Noor watch face. Each turns green only when the watch itself confirms it.
2. On the watch: open Noor. It shows the next prayer, a countdown and today's times for the phone's location and method.
3. Tiles: swipe to the end of the tiles → **+** → **Prayer times** and/or **Noor** (Qibla, tasbih, calendar).
4. Complications: long-press the watch face → **Customise** → a complication slot → **Noor** → Next prayer, Hijri
   date, Qibla or Tasbih.
5. Watch face (Wear OS 6): on the phone, Watch tab → Noor watch face: choose a design (Horizon, Dial, Minimal or the
   original) and a colour, then **Show on my watch**. The first time, the watch opens Noor's face screen: confirm the
   permission once. Wear OS lets an app switch the watch face for you only once; if it has already done so (or you
   declined), touch and hold your watch face and choose **Noor**. After that, every change from the phone appears on the
   watch at once. Your other watch faces are not changed.

Once Noor is published on Google Play, step "Noor on the watch" becomes a single button on the phone that opens the
Play Store on the watch, where one tap installs it; no computer needed.

After the first sync the watch calculates on its own; the phone can be off or out of range. Changing location or settings
on the phone updates the watch the next time they are connected.

**Without the phone app:** open Noor on the watch and choose **Use my location** (allow location when asked) or
**Choose a city**. The watch then works fully on its own, alerts included (Settings on the watch → Prayer alerts).
