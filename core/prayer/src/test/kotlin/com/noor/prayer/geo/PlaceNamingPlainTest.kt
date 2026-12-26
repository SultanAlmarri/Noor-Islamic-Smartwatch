package com.noor.prayer.geo

import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import java.io.File
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

/** (25 December 2026) How an English name is shown ([PlaceNaming.plain]): the same on every screen, phone and watch. */
class PlaceNamingPlainTest {
    private fun plain(name: String, cc: String?, lang: Lang = Langs.EN) = PlaceNaming.plain(name, cc, lang)

    @Test fun aRomanisedNameLosesTheMapMakersMarks() {
        assertEquals("Al Buraymi", plain("Al Buraym\u012B", "OM"))
        assertEquals("Hayy al Burayj", plain("\u1E28ayy al Burayj", "jo"))
        assertEquals("Al Khadra al Jadidah", plain("Al Kha\u1E11r\u0101\u2019 al Jad\u012Bdah", "OM"))
    }

    @Test fun namesOfOtherLanguagesKeepTheirLetters() {
        for ((n, cc) in listOf("K\u00F6ln" to "DE", "\u015Eanl\u0131urfa" to "TR", "S\u00E3o Paulo" to "BR", "Al Karama" to "AE", "23.12345\u00B0 N, 54.45678\u00B0 E" to "AE"))
            assertEquals(n, plain(n, cc))
        assertEquals("Al Buraym\u012B", plain("Al Buraym\u012B", null))
    }

    /** A place known only by its Arabic name (hayy al-Andalus, al-Awir with their hamzas): never a letter of it. */
    @Test fun anArabicNameIsLeftAsItIs() {
        for (n in listOf("\u062D\u064A \u0627\u0644\u0623\u0646\u062F\u0644\u0633", "\u0627\u0644\u0622\u062F\u0627\u0628", "\u0639\u064E\u0645\u0651\u0627\u0646"))
            assertEquals(n, plain(n, "AE"))
    }

    /** Where towns are spelt the French way, a French page keeps French accents; the map maker's marks go there too. */
    @Test fun aFrenchPageKeepsFrenchAccents() {
        for ((n, cc) in listOf("Béni Mellal" to "MA", "Tétouan" to "MA", "Reçani" to "MA", "Béjaïa" to "DZ", "Gabès" to "TN", "Nouâmghâr" to "mr", "Zahlé" to "LB", "Mitsoudjé" to "KM"))
            assertEquals(n, plain(n, cc, Langs.FR))
        assertEquals("Beni Mellal", plain("Béni Mellal", "MA"))
        assertEquals("Beni Mellal", plain("Béni Mellal", "MA", Langs.DE))
        // One name with both kinds, and countries whose names are not French (é is no French accent in Pardés Hanna).
        assertEquals("Toumbahjît", plain("Toumbahjîṭ", "MR", Langs.FR))
        assertEquals("Aïn el Turk", plain("’Aïn el Turk", "DZ", Langs.FR))
        assertEquals("Al Buraymi", plain("Al Buraymī", "OM", Langs.FR))
        assertEquals("Pardes Hanna Karkur", plain("Pardés H̱anna Karkur", "IL", Langs.FR))
    }

    /** The apostrophe of a word cut short is no hamza: "Cité d’Urgence" was "Cite dUrgence", "L’Arbaa" "LArbaa". */
    @Test fun aWordCutShortKeepsItsApostrophe() {
        assertEquals("Cité d’Urgence", plain("Cité d’Urgence", "DZ", Langs.FR))
        assertEquals("Cite d’Urgence", plain("Cité d’Urgence", "DZ"))
        assertEquals("L’Arbaa Nait Irathen", plain("L’Arbaa Naït Irathen", "DZ"))
        assertEquals("Ain M’Lila", plain("Aïn M’Lila", "DZ"))
        assertEquals("Ras al Khaymah", plain("Ra’s al Khaymah", "AE"))
        assertEquals("Ait Arba", plain("Aït Arba’", "MA"))
    }

    /**
     * Every name of the list, in every language: outside the 25 countries whose names are romanised none changes; in
     * them no letter is lost, nothing but plain letters is left (and French ones in French), and as many change as were
     * looked through by eye on 25 December 2026. (The list was built anew? Look through the names that change, then count.)
     * (26 December 2026, the list's names mended: Milēhah near Sharjah, whose e was a Cyrillic one, is written plainly now
     * too, and "Al bathnah" and "Al Taif", in Saudi Arabia and the Sudan, no longer have a mark to lose.)
     */
    @Test fun theWholeList() {
        val list = GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader().useLines { Gazetteer.parse(it.toList().asSequence()).places }
        val names = list.flatMap { listOf(it.countryCode to it.name, it.countryCode to it.admin1Name) }.filter { it.second.isNotEmpty() }.toSet()
        fun letters(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).filter { it.isUpperCase() || it.isLowerCase() }
        val romanised = COUNTED.keys
        val french = "éèêëàâçîïôûùüœ".let { it + it.uppercase() }
        val wrong = mutableListOf<String>(); val counts = sortedMapOf<String, MutableList<Int>>()
        for (lang in Langs.shipped) {
            val changed = names.filter { (cc, n) -> plain(n, cc, lang) != n }
            changed.filter { it.first !in romanised }.mapTo(wrong) { "${lang.tag}: $it changes" }
            for (cc in romanised) counts.getOrPut(cc) { mutableListOf() } += changed.count { it.first == cc }
            for ((cc, n) in changed) {
                val p = plain(n, cc, lang)
                if (letters(p) != letters(n)) wrong += "${lang.tag}: $n loses a letter: $p"
                val left = p.filter { it.code >= 128 && it != '’' && !(lang == Langs.FR && it in french) }
                if (left.isNotEmpty() && left.any { it !in "łı" }) wrong += "${lang.tag}: $n keeps $left"
            }
        }
        assertEquals(emptyList(), wrong)
        val fr = Langs.shipped.indexOf(Langs.FR)
        assertEquals(COUNTED, counts.mapValues { (_, c) -> c[0] to c[fr] })
        for ((cc, c) in counts) assertEquals(setOf(c[0]), c.filterIndexed { i, _ -> i != fr }.toSet(), cc)
    }

    /** Names of the list that are shown otherwise than written, by country: in English (and every other language), in French. */
    private val COUNTED = mapOf(
        "AE" to (87 to 87), "AF" to (71 to 71), "BH" to (28 to 28), "DJ" to (19 to 8), "DZ" to (139 to 24), "EG" to (604 to 604), "IL" to (40 to 40),
        "IQ" to (509 to 509), "IR" to (319 to 319), "JO" to (286 to 286), "KM" to (12 to 0), "KW" to (61 to 61), "LB" to (155 to 5), "LY" to (319 to 319),
        "MA" to (31 to 3), "MR" to (92 to 12), "OM" to (305 to 305), "PS" to (51 to 51), "QA" to (125 to 125), "SA" to (259 to 259), "SD" to (167 to 167),
        "SO" to (2 to 2), "SY" to (375 to 375), "TN" to (88 to 6), "YE" to (607 to 607),
    )
}
