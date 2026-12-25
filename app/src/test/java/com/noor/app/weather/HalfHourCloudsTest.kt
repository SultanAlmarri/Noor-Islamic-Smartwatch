package com.noor.app.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.cloudStory
import com.noor.app.util.Formatter
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * (Night hunt, 25 December 2026) The Clouds page's sentence walked the UTC's hours: in India the sky that changes at 6 PM
 * changed "at 5:30 PM". It keeps to the forecast's own hours, as the hours under it do. (HalfHourZoneTest for the notes.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class HalfHourCloudsTest {
    @Test fun theSentenceKeepsToTheForecastsHours() {
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        for (id in listOf("Asia/Kolkata", "Asia/Kathmandu", "Pacific/Chatham", "Asia/Dubai")) {
            val x = WxFixture(ZoneId.of(id))
            x.set(x.cloud, x.today(18), 30, 100f); x.set(x.cloudHigh, x.today(18), 30, 100f)
            val said = cloudStory(x.day, x.reading(x.today(10, 10)), units, RuntimeEnvironment.getApplication().resources).first()
            assertTrue("$id: $said", "6:00" in said)
        }
    }
}
