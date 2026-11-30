package com.noor.app.sky

/**
 * (0.33) The real sky's own account of a drag (or of the opening): for each picture drawn while the Sun is dragged, the
 * render thread's CPU time and wall time (ms), and the pictures uploaded to the GPU, decodes asked for and programs
 * built meanwhile. Kept in fixed arrays (nothing is made per frame); summed up in one log line when the drag ends
 * (`NoorRealSky: drag ...`), which tools/devicetest/smooth.sh collects. The owner's "sometimes it's a bit choppy" is
 * about the slow frames, so the line gives the percentiles and how many frames went over 8.3, 16.7 and 33 ms.
 */
internal class FrameStats(capacity: Int = 4096) {
    private val cpu = FloatArray(capacity)
    private val wall = FloatArray(capacity)
    private val sorted = FloatArray(capacity)
    var frames = 0; private set
    var uploads = 0; private set
    var uploadMs = 0f; private set
    var uploadMaxMs = 0f; private set
    var uploadBytes = 0L; private set
    var decodes = 0; private set
    var links = 0; private set
    var linkMs = 0f; private set

    fun frame(cpuMs: Float, wallMs: Float) {
        if (frames < cpu.size) { cpu[frames] = cpuMs; wall[frames] = wallMs }
        frames++
    }
    fun upload(ms: Float, bytes: Long) { uploads++; uploadMs += ms; uploadBytes += bytes; if (ms > uploadMaxMs) uploadMaxMs = ms }
    fun decode() { decodes++ }
    fun link(ms: Float) { links++; linkMs += ms }

    fun reset() { frames = 0; uploads = 0; uploadMs = 0f; uploadMaxMs = 0f; uploadBytes = 0L; decodes = 0; links = 0; linkMs = 0f }

    /** The [p]th percentile (0..1) of the first [n] values of [a], nearest rank. */
    private fun pct(a: FloatArray, n: Int, p: Float): Float {
        if (n == 0) return 0f
        System.arraycopy(a, 0, sorted, 0, n)
        java.util.Arrays.sort(sorted, 0, n)
        val k = (kotlin.math.ceil(p * n).toInt() - 1).coerceIn(0, n - 1)
        return sorted[k]
    }

    private fun over(a: FloatArray, n: Int, ms: Float): Int { var c = 0; for (i in 0 until n) if (a[i] > ms) c++; return c }

    /** One line: what [what] cost, frame by frame. */
    fun summary(what: String): String {
        val n = minOf(frames, cpu.size)
        fun f(x: Float) = "%.1f".format(java.util.Locale.ROOT, x)
        return "$what frames=$frames" +
            " cpu_ms p50=${f(pct(cpu, n, 0.5f))} p90=${f(pct(cpu, n, 0.9f))} p99=${f(pct(cpu, n, 0.99f))} max=${f(pct(cpu, n, 1f))}" +
            " wall_ms p50=${f(pct(wall, n, 0.5f))} p90=${f(pct(wall, n, 0.9f))} p99=${f(pct(wall, n, 0.99f))} max=${f(pct(wall, n, 1f))}" +
            " over8.3=${over(wall, n, 8.33f)} over16.7=${over(wall, n, 16.7f)} over33=${over(wall, n, 33.3f)}" +
            " uploads=$uploads (${f(uploadMs)} ms, max ${f(uploadMaxMs)} ms, ${uploadBytes / 1024} KB) decodes=$decodes links=$links (${f(linkMs)} ms)"
    }
}
