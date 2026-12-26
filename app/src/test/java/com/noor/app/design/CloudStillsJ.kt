package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.CloudSets
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Schedule
import com.noor.testing.steadyComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Medium's clouds with their pictures read at half and at full size (scratch, not committed). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class CloudStillsJ(private val sample: Int) {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "sample{0}") fun forms() = listOf(arrayOf<Any>(2), arrayOf<Any>(1)) }
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Test fun pictures() {
        CloudSets.SAMPLE = sample
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val h = RenderHarness(rule); val cache = DayCache(tables)
        h.settings = RenderHarness.DUBAI.copy(skyGraphics = SkyGraphics.MEDIUM, scenery = Scenery.DUNES, scrubHintDone = true)
        h.theme = ThemeMode.DARK; h.tabRoute = com.noor.app.Routes.PRAYERS
        h.screen = { pad ->
            val s = h.settings.copy(theme = h.theme); val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
            val state = Schedule.state(h.clock, place.zone) { cache.get(s, place, profile, it) }
            val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
            TodayContent(u, androidx.compose.foundation.layout.PaddingValues(top = 48.dp, bottom = pad.calculateBottomPadding()), { cache.resolved(s, place, profile, it) }, {}, {}, {})
        }
        fun at(t: String) = LocalDate.of(2026, 12, 26).atTime(LocalTime.parse(t)).atZone(ZoneId.of("Asia/Dubai")).toInstant()
        h.clock = at("07:20"); h.start()
        val dir = File("build/design/clouds").apply { mkdirs() }
        for (t in listOf("07:20", "10:00", "13:00", "15:30", "17:15", "17:35")) {
            h.clock = at(t)
            repeat(4) { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
            val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            val head = Bitmap.createBitmap(b, 0, 0, b.width, b.width * 11 / 10)
            File(dir, "sample${sample}_${t.replace(":", "")}.png").outputStream().use { check(head.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
    }
}
