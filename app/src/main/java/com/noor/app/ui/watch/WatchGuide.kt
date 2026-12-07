package com.noor.app.ui.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.GlassCard
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.rememberAppFormatter
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.SectionHeader
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme

/**
 * How to put Minhad on the watch (0.32), a page of the app. The owner: "I don't want any button in my app to take you
 * to an outside link ... GitHub is private, that doesn't make sense." Until 0.31 "How to put Minhad on your watch" and
 * "Open the install guide" opened docs/INSTALL.md on GitHub in the browser. Here the same steps (docs/INSTALL.md,
 * "Watch"), said for someone who has never used a computer's command window, each with a picture in the app's style:
 * the signs on their small skies as in every list ([IconTileLook]), and at the top a phone and a watch joined.
 */
@Composable
fun WatchGuideScreen(contentPadding: PaddingValues, onBack: () -> Unit) {
    val c = NoorTheme.colors
    val f = rememberAppFormatter()
    val context = LocalContext.current
    NoorPage(stringResource(R.string.guide_title), contentPadding, onBack = onBack, spacing = 16.dp) {
        PhoneAndWatch(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = context.getString(R.string.guide_picture_desc) })
        Text(stringResource(R.string.guide_lead), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
        SectionHeader(stringResource(R.string.guide_steps), Modifier.padding(top = 8.dp))

        val noStore = stringResource(R.string.watch_no_store)
        GuideStep(f.number(1), Icons.Rounded.Bluetooth, Tints.Blue, stringResource(R.string.guide_pair_title), stringResource(R.string.guide_pair_body)) {
            NoorButton(stringResource(R.string.watch_get_companion, WatchCompanion.forPhone().appName), { openWearableInStore(context, noStore) }, Modifier.padding(top = 12.dp), kind = ButtonKind.Tonal, compact = true)
        }
        GuideStep(f.number(2), Icons.Rounded.DeveloperMode, Tints.Graphite, stringResource(R.string.guide_dev_title), stringResource(R.string.guide_dev_body))
        GuideStep(f.number(3), Icons.Rounded.Wifi, Tints.Teal, stringResource(R.string.guide_wifi_title), stringResource(R.string.guide_wifi_body)) {
            Text(stringResource(R.string.guide_wifi_pair), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
        GuideStep(f.number(4), Icons.Rounded.Download, Tints.Purple, stringResource(R.string.guide_files_title), null) {
            Bullet(stringResource(R.string.guide_files_watch))
            Bullet(stringResource(R.string.guide_files_tools))
        }
        GuideStep(f.number(5), Icons.Rounded.Computer, Tints.Indigo, stringResource(R.string.guide_send_title), stringResource(R.string.guide_send_body)) {
            Text(stringResource(R.string.guide_send_example), style = FootnoteStyle, color = c.textMuted, modifier = Modifier.padding(top = 8.dp))
            Commands(listOf("adb pair 192.168.1.20:41235 482916", "adb connect 192.168.1.20:37099", "adb install Noor-watch.apk"))
            Text(stringResource(R.string.guide_send_note), style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
        GuideStep(f.number(6), Icons.Rounded.Watch, Tints.Gold, stringResource(R.string.guide_open_title), stringResource(R.string.guide_open_body))

        Text(stringResource(R.string.guide_after), style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
        Text(stringResource(R.string.guide_play), style = FootnoteStyle, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
        NoorButton(stringResource(R.string.guide_done), onBack, Modifier.fillMaxWidth().padding(top = 8.dp), kind = ButtonKind.Tonal)
    }
}

/** One step: its sign on a small sky with its number, its title, what to do, and anything that goes with it. */
@Composable
private fun GuideStep(n: String, icon: ImageVector, tint: Color, title: String, body: String?, extra: @Composable () -> Unit = {}) {
    val c = NoorTheme.colors
    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            // (The gold badge numbers the step; TalkBack hears "Step 1".)
            val step = stringResource(R.string.guide_step_of, n)
            Box(Modifier.semantics { contentDescription = step }) { StepSign(icon, tint, n) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
                    modifier = Modifier.padding(top = 10.dp).semantics { heading() })
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
                extra()
            }
        }
    }
}

/** A sign 48 dp across on its small sky (as [com.noor.app.ui.settings.IconTile], larger), and its number in a badge. */
@Composable
private fun StepSign(icon: ImageVector, tint: Color, n: String) {
    val look = remember(tint) { IconTileLook.of(tint) }
    val c = NoorTheme.colors
    Box(Modifier.size(52.dp)) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
                drawCircle(Color.White.copy(alpha = 0.16f), r, center, style = Stroke(1.dp.toPx()))
            }
            Icon(icon, null, tint = look.glyph, modifier = Modifier.size(26.dp))
        }
        Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(c.goldFill), contentAlignment = Alignment.Center) {
            Text(n, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp), color = c.onGold)
        }
    }
}

