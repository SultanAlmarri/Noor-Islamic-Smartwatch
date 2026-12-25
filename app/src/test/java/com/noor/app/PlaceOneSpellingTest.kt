package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.feedback.FeedbackMail
import com.noor.app.ui.location.PlaceText
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import com.noor.prayer.WatchConfig
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) A place has one spelling. The offline list writes Arabic places in the letters of a map maker
 * ("Al Buraymī", "Al Khaḑrā’ al Jadīdah"); the location page and Settings wrote them in plain English letters
 * ("Al Buraymi"), Home, the timetable, the Qibla, the Moon, the notification, the widgets and the watch as in the list.
 * What is saved, the position and the times are not touched: it is the way the name is shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h3000dp-hdpi")
class PlaceOneSpellingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)

    private class Case(val name: String, val context: String?, val cc: String, val plain: String, val plainContext: String?,
                       /** In French, where that differs. */ val french: String = plain, val frenchContext: String? = plainContext)
    private val cases = listOf(
        Case("Al Buraymī", "Al Buraymī Governorate", "OM", "Al Buraymi", "Al Buraymi Governorate"),
        Case("Al Khaḑrā’ al Jadīdah", "Al Buraimi", "OM", "Al Khadra al Jadidah", "Al Buraimi"),
        Case("Ḩayy al Burayj", "Aqaba", "JO", "Hayy al Burayj", "Aqaba"),
        // A French page keeps French accents; the other languages have plain letters.
        Case("Azemmoûr", "Fès-Meknès", "MA", "Azemmour", "Fes-Meknes", "Azemmoûr", "Fès-Meknès"),
        // Names of other languages keep their letters, and a plain name stays as it is.
        Case("Köln", "Nordrhein-Westfalen", "DE", "Köln", "Nordrhein-Westfalen"),
        Case("Şanlıurfa", "Türkiye", "TR", "Şanlıurfa", "Türkiye"),
        Case("Al Karama", "Dubai", "AE", "Al Karama", "Dubai"),
    )
    private fun at(c: Case) = KnownLocation(GeoPoint(24.25, 55.79), "Asia/Dubai", c.name, c.cc, null, 1L, placeContext = c.context)

    @Test fun everywhereTheSame() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val wrong = mutableListOf<String>()
        fun check(where: String, want: String?, got: String?) { if (want != got) wrong += "$where: \"$got\" for \"$want\"" }

        // What each part of the app and the watch is given.
        for (c in cases) for (s in listOf(AppSettings(locationMode = LocationMode.MANUAL, manualPlace = at(c)), AppSettings(locationMode = LocationMode.AUTO, lastLocation = at(c)))) {
            val p = PrayerProvider.place(s)!!; val how = if (p.fromGps) "found" else "chosen"
            val config = WearSync.configFor(s, 0L)!!
            // (As the watch reads it: from the text that is sent. And as one of an older phone, without the names.)
            val sent = WatchConfig.decode(config.encode())!!
            check("$how, Settings and Location", c.plain, PlaceText.of(p, Langs.EN))
            for (l in Langs.shipped.filter { it != Langs.AR }) {
                val name = if (l == Langs.FR) c.french else c.plain; val where = if (l == Langs.FR) c.frenchContext else c.plainContext
                check("$how, the screens in ${l.tag}", name, p.name(l))
                check("$how, where it is, in ${l.tag}", where, p.context(l))
                check("$how, Settings and Location in ${l.tag}", name, PlaceText.of(p, l))
                check("$how, where it is on Location, in ${l.tag}", where, PlaceText.contextOf(p, l))
                check("$how, notification and widgets in ${l.tag}", name, config.place(l))
                check("$how, the watch in ${l.tag}", name, sent.place(l))
                check("$how, the watch with an older phone, in ${l.tag}", name, sent.copy(placeNames = emptyMap()).place(l))
            }
            check("$how, the widgets' line", c.plain + ", " + c.plainContext, StatusNotification.withCity(p.name(Langs.EN), p, false))
            check("$how, Send feedback", "${c.plain}, ${c.cc}", FeedbackMail.details(s, "en").first { it.first == "Times for" }.second)
            // Not touched: what is kept, the point, and what the scenery's land is drawn from.
            assertEquals(c.name, p.nameEn); assertEquals(c.name, sent.placeEn); assertEquals(at(c).point, p.point)
        }

        // The screens themselves.
        val repo = app.container.settings
        com.noor.app.ui.location.TileCache.networkAllowed = false
        com.noor.app.ui.today.SkyCompute.synchronous = true
        runBlocking { repo.setOnboardingDone(); repo.setManualPlace(at(cases[1])) }
        rule.setContent { CompositionLocalProvider(LocalAmbientMotion provides false) { NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { key(page) { page?.invoke() } } } } }
        fun settle() {
            for (i in 0 until 40) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun texts(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.children.flatMap(::texts)
        val z = PaddingValues()
        val pages = listOf<Pair<String, @Composable () -> Unit>>(
            "Home" to { com.noor.app.ui.today.TodayScreen(z, {}, {}, onOpenTimetable = {}, onOpenDua = {}) },
            "the timetable" to { com.noor.app.ui.timetable.TimetableScreen(z, null, {}) },
            "the Qibla" to { com.noor.app.ui.qibla.QiblaScreen(z, {}) },
            "the Moon" to { com.noor.app.ui.moon.MoonScreen(z, {}) },
            "Settings" to { com.noor.app.ui.settings.SettingsScreen(z, {}) },
            "Location" to { com.noor.app.ui.location.LocationScreen(z, {}) },
            "Send feedback" to { com.noor.app.ui.feedback.FeedbackScreen(z, {}) },
        )
        for ((name, p) in pages) {
            page = p; settle(); Thread.sleep(300); settle()
            val all = rule.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap(::texts)
            val said = all.filter { "al Jad" in it }.distinct()
            println("SPELLING $name: $said")
            for (t in said) if ("Al Khadra al Jadidah" !in t) wrong += "$name shows \"$t\""
            if (said.isEmpty() && name in listOf("Home", "Settings", "Location")) wrong += "$name does not show the place"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
