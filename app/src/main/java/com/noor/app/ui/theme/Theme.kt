package com.noor.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.noor.app.data.ThemeMode

object NoorTheme {
    val colors: NoorColors
        @Composable get() = LocalNoorColors.current
}

@Composable
/**
 * [sun]: the Sun's height at the user's place now (degrees) and whether it is after noon, for the pages' sky
 * ([Backdrop]); null before the place is known.
 */
fun NoorTheme(mode: ThemeMode, sun: Pair<Double, Boolean>? = null, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val c = if (dark) NightColors else DayColors
    // (0.18.2) Made once per day or night: Material's colour scheme is compared by instance, so a new one at every
    // recomposition (each minute, each change of settings) recomposed every screen in sight.
    val scheme = androidx.compose.runtime.remember(dark) { if (dark) darkColorScheme(
        primary = c.gold, onPrimary = c.onGold, secondary = c.goldSoft,
        background = c.background, surface = c.surface, surfaceVariant = c.surfaceRaised,
        onBackground = c.textPrimary, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
        outline = c.outline, outlineVariant = c.separator,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceRaised, surfaceContainerHighest = c.surfaceRaised,
    ) else lightColorScheme(
        primary = c.gold, onPrimary = c.onGold, secondary = c.goldDeep,
        background = c.background, surface = c.surface, surfaceVariant = c.surfaceRaised,
        onBackground = c.textPrimary, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
        outline = c.outline, outlineVariant = c.separator,
        surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceRaised, surfaceContainerHighest = c.surfaceRaised,
    ) }
    val backdrop = androidx.compose.runtime.remember(dark, sun) { if (sun == null) Backdrop.unknown(dark) else Backdrop.of(sun.first, sun.second, dark) }
    // (0.35) Every screen's touch feedback through Minhad's felt vocabulary (ui/components/Haptics.kt, docs/HAPTICS.md).
    val view = androidx.compose.ui.platform.LocalView.current
    val platform = androidx.compose.ui.platform.LocalHapticFeedback.current
    val haptics = androidx.compose.runtime.remember(view, platform) {
        platform as? com.noor.app.ui.components.NoorHapticFeedback ?: com.noor.app.ui.components.NoorHapticFeedback(view, platform)
    }
    CompositionLocalProvider(LocalNoorColors provides c, LocalBackdrop provides backdrop, androidx.compose.ui.platform.LocalHapticFeedback provides haptics) {
        MaterialTheme(colorScheme = scheme, typography = NoorTypography, content = content)
    }
}
