package com.noor.app.support

import android.app.Activity
import kotlinx.coroutines.flow.Flow

/**
 * (0.34) Support Minhad: a voluntary, one-time payment to the app's maker, through the store the app was installed
 * from. The owner, 30 November 2026: "a donation feature ... extremely easy ... every form of payment ... no ads or
 * any subscription of any kind. Everything will be 100% free". On Google Play a payment taken inside an app must go
 * through Google Play's billing (docs/SUPPORT_034_NOTES.md quotes the policy), so the amounts are six fixed one-time
 * products ("any amount" is not something a store's billing offers), priced by Play in each country's own money and
 * paid with whatever the person already has in their Google account. Nothing is unlocked by giving.
 *
 * The products' names are fixed here and must be made under exactly these names in Play Console
 * (docs/SUPPORT_SETUP.md). Each is bought, then used up at once ("consumed"), so that it can be given again.
 */
object SupportTiers {
    const val COUNT = 6
    val IDS: List<String> = (1..COUNT).map { "support_tier_$it" }

    /** The one the page quietly suggests: the second smallest. A larger one would be pressure. */
    const val SUGGESTED = "support_tier_2"

    /** 1..6 for one of Minhad's products, null for anything else. */
    fun tierOf(id: String): Int? = IDS.indexOf(id).takeIf { it >= 0 }?.plus(1)
}

/** One amount as the store offers it here. [price] is the store's own text ("AED 18.99"): it is shown as it is. */
data class SupportProduct(val id: String, val tier: Int, val price: String, val amountMicros: Long = 0L, val currency: String = "")

/** Something the store holds for this person: paid for, or still waiting for the money ([paid] false: cash, a slow method). */
data class StorePurchase(val token: String, val productIds: List<String>, val paid: Boolean)

/** Why the store did not do what was asked. */
enum class StoreProblem {
    /** No store's billing on this phone, or this build is not one the store knows. */
    NO_STORE,
    /** The store cannot be reached now (no internet, the store's service is down or updating). */
    OFFLINE,
    /** The person closed the store's sheet. Not an error: nothing is said. */
    CANCELLED,
    /** The store still holds an earlier purchase of this product that was never used up. */
    OWNED,
    /**
     * (0.35 bug hunt) Asked to use up a purchase the store no longer holds: it was used up already (by the other of the
     * two that settle, or by an earlier try whose answer was lost).
     */
    GONE,
    /** Anything else. */
    FAILED,
}

sealed interface StoreAnswer<out T> {
    data class Ok<T>(val value: T) : StoreAnswer<T>
    data class No(val why: StoreProblem) : StoreAnswer<Nothing>
}

/** What the store tells the app after its sheet was opened. */
sealed interface StoreUpdate {
    data class Purchases(val list: List<StorePurchase>) : StoreUpdate
    data class Stopped(val why: StoreProblem) : StoreUpdate
}

/**
 * The store, as the Support page needs it. [PlaySupportStore] is Google Play's; the tests and the renders use a fake.
 * Nothing here runs until the page opens (or a payment is known to be waiting): the app's start, its battery use and
 * its working offline are untouched.
 */
interface SupportStore {
    /** The amounts on offer here, smallest first. Connects to the store first if need be. */
    suspend fun products(): StoreAnswer<List<SupportProduct>>

    /** Opens the store's own sheet for [product]. Ok: the sheet is open; what happens in it arrives in [updates]. */
    suspend fun buy(activity: Activity, product: SupportProduct): StoreAnswer<Unit>

    /** What comes of a sheet opened with [buy]. */
    val updates: Flow<StoreUpdate>

    /** What the store holds for this person that was never used up, paid or still waiting. */
    suspend fun owned(): StoreAnswer<List<StorePurchase>>

    /**
     * Uses a paid purchase up (which also tells the store it was received): it can then be bought again. A purchase the
     * store is never told about is refunded by Google after three days.
     */
    suspend fun finish(purchase: StorePurchase): StoreAnswer<Unit>

    /** Lets the store go. */
    fun close()
}
