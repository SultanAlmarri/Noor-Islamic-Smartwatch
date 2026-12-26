package com.noor.app

import android.app.PendingIntent
import android.content.Intent
import com.noor.app.widget.WidgetTap
import com.noor.app.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (26 December 2026, from a first-time user's walk) A widget's page left open (Settings → Widgets, then Home), the widget touched, and
 * later Back on Today showed that page again: the touch had put a second home screen on top of the first and its page. It goes back to
 * the one that is there, and closes what stands on it: for each of the widget's taps, also where Android still keeps the tap an older
 * version made (its extras are renewed, its flags never).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetOpensTheAppTest {
    @Test fun aTouchGoesBackToTheHomeScreenThatIsThere() {
        val app = RuntimeEnvironment.getApplication()
        val old = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        val kept = WidgetTap.entries.map { PendingIntent.getActivity(app, 100 + it.ordinal, Intent(app, MainActivity::class.java).addFlags(old).putExtra(Widgets.EXTRA_OPEN, it.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val want = old or Intent.FLAG_ACTIVITY_CLEAR_TOP
        val seen = WidgetTap.entries.map { t -> shadowOf(Widgets.open(app, t)).savedIntent.let { "${it.getStringExtra(Widgets.EXTRA_OPEN)} ${it.component?.className} ${it.flags and want}" } }
        assertEquals(WidgetTap.entries.map { "${it.name} ${MainActivity::class.java.name} $want" }, seen)
        assertEquals(WidgetTap.entries.size, kept.size)
    }
}
