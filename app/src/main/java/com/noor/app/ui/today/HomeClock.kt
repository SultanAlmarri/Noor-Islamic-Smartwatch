package com.noor.app.ui.today

import java.time.Instant

/**
 * (16 December 2026) The home screen's moment: now, always, in the app. Debug and bench builds may set another moment
 * and a pace for it (TestHookReceiver's HOME_CLOCK: `--es at 06:40 --ef speed 10`), so that the Sun at sunrise and sunset
 * can be recorded on an emulator in real time or a known time-lapse, as the owner sees it, without changing the phone's
 * own clock. Never set by the app itself (as [com.noor.app.adhan.RingDebug.skyAtMs]).
 */
internal object HomeClock {
    @Volatile private var fromMs = 0L
    @Volatile private var realMs = 0L
    /** How many seconds of the moment shown go by each real second (1: real time). */
    @Volatile var speed = 1.0
        private set

    /** Whether another moment than now is set. */
    val set: Boolean get() = fromMs != 0L

    /** From now on the home screen shows [epochMs], going on at [speed] times real time. */
    fun at(epochMs: Long, speed: Double) {
        realMs = System.currentTimeMillis(); this.speed = speed.coerceIn(0.0, 3600.0); fromMs = epochMs
    }

    /** Back to now. */
    fun clear() { fromMs = 0L; speed = 1.0 }

    fun nowMs(): Long {
        val f = fromMs
        return if (f == 0L) System.currentTimeMillis() else f + ((System.currentTimeMillis() - realMs) * speed).toLong()
    }

    fun now(): Instant = Instant.ofEpochMilli(nowMs())
}
