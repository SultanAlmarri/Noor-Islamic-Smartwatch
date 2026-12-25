package com.noor.prayer.geo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (25 December 2026, found on the emulator) "mecca" found nothing in the place search without a connection: the offline
 * list spells each city one way ("Makkah"). The other usual spellings, in English and in Arabic, find the same place now,
 * on the phone ([WorldPlaces.search]) and on the watch ([Gazetteer.search]); its name is shown as before.
 */
class PlaceSpellingsTest {
    private val gaz = java.util.zip.GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
        .useLines { Gazetteer.parse(it.toList().asSequence()) }
    private val world = WorldPlaces.of(gaz.places)

    /** What is typed finds [name] of [cc] among the first three, on the phone and on the watch. Returns what does not. */
    private fun missing(cc: String, name: String, typed: List<String>): List<String> = typed.filter { t ->
        world.search(t, 60).take(3).none { it.countryCode == cc && it.name == name } || gaz.search(t, 12).take(3).none { it.countryCode == cc && it.name == name }
    }.map { "$it -> $name/$cc (phone: ${world.search(it, 2).map { p -> p.name }}, watch: ${gaz.search(it, 2).map { p -> p.name }})" }

    private fun all(vararg rows: Triple<String, String, String>) {
        val m = rows.flatMap { (cc, name, typed) -> missing(cc, name, typed.split(',')) }
        assertTrue(m.isEmpty(), "${m.size} not found:\n" + m.joinToString("\n"))
    }

    @Test fun theHolyCities() = all(
        Triple("SA", "Makkah", "Makkah,mecca,Mecca,mecc,MECCA,Mekka,Makkah al-Mukarramah,مكة,مكه,مكة المكرمة"),
        Triple("SA", "Madinah", "Madinah,Medina,medin,Al Madinah,Al-Madinah,Madinah al-Munawwarah,المدينة,المدينة المنورة,المدينه المنوره"),
        Triple("IL", "Jerusalem", "Jerusalem,Al Quds,Al-Quds,al quds,Quds,القدس,القدس الشريف"),
        Triple("PS", "East Jerusalem", "Al Quds,Al-Quds,Quds,القدس"),
        Triple("PS", "Hebron", "Hebron,Al Khalil,Al-Khalil,الخليل"),
    )

