package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * (Journeys, 25 December 2026) What a page itself knows about the screen's top edge, for the one place that sets the status
 * bar's icons (MainActivity): the place map is dark under them in the light theme too, and its clock could not be read.
 */
object PageBars {
    private var asking by mutableIntStateOf(0)
    /** A dark picture stands under the status bar: its icons are light, whatever the theme. */
    val darkTop: Boolean get() = asking > 0

    /** While this is in the composition and [on], [darkTop] holds. */
    @Composable
    fun DarkTop(on: Boolean) {
        if (on) DisposableEffect(Unit) { asking++; onDispose { asking-- } }
    }
}
