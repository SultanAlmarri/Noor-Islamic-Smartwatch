package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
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
 * (0.27) The true Moon on the home sky at Low and Medium (the Medium here is its Canvas form: no GPU in a test), at
 * Dubai and London: the young crescent in the evening, the full Moon rising, the last quarter in the morning. Software
 * renders (build/design/moon_*), not device photos. Each render's Moon (where it is drawn, its light, its face) is also
 * written to build/design/moon_looks.json, so the design bench can draw the High sky's Moon with the same numbers.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MoonDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun moon() {
        MoonFace.load(RuntimeEnvironment.getApplication().assets)
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme)
            val place = PrayerProvider.place(s)!!
            val profile = PrayerProvider.profile(s, place)
            val cache = DayCache(tables)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.theme = ThemeMode.DARK
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.LOW)
        h.start()
        val dubai = ZoneId.of("Asia/Dubai"); val london = ZoneId.of("Europe/London")
        val moments = listOf(
            Triple("dubai_crescent", "dxb", ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, dubai)),
            Triple("dubai_fullrise", "dxb", ZonedDateTime.of(2026, 12, 23, 18, 25, 0, 0, dubai)),
            Triple("dubai_lastquarter", "dxb", ZonedDateTime.of(2026, 12, 31, 6, 35, 0, 0, dubai)),
            Triple("london_crescent", "lon", ZonedDateTime.of(2026, 12, 11, 16, 50, 0, 0, london)),
            Triple("london_fullrise", "lon", ZonedDateTime.of(2026, 12, 23, 16, 40, 0, 0, london)),
            Triple("london_lastquarter", "lon", ZonedDateTime.of(2026, 12, 31, 7, 35, 0, 0, london)),
        )
        val json = StringBuilder("[\n")
        for (level in listOf(SkyGraphics.LOW, SkyGraphics.MEDIUM)) for ((name, city, t) in moments) {
            h.settings = RenderHarness.DUBAI.copy(manualCityId = city, skyGraphics = level)
            h.clock = t.toInstant()
            h.shot("moon_${level.name.lowercase()}_$name", "Fajr")
            val m = MoonLook.drawnForTests
            if (m != null && level == SkyGraphics.MEDIUM) {
                json.append("  {\"name\": \"$name\", \"x\": ${m.x}, \"y\": ${m.y}, \"vis\": ${m.visibility}, \"illum\": ${m.illumination}, \"size\": ${m.sizeScale}, ")
                json.append("\"light\": [${m.light.joinToString()}], \"face\": [${m.face.joinToString { "[" + it.joinToString() + "]" }}], ")
                json.append("\"alt\": ${m.state.apparentAltitude}, \"az\": ${m.state.azimuth}, \"limb\": ${m.state.brightLimb}, \"axis\": ${m.state.axis}, \"lit\": ${m.state.illuminated}, ")
                json.append("\"view\": [${MoonLook.viewForTests.joinToString()}]},\n")
            }
        }
        File("build/design").mkdirs()
        File("build/design/moon_looks.json").writeText(json.toString().trimEnd(',', '\n') + "\n]\n")
    }
}
