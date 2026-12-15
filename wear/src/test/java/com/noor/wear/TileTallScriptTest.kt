package com.noor.wear

import androidx.wear.protolayout.LayoutElementBuilders
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.tile.PrayerTileService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * (Bug hunt, 11 December 2026) The prayer tile in Arabic. Seen on a 454 px round Wear OS emulator: Arabic script's tall
 * lines filled the column and the line of the two prayers after the next was squeezed to 2 px (with Arabic-Indic digits in
 * Indonesian too). Where the countdown line can only say "Next" (no live count in those digits), it is left out so that
 * line shows; a live countdown (Western digits) and the tile in English keep every line. Robolectric does not measure a
 * tile, so this checks what the tile holds; the emulator showed it fitting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class TileTallScriptTest {
    private fun texts(e: LayoutElementBuilders.LayoutElement): List<String> = when (e) {
        is LayoutElementBuilders.Text -> listOfNotNull(e.text?.value)
        is LayoutElementBuilders.Box -> e.contents.flatMap { texts(it) }
        is LayoutElementBuilders.Column -> e.contents.flatMap { texts(it) }
        is LayoutElementBuilders.Row -> e.contents.flatMap { texts(it) }
        else -> emptyList()
    }

    private fun tile(language: String, arabicDigits: Boolean): List<String> {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(dubai, language = language, arabicDigits = arabicDigits)) }
        val cfg = runBlocking { app.config.current() }!!
        val iv = Intervals.upcoming(cfg, Instant.now())
        return texts(PrayerTileService.prayerLayout(app, Shots.device(225), cfg, iv[0], iv.drop(1).take(2)))
    }

    @Test fun inArabicDigitsTheBareNextGivesWayToTheTwoPrayersAfter() {
        val ar = tile("ar", arabicDigits = true)
        assertTrue("no bare \"Next\" line: $ar", ar.none { it.trim() == "القادمة" })
        assertTrue("the two prayers after it: $ar", ar.any { it.contains("  ·  ") })
        val en = tile("en", arabicDigits = false)
        assertTrue("English keeps its countdown line: $en", en.any { it.startsWith("in ") || it == "Next" || it == "Now" })
        assertTrue("and the two prayers after it: $en", en.any { it.contains("  ·  ") })
    }
}
