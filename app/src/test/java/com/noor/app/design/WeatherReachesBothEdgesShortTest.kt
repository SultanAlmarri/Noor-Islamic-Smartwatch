package com.noor.app.design

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (25 December 2026) As [WeatherReachesBothEdgesTest], on a short phone, where the weather's words come close to the land's foot. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi", instrumentedPackages = ["com.noor.app.ui.weather.map"], shadows = [WeatherReachesBothEdgesTest.NoMapCard::class])
class WeatherReachesBothEdgesShortTest : WeatherReachesBothEdgesTest() {
    override val pictures = "weather_short"
}
