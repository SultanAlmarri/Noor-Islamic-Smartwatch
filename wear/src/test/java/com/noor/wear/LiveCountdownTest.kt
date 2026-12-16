package com.noor.wear

import android.icu.util.ULocale
import android.os.Looper
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.protolayout.expression.pipeline.DynamicTypeBindingRequest
import androidx.wear.protolayout.expression.pipeline.DynamicTypeEvaluator
import androidx.wear.protolayout.expression.pipeline.DynamicTypeValueReceiver
import com.noor.wear.complication.LiveCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.Executor

/**
 * (Polish hunt, 16 December 2026) The Noor face's countdown is written by the watch from Minhad's expression, in
 * Minhad's language and digits, not Android's "2h 16m" in the watch's system language. The expression is run here
 * by the same evaluator the watch uses, at fixed moments, and must say what Minhad writes for that moment: the
 * span words of the prayer tile, a whole hour without "0 min", "now" when the time has come.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class LiveCountdownTest {
    private fun eval(s: DynamicString, at: java.time.Instant): String {
        var out: String? = null
        val ev = DynamicTypeEvaluator(DynamicTypeEvaluator.Config.Builder().setClock { at }.build())
        val bound = ev.bind(DynamicTypeBindingRequest.forDynamicString(s, ULocale.ENGLISH, Executor { it.run() }, object : DynamicTypeValueReceiver<String> {
            override fun onData(newData: String) { out = newData }
            override fun onInvalidated() {}
        }))
        bound.startEvaluation()
        shadowOf(Looper.getMainLooper()).idle()
        bound.close()
        return out ?: error("no value")
    }

    private val lefts = listOf(0L, 1L, 59L, 60L, 61L, 23 * 60L, 59 * 60L + 30, 3600L, 3601L, 2 * 3600L, 2 * 3600L + 16 * 60, 9 * 3600L + 59 * 60 + 1, 10 * 3600L, 23 * 3600L + 59 * 60)

    @Test fun theFaceSaysWhatMinhadSays() {
        val at = TestConfigs.afternoon
        val seen = HashMap<String, MutableList<String>>()
        for ((lang, digits) in listOf("en" to false, "ar" to false, "ar" to true, "ur" to false, "bn" to false, "ru" to false, "de" to false, "tr" to false)) {
            val cfg = TestConfigs.dubai(lang, digits)
            val t = WearText(cfg)
            for (left in lefts) {
                val end = at.plusSeconds(left)
                val live = eval(LiveCountdown.until(end, t, "NOW"), at)
                assertEquals("$lang $digits ${left}s", LiveCountdown.at(Duration.ofSeconds(left), t, "NOW"), live)
                assertFalse("$lang ${left}s: no zero minutes: $live", Regex("(^|\\s)[0٠০]\\s*\\S+$").containsMatchIn(live) && left >= 3600)
                if (lang in setOf("ar", "ur")) assertFalse("$lang: no Latin letters: $live", live.any { it in 'a'..'z' || it in 'A'..'Z' } && live != "NOW")
                seen.getOrPut("$lang$digits") { ArrayList() } += live
            }
            // The long text's frame around it (LONG_TEXT: "name time · " before the countdown).
            if (lang == "en") assertEquals("Asr 3:14 PM · 23 min", eval(LiveCountdown.until(at.plusSeconds(1380), t, "NOW", "Asr 3:14 PM · "), at))
        }
        assertEquals(listOf("NOW", "1 min", "1 min", "1 min", "2 min", "23 min", "1 h", "1 h", "1 h 1 min", "2 h", "2 h 16 min", "10 h", "10 h", "23 h 59 min"), seen["enfalse"])
        assertEquals("2 س 16 د", seen["arfalse"]!![10]); assertEquals("2 س", seen["arfalse"]!![9])
        assertEquals("٢ س ١٦ د", seen["artrue"]!![10]); assertEquals("١٠ س", seen["artrue"]!![11])
        assertEquals("2 گھنٹے 16 منٹ", seen["urfalse"]!![10]); assertEquals("2 گھنٹے", seen["urfalse"]!![9]); assertEquals("23 منٹ", seen["urfalse"]!![5])
        assertEquals("2 ঘণ্টা 16 মিনিট", seen["bnfalse"]!![10].replace('\u00A0', ' ')); assertEquals("2 ঘণ্টা", seen["bnfalse"]!![9].replace('\u00A0', ' '))
        assertEquals("2 ч", seen["rufalse"]!![9].replace('\u00A0', ' '))
    }
}
