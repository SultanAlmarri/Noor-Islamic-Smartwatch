package com.noor.wear

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.tile.ToolsTileService
import com.noor.wear.tile.WeatherTileService
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) A touch on a tile opens Minhad wherever it lands. On the prayer tile only the button "All times" did, and the
 * large time, the thing a finger goes to, did nothing; so with the title and the date of the tools' tile. The weather's tile has
 * always opened. The three tools keep their own pages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class TileOpensWhereverTouchedTest {
    private fun inside(e: LayoutElement): List<LayoutElement> = when (e) {
        is LayoutElementBuilders.Box -> e.contents
        is LayoutElementBuilders.Column -> e.contents
        is LayoutElementBuilders.Row -> e.contents
        else -> emptyList()
    }

    private fun opens(e: LayoutElement): String? {
        val m = (e as? LayoutElementBuilders.Box)?.modifiers ?: (e as? LayoutElementBuilders.Column)?.modifiers
            ?: (e as? LayoutElementBuilders.Row)?.modifiers ?: (e as? LayoutElementBuilders.Text)?.modifiers
        return (m?.clickable?.onClick as? ActionBuilders.LaunchAction)?.androidActivity?.let { a ->
            (a.keyToExtraMapping[MainActivity.EXTRA_DEST] as? ActionBuilders.AndroidStringExtra)?.value ?: "no page named"
        }
    }

    /** What a touch on each text opens: the innermost thing around it that takes one, as the renderer has it. */
    private fun touched(e: LayoutElement, around: String = "nothing"): List<Pair<String, String>> {
        val here = opens(e) ?: around
        return ((e as? LayoutElementBuilders.Text)?.text?.value?.let { listOf(it to here) }.orEmpty()) + inside(e).flatMap { touched(it, here) }
    }

    private fun pages(e: LayoutElement): List<String> = listOfNotNull(opens(e)) + inside(e).flatMap(::pages)

    @Test fun everyTextOpensTheApp() {
        val app = RuntimeEnvironment.getApplication()
        val device = Shots.device(225)
        val now = TestConfigs.afternoon
        val seen = LinkedHashMap<String, String>()
        for (language in listOf("en", "ar")) {
            val c = TestConfigs.dubai(language)
            val iv = Intervals.upcoming(c, now)
            val day = now.atZone(c.zone).toLocalDate()
            val tools = ToolsTileService.layout(app, device, c, day, 254, iv[0])
            for ((tile, layout) in listOf(
                "prayer" to PrayerTileService.prayerLayout(app, device, c, iv[0], iv.drop(1).take(2)),
                "prayer, not set up" to PrayerTileService.setupLayout(app, device),
                "tools" to tools,
                "weather" to WeatherTileService.layout(app, device, c, null, now.toEpochMilli()),
            )) for ((text, page) in touched(layout).filter { it.first.isNotBlank() }) if (page != Dest.HOME) seen["$language, $tile tile: \"$text\""] = page
            assertEquals("$language: the tools open their own pages", setOf(Dest.QIBLA, Dest.TASBIH, Dest.CALENDAR), pages(tools).toSet() - Dest.HOME)
        }
        assertEquals("texts that open nothing, or another page than Home", emptyMap<String, String>(), seen.toMap())
    }
}
