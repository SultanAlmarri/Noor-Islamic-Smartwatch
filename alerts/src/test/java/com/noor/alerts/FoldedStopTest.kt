package com.noor.alerts

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.noor.prayer.Profiles
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/** (25 December 2026) Stop on the ringing notification folded, where Android itself shows no action. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestHostApp::class, sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class FoldedStopTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private fun ringing(context: Context = app, title: String = "Time for Maghrib", body: String = "5:40 PM · Dubai", stop: String = "Stop"): Notification =
        AlertNotifications.playing(context, title, body, Instant.EPOCH, null, stop, "Snooze 5 min")

    private val rak = WatchConfig(GeoPoint(25.79, 55.94), "Asia/Dubai", "Ras Al Khaimah", "رأس الخيمة", false, Profiles.DUBAI_IACAD.id, null,
        HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "en", false, false, 0L)

    /** An alarm with Snooze too: Stop is Stop, as on the opened notification. */
    @Test fun stopIsOnTheFoldedNotificationAndStops() {
        val n = ringing()
        val v = n.contentView.apply(app, FrameLayout(app))
        assertEquals("Time for Maghrib", v.findViewById<TextView>(R.id.ringing_title).text.toString())
        assertEquals("5:40 PM · Dubai", v.findViewById<TextView>(R.id.ringing_body).text.toString())
        // A real button for a screen reader, by its word; nothing else on the card takes the touch from Android's own (which opens Minhad).
        val stop = v.findViewById<Button>(R.id.ringing_stop)
        assertEquals("Stop", stop.text.toString())
        for (id in listOf(R.id.ringing_ground, R.id.ringing_title, R.id.ringing_body)) assertTrue(!v.findViewById<View>(id).isClickable)
        assertTrue(stop.performClick())
        assertEquals(AdhanService.ACTION_STOP, shadowOf(app).nextStartedService?.action)
        // Opened, and coming down over an app, it is Android's own as before, with its actions.
        assertNull(n.bigContentView); assertNull(n.headsUpContentView)
        assertEquals(listOf("Snooze 5 min", "Stop"), n.actions.map { it.title.toString() })
        assertNotNull(n.extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    /** On a phone that does not paint the card gold (white, dark grey), the words stand on the gold all the same. */
    @Test fun theWordsHaveTheirOwnGround() {
        val v = ringing().contentView.apply(app, FrameLayout(app))
        assertEquals(PorterDuffColorFilter(AlertNotifications.GOLD, PorterDuff.Mode.SRC_ATOP), v.findViewById<ImageView>(R.id.ringing_ground).colorFilter)
        for (id in listOf(R.id.ringing_title, R.id.ringing_body)) {
            val c = ColorUtils.calculateContrast(v.findViewById<TextView>(id).currentTextColor, AlertNotifications.GOLD)
            assertTrue("contrast $c", c >= 4.5)
        }
        val stop = ColorUtils.calculateContrast(v.findViewById<TextView>(R.id.ringing_stop).currentTextColor, 0xFF31250D.toInt())
        assertTrue("Stop's contrast $stop", stop >= 7)
    }

    /**
     * Every prayer's line in every language, at text 1.0, 1.3 and 2.0: its name and its time whole; only the place may be cut.
     * Sunrise's line is a sentence ("Shuruq · Fajr time has ended"), too long for Android's own folded line too: its name
     * whole, and of the rest at most [SUNRISE_LOSS] letters less than Android's own shows (measured: 1 to 3, in German,
     * Spanish, French and Indonesian on a 360 dp phone; everywhere else as much or more).
     */
    @Test fun onlyThePlaceMayBeCut() {
        val cut = mutableListOf<String>()
        val friday = LocalDate.of(2026, 12, 25); val monday = LocalDate.of(2026, 12, 28)
        for (scale in listOf(1f, 1.3f, 2f)) {
            val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
            for (tag in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
                val text = AlertText(ctx, rak.copy(language = tag))
                // (The card's room for an app's view: the screen less 140 dp, as measured on Android 14.)
                for (screen in listOf(360, 411)) for ((p, day) in Prayer.entries.map { it to monday } + (Prayer.DHUHR to friday)) {
                    val time = text.time(Instant.parse("2026-12-28T19:58:00Z"))
                    val body = text.body(p, Instant.parse("2026-12-28T19:58:00Z"))
                    val v = ringing(ctx, text.title(p, day), body, text.string(R.string.noor_alert_stop)).contentView.apply(ctx, FrameLayout(ctx))
                    val d = ctx.resources.displayMetrics.density
                    v.measure(View.MeasureSpec.makeMeasureSpec(((screen - 140) * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((48 * maxOf(1f, scale) * d).toInt(), View.MeasureSpec.AT_MOST))
                    v.layout(0, 0, v.measuredWidth, v.measuredHeight)
                    val where = "$tag, text $scale, $screen dp"
                    val title = v.findViewById<TextView>(R.id.ringing_title); val line = v.findViewById<TextView>(R.id.ringing_body)
                    val seen = if (title.layout.getEllipsisCount(0) > 0) title.layout.getEllipsisStart(0) else title.text.length
                    val needed = if (p != Prayer.SHURUQ) title.text.length else maxOf(title.text.indexOf(" · "), androidOwn(title, ctx, (screen - 140) * d) - SUNRISE_LOSS)
                    if (seen < needed) cut += "$where: \"${title.text}\" after $seen of $needed letters at ${title.textSize / d} dp"
                    val shown = if (line.layout.getEllipsisCount(0) > 0) line.layout.getEllipsisStart(0) else body.length
                    if (shown < time.length) cut += "$where: \"$body\" after $shown letters"
                    val stop = v.findViewById<TextView>(R.id.ringing_stop)
                    if (stop.layout.lineCount > 1 || stop.layout.getEllipsisCount(0) > 0) cut += "$where: \"${stop.text}\""
                }
            }
        }
        assertEquals("cut", emptyList<String>(), cut)
    }

    private val SUNRISE_LOSS = 3

    /** How many letters of the title Android's own folded line has room for in [width], beside its "• now". */
    private fun androidOwn(title: TextView, ctx: Context, width: Float): Int {
        val paint = android.text.TextPaint(title.paint).apply { textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14f, ctx.resources.displayMetrics) }
        return paint.breakText(title.text.toString(), true, width - paint.measureText(" • now…"), null)
    }

    @Test @Config(sdk = [30]) fun asBeforeOnOlderAndroid() = assertNull(ringing().contentView)

    @Test fun asBeforeOnAWatch() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)
        assertNull(ringing().contentView)
    }
}
