package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Words

@Composable
fun isArabicUi(): Boolean = LocalConfiguration.current.locales[0].language == "ar"

/**
 * (21 December 2026) An authority's or a method's name in the screen's language: Arabic in Arabic; in Urdu (an
 * Arabic-script language with no name of its own for it, as places: [com.noor.prayer.geo.PlaceNaming.arabicStandsIn])
 * the authority's own Arabic name with the places in it in Urdu ([com.noor.prayer.Places.placeWordsIn]: «دبئی», not
 * «دبي»), never the English ("IACAD — Dubai" on an Urdu page); English in the others.
 */
@Composable
fun authorityNames(): (en: String, ar: String) -> String {
    val l = uiLang()
    return { en, ar ->
        when {
            l == Langs.AR -> ar
            com.noor.prayer.geo.PlaceNaming.arabicStandsIn(l) -> com.noor.prayer.Places.placeWordsIn(ar, l)
            else -> en
        }
    }
}

/** 0.34: the screen's language among those Minhad ships (English when the phone's is none of them, as before). */
@Composable
fun uiLang(): Lang = Langs.of(LocalConfiguration.current.locales[0].language, java.util.Locale.ENGLISH)

/**
 * 0.34: the words [com.noor.app.util.Formatter] writes in a language other than English and Arabic (prayer names,
 * months, AM/PM...), or null in English and Arabic, which keep 0.33's own code.
 */
@Composable
fun uiWords(): Words? {
    val lang = uiLang()
    if (lang == Langs.EN || lang == Langs.AR) return null
    val ctx = LocalContext.current
    return remember(lang) { com.noor.shared.CoreWords.of(ctx, lang) }
}
