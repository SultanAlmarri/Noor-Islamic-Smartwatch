package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * (25 December 2026) The moment now, for a page that shows it: said again every [everyMs] while the page is looked at,
 * and at once whenever it is taken up again. (A plain delay counts the phone's own waking time, which stands still while
 * it sleeps: the Moon page left open in the evening went on showing that evening for up to half a minute in the morning.)
 */
@Composable
internal fun momentNow(everyMs: Long, clock: () -> Instant = Instant::now): Instant {
    var now by remember { mutableStateOf(clock()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = clock(); delay(everyMs) } }
    }
    return now
}
