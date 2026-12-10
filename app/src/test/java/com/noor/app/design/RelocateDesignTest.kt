package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Relocator
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayContent
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.GeoPoint
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (0.34; since 10 December 2026 the place's capsule alone, its menu holding the refresh) The locate button beside the place's capsule, on every kind of screen: a 48 dp touch box (its disc 36 dp),
 * level with the capsule, against its leading edge (left in English, right in Arabic), never over the capsule, the
 * du'a sign or the screen's edge; in English and Arabic, at the phone's usual text size and at 200 %, for a short
 * place ("Dubai", chosen by hand) and a long one (the automatic location's longest kind of name). The capsule itself
 * stays in the middle, as before. Renders: build/design/relocate/<size>_<lang>_<text>_<place>.png. Software renders,
 * not a phone.
 */
abstract class RelocatePlacement(private val size: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun bounds(tag: String): Rect? = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot

    @Test fun theCapsuleHoldsTheMiddleAloneAndNeverOverAnything() {
        File("build/design/relocate").mkdirs()
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        h.start2(tables)
        val density = rule.activity.resources.displayMetrics.density
        val width = rule.activity.window.decorView.width.toFloat()
        for (long in listOf(false, true)) for (scale in listOf(1f, 2f)) for (arabic in listOf(false, true)) {
            h.settings = if (long) LONG else RenderHarness.DUBAI
            h.fontScale = scale; h.arabic = arabic
            rule.mainClock.advanceTimeBy(1500)
            rule.waitUntil(20_000) { bounds("place_pill") != null }
            val name = "${size}_${if (arabic) "ar" else "en"}_${(scale * 100).toInt()}_${if (long) "long" else "dubai"}"
            h.shot("relocate/$name")
            val pill = bounds("place_pill")!!
            val dua = bounds("dua_sign") ?: bounds("dua_sign_quiet")
            println("$name: place $pill, du'a $dua (density $density, width $width)")
            // (10 December 2026, the owner: "the top of the app is too cluttered ... the location name is always in the
            // middle top section") No locate button beside it: the refresh is in the capsule's own menu.
            assertTrue("$name: no button beside the capsule", bounds("locate") == null && bounds("locate_disc") == null)
            // (Its tag holds its touch box: the sky line's height, 40 dp where the line is slim, 48 dp otherwise.)
            assertTrue("$name: touched in the line's whole height (${pill.height / density} dp)", pill.height >= 40 * density - 1.5f)
            assertTrue("$name: inside the screen with room to spare", pill.left >= 16 * density && pill.right <= width - 16 * density)
            if (dua != null) assertTrue("$name: clear of the du'a sign ($pill, $dua)", !pill.overlaps(dua))
            // In the middle wherever it is short enough to be (a long one gives way to the degrees' capsule at the start).
            if (!long || pill.width < width - 2 * 120 * density) assertEquals("$name: the capsule stays in the middle", width / 2, pill.center.x, 1.5f)
        }
        h.fontScale = 1f; h.arabic = false; h.settings = RenderHarness.DUBAI
    }

    companion object {
        /** The automatic location named with a long district (as the phone's geocoder can name one in Dubai). */
        val LONG = AppSettings(onboardingDone = true, locationMode = LocationMode.AUTO, lastLocation = KnownLocation(
            GeoPoint(25.0657, 55.2056), "Asia/Dubai", "Mohammed Bin Rashid Al Maktoum City District One", "AE", "AE-DU", 1_000L,
            "مدينة محمد بن راشد آل مكتوم - المنطقة الأولى", "Dubai", "دبي", precise = true))
    }
}

/** The home screen of a given [RenderHarness] with the button's state ([refreshing], [event]) as given. */
internal class RelocateRig {
    var refreshing by mutableStateOf(false)
    var event by mutableStateOf<Relocator.Event?>(null)
    var taps = 0
    var turnOns = 0
}

internal fun RenderHarness.start2(tables: com.noor.shared.geo.OfficialTimetables, rig: RelocateRig = RelocateRig()) {
    screen = { pad ->
        val s = settings.copy(theme = theme)
        val place = PrayerProvider.place(s)!!
        val profile = PrayerProvider.profile(s, place)
        val cache = DayCache(tables)
        val state = Schedule.state(clock, place.zone) { cache.get(s, place, profile, it) }
        val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), clock, state, clock.atZone(place.zone).toLocalDate(), refreshing = rig.refreshing, lastRefresh = rig.event)
        TodayContent(u, pad, { cache.resolved(s, place, profile, it) }, { rig.taps++ }, {}, {}, onLocateTurnOn = { rig.turnOns++ })
    }
    start()
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class RelocateSmallPhoneDesignTest : RelocatePlacement("small320")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class RelocatePhoneDesignTest : RelocatePlacement("phone360")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
class RelocateTabletDesignTest : RelocatePlacement("tablet800")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w780dp-h360dp-xhdpi")
class RelocateLandscapeDesignTest : RelocatePlacement("landscape780")
