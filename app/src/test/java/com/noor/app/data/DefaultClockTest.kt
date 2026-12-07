package com.noor.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** 0.34: until the user chooses, the clock follows the language in effect; English and Arabic keep 0.33's 12-hour clock. */
class DefaultClockTest {
    private fun clock(language: Language, device: Locale = Locale.US) = SettingsRepository.defaultClock(language, device)

    @Test
    fun theClockFollowsTheLanguageUntilChosen() {
        assertEquals(TimeFormat.H12, clock(Language.ENGLISH))
        assertEquals(TimeFormat.H12, clock(Language.ARABIC))
        assertEquals(TimeFormat.H12, clock(Language.SYSTEM, Locale.US))
        assertEquals(TimeFormat.H12, clock(Language.SYSTEM, Locale("ar", "AE")))
        // A phone in a language the app does not have reads as English, as in 0.33.
        assertEquals(TimeFormat.H12, clock(Language.SYSTEM, Locale("fa", "IR")))
        for (l in listOf(Language.GERMAN, Language.FRENCH, Language.SPANISH, Language.RUSSIAN, Language.TURKISH, Language.INDONESIAN))
            assertEquals(l.name, TimeFormat.H24, clock(l))
        for (l in listOf(Language.MALAY, Language.URDU, Language.BENGALI)) assertEquals(l.name, TimeFormat.H12, clock(l))
        assertEquals(TimeFormat.H24, clock(Language.SYSTEM, Locale.GERMANY))
        // Indonesian phones report "in" (older Android) or "id".
        assertEquals(TimeFormat.H24, clock(Language.SYSTEM, Locale("id", "ID")))
        assertEquals(TimeFormat.H24, clock(Language.SYSTEM, Locale("in", "ID")))
        // Chosen English on a German phone: English's clock.
        assertEquals(TimeFormat.H12, clock(Language.ENGLISH, Locale.GERMANY))
    }
}
