package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) A drag asks for the sky's geometry at every move of the finger ([SkyGeometry.of]): the same object comes back
 * while the scene and the sizes are the same, and it answers exactly as a new one would.
 */
class SkyGeometryCacheTest {
    private val dubai = ZoneId.of("Asia/Dubai")
    private val date = LocalDate.of(2026, 11, 14)
    private fun at(h: Int, m: Int) = ZonedDateTime.of(date.atTime(h, m), dubai).toInstant()
    private fun scene() = SkyScene(
        SunPath.of(date, GeoPoint(25.2048, 55.2708), dubai),
        listOf(Prayer.FAJR to at(5, 9), Prayer.SHURUQ to at(6, 25), Prayer.DHUHR to at(12, 5), Prayer.ASR to at(15, 14), Prayer.MAGHRIB to at(17, 40), Prayer.ISHA to at(18, 55)),
        now = at(10, 0), next = Prayer.DHUHR, hijriDay = 24, southernHemisphere = false, terrain = Terrain.DUNES, latitude = 25.2, longitude = 55.27,
    )

    @Test fun theSameGeometryAnsweringTheSame() {
        val s = scene()
        val a = SkyGeometry.of(s, 1080f, 900f, 580f, 1100f)
        assertSame(a, SkyGeometry.of(s, 1080f, 900f, 580f, 1100f))
        assertNotSame(a, SkyGeometry.of(s, 1080f, 901f, 580f, 1100f))
        assertNotSame(a, SkyGeometry.of(scene(), 1080f, 900f, 580f, 1100f))
        val fresh = SkyGeometry(s, 1080f, 900f, 580f, 1100f)
        val cached = SkyGeometry.of(s, 1080f, 900f, 580f, 1100f)
        for (i in 0..1000) {
            val f = i / 1000.0
            assertEquals(fresh.x(f), cached.x(f), 0f)
            assertEquals(fresh.y(0.0, f), cached.y(0.0, f), 0f)
            assertEquals(fresh.dragX(f), cached.dragX(f), 0f)
            assertEquals(fresh.fractionAt(i * 1.08f), cached.fractionAt(i * 1.08f), 0.0)
        }
    }
}
