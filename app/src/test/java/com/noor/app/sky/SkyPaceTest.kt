package com.noor.app.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.33) The real sky's renderer sleeps between the pictures of a calm scene ([RealSkyFrame.calmWait]) instead of
 * waking at the tier's frame pace to find, most times, that no picture is due. Here both loops are run over an hour of
 * the renderer's clock, the old one as it was until 0.32 (it woke every `frameMs` and drew when `interval` had passed
 * or something lively was on show): the new one draws its calm pictures at the very same pace, starts every flight of
 * birds and every shooting star no later, and wakes far less often.
 */
class SkyPaceTest {
    private class Run(val scenes: List<Long>, val wakes: Int)

    /** Lively as RealSkyFrame.fill has it at worst: a flock in each period of 210 s (75 s of it), a meteor in each of 38 s (0.85 s). */
    private fun lively(ms: Long): Boolean = ms % 210_000L < 75_000L || ms % 38_000L < 850L

    private fun simulate(tier: RealSky.Tier, interval: Long, new: Boolean, start: Long, span: Long): Run {
        val scenes = ArrayList<Long>()
        var wakes = 0
        var t = start
        var last = -1_000_000L
        while (t < start + span) {
            wakes++
            val live = lively(t)
            if (live || t - last >= interval) { scenes += t; last = t }
            val wait = when {
                !new -> tier.frameMs
                live -> tier.frameMs
                else -> RealSkyFrame.calmWait(tier.frameMs, interval, t - last, t / 1000f)
            }
            t += wait
        }
        return Run(scenes, wakes)
    }

    @Test fun calmPicturesComeAsBeforeAndTheLoopRests() {
        val report = StringBuilder()
        for (tier in RealSky.Tier.entries) for (water in listOf(false, true)) {
            val interval = if (water) tier.waterMs else tier.stillMs
            val pace = RealSkyFrame.scenePace(tier.frameMs, interval)
            // Start in a calm stretch (no birds, no meteor): from 80 s on into the 210 s period.
            val start = 80_000L
            val old = simulate(tier, interval, false, start, 3_600_000L)
            val new = simulate(tier, interval, true, start, 3_600_000L)
            // 1. Within the calm stretch before the first flight, the same pictures at the same moments.
            val calmEnd = 114_000L
            assertEquals("$tier water=$water: calm pictures", old.scenes.filter { it < calmEnd }, new.scenes.filter { it < calmEnd })
            // 2. Between flights the calm pace is the old one, and nothing is ever drawn later than the old pace allows.
            val gaps = new.scenes.zipWithNext { a, b -> b - a }
            assertTrue("$tier water=$water: no calm gap longer than the old pace", gaps.all { it <= pace })
            // 3. Every flight's first picture comes no later than it did (within 2 ms: the old loop could wake on the very
            //    millisecond; the new one wakes just after it).
            val oldFirst = firstLively(old); val newFirst = firstLively(new)
            assertEquals("$tier water=$water: the same flights", oldFirst.keys, newFirst.keys)
            // (A flight that begins while another is on show, every frame drawn already, is only a frame's phase apart.)
            for ((b, s) in newFirst) if (b >= 0 && !lively(b - 1)) assertTrue("$tier water=$water: the flight from $b ms seen at $s ms, no later than ${oldFirst[b]} ms", s <= oldFirst.getValue(b) + 2)
            // 4. Far fewer wakes, about as many pictures.
            // (Where the calm pace is the frame pace, Ultra over water, nothing can be saved: at most a wake at each
            // moment a flight may set out, about 112 an hour.)
            if (pace > tier.frameMs) assertTrue("$tier water=$water: rests (${new.wakes} wakes, ${old.wakes} before)", new.wakes < old.wakes * 0.7)
            else assertTrue("$tier water=$water: (${new.wakes} wakes, ${old.wakes} before)", new.wakes <= old.wakes + 120)
            report.append("$tier ${if (water) "water" else "still"}: pictures ${old.scenes.size} -> ${new.scenes.size}, wakes ${old.wakes} -> ${new.wakes}\n")
        }
        println(report)
    }

    /** The first picture of each lively spell, by the moment the spell began (ms). */
    private fun firstLively(run: Run): Map<Long, Long> {
        val out = LinkedHashMap<Long, Long>()
        for (s in run.scenes) {
            if (!lively(s)) continue
            val birds = (s / 210_000L) * 210_000L; val meteor = (s / 38_000L) * 38_000L
            val began = maxOf(if (s - birds < 75_000L) birds else -1L, if (s - meteor < 850L) meteor else -1L)
            out.putIfAbsent(began, s)
        }
        return out
    }

    @Test fun neverSoonerThanTheFramePaceNorPastTheNextPicture() {
        for (tier in RealSky.Tier.entries) {
            val w = RealSkyFrame.calmWait(tier.frameMs, tier.stillMs, 0L, 100f)
            assertTrue(w >= tier.frameMs && w <= RealSkyFrame.scenePace(tier.frameMs, tier.stillMs))
            // Animations off: no flights to wait for.
            assertEquals(RealSkyFrame.scenePace(tier.frameMs, tier.stillMs), RealSkyFrame.calmWait(tier.frameMs, tier.stillMs, 0L, -1f))
            // Just before a flock may set out (t = 209.95 s): woken for it.
            assertTrue(RealSkyFrame.calmWait(tier.frameMs, tier.stillMs, 0L, 209.95f) <= 52L)
        }
    }
}
