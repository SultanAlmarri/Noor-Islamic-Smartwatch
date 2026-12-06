package com.noor.app.support

import android.app.Activity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the Support page shows. */
data class SupportUi(
    val phase: Phase = Phase.LOADING,
    /** The amounts, smallest first ([Phase.READY]). */
    val products: List<SupportProduct> = emptyList(),
    /** The product whose store sheet is open: nothing else can be chosen meanwhile. */
    val buying: String? = null,
    /** A payment is waiting for its money (cash, a slow method): the store finishes it by itself. */
    val pending: Boolean = false,
    /** The last try did not go through: one calm line. (Closing the sheet is not a failure and says nothing.) */
    val failed: Boolean = false,
    /** Counts up each time support has just been given: the page says its thanks when it rises. */
    val thanks: Int = 0,
    /** Support has been given from this phone before: the page is in its quiet "Thank you" state. */
    val supporter: Boolean = false,
) {
    enum class Phase {
        /** The store is being asked for the amounts. */
        LOADING,
        READY,
        /** No store, no internet, or the store has no amounts for this build: a calm line, and the rest of the app is untouched. */
        UNAVAILABLE,
    }
}

/**
 * Settles what the store holds: every paid purchase of Minhad's is used up (so it can be given again, and so that Google
 * does not refund it after three days) and counted; one still waiting for its money is left to wait. Shared by the page
 * ([SupportMachine]) and by the quiet pass at the app's start ([SupportSettler]).
 */
internal class SupportSettling(private val store: SupportStore, private val book: SupportBook) {
    /** [asked]: the store answered. [finished]: purchases used up now. [toThank]: of those, the ones not yet thanked for. */
    data class Result(val asked: Boolean, val finished: Int = 0, val waiting: Boolean = false, val left: Boolean = false, val toThank: Int = 0)

    /** Tokens used up in this run of the app: the store may name a purchase twice (its update, then a query). */
    private val done = HashSet<String>()

    /**
     * Settles [purchases] (default: whatever the store holds). [thanked]: tokens whose thanks were already said in this
     * visit. [onPage]: the page is open and says the thanks itself; otherwise they are owed to its next opening.
     */
    suspend fun run(purchases: List<StorePurchase>? = null, thanked: Set<String> = emptySet(), onPage: Boolean): Result {
        val list = purchases ?: when (val a = store.owned()) {
            is StoreAnswer.Ok -> a.value
            is StoreAnswer.No -> return Result(asked = false)
        }
        val ours = list.filter { p -> p.productIds.any { SupportTiers.tierOf(it) != null } }
        var finished = 0; var left = false; var fresh = 0
        for (p in ours.filter { it.paid && it.token !in done }) {
            when (store.finish(p)) {
                is StoreAnswer.Ok -> { done += p.token; finished++; if (p.token !in thanked) fresh++ }
                is StoreAnswer.No -> left = true
            }
        }
        val waiting = ours.any { !it.paid }
        var toThank = fresh
        book.update { r ->
            // (Thanks said before the store could be told: one of the purchases finished now is that one.)
            val ahead = r.thankedAhead && fresh > 0
            toThank = if (ahead) fresh - 1 else fresh
            // (A payment finished: nothing of that sheet is left to watch for.)
            r.copy(tips = r.tips + finished, unsettled = waiting || left, watchUntilDay = if (finished > 0 && !waiting && !left) 0L else r.watchUntilDay,
                thankedAhead = if (ahead) false else r.thankedAhead,
                thanksOwed = if (onPage) r.thanksOwed else r.thanksOwed || toThank > 0)
        }
        return Result(asked = true, finished = finished, waiting = waiting, left = left, toThank = toThank)
    }
}

/**
 * The Support page's logic, apart from Android and from Google's library so that every path can be tested with a fake
 * store: reading the amounts, opening the store's sheet, what comes back from it (paid, waiting, closed, failed, already
 * owned), and settling what an earlier visit left unfinished.
 */
