#!/bin/bash
# The switch for the drawings of old ideas. Machine 0: what runs with and without it (Gradle's dry run, six parts), and the check's
# guard. Machine 1: every picture of the divided tests and of the left out ones, before and after, byte for byte.
set +e; D=com.noor.app.design; R=app/build/test-results/testDebugUnitTest
if [ "$1" = 0 ]; then
  all() { rm -rf in; n=$1; shift; for k in 0 1 2 3 4 5; do ./gradlew :app:testDebugUnitTest --test-dry-run --rerun -PtestShard=$k/6 -PtestForks=4 $ROBO "$@" > g.txt 2>&1 || { echo "part $k failed"; tail -20 g.txt; }
     grep -aE "^e: |went wrong|left out" g.txt | sort | uniq -c | head -4; mkdir -p in/phone-$k; cp $R/*.xml in/phone-$k/; done; look "$n"; }
  look() { echo "=== $1"; python3 tools/ci/phone_parts.py check in; echo "=== ended with $?"; }
  all "as it is"
  cp app/test-drawings.txt d.txt; echo com.noor.app.StatusCutShortTest >> app/test-drawings.txt; all "a test that asserts put behind the switch"
  cp d.txt app/test-drawings.txt; echo com.noor.app.design.NoSuchTest >> app/test-drawings.txt; look "a name that is no test, same reports"; cp d.txt app/test-drawings.txt
  all "with -Pdrawings" -Pdrawings
  rm in/phone-*/TEST-com.noor.app.design.WelcomeConceptsTest.xml; look "with -Pdrawings, one of them missing"
  ./gradlew :app:testDebugUnitTest --tests $D.WelcomeConceptsTest $ROBO > g.txt 2>&1; echo "=== one drawing asked for by name without the switch: ended with $?"; grep -aE "left out|No tests found" g.txt
else
  T="app/src/test/java/com/noor/app/design/TodaySunsetStripDesignTest.kt app/src/test/java/com/noor/app/design/Icons035DesignTest.kt app/src/test/java/com/noor/app/design/RelocateGlyphConceptsTest.kt"
  run() { n=$1; shift; rm -rf app/build/design; F=""; for c in $1; do F="$F --tests $c"; done; shift; echo "GO $n $(date +%T)"; ./gradlew :app:testDebugUnitTest --rerun $F -PtestForks=4 $ROBO "$@" > g.txt 2>&1; echo "END $n $? $(date +%T)"
     grep -aE "^e: |went wrong|FAILED|left out" g.txt | head; for x in $R/*.xml; do echo "  $n $(grep -a -m1 '<testsuite' $x | grep -oE '(name|tests|failures|errors|time)="[^"]*"' | tr '\n' ' ')"; done
     (cd app/build/design && find . -type f | sort | xargs sha256sum) > $n.txt; echo "  $n: $(wc -l < $n.txt) files"; }
  O="$D.StudioConceptsTest $D.TodayArchCandidates360DesignTest $D.TodayArchCandidates411DesignTest $D.WelcomeConceptsTest $D.WidgetEditorConceptsDesignTest com.noor.app.ui.support.SupportConceptsDesignTest"
  mkdir new; cp $T new/; for f in $T; do cp ci-old/$(basename $f) $f; done
  run before "$D.TodaySunsetStripDesignTest1 $D.TodaySunsetStripDesignTest2 $D.TodaySunsetStripDesignTest3 $D.Icons035DesignTest $D.RelocateGlyphConceptsTest $O" -Pdrawings
  for f in $T; do cp new/$(basename $f) $f; done; N="$D.TodaySunsetStripDesignTest1 $D.TodaySunsetOldStripsDesignTest1 $D.TodaySunsetOldStripsDesignTest2 $D.TodaySunsetOldStripsDesignTest3 $D.Icons035DesignTest $D.Icons035BeforeDesignTest $D.RelocateGlyphConceptsTest $D.RelocateGlyphTurnsDesignTest $O"
  run after "$N" -Pdrawings; run ordinary "$N"
  echo "PICTURES only before: $(comm -23 <(cut -c67- before.txt) <(cut -c67- after.txt) | tr '\n' ' ')"; echo "PICTURES only after: $(comm -13 <(cut -c67- before.txt) <(cut -c67- after.txt) | tr '\n' ' ')"
  echo "PICTURES that differ: $(comm -3 <(sort before.txt) <(sort after.txt) | cut -c67- | tr -d '\t' | sort -u | tr '\n' ' ')"; echo "PICTURES still drawn ordinarily: $(cut -c67- ordinary.txt | tr '\n' ' ')"
fi
