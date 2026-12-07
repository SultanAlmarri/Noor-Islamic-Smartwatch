package com.noor.wear

import android.content.ComponentName
import android.content.IntentFilter
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.wear.watchface.complications.SystemDataSources
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.GoalProgressComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.NoPermissionComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchReport
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import com.noor.wear.studio.HealthSlots
import com.noor.wear.ui.FacesScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.StudioUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * 0.32 (the owner: heart rate and steps from Samsung Health, which keeps recording everything): the Studio face's two
 * complication slots. Their default sources (Samsung Health's, found among its complication sources, then the system's;
 * without Samsung Health, the system's alone), the numbers taken from what a complication holds ("--" on the face for
 * anything else), the touch areas following the design, the watch reporting the format level it draws, and the face
 * page asking for the complication permission while it is missing, in English and Arabic. Robolectric; no watch, and
 * no Samsung Health (its components here are stand-ins, named as the real ones are not known).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class StudioHealthWearTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var config by mutableStateOf<WatchConfig?>(TestConfigs.dubai("en"))

    private fun shot(name: String, waitFor: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(waitFor, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        Shots.save(Shots.drawView(rule.activity.window.decorView), name)
        val arabic = config?.language == "ar"
        // (Product names stay as they are: Samsung Health, as the phone's tests allow Wear OS.)
        val wrong = wrongLanguageTexts(rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes(), arabic)
            .filter { !arabic || Regex("[A-Za-z]").containsMatchIn(it.replace(Regex("Wear OS|Minhad|Samsung Health"), "")) }
        assertTrue("$name shows text in the wrong language: $wrong", wrong.isEmpty())
    }

    @Test fun samsungHealthOnTheStudioFace() {
        val app = rule.activity.application
        val res = app.resources
        val now = Instant.parse("2026-11-29T10:00:00Z")

        // Default sources: Samsung Health's, found by Android among its complication sources, then the system's.
        val pkg = HealthSlots.SAMSUNG_HEALTH
        val stepsC = ComponentName(pkg, "$pkg.complication.StepsComplicationService")
        val heartC = ComponentName(pkg, "$pkg.complication.HeartRateComplicationService")
        val other = ComponentName(pkg, "$pkg.complication.SleepComplicationService")
        assertEquals(stepsC to heartC, HealthSlots.pick(listOf(other, heartC, stepsC)))
        assertEquals(null to null, HealthSlots.pick(listOf(other)))
        assertEquals(null to null, HealthSlots.samsungSources(app.packageManager)) // no Samsung Health here
        val spm = shadowOf(app.packageManager)
        for (c in listOf(stepsC, heartC, other)) { spm.addServiceIfNotPresent(c); spm.addIntentFilterForService(c, IntentFilter(HealthSlots.ACTION_COMPLICATION)) }
        assertEquals(stepsC to heartC, HealthSlots.samsungSources(app.packageManager))
        val (s, h) = HealthSlots.policies(stepsC, heartC, sdk = 34)
        assertEquals(stepsC, s.primaryDataSource); assertEquals(SystemDataSources.DATA_SOURCE_STEP_COUNT, s.systemDataSourceFallback)
        assertEquals(heartC, h.primaryDataSource); assertEquals(SystemDataSources.DATA_SOURCE_HEART_RATE, h.systemDataSourceFallback)
        val (s0, h0) = HealthSlots.policies(null, null, sdk = 33)
        assertNull(s0.primaryDataSource); assertEquals(SystemDataSources.DATA_SOURCE_STEP_COUNT, s0.systemDataSourceFallback)
        assertEquals(SystemDataSources.NO_DATA_SOURCE, h0.systemDataSourceFallback)

        // The number in a complication: a short text's whole number, a range's or goal's value; nothing else.
        fun short(t: String) = ShortTextComplicationData.Builder(PlainComplicationText.Builder(t).build(), PlainComplicationText.Builder("x").build()).build()
        assertEquals(72, HealthSlots.number(short("72"), res, now))
        assertEquals(6480, HealthSlots.number(short("6,480"), res, now))
        assertEquals(6480, HealthSlots.number(short("٦٬٤٨٠"), res, now))
        assertEquals(72, HealthSlots.number(short("72 bpm"), res, now))
        assertNull(HealthSlots.number(short("6.4K"), res, now))
        assertNull(HealthSlots.number(short("--"), res, now))
        assertEquals(8421, HealthSlots.number(GoalProgressComplicationData.Builder(8421f, 6000f, PlainComplicationText.Builder("8421").build()).build(), res, now))
        assertEquals(64, HealthSlots.number(RangedValueComplicationData.Builder(64f, 0f, 220f, PlainComplicationText.Builder("64").build()).build(), res, now))
        assertNull(HealthSlots.number(NoDataComplicationData(), res, now))
        assertNull(HealthSlots.number(NoPermissionComplicationData.Builder().build(), res, now))
        assertEquals(ComplicationType.SHORT_TEXT, HealthSlots.TYPES.first())

        // A touch reaches the slot only where the design draws its number.
        val screenR = Rect(0, 0, 450, 450)
        fun at(slot: Slot) = FaceGeometry.box(slot, FaceTemplates.SPORT).let { b -> (225 + b.cx * 225).toInt() to (225 + b.cy * 225).toInt() }
        val (ux, uy) = at(Slot.TOP); val (lx, ly) = at(Slot.BOTTOM); val (cx, cy) = at(Slot.CENTER)
        assertTrue(HealthSlots.hits(FaceTemplates.SPORT, Element.HEART_RATE, screenR, ux, uy))
        assertTrue(HealthSlots.hits(FaceTemplates.SPORT, Element.STEPS, screenR, lx, ly))
        assertFalse(HealthSlots.hits(FaceTemplates.SPORT, Element.HEART_RATE, screenR, cx, cy))
        assertFalse("no heart rate on Horizon: no touch goes to Samsung Health", HealthSlots.hits(FaceTemplates.HORIZON, Element.HEART_RATE, screenR, ux, uy))
        val moved = FaceTemplates.SPORT.move(Slot.TOP, Slot.LEFT)
        val (fx, fy) = FaceGeometry.box(Slot.LEFT, moved).let { b -> (225 + b.cx * 225).toInt() to (225 + b.cy * 225).toInt() }
        assertTrue("moved in the editor, the touch area moves with it", HealthSlots.hits(moved, Element.HEART_RATE, screenR, fx, fy))

        // The face page asks for the complication permission while it is missing; then says where the numbers come from.
        assertFalse(HealthSlots.allowed(app))
        screen = { NoorWearTheme(config) { _ -> FacesScreen(config, StudioUi(supported = true, active = true, fromPhone = true), FaceTemplates.SPORT, { true }, showClassic = false) } }
        rule.setContent { NoorWearTheme(config) { _ -> NoorScaffold { screen?.invoke() } } }
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Show Samsung Health on the face"))
        shot("t12_faces_sport_allow", "Show Samsung Health on the face")
        shadowOf(app).grantPermissions(HealthSlots.PERMISSION)
        assertTrue(HealthSlots.allowed(app))
        config = TestConfigs.dubai("ar")
        screen = null; rule.waitForIdle()
        screen = { NoorWearTheme(config) { _ -> FacesScreen(config, StudioUi(supported = true, active = true, fromPhone = true), FaceTemplates.SPORT, { true }, showClassic = false) } }
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Samsung Health", substring = true))
        shot("t13_faces_sport_allowed_ar", "Samsung Health")

        // The watch says which format it draws: the phone gates heart rate and steps on it.
        val r = WatchReport(38, "0.32.0", 34, false, 0, null, false, null, 1L, studioSupported = true, studioLevel = FaceDesign.LEVEL, healthAllowed = true)
        val back = WatchReport.decode(r.encode())!!
        // (0.35: level 3, the Moon, stars, the pattern, bars and quarters.)
        assertEquals(3, back.studioLevel); assertEquals(FaceDesign.LEVEL, back.studioLevel); assertEquals(true, back.healthAllowed)
        assertNull(WatchReport.decode(r.copy(studioLevel = null, healthAllowed = null).encode())!!.studioLevel)
    }
}
