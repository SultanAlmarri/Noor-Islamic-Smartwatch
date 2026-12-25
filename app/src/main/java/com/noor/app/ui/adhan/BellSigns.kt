package com.noor.app.ui.adhan

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.Bell

/**
 * (0.27 review) The home screen's bell, one shape for each thing it can say, so that colour is never the only
 * difference (the review: "Silent notice" and "Off" were the same struck-through bell, gold or grey, which a colour-blind
 * eye cannot tell apart): a ringing bell (its sound), an outlined bell (a notification with the phone's sound), a solid
 * bell struck through (a notice without a sound), and a hollow bell struck through (switched off). The colour still says
 * on (gold) or off (grey, faint).
 *
 * 0.30 (the owner, 29 November 2026: "I like the older icon for the silent ... Bring back the old icon"): Silent is again
 * 0.27's solid struck-through bell; the review's bell with a "z" is gone. Off, which shared that bell until the review,
 * is its outline: the same stroke through it (nothing will sound), but hollow, as the bell of a notification is hollow,
 * and in faint grey, so it reads as the bell set aside. Each pair differs in shape: Silent and Off by the fill,
 * Notification and Off by the stroke.
 */
internal fun bellSign(b: Bell): ImageVector = when (b) {
    Bell.SOUND -> Icons.Rounded.NotificationsActive
    Bell.NOTIFICATION -> Icons.Rounded.NotificationsNone
    Bell.SILENT -> Icons.Rounded.NotificationsOff
    Bell.OFF -> Icons.Outlined.NotificationsOff
}

/**
 * 0.31 (the owner, 29 November 2026: "a greyed-out bell with a cross through it"): the bell's colour. Silent is again
 * the look of the bell before 0.27 (0.26's sign for a prayer without a sound, `Icons.Rounded.NotificationsOff` in the
 * muted text colour, then at 55 %): solid, struck through, grey. 0.27 to 0.30 drew it in gold, as a bell that rings.
 * Off stays hollow (another shape) and is fainter still, so Silent and Off differ in shape and in strength.
 * Sound and Notification are gold, as before.
 */
internal enum class BellTone(val alpha: Float, val byDay: Float) { GOLD(1f, 1f), GREY(0.85f, 1f), FAINT(0.65f, 0.85f) }

/**
 * The bell's ink in a row of Home, which stands on the bare page. (26 December 2026) A sign that can be touched needs 3:1:
 * Off was below 2:1 in both themes at the worst hour, Silent at 2.1:1 and a passed prayer's gold at 1.8:1 in the light one.
 * Off stays the faintest, as the owner wants it. In the light theme a bell that rings has the gold of the time beside it.
 */
internal fun bellInk(tone: BellTone, c: com.noor.app.ui.theme.NoorColors, passed: Boolean): androidx.compose.ui.graphics.Color = when {
    tone != BellTone.GOLD -> c.textMuted.copy(alpha = if (c.isDark) tone.alpha else tone.byDay)
    c.isDark -> c.gold.copy(alpha = if (passed) 0.6f else 1f)
    else -> c.goldText.copy(alpha = if (passed) 0.85f else 1f)
}

internal fun bellTone(b: Bell): BellTone = when (b) {
    Bell.SOUND, Bell.NOTIFICATION -> BellTone.GOLD
    Bell.SILENT -> BellTone.GREY
    Bell.OFF -> BellTone.FAINT
}

/**
 * (25 December 2026) What stops [p]'s alert on this phone altogether, with the way to put it right, by the Adhan tab's
 * own rule ([phoneIssues], as if [p] alone alerted); null: it comes as chosen, or is switched off, or is the watch's.
 * The alerts the watch's alone and [gap] known (no watch will ring): that, and this phone as the way out ([watchGapIssue]).
 * With Minhad's notifications refused the tab said "Will not sound" while the home screen's bells stayed gold.
 */
@Composable
internal fun alertStopped(ready: Readiness, a: AlertSettings, p: Prayer, onRequestNotifications: () -> Unit, gap: WatchGap? = null, onUsePhone: () -> Unit = {}): Issue? {
    if (!a.enabled || !a.alert(p).enabled) return null
    if (!a.device.includes(AlertDevice.PHONE)) return gap?.let { watchGapIssue(it, onUsePhone) }
    val alone = remember(a, p) { Prayer.entries.fold(a) { x, q -> if (q == p) x else x.with(q, x.alert(q).copy(enabled = false)) } }
    return phoneIssues(ready, alone, LocalContext.current, forAlarms = false, onRequestNotifications).firstOrNull { it.blocking }
}

/**
 * (0.35) The word a touched bell says in its row on the home screen, from the settings as they are after the touch:
 * "Notification", "Silent", or what it plays again, as chosen ("Adhan"). Until 0.34 a line at the screen's foot (an
 * Android toast, "Fajr: Notification") said it, over the times (the owner: "it doesn't cover some of the information").
 * Shared by the home screen and HomeBellDesignTest, so the word that is checked is the word that is shown.
 */
@Composable
internal fun rememberBellWord(): (Prayer, AlertSettings) -> String {
    val sound = stringResource(R.string.adhan_mode_sound)
    val modes = AlertMode.entries.associateWith { stringResource(modeLabel(it)) }
    val off = stringResource(R.string.adhan_off)
    return remember(sound, modes, off) {
        { p, after ->
            when (after.bell(p)) {
                Bell.SOUND -> modes[after.alert(p).mode] ?: sound
                Bell.NOTIFICATION -> modes.getValue(AlertMode.NOTIFICATION)
                Bell.SILENT -> modes.getValue(AlertMode.SILENT)
                Bell.OFF -> off
            }
        }
    }
}
