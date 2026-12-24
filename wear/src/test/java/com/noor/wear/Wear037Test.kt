package com.noor.wear

import com.noor.wear.ui.Progress
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
}
