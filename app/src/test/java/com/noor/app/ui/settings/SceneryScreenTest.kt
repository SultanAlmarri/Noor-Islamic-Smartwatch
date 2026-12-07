package com.noor.app.ui.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.noor.app.NoorApplication
import com.noor.app.data.Scenery
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.Terrain
import com.noor.app.ui.today.terrainFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 0.9.8: home scenery; a choice made in Settings is kept wherever the user is. 0.30 (the owner, 29 November 2026): no
 * "Automatic" any more (until 0.29 it chose the scenery for the place); the dunes are the default, and a stored
 * "AUTO" reads as the dunes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SceneryScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun chooseScenery() {
        // (0.30) The default is the dunes; nothing stored, 0.9.8-0.29's "AUTO" and a damaged value read as the dunes,
        // every other stored name as itself.
        assertEquals(Scenery.DUNES, com.noor.app.data.AppSettings().scenery)
        assertEquals(Scenery.DUNES, Scenery.fromStored(null))
        assertEquals(Scenery.DUNES, Scenery.fromStored("AUTO"))
        assertEquals(Scenery.DUNES, Scenery.fromStored("auto?"))
        for (sc in Scenery.entries) assertEquals(sc, Scenery.fromStored(sc.name))
        assertTrue(Scenery.entries.none { it.name == "AUTO" })
        // (0.19) The medium and low graphics draw the scenery the real sky draws (Biome.of), for every choice.
        assertEquals(Terrain.DUNES, terrainFor(Scenery.DUNES))
        assertEquals(Terrain.SEA, terrainFor(Scenery.SEA))
        assertEquals(Terrain.FOREST, terrainFor(Scenery.RAINFOREST))
        assertEquals(Terrain.HILLS, terrainFor(Scenery.SAVANNA))
        assertEquals(Terrain.CANYON, terrainFor(Scenery.CANYON))
        assertEquals(Terrain.ARCTIC, terrainFor(Scenery.ARCTIC))
        for (sc in Scenery.entries) assertEquals(sc.name, Terrain.of(com.noor.app.sky.Biome.of(sc)), terrainFor(sc))
        // Each of the six sceneries has its own terrain.
        assertEquals(6, com.noor.app.sky.Biome.entries.map { Terrain.of(it) }.toSet().size)

        // London, whose Automatic scenery was the forest until 0.29: a phone with nothing chosen shows the dunes.
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("lon"); app.container.settings.setOnboardingDone() }
        assertEquals(Scenery.DUNES, runBlocking { app.container.settings.current().scenery })
        rule.setContent { NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground { SceneryScreen(PaddingValues(), onBack = {}) } } }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Dunes").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(androidx.compose.ui.test.hasText("Dunes") and androidx.compose.ui.test.isSelected()).assertExists()
        // The six sceneries are the only choices: no scenery card says "Automatic" or "Changes when you travel" (the
        // graphics level above keeps its own Automatic, one segment of four).
        val radios = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)).fetchSemanticsNodes()
            .map { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.joinToString(" ") }
        val sceneries = listOf("Dunes", "Mountain lake", "Arctic", "Ocean", "Green hills", "Red canyon")
        assertEquals(radios.toString(), sceneries, radios.filter { it in sceneries })
        assertEquals(radios.toString(), 4, radios.filterNot { it in sceneries }.size)   // the graphics levels' segments
        assertTrue(rule.onAllNodesWithText("Changes when you travel", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText(", for ", substring = true).fetchSemanticsNodes().isEmpty())
        // (0.27) No choice of the Sun's path (Simple or Real sky, 0.23) and no countdown option on this page any more:
        // the owner had both removed. In their place one switch: the Sun's path shown, on by default.
        for (gone in listOf("Real sky", "Always the same arc", "Time since each prayer", "Countdown"))
            assertTrue(gone, rule.onAllNodesWithText(gone, substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(runBlocking { app.container.settings.current().sunPathShown })
        rule.onAllNodesWithText("Sun's path").onFirst().assertExists()
        // (0.30 text pass: the switch's name alone; the line under it, and the page's intro, are gone.)
        for (gone in listOf("The Sun's arc over the scenery", "The landscape under the home screen"))
            assertTrue(gone, rule.onAllNodesWithText(gone, substring = true).fetchSemanticsNodes().isEmpty())
        shot("75_scenery_en")
        // 0.10: the six sceneries of the real sky; the 0.9 names still mean something.
        assertEquals(com.noor.app.sky.Biome.RAINFOREST, com.noor.app.sky.Biome.of(Scenery.HILLS))
        assertEquals(com.noor.app.sky.Biome.CANYON, com.noor.app.sky.Biome.of(Scenery.MOUNTAINS))
        rule.onAllNodesWithText("Red canyon").onFirst().performScrollTo().performClick()
        // The choice is saved on the view model's scope (DataStore writes on its own thread): let the main looper run.
        for (i in 0 until 200) {
            if (runBlocking { app.container.settings.current().scenery } == Scenery.CANYON) break
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(25)
        }
        assertEquals(Scenery.CANYON, runBlocking { app.container.settings.current().scenery })
        rule.onNode(androidx.compose.ui.test.hasText("Red canyon") and androidx.compose.ui.test.isSelected()).assertExists()
        rule.onNode(androidx.compose.ui.test.hasText("Dunes") and androidx.compose.ui.test.isNotSelected()).assertExists()
        shot("76_scenery_canyon_en")
        // (0.20) The graphics level is chosen at the top of the page, and the pictures show that level at once.
        rule.onAllNodesWithText("Low").onFirst().performScrollTo().performClick()
        for (i in 0 until 200) {
            if (runBlocking { app.container.settings.current().skyGraphics } == com.noor.app.data.SkyGraphics.LOW) break
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(25)
        }
        assertEquals(com.noor.app.data.SkyGraphics.LOW, runBlocking { app.container.settings.current().skyGraphics })
        rule.onAllNodesWithText("The lightest, for any phone", substring = true).onFirst().assertExists()
        shot("76b_scenery_low_en")
        // (0.27) The Sun's path turned off, and kept.
        rule.onAllNodesWithText("Sun's path").onFirst().performScrollTo().performClick()
        for (i in 0 until 200) {
            if (!runBlocking { app.container.settings.current().sunPathShown }) break
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(25)
        }
        assertEquals(false, runBlocking { app.container.settings.current().sunPathShown })
        shot("76c_scenery_sun_path_off_en")
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(File("build/screenshots").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
