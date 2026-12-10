package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter

/**
 * (0.25, second review) The app's [Formatter] for a page that has no settings of its own at hand: numbers on it follow
 * the digits chosen in Minhad (Settings → Language and region → Numerals). Until 0.25 a few sentences carried their
 * numbers written in ("١٠ ثوانٍ", "Android 16") and so ignored the choice; every number a person reads now goes through
 * [Formatter.number]. (`NumeralsInStringsTest` fails if an Arabic string resource holds an Arabic-Indic digit again.)
 */
@Composable
fun rememberAppFormatter(): Formatter {
    val app = LocalContext.current.applicationContext as? NoorApplication
    // (10 December 2026) Collected on the main thread whatever dispatcher the composition's effects use: the settings are
    // shared from a worker, and in Compose's tests (an unconfined dispatcher) the state was written on that worker
    // (WidgetEditorTest's main-thread guard). In the app the effects come back to the main thread anyway.
    val s by (app?.container?.settings?.settings ?: kotlinx.coroutines.flow.emptyFlow())
        .collectAsState(initial = null, context = kotlinx.coroutines.Dispatchers.Main.immediate)
    val ar = isArabicUi()
    val words = uiWords()
    return remember(ar, words, s?.numerals, s?.timeFormat) { Formatter(ar, s?.numerals ?: Numerals.WESTERN, s?.timeFormat ?: TimeFormat.H12, words) }
}
