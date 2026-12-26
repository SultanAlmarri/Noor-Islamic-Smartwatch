package com.noor.app.ui.settings

import android.content.Context
import com.noor.app.ui.components.uiWords
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.DailyConfig
import com.noor.app.notify.LivePromotion
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.components.ButtonKind
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.NoorPage
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Tabular
import com.noor.app.util.Formatter
import com.noor.prayer.geo.clockIn
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/**
 * (0.27, the owner, 28 November 2026) The countdown in the status bar, shown and set up.
 *
 * "You should include a small image showing them what you're talking about": [StatusBarPicture], a drawing of the top of
 * a phone's screen with Minhad's countdown beside the clock (drawn here, not any phone maker's own picture), counting,
 * in the app's language, digits and theme.
 *
 * "When you say tap for the steps ... that doesn't work ... show the user how ... detect it": until 0.26 the steps were
 * a dialog behind a tap on the row, but the row is a switch, and a switch row never calls its tap: the steps could not
 * be opened at all. Now they are a page of their own ([StatusBarSetupPage]): each thing the phone needs, numbered, with
 * what Minhad can see of it ([LiveSetup]: only what Android lets an app read), a small drawing of the switch to look
 * for, and a button to the system screen where it is. Read again each time the page is shown or the user comes back to
 * it from the system's settings.
 */

/**
 * What the phone needs for the countdown in its status bar, as far as Android lets Minhad know it: Android 16 or later;
 * Android's switch for Minhad (NotificationManager.canPostPromotedNotifications); on a Samsung, Developer options turned
 * on (Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, readable by any app) and, in them, "Live notifications for all apps"
 * (not readable by apps: Minhad never guesses it); and what Android did with the last countdown it was given
 * ([LivePromotion]). Nothing is read by any other way.
 */
internal data class LiveSetup(
    val sdk: Int, val allowed: Boolean, val samsung: Boolean, val developer: Boolean, val seen: LivePromotion.State?,
) {
    val newEnough: Boolean get() = sdk >= 36

    /** How many of the steps Minhad can see are still to do (the Samsung switch it cannot see is not counted). */
    val todo: Int get() = if (!newEnough) 0 else listOf(!allowed, samsung && !developer).count { it }

    companion object {
        fun read(context: Context): LiveSetup = LiveSetup(
            Build.VERSION.SDK_INT,
            StatusNotification.promotedAllowed(context),
            Build.MANUFACTURER.equals("samsung", ignoreCase = true),
            runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 }.getOrDefault(false),
            LivePromotion.state.value,
        )
    }
}

/** The countdown and the clock as the notification shows them now (the same code as the real one), ticking each second. */
@Composable
private fun liveCountdown(s: AppSettings): Pair<String, String>? {
    val app = LocalContext.current.applicationContext as? NoorApplication
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = remember(ar, uiw, s.numerals, s.timeFormat) { Formatter(ar, s.numerals, s.timeFormat, uiw) }
    val config by produceState<com.noor.prayer.WatchConfig?>(null, s) { value = com.noor.app.util.orNull { DailyConfig.get(s, app?.container?.timetables) } }
    val now by produceState(StatusBarPictureClock.now()) { while (true) { delay(1000L - System.currentTimeMillis() % 1000L); value = StatusBarPictureClock.now() } }
    val cfg = config ?: return null
    val content = runCatching { StatusNotification.content(cfg, s, now, ar, uiw) }.getOrNull() ?: return null
    val local = now.clockIn(cfg.zone).toLocalTime()
    // A status bar's clock: hours and minutes, no AM/PM.
    val h = if (s.timeFormat == com.noor.app.data.TimeFormat.H24) local.hour else (local.hour % 12).let { if (it == 0) 12 else it }
    val clock = f.digits("%d:%02d".format(java.util.Locale.ROOT, h, local.minute))
    return content.countdown(now, f) to clock
}

/** The moment the pictures show (replaceable in render tests). */
internal object StatusBarPictureClock { @Volatile var now: () -> Instant = { Instant.now() } }

/** [StatusBarPicture] for the app's settings, counting. */
@Composable
internal fun StatusBarPicture(s: AppSettings, modifier: Modifier = Modifier) {
    val (countdown, clock) = liveCountdown(s) ?: ("−1:41:23" to "3:58")
    StatusBarPicture(countdown, clock, modifier)
}

/**
 * The top of a phone's screen, drawn: the clock, Minhad's countdown beside it in a pill with Minhad's sign, and the
 * signal and battery at the other end, over a little of the screen below. Mirrored in Arabic, as the phone's own
 * status bar is; the countdown itself always reads left to right, its sign first.
 */
