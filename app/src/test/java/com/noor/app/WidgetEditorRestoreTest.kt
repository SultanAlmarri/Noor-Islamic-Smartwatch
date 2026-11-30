package com.noor.app

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.data.ThemeMode
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorPart
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.WidgetEditor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) The widget editor keeps its place: after the page is made again from its saved state (a turn of the phone,
 * the process ended while the person was at the home screen) the options are as they were left (they are saved at each
 * change), and so are the tab, the part chosen and what can be undone. And the real page: a widget placed, edited,
 * the page made again; leaving it by Back keeps the widget (result OK from the start). One test method.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetEditorRestoreTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theEditorKeepsItsPlace() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb") }
        val at = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val start = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        // As the page: what is saved is what the page opens on when it is made again.
        var store = start
        var m: EditorModel? = null
        val tester = StateRestorationTester(rule)
        tester.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) { NoorBackground { WidgetEditor(WidgetKind.NEXT, store, 360 to 176, { store = it }, {}, at = at, model = { m = it }) } }
            }
        }
        fun settle() { repeat(12) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(20) } }
        settle()
        rule.runOnIdle {
            m!!.set(m!!.o.copy(hijri = true)); m!!.set(m!!.o.copy(background = WidgetBackground.DARK)); m!!.set(m!!.o.copy(seconds = false))
            m!!.undo()
            m!!.choose(EditorPart.COUNT)
        }
        settle()
        val before = m!!
        val o = before.o; val past = before.past.toList(); val ahead = before.ahead.toList()
        assertEquals(o, store); assertEquals(2, past.size); assertEquals(1, ahead.size)
        tester.emulateSavedInstanceStateRestore()
        settle()
        val after = m!!
        assertTrue("a new page was made", after !== before)
        assertEquals("the options", o, after.o)
        assertEquals("the tab", EditorTab.SHOW, after.tab); assertEquals("the part", EditorPart.COUNT, after.part)
        assertEquals("what can be undone", past, after.past.toList()); assertEquals("what can be done again", ahead, after.ahead.toList())
        // And it still works: Redo, then Undo twice.
        rule.runOnIdle { after.redo() }; settle()
        assertFalse(store.seconds)
        rule.runOnIdle { after.undo(); after.undo() }; settle()
        assertEquals(start.copy(hijri = true), store)

        // The real page, for a placed widget: its options are kept at each change and read again when it is made again.
        val manager = Shadows.shadowOf(AppWidgetManager.getInstance(app))
        val id = manager.createWidget(com.noor.app.widget.NextPrayerWidget::class.java, R.layout.widget_v3)
        WidgetOptionsStore.save(app, id, WidgetOptions(background = WidgetBackground.LIGHT, hijri = true, layout = WidgetLayout.WIDE))
        val controller = Robolectric.buildActivity(WidgetConfigActivity::class.java, Intent(app, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup()
        val page = controller.get()
        // Leaving it at any moment keeps the widget: the result is OK from the start, with the widget's id.
        val result = Shadows.shadowOf(page)
        assertEquals(android.app.Activity.RESULT_OK, result.resultCode)
        assertEquals(id, result.resultIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
        controller.recreate()
        assertEquals(WidgetBackground.LIGHT, WidgetOptionsStore.load(app, id, WidgetKind.NEXT).background)
        assertTrue(WidgetOptionsStore.load(app, id, WidgetKind.NEXT).hijri)
        controller.pause().stop().destroy()
    }
}