@Composable
private fun Bullet(text: String) {
    val c = NoorTheme.colors
    Row(Modifier.padding(top = 8.dp)) {
        Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(c.gold))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
    }
}

/** What is typed on the computer: left to right in every language, in a fixed-width face, on a dark slate. */
@Composable
private fun Commands(lines: List<String>) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0F17))
                .horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (l in lines) Text(l, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp), color = Color(0xFFE8E2D2), softWrap = false)
        }
    }
}

/**
 * The page's picture: a phone and a round watch, joined by a dotted arc, the crescent on both screens; in Minhad's gold
 * on the page's glass. Drawn, so it is sharp at any size and follows the theme.
 */
@Composable
private fun PhoneAndWatch(modifier: Modifier) {
    val c = NoorTheme.colors
    val gold = c.gold
    val line = c.textSecondary
    val glass = c.glassRaised
    Canvas(modifier) {
        val h = size.height
        val cx = size.width / 2f
        // The phone, left of centre.
        val pw = h * 0.46f; val ph = h * 0.86f
        val px = cx - h * 0.95f; val py = (h - ph) / 2f
        drawRoundRect(glass, Offset(px, py), Size(pw, ph), CornerRadius(pw * 0.18f))
        drawRoundRect(line.copy(alpha = 0.7f), Offset(px, py), Size(pw, ph), CornerRadius(pw * 0.18f), style = Stroke(2.dp.toPx()))
        drawRoundRect(line.copy(alpha = 0.5f), Offset(px + pw * 0.38f, py + ph * 0.04f), Size(pw * 0.24f, ph * 0.025f), CornerRadius(ph))
        crescent(Offset(px + pw / 2f, py + ph * 0.42f), pw * 0.2f, gold)
        // The watch, right of centre: straps, case, screen.
        val wr = h * 0.27f; val wc = Offset(cx + h * 0.72f, h / 2f)
        drawRoundRect(line.copy(alpha = 0.35f), Offset(wc.x - wr * 0.62f, wc.y - wr * 1.75f), Size(wr * 1.24f, wr * 3.5f), CornerRadius(wr * 0.4f))
        drawCircle(Color.Black, wr * 1.08f, wc)
        drawCircle(line.copy(alpha = 0.75f), wr * 1.08f, wc, style = Stroke(2.dp.toPx()))
        drawArc(gold, -90f, 250f, false, Offset(wc.x - wr * 0.9f, wc.y - wr * 0.9f), Size(wr * 1.8f, wr * 1.8f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        crescent(wc, wr * 0.38f, gold)
        // The link between them.
        val a = Offset(px + pw + 10.dp.toPx(), h / 2f); val b = Offset(wc.x - wr * 1.08f - 10.dp.toPx(), h / 2f)
        drawLine(gold.copy(alpha = 0.8f), a, b, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx())))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.crescent(at: Offset, r: Float, color: Color) {
    val p = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, r)) }
    val cut = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(at.x + r * 0.42f, at.y - r * 0.22f), r * 0.86f)) }
    drawPath(androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p, cut), color)
}
