package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.app.weather.Forecast
import com.noor.app.weather.WeatherRepository
import com.noor.prayer.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (26 December 2026) Home's button said the degrees of a forecast up to three days old as if they were now's: a phone without a
 * connection since yesterday. Past half a day it says none, as the widget: the sign alone, and to a screen reader that the weather is
 * not up to date. English and Arabic; Robolectric. One test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class ButtonWithAnOldForecastTest {
    // (On the main thread, as a phone: see LocationFlowTest.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())

    @Test fun noDegreesFromAForecastOfYesterday() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val cache = DayCache(app.container.timetables)
        val night = ZonedDateTime.of(2026, 12, 9, 22, 30, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        fun ui(weather: Boolean): TodayUi {
            val s = RenderHarness.DUBAI.copy(realWeather = weather, skyGraphics = SkyGraphics.MEDIUM)
            val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(night, place.zone) { cache.get(s, place, profile, it) }
            return TodayUi(s, place, profile, PrayerProvider.authority(s, place), night, state, night.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        }
        var u by mutableStateOf(ui(weather = false))
        val h = RenderHarness(rule)
        h.theme = ThemeMode.LIGHT; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad -> TodayContent(u, pad, { cache.resolved(u.settings, u.place!!, u.profile!!, it) }, {}, {}, {}) }
        h.start(); rule.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(app.container.weather) as MutableStateFlow<Forecast?>
        fun pass(ms: Long) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
        fun button() = rule.onAllNodes(hasTestTag("wx_switch")).fetchSemanticsNodes()
        fun said() = button().single().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        fun shot(name: String) { val v = rule.activity.window.decorView; val p = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(p))
            File("build/design").apply { mkdirs() }.resolve("button_$name.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) } }

        val stale = mapOf("en" to "Weather, Not up to date: newer weather could not be fetched.", "ar" to "الطقس، ليس محدَّثًا: تعذّر جلب طقس أحدث.")
        val fresh = mapOf("en" to "Opens the weather", "ar" to "يفتح الطقس")
        u = ui(weather = true); val wrong = mutableListOf<String>()
        fun aged(minutes: Long) { kept.value = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), night.epochSecond - minutes * 60); pass(1_500) }
        for (l in listOf("en", "ar")) {
            h.language = l; aged(11 * 60 + 59)
            val wide = button().single().size.width; val new = said()!!
            if (fresh.getValue(l) !in new) wrong += "$l, 11 h 59 min old: \"$new\""
            aged(12 * 60 + 1); shot("${l}_old")
            val narrow = button().single().size.width; val old = said()!!
            if (old != stale.getValue(l)) wrong += "$l, 12 h 1 min old: \"$old\""
            if (narrow >= wide) wrong += "$l, 12 h 1 min old: $narrow px wide as with its degrees ($wide)"
            aged(1); if (fresh.getValue(l) !in said()!! || button().single().size.width != wide) wrong += "$l, new again: \"${said()}\""
        }
        assertEquals("the button's degrees", emptyList<String>(), wrong)
    }
}
