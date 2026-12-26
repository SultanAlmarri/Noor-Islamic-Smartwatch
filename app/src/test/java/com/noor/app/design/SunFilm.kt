package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.today.DayCache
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Home every five seconds of the day through the sunset and the sunrise, for a film (scratch, not committed). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class SunFilm(private val name: String, private val from: String, private val seconds: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun pictures() {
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
        val first = LocalDate.of(2026, 12, 26).atTime(LocalTime.parse(from)).atZone(ZoneId.of("Asia/Dubai")).toInstant()
        h.clock = first; h.start()
        repeat(4) { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        val dir = File("build/design/film_$name").apply { mkdirs() }
        val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        for (i in 0..seconds / 5) {
            h.clock = first.plusSeconds(i * 5L)
            // (0.3 s of the app's own time for five of the day's: as the clock run 17 times as fast.)
            rule.mainClock.advanceTimeBy(300); rule.waitForIdle()
            b.eraseColor(0); root.draw(c)
            val small = Bitmap.createScaledBitmap(b, 720, 720 * b.height / b.width / 2 * 2, true)
            File(dir, "%04d.jpg".format(i)).outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
            small.recycle()
        }
    }
}
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi") class SunFilmSet : SunFilm("set", "17:00", 50 * 60)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi") class SunFilmRise : SunFilm("rise", "06:50", 55 * 60)
