package com.noor.wear

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.noor.prayer.WatchFaces
import com.noor.wear.facepush.FacePush
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

/**
 * 0.33: the faces the watch app carries. Every face of the catalogue opens from the app's assets (the default one from
 * `default_watchface.apk`, the face Wear OS adds by itself), and no face is carried twice (0.32 carried Horizon in gold
 * twice, the same 123 393 bytes in `faces/` and as the default).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Wear033AssetsTest {
    @Test fun everyFaceOpensAndNoneIsCarriedTwice() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val catalogue = FacePush.Catalogue.of(context)
        assertEquals(WatchFaces.ids, catalogue.ids)
        assertEquals(catalogue.ids.size, catalogue.tokens.size)
        val digests = HashMap<String, String>()
        for (id in catalogue.ids) {
            val bytes = catalogue.open(id)?.use { it.readBytes() }
            assertTrue("$id does not open", bytes != null && bytes.size > 10_000)
            // An APK: a zip.
            assertTrue(id, bytes!![0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
            val d = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            assertTrue("$id is the same file as ${digests[d]}", digests.put(d, id) == null)
        }
        val all = (context.assets.list("faces").orEmpty().map { "faces/$it" } + "default_watchface.apk")
        for (a in all) {
            val d = MessageDigest.getInstance("SHA-256").digest(context.assets.open(a).use { it.readBytes() }).joinToString("") { "%02x".format(it) }
            assertTrue("$a is not a face of the catalogue", d in digests)
        }
        assertEquals("every asset is one face, once", catalogue.ids.size, all.size)
    }
}
