package com.noor.app.support

import android.app.Activity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * (0.34) The Support page's purchase logic ([SupportMachine]) against a fake store that behaves as Google Play does
 * (a paid purchase stays owned until it is used up): paid, waiting then paid, closed by the person, failed, an earlier
 * purchase never used up, no store, no prices. No real store and no phone were used.
 */
class SupportMachineTest {
    private val activity = Activity()
    private companion object { const val DAY = 21_000L }
    private val tier2 get() = FakeSupportStore.aed()[1]
    private val tier4 get() = FakeSupportStore.aed()[3]

    /** A page opened on [store]: the machine runs as it does under the page, every step taken at once. */
    private class Page(val store: FakeSupportStore, val book: MemorySupportBook) {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        val machine = SupportMachine(store, book, resumeGraceMs = 0L, today = { DAY })
        val ui get() = machine.ui.value
        init { scope.launch { machine.run() } }
        fun close() { scope.cancel(); store.close() }
    }
    private fun open(store: FakeSupportStore = FakeSupportStore(), book: MemorySupportBook = MemorySupportBook()) = Page(store, book)

    /** (0.35) What the settlings of one run of the app share is forgotten between tests. */
    @Before fun freshApp() = SupportSettling.forget()

    @Test fun theAmountsAreReadSmallestFirst() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val store = FakeSupportStore(StoreAnswer.Ok(FakeSupportStore.aed().shuffled(java.util.Random(4)))).apply { this.gate = gate }
        val page = open(store)
        assertEquals(SupportUi.Phase.LOADING, page.ui.phase)
        gate.complete(Unit)
        assertEquals(SupportUi.Phase.READY, page.ui.phase)
        assertEquals(SupportTiers.IDS, page.ui.products.map { it.id })
        assertEquals("AED 18.99", page.ui.products[1].price)
        assertEquals(0, page.ui.thanks); assertFalse(page.ui.supporter); assertFalse(page.ui.failed); assertFalse(page.ui.pending); assertNull(page.ui.buying)
        page.close()
    }

    @Test fun paid() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier2)
        assertEquals("the store's sheet is open for the amount chosen", listOf(tier2.id), page.store.bought)
        assertEquals(tier2.id, page.ui.buying)
        assertTrue("until the store has been heard, something may be unfinished", page.book.now.unsettled)

        page.store.pays(tier2.id, "token-1")
        assertEquals("the thanks are said once", 1, page.ui.thanks)
        assertTrue(page.ui.supporter); assertNull(page.ui.buying); assertFalse(page.ui.failed); assertFalse(page.ui.pending)
        assertEquals("the purchase was used up, so it can be given again", listOf("token-1"), page.store.finished)
        assertTrue(page.store.held.isEmpty())
        assertEquals(SupportRecord(tips = 1), page.book.now)

        // The same amount again, at once: it is not "already owned".
        page.machine.buy(activity, tier2)
        assertEquals(listOf(tier2.id, tier2.id), page.store.bought)
        page.store.pays(tier2.id, "token-2")
        assertEquals(2, page.ui.thanks)
        assertEquals(2, page.book.now.tips)
        // The store naming the same purchase twice changes nothing.
        page.store.pays(tier2.id, "token-2")
        assertEquals(2, page.ui.thanks)
        assertEquals(2, page.book.now.tips)
        page.close()

        // The next visit: the quiet "Thank you" state, no moment.
        val again = open(FakeSupportStore(), page.book)
        assertTrue(again.ui.supporter)
        assertEquals(0, again.ui.thanks)
        again.close()
    }

    @Test fun aSecondTouchWhileTheSheetIsOpenDoesNothing() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier2)
        page.machine.buy(activity, tier4)
        page.machine.buy(activity, tier2)
        assertEquals(listOf(tier2.id), page.store.bought)
        page.close()
    }

    @Test fun waitingThenPaidWhileThePageIsOpen() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier4)
        page.store.pends(tier4.id, "slow-1")
        assertTrue("the page says the payment is waiting", page.ui.pending)
        assertNull(page.ui.buying); assertEquals(0, page.ui.thanks); assertFalse(page.ui.failed)
        assertTrue("nothing is used up before it is paid", page.store.finished.isEmpty())
        assertEquals(0, page.book.now.tips)
        assertTrue("the store is asked again at the next start", page.book.now.unsettled)

        // Other amounts can be given meanwhile; closing that sheet does not forget the waiting payment.
        page.machine.buy(activity, tier2)
        page.store.cancels()
        assertTrue(page.ui.pending); assertTrue(page.book.now.unsettled)

        page.store.pays(tier4.id, "slow-1")
        assertEquals(1, page.ui.thanks)
        assertFalse(page.ui.pending)
        assertEquals(listOf("slow-1"), page.store.finished)
        assertEquals(SupportRecord(tips = 1), page.book.now)
        page.close()
    }

    @Test fun waitingThenPaidWhileTheAppWasClosed() = runBlocking {
        val store = FakeSupportStore()
        val book = MemorySupportBook()
        val page = open(store, book)
        page.machine.buy(activity, tier4)
        store.pends(tier4.id, "slow-2")
        page.close()
        assertTrue(book.now.unsettled)

        // A later start while the money has not come: asked, nothing to finish, still waiting.
        var r = SupportSettling(store, book).run(onPage = false)
        assertTrue(r.asked); assertEquals(0, r.finished); assertTrue(r.waiting)
        assertTrue(book.now.unsettled); assertEquals(0, book.now.tips); assertFalse(book.now.thanksOwed)

        // The money comes; the next start finishes it without the page (Google would refund it after three days otherwise).
        store.arrives("slow-2")
        r = SupportSettling(store, book).run(onPage = false)
        assertEquals(1, r.finished)
        assertEquals(listOf("slow-2"), store.finished)
        assertEquals(SupportRecord(tips = 1, thanksOwed = true), book.now)

        // The page, whenever it is next opened, says the thanks it owes, once.
        val next = open(store, book)
        assertEquals(1, next.ui.thanks); assertTrue(next.ui.supporter); assertFalse(next.ui.pending)
        assertFalse(book.now.thanksOwed)
        next.close()
        val third = open(store, book)
        assertEquals(0, third.ui.thanks); assertTrue(third.ui.supporter)
        third.close()
    }

    @Test fun waitingThenPaidFoundWhenThePageOpens() = runBlocking {
        val store = FakeSupportStore()
        val book = MemorySupportBook()
        val page = open(store, book)
        page.machine.buy(activity, tier2); store.pends(tier2.id, "slow-3"); page.close()
        store.arrives("slow-3")
        val next = open(store, book)
        assertEquals(1, next.ui.thanks); assertFalse(next.ui.pending); assertTrue(next.ui.supporter)
        assertEquals(SupportRecord(tips = 1), book.now)
        next.close()
    }

    @Test fun closedByThePersonSaysNothing() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier2)
        page.store.cancels()
        assertNull(page.ui.buying)
        assertFalse("closing the sheet is not a failure", page.ui.failed)
        assertEquals(0, page.ui.thanks); assertFalse(page.ui.supporter); assertFalse(page.ui.pending)
        // Nothing is unfinished; only, for a week, the store is asked at each start (see the next test).
        assertEquals(SupportRecord(watchUntilDay = DAY + SupportMachine.WATCH_DAYS), page.book.now)
        assertEquals(SupportUi.Phase.READY, page.ui.phase)
        page.close()
    }

    @Test fun aSheetClosedHereAndCompletedFromThePlayStoreIsNotLost() = runBlocking {
        // Google Play can remind a person of a purchase they left unfinished and let them complete it in the Play Store.
        // The app is not told. Unconfirmed, Google would refund it after three days.
        val store = FakeSupportStore()
        val book = MemorySupportBook()
        val page = open(store, book)
        page.machine.buy(activity, tier2); store.cancels(); page.close()
        assertFalse(book.now.unsettled)
        assertEquals("for a week the start asks the store", DAY + 7, book.now.watchUntilDay)
        // Two days later it is completed from the Play Store; the next start's pass finds it and finishes it.
        store.held += StorePurchase("outside-1", listOf(tier2.id), paid = true)
        val r = SupportSettling(store, book).run(onPage = false)
        assertEquals(1, r.finished)
        assertEquals(listOf("outside-1"), store.finished)
        assertEquals("counted, its thanks owed to the page, and nothing left to watch for", SupportRecord(tips = 1, thanksOwed = true), book.now)
    }

    @Test fun failedSaysOneCalmLine() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier2)
        page.store.fails()
        assertTrue(page.ui.failed); assertNull(page.ui.buying); assertEquals(0, page.ui.thanks)
        assertEquals("nothing was counted", 0, page.book.now.tips)
        assertTrue("an error can hide a payment that did go through: the next start asks the store", page.book.now.unsettled)
        // The line goes when the person tries again.
        page.machine.buy(activity, tier2)
        assertFalse(page.ui.failed)
        page.store.cancels()

        // The sheet could not be opened at all.
        page.store.buyProblem = StoreProblem.OFFLINE
        page.machine.buy(activity, tier2)
        assertTrue(page.ui.failed); assertNull(page.ui.buying)
        page.close()

        // With nothing owned, the next start's pass clears the mark.
        val r = SupportSettling(page.store, page.book).run(onPage = false)
        assertTrue(r.asked)
        assertFalse(page.book.now.unsettled)
    }

    @Test fun anEarlierPurchaseNeverUsedUpIsFinishedWhenThePageOpens() = runBlocking {
        // Paid on an earlier visit; the app was closed before the store could be told.
        val store = FakeSupportStore().apply { held += StorePurchase("old-1", listOf(tier4.id), paid = true) }
        val book = MemorySupportBook(SupportRecord(unsettled = true))
        val page = open(store, book)
        assertEquals(listOf("old-1"), store.finished)
        assertEquals("its thanks were never said: they are now", 1, page.ui.thanks)
        assertEquals(SupportRecord(tips = 1), book.now)
        // And the same amount can be given again.
        page.machine.buy(activity, tier4)
        assertEquals(listOf(tier4.id), store.bought)
        page.close()
    }

    @Test fun alreadyOwnedWhenBuyingIsFinishedThen() = runBlocking {
        // The store could not be asked when the page opened, so the old purchase was not seen...
        val store = FakeSupportStore().apply { held += StorePurchase("old-2", listOf(tier2.id), paid = true); ownedProblem = StoreProblem.OFFLINE }
        val page = open(store)
        assertTrue(store.finished.isEmpty())
        // ...and the person chooses that very amount: the store answers "already owned".
        store.ownedProblem = null
        page.machine.buy(activity, tier2)
        assertTrue("nothing new was bought", store.bought.isEmpty())
        assertEquals(listOf("old-2"), store.finished)
        assertEquals(1, page.ui.thanks); assertNull(page.ui.buying); assertFalse(page.ui.failed)
        assertEquals(1, page.book.now.tips)
        // Now it can be bought.
        page.machine.buy(activity, tier2)
        assertEquals(listOf(tier2.id), store.bought)
        page.close()

        // "Already owned" with nothing to finish (the store still cannot be asked): the calm line, nothing locked.
        val stuck = FakeSupportStore().apply { held += StorePurchase("old-3", listOf(tier2.id), paid = true); ownedProblem = StoreProblem.OFFLINE }
        val other = open(stuck)
        other.machine.buy(activity, tier2)
        assertTrue(other.ui.failed); assertNull(other.ui.buying); assertEquals(0, other.ui.thanks)
        other.close()
    }

    @Test fun thanksAreNotSaidTwiceWhenTheStoreCouldNotBeToldAtOnce() = runBlocking {
        val store = FakeSupportStore().apply { finishProblem = StoreProblem.OFFLINE }
        val book = MemorySupportBook()
        val page = open(store, book)
        page.machine.buy(activity, tier2)
        store.pays(tier2.id, "t-9")
        // The person has paid: the thanks are said, though the store could not be told yet.
        assertEquals(1, page.ui.thanks); assertTrue(page.ui.supporter)
        assertTrue(store.finished.isEmpty())
        assertEquals(SupportRecord(tips = 0, unsettled = true, thankedAhead = true, watchUntilDay = DAY + 7), book.now)
        page.close()

        // The next start tells the store; the tip is counted, and no second thanks are owed.
        store.finishProblem = null
        SupportSettling(store, book).run(onPage = false)
        assertEquals(listOf("t-9"), store.finished)
        assertEquals(SupportRecord(tips = 1), book.now)
        val next = open(store, book)
        assertEquals(0, next.ui.thanks); assertTrue(next.ui.supporter)
        next.close()
    }

    @Test fun noStoreOrNoInternet() = runBlocking {
        for (why in listOf(StoreProblem.NO_STORE, StoreProblem.OFFLINE, StoreProblem.FAILED)) {
            val store = FakeSupportStore(StoreAnswer.No(why)).apply { ownedProblem = why }
            val page = open(store)
            assertEquals("$why", SupportUi.Phase.UNAVAILABLE, page.ui.phase)
            assertTrue(page.ui.products.isEmpty()); assertFalse(page.ui.failed); assertEquals(0, page.ui.thanks)
            // Nothing can be bought, and nothing is marked.
            page.machine.buy(activity, tier2)
            assertTrue(store.bought.isEmpty()); assertNull(page.ui.buying)
            assertEquals(SupportRecord(), page.book.now)
            // "Try again", once the store can be reached.
            store.catalog = StoreAnswer.Ok(FakeSupportStore.aed()); store.ownedProblem = null
            page.machine.load()
            assertEquals(SupportUi.Phase.READY, page.ui.phase)
            assertEquals(6, page.ui.products.size)
            page.close()
        }
    }

    @Test fun pricesMissing() = runBlocking {
        // The store answers, with nothing (the products are not set up, or not sold in this country).
        val none = open(FakeSupportStore(StoreAnswer.Ok(emptyList())))
        assertEquals(SupportUi.Phase.UNAVAILABLE, none.ui.phase)
        none.close()
        // Only some: those are offered.
        val some = open(FakeSupportStore(StoreAnswer.Ok(FakeSupportStore.aed().filter { it.tier in listOf(5, 1, 3) })))
        assertEquals(SupportUi.Phase.READY, some.ui.phase)
        assertEquals(listOf(1, 3, 5), some.ui.products.map { it.tier })
        some.close()
        // A product that is not one of Minhad's six is not offered.
        val odd = open(FakeSupportStore(StoreAnswer.Ok(listOf(SupportProduct("premium_yearly", 0, "$29.99")))))
        assertEquals(SupportUi.Phase.UNAVAILABLE, odd.ui.phase)
        odd.close()
    }

    @Test fun whatIsNotMinhadsIsLeftAlone() = runBlocking {
        val store = FakeSupportStore().apply { held += StorePurchase("else-1", listOf("some_other_product"), paid = true) }
        val page = open(store)
        assertTrue(store.finished.isEmpty())
        assertEquals(0, page.ui.thanks); assertEquals(0, page.book.now.tips)
        page.close()
    }

    @Test fun theAmountsAreNeverLeftLockedIfTheStoreSaysNothing() = runBlocking {
        val page = open()
        page.machine.buy(activity, tier2)
        assertEquals(tier2.id, page.ui.buying)
        // The sheet has gone and the page is in front again, and the store sent no word.
        page.machine.resumed()
        assertNull(page.ui.buying); assertFalse(page.ui.failed); assertEquals(0, page.ui.thanks)
        // If the payment did go through without a word, it is found then.
        page.machine.buy(activity, tier4)
        page.store.held += StorePurchase("quiet-1", listOf(tier4.id), paid = true)
        page.machine.resumed()
        assertEquals(1, page.ui.thanks); assertNull(page.ui.buying); assertEquals(1, page.book.now.tips)
        // Resuming with no sheet open asks nothing.
        val asked = page.store.asked
        page.machine.resumed()
        assertEquals(asked, page.store.asked)
        page.close()
    }

    @Test fun theStoresAnswersAsMinhadsReasons() {
        val c = com.android.billingclient.api.BillingClient.BillingResponseCode::class.java
        fun code(name: String) = c.getField(name).getInt(null)
        assertNull(PlaySupportStore.problem(code("OK")))
        assertEquals(StoreProblem.CANCELLED, PlaySupportStore.problem(code("USER_CANCELED")))
        assertEquals(StoreProblem.OWNED, PlaySupportStore.problem(code("ITEM_ALREADY_OWNED")))
        for (n in listOf("BILLING_UNAVAILABLE", "FEATURE_NOT_SUPPORTED", "ITEM_UNAVAILABLE")) assertEquals(n, StoreProblem.NO_STORE, PlaySupportStore.problem(code(n)))
        for (n in listOf("SERVICE_UNAVAILABLE", "SERVICE_DISCONNECTED", "NETWORK_ERROR", "SERVICE_TIMEOUT")) assertEquals(n, StoreProblem.OFFLINE, PlaySupportStore.problem(code(n)))
        for (n in listOf("ERROR", "DEVELOPER_ERROR", "ITEM_NOT_OWNED")) assertEquals(n, StoreProblem.FAILED, PlaySupportStore.problem(code(n)))
    }

    // ---- (0.35 bug hunt, finding 7) One purchase is counted once, however many paths settle it.

    @Test fun twoSettlingsAtOnceCountOnePurchaseOnce() = runBlocking {
        val store = FakeSupportStore().apply { strict = true; finishDelayMs = 50 }
        val book = MemorySupportBook()
        store.held += StorePurchase("both-1", listOf(tier2.id), paid = true)
        // The app's start and the page's opening settle at the same moment, each with its own settling.
        val a = async(Dispatchers.Default) { SupportSettling(store, book).run(onPage = false) }
        val b = async(Dispatchers.Default) { SupportSettling(store, book).run(onPage = false) }
        val finished = a.await().finished + b.await().finished
        assertEquals("finished once in all", 1, finished)
        assertEquals(listOf("both-1"), store.finished)
        assertEquals(1, book.now.tips)
        assertTrue(book.now.thanksOwed)
    }

    @Test fun aPurchaseUsedUpByThePageIsNotCountedAgainByTheStart() = runBlocking {
        val store = FakeSupportStore().apply { strict = true }
        val book = MemorySupportBook()
        val page = open(store, book)
        page.machine.buy(activity, tier2)
        val p = StorePurchase("page-1", listOf(tier2.id), paid = true)
        store.pays(tier2.id, "page-1")
        assertEquals(1, page.ui.thanks); assertEquals(1, book.now.tips)
        // The start's settling read the store's list before the page used the purchase up: the store now says "used up".
        val r = SupportSettling(store, book).run(purchases = listOf(p), onPage = false)
        assertEquals(0, r.finished); assertFalse(r.left)
        assertEquals("counted once", 1, book.now.tips)
        assertFalse("the thanks were said on the page; none are owed", book.now.thanksOwed)
        page.close()
    }

    @Test fun anAnswerLostEarlierIsCountedOnceWhenTheStoreSaysUsedUp() = runBlocking {
        val store = FakeSupportStore().apply { strict = true }
        val book = MemorySupportBook(SupportRecord(unsettled = true))
        // A purchase the store used up while its answer never reached the app (it is no longer held).
        val p = StorePurchase("lost-1", listOf(tier4.id), paid = true)
        var r = SupportSettling(store, book).run(purchases = listOf(p), onPage = false)
        assertEquals(1, r.finished); assertFalse(r.left)
        assertEquals(SupportRecord(tips = 1, thanksOwed = true), book.now)
        // Seen again (a stale list): not counted twice.
        r = SupportSettling(store, book).run(purchases = listOf(p), onPage = false)
        assertEquals(0, r.finished)
        assertEquals(1, book.now.tips)
    }
}
