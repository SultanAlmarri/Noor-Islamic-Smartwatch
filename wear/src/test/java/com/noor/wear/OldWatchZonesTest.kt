package com.noor.wear

import android.app.AlarmManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import com.noor.alerts.AlertScheduler
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.geo.KnownZones
import com.noor.wear.complication.ComplicationBuilder
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.WatchLocation
import com.noor.wear.tile.PrayerTileService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * (25 December 2026) A watch that does not know a zone by its name (OldWatchZoneTest), through its own storage: a city chosen on
 * it, and one its phone sent, on the tile, the complication, the face and in the alarms, before and after the clocks
 * change there: all as on a watch that knows the zone. And a place it found itself is not taken for one it has left.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class OldWatchZonesTest {
    private class Place(val zone: String, val here: String, val name: String, val cc: String, val point: GeoPoint, vararg val nights: String)
    /** With the nights on which the clocks change there, or (where they no longer do) did until lately. */
    private val places = listOf(
        Place("Europe/Kyiv", "Europe/Kiev", "Kyiv", "UA", GeoPoint(50.4501, 30.5234), "2027-03-28", "2027-10-31"),
        Place("America/Ciudad_Juarez", "America/Denver", "Ciudad Juarez", "MX", GeoPoint(31.7202, -106.4608), "2027-03-14", "2027-11-07"),
        Place("America/Coyhaique", "America/Punta_Arenas", "Coyhaique", "CL", GeoPoint(-45.5752, -72.0662), "2027-04-04", "2027-09-05"),
        Place("Asia/Qostanay", "Asia/Oral", "Qostanay", "KZ", GeoPoint(53.2144, 63.6246), "2027-03-01", "2027-10-31"),
        Place("Pacific/Kanton", "Pacific/Enderbury", "Kanton", "KI", GeoPoint(-2.8108, -171.6756), "2027-03-28", "2027-10-31"),
    )
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val zoneBefore: TimeZone = TimeZone.getDefault()
    private val known: (String) -> Boolean = { runCatching { ZoneId.of(it) }.isSuccess }
    private val hour = 3_600_000L

    @Before fun start() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
        zone("Asia/Dubai")
        KnownZones.knows = { id -> places.none { it.zone == id } && known(id) }
    }
    @After fun end() { TimeZone.setDefault(zoneBefore); KnownZones.knows = known }

    private fun zone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))
    private fun state() = runBlocking { app.config.state.first() }

    private fun texts(e: LayoutElementBuilders.LayoutElement): List<String> = when (e) {
        is LayoutElementBuilders.Text -> listOfNotNull(e.text?.value)
        is LayoutElementBuilders.Box -> e.contents.flatMap { texts(it) }
        is LayoutElementBuilders.Column -> e.contents.flatMap { texts(it) }
        is LayoutElementBuilders.Row -> e.contents.flatMap { texts(it) }
        else -> emptyList()
    }

    /** What the watch shows and plans at [now], by surface. */
    private fun shown(c: WatchConfig, now: Instant): Map<String, List<String>> {
        val iv = Intervals.upcoming(c, now)
        val face = FaceData.build(FaceDesign(), c, now, ZoneId.systemDefault(), device24h = true)
        val t = WearText(c)
        val day = c.state(now).today
        return linkedMapOf(
            "times" to Prayer.entries.map { p -> "$p " + day.instant(p)?.let { t.time(it, c.zone) } },
            "tile" to iv.take(8).indices.flatMap { i -> texts(PrayerTileService.prayerLayout(app, Shots.device(225), c, iv[i], iv.drop(i + 1).take(2))) },
            "complication" to iv.take(8).map { i -> (ComplicationBuilder(app, c).data(ComplicationType.LONG_TEXT, i, i.start) as LongTextComplicationData).contentDescription!!.getTextAt(app.resources, i.start).toString() },
            "face" to face.prayers.map { "${it.prayer} ${it.time} ${it.isNext}" } + face.next!!.time,
            "alarms" to AlertPlanner.plan(c, c.alerts!!, AlertDevice.WATCH, now).map { "${it.prayer} ${it.date} ${it.at}" },
        )
    }

    private fun assertAsItIs(what: String, p: Place, c: WatchConfig) {
        assertEquals(what, p.here, c.zoneId)
        val truth = c.copy(zoneId = p.zone)
        for (night in p.nights) for (days in -2L..2L) for (h in listOf(3, 14)) {
            val now = LocalDate.parse(night).plusDays(days).atTime(h, 0).atZone(ZoneId.of(p.zone)).toInstant()
            assertEquals("$what, at $now", shown(truth, now), shown(c, now))
        }
        assertTrue("five alarms of a day at least", shown(c, Instant.parse("2027-03-14T12:00:00Z")).getValue("alarms").size >= 5)
    }

    private fun byHand(p: Place) = LocalSetup(SetupPlace(p.point, p.zone, p.name, null, p.cc, null, fromGps = false), use24h = true, alertsOn = true)

    @Test fun aCityChosenOnTheWatch() {
        for (p in places) {
            runBlocking { app.config.saveSetup(byHand(p)) }
            assertAsItIs("${p.name}, chosen", p, state().config!!)
            // Another choice, which writes what was read.
            runBlocking { app.config.updateSetup { it.copy(hijriAdjust = 1) } }
            assertAsItIs("${p.name}, after another choice", p, state().config!!)
            assertEquals("the alarms' own copy", p.here, AlertScheduler.lockedConfig(app)!!.zoneId)
            assertEquals(false, state().placeLeft); assertNull(runBlocking { app.config.placeDue() })
        }
    }

    @Test fun aCityThePhoneSent() {
        for (p in places) for (sent in listOf("2027-01-15T10:00:00Z", "2027-07-15T10:00:00Z")) {
            val c = TestConfigs.dubai().copy(point = p.point, zoneId = p.zone, placeEn = p.name, placeAr = null, countryCode = p.cc, profileId = "mwl", use24h = true,
                updatedAtEpochMs = Instant.parse(sent).toEpochMilli(), alerts = byHand(p).alertSettings())
            runBlocking { app.config.save(c.encode()) }
            assertEquals(ConfigSource.PHONE, state().source)
            assertAsItIs("${p.name}, sent $sent", p, state().config!!)
            assertEquals("the alarms' own copy", p.here, AlertScheduler.lockedConfig(app)!!.zoneId)
        }
    }

    /** As an earlier version left it: Kyiv chosen, its times on the watch's own clock. Put right by the update, the app not opened. */
    @Test fun aCityChosenBeforeTheUpdate() {
        val p = places[0]
        for (chosen in listOf("Europe/Kyiv", "Asia/Dubai")) {
            runBlocking { app.config.saveSetup(byHand(p)) }
            val s = state()
            write("setup" to s.setup!!.encode().replace("zone=Europe/Kiev", "zone=$chosen"), "local_config" to s.config!!.copy(zoneId = "Asia/Dubai").encode())
            assertEquals("(as it was)", "Asia/Dubai", state().config!!.zoneId)
            runBlocking { app.config.refreshLocal() }
            assertAsItIs("Kyiv, saved with $chosen", p, state().config!!)
            val next = state().config!!.state(Instant.now()).next
            if (next.prayer.isPrayer) assertTrue("armed anew", shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.any { kotlin.math.abs(it.triggerAtMs - next.at.toEpochMilli()) < 5_000 })
            // And that is all: nothing more to put right.
            val at = state().config!!.updatedAtEpochMs
            Thread.sleep(20); runBlocking { app.config.refreshLocal() }
            assertEquals("not made anew each time", at, state().config!!.updatedAtEpochMs)
        }
    }

    private fun write(vararg entries: Pair<String, String>) = runBlocking {
        val kt = Class.forName("com.noor.wear.data.ConfigRepositoryKt")
        @Suppress("UNCHECKED_CAST")
        val store = kt.getDeclaredMethod("getStore", Context::class.java).apply { isAccessible = true }.invoke(null, app) as DataStore<Preferences>
        store.edit { e -> for ((k, v) in entries) e[stringPreferencesKey(k)] = v }
        Unit
    }

    private fun found(p: Place, zone: String) = LocalSetup(SetupPlace(p.point, zone, p.name, null, p.cc, null, fromGps = true, fixedAtEpochMs = System.currentTimeMillis() - 2 * hour), alertsOn = true)
    private fun assertAtHome(what: String) {
        assertEquals("$what: said to be left behind", false, state().placeLeft)
        assertNull("$what: looked for again", runBlocking { app.config.placeDue() })
    }

    /** Kyiv, found by the watch as "Europe/Kiev"; then an update of the watch, or its phone, calls the same zone "Europe/Kyiv". */
    @Test fun aNewNameIsNoJourney() {
        for (p in places.take(1) + places.last()) for ((first, then) in listOf(p.here to p.zone, p.zone to p.here)) {
            KnownZones.knows = known
            zone(first)
            runBlocking { app.config.saveSetup(found(p, first)) }
            assertAtHome("${p.name}, $first")
            zone(then)
            assertAtHome("${p.name}, $first, then $then")
            runBlocking { app.config.refreshLocal() }
            assertAtHome("${p.name}, $first, then $then, the times made anew")
            assertEquals(then, state().config!!.zoneId)
            // A journey is one still, and so is a day.
            zone("Europe/London")
            assertEquals("left for London", p.point, runBlocking { app.config.placeDue() }?.point)
            runBlocking { app.config.refreshLocal() }
            assertEquals("left for London", true, state().placeLeft)
            zone(then)
            assertEquals("a day later", p.point, runBlocking { app.config.placeDue(System.currentTimeMillis() + 25 * hour) }?.point)
        }
    }

    /** Settings brought from a newer watch by Android's backup: a place found there, its zone unknown here. */
    @Test fun aPlaceFoundByANewerWatch() {
        for (p in places) for (clock in listOf(p.here, "America/Ojinaga")) {
            KnownZones.knows = known
            zone(p.zone)
            runBlocking { app.config.saveSetup(found(p, p.zone)) }
            zone(clock)
            KnownZones.knows = { id -> places.none { it.zone == id } && known(id) }
            runBlocking { app.config.refreshLocal() } // (as when the app is opened)
            assertAtHome("${p.name}, on a clock of $clock")
            assertEquals("the watch's own zone", clock, state().config!!.zoneId)
        }
    }

    /** Between two cities whose zones keep the same clock: a journey, though one zone stands in for the other on an older watch. */
    @Test fun fromDenverToCiudadJuarez() {
        val denver = SetupPlace(GeoPoint(39.7392, -104.9903), "America/Denver", "Denver", null, "US", "US-CO", fromGps = true, fixedAtEpochMs = 1_000L)
        assertEquals(true, WatchLocation.due(denver, "America/Ciudad_Juarez", 2_000L))
        assertEquals(false, WatchLocation.due(denver, "America/Denver", 2_000L))
    }
}
