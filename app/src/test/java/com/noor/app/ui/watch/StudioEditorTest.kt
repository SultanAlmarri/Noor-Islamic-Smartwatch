package com.noor.app.ui.watch

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.SendState
import com.noor.app.ui.watch.studio.StudioActions
import com.noor.app.ui.watch.studio.StudioCard
import com.noor.app.ui.watch.studio.StudioHome
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.app.ui.watch.studio.sendState
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Ambient
import com.noor.prayer.face.Element
import com.noor.prayer.face.ElementSize
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Hands
import com.noor.app.ui.watch.studio.hasDigitalTime
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Minhad Studio's editor as a person uses it (0.33: two modes round one watch), in English and Arabic. The six things a
 * normal person tries first are each done here through the screen itself, by the touches counted in
 * docs/STUDIO_033_NOTES.md: use the Sport face; put the Hijri date at the top; make the time bigger; change the colour
 * to green; remove the seconds; make always-on show only the time. Then everything the editor of 0.32 could do is
 * reached once (a place's size, colour, tap and words; moving by a drag on the watch and by "Move to"; the palettes,
 * background, font; hands, marks, ring, seconds; the always-on looks and what stays; language, numbers and clock;
 * Undo, Redo, Reset with its question; saving, renaming, deleting with Undo), and each state of "Set on my watch".
 * Renders go to build/screenshots (software renders, for review); every text and label of an Arabic screen is checked
 * for Latin letters (product names allowed), every English one for Arabic letters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StudioEditorTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "", arabicDigits = false, use24h = false, updatedAtEpochMs = 1L,
    )
    private val problems = mutableListOf<String>()
    private val moment: ZonedDateTime = ZonedDateTime.of(2026, 11, 29, 19, 3, 20, 0, ZoneId.of("Asia/Dubai"))

    private var arabic by mutableStateOf(false)
    private var s by mutableStateOf(StudioState(FaceTemplates.HORIZON))
    private var status by mutableStateOf(StudioStatus.NONE)
    private var link by mutableStateOf(WatchLink(true, "Galaxy Watch5 Pro"))
    private var card by mutableStateOf(false)
    private var fresh by mutableIntStateOf(0)
    private var startCustomising = false
    private var sends = 0

    /** The view model's behaviour, without its storage and its watch. */
    private val actions = StudioActions(
        edit = { f -> val n = f(s.design); if (n != s.design) s = s.copy(design = n, undo = s.undo + s.design, redo = emptyList(), hint = false) },
        undo = { s.undo.lastOrNull()?.let { p -> s = s.copy(design = p, undo = s.undo.dropLast(1), redo = s.redo + s.design) } },
        redo = { s.redo.lastOrNull()?.let { p -> s = s.copy(design = p, redo = s.redo.dropLast(1), undo = s.undo + s.design) } },
        select = { slot -> s = s.copy(selected = if (s.selected == slot) null else slot) },
        ambient = { on -> s = s.copy(ambient = on) },
        use = { d -> if (d != s.design) s = s.copy(design = d, undo = s.undo + s.design, redo = emptyList(), selected = null) },
        save = { name -> val d = s.design.copy(id = if (s.design.id.startsWith("my_")) s.design.id else "my_${s.saved.size + 1}", name = name); s = s.copy(design = d, saved = listOf(d) + s.saved.filter { it.id != d.id }) },
        delete = { id -> s = s.copy(saved = s.saved.filter { it.id != id }) },
        send = { sends++; s = s.copy(sentDesign = s.design, sentAt = 1L) },
        rename = { id, name -> s = s.copy(saved = s.saved.map { if (it.id == id) it.copy(name = name) else it }, design = if (s.design.id == id) s.design.copy(name = name) else s.design) },
        restore = { d -> s = s.copy(saved = listOf(d) + s.saved) },
    )

    @Test fun editInBothLanguages() {
        rule.setContent {
            val base = LocalContext.current
            val conf = Configuration(base.resources.configuration).apply {
                val l = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
                setLocale(l); setLayoutDirection(l)
            }
            val ctx = base.createConfigurationContext(conf)
            CompositionLocalProvider(LocalContext provides ctx, LocalConfiguration provides conf, LocalAmbientMotion provides false,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) {
                    NoorBackground {
                        if (card) Box(Modifier.padding(16.dp)) { StudioCard(s.design, dubai, status == StudioStatus.SHOWING, onOpen = {}) }
                        else androidx.compose.runtime.key(fresh) {
                            StudioHome(PaddingValues(top = 24.dp), s, dubai, status, link, actions, {}, clock = moment, startCustomising = startCustomising)
                        }
                    }
                }
            }
        }
        fun text(t: String) = rule.onAllNodes(hasText(t)).onFirst()
        fun tap(t: String) { println("StudioEditorTest: tap $t"); text(t).performClick(); rule.waitForIdle() }
        /** The clock driven by hand while words are typed (the field holds the focus and its cursor blinks). */
        fun pump() = repeat(8) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        fun typing(block: () -> Unit) { rule.mainClock.autoAdvance = false; try { block() } finally { pump(); rule.mainClock.autoAdvance = true; rule.waitForIdle() } }
        fun tapNow(t: String) { println("StudioEditorTest: tap $t (clock by hand)"); text(t).performClick(); pump() }
        fun said(d: String) = rule.onAllNodes(hasContentDescription(d)).onFirst()
        /** One of the four tabs under the watch (the tool beside the watch has the same word, "Always-on"). */
        fun tab(t: String) { println("StudioEditorTest: tab $t"); rule.onNode(hasText(t) and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick(); rule.waitForIdle() }
        /** Undo and Redo: signs in the bar (0.33's review round: the editors' one place for them), named for TalkBack. */
        fun undo() { println("StudioEditorTest: Undo (bar)"); rule.onNode(hasContentDescription("Undo") and hasClickAction()).performClick(); rule.waitForIdle() }
        fun redo() { println("StudioEditorTest: Redo (bar)"); rule.onNode(hasContentDescription("Redo") and hasClickAction()).performClick(); rule.waitForIdle() }
        val stage = "Your watch face. The list under it changes each place."
        /** A touch on the watch, at a point of its face in the face's own measures (the centre 0,0; the rim at 1). */
        // (In the watch's bounds as they are seen: customising, the watch is scaled by a layer, and a touch is placed in
        // what is seen, not in the size it was laid out at.)
        fun face(x: Float, y: Float): Offset = rule.onNodeWithContentDescription(stage).fetchSemanticsNode().boundsInRoot
            .let { Offset(it.width / 2f * (1f + x), it.height / 2f * (1f + y)) }
        fun touchFace(slot: Slot) {
            println("StudioEditorTest: touch the watch at $slot")
            val at = FaceGeometry.box(slot, s.design).let { face(it.cx, it.cy) }
            rule.onNodeWithContentDescription(stage).performTouchInput { click(at) }; rule.waitForIdle()
        }

        // ---- Choose: the gallery. A face and two buttons; the watch in reach is named. ----
        shot("90_studio_en", "Customise")
        text("Horizon").assertExists(); text("Set on my watch").assertExists(); text("Galaxy Watch5 Pro is connected").assertExists()
        assertEquals("Design 1 of 9", contentDescriptions().first { it.startsWith("Design ") })

        // Task 1, "use the Sport face": swipe to it, one button.
        repeat(3) { rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.8f, endX = right * 0.2f) }; rule.waitForIdle() }
        text("Sport").assertExists()
        text("Heart rate and steps here are samples. Your watch shows your own.").assertExists()
        shot("100_studio_gallery_sport_en", "Heart rate, steps")
        assertEquals("looking is not choosing", FaceTemplates.HORIZON, s.design)
        tap("Set on my watch")
        assertEquals(FaceTemplates.SPORT, s.design); assertEquals(1, sends)
        status = StudioStatus.SHOWING; rule.waitForIdle()
        text("On your watch").assertExists()

        // ---- Customise: the watch is the editor. ----
        tap("Customise")
        for (t in listOf("Layout", "Colours", "Dial", "Reset", "Done")) text(t).assertExists()
        for (t in listOf("Undo", "Redo")) said(t).assertExists()
        text("Sport").assertExists() // the bar now names the design
        // Task 5, "remove the seconds": tap the time on the watch; its sheet has the switch.
        touchFace(Slot.CENTER)
        assertEquals(Slot.CENTER, s.selected)
        text("SHOW HERE").assertExists()
        tap("Show seconds")
        assertFalse(s.design.seconds)
        // (One "Done" at a time: the sheet's own while it is open; the bar's comes back when it closes.)
        assertEquals(1, rule.onAllNodes(hasText("Done")).fetchSemanticsNodes().size)
        tap("Done"); assertNull(s.selected)
        // (Changed since it was sent: the bar says so, and the button is the main one again.)
        text("Your changes are not on your watch yet.").assertExists()
        assertEquals(SendState.CHANGED, sendState(s, s.design, status, link))

        // Back to Horizon for the rest (Undo twice: the switch, then the choice of Sport).
        undo(); undo(); assertEquals(FaceTemplates.HORIZON, s.design)
        shot("91_studio_customise_en", "Tap anything on the watch")

        // Task 2, "put the Hijri date at the top": tap the top of the watch, tap its picture.
        touchFace(Slot.UPPER)
        assertEquals(Slot.UPPER, s.selected)
        shot("92_studio_place_en", "SHOW HERE")
        tap("Hijri date")
        assertEquals(Element.HIJRI, s.design.at(Slot.UPPER)!!.element)
        // The same sheet: size, colour, what a tap opens, and moving without a drag.
        tap("Large"); assertEquals(ElementSize.L, s.design.at(Slot.UPPER)!!.size)
        println("StudioEditorTest: colour Main text"); said("Main text").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(com.noor.prayer.face.ColorRole.TEXT, s.design.at(Slot.UPPER)!!.color)
        // ("Qibla" is also one of the pictures above: the second is what a tap opens.)
        println("StudioEditorTest: tap opens Qibla"); rule.onAllNodes(hasText("Qibla"))[1].performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(com.noor.prayer.face.TapAction.QIBLA, s.design.at(Slot.UPPER)!!.tapAction)
        // (Its chip is the last of a row that scrolls sideways inside the sheet that scrolls down: touched by its action.
        // performScrollTo on it never came back under Robolectric. The page is composed once for the move, not again
        // and again: counted frame by frame with the clock by hand.)
        rule.mainClock.autoAdvance = false
        val h0 = com.noor.app.ui.watch.studio.StudioPerf.home
        said("Move to Bottom").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        repeat(6) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        assertTrue("the page was composed ${com.noor.app.ui.watch.studio.StudioPerf.home - h0} times for one move", com.noor.app.ui.watch.studio.StudioPerf.home - h0 <= 2)
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        assertEquals(Element.HIJRI, s.design.at(Slot.LOWER)!!.element); assertEquals(Element.COUNTDOWN, s.design.at(Slot.UPPER)!!.element)
        assertEquals("the sheet follows what was moved", Slot.LOWER, s.selected)
        // "Nothing" clears the place; words can be written.
        typing {
            tapNow("Words"); assertEquals(Element.LABEL, s.design.at(Slot.LOWER)!!.element)
            text("Nothing").performScrollTo().performClick(); pump(); assertNull(s.design.at(Slot.LOWER))
        }
        tap("Done")
        s = s.copy(design = FaceTemplates.HORIZON, undo = emptyList(), redo = emptyList()); rule.waitForIdle()

        // Moving by hand: drag the Hijri date (upper) down onto the next prayer (lower); the two swap.
        val from = FaceGeometry.box(Slot.TOP, s.design).let { face(it.cx, it.cy) }; val to = FaceGeometry.box(Slot.BOTTOM, s.design).let { face(it.cx, it.cy) }
        val mid = face(0f, 0f)
        println("StudioEditorTest: drag"); rule.onNodeWithContentDescription(stage).performTouchInput { down(from); moveTo(mid); moveTo(to); up() }
        rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        assertEquals(Element.HIJRI, s.design.at(Slot.BOTTOM)!!.element); assertEquals(Element.NEXT_PRAYER, s.design.at(Slot.TOP)!!.element)
        undo(); assertEquals(FaceTemplates.HORIZON, s.design)
        redo(); assertEquals(Element.HIJRI, s.design.at(Slot.BOTTOM)!!.element)
        undo()

        // The list under the watch says the same in words, and opens the same sheet.
        println("StudioEditorTest: list row"); said("Lower: Next prayer").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(Slot.BOTTOM, s.selected); tap("Done")

        // Task 3, "make the time bigger": tap the time, tap a size.
        touchFace(Slot.CENTER); tap("Extra large")
        assertEquals(ElementSize.XL, s.design.at(Slot.CENTER)!!.size)
        tap("Done"); undo()

        // Task 4, "change the colour to green": the Colours tab, the green swatch.
        tab("Colours")
        said("Emerald").performClick(); rule.waitForIdle()
        assertEquals(FaceTemplates.Palette.EMERALD, FaceTemplates.Palette.of(s.design.theme))
        said("Emerald").assertIsSelected()
        shot("93_studio_colours_en", "BACKGROUND")
        tap("Gradient"); assertEquals(com.noor.prayer.face.Background.GRADIENT, s.design.theme.background)
        // (0.35: the backgrounds are two rows now; the fonts are further down.)
        text("Kufi").performScrollTo(); tap("Kufi"); assertEquals(com.noor.prayer.face.FaceFont.KUFI, s.design.theme.font)
        // One's own colours, and the face's language and numbers, each behind one row.
        said("Your own colours").performScrollTo().performClick(); rule.waitForIdle()
        for (t in listOf("Highlights", "Main text", "Small text", "Background colour")) text(t).assertExists()
        tap("Highlights"); text("Choose a colour").assertExists(); tap("Done")
        tap("Done")
        text("Language and numbers").performScrollTo().performClick(); rule.waitForIdle()
        // (0.35: the digits are samples of themselves, "٠١٢٣", named by their word.)
        said("Arabic-Indic").performClick(); rule.waitForIdle(); assertEquals(com.noor.prayer.face.FaceDigits.ARABIC, s.design.digits)
        text("\u0660\u0661\u0662\u0663").assertExists()
        tap("Arabic"); assertEquals(com.noor.prayer.face.FaceLanguage.AR, s.design.language)
        tap("24-hour"); assertEquals(com.noor.prayer.face.FaceClock.H24, s.design.clock)
        tap("Done")
        s = s.copy(design = FaceTemplates.HORIZON); rule.waitForIdle()

        // The dial: hands, hour marks, the ring, the seconds, each a picture.
        tab("Dial")
        // (Horizon tells the time in numbers: the tab says, before the choice, that hands take their place; then they
        // do, so the hands never cover the time. 0.33's review: Classic hands over "3:03".)
        text("This face shows the time in digits. Choosing hands, or hour numbers, takes the digits off.").assertExists()
        tap("Classic"); assertEquals(Hands.CLASSIC, s.design.hands)
        assertFalse("hands took the time in digits' place", s.design.hasDigitalTime)
        undo(); assertTrue(s.design.hasDigitalTime); assertEquals(Hands.NONE, s.design.hands)
        // Hour numbers need the edge: Horizon has its date at the Top and its countdown at the Bottom, so Numbers is not
        // offered, and the tab says what would make room. (0.33's review: 10, 11, 1, 2 ran into the dates.)
        text("Hour numbers need Top and Bottom to be empty.").assertExists()
        val before = s.design
        rule.onNode(hasText("Numbers") and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton), useUnmergedTree = false).assertIsNotEnabled()
        assertEquals(before, s.design)
        tap("Lines"); assertEquals(com.noor.prayer.face.Marks.MINUTES, s.design.marks)
        text("Whole day").performScrollTo(); tap("Whole day"); assertEquals(com.noor.prayer.face.Edge.DAY_DIAL, s.design.edge)
        shot("94_studio_dial_en", "HOUR MARKS")
        text("Seconds").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(s.design.seconds)
        s = s.copy(design = FaceTemplates.HORIZON); rule.waitForIdle()

        // Task 6, "make always-on show only the time": its tab (the watch goes to sleep), one picture.
        tab("Always-on")
        assertTrue("the watch shows the always-on look while its tab is open", s.ambient)
        text("This is how it looks while your watch sleeps.").assertExists()
        tap("Time only"); assertEquals(Ambient.TIME_ONLY, s.design.ambient)
        shot("95_studio_aod_en", "WHILE YOUR WATCH SLEEPS")
        // "You choose": what is on the face, each with a switch (the time always stays).
        tap("You choose")
        text("Hijri date").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(Slot.TOP in s.design.ambientSlots)
        text("Protect the screen").performScrollTo().performClick(); rule.waitForIdle(); assertFalse(s.design.pixelShift)
        text("Outlined numbers").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(s.design.ambientOutline)
        tab("Layout"); assertFalse("awake again on another tab", s.ambient)

        // Reset asks first, and goes back to the preset as one step that Undo takes back.
        said("Back to how this design started").performClick(); rule.waitForIdle()
        assertTrue("Reset did not ask", s.design != FaceTemplates.HORIZON)
        tap("Reset design"); assertEquals(FaceTemplates.HORIZON, s.design)
        undo(); assertTrue(s.design != FaceTemplates.HORIZON)

        // Done: back to the gallery, where the changed face says so and offers to keep a copy among one's designs.
        tap("Done")
        text("Customise").assertExists(); text("Edited").assertExists()
        // Saving: a name is suggested.
        typing {
            tapNow("Save as my design")
            text("Name this design").assertExists(); text("My face 1").assertExists()
            rule.onNode(hasText("Save")).performClick(); pump()
        }
        assertEquals(1, s.saved.size); assertEquals("My face 1", s.design.name)
        text("Saved to your designs").assertExists()

        // The saved design has its own page after the five; rename, delete, and Undo.
        text("My design").assertExists(); text("Customise").assertExists()
        shot("96_studio_mine_en", "My design")
        // (Changed after it was saved: its page shows the changes, but Undo of a deletion brings back what was saved.)
        val asSaved = s.saved[0]
        s = s.copy(design = s.design.copy(seconds = !s.design.seconds)); rule.waitForIdle()
        text("My design · Edited").assertExists()
        // One's own design, changed since it was saved: "Save changes" keeps them under its name, at once.
        text("Save changes").assertExists()
        typing { tapNow("Rename"); text("Rename this design").assertExists(); tapNow("Cancel") }
        tap("Delete"); assertTrue(s.saved.isEmpty())
        text("Deleted “My face 1”").assertExists()
        tap("Undo"); assertEquals(1, s.saved.size); assertEquals(asSaved, s.saved[0])

        // ---- The watch's answer, each state at the button ----
        s = StudioState(FaceTemplates.HORIZON, sentAt = 5L); fresh++; rule.waitForIdle()
        status = StudioStatus.PICK; rule.waitForIdle()
        text("One step left, on your watch").assertExists(); text("Touch and hold the watch face, then choose Minhad Studio.").assertExists()
        shot("97_studio_one_step_en", "One step left")
        status = StudioStatus.SENT; rule.waitForIdle(); text("Sent. Waiting for your watch…").assertExists()
        status = StudioStatus.UPDATE; rule.waitForIdle(); text("Your watch needs an update").assertExists()
        status = StudioStatus.UPDATE_LEVEL; rule.waitForIdle(); text("Update Minhad on your watch to show all of this design. The rest shows already.").assertExists()
        status = StudioStatus.ALLOW_HEALTH; rule.waitForIdle(); text("Allow heart rate and steps").assertExists()
        status = StudioStatus.FAILED; rule.waitForIdle(); text("Could not send").assertExists(); text("Try again").assertExists()
        status = StudioStatus.UNSUPPORTED; rule.waitForIdle()
        text("This watch cannot use Minhad Studio").assertExists(); text("Set on my watch").assertIsNotEnabled()
        status = StudioStatus.NONE; link = WatchLink(false); s = s.copy(sentAt = null); rule.waitForIdle()
        text("No watch connected").assertExists(); text("Your design is sent when your watch connects.").assertExists()
        s = s.copy(sending = true); rule.waitForIdle()
        text("Sending…").assertIsNotEnabled()
        s = s.copy(sending = false)

        // ---- Arabic ----
        arabic = true; status = StudioStatus.NONE; link = WatchLink(true, "Galaxy Watch5 Pro")
        s = StudioState(FaceTemplates.CLASSIC, saved = listOf(FaceTemplates.TIMETABLE.copy(id = "my_1", name = "واجهتي"))); fresh++
        shot("98_studio_ar", "تخصيص")
        rule.onRoot().performTouchInput { swipeRight(startX = right * 0.2f, endX = right * 0.8f) }; rule.waitForIdle()
        text("رياضة").assertExists()
        s = StudioState(FaceTemplates.HORIZON, selected = null); startCustomising = true; fresh++
        shot("101_studio_customise_ar", "انقر أي شيء على الساعة")
        text("تحت الوسط").performScrollTo(); rule.waitForIdle()
        s = s.copy(selected = Slot.BOTTOM); status = StudioStatus.UNSUPPORTED
        shot("102_studio_place_ar", "يظهر هنا")
        s = s.copy(selected = null)
        for ((name, wait) in listOf("الألوان" to "الخلفية", "المينا" to "علامات الساعات", "العرض الدائم" to "حماية الشاشة")) { tab(name); checkLanguage("tab $name", wait) }
        shot("103_studio_aod_unsupported_ar", "لا تشغّل استوديو منهاد")

        card = true; status = StudioStatus.SHOWING; arabic = false; s = StudioState(FaceTemplates.HORIZON)
        shot("99_studio_card_en", "Edit face"); assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("All faces")).fetchSemanticsNodes().isNotEmpty())

        assertTrue("Text in the wrong language:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }

    private fun contentDescriptions(): List<String> = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun checkLanguage(name: String, waitFor: String) {
        rule.waitUntil(20_000) { rule.onAllNodes(hasText(waitFor, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        val texts = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text) + listOfNotNull(n.config.getOrNull(SemanticsProperties.PaneTitle))
        }.distinct()
        for (t in texts) {
            if (arabic && Regex("[A-Za-z]").containsMatchIn(t.replace("Wear OS", "").replace(Regex("Galaxy Watch\\S*( Pro| Classic)?"), ""))) problems += "$name (Arabic): \"$t\""
            if (!arabic && Regex("[\\u0600-\\u06FF]").containsMatchIn(t)) problems += "$name (English): \"$t\""
        }
    }

    private fun shot(name: String, waitFor: String) {
        println("StudioEditorTest: $name")
        checkLanguage(name, waitFor)
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(File("build/screenshots").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