@Composable
internal fun StatusBarPicture(countdown: String, clock: String, modifier: Modifier = Modifier) {
    val c = NoorTheme.colors
    val ink = if (c.isDark) Color.White else Color(0xFF111418)
    val screen = if (c.isDark) Brush.verticalGradient(listOf(Color(0xFF1B2433), Color(0xFF0E141E)))
        else Brush.verticalGradient(listOf(Color(0xFFF4F6FA), Color(0xFFE4E9F1)))
    val label = stringResource(R.string.status027_picture_desc)
    // (Journeys, 25 December 2026) A drawing of a bar of fixed height: with large text its digits lost their feet.
    val grow = com.noor.app.ui.components.limitedGrowth(1f)
    val digits = MaterialTheme.typography.labelLarge.merge(Tabular).copy(fontWeight = FontWeight.SemiBold)
    Box(
        modifier.fillMaxWidth().height(76.dp)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
            .background(screen)
            .border(1.dp, c.separator, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
            .semantics { contentDescription = "$label: $countdown" },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp, top = 6.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(clock, color = ink, style = digits.copy(fontSize = 14.sp * grow))
            }
            Spacer(Modifier.width(8.dp))
            // The chip: Minhad's sign and the countdown, in Minhad's gold.
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(c.goldFill).padding(start = 7.dp, end = 9.dp).height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_notification), null, tint = c.onGold, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(countdown, color = c.onGold, maxLines = 1, style = digits.copy(fontSize = 13.sp * grow))
                }
            }
            Spacer(Modifier.weight(1f))
            SystemSigns(ink)
        }
        // A little of the screen under the bar: a notification card's edge, faint.
        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp).fillMaxWidth().height(14.dp)
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(ink.copy(alpha = 0.06f)))
    }
}

/** Plain signal bars and a battery, drawn (no maker's own icons). */
@Composable
private fun SystemSigns(ink: Color) {
    Canvas(Modifier.size(width = 46.dp, height = 14.dp)) {
        val u = size.height
        // Signal: four rising bars.
        for (i in 0 until 4) {
            val bh = u * (0.35f + 0.65f * i / 3f)
            drawRoundRect(ink, Offset(i * u * 0.32f, u - bh), Size(u * 0.2f, bh), CornerRadius(u * 0.06f))
        }
        // Battery: an outline, three quarters full, and its tip.
        val x0 = u * 1.55f
        val bw = size.width - x0 - u * 0.18f
        drawRoundRect(ink.copy(alpha = 0.55f), Offset(x0, u * 0.12f), Size(bw, u * 0.76f), CornerRadius(u * 0.18f), style = Stroke(u * 0.09f))
        drawRoundRect(ink, Offset(x0 + u * 0.14f, u * 0.26f), Size((bw - u * 0.28f) * 0.75f, u * 0.48f), CornerRadius(u * 0.08f))
        drawRoundRect(ink.copy(alpha = 0.55f), Offset(x0 + bw + u * 0.04f, u * 0.38f), Size(u * 0.12f, u * 0.24f), CornerRadius(u * 0.05f))
    }
}

