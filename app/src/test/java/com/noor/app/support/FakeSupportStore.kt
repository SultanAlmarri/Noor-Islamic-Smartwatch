package com.noor.app.support

import android.app.Activity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

/**
 * A store for the tests and the renders: it holds what a test tells it to, and says what a test makes it say. It keeps
 * purchases as Google Play does: a paid one stays "owned" until it is finished (used up), and cannot be bought again
 * meanwhile.
 */
class FakeSupportStore(var catalog: StoreAnswer<List<SupportProduct>> = StoreAnswer.Ok(aed())) : SupportStore {
    private val out = MutableSharedFlow<StoreUpdate>(extraBufferCapacity = 16)
    override val updates = out

    /** What the store holds for the person. */
    val held = mutableListOf<StorePurchase>()
    val finished = mutableListOf<String>()
    val bought = mutableListOf<String>()
    /** When set, the call fails with this. */
    var ownedProblem: StoreProblem? = null
    var finishProblem: StoreProblem? = null
    var buyProblem: StoreProblem? = null
    var closed = false
    /** How many times the store was asked anything (a connection). */
    var asked = 0
    /**
     * (0.35) As Google Play answers a purchase used up already (by another try, or by one whose answer was lost):
     * finishing a purchase the store no longer holds says [StoreProblem.GONE]. Off by default (the older tests finish
     * whatever they are given).
     */
    var strict = false
    /** (0.35) How long finishing takes (two settlings at once overlap in it). */
    var finishDelayMs = 0L
    /** When set, [products] waits for it (the page's loading state). */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun products(): StoreAnswer<List<SupportProduct>> { asked++; gate?.await(); return catalog }

    override suspend fun buy(activity: Activity, product: SupportProduct): StoreAnswer<Unit> {
        asked++
        buyProblem?.let { return StoreAnswer.No(it) }
        // (As Google Play: a product still owned cannot be bought again.)
        if (held.any { product.id in it.productIds }) return StoreAnswer.No(StoreProblem.OWNED)
        bought += product.id
        return StoreAnswer.Ok(Unit)
    }

    override suspend fun owned(): StoreAnswer<List<StorePurchase>> { asked++; return ownedProblem?.let { StoreAnswer.No(it) } ?: StoreAnswer.Ok(held.toList()) }

    override suspend fun finish(purchase: StorePurchase): StoreAnswer<Unit> {
        asked++
        finishProblem?.let { return StoreAnswer.No(it) }
        if (finishDelayMs > 0) kotlinx.coroutines.delay(finishDelayMs)
        if (strict && held.none { it.token == purchase.token }) return StoreAnswer.No(StoreProblem.GONE)
        held.removeAll { it.token == purchase.token }
        finished += purchase.token
        return StoreAnswer.Ok(Unit)
    }

    override fun close() { closed = true }

    // ---- What the person does in the store's sheet

    /** The payment went through. */
    fun pays(id: String, token: String) { held.removeAll { it.token == token }; val p = StorePurchase(token, listOf(id), paid = true); held += p; out.tryEmit(StoreUpdate.Purchases(listOf(p))) }
    /** A slow way of paying was chosen: the money has not arrived. */
    fun pends(id: String, token: String) { val p = StorePurchase(token, listOf(id), paid = false); held += p; out.tryEmit(StoreUpdate.Purchases(listOf(p))) }
    /** The money of a waiting payment arrived while nobody was looking (no update is sent). */
    fun arrives(token: String) { val i = held.indexOfFirst { it.token == token }; held[i] = held[i].copy(paid = true) }
    fun cancels() { out.tryEmit(StoreUpdate.Stopped(StoreProblem.CANCELLED)) }
    fun fails(why: StoreProblem = StoreProblem.FAILED) { out.tryEmit(StoreUpdate.Stopped(why)) }

    companion object {
        /** The six amounts as Google Play prices US$1.99 … US$99.99 in the United Arab Emirates (approximately). */
        private val AED = listOf("7.49", "18.99", "36.99", "74.99", "184.99", "369.99")
        fun aed(): List<SupportProduct> = AED.mapIndexed { i, a -> SupportProduct(SupportTiers.IDS[i], i + 1, "AED $a", (a.toDouble() * 1_000_000).toLong(), "AED") }
        /** The same as Play writes them on a phone set to Arabic. */
        fun aedArabic(): List<SupportProduct> = AED.mapIndexed { i, a -> SupportProduct(SupportTiers.IDS[i], i + 1, "$a د.إ.‏", (a.toDouble() * 1_000_000).toLong(), "AED") }
        private val USD = listOf("1.99", "4.99", "9.99", "19.99", "49.99", "99.99")
        fun usd(): List<SupportProduct> = USD.mapIndexed { i, a -> SupportProduct(SupportTiers.IDS[i], i + 1, "$$a", (a.toDouble() * 1_000_000).toLong(), "USD") }
        /** Long prices: Indonesian rupiah. */
        private val IDR = listOf("Rp 32.000", "Rp 79.000", "Rp 159.000", "Rp 319.000", "Rp 799.000", "Rp 1.599.000")
        fun idr(): List<SupportProduct> = IDR.mapIndexed { i, a -> SupportProduct(SupportTiers.IDS[i], i + 1, a, 0L, "IDR") }
    }
}

/** A [SupportBook] in memory. */
class MemorySupportBook(initial: SupportRecord = SupportRecord()) : SupportBook {
    private val state = MutableStateFlow(initial)
    override val record = state
    val now: SupportRecord get() = state.value
    override suspend fun update(change: (SupportRecord) -> SupportRecord): SupportRecord = state.updateAndGet(change)
}
