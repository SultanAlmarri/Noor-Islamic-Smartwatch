package com.noor.app.ui.qibla

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ResolvedPlace
import com.noor.shared.compass.CompassReading
import com.noor.shared.compass.CompassSensor
import com.noor.prayer.qibla.Qibla
import com.noor.prayer.qibla.QiblaResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

data class QiblaPlace(val settings: AppSettings, val place: ResolvedPlace?, val qibla: QiblaResult?)

class QiblaViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    val sensor = CompassSensor(app, steady = true)

    val place: Flow<QiblaPlace> = container.settings.settings.map { s ->
        val p = PrayerProvider.place(s)
        QiblaPlace(s, p, p?.let { Qibla.from(it.point) })
    }

    /** Sensor readings; collected only while the screen is visible, which is when the sensors are registered. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val readings: Flow<CompassReading?> = container.settings.settings
        .map { PrayerProvider.place(it)?.point }
        // (0.35 bug hunt) Not for a new fix in the same place: each automatic refresh gives a point a few metres off the
        // last, and the compass was started again (the needle settling anew). The point only sets the magnetic
        // declination, which does not change measurably within [SAME_PLACE_KM].
        .distinctUntilChanged { a, b -> samePlace(a, b) }
        .flatMapLatest { point -> if (point == null) emptyFlow() else sensor.readings(point) }
}

/** How far the place may move before the compass is started again for it. */
internal const val SAME_PLACE_KM = 5.0

/** Whether the compass may go on as it is from [a] to [b]: both none, or both within [SAME_PLACE_KM]. */
internal fun samePlace(a: com.noor.prayer.GeoPoint?, b: com.noor.prayer.GeoPoint?): Boolean =
    if (a == null || b == null) a == b else com.noor.prayer.geo.Gazetteer.distanceKm(a, b) < SAME_PLACE_KM
