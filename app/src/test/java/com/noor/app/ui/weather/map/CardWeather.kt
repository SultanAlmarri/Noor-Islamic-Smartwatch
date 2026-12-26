package com.noor.app.ui.weather.map

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.weather.GridBudget
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import org.json.JSONArray
import org.json.JSONObject

/**
 * For the tests of the weather page's map card: a weather of their own in Open-Meteo's words, and the card's pixels. (They run without the app's own
 * Application: with it "Real weather" is off, as on a new phone, and a grid that comes then is not kept.)
 */
internal object CardWeather {
    val DUBAI = GeoPoint(25.2, 55.3)
    val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
    /** Colder to the south-west, warmer to the north-east, evenly: 20 degrees at Dubai, about 5 to 35 at the card's corners. */
    fun even(lat: Double, lon: Double) = 20 + 3 * (lon - DUBAI.longitude) + 4 * (lat - DUBAI.latitude)

    /** Open-Meteo's answer for the points asked for in [form]: at each its [temp] in every hour, dry and still; the hours begin [ago] hours before this one. */
    fun answer(form: String, ago: Int = 0, temp: (Double, Double) -> Double = ::even): String {
        fun list(key: String) = form.split('&').first { it.startsWith("$key=") }.substringAfter('=').split(',').map { it.toDouble() }
        val lat = list("latitude"); val lon = list("longitude"); val first = (System.currentTimeMillis() / 3_600_000L - ago) * 3600
        val hours = (0 until WeatherGrids.HOURS).toList()
        fun same(v: Double) = JSONArray(hours.map { v })
        return JSONArray(lat.indices.map { i -> JSONObject().put("hourly", JSONObject().put("time", JSONArray(hours.map { first + it * 3600L })).put("temperature_2m", same(temp(lat[i], lon[i])))
            .put("precipitation", same(0.0)).put("cloud_cover", same(0.0)).put("wind_speed_10m", same(5.0)).put("wind_direction_10m", same(300.0)).put("wind_gusts_10m", same(8.0))) }).toString()
    }

    /** (As in MapCardTest: MapLibre's own library, which a computer has not, taken as set up already.) */
    fun setUp(yes: Boolean) {
        MapTileLooks::class.java.getDeclaredField("installed").apply { isAccessible = true }.setBoolean(null, yes)
        if (!yes) { WeatherGrids.shared = null; GridBudget.reset(); CardMap.draw = original }
    }
    private val original = CardMap.draw

    /** The window as it stands, drawn into a picture (captureToImage waits for a redraw Robolectric does not give). */
    fun shot(rule: AndroidComposeTestRule<*, ComponentActivity>): Bitmap {
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }
    /** The card's map (without its title) on the screen, from the node tagged [tag] that holds the card alone. */
    fun box(rule: AndroidComposeTestRule<*, ComponentActivity>, tag: String = "card"): Rect {
        val c = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow; val ten = 10 * rule.activity.resources.displayMetrics.density
        return Rect(c.left + ten, c.bottom - c.width / 1.6f, c.right - ten, c.bottom - ten)
    }
}
