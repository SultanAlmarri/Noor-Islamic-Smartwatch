package com.noor.app.support

import android.content.Context
import android.content.Intent
import android.os.Build
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn
import com.noor.prayer.geo.todayIn
import com.noor.shared.geo.OfficialTimetables
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Support Minhad (0.34): what the rest of the app touches. Three small hooks: [appOpened] from the activity's start
 * (counts the day; settles a payment only if one is known to be unfinished), [storeOnPhone] for the Settings row, and
 * [cardDue] for the one card. Nothing else of the app knows about support, and nothing here talks to the store at the
 * app's start unless a payment is waiting.
 */
object Support {
    /** The store for this build. Replaced in tests and renders by a fake. */
    @Volatile internal var storeFor: (Context) -> SupportStore = { PlaySupportStore(it) }

    @Volatile private var kept: SupportBook? = null
    /** For tests: another book. */
    @Volatile internal var bookFor: ((Context) -> SupportBook)? = null

    fun book(context: Context): SupportBook = bookFor?.invoke(context) ?: kept ?: synchronized(this) {
        kept ?: StoredSupportBook(context).also { kept = it }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The record as last read, for a decision that must not wait for the disk (the card: there on a page's first frame or not at all). */
    @Volatile var recordNow: SupportRecord? = null
        internal set(value) { field = value; if (value != null) _record.value = value }

    private val _record = kotlinx.coroutines.flow.MutableStateFlow<SupportRecord?>(null)
    /**
     * (0.35 bug hunt) The record as it changes, for what is drawn from it (Settings' banner: "Thank you" once support
     * has been given). Null until first read. The banner read [recordNow] once, in the first seconds after a start
     * before the record had been read, and kept saying "not yet supported".
     */
    val record: kotlinx.coroutines.flow.StateFlow<SupportRecord?> = _record
    @Volatile private var following = false
    @Volatile private var countedDay = 0L

    /** Replaced in tests. */
    @Volatile internal var today: () -> Long = { todayIn(ZoneId.systemDefault()).toEpochDay() }
    @Volatile internal var now: () -> Instant = { Instant.now() }

    /**
     * Minhad has come to the front. A few seconds later, off the main thread: today is counted (once a day, for the
     * card's "has really used the app"), and if a payment was left unfinished the store is asked about it. On every
     * other start no store is touched.
     */
    fun appOpened(context: Context) {
        val app = context.applicationContext
        val day = today()
        if (day == countedDay && following) return
        scope.launch {
            delay(startDelayMs)
            runCatching {
                val book = book(app)
                val r = book.update { SupportAsk.tidied(SupportAsk.opened(it, day), day) }
                countedDay = day
                recordNow = r
                if (!following) { following = true; launch { book.record.collect { recordNow = it; _record.value = it } } }
                _record.value = r
                // (0.35 bug hunt) What the card asks of the phone, found out here, off the main thread, once: until 0.34
                // the card asked Android on the main thread as Settings was drawn.
                storeOnPhone(app); fromStore(app); installedDay(app)
                if (r.unsettled || day <= r.watchUntilDay) SupportSettler.run(app)
            }
        }
    }

    // ---- Is there a store here at all?

    /** Replaced in tests. */
    @Volatile internal var storeProbe: (Context) -> Boolean = { c ->
        // Google Play's billing service, as its library looks for it (the library's manifest makes it visible to Minhad).
        runCatching {
            c.packageManager.queryIntentServices(Intent("com.android.vending.billing.InAppBillingService.BIND").setPackage("com.android.vending"), 0).isNotEmpty()
        }.getOrDefault(false)
    }
    @Volatile private var onPhone: Boolean? = null

    /**
     * Whether Google Play's billing exists on this phone. Without it (Huawei's phones since 2019, phones sold in China,
     * phones with Google removed) support can never work, and Settings does not offer it: a row that leads to "needs
     * Google Play" on a phone that cannot have Google Play is noise. Where the Play Store is there, the row stays even
     * if this build was installed by hand: the page says calmly why it cannot take a payment.
     */
    fun storeOnPhone(context: Context): Boolean = onPhone ?: storeProbe(context.applicationContext ?: context).also { onPhone = it }

    /**
     * (0.35 bug hunt) An answer of the phone's, kept: asked once (off the main thread, [appOpened]) rather than at each
     * drawing of Settings. Asked again only if the question itself is replaced (the tests replace it).
     */
    private class Kept<P, T>(val probe: P, val value: T)
    @Volatile private var fromStoreKept: Kept<(Context) -> String?, Boolean>? = null
    @Volatile private var installedKept: Kept<(Context) -> Long, Long>? = null

    /** Replaced in tests. */
    @Volatile internal var installerProbe: (Context) -> String? = { c ->
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName
            else @Suppress("DEPRECATION") c.packageManager.getInstallerPackageName(c.packageName)
        }.getOrNull()
    }

    /** Whether this build was installed by Google Play: only then can the store take a payment for it. */
    fun fromStore(context: Context): Boolean {
        val probe = installerProbe
        fromStoreKept?.takeIf { it.probe === probe }?.let { return it.value }
        return (probe(context.applicationContext ?: context) == "com.android.vending").also { fromStoreKept = Kept(probe, it) }
    }

    /** Replaced in tests. */
    @Volatile internal var installedProbe: (Context) -> Long = { c ->
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).firstInstallTime }.getOrDefault(System.currentTimeMillis())
    }

    /** The day Minhad was installed on this phone, as an epoch day on the phone's calendar. */
    fun installedDay(context: Context): Long {
        val probe = installedProbe
        installedKept?.takeIf { it.probe === probe }?.let { return it.value }
        return Instant.ofEpochMilli(probe(context.applicationContext ?: context)).dayIn(ZoneId.systemDefault()).toEpochDay()
            .also { installedKept = Kept(probe, it) }
    }

    /** For tests: forget what was found out about the phone and the record. */
    internal fun forget() {
        onPhone = null; recordNow = null; _record.value = null; following = false; countedDay = 0L; kept = null
        fromStoreKept = null; installedKept = null; SupportSettling.forget()
    }

    // ---- The one card

    /**
     * Whether the one card may be on show now ([SupportAsk] has the rules). Answers at once, from what is in memory: if
     * the record has not been read yet (the first seconds after a start) the answer is no, and a later visit asks again.
     */
    fun cardDue(context: Context, s: AppSettings, tables: OfficialTimetables?, now: Instant = this.now(), busy: Boolean = false): Boolean {
        val record = recordNow ?: return false
        // What costs nothing first: the record and the calendar. Then the phone (is there a store, did this build come
        // from it). The day's times are worked out only when everything else says yes.
        val facts = SupportAsk.Facts(today = today(), installedDay = installedDay(context), onboardingDone = s.onboardingDone, record = record,
            storeReady = true, minutesFromPrayer = null, busy = busy)
        if (!SupportAsk.due(facts)) return false
        if (!(storeOnPhone(context) && fromStore(context))) return false
        return SupportAsk.due(facts.copy(minutesFromPrayer = minutesFromPrayer(s, tables, now)))
    }

    /** Minutes between [now] and the nearest of today's six times at the place; null when there is no place. */
    fun minutesFromPrayer(s: AppSettings, tables: OfficialTimetables?, now: Instant): Int? = runCatching {
        val place = PrayerProvider.place(s) ?: return null
        val local = now.clockIn(place.zone)
        val day = PrayerProvider.resolve(local.toLocalDate(), place, PrayerProvider.profile(s, place), s, tables).day
        val minute = local.hour * 60 + local.minute
        day.minutes.values.filterNotNull().minOfOrNull { abs(it - minute) }
    }.getOrNull()

    /** The card was shown, dismissed or followed. */
    fun cardShown(context: Context) { val day = today(); scope.launch { runCatching { recordNow = book(context).update { SupportAsk.shown(it, day) } } } }
    fun cardClosed(context: Context) { scope.launch { runCatching { recordNow = book(context).update { it.copy(cardClosed = true) } } } }

    const val START_DELAY_MS = 4_000L
    /** Shortened in tests. */
    @Volatile internal var startDelayMs = START_DELAY_MS
}

/**
 * Finishes a payment that an earlier visit left unfinished, without the page: one that was waiting for its money (cash
 * at a shop can take days) and has arrived, or one whose answer was lost when the app was closed. Google refunds a
 * purchase it is not told about within three days, so this cannot wait for the person to open the Support page again.
 * It runs only while the record says something is unsettled, or for a week after the store's sheet was last opened (a
 * purchase left unfinished there can be completed from the Play Store itself); the store is connected, asked once, and
 * let go. Someone who never opened the sheet never has the store touched at the app's start.
 */
object SupportSettler {
    private val one = Mutex()

    suspend fun run(context: Context) {
        if (!one.tryLock()) return
        try {
            val book = Support.book(context)
            val r = book.read()
            if (!r.unsettled && Support.today() > r.watchUntilDay) return
            val store = Support.storeFor(context)
            try {
                SupportSettling(store, book).run(onPage = false)
            } finally {
                store.close()
            }
        } finally {
            one.unlock()
        }
    }
}
