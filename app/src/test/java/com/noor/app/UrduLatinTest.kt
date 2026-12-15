package com.noor.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (16 December 2026, batch 4 language sweep) Urdu is written in its own script: the app's name was the Latin "Minhad" in
 * some 220 Urdu strings (Arabic writes منهاد), and units and words such as hPa, MB, bpm, UV, US AQI, UTC, AM/PM, °C and
 * "Android" stood in Latin letters where the Arabic screens have Arabic ones. What may stay in Latin letters: the names
 * of products, companies and data sources (Wear OS, Google Play, Open-Meteo, ECMWF…), file names and formats, and an
 * English menu name given in brackets after its Urdu (the watch's own menus are often in English). Search keywords and
 * credits are not shown as sentences and are not checked.
 */
class UrduLatinTest {
    private val allowed = setOf(
        "AAC", "M4A", "MP3", "WAV", "ADB", "adb", "AQI", "BY", "CC", "Bluetooth", "Wi-Fi", "PIN", "CAMS", "Copernicus",
        "Deutscher", "Wetterdienst", "MOSMIX", "ECMWF", "English", "Galaxy", "Wearable", "Pixel", "Watch", "GeoNames",
        "Google", "Play", "Store", "Samsung", "Health", "MET", "Norway", "Marine", "Noor-watch.apk", "Wear", "OS",
        "Open-Meteo", "OpenFreeMap", "OpenMapTiles", "OpenStreetMap", "timezone-boundary-builder", "SDK",
        "Platform-Tools", "platform-tools", "WMO", "aviationweather.gov",
    )

    @Test fun urduStringsUseUrduScript() {
        val root = File("..")
        val files = listOf("app", "alerts", "shared", "wear").flatMap { File(root, "$it/src/main/res/values-ur").listFiles().orEmpty().toList() }
        assertTrue("no Urdu resources found", files.size > 5)
        val string = Regex("<string name=\"([^\"]+)\"[^>]*>([^<]*)</string>")
        val problems = mutableListOf<String>()
        for (f in files) for (m in string.findAll(f.readText())) {
            val (name, body) = m.destructured
            if ("kw_" in name || name.endsWith("_kw") || name.startsWith("credits_") || name.startsWith("lic_")) continue
            val text = body.replace(Regex("%\\d*\\$?[sd]"), "").replace("\\n", " ").replace(Regex("\\([^)]*[A-Za-z][^)]*\\)"), "")
            for (word in Regex("[A-Za-z][A-Za-z0-9.\\-]*").findAll(text).map { it.value }) {
                if (word !in allowed) problems += "${f.parentFile.parentFile.parentFile.parentFile.name}/${f.name} $name: \"$word\" in \"$body\""
            }
        }
        assertTrue("Latin letters on Urdu screens:\n" + problems.joinToString("\n"), problems.isEmpty())
        // The app's name, as Arabic writes it, in Urdu's own letters (ہ, not ه).
        val name = File(root, "shared/src/main/res/values-ur/strings_core.xml").readText()
        assertTrue(name.contains("<string name=\"core_app_name\">منہاد</string>"))
    }
}
