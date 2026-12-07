package com.noor.app.ui.adhan

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.app.ui.components.isArabicUi
import com.noor.prayer.Prayer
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
 * muted text colour at 55 %): solid, struck through, grey. 0.27 to 0.30 drew it in gold, as a bell that rings.
 * Off stays hollow (another shape) and is fainter still (30 %), so Silent and Off differ in shape and in strength.
 * Sound and Notification are gold, as before.
 */
internal enum class BellTone(val alpha: Float) { GOLD(1f), GREY(0.55f), FAINT(0.3f) }

internal fun bellTone(b: Bell): BellTone = when (b) {
    Bell.SOUND, Bell.NOTIFICATION -> BellTone.GOLD
    Bell.SILENT -> BellTone.GREY
    Bell.OFF -> BellTone.FAINT
}

/**
 * (0.27) The short line shown once a bell is touched, from the settings as they are after the touch: "Fajr:
 * Notification", "Maghrib: Adhan" (what it plays again, as chosen). Shared by the home screen and its test, so the
 * line that is checked is the line that is shown.
 */
@Composable
internal fun rememberBellLine(): (Prayer, AlertSettings) -> String {
    val ar = isArabicUi()
    val words = com.noor.app.ui.components.uiWords()
    val now = stringResource(R.string.a027_bell_now)
    val sound = stringResource(R.string.adhan_mode_sound)
    val modes = AlertMode.entries.associateWith { stringResource(modeLabel(it)) }
    val off = stringResource(R.string.adhan_off)
    return remember(ar, words, now, sound, modes, off) {
        { p, after ->
            val what = when (after.bell(p)) {
                Bell.SOUND -> modes[after.alert(p).mode] ?: sound
                Bell.NOTIFICATION -> modes.getValue(AlertMode.NOTIFICATION)
                Bell.SILENT -> modes.getValue(AlertMode.SILENT)
                Bell.OFF -> off
            }
            String.format(now, words?.prayer(p) ?: if (ar) p.ar else p.en, what)
        }
    }
}
