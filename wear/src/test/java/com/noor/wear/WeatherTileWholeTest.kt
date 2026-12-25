package com.noor.wear

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.noor.prayer.WatchWeather
import com.noor.prayer.WatchWeather.Hour
import com.noor.prayer.WatchWeather.Sky
import com.noor.wear.tile.WeatherTileService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * 0.37 (25 December 2026): nothing on the weather tile is cut, in every language, on round watches of 192, 208, 225 and
 * 240 dp, at the watch's normal and largest text (1.24). Until 0.36 its foot, "Updated 11:54 AM", lost its end in German,
 * Spanish and others at normal text, and at the largest text the fourth hour. Now, just after midnight (fetched the
 * evening before), too old, none yet and switched off.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w240dp-h240dp-round-watch-xhdpi")
class WeatherTileWholeTest {
    private data class Seen(val text: String, val dp: Float, val cut: Boolean, val feet: Float, val box: String)

    private fun weather(at: Instant, sky: Sky): WatchWeather {
        val t0 = at.epochSecond / 3600 * 3600
        val day = at.atZone(java.time.ZoneId.of("Asia/Dubai")).toLocalDate()
        return WatchWeather(true, fetchedAt = at.epochSecond - 1800, sentAt = at.toEpochMilli() - 1_800_000L, placeEn = "Dubai", placeAr = "دبي", lat = 25.2, lon = 55.3,
            now = Hour(at.epochSecond, 31.2f, 10, 2, sky), feelsLike = 33f, day = day, high = 33.6f, low = 24.4f,
            hours = (0 until WatchWeather.HOURS).map { k -> Hour(t0 + k * 3600L, 31f, 0, 1, sky, false) })
    }

    @Test fun everyTextIsWhole() {
        val wrong = linkedSetOf<String>()
        var seen = 0; var least = 99f; var leastAt = ""
        val zone = java.time.ZoneId.of("Asia/Dubai")
        fun at(h: Int, m: Int) = LocalDate.of(2026, 11, 6).atTime(LocalTime.of(h, m)).atZone(zone).toInstant()
        for (text in listOf(1f, 1.24f)) {
            RuntimeEnvironment.setFontScale(text)
            val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            for (c in Names.configs) for (dp in listOf(192, 208, 225, 240)) {
                val noon = weather(at(12, 4), Sky.PARTLY)
                val cases = listOf(Triple("noon", noon, at(12, 4)), Triple("night", weather(at(0, 15), Sky.THUNDER), at(0, 15)), Triple("evening", weather(at(22, 40), Sky.SHOWERS), at(22, 40)),
                    Triple("too old", noon, at(16, 0)), Triple("none", null, at(12, 4)), Triple("off", WatchWeather(false, sentAt = at(12, 0).toEpochMilli()), at(12, 4)))
                for ((name, w, now) in cases) {
                    val root = WeatherTileService.layout(activity, Shots.device(dp), c, w, now.toEpochMilli())
                    val picture = Shots.tile(activity, root, WeatherTileService.resources(), dp * 2)
                    val tag = c.language + if (c.arabicDigits) "-digits" else ""
                    val what = "$dp dp, $tag, text $text, $name"
                    if (dp == 192 && !c.arabicDigits && name in setOf("night", "too old")) Shots.save(picture, "weather_${name.replace(" ", "")}_${c.language}_${dp}_$text")
                    val texts = texts(activity.window.decorView)
                    seen += texts.size
                    for (s in texts) {
                        if (s.cut) wrong += "cut: $what: \"${s.text}\" (${"%.1f".format(s.dp)} dp)"
                        // (A column too tall for the tile's middle loses the feet of its last line: Bengali's "জুমা" at the largest text.)
                        if (s.feet > 0.5f) wrong += "feet cut by ${"%.1f".format(s.feet)} px: $what: \"${s.text}\" ${s.box}"
                        if (s.dp < least) { least = s.dp; leastAt = "$what: \"${s.text}\" (${"%.1f".format(s.dp)} dp)" }
                    }
                    if (name in setOf("noon", "night", "evening")) {
                        val time = WearText(c).time(Instant.ofEpochSecond(w!!.fetchedAt), c.zone)
                        if (texts.none { time in it.text }) wrong += "no time of the update: $what: ${texts.map { it.text }}"
                        if (texts.count { it.text.endsWith("°") && it.text.length <= 4 } < 4) wrong += "fewer than three hours: $what: ${texts.map { it.text }}"
                    }
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        val told = "$seen texts, ${wrong.size} wrong, the smallest $leastAt\n" + wrong.joinToString("\n")
        File("build/screenshots").apply { mkdirs() }.resolve("weather_tile.txt").writeText(told)
        assertEquals(told.lines().take(80).joinToString("\n") + "\n", 0, wrong.size)
    }

    /** How many pixels of the letters' ink, below, are outside the text's own box or outside a part of the tile that holds it. */
    private fun feetCut(v: TextView): Float {
        val l = v.layout ?: return 0f
        if (v.text.isEmpty()) return 0f
        val i = l.lineCount - 1
        val ink = android.graphics.Rect().also { v.paint.getTextBounds(v.text.toString(), l.getLineStart(i), l.getLineEnd(i), it) }
        var foot = v.totalPaddingTop + l.getLineBaseline(i) + ink.bottom.toFloat()
        var cut = 0f
        var at: View? = v
        while (at != null) {
            cut = maxOf(cut, foot - at.height)
            foot += at.top
            at = at.parent as? View
        }
        return cut
    }

    private fun texts(v: View): List<Seen> = when (v) {
        is TextView -> v.layout.let { l ->
            listOf(Seen(v.text.toString(), v.textSize / 2f, v.text.isNotEmpty() && (l == null || v.height == 0 || (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 || l.getLineMax(it) > v.width + 1f } ||
                l.getLineEnd(l.lineCount - 1) < v.text.length || l.lineCount > v.maxLines), feetCut(v), "top ${v.top} height ${v.height} of ${l?.height}, in ${(v.parent as? View)?.height}"))
        }
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }
}
