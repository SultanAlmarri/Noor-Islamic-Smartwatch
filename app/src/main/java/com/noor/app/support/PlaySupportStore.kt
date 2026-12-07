package com.noor.app.support

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Google Play's billing as a [SupportStore] (Play Billing Library 9; docs/SUPPORT_034_NOTES.md has what was checked
 * about it). Google's sheet shows the person every way of paying their Google account has in their country (cards,
 * Google Pay, PayPal where Google offers it, the phone bill, Play balance and gift cards): Minhad sees none of it, only
 * that a product was bought.
 *
 * Nothing is made until the first call: the client is built and bound to the Play Store app when the Support page asks
 * for the amounts (or when a payment is known to be unfinished, [SupportSettler]), and let go by [close]. Every call
 * answers, even on a phone with no Play Store (the library reports "billing unavailable"; anything it throws reads as
 * [StoreProblem.NO_STORE]) and even if the store never calls back (a time limit).
 */
class PlaySupportStore(context: Context) : SupportStore {
    private val app = context.applicationContext
    private val out = MutableSharedFlow<StoreUpdate>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val updates: Flow<StoreUpdate> = out

    /** The store's own descriptions of the products, needed to open its sheet. */
    private val details = ConcurrentHashMap<String, ProductDetails>()
    private val connecting = Mutex()
    @Volatile private var client: BillingClient? = null

    private val listener = PurchasesUpdatedListener { result, purchases ->
        val problem = problem(result)
        out.tryEmit(if (problem == null) StoreUpdate.Purchases(purchases.orEmpty().mapNotNull(::purchase)) else StoreUpdate.Stopped(problem))
    }

