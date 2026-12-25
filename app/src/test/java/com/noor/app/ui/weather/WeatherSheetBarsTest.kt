package com.noor.app.ui.weather

import android.app.Dialog
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import com.noor.app.data.AppSettings
import com.noor.app.data.Numerals
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.design.RenderHarness
import com.noor.app.util.Formatter
import com.noor.app.weather.OfficialWarning
import com.noor.app.weather.OfficialWarnings
import com.noor.app.weather.PlaceForecasts
import com.noor.app.weather.WarningSeverity
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * (Night hunt, 25 December 2026) The weather's three own sheets (a detail's page, an official warning, the places) are dark in
 * the light theme too, and turned the clock and the battery black over the night sky: they stay as the page under the sheet
 * has them, and the navigation buttons are light on the dark sheet. (SheetBarsTest for Minhad's other sheets.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-notnight-xhdpi")
class WeatherSheetBarsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWeathersSheetsLeaveTheStatusBarAsThePageHadIt() {
        PlaceForecasts.network = false
        val x = WxFixture(); val now = x.today(20); val r = x.reading(now)
        val point = GeoPoint(25.2048, 55.2708)
        val dubai = ResolvedPlace(point, x.zone, "Dubai", "دبي", false, "AE", "AE-DU", null)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        val warning = OfficialWarning("x", "us-nws", "Wind Advisory", null, null, null, WarningSeverity.UNKNOWN, "", 5L, null, null, null, null, null, null)
        val h = RenderHarness(rule)
        var open by mutableStateOf("")
        h.screen = {
            when (open) {
                "detail" -> DetailSheet(Opened(Detail.TEMP, x.day), r, units, point, 255.0, 0, {}, {}, null)
                "warning" -> WarningSheet(warning, OfficialWarnings.SOURCES.first(), units, x.zone, now.epochSecond, now.epochSecond) {}
                "places" -> rememberWxPlaces(on = true, open = true, place = dubai, settings = AppSettings(), now = now).let { w ->
                    w.managing = true; PlacesPager(w, units, now, now) {}
                }
            }
        }
        h.start()
        val wrong = mutableListOf<String>()
        for (sheet in listOf("detail", "warning", "places")) for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) for (darkIcons in listOf(false, true)) {
            val before = ShadowDialog.getLatestDialog()
            open = ""; h.theme = theme; rule.waitForIdle()
            rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).isAppearanceLightStatusBars = darkIcons }
            open = sheet
            for (i in 0 until 100) { if (ShadowDialog.getLatestDialog() !== before) break; rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(20) }
            assertNotSame("$sheet, $theme, $darkIcons: opened", before, ShadowDialog.getLatestDialog())
            val w = (ShadowDialog.getLatestDialog() as Dialog).window!!
            val bars = WindowCompat.getInsetsController(w, w.decorView)
            if (bars.isAppearanceLightStatusBars != darkIcons) wrong += "$sheet, $theme: the clock's icons dark ${!darkIcons}, on the page $darkIcons"
            if (bars.isAppearanceLightNavigationBars) wrong += "$sheet, $theme: dark navigation buttons on the dark sheet"
        }
        PlaceForecasts.network = true
        assertEquals("", wrong.joinToString("\n"))
    }
}
