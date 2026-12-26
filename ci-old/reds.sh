#!/bin/bash
# Proof for the two cures, on GitHub's machine: each fault made certain (a slow machine played), without and with the cure
set +e; mkdir -p out
A=app/src/main/java/com/noor/app/NoorApplication.kt; S=app/src/test/java/com/noor/app/StatusCutShortTest.kt; cp $A App.kt; cp $S New.kt
sed -i 's/\r$//' App.kt New.kt ci-old/OldCut.kt
go() { n=$1; shift; echo "GO $n $(date +%T)"; T=""; for c in "$@"; do T="$T --tests com.noor.app.$c"; done
  ./gradlew :app:testDebugUnitTest --rerun $T -PtestForks=2 $ROBO > g.txt 2>&1; echo "END $n $? $(date +%T)"; grep -aE "^e: |FAILED|went wrong" g.txt | grep -v "Task :" | head -5
  for c in "$@"; do x=app/build/test-results/testDebugUnitTest/TEST-com.noor.app.$c.xml; echo "  $n: $c $(grep -a -m1 '<testsuite' $x | grep -oE '(tests|failures|errors|time)="[^"]*"' | tr '\n' ' ')"; grep -a -m1 -A6 "<failure" $x | cut -c1-190 | sed "s/^/WHY $n /"; done; }
# the follower of the settings that rebuilds the notification comes late, as on a busy machine
late() { python3 - "$1" <<'PY'
import sys
s=open('App.kt',encoding='utf-8').read(); a=".debounce(300)\n                .collect { com.noor.app.notify.StatusNotification.refresh(this@NoorApplication) }"
assert s.count(a)==1; open('app/src/main/java/com/noor/app/NoorApplication.kt','w',encoding='utf-8').write(s.replace(a, a.replace('.collect { ', '.collect { kotlinx.coroutines.delay(%s); ' % sys.argv[1])))
PY
grep -n "kotlinx.coroutines.delay($1); com.noor" $A | cut -c1-140; }
# the app's fonts take long to read: each is made anew again and again for six seconds
fonts() { python3 - "$1" <<'PY'
import sys
s=open('App.kt',encoding='utf-8').read(); a="                runCatching { androidx.core.content.res.ResourcesCompat.getFont(this@NoorApplication, id) }\n            }\n"
assert s.count(a)==1
s=s.replace(a, a+"            val until = System.currentTimeMillis() + 6_000\n            while (System.currentTimeMillis() < until) android.graphics.fonts.Font.Builder(resources, R.font.reem_kufi).build()\n")
if sys.argv[1]=='nowait':
    b="        started?.ownType?.let { kotlinx.coroutines.runBlocking { it.join() } }\n"; assert s.count(b)==1; s=s.replace(b,'')
open('app/src/main/java/com/noor/app/NoorApplication.kt','w',encoding='utf-8').write(s)
PY
grep -c "ownType?.let" $A; }
if [ "$1" = 0 ]; then
  for d in 1200 1700; do
    late $d; cp ci-old/OldCut.kt $S; go old_late_$d StatusCutShortTest; cp New.kt $S; go new_late_$d StatusCutShortTest
  done
  cp App.kt $A; cp New.kt $S; sed -i '/coroutineContext.job.children.forEach/d' $S; grep -c "job.children" $S; go new_without_the_end_of_the_followers StatusCutShortTest
  cp New.kt $S; go new_as_it_is StatusCutShortTest
else
  go as_it_is TypeReadBeforeTheEndTest ui.qibla.CompassAvailabilityTest
  fonts nowait; go slow_fonts_without_the_wait TypeReadBeforeTheEndTest ui.qibla.CompassAvailabilityTest
  fonts wait; go slow_fonts_with_the_wait TypeReadBeforeTheEndTest ui.qibla.CompassAvailabilityTest
  cp App.kt $A; sed -i '/started?.ownType?.let/d' $A; grep -c "ownType?.let" $A; go fonts_as_they_are_without_the_wait TypeReadBeforeTheEndTest
fi
