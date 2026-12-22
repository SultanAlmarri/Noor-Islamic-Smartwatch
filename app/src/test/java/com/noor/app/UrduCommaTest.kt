package com.noor.app

import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.PlaceName
import com.noor.app.data.ResolvedPlace
import com.noor.app.notify.StatusNotification
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Bug hunt, 22 December 2026) Urdu, like Arabic, joins its words with the Arabic comma «، » (the product's rule), but
 * three places chose it for Arabic only and wrote the Latin "," in Urdu: the wide Date widget's weekday line
 * ("بدھ, 4 نومبر 2026"), what the Date and Weather widgets say to a screen reader, and the countdown notification's
 * place with its city ("البرشاء, دبئی"). Each now takes the language's own comma.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UrduCommaTest {
    @Test fun urduWritesTheArabicComma() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        repo.setLanguage(Language.entries.first { it.lang == Langs.UR })
        val at = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()

        // The Date widget, wide (360 x 84) and square: what it draws and what it says.
        for ((w, h) in listOf(360 to 84, 176 to 176)) {
            var built: Built? = null
            val views = Widgets.previewBuilt(app, WidgetKind.DATE, WidgetKind.DATE.defaults, w, h, at) { built = it }!!
            val drawn = built!!.design.drawn.map { it.text }
            assertTrue("Date ${w}x$h draws a Latin comma in Urdu: $drawn", drawn.none { it.contains(',') })
            val d = app.resources.displayMetrics.density
            val frame = WidgetChecks.lay(app, views, (w * d).toInt(), (h * d).toInt())
            val said = frame.findViewById<android.view.View>(android.R.id.background)?.contentDescription?.toString() ?: frame.contentDescription?.toString().orEmpty()
            assertTrue("Date ${w}x$h says a Latin comma in Urdu: $said", !said.contains(','))
        }

        // The notification's place and its city.
        val place = ResolvedPlace(GeoPoint(25.11, 55.20), ZoneId.of("Asia/Dubai"), "Al Barsha", "البرشاء", false, "AE", "AE-DU", null,
            "Dubai", "دبي", names = mapOf("ur" to PlaceName("البرشاء", "دبئی")))
        assertEquals("البرشاء، دبئی", StatusNotification.withCity("البرشاء", place, false, Langs.UR))
        assertEquals("Al Barsha, Dubai", StatusNotification.withCity("Al Barsha", place, false, Langs.EN))
        repo.setLanguage(Language.ENGLISH)
        Unit
    }
}
