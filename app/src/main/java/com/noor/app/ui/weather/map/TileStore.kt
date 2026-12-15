package com.noor.app.ui.weather.map

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask

/**
 * (Map round 17, the owner, 11 December 2026: "the map is very slow ... I want it to work immediately ... Especially the
 * cloud section. Like, it takes so long to load, it's crazy.") The weather's tiles as the map draws them (already redrawn
 * in the map's colours, [MapTileLooks]), kept on the phone so that a tile is fetched and redrawn once:
 *
 * - in memory, the latest [MEMORY_BYTES] of them (a step of Play, a layer shown again: at once);
 * - on the phone's storage, in the app's cache folder (Android may empty it when space runs short), for as long as the
 *   tile stays true ([ttlSeconds]): a picture seen at a given time never changes, a forecast run's hour lasts until the
 *   next run; at most [DISK_BYTES], the oldest dropped first.
 *
 * Tiles asked for before they are needed ([MapPrefetch]) land here, so that the map finds them when it asks. A tile asked
 * for twice at once is fetched once: the second waits for the first ([obtain]).
 *
 * A tile's key is its address with its box rounded to the centimetre ([key]): MapLibre and [MapPrefetch] write a box's
 * numbers each their own way.
 */
internal object TileStore {
    const val MEMORY_BYTES = 24L shl 20
    const val DISK_BYTES = 96L shl 20

    @Volatile private var dir: File? = null
    private val memory = object : LinkedHashMap<String, ByteArray>(256, 0.75f, true) {}
    private var memoryBytes = 0L
    private val running = HashMap<String, FutureTask<ByteArray?>>()

    /** Where the tiles are kept (once, before the first map). */
    fun init(context: Context) {
        if (dir != null) return
        synchronized(this) {
            if (dir != null) return
            val d = File(context.cacheDir, "map-tiles").apply { mkdirs() }
            dir = d
            Thread({ trim(d) }, "map-tiles-trim").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
        }
    }

    /** Forgets every tile (the test hook's cold start; the real weather switched off). */
    fun clear() {
        synchronized(memory) { memory.clear(); memoryBytes = 0 }
        dir?.listFiles()?.forEach { it.delete() }
    }

    /**
     * A tile's key: its address, the query's parameters in order, a box (`bbox`) rounded to the centimetre. Null for an
     * address that is not a tile kept here.
     */
    fun key(url: okhttp3.HttpUrl): String {
        val b = StringBuilder().append(url.host).append(url.encodedPath)
        for (name in url.queryParameterNames.sorted()) {
            val v = url.queryParameter(name).orEmpty()
            b.append('&').append(name.lowercase(Locale.ROOT)).append('=')
            if (name.equals("bbox", ignoreCase = true)) b.append(v.split(',').joinToString(",") { p -> p.trim().toDoubleOrNull()?.let { Math.round(it * 100).toString() } ?: p })
            else b.append(v)
        }
        return b.toString()
    }

    /**
     * How long a tile drawn as [look] stays true (seconds); 0: not kept. A picture seen is of a moment (its address holds
     * the time) and never changes; a world forecast tile's address holds its run and hour, replaced within hours.
     */
    fun ttlSeconds(look: MapTileLooks.Look?): Long = when {
        look == null -> 0
        look.world -> 3 * 3600L
        else -> 24 * 3600L
    }

    private fun file(key: String): File? = dir?.let { File(it, sha1(key)) }

    /** The tile kept for [key], if it is still true. */
    fun get(key: String): ByteArray? {
        synchronized(memory) { memory[key] }?.let { return it }
        val f = file(key) ?: return null
        // (A file's time is when it stops being true: [put].)
        if (!f.exists() || f.lastModified() < System.currentTimeMillis()) return null
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return null
        remember(key, bytes)
        return bytes
    }

    /** Whether the tile for [key] is kept and true, without reading it. */
    fun has(key: String): Boolean {
        if (synchronized(memory) { memory.containsKey(key) }) return true
        val f = file(key) ?: return false
        return f.exists() && f.lastModified() >= System.currentTimeMillis()
    }

    fun put(key: String, bytes: ByteArray, ttlSeconds: Long) {
        if (ttlSeconds <= 0) return
        remember(key, bytes)
        val f = file(key) ?: return
        runCatching {
            val tmp = File(f.path + ".part")
            tmp.writeBytes(bytes)
            tmp.setLastModified(System.currentTimeMillis() + ttlSeconds * 1000)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private fun remember(key: String, bytes: ByteArray) = synchronized(memory) {
        memory.put(key, bytes)?.let { memoryBytes -= it.size }
        memoryBytes += bytes.size
        val it = memory.entries.iterator()
        while (memoryBytes > MEMORY_BYTES && it.hasNext()) { memoryBytes -= it.next().value.size; it.remove() }
    }

    /**
     * The tile for [key]: kept, or made by [make] (which fetches and redraws it) and kept for [ttlSeconds]; a second
     * request for the same tile while it is being made waits for it rather than fetch it again. Null if [make] gave none.
     */
    fun obtain(key: String, ttlSeconds: Long, make: () -> ByteArray?): ByteArray? {
        get(key)?.let { return it }
        var mine = false
        val task = synchronized(running) {
            running[key] ?: FutureTask(Callable { make()?.also { put(key, it, ttlSeconds) } }).also { running[key] = it; mine = true }
        }
        try {
            if (mine) task.run()
            return task.get()
        } catch (e: ExecutionException) {
            throw (e.cause as? java.io.IOException) ?: java.io.IOException(e.cause)
        } finally {
            if (mine) synchronized(running) { running.remove(key) }
        }
    }

    /** Drops the tiles no longer true, then the oldest beyond [DISK_BYTES]. */
    private fun trim(d: File) {
        val now = System.currentTimeMillis()
        val files = d.listFiles()?.toMutableList() ?: return
        files.removeAll { f -> (f.lastModified() < now || f.name.endsWith(".part")).also { if (it) f.delete() } }
        var total = files.sumOf { it.length() }
        for (f in files.sortedBy { it.lastModified() }) { if (total <= DISK_BYTES) break; total -= f.length(); f.delete() }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
