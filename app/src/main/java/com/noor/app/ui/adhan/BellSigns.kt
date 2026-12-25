package com.noor.app.ui.adhan

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorMotion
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
 * (25 December 2026) The bell of the Adhan tab's head card, which was a ringing bell in every state: it says the same as
 * the line beside it, with the home screen's signs. The [next] alert's own; where Android stops them all ([stopped], "Will
 * not sound") the silent bell, as on the home screen; hollow and struck through while they are off or no prayer is on. With
 * no next alert to go by (the watch alone alerts), the loudest of the prayers' own.
 */
internal fun headBell(a: AlertSettings, stopped: Boolean, next: Prayer?): Bell = when {
    !a.enabled -> Bell.OFF
    stopped -> Bell.SILENT
    next != null -> a.bell(next)
    else -> Prayer.entries.minOf { a.bell(it) }
}

/**
 * (25 December 2026) [bell]'s sign as a picture that lives: when the alerts are switched off, or Android stops them, the
 * slash draws itself through the bell, and it goes back the way it came when they sound again; a bell that stays struck
 * fills in or empties. At rest, as the page opens, and with "Remove animations", it is the plain sign ([bellSign]).
 */
@Composable
internal fun rememberLivingBell(bell: Bell): Painter {
    val signs = Bell.entries.map { rememberVectorPainter(bellSign(it)) }
    val struck = bell == Bell.SILENT || bell == Bell.OFF
    // (Going back to a whole bell, the struck one is still the one it was; going to a struck one, the whole one is.)
    val last = remember { arrayOf(Bell.SOUND, Bell.OFF) }
    last[if (struck) 1 else 0] = bell
    val spec = if (LocalAmbientMotion.current) tween<Float>(SLASH_MS, easing = NoorMotion.Ease) else snap()
    val slash = animateFloatAsState(if (struck) 1f else 0f, spec, label = "slash")
    // (The one that is not to be seen yet is the right one before the slash uncovers it.)
    val from = remember(bell) { Snapshot.withoutReadObservation { slash.value } }
    val solid = animateFloatAsState(if (last[1] == Bell.SILENT) 1f else 0f, if (from <= 0f) snap() else spec, label = "struck bell")
    val rings = animateFloatAsState(if (last[0] == Bell.SOUND) 1f else 0f, if (from >= 1f) snap() else spec, label = "whole bell")
    return remember(signs) { LivingBell(signs, slash, solid, rings) }
}

/** How long the slash takes, end to end (with the two frames until it moves, done within 300 ms of the touch). */
private const val SLASH_MS = 260

private class LivingBell(private val signs: List<Painter>, private val slash: State<Float>, private val solid: State<Float>, private val rings: State<Float>) : Painter() {
    private var alpha = 1f
    private var tint: ColorFilter? = null
    private val behind = Path()
    override val intrinsicSize: Size = signs[0].intrinsicSize
    override fun applyAlpha(alpha: Float): Boolean { this.alpha = alpha; return true }
    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean { tint = colorFilter; return true }

    // (Read here, in the drawing: nothing is composed again while it moves.)
    override fun DrawScope.onDraw() {
        val s = slash.value
        when {
            s <= 0f -> whole()
            s >= 1f -> struck()
            else -> {
                // The slash runs from the upper left to the lower right: where its end is, the new sign is behind it.
                val reach = (size.width + size.height) * s
                behind.rewind(); behind.moveTo(0f, 0f); behind.lineTo(reach, 0f); behind.lineTo(0f, reach); behind.close()
                clipPath(behind, ClipOp.Difference) { whole() }
                clipPath(behind) { struck() }
            }
        }
    }
    private fun DrawScope.whole() = blend(signs[Bell.NOTIFICATION.ordinal], signs[Bell.SOUND.ordinal], rings.value)
    private fun DrawScope.struck() = blend(signs[Bell.OFF.ordinal], signs[Bell.SILENT.ordinal], solid.value)
    private fun DrawScope.blend(from: Painter, to: Painter, k: Float) {
        if (k < 1f) with(from) { draw(size, this@LivingBell.alpha, tint) }
        if (k > 0f) with(to) { draw(size, this@LivingBell.alpha * k, tint) }
    }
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
 * at the worst hour every bell was below 1.8:1 in the light theme and Off at 1.8:1 in the dark one.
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
