package com.noor.wear.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.noor.alerts.AlertLog
import com.noor.alerts.AlertScheduler
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.WatchAlertStyle
import com.noor.prayer.Places
import com.noor.prayer.SetupPlace
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.geo.todayIn
import com.noor.wear.NoorWearApp
import com.noor.wear.facepush.FacePush
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only. Used by tools/devicetest/watch_face.sh on a Wear OS 6 emulator:
 * - WATCH_CITY: the watch set up on its own with a city (id, e.g. dxb), as a user does on the watch; optionally its
 *   language (`--es lang ur`) and 12-hour times (`--ez h12 true`).
 * - FACE: the Noor face chosen ([face] id), exactly as when the phone's editor sends one (FacePush.choose).
 * - FACE_STATE: logs the face's state (tag NoorWatchTest).
 * - ALERTS: the watch's own prayer alerts, as the user sets them on the watch: on (`--ez on false` turns them off), the
 *   style (`--es style ADHAN_SHORT|CHIME|NOTIFICATION`), and which prayers (`--es prayers FAJR,DHUHR,...`; the five by
 *   default). For tools/devicetest/wear_alerts_audit.sh.
 * - PHONE_FULL: the same place with the settings a phone sends for "Watch" and the whole Adhan for the five prayers (after
 *   WATCH_CITY; the script puts the recordings where a phone's would be). WATCH_CITY goes back to the watch's own.
 * - TIMES: the watch's prayer times from Minhad's own engine (today and `--ei days` more, 1 by default) and what is
 *   armed (TIMES zone=... next=<P>@<epoch ms> armed=<n>), for the same script to check against dumpsys alarm.
 * - DUMP: the alerts' history on the watch (RECORD lines, as the phone's hook logs them).
 */
class WatchTestHook : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NoorWearApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    "com.noor.smartwatch.debug.WATCH_CITY" -> {
                        val c = Places.byId(intent.getStringExtra("city") ?: "dxb") ?: Places.ALL.first()
                        app.config.saveSetup(LocalSetup(place = SetupPlace(c.point, c.zoneId, c.nameEn, c.nameAr, c.countryCode, c.region, fromGps = false),
                            language = intent.getStringExtra("lang").orEmpty(), use24h = false.takeIf { intent.getBooleanExtra("h12", false) }))
                        Log.i(TAG, "WATCH_CITY done ${c.id}")
                    }
                    "com.noor.smartwatch.debug.FACE" -> {
                        val st = FacePush(context).choose(intent.getStringExtra("face") ?: "horizon_gold")
                        Log.i(TAG, "FACE done $st")
                    }
                    "com.noor.smartwatch.debug.FACE_STATE" -> Log.i(TAG, "FACE_STATE ${FacePush(context).state()}")
                    "com.noor.smartwatch.debug.ALERTS" -> {
                        val style = WatchAlertStyle.valueOf(intent.getStringExtra("style") ?: WatchAlertStyle.ADHAN_SHORT.name)
                        val prayers = intent.getStringExtra("prayers")?.split(',')?.filter { it.isNotBlank() }?.map { Prayer.valueOf(it.trim()) }?.toSet()
                            ?: Prayer.entries.filter { it.isPrayer }.toSet()
                        app.config.updateSetup { it.copy(alertsOn = intent.getBooleanExtra("on", true), alertStyle = style, alertPrayers = prayers) }
                        Log.i(TAG, "ALERTS done on=${intent.getBooleanExtra("on", true)} style=$style prayers=${prayers.joinToString(",")}")
                    }
                    "com.noor.smartwatch.debug.PHONE_FULL" -> {
                        val c = app.config.current() ?: error("no place chosen")
                        app.config.save(c.copy(alerts = AlertSettings(enabled = true, device = AlertDevice.WATCH), updatedAtEpochMs = System.currentTimeMillis()).encode())
                        app.config.useWatchSettings(false)
                        Log.i(TAG, "PHONE_FULL done")
                    }
                    "com.noor.smartwatch.debug.TIMES" -> {
                        val c = app.alertConfig() ?: error("no place chosen")
                        val today = todayIn(c.zone)
                        val st = AlertScheduler.lastStatus
                        Log.i(TAG, "TIMES zone=${c.zoneId} watchZone=${java.time.ZoneId.systemDefault().id} now=${System.currentTimeMillis()} " +
                            "exact=${AlertScheduler.canScheduleExact(app)} next=${st?.next?.prayer}@${st?.next?.at?.toEpochMilli()} armed=${st?.count}")
                        for (i in 0..intent.getIntExtra("days", 1)) {
                            val d = today.plusDays(i.toLong())
                            Log.i(TAG, "TIMES day=$d " + Prayer.entries.joinToString(" ") { p -> "${p.name}=${c.day(d).instant(p)?.toEpochMilli()}" })
                        }
                        Log.i(TAG, "TIMES done")
                    }
                    "com.noor.smartwatch.debug.DUMP" -> AlertLog.all(app).forEach { r ->
                        Log.i(TAG, "RECORD prayer=${r.prayer} alarm=${r.alarm} due=${r.dueAtMs} test=${r.test} outcome=${r.outcome} playedMs=${r.playedMs} " +
                            "delayMs=${r.delayMs} exact=${r.exactAlarms} vol=${r.alarmVolumePercent} ringer=${r.ringerMode} detail=${r.detail}")
                    }.also { Log.i(TAG, "DUMP done") }
                }
            } catch (e: Exception) {
                Log.e(TAG, "hook failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object { private const val TAG = "NoorWatchTest" }
}
