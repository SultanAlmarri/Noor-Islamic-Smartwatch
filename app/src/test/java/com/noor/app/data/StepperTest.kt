package com.noor.app.data

import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (0.35 bug hunt, finding 8) The steppers of Settings (a prayer's minutes, the Hijri date's days) change the value
 * stored by one step, inside one edit of the store: until 0.34 each touch wrote "the value on screen + 1", so two quick
 * touches before the screen had caught up gave +1 instead of +2. One test method (DataStore is one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StepperTest {
    @Test fun eachTouchIsOneStepFromTheValueStored() = runBlocking {
        // The arithmetic: one step, kept within the range; a value stored outside it comes back in.
        assertEquals(1, SettingsRepository.stepped(0, 1, SettingsRepository.OFFSET_RANGE))
        assertEquals(-1, SettingsRepository.stepped(0, -1, SettingsRepository.OFFSET_RANGE))
        assertEquals(15, SettingsRepository.stepped(15, 1, SettingsRepository.OFFSET_RANGE))
        assertEquals(-15, SettingsRepository.stepped(-15, -1, SettingsRepository.OFFSET_RANGE))
        assertEquals(15, SettingsRepository.stepped(40, -1, SettingsRepository.OFFSET_RANGE))
        assertEquals(2, SettingsRepository.stepped(2, 1, SettingsRepository.HIJRI_RANGE))
        assertEquals(-2, SettingsRepository.stepped(-2, -1, SettingsRepository.HIJRI_RANGE))

        val repo = SettingsRepository(ApplicationProvider.getApplicationContext())
        // (0.35) Read from the store itself: [SettingsRepository.settings] is shared (0.35 performance) and may still
        // replay the value from before the last edit for a moment.
        // Three quick touches at once on Asr's "+": three minutes, none lost.
        (1..3).map { async(Dispatchers.Default) { repo.stepOffset(Prayer.ASR, 1) } }.awaitAll()
        assertEquals(3, repo.current().offsets[Prayer.ASR] ?: 0)
        // Then two on "−", and the other prayers untouched.
        (1..2).map { async(Dispatchers.Default) { repo.stepOffset(Prayer.ASR, -1) } }.awaitAll()
        assertEquals(1, repo.current().offsets[Prayer.ASR] ?: 0)
        assertEquals(0, repo.current().offsets[Prayer.FAJR] ?: 0)
        // Far past the end: held at +15.
        (1..20).map { async(Dispatchers.Default) { repo.stepOffset(Prayer.ASR, 1) } }.awaitAll()
        assertEquals(15, repo.current().offsets[Prayer.ASR] ?: 0)

        // The Hijri date: two quick touches, two days; never past ±2.
        (1..2).map { async(Dispatchers.Default) { repo.stepHijriAdjust(-1) } }.awaitAll()
        assertEquals(-2, repo.current().hijriAdjust)
        (1..3).map { async(Dispatchers.Default) { repo.stepHijriAdjust(-1) } }.awaitAll()
        assertEquals(-2, repo.current().hijriAdjust)
        (1..3).map { async(Dispatchers.Default) { repo.stepHijriAdjust(1) } }.awaitAll()
        assertEquals(1, repo.current().hijriAdjust)
    }
}
