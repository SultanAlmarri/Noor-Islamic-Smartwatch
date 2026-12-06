package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.NoorApplication
import com.noor.app.data.Language
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.editor.EditorWork
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import java.io.File
import java.util.Locale

/**
 * (0.33) The widget editor drawn for the tests: a page of a chosen size (a phone's screen, in dp) inside a larger
 * window, in a language, a theme and a font scale, cut out and saved. Software renders (Robolectric), not a phone.
 */
class WidgetEditorRig(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    var arabic by mutableStateOf(false)
    var theme by mutableStateOf(ThemeMode.DARK)
    var fontScale by mutableFloatStateOf(1f)
    var w by mutableIntStateOf(360)
    var h by mutableIntStateOf(760)
    var motion by mutableStateOf(false)
    var page by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)

    val app: NoorApplication get() = RuntimeEnvironment.getApplication() as NoorApplication

    fun start() {
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides motion,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                // At the window's left whatever the language: the picture is cut from there.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                        Box(Modifier.size(w.dp, h.dp)) {
                            CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                                NoorTheme(theme) { NoorBackground { key(fresh) { page?.invoke() } } }
                            }
                        }
                    }
                }
            }
        }
    }

    fun language(ar: Boolean) {
        arabic = ar
        runBlocking { app.container.settings.setLanguage(if (ar) Language.ARABIC else Language.ENGLISH) }
    }

    /** A new page (its state forgotten). */
    fun show(content: @Composable () -> Unit) { page = content; fresh++; settle() }

    /** Lets the editor's pictures be made (off the main thread) and the page come to rest. */
    fun settle() {
        val until = System.currentTimeMillis() + 60_000
        var calm = 0
        while (calm < 8 && System.currentTimeMillis() < until) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(25)
            if (EditorWork.pending.get() == 0) calm++ else calm = 0
        }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    fun onMain(block: () -> Unit) { rule.runOnIdle(block); settle() }

    /** The page as it stands, cut out of the window. */
    fun picture(): Bitmap {
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val d = root.resources.displayMetrics.density
        return Bitmap.createBitmap(bmp, 0, 0, minOf(root.width, (w * d).toInt()), minOf(root.height, (h * d).toInt()))
    }

    fun shot(dir: String, name: String): Bitmap {
        val bmp = picture()
        File(File(dir).apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }
}
