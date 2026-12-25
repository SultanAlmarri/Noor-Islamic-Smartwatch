package com.noor.app.ui.adhan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.noor.app.R
import com.noor.app.data.PlayServices
import com.noor.app.data.WatchSetup
import com.noor.app.data.WatchSetupState
import com.noor.prayer.WatchReport
import kotlinx.coroutines.delay

/**
 * (Night hunt, 25 December 2026) Why the prayers' alerts, set to ring on the watch alone, would ring nowhere. The phone
 * stays quiet as soon as "Watch" is chosen (docs/ALERTS.md: the chosen device alerts, the other stays quiet).
 */
enum class WatchGap {
    /** No watch has Minhad, or this phone has no Wear OS services. */
    NO_WATCH,

    /** The watch with Minhad is out of reach, and by its last report it has no alerts set: the choice has not come to it. */
    NOT_SET,
}

/**
 * Null where nothing is known to be wrong: a watch with Minhad in reach (what stops its alerts is said by its own row),
 * or one out of reach whose last report has alerts set (it rings on its own), or that never said.
 */
internal fun watchGapOf(s: WatchSetupState): WatchGap? = when {
    s.withNoor.isEmpty() -> WatchGap.NO_WATCH
    s.connected.any { it.id in s.withNoor } -> null
    s.withNoor.all { s.reports[it]?.hasNoAlerts() == true } -> WatchGap.NOT_SET
    else -> null
}

/** [gap] as the Adhan tab says it, with this phone as the way out: on the tab, and under the home screen's bells. */
@Composable
internal fun watchGapIssue(gap: WatchGap, onUsePhone: () -> Unit) = Issue(
    stringResource(when (gap) { WatchGap.NO_WATCH -> R.string.adhan_warn_no_watch; WatchGap.NOT_SET -> R.string.adhan_warn_watch_not_set }),
    stringResource(R.string.adhan_action_use_phone), onUsePhone, blocking = true)

/** One call to Google's services may fail by itself: "no watch" is said only after a second look. Without Play services there is nothing to look at again. */
internal suspend fun WatchSetup.lookTwice(context: Context): WatchSetupState {
    val first = snapshot()
    if (!first.wearUnavailable || !PlayServices.available(context)) return first
    delay(2_000)
    return snapshot(quiet = true)
}

/** The watch reported on its alerts (an older watch app does not) and has none set. */
internal fun WatchReport.hasNoAlerts(): Boolean = notificationsAllowed != null && (alertsArmed ?: 0) == 0

/**
 * The watch keeps its own settings, and by them no prayer alerts: what is chosen on the phone does not reach it. (A
 * watch that follows the phone may have none for a moment, until the choice has come to it: no reason to warn.)
 */
internal fun WatchReport.silentByItsOwnSettings(): Boolean = usingWatchSettings == true && hasNoAlerts()
