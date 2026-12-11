package com.noor.prayer

import com.noor.prayer.geo.WorldPlaces
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (0.35 bug hunt, finding 11) How the searches fold what is typed and what is searched ([WorldPlaces.fold], also the
 * Settings and calculation-method searches through MethodSearch.fold): Turkish dotless ı as i, the Arabic letter forms
 * as one, accents and case gone. And the place search itself, on the real offline list (gazetteer.bin), finds a Turkish city typed on a
 * Turkish keyboard.
 */
class SearchFoldTest {
    @Test fun turkishDotlessIIsI() {
        assertEquals("diyarbakir", WorldPlaces.fold("Diyarbakır"))
        assertEquals(WorldPlaces.fold("Diyarbakir"), WorldPlaces.fold("Diyarbakır"))
        assertEquals("istanbul", WorldPlaces.fold("İstanbul"))
        assertEquals("izmir", WorldPlaces.fold("IZMİR"))
        assertEquals("ayar", WorldPlaces.fold("ayar"))
    }

    @Test fun arabicLetterFormsAreOne() {
        // The forms of alef, ta marbuta against ha, alef maqsura against ya, the hamza's seats, tatweel and marks.
        assertEquals(WorldPlaces.fold("الامارات"), WorldPlaces.fold("الإمارات"))
        assertEquals(WorldPlaces.fold("اذان"), WorldPlaces.fold("أذان"))
        assertEquals(WorldPlaces.fold("القران"), WorldPlaces.fold("القرآن"))
        assertEquals(WorldPlaces.fold("مكه"), WorldPlaces.fold("مكة"))
        assertEquals(WorldPlaces.fold("الهدي"), WorldPlaces.fold("الهدى"))
        assertEquals(WorldPlaces.fold("صلاة"), WorldPlaces.fold("صَلَاةٌ"))
        assertEquals(WorldPlaces.fold("لغه"), WorldPlaces.fold("لـغـة"))
    }

    @Test fun latinAccentsAndCase() {
        assertEquals("sao paulo", WorldPlaces.fold("São Paulo"))
        assertEquals("munchen", WorldPlaces.fold("München"))
        assertEquals("einstellungen", WorldPlaces.fold("EINSTELLUNGEN"))
    }

    /** (Bug hunt, 11 December 2026) Letters with a stroke, which Unicode does not take apart into a letter and an accent. */
    @Test fun strokedLettersFoldToTheirPlainLetter() {
        assertEquals("tromso", WorldPlaces.fold("Tromsø"))
        assertEquals("lodz", WorldPlaces.fold("Łódź"))
        assertEquals("wroclaw", WorldPlaces.fold("WROCŁAW"))
        assertEquals("dakovo", WorldPlaces.fold("Đakovo"))
        val world = java.util.zip.GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
            .useLines { WorldPlaces.of(com.noor.prayer.geo.Gazetteer.parse(it.toList().asSequence()).places) }
        for ((typed, cc, name) in listOf(Triple("Tromso", "NO", "Tromsø"), Triple("Wroclaw", "PL", "Wrocław"), Triple("Lodz", "PL", "Łódź"))) {
            val found = world.search(typed, 10)
            assertTrue(found.any { it.countryCode == cc && it.name == name }, "$typed: ${found.map { it.name + "/" + it.countryCode }}")
        }
    }

    /**
     * (Bug hunt, 11 December 2026) The watch's place search ([com.noor.prayer.geo.Gazetteer.search], WearViewModel.search)
     * folds the Latin names with Gazetteer.fold, which did not fold stroked letters or Turkish ı: "Tromso", "Wroclaw",
     * "Lodz" and "Diyarbakir" found nothing on the watch.
     */
    @Test fun theWatchSearchFindsStrokedAndDotlessLetters() {
        val gaz = java.util.zip.GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
            .useLines { com.noor.prayer.geo.Gazetteer.parse(it.toList().asSequence()) }
        for ((typed, cc, name) in listOf(Triple("Tromso", "NO", "Tromsø"), Triple("Wroclaw", "PL", "Wrocław"), Triple("Lodz", "PL", "Łódź"))) {
            val found = gaz.search(typed, 12)
            assertTrue(found.any { it.countryCode == cc && it.name == name }, "$typed: ${found.map { it.name + "/" + it.countryCode }}")
        }
        val tr = gaz.search("Diyarbakir", 12)
        assertTrue(tr.any { it.countryCode == "TR" && WorldPlaces.fold(it.name).startsWith("diyarbakir") }, "${tr.map { it.name + "/" + it.countryCode }}")
        assertEquals("tromso", com.noor.prayer.geo.Gazetteer.fold("Tromsø"))
    }

    @Test fun aTurkishCityTypedOnATurkishKeyboardIsFound() {
        // (0.35) The offline list the apps ship: world.bin was removed; the gazetteer is what is searched offline.
        val world = java.util.zip.GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
            .useLines { WorldPlaces.of(com.noor.prayer.geo.Gazetteer.parse(it.toList().asSequence()).places) }
        for (typed in listOf("Diyarbakır", "diyarbakir", "DİYARBAKIR")) {
            val found = world.search(typed, 10)
            assertTrue(found.any { it.countryCode == "TR" && WorldPlaces.fold(it.name).startsWith("diyarbakir") },
                "$typed: ${found.map { it.name + "/" + it.countryCode }}")
        }
        // The other way round: a name written with ı in the data is found from plain i.
        val withDotless = world.search("Kırıkkale", 10)
        val plain = world.search("Kirikkale", 10)
        assertTrue(plain.isNotEmpty() && withDotless.map { it.row } == plain.map { it.row }, "${withDotless.map { it.name }} / ${plain.map { it.name }}")
    }
}
