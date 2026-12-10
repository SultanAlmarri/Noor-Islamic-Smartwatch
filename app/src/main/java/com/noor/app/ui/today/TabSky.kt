package com.noor.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * (10 December 2026) The owner, of the Qibla, Adhan, Alarms and Settings tabs: "more empty and lifeless … make it
 * world-class app level". Until now only Today stood in the real sky; the other tabs stood on its colours alone, deepened
 * to a flat navy. Each tab's head is now a window onto the same sky as Today's at this moment and place: the
 * atmosphere's colours, the Sun or the Moon and the stars where they truly are, the user's own scenery on the horizon,
 * its nearest land flowing into the page ([page]). It is the home sky's medium graphics ([LivingSky] without the Sun's
 * path): the real sky's photographed cloud sets drifting with the wind over the painted scenery; where the user's phone
 * or choice is at the low graphics, the simplest sky ([SimpleSkyLayer]).
 *
 * As on the home screen, the scene is never mirrored, whatever the language.
 */
@Composable
internal fun TabSky(s: AppSettings, page: Color, parallax: () -> Float, modifier: Modifier = Modifier) {
    val place = remember(s) { PrayerProvider.place(s) } ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val low = remember(s.skyGraphics) { com.noor.app.sky.SkyLevels.resolve(context, s.skyGraphics) == com.noor.app.sky.SkyLevel.LOW }
    val minute by produceState(System.currentTimeMillis() / 60_000) {
        while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); value = System.currentTimeMillis() / 60_000 }
    }
    val scene = remember(s, place, minute) {
        runCatching {
            val now = Instant.ofEpochMilli(minute * 60_000).truncatedTo(ChronoUnit.MINUTES)
            val today = now.atZone(place.zone).toLocalDate()
            val day = PrayerProvider.day(today, place, PrayerProvider.profile(s, place), s)
            val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            val next = events.firstOrNull { it.first.isPrayer && it.second.isAfter(now) }?.first
            val landSeed = place.nameEn.hashCode().toLong() * 7919L + (place.point.latitude * 100).toLong()
            SkyScene(
                SunPaths.of(today, place.point, place.zone), events, now, next,
                hijriDay = HijriDate.of(today, s.hijriAdjust).day, southernHemisphere = place.point.latitude < 0,
                terrain = terrainFor(s.scenery), seed = landSeed * 1_000_003L + today.toEpochDay(), landSeed = landSeed,
                latitude = place.point.latitude, longitude = place.point.longitude,
            )
        }.getOrNull()
    } ?: return
    // The horizon low in the window, so the sky has room over the title; the land fills the last part.
    val layout = remember { SceneLayout(cloudTop = 0f, arcTop = 0.30f, horizon = 0.70f, ground = 1f) }
    Box(modifier) {
        // (Check-in, 10 December 2026) The medium graphics of the home sky (LivingSky): the real sky's photographed cloud
        // sets, drifting with the wind, over the painted scenery; without the Sun's path and its prayers. The low
        // graphics (SimpleSkyLayer) where the user chose them for the home screen.
        if (low) SimpleSkyLayer(scene, layout, scene.nowFraction, page, rtl = false, parallax = parallax, modifier = Modifier.fillMaxSize())
        else LivingSky(scene, layout, scene.nowFraction, scrubbing = false, page = page, description = "", parallax = parallax, pathShown = false,
            modifier = Modifier.fillMaxSize().clearAndSetSemantics { })
        // The status bar's icons and the title read on any sky: a soft shade at the top, and the foot melting into the page.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x59000000), 0.28f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.74f to Color.Transparent, 0.9f to page.copy(alpha = 0.75f), 1f to page)))
    }
}

/** (10 December 2026) The live sky a tab's page puts at its head ([com.noor.app.ui.components.NoorPage]); null: none. */
val LocalTabSky = androidx.compose.runtime.compositionLocalOf<(@Composable (page: Color, parallax: () -> Float, modifier: Modifier) -> Unit)?> { null }

/**
 * (10 December 2026) The pages whose sky is under the status bar now (each page's own key: while a tab cross-fades into
 * another, both are on screen): the status bar's icons are white over the sky, in the light theme too.
 */
val LocalSkyUnderBar = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.snapshots.SnapshotStateMap<Any, Boolean>?> { null }

/** For MainActivity: [TabSky] for the settings in force. */
@Composable
fun rememberTabSky(s: AppSettings): @Composable (Color, () -> Float, Modifier) -> Unit =
    remember(s) { { page, parallax, modifier -> TabSky(s, page, parallax, modifier) } }
