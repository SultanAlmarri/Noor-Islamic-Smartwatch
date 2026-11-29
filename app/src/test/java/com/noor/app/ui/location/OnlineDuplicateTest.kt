package com.noor.app.ui.location

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.WorldPlaces
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.32 bug hunt) An online result is the same place as an offline one by either of its names: with Minhad in Arabic the
 * phone's geocoder names places in Arabic, which never equalled the offline list's English name, so the same city was
 * listed twice in Arabic searches.
 */
class OnlineDuplicateTest {
    private val dubai = WorldPlaces.Place(1, "Dubai", "دبي", GeoPoint(25.0772, 55.3093), "AE", "03", "Dubai", "دبي", 3_000_000,
        "Asia/Dubai", neighbourhood = false)

    @Test fun anOnlineResultMatchesByItsEnglishOrArabicName() {
        assertTrue(LocationViewModel.sameName(dubai, "Dubai"))
        assertTrue(LocationViewModel.sameName(dubai, "dubai "))
        assertTrue(LocationViewModel.sameName(dubai, "دبي"))
        assertTrue("alef maqsura and diacritics folded as the search folds them", LocationViewModel.sameName(dubai, "دُبى"))
        assertFalse(LocationViewModel.sameName(dubai, "الشارقة"))
        assertFalse(LocationViewModel.sameName(dubai, "Sharjah"))
    }
}
