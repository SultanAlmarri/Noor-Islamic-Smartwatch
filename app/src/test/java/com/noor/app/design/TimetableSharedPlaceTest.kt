package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WorldStore
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TableSource
import com.noor.app.ui.timetable.TimetableContent
import com.noor.app.ui.timetable.Timetables
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.geo.Coordinates
import com.noor.prayer.text.Langs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) The month's timetable as it is shared names the place its times are for. A place without a name is
 * called by its coordinates in the app, and they went out with the text: "23.12340° N, 54.45670° E · …", a home to about
 * a metre. Such a place is named by its country now.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class TimetableSharedPlaceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSharedTextHoldsNoPosition() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val desert = GeoPoint(23.1234, 54.4567)
        fun at(name: String?) = KnownLocation(desert, "Asia/Dubai", name, "AE", null, 0L)
        val dubai = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val chosen = dubai.copy(manualCityId = null, manualPlace = at(Coordinates.format(desert)))
        val found = AppSettings(onboardingDone = true, locationMode = LocationMode.AUTO, lastLocation = at(null))
        var s by mutableStateOf(dubai)
        val shared = ArrayList<String>()
        val h = RenderHarness(rule)
        h.clock = ZonedDateTime.of(2027, 2, 11, 14, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.screen = { pad ->
            key(h.language, s) {
                val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
                val source = object : TableSource {
                    override val basis: Any = 1
                    override fun cached(month: TableMonth) = Timetables.build(month, place, profile, s, app.container.timetables)
                    override suspend fun load(month: TableMonth) = cached(month)
                }
                TimetableContent(pad, s, place, profile, PrayerProvider.authority(s, place), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 11) to Prayer.ASR, source, null, {}, { subject, text -> shared += "$subject\n$text" })
            }
        }
        h.start()
        for (lang in listOf(Langs.EN, Langs.AR)) for ((what, settings) in listOf("dubai" to dubai, "chosen" to chosen, "found" to found)) {
            h.language = lang.tag; s = settings; shared.clear()
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            rule.onNode(hasContentDescription(rule.activity.createConfigurationContext(android.content.res.Configuration(rule.activity.resources.configuration)
                .apply { setLocale(java.util.Locale.forLanguageTag(lang.tag)) }).getString(R.string.timetable_share)) and hasClickAction()).performClick()
            rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            assertEquals("${lang.tag} $what: shared once", 1, shared.size)
            val head = shared.single().lines().first { " · " in it && it != shared.single().lines().first() && "202" !in it }
            println("${lang.tag} $what: $head")
            val name = if (what == "dubai") (if (lang == Langs.AR) "دبي" else "Dubai") else WorldStore.countryName("AE", lang)
            assertTrue("${lang.tag} $what: \"$head\" starts with $name", head.startsWith("$name · "))
            for (n in listOf("23.1", "54.4", "54.5", "23٫1", "٢٣")) assertTrue("${lang.tag} $what holds $n: $head", n !in head)
        }
    }
}
