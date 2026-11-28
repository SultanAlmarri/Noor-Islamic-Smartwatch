package com.noor.app.testing

import com.noor.app.data.Scenery

/**
 * What is left of the tester's options (0.14-0.26: Settings → Testing, the owner's "where I can control the seasons and
 * times and location ... so I can see how everything looks"). The owner, 28 November 2026: "remove the testers options
 * ... I don't need them anymore." Their page, their banner, their demo and their notification tests are gone (the
 * notification cases live on in the unit tests, `NotificationTests`). The home screen's sky still reads these few
 * values (ui/today/LivingSky.kt); nothing sets them any more, so the sky is always "as it really is". They can go
 * with those reads.
 */
object Tester {
    const val on = false
    val time: Float? = null
    val year: Float? = null
    val weather: Int? = null
    const val weatherDay = 0
    val fog: Float? = null

    /** The moment of the day the sky shows: always the real one. */
    fun shown(real: Double): Double = real

    /** Whether the tester is moving the sky: never. */
    const val moving = false

    private const val PREFS = "noor_tester"
    private const val K_RESTORE = "demo_restore_scenery"

    /**
     * At the app's start: if the app was closed while the tester's demo ran (0.22: the demo changed the scenery in
     * Settings as it went, keeping the user's own on disk), the user's own scenery is given back. Kept for phones that
     * were updated in the middle of a demo.
     */
    suspend fun restoreAfterDemo(context: android.content.Context, setScenery: suspend (Scenery) -> Unit) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, 0)
        val own = prefs.getString(K_RESTORE, null)?.let { n -> Scenery.entries.firstOrNull { it.name == n } } ?: return
        setScenery(own)
        prefs.edit().remove(K_RESTORE).apply()
    }
}
