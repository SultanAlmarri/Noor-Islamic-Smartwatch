package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Renders any screen inside the real app frame (status-bar inset, floating tab bar) with a chosen theme, language,
 * font scale and moment, and saves it under build/design. Software renders, not device photos.
 */
class RenderHarness(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    var theme by mutableStateOf(ThemeMode.DARK)
    var arabic by mutableStateOf(false)
    var fontScale by mutableStateOf(1f)
    /** (Polish hunt, 16 December 2026) Another language than English or Arabic ("ur"...); null: [arabic] decides. */
    var language by mutableStateOf<String?>(null)
    /** (Polish hunt) Text grown as Android 14+ grows it (large text less than small: nonlinear); false: in proportion. */
    var realFontScaling = false
    var clock by mutableStateOf(DEFAULT_NOW)
    var tabRoute by mutableStateOf<String?>(null)
    /** Whether the page under the tab bar scrolls, so its foot fades out behind the bar (not the home screen). */
    var tabFade by mutableStateOf(false)
    var settings by mutableStateOf(DUBAI)
    var screen by mutableStateOf<(@Composable (PaddingValues) -> Unit)?>(null)
    /** Ambient motion on (animations as on a phone with "Remove animations" off); off by default for still renders. */
    var ambient by mutableStateOf(false)
    /** The app's opening (0.14), when a test renders it: the home screen and the tab bar take their parts from it, and its veil is drawn over all. */
    var opening by mutableStateOf<com.noor.app.ui.opening.OpeningState?>(null)

    fun start() {
        // No GPU here: the sky is computed on the spot, so every frame shows the sky of its own moment.
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = language?.let { Locale.forLanguageTag(it) } ?: if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@RenderHarness.fontScale; setLayoutDirection(locale) }
            val ctx = base.createConfigurationContext(config)
            CompositionLocalProvider(
                LocalAmbientMotion provides ambient,
                LocalContext provides ctx,
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic || config.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides if (realFontScaling) Density(ctx) else Density(LocalDensity.current.density, fontScale),
                com.noor.app.ui.opening.LocalOpening provides (opening ?: com.noor.app.ui.opening.OpeningState.None),
            ) {
                NoorTheme(theme) {
                    NoorBackground {
                        val tab = tabRoute
                        val pad = PaddingValues(top = 28.dp, bottom = if (tab != null) 112.dp else 16.dp)
                        screen?.invoke(pad)
                        if (tab != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            com.noor.app.NoorTabBar(tab, {}, fade = tabFade)
                        }
                        opening?.let { com.noor.app.ui.opening.OpeningVeil(it) }
                    }
                }
            }
        }
    }

    /** Saves the screen as it is now, without letting time pass (for frames of an animation). */
    fun frame(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val dir = File("build/design").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun shot(name: String, waitFor: String? = null) {
        if (waitFor != null) rule.waitUntil(20_000) { rule.onAllNodesWithText(waitFor, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val dir = File("build/design").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The owner's rule for the home screen (0.9.2): every prayer of the day is fully visible above the tab bar without
     * scrolling. Checks the lowest text matching each name (the timeline row, below any name in the sky header).
     */
    fun assertPrayersFit(names: List<String>, bottomPadDp: Float = 112f) {
        val root = rule.activity.window.decorView
        val limit = root.height - bottomPadDp * root.resources.displayMetrics.density
        names.forEach { n ->
            val nodes = rule.onAllNodesWithText(n, useUnmergedTree = true).fetchSemanticsNodes()
            org.junit.Assert.assertTrue("$n is not on the screen", nodes.isNotEmpty())
            val lowest = nodes.maxOf { it.boundsInRoot.bottom }
            org.junit.Assert.assertTrue("$n is cut off: its bottom is at ${lowest.toInt()} px, the tab bar starts at ${limit.toInt()} px", lowest <= limit)
        }
    }

    companion object {
        val PRAYERS_EN = listOf("Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha")
        val PRAYERS_AR = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

        /** Wednesday 4 November 2026, 15:29:21 in Dubai: Asr is in progress, Maghrib is next. */
        val DEFAULT_NOW: Instant = ZonedDateTime.of(2026, 11, 4, 15, 29, 21, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val DUBAI = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        fun at(h: Int, m: Int): Instant = ZonedDateTime.of(2026, 11, 4, h, m, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
    }
}
