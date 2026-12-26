package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.noor.app.NoorApplication
import com.noor.app.ui.today.DayCache
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.ui.weather.WeatherNav
import com.noor.app.ui.weather.map.CardWeather
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherGrids
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.UnknownHostException
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

/**
 * (26 December 2026) The whole weather page: opened from the home screen it asks for no map, its map's card stands under the screen's foot; the first short pull
 * down the page asks for it, before the card is seen. (The page tells the card how far it has gone: LocalWxScroll.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WeatherMapWaitsForTheFirstPullTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theOpenedPageAsksForItsMapAtTheFirstPull() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val asked = AtomicInteger()
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        WeatherGrids.shared = WeatherGrids(app) { url, _ -> asked.incrementAndGet(); throw UnknownHostException(url) }
        val cache = DayCache(app.container.timetables)
        val noon = ZonedDateTime.of(2026, 12, 9, 13, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val s = RenderHarness.DUBAI.copy(realWeather = true, skyGraphics = SkyGraphics.LOW)
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), noon, Schedule.state(noon, place.zone) { cache.get(s, place, profile, it) }, noon.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        // (The forecast is laid in; the switch kept on the phone stays off, so nothing else is asked of the network.)
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        kept.value = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), noon.epochSecond - 1_800)
        val h = RenderHarness(rule)
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNode(hasContentDescription("Opens the weather", substring = true)).performClick()
        rule.mainClock.advanceTimeBy(3_000); rule.waitForIdle(); Thread.sleep(1_000); rule.waitForIdle()
        assertTrue("the weather is open", WeatherNav.open.value)
        assertEquals("nobody has gone down the page", 0, asked.get())
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))[0].performTouchInput { swipe(Offset(width * 0.5f, 1700f), Offset(width * 0.5f, 1500f), 400) }
        rule.waitUntil(20_000) { asked.get() > 0 }
    }
}
