package com.noor.prayer.geo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 26 December 2026: a position typed in Bengali digits stopped the app on a phone (NumberFormatException: "\u09E8\u09EB").
 * Android's \d is every script's digit, the PC's only 0-9: here such a position was only not understood, so no test saw it.
 * (Run on Android 14 and 16 with one small program: \d finds Bengali digits, Double.parseDouble refuses them.)
 */
class CoordinatesAnyDigitsTest {
    private fun inDigits(s: String, zero: Char) = s.map { if (it in '0'..'9') zero + (it - '0') else it }.joinToString("")

    @Test fun aPositionInAnyScriptsDigitsIsUnderstood() {
        // Bengali, Devanagari, Arabic, Persian and Urdu, full width.
        for (zero in listOf('\u09E6', '\u0966', '\u0660', '\u06F0', '\uFF10')) for (s in listOf("25.2048, 55.2708", "25 12 17 N 55 16 15 E")) {
            val p = assertNotNull(Coordinates.parse(inDigits(s, zero)), inDigits(s, zero)); val same = Coordinates.parse(s)!!
            assertEquals(same.latitude, p.latitude, 1e-9, s); assertEquals(same.longitude, p.longitude, 1e-9, s)
        }
    }

    @Test fun aPositionCopiedWithNoBreakSpacesOrDirectionMarksIsUnderstood() {
        for (s in listOf("25.2048,\u00A055.2708", "25.2048\u202F55.2708", "\u200E25.2048, 55.2708\u200E", "\u200F25.2048\u200F, \u200F55.2708")) {
            val p = assertNotNull(Coordinates.parse(s), s.map { it.code.toString(16) }.toString())
            assertEquals(25.2048, p.latitude, 1e-9); assertEquals(55.2708, p.longitude, 1e-9)
        }
    }

    @Test fun digitsThatAreNoPositionAreNone() {
        // (One number, a post code, a road; digits outside the Basic Plane: Chakma's.)
        for (s in listOf("\u09E8\u09EB", "\u09E7\u09E8\u09E6\u09EB", "\uD804\uDD36\uD804\uDD37 \uD804\uDD38")) assertNull(Coordinates.parse(s), s)
    }

    @Test fun thePatternsMeanTheSameOnThePcAndOnAPhone() {
        val file = listOf("", "core/prayer/").map { File(it + "src/main/kotlin/com/noor/prayer/geo/Coordinates.kt") }.first { it.exists() }
        val code = file.readLines().filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }.joinToString("\n")
        assertFalse("\\d" in code, "\\d is every script's digit on Android: write [0-9]")
        assertFalse("\\w" in code, "\\w is every script's letter on Android")
    }
}
