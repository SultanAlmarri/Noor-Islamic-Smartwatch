package com.noor.wear

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.wear.watchface.complications.data.ComplicationType
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.complication.ComplicationBuilder
import com.noor.wear.complication.WeatherComplications
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.tile.ToolsTileService
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * (Bug hunt, 11 December 2026) The tiles' "All times", the next prayer's complication and the weather's open the home
 * screen. The app is one task (singleTask): until then they brought it back on whatever page it was left on, the times
 * nowhere in sight (seen on a Wear OS 6 emulator: "All times" opened Settings → Language), and the weather complication's
 * own request for the home screen (Dest.HOME) was dropped.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class HomeShortcutTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun shown(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** The page each button of a tile asks for (null: none named), in the layout's order. */
    private fun launches(e: androidx.wear.protolayout.LayoutElementBuilders.LayoutElement): List<String?> {
        val here = (e as? androidx.wear.protolayout.LayoutElementBuilders.Box)?.modifiers
            ?: (e as? androidx.wear.protolayout.LayoutElementBuilders.Column)?.modifiers
            ?: (e as? androidx.wear.protolayout.LayoutElementBuilders.Row)?.modifiers
            ?: (e as? androidx.wear.protolayout.LayoutElementBuilders.Text)?.modifiers
        val own = (here?.clickable?.onClick as? androidx.wear.protolayout.ActionBuilders.LaunchAction)?.androidActivity?.let { a ->
            listOf((a.keyToExtraMapping[MainActivity.EXTRA_DEST] as? androidx.wear.protolayout.ActionBuilders.AndroidStringExtra)?.value)
        }.orEmpty()
        val inner = when (e) {
            is androidx.wear.protolayout.LayoutElementBuilders.Box -> e.contents
            is androidx.wear.protolayout.LayoutElementBuilders.Column -> e.contents
            is androidx.wear.protolayout.LayoutElementBuilders.Row -> e.contents
            else -> emptyList()
        }
        return own + inner.flatMap { launches(it) }
    }

    @Test fun theTimesShortcutsOpenTheHomeScreen() {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(dubai, language = "en")) }
        val cfg = runBlocking { app.config.current() }!!
        val now = Instant.now()
        val iv = Intervals.upcoming(cfg, now)

        val problems = ArrayList<String>()
        fun check(ok: Boolean, what: String) { if (!ok) problems += what }
        // The tiles' "All times" buttons carry the request for the home screen.
        val prayerTile = PrayerTileService.prayerLayout(app, Shots.device(225), cfg, iv[0], iv.drop(1).take(2))
        val toolsTile = ToolsTileService.layout(app, Shots.device(225), cfg, now.atZone(cfg.zone).toLocalDate(), 0, iv[0])
        for ((name, tile) in listOf("Prayer times tile" to prayerTile, "Minhad tile" to toolsTile)) {
            val opens = launches(tile)
            check(opens.isNotEmpty(), "$name: no button opens the app")
            // Every button opens a page by name; "All times" the home screen.
            check(opens.none { it == null }, "$name: a button names no page: $opens")
            check(Dest.HOME in opens, "$name: \"All times\" does not open the home screen: $opens")
        }

        fun intentOf(pi: PendingIntent?): Intent = shadowOf(pi!!).savedIntent
        val next = intentOf(ComplicationBuilder(app, cfg).data(ComplicationType.SHORT_TEXT, iv[0], now)!!.tapAction)
        val weather = intentOf(WeatherComplications.data(app, cfg, null, ComplicationType.SHORT_TEXT, now.toEpochMilli())!!.tapAction)
        for ((name, tap) in listOf("next prayer complication" to next, "weather complication" to weather)) {
            // The app left on the Qibla page, then the complication touched: the home screen, its place and next prayer.
            androidx.test.core.app.ActivityScenario.launch<MainActivity>(MainActivity.intent(app, Dest.QIBLA)).use { scenario ->
                rule.waitUntil(15_000) { shown("from north") }
                scenario.onActivity { a ->
                    MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(a, Intent(tap))
                }
                rule.waitForIdle()
                check(runCatching { rule.waitUntil(5_000) { !shown("from north") } }.isSuccess, "$name: still on the Qibla page")
                check(shown("Dubai"), "$name: not the home screen")
            }
        }
        assertTrue(problems.joinToString("; "), problems.isEmpty())
    }
}
