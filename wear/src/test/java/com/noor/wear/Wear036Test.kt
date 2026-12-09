package com.noor.wear

import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.face.FaceHealth
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import com.noor.wear.studio.HealthSlots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.TimeZone

/** 0.36 (home fixes): the watch's findings stay fixed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Wear036Test {

    /**
     * Thousands on the watch (the Qibla's distance, also spoken; the tasbih's totals; the tile) are grouped as on the
     * phone: in German, Turkish, Indonesian and Spanish with a dot, in French with a narrow no-break space, in Russian
     * with a no-break space. Until 0.35 the watch wrote "2,345 km" in all of them, which there reads as two and a third.
     */
    @Test fun thousandsAreGroupedAsOnThePhone() {
        val expected = mapOf(
            "en" to "2,345", "ar" to "2,345", "de" to "2.345", "tr" to "2.345", "in" to "2.345", "es" to "2.345",
            "fr" to "2 345", "ru" to "2 345", "ms" to "2,345", "ur" to "2,345", "bn" to "2,345",
        )
        assertEquals("every shipped language", Langs.shipped.map { it.tag }.toSet(), expected.keys)
        for (l in Langs.shipped) for (arabicDigits in listOf(false, true)) {
            val t = WearText(TestConfigs.dubai(l.tag, arabicDigits))
            val phone = TextFormat(l, if (arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, false, Words.of(l))
            for (n in listOf(0L, 7L, 999L, 1_000L, 2_345L, 12_345L, 1_234_567L, -2_345L)) {
                assertEquals("${l.tag} digits=$arabicDigits $n", phone.grouped(n), t.count(n))
            }
            if (!arabicDigits) assertEquals(l.tag, expected[l.tag], t.count(2345))
            else assertEquals(l.tag, "٢٬٣٤٥", t.count(2345))
        }
    }

    /**
     * Two changes to the watch's own settings made at the same moment (two quick taps on the alerts of two prayers)
     * both count: each is read and saved in one step. Until 0.35 each read the settings, then saved its change: the
     * second could save over the first.
     */
    @Test fun quickChangesToTheWatchsSetupAllCount() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp
        val repo = app.config
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        val here = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
        repo.saveSetup(LocalSetup(here))
        val all = repo.state.first().setup!!.alertPrayers
        val off = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        assertTrue(all.containsAll(off))
        coroutineScope {
            off.map { p -> async(Dispatchers.Default) { repo.updateSetup { it.copy(alertPrayers = it.alertPrayers - p) } } }.awaitAll()
        }
        val after = repo.state.first().setup!!
        assertEquals("every tap counted", all - off.toSet(), after.alertPrayers)
        assertEquals("the place kept", here, after.place)
        assertNotNull("recalculated", repo.current())
    }

    /**
     * The Studio face keeps its health numbers for the watch's face page at most once a minute while they stay the same,
     * not only when they change: the page shows them for half an hour after they were kept, and until 0.35 a watch at
     * rest for half an hour showed "--" there.
     */
    @Test fun healthNumbersAreKeptWhileTheyStayTheSame() {
        val context = RuntimeEnvironment.getApplication()
        val t0 = 1_800_000_000_000L
        assertTrue("a change is kept at once", HealthSlots.keepDue(true, t0, t0 + 1))
        assertFalse("the same numbers, within the minute", HealthSlots.keepDue(false, t0, t0 + 59_999))
        assertTrue("the same numbers, a minute on", HealthSlots.keepDue(false, t0, t0 + 60_000))
        assertTrue("the clock went back", HealthSlots.keepDue(false, t0, t0 - 1))
        assertTrue("never kept", HealthSlots.keepDue(false, 0L, t0))

        // What the face does over 40 still minutes, rendering once a minute: kept then, the page still has them.
        val h = FaceHealth(72, 6480)
        var keptAt = 0L
        var writes = 0
        for (minute in 0..40) for (second in listOf(0, 15, 30, 45)) {
            val now = t0 + minute * 60_000L + second * 1_000L
            if (HealthSlots.keepDue(minute == 0 && second == 0, keptAt, now)) { HealthSlots.keep(context, h, now); keptAt = now; writes++ }
        }
        assertEquals("once a minute, not at every frame", 41, writes)
        val end = t0 + 40 * 60_000L + 45_000L
        assertEquals(h, HealthSlots.kept(context, end))
        // Kept only once, as until 0.35: gone after half an hour.
        HealthSlots.keep(context, h, t0)
        assertNull(HealthSlots.kept(context, end))
    }
}
