package com.noor.wear.complication

import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInt32
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import com.noor.wear.WearText
import java.time.Instant

/**
 * (Polish hunt, 16 December 2026) The next prayer's countdown for watch faces, written by the watch every minute in
 * Minhad's language and digits: "2 h 16 min", "٢ س ١٦ د", "2 گھنٹے 16 منٹ", "2 h" on a whole hour. Until now it was
 * Android's TimeDifferenceComplicationText, which writes the watch's own system language: "2h 16m" in Latin on the
 * Noor face set to Arabic or Urdu. The words are the watch's span words, as on the prayer tile (no wording of its own);
 * each digit is chosen from the language's digits by the expression itself, so the system's digits never stand in.
 */
internal object LiveCountdown {
    const val HOURS = '\u0001'
    const val MINUTES = '\u0002'

    /** The span's three forms, with [HOURS] and [MINUTES] where the numbers go: hours and minutes, hours, minutes. */
    data class Forms(val hoursMinutes: String, val hours: String, val minutes: String)

    fun forms(t: WearText): Forms {
        val a = HOURS.toString(); val b = MINUTES.toString()
        t.other?.let { w -> return Forms(w.hoursMinutes(a, b), w.hours(a), w.minutes(b)) }
        return if (t.arabic) Forms("$a س $b د", "$a س", "$b د") else Forms("$a h $b min", "$a h", "$b min")
    }

    private fun digit(x: DynamicInt32, digits: String): DynamicString {
        var s = DynamicString.constant(digits[9].toString())
        for (k in 8 downTo 0) s = DynamicString.onCondition(x.eq(k)).use(DynamicString.constant(digits[k].toString())).elseUse(s)
        return s
    }

    /** 0 to 99, no leading zero, in [digits] ("0123456789" in the language's digits). */
    fun number(n: DynamicInt32, digits: String): DynamicString =
        DynamicString.onCondition(n.lt(10)).use(digit(n, digits)).elseUse(digit(n.div(10), digits).concat(digit(n.rem(10), digits)))

    private fun fill(form: String, h: DynamicString, m: DynamicString): DynamicString {
        var out: DynamicString? = null
        fun add(d: DynamicString) { out = out?.concat(d) ?: d }
        val b = StringBuilder()
        for (ch in form) when (ch) {
            HOURS, MINUTES -> { if (b.isNotEmpty()) add(DynamicString.constant(b.toString())); b.clear(); add(if (ch == HOURS) h else m) }
            else -> b.append(ch)
        }
        if (b.isNotEmpty()) add(DynamicString.constant(b.toString()))
        return out ?: DynamicString.constant("")
    }

    /** [until]'s text at one moment, [left] before the time: what a face shows if it cannot evaluate the live one. */
    fun at(left: java.time.Duration, t: WearText, now: String): String {
        val minutes = (left.seconds + 59).floorDiv(60)
        if (minutes < 1) return now
        val h = minutes / 60; val m = minutes % 60
        val f = forms(t)
        val form = when { h == 0L -> f.minutes; m == 0L -> f.hours; else -> f.hoursMinutes }
        return form.replace(HOURS.toString(), t.digits(h.toString())).replace(MINUTES.toString(), t.digits(m.toString()))
    }

    /** Rounded up to the minute like the app; [now] once the time has come. [before] and [after] frame it (the long text). */
    fun until(end: Instant, t: WearText, now: String, before: String = "", after: String = ""): DynamicString {
        val left = DynamicInstant.platformTimeWithSecondsPrecision().durationUntil(DynamicInstant.withSecondsPrecision(end))
        val minutes = left.toIntSeconds().plus(59).div(60)
        val h = minutes.div(60); val m = minutes.rem(60)
        val digits = t.digits("0123456789")
        val hs = number(h, digits); val ms = number(m, digits)
        val f = forms(t)
        val span = DynamicString.onCondition(minutes.lt(1)).use(DynamicString.constant(now))
            .elseUse(DynamicString.onCondition(h.eq(0)).use(fill(f.minutes, hs, ms))
                .elseUse(DynamicString.onCondition(m.eq(0)).use(fill(f.hours, hs, ms)).elseUse(fill(f.hoursMinutes, hs, ms))))
        var out = span
        if (before.isNotEmpty()) out = DynamicString.constant(before).concat(out)
        if (after.isNotEmpty()) out = out.concat(DynamicString.constant(after))
        return out
    }
}
