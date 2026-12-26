package com.noor.app.ui.weather.map

import com.noor.app.ui.weather.map.MapPrefetch.Tile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.net.UnknownHostException

/**
 * (26 December 2026) The weather came and the map under it did not: the colours lay over a bare dark ground, without a coast or a name, and the map said
 * nothing. It says so while nothing of the ground lies where one looks. Through the map's own HTTP client, with made-up answers. Plain JUnit.
 */
class GroundMapTest {
    private val gulf = View(17.0, 49.0, 33.0, 62.0); private val australia = View(-38.0, 128.0, -21.0, 142.0)
    /** What the services answer: a code, or 0 for no answer at all. */
    private var ground = 200; private var weather = 200
    private val client = OkHttpClient.Builder()
        .addInterceptor(MapTileLooks::class.java.declaredClasses.first { it.simpleName == "Redraw" }.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null) as Interceptor)
        .addInterceptor { chain ->
            val code = if (chain.request().url.host == "tiles.openfreemap.org") ground else weather
            if (code == 0) throw UnknownHostException(chain.request().url.host)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("made up").body("x".toResponseBody()).build()
        }.build()
    private fun ask(url: String) { runCatching { client.newCall(Request.Builder().url(url).build()).execute().close() } }
    private fun askGround() = ask("https://tiles.openfreemap.org/planet/20261220_001001_pt/5/20/13.pbf")
    private fun bare(v: View = gulf) = runBlocking { GroundMap.bare(v).first() }

    @Before fun begin() = GroundMap.begins()
    @After fun clean() = GroundMap.begins()

    @Test fun aGroundThatDoesNotComeIsSaid() {
        assertEquals("nothing asked yet", false, bare())
        ground = 0; askGround(); assertEquals("no answer", true, bare())
        ground = 200; askGround(); assertEquals("it came", false, bare())
        for (code in listOf(403, 429, 500, 503)) { ground = code; askGround(); assertEquals("answer $code", true, bare()); ground = 200; askGround() }
    }
    /** The relief's pictures come from the same service, and carry neither: one of them came, and the map fell silent over a sea without a coast. */
    @Test fun aPictureOfTheReliefBringsNoCoast() {
        ground = 0; askGround(); ground = 200; ask("https://tiles.openfreemap.org/natural_earth/ne2sr/5/20/13.png"); assertEquals("still without a coast", true, bare())
        askGround(); assertEquals(false, bare()); ground = 0; ask("https://tiles.openfreemap.org/natural_earth/ne2sr/5/21/13.png"); assertEquals("the coasts are there", false, bare())
    }
    /** 304: the piece on the phone is still good. 404: there is no piece at that place. */
    @Test fun theseAreNoFailures() { for (code in listOf(304, 404)) { ground = code; askGround(); assertEquals("answer $code", false, bare()) } }
    @Test fun theWeathersOwnTroubleIsNotTheGrounds() { weather = 0; ask("https://tiles.example.org/5/20/13.png"); assertEquals(false, bare()) }
    /** Where some of it lies there is something to see, a blurred piece of a zoom out too. */
    @Test fun onlyWhereNothingOfItLies() {
        GroundMap.drawn(Tile(5, 20, 13)); ground = 0; askGround()
        assertEquals("the Gulf, drawn", false, bare(gulf)); assertEquals("Australia, not", true, bare(australia))
        GroundMap.drawn(Tile(1, 1, 1)); assertEquals("Australia, blurred", false, bare(australia))
    }
    @Test fun aNewMapBeginsWithoutTheOldOnesTrouble() { ground = 0; askGround(); assertEquals(true, bare()); GroundMap.begins(); assertEquals(false, bare()) }
}
