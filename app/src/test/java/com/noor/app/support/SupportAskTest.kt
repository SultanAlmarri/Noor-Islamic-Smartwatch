package com.noor.app.support

import com.noor.app.support.SupportAsk.Answer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.34) When the one card that mentions support may be shown ([SupportAsk]): only after real use, never round a
 * prayer, never twice, never after giving, never where it could not work. The clock is a number given to the rule.
 */
class SupportAskTest {
    private val day0 = 20_800L   // the day Minhad was installed (an epoch day)

    /** Someone who has used Minhad for three weeks, on twelve days, at a quiet moment, on a phone whose store works. */
    private fun facts(
        today: Long = day0 + 21, record: SupportRecord = SupportRecord(daysOpened = 12, lastOpenedDay = day0 + 21),
        onboardingDone: Boolean = true, storeReady: Boolean = true, minutesFromPrayer: Int? = 95, busy: Boolean = false,
    ) = SupportAsk.Facts(today, day0, onboardingDone, record, storeReady, minutesFromPrayer, busy)

    @Test fun shownOnlyAfterRealUse() {
        assertEquals(Answer.SHOW, SupportAsk.answer(facts()))
        assertTrue(SupportAsk.due(facts()))

        // Installed for fewer than 14 days: never, however often it was opened.
        for (age in 0..13) assertEquals("day $age", Answer.TOO_NEW, SupportAsk.answer(facts(today = day0 + age, record = SupportRecord(daysOpened = 40))))
        assertEquals(Answer.SHOW, SupportAsk.answer(facts(today = day0 + 14)))
        // Opened on fewer than 10 different days: never, however long ago it was installed.
        for (days in 0..9) assertEquals("$days days", Answer.TOO_FEW_DAYS, SupportAsk.answer(facts(today = day0 + 400, record = SupportRecord(daysOpened = days))))
        assertEquals(Answer.SHOW, SupportAsk.answer(facts(record = SupportRecord(daysOpened = 10))))
        // The phone's clock set back to before the install: not yet.
        assertEquals(Answer.TOO_NEW, SupportAsk.answer(facts(today = day0 - 30)))
    }

    @Test fun aDayIsCountedOnce() {
        var r = SupportRecord()
        r = SupportAsk.opened(r, day0); r = SupportAsk.opened(r, day0); r = SupportAsk.opened(r, day0)
        assertEquals(1, r.daysOpened)
        r = SupportAsk.opened(r, day0 + 1); r = SupportAsk.opened(r, day0 + 1)
        assertEquals(2, r.daysOpened)
        // Ten openings on one day are one day; ten days are ten.
        var one = SupportRecord(); repeat(10) { one = SupportAsk.opened(one, day0) }
        assertEquals(1, one.daysOpened)
        var ten = SupportRecord(); for (d in 0 until 10) ten = SupportAsk.opened(ten, day0 + 2 * d)
        assertEquals(10, ten.daysOpened)
    }

    @Test fun neverRoundAPrayer() {
        for (m in 0..SupportAsk.QUIET_MINUTES) assertEquals("$m min", Answer.NEAR_A_PRAYER, SupportAsk.answer(facts(minutesFromPrayer = m)))
        assertEquals(Answer.SHOW, SupportAsk.answer(facts(minutesFromPrayer = SupportAsk.QUIET_MINUTES + 1)))
        // No place yet, so no times: nothing to keep clear of.
        assertEquals(Answer.SHOW, SupportAsk.answer(facts(minutesFromPrayer = null)))
    }

    @Test fun neverBeforeTheWelcomeIsDoneNorWhileBusyNorWithoutAStore() {
        assertEquals(Answer.WELCOME_NOT_DONE, SupportAsk.answer(facts(onboardingDone = false)))
        assertEquals(Answer.BUSY, SupportAsk.answer(facts(busy = true)))
        assertEquals(Answer.NO_STORE, SupportAsk.answer(facts(storeReady = false)))
    }

    @Test fun neverAfterGivingDismissingOrFindingThePage() {
        val used = SupportRecord(daysOpened = 30)
        assertEquals(Answer.GAVE, SupportAsk.answer(facts(record = used.copy(tips = 1))))
        assertEquals(Answer.CLOSED, SupportAsk.answer(facts(record = used.copy(cardClosed = true))))
        assertEquals(Answer.KNOWS_THE_PAGE, SupportAsk.answer(facts(record = used.copy(pageOpened = true))))
        // Dismissed is for good: not a month later, not a year later, not five years later.
        for (later in listOf(30L, 365L, 366L, 5 * 365L)) assertFalse(SupportAsk.due(facts(today = day0 + 21 + later, record = used.copy(cardClosed = true, cardShownDay = day0 + 21))))
        // And giving is for good, even if the card was never seen.
        for (later in listOf(30L, 365L, 5 * 365L)) assertFalse(SupportAsk.due(facts(today = day0 + 21 + later, record = used.copy(tips = 3))))
    }

    @Test fun onceShownItStaysAWeekThenIsOver() {
        val first = day0 + 21
        var r = SupportAsk.shown(SupportRecord(daysOpened = 12), first)
        assertEquals(first, r.cardShownDay)
        // (Shown again later: its first day stays.)
        r = SupportAsk.shown(r, first + 3)
        assertEquals(first, r.cardShownDay)
        for (d in 0..SupportAsk.CARD_DAYS) assertEquals("day +$d", Answer.SHOW, SupportAsk.answer(facts(today = first + d, record = r)))
        assertEquals(Answer.DAYS_UP, SupportAsk.answer(facts(today = first + SupportAsk.CARD_DAYS + 1, record = r)))
        assertEquals(Answer.DAYS_UP, SupportAsk.answer(facts(today = first + 400, record = r)))
        // The clock set back does not start its days again.
        assertEquals(Answer.DAYS_UP, SupportAsk.answer(facts(today = first - 1, record = r)))

        // When its days are up the record is closed, and stays so.
        assertFalse(SupportAsk.tidied(r, first + SupportAsk.CARD_DAYS).cardClosed)
        val over = SupportAsk.tidied(r, first + SupportAsk.CARD_DAYS + 1)
        assertTrue(over.cardClosed)
        assertEquals(Answer.CLOSED, SupportAsk.answer(facts(today = first + 1, record = over)))
        // A record whose card was never shown is not closed by the passing of time.
        assertFalse(SupportAsk.tidied(SupportRecord(daysOpened = 3), first + 1000).cardClosed)
    }

    @Test fun theProductsAreTheSixFixedNames() {
        assertEquals(listOf("support_tier_1", "support_tier_2", "support_tier_3", "support_tier_4", "support_tier_5", "support_tier_6"), SupportTiers.IDS)
        assertEquals(2, SupportTiers.tierOf(SupportTiers.SUGGESTED))
        assertEquals(null, SupportTiers.tierOf("premium_yearly"))
    }
}
