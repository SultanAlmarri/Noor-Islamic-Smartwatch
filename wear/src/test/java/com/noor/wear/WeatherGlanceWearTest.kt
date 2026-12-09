package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import com.noor.prayer.WatchWeather
import com.noor.wear.complication.WeatherComplications
import com.noor.wear.tile.WeatherTileService
import com.noor.wear.weather.WatchWeatherStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.36 glance) The watch's weather complication and tile, from a snapshot as the phone sends it: what they write in
 * English and in Arabic with Arabic-Indic digits, their hourly entries, and what they say when the snapshot is missing,
 * older than three hours, or Real weather is off on the phone (never an old temperature as now's). The tiles are drawn
 * with the watch's own tile renderer into build/screenshots (software renders, not a watch).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WeatherGlanceWearTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Asia/Dubai")
    /** 4 Nov 2026, 14:51 in Dubai (Asr at 15:14 is next): the snapshot was made at 14:40, fetched at 14:10. */
    private val now = TestConfigs.afternoon
    private val nowMs = now.toEpochMilli()

    private fun snapshot(fahrenheit: Boolean = false): WatchWeather {
        val t0 = now.epochSecond / 3600 * 3600
        return WatchWeather(true, fetchedAt = now.epochSecond - 41 * 60, sentAt = nowMs - 11 * 60_000L, fahrenheit = fahrenheit,
            placeEn = "Dubai, United Arab Emirates", placeAr = "دبي، الإمارات", lat = 25.2, lon = 55.3,
            now = WatchWeather.Hour(now.epochSecond, 31.2f, 10, 2, WatchWeather.Sky.PARTLY), feelsLike = 33f,
            day = now.atZone(zone).toLocalDate(), high = 33.6f, low = 24.4f,
            hours = (0 until WatchWeather.HOURS).map { k ->
                WatchWeather.Hour(t0 + k * 3600L, 31f - k, if (k == 3) 40 else 0, if (k == 3) 61 else 1, if (k == 3) WatchWeather.Sky.RAIN else WatchWeather.Sky.PARTLY, k >= 3)
            })
    }

    private fun ComplicationText.at(t: Instant = now) = getTextAt(RuntimeEnvironment.getApplication().resources, t).toString()

    @Test fun theComplicationWritesTheWeather() {
        val ctx = RuntimeEnvironment.getApplication()
        val en = TestConfigs.dubai("en")
        val w = snapshot()
        // Short text: "31°" (between 14:00's 31° and 15:00's 30°, at 14:51: 30.15 → 30°).
        val short = WeatherComplications.data(ctx, en, w, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData
        assertEquals("30°", short.text.at())
        assertNotNull(short.monochromaticImage)
        assertEquals("Weather in Dubai: Partly cloudy, 30°. High 34°, low 24°", short.contentDescription!!.at())
        // Long text: the temperature and the sky, under the day's high and low.
        val long = WeatherComplications.data(ctx, en, w, ComplicationType.LONG_TEXT, nowMs) as LongTextComplicationData
        assertEquals("30° · Partly cloudy", long.text.at())
        assertEquals("H:34° L:24°", long.title!!.at())
        // Ranged: now between the day's low and high.
        val ranged = WeatherComplications.data(ctx, en, w, ComplicationType.RANGED_VALUE, nowMs) as RangedValueComplicationData
        assertEquals(24.4f, ranged.min, 0.01f); assertEquals(33.6f, ranged.max, 0.01f); assertEquals(30.15f, ranged.value, 0.05f)
        assertEquals("30°", ranged.text!!.at())
        // °F as on the phone.
        val f = WeatherComplications.data(ctx, en, snapshot(fahrenheit = true), ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData
        assertEquals("86°", f.text.at())
        val fr = WeatherComplications.data(ctx, en, snapshot(fahrenheit = true), ComplicationType.RANGED_VALUE, nowMs) as RangedValueComplicationData
        assertEquals(24.4f * 9 / 5 + 32, fr.min, 0.01f)
        // Arabic with Arabic-Indic digits.
        val ar = TestConfigs.dubai("ar", arabicDigits = true)
        val shortAr = WeatherComplications.data(ctx, ar, w, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData
        assertEquals("٣٠°", shortAr.text.at())
        val longAr = WeatherComplications.data(ctx, ar, w, ComplicationType.LONG_TEXT, nowMs) as LongTextComplicationData
        assertEquals("٣٠° · غائم جزئيًا", longAr.text.at())
        assertEquals("ع:٣٤° ص:٢٤°", longAr.title!!.at())
        assertTrue(shortAr.contentDescription!!.at().startsWith("الطقس في دبي"))
        // Below zero, with a true minus sign.
        val cold = w.copy(hours = w.hours.map { it.copy(temperature = -2.6f) })
        assertEquals("−3°", (WeatherComplications.data(ctx, en, cold, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData).text.at().replace("\u200E", ""))
        // (0.36) As it is seen in a right-to-left line: "−٣°", not "٣°−".
        val coldAr = (WeatherComplications.data(ctx, ar, cold, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData).text.at()
        val b = java.text.Bidi(coldAr, java.text.Bidi.DIRECTION_RIGHT_TO_LEFT)
        val order: Array<Any> = Array(coldAr.length) { it }
        java.text.Bidi.reorderVisually(ByteArray(coldAr.length) { b.getLevelAt(it).toByte() }, 0, order, 0, coldAr.length)
        assertEquals("−٣°", order.map { coldAr[it as Int] }.filter { it != '\u200E' }.joinToString(""))
    }

    @Test fun withoutFreshWeatherItSaysSo() {
        val ctx = RuntimeEnvironment.getApplication()
        val en = TestConfigs.dubai("en")
        val w = snapshot()
        // More than three hours after the phone fetched it: "--°" and since when, never the old temperature.
        val late = w.fetchedAt * 1000L + WatchWeather.STALE_MS + 60_000L
        val stale = WeatherComplications.data(ctx, en, w, ComplicationType.SHORT_TEXT, late) as ShortTextComplicationData
        assertEquals("--°", stale.text.at())
        assertEquals("Not updated since 2:10 PM", stale.contentDescription!!.at())
        assertEquals("Not updated since 2:10 PM", (WeatherComplications.data(ctx, en, w, ComplicationType.LONG_TEXT, late) as LongTextComplicationData).text.at())
        assertTrue(WeatherComplications.data(ctx, en, w, ComplicationType.RANGED_VALUE, late) is NoDataComplicationData)
        // None yet; the switch off on the phone.
        val none = WeatherComplications.data(ctx, en, null, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData
        assertEquals("--°", none.text.at())
        assertEquals("No weather from your phone yet", none.contentDescription!!.at())
        val off = WatchWeather.decode(WatchWeather(false, sentAt = nowMs).encode())
        val offData = WeatherComplications.data(ctx, en, off, ComplicationType.LONG_TEXT, nowMs) as LongTextComplicationData
        assertEquals("Real weather is off on your phone", offData.text.at())
        val offAr = WeatherComplications.data(ctx, TestConfigs.dubai("ar", arabicDigits = true), off, ComplicationType.SHORT_TEXT, nowMs) as ShortTextComplicationData
        assertEquals("الطقس الحقيقي متوقف في هاتفك", offAr.contentDescription!!.at())
    }

    @Test fun theTimelineMovesOnEachHourThenSaysItIsOld() {
        val ctx = RuntimeEnvironment.getApplication()
        val en = TestConfigs.dubai("en")
        val w = snapshot()
        val tl = WeatherComplications.timeline(ctx, en, w, ComplicationType.SHORT_TEXT, nowMs)!!
        val entries = tl.timelineEntries!!.toList()
        // 15:00, 16:00 and 17:00 before it turns stale at 17:10 (three hours after 14:10), then the stale entry.
        assertEquals(4, entries.size)
        val t15 = ZonedDateTime.of(2026, 11, 4, 15, 0, 0, 0, zone).toInstant()
        assertEquals(t15, entries[0].validity.start)
        assertEquals("30°", (entries[0].complicationData as ShortTextComplicationData).text.at(t15))
        assertEquals(w.staleAtMs, entries[3].validity.start.toEpochMilli())
        assertEquals(w.staleAtMs, entries[2].validity.end.toEpochMilli())
        assertEquals("--°", (entries[3].complicationData as ShortTextComplicationData).text.at())
        // Without fresh weather, one entry only.
        assertTrue(WeatherComplications.timeline(ctx, en, null, ComplicationType.SHORT_TEXT, nowMs)!!.timelineEntries.isNullOrEmpty())
        // The tile: a new entry at each hour and at each prayer (Asr 15:14, Maghrib), until stale.
        val st = WeatherTileService.stretches(en, w, nowMs)
        assertEquals(nowMs, st.first().first)
        assertTrue(st.any { Instant.ofEpochMilli(it.first).atZone(zone).let { z -> z.hour == 15 && z.minute == 14 } })
        assertNull(st.last().second)
        assertEquals(w.staleAtMs, st.last().first)
        for (i in 0 until st.size - 1) assertEquals(st[i].second, st[i + 1].first)
    }

    @Test fun theSnapshotIsKept() {
        val ctx = RuntimeEnvironment.getApplication()
        WatchWeatherStore.reset(ctx)
        assertNull(WatchWeatherStore.current(ctx))
        assertFalse(WatchWeatherStore.save(ctx, "not a snapshot"))
        assertTrue(WatchWeatherStore.save(ctx, snapshot().encode()))
        assertEquals(snapshot().encode(), WatchWeatherStore.current(ctx)!!.encode())
        WatchWeatherStore.reset(ctx)
    }

    @Test fun theTileShowsNowTheHoursAndTheNextPrayer() {
        val ctx = RuntimeEnvironment.getApplication()
        val en = TestConfigs.dubai("en")
        val w = snapshot()
        val tile = WeatherTileService.layout(ctx, Shots.device(225), en, w, nowMs)
        val texts = Shots.texts(tile)
        for (s in listOf("Dubai", "30°", "Partly cloudy", "H:34°", "L:24°", "Asr 3:14 PM · 30°", "Updated 2:10 PM", "3 PM", "5 PM", "28°")) assertTrue("$s in $texts", s in texts)
        Shots.save(Shots.tile(rule.activity, tile, WeatherTileService.resources(), 450), "w036_tile_weather_en")
        val ar = TestConfigs.dubai("ar", arabicDigits = true)
        val tileAr = WeatherTileService.layout(ctx, Shots.device(225), ar, w, nowMs)
        val textsAr = Shots.texts(tileAr)
        assertTrue(textsAr.toString(), "دبي" in textsAr && "٣٠°" in textsAr && textsAr.none { t -> t.any { it in '0'..'9' } })
        Shots.save(Shots.tile(rule.activity, tileAr, WeatherTileService.resources(), 450), "w036_tile_weather_ar")
        Shots.save(Shots.tile(rule.activity, WeatherTileService.layout(ctx, Shots.device(192), en, w, nowMs), WeatherTileService.resources(), 384), "w036_tile_weather_small")
        // Stale, none, off: it says so, with no temperature.
        val late = w.fetchedAt * 1000L + WatchWeather.STALE_MS + 60_000L
        val stale = WeatherTileService.layout(ctx, Shots.device(225), en, w, late)
        val st = Shots.texts(stale)
        assertTrue(st.toString(), "Not updated since 2:10 PM" in st && "--°" in st && "Open Minhad on your phone to update it" in st && st.none { it == "30°" })
        Shots.save(Shots.tile(rule.activity, stale, WeatherTileService.resources(), 450), "w036_tile_weather_stale")
        assertTrue("No weather from your phone yet" in Shots.texts(WeatherTileService.layout(ctx, Shots.device(225), en, null, nowMs)))
        val off = WatchWeather(false, sentAt = nowMs)
        val offTile = WeatherTileService.layout(ctx, Shots.device(225), en, off, nowMs)
        assertTrue("Real weather is off on your phone" in Shots.texts(offTile))
        Shots.save(Shots.tile(rule.activity, offTile, WeatherTileService.resources(), 450), "w036_tile_weather_off")
    }
}
