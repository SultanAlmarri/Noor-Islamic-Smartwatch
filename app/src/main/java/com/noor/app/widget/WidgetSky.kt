package com.noor.app.widget

import com.noor.app.data.AppSettings
import com.noor.app.data.ResolvedPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.dayIn
import java.time.Instant

/** The user's place and its day at [now], for a widget. */
internal class WidgetScene(val settings: AppSettings, val place: ResolvedPlace, val config: WatchConfig, val now: Instant) {
    val zone = place.zone
    val today = now.dayIn(zone)!!
    val day = config.day(today)
    val state = config.state(now)
}
