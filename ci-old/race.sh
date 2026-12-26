#!/bin/bash
# Who changes Robolectric's list of fonts beside a test? The clean-up's own walk through that list, again and again, while the app starts.
set +e; A=app/src/main/java/com/noor/app/NoorApplication.kt; T=app/src/test/java/com/noor/app
write() { cat > $T/$1.kt <<KT
package com.noor.app

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class $1 {
    @Test fun walk() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        $2
        val fonts = org.robolectric.shadows.ShadowFontBuilder::class.java.getDeclaredField("resettableByteBuffers").apply { isAccessible = true }.get(null) as Map<*, *>
        var walks = 0L; var hit = 0; val began = System.nanoTime(); var last = 0L; val first = fonts.size
        while (System.nanoTime() - began < 6_000_000_000L) try { for (e in fonts) e.value; walks++ } catch (e: ConcurrentModificationException) { hit++; last = (System.nanoTime() - began) / 1_000_000 }
        println("WALK $1: fonts " + first + " at the start, " + fonts.size + " after; " + walks + " walks, " + hit + " times the list changed under one, the last after " + last + " ms; the app's own type read: " + app.container.ownType.isCompleted)
    }
}
KT
}
write WalkBesideTheStartTest ""; write WalkAfterTheEndTest "app.onTerminate()"
sed -i 's/\r$//' $A; cp $A App.kt
go() { echo "GO $1 $(date +%T)"; ./gradlew :app:testDebugUnitTest --rerun --tests com.noor.app.WalkBesideTheStartTest --tests com.noor.app.WalkAfterTheEndTest $ROBO > g.txt 2>&1; echo "END $1 $? $(date +%T)"; grep -aE "^e: |went wrong" g.txt | head -5
  grep -aho "WALK .*" app/build/test-results/testDebugUnitTest/TEST-com.noor.app.Walk*.xml; for x in app/build/test-results/testDebugUnitTest/TEST-com.noor.app.Walk*.xml; do grep -a -m1 -A6 "<failure" $x | cut -c1-190; done; }
go as_it_is; go again
# without the app's own reading of its type: does anybody else change the list?
sed -i 's/R.font.plex_arabic_medium, R.font.plex_arabic_regular, R.font.plex_arabic_semibold, R.font.plex_arabic_light, R.font.reem_kufi, R.font.plex_arabic_bold)) {/0).take(0)) {/' $A; grep -n "take(0)" $A | cut -c1-120; go no_type_read_at_the_start
