package com.noor.app.ui.support

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.support.Support
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Page
import com.noor.app.ui.components.glassEdge
import com.noor.app.ui.components.pressScale
import com.noor.app.ui.components.withTick
import com.noor.app.ui.onboarding.SignTile
import com.noor.app.ui.settings.Tints
import com.noor.app.ui.theme.NoorTheme

/**
 * The one card that mentions support (0.34), as the suggestions at the top of an iPhone's Settings: a pane of glass
 * under the place's card on Settings' first page, with the sign, two plain lines, where it leads, and a way to close
 * it. Not a dialog, not a notification, nothing over the page: a touch on it opens the Support page, a touch on its
 * cross closes it for good. When it may be there at all is [com.noor.app.support.SupportAsk]'s to say.
 */
@Composable
fun SupportCard(onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val source = remember { MutableInteractionSource() }
    val action = stringResource(R.string.support_title)
    val dismiss = stringResource(R.string.support_card_dismiss)
    Box(
        modifier.fillMaxWidth().pressScale(source, 0.985f).clip(shape).background(c.glassRaised).glassEdge(shape, c.glassEdge, c.glassEdgeLow)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClickLabel = action, onClick = withTick(onOpen)),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 14.dp, end = 48.dp)) {
            SignTile(rememberVectorPainter(Icons.Rounded.Favorite), Tints.Pink, 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.support_card_title), color = c.textPrimary, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                Text(stringResource(R.string.support_card_body), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(action, color = c.goldText, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.goldText, modifier = Modifier.padding(start = 2.dp).size(18.dp))
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = dismiss, onClick = withTick(onDismiss))
                .semantics { contentDescription = dismiss },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, null, tint = c.textMuted, modifier = Modifier.size(18.dp)) }
    }
}

/**
 * Where the card stands on Settings' first page, under the place's card. Whether it is there is decided once, as the
 * page is first drawn, from what is already in memory ([Support.cardDue]): it is there from the first frame or not at
 * all, and never appears under the finger. Closed (its cross, or followed), it folds away and never returns. Takes no
 * room at all when there is no card.
 */
@Composable
fun SupportCardSlot(settings: AppSettings, onOpen: () -> Unit) {
    val context = LocalContext.current
    var shown by remember {
        mutableStateOf(Support.cardDue(context, settings, (context.applicationContext as? NoorApplication)?.container?.timetables))
    }
    LaunchedEffect(Unit) { if (shown) Support.cardShown(context) }
    val motion = LocalAmbientMotion.current
    AnimatedVisibility(shown, enter = androidx.compose.animation.EnterTransition.None,
        exit = shrinkVertically(tween(if (motion) 320 else 0)) + fadeOut(tween(if (motion) 180 else 0))) {
        Column {
            Spacer(Modifier.height(Page.GroupGap))
            SupportCard(onOpen = { shown = false; Support.cardClosed(context); onOpen() }, onDismiss = { shown = false; Support.cardClosed(context) })
        }
    }
}
