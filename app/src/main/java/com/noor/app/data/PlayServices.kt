package com.noor.app.data

import android.content.Context
import android.os.SystemClock
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight

/**
 * (0.33) Whether this phone has Google Play services that can be used. Huawei's phones since 2019, phones sold in
 * China and phones with Google removed have none: there Minhad asks Android itself for the position
 * ([com.noor.shared.location.PlatformLocation]) and the Watch page says a watch cannot be reached, calmly.
 *
 * Asked before every use of Google's location or Wear OS services rather than letting each call fail: a failed call
 * also makes Google's library post its own notification ("Minhad won't work without Google Play services"), again and
 * again, on a phone whose owner can do nothing about it. On a phone with Play services nothing changes.
 */
object PlayServices {
    /** Replaced in tests. */
    @Volatile internal var probe: (Context) -> Boolean = { c ->
        runCatching { GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS }.getOrDefault(false)
    }

    @Volatile private var answer: Boolean? = null
    @Volatile private var answeredAt = 0L

    /** The answer is kept for a minute (it asks the package manager): Play services can be installed or updated meanwhile. */
    fun available(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        answer?.let { if (now - answeredAt < 60_000L) return it }
        return probe(context.applicationContext ?: context).also { answer = it; answeredAt = now }
    }

    /** For tests: forget the kept answer. */
    internal fun forget() { answer = null }
}
