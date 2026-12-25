package com.noor.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.settings.WidgetsScreen
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.Widgets
import com.noor.app.widget.editor.EditorWork
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import kotlin.math.abs

/**
 * (26 December 2026) A widget's look chosen on a phone whose storage takes nothing more. "This could not be saved." was said, and
 * yet the widget and the Widgets page went on showing the new look until Minhad's process ended (Android keeps it in memory).
 * Now, once it is known, what stood before is back everywhere: in the options, on the widget, on the Widgets page and in the
 * editor itself. It is said once; with room again the same choice is kept; and a widget removed meanwhile stays gone.
 * One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetLookPutBackTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val manager get() = AppWidgetManager.getInstance(app)

    private fun settle(rounds: Int = 6) {
        val end = System.currentTimeMillis() + 30_000
        var calm = 0
        while (calm < rounds && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(20)
            if (EditorWork.pending.get() == 0) calm++ else calm = 0
        }
        runBlocking { Widgets.quiet() }
    }

    /** A disk that takes nothing: a file stands where the folder of the app's small files was. */
    private fun disk(takes: Boolean) { File(app.dataDir, "shared_prefs").run { deleteRecursively(); if (!takes) writeText("") } }
    /** Put on the home screen as the app does it: Android then knows whose widget it is, and its editor opens for it. */
    private fun place(): Int {
        val date = ComponentName(app, WidgetKind.DATE.provider); val before = manager.getAppWidgetIds(date).toSet()
        assertTrue(manager.requestPinAppWidget(date, null, null))
        return manager.getAppWidgetIds(date).single { it !in before }
    }
    private fun own(id: Int) = WidgetOptionsStore.load(app, id, WidgetKind.DATE)
    private fun brightness(v: View): Double {
        val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        var sum = 0L; var n = 0
        for (y in 0 until b.height step 3) for (x in 0 until b.width step 3) { val p = b.getPixel(x, y); sum += (p shr 16 and 255) + (p shr 8 and 255) + (p and 255); n++ }
        return sum / 3.0 / n
    }
    private fun choose(look: String) {
        rule.onNode((hasText("Style") or hasContentDescription("Style")) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); settle()
        rule.onNode(hasText(look) or hasContentDescription(look)).performClick(); settle()
    }

    @Test fun whatTheDiskRefusedIsTakenBackEverywhere() {
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb"); app.container.settings.setTheme(ThemeMode.DARK) }
        val shadow = shadowOf(manager)
        shadow.setRequestPinAppWidgetSupported(true)
        shadow.addInstalledProvider(AppWidgetProviderInfo().apply { provider = ComponentName(app, WidgetKind.DATE.provider) })
        val id = place()
        WidgetOptionsStore.save(app, id, WidgetKind.DATE.defaults.copy(background = WidgetBackground.DARK))
        runBlocking { Widgets.refresh(app) }
        assertTrue("there is room", WidgetOptionsStore.written(app))
        val before = own(id)
        assertEquals(WidgetBackground.DARK, before.background)

        // The Widgets page, on show; its picture of the widget, and the widget's own.
        val list = ActivityScenario.launch(ComponentActivity::class.java)
        list.onActivity { a -> a.setContent { CompositionLocalProvider(LocalAmbientMotion provides false) { NoorTheme(ThemeMode.DARK) { NoorBackground { WidgetsScreen(PaddingValues()) {} } } } } }
        settle(20)
        // (Its small pictures are made beside the main thread: it is looked at once it has stood still for a while.)
        fun page(): Double {
            var b = -1.0; var still = 0; val end = System.currentTimeMillis() + 30_000
            while (still < 12 && System.currentTimeMillis() < end) { settle(3); val was = b; list.onActivity { a -> b = brightness(a.window.decorView) }; if (abs(b - was) < 0.005) still++ else still = 0 }
            assertTrue("the page stands still", still >= 12)
            return b
        }
        fun widget() = brightness(shadow.getViewFor(id).also { v ->
            v.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 400, 200) })
        val pageDark = page(); val widgetDark = widget()

        // Its editor, over the page: "Light", and the disk takes nothing.
        val editor = ActivityScenario.launch<WidgetConfigActivity>(Intent(app, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        settle()
        disk(takes = false)
        choose("Light")
        assertEquals("shown while it is being chosen", WidgetBackground.LIGHT, own(id).background)
        val widgetLight = widget()
        assertTrue("the light widget is the brighter one ($widgetDark, $widgetLight)", widgetLight > widgetDark + 20)
        // (As Android does it: the page under the editor is on show again first, and only then has the editor stopped.)
        list.moveToState(Lifecycle.State.STARTED); list.moveToState(Lifecycle.State.RESUMED); settle(20)
        val pageLight = page()
        assertTrue("the Widgets page shows it too ($pageDark, $pageLight)", pageLight > pageDark + 0.5)
        val said = ShadowToast.shownToastCount()
        editor.moveToState(Lifecycle.State.CREATED); settle(20)

        assertEquals("said once", said + 1, ShadowToast.shownToastCount())
        assertEquals("the options of before", before, own(id))
        assertTrue("the widget as before: ${widget()} (dark $widgetDark, light $widgetLight)", abs(widget() - widgetDark) < (widgetLight - widgetDark) / 4)
        val pageAfter = page()
        assertTrue("the Widgets page as before: $pageAfter (dark $pageDark, light $pageLight)", abs(pageAfter - pageDark) < (pageLight - pageDark) / 4)

        // Back in the editor: it shows what stands; and leaving it without a new choice says nothing.
        editor.moveToState(Lifecycle.State.RESUMED); settle()
        rule.onNode((hasText("Style") or hasContentDescription("Style")) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); settle()
        fun chosen(look: String) = rule.onNode(hasText(look) or hasContentDescription(look)).fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.Selected) { null }
        assertEquals("the editor's Light", false, chosen("Light")); assertEquals("the editor's Dark", true, chosen("Dark"))
        editor.moveToState(Lifecycle.State.CREATED); settle()
        assertEquals("nothing chosen, nothing said", said + 1, ShadowToast.shownToastCount())

        // A widget removed after a choice the disk refused: nothing of it comes back.
        val gone = place()
        WidgetOptionsStore.save(app, gone, before.copy(background = WidgetBackground.GLASS))
        WidgetOptionsStore.save(app, gone, before.copy(background = WidgetBackground.LIGHT))
        WidgetOptionsStore.delete(app, intArrayOf(gone))
        WidgetOptionsStore.written(app)
        assertEquals("a removed widget's options stay gone", false, WidgetOptionsStore.has(app, gone))

        // There is room again: the same choice is kept.
        disk(takes = true)
        editor.moveToState(Lifecycle.State.RESUMED); settle()
        choose("Light")
        editor.moveToState(Lifecycle.State.CREATED); settle()
        assertEquals("nothing is said", said + 1, ShadowToast.shownToastCount())
        assertEquals("kept", WidgetBackground.LIGHT, own(id).background)
        assertTrue("on the disk", "bg=LIGHT" in File(app.dataDir, "shared_prefs/minhad_widgets.xml").readText())
        editor.close(); list.close()
    }
}
