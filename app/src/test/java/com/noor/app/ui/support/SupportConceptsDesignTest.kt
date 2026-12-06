package com.noor.app.ui.support

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.data.Numerals
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.SupportUi
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.TonalColors
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.SettingsDivider
import com.noor.app.ui.settings.SettingsSection
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * (0.34) The three ideas for the Support page that were drawn and compared before one was built (the design brief:
 * "2–3 distinct concepts as real renders ... choose one, say why"; docs/SUPPORT_034_NOTES.md has the comparison).
 * A: a list of named tips with a price at the end of each row, as most tip jars are. B: the amounts alone, as large
 * panes of glass, one touch each (the one built: [SupportPage]). C: one amount at a time on the Sun's arch, chosen by
 * moving the Sun, and a button. A and C are sketches kept here so the comparison can be drawn again; they are not in
 * the app.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SupportConceptsDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun concepts() {
        val r = SupportRender(rule)
        r.start()
        r.open { pad -> ConceptList(pad) }; r.save("concept_a_list")
        r.open { pad -> SupportPage(SupportUi(SupportUi.Phase.READY, FakeSupportStore.aed()), Numerals.WESTERN, pad, {}, {}, {}) }; r.save("concept_b_amounts")
        r.open { pad -> ConceptArch(pad) }; r.save("concept_c_arch")
    }
}

private val Prices = FakeSupportStore.aed().map { it.price }

@Composable
private fun Head() {
    val c = NoorTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SupportHeart(false, { 1f }, { 1f })
        Spacer(Modifier.height(20.dp))
        Text("Minhad is free", color = c.textPrimary, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(10.dp))
        Text("No ads and no subscriptions. Everything in it is yours to use. If Minhad has become part of your day, you can support its development.",
            color = c.textSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
    }
}

@Composable
private fun Note() = Text("A one-time payment through Google Play. It unlocks nothing, and it is not a charitable donation.", style = FootnoteStyle,
    color = NoorTheme.colors.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))

/** A: the tip jar most apps have. A grouped list, a name for each tip, its price in a capsule at the row's end. */
@Composable
private fun ConceptList(pad: PaddingValues) {
    val c = NoorTheme.colors
    val names = listOf("A small thank-you", "A kind thank-you", "A generous thank-you", "A big thank-you", "A huge thank-you", "An extraordinary thank-you")
    NoorPage("Support Minhad", pad, onBack = {}, spacing = 28.dp) {
        Head()
        SettingsSection("") {
            names.forEachIndexed { i, n ->
                if (i > 0) SettingsDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (i == 1) c.goldFill else TonalColors.fill(c)).padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text(Prices[i], style = MaterialTheme.typography.labelLarge.merge(Tabular).copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = if (i == 1) c.onGold else c.textPrimary)
                    }
                }
            }
        }
        Note()
    }
}

/** C: Minhad's own picture. One amount at a time on the Sun's arch; moving the Sun (or − and +) chooses; a button gives. */
@Composable
private fun ConceptArch(pad: PaddingValues) {
    val c = NoorTheme.colors
    val chosen = 2
    NoorPage("Support Minhad", pad, onBack = {}, spacing = 24.dp) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Minhad is free", color = c.textPrimary, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            Text("No ads and no subscriptions. If Minhad has become part of your day, you can support its development.",
                color = c.textSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
        }
        Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxWidth().height(250.dp)) {
                val cx = size.width / 2f; val base = size.height * 0.80f
                val rx = size.width * 0.44f; val ry = size.height * 0.62f
                fun at(i: Int): Offset { val a = PI * (1.0 - (i + 0.5) / 6.0); return Offset(cx + (rx * cos(a)).toFloat(), base - (ry * sin(a)).toFloat()) }
                val path = androidx.compose.ui.graphics.Path().apply {
                    for (k in 0..60) { val a = PI * (1.0 - k / 60.0); val p = Offset(cx + (rx * cos(a)).toFloat(), base - (ry * sin(a)).toFloat()); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                }
                drawPath(path, Color.White.copy(alpha = 0.30f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx()))))
                drawLine(Color.White.copy(alpha = 0.18f), Offset(cx - rx - 12.dp.toPx(), base), Offset(cx + rx + 12.dp.toPx(), base), 1.dp.toPx())
                for (i in 0 until 6) if (i != chosen) drawCircle(Color.White.copy(alpha = 0.55f), 4.dp.toPx(), at(i))
                val sun = at(chosen)
                drawCircle(Brush.radialGradient(listOf(Color(0x66E3C27E), Color.Transparent), sun, 46.dp.toPx()), 46.dp.toPx(), sun)
                drawCircle(Color(0xFFF6E7C4), 15.dp.toPx(), sun)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 66.dp)) {
                Text(Prices[chosen], color = c.textPrimary, style = MaterialTheme.typography.displayMedium.merge(Tabular).copy(fontSize = 40.sp, fontWeight = FontWeight.Light))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for (icon in listOf(Icons.Rounded.Remove, Icons.Rounded.Add)) Box(Modifier.size(48.dp).clip(CircleShape).background(TonalColors.fill(c)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }
        NoorButton("Give ${Prices[chosen]}", {}, Modifier.fillMaxWidth())
        Note()
    }
}
