package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.weather.WeatherGrid
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) The map's grid knows the rain of an hour from the next hour's figure ("Preceding hour sum"), so its last hour's is not known; a
 * touch on the map said "Rain 0.0 mm" there, as of a dry hour. A dash, as for every other figure that is missing. Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapTouchRainUnknownTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var hour by mutableFloatStateOf(0f)

    @Test fun rainNotKnownIsADash() {
        val point = """{"latitude":25.0,"longitude":55.0,"hourly":{"time":[1796785200,1796788800,1796792400],"temperature_2m":[21,22,23],
            "precipitation":[0,1.2,0],"cloud_cover":[10,10,10],"wind_speed_10m":[9,9,9],"wind_direction_10m":[0,0,0]}}"""
        val grid = WeatherGrid.parse("[$point,$point,$point,$point]", null, 25.0, 55.0, 1.0, 2, 2, 1796785200L)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        rule.setContent { MapReadout(grid, 25.5, 55.5, hour, "Forecast", units, {}, Modifier) }
        fun rain(h: Float): String {
            rule.runOnUiThread { hour = h }; rule.waitForIdle()
            val t = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().map { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text } }
            return t[t.indexOf("Rain") + 1]
        }
        assertEquals("the first hour's", "1.2 mm", rain(0f))
        assertEquals("a dry hour", "0.0 mm", rain(1f))
        assertEquals("the last hour's is not known", "–", rain(2f))
    }
}
