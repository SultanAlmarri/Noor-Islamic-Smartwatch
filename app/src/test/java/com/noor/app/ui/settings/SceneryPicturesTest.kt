package com.noor.app.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.noor.app.sky.Biome
import com.noor.app.sky.SkyLevel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33) Settings → Home scenery shows its pictures decoded beforehand, off the main thread ([SceneryPictures]): every
 * picture of every level, drawn as the page draws it, is pixel for pixel the picture `painterResource` gave until 0.32.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SceneryPicturesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** The pixels of the node tagged [tag], from the window drawn into a bitmap (captureToImage waits for a redraw Robolectric does not give). */
    private fun px(tag: String): IntArray {
        rule.waitForIdle()
        val b = rule.onNode(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val root = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        val x = b.left.toInt(); val y = b.top.toInt(); val w = b.width.toInt(); val h = b.height.toInt()
        return IntArray(w * h).also { bmp.getPixels(it, 0, w, x, y, w, h) }
    }

    @Test fun thePicturesDecodedBeforehandAreTheSame() {
        SceneryPictures.trim()
        SceneryPictures.warm(rule.activity.resources, SkyLevel.entries)
        val ids = SkyLevel.entries.flatMap { l -> Biome.entries.map { sceneryImage(it, l) } }
        ids.forEach { assertNotNull(SceneryPictures.get(it)) }
        var shown by androidx.compose.runtime.mutableIntStateOf(ids.first())
        var warm by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            // One place on the screen for both, so that nothing but the painter differs.
            Image(if (warm) sceneryPainter(shown) else painterResource(shown), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(140.dp, 112.dp).testTag("picture"))
        }
        for (id in ids) {
            rule.runOnIdle { shown = id; warm = false }
            val old = px("picture")
            rule.runOnIdle { warm = true }
            assertArrayEquals("picture $id", old, px("picture"))
        }
    }
}
