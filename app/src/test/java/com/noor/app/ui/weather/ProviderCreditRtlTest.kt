package com.noor.app.ui.weather

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.noor.app.R
import com.noor.app.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (22 December 2026, seen on the emulator in Urdu) The official forecast's credit line on a right-to-left page: the
 * national service's English name ran on after the Urdu words and broke in two ("… سروس / The National Center of",
 * then "Meteorology" alone). Drawn as the card draws it (its width, its size), in Urdu and in Arabic: the name has a line
 * of its own, whole, with no Urdu or Arabic beside it; in English the line is as before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class ProviderCreditRtlTest {
    @get:Rule val rule = steadyComposeRule<androidx.activity.ComponentActivity>()

    private val org = "The National Center of Meteorology"
    private val arabicScript = Regex("[\\u0600-\\u06FF]")

    /** Each text drawn as the card draws it (300 dp: 360 less the card's and the page's margins; 12 sp), its lines. */
    private fun lines(texts: List<String>, dir: LayoutDirection): List<List<String>> {
        val layouts = arrayOfNulls<TextLayoutResult>(texts.size)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                androidx.compose.foundation.layout.Column {
                    texts.forEachIndexed { i, text ->
                        Box(Modifier.width(300.dp)) { Text(text, style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp), onTextLayout = { layouts[i] = it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
        return texts.mapIndexed { i, text -> val l = layouts[i]!!; (0 until l.lineCount).map { text.substring(l.getLineStart(it), l.getLineEnd(it)) } }
    }

    @Test fun theProvidersNameKeepsALineOfItsOwn() {
        val res = ApplicationProvider.getApplicationContext<android.content.Context>().resources
        fun credit(locale: String): String {
            val c = android.content.res.Configuration(res.configuration).apply { setLocale(java.util.Locale.forLanguageTag(locale)) }
            return ApplicationProvider.getApplicationContext<android.content.Context>().createConfigurationContext(c).getString(R.string.wxo_credit, providerName(org, rtl = true))
        }
        val locales = listOf("ur", "ar")
        lines(locales.map { credit(it) }, LayoutDirection.Rtl).forEachIndexed { i, shown ->
            val locale = locales[i]
            val withName = shown.filter { it.contains("National") || it.contains("Meteorology") }
            assertEquals("$locale: the name on one line: $shown", 1, withName.size)
            assertTrue("$locale: the whole name: $shown", withName[0].contains("The National Center of Meteorology"))
            assertTrue("$locale: no Urdu or Arabic beside it: $shown", !arabicScript.containsMatchIn(withName[0]))
        }
        // In English (left to right) the name is not moved.
        assertEquals(org, providerName(org, rtl = false))
        // An Arabic name from WWIS stays where it is, in Arabic too.
        assertEquals("المركز الوطني للأرصاد", providerName("المركز الوطني للأرصاد", rtl = true))
    }
}
