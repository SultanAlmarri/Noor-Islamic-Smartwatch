package com.noor.app.ui.watch.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.noor.app.ui.components.pressScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.WatchCase
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.FaceDesign

/**
 * Minhad Studio on the Watch page (0.18), and since 0.25 the page's one watch: the user's own face in a watch's case,
 * drawn by the very renderer the watch draws it with, so it shows this moment's time, today's date and the next
 * prayer, in the language of the app. Under it, whether the watch is showing it now ([showing]: the watch says so
 * itself) or what the Studio is, and the way into the editor. The watch itself opens the editor too.
 *
 * 0.35 (the owner: "it's not obvious that I have to click the watch face in order to go to the editor. I want it more
 * intuitive"), after Apple's Watch app, where the face stands with its name and "Edit" under it:
 * - the watch shows that it can be touched: a gold pencil on its case, and, while it is pressed, it gives and a gold ring
 *   lights round its screen;
 * - a touch on it, or on **Edit face**, opens the editor on this very face ([onEdit]), not the gallery first;
 * - the face's own name stands under it ("Horizon"), with Minhad Studio and whether the watch shows it;
 * - **All faces** opens the gallery of every face ([onOpen]).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StudioCard(
    design: FaceDesign, config: WatchConfig?, showing: Boolean, glow: Color? = null, compact: Boolean = false, onOpen: () -> Unit,
    onEdit: () -> Unit = onOpen,
) {
    val c = NoorTheme.colors
    val edit = stringResource(R.string.watch_edit_face)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val ring by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, androidx.compose.animation.core.tween(if (pressed) 90 else 260), label = "ring")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val diameter = if (compact) 150.dp else 196.dp
        // (The watch gives under the finger, as the app's buttons do; no ripple: its square would show round the case.)
        Box(
            Modifier.pressScale(source, 0.97f).clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = edit, onClick = onEdit),
            contentAlignment = Alignment.Center,
        ) {
            WatchCase(diameter = diameter, glow = glow) {
                FaceCanvas(design, config, false, Modifier.fillMaxSize(), deviceArabic = isArabicUi(), description = stringResource(R.string.studio_preview_desc))
                // Pressed: a gold ring round the screen, as a chosen face is ringed in the gallery.
                val gold = c.goldFill
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    if (ring > 0.01f) drawCircle(gold.copy(alpha = ring), size.minDimension / 2f - 2.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
            }
            // The pencil on the case, at half past four (its crowns are on the other side of three o'clock).
            val badge = if (compact) 34.dp else 42.dp
            val off = (diameter + 28.dp) / 2 * 0.62f
            Box(
                Modifier.offset(x = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -off else off, y = off)
                    .size(badge).shadow(6.dp, CircleShape).clip(CircleShape).background(c.goldFill).border(2.dp, Color(0xFF07080B), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Edit, null, tint = c.onGold, modifier = Modifier.size(badge * 0.5f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(designName(design), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary,
            textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() })
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // (As a connected watch is marked: a green dot, the words in the page's own quiet colour.)
            if (showing) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.success))
                Spacer(Modifier.width(6.dp))
            }
            Text(if (showing) stringResource(R.string.studio_status_showing) else stringResource(R.string.studio_title), style = FootnoteStyle, color = c.textSecondary)
        }
        // (0.32) The phone's picture shows sample heart rate and steps; it says so.
        if (design.usesHealth) Text(stringResource(R.string.studio_health_sample), style = FootnoteStyle, color = c.goldText, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 340.dp).padding(horizontal = 16.dp, vertical = 2.dp))
        // (Tonal: the page's one filled button belongs to the set-up step that waits, when one does. [compact], while the
        // watch is set up: the picture, its name and one quiet button.)
        if (!compact) androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NoorButton(edit, onEdit, kind = ButtonKind.Tonal, icon = Icons.Rounded.Edit)
            NoorButton(stringResource(R.string.watch_all_faces), onOpen, kind = ButtonKind.Plain, icon = Icons.Rounded.GridView)
        }
        else NoorButton(stringResource(R.string.studio_card_open), onEdit, Modifier.padding(top = 4.dp), kind = ButtonKind.Plain, icon = Icons.Rounded.Edit, compact = true)
    }
}
