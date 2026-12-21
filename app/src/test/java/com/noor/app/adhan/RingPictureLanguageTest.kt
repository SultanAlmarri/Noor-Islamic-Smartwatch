package com.noor.app.adhan

import android.view.View
import com.noor.app.data.AppSettings
import com.noor.app.data.Language
import com.noor.app.data.SkyGraphics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * (21 December 2026) A ring's picture is drawn a few minutes ahead, from an alarm, with none of Minhad's windows open; the
 * ringing window uses it only if it was drawn in the window's own language and direction. One release video rang in
 * Arabic over a picture keyed FAJR|en, left to right: the key took AppCompat's list of the app's languages, which is
 * empty there, and fell back to the phone's. Here the phone is in English and Minhad in Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xhdpi")
class RingPictureLanguageTest {

    @Test fun thePictureIsDrawnInTheRingWindowsLanguageAndRedrawnWhenItChanges() {
        val en = Locale.forLanguageTag("en-US"); val ar = Locale.forLanguageTag("ar")
        // Minhad's own language as Android keeps it comes first, then the one chosen in Minhad, then the phone's.
        assertEquals(ar, RingPicture.language(ar, Language.ENGLISH, en))
        assertEquals(ar, RingPicture.language(null, Language.ARABIC, en))
        assertEquals(en, RingPicture.language(null, Language.SYSTEM, en))

        // From the app itself (as the alarm that draws the picture has it), Minhad set to Arabic, the phone in English.
        val app = RuntimeEnvironment.getApplication()
        assertEquals("the phone is in English here", "en", app.resources.configuration.locales[0].language)
        val ctx = RingPicture.ringContext(app, Language.ARABIC)
        assertEquals("the picture's key is the Arabic window's", "FAJR|ar|${app.resources.configuration.fontScale}", RingPicture.key("FAJR", ctx))
        assertEquals("and it is laid out right to left", View.LAYOUT_DIRECTION_RTL, ctx.resources.configuration.layoutDirection)
        val same = RingPicture.ringContext(app, Language.ENGLISH)
        assertEquals("FAJR|en|${app.resources.configuration.fontScale}", RingPicture.key("FAJR", same))
        assertEquals(View.LAYOUT_DIRECTION_LTR, same.resources.configuration.layoutDirection)

        // The picture is drawn again when its language, its graphics or the real weather switch change; not for the rest.
        val s = AppSettings()
        assertEquals(RingPicture.drawnFrom(s), RingPicture.drawnFrom(s.copy(onboardingDone = !s.onboardingDone)))
        assertNotEquals(RingPicture.drawnFrom(s), RingPicture.drawnFrom(s.copy(language = Language.ARABIC)))
        assertNotEquals(RingPicture.drawnFrom(s), RingPicture.drawnFrom(s.copy(skyGraphics = SkyGraphics.entries.first { it != s.skyGraphics })))
        assertNotEquals(RingPicture.drawnFrom(s), RingPicture.drawnFrom(s.copy(realWeather = !s.realWeather)))
    }
}
