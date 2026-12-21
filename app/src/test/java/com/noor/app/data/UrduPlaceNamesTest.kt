package com.noor.app.data

import com.noor.prayer.GeoPoint
import com.noor.prayer.Places
import com.noor.prayer.geo.WorldPlaces
import com.noor.prayer.text.Langs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (21 December 2026, seen on the emulator) Urdu showed the Arabic «دبي» for Dubai, not the Urdu «دبئی»: the bundled
 * places had English and Arabic names only, and Urdu took the Arabic one. Every bundled place now has its Urdu name
 * (Urdu Wikipedia's), and the place is named in Urdu however it was found: chosen from the bundled list, found by GPS
 * (the geocoder naming it "Dubai"), or picked from the worldwide list. Arabic and English are unchanged.
 */
class UrduPlaceNamesTest {

    private val latin = Regex("[A-Za-z]")
    private val dubai = GeoPoint(25.2048, 55.2708, 5.0)

    @Test
    fun placesAreNamedInUrduWhereverTheyComeFrom() {
        // Every bundled place: an Urdu name, in Urdu's script, with no Arabic-only Dubai spelling in it.
        for (c in Places.ALL) {
            val ur = c.names["ur"]
            assertTrue("${c.id} has no Urdu name", !ur.isNullOrBlank())
            assertFalse("${c.id}: Latin in «$ur»", latin.containsMatchIn(ur!!))
            assertFalse("${c.id}: the Arabic «دبي» in «$ur»", ur.contains("دبي"))
        }
        assertEquals("دبئی", Places.byId("dxb")!!.names["ur"])
        assertEquals("ابوظہبی", Places.byId("auh")!!.names["ur"])
        assertEquals("شارجہ", Places.byId("shj")!!.names["ur"])

        // Chosen from the bundled list.
        val manual = PrayerProvider.place(AppSettings(locationMode = LocationMode.MANUAL, manualCityId = "dxb"))!!
        assertEquals("دبئی", manual.name(Langs.UR))
        assertEquals("دبي", manual.name(Langs.AR))
        assertEquals("Dubai", manual.name(Langs.EN))
        assertEquals("دبئی", manual.allNames["ur"])

        // Found by GPS: the geocoder's English and Arabic names, none in Urdu.
        val gps = KnownLocation(dubai, "Asia/Dubai", "Dubai", "AE", "AE-DU", 0L, placeNameAr = "دبي")
        val auto = PrayerProvider.place(AppSettings(lastLocation = gps))!!
        assertEquals("دبئی", auto.name(Langs.UR))
        assertEquals("دبي", auto.name(Langs.AR))
        // A place of its own (a district the list does not have) keeps its own name: no city's name in its place.
        val barsha = PrayerProvider.place(AppSettings(lastLocation = gps.copy(placeName = "Al Barsha", placeNameAr = "البرشاء")))!!
        assertEquals("البرشاء", barsha.name(Langs.UR))
        // The place's own Urdu name, where a source had one, wins.
        val own = PrayerProvider.place(AppSettings(lastLocation = gps.copy(names = mapOf("ur" to PlaceName("دبئی شہر")))))!!
        assertEquals("دبئی شہر", own.name(Langs.UR))

        // Picked from the worldwide list (it has English and Arabic names only), and kept as the manual place.
        val listed = WorldPlaces.Place(0, "Dubai", "دبي", dubai, "AE", "03", "Dubai", "دبي", 3_000_000, "Asia/Dubai", false)
        assertEquals("دبئی", listed.nameIn(Langs.UR))
        assertEquals("دبي", listed.nameIn(Langs.AR))
        val picked = PrayerProvider.place(AppSettings(locationMode = LocationMode.MANUAL, manualPlace = gps))!!
        assertEquals("دبئی", picked.name(Langs.UR))

        // An authority's Arabic name, as Urdu shows it (Settings, the timetable): its places in Urdu, no Latin.
        val iacad = com.noor.prayer.authority.Authorities.forPlace("AE", "AE-DU")
        val urdu = Places.placeWordsIn(iacad.nameAr, Langs.UR)
        assertTrue(urdu, urdu.contains("دبئی") && !urdu.contains("دبي") && !latin.containsMatchIn(urdu))
        assertEquals("کویت — وزارة الأوقاف", Places.placeWordsIn("الكويت — وزارة الأوقاف", Langs.UR))
        assertEquals("دبيات", Places.placeWordsIn("دبيات", Langs.UR)) // a word that only begins like a place
    }
}
