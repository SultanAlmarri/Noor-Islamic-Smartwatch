package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.onboarding.DayClock
import com.noor.app.ui.onboarding.MinhadMark
import com.noor.app.ui.onboarding.SmokedGlass
import com.noor.app.ui.onboarding.WelcomeDay
import com.noor.app.ui.onboarding.WelcomeSky
import com.noor.app.ui.onboarding.stageLayout
import com.noor.app.ui.theme.Kufi
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky
import com.noor.prayer.Prayer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * The welcome of 0.33, before it was built: two of the three ideas it was chosen from, sketched as pictures to be put
 * beside the one that was built (docs/WELCOME_033_NOTES.md; that one is drawn by `WelcomeDesignTest`). To
 * build/design/welcome_concepts.
 *
 * - **B, "the Earth's edge"**: 0.25's own picture (the planet's edge at first light) kept, with the Sun's path drawn
 *   over the edge and the words in the sky as before.
 * - **C, "written on the sky"**: the home screen's sky filling the screen, the words written on it above the arch as
 *   the home screen's own header is, the buttons on glass.
 *
 * Sketches: fixed pictures, nothing behind them works.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class WelcomeConceptsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var shown by mutableIntStateOf(0)
    private val dir = File("build/design/welcome_concepts")

    @Test fun theConcepts() {
        dir.mkdirs()
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) {
                    Box(Modifier.fillMaxSize().clipToBounds()) {
                        when (shown) {
                            0 -> EarthEdge(0, "Prayer times from\nthe sky above you", null, "Continue", null)
                            1 -> EarthEdge(1, "Prayer times for\nwhere you are", "Minhad uses your location to work out your prayer times. Your location is never sent to Minhad.", "Use my location", "Choose a city instead")
                            2 -> EarthEdge(2, "Hear the Adhan\nat each prayer", "Change it any time on the Adhan tab.", "Turn on the Adhan", "Not now")
                            3 -> OnTheSky(WelcomeDay.still, "Prayer times from\nthe sky above you", null, "Continue", null, 0)
                            4 -> OnTheSky(WelcomeDay.morning, "Prayer times for\nwhere you are", "Minhad uses your location to work out your prayer times. Your location is never sent to Minhad.", "Use my location", "Choose a city instead", 1)
                            else -> OnTheSky(WelcomeDay.evening, "Hear the Adhan\nat each prayer", "Change it any time on the Adhan tab.", "Turn on the Adhan", "Not now", 2)
                        }
                    }
                }
            }
        }
        for ((i, name) in listOf("B_edge_0_cover", "B_edge_1_place", "B_edge_2_adhan", "C_onsky_0_cover", "C_onsky_1_place", "C_onsky_2_adhan").withIndex()) {
            shown = i; rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val shade = Shadow(Color(0x66000820), Offset(0f, 1f), 10f)

    @Composable private fun Buttons(primary: String, secondary: String?, modifier: Modifier = Modifier) {
        Column(modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(NightColors.goldFill), contentAlignment = Alignment.Center) {
                Text(primary, color = NightColors.onGold, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp))
            }
            Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { if (secondary != null) Text(secondary, color = NightColors.goldText, style = MaterialTheme.typography.titleMedium) }
        }
    }

    /** B: the Earth's edge at first light, the day's path over it. */
    @Composable private fun EarthEdge(step: Int, title: String, body: String?, primary: String, secondary: String?) {
        Box(Modifier.fillMaxSize().drawBehind {
            val w = size.width; val h = size.height
            val cy = h * 0.74f
            val warm = listOf(Color(0xFF51407F), Color(0xFFDB8E70), Color(0xFFF8C078))[step]
            drawRect(Brush.verticalGradient(0f to Color(0xFF050920), 0.45f to Color(0xFF122058), 0.86f to Color(0xFF28307E), 1f to warm, startY = 0f, endY = cy))
            // The day's path over the edge, and the prayers on it.
            val top = h * 0.36f
            val path = Path()
            for (i in 0..100) { val u = i / 100f; val x = w * (0.14f + 0.72f * u); val y = cy - (cy - top) * sin(PI.toFloat() * u); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            drawPath(path, Color.White.copy(alpha = 0.4f), style = Stroke(1.5.dp.toPx()))
            for (u in listOf(0f, 0.5f, 0.72f, 1f)) drawCircle(Color.White, 3.25.dp.toPx(), Offset(w * (0.14f + 0.72f * u), cy - (cy - top) * sin(PI.toFloat() * u)))
            val su = listOf(0.80f, 0.24f, 0.93f)[step]
            val sun = Offset(w * (0.14f + 0.72f * su), cy - (cy - top) * sin(PI.toFloat() * su))
            drawCircle(Brush.radialGradient(listOf(Sky.SunGlow.copy(alpha = 0.6f), Color.Transparent), sun, 54.dp.toPx()), 54.dp.toPx(), sun)
            drawCircle(Sky.SunCore, 8.dp.toPx(), sun)
            val r = w * 1.7f
            drawCircle(Color(0xFFFFE9C4).copy(alpha = 0.7f), r + 1.5.dp.toPx(), Offset(w / 2f, cy + r))
            drawCircle(Brush.verticalGradient(0f to Color(0xFF14143A), 1f to Color(0xFF05061A), startY = cy, endY = cy + 200.dp.toPx()), r, Offset(w / 2f, cy + r))
        }) {
            Column(Modifier.fillMaxWidth().padding(top = 64.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (step == 0) { MinhadMark(48.dp); Text("منهاد", style = MaterialTheme.typography.displayMedium.copy(fontFamily = Kufi, fontSize = 40.sp), color = Sky.GoldOnSky); Spacer(Modifier.height(12.dp)) }
                Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 38.sp), color = Color.White, textAlign = TextAlign.Center)
                if (body != null) { Spacer(Modifier.height(10.dp)); Text(body, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp), color = Color(0xE0FFFFFF), textAlign = TextAlign.Center) }
            }
            Buttons(primary, secondary, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        }
    }

    /** C: the home screen's sky all over, the words written on it. */
    @Composable private fun OnTheSky(moment: Double, title: String, body: String?, primary: String, secondary: String?, step: Int) {
        val clock = remember(moment) { DayClock(moment) }
        Box(Modifier.fillMaxSize().background(NightColors.background)) {
            Box(Modifier.fillMaxWidth().height(700.dp)) {
                WelcomeSky(clock, stageLayout(360f / 700f, 560f / 700f, 610f / 700f), NightColors.background, "", { it.en }, Modifier.fillMaxSize(), beacon = { if (step == 1) 1f else 0f })
                Column(Modifier.fillMaxWidth().padding(top = 72.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (step == 0) { MinhadMark(48.dp); Text("منهاد", style = MaterialTheme.typography.displayMedium.copy(fontFamily = Kufi, fontSize = 40.sp, shadow = shade), color = Sky.GoldOnSky); Spacer(Modifier.height(12.dp)) }
                    Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 38.sp, shadow = shade), color = Color.White, textAlign = TextAlign.Center)
                    if (body != null) { Spacer(Modifier.height(10.dp)); Text(body, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp, shadow = shade), color = Color.White, textAlign = TextAlign.Center) }
                }
                if (step == 2) Box(Modifier.align(Alignment.TopCenter).padding(top = 440.dp).size(76.dp).clip(CircleShape).background(SmokedGlass).border(1.dp, Color.White.copy(alpha = 0.34f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), verticalArrangement = Arrangement.Bottom) { Buttons(primary, secondary) }
        }
    }
}
