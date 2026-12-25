package com.noor.wear

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.google.common.util.concurrent.ListenableFuture
import com.noor.alerts.AlertScheduler
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.wear.complication.NextPrayerComplicationService
import com.noor.wear.data.PlayServices
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.time.ZoneId
import java.util.TimeZone

/**
 * (25 December 2026) A settings file damaged on the watch's disk does not stop the watch: its settings are taken from the copy
 * kept with the Adhan's alarms (and asked of the phone again). Until 0.37 nothing took the damaged file away: the app closed
 * at every start, and the tile and the complications had nothing to show, until its data was cleared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class DamagedSettingsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val am get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val zoneBefore: TimeZone = TimeZone.getDefault()
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    private fun forget(holder: String, field: String) {
        val delegate = Class.forName(holder).getDeclaredField(field).apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
    }

    private fun damage(name: String) = app.preferencesDataStoreFile(name).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(300) { -1 }) }

    @Before fun start() {
        PlayServices.forget()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
        forget("com.noor.wear.data.ConfigRepositoryKt", "store${'$'}delegate")
        forget("com.noor.wear.data.TasbihRepositoryKt", "tasbihStore${'$'}delegate")
        forget("com.noor.wear.ui.WearViewModelKt", "wearPrefs${'$'}delegate")
        damage("noor_watch"); damage("noor_tasbih"); damage("noor_watch_ui")
    }

    @After fun end() { TimeZone.setDefault(zoneBefore); PlayServices.forget() }

    /** The watch was set up and its alarms armed: their copy of the settings is there. */
    private fun wasSetUp(): WatchConfig {
        val c = LocalSetup(dubai, alertsOn = true).toConfig(System.currentTimeMillis(), ZoneId.of("Asia/Dubai"), false) { app.timetables.get(it) }!!
        val store = Class.forName("com.noor.alerts.AlertStore")
        store.getMethod("saveSnapshot", Context::class.java, WatchConfig::class.java).invoke(store.getField("INSTANCE").get(null), app, c)
        assertNotNull(AlertScheduler.lockedConfig(app))
        return c
    }

    private fun waitFor(seconds: Int, what: () -> Boolean): Boolean {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (System.nanoTime() < until) { shadowOf(Looper.getMainLooper()).idle(); if (what()) return true; Thread.sleep(30) }
        return what()
    }

    private fun words(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    @Test fun theSettingsAreTakenFromTheAlarmsCopy() {
        val c = wasSetUp()
        val now = runBlocking { app.config.current() }
        assertEquals(c.placeEn, now?.placeEn); assertEquals(c.alerts, now?.alerts); assertEquals(c.profileId, now?.profileId)
        assertEquals("the settings are written again, whole", now?.encode(), runBlocking { app.config.current() }?.encode())
    }

    @Test fun theAlarmsStay() {
        wasSetUp()
        assertEquals(5, runBlocking { AlertScheduler.reschedule(app) }.count)
        runBlocking { app.config.current() }
        assertEquals("and once the file is replaced", 5, runBlocking { AlertScheduler.reschedule(app) }.count)
        assertNotNull(AlertScheduler.lockedConfig(app))
    }

    @Test fun theAppOpens() {
        wasSetUp()
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
            assertTrue("Home, of Dubai: ${words()}", waitFor(15) { rule.waitForIdle(); words().any { "Dubai" in it } })
        }
    }

    @Test fun theComplicationAndTheTileAnswer() {
        wasSetUp()
        val complication = Robolectric.buildService(NextPrayerComplicationService::class.java).create().get()
        assertNotNull(runBlocking { complication.onComplicationRequest(ComplicationRequest(7, ComplicationType.SHORT_TEXT, false)) })
        val tile = Robolectric.buildService(PrayerTileService::class.java).create().get()
        val device = DeviceParametersBuilders.DeviceParameters.Builder().setScreenWidthDp(225).setScreenHeightDp(225).setScreenDensity(2f)
            .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND).setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS).build()
        val ask = PrayerTileService::class.java.getDeclaredMethod("onTileRequest", RequestBuilders.TileRequest::class.java).apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val answer = ask.invoke(tile, RequestBuilders.TileRequest.Builder().setDeviceConfiguration(device).build()) as ListenableFuture<TileBuilders.Tile>
        assertTrue("the tile answers", waitFor(15) { answer.isDone })
        assertTrue("with the coming prayers", answer.get().tileTimeline!!.timelineEntries.size > 3)
    }

    /** A file without a single byte reads as empty settings, without an error: damaged too, for a watch that was set up. */
    @Test fun aFileOfNoBytesIsDamagedToo() {
        val c = wasSetUp()
        app.preferencesDataStoreFile("noor_watch").writeBytes(ByteArray(0))
        assertEquals("the alarms stay", 5, runBlocking { AlertScheduler.reschedule(app) }.count)
        assertEquals(c.placeEn, runBlocking { app.config.current() }?.placeEn)
        assertTrue("and the settings are written again", app.preferencesDataStoreFile("noor_watch").length() > 0)
    }

    /** On the first day there is no file, and looking makes none: a file of no bytes is never a watch not yet set up. */
    @Test fun lookingOnTheFirstDayLeavesNoFile() {
        val file = app.preferencesDataStoreFile("noor_watch"); assertTrue(file.delete())
        assertNull(runBlocking { app.config.current() })
        runBlocking { app.config.refreshLocal() }
        assertEquals(0, runBlocking { AlertScheduler.reschedule(app) }.count)
        assertTrue("no file: ${file.length()} bytes", !file.exists())
    }

    /** Damaged with no copy to take from, it was written empty: no bytes, on purpose. The next start finds it so, and is as new. */
    @Test fun leftEmptyOnPurposeItIsAsNew() {
        app.preferencesDataStoreFile("noor_watch").writeBytes(ByteArray(0))
        assertNull(runBlocking { app.config.current() })
        assertEquals(0, runBlocking { AlertScheduler.reschedule(app) }.count)
        // (Then it is set up, and holds.)
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = true)) }
        assertEquals("Dubai", runBlocking { app.config.current() }?.placeEn)
    }

    /** Never set up, and damaged: as on the first day. */
    @Test fun withoutACopyTheWatchIsAsNew() {
        assertNull(runBlocking { app.config.current() })
        assertEquals(0, runBlocking { AlertScheduler.reschedule(app) }.count)
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { assertTrue(waitFor(15) { rule.waitForIdle(); words().isNotEmpty() }) }
    }

    @Test fun theCounterStartsAnew() {
        assertEquals(com.noor.prayer.dhikr.TasbihState.decode(null), runBlocking { app.tasbih.state.first() })
    }
}
