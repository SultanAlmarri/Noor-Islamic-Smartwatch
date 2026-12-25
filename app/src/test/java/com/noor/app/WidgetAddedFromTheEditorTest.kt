package com.noor.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptionsStore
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

/**
 * (Night hunt J41, 25 December 2026) A new widget is added from the page that makes it, on every tab, and the page says so once
 * Android's word has come that it is on the home screen; from then on the page is that widget's own: a change reaches it and
 * no longer the defaults for new ones. Until then "Add to home screen" stood only at the end of the fourth tab, nothing said
 * that it had worked (a second tap made a second widget), and a change made after it reached nothing on the home screen.
 * Without that word, and for a widget placed before, the page is as it was. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetAddedFromTheEditorTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val manager get() = AppWidgetManager.getInstance(app)
    private val add = hasText("Add to home screen")
    private val there = hasText("On your home screen")

    private fun settle() {
        val end = System.currentTimeMillis() + 30_000
        var calm = 0
        while (calm < 6 && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(20)
            if (EditorWork.pending.get() == 0) calm++ else calm = 0
        }
    }

    private fun open(extra: Intent.() -> Unit): ActivityScenario<WidgetConfigActivity> =
        ActivityScenario.launch<WidgetConfigActivity>(Intent(app, WidgetConfigActivity::class.java).apply(extra)).also { settle() }
    private fun count(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().size
    private fun tab(name: String) {
        rule.onNode((hasText(name) or hasContentDescription(name)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); settle()
    }
    private fun look(name: String) { tab("Style"); rule.onNode(hasText(name) or hasContentDescription(name)).performClick(); settle() }
    private fun placed() = manager.getAppWidgetIds(ComponentName(app, WidgetKind.TODAY.provider)).toList()
    private fun defaults() = WidgetOptionsStore.defaults(app, WidgetKind.TODAY)
    private fun own(id: Int) = WidgetOptionsStore.load(app, id, WidgetKind.TODAY)

    @Test fun aNewWidgetIsAddedAndThePageBecomesItsOwn() {
        runBlocking { app.container.settings.setOnboardingDone(); app.container.settings.setManualCity("dxb"); app.container.settings.setTheme(ThemeMode.DARK) }
        val shadow = shadowOf(manager)
        shadow.setRequestPinAppWidgetSupported(true)
        // (As on a phone, where Android knows the app's widgets: without it Robolectric's new widget has no provider to its name.)
        shadow.addInstalledProvider(AppWidgetProviderInfo().apply { provider = ComponentName(app, WidgetKind.TODAY.provider) })
        val tabs = listOf("Style", "Colours", "Show", "More")

        // 1. In sight on every tab, once.
        val page = open { putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.TODAY.name) }
        for (t in tabs) { tab(t); assertEquals("\"Add\" on the tab $t", 1, count(add)); rule.onNode(add).assertIsDisplayed() }
        assertEquals("nothing is said before it is there", 0, count(there))

        // 2. What is chosen before is the default for new ones, as ever.
        look("Dark")
        assertEquals(WidgetBackground.DARK, defaults().background)

        // 3. Added: said, no second "Add", the tab kept, nothing to undo.
        tab("Colours")
        rule.onNode(add).performClick(); settle()
        assertEquals("widgets on the home screen", 1, placed().size)
        val id = placed().single()
        assertEquals("it is said", 1, count(there)); rule.onNode(there).assertIsDisplayed()
        assertEquals("no second \"Add\"", 0, count(add))
        assertTrue("the tab is kept", rule.onNode((hasText("Colours") or hasContentDescription("Colours")) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .fetchSemanticsNode().config.getOrElseNullable(SemanticsProperties.Selected) { null } == true)

        // 4. A change now reaches the widget, and no longer the defaults.
        look("Light")
        assertEquals("the widget added", WidgetBackground.LIGHT, own(id).background)
        assertEquals("the defaults for new ones", WidgetBackground.DARK, defaults().background)

        // 5. The home screen says its size: the page shows the widget as it stands there.
        shadow.updateSize(id, 303, 272)
        page.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); page.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED); settle()
        page.onActivity { a -> assertEquals("the size shown", 303 to 272, a.shownSize) }
        assertEquals("the day's list at 303x272", WidgetLayout.LIST, own(id).layout)
        assertEquals("the look chosen stays", WidgetBackground.LIGHT, own(id).background)

        // 6. Made again (a turn of the phone): still that widget's page, still said.
        page.recreate(); settle()
        assertEquals(1, count(there)); assertEquals(0, count(add))
        look("Dark"); assertEquals(WidgetBackground.DARK, own(id).background)
        page.close()

        // 7. A widget placed before: neither the button nor the words.
        val before = open { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
        for (t in tabs) { tab(t); assertEquals(0, count(add)); assertEquals(0, count(there)) }
        before.close()

        // 8. Word of a widget that is not this page's: the page stays as it is.
        val other = shadow.createWidget(com.noor.app.widget.NextPrayerWidget::class.java, R.layout.widget_v3)
        val waiting = open { putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.TODAY.name) }
        for (wrong in listOf(other, 987654, AppWidgetManager.INVALID_APPWIDGET_ID)) {
            app.sendBroadcast(Intent(WidgetConfigActivity.ACTION_PLACED).setPackage(app.packageName).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wrong)); settle()
            assertEquals(1, count(add)); assertEquals(0, count(there))
        }
        waiting.close()

        // 9. A home screen that cannot be asked: no button, as before.
        shadow.setRequestPinAppWidgetSupported(false)
        val cannot = open { putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.TODAY.name) }
        for (t in tabs) { tab(t); assertEquals(0, count(add)); assertEquals(0, count(there)) }
        cannot.close()
    }

    private fun org.robolectric.shadows.ShadowAppWidgetManager.updateSize(id: Int, w: Int, h: Int) = manager.updateAppWidgetOptions(id, Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
    })
}
