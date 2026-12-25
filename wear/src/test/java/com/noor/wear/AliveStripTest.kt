package com.noor.wear

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import com.noor.prayer.Prayer
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.ui.Alive
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.LocalAlive
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.PrayerSky
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Strips of the watch's movements, frame by frame on a clock of the test's own (pictures to look at). */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class AliveStripTest : AliveStrips("en", "")
/** The smallest round watch, in Arabic. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class AliveStripSmallTest : AliveStrips("ar", "_ar192")

abstract class AliveStrips(private val language: String, private val tail: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private var now by mutableStateOf(Instant.EPOCH)
    private val config = TestConfigs.dubai(language, arabicDigits = language == "ar")

    private fun shot(): Bitmap = BitmapFactory.decodeFile(Shots.save(Shots.drawView(rule.activity.window.decorView), "alive_one$tail").path)
    private fun sheet(name: String, cells: List<Pair<String, Bitmap>>, columns: Int) {
        val w = cells.maxOf { it.second.width }; val h = cells.maxOf { it.second.height } + 34
        val all = Bitmap.createBitmap(w * columns, h * ((cells.size + columns - 1) / columns), Bitmap.Config.ARGB_8888)
        val c = Canvas(all).apply { drawColor(Color.rgb(70, 74, 80)) }
        val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 22f; textAlign = Paint.Align.CENTER }
        cells.forEachIndexed { i, (s, b) -> val x = i % columns * w; val y = i / columns * h; c.drawText(s, x + w / 2f, y + 25f, words); c.drawBitmap(b, x.toFloat(), y + 34f, null) }
        all.compress(Bitmap.CompressFormat.PNG, 100, File(Shots.dir, "$name$tail.png").outputStream()); File(Shots.dir, "alive_one$tail.png").delete()
    }
    private fun strip(name: String, at: List<Int>, columns: Int) {
        var t = 0; val cells = mutableListOf<Pair<String, Bitmap>>()
        for (ms in at) { rule.mainClock.advanceTimeBy((ms - t).toLong(), ignoreFrameDuration = false); t = ms; cells += "$ms ms" to shot() }
        sheet(name, cells, columns)
    }

    @Test fun strips() {
        rule.mainClock.autoAdvance = false
        val alive = Alive().apply { on = true; openings = 1 }
        val maghrib = config.state(TestConfigs.afternoon).today.instant(Prayer.MAGHRIB)!!
        now = TestConfigs.afternoon
        rule.setContent {
            CompositionLocalProvider(LocalAlive provides alive) {
                NoorWearTheme(config) { t ->
                    when (page) {
                        0 -> NoorScaffold { HomeScreen(config, t, { now }, HomeExtras()) }
                        1 -> NoorScaffold { TasbihScreen(TasbihState(count = 11, day = LocalDate.of(2026, 12, 25), today = 11), t, TasbihControls(today = { LocalDate.of(2026, 12, 25) })) }
                        4 -> NoorScaffold { TasbihScreen(TasbihState(stepIndex = 3, count = 0, day = LocalDate.of(2026, 12, 25), today = 99), t, TasbihControls(today = { LocalDate.of(2026, 12, 25) })) }
                        3 -> NoorScaffold { TasbihScreen(TasbihState(preset = com.noor.prayer.dhikr.TasbihPreset.entries.maxBy { p -> p.steps[0].target }, count = 41, day = LocalDate.of(2026, 12, 25), today = 41), t, TasbihControls(today = { LocalDate.of(2026, 12, 25) })) }
                        else -> Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                            Prayer.entries.chunked(3).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { PrayerSky(it, Modifier.size(52.dp)) } } }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Prayer.entries.forEach { PrayerSky(it, Modifier.size(20.dp)) } }
                        }
                    }
                }
            }
        }
        strip("alive_opening", listOf(0, 48, 96, 160, 240, 336, 480, 800), 4)
        now = maghrib.minusSeconds(1); rule.mainClock.advanceTimeBy(1500)
        now = maghrib.plusSeconds(1)
        strip("alive_passing", listOf(0, 48, 96, 144, 192, 240, 288, 336, 400, 480, 640, 900), 4)
        page = 1; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(800)
        val before = shot()
        rule.onRoot().performTouchInput { click() }
        var t = 0; val cells = mutableListOf("before" to before)
        for (ms in listOf(32, 64, 96, 144, 208, 304)) { rule.mainClock.advanceTimeBy((ms - t).toLong()); t = ms; cells += "$ms ms" to shot() }
        sheet("alive_bead", cells, 4)
        page = 2; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(300)
        val signs = shot()
        page = 3; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(800)
        sheet("alive_signs", listOf("the six signs, 52 and 20 dp" to signs, "a phrase said most often" to shot(), "the last of the set, said once" to run { page = 4; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(800); shot() }), 3)
    }
}
