package com.noor.prayer

import com.noor.prayer.authority.Authorities
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * (26 December 2026) One authority, one name. "IACAD — Dubai" on the card, "Dubai — IACAD" in the list of methods and on the
 * watch, "Islamic Affairs, Dubai" on Settings' first page: a first-time user took them for three. What stands in brackets
 * (its letters, its app, "provisional") may differ; and no name before the brackets is only letters few people know.
 */
class AuthorityNamesTest {
    private fun base(name: String) = name.substringBefore(" (")

    @Test fun aMethodIsCalledAsItsAuthority() {
        val wrong = Profiles.ALL.mapNotNull { p -> Authorities.forProfile(p.id)?.let { p to it } }.flatMap { (p, a) ->
            listOf(p.nameEn to a.nameEn, p.nameAr to a.nameAr).filter { (m, n) -> base(m) != base(n) }.map { (m, n) -> "${p.id}: \"$m\", \"$n\"" }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun lettersStandInBrackets() {
        val names = Profiles.ALL.map { it.nameEn } + Authorities.ALL.map { it.nameEn }
        assertEquals(emptyList(), names.filter { n -> listOf("IACAD", "ISNA", "UOIF").any { it in base(n) } })
    }
}