class SupportMachine(
    private val store: SupportStore, private val book: SupportBook, private val resumeGraceMs: Long = RESUME_GRACE_MS,
    /** Today as an epoch day (the clock, given). */
    private val today: () -> Long = { Support.today() },
) {
    private val state = MutableStateFlow(SupportUi())
    val ui: StateFlow<SupportUi> = state.asStateFlow()

    private val settling = SupportSettling(store, book)
    private val lock = Mutex()
    /** Tokens thanked for in this visit. */
    private val thanked = HashSet<String>()

    /** Runs for as long as the page is open: reads the amounts, then follows the store. */
    suspend fun run() = coroutineScope {
        launch { store.updates.collect { onUpdate(it) } }
        load()
    }

    /** Asks the store again (the page's "Try again"). */
    suspend fun load() {
        state.update { it.copy(phase = SupportUi.Phase.LOADING, failed = false) }
        val settled = lock.withLock { settling.run(thanked = thanked, onPage = true) }
        val answer = store.products()
        // (Thanks owed for a payment that finished while the page was closed are said now, once.)
        var owed = false
        val record = book.update { owed = it.thanksOwed; it.copy(thanksOwed = false) }
        val list = (answer as? StoreAnswer.Ok)?.value.orEmpty().filter { it.tier in 1..SupportTiers.COUNT }.sortedBy { it.tier }
        state.update {
            it.copy(
                phase = if (list.isEmpty()) SupportUi.Phase.UNAVAILABLE else SupportUi.Phase.READY, products = list,
                pending = if (settled.asked) settled.waiting else it.pending, supporter = record.tips > 0 || record.thankedAhead,
                thanks = it.thanks + settled.toThank + if (owed) 1 else 0,
            )
        }
    }

    /** One of the amounts was chosen: the store's sheet opens. */
    suspend fun buy(activity: Activity, product: SupportProduct) {
        val now = state.value
        if (now.phase != SupportUi.Phase.READY || now.buying != null) return
        state.update { it.copy(buying = product.id, failed = false) }
        // (From here until the store has been heard, something may be left unfinished: the next start asks.)
        // (And for a week the store is asked at each start: a sheet closed here can still be completed from the Play Store.)
        val until = today() + WATCH_DAYS
        book.update { it.copy(unsettled = true, watchUntilDay = until) }
        when (val a = store.buy(activity, product)) {
            is StoreAnswer.Ok -> Unit
            is StoreAnswer.No -> onUpdate(StoreUpdate.Stopped(a.why))
        }
    }

    /**
     * The page is in front again (the store's sheet has gone). The store normally says what came of it; if it has said
     * nothing after a moment, it is asked, so that the amounts never stay locked.
     */
    suspend fun resumed() {
        val was = state.value.buying ?: return
        delay(resumeGraceMs)
        if (state.value.buying != was) return
        val r = lock.withLock { settling.run(thanked = thanked, onPage = true) }
        state.update { it.copy(buying = null, pending = if (r.asked) r.waiting else it.pending, thanks = it.thanks + r.toThank, supporter = it.supporter || r.finished > 0) }
    }

    private suspend fun onUpdate(u: StoreUpdate) {
        when (u) {
            is StoreUpdate.Purchases -> lock.withLock {
                val ours = u.list.filter { p -> p.productIds.any { SupportTiers.tierOf(it) != null } }
                // The thanks come first, at once: the person has done their part. Telling the store follows.
                val fresh = ours.filter { it.paid && thanked.add(it.token) }
                if (fresh.isNotEmpty()) state.update { it.copy(buying = null, failed = false, supporter = true, thanks = it.thanks + fresh.size) }
                val r = settling.run(ours, thanked = thanked, onPage = true)
                if (r.left) book.update { it.copy(thankedAhead = true) }
                state.update { it.copy(buying = null, pending = r.waiting) }
            }
            is StoreUpdate.Stopped -> when (u.why) {
                StoreProblem.CANCELLED -> {
                    // Closed by the person: nothing is said. (Nothing new can be unfinished; a payment already waiting still is.)
                    book.update { it.copy(unsettled = state.value.pending || it.thankedAhead) }
                    state.update { it.copy(buying = null) }
                }
                StoreProblem.OWNED -> {
                    // An earlier payment for this amount was never used up: it is finished now, with its thanks.
                    val r = lock.withLock { settling.run(thanked = thanked, onPage = true) }
                    state.update { it.copy(buying = null, failed = r.finished == 0, pending = if (r.asked) r.waiting else it.pending,
                        thanks = it.thanks + r.toThank, supporter = it.supporter || r.finished > 0) }
                }
                else -> state.update { it.copy(buying = null, failed = true) }
            }
        }
    }

    companion object {
        const val RESUME_GRACE_MS = 1500L
        /** For how many days after the store's sheet was opened the store is asked at the app's start. */
        const val WATCH_DAYS = 7L
    }
}
