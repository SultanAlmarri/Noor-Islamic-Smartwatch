package com.noor.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * (Journeys, 25 December 2026) What a page itself knows about the screen's edges, for the one place that sets the colour of the
 * status bar's icons and of Android's own buttons (MainActivity): the place map is dark or light under them whatever the theme,
 * and neither the clock nor the buttons could be read.
 */
object PageBars {
    /** The picture under both bars is dark (their icons are light), or light (dark icons), whatever the theme; null: no picture. */
    var darkGround by mutableStateOf<Boolean?>(null)
        private set

    /** While this is in the composition, the page has a [dark] or a light picture under both bars. */
    @Composable
    fun Ground(dark: Boolean) = DisposableEffect(dark) { darkGround = dark; onDispose { darkGround = null } }
}
