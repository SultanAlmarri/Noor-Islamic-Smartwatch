package com.noor.app.ui.watch.studio

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.face.FaceDesign

/** The watch as the phone sees it now: in reach or not (null: not known yet), and its name. */
data class WatchLink(val connected: Boolean? = null, val name: String? = null)

/**
 * Where a design stands with the watch, for the one who is looking at [StudioSendBar] (0.33). One of these, always:
 * the button and the line over it are made from it and from nothing else, so what the page says about the watch is said
 * in one place. [StudioStatus] is what the watch reported; this adds what the phone knows (a watch in reach or none, a
 * send under way, changes made since) and which design is being looked at.
 */
enum class SendState {
    /** Nothing to say: a watch is there (or not known yet) and this design has not been sent. */
    READY,
    /** No watch in reach: sending still works, it arrives when the watch connects. */
    NO_WATCH,
    /** The design was sent and has been changed since. */
    CHANGED,
    SENDING,
    /** Sent, the watch has not answered yet. */
    SENT,
    /** The watch shows this very design. */
    SHOWING,
    /** The watch has it but shows another face: one step, on the watch. */
    PICK,
    UPDATE, UPDATE_LEVEL, ALLOW_HEALTH, UNSUPPORTED, FAILED,
    /** 0.35: changes go to the watch by themselves, and the watch shows the latest. */
    LIVE,
    /** 0.35: live, and the latest change is on its way (or the watch has not said yet that it has it). */
    LIVE_SYNCING,
}

/** (0.35) The states in which the watch shows the design (or follows it live): the button is the quiet "On your watch". */
private val onWatch = setOf(SendState.SHOWING, SendState.LIVE, SendState.LIVE_SYNCING)

/** The watch as the Studio's page needs it. */
fun watchLink(w: com.noor.app.data.WatchSetupState?): WatchLink =
    if (w == null) WatchLink() else WatchLink(w.connected.isNotEmpty(), w.connected.firstOrNull()?.name?.takeIf { it.isNotBlank() })

/** [shown]: the design the button would send (the gallery's page, or the one being customised, which is [StudioState.design]). */
fun sendState(s: StudioState, shown: FaceDesign, status: StudioStatus, link: WatchLink): SendState {
    val none = if (link.connected == false) SendState.NO_WATCH else SendState.READY
    return when {
        s.sending -> SendState.SENDING
        status == StudioStatus.FAILED -> SendState.FAILED
        status == StudioStatus.UNSUPPORTED -> SendState.UNSUPPORTED
        // Another design than the one in use: what the watch said was about that one, not this.
        shown != s.design -> none
        // (0.35) Live: said quietly, the dot green once the watch has said it shows the latest change. (What needs the
        // user, heart rate to allow, an update, is said as before.)
        s.live && status != StudioStatus.ALLOW_HEALTH && status != StudioStatus.UPDATE_LEVEL && (s.liveSending || s.sentDesign == s.design) ->
            if (!s.liveSending && status == StudioStatus.SHOWING) SendState.LIVE else SendState.LIVE_SYNCING
        s.sentDesign != null && s.sentDesign != s.design -> SendState.CHANGED
        else -> when (status) {
            StudioStatus.NONE -> if (s.sentAt != null) SendState.NO_WATCH else none
            StudioStatus.SENT -> SendState.SENT
            StudioStatus.SHOWING -> SendState.SHOWING
            StudioStatus.PICK -> SendState.PICK
            StudioStatus.UPDATE -> SendState.UPDATE
            StudioStatus.UPDATE_LEVEL -> SendState.UPDATE_LEVEL
            StudioStatus.ALLOW_HEALTH -> SendState.ALLOW_HEALTH
            StudioStatus.UNSUPPORTED -> SendState.UNSUPPORTED
            StudioStatus.FAILED -> SendState.FAILED
        }
    }
}

/**
 * The one button that puts the design on the watch, held at the foot of both modes in the same place, and over it the
 * watch's state as a headline and, where there is one, the single step that mends it (0.32: one line of grey small
 * print among the rest, the same for "waiting" and for "this watch can never run it"):
 *
 * - a watch in reach, nothing sent: its name, a green dot;
 * - no watch: said, and that the design goes when it connects (the button still works);
 * - sending: the button says so and cannot be pressed twice;
 * - on the watch: the button itself says "On your watch" with a tick, quieter (a touch sends it again);
 * - changed since: said, in gold; the button is the main one again;
 * - one step left on the watch, an update needed, heart rate to allow: the headline, then the step;
 * - cannot run on this watch, could not send: in red; the first disables the button, the second makes it "Try again".
 *
 * [above]: the gallery's second button ("Customise"), over the main one.
 */
