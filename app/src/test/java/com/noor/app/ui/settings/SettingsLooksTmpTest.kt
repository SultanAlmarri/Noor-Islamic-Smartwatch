package com.noor.app.ui.settings

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import com.noor.app.ui.adhan.Segmented
import com.noor.app.ui.components.Sign
import com.noor.app.ui.theme.NoorTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures only, not to be committed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h1100dp-xxhdpi")
class SettingsLooksTmpTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Test fun pictures() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setRealWeather(true) }
        val h = RenderHarness(rule).apply { theme = ThemeMode.DARK }
        val turn = mutableIntStateOf(0)
        var page: @Composable (PaddingValues) -> Unit = {}
        h.screen = { pad -> key(turn.intValue) { page(pad) } }
        h.start()
        fun settle() { repeat(8) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
        fun open(p: @Composable (PaddingValues) -> Unit) { page = p; turn.intValue++; settle() }
        fun sheet(name: String) {
            val a = rule.activity.window.decorView; val bmp = android.graphics.Bitmap.createBitmap(a.width, a.height, android.graphics.Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(bmp)
            a.draw(cv); cv.drawColor(0x73000000); org.robolectric.shadows.ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }?.window?.decorView?.draw(cv)
            java.io.File("build/design/$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            rule.onAllNodes(hasText(if (h.arabic) "تم" else "Done") and hasClickAction()).fetchSemanticsNodes().size
        }
        for (ar in listOf(false, true)) for (dark in listOf(true, false)) {
            h.arabic = ar; h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            val l = (if (ar) "ar" else "en") + (if (dark) "_dark" else "_light")
            open { SettingsScreen(it, {}) }; h.shot("new_settings_$l")
            val c = rule.activity.createConfigurationContext(android.content.res.Configuration(rule.activity.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(if (ar) "ar" else "en")) })
            rule.onAllNodes(hasText(c.getString(R.string.settings_calculation)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle()
            h.shot("new_times_$l")
            h.shot("new_times_$l"); rule.onAllNodes(hasText(c.getString(R.string.adjustments)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(); sheet("new_adjust_$l"); open { SceneryScreen(it, {}) }; h.shot("new_scenery_$l")
            open { SceneryScreen(it, {}, atWeather = true) }; h.shot("new_weather_$l")
        }
        h.arabic = false
        for (old in listOf(true, false)) for (ar in listOf(false, true)) for (dark in listOf(true, false)) {
            h.arabic = ar; h.theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            val d = java.time.LocalDate.of(2026, 12, 26)
            open { com.noor.app.ui.today.CalendarPicker(d, d, 0, com.noor.app.util.Formatter(ar, com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12), {}, startHijri = true, onTimetable = {}, onComing = {}, onHijriStep = if (old) null else ({}), modifier = Modifier.padding(top = 60.dp, start = 12.dp, end = 12.dp)) }
            h.shot((if (old) "old" else "new") + "_calendar_" + (if (ar) "ar" else "en") + (if (dark) "_dark" else "_light"))
        }
        h.fontScale = 1.3f; h.arabic = false; h.theme = ThemeMode.DARK
        open { SettingsScreen(it, {}) }
        rule.onAllNodes(hasText("Prayer times") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(); h.shot("new_times_large")
        rule.onAllNodes(hasText("Adjust prayer times") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(); sheet("new_adjust_large")
    }
}

private fun DrawScope.u(v: Float) = v * size.minDimension / 24f
private fun DrawScope.ray(ink: Color, cx: Float, cy: Float, deg: Float, from: Float, to: Float, w: Float) {
    val a = Math.toRadians(deg.toDouble()); val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat()
    drawLine(ink, Offset(u(cx + dx * from), u(cy + dy * from)), Offset(u(cx + dx * to), u(cy + dy * to)), u(w), StrokeCap.Round)
}
private fun DrawScope.disc(cx: Float, cy: Float, r: Float) = Path().apply { addOval(Rect(Offset(u(cx), u(cy)), u(r))) }
private fun Path.less(o: Path) = Path().also { it.op(this, o, PathOperation.Difference) }

@Composable private fun DraftA(ink: Color) = Canvas(Modifier.size(22.dp)) {
    clipRect(right = u(11.2f)) { drawPath(disc(12f, 12f, 5f), ink) }
    for (d in listOf(135f, 180f, 225f)) ray(ink, 12f, 12f, d, 8.2f, 10.2f, 2f)
    ray(ink, 10.2f, 12f, 270f, 8.2f, 10f, 2f); ray(ink, 10.2f, 12f, 90f, 8.2f, 10f, 2f)
    clipRect(left = u(12.8f)) { drawPath(disc(12f, 12f, 9f).less(disc(7.8f, 12f, 8.4f)), ink) }
}
@Composable private fun DraftB(ink: Color) = Canvas(Modifier.size(22.dp)) {
    drawPath(disc(8f, 8f, 3.2f), ink)
    for (d in listOf(135f, 180f, 225f, 270f, 315f)) ray(ink, 8f, 8f, d, 5.3f, 6.6f, 1.7f)
    drawPath(disc(16.4f, 16.4f, 5.6f).less(disc(19.2f, 13.8f, 4.9f)), ink)
}
@Composable private fun DraftC(ink: Color) = Canvas(Modifier.size(22.dp)) {
    drawRoundRect(ink, Offset(u(5.5f), u(1.8f)), Size(u(13f), u(20.4f)), CornerRadius(u(3.2f)), style = Stroke(u(1.8f)))
    clipRect(right = u(12f)) { drawPath(disc(12f, 12f, 3.7f), ink) }
    drawPath(disc(12f, 12f, 3.7f), ink, style = Stroke(u(1.4f)))
}
/** One disc, half sun with its rays, half the dark side of the same disc. */
@Composable private fun DraftD(ink: Color) = Canvas(Modifier.size(22.dp)) {
    clipRect(right = u(12f)) { drawPath(disc(12f, 12f, 5.4f), ink) }
    drawPath(disc(12f, 12f, 5.4f), ink, style = Stroke(u(1.7f)))
    for (d in listOf(112f, 157f, 203f, 248f)) ray(ink, 12f, 12f, d, 8.6f, 10.4f, 2f)
}
@Composable private fun SignDrafts(pad: PaddingValues) {
    Column(Modifier.padding(pad).padding(16.dp)) {
        val names = listOf("A", "B", "C", "D", "today")
        for ((i, n) in names.withIndex()) {
            val auto: Sign = when (i) { 0 -> Sign.Drawn { DraftA(it) }; 1 -> Sign.Drawn { DraftB(it) }; 2 -> Sign.Drawn { DraftC(it) }; 3 -> Sign.Drawn { DraftD(it) }; else -> Sign.Symbols(Icons.Rounded.BrightnessAuto) }
            for (chosen in listOf(0, 2)) {
                Segmented(listOf(0 to n, 1 to "Day", 2 to "Night"), chosen, {}, Modifier.padding(bottom = 6.dp), signs = listOf(auto, Sign.Symbols(Icons.Rounded.LightMode), Sign.Symbols(Icons.Rounded.DarkMode)))
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
            val ink = NoorTheme.colors.textPrimary
            for (d in listOf<@Composable () -> Unit>({ DraftA(ink) }, { DraftB(ink) }, { DraftC(ink) }, { DraftD(ink) })) Box(Modifier.size(66.dp)) { Box(Modifier.graphicsLayer { scaleX = 3f; scaleY = 3f; transformOrigin = TransformOrigin(0f, 0f) }) { d() } }
        }
    }
}
