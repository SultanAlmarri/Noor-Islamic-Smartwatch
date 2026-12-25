package com.noor.app.ui.components.alive

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the pages' living sky asks for a picture and when it must not: each asked for draws the whole page again. */
@RunWith(RobolectricTestRunner::class)
class BackdropLifeTest {
    private class Clock : MonotonicFrameClock {
        @Volatile var asked = 0
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { asked++; delay(16); return onFrame(System.nanoTime()) }
    }

    private val home = mutableStateOf(false)
    private val sounds = mutableStateOf(false)
    private fun live(saver: Boolean = false, inFront: Boolean = true, moves: Boolean = true, block: suspend (BackdropLife, Clock) -> Unit) = runBlocking {
        val life = BackdropLife(); val clock = Clock()
        withContext(Dispatchers.Default + clock) {
            val job = launch { life.run({ home.value }, { saver }, { inFront }, { moves }, { sounds.value }) }
            block(life, clock); job.cancelAndJoin()
        }
    }
    private fun goHome(yes: Boolean) { home.value = yes; Snapshot.sendApplyNotifications() }

    @Test fun aFewPicturesASecondAndNoMore() = live { life, clock ->
        val t = life.seconds; delay(2_000)
        assertTrue("${clock.asked} pictures in two seconds", clock.asked in 6..14)
        assertTrue("it does not move", life.seconds > t + 0.8f); assertTrue("it does not come", life.amp > 0.1f)
    }

    @Test fun withBatterySaverItIsOneFinishedPicture() = live(saver = true) { life, clock -> stands(life, clock) }
    @Test fun withoutAnimationsItIsOneFinishedPicture() = live(moves = false) { life, clock -> stands(life, clock) }
    private suspend fun stands(life: BackdropLife, clock: Clock) {
        delay(400); assertEquals("not finished", 1f, life.amp); val t = life.seconds; val f = life.frame.intValue
        delay(800); assertEquals("it asks for pictures", 0, clock.asked); assertEquals("it moves", t, life.seconds); assertEquals("it is drawn again", f, life.frame.intValue)
        goHome(true); delay(300); assertEquals("on Home it is not the still sky", 0f, life.amp)
        goHome(false); delay(300); assertEquals("back on the page it is not finished", 1f, life.amp)
    }

    @Test fun behindASheetItStands() = live(inFront = false) { life, clock -> val t = life.seconds; delay(700); assertEquals(0, clock.asked); assertEquals(t, life.seconds) }

    @Test fun underAScrollingFingerItStands() = live { life, clock ->
        delay(300); repeat(3) { life.scrolls.onPreScroll(Offset(0f, 5f), NestedScrollSource.UserInput); delay(50) }
        val asked = clock.asked; val t = life.seconds
        repeat(12) { life.scrolls.onPreScroll(Offset(0f, 5f), NestedScrollSource.UserInput); delay(50) }
        assertTrue("${clock.asked - asked} pictures under the finger", clock.asked - asked <= 1); assertTrue("it moved", life.seconds - t < 0.06f)
    }

    /** While an Adhan sounds the light round the bell is what moves: the masses slow to a stand where they are, and go on from there. */
    @Test fun whileAnAdhanSoundsItComesToRestAndGoesOnFromThere() = live { life, clock ->
        fun adhan(yes: Boolean) { sounds.value = yes; Snapshot.sendApplyNotifications() }
        val steps = mutableListOf<Float>()
        suspend fun watch(ms: Int) { var was = life.seconds; repeat(ms / 20) { delay(20); steps += life.seconds - was; was = life.seconds } }
        delay(3_600); assertEquals("not all there yet", 1f, life.amp)
        val before = life.seconds; adhan(true); watch(1_000)
        assertTrue("it stops at a stroke", life.seconds > before); assertTrue("it goes on: ${life.seconds - before} s", life.seconds - before < 0.6f)
        val t = life.seconds; val asked = clock.asked; val f = life.frame.intValue
        delay(2_500)
        assertEquals("it moves", t, life.seconds); assertEquals("it asks for pictures", asked, clock.asked); assertEquals("it is drawn again", f, life.frame.intValue); assertEquals(1f, life.amp)
        adhan(false); watch(2_000)
        assertTrue("it does not go on: ${life.seconds - t} s", life.seconds - t > 0.9f)
        assertTrue("it jumps: ${steps.max()} s", steps.min() >= 0f && steps.max() < 0.4f)
    }

    @Test fun onHomeItSleepsAndIsTheStillSky() {
        goHome(true)
        live { life, clock ->
            delay(500); assertEquals("it asks for pictures on Home", 0, clock.asked); assertEquals(0f, life.amp)
            goHome(false); delay(1_000); assertTrue("it does not wake", life.amp > 0f)
            goHome(true); delay(600); assertEquals("not still again", 0f, life.amp)
            val asked = clock.asked; delay(500); assertEquals("it asks for pictures on Home again", asked, clock.asked)
        }
        goHome(false)
    }
}
