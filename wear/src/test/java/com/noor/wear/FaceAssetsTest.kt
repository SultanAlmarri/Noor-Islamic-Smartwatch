package com.noor.wear

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.noor.prayer.WatchFaces
import com.noor.wear.facepush.FacePush
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (0.33) The faces the watch app carries, as built (tools/watchface/build_pushed_face.py): every face of the catalogue
 * opens, and the default face (Horizon in gold) is read from assets/default_watchface.apk, the one Wear OS installs by
 * itself, which the build no longer also keeps as faces/horizon_gold.apk (the same bytes twice, 117 KB).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FaceAssetsTest {
    @Test fun everyFaceOpensAndTheDefaultIsStoredOnce() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalogue = FacePush.Catalogue.of(context)
        assertEquals(WatchFaces.ids, catalogue.ids)
        assertEquals(catalogue.ids.size, catalogue.tokens.size)
        for (id in catalogue.ids) {
            val bytes = catalogue.open(id)?.use { it.readBytes() }
            assertNotNull("face $id", bytes)
            // An APK: a zip file.
            assertTrue("face $id", bytes!!.size > 1000 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
        }
        val default = WatchFaces.DEFAULT.id
        assertEquals("default_watchface.apk", FacePush.Catalogue.assetPath(default))
        assertEquals("faces/dial_rose.apk", FacePush.Catalogue.assetPath("dial_rose"))
        assertTrue("faces/$default.apk is not carried twice", "$default.apk" !in context.assets.list("faces").orEmpty())
    }
}
