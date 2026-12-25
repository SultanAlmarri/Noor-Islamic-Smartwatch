package com.noor.app.ui.weather

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.uiWords
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) TalkBack said an hour as "8 PM, 0%" and a day as "Today, 0%, 24°, 12°": the sky and the hours'
 * temperatures are drawn, and nothing said that the 0% is rain. Each is one sentence now, in words the app has, and a button
 * where it opens something. Read from the semantics tree, in English to the letter and in every language by its parts.
 * Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-420dpi")
class HoursAndDaysSpokenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val x = WxFixture().apply {
        set(temperature, today(20), 1, 21f); set(rainChance, today(21), 1, 30f); set(code, today(21), 1, 61)
    }
    private var lang by mutableStateOf("en")
    private lateinit var res: android.content.res.Resources
    private lateinit var f: Formatter

    private fun name(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
    /** The page as TalkBack walks it: merged, one node a stop. */
    private fun stops(): List<SemanticsNode> { rule.waitForIdle(); return rule.onAllNodes(SemanticsMatcher("all") { true }).fetchSemanticsNodes() }

    @Test fun anHourAndADayAreOneSentence() {
        rule.setContent {
            val base = LocalContext.current; val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            val own = base.createConfigurationContext(config).also { res = it.resources }
            CompositionLocalProvider(LocalContext provides own, LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "ar" || lang == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val now = x.today(16, 10); f = Formatter(lang == "ar", Numerals.WESTERN, TimeFormat.H12, uiWords())
                    WeatherCards(WeatherReading(x.forecast(now), now, x.zone, x.prayers()), WxUnits(f, false), now, GeoPoint(0.0, -140.0), 0.0, "", null)
                }
            }
        }
        val wrong = mutableListOf<String>()
        fun button(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Role) == Role.Button && n.config.getOrNull(SemanticsActions.OnClick) != null
        val en = stops()
        for ((want, opens) in listOf("Now, Sunny, 25°, Rain chance 0%" to true, "5:00 PM, Sunny, 25°, Rain chance 0%" to true,
            "Maghrib, 5:38 PM, Clear, 25°, Rain chance 0%" to true, "8:00 PM, Rain, 21°, Rain chance 30%" to true, "9:00 PM, Clear, 25°, Rain chance 0%" to true,
            "Today, Sunny, High 27°, low 20°, Rain chance 0%, Night: Clear" to true,
            "Yesterday, Sunny, High 27°, low 20°, Rain chance 0%, Night: Clear" to false, "Thursday, Sunny, High 27°, low 20°, Rain chance 0%, Night: Clear" to true)) {
            val n = en.filter { name(it) == want }
            // (The row reaches into tomorrow evening: some hours stand in it twice.)
            if (n.isEmpty()) wrong += "\"$want\" is not said" else if (n.any { button(it) != opens }) wrong += "\"$want\": ${if (opens) "no button" else "a button"}"
        }
        // No stop left that says a chance without saying of what.
        en.filter { name(it).isEmpty() && Regex("""(^|, )\d+%(, |$)""").containsMatchIn(text(it)) && ("AM" in text(it) || "PM" in text(it) || "°" in text(it)) }.forEach { wrong += "\"${text(it)}\" has no name" }
        for (l in listOf("ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            lang = l; val said = stops().filter { button(it) }.map { name(it) }.filter { it.isNotEmpty() }
            val rain = res.getString(R.string.wx_rain_chance); val eight = f.timeAt(x.today(20), x.zone)
            val hour = said.firstOrNull { it.startsWith(eight) }; val today = said.firstOrNull { it.startsWith(res.getString(R.string.wx_today)) }
            println("$l: $hour / $today")
            for ((what, s, parts) in listOf(Triple("8 PM", hour, listOf(R.string.wx_k_rain, R.string.wx_rain_chance).map { res.getString(it) } + f.withDegree(f.number(21)) + f.percent(30)),
                Triple("today", today, listOf(res.getString(R.string.wx_k_clear_day), res.getString(R.string.wx_k_clear_night), rain, res.getString(R.string.wg_cd_hl, f.withDegree(f.number(27)), f.withDegree(f.number(20)))))))
                if (s == null) wrong += "$l: $what is not said" else {
                    parts.filter { it !in s }.forEach { wrong += "$l, $what: no \"$it\" in \"$s\"" }
                    if ((l == "ar" || l == "ur") && s.any { it in 'a'..'z' || it in 'A'..'Z' }) wrong += "$l, $what: Latin letters in \"$s\""
                }
        }
        assertEquals("what is said", emptyList<String>(), wrong)
    }
}
