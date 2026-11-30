package com.noor.wear.data

import android.content.Context
import android.os.SystemClock
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight

/**
 * (0.33) Whether this watch has Google Play services that can be used. Wear OS watches sold in China have none: there
 * the watch asks Android itself for its position ([com.noor.shared.location.PlatformLocation]) and works on its own,
 * as a watch with no phone in reach does (the phone link goes through Play services).
 *
 * Asked before every use of Google's location or Wear OS services rather than letting each call fail: a failed call
 * also makes Google's library post its own notification about Play services. On a watch with them nothing changes.
 */
object PlayServices {
    /** Replaced in tests. */
    @Volatile internal var probe: (Context) -> Boolean = { c ->
        runCatching { GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS }.getOrDefault(false)
    }

    @Volatile private var answer: Boolean? = null
    @Volatile private var answeredAt = 0L

    /** The answer is kept for a minute (it asks the package manager): Play services can be updated meanwhile. */
    fun available(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        answer?.let { if (now - answeredAt < 60_000L) return it }
        return probe(context.applicationContext ?: context).also { answer = it; answeredAt = now }
    }

    /** For tests: forget the kept answer. */
    internal fun forget() { answer = null }
}
