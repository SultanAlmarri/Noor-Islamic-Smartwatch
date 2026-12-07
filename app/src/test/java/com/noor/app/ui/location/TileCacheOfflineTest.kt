package com.noor.app.ui.location

import android.graphics.Bitmap
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayOutputStream

/**
 * (0.33, offline) The satellite map without a network. A tile kept on the phone from more than 30 days ago is shown
 * rather than nothing (the note "the map needs a connection" stays); the tiles that cannot be had do not redraw the map
 * again and again (until 0.32 each failure redrew it, several times a second for as long as it was open); and when the
 * network comes back, the tiles still wanted arrive without the map having to be touched. The network is a stand-in
 * ([TileCache.fetcher]): nothing is fetched from Esri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TileCacheOfflineTest {
    private val template = MapLayer.STREETS.urls.single()
    private fun url(z: Int, x: Int, y: Int) = template.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")

    private fun png(): ByteArray {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** Lets the workers and the main thread run for [ms]. */
    private fun run(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Snapshot.sendApplyNotifications(); Thread.sleep(20) }
    }

    private fun until(ms: Long, what: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (what()) return true; run(20) }
        return what()
    }

    @Test fun theMapOffline() {
        TileCache.networkAllowed = true
        TileCache.paused = false
        var online = false
        val calls = java.util.concurrent.atomic.AtomicInteger()
        TileCache.fetcher = { calls.incrementAndGet(); if (online) png() else throw java.net.UnknownHostException("offline") }
        try {
            val cache = TileCache.get(RuntimeEnvironment.getApplication())
            cache.release()
            val old = url(5, 21, 13); val missing = url(5, 22, 13)
            // A tile kept 40 days ago; none for its neighbour.
            cache.fileFor(old).apply { parentFile!!.mkdirs(); writeBytes(png()); setLastModified(System.currentTimeMillis() - 40L * 86_400_000) }
            cache.fileFor(missing).delete()
            cache.shown(true)

            cache.beginFrame(); cache.want(old, 0f); cache.want(missing, 1f); cache.endFrame()
            assertTrue("the old tile was not shown offline", until(5_000) { cache.get(old) != null })
            assertNull(cache.get(missing))
            run(300)
            assertTrue("offline, but the map does not say so", cache.offline)

            // No redraw for the tiles that failed: the version stays put while the workers keep failing.
            val v = cache.version
            run(1_500)
            assertEquals("the map was redrawn for tiles that did not come", v, cache.version)

            // The network is back: the tile still wanted comes by itself (no new frame), and the note goes.
            online = true
            assertTrue("the wanted tile never came once online", until(8_000) { cache.get(missing) != null })
            run(200)
            assertTrue(cache.version > v)
            assertTrue(!cache.offline)
            assertNotNull(cache.get(old))

            // (0.35 bug hunt) Online, a tile the server does not have (the open sea, past the zoom range: a 404) is not
            // "offline": the note flickered over the sea while the phone was online.
            val sea = url(5, 23, 13); cache.fileFor(sea).delete()
            val seaAsked = java.util.concurrent.atomic.AtomicBoolean(false)
            val network = TileCache.fetcher
            TileCache.fetcher = { u -> if (u == sea) { seaAsked.set(true); null } else network!!(u) }
            cache.beginFrame(); cache.want(sea, 0f); cache.endFrame()
            assertTrue("the sea's tile was never asked for", until(3_000) { seaAsked.get() })
            run(300)
            assertNull(cache.get(sea))
            assertTrue("a tile the server does not have made the map say it is offline", !cache.offline)
            TileCache.fetcher = network

            // With no map on screen, nothing more is tried.
            cache.shown(false)
            cache.release()
            online = false
            val before = calls.get()
            run(5_000)
            assertEquals("tiles were fetched with no map on screen", before, calls.get())
        } finally {
            TileCache.fetcher = null
            TileCache.networkAllowed = false
        }
    }
}
