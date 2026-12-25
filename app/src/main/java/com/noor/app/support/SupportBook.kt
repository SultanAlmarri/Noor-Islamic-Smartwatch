package com.noor.app.support

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Where the [SupportRecord] is kept. */
interface SupportBook {
    val record: Flow<SupportRecord>
    suspend fun read(): SupportRecord = record.first()
    /** Changes the record in one step and gives back what it is now (or would be: storage that is full keeps the old one). */
    suspend fun update(change: (SupportRecord) -> SupportRecord): SupportRecord
}

// A small file of its own (not the app's settings): a damaged one is replaced by an empty one.
private val Context.supportData: DataStore<Preferences> by com.noor.shared.settingsStore("minhad_support")

/** The record on the phone's own storage. Read only when something asks: nothing here runs at the app's start. */
class StoredSupportBook(context: Context) : SupportBook {
    private val data = context.applicationContext.supportData

    private object K {
        val tips = intPreferencesKey("tips")
        val unsettled = booleanPreferencesKey("unsettled")
        val thanksOwed = booleanPreferencesKey("thanks_owed")
        val thankedAhead = booleanPreferencesKey("thanked_ahead")
        val watchUntilDay = longPreferencesKey("watch_until_day")
        val daysOpened = intPreferencesKey("days_opened")
        val lastOpenedDay = longPreferencesKey("last_opened_day")
        val cardShownDay = longPreferencesKey("card_shown_day")
        val cardClosed = booleanPreferencesKey("card_closed")
        val pageOpened = booleanPreferencesKey("page_opened")
    }

    private fun decode(p: Preferences) = SupportRecord(
        tips = p[K.tips] ?: 0, unsettled = p[K.unsettled] ?: false, thanksOwed = p[K.thanksOwed] ?: false, thankedAhead = p[K.thankedAhead] ?: false,
        watchUntilDay = p[K.watchUntilDay] ?: 0L,
        daysOpened = p[K.daysOpened] ?: 0, lastOpenedDay = p[K.lastOpenedDay] ?: 0L,
        cardShownDay = p[K.cardShownDay] ?: 0L, cardClosed = p[K.cardClosed] ?: false, pageOpened = p[K.pageOpened] ?: false,
    )

    override val record: Flow<SupportRecord> = data.data.map(::decode).distinctUntilChanged()

    override suspend fun update(change: (SupportRecord) -> SupportRecord): SupportRecord {
        var after = SupportRecord()
        // (25 December 2026) Storage that does not take it (full) no longer ends the app: what the store said is acted on, and
        // the thanks are given. What must not begin without its record asks whether it was kept ([SupportMachine.buy]).
        try { data.edit { p ->
            val r = change(decode(p)); after = r
            p[K.tips] = r.tips; p[K.unsettled] = r.unsettled; p[K.thanksOwed] = r.thanksOwed; p[K.thankedAhead] = r.thankedAhead
            p[K.watchUntilDay] = r.watchUntilDay
            p[K.daysOpened] = r.daysOpened; p[K.lastOpenedDay] = r.lastOpenedDay
            p[K.cardShownDay] = r.cardShownDay; p[K.cardClosed] = r.cardClosed; p[K.pageOpened] = r.pageOpened
        } } catch (e: java.io.IOException) { android.util.Log.w("NoorSupport", "the record could not be written", e) }
        return after
    }
}
