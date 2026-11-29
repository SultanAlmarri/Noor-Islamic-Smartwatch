#!/usr/bin/env bash
# (0.32) Each widget with chosen options of its own, on an emulator, photographed as a real Android system draws it
# (the widget host, tools/widgethost): the widget editor's options checked on the home screen's real views, not only in
# Robolectric. Made for the owner's PC (docs/WIDGETS_032_NOTES.md), where it runs on its own emulator:
#
#   tools/widgethost/options.sh <app debug apk> <widget host apk> <pages file> <output dir>
#
# The pages file has one page per line, "name|spec" (blank lines and lines starting with # are skipped). spec is the
# host's (HostActivity: Provider=WxH,WxH;Provider=WxH), and a size may carry "+o=<options>": the widget's own options in
# WidgetOptions.encode's keys, written with ':' for '=' and '/' for ';' (the host's spec already uses those), e.g.
#   next_dates|NextPrayerWidget=176x84+o=ly:COMPACT,176x84+o=ly:COMPACT/hi:true/gr:true
# For each bound widget the options are saved through the debug app's TestHookReceiver (WIDGET_OPTIONS), which rebuilds
# every widget, and the page is photographed once the host has been quiet: <name>.png, and <name>.txt (the host's
# lines: what each widget received, where it is). The host's label over each widget repeats its options.
#
# Environment: ADB (the adb binary, with -s <serial> if more than one device), LANG_APP [en] and DIGITS [western] (Minhad's
# language and digits), WHEN [11270700] (MMDDhhmm UTC, 2026: 11:00 on Friday 27 November in Dubai, before Jumu'ah),
# NIGHT [no] (the system's dark theme), BG [wallpaper|neutral], INSTALL [yes].
set -u
APK="$1"; HOSTAPK="$2"; PAGES="$3"; OUT="$4"
ADB="${ADB:-adb}"
PKG=com.noor.smartwatch
HOST=com.noor.widgethost
HACT=$HOST/.HostActivity
HOOK=$PKG/com.noor.app.debug.TestHookReceiver
LANG_APP="${LANG_APP:-en}"; DIGITS="${DIGITS:-western}"; WHEN="${WHEN:-11270700}"; NIGHT="${NIGHT:-no}"; BG="${BG:-neutral}"
mkdir -p "$OUT"
log() { echo "[options $(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }
a() { $ADB "$@"; }
hook() { local x="$1"; shift; a shell am broadcast -a "com.noor.smartwatch.debug.$x" "$@" -n $HOOK >/dev/null; }

a wait-for-device
a root >/dev/null 2>&1; sleep 2; a wait-for-device
if [ "${INSTALL:-yes}" = yes ]; then
  a install -r -g "$APK" | tail -1 | tee -a "$OUT/steps.txt"
  a install -r -g "$HOSTAPK" | tail -1 | tee -a "$OUT/steps.txt"
fi
a shell appwidget grantbind --package $HOST >/dev/null 2>&1
a shell settings put global auto_time 0
a shell settings put global auto_time_zone 0
a shell cmd alarm set-timezone Asia/Dubai >/dev/null 2>&1 || a shell setprop persist.sys.timezone Asia/Dubai
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP; a shell wm dismiss-keyguard >/dev/null 2>&1
a shell settings put secure immersive_mode_confirmations confirmed
for k in animator_duration_scale transition_animation_scale window_animation_scale; do a shell settings put global $k 0; done
a shell cmd uimode night "$NIGHT" >/dev/null
hook CITY --es city dxb; sleep 3
hook LANG --es lang "$LANG_APP" --es numerals "$DIGITS"; sleep 4

while IFS= read -r line <&3 || [ -n "$line" ]; do
  line="${line%$'\r'}"
  case "$line" in ''|'#'*) continue;; esac
  name="${line%%|*}"; spec="${line#*|}"
  page=0
  while [ $page -lt 6 ]; do
    RUN="o$(date +%s%N | cut -c8-16)"
    a shell "date -u ${WHEN}2026.00" >/dev/null
    a shell am force-stop $HOST; sleep 1
    a logcat -c
    a shell "am start -W -n $HACT --es run $RUN --es spec '$spec' --ei page $page --es bg $BG --el hold 12000" >/dev/null
    sleep 5
    lines=$(a logcat -d -s NoorWidgetHost:I | grep "NoorWidgetHost: $RUN ")
    if echo "$lines" | grep -q " NOPAGE "; then break; fi
    # Each widget's own options, saved for its id (the app then rebuilds every widget).
    echo "$lines" | grep " BOUND " | while read -r b; do
      id=$(echo "$b" | grep -oE 'id=[0-9]+' | head -1 | cut -d= -f2)
      o=$(echo "$b" | grep -oE 'options=o=[^ ]+' | sed -e 's/^options=o=//' -e 's/:/=/g' -e 's#/#;#g')
      # (Quoted again for the device's shell, which would split the options at their ';'.)
      [ -n "$o" ] && hook WIDGET_OPTIONS --ei id "$id" --es options "'$o'" < /dev/null
    done
    n=0
    until a logcat -d -s NoorWidgetHost:I | grep -qE "NoorWidgetHost: $RUN DONE"; do sleep 2; n=$((n + 2)); [ $n -gt 150 ] && break; done
    a logcat -d -s NoorWidgetHost:I | grep "NoorWidgetHost: $RUN " | sed -E 's/^.*NoorWidgetHost: //' > "$OUT/${name}_p$page.txt"
    sleep 2
    a exec-out screencap -p > "$OUT/${name}_p$page.png"
    log "${name} page $page: $(grep -c ' UPDATE ' "$OUT/${name}_p$page.txt") updates, $(grep -c ' ERROR ' "$OUT/${name}_p$page.txt") errors, $(grep -oE '(READY|TIMEOUT)' "$OUT/${name}_p$page.txt" | head -1)"
    page=$((page + 1))
  done
done 3< "$PAGES"
a shell am force-stop $HOST
log done
