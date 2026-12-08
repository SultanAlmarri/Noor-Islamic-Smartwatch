package com.noor.app.ui.watch

import android.content.Context
import com.noor.app.NoorApplication
import com.noor.app.ui.watch.studio.GalleryKind
import com.noor.app.ui.watch.studio.SendState
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.StudioViewModel
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.app.ui.watch.studio.galleryItems
import com.noor.app.ui.watch.studio.sendState
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What Minhad Studio promises (0.33), held on the real view model and its storage: nothing is lost by looking at
 * another face, by closing the app, by deleting by mistake or by renaming; and the page never says a design is on the
 * watch when it was changed since. And the two things the page is made from: the gallery's pages and the state of
 * "Set on my watch".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StudioLogicTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private fun vm() = StudioViewModel(app)
    private val green = FaceTemplates.Palette.EMERALD

    /** (One test: the app's settings store allows one instance in a process.) */
    @Test fun theStudioKeepsItsPromises() { theStateAtTheButton(); nothingIsLost(); aDesignChangedSinceItWasSentIsNotSaidToBeOnTheWatch() }

    private fun nothingIsLost() {
        var vm = vm()
        assertEquals(FaceTemplates.HORIZON, vm.state.value.design)
        // Horizon, made green; then Sport is chosen. Horizon keeps its green on its own page.
        vm.edit { it.copy(theme = green.apply(it.theme)) }
        val greenHorizon = vm.state.value.design
        vm.use(FaceTemplates.SPORT)
        assertEquals(greenHorizon, vm.state.value.kept[FaceTemplates.HORIZON.id])
        var pages = galleryItems(vm.state.value)
        // (0.35: the five of 0.32, then Night, Mosaic, Daylight and Pilot.)
        assertEquals(listOf("tpl_horizon", "tpl_minimal", "tpl_classic", "tpl_sport", "tpl_timetable", "tpl_night", "tpl_mosaic", "tpl_daylight", "tpl_pilot"), pages.map { it.design.id })
        val n = FaceTemplates.all.size
        assertEquals(greenHorizon, pages[0].design); assertTrue(pages[0].edited); assertFalse(pages[3].edited)

        // The app is closed and opened: the design in hand, and what was kept, are still there.
        vm = vm()
        assertEquals(FaceTemplates.SPORT, vm.state.value.design)
        assertEquals(greenHorizon, vm.state.value.kept[FaceTemplates.HORIZON.id])

        // Back to the green Horizon; Reset returns the preset, and leaving it then keeps nothing of it.
        vm.use(galleryItems(vm.state.value)[0].design)
        assertEquals(greenHorizon, vm.state.value.design)
        vm.use(FaceTemplates.HORIZON)
        vm.use(FaceTemplates.MINIMAL)
        assertNull(vm.state.value.kept[FaceTemplates.HORIZON.id])
        // ...and Undo walks back through all of it, keeping what it leaves.
        vm.edit { it.with(Slot.BOTTOM, Placement(Element.BATTERY)) }
        val minimalWithBattery = vm.state.value.design
        vm.undo(); vm.undo()
        assertEquals(FaceTemplates.HORIZON, vm.state.value.design)
        vm.redo(); vm.redo(); assertEquals(minimalWithBattery, vm.state.value.design)
        vm.undo(); vm.undo(); vm.undo()
        assertEquals(greenHorizon, vm.state.value.design)

        // Saved under a name: a page after the five. Renamed: the name is new everywhere, the place in the list the same.
        vm.save("Green")
        val saved = vm.state.value.design
        assertTrue(saved.id.startsWith("my_")); assertEquals("Green", saved.name)
        vm.use(FaceTemplates.CLASSIC); vm.save("Dress")
        assertEquals(listOf("Dress", "Green"), vm.state.value.saved.map { it.name })
        vm.rename(saved.id, "Emerald Horizon")
        assertEquals(listOf("Dress", "Emerald Horizon"), vm.state.value.saved.map { it.name })
        vm.rename(vm.state.value.design.id, "  Evening  ")
        assertEquals("Evening", vm.state.value.design.name); assertEquals("Evening", vm().state.value.design.name)
        vm.rename(saved.id, "   "); assertEquals("Emerald Horizon", vm.state.value.saved[1].name)
        pages = galleryItems(vm.state.value)
        assertEquals(n + 2, pages.size); assertEquals(GalleryKind.MINE, pages[n].kind); assertEquals(GalleryKind.MINE, pages[n + 1].kind)

        // A saved design, changed and left: its changes stay with it, marked; saved again they are its own.
        vm.edit { it.copy(seconds = !it.seconds) }
        val changed = vm.state.value.design
        vm.use(FaceTemplates.SPORT)
        pages = galleryItems(vm.state.value)
        assertEquals(changed, pages[n].design); assertTrue(pages[n].edited)

        // Deleted, and taken back.
        val gone = vm.state.value.saved.first { it.name == "Emerald Horizon" }
        vm.delete(gone.id)
        assertEquals(listOf("Evening"), vm.state.value.saved.map { it.name })
        vm.restore(gone)
        assertTrue(vm.state.value.saved.any { it == gone }); assertTrue(vm().state.value.saved.any { it == gone })
        // The design in hand, deleted: it is still in hand and still has a page.
        vm.use(gone); vm.delete(gone.id)
        pages = galleryItems(vm.state.value)
        assertEquals(gone, vm.state.value.design)
        assertEquals(GalleryKind.OTHER, pages.first { it.design.id == gone.id }.kind)

        // One of 0.31's presets, in hand since then: a page of its own after the presets.
        vm.use(FaceTemplates.DIAL)
        pages = galleryItems(vm.state.value)
        assertEquals(FaceTemplates.DIAL.id, pages[n].design.id); assertEquals(GalleryKind.OTHER, pages[n].kind)
    }

    private fun aDesignChangedSinceItWasSentIsNotSaidToBeOnTheWatch() {
        // What an earlier visit left: Horizon sent, then made green (the draft), and the app closed.
        val greenHorizon = FaceTemplates.HORIZON.copy(theme = green.apply(FaceTemplates.HORIZON.theme))
        app.getSharedPreferences("minhad_studio", Context.MODE_PRIVATE).edit()
            .putLong("sent_at", 77L).putString("sent_design", FaceTemplates.HORIZON.encode()).putString("draft", greenHorizon.encode()).commit()
        val s = vm().state.value
        assertEquals(FaceTemplates.HORIZON, s.sentDesign); assertEquals(greenHorizon, s.design)
        // The watch reports that it shows what was sent at 77: true of the Horizon it has, not of the green one here.
        assertEquals(SendState.CHANGED, sendState(s, s.design, StudioStatus.SHOWING, WatchLink(true, "Watch")))
    }

    private fun theStateAtTheButton() {
        val watch = WatchLink(true, "Galaxy Watch5 Pro"); val none = WatchLink(false); val unknown = WatchLink()
        val s = StudioState(FaceTemplates.HORIZON)
        fun at(state: StudioState, status: StudioStatus, link: WatchLink = watch, shown: com.noor.prayer.face.FaceDesign = state.design) = sendState(state, shown, status, link)
        assertEquals(SendState.READY, at(s, StudioStatus.NONE))
        assertEquals(SendState.READY, at(s, StudioStatus.NONE, unknown))
        assertEquals(SendState.NO_WATCH, at(s, StudioStatus.NONE, none))
        assertEquals("sent before, no watch in reach now", SendState.NO_WATCH, at(s.copy(sentAt = 5L), StudioStatus.NONE))
        assertEquals(SendState.SENDING, at(s.copy(sending = true), StudioStatus.SHOWING))
        val sent = s.copy(sentAt = 5L, sentDesign = s.design)
        assertEquals(SendState.SENT, at(sent, StudioStatus.SENT))
        assertEquals(SendState.SHOWING, at(sent, StudioStatus.SHOWING))
        assertEquals(SendState.PICK, at(sent, StudioStatus.PICK))
        assertEquals(SendState.UPDATE, at(sent, StudioStatus.UPDATE))
        assertEquals(SendState.UPDATE_LEVEL, at(sent, StudioStatus.UPDATE_LEVEL))
        assertEquals(SendState.ALLOW_HEALTH, at(sent, StudioStatus.ALLOW_HEALTH))
        assertEquals(SendState.UNSUPPORTED, at(sent, StudioStatus.UNSUPPORTED))
        assertEquals(SendState.FAILED, at(sent.copy(sendFailed = true), StudioStatus.FAILED))
        // Changed since it was sent: said before anything the watch reported about the old one.
        val changed = sent.copy(design = FaceTemplates.SPORT)
        for (st in listOf(StudioStatus.SHOWING, StudioStatus.PICK, StudioStatus.SENT, StudioStatus.UPDATE)) assertEquals(SendState.CHANGED, at(changed, st))
        // Another page of the gallery than the design in use: nothing the watch said is about it.
        for (st in listOf(StudioStatus.SHOWING, StudioStatus.PICK, StudioStatus.SENT)) {
            assertEquals(SendState.READY, at(sent, st, shown = FaceTemplates.CLASSIC))
            assertEquals(SendState.NO_WATCH, at(sent, st, none, FaceTemplates.CLASSIC))
        }
        // ...but a watch that cannot run the Studio cannot run that one either, and a failure is a failure.
        assertEquals(SendState.UNSUPPORTED, at(sent, StudioStatus.UNSUPPORTED, shown = FaceTemplates.CLASSIC))
        assertEquals(SendState.FAILED, at(sent, StudioStatus.FAILED, shown = FaceTemplates.CLASSIC))
    }
}
