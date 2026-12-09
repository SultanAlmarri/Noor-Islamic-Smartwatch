package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.GeoPoint
import com.noor.prayer.Schedule
import com.noor.prayer.astro.SunPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.30) The Sun setting and rising at the medium and the low graphics (the owner, 29 November 2026: "when it sets, or
 * when it starts setting or rising, it just disappears ... It should be visible all the way down until it fully sets"):
 * every scenery, in Dubai and in London, at the moments the Sun's true centre stands 6°, 2°, 1°, 0.2° and −0.4° high and
 * at sunset itself (−0.83°: the upper edge on the horizon), and the same in the morning. Software renders for review
 * (build/design/sunset_*: the Canvas renderer, as phones below Android 13 draw the medium graphics), not device photos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
abstract class TodaySunsetDesignTest(part: Int) {
    /** (Round 11) Its 132 renders in [PARTS] processes side by side ([com.noor.app.Part]). */
    private val cases = com.noor.app.Part(part, PARTS)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun harness(): RenderHarness {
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
        return h
    }

    /** The moment of [date] the Sun's true centre crosses [el] (degrees), in the morning or the evening. */
    private fun crossing(date: LocalDate, point: GeoPoint, zone: ZoneId, el: Double, morning: Boolean): Instant {
        val noon = date.atTime(12, 0).atZone(zone).toInstant().epochSecond
        var lo = if (morning) noon - 12 * 3600 else noon; var hi = if (morning) noon else noon + 12 * 3600
        val path = SunPath.of(date, point, zone)
        repeat(50) {
            val m = (lo + hi) / 2
            val below = path.elevationAt(Instant.ofEpochSecond(m)) < el
            if (below == morning) lo = m else hi = m
        }
        return Instant.ofEpochSecond((lo + hi) / 2)
    }

    @Test fun theSunSetsAndRisesInSight() {
        val h = harness()
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES)
        h.theme = ThemeMode.DARK
        h.start()
        val places = listOf(
            Triple("dxb", GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai")) to LocalDate.of(2026, 11, 4),
            Triple("lon", GeoPoint(51.5072, -0.1276), ZoneId.of("Europe/London")) to LocalDate.of(2026, 11, 4),
        )
        val sceneries = listOf(Scenery.DUNES to "dunes", Scenery.SAVANNA to "meadow", Scenery.RAINFOREST to "forest", Scenery.ARCTIC to "arctic", Scenery.SEA to "sea", Scenery.CANYON to "canyon")
        val evening = listOf(6.0 to "e6", 2.0 to "e2", 1.0 to "e1", 0.2 to "e02", -0.4 to "em04", -0.8333 to "eset")
        val morning = listOf(-0.8333 to "mrise", 0.2 to "m02", 2.0 to "m2")
        for ((p, date) in places) {
            val (id, point, zone) = p
            for (level in listOf(SkyGraphics.MEDIUM, SkyGraphics.LOW)) for ((scenery, name) in sceneries) {
                // (London: the medium graphics only, three moments each way: the low graphics' land is the same everywhere.)
                if (id == "lon" && level == SkyGraphics.LOW) continue
                h.settings = RenderHarness.DUBAI.copy(manualCityId = id, skyGraphics = level, scenery = scenery)
                val lv = level.name.lowercase()
                for ((el, m) in evening + morning) {
                    if (id == "lon" && m !in setOf("e1", "eset", "mrise", "m02")) continue
                    if (!cases.mine()) continue
                    h.clock = crossing(date, point, zone, el, m.startsWith("m"))
                    h.shot("sunset_${id}_${lv}_${name}_$m", "Fajr")
                }
            }
        }
    }
}

private const val PARTS = 6
class TodaySunsetDesignTest1 : TodaySunsetDesignTest(0)
class TodaySunsetDesignTest2 : TodaySunsetDesignTest(1)
class TodaySunsetDesignTest3 : TodaySunsetDesignTest(2)
class TodaySunsetDesignTest4 : TodaySunsetDesignTest(3)
class TodaySunsetDesignTest5 : TodaySunsetDesignTest(4)
class TodaySunsetDesignTest6 : TodaySunsetDesignTest(5)
