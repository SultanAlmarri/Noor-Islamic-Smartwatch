package com.noor.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noor.alerts.AlertScheduler
import java.util.concurrent.TimeUnit

/**
 * (0.35 bug hunt) The alarms' safety net: twice a day, every alarm is armed again. When "Alarms & reminders" is turned
 * off for Minhad in Android's settings, Android closes the app and removes all its exact alarms (every prayer's, every
 * alarm's and snooze's), and says nothing to the app: the broadcast it sends is only for the permission being given.
 * Until 0.34 nothing was armed again until the app next started (opened, a widget's update, a restart), and the phone
 * was silent meanwhile. Android's jobs are not removed with the alarms, so this one arms them again (as the inexact
 * alarms Android then allows, with the backup Adhan and the alarms' backup). Arming is idempotent: on a phone where
 * nothing was removed it changes nothing.
 */
class AlertsSafetyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { AlertScheduler.reschedule(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "noor-alerts-safety-net"

        fun ensure(context: Context) {
            val req = PeriodicWorkRequestBuilder<AlertsSafetyWorker>(12, TimeUnit.HOURS, 3, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
