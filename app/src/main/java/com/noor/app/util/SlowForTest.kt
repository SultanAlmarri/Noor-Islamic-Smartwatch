package com.noor.app.util

/**
 * (24 December 2026) Debug builds only (set by the debug hook SLOW; never in a release, where nothing sets them): the
 * scene's picture drawn ahead of a ring, and each widget update, made this much slower, to show on a device what a slow
 * drawing or update held open does to an Adhan due meanwhile. 0: as always.
 */
object SlowForTest {
    @Volatile var pictureMs = 0L
    @Volatile var widgetMs = 0L
    /** (26 December 2026) The main thread held for this long, once, in the middle of a picture's drawing: a slow or busy phone. */
    @Volatile var pictureHoldsMs = 0L
    /** Seconds: while the slowed picture is being drawn (7 s into it) a test Adhan is set this far ahead, in the app's
     *  own process, as a user setting an alarm meanwhile would (no broadcast: one would wait behind the drawing). */
    @Volatile var ringDuringS = 0
}
