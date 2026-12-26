package com.noor.app.ui.weather

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/** (For measuring only, never committed) The tiles as they were or as they will be, changed while the app runs; each change is a new visit. */
internal object TilesSwitch { val old = mutableStateOf(false); val turn = mutableIntStateOf(0) }
