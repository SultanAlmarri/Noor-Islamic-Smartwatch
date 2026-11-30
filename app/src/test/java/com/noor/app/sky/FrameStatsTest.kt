package com.noor.app.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (0.33) The drag's account the renderer logs (and smooth.sh collects) says what happened, frame by frame. */
class FrameStatsTest {
    @Test fun percentilesAndSlowFrames() {
        val s = FrameStats()
        for (i in 1..100) s.frame(cpuMs = i / 10f, wallMs = i.toFloat())
        s.upload(3f, 2048); s.upload(1f, 1024); s.decode(); s.link(5f)
        val line = s.summary("drag")
        assertTrue(line, line.startsWith("drag frames=100 "))
        assertTrue(line, line.contains("cpu_ms p50=5.0 p90=9.0 p99=9.9 max=10.0"))
        assertTrue(line, line.contains("wall_ms p50=50.0 p90=90.0 p99=99.0 max=100.0"))
        assertTrue(line, line.contains("over8.3=92 over16.7=83 over33=67"))
        assertTrue(line, line.contains("uploads=2 (4.0 ms, max 3.0 ms, 3 KB) decodes=1 links=1 (5.0 ms)"))
        s.reset()
        assertEquals("drag frames=0 cpu_ms p50=0.0 p90=0.0 p99=0.0 max=0.0 wall_ms p50=0.0 p90=0.0 p99=0.0 max=0.0 over8.3=0 over16.7=0 over33=0 uploads=0 (0.0 ms, max 0.0 ms, 0 KB) decodes=0 links=0 (0.0 ms)", s.summary("drag"))
    }

    @Test fun aLongDragIsCountedWithoutGrowing() {
        val s = FrameStats(capacity = 8)
        repeat(20) { s.frame(1f, 1f) }
        assertTrue(s.summary("drag").startsWith("drag frames=20 cpu_ms p50=1.0"))
    }
}
