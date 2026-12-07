package com.noor.app.sky

import androidx.compose.ui.unit.dp
import com.noor.app.ui.today.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.32) The real sky's land is never stretched at the foot of the screen (the owner, 29 November 2026: "There's a weird
 * thing on the very bottom of the screen on the home screen: it seems to be vertically stretching the scenery. Just on
 * the very bottom. Very subtle.").
 *
 * Each scenery's land is rendered once (tools/scenery) into a frame 1080 px wide whose horizon is row 1056 and whose
 * foot is row 2640: 1.47 widths of land under the horizon. The renderer draws it at the screen's width, the horizon where
 * the home screen puts it (common.glsl, `landUv`), and the land is seen down to the foot of the screen, through the glass
 * under the day's times. On a screen taller for its width than that (a foldable's cover screen, a phone in split screen,
 * a short sky over a long page) the screen's last rows fell past the picture's last row, and until 0.31 that row was read
 * for all of them (scene.frag: `min(luv.y, 0.9995)`): the land's last row drawn down to the foot of the screen. Since 0.32
 * the rows past it are read back up from it, mirrored (more of the same ground); and the soft copy the glass is made of
 * is read mirrored past its edges too (RealSkyEngine: its blur reached some 40 px past the edge, and clamped there it
 * drew the last rows out downwards).
 */
class LandFrameTest {
    private val sky2 = listOf(File("src/main/assets/sky2"), File("app/src/main/assets/sky2")).first { it.isDirectory }
    private fun num(text: String, key: String) = Regex("\"$key\"\\s*:\\s*([-0-9.eE]+)").find(text)!!.groupValues[1].toDouble()

    /** Each land picture reaches the foot of its rendered frame: nothing is stretched within the frame. */
    @Test fun everyLandPictureReachesTheFootOfItsFrame() {
        val ids = File(sky2, "land").listFiles()!!.filter { File(it, "land.json").isFile }.map { it.name }.sorted()
        assertTrue(ids.size >= 6)
        for (id in ids) {
            val t = File(sky2, "land/$id/land.json").readText()
            assertEquals("$id: width", 1080.0, num(t, "width"), 0.0)
            assertEquals("$id: horizon", 1056.0, num(t, "horizon"), 0.0)
            assertEquals("$id: the picture ends at the frame's foot", num(t, "frameHeight"), num(t, "top") + num(t, "height"), 0.5)
        }
    }

    /** How far under the horizon (in screen widths) the frame reaches, and the screens that go further. */
    @Test fun screensTallerThanTheFrameReadTheLandMirroredNotStretched() {
        val reach = (2640.0 - 1056.0) / 1080.0
        // Screens (dp: width, height of the page, status bar, the space under the times): phones, a foldable's cover
        // screen, a phone in split screen.
        val screens = listOf(
            "411 x 914 phone" to doubleArrayOf(411.0, 914.0, 24.0, 96.0),
            "384 x 832 phone" to doubleArrayOf(384.0, 832.0, 24.0, 96.0),
            "344 x 882 cover screen" to doubleArrayOf(344.0, 882.0, 24.0, 96.0),
            "411 x 500 split screen" to doubleArrayOf(411.0, 500.0, 0.0, 96.0),
        )
        val past = screens.filter { (_, s) ->
            val hero = HomeLayout.of(s[1].dp, s[2].dp, s[3].dp, 1f, s[0].dp).heroHeight.value.toDouble()
            val inner = hero - s[2]
            val landDepth = when { inner < 230 -> 50.0; inner >= 300 -> 82.0; else -> 58.0 }
            (s[1] - (hero - landDepth)) / s[0] > reach
        }.map { it.first }
        println("Screens whose foot lies past the land's frame: $past")
        // The shader reads such rows mirrored back up from the picture's last row: never one row drawn down.
        val src = File(sky2, "scene.frag").readText()
        assertTrue("scene.frag mirrors the rows past the picture's last", src.contains("if (luv.y > 1.0) luv.y = max(2.0 - luv.y, 0.0005);"))
        val main = src.substring(src.indexOf("void main()"))
        assertTrue("the mirror is applied where the land is first looked up",
            main.indexOf("if (luv.y > 1.0) luv.y = max(2.0 - luv.y, 0.0005);") in 0 until main.indexOf("landAt(luv, rd, hazeCol, t)"))
        // And the glass's soft copies are read mirrored past their edges.
        val engine = listOf(File("src/main/java/com/noor/app/sky/RealSkyEngine.kt"), File("app/src/main/java/com/noor/app/sky/RealSkyEngine.kt")).first { it.isFile }.readText()
        for (b in listOf("b4", "b8a", "b8b")) assertTrue("$b mirrored", Regex("$b = hdr\\([^\\n]*GL_MIRRORED_REPEAT").containsMatchIn(engine))
    }

    /**
     * (0.35) The water's mirror image of the land reaches the screen's sides (the owner, 7 December 2026: "weird
     * artifacts on the edge of my screen ... lines coming in and out ... on the right and left edge"). A ripple near a
     * side turns the mirrored ray a few pixels past the land picture's edge; until 0.34 such a ray found no land, and the
     * bright sky stood in the water in ragged lines along both sides, moving with the ripples. Now the land is read at
     * the picture's edge there; only a ray above the land (into the sky) finds none.
     */
    @Test fun theWaterMirrorsTheLandRightUpToTheScreensSides() {
        val src = File(sky2, "scene.frag").readText()
        val at = src.indexOf("uvi = landUv(viewPoint(dd).xy);")
        assertTrue("the mirrored ray's place on the land picture", at >= 0)
        val loop = src.substring(at, src.indexOf("if (!on) break;", at))
        assertTrue("its x is held on the picture", loop.contains("uvi.x = clamp(uvi.x, 0.0005, 0.9995);"))
        assertTrue("only its height decides whether it meets land", loop.contains("on = uvi.y > 0.0 && uvi.y < 1.0;"))
        assertTrue("no ray is turned away for its x", !Regex("on = [^;]*uvi\\.x").containsMatchIn(loop))
    }
}
