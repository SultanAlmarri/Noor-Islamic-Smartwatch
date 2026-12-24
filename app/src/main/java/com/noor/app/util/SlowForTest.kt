package com.noor.app.util

/**
 * (24 December 2026) Debug builds only (set by the debug hook SLOW; never in a release, where nothing sets them): the
 * scene's picture drawn ahead of a ring, and each widget update, made this much slower, to show on a device what a slow
 * drawing or update held open does to an Adhan due meanwhile. 0: as always.
 */
object SlowForTest {
    @Volatile var pictureMs = 0L
    @Volatile var widgetMs = 0L
}
