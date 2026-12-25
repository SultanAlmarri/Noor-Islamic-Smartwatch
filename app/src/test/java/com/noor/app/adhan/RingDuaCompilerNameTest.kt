package com.noor.app.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.design.BookTitles
import com.noor.app.design.TextFindings
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.util.Locale

/**
 * (The owner, 25 December 2026: "don't mention the book name, but keep the stuff like al-Bukhari and Muslim, stuff like that,
 * and of course the number.") The foot of the ringing screen's du'a card names the compiler and the number in all eleven
 * languages: "Al-Bukhari 614", «البخاري ٦١٤», "Buhârî 614", «بخاری 614»; no book's title on the card or spoken by it. On the
 * smallest phone with the text at 1.3: whole, on one line, inside the card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class RingDuaCompilerNameTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val names = mapOf(
        "en" to "Al-Bukhari", "ar" to "البخاري", "bn" to "বুখারী", "de" to "Al-Bukhari",
        "es" to "Al-Bujari", "fr" to "Al Bukhârî", "in" to "Al-Bukhari", "ms" to "Al-Bukhari",
        "ru" to "Аль-Бухари", "tr" to "Buhârî", "ur" to "بخاری",
    )

    @Test fun theCompilerInEveryLanguage() {
        var lang by mutableStateOf("en")
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale); fontScale = 1.3f }
            key(lang) {
                CompositionLocalProvider(
                    LocalAmbientMotion provides false,
                    LocalContext provides base.createConfigurationContext(config),
                    LocalConfiguration provides config,
                    LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalDensity provides Density(LocalDensity.current.density, 1.3f),
                ) {
                    NoorTheme(ThemeMode.DARK) {
                        val ui = ringUi(Playing("Maghrib", "5:41 PM · Dubai", 0L, prayer = Prayer.MAGHRIB), lang == "ar", ZoneId.of("Asia/Dubai"), RingSky.of(-2.0, true), "Makkah", adhan = true)
                        RingScreen(ui, RingPhase.ENDED, { "5:44" to "PM" }, {}, {}, {}, {}, progress = { 0.5f }, remaining = { "1:40" }, numerals = Numerals.WESTERN)
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for ((l, name) in names) {
            lang = l; rule.waitForIdle()
            rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).performScrollTo()
            rule.waitForIdle()
            val n = rule.onNodeWithTag("ring_dua_reference", useUnmergedTree = true).fetchSemanticsNode()
            val text = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
            if (text != "$name 614") wrong += "$l: \"$text\" instead of \"$name 614\""
            val laid = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.single()
            if (laid.lineCount != 1) wrong += "$l: on ${laid.lineCount} lines"
            val card = rule.onNodeWithTag("ring_dua").fetchSemanticsNode().boundsInRoot
            if (n.boundsInRoot.height < n.size.height - 1 || n.boundsInRoot.bottom > card.bottom + 1 || n.boundsInRoot.left < card.left - 1 || n.boundsInRoot.right > card.right + 1) wrong += "$l: not whole inside the card"
            wrong += TextFindings.of(rule, l, rule.activity.window.decorView.width.toFloat()).filter { text in it }
            wrong += BookTitles.on(rule, l)
            TextFindings.save(rule.activity.window.decorView, "build/design", "hadithnames_ring_$l")
        }
        assertEquals(11, names.size)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
