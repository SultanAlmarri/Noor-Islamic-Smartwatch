package com.noor.app.ui

import android.os.Looper
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Relocator
import com.noor.app.ui.dua.DuaUi
import com.noor.app.ui.dua.DuaViewModel
import com.noor.app.ui.location.LocationViewModel
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.timetable.TimetableUi
import com.noor.app.ui.timetable.TimetableViewModel
import com.noor.app.ui.today.HomeClock
import com.noor.app.ui.watch.WatchViewModel
import com.noor.app.ui.watch.studio.StudioViewModel
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * (26 December 2026) The other pages that keep a state for their return ([com.noor.app.ui.today.BackOnTodayTest] has the
 * home screen's): the very first thing a page is given on coming back is this moment's, never what it was left with. The
 * clock's: the month's timetable and the times of du'a, after hours, over a prayer, over midnight. The settings': the place
 * and an answer of "Refresh location now" on Settings and the location page, the watch's preview on its two pages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackOnAPageTest {
    private val app = RuntimeEnvironment.getApplication() as NoorApplication
    private val main = CoroutineScope(Dispatchers.Main.immediate)
    private val dubai = ZoneId.of("Asia/Dubai")

    @Before fun aCity() { runBlocking { app.container.settings.setManualCity("dxb") } }
    @After fun putBack() = HomeClock.clear()

    private fun at(day: Int, h: Int, m: Int): Instant = ZonedDateTime.of(2026, 12, day, h, m, 20, 0, dubai).toInstant()
    private fun set(t: Instant) = HomeClock.at(t.toEpochMilli(), 0.0)
    private fun <T> await(what: () -> String, get: () -> T?): T {
        val end = System.nanoTime() + 30_000_000_000L
        while (System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); get()?.let { return it }; Thread.sleep(10) }
        throw AssertionError("never: ${what()}")
    }
    private fun goOn(ms: Long) { val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(10) } }

    /**
     * Out of sight long enough for what follows a page to have stopped. (Five seconds counted off the main thread, as
     * `flowOn(...).stateIn(WhileSubscribed(5_000))` counts them, pass in real time only: with such a state the test ends in
     * "never: a first state". Seen red for the old moment itself with real waits here.)
     */
    private fun out() = repeat(2) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7)); Thread.sleep(100) }

    /** What a page is given on coming back: first what it composes with, then what it is told at once. */
    private class Back<T>(val composed: T?, val told: List<T?>)

    /** [flow] looked at until [ready], left, [meanwhile], and looked at again: the first things it says, nothing else having run. */
    private fun <T : Any> back(flow: StateFlow<T?>, ready: (T) -> Boolean, meanwhile: () -> Unit): Back<T> {
        out()
        val look = main.launch { flow.collect { } }
        await({ "a first state, but ${flow.value}" }) { flow.value?.takeIf(ready) }
        goOn(200)
        look.cancel()
        out()
        meanwhile()
        val composed = flow.value
        val told = ArrayList<T?>()
        main.launch { flow.collect { told += it } }.cancel()
        return Back(composed, told)
    }

    private fun <T : Any> clock(name: String, flow: StateFlow<T?>, right: (Instant) -> T) {
        val s = runBlocking { app.container.settings.current() }
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        val maghrib = PrayerProvider.resolve(at(25, 12, 0).atZone(dubai).toLocalDate(), place, profile, s, app.container.timetables).day.instant(Prayer.MAGHRIB)!!
        val wrong = ArrayList<String>()
        for ((what, from, to) in listOf(
            Triple("six hours", at(25, 9, 0), at(25, 15, 40)), Triple("over Maghrib", maghrib.minusSeconds(40), maghrib.plusSeconds(30)),
            Triple("over midnight", at(25, 23, 59), at(26, 0, 1)), Triple("a night and a day", at(25, 21, 0), at(27, 8, 30)), Triple("the clock set back", at(27, 8, 30), at(25, 3, 0)),
        )) {
            set(from)
            val old = right(from); val due = right(to)
            assertNotEquals("$name, $what: another state", old, due)
            val b = back(flow, { it == old }) { set(to) }
            if (b.composed != due) wrong += "$name, $what: composed with ${b.composed.toString().take(300)}"
            if (b.told != listOf(due)) wrong += "$name, $what: then told ${b.told.map { it.toString().take(300) }}"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun theTimetable() {
        val s = runBlocking { app.container.settings.current() }
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        clock("the timetable", TimetableViewModel(app).ui) { now ->
            val next = Schedule.state(now, place.zone) { PrayerProvider.resolve(it, place, profile, s, app.container.timetables).day }.next
            TimetableUi(s, place, profile, PrayerProvider.authority(s, place), now.atZone(place.zone).toLocalDate(), next.date to next.prayer, app.container.timetables.version,
                now.atZone(place.zone).toLocalTime().let { it.hour * 60 + it.minute })
        }
    }

    @Test fun theTimesOfDua() {
        val s = runBlocking { app.container.settings.current() }
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        clock("the times of du'a", DuaViewModel(app).ui) { now ->
            DuaUi.of(s, place.zone, now.truncatedTo(ChronoUnit.MINUTES)) { PrayerProvider.resolve(it, place, profile, s, app.container.timetables).day }
        }
    }

    /** Another city chosen on another page, and what the app makes of it by itself. */
    private fun makkah() { runBlocking { app.container.settings.setManualCity("mak") }; goOn(3_000) }

    @Test fun settingsNameThePlaceChosenMeanwhile() {
        val b = back(SettingsViewModel(app).settings, { it.manualCityId == "dxb" }, ::makkah)
        assertEquals("composed with", "mak", b.composed?.manualCityId)
        assertEquals("then told", listOf("mak"), b.told.map { it?.manualCityId })
    }

    @Test fun anAnswerLongGoneIsNotSaidAgain() {
        fun one(name: String, flow: StateFlow<Relocator.Event?>, asker: Relocator.Asker) {
            app.container.relocator.post(Relocator.Outcome.NoFix, asker = asker)
            // (Another page's answer takes its place, as its own end does after a few seconds.)
            val b = back(flow, { it.asker == asker }) { app.container.relocator.post(Relocator.Outcome.NoFix, asker = Relocator.Asker.HOME); goOn(200) }
            assertNull("$name composed with", b.composed); assertEquals("$name then told", listOf<Relocator.Event?>(null), b.told)
        }
        one("Settings", SettingsViewModel(app).located, Relocator.Asker.SETTINGS)
        one("The location page", LocationViewModel(app).located, Relocator.Asker.PLACE)
    }

    @Test fun theWatchPreviewIsOfThePlaceChosenMeanwhile() {
        val makkah = com.noor.prayer.Places.byId("mak")!!.point
        val dubai = com.noor.prayer.Places.byId("dxb")!!.point
        val studio = back(StudioViewModel(app).config, { it.point == dubai }, ::makkah)
        assertEquals("the Studio composed with", makkah, studio.composed?.point)
        assertEquals("the Studio then told", listOf(makkah), studio.told.map { it?.point })
        runBlocking { app.container.settings.setManualCity("dxb") }; goOn(1_000)
        val watch = back(WatchViewModel(app).config, { it.config?.point == dubai }, ::makkah)
        assertNotNull(watch.composed)
        assertEquals("the watch's page composed with", makkah, watch.composed?.config?.point)
        assertEquals("the watch's page then told", listOf(makkah), watch.told.map { it?.config?.point })
    }
}
