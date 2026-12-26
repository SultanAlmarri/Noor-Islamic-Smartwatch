#!/bin/bash
# The order seen in run 51898180515, played on purpose: the app's own rebuild waits for the test's first one and starts at the very
# moment that ends; it takes a while (as on a busy machine), and the test's thread goes on a tenth of a second later.
set +e
A=app/src/main/java/com/noor/app/NoorApplication.kt; N=app/src/main/java/com/noor/app/notify/StatusNotification.kt; S=app/src/test/java/com/noor/app/StatusCutShortTest.kt
for f in $A $N $S ci-old/OldCut.kt; do sed -i 's/\r$//' $f; done; cp $A App.kt; cp $N Not.kt; cp $S New.kt
go() { n=$1; echo "GO $n $(date +%T)"; ./gradlew :app:testDebugUnitTest --rerun --tests com.noor.app.StatusCutShortTest $ROBO > g.txt 2>&1; echo "END $n $? $(date +%T)"; grep -aE "^e: |went wrong" g.txt | head -5
  x=app/build/test-results/testDebugUnitTest/TEST-com.noor.app.StatusCutShortTest.xml; echo "  $n: $(grep -a -m1 '<testsuite' $x | grep -oE '(tests|failures|errors|time)="[^"]*"' | tr '\n' ' ')"; grep -a -m1 -A3 "<failure" $x | cut -c1-190 | sed "s/^/WHY $n /"; }
busy() { python3 - "$1" <<'PY'
import sys
s=open('App.kt',encoding='utf-8').read(); a=".debounce(300)\n                .collect { com.noor.app.notify.StatusNotification.refresh(this@NoorApplication) }"
assert s.count(a)==1; open('app/src/main/java/com/noor/app/NoorApplication.kt','w',encoding='utf-8').write(s.replace(a, a.replace('.collect { ', '.collect { kotlinx.coroutines.delay(%s); ' % sys.argv[1])))
s=open('Not.kt',encoding='utf-8').read()
for a,b in (("    suspend fun refresh(context: Context) = rebuilding.withLock { refreshNow(context) }\n","    suspend fun refresh(context: Context) { rebuilding.withLock { refreshNow(context) }; kotlinx.coroutines.delay(100) }\n"),
            ("        afterRead?.invoke()\n","        afterRead?.invoke(); kotlinx.coroutines.delay(800)\n")):
    assert s.count(a)==1,a; s=s.replace(a,b)
open('app/src/main/java/com/noor/app/notify/StatusNotification.kt','w',encoding='utf-8').write(s)
PY
}
for d in 1200 1500; do busy $d; cp ci-old/OldCut.kt $S; go old_$d; cp New.kt $S; go new_$d; done
busy 0; go new_0; sed -i '/coroutineContext.job.children.forEach/d' $S; echo "left: $(grep -c 'job.children' $S)"; go new_0_without_the_end_of_the_followers
