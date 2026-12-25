package com.noor.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import com.noor.alerts.AlertLog
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.app.data.LocationMode
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only. Used by tools/devicetest/alert_e2e.sh on emulators and phones:
 *
 * - SETUP: Dubai as a chosen city, alerts on this phone, the Adhan for [prayer] limited to [max] seconds, optionally the
 *   ringer on vibrate, then a real test alarm in [seconds] through the normal path (alarm → receiver → player service).
 *   With `scheduled`, no test alarm: every prayer's Adhan is on (limited to [max] seconds) and the real prayer alarms
 *   are armed; the next one is logged (NEXT at=<epoch ms>) so the test can move the clock to just before it and let
 *   the actual scheduled path fire, exactly as at a prayer time.
 * - ALARM_RING (0.37): one of the user's alarms rung through the alarm editor's "Try it" path in [seconds] (not saved):
 *   [minutes] before [prayer] (or `after`), Snooze [snooze] minutes, an optional [label]; for the ringing screen's pictures.
 * - DUMP: writes the alert history to logcat (tag NoorE2E), one line per alert.
 * - CITY: a chosen city by id (e.g. dxb, ist), onboarding done; used by tools/devicetest/home_sky.sh.
 * - SKY: the home scenery and the sky's quality by name (Scenery, SkyGraphics); used by tools/devicetest/real_sky.sh.
 * - LANG: Noor's own language (en, ar, or the system's) and digits (western, arabic), whatever the phone's; for
 *   tools/devicetest/phone_098.sh (Noor in English on a phone set to Arabic).
 * - SYSTEM_LOCALE: the phone's language (e.g. ar-SA), without a restart.
 * - WIFI_INSTALL (0.35): installs files/test.apk (put there with `run-as`) over Wi-Fi through this device's own Wireless
 *   debugging, as "Install on watch" does on a watch: `pair` (ip:port) and `code` from "Pair device with pairing code",
 *   `connect` (ip:port) from the Wireless debugging page. Logs WIFI_INSTALL done ok=<true|false> why=<failure> detail=...
 *   (tools/devicetest/watch_wifi_install.sh).
 * - ALARM (0.37): one of the user's alarms (id [id], 1 by default) set to ring [in] minutes from now (to the minute; as
 *   so many minutes before the first of the five prayers at least a minute after that), named [label]; or, with
 *   [prayer] and [minutes] (and [after]), as given. Re-arms and logs ALARM done id=<id> ring=<epoch ms> notice=<epoch ms>
 *   (its notice 30 minutes before: UpcomingAlarms). ALARM_STATE logs each alarm's skip and next ring. For the alarms'
 *   notice on an emulator (docs/ALERTS.md, "An alarm's notice before it rings").
 * - STATUS: turns the persistent prayer notification on and logs the moments its countdown changes next
 *   (STATUS done next=<epoch ms> prayer=<P> since=<epoch ms or -1>), for tools/devicetest/phone_097.sh.
 * - TIMES: the place's prayer times from Minhad's own engine (today and `--ei days` more, 1 by default) and what is
 *   armed (TIMES zone=... next=<P>@<epoch ms> armed=<n>), for tools/devicetest/alerts_audit.sh to check against
 *   dumpsys alarm.
 */
class TestHookReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as NoorApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    "com.noor.smartwatch.debug.SETUP" -> setup(app, intent)
                    "com.noor.smartwatch.debug.MEASURE" -> measure(app)
                    "com.noor.smartwatch.debug.SLOW" -> {
                        // (24 December 2026) The scene's picture (--ei picture ms) and each widget update (--ei widget ms)
                        // made slower, in this process, for the held-broadcast proofs; 0 (or left out): as always.
                        com.noor.app.util.SlowForTest.pictureMs = intent.getIntExtra("picture", 0).toLong()
                        com.noor.app.util.SlowForTest.widgetMs = intent.getIntExtra("widget", 0).toLong()
                        com.noor.app.util.SlowForTest.ringDuringS = intent.getIntExtra("ringDuring", 0)
                        Log.i(TAG, "SLOW done picture=${com.noor.app.util.SlowForTest.pictureMs} widget=${com.noor.app.util.SlowForTest.widgetMs}")
                    }
                    "com.noor.smartwatch.debug.RING_SKY" -> {
                        // (0.37) The ringing screen's sky at another hour of today (--es at HH:mm, the phone's zone), to
                        // see each prayer's scene at any time; --es at now: the real sky again.
                        val at = intent.getStringExtra("at") ?: "now"
                        com.noor.app.adhan.RingDebug.skyAtMs = if (at == "now") 0L else java.time.LocalDate.now().atTime(java.time.LocalTime.parse(at))
                            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        // (Previews: --ez bare true, the scene alone, no words or buttons; --ei seed N, another day's weather.)
                        com.noor.app.adhan.RingDebug.bare = intent.getBooleanExtra("bare", false)
                        com.noor.app.adhan.RingDebug.seedOffset = intent.getIntExtra("seed", 0).toLong()
                        // (--ei late N: the scene whole N ms late, as on a slow phone, to see it come in over a screen shown first.)
                        com.noor.app.adhan.RingDebug.lateSkyMs = intent.getIntExtra("late", 0).toLong()
                        Log.i(TAG, "RING_SKY done at=$at bare=${com.noor.app.adhan.RingDebug.bare} seed=${com.noor.app.adhan.RingDebug.seedOffset} late=${com.noor.app.adhan.RingDebug.lateSkyMs}")
                    }
                    "com.noor.smartwatch.debug.RING_PICTURE" -> {
                        // (16 December 2026) The ringing screen's scene drawn now, as it is a few minutes before a ring, for
                        // the moment --es at HH:mm (today, the phone's zone; or RING_SKY's moment), a ring of --es kind
                        // (ALARM or a prayer's name, FAJR by default). Logs RING_PICTURE done <what was done>.
                        val at = intent.getStringExtra("at")?.let { java.time.LocalDate.now().atTime(java.time.LocalTime.parse(it)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
                            ?: com.noor.app.adhan.RingDebug.skyAtMs.takeIf { it > 0 } ?: (System.currentTimeMillis() + 60_000L)
                        // (23 December 2026: --ez layoutFails true, the layout ahead fails on purpose, for this drawing only.)
                        // (24 December 2026: --ez layoutCrashes true, the hidden screen throws as it is composed, the app ends;
                        // --ez layoutHolds true, the layout does not settle, so a ring can start while it is made.)
                        com.noor.app.adhan.RingLayoutProbe.failForTest = intent.getBooleanExtra("layoutFails", false)
                        com.noor.app.adhan.RingLayoutProbe.crashForTest = intent.getBooleanExtra("layoutCrashes", false)
                        com.noor.app.adhan.RingLayoutProbe.holdForTest = intent.getBooleanExtra("layoutHolds", false)
                        // (--ez detached true: the hook's own broadcast is let go at once and the drawing goes on without it,
                        // as from a change of settings; a broadcast held open holds the app's next broadcasts, the Adhan's too.)
                        if (intent.getBooleanExtra("detached", false)) {
                            val kind = intent.getStringExtra("kind") ?: "FAJR"
                            CoroutineScope(Dispatchers.Default).launch {
                                val r = try { runCatching { com.noor.app.adhan.RingPicture.render(app, at, kind) }.getOrElse { "failed: $it" } }
                                    finally { com.noor.app.adhan.RingLayoutProbe.holdForTest = false }
                                Log.i(TAG, "RING_PICTURE done $r")
                            }
                            return@launch
                        }
                        val r = try { runCatching { com.noor.app.adhan.RingPicture.render(app, at, intent.getStringExtra("kind") ?: "FAJR") }.getOrElse { "failed: $it" } }
                            finally {
                                com.noor.app.adhan.RingLayoutProbe.failForTest = false; com.noor.app.adhan.RingLayoutProbe.crashForTest = false
                                com.noor.app.adhan.RingLayoutProbe.holdForTest = false
                            }
                        Log.i(TAG, "RING_PICTURE done $r")
                    }
                    "com.noor.smartwatch.debug.HOME_CLOCK" -> {
                        // (16 December 2026) The home screen's moment (HomeClock): --es at HH:mm[:ss] (today, in the zone of
                        // --es zone, Asia/Dubai by default) or --el atMs <epoch ms>, going on at --ef speed (1: real time);
                        // --es at now: the real moment again. For recordings of the Sun at sunrise and sunset.
                        val at = intent.getStringExtra("at")
                        val zone = java.time.ZoneId.of(intent.getStringExtra("zone") ?: "Asia/Dubai")
                        val ms = intent.getLongExtra("atMs", 0L).takeIf { it > 0 }
                            ?: at?.takeIf { it != "now" }?.let { java.time.LocalDate.now(zone).atTime(java.time.LocalTime.parse(it)).atZone(zone).toInstant().toEpochMilli() }
                        if (ms == null) com.noor.app.ui.today.HomeClock.clear() else com.noor.app.ui.today.HomeClock.at(ms, intent.getFloatExtra("speed", 1f).toDouble())
                        Log.i(TAG, "HOME_CLOCK done at=${ms ?: "now"} speed=${com.noor.app.ui.today.HomeClock.speed}")
                    }
                    "com.noor.smartwatch.debug.CITY" -> {
                        app.container.settings.setOnboardingDone()
                        app.container.settings.setManualCity(intent.getStringExtra("city") ?: "dxb")
                        // The emulator's software GPU is slow: keep the GPU sky at full quality so it is what gets photographed.
                        app.getSharedPreferences("noor_ui", 0).edit().putBoolean("sky_quality_locked", true).putInt("sky_quality", 0).commit()
                        Log.i(TAG, "CITY done ${intent.getStringExtra("city")}")
                    }
                    "com.noor.smartwatch.debug.WIDGET_OPTIONS" -> {
                        // (0.23) A widget's own options, for the widget host (tools/devicetest/widgets.sh ON_BOUND):
                        // --ei id <appWidgetId> --es options "'bg=GLASS;op=78;ac=TEAL;ts=LARGE;sec=false;cd=true;sh=true;pl=true;hi=true;ju=true;tap=QIBLA'"
                        // (any subset; WidgetOptions.encode's keys), then every widget is rebuilt. (0.32) Quoted twice, as here:
                        // `adb shell am broadcast` passes the line through the device's shell, which ends the command at the
                        // first unquoted `;` (nothing is saved). tools/widgethost/options.sh does this.
                        val id = intent.getIntExtra("id", -1)
                        val kind = runCatching { android.appwidget.AppWidgetManager.getInstance(app).getAppWidgetInfo(id)?.provider?.className }.getOrNull()
                            ?.let { com.noor.app.widget.WidgetKind.ofClassName(it) }
                        if (id >= 0 && kind != null) {
                            val o = com.noor.app.widget.WidgetOptions.decode(intent.getStringExtra("options"), kind.defaults)
                            com.noor.app.widget.WidgetOptionsStore.save(app, id, o)
                            com.noor.app.widget.Widgets.refresh(app)
                            Log.i(TAG, "WIDGET_OPTIONS done id=$id ${kind.name} ${o.encode()}")
                        } else Log.w(TAG, "WIDGET_OPTIONS: no widget $id")
                    }
                    "com.noor.smartwatch.debug.SKY" -> {
                        // The real sky (0.10): a scenery and a quality by name, for tools/devicetest/real_sky.sh.
                        val repo = app.container.settings
                        intent.getStringExtra("scenery")?.let { n -> com.noor.app.data.Scenery.entries.firstOrNull { it.name == n }?.let { repo.setScenery(it) } }
                        intent.getStringExtra("graphics")?.let { n -> com.noor.app.data.SkyGraphics.entries.firstOrNull { it.name == n }?.let { repo.setSkyGraphics(it) } }
                        // (22 December 2026) --es hint again: the drag hint shown once more, for its stills.
                        if (intent.getStringExtra("hint") == "again") repo.setScrubHintDone(false)
                        intent.getStringExtra("tier")?.let { n -> com.noor.app.sky.RealSky.debugTier = com.noor.app.sky.RealSky.Tier.entries.firstOrNull { it.name == n } }
                        Log.i(TAG, "SKY done ${intent.getStringExtra("scenery")} ${intent.getStringExtra("graphics")} tier=${com.noor.app.sky.RealSky.debugTier}")
                    }
                    "com.noor.smartwatch.debug.ALARM" -> {
                        val c = app.container.alertConfig() ?: error("no place chosen")
                        val id = intent.getIntExtra("id", 1)
                        val label = intent.getStringExtra("label") ?: ""
                        val alarm0 = if (intent.hasExtra("prayer")) com.noor.prayer.alerts.PrayerAlarm(id, Prayer.valueOf(intent.getStringExtra("prayer")!!),
                            intent.getIntExtra("minutes", 30), intent.getBooleanExtra("after", false), label = label)
                        else {
                            val target = java.time.Instant.now().plusSeconds(intent.getIntExtra("in", 31) * 60L).truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                            val p = c.events(target, 3).first { it.prayer != Prayer.SHURUQ && !it.at.isBefore(target.plusSeconds(60)) }
                            com.noor.prayer.alerts.PrayerAlarm(id, p.prayer, java.time.Duration.between(target, p.at).toMinutes().toInt(), after = false, label = label)
                        }
                        // (15 December 2026: "snooze" minutes, 1 to 60, and "repeat", 3, 5 or 0 for Forever.)
                        val alarm = alarm0.copy(snoozeMinutes = intent.getIntExtra("snooze", com.noor.prayer.alerts.PrayerAlarm.DEFAULT_SNOOZE),
                                snoozeRepeat = intent.getIntExtra("repeat", com.noor.prayer.alerts.PrayerAlarm.DEFAULT_REPEAT)).normalized()
                        app.container.settings.updateAlerts { it.withAlarm(alarm) }
                        AlertScheduler.reschedule(app)
                        val ring = com.noor.prayer.alerts.AlarmPlanner.next(c.copy(alerts = c.alerts?.withAlarm(alarm)), alarm, java.time.Instant.now())
                        Log.i(TAG, "ALARM done id=$id ${alarm.prayer} ${alarm.minutes} after=${alarm.after} ring=${ring?.at?.toEpochMilli()} " +
                            "notice=${ring?.at?.minus(com.noor.prayer.alerts.AlarmPlanner.leadOf(c.alerts))?.toEpochMilli()} (${ring?.at})")
                    }
                    "com.noor.smartwatch.debug.ALARM_STATE" -> {
                        val c = app.container.alertConfig()
                        for (a in c?.alerts?.alarms.orEmpty()) Log.i(TAG, "ALARM_STATE id=${a.id} on=${a.enabled} skip=${a.skipDate} snooze=${a.snoozeMinutes}x${a.snoozeRepeat} " +
                            "next=${com.noor.prayer.alerts.AlarmPlanner.next(c!!, a, java.time.Instant.now())?.at}")
                        Log.i(TAG, "ALARM_STATE snoozed=${AlertScheduler.snoozed(app).value}")
                        Log.i(TAG, "ALARM_STATE done")
                    }
                    "com.noor.smartwatch.debug.TIMES" -> {
                        // (16 December 2026, the alerts' audit) The place's prayer times for today and the next [days] days
                        // (epoch ms), the place's zone and the phone's, and what the scheduler armed last: what
                        // tools/devicetest/alerts_audit.sh compares Android's armed alarms (dumpsys alarm) with.
                        val c = app.container.alertConfig() ?: error("no place chosen")
                        val today = java.time.LocalDate.now(c.zone)
                        Log.i(TAG, "TIMES zone=${c.zoneId} phoneZone=${java.time.ZoneId.systemDefault().id} now=${System.currentTimeMillis()} " +
                            "exact=${AlertScheduler.canScheduleExact(app)} next=${AlertScheduler.lastStatus?.next?.prayer}@${AlertScheduler.lastStatus?.next?.at?.toEpochMilli()} " +
                            "armed=${AlertScheduler.lastStatus?.count}")
                        for (i in 0..intent.getIntExtra("days", 1)) {
                            val d = today.plusDays(i.toLong())
                            Log.i(TAG, "TIMES day=$d " + Prayer.entries.joinToString(" ") { p -> "${p.name}=${c.day(d).instant(p)?.toEpochMilli()}" })
                        }
                        Log.i(TAG, "TIMES done")
                    }
                    "com.noor.smartwatch.debug.STATUS" -> {
                        app.container.settings.setStatusNotification(true)
                        com.noor.app.notify.StatusNotification.refresh(app)
                        val cfg = app.container.alertConfig()
                        val st = cfg?.state(java.time.Instant.now())
                        Log.i(TAG, "STATUS done next=${st?.next?.at?.toEpochMilli()} prayer=${st?.next?.prayer}")
                    }
                    "com.noor.smartwatch.debug.LANG" -> {
                        val repo = app.container.settings
                        // (23 December 2026: any of the eleven, by its tag; anything else, the phone's own.)
                        val chosen = com.noor.app.data.Language.entries.firstOrNull { it.tag.isNotEmpty() && it.tag == intent.getStringExtra("lang") } ?: com.noor.app.data.Language.SYSTEM
                        repo.setLanguage(chosen)
                        repo.setNumerals(if (intent.getStringExtra("numerals") == "arabic") com.noor.app.data.Numerals.ARABIC_INDIC else com.noor.app.data.Numerals.WESTERN)
                        // As Settings does it: the app's own language for its screens (per-app language).
                        val tags = chosen.tag
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            // (Android 13+: straight to the system. AppCompat finds the system's LocaleManager through an
                            // open activity, and from this receiver, with none open, its call did nothing.)
                            if (android.os.Build.VERSION.SDK_INT >= 33) app.getSystemService(android.app.LocaleManager::class.java)
                                ?.applicationLocales = android.os.LocaleList.forLanguageTags(tags)
                            else androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(tags))
                        }
                        com.noor.app.notify.StatusNotification.refresh(app)
                        Log.i(TAG, "LANG done ${intent.getStringExtra("lang")} ${intent.getStringExtra("numerals")}")
                    }
                    "com.noor.smartwatch.debug.SYSTEM_LOCALE" -> {
                        // The phone's own language, as Settings changes it (no restart): needs CHANGE_CONFIGURATION
                        // (granted by adb) and the emulator's hidden-API policy relaxed (also by adb).
                        val tag = intent.getStringExtra("locale") ?: "en-US"
                        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!!
                        val cfg = am.javaClass.getMethod("getConfiguration").invoke(am) as android.content.res.Configuration
                        cfg.setLocales(android.os.LocaleList.forLanguageTags(tag))
                        // Not persisted (that needs WRITE_SETTINGS): the running system, SystemUI included, takes it at once.
                        runCatching { am.javaClass.getMethod("updatePersistentConfiguration", android.content.res.Configuration::class.java).invoke(am, cfg) }
                            .recoverCatching { am.javaClass.getMethod("updateConfiguration", android.content.res.Configuration::class.java).invoke(am, cfg) }
                            .getOrThrow()
                        Log.i(TAG, "SYSTEM_LOCALE done $tag")
                    }
                    "com.noor.smartwatch.debug.WIFI_INSTALL" -> {
                        val apk = java.io.File(app.filesDir, "test.apk")
                        val pair = intent.getStringExtra("pair")?.let(com.noor.app.watchinstall.HostPort::parse)
                        val connect = intent.getStringExtra("connect")?.let(com.noor.app.watchinstall.HostPort::parse)
                        val result = runCatching {
                            com.noor.app.watchinstall.WifiInstaller(app).install({ apk.inputStream() }, apk.length(), pair, intent.getStringExtra("code"),
                                connectAt = { connect }, step = { Log.i(TAG, "WIFI_INSTALL step $it") })
                        }
                        val e = result.exceptionOrNull()
                        Log.i(TAG, "WIFI_INSTALL done ok=${result.isSuccess} why=${(e as? com.noor.app.watchinstall.WifiInstaller.Failed)?.why} " +
                            "detail=${(e as? com.noor.app.watchinstall.WifiInstaller.Failed)?.detail ?: e?.toString()}")
                    }
                    // (0.37) One of the user's alarms, tried as the alarm editor's "Try it" does (the same receiver, player and
                    // ringing screen), without saving it: [minutes] before (or with `after`, after) [prayer], Snooze [snooze].
                    // (Named apart from ALARM above, which saves an alarm in the settings: under one name the first
                    // branch took both, and this one never rang.)
                    "com.noor.smartwatch.debug.ALARM_RING" -> {
                        val alarm = com.noor.prayer.alerts.PrayerAlarm(com.noor.prayer.alerts.PrayerAlarm.MAX,
                            intent.getStringExtra("prayer")?.let { n -> Prayer.entries.firstOrNull { it.name == n } } ?: Prayer.FAJR,
                            intent.getIntExtra("minutes", 25), intent.getBooleanExtra("after", false),
                            label = intent.getStringExtra("label").orEmpty(), snoozeMinutes = intent.getIntExtra("snooze", 10))
                        val ok = AlertScheduler.tryAlarm(app, alarm, intent.getIntExtra("seconds", 5))
                        Log.i(TAG, "ALARM done ok=$ok exact=${AlertScheduler.canScheduleExact(app)}")
                    }
                    "com.noor.smartwatch.debug.DUMP" -> AlertLog.all(app).forEach { r ->
                        Log.i(TAG, "RECORD prayer=${r.prayer} alarm=${r.alarm} due=${r.dueAtMs} test=${r.test} outcome=${r.outcome} playedMs=${r.playedMs} closedMs=${r.closedMs} " +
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

    private suspend fun measure(app: NoorApplication) {
        val base = app.container.settings.current(); val tables = app.container.timetables
        val main = Dispatchers.Main
        val vm = kotlinx.coroutines.withContext(main) { com.noor.app.ui.adhan.AdhanViewModel(app) }
        val north = com.noor.app.data.KnownLocation(com.noor.prayer.GeoPoint(69.6492, 18.9553, 10.0), "Europe/Oslo", "Tromso", "NO", null, 0L)
        suspend fun time(what: String, times: Int, f: () -> Any?) = kotlinx.coroutines.withContext(main) {
            val cpu = LongArray(times); val wall = LongArray(times); var none = false
            for (i in 0 until times) { val c = android.os.Debug.threadCpuTimeNanos(); val w = System.nanoTime(); none = f() == null; wall[i] = System.nanoTime() - w; cpu[i] = android.os.Debug.threadCpuTimeNanos() - c }
            Log.i(TAG, "MEASURE $what: processor " + cpu.joinToString(" ") { "%.2f".format(it / 1e6) } + " ms; clock " + wall.joinToString(" ") { "%.2f".format(it / 1e6) } + " ms" + if (none) " (no answer)" else "")
        }
        for ((name, place) in listOf("Dubai" to base, "Tromso" to base.copy(manualPlace = north))) for (n in listOf(0, 10)) {
            val s = place.copy(alerts = place.alerts.copy(alarms = (1..n).map { com.noor.prayer.alerts.PrayerAlarm(it, Prayer.entries[it % 6], 5 + it, it % 2 == 0) }))
            val what = "$name, $n alarms"
            time("$what, room", 5) { vm.roomFor(s) }
            val c = android.os.SystemClock.elapsedRealtime(); com.noor.app.data.DailyConfig.get(s, tables); Log.i(TAG, "MEASURE $what, the weeks ahead (not on the main thread): ${android.os.SystemClock.elapsedRealtime() - c} ms")
            time("$what, next", 5) { vm.nextIfReady(s) }
            time("$what, rings", 5) { vm.ringsIfReady(s) }
            val touched = s.copy(alerts = s.alerts.copy(gradualSeconds = s.alerts.gradualSeconds + 7))
            time("$what, a switch touched: next", 5) { vm.nextIfReady(touched) }
            time("$what, a switch touched: rings", 5) { vm.ringsIfReady(touched) }
        }
        Log.i(TAG, "MEASURE done")
    }

    private suspend fun setup(app: NoorApplication, intent: Intent) {
        val repo = app.container.settings
        val prayer = intent.getStringExtra("prayer")?.let { n -> Prayer.entries.firstOrNull { it.name == n } } ?: Prayer.DHUHR
        val max = intent.getIntExtra("max", 30)
        val seconds = intent.getIntExtra("seconds", 40)
        val scheduled = intent.getBooleanExtra("scheduled", false)
        // (25 December 2026) --es mode CUSTOM with --es sound custom.<id>: one of the user's own recordings.
        val mode = intent.getStringExtra("mode")?.let { n -> AlertMode.entries.firstOrNull { it.name == n } } ?: AlertMode.ADHAN
        repo.setOnboardingDone()
        repo.setManualCity("dxb")
        repo.setLocationMode(LocationMode.MANUAL)
        repo.updateAlerts { a ->
            a.copy(enabled = true, device = AlertDevice.PHONE).fullVolumeFromStart().let { s ->
                val which = if (scheduled) Prayer.entries.filter { it != Prayer.SHURUQ } else listOf(prayer)
                which.fold(s) { acc, p -> acc.with(p, acc.alert(p).copy(enabled = true, mode = mode, maxSeconds = max, volumePercent = 100).let { x -> intent.getStringExtra("sound")?.let { x.copy(soundId = it) } ?: x }) }
            }
        }
        if (scheduled) {
            app.getSystemService(AudioManager::class.java).ringerMode =
                if (intent.getBooleanExtra("vibrate", false)) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            AlertLog.clear(app)
            val status = AlertScheduler.reschedule(app)
            val next = status.next
            Log.i(TAG, "SETUP done scheduled=true exact=${status.exact} armed=${status.count} " +
                "NEXT at=${next?.at?.toEpochMilli()} prayer=${next?.prayer}")
            return
        }
        app.getSystemService(AudioManager::class.java).ringerMode =
            if (intent.getBooleanExtra("vibrate", false)) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
        AlertLog.clear(app)
        val ok = AlertScheduler.scheduleTest(app, prayer, seconds)
        Log.i(TAG, "SETUP done prayer=$prayer seconds=$seconds max=$max exact=${AlertScheduler.canScheduleExact(app)} scheduled=$ok " +
            "ringer=${app.getSystemService(AudioManager::class.java).ringerMode}")
    }

    private companion object { const val TAG = "NoorE2E" }
}
