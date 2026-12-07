package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.noor.app.util.AppLang
import com.noor.prayer.text.Lang

/**
 * The language a screen is in (0.34 step E; until 0.33 `isArabicUi()`): the language the screen's resources were
 * resolved in, among the languages Minhad ships ([AppLang.of]). Ask it the question meant: `rtl`, `cased`, `joined`,
 * `script`; hand it to the [com.noor.app.util.Formatter].
 */
@Composable
fun appLang(): Lang {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { AppLang.of(locale) }
}
