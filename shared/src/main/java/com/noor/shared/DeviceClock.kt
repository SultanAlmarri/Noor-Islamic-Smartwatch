package com.noor.shared

import com.noor.prayer.geo.ZoneLaw

/**
 * (26 December 2026) Tells the engine how old this phone's or watch's own time-zone data is: where it is older than the law a place
 * keeps, the place's clock goes by Minhad's ([ZoneLaw]). (java.time takes its zones on Android from the same data, ICU's, and Android
 * says which release it is; Google's updates renew it on most phones from Android 10 on.)
 */
object DeviceClock {
    /** (Both apps' `Application.onCreate`, before anything asks for an hour. The release is read when a clock is first asked for.) */
    fun install() { ZoneLaw.device = ZoneLaw.Device { android.icu.util.TimeZone.getTZDataVersion() } }
}
