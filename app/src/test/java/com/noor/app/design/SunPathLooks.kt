package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.GeoPoint
import com.noor.prayer.Schedule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Stills of the built path (scratch, not committed). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
abstract class SunPathLooks(private val size: String, private val inset: Int, private val shots: List<String>) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun stills() {
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val h = RenderHarness(rule); val cache = DayCache(tables)
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES, scrubHintDone = true)
        h.theme = ThemeMode.DARK; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme); val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, androidx.compose.foundation.layout.PaddingValues(top = inset.dp, bottom = pad.calculateBottomPadding()), { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        h.clock = LocalDate.of(2026, 12, 26).atTime(9, 0).atZone(ZoneId.of("Asia/Dubai")).toInstant()
        h.start()
        val dir = File("build/design").apply { mkdirs() }
        // "city date time theme[ ar]"
        for (x in shots) {
            val p = x.split(" "); val zone = when (p[0]) { "dxb" -> "Asia/Dubai"; "jkt" -> "Asia/Jakarta"; "lon" -> "Europe/London"; else -> "Europe/Oslo" }
            h.settings = if (p[0] == "tos") h.settings.copy(manualPlace = KnownLocation(GeoPoint(69.6492, 18.9553), "Europe/Oslo", "Tromsø", "NO", null, 0L))
                else h.settings.copy(manualPlace = null, manualCityId = p[0])
            h.theme = if (p[3] == "light") ThemeMode.LIGHT else ThemeMode.DARK; h.arabic = p.size > 4
            h.clock = LocalDate.parse(p[1]).atTime(LocalTime.parse(p[2])).atZone(ZoneId.of(zone)).toInstant()
            repeat(3) { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
            val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            File(dir, "sunpath_L_${size}_${x.replace(" ", "_").replace(":", "")}.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }
    }
}
private const val D = "2026-12-26"
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi") class SunPathLooksPhone : SunPathLooks("phone", 48, listOf("dxb $D 02:50 dark", "dxb $D 05:41 dark", "dxb $D 07:20 dark", "dxb $D 09:00 dark", "dxb $D 12:24 dark",
    "dxb $D 17:20 dark", "dxb $D 17:31 dark", "dxb $D 17:34 dark", "dxb $D 17:45 dark", "dxb $D 18:30 dark", "dxb $D 21:30 dark", "dxb 2026-06-21 09:00 dark", "lon 2026-06-21 12:00 dark", "jkt $D 09:00 dark",
    "tos 2026-11-25 11:40 dark", "tos 2026-11-26 11:40 dark", "tos 2026-11-27 11:40 dark", "tos 2026-11-28 11:40 dark", "tos 2026-11-26 16:00 dark", "tos 2026-11-28 16:00 dark", "tos 2026-05-16 22:00 dark", "tos 2026-05-20 22:00 dark",
    "dxb $D 02:50 light", "dxb $D 09:00 light", "dxb $D 17:31 light", "dxb $D 18:30 light", "dxb $D 09:00 dark ar", "dxb $D 17:31 dark ar"))
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") class SunPathLooksCompact : SunPathLooks("compact", 24, listOf("dxb $D 02:50 dark", "dxb $D 09:00 dark", "dxb $D 17:31 dark", "dxb $D 18:30 light"))
@Config(sdk = [34], qualifiers = "w690dp-h830dp-xhdpi") class SunPathLooksFold : SunPathLooks("fold", 32, listOf("dxb $D 02:50 dark", "dxb $D 09:00 dark", "dxb $D 17:31 light"))
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi") class SunPathLooksTablet : SunPathLooks("tablet", 24, listOf("dxb $D 02:50 dark", "dxb $D 09:00 dark", "dxb $D 17:31 light"))