@Composable
internal fun StudioSendBar(
    state: SendState, link: WatchLink, onSend: () -> Unit, modifier: Modifier = Modifier,
    /** Customising: "connected" is not said (nothing is wrong; the room is the tab's). */
    quiet: Boolean = false, above: (@Composable () -> Unit)? = null,
) {
    val c = NoorTheme.colors
    val (title, detail) = when (state) {
        SendState.READY -> (if (!quiet && link.connected == true && !link.name.isNullOrBlank()) stringResource(R.string.studio_st_connected, link.name) else null) to null
        SendState.NO_WATCH -> stringResource(R.string.studio_st_none_t) to stringResource(R.string.studio_st_none_d)
        SendState.CHANGED -> stringResource(R.string.studio_status_changed2) to null
        SendState.SENDING -> null to null
        SendState.SENT -> stringResource(R.string.studio_status_sent) to null
        // (The button itself says it.)
        SendState.SHOWING -> null to null
        SendState.PICK -> stringResource(R.string.studio_st_pick_t) to stringResource(R.string.studio_st_pick_d)
        SendState.UPDATE -> stringResource(R.string.studio_st_update_t) to stringResource(R.string.studio_st_update_d)
        SendState.UPDATE_LEVEL -> stringResource(R.string.studio_st_update_t) to stringResource(R.string.studio_st_level_d)
        SendState.ALLOW_HEALTH -> stringResource(R.string.studio_st_health_t) to stringResource(R.string.studio_st_health_d)
        SendState.UNSUPPORTED -> stringResource(R.string.studio_st_unsupported_t) to stringResource(R.string.studio_st_unsupported_d)
        SendState.FAILED -> stringResource(R.string.studio_st_failed_t) to stringResource(R.string.studio_st_failed_d)
        SendState.LIVE, SendState.LIVE_SYNCING -> stringResource(R.string.studio_live) to null
    }
    val dot = when (state) {
        SendState.READY, SendState.SHOWING, SendState.LIVE -> c.success
        SendState.LIVE_SYNCING -> c.textMuted
        SendState.NO_WATCH -> c.textMuted
        SendState.FAILED, SendState.UNSUPPORTED -> c.danger
        else -> c.gold
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (title != null) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            // (The dot sits on the headline's first line; colour is never the only sign: the words say it.)
            val small = state == SendState.READY || state == SendState.LIVE || state == SendState.LIVE_SYNCING
            Box(Modifier.padding(top = if (small) 5.dp else 6.dp).size(if (small) 7.dp else 8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // (A watch in reach is good news, said quietly; anything to do is said in the ink of the text.)
                if (small) Text(title, style = FootnoteStyle, color = onSky(c.textSecondary))
                else Text(title, style = FootnoteStyle.copy(fontWeight = FontWeight.Medium, fontSize = MaterialTheme.typography.bodyMedium.fontSize), color = c.textPrimary)
                if (detail != null) Text(detail, style = FootnoteStyle, color = onSky(c.textSecondary))
            }
        }
        if (above != null) { above(); Spacer(Modifier.height(10.dp)) }
        if (state == SendState.SENDING) Box(contentAlignment = Alignment.CenterStart) {
            NoorButton(stringResource(R.string.studio_sending), {}, Modifier.fillMaxWidth(), enabled = false)
            CircularProgressIndicator(Modifier.padding(start = 20.dp).size(18.dp), color = Color.White.copy(alpha = 0.8f), strokeWidth = 2.dp)
        } else NoorButton(
            stringResource(when (state) { SendState.SHOWING, SendState.LIVE, SendState.LIVE_SYNCING -> R.string.studio_on_watch; SendState.FAILED -> R.string.studio_try_again; else -> R.string.studio_send }),
            onSend, Modifier.fillMaxWidth(), enabled = state != SendState.UNSUPPORTED,
            kind = if (state in onWatch) ButtonKind.Tonal else ButtonKind.Filled, icon = if (state in onWatch) Icons.Rounded.Check else null,
        )
    }
}
