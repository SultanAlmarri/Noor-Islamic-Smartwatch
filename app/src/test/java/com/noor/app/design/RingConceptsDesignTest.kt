package com.noor.app.design

import com.noor.prayer.text.Langs
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.alerts.AdhanService
import com.noor.app.adhan.AdhanScreen
import com.noor.app.adhan.RingPhase
import com.noor.app.adhan.RingScreen
import com.noor.app.adhan.RingSky
import com.noor.app.adhan.ringUi
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.theme.Tabular
import com.noor.prayer.Prayer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * (0.33) The three ways the ringing screen could have gone, each as a picture of the same two moments (the Adhan of
 * Fajr with a minute played, and an alarm 25 minutes before Fajr), side by side, to choose between them
 * (docs/RING_033_NOTES.md, "The concepts"). A, "the Earth's edge", is the screen as built; B, "the ring", and C, "the
 * player", are sketches kept here only so the choice can be seen again: they are not in the app.
 * Pictures: build/design/ring/concept_*.png. Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h940dp-xhdpi")
class RingConceptsDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun concepts() {
        val h = RingShots(rule)
        val fajr = RingSky.of(-18.0, false)
        val night = RingSky.of(-23.5, false)
        h.start()
        val pictures = mutableMapOf<String, android.graphics.Bitmap>()
        for (alarm in listOf(false, true)) {
            val tag = if (alarm) "alarm" else "adhan"
            h.screen = {
                if (alarm) AdhanScreen(AdhanService.Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), {}, {}, {}, "4:47" to "AM", sun = -23.5 to false)
                else RingScreen(ringUi(AdhanService.Playing("Time for Fajr", "5:12 AM · Dubai", 0L, prayer = Prayer.FAJR), Langs.EN, ZoneId.of("Asia/Dubai"), fajr, "Makkah"),
                    RingPhase.RINGING, { "5:12" to "AM" }, {}, {}, {}, {}, progress = { 0.31f }, remaining = { "2:41" })
            }
            pictures["a_$tag"] = h.shot("concept_a_edge_$tag")
            h.screen = { ConceptRing(if (alarm) night else fajr, alarm) }
            pictures["b_$tag"] = h.shot("concept_b_ring_$tag")
            h.screen = { ConceptPlayer(if (alarm) night else fajr, alarm) }
            pictures["c_$tag"] = h.shot("concept_c_player_$tag")
        }
        h.sheet("concepts_adhan", listOf(pictures["a_adhan"]!!, pictures["b_adhan"]!!, pictures["c_adhan"]!!))
        h.sheet("concepts_alarm", listOf(pictures["a_alarm"]!!, pictures["b_alarm"]!!, pictures["c_alarm"]!!))
        assertTrue(h.saved.size == 8)
    }
}

/** Concept B, "the ring": the sound as a ring in the middle of the page that fills as it plays, with plain buttons. */
@Composable
private fun ConceptRing(sky: RingSky, alarm: Boolean) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to sky.top, 0.6f to sky.mid, 1f to sky.low))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(72.dp))
            Text(if (alarm) "4:47 AM" else "5:12 AM", style = MaterialTheme.typography.titleLarge.merge(Tabular), color = Sky.OnSkySecondary)
            Spacer(Modifier.height(64.dp))
            Box(Modifier.size(248.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(0f to Sky.GoldOnSky.copy(alpha = 0.30f), 0.7f to Sky.GoldOnSky.copy(alpha = 0.06f), 1f to Color.Transparent))
                    val w = 5.dp.toPx(); val inset = 14.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(w))
                    if (!alarm) drawArc(Sky.GoldOnSky, -90f, 360f * 0.31f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (alarm) "Alarm" else "Fajr", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp, fontWeight = FontWeight.SemiBold), color = Sky.OnSky)
                    Text(if (alarm) "25 minutes before Fajr" else "Makkah · −2:41", style = MaterialTheme.typography.bodyLarge.merge(Tabular), color = Sky.OnSkySecondary)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(if (alarm) "Fajr 5:12 AM · Dubai" else "Dubai", style = MaterialTheme.typography.bodyLarge, color = Sky.OnSkySecondary)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Pill(if (alarm) "Stop" else "Hide", false, Modifier.weight(1f))
                Pill(if (alarm) "Snooze 10 min" else "Stop", true, Modifier.weight(1f))
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** Concept C, "the player": the sky over dunes, the clock as on a lock screen, and what sounds on a card as a player shows a song. */
@Composable
private fun ConceptPlayer(sky: RingSky, alarm: Boolean) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to sky.top, 0.45f to sky.mid, 0.72f to sky.low, 1f to sky.low))) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * 0.70f
            fun dune(at: Float, lift: Float, c: Color) = drawPath(Path().apply {
                moveTo(0f, y + at); cubicTo(size.width * 0.3f, y + at - lift, size.width * 0.55f, y + at + lift * 0.6f, size.width, y + at - lift * 0.4f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }, c)
            dune(0f, 26.dp.toPx(), sky.earthTop); dune(34.dp.toPx(), -18.dp.toPx(), sky.earthFoot)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(84.dp))
            Text(if (alarm) "ALARM" else "ADHAN", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp), color = Sky.GoldOnSky)
            Text(if (alarm) "4:47" else "5:12", style = MaterialTheme.typography.displayLarge.merge(Tabular).copy(fontSize = 96.sp, fontWeight = FontWeight.Light), color = Sky.OnSky)
            Text(if (alarm) "25 minutes before Fajr" else "Fajr · Dubai", style = MaterialTheme.typography.headlineSmall, color = Sky.OnSky)
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(28.dp)).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (alarm) "Alarm sound" else "Makkah", style = MaterialTheme.typography.titleMedium, color = Sky.OnSky)
                        Text(if (alarm) "Fajr 5:12 AM" else "Adhan", style = MaterialTheme.typography.bodyMedium, color = Sky.OnSkySecondary)
                    }
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF141824))) }
                }
                if (!alarm) {
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) { Box(Modifier.fillMaxWidth(0.31f).height(4.dp).clip(CircleShape).background(Sky.GoldOnSky)) }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("1:12", style = MaterialTheme.typography.labelMedium.merge(Tabular), color = Sky.OnSkySecondary, modifier = Modifier.weight(1f))
                        Text("−2:41", style = MaterialTheme.typography.labelMedium.merge(Tabular), color = Sky.OnSkySecondary)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Pill(if (alarm) "Snooze 10 min" else "Hide and keep playing", alarm, Modifier.fillMaxWidth())
            Spacer(Modifier.height(36.dp))
        }
    }
}

@Composable
private fun Pill(text: String, gold: Boolean, modifier: Modifier) {
    Box(modifier.height(60.dp).clip(CircleShape).background(if (gold) Sky.GoldOnSky else Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = if (gold) Color(0xFF1C1407) else Sky.OnSky, maxLines = 1)
    }
}
