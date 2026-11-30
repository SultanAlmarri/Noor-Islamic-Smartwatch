package com.noor.app.support

/**
 * What Minhad remembers about support, on the phone only: how many times support was given, and what the one card needs
 * to know to stay out of the way. No name, no amount, no receipt, no date of a payment.
 */
data class SupportRecord(
    /** How many times support was given and finished (0: never). */
    val tips: Int = 0,
    /** A purchase was started, or is waiting for its money: the store is asked about it at the next start ([SupportSettler]). */
    val unsettled: Boolean = false,
    /** A payment finished while the Support page was closed: the page says its thanks the next time it opens. */
    val thanksOwed: Boolean = false,
    /** The thanks were said when the payment was seen, before the store could be told it was received. */
    val thankedAhead: Boolean = false,
    /**
     * The store's sheet was opened lately: until this day (an epoch day; 0: not) the store is asked at each start whether
     * a payment came of it after all. Google Play can let a person finish, from the Play Store itself, a purchase they
     * left unfinished in the app; the app is not told, and a purchase it never confirms is refunded after three days.
     */
    val watchUntilDay: Long = 0L,
    /** On how many different days Minhad was opened, and the last of them (epoch day; 0: none). */
    val daysOpened: Int = 0,
    val lastOpenedDay: Long = 0L,
    /** The day the card was first on show (epoch day; 0: never yet). */
    val cardShownDay: Long = 0L,
    /** The card is over: dismissed, followed, or its days are up. It never comes back. */
    val cardClosed: Boolean = false,
    /** The Support page has been opened (from its row or the card): the person knows it is there. */
    val pageOpened: Boolean = false,
)

/**
 * When the one card that mentions support may be shown. The owner, 30 November 2026: "It shouldn't really annoy the
 * user too much with asking them for money. But it shouldn't be so hidden that the user has no idea."
 *
 * There is a permanent, quiet row in Settings. Besides it, ONE card, once: only to someone who has really used Minhad
 * (installed for [MIN_DAYS_INSTALLED] days and opened on [MIN_DAYS_OPENED] different days), never round a prayer
 * (within [QUIET_MINUTES] minutes of one of the day's times), never before the welcome is done, never while the person
 * is busy on the page, never once they have given, dismissed it, followed it or found the page by themselves, and never
 * on a phone where the store could not take a payment anyway. Once it has been on show it stays for [CARD_DAYS] days at
 * most (someone who came to Settings to change one thing may not have looked), then it is over for good. It never
 * comes back after a year either: once is once. There is no dialog and no notification about support, anywhere.
 *
 * Pure: everything it depends on is in [Facts], the clock too.
 */
object SupportAsk {
    const val MIN_DAYS_INSTALLED = 14
    const val MIN_DAYS_OPENED = 10
    const val QUIET_MINUTES = 3
    const val CARD_DAYS = 7

    data class Facts(
        /** Today, as an epoch day on the phone's own calendar. */
        val today: Long,
        /** The day Minhad was installed (epoch day). */
        val installedDay: Long,
        val onboardingDone: Boolean,
        val record: SupportRecord,
        /** The store's billing is on this phone and this build came from the store. */
        val storeReady: Boolean,
        /** Minutes to or since the nearest of the day's prayer times (never negative); null when no times are known. */
        val minutesFromPrayer: Int?,
        /** The person is doing something on the page the card would be on (typing in its search field). */
        val busy: Boolean = false,
    )

    enum class Answer { SHOW, WELCOME_NOT_DONE, GAVE, CLOSED, KNOWS_THE_PAGE, NO_STORE, TOO_NEW, TOO_FEW_DAYS, DAYS_UP, NEAR_A_PRAYER, BUSY }

    fun answer(f: Facts): Answer {
        val r = f.record
        return when {
            !f.onboardingDone -> Answer.WELCOME_NOT_DONE
            r.tips > 0 -> Answer.GAVE
            r.cardClosed -> Answer.CLOSED
            r.pageOpened -> Answer.KNOWS_THE_PAGE
            !f.storeReady -> Answer.NO_STORE
            // (A clock set back gives a negative age: not yet.)
            f.today - f.installedDay < MIN_DAYS_INSTALLED -> Answer.TOO_NEW
            r.daysOpened < MIN_DAYS_OPENED -> Answer.TOO_FEW_DAYS
            // (A clock set back to before the card's first day: its days are counted as up, rather than begun again.)
            r.cardShownDay != 0L && (f.today - r.cardShownDay > CARD_DAYS || f.today < r.cardShownDay) -> Answer.DAYS_UP
            f.minutesFromPrayer != null && f.minutesFromPrayer <= QUIET_MINUTES -> Answer.NEAR_A_PRAYER
            f.busy -> Answer.BUSY
            else -> Answer.SHOW
        }
    }

    fun due(f: Facts): Boolean = answer(f) == Answer.SHOW

    /** Minhad was opened on [today]: one more day, once a day. */
    fun opened(r: SupportRecord, today: Long): SupportRecord =
        if (r.lastOpenedDay == today) r else r.copy(daysOpened = r.daysOpened + 1, lastOpenedDay = today)

    /** The card is on show on [today]: its days start counting the first time. */
    fun shown(r: SupportRecord, today: Long): SupportRecord = if (r.cardShownDay == 0L) r.copy(cardShownDay = today) else r

    /** The record once the card's days are up: closed, so that nothing has to be worked out again. */
    fun tidied(r: SupportRecord, today: Long): SupportRecord =
        if (!r.cardClosed && r.cardShownDay != 0L && (today - r.cardShownDay > CARD_DAYS || today < r.cardShownDay)) r.copy(cardClosed = true) else r
}