    @Test fun theArabWorld() = all(
        Triple("SA", "Jeddah", "Jeddah,Jedda,Jidda,Jiddah,جدة,جده"), Triple("SA", "Riyadh", "Riyad,Ar Riyadh,Al Riyadh,الرياض"),
        Triple("SA", "Al Hufūf", "Hofuf,Al-Hofuf,Al Ahsa,Al-Ahsa,الأحساء,الاحساء"), Triple("SA", "Khobar", "Al Khobar,Al-Khobar"),
        Triple("SA", "Al Jubayl", "Jubail,Al-Jubail"), Triple("SA", "Jizan", "Jazan,جيزان"), Triple("SA", "Hafar Al-Batin", "Hafr Al-Batin,حفر الباطن"),
        Triple("AE", "Abu Dhabi", "Abudhabi,أبو ظبي,ابو ظبي,أبوظبي"), Triple("AE", "Khawr Fakkān", "Khor Fakkan,Khorfakkan,خورفكان,خور فكان"),
        Triple("AE", "Kalbā", "Kalba,كلباء"), Triple("AE", "Fujairah", "Al Fujairah,Fujairah,الفجيرة"),
        Triple("QA", "Ar Rayyān", "Al Rayyan"), Triple("BH", "Al Muharraq", "Muharraq,المحرق"), Triple("BH", "Manama", "Al Manamah,المنامة"),
        Triple("YE", "Al Ḩudaydah", "Hodeidah,Al Hudaydah,الحديدة"), Triple("YE", "Mukalla", "Al Mukalla"), Triple("YE", "Sa'dah", "Saada,Sa'ada,Sadah"),
        Triple("IQ", "Basrah", "Basra,Al-Basrah,البصرة"), Triple("IQ", "Najaf", "An Najaf,Al Najaf,النجف"), Triple("IQ", "Karbala", "Kerbala,كربلاء"),
        Triple("IQ", "Erbil", "Arbil,Irbil,أربيل"), Triple("IQ", "Dihok", "Duhok,Dohuk"), Triple("IQ", "Zaxo", "Zakho"),
        Triple("SY", "Damascus", "Dimashq,دمشق"), Triple("SY", "Latakia", "Lattakia,اللاذقية"), Triple("SY", "Deir ez-Zor", "Deir ez Zor,Deir Ezzor,دير الزور"),
        Triple("SY", "Dar‘ā", "Daraa,Deraa"), Triple("JO", "Zarqa", "Az Zarqa,الزرقاء"), Triple("LB", "Sidon", "Saida,صيدا"), Triple("LB", "Tyre", "Sour,صور"),
        Triple("PS", "Gaza", "Gaza City,Ghazzah,غزة,مدينة غزة"), Triple("PS", "Khān Yūnis", "Khan Younis,Khan Yunis,خان يونس,خانيونس"),
        Triple("PS", "Jabālyā", "Jabalia"), Triple("PS", "Dayr al Balaḩ", "Deir al-Balah,Deir al Balah"), Triple("PS", "Ţūlkarm", "Tulkarem,Tulkarm"),
        Triple("PS", "Janīn", "Jenin,جنين"),
        Triple("EG", "Cairo", "Al Qahirah,القاهرة"), Triple("EG", "Suez", "السويس"), Triple("EG", "Port Said", "بور سعيد,بورسعيد"),
        Triple("EG", "Al Mansurah", "Mansoura,El Mansoura,المنصورة"), Triple("EG", "Al Fayyum", "Fayoum,Faiyum,الفيوم"), Triple("EG", "Assiut", "Asyut,أسيوط"),
        Triple("EG", "Banī Suwayf", "Beni Suef,بني سويف"), Triple("DZ", "Algiers", "Alger,الجزائر العاصمة"),
        Triple("MA", "Marrakesh", "Marrakech,marrakec,مراكش"), Triple("MA", "Fes", "Fez,فاس"), Triple("MA", "Tangier", "Tanger,طنجة"), Triple("MA", "Rabat", "الرباط"),
        Triple("MA", "Agadir", "أغادير,اغادير"), Triple("SD", "Khartoum", "الخرطوم"), Triple("SD", "Port Sudan", "بور سودان"), Triple("SD", "El Obeid", "الأبيض"),
        Triple("SO", "Hargeysa", "Hargeisa"),
    )

    @Test fun theRestOfTheWorld() = all(
        Triple("IR", "Isfahan", "Esfahan,أصفهان"), Triple("IR", "Tehran", "Teheran"), Triple("IR", "Mashhad", "Mashad,Meshed"), Triple("IR", "Ahvaz", "Ahwaz,الأهواز"),
        Triple("AF", "Kabul", "كابول"), Triple("AF", "Mazār-e Sharīf", "Mazar-i-Sharif,Mazar i Sharif"), Triple("PK", "Peshawar", "بشاور"),
        Triple("TR", "Istanbul", "استانبول,إسطنبول"), Triple("TR", "Gaziantep", "غازي عنتاب"),
        Triple("IN", "Mumbai", "Bombay,بومباي"), Triple("IN", "Kolkata", "Calcutta"), Triple("IN", "Chennai", "Madras"), Triple("IN", "Bengaluru", "Bangalore"),
        Triple("IN", "Prayagraj", "Allahabad"), Triple("IN", "Hyderabad", "حيدر أباد"), Triple("BD", "Dhaka", "Dacca,داكا"), Triple("BD", "Chattogram", "Chittagong"),
        Triple("ID", "Jakarta", "جاكرتا"), Triple("ID", "Yogyakarta", "Jogjakarta"), Triple("MY", "Kuala Lumpur", "كوالا لمبور"),
        Triple("MY", "George Town", "Penang"), Triple("KZ", "Astana", "Nur-Sultan,أستانا"), Triple("UZ", "Samarkand", "Samarqand"), Triple("UZ", "Andijon", "Andijan"),
        Triple("XK", "Pristina", "Prishtina"), Triple("RU", "Saint Petersburg", "St Petersburg,St. Petersburg,سان بطرسبرغ"), Triple("RU", "Moscow", "Moskva"),
        Triple("UA", "Kyiv", "Kiev"), Triple("UA", "Odesa", "Odessa"), Triple("US", "New York City", "NYC,New York"), Triple("US", "Washington", "Washington DC,Washington D.C."),
        Triple("DE", "Köln", "Cologne,Koln,كولونيا"), Triple("DE", "Munich", "München,Munchen,ميونيخ"), Triple("NL", "The Hague", "Den Haag"), Triple("AT", "Vienna", "Wien"),
        Triple("CH", "Geneva", "Genève"), Triple("BE", "Brussels", "Bruxelles"), Triple("IT", "Rome", "Roma"), Triple("CN", "Beijing", "Peking"),
        Triple("MM", "Yangon", "Rangoon"), Triple("VN", "Ho Chi Minh City", "Saigon"),
    )

