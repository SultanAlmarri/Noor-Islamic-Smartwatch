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
}
