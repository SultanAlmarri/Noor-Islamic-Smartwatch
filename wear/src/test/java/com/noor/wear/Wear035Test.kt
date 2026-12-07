package com.noor.wear

import android.icu.text.NumberFormat
import android.icu.util.ULocale
import com.noor.prayer.dhikr.TasbihPreset
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.data.ConfigRepository
import com.noor.wear.data.ReceivedSounds
import com.noor.wear.studio.HealthSlots
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.ui.WearViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** 0.35 bug hunt (D): the watch app's findings stay fixed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Wear035Test {

    /**
     * The Studio face reads steps and heart rate as the provider writes them in the watch's own language. Until 0.34 a
     * French or Russian watch showed 6 steps for "6 480", a German, Turkish or Indonesian one "--" from a thousand steps,
     * a Bengali one never a number.
     */
    @Test fun healthNumbersInEveryShippedLanguage() {
        val cases = mapOf(
            // English, Arabic (Arabic-Indic digits, its thousands sign), Malay: as before.
            "6,480" to 6480, "٦٬٤٨٠" to 6480, "72" to 72, "72 bpm" to 72, "١٢٣ خطوة" to 123, "12 345" to 12345,
            // French (narrow no-break space), Russian (no-break space), a thin space.
            "6 480" to 6480, "6 480 шагов" to 6480, "12 345" to 12345, "1 234 567" to 1234567,
            // German, Turkish, Indonesian, Spanish: a dot; Swiss German: an apostrophe.
            "6.480" to 6480, "6.480 Schritte" to 6480, "1.234.567" to 1234567, "6'480" to 6480, "6’480" to 6480,
            // Bengali digits, with India's groups; Urdu's extended Arabic-Indic digits; Devanagari.
            "৬,৪৮০" to 6480, "১,২৩,৪৫৬" to 123456, "৭২" to 72, "۶٬۴۸۰" to 6480, "६,४८०" to 6480,
            // Not a whole number the face can stand behind: decimals, numbers shortened to thousands, nothing.
            "6.4" to null, "6,4" to null, "6.48" to null, "٦٫٤" to null, "6.4K" to null, "6,4 тыс." to null, "6 тыс." to null,
            "6,5 B" to null, "6,5 rb" to null, "6,5 mil" to null, "৬.৫ হা" to null, "6.4k" to null, "--" to null, "" to null,
            // A group of three is never followed by a fourth digit; a lone sign at the end is not a decimal.
            "8," to 8, "72 BPM" to 72,
        )
        for ((text, want) in cases) assertEquals("\"$text\"", want, HealthSlots.parse(text))

        // Every count as each shipped language's own number format writes it (Android's ICU), and a few more.
        val tags = listOf("en", "ar", "ar-EG", "in", "ms", "tr", "fr", "de", "de-CH", "es", "ru", "ur", "bn", "fa", "hi")
        val rnd = java.util.Random(35)
        val numbers = listOf(0, 7, 72, 999, 1000, 6480, 10_000, 99_999, 123_456, 1_234_567) + List(300) { rnd.nextInt(2_000_000) }
        for (tag in tags) {
            val f = NumberFormat.getIntegerInstance(ULocale.forLanguageTag(tag))
            for (n in numbers) assertEquals("$tag \"${f.format(n.toLong())}\"", n, HealthSlots.parse(f.format(n.toLong())))
        }
    }

    /**
     * The watch's own settings are rebuilt when official times the stored weeks lack come within reach, not every day
     * while a table runs past the weeks' end (until 0.34: rewritten, every tile and complication redrawn, the alerts
     * re-armed and the phone told, once a day, for nothing).
     */
    @Test fun officialWeeksAreNotRebuiltEveryDay() {
        val today = LocalDate.of(2026, 12, 7)
        // A long table: yesterday's weeks ended at yesterday + 56; today's end a day later. Not a reason.
        assertFalse(ConfigRepository.moreOfficial(today.plusDays(55), today.plusDays(56), today))
        assertFalse(ConfigRepository.moreOfficial(today.plusDays(50), today.plusDays(56), today))
        // The stored weeks run short (a table ended, a newer one came with an update): at once.
        assertTrue(ConfigRepository.moreOfficial(LocalDate.of(2026, 12, 31), today.plusDays(56), today))
        assertTrue(ConfigRepository.moreOfficial(null, today.plusDays(40), today))
        assertFalse(ConfigRepository.moreOfficial(today.plusDays(10), today.plusDays(10), today))
        assertFalse(ConfigRepository.moreOfficial(today.plusDays(10), null, today))
    }

    /** Settings arriving while a sound is being received leave the file being written alone. */
    @Test fun aSoundBeingReceivedIsNotPruned() {
        val app = RuntimeEnvironment.getApplication()
        val dir = ReceivedSounds.dir(app).apply { mkdirs() }
        val writing = File(dir, "adhan.madinah.ogg.part").apply { writeText("half") }
        val left = File(dir, "adhan.egypt.ogg.part").apply { writeText("left over") }
        ReceivedSounds.receivingForTest(writing.name, true)
        ReceivedSounds.prune(app, null)
        assertTrue(writing.exists())
        assertFalse("a part no transfer is writing still goes", left.exists())
        ReceivedSounds.receivingForTest(writing.name, false)
        ReceivedSounds.prune(app, null)
        assertFalse(writing.exists())
    }

    /**
     * The tile's live countdown is formatted by the watch in the watch's own language: where that writes other digits than
     * the ones chosen in Minhad, the line says "Next" (as with Arabic-Indic digits chosen), never "in ٢ h ٣ min".
     */
    @Test fun theTileCountdownNeverShowsTheWatchsOtherDigits() {
        assertTrue(PrayerTileService.watchWritesWesternDigits(Locale.US))
        assertTrue(PrayerTileService.watchWritesWesternDigits(Locale.FRANCE))
        assertTrue(PrayerTileService.watchWritesWesternDigits(Locale.forLanguageTag("ar-MA")))
        assertFalse(PrayerTileService.watchWritesWesternDigits(Locale.forLanguageTag("ar-EG")))
        assertFalse(PrayerTileService.watchWritesWesternDigits(Locale.forLanguageTag("bn")))
        val ctx = RuntimeEnvironment.getApplication()
        val cfg = TestConfigs.dubai("en")
        val iv = Intervals.upcoming(cfg, TestConfigs.afternoon)[0]
        assertNotNull(PrayerTileService.countdown(ctx, WearText(cfg), cfg, iv, western = true).dynamicValue)
        val other = PrayerTileService.countdown(ctx, WearText(cfg), cfg, iv, western = false)
        assertNull(other.dynamicValue)
        assertEquals("Next", other.staticValue)
    }

    /**
     * A preset chosen (or a reset) on the counter's options page is what the counter shows and counts from at once, not
     * once storage has caught up. Until 0.34 the counter kept the state it was first drawn with, and its next count wrote
     * the old preset back over the choice.
     */
    @Test fun aChosenPresetIsTheCountersAtOnce() {
        val vm = WearViewModel(RuntimeEnvironment.getApplication())
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val before = vm.tasbih.value ?: TasbihState()
        val chosen = before.choose(TasbihPreset.entries.first { it != before.preset })
        vm.saveTasbih(chosen)
        assertEquals(chosen, vm.tasbih.value)
        // A count right away counts the chosen preset.
        val counted = vm.tasbih.value!!.increment(LocalDate.now()).first
        vm.saveTasbih(counted)
        assertEquals(chosen.preset, vm.tasbih.value!!.preset)
        // Once written, storage holds the same, and so does the counter.
        val repo = (RuntimeEnvironment.getApplication() as NoorWearApp).tasbih
        var stored: TasbihState? = null
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            stored = kotlinx.coroutines.runBlocking { repo.current() }
            if (stored == counted) break
            Thread.sleep(20)
        }
        assertEquals(counted, stored)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(counted, vm.tasbih.value)
    }
}
