package com.noor.prayer.geo

import java.io.File
import java.lang.Character.UnicodeScript
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (26 December 2026) What GeoNames keeps in its name fields and is no name stood in the offline list, on the pages where a place
 * is chosen and over its prayer times: "Redford DUPLICATE OF https://www.geonames.org/5006917/redford.html", "City of
 * Milford (balance)", "Sidi Senoussi سيدي سنوسي", and as the Arabic names of some seventy places their Uyghur, Kurdish,
 * Sindhi, Pashto, Malay or Persian ones. The whole list, name by name (its rules: tools/geo/names.py).
 */
class PlaceNamesTest {
    private val gaz = GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader().useLines { Gazetteer.parse(it.toList().asSequence()) }
    private val world = WorldPlaces.of(gaz.places)

    /** GeoNames has their Latin names, the list does not: they come with the next download, which is the owner's to allow. */
    private val cyrillic = setOf("Черёмушки", "Станция Нясята", "Присно-2", "Горно Јаболчиште", "Никиштане", "Арачиново", "Извор", "Петровец", "Старо Нагоричане")

    private fun none(wrong: List<Any>) = assertTrue(wrong.isEmpty(), "${wrong.size}: " + wrong.take(100).joinToString("\n", "\n"))

    @Test fun aNameIsANameAndNothingElse() {
        val editor = Regex("DUPLICATE|https?:|www\\.|\\|")
        none(gaz.places.filter { p -> editor.containsMatchIn(p.name) || editor.containsMatchIn(p.nameAr.orEmpty()) || p.name.isBlank() || Character.getType(p.name[0]) == Character.NON_SPACING_MARK.toInt() })
        // An office's note stays only where two rows of a search would read the same without it ("South Horizons (Estate)").
        val office = Regex("\\s*\\((balance|Estate|[IVX &]+|[^()]*Dist\\.?)\\)$")
        val rows = gaz.places.mapTo(HashSet()) { Triple(it.countryCode, it.admin1Name, it.name) }
        none(gaz.places.filter { p -> office.containsMatchIn(p.name) && Triple(p.countryCode, p.admin1Name, p.name.replace(office, "")) !in rows })
        assertEquals(44_166, gaz.places.size)
    }

    @Test fun aNameIsInLatinLettersAlone() {
        fun scripts(s: String) = s.filter { it.isLetter() }.map { UnicodeScript.of(it.code) }.toSet() - UnicodeScript.COMMON
        assertEquals(cyrillic, gaz.places.filter { scripts(it.name) != setOf(UnicodeScript.LATIN) }.map { it.name }.toSet())
    }

    /** (ڤ and ڨ are Arabic's own way to write v and g: «ڤفصة», Gafsa. In Malay's Arabic letters ڤ is p.) */
    @Test fun anArabicNameIsInArabic() {
        val letters = ('ء'..'غ') + ('ف'..'ي') + listOf('ٱ', 'ـ', 'ڤ', 'ڨ')
        none(gaz.places.filter { p -> p.nameAr?.let { n -> n.any { (it.isLetter() && it !in letters) || it == '\u200c' } || n.none { it in 'ء'..'ي' } } == true })
        val persian = listOf("آلمان", "فرانسه", "ارمنستان", "غنا", "لس آنجلس", "ونتو")   // (Germany, France, Armenia, Ghana, Los Angeles and Veneto, in Persian)
        none(gaz.places.filter { p -> p.nameAr?.split('،', '٬')?.drop(1)?.any { it.trim() in persian } == true || p.nameAr in setOf("حارة", "عين", "بندر تاسيق ڤوتري") })
    }

    /** What stood there before still finds the place, first, on the phone and on the watch; and is nowhere shown. */
    @Test fun theNameOfBeforeFindsThePlace() {
        val old = gaz.places.flatMap { p -> (p.otherNames + p.otherNamesAr).map { it to p } }
        assertTrue(old.size >= 83, "${old.size}")
        none(old.filter { (typed, _) -> typed.none { it in 'a'..'z' } || typed.none { it in 'ء'..'ي' } }   // (no one types two scripts,
            .filter { (typed, _) -> typed != "حارة" && typed != "عين" }                                    // and "quarter" and "spring" were no names)
            .mapNotNull { (typed, p) ->
                val phone = world.search(typed, 60).firstOrNull(); val watch = gaz.search(typed, 12).firstOrNull()
                if (phone?.name == p.name && phone.countryCode == p.countryCode && watch == p) null else "$typed: ${p.name}, not ${phone?.name} (phone), ${watch?.name} (watch)"
            })
        for ((typed, name) in listOf("City of Milford" to "City of Milford", "city of milford (balance)" to "City of Milford", "أبو عريش" to "Abū ‘Arīsh", "سيدي سنوسي" to "Sidi Senoussi",
            "Sidi Senoussi" to "Sidi Senoussi", "الدنفة" to "Ad Danifah", "Choi Wan Estate" to "Choi Wan Estate")) {
            assertEquals(name, world.search(typed, 60).firstOrNull()?.name, "$typed, phone"); assertEquals(name, gaz.search(typed, 12).firstOrNull()?.name, "$typed, watch")
        }
        none(world.search("Milford", 200).filter { '|' in it.name } + world.search("عريش", 200).filter { '|' in it.nameAr.orEmpty() } + gaz.places.filter { '|' in it.name || '|' in it.nameAr.orEmpty() })
    }

    /** A saved place is known by its point; its text only says whether the name is the list's own of before. */
    @Test fun aSavedPlaceTakesTheNameOfToday() {
        fun row(name: String, cc: String) = gaz.places.single { it.name == name && it.countryCode == cc }
        val milford = row("City of Milford", "US"); val arish = row("Abū ‘Arīsh", "SA"); val marl = row("Marl", "DE"); val senoussi = row("Sidi Senoussi", "DZ")
        assertEquals("City of Milford" to null, milford.namesToday("City of Milford (balance)", null))
        assertEquals("Abū ‘Arīsh" to "أبو عريش", arish.namesToday("Abū ‘Arīsh", "ٲبو عريش"))
        assertEquals("Marl" to null, marl.namesToday("Marl", "مارل، آلمان"))
        assertEquals("Sidi Senoussi" to "سيدي سنوسي", senoussi.namesToday("Sidi Senoussi سيدي سنوسي", null))
        // The phone's place-name service, or the person, named it: that stays.
        assertEquals("Marl-Hüls" to "مارل", marl.namesToday("Marl-Hüls", "مارل"))
        assertEquals("Milford" to null, milford.namesToday("Milford", null))
        // The phone's own list has the points to 0.0001 degree; a place is found by either.
        for (p in listOf(milford, arish, marl, senoussi)) {
            val onPhone = world.search(p.name, 60).first { it.countryCode == p.countryCode && it.name == p.name }
            assertEquals(listOf(p), gaz.at(onPhone.point)); assertEquals(listOf(p), gaz.at(p.point))
        }
        // A position is named after a place near it.
        val by = com.noor.prayer.GeoPoint(arish.point.latitude + 0.05, arish.point.longitude)
        assertEquals(emptyList(), gaz.at(by))
        assertEquals(listOf(arish), gaz.namedNear(by, "Abū ‘Arīsh", "ٲبو عريش"))
        assertEquals(emptyList(), gaz.namedNear(com.noor.prayer.GeoPoint(25.2, 55.27), "Abū ‘Arīsh", "ٲبو عريش"))
        assertEquals(emptyList(), gaz.namedNear(by, "Abū ‘Arīsh", "أبو عريش"))
    }
}
