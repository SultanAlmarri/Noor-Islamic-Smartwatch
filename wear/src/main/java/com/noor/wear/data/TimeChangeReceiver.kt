package com.noor.wear.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noor.wear.NoorWearApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The day's times are recalculated by whoever draws them; this asks complications and tiles to redraw, and when the
 * watch was set up with its own location, follows the new time zone (travel) like the phone's automatic mode does.
 * (25 December 2026) Its place is then to be looked for again ([ConfigRepository.placeDue]): that is done when the app is
 * next opened, as Android gives no position to an app that is closed.
 */
class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ConfigRepository.refreshSurfaces(context)
        val app = context.applicationContext as? NoorWearApp ?: return
        // (24 December 2026) Let go before the next ring, the work going on (HeldBroadcast).
        val done = com.noor.alerts.HeldBroadcast.hold(app, goAsync())
        CoroutineScope(Dispatchers.Default).launch {
            try { app.config.refreshLocal(); runCatching { namesOfToday(app, app.config) { app.gazetteer.get() } } } finally { done() }
        }
    }
}
