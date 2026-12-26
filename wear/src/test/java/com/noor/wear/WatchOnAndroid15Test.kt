package com.noor.wear

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) The watch's pages and tiles as they are on Android 15 (Wear OS 5.1 and later): what the other tests hold
 * on Android 14 (nothing cut, broken inside a word, over the round edge or over another text) held there too, on the
 * smallest watch. Android 15 breaks lines anew; a number against letters that read the other way it takes for wider than it is.
 */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class OtherScreensOn15Test : OtherScreensWhole(192) {
    @Test fun qibla() = qiblaWhole()
    @Test fun tasbih() = tasbihWhole()
    @Test fun start() = startWhole()
    @Test fun settings() = settingsWhole()
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class PrayerNamesOnScreensOn15Test : PrayerNamesOnScreens(192) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class PrayerNamesOnTilesOn15Test : PrayerNamesOnTiles(192) { @Test fun whole() = everyNameIsWhole() }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class WeatherTileOn15Test : WeatherTileWholeTest()
