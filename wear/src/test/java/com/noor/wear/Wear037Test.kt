package com.noor.wear

import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import com.noor.prayer.HijriDate
import com.noor.wear.complication.HijriData
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.Progress
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 0.37 (night of 25 December 2026, the watch's hunt): what was found stays fixed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Wear037Test {

    /**
     * The watch reads the Data Layer itself when the app opens and while "Sync with phone" waits; the phone's newer
     * settings may arrive (ConfigListenerService) between that reading and its saving. Until 0.36 the older ones read
     * were then saved over the newer.
     */
    @Test fun settingsReadEarlierNeverReplaceNewerOnes() = runBlocking {
        val repo = (RuntimeEnvironment.getApplication() as NoorWearApp).config
        fun sent(place: String, at: Long) = TestConfigs.dubai().copy(placeEn = place, updatedAtEpochMs = at).encode()
        val old = sent("Dubai", 1_000L); val new = sent("Dubai Marina", 2_000L)
        repo.save(old)
        // The older item is read; the newer one arrives and is saved; only then does the reading come back.
        repo.pull { repo.save(new); old }
        assertEquals("Dubai Marina", repo.current()!!.placeEn)
        // Otherwise what is read is stored, as before, whatever its time says (the phone's clock may have been set back).
        val back = sent("Sharjah", 500L)
        repo.pull { back }
        assertEquals("Sharjah", repo.current()!!.placeEn)
        repo.pull { null }
        assertEquals("Sharjah", repo.current()!!.placeEn)
    }

    /**
     * "Sync with phone" says "Up to date" only when the phone's settings have arrived. Until 0.36 it said so whenever
     * the request could be sent, though no answer came (Minhad on the phone not set up, or slow to start).
     */
    @Test fun syncIsDoneOnlyWhenThePhoneAnswered() = runBlocking {
        var looks = 0
        assertEquals("the answer came", Progress.DONE, WearViewModel.answer(sent = true, tries = 16) { ++looks == 3 })
        assertEquals("no more looks once it came", 3, looks)
        looks = 0
        assertEquals("no answer", Progress.FAILED, WearViewModel.answer(sent = true, tries = 16) { looks++; false })
        assertEquals(16, looks)
        assertEquals("not sent", Progress.FAILED, WearViewModel.answer(sent = false, tries = 16) { error("not looked for") })
    }

    /**
     * Another watch face chosen on the watch: the Studio face's service ends, and the phone is told, so that it does not
     * go on saying "Showing on your watch". Until 0.36 the phone was told only when the face was chosen.
     */
    @Test fun thePhoneHearsThatAnotherFaceWasChosen() {
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val before = PlayServices.probe
        // (The report's first question is whether there is a phone link at all: here there is none, so it ends there.)
        PlayServices.probe = { asked.incrementAndGet(); false }
        try {
            PlayServices.forget()
            val service = org.robolectric.Robolectric.buildService(com.noor.wear.studio.StudioFaceService::class.java).create()
            Thread.sleep(500)
            assertEquals("nothing to say yet", 0, asked.get())
            service.destroy()
            val until = System.nanoTime() + 10_000_000_000L
            while (asked.get() == 0 && System.nanoTime() < until) Thread.sleep(50)
            assertEquals("the phone is told once", 1, asked.get())
        } finally { PlayServices.probe = before; PlayServices.forget() }
    }

    /** The Hijri complication's short month in the digits chosen: until 0.36 "ربيع ١" beside a Western "24". */
    @Test fun theShortHijriMonthFollowsTheDigitsChosen() {
        val ctx = RuntimeEnvironment.getApplication()
        // A day in each month of the year from 1 Muharram 1448 on.
        val days = (0L..360L).map { LocalDate.of(2026, 6, 17).plusDays(it) }.distinctBy { HijriDate.of(it, -1).month }
        assertEquals(12, days.size)
        for (arabicDigits in listOf(false, true)) for (day in days) {
            val d = HijriData.data(ctx, TestConfigs.dubai("ar", arabicDigits), ComplicationType.SHORT_TEXT, day) as ShortTextComplicationData
            val shown = d.title!!.getTextAt(ctx.resources, TestConfigs.afternoon).toString() + d.text.getTextAt(ctx.resources, TestConfigs.afternoon)
            val arabicIndic = shown.any { it in '\u0660'..'\u0669' }
            val western = shown.any { it in '0'..'9' }
            assertTrue("$day \"$shown\"", if (arabicDigits) arabicIndic else western)
            assertFalse("$day: two kinds of digits in \"$shown\"", arabicIndic && western)
        }
    }
}