    /** The client, connected; or why not. (Google's library is used from the main thread, as its guide says.) */
    private suspend fun connected(): Pair<BillingClient?, StoreProblem?> = connecting.withLock {
        withContext(Dispatchers.Main.immediate) {
            val c = client ?: runCatching {
                BillingClient.newBuilder(app).setListener(listener)
                    // (One-time products paid in cash or by a slow method arrive as "pending" first.)
                    .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                    .enableAutoServiceReconnection()
                    .build()
            }.getOrNull()?.also { client = it } ?: return@withContext null to StoreProblem.NO_STORE
            if (c.isReady) return@withContext c to null
            val problem = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<StoreProblem?> { cont ->
                    val answered = AtomicBoolean(false)
                    runCatching {
                        c.startConnection(object : BillingClientStateListener {
                            override fun onBillingSetupFinished(result: BillingResult) { if (answered.compareAndSet(false, true)) cont.resume(problem(result)) }
                            override fun onBillingServiceDisconnected() { /* The library connects again by itself when next used. */ }
                        })
                    }.onFailure { if (answered.compareAndSet(false, true)) cont.resume(StoreProblem.NO_STORE) }
                }
            }
            // (0.35 bug hunt) No answer in time: the connection is let go (it was kept, half made, and never ended) and
            // the store is "offline"; the next question starts afresh.
            if (problem == null && !c.isReady) {
                runCatching { c.endConnection() }
                if (client === c) { client = null; details.clear() }
                null to StoreProblem.OFFLINE
            } else c.takeIf { problem == null } to problem
        }
    }

    override suspend fun products(): StoreAnswer<List<SupportProduct>> {
        val (c, problem) = connected()
        if (c == null) return StoreAnswer.No(problem ?: StoreProblem.NO_STORE)
        val params = QueryProductDetailsParams.newBuilder().setProductList(SupportTiers.IDS.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(ProductType.INAPP).build()
        }).build()
        return ask { done ->
            c.queryProductDetailsAsync(params) { result, found ->
                val p = problem(result)
                if (p != null) done(StoreAnswer.No(p)) else done(StoreAnswer.Ok(found.productDetailsList.mapNotNull { d ->
                    val tier = SupportTiers.tierOf(d.productId) ?: return@mapNotNull null
                    val offer = d.oneTimePurchaseOfferDetails ?: return@mapNotNull null
                    details[d.productId] = d
                    SupportProduct(d.productId, tier, offer.formattedPrice, offer.priceAmountMicros, offer.priceCurrencyCode)
                }.sortedBy { it.tier }))
            }
        }
    }

    override suspend fun buy(activity: Activity, product: SupportProduct): StoreAnswer<Unit> {
        val (c, problem) = connected()
        if (c == null) return StoreAnswer.No(problem ?: StoreProblem.NO_STORE)
        val d = details[product.id] ?: return StoreAnswer.No(StoreProblem.FAILED)
        return withContext(Dispatchers.Main.immediate) {
            runCatching {
                val one = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
                // (Play Billing 8 and later: a one-time product's offer is named by its token, when it has one.)
                d.oneTimePurchaseOfferDetails?.offerToken?.takeIf { it.isNotEmpty() }?.let { one.setOfferToken(it) }
                val result = c.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(one.build())).build())
                problem(result)?.let { StoreAnswer.No(it) } ?: StoreAnswer.Ok(Unit)
            }.getOrElse { StoreAnswer.No(StoreProblem.FAILED) }
        }
    }

    override suspend fun owned(): StoreAnswer<List<StorePurchase>> {
        val (c, problem) = connected()
        if (c == null) return StoreAnswer.No(problem ?: StoreProblem.NO_STORE)
        val params = QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()
        return ask { done ->
            c.queryPurchasesAsync(params) { result, list ->
                val p = problem(result)
                done(if (p != null) StoreAnswer.No(p) else StoreAnswer.Ok(list.mapNotNull(::purchase)))
            }
        }
    }

    override suspend fun finish(purchase: StorePurchase): StoreAnswer<Unit> {
        val (c, problem) = connected()
        if (c == null) return StoreAnswer.No(problem ?: StoreProblem.NO_STORE)
        // (Using a one-time product up also tells Google it was received: no separate acknowledgement is needed.)
        val params = ConsumeParams.newBuilder().setPurchaseToken(purchase.token).build()
        return ask { done ->
            c.consumeAsync(params) { result, _ ->
                // ("Not owned": it was used up already, by the other settling path or by an earlier try whose answer was
                // lost. Said as such, so that it is not counted again: 0.34 read it as a fresh success.)
                val p = if (result.responseCode == BillingResponseCode.ITEM_NOT_OWNED) StoreProblem.GONE else problem(result)
                done(if (p != null) StoreAnswer.No(p) else StoreAnswer.Ok(Unit))
            }
        }
    }

    override fun close() {
        val c = client ?: return
        client = null
        details.clear()
        runCatching { c.endConnection() }
    }

    /** One question to the library, answered once: by its callback, by what it throws, or by the clock. */
    private suspend fun <T> ask(call: (done: (StoreAnswer<T>) -> Unit) -> Unit): StoreAnswer<T> = withContext(Dispatchers.Main.immediate) {
        withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<StoreAnswer<T>> { cont ->
                val answered = AtomicBoolean(false)
                val done: (StoreAnswer<T>) -> Unit = { a -> if (answered.compareAndSet(false, true)) cont.resume(a) }
                runCatching { call(done) }.onFailure { done(StoreAnswer.No(StoreProblem.FAILED)) }
            }
        } ?: StoreAnswer.No(StoreProblem.OFFLINE)
    }

    private fun purchase(p: Purchase): StorePurchase? = when (p.purchaseState) {
        Purchase.PurchaseState.PURCHASED -> StorePurchase(p.purchaseToken, p.products, paid = true)
        Purchase.PurchaseState.PENDING -> StorePurchase(p.purchaseToken, p.products, paid = false)
        else -> null
    }

    companion object {
        const val TIMEOUT_MS = 15_000L

        /** A response of Google's library as Minhad's reason, or null when all is well. */
        internal fun problem(result: BillingResult): StoreProblem? = problem(result.responseCode)

        internal fun problem(code: Int): StoreProblem? = when (code) {
            BillingResponseCode.OK -> null
            BillingResponseCode.USER_CANCELED -> StoreProblem.CANCELLED
            BillingResponseCode.ITEM_ALREADY_OWNED -> StoreProblem.OWNED
            // No Play Store, an old one, an account that cannot buy, a build Play does not know.
            BillingResponseCode.BILLING_UNAVAILABLE, BillingResponseCode.FEATURE_NOT_SUPPORTED, BillingResponseCode.ITEM_UNAVAILABLE -> StoreProblem.NO_STORE
            BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.SERVICE_DISCONNECTED, BillingResponseCode.NETWORK_ERROR -> StoreProblem.OFFLINE
            @Suppress("DEPRECATION") BillingResponseCode.SERVICE_TIMEOUT -> StoreProblem.OFFLINE
            else -> StoreProblem.FAILED
        }
    }
}
