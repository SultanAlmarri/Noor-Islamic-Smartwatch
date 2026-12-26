package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.adhan.RingPlace
import com.noor.app.adhan.RingSkyPlan
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.today.MoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.SunPaths
import com.noor.prayer.CalculationProfile
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.Moon
import com.noor.testing.steadyComposeRule
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) The Sun in an alarm's sky keeps the user's own clock, by the pixels drawn: its last edge leaves the visible
 * skyline at the minute of Maghrib, its first shows at the minute of Shuruq; twelve minutes from them the whole disc stands clear
 * over the land, and it goes down evenly between. (The first film: half in the dunes at 5:28 PM, gone at 5:36, Maghrib at 5:40;
 * in the morning first seen 11 minutes after Shuruq.) The Moon the same at its rise and its set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h400dp-xxhdpi")
class AlarmSkySunTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private class Town(val name: String, val point: GeoPoint, val zone: ZoneId, val profile: CalculationProfile, val dates: List<LocalDate>)
    private val seasons = listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2027, 3, 20), LocalDate.of(2027, 6, 21), LocalDate.of(2027, 9, 23))
    private val dubai = Town("dubai", GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai"), Profiles.DUBAI_IACAD, seasons)
    private val towns = listOf(dubai,
        Town("makkah", GeoPoint(21.4225, 39.8262), ZoneId.of("Asia/Riyadh"), Profiles.UMM_AL_QURA, seasons),
        Town("london", GeoPoint(51.5074, -0.1278), ZoneId.of("Europe/London"), Profiles.MWL, seasons),
        Town("jakarta", GeoPoint(-6.2088, 106.8456), ZoneId.of("Asia/Jakarta"), Profiles.INDONESIA, seasons),
        Town("reykjavik", GeoPoint(64.1466, -21.9426), ZoneId.of("Atlantic/Reykjavik"), Profiles.MWL, listOf(seasons[1])))
    private fun config(t: Town) = WatchConfig(point = t.point, zoneId = t.zone.id, placeEn = "x", placeAr = null, fromGps = false, profileId = t.profile.id,
        asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

    private class Look(val place: RingPlace, val at: Instant, val sun: SunTimes?, val width: Float, val rtl: Boolean)
    private var look by mutableStateOf<Look?>(null)
    private val d = 3f
    private val spilt = ArrayList<String>()
    /** The window as high as an editor's card has it: the words' 87 dp between the air over and under them. */
    private val high = AlarmSky.TOP + 87f + AlarmSky.BELOW

    private fun begin() = rule.setContent {
        look?.let { l ->
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalLayoutDirection provides if (l.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box(Modifier.width(412.dp).height(high.dp).background(Color(CARD))) {
                    key(l) { AlarmSkyWindow(l.place, l.at, Modifier.width(l.width.dp).height(high.dp), l.sun) }
                }
            }
        }
    }
    private fun picture(l: Look): Bitmap {
        look = l; rule.waitForIdle()
        val root = rule.activity.window.decorView
        val b = Bitmap.createBitmap(root.width, (high * d).toInt(), Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
        // Under the nearest dune's edge is the card alone: no light of the Sun's or the Moon's lies on it.
        for (y in b.height - 5 until b.height - 1) for (x in 0 until b.width step 3) { val p = b.getPixel(x, y); if (p != CARD) { spilt += "%08x at $x, $y".format(p); return b } }
        return b
    }

    /** The bright disc in a picture: how high it is (px), how wide its lowest row is, and its rows. */
    private class Disc(val height: Int, val foot: Int, val top: Int, val bottom: Int) { override fun toString() = "$height px high, foot $foot" }
    private fun disc(b: Bitmap, bright: (Int, Int) -> Boolean): Disc {
        val rows = (0 until b.height).map { y -> y to (0 until b.width).count { bright(it, y) } }.filter { it.second >= 2 }
        return if (rows.isEmpty()) Disc(0, 0, 0, 0) else Disc(rows.size, rows.last().second, rows.first().first, rows.last().first)
    }
    /** (Nearly white: the glow round the disc and the sky at these minutes are yellow and orange.) */
    private fun sun(b: Bitmap): Disc = disc(b) { x, y -> b.getPixel(x, y).let { (it shr 16 and 255) >= 240 && (it shr 8 and 255) >= 225 && (it and 255) >= 196 } }
    private fun save(b: Bitmap, name: String) { val out = File("build/design/alarmsun").apply { mkdirs() }; File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun theSunLeavesTheSkylineAtMaghribAndShowsAtShuruq() {
        MoonLook.hiddenForTests = true
        try {
            begin()
            val r = SunDisc.LOW_DP * d; val bad = ArrayList<String>(); val report = StringBuilder(); var n = 0
            fun check(name: String, place: RingPlace, sun: SunTimes?, event: Instant, morning: Boolean, width: Float, rtl: Boolean, keep: Boolean) {
                // Minutes of the day's side the Sun is up on: 12, 3 and 1 with the Sun up, then one with it down.
                val seen = listOf(12, 3, 1, -1).map { m ->
                    val b = picture(Look(place, event.plusSeconds((if (morning) m else -m) * 60L), sun, width, rtl)); n++
                    if (keep) save(b, "${name}_${if (morning) "shuruq" else "maghrib"}_${if (m < 0) "down1" else "up$m"}")
                    sun(b)
                }
                val what = "$name ${if (morning) "Shuruq" else "Maghrib"} ${width.toInt()} dp${if (rtl) " rtl" else ""}"
                report.appendLine("SUN $what: 12 min $seen")
                val (whole, three, one, down) = seen
                if (whole.height < 1.8f * r || whole.foot > 1.3f * r) bad += "$what: 12 minutes from it the disc is not whole: $whole of ${2 * r} px"
                if (three.height < 0.3f * r) bad += "$what: 3 minutes from it only $three"
                if (one.height < 1) bad += "$what: a minute from it the Sun is not there"
                if (down.height > 0) bad += "$what: on the other side of it the Sun is still there: $down"
                if (!(whole.height > three.height && three.height > one.height)) bad += "$what: not evenly: $seen"
            }
            for (t in towns) for ((i, date) in t.dates.withIndex()) {
                val c = config(t); val day = c.day(date)
                // (Every place has both widths and both ways of reading; all of them at every season were seen once, 26 December.)
                for (morning in listOf(true, false)) for ((width, rtl) in listOf(if ((i % 2 == 0) == morning) 380f to (i >= 2) else 288f to (i < 2))) check("${t.name}_$date",
                    RingPlace(t.point, t.zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L), SunTimes(c), day.instant(if (morning) Prayer.SHURUQ else Prayer.MAGHRIB)!!, morning, width, rtl, t === dubai && i == 0)
            }
            // Every scenery, and other lands of the dunes.
            val c = config(dubai); val day = c.day(seasons[0])
            for (scenery in Scenery.entries) for (seed in if (scenery == Scenery.DUNES) listOf(1L, 2L, 7L) else listOf(7L)) for (morning in listOf(true, false)) check("dubai_${scenery.name.lowercase()}_$seed",
                RingPlace(dubai.point, dubai.zone, scenery, SkyGraphics.AUTO, 0, seed), SunTimes(c), day.instant(if (morning) Prayer.SHURUQ else Prayer.MAGHRIB)!!, morning, 380f, false, seed == 7L && scenery == Scenery.SEA)
            // A school whose Maghrib is in the dusk (4.5 degrees under the horizon): the Sun sets when it sets, not then.
            val tehran = Town("tehran", GeoPoint(35.6892, 51.3890), ZoneId.of("Asia/Tehran"), Profiles.TEHRAN, seasons); val tc = config(tehran)
            val sets = RingSkyPlan.sunEvents(SunPaths.of(seasons[0], tehran.point, tehran.zone), seasons[0], tehran.zone).first { it.first == Prayer.MAGHRIB }.second
            assertTrue("its Maghrib is well after the sunset", tc.day(seasons[0]).instant(Prayer.MAGHRIB)!!.epochSecond - sets.epochSecond > 10 * 60)
            check("tehran_sunset", RingPlace(tehran.point, tehran.zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L), SunTimes(tc), sets, false, 380f, false, false)
            println(report); File("build/design/alarmsun").mkdirs(); File("build/design/alarmsun/sun.txt").writeText(report.toString() + bad.joinToString("\n"))
            assertTrue("${bad.size} faults in $n pictures:\n" + bad.take(70).joinToString("\n"), bad.isEmpty())
            assertTrue("light on the card in ${spilt.size} of $n pictures: ${spilt.take(5)}", spilt.isEmpty())
        } finally { MoonLook.hiddenForTests = false }
    }

    @Test fun theMoonComesOutOfTheLandAtItsRiseAndGoesIntoItAtItsSet() {
        MoonFace.load(org.robolectric.RuntimeEnvironment.getApplication().assets)
        begin()
        val bad = ArrayList<String>(); val report = StringBuilder(); val r = com.noor.app.ui.today.SkyMoon.radiusPx(380 * d) * 1.25f
        // The nights after a full Moon, when it rises in the dark, and those a few days before one, when it sets in it.
        for ((t, date) in listOf(dubai to LocalDate.of(2026, 12, 26), towns[2] to LocalDate.of(2027, 1, 23), towns[3] to LocalDate.of(2026, 12, 25), towns[1] to LocalDate.of(2027, 6, 20),
            dubai to LocalDate.of(2026, 12, 21), towns[2] to LocalDate.of(2027, 1, 18), towns[3] to LocalDate.of(2026, 12, 20), towns[2] to LocalDate.of(2027, 9, 12))) {
            val from = date.atTime(12, 0).atZone(t.zone).toEpochSecond().toDouble()
            for ((when_, rises) in Moon.risesAndSets(from, from + 86400, t.point.latitude, t.point.longitude)) for (scenery in listOf(Scenery.DUNES, Scenery.SEA)) {
                val place = RingPlace(t.point, t.zone, scenery, SkyGraphics.AUTO, 0, 7L)
                if (SunPaths.of(Instant.ofEpochSecond(when_.toLong()).atZone(t.zone).toLocalDate(), t.point, t.zone).elevationAt(Instant.ofEpochSecond(when_.toLong())) > -10) continue
                // (Since the Sun's path is one curve, 26 December 2026, its winter's narrow day fills the width as every other: London's
                // January Moon, setting far north of it, leaves the window by its side, as on the home screen. Then none of it is there.)
                val beside = (when_.toLong() + (if (rises) 12 else -12) * 60L).let { x ->
                    val scene = AlarmSky.scene(place, Instant.ofEpochSecond(x).atZone(t.zone).toLocalDate(), null)
                    val view = com.noor.app.ui.today.SkyView(scene, 380 * d, high * d, d, AlarmSky.layout(high * d, d), rtl = false, sunR = com.noor.app.ui.today.SunDisc.LOW_DP * d)
                    MoonLook.of(Moon.at(x.toDouble(), t.point.latitude, t.point.longitude), view.geometry, 1f).x.let { it < r || it > 380 * d - r }
                }
                // (Only the Moon's own light: the same picture without it taken away.)
                val seen = listOf(12, 3, -1).map { m ->
                    val l = Look(place, Instant.ofEpochSecond(when_.toLong() + (if (rises) m else -m) * 60L), null, 380f, false)
                    val with = picture(l); MoonLook.hiddenForTests = true
                    val without = try { picture(Look(l.place, l.at, null, 380f, false)) } finally { MoonLook.hiddenForTests = false }
                    if (scenery == Scenery.DUNES) save(with, "moon_${t.name}_${if (rises) "rise" else "set"}_${if (m < 0) "down1" else "up$m"}")
                    disc(with) { x, y -> (with.getPixel(x, y) shr 8 and 255) - (without.getPixel(x, y) shr 8 and 255) > 48 }
                }
                val what = "${t.name} ${if (rises) "moonrise" else "moonset"} ${scenery.name.lowercase()}"
                report.appendLine("MOON ${if (beside) "beside the window, " else ""}$what: 12 min $seen")
                if (beside) { if (seen[0].height > 2.2f * r || seen[2].height > 0) bad += "$what, beside the window: $seen"; continue }
                if (seen[0].height < 1.4f * r) bad += "$what: 12 minutes from it the disc is not whole: ${seen[0]} of ${2 * r}"
                if (seen[1].height < 0.2f * r || seen[1].height >= seen[0].height) bad += "$what: 3 minutes from it: ${seen[1]}"
                if (seen[2].height > 0) bad += "$what: under the horizon it is still there: ${seen[2]}"
            }
        }
        println(report); File("build/design/alarmsun").mkdirs(); File("build/design/alarmsun/moon.txt").writeText(report.toString() + bad.joinToString("\n"))
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
        for (what in listOf("moonrise", "moonset")) assertTrue("three nights with a $what in the dark:\n$report", report.lines().count { what in it && "beside" !in it } >= 3 * 2)
        assertTrue("light on the card in ${spilt.size} pictures: ${spilt.take(5)}", spilt.isEmpty())
    }

    private companion object { const val CARD = 0xFF202830.toInt() }
}
