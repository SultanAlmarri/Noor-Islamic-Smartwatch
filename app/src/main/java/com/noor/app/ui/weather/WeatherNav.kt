package com.noor.app.ui.weather

import androidx.compose.runtime.mutableStateOf

/**
 * (0.36) A request to open the weather page from elsewhere (Settings' "Open the weather"): the home screen opens its
 * weather when it sees one waiting. The weather page lives on the home screen, over the same live sky.
 */
object WeatherNav {
    val pending = mutableStateOf(false)
    /** Whether the weather page is open on the home screen: the app's tab bar steps aside while it is. */
    val open = mutableStateOf(false)
    fun requestOpen() { pending.value = true }
    /** (0.36, the Weather tab) The Today tab, tapped while the weather is open, closes it. */
    val closing = mutableStateOf(false)
    fun requestClose() { closing.value = true }
    /** Whether the weather map is open: the tab bar steps aside for it. */
    val mapOpen = mutableStateOf(false)
    /** (The owner, 10 Dec 2026: one Moon page) The Moon on the home sky, tapped with the weather on, opens the weather's Moon page. */
    val openMoon = mutableStateOf(false)
}
