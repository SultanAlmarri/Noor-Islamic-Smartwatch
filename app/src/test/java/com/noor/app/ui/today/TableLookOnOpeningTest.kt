package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimetableUpdater
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import com.noor.prayer.Profiles
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) Singapore's new table is looked for at each opening of Minhad (the updater says how often at most),
 * not only when the home screen is first composed: an app Android kept in the background was opened for days without a
 * look. And only for someone whose times use the table: with MUIS's method chosen in Dubai it was asked for in vain. One
 * test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TableLookOnOpeningTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle(ms: Int = 1_500) {
        for (i in 0 until ms / 50) { shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(50); Thread.sleep(20) }
    }

    @Test fun atEachOpeningAndOnlyWhereTheTableIsUsed() {
        rule.mainClock.autoAdvance = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val settings = app.container.settings
        val updater = app.container.timetableUpdater
        var now = app.container.timetables.get(TimetableUpdater.MUIS)!!.last!!.plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        var asked = 0
        updater.nowForTest = { now }
        updater.bodyForTest = { asked++; throw java.io.IOException("no connection") }
        runBlocking {
            settings.setManualPlace(KnownLocation(GeoPoint(1.3521, 103.8198), "Asia/Singapore", "Singapore", "SG", null, System.currentTimeMillis()))
            settings.setOnboardingDone()
        }
        rule.setContent { NoorTheme(com.noor.app.data.ThemeMode.DARK) { TodayScreen(PaddingValues(), onOpenLocation = {}, onOpenSource = {}) } }
        settle()
        assertEquals("the first opening", 1, asked)
        now += 16 * 60_000L
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED); settle(300)
        assertEquals("not while it is out of sight", 1, asked)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle()
        assertEquals("opened again: the look that failed is made again", 2, asked)

        // Dubai with MUIS's method: the authority has a table, which is not used there.
        runBlocking {
            settings.setManualCity("dxb"); settings.setProfile(Profiles.SINGAPORE.id)
            val s = settings.current()
            assertNotNull(PrayerProvider.authority(s, PrayerProvider.place(s)!!)!!.timetableId)
        }
        now += 16 * 60_000L
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED); settle(300)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle()
        assertEquals("not for a table that is not used", 2, asked)
    }
}
