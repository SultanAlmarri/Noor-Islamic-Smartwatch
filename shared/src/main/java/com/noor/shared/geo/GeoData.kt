package com.noor.shared.geo

import android.content.Context
import android.util.Log
import com.noor.prayer.authority.Timetable
import com.noor.prayer.geo.Gazetteer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.GZIPInputStream

/** The offline world gazetteer (GeoNames, CC BY 4.0), loaded once from the app's assets on first use (~100 ms). */
class GazetteerStore(private val context: Context) {
    private val lock = Mutex()
    @Volatile private var loaded: Gazetteer? = null

    suspend fun get(): Gazetteer = loaded ?: lock.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            GZIPInputStream(context.assets.open("gazetteer.bin")).bufferedReader().useLines { Gazetteer.parse(it.toList().asSequence()) }
        }.also { loaded = it }
    }
}

/**
 * Authorities' own published timetables. Bundled with the app (assets/timetables) and, where the authority offers an
 * open-data feed, refreshed into the app's private storage. (25 December 2026) The two are joined, and where both have a day
 * it is the one's that reaches further. The larger of the two was used: 2025 to 2027 has a day fewer than 2024 to 2026, and
 * the new year's times would have been left aside for want of the oldest year's.
 */
class OfficialTimetables(private val context: Context) {
    private val cache = HashMap<String, Timetable?>()

    /** Goes up each time a fresher table is stored, so what was worked out from the old one is known to be old. */
    @Volatile var version: Int = 0
        private set

    @Synchronized
    fun get(id: String): Timetable? = cache.getOrPut(id) {
        val bundled = runCatching { context.assets.open("timetables/$id.csv").bufferedReader().readText() }.getOrNull()?.let { Timetable.parse(id, it) }
        val downloaded = file(id).takeIf { it.exists() }?.let { f -> runCatching { Timetable.parse(id, f.readText()) }.getOrNull() }
        // (As before, the bundled one where they end on the same day.)
        listOfNotNull(downloaded, bundled).sortedBy { it.last }.reduceOrNull { older, newer -> older + newer }
    }

    @Synchronized
    fun store(id: String, table: Timetable) {
        runCatching {
            file(id).parentFile?.mkdirs()
            file(id).writeText(table.encode() + "\n")
            cache.remove(id)
            version++
        }.onFailure { Log.w("NoorTimetables", "could not store $id", it) }
    }

    private fun file(id: String) = File(context.filesDir, "timetables/$id.csv")
}
