package com.noor.alerts

import java.time.Instant

/**
 * (0.33) The clock the alarms read: the phone's. One place, so a test can walk a simulated phone through days, restarts
 * and clock changes ([nowMs] replaced) with the real scheduler, receiver and dispatcher. Nothing else changes: in the app
 * it is `System.currentTimeMillis()`, as each of them read for itself until 0.32.
 */
internal object AlertClock {
    @Volatile var nowMs: () -> Long = System::currentTimeMillis

    fun now(): Instant = Instant.ofEpochMilli(nowMs())
}
