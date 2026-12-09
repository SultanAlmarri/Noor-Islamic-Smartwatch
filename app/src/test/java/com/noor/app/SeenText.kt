package com.noor.app

import android.text.Spanned
import android.text.style.ForegroundColorSpan

/**
 * (Round 11) A notification's text as it is seen: without what is written transparent. The countdown and the prayer line
 * of Minhad's own notification are padded with transparent characters to the width of the longest they read all day
 * (CountdownFit.steady, CountdownFit.titleSteady), so that their size never changes; what shows is the text itself.
 */
internal fun seen(text: CharSequence): String {
    val sp = text as? Spanned ?: return text.toString()
    val hidden = BooleanArray(text.length)
    for (s in sp.getSpans(0, text.length, ForegroundColorSpan::class.java)) if (s.foregroundColor == 0)
        for (i in sp.getSpanStart(s) until sp.getSpanEnd(s)) hidden[i] = true
    return text.filterIndexed { i, _ -> !hidden[i] }.toString()
}
