package com.noor.app.ui.watch.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.LocalBackdrop
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.theme.Sky

/**
 * (0.33) The ink of words that stand on the page's sky itself, without glass under them (the gallery's line and tag,
 * the tools' names, the line under the watch, the tabs' headings, the watch's state at the foot).
 *
 * [ink] as it is wherever it reads at 4.5:1 on the whole height of the page; where it does not (the light theme at
 * night, whose page is a dusky blue: the grey of [com.noor.app.ui.theme.NoorColors.textSecondary] reads at 2.8:1 at its
 * foot), the nearest colour towards [primary] that does. By night and by day in the dark theme, and by day in the
 * light theme, nothing changes. `StudioContrastTest` checks it at every height of the Sun.
 */
internal fun skyInk(ink: Color, primary: Color, backdrop: Backdrop, need: Double = 4.5): Color {
    val grounds = (0..10).map { backdrop.at(it / 10f) }
    fun reads(c: Color) = grounds.all { Sky.contrast(c, it) >= need }
    if (reads(ink)) return ink
    for (i in 1..20) Sky.mix(ink, primary, i / 20f).let { if (reads(it)) return it }
    return primary
}

/** [ink] for words on the page's sky, in this theme and this sky ([skyInk]). */
@Composable
internal fun onSky(ink: Color): Color {
    val b = LocalBackdrop.current
    val primary = NoorTheme.colors.textPrimary
    return remember(ink, primary, b) { skyInk(ink, primary, b) }
}

/** The tick on a chosen colour: dark or white, whichever stands out more on that colour. */
internal fun tickInk(colour: Color): Color {
    val dark = Color(0xFF16181D)
    return if (Sky.contrast(dark, colour) >= Sky.contrast(Color.White, colour)) dark else Color.White
}
