package com.noor.app.ui.location

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.prayer.GeoPoint
import com.noor.prayer.sky.SkyPalette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) The place map in the dark theme: the card at its foot was clear glass, and neither the place's
 * name, nor its coordinates, nor the map's sources (which their makers ask to be shown) could be read over the picture. Over a
 * white map and a black one, in both themes, every text there stands against what is really drawn beside it at 4.5 to 1. The
 * same for the search at its head and the list of what it finds.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class MapFootTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyTextIsReadableOverAnyMap() {
        var map by mutableStateOf(Color.White)
        var layer by mutableStateOf(MapLayer.SATELLITE)
        var head by mutableStateOf(false)
        val h = RenderHarness(rule)
        h.screen = {
            Box(Modifier.fillMaxWidth().height(420.dp).background(map), contentAlignment = Alignment.BottomCenter) {
                if (head) Box(Modifier.align(Alignment.TopCenter)) {
                    MapHead("", {}, {}) {
                        item { PlaceRow(title = "Dubai Marina", subtitle = "Dubai, United Arab Emirates") {} }
                        item { MapSearching() }
                    }
                } else MapFoot("Dubai International Financial Centre, United Arab Emirates", { coords(GeoPoint(25.2048, 55.2708)) }, layer.attribution, offline = true) {}
            }
        }
        h.start()
        val wrong = mutableListOf<String>()
        for (top in listOf(false, true)) for (theme in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) for (l in listOf("en", "ar")) for ((name, colour) in listOf("white" to Color.White, "black" to Color.Black)) for (m in MapLayer.entries) {
            if (top && m != MapLayer.SATELLITE) continue // (the head is the same over both)
            head = top; h.theme = theme; h.language = l; map = colour; layer = m
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(bmp))
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val laid = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
                val r = laid.firstOrNull() ?: continue
                val at = "$theme, $l, $name map, ${m.name}: \"${r.layoutInput.text.text.take(28)}\""
                // What is drawn beside the text, a dp and a half from its box, half way down.
                val b = n.boundsInWindow; val y = b.center.y.toInt(); val off = (1.5f * rule.density.density).toInt()
                for (x in listOf(b.left.toInt() - off, b.right.toInt() + off)) {
                    val ground = Color(bmp.getPixel(x.coerceIn(0, bmp.width - 1), y))
                    val ratio = SkyPalette.contrast(r.layoutInput.style.color.compositeOver(ground).toArgb(), ground.toArgb())
                    if (ratio < 4.5) wrong += "$at ${"%.1f".format(ratio)} to 1"
                }
            }
            if (m == MapLayer.SATELLITE) h.shot("map${if (top) "head" else "foot"}_${theme.name.lowercase()}_${l}_$name")
        }
        assertEquals("over the map:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
