package com.noor.app.ui.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.DailyConfig
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LineEnds
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.Locale

/**
 * (26 December 2026) The Adhan page's head card on narrow phones and with large text, in every language, with 12 and 24 hours
 * and every alert of the next days as the one that comes: no word of its line is broken, and the time stands whole on one line
 * ("Isha 6:59 P / M" was seen at 320 dp and text 1.3), nor of its title ("Gebetserinnerunge / n", at 1.7). At a density of
 * which no distance is a whole number of pixels, as on that phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-540dpi")
class AdhanHeadLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var lang by mutableStateOf("en")
    private var large by mutableStateOf(1f)
    private var wide by mutableIntStateOf(320)

    /**
     * What is one piece on a phone is one piece here: Android's patterns take the no-break spaces for spaces, a PC's Java does
     * not, so no text on the PC shows the fault. The pattern itself must name its spaces.
     */
    @Test fun aNoBreakSpaceIsNoPlaceToEndALine() {
        assertEquals("the class \"s\" means another thing on Android", false, "\\s" in LineEnds.pattern || "\\p{Z}" in LineEnds.pattern)
        assertEquals(listOf("Fajr", "tomorrow", "5:39\u00A0AM"), "Fajr tomorrow 5:39\u00A0AM".split(LineEnds))
        for (space in listOf('\u00A0', '\u202F', '\u2007', '\u2060')) assertEquals("U+%04X".format(space.code), 1, "6:59${space}PM".split(LineEnds).size)
    }

    @Test fun noWordOfTheLineIsBroken() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone(); repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE) } }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        val vm = AdhanViewModel(app)
        // (The answer is given by the test: every alert of the next days in its turn.)
        val next = MutableStateFlow<NextAnswer?>(null)
        AdhanViewModel::class.java.getDeclaredField("next").apply { isAccessible = true }.set(vm, next)
        @Suppress("UNCHECKED_CAST")
        val ready = AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(vm) as MutableStateFlow<Readiness>
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); fontScale = large; setLayoutDirection(locale) }
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang in listOf("ar", "ur")) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, large)) {
                NoorTheme(ThemeMode.DARK) { key(lang) { Box(Modifier.width(wide.dp).fillMaxHeight()) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = vm) } } }
            }
        }
        fun settle(n: Int = 1) { repeat(n) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle() } }
        /** Each text with its room. (Its own "overflows" is no help: this layout is made anew over the whole width for whoever asks.) */
        fun layouts(n: SemanticsNode): List<Pair<TextLayoutResult, IntSize>> = n.children.flatMap(::layouts) +
            (n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.let { a -> mutableListOf<TextLayoutResult>().also { a.action?.invoke(it) }.map { it to n.size } } ?: emptyList())
        fun cut(t: TextLayoutResult, room: IntSize) = t.multiParagraph.height > room.height + 1 || (0 until t.lineCount).any { t.getLineRight(it) - t.getLineLeft(it) > room.width + 1 }

        val wrong = linkedSetOf<String>(); var seen = 0; val lines = linkedSetOf<String>()
        for (h in listOf(TimeFormat.H12, TimeFormat.H24)) {
            runBlocking { repo.setTimeFormat(h) }
            val s = runBlocking { repo.current() }
            val c = runBlocking { DailyConfig.get(s, app.container.timetables) }!!
            val alerts = AlertPlanner.plan(c, c.alerts!!, AlertDevice.PHONE, Instant.now()).take(12)
            for (l in listOf("en", "ar", "bn", "de", "es", "fr", "id", "ms", "ru", "tr", "ur")) for ((w, scales) in listOf(320 to listOf(1f, 1.15f, 1.3f, 1.5f, 1.7f, 2f), 360 to listOf(1f, 1.3f, 2f))) for (k in scales) {
                rule.runOnUiThread { lang = l; large = k; wide = w }
                for (i in 0 until 40) { settle(); if (vm.settings.value == s) break; Thread.sleep(25) }
                for (p in alerts) {
                    rule.runOnUiThread { ready.value = Readiness(); next.value = NextAnswer(NextAlert(p, c.zone), s) }
                    settle()
                    val card = rule.onAllNodes(isToggleable(), useUnmergedTree = true).onFirst().fetchSemanticsNode()
                    val texts = layouts(card)
                    if (texts.none { (t, _) -> t.layoutInput.text.any(Char::isDigit) }) wrong += "$l, $w dp, text $k, $h: the line has no time: ${texts.map { it.first.layoutInput.text.text }}"
                    for ((t, room) in texts) {
                        seen++
                        val said = t.layoutInput.text.text
                        val parts = (0 until t.lineCount).map { said.substring(t.getLineStart(it), t.getLineEnd(it)) }
                        if (l == "en") lines += "$w dp, text $k, $h: ${parts.joinToString(" / ")}"
                        val broken = (0 until t.lineCount - 1).any { val end = t.getLineEnd(it); said[end - 1] !in " -\u200B\n" }
                        if (broken || cut(t, room)) wrong += "$l, $w dp, text $k, $h: \"${parts.joinToString(" / ")}\"${if (cut(t, room)) ", cut" else ""}"
                    }
                }
            }
        }
        lines.forEach { println("head line: $it") }
        println("head line: $seen texts looked at")
        assertEquals("", wrong.joinToString("\n"))
    }
}
