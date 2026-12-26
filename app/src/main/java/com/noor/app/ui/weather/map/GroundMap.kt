package com.noor.app.ui.weather.map

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * (26 December 2026) The map under the weather (its coasts, borders and names) comes from a service of its own, and the weather may come
 * while that one does not: the colours then lay over a bare dark ground, and nothing said why.
 */
internal object GroundMap {
    /** The pieces that carry coasts, borders and names, and their list. (The relief's pictures and the letters come from the same host.) */
    fun isIts(url: HttpUrl) = url.host == "tiles.openfreemap.org" && url.encodedPath.startsWith("/planet")
    /** Whether its last answer was a failure. */
    private val lost = MutableStateFlow(false)
    /** Its pieces MapLibre has drawn so far, from the network or the phone. */
    private val here = MutableStateFlow<Set<MapPrefetch.Tile>>(emptySet())
    /** A map begins, with nothing drawn yet: what an earlier one, or the weather page's small picture, could not have is no word on this one. */
    fun begins() { here.value = emptySet(); lost.value = false }
    fun drawn(t: MapPrefetch.Tile) { here.update { it + t } }

    /** Whether nothing of it lies over the middle of the view [v] because it could not be had. (A failure elsewhere is no word on what is seen here.) */
    fun bare(v: View): Flow<Boolean> = combine(lost, here) { l, h -> l && !MapPrefetch.covers(h, v) }.distinctUntilChanged()

    /** Asks for something of it, and remembers how that went. */
    fun ask(chain: Interceptor.Chain): Response {
        if (java.io.File("/data/data/com.noor.smartwatch/cache/noground").exists()) { lost.value = true; throw java.net.SocketException("switched off for a look on the emulator") }
        val r = try { chain.proceed(chain.request()) } catch (e: IOException) {
            // (A piece no longer wanted, the map having moved on, is no failure.)
            if (!chain.call().isCanceled()) lost.value = true
            throw e
        }
        when {
            r.isSuccessful || r.code == 304 -> lost.value = false   // (304: the one the phone holds is still good.)
            r.code != 404 -> lost.value = true                      // (404: nothing is drawn at that place.)
        }
        return r
    }

    /** How long it must be missing before the map says so: one lost piece is asked for again within moments. */
    const val SAID_AFTER_MS = 3_000L
}
