package com.noor.prayer.geo

import com.noor.prayer.text.Lang
import com.noor.prayer.text.Script

/**
 * (0.35) Whether a place's name is written in a language's own script: Latin for English, Indonesian, Malay, Turkish,
 * French, German and Spanish; Arabic for Arabic and Urdu; Cyrillic for Russian; Bengali for Bengali.
 *
 * A name asked for in one language can come back in another script: Android's geocoder asked for Arabic answers many
 * districts in Latin letters, and asked for English a village in its own script. Such an answer is never stored as that
 * language's name (it was, until 0.34, and the Arabic app showed "Al Barsha First"). A name fits when it has at least
 * one letter and every letter is of the language's script; digits, spaces and punctuation are neutral.
 */
object PlaceScript {
    fun fits(name: String?, lang: Lang): Boolean = fits(name, lang.script)

    fun fits(name: String?, script: Script): Boolean {
        if (name.isNullOrBlank()) return false
        val want = when (script) {
            Script.LATIN -> Character.UnicodeScript.LATIN
            Script.ARABIC -> Character.UnicodeScript.ARABIC
            Script.CYRILLIC -> Character.UnicodeScript.CYRILLIC
            Script.BENGALI -> Character.UnicodeScript.BENGALI
        }
        var letters = 0
        var i = 0
        while (i < name.length) {
            val cp = name.codePointAt(i)
            i += Character.charCount(cp)
            if (!Character.isLetter(cp)) continue
            val s = Character.UnicodeScript.of(cp)
            if (s == Character.UnicodeScript.COMMON || s == Character.UnicodeScript.INHERITED) continue
            if (s != want) return false
            letters++
        }
        return letters > 0
    }
}
