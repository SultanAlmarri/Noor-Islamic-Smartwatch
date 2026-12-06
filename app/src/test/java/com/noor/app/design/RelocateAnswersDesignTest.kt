package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Relocator
import com.noor.prayer.GeoPoint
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
 * (0.34) The locate button's answers, under the place's capsule, on the owner's size of phone (360 dp): every answer
 * in English and Arabic (a new place, the same place, a city chosen by hand turned into the automatic location, each
 * also as the first time says it; no fix; location off with its "Turn on"; the permission refused), the button while
 * it searches, and the sky's two extremes (noon, night). Each answer stays inside the screen and never under the du'a
 * sign. Renders: build/design/relocate/answer_*.png, relocate/busy_*.png, relocate/sky_*.png. Software renders, not a
 * phone (no real GPS, no Android dialog).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class RelocateAnswersDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyAnswer() {
        File("build/design/relocate").mkdirs()
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        val rig = RelocateRig()
        val barsha = AppSettings(onboardingDone = true, locationMode = LocationMode.AUTO, lastLocation = KnownLocation(
            GeoPoint(25.1136, 55.2002), "Asia/Dubai", "Al Barsha", "AE", "AE-DU", 1_000L, "البرشاء", "Dubai", "دبي", precise = true))
        h.start2(tables, rig)
        val width = rule.activity.window.decorView.width.toFloat()
        var id = 0L
        fun show(name: String, settings: AppSettings, o: Relocator.Outcome, first: Boolean = false) {
            for (arabic in listOf(false, true)) {
                h.settings = settings; h.arabic = arabic
                rig.event = null; rule.mainClock.advanceTimeBy(500)
                rig.event = Relocator.Event(++id, o, first)
                rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                h.shot("relocate/answer_${name}_${if (arabic) "ar" else "en"}")
                val a = rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
                val pill = rule.onAllNodes(hasTestTag("place_pill"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
                assertTrue("$name: inside the screen ($a)", a.left >= 0f && a.right <= width)
                assertTrue("$name: under the capsule ($a, $pill)", a.top >= pill.bottom)
            }
        }
        val dubaiPlace = PrayerProvider.place(RenderHarness.DUBAI)!!
        val barshaPlace = PrayerProvider.place(barsha)!!
        show("updated", barsha, Relocator.Outcome.Found(barshaPlace, moved = true, switched = false))
        show("updated_first", barsha, Relocator.Outcome.Found(barshaPlace, moved = true, switched = false), first = true)
        show("same", barsha, Relocator.Outcome.Found(barshaPlace, moved = false, switched = false))
        show("same_first", barsha, Relocator.Outcome.Found(barshaPlace, moved = false, switched = false), first = true)
        show("switched", barsha, Relocator.Outcome.Found(barshaPlace, moved = true, switched = true))
        show("switched_first", barsha, Relocator.Outcome.Found(barshaPlace, moved = true, switched = true), first = true)
        show("nofix", RenderHarness.DUBAI, Relocator.Outcome.NoFix)
        show("off", RenderHarness.DUBAI, Relocator.Outcome.ServicesOff)
        show("refused", RenderHarness.DUBAI, Relocator.Outcome.Refused(dubaiPlace))
        rig.event = null

        // The button while it searches (animations off here: dimmed, still).
        for (arabic in listOf(false, true)) {
            h.settings = RenderHarness.DUBAI; h.arabic = arabic; rig.refreshing = true
            h.shot("relocate/busy_${if (arabic) "ar" else "en"}")
        }
        rig.refreshing = false
        // The sky's extremes: noon (the palest sky the button stands on) and night; the light theme's page.
        for ((label, at) in listOf("noon" to RenderHarness.at(12, 30), "night" to RenderHarness.at(22, 0), "dawn" to RenderHarness.at(5, 50))) {
            h.clock = at; h.arabic = false
            h.shot("relocate/sky_${label}_en")
        }
        h.theme = com.noor.app.data.ThemeMode.LIGHT; h.clock = RenderHarness.at(12, 30)
        h.shot("relocate/sky_noon_light_en")
        h.arabic = true; h.shot("relocate/sky_noon_light_ar")
        h.theme = com.noor.app.data.ThemeMode.DARK; h.arabic = false; h.clock = RenderHarness.DEFAULT_NOW
    }
}

/**
 * (0.34) The longest answers on the smallest phone at the largest text: they wrap, stay inside the screen, and the
 * button keeps its place. Renders: build/design/relocate/answer_small200_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class RelocateAnswersSmallDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLongestAnswersFit() {
        File("build/design/relocate").mkdirs()
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        h.tabRoute = com.noor.app.Routes.PRAYERS
        val rig = RelocateRig()
        h.start2(tables, rig)
        h.fontScale = 2f
        val width = rule.activity.window.decorView.width.toFloat()
        var id = 0L
        val long = RelocatePlacement.LONG
        for ((name, o) in listOf(
            "switched_first" to Relocator.Outcome.Found(PrayerProvider.place(long)!!, moved = true, switched = true),
            "nofix" to Relocator.Outcome.NoFix,
            "off" to Relocator.Outcome.ServicesOff,
        )) for (arabic in listOf(false, true)) {
            h.settings = long; h.arabic = arabic
            rig.event = null; rule.mainClock.advanceTimeBy(500)
            rig.event = Relocator.Event(++id, o, firstTime = name.endsWith("first"))
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            h.shot("relocate/answer_small200_${name}_${if (arabic) "ar" else "en"}")
            val a = rule.onAllNodes(hasTestTag("locate_answer"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
            assertTrue("$name: inside the screen ($a)", a.left >= 0f && a.right <= width)
        }
    }
}
