package com.noor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * (Journeys, 25 December 2026) What Minhad found out about the phone it runs on stays on that phone. `noor_ui.xml` holds
 * nothing the user chose, only what this phone's screen and GPU could do (the graphics automatic stepped down to, "the
 * real sky failed here", the coarser sky after slow frames), kept for as long as the app's version. Android's backup
 * carried it to the next phone, and a fast new phone drew the old one's plain sky until the app was updated.
 */
class BackupRulesTest {
    private fun excluded(file: String, section: String?): Set<Pair<String, String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$file")).documentElement
        val at = if (section == null) root else root.getElementsByTagName(section).item(0) as Element
        val list = at.getElementsByTagName("exclude")
        return (0 until list.length).map { list.item(it) as Element }.map { it.getAttribute("domain") to it.getAttribute("path") }.toSet()
    }

    @Test fun whatThisPhoneCouldDrawIsNotCarriedToTheNext() {
        val old = excluded("backup_rules.xml", null)
        val cloud = excluded("data_extraction_rules.xml", "cloud-backup")
        val transfer = excluded("data_extraction_rules.xml", "device-transfer")
        for ((name, rules) in listOf("Android 11 and older" to old, "the cloud's backup" to cloud, "a move to a new phone" to transfer))
            assertTrue("$name leaves out noor_ui.xml: $rules", ("sharedpref" to "noor_ui.xml") in rules)
        // The three ways say the same, and none leaves out what the user chose (the settings are DataStore files).
        assertEquals(old, cloud); assertEquals(old, transfer)
        assertTrue("the settings are kept: $old", old.none { (_, path) -> path.startsWith("datastore") || path == "." })
    }
}
