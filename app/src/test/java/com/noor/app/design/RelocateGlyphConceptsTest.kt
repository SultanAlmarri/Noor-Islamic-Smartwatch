package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.today.Locate
import com.noor.app.ui.today.LocateButton
import com.noor.testing.steadyComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (0.34) The locate button's sign, three ways, on the sky's three kinds of colour (noon, dusk, night), still and while
 * searching: a dot inside a turning arrow (chosen: "where am I, again"), the crosshair of maps ("find me", which says
 * nothing of a refresh), and the arrow of a location (already in the capsule, after the name, for "follows the
 * phone"): build/design/relocate/concepts.png, only with -Pdrawings (app/test-drawings.txt). And the chosen one turning,
 * frame by frame (a quarter second apart): relocate/spin_*.png, [RelocateGlyphTurnsDesignTest]. Software renders.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
abstract class RelocateGlyphDrawings(private val comparison: Boolean) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun concepts() {
        File("build/design/relocate").mkdirs()
        val h = RenderHarness(rule)
        var spinning by mutableStateOf(false)
        h.screen = {
            Column(Modifier.fillMaxSize().padding(top = 40.dp)) {
                if (comparison) for ((label, sky) in listOf("noon" to listOf(Color(0xFF2F6FB0), Color(0xFF8DB7DE)), "dusk" to listOf(Color(0xFF3B3F78), Color(0xFFE59A6B)), "night" to listOf(Color(0xFF060B1A), Color(0xFF16213A)))) {
                    Row(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(sky)), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        for (g in Locate.Glyph.entries) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row { LocateButton(false, {}, glyph = g); LocateButton(true, {}, glyph = g) }
                            Text("${g.name.lowercase()} · $label", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFF2F6FB0)), contentAlignment = Alignment.Center) {
                    LocateButton(spinning, {})
                }
            }
        }
        h.start()
        if (comparison) { h.shot("relocate/concepts"); return }
        h.ambient = true; spinning = true
        rule.mainClock.autoAdvance = false
        for (i in 0 until 4) { rule.mainClock.advanceTimeBy(250); h.frame("relocate/spin_${i * 250}ms") }
        rule.mainClock.autoAdvance = true
    }
}

class RelocateGlyphConceptsTest : RelocateGlyphDrawings(comparison = true)
class RelocateGlyphTurnsDesignTest : RelocateGlyphDrawings(comparison = false)