    /** A hyphen is a space and an apostrophe is nothing, in what is typed and in the list's names. */
    @Test fun hyphensAndApostrophes() = all(
        Triple("AE", "Al Ain City", "Al-Ain,Al Ain"), Triple("AE", "Ras Al Khaimah", "Ras al-Khaimah,Ras-al-Khaimah,Ras Al Khaimah"),
        Triple("AE", "Umm Al Quwain City", "Umm al-Quwain,Umm Al Quwain"), Triple("SA", "Ta’if", "Taif,Ta'if,Ta’if"), Triple("SA", "Ha'il", "Hail,Ha'il"),
        Triple("YE", "Sanaa", "Sana'a,Sana’a,Sanaa"), Triple("EG", "Sharm el-Sheikh", "Sharm el Sheikh,Sharm el-Sheikh"),
        Triple("CN", "Xi’an", "Xi'an,Xian"), Triple("TD", "N'Djamena", "Ndjamena,N'Djamena"),
    )

    /** Every line of the list names one place of the gazetteer, once, and each of its spellings finds that place. */
    @Test fun everySpellingHasItsPlace() {
        val wrong = ArrayList<String>()
        assertEquals(PlaceSpellings.entries.size, PlaceSpellings.entries.distinctBy { it.countryCode to it.name }.size)
        for (e in PlaceSpellings.entries) {
            val place = gaz.places.filter { it.countryCode == e.countryCode && PlaceSpellings.searchKey(it.name) == e.name }.maxByOrNull { it.population }
            if (place == null) wrong += "no place ${e.name}/${e.countryCode}" else wrong += missing(e.countryCode, place.name, e.spellings)
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
        assertTrue("mecca" in PlaceSpellings.of("SA", "Makkah") && PlaceSpellings.of("US", "Makkah").isEmpty())
    }

    /** What was found before is still found, first things first: a word inside a name still counts as its beginning. */
    @Test fun nothingFoundBeforeIsLost() {
        assertEquals("Dubai", world.search("dubai").first().name)
        assertEquals("Amman", world.search("عمان").first().name)
        assertTrue(world.search("marina").any { it.name == "Dubai Marina" })
        assertEquals(emptyList(), world.search("-"))
        assertEquals(emptyList(), world.search("'"))
        assertEquals(emptyList(), gaz.search("-"))
        // One row for a place found by its name and by another spelling, also within one country.
        for (t in listOf("al quds", "medina", "القدس", "mad", "al ")) {
            val r = world.search(t, 60)
            assertEquals(r.size, r.distinctBy { it.row }.size, t)
            assertEquals(gaz.search(t, 60).size, gaz.search(t, 60).distinct().size, t)
        }
        assertEquals(listOf("Makkah"), world.search("mecca", 60, "SA").map { it.name })
        assertEquals(emptyList(), world.search("mecca", 60, "AE"))
    }
}
