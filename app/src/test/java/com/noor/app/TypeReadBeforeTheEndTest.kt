package com.noor.app

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) The app reads its own type (six fonts) in the background as it starts. A test shorter than that was over in
 * the middle of it: Robolectric, clearing its list of fonts, met the next one being added and failed a test whose own checks had
 * all passed (ConcurrentModificationException in CompassAvailabilityTest). So the app's end waits for its type.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TypeReadBeforeTheEndTest {
    @Test fun theAppDoesNotEndWhileItsTypeIsStillBeingRead() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        app.onTerminate()   // (as Robolectric does after every test, before it clears anything)
        assertTrue("the app has ended, and its fonts are still being read", app.container.ownType.isCompleted)
    }
}
