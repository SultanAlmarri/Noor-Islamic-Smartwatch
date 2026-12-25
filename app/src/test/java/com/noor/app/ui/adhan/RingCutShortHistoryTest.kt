package com.noor.app.ui.adhan

import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.noor.alerts.AlertOutcome
import com.noor.alerts.AlertRecord
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.testing.steadyComposeRule
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * (25 December 2026) What the alert history says of a ring that Android cut short (com.noor.alerts.RingNet), in every
 * language: that it went on, once it did; "the sound stopped" only where it did not come back. Until now a ring that was
 * sounding again, or was cut a second time, read "the sound stopped".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingCutShortHistoryTest {
    @get:Rule val rule = steadyComposeRule<androidx.activity.ComponentActivity>()

    private fun record(outcome: AlertOutcome, closed: Long, played: Long = 0L, stopped: Boolean = false) =
        AlertRecord(1L, Prayer.ASR, false, 0L, 0L, outcome, "adhan.x", playedMs = played, stoppedByUser = stopped, closedMs = closed)

    @Test fun itSaysWhatHappenedInEveryLanguage() {
        val app = RuntimeEnvironment.getApplication()
        // (What is said: the sentences, each with its number of seconds; null: a sentence without one.)
        val cases = listOf(
            Triple("sounding again, or cut a second time", record(AlertOutcome.STARTING, 24_000L), listOf(R.string.history_o_went_on to 24.0)),
            Triple("not brought back", record(AlertOutcome.STARTING, 24_000L, played = 24_000L), listOf(R.string.history_o_closed to 24.0)),
            Triple("went on to its end", record(AlertOutcome.PLAYED, 24_000L, played = 180_000L), listOf(R.string.history_o_played to 180.0, R.string.history_o_went_on to 24.0)),
            Triple("went on and was stopped", record(AlertOutcome.PLAYED, 24_000L, played = 60_000L, stopped = true), listOf(R.string.history_o_stopped to 60.0, R.string.history_o_went_on to 24.0)),
            Triple("cut, and nothing known after", record(AlertOutcome.STARTING, 0L), listOf(R.string.history_o_starting to null)),
        )
        val languages = Langs.all.filter { it.offered }
        assertEquals(11, languages.size)
        fun context(l: Lang) = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(l.tag)) })
        fun formatter(l: Lang) = Formatter(l == Langs.AR, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, l))
        var lang by mutableStateOf(languages.first())
        val said = HashMap<String, String>()
        rule.setContent {
            val ctx = context(lang); val f = formatter(lang)
            CompositionLocalProvider(LocalContext provides ctx, LocalConfiguration provides ctx.resources.configuration) {
                for ((name, r, _) in cases) said["${lang.tag} | $name"] = outcomeText(r, f)
            }
        }
        val wrong = ArrayList<String>()
        for (l in languages) {
            lang = l; rule.waitForIdle()
            val ctx = context(l); val f = formatter(l)
            for ((name, _, sentences) in cases) {
                val want = sentences.joinToString(" ") { (id, s) -> if (s == null) ctx.getString(id) else ctx.getString(id, f.duration(s)) }
                val got = said["${l.tag} | $name"]
                println("${l.tag} | $name | $got")
                if (got != want) wrong += "${l.tag}, $name:\n  $got\n  instead of $want"
                if ((l == Langs.AR || l == Langs.UR) && got != null && got.any { it in 'A'..'Z' || it in 'a'..'z' }) wrong += "${l.tag}, $name: Latin letters: $got"
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