/** Opens a system settings screen, or Settings itself where the phone has no such screen. */
private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Android's switch for Minhad's countdown in the status bar (its "promotion" settings, Android 16), or Minhad's notification settings. */
internal fun promotionSettings(context: Context): Intent =
    Intent(if (Build.VERSION.SDK_INT >= 36) Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/**
 * The steps for the countdown in the status bar, with what is already done. [forced]: a fixed [LiveSetup] (render
 * tests); otherwise read now and again each time the user comes back to the page.
 */
@Composable
internal fun StatusBarSetupPage(s: AppSettings, contentPadding: PaddingValues, onBack: () -> Unit, forced: LiveSetup? = null) {
    val c = NoorTheme.colors
    val context = LocalContext.current
    var reads by remember { mutableIntStateOf(0) }
    // Read again when the user comes back from the system's settings; and, where Android now allows it but showed
    // nothing before, the countdown is offered to Android again (LivePromotion looks a moment later and the page follows).
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (forced == null) {
            reads++
            val now = LiveSetup.read(context)
            if (now.newEnough && now.allowed && now.seen != LivePromotion.State.PROMOTED) {
                LivePromotion.retry(context.applicationContext)
                StatusNotification.refreshAsync(context.applicationContext)
            }
        }
        onPauseOrDispose { }
    }
    val seen = LivePromotion.state.value
    val setup = forced ?: remember(reads, seen) { LiveSetup.read(context) }
    val ar = isArabicUi()
    val uiw = uiWords()
    val f = remember(ar, uiw, s.numerals, s.timeFormat) { Formatter(ar, s.numerals, s.timeFormat, uiw) }
    NoorPage(stringResource(R.string.status_chip_setting), contentPadding, onBack = onBack) {
        Column(Modifier.fillMaxWidth()) {
            if (forced != null) StatusBarPicture(f.digits("−1:41:23"), f.digits("3:58")) else StatusBarPicture(s)
            // (0.30 text pass: the picture says what this is for; the sentence under it is gone.)
        }
        SettingsSection(stringResource(R.string.status027_setup_on_phone), footer = stringResource(R.string.status027_setup_footer)) {
            if (!setup.newEnough) Step(f.number(1), stringResource(R.string.status027_step_android), Mark.TODO, stringResource(R.string.status_chip_needs_16, f.number(16)))
            else Steps(setup, f, context)
        }
        // What Android did with the countdown it was last given.
        val result = when {
            !setup.newEnough || !setup.allowed -> null
            setup.seen == LivePromotion.State.REFUSED -> R.string.status_chip_refused
            setup.seen == LivePromotion.State.PROMOTED -> if (setup.samsung) R.string.status027_result_samsung else R.string.status027_result_shown
            else -> null
        }
        if (result != null) Text(stringResource(result), style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = if (setup.seen == LivePromotion.State.REFUSED) c.warning else c.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** The steps on Android 16 and later: Android's switch for Minhad; on a Samsung, Developer options and their switch. */
@Composable
private fun Steps(setup: LiveSetup, f: Formatter, context: Context) {
    val c = NoorTheme.colors
    var n = 0
    Step(f.number(++n), stringResource(R.string.status027_step_allowed), if (setup.allowed) Mark.DONE else Mark.TODO,
        stringResource(if (setup.allowed) R.string.status027_state_on else R.string.status027_state_off)) {
        if (!setup.allowed) {
            // (0.30 text pass: "Android lets you turn this off for each app. Turn it on for Minhad." is gone: the step's
            // name and its Allow button say it.)
            Action(stringResource(R.string.status027_allow)) { open(context, promotionSettings(context)) }
        }
    }
    if (setup.samsung) {
        SettingsDivider()
        Step(f.number(++n), stringResource(R.string.status027_step_dev), if (setup.developer) Mark.DONE else Mark.TODO,
            stringResource(if (setup.developer) R.string.status027_state_on else R.string.status027_state_off)) {
            if (!setup.developer) {
                Body(stringResource(R.string.status027_step_dev_body, f.number(7)))
                MiniRow(stringResource(R.string.status027_build_number)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TouchApp, null, tint = c.goldText, modifier = Modifier.size(18.dp))
                        Text("×" + f.number(7), color = c.goldText, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
                Action(stringResource(R.string.status027_open_about)) { open(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
            }
        }
        SettingsDivider()
        Step(f.number(++n), stringResource(R.string.status027_step_live), Mark.UNKNOWN, stringResource(R.string.status027_state_unknown)) {
            Body(stringResource(R.string.status027_step_live_body))
            MiniRow(stringResource(R.string.status027_live_switch)) { NoorSwitch(true, null) }
            Action(stringResource(R.string.status027_open_dev), enabled = setup.developer) {
                open(context, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }
        }
    }
}

private enum class Mark { DONE, TODO, UNKNOWN }

/** One thing the phone needs: its number (a check once it is done), its name, what Minhad sees of it, and how to do it. */
@Composable
private fun Step(num: String, title: String, mark: Mark, state: String, more: @Composable ColumnScope.() -> Unit = {}) {
    val c = NoorTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(when (mark) { Mark.DONE -> c.success; Mark.TODO -> c.goldFill; Mark.UNKNOWN -> c.textMuted.copy(alpha = 0.25f) }),
            contentAlignment = Alignment.Center,
        ) {
            if (mark == Mark.DONE) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
            else Text(num, color = if (mark == Mark.TODO) c.onGold else c.textPrimary,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                Text(state, style = FootnoteStyle, color = when (mark) { Mark.DONE -> c.success; Mark.TODO -> c.textSecondary; Mark.UNKNOWN -> c.textSecondary })
            }
            more()
        }
    }
}

@Composable
private fun Body(text: String) =
    Text(text, style = FootnoteStyle.copy(fontSize = 14.sp, lineHeight = 20.sp), color = NoorTheme.colors.textSecondary)

/** A small drawing of the row to look for in the phone's settings: its name, and what it shows at its end. */
@Composable
private fun MiniRow(label: String, end: @Composable () -> Unit) {
    val c = NoorTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.textPrimary.copy(alpha = 0.06f))
            .border(1.dp, c.separator, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        end()
    }
}

@Composable
private fun Action(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    NoorButton(text, onClick, kind = ButtonKind.Tonal, enabled = enabled)
