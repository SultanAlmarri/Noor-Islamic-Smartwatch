package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) The least height the weather's words on the sky need, in every language and at the header's
 * largest text (1.15): the home header keeps the first card at least 164 dp, and 156 times the text's size, under their top.
 * (Android 14 lets big letters grow less than small ones, older Androids alike: see HeroLeastHeightOldTest.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
open class HeroLeastHeightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var lang by mutableStateOf("")
    private var size by mutableStateOf(1f)
    private var high = 0

    @Test fun theFloorHoldsInEveryLanguage() {
        val x = WxFixture(); val now = x.today(6, 30); x.set(x.cloud, x.today(5), 4, 35f); val r = x.reading(now)
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, size),
                LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(lang, size) {
                    Box(Modifier.width(360.dp).height(500.dp)) {
                        WeatherHero(r, WxUnits(Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12), false), now, away = false, onNow = {},
                            modifier = Modifier.onSizeChanged { high = it.height }, room = 0.dp)
                    }
                }
            }
        }
        val px = rule.density.density; val said = mutableListOf<String>(); val over = mutableListOf<String>()
        for (s in listOf(1f, 1.15f)) for (l in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            high = 0; size = s; lang = l; rule.waitForIdle()
            val dp = high / px; val floor = maxOf(164f, 156 * s) - 4
            said += "$l at $s: %.1f dp (floor %.1f)".format(Locale.ROOT, dp, floor)
            if (high == 0 || dp > floor) over += said.last()
        }
        println("LEAST HEIGHTS sdk ${android.os.Build.VERSION.SDK_INT}\n" + said.joinToString("\n"))
        assertEquals("over the floor", emptyList<String>(), over)
    }
}

/** As [HeroLeastHeightTest], on an Android that lets all letters grow alike. */
@Config(sdk = [31], qualifiers = "w360dp-h800dp-xhdpi")
class HeroLeastHeightOldTest : HeroLeastHeightTest()
