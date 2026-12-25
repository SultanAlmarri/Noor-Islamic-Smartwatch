package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.sky.Observed
import com.noor.app.weather.Forecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * (25 December 2026) The new day's sky has its real weather from its first picture on. It got it in an effect after that
 * picture: at midnight an overcast, rainy sky was one of the app's own for a frame, and the rain blinked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SkyFollowsTheWeatherTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theNewDayHasItsWeatherAtOnce() {
        val zone = ZoneId.of("Asia/Dubai"); val first = LocalDate.of(2026, 12, 25)
        fun begins(d: LocalDate) = d.atStartOfDay(zone).toEpochSecond()
        val n = 96; fun f(v: Float) = FloatArray(n) { v }
        val hourly = Forecast.Hourly(LongArray(n) { begins(first) - 86_400 + it * 3600L }, f(20f), f(20f), f(80f), f(16f), f(90f), f(3f), IntArray(n) { 63 },
            f(100f), f(95f), f(80f), f(60f), f(9000f), f(10f), f(0f), f(15f), f(0f), f(1010f))
        val none = FloatArray(0)
        val daily = Forecast.Daily(emptyArray(), IntArray(0), none, none, none, none, none, LongArray(0), LongArray(0), none)
        val forecast = Forecast(25.2, 55.3, zone, begins(first), hourly, daily, null, null)
        val today = mutableStateOf(first)
        val drawn = ArrayList<Pair<LocalDate, Long?>>()
        rule.setContent {
            val day = today.value
            SkyFollowsTheWeather(forecast, day, zone)
            drawn += day to Observed.today.value?.start      // what the sky composed under it is given
        }
        rule.waitForIdle()
        rule.runOnIdle { today.value = first.plusDays(1) }
        rule.waitForIdle()
        assertTrue("both days were drawn: $drawn", drawn.map { it.first }.toSet().size == 2)
        for ((day, start) in drawn) assertEquals("the sky of $day has that day's weather: $drawn", begins(day), start)
        assertTrue("and it is overcast", Observed.today.value!!.low.all { it > 0.9f })
    }
}
