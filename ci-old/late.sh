#!/bin/bash
# Five tests of the widgets and one of the notification, before and after, with the app's own followers of the settings coming late (as on
# a busy machine) by 0, 1.2, 2 and 3.5 seconds
set +e; A=app/src/main/java/com/noor/app/NoorApplication.kt; T=app/src/test/java/com/noor/app; C="WidgetsTest WidgetsChangeTest WidgetsHandOverTest WidgetsSleepTest MinutesUnderBatterySaverTest StatusCutShortTest"
sed -i 's/\r$//' $A; cp $A App.kt; mkdir new; for c in $C; do cp $T/$c.kt new/; done
late() { python3 - "$1" <<'PY'
import sys
s=open('App.kt',encoding='utf-8').read()
for a in (".debounce(500)\n                .collect { com.noor.app.widget.Widgets.refresh(this@NoorApplication) }", ".debounce(300)\n                .collect { com.noor.app.notify.StatusNotification.refresh(this@NoorApplication) }"):
    assert s.count(a)==1,a
    if sys.argv[1]!='0': s=s.replace(a, a.replace('.collect { ', '.collect { kotlinx.coroutines.delay(%s); ' % sys.argv[1]))
open('app/src/main/java/com/noor/app/NoorApplication.kt','w',encoding='utf-8').write(s)
PY
grep -c "kotlinx.coroutines.delay($1); com.noor" $A; }
go() { n=$1; F=""; for c in $C; do F="$F --tests com.noor.app.$c"; done; echo "GO $n $(date +%T)"; ./gradlew :app:testDebugUnitTest --rerun $F -PtestForks=4 $ROBO > g.txt 2>&1; echo "END $n $? $(date +%T)"; grep -aE "^e: |went wrong" g.txt | head -5
  for c in $C; do x=app/build/test-results/testDebugUnitTest/TEST-com.noor.app.$c.xml; echo "  $n: $c $(grep -a -m1 '<testsuite' $x | grep -oE '(tests|failures|errors|time)="[^"]*"' | tr '\n' ' ')$(grep -a -m1 '<failure' $x | grep -oE 'message="[^"]*"' | cut -c1-170)"; done; }
for d in $1; do late $d; for c in $C; do cp ci-old/$c.kt $T/$c.kt; done; go old_$d; for c in $C; do cp new/$c.kt $T/$c.kt; done; go new_$d; done
